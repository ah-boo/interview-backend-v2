package com.interview.seed;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.interview.agentconfig.dto.InterviewType;
import com.interview.agentconfig.entity.Agent;
import com.interview.agentconfig.repository.AgentRepository;
import com.interview.agentconfig.entity.QuestionType;
import com.interview.agentconfig.repository.QuestionTypeRepository;
import com.interview.support.ApiTestSupport;

/** 로컬 견본 질문 유형(2026-12-14)은 화면과 같은 검사를 거쳐 들어간다. 검사에 걸린 에이전트는 통째로 넣지 않는다. */
class LocalSeedRunnerTest extends ApiTestSupport {

    @Autowired
    private LocalSeedRunner runner;
    @Autowired
    private QuestionTypeRepository questionTypeRepository;
    @Autowired
    private AgentRepository agentRepository;

    @Test
    void questionTypeSeedsPassTheSameChecksAsTheScreen() throws Exception {
        String admin = login("E1001");
        String ok = newKind(admin, "T_SEED_OK");
        String noRule = newKind(admin, "T_SEED_NORULE");
        String badRank = newKind(admin, "T_SEED_RANK");

        String good = "[" + type("가", "RULE", "「근무경력.직책」이 팀장", 1, "필수", false) + ","
                + type("나", "ALL", "", 2, "경험 심층형", false) + "," + type("다", "ALL", "", 2, "", true) + "]";
        String json = "{\"agents\":{\"CAREER:T_SEED_OK\":\"ok\",\"CAREER:T_SEED_NORULE\":\"noRule\",\"CAREER:T_SEED_RANK\":\"badRank\"},"
                + "\"sets\":{\"ok\":" + good + ","
                // 조건에 해당하는 지원자인데 대상 조건이 없다(화면이면 "대상 조건을 적어 주세요.")
                + "\"noRule\":[" + type("가", "ALL", "", 1, "", false) + "," + type("나", "RULE", "", 2, "", false) + "],"
                // 순위가 1 다음 3(하나씩만 는다)
                + "\"badRank\":[" + type("가", "ALL", "", 1, "", false) + "," + type("나", "ALL", "", 3, "", false) + "]}}";
        JsonNode root = new ObjectMapper().readTree(json);

        assertThat(runner.seedQuestionTypes(root)).isEqualTo(3);

        List<QuestionType> seeded = questionTypeRepository.findByAgentIdAndDeletedFalseOrderBySortOrderAscIdAsc(ok);
        assertThat(seeded).extracting(QuestionType::getName).containsExactly("가", "나", "다");
        assertThat(seeded).extracting(QuestionType::getRank).containsExactly(1, 2, 2);
        // 같은 순위의 묶음 이름은 묶음의 첫 값으로 맞춘다
        assertThat(seeded).extracting(QuestionType::getGroupName).containsExactly("필수", "경험 심층형", "경험 심층형");
        assertThat(seeded.get(2).isFillOnly()).isTrue();
        // 검사에 걸린 에이전트는 앞에서 들어간 줄까지 하나도 남지 않는다
        assertThat(questionTypeRepository.findByAgentIdAndDeletedFalseOrderBySortOrderAscIdAsc(noRule)).isEmpty();
        assertThat(questionTypeRepository.findByAgentIdAndDeletedFalseOrderBySortOrderAscIdAsc(badRank)).isEmpty();
    }

    /** 견본 파일의 키는 에이전트의 "유형 코드:면접 종류 코드"다. 경력은 TECH · HR 이라(2026-12-24) 키가 어긋나면 경력에 유형이 하나도 안 들어간다. */
    @Test
    void theSeedFileHasASetForEveryDefaultAgent() throws Exception {
        JsonNode root = new ObjectMapper().readTree(getClass().getResourceAsStream("/seed/question-types.json"));
        int checked = 0;
        for (Agent agent : agentRepository.findByDeletedFalse()) {
            InterviewType type = InterviewType.of(agent.getCode());
            if (type == null || !type.code(agent.getTrack()).equals(agent.getCode())) {
                continue; // 다른 테스트가 더한 면접 종류
            }
            String key = agent.getApplicantType() + ":" + agent.getCode();
            assertThat(root.path("sets").path(root.path("agents").path(key).asText()).size()).as(key).isPositive();
            checked++;
        }
        assertThat(checked).as("기본 에이전트 열넷").isGreaterThanOrEqualTo(14);
    }

    private String newKind(String admin, String code) throws Exception {
        String body = "{\"track\":\"EXPERIENCED\",\"applicantType\":\"CAREER\",\"name\":\"견본 " + code.substring(7) + "\",\"code\":\"" + code + "\"}";
        return api(HttpMethod.POST, admin, "/api/v1/agents", body).expect(200).json.get("id").asText();
    }

    private static String type(String name, String target, String rule, int rank, String group, boolean onlyFill) {
        return "{\"name\":\"" + name + "\",\"description\":\"설명\",\"purpose\":\"확인\",\"criteria\":\"기준\",\"target\":\"" + target
                + "\",\"rule\":\"" + rule + "\",\"unsure\":\"SKIP\",\"examples\":\"\",\"fallback\":\"\",\"ban\":\"\","
                + "\"enabled\":true,\"rank\":" + rank + ",\"group\":\"" + group + "\",\"onlyFill\":" + onlyFill + "}";
    }
}
