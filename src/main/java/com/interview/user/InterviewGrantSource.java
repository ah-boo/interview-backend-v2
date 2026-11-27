package com.interview.user;

import java.util.ArrayList;
import java.util.List;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import com.interview.interview.AssigneeLastSchedule;
import com.interview.interview.InterviewService;

import lombok.RequiredArgsConstructor;

/**
 * 기존 면접에서 읽는 권한의 근거: 면접(IV_INTERVIEW)의 일정 시각과 배정된 면접위원. 구분은 면접의 track 이다.
 * 취소된 면접과 일정이 없는 면접은 세지 않는다. 면접 데이터는 interview 패키지의 service 를 거쳐 읽는다.
 */
@Component
@ConditionalOnProperty(prefix = "app.grant", name = "interview-source", havingValue = "true", matchIfMissing = true)
@RequiredArgsConstructor
public class InterviewGrantSource implements GrantSource {

    private final InterviewService interviewService;

    @Override
    public List<LastInterview> lastInterviews() {
        List<LastInterview> result = new ArrayList<LastInterview>();
        for (AssigneeLastSchedule row : interviewService.lastScheduleByAssignee()) {
            if (row.getLastScheduledAt() != null) {
                result.add(new LastInterview(row.getUserId(), row.getTrack(), row.getLastScheduledAt().toLocalDate()));
            }
        }
        return result;
    }
}
