package com.interview.newgrad;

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
 * 학력사항. 새 DB 구상의 표 `new_grad_applicant_education`(`docs/db-v2/20261204/new-grad-db.md` 3.4절. 2026-12-05).
 * 키는 (채용 시즌, 접수번호, 순서 번호)이고 다시 올리면 줄을 지우고 새로 넣는다. 학교지역 칸은 자리만 있고 값은 읽지 않는다(블라인드).
 * 칸은 설계의 생성 스크립트(`new-grad-db.sql`)에서 옮겼다. 엑셀의 열 ↔ 칸은 `newgrad-columns.yml` 에 있다.
 */
@Entity
@Table(name = "new_grad_applicant_education", indexes = @Index(name = "new_grad_applicant_education_created_at_index", columnList = "recruitment_id, created_at"))
@Getter
@Setter
@NoArgsConstructor
public class NewGradApplicantEducation extends NewGradApplicantSeqRow {

    /** 학력 */
    @Column(name = "education_level", length = 30)
    private String educationLevel;

    /** 입학년월 'YYYYMM' */
    @Column(name = "admission_year_month", length = 6)
    private String admissionYearMonth;

    /** 졸업년월 'YYYYMM' */
    @Column(name = "graduation_year_month", length = 6)
    private String graduationYearMonth;

    /** 졸업여부 */
    @Column(name = "graduation_status", length = 20)
    private String graduationStatus;

    /** 학교코드 */
    @Column(name = "school_code", length = 20)
    private String schoolCode;

    /** 학교명 */
    @Column(name = "school_name", length = 100)
    private String schoolName;

    /** 지원학력여부 Y · N */
    @Column(name = "is_apply_education", length = 1)
    private String isApplyEducation;

    /** 전공계열 */
    @Column(name = "major_field", length = 50)
    private String majorField;

    /** 전공명 */
    @Column(name = "major_name", length = 100)
    private String majorName;

    /** 단과대학 */
    @Column(name = "college_name", length = 100)
    private String collegeName;

    /** 학교지역코드 */
    @Column(name = "school_region_code", length = 20)
    private String schoolRegionCode;

    /** 학교지역 */
    @Column(name = "school_region", length = 50)
    private String schoolRegion;

    /** 만점학점 */
    @Column(name = "grade_point_maximum", precision = 3, scale = 2)
    private BigDecimal gradePointMaximum;

    /** 취득학점 */
    @Column(name = "grade_point_earned", precision = 3, scale = 2)
    private BigDecimal gradePointEarned;

    /** 환산학점 */
    @Column(name = "grade_point_converted", precision = 5, scale = 2)
    private BigDecimal gradePointConverted;

    /** 학업과정중특기사항 */
    @Lob
    @Column(name = "academic_note")
    private String academicNote;

    /** 석사이상세부전공 */
    @Column(name = "graduate_detail_major", length = 100)
    private String graduateDetailMajor;

    /** 석사이상논문명 */
    @Column(name = "graduate_thesis_title", length = 300)
    private String graduateThesisTitle;

    /** 지도교수 */
    @Column(name = "advisor", length = 50)
    private String advisor;
}
