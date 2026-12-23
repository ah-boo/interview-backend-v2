package com.interview.experienced.common.service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import org.springframework.stereotype.Component;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.NullNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.agentconfig.entity.AuditedRow;
import com.interview.common.Chunks;
import com.interview.common.Times;
import com.interview.common.json.Json;
import com.interview.experienced.applicant.dto.ExpApplicantStateRow;
import com.interview.experienced.applicant.entity.ExpApplicant;
import com.interview.experienced.applicant.entity.ExpApplicantActivity;
import com.interview.experienced.applicant.entity.ExpApplicantCertificate;
import com.interview.experienced.applicant.entity.ExpApplicantEducation;
import com.interview.experienced.applicant.entity.ExpApplicantMotivation;
import com.interview.experienced.applicant.entity.ExpApplicantResearchCareer;
import com.interview.experienced.applicant.entity.ExpApplicantSeqRow;
import com.interview.experienced.applicant.entity.ExpApplicantWorkCareer;
import com.interview.experienced.applicant.mapper.ExperiencedApplicantQueryMapper;
import com.interview.experienced.applicant.repository.ExpApplicantActivityRepository;
import com.interview.experienced.applicant.repository.ExpApplicantCertificateRepository;
import com.interview.experienced.applicant.repository.ExpApplicantEducationRepository;
import com.interview.experienced.applicant.repository.ExpApplicantMotivationRepository;
import com.interview.experienced.applicant.repository.ExpApplicantRepository;
import com.interview.experienced.applicant.repository.ExpApplicantResearchCareerRepository;
import com.interview.experienced.applicant.repository.ExpApplicantWorkCareerRepository;
import com.interview.experienced.attachment.entity.ExpAttachment;
import com.interview.experienced.attachment.repository.ExpAttachmentRepository;
import com.interview.experienced.attachment.service.ExpAttachments;
import com.interview.experienced.generation.service.ExpBrief;
import com.interview.experienced.schedule.entity.ExpInterviewSchedule;
import com.interview.experienced.schedule.service.ExpInterviewSchedules;
import com.interview.experienced.sync.entity.ExpImport;
import com.interview.experienced.sync.repository.ExpImportRepository;
import com.interview.experienced.sync.service.ExpCompare;
import com.interview.user.service.PersonDirectory;

import lombok.RequiredArgsConstructor;

/**
 * 가져온 경력 지원자 정보를 읽고 쓴다.
 * - 지원자 정보 일곱 가지({@link ExpKinds#INFO})는 새 DB 구상의 표에 칸마다 저장한다(`docs/db-v2/20261204/experienced-db.md`. 2026-12-05).
 *   읽는 쪽에는 앞과 같은 칸 이름의 줄로 돌려준다({@link ExpRows}).
 * - 첨부파일은 새 구상의 표 `ITV_EXP_APLCNT_ATCH` 에 있다({@link ExpAttachments}). 목록의 줄은 그 표에서 만들어 돌려준다.
 * - 면접 일정은 새 구상의 표 둘에 있다({@link ExpInterviewSchedules}). 줄은 그 표에서 만들어 돌려준다.
 * 요청 하나를 처리하는 동안에는 {@link Snapshot} 하나를 만들어 같은 줄을 여러 번 읽지 않는다.
 */
@Component
@RequiredArgsConstructor
public class ExpStore {

    private final ExpApplicantRepository applicantRepository;
    private final ExpApplicantEducationRepository educationRepository;
    private final ExpApplicantWorkCareerRepository workRepository;
    private final ExpApplicantResearchCareerRepository researchRepository;
    private final ExpApplicantCertificateRepository certificateRepository;
    private final ExpApplicantActivityRepository activityRepository;
    private final ExpApplicantMotivationRepository motivationRepository;
    private final ExpAttachmentRepository attachmentRepository;
    private final ExpImportRepository importRepository;
    private final ExpInterviewSchedules schedules;
    private final ExperiencedProperties props;
    private final PersonDirectory people;
    private final ExperiencedApplicantQueryMapper applicantQueryMapper;

    /** 채용 전체를 읽는다. */
    public Snapshot snapshot() {
        return new Snapshot(null, false);
    }

    /**
     * 그 지원자들의 줄만 읽는다(목록의 한 쪽처럼 몇 명만 볼 때. 2026-12-06). 다른 지원자의 줄은 없는 것으로 보인다.
     * 줄의 모양과 순서, 숨기기 · 마감 규칙은 전체를 읽을 때와 같다.
     */
    public Snapshot snapshot(Collection<String> applicantIds) {
        return new Snapshot(new ArrayList<String>(new TreeSet<String>(applicantIds)), false);
    }

    /** 지원자 한 명의 줄만 읽는다(팝업 · 다시 만들기 · 사전 리포트 만들기처럼 한 명을 다룰 때. 2026-12-07). */
    public Snapshot one(String applicantId) {
        return snapshot(java.util.Collections.singletonList(applicantId));
    }

