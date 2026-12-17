package com.interview.experienced;

import static com.interview.experienced.ExpStore.s;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.agentconfig.AuditedRow;
import com.interview.common.Times;

/**
 * 경력 사전 리포트 · 기본 질문을 사람이 누르지 않아도 만드는 규칙(`docs/db-v2/20261204/experienced-db.md` 2절 9번의 1 ~ 3).
 * - 사전 리포트: 유형이 정해진 지원자의 첨부파일이 모두 끝난 상태(추출 완료 · 글자 적음 · 추출 실패 · 받기 실패)가 되면 만든다(까닭 FIRST).
 * - 기본 질문: 면접 일정이 맞춰진(MATCHED) 면접 종류에만 만든다. 일정이 나중에 맞춰지면 그때(불러오기 끝에) 만든다.
 * - 다시 추출이 끝나 사전 리포트가 쓴 첨부파일(쓰임 · 글)과 지금이 달라졌으면 사전 리포트와 기본 질문을 다시 만든다(까닭 ATTACHMENT_CHANGED).
 *   다시 추출해도 글이 같으면 만들지 않는다. 질문이 잠긴 면접 종류(면접일이 오늘이거나 지났거나 면접을 시작했다)가 하나라도 있으면
 *   사전 리포트와 질문을 모두 그대로 둔다("사전 리포트만 다시 만들기"의 BRIEF_LOCKED 와 같다. 2026-12-16 사용자 결정). 면접위원 묶음은 다시 만들지 않는다.
 * - 사전 리포트나 질문을 만드는 중에 추출이 끝났으면 건너뛰고, 만들기가 끝날 때({@link #generationSettled}) 다시 견준다(2026-12-16).
 * - 유형을 정하지 못한 지원자, 마지막 면접일이 지난 지원자는 아무것도 만들지 않는다.
 * - 불러오기 때는 잠기지 않은 면접의 지금 쓰는 기본 묶음에 빠진 페르소나 묶음(새로 켠 페르소나 · 이 기능 전에 만든 질문)도 만든다
 *   (2026-12-15 사용자 결정 "불러오기 때". 정해진 때의 자동 생성이 없어서. 만들다 실패한 것은 다시 고르지 않는다).
 * `app.experienced.generate-on-sync=false` 면 아무것도 스스로 만들지 않는다(화면의 "다시 만들기"만).
 * 부르는 곳: 첨부파일 하나의 받기 · 추출이 끝났을 때({@link ExpAttachments}), 불러오기의 끝({@link ExpImporter}).
 */
@Component
class ExpAutoGeneration {

    private final ExpStore store;
    private final ExpQuestions questions;
    private final ExpGeneration generation;
    private final ExperiencedProperties props;
    private final ExpApplicantRepository applicantRepository;
    private final TransactionTemplate tx;

    ExpAutoGeneration(ExpStore store, ExpQuestions questions, ExpGeneration generation, ExperiencedProperties props,
            ExpApplicantRepository applicantRepository, PlatformTransactionManager transactionManager) {
        this.store = store;
        this.questions = questions;
        this.generation = generation;
        this.props = props;
        this.applicantRepository = applicantRepository;
        this.tx = new TransactionTemplate(transactionManager);
    }

