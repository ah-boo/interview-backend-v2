package com.interview.newgrad.applicant.service;

import static com.interview.newgrad.common.service.NewGradStore.s;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.common.json.Json;
import com.interview.common.web.PageResponse;
import com.interview.newgrad.common.service.NewGradKinds;
import com.interview.newgrad.common.service.NewGradStore;
import com.interview.newgrad.generation.dto.NewGradReportStateRow;
import com.interview.newgrad.generation.entity.NewGradPreInterviewReport;
import com.interview.newgrad.generation.mapper.NewGradQuestionQueryMapper;
import com.interview.newgrad.generation.service.NewGradBriefFill;
import com.interview.newgrad.generation.service.NewGradBriefSummary;
import com.interview.newgrad.generation.service.NewGradQuestions;
import com.interview.newgrad.season.entity.NewGradRecruitment;

import lombok.RequiredArgsConstructor;

/**
 * 관리자 > 신입 > 지원자 목록을 두 번에 나눠 읽어 만든다(GET /new-grad/…/applicants. 2026-12-06).
 * 전에는 그 시즌의 지원자 정보 8종(기본사항 80여 칸 · 자기소개서 글 포함)과 사전 리포트의 내용을 통째로 읽어 메모리에서 세고 걸렀다
 * (그 구현은 2026-12-06 에 지웠다).
 *
 * 1. 시즌 전체의 상태: 응답의 요약(questionSummary · applyDivisions)은 거르기 전 전체의 것이고 questionState 로도 거르므로 모든 지원자를 훑어야 한다.
 *    그래서 지원자는 좁은 칸만 조회 매퍼로 읽고(NewGradStore.scheduleSnapshot), 질문 묶음만 읽는다(NewGradQuestions.stateContext. 사전 리포트는 읽지 않는다).
 * 2. 화면에 보일 쪽의 지원자: 그 지원자들의 지원자 정보만 읽어 줄을 만든다(NewGradStore.snapshot(season, 접수번호들)).
 *
 * 질문 묶음의 상태 · 잠금 · 확인 필요를 가르는 규칙과 한 줄의 모양은 옛 구현과 같은 코드가 만든다: 옛 구현과 같은 응답이 나온다.
 *
 * <p>2026-12-14(목업 f658ab4, 사용자 결정 "지원자 목록은 지원자의 상태를 보여주도록 · 리포트 생성 유무, 질문 생성 유무, 면접 일정 유무"):
 * 화면에 보일 쪽의 줄에 지원자 상태 briefState · scheduleState · schedules 를 더한다. 사전 리포트는 그 쪽의 지원자 것만 읽는다.
 */
@Component
@RequiredArgsConstructor
public class NewGradApplicantList {

    private final NewGradStore store;
    private final NewGradQuestions questions;
    private final NewGradQuestionQueryMapper questionQueryMapper;
    private final NewGradBriefFill briefFill;

    /**
     * 지원자 목록. q(이름 · 접수번호), applicantType(유형 코드), applyDivision(지원부문. 같은 값만), questionState=CHECK(확인이 필요한 지원자만) · OK(정상인 지원자만. 2026-12-16)로 거른다.
     * 요약과 지원부문 목록은 거르기 전 시즌 전체의 것이다.
     * interviewKinds 는 면접 종류마다의 요약이다.
     */
    @Transactional(readOnly = true)
    public ObjectNode list(NewGradRecruitment season, String q, String applicantType, String applyDivision, String questionState,
            Integer page, Integer size) {
        return list(season, q, applicantType, applyDivision, null, null, null, questionState, page, size);
    }

