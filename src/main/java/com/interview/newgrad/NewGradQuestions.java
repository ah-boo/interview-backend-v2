package com.interview.newgrad;

import static com.interview.newgrad.NewGradStore.s;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Component;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.agentconfig.AgentConfigDtos;
import com.interview.agentconfig.AgentConfigService;
import com.interview.common.Chunks;
import com.interview.common.Times;
import com.interview.common.json.Json;
import com.interview.agentconfig.InterviewType;
import com.interview.agentconfig.Track;

import lombok.RequiredArgsConstructor;

/**
 * 지원자 × 면접 종류의 질문 생성 결과를 새 표(`new_grad_pre_interview_report` · `new_grad_question_set` · `new_grad_question`)에서 읽어
 * 화면에 보일 상태로 만든다(`docs/db-v2/20261204/new-grad-generation-db.md` 2.5절). 채용 시즌마다 따로다.
 * - 면접 종류: 에이전트 관리에서 그 유형(신입 · 유형 코드)에 등록된 것 가운데 사용 여부가 Y이거나 켰다가 끈 것.
 * - 상태: 가장 최근 줄이 만드는 중이면 RUNNING, 다시 시도 기다림이면 RETRY, 실패면 FAILED(앞의 지금 쓰는 줄이 있으면 그 질문을 그대로 보여 준다),
 *   줄이 없으면 NONE(만들기 전), 그 밖에는 지금 쓰는 줄의 결과 OK(정상) · SHORT(개수 부족) · FALLBACK(대체 질문이 섞임).
 * - 다시 만들 것: 지금 쓰는 줄을 만든 뒤에 지원자 정보가 바뀌었다(needsRegeneration). 저녁 자동 생성이 다시 만든다.
 * - 잠금: 면접일이 오늘이거나 지났으면, 또는 마감한 시즌이면 그 지원자의 질문을 다시 만들 수 없다. 일정이 없는 지원자는 잠기지 않는다.
 * 지금 질문을 만들 수 있는 면접 종류는 코드가 기존 면접 유형(JOB, PERSONALITY)과 같은 것뿐이다(Agent 요청의 면접 종류 칸). 그 밖의 코드는 FAILED 로 보인다.
 */
@Component
@RequiredArgsConstructor
class NewGradQuestions {

    private final AgentConfigService agentConfigService;
    private final NewGradQuestionSetRepository setRepository;
    private final NewGradQuestionRepository questionRepository;
    private final NewGradKindReportRepository kindRepository;
    private final NewGradCheckPointRepository checkPointRepository;
    private final NewGradPreInterviewReportRepository reportRepository;
    private final NewGradGeneration generation;
    private final NewGradNames names;
    private final NewGradColumns columns;
    private final NewGradProperties props;
    private final NewGradSeasons seasons;
    private final NewGradQuestionQueryMapper questionQueryMapper;

    /** 한 지원자 × 한 에이전트의 묶음들. */
    private static final class Sets {
        NewGradQuestionSet current;
        NewGradQuestionSet latest;
        int manualRounds;
        NewGradQuestionSet lastManual;
    }

    /** 한 지원자의 사전 리포트들. */
    static final class Reports {
        NewGradPreInterviewReport current;
        NewGradPreInterviewReport latest;
        /** 화면에서 사전 리포트만 다시 만든(MANUAL) 것 가운데 가장 최근 줄(2026-12-09). */
        NewGradPreInterviewReport lastManual;
    }

    /** 한 지원자 × 한 에이전트의 면접 종류별 리포트들(2026-12-14). */
    private static final class Kinds {
        NewGradKindReport current;
        NewGradKindReport latest;
        /** 화면에서 사전 리포트만 다시 만든(MANUAL) 것 가운데 가장 최근 줄. */
        NewGradKindReport lastManual;
    }

    /** 요청 하나 동안 한꺼번에 읽어 둔 것. */
    final class Ctx {
        final NewGradStore.Snapshot data;
        private final Map<String, Sets> sets = new HashMap<String, Sets>();
        private final Map<String, Reports> reports = new HashMap<String, Reports>();
        /** 면접 종류별 리포트(2026-12-14): 접수번호 + "\n" + 에이전트 ID → 그 줄들. */
        private final Map<String, Kinds> kinds = new HashMap<String, Kinds>();
        private final Map<String, Integer> counts = new HashMap<String, Integer>();
        private final Map<String, List<AgentConfigDtos.AgentDto>> kindsByType = new HashMap<String, List<AgentConfigDtos.AgentDto>>();
        private List<AgentConfigDtos.AgentDto> allKinds;
        private NewGradNames.Lookup who;
        final String today = Times.today().toString();
        final boolean seasonClosed;
        /** 읽어 둔 지원자(접수번호). null 이면 전부. */
        private final Set<String> scope;

        /** applicantNos: 읽을 지원자. null 이면 시즌 전체(목록 · 내려받기 · 한꺼번에 만들기), 있으면 그 지원자의 리포트 · 묶음만 읽는다. */
        Ctx(NewGradStore.Snapshot data, Collection<String> applicantNos) {
            this(data, applicantNos, false);
        }

