package com.interview.experienced.attachment.service;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import com.interview.experienced.sync.service.ExperiencedSource;

/** 견본 추출기: 견본 원본이 들고 온 글을 그대로 준다. 이미지는 OCR, 그 밖은 텍스트 추출로 적는다. 실제로 파일을 읽지 않는다. */
@Component
@ConditionalOnProperty(prefix = "app.experienced", name = "extractor", havingValue = "fake", matchIfMissing = true)
public class FakeAttachmentExtractor implements AttachmentExtractor {

    @Override
    public Extracted extract(ExperiencedSource.AttachmentFile file, String kind) {
        String method = "IMAGE".equals(kind) ? "OCR" : "TEXT";
        // 저장소에서 다시 읽은 원본에는 견본 글이 따로 없다. 견본의 원본은 글 그대로라 그것을 읽는다
        String text = file.getSampleText() != null ? file.getSampleText()
                : file.getBytes() == null ? "" : new String(file.getBytes(), java.nio.charset.StandardCharsets.UTF_8);
        return Extracted.ok(text, method);
    }
}
