package com.interview.tools;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

/**
 * 매퍼 XML 에 적은 칸 이름이 실제로 그 표에 있는지 본다(2026-12-17).
 * 칸 이름이 약어(`APLCNT_NO`, `STRT_DT`)라 추측으로 적기 쉽고, 틀려도 이 조회를 돌리는 테스트가 없으면 잡히지 않는다.
 * - 칸은 늘 대문자로 `별칭.칸` 이라고 적는다. 별칭이 가리키는 표(`${tablePrefix}표 별칭`)에 그 칸이 있어야 한다.
 * - 별칭은 SQL 처럼 괄호 범위로 찾는다: 그 괄호 안에서 먼저, 없으면 바깥 괄호로. 같은 별칭을 하위 조회마다 다른 표에 써도 섞이지 않는다.
 * - `<include>` 는 조각을 끼워 넣은 뒤에 본다(조각의 별칭은 부르는 문장의 것이다).
 * - 어디에도 없는 별칭은 문제다. FROM 안의 SELECT(`) t`)와 WITH 의 별칭만 봐준다(그 칸은 표의 칸이 아니라 검사할 수 없다).
 * - 별칭 없이 적은 대문자 낱말은 SQL 낱말뿐이어야 하고, 별칭 없이 소문자로 적은 칸 이름도 문제다(`AS 이름` 으로 정한 것은 된다).
 * - 뜻이 맞는지는 보지 못한다: 칸을 고르기 전에 `python db/naming/find.py 낱말` 로 설명을 읽는다(skill find-db-column).
 */
class MapperColumnTest {

    /** 별칭 없이 올 수 있는 대문자 낱말. 함수는 뒤에 `(` 가 와서 따로 거른다. 새 낱말이 필요하면 여기에 더한다. */
    private static final Set<String> WORDS = new HashSet<String>(Arrays.asList("SELECT", "FROM", "WHERE", "AND", "OR", "NOT", "AS", "ON", "JOIN",
            "LEFT", "RIGHT", "INNER", "OUTER", "CROSS", "ORDER", "GROUP", "BY", "HAVING", "ASC", "DESC", "NULLS", "FIRST", "LAST", "IS", "NULL", "IN",
            "EXISTS", "BETWEEN", "LIKE", "ESCAPE", "DISTINCT", "ALL", "UNION", "CASE", "WHEN", "THEN", "ELSE", "END", "DUAL", "OFFSET", "ROWS", "ROW",
            "FETCH", "NEXT", "ONLY", "WITH", "OVER", "PARTITION", "FULL", "MINUS", "INTERSECT", "ANY", "SOME", "TIES", "WITHIN", "RANGE", "CURRENT",
            "UNBOUNDED", "PRECEDING", "FOLLOWING", "DATE", "TIMESTAMP", "NUMBER", "YEAR", "MONTH", "DAY"));

    /** `@표 별칭`(`${tablePrefix}` 를 `@` 로 바꾼 뒤). */
    private static final Pattern TABLE_ALIAS = Pattern.compile("@(\\w+)\\s+(?:AS\\s+)?([A-Za-z]\\w*)");
    /** FROM 안의 SELECT 의 별칭 `) t`. Oracle 은 표 별칭에 AS 를 쓰지 않으므로 `) AS 이름` 은 칸 별칭이다. */
    private static final Pattern DERIVED_ALIAS = Pattern.compile("\\)\\s+([A-Za-z]\\w*)");
    private static final Pattern WITH_NAME = Pattern.compile("(?:\\bWITH|,)\\s+([A-Za-z]\\w*)\\s+AS\\s*\\(");
    private static final Pattern INCLUDE = Pattern.compile("(?s)<include\\s+refid=\"([^\"]+)\"\\s*(?:/>|>.*?</include>)");
    /** 따옴표 안의 `>` 에서 끊기지 않게 태그를 읽는다(`<if test="a > 0">`). */
    private static final Pattern TAG = Pattern.compile("<(?:\"[^\"]*\"|'[^']*'|[^'\">])+>");
    /** 글자 값과 SQL 주석. 앞에서부터 함께 읽어야 글자 값 안의 `--` 나 주석 안의 작은따옴표에 속지 않는다. */
    private static final Pattern TEXT_OR_COMMENT = Pattern.compile("(?s)'[^']*'|--[^\n]*|/\\*.*?\\*/");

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

