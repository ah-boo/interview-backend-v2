package com.interview.newgrad;

import static com.interview.newgrad.NewGradStore.s;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Component;

import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.agentconfig.AgentConfigDtos;
import com.interview.agentconfig.AgentConfigService;
import com.interview.briefing.Briefing;
import com.interview.briefing.BriefingService;
import com.interview.candidate.Candidate;
import com.interview.common.Times;
import com.interview.common.json.Json;
import com.interview.interview.Interview;
import com.interview.interview.InterviewService;
import com.interview.interview.InterviewType;
import com.interview.job.AiJobService;
import com.interview.job.JobDto;
import com.interview.job.JobStatus;
import com.interview.job.JobType;
import com.interview.question.Question;
import com.interview.question.QuestionService;
import com.interview.question.QuestionSource;
import com.interview.recruitment.Recruitment;
import com.interview.recruitment.Track;

import lombok.RequiredArgsConstructor;

/**
 * 지원자 × 면접 종류의 질문 생성 결과를 기존 데이터에서 계산한다(저장하는 상태 값이 따로 없다).
 * - 면접 종류: 에이전트 관리에서 그 유형(신입 · 유형 코드)에 등록된 것 가운데 사용 여부가 Y이거나 켰다가 끈 것.
 * - 질문과 사전 리포트: 지원자(면접자) × 면접 종류마다 둔 면접(IV_INTERVIEW)의 브리핑과 질문.
 * - 상태: OK(정상) · SHORT(개수 부족) · FALLBACK(대체 질문이 섞임) · FAILED(실패) · NONE(만들기 전) · RUNNING(만드는 중).
 * - 잠금: 면접일이 오늘이거나 지났으면 그 지원자의 질문을 다시 만들 수 없다. 일정이 없는 지원자는 잠기지 않는다.
 * 지금 질문을 만들 수 있는 면접 종류는 코드가 기존 면접 유형(JOB, PERSONALITY)과 같은 것뿐이다. 그 밖의 코드는 FAILED 로 보인다.
 */
@Component
@RequiredArgsConstructor
class NewGradQuestions {

    private final AgentConfigService agentConfigService;
    private final NewGradCandidates candidates;
    private final InterviewService interviewService;
    private final BriefingService briefingService;
    private final QuestionService questionService;
    private final AiJobService jobService;
    private final NewGradQuestionSetRepository setRepository;

    /** 요청 하나 동안 한꺼번에 읽어 둔 것. */
    final class Ctx {
        final NewGradStore.Snapshot data;
        final Map<String, Candidate> candidateByNo;
        final Map<Long, List<Interview>> interviewsByCandidate = new HashMap<Long, List<Interview>>();
        final Map<Long, Briefing> briefings = new HashMap<Long, Briefing>();
        final Map<Long, long[]> counts;
        final Map<Long, NewGradQuestionSet> records = new HashMap<Long, NewGradQuestionSet>();
        private final Map<String, List<AgentConfigDtos.AgentDto>> kindsByType = new HashMap<String, List<AgentConfigDtos.AgentDto>>();
        private List<AgentConfigDtos.AgentDto> allKinds;
        final String today = Times.today().toString();
        /** 읽어 둔 지원자(접수번호). null 이면 전부. */
        private final Set<String> scope;

