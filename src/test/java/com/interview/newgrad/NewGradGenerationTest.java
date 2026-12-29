package com.interview.newgrad;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;

import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.agent.FakeAgentClient;
import com.interview.agentconfig.entity.AuditedRow;
import com.interview.common.Times;
import com.interview.common.json.Json;
import com.interview.newgrad.applicant.service.NewGradApplicantService;
import com.interview.newgrad.common.service.NewGradStore;
import com.interview.newgrad.generation.dto.NewGradCheckPoint;
import com.interview.newgrad.generation.entity.NewGradKindReport;
import com.interview.newgrad.generation.entity.NewGradPreInterviewReport;
import com.interview.newgrad.generation.entity.NewGradQuestionSet;
import com.interview.newgrad.generation.repository.NewGradKindReportRepository;
import com.interview.newgrad.generation.repository.NewGradPreInterviewReportRepository;
import com.interview.newgrad.generation.repository.NewGradQuestionSetRepository;
import com.interview.newgrad.generation.service.NewGradBriefFill;
import com.interview.newgrad.generation.service.NewGradGeneration;
import com.interview.newgrad.season.entity.NewGradRecruitment;
import com.interview.newgrad.season.repository.NewGradRecruitmentRepository;
import com.interview.newgrad.season.service.NewGradSeasons;
import com.interview.support.ApiTestSupport;

/**
 * 신입 사전 리포트 · 질문 만들기(새 표. 2026-12-05): 오류가 나면 같은 줄로 다시 시도하고(최대 3번), 끝내 실패하면 지난 결과를 보여 준다.
 * 지원자 정보를 다시 올려 내용이 바뀌면 "다시 만들 것"이 되고 저녁 자동 생성이 다시 만든다. 기본사항에서 빠진 지원자의 것은 지워진다.
 */
class NewGradGenerationTest extends ApiTestSupport {

    private static final String BASE = "/api/v1/new-grad";

    @Autowired
    private NewGradStore rowStore;
    @Autowired
    private NewGradSeasons rowSeasons;
    @Autowired
    private NewGradGeneration generation;
    @Autowired
    private NewGradApplicantService applicantService;
    @Autowired
    private com.interview.briefing.GenRequestDispatcher dispatcher;
    @Autowired
    private com.interview.briefing.GenRequests requests;
    @Autowired
    private NewGradRecruitmentRepository seasonRepository;
    @Autowired
    private FakeAgentClient fakeAgent;
    @Autowired
    private NewGradBriefFill briefFill;
    @Autowired
    private NewGradQuestionSetRepository setRepository;
    @Autowired
    private NewGradPreInterviewReportRepository reportRepository;
    @Autowired
    private NewGradKindReportRepository kindRepository;
    private Map<String, List<ObjectNode>> rowsBefore;

    @BeforeEach
    void setAside() {
        rowsBefore = NewGradTestRows.setAside(rowStore, rowSeasons);
        // 저녁 자동 생성은 마감하지 않은 모든 시즌을 본다: 다른 테스트가 남긴 시즌의 지원자가 먼저 골라지지 않게 지운다
        for (NewGradRecruitment season : seasonRepository.findByDeletedFalse()) {
            if (!rowSeasons.isDefault(season)) {
                season.remove(AuditedRow.SYSTEM, Times.now());
                seasonRepository.save(season);
            }
        }
    }

    @AfterEach
    void putBack() {
        fakeAgent.failBriefingsOf(null);
        NewGradTestRows.putBack(rowStore, rowSeasons, rowsBefore);
    }

    @Test
    void failuresAreRetriedOnTheSameRowAndThePreviousResultStaysVisible() throws Exception {
        final String admin = login("E1001");
        final String url = BASE + "/applicants/GE-0001";
        uploadTo(admin, BASE + "/applicant-files", "기본사항.xlsx", sheet(new String[] { "applicant_no", "name", "applicant_type", "job_category" },
                new String[][] { { "GE-0001", "실패하나", "OPEN", "실패검증직군" } }), "table", "applicant").expect(200);

        // Agent 가 응답하지 않는다: 사전 리포트가 먼저 다시 시도를 기다리고, 질문 묶음은 그동안 만드는 중으로 기다린다
        fakeAgent.failBriefingsOf("실패검증직군");
        api(HttpMethod.POST, admin, url + "/questions/regenerate", "{}").expect(200);
        await("사전 리포트의 다시 시도 기다림", new Callable<Boolean>() {
            @Override
            public Boolean call() throws Exception {
                return "RETRY".equals(apiGet(admin, url).json.path("briefInfo").path("status").asText());
            }
        });
        JsonNode waiting = apiGet(admin, url).expect(200).json;
        assertThat(waiting.get("briefInfo").get("attempts").asInt()).isEqualTo(1);
        assertThat(waiting.get("briefInfo").get("maxAttempts").asInt()).isEqualTo(3);
        assertThat(waiting.get("briefInfo").get("nextRetryAt").asText()).isNotEmpty();
        assertThat(waiting.get("questionState").asText()).isEqualTo("RUNNING");
        assertThat(job(waiting).get("status").asText()).as("사전 리포트를 기다린다").isEqualTo("RUNNING");

        // 사전 리포트가 3번 모두 실패하면 질문도 만들지 않는다(2026-12-16 사용자 결정. 앞에는 리포트 없이 질문을 만들었다): 질문은 다시 시도 없이 실패로 남는다
        sweepUntil(admin, url, "사전 리포트 실패 뒤 질문도 실패", new Check() {
            @Override
            public boolean ok(JsonNode d) {
                return "FAILED".equals(d.get("briefInfo").get("status").asText()) && "FAILED".equals(job(d).get("status").asText());
            }
        });
        JsonNode blocked = apiGet(admin, url).expect(200).json;
        assertThat(blocked.get("briefInfo").get("attempts").asInt()).isEqualTo(3);
        assertThat(job(blocked).get("reason").asText()).contains("사전 리포트를 만들지 못해");
        assertThat(job(blocked).get("kindSummary").get("status").asText()).as("같은 호출을 기다리던 면접 종류별 리포트도 함께 끝난다").isEqualTo("FAILED");
        assertThat(job(blocked).get("questions").size()).isZero();
        assertThat(job(blocked).get("check").asBoolean()).isTrue();
        assertThat(blocked.get("questionState").asText()).isEqualTo("CHECK");
        assertThat(careerSummaryCalls("GE-0001")).as("사전 리포트가 안 됐으면 학력 · 경력 요약은 부르지 않는다").isZero();

        // Agent 가 돌아온 뒤 다시 만들면 사전 리포트부터 새로 만들고 질문을 만든다
        fakeAgent.failBriefingsOf(null);
        api(HttpMethod.POST, admin, url + "/questions/regenerate", "{}").expect(200);
        sweepUntil(admin, url, "다시 만들어서 만듦", new Check() {
            @Override
            public boolean ok(JsonNode d) {
                return "OK".equals(d.get("questionState").asText());
            }
        });
        JsonNode made = apiGet(admin, url).expect(200).json;
        assertThat(job(made).get("status").asText()).isEqualTo("OK");
        assertThat(job(made).get("questions").size()).isGreaterThan(0);
        assertThat(job(made).get("questions").get(0).get("id").asText()).startsWith("NGI");
        assertThat(made.get("briefInfo").get("status").asText()).isNotEqualTo("FAILED");
        String firstText = job(made).get("questions").get(0).get("text").asText();

        // 다시 만들기가 끝내 실패하면(3번) 실패로 남고, 지난 결과를 그대로 보여 준다
        fakeAgent.failBriefingsOf("실패검증직군");
        api(HttpMethod.POST, admin, url + "/questions/regenerate", "{\"interviewType\":\"JOB\"}").expect(200);
        sweepUntil(admin, url, "끝내 실패", new Check() {
            @Override
            public boolean ok(JsonNode d) {
                return "FAILED".equals(job(d).get("status").asText());
            }
        });
        JsonNode failed = apiGet(admin, url).expect(200).json;
        assertThat(job(failed).get("attempts").asInt()).isEqualTo(3);
        assertThat(job(failed).get("showingPrevious").asBoolean()).isTrue();
        assertThat(job(failed).get("questions").get(0).get("text").asText()).isEqualTo(firstText);
        assertThat(job(failed).get("check").asBoolean()).isTrue();
        assertThat(failed.get("questionState").asText()).isEqualTo("CHECK");
        assertThat(applicantService.pendingCount()).as("실패한 것은 저녁 자동 생성이 다시 만들지 않는다").isZero();

        // 고른 질문만 다시 만드는 동안(partialRunning)에는 면접 종류 없이 다시 만들기가 그 면접 종류를 접수하지 않는다(2026-12-10. 점검 H1)
        fakeAgent.failBriefingsOf(null);
        java.util.concurrent.CountDownLatch hold = new java.util.concurrent.CountDownLatch(1);
        fakeAgent.holdBriefingsOf("실패검증직군", hold);
        try {
            String pick = job(failed).get("questions").get(0).get("id").asText();
            JsonNode accepted = api(HttpMethod.POST, admin, url + "/questions/regenerate",
                    "{\"interviewType\":\"JOB\",\"questionIds\":[\"" + pick + "\"]}").expect(200).json;
            assertThat(job(accepted).get("partialRunning").asBoolean()).isTrue();
            // 지금 쓰는 묶음이 개수 부족(SHORT)이면 확인 필요로 보인다(점검 때 DB 를 바꿔 재현한 것과 같게)
            for (NewGradQuestionSet set : setRepository.findAll()) {
                if ("GE-0001".equals(set.getApplicantNumber()) && set.isCurrent() && !set.isDeleted()) {
                    set.setGenerationResult(NewGradQuestionSet.SHORT);
                    setRepository.save(set);
                }
            }
            ApiTestSupport.Result whole = api(HttpMethod.POST, admin, url + "/questions/regenerate", "{}");
            if (whole.status == 200) {
                assertThat(job(whole.json).get("partialRunning").asBoolean()).as("JOB 은 접수하지 않는다").isTrue();
                assertThat(job(whole.json).get("status").asText()).isNotEqualTo("RUNNING");
            } else {
                assertThat(whole.status).isEqualTo(409);
                assertThat(whole.json.get("code").asText()).isEqualTo("QUESTION_NOTHING");
            }
        } finally {
            hold.countDown();
            fakeAgent.holdBriefingsOf(null, null);
        }
        await("고른 질문 다시 만들기 끝", new Callable<Boolean>() {
            @Override
            public Boolean call() throws Exception {
                return !job(apiGet(admin, url).json).get("partialRunning").asBoolean();
            }
        });
        JsonNode picked = apiGet(admin, url).expect(200).json;
        assertThat(job(picked).get("status").asText()).isIn("OK", "SHORT");
        assertThat(job(picked).get("questions").get(0).get("regenerated").asBoolean()).as("통째 묶음에 덮이지 않았다").isTrue();
    }