    /** 한 문장의 SQL 을 괄호 범위로 나눠 별칭을 찾는다. */
    private static final class Scopes {
        /** 글자마다 어느 괄호 안인가(0 = 맨 바깥). */
        private final int[] scopeAt;
        /** 괄호 → 바로 바깥 괄호(맨 바깥은 -1). */
        private final List<Integer> parents = new ArrayList<Integer>();
        /** 괄호마다: 별칭 → 표들. 빈 집합은 표가 아닌 것(FROM 안의 SELECT, WITH)의 별칭이다. */
        private final List<Map<String, Set<String>>> aliases = new ArrayList<Map<String, Set<String>>>();

        Scopes(String sql) {
            scopeAt = new int[sql.length()];
            open(-1);
            int now = 0;
            for (int i = 0; i < sql.length(); i++) {
                if (sql.charAt(i) == ')' && parents.get(now) >= 0) {
                    now = parents.get(now);
                }
                scopeAt[i] = now;
                if (sql.charAt(i) == '(') {
                    now = open(now);
                }
            }
            Matcher table = TABLE_ALIAS.matcher(sql);
            while (table.find()) {
                put(table.start(), table.group(2)).add(table.group(1));
            }
            Matcher derived = DERIVED_ALIAS.matcher(sql);
            while (derived.find()) {
                put(derived.start(), derived.group(1));
            }
            Matcher with = WITH_NAME.matcher(sql);
            while (with.find()) {
                put(with.start(), with.group(1));
                Matcher use = Pattern.compile("\\b(?:FROM|JOIN)\\s+" + with.group(1) + "\\s+([A-Za-z]\\w*)").matcher(sql);
                while (use.find()) {
                    put(use.start(), use.group(1));
                }
            }
        }

        private int open(int parent) {
            parents.add(parent);
            aliases.add(new HashMap<String, Set<String>>());
            return parents.size() - 1;
        }

        private Set<String> put(int at, String alias) {
            Map<String, Set<String>> here = aliases.get(scopeAt[at]);
            if (WORDS.contains(alias)) {
                return new TreeSet<String>(); // `@표 WHERE` 처럼 별칭이 없는 것
            }
            if (!here.containsKey(alias)) {
                here.put(alias, new TreeSet<String>());
            }
            return here.get(alias);
        }

        /** 그 자리에서 보이는 별칭의 표들. 없는 별칭이면 null. */
        Set<String> find(int at, String alias) {
            for (int scope = scopeAt[at]; scope >= 0; scope = parents.get(scope)) {
                if (aliases.get(scope).containsKey(alias)) {
                    return aliases.get(scope).get(alias);
                }
            }
            return null;
        }
    }

    /** `<include>` 자리에 조각의 글을 끼운다(조각 안의 조각까지). */
    private static String expand(String fileName, String text, Map<String, String> fragments, List<String> problems, int depth) {
        Matcher m = INCLUDE.matcher(text);
        StringBuffer out = new StringBuffer();
        while (m.find()) {
            String fragment = fragments.get(m.group(1));
            if (fragment == null || depth > 10) {
                problems.add(fileName + ": <include refid=\"" + m.group(1) + "\"> 의 조각을 이 파일에서 찾지 못했다");
                fragment = "";
            }
            m.appendReplacement(out, Matcher.quoteReplacement(" " + expand(fileName, fragment, fragments, problems, depth + 1) + " "));
        }
        m.appendTail(out);
        return out.toString();
    }

    private static String plainSql(String xml) {
        String sql = TAG.matcher(xml).replaceAll(" ").replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&");
        Matcher m = TEXT_OR_COMMENT.matcher(sql);
        StringBuffer out = new StringBuffer();
        while (m.find()) {
            m.appendReplacement(out, m.group().startsWith("'") ? "''" : " ");
        }
        m.appendTail(out);
        return out.toString().replaceAll("#\\{[^}]*\\}", "?").replace("${tablePrefix}", "@");
    }

