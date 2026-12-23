package com.interview.persona.dto;

/**
 * 페르소나 이름 배지의 색(2026-12-15. 코드 표 없이 이 enum 이 원본이다. API 명세 2.12).
 * 표 persona.badge_tone 에는 enum 이름(예 NAVY)이 저장된다. 순서가 고르는 목록의 순서다.
 * 바꾸면 frontend lib/badge-colors.js 도 함께 고친다.
 */
public enum BadgeColor {
    NAVY("남색", "20 40 160", "116 148 255"),
    GREEN("초록", "34 136 51", "96 205 110"),
    GRAY("회색", "139 149 161", "112 117 128"),
    TEAL("청록", "13 128 140", "45 190 200"),
    SKY("하늘", "2 132 199", "56 189 248"),
    VIOLET("보라", "109 40 217", "167 139 250"),
    PLUM("자주", "147 51 160", "214 120 220"),
    OLIVE("올리브", "101 120 20", "170 190 70"),
    BROWN("갈색", "120 80 50", "196 150 110"),
    SLATE("청회색", "71 85 105", "148 163 184");

    private final String label;
    private final String light;
    private final String dark;

    BadgeColor(String label, String light, String dark) {
        this.label = label;
        this.light = light;
        this.dark = dark;
    }

    public String getCode() {
        return name();
    }

    public String getLabel() {
        return label;
    }

    /** 밝은 화면의 색(RGB "20 40 160"). */
    public String getLight() {
        return light;
    }

    /** 어두운 화면의 색. */
    public String getDark() {
        return dark;
    }
}
