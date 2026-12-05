package com.interview.newgrad;

import java.io.Serializable;

import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** 질문 유형 판단 결과의 기본 키: (질문 묶음, 판단한 때의 우선순위). */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode
public class NewGradQuestionTypeJudgmentKey implements Serializable {

    private static final long serialVersionUID = 1L;

    private String questionSetId;
    private Integer priorityOrder;
}
