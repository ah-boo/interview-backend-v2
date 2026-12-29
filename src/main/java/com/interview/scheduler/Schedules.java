package com.interview.scheduler;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.interview.briefing.BriefingNightBatch;
import com.interview.briefing.GenRequestDispatcher;
import com.interview.experienced.attachment.service.ExpExtractRecovery;
import com.interview.experienced.generation.service.ExpGenerationRunner;
import com.interview.experienced.report.service.ExpMailWork;
import com.interview.experienced.report.service.ExpReportWork;
import com.interview.experienced.sync.service.ExpAutoSync;
import com.interview.newgrad.generation.service.NewGradGenerationRunner;
import com.interview.newgrad.season.service.NewGradSeasonCloser;
import com.interview.user.service.PermissionInitializer;

import lombok.RequiredArgsConstructor;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;

/**
 * 주기 작업의 목록(2026-12-22). 서버가 스스로 도는 일은 모두 여기에 "언제 도는지"를 적는다(사내 기본 레포가 스케줄러를 한 폴더에 모아 둔 것과 같은 자리).
 *
 * 하는 일은 기능 쪽에 있다. 여기서는 때가 되면 그 메서드를 부르기만 한다. 켜고 끄는 설정과 오류 처리도 그 메서드 안에 있다.
 * {@code @Scheduled} 는 이 패키지에만 둔다(SchedulesTest 가 본다). 새 주기 작업은 여기에 한 줄을 더한다.
 *
 * - 스레드: 스케줄러 스레드 설정이 없어 Spring Boot 기본값(1개)이다. 그래서 여기의 작업은 차례로 돈다.
 * - 잠금: 서버가 여러 대여도 한 대만 돌아야 하는 작업에 {@code @SchedulerLock} 을 붙인다(common.JobConfig. 잠겨 있으면 그 차례를 건너뛴다).
 *   지금은 하루 한 번 도는 둘과 신입 저녁 자동 생성이고, 나머지는 서버마다 돈다(한 줄을 한 서버만 가져가게 이미 막혀 있거나, 겹쳐도 결과가 같다).
 */
@Component
@RequiredArgsConstructor
public class Schedules {

    private final BriefingNightBatch nightBatch;
    private final NewGradGenerationRunner newGradGeneration;
    private final NewGradSeasonCloser newGradSeasonCloser;
    private final ExpAutoSync expAutoSync;
    private final ExpGenerationRunner expGeneration;
    private final ExpReportWork expReport;
    private final ExpMailWork expMail;
    private final ExpExtractRecovery expExtractRecovery;
    private final PermissionInitializer permissions;
    private final GenRequestDispatcher generationRequests;

    // ---- 신입 ----

    /** 신입 저녁 자동 생성의 잠금 이름(서버가 여러 대여도 살펴서 줄을 세우는 것은 한 번에 한 대만 한다). */
    public static final String NEWGRAD_SUBMIT_LOCK = "newgrad-submit";

    /**
     * 신입 저녁 자동 생성: 시간대(21:00 ~ 06:00) 안이고 기다리는 줄이 없으면 만들 지원자를 살펴 요청 줄에 세운다. 15초마다(app.new-grad.regen-plan.poll-millis).
     * 2026-12-29: 예약한 "모두 다시 만들기"와 "사전 리포트가 없는 지원자 모두 만들기"는 누를 때 요청 줄에 서므로 여기서 보지 않는다
     * (앞에는 셋을 여기서 차례로 접수했다. 무엇이 먼저 도는지는 이제 요청 줄의 급한 정도가 정한다: 사람이 누른 것이 먼저다).
     *
     * - 잠금이 있는 까닭: "기다리는 줄이 있는지 보고, 없으면 줄을 세운다". 보는 것과 세우는 것이 따로라, 서버 두 대가 같은 순간에 보면
     *   같은 지원자의 줄을 둘 세운다(유니크가 없어 DB 가 막지 못한다). 끝나면 바로 푼다. 도는 중에 서버가 죽으면 5분 뒤에 풀린다.
     */
    @Scheduled(initialDelayString = "${app.new-grad.regen-plan.poll-millis:15000}", fixedDelayString = "${app.new-grad.regen-plan.poll-millis:15000}")
    @SchedulerLock(name = NEWGRAD_SUBMIT_LOCK, lockAtMostFor = "5m")
    public void newGradSubmit() {
        nightBatch.poll();
    }

    /** 신입 사전 리포트 · 질문 만들기의 다시 시도와 멈춘 줄 정리. 30초마다. */
    @Scheduled(initialDelayString = "${app.new-grad.generation.poll-millis:30000}", fixedDelayString = "${app.new-grad.generation.poll-millis:30000}")
    public void newGradGeneration() {
        newGradGeneration.poll();
    }

