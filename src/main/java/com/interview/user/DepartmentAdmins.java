package com.interview.user;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Component;

import com.interview.agentconfig.AuditedRow;
import com.interview.common.Times;

import lombok.RequiredArgsConstructor;

/**
 * 부서로 받은 관리자 권한(API 명세 8장 · 새 DB 구상 system-db.md 2절. 2026-12-06): 표 permission_assignment 의 부서 줄(권한 ADMIN, 받은 곳 MANUAL).
 * 사람의 관리자 권한은 개인으로 받은 것(아직 앞 판의 사용자 표 role)과 그 사람의 부서로 받은 줄을 합친다.
 */
@Component
@RequiredArgsConstructor
public class DepartmentAdmins {

    private final PermissionAssignmentRepository assignmentRepository;
    private final PermissionRepository permissionRepository;
    private final PersonDirectory people;

    /** 지금 쓸 수 있는 부서 관리자 줄(시작 ≤ 지금 < 끝). */
    public List<PermissionAssignment> rows() {
        LocalDateTime now = Times.now();
        List<PermissionAssignment> out = new ArrayList<PermissionAssignment>();
        for (PermissionAssignment a : assignmentRepository.findByPermissionCodeAndDepartmentCodeIsNotNull(Permission.ADMIN)) {
            if (!a.isDeleted() && !a.getStartAt().isAfter(now) && (a.getEndAt() == null || a.getEndAt().isAfter(now))) {
                out.add(a);
            }
        }
        return out;
    }

    public Set<String> codes() {
        Set<String> codes = new HashSet<String>();
        for (PermissionAssignment a : rows()) {
            codes.add(a.getDepartmentCode());
        }
        return codes;
    }

    /** 그 사람의 부서 코드(사내 USERS.DEPT_CODE. 모르면 null). */
    public String codeOf(UserAccount u) {
        return people.find(u.getEmployeeNo()).map(PersonDirectory.Person::getDepartmentCode).orElse(null);
    }

    /** 그 사람의 부서가 관리자 부서인가. */
    public boolean isAdmin(UserAccount u, Set<String> codes) {
        String code = codeOf(u);
        return code != null && codes.contains(code);
    }

    public boolean isAdmin(UserAccount u) {
        return isAdmin(u, codes());
    }

    /** 부서에 관리자 권한을 준다(기한 없음). 권한 표에 ADMIN · INTERVIEWER 줄이 없으면 먼저 넣는다. */
    PermissionAssignment grant(String code, String who) {
        LocalDateTime now = Times.now();
        ensurePermission(Permission.ADMIN, "관리자", "모든 관리자 화면을 쓴다", 1, now);
        ensurePermission(Permission.INTERVIEWER, "면접위원", "맡은 면접의 지원자와 질문을 보고 면접을 진행한다", 2, now);
        PermissionAssignment a = new PermissionAssignment();
        a.setPermissionCode(Permission.ADMIN);
        a.setDepartmentCode(code);
        a.setGrantSource(PermissionAssignment.MANUAL);
        a.setStartAt(now);
        a.stamp(who, now);
        return assignmentRepository.save(a);
    }

    /** 부서의 관리자 줄을 지운다(거두기는 줄을 실제로 지운다. system-db.md 2절 4번). */
    void revoke(String code) {
        for (PermissionAssignment a : assignmentRepository.findByPermissionCodeAndDepartmentCodeIsNotNull(Permission.ADMIN)) {
            if (code.equals(a.getDepartmentCode())) {
                assignmentRepository.delete(a);
            }
        }
    }

    private void ensurePermission(String code, String name, String description, int order, LocalDateTime now) {
        if (permissionRepository.existsById(code)) {
            return;
        }
        Permission p = new Permission();
        p.setCode(code);
        p.setName(name);
        p.setDescription(description);
        p.setSortOrder(Integer.valueOf(order));
        p.stamp(AuditedRow.SYSTEM, now);
        permissionRepository.save(p);
    }
}
