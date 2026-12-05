package com.interview.newgrad;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.Index;
import javax.persistence.Lob;
import javax.persistence.Table;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 기본사항. 새 DB 구상의 표 `new_grad_applicant_basic`(`docs/db-v2/20261204/new-grad-db.md` 3.3절. 2026-12-05).
 * 키는 (채용 시즌, 접수번호)이고 다시 올리면 줄을 지우고 새로 넣는다. 기본사항의 나머지 칸. 신입 지원자 표와 함께 바뀐다. 병역 · 학교지역 칸은 자리만 있고 값은 읽지 않는다(블라인드).
 * 칸은 설계의 생성 스크립트(`new-grad-db.sql`)에서 옮겼다. 엑셀의 열 ↔ 칸은 `newgrad-columns.yml` 에 있다.
 */
@Entity
@Table(name = "new_grad_applicant_basic", indexes = @Index(name = "new_grad_applicant_basic_created_at_index", columnList = "recruitment_id, created_at"))
@Getter
@Setter
@NoArgsConstructor
public class NewGradApplicantBasic extends NewGradApplicantRow {

    /** 진행단계 */
    @Column(name = "progress_stage", length = 50)
    private String progressStage;

    /** 합불상태 */
    @Column(name = "pass_status", length = 50)
    private String passStatus;

    /** 지원부문_1(지원부문과 별도 항목. 뜻 확인 필요) */
    @Column(name = "apply_division_1", length = 50)
    private String applyDivision1;

    /** 그룹직군_1(그룹직군과 별도 항목. 뜻 확인 필요) */
    @Column(name = "job_group_1", length = 50)
    private String jobGroup1;

    /** 전공계열 */
    @Column(name = "major_field", length = 50)
    private String majorField;

    /** 희망직군1 */
    @Column(name = "desired_job_1", length = 50)
    private String desiredJob1;

    /** 희망직군2 */
    @Column(name = "desired_job_2", length = 50)
    private String desiredJob2;

    /** 희망직군3 */
    @Column(name = "desired_job_3", length = 50)
    private String desiredJob3;

    /** 희망지역1 */
    @Column(name = "desired_region_1", length = 50)
    private String desiredRegion1;

    /** 희망지역2 */
    @Column(name = "desired_region_2", length = 50)
    private String desiredRegion2;

    /** 희망지역3 */
    @Column(name = "desired_region_3", length = 50)
    private String desiredRegion3;

    /** 취미및특기 */
    @Column(name = "hobby_and_skill", length = 200)
    private String hobbyAndSkill;

    /** 존경인물 */
    @Column(name = "respected_person", length = 100)
    private String respectedPerson;

    /** 존경이유 */
    @Lob
    @Column(name = "respected_reason")
    private String respectedReason;

    /** 검사유형 */
    @Column(name = "test_type", length = 50)
    private String testType;

    /** 지원공고번호 */
    @Column(name = "job_posting_number", length = 50)
    private String jobPostingNumber;

    /** 최종학력 */
    @Column(name = "final_education", length = 50)
    private String finalEducation;

    /** 지원학력 */
    @Column(name = "apply_education", length = 50)
    private String applyEducation;

    /** 입학년월 'YYYYMM' */
    @Column(name = "admission_year_month", length = 6)
    private String admissionYearMonth;

    /** 졸업년월 'YYYYMM' */
    @Column(name = "graduation_year_month", length = 6)
    private String graduationYearMonth;

    /** 졸업여부 */
    @Column(name = "graduation_status", length = 20)
    private String graduationStatus;

    /** 학교명 */
    @Column(name = "school_name", length = 100)
    private String schoolName;

    /** 전공명 */
    @Column(name = "major_name", length = 100)
    private String majorName;

    /** 단과대학 */
    @Column(name = "college_name", length = 100)
    private String collegeName;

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

    /** 전공이수학점 */
    @Column(name = "major_credit", precision = 5, scale = 1)
    private BigDecimal majorCredit;

    /** 전공평균평점 */
    @Column(name = "major_grade_point_average", precision = 5, scale = 2)
    private BigDecimal majorGradePointAverage;

    /** 전공만점 */
    @Column(name = "major_grade_point_maximum", precision = 5, scale = 2)
    private BigDecimal majorGradePointMaximum;

    /** 전공환산학점 */
    @Column(name = "major_grade_point_converted", precision = 5, scale = 2)
    private BigDecimal majorGradePointConverted;

    /** 교양기타이수학점 */
    @Column(name = "liberal_credit", precision = 5, scale = 1)
    private BigDecimal liberalCredit;

    /** 교양기타평균평점 */
    @Column(name = "liberal_grade_point_average", precision = 5, scale = 2)
    private BigDecimal liberalGradePointAverage;

    /** 교양기타만점 */
    @Column(name = "liberal_grade_point_maximum", precision = 5, scale = 2)
    private BigDecimal liberalGradePointMaximum;

    /** 교양기타환산학점 */
    @Column(name = "liberal_grade_point_converted", precision = 5, scale = 2)
    private BigDecimal liberalGradePointConverted;

    /** 전체이수학점 */
    @Column(name = "total_credit", precision = 5, scale = 1)
    private BigDecimal totalCredit;

    /** 전체평균평점 */
    @Column(name = "total_grade_point_average", precision = 5, scale = 2)
    private BigDecimal totalGradePointAverage;

    /** 전체만점 */
    @Column(name = "total_grade_point_maximum", precision = 5, scale = 2)
    private BigDecimal totalGradePointMaximum;

    /** 전체환산학점 */
    @Column(name = "total_grade_point_converted", precision = 5, scale = 2)
    private BigDecimal totalGradePointConverted;

    /** 주요활동사항 */
    @Lob
    @Column(name = "main_activities")
    private String mainActivities;

    /** 병역사항(군필 · 미필 · 면제 · 비대상) */
    @Column(name = "military_service_status", length = 20)
    private String militaryServiceStatus;

    /** 비대상면제구분 */
    @Column(name = "military_exemption_type", length = 20)
    private String militaryExemptionType;

    /** 면제세부사유 */
    @Column(name = "military_exemption_reason", length = 200)
    private String militaryExemptionReason;

    /** 군별 */
    @Column(name = "military_branch", length = 20)
    private String militaryBranch;

    /** 전역구분 */
    @Column(name = "military_discharge_type", length = 20)
    private String militaryDischargeType;

    /** 전역계급 */
    @Column(name = "military_discharge_rank", length = 20)
    private String militaryDischargeRank;

    /** 입대일 */
    @Column(name = "military_enlisted_at")
    private LocalDateTime militaryEnlistedAt;

    /** 전역일 */
    @Column(name = "military_discharged_at")
    private LocalDateTime militaryDischargedAt;

    /** 필수어학 */
    @Column(name = "required_language", length = 100)
    private String requiredLanguage;

    /** 필수어학 응시일자 */
    @Column(name = "required_language_test_at")
    private LocalDateTime requiredLanguageTestAt;

    /** 필수어학 등급 */
    @Column(name = "required_language_grade", length = 30)
    private String requiredLanguageGrade;

    /** 필수어학 응시장소 */
    @Column(name = "required_language_test_location", length = 100)
    private String requiredLanguageTestLocation;

    /** 필수어학 자격번호 */
    @Column(name = "required_language_certificate_number", length = 50)
    private String requiredLanguageCertificateNumber;
}