        /** applicantNos: 읽을 지원자. null 이면 채용 전체(목록 · 내려받기 · 한꺼번에 만들기), 있으면 그 지원자의 면접자 · 면접 · 브리핑 · 질문 수 · 기록만 읽는다. */
        Ctx(NewGradStore.Snapshot data, Collection<String> applicantNos) {
            this.data = data;
            this.scope = applicantNos == null ? null : new HashSet<String>(applicantNos);
            this.candidateByNo = scope == null ? candidates.byApplicantNo() : candidates.byApplicantNo(scope);
            List<Long> ids = new ArrayList<Long>();
            List<Interview> interviews = new ArrayList<Interview>();
            if (scope == null) {
                Recruitment r = candidates.recruitment(false);
                if (r != null) {
                    interviews = interviewService.listOfRecruitment(r.getId());
                }
            } else {
                List<Long> candidateIds = new ArrayList<Long>();
                for (Candidate c : candidateByNo.values()) {
                    candidateIds.add(c.getId());
                }
                interviews = interviewService.listOfCandidates(candidateIds);
            }
            for (Interview i : interviews) {
                List<Interview> list = interviewsByCandidate.get(i.getCandidateId());
                if (list == null) {
                    list = new ArrayList<Interview>();
                    interviewsByCandidate.put(i.getCandidateId(), list);
                }
                list.add(i);
                ids.add(i.getId());
            }
            for (Briefing b : briefingService.findByInterviewIds(ids)) {
                briefings.put(b.getInterviewId(), b);
            }
            this.counts = questionService.generatedCounts(ids);
            for (List<Long> chunk : com.interview.common.Chunks.of(ids)) {
                for (NewGradQuestionSet q : setRepository.findByInterviewIdIn(chunk)) {
                    records.put(q.getInterviewId(), q);
                }
            }
        }

        /** 신입의 면접 종류 전부(사용 여부가 Y이거나 켰다가 끈 것), 유형 · 순서대로. */
        List<AgentConfigDtos.AgentDto> allKinds() {
            if (allKinds == null) {
                allKinds = new ArrayList<AgentConfigDtos.AgentDto>();
                for (AgentConfigDtos.AgentDto a : agentConfigService.list()) {
                    if (a.getTrack() == Track.NEW_GRAD && (a.isEnabled() || a.isEverUsed())) {
                        allKinds.add(a);
                    }
                }
            }
            return allKinds;
        }

        /** 그 유형에서 질문을 만드는 면접 종류(순서대로). */
        List<AgentConfigDtos.AgentDto> kindsFor(String typeCode) {
            List<AgentConfigDtos.AgentDto> list = kindsByType.get(typeCode);
            if (list == null) {
                list = new ArrayList<AgentConfigDtos.AgentDto>();
                for (AgentConfigDtos.AgentDto a : allKinds()) {
                    if (typeCode.equals(a.getApplicantType())) {
                        list.add(a);
                    }
                }
                Collections.sort(list, new Comparator<AgentConfigDtos.AgentDto>() {
                    @Override
                    public int compare(AgentConfigDtos.AgentDto x, AgentConfigDtos.AgentDto y) {
                        return Integer.compare(x.getOrder(), y.getOrder());
                    }
                });
                kindsByType.put(typeCode, list);
            }
            return list;
        }

        Interview interview(Candidate c, InterviewType type) {
            if (c == null || type == null) {
                return null;
            }
            List<Interview> list = interviewsByCandidate.get(c.getId());
            if (list != null) {
                for (Interview i : list) {
                    if (i.getType() == type) {
                        return i;
                    }
                }
            }
            return null;
        }

        /** 지원자 한 명의 면접 종류마다의 결과. */
        List<QSet> setsOf(ObjectNode applicantRow) {
            String no = s(applicantRow, "applicant_no");
            List<QSet> sets = new ArrayList<QSet>();
            for (AgentConfigDtos.AgentDto a : kindsFor(NewGradCandidates.typeCode(applicantRow))) {
                sets.add(openIfEmptyToday(set(no, a)));
            }
            return sets;
        }

        /**
         * 면접일이 오늘인데 질문이 하나도 없으면(만들기 전이거나 만들다 실패했다) 잠그지 않는다(2026-11-30 사용자 결정).
         * 면접 전에 관리자가 "확인 필요"로 보고 바로 만들 수 있어야 한다. 질문이 하나라도 있으면 그대로 잠근다(면접에 쓸 질문을 바꾸지 않는다).
         */
        private QSet openIfEmptyToday(QSet set) {
            boolean none = "NONE".equals(set.status);
            boolean empty = none || ("FAILED".equals(set.status) && set.count == 0);
            if (!set.locked || !empty || set.type == null) {
                return set;
            }
            if (today.equals(set.interviewDate)) {
                set.locked = false;
                set.reason = (none ? "" : set.reason + " ") + "오늘이 면접일인데 질문이 없습니다. 지금 만들어 주세요.";
            } else if (none) {
                set.reason = "질문을 만들지 않은 채 면접일이 지났습니다.";
            }
            return set;
        }

