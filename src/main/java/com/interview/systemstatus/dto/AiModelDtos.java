package com.interview.systemstatus.dto;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

import com.interview.systemstatus.vo.ServiceStatus;

import lombok.Getter;
import lombok.Setter;

/** 시스템 관리 > AI 모델(보기 전용. API 명세 13장, 제안)의 응답. */
public final class AiModelDtos {

    private AiModelDtos() {
    }

    @Getter
    @Setter
    public static class Models {
        private OffsetDateTime checkedAt;
        /** Agent 의 상태. DOWN 이면 items 는 비어 있다. */
        private ServiceStatus agentStatus;
        private List<Item> items = new ArrayList<Item>();
    }

    @Getter
    public static class Item {
        /** llm.fast | llm.quality | stt.live | stt.post */
        private final String role;
        /** LLM | STT */
        private final String kind;
        private final String model;
        private final String impl;
        /** 가짜 모델(impl 이 fake)인가. */
        private final boolean fake;
        private final ServiceStatus status;

        public Item(String role, String kind, String model, String impl, boolean fake, ServiceStatus status) {
            this.role = role;
            this.kind = kind;
            this.model = model;
            this.impl = impl;
            this.fake = fake;
            this.status = status;
        }
    }
}
