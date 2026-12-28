package com.interview.agent;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.interview.agent.dto.AgentDtos;
import com.interview.agent.dto.NewGradAgentDtos;
import com.interview.agent.dto.ReportBasis;
import com.interview.agent.dto.ReportDetail;
import com.interview.agentconfig.dto.Track;
import com.interview.auth.service.AppSecurityProperties;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;

/** HttpAgentClient 가 API 명세 4장대로 부르는지(경로, X-Internal-Key, 본문 모양, 오류 변환)를 가짜 HTTP 서버로 확인한다. */
class HttpAgentClientTest {

    private HttpServer server;
    private HttpAgentClient client;
    private final Map<String, String> receivedBody = new ConcurrentHashMap<String, String>();
    private final Map<String, String> receivedKey = new ConcurrentHashMap<String, String>();

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        respond("/health", 200, "{\"status\":\"UP\",\"llm\":\"fake\",\"stt\":\"fake\"}");
        respond("/internal/v1/reports", 500, "{\"code\":\"MODEL_FAILED\",\"message\":\"모델이 응답하지 않습니다.\",\"details\":{}}");
        respond("/internal/v1/rooms/ERM2026120600000001/finalize", 202, "{\"flushed\":true,\"postSttScheduled\":true,\"audioRetention\":\"MEMORY_ONLY\"}");
        server.start();
        client = newClient("http://127.0.0.1:" + server.getAddress().getPort());
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    @Test
    void readsStatsAndIgnoresUnknownFields() {
        respond("/internal/v1/stats", 200, "{\"instanceId\":\"a1\",\"rooms\":1,\"postSttRunning\":0,\"outboxPending\":0,"
                + "\"providers\":{\"stt.live\":{\"impl\":\"fake\",\"calls\":18,\"failures\":0,\"waiting\":2,\"health\":\"OK\",\"extra\":1}},"
                + "\"roomStats\":[{\"roomId\":5,\"queueDepth\":3,\"maxQueueDepth\":4,\"utterances\":9,\"droppedChunks\":1,"
                + "\"audioConnected\":true,\"newField\":\"x\"}]}");
        // 모르는 필드에 엄격한 ObjectMapper 로도 읽혀야 한다(Agent 가 필드를 늘려도 깨지지 않게).
        AgentProperties props = new AgentProperties();
        props.setBaseUrl("http://127.0.0.1:" + server.getAddress().getPort());
        HttpAgentClient strict = new HttpAgentClient(props, new AppSecurityProperties(), new ObjectMapper());

        AgentDtos.StatsResponse stats = strict.stats();

        assertThat(receivedKey.get("/internal/v1/stats")).isEqualTo("dev-internal-key");
        assertThat(stats.getRooms()).isEqualTo(1);
        assertThat(stats.getProviders().get("stt.live").getWaiting()).isEqualTo(2);
        assertThat(stats.getProviders().get("stt.live").getHealth()).isEqualTo("OK");
        assertThat(stats.getRoomStats()).hasSize(1);
        assertThat(stats.getRoomStats().get(0).getRoomId()).isEqualTo(5L);
        assertThat(stats.getRoomStats().get(0).getDroppedChunks()).isEqualTo(1);
        assertThat(stats.getRoomStats().get(0).getAudioConnected()).isTrue();
    }

    @Test
    void callsAgentAsTheContractSays() {
        assertThat(client.isUp()).isTrue();

        // /health 에 llmStatus·sttStatus 가 없으면 null 이다.
        assertThat(client.health().isUp()).isTrue();
        assertThat(client.health().getLlmStatus()).isNull();

        AgentDtos.FinalizeResponse finalized = client.finalizeRoom("ERM2026120600000001", true);
        assertThat(finalized.isPostSttScheduled()).isTrue();
        assertThat(receivedBody.get("/internal/v1/rooms/ERM2026120600000001/finalize")).contains("\"postStt\":true");
        assertThat(receivedKey.get("/internal/v1/rooms/ERM2026120600000001/finalize")).isEqualTo("dev-internal-key");
    }

