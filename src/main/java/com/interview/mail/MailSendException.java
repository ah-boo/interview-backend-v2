package com.interview.mail;

/** 메일을 보내지 못했다. 메시지는 관리자 화면(경력 > 면접 평가)에 그대로 보인다. */
public class MailSendException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public MailSendException(String message) {
        super(message);
    }

    public MailSendException(String message, Throwable cause) {
        super(message, cause);
    }
}
