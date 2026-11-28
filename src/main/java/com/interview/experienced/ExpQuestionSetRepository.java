package com.interview.experienced;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ExpQuestionSetRepository extends JpaRepository<ExpQuestionSet, Long> {

    Optional<ExpQuestionSet> findByInterviewId(Long interviewId);

    List<ExpQuestionSet> findByInterviewIdIn(Collection<Long> interviewIds);
}
