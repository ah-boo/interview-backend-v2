package com.interview.user;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.interview.common.ApiException;
import com.interview.common.Chunks;
import com.interview.common.Times;
import com.interview.agentconfig.Track;

import lombok.RequiredArgsConstructor;

/**
 * 면접위원 권한: 만료일 = 그 사람이 맡은 마지막 면접일 + app.grant.days(신입 · 경력을 합쳐 가장 늦은 날). 만료일 당일까지 쓴다.
 * 관리자는 이 규칙을 받지 않는다(기한 없음).
 * - {@link #sync()}: 근거({@link GrantSource})를 읽어 사용자에 저장한다. 사용자 목록을 읽을 때와 로그인할 때 부른다.
 * - 상태는 저장하지 않고 읽을 때 오늘 날짜(업무 시간대)로 계산한다. 그래서 만료된 권한을 거두는 예약 작업이 따로 없다.
 */
@Service
@RequiredArgsConstructor
public class GrantService {

    private static final String WEEKDAYS = "월화수목금토일";

    private final UserAccountRepository userRepository;
    private final List<GrantSource> sources;
    private final GrantProperties props;
    private final DepartmentAdmins departmentAdmins;

    /** 관리자 권한을 받은 곳: PERSON(개인) · DEPARTMENT(부서로만) · null(관리자 아님). 2026-12-06 */
    public String adminVia(UserAccount u) {
        if (u.getRole() == UserRole.ADMIN) {
            return "PERSON";
        }
        return departmentAdmins.isAdmin(u) ? "DEPARTMENT" : null;
    }

    /** 실제 역할: 개인이나 부서로 관리자 권한이 있으면 ADMIN. 토큰과 화면이 이것을 쓴다. */
    public UserRole roleOf(UserAccount u) {
        return adminVia(u) != null ? UserRole.ADMIN : u.getRole();
    }

    /**
     * 지금 면접을 맡고 있는 사람의 권한을 다시 맞춘다(구분별 마지막 면접일, 만료일).
     * 근거에 없는 사람(면접에서 모두 빠진 사람)은 앞서 받은 값을 그대로 둔다.
     */
    @Transactional
    public void sync() {
        Map<Long, LocalDate[]> found = new HashMap<Long, LocalDate[]>(); // 사용자 id → [신입 마지막 날, 경력 마지막 날]
        for (GrantSource source : sources) {
            for (GrantSource.LastInterview row : source.lastInterviews()) {
                if (row.getUserId() == null || row.getTrack() == null || row.getLastDate() == null) {
                    continue;
                }
                LocalDate[] dates = found.get(row.getUserId());
                if (dates == null) {
                    dates = new LocalDate[2];
                    found.put(row.getUserId(), dates);
                }
                int at = row.getTrack() == Track.NEW_GRAD ? 0 : 1;
                dates[at] = GrantDto.later(dates[at], row.getLastDate());
            }
        }
        for (List<Long> chunk : Chunks.of(found.keySet())) {
            for (UserAccount u : userRepository.findAllById(chunk)) {
                LocalDate[] dates = found.get(u.getId());
                LocalDate expiresOn = GrantDto.later(dates[0], dates[1]).plusDays(props.getDays());
                if (!same(u.getGrantNewGradLast(), dates[0]) || !same(u.getGrantExperiencedLast(), dates[1])
                        || !same(u.getGrantExpiresOn(), expiresOn)) {
                    u.setGrantNewGradLast(dates[0]);
                    u.setGrantExperiencedLast(dates[1]);
                    u.setGrantExpiresOn(expiresOn);
                }
            }
        }
    }

    /** 저장된 값으로 본 오늘의 권한. 관리자(부서로 받은 관리자 포함)는 null. */
    public GrantDto grantOf(UserAccount u) {
        return roleOf(u) == UserRole.ADMIN ? null : GrantDto.of(u, Times.today(), props.getSoonDays());
    }

    /** 로그인 응답 · GET /me 의 user. */
    public UserView view(UserAccount u) {
        String via = adminVia(u);
        return new UserView(u, via != null ? UserRole.ADMIN : u.getRole(), via, grantOf(u), null);
    }

    /** 사용자 목록의 한 줄. me: 지금 로그인한 본인인가. */
    public UserView view(UserAccount u, Long currentUserId) {
        String via = adminVia(u);
        return new UserView(u, via != null ? UserRole.ADMIN : u.getRole(), via, grantOf(u), Boolean.valueOf(u.getId().equals(currentUserId)));
    }

    /**
     * 로그인 뒤 검사: 권한이 회수됐거나(403 GRANT_EXPIRED) 맡은 면접이 없는(403 GRANT_NONE) 면접위원을 막는다.
     * app.grant.enforce-on-login=false 이면 막지 않는다.
     */
    public void requireUsable(UserAccount u) {
        if (!props.isEnforceOnLogin()) {
            return;
        }
        GrantDto grant = grantOf(u);
        if (grant == null) {
            return;
        }
        if (grant.getState() == GrantState.REVOKED) {
            throw new ApiException(HttpStatus.FORBIDDEN, "GRANT_EXPIRED",
                    "면접위원 권한이 " + dayText(grant.getExpiresOn()) + "에 끝났습니다. 관리자에게 문의해 주세요.");
        }
        if (grant.getState() == GrantState.NONE) {
            throw new ApiException(HttpStatus.FORBIDDEN, "GRANT_NONE", "맡은 면접이 없어 면접위원 권한이 없습니다. 면접 일정에 들어가면 권한이 생깁니다.");
        }
    }

    /** "11.18 (수)" */
    static String dayText(LocalDate date) {
        return String.format("%02d.%02d (%s)", date.getMonthValue(), date.getDayOfMonth(),
                String.valueOf(WEEKDAYS.charAt(date.getDayOfWeek().getValue() - 1)));
    }

    private static boolean same(LocalDate a, LocalDate b) {
        return a == null ? b == null : a.equals(b);
    }
}
