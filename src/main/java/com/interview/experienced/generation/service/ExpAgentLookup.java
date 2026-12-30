package com.interview.experienced.generation.service;

import static com.interview.experienced.common.service.ExpStore.s;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.agent.dto.AgentDtos;
import com.interview.agent.dto.AgentLookupDtos;
import com.interview.agent.dto.NewGradAgentDtos;
import com.interview.agentconfig.dto.AgentConfigDtos;
import com.interview.agentconfig.dto.InterviewType;
import com.interview.agentconfig.service.AgentConfigService;
import com.interview.agentconfig.service.BlindFilter;
import com.interview.common.ApiException;
import com.interview.common.json.Json;
import com.interview.experienced.applicant.repository.ExpApplicantRepository;
import com.interview.experienced.common.service.ExpStore;
import com.interview.experienced.generation.dto.ExpCheckPoint;
import com.interview.experienced.generation.entity.ExpJobDescription;
import com.interview.experienced.generation.entity.ExpKindReport;
import com.interview.experienced.generation.repository.ExpKindReportRepository;

import lombok.RequiredArgsConstructor;

/**
 * Agent 가 경력 사전 리포트 · 질문을 만드는 동안 읽어 가는 지원자 자료와 JD(API 명세 18.5 의 조회).
 * 지원자 pk 는 지원자 번호 그대로다. 지원자 자료는 지금까지 Agent 에 보내던 프로필과 같은 것이다
 * (이름 · 지원자 번호 · 학교명 · 병역은 없고, 첨부파일에서 뽑은 글은 「첨부파일」에 가린 채 들어 있다).
 */
@Service
@RequiredArgsConstructor
public class ExpAgentLookup {

    private final ExpStore store;
    private final ExpApplicantRepository applicants;
    private final ExpJobDescriptions jobDescriptions;
    private final ExpPreviousInterviews previousInterviews;
    private final ExpKindReportRepository kindReports;
    private final AgentConfigService agentConfigService;
    private final BlindFilter blindFilter;

    /** 프로필에 싣는 앞 면접 결과의 항목 이름. */
    static final String PREVIOUS = "앞선 기술면접 결과";

    /** 그 값이 경력 지원자 번호인가. JD 조회의 주소에는 신입 · 경력 구분이 없어 이것으로 가린다. */
    public boolean has(String applicantId) {
        return applicantId != null && applicants.existsById(applicantId);
    }

    @Transactional(readOnly = true)
    public AgentLookupDtos.Applicant applicant(String applicantId) {
        ExpStore.Snapshot data = store.one(applicantId);
        ObjectNode row = row(data, applicantId);
        // 경력의 job_id 도 지원자 pk 와 같다: JD 를 지원자의 코드 넷으로 찾기 때문이다
        return new AgentLookupDtos.Applicant(applicantId, applicantId, blindFilter.filter(ExpCandidates.profile(data, row, previous(applicantId))),
                Collections.emptyList());
    }

    /**
     * HR면접이 보는 기술면접의 결과(2026-12-21 사용자 결정. 2026-12-24 새 Agent 로 옮기며 프로필의 한 항목으로 싣는다: 새 Agent 의 요청에는 자리가 없다).
     * 끝난 기술면접의 AI 리포트가 없거나 설정(`app.experienced.hr-after-job`)을 껐으면 싣지 않는다.
     * shortcut: 조회에는 면접 종류가 없어 기술면접 것을 만들 때도 실린다. 결과가 생기는 것은 기술면접이 끝난 뒤(질문이 잠긴 뒤)라 지금은 쓰이지 않는다.
     * 끝난 기술면접의 것을 다시 만들게 되면 Agent 의 조회에 면접 종류를 더한다.
     */
    private Map<String, Object> previous(String applicantId) {
        List<AgentDtos.PreviousInterviewPart> parts = previousInterviews.partsFor(applicantId, InterviewType.HR);
        if (parts == null) {
            return Collections.emptyMap();
        }
        AgentDtos.PreviousInterviewPart p = parts.get(0);
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("면접", p.getInterviewTypeName());
        out.put("한 줄 평", p.getHeadline());
        out.put("종합 의견", p.getOverallComment());
        out.put("강점", p.getStrengths());
        out.put("우려", p.getConcerns());
        out.put("다음 면접에서 확인할 것", p.getNextRoundChecks());
        List<Map<String, Object>> results = new ArrayList<Map<String, Object>>();
        for (AgentDtos.PreviousCheckResult r : p.getCheckResults()) {
            Map<String, Object> one = new LinkedHashMap<String, Object>();
            one.put("확인할 점", r.getTitle());
            one.put("결과", ExpPreviousInterviews.statusName(r.getStatus()));
            one.put("내용", r.getFinding());
            one.values().removeIf(ExpAgentLookup::blank);
            results.add(one);
        }
        out.put("확인 결과", results);
        out.values().removeIf(ExpAgentLookup::blank); // 새 리포트에는 한 줄 평 · 종합 의견이 없다: 빈 칸은 싣지 않는다
        return Collections.<String, Object>singletonMap(PREVIOUS, out);
    }

