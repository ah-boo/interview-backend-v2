package com.interview.agent;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.agent.dto.AgentDtos;
import com.interview.agent.dto.FollowUpTestDtos;
import com.interview.agent.dto.ReportDetail;
import com.interview.common.json.Json;

/**
 * Agent 없이 도는 가짜 구현(app.agent.mode=fake). 테스트와 백엔드 단독 실행에 쓴다.
 * 입력으로부터 정해진 규칙으로 결과를 만든다(모델 호출 없음, model = "fake-llm").
 * 받은 요청을 기록해 두므로 테스트에서 "Agent 로 무엇이 나갔는지" 확인할 수 있다.
 */
@Component
@ConditionalOnProperty(name = "app.agent.mode", havingValue = "fake")
public class FakeAgentClient implements AgentClient {

    public static final String MODEL = "fake-llm";
    private static final int MAX_RECORDED = 200;

    private final List<Object> recorded = Collections.synchronizedList(new ArrayList<Object>());
    private final List<String> finalizedRooms = Collections.synchronizedList(new ArrayList<String>());
    /** 경력 질문 요청은 따로 적는다: 모양이 경력 사전 리포트 요청과 같아 recorded 에 섞으면 테스트가 가릴 수 없다. */
    private final List<com.interview.agent.dto.NewGradAgentDtos.PreQuestionsRequest> experiencedQuestionRequests = Collections
            .synchronizedList(new ArrayList<com.interview.agent.dto.NewGradAgentDtos.PreQuestionsRequest>());

    /** 지금까지 받은 요청(오래된 순). */
    public List<Object> getRecorded() {
        synchronized (recorded) {
            return new ArrayList<Object>(recorded);
        }
    }

    /** 지금까지 받은 경력 질문 요청(POST /experienced/pre_questions. 오래된 순). */
    public List<com.interview.agent.dto.NewGradAgentDtos.PreQuestionsRequest> getExperiencedQuestionRequests() {
        synchronized (experiencedQuestionRequests) {
            return new ArrayList<com.interview.agent.dto.NewGradAgentDtos.PreQuestionsRequest>(experiencedQuestionRequests);
        }
    }

    public List<String> getFinalizedRooms() {
        synchronized (finalizedRooms) {
            return new ArrayList<String>(finalizedRooms);
        }
    }

    public void clearRecorded() {
        recorded.clear();
        experiencedQuestionRequests.clear();
        finalizedRooms.clear();
    }

    private void record(Object request) {
        recorded.add(request);
        while (recorded.size() > MAX_RECORDED) {
            recorded.remove(0);
        }
    }

    @Override
    public boolean isUp() {
        return true;
    }

    private volatile AgentDtos.Health fakeHealth;

    /** 테스트용: health() 가 돌려줄 값을 정한다. null 이면 기본값(UP, llmStatus·sttStatus 없음). */
    public void setFakeHealth(AgentDtos.Health health) {
        this.fakeHealth = health;
    }

    @Override
    public AgentDtos.Health health() {
        AgentDtos.Health health = fakeHealth;
        return health != null ? health : new AgentDtos.Health("UP", null, null);
    }

    private volatile String heldJobTitle;
    private volatile java.util.concurrent.CountDownLatch briefingHold;

    /**
     * 테스트용: 그 직무명의 브리핑 호출을 latch 가 풀릴 때까지(최대 30초) 붙잡아 둔다. "브리핑 작업이 도는 중"을 만들 때 쓴다.
     * latch 가 null 이면 붙잡지 않는다.
     */
    public void holdBriefingsOf(String jobTitle, java.util.concurrent.CountDownLatch latch) {
        this.heldJobTitle = jobTitle;
        this.briefingHold = latch;
    }

    private volatile String failingJobTitle;

    /** 테스트용: 그 직무명의 브리핑 호출을 실패시킨다(Agent 가 응답하지 않을 때의 다시 시도 · 실패를 볼 때). null 이면 실패시키지 않는다. */
    public void failBriefingsOf(String jobTitle) {
        this.failingJobTitle = jobTitle;
    }

    private volatile boolean failingCareerSummary;

    /** 테스트용: 학력 · 경력 요약(18.7)만 실패하게 한다. 다 쓰면 false 로 되돌린다. */
    public void failCareerSummary(boolean fail) {
        failingCareerSummary = fail;
    }

    /** 가짜 학력 · 경력 요약: 실제 Agent 처럼 지원자 조회를 읽고, 유형마다의 이름표로 한 줄씩 만든다. */
    @Override
    public com.interview.agent.dto.NewGradAgentDtos.CareerSummary careerSummary(com.interview.agentconfig.dto.Track track, String applicantId) {
        record(new com.interview.agent.dto.NewGradAgentDtos.CareerSummaryRequest(applicantId));
        if (failingCareerSummary) {
            throw new AgentException(AgentException.AGENT_UNAVAILABLE, "Agent 가 응답하지 않습니다. (가짜 장애)", null);
        }
        boolean newGrad = track == com.interview.agentconfig.dto.Track.NEW_GRAD;
        if (newGrad) {
            newGradLookup.applicant(applicantId);
        } else {
            experiencedLookup.applicant(applicantId);
        }
        com.interview.agent.dto.NewGradAgentDtos.CareerSummary summary = new com.interview.agent.dto.NewGradAgentDtos.CareerSummary();
        summary.setHeadline("학력 · 경력 한 줄 요약(가짜 AI)");
        for (String label : newGrad ? new String[] { "경력", "대내외활동" } : new String[] { "근무경력", "연구경력" }) {
            com.interview.agent.dto.NewGradAgentDtos.CareerLine line = new com.interview.agent.dto.NewGradAgentDtos.CareerLine();
            line.setLabel(label);
            line.setText("가짜 AI 가 줄인 " + label + " 한 줄");
            summary.getItems().add(line);
        }
        return summary;
    }

