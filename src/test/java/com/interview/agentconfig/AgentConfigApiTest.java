package com.interview.agentconfig;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;

import com.fasterxml.jackson.databind.JsonNode;
import com.interview.agent.FakeAgentClient;
import com.interview.agent.dto.FollowUpTestDtos;
import com.interview.recruitment.Track;
import com.interview.support.ApiTestSupport;

/**
 * 에이전트 관리(API 명세의 "에이전트 관리" 절). 에이전트 = 면접 종류 하나.
 * 테스트들은 DB 를 함께 쓰므로 필요한 면접 종류는 테스트 안에서 새로 만들고, 끝나면 지운다(처음 넣은 열네 개는 건드리지 않는다).
 */
class AgentConfigApiTest extends ApiTestSupport {

    private static final String AGENTS = "/api/v1/agents";
    /** 시드의 관리자(E1001) 이름. */
    private static final String ADMIN_NAME = "김서연";

    @Autowired
    private RecruitTypeRepository recruitTypeRepository;

    @Autowired
    private InterviewKindRepository kindRepository;

    @Autowired
    private QuestionTypeRepository questionTypeRepository;

    @Autowired
    private FakeAgentClient fakeAgent;

    private String admin;
    private final List<Long> createdKinds = new ArrayList<Long>();
    private final List<String> createdPersonas = new ArrayList<String>();
    private final List<Long> createdTypes = new ArrayList<Long>();

    @BeforeEach
    void setUp() throws Exception {
        admin = login("E1001");
    }

    /** 테스트가 만든 면접 종류 · 페르소나 · 유형을 지운다. */
    @AfterEach
    void cleanUp() throws Exception {
        for (Long id : createdKinds) {
            api(HttpMethod.DELETE, admin, AGENTS + "/" + id, null);
        }
        for (Long typeId : createdTypes) {
            kindRepository.deleteAll(kindRepository.findByRecruitTypeIdOrderBySortNoAscIdAsc(typeId));
            recruitTypeRepository.deleteById(typeId);
        }
        for (String id : createdPersonas) {
            api(HttpMethod.PATCH, admin, "/api/v1/admin/personas/" + id, "{\"enabled\":true}");
            api(HttpMethod.DELETE, admin, "/api/v1/admin/personas/" + id, null);
        }
        createdKinds.clear();
        createdTypes.clear();
        createdPersonas.clear();
    }

    @Test
    void listHasTheFourteenSeededAgents() throws Exception {
        JsonNode items = apiGet(admin, AGENTS).expect(200).json.get("items");
        List<JsonNode> seeded = new ArrayList<JsonNode>();
        for (JsonNode a : items) {
            String code = a.get("interviewType").asText();
            if ("PERSONALITY".equals(code) || "JOB".equals(code)) {
                seeded.add(a);
            }
        }
        assertThat(seeded).hasSize(14);
        String[] types = { "OPEN", "INTERN", "SCHOLARSHIP", "PHD", "CAREER", "CAREER_PHD", "CAREER_MASTER" };
        for (int n = 0; n < seeded.size(); n++) {
            JsonNode a = seeded.get(n);
            boolean experienced = n >= 6;
            assertThat(a.get("track").asText()).isEqualTo(experienced ? "EXPERIENCED" : "NEW_GRAD");
            assertThat(a.get("applicantType").asText()).isEqualTo(types[n / 2]);
            assertThat(a.get("interviewType").asText()).isEqualTo(n % 2 == 0 ? "PERSONALITY" : "JOB");
            assertThat(a.get("name").asText()).isEqualTo(n % 2 == 0 ? "인성 면접" : "직무 면접");
            assertThat(a.get("order").asInt()).isEqualTo(n % 2 + 1);
            assertThat(a.get("liveEnabled").asBoolean()).isEqualTo(experienced);
            assertThat(a.get("enabled").asBoolean()).isTrue();
            assertThat(a.get("everUsed").asBoolean()).isTrue();
            assertThat(a.get("questionTypes")).isEmpty(); // 질문 유형 견본은 넣지 않는다.
            assertThat(a.get("maxQuestions").asInt()).isEqualTo(5);
            assertThat(a.get("maxFollowUps").asInt()).isEqualTo(2);
            assertThat(a.get("followUpCount").asInt()).isEqualTo(2);
            assertThat(a.get("reportItemCount").asInt()).isEqualTo(3);
            assertThat(a.get("use").get("applicants").asInt()).isZero();
            assertThat(a.get("use").get("interviews").asInt()).isZero();
            assertThat(a.get("use").get("bank").asInt()).isZero();
            assertThat(a.get("use").get("any").asBoolean()).isFalse();
            assertThat(a.get("last").asBoolean()).isFalse();
        }

        // 하나 읽기는 목록의 한 줄과 같은 모양이다.
        JsonNode first = seeded.get(0);
        assertThat(apiGet(admin, AGENTS + "/" + first.get("id").asLong()).expect(200).json).isEqualTo(first);
        assertThat(apiGet(admin, AGENTS + "/99999999").expect(404).json.get("code").asText()).isEqualTo("AGENT_NOT_FOUND");
    }

    @Test
    void addsKindsAndChecksNameAndCode() throws Exception {
        // 신입: 코드는 시스템이 KIND{id} 로 붙인다. 처음에는 사용 여부 N.
        JsonNode added = api(HttpMethod.POST, admin, AGENTS, "{\"track\":\"NEW_GRAD\",\"applicantType\":\"INTERN\",\"name\":\"  추가검증 면접  \"}")
                .expect(200).json;
        long id = remember(added);
        assertThat(added.get("interviewType").asText()).isEqualTo("KIND" + id);
        assertThat(added.get("name").asText()).isEqualTo("추가검증 면접");
        assertThat(added.get("track").asText()).isEqualTo("NEW_GRAD");
        assertThat(added.get("applicantType").asText()).isEqualTo("INTERN");
        assertThat(added.get("order").asInt()).isEqualTo(3);
        assertThat(added.get("enabled").asBoolean()).isFalse();
        assertThat(added.get("everUsed").asBoolean()).isFalse();
        assertThat(added.get("liveEnabled").asBoolean()).isFalse();
        assertThat(added.get("questionTypes")).isEmpty();
        assertThat(added.get("last").asBoolean()).isFalse();

        // 유형, 이름
        assertCode(api(HttpMethod.POST, admin, AGENTS, "{\"track\":\"NEW_GRAD\",\"applicantType\":\"CAREER\",\"name\":\"없는 유형\"}"), 400,
                "VALIDATION");
        assertCode(api(HttpMethod.POST, admin, AGENTS, "{\"track\":\"NEW_GRAD\",\"applicantType\":\"INTERN\",\"name\":\"  \"}"), 400,
                "VALIDATION");
        assertCode(api(HttpMethod.POST, admin, AGENTS,
                "{\"track\":\"NEW_GRAD\",\"applicantType\":\"INTERN\",\"name\":\"스물한 글자가 넘는 아주 긴 면접 종류 이름\"}"), 400, "VALIDATION");
        assertCode(api(HttpMethod.POST, admin, AGENTS, "{\"track\":\"NEW_GRAD\",\"applicantType\":\"INTERN\",\"name\":\"인성 면접\"}"), 409,
                "AGENT_NAME_DUPLICATE");
        // 같은 이름이라도 유형이 다르면 겹치지 않는다.
        remember(api(HttpMethod.POST, admin, AGENTS, "{\"track\":\"NEW_GRAD\",\"applicantType\":\"OPEN\",\"name\":\"추가검증 면접\"}")
                .expect(200).json);

        // 경력: 코드 필수, 형식, 같은 유형 안의 중복(적은 코드는 대문자로 바꿔 본다)
        assertCode(api(HttpMethod.POST, admin, AGENTS, "{\"track\":\"EXPERIENCED\",\"applicantType\":\"CAREER\",\"name\":\"임원검증 면접\"}"), 400,
                "VALIDATION");
        assertCode(api(HttpMethod.POST, admin, AGENTS,
                "{\"track\":\"EXPERIENCED\",\"applicantType\":\"CAREER\",\"name\":\"임원검증 면접\",\"code\":\"bad code!\"}"), 400, "VALIDATION");
        assertCode(api(HttpMethod.POST, admin, AGENTS,
                "{\"track\":\"EXPERIENCED\",\"applicantType\":\"CAREER\",\"name\":\"임원검증 면접\",\"code\":\"job\"}"), 409, "AGENT_CODE_DUPLICATE");
        JsonNode executive = api(HttpMethod.POST, admin, AGENTS,
                "{\"track\":\"EXPERIENCED\",\"applicantType\":\"CAREER\",\"name\":\"임원검증 면접\",\"code\":\"t_exec-1\",\"liveEnabled\":true}")
                .expect(200).json;
        remember(executive);
        assertThat(executive.get("interviewType").asText()).isEqualTo("T_EXEC-1");
        assertThat(executive.get("liveEnabled").asBoolean()).isTrue();
        assertThat(executive.get("enabled").asBoolean()).isFalse();
        assertThat(executive.get("order").asInt()).isEqualTo(3);

        // 복사: 다른 구분에서는 안 된다. 없는 면접 종류는 404.
        JsonNode error = api(HttpMethod.POST, admin, AGENTS, "{\"track\":\"NEW_GRAD\",\"applicantType\":\"INTERN\",\"name\":\"복사검증 면접\","
                + "\"copyFrom\":{\"agentId\":" + executive.get("id").asLong() + "}}").expect(400).json;
        assertThat(error.get("code").asText()).isEqualTo("COPY_TRACK_MISMATCH");
        assertThat(error.get("message").asText()).isEqualTo("신입과 경력은 참고하는 지원자 정보가 달라 서로 복사할 수 없습니다.");
        assertCode(api(HttpMethod.POST, admin, AGENTS, "{\"track\":\"NEW_GRAD\",\"applicantType\":\"INTERN\",\"name\":\"복사검증 면접\","
                + "\"copyFrom\":{\"agentId\":99999999}}"), 404, "AGENT_NOT_FOUND");
    }

