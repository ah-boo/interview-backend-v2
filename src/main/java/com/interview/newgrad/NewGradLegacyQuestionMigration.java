package com.interview.newgrad;

import static com.interview.newgrad.NewGradStore.s;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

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

import lombok.RequiredArgsConstructor;

/**
 * 앞 판의 신입 질문(지원자 × 면접 종류마다 둔 면접 IV_INTERVIEW 의 브리핑 · 질문과 기록 IV_NG_QSET)을 기본 채용 시즌의 새 표로 옮긴다
 * (서버가 뜰 때 한 번. {@link NewGradSeasonInitializer}). 옮기는 동안만 쓴다.
 * - 옮기는 것: 다 만들어진 사전 리포트(지원자마다 하나)와 질문 묶음 · 질문 · 예상 꼬리 질문. 만드는 중이었거나 실패한 것은 옮기지 않는다("만들기 전"으로 보인다).
 * - 옮긴 줄의 등록아이디는 SYSTEM 이다(앞 판은 사번이 아니라 이름을 남겼다). 다시 만든 적이 있는 묶음은 만든 까닭을 MANUAL 로 적는다(횟수는 1로 보인다).
 * - 기본 시즌에 이미 질문 묶음이 있으면 옮기지 않는다. 어느 쪽이든 IV_NG_QSET 의 줄은 지운다(다시 옮기지 않게).
 * - 앞 판의 면접자 · 면접 · 브리핑 · 질문(IV_CANDIDATE · IV_INTERVIEW · IV_BRIEFING · IV_QUESTION)과 면접위원이 다시 만든 질문(IV_MY_QSET)은 그대로 둔다.
 */
@Component
@RequiredArgsConstructor
class NewGradLegacyQuestionMigration {

    private static final Logger log = LoggerFactory.getLogger(NewGradLegacyQuestionMigration.class);

    private final NewGradLegacyQuestionSetRepository legacyRepository;
    private final NewGradCandidates candidates;
    private final InterviewService interviewService;
    private final BriefingService briefingService;
    private final QuestionService questionService;
    private final AgentConfigService agentConfigService;
    private final NewGradStore store;
    private final NewGradSeasons seasons;
    private final NewGradPreInterviewReportRepository reportRepository;
    private final NewGradQuestionSetRepository setRepository;
    private final NewGradQuestionRepository questionRepository;

    /** 부르는 쪽의 트랜잭션 안에서. */
    void move(String recruitmentId) {
        List<NewGradLegacyQuestionSet> legacy = legacyRepository.findAll();
        if (legacy.isEmpty()) {
            return;
        }
        int movedSets = 0;
        int movedReports = 0;
        Recruitment old = candidates.recruitment(false);
        boolean fresh = setRepository.findByRecruitmentIdAndCreatorKindAndDeletedFalse(recruitmentId, NewGradQuestionSet.CREATOR_DEFAULT).isEmpty()
                && reportRepository.findByRecruitmentIdAndDeletedFalse(recruitmentId).isEmpty();
        if (old != null && fresh) {
            Map<Long, NewGradLegacyQuestionSet> records = new HashMap<Long, NewGradLegacyQuestionSet>();
            for (NewGradLegacyQuestionSet r : legacy) {
                records.put(r.getInterviewId(), r);
            }
            Map<Long, List<Interview>> interviewsOf = new HashMap<Long, List<Interview>>();
            List<Long> interviewIds = new ArrayList<Long>();
            for (Interview i : interviewService.listOfRecruitment(old.getId())) {
                List<Interview> list = interviewsOf.get(i.getCandidateId());
                if (list == null) {
                    list = new ArrayList<Interview>();
                    interviewsOf.put(i.getCandidateId(), list);
                }
                list.add(i);
                interviewIds.add(i.getId());
            }
            Map<Long, Briefing> briefings = new HashMap<Long, Briefing>();
            for (Briefing b : briefingService.findByInterviewIds(interviewIds)) {
                briefings.put(b.getInterviewId(), b);
            }
            List<AgentConfigDtos.AgentDto> agents = new ArrayList<AgentConfigDtos.AgentDto>();
            for (AgentConfigDtos.AgentDto a : agentConfigService.list()) {
                if (a.getTrack() == Track.NEW_GRAD) {
                    agents.add(a);
                }
            }
            Map<String, Candidate> byNo = candidates.byApplicantNo();
            NewGradStore.Snapshot data = store.snapshot(seasons.require(recruitmentId));
            for (ObjectNode row : data.rows(NewGradKinds.APPLICANT)) {
                String no = s(row, "applicant_no");
                Candidate c = byNo.get(no);
                List<Interview> interviews = c == null ? null : interviewsOf.get(c.getId());
                if (interviews == null) {
                    continue;
                }
                // 사전 리포트: 그 지원자의 면접들 가운데 요약이 있는 첫 브리핑
                NewGradPreInterviewReport report = null;
                for (Interview i : interviews) {
                    Briefing b = briefings.get(i.getId());
                    if (b != null && b.getSummary() != null && b.getSummary().isObject() && b.getGeneratedAt() != null) {
                        report = reportOf(recruitmentId, no, b);
                        movedReports++;
                        break;
                    }
                }
                String typeCode = NewGradCandidates.typeCode(row);
                for (Interview i : interviews) {
                    Briefing b = briefings.get(i.getId());
                    NewGradLegacyQuestionSet record = records.get(i.getId());
                    AgentConfigDtos.AgentDto agent = null;
                    for (AgentConfigDtos.AgentDto a : agents) {
                        if (typeCode.equals(a.getApplicantType()) && i.getType() != null && i.getType().name().equals(a.getInterviewType())) {
                            agent = a;
                        }
                    }
                    if (b == null || b.getGeneratedAt() == null || agent == null) {
                        continue;
                    }
                    if (moveSet(recruitmentId, no, agent, i, b, record, report)) {
                        movedSets++;
                    }
                }
            }
        }
        legacyRepository.deleteAllInBatch();
        log.info("앞 판의 신입 질문을 기본 채용 시즌의 새 표로 옮겼습니다: 사전 리포트 {}건, 질문 묶음 {}건(앞 판의 기록 {}줄을 지웠습니다)", movedReports, movedSets,
                legacy.size());
    }

