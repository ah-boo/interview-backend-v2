package com.interview.experienced;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;

import com.fasterxml.jackson.databind.JsonNode;
import com.interview.agent.FakeAgentClient;
import com.interview.agent.dto.AgentDtos;
import com.interview.common.Times;
import com.interview.experienced.applicant.entity.ExpApplicant;
import com.interview.experienced.applicant.repository.ExpApplicantRepository;
import com.interview.experienced.generation.entity.ExpJobDescription;
import com.interview.experienced.generation.entity.ExpKindReport;
import com.interview.experienced.generation.entity.ExpPreInterviewReport;
import com.interview.experienced.generation.entity.ExpQuestionSet;
import com.interview.experienced.generation.repository.ExpJobDescriptionRepository;
import com.interview.experienced.generation.repository.ExpKindReportRepository;
import com.interview.experienced.generation.repository.ExpPreInterviewReportRepository;
import com.interview.experienced.generation.repository.ExpQuestionSetRepository;
import com.interview.support.ApiTestSupport;

/**
 * 경력 JD 를 Agent 요청에 싣는 곳(2026-12-18 사용자 결정): 사전 리포트 · 면접 종류별 리포트(확인할 점) · 질문 만들기.
 * 지원자의 코드 넷이 모두 맞는 JD 가운데 수정일이 늦은 것을 쓰고, 지운 JD 는 쓰지 않는다.
 * 지원자는 다른 테스트가 쓰지 않는 견본 12번이다.
 */
class ExpJobDescriptionRequestTest extends ApiTestSupport {

    private static final String BASE = "/api/v1/experienced";
    private static final String APPLICANT = "EX-2026-0012";

    @Autowired
    private ExpApplicantRepository applicantRepository;
    @Autowired
    private ExpJobDescriptionRepository jdRepository;
    @Autowired
    private ExpPreInterviewReportRepository reportRepository;
    @Autowired
    private ExpKindReportRepository kindRepository;
    @Autowired
    private ExpQuestionSetRepository setRepository;
    @Autowired
    private FakeAgentClient fakeAgent;
    @Autowired
    private com.interview.experienced.generation.service.ExpAgentLookup lookup;

    private boolean busy() {
        List<String> one = Collections.singletonList(APPLICANT);
        for (ExpPreInterviewReport r : reportRepository.findByApplicantNumberInAndDeletedFalse(one)) {
            if (r.isInFlight()) {
                return true;
            }
        }
        for (ExpKindReport k : kindRepository.findByApplicantNumberInAndDeletedFalse(one)) {
            if (k.isInFlight()) {
                return true;
            }
        }
        for (ExpQuestionSet s : setRepository.findByApplicantNumberInAndDeletedFalse(one)) {
            if (s.isInFlight()) {
                return true;
            }
        }
        return false;
    }

    private void awaitIdle(String what) throws Exception {
        await(what, new Callable<Boolean>() {
            @Override
            public Boolean call() throws Exception {
                return !busy();
            }
        });
    }

    private ExpJobDescription jd(ExpApplicant a, String title, LocalDateTime at, boolean deleted) {
        ExpJobDescription j = new ExpJobDescription();
        j.setJobNo("T-" + title);
        j.setDepartmentCode(a.getDepartmentCode());
        j.setDepartmentName("시험 사업부");
        j.setLargeJobCode(a.getLargeJobCode());
        j.setLargeJobName("시험 대직무");
        j.setMiddleJobCode(a.getMiddleJobCode());
        j.setMiddleJobName("시험 중직무");
        j.setSmallJobCode(a.getSmallJobCode());
        j.setSmallJobName(title);
        j.setResponsibilities("□ " + title + " 담당업무");
        j.setNeededCompetency("□ " + title + " 필요역량");
        j.stamp("TEST", at);
        if (deleted) {
            j.remove("TEST", at);
        }
        return jdRepository.save(j);
    }

