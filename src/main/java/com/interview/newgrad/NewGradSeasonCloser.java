package com.interview.newgrad;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/**
 * 채용 시즌의 자동 마감 · 자동 삭제를 돌린다: 마감일(마지막 면접일)이 지난 진행 중인 시즌을 마감으로 바꾸고({@link NewGradSeasonService#autoClose}),
 * 마감일 + 30일이 지난 마감 시즌을 지운다({@link NewGradSeasonService#autoDelete}. 2026-12-15).
 * 하루에 한 번 돈다(2026-12-15 사용자 결정 "밤 12시 10분쯤": 업무 시간대 00:10. app.new-grad.auto-close-cron). 그 시각에 서버가 꺼져 있었으면
 * 놓친 것을 채우도록 서버가 뜬 직후에도 한 번 돈다. app.new-grad.auto-close=false 면 돌지 않는다.
 */
@Component
@RequiredArgsConstructor
class NewGradSeasonCloser {

    private static final Logger log = LoggerFactory.getLogger(NewGradSeasonCloser.class);

    private final NewGradSeasonService seasonService;
    private final NewGradProperties props;

    @Scheduled(cron = "${app.new-grad.auto-close-cron:0 10 0 * * *}", zone = "${app.time-zone:Asia/Seoul}")
    public void run() {
        if (!props.isAutoClose()) {
            return;
        }
        try {
            int closed = seasonService.autoClose();
            if (closed > 0) {
                log.info("마감일이 지난 채용 시즌 {}개를 마감했습니다.", closed);
            }
            int deleted = seasonService.autoDelete();
            if (deleted > 0) {
                log.info("마감일 + 30일이 지난 채용 시즌 {}개를 지웠습니다.", deleted);
            }
        } catch (RuntimeException e) {
            log.warn("채용 시즌 자동 마감 · 삭제에 실패했습니다. 다음 차례에 다시 봅니다.", e);
        }
    }

    /** 서버가 뜬 직후 한 번: 꺼져 있던 동안 지난 00:10 에 할 일을 채운다. */
    @EventListener(ApplicationReadyEvent.class)
    public void runOnStart() {
        run();
    }
}
