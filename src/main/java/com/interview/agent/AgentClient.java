package com.interview.agent;

import com.interview.agent.dto.AgentDtos;
import com.interview.agent.dto.FollowUpTestDtos;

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

    /** 사전 리포트 · 질문(Agent 의 POST /internal/v1/briefings. API 명세 4.1). 2026-12-24 부터 경력만 부른다(신입은 아래 newGrad… 다섯). */
    AgentDtos.BriefingResponse createBriefing(AgentDtos.BriefingRequest request);

    /** 고른 예상 꼬리질문만 다시 만든다(Agent 의 POST /internal/v1/briefings/follow-ups. API 명세 4.1.1. 2026-12-09). */
    com.interview.agent.dto.FollowUpRedoDtos.Response regenerateFollowUps(com.interview.agent.dto.FollowUpRedoDtos.Request request);

    /** 만든 질문 · 예상 꼬리질문의 말투만 페르소나에 맞게 바꾼다(Agent 의 POST /internal/v1/briefings/restyle. API 명세 4.1.2. 2026-12-15). */
    com.interview.agent.dto.RestyleDtos.Response restyle(com.interview.agent.dto.RestyleDtos.Request request);

    /**
     * 신입 사전 리포트를 만든다(새 Agent 의 POST /new_grad/pre_report. API 명세 18.2. 2026-12-24).
     * 지원자 pk 와 유형만 보내고, Agent 가 만드는 동안 이 서버의 조회(18.3)를 읽어 간다. 면접 종류(인성 · 직무)마다 하나씩 온다.
     */
    com.interview.agent.dto.NewGradAgentDtos.PreReportResponse newGradPreReport(com.interview.agent.dto.NewGradAgentDtos.PreReportRequest request);

    /**
     * 신입 질문을 만든다(새 Agent 의 POST /new_grad/pre_questions. API 명세 18.2. 2026-12-24). 지원자 × 면접 종류마다 한 번.
     * 질문마다 선정 근거 · 예상 꼬리질문 · 평가 가이드와, 사용 중인 질문 스타일(페르소나)마다 말투를 바꾼 판이 함께 온다.
     */
    com.interview.agent.dto.NewGradAgentDtos.PreQuestionsResponse newGradPreQuestions(
            com.interview.agent.dto.NewGradAgentDtos.PreQuestionsRequest request);

    /**
     * 신입 질문 한 건만 다시 만든다(새 Agent 의 POST /new_grad/regenerate_question. API 명세 18.2. 2026-12-24).
     * 선정 근거 · 예상 꼬리질문 · 평가 가이드 · 질문 스타일별 판이 함께 온다. 두 번 만들어도 전과 같은 글이면 오류(NOT_REGENERATED)다.
     */
    com.interview.agent.dto.NewGradAgentDtos.RegenerateQuestionResponse newGradRegenerateQuestion(
            com.interview.agent.dto.NewGradAgentDtos.ExistingRequest request);

    /** 신입 예상 꼬리질문 한 건만 다시 만든다(POST /new_grad/regenerate_follow_up). 질문 스타일별 글이 함께 온다. */
    com.interview.agent.dto.NewGradAgentDtos.RegenerateFollowUpResponse newGradRegenerateFollowUp(
            com.interview.agent.dto.NewGradAgentDtos.ExistingRequest request);

    /** 기본 질문은 그대로 두고 질문 스타일별 판만 만든다(POST /new_grad/persona_questions). 사용 중인 질문 스타일 모두의 판이 온다. */
    com.interview.agent.dto.NewGradAgentDtos.PersonaQuestionsResponse newGradPersonaQuestions(
            com.interview.agent.dto.NewGradAgentDtos.ExistingRequest request);

    /**
     * 경력 사전 리포트를 만든다(새 Agent 의 POST /experienced/pre_report. API 명세 18.5. 2026-12-24). 지원자 × 면접 종류마다 한 번.
     * 요청 · 응답 모양이 신입 것과 같아 그 클래스를 함께 쓴다: 요청은 pk · 유형 · 면접 유형(JOB · PERSONALITY), 응답은 그 면접 종류의 리포트 하나.
     */
    com.interview.agent.dto.NewGradAgentDtos.Report experiencedPreReport(com.interview.agent.dto.NewGradAgentDtos.PreQuestionsRequest request);

    /**
     * 경력 질문을 만든다(새 Agent 의 POST /experienced/pre_questions. API 명세 18.5. 2026-12-24). 지원자 × 면접 종류마다 한 번.
     * 신입 것과 같은 모양에 질문마다 첫 질문 지수(first_question_index)가 더 온다.
     */
    com.interview.agent.dto.NewGradAgentDtos.PreQuestionsResponse experiencedPreQuestions(
            com.interview.agent.dto.NewGradAgentDtos.PreQuestionsRequest request);

    /**
     * 경력 질문 한 건만 다시 만든다(새 Agent 의 POST /experienced/regenerate_question. API 명세 18.5. 2026-12-24).
     * 신입 것과 같은 모양에 첫 질문 지수가 더 온다. 두 번 만들어도 전과 같은 글이면 오류(NOT_REGENERATED)다.
     */
    com.interview.agent.dto.NewGradAgentDtos.RegenerateQuestionResponse experiencedRegenerateQuestion(com.interview.agent.dto.NewGradAgentDtos.ExistingRequest request);

    /** 경력 예상 꼬리질문 한 건만 다시 만든다(POST /experienced/regenerate_follow_up). 질문 스타일별 글이 함께 온다. */
    com.interview.agent.dto.NewGradAgentDtos.RegenerateFollowUpResponse experiencedRegenerateFollowUp(com.interview.agent.dto.NewGradAgentDtos.ExistingRequest request);

    /** 경력 기본 질문은 그대로 두고 질문 스타일별 판만 만든다(POST /experienced/persona_questions). 사용 중인 질문 스타일 모두의 판이 온다. */
    com.interview.agent.dto.NewGradAgentDtos.PersonaQuestionsResponse experiencedPersonaQuestions(com.interview.agent.dto.NewGradAgentDtos.ExistingRequest request);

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
}
