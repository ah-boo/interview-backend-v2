package com.interview.mail;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.interview.common.Times;
import com.interview.support.ApiTestSupport;

/**
 * 메일을 "보내는 중"으로 잡는 조건: 지금 보낼 차례인 것만 잡는다.
 * 서버가 여러 대일 때 다른 서버가 보내는 중이거나 이미 끝낸 메일을 다시 잡아 두 번 보내던 것을 막는다(2026-11-29 검토).
 * 다른 테스트가 남긴 메일도 같이 나갈 수 있어, 보낸 수가 아니라 이 테스트가 넣은 줄의 상태로 확인한다.
 */
class MailClaimTest extends ApiTestSupport {

    @Autowired
    private MailProperties props;
    @Autowired
    private MailService mailService;
    @Autowired
    private MailDeliveryRepository repository;

    private Long id;

    @AfterEach
    void cleanUp() {
        props.setMode(MailProperties.OFF);
        if (id != null) {
            repository.deleteById(id);
        }
    }

    private MailDelivery row(MailStatus status, int attempts, LocalDateTime updatedAt, LocalDateTime nextRetryAt) {
        MailDelivery d = new MailDelivery();
        // 실제 면접과 겹치지 않는 번호(면접 × 사번은 유일해야 한다)
        d.setInterviewId(990000000L + System.nanoTime() % 1000000L);
        d.setEmployeeNo("T-CLAIM");
        d.setRecipientId("t-claim");
        d.setRecipientName("테스트");
        d.setSubject("테스트 메일");
        d.setBody("본문");
        d.setStatus(status);
        d.setAttempts(attempts);
        d.setNextRetryAt(nextRetryAt);
        d.setCreatedAt(updatedAt);
        d.setUpdatedAt(updatedAt);
        id = repository.save(d).getId();
        return d;
    }

    private MailDelivery reload() {
        return repository.findById(id).get();
    }

    @Test
    void mailBeingSentByAnotherServerIsNotSentAgain() {
        props.setMode("log");
        // 다른 서버가 방금 잡아 보내는 중인 메일
        row(MailStatus.SENDING, 1, Times.now(), null);

        mailService.runOnce();

        assertThat(reload().getStatus()).isEqualTo(MailStatus.SENDING);
        assertThat(reload().getAttempts()).isEqualTo(1);
        assertThat(reload().getSentAt()).isNull();
    }

    @Test
    void finishedMailIsNotSentAgain() {
        props.setMode("log");
        row(MailStatus.SUCCEEDED, 1, Times.now().minusHours(2), null);
        mailService.runOnce();
        assertThat(reload().getStatus()).isEqualTo(MailStatus.SUCCEEDED);
        assertThat(reload().getAttempts()).isEqualTo(1);
        repository.deleteById(id);

        row(MailStatus.FAILED, 3, Times.now().minusHours(2), null);
        mailService.runOnce();
        assertThat(reload().getStatus()).isEqualTo(MailStatus.FAILED);
        assertThat(reload().getAttempts()).isEqualTo(3);
    }

    @Test
    void retryWaitsUntilItsTime() {
        props.setMode("log");
        row(MailStatus.RETRY, 1, Times.now(), Times.now().plusMinutes(5));

        mailService.runOnce();

        assertThat(reload().getStatus()).isEqualTo(MailStatus.RETRY);
        assertThat(reload().getAttempts()).isEqualTo(1);
    }

    @Test
    void waitingAndDueAndStuckMailAreSentOnce() {
        props.setMode("log");
        row(MailStatus.PENDING, 0, Times.now(), null);
        mailService.runOnce();
        assertThat(reload().getStatus()).isEqualTo(MailStatus.SUCCEEDED);
        assertThat(reload().getAttempts()).isEqualTo(1);
        // 한 번 더 돌아도 다시 나가지 않는다
        mailService.runOnce();
        assertThat(reload().getAttempts()).isEqualTo(1);
        repository.deleteById(id);

        row(MailStatus.RETRY, 1, Times.now().minusMinutes(10), Times.now().minusMinutes(1));
        mailService.runOnce();
        assertThat(reload().getStatus()).isEqualTo(MailStatus.SUCCEEDED);
        assertThat(reload().getAttempts()).isEqualTo(2);
        repository.deleteById(id);

        // "보내는 중"으로 오래 멈춘 것(잡은 서버가 죽은 경우)은 다시 잡는다
        row(MailStatus.SENDING, 1, Times.now().minusSeconds(props.getStuckSeconds() + 5), null);
        mailService.runOnce();
        assertThat(reload().getStatus()).isEqualTo(MailStatus.SUCCEEDED);
        assertThat(reload().getAttempts()).isEqualTo(2);
    }
}
