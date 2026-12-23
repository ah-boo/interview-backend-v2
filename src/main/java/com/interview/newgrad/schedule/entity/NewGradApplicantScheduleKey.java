package com.interview.newgrad.schedule.entity;

import java.io.Serializable;

import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** 지원자 일정의 기본 키: (채용 시즌, 면접 종류, 접수번호). */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode
public class NewGradApplicantScheduleKey implements Serializable {

    private static final long serialVersionUID = 1L;

    private String recruitmentId;
    private String interviewKindCode;
    private String applicantNumber;
}
