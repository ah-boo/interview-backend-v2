package com.interview.experienced;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.sql.Types;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

/**
 * 채용 시스템의 뷰를 읽는 구현(app.experienced.source=view. 2026-12-09)이 견본(FakeExperiencedSource)과 같은 줄을 주는지 본다.
 * 같은 줄이면 그 뒤의 저장(ExpImporter)은 견본으로 본 것과 같다.
 * 채용 시스템의 DB 는 메모리 H2 하나로 흉내 낸다(우리 테스트 DB 와 다른 DB 다). 견본의 줄을 지어낸 뷰(V_EXP_…)에 넣고, 뷰 전용 연결로 다시 읽는다.
 * 뷰에는 블라인드 칸(성별 · 국적)도 들어 있다. 조회 XML 이 읽지 않는지 본다. 병역은 2026-12-15 부터 읽는다(저장만 한다).
 */
class ViewExperiencedSourceTest {

    private static final String URL = "jdbc:h2:mem:recruit-view-test;MODE=Oracle;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1";
    private static final List<String> BLIND = Arrays.asList("gender", "nationality"); // 병역은 2026-12-15 부터 읽는다(저장만 한다)
    /** 종류 → 지어낸 뷰 이름(설정의 기본값). */
    private static final Map<String, String> VIEWS = new LinkedHashMap<String, String>();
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

    private static Map<String, List<ObjectNode>> sample;
    private static ExperiencedViewDb db;

    @BeforeAll
    static void fillTheViews() throws Exception {
        sample = new FakeExperiencedSource(new ExperiencedProperties()).fetch();
        try (Connection c = DriverManager.getConnection(URL, "recruit", "")) {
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
        }
        db = new ExperiencedViewDb(props());
    }

    @AfterAll
    static void close() throws Exception {
        if (db != null) {
            db.close();
        }
        try (Connection c = DriverManager.getConnection(URL, "recruit", "")) {
            execute(c, "DROP ALL OBJECTS");
        }
    }

