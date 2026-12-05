package com.interview.code;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;

import com.fasterxml.jackson.databind.JsonNode;
import com.interview.support.ApiTestSupport;

/**
 * 코드 관리(API 명세 16장). 코드 표는 모든 테스트가 함께 쓰므로, 이 테스트가 만든 그룹 · 코드는 끝나면 지운다
 * (화면에는 지우는 기능이 없어 repository 로 지운다).
 */
class CodeApiTest extends ApiTestSupport {

    private static final String GROUPS = "/api/v1/admin/code-groups";
    private static final String GROUP = "CODE_TEST_GROUP";

    @Autowired
    private CodeGroupRepository groupRepository;

    @Autowired
    private CommonCodeRepository codeRepository;

    private String admin;

    @BeforeEach
    void setUp() throws Exception {
        admin = login("E1001");
    }

    @AfterEach
    void cleanUp() {
        for (CommonCode c : codeRepository.findAll()) {
            if (GROUP.equals(c.getGroupCode()) || c.getCode().startsWith("CODE_TEST")) {
                codeRepository.delete(c);
            }
        }
        if (groupRepository.existsById(GROUP)) {
            groupRepository.deleteById(GROUP);
        }
    }

    @Test
    void badgeColorGroupIsSeededAndReadableByEveryone() throws Exception {
        // 그룹 하나의 코드는 로그인한 사용자 모두 읽는다(면접위원 화면도 배지 색을 그린다).
        JsonNode items = apiGet(login("E1002"), "/api/v1/code-groups/BADGE_COLOR/codes").expect(200).json.get("items");
        assertThat(items.size()).isGreaterThanOrEqualTo(10);
        JsonNode navy = items.get(0);
        assertThat(navy.get("code").asText()).isEqualTo("NAVY");
        assertThat(navy.get("name").asText()).isEqualTo("남색");
        assertThat(navy.get("extras")).hasSize(3);
        assertThat(navy.get("extras").get(0).asText()).isEqualTo("20 40 160");
        assertThat(navy.get("extras").get(1).asText()).isEqualTo("116 148 255");
        assertThat(navy.get("extras").get(2).asText()).as("추가 내용 3 = 화면 클래스(설계 시드)").isEqualTo("tone-brand");
        assertThat(navy.get("enabled").asBoolean()).isTrue();
        assertThat(navy.get("tone").isNull()).isTrue();
        assertThat(navy.get("updatedAt").isNull()).isTrue();
        assertCode(apiGet(admin, "/api/v1/code-groups/NO_SUCH_GROUP/codes"), 404, "CODE_GROUP_NOT_FOUND");

        // 그룹 목록과 고치는 것은 관리자만.
        apiGet(login("E1002"), GROUPS).expect(403);
        api(HttpMethod.POST, login("E1002"), GROUPS, "{\"groupCode\":\"" + GROUP + "\",\"name\":\"면접관이 만든 것\"}").expect(403);
        JsonNode group = find(apiGet(admin, GROUPS).expect(200).json.get("items"), "BADGE_COLOR");
        assertThat(group.get("name").asText()).isEqualTo("배지 색");
        assertThat(group.get("description").asText()).contains("추가 내용 1");
        assertThat(group.get("codes").size()).isGreaterThanOrEqualTo(10);
    }

