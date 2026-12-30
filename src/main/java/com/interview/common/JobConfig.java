package com.interview.common;

import java.net.InetAddress;

import javax.sql.DataSource;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import net.javacrumbs.shedlock.core.LockProvider;
import net.javacrumbs.shedlock.provider.jdbctemplate.JdbcTemplateLockProvider;
import net.javacrumbs.shedlock.spring.annotation.EnableSchedulerLock;

/**
 * AI 작업 전용 스레드풀. 주기적으로 도는 일(리포트 · 메일 · 질문 만들기 · 멈춘 추출 정리 · 시즌 자동 마감 등)을 위해 스케줄링도 켠다.
 * 주기 작업의 목록(언제 도는지)은 scheduler.Schedules 한 곳에 있다.
 *
 * 주기 작업의 잠금(ShedLock. 2026-12-22): 서버가 여러 대여도 한 대만 돌아야 하는 작업은 메서드에 {@code @SchedulerLock} 을 붙인다.
 * 잠금 표의 줄을 먼저 차지한 서버만 돌고, 다른 서버는 그 차례를 건너뛴다(기다리지 않는다). 붙이지 않은 작업은 잠그지 않는다.
 * 붙이는 메서드는 public 이어야 하고 final 이면 안 된다. 같은 클래스 안에서 부르면 잠기지 않는다.
 */
@Configuration
@EnableAsync
@EnableScheduling
@EnableSchedulerLock(defaultLockAtMostFor = "30m")
public class JobConfig {

    public static final String EXECUTOR = "aiJobExecutor";

    /** 사전 리포트 · 질문 만들기 전용 줄. 면접 뒤 리포트가 긴 줄 뒤에 밀리지 않게 {@link #EXECUTOR} 와 나눈다(2026-12-25). */
    public static final String GENERATION_EXECUTOR = "aiGenerationExecutor";

    /** 잠금 표의 이름(사내에 이미 있는 ShedLock 의 표. 환경 접두사는 다른 표처럼 앞에 붙는다: 개발 DEV_SHEDLOCK). */
    public static final String LOCK_TABLE = "SHEDLOCK";

    @Bean(name = EXECUTOR)
    public ThreadPoolTaskExecutor aiJobExecutor(JobProperties props) {
        // 스레드풀은 대기열이 가득 차야 core 를 넘겨 늘린다. core 8 / 대기열 2000 이면 사실상 8개만 돌았다(2026-11-29 검토).
        // core 를 max 와 같게 두어 max 개까지 바로 돌리고, 쉬는 스레드는 줄어들게 한다.
        return pool(Math.max(props.getCorePoolSize(), props.getMaxPoolSize()), props.getQueueCapacity(), "ai-job-");
    }

    @Bean(name = GENERATION_EXECUTOR)
    public ThreadPoolTaskExecutor aiGenerationExecutor(JobProperties props) {
        // 한 번에 하나씩이라 줄이 길다. 줄 길이를 막으면 넘친 일은 거절되고 끝내 실패하므로 막지 않는다(줄에는 ID 만 든다. 2026-12-27)
        return pool(Math.max(1, props.getGenerationParallel()), Integer.MAX_VALUE, "ai-gen-");
    }

    private static ThreadPoolTaskExecutor pool(int size, int queueCapacity, String threadNamePrefix) {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(size);
        executor.setMaxPoolSize(size);
        executor.setAllowCoreThreadTimeOut(true);
        executor.setQueueCapacity(queueCapacity);
        executor.setThreadNamePrefix(threadNamePrefix);
        executor.setWaitForTasksToCompleteOnShutdown(false);
        return executor;
    }

    /**
     * 주기 작업의 잠금을 잠금 표에 적는다. 시각은 DB 의 시계로 적어(Oracle 에서는 UTC) 서버끼리 시계가 달라도 어긋나지 않는다. 잠근 서버 이름은 작업자 이름이다.
     * 개발과 운영이 같은 DB 계정을 쓰므로 표 이름에 환경 접두사를 붙인다(표를 같이 쓰면 개발 서버가 잠근 동안 운영 서버가 건너뛴다).
     * 잠금 설정이 이미 있으면(사내 기본 레포) 그것을 쓴다.
     */
    @Bean
    @ConditionalOnMissingBean(LockProvider.class)
    public LockProvider lockProvider(DataSource dataSource, WorkerId workerId, @Value("${app.db.table-prefix:}") String prefix) {
        return new JdbcTemplateLockProvider(JdbcTemplateLockProvider.Configuration.builder()
                .withJdbcTemplate(new JdbcTemplate(dataSource))
                .withTableName((prefix == null ? "" : prefix.trim()) + LOCK_TABLE)
                .withLockedByValue(workerId.get())
                .usingDbTime()
                .build());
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
