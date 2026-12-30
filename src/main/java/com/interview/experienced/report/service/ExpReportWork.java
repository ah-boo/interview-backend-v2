package com.interview.experienced.report.service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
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

import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.agent.AgentClient;
import com.interview.agent.AgentException;
import com.interview.agent.dto.AgentDtos;
import com.interview.agent.dto.AgentLookupDtos;
import com.interview.agentconfig.dto.Track;
import com.interview.agentconfig.entity.AuditedRow;
import com.interview.agentconfig.service.ReportSettingService;
import com.interview.common.JobConfig;
import com.interview.common.Times;
import com.interview.common.json.Json;
import com.interview.experienced.generation.dto.ExpCheckPoint;
import com.interview.experienced.generation.entity.ExpKindReport;
import com.interview.experienced.generation.repository.ExpKindReportRepository;
import com.interview.experienced.generation.service.ExpAutoGeneration;
import com.interview.experienced.report.entity.ExpInterviewReport;
import com.interview.experienced.report.repository.ExpInterviewReportRepository;
import com.interview.experienced.room.entity.ExpInterviewSession;
import com.interview.experienced.room.entity.ExpInterviewUtterance;
import com.interview.experienced.room.repository.ExpInterviewSessionRepository;
import com.interview.experienced.room.repository.ExpInterviewUtteranceRepository;
import com.interview.experienced.room.service.ExpRoomAccess;

/**
 * 경력 면접 뒤의 AI 리포트(2026-12-06. 새 표 `ITV_EXP_INTV_RPT` 가 원본이다. 옛 AI 작업 표 · 리포트 표를 쓰지 않는다).
 * <ul>
 * <li>방을 끝내면 리포트 줄을 PENDING 으로 넣는다. 실시간 기능을 쓰지 않는 면접은 SKIPPED(까닭 NO_AGENT · AGENT_OFF · LIVE_OFF).</li>
 * <li>가져가기는 조건을 단 고치기다(새 DB 구상 2절 11번): PENDING · 기다림이 지난 RETRY → RUNNING. 바뀐 줄이 1이면 이 서버가 한다.</li>
 * <li>Agent 에 면접 키만 보내 리포트를 시킨다(API 명세 18.6). Agent 가 전체 음성을 다시 받아 적고, 이 서버의 조회를 읽어 만든다. 끝날 때까지 기다린다.
 * 받은 대화는 다시 받아 적은 말(POST)로, 리포트는 우리 모양으로 옮겨({@link #contentOf}) 한 트랜잭션에 저장한다.</li>
 * <li>실패하면 max-attempts 번까지 retry-seconds 뒤에 다시 하고, 다 실패하면 FAILED. RUNNING 인 채 stale-minutes 가 지난 줄은 멈춘 것으로 보고 실패로 친다.
 * 면접 음성이 없거나 말이 없으면 다시 해도 같으므로 바로 FAILED.
 * 이 서버가 지금 만들고 있는 시도는 시간이 지나도 멈춘 것으로 보지 않는다(2026-12-22. Agent 를 기다리는 시간 report-seconds 가 stale-minutes 보다 길다).</li>
 * <li>리포트가 저장되면 면접위원마다 메일 줄을 넣는다({@link ExpMailWork}. 메일 설정이 켜져 있을 때).</li>
 * <li>리포트 작업이 끝나면(성공 · 끝내 실패 · 만들지 않음) 기술면접을 기다리던 HR면접의 면접 종류별 리포트 · 질문을 만들기 시작한다
 * ({@link ExpAutoGeneration#previousInterviewSettled}. 2026-12-21. API 명세 11.3). 다시 시도를 기다리는 동안에는 시작하지 않는다.</li>
 * </ul>
 * AI 참고 평가(옛 기능)는 하지 않는다. 합격 여부는 AI 가 정하지 않는다.
 */
@Component
public class ExpReportWork {

    private static final Logger log = LoggerFactory.getLogger(ExpReportWork.class);
    private static final String SYSTEM = AuditedRow.SYSTEM;
    /** AI 리포트의 지시문 판. Agent 의 리포트 지시문을 바꾸면 올린다(2026-12-15). v5(2026-12-30): 원본 Agent 의 리포트(총평 없이 항목별 서술과 확인 결과) */
    static final String PROMPT_REPORT = "interview-report-v5";

    /** 받아 적은 말 한 줄의 최대 글자 수(ITV_EXP_INTV_UTTR.RAW_TXT). */
    private static final int TEXT_MAX = 1000;

