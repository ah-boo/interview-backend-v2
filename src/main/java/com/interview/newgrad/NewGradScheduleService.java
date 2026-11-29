package com.interview.newgrad;

import static com.interview.newgrad.NewGradStore.n;
import static com.interview.newgrad.NewGradStore.s;

import java.io.IOException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.auth.CurrentUser;
import com.interview.common.ApiException;
import com.interview.common.json.Json;
import com.interview.user.HrDirectory;
import com.interview.user.UserAccount;
import com.interview.user.UserRole;
import com.interview.user.UserService;

import lombok.RequiredArgsConstructor;

/**
 * 관리자 > 신입 > 면접 일정: 일정 파일 두 개(지원자 일정, 면접위원)를 올리고, 평가위원조마다 지원자와 면접위원을 보고 고친다.
 * 조는 저장하지 않는다. 두 파일의 줄에서 계산하고({@link NewGradGroups}), 조를 고치면 두 파일의 줄을 고쳐 쓴다(다시 내려받으면 고친 내용이 나온다).
 */
@Service
@RequiredArgsConstructor
public class NewGradScheduleService {

    /** 일정으로 들어온 면접위원을 사용자로 더할 때 "역할을 준 사람" 칸에 적는 글. */
    static final String ROLE_BY = "면접 일정";

    private final NewGradStore store;
    private final NewGradFileReader reader;
    private final NewGradProperties props;
    private final UserService userService;
    private final HrDirectory hrDirectory;

    // ---- 파일 ----

    @Transactional(readOnly = true)
    public ObjectNode files() {
        NewGradStore.Snapshot data = store.snapshot();
        ObjectNode out = Json.object();
        ArrayNode items = out.putArray("items");
        for (String[] t : NewGradKinds.SCHEDULE_FILES) {
            ObjectNode item = items.addObject();
            item.put("kind", t[0]);
            item.put("name", t[1]);
            item.set("upload", NewGradViews.uploadOrNull(data.file(t[2])));
        }
        return out;
    }

    /**
     * 일정 파일 하나를 올린다.
     * applicantType(유형 코드)이 없으면 그 파일 전체를 바꾸고, 있으면 그 유형의 줄만 바꾼다(다른 유형의 줄은 그대로).
     * 유형은 저장된 기본사항에서 읽는다(일정 파일에는 유형 칸이 없다): 지원자 일정은 지원자의 유형, 면접위원은 그 조에 든 지원자의 유형.
     */
    @Transactional
    public ObjectNode upload(String kind, String applicantType, MultipartFile file, CurrentUser user) {
        String fileName = NewGradViews.excelName(file);
        String[] meta = NewGradKinds.scheduleFile(kind == null ? "" : kind.trim());
        if (meta == null) {
            throw NewGradViews.invalid("지원자 일정 파일인지 면접위원 파일인지 골라 주세요.");
        }
        String chosen = NewGradTypes.chosen(applicantType);
        NewGradFileReader.Result read;
        try {
            read = reader.read(meta[2], file.getInputStream());
        } catch (IOException e) {
            throw ApiException.badRequest("FILE_UNREADABLE", "파일을 읽을 수 없습니다.");
        }
        boolean applicantFile = NewGradKinds.SCHEDULE_APPLICANT.equals(meta[2]);
        // 조 고치기와 겹치면 한쪽이 사라지므로 일정을 잠근 뒤에 읽고 쓴다
        store.lockSchedule();
        List<ObjectNode> rows = read.getRows();
        int keptOther = 0;
        if (chosen != null) {
            NewGradStore.Snapshot data = store.snapshot();
            List<ObjectNode> others = applicantFile ? otherApplicantRows(data, read, chosen) : otherMemberRows(data, read, chosen);
            keptOther = others.size();
            if (!others.isEmpty()) {
                // 다른 유형의 앞 줄을 앞에 두고, 고른 유형의 새 줄을 뒤에 둔다
                others.addAll(rows);
                rows = others;
            }
        }
        NewGradFile saved = store.saveUploaded(meta[2], fileName, rows, user.getName(), 0, read.getBlinded());
        if (applicantFile) {
            // 파일을 다시 올리면 화면에서 고친 내용(지원자를 모두 뺀 조의 날짜 포함)은 새 파일의 내용으로 바뀐다.
            // 유형을 골랐으면 새 파일에 든 조만 그렇게 한다
            if (chosen == null) {
                store.clearGroupDates();
            } else {
                Set<String> codes = new HashSet<String>();
                for (ObjectNode r : read.getRows()) {
                    codes.add(s(r, "group_code"));
                }
                store.clearGroupDates(codes);
            }
        } else {
            ensureUsers(read.getRows());
        }
        ObjectNode out = Json.object();
        out.put("kind", meta[0]);
        out.put("name", meta[1]);
        out.setAll(NewGradViews.upload(saved));
        out.put("applicantType", chosen);
        out.put("keptOtherRows", keptOther);
        return out;
    }

