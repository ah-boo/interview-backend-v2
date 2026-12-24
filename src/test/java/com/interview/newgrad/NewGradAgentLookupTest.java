package com.interview.newgrad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.agentconfig.entity.AuditedRow;
import com.interview.common.Times;
import com.interview.newgrad.common.service.NewGradStore;
import com.interview.newgrad.generation.entity.NewGradJobDescription;
import com.interview.newgrad.generation.repository.NewGradJobDescriptionRepository;
import com.interview.newgrad.season.service.NewGradSeasons;
import com.interview.persona.entity.Persona;
import com.interview.persona.service.PersonaService;
import com.interview.support.ApiTestSupport;

/**
 * Agent 가 신입 사전 리포트 · 질문을 만드는 동안 읽는 조회 다섯(API 명세 18.3): 지원자, 질문 유형, JD, 생성 설정, 페르소나.
 * 칸 이름은 snake_case, 헤더는 X-Internal-Key 나 X-API-Key, 지원자 pk 는 `시즌 ID:접수번호`.
 */
class NewGradAgentLookupTest extends ApiTestSupport {

    private static final String KEYS = "applicantType=NEW_GRAD&detailType=OPEN_RECRUIT&interviewType=";

    @Autowired
    private NewGradStore rowStore;

    @Autowired
    private NewGradSeasons rowSeasons;

    @Autowired
    private NewGradJobDescriptionRepository jds;

    @Autowired
    private PersonaService personaService;

    @Autowired
    private com.interview.agentconfig.repository.PromptRepository prompts;

    private Map<String, List<ObjectNode>> rowsBefore;

    private String id;

    private String division;

    @BeforeEach
    void uploadOneApplicant() throws Exception {
        rowsBefore = NewGradTestRows.setAside(rowStore, rowSeasons);
        // 다른 테스트가 만든 JD 와 겹치지 않는 지원부문
        division = "조회사업부" + (System.nanoTime() % 100000L);
        uploadTo(login("E1001"), "/api/v1/new-grad/applicant-files", "기본사항.xlsx", sheet(
                new String[] { "applicant_no", "name", "applicant_type", "apply_division", "job_category", "major_field", "final_education" },
                new String[][] { { "AL-0001", "조회하나", "OPEN", division, "회로설계", "전기전자", "학사" } }), "table", "applicant").expect(200);
        id = rowSeasons.resolve(null).getId() + ":AL-0001";
    }

    @AfterEach
    void putApplicantRowsBack() {
        NewGradTestRows.putBack(rowStore, rowSeasons, rowsBefore);
    }

    @Test
    void applicantComesMaskedAndBothHeaderNamesWork() throws Exception {
        String url = "/internal/v1/applicants/" + id + "?applicantType=NEW_GRAD";
        Result found = internal(HttpMethod.GET, url, null).expect(200);
        assertThat(found.json.get("applicant_id").asText()).isEqualTo(id);
        assertThat(found.json.get("job_id").asText()).as("신입의 job_id 는 지원자 pk 와 같다").isEqualTo(id);
        assertThat(found.json.get("profile").isObject()).isTrue();
        assertThat(found.json.get("profile").size()).as("지원자 자료가 비어 있지 않다").isPositive();
        assertThat(found.text).as("이름은 Agent 로 가지 않는다").doesNotContain("조회하나");
        assertThat(found.json.get("attachments").isArray()).isTrue();

        // 새 Agent 는 X-API-Key 로 부른다. 값은 같은 키다
        assertThat(mockMvc.perform(get(url).header("X-API-Key", INTERNAL_KEY)).andReturn().getResponse().getStatus()).isEqualTo(200);
        assertThat(mockMvc.perform(get(url).header("X-API-Key", "wrong")).andReturn().getResponse().getStatus()).isEqualTo(401);
        assertThat(mockMvc.perform(get(url)).andReturn().getResponse().getStatus()).isEqualTo(401);

        internal(HttpMethod.GET, "/internal/v1/applicants/" + id.replace("AL-0001", "AL-9999") + "?applicantType=NEW_GRAD", null).expect(404);
        internal(HttpMethod.GET, "/internal/v1/applicants/AL-0001?applicantType=NEW_GRAD", null).expect(404);
        // 신입의 pk 는 경력 지원자 번호가 아니다(경력 조회는 ExpAgentLookupTest)
        internal(HttpMethod.GET, url.replace("NEW_GRAD", "EXPERIENCED"), null).expect(404);
        internal(HttpMethod.GET, url.replace("NEW_GRAD", "INTERN"), null).expect(400);
    }

