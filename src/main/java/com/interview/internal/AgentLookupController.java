package com.interview.internal;

import java.util.ArrayList;
import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.interview.agent.dto.AgentLookupDtos;
import com.interview.agentconfig.dto.Track;
import com.interview.agentconfig.service.QuestionPrepService;
import com.interview.common.ApiException;
import com.interview.newgrad.generation.service.NewGradAgentLookup;
import com.interview.persona.entity.Persona;
import com.interview.persona.service.PersonaParts;
import com.interview.persona.service.PersonaService;

import lombok.RequiredArgsConstructor;

/**
 * Agent 가 사전 리포트 · 질문을 만드는 동안 읽는 조회(API 명세 18.3). 인증은 {@link InternalKeyFilter}.
 * 자료는 주인 기능의 service 가 만들고 여기서는 받아서 넘기기만 한다. 지금은 신입만 받는다(경력은 신입을 다 옮긴 뒤).
 */
@RestController
@RequestMapping("/internal/v1")
@RequiredArgsConstructor
public class AgentLookupController {

    private final NewGradAgentLookup newGrad;
    private final QuestionPrepService questionPrep;
    private final PersonaService personas;

    @GetMapping("/applicants/{applicantId}")
    public AgentLookupDtos.Applicant applicant(@PathVariable String applicantId, @RequestParam String applicantType) {
        requireNewGrad(applicantType);
        return newGrad.applicant(applicantId);
    }

    /** 그 면접 종류의 에이전트가 쓰는 질문 유형. 에이전트가 없거나 꺼져 있으면 빈 배열(Agent 는 그 면접 종류를 만들지 않는다). */
    @GetMapping("/question-type-rules")
    public List<AgentLookupDtos.QuestionTypeRule> questionTypeRules(@RequestParam String applicantType, @RequestParam String detailType,
            @RequestParam String interviewType) {
        requireNewGrad(applicantType);
        return questionPrep.lookupRules(Track.NEW_GRAD, ourType(detailType), interviewType);
    }

    @GetMapping("/jobs/{jobId}/jd")
    public AgentLookupDtos.JobDescription jobDescription(@PathVariable String jobId) {
        return newGrad.jobDescription(jobId);
    }

    @GetMapping("/generation-settings")
    public AgentLookupDtos.GenerationSetting generationSetting(@RequestParam String applicantType, @RequestParam String detailType,
            @RequestParam String interviewType) {
        requireNewGrad(applicantType);
        AgentLookupDtos.GenerationSetting setting = questionPrep.lookupSetting(Track.NEW_GRAD, ourType(detailType), interviewType);
        if (setting == null) {
            throw ApiException.notFound("AGENT_NOT_FOUND", "그 유형 · 면접 종류의 에이전트가 없거나 사용하지 않습니다.");
        }
        return setting;
    }

    /** 사용 중인 페르소나, 화면의 순서대로. Agent 는 이 순서로 페르소나별 판을 만든다. */
    @GetMapping("/personas")
    public List<AgentLookupDtos.Persona> personas() {
        List<AgentLookupDtos.Persona> out = new ArrayList<AgentLookupDtos.Persona>();
        for (Persona p : personas.list()) {
            if (p.isEnabled()) {
                out.add(PersonaParts.lookup(p));
            }
        }
        return out;
    }

    private static void requireNewGrad(String applicantType) {
        if (!"NEW_GRAD".equals(applicantType)) {
            throw ApiException.validation("applicantType 은 아직 NEW_GRAD 만 받습니다.");
        }
    }

    /** Agent 쪽 유형 코드 → 우리 코드. 공채만 다르다(API 명세 18.1). */
    private static String ourType(String detailType) {
        return "OPEN_RECRUIT".equals(detailType) ? "OPEN" : detailType;
    }
}
