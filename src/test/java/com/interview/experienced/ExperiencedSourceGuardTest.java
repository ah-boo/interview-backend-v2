package com.interview.experienced;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import com.interview.experienced.sync.service.ExperiencedSourceGuard;

/** 경력의 견본 지원자 정보 · 견본 글자 추출은 prod 에서 뜨지 않고, dev 는 경고만, local 은 그대로다(2026-12-06). */
class ExperiencedSourceGuardTest {

    private static ExperiencedSourceGuard guard(String source, String extractor, String... profiles) {
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles(profiles);
        if (source != null) {
            env.setProperty("app.experienced.source", source);
        }
        if (extractor != null) {
            env.setProperty("app.experienced.extractor", extractor);
        }
        return new ExperiencedSourceGuard(env);
    }

    @Test
    void fakeSourceOrExtractorDoesNotStartOnProd() {
        // 설정이 없어도 견본이 뜨므로 막는다
        assertThatThrownBy(() -> guard(null, null, "prod").check()).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("app.experienced.source").hasMessageContaining("app.experienced.extractor");
        // 하나만 견본이어도 막고, 어느 것인지 알려 준다
        assertThatThrownBy(() -> guard("recruit-view", "fake", "prod").check()).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("app.experienced.extractor").hasMessageNotContaining("app.experienced.source");
        assertThatThrownBy(() -> guard("fake", "inhouse", "prod").check()).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("app.experienced.source");
    }

    @Test
    void realSourceAndExtractorStartOnProd() {
        assertThatCode(() -> guard("recruit-view", "inhouse", "prod").check()).doesNotThrowAnyException();
    }

    @Test
    void fakeStartsOnDevAndLocal() {
        assertThatCode(() -> guard(null, null, "dev").check()).doesNotThrowAnyException();
        assertThatCode(() -> guard("fake", "fake", "local").check()).doesNotThrowAnyException();
        assertThatCode(() -> guard(null, null, "local", "test").check()).doesNotThrowAnyException();
    }
}