    /**
     * 그 지원자의 첨부파일 하나가 끝났다. who: 불러오기 · 다시 추출을 누른 사람의 사번(작업이면 SYSTEM).
     * 추출 스레드 둘이 같은 지원자의 마지막 파일을 함께 끝내도 한 번만 만들게 차례로 돈다(서버 한 대 안에서).
     */
    synchronized void attachmentsSettled(final String applicantId, final String who) {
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
    synchronized void generationSettled(final String applicantId) {
        if (!props.isGenerateOnSync()) {
            return;
        }
        tx.execute(status -> {
            ExpStore.Snapshot data = store.one(applicantId);
            ObjectNode row = data.applicant(applicantId);
            if (row != null) {
                ExpQuestions.Ctx ctx = questions.context(data, Collections.singletonList(applicantId));
                if (ready(ctx, row) && ctx.reportsOf(applicantId).latest != null) {
                    remakeChanged(ctx, row, AuditedRow.SYSTEM);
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
     * 첨부파일이 바뀐 사전 리포트와 기본 질문을 다시 만든다. 시작한 줄 수를 돌려준다.
     * 사전 리포트가 만드는 중이면 아무것도 하지 않는다(끝날 때 다시 온다). 만드는 중인 질문도 건너뛴다(끝날 때 다시 온다).
     */
    private int remakeChanged(ExpQuestions.Ctx ctx, ObjectNode row, String who) {
        String id = s(row, "applicant_id");
        ExpQuestions.Reports reports = ctx.reportsOf(id);
        ExpPreInterviewReport latest = reports.latest;
        List<ExpQuestions.QSet> sets = ctx.setsOf(row);
        if (latest.isInFlight() || ExperiencedApplicantService.anyLocked(sets)) {
            return 0;
        }
        String now = ExpGeneration.signature(ctx.filesOf(id));
        boolean filesChanged = !now.equals(ExpGeneration.signatureOf(ctx.reportFilesOf(latest.getId())));
        // 가장 최근 사전 리포트를 시작한 뒤에 지원자 정보가 바뀌었다(다시 불러와 수정됐다. 2026-12-17). 새로 받은 지원자는 고친 때가 넣은 때와 같다
        ExpApplicant applicant = applicantRepository.findById(id).orElse(null);
        boolean infoChanged = applicant != null && applicant.getUpdatedAt() != null && applicant.getUpdatedAt().isAfter(applicant.getCreatedAt())
                && latest.getCreatedAt().isBefore(applicant.getUpdatedAt());
        boolean renew = filesChanged || infoChanged;
        String cause = filesChanged ? ExpQuestionSet.CAUSE_ATTACHMENT_CHANGED : ExpQuestionSet.CAUSE_INFO_CHANGED;
        int started = 0;
        if (renew) {
            // 가장 최근 사전 리포트가 쓴 첨부파일과 지금이 다르거나(다시 추출했다) 지원자 정보가 바뀌었다
            generation.startReport(id, who, cause);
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
                questions.submit(set, who, renew ? cause : ExpQuestionSet.CAUSE_ATTACHMENT_CHANGED);
                started++;
            }
        }
        return started;
    }

    /**
     * 그 지원자에게 만들어야 할 것을 시작한다(부르는 쪽의 트랜잭션 안에서). 시작한 줄 수를 돌려준다.
     * includeLocked: 만들기 전인 질문은 면접일이 오늘이거나 지났어도 만든다(견본). 다시 추출로 다시 만드는 것에는 쓰지 않는다.
     * fillPersonas: 빠진 페르소나 묶음도 만든다(불러오기 때. 2026-12-15).
     */
    int ensure(ExpQuestions.Ctx ctx, ObjectNode row, String who, boolean includeLocked, boolean fillPersonas) {
        String id = s(row, "applicant_id");
        if (!ready(ctx, row)) {
            return 0;
        }
        int started = 0;
        ExpPreInterviewReport latest = ctx.reportsOf(id).latest;
        if (latest == null) {
            generation.startReport(id, who, ExpQuestionSet.CAUSE_FIRST);
            started++;
        } else {
            started += remakeChanged(ctx, row, who);
            if (started > 0) {
                // 만드는 중이 된 것을 다시 고르지 않게, 방금 시작한 줄까지 다시 읽는다
                ctx = questions.context(ctx.data, Collections.singletonList(id));
            }
        }
        for (ExpQuestions.QSet set : ctx.setsOf(row)) {
            if (!set.generatable() || set.inFlight()) {
                continue;
            }
            if ("NONE".equals(set.status)) {
                if (includeLocked || !set.locked) {
                    questions.submit(set, who, ExpQuestionSet.CAUSE_FIRST);
                    started++;
                }
            } else if (fillPersonas && !set.locked && set.current != null && set.current.isDone()) {
                started += fillPersonas(set);
            }
        }
        return started;
    }

    /** 그 면접의 지금 쓰는 기본 묶음에 아직 없는 사용 중인 페르소나의 묶음을 만든다(만드는 중 · 실패한 것도 "있다"로 센다). 만든 수. */
    private int fillPersonas(ExpQuestions.QSet set) {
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
        return missing.isEmpty() ? 0 : generation.startPersonaSets(set.current, missing, Times.now());
    }
}
