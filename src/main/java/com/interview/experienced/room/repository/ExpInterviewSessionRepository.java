package com.interview.experienced.room.repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.interview.experienced.room.entity.ExpInterviewSession;

public interface ExpInterviewSessionRepository extends JpaRepository<ExpInterviewSession, String> {

    Optional<ExpInterviewSession> findFirstByInterviewIdAndDeletedFalse(String interviewId);

    List<ExpInterviewSession> findByInterviewIdInAndDeletedFalse(Collection<String> interviewIds);

    /** 지우지 않은 면접 방 모두(많은 면접의 방을 볼 때 나눠 여러 번 읽지 않게. 2026-12-07). */
    List<ExpInterviewSession> findByDeletedFalse();

    /** 그 상태의 방(면접 방을 시작한 일정은 다시 불러와도 바꾸지 않는다). */
    List<ExpInterviewSession> findBySessionStatusInAndDeletedFalse(Collection<String> statuses);

    /** 그날 시작한 방(시스템 상태의 일별 면접 방 수). */
    List<ExpInterviewSession> findByStartedAtGreaterThanEqualAndStartedAtLessThanAndDeletedFalse(LocalDateTime from, LocalDateTime to);

    /** 다시 받아 적은 말이 들어온 방인가를 DB 에서 바로 읽는다(잠금을 얻은 뒤. findById 는 이미 읽어 둔 값을 준다). */
    @Query("select count(s) from ExpInterviewSession s where s.id = :id and s.speechRecognitionModelName is not null")
    long countRefined(@Param("id") String id);

    /** 상태가 from 일 때만 시작한다(동시에 눌러도 한 번만). 바뀐 줄 수를 돌려준다. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update ExpInterviewSession s set s.sessionStatus = :to, s.startedAt = :now, s.startedBy = :who, s.updatedBy = :who, s.updatedAt = :now"
            + " where s.id = :id and s.sessionStatus = :from")
    int startIf(@Param("id") String id, @Param("from") String from, @Param("to") String to, @Param("now") LocalDateTime now, @Param("who") String who);

    /** 상태가 from 일 때만 끝낸다(동시에 눌러도 한 번만). */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update ExpInterviewSession s set s.sessionStatus = :to, s.endedAt = :now, s.endedBy = :who, s.updatedBy = :who, s.updatedAt = :now"
            + " where s.id = :id and s.sessionStatus = :from")
    int endIf(@Param("id") String id, @Param("from") String from, @Param("to") String to, @Param("now") LocalDateTime now, @Param("who") String who);
}