    @Test
    void healthCarriesLlmAndSttStatusWhenAgentSendsThem() {
        respond("/health", 200, "{\"status\":\"UP\",\"llm\":\"fake\",\"stt\":\"fake\",\"llmStatus\":\"DEGRADED\",\"sttStatus\":\"OK\"}");
        AgentDtos.Health health = client.health();
        assertThat(health.isUp()).isTrue();
        assertThat(health.getLlmStatus()).isEqualTo("DEGRADED");
        assertThat(health.getSttStatus()).isEqualTo("OK");
    }

    /** 새 Agent 의 신입 사전 리포트(API 명세 18.2): snake_case 로 보내고 읽는다. 키는 X-API-Key 로도 간다. */
    @Test
    void newGradPreReportSpeaksSnakeCase() {
        respond("/new_grad/pre_report", 200, "{\"applicant_id\":\"NGR2026120500000001:NG-0001\",\"reports\":[{\"interview_type\":\"JOB\","
                + "\"generation_key\":{\"applicant_type\":\"NEW_GRAD\"},\"used_jd\":true,"
                + "\"key_careers\":[{\"title\":\"캡스톤\",\"summary\":\"팀장\",\"evidence\":[{\"source\":\"대내외활동\",\"quote\":\"글\"}]}],"
                + "\"verification_items\":[{\"question_type_code\":\"QTP1\",\"issue\":\"역할\",\"reason\":\"범위\",\"priority\":2,\"evidence\":[]}]}]}");
        com.interview.agent.dto.NewGradAgentDtos.PreReportResponse response = client.newGradPreReport(
                new com.interview.agent.dto.NewGradAgentDtos.PreReportRequest("NGR2026120500000001:NG-0001", "OPEN_RECRUIT"));

        assertThat(receivedBody.get("/new_grad/pre_report"))
                .isEqualTo("{\"applicant_id\":\"NGR2026120500000001:NG-0001\",\"detail_type\":\"OPEN_RECRUIT\"}");
        assertThat(receivedKey.get("/new_grad/pre_report X-API-Key")).isNotEmpty().isEqualTo(receivedKey.get("/new_grad/pre_report"));
        com.interview.agent.dto.NewGradAgentDtos.Report report = response.getReports().get(0);
        assertThat(report.getInterviewType()).isEqualTo("JOB");
        assertThat(report.isUsedJd()).isTrue();
        assertThat(report.getKeyCareers().get(0).getEvidence().get(0).getQuote()).isEqualTo("글");
        assertThat(report.getVerificationItems().get(0).getQuestionTypeCode()).isEqualTo("QTP1");
        assertThat(report.getVerificationItems().get(0).getPriority()).isEqualTo(2);

        // Agent 가 만들 수 없다고 한 것은 그 코드와 글 그대로 온다
        respond("/new_grad/pre_report", 422, "{\"code\":\"NO_INTERVIEW_TYPE\",\"message\":\"면접 종류가 없습니다.\",\"details\":{}}");
        Throwable thrown = catchThrowable(() -> client.newGradPreReport(
                new com.interview.agent.dto.NewGradAgentDtos.PreReportRequest("NGR2026120500000001:NG-0001", "INTERN")));
        assertThat(((AgentException) thrown).getCode()).isEqualTo("NO_INTERVIEW_TYPE");
        assertThat(thrown.getMessage()).isEqualTo("면접 종류가 없습니다.");
    }

    /** 새 Agent 의 경력 사전 리포트(API 명세 18.5): 면접 종류마다 한 번, 응답은 reports 로 싸지 않은 리포트 하나다. */
    @Test
    void experiencedPreReportSpeaksSnakeCase() {
        respond("/experienced/pre_report", 200, "{\"applicant_id\":\"EX-2026-0001\",\"interview_type\":\"PERSONALITY\","
                + "\"generation_key\":{\"applicant_type\":\"EXPERIENCED\"},\"used_jd\":false,"
                + "\"key_careers\":[{\"title\":\"공정 개발\",\"summary\":\"5년\",\"evidence\":[{\"source\":\"근무경력\",\"quote\":\"글\"}]}],"
                + "\"verification_items\":[{\"question_type_code\":null,\"issue\":\"이직\",\"reason\":\"까닭\",\"priority\":1,\"evidence\":[]}]}");
        com.interview.agent.dto.NewGradAgentDtos.Report report = client.experiencedPreReport(
                new com.interview.agent.dto.NewGradAgentDtos.PreQuestionsRequest("EX-2026-0001", "CORP_CAREER", "PERSONALITY"));

        assertThat(receivedBody.get("/experienced/pre_report"))
                .isEqualTo("{\"applicant_id\":\"EX-2026-0001\",\"detail_type\":\"CORP_CAREER\",\"interview_type\":\"PERSONALITY\"}");
        assertThat(report.getInterviewType()).isEqualTo("PERSONALITY");
        assertThat(report.isUsedJd()).isFalse();
        assertThat(report.getKeyCareers().get(0).getEvidence().get(0).getSource()).isEqualTo("근무경력");
        assertThat(report.getVerificationItems().get(0).getQuestionTypeCode()).isNull();
        assertThat(report.getVerificationItems().get(0).getIssue()).isEqualTo("이직");
    }

