package com.interview.agentconfig;

/** 면접 유형. PERSONALITY = 신입 인성 면접 · 경력 HR면접, JOB = 신입 직무 면접 · 경력 기술면접(2026-12-17). */
public enum InterviewType {
    JOB, PERSONALITY;

    /**
     * 면접 종류의 처음 이름. 구분마다 다르다: 신입은 인성 면접 · 직무 면접, 경력은 HR면접 · 기술면접(2026-12-17 고객 요청. 코드는 같다).
     * 모르는 코드면 코드 그대로. 관리자가 이름을 고칠 수 있으므로, 에이전트가 있으면 이것 말고 그 에이전트의 이름을 쓴다.
     */
    public static String firstName(Track track, String code) {
        boolean experienced = track == Track.EXPERIENCED;
        if (JOB.name().equals(code)) {
            return experienced ? "기술면접" : "직무 면접";
        }
        if (PERSONALITY.name().equals(code)) {
            return experienced ? "HR면접" : "인성 면접";
        }
        return code;
    }
}
