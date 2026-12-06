package com.interview;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Date;

import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;

import com.fasterxml.jackson.databind.JsonNode;
import com.interview.auth.AppSecurityProperties;
import com.interview.support.ApiTestSupport;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.security.Keys;

/** 인증·권한 규칙, 내부 API 열쇠, 파일 단위 업로드 오류(신입 지원자 파일). */
class SecurityAndUploadErrorTest extends ApiTestSupport {

    @Autowired
    private AppSecurityProperties securityProps;

    @Test
    void healthIsOpenAndEverythingElseNeedsToken() throws Exception {
        JsonNode health = apiGet(null, "/api/v1/health").expect(200).json;
        assertThat(health.get("status").asText()).isEqualTo("UP");
        assertThat(health.get("agent").asText()).isEqualTo("UP");

        assertThat(apiGet(null, "/api/v1/personas").expect(401).json.get("code").asText()).isEqualTo("UNAUTHORIZED");
        assertThat(apiGet("not-a-token", "/api/v1/me").expect(401).json.get("code").asText()).isEqualTo("UNAUTHORIZED");

        String expired = Jwts.builder().setSubject("1").claim("employeeNo", "E1001").claim("name", "x").claim("role", "ADMIN")
                .setExpiration(new Date(System.currentTimeMillis() - 60000L))
                .signWith(Keys.hmacShaKeyFor(securityProps.getJwtSecret().getBytes(StandardCharsets.UTF_8)), SignatureAlgorithm.HS256)
                .compact();
        assertThat(apiGet(expired, "/api/v1/me").expect(401).json.get("code").asText()).isEqualTo("TOKEN_EXPIRED");

        assertThat(api(HttpMethod.POST, null, "/api/v1/auth/dev-login", "{\"employeeNo\":\"NOPE\"}").expect(401).json.get("code")
                .asText()).isEqualTo("UNAUTHORIZED");
    }

    @Test
    void refreshRotatesAndLogoutRevokes() throws Exception {
        JsonNode token = api(HttpMethod.POST, null, "/api/v1/auth/dev-login", "{\"employeeNo\":\"E1002\"}").expect(200).json;
        assertThat(token.get("expiresIn").asInt()).isEqualTo(1800);
        assertThat(token.get("user").get("name").asText()).isEqualTo("박준호");
        // 사람은 사번으로 가리킨다: 숫자 id · 담당 직무는 없다(2026-12-06)
        assertThat(token.get("user").get("employeeNo").asText()).isEqualTo("E1002");
        assertThat(token.get("user").has("id")).isFalse();
        assertThat(token.get("user").has("jobCodes")).isFalse();
        String refresh = token.get("refreshToken").asText();

        JsonNode renewed = api(HttpMethod.POST, null, "/api/v1/auth/refresh", "{\"refreshToken\":\"" + refresh + "\"}").expect(200).json;
        assertThat(apiGet(renewed.get("accessToken").asText(), "/api/v1/me").expect(200).json.get("employeeNo").asText())
                .isEqualTo("E1002");
        // 한 번 쓴 refresh 토큰은 다시 못 쓴다.
        api(HttpMethod.POST, null, "/api/v1/auth/refresh", "{\"refreshToken\":\"" + refresh + "\"}").expect(401);

        String refresh2 = renewed.get("refreshToken").asText();
        api(HttpMethod.POST, null, "/api/v1/auth/logout", "{\"refreshToken\":\"" + refresh2 + "\"}").expect(200);
        api(HttpMethod.POST, null, "/api/v1/auth/refresh", "{\"refreshToken\":\"" + refresh2 + "\"}").expect(401);
    }

    @Test
    void adminOnlyEndpointsRejectInterviewers() throws Exception {
        String interviewer = login("E1003");

        // 관리자 전용: 신입 · 경력 관리, 페르소나 관리, 질문 은행 쓰기, 사용자 관리
        assertThat(apiGet(interviewer, "/api/v1/new-grad/applicants").expect(403).json.get("code").asText()).isEqualTo("FORBIDDEN");
        apiGet(interviewer, "/api/v1/new-grad/schedule").expect(403);
        apiGet(interviewer, "/api/v1/new-grad/seasons").expect(403);
        uploadTo(interviewer, "/api/v1/new-grad/applicant-files", "x.xlsx", new byte[] { 1, 2, 3 }, "table", "applicant").expect(403);
        apiGet(interviewer, "/api/v1/experienced/applicants").expect(403);
        api(HttpMethod.POST, interviewer, "/api/v1/experienced/applicant-sync", null).expect(403);
        apiGet(interviewer, "/api/v1/experienced/reports").expect(403);
        api(HttpMethod.POST, interviewer, "/api/v1/admin/personas", "{\"name\":\"x\"}").expect(403);
        api(HttpMethod.POST, interviewer, "/api/v1/question-bank", "{\"text\":\"질문\"}").expect(403);
        apiGet(interviewer, "/api/v1/admin/users").expect(403);
        // 읽기는 된다.
        apiGet(interviewer, "/api/v1/personas").expect(200);
        apiGet(interviewer, "/api/v1/question-bank").expect(200);

        // ADMIN 은 된다.
        String admin = login("E1001");
        apiGet(admin, "/api/v1/new-grad/applicants").expect(200);
        apiGet(admin, "/api/v1/experienced/applicants").expect(200);
        apiGet(admin, "/api/v1/admin/users").expect(200);
    }

    @Test
    void internalApiNeedsInternalKey() throws Exception {
        assertThat(apiGet(null, "/internal/v1/rooms/1/context").expect(401).json.get("code").asText()).isEqualTo("UNAUTHORIZED");
        // 사용자 토큰으로는 내부 API 에 못 들어간다.
        apiGet(login("E1001"), "/internal/v1/rooms/1/context").expect(401);
        assertThat(internal(HttpMethod.GET, "/internal/v1/rooms/99999999/context", null).expect(404).json.get("code").asText())
                .isEqualTo("ROOM_NOT_FOUND");
        internal(HttpMethod.PUT, "/internal/v1/rooms/99999999/refined-transcript", "{\"items\":[]}").expect(400);
    }

    @Test
    void unreadableFileIsReportedWithDrmHint() throws Exception {
        String admin = login("E1001");
        // 파일을 열지 못하면 아무것도 바꾸지 않고 400 이다(다른 테스트의 지원자 줄은 그대로다).
        JsonNode error = uploadTo(admin, "/api/v1/new-grad/applicant-files", "drm.xlsx",
                "이것은 엑셀이 아닙니다(DRM 으로 암호화된 파일을 흉내 냄)".getBytes(StandardCharsets.UTF_8), "table", "applicant").expect(400).json;
        assertThat(error.get("code").asText()).isEqualTo("FILE_UNREADABLE");
        assertThat(error.get("message").asText()).contains("DRM");
        // 열 이름 행만 있는 파일은 지원자 줄이 없다.
        assertThat(uploadTo(admin, "/api/v1/new-grad/applicant-files", "empty.xlsx", headerOnly("접수번호", "이름"), "table", "applicant")
                .expect(400).json.get("code").asText()).isEqualTo("FILE_EMPTY");
    }

    private static byte[] headerOnly(String... headers) throws Exception {
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Row header = wb.createSheet("Sheet1").createRow(0);
            for (int i = 0; i < headers.length; i++) {
                header.createCell(i).setCellValue(headers[i]);
            }
            wb.write(out);
            return out.toByteArray();
        }
    }
}
