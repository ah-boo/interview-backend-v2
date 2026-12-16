package com.interview.experienced;

import java.time.LocalDateTime;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.Id;
import javax.persistence.Index;
import javax.persistence.Lob;
import javax.persistence.Table;

import org.hibernate.annotations.GenericGenerator;
import org.hibernate.annotations.Parameter;

import com.interview.agentconfig.AuditedRow;
import com.interview.common.DatedIdGenerator;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 경력 첨부파일 하나. 새 DB 구상의 표 `experienced_applicant_attachment`(`docs/db-v2/20261204/experienced-db.md` 3.8절. 2026-12-05).
 * 목록(원본 정보)은 불러올 때 새 지원자의 것만 넣고, 원본 파일은 불러오기 트랜잭션이 끝난 뒤 하나씩 받아 파일 저장소({@link AttachmentStore})에 둔다.
 * 여기에는 원본 정보와 마지막 추출 결과만 둔다(원본 파일은 DB 에 넣지 않는다).
 * - 상태: WAITING(받기 전) · DOWNLOAD_FAILED(받기 실패) · RUNNING(추출 중) · OK(정상) · LOW(글자 적음) · FAILED(추출 실패).
 * - 회차는 처음 1이고, 다시 받거나 다시 추출할 때마다 1씩 는다. 다시 추출한 사람 · 때는 수정아이디 · 수정일에 남는다.
 * - 지우지 않은 줄끼리 (지원자ID, 순번)은 겹치지 않는다. 설계는 함수 유니크 인덱스로 막는데 JPA 와 H2 로는 적을 수 없어 서버가 지킨다
 *   (목록은 새 지원자를 받을 때 한 번만 넣는다. {@link ExpAttachments}).
 */
@Entity
@Table(name = "experienced_applicant_attachment", indexes = @Index(name = "exp_applicant_attachment_applicant_number_index", columnList = "applicant_number, sequence_number"))
@Getter
@Setter
@NoArgsConstructor
public class ExpAttachment extends AuditedRow {

    public static final String WAITING = "WAITING";
    public static final String DOWNLOAD_FAILED = "DOWNLOAD_FAILED";
    public static final String RUNNING = "RUNNING";
    public static final String OK = "OK";
    public static final String LOW = "LOW";
    public static final String FAILED = "FAILED";

    @Id
    @GeneratedValue(generator = "expAttachmentId")
    @GenericGenerator(name = "expAttachmentId", strategy = DatedIdGenerator.STRATEGY, parameters = {
            @Parameter(name = "sequence_name", value = "experienced_sequence"),
            @Parameter(name = "increment_size", value = "1"),
            @Parameter(name = DatedIdGenerator.PREFIX, value = "EXA") })
    @Column(name = "attachment_id", length = 20)
    private String id;

    /** 지원자ID */
    @Column(name = "applicant_number", nullable = false, length = 20)
    private String applicantNumber;

    /** 순번. 뷰가 준 값 그대로 */
    @Column(name = "sequence_number", nullable = false, precision = 10)
    private Integer sequenceNumber;

    /** 원본 파일 키. 그 파일을 받을 때 쓰는 뷰의 값(임시: 칸 이름 · 길이는 뷰를 받고 맞춘다) */
    @Column(name = "source_file_key", nullable = false, length = 200)
    private String sourceFileKey;

    /** 문서유형(이력서 · 경력기술서 · 포트폴리오 등) */
    @Column(name = "document_type", length = 30)
    private String documentType;

    /** 파일명 */
    @Column(name = "file_name", nullable = false, length = 255)
    private String fileName;

    /** 파일크기(byte). 뷰가 준 값 */
    @Column(name = "file_size", precision = 19)
    private Long fileSize;

    /** 원본 형식 WORD · PPT · PDF · IMAGE · OTHER. 파일명의 확장자로 정한다 */
    @Column(name = "file_kind", nullable = false, length = 20)
    private String fileKind;

    /** 파일 저장소 안의 원본 위치. 받기 전 · 받기 실패면 비어 있다 */
    @Column(name = "storage_path", length = 500)
    private String storagePath;

    @Column(name = "extraction_status", nullable = false, length = 20)
    private String status = WAITING;

    /** 추출 방법 TEXT(텍스트 추출) · OCR. 추출을 시작하기 전에는 비어 있다 */
    @Column(name = "extraction_method", length = 10)
    private String method;

    /** 뽑힌 글. 사람이 고치지 않는다 */
    @Lob
    @Column(name = "extracted_text")
    private String text;

    /** 받기 실패 · 추출 실패 · 글자 적음의 까닭 */
    @Column(name = "failure_reason", length = 1000)
    private String failureReason;

    /** 추출 회차. 처음 1, 다시 받거나 다시 추출할 때마다 1씩 늘린다 */
    @Column(name = "extraction_round", nullable = false, columnDefinition = "number(5)")
    private Integer round = Integer.valueOf(1);

    /**
     * 지금 글(extracted_text)을 처음 뽑은 회차. 글이 없으면 비어 있다. 다시 추출한 글이 앞과 같으면 그대로 둔다(2026-12-16):
     * 사전 리포트가 쓴 글이 바뀌었는지를 회차가 아니라 이 값으로 견준다.
     */
    @Column(name = "extracted_text_round", columnDefinition = "number(5)")
    private Integer textRound;

    /** 마지막으로 받기 · 추출을 시작한 때. 받기 전이거나 추출 순서를 기다리면 비어 있다. 받는 중 · 추출 중에 멈춘 줄을 다시 집어 가는 데 쓴다(experienced-db.md 2절 11번) */
    @Column(name = "last_attempted_at")
    private LocalDateTime lastAttemptedAt;

    /** 마지막 추출이 끝난 때 */
    @Column(name = "extracted_at")
    private LocalDateTime extractedAt;

    /** 받는 중이거나 추출하는 중인가(아직 결과가 없다). */
    public boolean isBusy() {
        return WAITING.equals(status) || RUNNING.equals(status);
    }

    /** 지금 글의 회차(textRound). 적힌 것이 없으면 추출 회차. */
    public Integer usedRound() {
        return textRound == null ? round : textRound;
    }
}
