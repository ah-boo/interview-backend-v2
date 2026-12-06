package com.interview.common;

import java.net.InetAddress;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

/** AI 작업 전용 스레드풀. 주기적으로 도는 일(리포트 · 메일 · 질문 만들기 · 멈춘 추출 정리 · 시즌 자동 마감 등의 @Scheduled)을 위해 스케줄링도 켠다. */
@Configuration
@EnableAsync
@EnableScheduling
public class JobConfig {

    public static final String EXECUTOR = "aiJobExecutor";

    @Bean(name = EXECUTOR)
    public ThreadPoolTaskExecutor aiJobExecutor(JobProperties props) {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        // 스레드풀은 대기열이 가득 차야 core 를 넘겨 늘린다. core 8 / 대기열 2000 이면 사실상 8개만 돌았다(2026-11-29 검토).
        // core 를 max 와 같게 두어 max 개까지 바로 돌리고, 쉬는 스레드는 줄어들게 한다.
        int size = Math.max(props.getCorePoolSize(), props.getMaxPoolSize());
        executor.setCorePoolSize(size);
        executor.setMaxPoolSize(size);
        executor.setAllowCoreThreadTimeOut(true);
        executor.setQueueCapacity(props.getQueueCapacity());
        executor.setThreadNamePrefix("ai-job-");
        executor.setWaitForTasksToCompleteOnShutdown(false);
        return executor;
    }

    /** 이 서버의 작업자 이름. */
    @Bean
    public WorkerId workerId(JobProperties props) {
        String id = props.getInstanceId();
        if (id == null || id.trim().isEmpty()) {
            try {
                id = InetAddress.getLocalHost().getHostName();
            } catch (Exception e) {
                id = "unknown-host";
            }
        }
        return new WorkerId(id.length() > 100 ? id.substring(0, 100) : id);
    }

    public static class WorkerId {
        private final String value;

        public WorkerId(String value) {
            this.value = value;
        }

        public String get() {
            return value;
        }
    }
}