    @Test
    void questionTypeRulesAndSettingFollowTheAgentOfThatKind() throws Exception {
        // 신입 공채 기술면접 에이전트에 질문 유형 하나를 더한다(테스트 DB 에는 유형이 없다)
        String admin = login("E1001");
        String agentId = null;
        for (JsonNode a : apiGet(admin, "/api/v1/agents").expect(200).json.get("items")) {
            if ("NEW_GRAD".equals(a.get("track").asText()) && "OPEN".equals(a.get("applicantType").asText())
                    && "JOB".equals(a.get("interviewType").asText())) {
                agentId = a.get("id").asText();
            }
        }
        String name = "조회용 유형 " + (System.nanoTime() % 100000L);
        String typeUrl = "/api/v1/agents/" + agentId + "/question-types";
        String typeId = api(HttpMethod.POST, admin, typeUrl, "{\"name\":\"" + name + "\",\"description\":\"설명\",\"criteria\":\"기준\","
                + "\"target\":\"ALL\",\"examples\":\"예시 하나\\n예시 둘\",\"ban\":\"금지 하나\"}").expect(200).json.get("id").asText();
        try {
            checkRulesAndSetting(typeId, name);
        } finally {
            api(HttpMethod.DELETE, admin, typeUrl + "/" + typeId, null).expect(204);
        }
    }

    private void checkRulesAndSetting(String typeId, String name) throws Exception {
        JsonNode rules = list("/internal/v1/question-type-rules?" + KEYS + "JOB");
        JsonNode mine = null;
        for (JsonNode rule : rules) {
            assertThat(rule.get("code").asText()).startsWith("QTP");
            assertThat(rule.get("priority").isInt()).isTrue();
            if (typeId.equals(rule.get("code").asText())) {
                mine = rule;
            }
        }
        assertThat(mine).as("더한 유형이 그 ID 를 코드로 해서 나온다").isNotNull();
        assertThat(mine.get("name").asText()).isEqualTo(name);
        assertThat(mine.get("description").asText()).isEqualTo("설명");
        assertThat(mine.get("generation_criteria").asText()).as("칸 이름은 snake_case").isEqualTo("기준");
        assertThat(mine.get("examples")).as("여러 줄 글은 줄마다 나눈다").hasSize(2);
        assertThat(mine.get("banned_questions").get(0).asText()).isEqualTo("금지 하나");
        assertThat(mine.get("target_condition").asText()).as("모든 지원자면 빈 글").isEmpty();
        // Agent 쪽 코드 OPEN_RECRUIT 는 우리 코드 OPEN 과 같은 것이다
        assertThat(list("/internal/v1/question-type-rules?" + KEYS.replace("OPEN_RECRUIT", "OPEN") + "JOB")).isEqualTo(rules);
        // 없는 면접 종류는 빈 배열: Agent 는 그 종류를 만들지 않는다
        assertThat(list("/internal/v1/question-type-rules?" + KEYS + "KIND_NONE")).isEmpty();

        JsonNode setting = internal(HttpMethod.GET, "/internal/v1/generation-settings?" + KEYS + "JOB", null).expect(200).json;
        assertThat(setting.get("max_questions").asInt()).isBetween(1, 10);
        assertThat(setting.get("max_follow_ups").asInt()).isBetween(0, 4);
        assertThat(setting.get("banned_questions").isArray()).isTrue();
        internal(HttpMethod.GET, "/internal/v1/generation-settings?" + KEYS + "KIND_NONE", null).expect(404);
    }

    @Test
    void jdComesFromDivisionAndJobAndFallsBackToTheJobName() throws Exception {
        String url = "/internal/v1/jobs/" + id + "/jd";
        JsonNode none = internal(HttpMethod.GET, url, null).expect(200).json;
        assertThat(none.get("job_id").asText()).isEqualTo(id);
        assertThat(none.get("title").asText()).as("맞는 JD 가 없으면 직무 이름만").isEqualTo("회로설계");
        assertThat(none.get("responsibilities").asText()).isEmpty();

        NewGradJobDescription jd = new NewGradJobDescription();
        jd.setApplyDivision(division);
        jd.setJobCategory("회로설계");
        jd.setJobDescription("직무 소개");
        jd.setResponsibilities("담당업무");
        jd.setRecommendedCourses("추천 과목");
        jd.setNeededCompetency("필요역량");
        jd.setPreferredCompetency("우대역량");
        jd.stamp(AuditedRow.SYSTEM, Times.now());
        jds.save(jd);
        try {
            JsonNode found = internal(HttpMethod.GET, url, null).expect(200).json;
            assertThat(found.get("title").asText()).isEqualTo("회로설계");
            assertThat(found.get("responsibilities").asText()).isEqualTo("담당업무");
            assertThat(found.get("requirements").asText()).isEqualTo("필요역량");
            assertThat(found.get("preferred").asText()).isEqualTo("우대역량");
            assertThat(found.get("introduction").asText()).isEqualTo("직무 소개");
            assertThat(found.get("recommended_courses").asText()).isEqualTo("추천 과목");
        } finally {
            jds.delete(jd);
        }
        internal(HttpMethod.GET, "/internal/v1/jobs/" + id.replace("AL-0001", "AL-9999") + "/jd", null).expect(404);
    }

