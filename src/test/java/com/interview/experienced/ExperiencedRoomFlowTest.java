package com.interview.experienced;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.Callable;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;

import com.fasterxml.jackson.databind.JsonNode;
import com.interview.agent.AgentClient;
import com.interview.agent.FakeAgentClient;
import com.interview.experienced.applicant.repository.ExpApplicantRepository;
import com.interview.experienced.generation.entity.ExpKindReport;
import com.interview.experienced.generation.entity.ExpPreInterviewReport;
import com.interview.experienced.generation.entity.ExpQuestionSet;
import com.interview.experienced.generation.repository.ExpKindReportRepository;
import com.interview.experienced.report.entity.ExpInterviewReport;
import com.interview.experienced.report.entity.ExpMailDelivery;
import com.interview.experienced.report.entity.ExpMailDeliveryKey;
import com.interview.experienced.report.repository.ExpInterviewReportRepository;
import com.interview.experienced.report.repository.ExpMailDeliveryRepository;
import com.interview.experienced.report.service.ExpMailWork;
import com.interview.experienced.room.repository.ExpQuestionAskedMarkRepository;
import com.interview.experienced.room.service.ExpRoomAccess;
import com.interview.experienced.schedule.entity.ExpInterviewSchedule;
import com.interview.experienced.schedule.repository.ExpInterviewScheduleInterviewerRepository;
import com.interview.experienced.schedule.repository.ExpInterviewScheduleRepository;
import com.interview.mail.MailMessage;
import com.interview.mail.MailProperties;
import com.interview.mail.MailSender;
import com.interview.support.ApiTestSupport;

/**
 * 경력 면접 방(API 명세 17장): 글자 id(EIV · ERM · EQI · EFR), 면접위원마다 따로인 물었음 · 채택, 메인 면접위원의 저절로 물었음,
 * 끝낸 뒤 AI 리포트(ExpReportWork)와 메일 상태. 가져오는 곳은 견본(FakeExperiencedSource)이다. 4번(EX-2026-0004)은 다른 테스트가 쓰는 오늘 면접이라 피한다.
 */
class ExperiencedRoomFlowTest extends ApiTestSupport {

    private static final String TODAY = "EX-2026-0004";

    @Autowired
    private AgentClient agentClient;
    @Autowired
    private com.interview.agentconfig.service.ReportSettingService reportSettingService;
    @Autowired
    private ExpMailDeliveryRepository mailRepository;
    @Autowired
    private ExpQuestionAskedMarkRepository markRepository;
    @Autowired
    private ExpInterviewReportRepository reportRepository;
    @Autowired
    private com.interview.experienced.room.repository.ExpInterviewSessionRepository sessionRepository;
    @Autowired
    private MailProperties mailProperties;
    @Autowired
    private ExpKindReportRepository kindReportRepository;
    @Autowired
    private ExpRoomAccess roomAccess;
    @Autowired
    private com.interview.agentconfig.service.AgentConfigService agentConfigService;
    @Autowired
    private ExpInterviewScheduleInterviewerRepository interviewerRepository;
    @Autowired
    private ExpInterviewScheduleRepository scheduleRepository;
    @Autowired
    private ExpApplicantRepository applicantRepository;
    @Autowired
    private org.springframework.transaction.PlatformTransactionManager transactionManager;

    private void kindReport(String applicantId, String agentId, boolean current, String... titles) {
        ExpKindReport k = new ExpKindReport();
        k.setApplicantNumber(applicantId);
        k.setAgentId(agentId);
        k.setGenerationStatus(ExpPreInterviewReport.SUCCEEDED);
        k.setCreationCause(ExpQuestionSet.CAUSE_FIRST);
        k.setLastAttemptedAt(com.interview.common.Times.now());
        k.setGeneratedAt(com.interview.common.Times.now());
        k.setCurrent(Boolean.valueOf(current));
        // 새 Agent 가 만든 모양(2026-12-24): 핵심 이력은 CARR_SUMM, 검증해야 할 내용은 CHK_PNT
        com.fasterxml.jackson.databind.node.ArrayNode careers = com.interview.common.json.Json.array();
        careers.addObject().put("title", titles[0] + " 이력").put("summary", "지원서에 적은 것");
        com.fasterxml.jackson.databind.node.ArrayNode items = com.interview.common.json.Json.array();
        for (String title : titles) {
            items.addObject().put("questionTypeId", "QTP-" + title).put("questionTypeName", "유형 " + title).put("issue", title)
                    .put("reason", title + "을 물어 확인한다").put("priority", 1);
        }
        k.setCareerSummary(careers);
        k.setCheckPoints(items);
        k.stamp("SYSTEM", com.interview.common.Times.now());
        kindReportRepository.save(k);
    }

