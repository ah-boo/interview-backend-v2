package com.interview.experienced.report.repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.interview.experienced.report.entity.ExpMailDelivery;
import com.interview.experienced.report.entity.ExpMailDeliveryKey;

public interface ExpMailDeliveryRepository extends JpaRepository<ExpMailDelivery, ExpMailDeliveryKey> {

    List<ExpMailDelivery> findByInterviewIdIn(Collection<String> interviewIds);

    boolean existsByInterviewId(String interviewId);

    /**
     * 가져갈 수 있는 줄: PENDING, 기다림이 지난 RETRY. 그 면접의 AI 리포트가 만들어져 있을 때만이다(2026-12-24):
     * 다시 받아 적은 말이 오지 않는다는 알림은 리포트를 만드는 중에도 오므로, 메일 줄은 리포트를 기다린다(시도 횟수를 쓰지 않는다).
     */
    @Query("select m from ExpMailDelivery m where m.deleted = false and (m.deliveryStatus = 'PENDING'"
            + " or (m.deliveryStatus = 'RETRY' and (m.nextAttemptAt is null or m.nextAttemptAt <= :now)))"
            + " and exists (select r.interviewId from ExpInterviewReport r where r.interviewId = m.interviewId and r.deleted = false"
            + " and r.reportStatus = 'SUCCEEDED') order by m.updatedAt")
    List<ExpMailDelivery> findClaimable(@Param("now") LocalDateTime now);

    /** 하는 중인 채 오래된 줄(서버가 멈췄다). */
    List<ExpMailDelivery> findByDeliveryStatusAndLastAttemptedAtLessThanAndDeletedFalse(String status, LocalDateTime before);

    /** 가져가기(조건을 단 고치기). 다음 시도 때는 비운다(설계의 CHECK: RETRY 일 때만 있다. ExpInterviewReportRepository.claim 과 같다). */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update ExpMailDelivery m set m.deliveryStatus = 'RUNNING', m.nextAttemptAt = null, m.lastAttemptedAt = :now, m.attemptCount = m.attemptCount + 1,"
            + " m.updatedBy = 'SYSTEM', m.updatedAt = :now where m.interviewId = :id and m.userId = :no and m.deleted = false"
            + " and (m.deliveryStatus = 'PENDING' or (m.deliveryStatus = 'RETRY' and (m.nextAttemptAt is null or m.nextAttemptAt <= :now)))")
    int claim(@Param("id") String interviewId, @Param("no") String userId, @Param("now") LocalDateTime now);
}