    /**
     * 학력 · 경력 요약(2026-12-27 사용자 결정 "지원자마다 한 번". API 명세 18.7): 사전 리포트를 만들 때 Agent 에 시켜 공통 줄의 내용 칸에 넣는다.
     * 못 만들면 사전 리포트째 다시 시도하고, 마지막 시도에서도 못 만들면 요약 없이 끝낸다(사전 리포트 · 질문은 그대로 만든다).
     */
    @Test
    void careerSummaryIsMadeOncePerApplicantAndAFailedOneIsDroppedWithoutRetry() throws Exception {
        final String admin = login("E1001");
        final String url = BASE + "/applicants/GE-0091";
        uploadTo(admin, BASE + "/applicant-files", "기본사항.xlsx", sheet(new String[] { "applicant_no", "name", "applicant_type", "job_category" },
                new String[][] { { "GE-0091", "요약하나", "OPEN", "요약검증직군" } }), "table", "applicant").expect(200);
        api(HttpMethod.POST, admin, url + "/questions/regenerate", "{}").expect(200);
        sweepUntil(admin, url, "만듦", MADE);
        JsonNode brief = apiGet(admin, url).expect(200).json.get("brief");
        assertThat(brief.get("headline").asText()).contains("가짜 AI");
        // 학력 줄을 올리지 않았으므로 AI 가 줄인 줄만 온다
        assertThat(brief.get("careerSummary").size()).isEqualTo(2);
        assertThat(brief.get("careerSummary").get(0).get("label").asText()).isEqualTo("경력");
        assertThat(brief.get("careerSummary").get(1).get("label").asText()).isEqualTo("대내외활동");
        assertThat(careerSummaryCalls("GE-0091")).as("지원자마다 한 번(면접 종류마다가 아니다)").isEqualTo(1);

        fakeAgent.failCareerSummary(true);
        try {
            api(HttpMethod.POST, admin, url + "/pre-interview-report/regenerate", "{}").expect(200);
            // 요약만 실패한다: 사전 리포트는 첫 시도에 끝나고(요약이 다시 시도 횟수를 쓰지 않는다) 요약만 없다
            sweepUntil(admin, url, "요약 없이 끝남", new Check() {
                @Override
                public boolean ok(JsonNode d) {
                    return d.get("brief").get("careerSummary").isNull() && "SUCCEEDED".equals(d.get("briefInfo").get("status").asText());
                }
            });
            JsonNode plain = apiGet(admin, url).expect(200).json;
            assertThat(plain.get("briefInfo").get("attempts").asInt()).isEqualTo(1);
            assertThat(plain.get("brief").get("careerSummary").isNull()).isTrue();
            assertThat(plain.get("brief").get("headline").asText()).doesNotContain("가짜 AI");
            assertThat(job(plain).get("kindSummary").get("status").asText()).isNotEqualTo("FAILED");
        } finally {
            fakeAgent.failCareerSummary(false);
        }
    }

    /** 그 지원자의 학력 · 경력 요약(18.7)을 Agent 에 시킨 횟수. */
    private int careerSummaryCalls(String applicantNo) {
        int count = 0;
        for (Object request : fakeAgent.getRecorded()) {
            if (request instanceof com.interview.agent.dto.NewGradAgentDtos.CareerSummaryRequest
                    && ((com.interview.agent.dto.NewGradAgentDtos.CareerSummaryRequest) request).getApplicantId().endsWith(":" + applicantNo)) {
                count++;
            }
        }
        return count;
    }

