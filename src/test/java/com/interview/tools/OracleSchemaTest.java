package com.interview.tools;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;

import org.hibernate.boot.Metadata;
import org.hibernate.boot.model.relational.Namespace;
import org.hibernate.boot.model.relational.Sequence;
import org.hibernate.boot.registry.StandardServiceRegistry;
import org.hibernate.boot.registry.StandardServiceRegistryBuilder;
import org.hibernate.mapping.Column;
import org.hibernate.mapping.Index;
import org.hibernate.mapping.Table;
import org.hibernate.mapping.UniqueKey;
import org.junit.jupiter.api.Test;

/** Oracle 로 옮길 때 깨지는 것(이름 길이, 예약어, 옛 접두사 IV_)과 schema.sql 의 최신 여부를 검사한다. */
class OracleSchemaTest {

    /**
     * 이름의 최대 길이(Oracle 12.2 부터 128자). 모든 표가 새 DB 설계(`docs/db-v2/`)의 이름 규칙을 따른다: IV_ 접두사 없음.
     * 2026-12-06 에 마지막 IV_ 표를 걷어내 옛 규칙(IV_ 로 시작, 30자)과 새 설계 표 목록을 없앴다.
     */
    private static final int MAX_IDENTIFIER = 128;

    /** 컬럼·테이블 이름으로 쓰면 안 되는 Oracle 예약어(와 문제를 일으키는 키워드). */
    private static final Set<String> RESERVED = new HashSet<String>(Arrays.asList("ACCESS", "ADD", "ALL", "ALTER", "AND",
            "ANY", "AS", "ASC", "AUDIT", "BETWEEN", "BY", "CHAR", "CHECK", "CLUSTER", "COLUMN", "COMMENT", "COMPRESS",
            "CONNECT", "CREATE", "CURRENT", "DATE", "DECIMAL", "DEFAULT", "DELETE", "DESC", "DISTINCT", "DROP", "ELSE",
            "EXCLUSIVE", "EXISTS", "FILE", "FLOAT", "FOR", "FROM", "GRANT", "GROUP", "HAVING", "IDENTIFIED", "IMMEDIATE",
            "IN", "INCREMENT", "INDEX", "INITIAL", "INSERT", "INTEGER", "INTERSECT", "INTO", "IS", "LEVEL", "LIKE", "LOCK",
            "LONG", "MAXEXTENTS", "MINUS", "MLSLABEL", "MODE", "MODIFY", "NOAUDIT", "NOCOMPRESS", "NOT", "NOWAIT", "NULL",
            "NUMBER", "OF", "OFFLINE", "ON", "ONLINE", "OPTION", "OR", "ORDER", "PCTFREE", "PRIOR", "PRIVILEGES", "PUBLIC",
            "RAW", "RENAME", "RESOURCE", "REVOKE", "ROW", "ROWID", "ROWNUM", "ROWS", "SELECT", "SESSION", "SET", "SHARE",
            "SIZE", "SMALLINT", "START", "SUCCESSFUL", "SYNONYM", "SYSDATE", "TABLE", "THEN", "TO", "TRIGGER", "UID",
            "UNION", "UNIQUE", "UPDATE", "USER", "VALIDATE", "VALUES", "VARCHAR", "VARCHAR2", "VIEW", "WHENEVER", "WHERE",
            "WITH", "TYPE", "TIMESTAMP", "VALUE", "KEY", "TEXT"));

    @Test
    void identifiersAreSafeForOracle() {
        StandardServiceRegistry registry = OracleSchemaGenerator.registry();
        try {
            Metadata metadata = OracleSchemaGenerator.metadata(registry);
            List<String> problems = new ArrayList<String>();
            int tableCount = 0;
            for (Table table : metadata.collectTableMappings()) {
                tableCount++;
                String tableName = table.getName().toUpperCase();
                int max = MAX_IDENTIFIER;
                if (tableName.startsWith("IV_")) {
                    problems.add("옛 접두사 IV_ 를 쓴 테이블(새 설계는 접두사가 없다): " + tableName);
                }
                check(problems, "테이블", tableName, max);
                Iterator<Column> columns = table.getColumnIterator();
                while (columns.hasNext()) {
                    Column column = columns.next();
                    check(problems, tableName + " 컬럼", column.getName().toUpperCase(), max);
                    // 한글은 UTF-8 로 3바이트라 1000자를 넘으면 Oracle VARCHAR2 한도(4000바이트)를 넘을 수 있다.
                    if (column.getSqlTypeCode(metadata) == java.sql.Types.VARCHAR && column.getLength() > 1000) {
                        problems.add(tableName + "." + column.getName() + " 길이가 1000 을 넘음(더 길면 @Lob)");
                    }
                }
                Iterator<Index> indexes = table.getIndexIterator();
                while (indexes.hasNext()) {
                    check(problems, tableName + " 인덱스", indexes.next().getName().toUpperCase(), max);
                }
                Iterator<UniqueKey> uniqueKeys = table.getUniqueKeyIterator();
                while (uniqueKeys.hasNext()) {
                    check(problems, tableName + " 유니크", uniqueKeys.next().getName().toUpperCase(), max);
                }
            }
            for (Namespace namespace : metadata.getDatabase().getNamespaces()) {
                for (Sequence sequence : namespace.getSequences()) {
                    String name = sequence.getName().getSequenceName().getText().toUpperCase();
                    check(problems, "시퀀스", name, MAX_IDENTIFIER);
                }
            }
            assertThat(tableCount).isGreaterThan(15);
            assertThat(problems).as("Oracle 에서 문제가 되는 이름").isEmpty();
        } finally {
            StandardServiceRegistryBuilder.destroy(registry);
        }
    }

