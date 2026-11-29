package com.interview.newgrad;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Component;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.common.Times;
import com.interview.common.json.Json;

import lombok.RequiredArgsConstructor;

/**
 * 올린 신입 파일(IV_NG_FILE)과 화면에서 고친 조의 날짜(IV_NG_GROUP)를 읽고 쓴다.
 * 요청 하나를 처리하는 동안에는 {@link Snapshot} 하나를 만들어 같은 파일을 여러 번 읽지 않는다.
 */
@Component
@RequiredArgsConstructor
class NewGradStore {

    private final NewGradFileRepository fileRepository;
    private final NewGradGroupMetaRepository metaRepository;

    Snapshot snapshot() {
        return new Snapshot();
    }

    NewGradFile find(String kind) {
        return fileRepository.findByKind(kind).orElse(null);
    }

    /**
     * 면접 일정 파일 두 줄(지원자 일정, 면접위원)을 잠근다. 일정을 고치는 요청(조 고치기, 일정 파일 올리기)은 맨 먼저 이것을 부른다:
     * 일정은 전체를 읽고 통째로 다시 쓰므로, 두 요청이 겹치면 뒤 요청은 앞 요청이 끝난 뒤의 내용을 읽어야 한다.
     * 반드시 스냅샷을 만들기 전에 부른다(먼저 읽으면 기다린 뒤에도 옛 내용을 들고 있게 된다).
     */
    void lockSchedule() {
        fileRepository.lockByKinds(Arrays.asList(NewGradKinds.SCHEDULE_APPLICANT, NewGradKinds.SCHEDULE_INTERVIEWER));
    }

    /**
     * 면접 일정의 버전: 일정 파일 두 줄이 바뀔 때마다 달라지는 글자. 화면이 읽은 버전을 조 고치기에 실어 보내면,
     * 그 사이에 다른 사람이 일정을 고쳤는지 알 수 있다. 값의 모양에는 뜻이 없다(같은지만 본다).
     */
    static String scheduleVersion(Snapshot data) {
        return versionPart(data.file(NewGradKinds.SCHEDULE_APPLICANT)) + "-" + versionPart(data.file(NewGradKinds.SCHEDULE_INTERVIEWER));
    }

    /** 올린 시각(초까지: DB 에 다녀오면 그 아래는 달라질 수 있다) · 고친 횟수 · 줄 수. 올린 적이 없으면 0. */
    private static String versionPart(NewGradFile f) {
        if (f == null) {
            return "0";
        }
        String at = f.getUploadedAt() == null ? "" : f.getUploadedAt().truncatedTo(ChronoUnit.SECONDS).toString().replaceAll("[^0-9]", "");
        return f.getId() + "." + at + "." + f.getEdits() + "." + f.getRowCount();
    }

    boolean anyFile() {
        return fileRepository.count() > 0;
    }

    /** 파일을 올린 결과를 저장한다(그 종류의 줄 전체가 바뀐다. 화면에서 고친 기록은 지워진다). */
    NewGradFile saveUploaded(String kind, String fileName, List<ObjectNode> rows, String by, int kept, List<String> blinded) {
        NewGradFile f = find(kind);
        if (f == null) {
            f = new NewGradFile();
            f.setKind(kind);
        }
        f.setFileName(cut(fileName, 300));
        f.setRows(toArray(rows));
        f.setRowCount(rows.size());
        f.setUploadedAt(Times.now());
        f.setUploadedBy(by);
        f.setEdits(0);
        f.setEditedAt(null);
        f.setEditedBy(null);
        f.setKept(kept);
        f.setBlindedFields(new ArrayList<String>(blinded));
        return fileRepository.save(f);
    }

    /** 화면에서 고친 줄을 저장한다. 올린 적이 없는 종류면 "화면에서 만듦"으로 새로 둔다. */
    NewGradFile saveEdited(String kind, List<ObjectNode> rows, String by) {
        LocalDateTime now = Times.now();
        NewGradFile f = find(kind);
        if (f == null) {
            f = new NewGradFile();
            f.setKind(kind);
            f.setFileName("화면에서 만듦");
            f.setUploadedAt(now);
            f.setUploadedBy(by);
        }
        f.setRows(toArray(rows));
        f.setRowCount(rows.size());
        f.setEdits(f.getEdits() + 1);
        f.setEditedAt(now);
        f.setEditedBy(by);
        return fileRepository.save(f);
    }

