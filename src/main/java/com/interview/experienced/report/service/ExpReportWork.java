package com.interview.experienced.report.service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.fasterxml.jackson.databind.JsonNode;
import com.interview.agent.AgentClient;
import com.interview.agent.dto.AgentDtos;
import com.interview.agent.dto.ReportBasis;
import com.interview.agent.dto.ReportDetail;
import com.interview.agentconfig.dto.AgentConfigDtos;
import com.interview.agentconfig.dto.Track;
import com.interview.agentconfig.entity.AuditedRow;
import com.interview.agentconfig.service.ReportSettingService;
import com.interview.common.JobConfig;
import com.interview.common.Times;
import com.interview.common.json.Json;
import com.interview.experienced.common.service.ExpTypes;
import com.interview.experienced.generation.dto.ExpCheckPoint;
import com.interview.experienced.generation.entity.ExpKindReport;
import com.interview.experienced.generation.entity.ExpPreInterviewReport;
import com.interview.experienced.generation.repository.ExpKindReportRepository;
import com.interview.experienced.generation.repository.ExpPreInterviewReportRepository;
import com.interview.experienced.generation.service.ExpAutoGeneration;
import com.interview.experienced.generation.service.ExpQuestions;
import com.interview.experienced.report.entity.ExpInterviewReport;
import com.interview.experienced.report.repository.ExpInterviewReportRepository;
import com.interview.experienced.room.entity.ExpInterviewSession;
import com.interview.experienced.room.entity.ExpInterviewUtterance;
import com.interview.experienced.room.repository.ExpInterviewSessionRepository;
import com.interview.experienced.room.repository.ExpInterviewUtteranceRepository;
import com.interview.experienced.room.service.ExpRoomAccess;
import com.interview.experienced.room.service.ExpRoomQuestions;

/**
 * 경력 면접 뒤의 AI 리포트(2026-12-06. 새 표 `ITV_EXP_INTV_RPT` 가 원본이다. 옛 AI 작업 표 · 리포트 표를 쓰지 않는다).
 * <ul>
 * <li>방을 끝내면 리포트 줄을 PENDING 으로 넣는다. 실시간 기능을 쓰지 않는 면접은 SKIPPED(까닭 NO_AGENT · AGENT_OFF · LIVE_OFF).</li>
 * <li>가져가기는 조건을 단 고치기다(새 DB 구상 2절 11번): PENDING · 기다림이 지난 RETRY → RUNNING. 바뀐 줄이 1이면 이 서버가 한다.</li>
 * <li>처음 시도에서 Agent 에 방 마무리(finalize)를 부르고, 받아 적은 말로 리포트를 만든다(LIVE). 다시 받아 적은 말이 오면 다시 PENDING 으로 두어 그 말로 다시 만든다(REFINED).</li>
 * <li>실패하면 max-attempts 번까지 retry-seconds 뒤에 다시 하고, 다 실패하면 FAILED. RUNNING 인 채 stale-minutes 가 지난 줄은 멈춘 것으로 보고 실패로 친다.
 * 이 서버가 지금 만들고 있는 시도는 시간이 지나도 멈춘 것으로 보지 않는다(2026-12-22. Agent 를 기다리는 시간 report-seconds 가 stale-minutes 보다 길다).</li>
 * <li>다시 받아 적은 말로 만든 리포트가 저장되면 면접위원마다 메일 줄을 넣는다({@link ExpMailWork}. 메일 설정이 켜져 있을 때).</li>
 * <li>리포트 작업이 끝나면(성공 · 끝내 실패 · 만들지 않음) 기술면접을 기다리던 HR면접의 면접 종류별 리포트 · 질문을 만들기 시작한다
 * ({@link ExpAutoGeneration#previousInterviewSettled}. 2026-12-21. API 명세 11.3). 다시 시도를 기다리는 동안에는 시작하지 않는다.</li>
 * </ul>
 * AI 참고 평가(옛 기능)는 하지 않는다. 합격 여부는 AI 가 정하지 않는다.
 */
@Component
public class ExpReportWork {

