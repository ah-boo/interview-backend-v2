package com.interview.auth;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import com.interview.auth.service.AppSecurityProperties;
import com.interview.auth.service.SecretsGuard;

/**
 * 시작할 때의 설정 검사. local 프로파일은 가짜 데이터 넣기와 개발용 로그인을 켜므로 dev · prod 와 함께 켜면 시작하지 않는다(2026-11-29 검토).
 */
class SecretsGuardTest {

    private static final String KEY = "0123456789abcdef0123456789abcdef";

    private static SecretsGuard guard(String... profiles) {
        AppSecurityProperties props = new AppSecurityProperties();
        props.setJwtSecret(KEY);
        props.setRoomTicketSecret(KEY);
        props.setInternalKey("test-internal-key-not-the-default");
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles(profiles);
        return new SecretsGuard(props, env);
    }

    @Test
    void localAloneAndProdAloneStart() {
        assertThatCode(() -> guard("local").check()).doesNotThrowAnyException();
        assertThatCode(() -> guard("local", "test").check()).doesNotThrowAnyException();
        assertThatCode(() -> guard("dev").check()).doesNotThrowAnyException();
        assertThatCode(() -> guard("prod").check()).doesNotThrowAnyException();
    }

    @Test
    void localTogetherWithDevOrProdDoesNotStart() {
        assertThatThrownBy(() -> guard("local", "prod").check()).isInstanceOf(IllegalStateException.class).hasMessageContaining("local");
        assertThatThrownBy(() -> guard("prod", "local").check()).isInstanceOf(IllegalStateException.class).hasMessageContaining("local");
        assertThatThrownBy(() -> guard("local", "dev").check()).isInstanceOf(IllegalStateException.class).hasMessageContaining("local");
    }

    private static SecretsGuard guardWith(String internalKey, String roomTicketSecret, String... profiles) {
        AppSecurityProperties props = new AppSecurityProperties();
        props.setJwtSecret(KEY);
        if (roomTicketSecret != null) {
            props.setRoomTicketSecret(roomTicketSecret);
        }
        if (internalKey != null) {
            props.setInternalKey(internalKey);
        }
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles(profiles);
        return new SecretsGuard(props, env);
    }

    /** 개발용 기본값은 local 에서만 받는다. 전에는 prod 에서만 거부해 dev 가 저장소에 적힌 기본값으로 떴다(2026-11-29 검토). */
    @Test
    void developmentDefaultsStartOnlyOnLocal() {
        // 환경변수를 주지 않은 것과 같다(둘 다 기본값)
        assertThatCode(() -> guardWith(null, null, "local").check()).doesNotThrowAnyException();
        assertThatCode(() -> guardWith(null, null, "local", "test").check()).doesNotThrowAnyException();
        assertThatThrownBy(() -> guardWith(null, null, "dev").check()).isInstanceOf(IllegalStateException.class).hasMessageContaining("기본값");
        assertThatThrownBy(() -> guardWith(null, null, "prod").check()).isInstanceOf(IllegalStateException.class).hasMessageContaining("기본값");
        // 프로파일을 하나도 켜지 않아도 local 이 아니다
        assertThatThrownBy(() -> guardWith(null, null).check()).isInstanceOf(IllegalStateException.class).hasMessageContaining("기본값");
        // 둘 가운데 하나만 기본값이어도 거부한다
        assertThatThrownBy(() -> guardWith("test-internal-key-not-the-default", null, "dev").check()).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("기본값");
        assertThatThrownBy(() -> guardWith(null, KEY, "dev").check()).isInstanceOf(IllegalStateException.class).hasMessageContaining("기본값");
    }

    /** 내부 키는 local 이 아니면 16바이트 이상이어야 한다. */
    @Test
    void shortInternalKeyStartsOnlyOnLocal() {
        assertThatCode(() -> guardWith("short", KEY, "local").check()).doesNotThrowAnyException();
        assertThatThrownBy(() -> guardWith("short", KEY, "dev").check()).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("INTERNAL_API_KEY").hasMessageContaining("16");
        assertThatThrownBy(() -> guardWith("short", KEY, "prod").check()).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("INTERNAL_API_KEY");
        assertThatCode(() -> guardWith("0123456789abcdef", KEY, "dev").check()).doesNotThrowAnyException();
    }
}
