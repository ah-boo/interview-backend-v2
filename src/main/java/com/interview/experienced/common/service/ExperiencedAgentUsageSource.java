package com.interview.experienced.common.service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.interview.agentconfig.service.AgentUsageSource;
import com.interview.experienced.generation.repository.ExpQuestionSetRepository;
import com.interview.experienced.schedule.repository.ExpInterviewScheduleRepository;

import lombok.RequiredArgsConstructor;

/** 경력에서 에이전트가 쓰인 곳: 질문 묶음을 만든 지원자 수와, 그 에이전트에 맞춰진 면접 일정 수. 지운 줄은 세지 않는다. */
@Component
@RequiredArgsConstructor
class ExperiencedAgentUsageSource implements AgentUsageSource {

    private final ExpQuestionSetRepository setRepository;
    private final ExpInterviewScheduleRepository scheduleRepository;

    @Override
    @Transactional(readOnly = true)
    public long applicantsOf(String agentId) {
        return setRepository.countApplicantsOfAgent(agentId);
    }

    @Override
    @Transactional(readOnly = true)
    public long interviewsOf(String agentId) {
        return scheduleRepository.countByAgentIdAndDeletedFalse(agentId);
    }

    @Override
    @Transactional(readOnly = true)
    public Map<String, Long> applicantsByAgent() {
        return counts(setRepository.countApplicantsGroupedByAgent());
    }

    @Override
    @Transactional(readOnly = true)
    public Map<String, Long> interviewsByAgent() {
        return counts(scheduleRepository.countGroupedByAgent());
    }

    private static Map<String, Long> counts(List<Object[]> rows) {
        Map<String, Long> counts = new HashMap<String, Long>();
        for (Object[] row : rows) {
            counts.put((String) row[0], (Long) row[1]);
        }
        return counts;
    }
}
