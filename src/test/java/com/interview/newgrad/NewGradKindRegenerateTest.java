package com.interview.newgrad;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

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
import com.interview.agentconfig.entity.AuditedRow;
import com.interview.common.Times;
import com.interview.newgrad.applicant.service.NewGradApplicantService;
import com.interview.newgrad.common.service.NewGradStore;
import com.interview.newgrad.generation.entity.NewGradKindReport;
import com.interview.newgrad.generation.entity.NewGradQuestionSet;
import com.interview.newgrad.generation.entity.NewGradRegenPlan;
import com.interview.newgrad.generation.repository.NewGradKindReportRepository;
import com.interview.newgrad.generation.repository.NewGradPreInterviewReportRepository;
import com.interview.newgrad.generation.repository.NewGradQuestionSetRepository;
import com.interview.newgrad.generation.service.NewGradBriefFill;
import com.interview.newgrad.generation.service.NewGradGeneration;
import com.interview.newgrad.generation.service.NewGradRegenPlanRunner;
import com.interview.newgrad.season.entity.NewGradRecruitment;
import com.interview.newgrad.season.repository.NewGradRecruitmentRepository;
import com.interview.newgrad.season.service.NewGradSeasons;
import com.interview.support.ApiTestSupport;

/**
 * 면접 종류를 골라 한꺼번에 만들기(2026-12-18 사용자 요청. API 명세 10.3): 직무 · 인성을 따로 다시 만든다.
 * - "모두 다시 만들기"에 interviewType 을 주면 그 면접 종류만 접수하고, 그 면접 종류의 리포트를 먼저 다시 만든 뒤 새 리포트로 질문을 만든다.
 * - "사전 리포트가 없는 지원자 모두 만들기"에 interviewType 을 주면 공통 부분은 없을 때만 만들고 그 면접 종류의 리포트 · 질문만 만든다.
 * 어느 쪽이든 다른 면접 종류의 리포트 · 질문은 건드리지 않는다.
 * 기본 시즌의 줄은 다른 테스트와 같이 쓴다. 테스트 앞에서 저장된 줄을 들어 두고 비운 뒤, 끝날 때 되돌린다(NewGradTestRows).
 */
class NewGradKindRegenerateTest extends ApiTestSupport {

    private static final String BASE = "/api/v1/new-grad";

    @Autowired
    private NewGradGeneration generation;
    @Autowired
    private NewGradRecruitmentRepository seasonRepository;
    @Autowired
    private NewGradRegenPlanRunner planRunner;
    @Autowired
    private NewGradApplicantService applicantService;
    @Autowired
    private NewGradBriefFill briefFill;
    @Autowired
    private NewGradQuestionSetRepository setRepository;
    @Autowired
    private NewGradPreInterviewReportRepository reportRepository;
    @Autowired
    private NewGradKindReportRepository kindRepository;
    @Autowired
    private NewGradStore rowStore;
    @Autowired
    private NewGradSeasons rowSeasons;

    private Map<String, List<ObjectNode>> rowsBefore;

    @BeforeEach
    void setAsideStoredFiles() {
        rowsBefore = NewGradTestRows.setAside(rowStore, rowSeasons);
        applicantService.clearRegenPlan(rowSeasons.defaultSeason().getId());
        briefFill.stop(rowSeasons.defaultSeason().getId());
        for (NewGradRecruitment season : seasonRepository.findByDeletedFalse()) {
            if (!rowSeasons.isDefault(season)) {
                season.remove(AuditedRow.SYSTEM, Times.now());
                seasonRepository.save(season);
            }
        }
    }

    @AfterEach
    void putStoredFilesBack() {
        briefFill.stop(rowSeasons.defaultSeason().getId());
        applicantService.clearRegenPlan(rowSeasons.defaultSeason().getId());
        NewGradTestRows.putBack(rowStore, rowSeasons, rowsBefore);
    }

