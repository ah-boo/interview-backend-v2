package com.interview.questionbank;

import javax.validation.constraints.Size;

import lombok.Getter;
import lombok.Setter;

/**
 * 질문 은행 응답 겸 등록 요청({ agentId, jobCode, category?, text }). API 명세 9.5.
 * 빈 값 · 분야 · 분류 길이는 service 가 명세의 순서대로 검사한다.
 */
@Getter
@Setter
public class QuestionBankDto {

    /** 질문 은행 ID(`QBK…`). 응답에만. */
    private String id;

    /** 이 질문을 쓰는 에이전트(면접 종류)의 id. */
    private String agentId;

    /** 분야 코드(코드 그룹 QUESTION_BANK_FIELD). */
    @Size(max = 30)
    private String jobCode;

    /** 분류(자유 글, 50자까지. 길이는 service 가 BANK_CATEGORY 로 답한다). */
    private String category;

    @Size(max = 1000)
    private String text;

    /** 분야 이름(응답에만. QUESTION_BANK_FIELD 에서 jobCode 의 이름, 없으면 jobCode). */
    private String jobName;

    public static QuestionBankDto from(QuestionBankEntry entry) {
        QuestionBankDto dto = new QuestionBankDto();
        dto.id = entry.getId();
        dto.agentId = entry.getAgentId();
        dto.jobCode = entry.getJobField();
        dto.category = entry.getCategory();
        dto.text = entry.getQuestionText();
        return dto;
    }
}
