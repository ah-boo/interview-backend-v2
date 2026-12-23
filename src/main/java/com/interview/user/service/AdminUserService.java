package com.interview.user.service;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.databind.JsonNode;
import com.interview.auth.dto.CurrentUser;
import com.interview.common.ApiException;
import com.interview.common.Times;
import com.interview.user.dto.UserRole;
import com.interview.user.dto.UserView;
import com.interview.user.entity.Permission;
import com.interview.user.entity.PermissionAssignment;

import lombok.RequiredArgsConstructor;

/**
 * 시스템 관리 > 사용자와 권한(관리자 전용). 검사 순서와 오류 문장은 화면의 가짜 서버와 같다.
 * 면접위원은 여기서 추가하지 않는다(면접 일정에 들어오면 생긴다). 여기서는 관리자만 추가한다.
 * 사람은 사번으로 가리키고, 목록은 권한 줄(개인 관리자 · 면접위원)이 있는 사람이다(2026-12-06. 사용자 표를 읽지 않는다).
 */
@Service
@RequiredArgsConstructor
public class AdminUserService {

    private final PersonDirectory people;
    private final PermissionService permissions;
    private final GrantService grantService;
    private final DepartmentAdmins departmentAdmins;

    /** 관리자 부서(부서 이름 순) 먼저, 그다음 관리자, 그 안에서는 이름 순(한글). 읽기 전에 면접위원 권한을 다시 맞춘다. */
    public List<Object> list(CurrentUser current) {
        grantService.sync();
        final Collator byName = Collator.getInstance(Locale.KOREAN);
        List<Map<String, Object>> depts = new ArrayList<Map<String, Object>>();
        String myCode = myDepartmentCode(current);
        for (PermissionAssignment a : departmentAdmins.rows()) {
            depts.add(departmentView(a, myCode));
        }
        Collections.sort(depts, new Comparator<Map<String, Object>>() {
            @Override
            public int compare(Map<String, Object> a, Map<String, Object> b) {
                return byName.compare(String.valueOf(a.get("name")), String.valueOf(b.get("name")));
            }
        });
        List<Object> out = new ArrayList<Object>(depts);
        out.addAll(people(current));
        return out;
    }

    /** 사람 줄: 개인 관리자 줄이나 쓸 수 있는 면접위원 줄이 있는 사람. 관리자 먼저, 그 안에서는 이름 순(한글). */
    private List<UserView> people(CurrentUser current) {
        Set<String> listed = new TreeSet<String>(permissions.personalAdmins());
        listed.addAll(permissions.holdersOf(Permission.INTERVIEWER));
        List<UserView> items = grantService.views(listed, current.getEmployeeNo());
        final Collator korean = Collator.getInstance(Locale.KOREAN);
        Collections.sort(items, new Comparator<UserView>() {
            @Override
            public int compare(UserView a, UserView b) {
                int byRole = Integer.compare(a.getRole() == UserRole.ADMIN ? 0 : 1, b.getRole() == UserRole.ADMIN ? 0 : 1);
                return byRole != 0 ? byRole : korean.compare(a.getName(), b.getName());
            }
        });
        return items;
    }

    /** 사내 사람 정보에서 찾은 한 사람 { employeeNo, name, department }. 이미 목록에 있으면 409, 사내 사람 정보에 없으면 404. */
    @Transactional(readOnly = true)
    public Map<String, Object> lookup(String employeeNo) {
        PersonDirectory.Person p = findNew(normalize(employeeNo));
        Map<String, Object> o = new LinkedHashMap<String, Object>();
        o.put("employeeNo", p.getEmployeeNo());
        o.put("name", p.getName());
        o.put("department", p.getDepartmentName());
        return o;
    }

    @Transactional
    public Object add(JsonNode body, CurrentUser current) {
        permissions.lockAdminChanges();
        // 부서에 주기(2026-12-06): { departmentCode, role }
        if (!text(body, "departmentCode").isEmpty()) {
            return addDepartment(text(body, "departmentCode").trim(), text(body, "role"), current);
        }
        PersonDirectory.Person person = findNew(normalize(text(body, "employeeNo")));
        if (!UserRole.ADMIN.name().equals(text(body, "role"))) {
            throw ApiException.badRequest("ROLE_INVALID", "면접위원은 면접 일정이 들어오면 저절로 추가됩니다. 여기서는 관리자만 추가합니다.");
        }
        String code = person.getDepartmentCode();
        if (code != null && departmentAdmins.codes().contains(code)) {
            throw ApiException.conflict("ALREADY_ADMIN", "부서(" + person.getDepartmentName() + ")로 이미 관리자 권한이 있습니다.");
        }
        permissions.grantAdmin(person.getEmployeeNo(), current.getEmployeeNo());
        return grantService.view(person.getEmployeeNo(), current.getEmployeeNo());
    }

