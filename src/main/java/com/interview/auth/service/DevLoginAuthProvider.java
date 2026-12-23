package com.interview.auth.service;

import java.util.Map;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import com.interview.common.ApiException;


/**
 * local 전용: 적은 사번을 그대로 믿는다(비밀번호 없음). 들어올 수 있는지(사내 사람 정보에 있고 쓸 수 있는 권한 줄이 있는지)는
 * {@link AuthService#issue(String)} 가 본다. 다른 프로파일에서는 빈이 만들어지지 않는다.
 */
@Component
@Profile("local")
public class DevLoginAuthProvider implements AuthProvider {

    @Override
    public String name() {
        return "dev-login";
    }

    @Override
    public String authenticate(Map<String, String> credentials) {
        String employeeNo = credentials.get("employeeNo");
        if (employeeNo == null || employeeNo.trim().isEmpty()) {
            throw ApiException.unauthorized("UNAUTHORIZED", "등록되지 않은 계정입니다.");
        }
        // 녹스아이디는 대소문자를 바꾸지 않는다(2026-12-18). 사람 정보가 대소문자를 가리지 않고 찾아 USERS 의 값으로 토큰을 만든다
        return employeeNo.trim();
    }
}
