package com.interview.agentconfig;

import java.time.OffsetDateTime;
import java.util.List;

import com.interview.recruitment.Track;

import lombok.AllArgsConstructor;
import lombok.Getter;

/** 에이전트 관리의 응답 모양(API 명세의 "에이전트 관리" 절). 요청 본문은 JsonNode 로 받는다({@link Inputs}). */
public final class AgentConfigDtos {

    private AgentConfigDtos() {
    }

    /** 에이전트(= 면접 종류) 하나. 목록과 상세가 같은 모양이다. */
    @Getter
    @AllArgsConstructor
    public static class AgentDto {
        private final Long id;
        private final Track track;
        /** 유형 코드(OPEN, CAREER ...). */
        private final String applicantType;
        /** 면접 종류 코드. */
        private final String interviewType;
        private final String name;
        private final int order;
        private final boolean liveEnabled;
        private final boolean enabled;
        private final boolean everUsed;
        /** 붙은 질문 유형, 우선순위 순. */
        private final List<QuestionTypeBrief> questionTypes;
        private final int maxQuestions;
        private final int maxFollowUps;
        /** 면접 중 한 번에 추천하는 꼬리 질문 수. */
        private final int followUpCount;
        private final int reportItemCount;
        private final Usage use;
        /** 유형의 마지막 면접 종류인가(지울 수 없다). */
        private final boolean last;
    }

    @Getter
    @AllArgsConstructor
    public static class QuestionTypeBrief {
        private final Long id;
        private final String name;
        private final boolean enabled;
    }

    /** 면접 종류가 쓰인 곳: 질문을 만든 지원자 수, 면접 일정 수, 질문 은행의 질문 수. */
    @Getter
    public static class Usage {
        private final long applicants;
        private final long interviews;
        private final long bank;
        private final boolean any;

        public Usage(long applicants, long interviews, long bank) {
            this.applicants = applicants;
            this.interviews = interviews;
            this.bank = bank;
            this.any = applicants + interviews + bank > 0;
        }
    }

    /** 질문 준비 탭: 공통 금지 질문, 질문 유형(우선순위 순), 질문 생성 설정과 그 범위. */
    @Getter
    @AllArgsConstructor
    public static class PrepDto {
        private final String ban;
        private final OffsetDateTime banAt;
        private final String banBy;
        private final List<QuestionTypeDto> items;
        private final PrepSetting setting;
        private final Limits limits;
    }

    @Getter
    @AllArgsConstructor
    public static class PrepSetting {
        private final int maxQuestions;
        private final int maxFollowUps;
        /** 기본 페르소나. 없거나 지금 쓸 수 없으면 null. */
        private final String personaId;
        /** 정해 둔 페르소나가 지워졌거나 꺼져 있어 쓰이지 않는다. */
        private final boolean personaOff;
        private final OffsetDateTime savedAt;
        private final String savedBy;
    }

    @Getter
    @AllArgsConstructor
    public static class Limits {
        private final Limit maxQuestions;
        private final Limit maxFollowUps;
    }

    @Getter
    @AllArgsConstructor
    public static class Limit {
        private final int min;
        private final int max;
    }

    @Getter
    @AllArgsConstructor
    public static class QuestionTypeDto {
        private final Long id;
        private final String name;
        private final String description;
        private final String criteria;
        /** AND | OR */
        private final String conditionMode;
        private final List<ConditionDto> conditions;
        private final String examples;
        private final String fallback;
        private final String ban;
        private final boolean enabled;
        private final OffsetDateTime updatedAt;
        private final String updatedBy;
    }

    @Getter
    @AllArgsConstructor
    public static class ConditionDto {
        private final String source;
        private final List<String> fields;
        private final String condition;
    }

    /** 꼬리 질문 추천의 기본값(GET follow-up/default). */
    @Getter
    @AllArgsConstructor
    public static class FollowUpDefaultDto {
        private final String prompt;
        private final int count;
        private final boolean usePersonaTone;
        private final String ban;
    }

    /** 꼬리 질문 추천 설정. 저장한 적이 없으면 기본값에 updatedAt · updatedBy 가 null 이다. */
    @Getter
    public static class FollowUpDto extends FollowUpDefaultDto {
        private final OffsetDateTime updatedAt;
        private final String updatedBy;

        public FollowUpDto(String prompt, int count, boolean usePersonaTone, String ban, OffsetDateTime updatedAt,
                String updatedBy) {
            super(prompt, count, usePersonaTone, ban);
            this.updatedAt = updatedAt;
            this.updatedBy = updatedBy;
        }
    }

    /** 리포트 작성의 기본값(GET report/default). */
    @Getter
    @AllArgsConstructor
    public static class ReportDefaultDto {
        private final List<ReportItemDto> items;
        private final Include include;
        private final String prompt;
    }

    /** 리포트 작성 설정. 저장한 적이 없으면 기본값에 updatedAt · updatedBy 가 null 이다. */
    @Getter
    public static class ReportDto extends ReportDefaultDto {
        private final OffsetDateTime updatedAt;
        private final String updatedBy;

        public ReportDto(List<ReportItemDto> items, Include include, String prompt, OffsetDateTime updatedAt, String updatedBy) {
            super(items, include, prompt);
            this.updatedAt = updatedAt;
            this.updatedBy = updatedBy;
        }
    }

    @Getter
    @AllArgsConstructor
    public static class ReportItemDto {
        private final String name;
        private final String description;
    }

    /** 리포트 항목마다 정리할 내용. */
    @Getter
    @AllArgsConstructor
    public static class Include {
        private final boolean good;
        private final boolean bad;
        private final boolean quote;
        private final boolean unknown;
    }

    /** DELETE /agents/{id} 의 응답. */
    @Getter
    public static class Ok {
        private final boolean ok = true;
    }
}
