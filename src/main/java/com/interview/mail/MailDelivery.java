package com.interview.mail;

import java.time.LocalDateTime;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.EnumType;
import javax.persistence.Enumerated;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.Index;
import javax.persistence.Lob;
import javax.persistence.SequenceGenerator;
import javax.persistence.Table;
import javax.persistence.UniqueConstraint;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** 면접 한 건에서 면접위원 한 명에게 보내는 메일 한 통과 그 발송 상태. 면접 × 사번마다 하나(한 번만 보낸다). */
@Entity
@Table(name = "IV_MAIL_DELIVERY", uniqueConstraints = {
        @UniqueConstraint(name = "UK_IV_MAIL_DELIVERY", columnNames = { "INTERVIEW_ID", "EMPLOYEE_NO" }) }, indexes = {
                @Index(name = "IX_IV_MAIL_DELIVERY_ST", columnList = "STATUS") })
@Getter
@Setter
@NoArgsConstructor
public class MailDelivery {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "ivMailDeliverySeq")
    @SequenceGenerator(name = "ivMailDeliverySeq", sequenceName = "IV_MAIL_DELIVERY_SEQ", allocationSize = 1)
    @Column(name = "ID")
    private Long id;

    @Column(name = "INTERVIEW_ID", nullable = false)
    private Long interviewId;

    @Column(name = "EMPLOYEE_NO", nullable = false, length = 50)
    private String employeeNo;

    /** 받는 사람의 사내 메일 아이디(녹스 아이디). 없으면 비어 있고, 그 메일은 FAILED 다. */
    @Column(name = "RECIPIENT_ID", length = 200)
    private String recipientId;

    @Column(name = "RECIPIENT_NAME", length = 200)
    private String recipientName;

    @Column(name = "SUBJECT", length = 500)
    private String subject;

    @Lob
    @Column(name = "BODY")
    private String body;

    @Enumerated(EnumType.STRING)
    @Column(name = "STATUS", nullable = false, length = 20)
    private MailStatus status;

    @Column(name = "ATTEMPTS", nullable = false)
    private int attempts;

    /** RETRY 일 때 다시 보낼 시각. */
    @Column(name = "NEXT_RETRY_AT")
    private LocalDateTime nextRetryAt;

    @Column(name = "SENT_AT")
    private LocalDateTime sentAt;

    @Column(name = "ERROR_MESSAGE", length = 1000)
    private String errorMessage;

    @Column(name = "CREATED_AT", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "UPDATED_AT", nullable = false)
    private LocalDateTime updatedAt;
}
