package com.interview.experienced.applicant.dto;

import lombok.Getter;
import lombok.Setter;

/** 조회 줄: 지원자를 가리키는 최소한의 칸(번호 · 이름 · 유형 · 지원 부서). */
@Getter
@Setter
public class ExpApplicantRefRow {

    private String applicantNumber;
    private String name;
    private String applicantType;
    private String applyDepartmentCode;
    private String applyDepartmentName;
}