        /** statesOnly: 질문 묶음만 읽는다(사전 리포트의 내용을 읽지 않는다). reportsOf · reportContent 는 빈 것을 준다. */
        Ctx(NewGradStore.Snapshot data, Collection<String> applicantNos, boolean statesOnly) {
            this.data = data;
            this.scope = applicantNos == null ? null : new HashSet<String>(applicantNos);
            String rid = data.recruitmentId();
            NewGradRecruitment season = rid == null ? null : seasons.find(rid);
            this.seasonClosed = season != null && season.isClosed();
            List<NewGradQuestionSet> allSets = new ArrayList<NewGradQuestionSet>();
            List<NewGradPreInterviewReport> allReports = new ArrayList<NewGradPreInterviewReport>();
            List<NewGradKindReport> allKindReports = new ArrayList<NewGradKindReport>();
            if (rid == null) {
                // 읽을 것이 없다
            } else if (scope == null) {
                allSets = setRepository.findByRecruitmentIdAndCreatorKindAndDeletedFalse(rid, NewGradQuestionSet.CREATOR_DEFAULT);
                allReports = statesOnly ? allReports : reportRepository.findByRecruitmentIdAndDeletedFalse(rid);
                allKindReports = statesOnly ? allKindReports : kindRepository.findByRecruitmentIdAndDeletedFalse(rid);
            } else {
                for (List<String> chunk : Chunks.of(new ArrayList<String>(scope))) {
                    for (NewGradQuestionSet set : setRepository.findByRecruitmentIdAndApplicantNumberInAndDeletedFalse(rid, chunk)) {
                        if (set.isDefaultSet()) {
                            allSets.add(set);
                        }
                    }
                    if (!statesOnly) {
                        allReports.addAll(reportRepository.findByRecruitmentIdAndApplicantNumberInAndDeletedFalse(rid, chunk));
                        allKindReports.addAll(kindRepository.findByRecruitmentIdAndApplicantNumberInAndDeletedFalse(rid, chunk));
                    }
                }
            }
            List<String> currentIds = new ArrayList<String>();
            for (NewGradQuestionSet set : allSets) {
                String key = set.getApplicantNumber() + "\n" + set.getAgentId();
                Sets of = sets.get(key);
                if (of == null) {
                    of = new Sets();
                    sets.put(key, of);
                }
                if (set.isCurrent()) {
                    of.current = set;
                    currentIds.add(set.getId());
                }
                if (of.latest == null || later(set.getCreatedAt(), set.getId(), of.latest.getCreatedAt(), of.latest.getId())) {
                    of.latest = set;
                }
                if (NewGradQuestionSet.CAUSE_MANUAL.equals(set.getCreationCause())) {
                    of.manualRounds++;
                    if (of.lastManual == null
                            || later(set.getCreatedAt(), set.getId(), of.lastManual.getCreatedAt(), of.lastManual.getId())) {
                        of.lastManual = set;
                    }
                }
            }
            for (NewGradPreInterviewReport r : allReports) {
                Reports of = reports.get(r.getApplicantNumber());
                if (of == null) {
                    of = new Reports();
                    reports.put(r.getApplicantNumber(), of);
                }
                if (r.isCurrent()) {
                    of.current = r;
                }
                if (of.latest == null || later(r.getCreatedAt(), r.getId(), of.latest.getCreatedAt(), of.latest.getId())) {
                    of.latest = r;
                }
                if (NewGradQuestionSet.CAUSE_MANUAL.equals(r.getCreationCause())
                        && (of.lastManual == null || later(r.getCreatedAt(), r.getId(), of.lastManual.getCreatedAt(), of.lastManual.getId()))) {
                    of.lastManual = r;
                }
            }
            for (NewGradKindReport k : allKindReports) {
                String key = k.getApplicantNumber() + "\n" + k.getAgentId();
                Kinds of = kinds.get(key);
                if (of == null) {
                    of = new Kinds();
                    kinds.put(key, of);
                }
                if (k.isCurrent()) {
                    of.current = k;
                }
                if (of.latest == null || later(k.getCreatedAt(), k.getId(), of.latest.getCreatedAt(), of.latest.getId())) {
                    of.latest = k;
                }
                if (NewGradQuestionSet.CAUSE_MANUAL.equals(k.getCreationCause())
                        && (of.lastManual == null || later(k.getCreatedAt(), k.getId(), of.lastManual.getCreatedAt(), of.lastManual.getId()))) {
                    of.lastManual = k;
                }
            }
            if (rid != null && scope == null) {
                // 시즌 전체: 묶음과 질문을 묶어 한 번에 센다(2026-12-07. 1000개씩 IN 으로 여러 번 세던 것이 시간 대부분이었다)
                for (NewGradSetCountRow row : questionQueryMapper.countMainsOfSeason(rid)) {
                    counts.put(row.getQuestionSetId(), Integer.valueOf(row.getQuestionCount().intValue()));
                }
            } else {
                for (List<String> chunk : Chunks.of(currentIds)) {
                    for (Object[] row : questionRepository.countMains(chunk)) {
                        counts.put((String) row[0], Integer.valueOf(((Number) row[1]).intValue()));
                    }
                }
            }
        }

        /** 그 지원자의 사전 리포트(지금 쓰는 줄 · 가장 최근 줄). 없으면 빈 것. */
        Reports reportsOf(String applicantNo) {
            Reports of = reports.get(applicantNo);
            return of == null ? new Reports() : of;
        }

        /** 사번의 이름(사람 정보에 없으면 ""). */
        String nameOf(String employeeNo) {
            if (who == null) {
                who = names.lookup();
            }
            String name = employeeNo == null ? null : who.of(employeeNo);
            return name == null ? "" : name;
        }

        /** 지금 쓰는 사전 리포트의 내용(요약과 excluded). 없으면 null. */
        JsonNode reportContent(String applicantNo) {
            Reports of = reports.get(applicantNo);
            return of == null || of.current == null ? null : of.current.getContent();
        }