    /** 지원자의 코드 넷이 모두 같은 JD(가장 늦게 고친 것). 없으면 지원부서 이름만 준다: JD 가 없어도 기술면접 질문을 만들 수 있어야 한다. */
    @Transactional(readOnly = true)
    public AgentLookupDtos.JobDescription jobDescription(String jobId) {
        ObjectNode row = row(store.one(jobId), jobId);
        ExpJobDescription jd = jobDescriptions.find(jobId);
        if (jd == null) {
            return new AgentLookupDtos.JobDescription(jobId, s(row, "apply_dept_name"), "", "", "", "", "");
        }
        return new AgentLookupDtos.JobDescription(jobId, ExpJobDescriptions.title(jd), text(jd.getResponsibilities()),
                text(jd.getNeededCompetency()), text(jd.getPreferredCompetency()), "", "");
    }

    /**
     * 면접 방 · 면접 뒤 리포트가 읽는, 저장해 둔 사전 리포트(API 명세 18.6): 그 지원자의 그 면접 종류의 지금 쓰는 것.
     * 없거나 아직 만들지 않았으면 두 목록이 비어 있다: 사전 리포트가 없어도 면접은 할 수 있어야 한다.
     */
    @Transactional(readOnly = true)
    public AgentLookupDtos.PreReport preReport(String applicantId, String kindCode) {
        List<NewGradAgentDtos.KeyCareer> careers = new ArrayList<NewGradAgentDtos.KeyCareer>();
        List<NewGradAgentDtos.VerificationItem> items = new ArrayList<NewGradAgentDtos.VerificationItem>();
        ExpKindReport report = currentKindReport(applicantId, kindCode);
        if (report != null) {
            for (JsonNode c : report.getCareerSummary() == null ? Json.array() : report.getCareerSummary()) {
                NewGradAgentDtos.KeyCareer career = new NewGradAgentDtos.KeyCareer();
                career.setTitle(c.path("title").asText(""));
                career.setSummary(c.path("summary").asText(""));
                career.setEvidence(evidence(c));
                careers.add(career);
            }
            Map<String, JsonNode> raw = new LinkedHashMap<String, JsonNode>();
            for (JsonNode c : report.getCheckPoints() == null ? Json.array() : report.getCheckPoints()) {
                raw.put(c.path("issue").asText(""), c);
            }
            for (ExpCheckPoint c : ExpCheckPoint.of(report)) {
                if (c.getTitle() == null) {
                    continue;
                }
                JsonNode saved = raw.containsKey(c.getTitle()) ? raw.get(c.getTitle()) : Json.object();
                NewGradAgentDtos.VerificationItem item = new NewGradAgentDtos.VerificationItem();
                item.setQuestionTypeCode(c.getQuestionTypeId());
                item.setIssue(c.getTitle());
                item.setReason(text(c.getContent()));
                item.setPriority(Integer.valueOf(saved.path("priority").asInt(100)));
                item.setEvidence(evidence(saved));
                items.add(item);
            }
        }
        InterviewType type = InterviewType.of(kindCode);
        return new AgentLookupDtos.PreReport(applicantId, type == null ? kindCode : type.name(), careers, items);
    }

    private ExpKindReport currentKindReport(String applicantId, String kindCode) {
        for (ExpKindReport k : kindReports.findByApplicantNumberInAndDeletedFalse(Collections.singletonList(applicantId))) {
            for (AgentConfigDtos.AgentDto a : k.isCurrent() ? agentConfigService.list() : Collections.<AgentConfigDtos.AgentDto>emptyList()) {
                if (a.getId().equals(k.getAgentId()) && kindCode.equals(a.getInterviewType())) {
                    return k;
                }
            }
        }
        return null;
    }

    private static List<NewGradAgentDtos.Evidence> evidence(JsonNode from) {
        List<NewGradAgentDtos.Evidence> out = new ArrayList<NewGradAgentDtos.Evidence>();
        for (JsonNode e : from.path("evidence")) {
            NewGradAgentDtos.Evidence one = new NewGradAgentDtos.Evidence();
            one.setSource(e.path("source").asText(""));
            one.setQuote(e.path("quote").asText(""));
            out.add(one);
        }
        return out;
    }

    private static boolean blank(Object value) {
        return value == null || "".equals(value) || Collections.emptyList().equals(value);
    }

    private static ObjectNode row(ExpStore.Snapshot data, String applicantId) {
        ObjectNode row = data.applicant(applicantId);
        if (row == null) {
            throw ApiException.notFound("APPLICANT_NOT_FOUND", "지원자를 찾을 수 없습니다.");
        }
        return row;
    }

    private static String text(String value) {
        return value == null ? "" : value;
    }
}
