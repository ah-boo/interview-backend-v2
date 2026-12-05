package com.interview.experienced;

import java.io.Serializable;

import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** 경력 면접 일정 × 면접위원의 기본 키: (면접ID, 면접위원 사번). */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode
public class ExpInterviewScheduleInterviewerKey implements Serializable {

    private static final long serialVersionUID = 1L;

    private String scheduleNumber;
    private String employeeNumber;
}
