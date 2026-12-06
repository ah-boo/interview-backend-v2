package com.interview.mail;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import lombok.Getter;
import lombok.Setter;

/** app.mail.*: 메일 발송(지금은 경력 면접의 AI 리포트를 면접위원에게 보내는 데만 쓴다). */
@Component
@ConfigurationProperties(prefix = "app.mail")
@Getter
@Setter
public class MailProperties {

    public static final String OFF = "off";

    /**
     * 메일을 보내는 곳(MailSender 구현의 mode()).
     * off = 보내지 않는다(기본. 발송 기록도 만들지 않는다), log = 보내지 않고 로그에만 남긴다(local 확인용),
     * knox = 사내 메일(KnoxMailSender. 사내에서 채운다).
     */
    private String mode = OFF;

    /** 한 통을 보내는 시도의 최대 횟수. 다 실패하면 FAILED 로 남는다. */
    private int maxAttempts = 3;

    /** 실패한 뒤 다시 보내기까지 기다리는 시간(초). */
    private int retryDelaySeconds = 300;

    /** 보낼 메일을 찾아 보내는 주기적인 작업을 켠다. 테스트에서는 끄고 직접 부른다. */
    private boolean pollEnabled = true;

    /** "보내는 중"으로 이 시간(초)보다 오래 남은 메일은 서버가 중간에 멈춘 것으로 보고 다시 보낸다. */
    private int stuckSeconds = 1800;

    public boolean isEnabled() {
        return mode != null && !mode.trim().isEmpty() && !OFF.equalsIgnoreCase(mode.trim());
    }
}
