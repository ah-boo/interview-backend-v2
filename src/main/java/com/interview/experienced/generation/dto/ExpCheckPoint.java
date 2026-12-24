package com.interview.experienced.generation.dto;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.databind.JsonNode;
import com.interview.common.json.Json;
import com.interview.experienced.generation.entity.ExpKindReport;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 면접 종류별 리포트({@link ExpKindReport})의 한 칸: 질문 유형 하나의 요약(지원자 정보에 적힌 사실)과 확인할 점(면접에서 물어 확인할 것).
 * 표가 아니다(2026-12-15 사용자 결정: 리포트 줄의 JSON 칸 둘에 넣는다. 그전에는 표 experienced_check_point. 신입 {@code NewGradCheckPoint} 와 같다).
 * <br>- summary_items: [{ questionTypeId, questionTypeName, summary, sources[] }] — 칸마다 하나, 질문을 고를 차례대로
 * <br>- check_points: [{ questionTypeId, questionTypeName, title, content }] — 확인할 점을 만든 칸만
 * <p>2026-12-24 부터는 읽기만 한다: 새 Agent 로 만든 줄에는 요약 칸이 없고 검증해야 할 내용(issue · reason)이 있어, 그것을 확인할 점으로 옮겨 읽는다({@link #read}).
 * <p>질문은 따로 가리키지 않는다: 확인할 점에서 만든 질문(대체 질문이 아닌 첫 질문)은 묶음의 면접 종류별 리포트에서 같은 질문 유형의 칸을 찾는다.
 */
@Getter
@Setter
@NoArgsConstructor
public class ExpCheckPoint {

    /** 리포트 안의 순서(질문 유형을 고를 차례, 1부터). summary_items 의 위치. */
    private Integer sequenceNumber;
    private String questionTypeId;
    /** 만든 때의 질문 유형 이름(화면의 배지). */
    private String questionTypeName;
    /** 요약: 이 질문 유형과 관계있는, 지원자 정보에 적힌 사실 1 ~ 2문장. */
    private String summary;
    /** 요약의 근거가 된 지원자 정보 항목 이름들(예: 대내외활동.활동내용). */
    private List<String> sources = new ArrayList<String>();
    /** 확인할 점의 제목(예: 학업 중 휴학). 만들지 못했으면 null. */
    private String title;
    /** 확인할 점의 설명: 무엇을 물어 확인할지. 제목과 함께 차거나 함께 빈다. */
    private String content;

    /** 리포트 줄의 칸들(차례대로). 다 만들지 않은 줄이면 빈 목록. */
    public static List<ExpCheckPoint> of(ExpKindReport kind) {
        return read(kind == null ? null : kind.getSummaryItems(), kind == null ? null : kind.getCheckPoints());
    }

    static List<ExpCheckPoint> read(JsonNode summaryItems, JsonNode checkPoints) {
        Map<String, JsonNode> points = new HashMap<String, JsonNode>();
        if (checkPoints != null) {
            for (JsonNode c : checkPoints) {
                points.put(c.path("questionTypeId").asText(""), c);
            }
        }
        List<ExpCheckPoint> out = new ArrayList<ExpCheckPoint>();
        if (summaryItems == null) {
            // 2026-12-24 새 Agent 의 리포트: 요약 칸이 없고 검증해야 할 내용만 있다(issue · reason). 앞의 화면과 질문 경로 · 면접 뒤 리포트가 읽을 수 있게
            // 제목 · 설명으로 옮긴다(질문 화면의 확인할 점 · 면접 뒤 리포트가 아직 이 모양을 읽는다)
            for (JsonNode c : checkPoints == null ? Json.array() : checkPoints) {
                if (!c.has("issue")) {
                    continue;
                }
                ExpCheckPoint row = new ExpCheckPoint();
                row.sequenceNumber = Integer.valueOf(out.size() + 1);
                row.questionTypeId = text(c, "questionTypeId");
                row.questionTypeName = text(c, "questionTypeName");
                row.summary = "";
                row.title = text(c, "issue");
                row.content = text(c, "reason");
                for (JsonNode e : c.path("evidence")) {
                    row.sources.add(e.path("source").asText(""));
                }
                out.add(row);
            }
            return out;
        }
        int order = 0;
        for (JsonNode s : summaryItems) {
            ExpCheckPoint row = new ExpCheckPoint();
            row.sequenceNumber = Integer.valueOf(++order);
            row.questionTypeId = text(s, "questionTypeId");
            row.questionTypeName = text(s, "questionTypeName");
            row.summary = text(s, "summary");
            for (JsonNode x : s.path("sources")) {
                String v = x.asText("").trim();
                if (!v.isEmpty()) {
                    row.sources.add(v);
                }
            }
            JsonNode c = points.get(row.questionTypeId == null ? "" : row.questionTypeId);
            if (c != null) {
                row.title = text(c, "title");
                row.content = text(c, "content");
            }
            out.add(row);
        }
        return out;
    }

    /** 그 질문 유형의 칸(없으면 null). */
    public static ExpCheckPoint find(List<ExpCheckPoint> rows, String questionTypeId) {
        if (questionTypeId == null) {
            return null;
        }
        for (ExpCheckPoint row : rows) {
            if (questionTypeId.equals(row.questionTypeId)) {
                return row;
            }
        }
        return null;
    }

    private static String text(JsonNode node, String key) {
        JsonNode v = node.get(key);
        return v == null || v.isNull() ? null : v.asText();
    }
}
