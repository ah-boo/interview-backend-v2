package com.interview.agentconfig.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/**
 * 서버가 뜰 때 에이전트 표가 비어 있으면 에이전트 열(에이전트를 두는 유형 다섯 가지마다 면접 종류 둘)과 그 설정을 넣는다(모든 프로파일).
 * 질문 유형은 넣지 않는다(빈 채로 시작한다).
 * DB 에 유니크를 두지 않으므로(2026-12-17) 빈 DB 에 서버 여러 대가 동시에 처음 뜨면 두 번 들어갈 수 있다. 처음에는 한 대만 먼저 띄운다(`docs/setup.md`).
 */
@Component
@Order(6)
@RequiredArgsConstructor
public class AgentConfigInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AgentConfigInitializer.class);

    private final AgentConfigService agentConfigService;

    @Override
    public void run(ApplicationArguments args) {
        if (agentConfigService.insertDefaultsIfEmpty()) {
            log.info("에이전트 열네 개(유형 일곱 가지 × 면접 종류 둘)와 그 설정을 넣었습니다.");
        }
    }
}