    @Test
    void copyingMakesNewIdsForQuestionTypesAndSettings() throws Exception {
        long source = newKind("EXPERIENCED", "CAREER", "복사원본 면접", "T_SRC", true);
        long sourceTypeId = api(HttpMethod.POST, admin, AGENTS + "/" + source + "/question-types", questionType("잦은 이동", "AND")).expect(200).json
                .get("id").asLong();
        api(HttpMethod.PUT, admin, AGENTS + "/" + source + "/question-ban", "{\"ban\":\"사생활은 묻지 않는다.\"}").expect(200);
        api(HttpMethod.PUT, admin, AGENTS + "/" + source + "/question-setting", "{\"maxQuestions\":3,\"maxFollowUps\":1,\"personaId\":null}")
                .expect(200);
        api(HttpMethod.PUT, admin, AGENTS + "/" + source + "/follow-up",
                "{\"prompt\":\"역할을 확인한다.\",\"count\":3,\"usePersonaTone\":false,\"ban\":\"내부 수치는 묻지 않는다.\"}").expect(200);
        api(HttpMethod.PUT, admin, AGENTS + "/" + source + "/report", "{\"items\":[{\"name\":\"전문성\",\"description\":\"깊이\"},{\"name\":\"판단\"}],"
                + "\"include\":{\"good\":true,\"unknown\":true},\"prompt\":\"사실만 쓴다.\"}").expect(200);

        // parts 를 보내지 않으면 셋 다 복사한다. 면접 AI 사용 여부는 원본의 값.
        JsonNode copy = api(HttpMethod.POST, admin, AGENTS, "{\"track\":\"EXPERIENCED\",\"applicantType\":\"CAREER_PHD\",\"name\":\"복사본 면접\","
                + "\"code\":\"T_COPY\",\"copyFrom\":{\"agentId\":" + source + "}}").expect(200).json;
        long copyId = remember(copy);
        assertThat(copy.get("liveEnabled").asBoolean()).isTrue();
        assertThat(copy.get("enabled").asBoolean()).isFalse();
        assertThat(copy.get("questionTypes")).hasSize(1);
        assertThat(copy.get("questionTypes").get(0).get("name").asText()).isEqualTo("잦은 이동");
        assertThat(copy.get("questionTypes").get(0).get("id").asLong()).isNotEqualTo(sourceTypeId);
        assertThat(copy.get("maxQuestions").asInt()).isEqualTo(3);
        assertThat(copy.get("maxFollowUps").asInt()).isEqualTo(1);
        assertThat(copy.get("followUpCount").asInt()).isEqualTo(3);
        assertThat(copy.get("reportItemCount").asInt()).isEqualTo(2);

        JsonNode prep = apiGet(admin, AGENTS + "/" + copyId + "/question-types").expect(200).json;
        assertThat(prep.get("ban").asText()).isEqualTo("사생활은 묻지 않는다.");
        assertThat(prep.get("banBy").asText()).isEqualTo(ADMIN_NAME);
        assertThat(prep.get("setting").get("savedBy").asText()).isEqualTo(ADMIN_NAME);
        JsonNode copiedType = prep.get("items").get(0);
        assertThat(copiedType.get("criteria").asText()).isEqualTo("이동을 결정한 기준을 확인한다.");
        assertThat(copiedType.get("conditions")).hasSize(2);
        assertThat(copiedType.get("conditions").get(0).get("source").asText()).isEqualTo("sample_career");
        assertThat(copiedType.get("conditions").get(0).get("fields").get(1).asText()).isEqualTo("end_on");
        assertThat(copiedType.get("conditions").get(1).get("condition").asText()).isEqualTo("2건 이상");
        JsonNode followUp = apiGet(admin, AGENTS + "/" + copyId + "/follow-up").expect(200).json;
        assertThat(followUp.get("prompt").asText()).isEqualTo("역할을 확인한다.");
        assertThat(followUp.get("usePersonaTone").asBoolean()).isFalse();
        assertThat(followUp.get("ban").asText()).isEqualTo("내부 수치는 묻지 않는다.");
        assertThat(followUp.get("updatedBy").asText()).isEqualTo(ADMIN_NAME);
        JsonNode report = apiGet(admin, AGENTS + "/" + copyId + "/report").expect(200).json;
        assertThat(report.get("items")).hasSize(2);
        assertThat(report.get("items").get(0).get("description").asText()).isEqualTo("깊이");
        assertThat(report.get("items").get(1).get("description").asText()).isEmpty();
        assertThat(report.get("include").get("good").asBoolean()).isTrue();
        assertThat(report.get("include").get("bad").asBoolean()).isFalse();
        assertThat(report.get("include").get("unknown").asBoolean()).isTrue();
        assertThat(report.get("prompt").asText()).isEqualTo("사실만 쓴다.");

        // 복사본을 고쳐도 원본은 그대로다.
        api(HttpMethod.DELETE, admin, AGENTS + "/" + copyId + "/question-types/" + copiedType.get("id").asLong(), null).expect(204);
        assertThat(apiGet(admin, AGENTS + "/" + source).expect(200).json.get("questionTypes")).hasSize(1);

        // 고른 것만 복사한다: 리포트만.
        long reportOnly = remember(api(HttpMethod.POST, admin, AGENTS, "{\"track\":\"EXPERIENCED\",\"applicantType\":\"CAREER_PHD\","
                + "\"name\":\"리포트만 복사\",\"code\":\"T_COPY2\",\"liveEnabled\":false,\"copyFrom\":{\"agentId\":" + source
                + ",\"parts\":[\"REPORT\"]}}").expect(200).json);
        JsonNode partial = apiGet(admin, AGENTS + "/" + reportOnly).expect(200).json;
        assertThat(partial.get("liveEnabled").asBoolean()).isFalse();
        assertThat(partial.get("questionTypes")).isEmpty();
        assertThat(partial.get("maxQuestions").asInt()).isEqualTo(5);
        assertThat(partial.get("reportItemCount").asInt()).isEqualTo(2);
        assertThat(apiGet(admin, AGENTS + "/" + reportOnly + "/follow-up").expect(200).json.get("updatedAt").isNull()).isTrue();
        assertThat(apiGet(admin, AGENTS + "/" + reportOnly + "/report").expect(200).json.get("updatedAt").isNull()).isFalse();

        // 저장한 적 없는 면접 종류에서 복사하면 그 기본값이 복사된다.
        long seededJob = seededId("EXPERIENCED", "CAREER", "JOB");
        long fromDefault = remember(api(HttpMethod.POST, admin, AGENTS, "{\"track\":\"EXPERIENCED\",\"applicantType\":\"PHD\","
                + "\"name\":\"기본값 복사\",\"code\":\"T_COPY3\",\"copyFrom\":{\"agentId\":" + seededJob + "}}").expect(200).json);
        JsonNode copiedReport = apiGet(admin, AGENTS + "/" + fromDefault + "/report").expect(200).json;
        assertThat(copiedReport.get("items").get(0).get("name").asText()).isEqualTo("직무 역량");
        assertThat(copiedReport.get("updatedBy").asText()).isEqualTo(ADMIN_NAME);
        assertThat(apiGet(admin, AGENTS + "/" + fromDefault + "/follow-up").expect(200).json.get("ban").asText())
                .isEqualTo("전 직장의 영업 비밀에 해당하는 내용은 묻지 않는다.");
    }

