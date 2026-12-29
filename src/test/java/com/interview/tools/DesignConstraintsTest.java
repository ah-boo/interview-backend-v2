package com.interview.tools;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import com.interview.support.ApiTestSupport;
import com.interview.support.DesignConstraintsOnH2;

/**
 * 새 DB 설계의 제약 · 인덱스(db/oracle/design-constraints.sql)가 최신인지, 그리고 테스트 DB(H2)에 실제로 걸려 있는지 본다.
 * 테스트 전체가 이 제약이 걸린 DB 에서 돈다(support.DesignConstraintsOnH2). 서버가 설계를 어기는 줄을 쓰면 그 기능의 테스트가 실패한다.
 */
class DesignConstraintsTest extends ApiTestSupport {

    @Autowired
    private DesignConstraintsOnH2 onH2;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void fileIsUpToDate() throws Exception {
        File file = new File(DesignConstraintsGenerator.OUT);
        assertThat(file).as(DesignConstraintsGenerator.OUT + " 이 없습니다. ./gradlew generateDesignConstraints 를 실행하세요.").exists();
        String onDisk = new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8).replace("\r\n", "\n");
        assertThat(onDisk)
                .as("엔티티(schema.sql)나 설계 SQL 이 바뀌었습니다. ./gradlew generateDesignConstraints 를 실행해 " + DesignConstraintsGenerator.OUT + " 을 다시 만드세요.")
                .isEqualTo(DesignConstraintsGenerator.generate(new File(".")).sql);
        String check = new String(Files.readAllBytes(new File(DesignConstraintsGenerator.CHECK_OUT).toPath()), StandardCharsets.UTF_8).replace("\r\n", "\n");
        assertThat(check).as("설계 SQL 의 참조가 바뀌었습니다. ./gradlew generateDesignConstraints 를 실행해 " + DesignConstraintsGenerator.CHECK_OUT + " 을 다시 만드세요.")
                .isEqualTo(DesignConstraintsGenerator.referenceCheck(DesignConstraintsGenerator.generate(new File(".")).references));
    }

    /**
     * 설계의 인덱스와 같은 표 · 같은 칸의 인덱스가 schema.sql 에 다른 이름으로 있으면 안 된다: Oracle 은 같은 칸 목록의 인덱스를 두 번 받지 않아
     * (ORA-01408) design-constraints.sql 이 거기서 멈춘다. H2 는 받아 주므로 테스트 DB 로는 드러나지 않는다.
     * 실패하면 엔티티의 @Index 이름을 설계의 이름으로 바꾸고 schema.sql 을 다시 만든다.
     */
    @Test
    void designIndexesDoNotRepeatAnIndexTheSchemaAlreadyHasUnderAnotherName() throws Exception {
        DesignConstraintsGenerator.Result design = DesignConstraintsGenerator.generate(new File("."));
        assertThat(design.sameColumnsUnderAnotherName).as("엔티티의 인덱스 이름을 설계의 이름으로 맞추세요").isEmpty();
        // 견주는 것이 실제로 돈다: schema.sql 의 인덱스 · 유니크 제약 · 기본 키를 읽었다
        String schema = new String(Files.readAllBytes(new File(DesignConstraintsGenerator.SCHEMA).toPath()), StandardCharsets.UTF_8).toLowerCase();
        assertThat(DesignConstraintsGenerator.indexedColumns(schema))
                .contains(DesignConstraintsGenerator.columnsKey("ITV_NEW_QST_MST", "(RECRT_ID, AGENT_ID, APLCNT_NO)"))
                .contains(DesignConstraintsGenerator.columnsKey("ITV_AGENT_MST", "(AGENT_ID)")).hasSizeGreaterThan(100);
    }

    /** 표와 칸마다 설명이 하나씩 있고, 없는 칸의 설명은 없다(Oracle 은 없는 칸의 COMMENT 에서 멈춘다). */
    @Test
    void everyTableAndColumnHasOneComment() throws Exception {
        List<String> expected = new ArrayList<String>();
        String schema = new String(Files.readAllBytes(new File(DesignConstraintsGenerator.SCHEMA).toPath()), StandardCharsets.UTF_8).replace("\r\n", "\n");
        Matcher table = Pattern.compile("create table (\\w+) \\((.*?)\\n\\s*\\);", Pattern.DOTALL).matcher(schema);
        while (table.find()) {
            expected.add("TABLE " + table.group(1));
            for (String line : table.group(2).trim().split("\n")) {
                String column = line.trim().split(" ")[0];
                if (!"constraint".equals(column)) {
                    expected.add("COLUMN " + table.group(1) + "." + column);
                }
            }
        }
        List<String> actual = new ArrayList<String>();
        for (String comment : DesignConstraintsGenerator.generate(new File(".")).comments) {
            actual.add(comment.substring("COMMENT ON ".length(), comment.indexOf(" IS '")));
        }
        assertThat(expected).hasSizeGreaterThan(500);
        assertThat(actual).containsExactlyInAnyOrderElementsOf(expected);
    }

    @Test
    void checksAndIndexesAreAppliedToTheTestDatabase() throws Exception {
        DesignConstraintsGenerator.Result design = DesignConstraintsGenerator.generate(new File("."));
        assertThat(design.checks).isNotEmpty();
        // 시퀀스 넷을 설계의 설정으로 바꾼다(99,999,999 다음은 1. sequences.sql). H2 도 받는다
        assertThat(design.sequences).hasSize(4).allSatisfy(statement -> assertThat(statement).endsWith(" MINVALUE 1 MAXVALUE 99999999 CYCLE CACHE 20;"));
        assertThat(onH2.applied()).containsAll(design.sequences);
        // 기본값: 모든 표의 삭제 여부('N')를 비롯해 설계에 적힌 것이 모두 나온다(schema.sql 에는 기본값이 없다)
        assertThat(design.defaults).hasSizeGreaterThan(70).contains("ALTER TABLE ITV_PERSONA_MST MODIFY (DEL_YN DEFAULT 'N');");
        // 기본값 · CHECK · 인덱스 · 설명은 H2 에 모두 걸린다. 유니크는 쓰지 않으므로(2026-12-17) 건너뛰는 문장이 없다
        assertThat(onH2.applied()).containsAll(design.defaults).containsAll(design.checks).containsAll(design.indexes)
                .containsAll(design.comments);
        assertThat(onH2.skipped()).isEmpty();
        assertThat(design.sql).doesNotContainIgnoringCase("unique");
        assertThat(onH2.applied().size() + onH2.skipped().size()).isEqualTo(design.statements().size());
    }

    /** 외래 키는 운영 DB 에 걸지 않는다(2026-12-22 결정). 가리키는 관계는 주석으로만 남고, 테스트 DB 에만 걸어 서버가 지키는지 본다. */
    @Test
    void foreignKeysAreOnlyInTheTestDatabase() throws Exception {
        DesignConstraintsGenerator.Result design = DesignConstraintsGenerator.generate(new File("."));
        String schema = new String(Files.readAllBytes(new File(DesignConstraintsGenerator.SCHEMA).toPath()), StandardCharsets.UTF_8);
        for (String sql : new String[] { design.sql, schema }) {
            assertThat(sql).doesNotContainIgnoringCase("foreign key").doesNotContainIgnoringCase("references ");
        }
        assertThat(design.sql).contains("-- 참조(제약 없음): ITV_EXP_QST_DTL(QST_SET_ID) -> ITV_EXP_QST_MST(QST_SET_ID)");
        // 가리키는 칸을 더하거나 빼면 이 수도 고친다(주석을 빠뜨린 것을 알아채려고 정확히 본다)
        assertThat(design.references).hasSize(66);
        assertThat(onH2.references()).hasSize(design.references.size());
    }

    /** 참조 점검 SQL 은 부모 없는 줄이 있는 참조만 보여 준다. 다른 테스트가 부모 없이 넣어 둔 견본이 있을 수 있어 늘어난 만큼만 본다. */
    @Test
    void referenceCheckFindsARowWithoutItsParent() throws Exception {
        String sql = DesignConstraintsGenerator.referenceCheck(DesignConstraintsGenerator.generate(new File(".")).references);
        String season = "ITV_GEN_REQ.RECRT_ID -> ITV_NEW_RECRT_MST.RECRT_ID";
        java.util.Map<String, Integer> before = missing(sql);
        // 끝난 줄(SKIPPED)로 넣는다: 기다리는 줄이면 줄을 꺼내는 곳이 가져간다
        withoutForeignKeys(() -> jdbc.update("INSERT INTO ITV_GEN_REQ (GEN_REQ_ID, RECRT_ID, APLCNT_NO, TRACK, REQ_TYPE, PRIO, REQ_CAUSE, STRT_DT, REQ_STAT, ATMPT_CNT,"
                + " REG_ID, REG_DT, UPD_ID, UPD_DT, DEL_YN) VALUES ('GRQ2026122299999999', 'NRC2026122299999999', 'T-REF', 'NEW_GRAD', 'APPLICANT', 3,"
                + " 'NIGHT', SYSTIMESTAMP, 'SKIPPED', 0, 'E1001', SYSTIMESTAMP, 'E1001', SYSTIMESTAMP, 'N')"));
        try {
            java.util.Map<String, Integer> expected = new java.util.HashMap<String, Integer>(before);
            expected.merge(season, Integer.valueOf(1), Integer::sum);
            assertThat(missing(sql)).isEqualTo(expected);
        } finally {
            jdbc.update("DELETE FROM ITV_GEN_REQ WHERE GEN_REQ_ID = 'GRQ2026122299999999'");
        }
        assertThat(missing(sql)).isEqualTo(before);
    }

    private java.util.Map<String, Integer> missing(String sql) {
        java.util.Map<String, Integer> out = new java.util.HashMap<String, Integer>();
        jdbc.query(sql.substring(sql.indexOf("SELECT REF_NM"), sql.lastIndexOf(';')), rs -> {
            out.put(rs.getString("REF_NM"), Integer.valueOf(rs.getInt("MISS_CNT")));
        });
        return out;
    }
}
