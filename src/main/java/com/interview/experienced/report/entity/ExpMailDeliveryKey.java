package com.interview.experienced.report.entity;

import java.io.Serializable;

import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** 경력 메일 발송의 기본 키: (면접 키, 사번). */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode
public class ExpMailDeliveryKey implements Serializable {

    private static final long serialVersionUID = 1L;

    private String interviewId;
    private String userId;
}
