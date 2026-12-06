package com.interview.agentconfig;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;

import com.fasterxml.jackson.databind.JsonNode;
import com.interview.common.Times;
import com.interview.experienced.ExpInterviewSchedule;
import com.interview.experienced.ExpInterviewScheduleRepository;
import com.interview.experienced.ExpQuestionSet;
import com.interview.experienced.ExpQuestionSetRepository;
import com.interview.newgrad.NewGradQuestionSet;
import com.interview.newgrad.NewGradQuestionSetRepository;
import com.interview.support.ApiTestSupport;

/**
 * 면접 종류가 쓰인 곳(`docs/db-v2/20261204/agent-db.md` 2절 5번): 이 면접 종류로 질문 묶음을 만든 지원자 수(신입 + 경력)와
 * 경력 면접 일정 수를 읽을 때 센다. 쓰인 곳이 있으면 지우기 · 코드 바꾸기가 409 AGENT_IN_USE 다. 지운 줄은 세지 않는다.
 * 질문 묶음 · 면접 일정 줄은 repository 로 바로 넣고(지원자 없이, 결과 OK 라 만들기 작업이 집지 않는다) 끝나면 지운다.
 */
class AgentUsageTest extends ApiTestSupport {

    private static final String AGENTS = "/api/v1/agents";

    @Autowired
    private ExpQuestionSetRepository expSetRepository;
    @Autowired
    private NewGradQuestionSetRepository newGradSetRepository;
    @Autowired
    private ExpInterviewScheduleRepository scheduleRepository;

    private String admin;
    private final List<String> kinds = new ArrayList<String>();
    private final List<ExpQuestionSet> expSets = new ArrayList<ExpQuestionSet>();
    private final List<NewGradQuestionSet> newGradSets = new ArrayList<NewGradQuestionSet>();
    private final List<ExpInterviewSchedule> schedules = new ArrayList<ExpInterviewSchedule>();

    @BeforeEach
    void setUp() throws Exception {
        admin = login("E1001");
    }

    @AfterEach
    void cleanUp() throws Exception {
        expSetRepository.deleteAll(expSets);
        newGradSetRepository.deleteAll(newGradSets);
        scheduleRepository.deleteAll(schedules);
        for (String id : kinds) {
            api(HttpMethod.DELETE, admin, AGENTS + "/" + id, null);
        }
    }

    @Test
    void experiencedQuestionSetsAndSchedulesAreCountedAndBlockDeleteAndRecode() throws Exception {
        String kind = newKind("EXPERIENCED", "CAREER_PHD", "쓰인곳검증 경력", ",\"code\":\"T_USE1\"");
        assertThat(use(kind).get("any").asBoolean()).isFalse();

        // 지원자 둘의 묶음 셋(한 명은 둘: 다시 만든 것), 지운 묶음 하나, 맞춘 일정 둘, 지운 일정 하나
        expSet(kind, "USE-A", false);
        expSet(kind, "USE-A", false);
        expSet(kind, "USE-B", false);
        expSet(kind, "USE-C", true);
        schedule(kind, false);
        schedule(kind, false);
        schedule(kind, true);

        JsonNode use = use(kind);
        assertThat(use.get("applicants").asInt()).isEqualTo(2);
        assertThat(use.get("interviews").asInt()).isEqualTo(2);
        assertThat(use.get("bank").asInt()).isZero();
        assertThat(use.get("any").asBoolean()).isTrue();
        // 목록도 같은 수를 준다
        assertThat(listed(kind).get("use")).isEqualTo(use);

        Result delete = api(HttpMethod.DELETE, admin, AGENTS + "/" + kind, null).expect(409);
        assertThat(delete.json.get("code").asText()).isEqualTo("AGENT_IN_USE");
        assertThat(delete.json.get("message").asText())
                .isEqualTo("이 면접 종류로 만든 질문(2명) · 면접 일정(2건)이 있어 지울 수 없습니다. 대신 사용 여부를 N으로 바꿔 주세요.");
        assertThat(api(HttpMethod.PATCH, admin, AGENTS + "/" + kind, "{\"code\":\"T_USE1B\"}").expect(409).json.get("code").asText())
                .isEqualTo("AGENT_IN_USE");
        // 이름과 스위치는 바꿀 수 있다
        api(HttpMethod.PATCH, admin, AGENTS + "/" + kind, "{\"name\":\"쓰인곳검증 경력 둘\",\"enabled\":false}").expect(200);

        // 쓰인 곳이 없어지면 지울 수 있다
        expSetRepository.deleteAll(expSets);
        expSets.clear();
        assertThat(use(kind).get("applicants").asInt()).isZero();
        api(HttpMethod.DELETE, admin, AGENTS + "/" + kind, null).expect(409);
        scheduleRepository.deleteAll(schedules);
        schedules.clear();
        assertThat(use(kind).get("any").asBoolean()).isFalse();
        api(HttpMethod.DELETE, admin, AGENTS + "/" + kind, null).expect(200);
    }