    /** 학력 · 경력 요약(API 명세 18.7): 신입 · 경력이 경로만 다르고, 지원자 pk 하나를 보낸다. 한 줄 요약도 줄도 없으면 오류다. */
    @Test
    void careerSummaryGoesToThePathOfItsTrackAndAnEmptyOneIsAnError() {
        respond("/experienced/career_summary", 200, "{\"applicant_id\":\"EX-2026-0001\",\"headline\":\"화학공학 석사\","
                + "\"items\":[{\"label\":\"근무경력\",\"text\":\"한빛반도체(2016-07 ~ 재직 중): 공정 불량 분석\"}]}");
        com.interview.agent.dto.NewGradAgentDtos.CareerSummary summary = client.careerSummary(com.interview.agentconfig.dto.Track.EXPERIENCED, "EX-2026-0001");
        assertThat(receivedBody.get("/experienced/career_summary")).isEqualTo("{\"applicant_id\":\"EX-2026-0001\"}");
        assertThat(summary.toContent().toString()).isEqualTo("{\"headline\":\"화학공학 석사\",\"career\":[{\"label\":\"근무경력\","
                + "\"text\":\"한빛반도체(2016-07 ~ 재직 중): 공정 불량 분석\"}]}");

        // 경력 줄이 없는 지원자: 한 줄 요약만 와도 받는다
        respond("/new_grad/career_summary", 200, "{\"applicant_id\":\"S:NG-0001\",\"headline\":\"전자공학 학사\","
                + "\"items\":[null,{\"label\":\"경력\",\"text\":\" \"}]}");
        assertThat(client.careerSummary(com.interview.agentconfig.dto.Track.NEW_GRAD, "S:NG-0001").toContent().toString())
                .as("빈 줄은 내용 칸에 넣지 않는다").isEqualTo("{\"headline\":\"전자공학 학사\",\"career\":[]}");
        assertThat(client.careerSummary(com.interview.agentconfig.dto.Track.NEW_GRAD, "S:NG-0001").getHeadline()).isEqualTo("전자공학 학사");
        assertThat(receivedBody.get("/new_grad/career_summary")).isEqualTo("{\"applicant_id\":\"S:NG-0001\"}");

        for (String empty : new String[] { "{}", "{\"headline\":\" \",\"items\":[]}", "{\"headline\":null,\"items\":null}" }) {
            respond("/new_grad/career_summary", 200, empty);
            assertModelFailed(() -> client.careerSummary(com.interview.agentconfig.dto.Track.NEW_GRAD, "S:NG-0001"));
        }
    }

    /** 새 Agent 의 경력 질문(API 명세 18.5): 신입 것과 같은 모양에 질문마다 첫 질문 지수가 더 온다. */
    @Test
    void experiencedPreQuestionsReadsTheFirstQuestionIndex() {
        respond("/experienced/pre_questions", 200, "{\"applicant_id\":\"EX-2026-0001\",\"interview_type\":\"JOB\",\"status\":\"OK\",\"used_jd\":true,"
                + "\"questions\":[{\"order\":1,\"priority\":1,\"question_type_code\":null,\"question\":\"질문\",\"rationale\":\"근거\","
                + "\"follow_ups\":[\"꼬리\"],\"evaluation_guide\":\"가이드\",\"first_question_index\":{\"score\":72,\"reason\":\"까닭\"},"
                + "\"persona_versions\":[{\"persona_id\":\"PSN1\",\"question\":\"판\",\"follow_ups\":[\"판 꼬리\"]}]}],"
                + "\"persona_statuses\":[{\"persona_id\":\"PSN1\",\"status\":\"OK\"}]}");
        com.interview.agent.dto.NewGradAgentDtos.PreQuestionsResponse made = client.experiencedPreQuestions(
                new com.interview.agent.dto.NewGradAgentDtos.PreQuestionsRequest("EX-2026-0001", "CORP_CAREER", "JOB"));

        assertThat(receivedBody.get("/experienced/pre_questions"))
                .isEqualTo("{\"applicant_id\":\"EX-2026-0001\",\"detail_type\":\"CORP_CAREER\",\"interview_type\":\"JOB\"}");
        assertThat(made.getQuestions().get(0).getFirstQuestionIndex().getScore()).isEqualTo(72);
        assertThat(made.getQuestions().get(0).getRationale()).isEqualTo("근거");
        assertThat(made.getQuestions().get(0).getPersonaVersions().get(0).getFollowUps()).containsExactly("판 꼬리");
        assertThat(made.getPersonaStatuses().get(0).getStatus()).isEqualTo("OK");
    }