    /** 면접 종류를 골라 "모두 다시 만들기": 그 면접 종류만, 그 면접 종류의 리포트부터 다시 만든다. 예약은 면접 종류를 함께 적는다. */
    @Test
    void regenerateCheckTargetsOneInterviewKindAndRemakesItsReportFirst() throws Exception {
        final String admin = login("E1001");
        String soon = Times.today().plusDays(3).toString();
        uploadTo(admin, BASE + "/schedule-files", "일정.xlsx", sheet(new String[] { "접수번호", "이름", "평가위원조", "평가조", "면접일자" },
                new String[][] { { "KR-0001", "종류하나", "KR1", "1", soon }, { "KR-0002", "종류둘", "KR1", "2", soon } }), "kind", "APPLICANT").expect(200);
        uploadTo(admin, BASE + "/applicant-files", "기본사항.xlsx", sheet(new String[] { "applicant_no", "name", "applicant_type", "job_category" },
                new String[][] { { "KR-0001", "종류하나", "OPEN", "종류검증직군" }, { "KR-0002", "종류둘", "OPEN", "종류검증직군" } }), "table", "applicant")
                        .expect(200);
        final String seasonId = rowSeasons.defaultSeason().getId();
        String plan = BASE + "/questions/regenerate-plan";
        awaitIdle();

        // 목록: 면접 종류마다 다시 만들 지원자 수. 순서는 직무 → 인성
        JsonNode kinds = apiGet(admin, BASE + "/applicants?q=KR-").expect(200).json.get("interviewKinds");
        assertThat(kinds.get(0).get("interviewType").asText()).isEqualTo("JOB");
        assertThat(kinds.get(1).get("interviewType").asText()).isEqualTo("PERSONALITY");
        assertThat(kinds.get(0).get("regenTargets").asInt()).isEqualTo(2);
        assertThat(kinds.get(1).get("regenTargets").asInt()).isEqualTo(2);

        // 모르는 면접 종류는 받지 않는다
        assertThat(api(HttpMethod.POST, admin, BASE + "/questions/regenerate-check", "{\"interviewType\":\"NOPE\"}").expect(400).json.get("code").asText())
                .isEqualTo("VALIDATION");

        // 직무만 예약한다: 수는 직무의 것이고 예약에 면접 종류가 적힌다
        JsonNode reserved = api(HttpMethod.POST, admin, BASE + "/questions/regenerate-check", "{\"startAt\":\"23:59\",\"interviewType\":\"JOB\"}")
                .expect(200).json;
        assertThat(reserved.get("applicants").asInt()).isEqualTo(2);
        assertThat(reserved.get("sets").asInt()).as("직무의 묶음만 센다").isEqualTo(2);
        assertThat(reserved.get("interviewType").asText()).isEqualTo("JOB");
        assertThat(apiGet(admin, plan).expect(200).json.get("interviewType").asText()).isEqualTo("JOB");
        // 다른 면접 종류를 대며 취소하면 그대로 남고, 같은 면접 종류를 대면 취소된다
        api(HttpMethod.DELETE, admin, plan + "?interviewType=PERSONALITY", null).expect(204);
        assertThat(apiGet(admin, plan).expect(200).json.get("startAt").isNull()).as("인성 예약이 아니라 취소되지 않는다").isFalse();
        api(HttpMethod.DELETE, admin, plan + "?interviewType=JOB", null).expect(204);
        JsonNode cancelled = apiGet(admin, plan).expect(200).json;
        assertThat(cancelled.get("startAt").isNull()).isTrue();
        assertThat(cancelled.get("interviewType").isNull()).isTrue();

        // 다시 예약해 끝까지 돌린다: 직무만 만들어지고 인성은 그대로다
        api(HttpMethod.POST, admin, BASE + "/questions/regenerate-check", "{\"startAt\":\"23:59\",\"interviewType\":\"JOB\"}").expect(200);
        LocalDateTime startAt = planStart();
        assertThat(applicantService.regenPlansOf(seasonId)).hasSize(1);
        assertThat(applicantService.regenPlansOf(seasonId).get(0).getInterviewKindCode()).isEqualTo("JOB");
        for (int i = 0; i < 40 && planStart() != null; i++) {
            planRunner.runOnce(startAt.plusMinutes(1));
            awaitIdle();
        }
        assertThat(planStart()).as("다 접수하면 예약이 지워진다").isNull();
        assertThat(applicantService.regenPlansOf(seasonId)).isEmpty();
        String jobAgent = null;
        String personalityAgent = null;
        for (String no : new String[] { "KR-0001", "KR-0002" }) {
            JsonNode detail = apiGet(admin, BASE + "/applicants/" + no).expect(200).json;
            JsonNode job = find(detail.get("interviews"), "interviewType", "JOB");
            JsonNode personality = find(detail.get("interviews"), "interviewType", "PERSONALITY");
            assertThat(detail.get("interviews").get(0).get("interviewType").asText()).as("지원자 한 명의 면접 종류도 직무가 앞").isEqualTo("JOB");
            assertThat(job.get("status").asText()).isEqualTo("OK");
            assertThat(personality.get("status").asText()).as("인성은 건드리지 않았다").isEqualTo("NONE");
            jobAgent = job.get("agent").get("id").asText();
            personalityAgent = personality.get("agent").get("id").asText();
            assertThat(kindReports(seasonId, no, jobAgent)).hasSize(1);
            assertThat(kindReports(seasonId, no, personalityAgent)).as("인성의 리포트는 만들지 않았다").isEmpty();
            assertThat(sets(seasonId, no, personalityAgent)).as("인성의 질문 묶음은 만들지 않았다").isEmpty();
        }
        JsonNode after = apiGet(admin, BASE + "/applicants?q=KR-").expect(200).json.get("interviewKinds");
        assertThat(find(after, "interviewType", "JOB").get("regenTargets").asInt()).isZero();
        assertThat(find(after, "interviewType", "PERSONALITY").get("regenTargets").asInt()).isEqualTo(2);
        // 직무에는 다시 만들 것이 없다(인성에는 있어도)
        assertThat(api(HttpMethod.POST, admin, BASE + "/questions/regenerate-check", "{\"interviewType\":\"JOB\"}").expect(409).json.get("code").asText())
                .isEqualTo("QUESTION_NOTHING");

        // 쓸 수 있는 직무 리포트가 있어도, 직무를 골라 다시 만들면 리포트부터 새로 만들고 그 리포트로 질문을 만든다.
        // 질문 묶음은 리포트의 확인할 점에서 질문을 만들었을 때 그 리포트를 적는다. 확인할 점은 질문 유형이 있어야 생기므로 직무에 둘 넣고 끝나면 지운다
        List<String> addedTypes = new ArrayList<String>();
        for (String name : new String[] { "종류검증 유형 가", "종류검증 유형 나" }) {
            addedTypes.add(api(HttpMethod.POST, admin, "/api/v1/agents/" + jobAgent + "/question-types",
                    "{\"name\":\"" + name + "\",\"description\":\"확인하려는 것\",\"criteria\":\"직접 한 일을 확인한다.\",\"target\":\"ALL\","
                            + "\"examples\":\"직접 맡은 일을 말씀해 주세요.\"}").expect(200).json.get("id").asText());
        }
        try {
            remakesTheKindReportFirst(admin, seasonId, jobAgent, personalityAgent);
        } finally {
            for (String id : addedTypes) {
                api(HttpMethod.DELETE, admin, "/api/v1/agents/" + jobAgent + "/question-types/" + id, null);
            }
        }
    }

