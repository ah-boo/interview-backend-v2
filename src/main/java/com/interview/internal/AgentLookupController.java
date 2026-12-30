package com.interview.internal;

import java.util.ArrayList;
import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.interview.agent.dto.AgentLookupDtos;
import com.interview.agentconfig.dto.InterviewType;
import com.interview.agentconfig.dto.Track;
import com.interview.agentconfig.service.PromptService;
import com.interview.agentconfig.service.FollowUpSettingService;
import com.interview.agentconfig.service.QuestionPrepService;
import com.interview.agentconfig.service.ReportSettingService;
import com.interview.common.ApiException;
import com.interview.experienced.common.service.ExpTypes;
import com.interview.experienced.generation.service.ExpAgentLookup;
import com.interview.newgrad.generation.service.NewGradAgentLookup;
import com.interview.persona.entity.Persona;
import com.interview.persona.service.PersonaParts;
import com.interview.persona.service.PersonaService;

import lombok.RequiredArgsConstructor;

/**
 * Agent 가 읽어 가는 조회(API 명세 18.3. 경력 면접 중 · 면접 뒤는 18.6). 인증은 {@link InternalKeyFilter}.
 * 자료는 주인 기능의 service 가 만들고 여기서는 받아서 넘기기만 한다. 신입과 경력을 받는다(경력은 18.5. 2026-12-24).
 * 경력은 Agent 쪽 유형 · 면접 종류 값을 우리 코드로 바꿔서 찾는다(CORP_CAREER → CAREER, JOB → TECH 등).
 */
@RestController
@RequestMapping("/internal/v1")
@RequiredArgsConstructor
public class AgentLookupController {

    private final NewGradAgentLookup newGrad;
    private final ExpAgentLookup experienced;
    private final QuestionPrepService questionPrep;
    private final FollowUpSettingService followUps;
    private final ReportSettingService reports;
    private final PersonaService personas;
    private final PromptService prompts;

    /** 그 작업의 프롬프트(프롬프트 표). 없으면 빈 배열이고 Agent 는 파일의 프롬프트를 쓴다. */
    @GetMapping("/prompts/{task}")
    public List<AgentLookupDtos.StoredPrompt> prompts(@PathVariable String task) {
        return prompts.lookup(task);
    }

    @GetMapping("/applicants/{applicantId}")
    public AgentLookupDtos.Applicant applicant(@PathVariable String applicantId, @RequestParam String applicantType) {
        return track(applicantType) == Track.EXPERIENCED ? experienced.applicant(applicantId) : newGrad.applicant(applicantId);
    }

    /** 그 면접 종류의 에이전트가 쓰는 질문 유형. 에이전트가 없거나 꺼져 있으면 빈 배열(Agent 는 그 면접 종류를 만들지 않는다). */
    @GetMapping("/question-type-rules")
    public List<AgentLookupDtos.QuestionTypeRule> questionTypeRules(@RequestParam String applicantType, @RequestParam String detailType,
            @RequestParam String interviewType) {
        Track track = track(applicantType);
        return questionPrep.lookupRules(track, ourType(track, detailType), ourKind(track, interviewType));
    }

    @GetMapping("/jobs/{jobId}/jd")
    public AgentLookupDtos.JobDescription jobDescription(@PathVariable String jobId) {
        // 주소에 구분이 없다(새 Agent 가 붙이지 않는다). 경력 지원자 번호이면 경력 JD, 아니면 신입(시즌 ID:접수번호)으로 찾는다
        return experienced.has(jobId) ? experienced.jobDescription(jobId) : newGrad.jobDescription(jobId);
    }

    @GetMapping("/generation-settings")
    public AgentLookupDtos.GenerationSetting generationSetting(@RequestParam String applicantType, @RequestParam String detailType,
            @RequestParam String interviewType) {
        Track track = track(applicantType);
        return found(questionPrep.lookupSetting(track, ourType(track, detailType), ourKind(track, interviewType)));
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

    /** 페르소나 하나(면접 방의 꼬리 질문 말투). */
    @GetMapping("/personas/{personaId}")
    public AgentLookupDtos.Persona persona(@PathVariable String personaId) {
        return PersonaParts.lookup(personas.get(personaId));
    }

    // ---- 경력 면접 중 · 면접 뒤(18.6). 면접 하나를 가리키는 것은 {@link com.interview.experienced.room.controller.ExpInternalRoomController} ----

    @GetMapping("/follow-up-guidelines")
    public AgentLookupDtos.FollowUpGuideline followUpGuideline(@RequestParam String applicantType, @RequestParam String detailType,
            @RequestParam String interviewType) {
        Track track = track(applicantType);
        return found(followUps.lookup(track, ourType(track, detailType), ourKind(track, interviewType)));
    }

    @GetMapping("/report-guidelines")
    public AgentLookupDtos.ReportGuideline reportGuideline(@RequestParam String applicantType, @RequestParam String detailType,
            @RequestParam String interviewType) {
        Track track = track(applicantType);
        return found(reports.lookup(track, ourType(track, detailType), ourKind(track, interviewType)));
    }

    /** 저장해 둔 사전 리포트. 경력만 준다(신입은 면접 방 · 면접 뒤 리포트가 없다). */
    @GetMapping("/applicants/{applicantId}/pre-report")
    public AgentLookupDtos.PreReport preReport(@PathVariable String applicantId, @RequestParam String applicantType,
            @RequestParam String interviewType) {
        Track track = track(applicantType);
        if (track != Track.EXPERIENCED) {
            throw ApiException.validation("저장한 사전 리포트는 경력(EXPERIENCED)만 줍니다.");
        }
        return experienced.preReport(applicantId, ourKind(track, interviewType));
    }

    private static <T> T found(T setting) {
        if (setting == null) {
            throw ApiException.notFound("AGENT_NOT_FOUND", "그 유형 · 면접 종류의 에이전트가 없거나 사용하지 않습니다.");
        }
        return setting;
    }

    private static Track track(String applicantType) {
        if ("NEW_GRAD".equals(applicantType)) {
            return Track.NEW_GRAD;
        }
        if ("EXPERIENCED".equals(applicantType)) {
            return Track.EXPERIENCED;
        }
        throw ApiException.validation("applicantType 은 NEW_GRAD · EXPERIENCED 만 받습니다.");
    }

    /** Agent 쪽 유형 코드 → 우리 코드. 신입은 공채만 다르고(API 명세 18.1), 경력은 넷이 다르다(18.5). */
    private static String ourType(Track track, String detailType) {
        if (track == Track.EXPERIENCED) {
            // 에이전트는 둘뿐이라 넷 가운데 무엇이 와도 그 에이전트 유형으로 찾는다(2026-12-29)
            return ExpTypes.agentType(ExpTypes.fromAgent(detailType));
        }
        return "OPEN_RECRUIT".equals(detailType) ? "OPEN" : detailType;
    }

    /** Agent 쪽 면접 유형 → 우리 면접 종류 코드. 경력만 다르다: JOB → TECH, PERSONALITY → HR(API 명세 1장). */
    private static String ourKind(Track track, String interviewType) {
        InterviewType type = track == Track.EXPERIENCED ? InterviewType.of(interviewType) : null;
        return type == null ? interviewType : type.code(track);
    }
}