    /**
     * 면접 한 건(면접 키 EIV…)의 지원자 줄만 읽는다(면접 전 · 면접 후 화면, 면접 평가 상세. 2026-12-07).
     * 없거나 지운 면접이면 아무 지원자도 읽지 않는다(그 면접을 찾지 못해 404 가 된다).
     */
    public Snapshot forInterview(String interviewId) {
        String applicantId = schedules.applicantOf(interviewId);
        return snapshot(applicantId == null ? java.util.Collections.<String>emptyList() : java.util.Collections.singletonList(applicantId));
    }

    /**
     * 전체 지원자의 상태를 가르는 데 필요한 좁은 줄만 읽는다(2026-12-06. 조회 매퍼 ExperiencedApplicantQueryMapper).
     * 지원자 줄에는 applicant_id · name · applicant_type · apply_dept_name · first_received_at 만, 면접 일정 줄에는 interview_id · interview_key · applicant_id · interview_type ·
     * interview_date · start_time · end_time · match_status · agent_id 만 있다. 다른 종류의 줄은 읽을 수 없다(읽으면 오류). 숨기는 지원자의 줄은 SQL 에서 이미 빠진다.
     */
    public Snapshot stateSnapshot() {
        return new Snapshot(null, true);
    }

    /** 불러온 적이 있는가(성공한 불러오기가 있거나 지원자가 있다). */
    public boolean anySync() {
        return importRepository.existsByStatus(ExpImport.SUCCEEDED) || applicantRepository.count() > 0;
    }

    /** 성공한 가장 최근의 지원자 정보 불러오기. 없으면 null. */
    public ExpImport lastImport() {
        return lastImport(ExpImport.KIND_APPLICANT);
    }

    /** 그 종류(지원자 정보 · 면접 일정)의, 성공한 가장 최근의 불러오기. 없으면 null. */
    public ExpImport lastImport(String kind) {
        return importRepository.findFirstByKindAndStatusAndDeletedFalseOrderByCreatedAtDescIdDesc(kind, ExpImport.SUCCEEDED).orElse(null);
    }

    /**
     * 마지막으로 불러온 기록. 불러온 적이 없으면 JSON null.
     * { importId, at, by, applicants(뷰에서 받은 지원자 수), added(새로 받음), existing(이미 있어 건너뜀), untyped(유형을 정할 수 없음),
     *   attachments(새 지원자의 첨부파일 수), interviews(받은 면접 일정 수), scheduleAlerts(맞춘 결과가 MATCHED 가 아닌 면접 일정 수),
     *   kept(면접일이 지나 일정을 그대로 두는 지원자 수) }
     */
    public JsonNode syncView(Snapshot data) {
        int kept = 0;
        for (ObjectNode r : data.rows(ExpKinds.APPLICANT)) {
            if (data.closed(s(r, "applicant_id"))) {
                kept++;
            }
        }
        return syncView(kept);
    }

    /** kept(면접일이 지나 일정을 그대로 두는 지원자 수)를 받아 만든다(스냅숏으로 센 것과 조회 매퍼로 센 것이 같은 모양을 내게 한 곳에 둔다. 2026-12-06). */
    public JsonNode syncView(int kept) {
        ExpImport last = lastImport();
        if (last == null) {
            return NullNode.getInstance();
        }
        ObjectNode o = Json.object();
        o.put("importId", last.getId());
        o.put("at", ExpViews.iso(last.getFinishedAt()));
        o.put("by", nameOf(last.getCreatedBy()));
        o.put("applicants", count(last.getReceivedApplicantCount()));
        o.put("added", count(last.getNewApplicantCount()));
        // 수정된 지원자 수(2026-12-17. 받은 내용이 달라 지우고 새로 만들었다)
        o.put("updated", count(last.getUpdatedApplicantCount()));
        o.put("existing", count(last.getExistingApplicantCount()));
        // existing 의 새 이름(목업과 같다. 2026-12-06). 프런트가 옮기면 existing 을 지운다
        o.put("skipped", count(last.getExistingApplicantCount()));
        o.put("untyped", count(last.getUntypedApplicantCount()));
        o.put("attachments", count(last.getNewAttachmentCount()));
        // 면접 일정은 따로 받는다(2026-12-17): 성공한 가장 최근의 면접 일정 받기의 수
        ExpImport schedule = lastImport(ExpImport.KIND_SCHEDULE);
        o.put("interviews", schedule == null ? 0 : count(schedule.getReceivedScheduleCount()));
        o.put("scheduleAlerts", schedule == null ? 0 : count(schedule.getScheduleAlertCount()));
        o.put("kept", kept);
        return o;
    }