    private void remakesTheKindReportFirst(String admin, String seasonId, String jobAgent, String personalityAgent) throws Exception {
        String oldKind = current(kindReports(seasonId, "KR-0001", jobAgent)).getId();
        String oldSet = currentSet(sets(seasonId, "KR-0001", jobAgent)).getId();
        makeShort(oldSet);
        JsonNode again = api(HttpMethod.POST, admin, BASE + "/questions/regenerate-check", "{\"interviewType\":\"JOB\"}").expect(200).json;
        assertThat(again.get("applicants").asInt()).isEqualTo(1);
        assertThat(again.get("sets").asInt()).isEqualTo(1);
        assertThat(again.get("startAt").isNull()).isTrue();
        awaitPlanDone();
        List<NewGradKindReport> jobKinds = kindReports(seasonId, "KR-0001", jobAgent);
        assertThat(jobKinds).as("직무의 리포트를 새로 만들었다").hasSize(2);
        String newKind = current(jobKinds).getId();
        assertThat(newKind).isNotEqualTo(oldKind);
        NewGradQuestionSet newSet = currentSet(sets(seasonId, "KR-0001", jobAgent));
        assertThat(newSet.getId()).isNotEqualTo(oldSet);
        assertThat(newSet.isDone()).isTrue();
        assertThat(kindRepository.findById(newKind).get().getCheckPoints().size()).as("새 리포트의 확인할 점(질문 유형 둘)").isEqualTo(2);
        assertThat(newSet.getKindReportId()).as("질문은 새로 만든 리포트로 만들었다").isEqualTo(newKind);
        assertThat(reportRepository.findByRecruitmentIdAndApplicantNumberInAndDeletedFalse(seasonId, Arrays.asList("KR-0001")))
                .as("공통 부분은 쓸 수 있어 그대로 쓴다").hasSize(1);
        assertThat(kindReports(seasonId, "KR-0002", jobAgent)).as("확인이 필요하지 않은 지원자는 그대로다").hasSize(1);
        assertThat(kindReports(seasonId, "KR-0001", personalityAgent)).isEmpty();
        assertThat(sets(seasonId, "KR-0001", personalityAgent)).isEmpty();

        // 면접 종류를 고르지 않으면 다시 만들 것이 있는 면접 종류마다 예약을 하나씩 만든다(2026-12-18): 확인이 필요한 것 모두를 접수하고, 종류마다 리포트부터 다시 만든다
        makeShort(newSet.getId());
        JsonNode all = api(HttpMethod.POST, admin, BASE + "/questions/regenerate-check", null).expect(200).json;
        assertThat(all.get("applicants").asInt()).isEqualTo(2);
        assertThat(all.get("sets").asInt()).as("KR-0001 의 직무 · 인성, KR-0002 의 인성").isEqualTo(3);
        assertThat(all.get("interviewType").isNull()).isTrue();
        assertThat(apiGet(admin, BASE + "/questions/regenerate-plan").expect(200).json.get("plans").size()).as("직무 예약과 인성 예약")
                .isLessThanOrEqualTo(2);
        awaitPlanDone();
        assertThat(kindReports(seasonId, "KR-0001", jobAgent)).as("고르지 않아도 직무의 리포트부터 다시 만든다").hasSize(3);
        assertThat(currentSet(sets(seasonId, "KR-0001", jobAgent)).getKindReportId()).isEqualTo(current(kindReports(seasonId, "KR-0001", jobAgent)).getId());
        assertThat(kindReports(seasonId, "KR-0002", jobAgent)).as("확인이 필요하지 않은 직무는 그대로다").hasSize(1);
        assertThat(kindReports(seasonId, "KR-0001", personalityAgent)).hasSize(1);
        for (String no : new String[] { "KR-0001", "KR-0002" }) {
            JsonNode interviews = apiGet(admin, BASE + "/applicants/" + no).expect(200).json.get("interviews");
            assertThat(find(interviews, "interviewType", "PERSONALITY").get("status").asText()).as("인성도 만들었다").isEqualTo("OK");
        }

        // 지원자 한 명: 그냥 다시 만들면 리포트는 그대로, withReport 를 주면 그 면접 종류의 리포트부터 새로 만든다(정상이어도. 2026-12-30)
        String regenerate = BASE + "/applicants/KR-0001/questions/regenerate";
        api(HttpMethod.POST, admin, regenerate, "{\"interviewType\":\"JOB\"}").expect(200);
        awaitIdle();
        assertThat(kindReports(seasonId, "KR-0001", jobAgent)).as("withReport 가 없으면 리포트는 그대로다").hasSize(3);
        api(HttpMethod.POST, admin, regenerate, "{\"interviewType\":\"JOB\",\"withReport\":true}").expect(200);
        awaitIdle();
        assertThat(kindReports(seasonId, "KR-0001", jobAgent)).as("리포트를 새로 만들었다").hasSize(4);
        assertThat(currentSet(sets(seasonId, "KR-0001", jobAgent)).getKindReportId()).isEqualTo(current(kindReports(seasonId, "KR-0001", jobAgent)).getId());
        assertThat(kindReports(seasonId, "KR-0001", personalityAgent)).as("인성의 리포트는 그대로다").hasSize(1);
    }