    /**
     * 지원자 일정 파일을 유형을 골라 올릴 때 그대로 둘 앞 줄: 새 파일에 없는 접수번호 가운데 고른 유형이 아닌 지원자의 줄(기본사항에 없는 접수번호 포함).
     * 새 파일에 기본사항에서 다른 유형인 지원자가 있으면 400 APPLICANT_TYPE_MISMATCH(줄 번호와 접수번호).
     */
    private List<ObjectNode> otherApplicantRows(NewGradStore.Snapshot data, NewGradFileReader.Result read, String chosen) {
        Map<String, String> typeOf = new HashMap<String, String>();
        for (ObjectNode r : data.rows(NewGradKinds.APPLICANT)) {
            typeOf.put(s(r, "applicant_no"), NewGradTypes.of(r));
        }
        List<ObjectNode> fresh = read.getRows();
        List<Integer> lines = read.getLines();
        Set<String> freshNos = new HashSet<String>();
        List<String> mismatched = new ArrayList<String>();
        for (int i = 0; i < fresh.size(); i++) {
            String no = s(fresh.get(i), "applicant_no");
            freshNos.add(no);
            String type = typeOf.get(no);
            if (type != null && !chosen.equals(type)) {
                int line = lines != null && i < lines.size() ? lines.get(i).intValue() : i + 2;
                mismatched.add(line + "행 " + no + "(" + NewGradTypes.label(type) + ")");
            }
        }
        if (!mismatched.isEmpty()) {
            throw ApiException.badRequest("APPLICANT_TYPE_MISMATCH", "고른 유형은 " + NewGradTypes.label(chosen)
                    + "인데 지원자 일정 파일에 다른 유형의 지원자가 있습니다: " + NewGradTypes.listed(mismatched) + ". 유형을 '전체'로 두고 올리거나 파일을 확인해 주세요.");
        }
        List<ObjectNode> others = new ArrayList<ObjectNode>();
        for (ObjectNode r : data.rows(NewGradKinds.SCHEDULE_APPLICANT)) {
            String no = s(r, "applicant_no");
            if (!freshNos.contains(no) && !chosen.equals(typeOf.get(no))) {
                others.add(r.deepCopy());
            }
        }
        return others;
    }

