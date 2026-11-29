package com.interview.evaluation;

import java.util.HashMap;
import java.util.Map;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;

/**
 * 평가 항목의 코드를 사람이 읽는 이름으로 바꾼다(JOB_KNOWLEDGE → 직무 지식).
 *
 * <p>왜 있나: Agent 는 리포트의 항목(competencies)을 AI 평가의 항목에서 고르는데, 그때 받는 것이 코드뿐이라
 * 항목 이름에 코드를 그대로 적어 올 수 있다(2026-11-30에 세 서비스를 함께 띄워 찾음). 화면과 메일에 내보내기 전에 이름으로 바꾼다.
 * 코드가 아닌 글(모델이 직접 지은 이름)은 그대로 둔다.
 */
@Component
@RequiredArgsConstructor
public class CriterionNames {

    private final EvalCriterionRepository criterionRepository;

    /** 코드 → 이름. 같은 코드가 구분 · 면접 종류마다 있으면 먼저 읽힌 것의 이름을 쓴다. */
    @Transactional(readOnly = true)
    public Map<String, String> byCode() {
        Map<String, String> names = new HashMap<String, String>();
        for (EvalCriterion c : criterionRepository.findAll()) {
            if (c.getCode() != null && c.getName() != null && !names.containsKey(c.getCode())) {
                names.put(c.getCode(), c.getName());
            }
        }
        return names;
    }

    /** 글이 평가 항목의 코드와 같으면 그 이름, 아니면 글 그대로. */
    public static String display(Map<String, String> byCode, String text) {
        if (text == null) {
            return "";
        }
        String name = byCode.get(text.trim());
        return name == null ? text : name;
    }
}
