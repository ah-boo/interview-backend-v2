package com.interview.experienced;

import java.time.LocalDateTime;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.Lob;
import javax.persistence.SequenceGenerator;
import javax.persistence.Table;
import javax.persistence.UniqueConstraint;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 경력 지원자의 첨부파일 하나의 글자 추출 결과(지원자 ID × 순번마다 한 줄).
 * 상태: OK(정상) · LOW(글자 적음) · FAILED(실패) · RUNNING(추출 중). 원본 파일은 저장하지 않는다(다시 추출할 때 가져오는 곳에서 다시 받는다).
 */
@Entity
@Table(name = "IV_EX_ATTACH", uniqueConstraints = @UniqueConstraint(name = "UK_IV_EX_ATTACH", columnNames = { "APPLICANT_ID", "SEQ_NO" }))
@Getter
@Setter
@NoArgsConstructor
public class ExpAttachment {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "ivExAttachSeq")
    @SequenceGenerator(name = "ivExAttachSeq", sequenceName = "IV_EX_ATTACH_SEQ", allocationSize = 1)
    @Column(name = "ID")
    private Long id;

    @Column(name = "APPLICANT_ID", nullable = false, length = 50)
    private String applicantId;

    @Column(name = "SEQ_NO", nullable = false)
    private int seq;

    /** 추출 방식: TEXT(텍스트 추출) · OCR(글자 인식). */
    @Column(name = "EXTRACT_METHOD", length = 10)
    private String method;

    @Column(name = "STATUS", nullable = false, length = 10)
    private String status;

    /** 정상이 아닌 까닭의 코드(SHORT, TIMEOUT, LOCKED, UNSUPPORTED, ERROR). 정상이면 빈 값. */
    @Column(name = "REASON_CODE", length = 20)
    private String reasonCode;

    /** 뽑은 글. */
    @Lob
    @Column(name = "EXTRACTED_TEXT")
    private String text;

    /** 화면에서 "다시 추출"한 횟수. 가져올 때의 추출은 0. */
    @Column(name = "ROUND_NO", nullable = false)
    private int round;

    @Column(name = "REEXTRACTED_BY", length = 100)
    private String reextractedBy;

    /** 추출이 끝난 때. */
    @Column(name = "EXTRACTED_AT")
    private LocalDateTime extractedAt;

    /** 추출을 시작한 때(RUNNING 이 된 때). */
    @Column(name = "STARTED_AT")
    private LocalDateTime startedAt;
}
