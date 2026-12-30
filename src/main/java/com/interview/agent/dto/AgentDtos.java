package com.interview.agent.dto;

import java.util.ArrayList;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Agent 와 주고받는 것 가운데 신입 · 경력 생성(NewGradAgentDtos)이 아닌 것: 앞 면접 결과, /health, 경력 면접 뒤 리포트(API 명세 18.6).
 */
public final class AgentDtos {

    private AgentDtos() {
    }

    /**
     * 앞 면접의 결과 한 건(2026-12-21): 앞 면접의 AI 리포트에서 옮긴 값. 경력 HR면접의 지원자 조회 프로필(18.5)에 싣는다.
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

    // ---- 경력 면접 뒤 리포트(18.6) ----

    /** 리포트 작업의 상태. status: PENDING · RUNNING · SUCCEEDED · FAILED. */
    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public static class ReportJob {
        private String jobId;
        private String status;
        private EvaluationReport result;
        private String errorCode;
        private String errorMessage;
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public static class EvaluationReport {
        /** 리포트 작성의 항목마다 하나. */
        private List<ReportSection> sections = new ArrayList<ReportSection>();
        /** 사전 리포트의 검증해야 할 내용마다 하나. */
        private List<VerificationResult> verificationResults = new ArrayList<VerificationResult>();
        /** 전체 음성을 다시 받아 적고 화자를 나눈 대화. */
        private List<DialogueTurn> dialogue = new ArrayList<DialogueTurn>();
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public static class ReportSection {
        private String itemName;
        private String strengths;
        private String weaknesses;
        private List<String> quotes = new ArrayList<String>();
        private String undetermined;
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public static class VerificationResult {
        private String issue;
        /** CONFIRMED · PARTIAL · NOT_CONFIRMED. */
        private String status;
        private String quote;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class DialogueTurn {
        /** INTERVIEWER · CANDIDATE. */
        private String speaker;
        private String text;
    }
}
