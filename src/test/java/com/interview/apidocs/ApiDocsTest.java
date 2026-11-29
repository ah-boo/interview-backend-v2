package com.interview.apidocs;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;
import com.interview.support.ApiTestSupport;

/** API 문서 화면(Swagger UI)이 local 에서 로그인 없이 열리고, 코드의 API 가 실려 있는지 본다. */
class ApiDocsTest extends ApiTestSupport {

    @Test
    void apiDocsListTheScreenAndInternalApis() throws Exception {
        JsonNode screen = apiGet(null, "/v3/api-docs/1-screen").expect(200).json;
        assertThat(screen.get("openapi").asText()).startsWith("3.");
        assertThat(screen.get("paths").has("/api/v1/health")).isTrue();
        assertThat(screen.get("paths").has("/api/v1/auth/dev-login")).as("local 에서는 개발용 로그인이 보인다").isTrue();
        assertThat(screen.get("paths").size()).isGreaterThan(50);
        assertThat(screen.get("components").get("securitySchemes").has("accessToken")).isTrue();
        assertThat(screen.at("/paths/~1api~1v1~1agents/post/parameters").isMissingNode()).as("로그인한 사용자(@AuthenticationPrincipal)는 요청의 칸으로 나오지 않는다").isTrue();
        for (java.util.Iterator<String> it = screen.get("paths").fieldNames(); it.hasNext();) {
            assertThat(it.next()).startsWith("/api/v1/");
        }

        JsonNode internal = apiGet(null, "/v3/api-docs/2-internal").expect(200).json;
        assertThat(internal.get("paths").size()).isGreaterThan(0);
        for (java.util.Iterator<String> it = internal.get("paths").fieldNames(); it.hasNext();) {
            assertThat(it.next()).startsWith("/internal/v1/");
        }
    }
}
