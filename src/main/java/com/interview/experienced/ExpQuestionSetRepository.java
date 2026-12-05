package com.interview.experienced;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ExpQuestionSetRepository extends JpaRepository<ExpQuestionSet, String> {

    /** 만든 쪽마다의 묶음 전부. */
    List<ExpQuestionSet> findByCreatorKindAndDeletedFalse(String creatorKind);

    List<ExpQuestionSet> findByApplicantNumberInAndDeletedFalse(Collection<String> applicantNumbers);

    List<ExpQuestionSet> findByGenerationResultAndNextAttemptAtLessThanEqualAndDeletedFalse(String result, LocalDateTime now);

    List<ExpQuestionSet> findByGenerationResultAndLastAttemptedAtLessThanAndDeletedFalse(String result, LocalDateTime before);

    boolean existsByAgentIdAndDeletedFalse(String agentId);
}
