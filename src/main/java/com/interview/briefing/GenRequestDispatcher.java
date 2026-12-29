package com.interview.briefing;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.interview.agentconfig.entity.AuditedRow;
import com.interview.common.JobConfig;
import com.interview.common.JobProperties;
import com.interview.common.Times;

import net.javacrumbs.shedlock.core.ClockProvider;
import net.javacrumbs.shedlock.core.LockConfiguration;
import net.javacrumbs.shedlock.core.LockProvider;
import net.javacrumbs.shedlock.core.SimpleLock;

/**
 * 요청 줄(표 `ITV_GEN_REQ`)에서 다음에 돌릴 것을 골라 돌린다(2026-12-29). 서버가 여러 대여도 통틀어 동시에
 * `app.jobs.generation-parallel` 개(기본 1)만 돈다: 줄을 가져갈 때 잠금 표의 잠금({@link #CLAIM_LOCK})을 잠깐 잡고, 살아 있는 서버가
 * 돌리는 줄이 그만큼 있으면 가져가지 않는다(끝낸 서버가 이어서 가져간다. 그 서버가 죽으면 {@link #aliveSeconds}초 뒤 다른 서버가 잇는다).
 *
 * 차례(때가 된 줄 가운데):
 * <ol>
 * <li>조각 줄이 지원자 줄보다 먼저다: 시작한 지원자의 남은 조각을 다 돌린 뒤에 다음 지원자를 시작한다(더 급한 지원자 줄도 기다린다).</li>
 * <li>그 안에서 급한 정도가 높은 것(사람이 한 명을 누른 것 → 여러 명 · 예약 → 서버가 스스로 만드는 것).</li>
 * <li>같은 급의 조각 줄 가운데서는 방금 돌린 줄과 같은 지원자의 남은 줄(사전 리포트 → 면접 종류별 리포트 → 질문을 이어서 끝낸다).</li>
 * <li>그다음은 방금 돌린 쪽이 아닌 구분(신입 · 경력을 번갈아. 한쪽이 길게 쌓여도 다른 쪽이 끝까지 기다리지 않는다).</li>
 * <li>지원자 줄은 맡은 곳이 먼저 시작하자는 줄(면접일이 가까운 지원자), 그다음은 시작할 때 · 들어온 순서.</li>
 * </ol>
 * 지원자 줄은 방금 끝난 조각이 실패였으면 잠깐 쉬었다가 시작한다(app.briefing.night.failure-pause-minutes. Agent 나 모델이 멈췄을 때
 * 남은 지원자를 줄줄이 실패로 만들지 않게). 서버가 스스로 만드는 지원자 줄은 자동 생성 시간대에만 시작한다: 시간대가 끝나면 남은 줄의
 * 시작할 때를 다음 시간대로 미룬다. 이미 펼친 조각은 끝까지 돈다.
 * 줄을 가져가는 것은 조건부 UPDATE 라 한 줄은 한 서버만 돌린다. 방금 돌린 줄(구분 · 지원자)은 서버 메모리에 둔다.
 */
@Component
public class GenRequestDispatcher {

    private static final Logger log = LoggerFactory.getLogger(GenRequestDispatcher.class);
    static final String STUCK = "서버가 멈춰 만들기가 끝나지 않았습니다.";
    /** 줄을 가져갈 때 잡는 잠금의 이름(잠금 표의 한 줄. 주기 작업의 잠금과 같은 표를 쓴다). */
    public static final String CLAIM_LOCK = "generation-claim";
    /** 잠금을 잡은 서버가 죽었을 때 잠금이 풀리는 시간. 잡고 있는 것은 세고 가져가는 동안뿐이다. */
    private static final Duration CLAIM_LOCK_MAX = Duration.ofSeconds(30);
    /** 멈춘 지원자 줄을 다시 세우는 횟수의 상한(펼치다 서버가 죽는 일이 되풀이되면 그만둔다). */
    private static final int MAX_APPLICANT_ATTEMPTS = 3;