    /** 역할 바꾸기 = 개인 관리자 줄 주기 · 빼기. 응답에 listed(바꾼 뒤에도 목록에 나오는가)를 붙인다. */
    @Transactional
    public UserView changeRole(String employeeNo, JsonNode body, CurrentUser current) {
        permissions.lockAdminChanges();
        String no = canonical(normalize(employeeNo));
        if (!grantService.listed(no)) {
            throw ApiException.notFound("USER_NOT_FOUND", "사용자를 찾을 수 없습니다.");
        }
        UserRole role = role(text(body, "role"));
        if (role == null) {
            throw ApiException.badRequest("ROLE_INVALID", "역할을 골라 주세요.");
        }
        if (no.equals(current.getEmployeeNo())) {
            throw ApiException.conflict("SELF_ROLE", "내 역할은 스스로 바꿀 수 없습니다. 다른 관리자에게 요청해 주세요.");
        }
        // 부서로 받은 관리자 권한은 여기서 바꾸지 않는다(2026-12-06)
        boolean personal = permissions.isPersonalAdmin(no);
        boolean byDept = departmentAdmins.isAdmin(no);
        if (!personal && byDept) {
            String dept = people.findStored(no).map(PersonDirectory.Person::getDepartmentName).orElse("-");
            if (role == UserRole.ADMIN) {
                throw ApiException.conflict("ALREADY_ADMIN", "부서(" + dept + ")로 이미 관리자 권한이 있습니다.");
            }
            throw ApiException.conflict("DEPT_ADMIN", "부서(" + dept + ")로 받은 관리자 권한입니다. 목록에서 그 부서 줄을 빼 주세요.");
        }
        if (personal && role != UserRole.ADMIN && !anotherAdmin(no, null)) {
            throw ApiException.conflict("LAST_ADMIN", "관리자가 한 명은 있어야 합니다.");
        }
        if (role == UserRole.ADMIN) {
            permissions.grantAdmin(no, current.getEmployeeNo());
        } else {
            permissions.revokeAdmin(no);
        }
        return grantService.view(no, current.getEmployeeNo()).withListed(grantService.listed(no));
    }

    // ---- 부서에 관리자 권한 주기(API 명세 8장. 2026-12-06) ----

    /** 부서 찾기: { code, name, memberCount, admin }(8개까지). */
    @Transactional(readOnly = true)
    public List<Map<String, Object>> departments(String q) {
        Set<String> admins = departmentAdmins.codes();
        List<Map<String, Object>> items = new ArrayList<Map<String, Object>>();
        for (PersonDirectory.Department d : people.searchDepartments(q, 8)) {
            Map<String, Object> o = new LinkedHashMap<String, Object>();
            o.put("code", d.getCode());
            o.put("name", d.getName());
            o.put("memberCount", people.memberCount(d.getCode()));
            o.put("admin", admins.contains(d.getCode()));
            items.add(o);
        }
        return items;
    }

    private Map<String, Object> addDepartment(String code, String role, CurrentUser current) {
        if (!UserRole.ADMIN.name().equals(role)) {
            throw ApiException.badRequest("ROLE_INVALID", "면접위원은 면접 일정이 들어오면 저절로 추가됩니다. 여기서는 관리자만 추가합니다.");
        }
        if (!people.findDepartment(code).isPresent()) {
            throw ApiException.notFound("DEPARTMENT_NOT_FOUND", "부서를 찾을 수 없습니다.");
        }
        if (departmentAdmins.codes().contains(code)) {
            throw ApiException.conflict("DEPARTMENT_EXISTS", "이미 관리자 권한이 있는 부서입니다.");
        }
        return departmentView(departmentAdmins.grant(code, current.getEmployeeNo()), myDepartmentCode(current));
    }

    /** 관리자 부서 빼기 = 그 부서 줄을 지운다. 개인으로 받은 관리자와 일정으로 받은 면접위원 권한은 그대로다. */
    @Transactional
    public void removeDepartment(String code, CurrentUser current) {
        permissions.lockAdminChanges();
        if (!departmentAdmins.codes().contains(code)) {
            throw ApiException.notFound("DEPARTMENT_NOT_FOUND", "관리자 권한이 있는 부서가 아닙니다.");
        }
        String myNo = current.getEmployeeNo();
        if (!permissions.isPersonalAdmin(myNo) && code.equals(departmentAdmins.codeOf(myNo))) {
            throw ApiException.conflict("SELF_ROLE", "내 권한은 스스로 바꿀 수 없습니다. 다른 관리자에게 요청해 주세요.");
        }
        if (!anotherAdmin(null, code)) {
            throw ApiException.conflict("LAST_ADMIN", "관리자가 한 명은 있어야 합니다.");
        }
        departmentAdmins.revoke(code);
    }

