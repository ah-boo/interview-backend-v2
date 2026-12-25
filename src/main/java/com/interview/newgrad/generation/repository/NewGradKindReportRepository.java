package com.interview.newgrad.generation.repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.interview.newgrad.generation.entity.NewGradKindReport;

public interface NewGradKindReportRepository extends JpaRepository<NewGradKindReport, String> {

    List<NewGradKindReport> findByRecruitmentIdAndDeletedFalse(String recruitmentId);

    List<NewGradKindReport> findByRecruitmentIdAndApplicantNumberInAndDeletedFalse(String recruitmentId, Collection<String> applicantNumbers);

    /** 다시 시도할 때가 된 줄. */
    List<NewGradKindReport> findByGenerationStatusAndNextAttemptAtLessThanEqualAndDeletedFalse(String status, LocalDateTime now);

    /** 만드는 중인 채 오래된 줄(서버가 멈췄다). */
    List<NewGradKindReport> findByGenerationStatusAndLastAttemptedAtLessThanAndDeletedFalse(String status, LocalDateTime before);

    /** 다시 시도할 때가 된 줄 하나를 가져간다(조건부 UPDATE). 1 이면 내가 가져간 것, 0 이면 다른 서버가 먼저 가져갔거나 때가 아니다. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update NewGradKindReport r set r.generationStatus = 'RUNNING', r.nextAttemptAt = null, r.lastAttemptedAt = :now, r.attemptCount = r.attemptCount + 1,"
            + " r.updatedBy = 'SYSTEM', r.updatedAt = :now where r.id = :id and r.deleted = false and r.generationStatus = 'RETRY'"
            + " and r.nextAttemptAt <= :now")
    int claimRetry(@Param("id") String id, @Param("now") LocalDateTime now);

    /** 이 서버의 줄에서 기다리거나 만들고 있다는 표시(2026-12-25): 다른 서버가 멈춘 줄로 보지 않게 시각만 새로 적는다. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update NewGradKindReport r set r.lastAttemptedAt = :now where r.id = :id and r.generationStatus = 'RUNNING'")
    int keepAlive(@Param("id") String id, @Param("now") LocalDateTime now);
}