        /** 그 지원자의 줄이 있는 정보 파일에서 읽지 않는 블라인드 항목의 이름. */
        List<String> blindedOf(String applicantNo) {
            Set<String> blinded = new LinkedHashSet<String>();
            for (String[] t : NewGradKinds.APPLICANT_TABLES) {
                if (data.of(t[0], applicantNo).isEmpty()) {
                    continue;
                }
                for (NewGradColumns.Column c : columns.of(t[0])) {
                    if (c.getBlind() != null && !c.getBlind().isEmpty()) {
                        blinded.add(c.getBlind());
                    }
                }
            }
            return new ArrayList<String>(blinded);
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

        /** 지원자 한 명의 면접 종류마다의 결과. */
        List<QSet> setsOf(ObjectNode applicantRow) {
            String no = s(applicantRow, "applicant_no");
            List<QSet> list = new ArrayList<QSet>();
            for (AgentConfigDtos.AgentDto a : kindsFor(NewGradCandidates.typeCode(applicantRow))) {
                list.add(openIfEmptyToday(set(no, a)));
            }
            return list;
        }

        /**
         * 면접일이 오늘인데 질문이 하나도 없으면(만들기 전이거나 만들다 실패했다) 잠그지 않는다(2026-11-30 사용자 결정).
         * 면접 전에 관리자가 "확인 필요"로 보고 바로 만들 수 있어야 한다. 질문이 하나라도 있으면 그대로 잠근다(면접에 쓸 질문을 바꾸지 않는다).
         * 마감한 시즌은 풀지 않는다.
         */
        private QSet openIfEmptyToday(QSet set) {
            boolean none = "NONE".equals(set.status);
            boolean empty = none || ("FAILED".equals(set.status) && set.count == 0);
            if (!set.locked || !empty || set.type == null || seasonClosed) {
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
            Kinds kind = kinds.get(applicantNo + "\n" + a.getId());
            if (kind != null) {
                set.kindCurrent = kind.current;
                set.kindLatest = kind.latest;
                set.kindLastManual = kind.lastManual;
            }
            set.kindOff = !a.isEnabled();
            // 일정은 면접 종류마다 따로다. 그 면접 종류의 일정이 없으면 다른 면접 종류의 면접일을 쓴다
            set.interviewDate = data.interviewDate(applicantNo, a.getInterviewType());
            set.locked = seasonClosed || (set.interviewDate != null && set.interviewDate.compareTo(today) <= 0);
            set.target = a.getMaxQuestions();
            set.maxFollowUps = a.getMaxFollowUps();
            set.maxAttempts = props.getGeneration().getMaxAttempts();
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
            Sets of = sets.get(applicantNo + "\n" + a.getId());
            if (of == null || of.latest == null) {
                set.status = "NONE";
                set.reason = "아직 이 지원자의 질문을 만들지 않았습니다.";
                return set;
            }
            NewGradQuestionSet latest = of.latest;
            NewGradQuestionSet current = of.current;
            set.current = current;
            set.latest = latest;
            set.round = of.manualRounds;
            if (of.lastManual != null) {
                if (who == null) {
                    who = names.lookup();
                }
                String name = who.of(of.lastManual.getCreatedBy());
                set.regeneratedBy = name == null ? "" : name;
            }
            set.attempts = latest.getAttemptCount().intValue();
            set.lastAttemptedAt = NewGradViews.iso(latest.getLastAttemptedAt());
            set.nextRetryAt = NewGradViews.iso(latest.getNextAttemptAt());
            if (current != null) {
                Integer c = counts.get(current.getId());
                set.count = c == null ? 0 : c.intValue();
                set.target = current.getTargetQuestionCount().intValue();
                set.generatedAt = NewGradViews.iso(current.getGeneratedAt());
            }
            set.needsRegeneration = (current != null && current.isNeedsRegeneration()) || (latest.isInFlight() && latest.isNeedsRegeneration());
            if (set.needsRegeneration) {
                NewGradQuestionSet flagged = current != null && current.isNeedsRegeneration() ? current : latest;
                set.regenerationCause = flagged.getNeedsRegenerationCause();
            }
            String result = latest.getGenerationResult();
            if (NewGradQuestionSet.RUNNING.equals(result) && NewGradQuestionSet.SCOPE_SELECTED.equals(latest.getRegenerationScope()) && current != null) {
                // 고른 질문만 다시 만드는 중: 지금 쓰는 질문을 그대로 보여 준다(2026-12-09. 끝나면 새 묶음이 지금 쓰는 것이 된다)
                set.partialRunning = true;
                set.status = current.getGenerationResult();
                set.reason = current.getFailureReason() == null ? "" : current.getFailureReason();
            } else if (NewGradQuestionSet.RUNNING.equals(result)) {
                set.status = "RUNNING";
            } else if (NewGradQuestionSet.RETRY.equals(result)) {
                set.status = "RETRY";
                set.reason = set.attempts + "번 시도했지만 만들지 못했습니다. 잠시 뒤에 다시 시도합니다(" + (set.attempts + 1) + " / " + set.maxAttempts
                        + "번째)." + (latest.getFailureReason() == null ? "" : " (" + latest.getFailureReason() + ")");
            } else if (NewGradQuestionSet.FAILED.equals(result)) {
                set.status = "FAILED";
                set.showingPrevious = current != null;
                set.reason = "질문을 만들지 못했습니다(" + set.attempts + "번 시도)."
                        + (latest.getFailureReason() == null ? "" : " (" + latest.getFailureReason() + ")")
                        + (set.showingPrevious ? " 지난 결과를 보여 주는 중입니다." : "");
            } else {
                set.status = result;
                set.reason = latest.getFailureReason() == null ? "" : latest.getFailureReason();
            }
            return set;
        }
    }

    private static boolean later(java.time.LocalDateTime at, String id, java.time.LocalDateTime thanAt, String thanId) {
        int c = at.compareTo(thanAt);
        return c != 0 ? c > 0 : id.compareTo(thanId) > 0;
    }

    /** 지원자 한 명 × 면접 종류 하나의 결과. */
    static final class QSet {
        String applicantNo;
        AgentConfigDtos.AgentDto agent;
        /** 기존 면접 유형. 면접 종류의 코드가 JOB · PERSONALITY 가 아니면 null(질문을 만들 수 없다). */
        InterviewType type;
        /** 지금 쓰는 묶음(화면에 보이는 질문). 없으면 null. */
        NewGradQuestionSet current;
        /** 가장 최근 묶음(상태). 없으면 null. */
        NewGradQuestionSet latest;
        /** 면접 종류별 리포트(2026-12-14): 지금 쓰는 줄 · 가장 최근 줄 · 화면에서 다시 만든 가장 최근 줄. 없으면 null. */
        NewGradKindReport kindCurrent;
        NewGradKindReport kindLatest;
        NewGradKindReport kindLastManual;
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
        int attempts;
        int maxAttempts;
        String lastAttemptedAt;
        String nextRetryAt;
        boolean showingPrevious;
        /** 고른 질문만 다시 만드는 중(2026-12-09): 지금 쓰는 질문은 그대로 보이고 status 도 그 질문의 결과다. */
        boolean partialRunning;
        boolean needsRegeneration;
        String regenerationCause;

        /** 만드는 중이거나 다시 시도를 기다리는가(새로 만들기를 받지 않는다). */
        boolean inFlight() {
            return "RUNNING".equals(status) || "RETRY".equals(status) || partialRunning;
        }

        /** 확인이 필요한가: 정상이 아니고(개수 부족 · 대체 질문 · 실패 · 만들기 전) 잠기지 않았고 쓰는 면접 종류다. */
        boolean needsCheck() {
            return !locked && !kindOff && ("SHORT".equals(status) || "FALLBACK".equals(status) || "FAILED".equals(status)
                    || "NONE".equals(status));
        }

        /** 다시 만들 수 있는 면접 종류인가(코드가 기존 면접 유형과 맞고, 쓰는 면접 종류다). */
        boolean generatable() {
            return type != null && !kindOff;
        }

        /** 저녁 자동 생성이 만들 것인가: 만들기 전이거나, 다 만들었는데 지원자 정보가 바뀌어 다시 만들 것. 잠긴 것 · 실패한 것은 아니다. */
        boolean pendingForNight() {
            return generatable() && !locked && ("NONE".equals(status) || (needsRegeneration && !inFlight() && !"FAILED".equals(status)));
        }

        /** 저녁 자동 생성이 만들 때의 까닭. */
        String nightCause() {
            return "NONE".equals(status) ? NewGradQuestionSet.CAUSE_FIRST
                    : regenerationCause == null ? NewGradQuestionSet.CAUSE_INFO_CHANGED : regenerationCause;
        }

        private void putState(ObjectNode o) {
            o.put("attempts", attempts);
            o.put("maxAttempts", maxAttempts);
            o.put("nextRetryAt", nextRetryAt);
            o.put("showingPrevious", showingPrevious);
            o.put("needsRegeneration", needsRegeneration);
            o.put("regenerationCause", regenerationCause);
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
            putState(o);
            o.putArray("missingAttachments");
            o.putArray("changedAttachments");
            return o;
        }
    }

    /** 시즌 전체를 읽는다(목록 · 내려받기 · 한꺼번에 만들기). */
    Ctx context(NewGradStore.Snapshot data) {
        return new Ctx(data, null);
    }

    /**
     * 시즌 전체의 질문 묶음만 읽는다(지원자 목록. 2026-12-06): 사전 리포트의 내용은 읽지 않는다.
     * setsOf 로 얻는 묶음(상태 · 잠금 · 요약)은 {@link #context(NewGradStore.Snapshot)} 와 같다(묶음은 리포트를 보지 않는다).
     */
    Ctx stateContext(NewGradStore.Snapshot data) {
        return new Ctx(data, null, true);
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

    /** 지원자 한 명의 상태: RUNNING(만드는 중 · 다시 시도 기다림인 것이 있다) · CHECK(확인이 필요한 것이 있다) · OK */
    static String stateOf(List<QSet> sets) {
        boolean check = false;
        for (QSet s : sets) {
            if (s.inFlight()) {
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

    /** 팝업의 면접 종류 한 칸: 요약에 에이전트, 질문 문장, 예상 꼬리 질문을 더한다. 질문은 지금 쓰는 묶음의 것이다(다시 만드는 동안에도 보인다). */
    ObjectNode detail(QSet set) {
        ObjectNode o = Json.object();
        o.put("interviewType", set.agent.getInterviewType());
        o.put("partialRunning", set.partialRunning);
        o.put("interviewTypeName", set.agent.getName());
        o.set("agent", agentBrief(set.agent));
        o.put("target", set.target);
        o.put("maxFollowUps", set.maxFollowUps);
        o.put("locked", set.locked);
        o.put("interviewDate", set.interviewDate);
        o.put("round", set.round);
        o.put("regeneratedBy", set.regeneratedBy);
        o.put("generatedAt", set.generatedAt);
        o.put("reason", set.reason);
        o.set("questions", set.current == null ? Json.array() : questions(set.current.getId()));
        o.set("kindSummary", kindSummary(set));
        o.put("status", set.status);
        if (set.kindOff) {
            o.put("kindOff", true);
        }
        set.putState(o);
        o.put("lastAttemptedAt", set.lastAttemptedAt);
        // 그 에이전트의 기본 페르소나: 만들 때 쓰는 페르소나는 쓰는 것 가운데 맨 앞의 것이다. 여기서는 주지 않는다
        o.putNull("defaultPersona");
        o.putArray("missingAttachments");
        o.putArray("changedAttachments");
        o.put("check", set.needsCheck());
        return o;
    }

    /**
     * 면접 종류별 리포트(2026-12-14. API 명세 10.2): { status, generatedAt, reason, items[{ questionTypeName, summary, sources, checkPoint }] }.
     * status 는 가장 최근 줄의 것(없으면 NONE), items 는 지금 쓰는 줄의 칸(질문 유형의 순서).
     */
    ObjectNode kindSummary(QSet set) {
        ObjectNode o = Json.object();
        NewGradKindReport latest = set.kindLatest;
        NewGradKindReport current = set.kindCurrent;
        String status = latest == null ? "NONE" : latest.getGenerationStatus();
        o.put("status", status);
        o.put("generatedAt", current == null ? null : NewGradViews.iso(current.getGeneratedAt()));
        o.put("reason", latest == null || latest.getFailureReason() == null || NewGradPreInterviewReport.SUCCEEDED.equals(status) ? ""
                : latest.getFailureReason());
        ArrayNode items = o.putArray("items");
        if (current != null) {
            List<NewGradCheckPoint> rows = new ArrayList<NewGradCheckPoint>(
                    checkPointRepository.findByKindReportIdInAndDeletedFalse(Collections.singletonList(current.getId())));
            Collections.sort(rows, new Comparator<NewGradCheckPoint>() {
                @Override
                public int compare(NewGradCheckPoint x, NewGradCheckPoint y) {
                    return Integer.compare(x.getSequenceNumber().intValue(), y.getSequenceNumber().intValue());
                }
            });
            for (NewGradCheckPoint row : rows) {
                ObjectNode x = items.addObject();
                x.put("questionTypeName", row.getQuestionTypeName());
                x.put("summary", row.getSummary());
                ArrayNode sources = x.putArray("sources");
                for (String source : row.getSources() == null ? new String[0] : row.getSources().split(",")) {
                    if (!source.trim().isEmpty()) {
                        sources.add(source.trim());
                    }
                }
                x.set("checkPoint", checkPoint(row));
            }
        }
        return o;
    }

    /** 줄바꿈으로 이은 글을 줄마다 배열에 넣는다(빈 줄은 뺀다). */
    private static void putLines(ArrayNode out, String joined) {
        if (joined == null) {
            return;
        }
        for (String line : joined.split("\n")) {
            if (!line.trim().isEmpty()) {
                out.add(line.trim());
            }
        }
    }

    /**
     * 글 목록을 줄바꿈으로 잇는다(예상 답변 유형 · 평가 가이드. 2026-12-15). 빈 줄은 빼고, 한 줄 안의 줄바꿈은 빈칸으로 바꾼다.
     * max 자를 넘으면 들어가는 줄까지만 둔다. 남는 줄이 없으면 null.
     */
    static String joinLines(List<String> lines, int max) {
        StringBuilder out = new StringBuilder();
        for (String line : lines == null ? Collections.<String>emptyList() : lines) {
            String t = line == null ? "" : line.replaceAll("\\s+", " ").trim();
            if (t.isEmpty()) {
                continue;
            }
            int add = (out.length() == 0 ? 0 : 1) + t.length();
            if (out.length() + add > max) {
                break;
            }
            if (out.length() > 0) {
                out.append('\n');
            }
            out.append(t);
        }
        return out.length() == 0 ? null : out.toString();
    }

    /** 확인할 점 { title, detail }. 없으면(칸이 없거나 확인할 점을 만들지 못했으면) null 노드. */
    private static JsonNode checkPoint(NewGradCheckPoint row) {
        if (row == null || row.getTitle() == null) {
            return Json.object().nullNode();
        }
        ObjectNode c = Json.object();
        c.put("title", row.getTitle());
        c.put("detail", row.getContent());
        return c;
    }

    /**
     * 지원자 팝업의 면접 종류마다 페르소나 칩(2026-12-15. API 명세 10.2 "페르소나 질문"): personas[{ id, name, tone, state }],
     * personaId 를 주면 questions 를 그 페르소나의 지금 쓰는 묶음으로 바꾼다(없으면 빈 배열과 note). personaStale: 지금 기본 질문이 아닌 앞 기본 질문으로 만든 것.
     */
    void putPersonas(ObjectNode detail, String recruitmentId, String applicantNo, List<QSet> sets, List<com.interview.persona.Persona> enabled,
            String personaId) {
        JsonNode interviews = detail.path("interviews");
        if (!interviews.isArray()) {
            return;
        }
        List<NewGradQuestionSet> personaSets = new ArrayList<NewGradQuestionSet>();
        for (NewGradQuestionSet s : setRepository.findByRecruitmentIdAndApplicantNumberInAndDeletedFalse(recruitmentId,
                Collections.singletonList(applicantNo))) {
            if (s.isPersonaSet()) {
                personaSets.add(s);
            }
        }
        for (JsonNode node : interviews) {
            ObjectNode o = (ObjectNode) node;
            QSet set = null;
            for (QSet candidate : sets) {
                if (candidate.agent.getInterviewType().equals(o.path("interviewType").asText())) {
                    set = candidate;
                }
            }
            NewGradQuestionSet base = set == null || set.kindOff ? null : set.current;
            ArrayNode chips = o.putArray("personas");
            o.put("personaId", personaId);
            o.put("personaStale", false);
            o.put("note", "");
            Map<String, String> states = new HashMap<String, String>();
            Map<String, NewGradQuestionSet> currents = new HashMap<String, NewGradQuestionSet>();
            if (base != null) {
                for (com.interview.persona.Persona p : enabled) {
                    NewGradQuestionSet latest = null;
                    for (NewGradQuestionSet s : personaSets) {
                        if (!s.getAgentId().equals(base.getAgentId()) || !s.getPersonaId().equals(p.getId())) {
                            continue;
                        }
                        if (s.isCurrent()) {
                            currents.put(p.getId(), s);
                        }
                        if (base.getId().equals(s.getDefaultQuestionSetId())
                                && (latest == null || later(s.getCreatedAt(), s.getId(), latest.getCreatedAt(), latest.getId()))) {
                            latest = s;
                        }
                    }
                    String state = latest == null ? "NONE" : latest.isInFlight() ? "RUNNING"
                            : NewGradQuestionSet.FAILED.equals(latest.getGenerationResult()) ? "FAILED" : latest.isCurrent() ? "READY" : "NONE";
                    states.put(p.getId(), state);
                    ObjectNode chip = com.interview.persona.PersonaParts.brief(p);
                    chip.put("state", state);
                    chips.add(chip);
                }
            }
            if (personaId == null) {
                continue;
            }
            NewGradQuestionSet mine = currents.get(personaId);
            if (mine != null) {
                o.set("questions", questions(mine.getId()));
                o.put("personaStale", !mine.getDefaultQuestionSetId().equals(base.getId()));
            } else {
                o.set("questions", Json.array());
                String state = states.get(personaId);
                o.put("note", base == null ? "아직 기본 질문이 없습니다." : "RUNNING".equals(state) ? "이 페르소나의 질문을 만드는 중입니다."
                        : "FAILED".equals(state) ? "이 페르소나의 질문을 만들지 못했습니다." : "이 페르소나의 질문은 아직 만들지 않았습니다.");
            }
        }
    }

    /**
     * 그 묶음의 준비된 질문과 질문마다의 예상 꼬리 질문(순서대로).
     * typeName 은 만든 때의 질문 유형 이름, priority 는 그 유형의 우선순위(모르면 순서), basis 는 참고한 지원자 정보다.
     */
    ArrayNode questions(String questionSetId) {
        List<NewGradQuestion> all = new ArrayList<NewGradQuestion>(
                questionRepository.findByQuestionSetIdInAndDeletedFalse(Collections.singletonList(questionSetId)));
        Collections.sort(all, new Comparator<NewGradQuestion>() {
            @Override
            public int compare(NewGradQuestion x, NewGradQuestion y) {
                return Integer.compare(x.getSequenceNumber().intValue(), y.getSequenceNumber().intValue());
            }
        });
        Map<String, List<String>> followUps = new LinkedHashMap<String, List<String>>();
        // 예상 꼬리질문마다 옮겨 적지 않은(새로 만든) 것인가(2026-12-09. followRegenerated)
        Map<String, List<Boolean>> followNew = new LinkedHashMap<String, List<Boolean>>();
        for (NewGradQuestion q : all) {
            if (q.getParentQuestionId() != null) {
                List<String> list = followUps.get(q.getParentQuestionId());
                if (list == null) {
                    list = new ArrayList<String>();
                    followUps.put(q.getParentQuestionId(), list);
                }
                list.add(q.getQuestionText());
                List<Boolean> flags = followNew.get(q.getParentQuestionId());
                if (flags == null) {
                    flags = new ArrayList<Boolean>();
                    followNew.put(q.getParentQuestionId(), flags);
                }
                flags.add(Boolean.valueOf(q.getCopiedFromQuestionId() == null));
            }
        }
        // 고른 질문만 다시 만든 묶음인가: 그대로 옮겨 적은 줄이 하나라도 있다. 그런 묶음에서 옮겨 적지 않은 질문이 "새로 만든 질문"이다
        boolean partly = false;
        for (NewGradQuestion q : all) {
            partly = partly || q.getCopiedFromQuestionId() != null;
        }
        // 질문마다의 바탕 확인할 점(2026-12-14)
        Set<String> checkIds = new LinkedHashSet<String>();
        for (NewGradQuestion q : all) {
            if (q.getParentQuestionId() == null && q.getCheckPointId() != null) {
                checkIds.add(q.getCheckPointId());
            }
        }
        Map<String, NewGradCheckPoint> checks = new HashMap<String, NewGradCheckPoint>();
        for (List<String> chunk : Chunks.of(new ArrayList<String>(checkIds))) {
            for (NewGradCheckPoint c : checkPointRepository.findByIdInAndDeletedFalse(chunk)) {
                checks.put(c.getId(), c);
            }
        }
        ArrayNode out = Json.array();
        int order = 0;
        for (NewGradQuestion q : all) {
            if (q.getParentQuestionId() != null) {
                continue;
            }
            order++;
            ObjectNode item = out.addObject();
            item.put("id", q.getId());
            // 페르소나 묶음의 줄이면 짝인 기본 질문(2026-12-15). 기본 질문이면 null
            item.put("defaultQuestionId", q.getDefaultQuestionId());
            item.put("order", order);
            item.put("text", q.getQuestionText());
            ArrayNode fs = item.putArray("followUps");
            List<String> list = followUps.get(q.getId());
            if (list != null) {
                for (String f : list) {
                    fs.add(f);
                }
            }
            item.put("typeName", q.getQuestionTypeName() == null ? "" : q.getQuestionTypeName());
            item.put("priority", q.getQuestionTypePriority() == null ? order : q.getQuestionTypePriority().intValue());
            ArrayNode basis = item.putArray("basis");
            if (q.getReferencedInformation() != null) {
                for (String b : q.getReferencedInformation().split(",")) {
                    if (!b.trim().isEmpty()) {
                        basis.add(b.trim());
                    }
                }
            }
            item.put("fallback", q.isFallback());
            item.set("checkPoint", checkPoint(q.getCheckPointId() == null ? null : checks.get(q.getCheckPointId())));
            // 첫 질문 지수 · 예상 답변 유형 · 평가 가이드(2026-12-15. 없으면 null · [])
            if (q.getFirstQuestionScore() == null) {
                item.putNull("firstScore");
            } else {
                item.put("firstScore", q.getFirstQuestionScore().intValue());
            }
            putLines(item.putArray("answerTypes"), q.getExpectedAnswerTypes());
            putLines(item.putArray("guide"), q.getEvaluationGuide());
            item.put("regenerated", partly && q.getCopiedFromQuestionId() == null);
            // 예상 꼬리질문마다 새로 만들었는가(followUps 와 같은 순서 · 같은 수. 고른 질문만 다시 만든 묶음에서만 true 가 있다)
            ArrayNode fr = item.putArray("followRegenerated");
            List<Boolean> flags = followNew.get(q.getId());
            for (int i = 0; list != null && i < list.size(); i++) {
                fr.add(partly && flags != null && i < flags.size() && flags.get(i).booleanValue());
            }
        }
        return out;
    }

    /**
     * 질문(과 필요하면 사전 리포트) 만들기를 시작한다(요청 스레드에서 Agent 를 부르지 않는다. {@link NewGradGeneration}).
     * who: 누른 사람의 사번(저녁 자동 생성 · 견본은 SYSTEM), cause: FIRST · APPLICANT_INFO_CHANGED · MANUAL.
     * 만드는 중 · 다시 시도 기다림인지는 부르는 쪽이 먼저 본다({@link QSet#inFlight}).
     */
    /** 그 묶음의 질문 ID(예상 꼬리 질문 빼고). */
    /**
     * 고른 것이 그 묶음에 있는가(2026-12-09): 질문은 질문 ID, 예상 꼬리질문은 "질문 ID#f순번(0부터)". 하나라도 없으면 false.
     */
    boolean validPicks(String questionSetId, java.util.Set<String> picked) {
        Map<String, Integer> followCount = new java.util.HashMap<String, Integer>();
        for (JsonNode q : questions(questionSetId)) {
            followCount.put(q.path("id").asText(), Integer.valueOf(q.path("followUps").size()));
        }
        for (String k : picked) {
            int at = k.indexOf("#f");
            if (at < 0) {
                if (!followCount.containsKey(k)) {
                    return false;
                }
                continue;
            }
            Integer n = followCount.get(k.substring(0, at));
            int index;
            try {
                index = Integer.parseInt(k.substring(at + 2));
            } catch (NumberFormatException e) {
                return false;
            }
            if (n == null || index < 0 || index >= n.intValue()) {
                return false;
            }
        }
        return true;
    }

    java.util.Set<String> topIds(String questionSetId) {
        java.util.Set<String> ids = new java.util.LinkedHashSet<String>();
        for (JsonNode q : questions(questionSetId)) {
            ids.add(q.path("id").asText());
        }
        return ids;
    }

    void submit(Ctx ctx, QSet set, String who, String cause) {
        NewGradQuestionSet started = generation.startDefault(ctx.data.recruitmentId(), set.applicantNo, set.agent, who, cause);
        set.latest = started;
        set.status = "RUNNING";
    }

    /**
     * 그 묶음의 질문을 만들 때 쓴 사전 리포트 ID(briefChanged 판단. 2026-12-10). 고른 질문만 다시 만든 묶음은 고르지 않은 질문을 바탕 묶음에서
     * 옮겨 왔으므로(옮겨 적은 줄이 있으면) 바탕 묶음의 것을 따른다. 바탕을 거슬러 올라가며 통째로 만든 묶음의 것을 돌려준다.
     */
    String questionsReportId(NewGradQuestionSet set) {
        NewGradQuestionSet at = wholeSetOf(set);
        return at == null ? set.getPreInterviewReportId() : at.getPreInterviewReportId();
    }

    /** questionsReportId 의 면접 종류별 리포트(2026-12-14). */
    String questionsKindReportId(NewGradQuestionSet set) {
        NewGradQuestionSet at = wholeSetOf(set);
        return at == null ? set.getKindReportId() : at.getKindReportId();
    }

    /** 바탕을 거슬러 올라가며 통째로 만든 묶음(못 찾으면 null). */
    private NewGradQuestionSet wholeSetOf(NewGradQuestionSet set) {
        NewGradQuestionSet at = set;
        for (int guard = 0; guard < 50 && at != null; guard++) {
            if (!NewGradQuestionSet.SCOPE_SELECTED.equals(at.getRegenerationScope()) || at.getBaseQuestionSetId() == null || !hasCopied(at.getId())) {
                return at;
            }
            at = setRepository.findById(at.getBaseQuestionSetId()).orElse(null);
        }
        return null;
    }

    private boolean hasCopied(String questionSetId) {
        for (NewGradQuestion q : questionRepository.findByQuestionSetIdInAndDeletedFalse(Collections.singletonList(questionSetId))) {
            if (q.getCopiedFromQuestionId() != null) {
                return true;
            }
        }
        return false;
    }

    /**
     * 면접위원 화면의 질문에 "내가 다시 만든 것"과 그때의 페르소나를 붙인다(2026-12-10. API 명세 12.1 의 regenerated · persona ·
     * followRegenerated · followPersonas). 따로 적는 칸은 없다: 질문 줄이 처음 만들어진 묶음(옮겨 적은 줄은 copied_from_question_id 를
     * 거슬러 올라간다)이 면접위원의 묶음이면 다시 만든 것이고, 그 묶음의 페르소나가 그 질문의 페르소나다.
     * items 는 {@link #questions}(questionSetId)의 결과다. personaOf: 페르소나 ID → { id, name, tone }(없으면 null).
     * 돌려주는 값: { 다시 만든 질문 수, 꼬리 질문만 따로 다시 만든 예상 꼬리 질문 수 }.
     */
    int[] markMine(ArrayNode items, String questionSetId, java.util.function.Function<String, ObjectNode> personaOf) {
        List<NewGradQuestion> all = new ArrayList<NewGradQuestion>(questionRepository.findByQuestionSetIdInAndDeletedFalse(Collections.singletonList(questionSetId)));
        Collections.sort(all, new Comparator<NewGradQuestion>() {
            @Override
            public int compare(NewGradQuestion x, NewGradQuestion y) {
                return Integer.compare(x.getSequenceNumber().intValue(), y.getSequenceNumber().intValue());
            }
        });
        // 줄 ID → 그 줄이 처음 만들어진 묶음 ID
        Map<String, String> origin = new HashMap<String, String>();
        Map<String, String> pending = new HashMap<String, String>();
        for (NewGradQuestion q : all) {
            if (q.getCopiedFromQuestionId() == null) {
                origin.put(q.getId(), q.getQuestionSetId());
            } else {
                pending.put(q.getId(), q.getCopiedFromQuestionId());
            }
        }
        for (int guard = 0; guard < 50 && !pending.isEmpty(); guard++) {
            Map<String, NewGradQuestion> found = new HashMap<String, NewGradQuestion>();
            for (List<String> chunk : Chunks.of(new HashSet<String>(pending.values()))) {
                for (NewGradQuestion r : questionRepository.findAllById(chunk)) {
                    found.put(r.getId(), r);
                }
            }
            Map<String, String> next = new HashMap<String, String>();
            for (Map.Entry<String, String> e : pending.entrySet()) {
                NewGradQuestion r = found.get(e.getValue());
                if (r == null) {
                    continue;
                }
                if (r.getCopiedFromQuestionId() == null) {
                    origin.put(e.getKey(), r.getQuestionSetId());
                } else {
                    next.put(e.getKey(), r.getCopiedFromQuestionId());
                }
            }
            pending = next;
        }
        Map<String, NewGradQuestionSet> sets = new HashMap<String, NewGradQuestionSet>();
        for (List<String> chunk : Chunks.of(new HashSet<String>(origin.values()))) {
            for (NewGradQuestionSet s : setRepository.findAllById(chunk)) {
                sets.put(s.getId(), s);
            }
        }
        Map<String, NewGradQuestion> tops = new HashMap<String, NewGradQuestion>();
        Map<String, List<NewGradQuestion>> children = new HashMap<String, List<NewGradQuestion>>();
        for (NewGradQuestion q : all) {
            if (q.getParentQuestionId() == null) {
                tops.put(q.getId(), q);
                continue;
            }
            List<NewGradQuestion> list = children.get(q.getParentQuestionId());
            if (list == null) {
                list = new ArrayList<NewGradQuestion>();
                children.put(q.getParentQuestionId(), list);
            }
            list.add(q);
        }
        int mains = 0;
        int follows = 0;
        for (JsonNode node : items) {
            ObjectNode item = (ObjectNode) node;
            String id = item.path("id").asText();
            NewGradQuestionSet from = tops.containsKey(id) ? sets.get(origin.get(id)) : null;
            boolean mine = from != null && !from.isDefaultSet();
            item.put("regenerated", mine);
            ObjectNode persona = mine && from.getPersonaId() != null ? personaOf.apply(from.getPersonaId()) : null;
            if (persona == null) {
                item.putNull("persona");
            } else {
                item.set("persona", persona);
            }
            if (mine) {
                mains++;
            }
            ArrayNode fr = item.putArray("followRegenerated");
            ArrayNode fp = item.putArray("followPersonas");
            List<NewGradQuestion> list = children.get(id);
            for (int i = 0; i < item.path("followUps").size(); i++) {
                NewGradQuestionSet childFrom = list != null && i < list.size() ? sets.get(origin.get(list.get(i).getId())) : null;
                boolean childMine = childFrom != null && !childFrom.isDefaultSet();
                fr.add(childMine);
                ObjectNode childPersona = childMine && childFrom.getPersonaId() != null ? personaOf.apply(childFrom.getPersonaId()) : null;
                if (childPersona == null) {
                    fp.addNull();
                } else {
                    fp.add(childPersona);
                }
                // 질문과 함께 새로 나온 꼬리 질문은 세지 않는다(같은 묶음에서 처음 만들어졌다)
                if (childMine && (from == null || !from.getId().equals(childFrom.getId()))) {
                    follows++;
                }
            }
        }
        return new int[] { mains, follows };
    }
}
