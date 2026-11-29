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

    private final List<Long> ids = new ArrayList<Long>();

    @AfterEach
    void cleanUp() {
        for (Long id : ids) {
            repository.deleteById(id);
        }
    }

    private Long running(int seq, LocalDateTime startedAt) {
        ExpAttachment a = new ExpAttachment();
        a.setApplicantId("T-STUCK-" + System.nanoTime() % 1000000L);
        a.setSeq(seq);
        a.setStatus("RUNNING");
        a.setMethod("TEXT");
        a.setStartedAt(startedAt);
        Long id = repository.save(a).getId();
        ids.add(id);
        return id;
    }

    @Test
    void onlyExtractionsRunningForTooLongAreFailed() {
        // 다른 서버가 방금 시작해 추출하고 있는 것
        Long fresh = running(1, Times.now());
        // 추출하던 서버가 멈춰 오래 남은 것
        Long stuck = running(2, Times.now().minusMinutes(props.getExtractStuckMinutes() + 5L));

        attachments.failInterrupted();

        assertThat(repository.findById(fresh).get().getStatus()).isEqualTo("RUNNING");
        ExpAttachment failed = repository.findById(stuck).get();
        assertThat(failed.getStatus()).isEqualTo("FAILED");
        assertThat(failed.getReasonCode()).isEqualTo("INTERRUPTED");
        assertThat(failed.getExtractedAt()).isNotNull();

        // 실패로 돌린 뒤에 한 번 더 돌아도 방금 시작한 것은 그대로다
        attachments.failInterrupted();
        assertThat(repository.findById(fresh).get().getStatus()).isEqualTo("RUNNING");
    }
}
