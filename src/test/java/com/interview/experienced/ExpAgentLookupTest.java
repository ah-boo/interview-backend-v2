package com.interview.experienced;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.Callable;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;

import com.fasterxml.jackson.databind.JsonNode;
import com.interview.common.Times;
import com.interview.experienced.applicant.entity.ExpApplicant;
import com.interview.experienced.applicant.repository.ExpApplicantRepository;
import com.interview.experienced.generation.entity.ExpJobDescription;
import com.interview.experienced.generation.repository.ExpJobDescriptionRepository;
import com.interview.support.ApiTestSupport;

/**
 * Agent 가 경력 사전 리포트 · 질문을 만드는 동안 읽는 조회(API 명세 18.5): 지원자, 질문 유형, JD, 생성 설정.
 * 지원자 pk 는 지원자 번호 그대로이고, Agent 쪽 유형(CORP_CAREER 등) · 면접 유형(JOB · PERSONALITY)은 우리 코드(CAREER 등 · TECH · HR)로 바꿔 찾는다.
 * 지원자는 다른 테스트가 쓰지 않는 견본 13번이고, 읽기만 한다.
 */
class ExpAgentLookupTest extends ApiTestSupport {

    private static final String APPLICANT = "EX-2026-0013";
    private static final String KEYS = "applicantType=EXPERIENCED&detailType=CORP_CAREER&interviewType=";

    @Autowired
    private ExpApplicantRepository applicantRepository;
    @Autowired
    private ExpJobDescriptionRepository jdRepository;

    private String admin;

    @BeforeEach
    void syncApplicants() throws Exception {
        admin = login("E1001");
        api(HttpMethod.POST, admin, "/api/v1/experienced/applicant-sync", null).expect(200);
        await("지원자 13번", new Callable<Boolean>() {
            @Override
            public Boolean call() throws Exception {
                return applicantRepository.findById(APPLICANT).isPresent();
            }
        });
    }

    @Test
    void applicantComesMaskedWithoutNameOrNumber() throws Exception {
        String url = "/internal/v1/applicants/" + APPLICANT + "?applicantType=EXPERIENCED";
        Result found = internal(HttpMethod.GET, url, null).expect(200);
        assertThat(found.json.get("applicant_id").asText()).isEqualTo(APPLICANT);
        assertThat(found.json.get("job_id").asText()).as("경력의 job_id 도 지원자 pk 와 같다").isEqualTo(APPLICANT);
        JsonNode profile = found.json.get("profile");
        assertThat(profile.size()).as("지원자 자료가 비어 있지 않다").isPositive();
        assertThat(profile.toString()).as("이름은 Agent 로 가지 않는다").doesNotContain(applicantRepository.findById(APPLICANT).get().getName());
        assertThat(profile.toString()).as("지원자 번호는 프로필에 없다").doesNotContain(APPLICANT);
        // Agent 가 실제로 읽어 가는 길에서도 학교명 · 학교 소재지는 가지 않는다(학력 자체는 간다)
        assertThat(profile.has("학력")).isTrue();
        assertThat(profile.toString()).as("학교명은 Agent 로 가지 않는다").doesNotContain("학교명").doesNotContain("대학교").doesNotContain("소재지");
        assertThat(found.json.get("attachments")).as("첨부파일 글은 프로필 안에 든다").isEmpty();

        internal(HttpMethod.GET, "/internal/v1/applicants/EX-0000-0000?applicantType=EXPERIENCED", null).expect(404);
        // 경력 지원자 번호는 신입의 pk(시즌 ID:접수번호)가 아니다
        internal(HttpMethod.GET, url.replace("EXPERIENCED", "NEW_GRAD"), null).expect(404);
        internal(HttpMethod.GET, url.replace("EXPERIENCED", "INTERN"), null).expect(400);
    }

