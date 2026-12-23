package com.interview.newgrad.applicant.entity;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.Index;
import javax.persistence.Lob;
import javax.persistence.Table;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 수상경력. 새 DB 구상의 표 `ITV_NEW_APLCNT_AWD`(`docs/db-v2/20261204/new-grad-db.md` 3.7절. 2026-12-05).
 * 키는 (채용 시즌, 접수번호, 순서 번호)이고 다시 올리면 줄을 지우고 새로 넣는다.
 * 칸은 설계의 생성 스크립트(`new-grad-db.sql`)에서 옮겼다. 엑셀의 열 ↔ 칸은 `newgrad-columns.yml` 에 있다.
 */
@Entity
@Table(name = "ITV_NEW_APLCNT_AWD", indexes = @Index(name = "IX_ITV_NEW_APLCNT_AWD_01", columnList = "RECRT_ID, REG_DT"))
@Getter
@Setter
@NoArgsConstructor
public class NewGradApplicantAward extends NewGradApplicantSeqRow {

    /** 구분 */
    @Column(name = "AWD_TYPE", length = 20)
    private String awardType;

    /** 수상년월 'YYYYMM' */
    @Column(name = "AWD_YYYYMM", length = 6)
    private String awardYearMonth;

    /** 수상명 */
    @Column(name = "AWD_NM", length = 200)
    private String awardName;

    /** 수상단체 */
    @Column(name = "AWD_ORG", length = 100)
    private String awardOrganization;

    /** 수상상세설명 */
    @Lob
    @Column(name = "AWD_DTL")
    private String awardDetail;
}
