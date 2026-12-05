package com.interview.agentconfig;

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

    /** 지원자 한 명에게 만드는 질문의 최대 수: 범위와 처음 값. */
    private Range maxQuestions = new Range(1, 10, 5);

    /** 질문마다 붙이는 예상 꼬리 질문의 최대 수: 범위와 처음 값. */
    private Range maxFollowUps = new Range(0, 4, 2);

    /** 면접 중 한 번에 추천하는 꼬리 질문 수: 범위와 기본값. */
    private Range followUpCount = new Range(1, 3, 2);

    /** 꼬리 질문 테스트(Agent 호출)의 제한 시간(초). agent.HttpAgentClient 가 읽는다. */
    private int followUpTestTimeoutSeconds = 30;

    /** 대상 조건 테스트(Agent 호출)의 제한 시간(초). agent.HttpAgentClient 가 읽는다. */
    private int ruleTestTimeoutSeconds = 60;

    /** 대상 조건 테스트에서 한 번에 뽑는 지원자 수(화면이 더한 번호는 따로 더 넣는다). */
    private int ruleTestSize = 6;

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
