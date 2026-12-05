package com.interview.mail;

import lombok.AllArgsConstructor;
import lombok.Getter;

/** 한 면접의 메일 발송 기록이 바뀌었다(접수 · 보냄 · 실패 · 다시 시도). 발송 상태를 자기 표에 옮겨 적는 기능(경력)이 이 알림을 듣는다. */
@Getter
@AllArgsConstructor
public class MailDeliveryChangedEvent {

    private final Long interviewId;
}
