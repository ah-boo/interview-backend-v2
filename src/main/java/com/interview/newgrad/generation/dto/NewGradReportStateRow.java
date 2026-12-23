package com.interview.newgrad.generation.dto;

import java.time.LocalDateTime;

import lombok.Getter;
import lombok.Setter;

/**
 * 조회 줄: 신입 사전 리포트 한 줄의 상태만(내용은 읽지 않는다). 지원자 탭의 "사전 리포트 생성 상태" 요약이 전체 지원자를 셀 때 쓴다(2026-12-16).
 */
@Getter
@Setter
public class NewGradReportStateRow {

    private String applicantNumber;
    /** 면접 종류별 리포트의 줄일 때만: 그 면접 종류의 에이전트 ID(2026-12-18). 사전 리포트(공통 부분)의 줄이면 null. */
    private String agentId;
    private String preInterviewReportId;
    private String generationStatus;
    /** 지금 쓰는 줄인가(Y · N). */
    private String isCurrent;
    private LocalDateTime createdAt;
}
