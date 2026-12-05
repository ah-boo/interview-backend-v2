package com.interview.persona;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;

import com.fasterxml.jackson.databind.JsonNode;
import com.interview.agent.FakeAgentClient;
import com.interview.agent.dto.AgentDtos;
import com.interview.candidate.Candidate;
import com.interview.recruitment.Track;
import com.interview.support.FixtureTestSupport;

/**
 * 면접 페르소나(API 명세 2.12)와 면접에 고르기(2.5 의 PUT persona).
 * 페르소나 표는 모든 테스트가 함께 쓰므로, 테스트가 끝나면 테스트 전의 상태로 되돌린다(지움 표시한 줄도 실제로 지운다).
 */
class PersonaApiTest extends FixtureTestSupport {

    @Autowired
    private PersonaRepository personaRepository;

    @Autowired
    private FakeAgentClient fakeAgent;

    private String admin;

    /** 테스트 전의 페르소나 상태: id → 쓰는지. */
    private final Map<String, Boolean> before = new HashMap<String, Boolean>();

    /** 테스트 전에 이미 지움 표시였던 것(다른 테스트가 API 로 지운 줄). */
    private final java.util.Set<String> deletedBefore = new java.util.HashSet<String>();

    @BeforeEach
    void setUp() throws Exception {
        admin = login("E1001");
        before.clear();
        deletedBefore.clear();
        for (Persona p : personaRepository.findAll()) {
            before.put(p.getId(), Boolean.valueOf(p.isEnabled()));
            if (p.isDeleted()) {
                deletedBefore.add(p.getId());
            }
        }
    }

    /** 테스트가 만든 페르소나는 지우고, 원래 있던 것은 쓰는지를 테스트 전의 값으로 되돌린다. */
    @AfterEach
    void restoreBefore() {
        fakeAgent.holdBriefingsOf(null, null);
        for (Persona p : personaRepository.findAll()) {
            Boolean enabled = before.get(p.getId());
            if (enabled == null) {
                personaRepository.delete(p);
            } else {
                p.setEnabled(enabled);
                p.setDeleted(deletedBefore.contains(p.getId()));
                personaRepository.save(p);
            }
        }
    }

    /** 필수 칸을 모두 채운 본문. */
    public static String body(String name, String tone) {
        return "{\"name\":\"" + name + "\",\"tone\":\"" + tone + "\",\"description\":\"사례를 끝까지 확인합니다.\","
                + "\"interviewStyle\":\"실제 사례를 묻고 빠진 단계를 다시 묻는다.\"}";
    }

    @Test
    void defaultsAreSeededInOrder() throws Exception {
        JsonNode items = apiGet(login("E1002"), "/api/v1/personas").expect(200).json.get("items");
        assertThat(items).hasSize(5);
        String[] names = { "전통형", "행동 탐색형", "상황 가정형", "기술 심층형", "컬처핏형" };
        String[] tones = { "NAVY", "GREEN", "GRAY", "NAVY", "GREEN" };
        for (int n = 0; n < names.length; n++) {
            JsonNode p = items.get(n);
            assertThat(p.get("name").asText()).isEqualTo(names[n]);
            assertThat(p.get("tone").asText()).isEqualTo(tones[n]);
            assertThat(p.get("enabled").asBoolean()).isTrue();
            assertThat(p.get("description").asText()).isNotEmpty();
            assertThat(p.get("interviewStyle").asText()).isNotEmpty();
            assertThat(p.get("followUpGuide").asText()).isNotEmpty();
            assertThat(p.get("guard").asText()).isNotEmpty();
            assertThat(p.has("recommended")).isFalse();
            assertThat(p.has("questionType")).isFalse();
        }
        assertThat(items.get(1).get("questionLength").asText()).isEqualTo("LONG");
        assertThat(items.get(1).get("guard").asText()).isEqualTo("가정이 아니라 실제로 있었던 일만 묻는다.");
    }

    @Test
    void badgeColorsAreTheFixedTen() throws Exception {
        api(HttpMethod.GET, login("E1002"), "/api/v1/admin/personas/badge-colors", null).expect(403);
        JsonNode colors = apiGet(admin, "/api/v1/admin/personas/badge-colors").expect(200).json;
        assertThat(colors.get("items")).hasSize(10);
        assertThat(colors.get("items").get(0).get("code").asText()).isEqualTo("NAVY");
        assertThat(colors.get("items").get(0).get("name").asText()).isEqualTo("남색");
        assertThat(colors.get("items").get(9).get("code").asText()).isEqualTo("SLATE");
        // 다음 색은 지금 페르소나 수 번째(열을 넘으면 처음부터)
        int count = apiGet(admin, "/api/v1/personas").expect(200).json.get("items").size();
        assertThat(colors.get("next").asText()).isEqualTo(colors.get("items").get(count % 10).get("code").asText());
    }

