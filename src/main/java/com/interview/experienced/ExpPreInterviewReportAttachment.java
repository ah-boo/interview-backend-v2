package com.interview.experienced;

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
 * 사전 리포트 하나가 첨부파일 하나를 어떻게 썼는지. 새 DB 구상의 표 `experienced_pre_interview_report_attachment`
 * (`docs/db-v2/20261204/experienced-db.md` 3.14절. 2026-12-05). 사전 리포트를 만들기 시작할 때 그 지원자의 첨부파일마다 한 줄씩 넣는다.
 */
@Entity
@Table(name = "experienced_pre_interview_report_attachment", indexes = @Index(name = "exp_pre_interview_report_attachment_attachment_id_index", columnList = "attachment_id"))
@IdClass(ExpPreInterviewReportAttachmentKey.class)
@Getter
@Setter
@NoArgsConstructor
public class ExpPreInterviewReportAttachment extends AuditedRow implements Persistable<ExpPreInterviewReportAttachmentKey> {

    public static final String USED = "USED";
    public static final String FAILED = "FAILED";
    public static final String LOW = "LOW";
    public static final String DOWNLOAD_FAILED = "DOWNLOAD_FAILED";

    @Id
    @Column(name = "pre_interview_report_id", length = 20)
    private String preInterviewReportId;

    @Id
    @Column(name = "attachment_id", length = 20)
    private String attachmentId;

    /** 그때의 파일명 */
    @Column(name = "file_name", nullable = false, length = 255)
    private String fileName;

    /** 어떻게 썼나 USED(썼다) · FAILED(추출 실패라 뺌) · LOW(글자 적음이라 뺌) · DOWNLOAD_FAILED(받지 못해 뺌) */
    @Column(name = "usage_status", nullable = false, length = 20)
    private String usageStatus;

    /** 쓴 추출 회차. 쓰지 못했으면 NULL */
    @Column(name = "used_extraction_round", columnDefinition = "number(5)")
    private Integer usedExtractionRound;

    @Transient
    private boolean fresh;

    @Override
    public ExpPreInterviewReportAttachmentKey getId() {
        return new ExpPreInterviewReportAttachmentKey(preInterviewReportId, attachmentId);
    }

    @Override
    public boolean isNew() {
        return fresh;
    }
}
