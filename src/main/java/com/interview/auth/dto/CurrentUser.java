package com.interview.auth.dto;

import com.interview.user.dto.UserRole;

import lombok.Getter;

/** access 토큰에서 꺼낸 로그인 사용자. 컨트롤러에서 @AuthenticationPrincipal CurrentUser 로 받는다. 사람은 사번으로 가리킨다(2026-12-06. 숫자 id 는 뺐다). */
@Getter
public class CurrentUser {

    private final String employeeNo;
    private final String name;
    private final UserRole role;

    public CurrentUser(String employeeNo, String name, UserRole role) {
        this.employeeNo = employeeNo;
        this.name = name;
        this.role = role;
    }

    public boolean isAdmin() {
        return role == UserRole.ADMIN;
    }
}
