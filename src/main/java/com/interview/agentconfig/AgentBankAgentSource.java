package com.interview.agentconfig;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.interview.questionbank.BankAgent;
import com.interview.questionbank.BankAgentSource;

import lombok.RequiredArgsConstructor;

/** 질문 은행이 에이전트를 찾을 때 에이전트 표에서 읽어 준다. 지운 에이전트는 없는 것과 같다. */
@Component
@RequiredArgsConstructor
class AgentBankAgentSource implements BankAgentSource {

    private final AgentRepository agentRepository;

    @Override
    @Transactional(readOnly = true)
    public BankAgent find(String agentId) {
        Agent agent = agentId == null ? null : agentRepository.findByIdAndDeletedFalse(agentId).orElse(null);
        return agent == null ? null : new BankAgent(agent.getId(), agent.getCode(), agent.isEnabled() && agent.isLiveEnabled());
    }
}
