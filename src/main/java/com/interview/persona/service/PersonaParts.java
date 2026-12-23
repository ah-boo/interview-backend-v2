package com.interview.persona.service;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.agent.dto.AgentDtos;
import com.interview.common.json.Json;
import com.interview.persona.entity.Persona;

/** 페르소나를 다른 기능에 넘기는 모양: Agent 요청에 싣는 것과 화면에 보이는 요약. */
public final class PersonaParts {

    private PersonaParts() {
    }

    /** Agent 요청에 싣는 페르소나(API 명세 4.1 의 persona. 색과 사용 여부는 보내지 않는다). 없으면 null. */
    public static AgentDtos.PersonaPart agent(Persona persona) {
        if (persona == null) {
            return null;
        }
        return new AgentDtos.PersonaPart(persona.getName(), persona.getDescription(), persona.getInterviewStyle(), persona.getQuestionLength(),
                persona.getFollowUpGuide(), persona.getGuard());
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
