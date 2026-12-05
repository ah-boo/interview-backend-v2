package com.interview.job;

import lombok.AllArgsConstructor;
import lombok.Getter;

/** AI 작업의 상태가 바뀌었다(접수 · 시작 · 성공 · 실패). 작업의 상태를 자기 표에 옮겨 적는 기능(경력의 AI 리포트)이 이 알림을 듣는다. */
@Getter
@AllArgsConstructor
public class AiJobChangedEvent {

    private final Long interviewId;

    private final JobType type;
}
