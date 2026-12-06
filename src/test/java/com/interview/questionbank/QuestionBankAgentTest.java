package com.interview.questionbank;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;

import com.fasterxml.jackson.databind.JsonNode;
import com.interview.support.ApiTestSupport;

/**
 * 질문 은행(API 명세 9.5, 새 DB 구상 `question_bank`): 질문은 에이전트마다 두고, 같은 에이전트의 같은 글은 409,
 * 지우면 지움 표시한다. 질문이 달린 면접 종류는 지우기 · 코드 바꾸기가 409 AGENT_IN_USE 다.
 * 테스트가 만든 질문과 면접 종류는 끝나면 지운다.
 */
class QuestionBankAgentTest extends ApiTestSupport {

    private static final String BANK = "/api/v1/question-bank";
    private static final String AGENTS = "/api/v1/agents";

    @Autowired
    private QuestionBankEntryRepository repository;

    private String admin;
    private final List<String> createdItems = new ArrayList<String>();
    private final List<String> createdKinds = new ArrayList<String>();

    @BeforeEach
    void setUp() throws Exception {
        admin = login("E1001");
    }

    /** 질문을 먼저 지워야 면접 종류를 지울 수 있다. */
    @AfterEach
    void cleanUp() throws Exception {
        for (String id : createdItems) {
            api(HttpMethod.DELETE, admin, BANK + "/" + id, null);
        }
        for (String id : createdKinds) {
            api(HttpMethod.DELETE, admin, AGENTS + "/" + id, null);
        }
        createdItems.clear();
        createdKinds.clear();
    }

    /** 검색어의 % _ 는 글자 그대로 찾는다(2026-12-06 점검 L3. 전에는 q=% 가 모두를 돌려줬다). */
    @Test
    void searchTreatsPercentAndUnderscoreLiterally() throws Exception {
        String seededJob = seededId("EXPERIENCED", "CAREER", "JOB");
        String id = remember(add("{\"jobCode\":\"SW\",\"agentId\":\"" + seededJob + "\",\"text\":\"응답 시간을 50% 줄인 방법_사례\"}").expect(200).json);
        assertThat(search("_")).as("q=_").containsExactly(id);
        assertThat(search("%25")).as("q=%").containsExactly(id);
        assertThat(search("50%25%20")).as("q=50% ").containsExactly(id);
        assertThat(QuestionBankService.likeLiteral("a%b_c\\d")).isEqualTo("a\\%b\\_c\\\\d");
    }

    @Test
    void addKeepsAgentFieldAndWhoAddedIt() throws Exception {
        String seededJob = seededId("EXPERIENCED", "CAREER", "JOB");
        JsonNode added = add("{\"jobCode\":\" SW \",\"category\":\" CS기초 \",\"agentId\":\"" + seededJob + "\",\"text\":\"  에이전트에 단 질문 하나  \"}").expect(200).json;
        String id = remember(added);
        assertThat(id).matches("^QBK[0-9]{16}$");
        assertThat(added.get("agentId").asText()).isEqualTo(seededJob);
        assertThat(added.get("jobCode").asText()).isEqualTo("SW");
        assertThat(added.get("jobName").asText()).as("분야 이름(코드 그룹 QUESTION_BANK_FIELD)").isEqualTo("SW");
        assertThat(added.get("category").asText()).isEqualTo("CS기초");
        assertThat(added.get("text").asText()).isEqualTo("에이전트에 단 질문 하나");
        // 새 표에 없는 값은 오지 않는다
        assertThat(added.has("interviewType")).isFalse();
        assertThat(added.has("sampleAnswer")).isFalse();

        QuestionBankEntry row = repository.findById(id).get();
        assertThat(row.getCreatedBy()).isEqualTo("E1001");
        assertThat(row.getUpdatedBy()).isEqualTo("E1001");
        assertThat(row.getUpdatedAt()).isEqualTo(row.getCreatedAt());
        assertThat(row.isDeleted()).isFalse();

        // 분류는 비워도 된다(null)
        JsonNode noCategory = add("{\"jobCode\":\"AI\",\"agentId\":\"" + seededJob + "\",\"text\":\"분류 없는 질문\"}").expect(200).json;
        remember(noCategory);
        assertThat(noCategory.get("category").isNull()).isTrue();
    }

