package com.interview.experienced.attachment.service;

import com.interview.experienced.sync.service.ExperiencedSource;

/**
 * 첨부파일(워드 · PPT · PDF · 이미지)에서 글자를 뽑는 곳의 교체 지점. app.experienced.extractor 로 고른다.
 * - fake: {@link FakeAttachmentExtractor}(견본 원본이 들고 온 글을 그대로 준다). 지금 있는 구현은 이것 하나다.
 * - 실제 추출기는 이 레포에 없다. 경력 이력서 처리는 사내에서 먼저 만든 것(여러 형식의 파일 → 파일마다 정규식으로
 *   개인정보 블라인드 → LLM)을 기반으로 한다. 여기에 새로 만들지 말고 사내 것을 옮겨 온다(공통 문서 19번 6장. 2026-11-30).
 * 구현은 오래 걸릴 수 있다. 부르는 쪽({@link ExpAttachments})이 요청 스레드 밖에서 부른다.
 */
public interface AttachmentExtractor {

    /** kind: WORD · PPT · PDF · IMAGE. 지원하지 않는 형식(OTHER)은 부르지 않는다. */
    Extracted extract(ExperiencedSource.AttachmentFile file, String kind);

    class Extracted {
        private final String text;
        private final String method;
        private final String failCode;

        private Extracted(String text, String method, String failCode) {
            this.text = text;
            this.method = method;
            this.failCode = failCode;
        }

        /** method: TEXT · OCR */
        public static Extracted ok(String text, String method) {
            return new Extracted(text == null ? "" : text, method, "");
        }

        /** failCode: TIMEOUT · LOCKED · ERROR */
        public static Extracted failed(String failCode, String method) {
            return new Extracted("", method, failCode);
        }

        public String getText() {
            return text;
        }

        public String getMethod() {
            return method;
        }

        public String getFailCode() {
            return failCode;
        }
    }
}
