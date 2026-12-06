package com.interview.user;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import com.interview.agentconfig.AuditedRow;
import com.interview.agentconfig.Track;
import com.interview.common.ApiException;
import com.interview.common.Times;

import lombok.RequiredArgsConstructor;

/**
 * 역할과 면접위원 권한(새 DB 구상 system-db.md 2절). 원본은 권한 표 `permission_assignment` 다({@link PermissionService}).
 * 사람은 사번으로 가리키고, 이름 · 부서는 사내 사람 정보({@link PersonDirectory})에서 읽는다(2026-12-06).
 * <ul>
 * <li>관리자 = 개인 관리자 줄 또는 그 사람의 부서 관리자 줄({@link DepartmentAdmins}). 관리자는 면접위원 기한을 받지 않는다(grant null).</li>
 * <li>면접위원 권한 = 받은 곳(신입 · 경력 일정)마다 줄 하나. 만료일 = 그 곳의 마지막 면접일 + app.grant.days, 만료일 당일까지 쓴다.
 * 신입 줄과 경력 줄이 따로라 늦은 쪽까지 쓴다.</li>
 * <li>{@link #sync()}: 근거({@link GrantSource})를 읽어 줄을 만들거나 끝을 다시 계산한다. 사용자 목록을 읽을 때와 로그인할 때 부른다.</li>
 * <li>상태는 저장하지 않고 읽을 때 지금 시각으로 계산한다. 끝난 줄은 PermissionInitializer 가 지운다.</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
public class GrantService {

    private static final Logger log = LoggerFactory.getLogger(GrantService.class);

    /** 동시에 같은 줄을 넣어 유니크 제약에 걸렸을 때 다시 맞추는 횟수(처음 한 번을 뺀 수) */
    private static final int SYNC_RETRIES = 2;

    private final List<GrantSource> sources;
    private final GrantProperties props;
    private final DepartmentAdmins departmentAdmins;
    private final PermissionService permissions;
    private final PersonDirectory people;

    /** 관리자 권한을 받은 곳: PERSON(개인) · DEPARTMENT(부서로만) · null(관리자 아님). */
    public String adminVia(String employeeNo) {
        if (permissions.isPersonalAdmin(employeeNo)) {
            return "PERSON";
        }
        return departmentAdmins.isAdmin(employeeNo) ? "DEPARTMENT" : null;
    }

    /** 실제 역할: 개인이나 부서로 관리자 권한이 있으면 ADMIN, 아니면 INTERVIEWER. 토큰과 화면이 이것을 쓴다. */
    public UserRole roleOf(String employeeNo) {
        return adminVia(employeeNo) != null ? UserRole.ADMIN : UserRole.INTERVIEWER;
    }

    /**
     * 지금 면접을 맡고 있는 사람의 면접위원 줄을 다시 맞춘다(구분별 마지막 면접일 → 끝).
     * 근거에 없는 사람(면접에서 모두 빠진 사람)의 줄은 그대로 둔다.
     * 같은 사람이 동시에 로그인하면 둘 다 "줄이 없다"고 보고 넣으려 한다. 늦은 쪽은 유니크 제약
     * permission_assignment_target_unique 에 걸려 되돌려지고, 여기서 다시 맞춘다(그때는 줄이 있어 끝만 고친다).
     * 그래서 이 메서드는 트랜잭션을 열지 않는다: 줄 맞추기({@link PermissionService#syncInterviewers})가 한 번마다 자기 트랜잭션이다.
     */
    public void sync() {
        Map<String, LocalDate[]> found = new HashMap<String, LocalDate[]>(); // 사번 → [신입 마지막 날, 경력 마지막 날]
        for (GrantSource source : sources) {
            for (GrantSource.LastInterview row : source.lastInterviews()) {
                if (row.getEmployeeNo() == null || row.getTrack() == null || row.getLastDate() == null) {
                    continue;
                }
                LocalDate[] dates = found.get(row.getEmployeeNo());
                if (dates == null) {
                    dates = new LocalDate[2];
                    found.put(row.getEmployeeNo(), dates);
                }
                int at = row.getTrack() == Track.NEW_GRAD ? 0 : 1;
                dates[at] = GrantDto.later(dates[at], row.getLastDate());
            }
        }
        for (int attempt = 0;; attempt++) {
            try {
                permissions.syncInterviewers(found);
                return;
            } catch (DataIntegrityViolationException e) {
                if (attempt >= SYNC_RETRIES) {
                    throw e;
                }
                log.info("면접위원 권한 줄을 다른 요청이 먼저 넣었습니다. 다시 맞춥니다({}번째).", Integer.valueOf(attempt + 1));
            }
        }
    }

    /** 지금 쓸 수 있는 면접위원 줄로 본 권한(역할과 상관없이). 줄이 없으면 NONE. */
    public GrantDto interviewerGrant(String employeeNo) {
        LocalDate newGrad = null;
        LocalDate experienced = null;
        LocalDate newGradEnd = null;
        LocalDate experiencedEnd = null;
        for (PermissionAssignment a : permissions.usableOf(employeeNo)) {
            if (!Permission.INTERVIEWER.equals(a.getPermissionCode()) || a.getEndAt() == null) {
                continue;
            }
            LocalDate last = permissions.lastInterviewOf(a.getEndAt());
            LocalDate expires = a.getEndAt().toLocalDate().minusDays(1);
            if (PermissionAssignment.NEW_GRAD_SCHEDULE.equals(a.getGrantSource())) {
                newGrad = GrantDto.later(newGrad, last);
                newGradEnd = GrantDto.later(newGradEnd, expires);
            } else if (PermissionAssignment.EXPERIENCED_SCHEDULE.equals(a.getGrantSource())) {
                experienced = GrantDto.later(experienced, last);
                experiencedEnd = GrantDto.later(experiencedEnd, expires);
            }
        }
        return GrantDto.of(newGrad, experienced, newGradEnd, experiencedEnd, Times.today(), props.getSoonDays());
    }

    /** 응답의 grant: 관리자(부서로 받은 관리자 포함)는 null. */
    public GrantDto grantOf(String employeeNo) {
        return roleOf(employeeNo) == UserRole.ADMIN ? null : interviewerGrant(employeeNo);
    }

    /** 사용자 목록에 사람으로 나오는가: 개인 관리자 줄이나 쓸 수 있는 면접위원 줄이 있다. */
    public boolean listed(String employeeNo) {
        return permissions.isPersonalAdmin(employeeNo) || interviewerGrant(employeeNo).getState() != GrantState.NONE;
    }

    /** 로그인 응답 · GET /me 의 user(me 없음). */
    public UserView view(String employeeNo) {
        return build(employeeNo, null);
    }

    /** 사용자 목록 · 추가 · 역할 바꾸기의 한 줄. me: 지금 로그인한 본인인가(사번으로 본다). */
    public UserView view(String employeeNo, String currentEmployeeNo) {
        return build(employeeNo, Boolean.valueOf(employeeNo.equals(currentEmployeeNo)));
    }

    private UserView build(String employeeNo, Boolean me) {
        PersonDirectory.Person person = people.find(employeeNo).orElse(null);
        String via = adminVia(employeeNo);
        GrantDto interviewer = interviewerGrant(employeeNo);
        PermissionAssignment basis = roleRow(employeeNo, via);
        return new UserView(employeeNo, person == null ? "-" : person.getName(), person == null ? "-" : person.getDepartmentName(),
                via != null ? UserRole.ADMIN : UserRole.INTERVIEWER, via, interviewer.getState() != GrantState.NONE,
                basis == null ? null : Times.toOffset(basis.getCreatedAt()), basis == null ? null : byName(basis.getCreatedBy()),
                via != null ? null : interviewer, me);
    }

    /** 지금 역할을 준 권한 줄: 개인 관리자 줄, 부서로만 관리자면 그 부서 줄, 면접위원이면 쓸 수 있는 면접위원 줄 가운데 먼저 넣은 줄. */
    private PermissionAssignment roleRow(String employeeNo, String via) {
        if ("DEPARTMENT".equals(via)) {
            return departmentAdmins.rowOf(departmentAdmins.codeOf(employeeNo));
        }
        String code = via != null ? Permission.ADMIN : Permission.INTERVIEWER;
        PermissionAssignment first = null;
        for (PermissionAssignment a : permissions.usableOf(employeeNo)) {
            if (code.equals(a.getPermissionCode()) && (first == null || a.getCreatedAt().isBefore(first.getCreatedAt()))) {
                first = a;
            }
        }
        return first;
    }

    /** 등록아이디(사번)를 이름으로. 서버가 넣은 줄(SYSTEM)은 null. */
    private String byName(String createdBy) {
        if (createdBy == null || AuditedRow.SYSTEM.equals(createdBy)) {
            return null;
        }
        String name = people.nameOf(createdBy);
        return name == null ? "-" : name;
    }

    /**
     * 로그인 뒤 검사: 관리자 권한(개인 · 부서)도 쓸 수 있는 면접위원 줄도 없으면 403 GRANT_NONE.
     * 기한이 지난 줄은 지우므로 받은 적이 없는 사람과 같다. app.grant.enforce-on-login=false 이면 막지 않는다.
     */
    public void requireUsable(String employeeNo) {
        if (!props.isEnforceOnLogin() || roleOf(employeeNo) == UserRole.ADMIN
                || interviewerGrant(employeeNo).getState() != GrantState.NONE) {
            return;
        }
        throw new ApiException(HttpStatus.FORBIDDEN, "GRANT_NONE", "맡은 면접이 없어 면접위원 권한이 없습니다. 면접 일정에 들어가면 권한이 생깁니다.");
    }
}
