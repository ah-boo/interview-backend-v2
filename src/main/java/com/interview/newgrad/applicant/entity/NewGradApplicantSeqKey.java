package com.interview.newgrad.applicant.entity;

import java.io.Serializable;

import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** 지원자당 여러 줄인 신입 지원자 표의 기본 키: (채용 시즌, 접수번호, 순서 번호). */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode
public class NewGradApplicantSeqKey implements Serializable {

    private static final long serialVersionUID = 1L;

    private String recruitmentId;
    private String applicantNumber;
    private Integer sequenceNumber;
}
