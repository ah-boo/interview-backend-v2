package com.interview.questionbank;

import javax.validation.constraints.Size;

import com.interview.agentconfig.InterviewType;

import lombok.Getter;
import lombok.Setter;

/**
 * 질문 은행 응답 겸 등록 요청({ jobCode, interviewType, category, text, sampleAnswer?, agentId? }).
 * text 가 비었는지는 service 가 검사한다(agentId 를 보냈을 때와 아닐 때의 오류 코드가 다르다).
 */
@Getter
@Setter
public class QuestionBankDto {

    private Long id;

    @Size(max = 30)
    private String jobCode;

    private InterviewType interviewType;

    /** 이 질문을 쓰는 에이전트(면접 종류)의 id. 없으면 null. */
    private String agentId;

    @Size(max = 100)
    private String category;

    @Size(max = 1000)
    private String text;

    private String sampleAnswer;

    /** 분야 이름(응답에만. 코드 그룹 QUESTION_BANK_FIELD 에서 jobCode 의 이름, 없으면 jobCode). 2026-12-06 */
    private String jobName;

    public static QuestionBankDto from(QuestionBankItem item) {
        QuestionBankDto dto = new QuestionBankDto();
        dto.id = item.getId();
        dto.jobCode = item.getJobCode();
        dto.interviewType = item.getInterviewType();
        dto.agentId = item.getAgentId();
        dto.category = item.getCategory();
        dto.text = item.getText();
        dto.sampleAnswer = item.getSampleAnswer();
        return dto;
    }
}
