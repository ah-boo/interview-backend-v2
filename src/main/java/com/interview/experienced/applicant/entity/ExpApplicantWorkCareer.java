package com.interview.experienced.applicant.entity;

import java.time.LocalDateTime;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.Lob;
import javax.persistence.Table;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 경력 근무경력. 새 DB 구상의 표 `ITV_EXP_APLCNT_WORK_CARR`(`docs/db-v2/20261204/experienced-db.md` 3.3절. 2026-12-05).
 * 키는 (지원자ID, 순번)이다. 줄이 하나라도 있으면 "근무경력 있음"이다(유형 판정).
 */
@Entity
@Table(name = "ITV_EXP_APLCNT_WORK_CARR")
@Getter
@Setter
@NoArgsConstructor
public class ExpApplicantWorkCareer extends ExpApplicantSeqRow {

    /** 기업명 */
    @Column(name = "CMPNY_NM", length = 100)
    private String companyName;

    /** 재직여부 Y · N */
    @Column(name = "EMPL_YN", length = 1)
    private String employed;

    /** 입사일 */
    @Column(name = "ENTR_DT")
    private LocalDateTime joinAt;

    /** 퇴사일. 재직 중이면 비어 있다 */
    @Column(name = "RETR_DT")
    private LocalDateTime leaveAt;

    /** 대표경력 Y · N */
    @Column(name = "MAIN_CARR_YN", length = 1)
    private String mainCareer;

    /** 직책 */
    @Column(name = "JOB_TITLE", length = 50)
    private String jobTitle;

    /** 직무 */
    @Column(name = "JOB_DUTY", length = 100)
    private String jobDuty;

    /** 근무국가 */
    @Column(name = "WORK_CNTRY", length = 50)
    private String workCountry;

    /** 담당업무 */
    @Lob
    @Column(name = "RESP")
    private String responsibilities;
}
