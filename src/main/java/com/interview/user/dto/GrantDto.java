package com.interview.user.dto;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonValue;
import com.interview.user.entity.PermissionAssignment;
import com.interview.user.vo.GrantState;

import lombok.Getter;

/**
 * 면접위원의 권한(응답의 grant). 관리자에게는 만들지 않는다(null).
 * 지금 쓸 수 있는 면접위원 권한 줄이 없으면 { state: "NONE", sources: [] } 만 나간다.
 * sources 는 쓸 수 있는 줄의 받은 곳: 신입 일정 NEW_GRAD_SCHEDULE, 경력 일정 EXPERIENCED_SCHEDULE.
 * 마지막 면접일은 줄의 끝(end_at = 마지막 면접일 + app.grant.days 의 다음 날 0시)에서 거꾸로 센다.
 */
@Getter
public class GrantDto {

    private final LocalDate newGradLast;
    private final LocalDate experiencedLast;
    /** 받은 곳별 만료일(2026-12-06). 그 곳의 줄이 없으면 null. */
    private final LocalDate newGradExpiresOn;
    private final LocalDate experiencedExpiresOn;
    private final LocalDate lastDate;
    private final LocalDate expiresOn;
    private final List<String> sources = new ArrayList<String>();
    /** 오늘부터 만료일까지 남은 날. 만료일 당일이 0. NONE 이면 null. */
    private final Integer daysLeft;
    private final GrantState state;

    private GrantDto(LocalDate newGradLast, LocalDate experiencedLast, LocalDate newGradExpiresOn, LocalDate experiencedExpiresOn,
            Integer daysLeft, GrantState state) {
        this.newGradLast = newGradLast;
        this.experiencedLast = experiencedLast;
        this.newGradExpiresOn = newGradExpiresOn;
        this.experiencedExpiresOn = experiencedExpiresOn;
        this.lastDate = later(newGradLast, experiencedLast);
        this.expiresOn = later(newGradExpiresOn, experiencedExpiresOn);
        this.daysLeft = daysLeft;
        this.state = state;
        if (newGradLast != null) {
            sources.add(PermissionAssignment.NEW_GRAD_SCHEDULE);
        }
        if (experiencedLast != null) {
            sources.add(PermissionAssignment.EXPERIENCED_SCHEDULE);
        }
    }

    /** 쓸 수 있는 면접위원 줄이 없다. */
    public static GrantDto none() {
        return new GrantDto(null, null, null, null, null, GrantState.NONE);
    }

    /**
     * 받은 곳별 마지막 면접일과 만료일(쓸 수 있는 줄에서 센 것. 없는 쪽은 null), "오늘"로 상태를 계산한다.
     * 만료일(두 곳 가운데 늦은 쪽)까지 남은 날이 soonDays 이하이면 SOON, 그 밖은 ACTIVE. 줄이 없으면 NONE.
     */
    public static GrantDto of(LocalDate newGradLast, LocalDate experiencedLast, LocalDate newGradExpiresOn, LocalDate experiencedExpiresOn,
            LocalDate today, int soonDays) {
        LocalDate expiresOn = later(newGradExpiresOn, experiencedExpiresOn);
        if (expiresOn == null) {
            return none();
        }
        int left = (int) ChronoUnit.DAYS.between(today, expiresOn);
        GrantState state = left <= soonDays ? GrantState.SOON : GrantState.ACTIVE;
        return new GrantDto(newGradLast, experiencedLast, newGradExpiresOn, experiencedExpiresOn, Integer.valueOf(left), state);
    }

    public static LocalDate later(LocalDate a, LocalDate b) {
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
            json.put("newGradExpiresOn", text(newGradExpiresOn));
            json.put("experiencedExpiresOn", text(experiencedExpiresOn));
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
