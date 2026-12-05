package com.interview.experienced;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.Table;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 경력 어학자격. 새 DB 구상의 표 `experienced_applicant_language_certificate`(`docs/db-v2/20261204/experienced-db.md` 3.5절. 2026-12-05).
 * 키는 (지원자ID, 순번)이다. 순번은 뷰가 준 값이다.
 */
@Entity
@Table(name = "experienced_applicant_language_certificate")
@Getter
@Setter
@NoArgsConstructor
public class ExpApplicantCertificate extends ExpApplicantSeqRow {

    /** 구분(어학 · 자격증) */
    @Column(name = "category", length = 20)
    private String category;

    /** 종류(TOEIC, OPIc 등) */
    @Column(name = "certificate_name", length = 100)
    private String certificateName;

    /** 언어 */
    @Column(name = "language", length = 30)
    private String language;

    /** 등급점수(등급 · 점수가 섞여 온다) */
    @Column(name = "grade_score", length = 30)
    private String gradeScore;
}
