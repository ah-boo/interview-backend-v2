package com.interview.questionbank;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;

import com.fasterxml.jackson.databind.JsonNode;
import com.interview.agentconfig.InterviewType;
import com.interview.support.ApiTestSupport;

/**
 * 면접에 주는 질문 은행(usableFor)에서 에이전트에 단 질문이 새지 않는지(2026-11-29 검토).
 * 코드가 JOB · PERSONALITY 가 아닌 에이전트에 단 질문은 면접 유형이 null 로 저장된다. 예전에는 그것을 "공통"으로 보아 모든 면접에 주었다.
 * 테스트가 만든 질문과 면접 종류는 끝나면 지운다.
 */
class QuestionBankUsableTest extends ApiTestSupport {

    private static final String BANK = "/api/v1/question-bank";
    private static final String AGENTS = "/api/v1/agents";
    /** 이 테스트만 쓰는 직무 코드. */
    private static final String JOB_CODE = "ZZ_USABLE";

    @Autowired
    private QuestionBankService service;

    private String admin;
    private final List<Long> createdItems = new ArrayList<Long>();
    private final List<String> createdKinds = new ArrayList<String>();

    @BeforeEach
    void setUp() throws Exception {
        admin = login("E1001");
        // 에이전트에 다는 질문은 분야를 코드 그룹 QUESTION_BANK_FIELD 에서 고른다(2026-12-06): 이 테스트의 직무 코드를 분야로 더해 둔다(있으면 409)
        api(HttpMethod.POST, admin, "/api/v1/admin/code-groups/QUESTION_BANK_FIELD/codes", "{\"code\":\"" + JOB_CODE + "\",\"name\":\"쓰임검증 분야\"}");
    }

    /** 질문을 먼저 지워야 면접 종류를 지울 수 있다. */
    @AfterEach
    void cleanUp() throws Exception {
        for (Long id : createdItems) {
            api(HttpMethod.DELETE, admin, BANK + "/" + id, null);
        }
        for (String id : createdKinds) {
            api(HttpMethod.DELETE, admin, AGENTS + "/" + id, null);
        }
        createdItems.clear();
        createdKinds.clear();
    }

    @Test
    void questionOfAgentWithoutInterviewTypeIsNotGivenToInterviews() throws Exception {
        // 코드가 JOB · PERSONALITY 가 아닌 에이전트에 단 질문: 면접 유형이 null 이다.
        String custom = newUsableKind("새는지검증 면접", "T_USABLE1");
        JsonNode attached = add("{\"jobCode\":\"" + JOB_CODE + "\",\"agentId\":\"" + custom + "\",\"text\":\"에이전트에만 쓰는 질문\"}");
        assertThat(attached.get("interviewType").isNull()).isTrue();
        // 에이전트도 면접 유형도 없는 질문: 공통이다.
        JsonNode common = add("{\"jobCode\":\"" + JOB_CODE + "\",\"text\":\"어느 면접에나 쓰는 질문\"}");
        // 에이전트 없이 면접 유형만 정한 질문: 그 유형의 면접에만.
        JsonNode jobOnly = add("{\"jobCode\":\"" + JOB_CODE + "\",\"interviewType\":\"JOB\",\"text\":\"직무 면접에 쓰는 질문\"}");

        List<Long> forJob = ids(service.usableFor(JOB_CODE, InterviewType.JOB, 10000));
        assertThat(forJob).contains(common.get("id").asLong(), jobOnly.get("id").asLong());
        assertThat(forJob).doesNotContain(attached.get("id").asLong());

        List<Long> forPersonality = ids(service.usableFor(JOB_CODE, InterviewType.PERSONALITY, 10000));
        assertThat(forPersonality).contains(common.get("id").asLong());
        assertThat(forPersonality).doesNotContain(attached.get("id").asLong(), jobOnly.get("id").asLong());

        // 관리 화면의 목록(에이전트로 거르기)에는 그대로 나온다.
        JsonNode listed = apiGet(admin, BANK + "?agentId=" + custom).expect(200).json.get("items");
        assertThat(listed).hasSize(1);
        assertThat(listed.get(0).get("id").asLong()).isEqualTo(attached.get("id").asLong());
    }

    // ---- 도우미 ----

    private JsonNode add(String body) throws Exception {
        JsonNode item = api(HttpMethod.POST, admin, BANK, body).expect(200).json;
        createdItems.add(Long.valueOf(item.get("id").asLong()));
        return item;
    }

    private static List<Long> ids(List<QuestionBankItem> items) {
        List<Long> ids = new ArrayList<Long>();
        for (QuestionBankItem item : items) {
            ids.add(item.getId());
        }
        return ids;
    }

    /** 경력 · 기업경력+박사 유형에 사용 여부와 면접 AI 사용 여부가 모두 켜진 면접 종류를 새로 만든다. */
    private String newUsableKind(String name, String code) throws Exception {
        String id = api(HttpMethod.POST, admin, AGENTS, "{\"track\":\"EXPERIENCED\",\"applicantType\":\"CAREER_PHD\",\"name\":\"" + name
                + "\",\"code\":\"" + code + "\",\"liveEnabled\":true}").expect(200).json.get("id").asText();
        createdKinds.add(id);
        api(HttpMethod.PATCH, admin, AGENTS + "/" + id, "{\"enabled\":true}").expect(200);
        return id;
    }
}
