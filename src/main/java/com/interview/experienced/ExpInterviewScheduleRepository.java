package com.interview.experienced;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ExpInterviewScheduleRepository extends JpaRepository<ExpInterviewSchedule, String> {

    List<ExpInterviewSchedule> findByDeletedFalseOrderByScheduleNumberAsc();

    /** 채용 면접 시스템의 면접ID(기록용 칸)로 찾는다. 지운 줄도 나온다. */
    java.util.Optional<ExpInterviewSchedule> findByScheduleNumber(String scheduleNumber);

    List<ExpInterviewSchedule> findByApplicantNumberAndDeletedFalse(String applicantNumber);
}
