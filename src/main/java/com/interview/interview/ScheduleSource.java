package com.interview.interview;

/**
 * 면접의 일정을 정하는 곳이 따로 있는 기능이 구현한다(신입의 면접 일정 파일, 경력의 가져온 일정).
 *
 * <p>왜 있나: 그런 면접은 화면이 날짜를 올린 줄에서 읽는다. 면접의 일정만 바꾸면(`PATCH /interviews/{id}`) 화면의 날짜는 그대로라
 * 화면에는 다른 날인데 방은 시작되는 일이 생긴다(2026-11-30에 세 서비스를 함께 띄워 찾음).
 * 그래서 이런 면접은 일정을 여기서 바꾸지 못하게 막는다(app.interview.reschedule-from-file=false. 열 수 있다).
 */
public interface ScheduleSource {

    /** 이 면접의 일정이 이 기능의 자료(올린 줄)에서 오는가. */
    boolean owns(Long interviewId);
}
