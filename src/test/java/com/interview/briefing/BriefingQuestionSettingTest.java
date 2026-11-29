package com.interview.briefing;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;

import com.fasterxml.jackson.databind.JsonNode;
import com.interview.agent.dto.AgentDtos;
import com.interview.agentconfig.InterviewKind;
import com.interview.agentconfig.InterviewKindRepository;
import com.interview.agentconfig.RecruitType;
import com.interview.agentconfig.RecruitTypeRepository;
import com.interview.candidate.Candidate;
import com.interview.candidate.CandidateRepository;
import com.interview.interview.Interview;
import com.interview.interview.InterviewRepository;
import com.interview.support.ApiTestSupport;

/**
 * 에이전트 관리에서 정한 질문 유형과 금지 질문이 사전 리포트 요청(API 명세 4.1 의 questionSetting)에 실려 Agent 로 간다.
 * 전에는 저장만 되고 어디에도 쓰이지 않았다(2026-11-29 검토 19번).
 */
class BriefingQuestionSettingTest extends ApiTestSupport {

    private static final String AGENTS = "/api/v1/agents";

    @Autowired
    private BriefingService briefingService;
    @Autowired
    private InterviewRepository interviewRepository;
    @Autowired
    private CandidateRepository candidateRepository;
    @Autowired
    private RecruitTypeRepository recruitTypeRepository;
    @Autowired
    private InterviewKindRepository kindRepository;

    private String admin;
    private Long kindId;
    private final List<Long> createdTypes = new ArrayList<Long>();

    @AfterEach
    void cleanUp() throws Exception {
        for (Long id : createdTypes) {
            api(HttpMethod.DELETE, admin, AGENTS + "/" + kindId + "/question-types/" + id, null);
        }
        createdTypes.clear();
    }

    @Test
    void enabledQuestionTypesGoToTheAgentInPriorityOrder() throws Exception {
        admin = login("E1001");
        // 지원자의 유형을 알고, 그 유형 · 면접 종류의 에이전트가 있는 면접 하나
        Interview interview = null;
        for (Interview i : interviewRepository.findAll()) {
            Candidate c = candidateRepository.findById(i.getCandidateId()).orElse(null);
            if (c == null || c.getApplicantType() == null) {
                continue;
            }
            RecruitType type = recruitTypeRepository.findByTrackAndCode(i.getTrack(), c.getApplicantType().name()).orElse(null);
            InterviewKind kind = type == null ? null : kindRepository.findByRecruitTypeIdAndCode(type.getId(), i.getType().name()).orElse(null);
            if (kind != null) {
                interview = i;
                kindId = kind.getId();
                break;
            }
        }
        Assumptions.assumeTrue(interview != null, "에이전트가 맞는 면접이 있을 때만 본다");
        String url = AGENTS + "/" + kindId + "/question-types";
        int before = sent(interview.getId()) == null ? 0 : sent(interview.getId()).getTypes().size();

        long first = add(url, "테스트 유형 가", true);
        long off = add(url, "테스트 유형 나(끔)", false);
        long last = add(url, "테스트 유형 다", true);

        AgentDtos.QuestionSettingPart setting = sent(interview.getId());
        assertThat(setting).isNotNull();
        List<String> names = new ArrayList<String>();
        for (AgentDtos.QuestionTypePart t : setting.getTypes()) {
            names.add(t.getName());
        }
        assertThat(names).hasSize(before + 2).contains("테스트 유형 가", "테스트 유형 다").doesNotContain("테스트 유형 나(끔)");
        assertThat(names.indexOf("테스트 유형 가")).isLessThan(names.indexOf("테스트 유형 다"));
        AgentDtos.QuestionTypePart sentType = setting.getTypes().get(names.indexOf("테스트 유형 가"));
        assertThat(sentType.getCriteria()).isEqualTo("결정한 기준을 확인한다.");
        assertThat(sentType.getFallback()).isEqualTo("최근에 내린 결정 하나를 설명해 주세요.");
        assertThat(sentType.getBan()).isEqualTo("연봉을 묻지 않는다");
        assertThat(sentType.getConditionMode()).isEqualTo("OR");
        assertThat(sentType.getConditions()).hasSize(1);
        assertThat(sentType.getConditions().get(0).getFields()).containsExactly("start_on", "end_on");

        // 우선순위를 바꾸면 보내는 순서도 바뀐다
        List<Long> order = new ArrayList<Long>();
        for (JsonNode t : apiGet(admin, url).expect(200).json.get("items")) {
            long id = t.get("id").asLong();
            if (id != first && id != last) {
                order.add(Long.valueOf(id));
            }
        }
        order.add(0, Long.valueOf(last));
        order.add(1, Long.valueOf(first));
        api(HttpMethod.POST, admin, url + "/order", "{\"ids\":" + order + "}").expect(200);
        List<String> reordered = new ArrayList<String>();
        for (AgentDtos.QuestionTypePart t : sent(interview.getId()).getTypes()) {
            reordered.add(t.getName());
        }
        assertThat(reordered.indexOf("테스트 유형 다")).isLessThan(reordered.indexOf("테스트 유형 가"));
        assertThat(off).isPositive();
    }

    /** 질문만 다시 만들 때는 저장된 요약을 실어 보낸다: Agent 가 요약을 새로 만들지 않는다(2026-11-29 검토 23번). */
    @Test
    void questionsOnlyRequestCarriesTheStoredSummary() {
        Long interviewId = null;
        for (Interview i : interviewRepository.findAll()) {
            if (briefingService.summaryOf(i.getId()) != null) {
                interviewId = i.getId();
                break;
            }
        }
        Assumptions.assumeTrue(interviewId != null, "요약이 있는 면접이 있을 때만 본다");
        AgentDtos.BriefingRequest questionsOnly = briefingService.prepare(interviewId, BriefingTarget.QUESTIONS).getRequest();
        assertThat(questionsOnly.getParts()).containsExactly("QUESTIONS");
        assertThat(questionsOnly.getSummary()).isEqualTo(briefingService.summaryOf(interviewId));
        // 요약과 질문을 모두 만들 때, 요약만 만들 때는 싣지 않는다
        assertThat(briefingService.prepare(interviewId, BriefingTarget.ALL).getRequest().getSummary()).isNull();
        assertThat(briefingService.prepare(interviewId, BriefingTarget.SUMMARY).getRequest().getSummary()).isNull();
    }

    private AgentDtos.QuestionSettingPart sent(Long interviewId) {
        return briefingService.buildRequest(interviewId).getQuestionSetting();
    }

    private long add(String url, String name, boolean enabled) throws Exception {
        String body = "{\"name\":\"" + name + "\",\"description\":\"테스트\",\"criteria\":\"결정한 기준을 확인한다.\",\"conditionMode\":\"OR\","
                + "\"conditions\":[{\"source\":\"sample_career\",\"fields\":[\"start_on\",\"end_on\"],\"condition\":\"24개월 미만\"}],"
                + "\"examples\":\"무엇을 기준으로 결정했나요?\",\"fallback\":\"최근에 내린 결정 하나를 설명해 주세요.\",\"ban\":\"연봉을 묻지 않는다\","
                + "\"enabled\":" + enabled + "}";
        long id = api(HttpMethod.POST, admin, url, body).expect(200).json.get("id").asLong();
        createdTypes.add(Long.valueOf(id));
        return id;
    }
}