    /**
     * 채용 시즌 자동 마감 · 삭제. 매일 00:10(업무 시간대).
     * 서버가 여러 대여도 한 대만 돈다. 돈 뒤 5분은 잠금을 잡고 있고(서버끼리 시계가 조금 달라 잇달아 두 번 도는 것을 막는다), 도는 중에 서버가 죽으면 30분 뒤에 풀린다.
     */
    @Scheduled(cron = "${app.new-grad.auto-close-cron:0 10 0 * * *}", zone = "${app.time-zone:Asia/Seoul}")
    @SchedulerLock(name = NewGradSeasonCloser.LOCK, lockAtMostFor = "30m", lockAtLeastFor = "5m")
    public void newGradSeasonClose() {
        newGradSeasonCloser.run();
    }

    // ---- 경력 ----

    /**
     * 경력 지원자 정보 가져오기. 매일 19:30(업무 시간대).
     * 서버가 여러 대여도 한 대만 돈다. 돈 뒤 5분은 잠금을 잡고 있고(서버끼리 시계가 조금 달라 잇달아 두 번 도는 것을 막는다), 도는 중에 서버가 죽으면 30분 뒤에 풀린다
     * (가져오는 중인 기록을 멈춘 것으로 보는 30분과 같다. 더 길면 죽은 서버를 다시 켰을 때 놓친 가져오기를 채우지 못한다).
     */
    @Scheduled(cron = "${app.experienced.auto-sync-cron:0 30 19 * * *}", zone = "${app.time-zone:Asia/Seoul}")
    @SchedulerLock(name = ExpAutoSync.LOCK, lockAtMostFor = "30m", lockAtLeastFor = "5m")
    public void expAutoSync() {
        expAutoSync.run();
    }

    /** 경력 사전 리포트 · 질문 만들기의 다시 시도와 멈춘 줄 정리. 30초마다. */
    @Scheduled(initialDelayString = "${app.experienced.generation.poll-millis:30000}", fixedDelayString = "${app.experienced.generation.poll-millis:30000}")
    public void expGeneration() {
        expGeneration.poll();
    }

    /** 경력 면접 뒤 AI 리포트: 멈춘 줄을 정리하고 가져갈 수 있는 줄을 가져간다. 30초마다. */
    @Scheduled(initialDelayString = "${app.experienced.report.poll-millis:30000}", fixedDelayString = "${app.experienced.report.poll-millis:30000}")
    public void expReport() {
        expReport.poll();
    }

    /** 경력 AI 리포트 메일 보내기. 30초마다. */
    @Scheduled(initialDelayString = "${app.mail.poll-millis:30000}", fixedDelayString = "${app.mail.poll-millis:30000}")
    public void expMail() {
        expMail.poll();
    }

    /** 오래 남은(멈춘) 경력 첨부파일 받기 · 추출 치우기. 5분마다. */
    @Scheduled(initialDelayString = "${app.experienced.extract-stuck-check-millis:300000}", fixedDelayString = "${app.experienced.extract-stuck-check-millis:300000}")
    public void expExtractRecovery() {
        expExtractRecovery.sweep();
    }

    // ---- 사전 리포트 · 질문 만들기의 요청 줄(신입 · 경력 공통. 2026-12-29) ----

    /**
     * 요청 줄(ITV_GEN_REQ)을 본다: 멈춘 줄을 끝내고 때가 된 줄을 돌린다. 15초마다.
     * 줄이 들어올 때도 바로 깨우므로, 이것은 시작할 때가 정해진 줄과 놓친 줄을 위한 것이다.
     * 여기에 잠금이 없는 까닭: 서버마다 제가 돌리는 줄의 시각을 새로 적어야 한다(살아 있다는 표시). 서버를 통틀어 한 번에 하나만 도는 것은
     * 줄을 가져갈 때 잡는 잠금(GenRequestDispatcher.CLAIM_LOCK)이 지킨다.
     */
    @Scheduled(initialDelayString = "${app.jobs.request-poll-millis:15000}", fixedDelayString = "${app.jobs.request-poll-millis:15000}")
    public void generationRequests() {
        generationRequests.poll();
    }

    // ---- 권한 ----

    /** 끝난 권한 줄 지우기. 10분마다. */
    @Scheduled(initialDelayString = "${app.permission.expire-poll-millis:600000}", fixedDelayString = "${app.permission.expire-poll-millis:600000}")
    public void expirePermissions() {
        permissions.expire();
    }
}
