package com.interview.newgrad.generation.service;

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
import java.util.concurrent.ConcurrentHashMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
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
import com.interview.newgrad.common.service.NewGradKinds;
import com.interview.newgrad.common.service.NewGradProperties;
import com.interview.newgrad.common.service.NewGradStore;
import com.interview.newgrad.generation.entity.NewGradKindReport;
import com.interview.newgrad.generation.entity.NewGradPreInterviewReport;
import com.interview.newgrad.generation.entity.NewGradQuestion;
import com.interview.newgrad.generation.entity.NewGradQuestionSet;
import com.interview.newgrad.generation.repository.NewGradKindReportRepository;
import com.interview.newgrad.generation.repository.NewGradPreInterviewReportRepository;
import com.interview.newgrad.generation.repository.NewGradQuestionRepository;
import com.interview.newgrad.generation.repository.NewGradQuestionSetRepository;
import com.interview.newgrad.season.entity.NewGradRecruitment;
import com.interview.newgrad.season.repository.NewGradRecruitmentRepository;
import com.interview.newgrad.season.service.NewGradSeasons;
import com.interview.persona.entity.Persona;
import com.interview.persona.service.PersonaService;

/**
 * 신입 지원자의 사전 리포트와 질문을 만든다(`docs/db-v2/20261204/new-grad-generation-db.md` 2절).
 * - 시작: 줄을 "만드는 중"으로 넣고, 트랜잭션이 끝나면 다른 스레드에서 Agent 를 부른다({@link NewGradGenerationRunner}).
 * - 사전 리포트가 먼저다: 그 지원자의 사전 리포트가 만드는 중 · 다시 시도 기다림이면 질문 묶음은 기다렸다가 리포트가 끝나면(성공 · 실패) 돈다.
 * - 결과: 질문 줄을 한꺼번에 넣고 그 줄을 "지금 쓰는 줄"로 바꾼다(앞의 지금 쓰는 줄은 지난 줄이 된다).
 * - 오류(Agent 가 응답하지 않음 · 시간 초과 · 질문을 하나도 못 만듦): 시도 횟수가 남았으면 다시 시도 기다림, 아니면 실패. 다시 시도는 같은 줄을 고친다.
 * Agent 호출은 트랜잭션 밖에서 한다. 저장만 짧은 트랜잭션으로 한다. Agent 로 가는 값에 이름은 넣지 않는다. 접수번호는 지원자 pk 로만 간다(API 명세 18.1. Agent 는 AI 에 넣기 전에 pk 를 뺀다).
 * 2026-12-24(새 Agent 로 옮김. API 명세 18장): 사전 리포트는 새 Agent 가 만든다. 지원자마다 한 번 불러 면접 종류(인성 · 직무)별
 * 리포트(핵심 이력 + 검증해야 할 내용)를 함께 받고, 면접 종류별 줄에 나눠 넣는다. 공통 부분의 줄은 상태만 들고 내용은 비운다.
 * Agent 에는 지원자 pk(시즌 ID:접수번호)와 유형만 보내고, Agent 가 지원자 자료를 조회(18.3)로 읽어 간다. 질문도 같은 날 새 Agent 로 옮겼다(면접 종류마다 한 번. 18.2).
 * 만드는 순서(2026-12-14 사용자 결정, 2026-12-24 새 Agent 에 맞춤): ① 사전 리포트(공통 부분의 줄) → ② 면접 종류별 리포트({@link NewGradKindReport}.
 * ①과 같은 호출의 결과를 나눠 받는다) → ③ 질문 묶음. ③은 ①과 그 면접 종류의 ②가 끝난 뒤(성공 · 실패) 돈다.
 * 지금 쓰는 사전 리포트가 하나도 없으면 질문을 만들지 않고 실패로 둔다(Agent 가 저장된 리포트 없이 제 조회로 만들지만, 리포트 없는 질문을 보이지 않으려는 것).
 */
@Component
public class NewGradGeneration {

    private static final Logger log = LoggerFactory.getLogger(NewGradGeneration.class);
    /** 사전 리포트의 지시문 판(prompt_version). 서버가 정한 글자다. 2026-12-24: 새 Agent 가 만든다(프롬프트는 Agent 쪽 파일). */
    public static final String PROMPT_KIND = "new-agent-report-v1"; // 앞: kind-report-v4(질문 유형마다 요약 한 칸 + 확인할 점 하나)
    /** 공통 사전 리포트 · 기본 질문 묶음 · 페르소나 묶음의 지시문 판(prompt_version, 2026-12-15). 서버가 정한 글자다. */
    static final String PROMPT_COMMON = PROMPT_KIND; // 같은 호출이다. 앞: common-report-v2
    /** 새 Agent 가 만든 질문과 그 질문 스타일별 판(2026-12-24. 지시문은 Agent 가 관리한다). 앞: questions-v2 · restyle-v1 */
    public static final String PROMPT_NEW_QUESTIONS = "new-agent-questions-v1";

    private final NewGradPreInterviewReportRepository reportRepository;
    private final NewGradQuestionSetRepository setRepository;
    private final NewGradQuestionRepository questionRepository;
    private final NewGradKindReportRepository kindRepository;
    private final NewGradRecruitmentRepository seasonRepository;
    private final NewGradStore store;
    private final NewGradSeasons seasons;
    private final AgentConfigService agentConfigService;
    private final QuestionPrepService questionPrepService;
    private final PersonaService personaService;
    private final AgentClient agentClient;
    private final NewGradProperties props;
    private final GenRequests requests;
    private final TransactionTemplate tx;
    /** 지금 이 서버가 돌리고 있는 것. 줄에서 기다리는 것은 요청 표(ITV_GEN_REQ)에 있다(2026-12-29). */
    private final Set<String> working = ConcurrentHashMap.newKeySet();
    /** 고른 질문만 다시 만드는 묶음 → 고른 질문 ID(바탕 묶음의 준비된 질문). 요청 안에서 만들고 끝나면 지운다. */
    private final Map<String, Set<String>> selections = new ConcurrentHashMap<String, Set<String>>();
    /** 이 서버에서 지금 페르소나 묶음을 만들고 있는 기본 묶음(Agent 한 번이 그 기본 묶음의 페르소나 묶음을 모두 채운다. 2026-12-24). */
    private final Set<String> personaBusy = ConcurrentHashMap.newKeySet();

    NewGradGeneration(NewGradPreInterviewReportRepository reportRepository, NewGradQuestionSetRepository setRepository,
            NewGradQuestionRepository questionRepository, NewGradKindReportRepository kindRepository,
            NewGradRecruitmentRepository seasonRepository, NewGradStore store,
            NewGradSeasons seasons, AgentConfigService agentConfigService, QuestionPrepService questionPrepService,
            PersonaService personaService, AgentClient agentClient, NewGradProperties props,
            GenRequests requests, PlatformTransactionManager transactionManager) {
        this.reportRepository = reportRepository;
        this.setRepository = setRepository;
        this.questionRepository = questionRepository;
        this.kindRepository = kindRepository;
        this.seasonRepository = seasonRepository;
        this.store = store;
        this.seasons = seasons;
        this.agentConfigService = agentConfigService;
        this.questionPrepService = questionPrepService;
        this.personaService = personaService;
        this.agentClient = agentClient;
        this.props = props;
        this.requests = requests;
        this.tx = new TransactionTemplate(transactionManager);
    }

    // ---- 시작 ----

    /**
     * 기본 질문 묶음 만들기를 시작한다(부르는 쪽의 트랜잭션 안에서). 그 지원자의 사전 리포트와 그 면접 종류의 리포트가 없거나 다시 만들 것이면
     * 그것도 함께 시작한다.
     * 같은 (에이전트, 지원자)에 만드는 중 · 다시 시도 기다림인 묶음이 있는지는 부르는 쪽이 먼저 본다.
     * who: 누른 사람의 사번(저녁 자동 생성 · 견본은 SYSTEM), cause: FIRST · APPLICANT_INFO_CHANGED · MANUAL.
     */
    NewGradQuestionSet startDefault(String recruitmentId, String applicantNo, AgentConfigDtos.AgentDto agent, String who, String cause) {
        return startDefault(recruitmentId, applicantNo, agent, who, cause, false);
    }

    /**
     * renewKind(2026-12-18. 면접 종류를 골라 "모두 다시 만들기"): 그 면접 종류의 리포트가 쓸 수 있어도 새로 만들고, 질문은 새 리포트로 만든다
     * (질문 묶음은 만드는 중인 리포트를 기다린다). 공통 부분은 앞과 같다: 없거나 다시 만들 것일 때만 만든다.
     */
    NewGradQuestionSet startDefault(String recruitmentId, String applicantNo, AgentConfigDtos.AgentDto agent, String who, String cause,
            boolean renewKind) {
        LocalDateTime now = Times.now();
        NewGradQuestionSet set = newSet(recruitmentId, applicantNo, agent, who, cause, now);
        setRepository.save(set);
        NewGradPreInterviewReport report = ensureReport(recruitmentId, applicantNo, who, now);
        // 공통 부분을 새로 만들면 그것을 보고 만드는 면접 종류별 리포트도 새로 만든다
        NewGradKindReport kind = ensureKind(recruitmentId, applicantNo, agent.getId(), report != null || renewKind, who, now);
        final String setId = set.getId();
        final String reportId = report == null ? null : report.getId();
        final String kindId = kind == null ? null : kind.getId();
        afterCommit(new Runnable() {
            @Override
            public void run() {
                if (reportId != null) {
                    kickReport(reportId);
                }
                if (kindId != null) {
                    kickKind(kindId);
                }
                kickSet(setId);
            }
        });
        return set;
    }

    /**
     * 사전 리포트만 다시 만들기를 시작한다(부르는 쪽의 트랜잭션 안에서. 2026-12-09 관리자 지원자 팝업의 "사전 리포트 다시 만들기").
     * 질문 묶음은 건드리지 않는다. 만드는 중 · 다시 시도 기다림인 리포트가 있는지는 부르는 쪽이 먼저 본다.
     * 2026-12-14: 잠기지 않은 것만 만든다. common: 공통 부분도 만드는가, agentIds: 면접 종류별 리포트를 만들 에이전트.
     */
    public void startReport(String recruitmentId, String applicantNo, String who, boolean common, List<String> agentIds) {
        LocalDateTime now = Times.now();
        final List<String> reportIds = new ArrayList<String>();
        final List<String> kindIds = new ArrayList<String>();
        if (common) {
            NewGradPreInterviewReport report = new NewGradPreInterviewReport();
            report.setRecruitmentId(recruitmentId);
            report.setApplicantNumber(applicantNo);
            report.setCreationCause(NewGradQuestionSet.CAUSE_MANUAL);
            report.setLastAttemptedAt(now);
            report.stamp(who, now);
            reportIds.add(reportRepository.save(report).getId());
        }
        for (String agentId : agentIds) {
            kindIds.add(newKind(recruitmentId, applicantNo, agentId, NewGradQuestionSet.CAUSE_MANUAL, who, now).getId());
        }
        afterCommit(new Runnable() {
            @Override
            public void run() {
                for (String id : reportIds) {
                    kickReport(id);
                }
                for (String id : kindIds) {
                    kickKind(id);
                }
            }
        });
    }

