package com.interview.newgrad.applicant.entity;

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
 * 기본사항. 새 DB 구상의 표 `ITV_NEW_APLCNT_INFO`(`docs/db-v2/20261204/new-grad-db.md` 3.3절. 2026-12-05).
 * 키는 (채용 시즌, 접수번호)이고 다시 올리면 줄을 지우고 새로 넣는다. 기본사항의 나머지 칸. 신입 지원자 표와 함께 바뀐다. 병역 여덟 칸은 2026-12-15 부터 저장하고, 학교지역은 블라인드라 칸이 없다.
 * 칸은 설계의 생성 스크립트(`new-grad-db.sql`)에서 옮겼다. 엑셀의 열 ↔ 칸은 `newgrad-columns.yml` 에 있다.
 */
@Entity
@Table(name = "ITV_NEW_APLCNT_INFO", indexes = @Index(name = "IX_ITV_NEW_APLCNT_INFO_01", columnList = "RECRT_ID, REG_DT"))
@Getter
@Setter
@NoArgsConstructor
public class NewGradApplicantBasic extends NewGradApplicantRow {

    /** 진행단계 */
    @Column(name = "PROG_STAGE", length = 50)
    private String progressStage;

    /** 합불상태 */
    @Column(name = "PASS_STAT", length = 50)
    private String passStatus;

    /** 지원부문_1(지원부문과 별도 항목. 뜻 확인 필요) */
    @Column(name = "APLY_DIV_1", length = 50)
    private String applyDivision1;

    /** 그룹직군_1(그룹직군과 별도 항목. 뜻 확인 필요) */
    @Column(name = "JOB_GRP_1", length = 50)
    private String jobGroup1;

    /** 전공계열 */
    @Column(name = "MAJOR_FIELD", length = 50)
    private String majorField;

    /** 희망직군1 */
    @Column(name = "DSRD_JOB_1", length = 50)
    private String desiredJob1;

    /** 희망직군2 */
    @Column(name = "DSRD_JOB_2", length = 50)
    private String desiredJob2;

    /** 희망직군3 */
    @Column(name = "DSRD_JOB_3", length = 50)
    private String desiredJob3;

    /** 희망지역1 */
    @Column(name = "DSRD_RGN_1", length = 50)
    private String desiredRegion1;

    /** 희망지역2 */
    @Column(name = "DSRD_RGN_2", length = 50)
    private String desiredRegion2;

    /** 희망지역3 */
    @Column(name = "DSRD_RGN_3", length = 50)
    private String desiredRegion3;

    /** 취미및특기 */
    @Column(name = "HOBBY_SKILL", length = 200)
    private String hobbyAndSkill;

    /** 존경인물 */
    @Column(name = "RSPCT_PERSON", length = 100)
    private String respectedPerson;

    /** 존경이유 */
    @Lob
    @Column(name = "RSPCT_RSN")
    private String respectedReason;

    /** 검사유형 */
    @Column(name = "TEST_TYPE", length = 50)
    private String testType;

    /** 지원공고번호 */
    @Column(name = "JOB_POST_NO", length = 50)
    private String jobPostingNumber;

    /** 최종학력 */
    @Column(name = "FINAL_EDU", length = 50)
    private String finalEducation;

    /** 지원학력 */
    @Column(name = "APLY_EDU", length = 50)
    private String applyEducation;

    /** 입학년월 'YYYYMM' */
    @Column(name = "ADMS_YYYYMM", length = 6)
    private String admissionYearMonth;

    /** 졸업년월 'YYYYMM' */
    @Column(name = "GRDT_YYYYMM", length = 6)
    private String graduationYearMonth;

    /** 졸업여부 */
    @Column(name = "GRDT_STAT", length = 20)
    private String graduationStatus;

    /** 학교명 */
    @Column(name = "SCHL_NM", length = 100)
    private String schoolName;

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

