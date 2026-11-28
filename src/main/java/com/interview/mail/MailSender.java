package com.interview.mail;

/**
 * 메일 한 통을 실제로 보내는 곳. 구현은 @Component 로 등록하고, app.mail.mode 가 mode() 와 같은 구현이 쓰인다.
 * 사내 메일을 붙일 때는 이 인터페이스의 구현(KnoxMailSender)만 채우면 된다(docs/mail.md).
 */
public interface MailSender {

    /** app.mail.mode 의 값. */
    String mode();

    /**
     * 메일을 보낸다. 보내지 못하면 MailSendException 을 던진다(그 밖의 예외도 실패로 본다).
     * 실패하면 app.mail.retry-delay-seconds 뒤에 다시 불린다(app.mail.max-attempts 번까지).
     * 같은 메일이 두 번 불릴 수 있다(보낸 직후 서버가 멈춘 경우). 요청 스레드가 아닌 곳에서 불린다.
     */
    void send(MailMessage message);
}
