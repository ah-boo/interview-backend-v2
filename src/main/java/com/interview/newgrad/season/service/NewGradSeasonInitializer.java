package com.interview.newgrad.season.service;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.interview.newgrad.common.service.NewGradSeed;

import lombok.RequiredArgsConstructor;

/**
 * 서버가 뜰 때 기본 채용 시즌을 맞춘다({@link NewGradSeasons}): 이름이 `app.new-grad.default-season-name` 인 시즌이 없으면 만든다.
 * 견본 넣기({@link NewGradSeed}, 순서 110)보다 먼저 돈다.
 */
@Component
@Order(7)
@RequiredArgsConstructor
public class NewGradSeasonInitializer implements ApplicationRunner {

    private final NewGradSeasons seasons;
    private final PlatformTransactionManager transactionManager;

    @Override
    public void run(ApplicationArguments args) {
        new TransactionTemplate(transactionManager).execute(status -> seasons.ensureDefault().getId());
    }
}
