package com.interview.experienced.generation.service;

import static com.interview.experienced.common.service.ExpStore.s;

import java.time.LocalDateTime;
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
import com.interview.agentconfig.dto.AgentConfigDtos;
import com.interview.agentconfig.dto.InterviewType;
import com.interview.agentconfig.dto.Track;
import com.interview.agentconfig.service.AgentConfigService;
import com.interview.common.Chunks;
import com.interview.common.TextLines;
import com.interview.common.Times;
import com.interview.common.json.Json;
import com.interview.experienced.applicant.mapper.ExperiencedApplicantQueryMapper;
import com.interview.experienced.attachment.entity.ExpAttachment;
import com.interview.experienced.attachment.repository.ExpAttachmentRepository;
import com.interview.experienced.common.service.ExpKinds;
import com.interview.experienced.common.service.ExpStore;
import com.interview.experienced.common.service.ExpTypes;
import com.interview.experienced.common.service.ExpViews;
import com.interview.experienced.common.service.ExperiencedProperties;
import com.interview.experienced.generation.dto.ExpCheckPoint;
import com.interview.experienced.generation.dto.ExpSetCountRow;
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
import com.interview.experienced.report.entity.ExpInterviewReport;
import com.interview.experienced.report.repository.ExpInterviewReportRepository;
import com.interview.experienced.room.entity.ExpInterviewSession;
import com.interview.experienced.room.repository.ExpInterviewSessionRepository;
import com.interview.experienced.schedule.entity.ExpInterviewSchedule;

import lombok.RequiredArgsConstructor;

/**
 * 경력 지원자 × 면접 종류의 질문 생성 결과를 새 표(`ITV_EXP_PRE_RPT` · `ITV_EXP_QST_MST` · `ITV_EXP_QST_DTL`)에서 읽어
 * 화면에 보일 상태로 만든다(`docs/db-v2/20261204/experienced-db.md` 2절 9번. 신입의 NewGradQuestions 와 같은 방식).
 * - 면접 종류: 에이전트 관리에서 그 유형(경력 · 유형 코드)에 등록된 것 가운데 사용 여부가 Y이거나, N이라도 이 면접 종류로 만든 질문이 있는 것(2026-12-15).
 * - 질문은 면접 일정이 맞춰진(MATCHED) 면접 종류에만 만든다. 맞춰진 일정이 없고 만든 적도 없으면 SKIPPED(만들지 않음)다.
 * - 상태: 가장 최근 줄이 만드는 중이면 RUNNING, 다시 시도 기다림이면 RETRY, 실패면 FAILED(앞의 지금 쓰는 줄이 있으면 그 질문을 그대로 보여 준다),
 *   줄이 없으면 NONE(만들기 전), 그 밖에는 지금 쓰는 줄의 결과 OK(정상) · SHORT(개수 부족) · FALLBACK(대체 질문이 섞임).
 * - 잠금: 그 면접 종류의 면접일이 지났거나(다음 날부터), 면접을 시작했거나, 지원자의 마지막 면접일이 지났으면 다시 만들 수 없다.
 * - 첨부파일: 질문에 쓴 사전 리포트가 못 쓴 파일(missingAttachments), 그 뒤에 추출 결과가 바뀐 파일(changedAttachments)을 계산해 보인다.
 * - 기다림(2026-12-21. API 명세 11.3 "HR면접은 기술면접 뒤에 만든다"): HR면접(HR)의 질문이 아직 없고(NONE) 그 지원자의 기술면접(JOB)을
 *   기다리는 중이면 waitingFor 가 "TECH" 이다. 기다리는 것은 "확인이 필요한 것"으로 세지 않는다({@link QSet#needsCheck}).
 * 지금 질문을 만들 수 있는 면접 종류는 코드가 TECH · HR 인 것뿐이다(Agent 요청의 면접 유형 JOB · PERSONALITY 로 바꿔 보낸다. 2026-12-24).
 * 면접 방(`ITV_EXP_INTV_SESS`)은 면접 키(EIV…)로 함께 읽어 둔다(잠금과 일정 화면).
 */
@Component
@RequiredArgsConstructor
public class ExpQuestions {

    private final AgentConfigService agentConfigService;
    private final ExpInterviewSessionRepository sessionRepository;
    private final ExpQuestionSetRepository setRepository;
    private final ExpQuestionRepository questionRepository;
    private final ExpPreInterviewReportRepository reportRepository;
    private final ExpKindReportRepository kindRepository;
    private final ExpPreInterviewReportAttachmentRepository reportFileRepository;
    private final ExpAttachmentRepository attachmentRepository;
    private final ExpGeneration generation;
    private final ExperiencedProperties props;
    private final ExpStore store;
    private final ExperiencedApplicantQueryMapper applicantQueryMapper;
    private final ExpInterviewReportRepository interviewReportRepository;
    private final ExpPreviousInterviews previousInterviews;

    /** 한 지원자 × 한 에이전트의 기본 묶음들. */
    private static final class Sets {
        ExpQuestionSet current;
        ExpQuestionSet latest;
        int manualRounds;
        ExpQuestionSet lastManual;
    }

    /** 한 지원자의 사전 리포트들. */
    public static final class Reports {
    public     ExpPreInterviewReport current;
    public     ExpPreInterviewReport latest;
        /** 화면에서 다시 만든(MANUAL) 것 가운데 가장 최근 줄. */
    public     ExpPreInterviewReport lastManual;
    }

    /** 한 지원자 × 한 에이전트의 면접 종류별 리포트들(2026-12-15). */
    private static final class Kinds {
        ExpKindReport current;
        ExpKindReport latest;
        /** 화면에서 사전 리포트만 다시 만든(MANUAL) 것 가운데 가장 최근 줄. */
        ExpKindReport lastManual;
    }

