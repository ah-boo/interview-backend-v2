package com.interview.experienced;

import static com.interview.experienced.ExpStore.s;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.common.Times;
import com.interview.common.json.Json;
import com.interview.common.web.PageResponse;

import lombok.RequiredArgsConstructor;

/**
 * 관리자 > 경력 > 지원자 · 질문 목록을 두 번에 나눠 읽어 만든다(GET /experienced/applicants. API 명세 11.2. 2026-12-06).
 * 전에는 채용 전체(지원자 정보 일곱 가지 · 첨부파일의 뽑은 글 · 사전 리포트의 내용까지)를 통째로 읽어 메모리에서 세고 걸렀다
 * (ExperiencedApplicantService.listBySnapshot).
 *
 * 1. 전체 지원자의 상태: 응답의 건수(questionSummary · attachmentSummary · checkCount)는 거르기 전 전체의 것이고
 *    거르기(questionState · needsCheck)도 상태로 하므로 모든 지원자를 훑어야 한다. 그래서 상태를 가르는 좁은 칸만 조회 매퍼로 읽는다
 *    (ExpStore.stateSnapshot · ExpQuestions.stateContext · ExperiencedApplicantQueryMapper.findAttachments).
 * 2. 화면에 보일 쪽의 지원자: 그 지원자들만 자세히 읽어 줄을 만든다(ExpStore.snapshot(ids) · ExpQuestions.context(data, ids)).
 *
 * 상태를 가르는 규칙(질문 묶음의 상태 · 잠금 · 확인 필요, 첨부파일 요약)은 옛 구현과 같은 코드가 한다: 옛 구현과 같은 응답이 나온다.
 */
@Component
@RequiredArgsConstructor
public class ExpApplicantList {

    private final ExpStore store;
    private final ExpQuestions questions;
    private final ExpAttachments attachments;
    private final ExperiencedApplicantQueryMapper queryMapper;
    private final ExperiencedProperties props;

    /**
     * 지원자 목록. q(이름 · 지원자 ID), applicantType(경력유형 코드. NONE 은 유형이 없는 지원자), questionState=CHECK(질문에 확인이 필요한 지원자만),
     * needsCheck=Y(질문이나 첨부파일에 확인이 필요한 지원자만)로 거른다. 요약 셋은 거르기 전 전체의 것이다.
     */
    @Transactional(readOnly = true)
    public ObjectNode list(String q, String applicantType, String questionState, String needsCheck, Integer page, Integer size) {
        String k = q == null ? "" : q.trim().toLowerCase();
        String type = applicantType == null ? "" : applicantType.trim();

        // 1. 전체 지원자의 상태(좁은 칸만)
        ExpStore.Snapshot states = store.stateSnapshot();
        List<ObjectNode> all = states.rows(ExpKinds.APPLICANT);
        List<String> allIds = new ArrayList<String>();
        for (ObjectNode r : all) {
            allIds.add(s(r, "applicant_id"));
        }
        ExpQuestions.Ctx ctx = questions.stateContext(states, allIds);
        LocalDateTime hideBefore = Times.today().minusDays(props.getHideDays()).atStartOfDay();
        Map<String, List<ExpApplicantStateRow>> filesOf = new HashMap<String, List<ExpApplicantStateRow>>();
        for (ExpApplicantStateRow f : queryMapper.findAttachments(hideBefore)) {
            List<ExpApplicantStateRow> list = filesOf.get(f.getApplicantNumber());
            if (list == null) {
                list = new ArrayList<ExpApplicantStateRow>();
                filesOf.put(f.getApplicantNumber(), list);
            }
            list.add(f);
        }

        int ok = 0;
        int check = 0;
        int running = 0;
        int locked = 0;
        int checkCount = 0;
        Map<String, Integer> byStatus = new LinkedHashMap<String, Integer>();
        for (String st : new String[] { "OK", "SHORT", "FALLBACK", "FAILED", "NONE", "RUNNING", "RETRY", "SKIPPED" }) {
            byStatus.put(st, Integer.valueOf(0));
        }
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

        List<String> picked = new ArrayList<String>();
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
            ArrayNode files = ExpAttachments.stateFiles(states.closed(id), filesOf.get(id));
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
            // applicantType=NONE: 유형이 없는 지원자만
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
            picked.add(id);
        }

        // 2. 화면에 보일 쪽의 지원자만 자세히 읽는다
        PageResponse<String> sliced = PageResponse.slice(picked, page, size);
        ObjectNode out = Json.object();
        ArrayNode items = out.putArray("items");
        if (!sliced.getItems().isEmpty()) {
            List<String> ids = sliced.getItems();
            ExpStore.Snapshot data = store.snapshot(ids);
            ExpQuestions.Ctx pageCtx = questions.context(data, ids);
            Map<String, ExpAttachment> records = attachments.of(ids);
            for (String id : ids) {
                ObjectNode r = data.applicant(id);
                if (r == null) {
                    continue;
                }
                ObjectNode item = ExpViews.applicantRow(data, r);
                item.set("attachments", ExpAttachments.brief(attachments.filesOf(data, records, id)));
                ArrayNode qs = item.putArray("questions");
                List<ExpQuestions.QSet> sets = pageCtx.setsOf(r);
                for (ExpQuestions.QSet set : sets) {
                    qs.add(set.brief());
                }
                item.put("questionState", ExpQuestions.stateOf(sets));
                items.add(item);
            }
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
}