    private final GenRequestRepository repository;
    private final Map<String, GenRequestHandler> handlers = new HashMap<String, GenRequestHandler>();
    private final ThreadPoolTaskExecutor executor;
    private final TransactionTemplate tx;
    private final int parallel;
    private final int staleMinutes;
    /** 돌리는 중이라고 적은 지 이 초가 안 된 줄은 살아 있는 서버가 돌리는 것으로 본다(이 서버는 확인할 때마다 새로 적는다). */
    private final long aliveSeconds;
    private final LockProvider lockProvider;
    private final GenRequests requests;
    private final int failurePauseMinutes;
    /** 이 서버에서 가장 최근에 끝난 조각이 실패(다시 시도 기다림 포함)였으면 그때. 성공하면 지운다. */
    private volatile LocalDateTime lastFailureAt;
    /** 줄을 비우라고 맡겼지만 아직 시작하지 않은 일의 수(같은 일을 겹쳐 맡기지 않게). */
    private final AtomicInteger waitingDrains = new AtomicInteger();
    /** 이 서버가 지금 돌리는 줄. */
    private final Set<String> runningHere = ConcurrentHashMap.newKeySet();
    /** 돌리는 도중에 "다시 돌려라"가 온 줄: 끝나면 기다리는 줄로 되돌린다. */
    private final Set<String> again = ConcurrentHashMap.newKeySet();
    private volatile String lastTrack;
    private volatile String lastApplicant;
    /** 끝난 줄의 결과를 적는 것과 "다시 돌려라"를 받는 것이 엇갈리지 않게 한다. */
    private final Object finishLock = new Object();

    GenRequestDispatcher(GenRequestRepository repository, List<GenRequestHandler> handlers,
            @Qualifier(JobConfig.GENERATION_EXECUTOR) ThreadPoolTaskExecutor executor, JobProperties props,
            PlatformTransactionManager transactionManager, GenRequests requests, LockProvider lockProvider,
            @Value("${app.briefing.night.failure-pause-minutes:10}") int failurePauseMinutes,
            @Value("${app.jobs.request-poll-millis:15000}") long pollMillis) {
        this.repository = repository;
        for (GenRequestHandler handler : handlers) {
            this.handlers.put(handler.track(), handler);
        }
        this.executor = executor;
        this.tx = new TransactionTemplate(transactionManager);
        this.parallel = Math.max(1, props.getGenerationParallel());
        this.staleMinutes = Math.max(1, props.getRequestStaleMinutes());
        this.requests = requests;
        this.lockProvider = lockProvider;
        this.failurePauseMinutes = failurePauseMinutes;
        // 확인을 몇 번 놓쳐도 죽은 것으로 보지 않게 넉넉히 잡는다
        this.aliveSeconds = Math.max(120L, pollMillis * 4 / 1000);
    }

    /** 줄에 돌릴 것이 생겼다: 비우는 일을 맡긴다(이미 맡겨 두었으면 그 일이 함께 가져간다). */
    public void wake() {
        if (waitingDrains.get() >= parallel) {
            return;
        }
        waitingDrains.incrementAndGet();
        try {
            executor.execute(new Runnable() {
                @Override
                public void run() {
                    drain();
                }
            });
        } catch (RuntimeException e) {
            waitingDrains.decrementAndGet();
            log.warn("요청 줄을 비우는 일을 맡기지 못했습니다. 다음 확인 때 다시 봅니다.", e);
        }
    }

    /** 도는 때는 scheduler.Schedules 에 적혀 있다: 이 서버가 돌리는 줄의 시각을 새로 적고, 멈춘 줄을 끝내고, 때가 된 줄을 돌린다. */
    public void poll() {
        try {
            final LocalDateTime now = Times.now();
            for (final String id : runningHere) {
                tx.execute(status -> Integer.valueOf(repository.keepAlive(id, now)));
            }
            tx.execute(status -> {
                for (GenRequest row : repository.findByStatusAndLastAttemptedAtLessThanAndDeletedFalse(GenRequest.RUNNING,
                        now.minusMinutes(staleMinutes))) {
                    if (runningHere.contains(row.getId())) {
                        continue;
                    }
                    if (GenRequest.APPLICANT.equals(row.getRequestType()) && row.getAttemptCount().intValue() < MAX_APPLICANT_ATTEMPTS) {
                        // 펼치다 서버가 멈춘 지원자 줄: 다시 볼 곳이 없으므로 줄에 다시 세운다(펼치기는 한 트랜잭션이라 반만 된 것이 없다)
                        row.setStatus(GenRequest.PENDING);
                        row.touch(AuditedRow.SYSTEM, now);
                        repository.save(row);
                    } else {
                        end(row, GenRequest.FAILED, STUCK, now);
                    }
                }
                // 다시 시도할 때가 한참 지났는데 그대로인 줄: 결과 줄이 지워졌거나 새 줄로 바뀌어 다시 돌릴 일이 없어진 것이다
                for (GenRequest row : repository.findByStatusAndStartAtLessThanAndDeletedFalse(GenRequest.RETRY, now.minusMinutes(staleMinutes))) {
                    end(row, GenRequest.FAILED, row.getFailureReason(), now);
                }
                // 자동 생성 시간대가 끝났다: 아직 시작하지 않은 자동 지원자 줄을 다음 시간대로 미룬다
                if (requests.nightEnabled() && !requests.inNight(now)) {
                    repository.postpone(Integer.valueOf(GenRequest.PRIO_AUTO), requests.autoStart(now), now);
                }
                return null;
            });
        } catch (RuntimeException e) {
            log.warn("요청 줄 확인에 실패했습니다. 다음 차례에 다시 봅니다.", e);
        }
        // 정리가 실패해도 때가 된 줄은 돌린다
        wake();
    }

