package com.interview.persona;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;

import com.fasterxml.jackson.databind.JsonNode;
import com.interview.code.CommonCode;
import com.interview.code.CommonCodeRepository;
import com.interview.support.FixtureTestSupport;

/**
 * 새 DB 구상의 `persona` 표(`docs/db-v2/20261204/persona-db.md`)가 정한 것: 글자 ID, 지움 표시, 등록 · 수정 칸, 칸 길이, 배지 색 규칙.
 * - ID 는 PSN + 날짜 8자리 + 번호 8자리다. 지우면 줄이 남고 삭제 유무만 Y 가 된다. 지운 이름은 다시 쓸 수 있다.
 * - 등록 · 수정 네 칸은 비지 않는다. 서버가 넣은 견본의 등록아이디는 SYSTEM 이다.
 * - 배지 색 칸은 코드 값과 같은 30자다. 가장 긴 코드 값을 고른 페르소나도 저장된다.
 * - 새로 고른 색은 사용 중이어야 한다. 지금 색과 같으면 그 색의 사용이 꺼졌어도 저장된다.
 * - 글 칸은 화면 길이(이름 20 · 설명 120)와 DB 길이(1000)를 넘지 못한다. 질문 길이는 세 값만 저장된다.
 * 테스트가 만든 페르소나와 배지 색 코드(코드 값이 PSN_TEST 로 시작)는 끝나면 지운다.
 */
class PersonaDesignRulesTest extends FixtureTestSupport {

    private static final String PERSONAS = "/api/v1/admin/personas";
    private static final String COLORS = "/api/v1/admin/code-groups/BADGE_COLOR/codes";
    /** 30자: 코드 값이 가질 수 있는 가장 긴 길이. */
    private static final String LONGEST = "PSN_TEST_COLOR_OF_THIRTY_CHARS";

    @Autowired
    private PersonaRepository personaRepository;

    @Autowired
    private CommonCodeRepository codeRepository;

    private String admin;
    private final Set<String> before = new HashSet<String>();

    @BeforeEach
    void setUp() throws Exception {
        admin = login("E1001");
        before.clear();
        for (Persona p : personaRepository.findAll()) {
            before.add(p.getId());
        }
    }

    @AfterEach
    void cleanUp() {
        for (Persona p : personaRepository.findAll()) {
            if (!before.contains(p.getId())) {
                personaRepository.delete(p);
            }
        }
        for (CommonCode c : codeRepository.findAll()) {
            if (c.getCode().startsWith("PSN_TEST")) {
                codeRepository.delete(c);
            }
        }
    }

    @Test
    void longestColorCodeFitsThePersonaColumn() throws Exception {
        assertThat(LONGEST).hasSize(30);
        // 31자 코드 값은 받지 않는다.
        assertCode(api(HttpMethod.POST, admin, COLORS, color(LONGEST + "X", "설계검증 서른한 자")), 400, "CODE_INVALID");
        api(HttpMethod.POST, admin, COLORS, color(LONGEST, "설계검증 서른 자")).expect(200);

        JsonNode created = api(HttpMethod.POST, admin, PERSONAS, PersonaApiTest.body("설계검증 긴 색", LONGEST)).expect(200).json;
        assertThat(created.get("tone").asText()).isEqualTo(LONGEST);
        assertThat(personaRepository.findById(created.get("id").asText()).get().getTone()).isEqualTo(LONGEST);
    }

    @Test
    void disabledColorStaysOnThePersonaButCannotBeNewlyChosen() throws Exception {
        String code = "PSN_TEST_OFF";
        api(HttpMethod.POST, admin, COLORS, color(code, "설계검증 끌 색")).expect(200);
        String mine = api(HttpMethod.POST, admin, PERSONAS, PersonaApiTest.body("설계검증 끈 색", code)).expect(200).json.get("id").asText();
        String other = api(HttpMethod.POST, admin, PERSONAS, PersonaApiTest.body("설계검증 다른 것", "NAVY")).expect(200).json.get("id").asText();
        api(HttpMethod.PATCH, admin, COLORS + "/" + code, "{\"enabled\":false}").expect(200);

        // 지금 색 그대로면 꺼져 있어도 다른 칸을 고쳐 저장할 수 있다.
        JsonNode kept = api(HttpMethod.PATCH, admin, PERSONAS + "/" + mine,
                "{\"name\":\"설계검증 끈 색\",\"tone\":\"" + code + "\",\"description\":\"고친 설명\",\"interviewStyle\":\"고친 스타일\"}").expect(200).json;
        assertThat(kept.get("tone").asText()).isEqualTo(code);
        assertThat(kept.get("description").asText()).isEqualTo("고친 설명");
        // 사용만 바꾸는 것도 된다.
        api(HttpMethod.PATCH, admin, PERSONAS + "/" + mine, "{\"enabled\":false}").expect(200);

        // 다른 페르소나가 새로 고르지는 못한다. 없는 코드도 마찬가지다.
        assertCode(api(HttpMethod.PATCH, admin, PERSONAS + "/" + other, PersonaApiTest.body("설계검증 다른 것", code)), 400, "BADGE_COLOR_INVALID");
        assertCode(api(HttpMethod.PATCH, admin, PERSONAS + "/" + other, PersonaApiTest.body("설계검증 다른 것", "PSN_TEST_NONE")), 400,
                "BADGE_COLOR_INVALID");
        assertThat(personaRepository.findById(other).get().getTone()).isEqualTo("NAVY");

        // 다른 색으로 바꾼 뒤에는 끈 색으로 돌아가지 못한다.
        api(HttpMethod.PATCH, admin, PERSONAS + "/" + mine, PersonaApiTest.body("설계검증 끈 색", "GREEN")).expect(200);
        assertCode(api(HttpMethod.PATCH, admin, PERSONAS + "/" + mine, PersonaApiTest.body("설계검증 끈 색", code)), 400, "BADGE_COLOR_INVALID");
    }

