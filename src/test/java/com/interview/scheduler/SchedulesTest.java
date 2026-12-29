package com.interview.scheduler;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

import com.interview.common.JobConfig;

/**
 * 주기 작업은 scheduler 패키지 한 곳에만 적는다(2026-12-22. 사내 기본 레포와 같은 자리). 기능 쪽 클래스에 {@code @Scheduled} 를 붙이면 여기서 걸린다:
 * 도는 때는 Schedules 에 한 줄을 더하고, 하는 일만 기능 쪽에 둔다.
 */
class SchedulesTest {

    @Test
    void scheduledMethodsLiveOnlyInTheSchedulerPackage() {
        assertThat(classesWith(Scheduled.class.getName(), true)).containsExactly(Schedules.class.getName());
    }

    /** 스케줄링을 켜는 곳도 하나다(여러 곳에서 켜도 돌기는 하지만, 어디서 켜는지 헷갈린다). */
    @Test
    void schedulingIsEnabledInOnePlace() {
        assertThat(classesWith(EnableScheduling.class.getName(), false)).containsExactly(JobConfig.class.getName());
    }

    /** com.interview 의 클래스 가운데 그 어노테이션이 메서드(onMethods) 또는 클래스에 붙은 것. */
    private static Set<String> classesWith(String annotation, boolean onMethods) {
        ClassPathScanningCandidateComponentProvider scanner = new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter((reader, factory) -> onMethods ? reader.getAnnotationMetadata().hasAnnotatedMethods(annotation)
                : reader.getAnnotationMetadata().hasAnnotation(annotation));
        Set<String> names = new TreeSet<String>();
        for (BeanDefinition bd : scanner.findCandidateComponents("com.interview")) {
            names.add(bd.getBeanClassName());
        }
        return names;
    }
}
