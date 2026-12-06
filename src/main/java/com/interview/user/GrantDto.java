package com.interview.user;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonValue;

import lombok.Getter;

/**
 * 면접위원의 권한(응답의 grant). 관리자에게는 만들지 않는다(null).
 * 맡은 면접이 한 번도 없었으면 { state: "NONE", sources: [] } 만 나간다.
 * sources 는 권한을 받은 곳(코드 그룹 GRANT_SOURCE): 신입 일정 NEW_GRAD_SCHEDULE, 경력 일정 EXPERIENCED_SCHEDULE.
 */
@Getter
public class GrantDto {

    private final LocalDate newGradLast;
    private final LocalDate experiencedLast;
    private final LocalDate lastDate;
    private final LocalDate expiresOn;
    private final List<String> sources = new ArrayList<String>();
    /** 오늘부터 만료일까지 남은 날. 만료일 당일이 0, 지났으면 음수. NONE 이면 null. */
    private final Integer daysLeft;
    private final GrantState state;

    private GrantDto(LocalDate newGradLast, LocalDate experiencedLast, LocalDate expiresOn, Integer daysLeft, GrantState state) {
        this.newGradLast = newGradLast;
        this.experiencedLast = experiencedLast;
        this.lastDate = later(newGradLast, experiencedLast);
        this.expiresOn = expiresOn;
        this.daysLeft = daysLeft;
        this.state = state;
        if (newGradLast != null) {
            sources.add(PermissionAssignment.NEW_GRAD_SCHEDULE);
        }
        if (experiencedLast != null) {
            sources.add(PermissionAssignment.EXPERIENCED_SCHEDULE);
        }
    }

    /**
     * 저장된 권한과 "오늘"로 상태를 계산한다.
     * 남은 날이 0 보다 작으면 REVOKED, soonDays 이하이면 SOON, 그 밖은 ACTIVE.
     */
    public static GrantDto of(UserAccount u, LocalDate today, int soonDays) {
        if (u.getRole() != UserRole.INTERVIEWER) {
            return null;
        }
        if (u.getGrantExpiresOn() == null) {
            return new GrantDto(null, null, null, null, GrantState.NONE);
        }
        int left = (int) ChronoUnit.DAYS.between(today, u.getGrantExpiresOn());
        GrantState state = left < 0 ? GrantState.REVOKED : left <= soonDays ? GrantState.SOON : GrantState.ACTIVE;
        return new GrantDto(u.getGrantNewGradLast(), u.getGrantExperiencedLast(), u.getGrantExpiresOn(), Integer.valueOf(left),
                state);
    }

    static LocalDate later(LocalDate a, LocalDate b) {
        if (a == null) {
            return b;
        }
        return b == null || a.isAfter(b) ? a : b;
    }

    /** 응답 모양. 날짜는 YYYY-MM-DD. */
    @JsonValue
    public Map<String, Object> toJson() {
        Map<String, Object> json = new LinkedHashMap<String, Object>();
        if (state != GrantState.NONE) {
            json.put("newGradLast", text(newGradLast));
            json.put("experiencedLast", text(experiencedLast));
            json.put("lastDate", text(lastDate));
            json.put("expiresOn", text(expiresOn));
        }
        json.put("sources", sources);
        if (state != GrantState.NONE) {
            json.put("daysLeft", daysLeft);
        }
        json.put("state", state.name());
        return json;
    }

    private static String text(LocalDate date) {
        return date == null ? null : date.toString();
    }
}
