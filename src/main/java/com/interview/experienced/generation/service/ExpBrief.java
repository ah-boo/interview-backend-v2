package com.interview.experienced.generation.service;

import static com.interview.experienced.common.service.ExpStore.join;
import static com.interview.experienced.common.service.ExpStore.s;
import static com.interview.experienced.common.service.ExpStore.ym;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.common.json.Json;
import com.interview.experienced.common.service.ExpKinds;
import com.interview.experienced.common.service.ExpStore;
import com.interview.experienced.common.service.ExpViews;

/**
 * 경력 지원자의 사전 리포트(화면의 모양).
 * - 이력(history)은 가져온 줄에서 그대로 만든다(학력, 근무경력, 연구경력, 활동, 첨부파일).
 * - 한 줄 요약(headline) · 주요 내용(points) · 확인할 점(checks)은 AI 가 만든 요약(브리핑의 headline · keyPoints · checkPoints)에서 온다.
 *   (새 표 `ITV_EXP_PRE_RPT` 의 내용. 2026-12-05)
 *   아직 만들지 않았으면 headline 은 가져온 줄로 만들고(최종 학력 · 대표 경력) points 와 checks 는 비운다.
 * - excluded 는 저장하지 않은 블라인드 항목의 이름이다.
 * - finalEducation · totalCareer(2026-12-15. API 명세 11.2): 가져온 학력 · 근무경력 줄에서 만든 글. 사전 리포트 칸 맨 위에 보인다(신입과 같은 자리).
 */
public final class ExpBrief {

    private static final Map<String, String> BLIND_LABELS = new LinkedHashMap<String, String>();
    static {
        BLIND_LABELS.put("gender", "성별");
        BLIND_LABELS.put("nationality", "국적");
        BLIND_LABELS.put("military", "병역");
        BLIND_LABELS.put("birthDate", "생년월일");
        BLIND_LABELS.put("family", "가족사항");
        BLIND_LABELS.put("address", "주소");
    }

    private ExpBrief() {
    }

    /** 블라인드 칸 이름 → 항목 이름(gender, nationality, military). 모르는 칸은 칸 이름 그대로. */
    public static String blindName(String column) {
        if (column.startsWith("military")) {
            return "military";
        }
        if (column.startsWith("birth")) {
            return "birthDate";
        }
        return column;
    }

