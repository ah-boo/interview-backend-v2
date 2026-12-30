package com.interview.experienced.applicant.service;

import static com.interview.experienced.common.service.ExpStore.s;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.auth.dto.CurrentUser;
import com.interview.common.ApiException;
import com.interview.common.Times;
import com.interview.common.json.Json;
import com.interview.experienced.applicant.mapper.ExperiencedApplicantQueryMapper;
import com.interview.experienced.attachment.entity.ExpAttachment;
import com.interview.experienced.attachment.service.ExpAttachments;
import com.interview.experienced.common.service.ExpKinds;
import com.interview.experienced.common.service.ExpStore;
import com.interview.experienced.common.service.ExpViews;
import com.interview.experienced.common.service.ExperiencedProperties;
import com.interview.experienced.generation.entity.ExpKindReport;
import com.interview.experienced.generation.entity.ExpPreInterviewReport;
import com.interview.experienced.generation.entity.ExpQuestionSet;
import com.interview.experienced.generation.service.ExpBrief;
import com.interview.experienced.generation.service.ExpBriefSummary;
import com.interview.experienced.generation.service.ExpGeneration;
import com.interview.experienced.generation.service.ExpQuestions;

import lombok.RequiredArgsConstructor;

/**
 * 관리자 > 경력 > 지원자: 가져온 지원자마다 만들어진 질문과 사전 리포트, 첨부파일의 글자 추출 결과를 보고, 필요한 것만 다시 만들거나 다시 추출한다.
 * 질문 생성 결과는 {@link ExpQuestions} 가 새 표(사전 리포트 · 질문 묶음 · 질문)에서 읽고, 첨부파일은 {@link ExpAttachments} 가 맡는다.
 * 만들기 · 다시 시도는 {@link ExpGeneration} 이 한다(요청 스레드에서 Agent 를 부르지 않는다).
 */
@Service
@RequiredArgsConstructor
public class ExperiencedApplicantService {

    private final ExpStore store;
    private final ExpQuestions questions;
    private final ExperiencedProperties props;
    private final ExpAttachments attachments;
    private final ExpApplicantList applicantList;
    private final ExperiencedApplicantQueryMapper queryMapper;
    private final com.interview.persona.service.PersonaService personaService;
    private final TransactionTemplate tx;

    /**
     * 지원자 목록. q(이름 · 지원자 ID), applicantType(경력유형 코드), questionState=CHECK(질문에 확인이 필요한 지원자만),
     * needsCheck=Y(질문이나 첨부파일에 확인이 필요한 지원자만)로 거른다.
     * 응답: { items[지원자 한 줄 + attachments(요약) + questions[] + questionState], page, size, total,
     *         questionSummary, attachmentSummary, checkCount, interviewKinds } (요약은 거르기 전 전체의 것)
     */
    @Transactional(readOnly = true)
    public ObjectNode list(String q, String applicantType, String questionState, String needsCheck, Integer page, Integer size) {
        return applicantList.list(q, applicantType, questionState, needsCheck, page, size);
    }

    public ObjectNode list(String q, String applicantType, String applyDeptName, String briefState, String questionState, String needsCheck,
            Integer page, Integer size) {
        return applicantList.list(q, applicantType, applyDeptName, briefState, questionState, needsCheck, page, size);
    }

    private static ObjectNode requireApplicant(ExpStore.Snapshot data, String applicantId) {
        ObjectNode row = data.applicant(applicantId);
        if (row == null) {
            throw ApiException.notFound("APPLICANT_NOT_FOUND", "지원자를 찾을 수 없습니다.");
        }
        return row;
    }

    /** 지원자 팝업: 지원자 한 줄 + 사전 리포트 + 면접 종류마다 질문 + 첨부파일마다 추출 결과. */
    @Transactional(readOnly = true)
    public ObjectNode detail(String applicantId) {
        return detail(applicantId, null);
    }

