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
 * 사내 인사 정보 표 USERS 의 한 줄(2026-12-18 사용자가 준 정의. 운영은 USERS, 개발 DB 는 사용자가 만드는 DEV_USERS).
 * 우리는 읽기만 한다. 재직(STATUS = '0') · 휴직('3')인 줄만 사람으로 본다(2026-12-19 휴직자는 재직처럼. 퇴직 'DA' 는 없는 사람. DbPersonDirectory).
 * 로컬 · 테스트에서는 H2 에 만들어 지어낸 견본을 넣는다(HrSampleSeed, resources/people/sample-people.tsv).
 * 길이는 사내 정의의 바이트 수를 그대로 적었다(VARCHAR2(n BYTE)).
 */
@Entity
@Immutable
@InhouseTable
@Table(name = "USERS")
@Getter
@Setter
@NoArgsConstructor
public class HrUser {

    /** 재직. 이 값과 휴직({@link #ON_LEAVE})인 줄만 사람으로 본다({@link #ACTIVE}). */
    public static final String EMPLOYED = "0";
    /** 휴직. 재직처럼 사람으로 본다(2026-12-19 사용자 결정). */
    public static final String ON_LEAVE = "3";
    /** 사람으로 보는 상태: 재직 · 휴직. 퇴직(DA) 등 그 밖은 없는 사람이다. */
    public static final java.util.List<String> ACTIVE = java.util.Collections.unmodifiableList(java.util.Arrays.asList(EMPLOYED, ON_LEAVE));

    /** 사번(유저 PK) */
    @Id
    @Column(name = "EMP_NO", length = 60)
    private String employeeNo;

    /** EPID */
    @Column(name = "USER_ID", length = 60)
    private String userId;

    /** CL 정보 */
    @Column(name = "CAREER_LEVEL", length = 60)
    private String careerLevel;

    /** 경력단계명 */
    @Column(name = "CAREER_LEVEL_NAME", length = 300)
    private String careerLevelName;

    /** 공식부서코드 */
    @Column(name = "DEPT_CODE", length = 120)
    private String departmentCode;

    /** 공식부서 이름 */
    @Column(name = "DEPT_NAME", length = 900)
    private String departmentName;

    /** 메일 주소 */
    @Column(name = "EMAIL", length = 450)
    private String email;

    /** 소직무코드 */
    @Column(name = "JOB_CODE", length = 60)
    private String jobCode;

    /** 소직무 이름 */
    @Column(name = "JOB_NAME", length = 300)
    private String jobName;

    /** 녹스아이디 */
    @Column(name = "KNOX_ID", length = 75)
    private String knoxId;

    /** 이름 */
    @Column(name = "NAME", length = 300)
    private String name;

    /** 직책 */
    @Column(name = "RESPONSIBILITY", length = 300)
    private String responsibility;

    /** 상태: 0 재직, 3 휴직, DA 퇴직 */
    @Column(name = "STATUS", length = 60)
    private String status;

    /** 소파트코드 */
    @Column(name = "SUB_DEPT_CODE", length = 120)
    private String subDepartmentCode;

    /** 소파트 이름 */
    @Column(name = "SUB_DEPT_NAME", length = 300)
    private String subDepartmentName;
}
