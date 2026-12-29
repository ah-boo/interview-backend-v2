package com.interview.experienced.generation.service;

import static com.interview.experienced.common.service.ExpStore.s;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.agentconfig.entity.AuditedRow;
import com.interview.briefing.GenRequest;
import com.interview.briefing.GenRequests;
import com.interview.common.Chunks;
import com.interview.common.Times;
import com.interview.experienced.applicant.service.ExperiencedApplicantService;
import com.interview.experienced.attachment.entity.ExpAttachment;
import com.interview.experienced.attachment.service.ExpAttachments;
import com.interview.experienced.common.service.ExpKinds;
import com.interview.experienced.common.service.ExpStore;
import com.interview.experienced.common.service.ExperiencedProperties;
import com.interview.experienced.generation.entity.ExpPreInterviewReport;
import com.interview.experienced.generation.entity.ExpQuestionSet;
import com.interview.experienced.report.service.ExpReportWork;
import com.interview.experienced.schedule.entity.ExpInterviewSchedule;
import com.interview.experienced.schedule.repository.ExpInterviewScheduleRepository;
import com.interview.experienced.sync.service.ExpImporter;
import com.interview.experienced.sync.service.ExperiencedSyncService;

/**
 * 경력 사전 리포트 · 기본 질문을 사람이 누르지 않아도 만드는 규칙(`docs/db-v2/20261204/experienced-db.md` 2절 9번의 1 ~ 3).
 * - 사전 리포트: 유형이 정해진 지원자의 첨부파일이 모두 끝난 상태(추출 완료 · 글자 적음 · 추출 실패 · 받기 실패)가 되면 만든다(까닭 FIRST).
 * - 기본 질문: 유형에 맞는 면접 종류마다 만든다. 면접 일정이 없어도 만든다(2026-12-17. 앞에는 일정이 맞춰진 면접 종류에만 만들었다).
 * - 다시 추출이 끝나 사전 리포트가 쓴 첨부파일(쓰임 · 글)과 지금이 달라졌으면 사전 리포트와 기본 질문을 다시 만든다(까닭 ATTACHMENT_CHANGED).
 *   다시 추출해도 글이 같으면 만들지 않는다. 질문이 잠긴 면접 종류(면접일이 오늘이거나 지났거나 면접을 시작했다)가 하나라도 있으면
 *   사전 리포트와 질문을 모두 그대로 둔다("사전 리포트만 다시 만들기"의 BRIEF_LOCKED 와 같다. 2026-12-16 사용자 결정). 면접위원 묶음은 다시 만들지 않는다.
 * - 사전 리포트나 질문을 만드는 중에 추출이 끝났으면 건너뛰고, 만들기가 끝날 때({@link #generationSettled}) 다시 견준다(2026-12-16).
 * - 유형을 정하지 못한 지원자, 마지막 면접일이 지난 지원자는 아무것도 만들지 않는다.
 * - 불러오기 때는 잠기지 않은 면접의 지금 쓰는 기본 묶음에 빠진 페르소나 묶음(새로 켠 페르소나 · 이 기능 전에 만든 질문)도 만든다
 *   (2026-12-15 사용자 결정 "불러오기 때". 정해진 때의 자동 생성이 없어서. 만들다 실패한 것은 다시 고르지 않는다).
 * - HR면접은 기술면접 뒤에 만든다(2026-12-21 사용자 결정. API 명세 11.3. `app.experienced.hr-after-job`, 기본 true):
 *   HR면접(HR)의 질문(과 면접 종류별 리포트)은 그 지원자의 기술면접(TECH)을 기다리는 동안({@link ExpQuestions.QSet#waitingFor}) 시작하지 않는다.
 *   기술면접의 AI 리포트 작업이 끝나면({@link #previousInterviewSettled}) 만들고, 이미 있으면 잠기지 않았을 때 면접 종류별 리포트부터 다시 만든다
 *   (까닭 PREVIOUS_INTERVIEW). 기다리다 예정한 끝 시각이 지난 것은 다음 불러오기 때 만든다. 사전 리포트의 공통 부분과 기술면접 것은 바로 만든다.
 *   불러오기는 지원자 정보를 먼저, 면접 일정을 나중에 받으므로 그 사이에는 HR면접 것을 미뤄 두었다가({@link #holdForSchedules})
 *   면접 일정 받기가 끝난 뒤에 본다({@link #schedulesSettled}). 사람이 누르는 "다시 만들기"는 이 규칙을 거치지 않는다(바로 만든다).
 * - 언제 만드는가(2026-12-29 사용자 결정): 작업이 스스로 받아 온 것(who 가 SYSTEM)은 바로 만들지 않고 지원자마다 요청 줄(표 ITV_GEN_REQ)을 세워
 *   자동 생성 시간대(`app.briefing.night.*`. 기본 21:00 ~ 06:00)에 한 명씩 만든다({@link #expand}). 신입과 같은 줄에 서서 번갈아 돈다.
 *   사람이 누른 불러오기 · 다시 추출은 바로 줄에 선다(여러 명을 누른 것으로: 한 명을 누른 것보다 뒤, 자동보다 앞).
 *   기술면접이 끝나 만드는 HR면접 것은 바로, 가장 먼저 돈다(다음 면접이 가깝다). 시간대를 껐으면(`app.briefing.night.enabled=false`) 모두 바로 만든다.
 * `app.experienced.generate-on-sync=false` 면 아무것도 스스로 만들지 않는다(화면의 "다시 만들기"만).
 * 부르는 곳: 첨부파일 하나의 받기 · 추출이 끝났을 때({@link ExpAttachments}), 불러오기의 끝({@link ExpImporter} · {@link ExperiencedSyncService}),
 * 면접 뒤 AI 리포트 작업이 끝났을 때({@link ExpReportWork}).
 */
