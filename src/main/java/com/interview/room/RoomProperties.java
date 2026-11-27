package com.interview.room;

import org.springframework.boot.context.properties.ConfigurationProperties;

import lombok.Getter;
import lombok.Setter;

/** app.room.* 설정. */
@ConfigurationProperties(prefix = "app.room")
@Getter
@Setter
public class RoomProperties {

    /** 면접일(면접의 일정 날짜)에만 면접을 시작할 수 있게 한다. 끄면 날짜를 보지 않는다. */
    private boolean startOnlyOnInterviewDay = true;
}
