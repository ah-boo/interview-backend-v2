package com.interview.tools;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

/**
 * 표 접두사(2026-12-07. 개발과 운영이 같은 DB 계정을 써서 개발의 것만 `DEV_` 로 가른다)의 규칙을 본다.
 * - 스크립트: 접두사를 붙인 판에는 접두사 없는 표 · 시퀀스 · 제약 · 인덱스 이름이 남지 않는다.
 * - 매퍼 XML: 표 이름 앞에는 늘 `${tablePrefix}` 가 있다. 엔티티에는 접두사를 적지 않는다.
 */
class TablePrefixTest {

    private static final String PREFIX = "DEV_";

    private static String read(String path) throws IOException {
        return new String(Files.readAllBytes(new File(path).toPath()), StandardCharsets.UTF_8).replace("\r\n", "\n");
    }

    private static Set<String> tables() throws IOException {
        Set<String> names = new TreeSet<String>();
        Matcher m = Pattern.compile("create table (\\w+)").matcher(read("db/oracle/schema.sql"));
        while (m.find()) {
            names.add(m.group(1));
        }
        return names;
    }

    /** 문장에서 이름이 오는 자리의 이름들(설명 COMMENT ON 은 글이 섞여 있어 따로 본다). */
    private static List<String> names(String sql) {
        List<String> names = new ArrayList<String>();
        Matcher m = Pattern.compile("(?i)\\b(?:(?:create|alter|drop)\\s+(?:table|sequence)|(?:unique\\s+)?index|\\bon|references|constraint)\\s+(\\w+)")
                .matcher(sql.replaceAll("(?m)^\\s*--.*$", "").replaceAll("(?m)^COMMENT ON .*$", ""));
        while (m.find()) {
            names.add(m.group(1));
        }
        return names;
    }

    @Test
    void schemaScriptGetsThePrefixOnEveryName() throws IOException {
        String original = read("db/oracle/schema.sql");
        String prefixed = TablePrefixer.apply(original, PREFIX);

        assertThat(names(prefixed)).isNotEmpty().allSatisfy(name -> assertThat(name).startsWith(PREFIX));
        assertThat(names(prefixed)).hasSameSizeAs(names(original));
        // 이름만 바뀐다: 접두사를 떼면 원본과 같다
        assertThat(prefixed.replace(PREFIX, "")).isEqualTo(original);
        for (String table : tables()) {
            assertThat(prefixed).contains("create table " + PREFIX + table + " (");
        }
    }

    @Test
    void designConstraintsGetThePrefixOnEveryName() throws IOException {
        String original = read("db/oracle/design-constraints.sql");
        String prefixed = TablePrefixer.apply(original, PREFIX);

        assertThat(names(prefixed)).isNotEmpty().allSatisfy(name -> assertThat(name).startsWith(PREFIX));
        assertThat(prefixed.replace(PREFIX, "")).isEqualTo(original);
        assertThat(prefixed).contains("ALTER SEQUENCE " + PREFIX + "ITV_CMN_SEQ ");
        // 설명 문장의 표 이름에도 붙는다
        assertThat(prefixed).contains("COMMENT ON TABLE " + PREFIX + "ITV_AGENT_MST IS ").contains("COMMENT ON COLUMN " + PREFIX + "ITV_AGENT_MST.AGENT_ID IS ");
        assertThat(Pattern.compile("(?m)^COMMENT ON (?:TABLE|COLUMN) (?!" + PREFIX + ")").matcher(prefixed).find()).isFalse();
        // 주석 줄은 그대로다
        assertThat(prefixed).contains("-- 새 DB 설계(docs/db-v2/20261204/*.sql)에는 있고 schema.sql 에는 없는 제약 · 인덱스 · 설명.");
    }

    /** 참조 점검은 조회문이라 FROM 뒤의 표에 붙는다(붙지 않으면 개발 DB 를 점검한다면서 운영의 표를 센다). */
    @Test
    void referenceCheckGetsThePrefixOnEveryTable() throws IOException {
        String original = read("db/oracle/check-references.sql");
        String prefixed = TablePrefixer.apply(original, PREFIX);

        Pattern from = Pattern.compile("FROM (\\w+)");
        Matcher m = from.matcher(prefixed.replaceAll("(?m)^--.*$", ""));
        int count = 0;
        while (m.find()) {
            assertThat(m.group(1)).startsWith(PREFIX + "ITV_");
            count++;
        }
        assertThat(count).isGreaterThan(120);
        assertThat(prefixed.replace(PREFIX, "")).isEqualTo(original.replace(PREFIX, ""));
        assertThat(TablePrefixer.apply(prefixed, PREFIX)).isEqualTo(prefixed);
    }

    @Test
    void emptyPrefixChangesNothingAndTwiceIsOnce() throws IOException {
        String original = read("db/oracle/design-constraints.sql");
        assertThat(TablePrefixer.apply(original, "")).isEqualTo(original);
        String once = TablePrefixer.apply(original, PREFIX);
        assertThat(TablePrefixer.apply(once, PREFIX)).isEqualTo(once);
    }

    /** 매퍼 XML 의 표 이름 앞에는 늘 `${tablePrefix}` 가 있다(없으면 개발 서버가 운영의 표를 읽는다). */
    @Test
    void mapperXmlAlwaysWritesThePrefixVariableBeforeATable() throws IOException {
        Set<String> tables = tables();
        List<String> bare = new ArrayList<String>();
        List<String> unknown = new ArrayList<String>();
        int prefixed = 0;
        File[] folders = new File("src/main/resources/mapper").listFiles();
        assertThat(folders).isNotNull();
        for (File folder : folders) {
            File[] files = folder.listFiles();
            if (files == null) {
                continue;
            }
            for (File file : files) {
                String xml = read(file.getPath()).replaceAll("(?s)<!--.*?-->", "");
                Matcher after = Pattern.compile("\\$\\{tablePrefix\\}(\\w*)").matcher(xml);
                while (after.find()) {
                    if (!tables.contains(after.group(1))) {
                        unknown.add(file.getName() + ": " + after.group(1));
                    }
                }
                Matcher m = Pattern.compile("(\\$\\{tablePrefix\\})?\\b(\\w+)\\b").matcher(xml);
                while (m.find()) {
                    if (!tables.contains(m.group(2))) {
                        continue;
                    }
                    if (m.group(1) == null) {
                        bare.add(file.getName() + ": " + m.group(2));
                    } else {
                        prefixed++;
                    }
                }
            }
        }
        assertThat(bare).as("`${tablePrefix}` 없이 적은 표 이름").isEmpty();
        // 접두사 뒤에는 실제로 있는 표만 온다(2026-12-17. 매퍼의 표 이름은 엔티티와 달리 다른 검사에 걸리지 않는다)
        assertThat(unknown).as("schema.sql 에 없는 표 이름").isEmpty();
        assertThat(prefixed).isPositive();
    }

    /** 접두사는 설정에서만 온다: 엔티티의 표 이름과 원본 스크립트에는 적지 않는다. */
    @Test
    void sourceNamesHaveNoEnvironmentPrefix() throws IOException {
        assertThat(tables()).isNotEmpty().allSatisfy(table -> assertThat(table.toUpperCase()).doesNotStartWith(PREFIX));
    }
}
