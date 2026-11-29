package com.interview.interview;

import org.springframework.boot.context.properties.ConfigurationProperties;

import lombok.Getter;
import lombok.Setter;

/** app.interview.* — 면접 한 건을 고치는 규칙. */
@ConfigurationProperties(prefix = "app.interview")
@Getter
@Setter
public class InterviewProperties {

    /**
     * 신입 파일 · 경력 가져오기로 만든 면접의 일정을 `PATCH /interviews/{id}` 로 바꿔도 되는가. 기본은 안 된다(409 INTERVIEW_SCHEDULE_FROM_FILE).
     * 현업의 답(공통 문서 05 의 62번)이 "바꿔도 된다"이면 true 로 바꾼다. 다만 그때는 화면이 날짜를 올린 줄에서 읽는 것도 같이 고쳐야
     * 화면과 면접의 날짜가 어긋나지 않는다(고칠 곳은 62번에 적혀 있다).
     */
    private boolean rescheduleFromFile = false;
}
