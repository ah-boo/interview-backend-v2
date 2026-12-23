package com.interview.auth.service;

import java.util.Map;


/**
 * "누구인지 확인"하는 방법의 교체 지점. 확인한 사람의 사번을 돌려주면 {@link AuthService#issue(String)} 가
 * 사내 사람 정보 · 권한 줄을 보고 토큰을 만든다.
 * - {@link DevLoginAuthProvider}: local 프로파일. 사번만으로 로그인.
 * - {@link AdSsoAuthProvider}: ad 프로파일. 자리만 있다 (docs/auth.md).
 */
public interface AuthProvider {

    String name();

    /** 확인한 사람의 사번. 확인에 실패하면 ApiException(401)을 던진다. */
    String authenticate(Map<String, String> credentials);
}