    /**
     * 면접위원 파일을 유형을 골라 올릴 때 그대로 둘 앞 줄: 새 파일에 없는 조 가운데 고른 유형의 지원자가 한 명도 없는 조의 줄(지원자가 없는 조 포함).
     * 조의 유형은 저장된 지원자 일정과 기본사항에서 읽는다. 새 파일의 조에 지원자가 있는데 고른 유형이 한 명도 없으면 400 APPLICANT_TYPE_MISMATCH.
     */
    private List<ObjectNode> otherMemberRows(NewGradStore.Snapshot data, NewGradFileReader.Result read, String chosen) {
        Map<String, String> typeOf = new HashMap<String, String>();
        for (ObjectNode r : data.rows(NewGradKinds.APPLICANT)) {
            typeOf.put(s(r, "applicant_no"), NewGradTypes.of(r));
        }
        // 조 → 그 조에 든 지원자의 유형들(기본사항에 없는 지원자는 뺀다)
        Map<String, Set<String>> groupTypes = new HashMap<String, Set<String>>();
        for (ObjectNode r : data.rows(NewGradKinds.SCHEDULE_APPLICANT)) {
            String type = typeOf.get(s(r, "applicant_no"));
            if (type == null) {
                continue;
            }
            Set<String> set = groupTypes.get(s(r, "group_code"));
            if (set == null) {
                set = new HashSet<String>();
                groupTypes.put(s(r, "group_code"), set);
            }
            set.add(type);
        }
        Set<String> freshCodes = new java.util.LinkedHashSet<String>();
        for (ObjectNode r : read.getRows()) {
            freshCodes.add(s(r, "group_code"));
        }
        List<String> mismatched = new ArrayList<String>();
        for (String code : freshCodes) {
            Set<String> types = groupTypes.get(code);
            if (types != null && !types.contains(chosen)) {
                List<String> names = new ArrayList<String>();
                for (String t : types) {
                    names.add(NewGradTypes.label(t));
                }
                Collections.sort(names);
                mismatched.add(code + " 조(" + String.join(" · ", names) + ")");
            }
        }
        if (!mismatched.isEmpty()) {
            throw ApiException.badRequest("APPLICANT_TYPE_MISMATCH", "고른 유형은 " + NewGradTypes.label(chosen)
                    + "인데 면접위원 파일에 다른 유형 지원자의 조가 있습니다: " + NewGradTypes.listed(mismatched) + ". 유형을 '전체'로 두고 올리거나 파일을 확인해 주세요.");
        }
        List<ObjectNode> others = new ArrayList<ObjectNode>();
        for (ObjectNode r : data.rows(NewGradKinds.SCHEDULE_INTERVIEWER)) {
            String code = s(r, "group_code");
            Set<String> types = groupTypes.get(code);
            if (!freshCodes.contains(code) && (types == null || !types.contains(chosen))) {
                others.add(r.deepCopy());
            }
        }
        return others;
    }

    /** 일정에 든 면접위원이 사용자로 없으면 더한다(로그인과 권한 계산은 사용자를 기준으로 한다). */
    void ensureUsers(List<ObjectNode> memberRows) {
        Set<String> done = new HashSet<String>();
        for (ObjectNode r : memberRows) {
            String employeeNo = s(r, "employee_no");
            if (employeeNo.isEmpty() || !done.add(employeeNo)) {
                continue;
            }
            userService.ensureInterviewer(employeeNo, s(r, "name"), s(r, "department"), ROLE_BY);
        }
    }

    // ---- 조 ----

    @Transactional(readOnly = true)
    public ObjectNode schedule() {
        NewGradStore.Snapshot data = store.snapshot();
        List<NewGradGroups.Group> groups = NewGradGroups.of(data);
        Set<String> known = NewGradGroups.knownApplicants(data);
        ObjectNode out = Json.object();
        ArrayNode items = out.putArray("items");
        Set<String> days = new HashSet<String>();
        Set<String> members = new HashSet<String>();
        Set<String> inGroup = new HashSet<String>();
        int applicants = 0;
        int unknown = 0;
        int lockedGroups = 0;
        for (NewGradGroups.Group g : groups) {
            items.add(g.view(known));
            if (g.date != null) {
                days.add(g.date);
            }
            if (g.locked) {
                lockedGroups++;
            }
            applicants += g.applicants.size();
            for (ObjectNode r : g.applicants) {
                inGroup.add(s(r, "applicant_no"));
                if (!known.contains(s(r, "applicant_no"))) {
                    unknown++;
                }
            }
            for (ObjectNode r : g.members) {
                members.add(s(r, "employee_no"));
            }
        }
        // 조가 없는 지원자: 지원자 목록(기본사항)에는 있는데 어느 조에도 들어 있지 않다
        ArrayNode unassigned = out.putArray("unassigned");
        for (ObjectNode r : data.rows(NewGradKinds.APPLICANT)) {
            if (inGroup.contains(s(r, "applicant_no"))) {
                continue;
            }
            ObjectNode a = unassigned.addObject();
            a.put("applicantNo", s(r, "applicant_no"));
            a.put("name", s(r, "name"));
            a.put("applyDivision", s(r, "apply_division"));
            a.put("jobCategory", s(r, "job_category"));
            a.put("majorField", s(r, "major_field"));
        }
        ObjectNode summary = out.putObject("summary");
        summary.put("days", days.size());
        summary.put("groups", groups.size());
        summary.put("applicants", applicants);
        summary.put("interviewers", members.size());
        summary.put("unknownApplicants", unknown);
        summary.put("unassignedApplicants", unassigned.size());
        summary.put("lockedGroups", lockedGroups);
        // 조 고치기에 실어 보내는 값: 그 사이에 다른 사람이 일정을 고쳤으면 저장을 받지 않는다
        out.put("version", NewGradStore.scheduleVersion(data));
        return out;
    }

