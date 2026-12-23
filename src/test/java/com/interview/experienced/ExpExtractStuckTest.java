package com.interview.experienced;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.interview.common.Times;
import com.interview.experienced.attachment.entity.ExpAttachment;
import com.interview.experienced.attachment.repository.ExpAttachmentRepository;
import com.interview.experienced.attachment.service.AttachmentStore;
import com.interview.experienced.attachment.service.ExpAttachments;
import com.interview.experienced.common.service.ExperiencedProperties;
import com.interview.experienced.sync.service.FakeExperiencedSource;
import com.interview.support.ApiTestSupport;

/**
 * 추출 중(RUNNING)으로 남은 첨부파일의 정리: 시작한 지 오래된 것만 실패로 돌린다(2026-11-29 검토).
 * 전에는 서버가 뜰 때 RUNNING 을 모두 돌려, 다른 서버가 지금 추출하고 있는 것까지 실패가 됐다.
 * 시작한 때는 `last_attempted_at` 으로 본다(`docs/db-v2/20261204/experienced-db.md` 2절 11번). 받기 전(WAITING)으로 오래 남은 것 가운데
 * 받기를 시작한 적이 없는 것은 다시 가져가 받고, 시작한 적이 있는 것은 받기 실패로 돌린다(2026-12-07. 끝없이 다시 받지 않게).
 * 받기를 가져가는 것은 조건부 UPDATE 라 서버 둘이 함께 받지 않는다.
 * 가져온 지원자와 겹치지 않는 지원자 ID 로 넣고 끝나면 지운다.
 */
class ExpExtractStuckTest extends ApiTestSupport {

    private static final String LONG_TEXT = "견본 이력서의 글입니다. 글자 수가 기준보다 많아야 정상으로 봅니다. 회로 설계와 공정 개선을 맡아 검증 시간을 줄였습니다. 협업과 문서화를 맡았습니다.";

    @Autowired
    private ExpAttachments attachments;
    @Autowired
    private ExpAttachmentRepository repository;
    @Autowired
    private AttachmentStore store;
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
        String stuck = busy(2, "RUNNING", Times.now().minusMinutes(props.getExtractStuckMinutes() + 5L),
                Times.now().minusMinutes(props.getExtractStuckMinutes() + 5L));
        // 원본을 받기 전에 서버가 멈춘 것은 다시 가져가 받는다(견본에 없는 파일이라 받지 못하고 받기 실패가 된다: 멈춰서가 아니라 받아 본 결과다)
        String waiting = busy(3, "WAITING", Times.now().minusMinutes(props.getExtractStuckMinutes() + 5L));
        // 추출을 시작한 지 오래됐으면 그 뒤에 줄을 고쳤어도 멈춘 것이다. 방금 시작했으면 줄이 오래됐어도 멈춘 것이 아니다
        String stuckByStart = busy(4, "RUNNING", Times.now(), Times.now().minusMinutes(props.getExtractStuckMinutes() + 5L));
        String freshByStart = busy(5, "RUNNING", Times.now().minusMinutes(props.getExtractStuckMinutes() + 5L), Times.now());
        // 다른 서버가 방금 받기 시작한 것은 건드리지 않는다
        String downloading = busy(6, "WAITING", Times.now().minusMinutes(props.getExtractStuckMinutes() + 5L), Times.now());
        // 받기를 시작한 지 오래됐는데 아직 받기 전인 것(받다가 서버가 멈췄다)은 다시 받지 않고 받기 실패로 돌린다
        String diedDownloading = busy(9, "WAITING", Times.now(), Times.now().minusMinutes(props.getExtractStuckMinutes() + 5L));

        assertThat(attachments.failInterrupted()).as("실패로 돌린 수: 추출 둘 + 받기 하나").isEqualTo(3);
        ExpAttachment died = repository.findById(diedDownloading).get();
        assertThat(died.getStatus()).isEqualTo("DOWNLOAD_FAILED");
        assertThat(died.getFailureReason()).contains("중단");
        assertThat(died.getExtractedAt()).isNotNull();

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

