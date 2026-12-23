package com.interview.experienced.attachment.service;

/**
 * 경력 첨부파일의 원본을 두는 파일 저장소. 원본 파일은 DB 에 넣지 않는다(`docs/db-v2/20261204/experienced-db.md` 3.8절).
 * 저장소의 종류는 개발 환경에서 정한다. 지금 구현은 서버의 폴더 하나({@link LocalAttachmentStore}, app.experienced.attachment-store=local)다.
 * 다른 저장소를 붙일 때는 이 구현을 고치지 말고 새 클래스 + 설정값으로 한다.
 */
public interface AttachmentStore {

    /** 받은 원본을 둔다. 돌려주는 값은 저장소 안의 위치(첨부파일 표의 storage_path, 500자 이내)다. */
    String put(String attachmentId, String fileName, byte[] bytes);

    /** 그 위치의 원본. 없으면 null. */
    byte[] read(String storagePath);
}