    /** 조에 넣을 수 있는 면접위원 한 명. */
    private static final class Member {
        final String employeeNo;
        final String name;
        final String department;
        final String company;
        final String knoxId;

        Member(String employeeNo, String name, String department, String company, String knoxId) {
            this.employeeNo = employeeNo;
            this.name = name;
            this.department = department == null ? "" : department;
            this.company = company == null ? "" : company;
            this.knoxId = knoxId == null ? "" : knoxId;
        }
    }

    /**
     * 면접위원으로 넣을 수 있는 사람: 일정 파일의 면접위원(사번마다 한 번) + 면접위원인 사용자.
     * 인사 정보({@link HrDirectory})는 사번으로만 찾을 수 있어 여기에 미리 넣지 못한다. 찾기와 저장에서 사번이 정확히 맞을 때 더한다.
     */
    private Map<String, Member> memberPool(NewGradStore.Snapshot data) {
        Map<String, Member> pool = new LinkedHashMap<String, Member>();
        for (ObjectNode r : data.rows(NewGradKinds.SCHEDULE_INTERVIEWER)) {
            String no = s(r, "employee_no");
            if (!pool.containsKey(no)) {
                pool.put(no, new Member(no, s(r, "name"), s(r, "department"), s(r, "company"), s(r, "knox_id")));
            }
        }
        for (UserAccount u : userService.listActive()) {
            if (u.getRole() == UserRole.INTERVIEWER && !pool.containsKey(u.getEmployeeNo())) {
                pool.put(u.getEmployeeNo(), new Member(u.getEmployeeNo(), u.getName(), u.getDepartment(), props.getDefaultCompany(), ""));
            }
        }
        return pool;
    }

    /** 사번이 정확히 맞는 사람을 인사 정보에서 찾아 풀에 더한다. 찾았으면 그 사람. */
    private Member fromHr(Map<String, Member> pool, String employeeNo) {
        String key = employeeNo == null ? "" : employeeNo.trim().toUpperCase();
        if (key.isEmpty() || pool.containsKey(key)) {
            return pool.get(key);
        }
        HrDirectory.Person p = hrDirectory.find(key).orElse(null);
        if (p == null) {
            return null;
        }
        Member m = new Member(p.getEmployeeNo(), p.getName(), p.getDepartment(), props.getDefaultCompany(), "");
        pool.put(m.employeeNo, m);
        return m;
    }

    /** 조에 넣을 면접위원 찾기(이름 · 사번). 같은 날 다른 조에 있으면 sameDay 에 그 조들이 온다. */
    @Transactional(readOnly = true)
    public ObjectNode members(String q, String groupCode) {
        ObjectNode out = Json.object();
        ArrayNode items = out.putArray("items");
        String k = q == null ? "" : q.trim().toLowerCase();
        if (k.isEmpty()) {
            return out;
        }
        NewGradStore.Snapshot data = store.snapshot();
        List<NewGradGroups.Group> groups = NewGradGroups.of(data);
        String date = null;
        for (NewGradGroups.Group g : groups) {
            if (g.code.equals(groupCode)) {
                date = g.date;
            }
        }
        Map<String, Member> pool = memberPool(data);
        fromHr(pool, q);
        for (Member p : pool.values()) {
            if (items.size() >= props.getSearchLimit()) {
                break;
            }
            if (!p.name.toLowerCase().contains(k) && !p.employeeNo.toLowerCase().contains(k)) {
                continue;
            }
            ObjectNode item = items.addObject();
            item.put("employeeNo", p.employeeNo);
            item.put("name", p.name);
            item.put("department", p.department);
            item.put("company", p.company);
            item.put("knoxId", p.knoxId);
            ArrayNode sameDay = item.putArray("sameDay");
            if (date != null) {
                for (NewGradGroups.Group g : groups) {
                    if (date.equals(g.date) && !g.code.equals(groupCode) && g.hasMember(p.employeeNo)) {
                        sameDay.add(g.code);
                    }
                }
            }
        }
        return out;
    }

