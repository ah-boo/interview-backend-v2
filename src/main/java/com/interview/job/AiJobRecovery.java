package com.interview.job;

import java.lang.management.ManagementFactory;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.interview.agent.AgentProperties;
import com.interview.common.Times;

import lombok.RequiredArgsConstructor;

/**
 * 끝내지 못한 채 남은 작업(PENDING/RUNNING)을 정리한다.
 * 1) 서버가 다시 뜰 때: 이 서버(workerId)가 맡았다가 끝내지 못한 작업. app.jobs.recovery = fail(기본) | restart
 * 2) 주기적으로(sweepStale): 누구의 것이든 "제한 시간 + 여유"를 넘기도록 안 끝난 작업을 FAILED 로 바꾼다.
 *    서버가 죽은 뒤 다른 이름으로 뜨거나 다시 안 뜨면 1)에 걸리지 않아 영영 남던 것을 치운다(2026-11-29 검토).
 */
@Component
@Order(100)
@RequiredArgsConstructor
public class AiJobRecovery implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AiJobRecovery.class);
    /** 한 번에 정리하는 작업 수(종류마다). 남은 것은 다음 주기에 한다. */
    private static final int STALE_BATCH = 200;
    static final String STALE_MESSAGE = "제한 시간이 지나도록 작업이 끝나지 않았습니다. 다시 요청해 주세요.";

    private final AiJobRepository jobRepository;
    private final AiJobService jobService;
    private final AiJobRunner runner;
    private final JobProperties props;
    private final JobConfig.WorkerId workerId;
    private final AgentProperties agentProps;

    @Override
    public void run(ApplicationArguments args) {
        recoverOwn(bootedAt());
    }

    /** 이 서버(JVM)가 뜬 시각(업무 시간대). */
    static LocalDateTime bootedAt() {
        return LocalDateTime.ofInstant(Instant.ofEpochMilli(ManagementFactory.getRuntimeMXBean().getStartTime()), Times.zone());
    }

    /**
     * 이 서버의 이름으로 남은 작업 가운데 bootedAt 보다 먼저 접수된 것을 정리한다.
     * 이 복구는 서버가 요청을 받기 시작한 뒤에 돈다. 그 사이 접수된 작업(지금 대기열에서 기다리거나 도는 중)까지 FAILED 로 바꾸지 않게
     * 서버가 뜨기 전에 접수된 것만 본다(2026-11-29 검토).
     *
     * @return 정리한 수
     */
    int recoverOwn(LocalDateTime bootedAt) {
        List<AiJob> stale = new ArrayList<AiJob>();
        for (AiJob job : jobRepository.findByStatusInAndWorkerId(Arrays.asList(JobStatus.PENDING, JobStatus.RUNNING), workerId.get())) {
            if (job.getCreatedAt() != null && job.getCreatedAt().isBefore(bootedAt)) {
                stale.add(job);
            }
        }
        if (stale.isEmpty()) {
            return 0;
        }
        boolean restart = "restart".equalsIgnoreCase(props.getRecovery());
        log.warn("끝나지 않은 AI 작업 {}건을 {} 처리합니다.", stale.size(), restart ? "재시작" : "FAILED");
        for (AiJob job : stale) {
            if (restart) {
                jobService.requeue(job.getId());
                continue;
            }
            jobService.markFailed(job.getId(), "SERVER_RESTARTED", "서버가 다시 시작되어 작업이 중단되었습니다. 다시 요청해 주세요.");
            afterFailed(job);
        }
        return stale.size();
    }

    /** 주기적으로(기본 5분) 오래 남은 작업을 정리한다. */
    @Scheduled(initialDelayString = "${app.jobs.stale-sweep-millis:300000}", fixedDelayString = "${app.jobs.stale-sweep-millis:300000}")
    public void sweepStaleOnSchedule() {
        try {
            sweepStale();
        } catch (Exception e) {
            log.error("오래 남은 AI 작업을 정리하지 못했습니다.", e);
        }
    }

    /**
     * 누구의 것이든 "그 종류의 제한 시간 + 여유"(limitSeconds)를 넘기도록 안 끝난 작업을 FAILED 로 바꾼다.
     * - RUNNING: 시작한 지 그 시간을 넘겼으면 바꾼다(Agent 호출의 제한 시간이 그보다 짧으므로 살아 있는 서버의 작업은 그 전에 끝난다).
     * - PENDING: 대기열이 메모리에만 있어, 접수만 되고 그 서버가 멈추면 아무도 돌리지 않는다. 다만 살아 있는 서버의 대기열에서 오래
     *   기다리는 것일 수도 있으므로, 맡은 서버가 멈춘 것으로 보일 때만 바꾼다: 이 서버의 것은 두고(뜨기 전의 것은 recoverOwn 이 이미 정리했다),
     *   다른 서버의 것은 그 서버가 가장 긴 제한 시간 동안 아무 작업도 시작하지 않았을 때만 바꾼다(대기열이 있는 살아 있는 서버는 계속 새 작업을 시작한다).
     * 서버 두 대가 같이 돌아도 한 대만 바꾼다(AiJobService.failIfUnfinished).
     *
     * @return FAILED 로 바꾼 수
     */
    int sweepStale() {
        LocalDateTime now = Times.now();
        long longest = 0;
        long shortest = Long.MAX_VALUE;
        for (JobType type : JobType.values()) {
            longest = Math.max(longest, limitSeconds(type));
            shortest = Math.min(shortest, limitSeconds(type));
        }
        int failed = 0;
        for (JobType type : JobType.values()) {
            LocalDateTime before = now.minusSeconds(limitSeconds(type));
            for (AiJob job : jobRepository.findStaleRunning(type, before, PageRequest.of(0, STALE_BATCH))) {
                failed += failStale(job);
            }
        }
        for (String worker : jobRepository.findWorkersWithPendingBefore(now.minusSeconds(shortest))) {
            if (worker == null || worker.equals(workerId.get())
                    || jobRepository.countStartedSince(worker, now.minusSeconds(longest)) > 0) {
                continue;
            }
            for (JobType type : JobType.values()) {
                LocalDateTime before = now.minusSeconds(limitSeconds(type));
                for (AiJob job : jobRepository.findStalePending(type, worker, before, PageRequest.of(0, STALE_BATCH))) {
                    failed += failStale(job);
                }
            }
        }
        return failed;
    }

    /** 그 종류의 작업이 끝났어야 하는 시간(초): Agent 호출의 제한 시간(신입 · 경력 가운데 긴 쪽) + 여유(app.jobs.stale-margin-minutes). */
    long limitSeconds(JobType type) {
        AgentProperties.Timeouts a = agentProps.getNewGrad();
        AgentProperties.Timeouts b = agentProps.getExperienced();
        long seconds;
        if (type == JobType.BRIEFING) {
            seconds = Math.max(a.getBriefingSeconds(), b.getBriefingSeconds());
        } else if (type == JobType.AI_EVALUATION) {
            // AI 평가는 방을 마감하는 호출이 앞에 붙을 수 있다
            seconds = Math.max(a.getEvaluationSeconds(), b.getEvaluationSeconds()) + agentProps.getFinalizeTimeoutSeconds();
        } else {
            seconds = Math.max(a.getReportSeconds(), b.getReportSeconds());
        }
        return seconds + Math.max(0, props.getStaleMarginMinutes()) * 60L;
    }

    private int failStale(AiJob job) {
        if (!jobService.failIfUnfinished(job.getId(), "SERVER_RESTARTED", STALE_MESSAGE)) {
            return 0;
        }
        log.warn("제한 시간을 넘기도록 끝나지 않은 AI 작업을 FAILED 로 바꿉니다 jobId={} type={} 상태={} workerId={}", job.getId(), job.getType(),
                job.getStatus(), job.getWorkerId());
        // 그 면접에서 같은 종류의 더 새 작업이 있으면(다시 요청해 이미 돌았다) 뒤처리를 하지 않는다: 새 작업의 결과를 실패로 덮지 않게
        AiJob latest = jobRepository.findFirstByInterviewIdAndTypeOrderByIdDesc(job.getInterviewId(), job.getType()).orElse(null);
        if (latest == null || latest.getId().equals(job.getId())) {
            afterFailed(job);
        }
        return 1;
    }

    /** 실패로 바꾼 작업의 뒤처리(사전 리포트의 상태를 실패로 바꾸는 등). 작업이 돌다가 실패했을 때와 같은 흐름이다. */
    private void afterFailed(AiJob job) {
        AiJobHandler handler = runner.handlerOf(job.getType());
        if (handler != null) {
            try {
                handler.onFinished(job, false);
            } catch (Exception e) {
                log.error("중단된 작업 후처리 실패 jobId={}", job.getId(), e);
            }
        }
    }
}
