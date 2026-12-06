package com.interview.experienced;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/**
 * 추출 중으로 오래 남은 첨부파일을 실패로 돌리고, 받기 전으로 오래 남은 첨부파일은 다시 받는다(받기 · 추출은 메모리의 스레드에서 돌아, 그 서버가 멈추면 사라진다).
 * 실패로 돌린 것은 화면에서 "다시 추출"로 다시 돌릴 수 있다. 서버를 띄울 때 한 번(견본 가져오기 ExperiencedSeed, 순서 120 보다 먼저), 그 뒤로는 주기적으로 돈다.
 * 서버가 두 대라 어느 서버의 추출인지 알 수 없으므로(기록에 서버 이름이 없다) "시작한 지 오래된 것"만 돌린다
 * (app.experienced.extract-stuck-minutes). 주기적으로도 도는 까닭: 뜰 때만 치우면 방금 멈춘 서버의 것은 아직 오래되지 않아 남고,
 * 멈춘 서버가 다시 뜨지 않으면 치울 곳이 없다(2026-11-29 검토).
 */
@Component
@EnableScheduling
@Order(105)
@RequiredArgsConstructor
public class ExpExtractRecovery implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(ExpExtractRecovery.class);

    private final ExpAttachments attachments;

    @Override
    public void run(ApplicationArguments args) {
        sweep();
    }

    /** 주기적으로(기본 5분) 오래 남은 받기 · 추출을 치운다. */
    @Scheduled(initialDelayString = "${app.experienced.extract-stuck-check-millis:300000}", fixedDelayString = "${app.experienced.extract-stuck-check-millis:300000}")
    public void sweep() {
        try {
            int count = attachments.failInterrupted();
            if (count > 0) {
                log.warn("추출 중으로 오래 남은 첨부파일 추출 {}건을 실패로 돌렸습니다.", Integer.valueOf(count));
            }
        } catch (RuntimeException e) {
            log.error("오래 남은 첨부파일 추출을 치우지 못했습니다.", e);
        }
    }
}