    private static ExperiencedProperties props() {
        ExperiencedProperties props = new ExperiencedProperties();
        props.setSource("view");
        props.getView().setUrl(URL);
        props.getView().setUsername("recruit");
        // 스키마를 붙인 이름도 된다
        props.getView().getNames().setEducation("PUBLIC.V_EXP_EDUCATION");
        props.getAttachmentApi().setBaseUrl("http://recruit.test");
        return props;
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

    private static void execute(Connection c, String sql) throws Exception {
        try (Statement s = c.createStatement()) {
            s.execute(sql);
        }
    }

    /** 줄 하나를 견줄 글자로: 칸 이름 순으로, 빈 값과 NULL 은 같게 본다(Oracle 에서 빈 글자는 NULL 이다). 블라인드 칸은 뺀다. */
    private static String canonical(JsonNode row, boolean dropBlind) {
        Map<String, String> sorted = new TreeMap<String, String>();
        for (Iterator<Map.Entry<String, JsonNode>> it = row.fields(); it.hasNext();) {
            Map.Entry<String, JsonNode> e = it.next();
            if (dropBlind && BLIND.contains(e.getKey())) {
                continue;
            }
            if (e.getValue().isArray()) {
                List<String> items = new ArrayList<String>();
                for (JsonNode item : e.getValue()) {
                    items.add(canonical(item, dropBlind));
                }
                Collections.sort(items);
                sorted.put(e.getKey(), items.toString());
            } else {
                sorted.put(e.getKey(), ExpStore.s(row, e.getKey()));
            }
        }
        return sorted.toString();
    }

    private static List<String> canonical(List<ObjectNode> rows, boolean dropBlind) {
        List<String> out = new ArrayList<String>();
        for (ObjectNode r : rows) {
            out.add(canonical(r, dropBlind));
        }
        Collections.sort(out);
        return out;
    }

    private static ViewExperiencedSource source(RestTemplate template) {
        return new ViewExperiencedSource(db, new ExperiencedFileApiClient(props().getAttachmentApi(), template));
    }

    /** 지원자 정보(기준일이 아주 옛날부터)와 면접 일정(아주 옛날부터)을 한데 모은다: 견본 전부와 견줄 때 쓴다. */
    private static Map<String, List<ObjectNode>> fetchAll() {
        ViewExperiencedSource source = source(new RestTemplate());
        Map<String, List<ObjectNode>> out = new java.util.LinkedHashMap<String, List<ObjectNode>>(
                source.fetchApplicants(java.time.LocalDateTime.of(2000, 1, 1, 0, 0)));
        out.put(ExpKinds.INTERVIEW, source.fetchInterviews(java.time.LocalDate.of(2000, 1, 1)));
        return out;
    }

    /** 기준일(수정일이 있으면 수정일, 없으면 등록일)이 since 이거나 그 뒤인 지원자와 그 지원자의 줄만 읽는다(2026-12-17). */
    @Test
    void onlyApplicantsChangedSinceAreRead() {
        List<ObjectNode> all = sample.get(ExpKinds.APPLICANT);
        // 견본의 기준일은 지원자마다 1분씩 늦다: 열째 지원자의 기준일부터 읽으면 열째부터 끝까지 온다
        java.time.LocalDateTime since = ExpRows.dateTime(all.get(9).get("source_updated_at").asText());
        Map<String, List<ObjectNode>> fetched = source(new RestTemplate()).fetchApplicants(since);
        assertThat(fetched.containsKey(ExpKinds.INTERVIEW)).isFalse();
        assertThat(fetched.get(ExpKinds.APPLICANT)).hasSize(all.size() - 9);
        java.util.Set<String> ids = new java.util.HashSet<String>();
        for (ObjectNode a : fetched.get(ExpKinds.APPLICANT)) {
            ids.add(a.get("applicant_id").asText());
            assertThat(ExpRows.dateTime(a.get("source_updated_at").asText())).isAfterOrEqualTo(since);
        }
        assertThat(ids).contains("EX-2026-0010").doesNotContain("EX-2026-0009");
        for (String kind : new String[] { ExpKinds.EDUCATION, ExpKinds.WORK, ExpKinds.CERT, ExpKinds.MOTIVATION, ExpKinds.ATTACHMENT }) {
            assertThat(fetched.get(kind)).as(kind).isNotEmpty();
            for (ObjectNode r : fetched.get(kind)) {
                assertThat(ids).as(kind).contains(r.get("applicant_id").asText());
            }
        }
        assertThat(source(new RestTemplate()).fetchApplicants(java.time.LocalDateTime.now().plusDays(1)).get(ExpKinds.APPLICANT)).isEmpty();
    }

    /** 면접 일정은 받는 날이거나 그 뒤의 것만 읽고, 면접위원도 그 면접의 것만 붙는다(2026-12-17). */
    @Test
    void onlyInterviewsFromTheGivenDayAreRead() {
        java.time.LocalDate today = com.interview.common.Times.today();
        int expected = 0;
        for (ObjectNode i : sample.get(ExpKinds.INTERVIEW)) {
            expected += i.get("interview_date").asText().compareTo(today.toString()) >= 0 ? 1 : 0;
        }
        List<ObjectNode> fetched = source(new RestTemplate()).fetchInterviews(today);
        assertThat(expected).isGreaterThan(0).isLessThan(sample.get(ExpKinds.INTERVIEW).size());
        assertThat(fetched).hasSize(expected);
        for (ObjectNode i : fetched) {
            assertThat(i.get("interview_date").asText().compareTo(today.toString())).isGreaterThanOrEqualTo(0);
            assertThat(i.get("interviewers").isArray()).isTrue();
        }
    }

    @Test
    void theViewsGiveTheSameRowsAsTheSample() {
        Map<String, List<ObjectNode>> fetched = fetchAll();
        // 아홉 종류가 모두 오고, 종류마다 견본과 같은 줄이다(견본에서 블라인드 칸만 뺀 것)
        assertThat(fetched.keySet()).containsExactlyInAnyOrderElementsOf(sample.keySet());
        for (String[] kind : ExpKinds.TABLES) {
            assertThat(sample.get(kind[0])).as(kind[1]).isNotEmpty();
            assertThat(canonical(fetched.get(kind[0]), false)).as(kind[1]).isEqualTo(canonical(sample.get(kind[0]), true));
        }
        assertThat(fetched.get(ExpKinds.APPLICANT)).hasSize(24);
    }

    @Test
    void blindColumnsAreNotRead() {
        // 뷰에는 블라인드 칸이 있다(견본이 일부러 넣어 준다). 읽어 온 줄에는 그 칸이 없다
        assertThat(sample.get(ExpKinds.APPLICANT).get(0).has("gender")).isTrue();
        for (List<ObjectNode> rows : fetchAll().values()) {
            for (ObjectNode r : rows) {
                for (String blind : BLIND) {
                    assertThat(r.has(blind)).as(blind).isFalse();
                }
            }
        }
    }

    @Test
    void valuesComeInTheShapeTheImporterReads() {
        Map<String, List<ObjectNode>> fetched = fetchAll();
        // 칸 이름은 소문자, 숫자는 숫자
        ObjectNode file = fetched.get(ExpKinds.ATTACHMENT).get(0);
        assertThat(file.get("seq").isNumber()).isTrue();
        assertThat(file.get("file_size").isNumber()).isTrue();
        assertThat(file.get("file_key").asText()).isEqualTo("EX-2026-0001/1");
        // DATE 칸은 YYYY-MM-DD 로 온다. 재직 중이면 퇴사일은 NULL 이다
        boolean employed = false;
        for (ObjectNode w : fetched.get(ExpKinds.WORK)) {
            assertThat(w.get("join_date").asText()).matches("\\d{4}-\\d{2}-\\d{2}");
            if ("Y".equals(w.get("is_employed").asText())) {
                employed = true;
                assertThat(w.get("leave_date").isNull()).isTrue();
            }
            // CLOB 칸은 글자로 온다
            assertThat(w.get("responsibilities").isTextual()).isTrue();
            assertThat(w.get("responsibilities").asText()).isNotEmpty();
        }
        assertThat(employed).isTrue();
        // 학력은 지원자 · 순번 순으로 온다
        List<ObjectNode> educations = fetched.get(ExpKinds.EDUCATION);
        for (int i = 1; i < educations.size(); i++) {
            String before = educations.get(i - 1).get("applicant_id").asText() + String.format("%05d", educations.get(i - 1).get("seq").asInt());
            String now = educations.get(i).get("applicant_id").asText() + String.format("%05d", educations.get(i).get("seq").asInt());
            assertThat(now.compareTo(before)).isPositive();
        }
        // 면접 일정에는 그 면접의 면접위원이 들어 있다
        for (ObjectNode i : fetched.get(ExpKinds.INTERVIEW)) {
            assertThat(i.get("interviewers").isArray()).isTrue();
            assertThat(i.get("interviewers")).hasSize(3);
            assertThat(i.get("interviewers").get(0).has("employee_no")).isTrue();
            assertThat(i.get("interviewers").get(0).has("interview_id")).isFalse();
        }
    }

    @Test
    void anInterviewWithoutInterviewersGetsAnEmptyList() {
        ObjectNode interview = com.interview.common.json.Json.object();
        interview.put("interview_id", "IV-X");
        List<ObjectNode> out = ViewExperiencedSource.withInterviewers(Collections.singletonList(interview), new ArrayList<ObjectNode>());
        assertThat(out).hasSize(1);
        assertThat(out.get(0).get("interviewers").isArray()).isTrue();
        assertThat(out.get(0).get("interviewers")).isEmpty();
    }

    @Test
    void theOriginalFileComesFromTheFileApiByItsKey() {
        RestTemplate template = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(template).build();
        // 파일 키는 주소에 넣을 때 인코딩된다(키 안의 `/` 는 %2F)
        server.expect(requestTo("http://recruit.test/files/EX-2026-0001%2F1"))
                .andRespond(withSuccess("이 력 서".getBytes(StandardCharsets.UTF_8), MediaType.APPLICATION_OCTET_STREAM));
        ExperiencedSource.AttachmentFile file = source(template).openAttachment("EX-2026-0001/1");
        assertThat(file).isNotNull();
        assertThat(new String(file.getBytes(), StandardCharsets.UTF_8)).isEqualTo("이 력 서");
        // 견본의 글은 없다(글자는 추출기가 원본에서 뽑는다)
        assertThat(file.getSampleText()).isNull();
        server.verify();
    }

    @Test
    void missingConnectionSettingsOrBadViewNamesDoNotStart() {
        // 접속 정보가 비었다
        ExperiencedProperties empty = new ExperiencedProperties();
        assertThatThrownBy(() -> new ExperiencedViewDb(empty)).isInstanceOf(IllegalStateException.class).hasMessageContaining("EXP_VIEW_DB_URL");
        // 뷰 이름이 비었거나 이름의 모양이 아니다
        ExperiencedProperties noName = props();
        noName.getView().getNames().setInterview(" ");
        assertThatThrownBy(() -> new ExperiencedViewDb(noName)).isInstanceOf(IllegalStateException.class).hasMessageContaining("interviewView");
        ExperiencedProperties badName = props();
        badName.getView().getNames().setApplicant("V_EXP_APPLICANT a; DROP TABLE x");
        assertThatThrownBy(() -> new ExperiencedViewDb(badName)).isInstanceOf(IllegalStateException.class).hasMessageContaining("applicantView");
        // 조회 XML 이 없다
        ExperiencedProperties noXml = props();
        noXml.getView().setMapperLocation("classpath:recruit-view/none.xml");
        assertThatThrownBy(() -> new ExperiencedViewDb(noXml)).isInstanceOf(IllegalStateException.class).hasMessageContaining("mapper-location");
    }
}
