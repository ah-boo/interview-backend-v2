package com.interview.common;

import java.time.LocalDateTime;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.Id;
import javax.persistence.Table;

import org.hibernate.annotations.Immutable;

import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 주기 작업의 잠금 표 SHEDLOCK 의 한 줄(2026-12-22. ShedLock 라이브러리가 정한 표이고 사내에 이미 있다. 개발 DB 는 DEV_SHEDLOCK).
 * 작업 하나가 한 줄이다. 읽고 쓰는 것은 라이브러리가 한다(JobConfig 의 LockProvider). 이 엔티티로는 읽지도 쓰지도 않는다:
 * 로컬 · 테스트의 H2 에 표를 만들고, dev · prod 에서 표와 칸이 있는지 서버가 뜰 때 확인하는 데만 쓴다.
 * 표 · 칸 이름과 길이는 사내 그대로다(사용자가 알려 준 정의). 시각은 DB 의 시계로 적는다(Oracle 에서는 UTC).
 */
@Entity
@Immutable
@InhouseTable
@Table(name = JobConfig.LOCK_TABLE)
@Getter
@NoArgsConstructor
public class SchedulerLockRow {

    /** 잠금 이름(작업마다 하나. @SchedulerLock 의 name) */
    @Id
    @Column(name = "NAME", length = 100)
    private String name;

    /** 이 시각까지 잠겨 있다. 지났으면 누구나 차지할 수 있다 */
    @Column(name = "LOCK_UNTIL", nullable = false)
    private LocalDateTime lockUntil;

    /** 마지막으로 잠근 시각 */
    @Column(name = "LOCKED_AT", nullable = false)
    private LocalDateTime lockedAt;

    /** 마지막으로 잠근 서버(작업자 이름) */
    @Column(name = "LOCKED_BY", length = 255, nullable = false)
    private String lockedBy;
}