    void saveGroupDate(String groupCode, LocalDate date) {
        NewGradGroupMeta m = metaRepository.findByGroupCode(groupCode).orElse(null);
        if (m == null) {
            m = new NewGradGroupMeta();
            m.setGroupCode(groupCode);
        }
        m.setInterviewDate(date);
        metaRepository.save(m);
    }

    void clearGroupDates() {
        metaRepository.deleteAllInBatch();
    }

    /** 그 조들의 날짜만 지운다(유형을 골라 일정 파일을 올렸을 때: 새 파일에 든 조만 새 내용으로 바뀐다). */
    void clearGroupDates(Set<String> groupCodes) {
        for (String code : groupCodes) {
            NewGradGroupMeta m = metaRepository.findByGroupCode(code).orElse(null);
            if (m != null) {
                metaRepository.delete(m);
            }
        }
    }

    private static ArrayNode toArray(List<ObjectNode> rows) {
        ArrayNode array = Json.array();
        for (ObjectNode r : rows) {
            array.add(r);
        }
        return array;
    }

    private static String cut(String s, int max) {
        return s == null || s.length() <= max ? s : s.substring(0, max);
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

    /** 요청 하나 동안 읽은 파일을 들고 있는다. */
    class Snapshot {

        private final Map<String, NewGradFile> files = new HashMap<String, NewGradFile>();
        private final Map<String, List<ObjectNode>> rows = new HashMap<String, List<ObjectNode>>();
        private final Map<String, Map<String, List<ObjectNode>>> byApplicant = new HashMap<String, Map<String, List<ObjectNode>>>();
        private Map<String, String> interviewDates;
        private Map<String, LocalDate> groupDates;

        /** 올린 적이 없으면 null. */
        NewGradFile file(String kind) {
            if (!files.containsKey(kind)) {
                files.put(kind, find(kind));
            }
            return files.get(kind);
        }

        /** 그 종류의 줄(올린 적이 없으면 빈 목록). 돌려준 목록과 줄은 고치지 않는다. */
        List<ObjectNode> rows(String kind) {
            List<ObjectNode> list = rows.get(kind);
            if (list == null) {
                list = new ArrayList<ObjectNode>();
                NewGradFile f = file(kind);
                if (f != null && f.getRows() != null && f.getRows().isArray()) {
                    for (JsonNode r : f.getRows()) {
                        if (r.isObject()) {
                            list.add((ObjectNode) r);
                        }
                    }
                }
                rows.put(kind, list);
            }
            return list;
        }

        /** 접수번호 → 그 지원자의 줄(파일의 순서대로). */
        Map<String, List<ObjectNode>> byApplicant(String kind) {
            Map<String, List<ObjectNode>> map = byApplicant.get(kind);
            if (map == null) {
                map = new LinkedHashMap<String, List<ObjectNode>>();
                for (ObjectNode r : rows(kind)) {
                    String no = s(r, "applicant_no");
                    List<ObjectNode> list = map.get(no);
                    if (list == null) {
                        list = new ArrayList<ObjectNode>();
                        map.put(no, list);
                    }
                    list.add(r);
                }
                byApplicant.put(kind, map);
            }
            return map;
        }

        List<ObjectNode> of(String kind, String applicantNo) {
            List<ObjectNode> list = byApplicant(kind).get(applicantNo);
            return list == null ? new ArrayList<ObjectNode>() : list;
        }

        /** 지원자의 면접일(지원자 일정 파일의 줄). 일정이 없으면 null. */
        String interviewDate(String applicantNo) {
            if (interviewDates == null) {
                interviewDates = new HashMap<String, String>();
                for (ObjectNode r : rows(NewGradKinds.SCHEDULE_APPLICANT)) {
                    String date = s(r, "interview_date");
                    if (!date.isEmpty()) {
                        interviewDates.put(s(r, "applicant_no"), date);
                    }
                }
            }
            return interviewDates.get(applicantNo);
        }

        /** 면접일이 지났는가(면접일 다음 날부터). 일정이 없으면 지나지 않은 것이다. */
        boolean closed(String applicantNo) {
            String date = interviewDate(applicantNo);
            return date != null && date.compareTo(Times.today().toString()) < 0;
        }

        /** 화면에서 고친 조의 날짜: 조 코드 → 날짜(없을 수 있다). */
        Map<String, LocalDate> groupDates() {
            if (groupDates == null) {
                groupDates = new LinkedHashMap<String, LocalDate>();
                for (NewGradGroupMeta m : metaRepository.findAll()) {
                    groupDates.put(m.getGroupCode(), m.getInterviewDate());
                }
            }
            return groupDates;
        }
    }
}
