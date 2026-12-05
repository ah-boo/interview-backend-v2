package com.interview.experienced;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ExpInterviewScheduleRepository extends JpaRepository<ExpInterviewSchedule, String> {

    List<ExpInterviewSchedule> findByDeletedFalseOrderByScheduleNumberAsc();

    List<ExpInterviewSchedule> findByApplicantNumberAndDeletedFalse(String applicantNumber);
}
