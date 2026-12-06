package com.interview.tools;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 새 DB 설계(docs/db-v2/20261204/*.sql)에는 있고 db/oracle/schema.sql 에는 없는 제약 · 인덱스를 모아 Oracle 용 SQL 로 만든다.
 *
 * schema.sql 은 JPA 엔티티에서 나오므로 엔티티로 적을 수 없는 것(CHECK, 외래 키, 함수 유니크 인덱스)과 엔티티에 적지 않은 인덱스가 빠져 있다.
 * 운영 스키마는 schema.sql 을 돌린 뒤 이 파일(db/oracle/design-constraints.sql)을 돌려 설계와 같게 맞춘다.
 *
 * 실행: ./gradlew generateDesignConstraints
 * 엔티티(schema.sql)나 설계 SQL 을 바꾸면 다시 실행한다. 안 하면 DesignConstraintsTest 가 실패한다.
 */
public final class DesignConstraintsGenerator {

    static final String DESIGN_DIR = "docs/db-v2/20261204";
    static final String SCHEMA = "db/oracle/schema.sql";
    static final String OUT = "db/oracle/design-constraints.sql";

    /** 설계 파일을 읽는 순서(외래 키가 가리키는 표가 먼저 오게 할 필요는 없다: 표는 schema.sql 이 이미 다 만들었다). */
    private static final List<String> FILES = Arrays.asList("system-db.sql", "persona-db.sql", "agent-db.sql", "new-grad-db.sql",
            "new-grad-schedule-db.sql", "new-grad-generation-db.sql", "experienced-db.sql");

    private static final Pattern CREATE_TABLE = Pattern.compile("^CREATE TABLE (\\w+) \\($");
    private static final Pattern CHECK = Pattern.compile("^\\s+CONSTRAINT (\\w+) CHECK (\\(.*\\)),?$");
    private static final Pattern FOREIGN_KEY = Pattern.compile("^ALTER TABLE (\\w+) ADD CONSTRAINT (\\w+) FOREIGN KEY .*;$");
    private static final Pattern INDEX = Pattern.compile("^CREATE (UNIQUE )?INDEX (\\w+) ON (\\w+) .*;$");

    private DesignConstraintsGenerator() {
    }

    public static void main(String[] args) throws IOException {
        File out = new File(args.length > 0 ? args[0] : OUT);
        Files.write(out.toPath(), generate(new File(".")).sql.getBytes(StandardCharsets.UTF_8));
        System.out.println("설계 제약 SQL 생성: " + out.getAbsolutePath());
    }

    /** 만든 SQL 과 종류별 문장. */
    public static final class Result {
        public final String sql;
        public final List<String> checks = new ArrayList<String>();
        public final List<String> foreignKeys = new ArrayList<String>();
        public final List<String> uniqueIndexes = new ArrayList<String>();
        public final List<String> indexes = new ArrayList<String>();

        Result(String sql) {
            this.sql = sql;
        }

        /** 모든 문장, 파일에 적힌 순서(CHECK → 유니크 인덱스 → 인덱스 → 외래 키). */
        public List<String> statements() {
            List<String> all = new ArrayList<String>(checks);
            all.addAll(uniqueIndexes);
            all.addAll(indexes);
            all.addAll(foreignKeys);
            return all;
        }
    }

    public static Result generate(File projectDir) throws IOException {
        String schema = read(new File(projectDir, SCHEMA)).toLowerCase(Locale.ROOT);
        List<String> checks = new ArrayList<String>();
        List<String> foreignKeys = new ArrayList<String>();
        List<String> uniqueIndexes = new ArrayList<String>();
        List<String> indexes = new ArrayList<String>();
        for (String name : FILES) {
            String table = null;
            for (String line : read(new File(projectDir, DESIGN_DIR + "/" + name)).split("\n")) {
                Matcher create = CREATE_TABLE.matcher(line);
                if (create.matches()) {
                    table = create.group(1);
                    continue;
                }
                if (line.startsWith(");")) {
                    table = null;
                    continue;
                }
                Matcher check = CHECK.matcher(line);
                if (table != null && check.matches()) {
                    if (!inSchema(schema, check.group(1))) {
                        checks.add("ALTER TABLE " + table + " ADD CONSTRAINT " + check.group(1) + " CHECK " + check.group(2) + ";");
                    }
                    continue;
                }
                Matcher fk = FOREIGN_KEY.matcher(line);
                if (fk.matches()) {
                    if (!inSchema(schema, fk.group(2))) {
                        foreignKeys.add(line);
                    }
                    continue;
                }
                Matcher index = INDEX.matcher(line);
                if (index.matches() && !inSchema(schema, index.group(2))) {
                    (index.group(1) != null ? uniqueIndexes : indexes).add(line);
                }
            }
        }
        StringBuilder sql = new StringBuilder();
        sql.append("-- 새 DB 설계(").append(DESIGN_DIR).append("/*.sql)에는 있고 schema.sql 에는 없는 제약 · 인덱스.\n");
        sql.append("-- 이 파일은 자동 생성된다. 직접 고치지 말고 ./gradlew generateDesignConstraints 를 실행한다.\n");
        sql.append("-- 언제: db/oracle/schema.sql 로 표를 만든 다음에 돌린다(표가 비어 있을 때가 가장 안전하다. 줄이 있으면 어긋난 줄 때문에 실패할 수 있다).\n");
        sql.append("-- 왜: schema.sql 은 JPA 엔티티에서 나와 CHECK · 외래 키 · 함수 유니크 인덱스(지우지 않은 줄끼리만 겹치지 않음 등)가 없다.\n");
        sql.append("--     이것들이 없으면 같은 줄이 동시에 두 번 들어가는 것 같은 일을 서버 검사만으로 막아야 한다.\n");
        sql.append("-- 확인: 실제 Oracle 에서는 돌려 보지 못했다. H2 로 옮길 수 있는 것은 DesignConstraintsOnH2Test 가 테스트 전체에 걸어 본다.\n\n");
        section(sql, "CHECK 제약", checks);
        section(sql, "유니크 인덱스(함수 인덱스 포함)", uniqueIndexes);
        section(sql, "인덱스", indexes);
        section(sql, "외래 키", foreignKeys);
        Result result = new Result(sql.toString());
        result.checks.addAll(checks);
        result.foreignKeys.addAll(foreignKeys);
        result.uniqueIndexes.addAll(uniqueIndexes);
        result.indexes.addAll(indexes);
        return result;
    }

    private static void section(StringBuilder sql, String title, List<String> statements) {
        sql.append("-- ").append(title).append(" ").append(statements.size()).append("개\n");
        for (String statement : statements) {
            sql.append(statement).append('\n');
        }
        sql.append('\n');
    }

    /** 그 이름의 제약 · 인덱스가 schema.sql 에 이미 있는가(낱말 단위로 본다). */
    private static boolean inSchema(String schemaLowerCase, String name) {
        return Pattern.compile("\\b" + Pattern.quote(name.toLowerCase(Locale.ROOT)) + "\\b").matcher(schemaLowerCase).find();
    }

    private static String read(File file) throws IOException {
        return new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8).replace("\r\n", "\n");
    }
}