    @Test
    void textColumnsKeepTheirLimits() throws Exception {
        String long121 = repeat("가", 121);
        String long1001 = repeat("가", 1001);
        assertCode(api(HttpMethod.POST, admin, PERSONAS, save("설계검증 긴 설명", long121, "스타일", null, null, null)), 400, "TEXT_TOO_LONG");
        assertCode(api(HttpMethod.POST, admin, PERSONAS, save("설계검증 긴 스타일", "설명", long1001, null, null, null)), 400, "TEXT_TOO_LONG");
        assertCode(api(HttpMethod.POST, admin, PERSONAS, save("설계검증 긴 가이드", "설명", "스타일", long1001, null, null)), 400, "TEXT_TOO_LONG");
        assertCode(api(HttpMethod.POST, admin, PERSONAS, save("설계검증 긴 지침", "설명", "스타일", null, long1001, null)), 400, "TEXT_TOO_LONG");

        // 꼭 맞는 길이는 저장된다(이름 20 · 설명 120 · 나머지 1000). 질문 길이가 세 값이 아니면 MEDIUM 으로 저장한다.
        String name20 = "설계검증" + repeat("가", 16);
        String long1000 = repeat("나", 1000);
        JsonNode saved = api(HttpMethod.POST, admin, PERSONAS, save(name20, repeat("다", 120), long1000, long1000, long1000, "HUGE")).expect(200).json;
        assertThat(saved.get("name").asText()).hasSize(20);
        assertThat(saved.get("interviewStyle").asText()).hasSize(1000);
        assertThat(saved.get("followUpGuide").asText()).hasSize(1000);
        assertThat(saved.get("guard").asText()).hasSize(1000);
        assertThat(saved.get("questionLength").asText()).isEqualTo("MEDIUM");

        // 빈 글은 NULL 로 저장한다(Oracle 에서 빈 문자열은 NULL 이다). 고친 사람과 때를 남긴다.
        String id = saved.get("id").asText();
        api(HttpMethod.PATCH, admin, PERSONAS + "/" + id, save(name20, "설명", "스타일", "  ", "", "LONG")).expect(200);
        Persona stored = personaRepository.findById(id).get();
        assertThat(stored.getFollowUpGuide()).isNull();
        assertThat(stored.getGuard()).isNull();
        assertThat(stored.getQuestionLength()).isEqualTo("LONG");
        assertThat(stored.getCreatedBy()).isEqualTo("E1001");
        assertThat(stored.getUpdatedBy()).isEqualTo("E1001");
        assertThat(stored.getUpdatedAt()).isNotNull();
    }

    @Test
    void idIsTextAndAuditColumnsAreNeverEmpty() throws Exception {
        // 서버가 넣은 견본 다섯: 글자 ID, 등록아이디 SYSTEM, 수정 칸은 등록 칸과 같다.
        JsonNode list = apiGet(admin, "/api/v1/personas").expect(200).json.get("items");
        assertThat(list.get(0).get("id").isTextual()).isTrue();
        for (int i = 0; i < 5; i++) {
            Persona seeded = personaRepository.findById(list.get(i).get("id").asText()).get();
            assertThat(seeded.getId()).matches("PSN[0-9]{16}");
            assertThat(seeded.getCreatedBy()).isEqualTo("SYSTEM");
            assertThat(seeded.getCreatedAt()).isNotNull();
            assertThat(seeded.getUpdatedBy()).isNotNull();
            assertThat(seeded.getUpdatedAt()).isNotNull();
            assertThat(seeded.isDeleted()).isFalse();
        }

        // 관리자가 만든 것: 날짜는 오늘, 처음 넣을 때 수정 칸은 등록 칸과 같다.
        String id = api(HttpMethod.POST, admin, PERSONAS, PersonaApiTest.body("설계검증 아이디", "NAVY")).expect(200).json.get("id").asText();
        String today = com.interview.common.Times.today().format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd"));
        assertThat(id).hasSize(19).startsWith("PSN" + today);
        Persona made = personaRepository.findById(id).get();
        assertThat(made.getCreatedBy()).isEqualTo("E1001");
        assertThat(made.getUpdatedBy()).isEqualTo("E1001");
        assertThat(made.getUpdatedAt()).isEqualTo(made.getCreatedAt());

        // 다음에 만든 것은 번호가 달라 ID 가 겹치지 않고, 목록에서 뒤에 온다.
        String next = api(HttpMethod.POST, admin, PERSONAS, PersonaApiTest.body("설계검증 아이디 둘", "NAVY")).expect(200).json.get("id").asText();
        assertThat(next).isNotEqualTo(id);
        list = apiGet(admin, "/api/v1/personas").expect(200).json.get("items");
        assertThat(list.get(list.size() - 2).get("id").asText()).isEqualTo(id);
        assertThat(list.get(list.size() - 1).get("id").asText()).isEqualTo(next);
    }

