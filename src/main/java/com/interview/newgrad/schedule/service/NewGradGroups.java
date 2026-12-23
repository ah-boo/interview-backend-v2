package com.interview.newgrad.schedule.service;

import static com.interview.newgrad.common.service.NewGradStore.n;
import static com.interview.newgrad.common.service.NewGradStore.s;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.common.Times;
import com.interview.common.json.Json;
import com.interview.newgrad.common.service.NewGradKinds;
import com.interview.newgrad.common.service.NewGradNames;
import com.interview.newgrad.common.service.NewGradStore;
import com.interview.newgrad.common.service.NewGradViews;
import com.interview.newgrad.schedule.entity.NewGradInterviewerGroup;

/**
 * 면접 일정의 표 셋(평가위원조 · 지원자 일정 · 면접위원 일정)을 조로 묶는다. 조는 면접 종류 + 조 코드로 가린다(인성 A1 과 직무 A1 은 다른 조).
 * - 조의 날짜는 평가위원조 표의 면접일이다(조마다 하나).
 * - 면접일이 지난 조(면접일 다음 날부터)는 고칠 수 없다(locked). 오늘의 조는 고칠 수 있다.
 * - 순서: 날짜(없는 조는 맨 뒤) → 면접 종류(인성 → 직무) → 조 코드(숫자는 숫자로 견준다. A2 가 A10 보다 앞).
 */
public final class NewGradGroups {

    /** 조 하나. */
    public static final class Group {
        /** 면접 종류 코드(PERSONALITY · JOB). */
    public     final String kind;
    public     final String code;
        /** 조의 내용을 마지막으로 고친 때. 조 고치기가 동시에 고친 것을 알아차리는 데 쓴다(API 명세 10장. 2026-12-06) */
        final LocalDateTime updatedAt;
        /** 조를 마지막으로 고친 사람의 사번(서버가 넣었으면 SYSTEM). */
        final String updatedBy;
        /** YYYY-MM-DD. 없으면 null. */
    public     final String date;
    public     final boolean locked;
        /** 지원자 일정 파일의 줄, 순번대로. */
    public     final List<ObjectNode> applicants;
        /** 면접위원 파일의 줄, 평가위원번호대로. */
    public     final List<ObjectNode> members;

        public Group(String kind, String code, LocalDateTime updatedAt, String updatedBy, String date, boolean locked, List<ObjectNode> applicants,
                List<ObjectNode> members) {
            this.kind = kind;
            this.code = code;
            this.updatedAt = updatedAt;
            this.updatedBy = updatedBy;
            this.date = date;
            this.locked = locked;
            this.applicants = applicants;
            this.members = members;
        }

        public boolean hasMember(String employeeNo) {
            for (ObjectNode m : members) {
                if (s(m, "employee_no").equals(employeeNo)) {
                    return true;
                }
            }
            return false;
        }

        /** 관리자 화면의 조 한 줄. known: 그 지원자가 지원자 목록(기본사항)에 있는가. names: 고친 사람의 이름 찾기. */
        ObjectNode view(Set<String> knownApplicants, NewGradNames.Lookup names) {
            ObjectNode o = Json.object();
            o.put("interviewType", kind);
            o.put("interviewTypeName", NewGradKinds.kindName(kind));
            o.put("groupCode", code);
            o.put("date", date);
            o.put("locked", locked);
            o.put("updatedAt", NewGradViews.isoExact(updatedAt)); // 조 고치기에 그대로 돌려보내 견주므로 밀리초까지
            o.put("updatedBy", names.of(updatedBy));
            ArrayNode as = o.putArray("applicants");
            for (ObjectNode r : applicants) {
                ObjectNode a = as.addObject();
                a.put("order", n(r, "order_no"));
                a.put("applicantNo", s(r, "applicant_no"));
                a.put("name", s(r, "name"));
                a.put("applyDivision", s(r, "division"));
                a.put("jobCategory", s(r, "job_category"));
                a.put("majorField", s(r, "major_field"));
                a.put("known", knownApplicants.contains(s(r, "applicant_no")));
            }
            ArrayNode ms = o.putArray("interviewers");
            for (ObjectNode r : members) {
                ObjectNode m = ms.addObject();
                m.put("memberNo", n(r, "member_no"));
                m.put("employeeNo", s(r, "employee_no"));
                m.put("name", s(r, "name"));
                m.put("company", s(r, "company"));
                m.put("department", s(r, "department"));
                m.put("knoxId", s(r, "knox_id"));
                // 면접일에 조 면접 화면에 들어왔는가(ATND_YN. 2026-12-18)
                m.put("attended", r.path("attended").asBoolean(false));
            }
            return o;
        }
    }

    private NewGradGroups() {
    }

