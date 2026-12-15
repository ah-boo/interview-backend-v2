package com.interview.agentconfig;

import java.time.OffsetDateTime;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonInclude;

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
        private final String id;
        private final Track track;
        /** 유형 코드(OPEN, CAREER ...). */
        private final String applicantType;
        /** 면접 종류 코드. */
        private final String interviewType;
        private final String name;
        private final int order;
        private final boolean liveEnabled;
        private final boolean enabled;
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

        /**
         * 질문을 만들고 보여 주는 면접 종류인가: 사용 중이거나, 이 면접 종류로 만든 질문이 있는 지원자가 있다.
         * 사용 여부를 꺼도 이미 만든 질문은 계속 보인다(2026-12-15. 켠 적이 있는가 칸 has_been_enabled 를 없애고 이것으로 바꿨다). 응답에는 싣지 않는다.
         */
        @JsonIgnore
        public boolean isShown() {
            return enabled || (use != null && use.getApplicants() > 0);
        }
    }

    @Getter
    @AllArgsConstructor
    public static class QuestionTypeBrief {
        private final String id;
        private final String name;
        private final boolean enabled;
    }

    /** 면접 종류가 쓰인 곳: 질문을 만든 지원자 수, 면접 일정 수. */
    @Getter
    public static class Usage {
        private final long applicants;
        private final long interviews;
        private final boolean any;

        public Usage(long applicants, long interviews) {
            this.applicants = applicants;
            this.interviews = interviews;
            this.any = applicants + interviews > 0;
        }
    }

    /** 질문 준비 탭: 공통 금지 질문, 질문 유형(우선순위 순), 질문 생성 설정과 그 범위. */
    @Getter
    public static class PrepDto {
        private final String ban;
        private final OffsetDateTime banAt;
        private final String banBy;
        private final List<QuestionTypeDto> items;
        private final PrepSetting setting;
        private final Limits limits;

        public PrepDto(String ban, OffsetDateTime banAt, String banBy, List<QuestionTypeDto> items, PrepSetting setting, Limits limits) {
            this.ban = ban;
            this.banAt = banAt;
            this.banBy = banBy;
            this.items = items;
            this.setting = setting;
            this.limits = limits;
        }
    }

    /** 다른 면접 종류에서 가져온 뒤의 질문 준비 탭과 가져온 수(POST question-types/import). */
    @Getter
    public static class ImportDto extends PrepDto {
        private final int added;

        public ImportDto(PrepDto prep, int added) {
            super(prep.getBan(), prep.getBanAt(), prep.getBanBy(), prep.getItems(), prep.getSetting(), prep.getLimits());
            this.added = added;
        }
    }

    /** 가져올 수 있는 질문 유형의 묶음(같은 구분의 다른 면접 종류 하나). */
    @Getter
    @AllArgsConstructor
    public static class ImportGroup {
        private final String agentId;
        /** "유형 이름 · 면접 종류 이름". */
        private final String label;
        private final List<ImportItem> items;
    }

    @Getter
    @AllArgsConstructor
    public static class ImportItem {
        private final String id;
        private final String name;
        private final String description;
        private final String target;
        private final String rule;
    }

    /** GET question-types/importable 의 응답. */
    @Getter
    @AllArgsConstructor
    public static class ImportableDto {
        private final List<ImportGroup> groups;
    }

    /** 대상 조건에서 고를 수 있는 지원자 정보 하나와 그 항목. */
    @Getter
    @AllArgsConstructor
    public static class ApplicantSourceDto {
        private final String key;
        private final String name;
        /** one(지원자 한 명에 한 줄) · many(여러 줄) · calc(시스템 계산). */
        private final String rows;
        private final List<ApplicantFieldDto> fields;
    }

    @Getter
    @AllArgsConstructor
    public static class ApplicantFieldDto {
        private final String key;
        private final String name;
        /** date · num · code · text · calc. */
        private final String type;
        private final String hint;
    }

    /** 대상 조건 테스트의 응답(POST question-types/test). */
    @Getter
    @AllArgsConstructor
    public static class RuleTestDto {
        private final List<RuleTestRow> rows;
        /** 그 유형의 지원자 수. */
        private final int total;
        private final String testedRule;
    }

    @Getter
    @AllArgsConstructor
    public static class RuleTestRow {
        /** 접수번호(신입) · 지원자ID(경력). */
        private final String id;
        private final String name;
        /** HIT(해당) · MISS(해당 없음) · UNKNOWN(판단 불가). */
        private final String result;
        private final String reason;
    }

    @Getter
    @AllArgsConstructor
    public static class PrepSetting {
        private final int maxQuestions;
        private final int maxFollowUps;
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
        private final String id;
        private final String name;
        private final String description;
        private final String criteria;
        /** 확인하려는 것(2026-12-14). */
        private final String purpose;
        /** 순위(1부터). 같은 수면 같은 순위 묶음. */
        private final int rank;
        /** 묶음 이름. */
        private final String group;
        /** 모자랄 때만. */
        private final boolean onlyFill;
        /** RULE(조건에 해당하는 지원자) | ALL(모든 지원자) */
        private final String target;
        /** 「지원자 정보.항목」을 넣은 대상 조건 글. ALL 이면 "". */
        private final String rule;
        /** 판단이 애매하면 SKIP | ASK */
        private final String unsure;
        /** 마지막으로 실제 지원자로 테스트한 대상 조건 글. */
        private final String testedRule;
        private final String examples;
        private final String fallback;
        private final String ban;
        private final boolean enabled;
        private final OffsetDateTime updatedAt;
        private final String updatedBy;
    }


    /** 꼬리 질문 추천의 기본값(GET follow-up/default). */
    @Getter
    @AllArgsConstructor
    public static class FollowUpDefaultDto {
        private final String prompt;
        private final int count;
        private final String ban;
    }

    /** 꼬리 질문 추천 설정. 저장한 적이 없으면 기본값에 updatedAt · updatedBy 가 null 이다. */
    @Getter
    public static class FollowUpDto extends FollowUpDefaultDto {
        private final OffsetDateTime updatedAt;
        private final String updatedBy;

        public FollowUpDto(String prompt, int count, String ban, OffsetDateTime updatedAt, String updatedBy) {
            super(prompt, count, ban);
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
        /** 리포트 항목 ID. 기본값(GET report/default)에는 없다. */
        @JsonInclude(JsonInclude.Include.NON_NULL)
        private final String id;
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
