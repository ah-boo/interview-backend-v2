package com.interview.experienced.generation.service;

import static com.interview.experienced.common.service.ExpStore.s;

import java.time.LocalDateTime;
import java.util.ArrayList;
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

import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.agent.AgentClient;
import com.interview.agent.dto.NewGradAgentDtos;
import com.interview.agentconfig.dto.AgentConfigDtos;
import com.interview.agentconfig.dto.InterviewType;
import com.interview.agentconfig.entity.AuditedRow;
import com.interview.agentconfig.service.AgentConfigService;
import com.interview.agentconfig.service.QuestionPrepService;
import com.interview.briefing.GenRequest;
import com.interview.briefing.GenRequestHandler;
import com.interview.briefing.GenRequests;
import com.interview.common.Times;
import com.interview.common.json.Json;
import com.interview.experienced.attachment.entity.ExpAttachment;
import com.interview.experienced.attachment.repository.ExpAttachmentRepository;
import com.interview.experienced.common.service.ExpStore;
import com.interview.experienced.common.service.ExpTypes;
import com.interview.experienced.common.service.ExperiencedProperties;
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
import com.interview.persona.service.PersonaService;

/**
 * 경력 지원자의 사전 리포트와 질문을 만든다(`docs/db-v2/20261204/experienced-db.md` 2절 9번 · 3.13 ~ 3.16절. 신입의 NewGradGeneration 과 같은 방식).
 * - 시작: 줄을 "만드는 중"으로 넣고, 트랜잭션이 끝나면 다른 스레드에서 Agent 를 부른다({@link ExpGenerationRunner}).
 * - 사전 리포트가 먼저다: 그 지원자의 사전 리포트가 만드는 중 · 다시 시도 기다림이면 기본 질문 묶음은 기다렸다가 리포트가 끝나면(성공 · 실패) 돈다.
 * - 사전 리포트를 만들 때 그때의 첨부파일을 "사전 리포트 × 첨부파일" 줄로 남긴다(쓴 파일은 USED 와 추출 회차, 못 쓴 파일은 그 까닭).
 * - 결과: 질문 줄을 한꺼번에 넣고 그 줄을 "지금 쓰는 줄"로 바꾼다(앞의 지금 쓰는 줄은 지난 줄이 된다).
 * - 오류(Agent 가 응답하지 않음 · 시간 초과 · 질문을 하나도 못 만듦): 시도 횟수가 남았으면 다시 시도 기다림, 아니면 실패. 다시 시도는 같은 줄을 고친다.
 * - 면접 방은 이 표의 질문 묶음을 바로 읽는다(ExpRoomQuestions).
 * Agent 호출은 트랜잭션 밖에서 한다. 저장만 짧은 트랜잭션으로 한다. Agent 로 가는 값에 이름은 넣지 않고, 지원자 번호는 pk(applicant_id)로만 간다(API 명세 18.5).
 * 2026-12-15(사용자 결정: 경력도 신입과 같은 구조): 만드는 순서는 ① 사전 리포트(공통 부분) → ② 면접 종류별 리포트({@link ExpKindReport}: 그 면접 종류의
 * 질문 유형마다 요약 한 칸 + 확인할 점 하나) → ③ 질문 묶음(저장된 확인할 점 하나에서 질문 하나)이다. ②는 ①이, ③은 ①과 그 면접 종류의 ②가 끝난 뒤
 * (성공 · 실패) 돈다. ②가 끝내 실패하면 질문은 확인할 점 없이 앞의 방식으로 만든다.
 * 2026-12-21(사용자 결정: HR면접은 기술면접 뒤에): HR면접(HR)의 ② · ③ 요청에는 그 지원자의 끝난 기술면접(TECH)의 AI 리포트를
 * previousInterviews 로 싣는다({@link ExpPreviousInterviews}). 언제 만들기 시작하는지(기다림)는 {@link ExpAutoGeneration} 이 정한다.
 * 2026-12-24(새 Agent 이식 4단계. API 명세 18.5): ①은 상태와 그때의 첨부파일을 적는다(2026-12-27 부터는 학력 · 경력 요약도 Agent 에 시켜 함께 넣는다. 18.7). ②가 면접 종류마다 새 Agent 의
 * /experienced/pre_report 를 불러 핵심 이력 · 검증해야 할 내용을 받는다(지원자 자료는 Agent 가 이 서버의 조회로 읽어 간다. HR면접이 보는 기술면접의
 * 결과도 그 조회의 프로필에 실린다: {@link ExpAgentLookup}). ③도 새 Agent 가 만든다(6단계: /experienced/pre_questions. 8단계: 고른 질문 · 예상 꼬리질문만
 * 다시 만들기는 /experienced/regenerate_question · regenerate_follow_up, 질문 스타일별 판만 만들기는 /experienced/persona_questions).
 * 옛 경로(브리핑 · 꼬리질문만 다시 만들기 · 말투 바꾸기)는 여기서 부르지 않는다.
 * 첨부파일에서 제대로 뽑은 글(OK)은 프로필의 「첨부파일.내용」으로 Agent 에 간다(2026-12-23 사용자 결정). 글 속의 이름 · 학교명 · 연락처는 가린다({@link com.interview.agentconfig.service.ProfileMask}).
 */
@Component
public class ExpGeneration {

