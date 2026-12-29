package com.interview.newgrad.generation.service;

import static com.interview.newgrad.common.service.NewGradStore.s;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.agentconfig.entity.AuditedRow;
import com.interview.auth.dto.CurrentUser;
import com.interview.briefing.GenRequest;
import com.interview.briefing.GenRequests;
import com.interview.common.ApiException;
import com.interview.common.Times;
import com.interview.common.json.Json;
import com.interview.newgrad.applicant.service.NewGradApplicantService;
import com.interview.newgrad.common.service.NewGradKinds;
import com.interview.newgrad.common.service.NewGradNames;
import com.interview.newgrad.common.service.NewGradStore;
import com.interview.newgrad.generation.entity.NewGradQuestionSet;
import com.interview.newgrad.generation.mapper.NewGradQuestionQueryMapper;
import com.interview.newgrad.season.entity.NewGradRecruitment;
import com.interview.newgrad.season.service.NewGradSeasons;

/**
 * 지원자 탭의 "사전 리포트가 없는 지원자 모두 만들기"(2026-12-16 사용자 요청. API 명세 10.3).
 *
 * <ul>
 * <li>대상: 사전 리포트가 미생성이거나 실패인 지원자(만드는 중은 뺀다). 잠긴 면접 종류(면접일이 지났다 · 마감한 시즌)는 건너뛴다.</li>
 * <li>만드는 것: 사전 리포트를 만들고, 이어서 잠기지 않은 모든 면접 종류의 질문을 다시 만든다(질문이 정상이어도. 사용자 결정).
 * 사전 리포트를 만들지 못하면 질문은 만들지 않는다({@link NewGradGeneration} 의 prepare).</li>
 * <li>한꺼번에 접수하지 않는다: 대상 지원자마다 요청 줄(표 ITV_GEN_REQ. 2026-12-29)을 하나씩 세우고, 줄을 꺼내는 곳이 면접일이 가까운 지원자부터
 * 한 명씩 접수한다(사내 LLM 은 한 번에 하나만 부른다). 앞에는 접수할 것을 이 서버의 메모리에만 적어 두어, 서버가 멈추면 남은 지원자가 접수되지 않았다.</li>
 * <li>한 번 누른 것에서 같은 지원자는 한 번만 접수한다(실패해도 다시 하지 않는다. 화면에 "실패"로 남는다).</li>
 * <li>면접 종류를 골라 누를 수 있다(2026-12-18 사용자 요청. body 의 interviewType): 대상은 공통 부분이 미생성 · 실패이거나 그 면접 종류의 리포트가
 * 미생성 · 실패인 지원자고, 공통 부분은 없거나 실패일 때만 만들고 그 면접 종류의 리포트와 질문만 만든다(다른 면접 종류는 건드리지 않는다).
 * 누른 것은 시즌 × 면접 종류마다 하나다(면접 종류를 고르지 않은 것까지, 서로 바꾸지 않는다): 다시 누르면 그것의 기다리는 줄만 새것으로 바뀐다.</li>
 * </ul>
 */
@Component
public class NewGradBriefFill {

    private static final Logger log = LoggerFactory.getLogger(NewGradBriefFill.class);

    /** 대상 지원자 한 명과 그 지원자에서 만들 면접 종류. */
    private static final class Target {
        String applicantNo;
        String interviewDate;
        int sets;
    }

    private final NewGradSeasons seasons;
    private final NewGradStore store;
    private final NewGradQuestions questions;
    private final NewGradQuestionQueryMapper questionQueryMapper;
    private final TransactionTemplate tx;
    private final GenRequests requests;

    public NewGradBriefFill(NewGradSeasons seasons, NewGradStore store, NewGradQuestions questions, NewGradQuestionQueryMapper questionQueryMapper,
            TransactionTemplate tx, GenRequests requests) {
        this.seasons = seasons;
        this.store = store;
        this.questions = questions;
        this.questionQueryMapper = questionQueryMapper;
        this.tx = tx;
        this.requests = requests;
    }

    /** 그 시즌에서 차례로 만들고 있는가(목록 응답의 briefSummary.filling): 아직 기다리는 줄이 있다. */
    public boolean filling(String recruitmentId) {
        return recruitmentId != null && !requests.pendingApplicants(GenRequest.NEW_GRAD, recruitmentId, GenRequest.CAUSE_FILL, null).isEmpty();
    }

    /** 그 시즌에서 그 면접 종류를 골라 차례로 만들고 있는가(목록 응답의 interviewKinds[].briefFilling. 2026-12-18). */
    public boolean filling(String recruitmentId, String kind) {
        return recruitmentId != null && kind != null
                && !requests.pendingApplicants(GenRequest.NEW_GRAD, recruitmentId, GenRequest.CAUSE_FILL, kind).isEmpty();
    }

