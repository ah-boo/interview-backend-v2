package com.interview.persona.dto;

import java.time.OffsetDateTime;
import java.util.List;

import com.interview.common.Times;
import com.interview.persona.entity.Persona;
import com.interview.persona.vo.BadgeColor;

import lombok.Getter;
import lombok.Setter;

/** API 명세 2.12 의 페르소나 요청·응답. */
public final class PersonaDtos {

    private PersonaDtos() {
    }

    /** Persona 전체 모양. */
    @Getter
    public static class PersonaDto {
        private final String id;
        private final String name;
        private final String tone;
        private final String description;
        private final String interviewStyle;
        private final String questionLength;
        private final String followUpGuide;
        private final String guard;
        private final boolean enabled;
        /** 마지막으로 고친 때(초 단위). 고칠 때 돌려보내면 그 사이 다른 사람이 고쳤는지 본다(2026-12-15). */
        private final OffsetDateTime updatedAt;

        public PersonaDto(Persona p) {
            this.id = p.getId();
            this.name = p.getName();
            this.tone = p.getTone();
            this.description = p.getDescription();
            this.interviewStyle = p.getInterviewStyle();
            this.questionLength = p.getQuestionLength();
            this.followUpGuide = p.getFollowUpGuide();
            this.guard = p.getGuard();
            this.enabled = p.isEnabled();
            this.updatedAt = Times.toOffset(p.getUpdatedAt());
        }
    }

    /** Interview 응답에 싣는 요약(API 명세 2.5). */
    @Getter
    public static class Summary {
        private final String id;
        private final String name;
        private final String tone;

        public Summary(Persona p) {
            this.id = p.getId();
            this.name = p.getName();
            this.tone = p.getTone();
        }
    }

    /** 배지 색 하나: 코드와 이름, 밝은 화면 · 어두운 화면의 색(RGB "20 40 160". 적지 않았으면 빈 글). */
    @Getter
    public static class BadgeColor {
        private final String code;
        private final String name;
        private final String light;
        private final String dark;

        public BadgeColor(String code, String name, String light, String dark) {
            this.code = code;
            this.name = name;
            this.light = light == null ? "" : light;
            this.dark = dark == null ? "" : dark;
        }
    }

    /** GET /admin/personas/badge-colors 의 응답. next 는 새로 만들 때 미리 골라 둘 색 코드. */
    @Getter
    public static class BadgeColors {
        private final List<BadgeColor> items;
        private final String next;

        public BadgeColors(List<BadgeColor> items, String next) {
            this.items = items;
            this.next = next;
        }
    }

    /** POST /admin/personas, PATCH /admin/personas/{id} 의 본문. PATCH 에서 name 이 없으면 enabled 만 본다. */
    @Getter
    @Setter
    public static class SaveRequest {
        private String name;
        private String tone;
        private String description;
        private String interviewStyle;
        private String questionLength;
        private String followUpGuide;
        private String guard;
        private Boolean enabled;
        /** PATCH 에 name 과 함께 보내면 지금 수정일과 견준다. 다르면 409 PERSONA_CHANGED(2026-12-15). */
        private OffsetDateTime updatedAt;
    }
}
