package com.interview.newgrad.generation.entity;

import java.io.Serializable;

import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** 신입 물었음 표시의 기본 키: (질문, 면접위원 사번). */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode
public class NewGradQuestionAskedMarkKey implements Serializable {

    private static final long serialVersionUID = 1L;

    private String questionId;
    private String userId;
}
