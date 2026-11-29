package com.interview.adminstats;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.interview.candidate.Candidate;
import com.interview.candidate.CandidateRepository;
import com.interview.common.Times;
import com.interview.common.json.Json;
import com.interview.evaluation.AiEvaluation;
import com.interview.evaluation.AiEvaluationRepository;
import com.interview.evaluation.InterviewerEvaluation;
import com.interview.evaluation.InterviewerEvaluationRepository;
import com.interview.interview.Interview;
import com.interview.interview.InterviewRepository;
import com.interview.interview.InterviewService;
import com.interview.interview.InterviewStatus;
import com.interview.interview.InterviewType;
import com.interview.recruitment.Track;
import com.interview.support.ApiTestSupport;
import com.interview.user.UserAccountRepository;

/**
 * 같은 코드의 평가 항목이 면접 유형마다 다른 항목일 때 한 줄로 합치지 않는지(2026-11-29 검토).
 * 견본의 COMMUNICATION 은 신입 직무에서는 "전달력", 인성에서는 "소통"이다.
 *
 * 데이터: 새 신입 채용에 직무 면접 1건과 인성 면접 1건. 면접위원 E1002 가 COMMUNICATION 을 직무 2점, 인성 4점으로 제출했고
 * AI 는 직무 3점, 인성 5점을 냈다. 직무 면접에는 LOGIC(4점, AI 4점)도 있다(코드가 겹치지 않는 항목).
 * 테스트가 넣은 면접 · 평가 · 지원자는 끝나면 지운다.
 */
class CriterionGroupingTest extends ApiTestSupport {

    @Autowired
    private UserAccountRepository userRepository;
    @Autowired
    private CandidateRepository candidateRepository;
    @Autowired
    private InterviewRepository interviewRepository;
    @Autowired
    private InterviewerEvaluationRepository evaluationRepository;
    @Autowired
    private AiEvaluationRepository aiEvaluationRepository;

    private String admin;
    private long recruitmentId;
    private long interviewer;
    private final List<Candidate> candidates = new ArrayList<Candidate>();
    private final List<Interview> interviews = new ArrayList<Interview>();
    private final List<InterviewerEvaluation> evaluations = new ArrayList<InterviewerEvaluation>();
    private final List<AiEvaluation> aiEvaluations = new ArrayList<AiEvaluation>();

    @BeforeEach
    void setUp() throws Exception {
        admin = login("E1001");
        recruitmentId = api(HttpMethod.POST, admin, "/api/v1/recruitments", "{\"title\":\"항목 묶기 테스트\",\"track\":\"NEW_GRAD\"}")
                .expect(200).json.get("id").asLong();
        interviewer = userRepository.findByEmployeeNo("E1002").get().getId();
        Interview job = interview("CG-1", InterviewType.JOB);
        Interview personality = interview("CG-2", InterviewType.PERSONALITY);
        evaluation(job, scores("COMMUNICATION", 2, "LOGIC", 4));
        evaluation(personality, scores("COMMUNICATION", 4, null, 0));
        aiEvaluation(job, scores("COMMUNICATION", 3, "LOGIC", 4));
        aiEvaluation(personality, scores("COMMUNICATION", 5, null, 0));
    }

    @AfterEach
    void cleanUp() {
        aiEvaluationRepository.deleteAll(aiEvaluations);
        evaluationRepository.deleteAll(evaluations);
        interviewRepository.deleteAll(interviews);
        candidateRepository.deleteAll(candidates);
        aiEvaluations.clear();
        evaluations.clear();
        interviews.clear();
        candidates.clear();
    }

