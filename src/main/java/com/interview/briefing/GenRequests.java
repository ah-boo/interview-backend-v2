package com.interview.briefing;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.interview.agentconfig.entity.AuditedRow;
import com.interview.common.Times;

/**
 * 사전 리포트 · 질문 만들기의 요청을 줄(표 `ITV_GEN_REQ`)에 세운다(2026-12-29). 만드는 곳(신입 · 경력)은 여기에 줄만 넣고,
 * 언제 무엇부터 돌릴지는 {@link GenRequestDispatcher} 가 정한다.
 */
@Component
public class GenRequests {

    static final List<String> LIVE = Arrays.asList(GenRequest.PENDING, GenRequest.RUNNING, GenRequest.RETRY);
    private static final List<String> QUEUED = Arrays.asList(GenRequest.PENDING, GenRequest.RUNNING);

    /** 지금 이 스레드가 넣는 줄의 급한 정도 · 들어온 길 · 낳은 줄. 없으면 줄을 만든 사람으로 정한다(SYSTEM 이면 자동, 아니면 한 명을 누른 것). */
    private static final ThreadLocal<Context> CURRENT = new ThreadLocal<Context>();

    private final GenRequestRepository repository;
    private final GenRequestDispatcher dispatcher;
    private final TransactionTemplate tx;
    private final TransactionTemplate newTx;
    private final boolean nightEnabled;
    private final LocalTime nightStart;
    private final LocalTime nightEnd;

    GenRequests(GenRequestRepository repository, @Lazy GenRequestDispatcher dispatcher, PlatformTransactionManager transactionManager,
            @Value("${app.briefing.night.enabled:false}") boolean nightEnabled, @Value("${app.briefing.night.start:21:00}") String nightStart,
            @Value("${app.briefing.night.end:06:00}") String nightEnd) {
        this.repository = repository;
        this.dispatcher = dispatcher;
        this.tx = new TransactionTemplate(transactionManager);
        // 조각 줄은 커밋 뒤(afterCommit)에 넣는다: 늘 새 트랜잭션으로 넣어야 저장된다(끝난 트랜잭션에 끼면 저장되지 않는다)
        this.newTx = new TransactionTemplate(transactionManager);
        this.newTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.nightEnabled = nightEnabled;
        this.nightStart = LocalTime.parse(nightStart);
        this.nightEnd = LocalTime.parse(nightEnd);
    }

    /** 넣는 줄에 물려줄 것. */
    public static final class Context {
        final int priority;
        final String cause;
        final String groupId;

        public Context(int priority, String cause, String groupId) {
            this.priority = priority;
            this.cause = cause;
            this.groupId = groupId;
        }
    }

    public static Context current() {
        return CURRENT.get();
    }

    /** context 로 work 를 돌린다(그 안에서 넣는 줄이 context 를 물려받는다). context 가 null 이면 물려줄 것 없이 돌린다. */
    public static void with(Context context, Runnable work) {
        Context before = CURRENT.get();
        if (context == null) {
            CURRENT.remove();
        } else {
            CURRENT.set(context);
        }
        try {
            work.run();
        } finally {
            if (before == null) {
                CURRENT.remove();
            } else {
                CURRENT.set(before);
            }
        }
    }

    /** 여러 명을 한꺼번에 누른 것으로 work 를 돌린다(한 명을 누른 것보다 뒤, 서버가 스스로 만드는 것보다 앞). */
    public static void asBulk(Runnable work) {
        with(new Context(GenRequest.PRIO_BULK, GenRequest.CAUSE_BULK, null), work);
    }

    // ---- 자동 생성 시간대(app.briefing.night.*. 기본 21:00 ~ 06:00) ----

    /** 서버가 스스로 만드는 것을 시간대에만 돌리는가. 꺼져 있으면 신입은 스스로 만들지 않고, 경력은 가져온 뒤 바로 만든다(앞과 같다). */
    public boolean nightEnabled() {
        return nightEnabled;
    }

    public boolean inNight(LocalDateTime now) {
        return BriefingNightBatch.inWindow(now.toLocalTime(), nightStart, nightEnd);
    }

    /**
     * 서버가 스스로 만드는 지원자 줄의 시작할 때: 지금이 시간대 안이면 이번 시간대의 시작(바로 돈다), 밖이면 다음 시간대의 시작.
     * 같은 시간대의 줄은 시작할 때가 같아서 넣은 순서(면접일이 가까운 순)대로 돈다.
     */
    public LocalDateTime autoStart(LocalDateTime now) {
        LocalDateTime last = BriefingNightBatch.lastWindowStart(now, nightStart);
        return inNight(now) ? last : last.plusDays(1);
    }

