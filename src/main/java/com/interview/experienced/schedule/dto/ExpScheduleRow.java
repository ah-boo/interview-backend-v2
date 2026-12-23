package com.interview.experienced.schedule.dto;

import java.time.LocalDateTime;

import lombok.Getter;
import lombok.Setter;

/**
 * 조회 줄: 경력 면접 일정 한 건(면접 일정 + 지원자 + 방). ExperiencedScheduleQueryMapper · ExperiencedMyQueryMapper 가 돌려준다.
 * 지원자 · 방 줄이 없으면 그쪽 칸은 모두 null 이다(있는지는 foundApplicantNumber · sessionStatus 로 본다).
 */
@Getter
@Setter
public class ExpScheduleRow {

    private String interviewId;
    private String scheduleNumber;
    private String applicantNumber;
    private String interviewKindCode;
    /** 일정을 맞출 때 저장한 면접 종류(에이전트). 맞추지 못한 일정은 null. */
    private String agentId;
    private String matchStatus;
    private LocalDateTime startAt;
    private LocalDateTime endAt;
    private String placeName;

    private String foundApplicantNumber;
    private String applicantName;
    private String applicantType;
    private String applyDepartmentCode;
    private String applyDepartmentName;

    private String sessionStatus;
    private LocalDateTime sessionEndedAt;
}
