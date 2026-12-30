package com.interview.experienced.generation.repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import javax.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.interview.experienced.generation.entity.ExpQuestionSet;

public interface ExpQuestionSetRepository extends JpaRepository<ExpQuestionSet, String> {

    /** 기본 묶음 전부(default_question_set_id 가 NULL. 2026-12-15 creator_kind 를 없앴다). */
    List<ExpQuestionSet> findByDefaultQuestionSetIdIsNullAndDeletedFalse();

    List<ExpQuestionSet> findByApplicantNumberInAndDeletedFalse(Collection<String> applicantNumbers);

    List<ExpQuestionSet> findByGenerationResultAndNextAttemptAtLessThanEqualAndDeletedFalse(String result, LocalDateTime now);

    List<ExpQuestionSet> findByGenerationResultAndLastAttemptedAtLessThanAndDeletedFalse(String result, LocalDateTime before);

    /** 그 에이전트로 질문 묶음을 만든 지원자 수(에이전트가 쓰인 곳). */
    @Query("select count(distinct s.applicantNumber) from ExpQuestionSet s where s.agentId = :agentId and s.deleted = false")
    long countApplicantsOfAgent(@Param("agentId") String agentId);

    /** 에이전트 id, 질문 묶음을 만든 지원자 수. */
    @Query("select s.agentId, count(distinct s.applicantNumber) from ExpQuestionSet s where s.deleted = false group by s.agentId")
    List<Object[]> countApplicantsGroupedByAgent();

    /**
     * 다시 시도할 때가 된 줄 하나를 가져간다(조건부 UPDATE). 1 이면 내가 가져간 것, 0 이면 다른 서버가 먼저 가져갔거나 때가 아니다.
     * 읽고 나서 저장하면 서버 둘이 같은 줄을 함께 돌린다(새 구상 2절: 가져가기는 조건부 UPDATE 로).
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update ExpQuestionSet r set r.generationResult = 'RUNNING', r.nextAttemptAt = null, r.lastAttemptedAt = :now, r.attemptCount = r.attemptCount + 1,"
            + " r.updatedBy = 'SYSTEM', r.updatedAt = :now where r.id = :id and r.deleted = false and r.generationResult = 'RETRY'"
            + " and r.nextAttemptAt <= :now")
    int claimRetry(@Param("id") String id, @Param("now") LocalDateTime now);

    /** 이 서버의 줄에서 기다리거나 만들고 있다는 표시(2026-12-25): 다른 서버가 멈춘 줄로 보지 않게 시각만 새로 적는다. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update ExpQuestionSet r set r.lastAttemptedAt = :now where r.id = :id and r.generationResult = 'RUNNING'")
    int keepAlive(@Param("id") String id, @Param("now") LocalDateTime now);

    /**
     * 뒤늦게 온 결과를 적기 직전에 줄을 잠그고 읽는다(SELECT … FOR UPDATE. 2026-12-17).
     * 불러오기가 이 줄을 지우는 중이면 그 저장이 끝날 때까지 기다렸다가 지워진 뒤의 줄을 읽는다(지운 줄을 결과가 되살리지 않게).
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from ExpQuestionSet r where r.id = :id")
    Optional<ExpQuestionSet> findLocked(@Param("id") String id);
}
