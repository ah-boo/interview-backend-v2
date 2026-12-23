package com.interview.experienced.generation.dto;

import lombok.Getter;
import lombok.Setter;

/** 조회 줄: 질문 묶음 하나의 준비된 질문(꼬리 질문이 아닌 것) 수. */
@Getter
@Setter
public class ExpSetCountRow {

    private String questionSetId;
    private Long questionCount;
}