    /** personaId(2026-12-15): 주면 면접 종류마다 그 페르소나의 질문(API 명세 11.2 "페르소나 질문"). 없으면 404, 쓰지 않으면 400 PERSONA_NOT_AVAILABLE. */
    @Transactional(readOnly = true)
    public ObjectNode detail(String applicantId, String personaId) {
        String pid = personaId == null || personaId.trim().isEmpty() ? null : personaId.trim();
        if (pid != null) {
            personaService.requireAvailable(pid);
        }
        // 그 지원자의 줄만 읽는다(2026-12-07. 전체 지원자의 정보를 읽지 않는다)
        ExpStore.Snapshot data = store.one(applicantId);
        ExpQuestions.Ctx ctx = questions.context(data, Collections.singletonList(applicantId));
        ObjectNode row = requireApplicant(data, applicantId);
        ObjectNode out = detail(data, ctx, row);
        List<com.interview.persona.entity.Persona> enabled = new java.util.ArrayList<com.interview.persona.entity.Persona>();
        for (com.interview.persona.entity.Persona p : personaService.list()) {
            if (p.isEnabled()) {
                enabled.add(p);
            }
        }
        questions.putPersonas(out, applicantId, ctx.setsOf(row), enabled, pid);
        return out;
    }

    private ObjectNode detail(ExpStore.Snapshot data, ExpQuestions.Ctx ctx, ObjectNode row) {
        String id = s(row, "applicant_id");
        List<ExpQuestions.QSet> sets = ctx.setsOf(row);
        // 다시 만든 기록: 화면에서 다시 만든 것 가운데 가장 늦게 만든 것(질문 묶음 · 사전 리포트)
        String regeneratedAt = null;
        String regeneratedBy = "";
        for (ExpQuestions.QSet set : sets) {
            if (set.round > 0 && set.generatedAt != null && (regeneratedAt == null || set.generatedAt.compareTo(regeneratedAt) > 0)) {
                regeneratedAt = set.generatedAt;
                regeneratedBy = set.regeneratedBy;
            }
        }
        ExpQuestions.Reports reports = ctx.reportsOf(id);
        ExpPreInterviewReport current = reports.current;
        ExpPreInterviewReport latest = reports.latest;
        // 사전 리포트만 다시 만든 것도 다시 만든 기록이다(면접 종류별 리포트도. 2026-12-15)
        List<com.interview.agentconfig.entity.AuditedRow> manuals = new ArrayList<com.interview.agentconfig.entity.AuditedRow>();
        List<java.time.LocalDateTime> manualTimes = new ArrayList<java.time.LocalDateTime>();
        if (reports.lastManual != null) {
            manuals.add(reports.lastManual);
            manualTimes.add(reports.lastManual.getGeneratedAt());
        }
        for (ExpQuestions.QSet set : sets) {
            if (set.kindLastManual != null) {
                manuals.add(set.kindLastManual);
                manualTimes.add(set.kindLastManual.getGeneratedAt());
            }
        }
        for (int i = 0; i < manuals.size(); i++) {
            if (manualTimes.get(i) == null) {
                continue;
            }
            String madeAt = ExpViews.iso(manualTimes.get(i));
            if (regeneratedAt == null || madeAt.compareTo(regeneratedAt) > 0) {
                regeneratedAt = madeAt;
                regeneratedBy = ctx.nameOf(manuals.get(i).getCreatedBy());
            }
        }
        ArrayNode files = attachments.filesOf(data, attachments.of(id), id);
        Set<Integer> failed = new HashSet<Integer>();
        for (JsonNode f : files) {
            if ("FAILED".equals(f.path("status").asText())) {
                failed.add(Integer.valueOf(f.path("seq").asInt()));
            }
        }
        ObjectNode out = Json.object();
        out.set("applicant", ExpViews.applicantRow(data, row));
        out.set("brief", ExpBrief.of(data, id, ctx.reportContent(id), failed));
        ObjectNode info = out.putObject("briefInfo");
        info.put("regeneratedAt", regeneratedAt);
        info.put("regeneratedBy", regeneratedBy);
        // 지금 쓰는 사전 리포트를 만든 뒤에 추출 결과가 바뀐 첨부파일(다시 추출이 끝나면 바로 다시 만들므로 보통은 잠깐만 보인다)
        ArrayNode changed = info.putArray("changedAttachments");
        for (String name : ctx.changedSince(id, current == null ? null : current.getId())) {
            changed.add(name);
        }
        info.put("stale", changed.size() > 0);
        // 사전 리포트를 만드는 상태: NONE(만들기 전) · RUNNING · RETRY · SUCCEEDED · FAILED(지금 쓰는 줄이 있으면 지난 결과를 보여 준다)
        String status = latest == null ? "NONE" : latest.getGenerationStatus();
        // 공통 부분과 면접 종류별 리포트를 묶는다(2026-12-15): 하나라도 만드는 중 · 다시 시도 기다림이면 그 값
        for (ExpQuestions.QSet set : sets) {
            if (!(latest != null && latest.isInFlight()) && set.kindLatest != null && set.kindLatest.isInFlight()) {
                status = set.kindLatest.getGenerationStatus();
            }
        }
        info.put("status", status);
        info.put("generatedAt", current == null ? null : ExpViews.iso(current.getGeneratedAt()));
        info.put("attempts", latest == null ? 0 : latest.getAttemptCount().intValue());
        info.put("maxAttempts", props.getGeneration().getMaxAttempts());
        info.put("nextRetryAt", latest == null ? null : ExpViews.iso(latest.getNextAttemptAt()));
        info.put("showingPrevious", ExpPreInterviewReport.FAILED.equals(status) && current != null);
        info.put("needsRegeneration", false);
        info.putNull("regenerationCause");
        info.put("reason", latest == null || latest.getFailureReason() == null || ExpPreInterviewReport.SUCCEEDED.equals(status) ? ""
                : latest.getFailureReason());
        // 지금 쓰는 사전 리포트가 못 쓴 첨부파일(추출 실패 · 글자 적음 · 받기 실패)
        ArrayNode missing = info.putArray("missingAttachments");
        for (String name : ctx.missingOf(current == null ? null : current.getId())) {
            missing.add(name);
        }
        // 사전 리포트만 다시 만들기의 잠금(2026-12-09): 면접일이 된(질문이 잠긴) 면접 종류가 하나라도 있거나 면접일이 지난 지원자면
        info.put("locked", data.closed(id) || anyLocked(sets));
        info.put("lockedDate", briefLockedDate(sets));
        ArrayNode interviews = out.putArray("interviews");
        for (ExpQuestions.QSet set : sets) {
            ObjectNode o = questions.detail(set);
            // 사전 리포트를 따로 다시 만들기 전에 만든 질문인가: 지금 질문이 쓴 리포트가 지금 쓰는 리포트가 아니고, 지금 리포트는 화면에서 다시 만든 것.
            // 고른 질문만 다시 만든 묶음은 바탕 묶음의 리포트를 따른다(2026-12-10. 고르지 않은 질문은 앞의 리포트로 만든 것이다)
            boolean commonChanged = current != null && ExpQuestionSet.CAUSE_MANUAL.equals(current.getCreationCause()) && set.current != null
                    && questions.questionsReportId(set.current) != null && !current.getId().equals(questions.questionsReportId(set.current));
            // 면접 종류별 리포트도 같다(2026-12-15)
            ExpKindReport kind = set.kindCurrent;
            boolean kindChanged = kind != null && ExpQuestionSet.CAUSE_MANUAL.equals(kind.getCreationCause()) && set.current != null
                    && questions.questionsKindReportId(set.current) != null && !kind.getId().equals(questions.questionsKindReportId(set.current));
            o.put("briefChanged", commonChanged || kindChanged);
            interviews.add(o);
        }
        out.put("questionState", ExpQuestions.stateOf(sets));
        out.set("attachments", files);
        out.put("attachmentState", ExpAttachments.brief(files).path("state").asText());
        return out;
    }

