package com.interview.agent.dto;

import java.util.ArrayList;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.common.json.Json;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 새 Agent 의 신입 경로(`/new_grad/...`)로 보내는 요청과 받는 응답(API 명세 18.2). 칸 이름은 새 Agent 의 약속대로 snake_case 다.
 * 경력 사전 리포트(`/experienced/pre_report`. 18.5)도 모양이 같아 함께 쓴다: 요청은 {@link PreQuestionsRequest}, 응답은 {@link Report} 하나.
 */
public final class NewGradAgentDtos {

    private NewGradAgentDtos() {
    }

    @Getter
    @AllArgsConstructor
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public static class PreReportRequest {
        /** `채용 시즌 ID:접수번호`(18.1). */
        private final String applicantId;
        /** Agent 쪽 유형 코드. 공채는 OPEN_RECRUIT 다. */
        private final String detailType;
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public static class PreReportResponse {
        private String applicantId;
        /** 질문 유형이 하나라도 있는 면접 종류마다 하나. */
        private List<Report> reports = new ArrayList<Report>();
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public static class Report {
        /** PERSONALITY · JOB. */
        private String interviewType;
        private boolean usedJd;
        private List<KeyCareer> keyCareers = new ArrayList<KeyCareer>();
        /** 우선순위가 높은 것부터. */
        private List<VerificationItem> verificationItems = new ArrayList<VerificationItem>();
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public static class KeyCareer {
        private String title;
        private String summary;
        private List<Evidence> evidence = new ArrayList<Evidence>();
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public static class VerificationItem {
        /** 질문 유형 ID. 맞는 유형이 없으면 null. */
        private String questionTypeCode;
        private String issue;
        private String reason;
        private Integer priority;
        private List<Evidence> evidence = new ArrayList<Evidence>();
    }

    @Getter
    @AllArgsConstructor
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public static class PreQuestionsRequest {
        private final String applicantId;
        private final String detailType;
        /** PERSONALITY · JOB. */
        private final String interviewType;
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public static class PreQuestionsResponse {
        /** 순서(order)대로. */
        private List<Question> questions = new ArrayList<Question>();
        /** 페르소나마다 판을 만들었는가(OK · FAILED). */
        private List<PersonaStatus> personaStatuses = new ArrayList<PersonaStatus>();
        /** 설정한 질문 수를 채우지 못한 질문 유형(신입만. 2026-12-28. API 명세 18.2). 다 채웠으면 빈 목록. */
        private List<Shortage> shortages = new ArrayList<Shortage>();
        /** Agent 가 이번에 목표로 한 전체 질문 수(신입만. 2026-12-29. 유형 수 × 설정의 질문 수). 옛 Agent 는 주지 않는다(null). */
        private Integer target;
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public static class Shortage {
        private String questionTypeCode;
        private String questionTypeName;
        /** 그 유형으로 만든 수. */
        private Integer made;
        /** 그 유형의 목표 수(설정의 질문 수). */
        private Integer target;
        /** AI 가 적은, 채우지 못한 이유 한 문장. */
        private String reason;
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public static class Question {
        private Integer order;
        /** 질문 유형 ID. 맞는 유형이 없으면 null. */
        private String questionTypeCode;
        private String question;
        /** 선정 근거: 이 질문을 고른 까닭. */
        private String rationale;
        private List<String> followUps = new ArrayList<String>();
        /** 평가 가이드(한 문단). */
        private String evaluationGuide;
        /** 첫 질문 지수(경력만. API 명세 18.5). 신입 응답에는 없다(null). */
        private FirstQuestionIndex firstQuestionIndex;
        private List<PersonaVersion> personaVersions = new ArrayList<PersonaVersion>();
    }

    /** 첫 질문 지수(경력만): 면접의 첫 질문으로 얼마나 알맞은가. 까닭(reason)은 저장하지 않는다. */
    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public static class FirstQuestionIndex {
        /** 0 ~ 100. */
        private Integer score;
        private String reason;
    }

    /** 질문 스타일(페르소나)의 말투로 바꾼 판. follow_ups 는 기본 꼬리질문과 순서대로 짝이다. */
    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public static class PersonaVersion {
        private String personaId;
        private String question;
        private List<String> followUps = new ArrayList<String>();
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public static class PersonaStatus {
        private String personaId;
        private String status;
    }

    /**
     * 다시 만들기 · 질문 스타일별 판만 만들기 세 경로의 요청(18.2): 그 면접 종류의 지금 기본 질문 전체를 싣는다.
     * 대상 칸(target…)은 쓰는 경로에만 싣는다(null 은 보내지 않는다).
     */
    @Data
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public static class ExistingRequest {
        private String applicantId;
        private String detailType;
        private String interviewType;
        private List<ExistingQuestion> questions = new ArrayList<ExistingQuestion>();
        /** 두 다시 만들기: 다시 만들 질문(또는 다시 만들 꼬리질문이 달린 질문)의 pk. */
        private String targetQuestionId;
        /** 꼬리질문 다시 만들기: 그 질문의 꼬리질문 안에서 1부터 센 순서. */
        private Integer targetFollowUpOrder;
    }

    @Data
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public static class ExistingQuestion {
        private String questionId;
        private Integer order;
        /** 질문 유형 ID. 다시 만든 질문이 이 유형을 이어받는다. */
        private String questionTypeCode;
        private String question;
        private List<ExistingFollowUp> followUps = new ArrayList<ExistingFollowUp>();
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public static class ExistingFollowUp {
        private String followUpId;
        private String text;
    }

    /** 질문 한 건 다시 만들기의 응답. question 의 순서 · 질문 유형은 대상 질문의 값 그대로다. */
    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public static class RegenerateQuestionResponse {
        private Question question;
    }

    /** 꼬리질문 한 건 다시 만들기의 응답: 새 글과, 만들어진 질문 스타일마다 말투를 바꾼 글. */
    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public static class RegenerateFollowUpResponse {
        private String text;
        private List<FollowUpVersion> personaVersions = new ArrayList<FollowUpVersion>();
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public static class FollowUpVersion {
        private String personaId;
        private String text;
    }

    /** 질문 스타일별 판만 만들기의 응답: 요청의 질문마다 한 건(요청의 순서 그대로). 만들지 못한 질문 스타일의 판은 들어 있지 않다. */
    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public static class PersonaQuestionsResponse {
        private List<PersonaQuestionItem> questions = new ArrayList<PersonaQuestionItem>();
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public static class PersonaQuestionItem {
        private String questionId;
        private List<PersonaVersion> personaVersions = new ArrayList<PersonaVersion>();
    }

    /** 근거: 지원자 정보의 어디(source)에 무엇이(quote) 적혀 있는가. */
    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public static class Evidence {
        private String source;
        private String quote;
    }

    /** 학력 · 경력 요약의 요청(API 명세 18.7. 2026-12-27). 지원자 pk 하나다. */
    @Getter
    @AllArgsConstructor
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public static class CareerSummaryRequest {
        private final String applicantId;
    }

    /** 학력 · 경력 요약의 응답: 한 줄 요약과, 경력 항목마다 한 줄로 줄인 글. */
    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public static class CareerSummary {
        private String headline;
        private List<CareerLine> items = new ArrayList<CareerLine>();

        /** 공통 사전 리포트의 내용 칸(CONT)에 넣는 모양 { headline, career[{ label, text }] }. 받은 값을 자르지 않는다. */
        public ObjectNode toContent() {
            ObjectNode out = Json.object();
            out.put("headline", headline == null ? "" : headline);
            ArrayNode career = out.putArray("career");
            for (CareerLine line : items == null ? new ArrayList<CareerLine>() : items) {
                if (line == null || line.getText() == null || line.getText().trim().isEmpty()) {
                    continue; // 빈 줄은 화면에 낼 것이 없다(Agent 가 빼고 보내지만 한 번 더 막는다)
                }
                ObjectNode o = career.addObject();
                o.put("label", line.getLabel());
                o.put("text", line.getText());
            }
            return out;
        }

        /**
         * 화면의 "학력 · 경력 요약" 줄(brief.careerSummary): 학력 줄은 가져온 이력 그대로(학교명은 AI 에 보내지 않아 AI 가 쓰지 않는다), 그 뒤에 AI 가 줄인 줄.
         * 내용 칸에 줄인 줄이 없으면(아직 안 만듦 · 못 만듦 · 옛 모양) null: 화면은 가져온 이력을 보인다.
         */
        public static ArrayNode lines(JsonNode content, ArrayNode history) {
            JsonNode career = content == null ? null : content.get("career");
            if (career == null || !career.isArray() || career.size() == 0) {
                return null;
            }
            ArrayNode out = Json.array();
            for (JsonNode h : history) {
                if ("학력".equals(h.path("label").asText())) {
                    out.add(h.deepCopy());
                }
            }
            for (JsonNode c : career) {
                out.add(c.deepCopy());
            }
            return out;
        }
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public static class CareerLine {
        /** 신입: 경력 · 대내외활동. 경력: 근무경력 · 연구경력. */
        private String label;
        private String text;
    }
}
