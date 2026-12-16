package com.interview.newgrad;

import java.time.Duration;
import java.time.LocalDateTime;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.interview.common.Times;

/**
 * "확인이 필요한 지원자 모두 다시 만들기"를 차례로 돌린다(2026-11-29 사용자 지시). 지금 바로 누른 것은 누른 때부터, 시각을 정한 것은 그 시각부터다.
 *
 * <ul>
 * <li>예약은 채용 시즌마다 하나다(`new_grad_recruitment` 의 예약 칸 셋).</li>
 * <li>한꺼번에 접수하지 않는다: 만드는 중인 신입 질문 묶음이 동시 수(app.briefing.night.parallel. 저녁 자동 생성과 같은 값)보다
 * 적을 때만 모자란 만큼, 면접일이 가까운 것부터 접수한다. 사내 LLM 은 키마다 호출 제한이 있기 때문이다.</li>
 * <li>한 예약에서 같은 것은 한 번만 접수한다(실패해도 다시 하지 않는다. 남은 것은 화면에 "확인 필요"로 보인다).</li>
 * <li>더 접수할 것이 없으면 예약을 지운다. 끝나는 시각은 따로 없다(다 접수할 때까지 돈다).</li>
 * <li>방금 끝난 작업이 실패였으면 잠깐 쉰다(저녁 자동 생성과 같은 값).</li>
 * </ul>
 */
@Component
public class NewGradRegenPlanRunner {

    private static final Logger log = LoggerFactory.getLogger(NewGradRegenPlanRunner.class);

    private final NewGradApplicantService applicantService;
    private final NewGradGeneration generation;
    private final boolean enabled;
    private final int parallel;
    private final int failurePauseMinutes;

    public NewGradRegenPlanRunner(NewGradApplicantService applicantService, NewGradGeneration generation,
            @Value("${app.new-grad.regen-plan.enabled:true}") boolean enabled, @Value("${app.briefing.night.parallel:1}") int parallel,
            @Value("${app.briefing.night.failure-pause-minutes:10}") int failurePauseMinutes) {
        this.applicantService = applicantService;
        this.generation = generation;
        this.enabled = enabled;
        this.parallel = Math.max(1, parallel);
        this.failurePauseMinutes = failurePauseMinutes;
    }

    @Scheduled(initialDelayString = "${app.new-grad.regen-plan.poll-millis:15000}", fixedDelayString = "${app.new-grad.regen-plan.poll-millis:15000}")
    public void poll() {
        if (!enabled) {
            return;
        }
        try {
            runOnce(Times.now());
        } catch (Exception e) {
            log.error("예약한 질문 다시 만들기가 실패했습니다.", e);
        }
    }

    /** 한 번 본다. 돌려주는 값은 접수한 건수. now 는 업무 시간대의 지금이다(테스트가 시각을 넣어 부른다). */
    public int runOnce(LocalDateTime now) {
        int submitted = 0;
        for (NewGradRecruitment season : applicantService.plannedSeasons()) {
            LocalDateTime startAt = season.getRegenerationScheduledAt();
            if (startAt == null || now.isBefore(startAt)) {
                continue;
            }
            LocalDateTime failedAt = generation.lastFinishedIfFailed();
            if (failedAt != null && !failedAt.isBefore(startAt) && Duration.between(failedAt, now).toMinutes() < failurePauseMinutes) {
                continue;
            }
            long active = generation.activeCount();
            while (active + submitted < parallel) {
                if (!applicantService.submitNextOfPlan(season.getId())) {
                    // 더 접수할 것이 없다: 예약을 끝낸다
                    applicantService.clearRegenPlan(season.getId());
                    log.info("예약한 질문 다시 만들기를 모두 접수했습니다: {}", season.getId());
                    break;
                }
                submitted++;
            }
        }
        return submitted;
    }
}
