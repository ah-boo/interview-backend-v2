package com.interview.experienced;

import java.io.Serializable;

import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** 경력 면접 평가의 기본 키: (면접ID, 사번, 리포트 항목 ID). */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode
public class ExpInterviewEvaluationKey implements Serializable {

    private static final long serialVersionUID = 1L;

    private String scheduleNumber;
    private String employeeNumber;
    private String reportItemId;
}