    /** 예약은 면접 종류마다 하나다(2026-12-18): 직무 예약과 인성 예약이 함께 있고, 한쪽을 바꾸거나 취소해도 다른 쪽은 그대로이며, 각자 자기 종류만 접수한다. */
    @Test
    void jobAndPersonalityReservationsAreIndependent() throws Exception {
        final String admin = login("E1001");
        String soon = Times.today().plusDays(3).toString();
        uploadTo(admin, BASE + "/schedule-files", "일정.xlsx", sheet(new String[] { "접수번호", "이름", "평가위원조", "평가조", "면접일자" },
                new String[][] { { "KP-0001", "예약하나", "KP1", "1", soon }, { "KP-0002", "예약둘", "KP1", "2", soon } }), "kind", "APPLICANT").expect(200);
        uploadTo(admin, BASE + "/applicant-files", "기본사항.xlsx", sheet(new String[] { "applicant_no", "name", "applicant_type", "job_category" },
                new String[][] { { "KP-0001", "예약하나", "OPEN", "예약검증직군" }, { "KP-0002", "예약둘", "OPEN", "예약검증직군" } }), "table", "applicant")
                        .expect(200);
        final String seasonId = rowSeasons.defaultSeason().getId();
        String check = BASE + "/questions/regenerate-check";
        String plan = BASE + "/questions/regenerate-plan";
        awaitIdle();
        assertThat(apiGet(admin, plan).expect(200).json.get("plans").size()).as("예약이 없으면 빈 배열").isZero();

        // 직무와 인성을 따로 예약한다: 예약이 둘이고 직무가 앞이다
        api(HttpMethod.POST, admin, check, "{\"startAt\":\"23:57\",\"interviewType\":\"JOB\"}").expect(200);
        JsonNode personality = api(HttpMethod.POST, admin, check, "{\"startAt\":\"23:59\",\"interviewType\":\"PERSONALITY\"}").expect(200).json;
        JsonNode view = apiGet(admin, plan).expect(200).json;
        assertThat(view.get("plans").size()).isEqualTo(2);
        assertThat(view.get("plans").get(0).get("interviewType").asText()).isEqualTo("JOB");
        assertThat(view.get("plans").get(0).get("startAt").asText()).contains("T23:57");
        assertThat(view.get("plans").get(0).get("requestedBy").asText()).isEqualTo("김서연");
        assertThat(view.get("plans").get(0).get("started").asBoolean()).isFalse();
        assertThat(view.get("plans").get(1).get("interviewType").asText()).isEqualTo("PERSONALITY");
        assertThat(view.get("plans").get(1).get("startAt").asText()).isEqualTo(personality.get("startAt").asText());
        String personalityRequestedAt = view.get("plans").get(1).get("requestedAt").asText();

        // 직무를 다시 예약해도 인성 예약은 그대로다
        api(HttpMethod.POST, admin, check, "{\"startAt\":\"23:58\",\"interviewType\":\"JOB\"}").expect(200);
        view = apiGet(admin, plan).expect(200).json;
        assertThat(view.get("plans").size()).isEqualTo(2);
        assertThat(view.get("plans").get(0).get("startAt").asText()).contains("T23:58");
        assertThat(view.get("plans").get(1).get("startAt").asText()).isEqualTo(personality.get("startAt").asText());
        assertThat(view.get("plans").get(1).get("requestedAt").asText()).isEqualTo(personalityRequestedAt);

        // 직무만 취소해도 인성 예약은 그대로다. 맨 위의 칸은 남은 예약의 값이다
        api(HttpMethod.DELETE, admin, plan + "?interviewType=JOB", null).expect(204);
        view = apiGet(admin, plan).expect(200).json;
        assertThat(view.get("plans").size()).isEqualTo(1);
        assertThat(view.get("plans").get(0).get("interviewType").asText()).isEqualTo("PERSONALITY");
        assertThat(view.get("plans").get(0).get("requestedAt").asText()).isEqualTo(personalityRequestedAt);
        assertThat(view.get("interviewType").asText()).isEqualTo("PERSONALITY");
        assertThat(view.get("startAt").asText()).isEqualTo(personality.get("startAt").asText());

        // 면접 종류를 대지 않으면 모두 취소한다
        api(HttpMethod.POST, admin, check, "{\"startAt\":\"23:57\",\"interviewType\":\"JOB\"}").expect(200);
        api(HttpMethod.DELETE, admin, plan, null).expect(204);
        assertThat(apiGet(admin, plan).expect(200).json.get("plans").size()).isZero();
        assertThat(apiGet(admin, plan).expect(200).json.get("startAt").isNull()).isTrue();

        // 다시 둘을 예약하고, 먼저 시작하는 예약만 돌린다: 그 면접 종류만 만들어지고 다른 예약은 남는다
        api(HttpMethod.POST, admin, check, "{\"startAt\":\"23:57\",\"interviewType\":\"JOB\"}").expect(200);
        api(HttpMethod.POST, admin, check, "{\"startAt\":\"23:59\",\"interviewType\":\"PERSONALITY\"}").expect(200);
        NewGradRegenPlan first = null;
        NewGradRegenPlan second = null;
        for (NewGradRegenPlan p : applicantService.regenPlansOf(seasonId)) {
            if (first == null || p.getScheduledAt().isBefore(first.getScheduledAt())) {
                second = first;
                first = p;
            } else {
                second = p;
            }
        }
        final String firstKind = first.getInterviewKindCode();
        final String secondKind = second.getInterviewKindCode();
        LocalDateTime between = first.getScheduledAt().plusSeconds(30);
        assertThat(between).isBefore(second.getScheduledAt());
        for (int i = 0; i < 40 && applicantService.regenPlansOf(seasonId).size() == 2; i++) {
            planRunner.runOnce(between);
            awaitIdle();
        }
        List<NewGradRegenPlan> left = applicantService.regenPlansOf(seasonId);
        assertThat(left).as("다 접수한 예약만 지워진다").hasSize(1);
        assertThat(left.get(0).getInterviewKindCode()).isEqualTo(secondKind);
        for (String no : new String[] { "KP-0001", "KP-0002" }) {
            JsonNode interviews = apiGet(admin, BASE + "/applicants/" + no).expect(200).json.get("interviews");
            assertThat(find(interviews, "interviewType", firstKind).get("status").asText()).isEqualTo("OK");
            assertThat(find(interviews, "interviewType", secondKind).get("status").asText()).as("다른 면접 종류는 건드리지 않았다").isEqualTo("NONE");
        }

        // 남은 예약도 시각이 되면 자기 종류를 만들고 지워진다
        LocalDateTime after = second.getScheduledAt().plusMinutes(1);
        for (int i = 0; i < 40 && !applicantService.regenPlansOf(seasonId).isEmpty(); i++) {
            planRunner.runOnce(after);
            awaitIdle();
        }
        assertThat(applicantService.regenPlansOf(seasonId)).isEmpty();
        for (String no : new String[] { "KP-0001", "KP-0002" }) {
            JsonNode interviews = apiGet(admin, BASE + "/applicants/" + no).expect(200).json.get("interviews");
            assertThat(find(interviews, "interviewType", secondKind).get("status").asText()).isEqualTo("OK");
        }
    }

