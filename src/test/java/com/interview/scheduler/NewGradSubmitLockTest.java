package com.interview.scheduler;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Timestamp;
import java.time.LocalDateTime;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import com.interview.common.JobConfig;
import com.interview.support.ApiTestSupport;
import com.interview.support.JobLockRows;

import net.javacrumbs.shedlock.core.LockProvider;

/**
 * 신입 접수(예약 · 사전 리포트가 없는 지원자 · 저녁 자동 생성)의 잠금(2026-12-22): 서버가 여러 대여도
 * "만드는 중인 수를 세고 접수"하는 것은 한 번에 한 대만 한다. 접수 자체는 각 기능의 테스트가, 순서는 SchedulesTest 가 본다. 여기서는 잠금만 본다.
 */
class NewGradSubmitLockTest extends ApiTestSupport {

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
        lock = new JobLockRows(jdbc, lockProvider, Schedules.NEWGRAD_SUBMIT_LOCK);
    }

    @AfterEach
    void tearDown() {
        lock.free();
    }

    @Test
    void anotherServerHoldingTheLockIsLeftAlone() {
        lock.heldByOtherServer();

        schedules.newGradSubmit();

        assertThat(lock.heldByOther()).as("다른 서버가 잡고 있으면 차지하지 못한다").isTrue();
    }

    @Test
    void takesTheLockAndLetsGo() throws Exception {
        lock.free();

        schedules.newGradSubmit();

        assertThat(lock.lockedBy()).as("잠금을 차지한다").isEqualTo(workerId.get());
        // 끝나면 바로 푼다: 다음 차례(15초 뒤)가 막히지 않는다. 잠금 표의 시각은 DB 시계라 DB 의 지금과 견준다
        // 테스트 환경에서는 같은 잠금을 주기 작업이 0.2초마다 잠깐 잡는다. 그 순간에 읽으면 5분 뒤로 보이므로 몇 번 다시 읽는다
        boolean released = false;
        for (int i = 0; i < 30 && !released; i++) {
            LocalDateTime dbNow = jdbc.queryForObject("SELECT LOCALTIMESTAMP", Timestamp.class).toLocalDateTime();
            released = lock.lockUntil().isBefore(dbNow.plusSeconds(5));
            if (!released) {
                Thread.sleep(100);
            }
        }
        assertThat(released).as("끝나면 바로 푼다").isTrue();
    }
}