    /**
     * 면접 종류를 골랐을 때의 대상인가(2026-12-18): 공통 부분이나 그 면접 종류의 리포트가 미생성 · 실패고, 그 면접 종류를 만들 수 있고
     * 잠기지 않았고 만드는 중이 아니다. 목록의 수(interviewKinds[].briefTargets)와 접수가 같은 규칙을 쓴다.
     */
    public static boolean kindTarget(String commonState, String kindState, NewGradQuestions.QSet set) {
        return missing(commonState, kindState) && set.generatable() && !set.locked && !set.inFlight();
    }

    private static boolean missing(String commonState, String kindState) {
        return "NONE".equals(commonState) || "FAILED".equals(commonState) || "NONE".equals(kindState) || "FAILED".equals(kindState);
    }

    /**
     * 누른다: 대상을 세어 지원자마다 요청 줄을 세운다(지금부터 한 명씩 돈다). 응답 { applicants, sets, skippedLocked, interviewType }.
     * 마감한 시즌이면 409 SEASON_CLOSED, 만들 지원자가 없으면 409 BRIEF_NOTHING.
     * body 의 interviewType(2026-12-18): 주면 그 면접 종류만(그 시즌에 없는 면접 종류면 400 VALIDATION). 안 주면 앞과 같다(모든 면접 종류).
     */
    public ObjectNode request(final String seasonId, final CurrentUser user) {
        return request(seasonId, null, user);
    }

    public ObjectNode request(final String seasonId, final com.fasterxml.jackson.databind.JsonNode body, final CurrentUser user) {
        final NewGradRecruitment season = seasons.writable(seasonId);
        final LocalDateTime now = Times.now();
        final int[] skippedLocked = { 0 };
        // 면접 종류를 골랐을 때만 그 시즌의 면접 종류를 읽어 확인한다
        final boolean picked = body != null && !body.path("interviewType").asText("").trim().isEmpty();
        final String kind = !picked ? null
                : tx.execute(status -> NewGradApplicantService.kindOf(body, questions.stateContext(store.scheduleSnapshot(season)).allKinds()));
        List<Target> targets = tx.execute(status -> targets(season, kind, null, skippedLocked));
        if (targets.isEmpty()) {
            throw ApiException.conflict("BRIEF_NOTHING", skippedLocked[0] > 0 ? "면접일이 지나 사전 리포트를 만들 수 있는 지원자가 없습니다."
                    : "사전 리포트를 만들 지원자가 없습니다.");
        }
        int sets = 0;
        for (Target t : targets) {
            sets += t.sets;
        }
        final String who = NewGradNames.who(user);
        final List<Target> all = targets;
        tx.execute(status -> {
            // 같은 것(시즌 × 면접 종류)을 다시 눌렀으면 기다리던 줄은 그만두고 새로 세운다
            for (GenRequest row : requests.pendingApplicants(GenRequest.NEW_GRAD, season.getId(), GenRequest.CAUSE_FILL, null)) {
                if (GenRequest.PENDING.equals(row.getStatus())
                        && (kind == null ? row.getInterviewKindCode() == null : kind.equals(row.getInterviewKindCode()))) {
                    row.setStatus(GenRequest.SKIPPED);
                    row.setFailureReason("다시 눌렀습니다.");
                    row.setEndedAt(now);
                    row.touch(who, now);
                }
            }
            for (Target t : all) {
                requests.applicant(GenRequest.NEW_GRAD, season.getId(), t.applicantNo, kind, GenRequest.CAUSE_FILL, GenRequest.PRIO_BULK, now, who);
            }
            return null;
        });
        ObjectNode out = Json.object();
        out.put("applicants", targets.size());
        out.put("sets", sets);
        out.put("skippedLocked", skippedLocked[0]);
        out.put("interviewType", kind);
        return out;
    }

    /** 차례로 만들던 것을 그만둔다(이미 접수한 것은 그대로 돈다). 테스트가 뒤의 테스트에 남기지 않으려고 부른다. */
    public void stop(String recruitmentId) {
        requests.cancelApplicants(GenRequest.NEW_GRAD, recruitmentId, GenRequest.CAUSE_FILL, null, null);
    }

