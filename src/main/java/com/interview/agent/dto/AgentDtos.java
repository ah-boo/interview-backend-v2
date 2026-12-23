package com.interview.agent.dto;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.JsonNode;
import com.interview.agentconfig.dto.InterviewType;
import com.interview.agentconfig.dto.Track;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 백엔드 → Agent 내부 API(API 명세 4장)의 요청·응답 모양.
 * 블라인드 원칙: 여기에는 면접자의 이름·수험번호 필드가 없다. profile 은 블라인드 항목이 빠진 값만 담는다.
 */
public final class AgentDtos {

    private AgentDtos() {
    }

    // ---- 4.1 briefings ----

    @Data
    public static class BriefingRequest {
        private Track track;
        private InterviewType interviewType;
        /** 직무 이름. 모르면 보내지 않는다(Agent 는 빈 글로 본다). null 로 보내면 Agent 가 요청 전체를 400 으로 거절했다(2026-12-06). */
        @JsonInclude(JsonInclude.Include.NON_NULL)
        private String jobTitle;
        /**
         * 직무 기술서. 신입은 싣지 않는다. 경력은 사전 리포트 · 면접 종류별 리포트(확인할 점) · 질문 만들기에 지원자의 코드 넷
         * (사업부 · 대 · 중 · 소직무)이 모두 맞는 JD 를 싣는다(2026-12-18. experienced.generation.service.ExpJobDescriptions). 없으면 보내지 않는다.
         */
        @JsonInclude(JsonInclude.Include.NON_NULL)
        private String jdText;
        private CandidatePart candidate;
        /** 만들 질문 수. 요약만 만들 때는 없다(보내지 않는다). */
        @JsonInclude(JsonInclude.Include.NON_NULL)
        private QuestionCount questionCount;
        /** 지원자의 유형 코드(선택. ApplicantType 의 이름 그대로. 예 OPEN · CAREER_PHD). 모르면 보내지 않는다. */
        @JsonInclude(JsonInclude.Include.NON_NULL)
        private String applicantType;
        /** 그 유형의 이름(선택. ApplicantType 의 이름. 예 공채 · 기업경력+박사). Agent 가 요약 · 질문의 참고 정보로 쓴다. 모르면 보내지 않는다. */
        @JsonInclude(JsonInclude.Include.NON_NULL)
        private String applicantTypeName;
        /** 이 면접에 적용할 페르소나(선택). 없으면 보내지 않는다. */
        @JsonInclude(JsonInclude.Include.NON_NULL)
        private PersonaPart persona;
        /** 질문마다 미리 만들 예상 꼬리질문의 수(선택). 실시간 기능을 쓰지 않는 면접에서만 보낸다. */
        @JsonInclude(JsonInclude.Include.NON_NULL)
        private Integer predictedFollowUps;
        /** 이번에 필요한 부분(선택): "SUMMARY", "QUESTIONS". 없으면 둘 다. 하나만 다시 만들 때 보낸다. */
        @JsonInclude(JsonInclude.Include.NON_NULL)
        private List<String> parts;
        /** 저장된 요약(선택). 질문만 만들 때(parts = ["QUESTIONS"]) 싣는다: Agent 는 요약을 새로 만들지 않고 이것을 참고한다. */
        @JsonInclude(JsonInclude.Include.NON_NULL)
        private JsonNode summary;
        /** 그 면접에 맞는 에이전트의 질문 유형과 금지 질문(선택). 맞는 에이전트가 없거나 보낼 것이 없으면 보내지 않는다. */
        @JsonInclude(JsonInclude.Include.NON_NULL)
        private QuestionSettingPart questionSetting;
        /**
         * 신입 질문을 저장된 확인할 점에서 만들 때 싣는다(선택. 2026-12-14. parts = ["QUESTIONS"]): 앞에서부터 확인할 점 하나에 질문 하나.
         * 없으면 보내지 않는다(지금까지와 같이 만든다).
         */
        @JsonInclude(JsonInclude.Include.NON_NULL)
        private List<CheckPointPart> checkPoints;
        /**
         * 앞 면접의 결과(선택. 2026-12-21. API 명세 4.1): 경력 HR면접(PERSONALITY)의 확인할 점 · 질문을 만들 때, 그 지원자의 끝난 기술면접(JOB)의
         * AI 리포트가 있으면 싣는다. 없으면 보내지 않는다(지금까지와 같이 만든다). 받아 적은 대화 · 지원자 이름 · 면접위원 이름은 없다.
         */
        @JsonInclude(JsonInclude.Include.NON_NULL)
        private List<PreviousInterviewPart> previousInterviews;
    }

