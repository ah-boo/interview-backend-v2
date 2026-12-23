package com.interview.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import javax.persistence.EntityManager;
import javax.persistence.PersistenceContext;
import javax.persistence.metamodel.EntityType;

import org.junit.jupiter.api.Test;
import org.mybatis.spring.boot.autoconfigure.MybatisAutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigurationPackage;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.JdbcTemplateAutoConfiguration;
import org.springframework.boot.autoconfigure.orm.jpa.HibernateJpaAutoConfiguration;
import org.springframework.boot.autoconfigure.transaction.TransactionAutoConfiguration;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;

import com.interview.experienced.applicant.mapper.ExperiencedApplicantQueryMapper;
import com.interview.experienced.common.mapper.ExperiencedGrantQueryMapper;
import com.interview.experienced.my.mapper.ExperiencedMyQueryMapper;
import com.interview.experienced.schedule.mapper.ExperiencedScheduleQueryMapper;
import com.interview.newgrad.common.mapper.NewGradGrantQueryMapper;
import com.interview.newgrad.my.mapper.NewGradMyQueryMapper;
import com.interview.newgrad.schedule.mapper.NewGradScheduleQueryMapper;
import com.interview.support.DesignConstraintsOnH2;

/**
 * 표 접두사를 넣고 DB 쪽만 띄운다(2026-12-07. 개발 서버의 설정 `app.db.table-prefix=DEV_` 와 같다).
 * 표 · 시퀀스가 모두 접두사를 달고 만들어지고, JPA 와 MyBatis 의 조회가 그 표로 가는지 본다.
 * 서버 전체를 띄우지 않는다: 다른 테스트와 함께 돌 때 서버가 둘이 되면 클래스에 둔 값(`NewGradTypes` 의 코드 읽는 곳 등)이 이쪽 DB 를 보게 된다.
 * 그래서 JPA · MyBatis · 접두사 설정만 올리고, DB 도 따로 쓴다(접두사 없는 표와 섞이지 않게).
 */
@SpringBootTest(classes = TablePrefixContextTest.DbOnly.class, webEnvironment = SpringBootTest.WebEnvironment.NONE)
@ActiveProfiles({ "local", "test" })
@TestPropertySource(properties = {
        "app.db.table-prefix=DEV_",
        "spring.datasource.url=jdbc:h2:mem:interview-prefix;MODE=Oracle;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE" })
class TablePrefixContextTest {

    @Configuration
    @AutoConfigurationPackage(basePackages = "com.interview")
    @ImportAutoConfiguration({ DataSourceAutoConfiguration.class, JdbcTemplateAutoConfiguration.class,
            HibernateJpaAutoConfiguration.class, TransactionAutoConfiguration.class, MybatisAutoConfiguration.class })
    @Import({ TablePrefixConfig.class, DesignConstraintsOnH2.class })
    static class DbOnly {
    }

    @Autowired
    private JdbcTemplate jdbc;
    @PersistenceContext
    private EntityManager entityManager;
    @Autowired
    private DesignConstraintsOnH2 constraints;
    @Autowired
    private ExperiencedApplicantQueryMapper expApplicants;
    @Autowired
    private ExperiencedGrantQueryMapper expGrants;
    @Autowired
    private ExperiencedMyQueryMapper expMine;
    @Autowired
    private ExperiencedScheduleQueryMapper expSchedules;
    @Autowired
    private NewGradGrantQueryMapper newGradGrants;
    @Autowired
    private NewGradMyQueryMapper newGradMine;
    @Autowired
    private NewGradScheduleQueryMapper newGradSchedules;

    @Test
    void everyTableAndSequenceHasThePrefix() {
        List<String> tables = jdbc.queryForList(
                "SELECT table_name FROM information_schema.tables WHERE table_schema = 'PUBLIC'", String.class);
        // 우리 표 55 + 사내 표를 흉내 낸 USERS · DEPARTMENT(2026-12-18. 접두사는 같은 규칙으로 붙는다) + 주기 작업의 잠금 표 SHEDLOCK(2026-12-22)
        assertThat(tables).hasSize(58).allSatisfy(name -> assertThat(name).startsWith("DEV_")).contains("DEV_USERS", "DEV_DEPARTMENT", "DEV_SHEDLOCK");
        List<String> sequences = jdbc.queryForList(
                "SELECT sequence_name FROM information_schema.sequences WHERE sequence_schema = 'PUBLIC'", String.class);
        assertThat(sequences).containsExactlyInAnyOrder("DEV_ITV_NEW_SEQ", "DEV_ITV_EXP_SEQ",
                "DEV_ITV_QST_SEQ", "DEV_ITV_CMN_SEQ");
    }

