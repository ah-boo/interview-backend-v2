package com.interview.newgrad;

import static com.interview.newgrad.NewGradStore.s;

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
import com.interview.agentconfig.AgentConfigDtos;
import com.interview.agentconfig.AgentConfigService;
import com.interview.agentconfig.AuditedRow;
import com.interview.agentconfig.QuestionPrepService;
import com.interview.briefing.BriefingProperties;
import com.interview.persona.PersonaParts;
import com.interview.common.Times;
import com.interview.agentconfig.InterviewType;
import com.interview.persona.Persona;
import com.interview.persona.PersonaService;
import com.interview.agentconfig.Track;

/**
 * 신입 지원자의 사전 리포트와 질문을 만든다(`docs/db-v2/20261204/new-grad-generation-db.md` 2절).
 * - 시작: 줄을 "만드는 중"으로 넣고, 트랜잭션이 끝나면 다른 스레드에서 Agent 를 부른다({@link NewGradGenerationRunner}).
 * - 사전 리포트가 먼저다: 그 지원자의 사전 리포트가 만드는 중 · 다시 시도 기다림이면 질문 묶음은 기다렸다가 리포트가 끝나면(성공 · 실패) 돈다.
 * - 결과: 질문 줄을 한꺼번에 넣고 그 줄을 "지금 쓰는 줄"로 바꾼다(앞의 지금 쓰는 줄은 지난 줄이 된다).
 * - 오류(Agent 가 응답하지 않음 · 시간 초과 · 질문을 하나도 못 만듦): 시도 횟수가 남았으면 다시 시도 기다림, 아니면 실패. 다시 시도는 같은 줄을 고친다.
 * Agent 호출은 트랜잭션 밖에서 한다. 저장만 짧은 트랜잭션으로 한다. Agent 로 가는 값에 이름 · 접수번호는 넣지 않는다.
 * 2026-12-14(사용자 결정): 만드는 순서는 ① 사전 리포트(공통 부분) → ② 면접 종류별 리포트({@link NewGradKindReport}: 그 면접 종류의 질문 유형마다
 * 요약 한 칸 + 확인할 점 하나) → ③ 질문 묶음(저장된 확인할 점 하나에서 질문 하나)이다. ②는 ①이, ③은 ①과 그 면접 종류의 ②가 끝난 뒤(성공 · 실패) 돈다.
 * ②가 끝내 실패하면 질문은 확인할 점 없이 앞의 방식으로 만든다.
 */
@Component
class NewGradGeneration {

    private static final Logger log = LoggerFactory.getLogger(NewGradGeneration.class);
    private static final List<String> SUMMARY_ONLY = Collections.singletonList("SUMMARY");
    private static final List<String> QUESTIONS_ONLY = Collections.singletonList("QUESTIONS");
    /** 면접 종류별 리포트(2026-12-14): 질문 유형마다 요약 한 칸 + 확인할 점 하나. */
    private static final List<String> KIND_PARTS = Arrays.asList("KIND_SUMMARY", "CHECK_POINTS");
    /** 면접 종류별 리포트의 지시문 판(prompt_version). 서버가 정한 글자다. */
    static final String PROMPT_KIND = "kind-report-v1";

    private final NewGradPreInterviewReportRepository reportRepository;
    private final NewGradQuestionSetRepository setRepository;
    private final NewGradQuestionRepository questionRepository;
    private final NewGradKindReportRepository kindRepository;
    private final NewGradCheckPointRepository checkPointRepository;
    private final NewGradRecruitmentRepository seasonRepository;
    private final NewGradStore store;
    private final NewGradSeasons seasons;
    private final AgentConfigService agentConfigService;
    private final QuestionPrepService questionPrepService;
    private final PersonaService personaService;
    private final AgentClient agentClient;
    private final NewGradProperties props;
    private final BriefingProperties briefingProps;
    private final NewGradGenerationRunner runner;
    private final TransactionTemplate tx;
    /** 이 서버에서 지금 Agent 를 부르고 있는 줄(같은 줄을 두 번 돌리지 않게). */
    private final Set<String> working = ConcurrentHashMap.newKeySet();
    /** 고른 질문만 다시 만드는 묶음 → 고른 질문 ID(바탕 묶음의 준비된 질문). 요청 안에서 만들고 끝나면 지운다. */
    private final Map<String, Set<String>> selections = new ConcurrentHashMap<String, Set<String>>();
    /** 고른 예상 꼬리질문만 다시 만든 결과(2026-12-09): 묶음 → (바탕의 질문 ID → 새 꼬리질문 글). 저장할 때 쓰고 끝나면 지운다. */
    private final Map<String, Map<String, List<String>>> followUpResults = new ConcurrentHashMap<String, Map<String, List<String>>>();

