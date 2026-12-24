package com.interview.experienced.generation.service;

import static com.interview.experienced.common.service.ExpStore.s;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.agent.AgentClient;
import com.interview.agent.dto.AgentDtos;
import com.interview.agent.dto.NewGradAgentDtos;
import com.interview.agentconfig.dto.AgentConfigDtos;
import com.interview.agentconfig.dto.InterviewType;
import com.interview.agentconfig.dto.Track;
import com.interview.agentconfig.entity.AuditedRow;
import com.interview.agentconfig.service.AgentConfigService;
import com.interview.agentconfig.service.QuestionPrepService;
import com.interview.briefing.BriefingProperties;
import com.interview.common.Chunks;
import com.interview.common.TextLines;
import com.interview.common.Times;
import com.interview.common.json.Json;
import com.interview.experienced.attachment.entity.ExpAttachment;
import com.interview.experienced.attachment.repository.ExpAttachmentRepository;
import com.interview.experienced.common.service.ExpStore;
import com.interview.experienced.common.service.ExpTypes;
import com.interview.experienced.common.service.ExperiencedProperties;
import com.interview.experienced.generation.dto.ExpCheckPoint;
import com.interview.experienced.generation.entity.ExpKindReport;
import com.interview.experienced.generation.entity.ExpPreInterviewReport;
import com.interview.experienced.generation.entity.ExpPreInterviewReportAttachment;
import com.interview.experienced.generation.entity.ExpQuestion;
import com.interview.experienced.generation.entity.ExpQuestionSet;
import com.interview.experienced.generation.repository.ExpKindReportRepository;
import com.interview.experienced.generation.repository.ExpPreInterviewReportAttachmentRepository;
import com.interview.experienced.generation.repository.ExpPreInterviewReportRepository;
import com.interview.experienced.generation.repository.ExpQuestionRepository;
import com.interview.experienced.generation.repository.ExpQuestionSetRepository;
import com.interview.experienced.schedule.repository.ExpInterviewScheduleRepository;
import com.interview.persona.entity.Persona;
import com.interview.persona.service.PersonaParts;
import com.interview.persona.service.PersonaService;

/**
 * 경력 지원자의 사전 리포트와 질문을 만든다(`docs/db-v2/20261204/experienced-db.md` 2절 9번 · 3.13 ~ 3.16절. 신입의 NewGradGeneration 과 같은 방식).
 * - 시작: 줄을 "만드는 중"으로 넣고, 트랜잭션이 끝나면 다른 스레드에서 Agent 를 부른다({@link ExpGenerationRunner}).
 * - 사전 리포트가 먼저다: 그 지원자의 사전 리포트가 만드는 중 · 다시 시도 기다림이면 기본 질문 묶음은 기다렸다가 리포트가 끝나면(성공 · 실패) 돈다.
 * - 사전 리포트를 만들 때 그때의 첨부파일을 "사전 리포트 × 첨부파일" 줄로 남긴다(쓴 파일은 USED 와 추출 회차, 못 쓴 파일은 그 까닭).
 * - 결과: 질문 줄을 한꺼번에 넣고 그 줄을 "지금 쓰는 줄"로 바꾼다(앞의 지금 쓰는 줄은 지난 줄이 된다).
 * - 오류(Agent 가 응답하지 않음 · 시간 초과 · 질문을 하나도 못 만듦): 시도 횟수가 남았으면 다시 시도 기다림, 아니면 실패. 다시 시도는 같은 줄을 고친다.
 * - 면접 방은 이 표의 질문 묶음을 바로 읽는다(ExpRoomQuestions).
 * Agent 호출은 트랜잭션 밖에서 한다. 저장만 짧은 트랜잭션으로 한다. Agent 로 가는 값에 이름 · 지원자ID 는 넣지 않는다.
 * 2026-12-15(사용자 결정: 경력도 신입과 같은 구조): 만드는 순서는 ① 사전 리포트(공통 부분) → ② 면접 종류별 리포트({@link ExpKindReport}: 그 면접 종류의
 * 질문 유형마다 요약 한 칸 + 확인할 점 하나) → ③ 질문 묶음(저장된 확인할 점 하나에서 질문 하나)이다. ②는 ①이, ③은 ①과 그 면접 종류의 ②가 끝난 뒤
 * (성공 · 실패) 돈다. ②가 끝내 실패하면 질문은 확인할 점 없이 앞의 방식으로 만든다.
 * 2026-12-21(사용자 결정: HR면접은 기술면접 뒤에): HR면접(HR)의 ② · ③ 요청에는 그 지원자의 끝난 기술면접(TECH)의 AI 리포트를
 * previousInterviews 로 싣는다({@link ExpPreviousInterviews}). 언제 만들기 시작하는지(기다림)는 {@link ExpAutoGeneration} 이 정한다.
 * 2026-12-24(새 Agent 이식 4단계. API 명세 18.5): ①은 AI 를 부르지 않고 상태와 그때의 첨부파일만 적는다. ②가 면접 종류마다 새 Agent 의
 * /experienced/pre_report 를 불러 핵심 이력 · 검증해야 할 내용을 받는다(지원자 자료는 Agent 가 이 서버의 조회로 읽어 간다. HR면접이 보는 기술면접의
 * 결과도 그 조회의 프로필에 실린다: {@link ExpAgentLookup}). ③은 아직 옛 경로다: 검증해야 할 내용을 확인할 점으로 옮겨 보낸다({@link ExpCheckPoint}).
 * 첨부파일에서 제대로 뽑은 글(OK)은 프로필의 「첨부파일.내용」으로 Agent 에 간다(2026-12-23 사용자 결정). 글 속의 이름 · 학교명 · 연락처는 가린다({@link com.interview.agentconfig.service.ProfileMask}).
 */
@Component
public class ExpGeneration {

    private static final Logger log = LoggerFactory.getLogger(ExpGeneration.class);
    private static final List<String> QUESTIONS_ONLY = Collections.singletonList("QUESTIONS");
    /** 지시문 판(prompt_version). 서버가 정한 글자다(Agent 가 돌려주지 않는다). 신입과 같은 글자. 공통 줄은 AI 를 부르지 않아 비운다(2026-12-24). */
    public static final String PROMPT_KIND = "new-agent-report-v1"; // 앞: kind-report-v6(질문 유형마다 요약 한 칸 + 확인할 점 하나. 옛 Agent 의 /internal/v1/briefings)
    public static final String PROMPT_QUESTIONS = "questions-v4"; // v4(2026-12-21): HR면접의 질문이 앞 면접(기술면접)의 결과를 본다. v3(2026-12-18): 확인할 점에서 만드는 질문도 직무 기술서(JD)를 본다. v2(2026-12-16): 지원자 프로필 이름표 · 시스템 계산
    /** 페르소나 묶음(말투만 바꾸기, 2026-12-15). */
    static final String PROMPT_RESTYLE = "restyle-v1";
    /** 새 Agent 가 만든 질문 · 질문 스타일별 판(API 명세 18.5 pre_questions. 2026-12-24). 고른 질문만 다시 만든 묶음은 아직 PROMPT_QUESTIONS 다. */
    public static final String PROMPT_NEW_QUESTIONS = "new-agent-questions-v1";

    private final ExpPreInterviewReportRepository reportRepository;
    private final ExpPreInterviewReportAttachmentRepository reportFileRepository;
    private final ExpQuestionSetRepository setRepository;
    private final ExpQuestionRepository questionRepository;
    private final ExpKindReportRepository kindRepository;
    private final ExpAttachmentRepository attachmentRepository;
    private final ExpInterviewScheduleRepository scheduleRepository;
    private final ExpStore store;
    private final AgentConfigService agentConfigService;
    private final QuestionPrepService questionPrepService;
    private final PersonaService personaService;
    private final AgentClient agentClient;
    private final ExperiencedProperties props;
    private final BriefingProperties briefingProps;
    private final ExpGenerationRunner runner;
    private final ExpAutoGeneration autoGeneration;
    private final ExpJobDescriptions jobDescriptions;
    private final ExpPreviousInterviews previousInterviews;
    private final TransactionTemplate tx;
    /** 이 서버에서 지금 Agent 를 부르고 있는 줄(같은 줄을 두 번 돌리지 않게). */
    private final Set<String> working = ConcurrentHashMap.newKeySet();
    /** 고른 질문만 다시 만드는 묶음(범위 SELECTED)의 고른 질문 ID. 요청 안에서 만드는 동안만 둔다. */
    private final Map<String, Set<String>> selections = new ConcurrentHashMap<String, Set<String>>();
    /** 고른 예상 꼬리질문만 다시 만든 결과(2026-12-09): 묶음 → (바탕의 질문 ID → 새 꼬리질문 글). 저장할 때 쓰고 끝나면 지운다. */
    private final Map<String, Map<String, List<String>>> followUpResults = new ConcurrentHashMap<String, Map<String, List<String>>>();

    ExpGeneration(ExpPreInterviewReportRepository reportRepository, ExpPreInterviewReportAttachmentRepository reportFileRepository,
            ExpQuestionSetRepository setRepository, ExpQuestionRepository questionRepository, ExpKindReportRepository kindRepository,
            ExpAttachmentRepository attachmentRepository,
            ExpInterviewScheduleRepository scheduleRepository, ExpStore store, AgentConfigService agentConfigService,
            QuestionPrepService questionPrepService, PersonaService personaService, AgentClient agentClient, ExperiencedProperties props,
            BriefingProperties briefingProps,
            @Lazy ExpGenerationRunner runner, @Lazy ExpAutoGeneration autoGeneration, PlatformTransactionManager transactionManager,
            ExpJobDescriptions jobDescriptions, ExpPreviousInterviews previousInterviews) {
        this.reportRepository = reportRepository;
        this.reportFileRepository = reportFileRepository;
        this.setRepository = setRepository;
        this.questionRepository = questionRepository;
        this.kindRepository = kindRepository;
        this.attachmentRepository = attachmentRepository;
        this.scheduleRepository = scheduleRepository;
        this.store = store;
        this.agentConfigService = agentConfigService;
        this.questionPrepService = questionPrepService;
        this.personaService = personaService;
        this.agentClient = agentClient;
        this.props = props;
        this.briefingProps = briefingProps;
        this.runner = runner;
        this.autoGeneration = autoGeneration;
        this.jobDescriptions = jobDescriptions;
        this.previousInterviews = previousInterviews;
        this.tx = new TransactionTemplate(transactionManager);
    }

    // ---- 시작 ----

    /**
     * 사전 리포트 만들기를 시작한다(부르는 쪽의 트랜잭션 안에서). 만드는 중 · 다시 시도 기다림인 줄이 있는지는 부르는 쪽이 먼저 본다.
     * who: 누른 사람의 사번(작업이면 SYSTEM), cause: FIRST · ATTACHMENT_CHANGED · MANUAL · PREVIOUS_INTERVIEW(기술면접이 끝나 HR면접 것을 다시 만든다. 2026-12-21).
     */
    ExpPreInterviewReport startReport(String applicantId, String who, String cause) {
        return startReport(applicantId, who, cause, Collections.<String>emptyList());
    }

    /**
     * 사전 리포트와 그 에이전트들의 면접 종류별 리포트를 함께 다시 만든다(2026-12-15. 관리자의 "사전 리포트만 다시 만들기"). 질문은 그대로다.
     * 면접 종류별 리포트는 공통 부분이 끝난 뒤 돈다.
     */
    ExpPreInterviewReport startReport(String applicantId, String who, String cause, List<String> agentIds) {
        LocalDateTime now = Times.now();
        final List<String> kindIds = new ArrayList<String>();
        for (String agentId : agentIds) {
            kindIds.add(newKind(applicantId, agentId, cause, who, now).getId());
        }
        ExpPreInterviewReport report = new ExpPreInterviewReport();
        report.setApplicantNumber(applicantId);
        report.setCreationCause(cause);
        report.setLastAttemptedAt(now);
        report.stamp(who, now);
        report = reportRepository.save(report);
        final String reportId = report.getId();
        afterCommit(new Runnable() {
            @Override
            public void run() {
                kickReport(reportId);
                for (String id : kindIds) {
                    kickKind(id);
                }
            }
        });
        return report;
    }

    /**
     * 기본 질문 묶음 만들기를 시작한다(부르는 쪽의 트랜잭션 안에서). 그 지원자의 사전 리포트가 없으면(지금 쓰는 것도 만드는 중인 것도) 리포트도 함께 시작한다.
     * 같은 (지원자, 에이전트)에 만드는 중 · 다시 시도 기다림인 묶음이 있는지는 부르는 쪽이 먼저 본다.
     */
    ExpQuestionSet startDefault(String applicantId, AgentConfigDtos.AgentDto agent, String who, String cause) {
        return startDefault(applicantId, agent, who, cause, false);
    }

