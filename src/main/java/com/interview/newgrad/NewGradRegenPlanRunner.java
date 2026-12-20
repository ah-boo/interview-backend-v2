package com.interview.newgrad;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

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
 * <li>예약은 채용 시즌 × 면접 종류마다 하나다(표 `ITV_NEW_REGEN_SCHD`. 2026-12-18 사용자 결정 "직무 · 인성별로"). 직무 예약과 인성 예약은 따로 돈다.</li>
 * <li>한꺼번에 접수하지 않는다: 만드는 중인 신입 질문 묶음이 동시 수(app.briefing.night.parallel. 저녁 자동 생성과 같은 값)보다
 * 적을 때만 모자란 만큼, 면접일이 가까운 것부터 접수한다. 사내 LLM 은 키마다 호출 제한이 있기 때문이다.</li>
 * <li>한 예약에서 같은 것은 한 번만 접수한다(실패해도 다시 하지 않는다. 남은 것은 화면에 "확인 필요"로 보인다).</li>
 * <li>동시 수는 예약 모두에 하나다. 시작한 예약이 여럿이면 번갈아 하나씩 접수한다(한쪽이 다 끝나기를 기다리지 않는다. 차례는 서버 메모리에 둔다).</li>
 * <li>더 접수할 것이 없는 예약만 지운다. 끝나는 시각은 따로 없다(다 접수할 때까지 돈다).</li>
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

    /** 마지막으로 접수한 예약(시즌 + 면접 종류). 다음에는 그 뒤의 예약부터 본다(번갈아 접수). */
    private String lastServed;

    /** 한 번 본다. 돌려주는 값은 접수한 건수. now 는 업무 시간대의 지금이다(테스트가 시각을 넣어 부른다). */
    public synchronized int runOnce(LocalDateTime now) {
        LocalDateTime failedAt = generation.lastFinishedIfFailed();
        List<NewGradRegenPlan> due = new ArrayList<NewGradRegenPlan>();
        for (NewGradRegenPlan plan : applicantService.regenPlans()) {
            LocalDateTime startAt = plan.getScheduledAt();
            if (startAt == null || now.isBefore(startAt)) {
                continue;
            }
            if (failedAt != null && !failedAt.isBefore(startAt) && Duration.between(failedAt, now).toMinutes() < failurePauseMinutes) {
                continue;
            }
            due.add(plan);
        }
        // 지난번에 접수한 예약의 다음 것부터 돈다
        int from = 0;
        for (int i = 0; i < due.size(); i++) {
            if (key(due.get(i)).equals(lastServed)) {
                from = i + 1;
                break;
            }
        }
        Collections.rotate(due, -from);
        int submitted = 0;
        long active = generation.activeCount();
        while (!due.isEmpty() && active + submitted < parallel) {
            NewGradRegenPlan plan = due.remove(0);
            if (applicantService.submitNextOfPlan(plan.getRecruitmentId(), plan.getInterviewKindCode())) {
                submitted++;
                lastServed = key(plan);
                due.add(plan);
            } else {
                // 더 접수할 것이 없다: 이 예약을 끝낸다
                applicantService.clearRegenPlan(plan.getRecruitmentId(), plan.getInterviewKindCode());
                log.info("예약한 질문 다시 만들기를 모두 접수했습니다: {} {}", plan.getRecruitmentId(), plan.getInterviewKindCode());
            }
        }
        return submitted;
    }

    private static String key(NewGradRegenPlan plan) {
        return plan.getRecruitmentId() + "|" + plan.getInterviewKindCode();
    }
}