    private static final Logger log = LoggerFactory.getLogger(ExpGeneration.class);
    /** 지시문 판(prompt_version). 서버가 정한 글자다(Agent 가 돌려주지 않는다). 신입과 같은 글자. 공통 줄에는 적지 않는다(2026-12-24. 학력 · 경력 요약에는 판을 두지 않았다). */
    public static final String PROMPT_KIND = "new-agent-report-v1"; // 앞: kind-report-v6(질문 유형마다 요약 한 칸 + 확인할 점 하나. 옛 Agent 의 /internal/v1/briefings)
    /** 새 Agent 가 만든 질문 · 질문 스타일별 판(API 명세 18.5. 2026-12-24). 통째로 만든 것 · 고른 것만 다시 만든 것 · 스타일 묶음 모두 이 글자다. */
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
    private final GenRequests requests;
    private final ExpAutoGeneration autoGeneration;
    private final TransactionTemplate tx;
    /** 지금 이 서버가 돌리고 있는 것. 줄에서 기다리는 것은 요청 표(ITV_GEN_REQ)에 있다(2026-12-29). */
    private final Set<String> working = ConcurrentHashMap.newKeySet();
    /** 고른 질문만 다시 만드는 묶음(범위 SELECTED)의 고른 질문 ID. 요청 안에서 만드는 동안만 둔다. */
    private final Map<String, Set<String>> selections = new ConcurrentHashMap<String, Set<String>>();
    /** 질문 스타일별 판을 따로 만드는 중인 기본 묶음(한 번의 호출이 그 기본 묶음의 만드는 중인 페르소나 묶음을 모두 채운다. 2026-12-24). */
    private final Set<String> personaBusy = ConcurrentHashMap.newKeySet();

