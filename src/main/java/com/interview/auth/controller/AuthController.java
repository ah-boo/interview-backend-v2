package com.interview.auth.controller;

import java.util.Collections;
import java.util.Map;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.interview.auth.dto.CurrentUser;
import com.interview.auth.dto.TokenResponse;
import com.interview.auth.service.AuthService;
import com.interview.common.ApiException;
import com.interview.user.dto.UserView;
import com.interview.user.service.GrantService;

import lombok.RequiredArgsConstructor;

/** POST /auth/refresh, POST /auth/logout, GET /me */
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;
    private final GrantService grantService;

    @PostMapping("/auth/refresh")
    public TokenResponse refresh(@RequestBody Map<String, String> body) {
        String refreshToken = body.get("refreshToken");
        if (refreshToken == null || refreshToken.trim().isEmpty()) {
            throw ApiException.validation("refreshToken 이 필요합니다.");
        }
        return authService.refresh(refreshToken);
    }

    @PostMapping("/auth/logout")
    public Map<String, Object> logout(@RequestBody(required = false) Map<String, String> body) {
        if (body != null) {
            authService.logout(body.get("refreshToken"));
        }
        return Collections.<String, Object>singletonMap("ok", true);
    }

    @GetMapping("/me")
    public UserView me(@AuthenticationPrincipal CurrentUser user) {
        // 기존 필드에 roleAt, roleBy, grant(면접위원 권한. 저장된 값으로 본 오늘의 상태)를 더해 준다.
        return grantService.view(user.getEmployeeNo());
    }
}