    @Test
    void changedApplicantsAreMarkedForRegenerationAndRemovedOnesAreDropped() throws Exception {
        final String admin = login("E1001");
        String[] headers = { "applicant_no", "name", "applicant_type", "job_category", "major_field" };
        uploadTo(admin, BASE + "/applicant-files", "기본사항.xlsx", sheet(headers,
                new String[][] { { "GN-0001", "변경하나", "OPEN", "변경검증직군", "전기전자" }, { "GN-0002", "빠질사람", "OPEN", "변경검증직군", "기계" },
                        { "GN-0003", "그대로", "OPEN", "변경검증직군", "화학" } }),
                "table", "applicant").expect(200);
        for (final String no : new String[] { "GN-0001", "GN-0002", "GN-0003" }) {
            api(HttpMethod.POST, admin, BASE + "/applicants/" + no + "/questions/regenerate", "{}").expect(200);
            await("질문 만들기 " + no, new Callable<Boolean>() {
                @Override
                public Boolean call() throws Exception {
                    return "OK".equals(apiGet(admin, BASE + "/applicants/" + no).json.path("questionState").asText());
                }
            });
        }
        assertThat(applicantService.pendingCount()).isZero();
        String setBefore = job(apiGet(admin, BASE + "/applicants/GN-0001").json).get("questions").get(0).get("id").asText();

        // 다시 올린다: 하나는 내용이 바뀌고, 하나는 빠지고, 하나는 그대로다
        uploadTo(admin, BASE + "/applicant-files", "기본사항.xlsx", sheet(headers,
                new String[][] { { "GN-0001", "변경하나", "OPEN", "변경검증직군", "신소재" }, { "GN-0003", "그대로", "OPEN", "변경검증직군", "화학" } }),
                "table", "applicant").expect(200);
        JsonNode changed = apiGet(admin, BASE + "/applicants/GN-0001").expect(200).json;
        assertThat(job(changed).get("status").asText()).as("질문은 그대로 보인다").isEqualTo("OK");
        assertThat(job(changed).get("needsRegeneration").asBoolean()).isTrue();
        assertThat(job(changed).get("regenerationCause").asText()).isEqualTo("APPLICANT_INFO_CHANGED");
        assertThat(changed.get("briefInfo").get("needsRegeneration").asBoolean()).isTrue();
        JsonNode same = apiGet(admin, BASE + "/applicants/GN-0003").expect(200).json;
        assertThat(job(same).get("needsRegeneration").asBoolean()).isFalse();
        assertThat(same.get("briefInfo").get("needsRegeneration").asBoolean()).isFalse();
        apiGet(admin, BASE + "/applicants/GN-0002").expect(404);

        // 저녁 자동 생성이 다시 만든다(바뀐 지원자 한 명의 면접 종류를 모두)
        int pending = applicantService.pendingCount();
        assertThat(pending).isEqualTo(changed.get("interviews").size());
        for (int i = 0; i < 20 && nightOnce(); i++) {
            await("다시 만들기", new Callable<Boolean>() {
                @Override
                public Boolean call() {
                    return generation.activeCount() == 0;
                }
            });
        }
        assertThat(applicantService.pendingCount()).isZero();
        assertThat(nightOnce()).isFalse();
        JsonNode again = apiGet(admin, BASE + "/applicants/GN-0001").expect(200).json;
        assertThat(job(again).get("status").asText()).isEqualTo("OK");
        assertThat(job(again).get("needsRegeneration").asBoolean()).isFalse();
        assertThat(job(again).get("round").asInt()).as("사람이 다시 만든 횟수는 그대로").isEqualTo(1);
        assertThat(job(again).get("questions").get(0).get("id").asText()).as("새 묶음의 질문").isNotEqualTo(setBefore);
        assertThat(again.get("briefInfo").get("needsRegeneration").asBoolean()).isFalse();
        assertThat(again.get("briefInfo").get("status").asText()).isEqualTo("SUCCEEDED");

        // 빠졌던 지원자가 다시 들어와도 앞의 질문은 되살아나지 않는다
        uploadTo(admin, BASE + "/applicant-files", "기본사항.xlsx", sheet(headers,
                new String[][] { { "GN-0001", "변경하나", "OPEN", "변경검증직군", "신소재" }, { "GN-0002", "빠질사람", "OPEN", "변경검증직군", "기계" },
                        { "GN-0003", "그대로", "OPEN", "변경검증직군", "화학" } }),
                "table", "applicant").expect(200);
        JsonNode back = apiGet(admin, BASE + "/applicants/GN-0002").expect(200).json;
        assertThat(job(back).get("status").asText()).isEqualTo("NONE");
        assertThat(back.get("briefInfo").get("status").asText()).isEqualTo("NONE");
        assertThat(job(apiGet(admin, BASE + "/applicants/GN-0001").json).get("needsRegeneration").asBoolean()).as("같은 내용을 다시 올리면 표시하지 않는다")
                .isFalse();
    }

    /**
     * 한 시즌에 유형이 섞인다(2026-12-21: 유형은 채용차수로 지원자마다 정한다). Agent 로 가는 요청은 모두 지원자의 유형이고
     * (인턴 차수의 지원자는 인턴, 짝이 없는 차수의 지원자는 공채), 면접 종류마다 그 유형의 에이전트로 만든다.
     * 질문 설정은 새 Agent 가 요청의 유형 · 면접 종류로 읽어 간다(2026-12-24. 그 조회는 NewGradAgentLookupTest 가 본다).
     */
    @Test
    void eachApplicantIsGeneratedWithTheTypeOfItsRound() throws Exception {
        final String admin = login("E1001");
        uploadTo(admin, BASE + "/applicant-files", "기본사항.xlsx", sheet(new String[] { "applicant_no", "name", "recruitment_round", "job_category" },
                new String[][] { { "GE-0101", "차수인턴", "6", "차수인턴직군" }, { "GE-0102", "차수모름", "99", "차수모름직군" } }),
                "table", "applicant").expect(200);
        fakeAgent.clearRecorded();
        api(HttpMethod.POST, admin, BASE + "/applicants/GE-0101/questions/regenerate", "{}").expect(200);
        api(HttpMethod.POST, admin, BASE + "/applicants/GE-0102/questions/regenerate", "{}").expect(200);
        sweepUntil(admin, BASE + "/applicants/GE-0101", "인턴 지원자의 사전 리포트 · 질문", MADE);
        sweepUntil(admin, BASE + "/applicants/GE-0102", "공채 지원자의 사전 리포트 · 질문", MADE);

        assertRequests("GE-0101", "INTERN");
        assertRequests("GE-0102", "OPEN_RECRUIT");
        assertAgentsOf(apiGet(admin, BASE + "/applicants/GE-0101").expect(200).json, "INTERN");
        assertAgentsOf(apiGet(admin, BASE + "/applicants/GE-0102").expect(200).json, "OPEN");
        assertThat(apiGet(admin, BASE + "/applicants?q=GE-010&applicantType=INTERN").expect(200).json.get("total").asInt()).isEqualTo(1);
    }