    public static boolean anyLocked(List<ExpQuestions.QSet> sets) {
        for (ExpQuestions.QSet set : sets) {
            if (set.locked) {
                return true;
            }
        }
        return false;
    }

    /** 잠긴 면접 종류 가운데 가장 이른 면접일(없으면 null). */
    private static String briefLockedDate(List<ExpQuestions.QSet> sets) {
        String first = null;
        for (ExpQuestions.QSet set : sets) {
            if (set.locked && set.interviewDate != null && (first == null || set.interviewDate.compareTo(first) < 0)) {
                first = set.interviewDate;
            }
        }
        return first;
    }

    // ---- 사전 리포트만 다시 만들기 ----

    /**
     * 그 지원자의 사전 리포트만 다시 만든다(2026-12-09. API 명세 11.3). 질문은 그대로 둔다. 응답은 접수한 뒤의 지원자 팝업(briefInfo.status 가 RUNNING).
     * 면접일이 된 면접 종류가 있거나 면접일이 지난 지원자면 409 BRIEF_LOCKED, 이미 만드는 중 · 다시 시도를 기다리는 중이면 409 BRIEF_RUNNING.
     */
    @Transactional
    public ObjectNode regenerateBrief(String applicantId, CurrentUser user) {
        ExpStore.Snapshot data = store.one(applicantId);
        ObjectNode row = requireApplicant(data, applicantId);
        ExpQuestions.Ctx ctx = questions.context(data, Collections.singletonList(applicantId));
        if (data.closed(applicantId) || anyLocked(ctx.setsOf(row))) {
            throw ApiException.conflict("BRIEF_LOCKED", "면접일이 지났거나 면접을 시작해 사전 리포트를 다시 만들 수 없습니다.");
        }
        ExpPreInterviewReport latest = ctx.reportsOf(applicantId).latest;
        List<ExpQuestions.QSet> sets = ctx.setsOf(row);
        boolean running = latest != null && latest.isInFlight();
        List<String> kinds = new ArrayList<String>();
        for (ExpQuestions.QSet set : sets) {
            running = running || (set.kindLatest != null && set.kindLatest.isInFlight());
            // 질문을 만들 수 있는 면접 종류의 면접 종류별 리포트도 함께 다시 만든다(2026-12-15)
            if (set.generatable()) {
                kinds.add(set.agent.getId());
            }
        }
        if (running) {
            throw ApiException.conflict("BRIEF_RUNNING", "이미 사전 리포트를 만드는 중입니다.");
        }
        questions.submitReport(applicantId, user.getEmployeeNo(), kinds);
        ExpStore.Snapshot after = store.one(applicantId);
        return detail(after, questions.context(after, Collections.singletonList(applicantId)), requireApplicant(after, applicantId));
    }