    @Test
    void deleteOnlyMarksTheRowAndFreesTheName() throws Exception {
        String name = "설계검증 지움 표시";
        String id = api(HttpMethod.POST, admin, PERSONAS, PersonaApiTest.body(name, "NAVY")).expect(200).json.get("id").asText();
        int count = apiGet(admin, "/api/v1/personas").expect(200).json.get("items").size();
        String nextBefore = apiGet(admin, PERSONAS + "/badge-colors").expect(200).json.get("next").asText();

        api(HttpMethod.DELETE, login("E1002"), PERSONAS + "/" + id, null).expect(403);
        api(HttpMethod.DELETE, admin, PERSONAS + "/" + id, null).expect(204);

        // 줄은 남고 삭제 유무만 바뀐다. 지운 사람과 때가 수정 칸에 남는다.
        Persona stored = personaRepository.findById(id).get();
        assertThat(stored.isDeleted()).isTrue();
        assertThat(stored.getName()).isEqualTo(name);
        assertThat(stored.getUpdatedBy()).isEqualTo("E1001");
        assertThat(stored.getUpdatedAt()).isAfterOrEqualTo(stored.getCreatedAt());

        // 지운 것은 없는 것과 같다: 목록에 없고, 고치거나 다시 지우면 404, 세는 수에서도 빠진다.
        JsonNode list = apiGet(admin, "/api/v1/personas").expect(200).json.get("items");
        assertThat(list).hasSize(count - 1);
        for (JsonNode item : list) {
            assertThat(item.get("id").asText()).isNotEqualTo(id);
        }
        assertCode(api(HttpMethod.PATCH, admin, PERSONAS + "/" + id, "{\"enabled\":true}"), 404, "PERSONA_NOT_FOUND");
        assertCode(api(HttpMethod.DELETE, admin, PERSONAS + "/" + id, null), 404, "PERSONA_NOT_FOUND");
        assertThat(apiGet(admin, PERSONAS + "/badge-colors").expect(200).json.get("next").asText()).isNotEqualTo(nextBefore);

        // 지운 이름은 다시 쓸 수 있고, 새 줄은 새 ID 를 받는다. 지우지 않은 것끼리는 여전히 겹칠 수 없다.
        String again = api(HttpMethod.POST, admin, PERSONAS, PersonaApiTest.body(name, "GREEN")).expect(200).json.get("id").asText();
        assertThat(again).isNotEqualTo(id);
        assertCode(api(HttpMethod.POST, admin, PERSONAS, PersonaApiTest.body(name, "GREEN")), 409, "PERSONA_NAME_TAKEN");
        assertThat(personaRepository.findById(id).get().isDeleted()).isTrue();
    }

    private static String color(String code, String name) {
        return "{\"code\":\"" + code + "\",\"name\":\"" + name + "\",\"extras\":[\"219 39 119\",\"244 114 182\",\"\"]}";
    }

    private static String save(String name, String description, String style, String guide, String guard, String length) {
        StringBuilder b = new StringBuilder("{\"name\":\"" + name + "\",\"tone\":\"NAVY\",\"description\":\"" + description
                + "\",\"interviewStyle\":\"" + style + "\"");
        if (guide != null) {
            b.append(",\"followUpGuide\":\"").append(guide).append("\"");
        }
        if (guard != null) {
            b.append(",\"guard\":\"").append(guard).append("\"");
        }
        if (length != null) {
            b.append(",\"questionLength\":\"").append(length).append("\"");
        }
        return b.append("}").toString();
    }

    private static String repeat(String s, int times) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < times; i++) {
            b.append(s);
        }
        return b.toString();
    }

    private static void assertCode(Result result, int status, String code) {
        assertThat(result.expect(status).json.get("code").asText()).isEqualTo(code);
    }
}
