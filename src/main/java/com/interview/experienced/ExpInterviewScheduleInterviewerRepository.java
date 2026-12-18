package com.interview.experienced;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ExpInterviewScheduleInterviewerRepository extends JpaRepository<ExpInterviewScheduleInterviewer, ExpInterviewScheduleInterviewerKey> {

    List<ExpInterviewScheduleInterviewer> findByDeletedFalseOrderByInterviewIdAscKnoxIdAsc();

    /** 그 면접의 면접위원(녹스아이디 순). */
    List<ExpInterviewScheduleInterviewer> findByInterviewIdAndDeletedFalseOrderByKnoxIdAsc(String interviewId);

    List<ExpInterviewScheduleInterviewer> findByInterviewIdInAndDeletedFalse(Collection<String> interviewIds);

    /** 참석으로 바꾼다. 이미 참석이거나 그 면접의 면접위원이 아니면 0(아무것도 바꾸지 않는다). */
    @Modifying(flushAutomatically = true)
    @Query("update ExpInterviewScheduleInterviewer m set m.attended = :yes, m.updatedBy = :knoxId, m.updatedAt = :now"
            + " where m.interviewId = :interviewId and m.knoxId = :knoxId and m.attended is null and m.deleted = false")
    int attend(@Param("interviewId") String interviewId, @Param("knoxId") String knoxId, @Param("yes") Boolean yes, @Param("now") LocalDateTime now);

    /** 그 면접의 참석을 비운다(면접 날짜가 바뀌었을 때). 앞에서 고친 일정 줄을 먼저 DB 에 보낸다. */
    @Modifying(flushAutomatically = true)
    @Query("update ExpInterviewScheduleInterviewer m set m.attended = null, m.updatedBy = :who, m.updatedAt = :now"
            + " where m.interviewId = :interviewId and m.attended is not null")
    int clearAttendance(@Param("interviewId") String interviewId, @Param("who") String who, @Param("now") LocalDateTime now);
}