    // ---- 질문 다시 만들기 ----

    /**
     * 그 지원자의 질문을 다시 만든다(지금 쓰는 사전 리포트가 없으면 사전 리포트도). interviewType 을 주면 그 면접 종류(정상이어도), 안 주면 확인이 필요한 면접 종류 모두.
     * withReport 가 참이면 그 면접 종류의 리포트부터 새로 만들고 그 리포트로 질문을 만든다(2026-12-30).
     * 잠겼거나(409 QUESTION_LOCKED), 만들 수 없는 면접 종류거나(409 QUESTION_NO_AGENT),
     * 이미 만드는 중 · 다시 시도를 기다리는 중이면(409 QUESTION_RUNNING) 받지 않는다.
     */
    @Transactional
    public ObjectNode regenerate(String applicantId, JsonNode body, CurrentUser user) {
        ExpStore.Snapshot data = store.one(applicantId);
        ObjectNode row = requireApplicant(data, applicantId);
        // 이 지원자의 것만 읽는다(채용 전체를 읽지 않는다)
        ExpQuestions.Ctx ctx = questions.context(data, Collections.singletonList(applicantId));
        String interviewType = body == null ? "" : body.path("interviewType").asText("").trim();
        boolean withReport = body != null && body.path("withReport").asBoolean(false);
        List<ExpQuestions.QSet> sets = ctx.setsOf(row);
        if (!interviewType.isEmpty()) {
            ExpQuestions.QSet target = regenTarget(sets, interviewType);
            questions.submit(target, user.getEmployeeNo(), ExpQuestionSet.CAUSE_MANUAL, withReport);
        } else {
            int submitted = 0;
            for (ExpQuestions.QSet set : sets) {
                if (set.needsCheck() && set.generatable() && !set.inFlight()) {
                    questions.submit(set, user.getEmployeeNo(), ExpQuestionSet.CAUSE_MANUAL, withReport);
                    submitted++;
                }
            }
            if (submitted == 0) {
                throw ApiException.conflict("QUESTION_NOTHING", "다시 만들 질문이 없습니다.");
            }
        }
        // 접수한 뒤의 모습(만드는 중)을 돌려준다
        ExpStore.Snapshot after = store.one(applicantId);
        return detail(after, questions.context(after, Collections.singletonList(applicantId)), requireApplicant(after, applicantId));
    }

