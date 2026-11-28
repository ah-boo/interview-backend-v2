package com.interview.experienced;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ExpInterviewLinkRepository extends JpaRepository<ExpInterviewLink, Long> {

    Optional<ExpInterviewLink> findByInterviewId(Long interviewId);
}
