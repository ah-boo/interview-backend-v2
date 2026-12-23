package com.interview.experienced;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.LocalDateTime;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import com.interview.common.JobConfig;
import com.interview.experienced.common.service.ExperiencedProperties;
import com.interview.experienced.sync.repository.ExpImportRepository;
import com.interview.experienced.sync.service.ExpAutoSync;
import com.interview.scheduler.Schedules;
import com.interview.support.ApiTestSupport;
import com.interview.support.JobLockRows;

import net.javacrumbs.shedlock.core.LockProvider;

/**
 * 경력 지원자 정보를 정해진 때에 가져오는 작업의 잠금(2026-12-22. 잠금 표 SHEDLOCK): 서버가 여러 대여도 한 대만 가져온다.
 * 정해진 때의 것은 scheduler.Schedules 가 부른다(잠금도 거기에 적혀 있다). 다른 서버가 잡고 있으면 가져오지 않는 것, 비어 있으면 가져오고 5분 동안 잡고 있는 것, 서버가 뜬 직후의 것은 바로 푸는 것을 본다.
 */
class ExpAutoSyncLockTest extends ApiTestSupport {

    @Autowired
    private ExpAutoSync autoSync;
    @Autowired
    private Schedules schedules;
    @Autowired
    private ExperiencedProperties props;
    @Autowired
    private ExpImportRepository importRepository;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private LockProvider lockProvider;
    @Autowired
    private JobConfig.WorkerId workerId;
    private JobLockRows lock;
    private boolean autoSyncBefore;

    @BeforeEach
    void setUp() {
        lock = new JobLockRows(jdbc, lockProvider, ExpAutoSync.LOCK);
        autoSyncBefore = props.isAutoSync();
    }

    @AfterEach
    void tearDown() {
        props.setAutoSync(autoSyncBefore);
        lock.free();
    }

    @Test
    void anotherServerHoldingTheLockMakesThisOneSkip() {
        props.setAutoSync(true);
        lock.heldByOtherServer();
        long before = importRepository.count();

        schedules.expAutoSync();
        autoSync.runOnStart();

        assertThat(importRepository.count()).as("다른 서버가 잡고 있으면 가져오지 않는다").isEqualTo(before);
        assertThat(lock.heldByOther()).as("잠금 줄은 그대로다").isTrue();

        // 비어 있으면 가져온다(위에서 가져오지 않은 것이 잠금 때문임을 본다)
        lock.free();
        schedules.expAutoSync();
        assertThat(importRepository.count()).as("잠금이 비어 있으면 가져온다").isGreaterThan(before);
        assertThat(lock.lockedBy()).isEqualTo(workerId.get());
    }

    @Test
    void scheduledRunKeepsTheLockFiveMinutesAndStartupRunLetsGo() {
        props.setAutoSync(false);
        lock.free();

        autoSync.runOnStart();
        assertThat(lock.lockedBy()).as("서버가 뜬 직후에도 잠금을 차지한다").isEqualTo(workerId.get());
        LocalDateTime released = lock.lockUntil();

        // 바로 풀렸으므로 정해진 때의 것이 이어서 차지한다. 끝난 뒤에도 5분은 잡고 있다
        schedules.expAutoSync();
        long seconds = Duration.between(released, lock.lockUntil()).getSeconds();
        assertThat(seconds).as("정해진 때의 것은 돈 뒤 5분 동안 잡고 있다").isBetween(240L, 360L);

        // 그 5분 안에는 다시 불러도 돌지 않는다
        LocalDateTime held = lock.lockUntil();
        schedules.expAutoSync();
        assertThat(lock.lockUntil()).isEqualTo(held);
    }
}
