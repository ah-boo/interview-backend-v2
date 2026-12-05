package com.interview.experienced;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ExpInterviewScheduleInterviewerRepository extends JpaRepository<ExpInterviewScheduleInterviewer, ExpInterviewScheduleInterviewerKey> {

    List<ExpInterviewScheduleInterviewer> findByDeletedFalseOrderByScheduleNumberAscEmployeeNumberAsc();
}