    @Test
    void qualityKeepsSameCodeOfDifferentInterviewTypesApart() throws Exception {
        JsonNode rows = apiGet(admin, "/api/v1/admin/quality?recruitmentId=" + recruitmentId).expect(200).json.get("scoreGap")
                .get("byCriterion");
        // 코드 순서, 같은 코드 안에서는 직무 → 인성. 같은 코드가 두 줄이면 이름 뒤에 면접 유형이 붙는다.
        assertThat(rows).hasSize(3);
        assertThat(rows.get(0).get("criterionCode").asText()).isEqualTo("COMMUNICATION");
        assertThat(rows.get(0).get("criterionName").asText()).isEqualTo("전달력 (직무)");
        assertThat(rows.get(0).get("comparedCount").asInt()).isEqualTo(1);
        assertThat(rows.get(0).get("aiMean").asDouble()).isEqualTo(3.0);
        assertThat(rows.get(0).get("interviewerMean").asDouble()).isEqualTo(2.0);
        assertThat(rows.get(1).get("criterionCode").asText()).isEqualTo("COMMUNICATION");
        assertThat(rows.get(1).get("criterionName").asText()).isEqualTo("소통 (인성)");
        assertThat(rows.get(1).get("comparedCount").asInt()).isEqualTo(1);
        assertThat(rows.get(1).get("aiMean").asDouble()).isEqualTo(5.0);
        assertThat(rows.get(1).get("interviewerMean").asDouble()).isEqualTo(4.0);
        // 코드가 겹치지 않는 항목은 이름 그대로다.
        assertThat(rows.get(2).get("criterionCode").asText()).isEqualTo("LOGIC");
        assertThat(rows.get(2).get("criterionName").asText()).isEqualTo("논리성");
    }

    @Test
    void interviewerStatsKeepsSameCodeOfDifferentInterviewTypesApart() throws Exception {
        JsonNode items = apiGet(admin, "/api/v1/admin/interviewer-stats?recruitmentId=" + recruitmentId).expect(200).json
                .get("items");
        assertThat(items).hasSize(1);
        assertThat(items.get(0).get("interviewer").get("id").asLong()).isEqualTo(interviewer);
        JsonNode rows = items.get(0).get("byCriterion");
        assertThat(rows).hasSize(3);
        assertThat(rows.get(0).get("criterionCode").asText()).isEqualTo("COMMUNICATION");
        assertThat(rows.get(0).get("criterionName").asText()).isEqualTo("전달력 (직무)");
        assertThat(rows.get(0).get("meanScore").asDouble()).isEqualTo(2.0);
        assertThat(rows.get(1).get("criterionCode").asText()).isEqualTo("COMMUNICATION");
        assertThat(rows.get(1).get("criterionName").asText()).isEqualTo("소통 (인성)");
        assertThat(rows.get(1).get("meanScore").asDouble()).isEqualTo(4.0);
        assertThat(rows.get(2).get("criterionCode").asText()).isEqualTo("LOGIC");
        assertThat(rows.get(2).get("criterionName").asText()).isEqualTo("논리성");
        assertThat(rows.get(2).get("meanScore").asDouble()).isEqualTo(4.0);
    }

    // ---- 데이터 만들기 ----

    private Interview interview(String applicantNo, InterviewType type) {
        Candidate c = new Candidate();
        c.setRecruitmentId(recruitmentId);
        c.setApplicantNo(applicantNo);
        c.setName("항목" + applicantNo);
        c.setTrack(Track.NEW_GRAD);
        c.setJobCode("SW");
        c.setJobTitle("SW개발");
        c.setCreatedAt(Times.now());
        candidates.add(candidateRepository.save(c));
        Interview i = InterviewService.newInterview(c, type, 1);
        i.setStatus(InterviewStatus.DONE);
        i.setScheduledAt(Times.now().minusDays(1));
        i = interviewRepository.save(i);
        interviews.add(i);
        return i;
    }

    private void evaluation(Interview i, ArrayNode scores) {
        InterviewerEvaluation e = new InterviewerEvaluation();
        e.setInterviewId(i.getId());
        e.setUserId(interviewer);
        e.setScores(scores);
        e.setSubmitted(true);
        evaluations.add(evaluationRepository.save(e));
    }

    private void aiEvaluation(Interview i, ArrayNode scores) {
        AiEvaluation ai = new AiEvaluation();
        ai.setInterviewId(i.getId());
        ai.setGeneratedAt(Times.now());
        ai.setScores(scores);
        aiEvaluations.add(aiEvaluationRepository.save(ai));
    }

    /** 항목 하나 또는 둘의 점수. 둘째 코드가 null 이면 하나만 넣는다. */
    private static ArrayNode scores(String code1, int score1, String code2, int score2) {
        ArrayNode array = Json.array();
        array.addObject().put("criterionCode", code1).put("score", score1);
        if (code2 != null) {
            array.addObject().put("criterionCode", code2).put("score", score2);
        }
        return array;
    }
}
