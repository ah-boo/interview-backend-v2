package com.interview.newgrad.season.service;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.interview.newgrad.common.service.NewGradSeed;
import com.interview.newgrad.season.repository.NewGradRecruitmentRepository;

import lombok.RequiredArgsConstructor;

/**
 * 서버가 처음 뜰 때 기본 채용 시즌을 만든다({@link NewGradSeasons}. 이름은 `app.new-grad.default-season-name`).
 * 지운 시즌까지 한 줄이라도 있으면 만들지 않는다(2026-12-23): 관리자가 지우거나 이름을 바꾼 기본 시즌이 되살아나지 않게 한다.
 * 견본 넣기({@link NewGradSeed}, 순서 110)보다 먼저 돈다.
 */
@Component
@Order(7)
@RequiredArgsConstructor
public class NewGradSeasonInitializer implements ApplicationRunner {

    private final NewGradSeasons seasons;
    private final NewGradRecruitmentRepository repository;
    private final PlatformTransactionManager transactionManager;

    @Override
    public void run(ApplicationArguments args) {
        if (repository.count() == 0) {
            new TransactionTemplate(transactionManager).execute(status -> seasons.ensureDefault().getId());
        }
    }
}
