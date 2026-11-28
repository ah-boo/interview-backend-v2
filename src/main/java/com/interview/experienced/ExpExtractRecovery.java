package com.interview.experienced;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/**
 * 서버를 띄울 때, 앞서 추출 중으로 남은 첨부파일을 실패로 돌린다(추출은 메모리의 스레드에서 돌아 다시 시작하면 사라진다).
 * 화면에서 "다시 추출"로 다시 돌릴 수 있다. 견본 가져오기(ExperiencedSeed, 순서 120)보다 먼저 돈다.
 */
@Component
@Order(105)
@RequiredArgsConstructor
public class ExpExtractRecovery implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(ExpExtractRecovery.class);

    private final ExpAttachments attachments;

    @Override
    public void run(ApplicationArguments args) {
        int count = attachments.failInterrupted();
        if (count > 0) {
            log.warn("서버가 다시 시작되어 중단된 첨부파일 추출 {}건을 실패로 돌렸습니다.", Integer.valueOf(count));
        }
    }
}
