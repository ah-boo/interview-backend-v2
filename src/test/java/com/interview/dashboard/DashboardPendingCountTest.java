package com.interview.dashboard;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;

import com.fasterxml.jackson.databind.JsonNode;
import com.interview.candidate.Candidate;
import com.interview.candidate.CandidateRepository;
import com.interview.common.Times;
import com.interview.common.json.Json;
import com.interview.evaluation.InterviewerEvaluation;
import com.interview.evaluation.InterviewerEvaluationRepository;
import com.interview.interview.Interview;
import com.interview.interview.InterviewAssignee;
import com.interview.interview.InterviewAssigneeRepository;
import com.interview.interview.InterviewRepository;
import com.interview.interview.InterviewService;
import com.interview.interview.InterviewStatus;
import com.interview.interview.InterviewType;
import com.interview.interview.LiveProperties;
import com.interview.interview.MatchedBy;
import com.interview.recruitment.Track;
import com.interview.report.Report;
import com.interview.report.ReportBasis;
import com.interview.report.ReportDetail;
import com.interview.report.ReportRepository;
import com.interview.support.ApiTestSupport;
import com.interview.user.UserAccountRepository;

/**
 * 대시보드의 평가 대기 · 보고서 대기가 100건을 넘어도 맞게 세는지(2026-11-29 검토).
 * 예전에는 EVALUATING · DONE 을 100건씩만 읽어 자바에서 걸러서, 100건을 넘으면 건수가 틀리고 최근 면접이 빠졌다.
 *
 * 데이터: 새 경력 채용에 EVALUATING 면접 103건(일정은 1분 간격, 모두 면접위원 E1002 에게 배정).
 * E1002 는 앞의 101건에 평가를 제출했다. 보고서는 없다.
 * 테스트가 넣은 면접 · 배정 · 평가 · 보고서 · 지원자는 끝나면 지운다.
 */
class DashboardPendingCountTest extends ApiTestSupport {

    private static final int TOTAL = 103;
    private static final int SUBMITTED = 101;

    @Autowired
    private UserAccountRepository userRepository;
    @Autowired
    private CandidateRepository candidateRepository;
    @Autowired
    private InterviewRepository interviewRepository;
    @Autowired
    private InterviewAssigneeRepository assigneeRepository;
    @Autowired
    private InterviewerEvaluationRepository evaluationRepository;
    @Autowired
    private ReportRepository reportRepository;
    @Autowired
    private LiveProperties liveProps;

    private boolean experiencedLiveBefore;
    private String admin;
    private long recruitmentId;
    private final List<Candidate> candidates = new ArrayList<Candidate>();
    private final List<Interview> interviews = new ArrayList<Interview>();
    private final List<InterviewAssignee> assignees = new ArrayList<InterviewAssignee>();
    private final List<InterviewerEvaluation> evaluations = new ArrayList<InterviewerEvaluation>();
    private final List<Report> reports = new ArrayList<Report>();

    @BeforeEach
    void setUp() throws Exception {
        // 보고서 대기는 실시간 기능을 쓰는 구분의 면접만 센다. 경력은 기본이 켬이지만 다른 테스트가 바꿨을 수 있어 켜 둔다.
        experiencedLiveBefore = liveProps.isExperiencedEnabled();
        liveProps.setExperiencedEnabled(true);
        admin = login("E1001");
        recruitmentId = api(HttpMethod.POST, admin, "/api/v1/recruitments", "{\"title\":\"대시보드 건수 테스트\",\"track\":\"EXPERIENCED\"}")
                .expect(200).json.get("id").asLong();
        long interviewer = userRepository.findByEmployeeNo("E1002").get().getId();
        LocalDateTime first = Times.today().atTime(9, 0);
        for (int n = 0; n < TOTAL; n++) {
            Candidate c = new Candidate();
            c.setRecruitmentId(recruitmentId);
            c.setApplicantNo("DASH-" + n);
            c.setName("대시보드" + n);
            c.setTrack(Track.EXPERIENCED);
            c.setJobCode("SW");
            c.setJobTitle("SW개발");
            c.setCreatedAt(Times.now());
            candidates.add(candidateRepository.save(c));
            Interview i = InterviewService.newInterview(c, InterviewType.JOB, 1);
            i.setStatus(InterviewStatus.EVALUATING);
            i.setScheduledAt(first.plusMinutes(n));
            interviews.add(interviewRepository.save(i));
            assignees.add(assigneeRepository.save(new InterviewAssignee(i.getId(), interviewer, MatchedBy.MANUAL)));
            if (n < SUBMITTED) {
                InterviewerEvaluation e = new InterviewerEvaluation();
                e.setInterviewId(i.getId());
                e.setUserId(interviewer);
                e.setScores(Json.array());
                e.setSubmitted(true);
                evaluations.add(evaluationRepository.save(e));
            }
        }
    }

