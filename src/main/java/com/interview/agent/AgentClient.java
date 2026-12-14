package com.interview.agent;

import com.interview.agent.dto.AgentDtos;
import com.interview.agent.dto.FollowUpTestDtos;
import com.interview.agent.dto.RuleTestDtos;

/**
 * Agent(별도 Python 서비스) 호출의 교체 지점. API 명세 4장.
 * app.agent.mode = http ({@link HttpAgentClient}, 기본) | fake ({@link FakeAgentClient}, 테스트·단독 실행)
 *
 * 모든 호출은 동기이고 실패하면 {@link AgentException} 을 던진다.
 * 제한 시간은 요청의 track 에 따라 다르다(app.agent.new-grad.*, app.agent.experienced.*).
 */
public interface AgentClient {

    /** Agent 가 살아 있는지. 예외를 던지지 않는다. */
    boolean isUp();

    /**
     * Agent 의 GET /health 응답(status 와, 있으면 llmStatus·sttStatus). 예외를 던지지 않는다.
     * Agent 에 닿지 못하면 status 가 DOWN 이고 나머지는 null 이다.
     */
    AgentDtos.Health health();

    AgentDtos.BriefingResponse createBriefing(AgentDtos.BriefingRequest request);

    /** 고른 예상 꼬리질문만 다시 만든다(Agent 의 POST /internal/v1/briefings/follow-ups. API 명세 4.1.1. 2026-12-09). */
    com.interview.agent.dto.FollowUpRedoDtos.Response regenerateFollowUps(com.interview.agent.dto.FollowUpRedoDtos.Request request);

    /** 만든 질문 · 예상 꼬리질문의 말투만 페르소나에 맞게 바꾼다(Agent 의 POST /internal/v1/briefings/restyle. API 명세 4.1.2. 2026-12-15). */
    com.interview.agent.dto.RestyleDtos.Response restyle(com.interview.agent.dto.RestyleDtos.Request request);

    AgentDtos.EvaluationResponse evaluate(AgentDtos.EvaluationRequest request);

    AgentDtos.ReportResponse createReport(AgentDtos.ReportRequest request);

    /** 방 마무리(남은 음성 처리, 사후 STT 예약). */
    AgentDtos.FinalizeResponse finalizeRoom(String roomId, boolean postStt);

    /** Agent 의 운영 통계(방별 큐·마이크 연결, provider 상태). API 명세 4장의 GET /internal/v1/stats. 짧은 제한 시간으로 부른다. */
    AgentDtos.StatsResponse stats();

    /**
     * 꼬리 질문 테스트: 샘플 답변과 저장하기 전의 지침으로 꼬리 질문을 만들어 본다(에이전트 관리의 꼬리 질문 추천 탭).
     * Agent 의 POST /internal/v1/follow-ups/test. 지원자 정보는 보내지 않는다.
     */
    FollowUpTestDtos.Response followUpTest(FollowUpTestDtos.Request request);

    /**
     * 대상 조건 테스트: 저장하기 전의 대상 조건 글에 지원자 몇 명이 해당하는지 판단해 본다(에이전트 관리의 질문 유형 팝업).
     * Agent 의 POST /internal/v1/question-types/rule-test. 이름 · 번호 · 블라인드 항목은 보내지 않는다.
     */
    RuleTestDtos.Response ruleTest(RuleTestDtos.Request request);
}
