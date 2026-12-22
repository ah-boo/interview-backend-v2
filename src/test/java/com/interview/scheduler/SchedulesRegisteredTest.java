package com.interview.scheduler;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Method;
import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.config.ScheduledTask;
import org.springframework.scheduling.config.ScheduledTaskHolder;
import org.springframework.scheduling.support.ScheduledMethodRunnable;

import com.interview.support.ApiTestSupport;

/** Schedules 에 적은 주기 작업이 빠짐없이 서버의 스케줄러에 등록되는지 본다(2026-12-22. 잠금 때문에 이 클래스는 프록시로 감싸인다). */
class SchedulesRegisteredTest extends ApiTestSupport {

    @Autowired
    private ScheduledTaskHolder holder;

    @Test
    void everyScheduledMethodIsRegistered() {
        Set<String> written = new TreeSet<String>();
        for (Method m : Schedules.class.getDeclaredMethods()) {
            if (m.isAnnotationPresent(Scheduled.class)) {
                written.add(m.getName());
            }
        }
        Set<String> registered = new TreeSet<String>();
        for (ScheduledTask task : holder.getScheduledTasks()) {
            ScheduledMethodRunnable runnable = (ScheduledMethodRunnable) task.getTask().getRunnable();
            assertThat(runnable.getMethod().getDeclaringClass().getName()).as("주기 작업이 적힌 곳").startsWith(Schedules.class.getName());
            registered.add(runnable.getMethod().getName());
        }
        assertThat(written).hasSizeGreaterThan(1);
        assertThat(registered).isEqualTo(written);
    }
}
