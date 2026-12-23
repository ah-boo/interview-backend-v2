package com.interview.persona;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;

import com.fasterxml.jackson.databind.JsonNode;
import com.interview.persona.entity.Persona;
import com.interview.persona.repository.PersonaRepository;
import com.interview.support.ApiTestSupport;

/**
 * 면접 페르소나(API 명세 2.12)의 목록과 관리.
 * 페르소나 표는 모든 테스트가 함께 쓰므로, 테스트가 끝나면 테스트 전의 상태로 되돌린다(지움 표시한 줄도 실제로 지운다).
 */
class PersonaApiTest extends ApiTestSupport {

    @Autowired
    private PersonaRepository personaRepository;

    private String admin;

    /** 테스트 전의 페르소나 상태: id → 쓰는지. */
    private final Map<String, Boolean> before = new HashMap<String, Boolean>();

    /** 테스트 전에 이미 지움 표시였던 것(다른 테스트가 API 로 지운 줄). */
    private final java.util.Set<String> deletedBefore = new java.util.HashSet<String>();

    @BeforeEach
    void setUp() throws Exception {
        admin = login("E1001");
        before.clear();
        deletedBefore.clear();
        for (Persona p : personaRepository.findAll()) {
            before.put(p.getId(), Boolean.valueOf(p.isEnabled()));
            if (p.isDeleted()) {
                deletedBefore.add(p.getId());
            }
        }
    }

    /** 테스트가 만든 페르소나는 지우고, 원래 있던 것은 쓰는지를 테스트 전의 값으로 되돌린다. */
    @AfterEach
    void restoreBefore() {
        for (Persona p : personaRepository.findAll()) {
            Boolean enabled = before.get(p.getId());
            if (enabled == null) {
                personaRepository.delete(p);
            } else {
                p.setEnabled(enabled);
                p.setDeleted(deletedBefore.contains(p.getId()));
                personaRepository.save(p);
            }
        }
    }

    /** 필수 칸을 모두 채운 본문. */
    public static String body(String name, String tone) {
        return "{\"name\":\"" + name + "\",\"tone\":\"" + tone + "\",\"description\":\"사례를 끝까지 확인합니다.\","
                + "\"interviewStyle\":\"실제 사례를 묻고 빠진 단계를 다시 묻는다.\"}";
    }

    @Test
    void defaultsAreSeededInOrder() throws Exception {
        JsonNode items = apiGet(login("E1002"), "/api/v1/personas").expect(200).json.get("items");
        assertThat(items).hasSize(5);
        String[] names = { "전통형", "행동 탐색형", "상황 가정형", "기술 심층형", "컬처핏형" };
        String[] tones = { "NAVY", "GREEN", "GRAY", "NAVY", "GREEN" };
        for (int n = 0; n < names.length; n++) {
            JsonNode p = items.get(n);
            assertThat(p.get("name").asText()).isEqualTo(names[n]);
            assertThat(p.get("tone").asText()).isEqualTo(tones[n]);
            assertThat(p.get("enabled").asBoolean()).isTrue();
            assertThat(p.get("description").asText()).isNotEmpty();
            assertThat(p.get("interviewStyle").asText()).isNotEmpty();
            assertThat(p.get("followUpGuide").asText()).isNotEmpty();
            assertThat(p.get("guard").asText()).isNotEmpty();
            assertThat(p.has("recommended")).isFalse();
            assertThat(p.has("questionType")).isFalse();
        }
        assertThat(items.get(1).get("questionLength").asText()).isEqualTo("LONG");
        assertThat(items.get(1).get("guard").asText()).isEqualTo("가정이 아니라 실제로 있었던 일만 묻는다.");
    }

    @Test
    void badgeColorsAreTheFixedTen() throws Exception {
        api(HttpMethod.GET, login("E1002"), "/api/v1/admin/personas/badge-colors", null).expect(403);
        JsonNode colors = apiGet(admin, "/api/v1/admin/personas/badge-colors").expect(200).json;
        assertThat(colors.get("items")).hasSize(10);
        assertThat(colors.get("items").get(0).get("code").asText()).isEqualTo("NAVY");
        assertThat(colors.get("items").get(0).get("name").asText()).isEqualTo("남색");
        assertThat(colors.get("items").get(9).get("code").asText()).isEqualTo("SLATE");
        // 다음 색은 지금 페르소나 수 번째(열을 넘으면 처음부터)
        int count = apiGet(admin, "/api/v1/personas").expect(200).json.get("items").size();
        assertThat(colors.get("next").asText()).isEqualTo(colors.get("items").get(count % 10).get("code").asText());
    }