    /** 이 서버가 그 줄을 돌리는 중이면 끝난 뒤 한 번 더 돌리게 하고 true. */
    boolean runAgain(String id) {
        synchronized (finishLock) {
            if (!runningHere.contains(id)) {
                return false;
            }
            again.add(id);
            return true;
        }
    }

    /**
     * 그때(now) 돌 차례인 줄 하나를 부른 스레드에서 돌린다(끝날 때까지 돌아오지 않는다). 돌렸으면 true.
     * 시작할 때가 아직 먼 줄(예약 · 저녁 자동 생성)을 그때로 가서 돌려 볼 때 쓴다(테스트).
     */
    public boolean runNext(LocalDateTime now) {
        GenRequest next = claimNext(now);
        if (next == null) {
            return false;
        }
        runOne(next);
        return true;
    }

    private void drain() {
        waitingDrains.decrementAndGet();
        try {
            GenRequest next;
            while ((next = claimNext(Times.now())) != null) {
                runOne(next);
            }
        } catch (RuntimeException e) {
            log.error("요청 줄을 돌리다 오류가 났습니다. 다음 확인 때 이어서 돌립니다.", e);
        }
    }

    /** 다음에 돌릴 줄 하나를 가져간다. 없으면 null. */
    GenRequest claimNext(final LocalDateTime now) {
        if (pick(now) == null) {
            return null; // 돌릴 것이 없으면 잠금을 잡지 않는다
        }
        SimpleLock lock = claimLock();
        if (lock == null) {
            return null; // 다른 서버가 오래 잡고 있다: 다음 확인 때 다시 본다
        }
        try {
            // 서버를 통틀어 한 번에 parallel 개만: 살아 있는 서버가 돌리는 줄이 그만큼 있으면 가져가지 않는다(끝낸 쪽이 이어서 가져간다)
            long running = repository.countByStatusAndLastAttemptedAtBetweenAndDeletedFalse(GenRequest.RUNNING, now.minusSeconds(aliveSeconds),
                    now.plusSeconds(aliveSeconds));
            for (int tries = 0; tries < 10; tries++) {
                final GenRequest picked = running >= parallel ? pickBound(now) : pick(now);
                if (picked == null) {
                    return null;
                }
                Integer claimed = tx.execute(status -> Integer.valueOf(repository.claim(picked.getId(), now)));
                if (claimed != null && claimed.intValue() == 1) {
                    return repository.findById(picked.getId()).orElse(null);
                }
            }
            return null;
        } finally {
            lock.unlock();
        }
    }

    /**
     * 다른 서버가 줄을 돌리는 동안에도 가져갈 줄: 고른 질문만 다시 만들기(고른 ID 가 요청을 받은 서버의 메모리에 있어 그 서버만 돌릴 수 있다).
     * 기다리게 하면 줄을 돌리는 서버가 줄을 다 비울 때까지 차례가 오지 않고, 그사이 멈춘 것으로 처리된다. 이것만은 서버를 통틀어 둘이 될 수 있다.
     */
    private GenRequest pickBound(LocalDateTime now) {
        for (GenRequest row : repository.findByStatusAndStartAtLessThanEqualAndRequestTypeAndDeletedFalseOrderByPriorityAscStartAtAscCreatedAtAscIdAsc(
                GenRequest.PENDING, now, GenRequest.SELECTED)) {
            if (!runningHere.isEmpty()) {
                return null; // 이 서버가 돌리는 중이면 끝난 뒤 차례대로 돈다
            }
            if (runnable(row, now)) {
                return row;
            }
        }
        return null;
    }

