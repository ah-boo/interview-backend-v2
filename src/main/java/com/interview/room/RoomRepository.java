package com.interview.room;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RoomRepository extends JpaRepository<Room, Long> {

    Optional<Room> findByInterviewId(Long interviewId);

    List<Room> findByInterviewIdIn(Collection<Long> interviewIds);

    List<Room> findByStatus(RoomStatus status);

    /** 주어진 기간에 시작한 방들의 시작 시각(채용 구분 없이 전체). 시스템 상태의 일별 면접 세션에 쓴다. */
    @Query("select r.startedAt from Room r where r.startedAt >= :from and r.startedAt < :to")
    List<java.time.LocalDateTime> findStartedAtBetween(@Param("from") java.time.LocalDateTime from,
            @Param("to") java.time.LocalDateTime to);

    @Query("select r from Room r where r.interviewId in (select i.id from Interview i where i.recruitmentId = :rid)")
    List<Room> findByRecruitmentId(@Param("rid") Long recruitmentId);

    /**
     * 방의 상태를 from 일 때만 LIVE 로 바꾼다. 바뀐 줄 수(0 이면 다른 요청이 먼저 바꿨다)를 돌려준다.
     * 동시에 "면접 시작"을 눌러도 한 번만 시작되게 한다(2026-11-29 검토). 부른 뒤에는 방과 면접을 다시 읽어야 한다(영속성 컨텍스트를 비운다).
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Room r set r.status = :to, r.startedAt = :now where r.id = :id and r.status = :from")
    int startIfStatus(@Param("id") Long id, @Param("from") RoomStatus from, @Param("to") RoomStatus to,
            @Param("now") java.time.LocalDateTime now);

    /**
     * 방의 상태를 from 일 때만 ENDED 로 바꾼다. 바뀐 줄 수(0 이면 다른 요청이 먼저 끝냈다)를 돌려준다.
     * 두 면접위원이 동시에 "면접 종료"를 눌러도 AI 평가 · 리포트 작업이 한 번만 접수되게 한다(2026-11-29 검토).
     * 부른 뒤에는 방과 면접을 다시 읽어야 한다(영속성 컨텍스트를 비운다).
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Room r set r.status = :to, r.endedAt = :now, r.endedByUserId = :userId where r.id = :id and r.status = :from")
    int endIfStatus(@Param("id") Long id, @Param("from") RoomStatus from, @Param("to") RoomStatus to,
            @Param("now") java.time.LocalDateTime now, @Param("userId") Long userId);

    /**
     * 꼬리 질문 후보를 아직 채택되지 않았을 때만 "채택됨"으로 바꾼다. 바뀐 줄 수(0 이면 다른 요청이 먼저 채택했다)를 돌려준다.
     * 같은 후보를 동시에 채택해도 질문이 하나만 생기게 한다(2026-11-29 검토). 방의 상태 바꾸기와 같은 방식이라 여기에 둔다.
     * 부른 뒤에는 후보를 다시 읽어야 한다(영속성 컨텍스트를 비운다).
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update FollowUp f set f.used = true where f.id = :id and f.used = false")
    int claimFollowUp(@Param("id") Long id);
}