    /** 성공한 가장 최근의 면접 일정 받기: { importId, at, by, interviews, scheduleAlerts }. 없으면 JSON null(2026-12-17). */
    public JsonNode scheduleSyncView() {
        ExpImport last = lastImport(ExpImport.KIND_SCHEDULE);
        if (last == null) {
            return NullNode.getInstance();
        }
        ObjectNode o = Json.object();
        o.put("importId", last.getId());
        o.put("at", ExpViews.iso(last.getFinishedAt()));
        o.put("by", nameOf(last.getCreatedBy()));
        o.put("interviews", count(last.getReceivedScheduleCount()));
        o.put("scheduleAlerts", count(last.getScheduleAlertCount()));
        return o;
    }

    private static int count(Integer v) {
        return v == null ? 0 : v.intValue();
    }

    /** 사번 → 이름. 작업이 넣은 줄(SYSTEM)은 "시스템", 사내 사람 정보에 없으면 "-". */
    public String nameOf(String employeeNo) {
        if (AuditedRow.SYSTEM.equals(employeeNo)) {
            return "시스템";
        }
        String name = people.nameOf(employeeNo);
        return name == null ? "-" : name;
    }

    /** 받지만 저장하지 않는 블라인드 항목의 이름(gender, nationality. 겹치지 않게. 병역은 2026-12-15 부터 저장만 한다). */
    public List<String> blindedFields() {
        List<String> names = new ArrayList<String>();
        for (String column : props.getBlindColumns()) {
            String name = ExpBrief.blindName(column);
            if (!names.contains(name)) {
                names.add(name);
            }
        }
        return names;
    }

    /** 우리 쪽에 있는 지원자ID 전부(지움 표시한 줄 포함). */
    Set<String> knownApplicants() {
        return new HashSet<String>(applicantRepository.findAllNumbers());
    }

    /**
     * 받은 지원자 줄의 채용담당자(recruiter_code)를 사내 USERS 의 녹스아이디로 바꿔 둔다(2026-12-19 사용자 규칙: 계정은 USERS 에서 찾은
     * 녹스아이디만 넣는다. 채용담당자도 녹스아이디로 내려온다). 대소문자를 가리지 않고 찾아 USERS 의 값으로 줄을 고치므로, 저장과
     * 비교({@link #same})가 모두 그 값으로 된다. 빈 값은 그대로 둔다. 재직 · 휴직자 가운데 없으면 저장하지 않고 멈춘다(409 EXP_RECRUITER_NOT_FOUND).
     */
    public void resolveRecruiters(List<ObjectNode> applicants) {
        Set<String> asked = new java.util.LinkedHashSet<String>();
        for (ObjectNode r : applicants) {
            String raw = ExpRows.fit(r, "recruiter_code", 75);
            if (raw != null) {
                asked.add(raw);
            }
        }
        Map<String, PersonDirectory.Person> found = people.resolveAll(asked);
        List<String> missing = new ArrayList<String>();
        for (ObjectNode r : applicants) {
            String raw = ExpRows.fit(r, "recruiter_code", 75);
            if (raw == null) {
                continue;
            }
            PersonDirectory.Person p = found.get(raw);
            if (p == null) {
                missing.add("지원자 " + s(r, "applicant_id") + " " + raw);
            } else {
                r.put("recruiter_code", p.getEmployeeNo());
            }
        }
        if (!missing.isEmpty()) {
            throw new com.interview.common.ApiException(org.springframework.http.HttpStatus.CONFLICT, "EXP_RECRUITER_NOT_FOUND", "채용 시스템의 지원자 정보에 사내 인사 정보(재직 · 휴직)에서 찾을 수 없는 채용담당자 Knox ID 가 "
                    + missing.size() + "건 있습니다: " + ExpRows.some(missing) + ". 저장하지 않고 멈췄습니다. 채용 시스템에서 고친 뒤 다시 가져와 주세요.");
        }
    }

    /** 우리 쪽에 있는 지원자 전부의 지원자ID(지움 표시한 줄 포함). 불러올 때 새 지원자인지 가른다. */
    public Set<String> knownApplicantIds() {
        return new HashSet<String>(applicantRepository.findAllIds());
    }

    /**
     * 다시 받은 지원자의 정보 일곱 가지가 우리 DB 의 것과 모두 같은지(2026-12-17). 받은 줄을 저장할 때와 같은 변환으로 엔티티로 만들어
     * 칸마다 비교한다({@link ExpCompare}). 하나라도 다르거나 줄 수가 다르면 false. 지움 표시한 지원자는 건드리지 않게 true.
     * 첨부파일 목록은 {@link ExpAttachments#sameFiles} 가 따로 비교한다.
     */
    public boolean same(ObjectNode applicant, Map<String, List<ObjectNode>> details) {
        ExpApplicant a = ExpRows.applicant(applicant);
        String id = a.getApplicantNumber();
        ExpApplicant old = applicantRepository.findById(id).orElse(null);
        if (old == null || old.isDeleted()) {
            return true;
        }
        if (!ExpCompare.content(old, ExpCompare.APPLICANT_SKIP).equals(ExpCompare.content(a, ExpCompare.APPLICANT_SKIP))) {
            return false;
        }
        Details d = build(id, details, AuditedRow.SYSTEM, Times.now());
        List<String> one = java.util.Collections.singletonList(id);
        return ExpCompare.sameRows(educationRepository.findByApplicantNumberInAndDeletedFalseOrderByApplicantNumberAscSequenceNumberAsc(one), d.educations)
                && ExpCompare.sameRows(workRepository.findByApplicantNumberInAndDeletedFalseOrderByApplicantNumberAscSequenceNumberAsc(one), d.works)
                && ExpCompare.sameRows(researchRepository.findByApplicantNumberInAndDeletedFalseOrderByApplicantNumberAscSequenceNumberAsc(one), d.researches)
                && ExpCompare.sameRows(certificateRepository.findByApplicantNumberInAndDeletedFalseOrderByApplicantNumberAscSequenceNumberAsc(one), d.certificates)
                && ExpCompare.sameRows(activityRepository.findByApplicantNumberInAndDeletedFalseOrderByApplicantNumberAscSequenceNumberAsc(one), d.activities)
                && ExpCompare.sameRows(motivationRepository.findByApplicantNumberInAndDeletedFalseOrderByApplicantNumberAscSequenceNumberAsc(one), d.motivations);
    }

