package com.interview.agentconfig.dto;

/**
 * 지원자 유형(2026-12-15. 코드 표 없이 이 enum 이 원본이다. API 명세 1장 ApplicantType).
 * 표에는 enum 이름(예 OPEN)이 글자로 저장된다. 유형이 구분(신입 · 경력)을 정한다. 이름을 바꾸면 frontend lib/labels.js 의 APPLICANT_TYPE · AGENT_TYPE 도 고친다.
 */
public enum ApplicantType {
    OPEN("공채", Track.NEW_GRAD),
    INTERN("인턴", Track.NEW_GRAD),
    SCHOLARSHIP("장학생", Track.NEW_GRAD),
    PHD("신입박사", "신입박사(석사)", Track.EXPERIENCED),
    CAREER("기업경력", "기업체", Track.EXPERIENCED),
    CAREER_PHD("기업경력+박사", null, Track.EXPERIENCED),
    CAREER_MASTER("기업경력+석사", null, Track.EXPERIENCED);

    private final String label;
    private final String agentLabel;
    private final Track track;

    ApplicantType(String label, Track track) {
        this(label, label, track);
    }

    ApplicantType(String label, String agentLabel, Track track) {
        this.label = label;
        this.agentLabel = agentLabel;
        this.track = track;
    }

    /**
     * 에이전트를 두는 유형인가(2026-12-29 고객 요청). 경력은 지원자의 유형 넷을 화면에 그대로 보여 주되 에이전트는 둘로 관리한다:
     * PHD = 신입박사(석사)(신입박사 · 유형 없음), CAREER = 기업체(기업경력 · +박사 · +석사). 지원자 유형 → 에이전트 유형은 ExpTypes.agentType.
     */
    public boolean isAgentType() {
        return agentLabel != null;
    }

    /** 에이전트 관리에서 보이는 이름. 에이전트를 두지 않는 유형이면 지원자 유형의 이름. */
    public String getAgentLabel() {
        return agentLabel == null ? label : agentLabel;
    }

    /** 표에 저장하는 값(enum 이름). */
    public String getCode() {
        return name();
    }

    /** 화면 · 엑셀 · Agent 요청에 쓰는 한국어 이름. */
    public String getLabel() {
        return label;
    }

    /** 이 유형의 구분. */
    public Track getTrack() {
        return track;
    }

    /** 저장된 값(enum 이름 그대로)을 유형으로. 없거나 모르면 null. */
    public static ApplicantType of(String code) {
        if (code == null) {
            return null;
        }
        for (ApplicantType t : values()) {
            if (t.name().equals(code)) {
                return t;
            }
        }
        return null;
    }

    /**
     * 엑셀 등에서 온 글자를 유형으로 바꾼다. 한국어 이름(공백 무시)이나 enum 이름(대소문자 무시)을 받는다.
     * 비어 있거나 알 수 없는 값이면 null.
     */
    public static ApplicantType parse(String text) {
        if (text == null) {
            return null;
        }
        String key = text.replaceAll("\\s+", "");
        if (key.isEmpty()) {
            return null;
        }
        for (ApplicantType t : values()) {
            if (t.name().equalsIgnoreCase(key) || t.label.replaceAll("\\s+", "").equals(key)) {
                return t;
            }
        }
        return null;
    }
}