    /**
     * 다시 올려 채용차수가 바뀌어 유형이 달라지면(2026-12-21 사용자 결정) 앞 유형으로 만든 사전 리포트 · 면접 종류별 리포트 · 질문을 지우고
     * 처음 올린 지원자처럼 새 유형으로 다시 만든다. 유형이 그대로인 지원자는 줄이 달라져도 "다시 만들 것"만 켠다.
     */
    @Test
    void aTypeChangedByReuploadDeletesThePreviousResultsAndMakesThemWithTheNewType() throws Exception {
        final String admin = login("E1001");
        final String moved = BASE + "/applicants/GE-0201";
        final String kept = BASE + "/applicants/GE-0202";
        String[] headers = { "applicant_no", "name", "recruitment_round", "job_category" };
        uploadTo(admin, BASE + "/applicant-files", "기본사항.xlsx", sheet(headers,
                new String[][] { { "GE-0201", "유형바뀜", "6", "유형바뀜직군" }, { "GE-0202", "유형그대로", "1", "유형그대로직군" } }),
                "table", "applicant").expect(200);
        api(HttpMethod.POST, admin, moved + "/questions/regenerate", "{}").expect(200);
        api(HttpMethod.POST, admin, kept + "/questions/regenerate", "{}").expect(200);
        sweepUntil(admin, moved, "인턴으로 만듦", MADE);
        sweepUntil(admin, kept, "공채로 만듦", MADE);
        assertAgentsOf(apiGet(admin, moved).expect(200).json, "INTERN");

        String recruitmentId = rowSeasons.findDefault().getId();
        List<String> one = java.util.Collections.singletonList("GE-0201");
        List<String> oldSets = new java.util.ArrayList<String>();
        for (NewGradQuestionSet s : setRepository.findByRecruitmentIdAndApplicantNumberInAndDeletedFalse(recruitmentId, one)) {
            oldSets.add(s.getId());
        }
        assertThat(oldSets).isNotEmpty();
        assertThat(reportRepository.findByRecruitmentIdAndApplicantNumberInAndDeletedFalse(recruitmentId, one)).isNotEmpty();

        // 다시 올린다: GE-0201 은 차수가 6(인턴) → 2(공채), GE-0202 는 유형이 그대로이고 이름만 바뀐다
        uploadTo(admin, BASE + "/applicant-files", "기본사항.xlsx", sheet(headers,
                new String[][] { { "GE-0201", "유형바뀜", "2", "유형바뀜직군" }, { "GE-0202", "유형그대로둘", "1", "유형그대로직군" } }),
                "table", "applicant").expect(200);

        JsonNode reset = apiGet(admin, moved).expect(200).json;
        assertThat(reset.get("briefInfo").get("status").asText()).as("사전 리포트를 지웠다(미생성)").isEqualTo("NONE");
        assertThat(reset.get("briefInfo").get("needsRegeneration").asBoolean()).isFalse();
        for (JsonNode i : reset.get("interviews")) {
            assertThat(i.get("status").asText()).as("질문을 지웠다(미생성)").isEqualTo("NONE");
            assertThat(i.get("questions").size()).isZero();
        }
        assertAgentsOf(reset, "OPEN");
        for (String id : oldSets) {
            assertThat(setRepository.findById(id).get().isDeleted()).as("앞 유형의 질문 묶음은 지움 표시").isTrue();
        }
        assertThat(reportRepository.findByRecruitmentIdAndApplicantNumberInAndDeletedFalse(recruitmentId, one)).isEmpty();
        assertThat(kindRepository.findByRecruitmentIdAndApplicantNumberInAndDeletedFalse(recruitmentId, one)).isEmpty();

        JsonNode same = apiGet(admin, kept).expect(200).json;
        assertThat(job(same).get("status").asText()).as("유형이 그대로면 질문은 그대로 보인다").isNotEqualTo("NONE");
        assertThat(job(same).get("needsRegeneration").asBoolean()).isTrue();
        assertThat(same.get("briefInfo").get("needsRegeneration").asBoolean()).isTrue();

        // 새로 만들면 새 유형(공채)으로 만든다
        fakeAgent.clearRecorded();
        api(HttpMethod.POST, admin, moved + "/questions/regenerate", "{}").expect(200);
        sweepUntil(admin, moved, "공채로 새로 만듦", MADE);
        assertRequests("GE-0201", "OPEN_RECRUIT");
        assertAgentsOf(apiGet(admin, moved).expect(200).json, "OPEN");
    }

    /** 사전 리포트를 만들었고 면접 종류마다 질문 만들기가 끝났다(만드는 중 · 다시 시도 기다림 · 미생성이 아니다). */
    private static final Check MADE = new Check() {
        @Override
        public boolean ok(JsonNode d) {
            if (!"SUCCEEDED".equals(d.get("briefInfo").get("status").asText())) {
                return false;
            }
            for (JsonNode i : d.get("interviews")) {
                String status = i.get("status").asText();
                if ("RUNNING".equals(status) || "RETRY".equals(status) || "NONE".equals(status)) {
                    return false;
                }
            }
            return true;
        }
    };

    /** 그 지원자로 새 Agent 에 간 요청(사전 리포트 · 질문)이 모두 그 유형(Agent 쪽 코드)이고, 질문 요청이 있다. */
    private void assertRequests(String applicantNo, String agentType) {
        int reports = 0;
        int questions = 0;
        for (Object r : fakeAgent.getRecorded()) {
            if (r instanceof com.interview.agent.dto.NewGradAgentDtos.PreReportRequest
                    && ((com.interview.agent.dto.NewGradAgentDtos.PreReportRequest) r).getApplicantId().endsWith(":" + applicantNo)) {
                assertThat(((com.interview.agent.dto.NewGradAgentDtos.PreReportRequest) r).getDetailType()).isEqualTo(agentType);
                reports++;
            }
            if (r instanceof com.interview.agent.dto.NewGradAgentDtos.PreQuestionsRequest
                    && ((com.interview.agent.dto.NewGradAgentDtos.PreQuestionsRequest) r).getApplicantId().endsWith(":" + applicantNo)) {
                assertThat(((com.interview.agent.dto.NewGradAgentDtos.PreQuestionsRequest) r).getDetailType()).isEqualTo(agentType);
                questions++;
            }
        }
        assertThat(reports).as(applicantNo + " 의 사전 리포트 요청").isPositive();
        assertThat(questions).as(applicantNo + " 의 질문 요청").isPositive();
    }

    /** 상세의 면접 종류마다 쓰는 에이전트가 모두 그 유형의 것이다. */
    private static void assertAgentsOf(JsonNode detail, String type) {
        assertThat(detail.get("interviews").size()).isPositive();
        for (JsonNode i : detail.get("interviews")) {
            assertThat(i.get("agent").get("applicantType").asText()).as(i.get("interviewType").asText() + " 의 에이전트 유형").isEqualTo(type);
        }
    }

    /**
     * 만드는 순서(2026-12-14 사용자 결정): 사전 리포트(공통 부분) → 면접 종류별 리포트(질문 유형마다 요약 + 확인할 점) → 질문(확인할 점 하나에서 하나).
     * 상세의 interviews[].kindSummary 와 questions[].checkPoint 로 보인다. 사전 리포트만 다시 만들면 공통 부분과 면접 종류별 리포트를 모두 새로 만든다.
     */
    @Test
    void kindReportsAndCheckPointsAreMadeAndShown() throws Exception {
        final String admin = login("E1001");
        final String url = BASE + "/applicants/GE-0003";
        // 질문 유형이 있어야 요약 · 확인할 점이 생긴다(견본에는 질문 유형이 없다): 공채의 면접 종류마다 둘씩 넣고 끝나면 지운다
        List<String[]> addedTypes = new java.util.ArrayList<String[]>();
        for (JsonNode a : apiGet(admin, "/api/v1/agents").expect(200).json.get("items")) {
            if ("NEW_GRAD".equals(a.path("track").asText()) && "OPEN".equals(a.path("applicantType").asText()) && a.path("enabled").asBoolean()) {
                for (String name : new String[] { "확인점 유형 가", "확인점 유형 나" }) {
                    String id = api(HttpMethod.POST, admin, "/api/v1/agents/" + a.get("id").asText() + "/question-types",
                            "{\"name\":\"" + name + "\",\"description\":\"확인하려는 것\",\"criteria\":\"직접 한 일을 확인한다.\",\"target\":\"ALL\","
                                    + "\"purpose\":\"본인 역할\",\"onlyFill\":" + name.endsWith("가") + ","
                                    + "\"examples\":\"직접 맡은 일을 말씀해 주세요.\"}").expect(200).json.get("id").asText();
                    addedTypes.add(new String[] { a.get("id").asText(), id });
                }
                // 둘을 같은 순위로 묶는다(맨 끝 두 줄). 질문의 "우선순위 n"은 목록 위치가 아니라 이 순위다
                String typesUrl = "/api/v1/agents/" + a.get("id").asText() + "/question-types";
                JsonNode items = apiGet(admin, typesUrl).expect(200).json.get("items");
                StringBuilder ids = new StringBuilder();
                StringBuilder ranks = new StringBuilder();
                for (int k = 0; k < items.size(); k++) {
                    String tid = items.get(k).get("id").asText();
                    int rank = k == items.size() - 1 ? k : k + 1;
                    ids.append(k == 0 ? "" : ",").append('"').append(tid).append('"');
                    ranks.append(k == 0 ? "" : ",").append('"').append(tid).append("\":").append(rank);
                }
                api(HttpMethod.POST, admin, typesUrl + "/order", "{\"ids\":[" + ids + "],\"ranks\":{" + ranks + "}}").expect(200);
            }
        }
        try {
            kindReportsAndCheckPoints(admin, url);
        } finally {
            for (String[] t : addedTypes) {
                api(HttpMethod.DELETE, admin, "/api/v1/agents/" + t[0] + "/question-types/" + t[1], null);
            }
        }
    }

