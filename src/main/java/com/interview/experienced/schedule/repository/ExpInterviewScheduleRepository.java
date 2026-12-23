package com.interview.experienced.schedule.repository;

import java.util.List;

import javax.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.interview.experienced.schedule.entity.ExpInterviewSchedule;

public interface ExpInterviewScheduleRepository extends JpaRepository<ExpInterviewSchedule, String> {

    List<ExpInterviewSchedule> findByDeletedFalseOrderByScheduleNumberAsc();

    /** 그 지원자 · 그 면접 종류 코드의 지우지 않은 일정(면접 키 찾기. 겹쳐 들어온 DUPLICATE 줄도 나온다). */
    List<ExpInterviewSchedule> findByApplicantNumberAndInterviewKindCodeAndDeletedFalse(String applicantNumber, String interviewKindCode);

    /** 그 지원자들의 면접 일정만(지우지 않은 것). 한 번에 넘기는 수는 Chunks.of 로 나눈다(순서는 부르는 쪽이 맞춘다). */
    List<ExpInterviewSchedule> findByApplicantNumberInAndDeletedFalse(java.util.Collection<String> applicantNumbers);

    /** 채용 면접 시스템의 면접ID(기록용 칸)로 찾는다. 지운 줄도 나온다. */
    java.util.Optional<ExpInterviewSchedule> findByScheduleNumber(String scheduleNumber);

    /** 그 면접 일정 줄을 잠그고 읽는다(SELECT … FOR UPDATE). 트랜잭션이 끝나면 풀린다. ExpRoomAccess.lock 이 쓴다. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from ExpInterviewSchedule s where s.interviewId = :id")
    java.util.Optional<ExpInterviewSchedule> lockById(@Param("id") String interviewId);

    /** 지금 DB 에 있는 면접 시작 시각(이미 읽어 둔 엔티티를 거치지 않는다). 지운 면접이면 없다. */
    @Query("select s.startAt from ExpInterviewSchedule s where s.interviewId = :id and s.deleted = false")
    java.util.Optional<java.time.LocalDateTime> startAtOf(@Param("id") String interviewId);

    /** 그 에이전트에 맞춰진 일정 수(에이전트가 쓰인 곳). */
    long countByAgentIdAndDeletedFalse(String agentId);

    /** 에이전트 id, 맞춰진 일정 수. */
    @Query("select s.agentId, count(s) from ExpInterviewSchedule s where s.deleted = false and s.agentId is not null group by s.agentId")
    List<Object[]> countGroupedByAgent();
}
