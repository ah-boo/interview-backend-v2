package com.interview.newgrad;

import static com.interview.newgrad.NewGradStore.n;
import static com.interview.newgrad.NewGradStore.s;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.common.Times;
import com.interview.common.json.Json;

/**
 * 면접 일정의 두 파일(지원자 일정, 면접위원)을 평가위원조로 이어 조를 만든다. 저장하지 않고 읽을 때마다 계산한다.
 * - 조의 날짜는 그 조 첫 지원자 줄의 면접일이다. 화면에서 지원자를 모두 뺀 조는 따로 적어 둔 날짜(IV_NG_GROUP)를 쓴다.
 * - 면접일이 지난 조(면접일 다음 날부터)는 고칠 수 없다(locked). 오늘의 조는 고칠 수 있다.
 * - 순서: 날짜(없는 조는 맨 뒤) → 조 코드(숫자는 숫자로 견준다. A2 가 A10 보다 앞).
 */
final class NewGradGroups {

    /** 조 하나. */
    static final class Group {
        final String code;
        /** YYYY-MM-DD. 없으면 null. */
        final String date;
        final boolean locked;
        /** 지원자 일정 파일의 줄, 순번대로. */
        final List<ObjectNode> applicants;
        /** 면접위원 파일의 줄, 평가위원번호대로. */
        final List<ObjectNode> members;

        Group(String code, String date, boolean locked, List<ObjectNode> applicants, List<ObjectNode> members) {
            this.code = code;
            this.date = date;
            this.locked = locked;
            this.applicants = applicants;
            this.members = members;
        }

        boolean hasMember(String employeeNo) {
            for (ObjectNode m : members) {
                if (s(m, "employee_no").equals(employeeNo)) {
                    return true;
                }
            }
            return false;
        }

        /** 관리자 화면의 조 한 줄. known: 그 지원자가 지원자 목록(기본사항)에 있는가. */
        ObjectNode view(Set<String> knownApplicants) {
            ObjectNode o = Json.object();
            o.put("groupCode", code);
            o.put("date", date);
            o.put("locked", locked);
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
            }
            return o;
        }
    }

    private NewGradGroups() {
    }

    static List<Group> of(NewGradStore.Snapshot data) {
        List<ObjectNode> apps = data.rows(NewGradKinds.SCHEDULE_APPLICANT);
        List<ObjectNode> mems = data.rows(NewGradKinds.SCHEDULE_INTERVIEWER);
        Map<String, LocalDate> meta = data.groupDates();
        Set<String> codes = new LinkedHashSet<String>();
        for (ObjectNode r : apps) {
            codes.add(s(r, "group_code"));
        }
        for (ObjectNode r : mems) {
            codes.add(s(r, "group_code"));
        }
        codes.addAll(meta.keySet());
        String today = Times.today().toString();
        List<Group> groups = new ArrayList<Group>();
        for (String code : codes) {
            List<ObjectNode> a = new ArrayList<ObjectNode>();
            for (ObjectNode r : apps) {
                if (s(r, "group_code").equals(code)) {
                    a.add(r);
                }
            }
            Collections.sort(a, new Comparator<ObjectNode>() {
                @Override
                public int compare(ObjectNode x, ObjectNode y) {
                    return Integer.compare(n(x, "order_no"), n(y, "order_no"));
                }
            });
            List<ObjectNode> m = new ArrayList<ObjectNode>();
            for (ObjectNode r : mems) {
                if (s(r, "group_code").equals(code)) {
                    m.add(r);
                }
            }
            Collections.sort(m, new Comparator<ObjectNode>() {
                @Override
                public int compare(ObjectNode x, ObjectNode y) {
                    return Integer.compare(n(x, "member_no"), n(y, "member_no"));
                }
            });
            String date = a.isEmpty() ? "" : s(a.get(0), "interview_date");
            if (date.isEmpty()) {
                LocalDate saved = meta.get(code);
                date = saved == null ? null : saved.toString();
            }
            groups.add(new Group(code, date, date != null && date.compareTo(today) < 0, a, m));
        }
        Collections.sort(groups, new Comparator<Group>() {
            @Override
            public int compare(Group x, Group y) {
                int c = (x.date == null ? "9" : x.date).compareTo(y.date == null ? "9" : y.date);
                return c != 0 ? c : natural(x.code, y.code);
            }
        });
        return groups;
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
    static int natural(String a, String b) {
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
                String na = a.substring(si, i).replaceFirst("^0+(?=\\d)", "");
                String nb = b.substring(sj, j).replaceFirst("^0+(?=\\d)", "");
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
}
