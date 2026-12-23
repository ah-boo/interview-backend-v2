package com.interview.tools;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.File;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.Id;
import javax.persistence.Table;

import org.hibernate.annotations.Immutable;
import org.junit.jupiter.api.Test;

import com.interview.common.InhouseTable;
import com.interview.common.SchedulerLockRow;
import com.interview.user.entity.HrDepartment;
import com.interview.user.entity.HrUser;

/**
 * 사내에 이미 있는 표를 흉내 낸 엔티티(@InhouseTable. 2026-12-18 USERS · DEPARTMENT)와 개발 DB 용 스크립트(db/oracle/inhouse/hr-tables.sql)가 맞는지 본다.
 * 이 표들은 schema.sql 과 그 검사에서 빠지므로(OracleSchemaGenerator) 칸 이름 · 길이 · 기본 키는 여기서 본다. 이름이 사내와 한 글자라도 다르면 사내에서 읽지 못한다.
 */
class InhouseTableTest {

    private static final String SCRIPT = "db/oracle/inhouse/hr-tables.sql";
    /** 주기 작업의 잠금 표 SHEDLOCK(2026-12-22. ShedLock 라이브러리의 표. 사내에 이미 있다). */
    private static final String LOCK_SCRIPT = "db/oracle/inhouse/shedlock.sql";
    private static final Pattern TABLE = Pattern.compile("CREATE TABLE (\\w+) \\((.*?)\\n\\);", Pattern.DOTALL);
    private static final Pattern COLUMN = Pattern.compile("^\\s*([A-Z_]+)\\s+(?:VARCHAR2\\((\\d+) BYTE\\)|TIMESTAMP\\(3\\))(\\s+NOT NULL)?,?$");
    private static final Pattern KEY = Pattern.compile("CONSTRAINT PK_(\\w+) PRIMARY KEY \\((\\w+)\\)");

    @Test
    void scriptMatchesTheEntities() throws Exception {
        String sql = read(SCRIPT) + "\n" + read(LOCK_SCRIPT);
        Map<String, String> script = tables(sql);
        Class<?>[] entities = { HrUser.class, HrDepartment.class, SchedulerLockRow.class };
        assertThat(script.keySet()).containsExactlyInAnyOrder("USERS", "DEPARTMENT", "SHEDLOCK");
        for (Class<?> type : entities) {
            assertThat(type.isAnnotationPresent(InhouseTable.class) && type.isAnnotationPresent(Immutable.class) && type.isAnnotationPresent(Entity.class))
                    .as(type.getSimpleName() + " 에 @Entity · @Immutable · @InhouseTable").isTrue();
            String table = type.getAnnotation(Table.class).name();
            assertThat(script).as(SCRIPT + " 에 표 " + table).containsKey(table);
            assertThat(columns(script.get(table))).as(table + " 의 칸 이름 · 길이(엔티티와 스크립트)").isEqualTo(columns(type));
            Matcher key = KEY.matcher(script.get(table));
            assertThat(key.find()).as(table + " 의 기본 키").isTrue();
            assertThat(key.group(1)).isEqualTo(table);
            assertThat(key.group(2)).isEqualTo(idColumn(type));
            assertThat(script.get(table)).contains(idColumn(type) + " ").containsPattern(idColumn(type) + "\\s+VARCHAR2\\(\\d+ BYTE\\)\\s+NOT NULL");
            // 표 · 칸마다 설명이 있다
            assertThat(sql).contains("COMMENT ON TABLE " + table + " IS '");
            for (String column : columns(type).keySet()) {
                assertThat(sql).as(table + "." + column + " 의 설명").contains("COMMENT ON COLUMN " + table + "." + column + " IS '");
            }
        }
    }

