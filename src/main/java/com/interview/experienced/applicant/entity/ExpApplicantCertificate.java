package com.interview.experienced.applicant.entity;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.Table;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 경력 어학자격. 새 DB 구상의 표 `ITV_EXP_APLCNT_LANG_CERT`(`docs/db-v2/20261204/experienced-db.md` 3.5절. 2026-12-05).
 * 키는 (지원자ID, 순번)이다. 순번은 뷰가 준 값이다.
 */
@Entity
@Table(name = "ITV_EXP_APLCNT_LANG_CERT")
@Getter
@Setter
@NoArgsConstructor
public class ExpApplicantCertificate extends ExpApplicantSeqRow {

    /** 구분(어학 · 자격증) */
    @Column(name = "CTGR", length = 20)
    private String category;

    /** 종류(TOEIC, OPIc 등) */
    @Column(name = "CERT_NM", length = 100)
    private String certificateName;

    /** 언어 */
    @Column(name = "LANG", length = 30)
    private String language;

    /** 등급점수(등급 · 점수가 섞여 온다) */
    @Column(name = "GRD_SCORE", length = 30)
    private String gradeScore;
}