    /** 줄을 가져가는 잠금을 잡는다. 다른 서버(또는 이 서버의 다른 스레드)가 가져가는 잠깐을 기다린다. 못 잡으면 null. */
    private SimpleLock claimLock() {
        for (int tries = 0; tries < 50; tries++) {
            Optional<SimpleLock> lock = lockProvider.lock(new LockConfiguration(ClockProvider.now(), CLAIM_LOCK, CLAIM_LOCK_MAX, Duration.ZERO));
            if (lock.isPresent()) {
                return lock.get();
            }
            try {
                Thread.sleep(20);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return null;
            }
        }
        return null;
    }

    /** 차례 규칙대로 고른다(가져가지는 않는다). */
    GenRequest pick(LocalDateTime now) {
        GenRequest first = null;
        for (GenRequest row : repository.findDue(now, PageRequest.of(0, 50))) {
            if (runnable(row, now)) {
                first = row;
                break;
            }
        }
        if (first == null) {
            return null;
        }
        Integer priority = first.getPriority();
        boolean applicantRow = GenRequest.APPLICANT.equals(first.getRequestType());
        String track = lastTrack;
        String applicant = lastApplicant;
        if (!applicantRow && track != null && applicant != null) {
            GenRequest same = repository
                    .findFirstByStatusAndStartAtLessThanEqualAndPriorityAndTrackAndApplicantNumberAndRequestTypeNotAndDeletedFalseOrderByCreatedAtAscIdAsc(
                            GenRequest.PENDING, now, priority, track, applicant, GenRequest.APPLICANT);
            if (same != null && runnable(same, now)) {
                return same;
            }
        }
        if (track != null && track.equals(first.getTrack())) {
            GenRequest other = applicantRow
                    ? repository
                            .findFirstByStatusAndStartAtLessThanEqualAndPriorityAndTrackNotAndRequestTypeAndDeletedFalseOrderByStartAtAscCreatedAtAscIdAsc(
                                    GenRequest.PENDING, now, priority, track, GenRequest.APPLICANT)
                    : repository
                            .findFirstByStatusAndStartAtLessThanEqualAndPriorityAndTrackNotAndRequestTypeNotAndDeletedFalseOrderByStartAtAscCreatedAtAscIdAsc(
                                    GenRequest.PENDING, now, priority, track, GenRequest.APPLICANT);
            if (other != null && runnable(other, now)) {
                return applicantRow ? prefer(other, now) : other;
            }
        }
        return applicantRow ? prefer(first, now) : first;
    }

    /** 지원자 줄을 시작할 차례다: 그 구분 · 그 급의 때가 된 지원자 줄 가운데 맡은 곳이 먼저 시작하자는 줄(신입은 면접일이 가까운 지원자). */
    private GenRequest prefer(GenRequest picked, LocalDateTime now) {
        GenRequestHandler handler = handlers.get(picked.getTrack());
        if (handler == null) {
            return picked;
        }
        java.util.List<GenRequest> due = repository
                .findByStatusAndStartAtLessThanEqualAndPriorityAndTrackAndRequestTypeAndDeletedFalseOrderByStartAtAscCreatedAtAscIdAsc(
                        GenRequest.PENDING, now, picked.getPriority(), picked.getTrack(), GenRequest.APPLICANT);
        GenRequest chosen = due.size() < 2 ? null : handler.prefer(due);
        return chosen == null ? picked : chosen;
    }

    private boolean runnable(GenRequest row, LocalDateTime now) {
        if (GenRequest.APPLICANT.equals(row.getRequestType())) {
            // 서버가 스스로 만드는 지원자 줄은 자동 생성 시간대 안에서만 시작한다(시간대가 끝난 직후, 미루기 전에 집히지 않게)
            if (row.getPriority().intValue() == GenRequest.PRIO_AUTO && requests.nightEnabled() && !requests.inNight(now)) {
                return false;
            }
            LocalDateTime failedAt = lastFailureAt;
            if (failedAt != null && Duration.between(failedAt, now).toMinutes() < failurePauseMinutes) {
                return false;
            }
        }
        GenRequestHandler handler = handlers.get(row.getTrack());
        // 맡을 곳이 없는 줄은 가져가서 끝낸다(줄에 남아 뒤의 것을 막지 않게)
        return handler == null || handler.canRun(row);
    }

