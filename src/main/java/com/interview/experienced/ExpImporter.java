package com.interview.experienced;

import static com.interview.experienced.ExpStore.s;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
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
import com.interview.agentconfig.AuditedRow;
import com.interview.candidate.Candidate;
import com.interview.common.Times;
import com.interview.common.json.Json;
import com.interview.interview.Interview;
import com.interview.interview.InterviewService;
import com.interview.interview.InterviewStatus;
import com.interview.interview.InterviewType;
import com.interview.user.UserAccount;
import com.interview.user.UserService;

import lombok.RequiredArgsConstructor;

/**
 * 경력 불러오기의 본문(한 트랜잭션. 실패하면 모두 되돌린다)과 불러온 상태 보기.
 * 규칙은 `docs/db-v2/20261204/experienced-db.md` 2절(2026-12-05):
 * - **새 지원자만 받는다.** 받은 지원자ID를 우리 경력 기본사항(지움 표시한 줄 포함)과 견주어, 없는 지원자만 일곱 표와 첨부파일 목록에 넣는다.
 *   이미 있는 지원자는 정보 · 첨부파일을 다시 받지 않는다. 이번에 오지 않은 지원자도 그대로 둔다.
 * - 받은 지원자마다 결과를 남긴다: 새로 받음(NEW) · 이미 있어 건너뜀(EXISTS).
 * - 유형은 처음 받을 때 서버가 학력 · 근무경력으로 정한다({@link ExpTypes}). 맞는 유형이 없어도 정보는 저장하고 수를 남긴다.
 * - 면접 일정은 불러올 때마다 갱신한다({@link ExpInterviewSchedules}). 면접일이 지났거나 면접 방을 시작한 일정은 바꾸지 않는다.
 * - 블라인드 칸(app.experienced.blind-columns)은 저장하지 않는다(새 표에는 그 칸이 없다).
 * - 새 지원자의 첨부파일은 목록만 넣고(받기 전), 원본 받기와 글자 추출은 트랜잭션이 끝난 뒤 따로 돈다({@link ExpAttachments}).
 * - 설정이 켜져 있으면(generate-on-sync) 아직 만든 적이 없는 질문과 사전 리포트 만들기를 접수한다.
 */
@Component
@RequiredArgsConstructor
class ExpImporter {

    private final ExpStore store;
    private final ExpImportRepository importRepository;
    private final ExpImportResultRepository resultRepository;
    private final ExpCandidates candidates;
    private final ExpQuestions questions;
    private final ExpAttachments attachments;
    private final ExpInterviewSchedules schedules;
    private final ExpInterviewLinkRepository linkRepository;
    private final InterviewService interviewService;
    private final UserService userService;
    private final ExperiencedProperties props;
    private final ExpAutoGeneration autoGeneration;

    /**
     * 가져온 지원자 정보의 상태: 정보마다 건수, 마지막으로 불러온 기록과 그 결과(지원자별), 지원자 수.
     * lastFailure: 가장 최근의 불러오기가 실패했으면 { importId, at, by, reason }, 아니면 null. running: 지금 불러오는 중인가.
     */
    @Transactional(readOnly = true)
    public ObjectNode view() {
        ExpStore.Snapshot data = store.snapshot();
        ObjectNode out = Json.object();
        ArrayNode items = out.putArray("items");
        for (String[] t : ExpKinds.TABLES) {
            ObjectNode item = items.addObject();
            item.put("table", t[0]);
            item.put("name", t[1]);
            item.put("rows", data.rows(t[0]).size());
        }
        out.set("lastSync", store.syncView(data));
        out.put("applicantCount", data.rows(ExpKinds.APPLICANT).size());
        // 유형이 없는 지원자 수(보이는 지원자 가운데)와 30일이 지나 숨긴 지원자 수(API 명세 11.2. 2026-12-06)
        int untypedNow = 0;
        for (ObjectNode r : data.rows(ExpKinds.APPLICANT)) {
            if (s(r, "applicant_type").isEmpty()) {
                untypedNow++;
            }
        }
        out.put("untypedCount", untypedNow);
        out.put("hiddenCount", data.hidden().size());
        // 마지막으로 불러온 결과: 새로 받은 지원자 먼저, 그다음 건너뛴 지원자(지원자ID 순)
        ArrayNode results = out.putArray("results");
        ExpImport last = store.lastImport();
        if (last != null) {
            List<ExpImportResult> all = resultRepository.findByImportIdOrderByApplicantNumberAsc(last.getId());
            for (String code : new String[] { ExpImportResult.NEW, ExpImportResult.EXISTS }) {
                for (ExpImportResult r : all) {
                    if (!code.equals(r.getResultCode()) || r.isDeleted()) {
                        continue;
                    }
                    ObjectNode o = results.addObject();
                    o.put("applicantId", r.getApplicantNumber());
                    o.put("name", r.getApplicantName() == null ? "" : r.getApplicantName());
                    o.put("result", r.getResultCode());
                    o.put("applicantType", r.getApplicantType());
                }
            }
        }
        ExpImport latest = importRepository.findFirstByDeletedFalseOrderByCreatedAtDescIdDesc().orElse(null);
        if (latest != null && ExpImport.FAILED.equals(latest.getStatus())) {
            ObjectNode f = out.putObject("lastFailure");
            f.put("importId", latest.getId());
            f.put("at", ExpViews.iso(latest.getFinishedAt()));
            f.put("by", store.nameOf(latest.getCreatedBy()));
            f.put("reason", latest.getFailureReason() == null ? "" : latest.getFailureReason());
        } else {
            out.set("lastFailure", NullNode.getInstance());
        }
        out.put("running", latest != null && ExpImport.RUNNING.equals(latest.getStatus()));
        return out;
    }

