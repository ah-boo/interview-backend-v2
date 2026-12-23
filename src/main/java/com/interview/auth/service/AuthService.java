package com.interview.auth.service;

import java.util.UUID;

import org.springframework.stereotype.Service;

import com.interview.auth.dto.TokenResponse;
import com.interview.common.ApiException;
import com.interview.user.service.GrantService;
import com.interview.user.service.PersonDirectory;

import lombok.RequiredArgsConstructor;

/** 토큰 발급·갱신·폐기. 사용자를 확인하는 일은 {@link AuthProvider} 가 한다. */
@Service
@RequiredArgsConstructor
public class AuthService {

    private final JwtTokenService jwtTokenService;
    private final TokenStore tokenStore;
    private final AppSecurityProperties props;
    private final GrantService grantService;
    private final PersonDirectory people;

    /**
     * 토큰을 만든다(로그인과 토큰 갱신 모두 여기를 지난다. 사람은 사번으로 가리킨다. 2026-12-06).
     * <ol>
     * <li>사내 사람 정보(USERS)에 없는 사번이면 401 UNAUTHORIZED.</li>
     * <li>면접 일정으로 면접위원 권한 줄을 다시 맞춘다.</li>
     * <li>쓸 수 있는 권한 줄(개인 관리자 · 부서 관리자 · 면접위원)이 없으면 403 GRANT_NONE(app.grant.enforce-on-login=false 이면 막지 않는다).</li>
     * </ol>
     * 응답의 user 는 사람 정보와 권한 줄로 만든다(사용자 표는 읽지 않는다).
     */
    public TokenResponse issue(String employeeNo) {
        PersonDirectory.Person person = employeeNo == null ? null : people.find(employeeNo).orElse(null);
        return issue(person);
    }

    /** 사람을 찾은 뒤의 발급. 사람 정보는 한 번만 읽는다(2026-12-19 코드 검토). */
    private TokenResponse issue(PersonDirectory.Person person) {
        if (person == null) {
            throw ApiException.unauthorized("UNAUTHORIZED", "등록되지 않은 계정입니다.");
        }
        String no = person.getEmployeeNo();
        grantService.sync();
        grantService.requireUsable(person);
        String refreshToken = UUID.randomUUID().toString() + UUID.randomUUID().toString().replace("-", "");
        tokenStore.save(refreshToken, no, props.getRefreshTtlSeconds());
        return new TokenResponse(jwtTokenService.createAccessToken(no, person.getName(), grantService.roleOf(person)), refreshToken,
                props.getAccessTtlSeconds(), grantService.view(person));
    }

    /** refresh 토큰은 한 번 쓰면 버리고 새로 준다(rotation). */
    public TokenResponse refresh(String refreshToken) {
        String employeeNo = tokenStore.findEmployeeNo(refreshToken);
        if (employeeNo == null) {
            throw ApiException.unauthorized("UNAUTHORIZED", "refresh 토큰이 유효하지 않습니다. 다시 로그인해 주세요.");
        }
        tokenStore.remove(refreshToken);
        return issue(employeeNo);
    }

    public void logout(String refreshToken) {
        tokenStore.remove(refreshToken);
    }
}
