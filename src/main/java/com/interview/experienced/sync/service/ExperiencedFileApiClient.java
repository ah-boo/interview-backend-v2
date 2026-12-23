package com.interview.experienced.sync.service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpMethod;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RequestCallback;
import org.springframework.web.client.ResponseExtractor;
import org.springframework.web.client.RestTemplate;

import com.interview.experienced.attachment.service.ExpAttachments;
import com.interview.experienced.common.service.ExperiencedProperties;

/**
 * 첨부파일의 원본을 파일 키로 하나씩 받는 곳(app.experienced.source=view 일 때만 있다. 설정은 app.experienced.attachment-api.*).
 *
 * **지금 모양은 지어낸 것이다**(받는 방법을 아직 받지 못했다. 2026-12-09): `GET {baseUrl}{path}` 의 `{fileKey}` 자리에 뷰가 준 원본 파일 키를 넣고,
 * 헤더 하나에 인증 키를 넣어 부르면, 응답 본문이 파일 내용 그대로 온다.
 * - 주소 · 경로 · 헤더 이름 · 키 · 제한 시간 · 크기 제한이 다르면 설정만 바꾼다.
 * - 응답의 모양(예: JSON 안에 파일)이나 인증 방식(예: 토큰을 먼저 받는다)이 다르면, 또는 API 가 아니라 공유 폴더 · 뷰에서 받는다면
 *   이 클래스의 {@link #download} 만 고친다. 받은 뒤의 일(저장소에 두기 · 글자 뽑기 · 받기 실패 · 다시 받기)은 {@link ExpAttachments} 가 그대로 한다.
 */
@Component
@ConditionalOnProperty(prefix = "app.experienced", name = "source", havingValue = "view")
public class ExperiencedFileApiClient {

    private final ExperiencedProperties.AttachmentApi api;
    private final RestTemplate template;

    @Autowired
    public ExperiencedFileApiClient(ExperiencedProperties props) {
        this(props.getAttachmentApi(), template(props.getAttachmentApi()));
    }

    /** 테스트는 가짜 응답을 주는 RestTemplate 을 넣는다. */
    public ExperiencedFileApiClient(ExperiencedProperties.AttachmentApi api, RestTemplate template) {
        if (api.getBaseUrl() == null || api.getBaseUrl().trim().isEmpty()) {
            throw new IllegalStateException("app.experienced.source=view 인데 첨부파일을 받는 API 의 주소가 비어 있습니다. "
                    + "환경변수 EXP_FILE_API_URL 을 넣어 주세요(app.experienced.attachment-api.base-url).");
        }
        if (api.getPath() == null || !api.getPath().contains("{fileKey}")) {
            throw new IllegalStateException("첨부파일을 받는 API 의 경로(app.experienced.attachment-api.path)에 {fileKey} 자리가 없습니다: " + api.getPath());
        }
        this.api = api;
        this.template = template;
    }

    private static RestTemplate template(ExperiencedProperties.AttachmentApi api) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Math.max(1, api.getConnectTimeoutSeconds()) * 1000);
        factory.setReadTimeout(Math.max(1, api.getReadTimeoutSeconds()) * 1000);
        return new RestTemplate(factory);
    }

    /**
     * 파일 하나의 내용. 그 키의 파일이 없으면(404) null.
     * 그 밖의 실패(연결 실패 · 제한 시간 · 4xx · 5xx · 크기 제한을 넘음)는 예외다. 부르는 쪽이 받기 실패로 남긴다.
     */
    public byte[] download(String fileKey) {
        if (fileKey == null || fileKey.trim().isEmpty()) {
            return null;
        }
        String base = api.getBaseUrl().trim();
        String url = (base.endsWith("/") ? base.substring(0, base.length() - 1) : base) + api.getPath();
        RequestCallback request = req -> {
            if (api.getAuthHeader() != null && !api.getAuthHeader().trim().isEmpty() && api.getAuthKey() != null && !api.getAuthKey().isEmpty()) {
                req.getHeaders().set(api.getAuthHeader().trim(), api.getAuthKey());
            }
        };
        ResponseExtractor<byte[]> body = response -> {
            long declared = response.getHeaders().getContentLength();
            if (declared > api.getMaxBytes()) {
                throw new TooLargeException(api.getMaxBytes());
            }
            return read(response.getBody(), api.getMaxBytes());
        };
        try {
            return template.execute(url, HttpMethod.GET, request, body, fileKey.trim());
        } catch (HttpClientErrorException.NotFound e) {
            return null;
        }
    }

    /** 크기 제한까지만 읽는다(응답이 크기를 알려 주지 않아도 메모리를 다 쓰지 않게). */
    private static byte[] read(InputStream in, long maxBytes) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        if (in == null) {
            return out.toByteArray();
        }
        byte[] buffer = new byte[8192];
        long total = 0;
        int n;
        while ((n = in.read(buffer)) != -1) {
            total += n;
            if (total > maxBytes) {
                throw new TooLargeException(maxBytes);
            }
            out.write(buffer, 0, n);
        }
        return out.toByteArray();
    }

    /** 크기 제한을 넘은 파일. */
    public static class TooLargeException extends IllegalStateException {
        private static final long serialVersionUID = 1L;

        TooLargeException(long maxBytes) {
            super("첨부파일이 크기 제한(" + maxBytes + "바이트. app.experienced.attachment-api.max-bytes)을 넘습니다.");
        }
    }
}