    @Test
    void roomFlowOnNewTables() throws Exception {
        final String admin = login("E1001");
        api(HttpMethod.POST, admin, "/api/v1/experienced/applicant-sync", null).expect(200);
        // 테스트들이 DB 를 같이 쓴다: 다른 테스트가 방을 열지 않은 오늘 면접(실시간 기능을 쓰는 면접 종류)을 고른다
        JsonNode row = null;
        String today = com.interview.common.Times.today().toString();
        for (JsonNode x : apiGet(admin, "/api/v1/experienced/schedule").expect(200).json.get("items")) {
            if (row == null && today.equals(x.get("date").asText()) && "SCHEDULED".equals(x.get("status").asText())
                    && !x.get("kindMissing").asBoolean() && x.get("interviewers").size() >= 2 && !TODAY.equals(x.get("applicant").get("applicantId").asText())) {
                row = x;
            }
        }
        assertThat(row).isNotNull();
        final String key = row.get("interviewId").asText();
        assertThat(key).startsWith("EIV");
        final String first = login(row.get("interviewers").get(0).get("employeeNo").asText());
        final String second = login(row.get("interviewers").get(1).get("employeeNo").asText());

        // 방 만들기 · 권한 · 시작
        JsonNode room = api(HttpMethod.POST, first, "/api/v1/interviews/" + key + "/room", null).expect(200).json;
        final String roomId = room.get("id").asText();
        assertThat(roomId).startsWith("ERM");
        assertThat(room.get("interviewId").asText()).isEqualTo(key);
        assertThat(room.get("status").asText()).isEqualTo("CREATED");
        assertThat(api(HttpMethod.POST, second, "/api/v1/interviews/" + key + "/room", null).expect(200).json.get("id").asText()).isEqualTo(roomId);
        apiGet(admin, "/api/v1/rooms/" + roomId).expect(403);
        assertThat(room.get("startedBy").isNull()).isTrue();
        JsonNode started = api(HttpMethod.POST, first, "/api/v1/rooms/" + roomId + "/start", null).expect(200).json;
        assertThat(started.get("status").asText()).isEqualTo("LIVE");
        // 시작 · 끝낸 사람은 사번으로 저장하고 응답에서 이름으로 바꾼다
        final String firstName = row.get("interviewers").get(0).get("name").asText();
        assertThat(started.get("startedBy").asText()).isEqualTo(firstName);
        assertThat(started.get("endedBy").isNull()).isTrue();

        assertThat(api(HttpMethod.POST, first, "/api/v1/rooms/" + roomId + "/start", null).expect(409).json.get("code").asText())
                .isEqualTo("ROOM_ALREADY_LIVE");
        assertThat(apiGet(admin, "/api/v1/experienced/schedule?q=" + row.get("applicant").get("applicantId").asText()).expect(200).text).contains("IN_PROGRESS");

        // 마이크 입장권: 받은 사람이 메인 면접위원
        JsonNode ticket = api(HttpMethod.POST, first, "/api/v1/rooms/" + roomId + "/ticket", "{\"audio\":true}").expect(200).json;
        assertThat(ticket.get("agentWsUrl").asText()).endsWith("/ws/v1/rooms/" + roomId);
        assertThat(ticket.get("ticket").asText()).isNotEmpty();
        // 발급 시각(iat)이 있으면 두 서버의 시계가 조금만 달라도 Agent 가 입장권을 거절한다(2026-12-24)
        assertThat(new String(java.util.Base64.getUrlDecoder().decode(ticket.get("ticket").asText().split("\\.")[1]),
                java.nio.charset.StandardCharsets.UTF_8)).contains("\"exp\"").doesNotContain("\"iat\"");

        // Agent 가 읽는 방 정보
        JsonNode context = internal(HttpMethod.GET, "/internal/v1/rooms/" + roomId + "/context", null).expect(200).json;
        assertThat(context.get("roomId").asText()).isEqualTo(roomId);
        assertThat(context.get("interviewId").asText()).isEqualTo(key);
        assertThat(context.get("track").asText()).isEqualTo("EXPERIENCED");
        assertThat(context.toString()).doesNotContain(row.get("applicant").get("name").asText());
        // 질문 은행은 없앴다(2026-12-15): 방 정보에 questionBank 가 없다
        assertThat(context.has("questionBank")).isFalse();
        String matched = context.get("questions").size() > 0 ? context.get("questions").get(0).get("id").asText() : null;

        // 받아 적은 말: 맞춘 질문은 메인 면접위원의 물었음으로 남는다
        String utterance = "{\"items\":[{\"seq\":1,\"speaker\":\"INTERVIEWER\",\"speakerMethod\":\"QUESTION_MATCH\",\"rawText\":\"질문입니다\","
                + "\"refinedText\":\"질문입니다.\",\"startMs\":0,\"endMs\":3000,\"matchedQuestionId\":" + (matched == null ? "null" : "\"" + matched + "\"")
                + "},{\"seq\":2,\"speaker\":\"CANDIDATE\",\"speakerMethod\":\"LLM\",\"rawText\":\"답입니다\",\"refinedText\":\"답입니다.\","
                + "\"startMs\":3000,\"endMs\":8000,\"matchedQuestionId\":null}]}";
        assertThat(internal(HttpMethod.POST, "/internal/v1/rooms/" + roomId + "/utterances", utterance).expect(200).json.get("saved").asInt())
                .isEqualTo(2);
        assertThat(apiGet(second, "/api/v1/rooms/" + roomId + "/utterances?afterSeq=1").expect(200).json.get("items").size()).isEqualTo(1);
        if (matched != null) {
            assertThat(question(first, key, matched).get("asked").asBoolean()).isTrue();
            assertThat(question(second, key, matched).get("asked").asBoolean()).isFalse();
            assertThat(matched).startsWith("EQI");
        }

        // 모르는 질문 ID 와 맞았다는 말: 말에는 남기지 않고, 메인 면접위원의 물었음도 만들지 않는다(설계의 참조)
        final String unknown = "EQI2099010199999999";
        internal(HttpMethod.POST, "/internal/v1/rooms/" + roomId + "/utterances", "{\"items\":[{\"seq\":3,\"speaker\":\"INTERVIEWER\",\"speakerMethod\":\"RULE\","
                + "\"rawText\":\"질문\",\"refinedText\":\"질문.\",\"startMs\":8000,\"endMs\":9000,\"matchedQuestionId\":\"" + unknown + "\"}]}").expect(200);
        String firstEmp = row.get("interviewers").get(0).get("employeeNo").asText();
        assertThat(markRepository.findByUserIdAndQuestionIdIn(firstEmp, java.util.Collections.singletonList(unknown))).isEmpty();
        internal(HttpMethod.POST, "/internal/v1/rooms/" + roomId + "/events",
                "{\"type\":\"QUESTION_ASKED\",\"message\":\"m\",\"data\":{\"questionId\":\"" + unknown + "\",\"seq\":3}}").expect(200);
        assertThat(markRepository.findByUserIdAndQuestionIdIn(firstEmp, java.util.Collections.singletonList(unknown))).isEmpty();

        // 꼬리 질문 추천 → 둘째 면접위원만 채택한다
        internal(HttpMethod.POST, "/internal/v1/rooms/" + roomId + "/follow-ups",
                "{\"basedOnSeq\":2,\"items\":[{\"clientId\":\"f-2-1\",\"text\":\"그때 맡은 역할은 무엇이었나요?\",\"rationale\":\"역할 확인\",\"origin\":\"ANSWER\"}]}")
                .expect(200);
        JsonNode followUp = apiGet(second, "/api/v1/rooms/" + roomId + "/follow-ups").expect(200).json.get("items").get(0);
        final String recId = followUp.get("id").asText();
        assertThat(recId).startsWith("EFR");
        assertThat(followUp.get("clientId").asText()).isEqualTo("f-2-1");
        assertThat(followUp.get("used").asBoolean()).isFalse();
        api(HttpMethod.POST, second, "/api/v1/follow-ups/" + recId + "/use", "{\"method\":\"NOPE\"}").expect(400);
        JsonNode adopted = api(HttpMethod.POST, second, "/api/v1/follow-ups/" + recId + "/use", "{\"method\":\"SPOKEN\"}").expect(200).json;
        assertThat(adopted.get("id").asText()).isEqualTo(recId);
        assertThat(question(second, key, recId)).isNotNull();
        assertThat(question(first, key, recId)).isNull();
        assertThat(apiGet(second, "/api/v1/rooms/" + roomId + "/follow-ups").expect(200).json.get("items").get(0).get("used").asBoolean()).isTrue();
        assertThat(apiGet(first, "/api/v1/rooms/" + roomId + "/follow-ups").expect(200).json.get("items").get(0).get("used").asBoolean()).isFalse();
        // 채택 방법은 나의 것만 온다: 방에 다시 들어온 화면이 "말로 물어 채택됨"을 다시 보여 준다
        assertThat(apiGet(second, "/api/v1/rooms/" + roomId + "/follow-ups").expect(200).json.get("items").get(0).get("usedMethod").asText()).isEqualTo("SPOKEN");
        assertThat(apiGet(first, "/api/v1/rooms/" + roomId + "/follow-ups").expect(200).json.get("items").get(0).get("usedMethod").isNull()).isTrue();

        // 내 물었음: 표시하고 지운다. 면접 키(interviewId)는 꼭 보낸다
        final String iv = "\"interviewId\":\"" + key + "\"";
        assertThat(api(HttpMethod.PATCH, second, "/api/v1/questions/" + recId, "{" + iv + ",\"asked\":true,\"askedAtSeq\":2}").expect(200).json
                .get("askedAtSeq").asInt()).isEqualTo(2);
        assertThat(api(HttpMethod.PATCH, second, "/api/v1/questions/" + recId, "{" + iv + ",\"asked\":false}").expect(200).json.get("asked")
                .asBoolean()).isFalse();
        assertThat(api(HttpMethod.PATCH, second, "/api/v1/questions/" + recId, "{\"asked\":true}").expect(400).json.get("code").asText())
                .isEqualTo("VALIDATION");
        api(HttpMethod.PATCH, first, "/api/v1/questions/EQI2099010199999999", "{" + iv + ",\"asked\":true}").expect(404);
        // 다른 면접위원의 목록에만 있는 채택(둘째만 채택했다)은 첫째에게 없는 질문이다
        assertThat(api(HttpMethod.PATCH, first, "/api/v1/questions/" + recId, "{" + iv + ",\"asked\":true}").expect(404).json.get("code").asText())
                .isEqualTo("QUESTION_NOT_FOUND");
        // 내가 면접위원이 아닌 면접
        assertThat(api(HttpMethod.PATCH, first, "/api/v1/questions/" + recId, "{\"interviewId\":\"EIV2099010199999999\",\"asked\":true}").expect(404)
                .json.get("code").asText()).isEqualTo("MY_INTERVIEW_NOT_FOUND");
        if (matched != null) {
            assertThat(api(HttpMethod.PATCH, second, "/api/v1/questions/" + matched, "{" + iv + ",\"asked\":true}").expect(200).json.get("asked")
                    .asBoolean()).isTrue();
        }
        api(HttpMethod.PATCH, second, "/api/v1/questions/" + recId, "{" + iv + ",\"asked\":true,\"askedAtSeq\":0}").expect(200); // 맞춘 질문(1번 발화)보다 먼저 물은 것으로
        // 리포트 근거에 셀 것: 면접위원마다의 준비된 질문(같은 질문은 한 번) + 둘째가 채택한 꼬리 질문, 물었음은 각자 자기 목록에 한 표시
        java.util.Set<String> prepared = new java.util.HashSet<String>();
        for (JsonNode who : new JsonNode[] { apiGet(first, "/api/v1/interviews/" + key + "/questions").expect(200).json,
                apiGet(second, "/api/v1/interviews/" + key + "/questions").expect(200).json }) {
            for (JsonNode q : who.get("items")) {
                if (q.get("parentQuestionId").isNull() && !"FOLLOW_UP".equals(q.get("source").asText())) {
                    prepared.add(q.get("id").asText());
                }
            }
        }

        // 테스트의 견본에는 질문 유형이 없어 확인할 점이 생기지 않는다: 확인할 점 둘을 넣고, 쓰지 않는 줄(지금 것이 아닌 것 · 다른 면접 종류)은 섞이지 않는지 본다
        ExpRoomAccess.Interview interview = roomAccess.find(key);
        String applicantId = interview.schedule.getApplicantNumber();
        for (ExpKindReport k : kindReportRepository.findByApplicantNumberInAndDeletedFalse(java.util.Collections.singletonList(applicantId))) {
            k.setCurrent(Boolean.FALSE);
            kindReportRepository.save(k);
        }
        kindReport(applicantId, interview.agent.getId(), false, "앞의 리포트");
        for (com.interview.agentconfig.dto.AgentConfigDtos.AgentDto a : agentConfigService.list()) {
            if (!a.getId().equals(interview.agent.getId())) {
                kindReport(applicantId, a.getId(), true, "다른 면접 종류");
                break;
            }
        }
        kindReport(applicantId, interview.agent.getId(), true, "맡은 범위", "이직 사유");

        // 끝내기 → AI 리포트(Agent finalize 뒤 LIVE 전사로)
        JsonNode ended = api(HttpMethod.POST, first, "/api/v1/rooms/" + roomId + "/end", null).expect(200).json;
        assertThat(ended.get("status").asText()).isEqualTo("ENDED");
        assertThat(ended.get("endedBy").asText()).isEqualTo(firstName);
        assertThat(ended.get("startedBy").asText()).isEqualTo(firstName);
        api(HttpMethod.POST, first, "/api/v1/rooms/" + roomId + "/ticket", "{\"audio\":true}").expect(409);
        await("AI 리포트", new Callable<Boolean>() {
            @Override
            public Boolean call() throws Exception {
                return "SUCCEEDED".equals(apiGet(admin, "/api/v1/experienced/reports/" + key).expect(200).json.path("report").path("status").asText());
            }
        });
        JsonNode report = apiGet(admin, "/api/v1/experienced/reports/" + key).expect(200).json;
        assertThat(report.get("report").get("content").get("headline").asText()).isNotEmpty();
        assertThat(report.get("status").asText()).isEqualTo("DONE");
        JsonNode basis = report.get("report").get("content").get("basis");
        assertThat(basis.get("questions").asInt()).as("준비된 질문 + 채택한 꼬리 질문 하나").isEqualTo(prepared.size() + 1);
        assertThat(basis.get("asked").asInt()).as("맞춘 질문(두 사람이 표시해도 하나) + 둘째가 물은 꼬리 질문").isEqualTo((matched == null ? 0 : 1) + 1);
        assertThat(((FakeAgentClient) agentClient).getFinalizedRooms()).contains(roomId);
        // 면접 전에 만든 확인할 점을 리포트 요청에 싣고, 점마다 확인됐는지를 같은 차례로 돌려준다(2026-12-16)
        com.interview.agent.dto.AgentDtos.ReportRequest sentRequest = null;
        for (Object o : ((FakeAgentClient) agentClient).getRecorded()) {
            if (o instanceof com.interview.agent.dto.AgentDtos.ReportRequest) {
                sentRequest = (com.interview.agent.dto.AgentDtos.ReportRequest) o;
            }
        }
        assertThat(sentRequest).isNotNull();
        assertThat(sentRequest.getCheckPoints()).extracting("title").containsExactly("맡은 범위", "이직 사유");
        assertThat(sentRequest.getCheckPoints()).extracting("detail").containsExactly("맡은 범위을 물어 확인한다", "이직 사유을 물어 확인한다");
        // 지원자 요약은 그 면접 종류의 핵심 이력에서 옮긴다(2026-12-24. 공통 요약은 이제 만들지 않는다)
        assertThat(sentRequest.getBriefingSummary().get("headline").asText()).isEqualTo("맡은 범위 이력");
        assertThat(sentRequest.getBriefingSummary().get("keyPoints").get(0).asText()).isEqualTo("맡은 범위 이력: 지원서에 적은 것");
        assertThat(sentRequest.getBriefingSummary().get("keyPoints").size()).isEqualTo(1);
        JsonNode checks = report.get("report").get("content").get("checks");
        assertThat(checks.size()).isEqualTo(sentRequest.getCheckPoints().size());
        for (int i = 0; i < checks.size(); i++) {
            assertThat(checks.get(i).get("title").asText()).isEqualTo(sentRequest.getCheckPoints().get(i).getTitle());
            assertThat(checks.get(i).get("typeName").asText()).isEqualTo(sentRequest.getCheckPoints().get(i).getQuestionTypeName());
            assertThat(checks.get(i).get("status").asText()).isIn("CONFIRMED", "PARTIAL", "NOT_CONFIRMED");
        }
        assertThat(checks.get(0).get("status").asText()).isEqualTo("CONFIRMED");
        assertThat(checks.get(0).get("quote").asText()).isEqualTo("답입니다.");
        // 관리자가 정한 리포트 작성과 실제로 물은 질문을 요청에 싣고(고친 사람은 싣지 않는다), 리포트 항목마다 하나씩 화면의 모양으로 옮긴다(2026-12-25)
        com.interview.agentconfig.dto.AgentConfigDtos.ReportDto setting = reportSettingService.get(interview.agent.getId());
        assertThat(setting.getItems()).isNotEmpty();
        java.util.List<Object> itemIds = new java.util.ArrayList<Object>();
        for (com.interview.agentconfig.dto.AgentConfigDtos.ReportItemDto item : setting.getItems()) {
            itemIds.add(item.getId());
        }
        assertThat(sentRequest.getReportSetting().getItems()).extracting("id").containsExactlyElementsOf(itemIds);
        assertThat(sentRequest.getReportSetting().getPrompt()).isEqualTo(setting.getPrompt());
        assertThat(objectMapper.writeValueAsString(sentRequest)).contains("\"reportSetting\"").doesNotContain("updatedBy").doesNotContain("updatedAt");
        assertThat(sentRequest.getApplicantDetailType()).isEqualTo(com.interview.experienced.common.service.ExpTypes.toAgent(interview.agent.getApplicantType()));
        assertThat(sentRequest.getAskedQuestions()).hasSize(basis.get("asked").asInt());
        assertThat(sentRequest.getAskedQuestions()).extracting("kind").as("물은 차례대로: 0번 발화 때 물은 꼬리 질문이 1번 발화의 준비된 질문보다 앞")
                .containsExactlyElementsOf(matched == null ? java.util.Arrays.asList("FOLLOW_UP") : java.util.Arrays.asList("FOLLOW_UP", "PREPARED"));
        assertThat(sentRequest.getAskedQuestions()).extracting("text").doesNotContainNull().doesNotContain("");
        JsonNode items = report.get("report").get("content").get("items");
        assertThat(items.size()).isEqualTo(setting.getItems().size());
        for (int i = 0; i < items.size(); i++) {
            assertThat(items.get(i).get("name").asText()).isEqualTo(setting.getItems().get(i).getName());
            assertThat(items.get(i).get("description").asText()).isEqualTo(setting.getItems().get(i).getDescription());
            assertThat(items.get(i).get("good").isNull()).as("켠 칸만 채운다: 잘 드러난 부분").isEqualTo(!setting.getInclude().isGood());
            assertThat(items.get(i).get("weak").isNull()).as("켠 칸만 채운다: 미흡했던 부분").isEqualTo(!setting.getInclude().isBad());
            assertThat(items.get(i).get("unknown").isNull()).isTrue();
        }

        // 보정 전사가 오면 방에 표시하고 리포트를 다시 만든다
        assertThat(internal(HttpMethod.PUT, "/internal/v1/rooms/" + roomId + "/refined-transcript",
                "{\"sttModel\":\"fake-stt\",\"items\":[{\"seq\":1,\"speaker\":\"INTERVIEWER\",\"speakerMethod\":\"QUESTION_MATCH\",\"rawText\":\"질문\","
                        + "\"refinedText\":\"질문.\",\"startMs\":0,\"endMs\":3000,\"matchedQuestionId\":null}]}")
                .expect(200).json.get("saved").asInt()).isEqualTo(1);
        assertThat(apiGet(first, "/api/v1/rooms/" + roomId).expect(200).json.get("refined").asBoolean()).isTrue();
        await("보정 전사로 다시 만든 AI 리포트", new Callable<Boolean>() {
            @Override
            public Boolean call() throws Exception {
                JsonNode r = apiGet(admin, "/api/v1/experienced/reports/" + key).expect(200).json.path("report");
                return "SUCCEEDED".equals(r.path("status").asText()) && r.path("content").path("headline").asText().contains("REFINED");
            }
        });

        // Agent 가 답을 못 받아 같은 보정 전사를 다시 보내도 리포트를 다시 만들지 않는다(다시 만들면 같은 메일이 또 나간다. 2026-12-24)
        java.time.LocalDateTime made = reportRepository.findById(key).get().getUpdatedAt();
        String again = "{\"sttModel\":\"fake-stt\",\"items\":[{\"seq\":1,\"speaker\":\"INTERVIEWER\",\"speakerMethod\":\"QUESTION_MATCH\",\"rawText\":\"질문\","
                + "\"refinedText\":\"질문.\",\"startMs\":0,\"endMs\":3000,\"matchedQuestionId\":null}]}";
        assertThat(internal(HttpMethod.PUT, "/internal/v1/rooms/" + roomId + "/refined-transcript", again).expect(200).json.get("saved").asInt()).isEqualTo(1);
        assertThat(reportRepository.findById(key).get().getUpdatedAt()).isEqualTo(made);
        assertThat(reportRepository.findById(key).get().getReportStatus()).isEqualTo("SUCCEEDED");
        // 다만 리포트가 실패로 끝나 있으면 같은 글이어도 다시 만든다(다시 만들 다른 계기가 없다)
        ExpInterviewReport broken = reportRepository.findById(key).get();
        broken.setReportStatus(ExpInterviewReport.FAILED);
        reportRepository.save(broken);
        internal(HttpMethod.PUT, "/internal/v1/rooms/" + roomId + "/refined-transcript", again).expect(200);
        await("실패한 리포트는 같은 보정 전사로도 다시 만든다", new Callable<Boolean>() {
            @Override
            public Boolean call() throws Exception {
                return "SUCCEEDED".equals(apiGet(admin, "/api/v1/experienced/reports/" + key).expect(200).json.path("report").path("status").asText());
            }
        });
        // 다시 받아 적은 말이 이미 들어온 방에 "오지 않는다"는 알림이 늦게 와도 메일 줄을 넣지 않는다(메일 설정은 이 확인 동안만 켠다)
        String mode = mailProperties.getMode();
        mailProperties.setMode("log");
        try {
            internal(HttpMethod.POST, "/internal/v1/rooms/" + roomId + "/events",
                    "{\"type\":\"POST_STT_FAILED\",\"message\":\"m\",\"data\":{\"willRetry\":false}}").expect(200);
            assertThat(mailRepository.existsByInterviewId(key)).isFalse();
        } finally {
            mailProperties.setMode(mode);
        }

        // 메일 설정이 꺼져 있으면(기본) 보내지 않음
        JsonNode mine = apiGet(first, "/api/v1/me/experienced/interviews/" + key).expect(200).json;
        assertThat(mine.get("status").asText()).isEqualTo("DONE");
        assertThat(mine.get("myMail").get("status").asText()).isEqualTo("SKIPPED");
        assertThat(mine.get("myMail").get("skipReason").asText()).isEqualTo("MAIL_OFF");
        // 면접 후 대화 전체(2026-12-16): 지금 쓰는 받아 적은 말(보정 전사)을 순서대로
        JsonNode transcript = mine.get("transcript");
        assertThat(transcript.size()).isEqualTo(apiGet(first, "/api/v1/rooms/" + roomId + "/utterances").expect(200).json.get("items").size()).isGreaterThan(0);
        assertThat(transcript.get(0).get("seq").asInt()).isEqualTo(1);
        assertThat(transcript.get(0).has("speaker")).isTrue();

        // 메일 본문에도 확인 결과를 글로 싣는다
        assertThat(ExpMailWork.body("지원자", new ExpInterviewSchedule(), com.interview.common.json.Json.object().set("checkResults",
                com.interview.common.json.Json.array().add(com.interview.common.json.Json.object().put("title", "이직 사유").put("status", "PARTIAL")
                        .put("finding", "일부만 답함"))), true)).contains("- 일부 확인 · 이직 사유: 일부만 답함").contains("면접 뒤 다시 받아 적은 대화 내용으로 AI가");
        // 리포트 항목마다 잘 드러난 부분 · 미흡했던 부분 · 판단할 수 없는 까닭을 싣고, 비어 있는 것은 줄을 만들지 않는다(2026-12-25)
        com.fasterxml.jackson.databind.node.ObjectNode withItems = com.interview.common.json.Json.object();
        withItems.putArray("competencies").addObject().put("name", "직무 전문성").put("assessment", "").put("weakness", "범위가 불분명했다")
                .put("undetermined", "협업은 묻지 않았다");
        assertThat(ExpMailWork.body("지원자", new ExpInterviewSchedule(), withItems, true))
                .contains("[직무 전문성]\n미흡: 범위가 불분명했다\n확인 안 됨: 협업은 묻지 않았다\n");
        // 다시 받아 적지 못해 면접 중의 글로 만든 리포트면 그렇게 적는다
        assertThat(ExpMailWork.body("지원자", new ExpInterviewSchedule(), com.interview.common.json.Json.object(), false))
                .contains("면접 중에 받아 적은 대화 내용으로(면접 뒤 다시 받아 적지 못했습니다) AI가").doesNotContain("면접 뒤 다시 받아 적은 대화 내용으로");

        // 메일을 켜면: 보낼 때 사내 사람 정보(PersonDirectory)에서 주소를 읽어 그 주소로 보내고 발송 줄에 남긴다(새 DB 구상 3.26).
        // 주소가 없는 사람은 그 까닭으로 실패로 남는다. 메일 설정은 이 테스트 안에서만 켠다(공용 설정을 바꾸지 않는다)
        final String firstNo = row.get("interviewers").get(0).get("employeeNo").asText();
        final String noAddress = row.get("interviewers").get(1).get("employeeNo").asText();
        MailProperties on = new MailProperties();
        on.setMode("log");
        on.setMaxAttempts(1);
        final java.util.List<MailMessage> sent = new java.util.concurrent.CopyOnWriteArrayList<MailMessage>();
        MailSender capture = new MailSender() {
            @Override
            public String mode() {
                return "log";
            }

            @Override
            public void send(MailMessage message) {
                sent.add(message);
            }
        };
        final ExpMailWork work = new ExpMailWork(mailRepository, reportRepository, interviewerRepository, scheduleRepository, applicantRepository,
                sessionRepository,
                new com.interview.user.service.FakePersonDirectory() {
                    @Override
                    public java.util.Optional<Person> findStored(String no) {
                        // 메일 보내기는 저장된 ID 로 사람을 읽는다(findStored. 2026-12-19)
                        String name = super.findStored(no).map(Person::getName).orElse("");
                        return java.util.Optional.of(new Person(no, "", "", "", name, noAddress.equals(no) ? null : no.toLowerCase() + "@mail.example.com"));
                    }
                },
                on, java.util.Collections.<MailSender>singletonList(capture), transactionManager);
        new org.springframework.transaction.support.TransactionTemplate(transactionManager).execute(status -> Integer.valueOf(work.request(key)));
        assertThat(mailRepository.findById(new ExpMailDeliveryKey(key, firstNo)).get().getRecipientEmail()).as("넣을 때는 주소를 남기지 않는다").isNull();
        work.runOnce();
        ExpMailDelivery done = mailRepository.findById(new ExpMailDeliveryKey(key, firstNo)).get();
        assertThat(done.getDeliveryStatus()).isEqualTo(ExpInterviewReport.SUCCEEDED);
        assertThat(done.getRecipientEmail()).isEqualTo(firstNo.toLowerCase() + "@mail.example.com");
        MailMessage toFirst = sent.stream().filter(m -> firstNo.equals(m.getEmployeeNo())).findFirst().get();
        assertThat(toFirst.getRecipientEmail()).isEqualTo(done.getRecipientEmail());
        assertThat(toFirst.getRecipientId()).isNotEmpty();
        assertThat(toFirst.getBody()).as("다시 받아 적은 말이 들어온 방의 메일").contains("면접 뒤 다시 받아 적은 대화 내용으로 AI가");
        ExpMailDelivery missing = mailRepository.findById(new ExpMailDeliveryKey(key, noAddress)).get();
        assertThat(missing.getDeliveryStatus()).isEqualTo(ExpInterviewReport.FAILED);
        assertThat(missing.getFailureReason()).contains("메일 주소가 없습니다");
        assertThat(missing.getRecipientEmail()).isNull();
        assertThat(sent.stream().noneMatch(m -> noAddress.equals(m.getEmployeeNo()))).isTrue();
    }

    /** 그 면접위원의 질문 목록에서 그 id 의 질문. 없으면 null. */
    private JsonNode question(String token, String key, String id) throws Exception {
        for (JsonNode q : apiGet(token, "/api/v1/interviews/" + key + "/questions").expect(200).json.get("items")) {
            if (id.equals(q.get("id").asText())) {
                return q;
            }
        }
        return null;
    }
}
