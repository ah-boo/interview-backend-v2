package com.interview.user.service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import com.interview.agentconfig.dto.Track;
import com.interview.agentconfig.entity.AuditedRow;
import com.interview.common.ApiException;
import com.interview.common.Times;
import com.interview.user.dto.GrantDto;
import com.interview.user.dto.GrantState;
import com.interview.user.dto.UserRole;
import com.interview.user.dto.UserView;
import com.interview.user.entity.Permission;
import com.interview.user.entity.PermissionAssignment;

import lombok.RequiredArgsConstructor;

/**
 * 역할과 면접위원 권한(새 DB 구상 system-db.md 2절). 원본은 권한 표 `ITV_PERM_ASGN` 다({@link PermissionService}).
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

    /** 면접위원 줄 맞추기를 한 번에 하나씩만 돌린다(2026-12-17. DB 에 유니크를 두지 않아 서버가 겹침을 막는다. 서버 한 대 안에서만 막힌다) */
    private final Object syncLock = new Object();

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

    /** 미리 읽은 사람으로 본다(사람을 다시 찾지 않는다. 2026-12-19 코드 검토). */
    private String adminVia(String employeeNo, PersonDirectory.Person person) {
        if (permissions.isPersonalAdmin(employeeNo)) {
            return "PERSON";
        }
        return departmentAdmins.isAdmin(person) ? "DEPARTMENT" : null;
    }

    /** 실제 역할: 개인이나 부서로 관리자 권한이 있으면 ADMIN, 아니면 INTERVIEWER. 토큰과 화면이 이것을 쓴다. */
    public UserRole roleOf(String employeeNo) {
        return adminVia(employeeNo) != null ? UserRole.ADMIN : UserRole.INTERVIEWER;
    }

    /** 로그인처럼 사람을 이미 읽은 곳에서 쓴다. */
    public UserRole roleOf(PersonDirectory.Person person) {
        return adminVia(person.getEmployeeNo(), person) != null ? UserRole.ADMIN : UserRole.INTERVIEWER;
    }

    /**
     * 지금 면접을 맡고 있는 사람의 면접위원 줄을 다시 맞춘다(구분별 마지막 면접일 → 끝).
     * 근거에 없는 사람(면접에서 모두 빠진 사람)의 줄은 그대로 둔다.
     * 같은 사람이 동시에 로그인하면 둘 다 "줄이 없다"고 보고 넣으려 한다. DB 에는 유니크가 없으므로(2026-12-17)
     * 줄 맞추기를 차례로 돌려 막는다({@link #syncInTurn}). 늦은 쪽은 앞의 것이 넣은 줄을 보고 끝만 고친다.
     * 그래서 이 메서드는 트랜잭션을 열지 않는다: 줄 맞추기({@link PermissionService#syncInterviewers})가 한 번마다 자기 트랜잭션이고,
     * 그 트랜잭션이 끝난 뒤에 다음 차례가 들어온다. 서버가 여러 대면 서버 사이에서는 막히지 않는다(`docs/setup.md`).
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
        syncInTurn(found);
    }

    /** 줄 맞추기를 차례로 돌린다(트랜잭션 하나가 끝나야 다음이 들어온다). */
    public void syncInTurn(Map<String, LocalDate[]> found) {
        synchronized (syncLock) {
            permissions.syncInterviewers(found);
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

    /** 신입 일정으로 받은 면접위원 권한이 아직 남아 있는가(역할과 상관없이). 신입 면접위원 화면이 마감한 시즌의 조를 보일지 정한다. */
    public boolean hasNewGradGrant(String employeeNo) {
        for (PermissionAssignment a : permissions.usableOf(employeeNo)) {
            if (Permission.INTERVIEWER.equals(a.getPermissionCode()) && PermissionAssignment.NEW_GRAD_SCHEDULE.equals(a.getGrantSource())) {
                return true;
            }
        }
        return false;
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

    /** 로그인 응답의 user(사람을 이미 읽었다). */
    public UserView view(PersonDirectory.Person person) {
        Line l = line(person.getEmployeeNo(), person);
        return view(l, null, l.basis == null ? null : byName(l.basis.getCreatedBy()));
    }

    /**
     * 사용자 목록의 여러 줄을 한 번에 만든다(2026-12-19 코드 검토). 사람과 "권한을 넣은 사람"의 이름을 한 명씩 찾지 않고 묶어서 읽는다
     * (사내 USERS 는 사람 수가 많다). 순서는 받은 순서다.
     */
    public List<UserView> views(Collection<String> employeeNos, String currentEmployeeNo) {
        Map<String, PersonDirectory.Person> persons = people.findAll(employeeNos);
        List<Line> lines = new ArrayList<Line>();
        Set<String> creators = new LinkedHashSet<String>();
        for (String no : employeeNos) {
            Line l = line(no, persons.get(no));
            lines.add(l);
            if (l.basis != null && l.basis.getCreatedBy() != null && !AuditedRow.SYSTEM.equals(l.basis.getCreatedBy())) {
                creators.add(l.basis.getCreatedBy());
            }
        }
        Map<String, PersonDirectory.Person> known = people.findAll(creators);
        List<UserView> out = new ArrayList<UserView>();
        for (Line l : lines) {
            String by = null;
            if (l.basis != null && l.basis.getCreatedBy() != null && !AuditedRow.SYSTEM.equals(l.basis.getCreatedBy())) {
                PersonDirectory.Person p = known.get(l.basis.getCreatedBy());
                by = p == null || p.getName() == null || p.getName().isEmpty() ? "-" : p.getName();
            }
            out.add(view(l, Boolean.valueOf(l.employeeNo.equals(currentEmployeeNo)), by));
        }
        return out;
    }

    private UserView build(String employeeNo, Boolean me) {
        Line l = line(employeeNo, people.findStored(employeeNo).orElse(null));
        return view(l, me, l.basis == null ? null : byName(l.basis.getCreatedBy()));
    }

    /** 한 사람의 줄에 필요한 것(사람 정보는 미리 읽은 것을 받는다. 없으면 null). */
    private Line line(String employeeNo, PersonDirectory.Person person) {
        Line l = new Line();
        l.employeeNo = employeeNo;
        l.person = person;
        l.via = adminVia(employeeNo, person);
        l.interviewer = interviewerGrant(employeeNo);
        l.basis = roleRow(employeeNo, l.via, person);
        return l;
    }

    private static UserView view(Line l, Boolean me, String createdByName) {
        return new UserView(l.employeeNo, l.person == null ? "-" : l.person.getName(), l.person == null ? "-" : l.person.getDepartmentName(),
                l.via != null ? UserRole.ADMIN : UserRole.INTERVIEWER, l.via, l.interviewer.getState() != GrantState.NONE,
                l.basis == null ? null : Times.toOffset(l.basis.getCreatedAt()), createdByName,
                l.via != null ? null : l.interviewer, me);
    }

    private static final class Line {
        private String employeeNo;
        private PersonDirectory.Person person;
        private String via;
        private GrantDto interviewer;
        private PermissionAssignment basis;
    }

    /** 지금 역할을 준 권한 줄: 개인 관리자 줄, 부서로만 관리자면 그 부서 줄, 면접위원이면 쓸 수 있는 면접위원 줄 가운데 먼저 넣은 줄. */
    private PermissionAssignment roleRow(String employeeNo, String via, PersonDirectory.Person person) {
        if ("DEPARTMENT".equals(via)) {
            return departmentAdmins.rowOf(person == null ? null : person.getDepartmentCode());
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
    public void requireUsable(PersonDirectory.Person person) {
        if (!props.isEnforceOnLogin() || roleOf(person) == UserRole.ADMIN
                || interviewerGrant(person.getEmployeeNo()).getState() != GrantState.NONE) {
            return;
        }
        throw new ApiException(HttpStatus.FORBIDDEN, "GRANT_NONE", "맡은 면접이 없어 면접위원 권한이 없습니다. 면접 일정에 들어가면 권한이 생깁니다.");
    }
}
