package com.interview.experienced;

import static com.interview.experienced.ExpStore.s;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.agentconfig.AgentConfigDtos;
import com.interview.agentconfig.AgentConfigService;
import com.interview.agentconfig.AuditedRow;
import com.interview.briefing.Briefing;
import com.interview.briefing.BriefingService;
import com.interview.candidate.Candidate;
import com.interview.interview.Interview;
import com.interview.interview.InterviewService;
import com.interview.question.Question;
import com.interview.question.QuestionService;
import com.interview.question.QuestionSource;
import com.interview.recruitment.Recruitment;
import com.interview.recruitment.Track;

/**
 * 앞 판의 경력 질문(지원자 × 면접 종류마다 둔 면접 IV_INTERVIEW 의 브리핑 · 질문과 기록 IV_EX_QSET)을 새 표로 옮긴다
 * (서버가 뜰 때 한 번. {@link ExperiencedImportInitializer}). 새 표(사전 리포트 · 질문 묶음)가 모두 비어 있을 때만 옮긴다.
 * - 옮기는 것: 다 만들어진 사전 리포트(지원자마다 하나)와 질문 묶음 · 질문 · 예상 꼬리 질문. 만드는 중이었거나 실패한 것은 옮기지 않는다("만들기 전"이 된다).
 * - 옮긴 줄의 등록아이디는 SYSTEM 이다(앞 판은 사번이 아니라 이름을 남겼다). 다시 만든 적이 있는 묶음은 만든 까닭을 MANUAL 로 적는다.
 * - 옮긴 사전 리포트의 첨부파일 줄은 옮길 때의 첨부파일로 적는다(앞 판은 무엇을 썼는지 남기지 않았다).
 * - 앞 판의 면접 · 브리핑 · 질문(IV_INTERVIEW · IV_BRIEFING · IV_QUESTION)과 기록(IV_EX_QSET)은 그대로 둔다(면접 방이 아직 쓴다).
 *   면접위원이 다시 만든 질문(IV_MY_QSET)은 옮기지 않는다(면접위원 화면이 새 묶음이 없을 때 그대로 읽는다).
 */
@Component
class ExpLegacyQuestionMigration {

    private final ExpCandidates candidates;
    private final InterviewService interviewService;
    private final BriefingService briefingService;
    private final QuestionService questionService;
    private final AgentConfigService agentConfigService;
    private final ExpStore store;
    private final ExpGeneration generation;
    private final ExpLegacyQuestionSetRepository legacyRepository;
    private final ExpPreInterviewReportRepository reportRepository;
    private final ExpQuestionSetRepository setRepository;
    private final ExpQuestionRepository questionRepository;
    private final TransactionTemplate tx;

    ExpLegacyQuestionMigration(ExpCandidates candidates, InterviewService interviewService, BriefingService briefingService,
            QuestionService questionService, AgentConfigService agentConfigService, ExpStore store, ExpGeneration generation,
            ExpLegacyQuestionSetRepository legacyRepository, ExpPreInterviewReportRepository reportRepository,
            ExpQuestionSetRepository setRepository, ExpQuestionRepository questionRepository, PlatformTransactionManager transactionManager) {
        this.candidates = candidates;
        this.interviewService = interviewService;
        this.briefingService = briefingService;
        this.questionService = questionService;
        this.agentConfigService = agentConfigService;
        this.store = store;
        this.generation = generation;
        this.legacyRepository = legacyRepository;
        this.reportRepository = reportRepository;
        this.setRepository = setRepository;
        this.questionRepository = questionRepository;
        this.tx = new TransactionTemplate(transactionManager);
    }

    /** 옮긴 수: { 사전 리포트, 질문 묶음 }. 옮길 것이 없으면 { 0, 0 }. */
    int[] move() {
        return tx.execute(status -> moveAll());
    }

