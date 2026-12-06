package com.interview.user;

import java.time.LocalDateTime;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.Id;
import javax.persistence.Index;
import javax.persistence.Table;
import javax.persistence.UniqueConstraint;

import org.hibernate.annotations.GenericGenerator;
import org.hibernate.annotations.Parameter;

import com.interview.agentconfig.AuditedRow;
import com.interview.common.DatedIdGenerator;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 권한 연결: 사람 한 명 또는 부서 하나에 권한 하나를 준 것. 새 DB 구상의 표 `permission_assignment`(`docs/db-v2/20261204/system-db.md` 3.2절. 2026-12-05).
 * 사번과 부서 코드 가운데 하나만 채운다. 부서로는 관리자가 준 것(MANUAL)만 있다. 면접위원 권한은 일정으로만 생긴다(NEW_GRAD_SCHEDULE · EXPERIENCED_SCHEDULE).
 * 만료 · 거두기는 줄을 실제로 지운다(2절 4번). 2026-12-06 부터 개인 · 부서의 역할과 면접위원 권한의 원본이다({@link PermissionService}).
 * 같은 (권한, 사람 또는 부서, 받은 곳)은 하나뿐이다: 유니크 제약 permission_assignment_target_unique(설계 system-db.sql 의 같은 이름 인덱스.
 * 설계는 NVL 함수 인덱스지만, 사번과 부서 코드 가운데 하나는 늘 비어 있어 Oracle 의 여러 칸 유니크 제약(빈 칸이 섞여도 채운 칸이 같으면 겹침)과 같다).
 * 동시에 같은 줄을 넣으면 한쪽이 제약에 걸린다: 면접위원 줄은 {@link GrantService#sync()} 가 다시 맞추고, 관리자가 주는 줄은 409 CONFLICT 다.
 */
@Entity
@Table(name = "permission_assignment", uniqueConstraints = @UniqueConstraint(name = "permission_assignment_target_unique", columnNames = {
        "permission_code", "employee_number", "department_code", "grant_source" }), indexes = {
        @Index(name = "permission_assignment_permission_code_index", columnList = "permission_code"),
        @Index(name = "permission_assignment_employee_number_index", columnList = "employee_number"),
        @Index(name = "permission_assignment_department_code_index", columnList = "department_code") })
@Getter
@Setter
@NoArgsConstructor
public class PermissionAssignment extends AuditedRow {

    /** 관리자가 줌 */
    public static final String MANUAL = "MANUAL";
    /** 신입 면접 일정 */
    public static final String NEW_GRAD_SCHEDULE = "NEW_GRAD_SCHEDULE";
    /** 경력 면접 일정 */
    public static final String EXPERIENCED_SCHEDULE = "EXPERIENCED_SCHEDULE";

    @Id
    @GeneratedValue(generator = "permissionAssignmentId")
    @GenericGenerator(name = "permissionAssignmentId", strategy = DatedIdGenerator.STRATEGY, parameters = {
            @Parameter(name = "sequence_name", value = "common_sequence"),
            @Parameter(name = "increment_size", value = "1"),
            @Parameter(name = DatedIdGenerator.PREFIX, value = "PMA") })
    @Column(name = "permission_assignment_id", length = 20)
    private String id;

    /** 준 권한 → permission.permission_code */
    @Column(name = "permission_code", nullable = false, length = 30)
    private String permissionCode;

    /** 받은 사람의 사번(사내 USERS.EMP_NO). 개인에게 준 줄만 */
    @Column(name = "employee_number", length = 30)
    private String employeeNumber;

    /** 받은 부서의 코드(사내 DEPARTMENT.DEPT_CODE). 부서에 준 줄만 */
    @Column(name = "department_code", length = 30)
    private String departmentCode;

    /** 받은 곳 MANUAL · NEW_GRAD_SCHEDULE · EXPERIENCED_SCHEDULE. 코드 그룹 GRANT_SOURCE */
    @Column(name = "grant_source", nullable = false, length = 30)
    private String grantSource;

    /** 쓰기 시작하는 때 */
    @Column(name = "start_at", nullable = false)
    private LocalDateTime startAt;

    /** 이때부터 못 쓴다(이 시각은 포함하지 않는다). NULL = 끝이 없다 */
    @Column(name = "end_at")
    private LocalDateTime endAt;
}
