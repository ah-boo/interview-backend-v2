package com.interview.newgrad;

import static com.interview.newgrad.NewGradStore.s;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.common.ApiException;
import com.interview.common.json.Json;
import com.interview.auth.CurrentUser;
import com.interview.common.Times;

/**
 * 지원자 탭의 "사전 리포트가 없는 지원자 모두 만들기"(2026-12-16 사용자 요청. API 명세 10.3).
 *
 * <ul>
 * <li>대상: 사전 리포트가 미생성이거나 실패인 지원자(만드는 중은 뺀다). 잠긴 면접 종류(면접일이 지났다 · 마감한 시즌)는 건너뛴다.</li>
 * <li>만드는 것: 사전 리포트를 만들고, 이어서 잠기지 않은 모든 면접 종류의 질문을 다시 만든다(질문이 정상이어도. 사용자 결정).
 * 사전 리포트를 만들지 못하면 질문은 만들지 않는다({@link NewGradGeneration} 의 prepare).</li>
 * <li>한꺼번에 접수하지 않는다: {@link NewGradRegenPlanRunner} 와 같이 만드는 중인 질문 묶음이 동시 수보다 적을 때만 지원자 한 명씩,
 * 면접일이 가까운 지원자부터 접수한다(사내 LLM 은 키마다 호출 제한이 있다).</li>
 * <li>접수할 것은 이 서버의 메모리에만 적어 둔다(DB 에 칸을 더하지 않았다. 사용자 결정): 서버가 멈추면 남은 지원자는 접수되지 않는다.
 * 단추를 다시 누르면 남은 지원자만 다시 잡힌다.</li>
 * <li>한 번 누른 것에서 같은 지원자는 한 번만 접수한다(실패해도 다시 하지 않는다. 화면에 "실패"로 남는다).</li>
 * </ul>
 */
@Component
public class NewGradBriefFill {

    private static final Logger log = LoggerFactory.getLogger(NewGradBriefFill.class);

    /** 접수가 잇달아 이만큼 오류가 나면 그 요청을 끝낸다(끝없이 되풀이하지 않는다. 2026-12-16 점검) */
    private static final int MAX_ERRORS = 5;

    /** 누른 것 하나(시즌마다 하나). */
    private static final class Request {
        final LocalDateTime requestedAt;
        final String who;
        /** 접수하려다 건너뛴 지원자(그 사이에 다른 경로로 접수됐다). 이 요청에서는 다시 고르지 않는다 */
        final java.util.Set<String> skipped = new java.util.HashSet<String>();
        /** 잇달아 오류가 난 횟수. MAX_ERRORS 번이면 이 요청을 끝낸다 */
        int errors;

        Request(LocalDateTime requestedAt, String who) {
            this.requestedAt = requestedAt;
            this.who = who;
        }
    }

    /** 대상 지원자 한 명과 그 지원자에서 만들 면접 종류. */
    private static final class Target {
        String applicantNo;
        String interviewDate;
        int sets;
    }

    private final NewGradSeasons seasons;
    private final NewGradStore store;
    private final NewGradQuestions questions;
    private final NewGradQuestionQueryMapper questionQueryMapper;
    private final NewGradGeneration generation;
    private final TransactionTemplate tx;
    private final boolean enabled;
    private final int parallel;
    private final int failurePauseMinutes;
    private final Map<String, Request> requests = new ConcurrentHashMap<String, Request>();

    public NewGradBriefFill(NewGradSeasons seasons, NewGradStore store, NewGradQuestions questions, NewGradQuestionQueryMapper questionQueryMapper,
            NewGradGeneration generation, TransactionTemplate tx, @Value("${app.new-grad.regen-plan.enabled:true}") boolean enabled,
            @Value("${app.briefing.night.parallel:1}") int parallel, @Value("${app.briefing.night.failure-pause-minutes:10}") int failurePauseMinutes) {
        this.seasons = seasons;
        this.store = store;
        this.questions = questions;
        this.questionQueryMapper = questionQueryMapper;
        this.generation = generation;
        this.tx = tx;
        this.enabled = enabled;
        this.parallel = Math.max(1, parallel);
        this.failurePauseMinutes = failurePauseMinutes;
    }

    /** 그 시즌에서 차례로 만들고 있는가(목록 응답의 briefSummary.filling). */
    boolean filling(String recruitmentId) {
        return recruitmentId != null && requests.containsKey(recruitmentId);
    }