    // ---- 조각 줄 ----

    /**
     * 결과 줄 하나(사전 리포트 · 면접 종류별 리포트 · 질문 묶음)를 만드는 일을 줄에 세운다. who: 그 결과 줄을 만든 사람(모르면 null).
     * 그 결과 줄의 일이 이미 기다리고 있으면 아무것도 하지 않는다. 다시 시도를 기다리던 줄이면 지금 돌릴 줄로 바꾼다.
     * 이 서버가 지금 돌리고 있으면 끝난 뒤 한 번 더 돌린다(돌리는 도중에 "다시 돌려라"가 온 것이다).
     */
    public void piece(final String track, final String type, final String targetId, final String recruitmentId, final String applicantNo,
            final String who) {
        final Context context = CURRENT.get();
        newTx.execute(status -> {
            LocalDateTime now = Times.now();
            List<GenRequest> live = repository.findByTargetIdAndStatusInAndDeletedFalseOrderByCreatedAtDescIdDesc(targetId, LIVE);
            if (!live.isEmpty()) {
                GenRequest row = live.get(0);
                if (GenRequest.PENDING.equals(row.getStatus())) {
                    return null;
                }
                if (GenRequest.RETRY.equals(row.getStatus())) {
                    row.setStatus(GenRequest.PENDING);
                    row.setStartAt(now);
                    row.touch(AuditedRow.SYSTEM, now);
                    repository.save(row);
                    return null;
                }
                if (dispatcher.runAgain(row.getId())) {
                    return null;
                }
                // 다른 서버가 돌리는 중이다: 새 줄을 세운다. 그 줄이 끝난 뒤에야 차례가 온다(서버를 통틀어 한 번에 하나).
                // 그때 결과 줄의 상태를 보고 할 것이 없으면 바로 끝난다
            }
            boolean system = who == null || AuditedRow.SYSTEM.equals(who);
            GenRequest row = new GenRequest();
            row.setTrack(track);
            row.setRequestType(type);
            row.setTargetId(targetId);
            row.setRecruitmentId(recruitmentId);
            row.setApplicantNumber(applicantNo);
            row.setPriority(Integer.valueOf(context != null ? context.priority : system ? GenRequest.PRIO_AUTO : GenRequest.PRIO_ONE));
            row.setCause(context != null ? context.cause : system ? GenRequest.CAUSE_AUTO : GenRequest.CAUSE_MANUAL);
            row.setGroupId(context == null ? null : context.groupId);
            row.setStartAt(now);
            row.stamp(who == null ? AuditedRow.SYSTEM : who, now);
            repository.save(row);
            return null;
        });
        dispatcher.wake();
    }

    /** 그 구분에서 기다리거나 돌리는 중인 조각 줄의 결과 줄 ID(멈춘 줄을 가릴 때: 줄에 서 있는 것은 멈춘 것이 아니다). */
    public Set<String> queuedTargets(String track) {
        Set<String> ids = new HashSet<String>();
        for (GenRequest row : repository.findByTrackAndStatusInAndDeletedFalse(track, QUEUED)) {
            if (row.getTargetId() != null) {
                ids.add(row.getTargetId());
            }
        }
        return ids;
    }

    // ---- 지원자 줄 ----

    /**
     * 지원자 한 명의 만들기를 줄에 세운다(부르는 쪽의 트랜잭션에 함께 들어간다). startAt 부터 돌 수 있고, 차례가 오면 그때 만들 것을 다시 본다.
     * kind: 그 면접 종류만(모두면 null). 같은 지원자 · 같은 길 · 같은 면접 종류의 줄이 이미 기다리고 있으면 넣지 않는다. 넣었으면 true.
     */
    public boolean applicant(final String track, final String recruitmentId, final String applicantNo, final String kind, final String cause,
            final int priority, final LocalDateTime startAt, final String who) {
        Boolean added = tx.execute(status -> {
            for (GenRequest row : repository.findByTrackAndApplicantNumberAndRequestTypeAndStatusAndDeletedFalse(track, applicantNo,
                    GenRequest.APPLICANT, GenRequest.PENDING)) {
                if (cause.equals(row.getCause()) && same(recruitmentId, row.getRecruitmentId()) && same(kind, row.getInterviewKindCode())) {
                    return Boolean.FALSE;
                }
            }
            LocalDateTime now = Times.now();
            GenRequest row = new GenRequest();
            row.setTrack(track);
            row.setRequestType(GenRequest.APPLICANT);
            row.setRecruitmentId(recruitmentId);
            row.setApplicantNumber(applicantNo);
            row.setInterviewKindCode(kind);
            row.setPriority(Integer.valueOf(priority));
            row.setCause(cause);
            row.setStartAt(startAt);
            row.stamp(who == null ? AuditedRow.SYSTEM : who, now);
            repository.save(row);
            return Boolean.TRUE;
        });
        if (Boolean.TRUE.equals(added)) {
            wakeAfterCommit();
        }
        return Boolean.TRUE.equals(added);
    }