    @Test
    void patchChangesOnlyWhatIsSent() throws Exception {
        long newGrad = newKind("NEW_GRAD", "SCHOLARSHIP", "고치기검증 면접", null, null);
        String url = AGENTS + "/" + newGrad;

        // 신입의 코드는 시스템이 정한다.
        JsonNode error = api(HttpMethod.PATCH, admin, url, "{\"code\":\"MINE\"}").expect(400).json;
        assertThat(error.get("code").asText()).isEqualTo("VALIDATION");
        assertThat(error.get("message").asText()).isEqualTo("신입의 면접 종류 코드는 시스템이 정합니다.");

        // 이름: 빈칸, 같은 유형 안의 중복, 자기 이름은 그대로 보내도 된다.
        assertCode(api(HttpMethod.PATCH, admin, url, "{\"name\":\"\"}"), 400, "VALIDATION");
        assertCode(api(HttpMethod.PATCH, admin, url, "{\"name\":null}"), 400, "VALIDATION");
        assertCode(api(HttpMethod.PATCH, admin, url, "{\"name\":\"직무 면접\"}"), 409, "AGENT_NAME_DUPLICATE");
        api(HttpMethod.PATCH, admin, url, "{\"name\":\"고치기검증 면접\"}").expect(200);
        JsonNode renamed = api(HttpMethod.PATCH, admin, url, "{\"name\":\"이름바꿈 면접\"}").expect(200).json;
        assertThat(renamed.get("name").asText()).isEqualTo("이름바꿈 면접");
        assertThat(renamed.get("interviewType").asText()).isEqualTo("KIND" + newGrad);
        assertThat(renamed.get("enabled").asBoolean()).isFalse();

        // 사용 여부를 켜면 everUsed 가 true 가 되고, 꺼도 true 로 남는다.
        JsonNode on = api(HttpMethod.PATCH, admin, url, "{\"enabled\":true}").expect(200).json;
        assertThat(on.get("enabled").asBoolean()).isTrue();
        assertThat(on.get("everUsed").asBoolean()).isTrue();
        JsonNode off = api(HttpMethod.PATCH, admin, url, "{\"enabled\":false,\"liveEnabled\":true}").expect(200).json;
        assertThat(off.get("enabled").asBoolean()).isFalse();
        assertThat(off.get("everUsed").asBoolean()).isTrue();
        assertThat(off.get("liveEnabled").asBoolean()).isTrue();
        assertThat(off.get("name").asText()).isEqualTo("이름바꿈 면접");

        // 경력: 코드를 바꿀 수 있다(쓰인 곳이 없을 때). 형식과 중복을 본다.
        long experienced = newKind("EXPERIENCED", "CAREER_MASTER", "코드검증 면접", "T_OLD", false);
        String expUrl = AGENTS + "/" + experienced;
        assertCode(api(HttpMethod.PATCH, admin, expUrl, "{\"code\":\"personality\"}"), 409, "AGENT_CODE_DUPLICATE");
        assertCode(api(HttpMethod.PATCH, admin, expUrl, "{\"code\":\"한글\"}"), 400, "VALIDATION");
        JsonNode recoded = api(HttpMethod.PATCH, admin, expUrl, "{\"code\":\"t_new\"}").expect(200).json;
        assertThat(recoded.get("interviewType").asText()).isEqualTo("T_NEW");
        assertThat(recoded.get("name").asText()).isEqualTo("코드검증 면접");

        assertCode(api(HttpMethod.PATCH, admin, AGENTS + "/99999999", "{\"enabled\":true}"), 404, "AGENT_NOT_FOUND");
    }

    @Test
    void deleteRemovesTheKindWithItsSettingsButNotTheLastOne() throws Exception {
        long id = newKind("NEW_GRAD", "OPEN", "지우기검증 면접", null, null);
        long typeId = api(HttpMethod.POST, admin, AGENTS + "/" + id + "/question-types", questionType("지울 유형", "AND")).expect(200).json
                .get("id").asLong();
        api(HttpMethod.PUT, admin, AGENTS + "/" + id + "/report",
                "{\"items\":[{\"name\":\"항목\"}],\"include\":{\"good\":true},\"prompt\":\"지침\"}").expect(200);

        JsonNode ok = api(HttpMethod.DELETE, admin, AGENTS + "/" + id, null).expect(200).json;
        assertThat(ok.get("ok").asBoolean()).isTrue();
        assertCode(apiGet(admin, AGENTS + "/" + id), 404, "AGENT_NOT_FOUND");
        assertThat(questionTypeRepository.findById(typeId)).isNotPresent();
        assertCode(api(HttpMethod.DELETE, admin, AGENTS + "/" + id, null), 404, "AGENT_NOT_FOUND");

        // 유형의 마지막 면접 종류는 지울 수 없다. 처음 넣은 유형을 건드리지 않으려고 테스트용 유형을 따로 만든다.
        RecruitType type = new RecruitType();
        type.setTrack(Track.NEW_GRAD);
        type.setCode("T_ONLY");
        type.setName("테스트 유형");
        type.setSortNo(99);
        type.setEnabled(true);
        createdTypes.add(recruitTypeRepository.save(type).getId());
        JsonNode only = api(HttpMethod.POST, admin, AGENTS, "{\"track\":\"NEW_GRAD\",\"applicantType\":\"T_ONLY\",\"name\":\"하나뿐인 면접\"}")
                .expect(200).json;
        assertThat(only.get("last").asBoolean()).isTrue();
        assertThat(only.get("order").asInt()).isEqualTo(1);
        JsonNode error = api(HttpMethod.DELETE, admin, AGENTS + "/" + only.get("id").asLong(), null).expect(409).json;
        assertThat(error.get("code").asText()).isEqualTo("AGENT_LAST");
        assertThat(error.get("message").asText()).isEqualTo("유형마다 면접 종류가 하나는 있어야 합니다.");

        // 하나 더 있으면 지울 수 있다.
        long second = api(HttpMethod.POST, admin, AGENTS, "{\"track\":\"NEW_GRAD\",\"applicantType\":\"T_ONLY\",\"name\":\"둘째 면접\"}")
                .expect(200).json.get("id").asLong();
        assertThat(apiGet(admin, AGENTS + "/" + only.get("id").asLong()).expect(200).json.get("last").asBoolean()).isFalse();
        api(HttpMethod.DELETE, admin, AGENTS + "/" + only.get("id").asLong(), null).expect(200);
        assertThat(apiGet(admin, AGENTS + "/" + second).expect(200).json.get("last").asBoolean()).isTrue();
    }