    /** 엔티티마다 JPA 로 읽어 본다: 모두 접두사 붙은 표로 간다(접두사 없는 표는 이 DB 에 없다). 시퀀스도 접두사 붙은 것에서 번호가 나온다. */
    @Test
    void jpaReadsEveryEntityFromThePrefixedTables() {
        int entities = 0;
        for (EntityType<?> entity : entityManager.getMetamodel().getEntities()) {
            entityManager.createQuery("SELECT COUNT(e) FROM " + entity.getName() + " e", Long.class).getSingleResult();
            entities++;
        }
        assertThat(entities).isEqualTo(58);
        assertThat(jdbc.queryForObject("SELECT DEV_ITV_CMN_SEQ.NEXTVAL FROM DUAL", Long.class)).isPositive();
    }

    /** 설계의 제약 · 인덱스도 접두사 붙은 이름으로 걸린다(스크립트를 만드는 것과 같은 변환이다). */
    @Test
    void designConstraintsApplyWithThePrefix() {
        assertThat(constraints.applied()).hasSizeGreaterThan(250)
                .allSatisfy(statement -> assertThat(statement).contains("DEV_"));
        assertThat(constraints.applied()).anySatisfy(statement -> assertThat(statement).startsWith("ALTER SEQUENCE DEV_ITV_CMN_SEQ "));
    }

    /** 조회 매퍼의 모든 문장이 접두사 붙은 표를 읽는다(접두사가 빠진 표가 있으면 "표가 없다"로 실패한다). */
    @Test
    void everyMapperStatementReadsThePrefixedTables() {
        LocalDateTime now = Times.now();
        LocalDateTime before = now.minusDays(30);
        expApplicants.findApplicants(before);
        expApplicants.findSchedules(before);
        expApplicants.findAttachments(before);
        expGrants.findLastInterviews();
        expMine.findMyInterviews("E1002", before);
        expSchedules.findSchedule(null, null, null, before);
        expSchedules.findSchedule("%kim%", now.minusDays(1), now.plusDays(1), before);
        expSchedules.findEnded(before);
        expSchedules.findInterviewers(Arrays.asList("EIV2026120700000001"));
        expSchedules.countByDay(null, before);
        expSchedules.countByDay("%kim%", before);
        expSchedules.countByKindAndType(before);
        expSchedules.countAll(before);
        expSchedules.countInterviewers(before);
        expSchedules.countApplicants(before, now);
        expSchedules.findUnscheduled();
        newGradGrants.findLastInterviews();
        newGradMine.findMyGroups("E1002");
        newGradMine.findSeats("E1002");
        newGradMine.findMembers("E1002");
        assertThat(newGradSchedules.findApplicants("NGR2026120700000001")).isEmpty();
    }

    /** dev 인데 접두사가 없거나 prod 인데 접두사가 있으면 서버가 뜨지 않는다. 모양이 틀려도 그렇다. */
    @Test
    void profileAndShapeAreChecked() {
        assertThat(TablePrefixConfig.checked("DEV_", Arrays.asList("dev", "ad"))).isEqualTo("DEV_");
        assertThat(TablePrefixConfig.checked("", Arrays.asList("prod"))).isEmpty();
        assertThat(TablePrefixConfig.checked("", Arrays.asList("local", "test"))).isEmpty();
        assertThatThrownBy(() -> TablePrefixConfig.checked("", Arrays.asList("dev"))).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> TablePrefixConfig.checked("DEV_", Arrays.asList("prod"))).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> TablePrefixConfig.checked("DEV", Collections.<String>emptyList())).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> TablePrefixConfig.checked("DEV_; DROP", Collections.<String>emptyList())).isInstanceOf(IllegalStateException.class);
    }
}
