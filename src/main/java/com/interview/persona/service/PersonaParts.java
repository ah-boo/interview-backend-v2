package com.interview.persona.service;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.agent.dto.AgentLookupDtos;
import com.interview.common.TextLines;
import com.interview.common.json.Json;
import com.interview.persona.entity.Persona;

/** 페르소나를 다른 기능에 넘기는 모양: Agent 가 읽어 가는 것과 화면에 보이는 요약. */
public final class PersonaParts {

    private PersonaParts() {
    }

    /**
     * Agent 가 읽어 가는 페르소나(API 명세 18.3). 질문 길이는 코드가 아니라 글로 준다: Agent 가 받은 그대로 프롬프트에 넣기 때문이다.
     */
    public static AgentLookupDtos.Persona lookup(Persona p) {
        String length = p.getQuestionLength();
        String lengthText = "SHORT".equals(length) ? "한 문장"
                : "MEDIUM".equals(length) ? "두 문장 안팎" : "LONG".equals(length) ? "상황 설명을 붙여 세 문장 안팎" : length;
        return new AgentLookupDtos.Persona(p.getId(), p.getName(), text(p.getInterviewStyle()), text(lengthText), text(p.getFollowUpGuide()),
                TextLines.split(p.getGuard()), text(p.getDescription()));
    }

    private static String text(String value) {
        return value == null ? "" : value;
    }

    /** 화면의 페르소나 요약 { id, name, tone }. 없으면 null. */
    public static ObjectNode brief(Persona p) {
        if (p == null) {
            return null;
        }
        ObjectNode o = Json.object();
        o.put("id", p.getId());
        o.put("name", p.getName());
        o.put("tone", p.getTone());
        return o;
    }
}
