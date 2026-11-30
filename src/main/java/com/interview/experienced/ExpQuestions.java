package com.interview.experienced;

import static com.interview.experienced.ExpStore.s;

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
import com.interview.common.Chunks;
import com.interview.common.Times;
import com.interview.common.json.Json;
import com.interview.interview.Interview;
import com.interview.interview.InterviewService;
import com.interview.interview.InterviewStatus;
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
 * 경력 지원자 × 면접 종류의 질문 생성 결과를 기존 데이터에서 계산한다(신입의 NewGradQuestions 와 같은 방식).
 * - 면접 종류: 에이전트 관리에서 그 유형(경력 · 경력유형 코드)에 등록된 것 가운데 사용 여부가 Y이거나 켰다가 끈 것.
 * - 질문과 사전 리포트: 지원자(면접자) × 면접 종류마다의 면접(IV_INTERVIEW)의 브리핑과 질문. 일정이 있는 면접은 가져올 때 만들어지고, 없는 것은 처음 만들 때 생긴다.
 * - 상태: OK · SHORT(개수 부족) · FALLBACK(대체 질문이 섞임) · FAILED · NONE(만들기 전) · RUNNING.
 * - 잠금: 그 면접 종류의 면접일이 오늘이거나 지났거나, 면접을 시작했거나, 지원자의 마지막 면접일이 지났으면 다시 만들 수 없다.
 * 지금 질문을 만들 수 있는 면접 종류는 코드가 기존 면접 유형(JOB, PERSONALITY)과 같은 것뿐이다.
 */
@Component
@RequiredArgsConstructor
class ExpQuestions {

    private final AgentConfigService agentConfigService;
    private final ExpCandidates candidates;
    private final InterviewService interviewService;
    private final BriefingService briefingService;
    private final QuestionService questionService;
    private final AiJobService jobService;
    private final ExpQuestionSetRepository setRepository;

    /** 요청 하나 동안 한꺼번에 읽어 둔 것. */
    final class Ctx {
        final ExpStore.Snapshot data;
        final Map<String, Candidate> candidateById;
        final Map<Long, List<Interview>> interviewsByCandidate = new HashMap<Long, List<Interview>>();
        final Map<Long, Interview> interviewById = new HashMap<Long, Interview>();
        final Map<Long, Briefing> briefings = new HashMap<Long, Briefing>();
        final Map<Long, long[]> counts;
        final Map<Long, ExpQuestionSet> records = new HashMap<Long, ExpQuestionSet>();
        private final Map<String, List<AgentConfigDtos.AgentDto>> kindsByType = new HashMap<String, List<AgentConfigDtos.AgentDto>>();
        private List<AgentConfigDtos.AgentDto> experienced;
        final String today = Times.today().toString();
        /** 읽어 둔 지원자(지원자 ID). null 이면 전부. */
        private final Set<String> scope;

        /**
         * applicantIds: 읽을 지원자. null 이면 채용 전체(목록 · 일정 · 가져오기 · 한꺼번에 만들기),
         * 있으면 그 지원자의 면접자 · 면접 · 브리핑 · 질문 수 · 기록만 읽는다.
         * interviewIds: 그 지원자의 면접이 아니어도 함께 읽을 면접(면접 하나를 볼 때 그 면접. 채용 전체를 읽을 때처럼 이 채용의 면접만 넣는다).
         */
        Ctx(ExpStore.Snapshot data, Collection<String> applicantIds, Collection<Long> interviewIds) {
            this.data = data;
            this.scope = applicantIds == null ? null : new HashSet<String>(applicantIds);
            this.candidateById = scope == null ? candidates.byApplicantId() : candidates.byApplicantId(scope);
            List<Long> ids = new ArrayList<Long>();
            Recruitment r = candidates.recruitment(false);
            if (scope == null) {
                if (r != null) {
                    for (Interview i : interviewService.listOfRecruitment(r.getId())) {
                        addInterview(i);
                        ids.add(i.getId());
                    }
                }
            } else {
                List<Long> candidateIds = new ArrayList<Long>();
                for (Candidate c : candidateById.values()) {
                    candidateIds.add(c.getId());
                }
                for (Interview i : interviewService.listOfCandidates(candidateIds)) {
                    addInterview(i);
                    ids.add(i.getId());
                }
                List<Long> more = new ArrayList<Long>();
                for (Long id : interviewIds) {
                    if (!interviewById.containsKey(id)) {
                        more.add(id);
                    }
                }
                for (Interview i : interviewService.findByIds(more)) {
                    if (r != null && r.getId().equals(i.getRecruitmentId())) {
                        addInterview(i);
                        ids.add(i.getId());
                    }
                }
            }
            for (Briefing b : briefingService.findByInterviewIds(ids)) {
                briefings.put(b.getInterviewId(), b);
            }
            this.counts = questionService.generatedCounts(ids);
            for (List<Long> chunk : Chunks.of(ids)) {
                for (ExpQuestionSet q : setRepository.findByInterviewIdIn(chunk)) {
                    records.put(q.getInterviewId(), q);
                }
            }
        }

