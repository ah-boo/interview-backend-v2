package com.interview.experienced.sync.service;

import java.time.LocalDateTime;
import java.time.ZonedDateTime;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.support.CronExpression;
import org.springframework.stereotype.Component;

import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;

import com.interview.agentconfig.entity.AuditedRow;
import com.interview.common.ApiException;
import com.interview.common.Times;
import com.interview.experienced.common.service.ExperiencedProperties;
import com.interview.experienced.sync.entity.ExpImport;
import com.interview.experienced.sync.repository.ExpImportRepository;

import lombok.RequiredArgsConstructor;

/**
 * 경력 지원자 정보를 정해진 때에 스스로 가져온다(2026-12-17 사용자 결정: 매일 저녁 7시 30분. 업무 시간대 기준. app.experienced.auto-sync-cron).
 * 그 시각에 관리자가 "지원자 정보 가져오기"를 누른 것과 같다({@link ExperiencedSyncService#sync}): 지원자 정보 받기(없는 지원자는 새로, 수정된 지원자는
 * 바꿔 받고 첨부파일 받기 · 추출과 사전 리포트 · 질문 만들기가 이어진다)와 면접 일정 받기가 차례로 돈다(따로 성공 · 실패한다). 누른 사람은 시스템으로 남는다.
 * - 이미 가져오는 중이면(관리자가 눌렀다) 건너뛴다. 서버가 여러 대여도 잠금(`exp-auto-sync`)으로 한 대만 돈다(2026-12-22. 도는 때와 잠금은 scheduler.Schedules).
 * - 실패하면 불러오기 기록에 실패로 남고(화면에 보인다) 다음 날 다시 돈다. 그날은 화면의 단추로 다시 가져온다.
 * - 그 시각에 서버가 꺼져 있었으면 서버가 뜬 직후에 채워서 한 번 돈다(2026-12-17 사용자 결정): 가장 최근의 정해진 때(오늘 19:30 이 지났으면 오늘,
 *   아니면 어제 19:30) 뒤로 시작한 불러오기가 없거나 실패뿐이면 놓친 것으로 본다. 단추로 가져온 것도 그 뒤의 것이면 채운 것으로 친다.
 * app.experienced.auto-sync=false 면 돌지 않는다.
 */
@Component
@RequiredArgsConstructor
public class ExpAutoSync {

    private static final Logger log = LoggerFactory.getLogger(ExpAutoSync.class);

    private final ExperiencedSyncService syncService;
    private final ExperiencedProperties props;
    private final ExpImportRepository importRepository;
    private final ExpImports imports;

    /** 잠금 이름. 서버가 여러 대여도 한 대만 가져온다(잠금 표 SHEDLOCK. JobConfig). */
    public static final String LOCK = "exp-auto-sync";

    /** 정해진 때의 가져오기. 도는 때와 잠금은 scheduler.Schedules 에 적혀 있다. */
    public void run() {
        if (!props.isAutoSync()) {
            return;
        }
        runOnce();
    }

    /**
     * 서버가 뜬 직후 한 번: 꺼져 있던 동안 놓친 차례가 있으면 채운다(견본을 넣는 ExperiencedSeed 보다 뒤에 돈다).
     * 같은 잠금을 쓰되 끝나면 바로 푼다(잡고 있으면 정해진 때 바로 앞에 서버를 켰을 때 그 차례가 건너뛰어진다).
     */
    @EventListener(ApplicationReadyEvent.class)
    @SchedulerLock(name = LOCK, lockAtMostFor = "30m")
    public void runOnStart() {
        if (!props.isAutoSync()) {
            return;
        }
        try {
            if (missed(Times.now())) {
                log.info("서버가 꺼져 있던 동안 놓친 경력 지원자 정보 가져오기를 채웁니다.");
                runOnce();
            }
        } catch (RuntimeException e) {
            log.warn("놓친 경력 지원자 정보 가져오기가 있는지 보지 못했습니다.", e);
        }
    }

    /** 가장 최근의 정해진 때 뒤로 시작한 불러오기가 없거나 실패뿐인가. */
    public boolean missed(LocalDateTime now) {
        LocalDateTime due = lastDue(props.getAutoSyncCron(), now);
        if (due == null) {
            return false;
        }
        // 지원자 정보 · 면접 일정 받기 가운데 하나라도 놓쳤으면(없거나, 그때보다 앞이거나, 실패했다) 채운다(둘 다 다시 돈다)
        for (String kind : new String[] { ExpImport.KIND_APPLICANT, ExpImport.KIND_SCHEDULE }) {
            ExpImport latest = importRepository.findFirstByKindAndDeletedFalseOrderByCreatedAtDescIdDesc(kind).orElse(null);
            // 불러오던 서버가 멈춰 "불러오는 중"으로 남은 것도 놓친 것이다(2026-12-23)
            if (latest == null || latest.getCreatedAt().isBefore(due) || ExpImport.FAILED.equals(latest.getStatus())
                    || (ExpImport.RUNNING.equals(latest.getStatus()) && !imports.isRunning(latest, now))) {
                return true;
            }
        }
        return false;
    }

    /** now 보다 늦지 않은 가장 최근의 정해진 때(업무 시간대). 여드레 안에 없으면(끈 cron 등) null. */
    public static LocalDateTime lastDue(String cron, LocalDateTime now) {
        if (cron == null || !CronExpression.isValidExpression(cron)) {
            return null;
        }
        CronExpression expression = CronExpression.parse(cron);
        ZonedDateTime end = now.atZone(Times.zone());
        ZonedDateTime at = expression.next(end.minusDays(8));
        LocalDateTime last = null;
        while (at != null && !at.isAfter(end)) {
            last = at.toLocalDateTime();
            at = expression.next(at);
        }
        return last;
    }

    /** 한 번 가져온다. 가져왔으면 true, 이미 가져오는 중이라 건너뛰었거나 실패했으면 false(테스트가 직접 부른다). */
    public boolean runOnce() {
        try {
            syncService.sync(AuditedRow.SYSTEM, "시스템");
            log.info("경력 지원자 정보를 정해진 때에 가져왔습니다.");
            return true;
        } catch (ApiException e) {
            if ("IMPORT_RUNNING".equals(e.getCode())) {
                log.info("이미 가져오는 중이라 정해진 때의 가져오기를 건너뜁니다.");
            } else {
                log.warn("정해진 때의 경력 지원자 정보 가져오기에 실패했습니다: {}", e.getMessage());
            }
            return false;
        } catch (RuntimeException e) {
            log.warn("정해진 때의 경력 지원자 정보 가져오기에 실패했습니다.", e);
            return false;
        }
    }
}
