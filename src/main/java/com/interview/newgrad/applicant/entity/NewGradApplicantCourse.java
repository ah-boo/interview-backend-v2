package com.interview.newgrad.applicant.entity;

import java.math.BigDecimal;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.Index;
import javax.persistence.Table;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 입력과목. 새 DB 구상의 표 `ITV_NEW_APLCNT_CRS`(`docs/db-v2/20261204/new-grad-db.md` 3.5절. 2026-12-05).
 * 키는 (채용 시즌, 접수번호, 순서 번호)이고 다시 올리면 줄을 지우고 새로 넣는다. 순서 번호는 파일의 줄 순서대로 서버가 매긴다.
 * 칸은 설계의 생성 스크립트(`new-grad-db.sql`)에서 옮겼다. 엑셀의 열 ↔ 칸은 `newgrad-columns.yml` 에 있다.
 */
@Entity
@Table(name = "ITV_NEW_APLCNT_CRS", indexes = @Index(name = "IX_ITV_NEW_APLCNT_CRS_01", columnList = "RECRT_ID, REG_DT"))
@Getter
@Setter
@NoArgsConstructor
public class NewGradApplicantCourse extends NewGradApplicantSeqRow {

    /** 학년 */
    @Column(name = "SCHL_GRD", precision = 2, columnDefinition = "number(2)")
    private Integer gradeYear;

    /** 수강년도 */
    @Column(name = "CRS_YYYY", precision = 4, columnDefinition = "number(4)")
    private Integer courseYear;

    /** 학기 */
    @Column(name = "SEM", length = 10)
    private String semester;

    /** 구분(전공필수 · 전공선택 등) */
    @Column(name = "CRS_TYPE", length = 20)
    private String courseType;

    /** 전공과목명 */
    @Column(name = "CRS_NM", length = 100)
    private String courseName;

    /** 취득학점(이수학점, 예 3) */
    @Column(name = "CRDT", precision = 3, scale = 1)
    private BigDecimal credit;

    /** 취득학점_1(성적, 예 A+) */
    @Column(name = "GRD", length = 5)
    private String grade;

    /** 비고 */
    @Column(name = "RMK", length = 200)
    private String remark;

    /** 학교 */
    @Column(name = "SCHL_NM", length = 100)
    private String schoolName;

    /** 전공계열 */
    @Column(name = "MAJOR_FIELD", length = 50)
    private String majorField;

    /** 전공 */
    @Column(name = "MAJOR_NM", length = 100)
    private String majorName;
}
