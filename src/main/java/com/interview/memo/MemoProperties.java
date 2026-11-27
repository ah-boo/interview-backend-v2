package com.interview.memo;

import org.springframework.boot.context.properties.ConfigurationProperties;

import lombok.Getter;
import lombok.Setter;

/** app.memo.* 설정. */
@ConfigurationProperties(prefix = "app.memo")
@Getter
@Setter
public class MemoProperties {

    /** 내 메모의 글자 수. 넘는 부분은 잘라서 저장한다. */
    private int maxLength = 4000;
}