    /** 분야는 코드 그룹 QUESTION_BANK_FIELD 에서 꼭 고르고, 분류는 50자까지. */
    @Test
    void fieldComesFromCodesAndCategoryIsShort() throws Exception {
        JsonNode fields = apiGet(login("E1002"), BANK + "/fields").expect(200).json.get("items");
        assertThat(fields.size()).isGreaterThanOrEqualTo(3);
        assertThat(fields.get(0).get("code").asText()).isEqualTo("SW");
        assertThat(fields.get(0).get("name").asText()).isEqualTo("SW");
        String usable = newUsableKind("분야검증 면접", "T_BANK9");
        assertError(add("{\"agentId\":\"" + usable + "\",\"text\":\"질문\"}"), 400, "BANK_FIELD", "분야를 골라 주세요.");
        assertError(add("{\"jobCode\":\"NOPE\",\"agentId\":\"" + usable + "\",\"text\":\"질문\"}"), 400, "BANK_FIELD", "분야를 골라 주세요.");
        StringBuilder longCategory = new StringBuilder();
        for (int i = 0; i < 51; i++) {
            longCategory.append('가');
        }
        assertError(add("{\"jobCode\":\"SW\",\"category\":\"" + longCategory + "\",\"agentId\":\"" + usable + "\",\"text\":\"질문\"}"),
                400, "BANK_CATEGORY", "분류는 50자까지 적을 수 있습니다.");
        assertThat(apiGet(admin, BANK + "?agentId=" + usable).expect(200).json.get("items")).isEmpty();
    }

    @Test
    void addChecksAgentThenText() throws Exception {
        // 에이전트를 보내지 않거나 없는 에이전트: 글이 비어 있어도 에이전트 오류가 먼저다(예전의 에이전트 없는 방식은 없앴다)
        assertError(add("{\"jobCode\":\"SW\",\"interviewType\":\"JOB\",\"text\":\"에이전트 없는 질문\"}"), 400, "BANK_AGENT", "에이전트를 골라 주세요.");
        assertError(add("{\"agentId\":\"  \",\"text\":\"질문\"}"), 400, "BANK_AGENT", "에이전트를 골라 주세요.");
        assertError(add("{\"agentId\":\"AGT1999010100000001\",\"text\":\"\"}"), 400, "BANK_AGENT", "에이전트를 골라 주세요.");

        // 사용 여부가 꺼진 에이전트(새 면접 종류는 사용 여부 N 으로 시작한다).
        String off = newKind("꺼진 은행검증 면접", "T_BANK2", true);
        assertError(add("{\"agentId\":\"" + off + "\",\"text\":\"질문\"}"), 400, "BANK_AGENT_OFF", "면접 AI를 쓰는 에이전트만 고를 수 있습니다.");

        // 면접 AI 사용 여부가 꺼진 에이전트(처음 넣은 신입 면접 종류는 면접 AI N).
        String noLive = seededId("NEW_GRAD", "OPEN", "JOB");
        assertError(add("{\"agentId\":\"" + noLive + "\",\"text\":\"질문\"}"), 400, "BANK_AGENT_OFF", "면접 AI를 쓰는 에이전트만 고를 수 있습니다.");

        // 글이 빈 질문.
        String usable = newUsableKind("글검증 면접", "T_BANK3");
        assertError(add("{\"agentId\":\"" + usable + "\",\"text\":\"   \"}"), 400, "BANK_TEXT", "질문을 적어 주세요.");
        assertError(add("{\"agentId\":\"" + usable + "\"}"), 400, "BANK_TEXT", "질문을 적어 주세요.");

        // 막힌 요청은 아무것도 넣지 않았다.
        assertThat(apiGet(admin, BANK + "?agentId=" + usable).expect(200).json.get("items")).isEmpty();
        assertThat(apiGet(admin, BANK + "?agentId=" + off).expect(200).json.get("items")).isEmpty();

        // 관리자가 아니면 403.
        api(HttpMethod.POST, login("E1002"), BANK, "{\"agentId\":\"" + usable + "\",\"jobCode\":\"SW\",\"text\":\"질문\"}").expect(403);
    }

