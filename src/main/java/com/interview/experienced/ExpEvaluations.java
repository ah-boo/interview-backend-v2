package com.interview.experienced;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.agentconfig.AgentConfigDtos;
import com.interview.agentconfig.ReportSettingService;
import com.interview.common.ApiException;
import com.interview.common.Times;
import com.interview.common.json.Json;

import lombok.RequiredArgsConstructor;

/**
 * 경력 면접 평가: 면접위원이 끝난 면접에 리포트 항목마다 적는 평가 글(새 표 `experienced_interview_evaluation`. 2026-12-05).
 * 적은 본인만 본다(관리자도 볼 수 없다). AI 리포트에는 넣지 않는다.
 * 항목은 그 면접 종류(에이전트)의 지금 리포트 항목이다. 처음 적을 때 항목 이름 · 순서를 함께 남겨, 항목이 지워져도 적은 글은 그 이름으로 보인다(past).
 */
@Component
@RequiredArgsConstructor
class ExpEvaluations {

    /** 평가 글 하나의 길이(글자). */
    static final int MAX = 1000;

    private final ExpInterviewEvaluationRepository repository;
    private final ReportSettingService reportSettings;

    /** 그 에이전트의 지금 리포트 항목(저장된 것. 이름이 있는 것만, 순서대로). */
    private List<AgentConfigDtos.ReportItemDto> itemsOf(String agentId) {
        List<AgentConfigDtos.ReportItemDto> out = new ArrayList<AgentConfigDtos.ReportItemDto>();
        if (agentId == null) {
            return out;
        }
        try {
            for (AgentConfigDtos.ReportItemDto it : reportSettings.get(agentId).getItems()) {
                if (it.getId() != null && it.getName() != null && !it.getName().trim().isEmpty()) {
                    out.add(it);
                }
            }
        } catch (ApiException e) {
            // 지워진 에이전트: 지금 항목이 없다
            return out;
        }
        return out;
    }

    /** 내 평가: { items[{ itemId, name, description, result }], past[{ name, result }], savedAt } */
    @Transactional(readOnly = true)
    public ObjectNode view(String scheduleNumber, String agentId, String employeeNo) {
        Map<String, ExpInterviewEvaluation> saved = new HashMap<String, ExpInterviewEvaluation>();
        LocalDateTime savedAt = null;
        if (employeeNo != null) {
            for (ExpInterviewEvaluation e : repository.findByScheduleNumberAndEmployeeNumber(scheduleNumber, employeeNo)) {
                if (savedAt == null || e.getUpdatedAt().isAfter(savedAt)) {
                    savedAt = e.getUpdatedAt();
                }
                if (!e.isDeleted()) {
                    saved.put(e.getReportItemId(), e);
                }
            }
        }
        ObjectNode out = Json.object();
        ArrayNode items = out.putArray("items");
        for (AgentConfigDtos.ReportItemDto it : itemsOf(agentId)) {
            ExpInterviewEvaluation mine = saved.remove(it.getId());
            ObjectNode o = items.addObject();
            o.put("itemId", it.getId());
            o.put("name", it.getName());
            o.put("description", it.getDescription() == null ? "" : it.getDescription());
            o.put("result", mine == null ? "" : mine.getEvaluationText());
        }
        // 지금은 없는 항목에 적어 둔 글
        List<ExpInterviewEvaluation> rest = new ArrayList<ExpInterviewEvaluation>(saved.values());
        Collections.sort(rest, new Comparator<ExpInterviewEvaluation>() {
            @Override
            public int compare(ExpInterviewEvaluation x, ExpInterviewEvaluation y) {
                int c = x.getReportItemSortOrder().compareTo(y.getReportItemSortOrder());
                return c != 0 ? c : x.getReportItemId().compareTo(y.getReportItemId());
            }
        });
        ArrayNode past = out.putArray("past");
        for (ExpInterviewEvaluation e : rest) {
            ObjectNode o = past.addObject();
            o.put("name", e.getReportItemName());
            o.put("result", e.getEvaluationText());
        }
        out.put("savedAt", ExpViews.iso(savedAt));
        return out;
    }

    /**
     * 보낸 항목만 저장한다. body: { items: [{ itemId, result }] }. 지금 리포트 항목에 없는 itemId 는 버린다.
     * 글이 있으면 넣거나 고치고(지움 표시였으면 되살린다), 다 지웠으면 지움 표시한다. 1,000자를 넘으면 400 EVAL_TOO_LONG(아무것도 저장하지 않는다).
     */
    @Transactional
    public void save(String scheduleNumber, String agentId, String employeeNo, JsonNode body) {
        Map<String, AgentConfigDtos.ReportItemDto> now = new HashMap<String, AgentConfigDtos.ReportItemDto>();
        Map<String, Integer> order = new HashMap<String, Integer>();
        for (AgentConfigDtos.ReportItemDto it : itemsOf(agentId)) {
            now.put(it.getId(), it);
            order.put(it.getId(), Integer.valueOf(order.size() + 1));
        }
        Map<String, String> texts = new java.util.LinkedHashMap<String, String>();
        JsonNode items = body == null ? null : body.get("items");
        if (items != null && items.isArray()) {
            for (JsonNode it : items) {
                String id = it.path("itemId").asText("");
                AgentConfigDtos.ReportItemDto cur = now.get(id);
                if (cur == null) {
                    continue;
                }
                JsonNode r = it.get("result");
                String text = r == null || r.isNull() ? "" : r.asText("").trim();
                if (text.length() > MAX) {
                    throw ApiException.badRequest("EVAL_TOO_LONG", "\"" + cur.getName() + "\"의 결과는 1,000자까지 적을 수 있습니다.");
                }
                texts.put(id, text);
            }
        }
        Map<String, ExpInterviewEvaluation> saved = new HashMap<String, ExpInterviewEvaluation>();
        for (ExpInterviewEvaluation e : repository.findByScheduleNumberAndEmployeeNumber(scheduleNumber, employeeNo)) {
            saved.put(e.getReportItemId(), e);
        }
        LocalDateTime at = Times.now();
        for (Map.Entry<String, String> t : texts.entrySet()) {
            ExpInterviewEvaluation e = saved.get(t.getKey());
            if (t.getValue().isEmpty()) {
                if (e != null && !e.isDeleted()) {
                    e.remove(employeeNo, at);
                    repository.save(e);
                }
                continue;
            }
            if (e == null) {
                e = new ExpInterviewEvaluation();
                e.setScheduleNumber(scheduleNumber);
                e.setEmployeeNumber(employeeNo);
                e.setReportItemId(t.getKey());
                e.setReportItemName(now.get(t.getKey()).getName());
                e.setReportItemSortOrder(order.get(t.getKey()));
                e.setEvaluationText(t.getValue());
                e.stamp(employeeNo, at);
                e.setFresh(true);
                repository.save(e);
            } else if (e.isDeleted() || !t.getValue().equals(e.getEvaluationText())) {
                e.setEvaluationText(t.getValue());
                e.setDeleted(Boolean.FALSE);
                e.touch(employeeNo, at);
                repository.save(e);
            }
        }
    }
}
