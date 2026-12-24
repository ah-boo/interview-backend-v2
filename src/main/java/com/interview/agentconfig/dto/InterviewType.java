package com.interview.agentconfig.dto;

/**
 * 면접 유형(직무 · 인성). Agent 와 주고받는 값이고(API 명세 1장), 신입의 면접 종류 코드도 이 이름 그대로다(JOB 기술면접 · PERSONALITY 임원면접).
 * 경력의 면접 종류 코드는 따로다(2026-12-24 사용자 결정): 기술면접 {@link #TECH} · HR면접 {@link #HR}.
 * DB · 화면 · 채용 시스템에서 받는 값은 그 코드이고, Agent 로 보낼 때만 {@link #of} 로 이 유형으로 바꾼다.
 */
public enum InterviewType {
    JOB, PERSONALITY;

    /** 경력의 면접 종류 코드. */
    public static final String TECH = "TECH";
    public static final String HR = "HR";

    /** 면접 종류 코드의 면접 유형: JOB · TECH 는 직무, PERSONALITY · HR 은 인성. 그 밖(관리자가 더한 면접 종류 등)은 null. */
    public static InterviewType of(String code) {
        if (TECH.equals(code) || JOB.name().equals(code)) {
            return JOB;
        }
        return HR.equals(code) || PERSONALITY.name().equals(code) ? PERSONALITY : null;
    }

    /** 그 구분에서 이 면접 유형을 가리키는 면접 종류 코드: 경력은 TECH · HR, 신입은 이름 그대로. */
    public String code(Track track) {
        if (track != Track.EXPERIENCED) {
            return name();
        }
        return this == JOB ? TECH : HR;
    }

    /**
     * 면접 종류를 한 화면 · 한 파일에 늘어놓는 차례(2026-12-18 사용자 결정): 직무(신입 JOB · 경력 TECH) → 인성(신입 PERSONALITY · 경력 HR) → 그 밖.
     * 면접은 대개 직무를 먼저 보고 인성을 본다. 그 밖의 면접 종류끼리는 부르는 쪽의 앞 차례(더한 순서)를 그대로 둔다.
     * 차례를 정하는 곳은 모두 이것을 쓴다(에이전트 목록, 신입 일정의 면접 종류).
     */
    public static int rank(String code) {
        InterviewType type = of(code);
        return type == JOB ? 0 : type == PERSONALITY ? 1 : 2;
    }

    /**
     * 면접 종류의 처음 이름. 구분마다 다르다: 신입은 임원면접 · 기술면접, 경력은 HR면접 · 기술면접(2026-12-17 고객 요청. 코드도 2026-12-24 부터 따로다).
     * 모르는 코드면 코드 그대로. 관리자가 이름을 고칠 수 있으므로, 에이전트가 있으면 이것 말고 그 에이전트의 이름을 쓴다.
     */
    public static String firstName(Track track, String code) {
        InterviewType type = of(code);
        if (type == JOB) {
            return "기술면접";
        }
        if (type == PERSONALITY) {
            return track == Track.EXPERIENCED ? "HR면접" : "임원면접";
        }
        return code;
    }
}
