package com.interview.experienced;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ExpLegacyQuestionSetRepository extends JpaRepository<ExpLegacyQuestionSet, Long> {

    Optional<ExpLegacyQuestionSet> findByInterviewId(Long interviewId);

    List<ExpLegacyQuestionSet> findByInterviewIdIn(Collection<Long> interviewIds);
}
