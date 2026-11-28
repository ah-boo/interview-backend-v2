package com.interview.mail;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MailDeliveryRepository extends JpaRepository<MailDelivery, Long> {

    List<MailDelivery> findByInterviewIdIn(Collection<Long> interviewIds);

    List<MailDelivery> findByInterviewId(Long interviewId);

    /** 지금 보낼 메일의 id: 기다리는 것, 다시 보낼 때가 된 것, "보내는 중"으로 오래 남은 것. */
    @Query("select d.id from MailDelivery d where d.status = com.interview.mail.MailStatus.PENDING"
            + " or (d.status = com.interview.mail.MailStatus.RETRY and d.nextRetryAt <= :now)"
            + " or (d.status = com.interview.mail.MailStatus.SENDING and d.updatedAt <= :stuckBefore) order by d.id")
    List<Long> findDueIds(@Param("now") LocalDateTime now, @Param("stuckBefore") LocalDateTime stuckBefore);

    /** 보낼 메일을 잡는다. 서버가 여러 대여도 한 대만 1을 받는다(그동안 다른 서버가 잡았으면 0). */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update MailDelivery d set d.status = com.interview.mail.MailStatus.SENDING, d.attempts = d.attempts + 1, d.updatedAt = :now"
            + " where d.id = :id and d.status = :expected and d.attempts = :attempts")
    int claim(@Param("id") Long id, @Param("expected") MailStatus expected, @Param("attempts") int attempts, @Param("now") LocalDateTime now);
}
