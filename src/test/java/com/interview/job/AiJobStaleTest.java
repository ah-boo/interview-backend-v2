package com.interview.job;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import com.interview.common.Times;
import com.interview.support.ApiTestSupport;

/**
 * 끝나지 않은 채 남은 AI 작업의 정리와 실패한 작업에 남기는 글(2026-11-29 검토).
 * - 서버가 죽은 뒤 다른 이름으로 뜨거나 다시 안 뜨면 그 서버의 PENDING · RUNNING 작업이 영영 남던 것: 제한 시간 + 여유를 넘기면 FAILED 로 바꾼다.
 * - 재시작 복구는 서버가 뜨기 전에 접수된 자기 작업만 본다.
 * - Agent 오류가 아닌 실패는 예외의 글 대신 고정 문장만 남긴다.
 * 다른 테스트의 작업을 건드리지 않게, 실제 면접과 겹치지 않는 번호와 이 테스트만 쓰는 서버 이름으로 넣고 끝나면 지운다.
 * 종류는 REPORT 를 쓴다(실패 뒤처리가 아무것도 하지 않는다).
 */
class AiJobStaleTest extends ApiTestSupport {

    @Autowired
    private AiJobRecovery recovery;
    @Autowired
    private AiJobRunner runner;
    @Autowired
    private AiJobRepository jobRepository;
    @Autowired
    private JobConfig.WorkerId workerId;

    private final List<Long> ids = new ArrayList<Long>();

    @AfterEach
    void cleanUp() {
        for (Long id : ids) {
            jobRepository.deleteById(id);
        }
    }

    private Long job(JobStatus status, String worker, LocalDateTime createdAt, LocalDateTime startedAt) {
        AiJob job = new AiJob();
        job.setType(JobType.REPORT);
        job.setStatus(status);
        // 실제 면접과 겹치지 않는 번호(작업마다 다르게)
        job.setInterviewId(Long.valueOf(990000000L + System.nanoTime() % 1000000L * 10L + ids.size()));
        job.setWorkerId(worker);
        job.setCreatedAt(createdAt);
        job.setStartedAt(startedAt);
        Long id = jobRepository.save(job).getId();
        ids.add(id);
        return id;
    }

    private AiJob reload(Long id) {
        return jobRepository.findById(id).get();
    }

    @Test
    void runningJobPastItsTimeLimitFailsWhoeverOwnsIt() {
        LocalDateTime longAgo = Times.now().minusDays(3);
        Long stuck = job(JobStatus.RUNNING, "t-stale-dead-a", longAgo, longAgo);
        // 다른 서버가 방금 시작해 돌리고 있는 작업
        Long alive = job(JobStatus.RUNNING, "t-stale-dead-a", Times.now(), Times.now());

        recovery.sweepStale();

        assertThat(reload(stuck).getStatus()).isEqualTo(JobStatus.FAILED);
        assertThat(reload(stuck).getErrorCode()).isEqualTo("SERVER_RESTARTED");
        assertThat(reload(stuck).getErrorMessage()).isEqualTo(AiJobRecovery.STALE_MESSAGE);
        assertThat(reload(stuck).getFinishedAt()).isNotNull();
        assertThat(reload(alive).getStatus()).isEqualTo(JobStatus.RUNNING);

        // 이미 FAILED 가 된 뒤에 한 번 더 돌아도 그대로다
        LocalDateTime finishedAt = reload(stuck).getFinishedAt();
        recovery.sweepStale();
        assertThat(reload(stuck).getFinishedAt()).isEqualTo(finishedAt);
    }