    /** 새 Agent 의 신입 질문(API 명세 18.2): 선정 근거 · 평가 가이드 · 질문 스타일별 판을 snake_case 로 읽는다. */
    @Test
    void newGradPreQuestionsSpeaksSnakeCase() {
        respond("/new_grad/pre_questions", 200, "{\"applicant_id\":\"NGR2026120500000001:NG-0001\",\"interview_type\":\"JOB\",\"status\":\"OK\","
                + "\"questions\":[{\"order\":1,\"question_type_code\":\"QTP1\",\"question\":\"질문\",\"rationale\":\"고른 까닭\",\"priority\":1,"
                + "\"follow_ups\":[\"꼬리\"],\"evaluation_guide\":\"가이드\","
                + "\"persona_versions\":[{\"persona_id\":\"PSN1\",\"persona_name\":\"차분\",\"question\":\"바꾼 질문\",\"follow_ups\":[\"바꾼 꼬리\"]}]}],"
                + "\"persona_statuses\":[{\"persona_id\":\"PSN1\",\"persona_name\":\"차분\",\"status\":\"OK\",\"error\":null}],"
                + "\"shortages\":[{\"question_type_code\":\"QTP2\",\"question_type_name\":\"협업 경험\",\"made\":0,\"target\":5,"
                + "\"reason\":\"자료가 없습니다.\"}],\"target\":10}");
        com.interview.agent.dto.NewGradAgentDtos.PreQuestionsResponse response = client.newGradPreQuestions(
                new com.interview.agent.dto.NewGradAgentDtos.PreQuestionsRequest("NGR2026120500000001:NG-0001", "OPEN_RECRUIT", "JOB"));

        assertThat(receivedBody.get("/new_grad/pre_questions"))
                .isEqualTo("{\"applicant_id\":\"NGR2026120500000001:NG-0001\",\"detail_type\":\"OPEN_RECRUIT\",\"interview_type\":\"JOB\"}");
        com.interview.agent.dto.NewGradAgentDtos.Question q = response.getQuestions().get(0);
        assertThat(q.getQuestionTypeCode()).isEqualTo("QTP1");
        assertThat(q.getRationale()).isEqualTo("고른 까닭");
        assertThat(q.getEvaluationGuide()).isEqualTo("가이드");
        assertThat(q.getFollowUps()).containsExactly("꼬리");
        assertThat(q.getPersonaVersions().get(0).getPersonaId()).isEqualTo("PSN1");
        assertThat(q.getPersonaVersions().get(0).getFollowUps()).containsExactly("바꾼 꼬리");
        assertThat(response.getPersonaStatuses().get(0).getStatus()).isEqualTo("OK");
        // 모자란 유형과 이번 목표 수(2026-12-28 · 12-29)
        assertThat(response.getTarget()).isEqualTo(10);
        assertThat(response.getShortages().get(0).getQuestionTypeName()).isEqualTo("협업 경험");
        assertThat(response.getShortages().get(0).getMade()).isEqualTo(0);
        assertThat(response.getShortages().get(0).getTarget()).isEqualTo(5);
        assertThat(response.getShortages().get(0).getReason()).isEqualTo("자료가 없습니다.");
    }

