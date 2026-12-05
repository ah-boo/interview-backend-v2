package com.interview.agentconfig;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;

import com.interview.support.ApiTestSupport;

/**
 * 에이전트 설정의 글자 수 · 개수 상한(새 DB 구상의 칸 길이, 2026-12-05): 지침 · 질문 생성 기준(CLOB) 4,000자,
 * 대상 조건 · 질문 예시 · 금지 질문 1,000자, 설명 · 대체 질문 · 리포트 항목의 기준 500자, 이름 100자, 리포트 항목 30개.
 * 글자 수를 넘으면 400 TEXT_TOO_LONG, 개수를 넘으면 400 VALIDATION, 상한에 딱 맞으면 저장된다.
 * 테스트가 만든 면접 종류는 끝나면 지운다(설정도 함께 지워진다).
 */
class AgentConfigTextLimitTest extends ApiTestSupport {

    private static final String AGENTS = "/api/v1/agents";

    private String admin;
    private final List<String> createdKinds = new ArrayList<String>();

    @BeforeEach
    void setUp() throws Exception {
        admin = login("E1001");
    }

    @AfterEach
    void cleanUp() throws Exception {
        for (String id : createdKinds) {
            api(HttpMethod.DELETE, admin, AGENTS + "/" + id, null);
        }
        createdKinds.clear();
    }

    @Test
    void followUpGuideAndBanAreLimited() throws Exception {
        String url = AGENTS + "/" + newKind("상한검증 면접 가", "T_LIM1") + "/follow-up";
        assertTooLong(api(HttpMethod.PUT, admin, url, "{\"prompt\":\"" + text(4001) + "\",\"count\":3}"),
                "AI에게 주는 지침은 4,000자까지 적을 수 있습니다.");
        assertTooLong(api(HttpMethod.PUT, admin, url, "{\"prompt\":\"지침\",\"count\":3,\"ban\":\"" + text(1001) + "\"}"),
                "금지 질문은 1,000자까지 적을 수 있습니다.");
        // 테스트해 보기도 같은 상한이다.
        assertTooLong(api(HttpMethod.POST, admin, url + "/test", "{\"answer\":\"답변\",\"setting\":{\"prompt\":\"" + text(4001) + "\"}}"),
                "AI에게 주는 지침은 4,000자까지 적을 수 있습니다.");
        // 막힌 요청은 저장되지 않았다.
        assertThat(apiGet(admin, url).expect(200).json.get("updatedAt").isNull()).isTrue();

        // 상한에 딱 맞는 글은 저장된다.
        api(HttpMethod.PUT, admin, url, "{\"prompt\":\"" + text(4000) + "\",\"count\":3,\"ban\":\"" + text(1000) + "\"}").expect(200);
        assertThat(apiGet(admin, url).expect(200).json.get("prompt").asText()).hasSize(4000);
    }

    @Test
    void reportItemsAndGuideAreLimited() throws Exception {
        String url = AGENTS + "/" + newKind("상한검증 면접 나", "T_LIM2") + "/report";
        assertInvalid(api(HttpMethod.PUT, admin, url, report(31, "지침")), "리포트 항목은 30개까지 둘 수 있습니다.");
        assertTooLong(api(HttpMethod.PUT, admin, url, report(2, text(4001))), "리포트 작성 지침은 4,000자까지 적을 수 있습니다.");
        assertTooLong(api(HttpMethod.PUT, admin, url, "{\"items\":[{\"name\":\"" + text(101) + "\"}],\"include\":{\"good\":true},\"prompt\":\"지침\"}"),
                "리포트 항목 이름은 100자까지 적을 수 있습니다.");
        assertTooLong(api(HttpMethod.PUT, admin, url, "{\"items\":[{\"name\":\"항목\",\"description\":\"" + text(501)
                + "\"}],\"include\":{\"good\":true},\"prompt\":\"지침\"}"), "리포트 항목의 기준은 500자까지 적을 수 있습니다.");
        assertThat(apiGet(admin, url).expect(200).json.get("updatedAt").isNull()).isTrue();

        api(HttpMethod.PUT, admin, url, report(30, text(4000))).expect(200);
        assertThat(apiGet(admin, url).expect(200).json.get("items")).hasSize(30);
        api(HttpMethod.PUT, admin, url, "{\"items\":[{\"name\":\"" + text(100) + "\",\"description\":\"" + text(500)
                + "\"}],\"include\":{\"good\":true},\"prompt\":\"지침\"}").expect(200);
    }