    /**
     * 한 명(요청 줄의 차례가 왔다): 그 지원자가 아직 대상이면 사전 리포트와 잠기지 않은 면접 종류의 질문을 접수한다. 접수한 묶음 수.
     * kind: 누를 때 고른 면접 종류(고르지 않았으면 null). since(줄을 세운 때) 뒤에 다른 경로로 접수된 지원자는 건너뛴다.
     */
    public int submitOf(final String recruitmentId, final String applicantNo, final String kind, final String who, final LocalDateTime since) {
        Integer count = tx.execute(status -> {
            NewGradRecruitment season = seasons.find(recruitmentId);
            if (season == null || season.isClosed()) {
                return Integer.valueOf(0);
            }
            boolean target = false;
            for (Target t : targets(season, kind, since, new int[1])) {
                target = target || t.applicantNo.equals(applicantNo);
            }
            if (!target) {
                return Integer.valueOf(0);
            }
            // 그 지원자만 온전히 읽어 다시 찾아 접수한다
            NewGradStore.Snapshot one = store.snapshot(season, Collections.singletonList(applicantNo));
            List<ObjectNode> rows = one.of(NewGradKinds.APPLICANT, applicantNo);
            int n = 0;
            if (!rows.isEmpty()) {
                NewGradQuestions.Ctx ctx = questions.context(one, Collections.singletonList(applicantNo));
                for (NewGradQuestions.QSet set : ctx.setsOf(rows.get(0))) {
                    // 면접 종류를 골랐으면 그 면접 종류의 것만 접수한다(다른 면접 종류의 리포트 · 질문은 그대로)
                    if (kind != null && !kind.equals(set.agent.getInterviewType())) {
                        continue;
                    }
                    if (set.generatable() && !set.locked && !set.inFlight()) {
                        questions.submit(ctx, set, who == null ? AuditedRow.SYSTEM : who, NewGradQuestionSet.CAUSE_MANUAL);
                        n++;
                    }
                }
            }
            return Integer.valueOf(n);
        });
        return count == null ? 0 : count.intValue();
    }

    /**
     * 대상 지원자: 사전 리포트가 미생성 · 실패이고, 잠기지 않았고 만드는 중이 아닌 면접 종류가 하나라도 있다.
     * since 를 주면 그 뒤에 한 번이라도 접수한 지원자(사전 리포트나 질문 묶음을 그 뒤에 만들었다)는 뺀다.
     * skippedLocked[0] 에는 모든 면접 종류가 잠겨 건너뛴 지원자 수를 적는다.
     * kind 를 주면(2026-12-18) 그 면접 종류만 본다: 공통 부분이 미생성 · 실패이거나 그 면접 종류의 리포트가 미생성 · 실패인 지원자.
     */
    private List<Target> targets(NewGradRecruitment season, String kind, LocalDateTime since, int[] skippedLocked) {
        NewGradStore.Snapshot data = store.scheduleSnapshot(season);
        NewGradQuestions.Ctx ctx = questions.stateContext(data);
        NewGradBriefSummary briefs = new NewGradBriefSummary(questionQueryMapper.findReportStatesOfSeason(season.getId()));
        NewGradBriefSummary kindBriefs = kind == null ? null
                : new NewGradBriefSummary(questionQueryMapper.findKindReportStatesOfSeason(season.getId()));
        List<Target> out = new ArrayList<Target>();
        for (ObjectNode row : data.rows(NewGradKinds.APPLICANT)) {
            String no = s(row, "applicant_no");
            String state = briefs.stateOf(no);
            boolean commonMissing = "NONE".equals(state) || "FAILED".equals(state);
            if (kind == null && !commonMissing) {
                continue;
            }
            LocalDateTime reportAt = briefs.latestAt(no);
            if (since != null && commonMissing && reportAt != null && !reportAt.isBefore(since)) {
                continue;
            }
            Target t = new Target();
            t.applicantNo = no;
            boolean anyLocked = false;
            boolean submittedSince = false;
            for (NewGradQuestions.QSet set : ctx.setsOf(row)) {
                if (!set.generatable()) {
                    continue;
                }
                if (kind != null) {
                    if (!kind.equals(set.agent.getInterviewType()) || !missing(state, kindBriefs.stateOf(no, set.agent.getId()))) {
                        continue;
                    }
                    LocalDateTime kindAt = kindBriefs.latestAt(no, set.agent.getId());
                    if (since != null && kindAt != null && !kindAt.isBefore(since)) {
                        submittedSince = true;
                    }
                }
                anyLocked = anyLocked || set.locked;
                if (since != null && set.latest != null && !set.latest.getCreatedAt().isBefore(since)) {
                    submittedSince = true;
                }
                if (set.locked || set.inFlight()) {
                    continue;
                }
                t.sets++;
                if (set.interviewDate != null && (t.interviewDate == null || set.interviewDate.compareTo(t.interviewDate) < 0)) {
                    t.interviewDate = set.interviewDate;
                }
            }
            if (submittedSince) {
                continue;
            }
            if (t.sets > 0) {
                out.add(t);
            } else if (anyLocked) {
                skippedLocked[0]++;
            }
        }
        return out;
    }
}
