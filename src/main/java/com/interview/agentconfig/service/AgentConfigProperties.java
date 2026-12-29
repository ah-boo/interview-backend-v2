package com.interview.agentconfig.service;

import org.springframework.boot.context.properties.ConfigurationProperties;

import com.interview.agentconfig.dto.Track;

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

    /** 신입의 질문 수(사용 중인 질문 유형마다 만드는 수): 범위와 처음 값. */
    private Range maxQuestions = new Range(1, 10, 5);

    /** 경력의 질문 수(면접 종류 하나의 전체 질문 수): 범위와 처음 값. 2026-12-29 고객 요청으로 20개까지 받는다(신입은 그대로). */
    private Range experiencedMaxQuestions = new Range(1, 20, 5);

    /** 질문마다 붙이는 예상 꼬리 질문의 최대 수: 범위와 처음 값. */
    private Range maxFollowUps = new Range(0, 4, 2);

    /** 면접 중 한 번에 추천하는 꼬리 질문 수: 범위와 기본값. */
    private Range followUpCount = new Range(1, 3, 2);

    /** 꼬리 질문 테스트(Agent 호출)의 제한 시간(초). agent.HttpAgentClient 가 읽는다. */
    private int followUpTestTimeoutSeconds = 30;

    /** 그 구분의 질문 수 범위. */
    public Range maxQuestions(Track track) {
        return track == Track.EXPERIENCED ? experiencedMaxQuestions : maxQuestions;
    }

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
