package com.interview.experienced;

import java.time.LocalDateTime;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.Lob;
import javax.persistence.Table;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 경력 근무경력. 새 DB 구상의 표 `experienced_applicant_work_career`(`docs/db-v2/20261204/experienced-db.md` 3.3절. 2026-12-05).
 * 키는 (지원자ID, 순번)이다. 줄이 하나라도 있으면 "근무경력 있음"이다(유형 판정).
 */
@Entity
@Table(name = "experienced_applicant_work_career")
@Getter
@Setter
@NoArgsConstructor
public class ExpApplicantWorkCareer extends ExpApplicantSeqRow {

    /** 기업명 */
    @Column(name = "company_name", length = 100)
    private String companyName;

    /** 재직여부 Y · N */
    @Column(name = "is_employed", length = 1)
    private String employed;

    /** 입사일 */
    @Column(name = "join_at")
    private LocalDateTime joinAt;

    /** 퇴사일. 재직 중이면 비어 있다 */
    @Column(name = "leave_at")
    private LocalDateTime leaveAt;

    /** 대표경력 Y · N */
    @Column(name = "is_main_career", length = 1)
    private String mainCareer;

    /** 직책 */
    @Column(name = "job_title", length = 50)
    private String jobTitle;

    /** 직무 */
    @Column(name = "job_duty", length = 100)
    private String jobDuty;

    /** 근무국가 */
    @Column(name = "work_country", length = 50)
    private String workCountry;

    /** 담당업무 */
    @Lob
    @Column(name = "responsibilities")
    private String responsibilities;
}
