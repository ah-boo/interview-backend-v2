package com.interview.newgrad.common.service;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.interview.agentconfig.service.AgentUsageSource;
import com.interview.newgrad.generation.repository.NewGradQuestionSetRepository;

import lombok.RequiredArgsConstructor;

/**
 * 신입에서 에이전트가 쓰인 곳: 질문 묶음을 만든 지원자 수. 지운 묶음은 세지 않는다.
 * 접수번호는 시즌 안에서만 겹치지 않으므로 시즌마다 세어 더한다. 신입 면접 일정(평가위원조)은 에이전트를 가리키지 않아 면접 일정 수는 없다.
 */
@Component
@RequiredArgsConstructor
class NewGradAgentUsageSource implements AgentUsageSource {

    private final NewGradQuestionSetRepository setRepository;

    @Override
    @Transactional(readOnly = true)
    public long applicantsOf(String agentId) {
        long sum = 0;
        for (Long count : setRepository.countApplicantsOfAgentBySeason(agentId)) {
            sum += count.longValue();
        }
        return sum;
    }

    @Override
    public long interviewsOf(String agentId) {
        return 0;
    }

    @Override
    @Transactional(readOnly = true)
    public Map<String, Long> applicantsByAgent() {
        Map<String, Long> counts = new HashMap<String, Long>();
        for (Object[] row : setRepository.countApplicantsGroupedByAgentAndSeason()) {
            Long before = counts.get((String) row[0]);
            counts.put((String) row[0], Long.valueOf((before == null ? 0 : before.longValue()) + ((Long) row[2]).longValue()));
        }
        return counts;
    }

    @Override
    public Map<String, Long> interviewsByAgent() {
        return Collections.<String, Long>emptyMap();
    }
}
