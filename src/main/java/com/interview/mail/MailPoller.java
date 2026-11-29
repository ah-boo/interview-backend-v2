package com.interview.mail;

import java.util.List;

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
    /** 접수가 빠진 메일을 다시 접수하는 곳들(mail 은 그 기능을 직접 알지 않는다). */
    private final List<MailRequestRecovery> recoveries;

    @Scheduled(initialDelayString = "${app.mail.poll-millis:30000}", fixedDelayString = "${app.mail.poll-millis:30000}")
    public void poll() {
        // 접수가 한 번 실패한 메일을 여기서 다시 접수한다(전에는 다시 시도하는 곳이 없었다. 2026-11-29 검토). 메일이 꺼져 있으면 하지 않는다
        if (mailService.isEnabled()) {
            for (MailRequestRecovery recovery : recoveries) {
                try {
                    recovery.requestMissing();
                } catch (Exception e) {
                    log.error("빠진 메일을 다시 접수하지 못했습니다.", e);
                }
            }
        }
        try {
            mailService.runOnce();
        } catch (Exception e) {
            log.error("메일 발송 작업이 실패했습니다.", e);
        }
    }
}
