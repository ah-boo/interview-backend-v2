package com.interview.questionbank;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;

import com.fasterxml.jackson.databind.JsonNode;
import com.interview.support.ApiTestSupport;

/**
 * 질문 은행과 에이전트(면접 종류) 연결: 질문에 agentId 를 달고, agentId 로 거르고,
 * 질문이 달린 면접 종류는 지우기 · 코드 바꾸기가 409 AGENT_IN_USE 가 된다.
 * 테스트가 만든 질문과 면접 종류는 끝나면 지운다(처음 넣은 면접 종류에 질문이 남지 않게).
 */
class QuestionBankAgentTest extends ApiTestSupport {

    private static final String BANK = "/api/v1/question-bank";
    private static final String AGENTS = "/api/v1/agents";

    private String admin;
    private final List<Long> createdItems = new ArrayList<Long>();
    private final List<String> createdKinds = new ArrayList<String>();

    @BeforeEach
    void setUp() throws Exception {
        admin = login("E1001");
    }

    /** 질문을 먼저 지워야 면접 종류를 지울 수 있다. */
    @AfterEach
    void cleanUp() throws Exception {
        for (Long id : createdItems) {
            api(HttpMethod.DELETE, admin, BANK + "/" + id, null);
        }
        for (String id : createdKinds) {
            api(HttpMethod.DELETE, admin, AGENTS + "/" + id, null);
        }
        createdItems.clear();
        createdKinds.clear();
    }

    @Test
    void addWithAgentFillsInterviewTypeFromTheAgent() throws Exception {
        // 처음 넣은 경력 · 기업경력 · 직무 면접(코드 JOB, 사용 Y, 면접 AI Y): interviewType 은 그 코드.
        String seededJob = seededId("EXPERIENCED", "CAREER", "JOB");
        JsonNode added = add("{\"jobCode\":\" SW \",\"category\":\" CS기초 \",\"agentId\":\"" + seededJob + "\",\"interviewType\":\"PERSONALITY\",\"text\":\"  에이전트에 단 질문 하나  \"}").expect(200).json;
        remember(added);
        assertThat(added.get("agentId").asText()).isEqualTo(seededJob);
        // 보낸 interviewType 이 아니라 에이전트의 면접 종류 코드로 채운다.
        assertThat(added.get("interviewType").asText()).isEqualTo("JOB");
        assertThat(added.get("jobCode").asText()).isEqualTo("SW");
        assertThat(added.get("category").asText()).isEqualTo("CS기초");
        assertThat(added.get("text").asText()).isEqualTo("에이전트에 단 질문 하나");

        // 코드가 JOB · PERSONALITY 가 아닌 면접 종류: interviewType 은 null.
        String custom = newUsableKind("은행검증 면접", "T_BANK1");
        JsonNode other = add("{\"jobCode\":\"AI\",\"agentId\":\"" + custom + "\",\"text\":\"다른 면접 종류에 단 질문\"}").expect(200).json;
        remember(other);
        assertThat(other.get("agentId").asText()).isEqualTo(custom);
        assertThat(other.get("interviewType").isNull()).isTrue();
        assertThat(other.get("jobName").asText()).as("분야 이름(코드 그룹 QUESTION_BANK_FIELD)").isEqualTo("AI");
    }

    /** 분야는 코드 그룹 QUESTION_BANK_FIELD 에서 꼭 고르고, 분류는 50자까지(2026-12-06. agentId 를 보낼 때만). */
    @Test
    void fieldComesFromCodesAndCategoryIsShort() throws Exception {
        JsonNode fields = apiGet(login("E1002"), BANK + "/fields").expect(200).json.get("items");
        assertThat(fields.size()).isGreaterThanOrEqualTo(3);
        assertThat(fields.get(0).get("code").asText()).isEqualTo("SW");
        assertThat(fields.get(0).get("name").asText()).isEqualTo("SW");
        String usable = newUsableKind("분야검증 면접", "T_BANK9");
        assertError(add("{\"agentId\":\"" + usable + "\",\"text\":\"질문\"}"), "BANK_FIELD", "분야를 골라 주세요.");
        assertError(add("{\"jobCode\":\"NOPE\",\"agentId\":\"" + usable + "\",\"text\":\"질문\"}"), "BANK_FIELD", "분야를 골라 주세요.");
        StringBuilder longCategory = new StringBuilder();
        for (int i = 0; i < 51; i++) {
            longCategory.append('가');
        }
        assertError(add("{\"jobCode\":\"SW\",\"category\":\"" + longCategory + "\",\"agentId\":\"" + usable + "\",\"text\":\"질문\"}"),
                "BANK_CATEGORY", "분류는 50자까지 적을 수 있습니다.");
        assertThat(apiGet(admin, BANK + "?agentId=" + usable).expect(200).json.get("items")).isEmpty();
    }

