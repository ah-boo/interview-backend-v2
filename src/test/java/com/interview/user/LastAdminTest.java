package com.interview.user;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.interview.agentconfig.entity.AuditedRow;
import com.interview.support.ApiTestSupport;
import com.interview.user.entity.HrUser;
import com.interview.user.repository.HrUserRepository;
import com.interview.user.service.DepartmentAdmins;
import com.interview.user.service.PermissionService;

/**
 * 관리자는 한 명 이상 남는다(409 LAST_ADMIN. 2026-12-06 점검 M2).
 * <ul>
 * <li>관리자 둘이 서로를 동시에 면접위원으로 내려도 한쪽만 된다(관리자 바꾸기를 ADMIN 권한 줄 잠금으로 한 줄로 세운다).</li>
 * <li>사내 사람 정보에 없는 사람(퇴사자)의 관리자 줄은 남는 관리자로 세지 않는다.</li>
 * </ul>
 * 테스트 전용 사람 T9101 을 두 번째 관리자로 쓴다. X9999 는 사람 정보에 없는 사번이다. 끝나면 E1001 만 관리자로 되돌린다.
 */
class LastAdminTest extends ApiTestSupport {

    private static final String USERS = "/api/v1/admin/users/";
    private static final String TO_INTERVIEWER = "{\"role\":\"INTERVIEWER\"}";

    @Autowired
    private PermissionService permissions;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private DepartmentAdmins departmentAdmins;

    @Autowired
    private HrUserRepository hrUsers;

    @AfterEach
    void restore() {
        permissions.revokeAdmin("T9101");
        permissions.revokeAdmin("X9999");
        permissions.ensureInitialAdmin("E1001");
    }

    @Test
    void twoAdminsDemotingEachOtherAtOnceLeaveOneAdmin() throws Exception {
        for (int round = 0; round < 5; round++) {
            permissions.grantAdmin("T9101", AuditedRow.SYSTEM);
            final String e1001 = login("E1001");
            final String t9101 = login("T9101");

            final CountDownLatch start = new CountDownLatch(1);
            ExecutorService pool = Executors.newFixedThreadPool(2);
            List<Future<Result>> done = new ArrayList<Future<Result>>();
            try {
                done.add(pool.submit(demote(start, e1001, "T9101")));
                done.add(pool.submit(demote(start, t9101, "E1001")));
                start.countDown();
                int ok = 0;
                for (Future<Result> f : done) {
                    Result r = f.get(30, TimeUnit.SECONDS);
                    if (r.status == 200) {
                        ok++;
                    } else {
                        assertThat(r.status).as("응답: %s", r.text).isEqualTo(409);
                        assertThat(r.json.get("code").asText()).isEqualTo("LAST_ADMIN");
                    }
                }
                assertThat(ok).as("%d회차", Integer.valueOf(round + 1)).isEqualTo(1);
            } finally {
                pool.shutdownNow();
            }
            assertThat(permissions.personalAdmins()).as("%d회차", Integer.valueOf(round + 1)).hasSize(1);
            restore();
        }
    }