        private QSet set(String applicantNo, AgentConfigDtos.AgentDto a) {
            QSet set = new QSet();
            set.applicantNo = applicantNo;
            set.agent = a;
            set.kindOff = !a.isEnabled();
            set.interviewDate = data.interviewDate(applicantNo);
            set.locked = set.interviewDate != null && set.interviewDate.compareTo(today) <= 0;
            set.target = a.getMaxQuestions();
            set.maxFollowUps = a.getMaxFollowUps();
            set.type = interviewType(a.getInterviewType());
            if (set.type == null) {
                set.status = "FAILED";
                set.reason = "맞는 면접 종류가 없습니다(면접 종류 코드 " + a.getInterviewType()
                        + "). 지금은 코드가 JOB · PERSONALITY 인 면접 종류만 질문을 만들 수 있습니다.";
                return set;
            }
            if (scope != null && !scope.contains(applicantNo)) {
                // 읽어 두지 않은 지원자를 "만들기 전"으로 잘못 보여 주지 않게 막는다
                throw new IllegalStateException("이 지원자는 읽어 두지 않았습니다: " + applicantNo);
            }
            set.interview = interview(candidateByNo.get(applicantNo), set.type);
            Briefing b = set.interview == null ? null : briefings.get(set.interview.getId());
            NewGradQuestionSet record = set.interview == null ? null : records.get(set.interview.getId());
            if (record != null) {
                set.target = record.getTarget();
                set.maxFollowUps = record.getMaxFollowUps();
                set.round = record.getRound();
                set.regeneratedBy = record.getRequestedBy() == null ? "" : record.getRequestedBy();
            }
            if (b == null) {
                set.status = "NONE";
                set.reason = "아직 이 지원자의 질문을 만들지 않았습니다. ‘다시 만들기’로 만들 수 있습니다.";
                return set;
            }
            if (b.getStatus() == JobStatus.PENDING || b.getStatus() == JobStatus.RUNNING) {
                set.status = "RUNNING";
                return set;
            }
            long[] c = counts.get(set.interview.getId());
            set.count = c == null ? 0 : (int) c[0];
            int fallbacks = c == null ? 0 : (int) c[1];
            set.generatedAt = NewGradViews.iso(b.getGeneratedAt());
            if (b.getStatus() == JobStatus.FAILED) {
                set.status = "FAILED";
                set.reason = "질문과 사전 리포트를 만들지 못했습니다.";
                return set;
            }
            if (set.count == 0) {
                set.status = "FAILED";
                set.reason = "AI가 질문을 하나도 만들지 못했습니다.";
            } else if (fallbacks > 0) {
                set.status = "FALLBACK";
                set.reason = "AI가 만들지 못한 질문 " + fallbacks + "개에 대체 질문을 넣었습니다.";
            } else if (set.count < set.target) {
                set.status = "SHORT";
                set.reason = "AI가 질문 " + set.target + "개 가운데 " + set.count + "개만 만들었습니다.";
            } else {
                set.status = "OK";
            }
            return set;
        }
    }

    /** 지원자 한 명 × 면접 종류 하나의 결과. */
    static final class QSet {
        String applicantNo;
        AgentConfigDtos.AgentDto agent;
        /** 기존 면접 유형. 면접 종류의 코드가 JOB · PERSONALITY 가 아니면 null(질문을 만들 수 없다). */
        InterviewType type;
        Interview interview;
        String status;
        String reason = "";
        int count;
        int target;
        int maxFollowUps;
        boolean locked;
        boolean kindOff;
        String interviewDate;
        String generatedAt;
        int round;
        String regeneratedBy = "";