    @Test
    void adminAddsGroupsAndCodesByTheRules() throws Exception {
        // 그룹 더하기
        assertCode(api(HttpMethod.POST, admin, GROUPS, "{\"name\":\"코드 없음\"}"), 400, "CODE_GROUP_CODE_REQUIRED");
        assertCode(api(HttpMethod.POST, admin, GROUPS, "{\"groupCode\":\"lower_case\",\"name\":\"모양 틀림\"}"), 400, "CODE_GROUP_CODE_INVALID");
        assertCode(api(HttpMethod.POST, admin, GROUPS, "{\"groupCode\":\"1ST\",\"name\":\"숫자로 시작\"}"), 400, "CODE_GROUP_CODE_INVALID");
        assertCode(api(HttpMethod.POST, admin, GROUPS, "{\"groupCode\":\"" + GROUP + "\",\"name\":\" \"}"), 400, "CODE_GROUP_NAME_REQUIRED");
        assertCode(api(HttpMethod.POST, admin, GROUPS, "{\"groupCode\":\"BADGE_COLOR\",\"name\":\"겹치는 코드\"}"), 409, "CODE_GROUP_CODE_TAKEN");
        assertCode(api(HttpMethod.POST, admin, GROUPS, "{\"groupCode\":\"" + GROUP + "\",\"name\":\"배지 색\"}"), 409, "CODE_GROUP_NAME_TAKEN");
        JsonNode created = api(HttpMethod.POST, admin, GROUPS,
                "{\"groupCode\":\"" + GROUP + "\",\"name\":\" 코드검증 그룹 \",\"description\":\"테스트가 만든 그룹\"}").expect(200).json;
        assertThat(created.get("groupCode").asText()).isEqualTo(GROUP);
        assertThat(created.get("name").asText()).isEqualTo("코드검증 그룹");
        assertThat(created.get("codes")).isEmpty();
        assertThat(groupRepository.findById(GROUP).get().getCreatedBy()).isEqualTo("E1001");
        JsonNode groups = apiGet(admin, GROUPS).expect(200).json.get("items");
        assertThat(groups.get(groups.size() - 1).get("groupCode").asText()).isEqualTo(GROUP); // 맨 아래

        // 코드 더하기
        String codes = GROUPS + "/" + GROUP + "/codes";
        assertCode(api(HttpMethod.POST, admin, GROUPS + "/NO_SUCH_GROUP/codes", "{\"code\":\"A\",\"name\":\"가\"}"), 404, "CODE_GROUP_NOT_FOUND");
        assertCode(api(HttpMethod.POST, admin, codes, "{\"name\":\"값 없음\"}"), 400, "CODE_REQUIRED");
        assertCode(api(HttpMethod.POST, admin, codes, "{\"code\":\"a-b\",\"name\":\"모양 틀림\"}"), 400, "CODE_INVALID");
        assertCode(api(HttpMethod.POST, admin, codes, "{\"code\":\"FIRST\"}"), 400, "CODE_NAME_REQUIRED");
        api(HttpMethod.POST, admin, codes, "{\"code\":\"FIRST\",\"name\":\"첫째\",\"description\":\"처음 것\",\"extras\":[\"가\",\"\",\" 다 \"]}").expect(200);
        api(HttpMethod.POST, admin, codes, "{\"code\":\"2ND\",\"name\":\"둘째\"}").expect(200); // 숫자로 시작해도 된다
        JsonNode group = api(HttpMethod.POST, admin, codes, "{\"code\":\"THIRD\",\"name\":\"셋째\"}").expect(200).json;
        assertThat(group.get("codes")).hasSize(3);
        JsonNode first = group.get("codes").get(0);
        assertThat(first.get("code").asText()).isEqualTo("FIRST");
        assertThat(first.get("description").asText()).isEqualTo("처음 것");
        assertThat(first.get("extras").get(0).asText()).isEqualTo("가");
        assertThat(first.get("extras").get(1).asText()).isEmpty();
        assertThat(first.get("extras").get(2).asText()).isEqualTo("다");
        assertThat(first.get("enabled").asBoolean()).isTrue();
        assertThat(first.get("updatedBy").asText()).isEqualTo("E1001");
        assertThat(group.get("codes").get(2).get("sortOrder").asInt()).isEqualTo(3);
        assertCode(api(HttpMethod.POST, admin, codes, "{\"code\":\"FIRST\",\"name\":\"또 첫째\"}"), 409, "CODE_TAKEN");
        assertCode(api(HttpMethod.POST, admin, codes, "{\"code\":\"FOURTH\",\"name\":\"첫째\"}"), 409, "CODE_NAME_TAKEN");

        // 고치기: 보낸 것만 바뀐다. 자기 이름을 그대로 보내는 것은 중복이 아니다.
        assertCode(api(HttpMethod.PATCH, admin, codes + "/NOPE", "{\"name\":\"없음\"}"), 404, "CODE_NOT_FOUND");
        assertCode(api(HttpMethod.PATCH, admin, codes + "/2ND", "{\"name\":\"첫째\"}"), 409, "CODE_NAME_TAKEN");
        assertCode(api(HttpMethod.PATCH, admin, codes + "/2ND", "{\"name\":\"\"}"), 400, "CODE_NAME_REQUIRED");
        JsonNode patched = find(api(HttpMethod.PATCH, admin, codes + "/FIRST", "{\"name\":\"첫째\",\"enabled\":false}").expect(200).json.get("codes"),
                "FIRST");
        assertThat(patched.get("enabled").asBoolean()).isFalse();
        assertThat(patched.get("description").asText()).isEqualTo("처음 것");
        assertThat(patched.get("extras").get(0).asText()).isEqualTo("가");
        assertThat(patched.get("updatedAt").isNull()).isFalse();

        // 순서 바꾸기: 그 그룹의 코드 값을 모두 받아 1부터 다시 매긴다.
        assertCode(api(HttpMethod.PUT, admin, codes + "/order", "{\"codes\":[\"THIRD\",\"FIRST\"]}"), 400, "CODE_ORDER_INVALID");
        assertCode(api(HttpMethod.PUT, admin, codes + "/order", "{\"codes\":[\"THIRD\",\"FIRST\",\"FIRST\"]}"), 400, "CODE_ORDER_INVALID");
        JsonNode ordered = api(HttpMethod.PUT, admin, codes + "/order", "{\"codes\":[\"THIRD\",\"FIRST\",\"2ND\"]}").expect(200).json.get("codes");
        assertThat(ordered.get(0).get("code").asText()).isEqualTo("THIRD");
        assertThat(ordered.get(0).get("sortOrder").asInt()).isEqualTo(1);
        JsonNode read = apiGet(admin, "/api/v1/code-groups/" + GROUP + "/codes").expect(200).json.get("items");
        assertThat(read.get(1).get("code").asText()).isEqualTo("FIRST"); // 꺼진 것도 읽힌다
        assertThat(read.get(2).get("code").asText()).isEqualTo("2ND");
    }