    /** 조에 넣을 수 있는 지원자: 지원자 목록(기본사항) + 일정 파일에만 있는 지원자. 접수번호 → [이름, 지원부문, 지원직군, 전공계열] */
    private Map<String, String[]> applicantPool(NewGradStore.Snapshot data) {
        Map<String, String[]> pool = new LinkedHashMap<String, String[]>();
        for (ObjectNode r : data.rows(NewGradKinds.APPLICANT)) {
            pool.put(s(r, "applicant_no"), new String[] { s(r, "name"), s(r, "apply_division"), s(r, "job_category"), s(r, "major_field") });
        }
        for (ObjectNode r : data.rows(NewGradKinds.SCHEDULE_APPLICANT)) {
            if (!pool.containsKey(s(r, "applicant_no"))) {
                pool.put(s(r, "applicant_no"), new String[] { s(r, "name"), s(r, "division"), s(r, "job_category"), s(r, "major_field") });
            }
        }
        return pool;
    }

    /** 조에 넣을 지원자 찾기(이름 · 접수번호). 지금 들어 있는 조와 순번을 함께 준다. 지난 조의 지원자는 옮길 수 없다(locked). */
    @Transactional(readOnly = true)
    public ObjectNode applicants(String q) {
        ObjectNode out = Json.object();
        ArrayNode items = out.putArray("items");
        String k = q == null ? "" : q.trim().toLowerCase();
        if (k.isEmpty()) {
            return out;
        }
        NewGradStore.Snapshot data = store.snapshot();
        Map<String, NewGradGroups.Group> where = new HashMap<String, NewGradGroups.Group>();
        Map<String, Integer> orders = new HashMap<String, Integer>();
        for (NewGradGroups.Group g : NewGradGroups.of(data)) {
            for (ObjectNode r : g.applicants) {
                where.put(s(r, "applicant_no"), g);
                orders.put(s(r, "applicant_no"), Integer.valueOf(n(r, "order_no")));
            }
        }
        for (Map.Entry<String, String[]> e : applicantPool(data).entrySet()) {
            if (items.size() >= props.getSearchLimit()) {
                break;
            }
            String no = e.getKey();
            String[] p = e.getValue();
            if (!p[0].toLowerCase().contains(k) && !no.toLowerCase().contains(k)) {
                continue;
            }
            ObjectNode item = items.addObject();
            item.put("applicantNo", no);
            item.put("name", p[0]);
            item.put("applyDivision", p[1]);
            item.put("jobCategory", p[2]);
            item.put("majorField", p[3]);
            NewGradGroups.Group g = where.get(no);
            if (g == null) {
                item.putNull("groupCode");
                item.putNull("order");
                item.put("locked", false);
            } else {
                item.put("groupCode", g.code);
                item.put("order", orders.get(no).intValue());
                item.put("locked", g.locked);
            }
        }
        return out;
    }

