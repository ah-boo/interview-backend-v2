package com.interview.experienced.sync.service;

import static com.interview.experienced.common.service.ExpStore.s;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.NullNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.common.Times;
import com.interview.common.json.Json;
import com.interview.experienced.applicant.mapper.ExperiencedApplicantQueryMapper;
import com.interview.experienced.attachment.service.ExpAttachments;
import com.interview.experienced.common.service.ExpKinds;
import com.interview.experienced.common.service.ExpRows;
import com.interview.experienced.common.service.ExpStore;
import com.interview.experienced.common.service.ExpTypes;
import com.interview.experienced.common.service.ExpViews;
import com.interview.experienced.common.service.ExperiencedProperties;
import com.interview.experienced.generation.entity.ExpKindReport;
import com.interview.experienced.generation.entity.ExpPreInterviewReport;
import com.interview.experienced.generation.entity.ExpQuestionSet;
import com.interview.experienced.generation.repository.ExpKindReportRepository;
import com.interview.experienced.generation.repository.ExpPreInterviewReportRepository;
import com.interview.experienced.generation.repository.ExpQuestionSetRepository;
import com.interview.experienced.generation.service.ExpAutoGeneration;
import com.interview.experienced.generation.service.ExpBrief;
import com.interview.experienced.generation.service.ExpQuestions;
import com.interview.experienced.room.entity.ExpInterviewSession;
import com.interview.experienced.room.repository.ExpInterviewSessionRepository;
import com.interview.experienced.schedule.service.ExpInterviewSchedules;
import com.interview.experienced.sync.dto.ExpImportCountRow;
import com.interview.experienced.sync.entity.ExpImport;
import com.interview.experienced.sync.entity.ExpImportResult;
import com.interview.experienced.sync.repository.ExpImportRepository;
import com.interview.experienced.sync.repository.ExpImportResultRepository;

import lombok.RequiredArgsConstructor;

/**
 * 경력 불러오기의 본문과 불러온 상태 보기. 지원자 정보 받기와 면접 일정 받기가 따로 돈다(2026-12-17. 저마다 한 트랜잭션이고 실패하면 그 받기만 되돌린다).
 * 규칙은 `docs/db-v2/20261204/experienced-db.md` 2절:
 * - **없는 지원자는 새로 받고, 수정된 지원자는 지우고 새로 만든다.** 채용 시스템에서 기준일(수정일이 있으면 수정일, 없으면 등록일)이
 *   읽는 범위(처음 1년, 그 뒤 7일. ExperiencedSyncService) 안인 지원자를 모두 읽어 우리 쪽(지움 표시한 줄 포함)과 내용을 비교한다. 하나라도 다르면 수정된 것이다.
 *   면접일이 지났거나 면접 방을 시작한 면접이 있는 지원자는 바꾸지 않는다. 이번에 오지 않은 지원자는 그대로 둔다.
 * - 받은 지원자마다 결과를 남긴다: 새로 받음(NEW) · 수정됨(UPDATED) · 건너뜀(EXISTS).
 * - 유형은 받을 때(새로 · 수정) 서버가 학력 · 근무경력으로 정한다({@link ExpTypes}). 맞는 유형이 없어도 정보는 저장하고 수를 남긴다.
 * - 면접 일정은 불러올 때마다 갱신한다({@link ExpInterviewSchedules}). 면접일이 지났거나 면접 방을 시작한 일정은 바꾸지 않는다.
 * - 블라인드 칸(app.experienced.blind-columns)은 저장하지 않는다(새 표에는 그 칸이 없다).
 * - 첨부파일은 목록만 넣고(받기 전), 원본 받기와 글자 추출은 트랜잭션이 끝난 뒤 따로 돈다({@link ExpAttachments}).
 * - 설정이 켜져 있으면(generate-on-sync) 사전 리포트와 면접 종류마다의 질문 만들기를 접수한다(면접 일정이 없어도).
 */
@Component
@RequiredArgsConstructor
public class ExpImporter {

    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(ExpImporter.class);

    private final ExpStore store;
    private final ExpImports imports;
    private final ExpImportRepository importRepository;
    private final ExpImportResultRepository resultRepository;
    private final ExpQuestions questions;
    private final ExpAttachments attachments;
    private final ExpInterviewSchedules schedules;
    private final ExpInterviewSessionRepository sessionRepository;
    private final ExpPreInterviewReportRepository reportRepository;
    private final ExpKindReportRepository kindRepository;
    private final ExpQuestionSetRepository setRepository;
    private final ExperiencedProperties props;
    private final ExpAutoGeneration autoGeneration;
    private final ExperiencedApplicantQueryMapper applicantQueryMapper;