    /** 관리자 바꾸기는 다른 관리자 바꾸기가 끝날 때까지 기다린다(ADMIN 권한 줄 잠금). 위 시험은 두 요청이 실제로 겹치지 않을 수도 있어 따로 본다. */
    @Test
    void adminChangeWaitsWhileAnotherHoldsTheLock() throws Exception {
        permissions.grantAdmin("T9101", AuditedRow.SYSTEM);
        final String e1001 = login("E1001");
        // 처음 부르는 요청은 클래스를 읽느라 느리다. 미리 한 번 불러 둔다(이미 관리자라 바뀌는 것은 없다)
        api(HttpMethod.PATCH, e1001, USERS + "T9101", "{\"role\":\"ADMIN\"}").expect(200);
        final CountDownLatch locked = new CountDownLatch(1);
        final CountDownLatch release = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<Object> holder = pool.submit(() -> new TransactionTemplate(transactionManager).execute(status -> {
                permissions.lockAdminChanges();
                locked.countDown();
                try {
                    release.await(10, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                return null;
            }));
            assertThat(locked.await(10, TimeUnit.SECONDS)).isTrue();
            Future<Result> change = pool.submit(demote(new CountDownLatch(0), e1001, "T9101"));
            // H2 의 잠금 기다림은 1초까지다(Oracle 은 끝없이 기다린다). 그 안에 놓아 준다
            Thread.sleep(400);
            assertThat(change.isDone()).as("잠금을 쥔 동안 역할 바꾸기가 끝나면 안 된다").isFalse();
            release.countDown();
            holder.get(10, TimeUnit.SECONDS);
            change.get(10, TimeUnit.SECONDS).expect(200);
        } finally {
            release.countDown();
            pool.shutdownNow();
        }
    }

    @Test
    void adminMissingFromPeopleIsNotCountedAsRemaining() throws Exception {
        permissions.grantAdmin("T9101", AuditedRow.SYSTEM);
        permissions.grantAdmin("X9999", AuditedRow.SYSTEM);
        String t9101 = login("T9101");
        // 다른 관리자가 T9101 을 내린 뒤라 T9101 의 토큰만 관리자로 남았다(토큰은 만료까지 그대로)
        permissions.revokeAdmin("T9101");

        // E1001 을 내리면 남는 관리자는 사람 정보에 없는 X9999 뿐이다
        Result r = api(HttpMethod.PATCH, t9101, USERS + "E1001", TO_INTERVIEWER).expect(409);
        assertThat(r.json.get("code").asText()).isEqualTo("LAST_ADMIN");
        assertThat(permissions.isPersonalAdmin("E1001")).isTrue();
    }

    /** 관리자 부서에 사람은 있어도 녹스아이디가 없어 로그인할 수 없으면 남는 관리자로 세지 않는다(2026-12-19 코드 검토). */
    @Test
    void adminDepartmentWithoutAnyoneWhoCanLogInIsNotCountedAsRemaining() throws Exception {
        HrUser noKnox = member("9900101", null);
        HrUser withKnox = member("9900102", "TMPKNOX01");
        hrUsers.save(noKnox);
        departmentAdmins.grant("TMPNOLOGIN", AuditedRow.SYSTEM);
        try {
            permissions.grantAdmin("T9101", AuditedRow.SYSTEM);
            String t9101 = login("T9101");
            permissions.revokeAdmin("T9101");

            // E1001 을 내리면 남는 것은 로그인할 수 있는 사람이 없는 관리자 부서뿐이다
            Result r = api(HttpMethod.PATCH, t9101, USERS + "E1001", TO_INTERVIEWER).expect(409);
            assertThat(r.json.get("code").asText()).isEqualTo("LAST_ADMIN");
            assertThat(permissions.isPersonalAdmin("E1001")).isTrue();

            // 그 부서에 로그인할 수 있는 사람이 생기면 내릴 수 있다
            hrUsers.save(withKnox);
            api(HttpMethod.PATCH, t9101, USERS + "E1001", TO_INTERVIEWER).expect(200);
        } finally {
            departmentAdmins.revoke("TMPNOLOGIN");
            hrUsers.deleteAll(java.util.Arrays.asList(noKnox, withKnox));
        }
    }

    private static HrUser member(String empNo, String knoxId) {
        HrUser u = new HrUser();
        u.setEmployeeNo(empNo);
        u.setKnoxId(knoxId);
        u.setDepartmentCode("TMPNOLOGIN");
        u.setDepartmentName("임시 부서");
        u.setName("임시 " + empNo);
        u.setStatus("0");
        return u;
    }

    private Callable<Result> demote(final CountDownLatch start, final String token, final String employeeNo) {
        return () -> {
            start.await();
            return api(HttpMethod.PATCH, token, USERS + employeeNo, TO_INTERVIEWER);
        };
    }
}
