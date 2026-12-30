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
import com.interview.auth.service.AppSecurityProperties;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;

/** HttpAgentClient 가 API 명세 18장대로 부르는지(경로, X-API-Key, 본문 모양, 오류 변환)를 가짜 HTTP 서버로 확인한다. */
class HttpAgentClientTest {

    private HttpServer server;
    private HttpAgentClient client;
    private final Map<String, String> receivedBody = new ConcurrentHashMap<String, String>();
    private final Map<String, String> receivedKey = new ConcurrentHashMap<String, String>();

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        respond("/health", 200, "{\"status\":\"ok\",\"llmConfigured\":true,\"sttConfigured\":false}");
        server.start();
        client = newClient("http://127.0.0.1:" + server.getAddress().getPort());
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    /** 합친 Agent 의 /health: status 는 "ok", 모델은 설정됐는지(llmConfigured · sttConfigured)만 준다. */
    @Test
    void healthReadsWhetherTheModelsAreConfigured() {
        assertThat(client.isUp()).isTrue();
        AgentDtos.Health health = client.health();
        assertThat(health.isUp()).isTrue();
        assertThat(health.getLlmStatus()).isEqualTo("OK");
        assertThat(health.getSttStatus()).isEqualTo("DOWN");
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
        assertThat(receivedKey.get("/new_grad/pre_report X-API-Key")).isEqualTo(new AppSecurityProperties().getInternalKey());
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
                + "\"persona_statuses\":[{\"persona_id\":\"PSN1\",\"persona_name\":\"차분\",\"status\":\"OK\",\"error\":null}]}");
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

    private static final String REPORT = "/experienced/evaluation_report";

    /** 면접 뒤 리포트(API 명세 18.6): 면접 키만 보내 작업을 접수하고, 끝날 때까지 작업을 물어 결과를 읽는다. */
    @Test
    void reportIsAJobThatIsPolledUntilItEnds() {
        respond(REPORT, 202, "{\"job_id\":\"J1\",\"status\":\"PENDING\"}");
        respond(REPORT + "/jobs/J1", 200, "{\"job_id\":\"J1\",\"status\":\"SUCCEEDED\",\"result\":{\"interview_id\":\"EIV1\",\"sections\":[{\"item_name\":\"직무 전문성\","
                + "\"strengths\":\"잘했다\",\"weaknesses\":\"\",\"quotes\":[\"제가 했습니다\"],\"undetermined\":\"\"}],"
                + "\"verification_results\":[{\"issue\":\"이직\",\"status\":\"PARTIAL\",\"quote\":\"말\"}],"
                + "\"dialogue\":[{\"speaker\":\"CANDIDATE\",\"text\":\"제가 했습니다\"}]}}");
        AgentDtos.EvaluationReport report = client.createReport("EIV1");
        assertThat(receivedBody.get(REPORT)).isEqualTo("{\"interview_id\":\"EIV1\"}");
        assertThat(report.getSections().get(0).getItemName()).isEqualTo("직무 전문성");
        assertThat(report.getSections().get(0).getQuotes()).containsExactly("제가 했습니다");
        assertThat(report.getVerificationResults().get(0).getStatus()).isEqualTo("PARTIAL");
        assertThat(report.getDialogue().get(0).getSpeaker()).isEqualTo("CANDIDATE");

        // 실패한 작업은 Agent 의 코드와 글 그대로 온다
        respond(REPORT + "/jobs/J1", 200, "{\"job_id\":\"J1\",\"status\":\"FAILED\",\"error_code\":\"AUDIO_NOT_FOUND\",\"error_message\":\"면접 음성이 없습니다.\"}");
        Throwable failed = catchThrowable(() -> client.createReport("EIV1"));
        assertThat(((AgentException) failed).getCode()).isEqualTo(AgentException.AUDIO_NOT_FOUND);
        assertThat(failed).hasMessage("면접 음성이 없습니다.");

        // 항목이 없는 결과는 실패다. 그대로 저장하면 빈 리포트가 메일로 나간다
        respond(REPORT + "/jobs/J1", 200, "{\"job_id\":\"J1\",\"status\":\"SUCCEEDED\",\"result\":{\"sections\":[]}}");
        assertModelFailed(() -> client.createReport("EIV1"));

        // Agent 가 다시 켜져 작업이 사라졌으면 다시 시도할 수 있는 오류다
        respond(REPORT + "/jobs/J1", 404, "{\"detail\":\"작업을 찾을 수 없습니다.\"}");
        Throwable lost = catchThrowable(() -> client.createReport("EIV1"));
        assertThat(((AgentException) lost).getCode()).isEqualTo("AGENT_UNAVAILABLE");
    }

    /** 칸 이름이 다르거나 내용이 빈 답은 실패다: 그대로 저장하면 있던 결과를 빈 것이 밀어낸다(2026-12-24). */
    @Test
    void emptyOrUnknownShapedAnswersAreFailures() {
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
        Throwable thrown = catchThrowable(() -> dead.createReport("EIV1"));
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
        props.setNewGrad(new AgentProperties.Timeouts(1, 1));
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
        HttpAgentClient made = new HttpAgentClient(props, new AppSecurityProperties(), mapper);
        made.reportPollMillis = 1L;
        return made;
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
