package com.interview.experienced.applicant.dto;

import java.time.LocalDateTime;

import lombok.Getter;
import lombok.Setter;

/**
 * 조회 줄: 경력 지원자 목록이 전체 지원자의 상태를 셀 때 읽는 좁은 줄(지원자 · 면접 일정 · 첨부파일이 함께 쓴다. 쓰지 않는 칸은 null 이다).
 * 뽑은 글 · 학력 · 경력처럼 무거운 칸은 읽지 않는다(그것은 화면에 보일 쪽의 지원자만 따로 읽는다).
 */
@Getter
@Setter
public class ExpApplicantStateRow {

    private String applicantNumber;
    // 지원자
    private String name;
    private String applicantType;
    /** 지원부서 이름(목록의 지원부서 고르기. 2026-12-16) */
    private String applyDepartmentName;
    /** 처음 받은 때(지원자 줄의 created_at. 목록의 정렬과 NEW 표시. 2026-12-16) */
    private LocalDateTime firstReceivedAt;
    // 면접 일정
    private String scheduleNumber;
    private String interviewId;
    private String interviewKindCode;
    private LocalDateTime startAt;
    /** 끝 시각(없을 수 있다. HR면접이 기술면접을 기다리는지 가를 때 쓴다. 2026-12-21) */
    private LocalDateTime endAt;
    private String matchStatus;
    private String agentId;
    // 첨부파일
    private Integer sequenceNumber;
    private String extractionStatus;
    private String extractionMethod;
    private String fileKind;
    private String failureReason;
}