        /** 확인이 필요한가: 정상이 아니고(개수 부족 · 대체 질문 · 실패 · 만들기 전) 잠기지 않았고 쓰는 면접 종류다. */
        boolean needsCheck() {
            return !locked && !kindOff && ("SHORT".equals(status) || "FALLBACK".equals(status) || "FAILED".equals(status)
                    || "NONE".equals(status));
        }

        /** 다시 만들 수 있는 면접 종류인가(코드가 기존 면접 유형과 맞고, 쓰는 면접 종류다). */
        boolean generatable() {
            return type != null && !kindOff;
        }

        /** 목록 한 줄에 붙이는 요약(질문 문장은 뺀다). */
        ObjectNode brief() {
            ObjectNode o = Json.object();
            o.put("interviewType", agent.getInterviewType());
            o.put("interviewTypeName", agent.getName());
            o.put("kindOff", kindOff);
            o.put("status", status);
            o.put("count", count);
            o.put("target", target);
            o.put("reason", reason);
            o.put("locked", locked);
            o.put("interviewDate", interviewDate);
            o.put("generatedAt", generatedAt);
            o.put("round", round);
            o.put("check", needsCheck());
            o.putArray("missingAttachments");
            o.putArray("changedAttachments");
            return o;
        }
    }

    /** 채용 전체를 읽는다(목록 · 내려받기 · 한꺼번에 만들기). */
    Ctx context(NewGradStore.Snapshot data) {
        return new Ctx(data, null);
    }

    /** 그 지원자들의 것만 읽는다(지원자 한 명의 팝업 · 다시 만들기). 다른 지원자의 setsOf 는 부를 수 없다. */
    Ctx context(NewGradStore.Snapshot data, Collection<String> applicantNos) {
        return new Ctx(data, applicantNos);
    }

    static InterviewType interviewType(String code) {
        for (InterviewType t : InterviewType.values()) {
            if (t.name().equals(code)) {
                return t;
            }
        }
        return null;
    }

    /** 지원자 한 명의 상태: RUNNING(만드는 중인 것이 있다) · CHECK(확인이 필요한 것이 있다) · OK */
    static String stateOf(List<QSet> sets) {
        boolean check = false;
        for (QSet s : sets) {
            if ("RUNNING".equals(s.status)) {
                return "RUNNING";
            }
            check = check || s.needsCheck();
        }
        return check ? "CHECK" : "OK";
    }

    static ObjectNode agentBrief(AgentConfigDtos.AgentDto a) {
        ObjectNode o = Json.object();
        o.put("id", a.getId());
        o.put("track", a.getTrack().name());
        o.put("applicantType", a.getApplicantType());
        o.put("interviewType", a.getInterviewType());
        o.put("name", a.getName());
        o.put("enabled", a.isEnabled());
        o.put("liveEnabled", a.isLiveEnabled());
        return o;
    }

    /** 팝업의 면접 종류 한 칸: 요약에 에이전트, 질문 문장, 예상 꼬리 질문을 더한다. */
    ObjectNode detail(QSet set) {
        ObjectNode o = Json.object();
        o.put("interviewType", set.agent.getInterviewType());
        o.put("interviewTypeName", set.agent.getName());
        o.set("agent", agentBrief(set.agent));
        o.put("target", set.target);
        o.put("maxFollowUps", set.maxFollowUps);
        o.put("locked", set.locked);
        o.put("interviewDate", set.interviewDate);
        o.put("round", set.round);
        o.put("regeneratedBy", set.regeneratedBy);
        o.put("generatedAt", set.generatedAt);
        String reason = set.reason;
        if ("FAILED".equals(set.status) && set.interview != null) {
            // 실패한 작업이 남긴 까닭이 있으면 덧붙인다
            List<JobDto> jobs = jobService.listByInterview(set.interview.getId());
            for (JobDto j : jobs) {
                if (j.getType() == JobType.BRIEFING) {
                    if (j.getStatus() == JobStatus.FAILED && j.getErrorMessage() != null && !j.getErrorMessage().isEmpty()) {
                        reason = reason + " (" + j.getErrorMessage() + ")";
                    }
                    break;
                }
            }
        }
        o.put("reason", reason);
        o.set("questions", set.interview == null || "RUNNING".equals(set.status) ? Json.array() : questions(set.interview.getId()));
        o.put("status", set.status);
        if (set.kindOff) {
            o.put("kindOff", true);
        }
        // 그 에이전트의 기본 페르소나: 기존 파이프라인은 면접에 적용되는 페르소나 규칙(persona 패키지)을 쓴다. 여기서는 주지 않는다
        o.putNull("defaultPersona");
        o.putArray("missingAttachments");
        o.putArray("changedAttachments");
        o.put("check", set.needsCheck());
        return o;
    }