    @Test
    void questionTypesAreAddedEditedOrderedAndRemoved() throws Exception {
        long id = newKind("NEW_GRAD", "OPEN", "질문유형검증 면접", null, null);
        String url = AGENTS + "/" + id + "/question-types";

        // 처음: 질문 유형 없음, 처음 값 5 · 2 · 페르소나 없음, 범위
        JsonNode empty = apiGet(admin, url).expect(200).json;
        assertThat(empty.get("ban").asText()).isEmpty();
        assertThat(empty.get("banAt").isNull()).isTrue();
        assertThat(empty.get("banBy").isNull()).isTrue();
        assertThat(empty.get("items")).isEmpty();
        assertThat(empty.get("setting").get("maxQuestions").asInt()).isEqualTo(5);
        assertThat(empty.get("setting").get("maxFollowUps").asInt()).isEqualTo(2);
        assertThat(empty.get("setting").get("personaId").isNull()).isTrue();
        assertThat(empty.get("setting").get("personaOff").asBoolean()).isFalse();
        assertThat(empty.get("setting").get("savedAt").isNull()).isTrue();
        assertThat(empty.get("setting").get("savedBy").isNull()).isTrue();
        assertThat(empty.get("limits").get("maxQuestions").get("min").asInt()).isEqualTo(1);
        assertThat(empty.get("limits").get("maxQuestions").get("max").asInt()).isEqualTo(10);
        assertThat(empty.get("limits").get("maxFollowUps").get("min").asInt()).isEqualTo(0);
        assertThat(empty.get("limits").get("maxFollowUps").get("max").asInt()).isEqualTo(4);

        // 필수 칸과 대상 조건
        JsonNode required = api(HttpMethod.POST, admin, url, "{\"name\":\"이름만\",\"description\":\"설명\"}").expect(400).json;
        assertThat(required.get("code").asText()).isEqualTo("VALIDATION");
        assertThat(required.get("message").asText()).isEqualTo("질문 유형 이름, 설명, 질문 생성 기준을 채워 주세요.");
        JsonNode noCondition = api(HttpMethod.POST, admin, url, "{\"name\":\"조건 없음\",\"description\":\"설명\",\"criteria\":\"기준\","
                + "\"conditions\":[{\"source\":\"sample_education\",\"fields\":[],\"condition\":\"조건\"}]}").expect(400).json;
        assertThat(noCondition.get("code").asText()).isEqualTo("VALIDATION");
        assertThat(noCondition.get("message").asText()).isEqualTo("대상 조건마다 지원자 정보, 항목, 조건을 채워 주세요.");
        assertCode(api(HttpMethod.POST, admin, url, "{\"name\":\"조건 없음\",\"description\":\"설명\",\"criteria\":\"기준\",\"conditions\":[]}"), 400,
                "VALIDATION");

        // 추가: 맨 아래에 들어간다.
        JsonNode first = api(HttpMethod.POST, admin, url, questionType("  첫째 유형 ", null)).expect(200).json;
        assertThat(first.get("name").asText()).isEqualTo("첫째 유형");
        assertThat(first.get("description").asText()).isEqualTo("이동이 잦은 사람");
        assertThat(first.get("conditionMode").asText()).isEqualTo("AND");
        assertThat(first.get("enabled").asBoolean()).isTrue();
        assertThat(first.get("examples").asText()).isEqualTo("최근에 옮길 때 무엇을 기준으로 결정했나요?");
        assertThat(first.get("fallback").asText()).isEmpty();
        assertThat(first.get("ban").asText()).isEmpty();
        assertThat(first.get("updatedBy").asText()).isEqualTo(ADMIN_NAME);
        assertThat(first.get("updatedAt").asText()).isNotEmpty();
        assertThat(first.get("conditions")).hasSize(2);
        assertThat(first.get("conditions").get(0).get("fields")).hasSize(2);
        JsonNode second = api(HttpMethod.POST, admin, url, "{\"name\":\"둘째 유형\",\"description\":\"설명\",\"criteria\":\"기준\","
                + "\"conditionMode\":\"OR\",\"enabled\":false,\"ban\":\"묻지 않을 것\","
                + "\"conditions\":[{\"source\":\"sample_education\",\"fields\":[\"score\"],\"condition\":\"4.0 이상\"}]}").expect(200).json;
        assertThat(second.get("conditionMode").asText()).isEqualTo("OR");
        assertThat(second.get("enabled").asBoolean()).isFalse();
        assertThat(second.get("ban").asText()).isEqualTo("묻지 않을 것");
        long firstId = first.get("id").asLong();
        long secondId = second.get("id").asLong();

        // 같은 면접 종류 안에서 이름이 겹치면 안 된다. 다른 면접 종류에서는 같은 이름을 쓸 수 있다.
        JsonNode duplicate = api(HttpMethod.POST, admin, url, questionType("첫째 유형", null)).expect(409).json;
        assertThat(duplicate.get("code").asText()).isEqualTo("QUESTION_TYPE_EXISTS");
        long other = newKind("NEW_GRAD", "INTERN", "질문유형검증 면접", null, null);
        long otherTypeId = api(HttpMethod.POST, admin, AGENTS + "/" + other + "/question-types", questionType("첫째 유형", null)).expect(200).json
                .get("id").asLong();

        // 수정: 대상 조건은 통째로 바뀐다. 자기 이름은 그대로 보내도 된다.
        JsonNode edited = api(HttpMethod.PUT, admin, url + "/" + firstId, "{\"name\":\"첫째 유형\",\"description\":\"고친 설명\",\"criteria\":\"고친 기준\","
                + "\"conditions\":[{\"source\":\"sample_award\",\"fields\":[\"title\"],\"condition\":\"1건 이상\"}],\"fallback\":\"대신 묻는 질문\"}")
                .expect(200).json;
        assertThat(edited.get("id").asLong()).isEqualTo(firstId);
        assertThat(edited.get("description").asText()).isEqualTo("고친 설명");
        assertThat(edited.get("examples").asText()).isEmpty();
        assertThat(edited.get("fallback").asText()).isEqualTo("대신 묻는 질문");
        assertThat(edited.get("conditions")).hasSize(1);
        assertThat(edited.get("conditions").get(0).get("source").asText()).isEqualTo("sample_award");
        assertCode(api(HttpMethod.PUT, admin, url + "/" + firstId, questionType("둘째 유형", null)), 409, "QUESTION_TYPE_EXISTS");
        assertCode(api(HttpMethod.PUT, admin, url + "/" + firstId, "{\"name\":\"첫째 유형\"}"), 400, "VALIDATION");
        assertCode(api(HttpMethod.PUT, admin, url + "/99999999", questionType("없는 유형", null)), 404, "QUESTION_TYPE_NOT_FOUND");
        // 다른 면접 종류의 질문 유형은 이 면접 종류의 것이 아니다.
        assertCode(api(HttpMethod.PUT, admin, url + "/" + otherTypeId, questionType("남의 유형", null)), 404, "QUESTION_TYPE_NOT_FOUND");
        assertCode(api(HttpMethod.DELETE, admin, url + "/" + otherTypeId, null), 404, "QUESTION_TYPE_NOT_FOUND");

        // 순서: 전체를 새 순서로 보내야 한다. 응답은 질문 준비 전체.
        JsonNode badOrder = api(HttpMethod.POST, admin, url + "/order", "{\"ids\":[" + firstId + "]}").expect(400).json;
        assertThat(badOrder.get("code").asText()).isEqualTo("VALIDATION");
        assertThat(badOrder.get("message").asText()).isEqualTo("질문 유형 순서를 다시 확인해 주세요.");
        assertCode(api(HttpMethod.POST, admin, url + "/order", "{\"ids\":[" + firstId + "," + otherTypeId + "]}"), 400, "VALIDATION");
        assertCode(api(HttpMethod.POST, admin, url + "/order", "{\"ids\":[" + firstId + "," + firstId + "]}"), 400, "VALIDATION");
        JsonNode ordered = api(HttpMethod.POST, admin, url + "/order", "{\"ids\":[" + secondId + "," + firstId + "]}").expect(200).json;
        assertThat(ordered.get("items").get(0).get("id").asLong()).isEqualTo(secondId);
        assertThat(ordered.get("items").get(1).get("id").asLong()).isEqualTo(firstId);
        assertThat(ordered.has("setting")).isTrue();
        assertThat(ordered.has("limits")).isTrue();
        JsonNode agent = apiGet(admin, AGENTS + "/" + id).expect(200).json;
        assertThat(agent.get("questionTypes")).hasSize(2);
        assertThat(agent.get("questionTypes").get(0).get("name").asText()).isEqualTo("둘째 유형");
        assertThat(agent.get("questionTypes").get(0).get("enabled").asBoolean()).isFalse();
        assertThat(agent.get("questionTypes").get(1).get("id").asLong()).isEqualTo(firstId);

        // 새로 더하면 바뀐 순서의 맨 아래에 들어간다.
        long thirdId = api(HttpMethod.POST, admin, url, questionType("셋째 유형", "OR")).expect(200).json.get("id").asLong();
        JsonNode three = apiGet(admin, url).expect(200).json.get("items");
        assertThat(three.get(2).get("id").asLong()).isEqualTo(thirdId);

        // 지우기는 204
        Result deleted = api(HttpMethod.DELETE, admin, url + "/" + secondId, null).expect(204);
        assertThat(deleted.text).isEmpty();
        JsonNode left = apiGet(admin, url).expect(200).json.get("items");
        assertThat(left).hasSize(2);
        assertThat(left.get(0).get("id").asLong()).isEqualTo(firstId);
        assertCode(api(HttpMethod.DELETE, admin, url + "/" + secondId, null), 404, "QUESTION_TYPE_NOT_FOUND");
    }

