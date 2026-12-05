package com.interview.questionbank;

import lombok.Getter;

/** 질문 은행의 질문에 연결하는 에이전트(면접 종류)에서 질문 은행이 읽는 값. */
@Getter
public class BankAgent {

    private final String id;
    /** 면접 종류 코드. */
    private final String code;
    /** 사용 여부와 면접 AI 사용 여부가 모두 켜져 있는가. */
    private final boolean usable;

    public BankAgent(String id, String code, boolean usable) {
        this.id = id;
        this.code = code;
        this.usable = usable;
    }
}
