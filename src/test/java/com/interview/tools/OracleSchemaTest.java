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

/** Oracle 로 옮길 때 깨지는 것(이름 길이, 예약어, 접두사)과 schema.sql 의 최신 여부를 검사한다. */
class OracleSchemaTest {

    private static final int MAX_IDENTIFIER = 30;

    /**
     * 새 DB 설계(`docs/db-v2/`)로 옮긴 표. 이 표와 그 칸 · 제약 · 시퀀스는 새 설계의 이름 규칙을 따른다:
     * IV_ 접두사 없음, 이름 128자까지(Oracle 12.2 부터). 표를 옮길 때마다 여기에 더한다. 모두 옮기면 위 규칙을 새 규칙으로 바꾼다.
     */
    private static final Set<String> NEW_DESIGN_TABLES = new HashSet<String>(Arrays.asList("PERSONA", "COMMON_CODE_GROUP", "COMMON_CODE",
            "AGENT", "QUESTION_GENERATION_SETTING", "QUESTION_TYPE", "FOLLOW_UP_SETTING", "REPORT_SETTING", "REPORT_ITEM",
            "NEW_GRAD_RECRUITMENT", "NEW_GRAD_APPLICANT", "NEW_GRAD_APPLICANT_BASIC", "NEW_GRAD_APPLICANT_EDUCATION",
            "NEW_GRAD_APPLICANT_COURSE", "NEW_GRAD_APPLICANT_CERTIFICATE", "NEW_GRAD_APPLICANT_AWARD", "NEW_GRAD_APPLICANT_ACTIVITY",
            "NEW_GRAD_APPLICANT_CAREER", "NEW_GRAD_APPLICANT_ESSAY", "NEW_GRAD_INTERVIEWER_GROUP", "NEW_GRAD_APPLICANT_SCHEDULE",
            "NEW_GRAD_INTERVIEWER_SCHEDULE", "NEW_GRAD_PRE_INTERVIEW_REPORT", "NEW_GRAD_QUESTION_SET", "NEW_GRAD_QUESTION",
            "NEW_GRAD_QUESTION_TYPE_JUDGMENT", "EXPERIENCED_APPLICANT", "EXPERIENCED_APPLICANT_EDUCATION",
            "EXPERIENCED_APPLICANT_WORK_CAREER", "EXPERIENCED_APPLICANT_RESEARCH_CAREER", "EXPERIENCED_APPLICANT_LANGUAGE_CERTIFICATE",
            "EXPERIENCED_APPLICANT_ACTIVITY", "EXPERIENCED_APPLICANT_MOTIVATION", "EXPERIENCED_APPLICANT_IMPORT",
            "EXPERIENCED_APPLICANT_IMPORT_RESULT", "EXPERIENCED_APPLICANT_ATTACHMENT", "EXPERIENCED_INTERVIEW_SCHEDULE",
            "EXPERIENCED_INTERVIEW_SCHEDULE_INTERVIEWER", "EXPERIENCED_PRE_INTERVIEW_REPORT",
            "EXPERIENCED_PRE_INTERVIEW_REPORT_ATTACHMENT", "EXPERIENCED_QUESTION_SET", "EXPERIENCED_QUESTION", "EXPERIENCED_QUESTION_TYPE_JUDGMENT", "EXPERIENCED_INTERVIEW_SESSION", "EXPERIENCED_INTERVIEW_UTTERANCE",
            "EXPERIENCED_FOLLOW_UP_RECOMMENDATION", "EXPERIENCED_FOLLOW_UP_ADOPTION", "EXPERIENCED_QUESTION_ASKED_MARK",
            "EXPERIENCED_INTERVIEWER_MEMO", "EXPERIENCED_INTERVIEW_EVALUATION", "EXPERIENCED_INTERVIEW_REPORT", "EXPERIENCED_MAIL_DELIVERY",
            "NEW_GRAD_QUESTION_ASKED_MARK", "PERMISSION", "PERMISSION_ASSIGNMENT", "QUESTION_BANK"));
    private static final int NEW_DESIGN_MAX_IDENTIFIER = 128;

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
                int max = NEW_DESIGN_TABLES.contains(tableName) ? NEW_DESIGN_MAX_IDENTIFIER : MAX_IDENTIFIER;
                if (max == MAX_IDENTIFIER && !tableName.startsWith("IV_")) {
                    problems.add("테이블 접두사 IV_ 없음: " + tableName);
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
                    boolean newDesign = name.endsWith("_SEQUENCE")
                            && NEW_DESIGN_TABLES.contains(name.substring(0, name.length() - "_SEQUENCE".length()));
                    check(problems, "시퀀스", name, newDesign ? NEW_DESIGN_MAX_IDENTIFIER : MAX_IDENTIFIER);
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

    private static void check(List<String> problems, String kind, String name, int max) {
        if (name.length() > max) {
            problems.add(kind + " 이름이 " + max + "자를 넘음: " + name);
        }
        if (RESERVED.contains(name)) {
            problems.add(kind + " 이름이 예약어: " + name);
        }
    }
}
