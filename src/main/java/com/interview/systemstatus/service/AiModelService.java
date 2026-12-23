package com.interview.systemstatus.service;

import org.springframework.stereotype.Service;

import com.interview.agent.AgentClient;
import com.interview.agent.dto.AgentDtos;
import com.interview.common.Times;
import com.interview.systemstatus.dto.AiModelDtos;
import com.interview.systemstatus.dto.ServiceStatus;

import lombok.RequiredArgsConstructor;

/**
 * 시스템 관리 > AI 모델(보기 전용. API 명세 13장, 제안).
 * 모델은 Agent 의 설정으로 정해지므로 Agent 의 /health 가 주는 models 를 그대로 옮긴다. 저장하는 것이 없고 바꾸는 기능도 없다.
 * 상태는 시스템 상태(2.13)와 같은 규칙이다: LLM 은 llmStatus, 음성 인식은 sttStatus, 그 값이 없으면 Agent 의 상태.
 */
@Service
@RequiredArgsConstructor
public class AiModelService {

    private final AgentClient agentClient;

    public AiModelDtos.Models models() {
        AgentDtos.Health health = agentClient.health();
        ServiceStatus agent = health.isUp() ? ServiceStatus.OK : ServiceStatus.DOWN;

        AiModelDtos.Models result = new AiModelDtos.Models();
        result.setCheckedAt(Times.toOffset(Times.now()));
        result.setAgentStatus(agent);
        if (!health.isUp() || health.getModels() == null) {
            return result;
        }
        for (AgentDtos.HealthModel m : health.getModels()) {
            boolean stt = m.getRole() != null && m.getRole().startsWith("stt.");
            ServiceStatus status = ServiceStatus.parse(stt ? health.getSttStatus() : health.getLlmStatus(), agent);
            result.getItems().add(new AiModelDtos.Item(m.getRole(), stt ? "STT" : "LLM", m.getModel(), m.getImpl(),
                    "fake".equalsIgnoreCase(m.getImpl()), status));
        }
        return result;
    }
}
