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

    @Autowired
    private CodeService codeService;

    private String admin;

    @BeforeEach
    void setUp() throws Exception {
        admin = login("E1001");
    }

    @AfterEach
    void cleanUp() {
        for (CommonCode c : codeRepository.findAll()) {
            if (c.getGroupCode().startsWith("CODE_TEST") || c.getCode().startsWith("CODE_TEST")) {
                codeRepository.delete(c);
            }
        }
        for (CodeGroup g : groupRepository.findAll()) {
            if (g.getGroupCode().startsWith("CODE_TEST")) {
                groupRepository.delete(g);
            }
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
    void deletedNamesAreFreeAndReorderLeavesWhoChangedIt() throws Exception {
        // 이름은 지우지 않은 줄끼리만 겹치지 않으면 된다(설계의 함수 유니크 인덱스와 같다. 2차 테스트 N15)
        api(HttpMethod.POST, admin, GROUPS, "{\"groupCode\":\"" + GROUP + "\",\"name\":\"코드검증 그룹\"}").expect(200);
        String codes = GROUPS + "/" + GROUP + "/codes";
        api(HttpMethod.POST, admin, codes, "{\"code\":\"OLD\",\"name\":\"같은 이름\"}").expect(200);
        assertCode(api(HttpMethod.POST, admin, codes, "{\"code\":\"NEW\",\"name\":\"같은 이름\"}"), 409, "CODE_NAME_TAKEN");
        CommonCode old = codeRepository.findById(new CommonCodeId(GROUP, "OLD")).get();
        old.remove("E1001", com.interview.common.Times.now());
        codeRepository.save(old);
        api(HttpMethod.POST, admin, codes, "{\"code\":\"NEW\",\"name\":\"같은 이름\"}").expect(200);
        api(HttpMethod.POST, admin, codes, "{\"code\":\"OTHER\",\"name\":\"다른 이름\"}").expect(200);
        api(HttpMethod.PATCH, admin, codes + "/OTHER", "{\"name\":\"같은 이름\"}").expect(409);

        // 지운 코드는 어디에도 없는 것으로 본다: 관리 목록 · 그룹의 코드 · 다른 기능의 읽기에서 빠지고, 고치거나 순서에 넣지 못한다. 값은 기본 키라 다시 쓰지 못한다
        JsonNode listed = find(apiGet(admin, GROUPS).expect(200).json.get("items"), GROUP).get("codes");
        assertThat(find(listed, "OLD")).as("관리 목록").isNull();
        assertThat(listed).hasSize(2);
        assertThat(find(apiGet(admin, "/api/v1/code-groups/" + GROUP + "/codes").expect(200).json.get("items"), "OLD")).isNull();
        assertThat(codeService.codesOrEmpty(GROUP)).extracting("code").containsExactly("NEW", "OTHER");
        assertCode(api(HttpMethod.PATCH, admin, codes + "/OLD", "{\"name\":\"되살림\"}"), 404, "CODE_NOT_FOUND");
        assertCode(api(HttpMethod.PUT, admin, codes + "/order", "{\"codes\":[\"OTHER\",\"NEW\",\"OLD\"]}"), 400, "CODE_ORDER_INVALID");
        api(HttpMethod.PUT, admin, codes + "/order", "{\"codes\":[\"OTHER\",\"NEW\"]}").expect(200);
        assertCode(api(HttpMethod.POST, admin, codes, "{\"code\":\"OLD\",\"name\":\"새 이름\"}"), 409, "CODE_TAKEN");

        assertCode(api(HttpMethod.POST, admin, GROUPS, "{\"groupCode\":\"CODE_TEST_GROUP2\",\"name\":\"코드검증 그룹\"}"), 409, "CODE_GROUP_NAME_TAKEN");
        CodeGroup g = groupRepository.findById(GROUP).get();
        g.remove("E1001", com.interview.common.Times.now());
        groupRepository.save(g);
        api(HttpMethod.POST, admin, GROUPS, "{\"groupCode\":\"CODE_TEST_GROUP2\",\"name\":\"코드검증 그룹\"}").expect(200);
        // 지운 그룹: 목록에서 빠지고 열거나 코드를 더하면 404, 다른 기능에는 빈 목록. 그룹 코드는 다시 쓰지 못한다
        assertThat(find(apiGet(admin, GROUPS).expect(200).json.get("items"), GROUP)).isNull();
        assertCode(apiGet(admin, "/api/v1/code-groups/" + GROUP + "/codes"), 404, "CODE_GROUP_NOT_FOUND");
        assertCode(api(HttpMethod.POST, admin, codes, "{\"code\":\"MORE\",\"name\":\"더\"}"), 404, "CODE_GROUP_NOT_FOUND");
        assertThat(codeService.codesOrEmpty(GROUP)).isEmpty();
        assertThat(codeService.enabledCodes(GROUP)).isEmpty();
        assertCode(api(HttpMethod.POST, admin, GROUPS, "{\"groupCode\":\"" + GROUP + "\",\"name\":\"다시\"}"), 409, "CODE_GROUP_CODE_TAKEN");

        // 순서 바꾸기: 자리가 바뀐 코드만 수정아이디 · 수정일을 남긴다
        String codes2 = GROUPS + "/CODE_TEST_GROUP2/codes";
        api(HttpMethod.POST, admin, codes2, "{\"code\":\"A\",\"name\":\"가\"}").expect(200);
        api(HttpMethod.POST, admin, codes2, "{\"code\":\"B\",\"name\":\"나\"}").expect(200);
        api(HttpMethod.POST, admin, codes2, "{\"code\":\"C\",\"name\":\"다\"}").expect(200);
        java.time.LocalDateTime before = com.interview.common.Times.now().minusDays(1);
        for (String code : new String[] { "A", "B", "C" }) {
            CommonCode c = codeRepository.findById(new CommonCodeId("CODE_TEST_GROUP2", code)).get();
            c.touch(com.interview.agentconfig.AuditedRow.SYSTEM, before);
            codeRepository.save(c);
        }
        api(HttpMethod.PUT, admin, codes2 + "/order", "{\"codes\":[\"B\",\"A\",\"C\"]}").expect(200);
        CommonCode a = codeRepository.findById(new CommonCodeId("CODE_TEST_GROUP2", "A")).get();
        CommonCode c = codeRepository.findById(new CommonCodeId("CODE_TEST_GROUP2", "C")).get();
        assertThat(a.getSortOrder()).isEqualTo(2);
        assertThat(a.getUpdatedBy()).isEqualTo("E1001");
        assertThat(a.getUpdatedAt()).isAfter(before);
        assertThat(c.getUpdatedBy()).as("자리가 그대로인 코드").isEqualTo(com.interview.agentconfig.AuditedRow.SYSTEM);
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

    /** 화면이 읽는 코드 전체(GET /codes), 배지 색 고르기와 확인, 프로그램이 보는 그룹 표시(API 명세 16장. 2026-12-06). */
    @Test
    void screenCodesToneAndProgramUsed() throws Exception {
        // 처음 값: 그룹 30개. 상태 배지 색 여섯, 추천 출처 · 말한 사람을 알아낸 방법이 들어 있고 배지 색이 채워져 있다
        JsonNode all = apiGet(login("E1002"), "/api/v1/codes").expect(200).json.get("items");
        assertThat(all.size()).as("2026-12-14 NEW_GRAD_APPLICANT_TYPE_RULE 을 지워 29개").isGreaterThanOrEqualTo(29);
        JsonNode colors = find(all, "STATUS_COLOR");
        assertThat(colors.get("codes").size()).isEqualTo(6);
        JsonNode red = find(colors.get("codes"), "RED");
        assertThat(red.get("extras").toString()).isEqualTo("[\"214 40 40\",\"246 110 110\",\"tone-bad\"]");
        assertThat(red.get("tone").isNull()).isTrue();
        JsonNode failed = find(find(all, "QUESTION_RESULT").get("codes"), "FAILED");
        assertThat(failed.get("tone").asText()).isEqualTo("RED");
        assertThat(failed.has("extras")).as("추가 내용은 상태 배지 색 그룹만").isFalse();
        assertThat(failed.has("description")).isFalse();
        assertThat(find(find(all, "FOLLOW_UP_ORIGIN").get("codes"), "ANSWER").get("tone").asText()).isEqualTo("BLUE");
        assertThat(find(find(all, "SPEAKER_METHOD").get("codes"), "LLM").get("name").asText()).isEqualTo("AI 문맥 판정");

        // 프로그램이 보는 그룹인가: 처음 값 가운데 넷과 관리자가 더한 그룹은 N
        JsonNode groups = apiGet(admin, "/api/v1/admin/code-groups").expect(200).json.get("items");
        assertThat(find(groups, "QUESTION_RESULT").get("programUsed").asText()).isEqualTo("Y");
        for (String g : new String[] { "RECRUITMENT_HALF", "BADGE_COLOR", "QUESTION_BANK_FIELD", "STATUS_COLOR" }) {
            assertThat(find(groups, g).get("programUsed").asText()).as(g).isEqualTo("N");
        }
        JsonNode added = api(HttpMethod.POST, admin, "/api/v1/admin/code-groups", "{\"groupCode\":\"" + GROUP + "\",\"name\":\"코드검증 그룹\"}").expect(200).json;
        assertThat(added.get("programUsed").asText()).isEqualTo("N");

        // 배지 색: 상태 배지 색의 사용 중인 코드만. 고치기는 보낸 값이 지금과 다를 때만 확인한다
        String codes = "/api/v1/admin/code-groups/" + GROUP + "/codes";
        assertCode(api(HttpMethod.POST, admin, codes, "{\"code\":\"CODE_TEST_A\",\"name\":\"가\",\"tone\":\"PURPLE\"}"), 400, "CODE_TONE_INVALID");
        JsonNode a = find(api(HttpMethod.POST, admin, codes, "{\"code\":\"CODE_TEST_A\",\"name\":\"가\",\"tone\":\"GREEN\"}").expect(200).json.get("codes"),
                "CODE_TEST_A");
        assertThat(a.get("tone").asText()).isEqualTo("GREEN");
        assertThat(find(api(HttpMethod.POST, admin, codes, "{\"code\":\"CODE_TEST_B\",\"name\":\"나\"}").expect(200).json.get("codes"), "CODE_TEST_B")
                .get("tone").isNull()).isTrue();
        assertThat(find(api(HttpMethod.PATCH, admin, codes + "/CODE_TEST_A", "{\"name\":\"가나\"}").expect(200).json.get("codes"), "CODE_TEST_A")
                .get("tone").asText()).as("보내지 않으면 그대로").isEqualTo("GREEN");
        assertThat(find(api(HttpMethod.PATCH, admin, codes + "/CODE_TEST_A", "{\"tone\":null}").expect(200).json.get("codes"), "CODE_TEST_A")
                .get("tone").isNull()).as("null 을 보내면 점 없음").isTrue();
        assertCode(api(HttpMethod.PATCH, admin, codes + "/CODE_TEST_A", "{\"tone\":\"NOPE\"}"), 400, "CODE_TONE_INVALID");
        api(HttpMethod.PATCH, admin, codes + "/CODE_TEST_A", "{\"tone\":\"ORANGE\"}").expect(200);
        // 그 색의 사용을 끄면 새로 고를 수 없지만, 이미 그 색인 코드의 다른 칸은 고칠 수 있다(같은 값을 다시 보내도)
        String colorCodes = "/api/v1/admin/code-groups/STATUS_COLOR/codes";
        api(HttpMethod.PATCH, admin, colorCodes + "/ORANGE", "{\"enabled\":false}").expect(200);
        try {
            assertCode(api(HttpMethod.PATCH, admin, codes + "/CODE_TEST_B", "{\"tone\":\"ORANGE\"}"), 400, "CODE_TONE_INVALID");
            api(HttpMethod.PATCH, admin, codes + "/CODE_TEST_A", "{\"name\":\"가다\",\"tone\":\"ORANGE\"}").expect(200);
        } finally {
            api(HttpMethod.PATCH, admin, colorCodes + "/ORANGE", "{\"enabled\":true}").expect(200);
        }
        // 상태 배지 색 · 배지 색 그룹의 코드에는 배지 색을 두지 않는다
        assertCode(api(HttpMethod.PATCH, admin, colorCodes + "/RED", "{\"tone\":\"BLUE\"}"), 400, "CODE_TONE_NOT_ALLOWED");
        assertCode(api(HttpMethod.PATCH, admin, "/api/v1/admin/code-groups/BADGE_COLOR/codes/NAVY", "{\"tone\":\"BLUE\"}"), 400, "CODE_TONE_NOT_ALLOWED");
        apiGet(null, "/api/v1/codes").expect(401);
    }

    @Test
    void emptyToneDeletedRowsAndSeedToneFill() throws Exception {
        // 배지 색을 빈 글자로 보내면 점 없음(null)으로 저장한다
        api(HttpMethod.POST, admin, GROUPS, "{\"groupCode\":\"" + GROUP + "\",\"name\":\"코드검증 그룹\"}").expect(200);
        String codes = GROUPS + "/" + GROUP + "/codes";
        assertThat(find(api(HttpMethod.POST, admin, codes, "{\"code\":\"CODE_TEST_E\",\"name\":\"빈 색\",\"tone\":\"\"}").expect(200).json.get("codes"),
                "CODE_TEST_E").get("tone").isNull()).isTrue();
        api(HttpMethod.PATCH, admin, codes + "/CODE_TEST_E", "{\"tone\":\"GREEN\"}").expect(200);
        assertThat(find(api(HttpMethod.PATCH, admin, codes + "/CODE_TEST_E", "{\"tone\":\"  \"}").expect(200).json.get("codes"), "CODE_TEST_E")
                .get("tone").isNull()).as("공백만 보내도 점 없음").isTrue();
        api(HttpMethod.POST, admin, codes, "{\"code\":\"CODE_TEST_F\",\"name\":\"지울 코드\"}").expect(200);

        // 지움 표시가 된 코드 · 그룹은 화면이 읽는 코드(GET /codes)에서 빠진다(화면에는 지우기가 없어 DB 에서 표시한다)
        String user = login("E1002");
        CommonCode f = codeRepository.findById(new CommonCodeId(GROUP, "CODE_TEST_F")).get();
        f.remove("E1001", com.interview.common.Times.now());
        codeRepository.save(f);
        JsonNode group = find(apiGet(user, "/api/v1/codes").expect(200).json.get("items"), GROUP);
        assertThat(find(group.get("codes"), "CODE_TEST_E")).isNotNull();
        assertThat(find(group.get("codes"), "CODE_TEST_F")).as("지운 코드").isNull();
        CodeGroup g = groupRepository.findById(GROUP).get();
        g.remove("E1001", com.interview.common.Times.now());
        groupRepository.save(g);
        assertThat(find(apiGet(user, "/api/v1/codes").expect(200).json.get("items"), GROUP)).as("지운 그룹").isNull();

        // 서버가 뜰 때: 아무도 고치지 않은(수정아이디 SYSTEM) 처음 값 코드의 빈 배지 색은 시드의 색으로 채운다. 사람이 고친 코드는 그대로 둔다
        // 두 코드의 지금 값을 적어 두고 끝나면(실패해도) 되돌린다: 다른 테스트가 처음 값의 배지 색을 본다
        CommonCodeId failedId = new CommonCodeId("QUESTION_RESULT", "FAILED");
        CommonCodeId fallbackId = new CommonCodeId("QUESTION_RESULT", "FALLBACK");
        CommonCode failed = codeRepository.findById(failedId).get();
        CommonCode fallback = codeRepository.findById(fallbackId).get();
        String failedTone = failed.getTone();
        String failedBy = failed.getUpdatedBy();
        String fallbackTone = fallback.getTone();
        String fallbackBy = fallback.getUpdatedBy();
        assertThat(failedTone).as("시드의 배지 색").isEqualTo("RED");
        assertThat(fallbackTone).isNotNull();
        try {
            failed.setTone(null);
            failed.touch(com.interview.agentconfig.AuditedRow.SYSTEM, com.interview.common.Times.now()); // 아무도 고치지 않은 줄
            codeRepository.save(failed);
            fallback.setTone(null);
            fallback.touch("E1001", com.interview.common.Times.now()); // 사람이 고친 줄
            codeRepository.save(fallback);
            assertThat(codeService.insertDefaultsIfMissing()).isTrue();
            assertThat(codeRepository.findById(failedId).get().getTone()).isEqualTo("RED");
            assertThat(codeRepository.findById(fallbackId).get().getTone()).as("사람이 고친 코드").isNull();
        } finally {
            restore(failedId, failedTone, failedBy);
            restore(fallbackId, fallbackTone, fallbackBy);
        }
    }

    /** 이미 있는 그룹에 시드의 코드가 빠져 있으면(시드에 새로 생긴 코드) 서버가 뜰 때 끝 순서로 더한다. 있는 코드는 그대로다(2026-12-07). */
    @Test
    void seedCodesMissingFromAnExistingGroupAreAdded() {
        CommonCodeId id = new CommonCodeId("QUESTION_RESULT", "FALLBACK");
        CommonCode original = codeRepository.findById(id).get();
        int count = codeRepository.findByGroupCodeOrderBySortOrderAscCodeAsc("QUESTION_RESULT").size();
        CommonCodeId otherId = new CommonCodeId("QUESTION_RESULT", "FAILED");
        int otherOrder = codeRepository.findById(otherId).get().getSortOrder();
        try {
            codeRepository.deleteById(id);
            codeRepository.flush();
            assertThat(codeService.insertDefaultsIfMissing()).isTrue();
            CommonCode added = codeRepository.findById(id).get();
            assertThat(added.getName()).isEqualTo(original.getName());
            assertThat(added.getTone()).isEqualTo(original.getTone());
            java.util.List<CommonCode> all = codeRepository.findByGroupCodeOrderBySortOrderAscCodeAsc("QUESTION_RESULT");
            assertThat(all).hasSize(count);
            assertThat(all.get(all.size() - 1).getCode()).as("끝 순서로 들어간다").isEqualTo("FALLBACK");
            assertThat(codeRepository.findById(otherId).get().getSortOrder()).as("있는 코드는 그대로").isEqualTo(otherOrder);
            assertThat(codeService.insertDefaultsIfMissing()).as("다 있으면 아무것도 하지 않는다").isFalse();
        } finally {
            codeRepository.save(original);
        }
    }

    private void restore(CommonCodeId id, String tone, String by) {
        CommonCode back = codeRepository.findById(id).get();
        back.setTone(tone);
        back.touch(by, com.interview.common.Times.now());
        codeRepository.save(back);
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
