package com.interview.experienced.applicant.entity;

import java.time.LocalDateTime;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.Table;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 경력 학력. 새 DB 구상의 표 `ITV_EXP_APLCNT_EDU`(`docs/db-v2/20261204/experienced-db.md` 3.2절. 2026-12-05).
 * 키는 (지원자ID, 순번)이다. 유형 판정(박사 · 석사)에 쓴다.
 */
@Entity
@Table(name = "ITV_EXP_APLCNT_EDU")
@Getter
@Setter
@NoArgsConstructor
public class ExpApplicantEducation extends ExpApplicantSeqRow {

    /** 구분(학사 · 석사 · 박사 · 석박사통합 등). 받은 글자 그대로 */
    @Column(name = "EDU_LVL", length = 30)
    private String educationLevel;

    /** 최종학력 Y · N */
    @Column(name = "FINAL_EDU_YN", length = 1)
    private String finalEducation;

    /** 석박사통합 Y · N */
    @Column(name = "INTG_PHD_YN", length = 1)
    private String integratedPhd;

    /** 학교명 */
    @Column(name = "SCHL_NM", length = 100)
    private String schoolName;

    /** 소재지 */
    @Column(name = "SCHL_LOC", length = 100)
    private String schoolLocation;

    /** 전공계열 */
    @Column(name = "MAJOR_FIELD", length = 50)
    private String majorField;

    /** 전공 */
    @Column(name = "MAJOR_NM", length = 100)
    private String majorName;

    /** 입학일 */
    @Column(name = "ADMS_DT")
    private LocalDateTime admissionAt;

    /** 졸업일 */
    @Column(name = "GRDT_DT")
    private LocalDateTime graduationAt;

    /** 졸업여부(졸업 · 수료 · 재학 · 중퇴). 받은 글자 그대로. 유형 판정은 "졸업"만 인정한다 */
    @Column(name = "GRDT_STAT", length = 20)
    private String graduationStatus;

    /** 지도교수 */
    @Column(name = "ADVSR", length = 50)
    private String advisor;

    /** 지도교수 암호문. 사내에서 암호화를 붙일 때 채운다(지금은 늘 비어 있다. docs/db-naming-rule.md 2.6절) */
    @Column(name = "ADVSR_ENC", length = 300)
    private String advisorEncrypted;

    /** 지도교수 해시. 같은 값을 찾을 때 쓴다(지금은 늘 비어 있다) */
    @Column(name = "ADVSR_HASH", length = 300)
    private String advisorHash;

    /** 연구실 */
    @Column(name = "LAB_NM", length = 100)
    private String labName;
}
