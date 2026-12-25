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
