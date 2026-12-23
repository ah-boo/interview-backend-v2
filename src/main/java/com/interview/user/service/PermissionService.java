package com.interview.user.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.interview.agentconfig.entity.AuditedRow;
import com.interview.common.Times;
import com.interview.user.entity.Permission;
import com.interview.user.entity.PermissionAssignment;
import com.interview.user.repository.PermissionAssignmentRepository;
import com.interview.user.repository.PermissionRepository;

import lombok.RequiredArgsConstructor;

/**
 * 권한 표(새 DB 구상 `system-db.md` 2절 · 3.1 · 3.2): 권한 종류 `permission` 과 권한 연결 `ITV_PERM_ASGN`.
 * <ul>
 * <li>쓸 수 있는 줄: 시작 ≤ 지금 &lt; 끝(끝이 비면 기한 없음).</li>
 * <li>개인 관리자 = (ADMIN, 사번, MANUAL) 줄. 관리자가 주고 빼면 줄을 넣고 지운다.</li>
 * <li>면접위원 = 받은 곳(신입 일정 · 경력 일정)마다 (INTERVIEWER, 사번, 받은 곳) 줄. 끝 = 그 곳의 마지막 면접일 + app.grant.days 의 다음 날 0시.
 * 일정에서 다시 맞출 때 만들거나 끝을 다시 계산한다(등록 · 수정아이디 SYSTEM). 일정에서 빠진 사람의 줄은 그대로 둔다.</li>
 * <li>만료 · 거두기는 줄을 실제로 지운다(지움 표시를 쓰지 않는 예외. 2절 4번). 지운 줄은 서버 로그에 남긴다.</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
public class PermissionService {

    private static final Logger log = LoggerFactory.getLogger(PermissionService.class);

    private final PermissionAssignmentRepository repository;
    private final PermissionRepository permissionRepository;
    private final GrantProperties grantProps;

    /** 권한 두 줄(ADMIN · INTERVIEWER)이 없으면 설계의 문구로 넣는다(system-db.sql). */
    @Transactional
    public void ensurePermissions() {
        LocalDateTime now = Times.now();
        ensure(Permission.ADMIN, "관리자", "에이전트 · 지원자 · 면접 일정 · 시스템 관리를 모두 쓴다", 1, now);
        ensure(Permission.INTERVIEWER, "면접위원", "맡은 면접의 사전 리포트 · 질문 · 면접 방 · 리포트를 본다", 2, now);
    }

    /**
     * 관리자 권한을 바꾸는 일(역할 바꾸기 · 관리자 추가 · 관리자 부서 빼기)을 한 줄로 세운다: 권한 줄 ADMIN 을 잠근다(SELECT … FOR UPDATE).
     * 부르는 쪽의 트랜잭션이 끝날 때까지 다른 관리자 바꾸기는 기다린다. 그래서 "관리자가 남는가" 검사와 줄 지우기 사이에 끼어들지 못한다
     * (관리자 둘이 서로를 동시에 내려 0명이 되던 것. 2026-12-06 점검 M2). 권한 줄은 서버가 뜰 때 넣어 둔다(PermissionInitializer).
     */
    @Transactional
    public void lockAdminChanges() {
        if (!permissionRepository.findWithLockByCode(Permission.ADMIN).isPresent()) {
            throw new IllegalStateException("권한 줄 ADMIN 이 없습니다(서버가 뜰 때 넣는다).");
        }
    }

    /** 처음 관리자: 그 사번에 개인 관리자 줄이 없으면 넣는다(등록아이디 SYSTEM). 넣었으면 true. */
    @Transactional
    public boolean ensureInitialAdmin(String employeeNo) {
        if (isPersonalAdmin(employeeNo)) {
            return false;
        }
        grantAdmin(employeeNo, AuditedRow.SYSTEM);
        return true;
    }

    /** 그 사람의 지금 쓸 수 있는 개인 줄(부서 줄은 빼고). */
    @Transactional(readOnly = true)
    public List<PermissionAssignment> usableOf(String employeeNo) {
        List<PermissionAssignment> out = new ArrayList<PermissionAssignment>();
        if (employeeNo == null) {
            return out;
        }
        LocalDateTime now = Times.now();
        for (PermissionAssignment a : repository.findByUserId(employeeNo)) {
            if (usable(a, now)) {
                out.add(a);
            }
        }
        return out;
    }

    /** 개인으로 관리자 권한을 받았는가. */
    @Transactional(readOnly = true)
    public boolean isPersonalAdmin(String employeeNo) {
        for (PermissionAssignment a : usableOf(employeeNo)) {
            if (Permission.ADMIN.equals(a.getPermissionCode())) {
                return true;
            }
        }
        return false;
    }

    /** 개인으로 관리자 권한을 받은 사람의 사번. */
    @Transactional(readOnly = true)
    public Set<String> personalAdmins() {
        return holdersOf(Permission.ADMIN);
    }

    /** 그 권한의 쓸 수 있는 개인 줄이 있는 사람의 사번(부서 줄은 빼고). */
    @Transactional(readOnly = true)
    public Set<String> holdersOf(String permissionCode) {
        Set<String> out = new HashSet<String>();
        LocalDateTime now = Times.now();
        for (PermissionAssignment a : repository.findByPermissionCodeAndUserIdIsNotNull(permissionCode)) {
            if (usable(a, now)) {
                out.add(a.getUserId());
            }
        }
        return out;
    }

    /** 개인에게 관리자 권한을 준다(받은 곳 MANUAL, 기한 없음). 이미 있으면 그 줄. */
    @Transactional
    public PermissionAssignment grantAdmin(String employeeNo, String who) {
        for (PermissionAssignment a : usableOf(employeeNo)) {
            if (Permission.ADMIN.equals(a.getPermissionCode())) {
                return a;
            }
        }
        // 같은 (권한, 사람, 받은 곳)은 하나뿐이다: 끝난 줄이 남아 있으면 먼저 지운다
        revokeAdmin(employeeNo);
        LocalDateTime now = Times.now();
        PermissionAssignment a = new PermissionAssignment();
        a.setPermissionCode(Permission.ADMIN);
        a.setUserId(employeeNo);
        a.setGrantSource(PermissionAssignment.MANUAL);
        a.setStartAt(now);
        a.stamp(who, now);
        return repository.save(a);
    }

    /** 개인의 관리자 줄을 지운다(거두기는 줄을 실제로 지운다). */
    @Transactional
    public void revokeAdmin(String employeeNo) {
        for (PermissionAssignment a : repository.findByUserId(employeeNo)) {
            if (Permission.ADMIN.equals(a.getPermissionCode())) {
                log.info("관리자 권한 줄을 지웁니다 id={} 사번={}", a.getId(), employeeNo);
                repository.delete(a);
            }
        }
    }

    /**
     * 면접위원 줄을 일정에 맞춘다. found: 사번 → [신입 마지막 면접일, 경력 마지막 면접일](없는 쪽은 null).
     * 줄이 있으면 끝을 다시 계산하고, 없으면 끝이 지금보다 뒤일 때만 만든다(이미 끝난 일정으로 줄을 다시 만들지 않는다).
     */
    @Transactional
    public void syncInterviewers(Map<String, LocalDate[]> found) {
        if (found.isEmpty()) {
            return;
        }
        LocalDateTime now = Times.now();
        for (Map.Entry<String, LocalDate[]> e : found.entrySet()) {
            String no = e.getKey();
            List<PermissionAssignment> rows = repository.findByUserId(no);
            sync(no, PermissionAssignment.NEW_GRAD_SCHEDULE, e.getValue()[0], rows, now);
            sync(no, PermissionAssignment.EXPERIENCED_SCHEDULE, e.getValue()[1], rows, now);
        }
    }

    private void sync(String no, String source, LocalDate last, List<PermissionAssignment> rows, LocalDateTime now) {
        if (last == null) {
            return;
        }
        LocalDateTime endAt = endAtFor(last);
        for (PermissionAssignment a : rows) {
            if (Permission.INTERVIEWER.equals(a.getPermissionCode()) && source.equals(a.getGrantSource())) {
                if (!endAt.isAfter(a.getStartAt())) {
                    // 면접일이 앞당겨져 끝이 시작보다 늦지 않게 됐다: 이미 끝난 줄이다. 끝을 고치면 설계의 CHECK(end_at > start_at)에 걸려
                    // 로그인이 409 가 되므로(2026-12-06 설계 제약을 테스트 DB 에 걸어 보고 찾았다) 끝난 줄을 지우는 규칙대로 지운다
                    log.info("끝난 면접위원 권한 줄을 지웁니다(면접일이 앞당겨짐) id={} 사번={} 받은 곳={}", a.getId(), no, source);
                    repository.delete(a);
                } else if (!endAt.equals(a.getEndAt())) {
                    a.setEndAt(endAt);
                    a.touch(AuditedRow.SYSTEM, now);
                }
                return;
            }
        }
        if (!endAt.isAfter(now)) {
            return;
        }
        PermissionAssignment a = new PermissionAssignment();
        a.setPermissionCode(Permission.INTERVIEWER);
        a.setUserId(no);
        a.setGrantSource(source);
        a.setStartAt(now);
        a.setEndAt(endAt);
        a.stamp(AuditedRow.SYSTEM, now);
        repository.save(a);
    }

    /** 끝난 줄(끝 ≤ 지금)을 지우고 로그에 남긴다. 지운 줄 수. */
    @Transactional
    public int deleteExpired() {
        LocalDateTime now = Times.now();
        int n = 0;
        for (PermissionAssignment a : repository.findByEndAtLessThanEqual(now)) {
            log.info("끝난 권한 줄을 지웁니다 id={} 권한={} 사번={} 부서={} 받은 곳={} 끝={}", a.getId(), a.getPermissionCode(), a.getUserId(),
                    a.getDepartmentCode(), a.getGrantSource(), a.getEndAt());
            repository.delete(a);
            n++;
        }
        return n;
    }

    /** 면접위원 줄의 끝: 마지막 면접일 + app.grant.days 의 다음 날 0시(그 시각부터 못 쓴다). */
    public LocalDateTime endAtFor(LocalDate lastInterview) {
        return lastInterview.plusDays(grantProps.getDays() + 1L).atStartOfDay();
    }

    /** 면접위원 줄의 끝에서 거꾸로 센 마지막 면접일. */
    public LocalDate lastInterviewOf(LocalDateTime endAt) {
        return endAt.toLocalDate().minusDays(grantProps.getDays() + 1L);
    }

    static boolean usable(PermissionAssignment a, LocalDateTime now) {
        return !a.isDeleted() && !a.getStartAt().isAfter(now) && (a.getEndAt() == null || a.getEndAt().isAfter(now));
    }

    private void ensure(String code, String name, String description, int order, LocalDateTime now) {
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
