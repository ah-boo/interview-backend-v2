package com.interview.experienced.schedule.dto;

import java.time.LocalDateTime;

import lombok.Getter;
import lombok.Setter;

/** 조회 줄: 경력 면접 일정의 집계 한 줄(날짜별 건수, 면접 종류 · 유형별 건수, 전체 수). 쓰지 않는 칸은 null 이다. */
@Getter
@Setter
public class ExpScheduleCountRow {

    /** 그날 0시(날짜별 건수) */
    private LocalDateTime dayStart;
    private String interviewKindCode;
    private String applicantType;
    /** 그 묶음에서 가장 앞선 일정 번호(면접 종류 · 이름의 순서를 정한다) */
    private String firstScheduleNumber;
    private Long rowCount;
    private Long dayCount;
    /** 지원자 수. 면접 종류 · 유형별 건수에서는 그 묶음에서 지원자 줄이 있는 일정 수(0 이면 지원자 줄이 없는 일정의 묶음) */
    private Long applicantCount;
    private Long keptCount;
}
