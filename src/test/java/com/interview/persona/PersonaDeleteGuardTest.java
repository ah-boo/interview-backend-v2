package com.interview.persona;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;

import com.fasterxml.jackson.databind.JsonNode;
import com.interview.agentconfig.entity.AuditedRow;
import com.interview.common.Times;
import com.interview.experienced.generation.entity.ExpQuestionSet;
import com.interview.experienced.generation.repository.ExpQuestionSetRepository;
import com.interview.newgrad.generation.entity.NewGradQuestionSet;
import com.interview.newgrad.generation.repository.NewGradQuestionSetRepository;
import com.interview.persona.repository.PersonaRepository;
import com.interview.support.ApiTestSupport;

/**
 * 질문 묶음에 적힌 페르소나는 지우기를 막지 않는다(2026-12-15: 면접위원 묶음을 신입 · 경력 모두 없애 PERSONA_IN_USE 가 없어졌다).
 * 질문 묶음 줄은 repository 로 바로 넣고(결과 OK 라 만들기 작업이 집지 않는다), 끝나면 지운다.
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

    /** 기본 질문 묶음(DEFAULT)에 적힌 페르소나는 막지 않는다. */
    @Test
    void defaultQuestionSetsDoNotBlockDelete() throws Exception {
        String persona = newPersona("지우기검증 기본 질문");
        NewGradQuestionSet ng = withoutForeignKeys(() -> newGradSetRepository.save(newGradSet(persona)));
        ExpQuestionSet exp = withoutForeignKeys(() -> expSetRepository.save(expSet(persona)));
        try {
            api(HttpMethod.DELETE, admin, "/api/v1/admin/personas/" + persona, null).expect(204);
        } finally {
            newGradSetRepository.delete(ng);
            expSetRepository.delete(exp);
        }
    }

    private static String uniqueNumber(String prefix) {
        return prefix + (System.nanoTime() % 100000000L);
    }

    private static NewGradQuestionSet newGradSet(String personaId) {
        LocalDateTime now = Times.now();
        NewGradQuestionSet s = new NewGradQuestionSet();
        s.setRecruitmentId("PDG-TEST");
        s.setAgentId("PDG-AGENT");
        s.setApplicantNumber(uniqueNumber("PDG"));
        s.setPersonaId(personaId);
        s.setTargetQuestionCount(Integer.valueOf(3));
        s.setGenerationResult(NewGradQuestionSet.OK);
        s.setLastAttemptedAt(now);
        s.setGeneratedAt(now);
        s.setCreationCause(NewGradQuestionSet.CAUSE_MANUAL);
        s.stamp(AuditedRow.SYSTEM, now);
        return s;
    }

    private static ExpQuestionSet expSet(String personaId) {
        LocalDateTime now = Times.now();
        ExpQuestionSet s = new ExpQuestionSet();
        s.setAgentId("PDG-AGENT");
        s.setApplicantNumber(uniqueNumber("PDG"));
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
