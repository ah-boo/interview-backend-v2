package com.interview.question;

import lombok.Getter;

/** API 명세 2.6 의 Question. */
@Getter
public class QuestionDto {

    private final Long id;
    private final Long interviewId;
    private final QuestionSource source;
    private final String category;
    private final String text;
    private final String intent;
    private final int orderNo;
    private final boolean asked;
    private final Integer askedAtSeq;
    private final boolean hidden;
    private final Long parentQuestionId;
    /** 대체 질문인가(AI 가 만들지 못해 질문 유형의 대체 질문을 넣은 것). */
    private final boolean fallback;
    /** 예상 꼬리 질문인가(질문을 만들 때 미리 붙여 둔 꼬리 질문). */
    private final boolean expected;

    private QuestionDto(Question q) {
        this.id = q.getId();
        this.interviewId = q.getInterviewId();
        this.source = q.getSource();
        this.category = q.getCategory();
        this.text = q.getText();
        this.intent = q.getIntent();
        this.orderNo = q.getOrderNo();
        this.asked = q.isAsked();
        this.askedAtSeq = q.getAskedAtSeq();
        this.hidden = q.isHidden();
        this.parentQuestionId = q.getParentQuestionId();
        this.fallback = q.isFallback();
        this.expected = QuestionService.isPredictedFollowUp(q);
    }

    public static QuestionDto from(Question q) {
        return new QuestionDto(q);
    }
}