    /**
     * 새 지원자 한 명의 일곱 표 줄을 넣는다. details: 종류({@link ExpKinds#DETAILS}) → 그 지원자의 줄(받은 순서대로).
     * 순번은 줄의 seq 를 쓰고, 없거나 그 지원자 안에서 겹치면 서버가 매긴다. 지원동기는 받은 순서대로 1부터 매긴다.
     */
    public void add(ObjectNode applicant, String type, Map<String, List<ObjectNode>> details, String who, LocalDateTime now) {
        ExpApplicant a = ExpRows.applicant(applicant);
        String id = a.getApplicantNumber();
        a.setApplicantType(type);
        a.setFresh(true);
        a.stamp(who, now);
        applicantRepository.save(a);
        saveDetails(id, details, who, now);
    }

    /**
     * 수정된 지원자 한 명의 정보를 새로 받은 내용으로 바꾼다(2026-12-17): 기본사항은 그 줄을 고치고(처음 받은 때 = 등록일은 그대로),
     * 여섯 표(학력 ~ 지원동기)는 그 지원자의 줄을 실제로 지우고 새로 넣는다. 유형도 새 학력 · 근무경력으로 다시 정한 값을 넣는다.
     */
    public void update(ObjectNode applicant, String type, Map<String, List<ObjectNode>> details, String who, LocalDateTime now) {
        ExpApplicant a = ExpRows.applicant(applicant);
        String id = a.getApplicantNumber();
        ExpApplicant old = applicantRepository.findById(id).orElseThrow(() -> new IllegalStateException("지원자가 없습니다: " + id));
        old.setName(a.getName());
        old.setSourcingChannel(a.getSourcingChannel());
        old.setApplyDepartmentCode(a.getApplyDepartmentCode());
        old.setApplyDepartmentName(a.getApplyDepartmentName());
        // JD 를 찾을 코드 넷(2026-12-18). 비교(ExpCompare)에 들어가므로 빠지면 다음 불러오기마다 다시 "수정됨"이 된다
        old.setDepartmentCode(a.getDepartmentCode());
        old.setLargeJobCode(a.getLargeJobCode());
        old.setMiddleJobCode(a.getMiddleJobCode());
        old.setSmallJobCode(a.getSmallJobCode());
        old.setRecruiterId(a.getRecruiterId());
        old.setDataBaseAt(a.getDataBaseAt());
        old.setSourceUpdatedAt(a.getSourceUpdatedAt());
        old.setMilitaryServiceStatus(a.getMilitaryServiceStatus());
        old.setMilitaryPeriod(a.getMilitaryPeriod());
        old.setApplicantType(type);
        old.touch(who, now);
        applicantRepository.saveAndFlush(old);
        educationRepository.deleteByApplicant(id);
        workRepository.deleteByApplicant(id);
        researchRepository.deleteByApplicant(id);
        certificateRepository.deleteByApplicant(id);
        activityRepository.deleteByApplicant(id);
        motivationRepository.deleteByApplicant(id);
        saveDetails(id, details, who, now);
    }

    private void saveDetails(String id, Map<String, List<ObjectNode>> details, String who, LocalDateTime now) {
        Details d = build(id, details, who, now);
        educationRepository.saveAll(d.educations);
        workRepository.saveAll(d.works);
        researchRepository.saveAll(d.researches);
        certificateRepository.saveAll(d.certificates);
        activityRepository.saveAll(d.activities);
        motivationRepository.saveAll(d.motivations);
    }

    /** 받은 여섯 가지 정보를 저장할 모양(엔티티)으로 만든 것. 저장할 때와 비교할 때 같은 것을 쓴다. */
    private static final class Details {
        final List<ExpApplicantEducation> educations = new ArrayList<ExpApplicantEducation>();
        final List<ExpApplicantWorkCareer> works = new ArrayList<ExpApplicantWorkCareer>();
        final List<ExpApplicantResearchCareer> researches = new ArrayList<ExpApplicantResearchCareer>();
        final List<ExpApplicantCertificate> certificates = new ArrayList<ExpApplicantCertificate>();
        final List<ExpApplicantActivity> activities = new ArrayList<ExpApplicantActivity>();
        final List<ExpApplicantMotivation> motivations = new ArrayList<ExpApplicantMotivation>();
    }

