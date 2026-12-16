package com.interview.support;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import com.interview.tools.DesignConstraintsGenerator;
import com.interview.tools.TablePrefixer;

/**
 * 테스트 DB(H2)에 새 DB 설계의 제약 · 인덱스(db/oracle/design-constraints.sql 과 같은 문장)를 건다.
 * 운영 Oracle 에는 이 제약이 걸리므로, 서버가 설계를 어기는 줄을 쓰면 테스트에서 먼저 드러나게 한다
 * (엔티티에는 CHECK · 외래 키가 없어 H2 만으로는 보이지 않는다).
 *
 * 서버가 뜰 때 가장 먼저 건다(견본 · 처음 값을 넣기 전). H2 가 받지 못하는 문장은 건너뛰고 skipped 에 남긴다(지금은 없어야 한다).
 * 테스트 프로파일에서만 뜬다(src/test). DesignConstraintsOnH2Test 가 몇 개가 걸렸는지 본다.
 */
@Component
@Profile("test")
@Order(Ordered.HIGHEST_PRECEDENCE)
public class DesignConstraintsOnH2 implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DesignConstraintsOnH2.class);

    private final JdbcTemplate jdbc;
    private final List<String> applied = Collections.synchronizedList(new ArrayList<String>());
    private final List<String> skipped = Collections.synchronizedList(new ArrayList<String>());

    private final String prefix;

    public DesignConstraintsOnH2(JdbcTemplate jdbc, @Value("${app.db.table-prefix:}") String prefix) {
        this.jdbc = jdbc;
        this.prefix = prefix;
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        for (String original : DesignConstraintsGenerator.generate(new File(".")).statements()) {
            // 표 접두사를 쓰는 테스트(TablePrefixContextTest)에서는 문장의 이름에도 붙인다
            String statement = TablePrefixer.apply(original, prefix);
            String sql = statement.endsWith(";") ? statement.substring(0, statement.length() - 1) : statement;
            // 기본값: Oracle 의 "MODIFY (칸 DEFAULT 값)" 을 H2 의 문장으로 옮긴다
            sql = sql.replaceAll("^ALTER TABLE (\\w+) MODIFY \\((\\w+) DEFAULT (.+)\\)$", "ALTER TABLE $1 ALTER COLUMN $2 SET DEFAULT $3");
            try {
                jdbc.execute(sql);
                applied.add(statement);
            } catch (RuntimeException e) {
                skipped.add(statement);
                log.info("H2 가 받지 못해 건너뛴 설계 제약: {} ({})", statement, String.valueOf(e.getMessage()).split("\n")[0]);
            }
        }
        log.info("테스트 DB 에 설계 제약 {}개를 걸었습니다(건너뜀 {}개).", Integer.valueOf(applied.size()), Integer.valueOf(skipped.size()));
    }

    public List<String> applied() {
        return new ArrayList<String>(applied);
    }

    public List<String> skipped() {
        return new ArrayList<String>(skipped);
    }
}
