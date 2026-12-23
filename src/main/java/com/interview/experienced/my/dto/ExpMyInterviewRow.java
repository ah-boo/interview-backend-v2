package com.interview.experienced.my.dto;

import java.time.LocalDateTime;

import com.interview.experienced.schedule.dto.ExpScheduleRow;

import lombok.Getter;
import lombok.Setter;

/**
 * 조회 줄: 면접위원의 내 경력 면접 한 건(일정 한 건 + AI 리포트 작업). ExperiencedMyQueryMapper 가 돌려준다.
 * 리포트 줄이 없으면 리포트 칸은 모두 null 이다(있는지는 reportInterviewId 로 본다).
 */
@Getter
@Setter
public class ExpMyInterviewRow extends ExpScheduleRow {

    private String reportInterviewId;
    private String reportStatus;
    private Integer reportAttemptCount;
    private LocalDateTime reportGeneratedAt;
    private String reportFailureReason;
    private String reportSkipReason;
    private LocalDateTime reportNextAttemptAt;
}