    @AfterEach
    void cleanUp() {
        liveProps.setExperiencedEnabled(experiencedLiveBefore);
        reportRepository.deleteAll(reports);
        evaluationRepository.deleteAll(evaluations);
        assigneeRepository.deleteAll(assignees);
        interviewRepository.deleteAll(interviews);
        candidateRepository.deleteAll(candidates);
        reports.clear();
        evaluations.clear();
        assignees.clear();
        interviews.clear();
        candidates.clear();
    }

    @Test
    void interviewerPendingEvaluationsAreCountedBeyondTheFirstHundred() throws Exception {
        // 내가 제출하지 않은 2건은 일정 순서로 102번째, 103번째다. 앞의 100건만 읽던 때에는 0건으로 나왔다.
        JsonNode body = apiGet(login("E1002"), "/api/v1/dashboard/summary?recruitmentId=" + recruitmentId).expect(200).json;
        assertThat(body.get("pendingEvaluationCount").asInt()).isEqualTo(TOTAL - SUBMITTED);
        assertThat(ids(body.get("pendingEvaluations"))).containsExactly(interviews.get(TOTAL - 2).getId(),
                interviews.get(TOTAL - 1).getId());

        // 관리자는 EVALUATING 전체를 센다(목록은 최대 100건).
        JsonNode forAdmin = apiGet(admin, "/api/v1/dashboard/summary?recruitmentId=" + recruitmentId).expect(200).json;
        assertThat(forAdmin.get("pendingEvaluationCount").asInt()).isEqualTo(TOTAL);
        assertThat(forAdmin.get("pendingEvaluations")).hasSize(100);
    }

    @Test
    void pendingReportsAreCountedInFullAndListedLatestFirst() throws Exception {
        String url = "/api/v1/dashboard/summary?recruitmentId=" + recruitmentId;
        JsonNode body = apiGet(admin, url).expect(200).json;
        // 건수는 전체, 목록은 최대 100건이고 일정이 가장 늦은 면접부터다(최근 면접이 빠지지 않는다).
        assertThat(body.get("pendingReportCount").asInt()).isEqualTo(TOTAL);
        List<Long> listed = ids(body.get("pendingReports"));
        assertThat(listed).hasSize(100);
        assertThat(listed.get(0)).isEqualTo(interviews.get(TOTAL - 1).getId());
        assertThat(listed.get(99)).isEqualTo(interviews.get(TOTAL - 100).getId());
        assertThat(listed).doesNotContain(interviews.get(0).getId());

        // 보고서가 생긴 면접과 완료(DONE)로 넘어간 면접: 보고서가 있으면 빠지고, 없으면 DONE 이어도 대기다.
        Interview latest = interviews.get(TOTAL - 1);
        Report r = new Report();
        r.setInterviewId(latest.getId());
        r.setVersion(1);
        r.setBasis(ReportBasis.LIVE);
        r.setDetail(ReportDetail.BRIEF);
        r.setGeneratedAt(Times.now());
        r.setContent(Json.object().put("headline", "테스트"));
        reports.add(reportRepository.save(r));
        Interview done = interviews.get(TOTAL - 2);
        done.setStatus(InterviewStatus.DONE);
        interviews.set(TOTAL - 2, interviewRepository.save(done));

        JsonNode after = apiGet(admin, url).expect(200).json;
        assertThat(after.get("pendingReportCount").asInt()).isEqualTo(TOTAL - 1);
        assertThat(ids(after.get("pendingReports")).get(0)).isEqualTo(done.getId());
        assertThat(ids(after.get("pendingReports"))).doesNotContain(latest.getId());

        // 면접위원에게는 자신이 배정된 면접만(여기서는 모두 배정돼 있어 같은 건수).
        assertThat(apiGet(login("E1002"), url).expect(200).json.get("pendingReportCount").asInt()).isEqualTo(TOTAL - 1);

        // 실시간 기능을 쓰지 않는 구분의 면접은 보고서를 만들지 않으므로 대기로 세지 않는다.
        liveProps.setExperiencedEnabled(false);
        JsonNode liveOff = apiGet(admin, url).expect(200).json;
        assertThat(liveOff.get("pendingReportCount").asInt()).isZero();
        assertThat(liveOff.get("pendingReports")).isEmpty();
    }

    private static List<Long> ids(JsonNode items) {
        List<Long> ids = new ArrayList<Long>();
        for (JsonNode item : items) {
            ids.add(Long.valueOf(item.get("id").asLong()));
        }
        return ids;
    }
}