    /**
     * 그 뒤에도 관리자가 남는가(부서로 받은 사람도 센다). skipEmployeeNo: 그 사람의 개인 관리자 줄을 뺀다면, skipCode: 그 부서 줄을 뺀다면.
     * 개인 관리자 줄이 다른 사람에게 있거나, 남는 관리자 부서에 로그인할 수 있는 사람(녹스아이디로 찾을 수 있는 사람)이 있으면 남는다.
     * 개인 관리자도 사내 사람 정보에 있는 사람만 센다: 퇴사해 빠진 사람은 로그인하지 못한다(2026-12-06 점검 M2).
     * 부르는 쪽은 먼저 permissions.lockAdminChanges() 로 관리자 바꾸기를 한 줄로 세운다.
     */
    private boolean anotherAdmin(String skipEmployeeNo, String skipCode) {
        Set<String> others = new TreeSet<String>(permissions.personalAdmins());
        if (skipEmployeeNo != null) {
            others.remove(skipEmployeeNo);
        }
        if (!people.findAll(others).isEmpty()) {
            return true;
        }
        for (String code : departmentAdmins.codes()) {
            // 사람 수가 아니라 로그인할 수 있는 사람이 있는지를 본다(녹스아이디가 없는 사람만 있는 부서는 세지 않는다. 2026-12-19 코드 검토)
            if (!code.equals(skipCode) && people.hasLoginMember(code)) {
                return true;
            }
        }
        return false;
    }

    private String myDepartmentCode(CurrentUser current) {
        return current == null ? null : departmentAdmins.codeOf(current.getEmployeeNo());
    }

    /** 부서 줄: { kind, code, name, department, role, memberCount, roleAt, roleBy, me } */
    private Map<String, Object> departmentView(PermissionAssignment a, String myCode) {
        String code = a.getDepartmentCode();
        String name = people.findDepartment(code).map(PersonDirectory.Department::getName).orElse(code);
        Map<String, Object> o = new LinkedHashMap<String, Object>();
        o.put("kind", "DEPARTMENT");
        o.put("code", code);
        o.put("name", name);
        o.put("department", name);
        o.put("role", UserRole.ADMIN.name());
        o.put("memberCount", people.memberCount(code));
        o.put("roleAt", Times.toOffset(a.getCreatedAt()));
        String by = people.nameOf(a.getCreatedBy());
        o.put("roleBy", by == null ? "-" : by);
        o.put("me", code.equals(myCode));
        return o;
    }

    /** 추가할 수 있는 사람: 목록에 이미 있으면 409(관리자 · 면접위원으로 나눠 말한다), 사내 사람 정보에 없으면 404. */
    private PersonDirectory.Person findNew(String employeeNo) {
        // 적은 값의 대소문자가 달라도 사내 사람 정보의 값(저장하는 값)으로 견준다(2026-12-18 녹스아이디)
        PersonDirectory.Person person = people.find(employeeNo).orElse(null);
        String id = person == null ? employeeNo : person.getEmployeeNo();
        if (permissions.isPersonalAdmin(id)) {
            throw ApiException.conflict("USER_EXISTS", "이미 관리자입니다.");
        }
        if (grantService.listed(id)) {
            throw ApiException.conflict("USER_EXISTS", "이미 목록에 있는 면접위원입니다. 목록에서 눌러 관리자로 바꿔 주세요.");
        }
        if (person == null) {
            throw ApiException.notFound("HR_NOT_FOUND", "인사 정보에서 찾을 수 없는 Knox ID 입니다(재직 · 휴직 중인 사람만 찾습니다).");
        }
        return person;
    }

    /** 주소로 받은 직원 ID: 사내 사람 정보에 있으면 그 값(대소문자까지 저장된 값), 없으면 받은 그대로. */
    private String canonical(String employeeNo) {
        return people.find(employeeNo).map(PersonDirectory.Person::getEmployeeNo).orElse(employeeNo);
    }

    /** 직원 ID(녹스아이디)는 앞뒤 공백만 뗀다. 대소문자는 바꾸지 않는다(2026-12-18. 찾을 때 대소문자를 가리지 않고, 저장은 USERS 의 값으로 한다). */
    private static String normalize(String employeeNo) {
        return employeeNo == null ? "" : employeeNo.trim();
    }

    private static String text(JsonNode body, String field) {
        JsonNode node = body == null ? null : body.get(field);
        return node == null || !node.isValueNode() || node.isNull() ? "" : node.asText("");
    }

    private static UserRole role(String value) {
        for (UserRole r : UserRole.values()) {
            if (r.name().equals(value)) {
                return r;
            }
        }
        return null;
    }
}