    /**
     * 지원자 탭의 고르기(2026-12-16)를 더한 목록: jobCategory(지원 직군. 같은 값만), majorField(전공계열. 같은 값만),
     * briefState(사전 리포트 생성 상태. READY · RUNNING · FAILED · NONE, NOT_READY 는 READY 가 아닌 모두). 고를 값 jobCategories · majorFields 는 거르기 전 시즌 전체의 것이다.
     */
    @Transactional(readOnly = true)
    public ObjectNode list(NewGradRecruitment season, String q, String applicantType, String applyDivision, String jobCategory, String majorField,
            String briefState, String questionState, Integer page, Integer size) {
        // 1. 시즌 전체의 상태(지원자는 좁은 칸만, 질문 묶음만)
        NewGradStore.Snapshot states = store.scheduleSnapshot(season);
        NewGradQuestions.Ctx ctx = questions.stateContext(states);
        String k = q == null ? "" : q.trim().toLowerCase();
        String type = applicantType == null ? "" : applicantType.trim();
        String division = applyDivision == null ? "" : applyDivision.trim();
        String job = jobCategory == null ? "" : jobCategory.trim();
        String major = majorField == null ? "" : majorField.trim();
        String brief = briefState == null ? "" : briefState.trim();
        TreeSet<String> divisions = new TreeSet<String>();
        TreeSet<String> jobs = new TreeSet<String>();
        TreeSet<String> majors = new TreeSet<String>();
        // 사전 리포트 생성 상태(요약과 거르기에 쓴다): 상태 칸만 읽는다
        NewGradBriefSummary briefs = new NewGradBriefSummary(season == null || season.getId() == null ? new ArrayList<NewGradReportStateRow>()
                : questionQueryMapper.findReportStatesOfSeason(season.getId()));
        // 면접 종류별 리포트의 상태(2026-12-18): 면접 종류를 골라 "사전 리포트가 없는 지원자 모두 만들기"를 누르면 잡힐 지원자 수를 센다
        NewGradBriefSummary kindBriefs = new NewGradBriefSummary(season == null || season.getId() == null ? new ArrayList<NewGradReportStateRow>()
                : questionQueryMapper.findKindReportStatesOfSeason(season.getId()));

        int ok = 0;
        int check = 0;
        int running = 0;
        int locked = 0;
        int generated = 0;
        Map<String, Integer> byStatus = statusCounts();
        // 면접 종류마다의 요약(지원자 탭 맨 위). 처음 나온 차례(= 에이전트 순서)
        Map<String, KindSummary> kindSummaries = new LinkedHashMap<String, KindSummary>();
        List<String> picked = new ArrayList<String>();
        Map<String, List<NewGradQuestions.QSet>> setsOf = new HashMap<String, List<NewGradQuestions.QSet>>();
        List<ObjectNode> all = states.rows(NewGradKinds.APPLICANT);
        List<String> allNos = new ArrayList<String>();
        for (ObjectNode r : all) {
            allNos.add(s(r, "applicant_no"));
            List<NewGradQuestions.QSet> sets = ctx.setsOf(r);
            boolean anyLocked = false;
            for (NewGradQuestions.QSet set : sets) {
                byStatus.put(set.status, Integer.valueOf(byStatus.get(set.status).intValue() + 1));
                anyLocked = anyLocked || set.locked;
                if (set.current != null) {
                    generated++;
                }
                String t = set.agent.getInterviewType();
                KindSummary ks = kindSummaries.get(t);
                if (ks == null) {
                    ks = new KindSummary(set.agent.getName());
                    kindSummaries.put(t, ks);
                }
                ks.add(set, states.scheduledDate(s(r, "applicant_no"), t) != null);
                if (!set.kindOff && !"SKIPPED".equals(set.status)) {
                    ks.addBrief(kindBriefState(briefs, kindBriefs, s(r, "applicant_no"), set));
                }
                if (NewGradApplicantService.regenTarget(set, t)) {
                    ks.regenTargets++;
                }
                if (NewGradBriefFill.kindTarget(briefs.stateOf(s(r, "applicant_no")), kindBriefs.stateOf(s(r, "applicant_no"), set.agent.getId()), set)) {
                    ks.briefTargets++;
                }
            }
            if (anyLocked) {
                locked++;
            }
            String state = NewGradQuestions.stateOf(sets);
            if ("OK".equals(state)) {
                ok++;
            } else if ("CHECK".equals(state)) {
                check++;
            } else {
                running++;
            }
            if (!s(r, "apply_division").isEmpty()) {
                divisions.add(s(r, "apply_division"));
            }
            if (!s(r, "job_category").isEmpty()) {
                jobs.add(s(r, "job_category"));
            }
            if (!s(r, "major_field").isEmpty()) {
                majors.add(s(r, "major_field"));
            }
            if (!job.isEmpty() && !job.equals(s(r, "job_category"))) {
                continue;
            }
            if (!major.isEmpty() && !major.equals(s(r, "major_field"))) {
                continue;
            }
            // NOT_READY: 생성(READY)이 아닌 모두(미생성 · 만드는 중 · 실패). 화면의 고르기는 생성 · 미생성 두 가지다
            if (!brief.isEmpty() && ("NOT_READY".equals(brief) ? "READY".equals(briefs.stateOf(s(r, "applicant_no")))
                    : !brief.equals(briefs.stateOf(s(r, "applicant_no"))))) {
                continue;
            }
            if (!type.isEmpty() && !type.equals(s(r, "applicant_type"))) {
                continue;
            }
            if (!division.isEmpty() && !division.equals(s(r, "apply_division"))) {
                continue;
            }
            if (!k.isEmpty() && !s(r, "name").toLowerCase().contains(k) && !s(r, "applicant_no").toLowerCase().contains(k)) {
                continue;
            }
            if ("CHECK".equals(questionState) && !"CHECK".equals(state)) {
                continue;
            }
            // OK(2026-12-16): 모든 면접 종류의 질문이 정상인 지원자만
            if ("OK".equals(questionState) && !"OK".equals(state)) {
                continue;
            }
            picked.add(s(r, "applicant_no"));
            setsOf.put(s(r, "applicant_no"), sets);
        }

        // 2. 화면에 보일 쪽의 지원자만 자세히 읽는다(질문 묶음은 위에서 가른 것을 그대로 쓴다)
        PageResponse<String> sliced = PageResponse.slice(picked, page, size);
        ObjectNode out = Json.object();
        ArrayNode items = out.putArray("items");
        if (!sliced.getItems().isEmpty()) {
            NewGradStore.Snapshot data = store.snapshot(season, sliced.getItems());
            NewGradQuestions.Ctx pageCtx = questions.context(data, sliced.getItems());
            for (String no : sliced.getItems()) {
                List<ObjectNode> rows = data.of(NewGradKinds.APPLICANT, no);
                if (rows.isEmpty()) {
                    continue;
                }
                ObjectNode item = NewGradApplicantService.applicantRow(data, rows.get(0));
                ArrayNode qs = item.putArray("questions");
                List<NewGradQuestions.QSet> sets = setsOf.get(no);
                for (NewGradQuestions.QSet set : sets) {
                    ObjectNode one = set.brief();
                    one.put("briefState", kindBriefState(briefs, kindBriefs, no, set));
                    qs.add(one);
                }
                item.put("questionState", NewGradQuestions.stateOf(sets));
                putStates(item, pageCtx.reportsOf(no), sets, data, no);
                items.add(item);
            }
        }
        out.put("page", sliced.getPage());
        out.put("size", sliced.getSize());
        out.put("total", sliced.getTotal());
        ObjectNode summary = Json.object();
        summary.put("total", all.size());
        summary.put("ok", ok);
        summary.put("check", check);
        summary.put("running", running);
        summary.put("generated", generated);
        ObjectNode by = summary.putObject("byStatus");
        for (Map.Entry<String, Integer> e : byStatus.entrySet()) {
            by.put(e.getKey(), e.getValue().intValue());
        }
        summary.put("locked", locked);
        // 늘 null 이다. 저녁 자동 생성의 때는 GET /admin/night-batch 가 준다(briefing.BriefingNightBatch)
        summary.putNull("lastBatchAt");
        summary.putNull("nextBatchAt");
        out.set("questionSummary", summary);
        // 지원자 탭의 요약(2026-12-16): 사전 리포트 생성 상태. 거르기 전 시즌 전체
        ObjectNode briefSummary = out.putObject("briefSummary");
        briefs.write(briefSummary, allNos);
        // 미생성 · 실패를 차례로 만들고 있는가(2026-12-16. "모두 만들기"를 누른 뒤)
        briefSummary.put("filling", season != null && briefFill.filling(season.getId()));
        ArrayNode ds = out.putArray("applyDivisions");
        for (String d : divisions) {
            ds.add(d);
        }
        ArrayNode js = out.putArray("jobCategories");
        for (String d : jobs) {
            js.add(d);
        }
        ArrayNode ms = out.putArray("majorFields");
        for (String d : majors) {
            ms.add(d);
        }
        ArrayNode ks = out.putArray("interviewKinds");
        for (Map.Entry<String, KindSummary> e : kindSummaries.entrySet()) {
            ObjectNode o = ks.addObject();
            o.put("interviewType", e.getKey());
            e.getValue().write(o);
            // 그 면접 종류를 골라 사전 리포트가 없는 지원자를 차례로 만들고 있는가(2026-12-18)
            o.put("briefFilling", season != null && briefFill.filling(season.getId(), e.getKey()));
        }
        return out;
    }

