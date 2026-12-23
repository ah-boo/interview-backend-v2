package com.interview.agent.dto;

import java.util.ArrayList;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.interview.agentconfig.dto.InterviewType;
import com.interview.agentconfig.dto.Track;

import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 백엔드 → Agent 의 고른 예상 꼬리질문만 다시 만들기(POST /internal/v1/briefings/follow-ups. API 명세 4.1.1. 2026-12-09)의 요청 · 응답 모양.
 * 관리자가 지원자 팝업에서 예상 꼬리질문 몇 개만 골라 다시 만들 때 쓴다. 지원자 자료 · 페르소나는 질문 만들기(4.1)와 같은 것을 보낸다.
 */
public final class FollowUpRedoDtos {

    private FollowUpRedoDtos() {
    }

    @Data
    @NoArgsConstructor
    public static class Request {
        private Track track;
        private InterviewType interviewType;
        @JsonInclude(JsonInclude.Include.NON_NULL)
        private String jobTitle;
        private AgentDtos.CandidatePart candidate;
        @JsonInclude(JsonInclude.Include.NON_NULL)
        private AgentDtos.PersonaPart persona;
        private List<Question> questions = new ArrayList<Question>();
    }

    /** 꼬리질문을 다시 만들 질문 하나: 질문 글, 그대로 둘 꼬리질문(겹치지 않게), 새로 만들 수. */
    @Data
    @NoArgsConstructor
    public static class Question {
        private String text;
        private String intent = "";
        private List<String> keep = new ArrayList<String>();
        private int count;
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Response {
        /** 요청의 questions 와 같은 순서. 만들지 못한 것은 빈 배열이다. */
        private List<Item> questions = new ArrayList<Item>();
        private String model;
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Item {
        private List<String> followUps = new ArrayList<String>();
    }
}
