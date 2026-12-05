package com.interview.briefing;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.common.Times;
import com.interview.common.json.Json;
import com.interview.job.AiJobService;
import com.interview.job.JobStatus;
import com.interview.job.JobType;

/**
 * 저녁 자동 생성: 정해진 시간대(기본 21:00 ~ 06:00)에 아직 만든 적이 없는 질문 · 사전 리포트를 접수한다(2026-11-29 사용자 결정).
 *
 * <ul>
 * <li>대상은 신입이다({@link NightBatchSource}). 경력은 수가 적어 지원자 정보를 가져올 때 바로 만든다.</li>
 * <li>사내 LLM 은 키마다 호출 제한이 있다. 그래서 동시에 도는 수를 정해 두고(app.briefing.night.parallel. 1 또는 2. Agent 가 쓰는 키의 수에 맞춘다),
 * 기다리거나 돌고 있는 사전 리포트 작업이 그 수보다 적을 때만 모자란 만큼 접수한다.</li>
 * <li>면접일이 가까운 것부터 만든다(하룻밤에 다 못 끝낼 수 있다).</li>
 * <li>시간대가 끝나면 새로 접수하지 않는다. 돌고 있던 것은 끝까지 돈다.</li>
 * <li>방금 끝난 작업이 실패였으면 잠깐 쉰다(Agent 나 모델이 멈췄을 때 남은 것을 줄줄이 실패로 만들지 않게).</li>
 * <li>낮에 관리자가 누르는 "다시 만들기"는 이것과 상관없이 바로 접수되어 바로 돈다(누른 만큼 한꺼번에 나간다).</li>
 * </ul>
 *
 * 서버가 두 대면 두 대가 각각 본다. 동시에 도는 수는 DB 를 보고 세지만 두 대가 같은 순간에 보면 그 수를 넘겨 접수할 수 있다
 * (같은 면접이면 briefing 이 하나로 합친다).
 */
@Component
public class BriefingNightBatch {

    private static final Logger log = LoggerFactory.getLogger(BriefingNightBatch.class);

    private final List<NightBatchSource> sources;
    private final AiJobService jobService;
    private final boolean enabled;
    private final LocalTime start;
    private final LocalTime end;
    private final int failurePauseMinutes;
    private final int parallel;

    public BriefingNightBatch(List<NightBatchSource> sources, AiJobService jobService,
            @Value("${app.briefing.night.enabled:false}") boolean enabled, @Value("${app.briefing.night.start:21:00}") String start,
            @Value("${app.briefing.night.end:06:00}") String end,
            @Value("${app.briefing.night.failure-pause-minutes:10}") int failurePauseMinutes,
            @Value("${app.briefing.night.parallel:1}") int parallel) {
        this.sources = sources;
        this.jobService = jobService;
        this.enabled = enabled;
        this.start = LocalTime.parse(start);
        this.end = LocalTime.parse(end);
        this.failurePauseMinutes = failurePauseMinutes;
        this.parallel = Math.max(1, parallel);
    }

    @Scheduled(initialDelayString = "${app.briefing.night.poll-millis:15000}", fixedDelayString = "${app.briefing.night.poll-millis:15000}")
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

    /** 한 번 본다. 돌려주는 값은 접수한 건수. now 는 업무 시간대의 지금이다(테스트가 시각을 넣어 부른다). */
    public int runOnce(LocalDateTime now) {
        if (!inWindow(now.toLocalTime(), start, end)) {
            return 0;
        }
        LocalDateTime failedAt = lastFailedAt();
        if (failedAt != null && Duration.between(failedAt, now).toMinutes() < failurePauseMinutes) {
            return 0;
        }
        // 동시에 parallel 개까지: 기다리거나 돌고 있는 것(낮에 누른 것, 경력의 사전 리포트 작업, 신입이 만드는 중인 것)을 빼고 모자란 만큼만 접수한다
        long active = activeCount();
        int submitted = 0;
        while (active + submitted < parallel && submitNext()) {
            submitted++;
        }
        return submitted;
    }

    /** 기다리거나 돌고 있는 수: 사전 리포트 작업 + 스스로 만드는 곳(신입)이 만드는 중인 것. */
    private long activeCount() {
        long active = jobService.activeCount(JobType.BRIEFING);
        for (NightBatchSource source : sources) {
            active += source.activeCount();
        }
        return active;
    }

    /** 가장 최근의 실패(사전 리포트 작업과 스스로 만드는 곳 가운데 늦은 쪽). 없으면 null. */
    private LocalDateTime lastFailedAt() {
        LocalDateTime failedAt = jobService.lastFinishedIfFailed(JobType.BRIEFING);
        for (NightBatchSource source : sources) {
            LocalDateTime at = source.lastFinishedIfFailed();
            if (at != null && (failedAt == null || at.isAfter(failedAt))) {
                failedAt = at;
            }
        }
        return failedAt;
    }

    /** 면접일이 가장 가까운 것 하나를 접수한다. 접수했으면 true. */
    private boolean submitNext() {
        NightBatchSource next = null;
        String nextDate = null;
        for (NightBatchSource source : sources) {
            String date = source.nearestPending();
            if (date != null && (next == null || earlier(date, nextDate))) {
                next = source;
                nextDate = date;
            }
        }
        if (next == null || !next.submitNearest()) {
            return false;
        }
        log.info("저녁 자동 생성: 면접일 {} 의 질문 만들기를 접수했습니다.", nextDate.isEmpty() ? "없음" : nextDate);
        return true;
    }

    /**
     * 시스템 상태 화면에 보여 줄 모습(GET /api/v1/admin/night-batch).
     * window 는 가장 최근의 시간대다: 지금이 시간대 안이면 이번 시간대(시작 ~ 지금), 밖이면 방금 끝난 시간대(시작 ~ 끝).
     * 건수는 그 시간대에 접수된 사전 리포트 작업과 신입의 질문 묶음을 센 것이다(저녁 자동 생성이 접수한 것만 따로 표시하지 않으므로,
     * 그 시간에 화면에서 누른 것과 경력의 것도 함께 들어간다).
     */
    public ObjectNode status(LocalDateTime now) {
        LocalDateTime from = lastWindowStart(now, start);
        LocalDateTime to = from.plus(windowLength(start, end));
        boolean inWindow = now.isBefore(to);
        Map<JobStatus, Long> counts = jobService.countsCreatedBetween(JobType.BRIEFING, from, inWindow ? now.plusSeconds(1) : to);
        LocalDateTime until = inWindow ? now.plusSeconds(1) : to;
        int pending = 0;
        long[] own = new long[3];
        LocalDateTime lastAt = jobService.lastSucceededCreatedBetween(JobType.BRIEFING, from, until);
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
        window.put("succeeded", count(counts, JobStatus.SUCCEEDED) + own[0]);
        window.put("failed", count(counts, JobStatus.FAILED) + own[1]);
        window.put("running", count(counts, JobStatus.PENDING) + count(counts, JobStatus.RUNNING) + own[2]);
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

    private static long count(Map<JobStatus, Long> counts, JobStatus status) {
        Long n = counts.get(status);
        return n == null ? 0L : n.longValue();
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

    /** 면접일 a 가 b 보다 먼저인가. 빈 글자(면접일 없음)는 맨 뒤다. */
    static boolean earlier(String a, String b) {
        if (a.isEmpty()) {
            return false;
        }
        return b.isEmpty() || a.compareTo(b) < 0;
    }
}