    private int[] moveAll() {
        int[] moved = new int[2];
        if (reportRepository.count() > 0 || setRepository.count() > 0) {
            return moved;
        }
        Recruitment recruitment = candidates.recruitment(false);
        if (recruitment == null) {
            return moved;
        }
        Map<Long, List<Interview>> interviewsOf = new HashMap<Long, List<Interview>>();
        List<Long> interviewIds = new ArrayList<Long>();
        for (Interview i : interviewService.listOfRecruitment(recruitment.getId())) {
            List<Interview> list = interviewsOf.get(i.getCandidateId());
            if (list == null) {
                list = new ArrayList<Interview>();
                interviewsOf.put(i.getCandidateId(), list);
            }
            list.add(i);
            interviewIds.add(i.getId());
        }
        if (interviewIds.isEmpty()) {
            return moved;
        }
        Map<Long, Briefing> briefings = new HashMap<Long, Briefing>();
        for (Briefing b : briefingService.findByInterviewIds(interviewIds)) {
            briefings.put(b.getInterviewId(), b);
        }
        Map<Long, ExpLegacyQuestionSet> records = new HashMap<Long, ExpLegacyQuestionSet>();
        for (ExpLegacyQuestionSet r : legacyRepository.findAll()) {
            records.put(r.getInterviewId(), r);
        }
        List<AgentConfigDtos.AgentDto> agents = new ArrayList<AgentConfigDtos.AgentDto>();
        for (AgentConfigDtos.AgentDto a : agentConfigService.list()) {
            if (a.getTrack() == Track.EXPERIENCED) {
                agents.add(a);
            }
        }
        Map<String, Candidate> byId = candidates.byApplicantId();
        ExpStore.Snapshot data = store.snapshot();
        for (ObjectNode row : data.rows(ExpKinds.APPLICANT)) {
            String id = s(row, "applicant_id");
            Candidate c = byId.get(id);
            List<Interview> interviews = c == null ? null : interviewsOf.get(c.getId());
            if (interviews == null) {
                continue;
            }
            // 사전 리포트: 그 지원자의 면접들 가운데 요약이 있는 첫 브리핑
            ExpPreInterviewReport report = null;
            for (Interview i : interviews) {
                Briefing b = briefings.get(i.getId());
                if (b != null && b.getSummary() != null && b.getSummary().isObject() && b.getGeneratedAt() != null) {
                    report = reportOf(id, b);
                    moved[0]++;
                    break;
                }
            }
            String typeCode = s(row, "applicant_type");
            for (Interview i : interviews) {
                Briefing b = briefings.get(i.getId());
                AgentConfigDtos.AgentDto agent = null;
                for (AgentConfigDtos.AgentDto a : agents) {
                    if (typeCode.equals(a.getApplicantType()) && i.getType() != null && i.getType().name().equals(a.getInterviewType())) {
                        agent = a;
                    }
                }
                if (b == null || b.getGeneratedAt() == null || agent == null) {
                    continue;
                }
                if (moveSet(id, agent, i, b, records.get(i.getId()), report)) {
                    moved[1]++;
                }
            }
        }
        return moved;
    }

    private ExpPreInterviewReport reportOf(String applicantId, Briefing b) {
        ObjectNode content = ((ObjectNode) b.getSummary()).deepCopy();
        ArrayNode excluded = content.putArray("excluded");
        if (b.getExcluded() != null) {
            for (String x : b.getExcluded()) {
                excluded.add(x);
            }
        }
        ExpPreInterviewReport report = new ExpPreInterviewReport();
        report.setApplicantNumber(applicantId);
        report.setGenerationStatus(ExpPreInterviewReport.SUCCEEDED);
        report.setLastAttemptedAt(b.getGeneratedAt());
        report.setContent(content);
        report.setAiModelName(cut(b.getModel(), 100));
        report.setCreationCause(ExpQuestionSet.CAUSE_FIRST);
        report.setCurrent(Boolean.TRUE);
        report.setGeneratedAt(b.getGeneratedAt());
        report.stamp(AuditedRow.SYSTEM, b.getGeneratedAt());
        report = reportRepository.save(report);
        generation.recordFiles(report, b.getGeneratedAt());
        return report;
    }