    ExpGeneration(ExpPreInterviewReportRepository reportRepository, ExpPreInterviewReportAttachmentRepository reportFileRepository,
            ExpQuestionSetRepository setRepository, ExpQuestionRepository questionRepository, ExpKindReportRepository kindRepository,
            ExpAttachmentRepository attachmentRepository,
            ExpInterviewScheduleRepository scheduleRepository, ExpStore store, AgentConfigService agentConfigService,
            QuestionPrepService questionPrepService, PersonaService personaService, AgentClient agentClient, ExperiencedProperties props,
            GenRequests requests, @Lazy ExpAutoGeneration autoGeneration, PlatformTransactionManager transactionManager) {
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
        this.requests = requests;
        this.autoGeneration = autoGeneration;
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

    /** 요청 줄(ITV_GEN_REQ)에 세운다(2026-12-29). 차례가 오면 {@link ExpGenerationRunner#run} 이 돌린다. 이미 서 있으면 아무것도 하지 않는다. */
    private void kickReport(String reportId) {
        ExpPreInterviewReport r = reportRepository.findById(reportId).orElse(null);
        if (r != null) {
            enqueue(GenRequest.REPORT, r.getId(), null, r.getApplicantNumber(), r.getCreatedBy());
        }
    }

    private void kickKind(String kindId) {
        ExpKindReport k = kindRepository.findById(kindId).orElse(null);
        if (k != null) {
            enqueue(GenRequest.KIND, k.getId(), null, k.getApplicantNumber(), k.getCreatedBy());
        }
    }

    private void kickSet(String setId) {
        ExpQuestionSet s = setRepository.findById(setId).orElse(null);
        if (s != null) {
            enqueue(GenRequest.SET, s.getId(), null, s.getApplicantNumber(), requesterOf(s));
        }
    }

    /** 그 묶음을 만들게 한 사람. 페르소나 묶음은 서버가 넣으므로 그 기본 묶음을 만든 사람으로 본다(사람이 누른 것이 자동 뒤로 밀리지 않게). */
    private String requesterOf(ExpQuestionSet set) {
        if (!set.isPersonaSet()) {
            return set.getCreatedBy();
        }
        ExpQuestionSet base = setRepository.findById(set.getDefaultQuestionSetId()).orElse(null);
        return base == null ? set.getCreatedBy() : base.getCreatedBy();
    }

    private void enqueue(String type, String targetId, String recruitmentId, String applicantNo, String who) {
        try {
            requests.piece(GenRequest.EXPERIENCED, type, targetId, recruitmentId, applicantNo, who);
        } catch (RuntimeException e) {
            log.warn("경력 만들기를 줄에 세우지 못했습니다(멈춘 줄 확인이 다시 돌린다): {} {}", type, targetId, e);
        }
    }

    private static void afterCommit(final Runnable work) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            work.run();
            return;
        }
        // 커밋은 이 스레드가 넣는 줄의 급한 정도(GenRequests.Context)를 정한 곳을 벗어난 뒤에 올 수 있다: 지금의 것을 들고 간다
        final GenRequests.Context context = GenRequests.current();
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                GenRequests.with(context, work);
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
     * 사전 리포트의 공통 줄을 만든다(다른 스레드에서): 그때의 첨부파일을 적고, 학력 · 경력 요약을 Agent 에 시켜(지원자마다 한 번. 2026-12-27. API 명세 18.7)
     * 내용 칸에 넣는다. 면접 종류마다의 내용은 면접 종류별 줄이 각자 만든다({@link #executeKind}).
     * 요약을 못 만들면 다시 시도를 기다리고, 마지막 시도에서도 못 만들면 요약 없이 끝낸다(실패로 치지 않는다: 화면은 가져온 줄을 보인다).
     * 끝나면(성공 · 실패) 기다리던 면접 종류별 리포트와 질문 묶음을 돌린다.
     */
    void executeReport(final String reportId) {
        working.add(reportId);
        try {
            final boolean[] ended = { false };
            final String applicantId = tx.execute(status -> {
                // 잠그고 읽는다: 불러오기가 이 줄을 지우는 중이면 끝날 때까지 기다린 뒤, 지워졌으면 그만둔다(2026-12-17)
                ExpPreInterviewReport report = reportRepository.findLocked(reportId).orElse(null);
                if (report == null || report.isDeleted() || !ExpPreInterviewReport.RUNNING.equals(report.getGenerationStatus())) {
                    return null;
                }
                LocalDateTime now = Times.now();
                report.setLastAttemptedAt(now);
                recordFiles(report, now);
                // 그 지원자의 줄만 읽는다(2026-12-07. 지원자마다 부르므로 전체를 읽으면 지원자 수의 제곱으로 늘어난다)
                if (store.one(report.getApplicantNumber()).applicant(report.getApplicantNumber()) == null) {
                    ended[0] = failReport(report, "지원자 정보가 없습니다.", false, now);
                    return null;
                }
                reportRepository.save(report);
                return report.getApplicantNumber();
            });
            String error = null;
            NewGradAgentDtos.CareerSummary made = null;
            // Agent 가 지원자 번호를 조회 주소에 그대로 넣는다. 넣을 수 없는 번호는 다시 해도 같으므로 다시 시도하지 않는다
            final boolean retryable = applicantId == null || !applicantId.matches(PK_BREAKERS);
            try {
                // 오래 걸리므로 트랜잭션 밖에서 부른다
                if (!retryable) {
                    throw new IllegalStateException(PK_BROKEN);
                }
                made = applicantId == null ? null : agentClient.careerSummary(com.interview.agentconfig.dto.Track.EXPERIENCED, applicantId);
            } catch (RuntimeException e) {
                error = message(e);
            }
            final String failed = error;
            final NewGradAgentDtos.CareerSummary summary = made;
            Boolean finished = applicantId == null ? Boolean.valueOf(ended[0]) : tx.execute(status -> {
                ExpPreInterviewReport report = reportRepository.findLocked(reportId).orElse(null);
                if (report == null || report.isDeleted() || !ExpPreInterviewReport.RUNNING.equals(report.getGenerationStatus())) {
                    return Boolean.FALSE;
                }
                LocalDateTime now = Times.now();
                if (failed != null && retryable && report.getAttemptCount().intValue() < props.getGeneration().getMaxAttempts()) {
                    return Boolean.valueOf(failReport(report, failed, true, now));
                }
                if (failed != null) {
                    log.warn("경력 학력 · 경력 요약을 만들지 못해 요약 없이 끝냅니다: {} ({})", reportId, failed);
                }
                for (ExpPreInterviewReport other : reportRepository
                        .findByApplicantNumberInAndDeletedFalse(Collections.singletonList(report.getApplicantNumber()))) {
                    if (other.isCurrent() && !other.getId().equals(report.getId())) {
                        other.setCurrent(Boolean.FALSE);
                        other.touch(AuditedRow.SYSTEM, now);
                        reportRepository.save(other);
                    }
                }
                report.setContent(summary == null ? null : summary.toContent());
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
            // 오래 기다렸을 수 있다: 옛 시각 그대로 줄에 서면 다른 서버가 멈춘 줄로 친다(2026-12-27)
            LocalDateTime now = Times.now();
            for (String id : waiting) {
                setRepository.keepAlive(id, now);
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
        if (applicantId.matches(PK_BREAKERS)) {
            throw new IllegalStateException(PK_BROKEN);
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
            // 오래 기다렸을 수 있다: 옛 시각 그대로 줄에 서면 다른 서버가 멈춘 줄로 친다(2026-12-27)
            LocalDateTime now = Times.now();
            for (String id : waiting) {
                kindRepository.keepAlive(id, now);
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
            // 오래 기다렸을 수 있다: 옛 시각 그대로 줄에 서면 다른 서버가 멈춘 줄로 친다(2026-12-27)
            LocalDateTime now = Times.now();
            for (String id : waiting) {
                setRepository.keepAlive(id, now);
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
        /** 고른 질문만 다시 만들 때 보내는 바탕 묶음의 질문 전체(새 Agent. API 명세 18.5. 2026-12-24). 대상은 부를 때마다 넣는다. */
        NewGradAgentDtos.ExistingRequest existing;
        /** 질문 전체를 만들 때의 요청(새 Agent. API 명세 18.5. 2026-12-24). */
        NewGradAgentDtos.PreQuestionsRequest questions;
        AgentConfigDtos.AgentDto agent;
        String reportId;
        /** 만들 때 쓴 면접 종류별 리포트(2026-12-15). 질문은 이 리포트에서 같은 질문 유형의 확인할 점을 찾는다. */
        String kindReportId;
        /** 만들 수 없는 까닭(다시 시도해도 같다). */
        String blocked;
    }

    /** Agent 가 지원자 번호를 조회 주소에 그대로 넣는다: 주소를 깨는 글자가 있으면 보내지 않는다. */
    private static final String PK_BREAKERS = ".*[/?#%].*";
    private static final String PK_BROKEN = "지원자 번호에 / ? # % 가 있어 AI 에 보낼 수 없습니다.";

    /** 고른 것을 다시 만든 결과: 바탕 묶음의 질문 ID → 새 질문, "질문 ID#f순번(0부터)" → 새 예상 꼬리질문. */
    private static final class Redone {
        final Map<String, NewGradAgentDtos.Question> mains = new HashMap<String, NewGradAgentDtos.Question>();
        final Map<String, NewGradAgentDtos.RegenerateFollowUpResponse> follows = new HashMap<String, NewGradAgentDtos.RegenerateFollowUpResponse>();
        /** 마지막으로 만들지 못한 까닭(하나도 못 만들었을 때 실패 까닭으로 쓴다). */
        String error;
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
        selections.put(setId, selected);
        try {
            requests.piece(GenRequest.EXPERIENCED, GenRequest.SELECTED, setId, null, applicantId, who);
        } catch (RuntimeException e) {
            selections.remove(setId);
            log.warn("경력 고른 질문 다시 만들기를 줄에 세우지 못했습니다: {}", setId, e);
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
        }
        recheck(applicantOfSet(setId));
    }

    /**
     * 고른 질문 · 예상 꼬리질문을 하나씩 다시 만든다(2026-12-24. 새 Agent 의 regenerate_question · regenerate_follow_up. API 명세 18.5. 신입과 같다).
     * 질문을 고르면 그 꼬리질문도 함께 새로 온다. 한 건을 만들면 요청의 질문 목록에도 새 글을 넣어 다음 건이 그 글과 겹치지 않게 한다.
     * 만들지 못한 건은 건너뛴다(저장에서 앞의 것을 그대로 옮겨 적는다).
     */
    private Redone redo(String setId, Prepared prepared, Set<String> picked) {
        Redone out = new Redone();
        for (NewGradAgentDtos.ExistingQuestion q : prepared.existing.getQuestions()) {
            if (!picked.contains(q.getQuestionId())) {
                continue;
            }
            try {
                NewGradAgentDtos.RegenerateQuestionResponse response = agentClient.experiencedRegenerateQuestion(targeting(prepared.existing, q, null));
                NewGradAgentDtos.Question made = response == null ? null : response.getQuestion();
                if (made == null || made.getQuestion() == null || made.getQuestion().trim().isEmpty()) {
                    continue;
                }
                out.mains.put(q.getQuestionId(), made);
                q.setQuestion(made.getQuestion().trim());
                List<NewGradAgentDtos.ExistingFollowUp> follows = new ArrayList<NewGradAgentDtos.ExistingFollowUp>();
                for (String f : orEmpty(made.getFollowUps())) {
                    follows.add(new NewGradAgentDtos.ExistingFollowUp(null, f));
                }
                q.setFollowUps(follows);
            } catch (RuntimeException e) {
                out.error = message(e);
                log.warn("경력 질문을 다시 만들지 못했습니다: {} ({})", setId, out.error);
            }
        }
        for (NewGradAgentDtos.ExistingQuestion q : prepared.existing.getQuestions()) {
            if (picked.contains(q.getQuestionId())) {
                continue;
            }
            for (int i = 0; i < q.getFollowUps().size(); i++) {
                String key = q.getQuestionId() + "#f" + i;
                if (!picked.contains(key)) {
                    continue;
                }
                try {
                    NewGradAgentDtos.RegenerateFollowUpResponse response = agentClient
                            .experiencedRegenerateFollowUp(targeting(prepared.existing, q, Integer.valueOf(i + 1)));
                    if (response == null || response.getText() == null || response.getText().trim().isEmpty()) {
                        continue;
                    }
                    out.follows.put(key, response);
                    q.getFollowUps().get(i).setText(response.getText().trim());
                } catch (RuntimeException e) {
                    out.error = message(e);
                    log.warn("경력 예상 꼬리질문을 다시 만들지 못했습니다: {} ({})", setId, out.error);
                }
            }
        }
        return out;
    }

    /** 같은 질문 목록에 대상만 넣은 요청(부를 때마다 새로 만든다). */
    private static NewGradAgentDtos.ExistingRequest targeting(NewGradAgentDtos.ExistingRequest base, NewGradAgentDtos.ExistingQuestion target,
            Integer followUpOrder) {
        NewGradAgentDtos.ExistingRequest request = new NewGradAgentDtos.ExistingRequest();
        request.setApplicantId(base.getApplicantId());
        request.setDetailType(base.getDetailType());
        request.setInterviewType(base.getInterviewType());
        request.setQuestions(base.getQuestions());
        request.setTargetQuestionId(target.getQuestionId());
        request.setTargetFollowUpOrder(followUpOrder);
        return request;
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
        NewGradAgentDtos.PreQuestionsResponse made = null;
        Redone redone = null;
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
            Set<String> picked = selections.get(setId);
            redone = redo(setId, prepared, picked == null ? Collections.<String>emptySet() : picked);
        }
        final String failed = error;
        final NewGradAgentDtos.PreQuestionsResponse fresh = made;
        final Redone again = redone;
        tx.execute(status -> {
            // 잠그고 읽는다(지우는 중인 불러오기를 기다린다). 지워졌으면 결과를 버린다(2026-12-17)
            ExpQuestionSet set = setRepository.findLocked(setId).orElse(null);
            if (set == null || set.isDeleted() || !ExpQuestionSet.RUNNING.equals(set.getGenerationResult())) {
                return null;
            }
            LocalDateTime now = Times.now();
            if (failed != null) {
                failSet(set, failed, retryable && prepared.blocked == null, now);
            } else if (fresh != null) {
                saveNewQuestions(set, prepared, fresh, now);
            } else {
                saveSelected(set, prepared, again, now);
            }
            return null;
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
        // 2026-12-24: 새 Agent 에 시킨다(API 명세 18.5). 지원자 자료 · JD · 설정은 Agent 가 만드는 동안 읽어 간다
        p.agent = agent;
        p.reportId = current == null ? null : current.getId();
        p.kindReportId = kindCurrent == null ? null : kindCurrent.getId();
        if (set.getApplicantNumber().matches(PK_BREAKERS)) {
            p.blocked = PK_BROKEN;
            return p;
        }
        if (!ExpQuestionSet.SCOPE_SELECTED.equals(set.getRegenerationScope())) {
            p.questions = new NewGradAgentDtos.PreQuestionsRequest(set.getApplicantNumber(), ExpTypes.toAgent(agent.getApplicantType()),
                    type.name());
            return p;
        }
        // 고른 질문만 다시 만들기: 바탕 묶음의 질문 전체를 싣는다
        List<ExpQuestion> base = new ArrayList<ExpQuestion>(
                questionRepository.findByQuestionSetIdInAndDeletedFalse(Collections.singletonList(set.getBaseQuestionSetId())));
        Collections.sort(base, BY_SEQUENCE);
        p.existing = existingRequest(set, agent, base);
        if (p.existing.getQuestions().isEmpty()) {
            p.blocked = "다시 만들 질문이 없습니다.";
        }
        return p;
    }

    /** 다시 만들기 · 질문 스타일별 판 요청(API 명세 18.5): rows(순서대로)의 질문과 그 꼬리질문. 질문 · 꼬리질문의 pk 는 그 줄의 ID 다. */
    private static NewGradAgentDtos.ExistingRequest existingRequest(ExpQuestionSet set, AgentConfigDtos.AgentDto agent, List<ExpQuestion> rows) {
        NewGradAgentDtos.ExistingRequest request = new NewGradAgentDtos.ExistingRequest();
        request.setApplicantId(set.getApplicantNumber());
        request.setDetailType(ExpTypes.toAgent(agent.getApplicantType()));
        request.setInterviewType(ExpQuestions.interviewType(agent.getInterviewType()).name());
        Map<String, NewGradAgentDtos.ExistingQuestion> mains = new HashMap<String, NewGradAgentDtos.ExistingQuestion>();
        for (ExpQuestion q : rows) {
            if (q.getParentQuestionId() == null) {
                NewGradAgentDtos.ExistingQuestion main = new NewGradAgentDtos.ExistingQuestion();
                main.setQuestionId(q.getId());
                main.setOrder(q.getSequenceNumber());
                main.setQuestionTypeCode(q.getQuestionTypeId());
                main.setQuestion(q.getQuestionText());
                request.getQuestions().add(main);
                mains.put(q.getId(), main);
            }
        }
        for (ExpQuestion q : rows) {
            if (q.getParentQuestionId() != null && mains.containsKey(q.getParentQuestionId())) {
                mains.get(q.getParentQuestionId()).getFollowUps().add(new NewGradAgentDtos.ExistingFollowUp(q.getId(), q.getQuestionText()));
            }
        }
        return request;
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
        finish(set, prepared, count, target, 0, now, ready);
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
                : cut(g.getEvaluationGuide().trim(), 1000));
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

    /**
     * 고른 질문만 다시 만든 묶음을 저장한다: 바탕 묶음의 질문을 순서대로 훑으며 다시 만든 질문 · 예상 꼬리질문은 새 글로 바꾸고,
     * 나머지는 그대로 옮겨 적는다. 질문의 수와 순서는 바탕과 같다. 새로 만든 것이 하나도 없으면 실패다(다시 시도하지 않는다).
     * 새 글의 질문 스타일별 판은 함께 왔으므로(2026-12-24) 페르소나 묶음도 바로 넣는다(옮겨 적은 줄은 앞 페르소나 묶음의 글을 쓴다).
     */
    private void saveSelected(ExpQuestionSet set, Prepared prepared, Redone redone, LocalDateTime now) {
        List<ExpQuestion> base = new ArrayList<ExpQuestion>(
                questionRepository.findByQuestionSetIdInAndDeletedFalse(Collections.singletonList(set.getBaseQuestionSetId())));
        Collections.sort(base, BY_SEQUENCE);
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
        String who = set.getCreatedBy();
        Map<String, Map<String, String>> ready = new HashMap<String, Map<String, String>>();
        int count = 0;
        int made = 0;
        int fallbacks = 0;
        for (ExpQuestion old : base) {
            if (old.getParentQuestionId() != null) {
                continue;
            }
            count++;
            NewGradAgentDtos.Question g = redone.mains.get(old.getId());
            if (g != null) {
                made++;
                // 질문 유형 · 순서는 대상 질문의 값 그대로 온다(18.5)
                addNew(set, prepared.agent, g, count, now, ready);
                continue;
            }
            // 그대로 옮겨 적는다(고르지 않았거나 다시 만들지 못했다)
            ExpQuestion copy = copyOf(old, set.getId(), null, count, who, now);
            if (copy.isFallback()) {
                fallbacks++;
            }
            int order = 0;
            for (ExpQuestion child : children.get(old.getId()) == null ? new ArrayList<ExpQuestion>() : children.get(old.getId())) {
                NewGradAgentDtos.RegenerateFollowUpResponse fresh = redone.follows.get(old.getId() + "#f" + order);
                order++;
                if (fresh == null) {
                    copyOf(child, set.getId(), copy.getId(), order, who, now);
                    continue;
                }
                made++;
                ExpQuestion redo = new ExpQuestion();
                redo.setQuestionSetId(set.getId());
                redo.setParentQuestionId(copy.getId());
                redo.setSequenceNumber(Integer.valueOf(order));
                redo.setQuestionText(cut(fresh.getText().trim(), 1000));
                redo.stamp(who, now);
                redo = questionRepository.save(redo);
                for (NewGradAgentDtos.FollowUpVersion v : orEmpty(fresh.getPersonaVersions())) {
                    if (v != null && v.getPersonaId() != null) {
                        putText(ready, v.getPersonaId(), redo.getId(), v.getText());
                    }
                }
            }
        }
        if (made == 0) {
            failSet(set, redone.error != null ? redone.error : "AI가 고른 질문을 다시 만들지 못했습니다.", false, now);
            return;
        }
        finish(set, prepared, count, count, fallbacks, now, ready);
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
     * 결과(OK · SHORT · FALLBACK)를 정하고 이 줄을 지금 쓰는 줄로 바꾼다(같은 쪽의 앞 줄은 지난 줄로).
     * 새 Agent 는 모델 이름을 알려 주지 않는다. ready 는 함께 온 질문 스타일별 판(없으면 null).
     */
    private void finish(ExpQuestionSet set, Prepared prepared, int count, int target, int fallbacks, LocalDateTime now,
            Map<String, Map<String, String>> ready) {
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
        set.setAiModelName(null);
        set.setPromptVersion(PROMPT_NEW_QUESTIONS);
        set.setGeneratedAt(now);
        set.setCurrent(Boolean.TRUE);
        set.touch(AuditedRow.SYSTEM, now);
        setRepository.save(set);
        if (set.isDefaultSet()) {
            startPersonaSets(set, null, now, ready);
        }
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
     * 바로 넣는다(2026-12-24). 나머지는 만드는 중으로 두고 커밋 뒤 한 번에 만든다(runPersona 가 그 기본 묶음의 것을 모두 채운다).
     */
    private int startPersonaSets(ExpQuestionSet base, Collection<String> personaIds, LocalDateTime now, Map<String, Map<String, String>> ready) {
        List<String> targets = personaIds == null ? enabledPersonaIds() : new ArrayList<String>(personaIds);
        // 기다리는 묶음을 모두 줄에 세운다(2026-12-27): 하나만 세우면 나머지는 이 서버가 맡은 줄로 표시되지 않아, 줄이 길면 멈춘 줄로 잘못 친다.
        // 먼저 도는 일이 함께 채우고(runPersona) 나머지 일은 할 것이 없어 바로 끝난다
        final List<String> waiting = new ArrayList<String>();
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
            PersonaPlan plan = personaPlan(set);
            Map<String, String> texts = ready == null ? null : ready.get(personaId);
            if (plan.blocked == null && covers(plan, texts)) {
                savePersona(set, plan, texts, now);
            } else {
                waiting.add(set.getId());
            }
        }
        afterCommit(new Runnable() {
            @Override
            public void run() {
                for (String id : waiting) {
                    kickSet(id);
                }
            }
        });
        return targets.size();
    }

    /** 페르소나 묶음 하나에 넣을 것: 기본 묶음의 질문과 꼬리질문, 그리고 앞 페르소나 묶음에서 옮겨 적을 수 있는 줄. */
    private static final class PersonaPlan {
        ExpQuestionSet base;
        Persona persona;
        AgentConfigDtos.AgentDto agent;
        /** 기본 묶음의 모든 줄(순서대로). */
        List<ExpQuestion> rows = new ArrayList<ExpQuestion>();
        List<ExpQuestion> mains = new ArrayList<ExpQuestion>();
        Map<String, List<ExpQuestion>> children = new HashMap<String, List<ExpQuestion>>();
        /** 기본 줄 ID → 옮겨 적을 앞 페르소나 줄(그 기본 줄이 앞 기본 묶음에서 옮겨 온 것이고, 앞 페르소나 묶음에 짝이 있을 때). */
        Map<String, ExpQuestion> reuse = new HashMap<String, ExpQuestion>();
        String blocked;
    }

    private boolean isPersonaSet(final String setId) {
        return Boolean.TRUE.equals(tx.execute(status -> Boolean.valueOf(setRepository.findById(setId).map(s -> s.isPersonaSet()).orElse(false))));
    }

    /** 만드는 중인 페르소나 묶음 가운데 기본 묶음이 baseId 인 것. */
    private List<ExpQuestionSet> runningPersonaSets(String applicantNo, String baseId) {
        List<ExpQuestionSet> out = new ArrayList<ExpQuestionSet>();
        for (ExpQuestionSet s : setRepository.findByApplicantNumberInAndDeletedFalse(Collections.singletonList(applicantNo))) {
            if (baseId.equals(s.getDefaultQuestionSetId()) && ExpQuestionSet.RUNNING.equals(s.getGenerationResult())) {
                out.add(s);
            }
        }
        return out;
    }

    /**
     * 페르소나 묶음을 만든다(다른 스레드에서. 2026-12-24: 새 Agent 의 POST /experienced/persona_questions. API 명세 18.5. 신입과 같다).
     * Agent 는 한 번에 사용 중인 질문 스타일 모두의 판을 만들므로, setId 와 기본 묶음이 같은 만드는 중인 페르소나 묶음을 한 번의 호출로 함께 채운다.
     * 판이 오지 않은 질문 스타일의 묶음과 호출 실패는 다시 시도 기다림(시도 횟수가 남았으면).
     */
    private void runPersona(final String setId) {
        final ExpQuestionSet mine = tx.execute(status -> {
            ExpQuestionSet set = setRepository.findById(setId).orElse(null);
            return set == null || set.isDeleted() || !ExpQuestionSet.RUNNING.equals(set.getGenerationResult()) ? null : set;
        });
        // 같은 기본 묶음의 일이 이미 돌고 있으면 그 일이 이 묶음도 채운다(저장할 때 만드는 중인 묶음을 다시 읽는다)
        if (mine == null || !personaBusy.add(mine.getDefaultQuestionSetId())) {
            return;
        }
        final String applicantNo = mine.getApplicantNumber();
        final String baseId = mine.getDefaultQuestionSetId();
        final List<String> waiting = new ArrayList<String>();
        try {
            final NewGradAgentDtos.ExistingRequest request = tx.execute(status -> {
                NewGradAgentDtos.ExistingRequest out = null;
                LocalDateTime now = Times.now();
                for (ExpQuestionSet s : runningPersonaSets(applicantNo, baseId)) {
                    s.setLastAttemptedAt(now);
                    setRepository.save(s);
                    PersonaPlan plan = personaPlan(s);
                    if (plan.blocked != null) {
                        failSet(s, plan.blocked, false, now);
                    } else if (covers(plan, null)) {
                        // 모든 줄을 앞 페르소나 묶음에서 옮겨 적을 수 있다
                        savePersona(s, plan, null, now);
                    } else if (applicantNo.matches(PK_BREAKERS)) {
                        failSet(s, PK_BROKEN, false, now);
                    } else {
                        waiting.add(s.getId());
                        if (out == null) {
                            out = existingRequest(plan.base, plan.agent, plan.rows);
                        }
                    }
                }
                return out;
            });
            if (request == null) {
                return;
            }
            working.addAll(waiting);
            String error = null;
            NewGradAgentDtos.PersonaQuestionsResponse response = null;
            try {
                response = agentClient.experiencedPersonaQuestions(request);
            } catch (RuntimeException e) {
                error = message(e);
            }
            final String failed = error;
            final NewGradAgentDtos.PersonaQuestionsResponse result = response;
            tx.execute(status -> {
                LocalDateTime now = Times.now();
                for (ExpQuestionSet running : runningPersonaSets(applicantNo, baseId)) {
                    // 잠그고 읽는다(지우는 중인 불러오기를 기다린다). 지워졌으면 결과를 버린다(2026-12-17)
                    ExpQuestionSet s = setRepository.findLocked(running.getId()).orElse(null);
                    if (s == null || s.isDeleted() || !ExpQuestionSet.RUNNING.equals(s.getGenerationResult())) {
                        continue;
                    }
                    PersonaPlan plan = personaPlan(s);
                    Map<String, String> texts = failed != null ? null : textsOf(result, s.getPersonaId(), plan);
                    if (plan.blocked != null) {
                        failSet(s, plan.blocked, false, now);
                    } else if (failed == null && covers(plan, texts)) {
                        savePersona(s, plan, texts, now);
                    } else {
                        failSet(s, failed != null ? failed : "AI가 이 질문 스타일의 질문을 만들지 못했습니다.", true, now);
                    }
                }
                return null;
            });
        } finally {
            working.removeAll(waiting);
            personaBusy.remove(baseId);
        }
        // 저장한 뒤에 만드는 중으로 들어온 묶음(다시 시도)이 있으면 그 묶음으로 한 번 더 돈다
        List<ExpQuestionSet> late = tx.execute(status -> runningPersonaSets(applicantNo, baseId));
        if (late != null && !late.isEmpty() && !late.get(0).getId().equals(setId)) {
            kickSet(late.get(0).getId());
        }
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
        plan.rows.addAll(questionRepository.findByQuestionSetIdInAndDeletedFalse(Collections.singletonList(plan.base.getId())));
        Collections.sort(plan.rows, BY_SEQUENCE);
        for (ExpQuestion q : plan.rows) {
            if (q.getParentQuestionId() == null) {
                plan.mains.add(q);
                plan.children.put(q.getId(), new ArrayList<ExpQuestion>());
            }
        }
        for (ExpQuestion q : plan.rows) {
            if (q.getParentQuestionId() != null && plan.children.containsKey(q.getParentQuestionId())) {
                plan.children.get(q.getParentQuestionId()).add(q);
            }
        }
        // 고른 질문만 다시 만든 기본 묶음이면, 옮겨 온 줄은 그 페르소나의 앞 묶음(지금 쓰는 줄)에서 옮겨 적는다(줄마다. 2026-12-24)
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
        for (ExpQuestion q : plan.rows) {
            if (q.getCopiedFromQuestionId() != null && previous.containsKey(q.getCopiedFromQuestionId())) {
                plan.reuse.put(q.getId(), previous.get(q.getCopiedFromQuestionId()));
            }
        }
        if (plan.mains.isEmpty()) {
            plan.blocked = "바탕이 되는 기본 질문이 없습니다.";
        }
        return plan;
    }

    /** persona_questions 의 응답에서 그 페르소나의 글만 뽑는다(기본 줄 ID → 글). 꼬리질문의 수가 기본과 다른 질문은 꼬리질문을 넣지 않는다. */
    private static Map<String, String> textsOf(NewGradAgentDtos.PersonaQuestionsResponse response, String personaId, PersonaPlan plan) {
        Map<String, String> texts = new HashMap<String, String>();
        for (NewGradAgentDtos.PersonaQuestionItem item : response == null ? new ArrayList<NewGradAgentDtos.PersonaQuestionItem>()
                : orEmpty(response.getQuestions())) {
            List<ExpQuestion> children = item == null ? null : plan.children.get(item.getQuestionId());
            if (children == null) {
                continue;
            }
            for (NewGradAgentDtos.PersonaVersion v : orEmpty(item.getPersonaVersions())) {
                if (v == null || !personaId.equals(v.getPersonaId())) {
                    continue;
                }
                if (v.getQuestion() != null && !v.getQuestion().trim().isEmpty()) {
                    texts.put(item.getQuestionId(), v.getQuestion().trim());
                }
                List<String> follows = orEmpty(v.getFollowUps());
                for (int i = 0; follows.size() == children.size() && i < children.size(); i++) {
                    if (follows.get(i) != null && !follows.get(i).trim().isEmpty()) {
                        texts.put(children.get(i).getId(), follows.get(i).trim());
                    }
                }
            }
        }
        return texts;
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

    /** 페르소나 묶음의 줄을 넣고 결과를 OK 로 둔다. 기본 묶음이 아직 지금 쓰는 줄이면 이 묶음을 그 페르소나의 지금 쓰는 줄로 바꾼다. */
    private void savePersona(ExpQuestionSet set, PersonaPlan plan, Map<String, String> texts, LocalDateTime now) {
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
        set.setAiModelName(null);
        set.setPromptVersion(PROMPT_NEW_QUESTIONS);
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
     * 이 서버가 맡고 있는 줄의 시각을 새로 적는다(2026-12-25). 한 번에 하나씩 만들어 줄이 30분을 넘게 길어질 수 있고,
     * 다른 서버는 시각만 보고 멈춘 줄로 치기 때문이다. 멈춘 것으로 보는 시간의 절반이 지난 줄만 적는다.
     * 줄마다 짧은 트랜잭션으로 적는다(2026-12-27): 여러 줄을 한 트랜잭션에서 잠그면 그 지원자를 고치는 일(불러오기)과 서로 기다릴 수 있다.
     */
    private void keepAlive(LocalDateTime now) {
        LocalDateTime before = now.minusMinutes(Math.min(props.getGeneration().getStaleMinutes(), props.getGeneration().getSelectedStaleMinutes()) / 2);
        for (ExpPreInterviewReport r : reportRepository
                .findByGenerationStatusAndLastAttemptedAtLessThanAndDeletedFalse(ExpPreInterviewReport.RUNNING, before)) {
            if (working.contains(r.getId())) {
                tx.execute(status -> reportRepository.keepAlive(r.getId(), now));
            }
        }
        for (ExpKindReport k : kindRepository
                .findByGenerationStatusAndLastAttemptedAtLessThanAndDeletedFalse(ExpPreInterviewReport.RUNNING, before)) {
            if (working.contains(k.getId())) {
                tx.execute(status -> kindRepository.keepAlive(k.getId(), now));
            }
        }
        for (ExpQuestionSet s : setRepository.findByGenerationResultAndLastAttemptedAtLessThanAndDeletedFalse(ExpQuestionSet.RUNNING, before)) {
            if (working.contains(s.getId()) || selections.containsKey(s.getId())) {
                tx.execute(status -> setRepository.keepAlive(s.getId(), now));
            }
        }
    }

    /**
     * 주기적으로 본다({@link ExpGenerationRunner#poll}): 다시 시도할 때가 된 줄을 다시 돌리고, 만드는 중인 채 너무 오래된 줄(서버가 멈췄다)은 오류로 친다.
     * 돌려주는 값: 다시 돌린 줄 수.
     */
    public int sweep(final LocalDateTime now) {
        final List<String> reports = new ArrayList<String>();
        final List<String> kinds = new ArrayList<String>();
        final List<String> sets = new ArrayList<String>();
        keepAlive(now);
        final Set<String> queued = requests.queuedTargets(GenRequest.EXPERIENCED);
        tx.execute(status -> {
            LocalDateTime staleBefore = now.minusMinutes(props.getGeneration().getStaleMinutes());
            // 고른 질문만 다시 만들기는 더 일찍 멈춘 것으로 본다(2026-12-10): 두 기준 가운데 늦은 때로 읽고 줄마다 가린다
            LocalDateTime selectedStaleBefore = now.minusMinutes(props.getGeneration().getSelectedStaleMinutes());
            LocalDateTime setsBefore = selectedStaleBefore.isAfter(staleBefore) ? selectedStaleBefore : staleBefore;
            for (ExpPreInterviewReport r : reportRepository
                    .findByGenerationStatusAndLastAttemptedAtLessThanAndDeletedFalse(ExpPreInterviewReport.RUNNING, staleBefore)) {
                if (!working.contains(r.getId()) && !queued.contains(r.getId())) {
                    failReport(r, "서버가 멈춰 만들기가 끝나지 않았습니다.", true, now);
                }
            }
            for (ExpKindReport k : kindRepository.findByGenerationStatusAndLastAttemptedAtLessThanAndDeletedFalse(ExpPreInterviewReport.RUNNING, staleBefore)) {
                // 공통 부분을 기다리는 줄은 멈춘 것이 아니다
                if (!working.contains(k.getId()) && !queued.contains(k.getId()) && !commonInFlight(k.getApplicantNumber())) {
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
                // 고른 질문만 다시 만들기는 고른 질문을 가진 서버가 살려 둔다(keepAlive). 나머지는 줄에 서 있으면 멈춘 것이 아니다
                boolean alive = working.contains(s.getId()) || (selected ? selections.containsKey(s.getId()) : queued.contains(s.getId()));
                if (!alive && (s.isPersonaSet() || !reportInFlight(s))) {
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

    // ---- 요청 줄(ITV_GEN_REQ)에서 부르는 것(2026-12-29) ----

    /** 이 서버가 그 요청 줄을 돌릴 수 있는가. 고른 질문만 다시 만들기는 고른 질문을 가진 서버만 돌린다(끝난 묶음의 줄은 누구나 가져가 끝낸다). */
    boolean canRun(String type, final String targetId) {
        if (!GenRequest.SELECTED.equals(type) || selections.containsKey(targetId)) {
            return true;
        }
        return !Boolean.TRUE.equals(tx.execute(status -> Boolean.valueOf(setRepository.findById(targetId).map(s -> ExpQuestionSet.RUNNING.equals(s.getGenerationResult())).orElse(false))));
    }

    /** 요청 줄 하나를 돌린 뒤 결과 줄의 모습. */
    GenRequestHandler.Outcome outcomeOf(final String type, final String targetId) {
        return tx.execute(status -> {
            if (GenRequest.REPORT.equals(type)) {
                ExpPreInterviewReport r = reportRepository.findById(targetId).orElse(null);
                return r == null || r.isDeleted() ? GenRequestHandler.Outcome.skipped()
                        : outcome(r.getGenerationStatus(), r.getFailureReason(), r.getNextAttemptAt());
            }
            if (GenRequest.KIND.equals(type)) {
                ExpKindReport k = kindRepository.findById(targetId).orElse(null);
                return k == null || k.isDeleted() ? GenRequestHandler.Outcome.skipped()
                        : outcome(k.getGenerationStatus(), k.getFailureReason(), k.getNextAttemptAt());
            }
            ExpQuestionSet s = setRepository.findById(targetId).orElse(null);
            return s == null || s.isDeleted() ? GenRequestHandler.Outcome.skipped()
                    : outcome(s.getGenerationResult(), s.getFailureReason(), s.getNextAttemptAt());
        });
    }

    private static GenRequestHandler.Outcome outcome(String state, String reason, LocalDateTime nextAttemptAt) {
        if (ExpPreInterviewReport.RUNNING.equals(state)) {
            // 앞의 것(사전 리포트)을 기다린다: 그쪽이 끝날 때 새 줄이 선다
            return GenRequestHandler.Outcome.skipped();
        }
        if (ExpPreInterviewReport.RETRY.equals(state)) {
            return GenRequestHandler.Outcome.retry(reason, nextAttemptAt);
        }
        return ExpPreInterviewReport.FAILED.equals(state) ? GenRequestHandler.Outcome.failed(reason) : GenRequestHandler.Outcome.done();
    }

    private static String message(RuntimeException e) {
        String m = e.getMessage();
        return m == null || m.trim().isEmpty() ? "질문과 사전 리포트를 만들지 못했습니다." : m;
    }

    private static String cut(String s, int max) {
        return s == null || s.length() <= max ? s : s.substring(0, max);
    }
}