    @Test
    void schemaFileIsUpToDate() throws Exception {
        File file = new File("db/oracle/schema.sql");
        assertThat(file).as("db/oracle/schema.sql 이 없습니다. ./gradlew generateOracleSchema 를 실행하세요.").exists();
        String onDisk = new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8).replace("\r\n", "\n");
        assertThat(onDisk)
                .as("엔티티가 바뀌었습니다. ./gradlew generateOracleSchema 를 실행해 db/oracle/schema.sql 을 다시 만드세요.")
                .isEqualTo(OracleSchemaGenerator.generate());
    }

    /** 복합 기본 키는 설계의 칸 순서로 적힌다(Hibernate 의 알파벳순이면 앞 칸으로 찾는 조회가 인덱스를 타지 못한다). */
    @Test
    void compositePrimaryKeysFollowTheDesignOrder() throws Exception {
        String schema = OracleSchemaGenerator.generate();
        assertThat(schema).contains("primary key (interview_id, employee_number)").doesNotContain("primary key (employee_number, interview_id)");
        assertThat(schema).contains("primary key (recruitment_id, interview_kind_code, group_code, employee_number)");
    }

    /**
     * 설계의 칸 순서 규칙(2026-12-16 사용자 결정): 기본 키 → 외래 키(지원자 · 면접위원 번호와 섞일 수 있다) → 구분자 → 나머지 → 공통 다섯 칸.
     * 구분자를 어디까지로 볼지는 사람이 정하므로 여기서는 기본 키 · 외래 키 · 공통 칸의 자리만 본다.
     */
    @Test
    void columnsFollowTheAgreedOrder() throws Exception {
        java.util.Map<String, List<String>> keys = DesignConstraintsGenerator.primaryKeys(new File("."));
        java.util.Map<String, Set<String>> foreignKeys = new java.util.HashMap<String, Set<String>>();
        for (String statement : DesignConstraintsGenerator.generate(new File(".")).foreignKeys) {
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("ALTER TABLE (\\w+) .* FOREIGN KEY \\((\\w+)\\)").matcher(statement);
            assertThat(m.find()).isTrue();
            foreignKeys.computeIfAbsent(m.group(1), k -> new HashSet<String>()).add(m.group(2));
        }
        java.util.Map<String, List<String>> tables = DesignConstraintsGenerator.columns(new File("."));
        assertThat(tables).hasSizeGreaterThan(40);
        for (java.util.Map.Entry<String, List<String>> table : tables.entrySet()) {
            List<String> columns = table.getValue();
            List<String> key = keys.get(table.getKey());
            int tail = columns.size() - 5;
            assertThat(columns.subList(0, key.size())).as(table.getKey() + " 의 기본 키는 맨 위").isEqualTo(key);
            assertThat(columns.subList(tail, columns.size())).as(table.getKey() + " 의 공통 칸은 맨 아래")
                    .containsExactly("created_by", "created_at", "updated_by", "updated_at", "is_deleted");
            boolean keysEnded = false;
            for (String column : columns.subList(key.size(), tail)) {
                boolean foreign = foreignKeys.getOrDefault(table.getKey(), new HashSet<String>()).contains(column);
                assertThat(foreign && keysEnded).as(table.getKey() + "." + column + " 은 외래 키라 다른 칸보다 위").isFalse();
                keysEnded = keysEnded || !(foreign || "applicant_number".equals(column) || "employee_number".equals(column));
            }
        }
    }

    /** 사내 DB 를 다시 만들 때 쓰는 지우기 스크립트(db/oracle/reset-app-tables.sql)가 schema.sql 의 표 · 시퀀스를 모두 담는다. */
    @Test
    void resetScriptCoversEverySchemaObject() throws Exception {
        String schema = new String(Files.readAllBytes(new File("db/oracle/schema.sql").toPath()), StandardCharsets.UTF_8);
        String reset = new String(Files.readAllBytes(new File("db/oracle/reset-app-tables.sql").toPath()), StandardCharsets.UTF_8);
        List<String> missing = new ArrayList<String>();
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("create (table|sequence) ([a-z_0-9]+)").matcher(schema);
        while (m.find()) {
            if (!reset.contains("'" + m.group(2).toUpperCase() + "'")) {
                missing.add(m.group(2));
            }
        }
        assertThat(missing).as("db/oracle/reset-app-tables.sql 의 목록에 더하세요").isEmpty();
    }

    private static void check(List<String> problems, String kind, String name, int max) {
        if (name.length() > max) {
            problems.add(kind + " 이름이 " + max + "자를 넘음: " + name);
        }
        if (RESERVED.contains(name)) {
            problems.add(kind + " 이름이 예약어: " + name);
        }
    }
}