    /**
     * 4.1 의 previousInterviews 한 건(2026-12-21): 앞 면접의 AI 리포트(4.3 ReportContent)에서 옮긴 값.
     * 길이는 백엔드가 자른다: 글은 줄마다 300자, 목록은 5줄, checkResults 는 10줄까지.
     */
    @Data
    @NoArgsConstructor
    public static class PreviousInterviewPart {
        /** 앞 면접의 면접 종류 코드(지금은 JOB)와 이름(예 기술면접). */
        private String interviewType;
        private String interviewTypeName;
        private String headline;
        private String overallComment;
        private List<String> strengths = new ArrayList<String>();
        private List<String> concerns = new ArrayList<String>();
        private List<String> nextRoundChecks = new ArrayList<String>();
        private List<PreviousCheckResult> checkResults = new ArrayList<PreviousCheckResult>();
    }

    /** previousInterviews[].checkResults 한 건: 확인할 점의 제목, 확인됐는지(CONFIRMED · PARTIAL · NOT_CONFIRMED), 면접에서 드러난 내용. */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PreviousCheckResult {
        private String title;
        private String status;
        private String finding;
    }

    /** 4.1 의 questionSetting: 공통 금지 질문과 사용 중인 질문 유형(우선순위 순). */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class QuestionSettingPart {
        private String ban;
        private List<QuestionTypePart> types = new ArrayList<QuestionTypePart>();
    }

    @Data
    @NoArgsConstructor
    public static class QuestionTypePart {
        private String name;
        private String description;
        private String criteria;
        /** RULE(대상 조건에 해당하는 지원자) · ALL(모든 지원자). */
        private String target;
        /** 「지원자 정보.항목」을 넣은 대상 조건 글. ALL 이면 "". */
        private String rule;
        /** 판단이 애매하면 SKIP(질문을 만들지 않음) · ASK(질문을 만듦). */
        private String unsure;
        private String examples;
        private String fallback;
        private String ban;
        /** 확인하려는 것 · 순위(같은 수면 같은 순위 묶음) · 묶음 이름 · 모자랄 때만(2026-12-14. API 명세 4.1). */
        private String purpose = "";
        private Integer rank;
        private String group = "";
        private Boolean onlyFill = Boolean.FALSE;

        public QuestionTypePart(String name, String description, String criteria, String target, String rule, String unsure, String examples,
                String fallback, String ban) {
            this.name = name;
            this.description = description;
            this.criteria = criteria;
            this.target = target;
            this.rule = rule;
            this.unsure = unsure;
            this.examples = examples;
            this.fallback = fallback;
            this.ban = ban;
        }
    }

