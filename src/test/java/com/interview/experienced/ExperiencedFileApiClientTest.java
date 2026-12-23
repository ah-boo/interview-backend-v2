package com.interview.experienced;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.headerDoesNotExist;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.net.SocketTimeoutException;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestTemplate;

import com.interview.experienced.common.service.ExperiencedProperties;
import com.interview.experienced.sync.service.ExperiencedFileApiClient;

/**
 * 첨부파일의 원본을 받는 API(지어낸 모양. 2026-12-09): 파일 키로 하나를 받고, 없으면 null, 그 밖의 실패 · 크기 제한을 넘으면 예외다.
 * 실제 API 는 부르지 않는다(가짜 응답).
 */
class ExperiencedFileApiClientTest {

    private ExperiencedProperties.AttachmentApi api;
    private RestTemplate template;
    private MockRestServiceServer server;

    @BeforeEach
    void setUp() {
        api = new ExperiencedProperties().getAttachmentApi();
        api.setBaseUrl("http://recruit.test/api/");
        api.setAuthKey("test-key");
        template = new RestTemplate();
        server = MockRestServiceServer.bindTo(template).build();
    }

    private ExperiencedFileApiClient client() {
        return new ExperiencedFileApiClient(api, template);
    }

    @Test
    void aFileIsDownloadedByItsKeyWithTheAuthHeader() {
        server.expect(requestTo("http://recruit.test/api/files/F-001")).andExpect(method(HttpMethod.GET)).andExpect(header("X-Api-Key", "test-key"))
                .andRespond(withSuccess(new byte[] { 1, 2, 3 }, MediaType.APPLICATION_OCTET_STREAM));
        assertThat(client().download(" F-001 ")).containsExactly(1, 2, 3);
        server.verify();
    }

    @Test
    void pathAndHeaderComeFromTheSettings() {
        // 경로의 모양과 헤더 이름은 설정으로 바꾼다. 키가 비었으면 헤더를 넣지 않는다
        api.setPath("/download?key={fileKey}");
        api.setAuthKey("");
        server.expect(requestTo("http://recruit.test/api/download?key=F-002")).andExpect(headerDoesNotExist("X-Api-Key"))
                .andRespond(withSuccess(new byte[] { 9 }, MediaType.APPLICATION_OCTET_STREAM));
        assertThat(client().download("F-002")).containsExactly(9);
        server.verify();
    }

    @Test
    void aMissingFileIsNull() {
        server.expect(requestTo("http://recruit.test/api/files/F-404")).andRespond(withStatus(HttpStatus.NOT_FOUND));
        assertThat(client().download("F-404")).isNull();
        // 키가 없으면 부르지 않는다
        assertThat(client().download(null)).isNull();
        assertThat(client().download("  ")).isNull();
        server.verify();
    }

    @Test
    void serverErrorsAndTimeoutsAreExceptions() {
        server.expect(requestTo("http://recruit.test/api/files/F-500")).andRespond(withServerError());
        assertThatThrownBy(() -> client().download("F-500")).isInstanceOf(HttpServerErrorException.class);
        server.reset();
        server.expect(requestTo("http://recruit.test/api/files/F-SLOW")).andRespond(withException(new SocketTimeoutException("Read timed out")));
        assertThatThrownBy(() -> client().download("F-SLOW")).isInstanceOf(ResourceAccessException.class);
    }

    @Test
    void aFileOverTheSizeLimitIsNotTaken() {
        api.setMaxBytes(4);
        server.expect(requestTo("http://recruit.test/api/files/F-BIG")).andRespond(withSuccess(new byte[] { 1, 2, 3, 4, 5 }, MediaType.APPLICATION_OCTET_STREAM));
        assertThatThrownBy(() -> client().download("F-BIG")).isInstanceOf(ExperiencedFileApiClient.TooLargeException.class)
                .hasMessageContaining("max-bytes");
        // 제한과 같은 크기는 받는다
        server.reset();
        server.expect(requestTo("http://recruit.test/api/files/F-FIT")).andRespond(withSuccess(new byte[] { 1, 2, 3, 4 }, MediaType.APPLICATION_OCTET_STREAM));
        assertThat(client().download("F-FIT")).hasSize(4);
    }

    @Test
    void settingsWithoutAnAddressOrAKeyPlaceDoNotStart() {
        api.setBaseUrl(" ");
        assertThatThrownBy(this::client).isInstanceOf(IllegalStateException.class).hasMessageContaining("EXP_FILE_API_URL");
        api.setBaseUrl("http://recruit.test");
        api.setPath("/files");
        assertThatThrownBy(this::client).isInstanceOf(IllegalStateException.class).hasMessageContaining("{fileKey}");
    }
}
