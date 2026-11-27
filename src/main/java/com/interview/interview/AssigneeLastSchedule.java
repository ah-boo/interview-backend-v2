package com.interview.interview;

import java.time.LocalDateTime;

import com.interview.recruitment.Track;

import lombok.Getter;

/** 면접위원 한 사람이 한 구분(신입 · 경력)에서 맡은 면접 가운데 가장 늦은 일정. 면접위원 권한 기간 계산에 쓴다. */
@Getter
public class AssigneeLastSchedule {

    private final Long userId;
    private final Track track;
    private final LocalDateTime lastScheduledAt;

    public AssigneeLastSchedule(Long userId, Track track, LocalDateTime lastScheduledAt) {
        this.userId = userId;
        this.track = track;
        this.lastScheduledAt = lastScheduledAt;
    }
}
