package com.interview.experienced.room.dto;

import java.util.List;

import javax.validation.Valid;
import javax.validation.constraints.Min;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotEmpty;
import javax.validation.constraints.NotNull;

import lombok.Getter;
import lombok.Setter;

/** 면접 방에 Agent 가 보내는 요청(API 명세 18.6). 모르는 칸(type · source)은 읽지 않는다. */
public final class ExpRoomDtos {

    private ExpRoomDtos() {
    }

    @Getter
    @Setter
    public static class TicketRequest {
        private String ticket;
    }

    /** 확정된 말 한 줄(화면에 보내는 transcript.final 과 같은 모양). */
    @Getter
    @Setter
    public static class UtteranceInput {
        @NotNull
        @Min(1)
        private Integer seq;
        private String speaker;
        /** LLM · FIXED_ROLE(마이크 역할 고정) · MANUAL(면접위원이 고침). */
        private String speakerMethod;
        private String rawText;
        private String refinedText;
        private Long startMs;
        private Long endMs;
        /** 맞춘 준비된 질문의 ID(`EQI…`). */
        private String matchedQuestionId;
    }

    /** 추천한 꼬리 질문 한 건. */
    @Getter
    @Setter
    public static class FollowUpInput {
        /** Agent 가 붙인 추천 번호. 화면의 실시간 이벤트와 같은 값이다. */
        private String id;
        @NotBlank
        private String text;
        private String rationale;
        /** 추천할 때 진행 중이던 준비된 질문(없으면 null). */
        private String questionId;
    }

    @Getter
    @Setter
    public static class FollowUpsRequest {
        private Integer basedOnSeq;
        @NotEmpty
        @Valid
        private List<FollowUpInput> items;
    }
}
