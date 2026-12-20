package com.interview.tools;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

/**
 * 개인정보 칸의 규칙(docs/db-naming-rule.md 2.6절. 2026-12-17 사용자 결정): 사람 이름 · 메일 · 전화번호 · 주민번호 · 계좌번호 · 생일을
 * 저장하는 칸에는 암호문(`_ENC`)과 해시(`_HASH`) 칸을 함께 둔다. 사내에서 암호화를 붙인 뒤 평문 칸을 지워도 통과한다.
 */
class PersonalColumnTest {

    private static final String ENC = "_ENC";
    private static final String HASH = "_HASH";
    /** 두 칸의 형. 모두 300자이고 NULL 을 허용한다(2026-12-17 사용자 결정). */
    private static final String TYPE = "varchar2(300 char)";

    /** `_NM` 으로 끝나지 않는 사람 이름 칸. */
    private static final Set<String> PERSON_NAMES = new HashSet<String>(Arrays.asList("ADVSR"));

    /**
     * 개인정보가 아닌 칸(예외). 모든 검사보다 먼저 본다. 새 칸이 이름 · 설명 때문에 걸렸지만 개인정보가 아니면 여기에 칸 이름 그대로 더한다
     * (예: 메일 발송 여부 MAIL_SEND_YN, 파일 해시 FILE_HASH). 개인정보 칸을 통과시키려고 여기에 넣지 않는다.
     */
    private static final Set<String> NOT_PERSONAL = new HashSet<String>(Arrays.asList("ACT_NM", "AI_MODEL_NM", "APLY_DEPT_NM", "AWD_NM", "BADGE_TONE",
            "CERT_NM", "CMPNY_NM", "COLG_NM", "CRS_NM", "DEPT_NM", "FILE_NM", "GRP_NM", "INTV_TYPE_NM", "ITM_NM", "LAB_NM", "LRG_JOB_NM", "MAJOR_NM", "MID_JOB_NM", "PERM_NM",
            "PERSONA_NM", "PLACE_NM", "QST_TYPE_NM", "RECRT_NM", "SCHL_NM", "SML_JOB_NM", "STT_MODEL_NM"));

    /** 칸 이름의 낱말로 알아보는 개인정보. 약어를 새로 정하기 전이라 흔한 꼴을 모두 적는다. */
    private static final Set<String> PERSONAL_WORDS = new HashSet<String>(Arrays.asList("EMAIL", "MAIL", "TEL", "TELNO", "PHONE", "PHN", "MOBILE",
            "MBL", "HP", "BIRTH", "BRTH", "BIRTHDAY", "BDAY", "RRN", "SSN", "JUMIN", "ACCT", "ACNT", "ACCOUNT", "BANK"));

    /** 칸의 논리명(설명의 첫 마침표 앞)으로 알아보는 개인정보. */
    private static final Pattern PERSONAL_KOREAN = Pattern.compile("메일|전화|휴대폰|핸드폰|연락|주민|계좌|생년월일|생일|성명|이름|지도교수|보낸 주소");

    private static final Pattern COMMENT = Pattern.compile("(?m)^COMMENT ON COLUMN (\\w+)\\.(\\w+) IS '((?:[^']|'')*)'");
    private static final Pattern TABLE = Pattern.compile("create table (\\w+) \\((.*?)\\n\\s*\\);", Pattern.DOTALL);
    private static final Pattern COLUMN = Pattern.compile("^\\s+([A-Z][A-Z0-9_]*) (\\w+(?:\\([^)]*\\))?)(.*?),?$");

    @Test
    void personalColumnsHaveCipherAndHash() throws Exception {
        Map<String, Map<String, String>> tables = schema(read("db/oracle/schema.sql"));
        assertThat(tables).hasSize(53);
        assertThat(problems(tables, logicalNames())).as("docs/db-naming-rule.md 2.6절: 개인정보 칸은 _ENC · _HASH 와 함께 만든다").isEmpty();
        int pairs = 0;
        for (Map<String, String> columns : tables.values()) {
            for (String column : columns.keySet()) {
                pairs += column.endsWith(ENC) ? 1 : 0;
            }
        }
        assertThat(pairs).as("2026-12-17 에 만든 칸 여덟 쌍").isGreaterThanOrEqualTo(8);
    }

    @Test
    void findsMissingPairs() {
        assertThat(check("NM")).hasSize(2);
        assertThat(check("NM", "NM_ENC")).hasSize(1);
        assertThat(check("NM", "NM_ENC", "NM_HASH")).isEmpty();
        assertThat(check("NM_ENC", "NM_HASH")).as("평문 칸을 지운 뒤").isEmpty();
        assertThat(check("NM_ENC")).as("짝이 없는 암호문").hasSize(1);
        assertThat(check("NM_HASH")).as("짝이 없는 해시").hasSize(1);
        assertThat(check("MGR_NM")).as("정하지 않은 새 _NM 칸").hasSize(2);
        assertThat(check("CMPNY_NM", "USR_ID", "KNOX_ID", "APLCNT_NO")).isEmpty();
        assertThat(check("APLCNT_TEL_NO")).hasSize(2);
        assertThat(check("BIRTH_DT")).hasSize(2);
    }

