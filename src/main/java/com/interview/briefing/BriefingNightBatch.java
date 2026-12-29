package com.interview.briefing;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.common.Times;
import com.interview.common.json.Json;

/**
 * 저녁 자동 생성: 정해진 시간대(기본 21:00 ~ 06:00)에 아직 만든 적이 없는 질문 · 사전 리포트를 만든다(2026-11-29 사용자 결정).
 *
 * <ul>
 * <li>대상은 신입이다({@link NightBatchSource}). 만들 지원자를 요청 줄(표 ITV_GEN_REQ)에 한 명씩 세우고(2026-12-29 사용자 결정),
 * 줄을 꺼내는 곳({@link GenRequestDispatcher})이 그 시간대에 면접일이 가까운 지원자부터 한 명씩 만든다. 앞에는 여기서 하나씩 골라 바로 접수했다.</li>
 * <li>줄은 지원자 정보를 올릴 때 서고(그날 시간대의 시작부터 돈다), 시간대 안에서는 기다리는 줄이 없을 때마다 다시 살펴 세운다
 * (올린 뒤에 정보 · 설정이 바뀌어 새로 만들 것이 생긴 지원자).</li>
 * <li>동시에 만드는 수는 app.jobs.generation-parallel 이다(신입 · 경력 · 사람이 누른 것이 함께 쓴다. 사내 LLM 은 한 번에 하나만 부른다).</li>
 * <li>시간대가 끝나면 남은 줄은 다음 시간대로 미뤄진다. 돌고 있던 것은 끝까지 돈다.</li>
 * <li>방금 끝난 작업이 실패였으면 잠깐 쉰다(Agent 나 모델이 멈췄을 때 남은 것을 줄줄이 실패로 만들지 않게).</li>
 * <li>낮에 관리자가 누르는 "다시 만들기"는 이것과 상관없이 바로 줄에 서고 먼저 돈다.</li>
 * </ul>
 *
 * 서버가 여러 대여도 잠금 하나(`newgrad-submit`)로 한 번에 한 대만 살펴 줄을 세운다(2026-12-22. scheduler.Schedules).
 */
@Component
public class BriefingNightBatch {

    private static final Logger log = LoggerFactory.getLogger(BriefingNightBatch.class);

    private final List<NightBatchSource> sources;
    private final boolean enabled;
    private final LocalTime start;
    private final LocalTime end;
    private final int failurePauseMinutes;
    private final int parallel;
    private final GenRequests requests;

    public BriefingNightBatch(List<NightBatchSource> sources,
            @Value("${app.briefing.night.enabled:false}") boolean enabled, @Value("${app.briefing.night.start:21:00}") String start,
            @Value("${app.briefing.night.end:06:00}") String end,
            @Value("${app.briefing.night.failure-pause-minutes:10}") int failurePauseMinutes,
            @Value("${app.briefing.night.parallel:1}") int parallel, GenRequests requests) {
        this.sources = sources;
        this.enabled = enabled;
        this.start = LocalTime.parse(start);
        this.end = LocalTime.parse(end);
        this.failurePauseMinutes = failurePauseMinutes;
        this.parallel = Math.max(1, parallel);
        this.requests = requests;
    }

    /** 도는 때는 scheduler.Schedules 에 적혀 있다. */
    public void poll() {
        if (!enabled) {
            return;
        }
        try {
            runOnce(Times.now());
        } catch (Exception e) {
            log.error("저녁 자동 생성이 실패했습니다.", e);
        }
    }

    /**
     * 서버가 떴는데 저녁 자동 생성이 꺼져 있으면, 켜져 있던 때 세워 둔 줄을 그만둔다(2026-12-29. 그대로 두면 시작할 때가 된 줄이 꺼 둔 채로 돈다).
     * 경력의 자동 줄은 그대로 둔다: 꺼져 있을 때 경력은 기다리지 않고 바로 만드는 것이 맞다.
     */
    @EventListener(ApplicationReadyEvent.class)
    public void dropWaitingWhenOff() {
        if (enabled) {
            return;
        }
        try {
            int dropped = requests.skipAll(GenRequest.CAUSE_NIGHT, "저녁 자동 생성이 꺼져 있습니다.");
            if (dropped > 0) {
                log.info("저녁 자동 생성이 꺼져 있어 기다리던 줄 {}개를 그만두었습니다.", Integer.valueOf(dropped));
            }
        } catch (RuntimeException e) {
            log.warn("저녁 자동 생성의 기다리던 줄을 그만두지 못했습니다.", e);
        }
    }

    /**
     * 한 번 본다: 시간대 안이면 만들 지원자를 살펴 줄에 세운다. 돌려주는 값은 세운 줄 수.
     * 기다리는 줄이 있는 시즌은 살피지 않는다(살필 때마다 그 시즌 전체를 읽는다. 그 시즌의 줄이 다 돌면 다시 살핀다. 맡은 곳이 시즌마다 본다:
     * 한 시즌의 줄이 며칠 밤 남아 있어도 다른 시즌에 새로 생긴 만들 것을 놓치지 않는다). now 는 업무 시간대의 지금이다.
     */
    public int runOnce(LocalDateTime now) {
        if (!inWindow(now.toLocalTime(), start, end)) {
            return 0;
        }
        int fed = 0;
        for (NightBatchSource source : sources) {
            fed += source.feed(requests.autoStart(now));
        }
        if (fed > 0) {
            log.info("저녁 자동 생성: 지원자 {}명을 줄에 세웠습니다.", Integer.valueOf(fed));
        }
        return fed;
    }

