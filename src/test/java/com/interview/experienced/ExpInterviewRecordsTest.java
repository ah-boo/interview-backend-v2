package com.interview.experienced;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;

import com.fasterxml.jackson.databind.JsonNode;
import com.interview.common.Times;
import com.interview.support.ApiTestSupport;

/**
 * 경력 면접 중 · 뒤의 기록이 새 표(면접 방 · 받아 적은 말 · 꼬리 질문 추천 · 채택 · 메모 · AI 리포트)에 남는지,
 * 면접 평가(내 평가)를 리포트 항목마다 적고 나만 보는지 본다.
 * 다른 테스트가 쓰는 지원자(EX-2026-0004)와 메일 테스트가 고르는 면접(오늘의 첫 면접)을 피해, 오늘의 마지막 시작 전 면접을 쓴다.
 */
class ExpInterviewRecordsTest extends ApiTestSupport {

    private static final String BASE = "/api/v1/experienced";
    private static final String MY = "/api/v1/me/experienced/interviews/";
    private static final String TAKEN = "EX-2026-0004";

    @Autowired
    private ExpInterviewLinkRepository linkRepository;
    @Autowired
    private ExpInterviewScheduleRepository scheduleRepository;
    @Autowired
    private ExpInterviewSessionRepository sessionRepository;
    @Autowired
    private ExpInterviewUtteranceRepository utteranceRepository;
    @Autowired
    private ExpFollowUpRecommendationRepository recommendationRepository;
    @Autowired
    private ExpFollowUpAdoptionRepository adoptionRepository;
    @Autowired
    private ExpInterviewerMemoRepository memoRepository;
    @Autowired
    private ExpInterviewReportRepository reportRepository;
    @Autowired
    private ExpInterviewEvaluationRepository evaluationRepository;

    private static String utterance(int seq, String speaker, String method, String text, Long questionId) {
        return "{\"seq\":" + seq + ",\"speaker\":\"" + speaker + "\",\"speakerMethod\":\"" + method + "\",\"rawText\":\"" + text
                + "\",\"refinedText\":\"" + text + "\",\"startMs\":" + (seq * 1000) + ",\"endMs\":" + (seq * 1000 + 900)
                + ",\"matchedQuestionId\":" + questionId + "}";
    }

    private List<ExpInterviewUtterance> active(String sessionId) {
        List<ExpInterviewUtterance> out = new ArrayList<ExpInterviewUtterance>();
        for (ExpInterviewUtterance u : utteranceRepository.findByInterviewSessionIdOrderBySequenceNumberAsc(sessionId)) {
            if (!u.isDeleted()) {
                out.add(u);
            }
        }
        return out;
    }

