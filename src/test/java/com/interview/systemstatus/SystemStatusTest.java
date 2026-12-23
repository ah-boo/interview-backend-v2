package com.interview.systemstatus;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.fasterxml.jackson.databind.JsonNode;
import com.interview.agent.FakeAgentClient;
import com.interview.agent.dto.AgentDtos;
import com.interview.agentconfig.entity.AuditedRow;
import com.interview.common.Times;
import com.interview.experienced.report.entity.ExpInterviewReport;
import com.interview.experienced.report.repository.ExpInterviewReportRepository;
import com.interview.experienced.room.entity.ExpInterviewSession;
import com.interview.experienced.room.repository.ExpInterviewSessionRepository;
import com.interview.support.ApiTestSupport;
import com.interview.systemstatus.service.SystemStatusService;

/**
 * 시스템 상태(API 명세 2.13)의 모양과 서비스 상태 규칙.
 * 대기열 · 기다리는 시간은 경력 AI 리포트(ITV_EXP_INTV_RPT), 일별 면접 방 수는 경력 면접 방(ITV_EXP_INTV_SESS)의 시작 시각을 읽는다.
 */
class SystemStatusTest extends ApiTestSupport {

    @Autowired
    private FakeAgentClient fakeAgent;

    @Autowired
    private ExpInterviewReportRepository reportRepository;

    @Autowired
    private ExpInterviewSessionRepository sessionRepository;

    private final List<String> createdReports = new ArrayList<String>();

    @Autowired
    private SystemStatusService systemStatusService;

    @AfterEach
    void restore() {
        fakeAgent.setFakeHealth(null);
        systemStatusService.invalidate();
        for (String id : createdReports) {
            reportRepository.deleteById(id);
        }
        createdReports.clear();
    }

    @Test
    void statusHasServicesWaitsQueueAndDailySessions() throws Exception {
        apiGet(null, "/api/v1/system/status").expect(401);
        String interviewer = login("E1002"); // 로그인한 사용자 모두

        // 대기열과 기다리는 시간에 잡힐 리포트 줄, 오늘 시작한 방을 하나씩 넣는다(다른 테스트의 데이터와 섞이므로 "이상"으로 확인한다).
        // 기다림은 다음 시도가 먼 RETRY, 하는 중은 방금 시작한 RUNNING 으로 넣어 리포트 작업이 집지 않게 한다.
        report("RETRY", 0);
        report("RUNNING", 0);
        report("SUCCEEDED", 40);
        ExpInterviewSession room = new ExpInterviewSession();
        room.setInterviewId("SST-" + (System.nanoTime() % 100000000L));
        room.setSessionStatus(ExpInterviewSession.LIVE);
        room.setStartedAt(Times.now());
        room.setStartedBy("E1002");
        room.stamp(AuditedRow.SYSTEM, Times.now());
        // 면접 일정 없이 방 줄만 넣는다(집계만 본다)
        final ExpInterviewSession bare = room;
        room = withoutForeignKeys(() -> sessionRepository.save(bare));

        JsonNode body;
        try {
            systemStatusService.invalidate(); // 다른 테스트가 방금 만든 응답을 기억하고 있을 수 있다
            body = apiGet(interviewer, "/api/v1/system/status").expect(200).json;
        } finally {
            sessionRepository.delete(room);
        }
        assertThat(body.get("checkedAt").asText()).isNotEmpty();

        // services: 정해진 다섯 가지, 이 순서. Fake Agent 는 OK 이고 llmStatus·sttStatus 가 없으므로 STT·LLM 은 AGENT 를 따른다.
        String[] keys = { "BACKEND", "DB", "AGENT", "STT", "LLM" };
        assertThat(body.get("services")).hasSize(keys.length);
        for (int n = 0; n < keys.length; n++) {
            JsonNode s = body.get("services").get(n);
            assertThat(s.get("key").asText()).isEqualTo(keys[n]);
            assertThat(s.get("name").asText()).isNotEmpty();
            assertThat(s.get("detail").asText()).isNotEmpty();
            assertThat(s.get("status").asText()).isEqualTo("OK");
            assertThat(s.get("note").asText()).isEmpty();
        }

        // queue: AI 리포트 한 줄(사전 리포트 · 질문 만들기는 신입 · 경력이 스스로 돌려 여기에 없다)
        Map<String, JsonNode> queue = byKey(body.get("queue"));
        assertThat(queue.keySet()).containsExactly("REPORT");
        assertThat(queue.get("REPORT").get("label").asText()).isEqualTo("AI 리포트");
        assertThat(queue.get("REPORT").get("waiting").asInt()).isGreaterThanOrEqualTo(1);
        assertThat(queue.get("REPORT").get("running").asInt()).isGreaterThanOrEqualTo(1);

        // waits: 다 만든 리포트가 있으면 한 줄. 방금 넣은 45초짜리가 가장 최근이라 최근 5건 평균이 0 보다 크다.
        Map<String, JsonNode> waits = byKey(body.get("waits"));
        assertThat(waits.keySet()).containsExactly("REPORT");
        JsonNode wait = waits.get("REPORT");
        assertThat(wait.get("label").asText()).isEqualTo("AI 리포트 만들기");
        assertThat(wait.get("seconds").asInt()).isGreaterThan(0);
        assertThat(wait.get("usual").asInt()).isGreaterThanOrEqualTo(0);

        // dailySessions: 오늘을 포함한 7일, 날짜 오름차순
        JsonNode days = body.get("dailySessions");
        assertThat(days).hasSize(7);
        assertThat(days.get(6).get("date").asText()).isEqualTo(Times.today().toString());
        assertThat(days.get(0).get("date").asText()).isEqualTo(Times.today().minusDays(6).toString());
        assertThat(days.get(6).get("count").asInt()).isGreaterThanOrEqualTo(1);
    }

