package com.interview.newgrad.generation.repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.interview.newgrad.generation.entity.NewGradQuestionSet;

public interface NewGradQuestionSetRepository extends JpaRepository<NewGradQuestionSet, String> {

    /** 그 시즌의 기본 묶음(default_question_set_id 가 NULL. 2026-12-15 creator_kind 를 없앴다). */
    List<NewGradQuestionSet> findByRecruitmentIdAndDefaultQuestionSetIdIsNullAndDeletedFalse(String recruitmentId);

    /** 그 시즌의 페르소나 묶음(default_question_set_id 가 있다). */
    List<NewGradQuestionSet> findByRecruitmentIdAndDefaultQuestionSetIdIsNotNullAndDeletedFalse(String recruitmentId);

    List<NewGradQuestionSet> findByRecruitmentIdAndApplicantNumberInAndDeletedFalse(String recruitmentId, Collection<String> applicantNumbers);

    List<NewGradQuestionSet> findByGenerationResultAndNextAttemptAtLessThanEqualAndDeletedFalse(String result, LocalDateTime now);

    List<NewGradQuestionSet> findByGenerationResultAndLastAttemptedAtLessThanAndDeletedFalse(String result, LocalDateTime before);

    /** 그 결과인 묶음의 수(기본 · 페르소나 묶음 모두. 저녁 자동 생성 · 예약이 동시에 도는 수를 셀 때). */
    long countByGenerationResultAndDeletedFalse(String result);

    /** 가장 최근에 끝난(수정된) 기본 묶음 하나: 실패였는지 본다. */
    NewGradQuestionSet findFirstByDefaultQuestionSetIdIsNullAndGenerationResultInAndDeletedFalseOrderByUpdatedAtDesc(Collection<String> results);

    /** 그 에이전트로 질문 묶음을 만든 지원자 수를 시즌마다(에이전트가 쓰인 곳. 접수번호는 시즌 안에서만 겹치지 않는다). */
    @Query("select count(distinct s.applicantNumber) from NewGradQuestionSet s where s.agentId = :agentId and s.deleted = false"
            + " group by s.recruitmentId")
    List<Long> countApplicantsOfAgentBySeason(@Param("agentId") String agentId);

    /** 에이전트 id, 시즌, 질문 묶음을 만든 지원자 수. */
    @Query("select s.agentId, s.recruitmentId, count(distinct s.applicantNumber) from NewGradQuestionSet s where s.deleted = false"
            + " group by s.agentId, s.recruitmentId")
    List<Object[]> countApplicantsGroupedByAgentAndSeason();

    /** 그 동안에 접수한 기본 묶음(저녁 자동 생성의 시간대 건수를 셀 때). */
    List<NewGradQuestionSet> findByDefaultQuestionSetIdIsNullAndCreatedAtGreaterThanEqualAndCreatedAtLessThanAndDeletedFalse(LocalDateTime from,
            LocalDateTime to);

    /**
     * 다시 시도할 때가 된 줄 하나를 가져간다(조건부 UPDATE). 1 이면 내가 가져간 것, 0 이면 다른 서버가 먼저 가져갔거나 때가 아니다.
     * 읽고 나서 저장하면 서버 둘이 같은 줄을 함께 돌린다(새 구상 2절: 가져가기는 조건부 UPDATE 로).
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update NewGradQuestionSet r set r.generationResult = 'RUNNING', r.nextAttemptAt = null, r.lastAttemptedAt = :now, r.attemptCount = r.attemptCount + 1,"
            + " r.updatedBy = 'SYSTEM', r.updatedAt = :now where r.id = :id and r.deleted = false and r.generationResult = 'RETRY'"
            + " and r.nextAttemptAt <= :now")
    int claimRetry(@Param("id") String id, @Param("now") LocalDateTime now);

    /** 이 서버의 줄에서 기다리거나 만들고 있다는 표시(2026-12-25): 다른 서버가 멈춘 줄로 보지 않게 시각만 새로 적는다. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update NewGradQuestionSet r set r.lastAttemptedAt = :now where r.id = :id and r.generationResult = 'RUNNING'")
    int keepAlive(@Param("id") String id, @Param("now") LocalDateTime now);
}