    /**
     * 불러오기 한 번. importId: 시작해 둔 불러오기 기록({@link ExpImports#begin}). fetched: 가져온 줄(종류 → 줄).
     * who: 불러오기를 누른 관리자의 사번(작업이면 SYSTEM). byName: 앞 판의 표(첨부파일 추출 · 질문 만들기)에 남기는 이름.
     * includeLocked: 면접일이 오늘이거나 지나 잠긴 것도, 아직 만든 적이 없으면 질문 만들기를 접수한다(local 견본만 true).
     */
    @Transactional
    public void run(String importId, Map<String, List<ObjectNode>> fetched, String who, String byName, boolean includeLocked) {
        LocalDateTime now = Times.now();
        Set<String> known = store.knownApplicants();

        // 1. 지원자 정보: 새 지원자만 넣고, 받은 지원자마다 결과를 남긴다
        Map<String, Map<String, List<ObjectNode>>> details = new HashMap<String, Map<String, List<ObjectNode>>>();
        for (String kind : ExpKinds.DETAILS) {
            details.put(kind, ExpStore.group(fetched.get(kind)));
        }
        Set<String> seen = new HashSet<String>();
        Set<String> added = new LinkedHashSet<String>();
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
            result.setApplicantName(ExpRows.cut(s(row, "name"), 50));
            if (known.contains(id)) {
                result.setResultCode(ExpImportResult.EXISTS);
                existing++;
            } else {
                Map<String, List<ObjectNode>> own = new HashMap<String, List<ObjectNode>>();
                for (String kind : ExpKinds.DETAILS) {
                    own.put(kind, details.get(kind).get(id));
                }
                String type = ExpTypes.decide(own.get(ExpKinds.EDUCATION), own.get(ExpKinds.WORK));
                store.add(importId, row, type, own, who, now);
                result.setResultCode(ExpImportResult.NEW);
                result.setApplicantType(type);
                added.add(id);
                if (type == null) {
                    untyped++;
                }
            }
            result.setFresh(true);
            result.stamp(who, now);
            results.add(result);
        }
        resultRepository.saveAll(results);

        // 2. 첨부파일 목록: 새 지원자의 것만 받기 전(WAITING)으로 넣는다. 원본 받기와 추출은 이 트랜잭션이 끝난 뒤 따로 돈다
        List<String> blinded = new ArrayList<String>();
        List<ObjectNode> newFiles = new ArrayList<ObjectNode>();
        for (ObjectNode f : clean(fetched.get(ExpKinds.ATTACHMENT), blinded)) {
            if (added.contains(s(f, "applicant_id"))) {
                newFiles.add(f);
            }
        }
        int newFileCount = attachments.add(newFiles, who, now);

