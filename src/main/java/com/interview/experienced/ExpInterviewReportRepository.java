package com.interview.experienced;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ExpInterviewReportRepository extends JpaRepository<ExpInterviewReport, String> {

    List<ExpInterviewReport> findByScheduleNumberIn(Collection<String> scheduleNumbers);

    List<ExpInterviewReport> findByReportStatusInAndDeletedFalse(Collection<String> statuses);
}