    /** 면접 종류를 골라 "사전 리포트가 없는 지원자 모두 만들기": 공통 부분은 없을 때만, 그 면접 종류의 리포트 · 질문만 만든다. */
    @Test
    void missingBriefsCanBeFilledForOneInterviewKind() throws Exception {
        final String admin = login("E1001");
        uploadTo(admin, BASE + "/applicant-files", "기본사항.xlsx", sheet(new String[] { "applicant_no", "name", "applicant_type", "job_category" },
                new String[][] { { "KF-0001", "채움종류하나", "OPEN", "종류검증직군" }, { "KF-0002", "채움종류둘", "OPEN", "종류검증직군" } }), "table", "applicant")
                        .expect(200);
        final String seasonId = rowSeasons.defaultSeason().getId();
        final String missing = BASE + "/pre-interview-reports/regenerate-missing";
        awaitIdle();

        JsonNode kinds = apiGet(admin, BASE + "/applicants?q=KF-").expect(200).json.get("interviewKinds");
        assertThat(find(kinds, "interviewType", "JOB").get("briefTargets").asInt()).isEqualTo(2);
        assertThat(find(kinds, "interviewType", "PERSONALITY").get("briefTargets").asInt()).isEqualTo(2);
        assertThat(find(kinds, "interviewType", "JOB").get("briefFilling").asBoolean()).isFalse();
        assertThat(api(HttpMethod.POST, admin, missing, "{\"interviewType\":\"NOPE\"}").expect(400).json.get("code").asText()).isEqualTo("VALIDATION");

        // 직무만: 공통 부분과 직무의 리포트 · 질문을 만든다
        JsonNode accepted = api(HttpMethod.POST, admin, missing, "{\"interviewType\":\"JOB\"}").expect(200).json;
        assertThat(accepted.get("applicants").asInt()).isEqualTo(2);
        assertThat(accepted.get("sets").asInt()).as("직무의 묶음만").isEqualTo(2);
        assertThat(accepted.get("interviewType").asText()).isEqualTo("JOB");
        awaitKind(admin, "JOB");
        String jobAgent = null;
        String personalityAgent = null;
        for (String no : new String[] { "KF-0001", "KF-0002" }) {
            JsonNode detail = apiGet(admin, BASE + "/applicants/" + no).expect(200).json;
            JsonNode personality = find(detail.get("interviews"), "interviewType", "PERSONALITY");
            jobAgent = find(detail.get("interviews"), "interviewType", "JOB").get("agent").get("id").asText();
            personalityAgent = personality.get("agent").get("id").asText();
            assertThat(personality.get("status").asText()).as("인성은 건드리지 않았다").isEqualTo("NONE");
            assertThat(reportRepository.findByRecruitmentIdAndApplicantNumberInAndDeletedFalse(seasonId, Arrays.asList(no))).hasSize(1);
            assertThat(kindReports(seasonId, no, jobAgent)).hasSize(1);
            assertThat(kindReports(seasonId, no, personalityAgent)).isEmpty();
            assertThat(sets(seasonId, no, personalityAgent)).isEmpty();
        }
        await("직무를 모두 접수함", () -> {
            briefFill.runOnce(Times.now());
            return !find(apiGet(admin, BASE + "/applicants?q=KF-").json.get("interviewKinds"), "interviewType", "JOB").get("briefFilling").asBoolean();
        });
        JsonNode after = apiGet(admin, BASE + "/applicants?q=KF-").expect(200).json.get("interviewKinds");
        assertThat(find(after, "interviewType", "JOB").get("briefTargets").asInt()).isZero();
        assertThat(find(after, "interviewType", "PERSONALITY").get("briefTargets").asInt()).as("인성의 리포트는 아직 없다").isEqualTo(2);
        assertThat(api(HttpMethod.POST, admin, missing, "{\"interviewType\":\"JOB\"}").expect(409).json.get("code").asText()).isEqualTo("BRIEF_NOTHING");

        // 인성만: 공통 부분은 쓸 수 있어 그대로 쓰고 인성의 리포트 · 질문만 만든다. 직무는 그대로다
        String jobKind = current(kindReports(seasonId, "KF-0001", jobAgent)).getId();
        String jobSet = currentSet(sets(seasonId, "KF-0001", jobAgent)).getId();
        JsonNode second = api(HttpMethod.POST, admin, missing, "{\"interviewType\":\"PERSONALITY\"}").expect(200).json;
        assertThat(second.get("applicants").asInt()).isEqualTo(2);
        assertThat(second.get("sets").asInt()).isEqualTo(2);
        awaitKind(admin, "PERSONALITY");
        for (String no : new String[] { "KF-0001", "KF-0002" }) {
            assertThat(reportRepository.findByRecruitmentIdAndApplicantNumberInAndDeletedFalse(seasonId, Arrays.asList(no)))
                    .as("공통 부분을 다시 만들지 않았다").hasSize(1);
            assertThat(kindReports(seasonId, no, personalityAgent)).hasSize(1);
            assertThat(kindReports(seasonId, no, jobAgent)).as("직무의 리포트는 그대로다").hasSize(1);
        }
        assertThat(current(kindReports(seasonId, "KF-0001", jobAgent)).getId()).isEqualTo(jobKind);
        assertThat(currentSet(sets(seasonId, "KF-0001", jobAgent)).getId()).as("직무의 질문은 그대로다").isEqualTo(jobSet);
    }