    /** 다시 만들 면접 종류. 없거나(400 VALIDATION) 잠겼거나 · 일정이 없거나 · 만들 수 없거나 · 만드는 중이면 409. */
    private static ExpQuestions.QSet regenTarget(List<ExpQuestions.QSet> sets, String interviewType) {
        ExpQuestions.QSet target = null;
        for (ExpQuestions.QSet set : sets) {
            if (set.agent.getInterviewType().equals(interviewType)) {
                target = set;
            }
        }
        if (target == null) {
            throw ApiException.badRequest("VALIDATION", "면접 종류를 확인해 주세요.");
        }
        if (target.locked) {
            throw ApiException.conflict("QUESTION_LOCKED", "면접일이 지났거나 면접을 시작해 질문을 다시 만들 수 없습니다.");
        }
        if (!target.generatable()) {
            throw ApiException.conflict("QUESTION_NO_AGENT", "이 면접 종류는 없거나 사용하지 않아 질문을 다시 만들 수 없습니다.");
        }
        if (target.inFlight()) {
            throw ApiException.conflict("QUESTION_RUNNING", "이미 질문을 만드는 중입니다.");
        }
        return target;
    }

    /** body 의 questionIds(비어 있으면 빈 집합). */
    public static Set<String> questionIds(JsonNode body) {
        Set<String> ids = new LinkedHashSet<String>();
        JsonNode list = body == null ? null : body.get("questionIds");
        if (list != null && list.isArray()) {
            for (JsonNode v : list) {
                ids.add(v.asText(""));
            }
        }
        return ids;
    }

    /**
     * 고른 질문만 다시 만든다(API 명세 11.3. 2026-12-06): body { interviewType, questionIds[] }. 사전 리포트는 그대로다.
     * 트랜잭션을 걸지 않는다(묶음을 저장한 뒤 다른 스레드에 맡긴다. 2026-12-09 전에는 요청 안에서 만들고 실패하면 502 REGEN_FAILED 였다). 지금 질문이 아닌 id 가 있으면 409 QUESTION_CHANGED.
     */
    public ObjectNode regeneratePicked(String applicantId, JsonNode body, CurrentUser user) {
        ExpStore.Snapshot data = store.one(applicantId);
        ObjectNode row = requireApplicant(data, applicantId);
        ExpQuestions.Ctx ctx = questions.context(data, Collections.singletonList(applicantId));
        String interviewType = body == null ? "" : body.path("interviewType").asText("").trim();
        if (interviewType.isEmpty()) {
            throw ApiException.badRequest("VALIDATION", "면접 종류를 골라 주세요.");
        }
        ExpQuestions.QSet target = regenTarget(ctx.setsOf(row), interviewType);
        Set<String> picked = questionIds(body);
        if (target.current == null || !target.current.isDone() || !questions.validPicks(target.current.getId(), picked)) {
            throw ApiException.conflict("QUESTION_CHANGED", "질문이 바뀌었습니다. 화면을 새로 읽어 주세요.");
        }
        // 2026-12-09: 기다리지 않는다. 응답은 접수한 뒤의 지원자 팝업(그 면접 종류의 partialRunning 이 true). 만들지 못하면 그 면접 종류가 FAILED(앞의 질문을 보여 줌)
        questions.regenerateSelected(target, user.getEmployeeNo(), picked);
        ExpStore.Snapshot after = store.one(applicantId);
        return detail(after, questions.context(after, Collections.singletonList(applicantId)), requireApplicant(after, applicantId));
    }

    /**
     * 확인이 필요한 지원자 모두의 질문을 다시 만든다. 응답 { applicants, sets, interviewType }
     * <br>한꺼번에 만들기 둘(이것과 regenerateMissingBriefs)은 한 번에 하나만 접수하고, 커밋까지 끝낸 뒤에 다음 요청을 받는다(synchronized. 2026-12-30 PR 검토):
     * 둘이 거의 같이 누르면 뒤의 요청이 앞의 접수를 못 보고 같은 지원자를 두 번 만든다. 서버가 한 대일 때의 막음이다.
     * <br>body 의 interviewType(2026-12-18 사용자 요청): 주면 그 면접 종류의 것만 센다 · 접수한다. 이때는 그 면접 종류의 리포트를 먼저 다시 만들고
     * 그것으로 질문을 만든다(공통 부분은 없을 때만 만든다). 다른 면접 종류는 건드리지 않는다. 경력의 면접 종류 코드가 아니면 400 VALIDATION.
     * 안 주면 앞과 같다(모든 면접 종류. 면접 종류별 리포트는 쓸 수 있으면 그대로 쓴다).
     */
    public synchronized ObjectNode regenerateCheck(JsonNode body, CurrentUser user) {
        return tx.execute(status -> submitCheck(body, user));
    }

