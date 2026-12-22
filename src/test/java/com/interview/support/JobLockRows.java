package com.interview.support;

import java.sql.Timestamp;
import java.time.LocalDateTime;

import org.springframework.jdbc.core.JdbcTemplate;

import com.interview.common.JobConfig;

import net.javacrumbs.shedlock.core.LockProvider;
import net.javacrumbs.shedlock.support.StorageBasedLockProvider;

/**
 * 주기 작업의 잠금 표(SHEDLOCK) 한 줄을 테스트가 원하는 상태로 두고 읽는다(2026-12-22).
 * 줄을 지우지 않는다: 서버는 줄이 있다고 기억하고 있어, 지우면 그 잠금을 다시 차지하지 못한다. 풀 때는 끝 시각을 지난 때로 바꾼다.
 */
public final class JobLockRows {

    public static final String OTHER_SERVER = "other-server";
    private static final Timestamp PAST = Timestamp.valueOf("2000-01-01 00:00:00");
    private static final Timestamp FAR = Timestamp.valueOf("2099-01-01 00:00:00");

    private final JdbcTemplate jdbc;
    private final LockProvider provider;
    private final String name;

    public JobLockRows(JdbcTemplate jdbc, LockProvider provider, String name) {
        this.jdbc = jdbc;
        this.provider = provider;
        this.name = name;
    }

    /** 아무도 잡지 않은 상태로 둔다. */
    public void free() {
        put(PAST, "nobody");
    }

    /** 다른 서버가 오래 잡고 있는 상태로 둔다. */
    public void heldByOtherServer() {
        put(FAR, OTHER_SERVER);
    }

    public String lockedBy() {
        return jdbc.queryForObject("SELECT LOCKED_BY FROM " + JobConfig.LOCK_TABLE + " WHERE NAME = ?", String.class, name);
    }

    public LocalDateTime lockUntil() {
        return jdbc.queryForObject("SELECT LOCK_UNTIL FROM " + JobConfig.LOCK_TABLE + " WHERE NAME = ?", Timestamp.class, name).toLocalDateTime();
    }

    public boolean heldByOther() {
        return OTHER_SERVER.equals(lockedBy()) && lockUntil().equals(FAR.toLocalDateTime());
    }

    private void put(Timestamp until, String by) {
        int changed = jdbc.update("UPDATE " + JobConfig.LOCK_TABLE + " SET LOCK_UNTIL = ?, LOCKED_BY = ? WHERE NAME = ?", until, by, name);
        if (changed == 0) {
            jdbc.update("INSERT INTO " + JobConfig.LOCK_TABLE + " (NAME, LOCK_UNTIL, LOCKED_AT, LOCKED_BY) VALUES (?, ?, ?, ?)", name, until, PAST, by);
        }
        // 다른 테스트 설정이 표를 새로 만들었어도(줄이 사라졌어도) 서버가 줄을 다시 찾게 한다
        ((StorageBasedLockProvider) provider).clearCache();
    }
}