    private static int count(Long n) {
        return n == null ? 0 : n.intValue();
    }

    /**
     * 가져온 지원자 정보의 상태: 정보마다 건수, 마지막으로 불러온 기록과 그 결과(지원자별), 지원자 수.
     * lastFailure: 가장 최근의 불러오기가 실패했으면 { importId, at, by, reason }, 아니면 null. running: 지금 불러오는 중인가.
     */
    @Transactional(readOnly = true)
    public ObjectNode view() {
        // 수는 SQL 로 센다(2026-12-07. 표 아홉의 줄을 모두 읽어 세던 것을 바꿨다. 숨기는 지원자의 줄은 세지 않는다)
        ExpImportCountRow n = applicantQueryMapper.countImportView(Times.today().minusDays(props.getHideDays()).atStartOfDay(),
                Times.today().atStartOfDay());
        Map<String, Long> rows = new HashMap<String, Long>();
        rows.put(ExpKinds.APPLICANT, n.getApplicantCount());
        rows.put(ExpKinds.EDUCATION, n.getEducationCount());
        rows.put(ExpKinds.WORK, n.getWorkCount());
        rows.put(ExpKinds.RESEARCH, n.getResearchCount());
        rows.put(ExpKinds.CERT, n.getCertCount());
        rows.put(ExpKinds.ACTIVITY, n.getActivityCount());
        rows.put(ExpKinds.MOTIVATION, n.getMotivationCount());
        rows.put(ExpKinds.ATTACHMENT, n.getAttachmentCount());
        rows.put(ExpKinds.INTERVIEW, n.getInterviewCount());
        ObjectNode out = Json.object();
        ArrayNode items = out.putArray("items");
        for (String[] t : ExpKinds.TABLES) {
            ObjectNode item = items.addObject();
            item.put("table", t[0]);
            item.put("name", t[1]);
            item.put("rows", count(rows.get(t[0])));
        }
        out.set("lastSync", store.syncView(count(n.getKeptCount())));
        out.put("applicantCount", count(n.getApplicantCount()));
        // 유형이 없는 지원자 수(보이는 지원자 가운데)와 30일이 지나 숨긴 지원자 수(API 명세 11.2. 2026-12-06)
        out.put("untypedCount", count(n.getUntypedCount()));
        out.put("hiddenCount", count(n.getHiddenCount()));
        // 마지막으로 불러온 결과: 새로 받은 지원자만(지원자ID 순). 2026-12-07 부터 건너뛴 지원자는 싣지 않는다(수는 lastSync.existing)
        ArrayNode results = out.putArray("results");
        ExpImport last = store.lastImport();
        if (last != null) {
            // 새로 받은 지원자 먼저, 그다음 수정된 지원자(2026-12-17)
            for (String code : new String[] { ExpImportResult.NEW, ExpImportResult.UPDATED }) {
                for (ExpImportResult r : resultRepository.findByImportIdAndResultCodeAndDeletedFalseOrderByApplicantNumberAsc(last.getId(), code)) {
                    ObjectNode o = results.addObject();
                    o.put("applicantId", r.getApplicantNumber());
                    o.put("name", r.getApplicantName() == null ? "" : r.getApplicantName());
                    o.put("result", r.getResultCode());
                    o.put("applicantType", r.getApplicantType());
                }
            }
        }
        // 면접 일정은 따로 받는다(2026-12-17)
        out.set("lastScheduleSync", store.scheduleSyncView());
        // 지원자 정보 · 면접 일정 받기 가운데 가장 최근 것이 실패한 쪽(둘 다면 더 최근 것)
        ExpImport failed = null;
        boolean running = false;
        for (String kind : new String[] { ExpImport.KIND_APPLICANT, ExpImport.KIND_SCHEDULE }) {
            ExpImport latest = importRepository.findFirstByKindAndDeletedFalseOrderByCreatedAtDescIdDesc(kind).orElse(null);
            if (latest == null) {
                continue;
            }
            running = running || imports.isRunning(latest, Times.now());
            if (ExpImport.FAILED.equals(latest.getStatus()) && (failed == null || latest.getCreatedAt().isAfter(failed.getCreatedAt()))) {
                failed = latest;
            }
        }
        if (failed != null) {
            ObjectNode f = out.putObject("lastFailure");
            f.put("importId", failed.getId());
            f.put("kind", failed.getKind());
            f.put("at", ExpViews.iso(failed.getFinishedAt()));
            f.put("by", store.nameOf(failed.getCreatedBy()));
            f.put("reason", failed.getFailureReason() == null ? "" : failed.getFailureReason());
        } else {
            out.set("lastFailure", NullNode.getInstance());
        }
        out.put("running", running);
        return out;
    }

