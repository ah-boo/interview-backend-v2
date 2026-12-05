package com.interview.newgrad;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/**
 * 채용 시즌의 자동 마감을 돌린다: 마감일(마지막 면접일 + 3일)이 지난 진행 중인 시즌을 마감으로 바꾼다({@link NewGradSeasonService#autoClose}).
 * 날짜가 바뀌는 때를 놓치지 않게 자주 본다(기본 10분. 서버가 뜬 직후에도 한 번). app.new-grad.auto-close=false 면 돌지 않는다.
 */
@Component
@RequiredArgsConstructor
class NewGradSeasonCloser {

    private static final Logger log = LoggerFactory.getLogger(NewGradSeasonCloser.class);

    private final NewGradSeasonService seasonService;
    private final NewGradProperties props;

    @Scheduled(initialDelayString = "${app.new-grad.auto-close-poll-millis:600000}", fixedDelayString = "${app.new-grad.auto-close-poll-millis:600000}")
    public void run() {
        if (!props.isAutoClose()) {
            return;
        }
        try {
            int closed = seasonService.autoClose();
            if (closed > 0) {
                log.info("마감일이 지난 채용 시즌 {}개를 마감했습니다.", closed);
            }
        } catch (RuntimeException e) {
            log.warn("채용 시즌 자동 마감에 실패했습니다. 다음 차례에 다시 봅니다.", e);
        }
    }
}
