package com.interview.persona.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/**
 * 서버가 뜰 때 페르소나 표가 비어 있으면 기본 다섯 가지를 넣는다(모든 프로파일).
 * DB 에 유니크를 두지 않으므로(2026-12-17) 빈 DB 에 서버 여러 대가 동시에 처음 뜨면 두 번 들어갈 수 있다. 처음에는 한 대만 먼저 띄운다(`docs/setup.md`).
 */
@Component
@Order(5)
@RequiredArgsConstructor
public class PersonaInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(PersonaInitializer.class);

    private final PersonaService personaService;

    @Override
    public void run(ApplicationArguments args) {
        if (personaService.insertDefaultsIfEmpty()) {
            log.info("기본 면접 페르소나 다섯 가지를 넣었습니다.");
        }
    }
}
