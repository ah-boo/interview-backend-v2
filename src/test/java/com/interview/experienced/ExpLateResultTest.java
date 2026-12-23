package com.interview.experienced;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.interview.experienced.applicant.entity.ExpApplicant;
import com.interview.experienced.applicant.entity.ExpApplicantEducation;
import com.interview.experienced.attachment.entity.ExpAttachment;
import com.interview.experienced.attachment.repository.ExpAttachmentRepository;
import com.interview.experienced.sync.service.ExpCompare;
import com.interview.support.ApiTestSupport;

/**
 * 불러오기가 지원자를 지우는 중에 뒤늦게 온 결과(AI · 첨부파일)가 지운 줄을 되살리지 않게 하는 두 가지(2026-12-17 코드 검토):
 * 결과를 적기 직전에 줄을 잠그고 읽어 앞의 저장이 끝나기를 기다리고, 암호문 · 해시 칸은 지원자 비교에서 뺀다.
 */
class ExpLateResultTest extends ApiTestSupport {

    @Autowired
    private ExpAttachmentRepository attachmentRepository;
    @Autowired
    private PlatformTransactionManager transactionManager;

    @Test
    void theLockedReadWaitsForTheWriterAndSeesWhatItWrote() throws Exception {
        api(HttpMethod.POST, login("E1001"), "/api/v1/experienced/applicant-sync", null).expect(200);
        List<ExpAttachment> files = attachmentRepository.findByApplicantNumberAndDeletedFalseOrderBySequenceNumberAsc("EX-2026-0015");
        assertThat(files).isNotEmpty();
        final String id = files.get(0).getId();
        final Integer round = attachmentRepository.findById(id).get().getRound();
        final Integer bumped = Integer.valueOf(round.intValue() + 1);
        final TransactionTemplate tx = new TransactionTemplate(transactionManager);
        final CountDownLatch written = new CountDownLatch(1);
        final long hold = 400L;
        // 불러오기 노릇: 줄을 고쳐 DB 에 보내고(잠긴다) 잠깐 뒤에 저장을 끝낸다
        Thread writer = new Thread(() -> tx.execute(status -> {
            ExpAttachment a = attachmentRepository.findById(id).get();
            a.setRound(bumped);
            attachmentRepository.saveAndFlush(a);
            written.countDown();
            try {
                Thread.sleep(hold);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            return null;
        }));
        writer.start();
        try {
            assertThat(written.await(10, TimeUnit.SECONDS)).isTrue();
            // 잠그지 않고 읽으면 아직 저장이 끝나지 않은 앞의 값이 보인다(이 값을 믿고 결과를 적으면 지운 줄이 되살아난다)
            Integer unlocked = tx.execute(status -> attachmentRepository.findById(id).get().getRound());
            assertThat(unlocked).isEqualTo(round);
            long started = System.nanoTime();
            Integer seen = tx.execute(status -> attachmentRepository.findLocked(id).get().getRound());
            long waited = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started);
            assertThat(seen).as("잠그고 읽으면 앞의 저장이 끝난 뒤의 값을 본다").isEqualTo(bumped);
            assertThat(waited).as("앞의 저장이 끝날 때까지 기다린다").isGreaterThanOrEqualTo(hold / 2);
        } finally {
            writer.join(10000L);
            tx.execute(status -> {
                ExpAttachment a = attachmentRepository.findById(id).get();
                a.setRound(round);
                attachmentRepository.saveAndFlush(a);
                return null;
            });
        }
    }

    @Test
    void encryptedAndHashColumnsAreNotCompared() {
        ExpApplicantEducation ours = new ExpApplicantEducation();
        ours.setAdvisor("지도교수");
        ours.setAdvisorEncrypted("암호문");
        ours.setAdvisorHash("해시");
        ExpApplicantEducation theirs = new ExpApplicantEducation();
        theirs.setAdvisor("지도교수");
        assertThat(ExpCompare.content(ours, java.util.Collections.<String>emptySet()))
                .isEqualTo(ExpCompare.content(theirs, java.util.Collections.<String>emptySet()));
        theirs.setAdvisor("다른 교수");
        assertThat(ExpCompare.content(ours, java.util.Collections.<String>emptySet()))
                .as("평문 값이 다르면 다르다").isNotEqualTo(ExpCompare.content(theirs, java.util.Collections.<String>emptySet()));

        ExpApplicant a = new ExpApplicant();
        a.setName("이름");
        a.setNameEncrypted("암호문");
        a.setNameHash("해시");
        ExpApplicant b = new ExpApplicant();
        b.setName("이름");
        assertThat(ExpCompare.content(a, ExpCompare.APPLICANT_SKIP)).isEqualTo(ExpCompare.content(b, ExpCompare.APPLICANT_SKIP));
    }
}
