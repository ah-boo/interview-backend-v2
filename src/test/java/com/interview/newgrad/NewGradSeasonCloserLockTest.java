package com.interview.newgrad;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.LocalDateTime;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import com.interview.common.JobConfig;
import com.interview.newgrad.season.service.NewGradSeasonCloser;
import com.interview.scheduler.Schedules;
import com.interview.support.ApiTestSupport;
import com.interview.support.JobLockRows;

import net.javacrumbs.shedlock.core.LockProvider;

/**
 * 채용 시즌 자동 마감 · 삭제의 잠금(2026-12-22. 잠금 표 SHEDLOCK): 서버가 여러 대여도 한 대만 돈다.
 * 정해진 때의 것은 scheduler.Schedules 가 부른다(잠금도 거기에 적혀 있다). 테스트 설정은 자동 마감을 꺼 두므로(auto-close=false) 일은 하지 않고 잠금만 본다. 마감 자체는 NewGradSeasonScheduleTest 가 본다.
 */
class NewGradSeasonCloserLockTest extends ApiTestSupport {

    @Autowired
    private NewGradSeasonCloser closer;
    @Autowired
    private Schedules schedules;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private LockProvider lockProvider;
    @Autowired
    private JobConfig.WorkerId workerId;
    private JobLockRows lock;

    @BeforeEach
    void setUp() {
        lock = new JobLockRows(jdbc, lockProvider, NewGradSeasonCloser.LOCK);
    }

    @AfterEach
    void tearDown() {
        lock.free();
    }

    @Test
    void anotherServerHoldingTheLockIsLeftAlone() {
        lock.heldByOtherServer();

        schedules.newGradSeasonClose();
        closer.runOnStart();

        assertThat(lock.heldByOther()).as("다른 서버가 잡고 있으면 차지하지 못한다").isTrue();
    }

    @Test
    void scheduledRunKeepsTheLockFiveMinutesAndStartupRunLetsGo() {
        lock.free();

        closer.runOnStart();
        assertThat(lock.lockedBy()).as("서버가 뜬 직후에도 잠금을 차지한다").isEqualTo(workerId.get());
        LocalDateTime released = lock.lockUntil();

        schedules.newGradSeasonClose();
        long seconds = Duration.between(released, lock.lockUntil()).getSeconds();
        assertThat(seconds).as("정해진 때의 것은 돈 뒤 5분 동안 잡고 있다").isBetween(240L, 360L);
    }
}
