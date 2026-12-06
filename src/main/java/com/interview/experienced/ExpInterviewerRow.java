package com.interview.experienced;

import lombok.Getter;
import lombok.Setter;

/** 조회 줄: 면접 일정의 면접위원 한 명(면접 키 · 사번 · 녹스아이디). 이름 · 부서는 사내 사람 정보에서 찾는다. */
@Getter
@Setter
public class ExpInterviewerRow {

    private String interviewId;
    private String employeeNumber;
    private String knoxId;
}
