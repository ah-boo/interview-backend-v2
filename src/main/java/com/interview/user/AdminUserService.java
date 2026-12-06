package com.interview.user;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.databind.JsonNode;
import com.interview.auth.CurrentUser;
import com.interview.common.ApiException;
import com.interview.common.Times;

import lombok.RequiredArgsConstructor;

/**
 * 시스템 관리 > 사용자와 권한(관리자 전용). 검사 순서와 오류 문장은 화면의 가짜 서버와 같다.
 * 면접위원은 여기서 추가하지 않는다(면접 일정에 들어오면 생긴다). 여기서는 관리자만 추가한다.
 */
@Service
@RequiredArgsConstructor
public class AdminUserService {

    private final UserAccountRepository userRepository;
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

    private List<UserView> people(CurrentUser current) {
        List<UserAccount> users = new ArrayList<UserAccount>(userRepository.findAll());
        final Set<String> admins = departmentAdmins.codes();
        final Set<String> personal = permissions.personalAdmins();
        final Collator korean = Collator.getInstance(Locale.KOREAN);
        Collections.sort(users, new Comparator<UserAccount>() {
            @Override
            public int compare(UserAccount a, UserAccount b) {
                int byRole = Integer.compare(order(a, admins, personal), order(b, admins, personal));
                return byRole != 0 ? byRole : korean.compare(a.getName(), b.getName());
            }
        });
        List<UserView> items = new ArrayList<UserView>();
        for (UserAccount u : users) {
            items.add(grantService.view(u, current.getId()));
        }
        return items;
    }

    /** 사내 사람 정보에서 찾은 한 사람 { employeeNo, name, department }. 이미 사용자이면 409, 사내 사람 정보에 없으면 404. */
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
        UserAccount u = new UserAccount();
        u.setEmployeeNo(person.getEmployeeNo());
        u.setName(person.getName());
        u.setDepartment(person.getDepartmentName());
        u.setRole(UserRole.ADMIN);
        u.setRoleAt(Times.now());
        permissions.grantAdmin(person.getEmployeeNo(), current.getEmployeeNo());
        u.setRoleBy(current.getName());
        return grantService.view(userRepository.save(u), current.getId());
    }

    @Transactional
    public UserView changeRole(Long id, JsonNode body, CurrentUser current) {
        UserAccount u = userRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound("USER_NOT_FOUND", "사용자를 찾을 수 없습니다."));
        UserRole role = role(text(body, "role"));
        if (role == null) {
            throw ApiException.badRequest("ROLE_INVALID", "역할을 골라 주세요.");
        }
        if (u.getId().equals(current.getId())) {
            throw ApiException.conflict("SELF_ROLE", "내 역할은 스스로 바꿀 수 없습니다. 다른 관리자에게 요청해 주세요.");
        }
        // 부서로 받은 관리자 권한은 여기서 바꾸지 않는다(2026-12-06)
        boolean personal = permissions.isPersonalAdmin(u.getEmployeeNo());
        boolean byDept = departmentAdmins.isAdmin(u);
        if (!personal && byDept) {
            String dept = u.getDepartment();
            if (role == UserRole.ADMIN) {
                throw ApiException.conflict("ALREADY_ADMIN", "부서(" + dept + ")로 이미 관리자 권한이 있습니다.");
            }
            throw ApiException.conflict("DEPT_ADMIN", "부서(" + dept + ")로 받은 관리자 권한입니다. 목록에서 그 부서 줄을 빼 주세요.");
        }
        if (personal && role != UserRole.ADMIN && !anotherAdmin(u.getEmployeeNo(), null)) {
            throw ApiException.conflict("LAST_ADMIN", "관리자가 한 명은 있어야 합니다.");
        }
        // 역할 바꾸기 = 개인 관리자 줄을 주거나 뺀다(사용자 표의 역할은 함께 적어 둔다. 5단계에서 표와 함께 없앤다)
        if (role == UserRole.ADMIN) {
            permissions.grantAdmin(u.getEmployeeNo(), current.getEmployeeNo());
        } else {
            permissions.revokeAdmin(u.getEmployeeNo());
        }
        u.setRole(role);
        u.setRoleAt(Times.now());
        u.setRoleBy(current.getName());
        return grantService.view(u, current.getId());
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
        if (!departmentAdmins.codes().contains(code)) {
            throw ApiException.notFound("DEPARTMENT_NOT_FOUND", "관리자 권한이 있는 부서가 아닙니다.");
        }
        UserAccount me = userRepository.findById(current.getId()).orElse(null);
        if (me != null && !permissions.isPersonalAdmin(me.getEmployeeNo()) && code.equals(departmentAdmins.codeOf(me))) {
            throw ApiException.conflict("SELF_ROLE", "내 권한은 스스로 바꿀 수 없습니다. 다른 관리자에게 요청해 주세요.");
        }
        if (!anotherAdmin(null, code)) {
            throw ApiException.conflict("LAST_ADMIN", "관리자가 한 명은 있어야 합니다.");
        }
        departmentAdmins.revoke(code);
    }

    /**
     * 그 뒤에도 관리자가 남는가(부서로 받은 사람도 센다). skipEmployeeNo: 그 사람의 개인 관리자 줄을 뺀다면, skipCode: 그 부서 줄을 뺀다면.
     * 개인 관리자 줄이 다른 사람에게 있거나, 남는 관리자 부서에 사내 사람 정보상 사람이 있으면 남는다.
     */
    private boolean anotherAdmin(String skipEmployeeNo, String skipCode) {
        for (String no : permissions.personalAdmins()) {
            if (!no.equals(skipEmployeeNo)) {
                return true;
            }
        }
        for (String code : departmentAdmins.codes()) {
            if (!code.equals(skipCode) && people.memberCount(code) > 0) {
                return true;
            }
        }
        return false;
    }

    private String myDepartmentCode(CurrentUser current) {
        UserAccount me = current == null ? null : userRepository.findById(current.getId()).orElse(null);
        return me == null ? null : departmentAdmins.codeOf(me);
    }

    /** 부서 줄: { kind, id, code, name, department, role, memberCount, roleAt, roleBy, me } */
    private Map<String, Object> departmentView(PermissionAssignment a, String myCode) {
        String code = a.getDepartmentCode();
        String name = people.findDepartment(code).map(PersonDirectory.Department::getName).orElse(code);
        Map<String, Object> o = new LinkedHashMap<String, Object>();
        o.put("kind", "DEPARTMENT");
        o.put("id", "D:" + code);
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

    private PersonDirectory.Person findNew(String employeeNo) {
        if (userRepository.findByEmployeeNo(employeeNo).isPresent()) {
            throw ApiException.conflict("USER_EXISTS", "이미 등록된 사용자입니다.");
        }
        return people.find(employeeNo)
                .orElseThrow(() -> ApiException.notFound("HR_NOT_FOUND", "인사 정보에서 찾을 수 없는 사번입니다."));
    }

    private int order(UserAccount u, Set<String> admins, Set<String> personal) {
        return personal.contains(u.getEmployeeNo()) || departmentAdmins.isAdmin(u, admins) ? 0 : 1;
    }

    /** 사번은 앞뒤 공백을 떼고 대문자로 본다. */
    private static String normalize(String employeeNo) {
        return employeeNo == null ? "" : employeeNo.trim().toUpperCase(Locale.ROOT);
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