    private NewGradKindReport newKind(String recruitmentId, String applicantNo, String agentId, String cause, String who, LocalDateTime now) {
        NewGradKindReport kind = new NewGradKindReport();
        kind.setRecruitmentId(recruitmentId);
        kind.setApplicantNumber(applicantNo);
        kind.setAgentId(agentId);
        kind.setCreationCause(cause);
        kind.setLastAttemptedAt(now);
        kind.stamp(who, now);
        return kindRepository.save(kind);
    }

    /**
     * 그 지원자 × 면접 종류의 리포트가 필요하면 만들기를 시작한다: 만드는 중인 것도 지금 쓰는 것도 없거나, 지금 쓰는 것이 "다시 만들 것"이거나,
     * 공통 부분을 새로 만들거나 면접 종류를 골라 모두 다시 만들 때(commonRenewed). 새로 시작했으면 그 줄, 아니면 null(만드는 중인 것이 있으면 그것을 쓴다).
     */
    private NewGradKindReport ensureKind(String recruitmentId, String applicantNo, String agentId, boolean commonRenewed, String who,
            LocalDateTime now) {
        NewGradKindReport current = null;
        for (NewGradKindReport k : kindRepository.findByRecruitmentIdAndApplicantNumberInAndDeletedFalse(recruitmentId,
                Collections.singletonList(applicantNo))) {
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
        if (current != null && !current.isNeedsRegeneration() && !commonRenewed) {
            return null;
        }
        String cause = current == null ? NewGradQuestionSet.CAUSE_FIRST
                : current.isNeedsRegeneration() ? NewGradQuestionSet.CAUSE_INFO_CHANGED : NewGradQuestionSet.CAUSE_MANUAL;
        return newKind(recruitmentId, applicantNo, agentId, cause, who, now);
    }

    /**
     * 목표 질문 수(2026-12-28 사용자 결정): 신입은 질문 유형마다 설정의 질문 수만큼 만든다 → 사용 중인 질문 유형 수 × 설정의 질문 수.
     * 사용 중인 유형이 없으면 설정의 질문 수(Agent 도 그때는 전체에서 그 수만큼 만든다. API 명세 18.2).
     */
    public static int targetOf(AgentConfigDtos.AgentDto agent) {
        int types = 0;
        for (AgentConfigDtos.QuestionTypeBrief type : agent.getQuestionTypes() == null
                ? Collections.<AgentConfigDtos.QuestionTypeBrief>emptyList() : agent.getQuestionTypes()) {
            if (type.isEnabled()) {
                types++;
            }
        }
        return Math.min(999, Math.max(1, Math.min(10, agent.getMaxQuestions())) * Math.max(1, types));
    }

    private static NewGradQuestionSet newSet(String recruitmentId, String applicantNo, AgentConfigDtos.AgentDto agent, String who, String cause,
            LocalDateTime now) {
        NewGradQuestionSet set = new NewGradQuestionSet();
        set.setRecruitmentId(recruitmentId);
        set.setAgentId(agent.getId());
        set.setApplicantNumber(applicantNo);
        set.setTargetQuestionCount(Integer.valueOf(targetOf(agent)));
        set.setCreationCause(cause);
        set.setLastAttemptedAt(now);
        set.stamp(who, now);
        return set;
    }

    /**
     * 그 지원자의 사전 리포트가 필요하면 만들기를 시작한다: 만드는 중인 것도 지금 쓰는 것도 없거나, 지금 쓰는 것이 "다시 만들 것"일 때.
     * 새로 시작했으면 그 줄, 아니면 null.
     */
    private NewGradPreInterviewReport ensureReport(String recruitmentId, String applicantNo, String who, LocalDateTime now) {
        NewGradPreInterviewReport current = null;
        for (NewGradPreInterviewReport r : reportRepository.findByRecruitmentIdAndApplicantNumberInAndDeletedFalse(recruitmentId,
                Collections.singletonList(applicantNo))) {
            if (r.isInFlight()) {
                return null;
            }
            if (r.isCurrent()) {
                current = r;
            }
        }
        if (current != null && !current.isNeedsRegeneration()) {
            return null;
        }
        NewGradPreInterviewReport report = new NewGradPreInterviewReport();
        report.setRecruitmentId(recruitmentId);
        report.setApplicantNumber(applicantNo);
        report.setCreationCause(current == null ? NewGradQuestionSet.CAUSE_FIRST
                : current.isNeedsRegeneration() ? NewGradQuestionSet.CAUSE_INFO_CHANGED : NewGradQuestionSet.CAUSE_MANUAL);
        report.setLastAttemptedAt(now);
        report.stamp(who, now);
        return reportRepository.save(report);
    }

    /** 요청 줄(ITV_GEN_REQ)에 세운다(2026-12-29). 차례가 오면 {@link NewGradGenerationRunner#run} 이 돌린다. 이미 서 있으면 아무것도 하지 않는다. */
    private void kickReport(String reportId) {
        NewGradPreInterviewReport r = reportRepository.findById(reportId).orElse(null);
        if (r != null) {
            enqueue(GenRequest.REPORT, r.getId(), r.getRecruitmentId(), r.getApplicantNumber(), r.getCreatedBy());
        }
    }

    private void kickSet(String setId) {
        NewGradQuestionSet s = setRepository.findById(setId).orElse(null);
        if (s != null) {
            enqueue(GenRequest.SET, s.getId(), s.getRecruitmentId(), s.getApplicantNumber(), requesterOf(s));
        }
    }

    /** 그 묶음을 만들게 한 사람. 페르소나 묶음은 서버가 넣으므로 그 기본 묶음을 만든 사람으로 본다(사람이 누른 것이 자동 뒤로 밀리지 않게). */
    private String requesterOf(NewGradQuestionSet set) {
        if (!set.isPersonaSet()) {
            return set.getCreatedBy();
        }
        NewGradQuestionSet base = setRepository.findById(set.getDefaultQuestionSetId()).orElse(null);
        return base == null ? set.getCreatedBy() : base.getCreatedBy();
    }

    private void enqueue(String type, String targetId, String recruitmentId, String applicantNo, String who) {
        try {
            requests.piece(GenRequest.NEW_GRAD, type, targetId, recruitmentId, applicantNo, who);
        } catch (RuntimeException e) {
            log.warn("신입 만들기를 줄에 세우지 못했습니다(멈춘 줄 확인이 다시 돌린다): {} {}", type, targetId, e);
        }
    }

    private void kickKind(String kindId) {
        NewGradKindReport k = kindRepository.findById(kindId).orElse(null);
        if (k != null) {
            enqueue(GenRequest.KIND, k.getId(), k.getRecruitmentId(), k.getApplicantNumber(), k.getCreatedBy());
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

    // ---- 사전 리포트 ----

    /**
     * 사전 리포트 한 줄을 만든다(다른 스레드에서). 2026-12-24: 새 Agent 를 지원자마다 한 번 부르고(API 명세 18.2), 받은 면접 종류별 리포트를
     * 기다리던 면접 종류별 줄({@link NewGradKindReport})에 나눠 넣는다. 이 줄에는 상태(만드는 중 · 다시 시도 · 실패)와
     * 학력 · 경력 요약(2026-12-27. 18.7. 못 만들었으면 비운다)이 남는다.
     * 끝나면(성공 · 실패) 기다리던 질문 묶음을 돌린다.
     */
    void executeReport(final String reportId) {
        working.add(reportId);
        try {
            final String[] target = tx.execute(status -> {
                NewGradPreInterviewReport report = reportRepository.findById(reportId).orElse(null);
                if (report == null || report.isDeleted() || !NewGradPreInterviewReport.RUNNING.equals(report.getGenerationStatus())) {
                    return null;
                }
                // 멈춘 줄을 가리는 기준은 Agent 를 부르기 시작한 때다(대기열에서 기다린 시간은 세지 않는다)
                report.setLastAttemptedAt(Times.now());
                reportRepository.save(report);
                return new String[] { report.getRecruitmentId(), report.getApplicantNumber(),
                        typeOf(report.getRecruitmentId(), report.getApplicantNumber()) };
            });
            if (target == null) {
                return;
            }
            String error = null;
            NewGradAgentDtos.CareerSummary made = null;
            NewGradAgentDtos.PreReportResponse response = null;
            try {
                response = callPreReport(target[0], target[1], target[2]);
                // 학력 · 경력 요약은 사전 리포트가 된 뒤에 부른다(18.7): 이 줄의 다시 시도는 pre_report 의 것이라, 요약이 그 횟수를 쓰지 않게 한다
                made = callCareerSummary(reportId, target[0], target[1]);
            } catch (RuntimeException e) {
                error = message(e);
            }
            final String failed = error;
            final NewGradAgentDtos.CareerSummary summary = made;
            final NewGradAgentDtos.PreReportResponse result = response;
            Boolean finished = tx.execute(status -> {
                NewGradPreInterviewReport report = reportRepository.findById(reportId).orElse(null);
                if (report == null || !NewGradPreInterviewReport.RUNNING.equals(report.getGenerationStatus())) {
                    return Boolean.FALSE;
                }
                LocalDateTime now = Times.now();
                // 이 호출의 결과를 기다리던 면접 종류별 줄: 같은 호출이라 따로 다시 부르지 않고 결과를 함께 받는다
                List<NewGradKindReport> waiting = new ArrayList<NewGradKindReport>();
                for (NewGradKindReport k : kindRepository.findByRecruitmentIdAndApplicantNumberInAndDeletedFalse(report.getRecruitmentId(),
                        Collections.singletonList(report.getApplicantNumber()))) {
                    if (k.isInFlight()) {
                        waiting.add(k);
                    }
                }
                if (failed != null) {
                    boolean done = failReport(report, failed, now);
                    if (done) {
                        failKinds(waiting, failed, now);
                    }
                    return Boolean.valueOf(done);
                }
                for (NewGradPreInterviewReport other : reportRepository.findByRecruitmentIdAndApplicantNumberInAndDeletedFalse(
                        report.getRecruitmentId(), Collections.singletonList(report.getApplicantNumber()))) {
                    if (other.isCurrent() && !other.getId().equals(report.getId())) {
                        other.setCurrent(Boolean.FALSE);
                        other.touch(AuditedRow.SYSTEM, now);
                        reportRepository.save(other);
                    }
                }
                report.setContent(summary == null ? null : summary.toContent());
                report.setAiModelName(null);
                report.setPromptVersion(PROMPT_COMMON);
                report.setGenerationStatus(NewGradPreInterviewReport.SUCCEEDED);
                report.setFailureReason(null);
                report.setGeneratedAt(now);
                report.setCurrent(Boolean.TRUE);
                report.touch(AuditedRow.SYSTEM, now);
                reportRepository.save(report);
                for (NewGradKindReport k : waiting) {
                    AgentConfigDtos.AgentDto agent = agentById(k.getAgentId());
                    // 다른 유형의 에이전트로 만들던 줄은 이 결과를 쓰지 못한다: 그 줄이 직접 부른다(executeKind)
                    if (agent != null && target[2].equals(agent.getApplicantType())) {
                        k.setPreInterviewReportId(report.getId());
                        k.setPromptVersion(PROMPT_KIND);
                        saveKind(k, agent, result, now);
                    }
                }
                return Boolean.TRUE;
            });
            if (Boolean.TRUE.equals(finished)) {
                kickWaitingKinds(reportId);
                kickWaitingSets(reportId);
            }
        } catch (RuntimeException e) {
            log.error("신입 사전 리포트 만들기가 실패했습니다: {}", reportId, e);
        } finally {
            working.remove(reportId);
        }
    }

    /** 그 지원자의 유형 코드(채용차수로 정한 것). 지원자 정보가 없으면 만들 수 없다(오류로 친다). */
    private String typeOf(String recruitmentId, String applicantNo) {
        NewGradRecruitment season = seasonRepository.findById(recruitmentId).orElse(null);
        // 그 지원자의 줄만 읽는다(2026-12-07. 저녁 자동 생성이 지원자마다 부르므로 시즌 전체를 읽으면 지원자 수의 제곱으로 늘어난다)
        NewGradStore.Snapshot data = season == null ? null : store.snapshot(season, Collections.singletonList(applicantNo));
        List<ObjectNode> rows = data == null ? new ArrayList<ObjectNode>() : data.of(NewGradKinds.APPLICANT, applicantNo);
        if (rows.isEmpty()) {
            throw new IllegalStateException("지원자 정보가 없습니다.");
        }
        return NewGradCandidates.typeCode(rows.get(0));
    }

    /** Agent 가 지원자 pk 를 조회 경로에 그대로 넣는다(18.1): 경로를 깨는 글자가 든 접수번호는 보내지 않는다. */
    private static final String PK_BREAKERS = ".*[/?#%].*";
    private static final String STUCK = "서버가 멈춰 만들기가 끝나지 않았습니다.";
    private static final String PK_BROKEN = "접수번호에 / ? # % 가 있어 AI 에 보낼 수 없습니다.";

    /** Agent 쪽 유형 코드: 공채만 이름이 다르다(18.1). */
    private static String agentType(String typeCode) {
        return "OPEN".equals(typeCode) ? "OPEN_RECRUIT" : typeCode;
    }

    /**
     * 새 Agent 에 그 지원자의 사전 리포트를 시킨다(API 명세 18.2). 오래 걸리므로 트랜잭션 밖에서 부른다. typeCode 는 우리 유형 코드다.
     * 지원자 자료는 보내지 않는다: Agent 가 만드는 동안 이 서버의 조회(18.3)를 읽어 간다.
     */
    private NewGradAgentDtos.PreReportResponse callPreReport(String recruitmentId, String applicantNo, String typeCode) {
        if (applicantNo.matches(PK_BREAKERS)) {
            throw new IllegalStateException(PK_BROKEN);
        }
        NewGradAgentDtos.PreReportResponse response = agentClient.newGradPreReport(new NewGradAgentDtos.PreReportRequest(
                recruitmentId + ":" + applicantNo, agentType(typeCode)));
        if (response == null || response.getReports() == null || response.getReports().isEmpty()) {
            throw new IllegalStateException("AI가 사전 리포트를 만들지 못했습니다.");
        }
        return response;
    }

    /**
     * 학력 · 경력 요약을 Agent 에 시킨다(지원자마다 한 번. 2026-12-27. API 명세 18.7). 못 만들면 다시 시도하지 않고 null 을 돌려 요약 없이 끝낸다
     * (실패로 치지 않는다: 화면은 올린 줄을 보인다). 다시 시도하면 이미 된 pre_report 를 또 불러야 하고, 요약 탓에 사전 리포트가 실패로 끝날 수 있다.
     */
    private NewGradAgentDtos.CareerSummary callCareerSummary(String reportId, String recruitmentId, String applicantNo) {
        try {
            if (applicantNo.matches(PK_BREAKERS)) {
                throw new IllegalStateException(PK_BROKEN);
            }
            return agentClient.careerSummary(com.interview.agentconfig.dto.Track.NEW_GRAD, recruitmentId + ":" + applicantNo);
        } catch (RuntimeException e) {
            log.warn("신입 학력 · 경력 요약을 만들지 못해 요약 없이 끝냅니다: {} ({})", reportId, message(e));
            return null;
        }
    }

    // ---- 면접 종류별 리포트(핵심 이력 + 검증해야 할 내용) ----

    /**
     * 면접 종류별 리포트 한 줄을 만든다(다른 스레드에서). 사전 리포트(공통 부분)가 만드는 중 · 다시 시도 기다림이면 기다린다: 그쪽이 끝날 때
     * 이 줄도 함께 채운다. 여기까지 오는 것은 면접 종류 하나만 다시 만들 때처럼 공통 부분 없이 시작한 줄이다: 직접 부르고 제 면접 종류의 것만 쓴다.
     * 끝나면(성공 · 실패) 기다리던 질문 묶음을 돌린다.
     */
    void executeKind(final String kindId) {
        working.add(kindId);
        final boolean[] waiting = { false };
        try {
            final String[] target = tx.execute(status -> {
                NewGradKindReport kind = kindRepository.findById(kindId).orElse(null);
                if (kind == null || kind.isDeleted() || !NewGradPreInterviewReport.RUNNING.equals(kind.getGenerationStatus())) {
                    return null;
                }
                if (commonInFlight(kind.getRecruitmentId(), kind.getApplicantNumber())) {
                    waiting[0] = true;
                    return null;
                }
                AgentConfigDtos.AgentDto agent = agentById(kind.getAgentId());
                if (agent == null || !agent.isEnabled() || NewGradQuestions.interviewType(agent.getInterviewType()) == null) {
                    throw new IllegalStateException("이 면접 종류는 없거나 사용하지 않아 면접 종류별 리포트를 만들 수 없습니다.");
                }
                typeOf(kind.getRecruitmentId(), kind.getApplicantNumber());
                kind.setLastAttemptedAt(Times.now());
                kind.setPromptVersion(PROMPT_KIND);
                kind.setPreInterviewReportId(null);
                for (NewGradPreInterviewReport r : reportRepository.findByRecruitmentIdAndApplicantNumberInAndDeletedFalse(kind.getRecruitmentId(),
                        Collections.singletonList(kind.getApplicantNumber()))) {
                    if (r.isCurrent()) {
                        kind.setPreInterviewReportId(r.getId());
                    }
                }
                kindRepository.save(kind);
                return new String[] { kind.getRecruitmentId(), kind.getApplicantNumber(), agent.getApplicantType() };
            });
            if (target == null) {
                return;
            }
            // shortcut: 두 면접 종류를 공통 부분 없이 함께 다시 만들면 Agent 를 두 번 부른다(각자 제 것만 쓴다), 그런 일이 잦아지면 한 번에 묶는다
            String error = null;
            NewGradAgentDtos.PreReportResponse response = null;
            try {
                response = callPreReport(target[0], target[1], target[2]);
            } catch (RuntimeException e) {
                error = message(e);
            }
            final String failed = error;
            final NewGradAgentDtos.PreReportResponse result = response;
            Boolean finished = tx.execute(status -> {
                NewGradKindReport kind = kindRepository.findById(kindId).orElse(null);
                if (kind == null || !NewGradPreInterviewReport.RUNNING.equals(kind.getGenerationStatus())) {
                    return Boolean.FALSE;
                }
                LocalDateTime now = Times.now();
                AgentConfigDtos.AgentDto agent = agentById(kind.getAgentId());
                if (failed != null || agent == null) {
                    return Boolean.valueOf(failKind(kind, failed != null ? failed : "이 면접 종류가 없어졌습니다.", now));
                }
                saveKind(kind, agent, result, now);
                return Boolean.TRUE;
            });
            if (Boolean.TRUE.equals(finished)) {
                kickWaitingSetsOf(kindId);
            }
        } catch (RuntimeException e) {
            log.error("신입 면접 종류별 리포트 만들기가 실패했습니다: {}", kindId, e);
        } finally {
            working.remove(kindId);
        }
        // 기다리기로 한 사이에 공통 부분이 끝났으면(그쪽의 "기다리던 줄 돌리기"가 이 줄을 건너뛰었다) 바로 다시 돌린다
        if (waiting[0] && !commonInFlightOfKind(kindId)) {
            kickKind(kindId);
        }
    }

    /** 오류를 적는다. 끝났으면(FAILED) true, 다시 시도를 기다리면 false. */
    private boolean failKind(NewGradKindReport kind, String reason, LocalDateTime now) {
        boolean retry = kind.getAttemptCount().intValue() < props.getGeneration().getMaxAttempts();
        kind.setGenerationStatus(retry ? NewGradPreInterviewReport.RETRY : NewGradPreInterviewReport.FAILED);
        kind.setNextAttemptAt(retry ? now.plusSeconds(props.getGeneration().getRetrySeconds()) : null);
        kind.setFailureReason(cut(reason, 1000));
        kind.touch(AuditedRow.SYSTEM, now);
        kindRepository.save(kind);
        return !retry;
    }

    /**
     * 응답에서 그 줄의 면접 종류 것을 골라 넣고 지금 쓰는 줄로 바꾼다(2026-12-24). 받은 차례 그대로이고 값은 자르지 않는다.
     * <br>- CARR_SUMM: 핵심 이력 [{ title, summary, evidence[{ source, quote }] }]
     * <br>- CHK_PNT: 검증해야 할 내용 [{ questionTypeId, questionTypeName, issue, reason, priority, evidence[] }]
     * <p>그 면접 종류가 응답에 없으면(쓰는 질문 유형이 없어 Agent 가 건너뛰었다) 빈 리포트다. 앞의 모양(요약 칸 · 확인할 점)은 다시 만들기 전의 줄에만 남아 있다.
     */
    private void saveKind(NewGradKindReport kind, AgentConfigDtos.AgentDto agent, NewGradAgentDtos.PreReportResponse response, LocalDateTime now) {
        Map<String, String> typeNames = new HashMap<String, String>();
        if (agent.getQuestionTypes() != null) {
            for (AgentConfigDtos.QuestionTypeBrief t : agent.getQuestionTypes()) {
                typeNames.put(t.getId(), t.getName());
            }
        }
        ArrayNode careers = com.interview.common.json.Json.array();
        ArrayNode items = com.interview.common.json.Json.array();
        for (NewGradAgentDtos.Report r : response.getReports()) {
            if (r == null || !agent.getInterviewType().equals(r.getInterviewType())) {
                continue;
            }
            for (NewGradAgentDtos.KeyCareer c : orEmpty(r.getKeyCareers())) {
                ObjectNode o = careers.addObject();
                o.put("title", c.getTitle());
                o.put("summary", c.getSummary());
                putEvidence(o, c.getEvidence());
            }
            for (NewGradAgentDtos.VerificationItem v : orEmpty(r.getVerificationItems())) {
                ObjectNode o = items.addObject();
                o.put("questionTypeId", v.getQuestionTypeCode());
                String name = typeNames.get(v.getQuestionTypeCode());
                o.put("questionTypeName", name == null ? "" : name);
                o.put("issue", v.getIssue());
                o.put("reason", v.getReason());
                o.put("priority", v.getPriority());
                putEvidence(o, v.getEvidence());
            }
        }
        kind.setSummaryItems(null);
        kind.setCareerSummary(careers);
        kind.setCheckPoints(items);
        for (NewGradKindReport other : kindRepository.findByRecruitmentIdAndApplicantNumberInAndDeletedFalse(kind.getRecruitmentId(),
                Collections.singletonList(kind.getApplicantNumber()))) {
            if (other.isCurrent() && !other.getId().equals(kind.getId()) && other.getAgentId().equals(kind.getAgentId())) {
                other.setCurrent(Boolean.FALSE);
                other.touch(AuditedRow.SYSTEM, now);
                kindRepository.save(other);
            }
        }
        kind.setAiModelName(null);
        kind.setGenerationStatus(NewGradPreInterviewReport.SUCCEEDED);
        kind.setNextAttemptAt(null);
        kind.setFailureReason(null);
        kind.setGeneratedAt(now);
        kind.setCurrent(Boolean.TRUE);
        kind.touch(AuditedRow.SYSTEM, now);
        kindRepository.save(kind);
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

    /** 그 지원자의 사전 리포트(공통 부분)가 만드는 중 · 다시 시도 기다림인가. */
    private boolean commonInFlight(String recruitmentId, String applicantNo) {
        for (NewGradPreInterviewReport r : reportRepository.findByRecruitmentIdAndApplicantNumberInAndDeletedFalse(recruitmentId,
                Collections.singletonList(applicantNo))) {
            if (r.isInFlight()) {
                return true;
            }
        }
        return false;
    }

    private boolean commonInFlightOfKind(final String kindId) {
        Boolean inFlight = tx.execute(status -> {
            NewGradKindReport kind = kindRepository.findById(kindId).orElse(null);
            return Boolean.valueOf(kind != null && commonInFlight(kind.getRecruitmentId(), kind.getApplicantNumber()));
        });
        return Boolean.TRUE.equals(inFlight);
    }

    /** 사전 리포트(공통 부분)가 끝났다: 그 지원자의 만드는 중인 면접 종류별 리포트를 돌린다. */
    private void kickWaitingKinds(final String reportId) {
        List<String> ids = tx.execute(status -> {
            List<String> waiting = new ArrayList<String>();
            NewGradPreInterviewReport report = reportRepository.findById(reportId).orElse(null);
            if (report != null) {
                for (NewGradKindReport k : kindRepository.findByRecruitmentIdAndApplicantNumberInAndDeletedFalse(report.getRecruitmentId(),
                        Collections.singletonList(report.getApplicantNumber()))) {
                    if (NewGradPreInterviewReport.RUNNING.equals(k.getGenerationStatus())) {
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

    /** 면접 종류별 리포트가 끝났다: 그 지원자 × 면접 종류의 만드는 중인 질문 묶음을 돌린다. */
    private void kickWaitingSetsOf(final String kindId) {
        List<String> ids = tx.execute(status -> {
            List<String> waiting = new ArrayList<String>();
            NewGradKindReport kind = kindRepository.findById(kindId).orElse(null);
            if (kind != null) {
                for (NewGradQuestionSet set : setRepository.findByRecruitmentIdAndApplicantNumberInAndDeletedFalse(kind.getRecruitmentId(),
                        Collections.singletonList(kind.getApplicantNumber()))) {
                    if (NewGradQuestionSet.RUNNING.equals(set.getGenerationResult()) && set.isDefaultSet()
                            && set.getAgentId().equals(kind.getAgentId())
                            && !NewGradQuestionSet.SCOPE_SELECTED.equals(set.getRegenerationScope())) {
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

    /** 오류를 적는다. 끝났으면(FAILED) true, 다시 시도를 기다리면 false. */
    private boolean failReport(NewGradPreInterviewReport report, String reason, LocalDateTime now) {
        boolean retry = report.getAttemptCount().intValue() < props.getGeneration().getMaxAttempts();
        report.setGenerationStatus(retry ? NewGradPreInterviewReport.RETRY : NewGradPreInterviewReport.FAILED);
        report.setNextAttemptAt(retry ? now.plusSeconds(props.getGeneration().getRetrySeconds()) : null);
        report.setFailureReason(cut(reason, 1000));
        report.touch(AuditedRow.SYSTEM, now);
        reportRepository.save(report);
        return !retry;
    }

    /** 사전 리포트가 끝내 실패했다: 같은 호출의 결과를 기다리던 면접 종류별 줄도 함께 실패로 끝낸다(따로 다시 부르지 않는다). */
    private void failKinds(List<NewGradKindReport> waiting, String reason, LocalDateTime now) {
        for (NewGradKindReport k : waiting) {
            k.setGenerationStatus(NewGradPreInterviewReport.FAILED);
            k.setNextAttemptAt(null);
            k.setFailureReason(cut(reason, 1000));
            k.touch(AuditedRow.SYSTEM, now);
            kindRepository.save(k);
        }
    }

    /** 사전 리포트가 끝났다: 그 지원자의 만드는 중인 질문 묶음을 돌린다. */
    private void kickWaitingSets(final String reportId) {
        List<String> ids = tx.execute(status -> {
            List<String> waiting = new ArrayList<String>();
            NewGradPreInterviewReport report = reportRepository.findById(reportId).orElse(null);
            if (report != null) {
                for (NewGradQuestionSet set : setRepository.findByRecruitmentIdAndApplicantNumberInAndDeletedFalse(report.getRecruitmentId(),
                        Collections.singletonList(report.getApplicantNumber()))) {
                    if (NewGradQuestionSet.RUNNING.equals(set.getGenerationResult()) && set.isDefaultSet()
                            && !NewGradQuestionSet.SCOPE_SELECTED.equals(set.getRegenerationScope())) {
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
        /** 처음부터 만드는 기본 묶음: 새 Agent 의 pre_questions 요청(2026-12-24). */
        NewGradAgentDtos.PreQuestionsRequest questions;
        /** 고른 질문만 다시 만드는 묶음: 바탕 묶음의 질문 전체를 실은 요청(2026-12-24. 대상은 부를 때마다 넣는다). */
        NewGradAgentDtos.ExistingRequest existing;
        AgentConfigDtos.AgentDto agent;
        String reportId;
        /** 만들 때 쓴 면접 종류별 리포트(2026-12-14). 화면은 이 리포트에서 같은 질문 유형의 확인할 점을 찾는다(2026-12-15). */
        String kindReportId;
        /** 만들 수 없는 까닭(다시 시도해도 같다). */
        String blocked;
    }

    /** 고른 것을 하나씩 다시 만든 결과: 바탕의 질문 ID → 새 질문, "질문 ID#f순번(0부터)" → 새 꼬리질문. */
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
            log.error("신입 질문 만들기가 실패했습니다: {}", setId, e);
        } finally {
            working.remove(setId);
        }
        // 기다리기로 한 사이에 사전 리포트가 끝났으면(그쪽의 "기다리던 묶음 돌리기"가 이 줄을 건너뛰었다) 바로 다시 돌린다
        if (waiting && !reportInFlight(setId)) {
            kickSet(setId);
        }
    }

    private boolean isPersonaSet(final String setId) {
        return Boolean.TRUE.equals(tx.execute(status -> Boolean.valueOf(setRepository.findById(setId).map(s -> s.isPersonaSet()).orElse(false))));
    }

    private boolean reportInFlight(final String setId) {
        Boolean inFlight = tx.execute(status -> {
            NewGradQuestionSet set = setRepository.findById(setId).orElse(null);
            return Boolean.valueOf(set != null && reportInFlight(set));
        });
        return Boolean.TRUE.equals(inFlight);
    }

    /** 그 묶음이 기다리는 것(사전 리포트의 공통 부분과 그 면접 종류의 리포트)이 만드는 중 · 다시 시도 기다림인가. */
    private boolean reportInFlight(NewGradQuestionSet set) {
        if (commonInFlight(set.getRecruitmentId(), set.getApplicantNumber())) {
            return true;
        }
        for (NewGradKindReport k : kindRepository.findByRecruitmentIdAndApplicantNumberInAndDeletedFalse(set.getRecruitmentId(),
                Collections.singletonList(set.getApplicantNumber()))) {
            if (k.isInFlight() && set.getAgentId().equals(k.getAgentId())) {
                return true;
            }
        }
        return false;
    }

    /**
     * 관리자가 기본 질문 묶음에서 고른 질문만 다시 만든다(2026-12-06. API 명세 10.3): 만드는 중인 묶음을 돌려준다(2026-12-09 바뀜).
     * 사전 리포트는 그대로다. 다시 시도하지 않는다. 트랜잭션 밖에서 부른다.
     */
    public NewGradQuestionSet regenerateSelectedDefault(final String recruitmentId, final String applicantNo, final AgentConfigDtos.AgentDto agent,
            final String who, final String baseSetId, final Set<String> selected) {
        // 2026-12-09(라 묶음 5번): 요청 안에서 기다리지 않는다. 묶음(만드는 중, 범위 SELECTED)을 저장하고 다른 스레드에 맡긴 뒤 바로 돌아온다.
        // 고른 질문 ID 는 이 서버의 메모리에만 둔다(DB 에 칸이 없다): 서버가 멈추면 그 묶음은 멈춘 줄 확인이 실패로 적는다(다시 시도하지 않는다)
        final String setId = tx.execute(status -> {
            NewGradQuestionSet set = newSet(recruitmentId, applicantNo, agent, who, NewGradQuestionSet.CAUSE_MANUAL, Times.now());
            set.setRegenerationScope(NewGradQuestionSet.SCOPE_SELECTED);
            set.setBaseQuestionSetId(baseSetId);
            // 질문의 수와 순서가 바탕과 같으니 목표 수도 바탕의 것이다(지금 설정으로 다시 세면 "5 / 15" 처럼 어긋난다. 2026-12-29)
            NewGradQuestionSet base = setRepository.findById(baseSetId).orElse(null);
            if (base != null && base.getTargetQuestionCount() != null) {
                set.setTargetQuestionCount(base.getTargetQuestionCount());
            }
            set.setLastAttemptedAt(Times.now());
            return setRepository.save(set).getId();
        });
        selections.put(setId, selected);
        try {
            requests.piece(GenRequest.NEW_GRAD, GenRequest.SELECTED, setId, recruitmentId, applicantNo, who);
        } catch (RuntimeException e) {
            selections.remove(setId);
            log.warn("신입 고른 질문 다시 만들기를 줄에 세우지 못했습니다: {}", setId, e);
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
            log.error("신입 고른 질문 다시 만들기가 실패했습니다: {}", setId, e);
            failSelected(setId, "AI가 고른 질문을 다시 만들지 못했습니다.");
        } finally {
            working.remove(setId);
            selections.remove(setId);
        }
    }

    /**
     * 고른 질문 · 예상 꼬리질문을 하나씩 다시 만든다(2026-12-24. 새 Agent 의 regenerate_question · regenerate_follow_up. API 명세 18.2).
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
                NewGradAgentDtos.RegenerateQuestionResponse response = agentClient.newGradRegenerateQuestion(targeting(prepared.existing, q, null));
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
                log.warn("신입 질문을 다시 만들지 못했습니다: {} ({})", setId, out.error);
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
                            .newGradRegenerateFollowUp(targeting(prepared.existing, q, Integer.valueOf(i + 1)));
                    if (response == null || response.getText() == null || response.getText().trim().isEmpty()) {
                        continue;
                    }
                    out.follows.put(key, response);
                    q.getFollowUps().get(i).setText(response.getText().trim());
                } catch (RuntimeException e) {
                    out.error = message(e);
                    log.warn("신입 예상 꼬리질문을 다시 만들지 못했습니다: {} ({})", setId, out.error);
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
            NewGradQuestionSet set = setRepository.findById(setId).orElse(null);
            if (set != null && NewGradQuestionSet.RUNNING.equals(set.getGenerationResult())) {
                failSet(set, reason, false, Times.now());
            }
            return null;
        });
    }

    /** 돌려주는 값: 사전 리포트를 기다리느라 아무것도 하지 않았으면 true. */
    private boolean run(final String setId, final boolean retryable) {
        final boolean[] waiting = { false };
        final Prepared prepared = tx.execute(status -> {
            NewGradQuestionSet set = setRepository.findById(setId).orElse(null);
            if (set == null || set.isDeleted() || !NewGradQuestionSet.RUNNING.equals(set.getGenerationResult())) {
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
                made = agentClient.newGradPreQuestions(prepared.questions);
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
            NewGradQuestionSet set = setRepository.findById(setId).orElse(null);
            if (set == null || !NewGradQuestionSet.RUNNING.equals(set.getGenerationResult())) {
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
    private Prepared prepare(NewGradQuestionSet set) {
        NewGradPreInterviewReport current = null;
        for (NewGradPreInterviewReport r : reportRepository.findByRecruitmentIdAndApplicantNumberInAndDeletedFalse(set.getRecruitmentId(),
                Collections.singletonList(set.getApplicantNumber()))) {
            // 고른 질문만 다시 만들기는 사전 리포트를 기다리지 않는다(지금 쓰는 리포트로 만든다. 2026-12-09)
            if (r.isInFlight() && set.isDefaultSet() && !NewGradQuestionSet.SCOPE_SELECTED.equals(set.getRegenerationScope())) {
                return null;
            }
            if (r.isCurrent()) {
                current = r;
            }
        }
        // 그 면접 종류의 리포트(요약 + 확인할 점)도 기다린다(2026-12-14). 고른 질문만 다시 만들기는 기다리지 않는다
        NewGradKindReport kindCurrent = null;
        for (NewGradKindReport k : kindRepository.findByRecruitmentIdAndApplicantNumberInAndDeletedFalse(set.getRecruitmentId(),
                Collections.singletonList(set.getApplicantNumber()))) {
            if (!set.getAgentId().equals(k.getAgentId())) {
                continue;
            }
            if (k.isInFlight() && set.isDefaultSet() && !NewGradQuestionSet.SCOPE_SELECTED.equals(set.getRegenerationScope())) {
                return null;
            }
            if (k.isCurrent()) {
                kindCurrent = k;
            }
        }
        Prepared p = new Prepared();
        // 2026-12-16(사용자 결정): 사전 리포트를 만들지 못했으면 질문도 만들지 않는다(다시 시도하지 않는다. 앞에는 리포트 없이 질문을 만들었다).
        // 여기까지 왔으면 만드는 중인 사전 리포트는 없다: 지금 쓰는 줄이 없으면 방금 만들기가 실패한 것이다
        if (current == null && set.isDefaultSet() && !NewGradQuestionSet.SCOPE_SELECTED.equals(set.getRegenerationScope())) {
            p.blocked = "사전 리포트를 만들지 못해 질문을 만들지 않았습니다.";
            return p;
        }
        NewGradRecruitment season = seasonRepository.findById(set.getRecruitmentId()).orElse(null);
        NewGradStore.Snapshot data = season == null ? null : store.snapshot(season, java.util.Collections.singletonList(set.getApplicantNumber()));
        List<ObjectNode> rows = data == null ? new ArrayList<ObjectNode>() : data.of(NewGradKinds.APPLICANT, set.getApplicantNumber());
        AgentConfigDtos.AgentDto agent = null;
        for (AgentConfigDtos.AgentDto a : agentConfigService.list()) {
            if (a.getId().equals(set.getAgentId())) {
                agent = a;
            }
        }
        InterviewType type = agent == null ? null : NewGradQuestions.interviewType(agent.getInterviewType());
        if (rows.isEmpty()) {
            p.blocked = "지원자 정보가 없습니다.";
            return p;
        }
        if (agent == null || !agent.isEnabled() || type == null) {
            p.blocked = "이 면접 종류는 없거나 사용하지 않아 질문을 만들 수 없습니다.";
            return p;
        }
        // 2026-12-24: 새 Agent 에 시킨다(API 명세 18.2). 지원자 자료는 Agent 가 만드는 동안 읽어 간다
        p.agent = agent;
        p.reportId = current == null ? null : current.getId();
        p.kindReportId = kindCurrent == null ? null : kindCurrent.getId();
        if (set.getApplicantNumber().matches(PK_BREAKERS)) {
            p.blocked = PK_BROKEN;
            return p;
        }
        if (!NewGradQuestionSet.SCOPE_SELECTED.equals(set.getRegenerationScope())) {
            p.questions = new NewGradAgentDtos.PreQuestionsRequest(set.getRecruitmentId() + ":" + set.getApplicantNumber(),
                    agentType(agent.getApplicantType()), type.name());
            return p;
        }
        // 고른 질문만 다시 만들기: 바탕 묶음의 질문 전체를 싣는다
        List<NewGradQuestion> base = new ArrayList<NewGradQuestion>(
                questionRepository.findByQuestionSetIdInAndDeletedFalse(Collections.singletonList(set.getBaseQuestionSetId())));
        Collections.sort(base, BY_SEQUENCE);
        p.existing = existingRequest(set, agent, base);
        if (p.existing.getQuestions().isEmpty()) {
            p.blocked = "다시 만들 질문이 없습니다.";
        }
        return p;
    }

    /** 다시 만들기 · 질문 스타일별 판 요청(API 명세 18.2): rows(순서대로)의 질문과 그 꼬리질문. 질문 · 꼬리질문의 pk 는 그 줄의 ID 다. */
    private static NewGradAgentDtos.ExistingRequest existingRequest(NewGradQuestionSet set, AgentConfigDtos.AgentDto agent, List<NewGradQuestion> rows) {
        NewGradAgentDtos.ExistingRequest request = new NewGradAgentDtos.ExistingRequest();
        request.setApplicantId(set.getRecruitmentId() + ":" + set.getApplicantNumber());
        request.setDetailType(agentType(agent.getApplicantType()));
        request.setInterviewType(NewGradQuestions.interviewType(agent.getInterviewType()).name());
        Map<String, NewGradAgentDtos.ExistingQuestion> mains = new HashMap<String, NewGradAgentDtos.ExistingQuestion>();
        for (NewGradQuestion q : rows) {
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
        for (NewGradQuestion q : rows) {
            if (q.getParentQuestionId() != null && mains.containsKey(q.getParentQuestionId())) {
                mains.get(q.getParentQuestionId()).getFollowUps().add(new NewGradAgentDtos.ExistingFollowUp(q.getId(), q.getQuestionText()));
            }
        }
        return request;
    }

    private void failSet(NewGradQuestionSet set, String reason, boolean retryable, LocalDateTime now) {
        boolean retry = retryable && set.getAttemptCount().intValue() < props.getGeneration().getMaxAttempts();
        set.setGenerationResult(retry ? NewGradQuestionSet.RETRY : NewGradQuestionSet.FAILED);
        set.setNextAttemptAt(retry ? now.plusSeconds(props.getGeneration().getRetrySeconds()) : null);
        set.setFailureReason(cut(reason, 1000));
        set.touch(AuditedRow.SYSTEM, now);
        setRepository.save(set);
    }

    /**
     * 새 Agent 가 만든 질문(API 명세 18.2 pre_questions. 2026-12-24)을 저장한다: 기본 묶음의 줄을 넣고, 결과(OK · SHORT)를 정하고,
     * 이 줄을 지금 쓰는 줄로 바꾼다. 함께 온 질문 스타일별 판은 그 페르소나 묶음으로 바로 넣는다(판이 오지 않았거나 모자란 페르소나의 묶음은 따로 만든다).
     */
    private void saveNewQuestions(NewGradQuestionSet set, Prepared prepared, NewGradAgentDtos.PreQuestionsResponse response, LocalDateTime now) {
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
        int target = targetAtSave(response.getTarget(), set.getTargetQuestionCount().intValue());
        set.setTargetQuestionCount(Integer.valueOf(target));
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
        finish(set, prepared, ready, count, target, 0, shortReason(count, target, response.getShortages()), now);
    }

    /**
     * 저장할 때의 목표 수(2026-12-29): Agent 가 알려 준 값이 있으면 그 값이다. 묶음을 만들 때 적어 둔 값(planned)은 줄에서 기다리는 사이
     * 설정 · 질문 유형이 바뀌면 Agent 가 실제로 쓴 기준과 어긋난다(앞 유형만 채우고 정상으로 저장되거나, 까닭 없는 개수 부족이 된다).
     */
    public static int targetAtSave(Integer fromAgent, int planned) {
        return fromAgent == null || fromAgent.intValue() < 1 ? planned : Math.min(999, fromAgent.intValue());
    }

    /**
     * 개수가 모자란 까닭(2026-12-28): 전체 수 뒤에 모자란 유형마다 "[유형 이름 만든 수/목표 수] AI 가 적은 이유"를 잇는다.
     * 칸(1000자)을 넘으면 글을 중간에서 자르지 않고, 넘는 유형부터는 이유 대신 "(이유 생략)"을 붙인다. 그것도 넘으면 남은 유형 수만 적는다.
     */
    public static String shortReason(int count, int target, List<NewGradAgentDtos.Shortage> shortages) {
        StringBuilder out = new StringBuilder("AI가 질문 " + target + "개 가운데 " + count + "개만 만들었습니다.");
        List<NewGradAgentDtos.Shortage> list = shortages == null ? Collections.<NewGradAgentDtos.Shortage>emptyList() : shortages;
        for (int i = 0; i < list.size(); i++) {
            NewGradAgentDtos.Shortage s = list.get(i);
            if (s == null) {
                continue;
            }
            String name = s.getQuestionTypeName() == null || s.getQuestionTypeName().trim().isEmpty() ? "유형" : s.getQuestionTypeName().trim();
            String tag = " [" + name + " " + (s.getMade() == null ? 0 : s.getMade().intValue()) + "/"
                    + (s.getTarget() == null ? 0 : s.getTarget().intValue()) + "]";
            String reason = s.getReason() == null ? "" : s.getReason().trim();
            String rest = " 외 " + (list.size() - i) + "개 유형.";
            // 뒤에 올 "외 n개 유형" 자리는 늘 남겨 둔다
            if (out.length() + tag.length() + 1 + reason.length() + rest.length() <= 1000) {
                out.append(tag).append(reason.isEmpty() ? "" : " " + reason);
            } else if (out.length() + tag.length() + " (이유 생략)".length() + rest.length() <= 1000) {
                out.append(tag).append(" (이유 생략)");
            } else {
                return out.append(rest).toString();
            }
        }
        return out.toString();
    }

    /**
     * 새 Agent 가 만든 질문 하나(18.2 의 questions[] 한 건)와 그 예상 꼬리질문을 넣고, 함께 온 질문 스타일별 판을 ready(페르소나 ID → 줄 ID → 글)에 담는다.
     * 첫 질문 지수 · 예상 답변 유형 · 대체 질문은 새 Agent 에 없어 비운다.
     */
    private void addNew(NewGradQuestionSet set, AgentConfigDtos.AgentDto agent, NewGradAgentDtos.Question g, int sequence, LocalDateTime now,
            Map<String, Map<String, String>> ready) {
        int maxFollowUps = Math.max(0, agent.getMaxFollowUps());
        String who = set.getCreatedBy();
        NewGradQuestion q = new NewGradQuestion();
        q.setQuestionSetId(set.getId());
        q.setSequenceNumber(Integer.valueOf(sequence));
        q.setQuestionText(cut(g.getQuestion().trim(), 1000));
        // 밖에서 받은 질문 유형 ID 는 그 에이전트의 질문 유형일 때만 잇는다. "우선순위 n"은 그 유형의 순위다(같은 순위 묶음은 같은 수. 2026-12-14)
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
        q.setRationale(g.getRationale() == null || g.getRationale().trim().isEmpty() ? null : cut(g.getRationale().trim(), 1000));
        q.setEvaluationGuide(g.getEvaluationGuide() == null || g.getEvaluationGuide().trim().isEmpty() ? null
                : cut(g.getEvaluationGuide().trim(), 1000));
        q.stamp(who, now);
        q = questionRepository.save(q);
        // 넣은 꼬리질문이 받은 목록의 몇 번째였나(질문 스타일별 판의 꼬리질문과 순서대로 짝이다)
        List<Integer> kept = new ArrayList<Integer>();
        List<NewGradQuestion> children = new ArrayList<NewGradQuestion>();
        List<String> follows = orEmpty(g.getFollowUps());
        for (int i = 0; i < follows.size() && children.size() < maxFollowUps; i++) {
            if (follows.get(i) == null || follows.get(i).trim().isEmpty()) {
                continue;
            }
            NewGradQuestion child = new NewGradQuestion();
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
    private void saveSelected(NewGradQuestionSet set, Prepared prepared, Redone redone, LocalDateTime now) {
        List<NewGradQuestion> base = new ArrayList<NewGradQuestion>(
                questionRepository.findByQuestionSetIdInAndDeletedFalse(Collections.singletonList(set.getBaseQuestionSetId())));
        Collections.sort(base, BY_SEQUENCE);
        Map<String, List<NewGradQuestion>> children = new HashMap<String, List<NewGradQuestion>>();
        for (NewGradQuestion q : base) {
            if (q.getParentQuestionId() != null) {
                List<NewGradQuestion> list = children.get(q.getParentQuestionId());
                if (list == null) {
                    list = new ArrayList<NewGradQuestion>();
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
        for (NewGradQuestion old : base) {
            if (old.getParentQuestionId() != null) {
                continue;
            }
            count++;
            NewGradAgentDtos.Question g = redone.mains.get(old.getId());
            if (g != null) {
                made++;
                addNew(set, prepared.agent, g, count, now, ready);
                continue;
            }
            // 그대로 옮겨 적는다(고르지 않았거나 다시 만들지 못했다)
            NewGradQuestion copy = copyOf(old, set.getId(), null, count, who, now);
            if (copy.isFallback()) {
                fallbacks++;
            }
            int order = 0;
            for (NewGradQuestion child : children.get(old.getId()) == null ? new ArrayList<NewGradQuestion>() : children.get(old.getId())) {
                NewGradAgentDtos.RegenerateFollowUpResponse fresh = redone.follows.get(old.getId() + "#f" + order);
                order++;
                if (fresh == null) {
                    copyOf(child, set.getId(), copy.getId(), order, who, now);
                    continue;
                }
                made++;
                NewGradQuestion redo = new NewGradQuestion();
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
        // 바탕이 개수 부족이었으면 그대로 개수 부족이다: 유형별 까닭도 옮겨 적는다(2026-12-29. 앞에는 정상으로 바뀌고 까닭이 사라졌다)
        NewGradQuestionSet baseSet = setRepository.findById(set.getBaseQuestionSetId()).orElse(null);
        String baseReason = baseSet != null && NewGradQuestionSet.SHORT.equals(baseSet.getGenerationResult()) ? baseSet.getFailureReason() : null;
        finish(set, prepared, ready, count, Math.max(count, set.getTargetQuestionCount().intValue()), fallbacks, baseReason, now);
    }

    private NewGradQuestion copyOf(NewGradQuestion old, String setId, String parentId, int sequence, String who, LocalDateTime now) {
        NewGradQuestion q = new NewGradQuestion();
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
     * ready 는 새 Agent 가 질문과 함께 만든 질문 스타일별 판(페르소나 ID → 줄 ID → 글). FALLBACK 은 옮겨 적은 앞 방식의 대체 질문이 있을 때만 나온다.
     */
    private void finish(NewGradQuestionSet set, Prepared prepared, Map<String, Map<String, String>> ready, int count, int target, int fallbacks,
            String shortReason, LocalDateTime now) {
        for (NewGradQuestionSet other : setRepository.findByRecruitmentIdAndApplicantNumberInAndDeletedFalse(set.getRecruitmentId(),
                Collections.singletonList(set.getApplicantNumber()))) {
            if (other.isCurrent() && !other.getId().equals(set.getId()) && other.getAgentId().equals(set.getAgentId())
                    && other.isPersonaSet() == set.isPersonaSet()) {
                other.setCurrent(Boolean.FALSE);
                other.touch(AuditedRow.SYSTEM, now);
                setRepository.save(other);
            }
        }
        if (fallbacks > 0) {
            set.setGenerationResult(NewGradQuestionSet.FALLBACK);
            set.setFailureReason("AI가 만들지 못한 질문 " + fallbacks + "개에 대체 질문을 넣었습니다.");
        } else if (count < target) {
            set.setGenerationResult(NewGradQuestionSet.SHORT);
            set.setFailureReason(shortReason != null ? shortReason : "AI가 질문 " + target + "개 가운데 " + count + "개만 만들었습니다.");
        } else {
            set.setGenerationResult(NewGradQuestionSet.OK);
            set.setFailureReason(null);
        }
        set.setPreInterviewReportId(prepared.reportId);
        set.setKindReportId(prepared.kindReportId);
        // 새 Agent 는 모델 이름을 알려 주지 않는다
        set.setAiModelName(null);
        set.setPromptVersion(PROMPT_NEW_QUESTIONS);
        set.setGeneratedAt(now);
        set.setCurrent(Boolean.TRUE);
        set.touch(AuditedRow.SYSTEM, now);
        setRepository.save(set);
        startPersonaSets(set, null, now, ready);
    }

    // ---- 페르소나 묶음(2026-12-15. API 명세 10.3 "페르소나 묶음") ----

    /**
     * 기본 묶음 base 가 지금 쓰는 줄이 되면(부르는 쪽 트랜잭션 안에서) 페르소나마다 페르소나 묶음을 만드는 중으로 넣고, 커밋 뒤 돌린다.
     * personaIds 가 null 이면 사용 중인 모든 페르소나. 넣은 묶음 수를 돌려준다.
     */
    public int startPersonaSets(NewGradQuestionSet base, Collection<String> personaIds, LocalDateTime now) {
        return startPersonaSets(base, personaIds, now, null);
    }

    /**
     * ready(페르소나 ID → 기본 줄 ID → 글)와 앞 페르소나 묶음에서 옮겨 적을 글로 모든 줄이 채워지는 페르소나의 묶음은 Agent 를 따로 부르지 않고
     * 바로 넣는다(2026-12-24). 나머지는 만드는 중으로 두고 커밋 뒤 한 번에 만든다(runPersona 가 그 기본 묶음의 것을 모두 채운다).
     */
    private int startPersonaSets(NewGradQuestionSet base, Collection<String> personaIds, LocalDateTime now, Map<String, Map<String, String>> ready) {
        List<String> targets = new ArrayList<String>();
        if (personaIds == null) {
            for (Persona p : personaService.list()) {
                if (p.isEnabled()) {
                    targets.add(p.getId());
                }
            }
        } else {
            targets.addAll(personaIds);
        }
        // 기다리는 묶음을 모두 줄에 세운다(2026-12-27): 하나만 세우면 나머지는 이 서버가 맡은 줄로 표시되지 않아, 줄이 길면 멈춘 줄로 잘못 친다.
        // 먼저 도는 일이 함께 채우고(runPersona) 나머지 일은 할 것이 없어 바로 끝난다
        final List<String> waiting = new ArrayList<String>();
        for (String personaId : targets) {
            NewGradQuestionSet set = new NewGradQuestionSet();
            set.setRecruitmentId(base.getRecruitmentId());
            set.setAgentId(base.getAgentId());
            set.setApplicantNumber(base.getApplicantNumber());
            set.setPersonaId(personaId);
            set.setDefaultQuestionSetId(base.getId());
            set.setPreInterviewReportId(base.getPreInterviewReportId());
            set.setKindReportId(base.getKindReportId());
            set.setTargetQuestionCount(base.getTargetQuestionCount());
            set.setGenerationResult(NewGradQuestionSet.RUNNING);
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
        NewGradQuestionSet base;
        Persona persona;
        AgentConfigDtos.AgentDto agent;
        /** 기본 묶음의 모든 줄(순서대로). */
        List<NewGradQuestion> rows = new ArrayList<NewGradQuestion>();
        List<NewGradQuestion> mains = new ArrayList<NewGradQuestion>();
        Map<String, List<NewGradQuestion>> children = new HashMap<String, List<NewGradQuestion>>();
        /** 기본 줄 ID → 옮겨 적을 앞 페르소나 줄(그 기본 줄이 앞 기본 묶음에서 옮겨 온 것이고, 앞 페르소나 묶음에 짝이 있을 때). */
        Map<String, NewGradQuestion> reuse = new HashMap<String, NewGradQuestion>();
        String blocked;
    }

    /** 만드는 중인 페르소나 묶음 가운데 기본 묶음이 baseId 인 것. */
    private List<NewGradQuestionSet> runningPersonaSets(String recruitmentId, String applicantNo, String baseId) {
        List<NewGradQuestionSet> out = new ArrayList<NewGradQuestionSet>();
        for (NewGradQuestionSet s : setRepository.findByRecruitmentIdAndApplicantNumberInAndDeletedFalse(recruitmentId,
                Collections.singletonList(applicantNo))) {
            if (baseId.equals(s.getDefaultQuestionSetId()) && NewGradQuestionSet.RUNNING.equals(s.getGenerationResult())) {
                out.add(s);
            }
        }
        return out;
    }

    /**
     * 페르소나 묶음을 만든다(다른 스레드에서. 2026-12-24: 새 Agent 의 POST /new_grad/persona_questions. API 명세 18.2).
     * Agent 는 한 번에 사용 중인 질문 스타일 모두의 판을 만들므로, setId 와 기본 묶음이 같은 만드는 중인 페르소나 묶음을 한 번의 호출로 함께 채운다.
     * 판이 오지 않은 질문 스타일의 묶음과 호출 실패는 다시 시도 기다림(시도 횟수가 남았으면).
     */
    private void runPersona(final String setId) {
        final NewGradQuestionSet mine = tx.execute(status -> {
            NewGradQuestionSet set = setRepository.findById(setId).orElse(null);
            return set == null || set.isDeleted() || !NewGradQuestionSet.RUNNING.equals(set.getGenerationResult()) ? null : set;
        });
        // 같은 기본 묶음의 일이 이미 돌고 있으면 그 일이 이 묶음도 채운다(저장할 때 만드는 중인 묶음을 다시 읽는다)
        if (mine == null || !personaBusy.add(mine.getDefaultQuestionSetId())) {
            return;
        }
        final String recruitmentId = mine.getRecruitmentId();
        final String applicantNo = mine.getApplicantNumber();
        final String baseId = mine.getDefaultQuestionSetId();
        final List<String> waiting = new ArrayList<String>();
        try {
            final NewGradAgentDtos.ExistingRequest request = tx.execute(status -> {
                NewGradAgentDtos.ExistingRequest out = null;
                LocalDateTime now = Times.now();
                for (NewGradQuestionSet s : runningPersonaSets(recruitmentId, applicantNo, baseId)) {
                    s.setLastAttemptedAt(now);
                    setRepository.save(s);
                    PersonaPlan plan = personaPlan(s);
                    if (plan.blocked != null) {
                        failSet(s, plan.blocked, false, now);
                    } else if (covers(plan, null)) {
                        // 모든 줄을 앞 페르소나 묶음에서 옮겨 적을 수 있다
                        savePersona(s, plan, null, now);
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
                response = agentClient.newGradPersonaQuestions(request);
            } catch (RuntimeException e) {
                error = message(e);
            }
            final String failed = error;
            final NewGradAgentDtos.PersonaQuestionsResponse result = response;
            tx.execute(status -> {
                LocalDateTime now = Times.now();
                for (NewGradQuestionSet s : runningPersonaSets(recruitmentId, applicantNo, baseId)) {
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
        List<NewGradQuestionSet> late = tx.execute(status -> runningPersonaSets(recruitmentId, applicantNo, baseId));
        if (late != null && !late.isEmpty() && !late.get(0).getId().equals(setId)) {
            kickSet(late.get(0).getId());
        }
    }

    private PersonaPlan personaPlan(NewGradQuestionSet set) {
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
        if (plan.agent == null || NewGradQuestions.interviewType(plan.agent.getInterviewType()) == null) {
            plan.blocked = "이 면접 종류는 없어 질문을 만들 수 없습니다.";
            return plan;
        }
        plan.rows.addAll(questionRepository.findByQuestionSetIdInAndDeletedFalse(Collections.singletonList(plan.base.getId())));
        Collections.sort(plan.rows, BY_SEQUENCE);
        for (NewGradQuestion q : plan.rows) {
            if (q.getParentQuestionId() == null) {
                plan.mains.add(q);
                plan.children.put(q.getId(), new ArrayList<NewGradQuestion>());
            }
        }
        for (NewGradQuestion q : plan.rows) {
            if (q.getParentQuestionId() != null && plan.children.containsKey(q.getParentQuestionId())) {
                plan.children.get(q.getParentQuestionId()).add(q);
            }
        }
        // 고른 질문만 다시 만든 기본 묶음이면, 옮겨 온 줄은 그 페르소나의 앞 묶음(지금 쓰는 줄)에서 옮겨 적는다
        Map<String, NewGradQuestion> previous = new HashMap<String, NewGradQuestion>();
        for (NewGradQuestionSet other : setRepository.findByRecruitmentIdAndApplicantNumberInAndDeletedFalse(set.getRecruitmentId(),
                Collections.singletonList(set.getApplicantNumber()))) {
            if (other.isPersonaSet() && other.isCurrent() && other.getAgentId().equals(set.getAgentId())
                    && other.getPersonaId().equals(set.getPersonaId())) {
                for (NewGradQuestion q : questionRepository.findByQuestionSetIdInAndDeletedFalse(Collections.singletonList(other.getId()))) {
                    if (q.getDefaultQuestionId() != null) {
                        previous.put(q.getDefaultQuestionId(), q);
                    }
                }
            }
        }
        for (NewGradQuestion q : plan.rows) {
            if (q.getCopiedFromQuestionId() != null && previous.containsKey(q.getCopiedFromQuestionId())) {
                plan.reuse.put(q.getId(), previous.get(q.getCopiedFromQuestionId()));
            }
        }
        if (plan.mains.isEmpty()) {
            plan.blocked = "바탕이 되는 기본 질문이 없습니다.";
        }
        return plan;
    }

    /** 그 페르소나 묶음의 줄에 쓸 글: 앞 페르소나 묶음에서 옮겨 적을 글이 먼저고(고르지 않은 질문의 글은 바뀌지 않는다), 없으면 받은 글. 둘 다 없으면 null. */
    private static String textOf(PersonaPlan plan, Map<String, String> texts, String rowId) {
        NewGradQuestion old = plan.reuse.get(rowId);
        return old != null ? old.getQuestionText() : texts == null ? null : texts.get(rowId);
    }

    /** 그 페르소나 묶음의 모든 줄에 쓸 글이 있는가. */
    private static boolean covers(PersonaPlan plan, Map<String, String> texts) {
        for (NewGradQuestion main : plan.mains) {
            if (textOf(plan, texts, main.getId()) == null) {
                return false;
            }
            for (NewGradQuestion child : plan.children.get(main.getId())) {
                if (textOf(plan, texts, child.getId()) == null) {
                    return false;
                }
            }
        }
        return true;
    }

    /** persona_questions 의 응답에서 그 페르소나의 글만 뽑는다(기본 줄 ID → 글). 꼬리질문의 수가 기본과 다른 질문은 꼬리질문을 넣지 않는다. */
    private static Map<String, String> textsOf(NewGradAgentDtos.PersonaQuestionsResponse response, String personaId, PersonaPlan plan) {
        Map<String, String> texts = new HashMap<String, String>();
        for (NewGradAgentDtos.PersonaQuestionItem item : response == null ? new ArrayList<NewGradAgentDtos.PersonaQuestionItem>()
                : orEmpty(response.getQuestions())) {
            List<NewGradQuestion> children = item == null ? null : plan.children.get(item.getQuestionId());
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

    /** 페르소나 묶음의 줄을 넣고 결과를 OK 로 둔다. 기본 묶음이 아직 지금 쓰는 줄이면 이 묶음을 그 페르소나의 지금 쓰는 줄로 바꾼다. */
    private void savePersona(NewGradQuestionSet set, PersonaPlan plan, Map<String, String> texts, LocalDateTime now) {
        for (NewGradQuestion main : plan.mains) {
            NewGradQuestion copy = personaRow(main, set.getId(), null, textOf(plan, texts, main.getId()), now);
            for (NewGradQuestion child : plan.children.get(main.getId())) {
                personaRow(child, set.getId(), copy.getId(), textOf(plan, texts, child.getId()), now);
            }
        }
        NewGradQuestionSet base = setRepository.findById(set.getDefaultQuestionSetId()).orElse(null);
        boolean live = base != null && base.isCurrent() && !base.isDeleted();
        if (live) {
            for (NewGradQuestionSet other : setRepository.findByRecruitmentIdAndApplicantNumberInAndDeletedFalse(set.getRecruitmentId(),
                    Collections.singletonList(set.getApplicantNumber()))) {
                if (other.isPersonaSet() && other.isCurrent() && !other.getId().equals(set.getId()) && other.getAgentId().equals(set.getAgentId())
                        && other.getPersonaId().equals(set.getPersonaId())) {
                    other.setCurrent(Boolean.FALSE);
                    other.touch(AuditedRow.SYSTEM, now);
                    setRepository.save(other);
                }
            }
        }
        set.setGenerationResult(NewGradQuestionSet.OK);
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
    private NewGradQuestion personaRow(NewGradQuestion base, String setId, String parentId, String text, LocalDateTime now) {
        NewGradQuestion q = new NewGradQuestion();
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

    private static final Comparator<NewGradQuestion> BY_SEQUENCE = new Comparator<NewGradQuestion>() {
        @Override
        public int compare(NewGradQuestion x, NewGradQuestion y) {
            return Integer.compare(x.getSequenceNumber().intValue(), y.getSequenceNumber().intValue());
        }
    };

    /**
     * 저녁 자동 생성의 "페르소나 묶음만"(2026-12-15): 그 시즌의 기본 묶음 ID → 이미 있는(만드는 중 · 실패 포함) 페르소나 묶음의 페르소나.
     * 사용 중인 페르소나 가운데 여기 없는 것이 만들 것이다.
     */
    public Map<String, Set<String>> personaSetsByBase(String recruitmentId) {
        Map<String, Set<String>> out = new HashMap<String, Set<String>>();
        for (NewGradQuestionSet s : setRepository.findByRecruitmentIdAndDefaultQuestionSetIdIsNotNullAndDeletedFalse(recruitmentId)) {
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
    public List<String> enabledPersonaIds() {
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
        for (NewGradPreInterviewReport r : reportRepository
                .findByGenerationStatusAndLastAttemptedAtLessThanAndDeletedFalse(NewGradPreInterviewReport.RUNNING, before)) {
            if (working.contains(r.getId())) {
                tx.execute(status -> reportRepository.keepAlive(r.getId(), now));
            }
        }
        for (NewGradKindReport k : kindRepository
                .findByGenerationStatusAndLastAttemptedAtLessThanAndDeletedFalse(NewGradPreInterviewReport.RUNNING, before)) {
            if (working.contains(k.getId())) {
                tx.execute(status -> kindRepository.keepAlive(k.getId(), now));
            }
        }
        for (NewGradQuestionSet s : setRepository.findByGenerationResultAndLastAttemptedAtLessThanAndDeletedFalse(NewGradQuestionSet.RUNNING, before)) {
            if (working.contains(s.getId()) || selections.containsKey(s.getId())) {
                tx.execute(status -> setRepository.keepAlive(s.getId(), now));
            }
        }
    }

    /**
     * 주기적으로 본다({@link NewGradGenerationRunner#poll}): 다시 시도할 때가 된 줄을 다시 돌리고, 만드는 중인 채 너무 오래된 줄(서버가 멈췄다)은 오류로 친다.
     * 돌려주는 값: 다시 돌린 줄 수.
     */
    public int sweep(final LocalDateTime now) {
        final List<String> reports = new ArrayList<String>();
        final List<String> kinds = new ArrayList<String>();
        final List<String> sets = new ArrayList<String>();
        final List<String> failedReports = new ArrayList<String>();
        keepAlive(now);
        final Set<String> queued = requests.queuedTargets(GenRequest.NEW_GRAD);
        tx.execute(status -> {
            LocalDateTime staleBefore = now.minusMinutes(props.getGeneration().getStaleMinutes());
            // 고른 질문만 다시 만들기는 더 일찍 멈춘 것으로 본다(2026-12-10): 두 기준 가운데 늦은 때로 읽고 줄마다 가린다
            LocalDateTime selectedStaleBefore = now.minusMinutes(props.getGeneration().getSelectedStaleMinutes());
            LocalDateTime setsBefore = selectedStaleBefore.isAfter(staleBefore) ? selectedStaleBefore : staleBefore;
            for (NewGradPreInterviewReport r : reportRepository
                    .findByGenerationStatusAndLastAttemptedAtLessThanAndDeletedFalse(NewGradPreInterviewReport.RUNNING, staleBefore)) {
                // 끝내 실패면 정상 실패 때(executeReport)와 같게: 기다리던 면접 종류별 줄도 끝내고, 기다리던 질문 묶음을 돌린다
                if (!working.contains(r.getId()) && !queued.contains(r.getId()) && failReport(r, STUCK, now)) {
                    List<NewGradKindReport> waiting = new ArrayList<NewGradKindReport>();
                    for (NewGradKindReport k : kindRepository.findByRecruitmentIdAndApplicantNumberInAndDeletedFalse(r.getRecruitmentId(),
                            Collections.singletonList(r.getApplicantNumber()))) {
                        if (k.isInFlight()) {
                            waiting.add(k);
                        }
                    }
                    failKinds(waiting, STUCK, now);
                    failedReports.add(r.getId());
                }
            }
            for (NewGradKindReport k : kindRepository
                    .findByGenerationStatusAndLastAttemptedAtLessThanAndDeletedFalse(NewGradPreInterviewReport.RUNNING, staleBefore)) {
                // 공통 부분을 기다리는 줄은 멈춘 것이 아니다
                if (!working.contains(k.getId()) && !queued.contains(k.getId()) && !commonInFlight(k.getRecruitmentId(), k.getApplicantNumber())) {
                    failKind(k, STUCK, now);
                }
            }
            for (NewGradQuestionSet s : setRepository.findByGenerationResultAndLastAttemptedAtLessThanAndDeletedFalse(NewGradQuestionSet.RUNNING,
                    setsBefore)) {
                boolean selected = NewGradQuestionSet.SCOPE_SELECTED.equals(s.getRegenerationScope());
                if (!s.getLastAttemptedAt().isBefore(selected ? selectedStaleBefore : staleBefore)) {
                    continue;
                }
                // 사전 리포트를 기다리는 묶음은 멈춘 것이 아니다
                // 고른 질문만 다시 만들기는 고른 질문을 가진 서버가 살려 둔다(keepAlive). 나머지는 줄에 서 있으면 멈춘 것이 아니다
                boolean alive = working.contains(s.getId()) || (selected ? selections.containsKey(s.getId()) : queued.contains(s.getId()));
                if (!alive && (s.isPersonaSet() || !reportInFlight(s))) {
                    // 고른 질문만 다시 만들기는 고른 질문 ID 가 메모리에만 있어 다시 시도하지 않는다. 페르소나 묶음은 다시 시도한다(2026-12-15)
                    failSet(s, STUCK,
                            s.isPersonaSet() || (s.isDefaultSet() && !NewGradQuestionSet.SCOPE_SELECTED.equals(s.getRegenerationScope())), now);
                }
            }
            // 다시 시도할 줄은 읽은 뒤 하나씩 조건부 UPDATE 로 가져간다: 서버가 둘이어도 한 줄은 한 서버만 돌린다
            List<String> dueReports = new ArrayList<String>();
            for (NewGradPreInterviewReport r : reportRepository
                    .findByGenerationStatusAndNextAttemptAtLessThanEqualAndDeletedFalse(NewGradPreInterviewReport.RETRY, now)) {
                dueReports.add(r.getId());
            }
            List<String> dueSets = new ArrayList<String>();
            for (NewGradQuestionSet s : setRepository.findByGenerationResultAndNextAttemptAtLessThanEqualAndDeletedFalse(NewGradQuestionSet.RETRY,
                    now)) {
                dueSets.add(s.getId());
            }
            for (String id : dueReports) {
                if (reportRepository.claimRetry(id, now) == 1) {
                    reports.add(id);
                }
            }
            List<String> dueKinds = new ArrayList<String>();
            for (NewGradKindReport k : kindRepository
                    .findByGenerationStatusAndNextAttemptAtLessThanEqualAndDeletedFalse(NewGradPreInterviewReport.RETRY, now)) {
                dueKinds.add(k.getId());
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
        for (String id : failedReports) {
            kickWaitingSets(id);
        }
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

    // ---- 지원자 정보를 다시 올렸을 때 ----

    /**
     * 정보가 바뀐 지원자: 지금 쓰는 사전 리포트와 기본 질문 묶음(만드는 중 · 다시 시도 기다림인 줄도)에 "다시 만들 것"을 켠다(까닭 APPLICANT_INFO_CHANGED).
     * 부르는 쪽의 트랜잭션 안에서. who: 올린 관리자.
     */
    public void markChanged(String recruitmentId, Collection<String> applicantNos, String who, LocalDateTime now) {
        for (List<String> chunk : com.interview.common.Chunks.of(new ArrayList<String>(applicantNos))) {
            for (NewGradPreInterviewReport r : reportRepository.findByRecruitmentIdAndApplicantNumberInAndDeletedFalse(recruitmentId, chunk)) {
                if ((r.isCurrent() || r.isInFlight()) && !r.isNeedsRegeneration()) {
                    r.setNeedsRegeneration(Boolean.TRUE);
                    r.touch(who, now);
                    reportRepository.save(r);
                }
            }
            for (NewGradKindReport k : kindRepository.findByRecruitmentIdAndApplicantNumberInAndDeletedFalse(recruitmentId, chunk)) {
                if ((k.isCurrent() || k.isInFlight()) && !k.isNeedsRegeneration()) {
                    k.setNeedsRegeneration(Boolean.TRUE);
                    k.touch(who, now);
                    kindRepository.save(k);
                }
            }
            for (NewGradQuestionSet s : setRepository.findByRecruitmentIdAndApplicantNumberInAndDeletedFalse(recruitmentId, chunk)) {
                if (s.isDefaultSet() && (s.isCurrent() || s.isInFlight()) && !s.isNeedsRegeneration()) {
                    s.setNeedsRegeneration(Boolean.TRUE);
                    s.touch(who, now);
                    setRepository.save(s);
                }
            }
        }
    }

    /** 새 파일에서 빠진 지원자: 사전 리포트 · 질문 묶음 · 질문에 지움 표시를 한다(다시 들어와도 되살리지 않는다). */
    public void removeApplicants(String recruitmentId, Collection<String> applicantNos, String who, LocalDateTime now) {
        for (List<String> chunk : com.interview.common.Chunks.of(new ArrayList<String>(applicantNos))) {
            for (NewGradPreInterviewReport r : reportRepository.findByRecruitmentIdAndApplicantNumberInAndDeletedFalse(recruitmentId, chunk)) {
                r.remove(who, now);
                reportRepository.save(r);
            }
            for (NewGradKindReport k : kindRepository.findByRecruitmentIdAndApplicantNumberInAndDeletedFalse(recruitmentId, chunk)) {
                k.remove(who, now);
                kindRepository.save(k);
            }
            List<String> setIds = new ArrayList<String>();
            for (NewGradQuestionSet s : setRepository.findByRecruitmentIdAndApplicantNumberInAndDeletedFalse(recruitmentId, chunk)) {
                s.remove(who, now);
                setRepository.save(s);
                setIds.add(s.getId());
            }
            for (List<String> ids : com.interview.common.Chunks.of(setIds)) {
                for (NewGradQuestion q : questionRepository.findByQuestionSetIdInAndDeletedFalse(ids)) {
                    q.remove(who, now);
                    questionRepository.save(q);
                }
            }
        }
    }

    // ---- 동시에 도는 수 ----

    /** 만드는 중인 기본 질문 묶음의 수(저녁 자동 생성 · 예약이 한꺼번에 접수하지 않게 센다). */
    public long activeCount() {
        // 페르소나 묶음도 Agent 를 부르므로 센다(2026-12-15)
        return setRepository.countByGenerationResultAndDeletedFalse(NewGradQuestionSet.RUNNING);
    }

    /** 가장 최근에 끝난 기본 질문 묶음이 실패(다시 시도 기다림 포함)였으면 그때, 아니면 null. */
    LocalDateTime lastFinishedIfFailed() {
        NewGradQuestionSet last = setRepository.findFirstByDefaultQuestionSetIdIsNullAndGenerationResultInAndDeletedFalseOrderByUpdatedAtDesc(
                Arrays.asList(NewGradQuestionSet.OK, NewGradQuestionSet.SHORT, NewGradQuestionSet.FALLBACK,
                        NewGradQuestionSet.FAILED, NewGradQuestionSet.RETRY));
        return last == null || last.isDone() ? null : last.getUpdatedAt();
    }

    /** 그 동안에 접수한 기본 질문 묶음의 수: { 만든 것, 실패한 것, 만드는 중 · 다시 시도 기다림 }. */
    long[] countsCreatedBetween(LocalDateTime from, LocalDateTime to) {
        long[] counts = new long[3];
        for (NewGradQuestionSet s : setRepository.findByDefaultQuestionSetIdIsNullAndCreatedAtGreaterThanEqualAndCreatedAtLessThanAndDeletedFalse(from, to)) {
            counts[s.isDone() ? 0 : s.isInFlight() ? 2 : 1]++;
        }
        return counts;
    }

    /** 그 동안에 접수한 기본 질문 묶음 가운데 마지막으로 만들어진 때. 없으면 null. */
    LocalDateTime lastSucceededCreatedBetween(LocalDateTime from, LocalDateTime to) {
        LocalDateTime last = null;
        for (NewGradQuestionSet s : setRepository.findByDefaultQuestionSetIdIsNullAndCreatedAtGreaterThanEqualAndCreatedAtLessThanAndDeletedFalse(from, to)) {
            if (s.isDone() && s.getGeneratedAt() != null && (last == null || s.getGeneratedAt().isAfter(last))) {
                last = s.getGeneratedAt();
            }
        }
        return last;
    }

    // ---- 요청 줄(ITV_GEN_REQ)에서 부르는 것(2026-12-29) ----

    /** 이 서버가 그 요청 줄을 돌릴 수 있는가. 고른 질문만 다시 만들기는 고른 질문을 가진 서버만 돌린다(끝난 묶음의 줄은 누구나 가져가 끝낸다). */
    boolean canRun(String type, final String targetId) {
        if (!GenRequest.SELECTED.equals(type) || selections.containsKey(targetId)) {
            return true;
        }
        return !Boolean.TRUE.equals(tx.execute(status -> Boolean.valueOf(setRepository.findById(targetId).map(s -> NewGradQuestionSet.RUNNING.equals(s.getGenerationResult())).orElse(false))));
    }

    /** 요청 줄 하나를 돌린 뒤 결과 줄의 모습. */
    GenRequestHandler.Outcome outcomeOf(final String type, final String targetId) {
        return tx.execute(status -> {
            if (GenRequest.REPORT.equals(type)) {
                NewGradPreInterviewReport r = reportRepository.findById(targetId).orElse(null);
                return r == null || r.isDeleted() ? GenRequestHandler.Outcome.skipped()
                        : outcome(r.getGenerationStatus(), r.getFailureReason(), r.getNextAttemptAt());
            }
            if (GenRequest.KIND.equals(type)) {
                NewGradKindReport k = kindRepository.findById(targetId).orElse(null);
                return k == null || k.isDeleted() ? GenRequestHandler.Outcome.skipped()
                        : outcome(k.getGenerationStatus(), k.getFailureReason(), k.getNextAttemptAt());
            }
            NewGradQuestionSet s = setRepository.findById(targetId).orElse(null);
            return s == null || s.isDeleted() ? GenRequestHandler.Outcome.skipped()
                    : outcome(s.getGenerationResult(), s.getFailureReason(), s.getNextAttemptAt());
        });
    }

    private static GenRequestHandler.Outcome outcome(String state, String reason, LocalDateTime nextAttemptAt) {
        if (NewGradPreInterviewReport.RUNNING.equals(state)) {
            // 앞의 것(사전 리포트)을 기다린다: 그쪽이 끝날 때 새 줄이 선다
            return GenRequestHandler.Outcome.skipped();
        }
        if (NewGradPreInterviewReport.RETRY.equals(state)) {
            return GenRequestHandler.Outcome.retry(reason, nextAttemptAt);
        }
        return NewGradPreInterviewReport.FAILED.equals(state) ? GenRequestHandler.Outcome.failed(reason) : GenRequestHandler.Outcome.done();
    }

    private static String message(RuntimeException e) {
        String m = e.getMessage();
        return m == null || m.trim().isEmpty() ? "질문과 사전 리포트를 만들지 못했습니다." : m;
    }

    private static String cut(String s, int max) {
        return s == null || s.length() <= max ? s : s.substring(0, max);
    }
}