    NewGradGeneration(NewGradPreInterviewReportRepository reportRepository, NewGradQuestionSetRepository setRepository,
            NewGradQuestionRepository questionRepository, NewGradKindReportRepository kindRepository,
            NewGradCheckPointRepository checkPointRepository, NewGradRecruitmentRepository seasonRepository, NewGradStore store,
            NewGradSeasons seasons, AgentConfigService agentConfigService, QuestionPrepService questionPrepService,
            PersonaService personaService, AgentClient agentClient, NewGradProperties props, BriefingProperties briefingProps,
            @Lazy NewGradGenerationRunner runner, PlatformTransactionManager transactionManager) {
        this.reportRepository = reportRepository;
        this.setRepository = setRepository;
        this.questionRepository = questionRepository;
        this.kindRepository = kindRepository;
        this.checkPointRepository = checkPointRepository;
        this.seasonRepository = seasonRepository;
        this.store = store;
        this.seasons = seasons;
        this.agentConfigService = agentConfigService;
        this.questionPrepService = questionPrepService;
        this.personaService = personaService;
        this.agentClient = agentClient;
        this.props = props;
        this.briefingProps = briefingProps;
        this.runner = runner;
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
        LocalDateTime now = Times.now();
        NewGradQuestionSet set = newSet(recruitmentId, applicantNo, agent, who, cause, now);
        setRepository.save(set);
        NewGradPreInterviewReport report = ensureReport(recruitmentId, applicantNo, who, now);
        // 공통 부분을 새로 만들면 그것을 보고 만드는 면접 종류별 리포트도 새로 만든다
        NewGradKindReport kind = ensureKind(recruitmentId, applicantNo, agent.getId(), report != null, who, now);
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
    void startReport(String recruitmentId, String applicantNo, String who, boolean common, List<String> agentIds) {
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
     * 공통 부분을 새로 만들 때(commonRenewed). 새로 시작했으면 그 줄, 아니면 null.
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
                : current.getNeedsRegenerationCause() == null ? NewGradQuestionSet.CAUSE_MANUAL : current.getNeedsRegenerationCause();
        return newKind(recruitmentId, applicantNo, agentId, cause, who, now);
    }

    private static NewGradQuestionSet newSet(String recruitmentId, String applicantNo, AgentConfigDtos.AgentDto agent, String who, String cause,
            LocalDateTime now) {
        NewGradQuestionSet set = new NewGradQuestionSet();
        set.setRecruitmentId(recruitmentId);
        set.setAgentId(agent.getId());
        set.setApplicantNumber(applicantNo);
        set.setTargetQuestionCount(Integer.valueOf(Math.max(1, Math.min(10, agent.getMaxQuestions()))));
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
                : current.getNeedsRegenerationCause() == null ? NewGradQuestionSet.CAUSE_MANUAL : current.getNeedsRegenerationCause());
        report.setLastAttemptedAt(now);
        report.stamp(who, now);
        return reportRepository.save(report);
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
            log.warn("신입 사전 리포트 만들기를 맡기지 못했습니다(대기열이 가득 찼습니다): {}", reportId, e);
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
            log.warn("신입 질문 만들기를 맡기지 못했습니다(대기열이 가득 찼습니다): {}", setId, e);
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
            log.warn("신입 면접 종류별 리포트 만들기를 맡기지 못했습니다(대기열이 가득 찼습니다): {}", kindId, e);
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

    // ---- 사전 리포트 ----

    /** 사전 리포트 한 줄을 만든다(다른 스레드에서). 끝나면(성공 · 실패) 기다리던 질문 묶음을 돌린다. */
    void executeReport(final String reportId) {
        working.add(reportId);
        try {
            AgentDtos.BriefingRequest request = tx.execute(status -> {
                NewGradPreInterviewReport report = reportRepository.findById(reportId).orElse(null);
                if (report == null || report.isDeleted() || !NewGradPreInterviewReport.RUNNING.equals(report.getGenerationStatus())) {
                    return null;
                }
                // 멈춘 줄을 가리는 기준은 Agent 를 부르기 시작한 때다(대기열에서 기다린 시간은 세지 않는다)
                report.setLastAttemptedAt(Times.now());
                reportRepository.save(report);
                return reportRequest(report);
            });
            if (request == null) {
                return;
            }
            String error = null;
            AgentDtos.BriefingResponse response = null;
            try {
                response = agentClient.createBriefing(request);
                if (response == null || response.getSummary() == null || response.getSummary().isNull()) {
                    error = "AI가 사전 리포트를 만들지 못했습니다.";
                }
            } catch (RuntimeException e) {
                error = message(e);
            }
            final String failed = error;
            final AgentDtos.BriefingResponse result = response;
            Boolean finished = tx.execute(status -> {
                NewGradPreInterviewReport report = reportRepository.findById(reportId).orElse(null);
                if (report == null || !NewGradPreInterviewReport.RUNNING.equals(report.getGenerationStatus())) {
                    return Boolean.FALSE;
                }
                LocalDateTime now = Times.now();
                if (failed != null) {
                    return Boolean.valueOf(failReport(report, failed, now));
                }
                ObjectNode content = result.getSummary().isObject() ? ((ObjectNode) result.getSummary()).deepCopy()
                        : com.interview.common.json.Json.object();
                ArrayNode excluded = content.putArray("excluded");
                if (result.getExcluded() != null) {
                    for (String x : result.getExcluded()) {
                        excluded.add(x);
                    }
                }
                for (NewGradPreInterviewReport other : reportRepository.findByRecruitmentIdAndApplicantNumberInAndDeletedFalse(
                        report.getRecruitmentId(), Collections.singletonList(report.getApplicantNumber()))) {
                    if (other.isCurrent() && !other.getId().equals(report.getId())) {
                        other.setCurrent(Boolean.FALSE);
                        other.touch(AuditedRow.SYSTEM, now);
                        reportRepository.save(other);
                    }
                }
                report.setContent(content);
                report.setAiModelName(cut(result.getModel(), 100));
                report.setGenerationStatus(NewGradPreInterviewReport.SUCCEEDED);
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
            log.error("신입 사전 리포트 만들기가 실패했습니다: {}", reportId, e);
        } finally {
            working.remove(reportId);
        }
    }

    // ---- 면접 종류별 리포트(요약 + 확인할 점) ----

    /**
     * 면접 종류별 리포트 한 줄을 만든다(다른 스레드에서. 2026-12-14): 그 면접 종류의 질문 유형마다 요약 한 칸과 확인할 점 하나.
     * 사전 리포트(공통 부분)가 만드는 중 · 다시 시도 기다림이면 기다린다(그쪽이 끝날 때 다시 불린다). 끝나면(성공 · 실패) 기다리던 질문 묶음을 돌린다.
     */
    void executeKind(final String kindId) {
        working.add(kindId);
        final boolean[] waiting = { false };
        try {
            AgentDtos.BriefingRequest request = tx.execute(status -> {
                NewGradKindReport kind = kindRepository.findById(kindId).orElse(null);
                if (kind == null || kind.isDeleted() || !NewGradPreInterviewReport.RUNNING.equals(kind.getGenerationStatus())) {
                    return null;
                }
                if (commonInFlight(kind.getRecruitmentId(), kind.getApplicantNumber())) {
                    waiting[0] = true;
                    return null;
                }
                kind.setLastAttemptedAt(Times.now());
                kind.setPromptVersion(PROMPT_KIND);
                AgentDtos.BriefingRequest made = kindRequest(kind);
                kindRepository.save(kind);
                return made;
            });
            if (request == null) {
                return;
            }
            String error = null;
            AgentDtos.BriefingResponse response = null;
            try {
                response = agentClient.createBriefing(request);
                if (response == null || response.getKindSummary() == null || response.getKindSummary().isNull()) {
                    error = "AI가 면접 종류별 요약을 만들지 못했습니다.";
                }
            } catch (RuntimeException e) {
                error = message(e);
            }
            final String failed = error;
            final AgentDtos.BriefingResponse result = response;
            Boolean finished = tx.execute(status -> {
                NewGradKindReport kind = kindRepository.findById(kindId).orElse(null);
                if (kind == null || !NewGradPreInterviewReport.RUNNING.equals(kind.getGenerationStatus())) {
                    return Boolean.FALSE;
                }
                LocalDateTime now = Times.now();
                if (failed != null) {
                    return Boolean.valueOf(failKind(kind, failed, now));
                }
                saveKindItems(kind, result, now);
                for (NewGradKindReport other : kindRepository.findByRecruitmentIdAndApplicantNumberInAndDeletedFalse(kind.getRecruitmentId(),
                        Collections.singletonList(kind.getApplicantNumber()))) {
                    if (other.isCurrent() && !other.getId().equals(kind.getId()) && other.getAgentId().equals(kind.getAgentId())) {
                        other.setCurrent(Boolean.FALSE);
                        other.touch(AuditedRow.SYSTEM, now);
                        kindRepository.save(other);
                    }
                }
                kind.setAiModelName(cut(result.getModel(), 100));
                kind.setGenerationStatus(NewGradPreInterviewReport.SUCCEEDED);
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
     * 요청: 그 에이전트의 질문 유형과 공통 부분의 요약(있으면)으로 질문 유형마다 요약 한 칸과 확인할 점 하나를 만든다.
     * 쓴 공통 리포트를 줄에 적는다. 그 면접 종류가 없거나 쓰지 않거나 지원자 정보가 없으면 만들 수 없다(오류로 친다).
     */
    private AgentDtos.BriefingRequest kindRequest(NewGradKindReport kind) {
        AgentConfigDtos.AgentDto agent = agentById(kind.getAgentId());
        InterviewType type = agent == null ? null : NewGradQuestions.interviewType(agent.getInterviewType());
        if (agent == null || !agent.isEnabled() || type == null) {
            throw new IllegalStateException("이 면접 종류는 없거나 사용하지 않아 면접 종류별 리포트를 만들 수 없습니다.");
        }
        NewGradRecruitment season = seasonRepository.findById(kind.getRecruitmentId()).orElse(null);
        NewGradStore.Snapshot data = season == null ? null : store.snapshot(season, Collections.singletonList(kind.getApplicantNumber()));
        List<ObjectNode> rows = data == null ? new ArrayList<ObjectNode>() : data.of(NewGradKinds.APPLICANT, kind.getApplicantNumber());
        if (rows.isEmpty()) {
            throw new IllegalStateException("지원자 정보가 없습니다.");
        }
        AgentDtos.BriefingRequest request = baseRequest(data, rows.get(0));
        request.setInterviewType(type);
        request.setQuestionCount(new AgentDtos.QuestionCount(0, 0));
        request.setQuestionSetting(questionPrepService.findFor(Track.NEW_GRAD, agent.getApplicantType(), agent.getInterviewType()));
        request.setParts(KIND_PARTS);
        kind.setPreInterviewReportId(null);
        for (NewGradPreInterviewReport r : reportRepository.findByRecruitmentIdAndApplicantNumberInAndDeletedFalse(kind.getRecruitmentId(),
                Collections.singletonList(kind.getApplicantNumber()))) {
            if (r.isCurrent() && r.getContent() != null) {
                ObjectNode summary = r.getContent().deepCopy();
                summary.remove("excluded");
                request.setSummary(summary);
                kind.setPreInterviewReportId(r.getId());
            }
        }
        return request;
    }

    /**
     * 결과를 칸으로 넣는다: 요약이 온 질문 유형마다 한 줄(요약 + 근거 + 확인할 점). 질문 유형의 이름이 맞지 않는 것은 뺀다.
     * 순서(sequence_number)는 질문을 고를 차례다(2026-12-14): Agent 가 준 확인할 점의 차례(순위 → 같은 순위 안에서 관련이 큰 것 → 모자랄 때만)대로 두고,
     * 확인할 점이 오지 않은 칸(제목 · 설명을 비움)은 그 뒤에 질문 유형 순서로 둔다.
     */
    private void saveKindItems(NewGradKindReport kind, AgentDtos.BriefingResponse response, LocalDateTime now) {
        Map<String, JsonNode> summaries = new HashMap<String, JsonNode>();
        for (JsonNode item : response.getKindSummary().path("items")) {
            String name = item.path("questionTypeName").asText("").trim();
            if (!name.isEmpty() && !item.path("summary").asText("").trim().isEmpty() && !summaries.containsKey(name)) {
                summaries.put(name, item);
            }
        }
        Map<String, AgentDtos.CheckPointPart> points = new java.util.LinkedHashMap<String, AgentDtos.CheckPointPart>();
        for (AgentDtos.CheckPointPart c : response.getCheckPoints() == null ? new ArrayList<AgentDtos.CheckPointPart>() : response.getCheckPoints()) {
            String name = c == null || c.getQuestionTypeName() == null ? "" : c.getQuestionTypeName().trim();
            if (!name.isEmpty() && c.getTitle() != null && !c.getTitle().trim().isEmpty() && !points.containsKey(name)) {
                points.put(name, c);
            }
        }
        Map<String, String> typeIds = typeIdsOf(agentById(kind.getAgentId()));
        List<String> names = new ArrayList<String>();
        for (String name : points.keySet()) {
            if (typeIds.containsKey(name) && summaries.containsKey(name)) {
                names.add(name);
            }
        }
        for (String name : typeIds.keySet()) {
            if (summaries.containsKey(name) && !names.contains(name)) {
                names.add(name);
            }
        }
        int order = 0;
        for (String name : names) {
            Map.Entry<String, String> type = new java.util.AbstractMap.SimpleEntry<String, String>(name, typeIds.get(name));
            JsonNode item = summaries.get(name);
            order++;
            NewGradCheckPoint row = new NewGradCheckPoint();
            row.setKindReportId(kind.getId());
            row.setSequenceNumber(Integer.valueOf(order));
            row.setQuestionTypeId(type.getValue());
            row.setQuestionTypeName(cut(type.getKey(), 100));
            row.setSummary(cut(item.path("summary").asText("").trim(), 1000));
            StringBuilder sources = new StringBuilder();
            for (JsonNode x : item.path("sources")) {
                String source = x.asText("").trim();
                if (!source.isEmpty()) {
                    sources.append(sources.length() == 0 ? "" : ", ").append(source);
                }
            }
            row.setSources(sources.length() == 0 ? null : cut(sources.toString(), 500));
            AgentDtos.CheckPointPart c = points.get(type.getKey());
            if (c != null) {
                String detail = c.getDetail() == null ? "" : c.getDetail().trim();
                row.setTitle(cut(c.getTitle().trim(), 200));
                row.setContent(cut(detail.isEmpty() ? c.getTitle().trim() : detail, 1000));
            }
            row.stamp(kind.getCreatedBy(), now);
            checkPointRepository.save(row);
        }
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

    private AgentDtos.BriefingRequest reportRequest(NewGradPreInterviewReport report) {
        NewGradRecruitment season = seasonRepository.findById(report.getRecruitmentId()).orElse(null);
        // 그 지원자의 줄만 읽는다(2026-12-07. 저녁 자동 생성이 지원자마다 부르므로 시즌 전체를 읽으면 지원자 수의 제곱으로 늘어난다)
        NewGradStore.Snapshot data = season == null ? null : store.snapshot(season, java.util.Collections.singletonList(report.getApplicantNumber()));
        List<ObjectNode> rows = data == null ? new ArrayList<ObjectNode>() : data.of(NewGradKinds.APPLICANT, report.getApplicantNumber());
        if (rows.isEmpty()) {
            throw new IllegalStateException("지원자 정보가 없습니다.");
        }
        AgentDtos.BriefingRequest request = baseRequest(data, rows.get(0));
        // 사전 리포트는 면접 종류와 상관없이 지원자마다 하나다. 요청의 면접 종류 칸은 인성으로 채운다
        request.setInterviewType(InterviewType.PERSONALITY);
        request.setQuestionCount(new AgentDtos.QuestionCount(0, 0));
        request.setParts(SUMMARY_ONLY);
        return request;
    }

    private AgentDtos.BriefingRequest baseRequest(NewGradStore.Snapshot data, ObjectNode row) {
        AgentDtos.BriefingRequest request = new AgentDtos.BriefingRequest();
        request.setTrack(Track.NEW_GRAD);
        String job = s(row, "job_category");
        request.setJobTitle(job.isEmpty() ? null : job);
        request.setCandidate(new AgentDtos.CandidatePart(NewGradCandidates.profile(data, row)));
        // 유형 코드를 그대로 보내고 이름을 함께 싣는다(API 명세 4.1. 관리자가 코드 관리에서 더한 유형도 간다)
        String type = NewGradCandidates.typeCode(row);
        request.setApplicantType(type);
        request.setApplicantTypeName(agentConfigService.applicantTypeName(type));
        return request;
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
            return waiting;
        });
        for (String id : ids) {
            kickSet(id);
        }
    }

    // ---- 질문 묶음 ----

    /** Agent 로 보낼 것. */
    private static final class Prepared {
        AgentDtos.BriefingRequest request;
        AgentConfigDtos.AgentDto agent;
        String reportId;
        /** 만들 때 쓴 면접 종류별 리포트(2026-12-14)와 그 확인할 점: 질문 유형 이름 → 확인할 점 ID. */
        String kindReportId;
        Map<String, String> checkPoints = new HashMap<String, String>();
        String personaId;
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
     * 면접위원이 자기 질문을 다시 만든다: 요청 안에서 바로 Agent 를 부르고 결과를 돌려준다(화면이 응답으로 새 질문을 받는다).
     * 다시 시도하지 않는다: 실패하면 그 줄은 FAILED 로 남고 앞의 지금 쓰는 줄이 그대로 쓰인다. 돌려주는 값: 끝난 뒤의 묶음.
     * 트랜잭션 밖에서 부른다.
     */
    NewGradQuestionSet generateForInterviewer(final String recruitmentId, final String applicantNo, final AgentConfigDtos.AgentDto agent,
            final String employeeNo, final String personaId) {
        return generateForInterviewer(recruitmentId, applicantNo, agent, employeeNo, personaId, null, null);
    }

    /**
     * baseSetId · selected 가 있으면 고른 질문만 다시 만든다(범위 SELECTED): 바탕 묶음의 질문 가운데 selected(준비된 질문의 ID)만
     * Agent 가 새로 만든 질문으로 바꾸고 나머지는 그대로 옮겨 적는다(옮겨 적은 줄은 copied_from_question_id 로 바탕 줄을 가리킨다).
     */
    NewGradQuestionSet generateForInterviewer(final String recruitmentId, final String applicantNo, final AgentConfigDtos.AgentDto agent,
            final String employeeNo, final String personaId, final String baseSetId, final Set<String> selected) {
        final String setId = tx.execute(status -> {
            LocalDateTime now = Times.now();
            NewGradQuestionSet set = newSet(recruitmentId, applicantNo, agent, employeeNo, NewGradQuestionSet.CAUSE_MANUAL, now);
            set.setCreatorKind(NewGradQuestionSet.CREATOR_INTERVIEWER);
            set.setInterviewerEmployeeNumber(employeeNo);
            set.setPersonaId(personaId);
            if (baseSetId != null && selected != null && !selected.isEmpty()) {
                set.setRegenerationScope(NewGradQuestionSet.SCOPE_SELECTED);
                set.setBaseQuestionSetId(baseSetId);
            }
            return setRepository.save(set).getId();
        });
        working.add(setId);
        if (baseSetId != null && selected != null && !selected.isEmpty()) {
            selections.put(setId, selected);
        }
        try {
            run(setId, false);
        } finally {
            working.remove(setId);
            selections.remove(setId);
            followUpResults.remove(setId);
        }
        return setRepository.findById(setId).orElse(null);
    }

    /**
     * 관리자가 기본 질문 묶음에서 고른 질문만 다시 만든다(2026-12-06. API 명세 10.3): 만드는 중인 묶음을 돌려준다(2026-12-09 바뀜).
     * 사전 리포트는 그대로다. 다시 시도하지 않는다. 트랜잭션 밖에서 부른다.
     */
    NewGradQuestionSet regenerateSelectedDefault(final String recruitmentId, final String applicantNo, final AgentConfigDtos.AgentDto agent,
            final String who, final String baseSetId, final Set<String> selected) {
        // 2026-12-09(라 묶음 5번): 요청 안에서 기다리지 않는다. 묶음(만드는 중, 범위 SELECTED)을 저장하고 다른 스레드에 맡긴 뒤 바로 돌아온다.
        // 고른 질문 ID 는 이 서버의 메모리에만 둔다(DB 에 칸이 없다): 서버가 멈추면 그 묶음은 멈춘 줄 확인이 실패로 적는다(다시 시도하지 않는다)
        final String setId = tx.execute(status -> {
            NewGradQuestionSet set = newSet(recruitmentId, applicantNo, agent, who, NewGradQuestionSet.CAUSE_MANUAL, Times.now());
            set.setRegenerationScope(NewGradQuestionSet.SCOPE_SELECTED);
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
            log.warn("신입 고른 질문 다시 만들기를 맡기지 못했습니다(대기열이 가득 찼습니다): {}", setId, e);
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
            followUpResults.remove(setId);
        }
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
        List<NewGradQuestion> base = new ArrayList<NewGradQuestion>(questionRepository.findByQuestionSetIdInAndDeletedFalse(Collections.singletonList(baseSetId)));
        Collections.sort(base, new Comparator<NewGradQuestion>() {
            @Override
            public int compare(NewGradQuestion x, NewGradQuestion y) {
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
        for (NewGradQuestion top : base) {
            if (top.getParentQuestionId() != null || picked.contains(top.getId())) {
                continue;
            }
            List<String> keep = new ArrayList<String>();
            int count = 0;
            int at = 0;
            for (NewGradQuestion child : base) {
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
            log.warn("신입 예상 꼬리질문을 다시 만들지 못했습니다: {} ({})", setId, message(e));
            followUpResults.put(setId, result);
            return null;
        }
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
        AgentDtos.BriefingResponse response = null;
        if (error == null) {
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
        tx.execute(status -> {
            NewGradQuestionSet set = setRepository.findById(setId).orElse(null);
            if (set == null || !NewGradQuestionSet.RUNNING.equals(set.getGenerationResult())) {
                return null;
            }
            LocalDateTime now = Times.now();
            if (failed != null) {
                failSet(set, failed, retryable && prepared.blocked == null, now);
            } else {
                saveQuestions(set, prepared, result, now);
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
        ObjectNode row = rows.get(0);
        AgentDtos.BriefingRequest request = baseRequest(data, row);
        request.setInterviewType(type);
        int total = set.getTargetQuestionCount().intValue();
        int jd = total * briefingProps.getJdQuestionCount()
                / Math.max(1, briefingProps.getJdQuestionCount() + briefingProps.getResumeQuestionCount());
        request.setQuestionCount(new AgentDtos.QuestionCount(jd, total - jd));
        // 신입 조 면접에는 실시간 꼬리 질문 추천이 없으므로 예상 꼬리 질문을 함께 만든다
        request.setPredictedFollowUps(Integer.valueOf(Math.max(0, agent.getMaxFollowUps())));
        request.setQuestionSetting(questionPrepService.findFor(Track.NEW_GRAD, agent.getApplicantType(), agent.getInterviewType()));
        // 2026-12-15: 기본 묶음은 페르소나 없이 만든다(페르소나마다 말투만 바꾼 묶음은 따로 만든다)
        Persona persona = null;
        if (!set.isDefaultSet() && set.getPersonaId() != null) {
            persona = personaService.resolver().resolve(set.getPersonaId(), false);
        }
        request.setPersona(PersonaParts.agent(persona));
        request.setParts(QUESTIONS_ONLY);
        // 확인할 점이 있으면 거기서 만든다(확인할 점 하나에서 질문 하나라 JD · 이력서로 나누지 않는다). 없으면 앞의 방식 그대로
        if (kindCurrent != null) {
            List<AgentDtos.CheckPointPart> points = new ArrayList<AgentDtos.CheckPointPart>();
            for (NewGradCheckPoint c : checkPointsOf(kindCurrent.getId())) {
                if (c.getTitle() != null) {
                    points.add(new AgentDtos.CheckPointPart(c.getQuestionTypeName(), c.getTitle(), c.getContent()));
                    p.checkPoints.put(c.getQuestionTypeName(), c.getId());
                }
            }
            if (!points.isEmpty()) {
                request.setCheckPoints(points);
                request.setQuestionCount(new AgentDtos.QuestionCount(0, total));
                p.kindReportId = kindCurrent.getId();
            }
        }
        if (current != null && current.getContent() != null) {
            ObjectNode summary = current.getContent().deepCopy();
            summary.remove("excluded");
            request.setSummary(summary);
            p.reportId = current.getId();
        }
        p.request = request;
        p.agent = agent;
        p.personaId = persona == null ? null : persona.getId();
        return p;
    }

    /** 그 면접 종류별 리포트의 칸(순서대로). */
    private List<NewGradCheckPoint> checkPointsOf(String kindReportId) {
        List<NewGradCheckPoint> rows = new ArrayList<NewGradCheckPoint>(
                checkPointRepository.findByKindReportIdInAndDeletedFalse(Collections.singletonList(kindReportId)));
        Collections.sort(rows, new Comparator<NewGradCheckPoint>() {
            @Override
            public int compare(NewGradCheckPoint x, NewGradCheckPoint y) {
                return Integer.compare(x.getSequenceNumber().intValue(), y.getSequenceNumber().intValue());
            }
        });
        return rows;
    }

    private void failSet(NewGradQuestionSet set, String reason, boolean retryable, LocalDateTime now) {
        boolean retry = retryable && set.getAttemptCount().intValue() < props.getGeneration().getMaxAttempts();
        set.setGenerationResult(retry ? NewGradQuestionSet.RETRY : NewGradQuestionSet.FAILED);
        set.setNextAttemptAt(retry ? now.plusSeconds(props.getGeneration().getRetrySeconds()) : null);
        set.setFailureReason(cut(reason, 1000));
        set.touch(AuditedRow.SYSTEM, now);
        setRepository.save(set);
    }

    /** 결과를 저장한다: 질문 줄을 한꺼번에 넣고, 결과(OK · SHORT · FALLBACK)를 정하고, 이 줄을 지금 쓰는 줄로 바꾼다. */
private void saveQuestions(NewGradQuestionSet set, Prepared prepared, AgentDtos.BriefingResponse response, LocalDateTime now) {
        Set<String> selected = selections.get(set.getId());
        if (NewGradQuestionSet.SCOPE_SELECTED.equals(set.getRegenerationScope())) {
            saveSelected(set, prepared, response, selected == null ? Collections.<String>emptySet() : selected, now);
            return;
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
            return;
        }
        finish(set, prepared, response, count, target, fallbacks, now);
    }

    /** Agent 가 만든 질문 하나와 그 예상 꼬리 질문을 넣는다. 돌려주는 값: 대체 질문인가. */
    private boolean addGenerated(NewGradQuestionSet set, Prepared prepared, AgentDtos.GeneratedQuestion g, int sequence, LocalDateTime now) {
        int maxFollowUps = Math.max(0, prepared.agent.getMaxFollowUps());
        String who = set.getCreatedBy();
        NewGradQuestion q = new NewGradQuestion();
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
        // 확인할 점에서 만든 질문은 그 확인할 점과 잇는다(대체 질문은 잇지 않는다. 2026-12-14)
        if (!g.isFallback()) {
            q.setCheckPointId(prepared.checkPoints.get(typeName));
            // 첫 질문 지수 · 예상 답변 유형 · 평가 가이드(2026-12-15. v9 질문 상세): 대체 질문에는 두지 않는다
            Integer score = g.getFirstScore();
            q.setFirstQuestionScore(score == null ? null : Integer.valueOf(Math.max(0, Math.min(100, score.intValue()))));
            q.setExpectedAnswerTypes(NewGradQuestions.joinLines(g.getAnswerTypes(), 400));
            q.setEvaluationGuide(NewGradQuestions.joinLines(g.getGuide(), 400));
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
            NewGradQuestion child = new NewGradQuestion();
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
    private void saveSelected(NewGradQuestionSet set, Prepared prepared, AgentDtos.BriefingResponse response, Set<String> selected,
            LocalDateTime now) {
        List<NewGradQuestion> base = new ArrayList<NewGradQuestion>(
                questionRepository.findByQuestionSetIdInAndDeletedFalse(Collections.singletonList(set.getBaseQuestionSetId())));
        Collections.sort(base, new Comparator<NewGradQuestion>() {
            @Override
            public int compare(NewGradQuestion x, NewGradQuestion y) {
                return Integer.compare(x.getSequenceNumber().intValue(), y.getSequenceNumber().intValue());
            }
        });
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
        for (NewGradQuestion old : base) {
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
            NewGradQuestion copy = copyOf(old, set.getId(), null, count, who, now);
            if (copy.isFallback()) {
                fallbacks++;
            }
            int order = 0;
            // 고른 예상 꼬리질문(질문 ID#f순번)은 새로 받은 글로 바꾼다(2026-12-09). 받은 글이 모자라면 그대로 옮겨 적는다
            Map<String, List<String>> redone = followUpResults.get(set.getId());
            List<String> freshNewGradQuestion = redone == null || redone.get(old.getId()) == null ? new ArrayList<String>()
                    : new ArrayList<String>(redone.get(old.getId()));
            for (NewGradQuestion child : children.get(old.getId()) == null ? new ArrayList<NewGradQuestion>() : children.get(old.getId())) {
                String key = old.getId() + "#f" + order;
                order++;
                if (selected.contains(key) && !freshNewGradQuestion.isEmpty()) {
                    made++;
                    NewGradQuestion redo = new NewGradQuestion();
                    redo.setQuestionSetId(set.getId());
                    redo.setParentQuestionId(copy.getId());
                    redo.setSequenceNumber(Integer.valueOf(order));
                    redo.setQuestionText(cut(freshNewGradQuestion.remove(0), 1000));
                    redo.stamp(who, now);
                    questionRepository.save(redo);
                    continue;
                }
                copyOf(child, set.getId(), copy.getId(), order, who, now);
            }
        }
        if (made == 0) {
            failSet(set, "AI가 고른 질문을 다시 만들지 못했습니다.", false, now);
            return;
        }
        finish(set, prepared, response, count, count, fallbacks, now);
    }

    private NewGradQuestion copyOf(NewGradQuestion old, String setId, String parentId, int sequence, String who, LocalDateTime now) {
        NewGradQuestion q = new NewGradQuestion();
        q.setQuestionSetId(setId);
        q.setParentQuestionId(parentId);
        q.setCopiedFromQuestionId(old.getId());
        q.setCheckPointId(old.getCheckPointId());
        q.setSequenceNumber(Integer.valueOf(sequence));
        q.setQuestionText(old.getQuestionText());
        q.setQuestionTypeId(old.getQuestionTypeId());
        q.setQuestionTypeName(old.getQuestionTypeName());
        q.setQuestionTypePriority(old.getQuestionTypePriority());
        q.setReferencedInformation(old.getReferencedInformation());
        q.setFallback(Boolean.valueOf(old.isFallback()));
        q.setFirstQuestionScore(old.getFirstQuestionScore());
        q.setExpectedAnswerTypes(old.getExpectedAnswerTypes());
        q.setEvaluationGuide(old.getEvaluationGuide());
        q.stamp(who, now);
        return questionRepository.save(q);
    }

    /** 결과(OK · SHORT · FALLBACK)를 정하고 이 줄을 지금 쓰는 줄로 바꾼다(같은 쪽의 앞 줄은 지난 줄로). */
    private void finish(NewGradQuestionSet set, Prepared prepared, AgentDtos.BriefingResponse response, int count, int target, int fallbacks,
            LocalDateTime now) {
        for (NewGradQuestionSet other : setRepository.findByRecruitmentIdAndApplicantNumberInAndDeletedFalse(set.getRecruitmentId(),
                Collections.singletonList(set.getApplicantNumber()))) {
            if (other.isCurrent() && !other.getId().equals(set.getId()) && other.getAgentId().equals(set.getAgentId())
                    && other.getCreatorKind().equals(set.getCreatorKind())
                    && same(other.getInterviewerEmployeeNumber(), set.getInterviewerEmployeeNumber())) {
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
            set.setFailureReason("AI가 질문 " + target + "개 가운데 " + count + "개만 만들었습니다.");
        } else {
            set.setGenerationResult(NewGradQuestionSet.OK);
            set.setFailureReason(null);
        }
        set.setPreInterviewReportId(prepared.reportId);
        set.setKindReportId(prepared.kindReportId);
        set.setPersonaId(prepared.personaId);
        set.setAiModelName(cut(response.getModel(), 100));
        set.setGeneratedAt(now);
        set.setCurrent(Boolean.TRUE);
        set.touch(AuditedRow.SYSTEM, now);
        setRepository.save(set);
        if (set.isDefaultSet()) {
            startPersonaSets(set, null, now);
        }
    }

    // ---- 페르소나 묶음(2026-12-15. API 명세 10.3 "페르소나 묶음") ----

    /**
     * 기본 묶음 base 가 지금 쓰는 줄이 되면(부르는 쪽 트랜잭션 안에서) 페르소나마다 페르소나 묶음을 만드는 중으로 넣고, 커밋 뒤 돌린다.
     * personaIds 가 null 이면 사용 중인 모든 페르소나. 넣은 묶음 수를 돌려준다.
     */
    int startPersonaSets(NewGradQuestionSet base, Collection<String> personaIds, LocalDateTime now) {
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
        final List<String> ids = new ArrayList<String>();
        for (String personaId : targets) {
            NewGradQuestionSet set = new NewGradQuestionSet();
            set.setRecruitmentId(base.getRecruitmentId());
            set.setAgentId(base.getAgentId());
            set.setApplicantNumber(base.getApplicantNumber());
            set.setCreatorKind(NewGradQuestionSet.CREATOR_PERSONA);
            set.setPersonaId(personaId);
            set.setDefaultQuestionSetId(base.getId());
            set.setPreInterviewReportId(base.getPreInterviewReportId());
            set.setKindReportId(base.getKindReportId());
            set.setTargetQuestionCount(base.getTargetQuestionCount());
            set.setGenerationResult(NewGradQuestionSet.RUNNING);
            set.setCreationCause(base.getCreationCause());
            set.setLastAttemptedAt(now);
            set.stamp(AuditedRow.SYSTEM, now);
            ids.add(setRepository.save(set).getId());
        }
        afterCommit(new Runnable() {
            @Override
            public void run() {
                for (String id : ids) {
                    kickSet(id);
                }
            }
        });
        return ids.size();
    }

    /** 말투를 바꿀 것: 기본 묶음의 준비된 질문마다 그 줄과 꼬리질문, 그리고 앞 페르소나 묶음에서 옮겨 적을 수 있으면 그 줄들. */
    private static final class PersonaPlan {
        NewGradQuestionSet base;
        Persona persona;
        AgentConfigDtos.AgentDto agent;
        List<NewGradQuestion> mains = new ArrayList<NewGradQuestion>();
        Map<String, List<NewGradQuestion>> children = new HashMap<String, List<NewGradQuestion>>();
        /** 기본 줄 ID → 옮겨 적을 앞 페르소나 줄(그 기본 줄이 앞 기본 묶음에서 옮겨 온 것이고, 앞 페르소나 묶음에 짝이 있을 때). */
        Map<String, NewGradQuestion> reuse = new HashMap<String, NewGradQuestion>();
        /** 말투를 바꿀 준비된 질문(기본 줄). */
        List<NewGradQuestion> restyle = new ArrayList<NewGradQuestion>();
        String blocked;
    }

    /** 페르소나 묶음 하나를 만든다(다른 스레드에서). 실패하면 다시 시도 기다림(시도 횟수가 남았으면). */
    private void runPersona(final String setId) {
        final PersonaPlan plan = tx.execute(status -> {
            NewGradQuestionSet set = setRepository.findById(setId).orElse(null);
            if (set == null || set.isDeleted() || !NewGradQuestionSet.RUNNING.equals(set.getGenerationResult())) {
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
            request.setTrack(Track.NEW_GRAD);
            request.setInterviewType(NewGradQuestions.interviewType(plan.agent.getInterviewType()));
            request.setPersona(PersonaParts.agent(plan.persona));
            for (NewGradQuestion main : plan.restyle) {
                List<String> follows = new ArrayList<String>();
                for (NewGradQuestion child : plan.children.get(main.getId())) {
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
            NewGradQuestionSet set = setRepository.findById(setId).orElse(null);
            if (set == null || !NewGradQuestionSet.RUNNING.equals(set.getGenerationResult())) {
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
            plan.blocked = "쓰지 않는 페르소나입니다.";
            return plan;
        }
        if (plan.agent == null || NewGradQuestions.interviewType(plan.agent.getInterviewType()) == null) {
            plan.blocked = "이 면접 종류는 없어 질문을 만들 수 없습니다.";
            return plan;
        }
        List<NewGradQuestion> rows = questionRepository.findByQuestionSetIdInAndDeletedFalse(Collections.singletonList(plan.base.getId()));
        Collections.sort(rows, BY_SEQUENCE);
        for (NewGradQuestion q : rows) {
            if (q.getParentQuestionId() == null) {
                plan.mains.add(q);
                plan.children.put(q.getId(), new ArrayList<NewGradQuestion>());
            }
        }
        for (NewGradQuestion q : rows) {
            if (q.getParentQuestionId() != null && plan.children.containsKey(q.getParentQuestionId())) {
                plan.children.get(q.getParentQuestionId()).add(q);
            }
        }
        // 고른 질문만 다시 만든 기본 묶음이면, 옮겨 온 질문은 그 페르소나의 앞 묶음(지금 쓰는 줄)에서 옮겨 적는다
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
        for (NewGradQuestion main : plan.mains) {
            boolean reusable = main.getCopiedFromQuestionId() != null && previous.containsKey(main.getCopiedFromQuestionId());
            for (NewGradQuestion child : plan.children.get(main.getId())) {
                reusable = reusable && child.getCopiedFromQuestionId() != null && previous.containsKey(child.getCopiedFromQuestionId());
            }
            if (reusable) {
                plan.reuse.put(main.getId(), previous.get(main.getCopiedFromQuestionId()));
                for (NewGradQuestion child : plan.children.get(main.getId())) {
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
    private void savePersona(NewGradQuestionSet set, PersonaPlan plan, com.interview.agent.dto.RestyleDtos.Response response, LocalDateTime now) {
        Map<String, com.interview.agent.dto.RestyleDtos.Question> styled = new HashMap<String, com.interview.agent.dto.RestyleDtos.Question>();
        for (int i = 0; i < plan.restyle.size(); i++) {
            styled.put(plan.restyle.get(i).getId(), response.getQuestions().get(i));
        }
        for (NewGradQuestion main : plan.mains) {
            com.interview.agent.dto.RestyleDtos.Question mine = styled.get(main.getId());
            NewGradQuestion copy = personaRow(main, set.getId(), null, mine != null ? mine.getText() : plan.reuse.get(main.getId()).getQuestionText(), now);
            List<NewGradQuestion> children = plan.children.get(main.getId());
            for (int i = 0; i < children.size(); i++) {
                NewGradQuestion child = children.get(i);
                String text = mine != null ? mine.getFollowUps().get(i) : plan.reuse.get(child.getId()).getQuestionText();
                personaRow(child, set.getId(), copy.getId(), text, now);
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
        set.setAiModelName(cut(response == null ? "-" : response.getModel(), 100));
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
        q.setCheckPointId(base.getCheckPointId());
        q.setSequenceNumber(base.getSequenceNumber());
        q.setQuestionText(cut(text == null || text.trim().isEmpty() ? base.getQuestionText() : text.trim(), 1000));
        q.setQuestionTypeId(base.getQuestionTypeId());
        q.setQuestionTypeName(base.getQuestionTypeName());
        q.setQuestionTypePriority(base.getQuestionTypePriority());
        q.setReferencedInformation(base.getReferencedInformation());
        q.setFallback(Boolean.valueOf(base.isFallback()));
        q.setFirstQuestionScore(base.getFirstQuestionScore());
        q.setExpectedAnswerTypes(base.getExpectedAnswerTypes());
        q.setEvaluationGuide(base.getEvaluationGuide());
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
    Map<String, Set<String>> personaSetsByBase(String recruitmentId) {
        Map<String, Set<String>> out = new HashMap<String, Set<String>>();
        for (NewGradQuestionSet s : setRepository.findByRecruitmentIdAndCreatorKindAndDeletedFalse(recruitmentId, NewGradQuestionSet.CREATOR_PERSONA)) {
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
     * 주기적으로 본다({@link NewGradGenerationRunner#poll}): 다시 시도할 때가 된 줄을 다시 돌리고, 만드는 중인 채 너무 오래된 줄(서버가 멈췄다)은 오류로 친다.
     * 돌려주는 값: 다시 돌린 줄 수.
     */
    int sweep(final LocalDateTime now) {
        final List<String> reports = new ArrayList<String>();
        final List<String> kinds = new ArrayList<String>();
        final List<String> sets = new ArrayList<String>();
        tx.execute(status -> {
            LocalDateTime staleBefore = now.minusMinutes(props.getGeneration().getStaleMinutes());
            // 고른 질문만 다시 만들기는 더 일찍 멈춘 것으로 본다(2026-12-10): 두 기준 가운데 늦은 때로 읽고 줄마다 가린다
            LocalDateTime selectedStaleBefore = now.minusMinutes(props.getGeneration().getSelectedStaleMinutes());
            LocalDateTime setsBefore = selectedStaleBefore.isAfter(staleBefore) ? selectedStaleBefore : staleBefore;
            for (NewGradPreInterviewReport r : reportRepository
                    .findByGenerationStatusAndLastAttemptedAtLessThanAndDeletedFalse(NewGradPreInterviewReport.RUNNING, staleBefore)) {
                if (!working.contains(r.getId())) {
                    failReport(r, "서버가 멈춰 만들기가 끝나지 않았습니다.", now);
                }
            }
            for (NewGradKindReport k : kindRepository
                    .findByGenerationStatusAndLastAttemptedAtLessThanAndDeletedFalse(NewGradPreInterviewReport.RUNNING, staleBefore)) {
                // 공통 부분을 기다리는 줄은 멈춘 것이 아니다
                if (!working.contains(k.getId()) && !commonInFlight(k.getRecruitmentId(), k.getApplicantNumber())) {
                    failKind(k, "서버가 멈춰 만들기가 끝나지 않았습니다.", now);
                }
            }
            for (NewGradQuestionSet s : setRepository.findByGenerationResultAndLastAttemptedAtLessThanAndDeletedFalse(NewGradQuestionSet.RUNNING,
                    setsBefore)) {
                boolean selected = NewGradQuestionSet.SCOPE_SELECTED.equals(s.getRegenerationScope());
                if (!s.getLastAttemptedAt().isBefore(selected ? selectedStaleBefore : staleBefore)) {
                    continue;
                }
                // 사전 리포트를 기다리는 묶음은 멈춘 것이 아니다
                if (!working.contains(s.getId()) && (s.isPersonaSet() || !reportInFlight(s))) {
                    // 고른 질문만 다시 만들기는 고른 질문 ID 가 메모리에만 있어 다시 시도하지 않는다. 페르소나 묶음은 다시 시도한다(2026-12-15)
                    failSet(s, "서버가 멈춰 만들기가 끝나지 않았습니다.",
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
    void markChanged(String recruitmentId, Collection<String> applicantNos, String who, LocalDateTime now) {
        for (List<String> chunk : com.interview.common.Chunks.of(new ArrayList<String>(applicantNos))) {
            for (NewGradPreInterviewReport r : reportRepository.findByRecruitmentIdAndApplicantNumberInAndDeletedFalse(recruitmentId, chunk)) {
                if ((r.isCurrent() || r.isInFlight()) && !r.isNeedsRegeneration()) {
                    r.setNeedsRegeneration(Boolean.TRUE);
                    r.setNeedsRegenerationCause(NewGradQuestionSet.CAUSE_INFO_CHANGED);
                    r.touch(who, now);
                    reportRepository.save(r);
                }
            }
            for (NewGradKindReport k : kindRepository.findByRecruitmentIdAndApplicantNumberInAndDeletedFalse(recruitmentId, chunk)) {
                if ((k.isCurrent() || k.isInFlight()) && !k.isNeedsRegeneration()) {
                    k.setNeedsRegeneration(Boolean.TRUE);
                    k.setNeedsRegenerationCause(NewGradQuestionSet.CAUSE_INFO_CHANGED);
                    k.touch(who, now);
                    kindRepository.save(k);
                }
            }
            for (NewGradQuestionSet s : setRepository.findByRecruitmentIdAndApplicantNumberInAndDeletedFalse(recruitmentId, chunk)) {
                if (s.isDefaultSet() && (s.isCurrent() || s.isInFlight()) && !s.isNeedsRegeneration()) {
                    s.setNeedsRegeneration(Boolean.TRUE);
                    s.setNeedsRegenerationCause(NewGradQuestionSet.CAUSE_INFO_CHANGED);
                    s.touch(who, now);
                    setRepository.save(s);
                }
            }
        }
    }

    /** 새 파일에서 빠진 지원자: 사전 리포트 · 질문 묶음 · 질문에 지움 표시를 한다(다시 들어와도 되살리지 않는다). */
    void removeApplicants(String recruitmentId, Collection<String> applicantNos, String who, LocalDateTime now) {
        for (List<String> chunk : com.interview.common.Chunks.of(new ArrayList<String>(applicantNos))) {
            for (NewGradPreInterviewReport r : reportRepository.findByRecruitmentIdAndApplicantNumberInAndDeletedFalse(recruitmentId, chunk)) {
                r.remove(who, now);
                reportRepository.save(r);
            }
            List<String> kindIds = new ArrayList<String>();
            for (NewGradKindReport k : kindRepository.findByRecruitmentIdAndApplicantNumberInAndDeletedFalse(recruitmentId, chunk)) {
                k.remove(who, now);
                kindRepository.save(k);
                kindIds.add(k.getId());
            }
            for (List<String> ids : com.interview.common.Chunks.of(kindIds)) {
                for (NewGradCheckPoint c : checkPointRepository.findByKindReportIdInAndDeletedFalse(ids)) {
                    c.remove(who, now);
                    checkPointRepository.save(c);
                }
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
    long activeCount() {
        // 페르소나 묶음도 Agent 를 부르므로 센다(2026-12-15)
        return setRepository.countByGenerationResultAndCreatorKindAndDeletedFalse(NewGradQuestionSet.RUNNING, NewGradQuestionSet.CREATOR_DEFAULT)
                + setRepository.countByGenerationResultAndCreatorKindAndDeletedFalse(NewGradQuestionSet.RUNNING, NewGradQuestionSet.CREATOR_PERSONA);
    }

    /** 가장 최근에 끝난 기본 질문 묶음이 실패(다시 시도 기다림 포함)였으면 그때, 아니면 null. */
    LocalDateTime lastFinishedIfFailed() {
        NewGradQuestionSet last = setRepository.findFirstByCreatorKindAndGenerationResultInAndDeletedFalseOrderByUpdatedAtDesc(
                NewGradQuestionSet.CREATOR_DEFAULT, Arrays.asList(NewGradQuestionSet.OK, NewGradQuestionSet.SHORT, NewGradQuestionSet.FALLBACK,
                        NewGradQuestionSet.FAILED, NewGradQuestionSet.RETRY));
        return last == null || last.isDone() ? null : last.getUpdatedAt();
    }

    /** 그 동안에 접수한 기본 질문 묶음의 수: { 만든 것, 실패한 것, 만드는 중 · 다시 시도 기다림 }. */
    long[] countsCreatedBetween(LocalDateTime from, LocalDateTime to) {
        long[] counts = new long[3];
        for (NewGradQuestionSet s : setRepository.findByCreatorKindAndCreatedAtGreaterThanEqualAndCreatedAtLessThanAndDeletedFalse(
                NewGradQuestionSet.CREATOR_DEFAULT, from, to)) {
            counts[s.isDone() ? 0 : s.isInFlight() ? 2 : 1]++;
        }
        return counts;
    }

    /** 그 동안에 접수한 기본 질문 묶음 가운데 마지막으로 만들어진 때. 없으면 null. */
    LocalDateTime lastSucceededCreatedBetween(LocalDateTime from, LocalDateTime to) {
        LocalDateTime last = null;
        for (NewGradQuestionSet s : setRepository.findByCreatorKindAndCreatedAtGreaterThanEqualAndCreatedAtLessThanAndDeletedFalse(
                NewGradQuestionSet.CREATOR_DEFAULT, from, to)) {
            if (s.isDone() && s.getGeneratedAt() != null && (last == null || s.getGeneratedAt().isAfter(last))) {
                last = s.getGeneratedAt();
            }
        }
        return last;
    }

    /**
     * 면접위원이 다시 만든 묶음을 내려놓는다(처음 질문으로). 지우지 않고 지난 줄(is_current = N)로 남긴다
     * (설계 new-grad-generation-db.md 2절 6번. 2026-12-07): 누가 언제 무엇으로 다시 만들었는지가 남는다.
     * 지금 쓰는 내 줄이 없어지므로 화면은 기본 질문을 보인다. 질문 줄은 그대로 두고, 그 질문의 물었음 표시는 부르는 쪽이 먼저 지운다.
     */
    void retireInterviewerSets(final String recruitmentId, final String applicantNo, final String agentId, final String employeeNo) {
        tx.execute(status -> {
            LocalDateTime now = Times.now();
            for (NewGradQuestionSet s : setRepository.findByRecruitmentIdAndApplicantNumberInAndDeletedFalse(recruitmentId,
                    Collections.singletonList(applicantNo))) {
                if (!s.isDefaultSet() && s.isCurrent() && s.getAgentId().equals(agentId) && employeeNo.equals(s.getInterviewerEmployeeNumber())) {
                    s.setCurrent(Boolean.FALSE);
                    s.touch(employeeNo, now);
                    setRepository.save(s);
                }
            }
            return null;
        });
    }

    private static String message(RuntimeException e) {
        String m = e.getMessage();
        return m == null || m.trim().isEmpty() ? "질문과 사전 리포트를 만들지 못했습니다." : m;
    }

    private static boolean same(Object a, Object b) {
        return a == null ? b == null : a.equals(b);
    }

    private static String cut(String s, int max) {
        return s == null || s.length() <= max ? s : s.substring(0, max);
    }

    /** 리포트의 요약(headline 등)과 Agent 가 뺐다고 알려 준 항목. 화면에 보일 때 쓴다. */
    static JsonNode summaryOf(NewGradPreInterviewReport report) {
        return report == null ? null : report.getContent();
    }
}