    private NewGradPreInterviewReport reportOf(String recruitmentId, String applicantNo, Briefing b) {
        ObjectNode content = ((ObjectNode) b.getSummary()).deepCopy();
        ArrayNode excluded = content.putArray("excluded");
        if (b.getExcluded() != null) {
            for (String x : b.getExcluded()) {
                excluded.add(x);
            }
        }
        NewGradPreInterviewReport report = new NewGradPreInterviewReport();
        report.setRecruitmentId(recruitmentId);
        report.setApplicantNumber(applicantNo);
        report.setGenerationStatus(NewGradPreInterviewReport.SUCCEEDED);
        report.setLastAttemptedAt(b.getGeneratedAt());
        report.setContent(content);
        report.setAiModelName(cut(b.getModel(), 100));
        report.setCreationCause(NewGradQuestionSet.CAUSE_FIRST);
        report.setCurrent(Boolean.TRUE);
        report.setGeneratedAt(b.getGeneratedAt());
        report.stamp(AuditedRow.SYSTEM, b.getGeneratedAt());
        return reportRepository.save(report);
    }

    /** 그 면접의 질문을 묶음 하나로 옮긴다. 질문이 하나도 없으면 옮기지 않는다(false). */
    private boolean moveSet(String recruitmentId, String applicantNo, AgentConfigDtos.AgentDto agent, Interview interview, Briefing b,
            NewGradLegacyQuestionSet record, NewGradPreInterviewReport report) {
        List<Question> all = questionService.list(interview.getId());
        List<Question> mains = new ArrayList<Question>();
        Map<Long, List<Question>> followUps = new HashMap<Long, List<Question>>();
        boolean anyFallback = false;
        for (Question q : all) {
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
        int target = record != null && record.getTarget() > 0 ? record.getTarget() : Math.max(1, agent.getMaxQuestions());
        NewGradQuestionSet set = new NewGradQuestionSet();
        set.setRecruitmentId(recruitmentId);
        set.setAgentId(agent.getId());
        set.setApplicantNumber(applicantNo);
        set.setPersonaId(b.getPersonaId());
        set.setPreInterviewReportId(report == null ? null : report.getId());
        set.setTargetQuestionCount(Integer.valueOf(Math.max(1, Math.min(10, target))));
        if (anyFallback) {
            set.setGenerationResult(NewGradQuestionSet.FALLBACK);
            set.setFailureReason("AI가 만들지 못한 질문에 대체 질문을 넣었습니다.");
        } else if (mains.size() < target) {
            set.setGenerationResult(NewGradQuestionSet.SHORT);
            set.setFailureReason("AI가 질문 " + target + "개 가운데 " + mains.size() + "개만 만들었습니다.");
        } else {
            set.setGenerationResult(NewGradQuestionSet.OK);
        }
        set.setLastAttemptedAt(at);
        set.setAiModelName(cut(b.getModel(), 100));
        set.setCreationCause(record != null && record.getRound() > 0 ? NewGradQuestionSet.CAUSE_MANUAL : NewGradQuestionSet.CAUSE_FIRST);
        set.setCurrent(Boolean.TRUE);
        set.setGeneratedAt(at);
        set.stamp(AuditedRow.SYSTEM, at);
        set = setRepository.save(set);
        List<AgentConfigDtos.QuestionTypeBrief> types = agent.getQuestionTypes();
        int order = 0;
        for (Question q : mains) {
            order++;
            NewGradQuestion main = new NewGradQuestion();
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
                NewGradQuestion child = new NewGradQuestion();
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