    /** 전공이수학점 */
    @Column(name = "MAJOR_CRDT", precision = 5, scale = 1)
    private BigDecimal majorCredit;

    /** 전공평균평점 */
    @Column(name = "MAJOR_GPA_AVG", precision = 5, scale = 2)
    private BigDecimal majorGradePointAverage;

    /** 전공만점 */
    @Column(name = "MAJOR_GPA_MAX", precision = 5, scale = 2)
    private BigDecimal majorGradePointMaximum;

    /** 전공환산학점 */
    @Column(name = "MAJOR_GPA_CONV", precision = 5, scale = 2)
    private BigDecimal majorGradePointConverted;

    /** 교양기타이수학점 */
    @Column(name = "LBRL_CRDT", precision = 5, scale = 1)
    private BigDecimal liberalCredit;

    /** 교양기타평균평점 */
    @Column(name = "LBRL_GPA_AVG", precision = 5, scale = 2)
    private BigDecimal liberalGradePointAverage;

    /** 교양기타만점 */
    @Column(name = "LBRL_GPA_MAX", precision = 5, scale = 2)
    private BigDecimal liberalGradePointMaximum;

    /** 교양기타환산학점 */
    @Column(name = "LBRL_GPA_CONV", precision = 5, scale = 2)
    private BigDecimal liberalGradePointConverted;

    /** 전체이수학점 */
    @Column(name = "TOT_CRDT", precision = 5, scale = 1)
    private BigDecimal totalCredit;

    /** 전체평균평점 */
    @Column(name = "TOT_GPA_AVG", precision = 5, scale = 2)
    private BigDecimal totalGradePointAverage;

    /** 전체만점 */
    @Column(name = "TOT_GPA_MAX", precision = 5, scale = 2)
    private BigDecimal totalGradePointMaximum;

    /** 전체환산학점 */
    @Column(name = "TOT_GPA_CONV", precision = 5, scale = 2)
    private BigDecimal totalGradePointConverted;

    /** 주요활동사항 */
    @Lob
    @Column(name = "MAIN_ACT")
    private String mainActivities;

    /** 병역사항(군필 · 미필 · 면제 · 비대상) */
    @Column(name = "MIL_SVC_STAT", length = 20)
    private String militaryServiceStatus;

    /** 비대상면제구분 */
    @Column(name = "MIL_EXMP_TYPE", length = 20)
    private String militaryExemptionType;

    /** 면제세부사유 */
    @Column(name = "MIL_EXMP_RSN", length = 200)
    private String militaryExemptionReason;

    /** 군별 */
    @Column(name = "MIL_BRANCH", length = 20)
    private String militaryBranch;

    /** 전역구분 */
    @Column(name = "MIL_DSCHG_TYPE", length = 20)
    private String militaryDischargeType;

    /** 전역계급 */
    @Column(name = "MIL_DSCHG_RANK", length = 20)
    private String militaryDischargeRank;

    /** 입대일 */
    @Column(name = "MIL_ENLST_DT")
    private LocalDateTime militaryEnlistedAt;

    /** 전역일 */
    @Column(name = "MIL_DSCHG_DT")
    private LocalDateTime militaryDischargedAt;

    /** 필수어학 */
    @Column(name = "REQD_LANG", length = 100)
    private String requiredLanguage;

    /** 필수어학 응시일자 */
    @Column(name = "REQD_LANG_TEST_DT")
    private LocalDateTime requiredLanguageTestAt;

    /** 필수어학 등급 */
    @Column(name = "REQD_LANG_GRD", length = 30)
    private String requiredLanguageGrade;

    /** 필수어학 응시장소 */
    @Column(name = "REQD_LANG_TEST_LOC", length = 100)
    private String requiredLanguageTestLocation;

    /** 필수어학 자격번호 */
    @Column(name = "REQD_LANG_CERT_NO", length = 50)
    private String requiredLanguageCertificateNumber;
}