    @Test
    void questionSettingAndBanAreSaved() throws Exception {
        long id = newKind("EXPERIENCED", "PHD", "설정검증 면접", "T_SET", false);
        String url = AGENTS + "/" + id + "/question-setting";

        // 범위
        JsonNode range = api(HttpMethod.PUT, admin, url, "{\"maxQuestions\":0,\"maxFollowUps\":2}").expect(400).json;
        assertThat(range.get("code").asText()).isEqualTo("VALIDATION");
        assertThat(range.get("message").asText()).isEqualTo("질문은 1~10개, 예상 꼬리 질문은 0~4개 사이에서 정해 주세요.");
        assertCode(api(HttpMethod.PUT, admin, url, "{\"maxQuestions\":11,\"maxFollowUps\":2}"), 400, "VALIDATION");
        assertCode(api(HttpMethod.PUT, admin, url, "{\"maxQuestions\":5,\"maxFollowUps\":5}"), 400, "VALIDATION");
        assertCode(api(HttpMethod.PUT, admin, url, "{\"maxQuestions\":5,\"maxFollowUps\":-1}"), 400, "VALIDATION");
        assertCode(api(HttpMethod.PUT, admin, url, "{\"maxQuestions\":2.5,\"maxFollowUps\":1}"), 400, "VALIDATION");
        assertCode(api(HttpMethod.PUT, admin, url, "{\"maxQuestions\":\"많이\",\"maxFollowUps\":1}"), 400, "VALIDATION");
        assertCode(api(HttpMethod.PUT, admin, url, "{\"maxFollowUps\":1}"), 400, "VALIDATION");

        // 저장: 응답은 질문 준비 전체
        JsonNode saved = api(HttpMethod.PUT, admin, url, "{\"maxQuestions\":10,\"maxFollowUps\":0,\"personaId\":null}").expect(200).json;
        assertThat(saved.get("setting").get("maxQuestions").asInt()).isEqualTo(10);
        assertThat(saved.get("setting").get("maxFollowUps").asInt()).isZero();
        assertThat(saved.get("setting").get("personaId").isNull()).isTrue();
        assertThat(saved.get("setting").get("savedBy").asText()).isEqualTo(ADMIN_NAME);
        assertThat(saved.get("setting").get("savedAt").asText()).isNotEmpty();
        assertThat(saved.has("items")).isTrue();
        assertThat(saved.get("banAt").isNull()).isTrue();
        JsonNode agent = apiGet(admin, AGENTS + "/" + id).expect(200).json;
        assertThat(agent.get("maxQuestions").asInt()).isEqualTo(10);
        assertThat(agent.get("maxFollowUps").asInt()).isZero();

        // 기본 페르소나: 없는 것과 꺼 둔 것은 쓸 수 없다.
        String personaId = api(HttpMethod.POST, admin, "/api/v1/admin/personas",
                "{\"name\":\"에이전트설정 검증형\",\"tone\":\"NAVY\",\"description\":\"설명\",\"interviewStyle\":\"스타일\"}").expect(200).json.get("id")
                .asText();
        createdPersonas.add(personaId);
        JsonNode missing = api(HttpMethod.PUT, admin, url, "{\"maxQuestions\":5,\"maxFollowUps\":2,\"personaId\":\"PSN0000000000000000\"}").expect(400).json;
        assertThat(missing.get("code").asText()).isEqualTo("PERSONA_NOT_AVAILABLE");
        assertThat(missing.get("message").asText()).isEqualTo("쓸 수 없는 페르소나입니다.");
        api(HttpMethod.PATCH, admin, "/api/v1/admin/personas/" + personaId, "{\"enabled\":false}").expect(200);
        assertCode(api(HttpMethod.PUT, admin, url, "{\"maxQuestions\":5,\"maxFollowUps\":2,\"personaId\":\"" + personaId + "\"}"), 400,
                "PERSONA_NOT_AVAILABLE");
        // 막힌 저장은 값을 바꾸지 않는다.
        assertThat(apiGet(admin, AGENTS + "/" + id).expect(200).json.get("maxQuestions").asInt()).isEqualTo(10);
        api(HttpMethod.PATCH, admin, "/api/v1/admin/personas/" + personaId, "{\"enabled\":true}").expect(200);
        JsonNode withPersona = api(HttpMethod.PUT, admin, url, "{\"maxQuestions\":4,\"maxFollowUps\":3,\"personaId\":\"" + personaId + "\"}")
                .expect(200).json;
        assertThat(withPersona.get("setting").get("personaId").asText()).isEqualTo(personaId);
        assertThat(withPersona.get("setting").get("personaOff").asBoolean()).isFalse();

        // 정해 둔 페르소나가 꺼지거나 지워지면 personaId 는 null, personaOff 는 true.
        api(HttpMethod.PATCH, admin, "/api/v1/admin/personas/" + personaId, "{\"enabled\":false}").expect(200);
        JsonNode off = apiGet(admin, AGENTS + "/" + id + "/question-types").expect(200).json.get("setting");
        assertThat(off.get("personaId").isNull()).isTrue();
        assertThat(off.get("personaOff").asBoolean()).isTrue();
        assertThat(off.get("maxQuestions").asInt()).isEqualTo(4);
        api(HttpMethod.PATCH, admin, "/api/v1/admin/personas/" + personaId, "{\"enabled\":true}").expect(200);
        api(HttpMethod.DELETE, admin, "/api/v1/admin/personas/" + personaId, null).expect(204);
        createdPersonas.clear();
        assertThat(apiGet(admin, AGENTS + "/" + id + "/question-types").expect(200).json.get("setting").get("personaOff").asBoolean())
                .isTrue();
        // 그 상태에서도 다른 저장은 된다.

        // 공통 금지 질문: 앞뒤 공백을 떼고 저장한다. 비워도 된다. 질문 생성 설정은 그대로 남는다.
        JsonNode banned = api(HttpMethod.PUT, admin, AGENTS + "/" + id + "/question-ban", "{\"ban\":\"  가족 관계는 묻지 않는다.\\n혼인 여부도 묻지 않는다. \"}")
                .expect(200).json;
        assertThat(banned.get("ban").asText()).isEqualTo("가족 관계는 묻지 않는다.\n혼인 여부도 묻지 않는다.");
        assertThat(banned.get("banBy").asText()).isEqualTo(ADMIN_NAME);
        assertThat(banned.get("banAt").asText()).isNotEmpty();
        assertThat(banned.get("setting").get("maxQuestions").asInt()).isEqualTo(4);
        JsonNode cleared = api(HttpMethod.PUT, admin, AGENTS + "/" + id + "/question-ban", "{}").expect(200).json;
        assertThat(cleared.get("ban").asText()).isEmpty();
        assertThat(cleared.get("banBy").asText()).isEqualTo(ADMIN_NAME);

        // 금지 질문만 저장한 면접 종류는 질문 생성 설정이 처음 값이고 저장한 적이 없는 것으로 보인다.
        long banOnly = newKind("EXPERIENCED", "PHD", "금지질문만 면접", "T_BAN", false);
        JsonNode banOnlyPrep = api(HttpMethod.PUT, admin, AGENTS + "/" + banOnly + "/question-ban", "{\"ban\":\"금지\"}").expect(200).json;
        assertThat(banOnlyPrep.get("setting").get("maxQuestions").asInt()).isEqualTo(5);
        assertThat(banOnlyPrep.get("setting").get("savedAt").isNull()).isTrue();
    }

