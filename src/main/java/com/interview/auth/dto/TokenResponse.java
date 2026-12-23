package com.interview.auth.dto;

import com.interview.user.dto.UserView;

import lombok.Getter;

/** API 명세 2.1 의 토큰 응답. */
@Getter
public class TokenResponse {

    private final String accessToken;
    private final String refreshToken;
    private final long expiresIn;
    private final UserView user;

    public TokenResponse(String accessToken, String refreshToken, long expiresIn, UserView user) {
        this.accessToken = accessToken;
        this.refreshToken = refreshToken;
        this.expiresIn = expiresIn;
        this.user = user;
    }
}