    /** 그 지원자의 사전 리포트를 새 Agent 에 시킨 횟수. */
    private int preReportCalls(String applicantNo) {
        int calls = 0;
        for (Object r : fakeAgent.getRecorded()) {
            if (r instanceof com.interview.agent.dto.NewGradAgentDtos.PreReportRequest
                    && ((com.interview.agent.dto.NewGradAgentDtos.PreReportRequest) r).getApplicantId().endsWith(":" + applicantNo)) {
                assertThat(((com.interview.agent.dto.NewGradAgentDtos.PreReportRequest) r).getDetailType()).as("공채는 Agent 쪽 코드로").isEqualTo("OPEN_RECRUIT");
                calls++;
            }
        }
        return calls;
    }

    private void kindReportsAndCheckPoints(final String admin, final String url) throws Exception {
        uploadTo(admin, BASE + "/applicant-files", "기본사항.xlsx", sheet(new String[] { "applicant_no", "name", "applicant_type", "job_category" },
                new String[][] { { "GE-0003", "확인점", "OPEN", "확인점직군" } }), "table", "applicant").expect(200);
        api(HttpMethod.POST, admin, url + "/questions/regenerate", "{}").expect(200);
        // 질문 유형이 둘이라 확인할 점도 둘이다. 질문은 유형마다 설정한 수(5)만큼 만들어 모두 10개이고 정상(OK)으로 끝난다(2026-12-28)
        sweepUntil(admin, url, "질문을 모두 만듦", new Check() {
            @Override
            public boolean ok(JsonNode d) {
                for (JsonNode i : d.get("interviews")) {
                    if (!"OK".equals(i.get("status").asText())) {
                        return false;
                    }
                }
                return "SUCCEEDED".equals(d.get("briefInfo").get("status").asText());
            }
        });
        JsonNode d = apiGet(admin, url).expect(200).json;
        for (JsonNode i : d.get("interviews")) {
            assertThat(i.get("questions").size()).as("질문 유형(= 확인할 점)마다 설정한 수만큼").isEqualTo(10);
            assertThat(i.get("target").asInt()).as("목표 = 사용 중인 유형 수 × 설정의 질문 수").isEqualTo(10);
            // 2026-12-24 새 Agent 의 리포트(API 명세 10.2 · 18.2): 핵심 이력과, 순위가 높은 것부터 검증해야 할 내용.
            // 같은 순위면 받은 차례다(새 Agent 에는 "모자랄 때만"이 없다)
            JsonNode kind = i.get("kindSummary");
            assertThat(kind.get("status").asText()).as(i.get("interviewType").asText()).isEqualTo("SUCCEEDED");
            assertThat(kind.get("keyCareers").get(0).get("title").asText()).contains(i.get("interviewType").asText());
            assertThat(kind.get("keyCareers").get(0).get("summary").asText()).isNotEmpty();
            assertThat(kind.get("keyCareers").get(0).get("evidence").get(0).get("source").asText()).isNotEmpty();
            assertThat(kind.get("verificationItems").size()).isEqualTo(2);
            JsonNode verification = kind.get("verificationItems").get(0);
            assertThat(verification.get("questionTypeId").asText()).startsWith("QTP");
            assertThat(verification.get("questionTypeName").asText()).isEqualTo("확인점 유형 가");
            assertThat(kind.get("verificationItems").get(1).get("questionTypeName").asText()).isEqualTo("확인점 유형 나");
            assertThat(verification.get("issue").asText()).isNotEmpty();
            assertThat(verification.get("reason").asText()).isNotEmpty();
            assertThat(verification.get("priority").asInt()).isEqualTo(kind.get("verificationItems").get(1).get("priority").asInt());
            assertThat(verification.get("evidence").get(0).get("quote").asText()).isNotEmpty();
            // 앞의 모양(요약 칸 · 학력 경력 요약)은 없다. items 는 앞의 화면이 읽도록 검증해야 할 내용을 옮겨 둔 것이다
            assertThat(kind.get("career").isNull()).isTrue();
            JsonNode item = kind.get("items").get(0);
            assertThat(item.get("questionTypeName").asText()).isEqualTo("확인점 유형 가");
            assertThat(item.get("checkPoint").get("title").asText()).isEqualTo(verification.get("issue").asText());
            // 질문 유형 하나 → 요약 한 칸 + 확인할 점 하나 → 질문 하나: 첫 질문은 첫 칸의 확인할 점에서 만든 것이다
            JsonNode q = i.get("questions").get(0);
            assertThat(q.get("typeName").asText()).isEqualTo(item.get("questionTypeName").asText());
            assertThat(q.get("checkPoint").get("title").asText()).isEqualTo(item.get("checkPoint").get("title").asText());
            assertThat(q.get("checkPoint").get("detail").asText()).isNotEmpty();
            assertThat(q.get("fallback").asBoolean()).isFalse();
            // 새 Agent 의 질문(2026-12-24. API 명세 18.2): 선정 근거와 평가 가이드(한 문단)를 저장해 그대로 보인다.
            // 첫 질문 지수 · 예상 답변 유형은 새 Agent 에 없어 비어 있다
            assertThat(q.get("rationale").asText()).contains("확인점 유형 가");
            assertThat(q.get("guide").size()).isEqualTo(1);
            assertThat(q.get("guide").get(0).asText()).startsWith("좋은 답변은");
            assertThat(q.get("firstScore").isNull()).isTrue();
            assertThat(q.get("answerTypes").size()).isEqualTo(0);
            assertThat(q.get("followUps").size()).as("예상 꼬리질문은 에이전트의 꼬리질문 수만큼").isEqualTo(i.get("maxFollowUps").asInt());
            // 같은 순위로 묶은 두 유형의 질문은 "우선순위"가 같다(목록 위치였다면 하나 차이)
            assertThat(i.get("questions").get(5).get("typeName").asText()).as("여섯째부터 둘째 유형").isEqualTo("확인점 유형 나");
            assertThat(i.get("questions").get(5).get("priority").asInt()).isEqualTo(q.get("priority").asInt());
        }
        // 줄: 사전 리포트는 지원자마다 하나, 면접 종류별 리포트는 면접 종류마다 하나. 질문 묶음은 둘을 가리킨다
        String recruitmentId = seasonRepository.findByDeletedFalse().get(0).getId();
        List<String> one = java.util.Collections.singletonList("GE-0003");
        int reports = 0;
        for (NewGradPreInterviewReport r : reportRepository.findByRecruitmentIdAndApplicantNumberInAndDeletedFalse(recruitmentId, one)) {
            reports += r.isCurrent() ? 1 : 0;
        }
        assertThat(reports).isEqualTo(1);
        java.util.Set<String> kindIds = new java.util.HashSet<String>();
        for (NewGradKindReport k : kindRepository.findByRecruitmentIdAndApplicantNumberInAndDeletedFalse(recruitmentId, one)) {
            if (k.isCurrent()) {
                kindIds.add(k.getId());
                assertThat(k.getId()).startsWith("NGK");
                assertThat(k.getPreInterviewReportId()).isNotNull();
                assertThat(k.getPromptVersion()).isEqualTo(NewGradGeneration.PROMPT_KIND);
                // 핵심 이력과 검증해야 할 내용은 리포트 줄의 JSON 칸 둘에 들어 있다(2026-12-24). 요약 칸은 비어 있다
                assertThat(k.getSummaryItems() == null || k.getSummaryItems().isNull()).isTrue();
                assertThat(k.getCareerSummary().get(0).get("title").asText()).isNotEmpty();
                assertThat(k.getCheckPoints().size()).isGreaterThan(0);
                assertThat(k.getCheckPoints().get(0).get("issue").asText()).isNotEmpty();
                List<NewGradCheckPoint> rows = NewGradCheckPoint.of(k);
                assertThat(rows).isNotEmpty();
                assertThat(rows.get(0).getQuestionTypeId()).startsWith("QTP");
            }
        }
        assertThat(kindIds).hasSize(d.get("interviews").size());
        assertThat(preReportCalls("GE-0003")).as("지원자마다 한 번 불러 면접 종류별 줄에 나눠 넣는다").isEqualTo(1);
        for (NewGradQuestionSet s : setRepository.findByRecruitmentIdAndApplicantNumberInAndDeletedFalse(recruitmentId, one)) {
            if (s.isCurrent()) {
                assertThat(s.getPreInterviewReportId()).isNotNull();
                assertThat(kindIds).contains(s.getKindReportId());
            }
        }

        // 사전 리포트만 다시 만들기: 공통 부분과 면접 종류별 리포트 모두. 끝나면 지금 질문은 "다시 만들기 전에 만든 질문"이다
        JsonNode started = api(HttpMethod.POST, admin, url + "/pre-interview-report/regenerate", "{}").expect(200).json;
        assertThat(started.get("briefInfo").get("status").asText()).isEqualTo("RUNNING");
        assertThat(api(HttpMethod.POST, admin, url + "/pre-interview-report/regenerate", "{}").expect(409).json.get("code").asText())
                .isEqualTo("BRIEF_RUNNING");
        sweepUntil(admin, url, "사전 리포트를 다시 만듦", new Check() {
            @Override
            public boolean ok(JsonNode x) {
                return "SUCCEEDED".equals(x.get("briefInfo").get("status").asText()) && job(x).get("briefChanged").asBoolean();
            }
        });
        int manual = 0;
        for (NewGradKindReport k : kindRepository.findByRecruitmentIdAndApplicantNumberInAndDeletedFalse(recruitmentId, one)) {
            if (k.isCurrent()) {
                assertThat(kindIds).as("새 줄이 지금 쓰는 줄이 된다").doesNotContain(k.getId());
                assertThat(k.getCreationCause()).isEqualTo(NewGradQuestionSet.CAUSE_MANUAL);
                manual++;
            }
        }
        assertThat(manual).isEqualTo(d.get("interviews").size());
        assertThat(preReportCalls("GE-0003")).as("다시 만들 때도 한 번").isEqualTo(2);
        // 질문은 그대로다(앞의 확인할 점을 그대로 가리킨다)
        JsonNode after = apiGet(admin, url).expect(200).json;
        assertThat(job(after).get("questions").get(0).get("id").asText()).isEqualTo(job(d).get("questions").get(0).get("id").asText());
        assertThat(job(after).get("questions").get(0).get("checkPoint").get("title").asText()).isNotEmpty();
    }

