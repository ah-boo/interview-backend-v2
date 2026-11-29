package com.interview.mail;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;

import com.interview.common.Times;
import com.interview.support.ApiTestSupport;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;

/**
 * 멈춘 메일을 되살릴 때의 시도 횟수와, 로그에 남기는 내용(2026-11-29 검토).
 * - "보내는 중"으로 멈춘 메일이 이미 최대 횟수만큼 시도한 것이면 한 번 더 보내지 않고 FAILED 로 둔다.
 * - 보내지 않고 기록만 하는 구현(LogMailSender)은 제목(지원자 이름이 들어 있다)을 로그에 찍지 않는다.
 */
class MailExhaustedTest extends ApiTestSupport {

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

    private void stuckRow(int attempts) {
        LocalDateTime longAgo = Times.now().minusSeconds(props.getStuckSeconds() + 5);
        MailDelivery d = new MailDelivery();
        // 실제 면접과 겹치지 않는 번호(면접 × 사번은 유일해야 한다)
        d.setInterviewId(Long.valueOf(991000000L + System.nanoTime() % 1000000L));
        d.setEmployeeNo("T-EXHAUST");
        d.setRecipientId("t-exhaust");
        d.setRecipientName("테스트");
        d.setSubject("테스트 메일");
        d.setBody("본문");
        d.setStatus(MailStatus.SENDING);
        d.setAttempts(attempts);
        d.setCreatedAt(longAgo);
        d.setUpdatedAt(longAgo);
        id = repository.save(d).getId();
    }

    private MailDelivery reload() {
        return repository.findById(id).get();
    }

    @Test
    void stuckMailThatUsedAllAttemptsIsNotSentAgain() {
        props.setMode("log");
        stuckRow(props.getMaxAttempts());

        mailService.runOnce();

        assertThat(reload().getStatus()).isEqualTo(MailStatus.FAILED);
        assertThat(reload().getAttempts()).isEqualTo(props.getMaxAttempts());
        assertThat(reload().getSentAt()).isNull();
        assertThat(reload().getErrorMessage()).contains("시도 횟수");

        // 실패로 둔 뒤에 한 번 더 돌아도 그대로다
        mailService.runOnce();
        assertThat(reload().getStatus()).isEqualTo(MailStatus.FAILED);
        assertThat(reload().getAttempts()).isEqualTo(props.getMaxAttempts());
    }

    @Test
    void stuckMailWithAttemptsLeftIsSentOnceMore() {
        props.setMode("log");
        stuckRow(props.getMaxAttempts() - 1);

        mailService.runOnce();

        assertThat(reload().getStatus()).isEqualTo(MailStatus.SUCCEEDED);
        assertThat(reload().getAttempts()).isEqualTo(props.getMaxAttempts());
    }

    @Test
    void logSenderDoesNotWriteTheSubject() {
        Logger logger = (Logger) LoggerFactory.getLogger(LogMailSender.class);
        ListAppender<ILoggingEvent> appender = new ListAppender<ILoggingEvent>();
        appender.start();
        logger.addAppender(appender);
        try {
            new LogMailSender().send(new MailMessage("T-EXHAUST", "t-exhaust", "테스트", "[DSInterview] 가나다 지원자 면접 AI 리포트", "본문"));
        } finally {
            logger.detachAppender(appender);
        }
        assertThat(appender.list).hasSize(1);
        String line = appender.list.get(0).getFormattedMessage();
        assertThat(line).contains("T-EXHAUST");
        assertThat(line).doesNotContain("가나다");
    }
}