    /** 요청 하나 동안 한꺼번에 읽어 둔 것. */
    public final class Ctx {
        final ExpStore.Snapshot data;
        /** 면접 키(EIV…) → 그 면접의 방. 방을 연 적이 없으면 없다. */
        final Map<String, ExpInterviewSession> roomByKey = new HashMap<String, ExpInterviewSession>();
        private final Map<String, Sets> sets = new HashMap<String, Sets>();
        private final Map<String, Reports> reports = new HashMap<String, Reports>();
        /** 면접 종류별 리포트(2026-12-15): 지원자 ID + "\n" + 에이전트 ID → 그 줄들. */
        private final Map<String, Kinds> kinds = new HashMap<String, Kinds>();
        private final Map<String, Integer> counts = new HashMap<String, Integer>();
        /** 사전 리포트 ID → 그 리포트를 만들 때 남긴 첨부파일 줄. */
        private final Map<String, List<ExpPreInterviewReportAttachment>> reportFiles = new HashMap<String, List<ExpPreInterviewReportAttachment>>();
        /** 지원자 ID → 지금의 첨부파일. */
        private final Map<String, List<ExpAttachment>> files = new HashMap<String, List<ExpAttachment>>();
        private final Map<String, String> names = new HashMap<String, String>();
        private final Map<String, List<AgentConfigDtos.AgentDto>> kindsByType = new HashMap<String, List<AgentConfigDtos.AgentDto>>();
        /** 면접 키 → 그 면접의 AI 리포트가 아직 도는 중인가(끝난 기술면접을 HR면접이 기다리는지 볼 때만 읽는다). */
        private final Map<String, Boolean> reportRunning = new HashMap<String, Boolean>();
        private List<AgentConfigDtos.AgentDto> experienced;
        final String today = Times.today().toString();
        /** 읽어 둔 지원자(지원자 ID). null 이면 전부. */
        private final Set<String> scope;
        /**
         * 상태만 가르는가(목록이 전체 지원자의 건수를 셀 때). 그러면 사전 리포트와 첨부파일은 읽지 않는다:
         * 묶음의 status · locked · count · needsCheck 는 맞지만 missing · changed(리포트가 못 쓴 · 바뀐 첨부파일)는 비어 있으니 brief 를 만들지 않는다.
         */
        private final boolean statesOnly;

        /**
         * applicantIds: 읽을 지원자. null 이면 채용 전체(목록 · 일정 · 가져오기 · 한꺼번에 만들기),
         * 있으면 그 지원자의 면접자 · 면접 · 사전 리포트 · 질문 묶음 · 첨부파일만 읽는다.
         * interviewKeys: 그 지원자의 면접이 아니어도 함께 읽을 면접의 키(면접 하나를 볼 때 그 면접).
         */
        Ctx(ExpStore.Snapshot data, Collection<String> applicantIds, Collection<String> interviewKeys) {
            this(data, applicantIds, interviewKeys, false);
        }

        Ctx(ExpStore.Snapshot data, Collection<String> applicantIds, Collection<String> interviewKeys, boolean statesOnly) {
            this.statesOnly = statesOnly;
            this.data = data;
            this.scope = applicantIds == null ? null : new HashSet<String>(applicantIds);
            Set<String> keys = new HashSet<String>(interviewKeys);
            for (ObjectNode row : data.rows(ExpKinds.INTERVIEW)) {
                if (scope == null || scope.contains(s(row, "applicant_id"))) {
                    String key = s(row, "interview_key");
                    if (!key.isEmpty()) {
                        keys.add(key);
                    }
                }
            }
            if (keys.size() > Chunks.IN_LIMIT) {
                // 면접이 많으면 방을 한 번에 읽고 거른다(2026-12-07. 나눠 여러 번 읽지 않게)
                for (ExpInterviewSession room : sessionRepository.findByDeletedFalse()) {
                    if (keys.contains(room.getInterviewId())) {
                        roomByKey.put(room.getInterviewId(), room);
                    }
                }
            } else {
                for (List<String> chunk : Chunks.of(new ArrayList<String>(keys))) {
                    for (ExpInterviewSession room : sessionRepository.findByInterviewIdInAndDeletedFalse(chunk)) {
                        roomByKey.put(room.getInterviewId(), room);
                    }
                }
            }
            readGenerated();
        }

        /** 사전 리포트 · 기본 질문 묶음 · 질문 수 · 리포트가 쓴 첨부파일 · 지금의 첨부파일을 읽는다. */
        private void readGenerated() {
            List<ExpQuestionSet> allSets = new ArrayList<ExpQuestionSet>();
            List<ExpPreInterviewReport> allReports = new ArrayList<ExpPreInterviewReport>();
            List<ExpKindReport> allKinds = new ArrayList<ExpKindReport>();
            List<ExpAttachment> allFiles = new ArrayList<ExpAttachment>();
            // 지원자가 많으면(목록의 상태) 묶음을 한 번에 읽어 거르고 질문 수도 한 번에 센다(2026-12-07)
            boolean wide = scope == null || scope.size() > Chunks.IN_LIMIT;
            if (scope != null && wide && statesOnly) {
                for (ExpQuestionSet set : setRepository.findByDefaultQuestionSetIdIsNullAndDeletedFalse()) {
                    if (scope.contains(set.getApplicantNumber())) {
                        allSets.add(set);
                    }
                }
            } else if (scope == null) {
                allSets = setRepository.findByDefaultQuestionSetIdIsNullAndDeletedFalse();
                allReports = reportRepository.findByDeletedFalse();
                allKinds = kindRepository.findByDeletedFalse();
                allFiles = attachmentRepository.findByDeletedFalseOrderByApplicantNumberAscSequenceNumberAsc();
            } else {
                for (List<String> chunk : Chunks.of(new ArrayList<String>(scope))) {
                    for (ExpQuestionSet set : setRepository.findByApplicantNumberInAndDeletedFalse(chunk)) {
                        if (set.isDefaultSet()) {
                            allSets.add(set);
                        }
                    }
                    if (!statesOnly) {
                        allReports.addAll(reportRepository.findByApplicantNumberInAndDeletedFalse(chunk));
                        allKinds.addAll(kindRepository.findByApplicantNumberInAndDeletedFalse(chunk));
                    }
                }
                if (!statesOnly) {
                    for (String id : scope) {
                        allFiles.addAll(attachmentRepository.findByApplicantNumberAndDeletedFalseOrderBySequenceNumberAsc(id));
                    }
                }
            }
            List<String> currentIds = new ArrayList<String>();
            for (ExpQuestionSet set : allSets) {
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
                if (ExpQuestionSet.CAUSE_MANUAL.equals(set.getCreationCause())) {
                    of.manualRounds++;
                    if (of.lastManual == null
                            || later(set.getCreatedAt(), set.getId(), of.lastManual.getCreatedAt(), of.lastManual.getId())) {
                        of.lastManual = set;
                    }
                }
            }
            List<String> reportIds = new ArrayList<String>();
            for (ExpPreInterviewReport report : allReports) {
                Reports of = reports.get(report.getApplicantNumber());
                if (of == null) {
                    of = new Reports();
                    reports.put(report.getApplicantNumber(), of);
                }
                if (report.isCurrent()) {
                    of.current = report;
                }
                if (of.latest == null || later(report.getCreatedAt(), report.getId(), of.latest.getCreatedAt(), of.latest.getId())) {
                    of.latest = report;
                }
                if (ExpQuestionSet.CAUSE_MANUAL.equals(report.getCreationCause()) && (of.lastManual == null
                        || later(report.getCreatedAt(), report.getId(), of.lastManual.getCreatedAt(), of.lastManual.getId()))) {
                    of.lastManual = report;
                }
                reportIds.add(report.getId());
            }
            for (ExpKindReport k : allKinds) {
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
                if (ExpQuestionSet.CAUSE_MANUAL.equals(k.getCreationCause())
                        && (of.lastManual == null || later(k.getCreatedAt(), k.getId(), of.lastManual.getCreatedAt(), of.lastManual.getId()))) {
                    of.lastManual = k;
                }
            }
            if (wide) {
                for (ExpSetCountRow row : applicantQueryMapper.countMainsOfCurrentSets()) {
                    counts.put(row.getQuestionSetId(), Integer.valueOf(row.getQuestionCount().intValue()));
                }
            } else {
                for (List<String> chunk : Chunks.of(currentIds)) {
                    for (Object[] row : questionRepository.countMains(chunk)) {
                        counts.put((String) row[0], Integer.valueOf(((Number) row[1]).intValue()));
                    }
                }
            }
            for (List<String> chunk : Chunks.of(reportIds)) {
                for (ExpPreInterviewReportAttachment row : reportFileRepository.findByPreInterviewReportIdInAndDeletedFalse(chunk)) {
                    List<ExpPreInterviewReportAttachment> list = reportFiles.get(row.getPreInterviewReportId());
                    if (list == null) {
                        list = new ArrayList<ExpPreInterviewReportAttachment>();
                        reportFiles.put(row.getPreInterviewReportId(), list);
                    }
                    list.add(row);
                }
            }
            for (ExpAttachment a : allFiles) {
                List<ExpAttachment> list = files.get(a.getApplicantNumber());
                if (list == null) {
                    list = new ArrayList<ExpAttachment>();
                    files.put(a.getApplicantNumber(), list);
                }
                list.add(a);
            }
        }

