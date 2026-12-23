package com.interview.experienced.report.repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.interview.experienced.report.entity.ExpInterviewReport;

public interface ExpInterviewReportRepository extends JpaRepository<ExpInterviewReport, String> {

    List<ExpInterviewReport> findByInterviewIdIn(Collection<String> interviewIds);

    long countByReportStatusInAndDeletedFalse(Collection<String> statuses);

    /** 최근에 다 만든 줄(시스템 상태의 기다린 시간). */
    List<ExpInterviewReport> findTop50ByReportStatusAndGeneratedAtIsNotNullAndDeletedFalseOrderByGeneratedAtDesc(String status);

    /** 가져갈 수 있는 줄: PENDING, 기다림이 지난 RETRY(새 DB 구상 2절 11번). */
    @Query("select r.interviewId from ExpInterviewReport r where r.deleted = false and (r.reportStatus = 'PENDING'"
            + " or (r.reportStatus = 'RETRY' and (r.nextAttemptAt is null or r.nextAttemptAt <= :now))) order by r.updatedAt")
    List<String> findClaimable(@Param("now") LocalDateTime now);

    /** 하는 중인 채 오래된 줄(서버가 멈췄다). */
    List<ExpInterviewReport> findByReportStatusAndLastAttemptedAtLessThanAndDeletedFalse(String status, LocalDateTime before);

    /**
     * 가져가기: 상태가 PENDING 이거나 기다림이 지난 RETRY 일 때만 RUNNING 으로 바꾼다. 바뀐 줄이 1이면 이 서버가 한다.
     * 다음 시도 때는 비운다: 설계의 CHECK 가 "다음 시도 때는 RETRY 일 때만 있다"를 본다. 비우지 않으면 다시 시도할 때마다 이 고치기가 실패한다
     * (2026-12-06 설계 제약을 테스트 DB 에 걸어 보고 찾았다).
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update ExpInterviewReport r set r.reportStatus = 'RUNNING', r.nextAttemptAt = null, r.lastAttemptedAt = :now, r.attemptCount = r.attemptCount + 1,"
            + " r.updatedBy = 'SYSTEM', r.updatedAt = :now where r.interviewId = :id and r.deleted = false and (r.reportStatus = 'PENDING'"
            + " or (r.reportStatus = 'RETRY' and (r.nextAttemptAt is null or r.nextAttemptAt <= :now)))")
    int claim(@Param("id") String interviewId, @Param("now") LocalDateTime now);
}
