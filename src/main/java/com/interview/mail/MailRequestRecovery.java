package com.interview.mail;

/**
 * 접수가 빠진 메일을 찾아 다시 접수하는 곳. 무엇을 누구에게 보낼지 아는 기능이 구현한다(지금은 experienced.ExperiencedMailService).
 * MailPoller 가 주기적으로 부른다: 접수가 한 번 실패하면(예외, 그 사이 서버가 멈춤) 다시 시도하는 곳이 없던 것을 메운다(2026-11-29 검토).
 * 메일이 꺼져 있으면(app.mail.mode=off) 부르지 않는다. 서버 두 대가 같이 불러도 MailService.request 가 이미 접수한 사번을 건너뛴다.
 */
public interface MailRequestRecovery {

    /**
     * 접수가 빠진 메일을 접수한다.
     *
     * @return 새로 접수한 수
     */
    int requestMissing();
}