    /**
     * 그 시즌에서 그 길로 들어와 아직 차례를 다 받지 않은 지원자 줄: 기다리는 줄과 지금 펼치는 중인 줄(가져갔지만 접수가 아직 끝나지 않았다).
     * kind 를 주면 그 면접 종류의 것만(null 이면 모두). 예약 보기 · "차례로 만드는 중"이 이것을 읽는다.
     */
    public List<GenRequest> pendingApplicants(String track, String recruitmentId, String cause, String kind) {
        List<GenRequest> out = new ArrayList<GenRequest>();
        for (GenRequest row : repository.findByTrackAndRecruitmentIdAndRequestTypeAndCauseAndStatusInAndDeletedFalse(track, recruitmentId,
                GenRequest.APPLICANT, cause, QUEUED)) {
            if (kind == null || kind.equals(row.getInterviewKindCode())) {
                out.add(row);
            }
        }
        return out;
    }

    /** 그 길로 들어와 아직 기다리는 지원자 줄이 하나라도 있는가(모든 구분 · 시즌). */
    public boolean anyPendingApplicant(String track, String recruitmentId, String cause) {
        return repository.existsByTrackAndRecruitmentIdAndRequestTypeAndCauseAndStatusAndDeletedFalse(track, recruitmentId, GenRequest.APPLICANT,
                cause, GenRequest.PENDING);
    }

    /** 기다리는 줄 하나를 그만둔다. 그 사이에 줄을 꺼내는 곳이 가져갔으면 false 이고 그 줄은 그대로 돈다. */
    public boolean skip(final GenRequest row, final String reason, final String who) {
        Integer n = tx.execute(status -> Integer.valueOf(repository.skipPending(row.getId(), reason, who == null ? AuditedRow.SYSTEM : who, Times.now())));
        return n != null && n.intValue() == 1;
    }

    /** 그 길로 들어와 기다리는 지원자 줄을 모두 그만둔다. 그만둔 줄 수. */
    public int skipAll(final String cause, final String reason) {
        Integer n = tx.execute(status -> Integer.valueOf(repository.skipPendingByCause(cause, reason, Times.now())));
        return n == null ? 0 : n.intValue();
    }

    /**
     * 기다리는 지원자 줄을 그만둔다(취소 · 마감 · 다시 누름. 부르는 쪽의 트랜잭션에 함께 들어간다). 이미 펼친 것은 그대로 돈다. 그만둔 줄 수.
     * cause 가 null 이면 모든 길, kind 가 null 이면 모든 면접 종류.
     */
    public int cancelApplicants(final String track, final String recruitmentId, final String cause, final String kind, final String who) {
        Integer n = tx.execute(status -> {
            int count = 0;
            List<GenRequest> rows = cause == null
                    ? repository.findByTrackAndRecruitmentIdAndRequestTypeAndStatusAndDeletedFalse(track, recruitmentId, GenRequest.APPLICANT,
                            GenRequest.PENDING)
                    : pendingApplicants(track, recruitmentId, cause, kind);
            for (GenRequest row : rows) {
                // 이미 펼치는 중인 줄은 그대로 돈다(읽은 뒤에 가져간 줄도: 조건을 달아 바꾼다)
                if (GenRequest.PENDING.equals(row.getStatus()) && skip(row, "취소했습니다.", who)) {
                    count++;
                }
            }
            return Integer.valueOf(count);
        });
        return n == null ? 0 : n.intValue();
    }

    private void wakeAfterCommit() {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            dispatcher.wake();
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                dispatcher.wake();
            }
        });
    }

    private static boolean same(String a, String b) {
        return a == null ? b == null : a.equals(b);
    }
}