    @Test
    void findsPersonalColumnsByKoreanName() {
        for (String logicalName : Arrays.asList("휴대폰 번호", "받는 사람 이름", "비상 연락 번호")) {
            Map<String, String> names = new HashMap<String, String>();
            names.put("ITV_X.CNTCT", logicalName);
            assertThat(problems(table("CNTCT"), names)).as(logicalName).hasSize(2);
        }
    }

    /** 예외에 넣은 칸은 낱말 · 설명으로도 걸리지 않는다. */
    @Test
    void exemptionsComeFirst() {
        Map<String, String> names = new HashMap<String, String>();
        names.put("ITV_X.PERSONA_NM", "페르소나 이름");
        assertThat(problems(table("PERSONA_NM"), names)).isEmpty();
    }

    /** 채우기 전에는 비어 있으므로 NOT NULL 이면 저장이 모두 실패한다. */
    @Test
    void rejectsRequiredOrWrongSizePairs() {
        Map<String, Map<String, String>> tables = table("NM", "NM_ENC", "NM_HASH");
        tables.get("ITV_X").put("NM_ENC", TYPE + " not null");
        tables.get("ITV_X").put("NM_HASH", "varchar2(128 char)");
        assertThat(problems(tables, new HashMap<String, String>())).hasSize(2);
    }

    private static List<String> check(String... columns) {
        return problems(table(columns), new HashMap<String, String>());
    }

    private static Map<String, Map<String, String>> table(String... columns) {
        Map<String, String> types = new LinkedHashMap<String, String>();
        for (String column : columns) {
            types.put(column, TYPE);
        }
        Map<String, Map<String, String>> tables = new LinkedHashMap<String, Map<String, String>>();
        tables.put("ITV_X", types);
        return tables;
    }

    private static List<String> problems(Map<String, Map<String, String>> tables, Map<String, String> logicalNames) {
        List<String> problems = new ArrayList<String>();
        for (Map.Entry<String, Map<String, String>> table : tables.entrySet()) {
            Map<String, String> columns = table.getValue();
            for (String column : columns.keySet()) {
                String name = table.getKey() + "." + column;
                if (NOT_PERSONAL.contains(column)) {
                    continue;
                }
                if (column.endsWith(ENC) || column.endsWith(HASH)) {
                    boolean cipher = column.endsWith(ENC);
                    String base = column.substring(0, column.length() - (cipher ? ENC : HASH).length());
                    String other = base + (cipher ? HASH : ENC);
                    // 평문 칸이 있으면 아래에서 빠진 짝을 적는다(같은 문제를 두 번 적지 않는다)
                    if (!columns.containsKey(base) && !columns.containsKey(other)) {
                        problems.add(name + " 의 짝 " + other + " 이 없다");
                    }
                    String type = columns.get(column).toLowerCase();
                    if (!type.equals(TYPE)) {
                        problems.add(name + " 은 NULL 을 허용하는 " + TYPE + " 다: " + type);
                    }
                    continue;
                }
                if (!personal(column, logicalNames.get(name))) {
                    continue;
                }
                for (String suffix : Arrays.asList(ENC, HASH)) {
                    if (!columns.containsKey(column + suffix)) {
                        problems.add(name + " 은 개인정보 칸인데 " + column + suffix + " 이 없다(개인정보가 아니면 이 테스트의 NOT_PERSONAL 에 더한다)");
                    }
                }
            }
        }
        return problems;
    }

    private static boolean personal(String column, String logicalName) {
        if (PERSON_NAMES.contains(column) || ((column.equals("NM") || column.endsWith("_NM")))) {
            return true;
        }
        for (String word : column.split("_")) {
            if (PERSONAL_WORDS.contains(word)) {
                return true;
            }
        }
        return logicalName != null && PERSONAL_KOREAN.matcher(logicalName).find();
    }

    private static Map<String, Map<String, String>> schema(String sql) {
        Map<String, Map<String, String>> tables = new LinkedHashMap<String, Map<String, String>>();
        Matcher table = TABLE.matcher(sql);
        while (table.find()) {
            Map<String, String> columns = new LinkedHashMap<String, String>();
            for (String line : table.group(2).split("\n")) {
                Matcher column = COLUMN.matcher(line);
                if (column.matches()) {
                    columns.put(column.group(1), column.group(2) + column.group(3));
                }
            }
            tables.put(table.group(1), columns);
        }
        return tables;
    }

    /** "표.칸" → 논리명. 설명은 design-constraints.sql 에 모여 있다. */
    private static Map<String, String> logicalNames() throws Exception {
        Map<String, String> names = new HashMap<String, String>();
        Matcher comment = COMMENT.matcher(read("db/oracle/design-constraints.sql"));
        while (comment.find()) {
            names.put(comment.group(1) + "." + comment.group(2), comment.group(3).split("\\.")[0]);
        }
        assertThat(names).hasSizeGreaterThan(700);
        return names;
    }

    private static String read(String path) throws Exception {
        return new String(Files.readAllBytes(new File(path).toPath()), StandardCharsets.UTF_8).replace("\r\n", "\n");
    }
}
