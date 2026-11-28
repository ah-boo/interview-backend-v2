package com.interview.systemstatus;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.fasterxml.jackson.databind.JsonNode;
import com.interview.agent.FakeAgentClient;
import com.interview.agent.dto.AgentDtos;
import com.interview.support.ApiTestSupport;

/** 시스템 관리 > AI 모델(보기 전용. API 명세 13장, 제안). */
class AiModelApiTest extends ApiTestSupport {

    @Autowired
    private FakeAgentClient fakeAgent;

    @AfterEach
    void restore() {
        fakeAgent.setFakeHealth(null);
    }

    @Test
    void modelsComeFromAgentHealthAndOnlyAdminCanRead() throws Exception {
        apiGet(null, "/api/v1/admin/models").expect(401);
        apiGet(login("E1002"), "/api/v1/admin/models").expect(403);
        String admin = login("E1001");

        // Agent 가 준 역할별 모델을 그대로 옮긴다. 상태는 LLM 은 llmStatus, 음성 인식은 sttStatus 를 따른다.
        AgentDtos.Health health = new AgentDtos.Health("UP", "DEGRADED", null);
        health.getModels().add(new AgentDtos.HealthModel("llm.fast", "fake", "fake-llm"));
        health.getModels().add(new AgentDtos.HealthModel("llm.quality", "openai_compatible", "sample-model"));
        health.getModels().add(new AgentDtos.HealthModel("stt.live", "whisper_http", "whisper-large-v3"));
        fakeAgent.setFakeHealth(health);

        JsonNode body = apiGet(admin, "/api/v1/admin/models").expect(200).json;
        assertThat(body.get("checkedAt").asText()).isNotEmpty();
        assertThat(body.get("agentStatus").asText()).isEqualTo("OK");
        JsonNode items = body.get("items");
        assertThat(items).hasSize(3);
        assertThat(items.get(0).get("role").asText()).isEqualTo("llm.fast");
        assertThat(items.get(0).get("kind").asText()).isEqualTo("LLM");
        assertThat(items.get(0).get("model").asText()).isEqualTo("fake-llm");
        assertThat(items.get(0).get("fake").asBoolean()).isTrue();
        assertThat(items.get(0).get("status").asText()).isEqualTo("DEGRADED");
        assertThat(items.get(1).get("impl").asText()).isEqualTo("openai_compatible");
        assertThat(items.get(1).get("fake").asBoolean()).isFalse();
        assertThat(items.get(2).get("kind").asText()).isEqualTo("STT");
        assertThat(items.get(2).get("status").asText()).isEqualTo("OK"); // sttStatus 가 없으면 Agent 의 상태

        // Agent 가 models 를 주지 않으면(옛 Agent) 빈 목록이다.
        fakeAgent.setFakeHealth(new AgentDtos.Health("UP", null, null));
        body = apiGet(admin, "/api/v1/admin/models").expect(200).json;
        assertThat(body.get("agentStatus").asText()).isEqualTo("OK");
        assertThat(body.get("items")).isEmpty();

        // Agent 에 닿지 못하면 DOWN 이고 목록이 비어 있다.
        fakeAgent.setFakeHealth(new AgentDtos.Health("DOWN", null, null));
        body = apiGet(admin, "/api/v1/admin/models").expect(200).json;
        assertThat(body.get("agentStatus").asText()).isEqualTo("DOWN");
        assertThat(body.get("items")).isEmpty();
    }
}
