package com.interview.user;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

/** 지어낸 견본 사람 정보는 prod 에서 뜨지 않고, dev 는 경고만, local 은 그대로다(2026-12-06 점검 M5). */
class PersonDirectoryGuardTest {

    private static PersonDirectoryGuard guard(String mode, String... profiles) {
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles(profiles);
        if (mode != null) {
            env.setProperty("app.hr.mode", mode);
        }
        return new PersonDirectoryGuard(env);
    }

    @Test
    void fakeDirectoryDoesNotStartOnProd() {
        assertThatThrownBy(() -> guard("fake", "prod").check()).isInstanceOf(IllegalStateException.class).hasMessageContaining("app.hr.mode");
        // 설정이 없어도 견본이 뜨므로 같다
        assertThatThrownBy(() -> guard(null, "prod").check()).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void fakeDirectoryStartsOnDevAndLocal() {
        assertThatCode(() -> guard("fake", "dev").check()).doesNotThrowAnyException();
        assertThatCode(() -> guard(null, "local").check()).doesNotThrowAnyException();
        assertThatCode(() -> guard("fake", "local", "test").check()).doesNotThrowAnyException();
    }

    @Test
    void otherModeStartsOnProd() {
        assertThatCode(() -> guard("users-table", "prod").check()).doesNotThrowAnyException();
    }
}
