package com.interview.experienced.attachment.service;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import com.interview.experienced.common.service.ExperiencedProperties;

import lombok.RequiredArgsConstructor;

/**
 * 서버의 폴더 하나에 원본을 두는 파일 저장소(app.experienced.attachment-dir). 파일 이름은 첨부파일 ID + 확장자다
 * (원본의 파일명은 쓰지 않는다. 이름에 지원자의 이름이 들어 있을 수 있다).
 * 서버가 두 대면 두 서버가 같은 폴더(공유 저장소)를 보아야 한다.
 */
@Component
@ConditionalOnProperty(prefix = "app.experienced", name = "attachment-store", havingValue = "local", matchIfMissing = true)
@RequiredArgsConstructor
public class LocalAttachmentStore implements AttachmentStore {

    private final ExperiencedProperties props;

    @Override
    public String put(String attachmentId, String fileName, byte[] bytes) {
        int dot = fileName == null ? -1 : fileName.lastIndexOf('.');
        String ext = dot < 0 ? "" : fileName.substring(dot + 1).toLowerCase();
        String name = attachmentId + (ext.matches("[a-z0-9]{1,8}") ? "." + ext : "");
        try {
            Path dir = Paths.get(props.getAttachmentDir());
            Files.createDirectories(dir);
            Files.write(dir.resolve(name), bytes == null ? new byte[0] : bytes);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return name;
    }

    @Override
    public byte[] read(String storagePath) {
        // 저장소 안의 위치는 put 이 만든 파일 이름뿐이다(폴더를 벗어나는 값은 읽지 않는다)
        if (storagePath == null || !storagePath.matches("[A-Za-z0-9._-]+") || storagePath.contains("..")) {
            return null;
        }
        Path file = Paths.get(props.getAttachmentDir()).resolve(storagePath);
        if (!Files.isRegularFile(file)) {
            return null;
        }
        try {
            return Files.readAllBytes(file);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
