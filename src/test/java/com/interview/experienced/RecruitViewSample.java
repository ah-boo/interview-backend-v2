package com.interview.experienced;

import java.io.File;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.sql.Types;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.experienced.common.service.ExpKinds;
import com.interview.experienced.common.service.ExperiencedProperties;
import com.interview.experienced.sync.service.FakeExperiencedSource;

/**
 * 채용 시스템의 DB 를 흉내 낸 것: 견본(FakeExperiencedSource)의 줄을 표(T_EXP_…)에 넣고 그 위에 지어낸 뷰(V_EXP_…)를 둔다.
 * - 테스트({@link ViewExperiencedSourceTest})는 메모리 H2 에 만든다.
 * - 로컬에서 뷰 연결(app.experienced.source=view)을 눌러 보려면 파일 H2 로 만든다: `./gradlew makeLocalRecruitDb`
 *   (우리 DB 와 다른 DB 다. 띄우는 법은 docs/experienced-view.md 6장). 지어낸 데이터만 들어간다.
 */
public final class RecruitViewSample {

    private RecruitViewSample() {
    }

    /** 종류 → 지어낸 뷰 이름(설정 app.experienced.view.names 의 기본값). */
    static final Map<String, String> VIEWS = new LinkedHashMap<String, String>();
    static {
        VIEWS.put(ExpKinds.APPLICANT, "V_EXP_APPLICANT");
        VIEWS.put(ExpKinds.EDUCATION, "V_EXP_EDUCATION");
        VIEWS.put(ExpKinds.WORK, "V_EXP_WORK_CAREER");
        VIEWS.put(ExpKinds.RESEARCH, "V_EXP_RESEARCH_CAREER");
        VIEWS.put(ExpKinds.CERT, "V_EXP_LANGUAGE_CERT");
        VIEWS.put(ExpKinds.ACTIVITY, "V_EXP_ACTIVITY");
        VIEWS.put(ExpKinds.MOTIVATION, "V_EXP_MOTIVATION");
        VIEWS.put(ExpKinds.ATTACHMENT, "V_EXP_ATTACHMENT");
        VIEWS.put(ExpKinds.INTERVIEW, "V_EXP_INTERVIEW");
    }

    /** 견본의 줄로 표와 뷰를 만든다. 넣은 견본(종류 → 줄)을 돌려준다. */
    static Map<String, List<ObjectNode>> fill(Connection c) throws Exception {
        Map<String, List<ObjectNode>> sample = new FakeExperiencedSource(new ExperiencedProperties()).fetch();
        for (Map.Entry<String, String> e : VIEWS.entrySet()) {
            List<ObjectNode> rows = new ArrayList<ObjectNode>();
            for (ObjectNode r : sample.get(e.getKey())) {
                ObjectNode copy = r.deepCopy();
                copy.remove("interviewers");
                rows.add(copy);
            }
            // 표를 만들고 그 위에 뷰를 둔다(읽는 쪽은 뷰만 안다)
            String table = "T" + e.getValue().substring(1);
            create(c, table, rows);
            insert(c, table, rows);
            execute(c, "CREATE VIEW " + e.getValue() + " AS SELECT * FROM " + table);
        }
        // 면접위원: 면접 하나에 여러 줄
        List<ObjectNode> members = new ArrayList<ObjectNode>();
        for (ObjectNode i : sample.get(ExpKinds.INTERVIEW)) {
            for (JsonNode v : i.get("interviewers")) {
                ObjectNode m = ((ObjectNode) v).deepCopy();
                m.put("interview_id", i.get("interview_id").asText());
                members.add(m);
            }
        }
        create(c, "T_EXP_INTERVIEWER", members);
        insert(c, "T_EXP_INTERVIEWER", members);
        execute(c, "CREATE VIEW V_EXP_INTERVIEWER AS SELECT * FROM T_EXP_INTERVIEWER");
        return sample;
    }

    /** 칸의 형: 순번 · 크기는 숫자, 근무경력의 날짜는 DATE(Oracle 의 DATE 처럼 시각까지 온다), 긴 글은 CLOB, 나머지는 글자. */
    private static String type(String table, String column) {
        if ("seq".equals(column) || "file_size".equals(column)) {
            return "NUMBER(19)";
        }
        if (("T_EXP_WORK_CAREER".equals(table) && column.endsWith("_date")) || "source_updated_at".equals(column)) {
            return "TIMESTAMP";
        }
        if ("content".equals(column) || "responsibilities".equals(column)) {
            return "CLOB";
        }
        return "VARCHAR2(1000 CHAR)";
    }

    private static Set<String> columns(List<ObjectNode> rows) {
        Set<String> columns = new LinkedHashSet<String>();
        for (ObjectNode r : rows) {
            for (Iterator<String> it = r.fieldNames(); it.hasNext();) {
                columns.add(it.next());
            }
        }
        return columns;
    }

    private static void create(Connection c, String table, List<ObjectNode> rows) throws Exception {
        StringBuilder sql = new StringBuilder("CREATE TABLE " + table + " (");
        String sep = "";
        for (String column : columns(rows)) {
            sql.append(sep).append(column).append(' ').append(type(table, column));
            sep = ", ";
        }
        execute(c, sql.append(')').toString());
    }

    private static void insert(Connection c, String table, List<ObjectNode> rows) throws Exception {
        List<String> columns = new ArrayList<String>(columns(rows));
        String marks = String.join(", ", Collections.nCopies(columns.size(), "?"));
        try (PreparedStatement ps = c.prepareStatement("INSERT INTO " + table + " (" + String.join(", ", columns) + ") VALUES (" + marks + ")")) {
            for (ObjectNode r : rows) {
                for (int i = 0; i < columns.size(); i++) {
                    String column = columns.get(i);
                    JsonNode v = r.get(column);
                    String type = type(table, column);
                    if (v == null || v.isNull()) {
                        ps.setNull(i + 1, Types.NULL);
                    } else if (type.startsWith("NUMBER")) {
                        ps.setLong(i + 1, v.asLong());
                    } else if ("TIMESTAMP".equals(type)) {
                        ps.setTimestamp(i + 1, java.sql.Timestamp.valueOf(v.asText().length() > 10 ? v.asText().replace('T', ' ') : v.asText() + " 00:00:00"));
                    } else {
                        ps.setString(i + 1, v.asText());
                    }
                }
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }

    static void execute(Connection c, String sql) throws Exception {
        try (Statement s = c.createStatement()) {
            s.execute(sql);
        }
    }

    /**
     * 로컬용 채용 시스템 DB(파일 H2)를 새로 만든다. args[0]: DB 파일 경로(확장자 없이. 예: data/recruit-view/recruit).
     * 있던 것은 지우고 오늘 날짜 기준의 견본으로 다시 채운다(면접일 · 기준일이 오늘 기준이라 날이 지나면 다시 만든다).
     */
    public static void main(String[] args) throws Exception {
        File base = new File(args[0]).getAbsoluteFile();
        base.getParentFile().mkdirs();
        String url = "jdbc:h2:file:" + base.getPath().replace('\\', '/') + ";MODE=Oracle;DEFAULT_NULL_ORDERING=HIGH";
        try (Connection c = DriverManager.getConnection(url, "sa", "")) {
            execute(c, "DROP ALL OBJECTS");
            Map<String, List<ObjectNode>> sample = fill(c);
            for (Map.Entry<String, String> e : VIEWS.entrySet()) {
                System.out.println(e.getValue() + " " + sample.get(e.getKey()).size());
            }
        }
        System.out.println("URL " + url + ";AUTO_SERVER=TRUE");
    }
}
