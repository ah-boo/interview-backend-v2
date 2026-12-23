package com.interview.experienced.schedule.repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import com.interview.experienced.schedule.entity.ExpInterviewScheduleInterviewer;
import com.interview.experienced.schedule.entity.ExpInterviewScheduleInterviewerKey;

public interface ExpInterviewScheduleInterviewerRepository extends JpaRepository<ExpInterviewScheduleInterviewer, ExpInterviewScheduleInterviewerKey> {

    List<ExpInterviewScheduleInterviewer> findByDeletedFalseOrderByInterviewIdAscUserIdAsc();

    /** 그 면접의 면접위원(사번 순). */
    List<ExpInterviewScheduleInterviewer> findByInterviewIdAndDeletedFalseOrderByUserIdAsc(String interviewId);

    List<ExpInterviewScheduleInterviewer> findByInterviewIdInAndDeletedFalse(Collection<String> interviewIds);

    /** 참석으로 바꾼다. 이미 참석이거나 그 면접의 면접위원이 아니면 0(아무것도 바꾸지 않는다). */
    @Modifying(flushAutomatically = true)
    @Query("update ExpInterviewScheduleInterviewer m set m.attended = :yes, m.updatedBy = :userId, m.updatedAt = :now"
            + " where m.interviewId = :interviewId and m.userId = :userId and m.attended is null and m.deleted = false")
    int attend(@Param("interviewId") String interviewId, @Param("userId") String userId, @Param("yes") Boolean yes, @Param("now") LocalDateTime now);

    /** 그 면접의 참석을 비운다(면접 날짜가 바뀌었을 때). 앞에서 고친 일정 줄을 먼저 DB 에 보낸다. */
    @Modifying(flushAutomatically = true)
    @Query("update ExpInterviewScheduleInterviewer m set m.attended = null, m.lastAttendedAt = null, m.updatedBy = :who, m.updatedAt = :now"
            + " where m.interviewId = :interviewId and m.attended is not null")
    int clearAttendance(@Param("interviewId") String interviewId, @Param("who") String who, @Param("now") LocalDateTime now);

    /**
     * 마지막 참석 일시만 지금으로 바꾼다(접속 중 표시. 2026-12-18). 참석(ATND_YN = Y)한 그 면접위원의 줄 하나만 바꾸고, 줄을 만들지 않는다.
     * 참석이 아니거나 그 면접의 면접위원이 아니면 0. 수정아이디 · 수정일은 그대로 둔다(자료를 고친 것이 아니다).
     * 일정 줄을 잠그지 않는다: 면접 날짜가 바뀌면 참석을 비우므로(clearAttendance) 그 뒤에는 이 문장이 바꿀 줄이 없다.
     */
    @Transactional
    @Modifying(flushAutomatically = true)
    @Query("update ExpInterviewScheduleInterviewer m set m.lastAttendedAt = :now"
            + " where m.interviewId = :interviewId and m.userId = :employeeNumber and m.attended = :yes and m.deleted = false")
    int seen(@Param("interviewId") String interviewId, @Param("employeeNumber") String employeeNumber, @Param("yes") Boolean yes, @Param("now") LocalDateTime now);
}