    private void awaitKind(final String admin, final String kind) throws Exception {
        await(kind + " 의 리포트 · 질문을 차례로 만듦", () -> {
            briefFill.runOnce(Times.now());
            for (String no : new String[] { "KF-0001", "KF-0002" }) {
                JsonNode detail = apiGet(admin, BASE + "/applicants/" + no).json;
                if (!"OK".equals(find(detail.get("interviews"), "interviewType", kind).path("status").asText())) {
                    return false;
                }
            }
            return generation.activeCount() == 0;
        });
    }

    private void awaitIdle() throws Exception {
        await("질문 만들기가 끝남", () -> generation.activeCount() == 0);
    }

    /** 지금 바로 누른 "모두 다시 만들기"가 다 접수되고 끝날 때까지(예약이 지워진다). */
    private void awaitPlanDone() throws Exception {
        // 주기 작업(테스트에서는 0.2초마다)이 차례로 접수한다. 여기서 따로 부르면 주기 작업과 겹쳐 같은 것을 두 번 접수할 수 있다
        await("모두 다시 만들기가 끝남",
                () -> planStart() == null && generation.activeCount() == 0);
    }

    /** 그 묶음을 "개수 부족"으로 바꿔 확인이 필요하게 만든다. */
    private void makeShort(String setId) {
        NewGradQuestionSet set = setRepository.findById(setId).get();
        set.setGenerationResult(NewGradQuestionSet.SHORT);
        setRepository.save(set);
    }