    /**
     * 페르소나 묶음(2026-12-15): 기본 질문이 끝나면 페르소나마다 말투만 바꾼 묶음이 생기고, 칩(personaId)으로 본다. 고른 질문만 다시 만들면 나머지는 옮겨 적는다.
     * 2026-12-24: 처음부터 만들 때는 새 Agent 가 기본 질문과 함께 준 판을 바로 넣고(따로 부르지 않는다), 판이 오지 않은 페르소나만 따로 만든다.
     */
    @Test
    void personaSetsRestyleTheBaseAndAreShownByChip() throws Exception {
        final String admin = login("E1001");
        // 앞 테스트(GE-0003)의 질문이 정상(OK)으로 남으면 "다시 만들 것 없음"이 되므로 이 테스트만의 지원자를 쓴다
        final String url = BASE + "/applicants/GE-0005";
        uploadTo(admin, BASE + "/applicant-files", "기본사항.xlsx", sheet(new String[] { "applicant_no", "name", "applicant_type", "job_category" },
                new String[][] { { "GE-0005", "페르소나", "OPEN", "페르소나직군" } }), "table", "applicant").expect(200);
        fakeAgent.clearRecorded();
        api(HttpMethod.POST, admin, url + "/questions/regenerate", "{}").expect(200);
        sweepUntil(admin, url, "기본 질문과 페르소나 질문을 모두 만듦", PERSONAS_READY);
        assertThat(personaOnlyCalls()).as("판은 기본 질문과 함께 온다").isZero();
        JsonNode d = apiGet(admin, url).expect(200).json;
        java.util.List<JsonNode> enabled = new java.util.ArrayList<JsonNode>();
        for (JsonNode p : apiGet(admin, "/api/v1/personas").expect(200).json.get("items")) {
            if (p.path("enabled").asBoolean()) {
                enabled.add(p);
            }
        }
        JsonNode base = job(d);
        assertThat(base.get("personas").size()).isEqualTo(enabled.size());
        assertThat(base.get("personaId").isNull()).isTrue();
        // 기본 질문은 페르소나 없이 만든다(가짜 Agent 는 페르소나가 오면 글 앞에 [이름] 을 붙인다)
        for (JsonNode q : base.get("questions")) {
            assertThat(q.get("text").asText()).doesNotStartWith("[");
            assertThat(q.get("defaultQuestionId").isNull()).isTrue();
        }
        JsonNode persona = enabled.get(1);
        String pid = persona.get("id").asText();
        String mark = "[" + persona.get("name").asText() + "] ";
        JsonNode styled = job(apiGet(admin, url + "?personaId=" + pid).expect(200).json);
        assertThat(styled.get("personaId").asText()).isEqualTo(pid);
        assertThat(styled.get("personaStale").asBoolean()).isFalse();
        assertThat(styled.get("questions").size()).isEqualTo(base.get("questions").size());
        for (int k = 0; k < base.get("questions").size(); k++) {
            JsonNode b = base.get("questions").get(k);
            JsonNode q = styled.get("questions").get(k);
            assertThat(q.get("defaultQuestionId").asText()).as("짝인 기본 질문").isEqualTo(b.get("id").asText());
            assertThat(q.get("id").asText()).isNotEqualTo(b.get("id").asText());
            assertThat(q.get("text").asText()).isEqualTo(mark + b.get("text").asText());
            assertThat(q.get("followUps").size()).isEqualTo(b.get("followUps").size());
            assertThat(q.get("typeName").asText()).isEqualTo(b.get("typeName").asText());
        }
        // 페르소나 질문의 id 로는 고르지 못한다. 없는 페르소나는 404
        api(HttpMethod.POST, admin, url + "/questions/regenerate", "{\"interviewType\":\"JOB\",\"questionIds\":[\""
                + styled.get("questions").get(0).get("id").asText() + "\"]}").expect(409);
        apiGet(admin, url + "?personaId=PSN0000000000000000").expect(404);
        String recruitmentId = seasonRepository.findByDeletedFalse().get(0).getId();
        for (NewGradQuestionSet s : setRepository.findByRecruitmentIdAndApplicantNumberInAndDeletedFalse(recruitmentId,
                java.util.Collections.singletonList("GE-0005"))) {
            if (s.isDefaultSet()) {
                assertThat(s.getPersonaId()).as("기본 묶음은 페르소나 없이").isNull();
            }
            if (s.isCurrent()) {
                assertThat(s.getPromptVersion()).isEqualTo(NewGradGeneration.PROMPT_NEW_QUESTIONS);
            }
        }

        // 고른 질문만 다시 만들기: 새 기본 묶음의 페르소나 묶음은 고른 질문만 말투를 바꾸고 나머지는 앞 페르소나 묶음에서 옮겨 적는다
        String picked = base.get("questions").get(0).get("id").asText();
        // 2026-12-29: 바탕 묶음이 개수 부족이면 다시 만든 묶음도 개수 부족이고 목표 수 · 까닭을 잇는다(앞에는 정상으로 바뀌고 까닭이 사라졌다)
        final String why = "AI가 질문을 다 만들지 못했습니다. [협업 경험 0/5] 자료가 없습니다.";
        markCurrentDefaultSets(recruitmentId, "GE-0005", 5, why);
        fakeAgent.clearRecorded();
        api(HttpMethod.POST, admin, url + "/questions/regenerate", "{\"interviewType\":\"JOB\",\"questionIds\":[\"" + picked + "\"]}").expect(200);
        sweepUntil(admin, url, "고른 질문과 그 페르소나 질문을 다시 만듦", new Check() {
            @Override
            public boolean ok(JsonNode x) {
                return !job(x).get("partialRunning").asBoolean() && !job(x).get("questions").get(0).get("id").asText().equals(picked)
                        && PERSONAS_READY.ok(x);
            }
        });
        JsonNode base2 = job(apiGet(admin, url).expect(200).json);
        assertThat(base2.get("status").asText()).as("바탕이 개수 부족이면 그대로").isEqualTo("SHORT");
        assertThat(base2.get("target").asInt()).as("목표 수는 바탕의 것").isEqualTo(base.get("target").asInt() + 5);
        assertThat(base2.get("reason").asText()).contains(why);
        markCurrentDefaultSets(recruitmentId, "GE-0005", -5, null);
        JsonNode styled2 = job(apiGet(admin, url + "?personaId=" + pid).expect(200).json);
        // 2026-12-24: 고른 질문 하나에 새 Agent 를 한 번 부른다(지금 질문 전체와 대상을 싣는다). 질문 스타일별 판은 함께 와서 따로 만들지 않는다
        int redoCalls = 0;
        for (Object r : fakeAgent.getRecorded()) {
            if (r instanceof com.interview.agent.dto.NewGradAgentDtos.ExistingRequest) {
                com.interview.agent.dto.NewGradAgentDtos.ExistingRequest sent = (com.interview.agent.dto.NewGradAgentDtos.ExistingRequest) r;
                assertThat(sent.getTargetQuestionId()).isEqualTo(picked);
                assertThat(sent.getTargetFollowUpOrder()).isNull();
                assertThat(sent.getQuestions().size()).isEqualTo(base.get("questions").size());
                assertThat(sent.getApplicantId()).endsWith(":GE-0005");
                redoCalls++;
            }
        }
        assertThat(redoCalls).isEqualTo(1);
        assertThat(base2.get("questions").get(0).get("text").asText()).startsWith("다시 만든 질문 ");
        assertThat(base2.get("questions").get(0).get("rationale").asText()).isNotEmpty();
        assertThat(base2.get("questions").get(0).get("typeName").asText()).as("질문 유형은 그대로").isEqualTo(base.get("questions").get(0).get("typeName").asText());
        assertThat(base2.get("questions").get(1).get("text").asText()).isEqualTo(base.get("questions").get(1).get("text").asText());
        assertThat(styled2.get("personaStale").asBoolean()).isFalse();
        assertThat(styled2.get("questions").get(0).get("defaultQuestionId").asText()).isEqualTo(base2.get("questions").get(0).get("id").asText());
        assertThat(styled2.get("questions").get(0).get("text").asText()).isEqualTo(mark + base2.get("questions").get(0).get("text").asText());
        assertThat(styled2.get("questions").get(1).get("text").asText()).as("옮겨 적음").isEqualTo(styled.get("questions").get(1).get("text").asText());
        assertThat(styled2.get("questions").get(1).get("id").asText()).isNotEqualTo(styled.get("questions").get(1).get("id").asText());

        // 새로 켠 페르소나: 저녁 자동 생성이 그 페르소나 묶음만 만든다. 끄면 칩에서 빠진다
        // 사용 중인 페르소나는 다섯까지다(2026-12-15). 다섯이 켜져 있으면 하나(pid 가 아닌 마지막 것)를 잠시 꺼 자리를 낸다
        String off = null;
        if (enabled.size() >= 5) {
            for (JsonNode e : enabled) {
                if (!e.get("id").asText().equals(pid)) {
                    off = e.get("id").asText();
                }
            }
            api(HttpMethod.PATCH, admin, "/api/v1/admin/personas/" + off, "{\"enabled\":false}").expect(200);
        }
        final int addedAt = off == null ? enabled.size() : enabled.size() - 1;
        String added = api(HttpMethod.POST, admin, "/api/v1/admin/personas", "{\"name\":\"새 페르소나\",\"tone\":\"NAVY\",\"description\":\"사례를 끝까지 확인합니다.\",\"interviewStyle\":\"실제 사례를 묻는다.\"}")
                .expect(200).json.get("id").asText();
        try {
            assertThat(job(apiGet(admin, url).expect(200).json).get("personas").get(addedAt).get("state").asText()).isEqualTo("NONE");
            assertThat(applicantService.pendingCount()).isGreaterThan(0);
            // 지원자마다 한 번 접수한다(이미 시작한 페르소나 묶음은 다시 고르지 않는다: 줄이 끝없이 다시 서지 않는다)
            for (int k = 0; k < 60 && nightOnce(); k++) {
                assertThat(k).isLessThan(59);
            }
            sweepUntil(admin, url, "새 페르소나 묶음", PERSONAS_READY);
            JsonNode fresh = job(apiGet(admin, url + "?personaId=" + added).expect(200).json);
            assertThat(fresh.get("questions").get(0).get("text").asText()).startsWith("[새 페르소나] ");
        } finally {
            api(HttpMethod.DELETE, admin, "/api/v1/admin/personas/" + added, null).expect(204);
            if (off != null) {
                api(HttpMethod.PATCH, admin, "/api/v1/admin/personas/" + off, "{\"enabled\":true}").expect(200);
            }
        }
        assertThat(job(apiGet(admin, url).expect(200).json).get("personas").size()).isEqualTo(enabled.size());

        // 판이 오지 않은 페르소나(2026-12-24): 그 페르소나의 묶음만 따로 만든다(한 번). 나머지는 함께 온 판이다
        final String before = job(apiGet(admin, url).expect(200).json).get("questions").get(0).get("id").asText();
        fakeAgent.failPersonaVersionsOf(pid);
        try {
            fakeAgent.clearRecorded();
            api(HttpMethod.POST, admin, url + "/questions/regenerate", "{\"interviewType\":\"JOB\"}").expect(200);
            sweepUntil(admin, url, "판이 오지 않은 페르소나까지 만듦", new Check() {
                @Override
                public boolean ok(JsonNode x) {
                    return !job(x).get("questions").get(0).get("id").asText().equals(before) && PERSONAS_READY.ok(x);
                }
            });
            assertThat(personaOnlyCalls()).isEqualTo(1);
            JsonNode late = job(apiGet(admin, url + "?personaId=" + pid).expect(200).json);
            assertThat(late.get("questions").get(0).get("text").asText()).startsWith(mark);
            assertThat(late.get("questions").get(0).get("rationale").asText()).as("선정 근거는 기본 질문의 것").isNotEmpty();
        } finally {
            fakeAgent.failPersonaVersionsOf(null);
        }
    }

