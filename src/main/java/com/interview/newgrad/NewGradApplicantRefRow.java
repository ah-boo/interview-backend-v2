package com.interview.newgrad;

import lombok.Getter;
import lombok.Setter;

/** 조회 줄: 신입 지원자를 가리키는 최소한의 칸(접수번호 · 이름 · 지원부문 · 지원직군 · 전공계열). 면접 일정 화면이 쓴다. */
@Getter
@Setter
public class NewGradApplicantRefRow {

    private String applicantNumber;
    private String name;
    private String applyDivision;
    private String jobCategory;
    private String majorField;
}