    /**
     * 지원자 정보 받기 한 번(2026-12-17). importId: 시작해 둔 불러오기 기록({@link ExpImports#begin}). fetched: 가져온 줄(종류 → 줄. 면접 일정은 없다).
     * 받은 지원자마다 우리 쪽과 견준다:
     * - 우리 쪽에 없으면 새로 받는다(NEW).
     * - 있고 받은 내용이 우리 DB 의 것과 하나라도 다르면(칸마다 비교. ExpCompare) 수정된 지원자다(UPDATED): 딸린 것(첨부파일 · 사전 리포트 · 질문)을 모두 지우고
     *   정보를 새 내용으로 바꾼 뒤, 새 지원자처럼 첨부파일을 받고 사전 리포트와 질문을 새로 만든다.
     * - 그 밖에는 건너뛴다(EXISTS): 내용이 같거나, 면접일이 지났거나 면접 방을 시작한 면접이 있는 지원자다(보던 질문이 바뀌지 않게 그대로 둔다).
     * who: 불러오기를 누른 관리자의 사번(작업이면 SYSTEM). byName: 앞 판의 표(첨부파일 추출 · 질문 만들기)에 남기는 이름.
     * includeLocked: 면접일이 오늘이거나 지나 잠긴 것도, 아직 만든 적이 없으면 질문 만들기를 접수한다(local 견본만 true).
     */
    @Transactional
    public void runApplicants(String importId, Map<String, List<ObjectNode>> fetched, String who, String byName, boolean includeLocked) {
        LocalDateTime now = Times.now();
        // 채용담당자를 USERS 의 녹스아이디로 바꿔 둔다. 없는 사람이 있으면 여기서 멈춘다(2026-12-19)
        store.resolveRecruiters(list(fetched, ExpKinds.APPLICANT));
        Set<String> known = store.knownApplicantIds();
        Map<String, List<ObjectNode>> files = ExpStore.group(clean(fetched.get(ExpKinds.ATTACHMENT), new ArrayList<String>()));
        Set<String> frozen = schedules.frozenApplicants(startedSchedules());

        Map<String, Map<String, List<ObjectNode>>> details = new HashMap<String, Map<String, List<ObjectNode>>>();
        for (String kind : ExpKinds.DETAILS) {
            details.put(kind, ExpStore.group(fetched.get(kind)));
        }
        Set<String> seen = new HashSet<String>();
        Set<String> added = new LinkedHashSet<String>();
        Set<String> updated = new LinkedHashSet<String>();
        List<ExpImportResult> results = new ArrayList<ExpImportResult>();
        int existing = 0;
        int untyped = 0;
        for (ObjectNode row : list(fetched, ExpKinds.APPLICANT)) {
            String id = s(row, "applicant_id");
            if (id.isEmpty() || !seen.add(id)) {
                continue;
            }
            ExpImportResult result = new ExpImportResult();
            result.setImportId(importId);
            result.setApplicantNumber(id);
            result.setApplicantName(ExpRows.fit(row, "name", 50));
            boolean fresh = !known.contains(id);
            if (ExpRows.dateTime(s(row, "source_updated_at")) == null) {
                // 읽는 범위를 거르는 값이다. 비어 있으면 뷰의 칸 이름 · 형이 맞지 않는 것일 수 있다(조회 XML)
                log.warn("경력 지원자의 기준일(source_updated_at)을 읽지 못했습니다: {} = '{}'", id, s(row, "source_updated_at"));
            }
            Map<String, List<ObjectNode>> own = new HashMap<String, List<ObjectNode>>();
            for (String kind : ExpKinds.DETAILS) {
                own.put(kind, details.get(kind).get(id));
            }
            // 우리 DB 의 그 지원자 정보 · 첨부파일 목록과 받은 것을 칸마다 비교한다. 하나라도 다르면 수정된 지원자다(기준일이 아니라 내용으로 가른다)
            boolean changed = !fresh && !frozen.contains(id) && !(store.same(row, own) && attachments.sameFiles(id, files.get(id)));
            if (fresh || changed) {
                String type = ExpTypes.decide(own.get(ExpKinds.EDUCATION), own.get(ExpKinds.WORK));
                if (fresh) {
                    store.add(row, type, own, who, now);
                    added.add(id);
                } else {
                    // 수정된 지원자는 딸린 것(첨부파일 · 사전 리포트 · 면접 종류별 리포트 · 질문 묶음)을 모두 지우고 새 지원자처럼 다시 만든다
                    wipe(id, who, now);
                    store.update(row, type, own, who, now);
                    updated.add(id);
                }
                result.setResultCode(fresh ? ExpImportResult.NEW : ExpImportResult.UPDATED);
                result.setApplicantType(type);
                if (type == null) {
                    untyped++;
                }
            } else {
                result.setResultCode(ExpImportResult.EXISTS);
                existing++;
            }
            result.setFresh(true);
            result.stamp(who, now);
            results.add(result);
        }
        resultRepository.saveAll(results);

        // 첨부파일 목록: 새로 받거나 수정된 지원자의 것을 받기 전(WAITING)으로 넣는다. 원본 받기와 추출은 이 트랜잭션이 끝난 뒤 따로 돈다
        List<ObjectNode> newFiles = new ArrayList<ObjectNode>();
        for (Map.Entry<String, List<ObjectNode>> e : files.entrySet()) {
            if (added.contains(e.getKey()) || updated.contains(e.getKey())) {
                newFiles.addAll(e.getValue());
            }
        }
        int fileCount = attachments.add(newFiles, who, now);

        ExpImport record = importRepository.findById(importId)
                .orElseThrow(() -> new IllegalStateException("불러오기 기록이 없습니다: " + importId));
        record.setReceivedApplicantCount(Integer.valueOf(seen.size()));
        record.setNewApplicantCount(Integer.valueOf(added.size()));
        record.setUpdatedApplicantCount(Integer.valueOf(updated.size()));
        record.setExistingApplicantCount(Integer.valueOf(existing));
        record.setUntypedApplicantCount(Integer.valueOf(untyped));
        record.setNewAttachmentCount(Integer.valueOf(fileCount));
        record.setStatus(ExpImport.SUCCEEDED);
        record.setFinishedAt(Times.now());
        record.touch(who, record.getFinishedAt());
        importRepository.save(record);

        // 사전 리포트(첨부파일이 모두 끝난 지원자)와 면접 종류마다의 기본 질문을 시작한다(면접 일정이 없어도 만든다. 2026-12-17).
        // 받는 중 · 추출 중인 지원자는 추출이 끝날 때 시작한다. 수정된 지원자는 딸린 것을 지웠으므로 새 지원자처럼 처음부터 만든다
        if (props.isGenerateOnSync()) {
            ExpStore.Snapshot after = store.snapshot();
            ExpQuestions.Ctx ctx = questions.context(after);
            for (ObjectNode row : after.rows(ExpKinds.APPLICANT)) {
                autoGeneration.ensure(ctx, row, who, includeLocked, true);
            }
        }
    }

