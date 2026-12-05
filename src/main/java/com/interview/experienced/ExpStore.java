package com.interview.experienced;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Component;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.NullNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.agentconfig.AuditedRow;
import com.interview.common.Times;
import com.interview.common.json.Json;
import com.interview.user.UserAccount;
import com.interview.user.UserService;

import lombok.RequiredArgsConstructor;

/**
 * 가져온 경력 지원자 정보를 읽고 쓴다.
 * - 지원자 정보 일곱 가지({@link ExpKinds#INFO})는 새 DB 구상의 표에 칸마다 저장한다(`docs/db-v2/20261204/experienced-db.md`. 2026-12-05).
 *   읽는 쪽에는 앞과 같은 칸 이름의 줄로 돌려준다({@link ExpRows}).
 * - 첨부파일은 새 구상의 표 `experienced_applicant_attachment` 에 있다({@link ExpAttachments}). 목록의 줄은 그 표에서 만들어 돌려준다.
 * - 면접 일정은 새 구상의 표 둘에 있다({@link ExpInterviewSchedules}). 줄은 그 표에서 만들어 돌려준다.
 * - 앞 판이 줄을 JSON 으로 저장하던 표(IV_EX_TABLE)는 서버가 뜰 때 새 표로 옮길 때만 읽는다({@link #oldRows}).
 * 요청 하나를 처리하는 동안에는 {@link Snapshot} 하나를 만들어 같은 줄을 여러 번 읽지 않는다.
 */
@Component
@RequiredArgsConstructor
class ExpStore {

    private final ExpTableRepository tableRepository;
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
    private final UserService userService;

    Snapshot snapshot() {
        return new Snapshot();
    }

    /** 불러온 적이 있는가(성공한 불러오기가 있거나 지원자가 있다). */
    boolean anySync() {
        return importRepository.existsByStatus(ExpImport.SUCCEEDED) || applicantRepository.count() > 0;
    }

    /** 성공한 가장 최근의 불러오기. 없으면 null. */
    ExpImport lastImport() {
        return importRepository.findFirstByStatusAndDeletedFalseOrderByCreatedAtDescIdDesc(ExpImport.SUCCEEDED).orElse(null);
    }

    /**
     * 마지막으로 불러온 기록. 불러온 적이 없으면 JSON null.
     * { importId, at, by, applicants(뷰에서 받은 지원자 수), added(새로 받음), existing(이미 있어 건너뜀), untyped(유형을 정할 수 없음),
     *   attachments(새 지원자의 첨부파일 수), interviews(받은 면접 일정 수), scheduleAlerts(맞춘 결과가 MATCHED 가 아닌 면접 일정 수),
     *   kept(면접일이 지나 일정을 그대로 두는 지원자 수) }
     */
    JsonNode syncView(Snapshot data) {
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
        o.put("existing", count(last.getExistingApplicantCount()));
        // existing 의 새 이름(목업과 같다. 2026-12-06). 프런트가 옮기면 existing 을 지운다
        o.put("skipped", count(last.getExistingApplicantCount()));
        o.put("untyped", count(last.getUntypedApplicantCount()));
        o.put("attachments", count(last.getNewAttachmentCount()));
        o.put("interviews", count(last.getReceivedScheduleCount()));
        o.put("scheduleAlerts", count(last.getScheduleAlertCount()));
        int kept = 0;
        for (ObjectNode r : data.rows(ExpKinds.APPLICANT)) {
            if (data.closed(s(r, "applicant_id"))) {
                kept++;
            }
        }
        o.put("kept", kept);
        return o;
    }

    private static int count(Integer v) {
        return v == null ? 0 : v.intValue();
    }

    /** 사번 → 이름. 작업이 넣은 줄(SYSTEM)은 "시스템", 사용자 표에 없으면 "-". */
    String nameOf(String employeeNo) {
        if (AuditedRow.SYSTEM.equals(employeeNo)) {
            return "시스템";
        }
        UserAccount u = userService.findByEmployeeNo(employeeNo);
        return u == null || u.getName() == null || u.getName().isEmpty() ? "-" : u.getName();
    }

