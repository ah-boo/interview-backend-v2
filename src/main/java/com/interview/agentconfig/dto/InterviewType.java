package com.interview.agentconfig.dto;

/** 면접 유형. PERSONALITY = 신입 임원면접 · 경력 HR면접, JOB = 신입 기술면접 · 경력 기술면접(2026-12-17). */
public enum InterviewType {
    JOB, PERSONALITY;

    /**
     * 면접 종류를 한 화면 · 한 파일에 늘어놓는 차례(2026-12-18 사용자 결정): JOB(기술면접 · 기술면접) → PERSONALITY(임원면접 · HR면접) → 그 밖.
     * 면접은 대개 직무를 먼저 보고 인성을 본다. 그 밖의 면접 종류끼리는 부르는 쪽의 앞 차례(더한 순서)를 그대로 둔다.
     * 차례를 정하는 곳은 모두 이것을 쓴다(에이전트 목록, 신입 일정의 면접 종류).
     */
    public static int rank(String code) {
        if (JOB.name().equals(code)) {
            return 0;
        }
        return PERSONALITY.name().equals(code) ? 1 : 2;
    }

    /**
     * 면접 종류의 처음 이름. 구분마다 다르다: 신입은 임원면접 · 기술면접, 경력은 HR면접 · 기술면접(2026-12-17 고객 요청. 코드는 같다).
     * 모르는 코드면 코드 그대로. 관리자가 이름을 고칠 수 있으므로, 에이전트가 있으면 이것 말고 그 에이전트의 이름을 쓴다.
     */
    public static String firstName(Track track, String code) {
        boolean experienced = track == Track.EXPERIENCED;
        if (JOB.name().equals(code)) {
            return experienced ? "기술면접" : "기술면접";
        }
        if (PERSONALITY.name().equals(code)) {
            return experienced ? "HR면접" : "임원면접";
        }
        return code;
    }
}
