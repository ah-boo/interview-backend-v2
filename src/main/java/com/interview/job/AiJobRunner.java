package com.interview.job;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import com.interview.agent.AgentException;

/**
 * 접수된 AI 작업을 스레드풀에서 실행한다.
 * PENDING → RUNNING → (handler.handle) → SUCCEEDED | FAILED → handler.onFinished
 */
@Component
public class AiJobRunner {

    private static final Logger log = LoggerFactory.getLogger(AiJobRunner.class);
    /** Agent 오류가 아닌 실패(JOB_FAILED)일 때 작업에 남기는 글. 화면에 그대로 나간다. */
    static final String JOB_FAILED_MESSAGE = "작업을 끝내지 못했습니다. 잠시 뒤 다시 시도해 주세요.";

    private final AiJobService jobService;
    private final Map<JobType, AiJobHandler> handlers = new EnumMap<JobType, AiJobHandler>(JobType.class);

    public AiJobRunner(AiJobService jobService, List<AiJobHandler> handlerList) {
        this.jobService = jobService;
        for (AiJobHandler h : handlerList) {
            handlers.put(h.type(), h);
        }
    }

    /** 작업을 접수한 트랜잭션이 커밋된 뒤에 실행된다(트랜잭션 밖에서 접수됐으면 바로). */
    @Async(JobConfig.EXECUTOR)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onSubmitted(AiJobService.AiJobSubmitted event) {
        run(event.getJobId());
    }

    public void run(Long jobId) {
        AiJob job = jobService.markRunning(jobId);
        if (job == null) {
            return;
        }
        AiJobHandler handler = handlers.get(job.getType());
        boolean success = false;
        try {
            if (handler == null) {
                throw new IllegalStateException("실행기가 없는 작업 유형입니다: " + job.getType());
            }
            handler.handle(job);
            jobService.markSucceeded(jobId);
            success = true;
        } catch (AgentException e) {
            log.warn("AI 작업 실패 jobId={} type={} code={} message={}", jobId, job.getType(), e.getCode(), e.getMessage());
            jobService.markFailed(jobId, e.getCode(), e.getMessage());
        } catch (Exception e) {
            // 예외의 글(SQL, 제약 이름이 들어갈 수 있다)은 작업 조회 응답으로 로그인한 누구에게나 나가므로 저장하지 않는다(2026-11-29 검토).
            // 로그에도 글은 남기지 않고(지원자 정보가 섞일 수 있다) 예외 종류와 난 자리만 남긴다.
            log.error("AI 작업 실패 jobId={} type={} 예외={}", jobId, job.getType(), describe(e));
            jobService.markFailed(jobId, "JOB_FAILED", JOB_FAILED_MESSAGE);
        }
        if (handler != null) {
            try {
                handler.onFinished(job, success);
            } catch (Exception e) {
                log.error("AI 작업 후처리 실패 jobId={}", jobId, e);
            }
        }
    }

    /** 예외와 그 원인들의 종류, 우리 코드에서 난 자리(클래스.메서드:줄). 예외의 글은 넣지 않는다. */
    static String describe(Throwable e) {
        StringBuilder sb = new StringBuilder();
        int depth = 0;
        for (Throwable t = e; t != null && depth < 6; t = t.getCause(), depth++) {
            if (sb.length() > 0) {
                sb.append(" <- ");
            }
            sb.append(t.getClass().getName());
            for (StackTraceElement el : t.getStackTrace()) {
                if (el.getClassName().startsWith("com.interview.")) {
                    sb.append(" at ").append(el.getClassName()).append('.').append(el.getMethodName()).append(':').append(el.getLineNumber());
                    break;
                }
            }
        }
        return sb.toString();
    }

    public AiJobHandler handlerOf(JobType type) {
        return handlers.get(type);
    }
}
