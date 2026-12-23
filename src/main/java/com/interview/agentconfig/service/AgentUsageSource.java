package com.interview.agentconfig.service;

import java.util.Map;

/**
 * 에이전트(면접 종류)가 쓰인 곳을 세는 문. 구현은 질문 묶음 · 면접 일정의 주인인 기능 패키지(experienced, newgrad)에 있다.
 * 그 패키지들이 에이전트를 읽으려고 이 패키지를 부르므로, 반대 방향의 호출은 이 인터페이스로 끊는다. 구현이 여럿이면 모두 읽어 더한다.
 * 저장하지 않고 읽을 때 센다(`docs/db-v2/20261204/agent-db.md` 2절 5번).
 */
public interface AgentUsageSource {

    /** 그 에이전트로 질문 묶음을 만든 지원자 수(지우지 않은 묶음). */
    long applicantsOf(String agentId);

    /** 그 에이전트에 맞춰진 면접 일정 수(지우지 않은 일정). */
    long interviewsOf(String agentId);

    /** 에이전트 id → 질문 묶음을 만든 지원자 수. 없는 에이전트는 들어 있지 않다. */
    Map<String, Long> applicantsByAgent();

    /** 에이전트 id → 맞춰진 면접 일정 수. 없는 에이전트는 들어 있지 않다. */
    Map<String, Long> interviewsByAgent();
}
