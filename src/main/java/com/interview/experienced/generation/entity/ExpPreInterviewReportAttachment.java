package com.interview.experienced.generation.entity;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.Id;
import javax.persistence.IdClass;
import javax.persistence.Index;
import javax.persistence.Table;
import javax.persistence.Transient;

import org.springframework.data.domain.Persistable;

import com.interview.agentconfig.entity.AuditedRow;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 사전 리포트 하나가 첨부파일 하나를 어떻게 썼는지. 새 DB 구상의 표 `ITV_EXP_PRE_RPT_ATCH`
 * (`docs/db-v2/20261204/experienced-db.md` 3.14절. 2026-12-05). 사전 리포트를 만들기 시작할 때 그 지원자의 첨부파일마다 한 줄씩 넣는다.
 */
@Entity
@Table(name = "ITV_EXP_PRE_RPT_ATCH", indexes = @Index(name = "IX_ITV_EXP_PRE_RPT_ATCH_01", columnList = "ATCH_ID"))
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
    @Column(name = "PRE_RPT_ID", length = 20)
    private String preInterviewReportId;

    @Id
    @Column(name = "ATCH_ID", length = 20)
    private String attachmentId;

    /** 그때의 파일명 */
    @Column(name = "FILE_NM", nullable = false, length = 255)
    private String fileName;

    /** 어떻게 썼나 USED(썼다) · FAILED(추출 실패라 뺌) · LOW(글자 적음이라 뺌) · DOWNLOAD_FAILED(받지 못해 뺌) */
    @Column(name = "USE_STAT", nullable = false, length = 20)
    private String usageStatus;

    /** 쓴 추출 회차. 쓰지 못했으면 NULL */
    @Column(name = "USED_EXTR_RND", columnDefinition = "number(5)")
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
