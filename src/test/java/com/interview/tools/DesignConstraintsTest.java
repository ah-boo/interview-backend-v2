package com.interview.tools;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.interview.support.ApiTestSupport;
import com.interview.support.DesignConstraintsOnH2;

/**
 * 새 DB 설계의 제약 · 인덱스(db/oracle/design-constraints.sql)가 최신인지, 그리고 테스트 DB(H2)에 실제로 걸려 있는지 본다.
 * 테스트 전체가 이 제약이 걸린 DB 에서 돈다(support.DesignConstraintsOnH2). 서버가 설계를 어기는 줄을 쓰면 그 기능의 테스트가 실패한다.
 */
class DesignConstraintsTest extends ApiTestSupport {

    @Autowired
    private DesignConstraintsOnH2 onH2;

    @Test
    void fileIsUpToDate() throws Exception {
        File file = new File(DesignConstraintsGenerator.OUT);
        assertThat(file).as(DesignConstraintsGenerator.OUT + " 이 없습니다. ./gradlew generateDesignConstraints 를 실행하세요.").exists();
        String onDisk = new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8).replace("\r\n", "\n");
        assertThat(onDisk)
                .as("엔티티(schema.sql)나 설계 SQL 이 바뀌었습니다. ./gradlew generateDesignConstraints 를 실행해 " + DesignConstraintsGenerator.OUT + " 을 다시 만드세요.")
                .isEqualTo(DesignConstraintsGenerator.generate(new File(".")).sql);
    }

    @Test
    void checksForeignKeysAndIndexesAreAppliedToTheTestDatabase() throws Exception {
        DesignConstraintsGenerator.Result design = DesignConstraintsGenerator.generate(new File("."));
        assertThat(design.checks).isNotEmpty();
        assertThat(design.foreignKeys).isNotEmpty();
        // CHECK · 외래 키 · 보통 인덱스는 H2 에 모두 걸린다
        assertThat(onH2.applied()).containsAll(design.checks).containsAll(design.foreignKeys).containsAll(design.indexes);
        // H2 가 받지 못하는 것은 함수 유니크 인덱스뿐이다(CASE WHEN · NVL). 이것은 Oracle 에서만 걸린다: 서버 검사와 잠금으로 지킨다
        assertThat(onH2.skipped()).allSatisfy(statement -> {
            assertThat(statement).startsWith("CREATE UNIQUE INDEX ");
            assertThat(statement.contains("CASE WHEN") || statement.contains("NVL(")).isTrue();
        });
        assertThat(onH2.applied().size() + onH2.skipped().size()).isEqualTo(design.statements().size());
    }
}
