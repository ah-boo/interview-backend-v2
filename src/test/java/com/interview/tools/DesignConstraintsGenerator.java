package com.interview.tools;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 새 DB 설계(docs/db-v2/20261204/*.sql)에는 있고 db/oracle/schema.sql 에는 없는 제약 · 인덱스를 모아 Oracle 용 SQL 로 만든다.
 *
 * schema.sql 은 JPA 엔티티에서 나오므로 엔티티로 적을 수 없는 것(CHECK, 외래 키, 함수 유니크 인덱스)과 엔티티에 적지 않은 인덱스가 빠져 있다.
 * 운영 스키마는 schema.sql 을 돌린 뒤 이 파일(db/oracle/design-constraints.sql)을 돌려 설계와 같게 맞춘다.
 *
 * 표 · 칸 설명(COMMENT ON)도 함께 넣는다(2026-12-16).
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
    /** 설계의 기본값: 표 안의 칸 줄 "칸 형 DEFAULT 값 [NOT NULL]". 값은 글자('N')나 숫자다. */
    private static final Pattern DEFAULT = Pattern.compile("^\\s+(\\w+)\\s+\\w+(?:\\([^)]*\\))?\\s+DEFAULT ('[^']*'|\\d+)(?: NOT NULL)?,?$");
    private static final Pattern FOREIGN_KEY = Pattern.compile("^ALTER TABLE (\\w+) ADD CONSTRAINT (\\w+) FOREIGN KEY .*;$");
    private static final Pattern INDEX = Pattern.compile("^CREATE INDEX (\\w+) ON (\\w+) (\\(.*\\));$");
    /** 설계의 시퀀스 설정(sequences.sql). schema.sql 의 시퀀스는 Hibernate 가 "start with 1 increment by 1" 로만 만든다. */
    static final String SEQUENCES = "sequences.sql";
    private static final Pattern SEQUENCE = Pattern
            .compile("^CREATE SEQUENCE (\\w+) START WITH 1 (MINVALUE \\d+ MAXVALUE \\d+) INCREMENT BY 1 (CYCLE CACHE \\d+);$");
    private static final Pattern PRIMARY_KEY = Pattern.compile("^\\s+CONSTRAINT \\w+ PRIMARY KEY \\((.*)\\),?$");
    /** 설계의 칸 · 표 설명. 한 줄에 하나이고 ';' 로 끝난다. */
    private static final Pattern COMMENT = Pattern.compile("^COMMENT ON (?:TABLE (\\w+)|COLUMN (\\w+)\\.(\\w+)) IS '(?:[^']|'')*';$");
    /** schema.sql 의 인덱스 · 유니크 제약 · 기본 키(Oracle 은 이 셋 모두에 인덱스를 만든다). */
    private static final Pattern SCHEMA_INDEX = Pattern.compile("create (?:unique )?index \\w+ on (\\w+) (\\([^;]*\\));");
    private static final Pattern SCHEMA_UNIQUE = Pattern.compile("alter table (\\w+)\\s+add constraint \\w+ unique (\\([^;]*\\));");
    private static final Pattern SCHEMA_TABLE = Pattern.compile("create table (\\w+) \\((.*?)\\n\\s*\\);", Pattern.DOTALL);
    private static final Pattern SCHEMA_PRIMARY_KEY = Pattern.compile("primary key (\\([^)]*\\))");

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
        /** 칸의 기본값을 거는 문장(ALTER TABLE … MODIFY). schema.sql 은 엔티티에서 나와 기본값이 없다(2026-12-17). */
        public final List<String> defaults = new ArrayList<String>();
        public final List<String> indexes = new ArrayList<String>();
        /** 표 · 칸 설명(COMMENT ON). */
        public final List<String> comments = new ArrayList<String>();
        /** schema.sql 이 만든 시퀀스를 설계의 설정(최댓값 · 순환 · 캐시)으로 바꾸는 문장. */
        public final List<String> sequences = new ArrayList<String>();
        /** 설계의 인덱스 가운데 schema.sql 에 같은 표 · 같은 칸으로 이미 있어(이름만 다르다) 뺀 것. 비어 있어야 한다: 엔티티의 인덱스 이름을 설계 이름으로 맞춘다. */
        public final List<String> sameColumnsUnderAnotherName = new ArrayList<String>();

        Result(String sql) {
            this.sql = sql;
        }

        /** 모든 문장, 파일에 적힌 순서(시퀀스 → 기본값 → CHECK → 인덱스 → 외래 키 → 설명). */
        public List<String> statements() {
            List<String> all = new ArrayList<String>(sequences);
            all.addAll(defaults);
            all.addAll(checks);
            all.addAll(indexes);
            all.addAll(foreignKeys);
            all.addAll(comments);
            return all;
        }
    }

    public static Result generate(File projectDir) throws IOException {
        String schema = read(new File(projectDir, SCHEMA)).toLowerCase(Locale.ROOT);
        List<String> checks = new ArrayList<String>();
        List<String> foreignKeys = new ArrayList<String>();
        List<String> defaults = new ArrayList<String>();
        List<String> indexes = new ArrayList<String>();
        List<String> comments = new ArrayList<String>();
        List<String> sameColumns = new ArrayList<String>();
        Set<String> indexed = indexedColumns(schema);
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
                if (line.startsWith("COMMENT ON")) {
                    if (!COMMENT.matcher(line).matches()) {
                        throw new IllegalStateException(name + " 의 설명 문장이 잘못됐습니다(한 줄로 적고 '; 로 끝낸다): " + line);
                    }
                    comments.add(line);
                    continue;
                }
                if (line.startsWith("CREATE UNIQUE INDEX") || line.matches("^\\s+CONSTRAINT \\w+ UNIQUE .*")) {
                    throw new IllegalStateException(name + " 에 유니크가 있습니다. 이 설계는 유니크를 쓰지 않습니다(2026-12-17 결정. 겹침은 서버가 막는다): " + line);
                }
                Matcher dflt = DEFAULT.matcher(line);
                if (table != null && dflt.matches()) {
                    defaults.add("ALTER TABLE " + table + " MODIFY (" + dflt.group(1) + " DEFAULT " + dflt.group(2) + ");");
                    continue;
                }
                if (table != null && line.contains(" DEFAULT ")) {
                    throw new IllegalStateException(name + " 의 기본값 줄을 읽지 못했습니다(값은 '글자' 나 숫자로 적는다): " + line);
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
                // 이름이 같은데 칸이 다르면 설계의 인덱스가 조용히 빠진다(번호 이름 IX_표_NN 은 겹치기 쉽다). 만들지 않고 멈춘다
                if (index.matches() && inSchema(schema, index.group(1)) && !indexed.contains(columnsKey(index.group(2), index.group(3)))) {
                    throw new IllegalStateException("설계의 인덱스 " + index.group(1) + " 과 같은 이름의 인덱스가 엔티티에 다른 칸으로 있습니다. 번호를 바꾸세요: " + line);
                }
                if (index.matches() && !inSchema(schema, index.group(1))) {
                    // 이름은 달라도 같은 표 · 같은 칸의 인덱스가 이미 있으면 Oracle 이 받지 않는다(ORA-01408). 넣지 않고 따로 알린다
                    if (indexed.contains(columnsKey(index.group(2), index.group(3)))) {
                        sameColumns.add(line);
                    } else {
                        indexes.add(line);
                    }
                }
            }
        }
        // 시퀀스: schema.sql 에 있는 것만, 설계의 설정으로 바꾼다(99,999,999 다음은 1. ID 의 번호가 8자리를 넘지 않게)
        List<String> sequences = new ArrayList<String>();
        for (String line : read(new File(projectDir, DESIGN_DIR + "/" + SEQUENCES)).split("\n")) {
            Matcher sequence = SEQUENCE.matcher(line.trim());
            if (sequence.matches() && schema.contains("create sequence " + sequence.group(1).toLowerCase(Locale.ROOT) + " ")) {
                sequences.add("ALTER SEQUENCE " + sequence.group(1) + " " + sequence.group(2) + " " + sequence.group(3) + ";");
            }
        }
        StringBuilder sql = new StringBuilder();
        sql.append("-- 새 DB 설계(").append(DESIGN_DIR).append("/*.sql)에는 있고 schema.sql 에는 없는 제약 · 인덱스 · 설명.\n");
        sql.append("-- 이 파일은 자동 생성된다. 직접 고치지 말고 ./gradlew generateDesignConstraints 를 실행한다.\n");
        sql.append("-- 언제: db/oracle/schema.sql 로 표를 만든 다음에 돌린다(표가 비어 있을 때가 가장 안전하다. 줄이 있으면 어긋난 줄 때문에 실패할 수 있다).\n");
        sql.append("-- 왜: schema.sql 은 JPA 엔티티에서 나와 기본값 · CHECK · 외래 키가 없다.\n");
        sql.append("--     유니크는 쓰지 않는다(2026-12-17 결정). 같은 줄이 겹쳐 들어가지 않게 하는 것은 서버가 한다.\n");
        sql.append("-- 확인: 실제 Oracle 에서는 돌려 보지 못했다. H2 로 옮길 수 있는 것은 DesignConstraintsOnH2Test 가 테스트 전체에 걸어 본다.\n\n");
        section(sql, "시퀀스 설정(최댓값 · 순환 · 캐시)", sequences);
        section(sql, "칸의 기본값", defaults);
        section(sql, "CHECK 제약", checks);
        section(sql, "인덱스", indexes);
        section(sql, "외래 키", foreignKeys);
        section(sql, "표 · 칸 설명", comments);
        Result result = new Result(sql.toString());
        result.sequences.addAll(sequences);
        result.comments.addAll(comments);
        result.checks.addAll(checks);
        result.foreignKeys.addAll(foreignKeys);
        result.defaults.addAll(defaults);
        result.indexes.addAll(indexes);
        result.sameColumnsUnderAnotherName.addAll(sameColumns);
        return result;
    }

    /** 설계의 기본 키: 표 이름 → 칸 순서(설계에 적은 대문자 그대로). 복합 키의 순서가 곧 인덱스의 순서라 schema.sql 도 이 순서로 적는다(OracleSchemaGenerator). */
    static Map<String, List<String>> primaryKeys(File projectDir) throws IOException {
        Map<String, List<String>> keys = new HashMap<String, List<String>>();
        for (String name : FILES) {
            String table = null;
            for (String line : read(new File(projectDir, DESIGN_DIR + "/" + name)).split("\n")) {
                Matcher create = CREATE_TABLE.matcher(line);
                if (create.matches()) {
                    table = create.group(1);
                    continue;
                }
                Matcher primaryKey = PRIMARY_KEY.matcher(line);
                if (table != null && primaryKey.matches()) {
                    keys.put(table, Arrays.asList(primaryKey.group(1).trim().split("\\s*,\\s*")));
                }
            }
        }
        return keys;
    }

    /** 설계의 칸 순서: 표 이름 → 칸 이름(설계에 적은 대문자 그대로). schema.sql 의 표도 이 순서로 적는다(OracleSchemaGenerator). */
    static Map<String, List<String>> columns(File projectDir) throws IOException {
        Map<String, List<String>> columns = new HashMap<String, List<String>>();
        for (String name : FILES) {
            List<String> current = null;
            for (String line : read(new File(projectDir, DESIGN_DIR + "/" + name)).split("\n")) {
                Matcher create = CREATE_TABLE.matcher(line);
                if (create.matches()) {
                    current = new ArrayList<String>();
                    columns.put(create.group(1), current);
                } else if (line.startsWith(");")) {
                    current = null;
                } else if (current != null && !line.trim().startsWith("CONSTRAINT ")) {
                    current.add(line.trim().split("\\s+")[0]);
                }
            }
        }
        return columns;
    }

    private static void section(StringBuilder sql, String title, List<String> statements) {
        sql.append("-- ").append(title).append(" ").append(statements.size()).append("개\n");
        for (String statement : statements) {
            sql.append(statement).append('\n');
        }
        sql.append('\n');
    }

    /** schema.sql 이 인덱스를 만드는 (표, 칸 목록): 인덱스 · 유니크 제약 · 기본 키. */
    static Set<String> indexedColumns(String schemaLowerCase) {
        Set<String> keys = new HashSet<String>();
        Matcher index = SCHEMA_INDEX.matcher(schemaLowerCase);
        while (index.find()) {
            keys.add(columnsKey(index.group(1), index.group(2)));
        }
        Matcher unique = SCHEMA_UNIQUE.matcher(schemaLowerCase);
        while (unique.find()) {
            keys.add(columnsKey(unique.group(1), unique.group(2)));
        }
        Matcher table = SCHEMA_TABLE.matcher(schemaLowerCase);
        while (table.find()) {
            Matcher primaryKey = SCHEMA_PRIMARY_KEY.matcher(table.group(2));
            if (primaryKey.find()) {
                keys.add(columnsKey(table.group(1), primaryKey.group(1)));
            }
        }
        return keys;
    }

    /** 견줄 때 쓰는 열쇠: 표 이름과 칸 목록을 소문자로, 빈칸 없이. */
    static String columnsKey(String table, String columns) {
        return (table + columns).toLowerCase(Locale.ROOT).replaceAll("\\s+", "");
    }

    /** 그 이름의 제약 · 인덱스가 schema.sql 에 이미 있는가(낱말 단위로 본다). */
    private static boolean inSchema(String schemaLowerCase, String name) {
        return Pattern.compile("\\b" + Pattern.quote(name.toLowerCase(Locale.ROOT)) + "\\b").matcher(schemaLowerCase).find();
    }

    private static String read(File file) throws IOException {
        return new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8).replace("\r\n", "\n");
    }
}
