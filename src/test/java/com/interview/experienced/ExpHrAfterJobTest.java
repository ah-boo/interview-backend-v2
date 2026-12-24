package com.interview.experienced;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.JdbcTemplate;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.agent.FakeAgentClient;
import com.interview.agent.dto.AgentDtos;
import com.interview.agentconfig.dto.AgentConfigDtos;
import com.interview.agentconfig.dto.InterviewType;
import com.interview.agentconfig.dto.Track;
import com.interview.agentconfig.entity.AuditedRow;
import com.interview.agentconfig.service.AgentConfigService;
import com.interview.common.Times;
import com.interview.common.json.Json;
import com.interview.experienced.applicant.entity.ExpApplicant;
import com.interview.experienced.applicant.repository.ExpApplicantRepository;
import com.interview.experienced.common.service.ExperiencedProperties;
import com.interview.experienced.generation.entity.ExpKindReport;
import com.interview.experienced.generation.entity.ExpPreInterviewReport;
import com.interview.experienced.generation.entity.ExpQuestionSet;
import com.interview.experienced.generation.repository.ExpKindReportRepository;
import com.interview.experienced.generation.repository.ExpPreInterviewReportRepository;
import com.interview.experienced.generation.repository.ExpQuestionSetRepository;
import com.interview.experienced.generation.service.ExpAutoGeneration;
import com.interview.experienced.generation.service.ExpPreviousInterviews;
import com.interview.experienced.report.entity.ExpInterviewReport;
import com.interview.experienced.report.repository.ExpInterviewReportRepository;
import com.interview.experienced.report.service.ExpReportWork;
import com.interview.experienced.room.entity.ExpInterviewSession;
import com.interview.experienced.room.repository.ExpInterviewSessionRepository;
import com.interview.experienced.schedule.entity.ExpInterviewSchedule;
import com.interview.experienced.schedule.entity.ExpInterviewScheduleInterviewer;
import com.interview.experienced.schedule.repository.ExpInterviewScheduleInterviewerRepository;
import com.interview.experienced.schedule.repository.ExpInterviewScheduleRepository;
import com.interview.support.ApiTestSupport;

/**
 * 경력 HR면접은 기술면접 뒤에 만든다(2026-12-21 사용자 결정. API 명세 11.3 · 4.1 previousInterviews. Fake Agent):
 * 기술면접(TECH)을 기다리는 동안 HR면접(HR)의 질문은 만들지 않고(NONE · waitingFor "TECH"), 기술면접의 AI 리포트 작업이 끝나면
 * 그 리포트를 Agent 요청에 실어 만든다. 기술면접 일정이 없거나 HR면접이 먼저면 바로 만들고, 설정을 끄면 지금까지와 같이 한꺼번에 만든다.
 * 지원자 · 일정은 이 테스트 안에서 만든다(견본 지원자는 다른 테스트가 함께 쓴다). 끝나면 지운다.
 */
class ExpHrAfterJobTest extends ApiTestSupport {

    private static final String BASE = "/api/v1/experienced";
    private static final String TYPE = "CAREER";

    @Autowired
    private ExpApplicantRepository applicantRepository;
    @Autowired
    private ExpInterviewScheduleRepository scheduleRepository;
    @Autowired
    private ExpInterviewScheduleInterviewerRepository interviewerRepository;
    @Autowired
    private ExpInterviewSessionRepository sessionRepository;
    @Autowired
    private ExpInterviewReportRepository interviewReportRepository;
    @Autowired
    private ExpPreInterviewReportRepository reportRepository;
    @Autowired
    private ExpKindReportRepository kindRepository;
    @Autowired
    private ExpQuestionSetRepository setRepository;
    @Autowired
    private ExpAutoGeneration autoGeneration;
    @Autowired
    private com.interview.experienced.generation.service.ExpAgentLookup agentLookup;
    @Autowired
    private ExpReportWork reportWork;
    @Autowired
    private ExperiencedProperties props;
    @Autowired
    private AgentConfigService agentConfigService;
    @Autowired
    private FakeAgentClient fakeAgent;
    @Autowired
    private JdbcTemplate jdbc;

    private final List<String> applicants = new ArrayList<String>();
    private final List<String> interviews = new ArrayList<String>();

