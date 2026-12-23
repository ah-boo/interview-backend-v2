package com.interview.agent.dto;

import java.util.ArrayList;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.interview.agentconfig.dto.Track;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 백엔드 → Agent 의 꼬리 질문 테스트(POST /internal/v1/follow-ups/test)의 요청·응답 모양.
 * 에이전트 관리의 꼬리 질문 추천 탭에서 저장하기 전의 지침으로 꼬리 질문을 만들어 볼 때 쓴다.
 * 블라인드 원칙: 지원자 정보는 넣지 않는다. 관리자가 적은 샘플 답변과 지침만 간다.
 */
public final class FollowUpTestDtos {

    private FollowUpTestDtos() {
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Request {
        /** 샘플 답변. */
        private String answer;
        /** AI 에게 주는 지침. */
        private String prompt;
        /** 만들 꼬리 질문 수. */
        private int count;
        /** 금지 질문(면접 중). 없으면 빈 문자열. */
        private String ban;
        private Track track;
        /** 면접 종류 이름(예: 신입 기술면접, 경력 기술면접). */
        private String interviewTypeName;
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Response {
        private List<String> items = new ArrayList<String>();
    }
}