    @Test
    void newGradQuestionSetsAreCountedPerSeasonAndBlockDelete() throws Exception {
        String type = null;
        for (JsonNode a : apiGet(admin, AGENTS).expect(200).json.get("items")) {
            if ("NEW_GRAD".equals(a.get("track").asText())) {
                type = a.get("applicantType").asText();
                break;
            }
        }
        String kind = newKind("NEW_GRAD", type, "쓰인곳검증 신입", "");

        // 같은 접수번호라도 시즌이 다르면 다른 지원자다. 지운 묶음은 세지 않는다
        newGradSet(kind, "USE-S1", "USE-1", false);
        newGradSet(kind, "USE-S1", "USE-1", false);
        newGradSet(kind, "USE-S2", "USE-1", false);
        newGradSet(kind, "USE-S2", "USE-2", true);

        JsonNode use = use(kind);
        assertThat(use.get("applicants").asInt()).isEqualTo(2);
        assertThat(use.get("interviews").asInt()).isZero();
        assertThat(listed(kind).get("use")).isEqualTo(use);

        Result delete = api(HttpMethod.DELETE, admin, AGENTS + "/" + kind, null).expect(409);
        assertThat(delete.json.get("code").asText()).isEqualTo("AGENT_IN_USE");
        assertThat(delete.json.get("message").asText()).isEqualTo("이 면접 종류로 만든 질문(2명)이 있어 지울 수 없습니다. 대신 사용 여부를 N으로 바꿔 주세요.");

        newGradSetRepository.deleteAll(newGradSets);
        newGradSets.clear();
        api(HttpMethod.DELETE, admin, AGENTS + "/" + kind, null).expect(200);
    }

    private JsonNode use(String kind) throws Exception {
        return apiGet(admin, AGENTS + "/" + kind).expect(200).json.get("use");
    }

    private JsonNode listed(String kind) throws Exception {
        for (JsonNode a : apiGet(admin, AGENTS).expect(200).json.get("items")) {
            if (kind.equals(a.get("id").asText())) {
                return a;
            }
        }
        throw new AssertionError("목록에 없습니다: " + kind);
    }

    private String newKind(String track, String applicantType, String name, String more) throws Exception {
        String id = api(HttpMethod.POST, admin, AGENTS,
                "{\"track\":\"" + track + "\",\"applicantType\":\"" + applicantType + "\",\"name\":\"" + name + "\"" + more + "}").expect(200).json.get("id")
                        .asText();
        kinds.add(id);
        return id;
    }

    private void expSet(String agentId, String applicantNo, boolean deleted) throws Exception {
        LocalDateTime now = Times.now();
        ExpQuestionSet s = new ExpQuestionSet();
        s.setAgentId(agentId);
        s.setApplicantNumber(applicantNo);
        s.setCreatorKind(ExpQuestionSet.CREATOR_INTERVIEWER);
        s.setInterviewerEmployeeNumber("E1002");
        s.setTargetQuestionCount(Integer.valueOf(3));
        s.setGenerationResult(ExpQuestionSet.OK);
        s.setLastAttemptedAt(now);
        s.setGeneratedAt(now);
        s.setCreationCause(ExpQuestionSet.CAUSE_MANUAL);
        s.stamp(AuditedRow.SYSTEM, now);
        if (deleted) {
            s.remove(AuditedRow.SYSTEM, now);
        }
        expSets.add(withoutForeignKeys(() -> expSetRepository.save(s)));
    }

    private void newGradSet(String agentId, String season, String applicantNo, boolean deleted) throws Exception {
        LocalDateTime now = Times.now();
        NewGradQuestionSet s = new NewGradQuestionSet();
        s.setRecruitmentId(season);
        s.setAgentId(agentId);
        s.setApplicantNumber(applicantNo);
        s.setCreatorKind(NewGradQuestionSet.CREATOR_INTERVIEWER);
        s.setInterviewerEmployeeNumber("E1002");
        s.setTargetQuestionCount(Integer.valueOf(3));
        s.setGenerationResult(NewGradQuestionSet.OK);
        s.setLastAttemptedAt(now);
        s.setGeneratedAt(now);
        s.setCreationCause(NewGradQuestionSet.CAUSE_MANUAL);
        s.stamp(AuditedRow.SYSTEM, now);
        if (deleted) {
            s.remove(AuditedRow.SYSTEM, now);
        }
        newGradSets.add(withoutForeignKeys(() -> newGradSetRepository.save(s)));
    }

    private void schedule(String agentId, boolean deleted) throws Exception {
        LocalDateTime now = Times.now();
        ExpInterviewSchedule s = new ExpInterviewSchedule();
        s.setScheduleNumber("USE-" + System.nanoTime());
        s.setApplicantNumber("USE-NONE");
        s.setInterviewKindCode("T_USE1");
        s.setStartAt(now.plusDays(30));
        s.setAgentId(agentId);
        s.setMatchStatus(ExpInterviewSchedule.MATCHED);
        s.stamp(AuditedRow.SYSTEM, now);
        if (deleted) {
            s.remove(AuditedRow.SYSTEM, now);
        }
        schedules.add(withoutForeignKeys(() -> scheduleRepository.save(s)));
    }
}