    @Test
    void sttAndLlmFollowAgentHealth() throws Exception {
        String admin = login("E1001");

        // Agent 가 llmStatus·sttStatus 를 주면 그 값을 쓴다.
        fakeAgent.setFakeHealth(new AgentDtos.Health("UP", "DEGRADED", "OK"));
        systemStatusService.invalidate();
        Map<String, JsonNode> services = byKey(apiGet(admin, "/api/v1/system/status").expect(200).json.get("services"));
        assertThat(services.get("AGENT").get("status").asText()).isEqualTo("OK");
        assertThat(services.get("STT").get("status").asText()).isEqualTo("OK");
        assertThat(services.get("LLM").get("status").asText()).isEqualTo("DEGRADED");
        assertThat(services.get("LLM").get("note").asText()).isNotEmpty();

        // Agent 에 닿지 못하면 AGENT·STT·LLM 이 DOWN 이고, 백엔드와 DB 는 그대로다.
        fakeAgent.setFakeHealth(new AgentDtos.Health("DOWN", null, null));
        // 응답은 5초 동안 기억한다: 바로 다시 물으면 방금 만든 것이 그대로 온다.
        JsonNode remembered = apiGet(admin, "/api/v1/system/status").expect(200).json;
        assertThat(byKey(remembered.get("services")).get("LLM").get("status").asText()).isEqualTo("DEGRADED");
        systemStatusService.invalidate();
        services = byKey(apiGet(admin, "/api/v1/system/status").expect(200).json.get("services"));
        assertThat(services.get("BACKEND").get("status").asText()).isEqualTo("OK");
        assertThat(services.get("DB").get("status").asText()).isEqualTo("OK");
        assertThat(services.get("AGENT").get("status").asText()).isEqualTo("DOWN");
        assertThat(services.get("AGENT").get("note").asText()).isNotEmpty();
        assertThat(services.get("STT").get("status").asText()).isEqualTo("DOWN");
        assertThat(services.get("LLM").get("status").asText()).isEqualTo("DOWN");
    }

    /** 경력 AI 리포트 줄 하나. 면접 키는 지어낸 값이다(집계는 면접을 따지지 않는다). */
    private void report(String status, int tookSeconds) throws Exception {
        LocalDateTime now = Times.now();
        ExpInterviewReport r = new ExpInterviewReport();
        r.setInterviewId("SST" + (System.nanoTime() % 100000000000L));
        r.setReportStatus(status);
        r.stamp(AuditedRow.SYSTEM, now.minusSeconds(tookSeconds));
        r.setFresh(true);
        if ("RETRY".equals(status)) {
            r.setAttemptCount(Integer.valueOf(1));
            r.setLastAttemptedAt(now);
            r.setNextAttemptAt(now.plusDays(1));
        } else if ("RUNNING".equals(status)) {
            r.setAttemptCount(Integer.valueOf(1));
            r.setLastAttemptedAt(now);
        } else {
            r.setAttemptCount(Integer.valueOf(1));
            r.setLastAttemptedAt(now.minusSeconds(tookSeconds));
            // 가장 최근에 다 만든 리포트로 잡히게 조금 뒤의 시각을 넣는다.
            r.setGeneratedAt(now.plusSeconds(5));
        }
        // 면접 일정 없이 리포트 줄만 넣는다(집계만 본다)
        final ExpInterviewReport row = r;
        createdReports.add(withoutForeignKeys(() -> reportRepository.save(row)).getInterviewId());
    }

    private static Map<String, JsonNode> byKey(JsonNode items) {
        Map<String, JsonNode> map = new HashMap<String, JsonNode>();
        for (JsonNode item : items) {
            map.put(item.get("key").asText(), item);
        }
        return map;
    }
}