    /**
     * renewKind(2026-12-18. 면접 종류를 골라 "모두 다시 만들기"): 그 면접 종류의 리포트가 쓸 수 있어도 새로 만들고, 질문은 새 리포트로 만든다
     * (질문 묶음은 만드는 중인 리포트를 기다린다). 공통 부분은 앞과 같다: 없을 때만 만든다.
     */
    ExpQuestionSet startDefault(String applicantId, AgentConfigDtos.AgentDto agent, String who, String cause, boolean renewKind) {
        LocalDateTime now = Times.now();
        ExpQuestionSet set = setRepository.save(newSet(applicantId, agent, who, cause, now));
        boolean any = false;
        boolean usable = false;
        boolean renewing = false;
        String currentReportId = null;
        for (ExpPreInterviewReport r : reportRepository.findByApplicantNumberInAndDeletedFalse(Collections.singletonList(applicantId))) {
            any = true;
            usable = usable || r.isInFlight() || r.isCurrent();
            renewing = renewing || r.isInFlight();
            if (r.isCurrent()) {
                currentReportId = r.getId();
            }
        }
        if (!usable) {
            startReport(applicantId, who, any ? cause : ExpQuestionSet.CAUSE_FIRST);
            renewing = true;
        }
        // 공통 부분을 새로 만드는 중이면(처음 · 다시 추출 · 사전 리포트만 다시 만들기) 그것을 보고 만드는 면접 종류별 리포트도 새로 만든다(2026-12-15)
        // 첨부파일이 바뀌어 다시 만들 때는 앞의 사전 리포트로 만든 면접 종류별 리포트도 쓰지 않는다(2026-12-16)
        ExpKindReport kind = ensureKind(applicantId, agent.getId(), renewing || renewKind,
                ExpQuestionSet.CAUSE_ATTACHMENT_CHANGED.equals(cause) ? currentReportId : null, cause, who, now);
        final String setId = set.getId();
        final String kindId = kind == null ? null : kind.getId();
        afterCommit(new Runnable() {
            @Override
            public void run() {
                if (kindId != null) {
                    kickKind(kindId);
                }
                kickSet(setId);
            }
        });
        return set;
    }

    private ExpKindReport newKind(String applicantId, String agentId, String cause, String who, LocalDateTime now) {
        ExpKindReport kind = new ExpKindReport();
        kind.setApplicantNumber(applicantId);
        kind.setAgentId(agentId);
        kind.setCreationCause(cause);
        kind.setLastAttemptedAt(now);
        kind.stamp(who, now);
        return kindRepository.save(kind);
    }

    /**
     * 그 지원자 × 면접 종류의 리포트가 필요하면 만들기를 시작한다: 만드는 중인 것도 지금 쓰는 것도 없거나, 공통 부분을 새로 만드는 중일 때(commonRenewing),
     * 지금 것이 madeFrom(비어 있지 않으면) 말고 다른 사전 리포트로 만든 것일 때.
     * 새로 시작했으면 그 줄, 아니면 null. 질문만 다시 만들 때는 지금 것을 그대로 쓴다.
     */
    private ExpKindReport ensureKind(String applicantId, String agentId, boolean commonRenewing, String madeFrom, String cause, String who, LocalDateTime now) {
        ExpKindReport current = null;
        for (ExpKindReport k : kindRepository.findByApplicantNumberInAndDeletedFalse(Collections.singletonList(applicantId))) {
            if (!agentId.equals(k.getAgentId())) {
                continue;
            }
            if (k.isInFlight()) {
                return null;
            }
            if (k.isCurrent()) {
                current = k;
            }
        }
        if (current != null && !commonRenewing && (madeFrom == null || madeFrom.equals(current.getPreInterviewReportId()))) {
            return null;
        }
        return newKind(applicantId, agentId, current == null ? ExpQuestionSet.CAUSE_FIRST : cause, who, now);
    }

    private static ExpQuestionSet newSet(String applicantId, AgentConfigDtos.AgentDto agent, String who, String cause, LocalDateTime now) {
        ExpQuestionSet set = new ExpQuestionSet();
        set.setApplicantNumber(applicantId);
        set.setAgentId(agent.getId());
        set.setTargetQuestionCount(Integer.valueOf(Math.max(1, Math.min(10, agent.getMaxQuestions()))));
        set.setCreationCause(cause);
        set.setLastAttemptedAt(now);
        set.stamp(who, now);
        return set;
    }

    /** 다른 스레드에 맡긴다. 이미 맡겼거나 돌고 있으면 아무것도 하지 않는다. 스레드풀이 받지 못하면 줄은 그대로 남고, 멈춘 줄 확인이 다시 돌린다. */
    private void kickReport(String reportId) {
        if (!working.add(reportId)) {
            return;
        }
        try {
            runner.runReport(reportId);
        } catch (RuntimeException e) {
            working.remove(reportId);
            log.warn("경력 사전 리포트 만들기를 맡기지 못했습니다(대기열이 가득 찼습니다): {}", reportId, e);
        }
    }

    private void kickKind(String kindId) {
        if (!working.add(kindId)) {
            return;
        }
        try {
            runner.runKind(kindId);
        } catch (RuntimeException e) {
            working.remove(kindId);
            log.warn("경력 면접 종류별 리포트 만들기를 맡기지 못했습니다(대기열이 가득 찼습니다): {}", kindId, e);
        }
    }

    private void kickSet(String setId) {
        if (!working.add(setId)) {
            return;
        }
        try {
            runner.runSet(setId);
        } catch (RuntimeException e) {
            working.remove(setId);
            log.warn("경력 질문 만들기를 맡기지 못했습니다(대기열이 가득 찼습니다): {}", setId, e);
        }
    }