    @Test
    void adminManagesPersonasByTheRules() throws Exception {
        // 관리자만 만들 수 있다.
        api(HttpMethod.POST, login("E1002"), "/api/v1/admin/personas", body("면접관이 만든 것", "NAVY")).expect(403);

        // 필수 칸과 길이, 색
        assertCode(api(HttpMethod.POST, admin, "/api/v1/admin/personas", "{\"description\":\"이름 없음\"}"), 400, "PERSONA_NAME_REQUIRED");
        assertCode(api(HttpMethod.POST, admin, "/api/v1/admin/personas", "{\"name\":\"  \"}"), 400, "PERSONA_NAME_REQUIRED");
        assertCode(api(HttpMethod.POST, admin, "/api/v1/admin/personas", "{\"name\":\"설명 없음\",\"tone\":\"NAVY\"}"), 400,
                "PERSONA_DESCRIPTION_REQUIRED");
        assertCode(api(HttpMethod.POST, admin, "/api/v1/admin/personas", "{\"name\":\"스타일 없음\",\"tone\":\"NAVY\",\"description\":\"설명\"}"),
                400, "PERSONA_STYLE_REQUIRED");
        assertCode(api(HttpMethod.POST, admin, "/api/v1/admin/personas", body("이름이스무자를넘는아주아주긴페르소나이름입니다", "NAVY")), 400,
                "TEXT_TOO_LONG");
        assertCode(api(HttpMethod.POST, admin, "/api/v1/admin/personas", body("색이 이상함", "purple")), 400, "BADGE_COLOR_INVALID");
        assertCode(api(HttpMethod.POST, admin, "/api/v1/admin/personas", body("색이 없음", "")), 400, "BADGE_COLOR_INVALID");

        // 만들기: enabled 를 보내지 않으면 true, 질문 길이를 보내지 않으면 MEDIUM. 만든 사람의 사번을 남긴다.
        JsonNode created = api(HttpMethod.POST, admin, "/api/v1/admin/personas", body("사례 검증형", "TEAL")).expect(200).json;
        String customId = created.get("id").asText();
        assertThat(customId).matches("PSN[0-9]{16}"); // PSN + 날짜 8자리 + 번호 8자리
        assertThat(created.get("enabled").asBoolean()).isTrue();
        assertThat(created.get("tone").asText()).isEqualTo("TEAL");
        assertThat(created.get("questionLength").asText()).isEqualTo("MEDIUM");
        assertThat(created.get("guard").isNull()).isTrue();
        assertThat(personaRepository.findById(customId).get().getCreatedBy()).isEqualTo("E1001");
        JsonNode list = apiGet(admin, "/api/v1/personas").expect(200).json.get("items");
        assertThat(list.get(list.size() - 1).get("id").asText()).isEqualTo(customId); // 만든 순서

        // 이름 중복
        assertCode(api(HttpMethod.POST, admin, "/api/v1/admin/personas", body("사례 검증형", "NAVY")), 409, "PERSONA_NAME_TAKEN");
        assertCode(api(HttpMethod.PATCH, admin, "/api/v1/admin/personas/" + customId, body("전통형", "NAVY")), 409, "PERSONA_NAME_TAKEN");

        // 고치기: name 을 보내면 모든 칸을 바꾼다. 자기 이름을 그대로 보내는 것은 중복이 아니다. 색을 빼면 그대로.
        JsonNode patched = api(HttpMethod.PATCH, admin, "/api/v1/admin/personas/" + customId,
                "{\"name\":\"사례 검증형\",\"description\":\"고친 설명\",\"interviewStyle\":\"고친 스타일\",\"questionLength\":\"SHORT\","
                        + "\"guard\":\"없는 사례를 지어내게 하지 않는다.\"}").expect(200).json;
        assertThat(patched.get("tone").asText()).isEqualTo("TEAL");
        assertThat(patched.get("description").asText()).isEqualTo("고친 설명");
        assertThat(patched.get("questionLength").asText()).isEqualTo("SHORT");
        assertThat(patched.get("guard").asText()).isEqualTo("없는 사례를 지어내게 하지 않는다.");
        assertThat(personaRepository.findById(customId).get().getUpdatedBy()).isEqualTo("E1001");
        assertThat(api(HttpMethod.PATCH, admin, "/api/v1/admin/personas/" + customId, body("사례 검증형", "PLUM")).expect(200).json
                .get("tone").asText()).isEqualTo("PLUM");
        assertCode(api(HttpMethod.PATCH, admin, "/api/v1/admin/personas/" + customId, "{\"name\":\"\"}"), 400, "PERSONA_NAME_REQUIRED");

        // enabled 만 보내면 사용만 바뀐다.
        JsonNode disabled = api(HttpMethod.PATCH, admin, "/api/v1/admin/personas/" + customId, "{\"enabled\":false}").expect(200).json;
        assertThat(disabled.get("enabled").asBoolean()).isFalse();
        assertThat(disabled.get("description").asText()).isEqualTo("사례를 끝까지 확인합니다.");

        // 없는 것은 404. 어느 페르소나든(꺼진 것도) 지울 수 있다.
        assertCode(api(HttpMethod.DELETE, admin, "/api/v1/admin/personas/PSN0000000000000000", null), 404, "PERSONA_NOT_FOUND");
        api(HttpMethod.PATCH, admin, "/api/v1/admin/personas/PSN0000000000000000", "{\"enabled\":true}").expect(404);
        api(HttpMethod.DELETE, admin, "/api/v1/admin/personas/" + customId, null).expect(204);
        assertThat(apiGet(admin, "/api/v1/personas").expect(200).json.get("items")).hasSize(5);
    }