    @Test
    void followUpSettingHasDefaultsUntilSaved() throws Exception {
        long experienced = newKind("EXPERIENCED", "CAREER", "추천검증 면접", "T_FU", true);
        long newGrad = newKind("NEW_GRAD", "OPEN", "추천검증 면접", null, null);
        String url = AGENTS + "/" + experienced + "/follow-up";

        // 저장한 적이 없으면 기본값에 updatedAt · updatedBy 가 null. 경력만 금지 질문의 예시가 있다.
        JsonNode initial = apiGet(admin, url).expect(200).json;
        assertThat(initial.get("prompt").asText()).isEqualTo("답변에서 구체적이지 않은 부분을 찾아 사실과 본인의 역할을 확인하는 질문을 만든다.");
        assertThat(initial.get("count").asInt()).isEqualTo(2);
        assertThat(initial.get("usePersonaTone").asBoolean()).isTrue();
        assertThat(initial.get("ban").asText()).isEqualTo("전 직장의 영업 비밀에 해당하는 내용은 묻지 않는다.");
        assertThat(initial.has("updatedAt")).isTrue();
        assertThat(initial.get("updatedAt").isNull()).isTrue();
        assertThat(initial.get("updatedBy").isNull()).isTrue();
        JsonNode newGradInitial = apiGet(admin, AGENTS + "/" + newGrad + "/follow-up").expect(200).json;
        assertThat(newGradInitial.get("ban").asText()).isEmpty();
        JsonNode defaults = apiGet(admin, url + "/default").expect(200).json;
        assertThat(defaults.get("prompt").asText()).isEqualTo(initial.get("prompt").asText());
        assertThat(defaults.get("count").asInt()).isEqualTo(2);
        assertThat(defaults.get("ban").asText()).isEqualTo(initial.get("ban").asText());
        assertThat(defaults.has("updatedAt")).isFalse();

        // 저장: 지침은 필수, 개수는 1~3 으로 맞춘다.
        JsonNode blank = api(HttpMethod.PUT, admin, url, "{\"prompt\":\"  \",\"count\":2}").expect(400).json;
        assertThat(blank.get("code").asText()).isEqualTo("VALIDATION");
        assertThat(blank.get("message").asText()).isEqualTo("AI에게 주는 지침을 적어 주세요.");
        JsonNode saved = api(HttpMethod.PUT, admin, url, "{\"prompt\":\" 숫자를 확인한다. \",\"count\":9,\"usePersonaTone\":false,\"ban\":\"\"}")
                .expect(200).json;
        assertThat(saved.get("prompt").asText()).isEqualTo("숫자를 확인한다.");
        assertThat(saved.get("count").asInt()).isEqualTo(3);
        assertThat(saved.get("usePersonaTone").asBoolean()).isFalse();
        assertThat(saved.get("ban").asText()).isEmpty();
        assertThat(saved.get("updatedBy").asText()).isEqualTo(ADMIN_NAME);
        assertThat(saved.get("updatedAt").asText()).isNotEmpty();
        assertThat(apiGet(admin, url).expect(200).json).isEqualTo(saved);
        assertThat(apiGet(admin, AGENTS + "/" + experienced).expect(200).json.get("followUpCount").asInt()).isEqualTo(3);
        // 개수를 보내지 않거나 0 이면 1, usePersonaTone 을 보내지 않으면 true
        JsonNode again = api(HttpMethod.PUT, admin, url, "{\"prompt\":\"역할을 확인한다.\",\"count\":0}").expect(200).json;
        assertThat(again.get("count").asInt()).isEqualTo(1);
        assertThat(again.get("usePersonaTone").asBoolean()).isTrue();
        // 기본값은 저장한 뒤에도 그대로다.
        assertThat(apiGet(admin, url + "/default").expect(200).json).isEqualTo(defaults);
    }