    private static final Logger log = LoggerFactory.getLogger(ExpReportWork.class);
    private static final String SYSTEM = AuditedRow.SYSTEM;
    /** AI 리포트의 지시문 판. Agent 의 리포트 지시문을 바꾸면 올린다(2026-12-15. v2: 확인할 점이 확인됐는지도 쓴다, 2026-12-16. v3: 면접 종류를 이름이 아니라 코드로 가린다, 2026-12-17) */
    static final String PROMPT_REPORT = "interview-report-v4"; // v4(2026-12-25): 리포트 작성 설정대로 두 번 부른다

    private final ExpInterviewReportRepository reportRepository;
    private final ExpInterviewSessionRepository sessionRepository;
    private final ExpInterviewUtteranceRepository utteranceRepository;
    private final ExpPreInterviewReportRepository preReportRepository;
    private final ExpKindReportRepository kindReportRepository;
    private final ExpRoomAccess access;
    private final ExpRoomQuestions roomQuestions;
    private final ReportSettingService reportSettings;
    private final ExpMailWork mailWork;
    private final ExpAutoGeneration autoGeneration;
    private final AgentClient agentClient;
    private final Executor executor;
    private final TransactionTemplate tx;
    private final int maxAttempts;
    private final int retrySeconds;
    private final int staleMinutes;
    /** 이 서버가 지금 만들고 있는 시도({@link #token}. 가져갈 때 넣고 끝나면 뺀다). */
    public final Set<String> working = ConcurrentHashMap.newKeySet();

    public ExpReportWork(ExpInterviewReportRepository reportRepository, ExpInterviewSessionRepository sessionRepository,
            ExpInterviewUtteranceRepository utteranceRepository, ExpPreInterviewReportRepository preReportRepository,
            ExpKindReportRepository kindReportRepository, ExpRoomAccess access,
            ExpRoomQuestions roomQuestions, ReportSettingService reportSettings,
            ExpMailWork mailWork, @Lazy ExpAutoGeneration autoGeneration, AgentClient agentClient,
            @Qualifier(JobConfig.EXECUTOR) Executor executor,
            PlatformTransactionManager transactionManager,
            @Value("${app.experienced.report.max-attempts:3}") int maxAttempts,
            @Value("${app.experienced.report.retry-seconds:300}") int retrySeconds,
            @Value("${app.experienced.report.stale-minutes:30}") int staleMinutes) {
        this.reportRepository = reportRepository;
        this.sessionRepository = sessionRepository;
        this.utteranceRepository = utteranceRepository;
        this.preReportRepository = preReportRepository;
        this.kindReportRepository = kindReportRepository;
        this.access = access;
        this.roomQuestions = roomQuestions;
        this.reportSettings = reportSettings;
        this.mailWork = mailWork;
        this.autoGeneration = autoGeneration;
        this.agentClient = agentClient;
        this.executor = executor;
        this.tx = new TransactionTemplate(transactionManager);
        this.tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.maxAttempts = maxAttempts;
        this.retrySeconds = retrySeconds;
        this.staleMinutes = staleMinutes;
    }

    public int maxAttempts() {
        return maxAttempts;
    }

    /** 만들지 않는 까닭. 만드는 면접이면 null. */
    static String skipReason(ExpRoomAccess.Interview iv) {
        return iv.agent == null ? "NO_AGENT" : !iv.agent.isEnabled() ? "AGENT_OFF" : !iv.agent.isLiveEnabled() ? "LIVE_OFF" : null;
    }

