package com.interview.newgrad.applicant.entity;

import java.math.BigDecimal;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.Index;
import javax.persistence.Lob;
import javax.persistence.Table;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 학력사항. 새 DB 구상의 표 `ITV_NEW_APLCNT_EDU`(`docs/db-v2/20261204/new-grad-db.md` 3.4절. 2026-12-05).
 * 키는 (채용 시즌, 접수번호, 순서 번호)이고 다시 올리면 줄을 지우고 새로 넣는다. 학교지역 칸은 자리만 있고 값은 읽지 않는다(블라인드).
 * 칸은 설계의 생성 스크립트(`new-grad-db.sql`)에서 옮겼다. 엑셀의 열 ↔ 칸은 `newgrad-columns.yml` 에 있다.
 */
@Entity
@Table(name = "ITV_NEW_APLCNT_EDU", indexes = @Index(name = "IX_ITV_NEW_APLCNT_EDU_01", columnList = "RECRT_ID, REG_DT"))
@Getter
@Setter
@NoArgsConstructor
public class NewGradApplicantEducation extends NewGradApplicantSeqRow {

    /** 학력 */
    @Column(name = "EDU_LVL", length = 30)
    private String educationLevel;

    /** 입학년월 'YYYYMM' */
    @Column(name = "ADMS_YYYYMM", length = 6)
    private String admissionYearMonth;

    /** 졸업년월 'YYYYMM' */
    @Column(name = "GRDT_YYYYMM", length = 6)
    private String graduationYearMonth;

    /** 졸업여부 */
    @Column(name = "GRDT_STAT", length = 20)
    private String graduationStatus;

    /** 학교코드 */
    @Column(name = "SCHL_CD", length = 20)
    private String schoolCode;

    /** 학교명 */
    @Column(name = "SCHL_NM", length = 100)
    private String schoolName;

    /** 지원학력여부 Y · N */
    @Column(name = "APLY_EDU_YN", length = 1)
    private String isApplyEducation;

    /** 전공계열 */
    @Column(name = "MAJOR_FIELD", length = 50)
    private String majorField;

    /** 전공명 */
    @Column(name = "MAJOR_NM", length = 100)
    private String majorName;

    /** 단과대학 */
    @Column(name = "COLG_NM", length = 100)
    private String collegeName;

    /** 만점학점 */
    @Column(name = "GPA_MAX", precision = 3, scale = 2)
    private BigDecimal gradePointMaximum;

    /** 취득학점 */
    @Column(name = "GPA_EARN", precision = 3, scale = 2)
    private BigDecimal gradePointEarned;

    /** 환산학점 */
    @Column(name = "GPA_CONV", precision = 5, scale = 2)
    private BigDecimal gradePointConverted;

    /** 학업과정중특기사항 */
    @Lob
    @Column(name = "ACAD_NOTE")
    private String academicNote;

    /** 석사이상세부전공 */
    @Column(name = "GRAD_DTL_MAJOR", length = 100)
    private String graduateDetailMajor;

    /** 석사이상논문명 */
    @Column(name = "GRAD_THESIS_TITLE", length = 300)
    private String graduateThesisTitle;

    /** 지도교수 */
    @Column(name = "ADVSR", length = 50)
    private String advisor;

    /** 지도교수 암호문. 사내에서 암호화를 붙일 때 채운다(지금은 늘 비어 있다. docs/db-naming-rule.md 2.6절) */
    @Column(name = "ADVSR_ENC", length = 300)
    private String advisorEncrypted;

    /** 지도교수 해시. 같은 값을 찾을 때 쓴다(지금은 늘 비어 있다) */
    @Column(name = "ADVSR_HASH", length = 300)
    private String advisorHash;
}
