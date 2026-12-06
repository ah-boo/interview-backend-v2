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
 * 시작한 때는 `last_attempted_at` 으로 본다(`docs/db-v2/20261204/experienced-db.md` 2절 11번). 받기 전(WAITING)으로 오래 남은 것은
 * 실패로 돌리지 않고 다시 가져가 받는다. 받기를 가져가는 것은 조건부 UPDATE 라 서버 둘이 함께 받지 않는다.
 * 가져온 지원자와 겹치지 않는 지원자 ID 로 넣고 끝나면 지운다.
 */
class ExpExtractStuckTest extends ApiTestSupport {

    @Autowired
    private ExpAttachments attachments;
    @Autowired
    private ExpAttachmentRepository repository;
    @Autowired
    private ExperiencedProperties props;
    @Autowired
    private org.springframework.transaction.PlatformTransactionManager transactionManager;

    private final List<String> ids = new ArrayList<String>();

    @AfterEach
    void cleanUp() {
        for (String id : ids) {
            repository.deleteById(id);
        }
    }

    /** status 로 남아 있는 첨부파일. 마지막으로 고친 때가 at 이다(받기 · 추출을 시작한 때는 비어 있다). */
    private String busy(int seq, String status, LocalDateTime at) {
        return busy(seq, status, at, null);
    }

    /** status 로 남아 있는 첨부파일. 마지막으로 고친 때가 at, 받기 · 추출을 시작한 때가 attemptedAt 이다. */
    private String busy(int seq, String status, LocalDateTime at, LocalDateTime attemptedAt) {
        ExpAttachment a = new ExpAttachment();
        a.setApplicantNumber("T-STUCK-" + System.nanoTime() % 1000000L);
        a.setSequenceNumber(Integer.valueOf(seq));
        a.setSourceFileKey("T-STUCK/" + seq);
        a.setFileName("stuck.pdf");
        a.setFileKind("PDF");
        a.setStatus(status);
        a.setStoragePath("RUNNING".equals(status) ? "stuck.pdf" : null);
        a.setMethod("TEXT");
        a.setLastAttemptedAt(attemptedAt);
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
        // 원본을 받기 전에 서버가 멈춘 것은 다시 가져가 받는다(견본에 없는 파일이라 받지 못하고 받기 실패가 된다: 멈춰서가 아니라 받아 본 결과다)
        String waiting = busy(3, "WAITING", Times.now().minusMinutes(props.getExtractStuckMinutes() + 5L));
        // 추출을 시작한 지 오래됐으면 그 뒤에 줄을 고쳤어도 멈춘 것이다. 방금 시작했으면 줄이 오래됐어도 멈춘 것이 아니다
        String stuckByStart = busy(4, "RUNNING", Times.now(), Times.now().minusMinutes(props.getExtractStuckMinutes() + 5L));
        String freshByStart = busy(5, "RUNNING", Times.now().minusMinutes(props.getExtractStuckMinutes() + 5L), Times.now());
        // 다른 서버가 방금 받기 시작한 것은 건드리지 않는다
        String downloading = busy(6, "WAITING", Times.now().minusMinutes(props.getExtractStuckMinutes() + 5L), Times.now());

        attachments.failInterrupted();

        assertThat(repository.findById(fresh).get().getStatus()).isEqualTo("RUNNING");
        ExpAttachment failed = repository.findById(stuck).get();
        assertThat(failed.getStatus()).isEqualTo("FAILED");
        assertThat(failed.getFailureReason()).contains("중단");
        assertThat(failed.getExtractedAt()).isNotNull();
        ExpAttachment retried = repository.findById(waiting).get();
        assertThat(retried.getStatus()).isEqualTo("DOWNLOAD_FAILED");
        assertThat(retried.getFailureReason()).as("다시 받아 본 결과").contains("원본 파일을 받지 못했습니다");
        assertThat(retried.getLastAttemptedAt()).as("받기를 시작한 때").isNotNull();
        assertThat(repository.findById(stuckByStart).get().getStatus()).isEqualTo("FAILED");
        assertThat(repository.findById(freshByStart).get().getStatus()).isEqualTo("RUNNING");
        assertThat(repository.findById(downloading).get().getStatus()).isEqualTo("WAITING");

        // 실패로 돌린 뒤에 한 번 더 돌아도 방금 시작한 것은 그대로다
        attachments.failInterrupted();
        assertThat(repository.findById(fresh).get().getStatus()).isEqualTo("RUNNING");
    }

    @Test
    void downloadIsClaimedByOneServerOnly() {
        final LocalDateTime now = Times.now();
        final LocalDateTime staleBefore = now.minusMinutes(props.getExtractStuckMinutes());
        final String id = busy(7, "WAITING", now);
        final Integer round = Integer.valueOf(1);
        assertThat(claim(id, round, now, staleBefore)).as("첫 서버").isEqualTo(1);
        assertThat(claim(id, round, now, staleBefore)).as("둘째 서버").isZero();
        assertThat(claim(id, Integer.valueOf(2), now, staleBefore)).as("지난 회차").isZero();
        // 받던 서버가 멈춰 오래 지나면 다른 서버가 다시 가져간다
        LocalDateTime later = now.plusMinutes(props.getExtractStuckMinutes() + 1L);
        assertThat(claim(id, round, later, later.minusMinutes(props.getExtractStuckMinutes()))).as("멈춘 뒤").isEqualTo(1);
        assertThat(repository.findById(id).get().getStatus()).isEqualTo("WAITING");
        // 추출 중인 줄은 가져갈 것이 없다
        assertThat(claim(busy(8, "RUNNING", now), round, now, staleBefore)).isZero();
    }

    private int claim(final String id, final Integer round, final LocalDateTime now, final LocalDateTime staleBefore) {
        return new org.springframework.transaction.support.TransactionTemplate(transactionManager)
                .execute(status -> Integer.valueOf(repository.claimDownload(id, round, now, staleBefore))).intValue();
    }
}