    @Test
    void adminManagesPersonasByTheRules() throws Exception {
        // 관리자만 만들 수 있다.
        api(HttpMethod.POST, login("E1002"), "/api/v1/admin/personas", body("면접관이 만든 것", "NAVY")).expect(403);

        // 필수 칸과 길이, 색
        assertCode(api(HttpMethod.POST, admin, "/api/v1/admin/personas", "{\"description\":\"이름 없음\"}"), 400, "PERSONA_NAME_REQUIRED");
        assertCode(api(HttpMethod.POST, admin, "/api/v1/admin/personas", "{\"name\":\"  \"}"), 400, "PERSONA_NAME_REQUIRED");
        assertCode(api(HttpMethod.POST, admin, "/api/v1/admin/personas", "{\"name\":\"설명 없음\",\"tone\":\"NAVY\"}"), 400,
                "PERSONA_DESCRIPTION_REQUIRED");
        assertCode(api(HttpMethod.POST, admin, "/api/v1/admin/personas", "{\"name\":\"스타일 없음\",\"tone\":\"NAVY\",\"description\":\"설명\"}"),
                400, "PERSONA_STYLE_REQUIRED");
        assertCode(api(HttpMethod.POST, admin, "/api/v1/admin/personas", body("이름이스무자를넘는아주아주긴페르소나이름입니다", "NAVY")), 400,
                "TEXT_TOO_LONG");
        assertCode(api(HttpMethod.POST, admin, "/api/v1/admin/personas", body("색이 이상함", "purple")), 400, "BADGE_COLOR_INVALID");
        assertCode(api(HttpMethod.POST, admin, "/api/v1/admin/personas", body("색이 없음", "")), 400, "BADGE_COLOR_INVALID");

        // 사용 중인 페르소나는 다섯까지다(2026-12-15). 견본 다섯이 모두 켜져 있으면, 켠 채로 더해도 사용 안 함으로 만든다.
        JsonNode sixthJson = api(HttpMethod.POST, admin, "/api/v1/admin/personas", body("여섯째", "TEAL")).expect(200).json;
        assertThat(sixthJson.get("enabled").asBoolean()).isFalse();
        String sixth = sixthJson.get("id").asText();
        // 스위치로 켜면(enabled 만) 409 PERSONA_LIMIT 이고 그대로다.
        assertCode(api(HttpMethod.PATCH, admin, "/api/v1/admin/personas/" + sixth, "{\"enabled\":true}"), 409, "PERSONA_LIMIT");
        assertThat(personaRepository.findById(sixth).get().isEnabled()).isFalse();
        // 수정 창에서 켜고 저장하면 글 칸은 저장하고 사용은 꺼 둔다.
        JsonNode editedSixth = api(HttpMethod.PATCH, admin, "/api/v1/admin/personas/" + sixth,
                body("여섯째", "TEAL").replace("사례를 끝까지 확인합니다.", "고친 설명").replace("}", ",\"enabled\":true}")).expect(200).json;
        assertThat(editedSixth.get("description").asText()).isEqualTo("고친 설명");
        assertThat(editedSixth.get("enabled").asBoolean()).isFalse();
        api(HttpMethod.DELETE, admin, "/api/v1/admin/personas/" + sixth, null).expect(204);
        // 하나를 끄면 자리가 난다. 켜져 있는 것을 다시 켜는 것은 한도와 상관없다.
        String first = apiGet(admin, "/api/v1/personas").expect(200).json.get("items").get(0).get("id").asText();
        api(HttpMethod.PATCH, admin, "/api/v1/admin/personas/" + first, "{\"enabled\":false}").expect(200);
        String second = apiGet(admin, "/api/v1/personas").expect(200).json.get("items").get(1).get("id").asText();
        api(HttpMethod.PATCH, admin, "/api/v1/admin/personas/" + second, "{\"enabled\":true}").expect(200);

        // 만들기: enabled 를 보내지 않으면 true, 질문 길이를 보내지 않으면 MEDIUM. 만든 사람의 사번을 남긴다.
        JsonNode created = api(HttpMethod.POST, admin, "/api/v1/admin/personas", body("사례 검증형", "TEAL")).expect(200).json;
        String customId = created.get("id").asText();
        assertThat(customId).matches("PSN[0-9]{16}"); // PSN + 날짜 8자리 + 번호 8자리
        assertThat(created.get("enabled").asBoolean()).isTrue();
        assertThat(created.get("tone").asText()).isEqualTo("TEAL");
        assertThat(created.get("questionLength").asText()).isEqualTo("MEDIUM");
        assertThat(created.get("guard").isNull()).isTrue();
        assertThat(personaRepository.findById(customId).get().getCreatedBy()).isEqualTo("E1001");
        JsonNode list = apiGet(admin, "/api/v1/personas").expect(200).json.get("items");
        assertThat(list.get(list.size() - 1).get("id").asText()).isEqualTo(customId); // 만든 순서

        // 이름 중복
        assertCode(api(HttpMethod.POST, admin, "/api/v1/admin/personas", body("사례 검증형", "NAVY")), 409, "PERSONA_NAME_TAKEN");
        assertCode(api(HttpMethod.PATCH, admin, "/api/v1/admin/personas/" + customId, body("전통형", "NAVY")), 409, "PERSONA_NAME_TAKEN");

        // 고치기: name 을 보내면 모든 칸을 바꾼다. 자기 이름을 그대로 보내는 것은 중복이 아니다. 색을 빼면 그대로.
        JsonNode patched = api(HttpMethod.PATCH, admin, "/api/v1/admin/personas/" + customId,
                "{\"name\":\"사례 검증형\",\"description\":\"고친 설명\",\"interviewStyle\":\"고친 스타일\",\"questionLength\":\"SHORT\","
                        + "\"guard\":\"없는 사례를 지어내게 하지 않는다.\"}").expect(200).json;
        assertThat(patched.get("tone").asText()).isEqualTo("TEAL");
        assertThat(patched.get("description").asText()).isEqualTo("고친 설명");
        assertThat(patched.get("questionLength").asText()).isEqualTo("SHORT");
        assertThat(patched.get("guard").asText()).isEqualTo("없는 사례를 지어내게 하지 않는다.");
        assertThat(personaRepository.findById(customId).get().getUpdatedBy()).isEqualTo("E1001");
        assertThat(api(HttpMethod.PATCH, admin, "/api/v1/admin/personas/" + customId, body("사례 검증형", "PLUM")).expect(200).json
                .get("tone").asText()).isEqualTo("PLUM");
        assertCode(api(HttpMethod.PATCH, admin, "/api/v1/admin/personas/" + customId, "{\"name\":\"\"}"), 400, "PERSONA_NAME_REQUIRED");

        // 읽은 때의 updatedAt 을 함께 보내면 견준다(2026-12-15): 다르면 409 PERSONA_CHANGED, 같으면 저장한다.
        assertCode(api(HttpMethod.PATCH, admin, "/api/v1/admin/personas/" + customId,
                body("사례 검증형", "PLUM").replace("}", ",\"updatedAt\":\"2000-01-01T00:00:00+09:00\"}")), 409, "PERSONA_CHANGED");
        String readAt = null;
        for (JsonNode it : apiGet(admin, "/api/v1/personas").expect(200).json.get("items")) {
            if (it.get("id").asText().equals(customId)) {
                readAt = it.get("updatedAt").asText();
            }
        }
        assertThat(readAt).isNotEmpty();
        api(HttpMethod.PATCH, admin, "/api/v1/admin/personas/" + customId,
                body("사례 검증형", "PLUM").replace("}", ",\"updatedAt\":\"" + readAt + "\"}")).expect(200);

        // enabled 만 보내면 사용만 바뀐다.
        JsonNode disabled = api(HttpMethod.PATCH, admin, "/api/v1/admin/personas/" + customId, "{\"enabled\":false}").expect(200).json;
        assertThat(disabled.get("enabled").asBoolean()).isFalse();
        assertThat(disabled.get("description").asText()).isEqualTo("사례를 끝까지 확인합니다.");

        // 없는 것은 404. 어느 페르소나든(꺼진 것도) 지울 수 있다.
        assertCode(api(HttpMethod.DELETE, admin, "/api/v1/admin/personas/PSN0000000000000000", null), 404, "PERSONA_NOT_FOUND");
        api(HttpMethod.PATCH, admin, "/api/v1/admin/personas/PSN0000000000000000", "{\"enabled\":true}").expect(404);
        api(HttpMethod.DELETE, admin, "/api/v1/admin/personas/" + customId, null).expect(204);
        assertThat(apiGet(admin, "/api/v1/personas").expect(200).json.get("items")).hasSize(5);
    }

    private static void assertCode(Result result, int status, String code) {
        assertThat(result.expect(status).json.get("code").asText()).isEqualTo(code);
    }
}