    /** 면접 종류마다의 사전 리포트 상태(2026-12-30): 공통 부분이 있어야 그 면접 종류의 리포트를 만든다. */
    private static String kindBriefState(NewGradBriefSummary common, NewGradBriefSummary kinds, String no, NewGradQuestions.QSet set) {
        String state = common.stateOf(no);
        return "READY".equals(state) ? kinds.stateOf(no, set.agent.getId()) : state;
    }

    /** 상태마다 0 으로 시작하는 수(byStatus 의 차례). */
    private static Map<String, Integer> statusCounts() {
        Map<String, Integer> byStatus = new LinkedHashMap<String, Integer>();
        for (String st : new String[] { "OK", "SHORT", "FALLBACK", "FAILED", "NONE", "RUNNING", "RETRY", "SKIPPED" }) {
            byStatus.put(st, Integer.valueOf(0));
        }
        return byStatus;
    }

    /** 면접 종류 하나의 요약(interviewKinds 의 한 줄. 지원자 한 명에 묶음 하나). */
    private static final class KindSummary {
        final String name;
        int total;
        int ok;
        int check;
        int running;
        int generated;
        int locked;
        /** 그 면접 종류의 면접 일정이 있는 지원자 수(2026-12-16). */
        int scheduled;
        /** 그 면접 종류를 골라 "모두 다시 만들기"를 누르면 접수될 지원자 수(확인이 필요하고 만들 수 있고 만드는 중이 아니다. 2026-12-18). */
        int regenTargets;
        /** 그 면접 종류를 골라 "사전 리포트가 없는 지원자 모두 만들기"를 누르면 잡힐 지원자 수(2026-12-18). */
        int briefTargets;
        /** 사전 리포트의 상태마다의 수(줄의 questions[].briefState 와 같은 규칙. 쓰지 않는 면접 종류는 세지 않는다. 2026-12-30). */
        final Map<String, Integer> briefs = new LinkedHashMap<String, Integer>();
        final Map<String, Integer> byStatus = statusCounts();