    /** 같은 에이전트의 지우지 않은 같은 글은 409. 지우면 지움 표시하고 목록에서 빠지며, 같은 글을 다시 넣을 수 있다. */
    @Test
    void sameTextIsRefusedAndDeleteOnlyMarksTheRow() throws Exception {
        String first = newUsableKind("겹침검증 면접 가", "T_BANK7");
        String second = newUsableKind("겹침검증 면접 나", "T_BANK8");
        String q = remember(add("{\"jobCode\":\"SW\",\"agentId\":\"" + first + "\",\"text\":\"겹침검증 질문\"}").expect(200).json);
        assertError(add("{\"jobCode\":\"HW\",\"agentId\":\"" + first + "\",\"text\":\"  겹침검증 질문 \"}"), 409,
                "BANK_QUESTION_EXISTS", "이 에이전트에 같은 질문이 이미 있습니다.");
        // 다른 에이전트에는 같은 글을 넣을 수 있다
        remember(add("{\"jobCode\":\"SW\",\"agentId\":\"" + second + "\",\"text\":\"겹침검증 질문\"}").expect(200).json);

        // 관리자가 아니면 403, 없는 질문은 404
        api(HttpMethod.DELETE, login("E1002"), BANK + "/" + q, null).expect(403);
        assertError(api(HttpMethod.DELETE, admin, BANK + "/QBK1999010100000001", null), 404, "QUESTION_BANK_NOT_FOUND", "질문을 찾을 수 없습니다.");

        api(HttpMethod.DELETE, admin, BANK + "/" + q, null).expect(204);
        QuestionBankEntry row = repository.findById(q).get();
        assertThat(row.isDeleted()).as("줄은 남고 지움 표시만 한다").isTrue();
        assertThat(row.getUpdatedBy()).isEqualTo("E1001");
        assertThat(apiGet(admin, BANK + "?agentId=" + first).expect(200).json.get("items")).isEmpty();
        assertThat(apiGet(admin, BANK + "?q=겹침검증").expect(200).json.get("items")).hasSize(1);
        // 이미 지운 질문은 404
        assertError(api(HttpMethod.DELETE, admin, BANK + "/" + q, null), 404, "QUESTION_BANK_NOT_FOUND", "질문을 찾을 수 없습니다.");
        // 지운 질문과 같은 글은 다시 넣을 수 있다
        String again = remember(add("{\"jobCode\":\"SW\",\"agentId\":\"" + first + "\",\"text\":\"겹침검증 질문\"}").expect(200).json);
        assertThat(again).isNotEqualTo(q);
    }

    @Test
    void searchFiltersByAgent() throws Exception {
        String first = newUsableKind("거르기검증 면접 가", "T_BANK4");
        String second = newUsableKind("거르기검증 면접 나", "T_BANK5");
        String a1 = remember(add("{\"jobCode\":\"SW\",\"agentId\":\"" + first + "\",\"text\":\"거르기검증 사과 질문\"}").expect(200).json);
        String a2 = remember(add("{\"jobCode\":\"HW\",\"agentId\":\"" + first + "\",\"text\":\"거르기검증 배 질문\"}").expect(200).json);
        String b1 = remember(add("{\"jobCode\":\"SW\",\"agentId\":\"" + second + "\",\"text\":\"거르기검증 사과 질문 둘\"}").expect(200).json);

        assertThat(ids(apiGet(admin, BANK + "?agentId=" + first).expect(200).json)).containsExactly(a1, a2);
        assertThat(ids(apiGet(admin, BANK + "?agentId=" + second).expect(200).json)).containsExactly(b1);
        // 다른 조건(jobCode, q)과 함께 쓴다.
        assertThat(ids(apiGet(admin, BANK + "?agentId=" + first + "&q=사과").expect(200).json)).containsExactly(a1);
        assertThat(ids(apiGet(admin, BANK + "?agentId=" + first + "&jobCode=HW").expect(200).json)).containsExactly(a2);
        // agentId 를 주지 않으면 모든 에이전트의 질문이 먼저 넣은 순서로 온다.
        assertThat(ids(apiGet(admin, BANK + "?q=거르기검증").expect(200).json)).containsExactly(a1, a2, b1);
        // 면접위원도 읽을 수 있다.
        assertThat(ids(apiGet(login("E1002"), BANK + "?agentId=" + second).expect(200).json)).containsExactly(b1);
    }

