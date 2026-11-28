package com.interview.mail;

/** 메일 한 통의 상태. PENDING(보낼 차례를 기다림) → SENDING → SUCCEEDED | RETRY(다시 보낼 때를 기다림) → … → FAILED. */
public enum MailStatus {
    PENDING, SENDING, RETRY, SUCCEEDED, FAILED
}
