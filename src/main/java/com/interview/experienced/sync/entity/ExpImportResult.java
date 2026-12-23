package com.interview.experienced.sync.entity;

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
 * 경력 불러오기 결과(지원자별). 새 DB 구상의 표 `ITV_EXP_APLCNT_IMP_RSLT`(`docs/db-v2/20261204/experienced-db.md` 3.10절. 2026-12-05).
 * 불러오기 한 번 × 뷰에 있던 지원자 한 명. 새로 받았는지(NEW), 우리 쪽에 이미 있어 건너뛰었는지(EXISTS) 남긴다.
 */
@Entity
@Table(name = "ITV_EXP_APLCNT_IMP_RSLT", indexes = @Index(name = "IX_ITV_EXP_APLCNT_IMP_RSLT_01", columnList = "APLCNT_NO"))
@IdClass(ExpImportResultKey.class)
@Getter
@Setter
@NoArgsConstructor
public class ExpImportResult extends AuditedRow implements Persistable<ExpImportResultKey> {

    public static final String NEW = "NEW";
    public static final String EXISTS = "EXISTS";
    /** 수정됨: 받은 내용이 우리가 받아 둔 것과 달라 딸린 것을 지우고 새로 만들었다(2026-12-17) */
    public static final String UPDATED = "UPDATED";

    /** 어느 불러오기인가 → ITV_EXP_APLCNT_IMP.IMP_ID */
    @Id
    @Column(name = "IMP_ID", length = 20)
    private String importId;

    /** 지원자ID */
    @Id
    @Column(name = "APLCNT_NO", length = 20)
    private String applicantNumber;

    /** 결과 NEW(새로 받음) · EXISTS(우리 쪽에 이미 있어 건너뜀) */
    @Column(name = "RSLT_CD", nullable = false, length = 20)
    private String resultCode;

    /** 그때 뷰의 이름. 건너뛴 지원자도 목록에서 누구인지 보이게 남긴다 */
    @Column(name = "APLCNT_NM", length = 50)
    private String applicantName;

    /** 지원자 이름 암호문. 사내에서 암호화를 붙일 때 채운다(지금은 늘 비어 있다. docs/db-naming-rule.md 2.6절) */
    @Column(name = "APLCNT_NM_ENC", length = 300)
    private String applicantNameEncrypted;

    /** 지원자 이름 해시. 같은 값을 찾을 때 쓴다(지금은 늘 비어 있다) */
    @Column(name = "APLCNT_NM_HASH", length = 300)
    private String applicantNameHash;

    /** NEW 이면 그때 정한 유형 코드(유형이 없으면 비어 있다). EXISTS 이면 비어 있다 */
    @Column(name = "APLCNT_TYPE", length = 30)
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
