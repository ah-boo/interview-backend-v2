package com.interview.code;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/**
 * 서버가 뜰 때 처음 코드 그룹(새 DB 구상의 시드) 가운데 없는 것을 넣고, 있는 그룹에는 시드에 새로 생긴 코드만 더하고, 아무도 고치지 않은 코드의 빈 배지 색을 채운다(모든 프로파일). 페르소나 견본(PersonaInitializer)과 에이전트(AgentConfigInitializer)보다 먼저 돈다.
 * 서버 여러 대가 동시에 뜨면 둘 다 넣으려 할 수 있다. 그때는 기본 키에 걸린 쪽이 넣지 않고 넘어간다.
 */
@Component
@Order(4)
@RequiredArgsConstructor
public class CodeInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(CodeInitializer.class);

    private final CodeService codeService;

    @Override
    public void run(ApplicationArguments args) {
        try {
            if (codeService.insertDefaultsIfMissing()) {
                log.info("처음 코드 그룹 · 새 코드를 넣거나 빈 배지 색을 채웠습니다.");
            }
        } catch (DataIntegrityViolationException e) {
            log.info("처음 코드 그룹은 다른 서버가 이미 넣었습니다.");
        }
    }
}
