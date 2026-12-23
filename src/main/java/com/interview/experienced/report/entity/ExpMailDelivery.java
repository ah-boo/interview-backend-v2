package com.interview.experienced.report.entity;

import java.time.LocalDateTime;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.Id;
import javax.persistence.IdClass;
import javax.persistence.Index;
import javax.persistence.Table;
import javax.persistence.Transient;

import org.springframework.data.domain.Persistable;

import com.interview.agentconfig.entity.AuditedRow;
import com.interview.experienced.report.service.ExpMailWork;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;


/**
 * AI 리포트를 면접위원 한 명에게 보내는 메일 하나. 새 DB 구상의 표 `ITV_EXP_MAIL_SEND`(`docs/db-v2/20261204/experienced-db.md` 3.25절. 2026-12-05).
 * 메일 제목 · 본문은 저장하지 않는다. {@link ExpMailWork} 가 이 줄의 상태를 보며 mail.MailSender 로 보낸다(다시 시도 포함).
 * 화면은 줄이 없는 면접위원을 "대기"(또는 보내지 않음)로 보인다.
 */
@Entity
@Table(name = "ITV_EXP_MAIL_SEND", indexes = @Index(name = "IX_ITV_EXP_MAIL_SEND_01", columnList = "SEND_STAT, NEXT_ATMPT_DT"))
@IdClass(ExpMailDeliveryKey.class)
@Getter
@Setter
@NoArgsConstructor
public class ExpMailDelivery extends AuditedRow implements Persistable<ExpMailDeliveryKey> {

    @Id
    @Column(name = "INTV_ID", length = 20)
    private String interviewId;

    @Id
    @Column(name = "USR_ID", length = 75)
    private String userId;

    /** AI 리포트와 같은 여섯 값 */
    @Column(name = "SEND_STAT", nullable = false, length = 20)
    private String deliveryStatus;

    /** 보낸 주소(사내 메일 아이디) */
    @Column(name = "RCPT_EMAIL", length = 200)
    private String recipientEmail;

    /** 보낸 주소 암호문. 사내에서 암호화를 붙일 때 채운다(지금은 늘 비어 있다. docs/db-naming-rule.md 2.6절) */
    @Column(name = "RCPT_EMAIL_ENC", length = 300)
    private String recipientEmailEncrypted;

    /** 보낸 주소 해시. 같은 값을 찾을 때 쓴다(지금은 늘 비어 있다) */
    @Column(name = "RCPT_EMAIL_HASH", length = 300)
    private String recipientEmailHash;

    @Column(name = "ATMPT_CNT", nullable = false, columnDefinition = "number(3)")
    private Integer attemptCount = Integer.valueOf(0);

    /** 마지막으로 시도를 시작한 때. 시작하기 전(PENDING)이면 비어 있다. 하는 중인 채로 오래 멈춘 작업을 찾는 데 쓴다(experienced-db.md 2절 11번) */
    @Column(name = "LAST_ATMPT_DT")
    private LocalDateTime lastAttemptedAt;

    @Column(name = "NEXT_ATMPT_DT")
    private LocalDateTime nextAttemptAt;

    @Column(name = "FAIL_RSN", length = 1000)
    private String failureReason;

    @Column(name = "SEND_DT")
    private LocalDateTime sentAt;

    /** 아직 DB 에 없는 줄인가. DB 에서 읽은 줄은 false. */
    @Transient
    private boolean fresh;

    @Override
    public ExpMailDeliveryKey getId() {
        return new ExpMailDeliveryKey(interviewId, userId);
    }

    @Override
    public boolean isNew() {
        return fresh;
    }
}