    /** 페르소나 가운데 Agent 가 질문의 표현에 쓰는 부분(4.1 의 persona, 5장 context 의 persona). 배지 색 · 사용 여부는 보내지 않는다. */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PersonaPart {
        private String name;
        private String description;
        private String interviewStyle;
        /** SHORT · MEDIUM · LONG. */
        private String questionLength;
        private String followUpGuide;
        private String guard;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CandidatePart {
        /** 지원자 정보 이름 → 항목 이름 → 값(API 명세 4.1. 대상 조건의 「지원자 정보.항목」과 같은 이름). 만드는 곳은 agentconfig.service.ApplicantSources.profile. */
        private java.util.Map<String, Object> profile;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class QuestionCount {
        private int jd;
        private int resume;
    }

    @Data
    public static class BriefingResponse {
        private JsonNode summary;
        private List<GeneratedQuestion> questions = new ArrayList<GeneratedQuestion>();
        private List<String> excluded = new ArrayList<String>();
        private String model;
        /** 면접 종류별 요약 { items[{ questionTypeName, summary, sources }] }(parts 에 KIND_SUMMARY 일 때만. 2026-12-14). 아니면 null. */
        private JsonNode kindSummary;
        /** 질문 유형마다의 확인할 점(parts 에 CHECK_POINTS 일 때만. 2026-12-14). */
        private List<CheckPointPart> checkPoints = new ArrayList<CheckPointPart>();
    }

    /** 4.1 의 checkPoints 한 건: 질문 유형 이름, 제목, 무엇을 물어 확인할지. 질문의 category 와 질문 유형 이름으로 잇는다. */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CheckPointPart {
        private String questionTypeName;
        private String title;
        private String detail;
    }

    @Data
    @NoArgsConstructor
    public static class GeneratedQuestion {
        private String source;
        private String category;
        private String text;
        private String intent;
        /** 예상 꼬리질문의 글(선택). 요청에 predictedFollowUps 를 보냈을 때 온다. */
        private List<String> followUps = new ArrayList<String>();
        /** 대체 질문인가(선택). AI 가 만들지 못해 질문 유형의 대체 질문을 넣었을 때 true 로 온다. 없으면 false. */
        private boolean fallback;
        /** 첫 질문 지수 0 ~ 100(선택. 2026-12-15). 신입 확인할 점에서 만든 질문만 온다. */
        private Integer firstScore;
        /** 예상 답변 유형(선택. 2026-12-15). */
        private List<String> answerTypes = new ArrayList<String>();
        /** 평가 가이드(선택. 2026-12-15). */
        private List<String> guide = new ArrayList<String>();

        public GeneratedQuestion(String source, String category, String text, String intent) {
            this.source = source;
            this.category = category;
            this.text = text;
            this.intent = intent;
        }
    }

    // ---- GET /health (4장). 예외 없이 돌려주는 값이라 Agent 에 닿지 못하면 status 가 DOWN 이다. ----

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Health {
        /** UP | DOWN */
        private String status;
        /** 선택 항목(ServiceStatus 값: OK | DEGRADED | DOWN). Agent 가 주지 않으면 null. */
        private String llmStatus;
        private String sttStatus;
        /** 역할마다 지금 쓰는 모델(제안. API 명세 13장). Agent 가 주지 않으면 빈 목록. */
        private List<HealthModel> models = new ArrayList<HealthModel>();

        public Health(String status, String llmStatus, String sttStatus) {
            this.status = status;
            this.llmStatus = llmStatus;
            this.sttStatus = sttStatus;
        }

        public boolean isUp() {
            return "UP".equalsIgnoreCase(status);
        }
    }

    /** /health 의 models 한 줄. role: llm.fast | llm.quality | stt.live | stt.post */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class HealthModel {
        private String role;
        private String impl;
        private String model;
    }

    // ---- 4.2 evaluations ----

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CriterionItem {
        private String code;
        private String name;
        private String description;
        private int maxScore;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TranscriptLine {
        private int seq;
        private String speaker;
        private String text;
    }

    @Data
    public static class EvaluationRequest {
        private Track track;
        private InterviewType interviewType;
        private String jobTitle;
        private String jdText;
        private List<CriterionItem> criteria = new ArrayList<CriterionItem>();
        private List<TranscriptLine> transcript = new ArrayList<TranscriptLine>();
        private JsonNode briefingSummary;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ScoreItem {
        private String criterionCode;
        private Integer score;
        private String rationale;
        private List<Integer> evidenceSeqs = new ArrayList<Integer>();
    }

    @Data
    public static class EvaluationResponse {
        private List<ScoreItem> scores = new ArrayList<ScoreItem>();
        private String overallComment;
        private String model;
    }

    // ---- 4.3 reports ----

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class AiEvaluationPart {
        private List<ScoreItem> scores = new ArrayList<ScoreItem>();
        private String overallComment = "";
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PreviousRound {
        private InterviewType type;
        private String headline;
        private List<String> checkPoints = new ArrayList<String>();
    }

    @Data
    public static class ReportRequest {
        private Track track;
        private ReportDetail detail;
        private ReportBasis basis;
        private InterviewType interviewType;
        private String jobTitle;
        private String jdText;
        private List<TranscriptLine> transcript = new ArrayList<TranscriptLine>();
        private JsonNode briefingSummary;
        private AiEvaluationPart aiEvaluation = new AiEvaluationPart();
        private List<PreviousRound> previousRounds = new ArrayList<PreviousRound>();
        /** 면접 전에 만든 그 면접 종류의 확인할 점. 응답의 content.checkResults 가 같은 차례로 온다(2026-12-16). */
        private List<CheckPointPart> checkPoints = new ArrayList<CheckPointPart>();
    }

    @Data
    public static class ReportResponse {
        private JsonNode content;
        private String model;
    }

    // ---- 4.4 finalize ----

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class FinalizeResponse {
        private boolean flushed;
        private boolean postSttScheduled;
        private String audioRetention;
    }

    // ---- GET /internal/v1/stats (운영 통계). Agent 가 필드를 늘려도 깨지지 않게 모르는 필드는 무시한다. ----

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class StatsResponse {
        private String instanceId;
        /** 이 Agent 가 지금 맡고 있는 방 수. */
        private int rooms;
        /** 역할(llm.fast, stt.live ...) → 상태. */
        private Map<String, ProviderStat> providers = new LinkedHashMap<String, ProviderStat>();
        private List<RoomStat> roomStats = new ArrayList<RoomStat>();
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class ProviderStat {
        private String impl;
        private long calls;
        private long failures;
        private int waiting;
        private String health;
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class RoomStat {
        private Long roomId;
        private int queueDepth;
        private int maxQueueDepth;
        private int utterances;
        private int droppedChunks;
        private Boolean audioConnected;
    }
}