    /** 다시 만들기 · 질문 스타일별 판만 만들기(18.2): 지금 질문 전체를 싣고, 대상 칸은 쓰는 경로에만 싣는다. */
    @Test
    void newGradRegenerateAndPersonaQuestionsSpeakSnakeCase() {
        com.interview.agent.dto.NewGradAgentDtos.ExistingQuestion existing = new com.interview.agent.dto.NewGradAgentDtos.ExistingQuestion();
        existing.setQuestionId("NGI1");
        existing.setOrder(Integer.valueOf(1));
        existing.setQuestion("질문");
        existing.getFollowUps().add(new com.interview.agent.dto.NewGradAgentDtos.ExistingFollowUp("NGI2", "꼬리"));
        com.interview.agent.dto.NewGradAgentDtos.ExistingRequest request = new com.interview.agent.dto.NewGradAgentDtos.ExistingRequest();
        request.setApplicantId("NGR2026120500000001:NG-0001");
        request.setDetailType("INTERN");
        request.setInterviewType("JOB");
        request.getQuestions().add(existing);
        String head = "{\"applicant_id\":\"NGR2026120500000001:NG-0001\",\"detail_type\":\"INTERN\",\"interview_type\":\"JOB\","
                + "\"questions\":[{\"question_id\":\"NGI1\",\"order\":1,\"question\":\"질문\",\"follow_ups\":[{\"follow_up_id\":\"NGI2\",\"text\":\"꼬리\"}]}]";

        respond("/new_grad/persona_questions", 200, "{\"questions\":[{\"question_id\":\"NGI1\",\"order\":1,"
                + "\"persona_versions\":[{\"persona_id\":\"PSN1\",\"persona_name\":\"차분\",\"question\":\"바꾼 질문\",\"follow_ups\":[\"바꾼 꼬리\"]}]}],"
                + "\"persona_statuses\":[{\"persona_id\":\"PSN1\",\"persona_name\":\"차분\",\"status\":\"OK\",\"error\":null}]}");
        com.interview.agent.dto.NewGradAgentDtos.PersonaQuestionsResponse styled = client.newGradPersonaQuestions(request);
        assertThat(receivedBody.get("/new_grad/persona_questions")).isEqualTo(head + "}");
        assertThat(styled.getQuestions().get(0).getQuestionId()).isEqualTo("NGI1");
        assertThat(styled.getQuestions().get(0).getPersonaVersions().get(0).getFollowUps()).containsExactly("바꾼 꼬리");

        request.setTargetQuestionId("NGI1");
        respond("/new_grad/regenerate_question", 200, "{\"target_question_id\":\"NGI1\",\"question\":{\"order\":1,\"question_type_code\":null,"
                + "\"question\":\"새 질문\",\"rationale\":\"고른 까닭\",\"priority\":1,\"follow_ups\":[\"새 꼬리\"],\"evaluation_guide\":\"가이드\","
                + "\"persona_versions\":[{\"persona_id\":\"PSN1\",\"persona_name\":\"차분\",\"question\":\"바꾼 새 질문\",\"follow_ups\":[\"바꾼 새 꼬리\"]}]},"
                + "\"persona_statuses\":[]}");
        com.interview.agent.dto.NewGradAgentDtos.Question made = client.newGradRegenerateQuestion(request).getQuestion();
        assertThat(receivedBody.get("/new_grad/regenerate_question")).isEqualTo(head + ",\"target_question_id\":\"NGI1\"}");
        assertThat(made.getQuestion()).isEqualTo("새 질문");
        assertThat(made.getRationale()).isEqualTo("고른 까닭");
        assertThat(made.getPersonaVersions().get(0).getQuestion()).isEqualTo("바꾼 새 질문");

        request.setTargetFollowUpOrder(Integer.valueOf(1));
        respond("/new_grad/regenerate_follow_up", 200, "{\"target_question_id\":\"NGI1\",\"target_follow_up_order\":1,\"follow_up_id\":\"NGI2\","
                + "\"text\":\"새 꼬리\",\"persona_versions\":[{\"persona_id\":\"PSN1\",\"persona_name\":\"차분\",\"text\":\"바꾼 새 꼬리\"}],\"persona_statuses\":[]}");
        com.interview.agent.dto.NewGradAgentDtos.RegenerateFollowUpResponse follow = client.newGradRegenerateFollowUp(request);
        assertThat(receivedBody.get("/new_grad/regenerate_follow_up")).isEqualTo(head + ",\"target_question_id\":\"NGI1\",\"target_follow_up_order\":1}");
        assertThat(follow.getText()).isEqualTo("새 꼬리");
        assertThat(follow.getPersonaVersions().get(0).getText()).isEqualTo("바꾼 새 꼬리");
    }