    private List<NewGradKindReport> kindReports(String seasonId, String no, String agentId) {
        List<NewGradKindReport> out = new ArrayList<NewGradKindReport>();
        for (NewGradKindReport k : kindRepository.findByRecruitmentIdAndApplicantNumberInAndDeletedFalse(seasonId, Arrays.asList(no))) {
            if (agentId.equals(k.getAgentId())) {
                out.add(k);
            }
        }
        return out;
    }

    private static NewGradKindReport current(List<NewGradKindReport> list) {
        for (NewGradKindReport k : list) {
            if (k.isCurrent()) {
                return k;
            }
        }
        throw new AssertionError("지금 쓰는 면접 종류별 리포트가 없음");
    }

    /** 그 지원자 × 면접 종류의 기본 질문 묶음(페르소나 묶음은 뺀다). */
    private List<NewGradQuestionSet> sets(String seasonId, String no, String agentId) {
        List<NewGradQuestionSet> out = new ArrayList<NewGradQuestionSet>();
        for (NewGradQuestionSet s : setRepository.findByRecruitmentIdAndApplicantNumberInAndDeletedFalse(seasonId, Arrays.asList(no))) {
            if (agentId.equals(s.getAgentId()) && s.getDefaultQuestionSetId() == null) {
                out.add(s);
            }
        }
        return out;
    }

    private static NewGradQuestionSet currentSet(List<NewGradQuestionSet> list) {
        for (NewGradQuestionSet s : list) {
            if (s.isCurrent()) {
                return s;
            }
        }
        throw new AssertionError("지금 쓰는 질문 묶음이 없음");
    }

    private static JsonNode find(JsonNode array, String field, String value) {
        for (JsonNode n : array) {
            if (value.equals(n.path(field).asText())) {
                return n;
            }
        }
        throw new AssertionError(field + "=" + value + " 가 없음");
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

    /** 기본 시즌의 예약 가운데 가장 이른 시작 시각. 예약이 없으면 null. */
    private LocalDateTime planStart() {
        LocalDateTime first = null;
        for (NewGradRegenPlan plan : applicantService.regenPlansOf(rowSeasons.defaultSeason().getId())) {
            if (first == null || plan.getScheduledAt().isBefore(first)) {
                first = plan.getScheduledAt();
            }
        }
        return first;
    }
}