    /** 질문 스타일별 판만 따로 만든 횟수(새 Agent 의 persona_questions). */
    /** 그 지원자의 지금 쓰는 기본 묶음들의 목표 수를 delta 만큼 바꾸고, reason 이 있으면 개수 부족으로 · 없으면 정상으로 적는다(테스트용). */
    private void markCurrentDefaultSets(String recruitmentId, String applicantNo, int delta, String reason) {
        for (NewGradQuestionSet s : setRepository.findByRecruitmentIdAndApplicantNumberInAndDeletedFalse(recruitmentId,
                java.util.Collections.singletonList(applicantNo))) {
            if (s.isCurrent() && s.isDefaultSet()) {
                s.setTargetQuestionCount(Integer.valueOf(s.getTargetQuestionCount().intValue() + delta));
                s.setGenerationResult(reason == null ? NewGradQuestionSet.OK : NewGradQuestionSet.SHORT);
                s.setFailureReason(reason);
                setRepository.save(s);
            }
        }
    }

    private int personaOnlyCalls() {
        int calls = 0;
        for (Object r : fakeAgent.getRecorded()) {
            calls += r instanceof com.interview.agent.dto.NewGradAgentDtos.ExistingRequest
                    && ((com.interview.agent.dto.NewGradAgentDtos.ExistingRequest) r).getTargetQuestionId() == null ? 1 : 0;
        }
        return calls;
    }

