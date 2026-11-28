package com.interview.experienced;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.common.Times;
import com.interview.common.json.Json;

import lombok.RequiredArgsConstructor;

/**
 * 가져온 경력 지원자 정보(IV_EX_TABLE)를 읽고 쓴다.
 * 요청 하나를 처리하는 동안에는 {@link Snapshot} 하나를 만들어 같은 줄을 여러 번 읽지 않는다.
 */
@Component
@RequiredArgsConstructor
class ExpStore {

    private final ExpTableRepository tableRepository;
    private final ExpSyncLogRepository syncRepository;

    Snapshot snapshot() {
        return new Snapshot();
    }

    boolean anySync() {
        return syncRepository.count() > 0;
    }

    ExpSyncLog lastSync() {
        return syncRepository.findFirstByOrderByIdDesc().orElse(null);
    }

    ExpSyncLog saveSync(ExpSyncLog log) {
        return syncRepository.save(log);
    }

    /** 그 종류의 줄 전체를 바꾼다. */
    void save(String kind, List<ObjectNode> rows, List<String> blinded) {
        ExpTable t = tableRepository.findByKind(kind).orElse(null);
        if (t == null) {
            t = new ExpTable();
            t.setKind(kind);
        }
        ArrayNode array = Json.array();
        for (ObjectNode r : rows) {
            array.add(r);
        }
        t.setRows(array);
        t.setRowCount(rows.size());
        t.setBlindedFields(new ArrayList<String>(blinded));
        tableRepository.save(t);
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

        private final Map<String, ExpTable> tables = new HashMap<String, ExpTable>();
        private final Map<String, List<ObjectNode>> rows = new HashMap<String, List<ObjectNode>>();
        private final Map<String, Map<String, List<ObjectNode>>> byApplicant = new HashMap<String, Map<String, List<ObjectNode>>>();
        private Map<String, String> lastDates;
        final String today = Times.today().toString();

        ExpTable table(String kind) {
            if (!tables.containsKey(kind)) {
                tables.put(kind, tableRepository.findByKind(kind).orElse(null));
            }
            return tables.get(kind);
        }

        /** 그 종류의 줄(가져온 적이 없으면 빈 목록). 돌려준 목록과 줄은 고치지 않는다. */
        List<ObjectNode> rows(String kind) {
            List<ObjectNode> list = rows.get(kind);
            if (list == null) {
                list = new ArrayList<ObjectNode>();
                ExpTable t = table(kind);
                if (t != null && t.getRows() != null && t.getRows().isArray()) {
                    for (JsonNode r : t.getRows()) {
                        if (r.isObject()) {
                            list.add((ObjectNode) r);
                        }
                    }
                }
                rows.put(kind, list);
            }
            return list;
        }

        /** 지원자 ID → 그 지원자의 줄(받은 순서대로). */
        Map<String, List<ObjectNode>> byApplicant(String kind) {
            Map<String, List<ObjectNode>> map = byApplicant.get(kind);
            if (map == null) {
                map = new LinkedHashMap<String, List<ObjectNode>>();
                for (ObjectNode r : rows(kind)) {
                    String id = s(r, "applicant_id");
                    List<ObjectNode> list = map.get(id);
                    if (list == null) {
                        list = new ArrayList<ObjectNode>();
                        map.put(id, list);
                    }
                    list.add(r);
                }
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

        /** 그 지원자 · 그 면접 종류 코드의 면접 일정 줄. 없으면 null. */
        ObjectNode interviewRow(String applicantId, String interviewType) {
            for (ObjectNode r : of(ExpKinds.INTERVIEW, applicantId)) {
                if (interviewType.equals(s(r, "interview_type"))) {
                    return r;
                }
            }
            return null;
        }
    }
}
