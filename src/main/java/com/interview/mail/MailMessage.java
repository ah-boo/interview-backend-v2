package com.interview.mail;

import lombok.AllArgsConstructor;
import lombok.Getter;

/** 보낼 메일 한 통. 받는 사람은 사번과 사내 메일 아이디로 가리킨다(주소를 만드는 일은 MailSender 구현의 몫이다). */
@Getter
@AllArgsConstructor
public class MailMessage {

    /** 받는 사람의 사번. */
    private final String employeeNo;

    /** 받는 사람의 사내 메일 아이디(녹스 아이디). 메일 주소가 아니다. */
    private final String recipientId;

    private final String recipientName;

    private final String subject;

    /** 본문(줄바꿈이 있는 보통 글). */
    private final String body;
}