    private static Details build(String id, Map<String, List<ObjectNode>> details, String who, LocalDateTime now) {
        Details d = new Details();
        for (ObjectNode r : of(details, ExpKinds.EDUCATION)) {
            d.educations.add(ExpRows.education(r));
        }
        number(d.educations, of(details, ExpKinds.EDUCATION), false, id, who, now);
        for (ObjectNode r : of(details, ExpKinds.WORK)) {
            d.works.add(ExpRows.work(r));
        }
        number(d.works, of(details, ExpKinds.WORK), false, id, who, now);
        for (ObjectNode r : of(details, ExpKinds.RESEARCH)) {
            d.researches.add(ExpRows.research(r));
        }
        number(d.researches, of(details, ExpKinds.RESEARCH), false, id, who, now);
        for (ObjectNode r : of(details, ExpKinds.CERT)) {
            d.certificates.add(ExpRows.certificate(r));
        }
        number(d.certificates, of(details, ExpKinds.CERT), false, id, who, now);
        for (ObjectNode r : of(details, ExpKinds.ACTIVITY)) {
            d.activities.add(ExpRows.activity(r));
        }
        number(d.activities, of(details, ExpKinds.ACTIVITY), false, id, who, now);
        for (ObjectNode r : of(details, ExpKinds.MOTIVATION)) {
            d.motivations.add(ExpRows.motivation(r));
        }
        number(d.motivations, of(details, ExpKinds.MOTIVATION), true, id, who, now);
        return d;
    }

    private static List<ObjectNode> of(Map<String, List<ObjectNode>> details, String kind) {
        List<ObjectNode> list = details == null ? null : details.get(kind);
        return list == null ? new ArrayList<ObjectNode>() : list;
    }

    /** 줄마다 키(지원자ID, 순번)와 끝 다섯 칸을 채운다. ownNumbers: 받은 순번을 쓰지 않고 1부터 매긴다. */
    private static <T extends ExpApplicantSeqRow> List<T> number(List<T> entities, List<ObjectNode> rows, boolean ownNumbers, String applicantId,
            String who, LocalDateTime now) {
        Set<Integer> used = new HashSet<Integer>();
        int max = 0;
        for (int i = 0; i < entities.size(); i++) {
            int seq = ownNumbers ? 0 : n(rows.get(i), "seq");
            if (seq <= 0 || used.contains(Integer.valueOf(seq))) {
                seq = max + 1;
            }
            used.add(Integer.valueOf(seq));
            max = Math.max(max, seq);
            T e = entities.get(i);
            e.setApplicantNumber(applicantId);
            e.setSequenceNumber(Integer.valueOf(seq));
            e.setFresh(true);
            e.stamp(who, now);
        }
        return entities;
    }

    // ---- 줄에서 값을 꺼내는 도우미 ----

    public static String s(JsonNode row, String key) {
        JsonNode v = row == null ? null : row.get(key);
        return v == null || v.isNull() ? "" : v.asText("").trim();
    }