    /** 방을 끝냈다(그 요청의 트랜잭션 안). 리포트 줄을 넣고, 저장된 뒤에 바로 만들기 시작한다. */
    public void ended(ExpRoomAccess.Interview iv) {
        LocalDateTime now = Times.now();
        String skip = skipReason(iv);
        ExpInterviewReport row = reportRepository.findById(iv.key()).orElse(null);
        if (row == null) {
            row = new ExpInterviewReport();
            row.setInterviewId(iv.key());
            row.stamp(SYSTEM, now);
            row.setFresh(true);
        } else {
            row.touch(SYSTEM, now);
            row.setDeleted(Boolean.FALSE);
        }
        row.setReportStatus(skip == null ? ExpInterviewReport.PENDING : ExpInterviewReport.SKIPPED);
        row.setSkipReason(skip);
        row.setAttemptCount(Integer.valueOf(0));
        row.setNextAttemptAt(null);
        row.setFailureReason(null);
        reportRepository.save(row);
        if (skip == null) {
            startAfterCommit(iv.key());
        } else {
            // 리포트를 만들지 않는 면접: 기다릴 것이 없다. 저장된 뒤에 기다리던 HR면접 것을 만들기 시작한다
            final String key = iv.key();
            if (TransactionSynchronizationManager.isSynchronizationActive()) {
                TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                    @Override
                    public void afterCommit() {
                        settled(key);
                    }
                });
            } else {
                settled(key);
            }
        }
    }

    /**
     * 리포트 작업이 끝났다(성공 · 끝내 실패 · 만들지 않음): 기술면접이면 그 지원자의 HR면접 것을 만들기 시작한다(2026-12-21).
     * 트랜잭션 밖에서 부른다. 실패해도 리포트는 그대로다(로그만 남긴다).
     */
    private void settled(String interviewKey) {
        try {
            autoGeneration.previousInterviewSettled(interviewKey);
        } catch (RuntimeException e) {
            log.warn("AI 리포트가 끝난 뒤 HR면접의 사전 리포트 · 질문 만들기를 시작하지 못했습니다 interviewId={} : {}", interviewKey, e.toString());
        }
    }

    /** 그 면접의 리포트가 실패로 끝나 있는가(같은 보정 전사를 다시 받았을 때 이것만은 다시 만든다). */
    public boolean failed(String interviewKey) {
        ExpInterviewReport row = reportRepository.findById(interviewKey).orElse(null);
        return row != null && !row.isDeleted() && ExpInterviewReport.FAILED.equals(row.getReportStatus());
    }

    /** 다시 받아 적은 말이 왔다(그 요청의 트랜잭션 안): 리포트를 그 말로 다시 만든다. 리포트 줄이 없거나 만들지 않는 면접이면 그대로 둔다. */
    public void refined(String interviewKey) {
        ExpInterviewReport row = reportRepository.findById(interviewKey).orElse(null);
        if (row == null || row.isDeleted() || ExpInterviewReport.SKIPPED.equals(row.getReportStatus())) {
            return;
        }
        row.setReportStatus(ExpInterviewReport.PENDING);
        row.setAttemptCount(Integer.valueOf(0));
        row.setNextAttemptAt(null);
        row.setFailureReason(null);
        row.touch(SYSTEM, Times.now());
        reportRepository.save(row);
        startAfterCommit(interviewKey);
    }

    /**
     * 다시 받아 적은 말이 오지 않는다(Agent 의 알림. 말이 없었다 · 끝내 실패했다. 그 요청의 트랜잭션 안. 2026-12-24):
     * 받아 적은 말(LIVE)로 만든 리포트로 메일을 보낸다. 리포트를 아직 만드는 중이어도 메일 줄을 넣어 둔다(메일은 리포트가 만들어진 뒤에만 나간다).
     * 리포트 줄이 없거나 만들지 않는 면접이면 그대로 둔다.
     */
    public void noRefined(String interviewKey) {
        ExpInterviewReport row = reportRepository.findById(interviewKey).orElse(null);
        if (row == null || row.isDeleted() || ExpInterviewReport.SKIPPED.equals(row.getReportStatus())) {
            return;
        }
        mailWork.requestIfNone(interviewKey);
    }

    private void startAfterCommit(final String interviewKey) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    submit(interviewKey);
                }
            });
        } else {
            submit(interviewKey);
        }
    }

    private void submit(final String interviewKey) {
        try {
            executor.execute(new Runnable() {
                @Override
                public void run() {
                    runOne(interviewKey);
                }
            });
        } catch (RuntimeException e) {
            // 스레드풀이 가득 찼다: 다음 주기에 가져간다
            log.warn("AI 리포트 작업을 바로 시작하지 못했습니다 interviewId={} : {}", interviewKey, e.toString());
        }
    }

    /** 주기적으로: 멈춘 줄을 정리하고, 가져갈 수 있는 줄을 가져간다. 도는 때는 scheduler.Schedules 에 적혀 있다. */
    public void poll() {
        try {
            recoverStale();
            for (String id : reportRepository.findClaimable(Times.now())) {
                submit(id);
            }
        } catch (RuntimeException e) {
            log.warn("AI 리포트 작업을 찾지 못했습니다 : {}", e.toString());
        }
    }

    /** RUNNING 인 채 오래된 줄: 다시 시도를 기다리게 두거나(남은 횟수가 있으면) 실패로 둔다. */
    public int recoverStale() {
        final LocalDateTime now = Times.now();
        List<ExpInterviewReport> stuck = reportRepository.findByReportStatusAndLastAttemptedAtLessThanAndDeletedFalse(ExpInterviewReport.RUNNING,
                now.minusMinutes(staleMinutes));
        for (final ExpInterviewReport r : stuck) {
            if (working.contains(token(r.getInterviewId(), r.getLastAttemptedAt()))) {
                continue; // 이 서버가 아직 Agent 를 기다리고 있다
            }
            Boolean ended = tx.execute(status -> {
                ExpInterviewReport row = reportRepository.findById(r.getInterviewId()).orElse(null);
                if (row != null && ExpInterviewReport.RUNNING.equals(row.getReportStatus())) {
                    return Boolean.valueOf(fail(row, "리포트를 만들던 서버가 멈췄습니다.", now));
                }
                return Boolean.FALSE;
            });
            if (Boolean.TRUE.equals(ended)) {
                settled(r.getInterviewId());
            }
        }
        return stuck.size();
    }

    /** 한 줄을 가져가 만든다. 다른 서버가 가져갔으면 아무것도 하지 않는다. */
    public void runOne(final String interviewKey) {
        final LocalDateTime claimedAt = Times.now();
        Integer claimed = tx.execute(status -> Integer.valueOf(reportRepository.claim(interviewKey, claimedAt)));
        if (claimed == null || claimed.intValue() != 1) {
            return;
        }
        final String token = token(interviewKey, claimedAt);
        working.add(token);
        try {
            ExpInterviewReport row = reportRepository.findById(interviewKey).orElse(null);
            ExpRoomAccess.Interview iv = access.find(interviewKey);
            ExpInterviewSession room = sessionRepository.findFirstByInterviewIdAndDeletedFalse(interviewKey).orElse(null);
            if (row == null || iv == null || room == null) {
                throw new IllegalStateException("면접 또는 면접 방을 찾을 수 없습니다.");
            }
            boolean refined = room.getSpeechRecognitionModelName() != null;
            if (!refined) {
                // 남은 음성을 처리하고 다시 받아 적기를 예약한다. 실패해도 지금까지 받아 적은 말로 리포트를 만든다.
                // 다시 받아 적은 말이 오기 전에는 시도할 때마다 부른다: 앞 시도가 부르기 전에 실패했어도 빠지지 않게(Agent 는 이미 마무리한 방이면 아무것도 하지 않는다)
                try {
                    agentClient.finalizeRoom(room.getId(), true);
                } catch (RuntimeException e) {
                    log.warn("Agent 방 마무리에 실패했습니다 roomId={} : {}", room.getId(), e.toString());
                }
            }
            final AgentDtos.ReportRequest request = request(iv, room, refined);
            final AgentDtos.ReportResponse response = agentClient.createReport(request);
            final boolean mail = refined;
            Boolean saved = tx.execute(status -> {
                ExpInterviewReport r = reportRepository.findById(interviewKey).orElse(null);
                if (!mine(r, claimedAt)) {
                    return Boolean.FALSE; // 그 사이 다시 받아 적은 말이 와서 다른 시도가 가져갔다: 그 시도의 결과를 남긴다
                }
                LocalDateTime now = Times.now();
                r.setReportStatus(ExpInterviewReport.SUCCEEDED);
                r.setContent(response.getContent() == null ? Json.object() : response.getContent());
                r.setAiModelName(cut(response.getModel(), 100));
                r.setPromptVersion(PROMPT_REPORT);
                r.setGeneratedAt(now);
                r.setFailureReason(null);
                r.setNextAttemptAt(null);
                r.touch(SYSTEM, now);
                reportRepository.save(r);
                if (mail) {
                    mailWork.request(interviewKey);
                }
                return Boolean.TRUE;
            });
            if (Boolean.TRUE.equals(saved)) {
                settled(interviewKey);
            }
        } catch (RuntimeException e) {
            log.warn("AI 리포트를 만들지 못했습니다 interviewId={} : {}", interviewKey, e.toString());
            final String reason = e.getMessage() == null || e.getMessage().isEmpty() ? "리포트를 만들지 못했습니다." : e.getMessage();
            Boolean ended = tx.execute(status -> {
                ExpInterviewReport r = reportRepository.findById(interviewKey).orElse(null);
                return Boolean.valueOf(mine(r, claimedAt) && fail(r, reason, Times.now()));
            });
            if (Boolean.TRUE.equals(ended)) {
                settled(interviewKey);
            }
        } finally {
            working.remove(token);
        }
    }

    /** 한 시도의 이름: 면접 키와 가져간 때. 다시 받아 적은 말이 와서 새 시도가 가져가면 앞 시도와 이름이 다르다. */
    public static String token(String interviewKey, LocalDateTime claimedAt) {
        return interviewKey + "@" + claimedAt;
    }

    /**
     * 이 시도가 아직 그 줄의 주인인가: RUNNING 이고 마지막으로 가져간 때가 이 시도가 가져간 때다. 앞 시도가 Agent 를 기다리는 동안 다시 받아 적은 말이 와서
     * 새 시도가 가져갔으면, 늦게 끝난 앞 시도(받아 적은 말 LIVE)가 새 시도의 결과(REFINED)를 덮지 않게 한다.
     */
    private static boolean mine(ExpInterviewReport r, LocalDateTime claimedAt) {
        return r != null && ExpInterviewReport.RUNNING.equals(r.getReportStatus()) && claimedAt.equals(r.getLastAttemptedAt());
    }

    /** 오류를 적는다. 끝났으면(FAILED. 더 시도하지 않는다) true, 다시 시도를 기다리면 false. */
    private boolean fail(ExpInterviewReport r, String reason, LocalDateTime now) {
        int attempts = r.getAttemptCount() == null ? 0 : r.getAttemptCount().intValue();
        boolean retry = attempts < maxAttempts;
        if (retry) {
            r.setReportStatus(ExpInterviewReport.RETRY);
            r.setNextAttemptAt(now.plusSeconds(retrySeconds));
        } else {
            r.setReportStatus(ExpInterviewReport.FAILED);
            r.setNextAttemptAt(null);
        }
        r.setFailureReason(cut(reason, 1000));
        r.touch(SYSTEM, now);
        reportRepository.save(r);
        return !retry;
    }

    /** Agent 에 보내는 리포트 요청(API 명세 4.3). 지원자의 이름 · 블라인드 항목은 넣지 않는다. */
    AgentDtos.ReportRequest request(ExpRoomAccess.Interview iv, ExpInterviewSession room, boolean refined) {
        AgentDtos.ReportRequest request = new AgentDtos.ReportRequest();
        request.setTrack(Track.EXPERIENCED);
        request.setDetail(ReportDetail.of(Track.EXPERIENCED));
        request.setBasis(refined ? ReportBasis.REFINED : ReportBasis.LIVE);
        request.setInterviewType(ExpQuestions.interviewType(iv.agent == null ? iv.schedule.getInterviewKindCode() : iv.agent.getInterviewType()));
        request.setJobTitle(iv.agent == null ? "" : iv.agent.getName());
        request.setJdText("");
        List<AgentDtos.TranscriptLine> lines = new ArrayList<AgentDtos.TranscriptLine>();
        String source = refined ? ExpInterviewUtterance.POST : ExpInterviewUtterance.LIVE;
        for (ExpInterviewUtterance u : utteranceRepository.findByInterviewSessionIdAndTranscriptSourceAndDeletedFalseOrderBySequenceNumberAsc(room.getId(), source)) {
            String text = u.getRefinedText() != null && !u.getRefinedText().isEmpty() ? u.getRefinedText() : u.getRawText();
            lines.add(new AgentDtos.TranscriptLine(u.getSequenceNumber().intValue(), u.getSpeaker(), text == null ? "" : text));
        }
        request.setTranscript(lines);
        request.setBriefingSummary(summaryOf(iv));
        request.setCheckPoints(checkPointsOf(iv));
        if (iv.agent != null) {
            // 관리자가 정한 리포트 작성대로 쓰게 한다(2026-12-25). 고친 사람의 이름이 든 ReportDto 를 그대로 싣지 않는다
            AgentConfigDtos.ReportDto setting = reportSettings.get(iv.agent.getId());
            request.setReportSetting(new AgentConfigDtos.ReportDefaultDto(setting.getItems(), setting.getInclude(), setting.getPrompt()));
            request.setApplicantDetailType(ExpTypes.toAgent(iv.agent.getApplicantType()));
        }
        request.setAskedQuestions(roomQuestions.asked(iv, room));
        return request;
    }

    /**
     * 그 면접에서 쓸 지원자 요약 { headline, keyPoints[] }(없으면 빈 것). 면접 뒤 리포트와 면접 방(꼬리 질문 추천의 지원자 요약)이 함께 쓴다.
     * 2026-12-24 앞에 만든 사전 리포트면 공통 요약 그대로다. 새 Agent 로 만든 것이면 공통 줄에 내용이 없으므로 그 면접 종류의 핵심 이력에서 옮긴다:
     * 첫 이력의 제목이 한 줄 평, 이력마다 "제목: 요약" 한 줄.
     */
    public JsonNode summaryOf(ExpRoomAccess.Interview iv) {
        List<String> applicant = Collections.singletonList(iv.schedule.getApplicantNumber());
        for (ExpPreInterviewReport p : preReportRepository.findByApplicantNumberInAndDeletedFalse(applicant)) {
            if (p.isCurrent() && p.getContent() != null && p.getContent().isObject() && p.getContent().size() > 0) {
                return p.getContent();
            }
        }
        com.fasterxml.jackson.databind.node.ObjectNode out = Json.object();
        for (ExpKindReport k : kindReportRepository.findByApplicantNumberInAndDeletedFalse(applicant)) {
            if (iv.agent == null || !k.isCurrent() || !iv.agent.getId().equals(k.getAgentId()) || k.getCareerSummary() == null
                    || !k.getCareerSummary().isArray()) {
                continue;
            }
            com.fasterxml.jackson.databind.node.ArrayNode points = out.putArray("keyPoints");
            for (JsonNode c : k.getCareerSummary()) {
                String title = c.path("title").asText("").trim();
                String summary = c.path("summary").asText("").trim();
                if (!out.has("headline")) {
                    out.put("headline", title);
                }
                points.add(title.isEmpty() || summary.isEmpty() ? title + summary : title + ": " + summary);
            }
            return out;
        }
        return out;
    }

    /** 면접 전에 만든 그 면접 종류의 확인할 점(지금 쓰는 면접 종류별 리포트의 것. 없으면 빈 목록). 면접 뒤 리포트와 면접 방(방 정보)이 함께 쓴다. */
    public List<AgentDtos.CheckPointPart> checkPointsOf(ExpRoomAccess.Interview iv) {
        List<AgentDtos.CheckPointPart> out = new ArrayList<AgentDtos.CheckPointPart>();
        if (iv.agent == null) {
            return out;
        }
        for (ExpKindReport k : kindReportRepository.findByApplicantNumberInAndDeletedFalse(Collections.singletonList(iv.schedule.getApplicantNumber()))) {
            if (!k.isCurrent() || !iv.agent.getId().equals(k.getAgentId())) {
                continue;
            }
            for (ExpCheckPoint c : ExpCheckPoint.of(k)) {
                if (c.getTitle() != null) {
                    out.add(new AgentDtos.CheckPointPart(c.getQuestionTypeName(), c.getTitle(), c.getContent()));
                }
            }
        }
        return out;
    }

    private static String cut(String s, int max) {
        return s == null || s.isEmpty() ? null : s.length() <= max ? s : s.substring(0, max);
    }
}
