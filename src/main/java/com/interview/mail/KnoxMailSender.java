package com.interview.mail;

import org.springframework.stereotype.Component;

/**
 * app.mail.mode=knox: 사내 메일(녹스 메일)로 보낸다. <b>자리만 있다. 사내에서 send() 를 채운다.</b>
 *
 * <p>채울 것(docs/mail.md 에 같은 내용):
 * <ul>
 * <li>받는 사람 주소: message.getRecipientId()(녹스 아이디)로 만든다. 도메인 등 사내 값은 코드에 적지 말고 설정(환경 변수)으로 받는다.</li>
 * <li>보내는 방법: 사내 메일 연동 규격을 따른다. 접속 주소 · 인증 값도 설정으로 받는다.</li>
 * <li>시간 제한: 보내는 호출에 접속 · 응답 제한을 꼭 건다. 주기 작업 스레드(하나)에서 직접 보내므로, 제한이 없으면 메일 서버가 답하지 않을 때 다른 주기 작업이 모두 멈춘다.</li>
 * <li>실패: MailSendException 을 던진다. 메시지는 관리자 화면에 보이므로 사람이 읽을 수 있게 쓴다.</li>
 * </ul>
 * 이 클래스 밖(발송 기록, 다시 시도, 화면의 상태)은 고칠 것이 없다.
 */
@Component
public class KnoxMailSender implements MailSender {

    @Override
    public String mode() {
        return "knox";
    }

    @Override
    public void send(MailMessage message) {
        throw new MailSendException("사내 메일 연동이 아직 연결되지 않았습니다(KnoxMailSender).");
    }
}
