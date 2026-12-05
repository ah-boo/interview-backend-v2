package com.interview.room;

import lombok.AllArgsConstructor;
import lombok.Getter;

/** 면접위원이 꼬리 질문 후보를 채택했다. 누가 채택했는지 따로 남기는 기능(경력의 새 표)이 이 알림을 듣는다. */
@Getter
@AllArgsConstructor
public class FollowUpUsedEvent {

    private final Long interviewId;

    private final Long followUpId;

    /** 채택한 사용자(user.UserAccount 의 id). */
    private final Long userId;

    /** 채택한 방법: CLICK(눌러서) · SPOKEN(말로 물어 저절로). API 명세 9.7 */
    private final String method;
}