    @AfterEach
    void removeMine() throws Exception {
        props.setHrAfterJob(true);
        for (String id : applicants) {
            awaitIdle(id);
        }
        // 줄을 지운다(지움 표시가 아니라): 다른 테스트가 표의 줄 수를 센다
        withoutForeignKeys(new Callable<Void>() {
            @Override
            public Void call() {
                for (String id : applicants) {
                    jdbc.update("DELETE FROM ITV_EXP_QST_DTL WHERE QST_SET_ID IN (SELECT QST_SET_ID FROM ITV_EXP_QST_MST WHERE APLCNT_NO = ?)", id);
                    jdbc.update("DELETE FROM ITV_EXP_PRE_RPT_ATCH WHERE PRE_RPT_ID IN (SELECT PRE_RPT_ID FROM ITV_EXP_PRE_RPT WHERE APLCNT_NO = ?)", id);
                    for (String table : new String[] { "ITV_EXP_QST_MST", "ITV_EXP_TYPE_RPT", "ITV_EXP_PRE_RPT", "ITV_EXP_INTV_SCHD", "ITV_EXP_APLCNT_MST" }) {
                        jdbc.update("DELETE FROM " + table + " WHERE APLCNT_NO = ?", id);
                    }
                }
                for (String key : interviews) {
                    for (String table : new String[] { "ITV_EXP_INTV_SESS", "ITV_EXP_INTV_RPT", "ITV_EXP_INTV_SCHD_INTVR" }) {
                        jdbc.update("DELETE FROM " + table + " WHERE INTV_ID = ?", key);
                    }
                }
                return null;
            }
        });
    }

    // ---- 견본 ----

    /** 유형이 있는(CAREER) 지원자 한 명. 첨부파일은 없다(바로 만들 수 있다). 지원부서 이름이 Agent 요청의 jobTitle 이라 요청을 가릴 때 쓴다. */
    private String applicant() {
        String id = "HJ" + Long.toString(System.nanoTime(), 36);
        ExpApplicant a = new ExpApplicant();
        a.setApplicantNumber(id);
        a.setName("견본지원자");
        a.setApplicantType(TYPE);
        a.setApplyDepartmentName(deptOf(id));
        a.stamp(AuditedRow.SYSTEM, Times.now());
        a.setFresh(true);
        applicantRepository.save(a);
        applicants.add(id);
        return id;
    }

    private static String deptOf(String applicantId) {
        return "견본부서 " + applicantId;
    }

    private AgentConfigDtos.AgentDto agent(String kind) {
        for (AgentConfigDtos.AgentDto a : agentConfigService.list()) {
            if (a.getTrack() == Track.EXPERIENCED && TYPE.equals(a.getApplicantType()) && kind.equals(a.getInterviewType())) {
                return a;
            }
        }
        throw new AssertionError("면접 종류가 없음: " + kind);
    }

    /** 짝이 맞은(MATCHED) 면접 일정 한 줄. 돌려주는 값: 면접 키. */
    private String schedule(String applicantId, String kind, LocalDateTime start, LocalDateTime end) {
        ExpInterviewSchedule s = new ExpInterviewSchedule();
        s.setScheduleNumber("HJ-" + System.nanoTime());
        s.setApplicantNumber(applicantId);
        s.setInterviewKindCode(kind);
        s.setStartAt(start);
        s.setEndAt(end);
        s.setAgentId(agent(kind).getId());
        s.setMatchStatus(ExpInterviewSchedule.MATCHED);
        s.stamp(AuditedRow.SYSTEM, Times.now());
        String key = scheduleRepository.save(s).getInterviewId();
        interviews.add(key);
        return key;
    }

