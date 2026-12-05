package com.interview.persona;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;

import com.fasterxml.jackson.databind.JsonNode;
import com.interview.candidate.Candidate;
import com.interview.common.Times;
import com.interview.myquestion.MyQuestionSet;
import com.interview.myquestion.MyQuestionSetRepository;
import com.interview.recruitment.Track;
import com.interview.support.FixtureTestSupport;

/**
 * 시작했거나 끝난 면접(방이 LIVE · ENDED)이 고른 페르소나는 지울 수 없다(2026-11-29 검토).
 * 끄는 것은 그런 면접에 고른 것이 그대로 남지만, 지우면 기본 선택으로 바뀌어 버린다.
 * 테스트가 만든 페르소나는 끝나면 지운다.
 */
class PersonaDeleteGuardTest extends FixtureTestSupport {

    @Autowired
    private PersonaRepository personaRepository;

    @Autowired
    private MyQuestionSetRepository myQuestionSetRepository;

    private String admin;
    private final List<String> createdPersonas = new ArrayList<String>();

    @BeforeEach
    void setUp() throws Exception {
        admin = login("E1001");
    }

    /** API 로는 지울 수 없게 된 것도 있으므로 repository 로 지운다. */
    @AfterEach
    void cleanUp() {
        for (String id : createdPersonas) {
            if (personaRepository.existsById(id)) {
                personaRepository.deleteById(id);
            }
        }
        createdPersonas.clear();
    }

    @Test
    void personaChosenByStartedInterviewCannotBeDeleted() throws Exception {
        String jobTitle = "페르소나지우기직무";
        long recruitmentId = newRecruitment(admin, Track.EXPERIENCED, jobTitle);
        String used = newPersona("지우기검증 시작한 면접");
        String waiting = newPersona("지우기검증 시작 전 면접");

        // 시작 전인 면접이 고른 페르소나는 지울 수 있다(끄는 것과 같은 기준: 그 면접은 기본 선택을 따르게 된다).
        Candidate before = newCandidate(recruitmentId, Track.EXPERIENCED, "PERSONA-DEL-1", jobTitle, null);
        long waitingInterview = newInterview(admin, before.getId(), "JOB", "E1002");
        api(HttpMethod.PUT, admin, "/api/v1/interviews/" + waitingInterview + "/persona", "{\"personaId\":\"" + waiting + "\"}").expect(200);
        api(HttpMethod.DELETE, admin, "/api/v1/admin/personas/" + waiting, null).expect(204);

        // 면접을 시작하면(방 LIVE) 그 면접이 고른 페르소나는 지울 수 없다.
        Candidate started = newCandidate(recruitmentId, Track.EXPERIENCED, "PERSONA-DEL-2", jobTitle, null);
        long interviewId = newInterview(admin, started.getId(), "JOB", "E1002");
        String interviewer = login("E1002");
        api(HttpMethod.PUT, interviewer, "/api/v1/interviews/" + interviewId + "/persona", "{\"personaId\":\"" + used + "\"}").expect(200);
        long roomId = api(HttpMethod.POST, interviewer, "/api/v1/interviews/" + interviewId + "/room", null).expect(200).json
                .get("id").asLong();
        scheduleToday(admin, interviewId);
        api(HttpMethod.POST, interviewer, "/api/v1/rooms/" + roomId + "/start", null).expect(200);

        Result blocked = api(HttpMethod.DELETE, admin, "/api/v1/admin/personas/" + used, null).expect(409);
        assertThat(blocked.json.get("code").asText()).isEqualTo("PERSONA_IN_USE");
        assertThat(blocked.json.get("message").asText())
                .isEqualTo("이 페르소나를 고른 면접이 시작됐거나 끝나서 지울 수 없습니다. 쓰지 않으려면 꺼 주세요.");
        // 지워지지 않았고, 그 면접은 고른 페르소나를 그대로 쓴다.
        assertThat(personaRepository.existsById(used)).isTrue();
        assertThat(apiGet(admin, "/api/v1/interviews/" + interviewId).expect(200).json.get("persona").get("id").asText())
                .isEqualTo(used);

        // 끄는 것은 된다. 꺼도 그 면접에는 그대로 남는다.
        api(HttpMethod.PATCH, admin, "/api/v1/admin/personas/" + used, "{\"enabled\":false}").expect(200);
        assertThat(apiGet(admin, "/api/v1/interviews/" + interviewId).expect(200).json.get("persona").get("id").asText())
                .isEqualTo(used);
        // 꺼 둔 뒤에도 지울 수는 없다.
        api(HttpMethod.DELETE, admin, "/api/v1/admin/personas/" + used, null).expect(409);
    }

    /** 면접위원이 이 페르소나로 다시 만든 질문이 있으면 지울 수 없다(새 구상 `persona-db.md` 2절 3번). 끄는 것은 된다. */
    @Test
    void personaUsedForRegeneratedQuestionsCannotBeDeleted() throws Exception {
        String used = newPersona("지우기검증 다시 만든 질문");
        MyQuestionSet set = new MyQuestionSet();
        long unique = 900000000L + System.nanoTime() % 90000000L;
        set.setInterviewId(Long.valueOf(unique));
        set.setUserId(Long.valueOf(unique));
        set.setPersonaId(used);
        set.setRound(1);
        set.setCreatedAt(Times.now());
        set = myQuestionSetRepository.save(set);
        try {
            Result blocked = api(HttpMethod.DELETE, admin, "/api/v1/admin/personas/" + used, null).expect(409);
            assertThat(blocked.json.get("code").asText()).isEqualTo("PERSONA_IN_USE");
            assertThat(blocked.json.get("message").asText()).contains("만든 질문", "사용을 꺼 주세요");
            api(HttpMethod.PATCH, admin, "/api/v1/admin/personas/" + used, "{\"enabled\":false}").expect(200);
            assertThat(personaRepository.existsById(used)).isTrue();
        } finally {
            myQuestionSetRepository.delete(set);
        }
        api(HttpMethod.DELETE, admin, "/api/v1/admin/personas/" + used, null).expect(204);
    }

    private String newPersona(String name) throws Exception {
        JsonNode created = api(HttpMethod.POST, admin, "/api/v1/admin/personas", PersonaApiTest.body(name, "SKY")).expect(200).json;
        createdPersonas.add(created.get("id").asText());
        return created.get("id").asText();
    }
}
