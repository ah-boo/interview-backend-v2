package com.interview.questionbank;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;

import com.interview.support.ApiTestSupport;

/**
 * 면접 방 context 에 주는 질문 은행(usableFor): 그 면접의 에이전트에 달린 지우지 않은 질문만, 먼저 넣은 순서로 limit 개까지.
 * 다른 에이전트의 질문 · 지운 질문은 나가지 않고, 에이전트가 없으면 아무것도 주지 않는다(API 명세 5장 context, 9.5).
 * 테스트가 만든 질문과 면접 종류는 끝나면 지운다.
 */
class QuestionBankUsableTest extends ApiTestSupport {

    private static final String BANK = "/api/v1/question-bank";
    private static final String AGENTS = "/api/v1/agents";

    @Autowired
    private QuestionBankService service;

    private String admin;
    private final List<String> createdItems = new ArrayList<String>();
    private final List<String> createdKinds = new ArrayList<String>();

    @BeforeEach
    void setUp() throws Exception {
        admin = login("E1001");
    }

    /** 질문을 먼저 지워야 면접 종류를 지울 수 있다. */
    @AfterEach
    void cleanUp() throws Exception {
        for (String id : createdItems) {
            api(HttpMethod.DELETE, admin, BANK + "/" + id, null);
        }
        for (String id : createdKinds) {
            api(HttpMethod.DELETE, admin, AGENTS + "/" + id, null);
        }
        createdItems.clear();
        createdKinds.clear();
    }

    @Test
    void onlyLiveQuestionsOfThatAgentAreGiven() throws Exception {
        String mine = newUsableKind("쓰임검증 면접 가", "T_USABLE1");
        String other = newUsableKind("쓰임검증 면접 나", "T_USABLE2");
        String q1 = add(mine, "쓰임검증 첫 질문");
        String q2 = add(mine, "쓰임검증 둘째 질문");
        String q3 = add(mine, "쓰임검증 셋째 질문");
        String elsewhere = add(other, "쓰임검증 다른 에이전트 질문");

        assertThat(ids(service.usableFor(mine, 100))).containsExactly(q1, q2, q3);
        assertThat(ids(service.usableFor(mine, 2))).as("limit 개까지, 먼저 넣은 것부터").containsExactly(q1, q2);
        assertThat(ids(service.usableFor(other, 100))).containsExactly(elsewhere);

        // 지운 질문은 나가지 않는다
        api(HttpMethod.DELETE, admin, BANK + "/" + q2, null).expect(204);
        assertThat(ids(service.usableFor(mine, 100))).containsExactly(q1, q3);

        // 에이전트가 없는 면접 · limit 0 은 빈 목록
        assertThat(service.usableFor(null, 100)).isEmpty();
        assertThat(service.usableFor(mine, 0)).isEmpty();
    }

    // ---- 도우미 ----

    private String add(String agentId, String text) throws Exception {
        String id = api(HttpMethod.POST, admin, BANK, "{\"jobCode\":\"SW\",\"agentId\":\"" + agentId + "\",\"text\":\"" + text + "\"}")
                .expect(200).json.get("id").asText();
        createdItems.add(id);
        return id;
    }

    private static List<String> ids(List<QuestionBankEntry> entries) {
        List<String> ids = new ArrayList<String>();
        for (QuestionBankEntry e : entries) {
            ids.add(e.getId());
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