    @Test
    void reportSettingHasDefaultsUntilSaved() throws Exception {
        long id = newKind("EXPERIENCED", "CAREER", "리포트검증 면접", "T_RPT", true);
        String url = AGENTS + "/" + id + "/report";

        // 저장한 적이 없으면 구분과 면접 종류에 맞는 기본값(경력의 직무 면접이 아닌 것)
        JsonNode initial = apiGet(admin, url).expect(200).json;
        assertThat(initial.get("items")).hasSize(3);
        assertThat(initial.get("items").get(1).get("name").asText()).isEqualTo("이직 동기");
        assertThat(initial.get("include").get("good").asBoolean()).isTrue();
        assertThat(initial.get("include").get("bad").asBoolean()).isTrue();
        assertThat(initial.get("include").get("quote").asBoolean()).isTrue();
        assertThat(initial.get("include").get("unknown").asBoolean()).isFalse();
        assertThat(initial.get("prompt").asText()).startsWith("점수나 등급은 매기지 않는다.");
        assertThat(initial.get("updatedAt").isNull()).isTrue();
        assertThat(initial.get("updatedBy").isNull()).isTrue();
        JsonNode defaults = apiGet(admin, url + "/default").expect(200).json;
        assertThat(defaults.get("items")).isEqualTo(initial.get("items"));
        assertThat(defaults.has("updatedAt")).isFalse();
        // 처음 넣은 면접 종류: 직무 면접, 신입의 인성 면접
        JsonNode job = apiGet(admin, AGENTS + "/" + seededId("NEW_GRAD", "OPEN", "JOB") + "/report/default").expect(200).json;
        assertThat(job.get("items").get(0).get("name").asText()).isEqualTo("직무 역량");
        assertThat(job.get("items").get(0).get("description").asText()).isEqualTo("직무 지식과 경험을 구체적 사례로 설명하는가");
        JsonNode personality = apiGet(admin, AGENTS + "/" + seededId("NEW_GRAD", "OPEN", "PERSONALITY") + "/report").expect(200).json;
        assertThat(personality.get("items").get(2).get("name").asText()).isEqualTo("가치관");

        // 검사 순서: 이름 → 중복 → 정리할 내용 → 지침
        JsonNode noName = api(HttpMethod.PUT, admin, url, "{\"items\":[{\"name\":\"전문성\"},{\"name\":\" \"}],\"include\":{\"good\":true},\"prompt\":\"지침\"}")
                .expect(400).json;
        assertThat(noName.get("code").asText()).isEqualTo("VALIDATION");
        assertThat(noName.get("message").asText()).isEqualTo("리포트 항목의 이름을 채워 주세요.");
        assertCode(api(HttpMethod.PUT, admin, url, "{\"items\":[],\"include\":{\"good\":true},\"prompt\":\"지침\"}"), 400, "VALIDATION");
        JsonNode duplicate = api(HttpMethod.PUT, admin, url, "{\"items\":[{\"name\":\"전문성\"},{\"name\":\" 전문성 \"}],\"include\":{},\"prompt\":\"\"}")
                .expect(409).json;
        assertThat(duplicate.get("code").asText()).isEqualTo("REPORT_ITEM_EXISTS");
        assertThat(duplicate.get("message").asText()).isEqualTo("같은 이름의 리포트 항목이 있습니다.");
        JsonNode noInclude = api(HttpMethod.PUT, admin, url, "{\"items\":[{\"name\":\"전문성\"}],"
                + "\"include\":{\"good\":false,\"bad\":false,\"quote\":false,\"unknown\":false},\"prompt\":\"지침\"}").expect(400).json;
        assertThat(noInclude.get("code").asText()).isEqualTo("VALIDATION");
        assertThat(noInclude.get("message").asText()).isEqualTo("리포트 항목마다 정리할 내용을 하나 이상 골라 주세요.");
        JsonNode noPrompt = api(HttpMethod.PUT, admin, url, "{\"items\":[{\"name\":\"전문성\"}],\"include\":{\"quote\":true},\"prompt\":\" \"}")
                .expect(400).json;
        assertThat(noPrompt.get("message").asText()).isEqualTo("리포트 작성 지침을 적어 주세요.");
        // 막힌 저장은 값을 바꾸지 않는다.
        assertThat(apiGet(admin, url).expect(200).json.get("updatedAt").isNull()).isTrue();

        // 저장
        JsonNode saved = api(HttpMethod.PUT, admin, url, "{\"items\":[{\"name\":\" 전문성 \",\"description\":\" 깊이가 있는가 \"},{\"name\":\"판단\"},"
                + "{\"name\":\"협업\",\"description\":\"역할\"}],\"include\":{\"quote\":true,\"unknown\":true},\"prompt\":\" 사실만 쓴다. \"}")
                .expect(200).json;
        assertThat(saved.get("items")).hasSize(3);
        assertThat(saved.get("items").get(0).get("name").asText()).isEqualTo("전문성");
        assertThat(saved.get("items").get(0).get("description").asText()).isEqualTo("깊이가 있는가");
        assertThat(saved.get("items").get(1).get("description").asText()).isEmpty();
        assertThat(saved.get("include").get("good").asBoolean()).isFalse();
        assertThat(saved.get("include").get("quote").asBoolean()).isTrue();
        assertThat(saved.get("include").get("unknown").asBoolean()).isTrue();
        assertThat(saved.get("prompt").asText()).isEqualTo("사실만 쓴다.");
        assertThat(saved.get("updatedBy").asText()).isEqualTo(ADMIN_NAME);
        assertThat(apiGet(admin, url).expect(200).json).isEqualTo(saved);
        assertThat(apiGet(admin, AGENTS + "/" + id).expect(200).json.get("reportItemCount").asInt()).isEqualTo(3);

        // 다시 저장하면 항목이 통째로 바뀐다.
        api(HttpMethod.PUT, admin, url, "{\"items\":[{\"name\":\"판단\"}],\"include\":{\"good\":true},\"prompt\":\"짧게 쓴다.\"}").expect(200);
        JsonNode replaced = apiGet(admin, url).expect(200).json;
        assertThat(replaced.get("items")).hasSize(1);
        assertThat(replaced.get("items").get(0).get("name").asText()).isEqualTo("판단");
        assertThat(apiGet(admin, AGENTS + "/" + id).expect(200).json.get("reportItemCount").asInt()).isEqualTo(1);
        // 기본값은 저장한 뒤에도 그대로다.
        assertThat(apiGet(admin, url + "/default").expect(200).json).isEqualTo(defaults);
    }

    @Test
    void followUpTestAsksTheAgentWithUnsavedValues() throws Exception {
        // 면접 AI 를 쓰지 않으면 테스트할 수 없다.
        long off = newKind("NEW_GRAD", "INTERN", "테스트검증 면접", null, null);
        JsonNode disabled = api(HttpMethod.POST, admin, AGENTS + "/" + off + "/follow-up/test", "{\"answer\":\"답변\",\"setting\":{\"count\":2}}")
                .expect(409).json;
        assertThat(disabled.get("code").asText()).isEqualTo("LIVE_DISABLED");

        long on = newKind("EXPERIENCED", "CAREER", "테스트검증 면접", "T_TEST", true);
        String url = AGENTS + "/" + on + "/follow-up/test";
        JsonNode blank = api(HttpMethod.POST, admin, url, "{\"answer\":\"  \",\"setting\":{\"count\":2}}").expect(400).json;
        assertThat(blank.get("code").asText()).isEqualTo("VALIDATION");
        assertThat(blank.get("message").asText()).isEqualTo("샘플 답변을 적어 주세요.");

        // 저장하지 않은 값으로 Agent 에 묻는다. 개수는 1~3 으로 맞춘다.
        fakeAgent.clearRecorded();
        String marker = "표식답변XQ 성능을 개선했습니다.";
        JsonNode two = api(HttpMethod.POST, admin, url, "{\"answer\":\"" + marker + "\",\"setting\":{\"prompt\":\"표식지침ZK\",\"count\":2,"
                + "\"usePersonaTone\":true,\"ban\":\"표식금지WJ\"}}").expect(200).json;
        assertThat(two.get("items")).hasSize(2);
        assertThat(two.get("items").get(0).asText()).isEqualTo("그 일에서 본인이 직접 맡은 부분은 무엇이었나요?");
        assertThat(two.get("items").get(1).asText()).isEqualTo("결과를 숫자로 말한다면 어느 정도였나요?");
        FollowUpTestDtos.Request sent = null;
        for (Object request : fakeAgent.getRecorded()) {
            if (request instanceof FollowUpTestDtos.Request && marker.equals(((FollowUpTestDtos.Request) request).getAnswer())) {
                sent = (FollowUpTestDtos.Request) request;
            }
        }
        assertThat(sent).as("Fake Agent 가 받은 꼬리 질문 테스트 요청").isNotNull();
        assertThat(sent.getPrompt()).isEqualTo("표식지침ZK");
        assertThat(sent.getBan()).isEqualTo("표식금지WJ");
        assertThat(sent.getCount()).isEqualTo(2);
        assertThat(sent.getTrack()).isEqualTo(Track.EXPERIENCED);
        assertThat(sent.getInterviewTypeName()).isEqualTo("테스트검증 면접");
        // Agent 로 가는 JSON 의 필드는 정해진 여섯 개뿐이다(지원자 정보를 넣지 않는다).
        JsonNode sentJson = objectMapper.valueToTree(sent);
        List<String> fields = new ArrayList<String>();
        sentJson.fieldNames().forEachRemaining(fields::add);
        assertThat(fields).containsExactlyInAnyOrder("answer", "prompt", "count", "ban", "track", "interviewTypeName");

        assertThat(api(HttpMethod.POST, admin, url, "{\"answer\":\"답변\",\"setting\":{\"count\":9}}").expect(200).json.get("items")).hasSize(3);
        assertThat(api(HttpMethod.POST, admin, url, "{\"answer\":\"답변\"}").expect(200).json.get("items")).hasSize(1);
        // 테스트는 저장하지 않는다.
        assertThat(apiGet(admin, AGENTS + "/" + on + "/follow-up").expect(200).json.get("updatedAt").isNull()).isTrue();
    }

