package com.interview.experienced.sync.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.agentconfig.entity.AuditedRow;

import lombok.RequiredArgsConstructor;

/**
 * local 에서 관리자 > 경력 화면이 바로 보이도록, 띄울 때 한 번 가져온 상태로 만든다
 * (app.experienced.seed.enabled=true 이고 가져온 적이 없을 때만). 가져오는 곳이 견본(fake)이라 지어낸 사람들이 들어간다.
 * 사용자 시드(seed.LocalSeedRunner, 순서 10)와 멈춘 추출 정리(ExpExtractRecovery, 순서 105), 신입 견본(110) 뒤에 돈다.
 * 정리보다 먼저 돌면 방금 접수한 질문 만들기가 "서버가 다시 시작되어 중단된 작업"으로 실패 처리된다.
 */
@Component
@Profile("local")
@ConditionalOnProperty(prefix = "app.experienced.seed", name = "enabled", havingValue = "true")
@Order(120)
@RequiredArgsConstructor
public class ExperiencedSeed implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(ExperiencedSeed.class);

    private final ExperiencedSyncService syncService;

    @Override
    public void run(ApplicationArguments args) {
        if (syncService.everSynced()) {
            return;
        }
        // 견본은 오늘 · 지난 면접에도 볼 질문이 있게, 잠긴 것까지 만든다
        ObjectNode view = syncService.sync(AuditedRow.SYSTEM, "견본", true);
        log.info("경력 견본을 가져왔습니다. 지원자 {}명.", Integer.valueOf(view.path("applicantCount").asInt()));
    }
}
