package com.interview.newgrad.generation.service;

import static com.interview.newgrad.common.service.NewGradStore.s;

import java.util.ArrayList;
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
 * - finalEducation · totalCareer(2026-12-15. API 명세 10.2): 올린 학력 · 경력 줄에서 만든 글. 사전 리포트 칸 맨 위에 보인다.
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
        out.put("finalEducation", finalEducation(edus, s(a, "final_education")));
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

    private static final List<String> LEVELS = java.util.Arrays.asList("박사", "석사", "학사", "전문학사");

    /** 가장 높은 학력의 "학력 졸업여부"(예 학사 졸업예정). 학력 줄이 없으면 기본사항의 최종학력. */
    public static String finalEducation(List<ObjectNode> edus, String fallback) {
        ObjectNode best = null;
        int rank = Integer.MAX_VALUE;
        for (ObjectNode e : edus) {
            int r = LEVELS.indexOf(s(e, "edu_level").replace(" ", ""));
            r = r < 0 ? LEVELS.size() : r;
            if (best == null || r < rank) {
                best = e;
                rank = r;
            }
        }
        return best == null ? fallback : NewGradCandidates.join(" ", s(best, "edu_level"), s(best, "graduation_status"));
    }

    /**
     * 경력 줄의 입사년월 ~ 퇴직년월(재직 중이거나 퇴직년월이 없으면 이번 달까지)을 더한 기간. 모두 인턴이면 "인턴 " 을 붙인다.
     * 날짜가 없어 셀 수 없으면 "n건", 줄이 없으면 "없음".
     */
    public static String totalCareer(List<ObjectNode> careers, java.time.LocalDate today) {
        if (careers.isEmpty()) {
            return "없음";
        }
        int months = 0;
        boolean counted = false;
        boolean allIntern = true;
        for (ObjectNode c : careers) {
            allIntern = allIntern && "Y".equalsIgnoreCase(s(c, "is_intern"));
            Integer from = yearMonth(s(c, "join_year_month"));
            if (from == null) {
                continue;
            }
            Integer to = "Y".equalsIgnoreCase(s(c, "is_employed")) ? null : yearMonth(s(c, "leave_year_month"));
            int end = to != null ? to.intValue() : today.getYear() * 12 + today.getMonthValue() - 1;
            months += Math.max(0, end - from.intValue() + 1);
            counted = true;
        }
        String prefix = allIntern ? "인턴 " : "";
        if (!counted) {
            return prefix + careers.size() + "건";
        }
        int y = months / 12;
        int m = months % 12;
        return prefix + (y > 0 ? y + "년" + (m > 0 ? " " + m + "개월" : "") : m + "개월");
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
