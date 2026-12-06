package com.interview.experienced;

import java.util.List;

import javax.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ExpInterviewScheduleRepository extends JpaRepository<ExpInterviewSchedule, String> {

    List<ExpInterviewSchedule> findByDeletedFalseOrderByScheduleNumberAsc();

    /** 채용 면접 시스템의 면접ID(기록용 칸)로 찾는다. 지운 줄도 나온다. */
    java.util.Optional<ExpInterviewSchedule> findByScheduleNumber(String scheduleNumber);

    List<ExpInterviewSchedule> findByApplicantNumberAndDeletedFalse(String applicantNumber);

    /** 그 면접 일정 줄을 잠그고 읽는다(SELECT … FOR UPDATE). 트랜잭션이 끝나면 풀린다. ExpRoomAccess.lock 이 쓴다. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from ExpInterviewSchedule s where s.interviewId = :id")
    java.util.Optional<ExpInterviewSchedule> lockById(@Param("id") String interviewId);
}
