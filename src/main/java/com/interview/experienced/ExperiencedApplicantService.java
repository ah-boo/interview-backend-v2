package com.interview.experienced;

import static com.interview.experienced.ExpStore.s;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.auth.CurrentUser;
import com.interview.common.ApiException;
import com.interview.common.json.Json;
import com.interview.common.web.PageResponse;

import lombok.RequiredArgsConstructor;

/**
 * 관리자 > 경력 > 지원자 · 질문: 가져온 지원자마다 만들어진 질문과 사전 리포트, 첨부파일의 글자 추출 결과를 보고, 필요한 것만 다시 만들거나 다시 추출한다.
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

    /**
     * 지원자 목록. q(이름 · 지원자 ID), applicantType(경력유형 코드), questionState=CHECK(질문에 확인이 필요한 지원자만),
     * needsCheck=Y(질문이나 첨부파일에 확인이 필요한 지원자만)로 거른다.
     * 응답: { items[지원자 한 줄 + attachments(요약) + questions[] + questionState], page, size, total,
     *         questionSummary, attachmentSummary, checkCount } (요약 셋은 거르기 전 전체의 것)
     */
    @Transactional(readOnly = true)
    public ObjectNode list(String q, String applicantType, String questionState, String needsCheck, Integer page, Integer size) {
        return applicantList.list(q, applicantType, questionState, needsCheck, page, size);
    }

    /**
     * 옛 구현: 채용 전체(지원자 정보 · 첨부파일의 뽑은 글 · 사전 리포트까지)를 통째로 읽어 만든다. 새 구현({@link ExpApplicantList})과
     * 응답을 견주려고 남겨 둔다(ExpApplicantListParityTest. 견주기가 끝나면 지운다 — 계획 9단계).
     */
    @Transactional(readOnly = true)
    public ObjectNode listBySnapshot(String q, String applicantType, String questionState, String needsCheck, Integer page, Integer size) {
        ExpStore.Snapshot data = store.snapshot();
        ExpQuestions.Ctx ctx = questions.context(data);
        Map<String, ExpAttachment> records = attachments.all();
        String k = q == null ? "" : q.trim().toLowerCase();
        String type = applicantType == null ? "" : applicantType.trim();

        int ok = 0;
        int check = 0;
        int running = 0;
        int locked = 0;
        int checkCount = 0;
        Map<String, Integer> byStatus = new LinkedHashMap<String, Integer>();
        for (String st : new String[] { "OK", "SHORT", "FALLBACK", "FAILED", "NONE", "RUNNING", "RETRY", "SKIPPED" }) {
            byStatus.put(st, Integer.valueOf(0));
        }
        // 첨부파일 전체의 요약
        int fileTotal = 0;
        Map<String, Integer> fileByStatus = new LinkedHashMap<String, Integer>();
        for (String st : new String[] { "OK", "LOW", "FAILED", "RUNNING" }) {
            fileByStatus.put(st, Integer.valueOf(0));
        }
        int text = 0;
        int ocr = 0;
        int fileCheck = 0;
        int fileRunning = 0;
        int noFile = 0;
        int fileLocked = 0;
        int lockedIssues = 0;

        List<ObjectNode> picked = new ArrayList<ObjectNode>();
        Map<ObjectNode, List<ExpQuestions.QSet>> setsOf = new IdentityHashMap<ObjectNode, List<ExpQuestions.QSet>>();
        Map<ObjectNode, ObjectNode> briefOf = new IdentityHashMap<ObjectNode, ObjectNode>();
        List<ObjectNode> all = data.rows(ExpKinds.APPLICANT);
        for (ObjectNode r : all) {
            String id = s(r, "applicant_id");
            List<ExpQuestions.QSet> sets = ctx.setsOf(r);
            boolean anyLocked = false;
            for (ExpQuestions.QSet set : sets) {
                byStatus.put(set.status, Integer.valueOf(byStatus.get(set.status).intValue() + 1));
                anyLocked = anyLocked || set.locked;
            }
            if (anyLocked) {
                locked++;
            }
            String state = ExpQuestions.stateOf(sets);
            if ("OK".equals(state)) {
                ok++;
            } else if ("CHECK".equals(state)) {
                check++;
            } else {
                running++;
            }
            ArrayNode files = attachments.filesOf(data, records, id);
            ObjectNode brief = ExpAttachments.brief(files);
            for (JsonNode f : files) {
                fileTotal++;
                String st = f.path("status").asText();
                fileByStatus.put(st, Integer.valueOf(fileByStatus.get(st).intValue() + 1));
                if ("OCR".equals(f.path("method").asText())) {
                    ocr++;
                } else {
                    text++;
                }
            }
            String fileState = brief.path("state").asText();
            if ("CHECK".equals(fileState)) {
                fileCheck++;
            } else if ("RUNNING".equals(fileState)) {
                fileRunning++;
            } else if ("NONE".equals(fileState)) {
                noFile++;
            }
            if (brief.path("locked").asBoolean()) {
                fileLocked++;
                if (brief.path("issues").asInt() > 0) {
                    lockedIssues++;
                }
            }
            boolean anyCheck = "CHECK".equals(fileState) || "CHECK".equals(state);
            if (anyCheck) {
                checkCount++;
            }
            // applicantType=NONE: 유형이 없는 지원자만(2026-12-06)
            if ("NONE".equals(type) ? !s(r, "applicant_type").isEmpty() : !type.isEmpty() && !type.equals(s(r, "applicant_type"))) {
                continue;
            }
            if (!k.isEmpty() && !s(r, "name").toLowerCase().contains(k) && !id.toLowerCase().contains(k)) {
                continue;
            }
            if ("Y".equals(needsCheck) && !anyCheck) {
                continue;
            }
            if ("CHECK".equals(questionState) && !"CHECK".equals(state)) {
                continue;
            }
            picked.add(r);
            setsOf.put(r, sets);
            briefOf.put(r, brief);
        }
        PageResponse<ObjectNode> sliced = PageResponse.slice(picked, page, size);
        ObjectNode out = Json.object();
        ArrayNode items = out.putArray("items");
        for (ObjectNode r : sliced.getItems()) {
            ObjectNode item = ExpViews.applicantRow(data, r);
            item.set("attachments", briefOf.get(r));
            ArrayNode qs = item.putArray("questions");
            List<ExpQuestions.QSet> sets = setsOf.get(r);
            for (ExpQuestions.QSet set : sets) {
                qs.add(set.brief());
            }
            item.put("questionState", ExpQuestions.stateOf(sets));
            items.add(item);
        }
        out.put("page", sliced.getPage());
        out.put("size", sliced.getSize());
        out.put("total", sliced.getTotal());

        ObjectNode summary = out.putObject("questionSummary");
        summary.put("total", all.size());
        summary.put("ok", ok);
        summary.put("check", check);
        summary.put("running", running);
        ObjectNode by = summary.putObject("byStatus");
        for (Map.Entry<String, Integer> e : byStatus.entrySet()) {
            by.put(e.getKey(), e.getValue().intValue());
        }
        summary.put("locked", locked);
        // 늘 null 이다. 경력은 첨부파일이 끝나고 일정이 맞춰지면 바로 만들어 저녁 자동 생성의 대상이 아니다
        summary.putNull("lastBatchAt");
        summary.putNull("nextBatchAt");

        ObjectNode fs = out.putObject("attachmentSummary");
        fs.put("total", fileTotal);
        ObjectNode fb = fs.putObject("byStatus");
        for (Map.Entry<String, Integer> e : fileByStatus.entrySet()) {
            fb.put(e.getKey(), e.getValue().intValue());
        }
        ObjectNode fm = fs.putObject("byMethod");
        fm.put("TEXT", text);
        fm.put("OCR", ocr);
        fs.put("check", fileCheck);
        fs.put("running", fileRunning);
        fs.put("noFile", noFile);
        fs.put("locked", fileLocked);
        fs.put("lockedIssues", lockedIssues);
        ExpImport last = store.lastImport();
        fs.put("lastExtractAt", last == null ? null : ExpViews.iso(last.getFinishedAt()));
        out.put("checkCount", checkCount);
        return out;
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
        ExpStore.Snapshot data = store.snapshot();
        return detail(data, questions.context(data, Collections.singletonList(applicantId)), requireApplicant(data, applicantId));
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
        if (reports.lastManual != null && reports.lastManual.getGeneratedAt() != null) {
            String madeAt = ExpViews.iso(reports.lastManual.getGeneratedAt());
            if (regeneratedAt == null || madeAt.compareTo(regeneratedAt) > 0) {
                regeneratedAt = madeAt;
                regeneratedBy = ctx.nameOf(reports.lastManual.getCreatedBy());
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
        ArrayNode interviews = out.putArray("interviews");
        for (ExpQuestions.QSet set : sets) {
            interviews.add(questions.detail(set));
        }
        out.put("questionState", ExpQuestions.stateOf(sets));
        out.set("attachments", files);
        out.put("attachmentState", ExpAttachments.brief(files).path("state").asText());
        return out;
    }

    // ---- 질문 다시 만들기 ----

    /**
     * 그 지원자의 질문을 다시 만든다(지금 쓰는 사전 리포트가 없으면 사전 리포트도). interviewType 을 주면 그 면접 종류(정상이어도), 안 주면 확인이 필요한 면접 종류 모두.
     * 잠겼거나(409 QUESTION_LOCKED), 맞춰진 면접 일정이 없거나(409 QUESTION_NO_SCHEDULE), 만들 수 없는 면접 종류거나(409 QUESTION_NO_AGENT),
     * 이미 만드는 중 · 다시 시도를 기다리는 중이면(409 QUESTION_RUNNING) 받지 않는다.
     */
    @Transactional
    public ObjectNode regenerate(String applicantId, JsonNode body, CurrentUser user) {
        ExpStore.Snapshot data = store.snapshot();
        ObjectNode row = requireApplicant(data, applicantId);
        // 이 지원자의 것만 읽는다(채용 전체를 읽지 않는다)
        ExpQuestions.Ctx ctx = questions.context(data, Collections.singletonList(applicantId));
        String interviewType = body == null ? "" : body.path("interviewType").asText("").trim();
        List<ExpQuestions.QSet> sets = ctx.setsOf(row);
        if (!interviewType.isEmpty()) {
            ExpQuestions.QSet target = regenTarget(sets, interviewType);
            questions.submit(target, user.getEmployeeNo(), ExpQuestionSet.CAUSE_MANUAL);
        } else {
            int submitted = 0;
            for (ExpQuestions.QSet set : sets) {
                if (set.needsCheck() && set.generatable() && !set.inFlight()) {
                    questions.submit(set, user.getEmployeeNo(), ExpQuestionSet.CAUSE_MANUAL);
                    submitted++;
                }
            }
            if (submitted == 0) {
                throw ApiException.conflict("QUESTION_NOTHING", "다시 만들 질문이 없습니다.");
            }
        }
        // 접수한 뒤의 모습(만드는 중)을 돌려준다
        ExpStore.Snapshot after = store.snapshot();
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
            throw ApiException.conflict("QUESTION_LOCKED", "면접일부터는 질문을 다시 만들 수 없습니다.");
        }
        if (target.type != null && !target.kindOff && !target.matched) {
            throw ApiException.conflict("QUESTION_NO_SCHEDULE", "이 면접 종류에 맞춰진 면접 일정이 없어 질문을 만들 수 없습니다.");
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
     * 요청 안에서 Agent 를 부르므로 트랜잭션을 걸지 않는다. 지금 질문이 아닌 id 가 있으면 409 QUESTION_CHANGED, 만들지 못하면 502 REGEN_FAILED.
     */
    public ObjectNode regeneratePicked(String applicantId, JsonNode body, CurrentUser user) {
        ExpStore.Snapshot data = store.snapshot();
        ObjectNode row = requireApplicant(data, applicantId);
        ExpQuestions.Ctx ctx = questions.context(data, Collections.singletonList(applicantId));
        String interviewType = body == null ? "" : body.path("interviewType").asText("").trim();
        if (interviewType.isEmpty()) {
            throw ApiException.badRequest("VALIDATION", "면접 종류를 골라 주세요.");
        }
        ExpQuestions.QSet target = regenTarget(ctx.setsOf(row), interviewType);
        Set<String> picked = questionIds(body);
        if (target.current == null || !target.current.isDone() || !questions.topIds(target.current.getId()).containsAll(picked)) {
            throw ApiException.conflict("QUESTION_CHANGED", "질문이 바뀌었습니다. 화면을 새로 읽어 주세요.");
        }
        ExpQuestionSet made = questions.regenerateSelected(target, user.getEmployeeNo(), picked);
        if (made == null || !made.isDone()) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "REGEN_FAILED", "질문을 다시 만들지 못했습니다. 잠시 뒤에 다시 해 주세요.");
        }
        ExpStore.Snapshot after = store.snapshot();
        return detail(after, questions.context(after, Collections.singletonList(applicantId)), requireApplicant(after, applicantId));
    }

    /** 확인이 필요한 지원자 모두의 질문을 다시 만든다. 응답 { applicants, sets } */
    @Transactional
    public ObjectNode regenerateCheck(CurrentUser user) {
        ExpStore.Snapshot data = store.snapshot();
        ExpQuestions.Ctx ctx = questions.context(data);
        int applicants = 0;
        int count = 0;
        for (ObjectNode row : data.rows(ExpKinds.APPLICANT)) {
            List<ExpQuestions.QSet> targets = new ArrayList<ExpQuestions.QSet>();
            for (ExpQuestions.QSet set : ctx.setsOf(row)) {
                if (set.needsCheck() && set.generatable() && !set.inFlight()) {
                    targets.add(set);
                }
            }
            if (targets.isEmpty()) {
                continue;
            }
            for (ExpQuestions.QSet set : targets) {
                questions.submit(set, user.getEmployeeNo(), ExpQuestionSet.CAUSE_MANUAL);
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
        return out;
    }

    // ---- 첨부파일 다시 추출 ----

    /**
     * 그 지원자의 첨부파일을 다시 추출한다. seq 를 주면 그 파일(정상이어도), 안 주면 확인이 필요한 파일 모두. 응답은 지원자 팝업과 같은 모양.
     * 면접일이 지난 지원자(409 APPLICANT_CLOSED), 없는 파일(404 ATTACHMENT_NOT_FOUND), 이미 추출 중(409 EXTRACT_RUNNING),
     * 다시 추출할 파일이 없음(409 EXTRACT_NOTHING).
     */
    @Transactional
    public ObjectNode reextract(String applicantId, JsonNode body, CurrentUser user) {
        ExpStore.Snapshot data = store.snapshot();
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