    private static void afterCommit(final Runnable work) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            work.run();
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                work.run();
            }
        });
    }

    // ---- 사전 리포트 × 첨부파일 ----

    /** 첨부파일의 추출 상태 → 사전 리포트에서의 쓰임(USED · LOW · FAILED · DOWNLOAD_FAILED). 받는 중 · 추출 중이면 null. */
    static String usageOf(ExpAttachment a) {
        if (ExpAttachment.OK.equals(a.getStatus())) {
            return ExpPreInterviewReportAttachment.USED;
        }
        if (ExpAttachment.LOW.equals(a.getStatus())) {
            return ExpPreInterviewReportAttachment.LOW;
        }
        if (ExpAttachment.FAILED.equals(a.getStatus())) {
            return ExpPreInterviewReportAttachment.FAILED;
        }
        if (ExpAttachment.DOWNLOAD_FAILED.equals(a.getStatus())) {
            return ExpPreInterviewReportAttachment.DOWNLOAD_FAILED;
        }
        return null;
    }

    /** 지금의 첨부파일들을 한 글자로(끝난 파일만. 쓴 파일은 지금 글을 뽑은 회차까지. 다시 추출해도 글이 같으면 그대로다). 사전 리포트가 쓴 것과 견줄 때 쓴다. */
    public static String signature(Collection<ExpAttachment> files) {
        Set<String> parts = new TreeSet<String>();
        for (ExpAttachment a : files) {
            String usage = usageOf(a);
            if (usage != null) {
                parts.add(a.getId() + "=" + usage + (ExpPreInterviewReportAttachment.USED.equals(usage) ? "#" + a.usedRound() : ""));
            }
        }
        return parts.toString();
    }

    /** 사전 리포트를 만들 때 남긴 첨부파일 줄들을 한 글자로. */
    public static String signatureOf(Collection<ExpPreInterviewReportAttachment> rows) {
        Set<String> parts = new TreeSet<String>();
        for (ExpPreInterviewReportAttachment r : rows) {
            parts.add(r.getAttachmentId() + "=" + r.getUsageStatus()
                    + (ExpPreInterviewReportAttachment.USED.equals(r.getUsageStatus()) ? "#" + r.getUsedExtractionRound() : ""));
        }
        return parts.toString();
    }

    /** 그 사전 리포트의 첨부파일 줄을 지금의 첨부파일로 다시 적는다(만들기 직전에. 다시 시도하면 그때의 것으로 바뀐다). */
    void recordFiles(ExpPreInterviewReport report, LocalDateTime now) {
        List<ExpPreInterviewReportAttachment> old = reportFileRepository
                .findByPreInterviewReportIdInAndDeletedFalse(Collections.singletonList(report.getId()));
        if (!old.isEmpty()) {
            reportFileRepository.deleteAll(old);
            reportFileRepository.flush();
        }
        for (ExpAttachment a : attachmentRepository.findByApplicantNumberAndDeletedFalseOrderBySequenceNumberAsc(report.getApplicantNumber())) {
            String usage = usageOf(a);
            if (usage == null) {
                continue;
            }
            ExpPreInterviewReportAttachment row = new ExpPreInterviewReportAttachment();
            row.setPreInterviewReportId(report.getId());
            row.setAttachmentId(a.getId());
            row.setFileName(cut(a.getFileName(), 255));
            row.setUsageStatus(usage);
            row.setUsedExtractionRound(ExpPreInterviewReportAttachment.USED.equals(usage) ? a.usedRound() : null);
            row.stamp(report.getCreatedBy(), now);
            reportFileRepository.save(row);
        }
    }

    // ---- 사전 리포트 ----

    /**
     * 사전 리포트의 공통 줄을 끝낸다(다른 스레드에서). 2026-12-24 부터 AI 를 부르지 않는다: 그때의 첨부파일을 적고 지금 쓰는 줄로 바꾸기만 한다
     * (내용은 면접 종류별 줄이 각자 새 Agent 를 불러 만든다. {@link #executeKind}). 끝나면(성공 · 실패) 기다리던 면접 종류별 리포트와 질문 묶음을 돌린다.
     */
    void executeReport(final String reportId) {
        working.add(reportId);
        try {
            Boolean finished = tx.execute(status -> {
                // 잠그고 읽는다: 불러오기가 이 줄을 지우는 중이면 끝날 때까지 기다린 뒤, 지워졌으면 그만둔다(2026-12-17)
                ExpPreInterviewReport report = reportRepository.findLocked(reportId).orElse(null);
                if (report == null || report.isDeleted() || !ExpPreInterviewReport.RUNNING.equals(report.getGenerationStatus())) {
                    return Boolean.FALSE;
                }
                LocalDateTime now = Times.now();
                report.setLastAttemptedAt(now);
                recordFiles(report, now);
                // 그 지원자의 줄만 읽는다(2026-12-07. 지원자마다 부르므로 전체를 읽으면 지원자 수의 제곱으로 늘어난다)
                if (store.one(report.getApplicantNumber()).applicant(report.getApplicantNumber()) == null) {
                    return Boolean.valueOf(failReport(report, "지원자 정보가 없습니다.", false, now));
                }
                for (ExpPreInterviewReport other : reportRepository
                        .findByApplicantNumberInAndDeletedFalse(Collections.singletonList(report.getApplicantNumber()))) {
                    if (other.isCurrent() && !other.getId().equals(report.getId())) {
                        other.setCurrent(Boolean.FALSE);
                        other.touch(AuditedRow.SYSTEM, now);
                        reportRepository.save(other);
                    }
                }
                report.setContent(null);
                report.setAiModelName(null);
                report.setPromptVersion(null);
                report.setGenerationStatus(ExpPreInterviewReport.SUCCEEDED);
                report.setFailureReason(null);
                report.setGeneratedAt(now);
                report.setCurrent(Boolean.TRUE);
                report.touch(AuditedRow.SYSTEM, now);
                reportRepository.save(report);
                return Boolean.TRUE;
            });
            if (Boolean.TRUE.equals(finished)) {
                kickWaitingKinds(reportId);
                kickWaitingSets(reportId);
            }
        } catch (RuntimeException e) {
            log.error("경력 사전 리포트 만들기가 실패했습니다: {}", reportId, e);
        } finally {
            working.remove(reportId);
        }
        recheck(reportRepository.findById(reportId).map(ExpPreInterviewReport::getApplicantNumber).orElse(null));
    }

    /**
     * 사전 리포트나 질문 만들기가 끝났다: 만드는 사이에 다시 추출이 끝났으면 그때는 건너뛰었으므로 지금 다시 견준다(2026-12-16).
     * 실패해도 만든 결과는 그대로다(로그만 남긴다).
     */
    private void recheck(String applicantId) {
        if (applicantId == null) {
            return;
        }
        try {
            autoGeneration.generationSettled(applicantId);
        } catch (RuntimeException e) {
            log.warn("만들기가 끝난 뒤 바뀐 첨부파일을 확인하지 못했습니다: {}", applicantId, e);
        }
    }

    /** 오류를 적는다. 끝났으면(FAILED) true, 다시 시도를 기다리면 false. */
    private boolean failReport(ExpPreInterviewReport report, String reason, boolean retryable, LocalDateTime now) {
        boolean retry = retryable && report.getAttemptCount().intValue() < props.getGeneration().getMaxAttempts();
        report.setGenerationStatus(retry ? ExpPreInterviewReport.RETRY : ExpPreInterviewReport.FAILED);
        report.setNextAttemptAt(retry ? now.plusSeconds(props.getGeneration().getRetrySeconds()) : null);
        report.setFailureReason(cut(reason, 1000));
        report.touch(AuditedRow.SYSTEM, now);
        reportRepository.save(report);
        return !retry;
    }

    /** Agent 로 가는 지원자 부분. 이름 · 지원자ID 는 넣지 않는다(프로필은 블라인드 항목이 빠진 값이다). */
    private AgentDtos.BriefingRequest baseRequest(ExpStore.Snapshot data, ObjectNode row) {
        AgentDtos.BriefingRequest request = new AgentDtos.BriefingRequest();
        request.setTrack(Track.EXPERIENCED);
        String job = s(row, "apply_dept_name");
        request.setJobTitle(job.isEmpty() ? null : job);
        request.setCandidate(new AgentDtos.CandidatePart(ExpCandidates.profile(data, row)));
        // 유형 코드를 그대로 보내고 이름을 함께 싣는다(API 명세 4.1. CAREER_PHD 와 관리자가 더한 유형도 간다). 유형이 없으면 보내지 않는다
        String type = s(row, "applicant_type");
        request.setApplicantType(type.isEmpty() ? null : type);
        request.setApplicantTypeName(agentConfigService.applicantTypeName(type));
        return request;
    }

    /** 사전 리포트가 끝났다: 그 지원자의 만드는 중인 기본 질문 묶음을 돌린다. */
    private void kickWaitingSets(final String reportId) {
        List<String> ids = tx.execute(status -> {
            List<String> waiting = new ArrayList<String>();
            ExpPreInterviewReport report = reportRepository.findById(reportId).orElse(null);
            if (report != null) {
                for (ExpQuestionSet set : setRepository
                        .findByApplicantNumberInAndDeletedFalse(Collections.singletonList(report.getApplicantNumber()))) {
                    if (ExpQuestionSet.RUNNING.equals(set.getGenerationResult()) && set.isDefaultSet()
                            && !ExpQuestionSet.SCOPE_SELECTED.equals(set.getRegenerationScope())) {
                        waiting.add(set.getId());
                    }
                }
            }
            return waiting;
        });
        for (String id : ids) {
            kickSet(id);
        }
    }

    // ---- 면접 종류별 리포트(요약 + 확인할 점. 2026-12-15) ----

    /**
     * 면접 종류별 리포트 한 줄을 만든다(다른 스레드에서): 새 Agent 의 /experienced/pre_report 를 한 번 불러 핵심 이력과 검증해야 할 내용을 받는다(2026-12-24. API 명세 18.5).
     * 사전 리포트(공통 부분)가 만드는 중 · 다시 시도 기다림이면 기다린다(그쪽이 끝날 때 다시 불린다). 끝나면(성공 · 실패) 기다리던 질문 묶음을 돌린다.
     */
    void executeKind(final String kindId) {
        working.add(kindId);
        final boolean[] waiting = { false };
        try {
            final String[] blocked = { null };
            final String[] target = tx.execute(status -> {
                ExpKindReport kind = kindRepository.findById(kindId).orElse(null);
                if (kind == null || kind.isDeleted() || !ExpPreInterviewReport.RUNNING.equals(kind.getGenerationStatus())) {
                    return null;
                }
                if (commonInFlight(kind.getApplicantNumber())) {
                    waiting[0] = true;
                    return null;
                }
                kind.setLastAttemptedAt(Times.now());
                kind.setPromptVersion(PROMPT_KIND);
                String[] made;
                try {
                    made = kindTarget(kind);
                } catch (IllegalStateException e) {
                    blocked[0] = e.getMessage();
                    made = new String[0];
                }
                kindRepository.save(kind);
                return made;
            });
            if (target == null) {
                return;
            }
            String error = blocked[0];
            NewGradAgentDtos.Report response = null;
            if (error == null) {
                try {
                    // 오래 걸리므로 트랜잭션 밖에서 부른다. 지원자 자료는 보내지 않는다: Agent 가 만드는 동안 이 서버의 조회(API 명세 18.3)를 읽어 간다
                    response = agentClient.experiencedPreReport(new NewGradAgentDtos.PreQuestionsRequest(target[0], target[1], target[2]));
                    if (response == null) {
                        error = "AI가 사전 리포트를 만들지 못했습니다.";
                    }
                } catch (RuntimeException e) {
                    error = message(e);
                }
            }
            final String failed = error;
            final boolean retryable = blocked[0] == null;
            final NewGradAgentDtos.Report result = response;
            Boolean finished = tx.execute(status -> {
                // 잠그고 읽는다(지우는 중인 불러오기를 기다린다). 지워졌으면 결과를 버린다(2026-12-17)
                ExpKindReport kind = kindRepository.findLocked(kindId).orElse(null);
                if (kind == null || kind.isDeleted() || !ExpPreInterviewReport.RUNNING.equals(kind.getGenerationStatus())) {
                    return Boolean.FALSE;
                }
                LocalDateTime now = Times.now();
                if (failed != null) {
                    return Boolean.valueOf(failKind(kind, failed, retryable, now));
                }
                saveKindItems(kind, result);
                for (ExpKindReport other : kindRepository.findByApplicantNumberInAndDeletedFalse(Collections.singletonList(kind.getApplicantNumber()))) {
                    if (other.isCurrent() && !other.getId().equals(kind.getId()) && other.getAgentId().equals(kind.getAgentId())) {
                        other.setCurrent(Boolean.FALSE);
                        other.touch(AuditedRow.SYSTEM, now);
                        kindRepository.save(other);
                    }
                }
                // 새 Agent 는 쓴 모델을 돌려주지 않는다
                kind.setAiModelName(null);
                kind.setGenerationStatus(ExpPreInterviewReport.SUCCEEDED);
                kind.setFailureReason(null);
                kind.setGeneratedAt(now);
                kind.setCurrent(Boolean.TRUE);
                kind.touch(AuditedRow.SYSTEM, now);
                kindRepository.save(kind);
                return Boolean.TRUE;
            });
            if (Boolean.TRUE.equals(finished)) {
                kickWaitingSetsOf(kindId);
            }
        } catch (RuntimeException e) {
            log.error("경력 면접 종류별 리포트 만들기가 실패했습니다: {}", kindId, e);
        } finally {
            working.remove(kindId);
            // 기다리기로 한 사이에 공통 부분이 끝났으면(그쪽의 "기다리던 줄 돌리기"가 이 줄을 건너뛰었다) 바로 다시 돌린다.
            // finally 안에 둔다: 기다리기로 하면 위에서 바로 return 하므로 try 뒤에 두면 닿지 않는다(2026-12-15 고침)
            if (waiting[0] && !commonInFlightOfKind(kindId)) {
                kickKind(kindId);
            }
        }
    }

    /** 오류를 적는다. 끝났으면(FAILED) true, 다시 시도를 기다리면 false. */
    private boolean failKind(ExpKindReport kind, String reason, boolean retryable, LocalDateTime now) {
        boolean retry = retryable && kind.getAttemptCount().intValue() < props.getGeneration().getMaxAttempts();
        kind.setGenerationStatus(retry ? ExpPreInterviewReport.RETRY : ExpPreInterviewReport.FAILED);
        kind.setNextAttemptAt(retry ? now.plusSeconds(props.getGeneration().getRetrySeconds()) : null);
        kind.setFailureReason(cut(reason, 1000));
        kind.touch(AuditedRow.SYSTEM, now);
        kindRepository.save(kind);
        return !retry;
    }

    /**
     * 새 Agent 로 보낼 것 { 지원자 번호, Agent 쪽 유형 코드, 면접 유형(JOB · PERSONALITY) }. 쓴 공통 줄을 줄에 적는다.
     * 그 면접 종류가 없거나 쓰지 않거나, 지원자 정보가 없거나, 지원자 번호를 주소에 넣을 수 없으면 만들 수 없다(IllegalStateException. 다시 시도하지 않는다).
     */
    private String[] kindTarget(ExpKindReport kind) {
        AgentConfigDtos.AgentDto agent = agentById(kind.getAgentId());
        InterviewType type = agent == null ? null : ExpQuestions.interviewType(agent.getInterviewType());
        if (agent == null || !agent.isEnabled() || type == null) {
            throw new IllegalStateException("이 면접 종류는 없거나 사용하지 않아 면접 종류별 리포트를 만들 수 없습니다.");
        }
        String applicantId = kind.getApplicantNumber();
        if (store.one(applicantId).applicant(applicantId) == null) {
            throw new IllegalStateException("지원자 정보가 없습니다.");
        }
        // Agent 가 지원자 번호를 조회 주소에 그대로 넣는다(API 명세 18.5)
        if (applicantId.matches(".*[/?#%].*")) {
            throw new IllegalStateException("지원자 번호에 / ? # % 가 있어 AI 에 보낼 수 없습니다.");
        }
        kind.setPreInterviewReportId(null);
        for (ExpPreInterviewReport r : reportRepository.findByApplicantNumberInAndDeletedFalse(Collections.singletonList(applicantId))) {
            if (r.isCurrent()) {
                kind.setPreInterviewReportId(r.getId());
            }
        }
        return new String[] { applicantId, ExpTypes.toAgent(agent.getApplicantType()), type.name() };
    }

    /**
     * 받은 리포트를 줄의 JSON 칸에 넣는다(2026-12-24. 신입과 같은 모양). 받은 차례 그대로이고 값은 자르지 않는다.
     * <br>- CARR_SUMM: 핵심 이력 [{ title, summary, evidence[{ source, quote }] }]
     * <br>- CHK_PNT: 검증해야 할 내용 [{ questionTypeId, questionTypeName, issue, reason, priority, evidence[] }]
     * <p>앞의 모양(요약 칸 · 확인할 점 · { headline, text })은 다시 만들기 전의 줄에만 남아 있다.
     */
    private void saveKindItems(ExpKindReport kind, NewGradAgentDtos.Report report) {
        Map<String, String> typeNames = new HashMap<String, String>();
        for (Map.Entry<String, String> type : typeIdsOf(agentById(kind.getAgentId())).entrySet()) {
            typeNames.put(type.getValue(), type.getKey());
        }
        ArrayNode careers = Json.array();
        for (NewGradAgentDtos.KeyCareer c : orEmpty(report.getKeyCareers())) {
            ObjectNode o = careers.addObject();
            o.put("title", c.getTitle());
            o.put("summary", c.getSummary());
            putEvidence(o, c.getEvidence());
        }
        ArrayNode items = Json.array();
        for (NewGradAgentDtos.VerificationItem v : orEmpty(report.getVerificationItems())) {
            ObjectNode o = items.addObject();
            o.put("questionTypeId", v.getQuestionTypeCode());
            String name = typeNames.get(v.getQuestionTypeCode());
            o.put("questionTypeName", name == null ? "" : name);
            o.put("issue", v.getIssue());
            o.put("reason", v.getReason());
            o.put("priority", v.getPriority());
            putEvidence(o, v.getEvidence());
        }
        kind.setSummaryItems(null);
        kind.setCareerSummary(careers);
        kind.setCheckPoints(items);
    }

    private static void putEvidence(ObjectNode to, List<NewGradAgentDtos.Evidence> evidence) {
        ArrayNode out = to.putArray("evidence");
        for (NewGradAgentDtos.Evidence e : orEmpty(evidence)) {
            ObjectNode o = out.addObject();
            o.put("source", e.getSource());
            o.put("quote", e.getQuote());
        }
    }

    private static <T> List<T> orEmpty(List<T> list) {
        return list == null ? new ArrayList<T>() : list;
    }

    private AgentConfigDtos.AgentDto agentById(String agentId) {
        for (AgentConfigDtos.AgentDto a : agentConfigService.list()) {
            if (a.getId().equals(agentId)) {
                return a;
            }
        }
        return null;
    }

    /** 그 에이전트의 질문 유형 이름 → ID(질문 유형의 순서대로). */
    private static Map<String, String> typeIdsOf(AgentConfigDtos.AgentDto agent) {
        Map<String, String> ids = new java.util.LinkedHashMap<String, String>();
        if (agent != null && agent.getQuestionTypes() != null) {
            for (AgentConfigDtos.QuestionTypeBrief t : agent.getQuestionTypes()) {
                if (t.getName() != null && !ids.containsKey(t.getName().trim())) {
                    ids.put(t.getName().trim(), t.getId());
                }
            }
        }
        return ids;
    }

    /** 그 지원자의 사전 리포트(공통 부분)가 만드는 중 · 다시 시도 기다림인가. */
    private boolean commonInFlight(String applicantId) {
        for (ExpPreInterviewReport r : reportRepository.findByApplicantNumberInAndDeletedFalse(Collections.singletonList(applicantId))) {
            if (r.isInFlight()) {
                return true;
            }
        }
        return false;
    }

    private boolean commonInFlightOfKind(final String kindId) {
        Boolean inFlight = tx.execute(status -> {
            ExpKindReport kind = kindRepository.findById(kindId).orElse(null);
            return Boolean.valueOf(kind != null && commonInFlight(kind.getApplicantNumber()));
        });
        return Boolean.TRUE.equals(inFlight);
    }

    /** 사전 리포트(공통 부분)가 끝났다: 그 지원자의 만드는 중인 면접 종류별 리포트를 돌린다. */
    private void kickWaitingKinds(final String reportId) {
        List<String> ids = tx.execute(status -> {
            List<String> waiting = new ArrayList<String>();
            ExpPreInterviewReport report = reportRepository.findById(reportId).orElse(null);
            if (report != null) {
                for (ExpKindReport k : kindRepository.findByApplicantNumberInAndDeletedFalse(Collections.singletonList(report.getApplicantNumber()))) {
                    if (ExpPreInterviewReport.RUNNING.equals(k.getGenerationStatus())) {
                        waiting.add(k.getId());
                    }
                }
            }
            return waiting;
        });
        for (String id : ids) {
            kickKind(id);
        }
    }

    /** 면접 종류별 리포트가 끝났다: 그 지원자 × 면접 종류의 만드는 중인 기본 질문 묶음을 돌린다. */
    private void kickWaitingSetsOf(final String kindId) {
        List<String> ids = tx.execute(status -> {
            List<String> waiting = new ArrayList<String>();
            ExpKindReport kind = kindRepository.findById(kindId).orElse(null);
            if (kind != null) {
                for (ExpQuestionSet set : setRepository.findByApplicantNumberInAndDeletedFalse(Collections.singletonList(kind.getApplicantNumber()))) {
                    if (ExpQuestionSet.RUNNING.equals(set.getGenerationResult()) && set.isDefaultSet() && set.getAgentId().equals(kind.getAgentId())
                            && !ExpQuestionSet.SCOPE_SELECTED.equals(set.getRegenerationScope())) {
                        waiting.add(set.getId());
                    }
                }
            }
            return waiting;
        });
        for (String id : ids) {
            kickSet(id);
        }
    }

    // ---- 질문 묶음 ----

    /** Agent 로 보낼 것. */
    private static final class Prepared {
        /** 고른 질문만 다시 만들 때의 요청(옛 Agent 경로). */
        AgentDtos.BriefingRequest request;
        /** 질문 전체를 만들 때의 요청(새 Agent. API 명세 18.5. 2026-12-24). */
        NewGradAgentDtos.PreQuestionsRequest questions;
        AgentConfigDtos.AgentDto agent;
        String reportId;
        /** 만들 때 쓴 면접 종류별 리포트(2026-12-15). 질문은 이 리포트에서 같은 질문 유형의 확인할 점을 찾는다. */
        String kindReportId;
        /** 만들 수 없는 까닭(다시 시도해도 같다). */
        String blocked;
    }

    /** 질문 묶음 한 줄을 만든다(다른 스레드에서). 그 지원자의 사전 리포트가 아직 끝나지 않았으면 아무것도 하지 않는다(리포트가 끝날 때 다시 불린다). */
    void executeSet(final String setId) {
        working.add(setId);
        boolean waiting = false;
        try {
            if (isPersonaSet(setId)) {
                runPersona(setId);
                return;
            }
            waiting = run(setId, true);
        } catch (RuntimeException e) {
            log.error("경력 질문 만들기가 실패했습니다: {}", setId, e);
        } finally {
            working.remove(setId);
        }
        // 기다리기로 한 사이에 사전 리포트가 끝났으면(그쪽의 "기다리던 묶음 돌리기"가 이 줄을 건너뛰었다) 바로 다시 돌린다
        if (waiting && !reportInFlight(setId)) {
            kickSet(setId);
        }
        if (!waiting) {
            recheck(applicantOfSet(setId));
        }
    }

    private String applicantOfSet(String setId) {
        return setRepository.findById(setId).map(ExpQuestionSet::getApplicantNumber).orElse(null);
    }

    private boolean reportInFlight(final String setId) {
        Boolean inFlight = tx.execute(status -> {
            ExpQuestionSet set = setRepository.findById(setId).orElse(null);
            return Boolean.valueOf(set != null && reportInFlight(set));
        });
        return Boolean.TRUE.equals(inFlight);
    }

    /** 그 묶음이 기다리는 것(사전 리포트의 공통 부분과 그 면접 종류의 리포트)이 만드는 중 · 다시 시도 기다림인가. */
    private boolean reportInFlight(ExpQuestionSet set) {
        if (commonInFlight(set.getApplicantNumber())) {
            return true;
        }
        for (ExpKindReport k : kindRepository.findByApplicantNumberInAndDeletedFalse(Collections.singletonList(set.getApplicantNumber()))) {
            if (k.isInFlight() && set.getAgentId().equals(k.getAgentId())) {
                return true;
            }
        }
        return false;
    }

    /**
     * 관리자가 기본 질문 묶음에서 고른 질문만 다시 만든다(2026-12-06. API 명세 11.3): 만드는 중인 묶음을 돌려준다(2026-12-09 바뀜).
     * 사전 리포트는 그대로다. 지금 쓰는 줄이 되면 우리 면접의 질문으로도 옮겨 적는다. 다시 시도하지 않는다. 트랜잭션 밖에서 부른다.
     */
    ExpQuestionSet regenerateSelectedDefault(final String applicantId, final AgentConfigDtos.AgentDto agent, final String who,
            final String baseSetId, final Set<String> selected) {
        // 2026-12-09(라 묶음 5번): 요청 안에서 기다리지 않는다. 묶음(만드는 중, 범위 SELECTED)을 저장하고 다른 스레드에 맡긴 뒤 바로 돌아온다.
        // 고른 질문 ID 는 이 서버의 메모리에만 둔다(DB 에 칸이 없다): 서버가 멈추면 그 묶음은 멈춘 줄 확인이 실패로 적는다(다시 시도하지 않는다)
        final String setId = tx.execute(status -> {
            ExpQuestionSet set = newSet(applicantId, agent, who, ExpQuestionSet.CAUSE_MANUAL, Times.now());
            set.setRegenerationScope(ExpQuestionSet.SCOPE_SELECTED);
            set.setBaseQuestionSetId(baseSetId);
            set.setLastAttemptedAt(Times.now());
            return setRepository.save(set).getId();
        });
        working.add(setId);
        selections.put(setId, selected);
        try {
            runner.runSelected(setId);
        } catch (RuntimeException e) {
            working.remove(setId);
            selections.remove(setId);
            log.warn("경력 고른 질문 다시 만들기를 맡기지 못했습니다(대기열이 가득 찼습니다): {}", setId, e);
            failSelected(setId, "지금은 만들 수 없습니다. 잠시 뒤에 다시 해 주세요.");
        }
        return setRepository.findById(setId).orElse(null);
    }

    /** 고른 질문만 다시 만드는 묶음을 돌린다(다른 스레드에서). 끝나면(성공 · 실패) 고른 질문 ID 를 지운다. */
    void executeSelected(final String setId) {
        working.add(setId);
        try {
            run(setId, false);
        } catch (RuntimeException e) {
            log.error("경력 고른 질문 다시 만들기가 실패했습니다: {}", setId, e);
            failSelected(setId, "AI가 고른 질문을 다시 만들지 못했습니다.");
        } finally {
            working.remove(setId);
            selections.remove(setId);
            followUpResults.remove(setId);
        }
        recheck(applicantOfSet(setId));
    }

    /** 고른 것 가운데 질문(예상 꼬리질문이 아닌 것)이 있는가. 예상 꼬리질문은 "질문 ID#f순번(0부터)"이다. */
    private static boolean hasMainPick(Set<String> picked) {
        for (String k : picked) {
            if (k.indexOf("#f") < 0) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasFollowUpPick(Set<String> picked) {
        for (String k : picked) {
            if (k.indexOf("#f") > 0) {
                return true;
            }
        }
        return false;
    }

    /**
     * 고른 예상 꼬리질문만 다시 만든다(2026-12-09. Agent 의 POST /internal/v1/briefings/follow-ups): 바탕 묶음의 질문마다 고른 순번의 수만큼 새 글을 받아
     * followUpResults 에 둔다(질문 자체를 고른 것은 빼다: 질문과 함께 새로 만든다). 만들지 못하면 빈 채로 둔다(저장에서 앞의 꼬리질문을 그대로 쓴다).
     * 돌려주는 값: 모델 이름(없으면 null).
     */
    private String redoFollowUps(String setId, Prepared prepared, Set<String> picked) {
        String baseSetId = setRepository.findById(setId).map(s -> s.getBaseQuestionSetId()).orElse(null);
        if (baseSetId == null) {
            return null;
        }
        List<ExpQuestion> base = new ArrayList<ExpQuestion>(questionRepository.findByQuestionSetIdInAndDeletedFalse(Collections.singletonList(baseSetId)));
        Collections.sort(base, new Comparator<ExpQuestion>() {
            @Override
            public int compare(ExpQuestion x, ExpQuestion y) {
                return Integer.compare(x.getSequenceNumber().intValue(), y.getSequenceNumber().intValue());
            }
        });
        List<String> parents = new ArrayList<String>();
        com.interview.agent.dto.FollowUpRedoDtos.Request request = new com.interview.agent.dto.FollowUpRedoDtos.Request();
        request.setTrack(prepared.request.getTrack());
        request.setInterviewType(prepared.request.getInterviewType());
        request.setJobTitle(prepared.request.getJobTitle());
        request.setCandidate(prepared.request.getCandidate());
        request.setPersona(prepared.request.getPersona());
        for (ExpQuestion top : base) {
            if (top.getParentQuestionId() != null || picked.contains(top.getId())) {
                continue;
            }
            List<String> keep = new ArrayList<String>();
            int count = 0;
            int at = 0;
            for (ExpQuestion child : base) {
                if (!top.getId().equals(child.getParentQuestionId())) {
                    continue;
                }
                if (picked.contains(top.getId() + "#f" + at)) {
                    count++;
                } else {
                    keep.add(child.getQuestionText());
                }
                at++;
            }
            if (count == 0) {
                continue;
            }
            com.interview.agent.dto.FollowUpRedoDtos.Question q = new com.interview.agent.dto.FollowUpRedoDtos.Question();
            q.setText(top.getQuestionText());
            q.setKeep(keep);
            q.setCount(count);
            request.getQuestions().add(q);
            parents.add(top.getId());
        }
        if (parents.isEmpty()) {
            return null;
        }
        Map<String, List<String>> result = new HashMap<String, List<String>>();
        try {
            com.interview.agent.dto.FollowUpRedoDtos.Response response = agentClient.regenerateFollowUps(request);
            for (int i = 0; response != null && i < parents.size() && i < response.getQuestions().size(); i++) {
                List<String> texts = new ArrayList<String>();
                for (String t : response.getQuestions().get(i).getFollowUps()) {
                    if (t != null && !t.trim().isEmpty()) {
                        texts.add(t.trim());
                    }
                }
                result.put(parents.get(i), texts);
            }
            followUpResults.put(setId, result);
            return response == null ? null : response.getModel();
        } catch (RuntimeException e) {
            log.warn("경력 예상 꼬리질문을 다시 만들지 못했습니다: {} ({})", setId, message(e));
            followUpResults.put(setId, result);
            return null;
        }
    }

    private void failSelected(final String setId, final String reason) {
        tx.execute(status -> {
            ExpQuestionSet set = setRepository.findById(setId).orElse(null);
            if (set != null && ExpQuestionSet.RUNNING.equals(set.getGenerationResult())) {
                failSet(set, reason, false, Times.now());
            }
            return null;
        });
    }


    private ExpQuestionSet runSelected(String setId, Set<String> selected) {
        working.add(setId);
        selections.put(setId, selected);
        try {
            run(setId, false);
        } finally {
            working.remove(setId);
            selections.remove(setId);
            followUpResults.remove(setId);
        }
        return setRepository.findById(setId).orElse(null);
    }

    /** 돌려주는 값: 사전 리포트를 기다리느라 아무것도 하지 않았으면 true. */
    private boolean run(final String setId, final boolean retryable) {
        final boolean[] waiting = { false };
        final Prepared prepared = tx.execute(status -> {
            ExpQuestionSet set = setRepository.findById(setId).orElse(null);
            if (set == null || set.isDeleted() || !ExpQuestionSet.RUNNING.equals(set.getGenerationResult())) {
                return null;
            }
            Prepared p = prepare(set);
            if (p == null) {
                waiting[0] = true;
            } else {
                set.setLastAttemptedAt(Times.now());
                setRepository.save(set);
            }
            return p;
        });
        if (prepared == null) {
            return waiting[0];
        }
        String error = prepared.blocked;
        AgentDtos.BriefingResponse response = null;
        NewGradAgentDtos.PreQuestionsResponse made = null;
        if (error == null && prepared.questions != null) {
            try {
                made = agentClient.experiencedPreQuestions(prepared.questions);
                if (made == null || made.getQuestions() == null || made.getQuestions().isEmpty()) {
                    error = "AI가 질문을 하나도 만들지 못했습니다.";
                }
            } catch (RuntimeException e) {
                error = message(e);
            }
        } else if (error == null) {
            try {
                Set<String> picked = selections.get(setId);
                if (picked != null && !hasMainPick(picked)) {
                    // 예상 꼬리질문만 골랐다(2026-12-09): 질문은 만들지 않는다
                    response = new AgentDtos.BriefingResponse();
                } else {
                    response = agentClient.createBriefing(prepared.request);
                    if (response == null || response.getQuestions() == null || response.getQuestions().isEmpty()) {
                        error = "AI가 질문을 하나도 만들지 못했습니다.";
                    }
                }
                if (error == null && picked != null && hasFollowUpPick(picked)) {
                    String model = redoFollowUps(setId, prepared, picked);
                    if (response.getModel() == null) {
                        response.setModel(model);
                    }
                }
            } catch (RuntimeException e) {
                error = message(e);
            }
        }
        final String failed = error;
        final AgentDtos.BriefingResponse result = response;
        final NewGradAgentDtos.PreQuestionsResponse fresh = made;
        tx.execute(status -> {
            // 잠그고 읽는다(지우는 중인 불러오기를 기다린다). 지워졌으면 결과를 버린다(2026-12-17)
            ExpQuestionSet set = setRepository.findLocked(setId).orElse(null);
            if (set == null || set.isDeleted() || !ExpQuestionSet.RUNNING.equals(set.getGenerationResult())) {
                return Boolean.FALSE;
            }
            LocalDateTime now = Times.now();
            if (failed != null) {
                failSet(set, failed, retryable && prepared.blocked == null, now);
                return Boolean.FALSE;
            }
            if (fresh != null) {
                saveNewQuestions(set, prepared, fresh, now);
            } else {
                saveQuestions(set, prepared, result, now);
            }
            return Boolean.TRUE;
        });
        return false;
    }

    /** 요청을 만든다. 사전 리포트가 아직 끝나지 않았으면 null(기다린다). */
    private Prepared prepare(ExpQuestionSet set) {
        ExpPreInterviewReport current = null;
        for (ExpPreInterviewReport r : reportRepository.findByApplicantNumberInAndDeletedFalse(Collections.singletonList(set.getApplicantNumber()))) {
            // 고른 질문만 다시 만들기는 사전 리포트를 기다리지 않는다(지금 쓰는 리포트로 만든다. 2026-12-09)
            if (r.isInFlight() && set.isDefaultSet() && !ExpQuestionSet.SCOPE_SELECTED.equals(set.getRegenerationScope())) {
                return null;
            }
            if (r.isCurrent()) {
                current = r;
            }
        }
        // 그 면접 종류의 리포트(요약 + 확인할 점)도 기다린다(2026-12-15). 고른 질문만 다시 만들기는 기다리지 않는다
        ExpKindReport kindCurrent = null;
        for (ExpKindReport k : kindRepository.findByApplicantNumberInAndDeletedFalse(Collections.singletonList(set.getApplicantNumber()))) {
            if (!set.getAgentId().equals(k.getAgentId())) {
                continue;
            }
            if (k.isInFlight() && set.isDefaultSet() && !ExpQuestionSet.SCOPE_SELECTED.equals(set.getRegenerationScope())) {
                return null;
            }
            if (k.isCurrent()) {
                kindCurrent = k;
            }
        }
        Prepared p = new Prepared();
        ExpStore.Snapshot data = store.one(set.getApplicantNumber());
        ObjectNode row = data.applicant(set.getApplicantNumber());
        AgentConfigDtos.AgentDto agent = null;
        for (AgentConfigDtos.AgentDto a : agentConfigService.list()) {
            if (a.getId().equals(set.getAgentId())) {
                agent = a;
            }
        }
        InterviewType type = agent == null ? null : ExpQuestions.interviewType(agent.getInterviewType());
        if (row == null) {
            p.blocked = "지원자 정보가 없습니다.";
            return p;
        }
        if (agent == null || !agent.isEnabled() || type == null) {
            p.blocked = "이 면접 종류는 없거나 사용하지 않아 질문을 만들 수 없습니다.";
            return p;
        }
        if (!ExpQuestionSet.SCOPE_SELECTED.equals(set.getRegenerationScope())) {
            // 2026-12-24: 질문 전체는 새 Agent 에 시킨다(API 명세 18.5). 지원자 자료 · JD · 설정은 Agent 가 만드는 동안 읽어 간다
            p.agent = agent;
            p.reportId = current == null ? null : current.getId();
            p.kindReportId = kindCurrent == null ? null : kindCurrent.getId();
            // Agent 가 지원자 번호를 조회 주소에 그대로 넣는다
            if (set.getApplicantNumber().matches(".*[/?#%].*")) {
                p.blocked = "지원자 번호에 / ? # % 가 있어 AI 에 보낼 수 없습니다.";
                return p;
            }
            p.questions = new NewGradAgentDtos.PreQuestionsRequest(set.getApplicantNumber(), ExpTypes.toAgent(agent.getApplicantType()),
                    type.name());
            return p;
        }
        // 아래는 고른 질문만 다시 만들기(옛 Agent 경로)
        AgentDtos.BriefingRequest request = baseRequest(data, row);
        request.setInterviewType(type);
        // 지원자의 코드 넷이 모두 맞는 JD(2026-12-18). 없으면 싣지 않는다. 확인할 점에서 만드는 질문도 JD 를 본다(Agent briefing.check_questions v3)
        request.setJdText(jobDescriptions.textFor(set.getApplicantNumber()));
        int total = set.getTargetQuestionCount().intValue();
        int jd = total * briefingProps.getJdQuestionCount()
                / Math.max(1, briefingProps.getJdQuestionCount() + briefingProps.getResumeQuestionCount());
        request.setQuestionCount(new AgentDtos.QuestionCount(jd, total - jd));
        // 예상 꼬리 질문은 면접 AI 사용 여부와 상관없이 에이전트의 "예상 꼬리 질문 수"만큼 늘 함께 만든다
        // (2026-12-09 사용자 결정 "목업대로 늘 만들기". 그전에는 실시간 꼬리 질문 추천이 없는 면접 종류에서만 만들었다)
        request.setPredictedFollowUps(Integer.valueOf(Math.max(0, agent.getMaxFollowUps())));
        request.setQuestionSetting(questionPrepService.findFor(Track.EXPERIENCED, agent.getApplicantType(), agent.getInterviewType()));
        // 기본 묶음은 페르소나 없이 만든다(2026-12-15. 페르소나마다의 말투는 페르소나 묶음으로. 면접위원 묶음은 2026-12-15 에 없앴다)
        request.setPersona(PersonaParts.agent(null));
        request.setParts(QUESTIONS_ONLY);
        // HR면접이면 끝난 기술면접의 AI 리포트를 싣는다(2026-12-21. API 명세 4.1 previousInterviews). 없으면 보내지 않는다
        request.setPreviousInterviews(previousInterviews.partsFor(set.getApplicantNumber(), agent.getInterviewType()));
        // 확인할 점이 있으면 거기서 만든다(확인할 점 하나에서 질문 하나라 JD · 이력서로 나누지 않는다). 없으면 앞의 방식 그대로
        if (kindCurrent != null) {
            List<AgentDtos.CheckPointPart> points = new ArrayList<AgentDtos.CheckPointPart>();
            for (ExpCheckPoint c : ExpCheckPoint.of(kindCurrent)) {
                if (c.getTitle() != null) {
                    points.add(new AgentDtos.CheckPointPart(c.getQuestionTypeName(), c.getTitle(), c.getContent()));
                }
            }
            if (!points.isEmpty()) {
                request.setCheckPoints(points);
                request.setQuestionCount(new AgentDtos.QuestionCount(0, total));
                p.kindReportId = kindCurrent.getId();
            }
        }
        if (current != null) {
            // 쓴 사전 리포트는 늘 적는다(첨부파일이 바뀌었는지 이것으로 견준다). 요약은 2026-12-24 앞에 만든 줄에만 있다
            p.reportId = current.getId();
            if (current.getContent() != null && current.getContent().isObject()) {
                ObjectNode summary = current.getContent().deepCopy();
                summary.remove("excluded");
                request.setSummary(summary);
            }
        }
        p.request = request;
        p.agent = agent;
        return p;
    }

    private void failSet(ExpQuestionSet set, String reason, boolean retryable, LocalDateTime now) {
        boolean retry = retryable && set.getAttemptCount().intValue() < props.getGeneration().getMaxAttempts();
        set.setGenerationResult(retry ? ExpQuestionSet.RETRY : ExpQuestionSet.FAILED);
        set.setNextAttemptAt(retry ? now.plusSeconds(props.getGeneration().getRetrySeconds()) : null);
        set.setFailureReason(cut(reason, 1000));
        set.touch(AuditedRow.SYSTEM, now);
        setRepository.save(set);
    }

    /**
     * 결과를 저장한다: 질문 줄을 한꺼번에 넣고, 결과(OK · SHORT · FALLBACK)를 정하고, 이 줄을 지금 쓰는 줄로 바꾼다.
     * 돌려주는 값: 지금 쓰는 줄이 됐으면 true(질문을 하나도 못 넣어 실패로 돌렸으면 false).
     */
    private boolean saveQuestions(ExpQuestionSet set, Prepared prepared, AgentDtos.BriefingResponse response, LocalDateTime now) {
        if (ExpQuestionSet.SCOPE_SELECTED.equals(set.getRegenerationScope())) {
            Set<String> selected = selections.get(set.getId());
            return saveSelected(set, prepared, response, selected == null ? Collections.<String>emptySet() : selected, now);
        }
        int target = set.getTargetQuestionCount().intValue();
        int count = 0;
        int fallbacks = 0;
        for (AgentDtos.GeneratedQuestion g : response.getQuestions()) {
            if (count >= target) {
                break;
            }
            if (g == null || g.getText() == null || g.getText().trim().isEmpty()) {
                continue;
            }
            count++;
            if (addGenerated(set, prepared, g, count, now)) {
                fallbacks++;
            }
        }
        if (count == 0) {
            failSet(set, "AI가 질문을 하나도 만들지 못했습니다.", set.isDefaultSet(), now);
            return false;
        }
        return finish(set, prepared, response, count, target, fallbacks, now, null);
    }

    /**
     * 새 Agent 가 만든 질문(API 명세 18.5 pre_questions. 2026-12-24)을 저장한다: 기본 묶음의 줄을 넣고, 결과(OK · SHORT)를 정하고,
     * 이 줄을 지금 쓰는 줄로 바꾼다. 함께 온 질문 스타일별 판은 그 페르소나 묶음으로 바로 넣는다(판이 오지 않았거나 모자란 페르소나의 묶음은 따로 만든다).
     */
    private void saveNewQuestions(ExpQuestionSet set, Prepared prepared, NewGradAgentDtos.PreQuestionsResponse response, LocalDateTime now) {
        List<NewGradAgentDtos.Question> made = new ArrayList<NewGradAgentDtos.Question>();
        for (NewGradAgentDtos.Question g : response.getQuestions()) {
            if (g != null && g.getQuestion() != null && !g.getQuestion().trim().isEmpty()) {
                made.add(g);
            }
        }
        Collections.sort(made, new Comparator<NewGradAgentDtos.Question>() {
            @Override
            public int compare(NewGradAgentDtos.Question x, NewGradAgentDtos.Question y) {
                return Integer.compare(x.getOrder() == null ? Integer.MAX_VALUE : x.getOrder().intValue(),
                        y.getOrder() == null ? Integer.MAX_VALUE : y.getOrder().intValue());
            }
        });
        int target = set.getTargetQuestionCount().intValue();
        Map<String, Map<String, String>> ready = new HashMap<String, Map<String, String>>();
        int count = 0;
        for (NewGradAgentDtos.Question g : made) {
            if (count >= target) {
                break;
            }
            count++;
            addNew(set, prepared.agent, g, count, now, ready);
        }
        if (count == 0) {
            failSet(set, "AI가 질문을 하나도 만들지 못했습니다.", true, now);
            return;
        }
        for (NewGradAgentDtos.PersonaStatus s : orEmpty(response.getPersonaStatuses())) {
            if (s != null && !"OK".equals(s.getStatus())) {
                ready.remove(s.getPersonaId());
            }
        }
        finish(set, prepared, null, count, target, 0, now, ready);
    }

    /**
     * 새 Agent 가 만든 질문 하나(18.5 의 questions[] 한 건)와 그 예상 꼬리질문을 넣고, 함께 온 질문 스타일별 판을 ready(페르소나 ID → 줄 ID → 글)에 담는다.
     * 예상 답변 유형 · 대체 질문은 새 Agent 에 없어 비운다. 첫 질문 지수는 점수만 넣는다(까닭은 저장하지 않는다).
     */
    private void addNew(ExpQuestionSet set, AgentConfigDtos.AgentDto agent, NewGradAgentDtos.Question g, int sequence, LocalDateTime now,
            Map<String, Map<String, String>> ready) {
        int maxFollowUps = Math.max(0, agent.getMaxFollowUps());
        String who = set.getCreatedBy();
        ExpQuestion q = new ExpQuestion();
        q.setQuestionSetId(set.getId());
        q.setSequenceNumber(Integer.valueOf(sequence));
        q.setQuestionText(cut(g.getQuestion().trim(), 1000));
        // 밖에서 받은 질문 유형 ID 는 그 에이전트의 질문 유형일 때만 잇는다. "우선순위 n"은 그 유형의 순위다(같은 순위 묶음은 같은 수)
        List<AgentConfigDtos.QuestionTypeBrief> types = agent.getQuestionTypes();
        for (int i = 0; types != null && i < types.size(); i++) {
            if (types.get(i).getId().equals(g.getQuestionTypeCode())) {
                q.setQuestionTypeId(types.get(i).getId());
                q.setQuestionTypeName(cut(types.get(i).getName(), 100));
                Integer rank = questionPrepService.ranksOf(agent.getId()).get(types.get(i).getId());
                q.setQuestionTypePriority(rank != null ? rank : Integer.valueOf(i + 1));
                break;
            }
        }
        Integer score = g.getFirstQuestionIndex() == null ? null : g.getFirstQuestionIndex().getScore();
        q.setFirstQuestionScore(score == null ? null : Integer.valueOf(Math.max(0, Math.min(100, score.intValue()))));
        q.setRationale(g.getRationale() == null || g.getRationale().trim().isEmpty() ? null : cut(g.getRationale().trim(), 1000));
        q.setEvaluationGuide(g.getEvaluationGuide() == null || g.getEvaluationGuide().trim().isEmpty() ? null
                : cut(g.getEvaluationGuide().trim(), 400));
        q.stamp(who, now);
        q = questionRepository.save(q);
        // 넣은 꼬리질문이 받은 목록의 몇 번째였나(질문 스타일별 판의 꼬리질문과 순서대로 짝이다)
        List<Integer> kept = new ArrayList<Integer>();
        List<ExpQuestion> children = new ArrayList<ExpQuestion>();
        List<String> follows = orEmpty(g.getFollowUps());
        for (int i = 0; i < follows.size() && children.size() < maxFollowUps; i++) {
            if (follows.get(i) == null || follows.get(i).trim().isEmpty()) {
                continue;
            }
            ExpQuestion child = new ExpQuestion();
            child.setQuestionSetId(set.getId());
            child.setParentQuestionId(q.getId());
            child.setSequenceNumber(Integer.valueOf(children.size() + 1));
            child.setQuestionText(cut(follows.get(i).trim(), 1000));
            child.stamp(who, now);
            children.add(questionRepository.save(child));
            kept.add(Integer.valueOf(i));
        }
        for (NewGradAgentDtos.PersonaVersion v : orEmpty(g.getPersonaVersions())) {
            if (v == null || v.getPersonaId() == null) {
                continue;
            }
            putText(ready, v.getPersonaId(), q.getId(), v.getQuestion());
            for (int i = 0; i < children.size(); i++) {
                int at = kept.get(i).intValue();
                putText(ready, v.getPersonaId(), children.get(i).getId(),
                        v.getFollowUps() != null && at < v.getFollowUps().size() ? v.getFollowUps().get(at) : null);
            }
        }
    }

    private static void putText(Map<String, Map<String, String>> ready, String personaId, String rowId, String text) {
        if (text == null || text.trim().isEmpty()) {
            return;
        }
        Map<String, String> mine = ready.get(personaId);
        if (mine == null) {
            mine = new HashMap<String, String>();
            ready.put(personaId, mine);
        }
        mine.put(rowId, text.trim());
    }

    /** Agent 가 만든 질문 하나와 그 예상 꼬리 질문을 넣는다. 돌려주는 값: 대체 질문인가. */
    private boolean addGenerated(ExpQuestionSet set, Prepared prepared, AgentDtos.GeneratedQuestion g, int sequence, LocalDateTime now) {
        int maxFollowUps = Math.max(0, prepared.agent.getMaxFollowUps());
        String who = set.getCreatedBy();
        ExpQuestion q = new ExpQuestion();
        q.setQuestionSetId(set.getId());
        q.setSequenceNumber(Integer.valueOf(sequence));
        q.setQuestionText(cut(g.getText().trim(), 1000));
        String typeName = g.getCategory() == null ? "" : g.getCategory().trim();
        q.setQuestionTypeName(typeName.isEmpty() ? null : cut(typeName, 100));
        // Agent 는 질문 유형의 이름만 돌려준다: 그 에이전트의 질문 유형 가운데 이름이 같은 것을 찾아 잇는다(없으면 비운다)
        // "우선순위 n"은 그 유형의 순위다(같은 순위 묶음은 같은 수. 2026-12-14). 순위를 못 찾으면 목록 위치
        List<AgentConfigDtos.QuestionTypeBrief> types = prepared.agent.getQuestionTypes();
        for (int i = 0; types != null && i < types.size(); i++) {
            if (types.get(i).getName().equals(typeName)) {
                q.setQuestionTypeId(types.get(i).getId());
                Integer rank = questionPrepService.ranksOf(prepared.agent.getId()).get(types.get(i).getId());
                q.setQuestionTypePriority(rank != null ? rank : Integer.valueOf(i + 1));
                break;
            }
        }
        q.setFallback(Boolean.valueOf(g.isFallback()));
        // 확인할 점에서 만든 질문(대체 질문이 아닌 것)은 묶음의 면접 종류별 리포트에서 같은 질문 유형의 확인할 점을 쓴다(2026-12-15. 따로 잇지 않는다)
        if (!g.isFallback()) {
            // 첫 질문 지수 · 예상 답변 유형 · 평가 가이드(2026-12-15. 신입과 같다): 대체 질문에는 두지 않는다
            Integer score = g.getFirstScore();
            q.setFirstQuestionScore(score == null ? null : Integer.valueOf(Math.max(0, Math.min(100, score.intValue()))));
            q.setExpectedAnswerTypes(TextLines.join(g.getAnswerTypes(), 400));
            q.setEvaluationGuide(TextLines.join(g.getGuide(), 400));
        }
        q.stamp(who, now);
        q = questionRepository.save(q);
        int order = 0;
        for (String f : g.getFollowUps() == null ? new ArrayList<String>() : g.getFollowUps()) {
            if (order >= maxFollowUps) {
                break;
            }
            if (f == null || f.trim().isEmpty()) {
                continue;
            }
            order++;
            ExpQuestion child = new ExpQuestion();
            child.setQuestionSetId(set.getId());
            child.setParentQuestionId(q.getId());
            child.setSequenceNumber(Integer.valueOf(order));
            child.setQuestionText(cut(f.trim(), 1000));
            child.stamp(who, now);
            questionRepository.save(child);
        }
        return g.isFallback();
    }

    /**
     * 고른 질문만 다시 만든 묶음을 저장한다: 바탕 묶음의 질문을 순서대로 훑으며 고른 질문은 Agent 가 새로 만든 질문으로 바꾸고
     * (같은 질문 유형의 것을 먼저, 없으면 남은 것), 나머지는 예상 꼬리 질문과 함께 그대로 옮겨 적는다. 질문의 수와 순서는 바탕과 같다.
     * 새로 만든 질문이 하나도 없으면 실패다(다시 시도하지 않는다).
     */
    private boolean saveSelected(ExpQuestionSet set, Prepared prepared, AgentDtos.BriefingResponse response, Set<String> selected,
            LocalDateTime now) {
        List<ExpQuestion> base = new ArrayList<ExpQuestion>(
                questionRepository.findByQuestionSetIdInAndDeletedFalse(Collections.singletonList(set.getBaseQuestionSetId())));
        Collections.sort(base, new Comparator<ExpQuestion>() {
            @Override
            public int compare(ExpQuestion x, ExpQuestion y) {
                return Integer.compare(x.getSequenceNumber().intValue(), y.getSequenceNumber().intValue());
            }
        });
        Map<String, List<ExpQuestion>> children = new HashMap<String, List<ExpQuestion>>();
        for (ExpQuestion q : base) {
            if (q.getParentQuestionId() != null) {
                List<ExpQuestion> list = children.get(q.getParentQuestionId());
                if (list == null) {
                    list = new ArrayList<ExpQuestion>();
                    children.put(q.getParentQuestionId(), list);
                }
                list.add(q);
            }
        }
        List<AgentDtos.GeneratedQuestion> fresh = new ArrayList<AgentDtos.GeneratedQuestion>();
        for (AgentDtos.GeneratedQuestion g : response.getQuestions()) {
            if (g != null && g.getText() != null && !g.getText().trim().isEmpty()) {
                fresh.add(g);
            }
        }
        String who = set.getCreatedBy();
        int count = 0;
        int made = 0;
        int fallbacks = 0;
        for (ExpQuestion old : base) {
            if (old.getParentQuestionId() != null) {
                continue;
            }
            count++;
            AgentDtos.GeneratedQuestion g = null;
            if (selected.contains(old.getId()) && !fresh.isEmpty()) {
                int at = 0;
                for (int i = 0; i < fresh.size(); i++) {
                    String category = fresh.get(i).getCategory() == null ? "" : fresh.get(i).getCategory().trim();
                    if (!category.isEmpty() && category.equals(old.getQuestionTypeName())) {
                        at = i;
                        break;
                    }
                }
                g = fresh.remove(at);
            }
            if (g != null) {
                made++;
                if (addGenerated(set, prepared, g, count, now)) {
                    fallbacks++;
                }
                continue;
            }
            // 그대로 옮겨 적는다(고르지 않았거나, 고른 것을 바꿀 새 질문이 모자란다)
            ExpQuestion copy = copyOf(old, set.getId(), null, count, who, now);
            if (copy.isFallback()) {
                fallbacks++;
            }
            int order = 0;
            // 고른 예상 꼬리질문(질문 ID#f순번)은 새로 받은 글로 바꾼다(2026-12-09). 받은 글이 모자라면 그대로 옮겨 적는다
            Map<String, List<String>> redone = followUpResults.get(set.getId());
            List<String> freshExpQuestion = redone == null || redone.get(old.getId()) == null ? new ArrayList<String>()
                    : new ArrayList<String>(redone.get(old.getId()));
            for (ExpQuestion child : children.get(old.getId()) == null ? new ArrayList<ExpQuestion>() : children.get(old.getId())) {
                String key = old.getId() + "#f" + order;
                order++;
                if (selected.contains(key) && !freshExpQuestion.isEmpty()) {
                    made++;
                    ExpQuestion redo = new ExpQuestion();
                    redo.setQuestionSetId(set.getId());
                    redo.setParentQuestionId(copy.getId());
                    redo.setSequenceNumber(Integer.valueOf(order));
                    redo.setQuestionText(cut(freshExpQuestion.remove(0), 1000));
                    redo.stamp(who, now);
                    questionRepository.save(redo);
                    continue;
                }
                copyOf(child, set.getId(), copy.getId(), order, who, now);
            }
        }
        if (made == 0) {
            failSet(set, "AI가 고른 질문을 다시 만들지 못했습니다.", false, now);
            return false;
        }
        return finish(set, prepared, response, count, count, fallbacks, now, null);
    }

    private ExpQuestion copyOf(ExpQuestion old, String setId, String parentId, int sequence, String who, LocalDateTime now) {
        ExpQuestion q = new ExpQuestion();
        q.setQuestionSetId(setId);
        q.setParentQuestionId(parentId);
        q.setCopiedFromQuestionId(old.getId());
        q.setSequenceNumber(Integer.valueOf(sequence));
        q.setQuestionText(old.getQuestionText());
        q.setQuestionTypeId(old.getQuestionTypeId());
        q.setQuestionTypeName(old.getQuestionTypeName());
        q.setQuestionTypePriority(old.getQuestionTypePriority());
        q.setFallback(Boolean.valueOf(old.isFallback()));
        q.setFirstQuestionScore(old.getFirstQuestionScore());
        q.setExpectedAnswerTypes(old.getExpectedAnswerTypes());
        q.setEvaluationGuide(old.getEvaluationGuide());
        q.setRationale(old.getRationale());
        q.stamp(who, now);
        return questionRepository.save(q);
    }

    /**
     * 결과(OK · SHORT · FALLBACK)를 정하고 이 줄을 지금 쓰는 줄로 바꾼다(같은 쪽의 앞 줄은 지난 줄로). 늘 true.
     * response 가 null 이면 새 Agent 가 만든 것이다(모델 이름을 알려 주지 않는다). ready 는 함께 온 질문 스타일별 판(없으면 null).
     */
    private boolean finish(ExpQuestionSet set, Prepared prepared, AgentDtos.BriefingResponse response, int count, int target, int fallbacks,
            LocalDateTime now, Map<String, Map<String, String>> ready) {
        for (ExpQuestionSet other : setRepository.findByApplicantNumberInAndDeletedFalse(Collections.singletonList(set.getApplicantNumber()))) {
            if (other.isCurrent() && !other.getId().equals(set.getId()) && other.getAgentId().equals(set.getAgentId())
                    && other.isDefaultSet() == set.isDefaultSet()) {
                other.setCurrent(Boolean.FALSE);
                other.touch(AuditedRow.SYSTEM, now);
                setRepository.save(other);
            }
        }
        if (fallbacks > 0) {
            set.setGenerationResult(ExpQuestionSet.FALLBACK);
            set.setFailureReason("AI가 만들지 못한 질문 " + fallbacks + "개에 대체 질문을 넣었습니다.");
        } else if (count < target) {
            set.setGenerationResult(ExpQuestionSet.SHORT);
            set.setFailureReason("AI가 질문 " + target + "개 가운데 " + count + "개만 만들었습니다.");
        } else {
            set.setGenerationResult(ExpQuestionSet.OK);
            set.setFailureReason(null);
        }
        set.setPreInterviewReportId(prepared.reportId);
        set.setKindReportId(prepared.kindReportId);
        set.setAiModelName(response == null ? null : cut(response.getModel(), 100));
        set.setPromptVersion(response == null ? PROMPT_NEW_QUESTIONS : PROMPT_QUESTIONS);
        set.setGeneratedAt(now);
        set.setCurrent(Boolean.TRUE);
        set.touch(AuditedRow.SYSTEM, now);
        setRepository.save(set);
        if (set.isDefaultSet()) {
            startPersonaSets(set, null, now, ready);
        }
        return true;
    }

    // ---- 페르소나 묶음(2026-12-15. API 명세 11.3 "페르소나 묶음". 신입 P025 와 같다) ----

    /**
     * 기본 묶음 base 가 지금 쓰는 줄이 되면(부르는 쪽 트랜잭션 안에서) 페르소나마다 페르소나 묶음을 만드는 중으로 넣고, 커밋 뒤 돌린다.
     * personaIds 가 null 이면 사용 중인 모든 페르소나. 넣은 묶음 수를 돌려준다.
     */
    int startPersonaSets(ExpQuestionSet base, Collection<String> personaIds, LocalDateTime now) {
        return startPersonaSets(base, personaIds, now, null);
    }

    /**
     * ready(페르소나 ID → 기본 줄 ID → 글)와 앞 페르소나 묶음에서 옮겨 적을 글로 모든 줄이 채워지는 페르소나의 묶음은 Agent 를 따로 부르지 않고
     * 바로 넣는다(2026-12-24). 나머지는 만드는 중으로 두고 커밋 뒤 돌린다.
     */
    private int startPersonaSets(ExpQuestionSet base, Collection<String> personaIds, LocalDateTime now, Map<String, Map<String, String>> ready) {
        List<String> targets = personaIds == null ? enabledPersonaIds() : new ArrayList<String>(personaIds);
        final List<String> ids = new ArrayList<String>();
        for (String personaId : targets) {
            ExpQuestionSet set = new ExpQuestionSet();
            set.setApplicantNumber(base.getApplicantNumber());
            set.setAgentId(base.getAgentId());
            set.setPersonaId(personaId);
            set.setDefaultQuestionSetId(base.getId());
            set.setPreInterviewReportId(base.getPreInterviewReportId());
            set.setKindReportId(base.getKindReportId());
            set.setTargetQuestionCount(base.getTargetQuestionCount());
            set.setGenerationResult(ExpQuestionSet.RUNNING);
            set.setCreationCause(base.getCreationCause());
            set.setLastAttemptedAt(now);
            set.stamp(AuditedRow.SYSTEM, now);
            set = setRepository.save(set);
            Map<String, String> texts = ready == null ? null : ready.get(personaId);
            PersonaPlan plan = texts == null ? null : personaPlan(set);
            if (plan != null && plan.blocked == null && covers(plan, texts)) {
                savePersona(set, plan, texts, null, PROMPT_NEW_QUESTIONS, now);
            } else {
                ids.add(set.getId());
            }
        }
        afterCommit(new Runnable() {
            @Override
            public void run() {
                for (String id : ids) {
                    kickSet(id);
                }
            }
        });
        return targets.size();
    }

    /** 말투를 바꿀 것: 기본 묶음의 준비된 질문마다 그 줄과 꼬리질문, 그리고 앞 페르소나 묶음에서 옮겨 적을 수 있으면 그 줄들. */
    private static final class PersonaPlan {
        ExpQuestionSet base;
        Persona persona;
        AgentConfigDtos.AgentDto agent;
        List<ExpQuestion> mains = new ArrayList<ExpQuestion>();
        Map<String, List<ExpQuestion>> children = new HashMap<String, List<ExpQuestion>>();
        /** 기본 줄 ID → 옮겨 적을 앞 페르소나 줄(그 기본 줄이 앞 기본 묶음에서 옮겨 온 것이고, 앞 페르소나 묶음에 짝이 있을 때). */
        Map<String, ExpQuestion> reuse = new HashMap<String, ExpQuestion>();
        /** 말투를 바꿀 준비된 질문(기본 줄). */
        List<ExpQuestion> restyle = new ArrayList<ExpQuestion>();
        String blocked;
    }

    private boolean isPersonaSet(final String setId) {
        return Boolean.TRUE.equals(tx.execute(status -> Boolean.valueOf(setRepository.findById(setId).map(s -> s.isPersonaSet()).orElse(false))));
    }

    /** 페르소나 묶음 하나를 만든다(다른 스레드에서). 실패하면 다시 시도 기다림(시도 횟수가 남았으면). */
    private void runPersona(final String setId) {
        final PersonaPlan plan = tx.execute(status -> {
            ExpQuestionSet set = setRepository.findById(setId).orElse(null);
            if (set == null || set.isDeleted() || !ExpQuestionSet.RUNNING.equals(set.getGenerationResult())) {
                return null;
            }
            set.setLastAttemptedAt(Times.now());
            setRepository.save(set);
            return personaPlan(set);
        });
        if (plan == null) {
            return;
        }
        String error = plan.blocked;
        com.interview.agent.dto.RestyleDtos.Response response = null;
        if (error == null && !plan.restyle.isEmpty()) {
            com.interview.agent.dto.RestyleDtos.Request request = new com.interview.agent.dto.RestyleDtos.Request();
            request.setTrack(Track.EXPERIENCED);
            request.setInterviewType(ExpQuestions.interviewType(plan.agent.getInterviewType()));
            request.setPersona(PersonaParts.agent(plan.persona));
            for (ExpQuestion main : plan.restyle) {
                List<String> follows = new ArrayList<String>();
                for (ExpQuestion child : plan.children.get(main.getId())) {
                    follows.add(child.getQuestionText());
                }
                request.getQuestions().add(new com.interview.agent.dto.RestyleDtos.Question(main.getQuestionText(), follows));
            }
            try {
                response = agentClient.restyle(request);
                if (!sameShape(request, response)) {
                    error = "AI가 질문의 수를 맞추지 못했습니다.";
                }
            } catch (RuntimeException e) {
                error = message(e);
            }
        }
        final String failed = error;
        final com.interview.agent.dto.RestyleDtos.Response result = response;
        tx.execute(status -> {
            // 잠그고 읽는다(지우는 중인 불러오기를 기다린다). 지워졌으면 결과를 버린다(2026-12-17)
            ExpQuestionSet set = setRepository.findLocked(setId).orElse(null);
            if (set == null || set.isDeleted() || !ExpQuestionSet.RUNNING.equals(set.getGenerationResult())) {
                return null;
            }
            LocalDateTime now = Times.now();
            if (failed != null) {
                failSet(set, failed, plan.blocked == null, now);
            } else {
                savePersona(set, plan, result, now);
            }
            return null;
        });
    }

    private PersonaPlan personaPlan(ExpQuestionSet set) {
        PersonaPlan plan = new PersonaPlan();
        plan.base = setRepository.findById(set.getDefaultQuestionSetId()).orElse(null);
        plan.agent = agentById(set.getAgentId());
        for (Persona p : personaService.list()) {
            if (p.getId().equals(set.getPersonaId())) {
                plan.persona = p;
            }
        }
        if (plan.base == null || plan.base.isDeleted() || !plan.base.isDone()) {
            plan.blocked = "바탕이 되는 기본 질문이 없습니다.";
            return plan;
        }
        if (plan.persona == null || !plan.persona.isEnabled()) {
            plan.blocked = "쓰지 않는 질문 스타일입니다.";
            return plan;
        }
        if (plan.agent == null || ExpQuestions.interviewType(plan.agent.getInterviewType()) == null) {
            plan.blocked = "이 면접 종류는 없어 질문을 만들 수 없습니다.";
            return plan;
        }
        List<ExpQuestion> rows = questionRepository.findByQuestionSetIdInAndDeletedFalse(Collections.singletonList(plan.base.getId()));
        Collections.sort(rows, BY_SEQUENCE);
        for (ExpQuestion q : rows) {
            if (q.getParentQuestionId() == null) {
                plan.mains.add(q);
                plan.children.put(q.getId(), new ArrayList<ExpQuestion>());
            }
        }
        for (ExpQuestion q : rows) {
            if (q.getParentQuestionId() != null && plan.children.containsKey(q.getParentQuestionId())) {
                plan.children.get(q.getParentQuestionId()).add(q);
            }
        }
        // 고른 질문만 다시 만든 기본 묶음이면, 옮겨 온 질문은 그 페르소나의 앞 묶음(지금 쓰는 줄)에서 옮겨 적는다
        Map<String, ExpQuestion> previous = new HashMap<String, ExpQuestion>();
        for (ExpQuestionSet other : setRepository.findByApplicantNumberInAndDeletedFalse(Collections.singletonList(set.getApplicantNumber()))) {
            if (other.isPersonaSet() && other.isCurrent() && other.getAgentId().equals(set.getAgentId())
                    && other.getPersonaId().equals(set.getPersonaId())) {
                for (ExpQuestion q : questionRepository.findByQuestionSetIdInAndDeletedFalse(Collections.singletonList(other.getId()))) {
                    if (q.getDefaultQuestionId() != null) {
                        previous.put(q.getDefaultQuestionId(), q);
                    }
                }
            }
        }
        for (ExpQuestion main : plan.mains) {
            boolean reusable = main.getCopiedFromQuestionId() != null && previous.containsKey(main.getCopiedFromQuestionId());
            for (ExpQuestion child : plan.children.get(main.getId())) {
                reusable = reusable && child.getCopiedFromQuestionId() != null && previous.containsKey(child.getCopiedFromQuestionId());
            }
            if (reusable) {
                plan.reuse.put(main.getId(), previous.get(main.getCopiedFromQuestionId()));
                for (ExpQuestion child : plan.children.get(main.getId())) {
                    plan.reuse.put(child.getId(), previous.get(child.getCopiedFromQuestionId()));
                }
            } else {
                plan.restyle.add(main);
            }
        }
        if (plan.mains.isEmpty()) {
            plan.blocked = "바탕이 되는 기본 질문이 없습니다.";
        }
        return plan;
    }

    private static boolean sameShape(com.interview.agent.dto.RestyleDtos.Request request, com.interview.agent.dto.RestyleDtos.Response response) {
        if (response == null || response.getQuestions() == null || response.getQuestions().size() != request.getQuestions().size()) {
            return false;
        }
        for (int i = 0; i < request.getQuestions().size(); i++) {
            com.interview.agent.dto.RestyleDtos.Question got = response.getQuestions().get(i);
            if (got == null || got.getFollowUps() == null || got.getFollowUps().size() != request.getQuestions().get(i).getFollowUps().size()) {
                return false;
            }
        }
        return true;
    }

    /** 페르소나 묶음의 줄을 넣고 결과를 OK 로 둔다. 기본 묶음이 아직 지금 쓰는 줄이면 이 묶음을 그 페르소나의 지금 쓰는 줄로 바꾼다. */
    private void savePersona(ExpQuestionSet set, PersonaPlan plan, com.interview.agent.dto.RestyleDtos.Response response, LocalDateTime now) {
        Map<String, String> texts = new HashMap<String, String>();
        for (int i = 0; i < plan.restyle.size(); i++) {
            ExpQuestion main = plan.restyle.get(i);
            com.interview.agent.dto.RestyleDtos.Question mine = response.getQuestions().get(i);
            texts.put(main.getId(), mine.getText());
            List<ExpQuestion> children = plan.children.get(main.getId());
            for (int n = 0; n < children.size(); n++) {
                texts.put(children.get(n).getId(), mine.getFollowUps().get(n));
            }
        }
        savePersona(set, plan, texts, cut(response == null ? "-" : response.getModel(), 100), PROMPT_RESTYLE, now);
    }

    /** 그 줄에 쓸 글: 앞 페르소나 묶음에서 옮겨 적을 수 있으면 그 글, 아니면 texts(기본 줄 ID → 글)의 것. 없으면 null. */
    private static String textOf(PersonaPlan plan, Map<String, String> texts, String rowId) {
        ExpQuestion old = plan.reuse.get(rowId);
        return old != null ? old.getQuestionText() : texts == null ? null : texts.get(rowId);
    }

    /** 그 페르소나 묶음의 모든 줄에 쓸 글이 있는가. */
    private static boolean covers(PersonaPlan plan, Map<String, String> texts) {
        for (ExpQuestion main : plan.mains) {
            if (textOf(plan, texts, main.getId()) == null) {
                return false;
            }
            for (ExpQuestion child : plan.children.get(main.getId())) {
                if (textOf(plan, texts, child.getId()) == null) {
                    return false;
                }
            }
        }
        return true;
    }

    /** texts(기본 줄 ID → 글)로 페르소나 묶음의 줄을 넣는다. 글이 없는 줄은 기본 줄의 글을 쓴다(personaRow). */
    private void savePersona(ExpQuestionSet set, PersonaPlan plan, Map<String, String> texts, String model, String promptVersion,
            LocalDateTime now) {
        for (ExpQuestion main : plan.mains) {
            ExpQuestion copy = personaRow(main, set.getId(), null, textOf(plan, texts, main.getId()), now);
            for (ExpQuestion child : plan.children.get(main.getId())) {
                personaRow(child, set.getId(), copy.getId(), textOf(plan, texts, child.getId()), now);
            }
        }
        ExpQuestionSet base = setRepository.findById(set.getDefaultQuestionSetId()).orElse(null);
        boolean live = base != null && base.isCurrent() && !base.isDeleted();
        if (live) {
            for (ExpQuestionSet other : setRepository.findByApplicantNumberInAndDeletedFalse(Collections.singletonList(set.getApplicantNumber()))) {
                if (other.isPersonaSet() && other.isCurrent() && !other.getId().equals(set.getId()) && other.getAgentId().equals(set.getAgentId())
                        && other.getPersonaId().equals(set.getPersonaId())) {
                    other.setCurrent(Boolean.FALSE);
                    other.touch(AuditedRow.SYSTEM, now);
                    setRepository.save(other);
                }
            }
        }
        set.setGenerationResult(ExpQuestionSet.OK);
        // 그사이 기본 질문을 다시 만들었으면 이 묶음은 쓰지 않는다(새 기본 질문의 페르소나 묶음이 따로 만들어진다)
        set.setFailureReason(live ? null : "기본 질문이 그사이 바뀌어 쓰지 않습니다.");
        set.setAiModelName(model);
        set.setPromptVersion(promptVersion);
        set.setGeneratedAt(now);
        set.setCurrent(Boolean.valueOf(live));
        set.touch(AuditedRow.SYSTEM, now);
        setRepository.save(set);
    }

    /** 기본 줄과 같은 순서 · 유형 · 확인할 점 · 지수의 페르소나 줄(글만 다르다). */
    private ExpQuestion personaRow(ExpQuestion base, String setId, String parentId, String text, LocalDateTime now) {
        ExpQuestion q = new ExpQuestion();
        q.setQuestionSetId(setId);
        q.setParentQuestionId(parentId);
        q.setDefaultQuestionId(base.getId());
        q.setSequenceNumber(base.getSequenceNumber());
        q.setQuestionText(cut(text == null || text.trim().isEmpty() ? base.getQuestionText() : text.trim(), 1000));
        q.setQuestionTypeId(base.getQuestionTypeId());
        q.setQuestionTypeName(base.getQuestionTypeName());
        q.setQuestionTypePriority(base.getQuestionTypePriority());
        q.setFallback(Boolean.valueOf(base.isFallback()));
        q.setFirstQuestionScore(base.getFirstQuestionScore());
        q.setExpectedAnswerTypes(base.getExpectedAnswerTypes());
        q.setEvaluationGuide(base.getEvaluationGuide());
        q.setRationale(base.getRationale());
        q.stamp(AuditedRow.SYSTEM, now);
        return questionRepository.save(q);
    }

    private static final Comparator<ExpQuestion> BY_SEQUENCE = new Comparator<ExpQuestion>() {
        @Override
        public int compare(ExpQuestion x, ExpQuestion y) {
            return Integer.compare(x.getSequenceNumber().intValue(), y.getSequenceNumber().intValue());
        }
    };

    /**
     * 불러오기 때 빠진 페르소나 묶음 채우기(2026-12-15. API 명세 11.3): 그 지원자의 기본 묶음 ID → 이미 있는(만드는 중 · 실패 포함) 페르소나 묶음의 페르소나.
     * 사용 중인 페르소나 가운데 여기 없는 것이 만들 것이다.
     */
    Map<String, Set<String>> personaSetsByBase(String applicantId) {
        Map<String, Set<String>> out = new HashMap<String, Set<String>>();
        for (ExpQuestionSet s : setRepository.findByApplicantNumberInAndDeletedFalse(Collections.singletonList(applicantId))) {
            if (!s.isPersonaSet()) {
                continue;
            }
            Set<String> of = out.get(s.getDefaultQuestionSetId());
            if (of == null) {
                of = new java.util.HashSet<String>();
                out.put(s.getDefaultQuestionSetId(), of);
            }
            of.add(s.getPersonaId());
        }
        return out;
    }

    /** 사용 중인 페르소나 ID(만든 순서). */
    List<String> enabledPersonaIds() {
        List<String> ids = new ArrayList<String>();
        for (Persona p : personaService.list()) {
            if (p.isEnabled()) {
                ids.add(p.getId());
            }
        }
        return ids;
    }

    // ---- 다시 시도 · 멈춘 줄 ----

    /**
     * 주기적으로 본다({@link ExpGenerationRunner#poll}): 다시 시도할 때가 된 줄을 다시 돌리고, 만드는 중인 채 너무 오래된 줄(서버가 멈췄다)은 오류로 친다.
     * 돌려주는 값: 다시 돌린 줄 수.
     */
    public int sweep(final LocalDateTime now) {
        final List<String> reports = new ArrayList<String>();
        final List<String> kinds = new ArrayList<String>();
        final List<String> sets = new ArrayList<String>();
        tx.execute(status -> {
            LocalDateTime staleBefore = now.minusMinutes(props.getGeneration().getStaleMinutes());
            // 고른 질문만 다시 만들기는 더 일찍 멈춘 것으로 본다(2026-12-10): 두 기준 가운데 늦은 때로 읽고 줄마다 가린다
            LocalDateTime selectedStaleBefore = now.minusMinutes(props.getGeneration().getSelectedStaleMinutes());
            LocalDateTime setsBefore = selectedStaleBefore.isAfter(staleBefore) ? selectedStaleBefore : staleBefore;
            for (ExpPreInterviewReport r : reportRepository
                    .findByGenerationStatusAndLastAttemptedAtLessThanAndDeletedFalse(ExpPreInterviewReport.RUNNING, staleBefore)) {
                if (!working.contains(r.getId())) {
                    failReport(r, "서버가 멈춰 만들기가 끝나지 않았습니다.", true, now);
                }
            }
            for (ExpKindReport k : kindRepository.findByGenerationStatusAndLastAttemptedAtLessThanAndDeletedFalse(ExpPreInterviewReport.RUNNING, staleBefore)) {
                // 공통 부분을 기다리는 줄은 멈춘 것이 아니다
                if (!working.contains(k.getId()) && !commonInFlight(k.getApplicantNumber())) {
                    failKind(k, "서버가 멈춰 만들기가 끝나지 않았습니다.", true, now);
                }
            }
            for (ExpQuestionSet s : setRepository.findByGenerationResultAndLastAttemptedAtLessThanAndDeletedFalse(ExpQuestionSet.RUNNING,
                    setsBefore)) {
                boolean selected = ExpQuestionSet.SCOPE_SELECTED.equals(s.getRegenerationScope());
                if (!s.getLastAttemptedAt().isBefore(selected ? selectedStaleBefore : staleBefore)) {
                    continue;
                }
                // 사전 리포트를 기다리는 묶음은 멈춘 것이 아니다
                if (!working.contains(s.getId()) && (s.isPersonaSet() || !reportInFlight(s))) {
                    // 고른 질문만 다시 만들기는 고른 질문 ID 가 메모리에만 있어 다시 시도하지 않는다. 페르소나 묶음은 다시 시도한다(2026-12-15)
                    failSet(s, "서버가 멈춰 만들기가 끝나지 않았습니다.",
                            s.isPersonaSet() || (s.isDefaultSet() && !ExpQuestionSet.SCOPE_SELECTED.equals(s.getRegenerationScope())), now);
                }
            }
            // 다시 시도할 줄은 읽은 뒤 하나씩 조건부 UPDATE 로 가져간다: 서버가 둘이어도 한 줄은 한 서버만 돌린다
            List<String> dueReports = new ArrayList<String>();
            for (ExpPreInterviewReport r : reportRepository
                    .findByGenerationStatusAndNextAttemptAtLessThanEqualAndDeletedFalse(ExpPreInterviewReport.RETRY, now)) {
                dueReports.add(r.getId());
            }
            List<String> dueKinds = new ArrayList<String>();
            for (ExpKindReport k : kindRepository.findByGenerationStatusAndNextAttemptAtLessThanEqualAndDeletedFalse(ExpPreInterviewReport.RETRY, now)) {
                dueKinds.add(k.getId());
            }
            List<String> dueSets = new ArrayList<String>();
            for (ExpQuestionSet s : setRepository.findByGenerationResultAndNextAttemptAtLessThanEqualAndDeletedFalse(ExpQuestionSet.RETRY, now)) {
                dueSets.add(s.getId());
            }
            for (String id : dueReports) {
                if (reportRepository.claimRetry(id, now) == 1) {
                    reports.add(id);
                }
            }
            for (String id : dueKinds) {
                if (kindRepository.claimRetry(id, now) == 1) {
                    kinds.add(id);
                }
            }
            for (String id : dueSets) {
                if (setRepository.claimRetry(id, now) == 1) {
                    sets.add(id);
                }
            }
            return null;
        });
        for (String id : reports) {
            kickReport(id);
        }
        for (String id : kinds) {
            kickKind(id);
        }
        for (String id : sets) {
            kickSet(id);
        }
        return reports.size() + kinds.size() + sets.size();
    }

    private static String message(RuntimeException e) {
        String m = e.getMessage();
        return m == null || m.trim().isEmpty() ? "질문과 사전 리포트를 만들지 못했습니다." : m;
    }

    private static String cut(String s, int max) {
        return s == null || s.length() <= max ? s : s.substring(0, max);
    }
}