    /**
     * 조 하나의 면접위원과 지원자를 통째로 바꾼다. body: { interviewers: [{ employeeNo }], applicants: [접수번호](순번대로) }
     * - 면접일이 지난 조는 고칠 수 없다(오늘의 조는 된다). 지난 조에 있는 지원자를 데려올 수도 없다.
     * - 다른 조에 있던 지원자를 넣으면 그 조에서 빠지고, 그 조의 순번을 다시 매긴다.
     * - version(선택): 화면이 GET /new-grad/schedule 에서 읽은 값. 지금의 값과 다르면(그 사이에 다른 사람이 조를 고쳤거나 일정 파일을 올렸다) 409 SCHEDULE_CHANGED.
     *   일정을 잠근 뒤에 견주므로, 두 사람이 동시에 저장해도 뒤 사람은 앞 사람이 저장한 뒤의 값과 견주어져 거절된다.
     * - 면접위원 파일의 구분 칸은 있던 값을 그대로 둔다(화면에서 넣은 사람은 빈칸). 지원자의 시간(오전 · 오후)도 그 지원자의 값을 그대로 둔다.
     */
    @Transactional
    public ObjectNode saveGroup(String code, JsonNode body, CurrentUser user) {
        store.lockSchedule();
        NewGradStore.Snapshot data = store.snapshot();
        String seen = body == null ? "" : body.path("version").asText("").trim();
        if (!seen.isEmpty() && !seen.equals(NewGradStore.scheduleVersion(data))) {
            throw ApiException.conflict("SCHEDULE_CHANGED", "다른 사람이 먼저 면접 일정을 고쳤습니다. 화면을 새로 읽었으니 내용을 확인한 뒤 다시 고쳐 주세요.");
        }
        List<NewGradGroups.Group> groups = NewGradGroups.of(data);
        NewGradGroups.Group g = null;
        for (NewGradGroups.Group x : groups) {
            if (x.code.equals(code)) {
                g = x;
            }
        }
        if (g == null) {
            throw ApiException.notFound("GROUP_NOT_FOUND", "조를 찾을 수 없습니다.");
        }
        if (g.locked) {
            throw ApiException.conflict("SCHEDULE_LOCKED", "면접일이 지난 조는 고칠 수 없습니다.");
        }
        List<String> memberNos = new ArrayList<String>();
        JsonNode ms = body == null ? null : body.get("interviewers");
        if (ms != null && ms.isArray()) {
            for (JsonNode m : ms) {
                memberNos.add(m.path("employeeNo").asText("").trim());
            }
        }
        List<String> applicantNos = new ArrayList<String>();
        JsonNode as = body == null ? null : body.get("applicants");
        if (as != null && as.isArray()) {
            for (JsonNode a : as) {
                applicantNos.add(a.asText("").trim());
            }
        }
        if (new HashSet<String>(memberNos).size() != memberNos.size()) {
            throw NewGradViews.invalid("같은 면접위원이 두 번 들어 있습니다.");
        }
        if (new HashSet<String>(applicantNos).size() != applicantNos.size()) {
            throw NewGradViews.invalid("같은 지원자가 두 번 들어 있습니다.");
        }
        Map<String, Member> memberPool = memberPool(data);
        List<Member> members = new ArrayList<Member>();
        for (String no : memberNos) {
            Member m = memberPool.containsKey(no) ? memberPool.get(no) : fromHr(memberPool, no);
            if (m == null) {
                throw ApiException.badRequest("MEMBER_NOT_FOUND", "찾을 수 없는 면접위원이 있습니다.");
            }
            members.add(m);
        }
        Map<String, String[]> applicantPool = applicantPool(data);
        for (String no : applicantNos) {
            if (!applicantPool.containsKey(no)) {
                throw ApiException.badRequest("APPLICANT_NOT_FOUND", "찾을 수 없는 지원자가 있습니다.");
            }
        }
        Map<String, NewGradGroups.Group> where = new HashMap<String, NewGradGroups.Group>();
        for (NewGradGroups.Group x : groups) {
            for (ObjectNode r : x.applicants) {
                where.put(s(r, "applicant_no"), x);
            }
        }
        for (String no : applicantNos) {
            NewGradGroups.Group from = where.get(no);
            if (from != null && !from.code.equals(code) && from.locked) {
                throw ApiException.conflict("SCHEDULE_LOCKED", "면접일이 지난 조의 지원자는 옮길 수 없습니다.");
            }
        }

        // 조의 날짜를 적어 둔다: 지원자를 모두 빼도 그 조가 날짜와 함께 남는다. 지원자를 내준 다른 조도 같다
        store.saveGroupDate(code, parseDate(g.date));
        for (String no : applicantNos) {
            NewGradGroups.Group from = where.get(no);
            if (from != null && !from.code.equals(code)) {
                store.saveGroupDate(from.code, parseDate(from.date));
            }
        }

        // 면접위원 파일: 이 조의 줄을 새로 쓴다
        Map<String, String> keptCategory = new HashMap<String, String>();
        List<ObjectNode> memberRows = new ArrayList<ObjectNode>();
        for (ObjectNode r : data.rows(NewGradKinds.SCHEDULE_INTERVIEWER)) {
            if (s(r, "group_code").equals(code)) {
                keptCategory.put(s(r, "employee_no"), s(r, "category"));
            } else {
                memberRows.add(r.deepCopy());
            }
        }
        for (int i = 0; i < members.size(); i++) {
            Member p = members.get(i);
            ObjectNode r = Json.object();
            r.put("no", 0);
            r.put("group_code", code);
            r.put("member_no", i + 1);
            r.put("member_id", code + "-" + (i + 1));
            r.put("category", keptCategory.containsKey(p.employeeNo) ? keptCategory.get(p.employeeNo) : "");
            r.put("employee_no", p.employeeNo);
            r.put("name", p.name);
            r.put("company", p.company);
            r.put("department", p.department);
            r.put("last_logout", "");
            r.put("closed", "N");
            r.put("knox_id", p.knoxId);
            memberRows.add(r);
        }
        Collections.sort(memberRows, new Comparator<ObjectNode>() {
            @Override
            public int compare(ObjectNode x, ObjectNode y) {
                int c = NewGradGroups.natural(s(x, "group_code"), s(y, "group_code"));
                return c != 0 ? c : Integer.compare(n(x, "member_no"), n(y, "member_no"));
            }
        });
        renumber(memberRows);
        store.saveEdited(NewGradKinds.SCHEDULE_INTERVIEWER, memberRows, user.getName());

        // 지원자 일정 파일: 이 조의 줄을 새로 쓰고, 다른 조에서 데려온 지원자는 그 조에서 뺀 뒤 그 조의 순번을 다시 매긴다
        Set<String> moved = new HashSet<String>(applicantNos);
        Map<String, String> halfOf = new HashMap<String, String>();
        List<ObjectNode> rest = new ArrayList<ObjectNode>();
        for (ObjectNode r : data.rows(NewGradKinds.SCHEDULE_APPLICANT)) {
            halfOf.put(s(r, "applicant_no"), s(r, "half"));
            if (!s(r, "group_code").equals(code) && !moved.contains(s(r, "applicant_no"))) {
                rest.add(r.deepCopy());
            }
        }
        Collections.sort(rest, new Comparator<ObjectNode>() {
            @Override
            public int compare(ObjectNode x, ObjectNode y) {
                int c = NewGradGroups.natural(s(x, "group_code"), s(y, "group_code"));
                return c != 0 ? c : Integer.compare(n(x, "order_no"), n(y, "order_no"));
            }
        });
        Map<String, Integer> reorder = new HashMap<String, Integer>();
        List<ObjectNode> applicantRows = new ArrayList<ObjectNode>();
        for (ObjectNode r : rest) {
            Integer before = reorder.get(s(r, "group_code"));
            int next = before == null ? 1 : before.intValue() + 1;
            reorder.put(s(r, "group_code"), Integer.valueOf(next));
            r.put("order_no", next);
            applicantRows.add(r);
        }
        for (int i = 0; i < applicantNos.size(); i++) {
            String no = applicantNos.get(i);
            String[] p = applicantPool.get(no);
            ObjectNode r = Json.object();
            r.put("no", 0);
            r.put("name", p[0]);
            r.put("applicant_no", no);
            r.put("division", p[1]);
            r.put("job_category", p[2]);
            r.put("major_field", p[3]);
            r.put("group_code", code);
            r.put("order_no", i + 1);
            r.put("interview_date", g.date == null ? "" : g.date);
            r.put("half", halfOf.containsKey(no) ? halfOf.get(no) : "");
            applicantRows.add(r);
        }
        Collections.sort(applicantRows, new Comparator<ObjectNode>() {
            @Override
            public int compare(ObjectNode x, ObjectNode y) {
                String dx = s(x, "interview_date").isEmpty() ? "9" : s(x, "interview_date");
                String dy = s(y, "interview_date").isEmpty() ? "9" : s(y, "interview_date");
                int c = dx.compareTo(dy);
                if (c == 0) {
                    c = NewGradGroups.natural(s(x, "group_code"), s(y, "group_code"));
                }
                return c != 0 ? c : Integer.compare(n(x, "order_no"), n(y, "order_no"));
            }
        });
        renumber(applicantRows);
        store.saveEdited(NewGradKinds.SCHEDULE_APPLICANT, applicantRows, user.getName());

        ensureUsers(memberRows);

        // 고친 조를 새로 읽어 돌려준다
        NewGradStore.Snapshot after = store.snapshot();
        Set<String> known = NewGradGroups.knownApplicants(after);
        for (NewGradGroups.Group x : NewGradGroups.of(after)) {
            if (x.code.equals(code)) {
                return x.view(known);
            }
        }
        throw ApiException.notFound("GROUP_NOT_FOUND", "조를 찾을 수 없습니다.");
    }

