package com.interview.agentconfig;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.interview.questionbank.BankAgent;
import com.interview.questionbank.BankAgentSource;

import lombok.RequiredArgsConstructor;

/** 질문 은행이 에이전트를 찾을 때 면접 종류 표에서 읽어 준다. */
@Component
@RequiredArgsConstructor
class InterviewKindBankAgentSource implements BankAgentSource {

    private final InterviewKindRepository kindRepository;

    @Override
    @Transactional(readOnly = true)
    public BankAgent find(Long agentId) {
        InterviewKind kind = agentId == null ? null : kindRepository.findById(agentId).orElse(null);
        return kind == null ? null : new BankAgent(kind.getId(), kind.getCode(), kind.isEnabled() && kind.isLiveEnabled());
    }
}