    public static int n(JsonNode row, String key) {
        JsonNode v = row == null ? null : row.get(key);
        if (v == null || v.isNull()) {
            return 0;
        }
        if (v.isNumber()) {
            return v.asInt();
        }
        try {
            return (int) Math.round(Double.parseDouble(v.asText("").trim()));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    public static String join(String sep, String... parts) {
        StringBuilder sb = new StringBuilder();
        for (String part : parts) {
            if (part == null || part.isEmpty()) {
                continue;
            }
            if (sb.length() > 0) {
                sb.append(sep);
            }
            sb.append(part);
        }
        return sb.toString();
    }

    /** "YYYY-MM-DD" → "YYYY-MM" */
    public static String ym(String date) {
        return date == null ? "" : date.length() > 7 ? date.substring(0, 7) : date;
    }

    /** 요청 하나 동안 읽은 줄을 들고 있는다. */
    public class Snapshot {

        private final Map<String, List<ObjectNode>> rows = new HashMap<String, List<ObjectNode>>();
        private final Map<String, List<ObjectNode>> raw = new HashMap<String, List<ObjectNode>>();
        private Set<String> hidden;
        private final Map<String, Map<String, List<ObjectNode>>> byApplicant = new HashMap<String, Map<String, List<ObjectNode>>>();
        private Map<String, String> lastDates;
        final String today = Times.today().toString();
        /** 읽을 지원자(지원자 ID 순). null 이면 전부. */
        private final List<String> scope;
        /** 상태를 가르는 좁은 줄만 읽는가. */
        private final boolean statesOnly;

        Snapshot(List<String> scope, boolean statesOnly) {
            this.scope = scope;
            this.statesOnly = statesOnly;
        }

        /** 받지만 저장하지 않는 블라인드 항목의 이름. */
        public List<String> blinded() {
            return blindedFields();
        }

        /** 그 종류의 줄(가져온 적이 없으면 빈 목록). 숨긴 지원자({@link #hidden})의 줄은 뺀다. 돌려준 목록과 줄은 고치지 않는다. */
        public List<ObjectNode> rows(String kind) {
            List<ObjectNode> list = rows.get(kind);
            if (list == null) {
                Set<String> hid = hidden();
                list = new ArrayList<ObjectNode>();
                for (ObjectNode r : rawRows(kind)) {
                    if (!hid.contains(s(r, "applicant_id"))) {
                        list.add(r);
                    }
                }
                rows.put(kind, list);
            }
            return list;
        }

        private List<ObjectNode> rawRows(String kind) {
            List<ObjectNode> list = raw.get(kind);
            if (list == null) {
                list = stored(kind);
                raw.put(kind, list);
            }
            return list;
        }

        /**
         * 숨기는 지원자: 유형이 있고 마지막 면접일 + {@code app.experienced.hide-days}(기본 30)일이 오늘보다 앞이다(2026-12-06. API 명세 11.2).
         * 마지막 면접일은 맞춰진(MATCHED) 일정만으로 본다(설계 experienced-db.md 2절 4번. 2026-12-07): 겹친 일정 · 없는 면접 종류의 일정은 세지 않는다.
         * 저장하지 않고 읽을 때 센다. 유형이 없는 지원자는 숨기지 않는다.
         */
        public Set<String> hidden() {
            if (hidden == null) {
                Set<String> typed = new HashSet<String>();
                for (ObjectNode a : rawRows(ExpKinds.APPLICANT)) {
                    if (!s(a, "applicant_type").isEmpty()) {
                        typed.add(s(a, "applicant_id"));
                    }
                }
                Map<String, String> last = new HashMap<String, String>();
                for (ObjectNode r : rawRows(ExpKinds.INTERVIEW)) {
                    String id = s(r, "applicant_id");
                    String date = s(r, "interview_date");
                    if (typed.contains(id) && ExpInterviewSchedule.MATCHED.equals(s(r, "match_status")) && !date.isEmpty()
                            && (last.get(id) == null || last.get(id).compareTo(date) < 0)) {
                        last.put(id, date);
                    }
                }
                Set<String> out = new HashSet<String>();
                for (Map.Entry<String, String> e : last.entrySet()) {
                    try {
                        if (java.time.LocalDate.parse(e.getValue()).plusDays(props.getHideDays()).isBefore(Times.today())) {
                            out.add(e.getKey());
                        }
                    } catch (java.time.format.DateTimeParseException ignored) {
                        // 날짜 꼴이 아니면 숨기지 않는다
                    }
                }
                hidden = out;
            }
            return hidden;
        }

        /** 그 지원자의 군 복무 기간을 공백 계산에 넣는다. 병역 값은 줄({@link #rows})에 넣지 않는다: 줄은 화면과 AI 로 간다. */
        public void countMilitary(String applicantNumber, com.interview.agentconfig.service.ApplicantMonths months) {
            applicantRepository.findById(applicantNumber)
                    .ifPresent(a -> months.military(a.getMilitaryServiceStatus(), a.getMilitaryPeriod()));
        }

        /** 새 표에서 읽은 줄: 지우지 않은 것, 지원자ID · 순번 순. */
        private List<ObjectNode> stored(String kind) {
            if (statesOnly) {
                return states(kind);
            }
            if (scope != null) {
                return scoped(kind);
            }
            List<ObjectNode> list = new ArrayList<ObjectNode>();
            if (ExpKinds.APPLICANT.equals(kind)) {
                for (ExpApplicant a : applicantRepository.findByDeletedFalseOrderByApplicantNumberAsc()) {
                    list.add(ExpRows.row(a));
                }
            } else if (ExpKinds.EDUCATION.equals(kind)) {
                for (ExpApplicantEducation e : educationRepository.findByDeletedFalseOrderByApplicantNumberAscSequenceNumberAsc()) {
                    list.add(ExpRows.row(e));
                }
            } else if (ExpKinds.WORK.equals(kind)) {
                for (ExpApplicantWorkCareer e : workRepository.findByDeletedFalseOrderByApplicantNumberAscSequenceNumberAsc()) {
                    list.add(ExpRows.row(e));
                }
            } else if (ExpKinds.RESEARCH.equals(kind)) {
                for (ExpApplicantResearchCareer e : researchRepository.findByDeletedFalseOrderByApplicantNumberAscSequenceNumberAsc()) {
                    list.add(ExpRows.row(e));
                }
            } else if (ExpKinds.CERT.equals(kind)) {
                for (ExpApplicantCertificate e : certificateRepository.findByDeletedFalseOrderByApplicantNumberAscSequenceNumberAsc()) {
                    list.add(ExpRows.row(e));
                }
            } else if (ExpKinds.ACTIVITY.equals(kind)) {
                for (ExpApplicantActivity e : activityRepository.findByDeletedFalseOrderByApplicantNumberAscSequenceNumberAsc()) {
                    list.add(ExpRows.row(e));
                }
            } else if (ExpKinds.ATTACHMENT.equals(kind)) {
                // 첨부파일 목록의 줄(원본 정보와, 제대로 뽑힌 글). 받기 · 추출의 상태는 ExpAttachments 가 준다
                for (ExpAttachment e : attachmentRepository.findByDeletedFalseOrderByApplicantNumberAscSequenceNumberAsc()) {
                    list.add(attachmentRow(e));
                }
            } else if (ExpKinds.INTERVIEW.equals(kind)) {
                list.addAll(schedules.rows());
            } else if (ExpKinds.MOTIVATION.equals(kind)) {
                for (ExpApplicantMotivation e : motivationRepository.findByDeletedFalseOrderByApplicantNumberAscSequenceNumberAsc()) {
                    list.add(ExpRows.row(e));
                }
            }
            return list;
        }

        private ObjectNode attachmentRow(ExpAttachment e) {
            ObjectNode r = Json.object();
            r.put("applicant_id", e.getApplicantNumber());
            r.put("seq", e.getSequenceNumber().intValue());
            r.put("doc_type", e.getDocumentType());
            r.put("file_name", e.getFileName());
            r.put("file_size", e.getFileSize());
            // Agent 로 가는 「첨부파일.내용」(2026-12-23). 제대로 뽑힌 글만: 사전 리포트의 쓰임 USED 와 같다(ExpGeneration.usageOf)
            r.put("content", ExpAttachment.OK.equals(e.getStatus()) ? e.getText() : null);
            return r;
        }

        /** 그 지원자들의 줄만: {@link #stored} 와 같은 모양 · 같은 순서(지원자ID · 순번 순. scope 가 지원자ID 순이라 나눠 읽어도 순서가 같다). */
        private List<ObjectNode> scoped(String kind) {
            List<ObjectNode> list = new ArrayList<ObjectNode>();
            if (ExpKinds.INTERVIEW.equals(kind)) {
                list.addAll(schedules.rows(scope));
                return list;
            }
            for (List<String> ids : Chunks.of(scope)) {
                if (ExpKinds.APPLICANT.equals(kind)) {
                    for (ExpApplicant a : applicantRepository.findByApplicantNumberInAndDeletedFalseOrderByApplicantNumberAsc(ids)) {
                        list.add(ExpRows.row(a));
                    }
                } else if (ExpKinds.EDUCATION.equals(kind)) {
                    for (ExpApplicantEducation e : educationRepository.findByApplicantNumberInAndDeletedFalseOrderByApplicantNumberAscSequenceNumberAsc(ids)) {
                        list.add(ExpRows.row(e));
                    }
                } else if (ExpKinds.WORK.equals(kind)) {
                    for (ExpApplicantWorkCareer e : workRepository.findByApplicantNumberInAndDeletedFalseOrderByApplicantNumberAscSequenceNumberAsc(ids)) {
                        list.add(ExpRows.row(e));
                    }
                } else if (ExpKinds.RESEARCH.equals(kind)) {
                    for (ExpApplicantResearchCareer e : researchRepository.findByApplicantNumberInAndDeletedFalseOrderByApplicantNumberAscSequenceNumberAsc(ids)) {
                        list.add(ExpRows.row(e));
                    }
                } else if (ExpKinds.CERT.equals(kind)) {
                    for (ExpApplicantCertificate e : certificateRepository.findByApplicantNumberInAndDeletedFalseOrderByApplicantNumberAscSequenceNumberAsc(ids)) {
                        list.add(ExpRows.row(e));
                    }
                } else if (ExpKinds.ACTIVITY.equals(kind)) {
                    for (ExpApplicantActivity e : activityRepository.findByApplicantNumberInAndDeletedFalseOrderByApplicantNumberAscSequenceNumberAsc(ids)) {
                        list.add(ExpRows.row(e));
                    }
                } else if (ExpKinds.ATTACHMENT.equals(kind)) {
                    for (ExpAttachment e : attachmentRepository.findByApplicantNumberInAndDeletedFalseOrderByApplicantNumberAscSequenceNumberAsc(ids)) {
                        list.add(attachmentRow(e));
                    }
                } else if (ExpKinds.MOTIVATION.equals(kind)) {
                    for (ExpApplicantMotivation e : motivationRepository.findByApplicantNumberInAndDeletedFalseOrderByApplicantNumberAscSequenceNumberAsc(ids)) {
                        list.add(ExpRows.row(e));
                    }
                }
            }
            return list;
        }

        /** 상태를 가르는 좁은 줄(조회 매퍼). 지원자와 면접 일정만 있다. */
        private List<ObjectNode> states(String kind) {
            LocalDateTime hideBefore = Times.today().minusDays(props.getHideDays()).atStartOfDay();
            List<ObjectNode> list = new ArrayList<ObjectNode>();
            if (ExpKinds.APPLICANT.equals(kind)) {
                for (ExpApplicantStateRow a : applicantQueryMapper.findApplicants(hideBefore)) {
                    ObjectNode r = Json.object();
                    r.put("applicant_id", a.getApplicantNumber());
                    r.put("name", a.getName());
                    r.put("applicant_type", a.getApplicantType());
                    r.put("apply_dept_name", a.getApplyDepartmentName());
                    r.put("first_received_at", a.getFirstReceivedAt() == null ? "" : a.getFirstReceivedAt().toString());
                    list.add(r);
                }
            } else if (ExpKinds.INTERVIEW.equals(kind)) {
                for (ExpApplicantStateRow e : applicantQueryMapper.findSchedules(hideBefore)) {
                    ObjectNode r = Json.object();
                    r.put("interview_id", e.getScheduleNumber());
                    r.put("interview_key", e.getInterviewId());
                    r.put("applicant_id", e.getApplicantNumber());
                    r.put("interview_type", e.getInterviewKindCode());
                    r.put("interview_date", e.getStartAt().toLocalDate().toString());
                    // 시작 · 끝 시각(2026-12-21. HR면접이 기술면접을 기다리는지 가를 때 쓴다. ExpQuestions)
                    r.put("start_time", e.getStartAt().toLocalTime().toString());
                    r.put("end_time", e.getEndAt() == null ? "" : e.getEndAt().toLocalTime().toString());
                    r.put("match_status", e.getMatchStatus());
                    r.put("agent_id", e.getAgentId());
                    list.add(r);
                }
            } else {
                throw new IllegalStateException("좁은 줄로는 지원자와 면접 일정만 읽을 수 있습니다: " + kind);
            }
            return list;
        }

        /** 지원자 ID → 그 지원자의 줄(받은 순서대로). */
        Map<String, List<ObjectNode>> byApplicant(String kind) {
            Map<String, List<ObjectNode>> map = byApplicant.get(kind);
            if (map == null) {
                map = group(rows(kind));
                byApplicant.put(kind, map);
            }
            return map;
        }

        public List<ObjectNode> of(String kind, String applicantId) {
            List<ObjectNode> list = byApplicant(kind).get(applicantId);
            return list == null ? new ArrayList<ObjectNode>() : list;
        }

        public ObjectNode applicant(String applicantId) {
            List<ObjectNode> list = of(ExpKinds.APPLICANT, applicantId);
            return list.isEmpty() ? null : list.get(0);
        }

        /** 그 지원자의 마지막 면접일(맞춰진 일정 가운데 가장 늦은 날. 첨부 · 질문의 잠금이 이 날로 정해진다). 맞춰진 일정이 없으면 null. */
        String lastInterviewDate(String applicantId) {
            if (lastDates == null) {
                lastDates = new HashMap<String, String>();
                for (ObjectNode r : rows(ExpKinds.INTERVIEW)) {
                    String date = s(r, "interview_date");
                    String id = s(r, "applicant_id");
                    if (ExpInterviewSchedule.MATCHED.equals(s(r, "match_status")) && !date.isEmpty()
                            && (lastDates.get(id) == null || lastDates.get(id).compareTo(date) < 0)) {
                        lastDates.put(id, date);
                    }
                }
            }
            return lastDates.get(applicantId);
        }

        /** 면접일이 지났는가(마지막 면접일 다음 날부터). 맞춰진 일정이 없으면 지나지 않은 것이다. */
        public boolean closed(String applicantId) {
            String date = lastInterviewDate(applicantId);
            return date != null && date.compareTo(today) < 0;
        }

        /** 그 지원자 · 그 면접 종류 코드의 면접 일정 줄(맞춘 일정이 먼저). 없으면 null. */
        public ObjectNode interviewRow(String applicantId, String interviewType) {
            ObjectNode first = null;
            for (ObjectNode r : of(ExpKinds.INTERVIEW, applicantId)) {
                if (!interviewType.equals(s(r, "interview_type"))) {
                    continue;
                }
                if (ExpInterviewSchedule.MATCHED.equals(s(r, "match_status"))) {
                    return r;
                }
                if (first == null) {
                    first = r;
                }
            }
            return first;
        }
    }

    /** 지원자 ID → 그 지원자의 줄(받은 순서대로). */
    public static Map<String, List<ObjectNode>> group(List<ObjectNode> rows) {
        Map<String, List<ObjectNode>> map = new LinkedHashMap<String, List<ObjectNode>>();
        if (rows == null) {
            return map;
        }
        for (ObjectNode r : rows) {
            String id = s(r, "applicant_id");
            List<ObjectNode> list = map.get(id);
            if (list == null) {
                list = new ArrayList<ObjectNode>();
                map.put(id, list);
            }
            list.add(r);
        }
        return map;
    }
}
