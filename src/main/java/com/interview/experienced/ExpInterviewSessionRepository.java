package com.interview.experienced;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ExpInterviewSessionRepository extends JpaRepository<ExpInterviewSession, String> {

    Optional<ExpInterviewSession> findFirstByInterviewIdAndDeletedFalse(String interviewId);

    List<ExpInterviewSession> findByInterviewIdInAndDeletedFalse(Collection<String> interviewIds);
}