    /**
     * 그 면접을 끝낸 것으로 만든다: 끝난 방과 만드는 중(RUNNING)인 AI 리포트 작업 줄.
     * 기다림(PENDING)으로 두지 않는다: 주기 작업(ExpReportWork.poll)이 먼저 가져가면 "아직 끝나지 않았다"를 볼 수 없다.
     */
    private void endInterview(String key) {
        LocalDateTime now = Times.now();
        ExpInterviewSession room = new ExpInterviewSession();
        room.setInterviewId(key);
        room.setSessionStatus(ExpInterviewSession.ENDED);
        room.setStartedAt(now.minusMinutes(40));
        room.setEndedAt(now);
        room.stamp(AuditedRow.SYSTEM, now);
        sessionRepository.save(room);
        ExpInterviewReport report = new ExpInterviewReport();
        report.setInterviewId(key);
        report.setReportStatus(ExpInterviewReport.RUNNING);
        report.setAttemptCount(Integer.valueOf(1));
        report.setLastAttemptedAt(now);
        report.stamp(AuditedRow.SYSTEM, now);
        report.setFresh(true);
        interviewReportRepository.save(report);
    }

    /** 그 면접의 AI 리포트 작업을 돌려 끝낸다(가져갈 수 있게 PENDING 으로 돌려놓고 돌린다. 주기 작업이 먼저 가져갔어도 끝나기를 기다린다). */
    private void finishReport(final String key) throws Exception {
        ExpInterviewReport report = interviewReportRepository.findById(key).get();
        report.setReportStatus(ExpInterviewReport.PENDING);
        interviewReportRepository.save(report);
        reportWork.runOne(key);
        await("AI 리포트 " + key, new Callable<Boolean>() {
            @Override
            public Boolean call() {
                return Boolean.valueOf(ExpInterviewReport.SUCCEEDED.equals(interviewReportRepository.findById(key).get().getReportStatus()));
            }
        });
    }