    /** YYYY-MM-DD 가 아니면 null. */
    private static LocalDate parseDate(String date) {
        try {
            return date == null ? null : LocalDate.parse(date);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static void renumber(List<ObjectNode> rows) {
        for (int i = 0; i < rows.size(); i++) {
            rows.get(i).put("no", i + 1);
        }
    }

    /**
     * 엑셀 내려받기에 쓸 줄: 올리는 양식과 같은 열로 준다. date 를 주면 그 면접일의 조만.
     * 화면이 이 줄로 엑셀 파일을 만든다. 번호는 받는 파일 안에서 1부터 다시 매긴다.
     */
    @Transactional(readOnly = true)
    public ObjectNode export(String dateParam) {
        NewGradStore.Snapshot data = store.snapshot();
        String date = dateParam == null ? "" : dateParam.trim();
        Set<String> codes = new HashSet<String>();
        for (NewGradGroups.Group g : NewGradGroups.of(data)) {
            if (date.isEmpty() || date.equals(g.date)) {
                codes.add(g.code);
            }
        }
        if (!date.isEmpty() && codes.isEmpty()) {
            throw ApiException.notFound("SCHEDULE_DAY_NOT_FOUND", "그 날의 면접 일정이 없습니다.");
        }
        String tag = date.isEmpty() ? "전체" : date.replace("-", "");
        ObjectNode out = Json.object();
        if (date.isEmpty()) {
            out.putNull("date");
        } else {
            out.put("date", date);
        }
        ArrayNode files = out.putArray("files");
        for (String[] t : NewGradKinds.SCHEDULE_FILES) {
            boolean applicant = "APPLICANT".equals(t[0]);
            String[][] cols = applicant ? NewGradKinds.SCHEDULE_APPLICANT_COLUMNS : NewGradKinds.SCHEDULE_INTERVIEWER_COLUMNS;
            List<ObjectNode> rows = new ArrayList<ObjectNode>();
            for (ObjectNode r : data.rows(t[2])) {
                if (codes.contains(s(r, "group_code"))) {
                    rows.add(r);
                }
            }
            Collections.sort(rows, new Comparator<ObjectNode>() {
                @Override
                public int compare(ObjectNode x, ObjectNode y) {
                    return Integer.compare(n(x, "no"), n(y, "no"));
                }
            });
            ObjectNode f = files.addObject();
            f.put("kind", t[0]);
            f.put("name", t[1]);
            f.put("fileName", "면접일정_" + (applicant ? "지원자" : "면접위원") + "_" + tag + ".xlsx");
            ArrayNode columns = f.putArray("columns");
            for (String[] c : cols) {
                columns.add(c[0]);
            }
            ArrayNode outRows = f.putArray("rows");
            for (int i = 0; i < rows.size(); i++) {
                ArrayNode line = outRows.addArray();
                for (String[] c : cols) {
                    if ("no".equals(c[1])) {
                        line.add(i + 1);
                    } else if (c[1].isEmpty()) {
                        line.add("");
                    } else {
                        JsonNode v = rows.get(i).get(c[1]);
                        if (v == null || v.isNull()) {
                            line.add("");
                        } else {
                            line.add(v);
                        }
                    }
                }
            }
        }
        return out;
    }
}
