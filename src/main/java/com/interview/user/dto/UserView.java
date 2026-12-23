package com.interview.user.dto;

import java.time.OffsetDateTime;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import com.interview.user.vo.UserRole;

import lombok.Getter;

/**
 * 사용자 한 사람(API 명세 8.2 의 User). 사람은 사번으로 가리킨다(2026-12-06. 숫자 id · 담당 직무는 뺐다).
 * 로그인 응답 · GET /me 의 user 와 사용자 목록(/admin/users)의 한 줄에 쓴다. me(지금 로그인한 본인인가)는 목록에서만 나간다.
 * 역할 바꾸기의 응답에는 listed(바꾼 뒤에도 목록에 나오는가)가 더 붙는다.
 */
@Getter
@JsonPropertyOrder({ "kind", "employeeNo", "name", "department", "role", "adminVia", "hasGrant", "roleAt", "roleBy", "grant", "me", "listed" })
public class UserView {

    /** 목록의 줄 종류(사람은 USER. 부서 줄은 AdminUserService 가 따로 만든다). */
    private final String kind = "USER";
    private final String employeeNo;
    /** 사내 사람 정보의 이름 · 부서. 없으면 "-". */
    private final String name;
    private final String department;
    private final UserRole role;
    /** 관리자 권한을 받은 곳: PERSON · DEPARTMENT · null. */
    private final String adminVia;
    /** 지금 쓸 수 있는 면접위원 권한 줄이 있는가(역할과 상관없이). */
    private final boolean hasGrant;
    /** 지금 역할을 준 권한 줄의 등록일 · 등록한 사람의 이름(서버가 넣은 줄이면 null). */
    private final OffsetDateTime roleAt;
    private final String roleBy;
    /** 면접위원 권한. 관리자는 null. */
    private final GrantDto grant;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private final Boolean me;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private final Boolean listed;

    public UserView(String employeeNo, String name, String department, UserRole role, String adminVia, boolean hasGrant,
            OffsetDateTime roleAt, String roleBy, GrantDto grant, Boolean me) {
        this(employeeNo, name, department, role, adminVia, hasGrant, roleAt, roleBy, grant, me, null);
    }

    private UserView(String employeeNo, String name, String department, UserRole role, String adminVia, boolean hasGrant,
            OffsetDateTime roleAt, String roleBy, GrantDto grant, Boolean me, Boolean listed) {
        this.employeeNo = employeeNo;
        this.name = name;
        this.department = department;
        this.role = role;
        this.adminVia = adminVia;
        this.hasGrant = hasGrant;
        this.roleAt = roleAt;
        this.roleBy = roleBy;
        this.grant = grant;
        this.me = me;
        this.listed = listed;
    }

    /** 역할 바꾸기의 응답: listed 를 붙인다. */
    public UserView withListed(boolean value) {
        return new UserView(employeeNo, name, department, role, adminVia, hasGrant, roleAt, roleBy, grant, me, Boolean.valueOf(value));
    }
}
