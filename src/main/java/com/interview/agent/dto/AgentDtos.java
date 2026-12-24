package com.interview.agent.dto;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.JsonNode;
import com.interview.agentconfig.dto.AgentConfigDtos;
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

    // ---- 면접 방 · 면접 뒤 리포트 · 지원자 조회가 함께 쓰는 조각(옛 4.1 브리핑 요청 · 응답은 2026-12-24 에 지웠다) ----

    /**
     * 앞 면접의 결과 한 건(2026-12-21): 앞 면접의 AI 리포트(4.3 ReportContent)에서 옮긴 값. 경력 HR면접의 지원자 조회 프로필(18.5)에 싣는다.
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

    /** 앞 면접 결과의 checkResults 한 건: 확인할 점의 제목, 확인됐는지(CONFIRMED · PARTIAL · NOT_CONFIRMED), 면접에서 드러난 내용. */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PreviousCheckResult {
        private String title;
        private String status;
        private String finding;
    }

    /** 페르소나 가운데 Agent 가 질문의 표현에 쓰는 부분(5장 context 의 persona). 배지 색 · 사용 여부는 보내지 않는다. */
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

    /** 확인할 점 한 건(4.3 리포트 요청의 checkPoints): 질문 유형 이름, 제목, 무엇을 물어 확인할지. */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CheckPointPart {
        private String questionTypeName;
        private String title;
        private String detail;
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
        /** 그 면접의 에이전트의 상세 유형(새 Agent 의 코드. 18.5). Agent 가 프롬프트를 고를 때만 쓴다(2026-12-25). 에이전트가 없으면 null. */
        private String applicantDetailType;
        /**
         * 그 면접의 에이전트의 리포트 작성: 항목 · 항목마다 정리할 내용 · 지침(2026-12-25). 응답의 content.competencies 가 항목과 같은 차례로 온다.
         * 고친 사람과 때는 싣지 않는다(그래서 ReportDto 가 아니라 그 위의 모양이다). 에이전트가 없으면 null.
         */
        private AgentConfigDtos.ReportDefaultDto reportSetting;
        /** 그 면접의 면접위원들이 물었음으로 표시한 질문(2026-12-25). AI 가 참고만 한다. */
        private List<AskedQuestionPart> askedQuestions = new ArrayList<AskedQuestionPart>();
    }

    /** 실제로 물은 질문 한 건(4.3 리포트 요청의 askedQuestions): kind 는 PREPARED(준비된 질문) · FOLLOW_UP(꼬리 질문). */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class AskedQuestionPart {
        private String kind;
        private String text;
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