    /** content: 지금 쓰는 사전 리포트의 내용(요약과 excluded. 없으면 null). failedDocs: 추출에 실패한 첨부파일의 순번. 지원자가 없으면 null. */
    public static ObjectNode of(ExpStore.Snapshot data, String applicantId, JsonNode content, Set<Integer> failedDocs) {
        ObjectNode a = data.applicant(applicantId);
        if (a == null) {
            return null;
        }
        List<ObjectNode> edus = data.of(ExpKinds.EDUCATION, applicantId);
        ObjectNode last = null;
        for (ObjectNode e : edus) {
            if ("Y".equalsIgnoreCase(s(e, "is_final_education"))) {
                last = e;
                break;
            }
        }
        if (last == null && !edus.isEmpty()) {
            last = edus.get(edus.size() - 1);
        }
        List<ObjectNode> works = data.of(ExpKinds.WORK, applicantId);
        ObjectNode main = ExpViews.mainCareer(works);
        JsonNode summary = content;
        boolean made = summary != null && summary.isObject();

        ObjectNode out = Json.object();
        String headline = made ? summary.path("headline").asText("") : "";
        if (headline.isEmpty()) {
            headline = join(" · ", last == null ? "학력 없음" : join(" · ", s(last, "edu_level"), s(last, "major_name")),
                    main == null ? "근무경력 없음" : join(" ", s(main, "company_name"), s(main, "job_duty")));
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
            String level = s(e, "edu_level") + ("Y".equalsIgnoreCase(s(e, "is_integrated_phd")) ? "(석박사통합)" : "");
            add(history, "학력", join(" · ", level, join(" ", s(e, "school_name"), s(e, "major_name")),
                    join(" ~ ", ym(s(e, "admission_date")), ym(s(e, "graduation_date"))), s(e, "lab_name")));
        }
        for (ObjectNode w : works) {
            add(history, "근무경력", join(" · ", s(w, "company_name"), s(w, "job_duty"),
                    join(" ~ ", ym(s(w, "join_date")), s(w, "leave_date").isEmpty() ? "재직 중" : ym(s(w, "leave_date"))),
                    s(w, "responsibilities")));
        }
        for (ObjectNode x : data.of(ExpKinds.RESEARCH, applicantId)) {
            String period = join(" ~ ", ym(s(x, "start_date")), ym(s(x, "end_date")));
            add(history, "연구경력", join(" · ", s(x, "research_org"), s(x, "research_title") + (period.isEmpty() ? "" : "(" + period + ")")));
        }
        for (ObjectNode x : data.of(ExpKinds.ACTIVITY, applicantId)) {
            add(history, "활동", join(" · ", s(x, "activity_name"), s(x, "activity_detail")));
        }
        List<String> docs = new ArrayList<String>();
        for (ObjectNode d : data.of(ExpKinds.ATTACHMENT, applicantId)) {
            docs.add(s(d, "doc_type") + (failedDocs.contains(Integer.valueOf(ExpStore.n(d, "seq"))) ? "(추출 실패)" : ""));
        }
        if (!docs.isEmpty()) {
            add(history, "첨부파일", join(", ", docs.toArray(new String[0])));
        }
        // 학력 · 경력 요약의 줄(2026-12-27. API 명세 18.7): 학력은 가져온 줄, 경력은 AI 가 줄인 줄. 아직 없으면 null
        out.set("careerSummary", com.interview.agent.dto.NewGradAgentDtos.CareerSummary.lines(content, history));
        out.put("finalEducation", finalEducation(edus));
        out.put("totalCareer", totalCareer(works, com.interview.common.Times.today()));
        // 빠진 항목: 받았지만 저장하지 않은 블라인드 항목 + AI 가 글에서 걸러 낸 항목
        Set<String> excluded = new LinkedHashSet<String>(ExpCandidates.blinded(data));
        if (made) {
            for (JsonNode x : summary.path("excluded")) {
                excluded.add(x.asText(""));
            }
        }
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

    /** 가장 높은 학위의 "학위 졸업여부"(예 박사 졸업). 석박사통합은 박사로 본다. 학력 줄이 없으면 "". */
    public static String finalEducation(List<ObjectNode> edus) {
        ObjectNode best = null;
        int rank = Integer.MAX_VALUE;
        for (ObjectNode e : edus) {
            int r = "Y".equalsIgnoreCase(s(e, "is_integrated_phd")) ? 0 : LEVELS.indexOf(s(e, "edu_level").replace(" ", ""));
            r = r < 0 ? LEVELS.size() : r;
            if (best == null || r < rank) {
                best = e;
                rank = r;
            }
        }
        if (best == null) {
            return "";
        }
        String level = "Y".equalsIgnoreCase(s(best, "is_integrated_phd")) ? "박사" : s(best, "edu_level");
        return join(" ", level, s(best, "graduation_status"));
    }

    /**
     * 근무경력 줄의 입사일 ~ 퇴사일(재직 중이거나 퇴사일이 없으면 이번 달까지)을 더한 기간 "n년 m개월" · "m개월".
     * 날짜가 없어 셀 수 없으면 "n건", 줄이 없으면 "없음". 연구경력은 세지 않는다.
     */
    public static String totalCareer(List<ObjectNode> works, java.time.LocalDate today) {
        if (works.isEmpty()) {
            return "없음";
        }
        Integer total = careerMonths(works, today);
        if (total == null) {
            return works.size() + "건";
        }
        int y = total.intValue() / 12;
        int m = total.intValue() % 12;
        return y > 0 ? y + "년" + (m > 0 ? " " + m + "개월" : "") : m + "개월";
    }

    /** {@link #totalCareer} 의 달 수(대상 조건의 「시스템 계산.총 경력(개월)」과 같은 값). 줄이 없으면 0, 날짜가 없어 셀 수 없으면 null. */
    static Integer careerMonths(List<ObjectNode> works, java.time.LocalDate today) {
        int months = 0;
        boolean counted = works.isEmpty();
        for (ObjectNode w : works) {
            Integer from = yearMonth(s(w, "join_date"));
            if (from == null) {
                continue;
            }
            Integer to = "Y".equalsIgnoreCase(s(w, "is_employed")) ? null : yearMonth(s(w, "leave_date"));
            int end = to != null ? to.intValue() : today.getYear() * 12 + today.getMonthValue() - 1;
            months += Math.max(0, end - from.intValue() + 1);
            counted = true;
        }
        return counted ? Integer.valueOf(months) : null;
    }

    /** "2024-03-01" · "2024-03" · "202403" 을 달 수(연 * 12 + 월 - 1)로. 알 수 없으면 null. */
    private static Integer yearMonth(String date) {
        String d = date == null ? "" : date.replaceAll("[^0-9]", "");
        if (d.length() < 6) {
            return null;
        }
        int month = Integer.parseInt(d.substring(4, 6));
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