        KindSummary(String name) {
            this.name = name;
        }

        void add(NewGradQuestions.QSet set, boolean hasSchedule) {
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
            for (String st : new String[] { "READY", "RUNNING", "FAILED", "NONE" }) {
                bs.put(st.toLowerCase(), briefs.containsKey(st) ? briefs.get(st).intValue() : 0);
            }
        }
    }

    /**
     * 지원자 상태 두 칸(질문은 questionState 가 있다).
     * <br>- briefState: 사전 리포트. RUNNING(만드는 중 · 다시 시도 기다림) · READY(지금 쓰는 줄이 있다) · FAILED(만들지 못했고 지금 쓰는 줄이 없다) · NONE(만든 적 없다)
     * <br>- schedules: 그 지원자의 면접 종류마다 [interviewType, name, date|null]. 그 면접 종류의 지원자 일정에 줄이 있으면 날짜
     * <br>- scheduleState: ALL(모든 면접 종류에 일정) · PARTIAL(일부만) · NONE(없음)
     */
    static void putStates(ObjectNode item, NewGradQuestions.Reports reports, List<NewGradQuestions.QSet> sets, NewGradStore.Snapshot data,
            String applicantNo) {
        String brief;
        if (reports.latest != null && reports.latest.isInFlight()) {
            brief = "RUNNING";
        } else if (reports.current != null) {
            brief = "READY";
        } else if (reports.latest != null && NewGradPreInterviewReport.FAILED.equals(reports.latest.getGenerationStatus())) {
            brief = "FAILED";
        } else {
            brief = "NONE";
        }
        item.put("briefState", brief);
        ArrayNode schedules = item.putArray("schedules");
        int have = 0;
        for (NewGradQuestions.QSet set : sets) {
            String kind = set.agent.getInterviewType();
            String date = data.scheduledDate(applicantNo, kind);
            ObjectNode o = schedules.addObject();
            o.put("interviewType", kind);
            o.put("name", set.agent.getName());
            o.put("date", date);
            if (date != null) {
                have++;
            }
        }
        item.put("scheduleState", have == 0 ? "NONE" : have == sets.size() ? "ALL" : "PARTIAL");
    }
}
