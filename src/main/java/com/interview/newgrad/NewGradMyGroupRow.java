package com.interview.newgrad;

import java.time.LocalDateTime;

import lombok.Getter;
import lombok.Setter;

/** 조회 줄: 면접위원의 내 신입 조 목록이 읽는 줄(조 · 조의 지원자 · 조의 면접위원이 함께 쓴다. 쓰지 않는 칸은 null 이다). */
@Getter
@Setter
public class NewGradMyGroupRow {

    private String recruitmentId;
    private String interviewKindCode;
    private String groupCode;
    // 조
    private LocalDateTime interviewAt;
    // 조의 지원자(지원자 표에 없는 접수번호면 foundApplicantNumber 가 null 이고 파일에 적혔던 이름만 있다)
    private String applicantNumber;
    private Integer interviewOrder;
    private String fileApplicantName;
    private String foundApplicantNumber;
    private String applicantName;
    private String applyDivision;
    private String jobCategory;
    private String majorField;
    // 조의 면접위원
    private String employeeNumber;
}
