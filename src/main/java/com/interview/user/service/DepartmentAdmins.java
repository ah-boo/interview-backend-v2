package com.interview.user.service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Component;

import com.interview.common.Times;
import com.interview.user.entity.Permission;
import com.interview.user.entity.PermissionAssignment;
import com.interview.user.repository.PermissionAssignmentRepository;

import lombok.RequiredArgsConstructor;

/**
 * 부서로 받은 관리자 권한(API 명세 8장 · 새 DB 구상 system-db.md 2절. 2026-12-06): 표 ITV_PERM_ASGN 의 부서 줄(권한 ADMIN, 받은 곳 MANUAL).
 * 사람의 관리자 권한은 개인으로 받은 줄(PermissionService)과 그 사람의 부서로 받은 줄을 합친다.
 */
@Component
@RequiredArgsConstructor
public class DepartmentAdmins {

    private final PermissionAssignmentRepository assignmentRepository;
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
    public String codeOf(String employeeNo) {
        return people.findStored(employeeNo).map(PersonDirectory.Person::getDepartmentCode).orElse(null);
    }

    /** 그 사람(녹스아이디)의 부서가 관리자 부서인가. 부서 코드가 정확히 같을 때만이다(상위 부서에 준 권한은 하위 부서에 미치지 않는다). */
    public boolean isAdmin(String employeeNo) {
        String code = codeOf(employeeNo);
        return code != null && codes().contains(code);
    }

    /** 미리 읽은 사람으로 본다(사람을 다시 찾지 않는다). person 이 없으면 false. */
    public boolean isAdmin(PersonDirectory.Person person) {
        return person != null && person.getDepartmentCode() != null && codes().contains(person.getDepartmentCode());
    }

    /** 그 부서의 쓸 수 있는 관리자 줄(없으면 null). */
    public PermissionAssignment rowOf(String code) {
        for (PermissionAssignment a : rows()) {
            if (a.getDepartmentCode().equals(code)) {
                return a;
            }
        }
        return null;
    }

    /** 부서에 관리자 권한을 준다(기한 없음). 권한 두 줄은 서버가 뜰 때 넣어 둔다(PermissionInitializer). */
    public PermissionAssignment grant(String code, String who) {
        LocalDateTime now = Times.now();
        PermissionAssignment a = new PermissionAssignment();
        a.setPermissionCode(Permission.ADMIN);
        a.setDepartmentCode(code);
        a.setGrantSource(PermissionAssignment.MANUAL);
        a.setStartAt(now);
        a.stamp(who, now);
        return assignmentRepository.save(a);
    }

    /** 부서의 관리자 줄을 지운다(거두기는 줄을 실제로 지운다. system-db.md 2절 4번). */
    public void revoke(String code) {
        for (PermissionAssignment a : assignmentRepository.findByPermissionCodeAndDepartmentCodeIsNotNull(Permission.ADMIN)) {
            if (code.equals(a.getDepartmentCode())) {
                assignmentRepository.delete(a);
            }
        }
    }
}
