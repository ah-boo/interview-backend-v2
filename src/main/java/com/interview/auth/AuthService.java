package com.interview.auth;

import java.util.UUID;

import org.springframework.stereotype.Service;

import com.interview.common.ApiException;
import com.interview.user.UserAccount;
import com.interview.user.GrantService;
import com.interview.user.PersonDirectory;
import com.interview.user.UserService;

import lombok.RequiredArgsConstructor;

/** 토큰 발급·갱신·폐기. 사용자를 확인하는 일은 {@link AuthProvider} 가 한다. */
@Service
@RequiredArgsConstructor
public class AuthService {

    private final JwtTokenService jwtTokenService;
    private final TokenStore tokenStore;
    private final AppSecurityProperties props;
    private final UserService userService;
    private final GrantService grantService;
    private final PersonDirectory people;

    /**
     * 토큰을 만든다(로그인과 토큰 갱신 모두 여기를 지난다. 사람은 사번으로 가리킨다. 2026-12-06).
     * <ol>
     * <li>사내 사람 정보(USERS)에 없는 사번이면 401 UNAUTHORIZED.</li>
     * <li>면접 일정으로 면접위원 권한 줄을 다시 맞춘다.</li>
     * <li>쓸 수 있는 권한 줄(개인 관리자 · 부서 관리자 · 면접위원)이 없으면 403 GRANT_NONE(app.grant.enforce-on-login=false 이면 막지 않는다).</li>
     * </ol>
     * 응답의 user 는 아직 사용자 표의 줄로 만든다(4 · 5단계에서 표와 함께 바꾼다). 권한 줄이 있는데 사용자 줄이 없는 사람(부서로 받은 관리자 등)은 줄을 더한다.
     */
    public TokenResponse issue(String employeeNo) {
        PersonDirectory.Person person = employeeNo == null ? null : people.find(employeeNo).orElse(null);
        if (person == null) {
            throw ApiException.unauthorized("UNAUTHORIZED", "등록되지 않은 사번입니다.");
        }
        grantService.sync();
        UserAccount user = userService.findByEmployeeNo(person.getEmployeeNo());
        if (user != null && !user.isActive()) {
            throw ApiException.unauthorized("UNAUTHORIZED", "등록되지 않은 사번입니다.");
        }
        if (user == null) {
            grantService.requireAnyUsable(person.getEmployeeNo());
            user = userService.ensureInterviewer(person.getEmployeeNo(), person.getName(), person.getDepartmentName(), "SYSTEM");
        }
        grantService.requireUsable(user);
        String refreshToken = UUID.randomUUID().toString() + UUID.randomUUID().toString().replace("-", "");
        tokenStore.save(refreshToken, user.getEmployeeNo(), props.getRefreshTtlSeconds());
        return new TokenResponse(jwtTokenService.createAccessToken(user, grantService.roleOf(user)), refreshToken, props.getAccessTtlSeconds(),
                grantService.view(user));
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
