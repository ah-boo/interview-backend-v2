package com.interview.newgrad.generation.service;

import static com.interview.newgrad.common.service.NewGradStore.s;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.common.Times;
import com.interview.common.json.Json;
import com.interview.newgrad.common.service.NewGradKinds;
import com.interview.newgrad.common.service.NewGradStore;

/**
 * 지원자의 사전 리포트: { headline, points[], checks[], history[{ label, text }], excluded[] }.
 * - 이력(history)은 올린 줄에서 그대로 만든다(학력, 경력, 대내외활동, 수상, 어학 · 자격).
 * - 한 줄 요약(headline) · 주요 내용(points) · 확인할 점(checks)은 AI 가 만든 사전 리포트(ITV_NEW_PRE_RPT 의 headline · keyPoints · checkPoints)에서 온다.
 *   아직 만들지 않았으면 headline 은 올린 줄로 만들고(전공 · 학력 · 지원 직군 · 학점) points 와 checks 는 비운다.
 * - excluded 는 읽지 않은 블라인드 항목의 이름이다.
 * - applyEducation · totalCareer(API 명세 10.2): 올린 기본사항 · 경력 줄에서 만든 글. 사전 리포트 칸 맨 위에 보인다.
 */
public final class NewGradBrief {

    private static final Map<String, String> BLIND_LABELS = new LinkedHashMap<String, String>();
    static {
        BLIND_LABELS.put("birthDate", "생년월일");
        BLIND_LABELS.put("nationality", "국적");
        BLIND_LABELS.put("military", "병역");
        BLIND_LABELS.put("schoolRegion", "학교지역");
        BLIND_LABELS.put("gender", "성별");
        BLIND_LABELS.put("family", "가족사항");
        BLIND_LABELS.put("address", "주소");
    }

    private NewGradBrief() {
    }

    /**
     * content: 그 지원자의 지금 쓰는 사전 리포트의 내용(없으면 null). 지원자 정보(기본사항)가 없으면 null 을 돌려준다.
     * blinded: 지원자 정보 파일에서 읽지 않는 블라인드 항목의 이름(없으면 null).
     */
    public static ObjectNode of(NewGradStore.Snapshot data, String applicantNo, JsonNode content, List<String> blinded) {
        List<ObjectNode> basics = data.of(NewGradKinds.APPLICANT, applicantNo);
        if (basics.isEmpty()) {
            return null;
        }
        ObjectNode a = basics.get(0);
        List<ObjectNode> edus = data.of(NewGradKinds.EDUCATION, applicantNo);
        ObjectNode last = null;
        for (ObjectNode e : edus) {
            if ("Y".equalsIgnoreCase(s(e, "is_apply_education"))) {
                last = e;
                break;
            }
        }
        if (last == null && !edus.isEmpty()) {
            last = edus.get(edus.size() - 1);
        }
        JsonNode summary = content;
        boolean made = summary != null && summary.isObject();

        ObjectNode out = Json.object();
        String headline = made ? summary.path("headline").asText("") : "";
        if (headline.isEmpty()) {
            String gpa = last == null || s(last, "gpa_converted").isEmpty() ? ""
                    : "학점 " + s(last, "gpa_converted") + (s(last, "gpa_max").isEmpty() ? "" : " / " + s(last, "gpa_max"));
            headline = NewGradCandidates.join(" · ",
                    last == null ? s(a, "final_education") : NewGradCandidates.join(" ", s(last, "major_name"), s(last, "edu_level")),
                    s(a, "job_category").isEmpty() ? "" : s(a, "job_category") + " 지원", gpa);
        }
        out.put("headline", headline);
        ArrayNode points = out.putArray("points");
        ArrayNode checks = out.putArray("checks");
        if (made) {
            for (JsonNode p : summary.path("keyPoints")) {
                points.add(p.asText(""));
            }
            for (JsonNode c : summary.path("checkPoints")) {
                checks.add(c.asText(""));
            }
        }
        ArrayNode history = out.putArray("history");
        for (ObjectNode e : edus) {
            String period = NewGradCandidates.join(" ~ ", s(e, "admission_ym"), s(e, "graduation_ym"))
                    + (s(e, "graduation_status").isEmpty() ? "" : "(" + s(e, "graduation_status") + ")");
            String gpa = s(e, "gpa_converted").isEmpty() ? ""
                    : "학점 " + s(e, "gpa_converted") + (s(e, "gpa_max").isEmpty() ? "" : " / " + s(e, "gpa_max"));
            add(history, "학력", NewGradCandidates.join(" · ", s(e, "edu_level"),
                    NewGradCandidates.join(" ", s(e, "school_name"), s(e, "major_name")), period, gpa));
        }
        for (ObjectNode c : data.of(NewGradKinds.CAREER, applicantNo)) {
            add(history, "경력", NewGradCandidates.join(" · ",
                    NewGradCandidates.join(" ", s(c, "company_name"), s(c, "department"), s(c, "position")), s(c, "career_detail")));
        }
        for (ObjectNode x : data.of(NewGradKinds.ACTIVITY, applicantNo)) {
            String period = NewGradCandidates.join(" ~ ", s(x, "start_ym"), s(x, "end_ym"));
            add(history, "대내외활동", NewGradCandidates.join(" · ", s(x, "activity_name") + (period.isEmpty() ? "" : "(" + period + ")"),
                    s(x, "activity_detail")));
        }
        for (ObjectNode w : data.of(NewGradKinds.AWARD, applicantNo)) {
            add(history, "수상", NewGradCandidates.join(" · ", NewGradCandidates.join(" ", s(w, "award_ym"), s(w, "award_name")),
                    s(w, "award_org")));
        }
        for (ObjectNode c : data.of(NewGradKinds.CERTIFICATE, applicantNo)) {
            String score = s(c, "score").isEmpty() || "0".equals(s(c, "score")) ? "" : s(c, "score") + "점";
            add(history, "어학".equals(s(c, "category")) ? "어학" : "자격",
                    NewGradCandidates.join(" ", s(c, "cert_name"), s(c, "cert_grade"), score));
        }
        // 빠진 항목: 파일에 있었지만 읽지 않은 블라인드 항목 + AI 가 글에서 걸러 낸 항목
        Set<String> excluded = new LinkedHashSet<String>();
        if (blinded != null) {
            excluded.addAll(blinded);
        }
        if (made) {
            for (JsonNode x : summary.path("excluded")) {
                excluded.add(x.asText(""));
            }
        }
        // 학력 · 경력 요약의 줄(2026-12-27. API 명세 18.7): 학력은 올린 줄, 경력 · 대내외활동은 AI 가 줄인 줄. 아직 없으면 null
        out.set("careerSummary", com.interview.agent.dto.NewGradAgentDtos.CareerSummary.lines(content, history));
        out.put("applyEducation", applyEducation(a));
        out.put("totalCareer", totalCareer(data.of(NewGradKinds.CAREER, applicantNo), Times.today()));
        ArrayNode ex = out.putArray("excluded");
        List<String> seen = new ArrayList<String>();
        for (String key : excluded) {
            String label = BLIND_LABELS.containsKey(key) ? BLIND_LABELS.get(key) : key;
            if (!seen.contains(label)) {
                seen.add(label);
                ex.add(label);
            }
        }
        return out;
    }

