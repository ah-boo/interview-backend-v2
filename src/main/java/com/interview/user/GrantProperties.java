package com.interview.user;

import org.springframework.boot.context.properties.ConfigurationProperties;

import lombok.Getter;
import lombok.Setter;

/** app.grant.* 설정: 면접위원 권한 기간. */
@ConfigurationProperties(prefix = "app.grant")
@Getter
@Setter
public class GrantProperties {

    /** 만료일 = 마지막 면접일 + days. 만료일 당일까지 쓸 수 있다. */
    private int days = 3;

    /** 만료일까지 남은 날이 이 수 이하이면 "곧 만료"(SOON). */
    private int soonDays = 3;

    /** 로그인(과 토큰 갱신) 때 권한이 없는 면접위원을 막는다(403 GRANT_EXPIRED · GRANT_NONE). */
    private boolean enforceOnLogin = true;

    /** 기존 면접(interview 패키지)의 배정을 권한의 근거로 읽는다({@link InterviewGrantSource}). */
    private boolean interviewSource = true;
}
