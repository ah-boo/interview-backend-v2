package com.interview.user.entity;

import java.time.LocalDateTime;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.Id;
import javax.persistence.Index;
import javax.persistence.Table;

import org.hibernate.annotations.GenericGenerator;
import org.hibernate.annotations.Parameter;

import com.interview.agentconfig.entity.AuditedRow;
import com.interview.common.DatedIdGenerator;
import com.interview.user.service.GrantService;
import com.interview.user.service.PermissionService;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 권한 연결: 사람 한 명 또는 부서 하나에 권한 하나를 준 것. 새 DB 구상의 표 `ITV_PERM_ASGN`(`docs/db-v2/20261204/system-db.md` 3.2절. 2026-12-05).
 * 사번과 부서 코드 가운데 하나만 채운다. 부서로는 관리자가 준 것(MANUAL)만 있다. 면접위원 권한은 일정으로만 생긴다(NEW_GRAD_SCHEDULE · EXPERIENCED_SCHEDULE).
 * 만료 · 거두기는 줄을 실제로 지운다(2절 4번). 2026-12-06 부터 개인 · 부서의 역할과 면접위원 권한의 원본이다({@link PermissionService}).
 * 같은 (권한, 사람 또는 부서, 받은 곳)은 하나뿐이다. DB 에는 유니크를 두지 않고(2026-12-17 결정) 서버가 지킨다:
 * 면접위원 줄은 {@link GrantService#sync()} 가 차례로 맞추고, 관리자가 주는 줄은 {@link PermissionService} 가 넣기 전에 있는지 본다.
 */
@Entity
@Table(name = "ITV_PERM_ASGN", indexes = {
        @Index(name = "IX_ITV_PERM_ASGN_01", columnList = "USR_ID"),
        @Index(name = "IX_ITV_PERM_ASGN_02", columnList = "DEPT_CD") })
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
            @Parameter(name = "sequence_name", value = "ITV_CMN_SEQ"),
            @Parameter(name = "increment_size", value = "1"),
            @Parameter(name = DatedIdGenerator.PREFIX, value = "PMA") })
    @Column(name = "PERM_ASGN_ID", length = 20)
    private String id;

    /** 준 권한 → ITV_PERM_MST.PERM_CD */
    @Column(name = "PERM_CD", nullable = false, length = 30)
    private String permissionCode;

    /** 받은 사람의 사용자 ID(녹스아이디 → 사내 USERS.KNOX_ID). 개인에게 준 줄만 */
    @Column(name = "USR_ID", length = 75)
    private String userId;

    /** 받은 부서의 코드(사내 DEPARTMENT.DEPT_CODE. 사내 정의가 120바이트라 120자. 2026-12-19 30자에서 늘림). 부서에 준 줄만 */
    @Column(name = "DEPT_CD", length = 120)
    private String departmentCode;

    /** 받은 곳 MANUAL · NEW_GRAD_SCHEDULE · EXPERIENCED_SCHEDULE */
    @Column(name = "GRANT_SRC", nullable = false, length = 30)
    private String grantSource;

    /** 쓰기 시작하는 때 */
    @Column(name = "STRT_DT", nullable = false)
    private LocalDateTime startAt;

    /** 이때부터 못 쓴다(이 시각은 포함하지 않는다). NULL = 끝이 없다 */
    @Column(name = "END_DT")
    private LocalDateTime endAt;
}
