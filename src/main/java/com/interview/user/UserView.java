package com.interview.user;

import java.time.OffsetDateTime;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.interview.common.Times;

import lombok.Getter;

/**
 * 사용자 한 사람: {@link UserDto} 의 필드 + 역할을 정한 때와 사람(roleAt, roleBy), 면접위원 권한(grant. 관리자는 null).
 * 로그인 응답 · GET /me 의 user 와 사용자 목록(/admin/users)의 한 줄에 쓴다. me(지금 로그인한 본인인가)는 목록에서만 나간다.
 */
@Getter
public class UserView extends UserDto {

    private final OffsetDateTime roleAt;
    private final String roleBy;
    private final GrantDto grant;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private final Boolean me;

    UserView(UserAccount u, GrantDto grant, Boolean me) {
        super(u);
        this.roleAt = Times.toOffset(u.getRoleAt());
        this.roleBy = u.getRoleBy();
        this.grant = grant;
        this.me = me;
    }
}
