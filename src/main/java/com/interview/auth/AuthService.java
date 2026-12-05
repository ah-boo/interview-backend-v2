package com.interview.auth;

import java.util.UUID;

import org.springframework.stereotype.Service;

import com.interview.common.ApiException;
import com.interview.user.UserAccount;
import com.interview.user.GrantService;
import com.interview.user.UserAccountRepository;

import lombok.RequiredArgsConstructor;

/** 토큰 발급·갱신·폐기. 사용자를 확인하는 일은 {@link AuthProvider} 가 한다. */
@Service
@RequiredArgsConstructor
public class AuthService {

    private final JwtTokenService jwtTokenService;
    private final TokenStore tokenStore;
    private final AppSecurityProperties props;
    private final UserAccountRepository userRepository;
    private final GrantService grantService;

    /**
     * 토큰을 만들기 전에 면접위원 권한을 본다(로그인과 토큰 갱신 모두 여기를 지난다).
     * 면접 일정으로 권한을 다시 맞춘 뒤, 권한이 없는 면접위원이면 403(GRANT_EXPIRED · GRANT_NONE)으로 막는다.
     * 응답의 user 에는 roleAt, roleBy, grant 가 함께 나간다.
     */
    public TokenResponse issue(UserAccount authenticated) {
        grantService.sync();
        UserAccount user = userRepository.findById(authenticated.getId()).orElse(authenticated);
        grantService.requireUsable(user);
        String refreshToken = UUID.randomUUID().toString() + UUID.randomUUID().toString().replace("-", "");
        tokenStore.save(refreshToken, user.getId(), props.getRefreshTtlSeconds());
        return new TokenResponse(jwtTokenService.createAccessToken(user, grantService.roleOf(user)), refreshToken, props.getAccessTtlSeconds(),
                grantService.view(user));
    }

    /** refresh 토큰은 한 번 쓰면 버리고 새로 준다(rotation). */
    public TokenResponse refresh(String refreshToken) {
        Long userId = tokenStore.findUserId(refreshToken);
        UserAccount user = userId == null ? null : userRepository.findById(userId).orElse(null);
        if (user == null || !user.isActive()) {
            throw ApiException.unauthorized("UNAUTHORIZED", "refresh 토큰이 유효하지 않습니다. 다시 로그인해 주세요.");
        }
        tokenStore.remove(refreshToken);
        return issue(user);
    }

    public void logout(String refreshToken) {
        tokenStore.remove(refreshToken);
    }
}
