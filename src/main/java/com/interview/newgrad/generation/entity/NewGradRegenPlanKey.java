package com.interview.newgrad.generation.entity;

import java.io.Serializable;

import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** 다시 만들기 예약의 기본 키: (채용 시즌, 면접 종류). */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode
public class NewGradRegenPlanKey implements Serializable {

    private static final long serialVersionUID = 1L;

    private String recruitmentId;
    private String interviewKindCode;
}