    @Test
    void badgeColorCodesFeedThePersonaColorChoices() throws Exception {
        String codes = GROUPS + "/BADGE_COLOR/codes";
        // 배지 색의 추가 내용 1 · 2 는 RGB 여야 한다.
        assertCode(api(HttpMethod.POST, admin, codes, "{\"code\":\"CODE_TEST_PINK\",\"name\":\"코드검증 분홍\",\"extras\":[\"분홍\",\"\",\"\"]}"), 400,
                "CODE_EXTRA_INVALID");
        assertCode(api(HttpMethod.POST, admin, codes, "{\"code\":\"CODE_TEST_PINK\",\"name\":\"코드검증 분홍\",\"extras\":[\"300 0 0\",\"\",\"\"]}"), 400,
                "CODE_EXTRA_INVALID");
        api(HttpMethod.POST, admin, codes, "{\"code\":\"CODE_TEST_PINK\",\"name\":\"코드검증 분홍\",\"extras\":[\"219 39 119\",\"244 114 182\",\"\"]}")
                .expect(200);

        // 더한 색은 페르소나에서 바로 고를 수 있다.
        JsonNode color = find(apiGet(admin, "/api/v1/admin/personas/badge-colors").expect(200).json.get("items"), "CODE_TEST_PINK");
        assertThat(color.get("name").asText()).isEqualTo("코드검증 분홍");
        assertThat(color.get("light").asText()).isEqualTo("219 39 119");
        assertThat(color.get("dark").asText()).isEqualTo("244 114 182");

        // 사용을 끄면 새로 고르는 목록에서 빠진다.
        api(HttpMethod.PATCH, admin, codes + "/CODE_TEST_PINK", "{\"enabled\":false}").expect(200);
        assertThat(find(apiGet(admin, "/api/v1/admin/personas/badge-colors").expect(200).json.get("items"), "CODE_TEST_PINK")).isNull();
        assertCode(api(HttpMethod.POST, admin, "/api/v1/admin/personas",
                "{\"name\":\"코드검증 꺼진 색\",\"tone\":\"CODE_TEST_PINK\",\"description\":\"설명\",\"interviewStyle\":\"스타일\"}"), 400, "BADGE_COLOR_INVALID");
    }

    private static JsonNode find(JsonNode items, String code) {
        for (JsonNode item : items) {
            if (code.equals(item.path("code").asText(null)) || code.equals(item.path("groupCode").asText(null))) {
                return item;
            }
        }
        return null;
    }

    private static void assertCode(Result result, int status, String code) {
        assertThat(result.expect(status).json.get("code").asText()).isEqualTo(code);
    }
}
