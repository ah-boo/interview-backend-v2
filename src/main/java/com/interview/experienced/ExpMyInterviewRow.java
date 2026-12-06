package com.interview.experienced;

import java.time.LocalDateTime;

import lombok.Getter;
import lombok.Setter;

/**
 * 조회 줄: 면접위원의 내 경력 면접 한 건(면접 일정 + 지원자 + 방 + AI 리포트 작업). ExperiencedMyQueryMapper 가 돌려준다.
 * 지원자 · 방 · 리포트 줄이 없으면 그쪽 칸은 모두 null 이다(있는지는 foundApplicantNumber · sessionStatus · reportInterviewId 로 본다).
 */
@Getter
@Setter
public class ExpMyInterviewRow {

    private String interviewId;
    private String scheduleNumber;
    private String applicantNumber;
    private String interviewKindCode;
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

    private String reportInterviewId;
    private String reportStatus;
    private Integer reportAttemptCount;
    private LocalDateTime reportGeneratedAt;
    private String reportFailureReason;
    private String reportSkipReason;
    private LocalDateTime reportNextAttemptAt;
}