    private ObjectNode submitCheck(JsonNode body, CurrentUser user) {
        ExpStore.Snapshot data = store.snapshot();
        ExpQuestions.Ctx ctx = questions.context(data);
        String kind = kindOf(body, ctx);
        int applicants = 0;
        int count = 0;
        for (ObjectNode row : data.rows(ExpKinds.APPLICANT)) {
            List<ExpQuestions.QSet> targets = new ArrayList<ExpQuestions.QSet>();
            for (ExpQuestions.QSet set : ctx.setsOf(row)) {
                if (regenTarget(set, kind)) {
                    targets.add(set);
                }
            }
            if (targets.isEmpty()) {
                continue;
            }
            for (ExpQuestions.QSet set : targets) {
                questions.submit(set, user.getEmployeeNo(), ExpQuestionSet.CAUSE_MANUAL, kind != null);
            }
            applicants++;
            count += targets.size();
        }
        if (applicants == 0) {
            throw ApiException.conflict("QUESTION_NOTHING", "다시 만들 질문이 없습니다.");
        }
        ObjectNode out = Json.object();
        out.put("applicants", applicants);
        out.put("sets", count);
        out.put("interviewType", kind);
        return out;
    }

    /** body 의 interviewType. 없으면 null, 경력의 면접 종류 코드가 아니면 400 VALIDATION. */
    private static String kindOf(JsonNode body, ExpQuestions.Ctx ctx) {
        String kind = body == null || body.path("interviewType").isNull() ? "" : body.path("interviewType").asText("").trim();
        if (kind.isEmpty()) {
            return null;
        }
        for (com.interview.agentconfig.dto.AgentConfigDtos.AgentDto a : ctx.experienced()) {
            if (kind.equals(a.getInterviewType())) {
                return kind;
            }
        }
        throw ApiException.badRequest("VALIDATION", "면접 종류를 확인해 주세요.");
    }

    /**
     * 그 면접 종류의 사전 리포트가 없는(미생성 · 실패) 지원자 모두의 리포트를 만들고 그것으로 질문을 만든다(2026-12-30. 신입 10.3 과 같은 기능).
     * 다른 면접 종류는 건드리지 않는다. 만들 지원자가 없으면 409 BRIEF_NOTHING. 응답 { applicants, sets, interviewType }
     */
    public synchronized ObjectNode regenerateMissingBriefs(JsonNode body, CurrentUser user) {
        return tx.execute(status -> submitMissingBriefs(body, user));
    }

    private ObjectNode submitMissingBriefs(JsonNode body, CurrentUser user) {
        ExpStore.Snapshot data = store.snapshot();
        ExpQuestions.Ctx ctx = questions.context(data);
        String kind = kindOf(body, ctx);
        if (kind == null) {
            throw ApiException.badRequest("VALIDATION", "면접 종류를 확인해 주세요.");
        }
        ExpBriefSummary briefs = new ExpBriefSummary(queryMapper.findReportStates());
        ExpBriefSummary kindBriefs = new ExpBriefSummary(queryMapper.findKindReportStates());
        Set<String> extracting = ExpApplicantList.extracting(queryMapper.findAttachments(Times.today().minusDays(props.getHideDays()).atStartOfDay()));
        int applicants = 0;
        for (ObjectNode row : data.rows(ExpKinds.APPLICANT)) {
            if (extracting.contains(s(row, "applicant_id"))) {
                continue;
            }
            for (ExpQuestions.QSet set : ctx.setsOf(row)) {
                if (kind.equals(set.agent.getInterviewType()) && ExpApplicantList.briefTarget(briefs, kindBriefs, s(row, "applicant_id"), set)) {
                    questions.submit(set, user.getEmployeeNo(), ExpQuestionSet.CAUSE_MANUAL, true);
                    applicants++;
                }
            }
        }
        if (applicants == 0) {
            throw ApiException.conflict("BRIEF_NOTHING", "사전 리포트를 만들 지원자가 없습니다.");
        }
        ObjectNode out = Json.object();
        out.put("applicants", applicants);
        out.put("sets", applicants);
        out.put("interviewType", kind);
        return out;
    }