    private List<AgentDtos.BriefingRequest> briefings() {
        List<AgentDtos.BriefingRequest> out = new ArrayList<AgentDtos.BriefingRequest>();
        for (Object o : fakeAgent.getRecorded()) {
            if (o instanceof AgentDtos.BriefingRequest) {
                out.add((AgentDtos.BriefingRequest) o);
            }
        }
        return out;
    }

    @Test
    void theNewestMatchingJdGoesToTheSummaryAndQuestionsOnly() throws Exception {
        final String admin = login("E1001");
        api(HttpMethod.POST, admin, BASE + "/applicant-sync", null).expect(200);
        await("지원자 12번", new Callable<Boolean>() {
            @Override
            public Boolean call() throws Exception {
                return applicantRepository.findById(APPLICANT).isPresent();
            }
        });
        awaitIdle("처음 만들기");
        ExpApplicant a = applicantRepository.findById(APPLICANT).get();
        assertThat(a.getSmallJobCode()).isNotEmpty();

        LocalDateTime now = Times.now();
        List<ExpJobDescription> made = new ArrayList<ExpJobDescription>();
        made.add(jd(a, "옛 JD 12", now.minusDays(2), false));
        made.add(jd(a, "새 JD 12", now.minusDays(1), false));
        made.add(jd(a, "지운 JD 12", now, true));
        try {
            fakeAgent.clearRecorded();
            api(HttpMethod.POST, admin, BASE + "/applicants/" + APPLICANT + "/pre-interview-report/regenerate", "{}").expect(200);
            awaitIdle("사전 리포트 다시 만들기");
            // 사전 리포트는 새 Agent 가 만든다(2026-12-24): 요청에 JD 를 싣지 않고, Agent 가 이 서버의 조회로 읽어 간다
            assertThat(briefings()).as("옛 경로로는 사전 리포트를 만들지 않는다").isEmpty();
            boolean kind = false;
            for (Object o : fakeAgent.getRecorded()) {
                kind = kind || (o instanceof com.interview.agent.dto.NewGradAgentDtos.PreQuestionsRequest
                        && APPLICANT.equals(((com.interview.agent.dto.NewGradAgentDtos.PreQuestionsRequest) o).getApplicantId()));
            }
            assertThat(kind).as("면접 종류별 리포트를 새 Agent 에 시켰다").isTrue();
            com.interview.agent.dto.AgentLookupDtos.JobDescription read = lookup.jobDescription(APPLICANT);
            assertThat(read.getTitle()).startsWith("새 JD 12 (시험 사업부 · 시험 대직무 · 시험 중직무)");
            assertThat(read.getResponsibilities()).contains("□ 새 JD 12 담당업무").doesNotContain("옛 JD").doesNotContain("지운 JD");

            JsonNode interviews = apiGet(admin, BASE + "/applicants/" + APPLICANT).expect(200).json.get("interviews");
            assertThat(interviews.size()).as("견본 12번은 면접 일정이 있다").isGreaterThan(0);
            {
                fakeAgent.clearRecorded();
                api(HttpMethod.POST, admin, BASE + "/applicants/" + APPLICANT + "/questions/regenerate",
                        "{\"interviewType\":\"" + interviews.get(0).get("interviewType").asText() + "\"}").expect(200);
                awaitIdle("질문 다시 만들기");
                // 질문도 새 Agent 가 만든다(2026-12-24): 요청에 JD 를 싣지 않고, Agent 가 위의 조회로 읽어 간다
                assertThat(briefings()).as("옛 경로로는 질문을 만들지 않는다").isEmpty();
                boolean questions = false;
                for (com.interview.agent.dto.NewGradAgentDtos.PreQuestionsRequest r : fakeAgent.getExperiencedQuestionRequests()) {
                    questions = questions || APPLICANT.equals(r.getApplicantId());
                }
                assertThat(questions).as("질문을 새 Agent 에 시켰다").isTrue();
            }
        } finally {
            jdRepository.deleteAll(made);
        }
    }
}
