package com.interview.common;

import com.interview.common.JobConfig;

import org.springframework.boot.context.properties.ConfigurationProperties;

import lombok.Getter;
import lombok.Setter;

/** app.jobs.* 설정. */
@ConfigurationProperties(prefix = "app.jobs")
@Getter
@Setter
public class JobProperties {

    /**
     * 동시에 돌리는 AI 작업 수는 maxPoolSize 다(시즌에 동시 20개 이상의 면접이 끝날 수 있다).
     * 스레드풀은 대기열이 가득 차야 core 를 넘겨 늘리므로, JobConfig 가 core 를 max 와 같게 두고(둘 중 큰 값) 쉬는 스레드를 줄인다.
     * corePoolSize 는 이름만 남아 있다(maxPoolSize 보다 크게 줄 때만 뜻이 있다). 그보다 많이 접수된 작업은 queueCapacity 까지 기다린다.
     */
    private int corePoolSize = 8;
    private int maxPoolSize = 24;
    private int queueCapacity = 2000;

    /** 이 서버의 이름. 비우면 호스트 이름. 여러 대를 띄울 때 서로의 작업을 건드리지 않게 한다. */
    private String instanceId;
}
