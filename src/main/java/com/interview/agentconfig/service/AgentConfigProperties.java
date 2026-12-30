package com.interview.agentconfig.service;

import org.springframework.boot.context.properties.ConfigurationProperties;


import lombok.Getter;
import lombok.Setter;

/**
 * app.agent-config.* 설정. 에이전트 관리에서 쓰는 범위와 처음 값이다.
 * 화면은 질문 수의 범위를 GET /agents/{id}/question-types 응답의 limits 에서 읽는다.
 */
@ConfigurationProperties(prefix = "app.agent-config")
@Getter
@Setter
public class AgentConfigProperties {

    /** 면접 종류 이름의 최대 글자 수. */
    private int nameMaxLength = 20;

    /** 면접 종류 하나의 전체 질문 수(신입 · 경력 같다. 2026-12-30): 범위와 처음 값. 위 끝은 Agent 가 받는 값({@link QuestionPrepService#MAX_QUESTIONS})이다. */
    private Range maxQuestions = new Range(1, QuestionPrepService.MAX_QUESTIONS, 5);

    /** 질문마다 붙이는 예상 꼬리 질문의 최대 수: 범위와 처음 값. */
    private Range maxFollowUps = new Range(0, 4, 2);

    /** 면접 중 한 번에 추천하는 꼬리 질문 수: 범위와 기본값. */
    private Range followUpCount = new Range(1, 3, 2);

    @Getter
    @Setter
    public static class Range {
        private int min;
        private int max;
        private int defaultValue;

        public Range() {
        }

        public Range(int min, int max, int defaultValue) {
            this.min = min;
            this.max = max;
            this.defaultValue = defaultValue;
        }

        public boolean contains(long value) {
            return value >= min && value <= max;
        }

        /** 범위 밖의 값을 가까운 끝으로 맞춘다. */
        public int clamp(long value) {
            return (int) Math.min(max, Math.max(min, value));
        }
    }
}
