package com.interview.experienced;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ExpMailDeliveryRepository extends JpaRepository<ExpMailDelivery, ExpMailDeliveryKey> {

    List<ExpMailDelivery> findByInterviewIdIn(Collection<String> interviewIds);

    List<ExpMailDelivery> findByDeliveryStatusInAndDeletedFalse(Collection<String> statuses);

    /** 가져갈 수 있는 줄: PENDING, 기다림이 지난 RETRY. */
    @Query("select m from ExpMailDelivery m where m.deleted = false and (m.deliveryStatus = 'PENDING'"
            + " or (m.deliveryStatus = 'RETRY' and (m.nextAttemptAt is null or m.nextAttemptAt <= :now))) order by m.updatedAt")
    List<ExpMailDelivery> findClaimable(@Param("now") LocalDateTime now);

    /** 하는 중인 채 오래된 줄(서버가 멈췄다). */
    List<ExpMailDelivery> findByDeliveryStatusAndLastAttemptedAtLessThanAndDeletedFalse(String status, LocalDateTime before);

    /** 가져가기(조건을 단 고치기). */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update ExpMailDelivery m set m.deliveryStatus = 'RUNNING', m.lastAttemptedAt = :now, m.attemptCount = m.attemptCount + 1,"
            + " m.updatedBy = 'SYSTEM', m.updatedAt = :now where m.interviewId = :id and m.employeeNumber = :no and m.deleted = false"
            + " and (m.deliveryStatus = 'PENDING' or (m.deliveryStatus = 'RETRY' and (m.nextAttemptAt is null or m.nextAttemptAt <= :now)))")
    int claim(@Param("id") String interviewId, @Param("no") String employeeNumber, @Param("now") LocalDateTime now);
}