    /** 받지만 저장하지 않는 블라인드 항목의 이름(gender, nationality, military. 겹치지 않게). */
    List<String> blindedFields() {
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
     * 새 지원자 한 명의 일곱 표 줄을 넣는다. details: 종류({@link ExpKinds#DETAILS}) → 그 지원자의 줄(받은 순서대로).
     * 순번은 줄의 seq 를 쓰고, 없거나 그 지원자 안에서 겹치면 서버가 매긴다. 지원동기는 받은 순서대로 1부터 매긴다.
     */
    void add(String importId, ObjectNode applicant, String type, Map<String, List<ObjectNode>> details, String who, LocalDateTime now) {
        ExpApplicant a = ExpRows.applicant(applicant);
        String id = a.getApplicantNumber();
        a.setApplicantType(type);
        a.setImportId(importId);
        a.setFresh(true);
        a.stamp(who, now);
        applicantRepository.save(a);

        List<ExpApplicantEducation> educations = new ArrayList<ExpApplicantEducation>();
        for (ObjectNode r : of(details, ExpKinds.EDUCATION)) {
            educations.add(ExpRows.education(r));
        }
        educationRepository.saveAll(number(educations, of(details, ExpKinds.EDUCATION), false, id, who, now));
        List<ExpApplicantWorkCareer> works = new ArrayList<ExpApplicantWorkCareer>();
        for (ObjectNode r : of(details, ExpKinds.WORK)) {
            works.add(ExpRows.work(r));
        }
        workRepository.saveAll(number(works, of(details, ExpKinds.WORK), false, id, who, now));
        List<ExpApplicantResearchCareer> researches = new ArrayList<ExpApplicantResearchCareer>();
        for (ObjectNode r : of(details, ExpKinds.RESEARCH)) {
            researches.add(ExpRows.research(r));
        }
        researchRepository.saveAll(number(researches, of(details, ExpKinds.RESEARCH), false, id, who, now));
        List<ExpApplicantCertificate> certificates = new ArrayList<ExpApplicantCertificate>();
        for (ObjectNode r : of(details, ExpKinds.CERT)) {
            certificates.add(ExpRows.certificate(r));
        }
        certificateRepository.saveAll(number(certificates, of(details, ExpKinds.CERT), false, id, who, now));
        List<ExpApplicantActivity> activities = new ArrayList<ExpApplicantActivity>();
        for (ObjectNode r : of(details, ExpKinds.ACTIVITY)) {
            activities.add(ExpRows.activity(r));
        }
        activityRepository.saveAll(number(activities, of(details, ExpKinds.ACTIVITY), false, id, who, now));
        List<ExpApplicantMotivation> motivations = new ArrayList<ExpApplicantMotivation>();
        for (ObjectNode r : of(details, ExpKinds.MOTIVATION)) {
            motivations.add(ExpRows.motivation(r));
        }
        motivationRepository.saveAll(number(motivations, of(details, ExpKinds.MOTIVATION), true, id, who, now));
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

    /** 앞 판이 JSON 으로 저장한 그 종류의 줄(IV_EX_TABLE). 없으면 빈 목록. */
    List<ObjectNode> oldRows(String kind) {
        List<ObjectNode> list = new ArrayList<ObjectNode>();
        ExpTable t = tableRepository.findByKind(kind).orElse(null);
        if (t != null && t.getRows() != null && t.getRows().isArray()) {
            for (JsonNode r : t.getRows()) {
                if (r.isObject()) {
                    list.add((ObjectNode) r);
                }
            }
        }
        return list;
    }

    /** 앞 판이 JSON 으로 저장한 그 종류의 줄을 지운다(새 표로 옮긴 뒤). */
    void dropOld(String kind) {
        ExpTable t = tableRepository.findByKind(kind).orElse(null);
        if (t != null) {
            tableRepository.delete(t);
        }
    }

    // ---- 줄에서 값을 꺼내는 도우미 ----

    static String s(JsonNode row, String key) {
        JsonNode v = row == null ? null : row.get(key);
        return v == null || v.isNull() ? "" : v.asText("").trim();
    }

    static int n(JsonNode row, String key) {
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

    static String join(String sep, String... parts) {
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
    static String ym(String date) {
        return date == null ? "" : date.length() > 7 ? date.substring(0, 7) : date;
    }

    /** 요청 하나 동안 읽은 줄을 들고 있는다. */
    class Snapshot {

        private final Map<String, List<ObjectNode>> rows = new HashMap<String, List<ObjectNode>>();
        private final Map<String, List<ObjectNode>> raw = new HashMap<String, List<ObjectNode>>();
        private Set<String> hidden;
        private final Map<String, Map<String, List<ObjectNode>>> byApplicant = new HashMap<String, Map<String, List<ObjectNode>>>();
        private Map<String, String> lastDates;
        final String today = Times.today().toString();

        /** 받지만 저장하지 않는 블라인드 항목의 이름. */
        List<String> blinded() {
            return blindedFields();
        }

        /** 그 종류의 줄(가져온 적이 없으면 빈 목록). 숨긴 지원자({@link #hidden})의 줄은 뺀다. 돌려준 목록과 줄은 고치지 않는다. */
        List<ObjectNode> rows(String kind) {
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
         * 저장하지 않고 읽을 때 센다. 유형이 없는 지원자는 숨기지 않는다.
         */
        Set<String> hidden() {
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
                    if (typed.contains(id) && !date.isEmpty() && (last.get(id) == null || last.get(id).compareTo(date) < 0)) {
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

        /** 새 표에서 읽은 줄: 지우지 않은 것, 지원자ID · 순번 순. */
        private List<ObjectNode> stored(String kind) {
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
                // 첨부파일 목록의 줄(원본 정보). 받기 · 추출의 상태와 뽑은 글은 ExpAttachments 가 준다
                for (ExpAttachment e : attachmentRepository.findByDeletedFalseOrderByApplicantNumberAscSequenceNumberAsc()) {
                    ObjectNode r = Json.object();
                    r.put("applicant_id", e.getApplicantNumber());
                    r.put("seq", e.getSequenceNumber().intValue());
                    r.put("doc_type", e.getDocumentType());
                    r.put("file_name", e.getFileName());
                    r.put("file_size", e.getFileSize());
                    list.add(r);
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

        /** 지원자 ID → 그 지원자의 줄(받은 순서대로). */
        Map<String, List<ObjectNode>> byApplicant(String kind) {
            Map<String, List<ObjectNode>> map = byApplicant.get(kind);
            if (map == null) {
                map = group(rows(kind));
                byApplicant.put(kind, map);
            }
            return map;
        }

        List<ObjectNode> of(String kind, String applicantId) {
            List<ObjectNode> list = byApplicant(kind).get(applicantId);
            return list == null ? new ArrayList<ObjectNode>() : list;
        }

        ObjectNode applicant(String applicantId) {
            List<ObjectNode> list = of(ExpKinds.APPLICANT, applicantId);
            return list.isEmpty() ? null : list.get(0);
        }

        /** 그 지원자의 마지막 면접일(면접이 여럿이면 가장 늦은 날). 일정이 없으면 null. */
        String lastInterviewDate(String applicantId) {
            if (lastDates == null) {
                lastDates = new HashMap<String, String>();
                for (ObjectNode r : rows(ExpKinds.INTERVIEW)) {
                    String date = s(r, "interview_date");
                    String id = s(r, "applicant_id");
                    if (!date.isEmpty() && (lastDates.get(id) == null || lastDates.get(id).compareTo(date) < 0)) {
                        lastDates.put(id, date);
                    }
                }
            }
            return lastDates.get(applicantId);
        }

        /** 면접일이 지났는가(마지막 면접일 다음 날부터). 일정이 없으면 지나지 않은 것이다. */
        boolean closed(String applicantId) {
            String date = lastInterviewDate(applicantId);
            return date != null && date.compareTo(today) < 0;
        }

        /** 그 지원자 · 그 면접 종류 코드의 면접 일정 줄(맞춘 일정이 먼저). 없으면 null. */
        ObjectNode interviewRow(String applicantId, String interviewType) {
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
    static Map<String, List<ObjectNode>> group(List<ObjectNode> rows) {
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
