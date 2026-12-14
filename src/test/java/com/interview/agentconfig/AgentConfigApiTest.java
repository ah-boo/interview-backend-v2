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
import com.interview.agent.dto.AgentDtos;
import com.interview.agent.dto.FollowUpTestDtos;
import com.interview.agent.dto.RuleTestDtos;
import com.interview.support.ApiTestSupport;

/**
 * 에이전트 관리(API 명세의 "에이전트 관리" 절). 에이전트 = 면접 종류 하나.
 * 테스트들은 DB 를 함께 쓰므로 필요한 면접 종류는 테스트 안에서 새로 만들고, 끝나면 지운다(처음 넣은 열네 개는 건드리지 않는다).
 * 새 DB 구상(2026-12-05): ID 는 글자(AGT · QTP · RPI + 날짜 + 번호), 지우기는 지움 표시, 대상 조건은 글 한 덩이.
 */
class AgentConfigApiTest extends ApiTestSupport {

    private static final String AGENTS = "/api/v1/agents";
    /** 시드의 관리자(E1001) 이름. */
    private static final String ADMIN_NAME = "김서연";
    private static final String NO_AGENT = "AGT1999010100000001";
    private static final String NO_TYPE = "QTP1999010100000001";
    private static final String RULE = "「근무경력.기업명」이 두 곳 이상인 지원자";

    @Autowired
    private AgentRepository agentRepository;

    @Autowired
    private QuestionTypeRepository questionTypeRepository;
    @Autowired
    private QuestionPrepService questionPrepService;

    @Autowired
    private ReportItemRepository reportItemRepository;

    @Autowired
    private ReportSettingRepository reportSettingRepository;

    @Autowired
    private FakeAgentClient fakeAgent;

    private String admin;
    private final List<String> createdKinds = new ArrayList<String>();

    @BeforeEach
    void setUp() throws Exception {
        admin = login("E1001");
    }

    /** 테스트가 만든 면접 종류를 지운다(지움 표시). */
    @AfterEach
    void cleanUp() throws Exception {
        for (String id : createdKinds) {
            api(HttpMethod.DELETE, admin, AGENTS + "/" + id, null);
        }
        createdKinds.clear();
    }

    /** 유형은 표의 CHECK 가 아니라 코드 그룹 APPLICANT_TYPE 으로 관리한다: 코드를 더하면 그 구분의 면접 종류를 만들 수 있다. */
    @Test
    void applicantTypesComeFromTheCodeGroup() throws Exception {
        String codes = "/api/v1/code-groups/APPLICANT_TYPE/codes";
        JsonNode seeded = apiGet(admin, codes).expect(200).json.get("items");
        assertThat(seeded.get(0).get("code").asText()).isEqualTo("OPEN");
        assertThat(seeded.get(0).get("extras").get(0).asText()).isEqualTo("NEW_GRAD");
        assertThat(seeded.get(6).get("code").asText()).isEqualTo("CAREER_MASTER");
        assertThat(seeded.get(6).get("extras").get(0).asText()).isEqualTo("EXPERIENCED");
        // 구분(추가 내용 1)이 없는 유형은 더할 수 없다.
        assertCode(api(HttpMethod.POST, admin, "/api/v1/admin/code-groups/APPLICANT_TYPE/codes", "{\"code\":\"AGENT_TEST_BAD\",\"name\":\"에이전트검증 구분없음\"}"), 400, "CODE_EXTRA_INVALID");
        if (!hasCode(apiGet(admin, codes).expect(200).json.get("items"), "AGENT_TEST_TYPE")) {
            api(HttpMethod.POST, admin, "/api/v1/admin/code-groups/APPLICANT_TYPE/codes", "{\"code\":\"AGENT_TEST_TYPE\",\"name\":\"에이전트검증 유형\",\"extras\":[\"EXPERIENCED\"]}").expect(200);
        }
        // 구분이 코드의 추가 내용 1 과 다르면 400, 같으면 만들어진다.
        assertCode(api(HttpMethod.POST, admin, AGENTS, "{\"track\":\"NEW_GRAD\",\"applicantType\":\"AGENT_TEST_TYPE\",\"name\":\"코드유형 면접\"}"), 400,
                "VALIDATION");
        JsonNode added = api(HttpMethod.POST, admin, AGENTS,
                "{\"track\":\"EXPERIENCED\",\"applicantType\":\"AGENT_TEST_TYPE\",\"name\":\"코드유형 면접\",\"code\":\"CODE_TYPE\"}").expect(200).json;
        assertThat(added.get("applicantType").asText()).isEqualTo("AGENT_TEST_TYPE");
        // 그 유형의 하나뿐인 면접 종류는 화면에서 지울 수 없어 표에서 지움 표시한다.
        Agent agent = agentRepository.findById(added.get("id").asText()).get();
        agent.remove("SYSTEM", agent.getUpdatedAt());
        agentRepository.save(agent);
    }

    private static boolean hasCode(JsonNode items, String code) {
        for (JsonNode item : items) {
            if (code.equals(item.get("code").asText())) {
                return true;
            }
        }
        return false;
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
            boolean job = n % 2 == 1;
            assertThat(a.get("id").asText()).matches("AGT\\d{16}");
            assertThat(a.get("track").asText()).isEqualTo(experienced ? "EXPERIENCED" : "NEW_GRAD");
            assertThat(a.get("applicantType").asText()).isEqualTo(types[n / 2]);
            assertThat(a.get("interviewType").asText()).isEqualTo(job ? "JOB" : "PERSONALITY");
            assertThat(a.get("name").asText()).isEqualTo(job ? "직무 면접" : "인성 면접");
            assertThat(a.get("order").asInt()).isEqualTo(n % 2 + 1);
            assertThat(a.get("liveEnabled").asBoolean()).isEqualTo(experienced);
            assertThat(a.get("enabled").asBoolean()).isTrue();
            assertThat(a.get("everUsed").asBoolean()).isTrue();
            assertThat(a.get("questionTypes")).isEmpty(); // 질문 유형 견본은 넣지 않는다.
            assertThat(a.get("maxQuestions").asInt()).isEqualTo(5);
            assertThat(a.get("maxFollowUps").asInt()).isEqualTo(2);
            assertThat(a.get("followUpCount").asInt()).isEqualTo(2);
            // 경력은 리포트 항목이 넷(글로벌인재포털의 평가 항목. 2026-12-09), 신입은 셋.
            assertThat(a.get("reportItemCount").asInt()).isEqualTo(experienced ? 4 : 3);
            // 질문 묶음 · 면접 일정은 다른 테스트가 같은 DB 에 만든 것까지 센다(수는 AgentUsageTest 가 본다). 신입 면접 일정은 세지 않는다
            int applicants = a.get("use").get("applicants").asInt();
            int interviews = a.get("use").get("interviews").asInt();
            assertThat(applicants).isGreaterThanOrEqualTo(0);
            assertThat(interviews).isGreaterThanOrEqualTo(0);
            if (!experienced) {
                assertThat(interviews).isZero();
            }
            // local 견본(LocalSeedRunner)이 기업경력의 직무 면접에 13개, 인성 면접에 5개를 넣는다. 나머지는 0
            int bank = "CAREER".equals(types[n / 2]) ? (job ? 13 : 5) : 0;
            assertThat(a.get("use").get("bank").asInt()).isEqualTo(bank);
            assertThat(a.get("use").get("any").asBoolean()).isEqualTo(applicants + interviews + bank > 0);
            assertThat(a.get("last").asBoolean()).isFalse();
        }

        // 하나 읽기는 목록의 한 줄과 같은 모양이다.
        JsonNode first = seeded.get(0);
        assertThat(apiGet(admin, AGENTS + "/" + first.get("id").asText()).expect(200).json).isEqualTo(first);
        assertThat(apiGet(admin, AGENTS + "/" + NO_AGENT).expect(404).json.get("code").asText()).isEqualTo("AGENT_NOT_FOUND");

