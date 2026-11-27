package com.interview.agentconfig;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/**
 * 서버가 뜰 때 유형 표가 비어 있으면 유형 일곱 가지와 유형마다 면접 종류 둘을 넣는다(모든 프로파일).
 * 질문 유형은 넣지 않는다(빈 채로 시작한다).
 * 서버 여러 대가 동시에 뜨면 둘 다 넣으려 할 수 있다. 그때는 유니크 제약에 걸린 쪽이 넣지 않고 넘어간다.
 */
@Component
@Order(6)
@RequiredArgsConstructor
public class AgentConfigInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AgentConfigInitializer.class);

    private final AgentConfigService agentConfigService;

    @Override
    public void run(ApplicationArguments args) {
        try {
            if (agentConfigService.insertDefaultsIfEmpty()) {
                log.info("에이전트 관리의 유형 일곱 가지와 면접 종류 열네 개를 넣었습니다.");
            }
        } catch (DataIntegrityViolationException e) {
            log.info("에이전트 관리의 유형과 면접 종류는 다른 서버가 이미 넣었습니다.");
        }
    }
}