    /** 경력의 다시 만들기 · 질문 스타일별 판만 만들기(18.5): 주소만 /experienced 이고, 다시 만든 질문에 첫 질문 지수가 온다. */
    @Test
    void experiencedRegenerateAndPersonaQuestionsGoToExperiencedPaths() {
        com.interview.agent.dto.NewGradAgentDtos.ExistingQuestion existing = new com.interview.agent.dto.NewGradAgentDtos.ExistingQuestion();
        existing.setQuestionId("EQI1");
        existing.setOrder(Integer.valueOf(1));
        existing.setQuestion("질문");
        existing.getFollowUps().add(new com.interview.agent.dto.NewGradAgentDtos.ExistingFollowUp("EQI2", "꼬리"));
        com.interview.agent.dto.NewGradAgentDtos.ExistingRequest request = new com.interview.agent.dto.NewGradAgentDtos.ExistingRequest();
        request.setApplicantId("EX-0001");
        request.setDetailType("CORP_CAREER");
        request.setInterviewType("JOB");
        request.getQuestions().add(existing);
        String head = "{\"applicant_id\":\"EX-0001\",\"detail_type\":\"CORP_CAREER\",\"interview_type\":\"JOB\","
                + "\"questions\":[{\"question_id\":\"EQI1\",\"order\":1,\"question\":\"질문\",\"follow_ups\":[{\"follow_up_id\":\"EQI2\",\"text\":\"꼬리\"}]}]";

        respond("/experienced/persona_questions", 200, "{\"questions\":[{\"question_id\":\"EQI1\",\"order\":1,"
                + "\"persona_versions\":[{\"persona_id\":\"PSN1\",\"question\":\"바꾼 질문\",\"follow_ups\":[\"바꾼 꼬리\"]}]}],\"persona_statuses\":[]}");
        com.interview.agent.dto.NewGradAgentDtos.PersonaQuestionsResponse styled = client.experiencedPersonaQuestions(request);
        assertThat(receivedBody.get("/experienced/persona_questions")).isEqualTo(head + "}");
        assertThat(styled.getQuestions().get(0).getPersonaVersions().get(0).getQuestion()).isEqualTo("바꾼 질문");

        request.setTargetQuestionId("EQI1");
        respond("/experienced/regenerate_question", 200, "{\"target_question_id\":\"EQI1\",\"question\":{\"order\":1,\"question\":\"새 질문\","
                + "\"rationale\":\"고른 까닭\",\"follow_ups\":[\"새 꼬리\"],\"evaluation_guide\":\"가이드\","
                + "\"first_question_index\":{\"score\":64,\"reason\":\"까닭\"},\"persona_versions\":[]},\"persona_statuses\":[]}");
        com.interview.agent.dto.NewGradAgentDtos.Question made = client.experiencedRegenerateQuestion(request).getQuestion();
        assertThat(receivedBody.get("/experienced/regenerate_question")).isEqualTo(head + ",\"target_question_id\":\"EQI1\"}");
        assertThat(made.getQuestion()).isEqualTo("새 질문");
        assertThat(made.getFirstQuestionIndex().getScore()).isEqualTo(64);

        request.setTargetFollowUpOrder(Integer.valueOf(1));
        respond("/experienced/regenerate_follow_up", 200, "{\"target_question_id\":\"EQI1\",\"target_follow_up_order\":1,\"text\":\"새 꼬리\","
                + "\"persona_versions\":[{\"persona_id\":\"PSN1\",\"text\":\"바꾼 새 꼬리\"}],\"persona_statuses\":[]}");
        com.interview.agent.dto.NewGradAgentDtos.RegenerateFollowUpResponse follow = client.experiencedRegenerateFollowUp(request);
        assertThat(receivedBody.get("/experienced/regenerate_follow_up"))
                .isEqualTo(head + ",\"target_question_id\":\"EQI1\",\"target_follow_up_order\":1}");
        assertThat(follow.getPersonaVersions().get(0).getText()).isEqualTo("바꾼 새 꼬리");
    }

