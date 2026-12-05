package com.interview.newgrad;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.Index;
import javax.persistence.Lob;
import javax.persistence.Table;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 수상경력. 새 DB 구상의 표 `new_grad_applicant_award`(`docs/db-v2/20261204/new-grad-db.md` 3.7절. 2026-12-05).
 * 키는 (채용 시즌, 접수번호, 순서 번호)이고 다시 올리면 줄을 지우고 새로 넣는다.
 * 칸은 설계의 생성 스크립트(`new-grad-db.sql`)에서 옮겼다. 엑셀의 열 ↔ 칸은 `newgrad-columns.yml` 에 있다.
 */
@Entity
@Table(name = "new_grad_applicant_award", indexes = @Index(name = "new_grad_applicant_award_created_at_index", columnList = "recruitment_id, created_at"))
@Getter
@Setter
@NoArgsConstructor
public class NewGradApplicantAward extends NewGradApplicantSeqRow {

    /** 구분 */
    @Column(name = "award_type", length = 20)
    private String awardType;

    /** 수상년월 'YYYYMM' */
    @Column(name = "award_year_month", length = 6)
    private String awardYearMonth;

    /** 수상명 */
    @Column(name = "award_name", length = 200)
    private String awardName;

    /** 수상단체 */
    @Column(name = "award_organization", length = 100)
    private String awardOrganization;

    /** 수상상세설명 */
    @Lob
    @Column(name = "award_detail")
    private String awardDetail;

    /** SEASONID(뜻 확인 필요) */
    @Column(name = "season_id", length = 50)
    private String seasonId;
}