    /** 받은 원본을 저장소에 두지 못하면 받기 전으로 남기지 않고 받기 실패로 적는다(2026-12-07. 남기면 끝없이 다시 받는다). */
    @Test
    void failingToStoreTheFileIsADownloadFailure() throws java.io.IOException {
        String id = busy(10, "WAITING", Times.now().minusMinutes(props.getExtractStuckMinutes() + 5L));
        ExpAttachment a = repository.findById(id).get();
        // 견본에 있는 파일이라 받기는 된다
        a.setSourceFileKey(FakeExperiencedSource.applicantId(0) + "/1");
        repository.save(a);
        String dir = props.getAttachmentDir();
        java.nio.file.Path notADirectory = java.nio.file.Files.createTempFile("exp-attachments", ".tmp");
        try {
            // 저장 폴더 자리에 파일이 있어 원본을 둘 수 없다
            props.setAttachmentDir(notADirectory.toString());
            attachments.failInterrupted();
        } finally {
            props.setAttachmentDir(dir);
            java.nio.file.Files.deleteIfExists(notADirectory);
        }
        ExpAttachment failed = repository.findById(id).get();
        assertThat(failed.getStatus()).isEqualTo("DOWNLOAD_FAILED");
        assertThat(failed.getFailureReason()).contains("원본 파일을 받지 못했습니다");
        assertThat(failed.getStoragePath()).isNull();
        assertThat(failed.getExtractedAt()).isNotNull();
        // 다시 돌아도 다시 받지 않는다(받기 전이 아니다)
        assertThat(attachments.failInterrupted()).isZero();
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
        // 추출은 순서를 기다리는(시작한 때가 빈) 것만 한 번 가져간다. 시작한 것은 오래됐어도 가져가지 않는다(실패로 돌린다)
        String waiting = busy(8, "RUNNING", now);
        assertThat(claim(waiting, round, now, staleBefore)).isEqualTo(1);
        assertThat(claim(waiting, round, now, staleBefore)).isZero();
        assertThat(claim(busy(11, "RUNNING", now, now.minusDays(1)), round, now, staleBefore)).isZero();
    }

    /** 추출 순서를 오래 기다린 것은 멈춘 것이 아니다: 실패로 돌리지 않고 다시 맡긴다(2026-12-16). */
    @Test
    void extractionWaitingForItsTurnIsNotFailed() throws java.io.IOException {
        String id = busy(12, "RUNNING", Times.now().minusMinutes(props.getExtractStuckMinutes() + 5L));
        ExpAttachment a = repository.findById(id).get();
        a.setStoragePath(store.put(id, "stuck.pdf", LONG_TEXT.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        repository.save(a);
        assertThat(attachments.failInterrupted()).as("실패로 돌린 것이 없다").isZero();
        ExpAttachment done = repository.findById(id).get();
        assertThat(done.getStatus()).isEqualTo("OK");
        assertThat(done.getText()).isEqualTo(LONG_TEXT);
        assertThat(done.usedRound()).isEqualTo(1);
        assertThat(done.getLastAttemptedAt()).as("실제로 시작한 때").isNotNull();
    }

    /** 다시 추출하다가 서버가 멈추거나 파일을 받지 못해도 앞에 뽑은 글은 남는다(2026-12-16). */
    @Test
    void earlierTextIsKeptWhenReextractionFails() {
        LocalDateTime old = Times.now().minusMinutes(props.getExtractStuckMinutes() + 5L);
        String interrupted = busy(13, "RUNNING", old, old);
        // 저장소에 원본이 없고 견본에도 없는 파일이라 다시 받지 못한다
        String missing = busy(14, "RUNNING", old);
        for (String id : new String[] { interrupted, missing }) {
            ExpAttachment a = repository.findById(id).get();
            a.setText(LONG_TEXT);
            // 하나는 글의 회차 칸을 두기 전에 뽑은 것(칸이 비었다)이다
            a.setTextRound(id.equals(missing) ? null : Integer.valueOf(1));
            a.setRound(Integer.valueOf(2));
            repository.save(a);
        }
        attachments.failInterrupted();
        for (String id : new String[] { interrupted, missing }) {
            ExpAttachment a = repository.findById(id).get();
            assertThat(a.getStatus()).isEqualTo("OK");
            assertThat(a.getText()).isEqualTo(LONG_TEXT);
            assertThat(a.usedRound()).as("글은 바뀌지 않았다").isEqualTo(1);
            assertThat(a.getStoragePath()).isNotNull();
            assertThat(a.getFailureReason()).contains("앞에 추출한 글을 그대로 둡니다");
        }
        assertThat(repository.findById(interrupted).get().getFailureReason()).contains("중단");
        assertThat(repository.findById(missing).get().getFailureReason()).contains("원본 파일을 받지 못했습니다");
    }

    private int claim(final String id, final Integer round, final LocalDateTime now, final LocalDateTime staleBefore) {
        return new org.springframework.transaction.support.TransactionTemplate(transactionManager)
                .execute(status -> Integer.valueOf(repository.claim(id, round, now, staleBefore))).intValue();
    }
}