    @Test
    void interviewerChoosesPersonaForAnInterview() throws Exception {
        String jobTitle = "페르소나검증직무";
        long recruitmentId = newRecruitment(admin, Track.EXPERIENCED, jobTitle);
        Candidate candidate = newCandidate(recruitmentId, Track.EXPERIENCED, "PERSONA-1", jobTitle, null);
        final long interviewId = newInterview(admin, candidate.getId(), "JOB", "E1002");
        String url = "/api/v1/interviews/" + interviewId + "/persona";
        JsonNode list = apiGet(admin, "/api/v1/personas").expect(200).json.get("items");
        String depthId = list.get(0).get("id").asText();      // 전통형(기본 선택)
        String starId = list.get(1).get("id").asText();       // 행동 탐색형
        String standardId = list.get(3).get("id").asText();   // 기술 심층형

        // 고르지 않았으면 기본 선택: 쓰는 것 가운데 만든 순서가 가장 앞선 것
        JsonNode persona = apiGet(admin, "/api/v1/interviews/" + interviewId).expect(200).json.get("persona");
        assertThat(persona.get("id").asText()).isEqualTo(depthId);
        assertThat(persona.get("name").asText()).isEqualTo("전통형");
        assertThat(persona.get("tone").asText()).isEqualTo("NAVY");
        assertThat(persona.has("questionType")).isFalse();

        // 사전 리포트를 먼저 만든다(기본 선택의 페르소나가 Agent 로 간다).
        fakeAgent.clearRecorded();
        generateBriefing(admin, interviewId);
        assertThat(lastBriefingRequest(jobTitle).getPersona().getName()).isEqualTo("전통형");

        // 권한과 입력 검사
        api(HttpMethod.PUT, login("E1005"), url, "{\"personaId\":\"" + starId + "\"}").expect(403);
        api(HttpMethod.PUT, admin, url, "{}").expect(400);
        assertThat(api(HttpMethod.PUT, admin, url, "{\"personaId\":\"PSN0000000000000000\"}").expect(404).json.get("code").asText())
                .isEqualTo("PERSONA_NOT_FOUND");
        api(HttpMethod.PATCH, admin, "/api/v1/admin/personas/" + standardId, "{\"enabled\":false}").expect(200);
        assertThat(api(HttpMethod.PUT, admin, url, "{\"personaId\":\"" + standardId + "\"}").expect(400).json.get("code").asText())
                .isEqualTo("PERSONA_NOT_AVAILABLE");
        api(HttpMethod.PATCH, admin, "/api/v1/admin/personas/" + standardId, "{\"enabled\":true}").expect(200);

        // 기본 선택과 같은 것을 고르면 사전 리포트를 다시 만들지 않는다.
        String interviewer = login("E1002");
        assertThat(api(HttpMethod.PUT, interviewer, url, "{\"personaId\":\"" + depthId + "\"}").expect(200).json.get("persona").get("id").asText()).isEqualTo(depthId);
        assertThat(briefingJobCount(interviewId)).isEqualTo(1);

        // 다른 것을 고르면 응답은 Interview 이고, 사전 리포트를 새 페르소나로 다시 만든다.
        JsonNode chosen = api(HttpMethod.PUT, interviewer, url, "{\"personaId\":\"" + starId + "\"}").expect(200).json;
        assertThat(chosen.get("id").asLong()).isEqualTo(interviewId);
        assertThat(chosen.get("persona").get("name").asText()).isEqualTo("행동 탐색형");
        assertThat(briefingJobCount(interviewId)).isEqualTo(2);
        await("페르소나를 바꾼 뒤의 브리핑", () -> {
            for (JsonNode job : apiGet(admin, "/api/v1/interviews/" + interviewId + "/jobs").json.get("items")) {
                if (!"SUCCEEDED".equals(job.get("status").asText())) {
                    return false;
                }
            }
            return true;
        });
        AgentDtos.PersonaPart sent = lastBriefingRequest(jobTitle).getPersona();
        assertThat(sent.getName()).isEqualTo("행동 탐색형");
        assertThat(sent.getInterviewStyle()).startsWith("질문 주제를 실제로 있었던 사례로 바꿔 묻고");
        assertThat(sent.getQuestionLength()).isEqualTo("LONG");
        assertThat(sent.getFollowUpGuide()).contains("본인이 한 행동을 다시 묻는다");
        assertThat(sent.getGuard()).isEqualTo("가정이 아니라 실제로 있었던 일만 묻는다.");
        assertThat(sent.getDescription()).isNotEmpty();

        // 고른 페르소나가 꺼지면 기본 선택을 따른다.
        api(HttpMethod.PATCH, admin, "/api/v1/admin/personas/" + starId, "{\"enabled\":false}").expect(200);
        assertThat(apiGet(admin, "/api/v1/interviews/" + interviewId).expect(200).json.get("persona").get("id").asText())
                .isEqualTo(depthId);

        // 방이 LIVE 면 꺼졌어도 고른 것을 그대로 보여 주고, 바꿀 수 없다. Agent 가 읽는 방 context 에도 실린다.
        long roomId = api(HttpMethod.POST, interviewer, "/api/v1/interviews/" + interviewId + "/room", null).expect(200).json
                .get("id").asLong();
        // 면접은 면접일에만 시작할 수 있으므로 일정을 오늘로 잡는다.
        scheduleToday(admin, interviewId);
        api(HttpMethod.POST, interviewer, "/api/v1/rooms/" + roomId + "/start", null).expect(200);
        assertThat(apiGet(admin, "/api/v1/interviews/" + interviewId).expect(200).json.get("persona").get("id").asText())
                .isEqualTo(starId);
        assertThat(api(HttpMethod.PUT, interviewer, url, "{\"personaId\":\"" + depthId + "\"}").expect(409).json.get("code").asText())
                .isEqualTo("PERSONA_LOCKED");
        JsonNode context = internal(HttpMethod.GET, "/internal/v1/rooms/" + roomId + "/context", null).expect(200).json;
        assertThat(context.get("persona").get("name").asText()).isEqualTo("행동 탐색형");
        assertThat(context.get("persona").get("interviewStyle").asText()).isNotEmpty();
        assertThat(context.get("persona").has("tone")).isFalse();
        assertThat(context.get("persona").get("guard").asText()).isNotEmpty();
        assertThat(context.get("persona").has("id")).isFalse();
        assertThat(context.toString()).doesNotContain(candidate.getName()).doesNotContain(candidate.getApplicantNo());
    }

