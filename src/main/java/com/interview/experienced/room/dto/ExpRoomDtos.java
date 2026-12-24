package com.interview.experienced.room.dto;

import java.util.List;

import javax.validation.Valid;
import javax.validation.constraints.Min;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotEmpty;
import javax.validation.constraints.NotNull;

import com.fasterxml.jackson.databind.JsonNode;

import lombok.Getter;
import lombok.Setter;

/** 면접 방에 Agent 가 보내는 요청(API 명세 5장). */
public final class ExpRoomDtos {

    private ExpRoomDtos() {
    }

    /** Agent 가 보내는 전사 한 줄(5장의 utterances / refined-transcript 의 items[]). */
    @Getter
    @Setter
    public static class UtteranceInput {
        @NotNull
        @Min(1)
        private Integer seq;
        private String speaker;
        private String speakerMethod;
        private String rawText;
        private String refinedText;
        private Long startMs;
        private Long endMs;
        /** 맞춘 질문의 ID(`EQI…` 또는 `EFR…`). */
        private String matchedQuestionId;
    }

    /** Agent 가 보내는 꼬리 질문 후보 한 건. */
    @Getter
    @Setter
    public static class FollowUpInput {
        private String clientId;
        @NotBlank
        private String text;
        private String rationale;
        /** ANSWER · PREPARED(선택. 없으면 ANSWER). */
        private String origin;
        /** PREPARED 일 때 그 예상 꼬리 질문의 ID(선택. 2026-12-24). */
        private String preparedQuestionId;
    }

    @Getter
    @Setter
    public static class UtterancesRequest {
        @NotNull
        @Valid
        private List<UtteranceInput> items;
    }

    @Getter
    @Setter
    public static class FollowUpsRequest {
        private Integer basedOnSeq;
        /** 추천을 만든 AI 모델 이름(선택. 2026-12-15) */
        private String model;
        @NotEmpty
        @Valid
        private List<FollowUpInput> items;
    }

    @Getter
    @Setter
    public static class RefinedTranscriptRequest {
        private String sttModel;
        @NotEmpty(message = "보정 전사가 비어 있습니다.")
        @Valid
        private List<UtteranceInput> items;
        /** 이 순번까지의 받아 적은 말은 그대로 두고 그 뒤에 items 를 붙인다(면접 도중 Agent 가 다시 켜졌을 때). 없거나 0 이면 통째로 바꾼다. */
        private Integer afterSeq;
    }

    @Getter
    @Setter
    public static class EventRequest {
        @NotBlank
        private String type;
        private String message;
        private JsonNode data;
    }
}
