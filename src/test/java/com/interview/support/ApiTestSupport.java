package com.interview.support;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.Callable;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.interview.agentconfig.entity.AuditedRow;
import com.interview.common.Times;
import com.interview.user.entity.Permission;
import com.interview.user.entity.PermissionAssignment;
import com.interview.user.repository.PermissionAssignmentRepository;

/**
 * 통합 테스트의 공통 바탕: local + test 프로파일(메모리 H2, Fake Agent, 시드 데이터)로 앱 전체를 띄우고 MockMvc 로 부른다.
 * 테스트 클래스들이 같은 설정을 쓰므로 Spring 컨텍스트(와 DB)는 한 번만 만들어져 공유된다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({ "local", "test" })
public abstract class ApiTestSupport {

    protected static final String INTERNAL_KEY = "dev-internal-key";
    protected static final String XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    @Autowired
    protected MockMvc mockMvc;

    @Autowired
    protected ObjectMapper objectMapper;

    @Autowired
    private PermissionAssignmentRepository seedPermissionRepository;

    @Autowired
    private org.springframework.jdbc.core.JdbcTemplate fixtureJdbc;

    /**
     * 부모 줄 없이 견본 줄 하나만 넣는 테스트용: 그 동안만 외래 키 검사를 끈다(테스트 DB 에만 설계의 참조를 외래 키로 걸어 둔다. DesignConstraintsOnH2).
     * 서버 코드가 쓰는 줄에는 쓰지 않는다(그 줄이 외래 키를 지키는지 보려는 것이다). CHECK 제약은 그대로 걸린다.
     */
    protected <T> T withoutForeignKeys(Callable<T> insert) throws Exception {
        fixtureJdbc.execute("SET REFERENTIAL_INTEGRITY FALSE");
        try {
            return insert.call();
        } finally {
            fixtureJdbc.execute("SET REFERENTIAL_INTEGRITY TRUE");
        }
    }

    /** 시드의 면접위원(dev-login 사번). */
    private static final String[] SEED_INTERVIEWERS = { "E1002", "E1003", "E1004", "E1005", "E1006" };

    /**
     * 시드 면접위원이 로그인할 수 있게 면접위원 권한 줄(신입 일정, 끝은 11일 뒤 0시)을 채워 둔다.
     * 테스트 프로파일은 신입 · 경력 시드를 끄므로 권한의 근거(신입 평가위원조 · 경력 면접 일정)가 비어 있고, 그러면 로그인이 403 GRANT_NONE 이다.
     * 쓸 수 있는 면접위원 줄이 없는 사람만 채운다(근거에 없는 사람의 줄은 GrantService.sync 가 그대로 둔다). 권한 규칙 자체는 UserAdminApiTest 가 본다.
     */
    @BeforeEach
    void keepSeedInterviewersUsable() {
        java.time.LocalDateTime now = Times.now();
        java.time.LocalDateTime endAt = Times.today().plusDays(11).atStartOfDay();
        for (String employeeNo : SEED_INTERVIEWERS) {
            PermissionAssignment row = null;
            boolean usable = false;
            for (PermissionAssignment a : seedPermissionRepository.findByUserId(employeeNo)) {
                if (Permission.INTERVIEWER.equals(a.getPermissionCode())) {
                    usable = usable || (!a.getStartAt().isAfter(now) && (a.getEndAt() == null || a.getEndAt().isAfter(now)));
                    if (PermissionAssignment.NEW_GRAD_SCHEDULE.equals(a.getGrantSource())) {
                        row = a;
                    }
                }
            }
            if (usable) {
                continue;
            }
            if (row == null) {
                row = new PermissionAssignment();
                row.setPermissionCode(Permission.INTERVIEWER);
                row.setUserId(employeeNo);
                row.setGrantSource(PermissionAssignment.NEW_GRAD_SCHEDULE);
                row.setStartAt(now.minusDays(1));
                row.stamp(AuditedRow.SYSTEM, now);
            }
            row.setEndAt(endAt);
            seedPermissionRepository.save(row);
        }
    }

    /** HTTP 응답 한 건(상태 + JSON 본문). */
    public static class Result {
        public final int status;
        public final String text;
        public final JsonNode json;

        Result(int status, String text, JsonNode json) {
            this.status = status;
            this.text = text;
            this.json = json;
        }

        public Result expect(int expectedStatus) {
            assertThat(status).as("응답: %s", text).isEqualTo(expectedStatus);
            return this;
        }
    }

    protected String login(String employeeNo) throws Exception {
        Result r = call(HttpMethod.POST, "/api/v1/auth/dev-login", null, "{\"employeeNo\":\"" + employeeNo + "\"}").expect(200);
        return r.json.get("accessToken").asText();
    }

    protected Result apiGet(String token, String url) throws Exception {
        return call(HttpMethod.GET, url, token, null);
    }

    protected Result api(HttpMethod method, String token, String url, String body) throws Exception {
        return call(method, url, token, body);
    }

    /** Agent 인 척 내부 API 를 부른다. */
    protected Result internal(HttpMethod method, String url, String body) throws Exception {
        MockHttpServletRequestBuilder builder = request(method, url).header("X-Internal-Key", INTERNAL_KEY);
        if (body != null) {
            builder.contentType(MediaType.APPLICATION_JSON).content(body.getBytes(StandardCharsets.UTF_8));
        }
        return perform(builder);
    }

    /** 파일 하나와 글자 값 하나를 multipart 로 올린다(예: 신입 지원자 파일의 table, 일정 파일의 kind). */
    protected Result uploadTo(String token, String url, String fileName, byte[] content, String paramName, String paramValue)
            throws Exception {
        MockHttpServletRequestBuilder builder = multipart(url).file(new MockMultipartFile("file", fileName, XLSX, content));
        if (paramName != null) {
            builder.param(paramName, paramValue);
        }
        if (token != null) {
            builder.header("Authorization", "Bearer " + token);
        }
        return perform(builder);
    }

    /** 파일 여러 개("file" 을 여러 번)와 글자 값들(이름, 값 차례)을 multipart 로 올린다(예: 신입 일정 파일 여러 개. 2026-12-21). */
    protected Result uploadFilesTo(String token, String url, java.util.Map<String, byte[]> files, String... params) throws Exception {
        org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder builder = multipart(url);
        for (java.util.Map.Entry<String, byte[]> f : files.entrySet()) {
            builder.file(new MockMultipartFile("file", f.getKey(), XLSX, f.getValue()));
        }
        for (int i = 0; i + 1 < params.length; i += 2) {
            builder.param(params[i], params[i + 1]);
        }
        if (token != null) {
            builder.header("Authorization", "Bearer " + token);
        }
        return perform(builder);
    }

    protected byte[] download(String token, String url) throws Exception {
        MockHttpServletResponse response = mockMvc.perform(get(url).header("Authorization", "Bearer " + token))
                .andReturn().getResponse();
        assertThat(response.getStatus()).isEqualTo(200);
        return response.getContentAsByteArray();
    }

    /** 조건이 참이 될 때까지 기다린다(비동기 AI 작업용). */
    protected void await(String what, Callable<Boolean> condition) throws Exception {
        long deadline = System.currentTimeMillis() + 30000L;
        while (System.currentTimeMillis() < deadline) {
            if (condition.call()) {
                return;
            }
            Thread.sleep(100L);
        }
        throw new AssertionError("시간 안에 끝나지 않음: " + what);
    }

    private Result call(HttpMethod method, String url, String token, String body) throws Exception {
        MockHttpServletRequestBuilder builder = request(method, url);
        if (token != null) {
            builder.header("Authorization", "Bearer " + token);
        }
        if (body != null) {
            builder.contentType(MediaType.APPLICATION_JSON).content(body.getBytes(StandardCharsets.UTF_8));
        }
        return perform(builder);
    }

    private Result perform(MockHttpServletRequestBuilder builder) throws Exception {
        MockHttpServletResponse response = mockMvc.perform(builder).andReturn().getResponse();
        String text = response.getContentAsString(StandardCharsets.UTF_8);
        JsonNode json = null;
        if (!text.isEmpty() && text.trim().startsWith("{")) {
            json = objectMapper.readTree(text);
        }
        return new Result(response.getStatus(), text, json);
    }
}
