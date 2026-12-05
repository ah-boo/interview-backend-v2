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
 * 경력 불러오기 결과(지원자별). 새 DB 구상의 표 `experienced_applicant_import_result`(`docs/db-v2/20261204/experienced-db.md` 3.10절. 2026-12-05).
 * 불러오기 한 번 × 뷰에 있던 지원자 한 명. 새로 받았는지(NEW), 우리 쪽에 이미 있어 건너뛰었는지(EXISTS) 남긴다.
 */
@Entity
@Table(name = "experienced_applicant_import_result", indexes = @Index(name = "exp_applicant_import_result_applicant_number_index", columnList = "applicant_number"))
@IdClass(ExpImportResultKey.class)
@Getter
@Setter
@NoArgsConstructor
public class ExpImportResult extends AuditedRow implements Persistable<ExpImportResultKey> {

    public static final String NEW = "NEW";
    public static final String EXISTS = "EXISTS";

    /** 어느 불러오기인가 → experienced_applicant_import.import_id */
    @Id
    @Column(name = "import_id", length = 20)
    private String importId;

    /** 지원자ID */
    @Id
    @Column(name = "applicant_number", length = 20)
    private String applicantNumber;

    /** 결과 NEW(새로 받음) · EXISTS(우리 쪽에 이미 있어 건너뜀) */
    @Column(name = "result_code", nullable = false, length = 20)
    private String resultCode;

    /** 그때 뷰의 이름. 건너뛴 지원자도 목록에서 누구인지 보이게 남긴다 */
    @Column(name = "applicant_name", length = 50)
    private String applicantName;

    /** NEW 이면 그때 정한 유형 코드(유형이 없으면 비어 있다). EXISTS 이면 비어 있다 */
    @Column(name = "applicant_type", length = 30)
    private String applicantType;

    @Transient
    private boolean fresh;

    @Override
    public ExpImportResultKey getId() {
        return new ExpImportResultKey(importId, applicantNumber);
    }

    @Override
    public boolean isNew() {
        return fresh;
    }
}
