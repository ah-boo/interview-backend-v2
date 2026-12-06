package com.interview.persona;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PersonaRepository extends JpaRepository<Persona, String> {

    /** 지우지 않은 것 전체, 만든 순서(등록일, 같으면 ID). */
    List<Persona> findByDeletedFalseOrderByCreatedAtAscIdAsc();

    /** 지우지 않은 것 가운데 이 이름인 것. */
    List<Persona> findByNameAndDeletedFalse(String name);

    /** 지우지 않은 것의 수. */
    long countByDeletedFalse();

    /** 면접위원이 이 페르소나로 다시 만든 질문 묶음(신입 · 경력, 지우지 않은 것)의 수. 있으면 지우지 못한다(새 구상 `persona-db.md` 2절 3번). */
    @Query("select count(s) from NewGradQuestionSet s where s.personaId = :personaId and s.creatorKind = 'INTERVIEWER' and s.deleted = false")
    long countNewGradInterviewerSetsOf(@Param("personaId") String personaId);

    @Query("select count(s) from ExpQuestionSet s where s.personaId = :personaId and s.creatorKind = 'INTERVIEWER' and s.deleted = false")
    long countExperiencedInterviewerSetsOf(@Param("personaId") String personaId);
}