    /** "모두 다시 만들기"가 접수할 묶음인가: 확인이 필요하고 만들 수 있고 만드는 중이 아니다. kind 를 주면 그 면접 종류의 것만(목록의 수와 같은 규칙). */
    static boolean regenTarget(ExpQuestions.QSet set, String kind) {
        return (kind == null || kind.equals(set.agent.getInterviewType())) && set.needsCheck() && set.generatable() && !set.inFlight();
    }

    // ---- 첨부파일 다시 추출 ----

    /**
     * 그 지원자의 첨부파일을 다시 추출한다. seq 를 주면 그 파일(정상이어도), 안 주면 확인이 필요한 파일 모두. 응답은 지원자 팝업과 같은 모양.
     * 면접일이 지난 지원자(409 APPLICANT_CLOSED), 없는 파일(404 ATTACHMENT_NOT_FOUND), 이미 추출 중(409 EXTRACT_RUNNING),
     * 다시 추출할 파일이 없음(409 EXTRACT_NOTHING).
     */
    @Transactional
    public ObjectNode reextract(String applicantId, JsonNode body, CurrentUser user) {
        ExpStore.Snapshot data = store.one(applicantId);
        ObjectNode row = requireApplicant(data, applicantId);
        if (data.closed(applicantId)) {
            throw ApiException.conflict("APPLICANT_CLOSED", "면접일이 지난 지원자의 정보는 고칠 수 없습니다.");
        }
        Map<String, ExpAttachment> records = attachments.of(applicantId);
        ArrayNode files = attachments.filesOf(data, records, applicantId);
        int seq = body == null ? 0 : body.path("seq").asInt(0);
        if (seq > 0) {
            JsonNode target = null;
            for (JsonNode f : files) {
                if (f.path("seq").asInt() == seq) {
                    target = f;
                }
            }
            if (target == null) {
                throw ApiException.notFound("ATTACHMENT_NOT_FOUND", "첨부파일을 찾을 수 없습니다.");
            }
            if ("RUNNING".equals(target.path("status").asText())) {
                throw ApiException.conflict("EXTRACT_RUNNING", "이미 추출하는 중입니다.");
            }
            attachments.start(records, applicantId, seq, user.getEmployeeNo());
        } else {
            List<String[]> targets = ExpAttachments.checkTargets(files);
            if (targets.isEmpty()) {
                throw ApiException.conflict("EXTRACT_NOTHING", "다시 추출할 첨부파일이 없습니다.");
            }
            for (String[] t : targets) {
                attachments.start(records, applicantId, Integer.parseInt(t[0]), user.getEmployeeNo());
            }
        }
        return detail(data, questions.context(data, Collections.singletonList(applicantId)), row);
    }

    /** 확인이 필요한 첨부파일 모두를 다시 추출한다. 응답 { applicants, files } */
    @Transactional
    public ObjectNode reextractCheck(CurrentUser user) {
        ExpStore.Snapshot data = store.snapshot();
        Map<String, ExpAttachment> records = attachments.all();
        int applicants = 0;
        int count = 0;
        for (ObjectNode row : data.rows(ExpKinds.APPLICANT)) {
            String id = s(row, "applicant_id");
            List<String[]> targets = ExpAttachments.checkTargets(attachments.filesOf(data, records, id));
            if (targets.isEmpty()) {
                continue;
            }
            for (String[] t : targets) {
                attachments.start(records, id, Integer.parseInt(t[0]), user.getEmployeeNo());
            }
            applicants++;
            count += targets.size();
        }
        if (applicants == 0) {
            throw ApiException.conflict("EXTRACT_NOTHING", "다시 추출할 첨부파일이 없습니다.");
        }
        ObjectNode out = Json.object();
        out.put("applicants", applicants);
        out.put("files", count);
        return out;
    }
}
