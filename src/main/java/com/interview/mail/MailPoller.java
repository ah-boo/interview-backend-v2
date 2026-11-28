package com.interview.mail;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

import lombok.RequiredArgsConstructor;

/** 보낼 메일을 주기적으로 찾아 보낸다(app.mail.poll-millis 마다. 기본 30초). app.mail.poll-enabled=false 면 돌지 않는다. */
@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "app.mail.poll-enabled", havingValue = "true", matchIfMissing = true)
@RequiredArgsConstructor
public class MailPoller {

    private static final Logger log = LoggerFactory.getLogger(MailPoller.class);

    private final MailService mailService;

    @Scheduled(initialDelayString = "${app.mail.poll-millis:30000}", fixedDelayString = "${app.mail.poll-millis:30000}")
    public void poll() {
        try {
            mailService.runOnce();
        } catch (Exception e) {
            log.error("메일 발송 작업이 실패했습니다.", e);
        }
    }
}