    /** 기다리거나 돌고 있는 수: 만드는 곳(신입)이 만드는 중인 것. */
    private long activeCount() {
        long active = 0L;
        for (NightBatchSource source : sources) {
            active += source.activeCount();
        }
        return active;
    }

    /** 만드는 곳들의 가장 최근의 실패. 없으면 null. */
    private LocalDateTime lastFailedAt() {
        LocalDateTime failedAt = null;
        for (NightBatchSource source : sources) {
            LocalDateTime at = source.lastFinishedIfFailed();
            if (at != null && (failedAt == null || at.isAfter(failedAt))) {
                failedAt = at;
            }
        }
        return failedAt;
    }

    /**
     * 시스템 상태 화면에 보여 줄 모습(GET /api/v1/admin/night-batch).
     * window 는 가장 최근의 시간대다: 지금이 시간대 안이면 이번 시간대(시작 ~ 지금), 밖이면 방금 끝난 시간대(시작 ~ 끝).
     * 건수는 그 시간대에 접수된 신입의 질문 묶음을 센 것이다(저녁 자동 생성이 접수한 것만 따로 표시하지 않으므로,
     * 그 시간에 화면에서 누른 것도 함께 들어간다).
     */
    public ObjectNode status(LocalDateTime now) {
        LocalDateTime from = lastWindowStart(now, start);
        LocalDateTime to = from.plus(windowLength(start, end));
        boolean inWindow = now.isBefore(to);
        LocalDateTime until = inWindow ? now.plusSeconds(1) : to;
        int pending = 0;
        long[] own = new long[3];
        LocalDateTime lastAt = null;
        for (NightBatchSource source : sources) {
            pending += source.pendingCount();
            long[] c = source.countsCreatedBetween(from, until);
            for (int i = 0; i < own.length; i++) {
                own[i] += c[i];
            }
            LocalDateTime at = source.lastSucceededCreatedBetween(from, until);
            if (at != null && (lastAt == null || at.isAfter(lastAt))) {
                lastAt = at;
            }
        }
        ObjectNode out = Json.object();
        out.put("enabled", enabled);
        out.put("start", start.toString());
        out.put("end", end.toString());
        out.put("parallel", parallel);
        out.put("inWindow", enabled && inWindow);
        out.put("pending", pending);
        out.put("active", activeCount());
        ObjectNode window = out.putObject("window");
        window.put("from", Times.toOffset(from).toString());
        window.put("to", Times.toOffset(inWindow ? now : to).toString());
        window.put("succeeded", own[0]);
        window.put("failed", own[1]);
        window.put("running", own[2]);
        // 지원자 · 질문 화면의 "지난번 · 다음" 줄이 읽는다(2026-11-30): 그 시간대에 접수된 것 가운데 마지막으로 만들어진 때와, 다음 시간대가 시작하는 때
        if (lastAt == null) {
            window.putNull("lastSucceededAt");
        } else {
            window.put("lastSucceededAt", Times.toOffset(lastAt).toString());
        }
        if (enabled && !inWindow) {
            out.put("nextStart", Times.toOffset(from.plusDays(1)).toString());
        } else {
            out.putNull("nextStart");
        }
        LocalDateTime failedAt = lastFailedAt();
        boolean paused = enabled && inWindow && failedAt != null && Duration.between(failedAt, now).toMinutes() < failurePauseMinutes;
        out.put("pausedAfterFailure", paused);
        return out;
    }

    /** 시간대의 길이. 시작과 끝이 같으면 하루 종일이다. */
    static Duration windowLength(LocalTime start, LocalTime end) {
        long minutes = Duration.between(start, end).toMinutes();
        return Duration.ofMinutes(minutes <= 0 ? minutes + 24 * 60 : minutes);
    }

    /** now 보다 늦지 않은 가장 최근의 시간대 시작(오늘의 시작 시각이 아직 오지 않았으면 어제의 시작 시각). */
    static LocalDateTime lastWindowStart(LocalDateTime now, LocalTime start) {
        LocalDateTime today = LocalDateTime.of(now.toLocalDate(), start);
        return today.isAfter(now) ? today.minusDays(1) : today;
    }

    /** 지금이 시간대 안인가. 시작이 끝보다 늦으면 자정을 넘는 시간대다(21:00 ~ 06:00). 시작은 들어가고 끝은 들어가지 않는다. */
    static boolean inWindow(LocalTime now, LocalTime start, LocalTime end) {
        if (start.equals(end)) {
            return true;
        }
        if (start.isBefore(end)) {
            return !now.isBefore(start) && now.isBefore(end);
        }
        return !now.isBefore(start) || now.isBefore(end);
    }
}