    @Test
    void promptsAreTheLiveRowsOfThatTaskNewestFirst() throws Exception {
        // 개발 DB 에는 줄이 없다: 없으면 404 가 아니라 빈 배열이고 Agent 는 파일의 프롬프트를 쓴다
        assertThat(list("/internal/v1/prompts/task_for_test")).isEmpty();
        List<com.interview.agentconfig.entity.Prompt> made = new ArrayList<com.interview.agentconfig.entity.Prompt>();
        try {
            // 유형 칸의 빈 글 · 빈칸만 있는 글은 null(모두)로 준다(Oracle 은 빈 글을 NULL 로 두지만 H2 는 그대로 둔다)
            made.add(prompts.save(prompt("task_for_test", "", " ", "기본 규칙", "{{ applicant | to_json }}")));
            made.add(prompts.save(prompt("task_for_test", "NEW_GRAD", "JOB", "신입 직무 규칙", "자료")));
            made.add(prompts.save(prompt("task_other", null, null, "다른 작업", "자료")));
            made.add(prompts.save(prompt("task_for_test", "", "", "글이 빈 줄", " ")));
            com.interview.agentconfig.entity.Prompt gone = prompt("task_for_test", "EXPERIENCED", null, "지운 줄", "자료");
            gone.setDeleted(Boolean.TRUE);
            made.add(prompts.save(gone));
            JsonNode rows = list("/internal/v1/prompts/task_for_test");
            assertThat(rows).hasSize(2);
            assertThat(rows.get(0).get("system").asText()).as("새로 넣은 것이 앞").isEqualTo("신입 직무 규칙");
            assertThat(rows.get(0).get("applicant_type").asText()).isEqualTo("NEW_GRAD");
            assertThat(rows.get(0).get("detail_type").isNull()).isTrue();
            assertThat(rows.get(0).get("interview_type").asText()).isEqualTo("JOB");
            assertThat(rows.get(1).get("applicant_type").isNull()).as("빈 칸은 null(모두)").isTrue();
            assertThat(rows.get(1).get("interview_type").isNull()).isTrue();
            assertThat(rows.get(1).get("user").asText()).isEqualTo("{{ applicant | to_json }}");
        } finally {
            prompts.deleteAll(made);
        }
    }

    private static com.interview.agentconfig.entity.Prompt prompt(String task, String applicantType, String interviewType, String system, String user) {
        com.interview.agentconfig.entity.Prompt p = new com.interview.agentconfig.entity.Prompt();
        p.setTaskId(task);
        p.setApplicantType(applicantType);
        p.setInterviewType(interviewType);
        p.setSystemPrompt(system);
        p.setUserPrompt(user);
        p.stamp("SYSTEM", java.time.LocalDateTime.now());
        return p;
    }

    @Test
    void personasAreTheEnabledOnesInScreenOrderWithLengthAsText() throws Exception {
        JsonNode list = list("/internal/v1/personas");
        int i = 0;
        for (Persona p : personaService.list()) {
            if (!p.isEnabled()) {
                continue;
            }
            JsonNode item = list.get(i++);
            assertThat(item.get("persona_id").asText()).isEqualTo(p.getId());
            assertThat(item.get("name").asText()).isEqualTo(p.getName());
            assertThat(item.get("style").asText()).isEqualTo(p.getInterviewStyle() == null ? "" : p.getInterviewStyle());
            assertThat(item.get("question_length").asText()).as("코드가 아니라 글").isNotIn("SHORT", "MEDIUM", "LONG");
            assertThat(item.has("follow_up_guide")).isTrue();
            assertThat(item.get("banned_rules").isArray()).isTrue();
        }
        assertThat(list.size()).as("사용 중인 것만").isEqualTo(i);
        assertThat(i).as("기본 페르소나가 있다").isPositive();
    }

    /** 배열 응답을 읽는다(공용 도우미는 객체 응답만 읽어 둔다). */
    private JsonNode list(String url) throws Exception {
        return objectMapper.readTree(internal(HttpMethod.GET, url, null).expect(200).text);
    }

    private static byte[] sheet(String[] headers, String[][] rows) throws Exception {
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("Sheet1");
            Row header = sheet.createRow(0);
            for (int i = 0; i < headers.length; i++) {
                header.createCell(i).setCellValue(headers[i]);
            }
            for (int r = 0; r < rows.length; r++) {
                Row row = sheet.createRow(r + 1);
                for (int c = 0; c < rows[r].length; c++) {
                    row.createCell(c).setCellValue(rows[r][c]);
                }
            }
            wb.write(out);
            return out.toByteArray();
        }
    }
}
