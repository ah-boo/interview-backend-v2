package com.interview.newgrad;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface NewGradQuestionSetRepository extends JpaRepository<NewGradQuestionSet, String> {

    /** 그 시즌의 묶음(만든 쪽마다). */
    List<NewGradQuestionSet> findByRecruitmentIdAndCreatorKindAndDeletedFalse(String recruitmentId, String creatorKind);

    List<NewGradQuestionSet> findByRecruitmentIdAndApplicantNumberInAndDeletedFalse(String recruitmentId, Collection<String> applicantNumbers);

    List<NewGradQuestionSet> findByGenerationResultAndNextAttemptAtLessThanEqualAndDeletedFalse(String result, LocalDateTime now);

    List<NewGradQuestionSet> findByGenerationResultAndLastAttemptedAtLessThanAndDeletedFalse(String result, LocalDateTime before);

    /** 만드는 중인 기본 묶음의 수(저녁 자동 생성 · 예약이 동시에 도는 수를 셀 때). */
    long countByGenerationResultAndCreatorKindAndDeletedFalse(String result, String creatorKind);

    /** 가장 최근에 끝난(수정된) 기본 묶음 하나: 실패였는지 본다. */
    NewGradQuestionSet findFirstByCreatorKindAndGenerationResultInAndDeletedFalseOrderByUpdatedAtDesc(String creatorKind, Collection<String> results);

    boolean existsByAgentIdAndDeletedFalse(String agentId);

    /** 그 동안에 접수한 묶음(저녁 자동 생성의 시간대 건수를 셀 때). */
    List<NewGradQuestionSet> findByCreatorKindAndCreatedAtGreaterThanEqualAndCreatedAtLessThanAndDeletedFalse(String creatorKind, LocalDateTime from,
            LocalDateTime to);
}
