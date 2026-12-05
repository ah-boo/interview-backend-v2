package com.interview.memo;

import lombok.AllArgsConstructor;
import lombok.Getter;

/** 내 메모를 저장했다. 메모를 따로 두는 기능(경력의 새 표)이 이 알림을 듣는다. */
@Getter
@AllArgsConstructor
public class MyMemoSavedEvent {

    private final Long interviewId;

    private final Long userId;
}