    private void runOne(final GenRequest row) {
        final GenRequestHandler handler = handlers.get(row.getTrack());
        final String group = row.getGroupId() == null ? row.getId() : row.getGroupId();
        runningHere.add(row.getId());
        // 무엇이 언제 돌았는지 로그로도 남긴다(지원자 번호는 적지 않는다. 묶음 = 이 줄을 낳은 지원자 줄)
        log.info("생성 요청 시작: {} {} {} 급 {} 까닭 {} 묶음 {}", row.getId(), row.getTrack(), row.getRequestType(), row.getPriority(), row.getCause(), group);
        lastTrack = row.getTrack();
        lastApplicant = row.getApplicantNumber();
        String error = null;
        final GenRequestHandler.Outcome[] outcome = { null };
        try {
            if (handler == null) {
                error = "이 요청을 맡을 곳이 없습니다: " + row.getTrack();
            } else {
                GenRequests.with(new GenRequests.Context(row.getPriority().intValue(), row.getCause(), group), new Runnable() {
                    @Override
                    public void run() {
                        outcome[0] = handler.run(row);
                    }
                });
            }
        } catch (RuntimeException e) {
            log.error("요청 줄을 돌리다 오류가 났습니다: {}", row.getId(), e);
            error = e.getMessage() == null ? "만들지 못했습니다." : e.getMessage();
        } finally {
            synchronized (finishLock) {
                try {
                    finish(row.getId(), outcome[0], error);
                } catch (RuntimeException e) {
                    log.error("요청 줄의 결과를 적지 못했습니다(멈춘 줄 확인이 끝낸다): {}", row.getId(), e);
                } finally {
                    again.remove(row.getId());
                    runningHere.remove(row.getId());
                    log.info("생성 요청 끝: {} {}", row.getId(), error != null ? "오류" : outcome[0] == null ? "결과 없음" : outcome[0].status);
                }
            }
        }
    }

    /** 돌린 줄에 결과를 적는다: 결과 줄의 상태를 옮겨 적는다. */
    private void finish(final String id, final GenRequestHandler.Outcome outcome, final String error) {
        tx.execute(status -> {
            GenRequest row = repository.findById(id).orElse(null);
            if (row == null || !GenRequest.RUNNING.equals(row.getStatus())) {
                return null;
            }
            LocalDateTime now = Times.now();
            if ((error != null || outcome == null) && !again.contains(id)) {
                end(row, GenRequest.FAILED, error == null ? "만들지 못했습니다." : error, now);
                return null;
            }
            if (outcome != null && !GenRequest.APPLICANT.equals(row.getRequestType())) {
                boolean failed = GenRequest.RETRY.equals(outcome.status) || GenRequest.FAILED.equals(outcome.status);
                if (failed) {
                    lastFailureAt = now;
                } else if (GenRequest.SUCCEEDED.equals(outcome.status)) {
                    lastFailureAt = null;
                }
            }
            if (again.contains(id)) {
                row.setStatus(GenRequest.PENDING);
                row.setStartAt(now);
                row.touch(AuditedRow.SYSTEM, now);
                repository.save(row);
                return null;
            }
            if (GenRequest.RETRY.equals(outcome.status)) {
                row.setStatus(GenRequest.RETRY);
                row.setStartAt(outcome.retryAt == null ? now : outcome.retryAt);
                row.setFailureReason(cut(outcome.reason));
                row.touch(AuditedRow.SYSTEM, now);
                repository.save(row);
                return null;
            }
            end(row, outcome.status, outcome.reason, now);
            return null;
        });
    }

    private void end(GenRequest row, String status, String reason, LocalDateTime now) {
        row.setStatus(status);
        row.setFailureReason(cut(reason));
        row.setEndedAt(now);
        row.touch(AuditedRow.SYSTEM, now);
        repository.save(row);
    }

    private static String cut(String s) {
        // 까닭은 화면에 보이는 짧은 글이다(결과 표의 칸도 1,000자). 넘치는 것은 서버가 붙인 오류 글뿐이다
        return s == null || s.length() <= 1000 ? s : s.substring(0, 1000);
    }
}
