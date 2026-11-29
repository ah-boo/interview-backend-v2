package com.interview.job;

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

    /**
     * 종류별 제한 시간(app.agent.* 의 큰 쪽)에 더하는 여유(분). 시작(RUNNING) · 접수(PENDING)한 지 "제한 시간 + 여유"를 넘긴 작업은
     * 맡은 서버가 멈춘 것으로 보고 FAILED 로 정리한다(AiJobRecovery.sweepStale). 살아 있는 서버의 작업을 건드리지 않게 넉넉히 둔다.
     */
    private int staleMarginMinutes = 30;

    /**
     * 서버가 다시 뜰 때 PENDING/RUNNING 으로 남은 자기 작업을 어떻게 할지.
     * fail = FAILED(SERVER_RESTARTED)로 바꾼다(기본). restart = 다시 실행한다.
     */
    private String recovery = "fail";

    /** 이 서버의 이름. 비우면 호스트 이름. 여러 대를 띄울 때 서로의 작업을 건드리지 않게 한다. */
    private String instanceId;
}
