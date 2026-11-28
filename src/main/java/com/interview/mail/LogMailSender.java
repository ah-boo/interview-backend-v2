package com.interview.mail;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** app.mail.mode=log: 보내지 않고 로그에만 남긴다. local 에서 메일 흐름(대기 → 발송됨)을 확인할 때 쓴다. 본문은 남기지 않는다. */
@Component
public class LogMailSender implements MailSender {

    private static final Logger log = LoggerFactory.getLogger(LogMailSender.class);

    @Override
    public String mode() {
        return "log";
    }

    @Override
    public void send(MailMessage message) {
        log.info("[메일 · 보내지 않고 기록만] 받는 사람 사번={} 제목={} 본문 {}자", message.getEmployeeNo(), message.getSubject(),
                message.getBody() == null ? 0 : message.getBody().length());
    }
}
