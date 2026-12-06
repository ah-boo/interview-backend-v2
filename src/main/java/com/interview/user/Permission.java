package com.interview.user;

import javax.persistence.Column;
import javax.persistence.Convert;
import javax.persistence.Entity;
import javax.persistence.Id;
import javax.persistence.Table;

import com.interview.agentconfig.AuditedRow;
import com.interview.common.YnConverter;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 권한의 종류. 새 DB 구상의 표 `permission`(`docs/db-v2/20261204/system-db.md` 3.1절. 2026-12-05).
 * 화면에서 더하지 않고 설치할 때 넣는다(ADMIN · INTERVIEWER). 프로그램이 권한 코드로 권한을 판단한다.
 * 2026-12-06 부터 로그인 · 권한 확인의 바탕이다(권한 연결 permission_assignment 와 함께. PermissionService). 사용자 표 IV_USER_ACCOUNT 는 없앴다.
 */
@Entity
@Table(name = "permission")
@Getter
@Setter
@NoArgsConstructor
public class Permission extends AuditedRow {

    public static final String ADMIN = "ADMIN";
    public static final String INTERVIEWER = "INTERVIEWER";

    @Id
    @Column(name = "permission_code", length = 30)
    private String code;

    /** 화면에 보이는 이름 */
    @Column(name = "permission_name", nullable = false, length = 100)
    private String name;

    /** 이 권한으로 할 수 있는 일 */
    @Column(name = "description", length = 1000)
    private String description;

    @Column(name = "sort_order", nullable = false, precision = 10)
    private Integer sortOrder;

    @Convert(converter = YnConverter.class)
    @Column(name = "is_enabled", nullable = false, length = 1)
    private Boolean enabled = Boolean.TRUE;
}
