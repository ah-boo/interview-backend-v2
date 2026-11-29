package com.interview.briefing;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;

import com.interview.candidate.ApplicantType;
import com.interview.candidate.Candidate;
import com.interview.common.Times;
import com.interview.job.AiJob;
import com.interview.job.AiJobRepository;
import com.interview.job.JobStatus;
import com.interview.job.JobType;
import com.interview.recruitment.Track;
import com.interview.support.FixtureTestSupport;

/**
 * 사전 리포트 "생성"을 두 번 눌러도 작업은 하나다(2026-11-29 검토).
 * 같은 것을 만드는 BRIEFING 작업이 기다리거나 돌고 있으면 새로 접수하지 않고 그 작업의 id 를 돌려준다.
 * 기다리는 작업은 테스트가 직접 넣는다(접수 이벤트가 없어 실행되지 않으므로 상태가 바뀌지 않는다).
 */
class BriefingGenerateOnceTest extends FixtureTestSupport {

    @Autowired
    private AiJobRepository jobRepository;

    private final List<Long> jobIds = new ArrayList<Long>();

    @AfterEach
    void cleanUp() {
        for (Long id : jobIds) {
            jobRepository.deleteById(id);
        }
    }

    private long interview(String admin, String applicantNo, String jobTitle) throws Exception {
        long recruitmentId = newRecruitment(admin, Track.NEW_GRAD, jobTitle);
        Candidate candidate = newCandidate(recruitmentId, Track.NEW_GRAD, applicantNo, jobTitle, ApplicantType.OPEN);
        return newInterview(admin, candidate.getId(), "JOB", "E1002");
    }

    /** 실행되지 않는 BRIEFING 작업 한 건을 직접 넣는다. */
    private Long job(long interviewId, JobStatus status, BriefingTarget target) {
        AiJob job = new AiJob();
        job.setType(JobType.BRIEFING);
        job.setStatus(status);
        job.setInterviewId(interviewId);
        if (target != BriefingTarget.ALL) {
            job.setPayload(objectMapper.createObjectNode().put(BriefingService.TARGET, target.name()));
        }
        job.setCreatedAt(Times.now());
        Long id = jobRepository.save(job).getId();
        jobIds.add(id);
        return id;
    }

    private long generate(String token, long interviewId, String body) throws Exception {
        return api(HttpMethod.POST, token, "/api/v1/interviews/" + interviewId + "/briefing/generate", body).expect(202).json
                .get("jobId").asLong();
    }

    private int briefingJobs(long interviewId) {
        int n = 0;
        for (AiJob job : jobRepository.findByInterviewIdOrderByIdDesc(interviewId)) {
            if (job.getType() == JobType.BRIEFING) {
                n++;
            }
        }
        return n;
    }

    private void awaitFinished(final String token, final long jobId) throws Exception {
        await("브리핑 작업 " + jobId, () -> {
            String status = apiGet(token, "/api/v1/ai-jobs/" + jobId).json.path("status").asText();
            return "SUCCEEDED".equals(status) || "FAILED".equals(status);
        });
    }

    @Test
    void generateWhileAJobIsWaitingReturnsThatJob() throws Exception {
        String admin = login("E1001");
        long interviewId = interview(admin, "ONCE-BRF-1", "생성한번검증직무");
        Long waiting = job(interviewId, JobStatus.PENDING, BriefingTarget.ALL);

        // 전부 만드는 작업이 기다리는 중: 무엇을 요청해도 그 작업을 돌려주고 새 작업은 없다.
        assertThat(generate(admin, interviewId, null)).isEqualTo(waiting.longValue());
        assertThat(generate(admin, interviewId, "{\"target\":\"QUESTIONS\"}")).isEqualTo(waiting.longValue());
        assertThat(briefingJobs(interviewId)).isEqualTo(1);

        // 도는 중(RUNNING)이어도 같다.
        AiJob job = jobRepository.findById(waiting).get();
        job.setStatus(JobStatus.RUNNING);
        jobRepository.save(job);
        assertThat(generate(admin, interviewId, null)).isEqualTo(waiting.longValue());
        assertThat(briefingJobs(interviewId)).isEqualTo(1);
    }

    @Test
    void generateAfterTheJobFinishedSubmitsANewOne() throws Exception {
        String admin = login("E1001");
        long interviewId = interview(admin, "ONCE-BRF-2", "끝난뒤생성검증직무");
        Long finished = job(interviewId, JobStatus.FAILED, BriefingTarget.ALL);

        long created = generate(admin, interviewId, null);
        assertThat(created).isNotEqualTo(finished.longValue());
        assertThat(briefingJobs(interviewId)).isEqualTo(2);
        // 새 작업이 끝날 때까지 기다린다(뒤에서 도는 작업을 남기지 않는다).
        awaitFinished(admin, created);
    }

    @Test
    void summaryOnlyJobDoesNotSwallowAQuestionsRequest() throws Exception {
        String admin = login("E1001");
        long interviewId = interview(admin, "ONCE-BRF-3", "다른대상생성검증직무");
        Long summaryOnly = job(interviewId, JobStatus.PENDING, BriefingTarget.SUMMARY);

        // 요약만 만드는 작업이 기다리는 중: 요약 요청은 그 작업을 돌려주고, 질문 요청은 전처럼 새 작업이 된다.
        assertThat(generate(admin, interviewId, "{\"target\":\"SUMMARY\"}")).isEqualTo(summaryOnly.longValue());
        long created = generate(admin, interviewId, "{\"target\":\"QUESTIONS\"}");
        assertThat(created).isNotEqualTo(summaryOnly.longValue());
        awaitFinished(admin, created);
    }
}
