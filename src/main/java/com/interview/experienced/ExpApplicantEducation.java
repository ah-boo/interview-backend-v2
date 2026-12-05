package com.interview.experienced;

import java.time.LocalDateTime;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.Table;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 경력 학력. 새 DB 구상의 표 `experienced_applicant_education`(`docs/db-v2/20261204/experienced-db.md` 3.2절. 2026-12-05).
 * 키는 (지원자ID, 순번)이다. 유형 판정(박사 · 석사)에 쓴다.
 */
@Entity
@Table(name = "experienced_applicant_education")
@Getter
@Setter
@NoArgsConstructor
public class ExpApplicantEducation extends ExpApplicantSeqRow {

    /** 구분(학사 · 석사 · 박사 · 석박사통합 등). 받은 글자 그대로 */
    @Column(name = "education_level", length = 30)
    private String educationLevel;

    /** 최종학력 Y · N */
    @Column(name = "is_final_education", length = 1)
    private String finalEducation;

    /** 석박사통합 Y · N */
    @Column(name = "is_integrated_phd", length = 1)
    private String integratedPhd;

    /** 학교명 */
    @Column(name = "school_name", length = 100)
    private String schoolName;

    /** 소재지 */
    @Column(name = "school_location", length = 100)
    private String schoolLocation;

    /** 전공계열 */
    @Column(name = "major_field", length = 50)
    private String majorField;

    /** 전공 */
    @Column(name = "major_name", length = 100)
    private String majorName;

    /** 입학일 */
    @Column(name = "admission_at")
    private LocalDateTime admissionAt;

    /** 졸업일 */
    @Column(name = "graduation_at")
    private LocalDateTime graduationAt;

    /** 졸업여부(졸업 · 수료 · 재학 · 중퇴). 받은 글자 그대로. 유형 판정은 "졸업"만 인정한다 */
    @Column(name = "graduation_status", length = 20)
    private String graduationStatus;

    /** 지도교수 */
    @Column(name = "advisor", length = 50)
    private String advisor;

    /** 연구실 */
    @Column(name = "lab_name", length = 100)
    private String labName;
}
