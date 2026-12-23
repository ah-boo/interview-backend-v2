package com.interview.auth.service;

import java.util.Map;

import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import com.interview.auth.controller.SsoLoginController;
import com.interview.common.ApiException;

/**
 * AD SSO 자리 (ad 프로파일). 아직 구현되지 않았다.
 *
 * 붙이는 방법 (docs/auth.md 에 자세히):
 * 1. 사내 SSO 방식(SAML / OIDC / Kerberos)을 확인하고 필요한 의존성을 build.gradle 에 추가한다.
 * 2. GET /api/v1/auth/sso/login ({@link SsoLoginController}) 에서 SSO 로그인 화면으로 보낸다.
 * 3. SSO 가 돌려보내는 콜백 엔드포인트를 SsoLoginController 에 추가하고, 여기 authenticate() 에서
 *    응답(assertion / id token)을 검증해 사번을 꺼내 돌려준다.
 * 4. AuthService.issue(사번) 이 사내 사람 정보(user.service.PersonDirectory)와 권한 줄(ITV_PERM_ASGN)을 보고
 *    우리 토큰(access/refresh)을 발급해 프론트로 넘긴다(사람 정보에 없으면 401, 쓸 수 있는 권한 줄이 없으면 403 GRANT_NONE).
 *    이후의 모든 API 인증은 지금과 같다(JWT).
 */
@Component
@Profile("ad")
public class AdSsoAuthProvider implements AuthProvider {

    @Override
    public String name() {
        return "ad-sso";
    }

    @Override
    public String authenticate(Map<String, String> credentials) {
        throw new ApiException(HttpStatus.NOT_IMPLEMENTED, "SSO_NOT_IMPLEMENTED", "AD SSO 연동은 아직 구현되지 않았습니다.");
    }
}
