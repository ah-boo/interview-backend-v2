package com.interview.questionbank;

/**
 * 질문 은행의 분야(2026-12-15. 코드 표 없이 이 enum 이 원본이다. API 명세 9.5).
 * 표 question_bank.job_field 에는 enum 이름이 저장된다. 순서가 고르는 목록의 순서다.
 */
public enum QuestionBankField {
    SW("SW"), AI("AI"), HW("HW");

    private final String label;

    QuestionBankField(String label) {
        this.label = label;
    }

    public String getCode() {
        return name();
    }

    public String getLabel() {
        return label;
    }
}
