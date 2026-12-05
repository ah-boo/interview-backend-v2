package com.interview.questionbank;

/**
 * 질문 은행이 에이전트(면접 종류)를 찾는 문. 구현은 에이전트의 주인인 agentconfig 패키지에 있다.
 * agentconfig 가 질문 은행의 질문 수를 세려고 이 패키지의 service 를 부르므로, 반대 방향의 호출은 이 인터페이스로 끊는다.
 */
public interface BankAgentSource {

    /** 그 id 의 에이전트. 없으면 null. */
    BankAgent find(String agentId);
}
