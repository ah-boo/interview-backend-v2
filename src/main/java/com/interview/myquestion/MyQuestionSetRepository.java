package com.interview.myquestion;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface MyQuestionSetRepository extends JpaRepository<MyQuestionSet, Long> {

    Optional<MyQuestionSet> findByInterviewIdAndUserId(Long interviewId, Long userId);

    List<MyQuestionSet> findByUserIdAndInterviewIdIn(Long userId, Collection<Long> interviewIds);
}