        // 3. 면접 일정: 불러올 때마다 갱신한다(면접일이 지났거나 면접 방을 시작한 일정은 그대로). 지원자의 유형으로 에이전트를 맞춘다
        List<ObjectNode> received = clean(fetched.get(ExpKinds.INTERVIEW), blinded);
        ExpInterviewSchedules.Result scheduled = schedules.refresh(received, startedSchedules(), who, now);

        ExpStore.Snapshot after = store.snapshot();
        // 면접일이 다 지난 지원자의 면접 · 질문은 건드리지 않는다
        Set<String> closed = new LinkedHashSet<String>();
        for (ObjectNode r : after.rows(ExpKinds.APPLICANT)) {
            String id = s(r, "applicant_id");
            if (after.closed(id)) {
                closed.add(id);
            }
        }
        // 이미 있는 지원자의 면접자는 건드리지 않는다(정보를 다시 받지 않았다)
        Map<String, Candidate> people = candidates.sync(after, known);
        ExpQuestions.Ctx ctx = questions.context(after);
        syncInterviews(after, ctx, people, closed, members(received));

        ExpImport record = importRepository.findById(importId)
                .orElseThrow(() -> new IllegalStateException("불러오기 기록이 없습니다: " + importId));
        record.setReceivedApplicantCount(Integer.valueOf(seen.size()));
        record.setNewApplicantCount(Integer.valueOf(added.size()));
        record.setExistingApplicantCount(Integer.valueOf(existing));
        record.setUntypedApplicantCount(Integer.valueOf(untyped));
        record.setNewAttachmentCount(Integer.valueOf(newFileCount));
        record.setReceivedScheduleCount(Integer.valueOf(scheduled.received));
        // 일정 알림: 맞춘 결과가 MATCHED 가 아닌 면접 일정
        record.setScheduleAlertCount(Integer.valueOf(scheduled.alerts));
        record.setStatus(ExpImport.SUCCEEDED);
        record.setFinishedAt(Times.now());
        record.touch(who, record.getFinishedAt());
        importRepository.save(record);

