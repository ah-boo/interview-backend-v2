package com.interview.experienced;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ExpInterviewUtteranceRepository extends JpaRepository<ExpInterviewUtterance, String> {

    List<ExpInterviewUtterance> findByInterviewSessionIdOrderBySequenceNumberAsc(String interviewSessionId);

    long countByInterviewSessionIdAndDeletedFalse(String interviewSessionId);
}