    @Test
    void questionTypeRulesAndSettingTakeTheAgentSideCodes() throws Exception {
        String agentId = null;
        for (JsonNode a : apiGet(admin, "/api/v1/agents").expect(200).json.get("items")) {
            if ("EXPERIENCED".equals(a.get("track").asText()) && "CAREER".equals(a.get("applicantType").asText())
                    && "TECH".equals(a.get("interviewType").asText())) {
                agentId = a.get("id").asText();
            }
        }
        String name = "경력 조회용 유형 " + (System.nanoTime() % 100000L);
        String typeUrl = "/api/v1/agents/" + agentId + "/question-types";
        String typeId = api(HttpMethod.POST, admin, typeUrl, "{\"name\":\"" + name + "\",\"description\":\"설명\",\"criteria\":\"기준\","
                + "\"target\":\"ALL\"}").expect(200).json.get("id").asText();
        try {
            // Agent 는 CORP_CAREER · JOB 으로 묻는다. 우리 코드로는 CAREER · TECH 다
            JsonNode rules = list("/internal/v1/question-type-rules?" + KEYS + "JOB");
            boolean mine = false;
            for (JsonNode rule : rules) {
                mine = mine || (typeId.equals(rule.get("code").asText()) && name.equals(rule.get("name").asText()));
            }
            assertThat(mine).as("기업경력 기술면접 에이전트에 더한 유형이 나온다").isTrue();
            assertThat(list("/internal/v1/question-type-rules?applicantType=EXPERIENCED&detailType=CAREER&interviewType=TECH")).isEqualTo(rules);
            // HR면접 에이전트에는 그 유형이 없다
            assertThat(list("/internal/v1/question-type-rules?" + KEYS + "PERSONALITY").toString()).doesNotContain(typeId);
            // 신입의 같은 이름 조회와 섞이지 않는다
            assertThat(list("/internal/v1/question-type-rules?applicantType=NEW_GRAD&detailType=OPEN_RECRUIT&interviewType=JOB").toString())
                    .doesNotContain(typeId);
            assertThat(list("/internal/v1/question-type-rules?" + KEYS + "KIND_NONE")).isEmpty();
        } finally {
            api(HttpMethod.DELETE, admin, typeUrl + "/" + typeId, null).expect(204);
        }

        for (String keys : new String[] { KEYS + "JOB", KEYS + "PERSONALITY",
                "applicantType=EXPERIENCED&detailType=NEW_PHD&interviewType=JOB",
                "applicantType=EXPERIENCED&detailType=CORP_CAREER_PHD&interviewType=PERSONALITY",
                "applicantType=EXPERIENCED&detailType=CORP_CAREER_MASTER&interviewType=JOB" }) {
            JsonNode setting = internal(HttpMethod.GET, "/internal/v1/generation-settings?" + keys, null).expect(200).json;
            assertThat(setting.get("max_questions").asInt()).as(keys).isBetween(1, 10);
        }
        internal(HttpMethod.GET, "/internal/v1/generation-settings?" + KEYS + "KIND_NONE", null).expect(404);
        internal(HttpMethod.GET, "/internal/v1/generation-settings?applicantType=EXPERIENCED&detailType=NO_TYPE&interviewType=JOB", null).expect(404);
    }

    @Test
    void jdComesFromTheFourCodesAndFallsBackToTheDepartmentName() throws Exception {
        String url = "/internal/v1/jobs/" + APPLICANT + "/jd";
        ExpApplicant a = applicantRepository.findById(APPLICANT).get();
        assertThat(a.getSmallJobCode()).isNotEmpty();
        String dept = apiGet(admin, "/api/v1/experienced/applicants/" + APPLICANT).expect(200).json.get("applicant").get("applyDeptName").asText();

        JsonNode none = internal(HttpMethod.GET, url, null).expect(200).json;
        assertThat(none.get("job_id").asText()).isEqualTo(APPLICANT);
        assertThat(none.get("title").asText()).as("맞는 JD 가 없으면 지원부서 이름만").isEqualTo(dept);
        assertThat(none.get("responsibilities").asText()).isEmpty();

        ExpJobDescription jd = new ExpJobDescription();
        jd.setJobNo("T-LOOKUP-13");
        jd.setDepartmentCode(a.getDepartmentCode());
        jd.setDepartmentName("조회 사업부");
        jd.setLargeJobCode(a.getLargeJobCode());
        jd.setLargeJobName("조회 대직무");
        jd.setMiddleJobCode(a.getMiddleJobCode());
        jd.setMiddleJobName("조회 중직무");
        jd.setSmallJobCode(a.getSmallJobCode());
        jd.setSmallJobName("조회 소직무");
        jd.setResponsibilities("담당업무");
        jd.setNeededCompetency("필요역량");
        jd.setPreferredCompetency("우대역량");
        jd.stamp("TEST", Times.now());
        jdRepository.save(jd);
        try {
            JsonNode found = internal(HttpMethod.GET, url, null).expect(200).json;
            assertThat(found.get("title").asText()).isEqualTo("조회 소직무 (조회 사업부 · 조회 대직무 · 조회 중직무)");
            assertThat(found.get("responsibilities").asText()).isEqualTo("담당업무");
            assertThat(found.get("requirements").asText()).isEqualTo("필요역량");
            assertThat(found.get("preferred").asText()).isEqualTo("우대역량");
        } finally {
            jdRepository.delete(jd);
        }
        internal(HttpMethod.GET, "/internal/v1/jobs/EX-0000-0000/jd", null).expect(404);
    }

    /** 배열 응답을 읽는다(공용 도우미는 객체 응답만 읽어 둔다). */
    private JsonNode list(String url) throws Exception {
        return objectMapper.readTree(internal(HttpMethod.GET, url, null).expect(200).text);
    }
}
