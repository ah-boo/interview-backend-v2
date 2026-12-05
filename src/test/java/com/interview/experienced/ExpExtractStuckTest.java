package com.interview.experienced;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.interview.common.Times;
import com.interview.support.ApiTestSupport;

/**
 * 추출 중(RUNNING)으로 남은 첨부파일의 정리: 시작한 지 오래된 것만 실패로 돌린다(2026-11-29 검토).
 * 전에는 서버가 뜰 때 RUNNING 을 모두 돌려, 다른 서버가 지금 추출하고 있는 것까지 실패가 됐다.
 * 가져온 지원자와 겹치지 않는 지원자 ID 로 넣고 끝나면 지운다.
 */
class ExpExtractStuckTest extends ApiTestSupport {

    @Autowired
    private ExpAttachments attachments;
    @Autowired
    private ExpAttachmentRepository repository;
    @Autowired
    private ExperiencedProperties props;

    private final List<String> ids = new ArrayList<String>();

    @AfterEach
    void cleanUp() {
        for (String id : ids) {
            repository.deleteById(id);
        }
    }

    /** status 로 남아 있는 첨부파일. 마지막으로 고친 때가 at 이다. */
    private String busy(int seq, String status, LocalDateTime at) {
        ExpAttachment a = new ExpAttachment();
        a.setApplicantNumber("T-STUCK-" + System.nanoTime() % 1000000L);
        a.setSequenceNumber(Integer.valueOf(seq));
        a.setSourceFileKey("T-STUCK/" + seq);
        a.setFileName("stuck.pdf");
        a.setFileKind("PDF");
        a.setStatus(status);
        a.setStoragePath("RUNNING".equals(status) ? "stuck.pdf" : null);
        a.setMethod("TEXT");
        a.stamp("SYSTEM", at);
        String id = repository.save(a).getId();
        ids.add(id);
        return id;
    }

    @Test
    void onlyExtractionsRunningForTooLongAreFailed() {
        // 다른 서버가 방금 시작해 추출하고 있는 것
        String fresh = busy(1, "RUNNING", Times.now());
        // 추출하던 서버가 멈춰 오래 남은 것
        String stuck = busy(2, "RUNNING", Times.now().minusMinutes(props.getExtractStuckMinutes() + 5L));
        // 원본을 받기 전에 서버가 멈춘 것은 받기 실패로 돌린다(다시 추출하면 파일부터 다시 받는다)
        String waiting = busy(3, "WAITING", Times.now().minusMinutes(props.getExtractStuckMinutes() + 5L));

        attachments.failInterrupted();

        assertThat(repository.findById(fresh).get().getStatus()).isEqualTo("RUNNING");
        ExpAttachment failed = repository.findById(stuck).get();
        assertThat(failed.getStatus()).isEqualTo("FAILED");
        assertThat(failed.getFailureReason()).contains("중단");
        assertThat(repository.findById(waiting).get().getStatus()).isEqualTo("DOWNLOAD_FAILED");
        assertThat(failed.getExtractedAt()).isNotNull();

        // 실패로 돌린 뒤에 한 번 더 돌아도 방금 시작한 것은 그대로다
        attachments.failInterrupted();
        assertThat(repository.findById(fresh).get().getStatus()).isEqualTo("RUNNING");
    }
}
