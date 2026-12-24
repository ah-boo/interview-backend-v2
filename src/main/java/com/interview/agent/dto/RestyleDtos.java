package com.interview.agent.dto;

import java.util.ArrayList;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.interview.agentconfig.dto.InterviewType;
import com.interview.agentconfig.dto.Track;

import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 백엔드 → Agent 의 말투만 바꾸기(POST /internal/v1/briefings/restyle. API 명세 4.1.2. 2026-12-15)의 요청 · 응답 모양.
 * 경력 기본 질문 묶음이 끝나면 사용 중인 페르소나마다 부른다(페르소나 묶음. 2026-12-24 부터 신입은 NewGradAgentDtos 의 새 경로다). 지원자 자료는 보내지 않는다.
 */
public final class RestyleDtos {

    private RestyleDtos() {
    }

    @Data
    @NoArgsConstructor
    public static class Request {
        private Track track;
        private InterviewType interviewType;
        private AgentDtos.PersonaPart persona;
        private List<Question> questions = new ArrayList<Question>();
    }

    /** 말투를 바꿀 질문 하나와 그 예상 꼬리질문. */
    @Data
    @NoArgsConstructor
    public static class Question {
        private String text;
        private List<String> followUps = new ArrayList<String>();

        public Question(String text, List<String> followUps) {
            this.text = text;
            this.followUps = followUps;
        }
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Response {
        /** 요청의 questions 와 같은 순서 · 같은 수. */
        private List<Question> questions = new ArrayList<Question>();
        private String model;
    }
}