    /** 한 파일의 문제를 모은다. 검사한 `별칭.칸` 수를 돌려준다(조각은 끼워 넣은 곳마다 센다). */
    static int check(String fileName, String xmlText, Map<String, Set<String>> columns, List<String> problems) {
        String xml = xmlText.replaceAll("(?s)<!--.*?-->", "");
        Matcher cdata = Pattern.compile("(?s)<!\\[CDATA\\[(.*?)\\]\\]>").matcher(xml);
        StringBuffer unwrapped = new StringBuffer();
        while (cdata.find()) {
            cdata.appendReplacement(unwrapped, Matcher.quoteReplacement(cdata.group(1).replace("<", "&lt;").replace(">", "&gt;")));
        }
        xml = cdata.appendTail(unwrapped).toString();
        Map<String, String> fragments = new HashMap<String, String>();
        Matcher fragment = Pattern.compile("(?s)<sql\\s+id=\"([^\"]+)\"[^>]*>(.*?)</sql>").matcher(xml);
        while (fragment.find()) {
            fragments.put(fragment.group(1), fragment.group(2));
        }
        Set<String> allColumns = new HashSet<String>();
        for (Set<String> names : columns.values()) {
            allColumns.addAll(names);
        }
        int checked = 0;
        Matcher statement = Pattern.compile("(?s)<(select|insert|update|delete)\\b.*?</\\1>").matcher(xml);
        while (statement.find()) {
            Matcher id = Pattern.compile("\\bid=\"([^\"]+)\"").matcher(statement.group());
            String where = fileName + (id.find() ? "#" + id.group(1) : "") + ": ";
            String sql = plainSql(expand(fileName, statement.group(), fragments, problems, 0));
            checked += checkColumns(where, sql, columns, problems);
            checkBareWords(where, sql, allColumns, problems);
        }
        return checked;
    }

    private static int checkColumns(String where, String sql, Map<String, Set<String>> columns, List<String> problems) {
        Scopes scopes = new Scopes(sql);
        int checked = 0;
        Matcher m = Pattern.compile("(?<![\\w.@}])([A-Za-z]\\w*)\\.(\\w+)\\b(\\s*\\()?").matcher(sql);
        while (m.find()) {
            Set<String> tables = scopes.find(m.start(), m.group(1));
            String name = m.group(1) + "." + m.group(2);
            if (tables == null) {
                if (m.group(3) == null) { // 뒤에 ( 가 오면 패키지의 함수다
                    problems.add(where + name + " 의 별칭 " + m.group(1) + " 이 이 자리에서 보이는 FROM · JOIN 에 없다");
                }
                continue;
            }
            if (tables.isEmpty()) {
                continue; // FROM 안의 SELECT · WITH 의 칸
            }
            checked++;
            boolean found = false;
            boolean otherCase = false;
            for (String table : tables) {
                Set<String> names = columns.containsKey(table) ? columns.get(table) : new TreeSet<String>();
                found = found || names.contains(m.group(2));
                otherCase = otherCase || names.contains(m.group(2).toUpperCase(Locale.ROOT));
            }
            if (!found) {
                problems.add(where + name + (otherCase ? " 은 대문자로 적는다" : " 은 " + tables + " 에 없는 칸이다"));
            }
        }
        return checked;
    }

    private static void checkBareWords(String where, String sql, Set<String> allColumns, List<String> problems) {
        Set<String> named = new HashSet<String>();
        Matcher as = Pattern.compile("\\bAS\\s+([a-z]\\w*)").matcher(sql);
        while (as.find()) {
            named.add(as.group(1));
        }
        Matcher m = Pattern.compile("(?<![\\w.@}{$])([A-Za-z]\\w*)\\b(?!\\s*[(.])").matcher(sql);
        while (m.find()) {
            String word = m.group(1);
            boolean upper = word.equals(word.toUpperCase(Locale.ROOT));
            if (upper ? !WORDS.contains(word) && sql.indexOf("@" + word) < 0 && !isAlias(sql, word)
                    : !named.contains(word) && allColumns.contains(word.toUpperCase(Locale.ROOT)) && !isAlias(sql, word)) {
                problems.add(where + word + " 을 별칭 없이 적었다(칸이면 대문자로 `별칭.칸` 이라고 적고, SQL 낱말이면 MapperColumnTest.WORDS 에 더한다)");
            }
        }
    }

    private static boolean isAlias(String sql, String word) {
        return Pattern.compile("(?:@\\w+|\\))\\s+" + word + "\\b").matcher(sql).find();
    }

