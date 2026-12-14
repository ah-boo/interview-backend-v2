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

import com.interview.agentconfig.Agent;
import com.interview.agentconfig.AgentRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.agentconfig.AuditedRow;
import com.interview.agentconfig.QuestionPrepService;
import com.interview.agentconfig.QuestionTypeRepository;
import com.interview.common.ApiException;
import com.interview.common.Times;
import com.interview.questionbank.QuestionBankEntry;
import com.interview.questionbank.QuestionBankEntryRepository;

import lombok.RequiredArgsConstructor;

/**
 * local 프로파일의 시드 데이터. 모두 가짜 데이터다(실제 사람·회사 정보가 아니다).
 * 질문 은행은 비어 있을 때 한 번만 넣는다. 다시 넣으려면 ./data/ 폴더를 지운다.
 *
 * 들어가는 것: 질문 은행. 사용자 표는 없앴다(2026-12-06): 사람은 사내 사람 정보(견본 user.FakePersonDirectory),
 * 처음 관리자는 설정 app.permission.initial-admins(local 은 E1001), 면접위원 권한은 견본 일정이 준다. 신입 · 경력의 지원자 · 일정 · 질문은 각 기능의 견본(NewGradSeed, ExperiencedSeed)이 넣는다.
 * 질문 은행은 기업경력(CAREER) 유형의 직무 · 인성 면접 에이전트에 단다(면접 AI 를 쓰는 경력 에이전트. 에이전트는 AgentConfigInitializer 가 먼저 넣는다).
 */
@Component
@Profile("local")
@ConditionalOnProperty(name = "app.seed.enabled", havingValue = "true")
@Order(10)
@RequiredArgsConstructor
public class LocalSeedRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(LocalSeedRunner.class);

    private final PlatformTransactionManager transactionManager;
    private final QuestionBankEntryRepository questionBankRepository;
    private final AgentRepository agentRepository;
    private final QuestionTypeRepository questionTypeRepository;
    private final QuestionPrepService prepService;

    private static final ObjectMapper JSON = new ObjectMapper();

    /** 질문 유형 견본을 넣을지(로컬 true, 테스트 false). */
    @Value("${app.seed.question-types:false}")
    private boolean seedQuestionTypes;

    @Override
    public void run(ApplicationArguments args) {
        new TransactionTemplate(transactionManager).execute(status -> {
            if (questionBankRepository.count() == 0 && seedQuestionBank()) {
                log.info("질문 은행 견본을 넣었습니다(기업경력 직무 · 인성 면접 에이전트).");
            }
            return null;
        });
        if (seedQuestionTypes && questionTypeRepository.count() == 0) {
            JsonNode root = readQuestionTypes();
            if (root != null) {
                int n = seedQuestionTypes(root);
                log.info("질문 유형 견본 {}개를 넣었습니다(참고 목업 v9).", n);
            }
        }
    }

    /** 질문 은행 견본. 분야는 코드 그룹 QUESTION_BANK_FIELD 의 처음 값(SW · AI · HW). 넣을 에이전트가 없으면 넣지 않는다. */
    private boolean seedQuestionBank() {
        String job = agentOf("CAREER", "JOB");
        String personality = agentOf("CAREER", "PERSONALITY");
        if (job == null || personality == null) {
            return false;
        }
        bank(job, "SW", "CS기초", "프로세스와 스레드의 차이를 설명하고, 스레드를 쓸 때 주의할 점을 말해 주세요.");
        bank(job, "SW", "CS기초", "해시 테이블의 충돌을 처리하는 방법을 비교해 주세요.");
        bank(job, "SW", "설계", "트래픽이 10배로 늘면 지금 설계에서 어디가 먼저 문제가 됩니까?");
        bank(job, "SW", "데이터베이스", "인덱스가 오히려 성능을 떨어뜨리는 경우를 설명해 주세요.");
        bank(job, "SW", "장애 대응", "가장 기억에 남는 장애와 그 뒤에 바꾼 것을 말해 주세요.");
        bank(job, "HW", "회로", "풀업 저항의 값을 정할 때 무엇을 고려합니까?");
        bank(job, "HW", "회로", "신호 반사가 생기는 이유와 줄이는 방법을 설명해 주세요.");
        bank(job, "HW", "검증", "오실로스코프로 타이밍 문제를 찾았던 경험을 말해 주세요.");
        bank(job, "HW", "설계", "전원 설계에서 디커플링 커패시터를 배치하는 기준은 무엇입니까?");
        bank(job, "AI", "기계학습", "과적합을 확인하는 방법과 줄이는 방법을 설명해 주세요.");
        bank(job, "AI", "기계학습", "정밀도와 재현율 가운데 무엇을 우선할지 어떻게 정합니까?");
        bank(job, "AI", "실험", "실험 결과가 재현되지 않을 때 무엇부터 확인합니까?");
        bank(job, "AI", "서빙", "모델 응답 시간을 줄였던 경험을 말해 주세요.");
        bank(personality, "SW", "협업", "팀에서 의견이 충돌했을 때 본인은 어떤 역할을 했습니까?");
        bank(personality, "SW", "협업", "함께 일하기 어려웠던 사람과 어떻게 일했습니까?");
        bank(personality, "HW", "책임감", "맡은 일을 기한 안에 못 끝낼 것 같았을 때 어떻게 했습니까?");
        bank(personality, "AI", "성장", "최근 1년 동안 새로 배운 것과 배운 방법을 말해 주세요.");
        bank(personality, "SW", "가치관", "일할 때 절대 타협하지 않는 원칙이 있습니까?");
        return true;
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

    /** 그 유형 · 면접 종류 코드의 첫 에이전트(지우지 않은 것) id. 없으면 null. */
    private String agentOf(String applicantType, String kindCode) {
        for (Agent a : agentRepository.findByApplicantTypeAndDeletedFalseOrderByIdAsc(applicantType)) {
            if (kindCode.equals(a.getCode())) {
                return a.getId();
            }
        }
        return null;
    }

    private void bank(String agentId, String field, String category, String text) {
        QuestionBankEntry entry = new QuestionBankEntry();
        entry.setAgentId(agentId);
        entry.setJobField(field);
        entry.setCategory(category);
        entry.setQuestionText(text);
        entry.stamp(AuditedRow.SYSTEM, Times.now());
        questionBankRepository.save(entry);
    }
}