    /** 우리가 만드는 표의 스크립트에는 들어가지 않는다. 개발 DB 용 판에는 접두사가 붙는다. */
    @Test
    void stayOutOfOurScriptsAndGetThePrefix() throws Exception {
        for (String ours : new String[] { "db/oracle/schema.sql", "db/oracle/design-constraints.sql", "db/oracle/check-references.sql",
                "db/oracle/reset-app-tables.sql" }) {
            // 칸 설명에 "사내 USERS.EMP_NO" 처럼 적힌 것은 된다. 표를 만들거나 지우거나 가리키는 문장 · 지우기 목록에만 없으면 된다
            String sql = read(ours).toUpperCase();
            for (String table : new String[] { "USERS", "DEPARTMENT", "SHEDLOCK" }) {
                assertThat(sql).as(ours + " 의 " + table).doesNotContainPattern("\\b(TABLE|REFERENCES|INDEX|ON)\\s+" + table + "\\b")
                        .doesNotContain("'" + table + "'");
            }
        }
        assertThat(OracleSchemaGenerator.entityClassNames()).doesNotContain(HrUser.class.getName(), HrDepartment.class.getName(),
                SchedulerLockRow.class.getName());
        String prefixed = TablePrefixer.apply(read(SCRIPT), "DEV_");
        assertThat(prefixed).contains("CREATE TABLE DEV_USERS (", "CREATE TABLE DEV_DEPARTMENT (", "CONSTRAINT DEV_PK_USERS PRIMARY KEY (EMP_NO)",
                "COMMENT ON COLUMN DEV_USERS.EMP_NO IS", "COMMENT ON TABLE DEV_DEPARTMENT IS").doesNotContain("CREATE TABLE USERS");
    }

    /** 잠금 표도 개발 DB 용 판에는 접두사가 붙는다(개발과 운영이 같은 DB 계정을 써서 표를 같이 쓰면 서로의 작업을 건너뛴다). */
    @Test
    void lockTableGetsThePrefix() throws Exception {
        assertThat(TablePrefixer.apply(read(LOCK_SCRIPT), "DEV_")).contains("CREATE TABLE DEV_SHEDLOCK (", "CONSTRAINT DEV_PK_SHEDLOCK PRIMARY KEY (NAME)",
                "COMMENT ON COLUMN DEV_SHEDLOCK.NAME IS", "COMMENT ON TABLE DEV_SHEDLOCK IS").doesNotContain("CREATE TABLE SHEDLOCK");
    }

    private static Map<String, String> tables(String sql) {
        Map<String, String> out = new LinkedHashMap<String, String>();
        Matcher m = TABLE.matcher(sql.replace("\r\n", "\n"));
        while (m.find()) {
            out.put(m.group(1), m.group(2));
        }
        return out;
    }

    /** 칸 이름 → 길이(스크립트). 시각 칸은 0. */
    private static Map<String, Integer> columns(String body) {
        Map<String, Integer> out = new LinkedHashMap<String, Integer>();
        for (String line : body.split("\n")) {
            Matcher m = COLUMN.matcher(line);
            if (m.matches()) {
                out.put(m.group(1), Integer.valueOf(m.group(2) == null ? "0" : m.group(2)));
            }
        }
        return out;
    }

    /** 칸 이름 → 길이(엔티티). 시각 칸은 0. */
    private static Map<String, Integer> columns(Class<?> type) {
        Map<String, Integer> out = new LinkedHashMap<String, Integer>();
        for (Field f : type.getDeclaredFields()) {
            Column c = f.getAnnotation(Column.class);
            if (c != null) {
                out.put(c.name(), Integer.valueOf(f.getType() == String.class ? c.length() : 0));
            }
        }
        return out;
    }

    private static String idColumn(Class<?> type) {
        for (Field f : type.getDeclaredFields()) {
            if (f.isAnnotationPresent(Id.class)) {
                return f.getAnnotation(Column.class).name();
            }
        }
        throw new IllegalStateException("기본 키가 없습니다: " + type);
    }

    private static String read(String path) throws Exception {
        return new String(Files.readAllBytes(new File(path).toPath()), StandardCharsets.UTF_8);
    }
}
