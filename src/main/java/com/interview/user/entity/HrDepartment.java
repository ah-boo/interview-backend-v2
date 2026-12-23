package com.interview.user.entity;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.Id;
import javax.persistence.Table;

import org.hibernate.annotations.Immutable;

import com.interview.common.InhouseTable;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 사내 부서 표 DEPARTMENT 의 한 줄(2026-12-18 사용자가 준 정의. 운영은 DEPARTMENT, 개발 DB 는 사용자가 만드는 DEV_DEPARTMENT).
 * 우리는 읽기만 한다. 로컬 · 테스트에서는 H2 에 만들어 지어낸 견본을 넣는다(HrSampleSeed, resources/people/sample-departments.tsv).
 * 길이는 사내 정의의 바이트 수를 그대로 적었다(VARCHAR2(n BYTE)).
 */
@Entity
@Immutable
@InhouseTable
@Table(name = "DEPARTMENT")
@Getter
@Setter
@NoArgsConstructor
public class HrDepartment {

    /** 부서코드 */
    @Id
    @Column(name = "DEPT_CODE", length = 120)
    private String departmentCode;

    /** 회사코드 */
    @Column(name = "COMPANY_CODE", length = 12)
    private String companyCode;

    /** 회사명 */
    @Column(name = "COMPANY_NAME", length = 900)
    private String companyName;

    /** 부서정렬순서 */
    @Column(name = "DEPT_BLD_NO", length = 60)
    private String sortKey;

    /** 부서 전체 경로 */
    @Column(name = "DEPT_FULL_PATH", length = 600)
    private String fullPath;

    /** 부서명 */
    @Column(name = "DEPT_NAME", length = 900)
    private String departmentName;

    /** 사업부코드 */
    @Column(name = "DIV_CD", length = 60)
    private String divisionCode;

    /** 녹스부서코드 */
    @Column(name = "KNOX_DEPT_CODE", length = 300)
    private String knoxDepartmentCode;

    /** 하위 부서 존재여부 */
    @Column(name = "LR_DEPT_EXST_YN", length = 3)
    private String hasLowerDepartments;

    /** 부서장 사번 */
    @Column(name = "MANAGER_EMP_NO", length = 60)
    private String managerEmployeeNo;

    /** 부서장 녹스 아이디 */
    @Column(name = "MANAGER_KNOX_ID", length = 75)
    private String managerKnoxId;

    /** 부서장 이름 */
    @Column(name = "MANAGER_NAME", length = 300)
    private String managerName;

    /** 상위 조직 아이디 */
    @Column(name = "UPPER_DEPT_ID", length = 120)
    private String upperDepartmentId;

    /** 상위 조직명 */
    @Column(name = "UPPER_DEPT_NAME", length = 900)
    private String upperDepartmentName;
}