    /**
     * 면접 일정 받기 한 번(2026-12-17. 지원자 정보 받기와 따로 돈다). rows: 가져온 면접 일정 줄(면접일이 오늘이거나 그 뒤인 것 전부).
     * 불러올 때마다 갱신한다(면접일이 지났거나 면접 방을 시작한 일정은 그대로. 진행하지 않은 일정이 다시 등록된 경우는 바꾼다: ExpInterviewSchedules). 지원자의 유형으로 에이전트를 맞추어 지원자와 잇는다.
     * 아직 우리 쪽에 없는 지원자의 일정도 저장해 두고(NO_APPLICANT), 지원자가 들어온 뒤의 면접 일정 받기 때 잇는다.
     */
    @Transactional
    public void runSchedules(String importId, List<ObjectNode> rows, String who) {
        LocalDateTime now = Times.now();
        List<ObjectNode> received = clean(rows, new ArrayList<String>());
        ExpInterviewSchedules.Result scheduled = schedules.refresh(received, startedSchedules(), who, now);
        ExpImport record = importRepository.findById(importId)
                .orElseThrow(() -> new IllegalStateException("불러오기 기록이 없습니다: " + importId));
        record.setReceivedScheduleCount(Integer.valueOf(scheduled.received));
        // 일정 알림: 맞춘 결과가 MATCHED 가 아닌 면접 일정
        record.setScheduleAlertCount(Integer.valueOf(scheduled.alerts));
        record.setStatus(ExpImport.SUCCEEDED);
        record.setFinishedAt(Times.now());
        record.touch(who, record.getFinishedAt());
        importRepository.save(record);
    }