        /** 채용 전체를 읽은 것인가. 일정 전체의 줄을 만들 때는 전체를 읽은 것이어야 한다. */
        boolean all() {
            return scope == null;
        }

        void addInterview(Interview i) {
            List<Interview> list = interviewsByCandidate.get(i.getCandidateId());
            if (list == null) {
                list = new ArrayList<Interview>();
                interviewsByCandidate.put(i.getCandidateId(), list);
            }
            list.add(i);
            interviewById.put(i.getId(), i);
        }

        /** 경력의 면접 종류 전부(쓰지 않는 것 포함). */
        List<AgentConfigDtos.AgentDto> experienced() {
            if (experienced == null) {
                experienced = new ArrayList<AgentConfigDtos.AgentDto>();
                for (AgentConfigDtos.AgentDto a : agentConfigService.list()) {
                    if (a.getTrack() == Track.EXPERIENCED) {
                        experienced.add(a);
                    }
                }
            }
            return experienced;
        }

        /** 그 유형 · 그 면접 종류 코드의 에이전트(쓰지 않는 것 포함). 없으면 null. */
        AgentConfigDtos.AgentDto agentOf(String typeCode, String interviewType) {
            for (AgentConfigDtos.AgentDto a : experienced()) {
                if (typeCode.equals(a.getApplicantType()) && interviewType.equals(a.getInterviewType())) {
                    return a;
                }
            }
            return null;
        }