    /**
     * 그 면접의 준비된 질문(브리핑이 만든 것)과 질문마다의 예상 꼬리 질문.
     * typeName 은 질문의 분류, priority 는 순서다. 참고한 지원자 정보(basis)는 기존 질문에 그 값이 없어 비운다.
     */
    ArrayNode questions(Long interviewId) {
        List<Question> all = questionService.list(interviewId);
        Map<Long, List<String>> followUps = new LinkedHashMap<Long, List<String>>();
        for (Question q : all) {
            if (QuestionService.isPredictedFollowUp(q) && q.getParentQuestionId() != null) {
                List<String> list = followUps.get(q.getParentQuestionId());
                if (list == null) {
                    list = new ArrayList<String>();
                    followUps.put(q.getParentQuestionId(), list);
                }
                list.add(q.getText());
            }
        }
        ArrayNode out = Json.array();
        int order = 0;
        for (Question q : all) {
            boolean generated = q.getSource() == QuestionSource.JD || q.getSource() == QuestionSource.RESUME
                    || q.getSource() == QuestionSource.BANK;
            if (!generated || q.isHidden()) {
                continue;
            }
            order++;
            ObjectNode item = out.addObject();
            item.put("id", q.getId());
            item.put("order", order);
            item.put("text", q.getText());
            ArrayNode fs = item.putArray("followUps");
            List<String> list = followUps.get(q.getId());
            if (list != null) {
                for (String f : list) {
                    fs.add(f);
                }
            }
            item.put("typeName", q.getCategory() == null ? "" : q.getCategory());
            item.put("priority", order);
            item.putArray("basis");
            item.put("fallback", q.isFallback());
        }
        return out;
    }

    /**
     * 질문과 사전 리포트 만들기를 접수한다(요청 스레드에서 Agent 를 부르지 않는다. 기존 BRIEFING 작업으로 돈다).
     * 면접이 없으면 만든다. 접수할 때의 에이전트 설정을 적어 두고, 만드는 쪽({@link NewGradBriefingLimits})이 그 값을 쓴다.
     * manual: 화면의 "다시 만들기"인가(횟수를 올리고 누른 사람을 적는다).
     */
    void submit(Ctx ctx, QSet set, Candidate candidate, String by, boolean manual) {
        Interview interview = set.interview;
        if (interview == null) {
            interview = interviewService.createBare(candidate, set.type);
            set.interview = interview;
            List<Interview> list = ctx.interviewsByCandidate.get(candidate.getId());
            if (list == null) {
                list = new ArrayList<Interview>();
                ctx.interviewsByCandidate.put(candidate.getId(), list);
            }
            list.add(interview);
        }
        NewGradQuestionSet record = ctx.records.get(interview.getId());
        if (record == null) {
            record = new NewGradQuestionSet();
            record.setInterviewId(interview.getId());
        }
        if (manual) {
            record.setRound(record.getRound() + 1);
            record.setRequestedBy(by);
        }
        record.setTarget(set.agent.getMaxQuestions());
        record.setMaxFollowUps(set.agent.getMaxFollowUps());
        record.setRequestedAt(Times.now());
        ctx.records.put(interview.getId(), setRepository.save(record));
        briefingService.requestGenerate(interview.getId());
    }
}