    @Test
    void waitingJobFailsOnlyWhenItsServerLooksStopped() {
        LocalDateTime longAgo = Times.now().minusDays(3);
        // 접수만 되고 그 서버가 멈춘 작업: 그 서버는 그 뒤로 아무 작업도 시작하지 않았다
        Long orphan = job(JobStatus.PENDING, "t-stale-dead-b", longAgo, null);
        // 살아 있는 다른 서버의 대기열에서 오래 기다리는 작업: 그 서버는 방금도 다른 작업을 시작했다
        Long queued = job(JobStatus.PENDING, "t-stale-alive-c", longAgo, null);
        job(JobStatus.RUNNING, "t-stale-alive-c", Times.now(), Times.now());
        // 이 서버의 대기열에 있는 작업
        Long mine = job(JobStatus.PENDING, workerId.get(), longAgo, null);
        // 접수한 지 얼마 안 된 작업
        Long fresh = job(JobStatus.PENDING, "t-stale-dead-b", Times.now(), null);

        recovery.sweepStale();

        assertThat(reload(orphan).getStatus()).isEqualTo(JobStatus.FAILED);
        assertThat(reload(orphan).getErrorCode()).isEqualTo("SERVER_RESTARTED");
        assertThat(reload(queued).getStatus()).isEqualTo(JobStatus.PENDING);
        assertThat(reload(mine).getStatus()).isEqualTo(JobStatus.PENDING);
        assertThat(reload(fresh).getStatus()).isEqualTo(JobStatus.PENDING);
    }

    @Test
    void timeLimitIsTheAgentTimeoutPlusMargin() {
        // 기본 설정: 경력 리포트 3600초 + 여유 30분
        assertThat(recovery.limitSeconds(JobType.REPORT)).isGreaterThanOrEqualTo(3600L + 30L * 60L);
        assertThat(recovery.limitSeconds(JobType.BRIEFING)).isGreaterThanOrEqualTo(300L + 30L * 60L);
    }

    @Test
    void restartRecoveryTouchesOnlyJobsSubmittedBeforeTheServerStarted() {
        LocalDateTime longAgo = Times.now().minusDays(2);
        Long before = job(JobStatus.PENDING, workerId.get(), longAgo, null);
        Long after = job(JobStatus.PENDING, workerId.get(), Times.now(), null);

        // 서버가 뜬 시각을 "이틀 전에 넣은 작업의 바로 뒤"로 둔다(다른 테스트가 지금 돌리는 작업을 건드리지 않게)
        recovery.recoverOwn(longAgo.plusSeconds(1));

        assertThat(reload(before).getStatus()).isEqualTo(JobStatus.FAILED);
        assertThat(reload(before).getErrorCode()).isEqualTo("SERVER_RESTARTED");
        // 서버가 뜬 뒤에 접수된 작업은 그대로 기다린다
        assertThat(reload(after).getStatus()).isEqualTo(JobStatus.PENDING);
    }

    @Test
    void failureThatIsNotAnAgentErrorKeepsOnlyTheFixedSentence() {
        // 없는 면접의 리포트 작업: Agent 를 부르기 전에 우리 코드에서 예외가 난다
        Long id = job(JobStatus.PENDING, workerId.get(), Times.now(), null);

        runner.run(id);

        AiJob failed = reload(id);
        assertThat(failed.getStatus()).isEqualTo(JobStatus.FAILED);
        assertThat(failed.getErrorCode()).isEqualTo("JOB_FAILED");
        assertThat(failed.getErrorMessage()).isEqualTo("작업을 끝내지 못했습니다. 잠시 뒤 다시 시도해 주세요.");
    }

    @Test
    void describeLeavesOutTheExceptionMessage() {
        String text = AiJobRunner.describe(new IllegalStateException("지원자 홍길동", new RuntimeException("ORA-00001 UK_SECRET")));
        assertThat(text).contains("IllegalStateException").contains("RuntimeException");
        assertThat(text).doesNotContain("홍길동").doesNotContain("UK_SECRET");
    }

    @Test
    void poolRunsUpToMaxAtOnceAndIdleThreadsGoAway() {
        JobProperties props = new JobProperties();
        ThreadPoolTaskExecutor executor = new JobConfig().aiJobExecutor(props);
        executor.initialize();
        try {
            // 대기열이 가득 차기를 기다리지 않고 max 개까지 바로 돈다
            assertThat(executor.getCorePoolSize()).isEqualTo(props.getMaxPoolSize());
            assertThat(executor.getMaxPoolSize()).isEqualTo(props.getMaxPoolSize());
            assertThat(executor.getThreadPoolExecutor().allowsCoreThreadTimeOut()).isTrue();
        } finally {
            executor.shutdown();
        }
    }
}