    /** 기본사항의 "지원학력 졸업여부"(예 학사 졸업예정). 지원학력이 비어 있으면 "": 다른 학력으로 채우지 않는다(2026-12-31 사용자 결정). */
    public static String applyEducation(ObjectNode basic) {
        String level = s(basic, "apply_education");
        return level.isEmpty() ? "" : NewGradCandidates.join(" ", level, s(basic, "graduation_status"));
    }

    /**
     * 인턴을 포함한 경력 기간. 인턴 줄이 있으면 인턴만 센 기간을 붙인다(예 "1년 8개월 (인턴 6개월)"). 줄이 없으면 "경력없음"(2026-12-31 사용자 결정).
     */
    public static String totalCareer(List<ObjectNode> careers, java.time.LocalDate today) {
        if (careers.isEmpty()) {
            return "경력없음";
        }
        List<ObjectNode> interns = new ArrayList<ObjectNode>();
        for (ObjectNode c : careers) {
            if ("Y".equalsIgnoreCase(s(c, "is_intern"))) {
                interns.add(c);
            }
        }
        return period(careers, today) + (interns.isEmpty() ? "" : " (인턴 " + period(interns, today) + ")");
    }

    /**
     * 입사년월 ~ 퇴직년월(재직 중이면 이번 달까지)의 달 수를 "n년 m개월"로. 겹친 달은 한 번만 센다.
     * 퇴사했는데 퇴직년월이 없는 줄은 언제까지인지 몰라 세지 않는다. 셀 수 있는 줄이 없으면 "n건".
     */
    private static String period(List<ObjectNode> careers, java.time.LocalDate today) {
        Set<Integer> months = new HashSet<Integer>();
        for (ObjectNode c : careers) {
            Integer from = yearMonth(s(c, "join_year_month"));
            Integer to = "Y".equalsIgnoreCase(s(c, "is_employed")) ? null : yearMonth(s(c, "leave_year_month"));
            if (from == null || (to == null && "N".equalsIgnoreCase(s(c, "is_employed")))) {
                continue;
            }
            int end = to != null ? to.intValue() : today.getYear() * 12 + today.getMonthValue() - 1;
            for (int month = from.intValue(); month <= end; month++) {
                months.add(month);
            }
        }
        if (months.isEmpty()) {
            return careers.size() + "건";
        }
        int y = months.size() / 12;
        int m = months.size() % 12;
        return y > 0 ? y + "년" + (m > 0 ? " " + m + "개월" : "") : m + "개월";
    }

    /** "2024-03" · "202403" 을 달 수(연 * 12 + 월 - 1)로. 알 수 없으면 null. */
    private static Integer yearMonth(String ym) {
        String d = ym == null ? "" : ym.replaceAll("[^0-9]", "");
        if (d.length() != 6) {
            return null;
        }
        int month = Integer.parseInt(d.substring(4));
        return month < 1 || month > 12 ? null : Integer.valueOf(Integer.parseInt(d.substring(0, 4)) * 12 + month - 1);
    }

    private static void add(ArrayNode history, String label, String text) {
        if (text.isEmpty()) {
            return;
        }
        ObjectNode item = history.addObject();
        item.put("label", label);
        item.put("text", text);
    }
}
