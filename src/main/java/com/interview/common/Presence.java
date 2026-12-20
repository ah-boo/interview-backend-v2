package com.interview.common;

import java.time.LocalDateTime;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

/**
 * 면접 방 · 조 면접 화면의 "접속 중" 판단(2026-12-18 사용자 요청. API 명세 12.1).
 * 화면이 20초쯤마다 "지금 있다"고 알리면 면접위원 일정 줄의 마지막 참석 일시(LAST_ATND_DT)를 지금으로 바꾼다.
 * 그때부터 app.presence.online-seconds(기본 60초) 안이면 접속 중이다. 신입 · 경력이 같은 규칙 · 같은 응답 모양을 쓴다.
 */
@Component
public class Presence {

    private final int onlineSeconds;

    public Presence(@Value("${app.presence.online-seconds:60}") int onlineSeconds) {
        this.onlineSeconds = Math.max(1, onlineSeconds);
    }

    /** 접속 중으로 보는 시간(초). */
    public int onlineSeconds() {
        return onlineSeconds;
    }

    /** 마지막으로 알린 때가 지금부터 정해 둔 시간 안인가. 알린 적이 없으면(null) 아니다. */
    public boolean online(LocalDateTime lastAttendedAt, LocalDateTime now) {
        return lastAttendedAt != null && !lastAttendedAt.isBefore(now.minusSeconds(onlineSeconds));
    }

    /** 응답의 한 줄: { employeeNo, name, attended, online, me }. 접속 중이면 참석이다(참석한 줄만 마지막 참석 일시를 바꾼다). */
    public void add(ArrayNode list, String employeeNo, String name, boolean attended, LocalDateTime lastAttendedAt, boolean me, LocalDateTime now) {
        ObjectNode o = list.addObject();
        o.put("employeeNo", employeeNo);
        o.put("name", name);
        o.put("attended", attended);
        o.put("online", attended && online(lastAttendedAt, now));
        o.put("me", me);
    }
}
