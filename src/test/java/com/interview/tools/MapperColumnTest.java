package com.interview.tools;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

/**
 * 매퍼 XML 에 적은 칸 이름이 실제로 그 표에 있는지 본다(2026-12-17).
 * 칸 이름이 약어(`APLCNT_NO`, `STRT_DT`)라 추측으로 적기 쉽고, 틀려도 이 조회를 돌리는 테스트가 없으면 잡히지 않는다.
 * - 칸은 늘 `별칭.칸` 으로 적는다. 별칭이 가리키는 표(`${tablePrefix}표 별칭`)에 그 칸이 있어야 한다.
 * - 별칭 없이 적은 대문자 낱말은 SQL 낱말뿐이어야 한다(별칭 없는 칸 이름은 어느 표의 것인지 검사할 수 없다).
 * - 뜻이 맞는지는 보지 못한다: 칸을 고르기 전에 `python db/naming/find.py 낱말` 로 설명을 읽는다(skill find-db-column).
 */
class MapperColumnTest {

    /** 별칭 없이 올 수 있는 대문자 낱말. 함수는 뒤에 `(` 가 와서 따로 거른다. 새 낱말이 필요하면 여기에 더한다. */
    private static final Set<String> WORDS = new HashSet<String>(Arrays.asList("SELECT", "FROM", "WHERE", "AND", "OR", "NOT", "AS", "ON", "JOIN",
            "LEFT", "RIGHT", "INNER", "OUTER", "CROSS", "ORDER", "GROUP", "BY", "HAVING", "ASC", "DESC", "NULLS", "FIRST", "LAST", "IS", "NULL", "IN",
            "EXISTS", "BETWEEN", "LIKE", "ESCAPE", "DISTINCT", "ALL", "UNION", "CASE", "WHEN", "THEN", "ELSE", "END", "DUAL", "OFFSET", "ROWS", "ROW",
            "FETCH", "NEXT", "ONLY", "WITH", "OVER", "PARTITION"));

    private static final Pattern TABLE_ALIAS = Pattern.compile("\\$\\{tablePrefix\\}(\\w+)\\s+(?:AS\\s+)?([a-z]\\w*)");

    private static String read(File file) throws IOException {
        return new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8).replace("\r\n", "\n");
    }

    /** 표 → 칸 이름들(schema.sql). */
    static Map<String, Set<String>> columns() throws IOException {
        Map<String, Set<String>> columns = new HashMap<String, Set<String>>();
        Matcher table = Pattern.compile("(?s)create table (\\w+) \\((.*?)\\n    \\);").matcher(read(new File("db/oracle/schema.sql")));
        while (table.find()) {
            Set<String> names = new TreeSet<String>();
            for (String line : table.group(2).split("\n")) {
                String[] parts = line.trim().split("\\s+");
                if (parts.length > 1 && !"constraint".equals(parts[0])) {
                    names.add(parts[0]);
                }
            }
            columns.put(table.group(1), names);
        }
        return columns;
    }

    private static Map<String, Set<String>> aliases(String sql) {
        Map<String, Set<String>> aliases = new HashMap<String, Set<String>>();
        Matcher m = TABLE_ALIAS.matcher(sql);
        while (m.find()) {
            if (!aliases.containsKey(m.group(2))) {
                aliases.put(m.group(2), new TreeSet<String>());
            }
            aliases.get(m.group(2)).add(m.group(1));
        }
        return aliases;
    }

    /** 한 파일의 문제를 모은다. 검사한 `별칭.칸` 수를 돌려준다. */
    static int check(String fileName, String xmlText, Map<String, Set<String>> columns, List<String> problems) {
        String xml = xmlText.replaceAll("(?s)<!--.*?-->", "");
        // <sql> 조각은 부르는 문장의 별칭을 쓴다. 문장 안에 없는 별칭은 파일 전체에서 찾는다
        Map<String, Set<String>> inFile = aliases(xml);
        int checked = 0;
        for (String statement : xml.split("(?=<(?:select|sql|insert|update|delete)\\b)")) {
            Map<String, Set<String>> local = aliases(statement);
            String body = statement.replaceAll("'[^']*'", "''").replaceAll("#\\{[^}]*\\}", "?").replaceAll("\\$\\{tablePrefix\\}\\w+", "T")
                    .replaceAll("<[^>]+>", " ");
            Matcher qualified = Pattern.compile("\\b([a-z]\\w*)\\.([A-Z][A-Z0-9_]*)\\b").matcher(body);
            while (qualified.find()) {
                Set<String> tables = local.containsKey(qualified.group(1)) ? local.get(qualified.group(1)) : inFile.get(qualified.group(1));
                if (tables == null) {
                    continue; // 표가 아닌 것의 별칭(FROM 안의 SELECT)
                }
                checked++;
                boolean found = false;
                for (String table : tables) {
                    found = found || (columns.containsKey(table) && columns.get(table).contains(qualified.group(2)));
                }
                if (!found) {
                    problems.add(fileName + ": " + qualified.group(1) + "." + qualified.group(2) + " 은 " + tables + " 에 없는 칸이다");
                }
            }
            Matcher bare = Pattern.compile("(?<![\\w.])([A-Z][A-Z0-9_]*)\\b(?!\\s*\\()").matcher(body);
            while (bare.find()) {
                if (!WORDS.contains(bare.group(1)) && !"T".equals(bare.group(1))) {
                    problems.add(fileName + ": " + bare.group(1) + " 을 별칭 없이 적었다(칸은 `별칭.칸` 으로 적는다)");
                }
            }
        }
        return checked;
    }

    @Test
    void everyColumnInTheMapperXmlExistsInItsTable() throws IOException {
        Map<String, Set<String>> columns = columns();
        List<String> problems = new ArrayList<String>();
        int checked = 0;
        File[] folders = new File("src/main/resources/mapper").listFiles();
        assertThat(folders).isNotNull();
        for (File folder : folders) {
            File[] files = folder.listFiles();
            if (files == null) {
                continue;
            }
            for (File file : files) {
                checked += check(file.getName(), read(file), columns, problems);
            }
        }
        assertThat(problems).as("매퍼 XML 의 칸 이름(찾는 법: python db/naming/find.py 낱말)").isEmpty();
        assertThat(checked).isGreaterThan(300);
    }

    /** 검사가 실제로 잡는지: 없는 칸, 다른 표의 칸, 별칭 없는 칸. */
    @Test
    void catchesAWrongColumnAndABareColumn() throws IOException {
        Map<String, Set<String>> columns = columns();
        List<String> problems = new ArrayList<String>();
        String xml = "<mapper><select id=\"x\">SELECT a.APLCNT_NO AS applicant_number, a.APPLICANT_NAME AS name, s.SESS_STAT AS status, DEL_YN, COUNT(a.NM)\n"
                + " FROM ${tablePrefix}ITV_EXP_APLCNT_MST a JOIN ${tablePrefix}ITV_EXP_INTV_SCHD s ON s.APLCNT_NO = a.APLCNT_NO\n"
                + " WHERE a.DEL_YN = 'N' AND s.MATCH_STAT = 'MATCHED'</select></mapper>";
        int checked = check("X.xml", xml, columns, problems);
        assertThat(checked).isEqualTo(8);
        assertThat(problems).hasSize(3);
        assertThat(problems.get(0)).contains("a.APPLICANT_NAME");
        assertThat(problems.get(1)).contains("s.SESS_STAT");
        assertThat(problems.get(2)).contains("DEL_YN").contains("별칭 없이");
    }
}
