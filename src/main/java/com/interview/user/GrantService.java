package com.interview.user;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.interview.agentconfig.Track;
import com.interview.common.ApiException;
import com.interview.common.Times;

import lombok.RequiredArgsConstructor;

/**
 * 역할과 면접위원 권한(새 DB 구상 system-db.md 2절). 원본은 권한 표 `permission_assignment` 다({@link PermissionService}).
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

    private final List<GrantSource> sources;
    private final GrantProperties props;
    private final DepartmentAdmins departmentAdmins;
    private final PermissionService permissions;

    /** 관리자 권한을 받은 곳: PERSON(개인) · DEPARTMENT(부서로만) · null(관리자 아님). */
    public String adminVia(UserAccount u) {
        if (permissions.isPersonalAdmin(u.getEmployeeNo())) {
            return "PERSON";
        }
        return departmentAdmins.isAdmin(u) ? "DEPARTMENT" : null;
    }

    /** 실제 역할: 개인이나 부서로 관리자 권한이 있으면 ADMIN, 아니면 INTERVIEWER. 토큰과 화면이 이것을 쓴다. */
    public UserRole roleOf(UserAccount u) {
        return adminVia(u) != null ? UserRole.ADMIN : UserRole.INTERVIEWER;
    }

    /**
     * 지금 면접을 맡고 있는 사람의 면접위원 줄을 다시 맞춘다(구분별 마지막 면접일 → 끝).
     * 근거에 없는 사람(면접에서 모두 빠진 사람)의 줄은 그대로 둔다.
     */
    @Transactional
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
        permissions.syncInterviewers(found);
    }

    /** 지금 쓸 수 있는 면접위원 줄로 본 권한. 관리자(부서로 받은 관리자 포함)는 null. */
    public GrantDto grantOf(UserAccount u) {
        if (roleOf(u) == UserRole.ADMIN) {
            return null;
        }
        LocalDate newGrad = null;
        LocalDate experienced = null;
        LocalDate expiresOn = null;
        for (PermissionAssignment a : permissions.usableOf(u.getEmployeeNo())) {
            if (!Permission.INTERVIEWER.equals(a.getPermissionCode()) || a.getEndAt() == null) {
                continue;
            }
            LocalDate last = permissions.lastInterviewOf(a.getEndAt());
            if (PermissionAssignment.NEW_GRAD_SCHEDULE.equals(a.getGrantSource())) {
                newGrad = GrantDto.later(newGrad, last);
            } else if (PermissionAssignment.EXPERIENCED_SCHEDULE.equals(a.getGrantSource())) {
                experienced = GrantDto.later(experienced, last);
            } else {
                continue;
            }
            expiresOn = GrantDto.later(expiresOn, a.getEndAt().toLocalDate().minusDays(1));
        }
        return GrantDto.of(newGrad, experienced, expiresOn, Times.today(), props.getSoonDays());
    }

    /** 로그인 응답 · GET /me 의 user. */
    public UserView view(UserAccount u) {
        String via = adminVia(u);
        return new UserView(u, via != null ? UserRole.ADMIN : UserRole.INTERVIEWER, via, grantOf(u), null);
    }

    /** 사용자 목록의 한 줄. me: 지금 로그인한 본인인가(사번으로 본다). */
    public UserView view(UserAccount u, String currentEmployeeNo) {
        String via = adminVia(u);
        return new UserView(u, via != null ? UserRole.ADMIN : UserRole.INTERVIEWER, via, grantOf(u),
                Boolean.valueOf(u.getEmployeeNo().equals(currentEmployeeNo)));
    }

    /**
     * 그 사번에 지금 쓸 수 있는 권한 줄(개인 관리자 · 부서 관리자 · 면접위원)이 하나도 없으면 403 GRANT_NONE.
     * 사용자 줄이 아직 없는 사람이 로그인할 때 쓴다. app.grant.enforce-on-login=false 이면 막지 않는다.
     */
    public void requireAnyUsable(String employeeNo) {
        if (!props.isEnforceOnLogin() || !permissions.usableOf(employeeNo).isEmpty() || departmentAdmins.isAdmin(employeeNo)) {
            return;
        }
        throw grantNone();
    }

    /**
     * 로그인 뒤 검사: 쓸 수 있는 면접위원 줄이 없는 면접위원(403 GRANT_NONE)을 막는다. 기한이 지난 줄은 지우므로 받은 적이 없는 사람과 같다.
     * app.grant.enforce-on-login=false 이면 막지 않는다.
     */
    public void requireUsable(UserAccount u) {
        if (!props.isEnforceOnLogin()) {
            return;
        }
        GrantDto grant = grantOf(u);
        if (grant != null && grant.getState() == GrantState.NONE) {
            throw grantNone();
        }
    }

    private static ApiException grantNone() {
        return new ApiException(HttpStatus.FORBIDDEN, "GRANT_NONE", "맡은 면접이 없어 면접위원 권한이 없습니다. 면접 일정에 들어가면 권한이 생깁니다.");
    }
}
