package com.interview.room;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 면접 방이 바뀌었다: 만들었다 · 시작했다 · 끝냈다 · 다시 받아 적은 전사로 바뀌었다.
 * 그 면접의 기록을 따로 두는 기능(경력의 새 표)이 이 알림을 듣는다. 듣는 쪽의 오류는 면접 방의 일을 바꾸지 않는다.
 */
@Getter
@AllArgsConstructor
public class RoomChangedEvent {

    private final Long interviewId;
}
