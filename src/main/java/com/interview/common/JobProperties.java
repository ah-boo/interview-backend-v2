package com.interview.common;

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
     * 사전 리포트 · 질문을 동시에 만드는 수(서버마다. 2026-12-25). 나머지는 줄에서 기다리고, 기다린 시간은 Agent 제한 시간에 들지 않는다.
     * 사내 LLM 은 한 번에 하나만 불러야 해서 여러 개를 함께 보내면 모두 제한 시간에 걸린다. LLM 키를 나눠 쓰면 키의 수까지 늘린다.
     */
    private int generationParallel = 1;
    /** 요청 줄(ITV_GEN_REQ)이 돌리는 중인 채 이만큼(분) 그대로면 서버가 멈춘 것으로 보고 끝낸다(2026-12-29). 결과 줄의 멈춤 기준과 같게 둔다. */
    private int requestStaleMinutes = 30;

    /** 이 서버의 이름. 비우면 호스트 이름. 여러 대를 띄울 때 서로의 작업을 건드리지 않게 한다. */
    private String instanceId;
}