    @Test
    void addWithAgentChecksAgentThenText() throws Exception {
        // 없는 에이전트: 글이 비어 있어도 에이전트 오류가 먼저다.
        assertError(add("{\"agentId\":\"AGT1999010100000001\",\"text\":\"\"}"), "BANK_AGENT", "에이전트를 골라 주세요.");

        // 사용 여부가 꺼진 에이전트(새 면접 종류는 사용 여부 N 으로 시작한다).
        String off = newKind("꺼진 은행검증 면접", "T_BANK2", true);
        assertError(add("{\"agentId\":\"" + off + "\",\"text\":\"질문\"}"), "BANK_AGENT_OFF", "면접 AI를 쓰는 에이전트만 고를 수 있습니다.");

        // 면접 AI 사용 여부가 꺼진 에이전트(처음 넣은 신입 면접 종류는 면접 AI N).
        String noLive = seededId("NEW_GRAD", "OPEN", "JOB");
        assertError(add("{\"agentId\":\"" + noLive + "\",\"text\":\"질문\"}"), "BANK_AGENT_OFF", "면접 AI를 쓰는 에이전트만 고를 수 있습니다.");

        // 글이 빈 질문.
        String usable = newUsableKind("글검증 면접", "T_BANK3");
        assertError(add("{\"agentId\":\"" + usable + "\",\"text\":\"   \"}"), "BANK_TEXT", "질문을 적어 주세요.");
        assertError(add("{\"agentId\":\"" + usable + "\"}"), "BANK_TEXT", "질문을 적어 주세요.");

        // 막힌 요청은 아무것도 넣지 않았다.
        assertThat(apiGet(admin, BANK + "?agentId=" + usable).expect(200).json.get("items")).isEmpty();
        assertThat(apiGet(admin, BANK + "?agentId=" + off).expect(200).json.get("items")).isEmpty();
    }

    @Test
    void addWithoutAgentWorksAsBefore() throws Exception {
        JsonNode added = add("{\"jobCode\":\"SW\",\"interviewType\":\"PERSONALITY\",\"category\":\"기타\",\"text\":\"에이전트 없이 넣은 질문\"}")
                .expect(200).json;
        remember(added);
        assertThat(added.get("agentId").isNull()).isTrue();
        assertThat(added.get("interviewType").asText()).isEqualTo("PERSONALITY");

        // 글이 비면 예전과 같은 오류(VALIDATION_FAILED, details.text).
        Result blank = add("{\"jobCode\":\"SW\",\"text\":\"\"}").expect(400);
        assertThat(blank.json.get("code").asText()).isEqualTo("VALIDATION_FAILED");
        assertThat(blank.json.get("message").asText()).isEqualTo("입력값이 올바르지 않습니다.");
        assertThat(blank.json.get("details").get("text").asText()).isEqualTo("질문 내용은 필수입니다.");
        assertThat(add("{\"jobCode\":\"SW\"}").expect(400).json.get("code").asText()).isEqualTo("VALIDATION_FAILED");

        // 관리자가 아니면 403.
        api(HttpMethod.POST, login("E1002"), BANK, "{\"agentId\":1,\"text\":\"질문\"}").expect(403);
    }

    @Test
    void searchFiltersByAgent() throws Exception {
        String first = newUsableKind("거르기검증 면접 가", "T_BANK4");
        String second = newUsableKind("거르기검증 면접 나", "T_BANK5");
        long a1 = remember(add("{\"jobCode\":\"SW\",\"agentId\":\"" + first + "\",\"text\":\"거르기검증 사과 질문\"}").expect(200).json);
        long a2 = remember(add("{\"jobCode\":\"HW\",\"agentId\":\"" + first + "\",\"text\":\"거르기검증 배 질문\"}").expect(200).json);
        long b1 = remember(add("{\"jobCode\":\"SW\",\"agentId\":\"" + second + "\",\"text\":\"거르기검증 사과 질문 둘\"}").expect(200).json);

        assertThat(ids(apiGet(admin, BANK + "?agentId=" + first).expect(200).json)).containsExactly(a1, a2);
        assertThat(ids(apiGet(admin, BANK + "?agentId=" + second).expect(200).json)).containsExactly(b1);
        // 기존 조건(jobCode, q)과 함께 쓴다.
        assertThat(ids(apiGet(admin, BANK + "?agentId=" + first + "&q=사과").expect(200).json)).containsExactly(a1);
        assertThat(ids(apiGet(admin, BANK + "?agentId=" + first + "&jobCode=HW").expect(200).json)).containsExactly(a2);
        // agentId 를 주지 않으면 모두 온다(에이전트가 없는 질문도).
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

        long q1 = remember(add("{\"jobCode\":\"SW\",\"agentId\":\"" + kind + "\",\"text\":\"쓰임검증 질문 하나\"}").expect(200).json);
        long q2 = remember(add("{\"jobCode\":\"SW\",\"agentId\":\"" + kind + "\",\"text\":\"쓰임검증 질문 둘\"}").expect(200).json);

        // 하나를 읽을 때도, 목록에서도 질문 수를 센다.
        JsonNode use = apiGet(admin, AGENTS + "/" + kind).expect(200).json.get("use");
        assertThat(use.get("bank").asInt()).isEqualTo(2);
        assertThat(use.get("applicants").asInt()).isZero();
        assertThat(use.get("interviews").asInt()).isZero();
        assertThat(use.get("any").asBoolean()).isTrue();
        for (JsonNode a : apiGet(admin, AGENTS).expect(200).json.get("items")) {
            assertThat(a.get("use").get("bank").asInt()).isEqualTo(kind.equals(a.get("id").asText()) ? 2 : 0);
        }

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

        // 질문을 모두 지우면 다시 지울 수 있다.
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

    private long remember(JsonNode item) {
        long id = item.get("id").asLong();
        createdItems.add(Long.valueOf(id));
        return id;
    }

    private static void assertError(Result result, String code, String message) {
        result.expect(400);
        assertThat(result.json.get("code").asText()).isEqualTo(code);
        assertThat(result.json.get("message").asText()).isEqualTo(message);
    }

    private static List<Long> ids(JsonNode list) {
        List<Long> ids = new ArrayList<Long>();
        for (JsonNode item : list.get("items")) {
            ids.add(Long.valueOf(item.get("id").asLong()));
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