    /** 그 면접 종류의 조만. kind 가 null 이면 모든 면접 종류. */
    public static List<Group> of(NewGradStore.Snapshot data, String kind) {
        List<Group> groups = new ArrayList<Group>();
        for (Group g : of(data)) {
            if (kind == null || kind.equals(g.kind)) {
                groups.add(g);
            }
        }
        return groups;
    }

    public static List<Group> of(NewGradStore.Snapshot data) {
        List<ObjectNode> apps = data.rows(NewGradKinds.SCHEDULE_APPLICANT);
        List<ObjectNode> mems = data.rows(NewGradKinds.SCHEDULE_INTERVIEWER);
        String today = Times.today().toString();
        // 조(면접 종류 + 조 코드)마다 줄을 미리 묶는다(2026-12-06. 전에는 조마다 모든 줄을 훑었다). 줄은 이미 면접 종류 → 조 → 순번(사번) 순이다
        Map<String, List<ObjectNode>> appsOf = byGroup(apps);
        Map<String, List<ObjectNode>> memsOf = byGroup(mems);
        List<Group> groups = new ArrayList<Group>();
        for (NewGradInterviewerGroup row : data.schedule().groups) {
            String kind = row.getInterviewKindCode();
            String code = row.getGroupCode();
            List<ObjectNode> a = appsOf.get(kind + "\n" + code);
            a = a == null ? new ArrayList<ObjectNode>() : new ArrayList<ObjectNode>(a);
            List<ObjectNode> m = memsOf.get(kind + "\n" + code);
            m = m == null ? new ArrayList<ObjectNode>() : new ArrayList<ObjectNode>(m);
            String date = row.getInterviewAt() == null ? null : row.getInterviewAt().toLocalDate().toString();
            groups.add(new Group(kind, code, row.getUpdatedAt(), row.getUpdatedBy(), date, date != null && date.compareTo(today) < 0, a, m));
        }
        Collections.sort(groups, new Comparator<Group>() {
            @Override
            public int compare(Group x, Group y) {
                int c = (x.date == null ? "9" : x.date).compareTo(y.date == null ? "9" : y.date);
                if (c == 0) {
                    c = NewGradKinds.kindOrder(x.kind) - NewGradKinds.kindOrder(y.kind);
                }
                return c != 0 ? c : natural(x.code, y.code);
            }
        });
        return groups;
    }

    private static Map<String, List<ObjectNode>> byGroup(List<ObjectNode> rows) {
        Map<String, List<ObjectNode>> map = new HashMap<String, List<ObjectNode>>();
        for (ObjectNode r : rows) {
            String key = s(r, "interview_kind") + "\n" + s(r, "group_code");
            List<ObjectNode> list = map.get(key);
            if (list == null) {
                list = new ArrayList<ObjectNode>();
                map.put(key, list);
            }
            list.add(r);
        }
        return map;
    }

    /** 지원자 목록(기본사항)에 있는 접수번호. */
    static Set<String> knownApplicants(NewGradStore.Snapshot data) {
        Set<String> known = new HashSet<String>();
        for (ObjectNode r : data.rows(NewGradKinds.APPLICANT)) {
            known.add(s(r, "applicant_no"));
        }
        return known;
    }

    /** 글자는 글자대로, 이어진 숫자는 숫자로 견준다(A2 < A10). */
    public static int natural(String a, String b) {
        int i = 0;
        int j = 0;
        while (i < a.length() && j < b.length()) {
            char x = a.charAt(i);
            char y = b.charAt(j);
            if (Character.isDigit(x) && Character.isDigit(y)) {
                int si = i;
                int sj = j;
                while (i < a.length() && Character.isDigit(a.charAt(i))) {
                    i++;
                }
                while (j < b.length() && Character.isDigit(b.charAt(j))) {
                    j++;
                }
                // 앞의 0 을 뺀다(마지막 한 자리는 남긴다). 정렬의 비교마다 불리므로 정규식을 쓰지 않는다(2026-12-07)
                String na = a.substring(skipZeros(a, si, i), i);
                String nb = b.substring(skipZeros(b, sj, j), j);
                if (na.length() != nb.length()) {
                    return na.length() - nb.length();
                }
                int c = na.compareTo(nb);
                if (c != 0) {
                    return c;
                }
            } else {
                if (x != y) {
                    return x - y;
                }
                i++;
                j++;
            }
        }
        return (a.length() - i) - (b.length() - j);
    }

    /** from..to 의 숫자에서 앞의 0 을 건너뛴 위치(마지막 한 자리는 남긴다). */
    private static int skipZeros(String text, int from, int to) {
        int k = from;
        while (k < to - 1 && text.charAt(k) == '0') {
            k++;
        }
        return k;
    }
}