    @Test
    void roomTranscriptFollowUpsMemoAndReportAreRecordedInTheNewTables() throws Exception {
        final String admin = login("E1001");
        api(HttpMethod.POST, admin, BASE + "/applicant-sync", null).expect(200);
        JsonNode mine = null;
        for (JsonNode x : apiGet(admin, BASE + "/schedule?date=" + Times.today()).expect(200).json.get("items")) {
            if (!TAKEN.equals(x.get("applicant").get("applicantId").asText()) && "SCHEDULED".equals(x.get("status").asText())
                    && x.get("interviewId").isNumber() && x.get("interviewers").size() > 1) {
                mine = x;
            }
        }
        Assumptions.assumeTrue(mine != null, "아직 시작 전인 오늘의 면접이 있을 때만 본다");
        final long interviewId = mine.get("interviewId").asLong();
        final String memberNo = mine.get("interviewers").get(0).get("employeeNo").asText();
        final String otherNo = mine.get("interviewers").get(1).get("employeeNo").asText();
        final String member = login(memberNo);
        final String other = login(otherNo);
        // 새 표는 우리가 만든 면접 키(EIV…)로 잇는다
        final String number = scheduleRepository.findByScheduleNumber(linkRepository.findByInterviewId(interviewId).get().getSourceInterviewId()).get().getInterviewId();
        final String reportUrl = BASE + "/reports/" + interviewId;

        // 끝나기 전에는 평가를 적을 수 없다
        assertThat(api(HttpMethod.PUT, member, MY + interviewId + "/evaluation", "{\"items\":[]}").expect(409).json.get("code").asText())
                .isEqualTo("EVAL_NOT_DONE");
        assertThat(apiGet(member, MY + interviewId).expect(200).json.get("myEvaluation").isNull()).isTrue();

        // 내 메모: 방을 열기 전에도 적는다. 새 표에 (면접ID, 사번)으로 남는다
        api(HttpMethod.PUT, member, "/api/v1/interviews/" + interviewId + "/my-memo", "{\"memo\":\"직무 경험을 더 물어볼 것\"}").expect(200);
        ExpInterviewerMemo memo = memoRepository.findById(new ExpInterviewerMemoKey(number, memberNo)).get();
        assertThat(memo.getMemoText()).isEqualTo("직무 경험을 더 물어볼 것");
        assertThat(memo.getCreatedBy()).isEqualTo(memberNo);
        api(HttpMethod.PUT, member, "/api/v1/interviews/" + interviewId + "/my-memo", "{\"memo\":\"\"}").expect(200);
        assertThat(memoRepository.findById(new ExpInterviewerMemoKey(number, memberNo)).get().getMemoText()).isNull();

        // 면접 방: 만들면 CREATED, 시작하면 LIVE
        long roomId = api(HttpMethod.POST, member, "/api/v1/interviews/" + interviewId + "/room", null).expect(200).json.get("id").asLong();
        ExpInterviewSession session = sessionRepository.findFirstByInterviewIdAndDeletedFalse(number).get();
        assertThat(session.getId()).matches("ERM[0-9]{16}");
        assertThat(session.getSessionStatus()).isEqualTo(ExpInterviewSession.CREATED);
        api(HttpMethod.POST, member, "/api/v1/rooms/" + roomId + "/start", null).expect(200);
        session = sessionRepository.findFirstByInterviewIdAndDeletedFalse(number).get();
        assertThat(session.getSessionStatus()).isEqualTo(ExpInterviewSession.LIVE);
        assertThat(session.getStartedAt()).isNotNull();
        final String sessionId = session.getId();

        // 받아 적은 말과 꼬리 질문 추천(Agent 콜백), 채택(면접위원)
        JsonNode questions = apiGet(member, "/api/v1/interviews/" + interviewId + "/questions").expect(200).json.get("items");
        Long firstQuestionId = questions.size() == 0 ? null : Long.valueOf(questions.get(0).get("id").asLong());
        internal(HttpMethod.POST, "/internal/v1/rooms/" + roomId + "/utterances", "{\"items\":["
                + utterance(1, "INTERVIEWER", "QUESTION_MATCH", "첫 질문입니다", firstQuestionId) + ","
                + utterance(2, "CANDIDATE", "LLM", "첫 답변입니다", null) + ","
                + utterance(3, "INTERVIEWER", "LLM", "둘째 질문입니다", null) + "]}").expect(200);
        internal(HttpMethod.POST, "/internal/v1/rooms/" + roomId + "/follow-ups",
                "{\"basedOnSeq\":2,\"items\":[{\"clientId\":\"f-2-1\",\"text\":\"그때 가장 어려웠던 점은 무엇이었나요?\",\"rationale\":\"구체화\",\"origin\":\"ANSWER\"}]}")
                        .expect(200);
        long followUpId = apiGet(member, "/api/v1/rooms/" + roomId + "/follow-ups").expect(200).json.get("items").get(0).get("id").asLong();
        // 채택한 방법을 함께 보낸다(없으면 CLICK). 모르는 값은 400
        assertThat(api(HttpMethod.POST, member, "/api/v1/follow-ups/" + followUpId + "/use", "{\"method\":\"NOPE\"}").expect(400).json.get("code")
                .asText()).isEqualTo("VALIDATION_FAILED");
        api(HttpMethod.POST, member, "/api/v1/follow-ups/" + followUpId + "/use", "{\"method\":\"SPOKEN\"}").expect(200);

        List<ExpFollowUpRecommendation> recommended = recommendationRepository.findByInterviewSessionIdOrderByIdAsc(sessionId);
        assertThat(recommended).hasSize(1);
        ExpFollowUpRecommendation rec = recommended.get(0);
        assertThat(rec.getId()).matches("EFR[0-9]{16}");
        assertThat(rec.getAgentRecommendationKey()).isEqualTo("f-2-1");
        assertThat(rec.getOriginKind()).isEqualTo(ExpFollowUpRecommendation.ANSWER);
        assertThat(rec.getPreparedQuestionId()).isNull();
        List<ExpInterviewUtterance> lines = active(sessionId);
        assertThat(lines).hasSize(3);
        assertThat(lines.get(0).getId()).matches("EUT[0-9]{16}");
        assertThat(lines.get(0).getSpeaker()).isEqualTo("INTERVIEWER");
        assertThat(lines.get(1).getRawText()).isEqualTo("첫 답변입니다");
        assertThat(rec.getUtteranceId()).isEqualTo(lines.get(1).getId());
        if (firstQuestionId != null) {
            // 면접 방의 질문 번호(숫자)는 새 표의 질문 ID 로 바뀌어 남는다
            assertThat(lines.get(0).getQuestionId()).matches("EQI[0-9]{16}");
            assertThat(rec.getQuestionId()).isEqualTo(lines.get(0).getQuestionId());
        }
        // 채택은 누른 사람의 것이다
        List<ExpFollowUpAdoption> adopted = adoptionRepository.findByRecommendationIdIn(Collections.singletonList(rec.getId()));
        assertThat(adopted).hasSize(1);
        assertThat(adopted.get(0).getEmployeeNumber()).isEqualTo(memberNo);
        assertThat(adopted.get(0).getAdoptionMethod()).as("말로 물어 저절로 채택").isEqualTo(ExpFollowUpAdoption.SPOKEN);

        // 끝내면 방은 ENDED(끝낸 사람의 사번), AI 리포트 줄이 생긴다
        api(HttpMethod.POST, member, "/api/v1/rooms/" + roomId + "/end", null).expect(200);
        session = sessionRepository.findFirstByInterviewIdAndDeletedFalse(number).get();
        assertThat(session.getSessionStatus()).isEqualTo(ExpInterviewSession.ENDED);
        assertThat(session.getEndedBy()).isEqualTo(memberNo);
        assertThat(session.getEndedAt()).isNotNull();
        assertThat(reportRepository.findById(number).isPresent()).isTrue();
        await("AI 리포트", new Callable<Boolean>() {
            @Override
            public Boolean call() throws Exception {
                return "SUCCEEDED".equals(apiGet(admin, reportUrl).expect(200).json.get("report").get("status").asText());
            }
        });
        ExpInterviewReport report = reportRepository.findById(number).get();
        assertThat(report.getReportStatus()).isEqualTo(ExpInterviewReport.SUCCEEDED);
        assertThat(report.getContent()).isNotNull();
        assertThat(report.getGeneratedAt()).isNotNull();
        assertThat(report.getAttemptCount().intValue()).isEqualTo(1);
        assertThat(report.getSkipReason()).isNull();
        JsonNode shown = apiGet(admin, reportUrl).expect(200).json;
        assertThat(shown.get("report").get("content").get("headline").asText()).isEqualTo(report.getContent().path("headline").asText(""));
        assertThat(shown.get("report").get("doneAt").isNull()).isFalse();
        // 메일 설정이 꺼져 있으면 메일 줄은 생기지 않는다
        assertThat(shown.get("mails").get(0).get("status").asText()).isEqualTo("SKIPPED");

        // 다시 받아 적은 전사가 오면 순번으로 고치고, 남는 줄은 지움 표시한다. 받아 적은 모델이 방에 남는다
        String refined = "{\"sttModel\":\"whisper-large-v3\",\"items\":[" + utterance(1, "CANDIDATE", "LLM", "다시 받아 적은 답변입니다", null) + "]}";
        internal(HttpMethod.PUT, "/internal/v1/rooms/" + roomId + "/refined-transcript", refined).expect(200);
        await("다시 받아 적은 전사", new Callable<Boolean>() {
            @Override
            public Boolean call() {
                return "whisper-large-v3".equals(sessionRepository.findFirstByInterviewIdAndDeletedFalse(number).get().getSpeechRecognitionModelName());
            }
        });
        lines = active(sessionId);
        assertThat(lines).hasSize(1);
        assertThat(lines.get(0).getRawText()).isEqualTo("다시 받아 적은 답변입니다");
        assertThat(lines.get(0).getSpeaker()).isEqualTo("CANDIDATE");
        assertThat(utteranceRepository.findByInterviewSessionIdOrderBySequenceNumberAsc(sessionId)).hasSize(3);
        await("다시 받아 적은 전사로 만든 리포트", new Callable<Boolean>() {
            @Override
            public Boolean call() throws Exception {
                return "REFINED".equals(apiGet(admin, "/api/v1/interviews/" + interviewId + "/report").json.path("basis").asText())
                        && "SUCCEEDED".equals(apiGet(admin, reportUrl).expect(200).json.get("report").get("status").asText());
            }
        });

        // 면접 평가: 리포트 항목마다 적고, 적은 나만 본다
        JsonNode my = apiGet(member, MY + interviewId).expect(200).json;
        JsonNode items = my.get("myEvaluation").get("items");
        assertThat(my.get("myEvaluation").get("savedAt").isNull()).isTrue();
        assertThat(items.size()).as("그 면접 종류의 리포트 항목").isGreaterThan(0);
        String itemId = items.get(0).get("itemId").asText();
        assertThat(itemId).matches("RPI[0-9]{16}");
        String url = MY + interviewId + "/evaluation";
        JsonNode saved = api(HttpMethod.PUT, member, url, "{\"items\":[{\"itemId\":\"" + itemId + "\",\"result\":\"  근거를 들어 설명했다  \"},"
                + "{\"itemId\":\"RPI0000000000000000\",\"result\":\"없는 항목\"}]}").expect(200).json;
        assertThat(saved.get("myEvaluation").get("items").get(0).get("result").asText()).isEqualTo("근거를 들어 설명했다");
        assertThat(saved.get("myEvaluation").get("savedAt").isNull()).isFalse();
        assertThat(saved.get("myEvaluation").get("past").size()).isZero();
        List<ExpInterviewEvaluation> rows = evaluationRepository.findByInterviewIdAndEmployeeNumber(number, memberNo);
        assertThat(rows).hasSize(1);
        assertThat(rows.get(0).getReportItemName()).isEqualTo(items.get(0).get("name").asText());
        assertThat(rows.get(0).getReportItemSortOrder().intValue()).isEqualTo(1);
        // 다른 면접위원과 관리자에게는 보이지 않는다
        assertThat(apiGet(other, MY + interviewId).expect(200).json.get("myEvaluation").get("items").get(0).get("result").asText()).isEmpty();
        assertThat(apiGet(admin, reportUrl).expect(200).text).doesNotContain("근거를 들어 설명했다");
        assertThat(apiGet(admin, MY + interviewId).expect(404).json.get("code").asText()).isEqualTo("MY_INTERVIEW_NOT_FOUND");
        // 1,000자를 넘으면 저장하지 않는다
        StringBuilder tooLong = new StringBuilder();
        for (int i = 0; i < 1001; i++) {
            tooLong.append('가');
        }
        assertThat(api(HttpMethod.PUT, member, url, "{\"items\":[{\"itemId\":\"" + itemId + "\",\"result\":\"" + tooLong + "\"}]}").expect(400).json
                .get("code").asText()).isEqualTo("EVAL_TOO_LONG");
        // 다 지우면 지움 표시하고, 다시 적으면 되살린다
        JsonNode cleared = api(HttpMethod.PUT, member, url, "{\"items\":[{\"itemId\":\"" + itemId + "\",\"result\":\"\"}]}").expect(200).json;
        assertThat(cleared.get("myEvaluation").get("items").get(0).get("result").asText()).isEmpty();
        assertThat(evaluationRepository.findByInterviewIdAndEmployeeNumber(number, memberNo).get(0).isDeleted()).isTrue();
        api(HttpMethod.PUT, member, url, "{\"items\":[{\"itemId\":\"" + itemId + "\",\"result\":\"다시 적었다\"}]}").expect(200);
        rows = evaluationRepository.findByInterviewIdAndEmployeeNumber(number, memberNo);
        assertThat(rows).hasSize(1);
        assertThat(rows.get(0).isDeleted()).isFalse();
        assertThat(rows.get(0).getEvaluationText()).isEqualTo("다시 적었다");
    }
}
