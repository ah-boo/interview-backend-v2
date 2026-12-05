package com.interview.newgrad;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.Index;
import javax.persistence.Table;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 어학및자격사항. 새 DB 구상의 표 `new_grad_applicant_certificate`(`docs/db-v2/20261204/new-grad-db.md` 3.6절. 2026-12-05).
 * 키는 (채용 시즌, 접수번호, 순서 번호)이고 다시 올리면 줄을 지우고 새로 넣는다. 순서 번호는 파일의 줄 순서대로 서버가 매긴다.
 * 칸은 설계의 생성 스크립트(`new-grad-db.sql`)에서 옮겼다. 엑셀의 열 ↔ 칸은 `newgrad-columns.yml` 에 있다.
 */
@Entity
@Table(name = "new_grad_applicant_certificate", indexes = @Index(name = "new_grad_applicant_certificate_created_at_index", columnList = "recruitment_id, created_at"))
@Getter
@Setter
@NoArgsConstructor
public class NewGradApplicantCertificate extends NewGradApplicantSeqRow {

    /** GBN(어학 · 자격증 구분으로 본다. 확인 필요) */
    @Column(name = "category", length = 20)
    private String category;

    /** 자격종류 */
    @Column(name = "certificate_name", length = 100)
    private String certificateName;

    /** 자격등급 */
    @Column(name = "certificate_grade", length = 30)
    private String certificateGrade;

    /** 자격취득점수 */
    @Column(name = "score", precision = 6, scale = 1)
    private BigDecimal score;

    /** 자격만점 */
    @Column(name = "maximum_score", precision = 6, scale = 1)
    private BigDecimal maximumScore;

    /** 취득일자 */
    @Column(name = "acquired_at")
    private LocalDateTime acquiredAt;

    /** 취득번호 */
    @Column(name = "certificate_number", length = 50)
    private String certificateNumber;

    /** 응시장소 */
    @Column(name = "test_location", length = 100)
    private String testLocation;
}
