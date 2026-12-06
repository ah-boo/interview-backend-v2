package com.interview.persona;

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
import com.interview.agentconfig.AuditedRow;
import com.interview.common.Times;
import com.interview.experienced.ExpQuestionSet;
import com.interview.experienced.ExpQuestionSetRepository;
import com.interview.newgrad.NewGradQuestionSet;
import com.interview.newgrad.NewGradQuestionSetRepository;
import com.interview.support.ApiTestSupport;

/**
 * 면접위원이 이 페르소나로 다시 만든 질문 묶음(신입 · 경력, 지우지 않은 것)이 있으면 페르소나를 지울 수 없다(새 구상 `persona-db.md` 2절 3번).
 * 끄는 것은 된다. 기본 질문 묶음(DEFAULT)이나 지운 묶음은 막지 않는다.
 * 질문 묶음 줄은 repository 로 바로 넣고(만드는 쪽 INTERVIEWER, 결과 OK 라 만들기 작업이 집지 않는다), 끝나면 지운다.
 */
class PersonaDeleteGuardTest extends ApiTestSupport {

    @Autowired
    private PersonaRepository personaRepository;

    @Autowired
    private NewGradQuestionSetRepository newGradSetRepository;

    @Autowired
    private ExpQuestionSetRepository expSetRepository;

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
    void personaUsedForNewGradInterviewerQuestionsCannotBeDeleted() throws Exception {
        String used = newPersona("지우기검증 신입 다시 만든 질문");
        NewGradQuestionSet set = withoutForeignKeys(() -> newGradSetRepository.save(newGradSet(used, NewGradQuestionSet.CREATOR_INTERVIEWER)));
        try {
            assertThat(personaRepository.countNewGradInterviewerSetsOf(used)).isEqualTo(1L);
            assertBlocked(used);
        } finally {
            newGradSetRepository.delete(set);
        }
        api(HttpMethod.DELETE, admin, "/api/v1/admin/personas/" + used, null).expect(204);
    }

    @Test
    void personaUsedForExperiencedInterviewerQuestionsCannotBeDeleted() throws Exception {
        String used = newPersona("지우기검증 경력 다시 만든 질문");
        // 채용 시즌 · 에이전트 없이 질문 묶음 줄만 넣는다(페르소나를 쓰는 묶음이 있는가만 본다)
        ExpQuestionSet set = withoutForeignKeys(() -> expSetRepository.save(expSet(used, ExpQuestionSet.CREATOR_INTERVIEWER)));
        try {
            assertThat(personaRepository.countExperiencedInterviewerSetsOf(used)).isEqualTo(1L);
            assertBlocked(used);

            // 그 묶음을 지우면(지움 표시) 더 막지 않는다
            set.remove(AuditedRow.SYSTEM, Times.now());
            final ExpQuestionSet removed = set;
            set = withoutForeignKeys(() -> expSetRepository.save(removed));
            assertThat(personaRepository.countExperiencedInterviewerSetsOf(used)).isEqualTo(0L);
            api(HttpMethod.DELETE, admin, "/api/v1/admin/personas/" + used, null).expect(204);
        } finally {
            expSetRepository.delete(set);
        }
    }

    /** 기본 질문 묶음(DEFAULT)에 적힌 페르소나는 막지 않는다. */
    @Test
    void defaultQuestionSetsDoNotBlockDelete() throws Exception {
        String persona = newPersona("지우기검증 기본 질문");
        NewGradQuestionSet ng = withoutForeignKeys(() -> newGradSetRepository.save(newGradSet(persona, NewGradQuestionSet.CREATOR_DEFAULT)));
        ExpQuestionSet exp = withoutForeignKeys(() -> expSetRepository.save(expSet(persona, ExpQuestionSet.CREATOR_DEFAULT)));
        try {
            api(HttpMethod.DELETE, admin, "/api/v1/admin/personas/" + persona, null).expect(204);
        } finally {
            newGradSetRepository.delete(ng);
            expSetRepository.delete(exp);
        }
    }

    private void assertBlocked(String personaId) throws Exception {
        Result blocked = api(HttpMethod.DELETE, admin, "/api/v1/admin/personas/" + personaId, null).expect(409);
        assertThat(blocked.json.get("code").asText()).isEqualTo("PERSONA_IN_USE");
        assertThat(blocked.json.get("message").asText()).contains("만든 질문", "사용을 꺼 주세요");
        // 끄는 것은 된다. 꺼 둔 뒤에도 지울 수는 없다.
        api(HttpMethod.PATCH, admin, "/api/v1/admin/personas/" + personaId, "{\"enabled\":false}").expect(200);
        assertThat(personaRepository.existsById(personaId)).isTrue();
        api(HttpMethod.DELETE, admin, "/api/v1/admin/personas/" + personaId, null).expect(409);
    }

    private static String uniqueNumber(String prefix) {
        return prefix + (System.nanoTime() % 100000000L);
    }

    private static NewGradQuestionSet newGradSet(String personaId, String creatorKind) {
        LocalDateTime now = Times.now();
        NewGradQuestionSet s = new NewGradQuestionSet();
        s.setRecruitmentId("PDG-TEST");
        s.setAgentId("PDG-AGENT");
        s.setApplicantNumber(uniqueNumber("PDG"));
        s.setCreatorKind(creatorKind);
        s.setInterviewerEmployeeNumber(NewGradQuestionSet.CREATOR_INTERVIEWER.equals(creatorKind) ? "E1002" : null);
        s.setPersonaId(personaId);
        s.setTargetQuestionCount(Integer.valueOf(3));
        s.setGenerationResult(NewGradQuestionSet.OK);
        s.setLastAttemptedAt(now);
        s.setGeneratedAt(now);
        s.setCreationCause(NewGradQuestionSet.CAUSE_MANUAL);
        s.stamp(AuditedRow.SYSTEM, now);
        return s;
    }

    private static ExpQuestionSet expSet(String personaId, String creatorKind) {
        LocalDateTime now = Times.now();
        ExpQuestionSet s = new ExpQuestionSet();
        s.setAgentId("PDG-AGENT");
        s.setApplicantNumber(uniqueNumber("PDG"));
        s.setCreatorKind(creatorKind);
        s.setInterviewerEmployeeNumber(ExpQuestionSet.CREATOR_INTERVIEWER.equals(creatorKind) ? "E1002" : null);
        s.setPersonaId(personaId);
        s.setTargetQuestionCount(Integer.valueOf(3));
        s.setGenerationResult(ExpQuestionSet.OK);
        s.setLastAttemptedAt(now);
        s.setGeneratedAt(now);
        s.setCreationCause(ExpQuestionSet.CAUSE_MANUAL);
        s.stamp(AuditedRow.SYSTEM, now);
        return s;
    }

    private String newPersona(String name) throws Exception {
        JsonNode created = api(HttpMethod.POST, admin, "/api/v1/admin/personas", PersonaApiTest.body(name, "SKY")).expect(200).json;
        createdPersonas.add(created.get("id").asText());
        return created.get("id").asText();
    }
}