    /** 그 면접의 질문을 묶음 하나로 옮긴다. 질문이 하나도 없으면 옮기지 않는다(false). */
    private boolean moveSet(String applicantId, AgentConfigDtos.AgentDto agent, Interview interview, Briefing b, ExpLegacyQuestionSet record,
            ExpPreInterviewReport report) {
        List<Question> mains = new ArrayList<Question>();
        Map<Long, List<Question>> followUps = new HashMap<Long, List<Question>>();
        boolean anyFallback = false;
        for (Question q : questionService.list(interview.getId())) {
            if (QuestionService.isPredictedFollowUp(q) && q.getParentQuestionId() != null) {
                List<Question> list = followUps.get(q.getParentQuestionId());
                if (list == null) {
                    list = new ArrayList<Question>();
                    followUps.put(q.getParentQuestionId(), list);
                }
                list.add(q);
                continue;
            }
            boolean generated = q.getSource() == QuestionSource.JD || q.getSource() == QuestionSource.RESUME || q.getSource() == QuestionSource.BANK;
            if (generated && !q.isHidden()) {
                mains.add(q);
                anyFallback = anyFallback || q.isFallback();
            }
        }
        if (mains.isEmpty()) {
            return false;
        }
        LocalDateTime at = b.getGeneratedAt();
        int target = Math.max(1, Math.min(10, record != null && record.getTarget() > 0 ? record.getTarget() : agent.getMaxQuestions()));
        ExpQuestionSet set = new ExpQuestionSet();
        set.setApplicantNumber(applicantId);
        set.setAgentId(agent.getId());
        set.setPersonaId(b.getPersonaId());
        set.setPreInterviewReportId(report == null ? null : report.getId());
        set.setTargetQuestionCount(Integer.valueOf(target));
        if (anyFallback) {
            set.setGenerationResult(ExpQuestionSet.FALLBACK);
            set.setFailureReason("AI가 만들지 못한 질문에 대체 질문을 넣었습니다.");
        } else if (mains.size() < target) {
            set.setGenerationResult(ExpQuestionSet.SHORT);
            set.setFailureReason("AI가 질문 " + target + "개 가운데 " + mains.size() + "개만 만들었습니다.");
        } else {
            set.setGenerationResult(ExpQuestionSet.OK);
        }
        set.setLastAttemptedAt(at);
        set.setAiModelName(cut(b.getModel(), 100));
        set.setCreationCause(record != null && record.getRound() > 0 ? ExpQuestionSet.CAUSE_MANUAL : ExpQuestionSet.CAUSE_FIRST);
        set.setCurrent(Boolean.TRUE);
        set.setGeneratedAt(at);
        set.stamp(AuditedRow.SYSTEM, at);
        set = setRepository.save(set);
        List<AgentConfigDtos.QuestionTypeBrief> types = agent.getQuestionTypes();
        int order = 0;
        for (Question q : mains) {
            if (order >= 999) {
                break;
            }
            order++;
            ExpQuestion main = new ExpQuestion();
            main.setQuestionSetId(set.getId());
            main.setSequenceNumber(Integer.valueOf(order));
            main.setQuestionText(cut(q.getText(), 1000));
            String typeName = q.getCategory() == null ? "" : q.getCategory().trim();
            main.setQuestionTypeName(typeName.isEmpty() ? null : cut(typeName, 100));
            for (int i = 0; types != null && i < types.size(); i++) {
                if (types.get(i).getName().equals(typeName)) {
                    main.setQuestionTypeId(types.get(i).getId());
                    main.setQuestionTypePriority(Integer.valueOf(i + 1));
                    break;
                }
            }
            main.setFallback(Boolean.valueOf(q.isFallback()));
            main.stamp(AuditedRow.SYSTEM, at);
            main = questionRepository.save(main);
            int childOrder = 0;
            List<Question> children = followUps.get(q.getId());
            for (Question f : children == null ? new ArrayList<Question>() : children) {
                if (f.getText() == null || f.getText().trim().isEmpty()) {
                    continue;
                }
                childOrder++;
                ExpQuestion child = new ExpQuestion();
                child.setQuestionSetId(set.getId());
                child.setParentQuestionId(main.getId());
                child.setSequenceNumber(Integer.valueOf(childOrder));
                child.setQuestionText(cut(f.getText().trim(), 1000));
                child.stamp(AuditedRow.SYSTEM, at);
                questionRepository.save(child);
            }
        }
        return true;
    }

    private static String cut(String s, int max) {
        return s == null || s.length() <= max ? s : s.substring(0, max);
    }
}
