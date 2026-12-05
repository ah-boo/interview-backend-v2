package com.interview.job;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.interview.common.ApiException;
import com.interview.common.Times;
import com.interview.common.json.Json;

import lombok.RequiredArgsConstructor;

/**
 * AI 작업을 접수하고 상태를 바꾼다.
 * submit 은 PENDING 행을 만들고 이벤트를 낸다. 트랜잭션이 커밋된 뒤 AiJobRunner 가 스레드풀에서 실행한다.
 */
@Service
@RequiredArgsConstructor
public class AiJobService {

    private final AiJobRepository jobRepository;
    private final ApplicationEventPublisher events;
    private final JobConfig.WorkerId workerId;

    @Transactional
    public AiJob submit(JobType type, Long interviewId, Map<String, Object> payload) {
        AiJob job = new AiJob();
        job.setType(type);
        job.setStatus(JobStatus.PENDING);
        job.setInterviewId(interviewId);
        job.setPayload(payload == null || payload.isEmpty() ? null : Json.toTree(payload));
        job.setWorkerId(workerId.get());
        job.setCreatedAt(Times.now());
        jobRepository.save(job);
        events.publishEvent(new AiJobSubmitted(job.getId()));
        events.publishEvent(new AiJobChangedEvent(interviewId, type));
        return job;
    }

    /** 그 종류에서 기다리거나 돌고 있는 작업 수(어느 서버의 것이든). */
    @Transactional(readOnly = true)
    public long activeCount(JobType type) {
        return jobRepository.countByTypeAndStatusIn(type, java.util.Arrays.asList(JobStatus.PENDING, JobStatus.RUNNING));
    }

    /** 그 종류에서 from 이상 to 미만에 접수된 작업의 상태별 건수(없는 상태는 들어 있지 않다). */
    @Transactional(readOnly = true)
    public Map<JobStatus, Long> countsCreatedBetween(JobType type, java.time.LocalDateTime from, java.time.LocalDateTime to) {
        Map<JobStatus, Long> out = new java.util.EnumMap<JobStatus, Long>(JobStatus.class);
        for (Object[] row : jobRepository.countByStatusCreatedBetween(type, from, to)) {
            out.put((JobStatus) row[0], (Long) row[1]);
        }
        return out;
    }

    /** 그 종류에서 from 이상 to 미만에 접수되어 성공한 작업 가운데 가장 늦게 끝난 시각(없으면 null). */
    @Transactional(readOnly = true)
    public java.time.LocalDateTime lastSucceededCreatedBetween(JobType type, java.time.LocalDateTime from, java.time.LocalDateTime to) {
        return jobRepository.lastSucceededCreatedBetween(type, from, to);
    }

    /** 그 종류에서 가장 최근에 끝난 작업이 실패였으면 그 끝난 시각, 아니면 null. */
    @Transactional(readOnly = true)
    public java.time.LocalDateTime lastFinishedIfFailed(JobType type) {
        AiJob last = jobRepository.findFirstByTypeAndFinishedAtIsNotNullOrderByFinishedAtDescIdDesc(type).orElse(null);
        return last != null && last.getStatus() == JobStatus.FAILED ? last.getFinishedAt() : null;
    }

    @Transactional(readOnly = true)
    public JobDto get(Long jobId) {
        return JobDto.from(jobRepository.findById(jobId)
                .orElseThrow(() -> ApiException.notFound("JOB_NOT_FOUND", "작업을 찾을 수 없습니다.")));
    }

    @Transactional(readOnly = true)
    public List<JobDto> listByInterview(Long interviewId) {
        List<JobDto> items = new ArrayList<JobDto>();
        for (AiJob job : jobRepository.findByInterviewIdOrderByIdDesc(interviewId)) {
            items.add(JobDto.from(job));
        }
        return items;
    }

    /** 가장 최근 작업의 상태. 없으면 null. */
    @Transactional(readOnly = true)
    public JobStatus latestStatus(Long interviewId, JobType type) {
        AiJob job = jobRepository.findFirstByInterviewIdAndTypeOrderByIdDesc(interviewId, type).orElse(null);
        return job == null ? null : job.getStatus();
    }

