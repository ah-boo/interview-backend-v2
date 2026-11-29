package com.interview.apidocs;

import org.springdoc.core.GroupedOpenApi;
import org.springdoc.core.SpringDocUtils;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.core.annotation.AuthenticationPrincipal;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;

/**
 * API 문서 화면(Swagger UI)의 설정. springdoc.api-docs.enabled=true 일 때만 뜬다(local 의 기본. dev · prod 는 꺼져 있다).
 *
 * <ul>
 * <li>화면: /swagger-ui.html, 원문: /v3/api-docs. 묶음은 둘이다: 화면이 부르는 것(/api/v1), Agent 가 부르는 것(/internal/v1).</li>
 * <li>API 명세의 원본은 docs/contract/api-contract.md 다. 이 화면은 코드에서 뽑은 것이라, 코드가 문서와 같은지 볼 때와 직접 불러 볼 때 쓴다.
 * 응답을 JSON 그대로(JsonNode) 돌려주는 곳은 화면에 칸의 이름이 나오지 않는다. 그런 곳의 모양은 문서를 본다.</li>
 * <li>불러 보려면: 화면의 auth 묶음에서 로그인해 받은 accessToken 을 오른쪽 위 Authorize 에 넣는다.</li>
 * </ul>
 */
@Configuration
@ConditionalOnProperty(name = "springdoc.api-docs.enabled", havingValue = "true")
public class ApiDocsConfig {

    private static final String BEARER = "accessToken";
    private static final String INTERNAL = "internalKey";

    static {
        // 로그인한 사용자(@AuthenticationPrincipal CurrentUser)는 토큰에서 꺼낸다. 요청의 칸이 아니므로 화면에 내지 않는다
        SpringDocUtils.getConfig().addAnnotationsToIgnore(AuthenticationPrincipal.class);
        // JSON 을 그대로 주고받는 곳: Jackson 내부 구조 대신 "객체"로만 보이게 한다
        SpringDocUtils.getConfig().replaceWithClass(JsonNode.class, Object.class);
        SpringDocUtils.getConfig().replaceWithClass(ObjectNode.class, Object.class);
        SpringDocUtils.getConfig().replaceWithClass(ArrayNode.class, Object.class);
    }

    @Bean
    public OpenAPI interviewOpenApi() {
        return new OpenAPI()
                .info(new Info().title("interview-backend API").version("v1")
                        .description("코드에서 뽑은 API 목록이다. 요청 · 응답의 뜻과 규칙의 원본은 docs/contract/api-contract.md 다."))
                .components(new Components()
                        .addSecuritySchemes(BEARER, new SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("bearer").bearerFormat("JWT")
                                .description("로그인 응답의 accessToken"))
                        .addSecuritySchemes(INTERNAL, new SecurityScheme().type(SecurityScheme.Type.APIKEY).in(SecurityScheme.In.HEADER)
                                .name("X-Internal-Key").description("Agent 가 백엔드를 부를 때 쓰는 키(/internal/v1)")))
                .addSecurityItem(new SecurityRequirement().addList(BEARER));
    }

    @Bean
    public GroupedOpenApi screenApi() {
        return GroupedOpenApi.builder().group("1-screen").displayName("화면이 부르는 API (/api/v1)").pathsToMatch("/api/v1/**").build();
    }

    @Bean
    public GroupedOpenApi internalApi() {
        return GroupedOpenApi.builder().group("2-internal").displayName("Agent 가 부르는 API (/internal/v1)").pathsToMatch("/internal/v1/**")
                .addOpenApiCustomiser(api -> api.addSecurityItem(new SecurityRequirement().addList(INTERNAL))).build();
    }
}