    @Test
    void questionTypeTextsAreLimited() throws Exception {
        String kind = newKind("상한검증 면접 다", "T_LIM3");
        String ban = AGENTS + "/" + kind + "/question-ban";
        assertTooLong(api(HttpMethod.PUT, admin, ban, "{\"ban\":\"" + text(1001) + "\"}"), "공통 금지 질문은 1,000자까지 적을 수 있습니다.");
        api(HttpMethod.PUT, admin, ban, "{\"ban\":\"" + text(1000) + "\"}").expect(200);

        String types = AGENTS + "/" + kind + "/question-types";
        assertTooLong(api(HttpMethod.POST, admin, types, type(text(101), "설명", "기준", "조건", "예시", "대체", "금지")),
                "질문 유형 이름은 100자까지 적을 수 있습니다.");
        assertTooLong(api(HttpMethod.POST, admin, types, type("설명이 긴 유형", text(501), "기준", "조건", "예시", "대체", "금지")),
                "설명은 500자까지 적을 수 있습니다.");
        assertTooLong(api(HttpMethod.POST, admin, types, type("기준이 긴 유형", "설명", text(4001), "조건", "예시", "대체", "금지")),
                "질문 생성 기준은 4,000자까지 적을 수 있습니다.");
        assertTooLong(api(HttpMethod.POST, admin, types, type("조건이 긴 유형", "설명", "기준", text(1001), "예시", "대체", "금지")),
                "대상 조건은 1,000자까지 적을 수 있습니다.");
        assertTooLong(api(HttpMethod.POST, admin, types, type("예시가 긴 유형", "설명", "기준", "조건", text(1001), "대체", "금지")),
                "질문 예시는 1,000자까지 적을 수 있습니다.");
        assertTooLong(api(HttpMethod.POST, admin, types, type("대체 질문이 긴 유형", "설명", "기준", "조건", "예시", text(501), "금지")),
                "대체 질문은 500자까지 적을 수 있습니다.");
        assertTooLong(api(HttpMethod.POST, admin, types, type("금지가 긴 유형", "설명", "기준", "조건", "예시", "대체", text(1001))),
                "금지 질문은 1,000자까지 적을 수 있습니다.");
        // 대상 조건 테스트도 같은 상한이다.
        assertTooLong(api(HttpMethod.POST, admin, types + "/test", "{\"rule\":\"" + text(1001) + "\"}"), "대상 조건은 1,000자까지 적을 수 있습니다.");
        // 막힌 요청은 아무것도 넣지 않았다.
        assertThat(apiGet(admin, types).expect(200).json.get("items")).isEmpty();

        // 상한에 딱 맞으면 저장된다.
        String typeId = api(HttpMethod.POST, admin, types, type(text(100), text(500), text(4000), text(1000), text(1000), text(500), text(1000)))
                .expect(200).json.get("id").asText();
        assertThat(apiGet(admin, types).expect(200).json.get("items").get(0).get("rule").asText()).hasSize(1000);
        // 고칠 때도 같은 상한이다.
        assertTooLong(api(HttpMethod.PUT, admin, types + "/" + typeId, type("상한에 맞는 유형", "설명", text(4001), "조건", "예시", "대체", "금지")),
                "질문 생성 기준은 4,000자까지 적을 수 있습니다.");
    }

    // ---- 도우미 ----

    private static void assertInvalid(Result result, String message) {
        result.expect(400);
        assertThat(result.json.get("code").asText()).isEqualTo("VALIDATION");
        assertThat(result.json.get("message").asText()).isEqualTo(message);
    }

    private static void assertTooLong(Result result, String message) {
        result.expect(400);
        assertThat(result.json.get("code").asText()).isEqualTo("TEXT_TOO_LONG");
        assertThat(result.json.get("message").asText()).isEqualTo(message);
    }

    /** 그 글자 수의 글. */
    private static String text(int length) {
        char[] chars = new char[length];
        Arrays.fill(chars, '가');
        return new String(chars);
    }

    private static String report(int itemCount, String prompt) {
        StringBuilder items = new StringBuilder();
        for (int n = 1; n <= itemCount; n++) {
            items.append(n == 1 ? "" : ",").append("{\"name\":\"항목 ").append(n).append("\",\"description\":\"기준\"}");
        }
        return "{\"items\":[" + items + "],\"include\":{\"good\":true},\"prompt\":\"" + prompt + "\"}";
    }

    private static String type(String name, String description, String criteria, String rule, String examples, String fallback, String ban) {
        return "{\"name\":\"" + name + "\",\"description\":\"" + description + "\",\"criteria\":\"" + criteria
                + "\",\"target\":\"RULE\",\"rule\":\"" + rule + "\",\"examples\":\"" + examples + "\",\"fallback\":\"" + fallback
                + "\",\"ban\":\"" + ban + "\"}";
    }

    /** 경력 · 기업경력+박사 유형에 면접 종류를 새로 만든다. */
    private String newKind(String name, String code) throws Exception {
        String id = api(HttpMethod.POST, admin, AGENTS, "{\"track\":\"EXPERIENCED\",\"applicantType\":\"CAREER_PHD\",\"name\":\"" + name
                + "\",\"code\":\"" + code + "\",\"liveEnabled\":true}").expect(200).json.get("id").asText();
        createdKinds.add(id);
        return id;
    }
}