    private final ExpInterviewReportRepository reportRepository;
    private final ExpInterviewSessionRepository sessionRepository;
    private final ExpInterviewUtteranceRepository utteranceRepository;
    private final ExpKindReportRepository kindReportRepository;
    private final ExpRoomAccess access;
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
            ExpInterviewUtteranceRepository utteranceRepository,
            ExpKindReportRepository kindReportRepository, ExpRoomAccess access,
            ReportSettingService reportSettings,
            ExpMailWork mailWork, @Lazy ExpAutoGeneration autoGeneration, AgentClient agentClient,
            @Qualifier(JobConfig.EXECUTOR) Executor executor,
            PlatformTransactionManager transactionManager,
            @Value("${app.experienced.report.max-attempts:3}") int maxAttempts,
            @Value("${app.experienced.report.retry-seconds:300}") int retrySeconds,
            @Value("${app.experienced.report.stale-minutes:30}") int staleMinutes) {
        this.reportRepository = reportRepository;
        this.sessionRepository = sessionRepository;
        this.utteranceRepository = utteranceRepository;
        this.kindReportRepository = kindReportRepository;
        this.access = access;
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
                    return Boolean.valueOf(fail(row, "리포트를 만들던 서버가 멈췄습니다.", true, now));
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
            final String roomId = room.getId();
            final AgentDtos.EvaluationReport made = agentClient.createReport(interviewKey);
            final ObjectNode content = contentOf(iv, made);
            Boolean saved = tx.execute(status -> {
                access.lock(interviewKey); // 늦게 온 실시간 전사 저장과 겹치지 않게
                if (!mine(reportRepository.findById(interviewKey).orElse(null), claimedAt)) {
                    return Boolean.FALSE; // 그 사이 다른 시도가 가져갔다: 그 시도의 결과를 남긴다
                }
                LocalDateTime now = Times.now();
                saveDialogue(roomId, made.getDialogue(), now);
                ExpInterviewReport r = reportRepository.findById(interviewKey).orElse(null);
                r.setReportStatus(ExpInterviewReport.SUCCEEDED);
                r.setContent(content);
                r.setAiModelName(null); // Agent 는 모델 이름을 알려 주지 않는다
                r.setPromptVersion(PROMPT_REPORT);
                r.setGeneratedAt(now);
                r.setFailureReason(null);
                r.setNextAttemptAt(null);
                r.touch(SYSTEM, now);
                reportRepository.save(r);
                mailWork.request(interviewKey);
                return Boolean.TRUE;
            });
            if (Boolean.TRUE.equals(saved)) {
                settled(interviewKey);
            }
        } catch (RuntimeException e) {
            log.warn("AI 리포트를 만들지 못했습니다 interviewId={} : {}", interviewKey, e.toString());
            final String reason = e.getMessage() == null || e.getMessage().isEmpty() ? "리포트를 만들지 못했습니다." : e.getMessage();
            final String code = e instanceof AgentException ? ((AgentException) e).getCode() : null;
            final boolean retryable = !AgentException.AUDIO_NOT_FOUND.equals(code) && !AgentException.EMPTY_TRANSCRIPT.equals(code);
            Boolean ended = tx.execute(status -> {
                ExpInterviewReport r = reportRepository.findById(interviewKey).orElse(null);
                return Boolean.valueOf(mine(r, claimedAt) && fail(r, reason, retryable, Times.now()));
            });
            if (Boolean.TRUE.equals(ended)) {
                settled(interviewKey);
            }
        } finally {
            working.remove(token);
        }
    }

    /** 한 시도의 이름: 면접 키와 가져간 때. */
    public static String token(String interviewKey, LocalDateTime claimedAt) {
        return interviewKey + "@" + claimedAt;
    }

    /**
     * 이 시도가 아직 그 줄의 주인인가: RUNNING 이고 마지막으로 가져간 때가 이 시도가 가져간 때다. 늦게 끝난 앞 시도가 새 시도의 결과를 덮지 않게 한다.
     */
    private static boolean mine(ExpInterviewReport r, LocalDateTime claimedAt) {
        return r != null && ExpInterviewReport.RUNNING.equals(r.getReportStatus()) && claimedAt.equals(r.getLastAttemptedAt());
    }

    /** 오류를 적는다. 끝났으면(FAILED. 더 시도하지 않는다) true, 다시 시도를 기다리면 false. */
    private boolean fail(ExpInterviewReport r, String reason, boolean retryable, LocalDateTime now) {
        int attempts = r.getAttemptCount() == null ? 0 : r.getAttemptCount().intValue();
        boolean retry = retryable && attempts < maxAttempts;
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

    /**
     * Agent 의 리포트를 우리가 저장하는 모양으로 옮긴다: 항목별 서술 → competencies, 확인 결과 → checkResults(질문 유형 이름은 사전 리포트의 확인할 점에서).
     * 총평(headline · overallComment)은 Agent 가 쓰지 않는다. 강점 · 우려(HR면접의 "앞선 기술면접 결과"가 읽는다)는 항목마다의 잘한 점 · 미흡한 점이다.
     */
    ObjectNode contentOf(ExpRoomAccess.Interview iv, AgentDtos.EvaluationReport made) {
        Map<String, String> criteria = new HashMap<String, String>();
        Map<String, String> typeNames = new HashMap<String, String>();
        if (iv.agent != null) {
            AgentLookupDtos.ReportGuideline guideline = reportSettings.lookup(Track.EXPERIENCED, iv.agent.getApplicantType(), iv.agent.getInterviewType());
            for (AgentLookupDtos.ReportItem item : guideline == null ? Collections.<AgentLookupDtos.ReportItem>emptyList() : guideline.getItems()) {
                criteria.put(item.getName(), item.getCriteria());
            }
            for (ExpKindReport k : kindReportRepository.findByApplicantNumberInAndDeletedFalse(Collections.singletonList(iv.schedule.getApplicantNumber()))) {
                for (ExpCheckPoint c : k.isCurrent() && iv.agent.getId().equals(k.getAgentId()) ? ExpCheckPoint.of(k) : Collections.<ExpCheckPoint>emptyList()) {
                    typeNames.put(c.getTitle(), c.getQuestionTypeName());
                }
            }
        }
        ObjectNode out = Json.object();
        ArrayNode competencies = out.putArray("competencies");
        ArrayNode strengths = out.putArray("strengths");
        ArrayNode concerns = out.putArray("concerns");
        for (AgentDtos.ReportSection s : made.getSections()) {
            ObjectNode o = competencies.addObject();
            o.put("name", text(s.getItemName()));
            o.put("description", text(criteria.get(s.getItemName())));
            o.put("assessment", text(s.getStrengths()));
            o.put("weakness", text(s.getWeaknesses()));
            o.put("undetermined", text(s.getUndetermined()));
            ArrayNode evidence = o.putArray("evidence");
            for (String quote : s.getQuotes() == null ? Collections.<String>emptyList() : s.getQuotes()) {
                evidence.add(quote);
            }
            if (!text(s.getStrengths()).isEmpty()) {
                strengths.add(text(s.getItemName()) + ": " + s.getStrengths());
            }
            if (!text(s.getWeaknesses()).isEmpty()) {
                concerns.add(text(s.getItemName()) + ": " + s.getWeaknesses());
            }
        }
        ArrayNode checks = out.putArray("checkResults");
        for (AgentDtos.VerificationResult v : made.getVerificationResults() == null
                ? Collections.<AgentDtos.VerificationResult>emptyList() : made.getVerificationResults()) {
            ObjectNode o = checks.addObject();
            o.put("title", text(v.getIssue()));
            o.put("questionTypeName", text(typeNames.get(v.getIssue())));
            o.put("status", text(v.getStatus()));
            o.put("finding", "");
            o.put("quote", text(v.getQuote()));
        }
        return out;
    }

    /** 다시 받아 적은 대화로 그 방의 POST 줄을 통째로 바꾼다. 한 차례의 말이 칸(1,000자)보다 길면 자르지 않고 같은 화자의 여러 줄로 나눈다. */
    private void saveDialogue(String roomId, List<AgentDtos.DialogueTurn> dialogue, LocalDateTime now) {
        List<ExpInterviewUtterance> rows = new ArrayList<ExpInterviewUtterance>();
        for (AgentDtos.DialogueTurn turn : dialogue == null ? Collections.<AgentDtos.DialogueTurn>emptyList() : dialogue) {
            String rest = text(turn.getText()).trim();
            while (!rest.isEmpty()) {
                int end = splitAt(rest);
                ExpInterviewUtterance u = new ExpInterviewUtterance();
                u.setInterviewSessionId(roomId);
                u.setTranscriptSource(ExpInterviewUtterance.POST);
                u.setSequenceNumber(Integer.valueOf(rows.size() + 1));
                u.setSpeaker("INTERVIEWER".equals(turn.getSpeaker()) || "CANDIDATE".equals(turn.getSpeaker()) ? turn.getSpeaker() : "UNKNOWN");
                u.setSpeakerMethod("LLM");
                u.setRawText(rest.substring(0, end).trim());
                u.stamp(SYSTEM, now);
                rows.add(u);
                rest = rest.substring(end).trim();
            }
        }
        if (rows.isEmpty()) {
            return; // 받은 대화가 없으면 면접 중에 받아 적은 말을 그대로 쓴다
        }
        utteranceRepository.deleteBySessionAndSource(roomId, ExpInterviewUtterance.POST);
        utteranceRepository.saveAll(rows);
        ExpInterviewSession room = access.requireRoom(roomId);
        room.setSpeechRecognitionModelName("unknown"); // 비어 있지 않으면 "다시 받아 적은 방"이다. Agent 는 음성 인식 모델 이름을 알려 주지 않는다
        room.touch(SYSTEM, now);
        sessionRepository.save(room);
    }

    /** 한 줄에 넣을 끝: 1,000자 안이면 전부, 아니면 그 안의 마지막 띄어쓰기(없으면 1,000자). */
    private static int splitAt(String s) {
        if (s.length() <= TEXT_MAX) {
            return s.length();
        }
        int space = s.lastIndexOf(' ', TEXT_MAX);
        return space > 0 ? space : TEXT_MAX;
    }

    private static String text(String value) {
        return value == null ? "" : value;
    }

    private static String cut(String s, int max) {
        return s == null || s.isEmpty() ? null : s.length() <= max ? s : s.substring(0, max);
    }
}