        /** 그 지원자의 사전 리포트(지금 쓰는 줄 · 가장 최근 줄). 없으면 빈 것. */
        public Reports reportsOf(String applicantId) {
            Reports of = reports.get(applicantId);
            return of == null ? new Reports() : of;
        }

        /** 지금 쓰는 사전 리포트의 내용(요약과 excluded). 없으면 null. */
        public JsonNode reportContent(String applicantId) {
            Reports of = reports.get(applicantId);
            return of == null || of.current == null ? null : of.current.getContent();
        }

        /** 그 지원자의 지금 첨부파일(순번 순). */
        List<ExpAttachment> filesOf(String applicantId) {
            List<ExpAttachment> list = files.get(applicantId);
            return list == null ? Collections.<ExpAttachment>emptyList() : list;
        }

        /** 그 사전 리포트를 만들 때 남긴 첨부파일 줄. */
        List<ExpPreInterviewReportAttachment> reportFilesOf(String reportId) {
            List<ExpPreInterviewReportAttachment> list = reportId == null ? null : reportFiles.get(reportId);
            return list == null ? Collections.<ExpPreInterviewReportAttachment>emptyList() : list;
        }

        /** 그 사전 리포트가 못 쓴 첨부파일의 이름(추출 실패 · 글자 적음 · 받기 실패). */
        public List<String> missingOf(String reportId) {
            List<String> out = new ArrayList<String>();
            for (ExpPreInterviewReportAttachment row : reportFilesOf(reportId)) {
                if (!ExpPreInterviewReportAttachment.USED.equals(row.getUsageStatus())) {
                    out.add(row.getFileName());
                }
            }
            return out;
        }

        /** 그 사전 리포트를 만든 뒤에 추출 결과가 바뀐(또는 그때 없던) 첨부파일의 이름. 받는 중 · 추출 중인 파일은 세지 않는다. */
        public List<String> changedSince(String applicantId, String reportId) {
            List<String> out = new ArrayList<String>();
            if (reportId == null || !reportFiles.containsKey(reportId) && filesOf(applicantId).isEmpty()) {
                return out;
            }
            Map<String, ExpPreInterviewReportAttachment> used = new HashMap<String, ExpPreInterviewReportAttachment>();
            for (ExpPreInterviewReportAttachment row : reportFilesOf(reportId)) {
                used.put(row.getAttachmentId(), row);
            }
            for (ExpAttachment a : filesOf(applicantId)) {
                String usage = ExpGeneration.usageOf(a);
                if (usage == null) {
                    continue;
                }
                ExpPreInterviewReportAttachment row = used.get(a.getId());
                boolean same = row != null && usage.equals(row.getUsageStatus())
                        && (!ExpPreInterviewReportAttachment.USED.equals(usage) || a.usedRound().equals(row.getUsedExtractionRound()));
                if (!same) {
                    out.add(a.getFileName());
                }
            }
            return out;
        }

        /** 사번 → 이름(요청 하나 동안 한 번만 찾는다). */
        public String nameOf(String employeeNo) {
            if (employeeNo == null) {
                return "";
            }
            String name = names.get(employeeNo);
            if (name == null) {
                name = store.nameOf(employeeNo);
                names.put(employeeNo, name);
            }
            return name;
        }

        /** 채용 전체를 읽은 것인가. 일정 전체의 줄을 만들 때는 전체를 읽은 것이어야 한다. */
        public boolean all() {
            return scope == null;
        }

        /** 그 면접의 방(면접 키로). 없으면 null. */
        public ExpInterviewSession roomOf(String interviewKey) {
            return interviewKey == null || interviewKey.isEmpty() ? null : roomByKey.get(interviewKey);
        }