    /** 면접마다 그 종류의 가장 최근 작업 하나(작업이 없는 면접은 빠진다). 다른 기능이 여러 면접의 작업 상태를 모아 볼 때 쓴다. */
    @Transactional(readOnly = true)
    public List<JobDto> latestPerInterview(java.util.Collection<Long> interviewIds, JobType type) {
        List<JobDto> items = new ArrayList<JobDto>();
        for (List<Long> chunk : com.interview.common.Chunks.of(interviewIds)) {
            for (AiJob job : jobRepository.findLatestPerInterview(chunk, java.util.Collections.singletonList(type))) {
                items.add(JobDto.from(job));
            }
        }
        return items;
    }

    /** 가장 최근 작업에 적어 둔 값(payload 의 field). 작업이 없거나 값이 없으면 null. */
    @Transactional(readOnly = true)
    public String latestPayloadText(Long interviewId, JobType type, String field) {
        AiJob job = jobRepository.findFirstByInterviewIdAndTypeOrderByIdDesc(interviewId, type).orElse(null);
        return job == null ? null : job.payloadText(field);
    }

    /** PENDING → RUNNING. 이미 다른 상태면 null (중복 실행 방지). */
    @Transactional
    public AiJob markRunning(Long jobId) {
        AiJob job = jobRepository.findById(jobId).orElse(null);
        if (job == null || job.getStatus() != JobStatus.PENDING) {
            return null;
        }
        job.setStatus(JobStatus.RUNNING);
        job.setStartedAt(Times.now());
        job.setWorkerId(workerId.get());
        events.publishEvent(new AiJobChangedEvent(job.getInterviewId(), job.getType()));
        return job;
    }

    @Transactional
    public void markSucceeded(Long jobId) {
        AiJob job = jobRepository.findById(jobId).orElse(null);
        if (job != null) {
            job.setStatus(JobStatus.SUCCEEDED);
            job.setFinishedAt(Times.now());
            job.setErrorCode(null);
            job.setErrorMessage(null);
            events.publishEvent(new AiJobChangedEvent(job.getInterviewId(), job.getType()));
        }
    }

    @Transactional
    public void markFailed(Long jobId, String errorCode, String errorMessage) {
        AiJob job = jobRepository.findById(jobId).orElse(null);
        if (job != null) {
            job.setStatus(JobStatus.FAILED);
            job.setFinishedAt(Times.now());
            job.setErrorCode(errorCode);
            job.setErrorMessage(errorMessage != null && errorMessage.length() > 1000
                    ? errorMessage.substring(0, 1000) : errorMessage);
            events.publishEvent(new AiJobChangedEvent(job.getInterviewId(), job.getType()));
        }
    }

    /**
     * 아직 끝나지 않은(PENDING · RUNNING) 작업만 FAILED 로 바꾼다. 그동안 끝났거나 다른 서버가 먼저 바꿨으면 false.
     * 오래 남은 작업을 정리할 때 쓴다(AiJobRecovery.sweepStale. 2026-11-29 검토).
     */
    @Transactional
    public boolean failIfUnfinished(Long jobId, String errorCode, String errorMessage) {
        return jobRepository.failUnfinished(jobId, Times.now(), errorCode, errorMessage) == 1;
    }

    /** 재실행용: 상태를 PENDING 으로 되돌리고 다시 실행 이벤트를 낸다. */
    @Transactional
    public void requeue(Long jobId) {
        AiJob job = jobRepository.findById(jobId).orElse(null);
        if (job != null) {
            job.setStatus(JobStatus.PENDING);
            job.setStartedAt(null);
            events.publishEvent(new AiJobSubmitted(job.getId()));
        }
    }

    /** 작업이 접수됐다는 이벤트. */
    public static class AiJobSubmitted {
        private final Long jobId;

        public AiJobSubmitted(Long jobId) {
            this.jobId = jobId;
        }

        public Long getJobId() {
            return jobId;
        }
    }
}