    @Test
    void briefingIsMadeOnceMoreWhenPersonaChangesWhileItIsRunning() throws Exception {
        final String jobTitle = "페르소나경합직무";
        long recruitmentId = newRecruitment(admin, Track.EXPERIENCED, jobTitle);
        Candidate candidate = newCandidate(recruitmentId, Track.EXPERIENCED, "PERSONA-3", jobTitle, null);
        final long interviewId = newInterview(admin, candidate.getId(), "JOB");
        JsonNode list = apiGet(admin, "/api/v1/personas").expect(200).json.get("items");
        String starId = list.get(1).get("id").asText(); // 행동 탐색형

        // 브리핑 작업을 Agent 호출에서 붙잡아 "도는 중"으로 만든다(요청은 기본 선택인 전통형으로 이미 만들어졌다).
        CountDownLatch release = new CountDownLatch(1);
        fakeAgent.clearRecorded();
        fakeAgent.holdBriefingsOf(jobTitle, release);
        try {
            final long jobId = api(HttpMethod.POST, admin, "/api/v1/interviews/" + interviewId + "/briefing/generate", null)
                    .expect(202).json.get("jobId").asLong();
            await("브리핑 작업이 Agent 를 부름", () -> "RUNNING".equals(apiGet(admin, "/api/v1/ai-jobs/" + jobId).json.path("status").asText())
                    && briefingRequests(jobTitle).size() == 1);

            // 도는 중에 페르소나를 바꾼다: 오류가 아니고, 새 작업을 접수하지도 않는다.
            assertThat(api(HttpMethod.PUT, admin, "/api/v1/interviews/" + interviewId + "/persona", "{\"personaId\":\"" + starId + "\"}")
                    .expect(200).json.get("persona").get("name").asText()).isEqualTo("행동 탐색형");
            assertThat(briefingJobCount(interviewId)).isEqualTo(1);
        } finally {
            release.countDown();
            fakeAgent.holdBriefingsOf(null, null);
        }

        // 그 작업이 끝나면, 시작할 때의 페르소나와 지금의 페르소나가 다르므로 한 번 더 만든다.
        await("바뀐 페르소나로 다시 만든 브리핑", () -> briefingJobCount(interviewId) == 2 && allJobsSucceeded(interviewId));
        List<AgentDtos.BriefingRequest> sent = briefingRequests(jobTitle);
        assertThat(sent).hasSize(2);
        assertThat(sent.get(0).getPersona().getName()).isEqualTo("전통형");
        assertThat(sent.get(1).getPersona().getName()).isEqualTo("행동 탐색형");

        // 두 번째 작업은 지금의 페르소나로 만들었으므로 더 반복하지 않는다.
        Thread.sleep(500L);
        assertThat(briefingJobCount(interviewId)).isEqualTo(2);
        assertThat(briefingRequests(jobTitle)).hasSize(2);
    }