    /**
     * 누른다: 대상을 세어 적어 두고 첫 지원자를 바로 접수한다. 응답 { applicants, sets, skippedLocked }.
     * 마감한 시즌이면 409 SEASON_CLOSED, 만들 지원자가 없으면 409 BRIEF_NOTHING.
     */
    public ObjectNode request(final String seasonId, final CurrentUser user) {
        final NewGradRecruitment season = seasons.writable(seasonId);
        final LocalDateTime now = Times.now();
        final int[] skippedLocked = { 0 };
        List<Target> targets = tx.execute(status -> targets(season, null, skippedLocked));
        if (targets.isEmpty()) {
            throw ApiException.conflict("BRIEF_NOTHING", skippedLocked[0] > 0 ? "면접일이 지나 사전 리포트를 만들 수 있는 지원자가 없습니다."
                    : "사전 리포트를 만들 지원자가 없습니다.");
        }
        int sets = 0;
        for (Target t : targets) {
            sets += t.sets;
        }
        Request request = new Request(now, NewGradNames.who(user));
        requests.put(season.getId(), request);
        // 첫 지원자는 기다리지 않고 접수한다. 나머지는 차례로 접수된다. 접수하다 오류가 나면 적어 둔 것을 지운다(남겨 두면 되풀이한다)
        try {
            submitNext(season.getId());
        } catch (RuntimeException e) {
            requests.remove(season.getId(), request);
            throw e;
        }
        ObjectNode out = Json.object();
        out.put("applicants", targets.size());
        out.put("sets", sets);
        out.put("skippedLocked", skippedLocked[0]);
        return out;
    }

    /** 차례로 만들던 것을 그만둔다(이미 접수한 것은 그대로 돈다). 테스트가 뒤의 테스트에 남기지 않으려고 부른다. */
    public void stop(String recruitmentId) {
        requests.remove(recruitmentId);
    }

    @Scheduled(initialDelayString = "${app.new-grad.regen-plan.poll-millis:15000}", fixedDelayString = "${app.new-grad.regen-plan.poll-millis:15000}")
    public void poll() {
        if (!enabled || requests.isEmpty()) {
            return;
        }
        try {
            runOnce(Times.now());
        } catch (Exception e) {
            log.error("사전 리포트가 없는 지원자 모두 만들기가 실패했습니다.", e);
        }
    }

    /** 한 번 본다. 돌려주는 값은 접수한 지원자 수(테스트가 시각을 넣어 부른다). */
    public int runOnce(LocalDateTime now) {
        int submitted = 0;
        for (String recruitmentId : new ArrayList<String>(requests.keySet())) {
            Request request = requests.get(recruitmentId);
            if (request == null) {
                continue;
            }
            LocalDateTime failedAt = generation.lastFinishedIfFailed();
            if (failedAt != null && !failedAt.isBefore(request.requestedAt) && Duration.between(failedAt, now).toMinutes() < failurePauseMinutes) {
                continue;
            }
            try {
                while (generation.activeCount() < parallel) {
                    if (!submitNext(recruitmentId)) {
                        break;
                    }
                    submitted++;
                }
                request.errors = 0;
            } catch (RuntimeException e) {
                request.errors++;
                log.error("사전 리포트가 없는 지원자 접수가 실패했습니다({}번째): {}", Integer.valueOf(request.errors), recruitmentId, e);
                if (request.errors >= MAX_ERRORS) {
                    requests.remove(recruitmentId, request);
                    log.error("잇달아 실패해 그만둡니다. 남은 지원자는 단추를 다시 눌러야 합니다: {}", recruitmentId);
                }
            }
        }
        return submitted;
    }

