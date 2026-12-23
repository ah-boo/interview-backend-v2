package com.interview.seed;


import java.io.IOException;
import java.io.InputStream;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.agentconfig.entity.Agent;
import com.interview.agentconfig.repository.AgentRepository;
import com.interview.agentconfig.repository.QuestionTypeRepository;
import com.interview.agentconfig.service.QuestionPrepService;
import com.interview.common.ApiException;

import lombok.RequiredArgsConstructor;

/**
 * local 프로파일의 시드 데이터. 모두 가짜 데이터다(실제 사람·회사 정보가 아니다).
 * 질문 유형 견본은 비어 있을 때 한 번만 넣는다. 다시 넣으려면 ./data/ 폴더를 지운다.
 *
 * 들어가는 것: 질문 유형 견본(설정 app.seed.question-types). 질문 은행 견본은 질문 은행과 함께 없앴다(2026-12-15).
 * 사용자 표는 없앴다(2026-12-06): 사람은 사내 사람 정보(로컬은 H2 의 USERS · DEPARTMENT 흉내 표와 견본 user.service.HrSampleSeed. 2026-12-18),
 * 처음 관리자는 설정 app.permission.initial-admins(local 은 E1001), 면접위원 권한은 견본 일정이 준다. 신입 · 경력의 지원자 · 일정 · 질문은 각 기능의 견본(NewGradSeed, ExperiencedSeed)이 넣는다.
 */
@Component
@Profile("local")
@ConditionalOnProperty(name = "app.seed.enabled", havingValue = "true")
@Order(10)
@RequiredArgsConstructor
public class LocalSeedRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(LocalSeedRunner.class);

    private final PlatformTransactionManager transactionManager;
    private final AgentRepository agentRepository;
    private final QuestionTypeRepository questionTypeRepository;
    private final QuestionPrepService prepService;

    private static final ObjectMapper JSON = new ObjectMapper();

    /** 질문 유형 견본을 넣을지(로컬 true, 테스트 false). */
    @Value("${app.seed.question-types:false}")
    private boolean seedQuestionTypes;

    @Override
    public void run(ApplicationArguments args) {
        if (seedQuestionTypes && questionTypeRepository.count() == 0) {
            JsonNode root = readQuestionTypes();
            if (root != null) {
                int n = seedQuestionTypes(root);
                log.info("질문 유형 견본 {}개를 넣었습니다(참고 목업 v9).", n);
            }
        }
    }

    /** 질문 유형 견본 파일(resources/seed/question-types.json). 읽지 못하면 null. */
    private JsonNode readQuestionTypes() {
        try (InputStream in = new ClassPathResource("seed/question-types.json").getInputStream()) {
            return new ObjectMapper().readTree(in);
        } catch (IOException e) {
            log.warn("질문 유형 견본 파일을 읽지 못해 넣지 않았습니다: {}", e.getMessage());
            return null;
        }
    }

    /**
     * 질문 유형 견본(2026-12-14 "샘플 데이터를 v9 기준으로 만들자"): 참고 목업 v9 의 질문 유형 데이터를 에이전트마다(유형 코드:면접 종류 코드) 넣는다.
     * 표에 바로 쓰지 않고 화면과 같은 길(QuestionPrepService.addType → order)로 넣어 API 와 같은 검사를 받는다:
     * 필수 칸 · 대상 조건 · 글 길이 · 이름 중복(addType), 순위 규칙과 묶음 이름 맞추기(order).
     * 에이전트마다 따로 저장한다. 한 줄이라도 검사에 걸리면 그 에이전트는 넣지 않고 까닭을 경고로 남긴다(서버는 그대로 뜬다).
     *
     * @return 넣은 질문 유형 수
     */
    int seedQuestionTypes(JsonNode root) {
        int count = 0;
        for (Agent agent : agentRepository.findByDeletedFalse()) {
            JsonNode setName = root.path("agents").path(agent.getApplicantType() + ":" + agent.getCode());
            final JsonNode list = root.path("sets").path(setName.asText());
            if (setName.isMissingNode() || !list.isArray() || list.size() == 0) {
                continue;
            }
            final String agentId = agent.getId();
            final String[] at = { "" };
            try {
                Integer added = new TransactionTemplate(transactionManager).execute(status -> {
                    ObjectNode order = JSON.createObjectNode();
                    ArrayNode ids = order.putArray("ids");
                    ObjectNode ranks = order.putObject("ranks");
                    for (JsonNode t : list) {
                        at[0] = t.path("name").asText();
                        String id = prepService.addType(agentId, t, null).getId();
                        ids.add(id);
                        ranks.set(id, t.path("rank"));
                    }
                    at[0] = "(순위)";
                    prepService.order(agentId, order, null);
                    return Integer.valueOf(ids.size());
                });
                count += added == null ? 0 : added.intValue();
            } catch (ApiException e) {
                log.warn("질문 유형 견본을 넣지 않았습니다: 에이전트 {}({}:{}) · 질문 유형 \"{}\" — {} {}", agentId, agent.getApplicantType(),
                        agent.getCode(), at[0], e.getCode(), e.getMessage());
            }
        }
        return count;
    }
}
