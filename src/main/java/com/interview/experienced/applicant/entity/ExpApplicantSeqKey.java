package com.interview.experienced.applicant.entity;

import java.io.Serializable;

import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** 지원자당 여러 줄인 경력 지원자 표의 기본 키: (지원자ID, 순번). */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode
public class ExpApplicantSeqKey implements Serializable {

    private static final long serialVersionUID = 1L;

    private String applicantNumber;
    private Integer sequenceNumber;
}
