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
 * 에이전트 설정의 글자 수 · 개수 상한(2026-11-29 검토): 지침 · 생성 기준 · 예시 · 금지 글 4000자, 대체 질문 1000자,
 * 리포트 항목 30개, 질문 유형 하나의 대상 조건 20개. 넘으면 400 VALIDATION, 상한에 딱 맞으면 저장된다.
 * 테스트가 만든 면접 종류는 끝나면 지운다(설정도 함께 지워진다).
 */
class AgentConfigTextLimitTest extends ApiTestSupport {

    private static final String AGENTS = "/api/v1/agents";

    private String admin;
    private final List<Long> createdKinds = new ArrayList<Long>();

    @BeforeEach
    void setUp() throws Exception {
        admin = login("E1001");
    }

    @AfterEach
    void cleanUp() throws Exception {
        for (Long id : createdKinds) {
            api(HttpMethod.DELETE, admin, AGENTS + "/" + id, null);
        }
        createdKinds.clear();
    }

    @Test
    void followUpGuideAndBanAreLimited() throws Exception {
        String url = AGENTS + "/" + newKind("상한검증 면접 가", "T_LIM1") + "/follow-up";
        assertInvalid(api(HttpMethod.PUT, admin, url, "{\"prompt\":\"" + text(4001) + "\",\"count\":3}"),
                "AI에게 주는 지침은(는) 4000자까지 쓸 수 있습니다.");
        assertInvalid(api(HttpMethod.PUT, admin, url, "{\"prompt\":\"지침\",\"count\":3,\"ban\":\"" + text(4001) + "\"}"),
                "금지 질문은(는) 4000자까지 쓸 수 있습니다.");
        // 막힌 요청은 저장되지 않았다.
        assertThat(apiGet(admin, url).expect(200).json.get("updatedAt").isNull()).isTrue();

        // 상한에 딱 맞는 글은 저장된다.
        api(HttpMethod.PUT, admin, url, "{\"prompt\":\"" + text(4000) + "\",\"count\":3,\"ban\":\"" + text(4000) + "\"}").expect(200);
        assertThat(apiGet(admin, url).expect(200).json.get("prompt").asText()).hasSize(4000);
    }

    @Test
    void reportItemsAndGuideAreLimited() throws Exception {
        String url = AGENTS + "/" + newKind("상한검증 면접 나", "T_LIM2") + "/report";
        assertInvalid(api(HttpMethod.PUT, admin, url, report(31, "지침")), "리포트 항목은 30개까지 둘 수 있습니다.");
        assertInvalid(api(HttpMethod.PUT, admin, url, report(2, text(4001))), "리포트 작성 지침은(는) 4000자까지 쓸 수 있습니다.");
        assertThat(apiGet(admin, url).expect(200).json.get("updatedAt").isNull()).isTrue();

        api(HttpMethod.PUT, admin, url, report(30, text(4000))).expect(200);
        assertThat(apiGet(admin, url).expect(200).json.get("items")).hasSize(30);
    }

    @Test
    void questionTypeTextsAndConditionsAreLimited() throws Exception {
        long kind = newKind("상한검증 면접 다", "T_LIM3");
        String ban = AGENTS + "/" + kind + "/question-ban";
        assertInvalid(api(HttpMethod.PUT, admin, ban, "{\"ban\":\"" + text(4001) + "\"}"), "공통 금지 질문은(는) 4000자까지 쓸 수 있습니다.");
        api(HttpMethod.PUT, admin, ban, "{\"ban\":\"" + text(4000) + "\"}").expect(200);

        String types = AGENTS + "/" + kind + "/question-types";
        assertInvalid(api(HttpMethod.POST, admin, types, type("기준이 긴 유형", text(4001), "예시", "대체", "금지", 1)),
                "질문 생성 기준은(는) 4000자까지 쓸 수 있습니다.");
        assertInvalid(api(HttpMethod.POST, admin, types, type("예시가 긴 유형", "기준", text(4001), "대체", "금지", 1)),
                "질문 예시은(는) 4000자까지 쓸 수 있습니다.");
        assertInvalid(api(HttpMethod.POST, admin, types, type("대체 질문이 긴 유형", "기준", "예시", text(1001), "금지", 1)),
                "대체 질문은(는) 1000자까지 쓸 수 있습니다.");
        assertInvalid(api(HttpMethod.POST, admin, types, type("금지가 긴 유형", "기준", "예시", "대체", text(4001), 1)),
                "금지 질문은(는) 4000자까지 쓸 수 있습니다.");
        assertInvalid(api(HttpMethod.POST, admin, types, type("조건이 많은 유형", "기준", "예시", "대체", "금지", 21)),
                "대상 조건은 질문 유형 하나에 20개까지 둘 수 있습니다.");
        // 막힌 요청은 아무것도 넣지 않았다.
        assertThat(apiGet(admin, types).expect(200).json.get("items")).isEmpty();

        // 상한에 딱 맞으면 저장된다.
        long typeId = api(HttpMethod.POST, admin, types, type("상한에 맞는 유형", text(4000), text(4000), text(1000), text(4000), 20))
                .expect(200).json.get("id").asLong();
        assertThat(apiGet(admin, types).expect(200).json.get("items").get(0).get("conditions")).hasSize(20);
        // 고칠 때도 같은 상한이다.
        assertInvalid(api(HttpMethod.PUT, admin, types + "/" + typeId, type("상한에 맞는 유형", text(4001), "예시", "대체", "금지", 1)),
                "질문 생성 기준은(는) 4000자까지 쓸 수 있습니다.");
    }

    // ---- 도우미 ----

    private static void assertInvalid(Result result, String message) {
        result.expect(400);
        assertThat(result.json.get("code").asText()).isEqualTo("VALIDATION");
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

    private static String type(String name, String criteria, String examples, String fallback, String ban, int conditionCount) {
        StringBuilder conditions = new StringBuilder();
        for (int n = 1; n <= conditionCount; n++) {
            conditions.append(n == 1 ? "" : ",")
                    .append("{\"source\":\"sample_career\",\"fields\":[\"company\"],\"condition\":\"조건 ").append(n).append("\"}");
        }
        return "{\"name\":\"" + name + "\",\"description\":\"설명\",\"criteria\":\"" + criteria + "\",\"conditions\":[" + conditions
                + "],\"examples\":\"" + examples + "\",\"fallback\":\"" + fallback + "\",\"ban\":\"" + ban + "\"}";
    }

    /** 경력 · 기업경력+박사 유형에 면접 종류를 새로 만든다. */
    private long newKind(String name, String code) throws Exception {
        long id = api(HttpMethod.POST, admin, AGENTS, "{\"track\":\"EXPERIENCED\",\"applicantType\":\"CAREER_PHD\",\"name\":\"" + name
                + "\",\"code\":\"" + code + "\",\"liveEnabled\":true}").expect(200).json.get("id").asLong();
        createdKinds.add(Long.valueOf(id));
        return id;
    }
}
