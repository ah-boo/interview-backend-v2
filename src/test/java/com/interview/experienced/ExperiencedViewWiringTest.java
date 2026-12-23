package com.interview.experienced;

import static org.assertj.core.api.Assertions.assertThat;

import javax.sql.DataSource;

import org.apache.ibatis.session.SqlSessionFactory;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

import com.interview.experienced.common.service.ExperiencedProperties;
import com.interview.experienced.sync.service.ExperiencedFileApiClient;
import com.interview.experienced.sync.service.ExperiencedSource;
import com.interview.experienced.sync.service.ExperiencedViewDb;
import com.interview.experienced.sync.service.FakeExperiencedSource;
import com.interview.experienced.sync.service.ViewExperiencedSource;

/**
 * 가져오는 곳을 설정으로 고른다(2026-12-09): source=view 면 뷰를 읽는 구현과 뷰 전용 연결 · 파일 API 가 뜨고, fake(기본)면 견본만 뜬다.
 * 뷰 전용 연결은 스프링 빈(DataSource · SqlSessionFactory)으로 내놓지 않는다. 내놓으면 우리 DB 의 연결 · 조회 매퍼가 스스로 만들어지지 않는다.
 */
class ExperiencedViewWiringTest {

    @Configuration
    @EnableConfigurationProperties
    @Import({ ExperiencedProperties.class, FakeExperiencedSource.class, ViewExperiencedSource.class, ExperiencedViewDb.class,
            ExperiencedFileApiClient.class })
    static class Parts {
    }

    private final ApplicationContextRunner runner = new ApplicationContextRunner().withUserConfiguration(Parts.class);

    @Test
    void theSampleIsTheDefault() {
        runner.run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context.getBean(ExperiencedSource.class)).isInstanceOf(FakeExperiencedSource.class);
            assertThat(context).doesNotHaveBean(ExperiencedViewDb.class);
            assertThat(context).doesNotHaveBean(ExperiencedFileApiClient.class);
        });
    }

    @Test
    void theViewSourceComesUpWithItsOwnConnection() {
        runner.withPropertyValues("app.experienced.source=view", "app.experienced.view.url=jdbc:h2:mem:recruit-view-wiring;MODE=Oracle",
                "app.experienced.view.username=recruit", "app.experienced.view.names.applicant=RECRUIT.V_APPLICANT",
                "app.experienced.attachment-api.base-url=http://recruit.test").run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context.getBean(ExperiencedSource.class)).isInstanceOf(ViewExperiencedSource.class);
                    assertThat(context.getBean(ExperiencedProperties.class).getView().getNames().getApplicant()).isEqualTo("RECRUIT.V_APPLICANT");
                    // 뷰 전용 연결은 빈으로 보이지 않는다
                    assertThat(context).doesNotHaveBean(DataSource.class);
                    assertThat(context).doesNotHaveBean(SqlSessionFactory.class);
                });
    }

    @Test
    void theViewSourceDoesNotStartWithoutItsSettings() {
        // 접속 정보가 없다
        runner.withPropertyValues("app.experienced.source=view", "app.experienced.attachment-api.base-url=http://recruit.test").run(context -> {
            assertThat(context).hasFailed();
            assertThat(context.getStartupFailure()).hasRootCauseInstanceOf(IllegalStateException.class).hasStackTraceContaining("EXP_VIEW_DB_URL");
        });
        // 파일 API 의 주소가 없다
        runner.withPropertyValues("app.experienced.source=view", "app.experienced.view.url=jdbc:h2:mem:recruit-view-wiring;MODE=Oracle",
                "app.experienced.view.username=recruit").run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(context.getStartupFailure()).hasStackTraceContaining("EXP_FILE_API_URL");
                });
    }
}