    @Test
    void onlyAdminsCanUseIt() throws Exception {
        String interviewer = login("E1002");
        long id = seededId("NEW_GRAD", "OPEN", "JOB");
        assertCode(apiGet(interviewer, AGENTS), 403, "FORBIDDEN");
        assertCode(apiGet(interviewer, AGENTS + "/" + id), 403, "FORBIDDEN");
        assertCode(api(HttpMethod.POST, interviewer, AGENTS, "{\"track\":\"NEW_GRAD\",\"applicantType\":\"OPEN\",\"name\":\"면접위원이 만든 것\"}"), 403,
                "FORBIDDEN");
        assertCode(api(HttpMethod.PATCH, interviewer, AGENTS + "/" + id, "{\"enabled\":false}"), 403, "FORBIDDEN");
        assertCode(api(HttpMethod.DELETE, interviewer, AGENTS + "/" + id, null), 403, "FORBIDDEN");
        assertCode(apiGet(interviewer, AGENTS + "/" + id + "/question-types"), 403, "FORBIDDEN");
        assertCode(api(HttpMethod.PUT, interviewer, AGENTS + "/" + id + "/question-ban", "{\"ban\":\"x\"}"), 403, "FORBIDDEN");
        assertCode(api(HttpMethod.PUT, interviewer, AGENTS + "/" + id + "/question-setting", "{\"maxQuestions\":1,\"maxFollowUps\":0}"), 403,
                "FORBIDDEN");
        assertCode(api(HttpMethod.POST, interviewer, AGENTS + "/" + id + "/question-types", questionType("면접위원의 유형", null)), 403,
                "FORBIDDEN");
        assertCode(api(HttpMethod.PUT, interviewer, AGENTS + "/" + id + "/question-types/1", questionType("면접위원의 유형", null)), 403,
                "FORBIDDEN");
        assertCode(api(HttpMethod.DELETE, interviewer, AGENTS + "/" + id + "/question-types/1", null), 403, "FORBIDDEN");
        assertCode(api(HttpMethod.POST, interviewer, AGENTS + "/" + id + "/question-types/order", "{\"ids\":[]}"), 403, "FORBIDDEN");
        assertCode(apiGet(interviewer, AGENTS + "/" + id + "/follow-up"), 403, "FORBIDDEN");
        assertCode(apiGet(interviewer, AGENTS + "/" + id + "/follow-up/default"), 403, "FORBIDDEN");
        assertCode(api(HttpMethod.PUT, interviewer, AGENTS + "/" + id + "/follow-up", "{\"prompt\":\"x\"}"), 403, "FORBIDDEN");
        assertCode(api(HttpMethod.POST, interviewer, AGENTS + "/" + id + "/follow-up/test", "{\"answer\":\"x\"}"), 403, "FORBIDDEN");
        assertCode(apiGet(interviewer, AGENTS + "/" + id + "/report"), 403, "FORBIDDEN");
        assertCode(apiGet(interviewer, AGENTS + "/" + id + "/report/default"), 403, "FORBIDDEN");
        assertCode(api(HttpMethod.PUT, interviewer, AGENTS + "/" + id + "/report", "{\"prompt\":\"x\"}"), 403, "FORBIDDEN");
        // 로그인하지 않으면 401
        apiGet(null, AGENTS).expect(401);
        // 막힌 요청은 아무것도 바꾸지 않았다.
        JsonNode untouched = apiGet(admin, AGENTS + "/" + id).expect(200).json;
        assertThat(untouched.get("enabled").asBoolean()).isTrue();
        assertThat(untouched.get("questionTypes")).isEmpty();
    }

    // ---- 도우미 ----

    private static void assertCode(Result result, int status, String code) {
        result.expect(status);
        assertThat(result.json.get("code").asText()).isEqualTo(code);
    }

    /** 테스트가 만든 면접 종류를 기억해 두었다가 끝나면 지운다. */
    private long remember(JsonNode agent) {
        long id = agent.get("id").asLong();
        createdKinds.add(Long.valueOf(id));
        return id;
    }

    /** 면접 종류를 새로 만든다. code 는 경력만, liveEnabled 는 null 이면 보내지 않는다. */
    private long newKind(String track, String applicantType, String name, String code, Boolean liveEnabled) throws Exception {
        StringBuilder body = new StringBuilder("{\"track\":\"" + track + "\",\"applicantType\":\"" + applicantType + "\",\"name\":\"" + name + "\"");
        if (code != null) {
            body.append(",\"code\":\"").append(code).append("\"");
        }
        if (liveEnabled != null) {
            body.append(",\"liveEnabled\":").append(liveEnabled);
        }
        return remember(api(HttpMethod.POST, admin, AGENTS, body.append("}").toString()).expect(200).json);
    }

    /** 처음 넣은 열네 개 가운데 하나의 ID. */
    private long seededId(String track, String applicantType, String interviewType) throws Exception {
        for (JsonNode a : apiGet(admin, AGENTS).expect(200).json.get("items")) {
            if (track.equals(a.get("track").asText()) && applicantType.equals(a.get("applicantType").asText())
                    && interviewType.equals(a.get("interviewType").asText())) {
                return a.get("id").asLong();
            }
        }
        throw new AssertionError("처음 넣은 면접 종류가 없습니다: " + track + " " + applicantType + " " + interviewType);
    }

    /** 대상 조건 둘이 든 질문 유형 본문. 키는 테스트용으로 지어낸 것이다. */
    private static String questionType(String name, String conditionMode) {
        return "{\"name\":\"" + name + "\",\"description\":\"이동이 잦은 사람\",\"criteria\":\"이동을 결정한 기준을 확인한다.\","
                + (conditionMode == null ? "" : "\"conditionMode\":\"" + conditionMode + "\",")
                + "\"conditions\":[{\"source\":\"sample_career\",\"fields\":[\"start_on\",\"end_on\"],\"condition\":\"24개월 미만\"},"
                + "{\"source\":\"sample_career\",\"fields\":[\"company\"],\"condition\":\"2건 이상\"}],"
                + "\"examples\":\"최근에 옮길 때 무엇을 기준으로 결정했나요?\"}";
    }
}
