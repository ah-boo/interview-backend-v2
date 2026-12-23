package com.interview.experienced.schedule.dto;

import lombok.Getter;
import lombok.Setter;

/** 조회 줄: 면접 일정의 면접위원 한 명(면접 키 · 사용자 ID = 녹스아이디 · 참석 여부). 이름 · 부서는 사내 사람 정보에서 찾는다. */
@Getter
@Setter
public class ExpInterviewerRow {

    private String interviewId;
    private String userId;
    /** 참석 여부(ATND_YN). "Y" 또는 null. */
    private String attended;
}