        // 서버가 처음 넣은 줄의 등록아이디 · 수정아이디는 SYSTEM 이다(비우지 않는다).
        Agent row = agentRepository.findById(first.get("id").asText()).get();
        assertThat(row.getCreatedBy()).isEqualTo("SYSTEM");
        assertThat(row.getUpdatedBy()).isEqualTo("SYSTEM");
        assertThat(row.getCreatedAt()).isNotNull();
        assertThat(row.isDeleted()).isFalse();
    }

    @Test
    void addsKindsAndChecksNameAndCode() throws Exception {
        // 신입: 코드는 시스템이 KIND_ + ID 의 날짜 · 번호 열여섯 자리로 붙인다. 처음에는 사용 여부 N.
        JsonNode added = api(HttpMethod.POST, admin, AGENTS, "{\"track\":\"NEW_GRAD\",\"applicantType\":\"INTERN\",\"name\":\"  추가검증 면접  \"}")
                .expect(200).json;
        String id = remember(added);
        assertThat(id).matches("AGT\\d{16}");
        assertThat(added.get("interviewType").asText()).isEqualTo("KIND_" + id.substring(3)).matches("KIND_[0-9]{16}");
        assertThat(added.get("name").asText()).isEqualTo("추가검증 면접");
        assertThat(added.get("track").asText()).isEqualTo("NEW_GRAD");
        assertThat(added.get("applicantType").asText()).isEqualTo("INTERN");
        assertThat(added.get("order").asInt()).isEqualTo(3);
        assertThat(added.get("enabled").asBoolean()).isFalse();
        assertThat(added.get("everUsed").asBoolean()).isFalse();
        assertThat(added.get("liveEnabled").asBoolean()).isFalse();
        assertThat(added.get("questionTypes")).isEmpty();
        assertThat(added.get("last").asBoolean()).isFalse();
        // 에이전트 줄은 만든 관리자의 사번, 기본값으로 채운 설정 줄은 SYSTEM.
        assertThat(agentRepository.findById(id).get().getCreatedBy()).isEqualTo("E1001");
        assertThat(reportSettingRepository.findById(id).get().getCreatedBy()).isEqualTo("SYSTEM");

        // 유형, 이름
        assertCode(api(HttpMethod.POST, admin, AGENTS, "{\"track\":\"NEW_GRAD\",\"applicantType\":\"CAREER\",\"name\":\"없는 유형\"}"), 400,
                "VALIDATION");
        assertCode(api(HttpMethod.POST, admin, AGENTS, "{\"track\":\"NEW_GRAD\",\"applicantType\":\"T_ONLY\",\"name\":\"없는 유형\"}"), 400,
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
                + "\"copyFrom\":{\"agentId\":\"" + executive.get("id").asText() + "\"}}").expect(400).json;
        assertThat(error.get("code").asText()).isEqualTo("COPY_TRACK_MISMATCH");
        assertThat(error.get("message").asText()).isEqualTo("신입과 경력은 참고하는 지원자 정보가 달라 서로 복사할 수 없습니다.");
        assertCode(api(HttpMethod.POST, admin, AGENTS, "{\"track\":\"NEW_GRAD\",\"applicantType\":\"INTERN\",\"name\":\"복사검증 면접\","
                + "\"copyFrom\":{\"agentId\":\"" + NO_AGENT + "\"}}"), 404, "AGENT_NOT_FOUND");
    }

    @Test
    void copyingMakesNewIdsForQuestionTypesAndSettings() throws Exception {
        String source = newKind("EXPERIENCED", "CAREER", "복사원본 면접", "T_SRC", true);
        String sourceTypeId = api(HttpMethod.POST, admin, AGENTS + "/" + source + "/question-types", questionType("잦은 이동", "ASK")).expect(200).json
                .get("id").asText();
        api(HttpMethod.PUT, admin, AGENTS + "/" + source + "/question-ban", "{\"ban\":\"사생활은 묻지 않는다.\"}").expect(200);
        api(HttpMethod.PUT, admin, AGENTS + "/" + source + "/question-setting", "{\"maxQuestions\":3,\"maxFollowUps\":1}").expect(200);
        api(HttpMethod.PUT, admin, AGENTS + "/" + source + "/follow-up",
                "{\"prompt\":\"역할을 확인한다.\",\"count\":3,\"usePersonaTone\":false,\"ban\":\"내부 수치는 묻지 않는다.\"}").expect(200);
        JsonNode sourceReport = api(HttpMethod.PUT, admin, AGENTS + "/" + source + "/report",
                "{\"items\":[{\"name\":\"전문성\",\"description\":\"깊이\"},{\"name\":\"판단\"}],"
                        + "\"include\":{\"good\":true,\"unknown\":true},\"prompt\":\"사실만 쓴다.\"}").expect(200).json;

        // parts 를 보내지 않으면 셋 다 복사한다. 면접 AI 사용 여부는 원본의 값.
        JsonNode copy = api(HttpMethod.POST, admin, AGENTS, "{\"track\":\"EXPERIENCED\",\"applicantType\":\"CAREER_PHD\",\"name\":\"복사본 면접\","
                + "\"code\":\"T_COPY\",\"copyFrom\":{\"agentId\":\"" + source + "\"}}").expect(200).json;
        String copyId = remember(copy);
        assertThat(copy.get("liveEnabled").asBoolean()).isTrue();
        assertThat(copy.get("enabled").asBoolean()).isFalse();
        assertThat(copy.get("questionTypes")).hasSize(1);
        assertThat(copy.get("questionTypes").get(0).get("name").asText()).isEqualTo("잦은 이동");
        assertThat(copy.get("questionTypes").get(0).get("id").asText()).isNotEqualTo(sourceTypeId);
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
        assertThat(copiedType.get("target").asText()).isEqualTo("RULE");
        assertThat(copiedType.get("rule").asText()).isEqualTo(RULE);
        assertThat(copiedType.get("unsure").asText()).isEqualTo("ASK");
        // 통째로 복사할 때는 마지막으로 테스트한 글도 옮긴다(같은 구분이라 지원자 정보가 같다).
        assertThat(copiedType.get("testedRule").asText()).isEqualTo(RULE);
        JsonNode followUp = apiGet(admin, AGENTS + "/" + copyId + "/follow-up").expect(200).json;
        assertThat(followUp.get("prompt").asText()).isEqualTo("역할을 확인한다.");
        assertThat(followUp.get("usePersonaTone").asBoolean()).isFalse();
        assertThat(followUp.get("ban").asText()).isEqualTo("내부 수치는 묻지 않는다.");
        assertThat(followUp.get("updatedBy").asText()).isEqualTo(ADMIN_NAME);
        JsonNode report = apiGet(admin, AGENTS + "/" + copyId + "/report").expect(200).json;
        assertThat(report.get("items")).hasSize(2);
        assertThat(report.get("items").get(0).get("description").asText()).isEqualTo("깊이");
        assertThat(report.get("items").get(1).get("description").asText()).isEmpty();
        // 리포트 항목도 새 ID 다.
        assertThat(report.get("items").get(0).get("id").asText()).matches("RPI\\d{16}")
                .isNotEqualTo(sourceReport.get("items").get(0).get("id").asText());
        assertThat(report.get("include").get("good").asBoolean()).isTrue();
        assertThat(report.get("include").get("bad").asBoolean()).isFalse();
        assertThat(report.get("include").get("unknown").asBoolean()).isTrue();
        assertThat(report.get("prompt").asText()).isEqualTo("사실만 쓴다.");

        // 복사본을 고쳐도 원본은 그대로다.
        api(HttpMethod.DELETE, admin, AGENTS + "/" + copyId + "/question-types/" + copiedType.get("id").asText(), null).expect(204);
        assertThat(apiGet(admin, AGENTS + "/" + source).expect(200).json.get("questionTypes")).hasSize(1);

        // 고른 것만 복사한다: 리포트만.
        String reportOnly = remember(api(HttpMethod.POST, admin, AGENTS, "{\"track\":\"EXPERIENCED\",\"applicantType\":\"CAREER_PHD\","
                + "\"name\":\"리포트만 복사\",\"code\":\"T_COPY2\",\"liveEnabled\":false,\"copyFrom\":{\"agentId\":\"" + source
                + "\",\"parts\":[\"REPORT\"]}}").expect(200).json);
        JsonNode partial = apiGet(admin, AGENTS + "/" + reportOnly).expect(200).json;
        assertThat(partial.get("liveEnabled").asBoolean()).isFalse();
        assertThat(partial.get("questionTypes")).isEmpty();
        assertThat(partial.get("maxQuestions").asInt()).isEqualTo(5);
        assertThat(partial.get("reportItemCount").asInt()).isEqualTo(2);
        assertThat(apiGet(admin, AGENTS + "/" + reportOnly + "/follow-up").expect(200).json.get("updatedAt").isNull()).isTrue();
        assertThat(apiGet(admin, AGENTS + "/" + reportOnly + "/report").expect(200).json.get("updatedAt").isNull()).isFalse();

        // 저장한 적 없는 면접 종류에서 복사하면 그 기본값이 복사된다(복사한 줄은 복사한 관리자가 저장한 것이다).
        String seededJob = seededId("EXPERIENCED", "CAREER", "JOB");
        String fromDefault = remember(api(HttpMethod.POST, admin, AGENTS, "{\"track\":\"EXPERIENCED\",\"applicantType\":\"PHD\","
                + "\"name\":\"기본값 복사\",\"code\":\"T_COPY3\",\"copyFrom\":{\"agentId\":\"" + seededJob + "\"}}").expect(200).json);
        JsonNode copiedReport = apiGet(admin, AGENTS + "/" + fromDefault + "/report").expect(200).json;
        assertThat(copiedReport.get("items")).hasSize(4);
        assertThat(copiedReport.get("items").get(0).get("name").asText()).isEqualTo("보유 역량 및 업무 경험 및 성과");
        assertThat(copiedReport.get("items").get(1).get("name").asText()).isEqualTo("보유기술/자격증/외국어");
        assertThat(copiedReport.get("updatedBy").asText()).isEqualTo(ADMIN_NAME);
        assertThat(apiGet(admin, AGENTS + "/" + fromDefault + "/follow-up").expect(200).json.get("ban").asText())
                .isEqualTo("전 직장의 영업 비밀에 해당하는 내용은 묻지 않는다.");
    }

    @Test
    void patchChangesOnlyWhatIsSent() throws Exception {
        String newGrad = newKind("NEW_GRAD", "SCHOLARSHIP", "고치기검증 면접", null, null);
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
        assertThat(renamed.get("interviewType").asText()).isEqualTo("KIND_" + newGrad.substring(3));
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
        String experienced = newKind("EXPERIENCED", "CAREER_MASTER", "코드검증 면접", "T_OLD", false);
        String expUrl = AGENTS + "/" + experienced;
        assertCode(api(HttpMethod.PATCH, admin, expUrl, "{\"code\":\"personality\"}"), 409, "AGENT_CODE_DUPLICATE");
        assertCode(api(HttpMethod.PATCH, admin, expUrl, "{\"code\":\"한글\"}"), 400, "VALIDATION");
        JsonNode recoded = api(HttpMethod.PATCH, admin, expUrl, "{\"code\":\"t_new\"}").expect(200).json;
        assertThat(recoded.get("interviewType").asText()).isEqualTo("T_NEW");
        assertThat(recoded.get("name").asText()).isEqualTo("코드검증 면접");
        // 고친 사람은 수정아이디에 남고 등록아이디는 그대로다.
        Agent row = agentRepository.findById(experienced).get();
        assertThat(row.getUpdatedBy()).isEqualTo("E1001");
        assertThat(row.getCreatedBy()).isEqualTo("E1001");

        assertCode(api(HttpMethod.PATCH, admin, AGENTS + "/" + NO_AGENT, "{\"enabled\":true}"), 404, "AGENT_NOT_FOUND");
    }

    @Test
    void deleteMarksTheKindWithItsSettingsButNotTheLastOne() throws Exception {
        String id = newKind("NEW_GRAD", "OPEN", "지우기검증 면접", null, null);
        String typeId = api(HttpMethod.POST, admin, AGENTS + "/" + id + "/question-types", questionType("지울 유형", null)).expect(200).json
                .get("id").asText();
        String itemId = api(HttpMethod.PUT, admin, AGENTS + "/" + id + "/report",
                "{\"items\":[{\"name\":\"항목\"}],\"include\":{\"good\":true},\"prompt\":\"지침\"}").expect(200).json.get("items").get(0).get("id")
                .asText();

        JsonNode ok = api(HttpMethod.DELETE, admin, AGENTS + "/" + id, null).expect(200).json;
        assertThat(ok.get("ok").asBoolean()).isTrue();
        assertCode(apiGet(admin, AGENTS + "/" + id), 404, "AGENT_NOT_FOUND");
        assertCode(apiGet(admin, AGENTS + "/" + id + "/question-types"), 404, "AGENT_NOT_FOUND");
        assertCode(api(HttpMethod.DELETE, admin, AGENTS + "/" + id, null), 404, "AGENT_NOT_FOUND");
        for (JsonNode a : apiGet(admin, AGENTS).expect(200).json.get("items")) {
            assertThat(a.get("id").asText()).isNotEqualTo(id);
        }
        // 줄은 남고 지움 표시만 한다. 지운 사람은 수정아이디에 남는다.
        Agent gone = agentRepository.findById(id).get();
        assertThat(gone.isDeleted()).isTrue();
        assertThat(gone.getUpdatedBy()).isEqualTo("E1001");
        assertThat(questionTypeRepository.findById(typeId).get().isDeleted()).isTrue();
        assertThat(reportItemRepository.findById(itemId).get().isDeleted()).isTrue();
        assertThat(reportSettingRepository.findById(id).get().isDeleted()).isTrue();
        // 지운 면접 종류의 이름은 다시 쓸 수 있다.
        remember(api(HttpMethod.POST, admin, AGENTS, "{\"track\":\"NEW_GRAD\",\"applicantType\":\"OPEN\",\"name\":\"지우기검증 면접\"}")
                .expect(200).json);

        // 유형의 마지막 면접 종류는 지울 수 없다. 유형은 정해진 일곱 가지라, 처음 넣은 하나를 잠깐 지움 표시해 두고 확인한 뒤 되돌린다.
        String kept = seededId("EXPERIENCED", "CAREER_MASTER", "PERSONALITY");
        Agent hidden = agentRepository.findById(seededId("EXPERIENCED", "CAREER_MASTER", "JOB")).get();
        hidden.setDeleted(Boolean.TRUE);
        agentRepository.saveAndFlush(hidden);
        try {
            assertThat(apiGet(admin, AGENTS + "/" + kept).expect(200).json.get("last").asBoolean()).isTrue();
            JsonNode error = api(HttpMethod.DELETE, admin, AGENTS + "/" + kept, null).expect(409).json;
            assertThat(error.get("code").asText()).isEqualTo("AGENT_LAST");
            assertThat(error.get("message").asText()).isEqualTo("유형마다 면접 종류가 하나는 있어야 합니다.");

            // 하나 더 있으면 지울 수 있다.
            String second = newKind("EXPERIENCED", "CAREER_MASTER", "둘째 면접", "T_SECOND", false);
            assertThat(apiGet(admin, AGENTS + "/" + kept).expect(200).json.get("last").asBoolean()).isFalse();
            api(HttpMethod.DELETE, admin, AGENTS + "/" + second, null).expect(200);
            assertThat(apiGet(admin, AGENTS + "/" + kept).expect(200).json.get("last").asBoolean()).isTrue();
        } finally {
            hidden.setDeleted(Boolean.FALSE);
            agentRepository.saveAndFlush(hidden);
        }
        assertThat(apiGet(admin, AGENTS + "/" + kept).expect(200).json.get("last").asBoolean()).isFalse();
    }

    @Test
    void questionTypesAreAddedEditedOrderedAndRemoved() throws Exception {
        String id = newKind("NEW_GRAD", "OPEN", "질문유형검증 면접", null, null);
        String url = AGENTS + "/" + id + "/question-types";

        // 처음: 질문 유형 없음, 처음 값 5 · 2, 범위. 기본 페르소나는 여기서 정하지 않는다(2026-12-05).
        JsonNode empty = apiGet(admin, url).expect(200).json;
        assertThat(empty.get("ban").asText()).isEmpty();
        assertThat(empty.get("banAt").isNull()).isTrue();
        assertThat(empty.get("banBy").isNull()).isTrue();
        assertThat(empty.get("items")).isEmpty();
        assertThat(empty.get("setting").get("maxQuestions").asInt()).isEqualTo(5);
        assertThat(empty.get("setting").get("maxFollowUps").asInt()).isEqualTo(2);
        assertThat(empty.get("setting").has("personaId")).isFalse();
        assertThat(empty.get("setting").has("personaOff")).isFalse();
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
        JsonNode noRule = api(HttpMethod.POST, admin, url, "{\"name\":\"조건 없음\",\"description\":\"설명\",\"criteria\":\"기준\",\"target\":\"RULE\","
                + "\"rule\":\"  \"}").expect(400).json;
        assertThat(noRule.get("code").asText()).isEqualTo("VALIDATION");
        assertThat(noRule.get("message").asText()).isEqualTo("대상 조건을 적어 주세요.");
        // target 을 보내지 않으면 RULE 로 본다.
        assertCode(api(HttpMethod.POST, admin, url, "{\"name\":\"조건 없음\",\"description\":\"설명\",\"criteria\":\"기준\"}"), 400, "VALIDATION");

        // 추가: 맨 아래에 들어간다. unsure 를 보내지 않으면 SKIP, enabled 를 보내지 않으면 켠다.
        JsonNode first = api(HttpMethod.POST, admin, url, questionType("  첫째 유형 ", null)).expect(200).json;
        assertThat(first.get("id").asText()).matches("QTP\\d{16}");
        assertThat(first.get("name").asText()).isEqualTo("첫째 유형");
        assertThat(first.get("description").asText()).isEqualTo("이동이 잦은 사람");
        assertThat(first.get("target").asText()).isEqualTo("RULE");
        assertThat(first.get("rule").asText()).isEqualTo(RULE);
        assertThat(first.get("unsure").asText()).isEqualTo("SKIP");
        assertThat(first.get("testedRule").asText()).isEqualTo(RULE);
        assertThat(first.get("enabled").asBoolean()).isTrue();
        assertThat(first.get("examples").asText()).isEqualTo("최근에 옮길 때 무엇을 기준으로 결정했나요?");
        assertThat(first.get("fallback").asText()).isEmpty();
        assertThat(first.get("ban").asText()).isEmpty();
        assertThat(first.get("updatedBy").asText()).isEqualTo(ADMIN_NAME);
        assertThat(first.get("updatedAt").asText()).isNotEmpty();
        assertThat(first.has("conditions")).isFalse();
        assertThat(first.has("conditionMode")).isFalse();
        // 모든 지원자: 대상 조건 글과 테스트한 글은 비운다.
        JsonNode second = api(HttpMethod.POST, admin, url, "{\"name\":\"둘째 유형\",\"description\":\"설명\",\"criteria\":\"기준\","
                + "\"target\":\"ALL\",\"rule\":\"남은 글\",\"testedRule\":\"남은 글\",\"unsure\":\"ASK\",\"enabled\":false,\"ban\":\"묻지 않을 것\"}")
                .expect(200).json;
        assertThat(second.get("target").asText()).isEqualTo("ALL");
        assertThat(second.get("rule").asText()).isEmpty();
        assertThat(second.get("testedRule").asText()).isEmpty();
        assertThat(second.get("unsure").asText()).isEqualTo("ASK");
        assertThat(second.get("enabled").asBoolean()).isFalse();
        assertThat(second.get("ban").asText()).isEqualTo("묻지 않을 것");
        String firstId = first.get("id").asText();
        String secondId = second.get("id").asText();

        // 같은 면접 종류 안에서 이름이 겹치면 안 된다. 다른 면접 종류에서는 같은 이름을 쓸 수 있다.
        JsonNode duplicate = api(HttpMethod.POST, admin, url, questionType("첫째 유형", null)).expect(409).json;
        assertThat(duplicate.get("code").asText()).isEqualTo("QUESTION_TYPE_EXISTS");
        String other = newKind("NEW_GRAD", "INTERN", "질문유형검증 면접", null, null);
        String otherTypeId = api(HttpMethod.POST, admin, AGENTS + "/" + other + "/question-types", questionType("첫째 유형", null)).expect(200).json
                .get("id").asText();

        // 수정: 보낸 값으로 통째로 바뀐다. 자기 이름은 그대로 보내도 된다. 조건 글을 고치고 테스트하지 않았으면 testedRule 은 예전 글이다.
        JsonNode edited = api(HttpMethod.PUT, admin, url + "/" + firstId, "{\"name\":\"첫째 유형\",\"description\":\"고친 설명\",\"criteria\":\"고친 기준\","
                + "\"target\":\"RULE\",\"rule\":\"「수상경력.수상명」이 한 건 이상\",\"testedRule\":\"" + RULE + "\",\"fallback\":\"대신 묻는 질문\"}")
                .expect(200).json;
        assertThat(edited.get("id").asText()).isEqualTo(firstId);
        assertThat(edited.get("description").asText()).isEqualTo("고친 설명");
        assertThat(edited.get("examples").asText()).isEmpty();
        assertThat(edited.get("fallback").asText()).isEqualTo("대신 묻는 질문");
        assertThat(edited.get("rule").asText()).isEqualTo("「수상경력.수상명」이 한 건 이상");
        assertThat(edited.get("testedRule").asText()).isEqualTo(RULE);
        assertCode(api(HttpMethod.PUT, admin, url + "/" + firstId, questionType("둘째 유형", null)), 409, "QUESTION_TYPE_EXISTS");
        assertCode(api(HttpMethod.PUT, admin, url + "/" + firstId, "{\"name\":\"첫째 유형\"}"), 400, "VALIDATION");
        assertCode(api(HttpMethod.PUT, admin, url + "/" + NO_TYPE, questionType("없는 유형", null)), 404, "QUESTION_TYPE_NOT_FOUND");
        // 다른 면접 종류의 질문 유형은 이 면접 종류의 것이 아니다.
        assertCode(api(HttpMethod.PUT, admin, url + "/" + otherTypeId, questionType("남의 유형", null)), 404, "QUESTION_TYPE_NOT_FOUND");
        assertCode(api(HttpMethod.DELETE, admin, url + "/" + otherTypeId, null), 404, "QUESTION_TYPE_NOT_FOUND");

        // 순서: 전체를 새 순서로 보내야 한다. 응답은 질문 준비 전체.
        JsonNode badOrder = api(HttpMethod.POST, admin, url + "/order", "{\"ids\":[\"" + firstId + "\"]}").expect(400).json;
        assertThat(badOrder.get("code").asText()).isEqualTo("VALIDATION");
        assertThat(badOrder.get("message").asText()).isEqualTo("질문 유형 순서를 다시 확인해 주세요.");
        assertCode(api(HttpMethod.POST, admin, url + "/order", "{\"ids\":[\"" + firstId + "\",\"" + otherTypeId + "\"]}"), 400, "VALIDATION");
        assertCode(api(HttpMethod.POST, admin, url + "/order", "{\"ids\":[\"" + firstId + "\",\"" + firstId + "\"]}"), 400, "VALIDATION");
        JsonNode ordered = api(HttpMethod.POST, admin, url + "/order", "{\"ids\":[\"" + secondId + "\",\"" + firstId + "\"]}").expect(200).json;
        assertThat(ordered.get("items").get(0).get("id").asText()).isEqualTo(secondId);
        assertThat(ordered.get("items").get(1).get("id").asText()).isEqualTo(firstId);
        assertThat(ordered.has("setting")).isTrue();
        assertThat(ordered.has("limits")).isTrue();
        JsonNode agent = apiGet(admin, AGENTS + "/" + id).expect(200).json;
        assertThat(agent.get("questionTypes")).hasSize(2);
        assertThat(agent.get("questionTypes").get(0).get("name").asText()).isEqualTo("둘째 유형");
        assertThat(agent.get("questionTypes").get(0).get("enabled").asBoolean()).isFalse();
        assertThat(agent.get("questionTypes").get(1).get("id").asText()).isEqualTo(firstId);

        // 새로 더하면 바뀐 순서의 맨 아래에 들어간다.
        String thirdId = api(HttpMethod.POST, admin, url, questionType("셋째 유형", "ASK")).expect(200).json.get("id").asText();
        JsonNode three = apiGet(admin, url).expect(200).json.get("items");
        assertThat(three.get(2).get("id").asText()).isEqualTo(thirdId);

        // 지우기는 204. 줄은 남고 지움 표시만 하며, 남은 것의 우선순위를 1부터 다시 매긴다.
        Result deleted = api(HttpMethod.DELETE, admin, url + "/" + secondId, null).expect(204);
        assertThat(deleted.text).isEmpty();
        JsonNode left = apiGet(admin, url).expect(200).json.get("items");
        assertThat(left).hasSize(2);
        assertThat(left.get(0).get("id").asText()).isEqualTo(firstId);
        assertCode(api(HttpMethod.DELETE, admin, url + "/" + secondId, null), 404, "QUESTION_TYPE_NOT_FOUND");
        assertThat(questionTypeRepository.findById(secondId).get().isDeleted()).isTrue();
        assertThat(questionTypeRepository.findById(firstId).get().getSortOrder()).isEqualTo(1);
        assertThat(questionTypeRepository.findById(thirdId).get().getSortOrder()).isEqualTo(2);
        // 지운 유형의 이름은 다시 쓸 수 있다.
        api(HttpMethod.POST, admin, url, questionType("둘째 유형", null)).expect(200);
    }

    /** 2026-12-14(참고 목업 v4 · v9, 12/14 DB 설계 agent.md): 확인하려는 것 · 순위 묶음 · 묶음 이름 · 모자랄 때만. */
    @Test
    void questionTypesHaveRankGroupsPurposeAndFillOnly() throws Exception {
        String id = newKind("NEW_GRAD", "OPEN", "순위묶음 면접", null, null);
        String url = AGENTS + "/" + id + "/question-types";
        String a = api(HttpMethod.POST, admin, url, withExtra(questionType("가 유형", null), "\"purpose\":\"개인 역할, 협업\"")).expect(200).json.get("id").asText();
        JsonNode bNode = api(HttpMethod.POST, admin, url, withExtra(questionType("나 유형", null), "\"onlyFill\":true")).expect(200).json;
        String b = bNode.get("id").asText();
        String c = api(HttpMethod.POST, admin, url, questionType("다 유형", null)).expect(200).json.get("id").asText();
        // 새 질문 유형은 맨 아래 새 순위
        assertThat(bNode.get("rank").asInt()).isEqualTo(2);
        assertThat(bNode.get("onlyFill").asBoolean()).isTrue();
        assertThat(apiGet(admin, url).expect(200).json.get("items").get(0).get("purpose").asText()).isEqualTo("개인 역할, 협업");

        // 순위 묶음: 나 · 다 를 같은 2순위로 묶는다. 순위가 줄거나 둘 이상 뛰면 400
        assertCode(api(HttpMethod.POST, admin, url + "/order", order(new String[] { a, b, c }, 1, 3, 3)), 400, "VALIDATION");
        assertCode(api(HttpMethod.POST, admin, url + "/order", order(new String[] { a, b, c }, 2, 2, 2)), 400, "VALIDATION");
        JsonNode grouped = api(HttpMethod.POST, admin, url + "/order", order(new String[] { a, b, c }, 1, 2, 2)).expect(200).json.get("items");
        assertThat(grouped.get(1).get("rank").asInt()).isEqualTo(2);
        assertThat(grouped.get(2).get("rank").asInt()).isEqualTo(2);

        // 묶음 이름을 한 줄에 적으면 같은 순위의 줄도 같은 이름이 된다
        api(HttpMethod.PUT, admin, url + "/" + c, withExtra(questionType("다 유형", null), "\"group\":\"경험 심층형\"")).expect(200);
        JsonNode named = apiGet(admin, url).expect(200).json.get("items");
        assertThat(named.get(1).get("group").asText()).isEqualTo("경험 심층형");
        assertThat(named.get(2).get("group").asText()).isEqualTo("경험 심층형");
        assertThat(named.get(0).get("group").asText()).isEmpty();
        assertCode(api(HttpMethod.PUT, admin, url + "/" + c, withExtra(questionType("다 유형", null), "\"group\":\"" + repeat("가", 51) + "\"")), 400,
                "TEXT_TOO_LONG");

        // 지우면 순서 · 순위를 빈틈없이 다시 매긴다(가를 지우면 나 · 다 가 1순위 묶음)
        api(HttpMethod.DELETE, admin, url + "/" + a, null).expect(204);
        JsonNode left = apiGet(admin, url).expect(200).json.get("items");
        assertThat(left.get(0).get("rank").asInt()).isEqualTo(1);
        assertThat(left.get(1).get("rank").asInt()).isEqualTo(1);
        assertThat(questionTypeRepository.findById(c).get().getSortOrder()).isEqualTo(2);

        // 사전 리포트 요청(4.1)의 questionSetting 에 실린다
        AgentDtos.QuestionSettingPart part = questionPrepService.findFor(Track.NEW_GRAD, "OPEN", apiGet(admin, AGENTS + "/" + id).json.get("interviewType").asText());
        assertThat(part.getTypes().get(0).getRank()).isEqualTo(1);
        assertThat(part.getTypes().get(0).getOnlyFill()).isTrue();
        assertThat(part.getTypes().get(1).getGroup()).isEqualTo("경험 심층형");
    }

    private static String withExtra(String json, String extra) {
        return "{" + extra + "," + json.substring(1);
    }

    private static String order(String[] ids, int... ranks) {
        StringBuilder sb = new StringBuilder("{\"ids\":[");
        for (int i = 0; i < ids.length; i++) {
            sb.append(i == 0 ? "" : ",").append('"').append(ids[i]).append('"');
        }
        sb.append("],\"ranks\":{");
        for (int i = 0; i < ids.length; i++) {
            sb.append(i == 0 ? "" : ",").append('"').append(ids[i]).append("\":").append(ranks[i]);
        }
        return sb.append("}}").toString();
    }

    private static String repeat(String s, int n) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < n; i++) {
            sb.append(s);
        }
        return sb.toString();
    }

    @Test
    void questionTypesAreImportedFromOtherKindsOfTheSameTrack() throws Exception {
        String from = newKind("EXPERIENCED", "CAREER", "가져오기원본 면접", "T_IMP_SRC", false);
        String to = newKind("EXPERIENCED", "CAREER_PHD", "가져오기대상 면접", "T_IMP_DST", false);
        String newGrad = newKind("NEW_GRAD", "OPEN", "가져오기신입 면접", null, null);
        String a = api(HttpMethod.POST, admin, AGENTS + "/" + from + "/question-types", questionType("잦은 이동", "ASK")).expect(200).json.get("id")
                .asText();
        String b = api(HttpMethod.POST, admin, AGENTS + "/" + from + "/question-types",
                "{\"name\":\"공통 질문\",\"description\":\"모두에게\",\"criteria\":\"기준\",\"target\":\"ALL\"}").expect(200).json.get("id").asText();
        String ng = api(HttpMethod.POST, admin, AGENTS + "/" + newGrad + "/question-types", questionType("신입 유형", null)).expect(200).json
                .get("id").asText();
        String url = AGENTS + "/" + to + "/question-types";
        api(HttpMethod.POST, admin, url, questionType("잦은 이동", null)).expect(200);

        // 가져올 수 있는 것: 같은 구분의 다른 면접 종류에 있는 질문 유형. 자기 것과 다른 구분의 것은 없다.
        JsonNode groups = apiGet(admin, url + "/importable").expect(200).json.get("groups");
        JsonNode group = null;
        for (JsonNode g : groups) {
            assertThat(g.get("agentId").asText()).isNotEqualTo(to).isNotEqualTo(newGrad);
            if (from.equals(g.get("agentId").asText())) {
                group = g;
            }
        }
        assertThat(group).as("원본 면접 종류의 묶음").isNotNull();
        assertThat(group.get("label").asText()).isEqualTo("기업경력 · 가져오기원본 면접");
        assertThat(group.get("items")).hasSize(2);
        assertThat(group.get("items").get(0).get("id").asText()).isEqualTo(a);
        assertThat(group.get("items").get(0).get("target").asText()).isEqualTo("RULE");
        assertThat(group.get("items").get(0).get("rule").asText()).isEqualTo(RULE);
        assertThat(group.get("items").get(1).get("target").asText()).isEqualTo("ALL");

        // 검사
        assertCode(api(HttpMethod.POST, admin, url + "/import", "{\"items\":[]}"), 400, "VALIDATION");
        assertCode(api(HttpMethod.POST, admin, url + "/import", "{\"items\":[{\"agentId\":\"" + from + "\",\"id\":\"" + NO_TYPE + "\"}]}"), 404,
                "QUESTION_TYPE_NOT_FOUND");
        // 다른 구분의 것, 면접 종류와 맞지 않는 것은 가져올 수 없다.
        assertCode(api(HttpMethod.POST, admin, url + "/import", "{\"items\":[{\"agentId\":\"" + newGrad + "\",\"id\":\"" + ng + "\"}]}"), 404,
                "QUESTION_TYPE_NOT_FOUND");
        assertCode(api(HttpMethod.POST, admin, url + "/import", "{\"items\":[{\"agentId\":\"" + to + "\",\"id\":\"" + a + "\"}]}"), 404,
                "QUESTION_TYPE_NOT_FOUND");

        // 가져오기: 새 ID 로 맨 아래에. 같은 이름이면 " (가져옴)", 또 있으면 " (가져옴 2)". 테스트한 글은 비운다.
        String picks = "{\"items\":[{\"agentId\":\"" + from + "\",\"id\":\"" + a + "\"},{\"agentId\":\"" + from + "\",\"id\":\"" + b + "\"}]}";
        JsonNode imported = api(HttpMethod.POST, admin, url + "/import", picks).expect(200).json;
        assertThat(imported.get("added").asInt()).isEqualTo(2);
        assertThat(imported.has("setting")).isTrue();
        JsonNode items = imported.get("items");
        assertThat(items).hasSize(3);
        assertThat(items.get(1).get("name").asText()).isEqualTo("잦은 이동 (가져옴)");
        assertThat(items.get(1).get("id").asText()).isNotEqualTo(a);
        assertThat(items.get(1).get("unsure").asText()).isEqualTo("ASK");
        assertThat(items.get(1).get("rule").asText()).isEqualTo(RULE);
        assertThat(items.get(1).get("testedRule").asText()).isEmpty();
        assertThat(items.get(1).get("updatedBy").asText()).isEqualTo(ADMIN_NAME);
        assertThat(items.get(2).get("name").asText()).isEqualTo("공통 질문");
        JsonNode again = api(HttpMethod.POST, admin, url + "/import", picks).expect(200).json.get("items");
        assertThat(again).hasSize(5);
        assertThat(again.get(3).get("name").asText()).isEqualTo("잦은 이동 (가져옴 2)");
        assertThat(again.get(4).get("name").asText()).isEqualTo("공통 질문 (가져옴)");
        // 원본은 그대로다.
        assertThat(apiGet(admin, AGENTS + "/" + from + "/question-types").expect(200).json.get("items")).hasSize(2);
    }

    @Test
    void applicantSourcesAndRuleTest() throws Exception {
        // 대상 조건에서 고를 수 있는 지원자 정보: 구분마다 다르다. 블라인드 항목은 없다.
        String newGrad = seededId("NEW_GRAD", "OPEN", "PERSONALITY");
        JsonNode sources = apiGet(admin, AGENTS + "/" + newGrad + "/applicant-sources").expect(200).json.get("items");
        assertThat(sources.size()).isGreaterThan(3);
        List<String> names = new ArrayList<String>();
        for (JsonNode s : sources) {
            assertThat(s.get("key").asText()).isNotEmpty();
            assertThat(s.get("rows").asText()).isIn("one", "many", "calc");
            assertThat(s.get("fields").size()).isGreaterThan(0);
            names.add(s.get("name").asText());
            for (JsonNode f : s.get("fields")) {
                assertThat(f.get("type").asText()).isIn("date", "num", "code", "text", "calc");
                assertThat(f.get("name").asText()).doesNotContain("성별", "생년월일", "주소", "가족");
            }
        }
        assertThat(names).contains("경력사항");
        List<String> expNames = new ArrayList<String>();
        for (JsonNode s : apiGet(admin, AGENTS + "/" + seededId("EXPERIENCED", "CAREER", "JOB") + "/applicant-sources").expect(200).json
                .get("items")) {
            expNames.add(s.get("name").asText());
        }
        assertThat(expNames).contains("근무경력", "연구경력").doesNotContain("경력사항");

        // 대상 조건 테스트: 경력 지원자를 가져온 뒤, 지원자가 있는 유형에서 해 본다.
        api(HttpMethod.POST, admin, "/api/v1/experienced/applicant-sync", null).expect(200);
        String url = null;
        for (String type : new String[] { "CAREER", "PHD", "CAREER_PHD", "CAREER_MASTER" }) {
            String candidate = AGENTS + "/" + seededId("EXPERIENCED", type, "JOB") + "/question-types/test";
            if (api(HttpMethod.POST, admin, candidate, "{\"rule\":\"" + RULE + "\"}").status == 200) {
                url = candidate;
                break;
            }
        }
        assertThat(url).as("경력 지원자가 있는 유형").isNotNull();
        JsonNode blank = api(HttpMethod.POST, admin, url, "{\"rule\":\"  \"}").expect(400).json;
        assertThat(blank.get("message").asText()).isEqualTo("대상 조건을 적어 주세요.");
        assertCode(api(HttpMethod.POST, admin, url, "{\"rule\":\"" + RULE + "\",\"extra\":[\"없는번호ZZ\"]}"), 404, "APPLICANT_NOT_FOUND");

        fakeAgent.clearRecorded();
        String marker = "「근무경력.기업명」에 표식XQ 가 있는 지원자";
        JsonNode tested = api(HttpMethod.POST, admin, url, "{\"rule\":\"" + marker + "\",\"seed\":0}").expect(200).json;
        assertThat(tested.get("testedRule").asText()).isEqualTo(marker);
        assertThat(tested.get("total").asInt()).isGreaterThan(0);
        assertThat(tested.get("rows").size()).isBetween(1, 6);
        for (JsonNode row : tested.get("rows")) {
            assertThat(row.get("id").asText()).isNotEmpty();
            assertThat(row.get("result").asText()).isIn("HIT", "MISS", "UNKNOWN");
            assertThat(row.get("reason").asText()).isNotEmpty();
        }
        // 번호를 적으면 그 사람이 맨 앞에 온다.
        String lastId = tested.get("rows").get(tested.get("rows").size() - 1).get("id").asText();
        JsonNode withExtra = api(HttpMethod.POST, admin, url, "{\"rule\":\"" + marker + "\",\"extra\":[\"" + lastId + "\"]}").expect(200).json;
        assertThat(withExtra.get("rows").get(0).get("id").asText()).isEqualTo(lastId);

        // Agent 로는 조건 글 · 구분 · 글에 든 항목의 값만 간다. 이름과 지원자 번호는 가지 않는다(키는 1, 2, 3 …).
        RuleTestDtos.Request sent = null;
        for (Object request : fakeAgent.getRecorded()) {
            if (request instanceof RuleTestDtos.Request && marker.equals(((RuleTestDtos.Request) request).getRule())) {
                sent = (RuleTestDtos.Request) request;
                break;
            }
        }
        assertThat(sent).as("Fake Agent 가 받은 대상 조건 테스트 요청").isNotNull();
        assertThat(sent.getTrack()).isEqualTo(Track.EXPERIENCED);
        String sentText = objectMapper.writeValueAsString(sent);
        int n = 0;
        for (RuleTestDtos.Applicant applicant : sent.getApplicants()) {
            assertThat(applicant.getKey()).isEqualTo(String.valueOf(++n));
            for (RuleTestDtos.Value value : applicant.getData()) {
                assertThat(value.getSource()).isEqualTo("근무경력");
                assertThat(value.getField()).isEqualTo("기업명");
            }
        }
        for (JsonNode row : tested.get("rows")) {
            assertThat(sentText).doesNotContain(row.get("id").asText());
            if (!row.get("name").asText().isEmpty()) {
                assertThat(sentText).doesNotContain(row.get("name").asText());
            }
        }
        // 테스트는 저장하지 않는다.
        assertThat(apiGet(admin, url.replace("/test", "")).expect(200).json.get("items")).isEmpty();
    }

    @Test
    void questionSettingAndBanAreSaved() throws Exception {
        String id = newKind("EXPERIENCED", "PHD", "설정검증 면접", "T_SET", false);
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

        // 저장: 응답은 질문 준비 전체. 예전 화면이 보내던 personaId 는 받지 않고 넘어간다.
        JsonNode saved = api(HttpMethod.PUT, admin, url, "{\"maxQuestions\":10,\"maxFollowUps\":0,\"personaId\":null}").expect(200).json;
        assertThat(saved.get("setting").get("maxQuestions").asInt()).isEqualTo(10);
        assertThat(saved.get("setting").get("maxFollowUps").asInt()).isZero();
        assertThat(saved.get("setting").has("personaId")).isFalse();
        assertThat(saved.get("setting").get("savedBy").asText()).isEqualTo(ADMIN_NAME);
        assertThat(saved.get("setting").get("savedAt").asText()).isNotEmpty();
        assertThat(saved.has("items")).isTrue();
        // 2026-12-14: 생성 설정과 공통 금지 질문의 마지막 저장은 줄 하나의 값이다(따로 남기던 칸을 없앴다)
        assertThat(saved.get("banAt").asText()).isEqualTo(saved.get("setting").get("savedAt").asText());
        JsonNode agent = apiGet(admin, AGENTS + "/" + id).expect(200).json;
        assertThat(agent.get("maxQuestions").asInt()).isEqualTo(10);
        assertThat(agent.get("maxFollowUps").asInt()).isZero();
        // 막힌 저장은 값을 바꾸지 않는다.
        assertCode(api(HttpMethod.PUT, admin, url, "{\"maxQuestions\":99,\"maxFollowUps\":2}"), 400, "VALIDATION");
        assertThat(apiGet(admin, AGENTS + "/" + id).expect(200).json.get("maxQuestions").asInt()).isEqualTo(10);
        api(HttpMethod.PUT, admin, url, "{\"maxQuestions\":4,\"maxFollowUps\":3}").expect(200);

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

        // 저장한 적 없는 면접 종류는 마지막 저장이 없다. 금지 질문만 저장해도 생성 설정 탭 전체의 마지막 저장이 된다(2026-12-14 한 탭 저장)
        String banOnly = newKind("EXPERIENCED", "PHD", "금지질문만 면접", "T_BAN", false);
        JsonNode fresh = apiGet(admin, AGENTS + "/" + banOnly + "/question-types").expect(200).json;
        assertThat(fresh.get("setting").get("savedAt").isNull()).isTrue();
        assertThat(fresh.get("banBy").isNull()).isTrue();
        JsonNode banOnlyPrep = api(HttpMethod.PUT, admin, AGENTS + "/" + banOnly + "/question-ban", "{\"ban\":\"금지\"}").expect(200).json;
        assertThat(banOnlyPrep.get("setting").get("maxQuestions").asInt()).isEqualTo(5);
        assertThat(banOnlyPrep.get("setting").get("savedBy").asText()).isEqualTo(ADMIN_NAME);
    }

    @Test
    void followUpSettingHasDefaultsUntilSaved() throws Exception {
        String experienced = newKind("EXPERIENCED", "CAREER", "추천검증 면접", "T_FU", true);
        String newGrad = newKind("NEW_GRAD", "OPEN", "추천검증 면접", null, null);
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
        String id = newKind("EXPERIENCED", "CAREER", "리포트검증 면접", "T_RPT", true);
        String url = AGENTS + "/" + id + "/report";

        // 저장한 적이 없으면 구분과 면접 종류에 맞는 기본값(경력의 직무 면접이 아닌 것). 항목마다 ID 가 있다.
        JsonNode initial = apiGet(admin, url).expect(200).json;
        assertThat(initial.get("items")).hasSize(4);
        assertThat(initial.get("items").get(1).get("name").asText()).isEqualTo("성격/문화적 적합성/열정/소통");
        assertThat(initial.get("items").get(1).get("id").asText()).matches("RPI\\d{16}");
        assertThat(initial.get("include").get("good").asBoolean()).isTrue();
        assertThat(initial.get("include").get("bad").asBoolean()).isTrue();
        assertThat(initial.get("include").get("quote").asBoolean()).isTrue();
        assertThat(initial.get("include").get("unknown").asBoolean()).isFalse();
        assertThat(initial.get("prompt").asText()).startsWith("점수나 등급은 매기지 않는다.");
        assertThat(initial.get("updatedAt").isNull()).isTrue();
        assertThat(initial.get("updatedBy").isNull()).isTrue();
        // 기본값의 항목에는 ID 가 없다(저장하면 새 줄이 된다).
        JsonNode defaults = apiGet(admin, url + "/default").expect(200).json;
        assertThat(defaults.get("items")).hasSize(4);
        for (int i = 0; i < 4; i++) {
            assertThat(defaults.get("items").get(i).has("id")).isFalse();
            assertThat(defaults.get("items").get(i).get("name")).isEqualTo(initial.get("items").get(i).get("name"));
            assertThat(defaults.get("items").get(i).get("description")).isEqualTo(initial.get("items").get(i).get("description"));
        }
        assertThat(defaults.has("updatedAt")).isFalse();
        // 처음 넣은 면접 종류: 신입의 직무 면접, 경력의 직무 면접, 신입의 인성 면접
        JsonNode job = apiGet(admin, AGENTS + "/" + seededId("NEW_GRAD", "OPEN", "JOB") + "/report/default").expect(200).json;
        assertThat(job.get("items").get(0).get("name").asText()).isEqualTo("직무 역량");
        assertThat(job.get("items").get(0).get("description").asText()).isEqualTo("직무 지식과 경험을 구체적 사례로 설명하는가");
        JsonNode expJob = apiGet(admin, AGENTS + "/" + seededId("EXPERIENCED", "CAREER", "JOB") + "/report").expect(200).json;
        assertThat(expJob.get("items")).hasSize(4);
        assertThat(expJob.get("items").get(0).get("name").asText()).isEqualTo("보유 역량 및 업무 경험 및 성과");
        assertThat(expJob.get("items").get(3).get("name").asText()).isEqualTo("종합의견");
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

        // 저장: id 를 보낸 항목은 그 줄을 고치고(ID 가 그대로), id 가 없으면 새 줄, 보내지 않은 줄은 지움 표시.
        String keepId = initial.get("items").get(0).get("id").asText();
        String dropId = initial.get("items").get(2).get("id").asText();
        JsonNode saved = api(HttpMethod.PUT, admin, url, "{\"items\":[{\"name\":\" 전문성 \",\"description\":\" 깊이가 있는가 \"},"
                + "{\"id\":\"" + keepId + "\",\"name\":\"판단\"},{\"id\":\"" + initial.get("items").get(1).get("id").asText()
                + "\",\"name\":\"협업\",\"description\":\"역할\"}],\"include\":{\"quote\":true,\"unknown\":true},\"prompt\":\" 사실만 쓴다. \"}")
                .expect(200).json;
        assertThat(saved.get("items")).hasSize(3);
        assertThat(saved.get("items").get(0).get("name").asText()).isEqualTo("전문성");
        assertThat(saved.get("items").get(0).get("description").asText()).isEqualTo("깊이가 있는가");
        assertThat(saved.get("items").get(0).get("id").asText()).isNotEqualTo(keepId).isNotEqualTo(dropId);
        assertThat(saved.get("items").get(1).get("id").asText()).isEqualTo(keepId);
        assertThat(saved.get("items").get(1).get("name").asText()).isEqualTo("판단");
        assertThat(saved.get("items").get(1).get("description").asText()).isEmpty();
        assertThat(saved.get("include").get("good").asBoolean()).isFalse();
        assertThat(saved.get("include").get("quote").asBoolean()).isTrue();
        assertThat(saved.get("include").get("unknown").asBoolean()).isTrue();
        assertThat(saved.get("prompt").asText()).isEqualTo("사실만 쓴다.");
        assertThat(saved.get("updatedBy").asText()).isEqualTo(ADMIN_NAME);
        assertThat(apiGet(admin, url).expect(200).json).isEqualTo(saved);
        assertThat(apiGet(admin, AGENTS + "/" + id).expect(200).json.get("reportItemCount").asInt()).isEqualTo(3);
        ReportItem dropped = reportItemRepository.findById(dropId).get();
        assertThat(dropped.isDeleted()).isTrue();
        assertThat(dropped.getUpdatedBy()).isEqualTo("E1001");
        ReportItem kept = reportItemRepository.findById(keepId).get();
        assertThat(kept.getSortOrder()).isEqualTo(2);
        assertThat(kept.getCreatedBy()).isEqualTo("SYSTEM");
        assertThat(kept.getUpdatedBy()).isEqualTo("E1001");

        // 다른 면접 종류의 항목 ID 를 보내면 그 줄을 건드리지 않고 새 줄을 만든다.
        String foreign = personality.get("items").get(0).get("id").asText();
        JsonNode replaced = api(HttpMethod.PUT, admin, url, "{\"items\":[{\"id\":\"" + foreign + "\",\"name\":\"남의 항목\"},{\"id\":\"" + keepId
                + "\",\"name\":\"판단\"}],\"include\":{\"good\":true},\"prompt\":\"짧게 쓴다.\"}").expect(200).json;
        assertThat(replaced.get("items")).hasSize(2);
        assertThat(replaced.get("items").get(0).get("id").asText()).isNotEqualTo(foreign);
        assertThat(replaced.get("items").get(1).get("id").asText()).isEqualTo(keepId);
        assertThat(reportItemRepository.findById(foreign).get().getName()).isEqualTo("협업과 소통");
        assertThat(apiGet(admin, AGENTS + "/" + id).expect(200).json.get("reportItemCount").asInt()).isEqualTo(2);

        // 두 항목의 이름을 맞바꾸고, 지우는 항목의 이름을 새 항목에 줘도 저장된다(지움 표시 → 임시 이름 → 최종 이름. ID 는 그대로).
        String otherId = replaced.get("items").get(0).get("id").asText();
        JsonNode swapped = api(HttpMethod.PUT, admin, url, "{\"items\":[{\"id\":\"" + otherId + "\",\"name\":\"판단\"},{\"id\":\"" + keepId
                + "\",\"name\":\"남의 항목\"}],\"include\":{\"good\":true},\"prompt\":\"짧게 쓴다.\"}").expect(200).json;
        assertThat(swapped.get("items").get(0).get("id").asText()).isEqualTo(otherId);
        assertThat(swapped.get("items").get(0).get("name").asText()).isEqualTo("판단");
        assertThat(swapped.get("items").get(1).get("id").asText()).isEqualTo(keepId);
        assertThat(swapped.get("items").get(1).get("name").asText()).isEqualTo("남의 항목");
        JsonNode reused = api(HttpMethod.PUT, admin, url, "{\"items\":[{\"name\":\"판단\"},{\"id\":\"" + keepId
                + "\",\"name\":\"남의 항목\"}],\"include\":{\"good\":true},\"prompt\":\"짧게 쓴다.\"}").expect(200).json;
        assertThat(reused.get("items").get(0).get("id").asText()).isNotEqualTo(otherId);
        assertThat(reused.get("items").get(0).get("name").asText()).isEqualTo("판단");
        assertThat(reportItemRepository.findById(otherId).get().isDeleted()).isTrue();
        assertThat(apiGet(admin, AGENTS + "/" + id).expect(200).json.get("reportItemCount").asInt()).isEqualTo(2);
        // 기본값은 저장한 뒤에도 그대로다.
        assertThat(apiGet(admin, url + "/default").expect(200).json).isEqualTo(defaults);
    }

    @Test
    void followUpTestAsksTheAgentWithUnsavedValues() throws Exception {
        // 면접 AI 를 쓰지 않으면 테스트할 수 없다.
        String off = newKind("NEW_GRAD", "INTERN", "테스트검증 면접", null, null);
        JsonNode disabled = api(HttpMethod.POST, admin, AGENTS + "/" + off + "/follow-up/test", "{\"answer\":\"답변\",\"setting\":{\"count\":2}}")
                .expect(409).json;
        assertThat(disabled.get("code").asText()).isEqualTo("LIVE_DISABLED");

        String on = newKind("EXPERIENCED", "CAREER", "테스트검증 면접", "T_TEST", true);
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
        String id = seededId("NEW_GRAD", "OPEN", "JOB");
        String type = AGENTS + "/" + id + "/question-types/" + NO_TYPE;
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
        assertCode(api(HttpMethod.PUT, interviewer, type, questionType("면접위원의 유형", null)), 403, "FORBIDDEN");
        assertCode(api(HttpMethod.DELETE, interviewer, type, null), 403, "FORBIDDEN");
        assertCode(api(HttpMethod.POST, interviewer, AGENTS + "/" + id + "/question-types/order", "{\"ids\":[]}"), 403, "FORBIDDEN");
        assertCode(apiGet(interviewer, AGENTS + "/" + id + "/applicant-sources"), 403, "FORBIDDEN");
        assertCode(api(HttpMethod.POST, interviewer, AGENTS + "/" + id + "/question-types/test", "{\"rule\":\"x\"}"), 403, "FORBIDDEN");
        assertCode(apiGet(interviewer, AGENTS + "/" + id + "/question-types/importable"), 403, "FORBIDDEN");
        assertCode(api(HttpMethod.POST, interviewer, AGENTS + "/" + id + "/question-types/import", "{\"items\":[]}"), 403, "FORBIDDEN");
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
    private String remember(JsonNode agent) {
        String id = agent.get("id").asText();
        createdKinds.add(id);
        return id;
    }

    /** 면접 종류를 새로 만든다. code 는 경력만, liveEnabled 는 null 이면 보내지 않는다. */
    private String newKind(String track, String applicantType, String name, String code, Boolean liveEnabled) throws Exception {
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
    private String seededId(String track, String applicantType, String interviewType) throws Exception {
        for (JsonNode a : apiGet(admin, AGENTS).expect(200).json.get("items")) {
            if (track.equals(a.get("track").asText()) && applicantType.equals(a.get("applicantType").asText())
                    && interviewType.equals(a.get("interviewType").asText())) {
                return a.get("id").asText();
            }
        }
        throw new AssertionError("처음 넣은 면접 종류가 없습니다: " + track + " " + applicantType + " " + interviewType);
    }

    /** 대상 조건 글이 든 질문 유형 본문(마지막으로 테스트한 글도 같은 글). unsure 가 null 이면 보내지 않는다. */
    private static String questionType(String name, String unsure) {
        return "{\"name\":\"" + name + "\",\"description\":\"이동이 잦은 사람\",\"criteria\":\"이동을 결정한 기준을 확인한다.\","
                + (unsure == null ? "" : "\"unsure\":\"" + unsure + "\",") + "\"target\":\"RULE\",\"rule\":\"" + RULE + "\",\"testedRule\":\"" + RULE
                + "\",\"examples\":\"최근에 옮길 때 무엇을 기준으로 결정했나요?\"}";
    }
}