    /** 테스트가 그 직무명에 걸어 둔 장애 · 붙잡기를 따른다. */
    private void failOrHold(String jobTitle) {
        String failing = failingJobTitle;
        if (failing != null && failing.equals(jobTitle)) {
            throw new AgentException(AgentException.AGENT_UNAVAILABLE, "Agent 가 응답하지 않습니다. (가짜 장애)", null);
        }
        java.util.concurrent.CountDownLatch hold = briefingHold;
        if (hold != null && heldJobTitle != null && heldJobTitle.equals(jobTitle)) {
            try {
                hold.await(30, java.util.concurrent.TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }

    // 새 Agent 는 만드는 동안 이 서버의 조회(API 명세 18.3)를 읽어 간다. 가짜도 같은 조회를 쓴다
    @org.springframework.beans.factory.annotation.Autowired
    @org.springframework.context.annotation.Lazy
    private com.interview.newgrad.generation.service.NewGradAgentLookup newGradLookup;
    @org.springframework.beans.factory.annotation.Autowired
    @org.springframework.context.annotation.Lazy
    private com.interview.experienced.generation.service.ExpAgentLookup experiencedLookup;
    @org.springframework.beans.factory.annotation.Autowired
    @org.springframework.context.annotation.Lazy
    private com.interview.agentconfig.service.QuestionPrepService questionPrep;
    @org.springframework.beans.factory.annotation.Autowired
    @org.springframework.context.annotation.Lazy
    private com.interview.persona.service.PersonaService personas;

    private volatile String failingPersonaId;

    /** 테스트용: 이 페르소나의 판은 만들지 못한 것으로 준다(null 이면 되돌린다). */
    public void failPersonaVersionsOf(String personaId) {
        this.failingPersonaId = personaId;
    }

    /**
     * 신입 질문(API 명세 18.2): 질문 유형마다 질문 하나(순위가 높은 것부터, 질문 수까지)와, 사용 중인 페르소나마다 앞에 이름을 붙인 판.
     * 진짜 Agent 와 다른 점: 질문 유형이 질문 수보다 적으면 유형 수만큼만 만든다(진짜는 질문 수를 채운다).
     * 질문 유형이 하나도 없으면 유형 없는 질문을 질문 수만큼 만든다(진짜는 그 면접 종류를 만들지 않는다).
     */
    @Override
    public com.interview.agent.dto.NewGradAgentDtos.PreQuestionsResponse newGradPreQuestions(
            com.interview.agent.dto.NewGradAgentDtos.PreQuestionsRequest request) {
        record(request);
        String job = newGradLookup.jobDescription(request.getApplicantId()).getTitle();
        failOrHold(job);
        String type = "OPEN_RECRUIT".equals(request.getDetailType()) ? "OPEN" : request.getDetailType();
        return preQuestions(com.interview.agentconfig.dto.Track.NEW_GRAD, type, request.getInterviewType(), job, false);
    }

    /**
     * 경력 질문(API 명세 18.5): 신입 것과 같은 모양에 질문마다 첫 질문 지수가 붙는다(앞 질문일수록 높다).
     * 진짜 Agent 처럼 지원자 조회를 읽는다.
     */
    @Override
    public com.interview.agent.dto.NewGradAgentDtos.PreQuestionsResponse experiencedPreQuestions(
            com.interview.agent.dto.NewGradAgentDtos.PreQuestionsRequest request) {
        experiencedQuestionRequests.add(request);
        while (experiencedQuestionRequests.size() > MAX_RECORDED) {
            experiencedQuestionRequests.remove(0);
        }
        experiencedLookup.applicant(request.getApplicantId());
        String job = experiencedLookup.jobDescription(request.getApplicantId()).getTitle();
        failOrHold(job);
        com.interview.agentconfig.dto.Track track = com.interview.agentconfig.dto.Track.EXPERIENCED;
        return preQuestions(track, com.interview.experienced.common.service.ExpTypes.fromAgent(request.getDetailType()),
                com.interview.agentconfig.dto.InterviewType.valueOf(request.getInterviewType()).code(track), job, true);
    }

    private com.interview.agent.dto.NewGradAgentDtos.PreQuestionsResponse preQuestions(com.interview.agentconfig.dto.Track track, String type,
            String kind, String job, boolean firstIndex) {
        com.interview.agent.dto.AgentLookupDtos.GenerationSetting setting = questionPrep.lookupSetting(track, type, kind);
        if (setting == null) {
            throw new AgentException("NO_INTERVIEW_TYPE", "이 유형에 쓰는 면접 종류가 없습니다.", null);
        }
        List<com.interview.agent.dto.AgentLookupDtos.QuestionTypeRule> rules = new ArrayList<com.interview.agent.dto.AgentLookupDtos.QuestionTypeRule>(
                questionPrep.lookupRules(track, type, kind));
        Collections.sort(rules, new java.util.Comparator<com.interview.agent.dto.AgentLookupDtos.QuestionTypeRule>() {
            @Override
            public int compare(com.interview.agent.dto.AgentLookupDtos.QuestionTypeRule x, com.interview.agent.dto.AgentLookupDtos.QuestionTypeRule y) {
                return Integer.compare(x.getPriority(), y.getPriority());
            }
        });
        com.interview.agent.dto.NewGradAgentDtos.PreQuestionsResponse response = new com.interview.agent.dto.NewGradAgentDtos.PreQuestionsResponse();
        for (com.interview.persona.entity.Persona p : personas.list()) {
            if (p.isEnabled()) {
                com.interview.agent.dto.NewGradAgentDtos.PersonaStatus status = new com.interview.agent.dto.NewGradAgentDtos.PersonaStatus();
                status.setPersonaId(p.getId());
                status.setStatus(p.getId().equals(failingPersonaId) ? "FAILED" : "OK");
                response.getPersonaStatuses().add(status);
            }
        }
        // 신입은 질문 유형마다 설정의 질문 수만큼(2026-12-28. API 명세 18.2), 경력은 유형마다 하나씩 설정의 질문 수까지
        boolean perType = track == com.interview.agentconfig.dto.Track.NEW_GRAD && !rules.isEmpty();
        int each = perType ? setting.getMaxQuestions() : 1;
        int total = perType ? rules.size() * each : setting.getMaxQuestions();
        if (track == com.interview.agentconfig.dto.Track.NEW_GRAD) {
            // 새 Agent 는 이번에 목표로 한 전체 수를 알려 준다(2026-12-29. API 명세 18.2 target)
            response.setTarget(Integer.valueOf(total));
        }
        for (int i = 0; i < total && (rules.isEmpty() || i / each < rules.size()); i++) {
            com.interview.agent.dto.AgentLookupDtos.QuestionTypeRule rule = rules.isEmpty() ? null : rules.get(i / each);
            String name = rule == null ? job + " 직무 " + (i + 1) + "번" : rule.getName() + (i % each == 0 ? "" : " " + (i % each + 1) + "번째");
            com.interview.agent.dto.NewGradAgentDtos.Question q = new com.interview.agent.dto.NewGradAgentDtos.Question();
            q.setOrder(Integer.valueOf(i + 1));
            q.setQuestionTypeCode(rule == null ? null : rule.getCode());
            q.setQuestion(name + "와 관련해 직접 맡았던 일과 그 결과를 구체적으로 말씀해 주세요.");
            q.setRationale("지원서에 " + name + "와 관계있는 경험을 적어, 본인이 한 범위를 확인하려고 골랐습니다.");
            for (int n = 1; n <= setting.getMaxFollowUps(); n++) {
                q.getFollowUps().add(name + " 질문의 예상 꼬리질문 " + n + ": 그 일에서 어려웠던 점을 말해 주세요.");
            }
            q.setEvaluationGuide("좋은 답변은 본인이 직접 한 일과 판단 근거를 설명하고 결과를 숫자나 사실로 말합니다.");
            if (firstIndex) {
                com.interview.agent.dto.NewGradAgentDtos.FirstQuestionIndex index = new com.interview.agent.dto.NewGradAgentDtos.FirstQuestionIndex();
                index.setScore(Integer.valueOf(Math.max(0, 90 - i * 10)));
                index.setReason("지원자가 편하게 말을 꺼낼 수 있는 경험을 묻습니다.");
                q.setFirstQuestionIndex(index);
            }
            for (com.interview.persona.entity.Persona p : personas.list()) {
                if (p.isEnabled() && !p.getId().equals(failingPersonaId)) {
                    com.interview.agent.dto.NewGradAgentDtos.PersonaVersion v = new com.interview.agent.dto.NewGradAgentDtos.PersonaVersion();
                    v.setPersonaId(p.getId());
                    v.setQuestion("[" + p.getName() + "] " + q.getQuestion());
                    for (String f : q.getFollowUps()) {
                        v.getFollowUps().add("[" + p.getName() + "] " + f);
                    }
                    q.getPersonaVersions().add(v);
                }
            }
            response.getQuestions().add(q);
        }
        return response;
    }

    private final java.util.concurrent.atomic.AtomicInteger redone = new java.util.concurrent.atomic.AtomicInteger();

    /** 사용 중이고 테스트가 실패시키지 않은 질문 스타일. */
    private List<com.interview.persona.entity.Persona> stylers() {
        List<com.interview.persona.entity.Persona> out = new ArrayList<com.interview.persona.entity.Persona>();
        for (com.interview.persona.entity.Persona p : personas.list()) {
            if (p.isEnabled() && !p.getId().equals(failingPersonaId)) {
                out.add(p);
            }
        }
        return out;
    }

    private static com.interview.agent.dto.NewGradAgentDtos.ExistingQuestion targetOf(com.interview.agent.dto.NewGradAgentDtos.ExistingRequest request) {
        for (com.interview.agent.dto.NewGradAgentDtos.ExistingQuestion q : request.getQuestions()) {
            if (q.getQuestionId().equals(request.getTargetQuestionId())) {
                return q;
            }
        }
        throw new AgentException("TARGET_NOT_FOUND", "questions 안에 대상 질문이 없습니다.", null);
    }

    /** 신입 질문 한 건 다시 만들기(가짜. 18.2): 부를 때마다 다른 글. 순서 · 질문 유형은 대상 질문의 값 그대로, 꼬리질문은 설정의 수만큼. */
    @Override
    public com.interview.agent.dto.NewGradAgentDtos.RegenerateQuestionResponse newGradRegenerateQuestion(com.interview.agent.dto.NewGradAgentDtos.ExistingRequest request) {
        record(request);
        failOrHold(newGradLookup.jobDescription(request.getApplicantId()).getTitle());
        String type = "OPEN_RECRUIT".equals(request.getDetailType()) ? "OPEN" : request.getDetailType();
        return regenerateQuestion(request, questionPrep.lookupSetting(com.interview.agentconfig.dto.Track.NEW_GRAD, type, request.getInterviewType()), false);
    }

    /** 경력 질문 한 건 다시 만들기(가짜. 18.5): 신입 것과 같고 첫 질문 지수가 붙는다. */
    @Override
    public com.interview.agent.dto.NewGradAgentDtos.RegenerateQuestionResponse experiencedRegenerateQuestion(com.interview.agent.dto.NewGradAgentDtos.ExistingRequest request) {
        record(request);
        failOrHold(experiencedLookup.jobDescription(request.getApplicantId()).getTitle());
        return regenerateQuestion(request, questionPrep.lookupSetting(com.interview.agentconfig.dto.Track.EXPERIENCED,
                com.interview.experienced.common.service.ExpTypes.fromAgent(request.getDetailType()),
                com.interview.agentconfig.dto.InterviewType.valueOf(request.getInterviewType()).code(com.interview.agentconfig.dto.Track.EXPERIENCED)), true);
    }

    private com.interview.agent.dto.NewGradAgentDtos.RegenerateQuestionResponse regenerateQuestion(com.interview.agent.dto.NewGradAgentDtos.ExistingRequest request,
            com.interview.agent.dto.AgentLookupDtos.GenerationSetting setting, boolean firstIndex) {
        com.interview.agent.dto.NewGradAgentDtos.ExistingQuestion target = targetOf(request);
        int n = redone.incrementAndGet();
        com.interview.agent.dto.NewGradAgentDtos.Question q = new com.interview.agent.dto.NewGradAgentDtos.Question();
        q.setOrder(target.getOrder());
        q.setQuestionTypeCode(target.getQuestionTypeCode());
        q.setQuestion("다시 만든 질문 " + n + ": 그 경험에서 가장 어려웠던 판단을 하나 골라 그렇게 정한 까닭을 말씀해 주세요.");
        q.setRationale("앞 질문과 다른 각도에서 본인의 판단을 확인하려고 골랐습니다.");
        for (int i = 1; setting != null && i <= setting.getMaxFollowUps(); i++) {
            q.getFollowUps().add("다시 만든 질문 " + n + "의 예상 꼬리질문 " + i + ": 다시 한다면 무엇을 다르게 하겠습니까?");
        }
        q.setEvaluationGuide("좋은 답변은 판단의 근거와 결과를 함께 말합니다.");
        if (firstIndex) {
            com.interview.agent.dto.NewGradAgentDtos.FirstQuestionIndex index = new com.interview.agent.dto.NewGradAgentDtos.FirstQuestionIndex();
            index.setScore(Integer.valueOf(55));
            index.setReason("본인의 판단을 묻는 질문이라 첫 질문으로는 조금 무겁습니다.");
            q.setFirstQuestionIndex(index);
        }
        for (com.interview.persona.entity.Persona p : stylers()) {
            com.interview.agent.dto.NewGradAgentDtos.PersonaVersion v = new com.interview.agent.dto.NewGradAgentDtos.PersonaVersion();
            v.setPersonaId(p.getId());
            v.setQuestion("[" + p.getName() + "] " + q.getQuestion());
            for (String f : q.getFollowUps()) {
                v.getFollowUps().add("[" + p.getName() + "] " + f);
            }
            q.getPersonaVersions().add(v);
        }
        com.interview.agent.dto.NewGradAgentDtos.RegenerateQuestionResponse response = new com.interview.agent.dto.NewGradAgentDtos.RegenerateQuestionResponse();
        response.setQuestion(q);
        return response;
    }

    /** 신입 예상 꼬리질문 한 건 다시 만들기(가짜. 18.2): 부를 때마다 다른 글과, 질문 스타일마다 앞에 이름을 붙인 글. */
    @Override
    public com.interview.agent.dto.NewGradAgentDtos.RegenerateFollowUpResponse newGradRegenerateFollowUp(com.interview.agent.dto.NewGradAgentDtos.ExistingRequest request) {
        record(request);
        failOrHold(newGradLookup.jobDescription(request.getApplicantId()).getTitle());
        return regenerateFollowUp(request);
    }

    /** 경력 예상 꼬리질문 한 건 다시 만들기(가짜. 18.5): 신입 것과 같다. */
    @Override
    public com.interview.agent.dto.NewGradAgentDtos.RegenerateFollowUpResponse experiencedRegenerateFollowUp(com.interview.agent.dto.NewGradAgentDtos.ExistingRequest request) {
        record(request);
        failOrHold(experiencedLookup.jobDescription(request.getApplicantId()).getTitle());
        return regenerateFollowUp(request);
    }

    private com.interview.agent.dto.NewGradAgentDtos.RegenerateFollowUpResponse regenerateFollowUp(com.interview.agent.dto.NewGradAgentDtos.ExistingRequest request) {
        if (request.getTargetFollowUpOrder() == null || request.getTargetFollowUpOrder().intValue() > targetOf(request).getFollowUps().size()) {
            throw new AgentException("TARGET_NOT_FOUND", "대상 질문에 그 순서의 꼬리질문이 없습니다.", null);
        }
        com.interview.agent.dto.NewGradAgentDtos.RegenerateFollowUpResponse response = new com.interview.agent.dto.NewGradAgentDtos.RegenerateFollowUpResponse();
        response.setText("다시 만든 예상 꼬리질문 " + redone.incrementAndGet() + ": 그 답에서 가장 자신 있는 부분을 다시 설명해 주세요.");
        for (com.interview.persona.entity.Persona p : stylers()) {
            com.interview.agent.dto.NewGradAgentDtos.FollowUpVersion v = new com.interview.agent.dto.NewGradAgentDtos.FollowUpVersion();
            v.setPersonaId(p.getId());
            v.setText("[" + p.getName() + "] " + response.getText());
            response.getPersonaVersions().add(v);
        }
        return response;
    }

    /** 신입 질문 스타일별 판만 만들기(가짜. 18.2): 받은 질문마다, 사용 중인 질문 스타일마다 앞에 이름을 붙인 판. 수 · 순서는 그대로. */
    @Override
    public com.interview.agent.dto.NewGradAgentDtos.PersonaQuestionsResponse newGradPersonaQuestions(com.interview.agent.dto.NewGradAgentDtos.ExistingRequest request) {
        record(request);
        failOrHold(newGradLookup.jobDescription(request.getApplicantId()).getTitle());
        return personaQuestions(request);
    }

    /** 경력 질문 스타일별 판만 만들기(가짜. 18.5): 신입 것과 같다. */
    @Override
    public com.interview.agent.dto.NewGradAgentDtos.PersonaQuestionsResponse experiencedPersonaQuestions(com.interview.agent.dto.NewGradAgentDtos.ExistingRequest request) {
        record(request);
        failOrHold(experiencedLookup.jobDescription(request.getApplicantId()).getTitle());
        return personaQuestions(request);
    }

    private com.interview.agent.dto.NewGradAgentDtos.PersonaQuestionsResponse personaQuestions(com.interview.agent.dto.NewGradAgentDtos.ExistingRequest request) {
        com.interview.agent.dto.NewGradAgentDtos.PersonaQuestionsResponse response = new com.interview.agent.dto.NewGradAgentDtos.PersonaQuestionsResponse();
        for (com.interview.agent.dto.NewGradAgentDtos.ExistingQuestion q : request.getQuestions()) {
            com.interview.agent.dto.NewGradAgentDtos.PersonaQuestionItem item = new com.interview.agent.dto.NewGradAgentDtos.PersonaQuestionItem();
            item.setQuestionId(q.getQuestionId());
            // 실패시킨 질문 스타일도 여기서는 만든다(질문과 함께 오지 않은 판을 따로 만드는 길을 테스트가 본다)
            for (com.interview.persona.entity.Persona p : personas.list()) {
                if (!p.isEnabled()) {
                    continue;
                }
                com.interview.agent.dto.NewGradAgentDtos.PersonaVersion v = new com.interview.agent.dto.NewGradAgentDtos.PersonaVersion();
                v.setPersonaId(p.getId());
                v.setQuestion("[" + p.getName() + "] " + q.getQuestion());
                for (com.interview.agent.dto.NewGradAgentDtos.ExistingFollowUp f : q.getFollowUps()) {
                    v.getFollowUps().add("[" + p.getName() + "] " + f.getText());
                }
                item.getPersonaVersions().add(v);
            }
            response.getQuestions().add(item);
        }
        return response;
    }

    /**
     * 신입 사전 리포트(API 명세 18.2): 쓰는 에이전트가 있는 면접 종류마다 핵심 이력 하나와, 질문 유형마다 검증해야 할 내용 하나(순위가 높은 것부터).
     * 진짜 Agent 와 다른 점: 질문 유형이 하나도 없어도 에이전트가 있으면 리포트를 준다(진짜는 그 면접 종류를 건너뛴다).
     */
    @Override
    public com.interview.agent.dto.NewGradAgentDtos.PreReportResponse newGradPreReport(
            com.interview.agent.dto.NewGradAgentDtos.PreReportRequest request) {
        record(request);
        String job = newGradLookup.jobDescription(request.getApplicantId()).getTitle();
        failOrHold(job);
        String type = "OPEN_RECRUIT".equals(request.getDetailType()) ? "OPEN" : request.getDetailType();
        com.interview.agent.dto.NewGradAgentDtos.PreReportResponse response = new com.interview.agent.dto.NewGradAgentDtos.PreReportResponse();
        response.setApplicantId(request.getApplicantId());
        for (String kind : new String[] { "PERSONALITY", "JOB" }) {
            if (questionPrep.lookupSetting(com.interview.agentconfig.dto.Track.NEW_GRAD, type, kind) == null) {
                continue;
            }
            com.interview.agent.dto.NewGradAgentDtos.Evidence evidence = new com.interview.agent.dto.NewGradAgentDtos.Evidence();
            evidence.setSource("에세이 > 에세이1");
            evidence.setQuote("지원서에 적은 글의 한 부분");
            com.interview.agent.dto.NewGradAgentDtos.Report report = new com.interview.agent.dto.NewGradAgentDtos.Report();
            report.setInterviewType(kind);
            report.setUsedJd("JOB".equals(kind));
            com.interview.agent.dto.NewGradAgentDtos.KeyCareer career = new com.interview.agent.dto.NewGradAgentDtos.KeyCareer();
            career.setTitle(job + " 지원 · " + kind + " 면접에서 볼 이력");
            career.setSummary("지원서에 적은 학력 · 경력 · 활동 가운데 이 면접과 관계있는 것을 모았다.");
            career.getEvidence().add(evidence);
            report.getKeyCareers().add(career);
            List<com.interview.agent.dto.AgentLookupDtos.QuestionTypeRule> rules = new ArrayList<com.interview.agent.dto.AgentLookupDtos.QuestionTypeRule>(
                    questionPrep.lookupRules(com.interview.agentconfig.dto.Track.NEW_GRAD, type, kind));
            Collections.sort(rules, new java.util.Comparator<com.interview.agent.dto.AgentLookupDtos.QuestionTypeRule>() {
                @Override
                public int compare(com.interview.agent.dto.AgentLookupDtos.QuestionTypeRule x, com.interview.agent.dto.AgentLookupDtos.QuestionTypeRule y) {
                    return Integer.compare(x.getPriority(), y.getPriority());
                }
            });
            for (com.interview.agent.dto.AgentLookupDtos.QuestionTypeRule rule : rules) {
                com.interview.agent.dto.NewGradAgentDtos.VerificationItem item = new com.interview.agent.dto.NewGradAgentDtos.VerificationItem();
                item.setQuestionTypeCode(rule.getCode());
                item.setIssue(rule.getName() + "에서 본인이 한 범위");
                item.setReason(rule.getName() + "와 관계있는 경험에서 본인이 직접 맡은 일과 그 결과를 확인한다.");
                item.setPriority(Integer.valueOf(rule.getPriority()));
                item.getEvidence().add(evidence);
                report.getVerificationItems().add(item);
            }
            response.getReports().add(report);
        }
        if (response.getReports().isEmpty()) {
            throw new AgentException("NO_INTERVIEW_TYPE", "이 유형에 쓰는 면접 종류가 없습니다.", null);
        }
        return response;
    }

    /**
     * 경력 사전 리포트(API 명세 18.5): 그 면접 종류의 핵심 이력 하나와, 질문 유형마다 검증해야 할 내용 하나(순위가 높은 것부터).
     * 진짜 Agent 처럼 지원자 조회를 읽는다. 진짜와 다른 점: 질문 유형이 하나도 없어도 에이전트가 있으면 리포트를 준다.
     */
    @Override
    public com.interview.agent.dto.NewGradAgentDtos.Report experiencedPreReport(
            com.interview.agent.dto.NewGradAgentDtos.PreQuestionsRequest request) {
        record(request);
        experiencedLookup.applicant(request.getApplicantId());
        String job = experiencedLookup.jobDescription(request.getApplicantId()).getTitle();
        failOrHold(job);
        com.interview.agentconfig.dto.Track track = com.interview.agentconfig.dto.Track.EXPERIENCED;
        String type = com.interview.experienced.common.service.ExpTypes.fromAgent(request.getDetailType());
        String kind = com.interview.agentconfig.dto.InterviewType.valueOf(request.getInterviewType()).code(track);
        if (questionPrep.lookupSetting(track, type, kind) == null) {
            throw new AgentException("NO_INTERVIEW_TYPE", "이 유형에 쓰는 면접 종류가 없습니다.", null);
        }
        com.interview.agent.dto.NewGradAgentDtos.Evidence evidence = new com.interview.agent.dto.NewGradAgentDtos.Evidence();
        evidence.setSource("근무경력 > 담당업무");
        evidence.setQuote("지원서에 적은 글의 한 부분");
        com.interview.agent.dto.NewGradAgentDtos.Report report = new com.interview.agent.dto.NewGradAgentDtos.Report();
        report.setInterviewType(request.getInterviewType());
        report.setUsedJd("JOB".equals(request.getInterviewType()));
        com.interview.agent.dto.NewGradAgentDtos.KeyCareer career = new com.interview.agent.dto.NewGradAgentDtos.KeyCareer();
        career.setTitle(job + " 지원 · " + request.getInterviewType() + " 면접에서 볼 이력");
        career.setSummary("지원서에 적은 학력 · 경력 · 활동 가운데 이 면접과 관계있는 것을 모았다.");
        career.getEvidence().add(evidence);
        report.getKeyCareers().add(career);
        List<com.interview.agent.dto.AgentLookupDtos.QuestionTypeRule> rules = new ArrayList<com.interview.agent.dto.AgentLookupDtos.QuestionTypeRule>(
                questionPrep.lookupRules(track, type, kind));
        Collections.sort(rules, new java.util.Comparator<com.interview.agent.dto.AgentLookupDtos.QuestionTypeRule>() {
            @Override
            public int compare(com.interview.agent.dto.AgentLookupDtos.QuestionTypeRule x, com.interview.agent.dto.AgentLookupDtos.QuestionTypeRule y) {
                return Integer.compare(x.getPriority(), y.getPriority());
            }
        });
        for (com.interview.agent.dto.AgentLookupDtos.QuestionTypeRule rule : rules) {
            com.interview.agent.dto.NewGradAgentDtos.VerificationItem item = new com.interview.agent.dto.NewGradAgentDtos.VerificationItem();
            item.setQuestionTypeCode(rule.getCode());
            item.setIssue(rule.getName() + "에서 본인이 한 범위");
            item.setReason(rule.getName() + "와 관계있는 경험에서 본인이 직접 맡은 일과 그 결과를 확인한다.");
            item.setPriority(Integer.valueOf(rule.getPriority()));
            item.getEvidence().add(evidence);
            report.getVerificationItems().add(item);
        }
        return report;
    }

    @Override
    public AgentDtos.EvaluationResponse evaluate(AgentDtos.EvaluationRequest request) {
        record(request);
        List<Integer> candidateSeqs = new ArrayList<Integer>();
        for (AgentDtos.TranscriptLine line : request.getTranscript()) {
            if ("CANDIDATE".equals(line.getSpeaker()) && candidateSeqs.size() < 2) {
                candidateSeqs.add(line.getSeq());
            }
        }
        AgentDtos.EvaluationResponse response = new AgentDtos.EvaluationResponse();
        int index = 0;
        for (AgentDtos.CriterionItem c : request.getCriteria()) {
            int score = Math.max(1, Math.min(c.getMaxScore(), c.getMaxScore() - 1 - (index++ % 2)));
            response.getScores().add(new AgentDtos.ScoreItem(c.getCode(), score,
                    c.getName() + " 항목은 답변 " + candidateSeqs + " 을 근거로 판단했습니다. (참고용 가짜 평가)",
                    new ArrayList<Integer>(candidateSeqs)));
        }
        response.setOverallComment("전사 " + request.getTranscript().size() + "개 발화를 바탕으로 한 참고 평가입니다. (가짜 모델)");
        response.setModel(MODEL);
        return response;
    }

    @Override
    public AgentDtos.ReportResponse createReport(AgentDtos.ReportRequest request) {
        record(request);
        boolean detailed = request.getDetail() == ReportDetail.DETAILED;
        ObjectNode content = Json.object();
        content.put("headline", request.getJobTitle() + " 총평 (" + request.getBasis() + ")");
        content.put("overallComment", "전사 " + request.getTranscript().size() + "개 발화 기준입니다. 질문 의도에 맞게 답했고, "
                + "경험을 구체적인 수치로 설명했습니다. 일부 답변은 본인 기여 범위가 불분명했습니다. (가짜 모델)");
        content.putArray("strengths").add("경험을 구체적으로 설명함").add("질문 의도를 정확히 파악함");
        content.putArray("concerns").add("본인 기여 범위가 불분명한 답변이 있음");
        // 주요 문답 · 이력 검증 · 위험은 2026-12-25 부터 만들지 않는다(빈 배열. API 명세 4.3)
        content.putArray("qaHighlights");
        ArrayNode competencies = content.putArray("competencies");
        content.putArray("careerChecks");
        ArrayNode nextRoundChecks = content.putArray("nextRoundChecks");
        content.putArray("risks");
        if (detailed) {
            // 리포트 항목마다 하나씩 같은 차례로, 리포트 작성에서 켠 칸만 채운다(Agent 와 같은 규칙)
            com.interview.agentconfig.dto.AgentConfigDtos.ReportDefaultDto setting = request.getReportSetting();
            if (setting != null) {
                String said = null;
                for (AgentDtos.TranscriptLine line : request.getTranscript()) {
                    if (said == null && "CANDIDATE".equals(line.getSpeaker())) {
                        said = line.getText();
                    }
                }
                for (com.interview.agentconfig.dto.AgentConfigDtos.ReportItemDto item : setting.getItems()) {
                    ObjectNode comp = competencies.addObject();
                    comp.put("itemId", item.getId());
                    comp.put("name", item.getName());
                    comp.put("description", item.getDescription());
                    comp.put("assessment", setting.getInclude().isGood() ? item.getName() + ": 경험을 사례로 설명했습니다." : "");
                    comp.put("weakness", setting.getInclude().isBad() ? "본인이 맡은 범위는 더 확인이 필요합니다." : "");
                    comp.put("undetermined", setting.getInclude().isUnknown() && said == null ? "면접에서 이 항목을 판단할 답변이 없었습니다." : "");
                    ArrayNode evidence = comp.putArray("evidence");
                    if (setting.getInclude().isQuote() && said != null) {
                        evidence.add(said);
                    }
                }
            }
            nextRoundChecks.add("협업 방식과 갈등 해결 사례");
            for (AgentDtos.PreviousRound prev : request.getPreviousRounds()) {
                nextRoundChecks.add("이전 차수(" + prev.getType() + ")에서 남은 확인 사항 재검토");
            }
        }
        content.set("checkResults", detailed ? checkResults(request) : Json.array());
        AgentDtos.ReportResponse response = new AgentDtos.ReportResponse();
        response.setContent(content);
        response.setModel(MODEL);
        return response;
    }

    /** 확인할 점마다 하나: 지원자의 말이 있으면 확인됨 · 일부 확인 · 확인 안 됨을 차례로, 없으면 모두 확인 안 됨. */
    private static ArrayNode checkResults(AgentDtos.ReportRequest request) {
        AgentDtos.TranscriptLine answer = null;
        for (AgentDtos.TranscriptLine line : request.getTranscript()) {
            if ("CANDIDATE".equals(line.getSpeaker())) {
                answer = line;
            }
        }
        ArrayNode out = Json.array();
        for (AgentDtos.CheckPointPart point : request.getCheckPoints()) {
            int turn = answer == null ? 2 : out.size() % 3;
            ObjectNode o = out.addObject();
            o.put("questionTypeName", point.getQuestionTypeName());
            o.put("title", point.getTitle());
            o.put("status", turn == 0 ? "CONFIRMED" : turn == 1 ? "PARTIAL" : "NOT_CONFIRMED");
            o.put("finding", turn == 0 ? "맡은 범위를 사례로 설명했습니다. (가짜 모델)"
                    : turn == 1 ? "일부만 답했고 근거는 설명하지 않았습니다. (가짜 모델)" : "면접에서 이 점을 확인할 답변이 없었습니다.");
            o.put("quote", turn == 2 ? "" : cut(answer.getText(), 80));
            ArrayNode seqs = o.putArray("seqs");
            if (turn != 2) {
                seqs.add(answer.getSeq());
            }
        }
        return out;
    }

    @Override
    public AgentDtos.FinalizeResponse finalizeRoom(String roomId, boolean postStt) {
        finalizedRooms.add(roomId);
        return new AgentDtos.FinalizeResponse(true, postStt, "MEMORY_ONLY");
    }

    private volatile AgentDtos.StatsResponse fakeStats;
    private volatile boolean statsDown;

    /** 테스트용: stats() 가 돌려줄 값을 정한다. null 이면 기본값(방 없음). */
    public void setFakeStats(AgentDtos.StatsResponse stats) {
        this.fakeStats = stats;
    }

    /** 테스트용: true 면 stats() 가 Agent 가 죽은 것처럼 실패한다. */
    public void setStatsDown(boolean statsDown) {
        this.statsDown = statsDown;
    }

    @Override
    public AgentDtos.StatsResponse stats() {
        if (statsDown) {
            throw new AgentException(AgentException.AGENT_UNAVAILABLE, "Agent 통계를 읽을 수 없습니다. (가짜 장애)", null);
        }
        AgentDtos.StatsResponse stats = fakeStats;
        if (stats != null) {
            return stats;
        }
        AgentDtos.StatsResponse empty = new AgentDtos.StatsResponse();
        empty.setInstanceId("fake-agent");
        return empty;
    }

    /** 꼬리 질문 테스트가 돌려주는 글(정해 둔 글이다. 실제 Agent 는 답변을 읽고 만든다). 프런트엔드 모의 데이터의 followUpSamples 와 같다. */
    private static final String[] FOLLOW_UP_SAMPLES = { "그 일에서 본인이 직접 맡은 부분은 무엇이었나요?", "결과를 숫자로 말한다면 어느 정도였나요?",
            "그 방법을 고른 이유와, 함께 검토한 다른 방법은 무엇이었나요?" };

    @Override
    public FollowUpTestDtos.Response followUpTest(FollowUpTestDtos.Request request) {
        record(request);
        FollowUpTestDtos.Response response = new FollowUpTestDtos.Response();
        for (int i = 0; i < FOLLOW_UP_SAMPLES.length && i < request.getCount(); i++) {
            response.getItems().add(FOLLOW_UP_SAMPLES[i]);
        }
        return response;
    }

    private static String cut(String s, int max) {
        if (s == null) {
            return "";
        }
        return s.length() <= max ? s : s.substring(0, max) + "…";
    }
}
