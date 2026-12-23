package com.interview.agentconfig;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.interview.agent.AgentException;
import com.interview.agent.AgentProperties;
import com.interview.agent.HttpAgentClient;
import com.interview.agent.dto.FollowUpTestDtos;
import com.interview.agentconfig.dto.Track;
import com.interview.auth.service.AppSecurityProperties;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;

/** HttpAgentClient 가 꼬리 질문 테스트를 정한 모양대로 부르는지(경로, X-Internal-Key, 본문의 필드)를 가짜 HTTP 서버로 확인한다. */
class FollowUpTestHttpCallTest {

    private static final String PATH = "/internal/v1/follow-ups/test";

    private HttpServer server;
    private HttpAgentClient client;
    private volatile String receivedBody;
    private volatile String receivedKey;
    private volatile int status = 200;
    private volatile String response = "{\"items\":[\"첫째 꼬리 질문\",\"둘째 꼬리 질문\"],\"model\":\"m1\"}";

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext(PATH, new HttpHandler() {
            @Override
            public void handle(HttpExchange exchange) throws IOException {
                receivedBody = read(exchange.getRequestBody());
                receivedKey = exchange.getRequestHeaders().getFirst("X-Internal-Key");
                byte[] bytes = response.getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(status, bytes.length);
                OutputStream out = exchange.getResponseBody();
                out.write(bytes);
                out.close();
            }
        });
        server.start();
        AgentProperties props = new AgentProperties();
        props.setBaseUrl("http://127.0.0.1:" + server.getAddress().getPort());
        props.setConnectTimeoutSeconds(2);
        // 모르는 필드에 엄격한 ObjectMapper 로도 응답이 읽혀야 한다(Agent 가 필드를 늘려도 깨지지 않게).
        client = new HttpAgentClient(props, new AppSecurityProperties(), new ObjectMapper());
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    @Test
    void postsTheSixFieldsAndReadsItems() throws Exception {
        FollowUpTestDtos.Response result = client
                .followUpTest(new FollowUpTestDtos.Request("샘플 답변", "지침", 2, "", Track.EXPERIENCED, "기술면접"));

        assertThat(result.getItems()).containsExactly("첫째 꼬리 질문", "둘째 꼬리 질문");
        assertThat(receivedKey).isEqualTo("dev-internal-key");
        JsonNode sent = new ObjectMapper().readTree(receivedBody);
        List<String> fields = new ArrayList<String>();
        sent.fieldNames().forEachRemaining(fields::add);
        assertThat(fields).containsExactlyInAnyOrder("answer", "prompt", "count", "ban", "track", "interviewTypeName");
        assertThat(sent.get("answer").asText()).isEqualTo("샘플 답변");
        assertThat(sent.get("prompt").asText()).isEqualTo("지침");
        assertThat(sent.get("count").asInt()).isEqualTo(2);
        assertThat(sent.get("ban").asText()).isEmpty();
        assertThat(sent.get("track").asText()).isEqualTo("EXPERIENCED");
        assertThat(sent.get("interviewTypeName").asText()).isEqualTo("기술면접");
    }

    @Test
    void agentErrorBecomesAgentException() {
        status = 500;
        response = "{\"code\":\"MODEL_FAILED\",\"message\":\"모델이 응답하지 않습니다.\",\"details\":{}}";
        Throwable thrown = catchThrowable(
                () -> client.followUpTest(new FollowUpTestDtos.Request("답변", "지침", 1, "", Track.NEW_GRAD, "임원면접")));
        assertThat(thrown).isInstanceOf(AgentException.class);
        assertThat(((AgentException) thrown).getCode()).isEqualTo("MODEL_FAILED");
    }

    private static String read(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[4096];
        int n;
        while ((n = in.read(buffer)) > 0) {
            out.write(buffer, 0, n);
        }
        return new String(out.toByteArray(), StandardCharsets.UTF_8);
    }
}
