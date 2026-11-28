package com.interview.experienced;

/**
 * 첨부파일(워드 · PPT · PDF · 이미지)에서 글자를 뽑는 곳의 교체 지점. app.experienced.extractor 로 고른다.
 * - fake: {@link FakeAttachmentExtractor}(견본 원본이 들고 온 글을 그대로 준다). 지금 있는 구현은 이것 하나다.
 * - 실제 추출기(텍스트 추출, OCR)는 아직 만들지 않았다.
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
