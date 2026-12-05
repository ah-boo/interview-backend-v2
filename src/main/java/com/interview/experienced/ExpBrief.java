package com.interview.experienced;

import static com.interview.experienced.ExpStore.join;
import static com.interview.experienced.ExpStore.s;
import static com.interview.experienced.ExpStore.ym;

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

/**
 * 경력 지원자의 사전 리포트(화면의 모양).
 * - 이력(history)은 가져온 줄에서 그대로 만든다(학력, 근무경력, 연구경력, 활동, 첨부파일).
 * - 한 줄 요약(headline) · 주요 내용(points) · 확인할 점(checks)은 AI 가 만든 요약(브리핑의 headline · keyPoints · checkPoints)에서 온다.
 *   (새 표 `experienced_pre_interview_report` 의 내용. 2026-12-05)
 *   아직 만들지 않았으면 headline 은 가져온 줄로 만들고(최종 학력 · 대표 경력) points 와 checks 는 비운다.
 * - excluded 는 저장하지 않은 블라인드 항목의 이름이다.
 */
final class ExpBrief {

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
    static String blindName(String column) {
        if (column.startsWith("military")) {
            return "military";
        }
        if (column.startsWith("birth")) {
            return "birthDate";
        }
        return column;
    }

    /** content: 지금 쓰는 사전 리포트의 내용(요약과 excluded. 없으면 null). failedDocs: 추출에 실패한 첨부파일의 순번. 지원자가 없으면 null. */
    static ObjectNode of(ExpStore.Snapshot data, String applicantId, JsonNode content, Set<Integer> failedDocs) {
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

    private static void add(ArrayNode history, String label, String text) {
        if (text.isEmpty()) {
            return;
        }
        ObjectNode item = history.addObject();
        item.put("label", label);
        item.put("text", text);
    }
}
