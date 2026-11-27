package com.interview.question;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;

import com.fasterxml.jackson.databind.JsonNode;
import com.interview.agent.dto.AgentDtos;
import com.interview.briefing.BriefingService;
import com.interview.briefing.BriefingTarget;
import com.interview.candidate.ApplicantType;
import com.interview.candidate.Candidate;
import com.interview.interview.LiveProperties;
import com.interview.recruitment.Track;
import com.interview.support.FixtureTestSupport;

/**
 * 질문 응답에 더한 값: fallback(대체 질문인가. Agent 응답에 오면 받고 없으면 false),
 * expected(예상 꼬리 질문인가. 질문을 만들 때 미리 붙여 둔 꼬리 질문이면 true).
 */
class QuestionFallbackTest extends FixtureTestSupport {

    @Autowired
    private BriefingService briefingService;

    @Autowired
    private QuestionRepository questionRepository;

    @Autowired
    private LiveProperties liveProps;

    private boolean newGradLiveBefore;

    /** 신입은 실시간 기능을 쓰지 않는 기본 설정에서 본다(그래야 예상 꼬리 질문을 만든다). 끝나면 되돌린다. */
    @BeforeEach
    void useDefaults() {
        newGradLiveBefore = liveProps.isNewGradEnabled();
        liveProps.setNewGradEnabled(false);
    }

    @AfterEach
    void restore() {
        liveProps.setNewGradEnabled(newGradLiveBefore);
    }

    @Test
    void fallbackComesFromTheAgentResponse() throws Exception {
        String admin = login("E1001");
        long interviewId = newInterviewOf(admin, "FALLBACK-1");

        // Agent 응답의 모양: fallback 이 오면 받고, 없으면 false.
        AgentDtos.BriefingResponse response = objectMapper.readValue("{\"model\":\"test-model\",\"questions\":["
                + "{\"source\":\"RESUME\",\"category\":\"경험\",\"text\":\"대체 질문입니다.\",\"intent\":\"확인\",\"fallback\":true},"
                + "{\"source\":\"JD\",\"category\":\"직무\",\"text\":\"AI가 만든 질문입니다.\",\"intent\":\"확인\",\"fallback\":false},"
                + "{\"source\":\"JD\",\"category\":\"직무\",\"text\":\"표시가 없는 질문입니다.\",\"intent\":\"확인\","
                + "\"followUps\":[\"미리 붙인 예상 꼬리 질문입니다.\"]}]}", AgentDtos.BriefingResponse.class);
        assertThat(response.getQuestions().get(0).isFallback()).isTrue();
        assertThat(response.getQuestions().get(2).isFallback()).isFalse();

        // 사전 리포트 결과에서 질문을 만드는 기존 경로로 저장한다.
        briefingService.saveResult(interviewId, response, null, BriefingTarget.QUESTIONS);

        JsonNode items = apiGet(admin, "/api/v1/interviews/" + interviewId + "/questions").expect(200).json.get("items");
        assertThat(items).hasSize(4);
        assertThat(byText(items, "대체 질문입니다.").get("fallback").asBoolean()).isTrue();
        assertThat(byText(items, "대체 질문입니다.").get("expected").asBoolean()).isFalse();
        assertThat(byText(items, "AI가 만든 질문입니다.").get("fallback").asBoolean()).isFalse();
        assertThat(byText(items, "표시가 없는 질문입니다.").get("fallback").asBoolean()).isFalse();
        assertThat(byText(items, "표시가 없는 질문입니다.").get("expected").asBoolean()).isFalse();

        // 미리 붙인 예상 꼬리 질문: expected = true, fallback = false, 부모는 그 질문.
        JsonNode predicted = byText(items, "미리 붙인 예상 꼬리 질문입니다.");
        assertThat(predicted.get("expected").asBoolean()).isTrue();
        assertThat(predicted.get("fallback").asBoolean()).isFalse();
        assertThat(predicted.get("parentQuestionId").asLong()).isEqualTo(byText(items, "표시가 없는 질문입니다.").get("id").asLong());

        // 직접 더한 질문은 둘 다 false.
        JsonNode manual = api(HttpMethod.POST, admin, "/api/v1/interviews/" + interviewId + "/questions",
                "{\"text\":\"직접 더한 질문\",\"category\":\"기타\"}").expect(200).json;
        assertThat(manual.get("fallback").asBoolean()).isFalse();
        assertThat(manual.get("expected").asBoolean()).isFalse();

        // 고쳐도 표시는 그대로 온다.
        JsonNode patched = api(HttpMethod.PATCH, admin, "/api/v1/questions/" + byText(items, "대체 질문입니다.").get("id").asLong(),
                "{\"asked\":true}").expect(200).json;
        assertThat(patched.get("fallback").asBoolean()).isTrue();
    }

    @Test
    void generatedBriefingMarksPredictedFollowUpsAsExpected() throws Exception {
        String admin = login("E1001");
        long interviewId = newInterviewOf(admin, "FALLBACK-2");
        generateBriefing(admin, interviewId);

        // Fake Agent 는 fallback 을 보내지 않는다: 모두 false. 예상 꼬리 질문만 expected = true.
        int expected = 0;
        int prepared = 0;
        for (JsonNode q : apiGet(admin, "/api/v1/interviews/" + interviewId + "/questions").expect(200).json.get("items")) {
            assertThat(q.get("fallback").asBoolean()).isFalse();
            boolean predicted = "FOLLOW_UP".equals(q.get("source").asText()) && !q.get("parentQuestionId").isNull();
            assertThat(q.get("expected").asBoolean()).isEqualTo(predicted);
            if (predicted) {
                expected++;
            } else {
                prepared++;
            }
        }
        assertThat(prepared).isGreaterThan(0);
        assertThat(expected).isEqualTo(prepared * 3);
    }

    @Test
    void rowSavedBeforeTheColumnExistedIsNotFallback() throws Exception {
        String admin = login("E1001");
        long interviewId = newInterviewOf(admin, "FALLBACK-3");
        long questionId = api(HttpMethod.POST, admin, "/api/v1/interviews/" + interviewId + "/questions", "{\"text\":\"예전 질문\"}")
                .expect(200).json.get("id").asLong();

        // 칸이 생기기 전에 저장된 줄은 값이 없다(null). 응답에서는 false.
        assertThat(questionRepository.findById(questionId).get().isFallback()).isFalse();
        JsonNode items = apiGet(admin, "/api/v1/interviews/" + interviewId + "/questions").expect(200).json.get("items");
        assertThat(byText(items, "예전 질문").get("fallback").asBoolean()).isFalse();
    }

    private long newInterviewOf(String admin, String applicantNo) throws Exception {
        String jobTitle = "대체질문검증직무 " + applicantNo;
        long recruitmentId = newRecruitment(admin, Track.NEW_GRAD, jobTitle);
        Candidate candidate = newCandidate(recruitmentId, Track.NEW_GRAD, applicantNo, jobTitle, ApplicantType.OPEN);
        return newInterview(admin, candidate.getId(), "JOB", "E1002");
    }

    private static JsonNode byText(JsonNode items, String text) {
        for (JsonNode q : items) {
            if (text.equals(q.get("text").asText())) {
                return q;
            }
        }
        throw new AssertionError("질문이 없습니다: " + text);
    }
}
