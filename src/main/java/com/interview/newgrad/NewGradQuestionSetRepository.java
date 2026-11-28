package com.interview.newgrad;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface NewGradQuestionSetRepository extends JpaRepository<NewGradQuestionSet, Long> {

    Optional<NewGradQuestionSet> findByInterviewId(Long interviewId);

    List<NewGradQuestionSet> findByInterviewIdIn(Collection<Long> interviewIds);
}
