package com.interview.user;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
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

import com.interview.common.Times;
import com.interview.support.ApiTestSupport;
import com.interview.user.entity.Permission;
import com.interview.user.entity.PermissionAssignment;
import com.interview.user.repository.PermissionAssignmentRepository;
import com.interview.user.service.GrantService;
import com.interview.user.service.PermissionService;

/**
 * 같은 (권한, 사람, 받은 곳)은 한 줄뿐이다(2026-12-06 점검 M1). DB 에는 유니크를 두지 않고(2026-12-17 결정) 서버가 지킨다.
 * 같은 사람이 동시에 로그인하면 면접위원 줄 맞추기가 동시에 돈다. 그때 줄이 겹쳐 생기지 않아야 한다({@link GrantService#syncInTurn}).
 * 테스트 전용 사람 T9102 는 어느 일정에도 없어서 다른 테스트와 겹치지 않는다.
 */
class PermissionOneRowTest extends ApiTestSupport {

    private static final String WHO = "T9102";

    @Autowired
    private PermissionAssignmentRepository repository;

    @Autowired
    private PermissionService permissions;

    @Autowired
    private GrantService grants;

    @AfterEach
    void cleanUp() {
        for (PermissionAssignment a : repository.findAll()) {
            if (WHO.equals(a.getUserId())) {
                repository.delete(a);
            }
        }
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
                        grants.syncInTurn(found);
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
        // 차례로 돌므로 오류가 없다: 늦은 쪽은 앞의 것이 넣은 줄을 본다
        assertThat(failures).isEmpty();
        assertThat(interviewerRows()).isEqualTo(1);

        // 다시 맞추면 오류 없이 그 줄의 끝만 고친다
        found.put(WHO, new LocalDate[] { Times.today().plusDays(7), null });
        permissions.syncInterviewers(found);
        assertThat(interviewerRows()).isEqualTo(1);
    }

    private long interviewerRows() {
        return repository.findByUserId(WHO).stream()
                .filter(a -> Permission.INTERVIEWER.equals(a.getPermissionCode()) && PermissionAssignment.NEW_GRAD_SCHEDULE.equals(a.getGrantSource()))
                .count();
    }
}
