package com.interview.user;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.interview.support.ApiTestSupport;
import com.interview.user.entity.Permission;
import com.interview.user.entity.PermissionAssignment;
import com.interview.user.repository.PermissionAssignmentRepository;
import com.interview.user.service.PermissionInitializer;
import com.interview.user.service.PermissionProperties;

/**
 * 처음 관리자(app.permission.initial-admins)도 사내 USERS 에서 찾은 녹스아이디만 넣는다(2026-12-19 사용자 규칙).
 * 설정에 적은 글자가 아니라 USERS 의 값으로 넣고, 재직 · 휴직자 가운데 없으면 넣지 않는다(서버는 뜬다).
 * 테스트 전용 사람 T9101 은 어느 일정에도 없어서 다른 테스트와 겹치지 않는다.
 */
class InitialAdminTest extends ApiTestSupport {

    @Autowired
    private PermissionInitializer initializer;

    @Autowired
    private PermissionProperties props;

    @Autowired
    private PermissionAssignmentRepository repository;

    private List<String> before;

    @AfterEach
    void cleanUp() {
        if (before != null) {
            props.setInitialAdmins(before);
        }
        for (PermissionAssignment a : repository.findAll()) {
            if (a.getUserId() != null && Arrays.asList("T9101", "t9101", "NOBODY99", "T9104").contains(a.getUserId())) {
                repository.delete(a);
            }
        }
    }

    @Test
    void initialAdminsAreLookedUpInUsers() throws Exception {
        before = new ArrayList<String>(props.getInitialAdmins());
        props.setInitialAdmins(Arrays.asList(" t9101 ", "NOBODY99", "T9104", ""));
        initializer.run(null);

        List<String> admins = new ArrayList<String>();
        for (PermissionAssignment a : repository.findAll()) {
            if (Permission.ADMIN.equals(a.getPermissionCode()) && a.getUserId() != null) {
                admins.add(a.getUserId());
            }
        }
        assertThat(admins).as("USERS 의 값으로 넣는다").contains("T9101");
        assertThat(admins).as("적은 글자 그대로 · 없는 사람 · 퇴직자는 넣지 않는다").doesNotContain("t9101", "NOBODY99", "T9104");
    }
}