    /** 면접 종류마다 기본 질문이 있고 페르소나 칩이 모두 READY 다. */
    private static final Check PERSONAS_READY = new Check() {
        @Override
        public boolean ok(JsonNode x) {
            for (JsonNode i : x.get("interviews")) {
                String status = i.get("status").asText();
                if (i.get("questions").size() == 0 || i.get("personas").size() == 0 || "RUNNING".equals(status) || "RETRY".equals(status)
                        || i.get("partialRunning").asBoolean()) {
                    return false;
                }
                for (JsonNode p : i.get("personas")) {
                    if (!"READY".equals(p.get("state").asText())) {
                        return false;
                    }
                }
            }
            return true;
        }
    };

    /** 지원자 탭의 "사전 리포트가 없는 지원자 모두 만들기"(2026-12-16): 사전 리포트를 만들고 이어서 질문을 만든다. 한 명씩 차례로 접수한다. */
    @Test
    void missingBriefsAreFilledOneApplicantAtATime() throws Exception {
        final String admin = login("E1001");
        uploadTo(admin, BASE + "/applicant-files", "기본사항.xlsx", sheet(new String[] { "applicant_no", "name", "applicant_type", "job_category" },
                new String[][] { { "BF-0001", "채움하나", "OPEN", "채움검증직군" }, { "BF-0002", "채움둘", "OPEN", "채움검증직군" } }), "table", "applicant")
                .expect(200);
        final String seasonId = rowSeasons.resolve(null).getId();
        try {
            JsonNode before = apiGet(admin, BASE + "/applicants?q=BF-&briefState=NOT_READY").expect(200).json;
            assertThat(before.get("total").asInt()).isEqualTo(2);
            assertThat(before.get("briefSummary").get("filling").asBoolean()).isFalse();
            JsonNode accepted = api(HttpMethod.POST, admin, BASE + "/pre-interview-reports/regenerate-missing", null).expect(200).json;
            assertThat(accepted.get("applicants").asInt()).isGreaterThanOrEqualTo(2);
            assertThat(accepted.get("sets").asInt()).isGreaterThanOrEqualTo(4);
            // 바로 한 번 더 눌러도 같은 지원자를 두 번 접수하지 않는다(기다리던 줄은 새 줄로 바뀌고, 이미 만드는 중인 지원자는 대상이 아니다)
            api(HttpMethod.POST, admin, BASE + "/pre-interview-reports/regenerate-missing", null);
            await("두 지원자의 사전 리포트를 접수함", new Callable<Boolean>() {
                @Override
                public Boolean call() throws Exception {
                    return Boolean.valueOf(reportRepository
                            .findByRecruitmentIdAndApplicantNumberInAndDeletedFalse(seasonId, java.util.Arrays.asList("BF-0001", "BF-0002")).size() >= 2);
                }
            });
            java.util.Map<String, Integer> reportsOf = new java.util.HashMap<String, Integer>();
            for (NewGradPreInterviewReport r : reportRepository.findByRecruitmentIdAndApplicantNumberInAndDeletedFalse(seasonId, java.util.Arrays.asList("BF-0001", "BF-0002"))) {
                Integer n = reportsOf.get(r.getApplicantNumber());
                reportsOf.put(r.getApplicantNumber(), Integer.valueOf(n == null ? 1 : n.intValue() + 1));
            }
            assertThat(reportsOf.get("BF-0001")).as("사전 리포트 줄은 지원자마다 하나").isEqualTo(Integer.valueOf(1));
            assertThat(reportsOf.get("BF-0002")).as("사전 리포트 줄은 지원자마다 하나").isEqualTo(Integer.valueOf(1));
            await("사전 리포트와 질문을 차례로 만듦", new Callable<Boolean>() {
                @Override
                public Boolean call() throws Exception {
                    JsonNode list = apiGet(admin, BASE + "/applicants?q=BF-").json;
                    if (list.get("items").size() != 2) {
                        return Boolean.FALSE;
                    }
                    for (JsonNode item : list.get("items")) {
                        if (!"READY".equals(item.get("briefState").asText()) || !"OK".equals(item.get("questionState").asText())) {
                            return Boolean.FALSE;
                        }
                    }
                    return Boolean.TRUE;
                }
            });
            assertThat(apiGet(admin, BASE + "/applicants?q=BF-&briefState=NOT_READY").expect(200).json.get("total").asInt()).isZero();
            // 다 접수하면 "차례로 만드는 중"이 꺼진다
            await("모두 접수함", new Callable<Boolean>() {
                @Override
                public Boolean call() throws Exception {
                    return !apiGet(admin, BASE + "/applicants?q=BF-").json.get("briefSummary").get("filling").asBoolean();
                }
            });
        } finally {
            briefFill.stop(seasonId);
        }
    }

    /**
     * 저녁 자동 생성을 한 번 돌린다(2026-12-29): 만들 지원자를 요청 줄에 세우고(먼 날로. 실제 시계로는 때가 오지 않는다) 그때로 가서 한 줄을 돌린다.
     * 기다리는 지원자 줄이 없으면(만들 것이 없다) false.
     */
    private boolean nightOnce() {
        java.time.LocalDateTime far = java.time.LocalDateTime.of(2099, 1, 1, 21, 0);
        applicantService.feedNight(null, far);
        if (!requests.anyPendingApplicant(com.interview.briefing.GenRequest.NEW_GRAD, rowSeasons.findDefault().getId(),
                com.interview.briefing.GenRequest.CAUSE_NIGHT)) {
            return false;
        }
        dispatcher.runNext(far);
        return true;
    }

    private interface Check {
        boolean ok(JsonNode detail);
    }

    /** 다시 시도할 때가 지난 것처럼 확인을 돌려 가며 기다린다(다시 시도 간격은 5분이다). */
    private void sweepUntil(String admin, String url, String what, Check check) throws Exception {
        for (int i = 0; i < 100; i++) {
            if (check.ok(apiGet(admin, url).expect(200).json)) {
                return;
            }
            if (generation.activeCount() == 0 || i % 5 == 0) {
                generation.sweep(Times.now().plusMinutes(6));
            }
            Thread.sleep(200L);
        }
        throw new AssertionError("시간 안에 끝나지 않음: " + what + " " + apiGet(admin, url).text);
    }

    private static JsonNode job(JsonNode detail) {
        for (JsonNode i : detail.get("interviews")) {
            if ("JOB".equals(i.get("interviewType").asText())) {
                return i;
            }
        }
        throw new AssertionError("기술면접이 없음");
    }

    private static byte[] sheet(String[] headers, String[][] rows) throws Exception {
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("Sheet1");
            Row header = sheet.createRow(0);
            for (int i = 0; i < headers.length; i++) {
                header.createCell(i).setCellValue(headers[i]);
            }
            for (int r = 0; r < rows.length; r++) {
                Row row = sheet.createRow(r + 1);
                for (int i = 0; i < rows[r].length; i++) {
                    row.createCell(i).setCellValue(rows[r][i]);
                }
            }
            wb.write(out);
            return out.toByteArray();
        }
    }
}
