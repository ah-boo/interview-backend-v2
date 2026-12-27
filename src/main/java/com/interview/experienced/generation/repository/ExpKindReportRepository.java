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

import com.interview.experienced.generation.entity.ExpKindReport;

public interface ExpKindReportRepository extends JpaRepository<ExpKindReport, String> {

    List<ExpKindReport> findByDeletedFalse();

    List<ExpKindReport> findByApplicantNumberInAndDeletedFalse(Collection<String> applicantNumbers);

    /** 다시 시도할 때가 된 줄. */
    List<ExpKindReport> findByGenerationStatusAndNextAttemptAtLessThanEqualAndDeletedFalse(String status, LocalDateTime now);

    /** 만드는 중인 채 오래된 줄(서버가 멈췄다). */
    List<ExpKindReport> findByGenerationStatusAndLastAttemptedAtLessThanAndDeletedFalse(String status, LocalDateTime before);

    /** 다시 시도할 때가 된 줄 하나를 가져간다(조건부 UPDATE). 1 이면 내가 가져간 것, 0 이면 다른 서버가 먼저 가져갔거나 때가 아니다. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update ExpKindReport r set r.generationStatus = 'RUNNING', r.nextAttemptAt = null, r.lastAttemptedAt = :now, r.attemptCount = r.attemptCount + 1,"
            + " r.updatedBy = 'SYSTEM', r.updatedAt = :now where r.id = :id and r.deleted = false and r.generationStatus = 'RETRY'"
            + " and r.nextAttemptAt <= :now")
    int claimRetry(@Param("id") String id, @Param("now") LocalDateTime now);

    /** 이 서버의 줄에서 기다리거나 만들고 있다는 표시(2026-12-25): 다른 서버가 멈춘 줄로 보지 않게 시각만 새로 적는다. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update ExpKindReport r set r.lastAttemptedAt = :now where r.id = :id and r.generationStatus = 'RUNNING'")
    int keepAlive(@Param("id") String id, @Param("now") LocalDateTime now);

    /**
     * 뒤늦게 온 결과를 적기 직전에 줄을 잠그고 읽는다(SELECT … FOR UPDATE. 2026-12-17).
     * 불러오기가 이 줄을 지우는 중이면 그 저장이 끝날 때까지 기다렸다가 지워진 뒤의 줄을 읽는다(지운 줄을 결과가 되살리지 않게).
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from ExpKindReport r where r.id = :id")
    Optional<ExpKindReport> findLocked(@Param("id") String id);
}