        /** 그 유형에서 질문을 만드는 면접 종류(사용 여부가 Y이거나 켰다가 끈 것, 순서대로). */
        List<AgentConfigDtos.AgentDto> kindsFor(String typeCode) {
            List<AgentConfigDtos.AgentDto> list = kindsByType.get(typeCode);
            if (list == null) {
                list = new ArrayList<AgentConfigDtos.AgentDto>();
                for (AgentConfigDtos.AgentDto a : experienced()) {
                    if (typeCode.equals(a.getApplicantType()) && (a.isEnabled() || a.isEverUsed())) {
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
                    if (i.getType() == type && i.getStatus() != InterviewStatus.CANCELED) {
                        return i;
                    }
                }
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
            String id = s(applicantRow, "applicant_id");
            List<QSet> sets = new ArrayList<QSet>();
            for (AgentConfigDtos.AgentDto a : kindsFor(s(applicantRow, "career_type"))) {
                sets.add(openIfEmptyToday(set(id, a)));
            }
            return sets;
        }

        /**
         * 면접일이 오늘인데 질문이 하나도 없으면(만들기 전이거나 만들다 실패했다) 잠그지 않는다(2026-11-30 사용자 결정. 신입과 같은 규칙).
         * 면접을 이미 시작했거나 지원자의 마지막 면접일이 지났으면 그대로 잠근다. 질문이 하나라도 있으면 그대로 잠근다.
         */
        private QSet openIfEmptyToday(QSet set) {
            boolean none = "NONE".equals(set.status);
            boolean empty = none || ("FAILED".equals(set.status) && set.count == 0);
            if (!set.locked || !empty || set.type == null) {
                return set;
            }
            if (set.lockedByDateOnly && today.equals(set.interviewDate)) {
                set.locked = false;
                set.reason = (none ? "" : set.reason + " ") + "오늘이 면접일인데 질문이 없습니다. 지금 만들어 주세요.";
            } else if (none) {
                set.reason = "질문을 만들지 않은 채 면접일이 지났거나 면접을 시작했습니다.";
            }
            return set;
        }

        private QSet set(String applicantId, AgentConfigDtos.AgentDto a) {
            QSet set = new QSet();
            set.applicantId = applicantId;
            set.agent = a;
            set.kindOff = !a.isEnabled();
            set.target = a.getMaxQuestions();
            set.maxFollowUps = a.getMaxFollowUps();
            set.type = interviewType(a.getInterviewType());
            if (scope != null && !scope.contains(applicantId)) {
                // 읽어 두지 않은 지원자를 "만들기 전"으로 잘못 보여 주지 않게 막는다
                throw new IllegalStateException("이 지원자는 읽어 두지 않았습니다: " + applicantId);
            }
            boolean closed = data.closed(applicantId);
            ObjectNode schedule = data.interviewRow(applicantId, a.getInterviewType());
            set.interview = set.type == null ? null : interview(candidateById.get(applicantId), set.type);
            if (schedule == null) {
                set.locked = closed;
            } else {
                set.interviewDate = s(schedule, "interview_date").isEmpty() ? null : s(schedule, "interview_date");
                boolean started = set.interview != null && (set.interview.getStatus() == InterviewStatus.IN_PROGRESS
                        || set.interview.getStatus() == InterviewStatus.EVALUATING || set.interview.getStatus() == InterviewStatus.DONE);
                set.locked = closed || started || (set.interviewDate != null && set.interviewDate.compareTo(today) <= 0);
                set.lockedByDateOnly = !closed && !started;
            }
            if (set.type == null) {
                set.status = "FAILED";
                set.reason = "맞는 면접 종류가 없습니다(면접 종류 코드 " + a.getInterviewType()
                        + "). 지금은 코드가 JOB · PERSONALITY 인 면접 종류만 질문을 만들 수 있습니다.";
                return set;
            }
            Briefing b = set.interview == null ? null : briefings.get(set.interview.getId());
            ExpQuestionSet record = set.interview == null ? null : records.get(set.interview.getId());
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
            set.generatedAt = ExpViews.iso(b.getGeneratedAt());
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
        String applicantId;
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
        /** 잠긴 까닭이 면접일뿐인가(면접을 시작하지 않았고 지원자의 마지막 면접일도 지나지 않았다). */
        boolean lockedByDateOnly;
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
            // 첨부파일에서 뽑은 글은 아직 질문 생성에 쓰지 않는다. 그래서 "첨부파일 없이 만듦" · "추출 내용이 바뀜"은 늘 비어 있다
            o.putArray("missingAttachments");
            o.putArray("changedAttachments");
            return o;
        }
    }

    /** 채용 전체를 읽는다(목록 · 일정 · 가져오기 · 한꺼번에 만들기). */
    Ctx context(ExpStore.Snapshot data) {
        return new Ctx(data, null, Collections.<Long>emptyList());
    }

    /** 그 지원자들의 것만 읽는다(지원자 한 명의 팝업 · 다시 만들기). 다른 지원자의 setsOf 는 부를 수 없다. */
    Ctx context(ExpStore.Snapshot data, Collection<String> applicantIds) {
        return new Ctx(data, applicantIds, Collections.<Long>emptyList());
    }

    /** 그 지원자들의 것과 그 면접들만 읽는다(면접 하나를 볼 때). */
    Ctx context(ExpStore.Snapshot data, Collection<String> applicantIds, Collection<Long> interviewIds) {
        return new Ctx(data, applicantIds, interviewIds);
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
        if (a == null) {
            return null;
        }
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
            for (JobDto j : jobService.listByInterview(set.interview.getId())) {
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
     * 면접이 없으면 만든다(일정이 없는 지원자). 접수할 때의 에이전트 설정을 적어 두고, 만드는 쪽({@link ExperiencedBriefingLimits})이 그 값을 쓴다.
     * manual: 화면의 "다시 만들기"인가(횟수를 올리고 누른 사람을 적는다).
     */
    void submit(Ctx ctx, QSet set, Candidate candidate, String by, boolean manual) {
        Interview interview = set.interview;
        if (interview == null) {
            interview = interviewService.createBare(candidate, set.type);
            set.interview = interview;
            ctx.addInterview(interview);
        }
        ExpQuestionSet record = ctx.records.get(interview.getId());
        if (record == null) {
            record = new ExpQuestionSet();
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
