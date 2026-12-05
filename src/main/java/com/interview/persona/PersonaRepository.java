package com.interview.persona;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.interview.room.RoomStatus;

public interface PersonaRepository extends JpaRepository<Persona, String> {

    /** 지우지 않은 것 전체, 만든 순서(등록일, 같으면 ID). */
    List<Persona> findByDeletedFalseOrderByCreatedAtAscIdAsc();

    /** 지우지 않은 것 가운데 이 이름인 것. */
    List<Persona> findByNameAndDeletedFalse(String name);

    /** 지우지 않은 것의 수. */
    long countByDeletedFalse();

    /**
     * 이 페르소나를 고른 면접 가운데 방이 주어진 상태(LIVE · ENDED)인 것의 수.
     * 그런 면접은 페르소나가 꺼져도 고른 것을 그대로 쓰므로(Resolver 의 locked) 지우면 안 된다(2026-11-29 검토).
     */
    @Query("select count(i) from Interview i where i.personaId = :personaId "
            + "and exists (select r.id from Room r where r.interviewId = i.id and r.status in :statuses)")
    long countLockedInterviewsOf(@Param("personaId") String personaId, @Param("statuses") Collection<RoomStatus> statuses);

    /** 면접위원이 이 페르소나로 다시 만든 질문 묶음의 수. 있으면 지우지 못한다(새 구상 `persona-db.md` 2절 3번). */
    @Query("select count(m) from MyQuestionSet m where m.personaId = :personaId")
    long countMyQuestionSetsOf(@Param("personaId") String personaId);
}