    private static final String WIPED = "지원자 정보가 바뀌어 지웠습니다.";

    /** 그 지원자의 첨부파일 · 사전 리포트 · 면접 종류별 리포트 · 질문 묶음을 모두 지운다(지움 표시). 만드는 중이던 것은 실패로 닫아 뒤늦은 결과가 버려지게 한다. */
    private void wipe(String applicantId, String who, LocalDateTime now) {
        attachments.removeAll(applicantId, who, now);
        List<String> one = java.util.Collections.singletonList(applicantId);
        List<ExpPreInterviewReport> reports = reportRepository.findByApplicantNumberInAndDeletedFalse(one);
        for (ExpPreInterviewReport r : reports) {
            if (r.isInFlight()) {
                // 만드는 중이던 것은 실패로 닫는다: 뒤늦게 온 결과가 "만드는 중"이 아니어서 버려진다(새로 만든 것을 밀어내지 않는다)
                r.setGenerationStatus(ExpPreInterviewReport.FAILED);
                r.setFailureReason(WIPED);
            }
            r.setCurrent(Boolean.FALSE);
            r.setDeleted(true);
            r.touch(who, now);
        }
        reportRepository.saveAll(reports);
        List<ExpKindReport> kinds = kindRepository.findByApplicantNumberInAndDeletedFalse(one);
        for (ExpKindReport r : kinds) {
            if (r.isInFlight()) {
                r.setGenerationStatus(ExpPreInterviewReport.FAILED);
                r.setFailureReason(WIPED);
            }
            r.setCurrent(Boolean.FALSE);
            r.setDeleted(true);
            r.touch(who, now);
        }
        kindRepository.saveAll(kinds);
        List<ExpQuestionSet> sets = setRepository.findByApplicantNumberInAndDeletedFalse(one);
        for (ExpQuestionSet r : sets) {
            if (r.isInFlight()) {
                r.setGenerationResult(ExpQuestionSet.FAILED);
                r.setFailureReason(WIPED);
            }
            r.setCurrent(Boolean.FALSE);
            r.setDeleted(true);
            r.touch(who, now);
        }
        setRepository.saveAll(sets);
    }

    /** 면접 방을 시작한(진행 중이거나 끝난) 면접의 면접 키. 그 일정은 다시 불러와도 바꾸지 않는다. */
    private Set<String> startedSchedules() {
        Set<String> out = new HashSet<String>();
        for (ExpInterviewSession room : sessionRepository.findBySessionStatusInAndDeletedFalse(
                java.util.Arrays.asList(ExpInterviewSession.LIVE, ExpInterviewSession.ENDED))) {
            out.add(room.getInterviewId());
        }
        return out;
    }

    /** 받은 면접 일정 줄의 면접위원: 녹스아이디(사람 ID. 2026-12-18) → 받은 줄(이름 · 부서. 저장하지 않고, 사용자로 없는 면접위원을 더할 때만 쓴다). */
    private static Map<String, JsonNode> members(List<ObjectNode> received) {
        Map<String, JsonNode> map = new HashMap<String, JsonNode>();
        for (ObjectNode r : received) {
            for (JsonNode v : r.path("interviewers")) {
                String no = s(v, "knox_id");
                if (!no.isEmpty() && !map.containsKey(no)) {
                    map.put(no, v);
                }
            }
        }
        return map;
    }

    private static List<ObjectNode> list(Map<String, List<ObjectNode>> fetched, String kind) {
        List<ObjectNode> rows = fetched.get(kind);
        return rows == null ? new ArrayList<ObjectNode>() : rows;
    }

    /** 받은 줄에서 블라인드 칸과 첨부파일의 원문 칸(content)을 뺀다. blinded 에 뺀 항목의 이름을 모은다. */
    private List<ObjectNode> clean(List<ObjectNode> rows, List<String> blinded) {
        List<ObjectNode> out = new ArrayList<ObjectNode>();
        if (rows == null) {
            return out;
        }
        for (ObjectNode r : rows) {
            ObjectNode copy = r.deepCopy();
            for (String column : props.getBlindColumns()) {
                if (copy.has(column)) {
                    copy.remove(column);
                    String name = ExpBrief.blindName(column);
                    if (!blinded.contains(name)) {
                        blinded.add(name);
                    }
                }
            }
            copy.remove("content");
            out.add(copy);
        }
        return out;
    }
}
