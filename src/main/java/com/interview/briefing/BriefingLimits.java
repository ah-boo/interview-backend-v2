package com.interview.briefing;

import lombok.Getter;

/**
 * 면접마다 만들 질문 수를 따로 정하는 곳의 교체 지점. 구현이 값을 주면 app.briefing.* 의 질문 수 대신 그 값을 쓴다.
 * 값을 주는 구현이 없으면(모두 null) 앞서와 같이 app.briefing.* 을 쓴다.
 * - newgrad.NewGradBriefingLimits: 신입 지원자 파일로 만든 면접은 에이전트의 질문 생성 설정(최대 질문 수, 예상 꼬리 질문 수)을 쓴다.
 */
public interface BriefingLimits {

    /** 이 면접의 질문 수. 이 구현이 맡는 면접이 아니면 null. */
    Limits limitsFor(Long interviewId);

    @Getter
    class Limits {
        /** 만들 질문의 수(JD 질문과 서류 질문을 합쳐서). */
        private final int maxQuestions;
        /** 질문마다 미리 만들 예상 꼬리 질문의 수. 실시간 기능을 쓰지 않는 면접에서만 쓴다. */
        private final int maxFollowUps;

        public Limits(int maxQuestions, int maxFollowUps) {
            this.maxQuestions = maxQuestions;
            this.maxFollowUps = maxFollowUps;
        }
    }
}
