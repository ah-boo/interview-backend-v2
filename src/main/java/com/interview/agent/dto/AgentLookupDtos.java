package com.interview.agent.dto;

import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * Agent 가 백엔드에서 읽어 가는 조회의 응답(API 명세 18.3. 경력 면접 중 · 면접 뒤는 18.6).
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

    // ---- 경력 면접 중 · 면접 뒤(API 명세 18.6). 글 칸은 null 을 보내지 않는다(Agent 가 거절한다) ----

    @Getter
    @AllArgsConstructor
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public static class FollowUpGuideline {
        private final String instructions;
        /** 한 번에 추천할 수(1 ~ 3). */
        private final int count;
        private final List<String> bannedQuestions;
    }

    @Getter
    @AllArgsConstructor
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public static class ReportGuideline {
        private final List<ReportItem> items;
        /** 정리할 내용의 이름: 잘한 점 · 미흡한 점 · 답변 인용 · 판단 불가 가운데 켠 것. */
        private final List<String> include;
        private final String instructions;
    }

    @Getter
    @AllArgsConstructor
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public static class ReportItem {
        private final String name;
        private final String criteria;
    }

    /** 저장해 둔 사전 리포트. 아직 없으면 두 목록이 비어 있다(404 를 주면 Agent 가 면접 방을 열지 못한다). */
    @Getter
    @AllArgsConstructor
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public static class PreReport {
        private final String applicantId;
        /** Agent 쪽 면접 유형 JOB · PERSONALITY. */
        private final String interviewType;
        private final List<NewGradAgentDtos.KeyCareer> keyCareers;
        private final List<NewGradAgentDtos.VerificationItem> verificationItems;
    }

    /** 면접 방을 열 때 한 번 읽는 정보. */
    @Getter
    @AllArgsConstructor
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public static class LiveContext {
        private final String interviewId;
        private final String applicantId;
        private final String detailType;
        private final String interviewType;
        /** 고른 페르소나. 없으면 null(면접 방의 기본 질문은 페르소나가 없다). */
        private final String personaId;
        private final List<StoredQuestion> questions;
    }

    /** 준비된 질문 한 건과 그 예상 꼬리 질문. */
    @Getter
    @AllArgsConstructor
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public static class StoredQuestion {
        private final String questionId;
        private final String applicantId;
        private final String interviewType;
        private final int order;
        private final String questionTypeCode;
        private final String question;
        private final String rationale;
        private final int priority;
        private final List<StoredFollowUp> followUps;
        private final String evaluationGuide;
    }

    @Getter
    @AllArgsConstructor
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public static class StoredFollowUp {
        private final String followUpId;
        private final String text;
    }

    /** 입장권 확인의 답. valid 가 false 면 나머지는 쓰지 않는다. */
    @Getter
    @AllArgsConstructor
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public static class TicketInfo {
        private final boolean valid;
        private final boolean canSendAudio;
        private final String interviewerId;
    }

    /** 면접 뒤 리포트에 쓰는 면접 기록. */
    @Getter
    @AllArgsConstructor
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public static class ReportContext {
        private final String interviewId;
        private final String applicantId;
        private final String detailType;
        private final String interviewType;
        private final List<AskedQuestion> askedQuestions;
        private final List<SpeakerFix> speakerFixes;
    }

    /** 실제로 물은 질문. kind: PREPARED(준비된 질문) · FOLLOW_UP(꼬리 질문). */
    @Getter
    @AllArgsConstructor
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public static class AskedQuestion {
        private final String kind;
        private final String questionId;
        private final String text;
    }

    /** 면접위원이 화자를 고친 말. */
    @Getter
    @AllArgsConstructor
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public static class SpeakerFix {
        private final int seq;
        private final String speaker;
        private final String text;
    }
}