        // 사전 리포트(첨부파일이 모두 끝난 지원자)와 기본 질문(일정이 맞춰진 면접 종류)을 시작한다. 받는 중 · 추출 중인 지원자는 추출이 끝날 때 시작한다
        if (props.isGenerateOnSync()) {
            for (ObjectNode row : after.rows(ExpKinds.APPLICANT)) {
                autoGeneration.ensure(ctx, row, who, includeLocked);
            }
        }
    }

    /**
     * 앞 판이 JSON 으로 저장한 지원자 정보(IV_EX_TABLE 의 여섯 종류)를 새 표로 옮긴다. 새 표에 지원자가 하나도 없고 앞 판의 줄이 있을 때만.
     * 옮긴 것은 작업(SYSTEM)이 한 번 불러온 것으로 남긴다. 유형은 옮길 때 서버가 다시 정한다. 옮긴 지원자 수를 돌려준다.
     */
    @Transactional
    public int migrateOld() {
        if (!store.knownApplicants().isEmpty()) {
            return 0;
        }
        List<ObjectNode> applicants = store.oldRows(ExpKinds.APPLICANT);
        if (applicants.isEmpty()) {
            return 0;
        }
        LocalDateTime now = Times.now();
        ExpImport record = new ExpImport();
        record.setStatus(ExpImport.RUNNING);
        record.stamp(AuditedRow.SYSTEM, now);
        record = importRepository.saveAndFlush(record);
        Map<String, Map<String, List<ObjectNode>>> details = new HashMap<String, Map<String, List<ObjectNode>>>();
        for (String kind : ExpKinds.DETAILS) {
            details.put(kind, ExpStore.group(store.oldRows(kind)));
        }
        Set<String> seen = new HashSet<String>();
        List<ExpImportResult> results = new ArrayList<ExpImportResult>();
        int untyped = 0;
        for (ObjectNode row : applicants) {
            String id = s(row, "applicant_id");
            if (id.isEmpty() || !seen.add(id)) {
                continue;
            }
            Map<String, List<ObjectNode>> own = new HashMap<String, List<ObjectNode>>();
            for (String kind : ExpKinds.DETAILS) {
                own.put(kind, details.get(kind).get(id));
            }
            String type = ExpTypes.decide(own.get(ExpKinds.EDUCATION), own.get(ExpKinds.WORK));
            store.add(record.getId(), row, type, own, AuditedRow.SYSTEM, now);
            ExpImportResult result = new ExpImportResult();
            result.setImportId(record.getId());
            result.setApplicantNumber(id);
            result.setApplicantName(ExpRows.cut(s(row, "name"), 50));
            result.setResultCode(ExpImportResult.NEW);
            result.setApplicantType(type);
            result.setFresh(true);
            result.stamp(AuditedRow.SYSTEM, now);
            results.add(result);
            if (type == null) {
                untyped++;
            }
        }
        resultRepository.saveAll(results);
        for (String kind : ExpKinds.INFO) {
            store.dropOld(kind);
        }
        record.setReceivedApplicantCount(Integer.valueOf(seen.size()));
        record.setNewApplicantCount(Integer.valueOf(seen.size()));
        record.setExistingApplicantCount(Integer.valueOf(0));
        record.setUntypedApplicantCount(Integer.valueOf(untyped));
        record.setNewAttachmentCount(Integer.valueOf(0));
        record.setReceivedScheduleCount(Integer.valueOf(0));
        record.setScheduleAlertCount(Integer.valueOf(0));
        record.setStatus(ExpImport.SUCCEEDED);
        record.setFinishedAt(now);
        importRepository.save(record);
        return seen.size();
    }

    /**
     * 앞 판이 JSON 으로 저장한 첨부파일 목록(IV_EX_TABLE)을 새 표로 옮긴다. 새 표에 첨부파일이 하나도 없고 앞 판의 줄이 있을 때만.
     * 받기 전(WAITING)으로 넣으므로 원본을 다시 받아 추출한다(앞 판의 추출 결과 IV_EX_ATTACH 와 다시 추출한 횟수는 옮기지 않는다). 옮긴 수를 돌려준다.
     */
    @Transactional
    public int migrateOldAttachments() {
        List<ObjectNode> old = store.oldRows(ExpKinds.ATTACHMENT);
        if (old.isEmpty()) {
            return 0;
        }
        int moved = attachments.all().isEmpty() ? attachments.add(old, AuditedRow.SYSTEM, Times.now()) : 0;
        store.dropOld(ExpKinds.ATTACHMENT);
        return moved;
    }

    /**
     * 앞 판이 JSON 으로 저장한 면접 일정(IV_EX_TABLE 의 exp_interview)을 새 표 둘로 옮긴다. 새 표에 일정이 하나도 없고 앞 판의 줄이 있을 때만.
     * 옮긴 것은 작업(SYSTEM)이 넣은 것으로 남긴다. 맞춘 결과는 옮길 때 정한다. 옮긴 일정 수를 돌려준다.
     */
    @Transactional
    public int migrateOldSchedules() {
        List<ObjectNode> old = store.oldRows(ExpKinds.INTERVIEW);
        if (old.isEmpty()) {
            return 0;
        }
        int moved = 0;
        if (schedules.count() == 0) {
            moved = schedules.refresh(old, new HashSet<String>(), AuditedRow.SYSTEM, Times.now()).received;
        }
        store.dropOld(ExpKinds.INTERVIEW);
        return moved;
    }

    /** 면접 방을 시작한(진행 중이거나 끝난) 면접의 면접ID. 그 일정은 다시 불러와도 바꾸지 않는다. */
    private Set<String> startedSchedules() {
        Map<Long, String> sourceIds = new HashMap<Long, String>();
        for (ExpInterviewLink l : linkRepository.findAll()) {
            sourceIds.put(l.getInterviewId(), l.getSourceInterviewId());
        }
        Set<String> out = new HashSet<String>();
        for (Interview i : interviewService.findByIds(sourceIds.keySet())) {
            if (ExperiencedSyncService.started(i)) {
                out.add(sourceIds.get(i.getId()));
            }
        }
        return out;
    }

    /** 받은 면접 일정 줄의 면접위원: 사번 → 받은 줄(이름 · 부서. 저장하지 않고, 사용자로 없는 면접위원을 더할 때만 쓴다). */
    private static Map<String, JsonNode> members(List<ObjectNode> received) {
        Map<String, JsonNode> map = new HashMap<String, JsonNode>();
        for (ObjectNode r : received) {
            for (JsonNode v : r.path("interviewers")) {
                String no = s(v, "employee_no");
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

    /**
     * 면접 일정 줄마다 면접과 면접위원 배정을 맞춘다. 가져온 것에 없어진 일정의 면접은(시작 전이면) 취소로 둔다.
     * 같은 지원자의 같은 면접 종류가 겹친 일정(DUPLICATE)은 줄만 남고 면접은 만들지 않는다.
     */
    private void syncInterviews(ExpStore.Snapshot data, ExpQuestions.Ctx ctx, Map<String, Candidate> people, Set<String> closed,
            Map<String, JsonNode> received) {
        Map<String, ExpInterviewLink> links = new HashMap<String, ExpInterviewLink>();
        Set<Long> linked = new HashSet<Long>();
        for (ExpInterviewLink l : linkRepository.findAll()) {
            links.put(l.getSourceInterviewId(), l);
            linked.add(l.getInterviewId());
        }
        Set<String> seen = new HashSet<String>();
        for (ObjectNode row : data.rows(ExpKinds.INTERVIEW)) {
            String sourceId = s(row, "interview_id");
            String applicantId = s(row, "applicant_id");
            seen.add(sourceId);
            InterviewType type = ExpQuestions.interviewType(s(row, "interview_type"));
            Candidate candidate = people.get(applicantId);
            boolean duplicate = ExpInterviewSchedule.DUPLICATE.equals(s(row, "match_status"));
            if (sourceId.isEmpty() || closed.contains(applicantId) || type == null || candidate == null || duplicate) {
                continue; // 기존 면접 유형에 없는 면접 종류 코드의 일정은 줄만 남고 면접은 만들지 않는다(화면에는 "맞는 면접 종류 없음")
            }
            ExpInterviewLink link = links.get(sourceId);
            Interview interview = link == null ? null : ctx.interviewById.get(link.getInterviewId());
            if (interview == null) {
                // 일정이 없을 때 질문을 만들면서 생긴 면접이 있으면 그것을 쓴다
                Interview bare = ctx.interview(candidate, type);
                interview = bare != null && !linked.contains(bare.getId()) ? bare : null;
                if (interview == null) {
                    interview = interviewService.createBare(candidate, type);
                    ctx.addInterview(interview);
                }
                if (link == null) {
                    link = new ExpInterviewLink();
                    link.setSourceInterviewId(sourceId);
                }
                link.setInterviewId(interview.getId());
                linked.add(interview.getId());
            }
            link.setApplicantId(applicantId);
            link.setRoomName(s(row, "room_name").isEmpty() ? null : s(row, "room_name"));
            links.put(sourceId, linkRepository.save(link));
            if (ExperiencedSyncService.started(interview)) {
                continue;
            }
            LocalDateTime start = ExpViews.at(s(row, "interview_date"), s(row, "start_time"));
            LocalDateTime end = ExpViews.at(s(row, "interview_date"), s(row, "end_time"));
            Integer minutes = start != null && end != null && end.isAfter(start) ? Integer.valueOf((int) ChronoUnit.MINUTES.between(start, end)) : null;
            interviewService.schedule(interview.getId(), start, minutes);
            List<Long> userIds = new ArrayList<Long>();
            for (JsonNode v : row.path("interviewers")) {
                String no = s(v, "employee_no");
                if (no.isEmpty()) {
                    continue;
                }
                // 이름 · 부서는 받은 줄의 것(일정 표에는 저장하지 않는다). 사용자로 이미 있으면 고치지 않는다
                JsonNode got = received.get(no);
                UserAccount u = userService.ensureInterviewer(no, s(got, "name"), s(got, "dept_name"), ExperiencedSyncService.ROLE_BY);
                if (u.isActive()) {
                    userIds.add(u.getId());
                }
            }
            interviewService.setInterviewers(interview.getId(), userIds);
        }
        for (Iterator<ExpInterviewLink> it = links.values().iterator(); it.hasNext();) {
            ExpInterviewLink l = it.next();
            if (seen.contains(l.getSourceInterviewId()) || closed.contains(l.getApplicantId())) {
                continue;
            }
            Interview interview = ctx.interviewById.get(l.getInterviewId());
            if (interview != null && !ExperiencedSyncService.started(interview) && interview.getStatus() != InterviewStatus.CANCELED) {
                interviewService.changeStatus(interview.getId(), InterviewStatus.CANCELED);
            }
        }
    }
}