        /** 경력의 면접 종류 전부(쓰지 않는 것 포함). */
        public List<AgentConfigDtos.AgentDto> experienced() {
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

        /** 그 지원자 유형이 쓰는 에이전트 유형({@link ExpTypes#agentType}) · 그 면접 종류 코드의 에이전트(쓰지 않는 것 포함). 없으면 null. */
        AgentConfigDtos.AgentDto agentOf(String typeCode, String interviewType) {
            String agentType = ExpTypes.agentType(typeCode);
            for (AgentConfigDtos.AgentDto a : experienced()) {
                if (agentType.equals(a.getApplicantType()) && interviewType.equals(a.getInterviewType())) {
                    return a;
                }
            }
            return null;
        }

        /** 그 유형에서 질문을 만드는 면접 종류(사용 여부가 Y이거나 이미 만든 질문이 있는 것, 순서대로. AgentDto.isShown). */
        List<AgentConfigDtos.AgentDto> kindsFor(String applicantTypeCode) {
            // 지원자의 유형(넷 · 유형 없음)을 에이전트 유형(둘)으로 바꿔 찾는다(2026-12-29)
            String typeCode = ExpTypes.agentType(applicantTypeCode);
            List<AgentConfigDtos.AgentDto> list = kindsByType.get(typeCode);
            if (list == null) {
                list = new ArrayList<AgentConfigDtos.AgentDto>();
                for (AgentConfigDtos.AgentDto a : experienced()) {
                    if (typeCode.equals(a.getApplicantType()) && a.isShown()) {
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
        public List<QSet> setsOf(ObjectNode applicantRow) {
            String id = s(applicantRow, "applicant_id");
            List<QSet> sets = new ArrayList<QSet>();
            for (AgentConfigDtos.AgentDto a : kindsFor(s(applicantRow, "applicant_type"))) {
                sets.add(openIfEmptyToday(set(id, a)));
            }
            return sets;
        }

        /**
         * 면접일이 오늘인데 질문이 하나도 없으면(만들기 전이거나 만들다 실패했다) 잠그지 않는다(2026-11-30 사용자 결정. 신입과 같은 규칙).
         * 면접을 이미 시작했거나 지원자의 마지막 면접일이 지났으면 그대로 잠근다. 질문이 하나라도 있으면 그대로 잠근다.
         */
        private QSet openIfEmptyToday(QSet set) {
            if (set.waitingFor != null) {
                // 기술면접을 기다리는 HR면접: "지금 만들어 주세요"를 적지 않는다(2026-12-21)
                return set;
            }
            boolean none = "NONE".equals(set.status);
            boolean empty = none || ("FAILED".equals(set.status) && set.count == 0);
            // 2026-12-16: 면접일 당일은 잠기지 않는다(다음 날부터 잠근다). 오늘이 면접일인데 질문이 없으면 까닭만 적는다
            if (!set.locked && empty && set.type != null && today.equals(set.interviewDate)) {
                set.reason = (none ? "" : set.reason + " ") + "오늘이 면접일인데 질문이 없습니다. 지금 만들어 주세요.";
                return set;
            }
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

        /**
         * 그 면접 종류(HR면접)가 기다리는 면접 종류의 코드(지금은 "TECH"). 기다리지 않으면 null(2026-12-21. API 명세 11.3).
         * 기다리는 때: 그 지원자에게 짝이 맞은(MATCHED) 기술면접 일정이 있고, HR면접 일정이 없거나 기술면접보다 뒤이고,
         * 기술면접을 시작하지 않았으면 예정한 끝 시각({@link #scheduledEnd})이 지나지 않았을 때, 진행 중이면 늘,
         * 끝났으면 그 AI 리포트 작업이 끝날 때까지(성공 · 끝내 실패) 기다린다.
         * 질문이 아직 없는(NONE) 묶음에만 부른다. 설정(app.experienced.hr-after-job)을 끄면 늘 null 이다.
         */
        private String waitingFor(String applicantId, AgentConfigDtos.AgentDto a) {
            if (!previousInterviews.applies(a.getInterviewType())) {
                return null;
            }
            ObjectNode job = data.interviewRow(applicantId, ExpPreviousInterviews.PREVIOUS_KIND);
            if (job == null || !ExpInterviewSchedule.MATCHED.equals(s(job, "match_status"))) {
                return null;
            }
            LocalDateTime jobStart = ExpViews.at(s(job, "interview_date"), s(job, "start_time"));
            ObjectNode mine = data.interviewRow(applicantId, a.getInterviewType());
            if (mine != null && ExpInterviewSchedule.MATCHED.equals(s(mine, "match_status"))) {
                LocalDateTime myStart = ExpViews.at(s(mine, "interview_date"), s(mine, "start_time"));
                if (jobStart == null || myStart == null || !myStart.isAfter(jobStart)) {
                    // HR면접이 먼저다(또는 같은 때다)
                    return null;
                }
            }
            String jobKey = s(job, "interview_key");
            ExpInterviewSession room = roomOf(jobKey);
            if (room != null && ExpInterviewSession.ENDED.equals(room.getSessionStatus())) {
                // 끝났다: AI 리포트 작업이 끝날 때까지(성공 · 끝내 실패) 기다린다. 리포트를 만들지 않는 면접(SKIPPED)이면 기다리지 않는다
                return reportRunning(jobKey) ? ExpPreviousInterviews.PREVIOUS_KIND : null;
            }
            if (room != null && ExpInterviewSession.LIVE.equals(room.getSessionStatus())) {
                // 진행 중이다: 예정한 끝 시각이 지났어도 기다린다(끝나면 리포트 작업이 생긴다)
                return ExpPreviousInterviews.PREVIOUS_KIND;
            }
            LocalDateTime end = scheduledEnd(s(job, "interview_date"), s(job, "start_time"), s(job, "end_time"));
            return end != null && Times.now().isBefore(end) ? ExpPreviousInterviews.PREVIOUS_KIND : null;
        }

        /** 그 면접의 AI 리포트가 아직 도는 중인가(기다림 · 만드는 중 · 다시 시도 기다림). 줄이 없거나 끝났으면(성공 · 실패 · 만들지 않음) false. */
        private boolean reportRunning(String interviewKey) {
            Boolean running = reportRunning.get(interviewKey);
            if (running == null) {
                ExpInterviewReport r = interviewReportRepository.findById(interviewKey).orElse(null);
                running = Boolean.valueOf(r != null && !r.isDeleted() && (ExpInterviewReport.PENDING.equals(r.getReportStatus())
                        || ExpInterviewReport.RUNNING.equals(r.getReportStatus()) || ExpInterviewReport.RETRY.equals(r.getReportStatus())));
                reportRunning.put(interviewKey, running);
            }
            return running.booleanValue();
        }

        private QSet set(String applicantId, AgentConfigDtos.AgentDto a) {
            QSet set = new QSet();
            set.applicantId = applicantId;
            set.agent = a;
            set.kindOff = !a.isEnabled();
            set.target = a.getMaxQuestions();
            set.maxFollowUps = a.getMaxFollowUps();
            set.maxAttempts = props.getGeneration().getMaxAttempts();
            set.type = interviewType(a.getInterviewType());
            if (scope != null && !scope.contains(applicantId)) {
                // 읽어 두지 않은 지원자를 "만들기 전"으로 잘못 보여 주지 않게 막는다
                throw new IllegalStateException("이 지원자는 읽어 두지 않았습니다: " + applicantId);
            }
            boolean closed = data.closed(applicantId);
            ObjectNode schedule = data.interviewRow(applicantId, a.getInterviewType());
            set.interviewKey = schedule == null ? null : s(schedule, "interview_key");
            set.room = roomOf(set.interviewKey);
            // 질문은 맞춘(MATCHED) 일정이 그 에이전트를 가리킬 때만 만든다
            set.matched = schedule != null && ExpInterviewSchedule.MATCHED.equals(s(schedule, "match_status"))
                    && a.getId().equals(s(schedule, "agent_id"));
            if (schedule == null) {
                set.locked = closed;
            } else {
                set.interviewDate = s(schedule, "interview_date").isEmpty() ? null : s(schedule, "interview_date");
                boolean started = started(set.room);
                // 2026-12-16(사용자 결정): 면접일 당일에는 다시 만들 수 있다. 면접일 다음 날부터 잠근다. 면접을 시작했으면 당일이어도 잠근다(그대로)
                set.locked = closed || started || (set.interviewDate != null && set.interviewDate.compareTo(today) < 0);
                set.lockedByDateOnly = !closed && !started;
            }
            Kinds kind = kinds.get(applicantId + "\n" + a.getId());
            if (kind != null) {
                set.kindCurrent = kind.current;
                set.kindLatest = kind.latest;
                set.kindLastManual = kind.lastManual;
            }
            if (set.type == null) {
                set.status = "FAILED";
                set.reason = "맞는 면접 종류가 없습니다(면접 종류 코드 " + a.getInterviewType()
                        + "). 지금은 코드가 TECH · HR 인 면접 종류만 질문을 만들 수 있습니다.";
                return set;
            }
            Sets of = sets.get(applicantId + "\n" + a.getId());
            if (of == null || of.latest == null) {
                // 2026-12-17: 면접 일정이 없어도 질문을 만든다(지원자 정보를 받으면 면접 종류마다 미리 만든다). 앞에는 일정이 없으면 SKIPPED 였다
                // 쓰지 않는 면접 종류는 만들지 않는다(SKIPPED)
                set.status = set.kindOff ? "SKIPPED" : "NONE";
                set.reason = set.kindOff ? "면접 종류를 사용하지 않아 질문을 만들지 않습니다." : "아직 이 지원자의 질문을 만들지 않았습니다.";
                if (!set.kindOff) {
                    set.waitingFor = waitingFor(applicantId, a);
                    if (set.waitingFor != null) {
                        set.reason = "기술면접이 끝난 뒤에 기술면접의 AI 리포트를 보고 만듭니다.";
                    }
                }
                return set;
            }
            ExpQuestionSet latest = of.latest;
            ExpQuestionSet current = of.current;
            set.current = current;
            set.latest = latest;
            set.round = of.manualRounds;
            if (of.lastManual != null) {
                set.regeneratedBy = nameOf(of.lastManual.getCreatedBy());
            }
            set.attempts = latest.getAttemptCount().intValue();
            set.lastAttemptedAt = ExpViews.iso(latest.getLastAttemptedAt());
            set.nextRetryAt = ExpViews.iso(latest.getNextAttemptAt());
            if (current != null) {
                Integer c = counts.get(current.getId());
                set.count = c == null ? 0 : c.intValue();
                set.target = current.getTargetQuestionCount().intValue();
                set.generatedAt = ExpViews.iso(current.getGeneratedAt());
                set.missing = missingOf(current.getPreInterviewReportId());
                set.changed = changedSince(applicantId, current.getPreInterviewReportId());
            }
            String result = latest.getGenerationResult();
            if (ExpQuestionSet.RUNNING.equals(result) && ExpQuestionSet.SCOPE_SELECTED.equals(latest.getRegenerationScope()) && current != null) {
                // 고른 질문만 다시 만드는 중: 지금 쓰는 질문을 그대로 보여 준다(2026-12-09. 끝나면 새 묶음이 지금 쓰는 것이 된다)
                set.partialRunning = true;
                set.status = current.getGenerationResult();
                set.reason = current.getFailureReason() == null ? "" : current.getFailureReason();
            } else if (ExpQuestionSet.RUNNING.equals(result)) {
                set.status = "RUNNING";
            } else if (ExpQuestionSet.RETRY.equals(result)) {
                set.status = "RETRY";
                set.reason = set.attempts + "번 시도했지만 만들지 못했습니다. 잠시 뒤에 다시 시도합니다(" + (set.attempts + 1) + " / " + set.maxAttempts
                        + "번째)." + (latest.getFailureReason() == null ? "" : " (" + latest.getFailureReason() + ")");
            } else if (ExpQuestionSet.FAILED.equals(result)) {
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

    /** 예정한 끝 시각: 끝 시각 칸이 있으면(시작보다 늦을 때만) 그 시각, 없으면 면접일의 끝(다음 날 0시). 면접일을 읽을 수 없으면 null. */
    static LocalDateTime scheduledEnd(String date, String startTime, String endTime) {
        LocalDateTime start = ExpViews.at(date, startTime);
        LocalDateTime end = ExpViews.at(date, endTime);
        if (end != null && (start == null || end.isAfter(start))) {
            return end;
        }
        try {
            return java.time.LocalDate.parse(date).plusDays(1).atStartOfDay();
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** 면접 방을 시작했는가(진행 중이거나 끝났다). */
    static boolean started(ExpInterviewSession room) {
        return room != null && (ExpInterviewSession.LIVE.equals(room.getSessionStatus()) || ExpInterviewSession.ENDED.equals(room.getSessionStatus()));
    }

    private static boolean later(LocalDateTime at, String id, LocalDateTime thanAt, String thanId) {
        int c = at.compareTo(thanAt);
        return c != 0 ? c > 0 : id.compareTo(thanId) > 0;
    }

    /** 지원자 한 명 × 면접 종류 하나의 결과. */
    public static final class QSet {
        String applicantId;
    public     AgentConfigDtos.AgentDto agent;
        /** Agent 로 보내는 면접 유형. 면접 종류의 코드가 TECH · HR 이 아니면 null(질문을 만들 수 없다). */
        InterviewType type;
        /** 그 면접 종류의 면접 키(EIV…. 일정이 없으면 null). */
    public     String interviewKey;
        /** 그 면접의 방(잠금을 볼 때 쓴다). 없으면 null. */
        ExpInterviewSession room;
        /** 지금 쓰는 묶음(화면에 보이는 질문). 없으면 null. */
    public     ExpQuestionSet current;
        /** 가장 최근 묶음(상태). 없으면 null. */
        ExpQuestionSet latest;
        /** 이 면접 종류에 맞춘 면접 일정이 있는가(화면에 일정을 보일 때 쓴다. 2026-12-17 부터 질문은 일정이 없어도 만든다). */
    public     boolean matched;
    public     String status;
    public     String reason = "";
    public     int count;
        int target;
        int maxFollowUps;
    public     boolean locked;
        /** 잠긴 까닭이 면접일뿐인가(면접을 시작하지 않았고 지원자의 마지막 면접일도 지나지 않았다). */
        boolean lockedByDateOnly;
        public     boolean kindOff;
    public     String interviewDate;
    public     String generatedAt;
    public     int round;
    public     String regeneratedBy = "";
        int attempts;
        int maxAttempts;
        String lastAttemptedAt;
        String nextRetryAt;
        boolean showingPrevious;
        /** 고른 질문만 다시 만드는 중(2026-12-09): 지금 쓰는 질문은 그대로 보이고 status 도 그 질문의 결과다. */
        boolean partialRunning;
        /** 면접 종류별 리포트(2026-12-15): 지금 쓰는 줄 · 가장 최근 줄 · 화면에서 다시 만든 가장 최근 줄. 없으면 null. */
    public     ExpKindReport kindCurrent;
    public     ExpKindReport kindLatest;
    public     ExpKindReport kindLastManual;
        /** 기다리는 면접 종류의 코드(2026-12-21. 지금은 "TECH": HR면접이 기술면접을 기다린다). 기다리지 않으면 null. 기다리는 동안 status 는 NONE 이다. */
    public     String waitingFor;
        /** 질문에 쓴 사전 리포트가 못 쓴 첨부파일의 이름. */
        List<String> missing = new ArrayList<String>();
        /** 질문에 쓴 사전 리포트를 만든 뒤에 추출 결과가 바뀐 첨부파일의 이름. */
        List<String> changed = new ArrayList<String>();

        /** 만드는 중이거나 다시 시도를 기다리는가(새로 만들기를 받지 않는다). */
        public boolean inFlight() {
            return "RUNNING".equals(status) || "RETRY".equals(status) || partialRunning;
        }

        /**
         * 확인이 필요한가: 정상이 아니고(개수 부족 · 대체 질문 · 실패 · 만들기 전) 잠기지 않았고 쓰는 면접 종류다.
         * 기술면접을 기다리는 HR면접은 "만들기 전"으로 세지 않는다(2026-12-21. 한꺼번에 만들기도 접수하지 않는다).
         */
        public boolean needsCheck() {
            return !locked && !kindOff && waitingFor == null && ("SHORT".equals(status) || "FALLBACK".equals(status)
                    || "FAILED".equals(status) || "NONE".equals(status));
        }

        /** 다시 만들 수 있는 면접 종류인가(코드가 기존 면접 유형과 맞고, 쓰는 면접 종류다). 면접 일정은 없어도 된다(2026-12-17). */
        public boolean generatable() {
            return type != null && !kindOff;
        }

        private void putState(ObjectNode o) {
            o.put("attempts", attempts);
            o.put("maxAttempts", maxAttempts);
            o.put("nextRetryAt", nextRetryAt);
            o.put("showingPrevious", showingPrevious);
            // 경력은 "다시 만들 것" 표시를 두지 않는다: 첨부파일을 다시 추출하면 바로 다시 만든다
            o.put("needsRegeneration", false);
            o.putNull("regenerationCause");
            ArrayNode ms = o.putArray("missingAttachments");
            for (String name : missing) {
                ms.add(name);
            }
            ArrayNode cs = o.putArray("changedAttachments");
            for (String name : changed) {
                cs.add(name);
            }
        }

        /** 목록 한 줄에 붙이는 요약(질문 문장은 뺀다). */
        public ObjectNode brief() {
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
            // 기다리는 면접 종류의 코드("TECH" 또는 null. 2026-12-21. API 명세 11.3)
            o.put("waitingFor", waitingFor);
            putState(o);
            return o;
        }
    }

    /** 채용 전체를 읽는다(목록 · 일정 · 가져오기 · 한꺼번에 만들기). */
    public Ctx context(ExpStore.Snapshot data) {
        return new Ctx(data, null, Collections.<String>emptyList());
    }

    /** 그 지원자들의 것만 읽는다(지원자 한 명의 팝업 · 다시 만들기). 다른 지원자의 setsOf 는 부를 수 없다. */
    public Ctx context(ExpStore.Snapshot data, Collection<String> applicantIds) {
        return new Ctx(data, applicantIds, Collections.<String>emptyList());
    }

    /**
     * 그 지원자들의 상태만 가른다(목록이 전체 지원자의 건수를 셀 때. 2026-12-06). 사전 리포트와 첨부파일을 읽지 않아 가볍다.
     * setsOf 로 얻은 묶음에서 status · locked · needsCheck · inFlight 만 쓴다(brief 는 만들지 않는다).
     */
    public Ctx stateContext(ExpStore.Snapshot data, Collection<String> applicantIds) {
        return new Ctx(data, applicantIds, Collections.<String>emptyList(), true);
    }

    /** 그 지원자들의 것과 그 면접들만 읽는다(면접 하나를 볼 때. 면접 키). */
    public Ctx context(ExpStore.Snapshot data, Collection<String> applicantIds, Collection<String> interviewKeys) {
        return new Ctx(data, applicantIds, interviewKeys);
    }

    /** 경력의 면접 종류 코드(TECH · HR)를 Agent 가 아는 면접 유형으로. 그 밖의 코드(신입의 JOB · PERSONALITY 포함)는 null. */
    public static InterviewType interviewType(String code) {
        return InterviewType.TECH.equals(code) ? InterviewType.JOB : InterviewType.HR.equals(code) ? InterviewType.PERSONALITY : null;
    }

    /** 지원자 한 명의 상태: RUNNING(만드는 중 · 다시 시도 기다림인 것이 있다) · CHECK(확인이 필요한 것이 있다) · OK */
    public static String stateOf(List<QSet> sets) {
        boolean check = false;
        for (QSet s : sets) {
            if (s.inFlight()) {
                return "RUNNING";
            }
            check = check || s.needsCheck();
        }
        return check ? "CHECK" : "OK";
    }

    public static ObjectNode agentBrief(AgentConfigDtos.AgentDto a) {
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

    /** 팝업의 면접 종류 한 칸: 요약에 에이전트, 질문 문장, 예상 꼬리 질문을 더한다. 질문은 지금 쓰는 묶음의 것이다(다시 만드는 동안에도 보인다). */
    public ObjectNode detail(QSet set) {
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
        // 그 면접 종류의 리포트(요약 + 확인할 점. 2026-12-15. API 명세 11.2)
        o.set("kindSummary", kindSummary(set));
        o.set("questions", set.current == null ? Json.array() : questions(set.current.getId()));
        o.put("status", set.status);
        if (set.kindOff) {
            o.put("kindOff", true);
        }
        set.putState(o);
        o.put("lastAttemptedAt", set.lastAttemptedAt);
        // 그 에이전트의 기본 페르소나: 만들 때 쓰는 페르소나는 쓰는 것 가운데 맨 앞의 것이다. 여기서는 주지 않는다
        o.putNull("defaultPersona");
        o.put("check", set.needsCheck());
        // HR면접은 기술면접 뒤에 만든다(2026-12-21. API 명세 11.3): 기다리는 면접 종류와, 끝난 기술면접 AI 리포트의 요약(지금의 값)
        o.put("waitingFor", set.waitingFor);
        o.set("previousInterview", previousInterview(set));
        return o;
    }

    /**
     * 그 면접 종류가 보는 앞 면접(HR면접이면 그 지원자의 끝난 기술면접)의 AI 리포트 요약(API 명세 11.3 previousInterview). 없으면 null 노드.
     */
    public JsonNode previousInterview(QSet set) {
        return previousInterviews.viewOf(set.applicantId, set.agent.getInterviewType());
    }

    /**
     * 면접 종류별 리포트(2026-12-15. API 명세 11.2 · 10.2): { status, generatedAt, reason, items[{ questionTypeName, summary, sources, checkPoint }] }.
     * status 는 가장 최근 줄의 것(없으면 NONE), items 는 지금 쓰는 줄의 칸(질문 유형의 순서).
     */
    public ObjectNode kindSummary(QSet set) {
        ObjectNode o = Json.object();
        ExpKindReport latest = set.kindLatest;
        ExpKindReport current = set.kindCurrent;
        String status = latest == null ? "NONE" : latest.getGenerationStatus();
        o.put("status", status);
        o.put("generatedAt", current == null ? null : ExpViews.iso(current.getGeneratedAt()));
        o.put("reason", latest == null || latest.getFailureReason() == null || ExpPreInterviewReport.SUCCEEDED.equals(status) ? ""
                : latest.getFailureReason());
        // 그 면접 종류에서 볼 학력 · 경력 요약(2026-12-15. 없으면 null: 화면은 brief 의 학력 · 경력을 보인다)
        if (current == null || current.getCareerSummary() == null || !current.getCareerSummary().isObject()) {
            o.putNull("career");
        } else {
            o.set("career", current.getCareerSummary().deepCopy());
        }
        ArrayNode items = o.putArray("items");
        if (current != null) {
            for (ExpCheckPoint row : ExpCheckPoint.of(current)) {
                ObjectNode x = items.addObject();
                x.put("questionTypeName", row.getQuestionTypeName());
                x.put("summary", row.getSummary());
                ArrayNode sources = x.putArray("sources");
                for (String source : row.getSources()) {
                    sources.add(source);
                }
                x.set("checkPoint", checkPoint(row));
            }
        }
        // 2026-12-24 새 Agent 의 리포트: 핵심 이력과 검증해야 할 내용(저장한 모양 그대로). 앞에 만든 줄이면 둘 다 빈 배열이다
        ArrayNode careers = o.putArray("keyCareers");
        ArrayNode verifications = o.putArray("verificationItems");
        if (current != null && current.getCareerSummary() != null && current.getCareerSummary().isArray()) {
            careers.addAll((ArrayNode) current.getCareerSummary());
        }
        for (JsonNode c : current == null || current.getCheckPoints() == null ? Json.array() : current.getCheckPoints()) {
            if (c.has("issue")) {
                verifications.add(c);
            }
        }
        return o;
    }

    /** 확인할 점 { title, detail }. 없으면(칸이 없거나 확인할 점을 만들지 못했으면) null 노드. */
    private static JsonNode checkPoint(ExpCheckPoint row) {
        if (row == null || row.getTitle() == null) {
            return Json.object().nullNode();
        }
        ObjectNode c = Json.object();
        c.put("title", row.getTitle());
        c.put("detail", row.getContent());
        return c;
    }

    /**
     * 지원자 팝업의 면접 종류마다 페르소나 칩(2026-12-15. API 명세 11.2 "페르소나 질문". 신입 10.2 와 같다): personas[{ id, name, tone, state }],
     * personaId 를 주면 questions 를 그 페르소나의 지금 쓰는 묶음으로 바꾼다(없으면 빈 배열과 note). personaStale: 지금 기본 질문이 아닌 앞 기본 질문으로 만든 것.
     */
    public void putPersonas(ObjectNode detail, String applicantId, List<QSet> sets, List<com.interview.persona.entity.Persona> enabled, String personaId) {
        JsonNode interviews = detail.path("interviews");
        if (!interviews.isArray()) {
            return;
        }
        List<ExpQuestionSet> personaSets = new ArrayList<ExpQuestionSet>();
        for (ExpQuestionSet s : setRepository.findByApplicantNumberInAndDeletedFalse(Collections.singletonList(applicantId))) {
            if (s.isPersonaSet()) {
                personaSets.add(s);
            }
        }
        for (JsonNode node : interviews) {
            ObjectNode o = (ObjectNode) node;
            QSet set = null;
            for (QSet candidate : sets) {
                if (candidate.agent != null && candidate.agent.getInterviewType().equals(o.path("interviewType").asText())) {
                    set = candidate;
                }
            }
            ExpQuestionSet base = set == null || set.kindOff ? null : set.current;
            ArrayNode chips = o.putArray("personas");
            o.put("personaId", personaId);
            o.put("personaStale", false);
            o.put("note", "");
            Map<String, String> states = new HashMap<String, String>();
            Map<String, ExpQuestionSet> currents = new HashMap<String, ExpQuestionSet>();
            if (base != null) {
                for (com.interview.persona.entity.Persona p : enabled) {
                    ExpQuestionSet latest = null;
                    for (ExpQuestionSet s : personaSets) {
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
                            : ExpQuestionSet.FAILED.equals(latest.getGenerationResult()) ? "FAILED" : latest.isCurrent() ? "READY" : "NONE";
                    states.put(p.getId(), state);
                    ObjectNode chip = com.interview.persona.service.PersonaParts.brief(p);
                    chip.put("state", state);
                    chips.add(chip);
                }
            }
            if (personaId == null) {
                continue;
            }
            ExpQuestionSet mine = currents.get(personaId);
            if (mine != null) {
                o.set("questions", questions(mine.getId()));
                o.put("personaStale", !mine.getDefaultQuestionSetId().equals(base.getId()));
            } else {
                o.set("questions", Json.array());
                String state = states.get(personaId);
                o.put("note", base == null ? "아직 기본 질문이 없습니다." : "RUNNING".equals(state) ? "이 질문 스타일의 질문을 만드는 중입니다."
                        : "FAILED".equals(state) ? "이 질문 스타일의 질문을 만들지 못했습니다." : "이 질문 스타일의 질문은 아직 만들지 않았습니다.");
            }
        }
    }

    /**
     * 그 묶음의 준비된 질문과 질문마다의 예상 꼬리 질문(순서대로).
     * typeName 은 만든 때의 질문 유형 이름, priority 는 그 유형의 우선순위(모르면 순서), basis 는 참고한 지원자 정보다.
     */
    public ArrayNode questions(String questionSetId) {
        List<ExpQuestion> all = new ArrayList<ExpQuestion>(
                questionRepository.findByQuestionSetIdInAndDeletedFalse(Collections.singletonList(questionSetId)));
        Collections.sort(all, new Comparator<ExpQuestion>() {
            @Override
            public int compare(ExpQuestion x, ExpQuestion y) {
                return Integer.compare(x.getSequenceNumber().intValue(), y.getSequenceNumber().intValue());
            }
        });
        Map<String, List<String>> followUps = new LinkedHashMap<String, List<String>>();
        // 예상 꼬리질문마다 옮겨 적지 않은(새로 만든) 것인가(2026-12-09. followRegenerated)
        Map<String, List<Boolean>> followNew = new LinkedHashMap<String, List<Boolean>>();
        // 고른 질문만 다시 만든 묶음(옮겨 적은 줄이 있다)이면 새로 만든 질문에 regenerated(2026-12-06. API 명세 12.1)
        boolean partly = false;
        for (ExpQuestion q : all) {
            partly = partly || q.getCopiedFromQuestionId() != null;
        }
        for (ExpQuestion q : all) {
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
        // 질문마다의 바탕 확인할 점: 묶음의 면접 종류별 리포트에서 질문 유형이 같은 칸(2026-12-15. 대체 질문은 없다)
        List<ExpCheckPoint> checks = new ArrayList<ExpCheckPoint>();
        ExpQuestionSet owner = setRepository.findById(questionSetId).orElse(null);
        if (owner != null && owner.getKindReportId() != null) {
            checks = ExpCheckPoint.of(kindRepository.findById(owner.getKindReportId()).orElse(null));
        }
        ArrayNode out = Json.array();
        int order = 0;
        for (ExpQuestion q : all) {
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
            // 참고한 지원자 정보: AI 가 주지 않아 늘 빈 목록이다(2026-12-15 칸을 지웠다. 근거는 확인할 점의 sources)
            item.putArray("basis");
            item.put("fallback", q.isFallback());
            item.set("checkPoint", checkPoint(q.isFallback() ? null : ExpCheckPoint.find(checks, q.getQuestionTypeId())));
            // 첫 질문 지수 · 예상 답변 유형 · 평가 가이드(2026-12-15. 없으면 null · [])
            if (q.getFirstQuestionScore() == null) {
                item.putNull("firstScore");
            } else {
                item.put("firstScore", q.getFirstQuestionScore().intValue());
            }
            ArrayNode answerTypes = item.putArray("answerTypes");
            for (String line : TextLines.split(q.getExpectedAnswerTypes())) {
                answerTypes.add(line);
            }
            ArrayNode guide = item.putArray("guide");
            for (String line : TextLines.split(q.getEvaluationGuide())) {
                guide.add(line);
            }
            // 선정 근거(2026-12-24. 새 Agent 가 만든 질문만. 없으면 null)
            item.put("rationale", q.getRationale());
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

    /** 관리자가 기본 질문 묶음에서 고른 질문만 다시 만든다(요청 안에서. 2026-12-06). 돌려주는 값: 끝난 묶음. */
    public ExpQuestionSet regenerateSelected(QSet set, String who, java.util.Set<String> selected) {
        return generation.regenerateSelectedDefault(set.applicantId, set.agent, who, set.current.getId(), selected);
    }

    /** 그 묶음의 질문 ID(예상 꼬리 질문 빼고). */
    /**
     * 고른 것이 그 묶음에 있는가(2026-12-09): 질문은 질문 ID, 예상 꼬리질문은 "질문 ID#f순번(0부터)". 하나라도 없으면 false.
     */
    public boolean validPicks(String questionSetId, java.util.Set<String> picked) {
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

    /**
     * 질문(과 필요하면 사전 리포트) 만들기를 시작한다(요청 스레드에서 Agent 를 부르지 않는다. {@link ExpGeneration}).
     * who: 누른 사람의 사번(작업이면 SYSTEM), cause: FIRST · ATTACHMENT_CHANGED · MANUAL · PREVIOUS_INTERVIEW.
     * 만드는 중 · 다시 시도 기다림인지, 맞춘 일정이 있는지는 부르는 쪽이 먼저 본다({@link QSet#inFlight}, {@link QSet#generatable}).
     */
    /** 사전 리포트만 다시 만들기를 시작한다(2026-12-09. 질문은 그대로). */
    public void submitReport(String applicantId, String who, List<String> agentIds) {
        generation.startReport(applicantId, who, ExpQuestionSet.CAUSE_MANUAL, agentIds);
    }

    public void submit(QSet set, String who, String cause) {
        submit(set, who, cause, false);
    }

    /** renewKind: 그 면접 종류의 리포트부터 새로 만든다(2026-12-18. 면접 종류를 골라 모두 다시 만들기). */
    public void submit(QSet set, String who, String cause, boolean renewKind) {
        set.latest = generation.startDefault(set.applicantId, set.agent, who, cause, renewKind);
        set.status = "RUNNING";
    }

    /**
     * 그 묶음의 질문을 만들 때 쓴 사전 리포트 ID(briefChanged 판단. 2026-12-10). 고른 질문만 다시 만든 묶음은 고르지 않은 질문을 바탕 묶음에서
     * 옮겨 왔으므로(옮겨 적은 줄이 있으면) 바탕 묶음의 것을 따른다. 바탕을 거슬러 올라가며 통째로 만든 묶음의 것을 돌려준다.
     */
    public String questionsReportId(ExpQuestionSet set) {
        ExpQuestionSet at = wholeSetOf(set);
        return at == null ? set.getPreInterviewReportId() : at.getPreInterviewReportId();
    }

    /** questionsReportId 의 면접 종류별 리포트(2026-12-15). */
    public String questionsKindReportId(ExpQuestionSet set) {
        ExpQuestionSet at = wholeSetOf(set);
        return at == null ? set.getKindReportId() : at.getKindReportId();
    }

    /** 바탕을 거슬러 올라가며 통째로 만든 묶음(못 찾으면 null). */
    private ExpQuestionSet wholeSetOf(ExpQuestionSet set) {
        ExpQuestionSet at = set;
        for (int guard = 0; guard < 50 && at != null; guard++) {
            if (!ExpQuestionSet.SCOPE_SELECTED.equals(at.getRegenerationScope()) || at.getBaseQuestionSetId() == null || !hasCopied(at.getId())) {
                return at;
            }
            at = setRepository.findById(at.getBaseQuestionSetId()).orElse(null);
        }
        return null;
    }

    private boolean hasCopied(String questionSetId) {
        for (ExpQuestion q : questionRepository.findByQuestionSetIdInAndDeletedFalse(Collections.singletonList(questionSetId))) {
            if (q.getCopiedFromQuestionId() != null) {
                return true;
            }
        }
        return false;
    }

}