    /**
     * 다음 지원자 한 명을 접수한다: 면접일이 가장 가까운 지원자. 접수했으면 true, 더 없으면 적어 둔 것을 지우고 false.
     * 한 번에 하나만 돈다(synchronized. 2026-12-16 점검): 누른 요청과 주기 작업, 두 번 누른 것이 겹치면 같은 지원자를 두 번 접수한다.
     * 서버가 한 대일 때의 막음이다(적어 둔 것이 메모리에 있어 여러 대에서는 쓰지 않는다).
     * 고른 지원자가 그 사이에 다른 경로로 접수됐으면 그 지원자만 건너뛰고 다음 지원자를 본다.
     */
    synchronized boolean submitNext(final String recruitmentId) {
        final Request request = requests.get(recruitmentId);
        if (request == null) {
            return false;
        }
        while (true) {
            // null: 더 없다(끝). "": 접수했다. 그 밖: 건너뛸 지원자의 접수번호
            String result = tx.execute(status -> {
                NewGradRecruitment season = seasons.find(recruitmentId);
                if (season == null || season.isClosed()) {
                    return null;
                }
                Target best = null;
                for (Target t : targets(season, request.requestedAt, new int[1])) {
                    if (request.skipped.contains(t.applicantNo)) {
                        continue;
                    }
                    if (best == null || (t.interviewDate != null && (best.interviewDate == null || t.interviewDate.compareTo(best.interviewDate) < 0))) {
                        best = t;
                    }
                }
                if (best == null) {
                    return null;
                }
                // 그 지원자만 온전히 읽어 다시 찾아 접수한다(그 사이에 달라졌으면 접수하지 않는다)
                NewGradStore.Snapshot one = store.snapshot(season, Collections.singletonList(best.applicantNo));
                List<ObjectNode> rows = one.of(NewGradKinds.APPLICANT, best.applicantNo);
                int count = 0;
                if (!rows.isEmpty()) {
                    NewGradQuestions.Ctx ctx = questions.context(one, Collections.singletonList(best.applicantNo));
                    for (NewGradQuestions.QSet set : ctx.setsOf(rows.get(0))) {
                        if (set.generatable() && !set.locked && !set.inFlight()) {
                            questions.submit(ctx, set, request.who, NewGradQuestionSet.CAUSE_MANUAL);
                            count++;
                        }
                    }
                }
                return count > 0 ? "" : best.applicantNo;
            });
            if (result == null) {
                // 내가 보던 그 요청일 때만 지운다(끝나는 순간 다시 누른 새 요청은 남긴다)
                requests.remove(recruitmentId, request);
                log.info("사전 리포트가 없는 지원자를 모두 접수했습니다: {}", recruitmentId);
                return false;
            }
            if (result.isEmpty()) {
                return true;
            }
            request.skipped.add(result);
        }
    }

    /**
     * 대상 지원자: 사전 리포트가 미생성 · 실패이고, 잠기지 않았고 만드는 중이 아닌 면접 종류가 하나라도 있다.
     * since 를 주면 그 뒤에 한 번이라도 접수한 지원자(사전 리포트나 질문 묶음을 그 뒤에 만들었다)는 뺀다.
     * skippedLocked[0] 에는 모든 면접 종류가 잠겨 건너뛴 지원자 수를 적는다.
     */
    private List<Target> targets(NewGradRecruitment season, LocalDateTime since, int[] skippedLocked) {
        NewGradStore.Snapshot data = store.scheduleSnapshot(season);
        NewGradQuestions.Ctx ctx = questions.stateContext(data);
        NewGradBriefSummary briefs = new NewGradBriefSummary(questionQueryMapper.findReportStatesOfSeason(season.getId()));
        List<Target> out = new ArrayList<Target>();
        for (ObjectNode row : data.rows(NewGradKinds.APPLICANT)) {
            String no = s(row, "applicant_no");
            String state = briefs.stateOf(no);
            if (!"NONE".equals(state) && !"FAILED".equals(state)) {
                continue;
            }
            LocalDateTime reportAt = briefs.latestAt(no);
            if (since != null && reportAt != null && !reportAt.isBefore(since)) {
                continue;
            }
            Target t = new Target();
            t.applicantNo = no;
            boolean anyLocked = false;
            boolean submittedSince = false;
            for (NewGradQuestions.QSet set : ctx.setsOf(row)) {
                if (!set.generatable()) {
                    continue;
                }
                anyLocked = anyLocked || set.locked;
                if (since != null && set.latest != null && !set.latest.getCreatedAt().isBefore(since)) {
                    submittedSince = true;
                }
                if (set.locked || set.inFlight()) {
                    continue;
                }
                t.sets++;
                if (set.interviewDate != null && (t.interviewDate == null || set.interviewDate.compareTo(t.interviewDate) < 0)) {
                    t.interviewDate = set.interviewDate;
                }
            }
            if (submittedSince) {
                continue;
            }
            if (t.sets > 0) {
                out.add(t);
            } else if (anyLocked) {
                skippedLocked[0]++;
            }
        }
        return out;
    }
}
