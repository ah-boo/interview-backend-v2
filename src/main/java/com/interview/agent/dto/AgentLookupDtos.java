package com.interview.agent.dto;

import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * Agent 가 사전 리포트 · 질문을 만드는 동안 백엔드에서 읽어 가는 조회의 응답(API 명세 18.3).
 * 새 Agent 의 약속대로 칸 이름이 snake_case 로 나간다. 표에 없는 칸(purpose 등)은 Agent 가 프롬프트에 함께 넣는다.
 */
public final class AgentLookupDtos {

    private AgentLookupDtos() {
    }

    @Getter
    @AllArgsConstructor
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public static class Applicant {
        private final String applicantId;
        /** Agent 가 JD 조회에 그대로 돌려보내는 값. 신입도 경력도 지원자 pk 와 같다. */
        private final String jobId;
        /** 지원자 정보 이름 → 항목 이름 → 값. 이름 · 학교명 · 연락처는 가린 값이다. */
        private final Map<String, Object> profile;
        private final List<Object> attachments;
    }

    @Getter
    @AllArgsConstructor
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public static class QuestionTypeRule {
        /** 질문 유형 ID. 검증해야 할 내용과 질문이 이 값으로 유형에 이어진다. */
        private final String code;
        private final String name;
        private final String description;
        private final String generationCriteria;
        /** 순위. 작을수록 먼저. */
        private final int priority;
        private final List<String> examples;
        private final List<String> bannedQuestions;
        /** 확인하려는 것. */
        private final String purpose;
        /** 이 유형을 쓸 지원자의 조건 글. 모든 지원자면 "". */
        private final String targetCondition;
    }

    @Getter
    @AllArgsConstructor
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public static class JobDescription {
        private final String jobId;
        private final String title;
        private final String responsibilities;
        private final String requirements;
        private final String preferred;
        /** 직무 소개. */
        private final String introduction;
        private final String recommendedCourses;
    }

    @Getter
    @AllArgsConstructor
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public static class GenerationSetting {
        private final int maxQuestions;
        private final int maxFollowUps;
        private final List<String> bannedQuestions;
    }

    @Getter
    @AllArgsConstructor
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public static class Persona {
        private final String personaId;
        private final String name;
        private final String style;
        private final String questionLength;
        private final String followUpGuide;
        private final List<String> bannedRules;
        private final String description;
    }

    /** 프롬프트 한 벌. 유형 세 칸이 null 이면 "모두"다. Agent 가 가장 구체적으로 맞는 것을 고른다. */
    @Getter
    @AllArgsConstructor
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public static class StoredPrompt {
        private final String applicantType;
        private final String detailType;
        private final String interviewType;
        private final String system;
        private final String user;
    }
}