@Component
public class ExpAutoGeneration {

    private final ExpStore store;
    private final ExpQuestions questions;
    private final ExpGeneration generation;
    private final ExperiencedProperties props;
    private final ExpInterviewScheduleRepository scheduleRepository;
    private final ExpPreviousInterviews previousInterviews;
    private final GenRequests requests;
    private final TransactionTemplate tx;
    /** 면접을 끝낸 저장의 afterCommit 안에서 쓴다: 새로 열지 않으면 끝난 트랜잭션에 얹혀 저장되지 않는다. */
    private final TransactionTemplate newTx;
    /** 지원자 정보는 받았지만 면접 일정 받기가 아직 끝나지 않은 불러오기의 수. 0보다 크면 HR면접 것을 시작하지 않는다(일정을 모르면 기다릴지 가를 수 없다). */
    private final AtomicInteger schedulesPending = new AtomicInteger();

    ExpAutoGeneration(ExpStore store, ExpQuestions questions, ExpGeneration generation, ExperiencedProperties props,
            ExpInterviewScheduleRepository scheduleRepository, ExpPreviousInterviews previousInterviews,
            PlatformTransactionManager transactionManager, GenRequests requests) {
        this.store = store;
        this.requests = requests;
        this.questions = questions;
        this.generation = generation;
        this.props = props;
        this.scheduleRepository = scheduleRepository;
        this.previousInterviews = previousInterviews;
        this.tx = new TransactionTemplate(transactionManager);
        this.newTx = new TransactionTemplate(transactionManager);
        this.newTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    /**
     * 불러오기가 지원자 정보 받기를 시작한다(true) · 면접 일정 받기까지 끝냈다(false). 그 사이에는 HR면접 것을 시작하지 않는다(2026-12-21).
     * 이 서버 안에서만 통한다(불러오기와 그 첨부파일 추출은 같은 서버에서 돈다).
     */
    public void holdForSchedules(boolean hold) {
        if (hold) {
            schedulesPending.incrementAndGet();
        } else {
            schedulesPending.decrementAndGet();
        }
    }

    /** 면접 일정 받기까지 끝났다(성공 · 실패): 미뤄 둔 HR면접 것을 본다. 기다리는 것은 그대로 두고, 기다리지 않는 것은 만들기 시작한다. */
    public synchronized void schedulesSettled(final String who, final boolean includeLocked) {
        if (!props.isGenerateOnSync() || !props.isHrAfterJob()) {
            return;
        }
        tx.execute(status -> {
            ExpStore.Snapshot data = store.snapshot();
            ExpQuestions.Ctx ctx = questions.context(data);
            for (ObjectNode row : data.rows(ExpKinds.APPLICANT)) {
                ensure(ctx, row, who, includeLocked, false);
            }
            return null;
        });
    }

    /**
     * 그 면접의 AI 리포트 작업이 끝났다(성공 · 끝내 실패 · 만들지 않음. {@link ExpReportWork}). 짝이 맞은 기술면접(TECH)이면 그 지원자의 HR면접 것을 만든다:
     * 아직 없으면 만들고(까닭 FIRST. 리포트가 실패했으면 앞 면접의 결과 없이), 이미 있으면 잠기지 않았고 실을 리포트가 있을 때
     * 면접 종류별 리포트부터 다시 만든다(까닭 PREVIOUS_INTERVIEW). 잠겼거나(면접일 다음 날부터 · 면접을 시작했다) 만드는 중이면 그대로 둔다.
     */
    public synchronized void previousInterviewSettled(final String interviewKey) {
        if (!props.isGenerateOnSync() || !props.isHrAfterJob()) {
            return;
        }
        newTx.execute(status -> {
            ExpInterviewSchedule schedule = scheduleRepository.findById(interviewKey).orElse(null);
            if (schedule == null || schedule.isDeleted() || !ExpPreviousInterviews.PREVIOUS_KIND.equals(schedule.getInterviewKindCode())
                    || !ExpInterviewSchedule.MATCHED.equals(schedule.getMatchStatus())) {
                return null;
            }
            String applicantId = schedule.getApplicantNumber();
            ExpStore.Snapshot data = store.one(applicantId);
            ObjectNode row = data.applicant(applicantId);
            if (row == null) {
                return null;
            }
            ExpQuestions.Ctx ctx = questions.context(data, Collections.singletonList(applicantId));
            if (!ready(ctx, row)) {
                return null;
            }
            final boolean hasReport = previousInterviews.find(applicantId) != null;
            final List<ExpQuestions.QSet> sets = ctx.setsOf(row);
            // 다음 면접(HR면접)이 가깝다: 서버가 스스로 만드는 것이지만 사람이 한 명을 누른 것처럼 가장 먼저 돈다
            GenRequests.with(new GenRequests.Context(GenRequest.PRIO_ONE, GenRequest.CAUSE_PREVIOUS_INTERVIEW, null), () -> {
                for (ExpQuestions.QSet set : sets) {
                    if (!hrAfterJob(set) || !set.generatable() || set.inFlight() || set.locked || set.waitingFor != null) {
                        continue;
                    }
                    if ("NONE".equals(set.status)) {
                        questions.submit(set, AuditedRow.SYSTEM, ExpQuestionSet.CAUSE_FIRST);
                    } else if (hasReport) {
                        // 면접 종류별 리포트(확인할 점)부터 새로 만들고 질문은 그것으로 만든다
                        questions.submit(set, AuditedRow.SYSTEM, ExpQuestionSet.CAUSE_PREVIOUS_INTERVIEW, true);
                    }
                }
            });
            return null;
        });
    }

    /** 기술면접을 보고 만드는 면접 종류(HR면접)인가. 설정을 껐으면 아니다. */
    private boolean hrAfterJob(ExpQuestions.QSet set) {
        return previousInterviews.applies(set.agent.getInterviewType());
    }

    /**
     * 그 지원자의 첨부파일 하나가 끝났다. who: 불러오기 · 다시 추출을 누른 사람의 사번(작업이면 SYSTEM).
     * 추출 스레드 둘이 같은 지원자의 마지막 파일을 함께 끝내도 한 번만 만들게 차례로 돈다(서버 한 대 안에서).
     */
    public synchronized void attachmentsSettled(final String applicantId, final String who) {
        if (!props.isGenerateOnSync()) {
            return;
        }
        tx.execute(status -> {
            // 그 지원자의 줄만 읽는다(2026-12-16. 파일마다 부르므로 전체를 읽으면 지원자 수의 제곱으로 늘어난다)
            ExpStore.Snapshot data = store.one(applicantId);
            ObjectNode row = data.applicant(applicantId);
            if (row != null) {
                ensure(questions.context(data, Collections.singletonList(applicantId)), row, who, false, false);
            }
            return null;
        });
    }

    /**
     * 그 지원자의 사전 리포트나 질문 만들기가 끝났다(성공 · 실패): 만드는 사이에 첨부파일이 바뀌었으면 다시 만든다(2026-12-16).
     * 바뀐 것만 본다. 아직 만든 적이 없는 질문은 여기서 만들지 않는다("사전 리포트만 다시 만들기"가 질문까지 만들지 않게).
     */
    public synchronized void generationSettled(final String applicantId) {
        if (!props.isGenerateOnSync()) {
            return;
        }
        tx.execute(status -> {
            ExpStore.Snapshot data = store.one(applicantId);
            ObjectNode row = data.applicant(applicantId);
            if (row != null) {
                ExpQuestions.Ctx ctx = questions.context(data, Collections.singletonList(applicantId));
                if (ready(ctx, row) && ctx.reportsOf(applicantId).latest != null) {
                    remakeChanged(ctx, row, AuditedRow.SYSTEM, false);
                }
            }
            return null;
        });
    }

    /** 만들 수 있는 지원자인가: 유형이 있고, 마지막 면접일이 지나지 않았고, 첨부파일이 모두 끝났다. */
    private static boolean ready(ExpQuestions.Ctx ctx, ObjectNode row) {
        String id = s(row, "applicant_id");
        if (s(row, "applicant_type").isEmpty() || ctx.data.closed(id)) {
            return false;
        }
        for (ExpAttachment a : ctx.filesOf(id)) {
            if (a.isBusy()) {
                return false;
            }
        }
        return true;
    }

    /**
     * 첨부파일이 바뀐 사전 리포트와 기본 질문을 다시 만든다. 시작한 줄 수를 돌려준다. dry: 시작하지 않고 세기만 한다.
     * 사전 리포트가 만드는 중이면 아무것도 하지 않는다(끝날 때 다시 온다). 만드는 중인 질문도 건너뛴다(끝날 때 다시 온다).
     */
    private int remakeChanged(ExpQuestions.Ctx ctx, ObjectNode row, String who, boolean dry) {
        String id = s(row, "applicant_id");
        ExpQuestions.Reports reports = ctx.reportsOf(id);
        ExpPreInterviewReport latest = reports.latest;
        List<ExpQuestions.QSet> sets = ctx.setsOf(row);
        if (latest.isInFlight() || ExperiencedApplicantService.anyLocked(sets)) {
            return 0;
        }
        String now = ExpGeneration.signature(ctx.filesOf(id));
        boolean renew = !now.equals(ExpGeneration.signatureOf(ctx.reportFilesOf(latest.getId())));
        int started = 0;
        if (renew) {
            // 가장 최근 사전 리포트가 쓴 첨부파일과 지금이 다르다(다시 추출했다)
            if (!dry) {
                generation.startReport(id, who, ExpQuestionSet.CAUSE_ATTACHMENT_CHANGED);
            }
            started++;
        } else if (!latest.isCurrent()) {
            // 새 첨부파일로 만들기가 실패해 앞의 사전 리포트를 쓰고 있다. 질문을 다시 만들어도 앞의 것으로 만들게 된다
            return 0;
        }
        for (ExpQuestions.QSet set : sets) {
            if (!set.generatable() || set.inFlight() || set.latest == null) {
                continue;
            }
            // 실패한 묶음에는 쓴 사전 리포트가 적히지 않는다. 그것은 바뀐 것으로 세지 않아 되풀이해 만들지 않는다
            String from = questions.questionsReportId(set.latest);
            if (renew || from != null && !now.equals(ExpGeneration.signatureOf(ctx.reportFilesOf(from)))) {
                if (!dry) {
                    questions.submit(set, who, ExpQuestionSet.CAUSE_ATTACHMENT_CHANGED);
                }
                started++;
            }
        }
        return started;
    }

    /**
     * 그 지원자에게 만들어야 할 것을 시작한다(부르는 쪽의 트랜잭션 안에서). 시작한 줄 수를 돌려준다.
     * includeLocked: 만들기 전인 질문은 면접일이 오늘이거나 지났어도 만든다(견본). 다시 추출로 다시 만드는 것에는 쓰지 않는다.
     * fillPersonas: 빠진 페르소나 묶음도 만든다(불러오기 때. 2026-12-15).
     * 작업이 스스로 받아 온 것(who 가 SYSTEM)이고 자동 생성 시간대를 쓰면 시작하지 않는다: 만들 것이 있을 때 지원자 줄을 세우고 0을 돌려준다(2026-12-29).
     * 다만 시간대 밖인데 면접이 오늘이면 다음 시간대를 기다리지 않고 바로 시작한다(기다리면 면접 때 사전 리포트 · 질문이 없다).
     */
    public int ensure(final ExpQuestions.Ctx ctx, final ObjectNode row, final String who, final boolean includeLocked, final boolean fillPersonas) {
        if (requests.nightEnabled() && AuditedRow.SYSTEM.equals(who) && !includeLocked) {
            if (start(ctx, row, who, false, fillPersonas, true) > 0) {
                String cause = fillPersonas ? GenRequest.CAUSE_IMPORT : GenRequest.CAUSE_ATTACHMENT;
                LocalDateTime now = Times.now();
                if (!requests.inNight(now) && interviewToday(ctx, row, now.toLocalDate().toString())) {
                    // 여러 명을 누른 것과 같은 급으로 줄에 선다(서버가 스스로 만드는 다른 조각보다 먼저 돈다)
                    final int[] started = { 0 };
                    GenRequests.with(new GenRequests.Context(GenRequest.PRIO_BULK, cause, null),
                            () -> started[0] = start(ctx, row, who, false, fillPersonas, false));
                    return started[0];
                }
                requests.applicant(GenRequest.EXPERIENCED, null, s(row, "applicant_id"), null, cause, GenRequest.PRIO_AUTO, requests.autoStart(now),
                        AuditedRow.SYSTEM);
            }
            return 0;
        }
        if (AuditedRow.SYSTEM.equals(who)) {
            return start(ctx, row, who, includeLocked, fillPersonas, false);
        }
        // 사람이 누른 불러오기 · 다시 추출: 여러 명의 것이 한꺼번에 온다
        final int[] started = { 0 };
        GenRequests.asBulk(() -> started[0] = start(ctx, row, who, includeLocked, fillPersonas, false));
        return started[0];
    }

    /** 잠기지 않은 면접 가운데 면접일이 오늘인 것이 있는가(지난 면접은 잠겨 있다). */
    private static boolean interviewToday(ExpQuestions.Ctx ctx, ObjectNode row, String today) {
        for (ExpQuestions.QSet set : ctx.setsOf(row)) {
            if (!set.locked && set.interviewDate != null && set.interviewDate.compareTo(today) <= 0) {
                return true;
            }
        }
        return false;
    }

    /**
     * 때가 된 지원자 줄 가운데 먼저 시작할 줄: 다가올 면접이 가장 가까운 지원자(2026-12-29. 신입과 같다). 맞춘 일정이 하나도 없으면 null(들어온 순서).
     * 처음 가져올 때처럼 수백 명이 한꺼번에 서도 면접이 가까운 사람이 뒤로 밀리지 않는다.
     */
    public GenRequest nearest(List<GenRequest> rows) {
        Map<String, GenRequest> byApplicant = new LinkedHashMap<String, GenRequest>();
        for (GenRequest r : rows) {
            if (!byApplicant.containsKey(r.getApplicantNumber())) {
                byApplicant.put(r.getApplicantNumber(), r);
            }
        }
        LocalDateTime from = Times.now().toLocalDate().atStartOfDay();
        GenRequest best = null;
        LocalDateTime bestAt = null;
        for (List<String> part : Chunks.of(byApplicant.keySet())) {
            for (ExpInterviewSchedule schedule : scheduleRepository.findByApplicantNumberInAndDeletedFalse(part)) {
                LocalDateTime at = schedule.getStartAt();
                if (ExpInterviewSchedule.MATCHED.equals(schedule.getMatchStatus()) && !at.isBefore(from) && (bestAt == null || at.isBefore(bestAt))) {
                    best = byApplicant.get(schedule.getApplicantNumber());
                    bestAt = at;
                }
            }
        }
        return best;
    }

    /** 지원자 줄의 차례가 왔다: 그 지원자에게 지금 만들 것을 다시 보고 시작한다. 시작한 줄 수(0 이면 그 사이에 만들 것이 없어졌다). */
    public synchronized int expand(final String applicantId, final boolean fillPersonas) {
        Integer started = tx.execute(status -> {
            ExpStore.Snapshot data = store.one(applicantId);
            ObjectNode row = data.applicant(applicantId);
            return Integer.valueOf(row == null ? 0
                    : start(questions.context(data, Collections.singletonList(applicantId)), row, AuditedRow.SYSTEM, false, fillPersonas, false));
        });
        return started == null ? 0 : started.intValue();
    }

    /** dry: 시작하지 않고 시작할 것이 있는지만 센다(지원자 줄을 세울지 정할 때). */
    private int start(ExpQuestions.Ctx ctx, ObjectNode row, String who, boolean includeLocked, boolean fillPersonas, boolean dry) {
        String id = s(row, "applicant_id");
        if (!ready(ctx, row)) {
            return 0;
        }
        int started = 0;
        ExpPreInterviewReport latest = ctx.reportsOf(id).latest;
        if (latest == null) {
            if (!dry) {
                generation.startReport(id, who, ExpQuestionSet.CAUSE_FIRST);
            }
            started++;
        } else {
            started += remakeChanged(ctx, row, who, dry);
            if (started > 0 && !dry) {
                // 만드는 중이 된 것을 다시 고르지 않게, 방금 시작한 줄까지 다시 읽는다
                ctx = questions.context(ctx.data, Collections.singletonList(id));
            }
        }
        for (ExpQuestions.QSet set : ctx.setsOf(row)) {
            if (!set.generatable() || set.inFlight()) {
                continue;
            }
            if ("NONE".equals(set.status)) {
                // HR면접은 기술면접을 기다리는 동안, 그리고 면접 일정 받기가 끝나기 전에는 시작하지 않는다(2026-12-21)
                if (set.waitingFor != null || (schedulesPending.get() > 0 && hrAfterJob(set))) {
                    continue;
                }
                if (includeLocked || !set.locked) {
                    if (!dry) {
                        questions.submit(set, who, ExpQuestionSet.CAUSE_FIRST);
                    }
                    started++;
                }
            } else if (fillPersonas && !set.locked && set.current != null && set.current.isDone()) {
                started += fillPersonas(set, dry);
            }
        }
        return started;
    }

    /** 그 면접의 지금 쓰는 기본 묶음에 아직 없는 사용 중인 페르소나의 묶음을 만든다(만드는 중 · 실패한 것도 "있다"로 센다). 만든 수. */
    private int fillPersonas(ExpQuestions.QSet set, boolean dry) {
        List<String> enabled = generation.enabledPersonaIds();
        if (enabled.isEmpty()) {
            return 0;
        }
        Set<String> have = generation.personaSetsByBase(set.applicantId).get(set.current.getId());
        List<String> missing = new ArrayList<String>();
        for (String id : enabled) {
            if (have == null || !have.contains(id)) {
                missing.add(id);
            }
        }
        return missing.isEmpty() ? 0 : dry ? missing.size() : generation.startPersonaSets(set.current, missing, Times.now());
    }
}
