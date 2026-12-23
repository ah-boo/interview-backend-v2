package com.interview.newgrad.season.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import com.interview.newgrad.common.service.NewGradProperties;

import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;

import lombok.RequiredArgsConstructor;

/**
 * 채용 시즌의 상태를 면접 날짜로 맞추고(면접 시작일에 면접 진행, 종료일 다음 날 마감. {@link NewGradSeasonService#autoClose}),
 * 면접 종료일 + 30일이 지난 마감 시즌을 지운다({@link NewGradSeasonService#autoDelete}. 2026-12-15).
 * 하루에 한 번 돈다(2026-12-15 사용자 결정 "밤 12시 10분쯤": 업무 시간대 00:10. app.new-grad.auto-close-cron). 그 시각에 서버가 꺼져 있었으면
 * 놓친 것을 채우도록 서버가 뜬 직후에도 한 번 돈다. app.new-grad.auto-close=false 면 돌지 않는다.
 */
@Component
@RequiredArgsConstructor
public class NewGradSeasonCloser {

    private static final Logger log = LoggerFactory.getLogger(NewGradSeasonCloser.class);

    private final NewGradSeasonService seasonService;
    private final NewGradProperties props;

    /** 잠금 이름. 서버가 여러 대여도 한 대만 마감한다(잠금 표 SHEDLOCK. JobConfig). */
    public static final String LOCK = "newgrad-season-close";

    /** 정해진 때의 마감 · 삭제. 도는 때와 잠금은 scheduler.Schedules 에 적혀 있다. */
    public void run() {
        if (!props.isAutoClose()) {
            return;
        }
        try {
            int closed = seasonService.autoClose();
            if (closed > 0) {
                log.info("채용 시즌 {}개의 상태를 면접 날짜에 맞춰 바꿨습니다.", closed);
            }
            int deleted = seasonService.autoDelete();
            if (deleted > 0) {
                log.info("면접 종료일 + 30일이 지난 채용 시즌 {}개를 지웠습니다.", deleted);
            }
        } catch (RuntimeException e) {
            log.warn("채용 시즌 자동 마감 · 삭제에 실패했습니다. 다음 차례에 다시 봅니다.", e);
        }
    }

    /**
     * 서버가 뜬 직후 한 번: 꺼져 있던 동안 지난 00:10 에 할 일을 채운다.
     * 같은 잠금을 쓰되 끝나면 바로 푼다(잡고 있으면 00:10 바로 앞에 서버를 켰을 때 그 차례가 건너뛰어진다).
     * 두 대를 함께 켜도 동시에는 돌지 않는다(겹치면 한 대만 돌고, 겹치지 않으면 차례로 한 번씩 돈다. 결과는 같다).
     */
    @EventListener(ApplicationReadyEvent.class)
    @SchedulerLock(name = LOCK, lockAtMostFor = "30m")
    public void runOnStart() {
        run();
    }
}
