package com.interview.persona;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.interview.room.RoomStatus;

public interface PersonaRepository extends JpaRepository<Persona, Long> {

    /** 전체 목록, 만든 순서. */
    List<Persona> findAllByOrderByIdAsc();

    List<Persona> findByName(String name);

    long countByEnabledTrue();

    /**
     * 이 페르소나를 고른 면접 가운데 방이 주어진 상태(LIVE · ENDED)인 것의 수.
     * 그런 면접은 페르소나가 꺼져도 고른 것을 그대로 쓰므로(Resolver 의 locked) 지우면 안 된다(2026-11-29 검토).
     */
    @Query("select count(i) from Interview i where i.personaId = :personaId "
            + "and exists (select r.id from Room r where r.interviewId = i.id and r.status in :statuses)")
    long countLockedInterviewsOf(@Param("personaId") Long personaId, @Param("statuses") Collection<RoomStatus> statuses);
}
