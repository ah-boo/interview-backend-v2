package com.interview.agent.dto;

import java.util.ArrayList;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.interview.recruitment.Track;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 백엔드 → Agent 의 대상 조건 테스트(POST /internal/v1/question-types/rule-test)의 요청·응답 모양.
 * 에이전트 관리의 질문 유형 팝업에서 저장하기 전의 대상 조건 글을 실제 지원자 몇 명으로 판단해 볼 때 쓴다.
 * 블라인드 원칙: 지원자의 이름 · 번호 · 블라인드 항목은 넣지 않는다. 지원자는 임시 키로만 가리키고,
 * 관리자가 대상 조건에서 고를 수 있는 항목(agentconfig.ApplicantSources)의 값만 간다.
 */
public final class RuleTestDtos {

    private RuleTestDtos() {
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Request {
        /** 「지원자 정보.항목」을 넣은 대상 조건 글. */
        private String rule;
        private Track track;
        private List<Applicant> applicants = new ArrayList<Applicant>();
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Applicant {
        /** 이 요청 안에서만 쓰는 임시 키("1", "2" …). 접수번호 · 지원자ID 가 아니다. */
        private String key;
        private List<Value> data = new ArrayList<Value>();
    }

    /** 항목 하나의 값들(여러 줄인 지원자 정보는 값이 여러 개다). */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Value {
        /** 지원자 정보의 화면 이름(예: 학력사항). */
        private String source;
        /** 항목의 화면 이름(예: 환산학점). */
        private String field;
        private List<String> values = new ArrayList<String>();
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Response {
        private List<Item> items = new ArrayList<Item>();
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Item {
        private String key;
        /** HIT(해당) · MISS(해당 없음) · UNKNOWN(판단 불가). */
        private String result;
        /** 판단의 근거 한 줄. */
        private String reason;
    }
}