    @Test
    void agentWithBankQuestionsCannotBeDeletedOrRecoded() throws Exception {
        String kind = newUsableKind("쓰임검증 면접", "T_BANK6");
        JsonNode before = apiGet(admin, AGENTS + "/" + kind).expect(200).json.get("use");
        assertThat(before.get("bank").asInt()).isZero();
        assertThat(before.get("any").asBoolean()).isFalse();

        String q1 = remember(add("{\"jobCode\":\"SW\",\"agentId\":\"" + kind + "\",\"text\":\"쓰임검증 질문 하나\"}").expect(200).json);
        String q2 = remember(add("{\"jobCode\":\"SW\",\"agentId\":\"" + kind + "\",\"text\":\"쓰임검증 질문 둘\"}").expect(200).json);

        // 하나를 읽을 때도, 목록에서도 질문 수를 센다.
        JsonNode use = apiGet(admin, AGENTS + "/" + kind).expect(200).json.get("use");
        assertThat(use.get("bank").asInt()).isEqualTo(2);
        assertThat(use.get("applicants").asInt()).isZero();
        assertThat(use.get("interviews").asInt()).isZero();
        assertThat(use.get("any").asBoolean()).isTrue();
        boolean listed = false;
        for (JsonNode a : apiGet(admin, AGENTS).expect(200).json.get("items")) {
            if (kind.equals(a.get("id").asText())) {
                listed = true;
                assertThat(a.get("use").get("bank").asInt()).isEqualTo(2);
            }
        }
        assertThat(listed).isTrue();

        // 지우기 · 코드 바꾸기는 409 AGENT_IN_USE. 이름과 스위치는 바꿀 수 있다.
        Result delete = api(HttpMethod.DELETE, admin, AGENTS + "/" + kind, null).expect(409);
        assertThat(delete.json.get("code").asText()).isEqualTo("AGENT_IN_USE");
        assertThat(delete.json.get("message").asText())
                .isEqualTo("질문 은행의 질문(2개)이 있어 지울 수 없습니다. 대신 사용 여부를 N으로 바꿔 주세요.");
        Result recode = api(HttpMethod.PATCH, admin, AGENTS + "/" + kind, "{\"code\":\"T_BANK6B\"}").expect(409);
        assertThat(recode.json.get("code").asText()).isEqualTo("AGENT_IN_USE");
        assertThat(recode.json.get("message").asText()).isEqualTo("이 면접 종류로 만든 질문이나 면접 일정이 있어 코드를 바꿀 수 없습니다.");
        api(HttpMethod.PATCH, admin, AGENTS + "/" + kind, "{\"code\":\"T_BANK6\",\"name\":\"쓰임검증 면접 둘\",\"enabled\":false}").expect(200);
        assertThat(apiGet(admin, AGENTS + "/" + kind).expect(200).json.get("interviewType").asText()).isEqualTo("T_BANK6");

        // 질문을 모두 지우면(지움 표시) 다시 지울 수 있다.
        api(HttpMethod.DELETE, admin, BANK + "/" + q1, null).expect(204);
        assertThat(apiGet(admin, AGENTS + "/" + kind).expect(200).json.get("use").get("bank").asInt()).isEqualTo(1);
        api(HttpMethod.DELETE, admin, AGENTS + "/" + kind, null).expect(409);
        api(HttpMethod.DELETE, admin, BANK + "/" + q2, null).expect(204);
        api(HttpMethod.DELETE, admin, AGENTS + "/" + kind, null).expect(200);
        apiGet(admin, AGENTS + "/" + kind).expect(404);
    }

    // ---- 도우미 ----

    private Result add(String body) throws Exception {
        return api(HttpMethod.POST, admin, BANK, body);
    }

    private String remember(JsonNode item) {
        String id = item.get("id").asText();
        createdItems.add(id);
        return id;
    }

    private static void assertError(Result result, int status, String code, String message) {
        result.expect(status);
        assertThat(result.json.get("code").asText()).isEqualTo(code);
        assertThat(result.json.get("message").asText()).isEqualTo(message);
    }

    /** 검색. encodedQ 는 이미 인코딩한 글이다(주소를 그대로 보낸다: MockMvc 의 주소 틀은 %를 한 번 더 인코딩한다). */
    private List<String> search(String encodedQ) throws Exception {
        String body = mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(java.net.URI.create(BANK + "?q=" + encodedQ))
                .header("Authorization", "Bearer " + admin)).andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        return ids(objectMapper.readTree(body));
    }

    private static List<String> ids(JsonNode list) {
        List<String> ids = new ArrayList<String>();
        for (JsonNode item : list.get("items")) {
            ids.add(item.get("id").asText());
        }
        return ids;
    }

    /** 경력 · 기업경력+박사 유형에 면접 종류를 새로 만든다(사용 여부 N 으로 시작한다). */
    private String newKind(String name, String code, boolean liveEnabled) throws Exception {
        String id = api(HttpMethod.POST, admin, AGENTS, "{\"track\":\"EXPERIENCED\",\"applicantType\":\"CAREER_PHD\",\"name\":\"" + name
                + "\",\"code\":\"" + code + "\",\"liveEnabled\":" + liveEnabled + "}").expect(200).json.get("id").asText();
        createdKinds.add(id);
        return id;
    }

    /** 사용 여부와 면접 AI 사용 여부가 모두 켜진 새 면접 종류. */
    private String newUsableKind(String name, String code) throws Exception {
        String id = newKind(name, code, true);
        api(HttpMethod.PATCH, admin, AGENTS + "/" + id, "{\"enabled\":true}").expect(200);
        return id;
    }

    /** 처음 넣은 열네 개 가운데 하나의 ID. */
    private String seededId(String track, String applicantType, String interviewType) throws Exception {
        for (JsonNode a : apiGet(admin, AGENTS).expect(200).json.get("items")) {
            if (track.equals(a.get("track").asText()) && applicantType.equals(a.get("applicantType").asText())
                    && interviewType.equals(a.get("interviewType").asText())) {
                return a.get("id").asText();
            }
        }
        throw new AssertionError("처음 넣은 면접 종류가 없습니다: " + track + " " + applicantType + " " + interviewType);
    }
}
