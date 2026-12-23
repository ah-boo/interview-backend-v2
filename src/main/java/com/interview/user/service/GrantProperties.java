package com.interview.user.service;

import org.springframework.boot.context.properties.ConfigurationProperties;

import lombok.Getter;
import lombok.Setter;

/** app.grant.* 설정: 면접위원 권한 기간. */
@ConfigurationProperties(prefix = "app.grant")
@Getter
@Setter
public class GrantProperties {

    /** 만료일 = 마지막 면접일 + days. 만료일 당일까지 쓸 수 있다(권한 줄의 끝은 만료일 다음 날 0시). */
    private int days = 3;

    /** 만료일까지 남은 날이 이 수 이하이면 "곧 만료"(SOON). */
    private int soonDays = 3;

    /** 로그인(과 토큰 갱신) 때 쓸 수 있는 면접위원 권한 줄이 없는 면접위원을 막는다(403 GRANT_NONE). */
    private boolean enforceOnLogin = true;
}
