package com.interview.scheduler;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.interview.briefing.BriefingNightBatch;
import com.interview.experienced.attachment.service.ExpExtractRecovery;
import com.interview.experienced.generation.service.ExpGenerationRunner;
import com.interview.experienced.report.service.ExpMailWork;
import com.interview.experienced.report.service.ExpReportWork;
import com.interview.experienced.sync.service.ExpAutoSync;
import com.interview.newgrad.generation.service.NewGradBriefFill;
import com.interview.newgrad.generation.service.NewGradGenerationRunner;
import com.interview.newgrad.generation.service.NewGradRegenPlanRunner;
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
 *   신입 접수 셋(예약 · 사전 리포트가 없는 지원자 · 저녁 자동 생성)은 한 메서드에서 차례로 부른다(newGradSubmit).
 * - 잠금: 서버가 여러 대여도 한 대만 돌아야 하는 작업에 {@code @SchedulerLock} 을 붙인다(common.JobConfig. 잠겨 있으면 그 차례를 건너뛴다).
 *   지금은 하루 한 번 도는 둘과 신입 접수 셋이고, 나머지는 서버마다 돈다(한 줄을 한 서버만 가져가게 이미 막혀 있거나, 겹쳐도 결과가 같다).
 */
@Component
@RequiredArgsConstructor
public class Schedules {

    private final BriefingNightBatch nightBatch;
    private final NewGradRegenPlanRunner newGradRegenPlan;
    private final NewGradBriefFill newGradBriefFill;
    private final NewGradGenerationRunner newGradGeneration;
    private final NewGradSeasonCloser newGradSeasonCloser;
    private final ExpAutoSync expAutoSync;
    private final ExpGenerationRunner expGeneration;
    private final ExpReportWork expReport;
    private final ExpMailWork expMail;
    private final ExpExtractRecovery expExtractRecovery;
    private final PermissionInitializer permissions;

    // ---- 신입 ----

    /** 신입 접수의 잠금 이름(서버가 여러 대여도 세고 접수하는 것은 한 번에 한 대만 한다). */
    public static final String NEWGRAD_SUBMIT_LOCK = "newgrad-submit";

    /**
     * 신입 접수 셋을 정해진 순서로 본다. 15초마다(app.new-grad.regen-plan.poll-millis).
     * 사람이 누른 것이 먼저다: ① 예약한 "모두 다시 만들기" ② 사전 리포트가 없는 지원자(단추를 누른 것이 있을 때만) ③ 저녁 자동 생성(21:00 ~ 06:00).
     *
     * - 한 메서드인 까닭: 셋이 "동시에 만드는 수"(app.briefing.night.parallel) 한 자리를 같이 쓴다. 따로 돌리면 먼저 도는 쪽이 자리를 매번 가져가는데,
     *   어느 쪽이 먼저인지가 서버를 켤 때마다 달라졌다(2026-12-22 확인). 여기서 순서를 정한다.
     * - 잠금이 있는 까닭: 셋은 "만드는 중인 수를 세고, 모자라면 새 묶음을 접수"한다. 세는 것과 접수가 따로라, 서버 두 대가 같은 순간에 세면
     *   둘 다 접수해 동시 수를 넘기고 같은 지원자의 질문을 두 번 만든다(유니크가 없어 DB 가 막지 못한다).
     *   끝나면 바로 푼다(한 건이 끝나면 다음 차례가 바로 돌아야 한다). 도는 중에 서버가 죽으면 5분 뒤에 풀린다.
     * - 하나가 실패해도 나머지는 돈다(각자 오류를 잡고 로그에 남긴다).
     */
    @Scheduled(initialDelayString = "${app.new-grad.regen-plan.poll-millis:15000}", fixedDelayString = "${app.new-grad.regen-plan.poll-millis:15000}")
    @SchedulerLock(name = NEWGRAD_SUBMIT_LOCK, lockAtMostFor = "5m")
    public void newGradSubmit() {
        newGradRegenPlan.poll();
        newGradBriefFill.poll();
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

    // ---- 권한 ----

    /** 끝난 권한 줄 지우기. 10분마다. */
    @Scheduled(initialDelayString = "${app.permission.expire-poll-millis:600000}", fixedDelayString = "${app.permission.expire-poll-millis:600000}")
    public void expirePermissions() {
        permissions.expire();
    }
}