    private boolean busy(String applicantId) {
        List<String> one = Collections.singletonList(applicantId);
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

    private void awaitIdle(final String applicantId) throws Exception {
        await("만들기가 끝남 " + applicantId, new Callable<Boolean>() {
            @Override
            public Boolean call() {
                return Boolean.valueOf(!busy(applicantId));
            }
        });
    }

    /** 그 면접 종류의 질문이 다 만들어질 때까지. */
    private void awaitQuestions(final String admin, final String applicantId, final String kind) throws Exception {
        await(kind + " 질문 " + applicantId, new Callable<Boolean>() {
            @Override
            public Boolean call() throws Exception {
                return Boolean.valueOf(!busy(applicantId) && set(detail(admin, applicantId), kind).get("questions").size() > 0);
            }
        });
    }

    private JsonNode detail(String admin, String applicantId) throws Exception {
        return apiGet(admin, BASE + "/applicants/" + applicantId).expect(200).json;
    }

    private static JsonNode set(JsonNode detail, String kind) {
        for (JsonNode i : detail.get("interviews")) {
            if (kind.equals(i.get("interviewType").asText())) {
                return i;
            }
        }
        throw new AssertionError("면접 종류가 없음: " + kind);
    }

    /** 그 지원자 · 그 면접 종류로 Agent 가 받은 사전 리포트 · 질문 요청(오래된 순). */
    private List<AgentDtos.BriefingRequest> requests(String applicantId, InterviewType type, String part) {
        List<AgentDtos.BriefingRequest> out = new ArrayList<AgentDtos.BriefingRequest>();
        for (Object o : fakeAgent.getRecorded()) {
            if (!(o instanceof AgentDtos.BriefingRequest)) {
                continue;
            }
            AgentDtos.BriefingRequest r = (AgentDtos.BriefingRequest) o;
            if (deptOf(applicantId).equals(r.getJobTitle()) && r.getInterviewType() == type && r.getParts() != null && r.getParts().contains(part)) {
                out.add(r);
            }
        }
        return out;
    }

    /** 그 지원자 · 그 면접 유형(JOB · PERSONALITY)으로 새 Agent 가 받은 사전 리포트 요청(2026-12-24. API 명세 18.5). */
    private List<Object> kindCalls(String applicantId, String interviewType) {
        List<Object> out = new ArrayList<Object>();
        for (Object o : fakeAgent.getRecorded()) {
            if (o instanceof com.interview.agent.dto.NewGradAgentDtos.PreQuestionsRequest
                    && applicantId.equals(((com.interview.agent.dto.NewGradAgentDtos.PreQuestionsRequest) o).getApplicantId())
                    && interviewType.equals(((com.interview.agent.dto.NewGradAgentDtos.PreQuestionsRequest) o).getInterviewType())) {
                out.add(o);
            }
        }
        return out;
    }

    private ExpQuestionSet currentSet(String applicantId, String kind) {
        for (ExpQuestionSet s : setRepository.findByApplicantNumberInAndDeletedFalse(Collections.singletonList(applicantId))) {
            if (s.isDefaultSet() && s.isCurrent() && agent(kind).getId().equals(s.getAgentId())) {
                return s;
            }
        }
        return null;
    }

    private ExpKindReport currentKind(String applicantId, String kind) {
        for (ExpKindReport k : kindRepository.findByApplicantNumberInAndDeletedFalse(Collections.singletonList(applicantId))) {
            if (k.isCurrent() && agent(kind).getId().equals(k.getAgentId())) {
                return k;
            }
        }
        return null;
    }

    // ---- 테스트 ----

    @Test
    void hrWaitsForJobAndIsMadeFromItsReport() throws Exception {
        final String admin = login("E1001");
        final String id = applicant();
        LocalDateTime jobStart = Times.today().plusDays(1).atTime(10, 0);
        final String jobKey = schedule(id, "TECH", jobStart, jobStart.plusHours(1));
        final String hrKey = schedule(id, "HR", jobStart.plusDays(1), jobStart.plusDays(1).plusHours(1));
        ExpInterviewScheduleInterviewer member = new ExpInterviewScheduleInterviewer();
        member.setInterviewId(hrKey);
        member.setUserId("E1002");
        member.stamp(AuditedRow.SYSTEM, Times.now());
        member.setFresh(true);
        interviewerRepository.save(member);

        // 불러오는 동안(지원자 정보는 받았고 면접 일정은 아직): HR면접 것은 미뤄 둔다. 일정을 받은 뒤에 본다
        autoGeneration.holdForSchedules(true);
        try {
            autoGeneration.attachmentsSettled(id, AuditedRow.SYSTEM);
        } finally {
            autoGeneration.holdForSchedules(false);
        }
        autoGeneration.attachmentsSettled(id, AuditedRow.SYSTEM);
        awaitQuestions(admin, id, "TECH");

        // (1) 기술면접 것은 만들어지고, HR면접은 기다린다: NONE · waitingFor "TECH" · 확인 필요가 아니다
        JsonNode waiting = detail(admin, id);
        assertThat(set(waiting, "TECH").get("status").asText()).isIn("OK", "SHORT", "FALLBACK");
        assertThat(set(waiting, "TECH").get("waitingFor").isNull()).isTrue();
        assertThat(set(waiting, "TECH").get("previousInterview").isNull()).isTrue();
        JsonNode hr = set(waiting, "HR");
        assertThat(hr.get("status").asText()).isEqualTo("NONE");
        assertThat(hr.get("waitingFor").asText()).isEqualTo("TECH");
        assertThat(hr.get("check").asBoolean()).isFalse();
        assertThat(hr.get("previousInterview").isNull()).isTrue();
        assertThat(hr.get("questions").size()).isZero();
        assertThat(hr.get("kindSummary").get("status").asText()).isEqualTo("NONE");
        assertThat(waiting.get("questionState").asText()).as("기다리는 것은 확인 필요가 아니다").isEqualTo("OK");
        assertThat(currentSet(id, "HR")).isNull();
        assertThat(currentKind(id, "HR")).isNull();
        assertThat(requests(id, InterviewType.PERSONALITY, "QUESTIONS")).isEmpty();
        assertThat(kindCalls(id, "PERSONALITY")).isEmpty();
        assertThat(kindCalls(id, "JOB")).as("기술면접 것은 바로 만든다").hasSize(1);
        assertThat(agentLookup.applicant(id).getProfile()).as("끝난 기술면접이 없으면 싣지 않는다").doesNotContainKey("앞선 기술면접 결과");
        // 목록의 줄에도 싣는다. 확인 필요로 세지 않는다
        JsonNode item = apiGet(admin, BASE + "/applicants?q=" + id).expect(200).json.get("items").get(0);
        JsonNode listed = null;
        for (JsonNode q : item.get("questions")) {
            if ("HR".equals(q.get("interviewType").asText())) {
                listed = q;
            }
        }
        assertThat(listed.get("status").asText()).isEqualTo("NONE");
        assertThat(listed.get("waitingFor").asText()).isEqualTo("TECH");
        assertThat(listed.get("check").asBoolean()).isFalse();
        assertThat(item.get("questionState").asText()).isEqualTo("OK");
        // 면접위원의 면접 하나(12.2)
        JsonNode mine = apiGet(login("E1002"), "/api/v1/me/experienced/interviews/" + hrKey).expect(200).json;
        assertThat(mine.get("waitingFor").asText()).isEqualTo("TECH");
        assertThat(mine.get("previousInterview").isNull()).isTrue();
        assertThat(mine.get("questions").size()).isZero();
        // 다시 보아도(다음 불러오기) 기다리는 동안에는 만들지 않는다
        autoGeneration.attachmentsSettled(id, AuditedRow.SYSTEM);
        assertThat(set(detail(admin, id), "HR").get("status").asText()).isEqualTo("NONE");

        // 기술면접 방은 끝났지만 AI 리포트 작업이 아직 끝나지 않았다: 계속 기다린다
        endInterview(jobKey);
        autoGeneration.attachmentsSettled(id, AuditedRow.SYSTEM);
        JsonNode stillWaiting = set(detail(admin, id), "HR");
        assertThat(stillWaiting.get("status").asText()).isEqualTo("NONE");
        assertThat(stillWaiting.get("waitingFor").asText()).isEqualTo("TECH");

        // (2) AI 리포트 작업이 끝나면 HR면접의 면접 종류별 리포트 · 질문을 만든다. Agent 요청에 기술면접의 결과가 실린다
        finishReport(jobKey);
        awaitQuestions(admin, id, "HR");
        JsonNode made = set(detail(admin, id), "HR");
        assertThat(made.get("waitingFor").isNull()).isTrue();
        assertThat(made.get("status").asText()).isIn("OK", "SHORT", "FALLBACK");
        assertThat(made.get("previousInterview").get("interviewType").asText()).isEqualTo("TECH");
        assertThat(made.get("previousInterview").get("interviewTypeName").asText()).isEqualTo(agent("TECH").getName());
        assertThat(made.get("previousInterview").get("headline").asText()).isNotEmpty();
        assertThat(made.get("previousInterview").get("endedAt").asText()).isNotEmpty();
        assertThat(made.get("previousInterview").get("strengths").size()).isGreaterThan(0);
        assertThat(made.get("previousInterview").has("overallComment")).isFalse();
        assertThat(set(detail(admin, id), "TECH").get("previousInterview").isNull()).as("인성 면접에만").isTrue();
        assertThat(currentSet(id, "HR").getCreationCause()).isEqualTo(ExpQuestionSet.CAUSE_FIRST);
        // 면접 종류별 리포트는 새 Agent 가 만든다(2026-12-24): 요청에는 싣지 않고, Agent 가 읽어 가는 지원자 조회의 프로필에 싣는다
        assertThat(kindCalls(id, "PERSONALITY")).hasSize(1);
        Object previous = agentLookup.applicant(id).getProfile().get("앞선 기술면접 결과");
        assertThat(Json.write(previous)).contains(agent("TECH").getName()).contains("한 줄 평").contains("강점").contains("확인 결과")
                .doesNotContain("견본지원자");
        List<AgentDtos.BriefingRequest> questionRequests = requests(id, InterviewType.PERSONALITY, "QUESTIONS");
        assertThat(questionRequests).hasSize(1);
        for (AgentDtos.BriefingRequest r : new AgentDtos.BriefingRequest[] { questionRequests.get(0) }) {
            assertThat(r.getPreviousInterviews()).hasSize(1);
            AgentDtos.PreviousInterviewPart p = r.getPreviousInterviews().get(0);
            assertThat(p.getInterviewType()).as("Agent 에는 Agent 가 아는 면접 유형으로 보낸다").isEqualTo("JOB");
            assertThat(p.getInterviewTypeName()).isEqualTo(agent("TECH").getName());
            assertThat(p.getHeadline()).isNotEmpty();
            assertThat(p.getOverallComment()).isNotEmpty();
            assertThat(p.getStrengths()).isNotEmpty();
            assertThat(p.getConcerns()).isNotEmpty();
            assertThat(p.getNextRoundChecks()).isNotEmpty();
            // 지원자 이름은 싣지 않는다
            assertThat(Json.write(r)).doesNotContain("견본지원자");
        }
        // 기술면접 · 공통 부분의 요청에는 싣지 않는다
        for (Object o : fakeAgent.getRecorded()) {
            if (o instanceof AgentDtos.BriefingRequest && deptOf(id).equals(((AgentDtos.BriefingRequest) o).getJobTitle())
                    && (((AgentDtos.BriefingRequest) o).getInterviewType() == InterviewType.JOB
                            || ((AgentDtos.BriefingRequest) o).getParts().contains("SUMMARY"))) {
                assertThat(((AgentDtos.BriefingRequest) o).getPreviousInterviews()).isNull();
            }
        }
        JsonNode mineAfter = apiGet(login("E1002"), "/api/v1/me/experienced/interviews/" + hrKey).expect(200).json;
        assertThat(mineAfter.get("waitingFor").isNull()).isTrue();
        assertThat(mineAfter.get("previousInterview").get("headline").asText()).isNotEmpty();
        assertThat(mineAfter.get("questions").size()).isGreaterThan(0);

        // 리포트 작업이 다시 끝나면(다시 받아 적은 말) 이미 있는 HR면접 것을 면접 종류별 리포트부터 다시 만든다(까닭 PREVIOUS_INTERVIEW)
        final String firstSet = currentSet(id, "HR").getId();
        final String firstKind = currentKind(id, "HR").getId();
        autoGeneration.previousInterviewSettled(jobKey);
        await("HR면접 다시 만들기", new Callable<Boolean>() {
            @Override
            public Boolean call() {
                ExpQuestionSet now = currentSet(id, "HR");
                return Boolean.valueOf(!busy(id) && now != null && !firstSet.equals(now.getId()));
            }
        });
        assertThat(currentSet(id, "HR").getCreationCause()).isEqualTo(ExpQuestionSet.CAUSE_PREVIOUS_INTERVIEW);
        assertThat(currentKind(id, "HR").getId()).isNotEqualTo(firstKind);
        assertThat(currentKind(id, "HR").getCreationCause()).isEqualTo(ExpQuestionSet.CAUSE_PREVIOUS_INTERVIEW);
        assertThat(set(detail(admin, id), "HR").get("round").asInt()).as("사람이 다시 만든 것이 아니다").isZero();

        // HR면접을 시작했으면(잠김) 그대로 둔다
        final String secondSet = currentSet(id, "HR").getId();
        ExpInterviewSession hrRoom = new ExpInterviewSession();
        hrRoom.setInterviewId(hrKey);
        hrRoom.setSessionStatus(ExpInterviewSession.LIVE);
        hrRoom.setStartedAt(Times.now());
        hrRoom.stamp(AuditedRow.SYSTEM, Times.now());
        sessionRepository.save(hrRoom);
        autoGeneration.previousInterviewSettled(jobKey);
        assertThat(busy(id)).isFalse();
        assertThat(currentSet(id, "HR").getId()).isEqualTo(secondSet);
    }

    @Test
    void hrIsMadeAtOnceWithoutJobScheduleOrWhenHrComesFirst() throws Exception {
        final String admin = login("E1001");
        // (3) 기술면접 일정이 없는 지원자: 지금까지와 같이 바로 만든다
        final String none = applicant();
        // HR면접이 기술면접보다 먼저인 지원자도 바로 만든다
        final String hrFirst = applicant();
        LocalDateTime hrStart = Times.today().plusDays(1).atTime(10, 0);
        schedule(hrFirst, "HR", hrStart, hrStart.plusHours(1));
        schedule(hrFirst, "TECH", hrStart.plusDays(1), hrStart.plusDays(1).plusHours(1));
        // 기술면접을 하지 않은 채 예정한 끝 시각이 지난 지원자도 바로 만든다(HR면접은 오늘 늦게)
        final String missed = applicant();
        LocalDateTime now = Times.now();
        schedule(missed, "TECH", now.minusMinutes(90), now.minusMinutes(30));
        schedule(missed, "HR", now.plusMinutes(1), now.plusMinutes(2));

        for (String id : new String[] { none, hrFirst, missed }) {
            autoGeneration.attachmentsSettled(id, AuditedRow.SYSTEM);
        }
        for (String id : new String[] { none, hrFirst, missed }) {
            awaitQuestions(admin, id, "HR");
            awaitQuestions(admin, id, "TECH");
            JsonNode hr = set(detail(admin, id), "HR");
            assertThat(hr.get("waitingFor").isNull()).isTrue();
            assertThat(hr.get("previousInterview").isNull()).isTrue();
            assertThat(currentSet(id, "HR").getCreationCause()).isEqualTo(ExpQuestionSet.CAUSE_FIRST);
            assertThat(requests(id, InterviewType.PERSONALITY, "QUESTIONS")).hasSize(1);
            assertThat(requests(id, InterviewType.PERSONALITY, "QUESTIONS").get(0).getPreviousInterviews()).as("앞 면접의 결과가 없으면 보내지 않는다").isNull();
        }
    }

    /** 실시간 기능을 끈 기술면접은 AI 리포트를 만들지 않는다(SKIPPED LIVE_OFF): 면접을 끝내면 바로 HR면접 것을 만든다(실제 API 로 끝낸다: 저장된 뒤에 이어지는 자리라서). */
    @Test
    void hrIsMadeWhenJobWithoutLiveEnds() throws Exception {
        final String admin = login("E1001");
        final String id = applicant();
        LocalDateTime now = Times.now();
        final String jobKey = schedule(id, "TECH", now, now.plusHours(1));
        LocalDateTime hrStart = Times.today().plusDays(2).atTime(10, 0);
        schedule(id, "HR", hrStart, hrStart.plusHours(1));
        ExpInterviewScheduleInterviewer member = new ExpInterviewScheduleInterviewer();
        member.setInterviewId(jobKey);
        member.setUserId("E1002");
        member.stamp(AuditedRow.SYSTEM, Times.now());
        member.setFresh(true);
        interviewerRepository.save(member);
        autoGeneration.attachmentsSettled(id, AuditedRow.SYSTEM);
        awaitQuestions(admin, id, "TECH");
        assertThat(set(detail(admin, id), "HR").get("waitingFor").asText()).isEqualTo("TECH");

        String agentUrl = "/api/v1/agents/" + agent("TECH").getId();
        api(HttpMethod.PATCH, admin, agentUrl, "{\"liveEnabled\":false}").expect(200);
        try {
            String interviewer = login("E1002");
            String room = "/api/v1/rooms/"
                    + api(HttpMethod.POST, interviewer, "/api/v1/interviews/" + jobKey + "/room", null).expect(200).json.get("id").asText();
            api(HttpMethod.POST, interviewer, room + "/start", null).expect(200);
            api(HttpMethod.POST, interviewer, room + "/end", null).expect(200);
        } finally {
            api(HttpMethod.PATCH, admin, agentUrl, "{\"liveEnabled\":true}").expect(200);
        }
        assertThat(interviewReportRepository.findById(jobKey).get().getSkipReason()).isEqualTo("LIVE_OFF");
        awaitQuestions(admin, id, "HR");
        assertThat(currentSet(id, "HR").getCreationCause()).isEqualTo(ExpQuestionSet.CAUSE_FIRST);
    }

    @Test
    void settingOffMakesEverythingAtOnce() throws Exception {
        final String admin = login("E1001");
        // (4) 설정을 끄면 기술면접이 앞이어도 한꺼번에 만든다. 끝난 기술면접의 리포트가 있어도 싣지 않는다
        props.setHrAfterJob(false);
        final String id = applicant();
        LocalDateTime jobStart = Times.today().plusDays(1).atTime(10, 0);
        final String jobKey = schedule(id, "TECH", jobStart, jobStart.plusHours(1));
        schedule(id, "HR", jobStart.plusDays(1), jobStart.plusDays(1).plusHours(1));
        endInterview(jobKey);
        finishReport(jobKey);
        assertThat(busy(id)).as("리포트가 끝나도 HR면접 것을 스스로 시작하지 않는다").isFalse();
        assertThat(currentSet(id, "HR")).isNull();

        // 기술면접을 시작한 지원자라 스스로 만들지 않는다(잠김). 설정을 끈 채 사람이 HR면접을 만들면 앞 면접의 결과 없이 만든다
        api(org.springframework.http.HttpMethod.POST, admin, BASE + "/applicants/" + id + "/questions/regenerate", "{\"interviewType\":\"HR\"}")
                .expect(200);
        awaitQuestions(admin, id, "HR");
        JsonNode hr = set(detail(admin, id), "HR");
        assertThat(hr.get("waitingFor").isNull()).isTrue();
        assertThat(hr.get("previousInterview").isNull()).isTrue();
        assertThat(requests(id, InterviewType.PERSONALITY, "QUESTIONS")).hasSize(1);
        assertThat(requests(id, InterviewType.PERSONALITY, "QUESTIONS").get(0).getPreviousInterviews()).isNull();

        // 끄고 불러오면 기다리지 않는다
        final String other = applicant();
        schedule(other, "TECH", jobStart, jobStart.plusHours(1));
        schedule(other, "HR", jobStart.plusDays(1), jobStart.plusDays(1).plusHours(1));
        autoGeneration.attachmentsSettled(other, AuditedRow.SYSTEM);
        awaitQuestions(admin, other, "HR");
        awaitQuestions(admin, other, "TECH");
        assertThat(set(detail(admin, other), "HR").get("waitingFor").isNull()).isTrue();

        // 다시 켜면: 사람이 누른 "다시 만들기"는 기다리지 않고, 끝난 기술면접의 리포트를 싣는다
        props.setHrAfterJob(true);
        api(org.springframework.http.HttpMethod.POST, admin, BASE + "/applicants/" + id + "/questions/regenerate", "{\"interviewType\":\"HR\"}")
                .expect(200);
        await("사람이 다시 만든 HR면접 질문", new Callable<Boolean>() {
            @Override
            public Boolean call() {
                return Boolean.valueOf(!busy(id) && requests(id, InterviewType.PERSONALITY, "QUESTIONS").size() == 2);
            }
        });
        assertThat(requests(id, InterviewType.PERSONALITY, "QUESTIONS").get(1).getPreviousInterviews()).hasSize(1);
    }

    @Test
    void previousInterviewIsCutToTheContractLimits() {
        StringBuilder longText = new StringBuilder();
        for (int i = 0; i < 400; i++) {
            longText.append('가');
        }
        ObjectNode content = Json.object();
        content.put("headline", longText.toString());
        content.put("overallComment", "  총평  ");
        ArrayNode strengths = content.putArray("strengths");
        ArrayNode results = content.putArray("checkResults");
        for (int i = 0; i < 12; i++) {
            strengths.add(i == 1 ? "   " : "강점 " + i);
            ObjectNode r = results.addObject();
            r.put("questionTypeName", "유형");
            r.put("title", "확인할 점 " + i);
            r.put("status", "PARTIAL");
            r.put("finding", longText.toString());
            r.put("quote", "지원자의 말");
            r.putArray("seqs").add(3);
        }
        content.putArray("qaHighlights").addObject().put("question", "받아 적은 질문");
        ExpPreviousInterviews.Found found = new ExpPreviousInterviews.Found();
        found.interviewType = "TECH";
        found.interviewTypeName = "기술면접";
        found.content = content;

        AgentDtos.PreviousInterviewPart p = ExpPreviousInterviews.part(found);
        assertThat(p.getHeadline()).hasSize(300);
        assertThat(p.getOverallComment()).isEqualTo("총평");
        assertThat(p.getStrengths()).containsExactly("강점 0", "강점 2", "강점 3", "강점 4", "강점 5");
        assertThat(p.getConcerns()).isEmpty();
        assertThat(p.getNextRoundChecks()).isEmpty();
        assertThat(p.getCheckResults()).hasSize(10);
        assertThat(p.getCheckResults().get(0).getTitle()).isEqualTo("확인할 점 0");
        assertThat(p.getCheckResults().get(0).getStatus()).isEqualTo("PARTIAL");
        assertThat(p.getCheckResults().get(0).getFinding()).hasSize(300);
        // 받아 적은 대화(지원자의 말 · 발화 번호 · 질의응답)는 옮기지 않는다
        String sent = Json.toTree(p).toString();
        assertThat(sent).doesNotContain("지원자의 말").doesNotContain("받아 적은 질문").doesNotContain("seqs");
    }
}
