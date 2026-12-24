package com.interview.agentconfig.service;

import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.interview.agent.dto.AgentLookupDtos;
import com.interview.agentconfig.entity.Prompt;
import com.interview.agentconfig.repository.PromptRepository;

import lombok.RequiredArgsConstructor;

/**
 * 프롬프트 표(`ITV_PROMPT_MST`)를 Agent 에 내준다(API 명세 18.3 의 프롬프트 조회. 2026-12-24).
 * 어느 줄을 쓸지는 Agent 가 고른다(유형 세 칸이 가장 구체적으로 맞는 것). 여기서는 그 작업의 줄을 모두 준다.
 */
@Service
@RequiredArgsConstructor
public class PromptService {

    private final PromptRepository repository;

    /** 그 작업의 지우지 않은 프롬프트, 새로 넣은 것부터. 없으면 빈 목록(Agent 는 함께 배포된 파일의 프롬프트를 쓴다). */
    @Transactional(readOnly = true)
    public List<AgentLookupDtos.StoredPrompt> lookup(String task) {
        List<AgentLookupDtos.StoredPrompt> out = new ArrayList<AgentLookupDtos.StoredPrompt>();
        for (Prompt p : repository.findByTaskIdAndDeletedFalseOrderByIdDesc(task)) {
            // 글이 빈 줄은 주지 않는다: Agent 가 빈 지시문으로 모델을 부르지 않고 파일의 프롬프트를 쓰게
            if (blank(p.getSystemPrompt()) || blank(p.getUserPrompt())) {
                continue;
            }
            out.add(new AgentLookupDtos.StoredPrompt(orNull(p.getApplicantType()), orNull(p.getDetailType()), orNull(p.getInterviewType()),
                    p.getSystemPrompt(), p.getUserPrompt()));
        }
        return out;
    }

    private static boolean blank(String s) {
        return s == null || s.trim().isEmpty();
    }

    /** 빈 글은 "모두"다(Oracle 은 빈 글을 NULL 로 두지만 H2 는 그대로 둔다). */
    private static String orNull(String s) {
        return blank(s) ? null : s.trim();
    }
}
