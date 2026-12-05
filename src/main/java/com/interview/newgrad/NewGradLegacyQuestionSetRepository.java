package com.interview.newgrad;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface NewGradLegacyQuestionSetRepository extends JpaRepository<NewGradLegacyQuestionSet, Long> {

    Optional<NewGradLegacyQuestionSet> findByInterviewId(Long interviewId);

    List<NewGradLegacyQuestionSet> findByInterviewIdIn(Collection<Long> interviewIds);
}
