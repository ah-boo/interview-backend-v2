package com.interview.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;

import com.interview.agentconfig.AuditedRow;
import com.interview.common.Times;
import com.interview.support.ApiTestSupport;

/**
 * 같은 (권한, 사람 또는 부서, 받은 곳)은 한 줄뿐이다: 유니크 제약 permission_assignment_target_unique(2026-12-06 점검 M1).
 * 같은 사람이 동시에 로그인하면 면접위원 줄 맞추기가 동시에 돈다. 그때 줄이 겹쳐 생기지 않아야 한다.
 * 테스트 전용 사람 T9102 와 부서 D9001 은 어느 일정에도 없어서 다른 테스트와 겹치지 않는다.
 */
class PermissionUniqueTest extends ApiTestSupport {

    private static final String WHO = "T9102";
    private static final String DEPT = "D9001";

    @Autowired
    private PermissionAssignmentRepository repository;

    @Autowired
    private PermissionService permissions;

    @AfterEach
    void cleanUp() {
        for (PermissionAssignment a : repository.findAll()) {
            if (WHO.equals(a.getEmployeeNumber()) || DEPT.equals(a.getDepartmentCode())) {
                repository.delete(a);
            }
        }
    }

    @Test
    void databaseRejectsSecondRowForSamePersonOrDepartment() {
        repository.saveAndFlush(row(WHO, null, PermissionAssignment.NEW_GRAD_SCHEDULE));
        // 받은 곳이 다르면 따로 한 줄씩이다
        repository.saveAndFlush(row(WHO, null, PermissionAssignment.EXPERIENCED_SCHEDULE));
        assertThatThrownBy(() -> repository.saveAndFlush(row(WHO, null, PermissionAssignment.NEW_GRAD_SCHEDULE)))
                .isInstanceOf(DataIntegrityViolationException.class);

        // 부서 줄은 사번 칸이 비어 있어도 겹치면 막힌다(Oracle 의 여러 칸 유니크와 같다)
        repository.saveAndFlush(deptRow());
        assertThatThrownBy(() -> repository.saveAndFlush(deptRow())).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void concurrentSyncLeavesOneRow() throws Exception {
        final Map<String, LocalDate[]> found = new HashMap<String, LocalDate[]>();
        found.put(WHO, new LocalDate[] { Times.today().plusDays(5), null });
        int threads = 8;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        final CountDownLatch start = new CountDownLatch(1);
        final List<Throwable> failures = Collections.synchronizedList(new ArrayList<Throwable>());
        List<Future<?>> done = new ArrayList<Future<?>>();
        try {
            for (int i = 0; i < threads; i++) {
                done.add(pool.submit(() -> {
                    start.await();
                    try {
                        permissions.syncInterviewers(found);
                    } catch (RuntimeException e) {
                        failures.add(e);
                    }
                    return null;
                }));
            }
            start.countDown();
            for (Future<?> f : done) {
                f.get(30, TimeUnit.SECONDS);
            }
        } finally {
            pool.shutdownNow();
        }
        // 늦은 쪽은 제약에 걸릴 수 있다(GrantService.sync 가 다시 맞춘다). 다른 오류는 없어야 한다
        for (Throwable t : failures) {
            assertThat(t).isInstanceOf(DataIntegrityViolationException.class);
        }
        assertThat(interviewerRows()).isEqualTo(1);

        // 다시 맞추면 오류 없이 그 줄의 끝만 고친다
        found.put(WHO, new LocalDate[] { Times.today().plusDays(7), null });
        permissions.syncInterviewers(found);
        assertThat(interviewerRows()).isEqualTo(1);
    }

    private long interviewerRows() {
        return repository.findByEmployeeNumber(WHO).stream()
                .filter(a -> Permission.INTERVIEWER.equals(a.getPermissionCode()) && PermissionAssignment.NEW_GRAD_SCHEDULE.equals(a.getGrantSource()))
                .count();
    }

    private static PermissionAssignment row(String employeeNo, String departmentCode, String source) {
        LocalDateTime now = Times.now();
        PermissionAssignment a = new PermissionAssignment();
        a.setPermissionCode(Permission.INTERVIEWER);
        a.setEmployeeNumber(employeeNo);
        a.setDepartmentCode(departmentCode);
        a.setGrantSource(source);
        a.setStartAt(now);
        a.setEndAt(now.plusDays(3));
        a.stamp(AuditedRow.SYSTEM, now);
        return a;
    }

    private static PermissionAssignment deptRow() {
        PermissionAssignment a = row(null, DEPT, PermissionAssignment.MANUAL);
        a.setPermissionCode(Permission.ADMIN);
        a.setEndAt(null);
        return a;
    }
}
