package com.interview.newgrad;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.Index;
import javax.persistence.Table;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 신입 지원자. 새 DB 구상의 표 `new_grad_applicant`(`docs/db-v2/20261204/new-grad-db.md` 3.2절. 2026-12-05).
 * 키는 (채용 시즌, 접수번호)이고 다시 올리면 줄을 지우고 새로 넣는다. 기본사항을 올릴 때만 줄을 만들고 고친다. 여러 파일에 함께 나오는 공통 항목과 유형을 둔다.
 * 칸은 설계의 생성 스크립트(`new-grad-db.sql`)에서 옮겼다. 엑셀의 열 ↔ 칸은 `newgrad-columns.yml` 에 있다.
 */
@Entity
@Table(name = "new_grad_applicant", indexes = @Index(name = "new_grad_applicant_created_at_index", columnList = "recruitment_id, created_at"))
@Getter
@Setter
@NoArgsConstructor
public class NewGradApplicant extends NewGradApplicantRow {

    /** 이름 */
    @Column(name = "name", nullable = false, length = 50)
    private String name;

    /** 유형 코드. 코드 그룹 APPLICANT_TYPE(codes.md 2.3)의 신입 코드(추가 내용 1 = NEW_GRAD)만 넣는다. 표의 CHECK 는 두지 않고 서버가 코드 그룹에서 확인한다(NewGradTypes). 처음 값: OPEN(공채) · INTERN(인턴) · SCHOLARSHIP(장학생). 기본사항의 값으로 서버가 정한다(규칙 4) */
    @Column(name = "applicant_type", nullable = false, length = 30)
    private String applicantType;

    /** 지원회사명 */
    @Column(name = "company_name", length = 100)
    private String companyName;

    /** 채용년도 */
    @Column(name = "recruitment_year", columnDefinition = "number(4)")
    private Integer recruitmentYear;

    /** 채용구분 */
    @Column(name = "recruitment_category", length = 50)
    private String recruitmentCategory;

    /** 채용차수 */
    @Column(name = "recruitment_round", length = 20)
    private String recruitmentRound;

    /** 지원부문 */
    @Column(name = "apply_division", length = 50)
    private String applyDivision;

    /** 그룹직군 */
    @Column(name = "job_group", length = 50)
    private String jobGroup;

    /** 지원직군 */
    @Column(name = "job_category", length = 50)
    private String jobCategory;
}
