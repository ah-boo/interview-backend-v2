package com.interview.newgrad.applicant.dto;

import lombok.Getter;
import lombok.Setter;

/** 조회 줄: 신입 지원자를 가리키는 최소한의 칸(접수번호 · 이름 · 지원부문 · 지원직군 · 유형 · 전공계열. 유형은 채용차수로 정한 값. 2026-12-21). 면접 일정과 지원자 목록의 건수가 쓴다. */
@Getter
@Setter
public class NewGradApplicantRefRow {

    private String applicantNumber;
    private String name;
    private String applyDivision;
    private String jobCategory;
    private String applicantType;
    private String majorField;
}
