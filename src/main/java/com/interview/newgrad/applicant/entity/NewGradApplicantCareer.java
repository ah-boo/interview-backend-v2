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
 * 경력사항. 새 DB 구상의 표 `ITV_NEW_APLCNT_CARR`(`docs/db-v2/20261204/new-grad-db.md` 3.9절. 2026-12-05).
 * 키는 (채용 시즌, 접수번호, 순서 번호)이고 다시 올리면 줄을 지우고 새로 넣는다.
 * 칸은 설계의 생성 스크립트(`new-grad-db.sql`)에서 옮겼다. 엑셀의 열 ↔ 칸은 `newgrad-columns.yml` 에 있다.
 */
@Entity
@Table(name = "ITV_NEW_APLCNT_CARR", indexes = @Index(name = "IX_ITV_NEW_APLCNT_CARR_01", columnList = "RECRT_ID, REG_DT"))
@Getter
@Setter
@NoArgsConstructor
public class NewGradApplicantCareer extends NewGradApplicantSeqRow {

    /** 근무처 */
    @Column(name = "CMPNY_NM", length = 100)
    private String companyName;

    /** 재직여부 Y · N */
    @Column(name = "EMPL_YN", length = 1)
    private String isEmployed;

    /** 입사년월 'YYYYMM' */
    @Column(name = "ENTR_YYYYMM", length = 6)
    private String joinYearMonth;

    /** 퇴직년월 'YYYYMM'. 재직 중이면 NULL */
    @Column(name = "RETR_YYYYMM", length = 6)
    private String leaveYearMonth;

    /** 부서명 */
    @Column(name = "DEPT", length = 100)
    private String department;

    /** 직위 */
    @Column(name = "POS", length = 50)
    private String position;

    /** 직무 */
    @Column(name = "JOB_DUTY", length = 100)
    private String jobDuty;

    /** 소재지 */
    @Column(name = "LOC", length = 100)
    private String location;

    /** 인턴여부 Y · N */
    @Column(name = "INTERN_YN", length = 1)
    private String isIntern;

    /** 경력상세설명 */
    @Lob
    @Column(name = "CARR_DTL")
    private String careerDetail;
}
