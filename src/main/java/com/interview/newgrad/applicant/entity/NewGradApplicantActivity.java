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
 * 대내외활동. 새 DB 구상의 표 `ITV_NEW_APLCNT_ACT`(`docs/db-v2/20261204/new-grad-db.md` 3.8절. 2026-12-05).
 * 키는 (채용 시즌, 접수번호, 순서 번호)이고 다시 올리면 줄을 지우고 새로 넣는다.
 * 칸은 설계의 생성 스크립트(`new-grad-db.sql`)에서 옮겼다. 엑셀의 열 ↔ 칸은 `newgrad-columns.yml` 에 있다.
 */
@Entity
@Table(name = "ITV_NEW_APLCNT_ACT", indexes = @Index(name = "IX_ITV_NEW_APLCNT_ACT_01", columnList = "RECRT_ID, REG_DT"))
@Getter
@Setter
@NoArgsConstructor
public class NewGradApplicantActivity extends NewGradApplicantSeqRow {

    /** GBNCD(구분의 코드로 본다. 확인 필요) */
    @Column(name = "CTGR_CD", length = 20)
    private String categoryCode;

    /** 구분 */
    @Column(name = "CTGR", length = 20)
    private String category;

    /** 활동구분 */
    @Column(name = "ACT_TYPE", length = 30)
    private String activityType;

    /** 시작년월 'YYYYMM' */
    @Column(name = "STRT_YYYYMM", length = 6)
    private String startYearMonth;

    /** 종료년월 'YYYYMM' */
    @Column(name = "END_YYYYMM", length = 6)
    private String endYearMonth;

    /** 활동명 */
    @Column(name = "ACT_NM", length = 200)
    private String activityName;

    /** 활동상세설명 */
    @Lob
    @Column(name = "ACT_DTL")
    private String activityDetail;
}
