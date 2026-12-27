package com.interview.common;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import com.interview.experienced.generation.service.ExpGenerationRunner;
import com.interview.newgrad.generation.service.NewGradGenerationRunner;

/** 사전 리포트 · 질문은 한 번에 하나씩 만든다(2026-12-25): 여러 명을 함께 보내면 LLM 앞에서 줄을 서다 모두 제한 시간에 걸린다. */
class JobConfigTest {

    @Test
    void generationRunsOneAtATimeByDefault() throws Exception {
        ThreadPoolTaskExecutor executor = new JobConfig().aiGenerationExecutor(new JobProperties());
        executor.initialize();
        final AtomicInteger running = new AtomicInteger();
        final AtomicInteger most = new AtomicInteger();
        try {
            List<Future<?>> jobs = new ArrayList<Future<?>>();
            for (int i = 0; i < 4; i++) {
                jobs.add(executor.submit(() -> {
                    most.accumulateAndGet(running.incrementAndGet(), Math::max);
                    Thread.sleep(30L);
                    return running.decrementAndGet();
                }));
            }
            for (Future<?> job : jobs) {
                job.get();
            }
        } finally {
            executor.shutdown();
        }
        assertThat(most.get()).isEqualTo(1);
    }

    /** 줄은 길이를 막지 않는다(2026-12-27): 넘친 일은 거절돼 끝내 실패한다. 동시 수를 0 으로 적어도 하나씩은 돈다. */
    @Test
    void generationLineTakesMoreThanTheQueueCapacity() throws Exception {
        JobProperties props = new JobProperties();
        props.setGenerationParallel(0);
        props.setQueueCapacity(1);
        ThreadPoolTaskExecutor executor = new JobConfig().aiGenerationExecutor(props);
        executor.initialize();
        try {
            List<Future<?>> jobs = new ArrayList<Future<?>>();
            for (int i = 0; i < 5; i++) {
                jobs.add(executor.submit(() -> {
                    Thread.sleep(10L);
                    return null;
                }));
            }
            for (Future<?> job : jobs) {
                job.get();
            }
        } finally {
            executor.shutdown();
        }
    }

    @Test
    void everyGenerationJobUsesThatLine() {
        int seen = 0;
        for (Class<?> runner : new Class<?>[] { NewGradGenerationRunner.class, ExpGenerationRunner.class }) {
            for (Method m : runner.getDeclaredMethods()) {
                Async async = m.getAnnotation(Async.class);
                if (async != null) {
                    assertThat(async.value()).as(runner.getSimpleName() + "." + m.getName()).isEqualTo(JobConfig.GENERATION_EXECUTOR);
                    seen++;
                }
            }
        }
        assertThat(seen).isEqualTo(8);
    }
}
