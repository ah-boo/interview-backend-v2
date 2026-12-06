package com.interview.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;

import com.fasterxml.jackson.databind.JsonNode;
import com.interview.support.ApiTestSupport;
import com.interview.user.UserAccountRepository;

/**
 * 로그인 · 토큰은 사람을 사번으로 가리킨다(사용자 · 권한 옮기기 3단계. 2026-12-06).
 * 사내 사람 정보(견본 FakePersonDirectory)에 있고 쓸 수 있는 권한 줄이 있어야 들어온다.
 * 견본의 테스트 전용 사람 T9102 는 어느 일정에도 없고 처음엔 사용자 줄도 없다. 부서 D9001(가상시험팀)에는 T9101 · T9102 만 있다.
 */
class LoginByEmployeeNoTest extends ApiTestSupport {

    private static final String DEPTS = "/api/v1/admin/departments";

    @Autowired
    private UserAccountRepository userRepository;

    @Test
    void personMustBeInDirectoryAndHoldAUsablePermission() throws Exception {
        // 사내 사람 정보에 없는 사번: 401
        assertThat(devLogin("E9999").expect(401).json.get("code").asText()).isEqualTo("UNAUTHORIZED");
        // 사람 정보에는 있지만 권한 줄이 없다: 403 GRANT_NONE, 사용자 줄도 만들지 않는다
        assertThat(devLogin("T9102").expect(403).json.get("code").asText()).isEqualTo("GRANT_NONE");
        assertThat(userRepository.findByEmployeeNo("T9102")).isEmpty();

        String admin = login("E1001");
        api(HttpMethod.POST, admin, "/api/v1/admin/users", "{\"departmentCode\":\"D9001\",\"role\":\"ADMIN\"}").expect(200);
        try {
            // 부서로 관리자 권한을 받은 사람은 사용자 줄이 없어도 들어온다(소문자로 적어도 같은 사번)
            JsonNode body = devLogin("t9102").expect(200).json;
            assertThat(body.get("user").get("employeeNo").asText()).isEqualTo("T9102");
            assertThat(body.get("user").get("role").asText()).isEqualTo("ADMIN");
            assertThat(body.get("user").get("adminVia").asText()).isEqualTo("DEPARTMENT");

            // access 토큰의 sub 는 사번이다(숫자 사용자 id 와 employeeNo 클레임은 없다)
            JsonNode claims = claims(body.get("accessToken").asText());
            assertThat(claims.get("sub").asText()).isEqualTo("T9102");
            assertThat(claims.has("employeeNo")).isFalse();
            assertThat(claims.get("role").asText()).isEqualTo("ADMIN");

            // 그 토큰으로 /me, refresh 도 사번으로 이어진다
            String token = body.get("accessToken").asText();
            assertThat(apiGet(token, "/api/v1/me").expect(200).json.get("employeeNo").asText()).isEqualTo("T9102");
            JsonNode renewed = api(HttpMethod.POST, null, "/api/v1/auth/refresh",
                    "{\"refreshToken\":\"" + body.get("refreshToken").asText() + "\"}").expect(200).json;
            assertThat(claims(renewed.get("accessToken").asText()).get("sub").asText()).isEqualTo("T9102");
        } finally {
            api(HttpMethod.DELETE, admin, DEPTS + "/D9001", null).expect(204);
            userRepository.findByEmployeeNo("T9102").ifPresent(u -> userRepository.delete(u));
        }
        // 부서 권한을 빼면 다시 막힌다
        assertThat(devLogin("T9102").expect(403).json.get("code").asText()).isEqualTo("GRANT_NONE");
        userRepository.findByEmployeeNo("T9102").ifPresent(u -> userRepository.delete(u));
    }

    private Result devLogin(String employeeNo) throws Exception {
        return api(HttpMethod.POST, null, "/api/v1/auth/dev-login", "{\"employeeNo\":\"" + employeeNo + "\"}");
    }

    private JsonNode claims(String jwt) throws Exception {
        String payload = jwt.split("\\.")[1];
        return objectMapper.readTree(new String(Base64.getUrlDecoder().decode(payload), StandardCharsets.UTF_8));
    }
}
