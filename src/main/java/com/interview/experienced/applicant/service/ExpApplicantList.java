package com.interview.experienced.applicant.service;

import static com.interview.experienced.common.service.ExpStore.s;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.common.Times;
import com.interview.common.json.Json;
import com.interview.common.web.PageResponse;
import com.interview.experienced.applicant.dto.ExpApplicantStateRow;
import com.interview.experienced.applicant.mapper.ExperiencedApplicantQueryMapper;
import com.interview.experienced.attachment.entity.ExpAttachment;
import com.interview.experienced.attachment.service.ExpAttachments;
import com.interview.experienced.common.service.ExpKinds;
import com.interview.experienced.common.service.ExpStore;
import com.interview.experienced.common.service.ExpViews;
import com.interview.experienced.common.service.ExperiencedProperties;
import com.interview.experienced.generation.entity.ExpPreInterviewReport;
import com.interview.experienced.generation.service.ExpBriefSummary;
import com.interview.experienced.generation.service.ExpQuestions;
import com.interview.experienced.sync.entity.ExpImport;

import lombok.RequiredArgsConstructor;

/**
 * 관리자 > 경력 > 지원자 목록을 두 번에 나눠 읽어 만든다(GET /experienced/applicants. API 명세 11.2. 2026-12-06).
 * 전에는 채용 전체(지원자 정보 일곱 가지 · 첨부파일의 뽑은 글 · 사전 리포트의 내용까지)를 통째로 읽어 메모리에서 세고 걸렀다
 * (그 구현은 2026-12-06 에 지웠다).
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
     * interviewKinds 는 면접 종류마다의 요약이고, 화면에 보일 쪽의 줄에 지원자 상태 briefState · schedules · scheduleState 를 더한다.
     */
    @Transactional(readOnly = true)
    public ObjectNode list(String q, String applicantType, String questionState, String needsCheck, Integer page, Integer size) {
        return list(q, applicantType, null, null, questionState, needsCheck, page, size);
    }

    /**
     * 2026-12-16(신입 목록과 같은 고르기): applyDeptName(지원부서 이름. 같은 값만), briefState(READY · RUNNING · FAILED · NONE,
     * NOT_READY 는 READY 가 아닌 모두), questionState=OK(정상인 지원자만)를 더했다.
     * 응답의 applyDepts 는 거르기 전 전체의 지원부서 이름이다(고를 값).
     */
    @Transactional(readOnly = true)
    public ObjectNode list(String q, String applicantType, String applyDeptName, String briefState, String questionState, String needsCheck,
            Integer page, Integer size) {
        String k = q == null ? "" : q.trim().toLowerCase();
        String dept = applyDeptName == null ? "" : applyDeptName.trim();
        String briefWant = briefState == null ? "" : briefState.trim();
        java.util.TreeSet<String> depts = new java.util.TreeSet<String>();
        String type = applicantType == null ? "" : applicantType.trim();
        // 면접 종류마다의 요약(지원자 탭 맨 위). 처음 나온 차례(= 에이전트 순서)
        Map<String, KindSummary> kindSummaries = new LinkedHashMap<String, KindSummary>();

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
        List<ExpApplicantStateRow> allFiles = queryMapper.findAttachments(hideBefore);
        Set<String> extracting = extracting(allFiles);
        for (ExpApplicantStateRow f : allFiles) {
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

        ExpBriefSummary briefs = new ExpBriefSummary(queryMapper.findReportStates());
        ExpBriefSummary kindBriefs = new ExpBriefSummary(queryMapper.findKindReportStates());
        List<String> picked = new ArrayList<String>();
        final Map<String, String> receivedOf = new HashMap<String, String>();
        for (ObjectNode r : all) {
            String id = s(r, "applicant_id");
            receivedOf.put(id, s(r, "first_received_at"));
            if (!s(r, "apply_dept_name").isEmpty()) {
                depts.add(s(r, "apply_dept_name"));
            }
            List<ExpQuestions.QSet> sets = ctx.setsOf(r);
            boolean anyLocked = false;
            for (ExpQuestions.QSet set : sets) {
                byStatus.put(set.status, Integer.valueOf(byStatus.get(set.status).intValue() + 1));
                anyLocked = anyLocked || set.locked;
                String t = set.agent.getInterviewType();
                KindSummary ks = kindSummaries.get(t);
                if (ks == null) {
                    ks = new KindSummary(set.agent.getName());
                    kindSummaries.put(t, ks);
                }
                ks.add(set, set.matched && set.interviewDate != null);
                if (!set.kindOff && !"SKIPPED".equals(set.status)) {
                    String kindBrief = kindBriefState(briefs, kindBriefs, id, set);
                    // 기술면접이 끝나기를 기다리는 HR면접은 미생성으로 세지 않는다
                    ks.addBrief("NONE".equals(kindBrief) && set.waitingFor != null ? "WAITING" : kindBrief);
                }
                if (ExperiencedApplicantService.regenTarget(set, t)) {
                    ks.regenTargets++;
                }
                if (!extracting.contains(id) && briefTarget(briefs, kindBriefs, id, set)) {
                    ks.briefTargets++;
                }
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
            if ("OK".equals(questionState) && !"OK".equals(state)) {
                continue;
            }
            if (!dept.isEmpty() && !dept.equals(s(r, "apply_dept_name"))) {
                continue;
            }
            if (!briefWant.isEmpty() && ("NOT_READY".equals(briefWant) ? "READY".equals(briefs.stateOf(id)) : !briefWant.equals(briefs.stateOf(id)))) {
                continue;
            }
            picked.add(id);
        }
        // 정렬(2026-12-16 사용자 결정): 처음 받은 때가 최신인 지원자가 먼저. 같으면 지원자ID 순서
        java.util.Collections.sort(picked, new java.util.Comparator<String>() {
            @Override
            public int compare(String a, String b) {
                int c = receivedOf.get(b).compareTo(receivedOf.get(a));
                return c != 0 ? c : a.compareTo(b);
            }
        });

        // 2. 화면에 보일 쪽의 지원자만 자세히 읽는다
        PageResponse<String> sliced = PageResponse.slice(picked, page, size);
        ObjectNode out = Json.object();
        ArrayNode items = out.putArray("items");
        if (!sliced.getItems().isEmpty()) {
            List<String> ids = sliced.getItems();
            ExpStore.Snapshot data = store.snapshot(ids);
            // NEW 표시(2026-12-16 사용자 결정 "최초 등록일 +1일"): 처음 받은 날과 그다음 날까지
            String newSince = Times.today().minusDays(1).toString();
            ExpQuestions.Ctx pageCtx = questions.context(data, ids);
            Map<String, ExpAttachment> records = attachments.of(ids);
            for (String id : ids) {
                ObjectNode r = data.applicant(id);
                if (r == null) {
                    continue;
                }
                ObjectNode item = ExpViews.applicantRow(data, r);
                String first = receivedOf.get(id);
                item.put("isNew", first != null && first.length() >= 10 && first.substring(0, 10).compareTo(newSince) >= 0);
                item.set("attachments", ExpAttachments.brief(attachments.filesOf(data, records, id)));
                ArrayNode qs = item.putArray("questions");
                List<ExpQuestions.QSet> sets = pageCtx.setsOf(r);
                for (ExpQuestions.QSet set : sets) {
                    ObjectNode one = set.brief();
                    one.put("briefState", kindBriefState(briefs, kindBriefs, id, set));
                    qs.add(one);
                }
                item.put("questionState", ExpQuestions.stateOf(sets));
                putStates(item, pageCtx.reportsOf(id), sets);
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

        // 지원자 탭의 요약(2026-12-16): 사전 리포트 생성 상태. 거르기 전 전체(숨기지 않는 지원자)
        briefs.write(out.putObject("briefSummary"), allIds);
        ArrayNode deptNames = out.putArray("applyDepts");
        for (String d : depts) {
            deptNames.add(d);
        }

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
        ArrayNode ks = out.putArray("interviewKinds");
        for (Map.Entry<String, KindSummary> e : kindSummaries.entrySet()) {
            ObjectNode o = ks.addObject();
            o.put("interviewType", e.getKey());
            e.getValue().write(o);
        }
        return out;
    }

    /** 상태마다 0 으로 시작하는 수(byStatus 의 차례). */
    private static Map<String, Integer> statusCounts() {
        Map<String, Integer> byStatus = new LinkedHashMap<String, Integer>();
        for (String st : new String[] { "OK", "SHORT", "FALLBACK", "FAILED", "NONE", "RUNNING", "RETRY", "SKIPPED" }) {
            byStatus.put(st, Integer.valueOf(0));
        }
        return byStatus;
    }

    /** 면접 종류 하나의 요약(interviewKinds 의 한 줄. 지원자 한 명에 묶음 하나. 신입 NewGradApplicantList 와 같은 모양). */
    private static final class KindSummary {
        final String name;
        int total;
        int ok;
        int check;
        int running;
        int generated;
        int locked;
        /** 그 면접 종류에 맞춰진 면접 일정이 있는 지원자 수(2026-12-16). */
        int scheduled;
        /** 그 면접 종류를 골라 "모두 다시 만들기"를 누르면 접수될 지원자 수(확인이 필요하고 만들 수 있고 만드는 중이 아니다. 2026-12-18). */
        int regenTargets;
        /** 그 면접 종류를 골라 "사전 리포트가 없는 지원자 모두 만들기"를 누르면 접수될 지원자 수(briefTarget. 2026-12-30. 신입과 같다). */
        int briefTargets;
        /** 사전 리포트의 상태마다의 수(줄의 questions[].briefState 와 같은 규칙. 쓰지 않는 면접 종류는 세지 않는다. 2026-12-30). */
        final Map<String, Integer> briefs = new LinkedHashMap<String, Integer>();
        final Map<String, Integer> byStatus = statusCounts();

        KindSummary(String name) {
            this.name = name;
        }

        void add(ExpQuestions.QSet set, boolean hasSchedule) {
            total++;
            if (hasSchedule) {
                scheduled++;
            }
            byStatus.put(set.status, Integer.valueOf(byStatus.get(set.status).intValue() + 1));
            if (set.inFlight()) {
                running++;
            } else if (set.needsCheck()) {
                check++;
            } else {
                ok++;
            }
            if (set.current != null) {
                generated++;
            }
            if (set.locked) {
                locked++;
            }
        }

        void addBrief(String state) {
            briefs.put(state, Integer.valueOf(briefs.containsKey(state) ? briefs.get(state).intValue() + 1 : 1));
        }

        void write(ObjectNode o) {
            o.put("name", name);
            o.put("total", total);
            o.put("ok", ok);
            o.put("check", check);
            o.put("running", running);
            o.put("generated", generated);
            ObjectNode by = o.putObject("byStatus");
            for (Map.Entry<String, Integer> e : byStatus.entrySet()) {
                by.put(e.getKey(), e.getValue().intValue());
            }
            o.put("locked", locked);
            o.put("scheduled", scheduled);
            o.put("regenTargets", regenTargets);
            o.put("briefTargets", briefTargets);
            ObjectNode bs = o.putObject("briefs");
            for (String st : new String[] { "READY", "RUNNING", "FAILED", "NONE", "WAITING" }) {
                bs.put(st.toLowerCase(), briefs.containsKey(st) ? briefs.get(st).intValue() : 0);
            }
        }
    }

    /**
     * "사전 리포트가 없는 지원자 모두 만들기"가 접수할 것인가(2026-12-30. 목록의 수와 접수가 같은 규칙을 쓴다): 공통 부분이나 그 면접 종류의 리포트가 미생성 · 실패고,
     * 만들 수 있고 잠기지 않았고 만드는 중이 아니다. 기술면접이 끝나기를 기다리는 HR면접은 넣지 않는다.
     * 공통 부분을 만드는 중이어도 넣는다: 기술면접을 접수하고 이어서 HR면접을 접수하면 공통 부분은 이미 만드는 중이다.
     * 첨부파일을 받는 중 · 추출하는 중인 지원자({@link #extracting})는 부르는 쪽이 먼저 뺀다.
     */
    static boolean briefTarget(ExpBriefSummary common, ExpBriefSummary kinds, String id, ExpQuestions.QSet set) {
        return (missing(common.stateOf(id)) || missing(kinds.stateOf(id, set.agent.getId()))) && set.generatable() && !set.locked && !set.inFlight() && set.waitingFor == null;
    }

    /**
     * 첨부파일을 받는 중 · 추출하는 중인 지원자(지원자 ID). 지금 만들면 첨부파일 없이 만들고, 추출이 끝나면 또 만든다(2026-12-30 PR 검토. 자동 생성과 같은 기준).
     */
    static Set<String> extracting(List<ExpApplicantStateRow> files) {
        Set<String> ids = new HashSet<String>();
        for (ExpApplicantStateRow f : files) {
            if (ExpAttachment.WAITING.equals(f.getExtractionStatus()) || ExpAttachment.RUNNING.equals(f.getExtractionStatus())) {
                ids.add(f.getApplicantNumber());
            }
        }
        return ids;
    }

    private static boolean missing(String state) {
        return "NONE".equals(state) || "FAILED".equals(state);
    }

    /** 면접 종류마다의 사전 리포트 상태(2026-12-30): 공통 부분이 있어야 그 면접 종류의 리포트를 만든다. */
    private static String kindBriefState(ExpBriefSummary common, ExpBriefSummary kinds, String id, ExpQuestions.QSet set) {
        String state = common.stateOf(id);
        return "READY".equals(state) ? kinds.stateOf(id, set.agent.getId()) : state;
    }

    /**
     * 지원자 상태(2026-12-15. 신입 10.2 와 같은 모양).
     * <br>- briefState: 사전 리포트. RUNNING(만드는 중 · 다시 시도 기다림) · READY(지금 쓰는 줄이 있다) · FAILED(만들지 못했고 지금 쓰는 줄이 없다) · NONE(만든 적 없다)
     * <br>- schedules: 그 지원자의 면접 종류마다 { interviewType, name, date|null }. date 는 그 면접 종류에 맞춰진(MATCHED) 일정의 날짜
     * <br>- scheduleState: ALL(모든 면접 종류에 일정) · PARTIAL(일부만) · NONE(없음)
     */
    static void putStates(ObjectNode item, ExpQuestions.Reports reports, List<ExpQuestions.QSet> sets) {
        String brief;
        if (reports.latest != null && reports.latest.isInFlight()) {
            brief = "RUNNING";
        } else if (reports.current != null) {
            brief = "READY";
        } else if (reports.latest != null && ExpPreInterviewReport.FAILED.equals(reports.latest.getGenerationStatus())) {
            brief = "FAILED";
        } else {
            brief = "NONE";
        }
        item.put("briefState", brief);
        ArrayNode schedules = item.putArray("schedules");
        int have = 0;
        for (ExpQuestions.QSet set : sets) {
            String date = set.matched ? set.interviewDate : null;
            ObjectNode o = schedules.addObject();
            o.put("interviewType", set.agent.getInterviewType());
            o.put("name", set.agent.getName());
            o.put("date", date);
            if (date != null) {
                have++;
            }
        }
        item.put("scheduleState", have == 0 ? "NONE" : have == sets.size() ? "ALL" : "PARTIAL");
    }
}