    @Test
    void agentErrorResponseBecomesAgentExceptionWithItsCode() {
        AgentDtos.ReportRequest request = new AgentDtos.ReportRequest();
        request.setTrack(Track.EXPERIENCED);
        request.setDetail(ReportDetail.DETAILED);
        request.setBasis(ReportBasis.REFINED);
        Throwable thrown = catchThrowable(() -> client.createReport(request));
        assertThat(thrown).isInstanceOf(AgentException.class);
        assertThat(((AgentException) thrown).getCode()).isEqualTo("MODEL_FAILED");
        assertThat(thrown.getMessage()).isEqualTo("모델이 응답하지 않습니다.");
    }

    /** 리포트 요청의 리포트 작성 설정 · 물은 질문이 API 명세 4.3 의 이름으로 나간다. 설정을 고친 사람은 나가지 않는다(2026-12-25). */
    @Test
    void reportRequestCarriesTheReportSettingAndAskedQuestions() {
        respond("/internal/v1/reports", 200, "{\"content\":{\"headline\":\"총평\"}}");
        AgentDtos.ReportRequest request = new AgentDtos.ReportRequest();
        request.setTrack(Track.EXPERIENCED);
        request.setApplicantDetailType("CORP_CAREER");
        request.setReportSetting(new com.interview.agentconfig.dto.AgentConfigDtos.ReportDefaultDto(
                java.util.Collections.singletonList(new com.interview.agentconfig.dto.AgentConfigDtos.ReportItemDto("RPI1", "직무 전문성", "기준")),
                new com.interview.agentconfig.dto.AgentConfigDtos.Include(true, false, true, false), "점수는 매기지 않는다."));
        request.setAskedQuestions(java.util.Collections.singletonList(new AgentDtos.AskedQuestionPart("FOLLOW_UP", "왜 그렇게 정했나요?")));
        client.createReport(request);
        assertThat(receivedBody.get("/internal/v1/reports"))
                .contains("\"applicantDetailType\":\"CORP_CAREER\"")
                .contains("\"reportSetting\":{\"items\":[{\"id\":\"RPI1\",\"name\":\"직무 전문성\",\"description\":\"기준\"}],"
                        + "\"include\":{\"good\":true,\"bad\":false,\"quote\":true,\"unknown\":false},\"prompt\":\"점수는 매기지 않는다.\"}")
                .contains("\"askedQuestions\":[{\"kind\":\"FOLLOW_UP\",\"text\":\"왜 그렇게 정했나요?\"}]")
                .doesNotContain("updatedBy").doesNotContain("updatedAt");
    }

    /** 칸 이름이 다르거나 내용이 빈 답은 실패다: 그대로 저장하면 있던 결과를 빈 것이 밀어낸다(2026-12-24). */
    @Test
    void emptyOrUnknownShapedAnswersAreFailures() {
        AgentDtos.ReportRequest report = new AgentDtos.ReportRequest();
        report.setTrack(Track.EXPERIENCED);
        // 리포트 항목의 이름 · 기준 · "판단할 답변이 없었습니다"만 있는 답도 빈 것이다(요청의 글과 정해진 글. 2026-12-25)
        String namesOnly = "{\"content\":{\"headline\":\"\",\"competencies\":[{\"itemId\":\"RPI1\",\"name\":\"직무 전문성\",\"description\":\"기준\","
                + "\"assessment\":\"\",\"weakness\":\"\",\"undetermined\":\"면접에서 이 항목을 판단할 답변이 없었습니다.\",\"evidence\":[]}]}}";
        for (String bad : new String[] { "{\"model\":\"m1\"}", "{\"content\":{}}", "{\"content\":{\"summary\":\"다른 칸 이름\"}}", namesOnly }) {
            respond("/internal/v1/reports", 200, bad);
            assertModelFailed(() -> client.createReport(report));
        }
        respond("/internal/v1/reports", 200, namesOnly.replace("\"weakness\":\"\"", "\"weakness\":\"범위가 불분명했다\""));
        assertThat(client.createReport(report).getContent().get("competencies").size()).isEqualTo(1);
        respond("/internal/v1/reports", 200, "{\"content\":{\"headline\":\"총평\"}}");
        assertThat(client.createReport(report).getContent().get("headline").asText()).isEqualTo("총평");

        // 경력 사전 리포트(18.5)도 같다: 핵심 이력이 없으면 실패다
        com.interview.agent.dto.NewGradAgentDtos.PreQuestionsRequest pre =
                new com.interview.agent.dto.NewGradAgentDtos.PreQuestionsRequest("EX-2026-0001", "CORP_CAREER", "JOB");
        for (String bad : new String[] { "{}", "{\"key_careers\":[]}", "{\"key_careers\":null}", "{\"keyCareers\":[{\"title\":\"다른 칸 이름\"}]}" }) {
            respond("/experienced/pre_report", 200, bad);
            assertModelFailed(() -> client.experiencedPreReport(pre));
        }
    }

