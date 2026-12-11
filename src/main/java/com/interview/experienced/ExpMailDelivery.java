package com.interview.experienced;

import java.time.LocalDateTime;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.Id;
import javax.persistence.IdClass;
import javax.persistence.Index;
import javax.persistence.Table;
import javax.persistence.Transient;

import org.springframework.data.domain.Persistable;

import com.interview.agentconfig.AuditedRow;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;


/**
 * AI 리포트를 면접위원 한 명에게 보내는 메일 하나. 새 DB 구상의 표 `experienced_mail_delivery`(`docs/db-v2/20261204/experienced-db.md` 3.25절. 2026-12-05).
 * 메일 제목 · 본문은 저장하지 않는다. {@link ExpMailWork} 가 이 줄의 상태를 보며 mail.MailSender 로 보낸다(다시 시도 포함).
 * 화면은 줄이 없는 면접위원을 "대기"(또는 보내지 않음)로 보인다.
 */
@Entity
@Table(name = "experienced_mail_delivery", indexes = @Index(name = "exp_mail_delivery_delivery_status_next_attempt_at_index", columnList = "delivery_status, next_attempt_at"))
@IdClass(ExpMailDeliveryKey.class)
@Getter
@Setter
@NoArgsConstructor
public class ExpMailDelivery extends AuditedRow implements Persistable<ExpMailDeliveryKey> {

    @Id
    @Column(name = "interview_id", length = 20)
    private String interviewId;

    @Id
    @Column(name = "employee_number", length = 30)
    private String employeeNumber;

    /** AI 리포트와 같은 여섯 값 */
    @Column(name = "delivery_status", nullable = false, length = 20)
    private String deliveryStatus;

    /** 보낸 주소(사내 메일 아이디) */
    @Column(name = "recipient_email", length = 200)
    private String recipientEmail;

    @Column(name = "attempt_count", nullable = false, columnDefinition = "number(3)")
    private Integer attemptCount = Integer.valueOf(0);

    /** 마지막으로 시도를 시작한 때. 시작하기 전(PENDING)이면 비어 있다. 하는 중인 채로 오래 멈춘 작업을 찾는 데 쓴다(experienced-db.md 2절 11번) */
    @Column(name = "last_attempted_at")
    private LocalDateTime lastAttemptedAt;

    @Column(name = "next_attempt_at")
    private LocalDateTime nextAttemptAt;

    @Column(name = "failure_reason", length = 1000)
    private String failureReason;

    @Column(name = "sent_at")
    private LocalDateTime sentAt;

    /** 아직 DB 에 없는 줄인가. DB 에서 읽은 줄은 false. */
    @Transient
    private boolean fresh;

    @Override
    public ExpMailDeliveryKey getId() {
        return new ExpMailDeliveryKey(interviewId, employeeNumber);
    }

    @Override
    public boolean isNew() {
        return fresh;
    }
}
