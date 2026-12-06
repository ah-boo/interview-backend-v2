package com.interview.experienced;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ExpInterviewScheduleInterviewerRepository extends JpaRepository<ExpInterviewScheduleInterviewer, ExpInterviewScheduleInterviewerKey> {

    List<ExpInterviewScheduleInterviewer> findByDeletedFalseOrderByInterviewIdAscEmployeeNumberAsc();

    /** 그 면접의 면접위원(사번 순). */
    List<ExpInterviewScheduleInterviewer> findByInterviewIdAndDeletedFalseOrderByEmployeeNumberAsc(String interviewId);

    List<ExpInterviewScheduleInterviewer> findByInterviewIdInAndDeletedFalse(Collection<String> interviewIds);
}