    @Test
    void everyColumnInTheMapperXmlExistsInItsTable() throws IOException {
        Map<String, Set<String>> columns = columns();
        List<String> problems = new ArrayList<String>();
        int checked = 0;
        List<Path> files;
        try (Stream<Path> walk = Files.walk(Paths.get("src/main/resources/mapper"))) { // application.yml 의 mapper/**/*.xml 과 같은 범위
            files = walk.filter(path -> path.toString().endsWith(".xml")).sorted().collect(Collectors.toList());
        }
        for (Path file : files) {
            checked += check(file.getFileName().toString(), read(file.toFile()), columns, problems);
        }
        assertThat(files).isNotEmpty();
        assertThat(problems).as("매퍼 XML 의 칸 이름(찾는 법: python db/naming/find.py 낱말)").isEmpty();
        assertThat(checked).isGreaterThan(300);
    }

    /** 검사가 실제로 잡는지: 없는 칸, 다른 표의 칸, 별칭 없는 칸. */
    @Test
    void catchesAWrongColumnAndABareColumn() throws IOException {
        Map<String, Set<String>> columns = columns();
        List<String> problems = new ArrayList<String>();
        String xml = "<mapper><select id=\"x\">SELECT a.APLCNT_NO AS applicant_number, a.APPLICANT_NAME AS name, s.SESS_STAT AS status, DEL_YN, COUNT(a.SRCNG_CHNL)\n"
                + " FROM ${tablePrefix}ITV_EXP_APLCNT_MST a JOIN ${tablePrefix}ITV_EXP_INTV_SCHD s ON s.APLCNT_NO = a.APLCNT_NO\n"
                + " WHERE a.DEL_YN = 'N' AND s.MATCH_STAT = 'MATCHED'</select></mapper>";
        int checked = check("X.xml", xml, columns, problems);
        assertThat(checked).isEqualTo(8);
        assertThat(problems).hasSize(3);
        assertThat(problems.get(0)).contains("a.APPLICANT_NAME");
        assertThat(problems.get(1)).contains("s.SESS_STAT");
        assertThat(problems.get(2)).contains("DEL_YN").contains("별칭 없이");
    }

    private static List<String> problemsOf(String body) throws IOException {
        List<String> problems = new ArrayList<String>();
        check("X.xml", "<mapper>" + body + "</mapper>", columns(), problems);
        return problems;
    }

    /** 소문자로 적은 칸은 별칭이 있어도 없어도 잡는다. `AS` 로 정한 이름을 ORDER BY 에 쓰는 것은 된다. */
    @Test
    void catchesALowercaseColumn() throws IOException {
        assertThat(problemsOf("<select id=\"x\">SELECT a.aplcnt_no AS no FROM ${tablePrefix}ITV_EXP_APLCNT_MST a WHERE del_yn = 'N'</select>"))
                .hasSize(2).anyMatch(p -> p.contains("a.aplcnt_no 은 대문자로")).anyMatch(p -> p.contains("del_yn 을 별칭 없이"));
        assertThat(problemsOf("<select id=\"x\">SELECT a.SRCNG_CHNL AS nm FROM ${tablePrefix}ITV_EXP_APLCNT_MST a ORDER BY nm</select>")).isEmpty();
    }

    /** 잘못 적은 별칭은 잡고, FROM 안의 SELECT 와 WITH 의 별칭은 봐준다. */
    @Test
    void catchesAnUnknownAlias() throws IOException {
        assertThat(problemsOf("<select id=\"x\">SELECT x.NO_SUCH AS a1 FROM ${tablePrefix}ITV_EXP_APLCNT_MST a</select>"))
                .hasSize(1).allMatch(p -> p.contains("별칭 x"));
        assertThat(problemsOf("<select id=\"x\">SELECT t.last_at AS last_at FROM (SELECT MAX(s.STRT_DT) AS last_at"
                + " FROM ${tablePrefix}ITV_EXP_INTV_SCHD s) t</select>")).isEmpty();
        assertThat(problemsOf("<select id=\"x\">WITH w AS (SELECT s.STRT_DT AS st FROM ${tablePrefix}ITV_EXP_INTV_SCHD s)"
                + " SELECT c.st AS st FROM w c</select>")).isEmpty();
    }

