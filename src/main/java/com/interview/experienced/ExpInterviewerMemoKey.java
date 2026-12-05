package com.interview.experienced;

import java.io.Serializable;

import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** 경력 면접위원 메모의 기본 키: (면접ID, 사번). */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode
public class ExpInterviewerMemoKey implements Serializable {

    private static final long serialVersionUID = 1L;

    private String scheduleNumber;
    private String employeeNumber;
}