    @Test
    void interviewHasNoPersonaWhenNoneIsEnabled() throws Exception {
        long recruitmentId = newRecruitment(admin, Track.EXPERIENCED, "페르소나없음직무");
        Candidate candidate = newCandidate(recruitmentId, Track.EXPERIENCED, "PERSONA-2", "페르소나없음직무", null);
        long interviewId = newInterview(admin, candidate.getId(), "JOB");

        // 첫 페르소나를 끄면 쓰는 것 가운데 가장 앞선 것
        List<Persona> all = personaRepository.findByDeletedFalseOrderByCreatedAtAscIdAsc();
        api(HttpMethod.PATCH, admin, "/api/v1/admin/personas/" + all.get(0).getId(), "{\"enabled\":false}").expect(200);
        assertThat(apiGet(admin, "/api/v1/interviews/" + interviewId).expect(200).json.get("persona").get("name").asText())
                .isEqualTo("행동 탐색형");

        // 쓰는 것이 하나도 없으면 null
        all = personaRepository.findByDeletedFalseOrderByCreatedAtAscIdAsc();
        for (Persona p : new ArrayList<Persona>(all)) {
            p.setEnabled(false);
            personaRepository.save(p);
        }
        assertThat(apiGet(admin, "/api/v1/interviews/" + interviewId).expect(200).json.get("persona").isNull()).isTrue();
    }

    private static void assertCode(Result result, int status, String code) {
        assertThat(result.expect(status).json.get("code").asText()).isEqualTo(code);
    }

    private int briefingJobCount(long interviewId) throws Exception {
        int count = 0;
        for (JsonNode job : apiGet(admin, "/api/v1/interviews/" + interviewId + "/jobs").expect(200).json.get("items")) {
            if ("BRIEFING".equals(job.get("type").asText())) {
                count++;
            }
        }
        return count;
    }

    private boolean allJobsSucceeded(long interviewId) throws Exception {
        for (JsonNode job : apiGet(admin, "/api/v1/interviews/" + interviewId + "/jobs").expect(200).json.get("items")) {
            if (!"SUCCEEDED".equals(job.get("status").asText())) {
                return false;
            }
        }
        return true;
    }

    private List<AgentDtos.BriefingRequest> briefingRequests(String jobTitle) {
        List<AgentDtos.BriefingRequest> found = new ArrayList<AgentDtos.BriefingRequest>();
        for (Object request : fakeAgent.getRecorded()) {
            if (request instanceof AgentDtos.BriefingRequest && jobTitle.equals(((AgentDtos.BriefingRequest) request).getJobTitle())) {
                found.add((AgentDtos.BriefingRequest) request);
            }
        }
        return found;
    }

    private AgentDtos.BriefingRequest lastBriefingRequest(String jobTitle) {
        AgentDtos.BriefingRequest found = null;
        for (Object request : fakeAgent.getRecorded()) {
            if (request instanceof AgentDtos.BriefingRequest && jobTitle.equals(((AgentDtos.BriefingRequest) request).getJobTitle())) {
                found = (AgentDtos.BriefingRequest) request;
            }
        }
        assertThat(found).as("Fake Agent 가 받은 브리핑 요청").isNotNull();
        return found;
    }
}
