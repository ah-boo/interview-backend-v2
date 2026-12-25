package com.interview.newgrad.generation.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

import com.interview.common.Times;
import com.interview.common.JobConfig;

import lombok.RequiredArgsConstructor;

/**
 * 신입 사전 리포트 · 질문 만들기를 요청 스레드 밖에서 한 번에 하나씩 돌린다(`app.jobs.generation-parallel`. 2026-12-25). 다시 시도할 때가 된 줄과 멈춘 줄은 주기적으로 본다
 * (`app.new-grad.generation.poll-millis`).
 */
@Component
@RequiredArgsConstructor
public class NewGradGenerationRunner {

    private static final Logger log = LoggerFactory.getLogger(NewGradGenerationRunner.class);

    private final NewGradGeneration generation;

    @Async(JobConfig.GENERATION_EXECUTOR)
    public void runReport(String reportId) {
        generation.executeReport(reportId);
    }

    /** 면접 종류별 리포트(요약 + 확인할 점. 2026-12-14). */
    @Async(JobConfig.GENERATION_EXECUTOR)
    public void runKind(String kindId) {
        generation.executeKind(kindId);
    }

    @Async(JobConfig.GENERATION_EXECUTOR)
    public void runSet(String setId) {
        generation.executeSet(setId);
    }

    /** 고른 질문만 다시 만들기(2026-12-09. 요청 안에서 기다리지 않는다). */
    @Async(JobConfig.GENERATION_EXECUTOR)
    public void runSelected(String setId) {
        generation.executeSelected(setId);
    }

    /** 도는 때는 scheduler.Schedules 에 적혀 있다. */
    public void poll() {
        try {
            generation.sweep(Times.now());
        } catch (RuntimeException e) {
            log.warn("신입 질문 만들기의 다시 시도 확인에 실패했습니다. 다음 차례에 다시 봅니다.", e);
        }
    }
}