    /** 같은 별칭을 하위 조회마다 다른 표에 써도 그 괄호의 표로만 본다. 바깥 별칭은 안에서 보이고, 안의 별칭은 밖에서 보이지 않는다. */
    @Test
    void readsAnAliasInItsOwnParentheses() throws IOException {
        String two = "<select id=\"x\">SELECT (SELECT COUNT(x.%s) FROM ${tablePrefix}ITV_EXP_APLCNT_MST x) AS c1,"
                + " (SELECT COUNT(x.MATCH_STAT) FROM ${tablePrefix}ITV_EXP_INTV_SCHD x) AS c2 FROM DUAL</select>";
        assertThat(problemsOf(String.format(two, "SRCNG_CHNL"))).isEmpty();
        assertThat(problemsOf(String.format(two, "MATCH_STAT"))).hasSize(1).allMatch(p -> p.contains("x.MATCH_STAT"));
        assertThat(problemsOf("<select id=\"x\">SELECT a.SRCNG_CHNL AS name FROM ${tablePrefix}ITV_EXP_APLCNT_MST a WHERE s.DEL_YN = 'N' AND EXISTS"
                + " (SELECT 1 FROM ${tablePrefix}ITV_EXP_INTV_SCHD s WHERE s.APLCNT_NO = a.APLCNT_NO)</select>"))
                .hasSize(1).allMatch(p -> p.contains("s.DEL_YN"));
    }

    /** 조각은 부르는 문장의 별칭으로 본다. CDATA 안도 본다. 주석과 글자 값은 보지 않는다. */
    @Test
    void readsFragmentsAndCdata() throws IOException {
        String fragment = "<sql id=\"f\">a.MATCH_STAT = 'MATCHED'</sql>";
        assertThat(problemsOf(fragment + "<select id=\"x\">SELECT a.DEL_YN AS d FROM ${tablePrefix}ITV_EXP_INTV_SCHD a WHERE <include refid=\"f\"/></select>")).isEmpty();
        assertThat(problemsOf(fragment + "<select id=\"y\">SELECT a.DEL_YN AS d FROM ${tablePrefix}ITV_EXP_APLCNT_MST a WHERE <include refid=\"f\"/></select>"))
                .hasSize(1).allMatch(p -> p.contains("#y") && p.contains("a.MATCH_STAT"));
        assertThat(problemsOf("<select id=\"x\">SELECT a.SRCNG_CHNL AS n FROM ${tablePrefix}ITV_EXP_APLCNT_MST a"
                + " WHERE <![CDATA[ a.NO_SUCH < 5 ]]> AND a.SRCNG_CHNL = 'it -- X.Y' /* DON'T */ <if test=\"n > 0\">AND a.DEL_YN = 'N'</if></select>"))
                .hasSize(1).allMatch(p -> p.contains("a.NO_SUCH"));
    }

    /** 자주 쓸 SQL 낱말은 막지 않는다. 허용 낱말이 칸 이름과 겹치면 그 칸을 별칭 없이 적어도 못 잡으므로 겹치지 않아야 한다. */
    @Test
    void allowsOrdinarySql() throws IOException {
        assertThat(problemsOf("<select id=\"x\">SELECT a.SRCNG_CHNL AS name, CAST(a.APLCNT_NO AS NUMBER) AS no, EXTRACT(YEAR FROM a.REG_DT) AS y,"
                + " SUM(1) OVER (PARTITION BY a.SRCNG_CHNL ORDER BY a.REG_DT ROWS BETWEEN UNBOUNDED PRECEDING AND CURRENT ROW) AS total"
                + " FROM ${tablePrefix}ITV_EXP_APLCNT_MST a FULL OUTER JOIN ${tablePrefix}ITV_EXP_INTV_SCHD s ON s.APLCNT_NO = a.APLCNT_NO"
                + " WHERE a.REG_DT &gt;= DATE '2026-01-01' MINUS SELECT b.SRCNG_CHNL, 1, 1, 1 FROM ${tablePrefix}ITV_EXP_APLCNT_MST b</select>")).isEmpty();
        for (Set<String> names : columns().values()) {
            assertThat(names).doesNotContainAnyElementsOf(WORDS);
        }
    }
}