    private static void assertModelFailed(org.assertj.core.api.ThrowableAssert.ThrowingCallable call) {
        Throwable thrown = catchThrowable(call);
        assertThat(thrown).isInstanceOf(AgentException.class);
        assertThat(((AgentException) thrown).getCode()).isEqualTo("MODEL_FAILED");
    }

    @Test
    void deadAgentIsUnavailableNotACrash() {
        int port = server.getAddress().getPort();
        server.stop(0);
        HttpAgentClient dead = newClient("http://127.0.0.1:" + port);
        assertThat(dead.isUp()).isFalse();
        assertThat(dead.health().getStatus()).isEqualTo("DOWN");
        AgentDtos.EvaluationRequest request = new AgentDtos.EvaluationRequest();
        request.setTrack(Track.NEW_GRAD);
        Throwable thrown = catchThrowable(() -> dead.evaluate(request));
        assertThat(thrown).isInstanceOf(AgentException.class);
        assertThat(((AgentException) thrown).getCode()).isEqualTo("AGENT_UNAVAILABLE");
    }

    @Test
    void slowAgentSaysHowLongItWaited() {
        server.createContext("/new_grad/pre_questions", exchange -> {
            try {
                Thread.sleep(1500L);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            exchange.close();
        });
        AgentProperties props = new AgentProperties();
        props.setBaseUrl("http://127.0.0.1:" + server.getAddress().getPort());
        props.setNewGrad(new AgentProperties.Timeouts(1, 1, 1));
        HttpAgentClient slow = new HttpAgentClient(props, new AppSecurityProperties(), new ObjectMapper());
        Throwable thrown = catchThrowable(() -> slow.newGradPreQuestions(new NewGradAgentDtos.PreQuestionsRequest("S:1", "INTERN", "JOB")));
        assertThat(((AgentException) thrown).getCode()).isEqualTo("AGENT_UNAVAILABLE");
        assertThat(thrown).hasMessage("AI 응답을 1초 동안 기다렸지만 오지 않았습니다: /new_grad/pre_questions");
    }

    private static HttpAgentClient newClient(String baseUrl) {
        AgentProperties props = new AgentProperties();
        props.setBaseUrl(baseUrl);
        props.setConnectTimeoutSeconds(2);
        ObjectMapper mapper = new ObjectMapper().configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
        return new HttpAgentClient(props, new AppSecurityProperties(), mapper);
    }

    private void respond(final String path, final int status, final String body) {
        try {
            server.removeContext(path); // 같은 경로의 응답을 테스트에서 바꿀 수 있게 한다.
        } catch (IllegalArgumentException ignore) {
            // 아직 등록하지 않은 경로
        }
        server.createContext(path, new HttpHandler() {
            @Override
            public void handle(HttpExchange exchange) throws IOException {
                receivedBody.put(path, read(exchange.getRequestBody()));
                String key = exchange.getRequestHeaders().getFirst("X-Internal-Key");
                receivedKey.put(path, key == null ? "" : key);
                String apiKey = exchange.getRequestHeaders().getFirst("X-API-Key");
                receivedKey.put(path + " X-API-Key", apiKey == null ? "" : apiKey);
                byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(status, bytes.length);
                OutputStream out = exchange.getResponseBody();
                out.write(bytes);
                out.close();
            }
        });
    }

    private static String read(InputStream in) throws IOException {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        byte[] buffer = new byte[4096];
        int n;
        while ((n = in.read(buffer)) > 0) {
            out.write(buffer, 0, n);
        }
        return new String(out.toByteArray(), StandardCharsets.UTF_8);
    }
}
