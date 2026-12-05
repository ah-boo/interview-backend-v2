package com.interview.experienced;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ExpInterviewEvaluationRepository extends JpaRepository<ExpInterviewEvaluation, ExpInterviewEvaluationKey> {

    List<ExpInterviewEvaluation> findByInterviewIdAndEmployeeNumber(String interviewId, String employeeNumber);
}
