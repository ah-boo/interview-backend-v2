package com.interview.support;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * 테스트 DB(H2)의 견본 줄을 통째로 복제해 데이터를 불린다(테스트 전용).
 * 목록 조회를 조회 매퍼로 옮길 때 두 가지에 쓴다(계획: 작업 폴더의 mybatis-migration-plan-20261206.md).
 * <ul>
 * <li>재기: 지원자 수천 ~ 수만 명에서 화면이 얼마나 걸리는지(tools.ListScaleProbe).</li>
 * <li>견주기: 지운 줄 · 지난 면접 · 숨긴 지원자가 섞인 넉넉한 견본에서 옛 구현과 새 구현의 응답이 같은지(support.ListParity).</li>
 * </ul>
 * 복제 규칙: 지금 있는 줄마다 사본을 copies 개 만든다. 사본 k 의
 * <ul>
 * <li>지원자 번호 · 일정 번호 · 조 코드 같은 "이름표" 칸은 뒤에 {@code ~k} 를 붙인다.</li>
 * <li>우리 글자 ID(머리글자 3 + 날짜 8 + 번호 8. 예 EIV2026120600000080)는 날짜 자리를 {@code 9} + 사본 번호 7자리로 바꾼다(예 EIV9000000100000080).
 * 같은 머리글자의 ID 는 한 시퀀스에서 나와 끝 번호 8자리가 겹치지 않으므로 사본끼리도 원본과도 겹치지 않는다(원본의 날짜는 9 로 시작하지 않는다).
 * 다른 표를 가리키는 칸도 같은 규칙으로 바뀌어 사본끼리 이어진다.</li>
 * <li>복제하지 않는 표의 ID(에이전트 AGT · 페르소나 PSN · 채용 시즌 NGR)는 그대로 둔다.</li>
 * </ul>
 * 표마다 INSERT … SELECT 한 번이라 빠르다. 복제하는 동안만 외래 키 검사를 끈다(표 순서를 따지지 않으려고. 사본끼리는 이어져 있다).
 */
@Component
@Profile("test")
public class DataMultiplier {

    /** 경력의 표(불러오기 기록 둘은 뺀다: 지원자를 불린다고 불러오기 기록이 늘지는 않는다). */
    private static final List<String> EXPERIENCED = Arrays.asList("ITV_EXP_APLCNT_MST", "ITV_EXP_APLCNT_EDU",
            "ITV_EXP_APLCNT_WORK_CARR", "ITV_EXP_APLCNT_RSCH_CARR", "ITV_EXP_APLCNT_LANG_CERT",
            "ITV_EXP_APLCNT_ACT", "ITV_EXP_APLCNT_MOTV", "ITV_EXP_APLCNT_ATCH",
            "ITV_EXP_INTV_SCHD", "ITV_EXP_INTV_SCHD_INTVR", "ITV_EXP_PRE_RPT",
            "ITV_EXP_PRE_RPT_ATCH", "ITV_EXP_TYPE_RPT",
            "ITV_EXP_QST_MST", "ITV_EXP_QST_DTL",
            "ITV_EXP_INTV_SESS", "ITV_EXP_INTV_UTTR",
            "ITV_EXP_FLW_RCMD", "ITV_EXP_FLW_ADPT", "ITV_EXP_QST_ASK",
            "ITV_EXP_INTV_RPT", "ITV_EXP_MAIL_SEND");
    private static final String EXPERIENCED_IDS = "EAM|EFR|EIV|EKR|EPR|EQI|EQS|ERM|EUT|EXA";
    private static final List<String> EXPERIENCED_LABELS = Arrays.asList("APLCNT_NO", "SCHD_NO");

    /** 신입의 표(채용 시즌 표는 뺀다: 한 시즌 안에서 지원자와 조를 불린다). */
    private static final List<String> NEW_GRAD = Arrays.asList("ITV_NEW_APLCNT_MST", "ITV_NEW_APLCNT_INFO", "ITV_NEW_APLCNT_EDU",
            "ITV_NEW_APLCNT_CRS", "ITV_NEW_APLCNT_CERT", "ITV_NEW_APLCNT_AWD", "ITV_NEW_APLCNT_ACT",
            "ITV_NEW_APLCNT_CARR", "ITV_NEW_APLCNT_ESSAY", "ITV_NEW_INTVR_GRP", "ITV_NEW_APLCNT_SCHD",
            "ITV_NEW_INTVR_SCHD", "ITV_NEW_PRE_RPT", "ITV_NEW_TYPE_RPT",
            "ITV_NEW_QST_MST", "ITV_NEW_QST_DTL",
            "ITV_NEW_QST_ASK");
    private static final String NEW_GRAD_IDS = "NGI|NGK|NGP|NGQ";
    private static final List<String> NEW_GRAD_LABELS = Arrays.asList("APLCNT_NO", "GRP_CD");

    private final JdbcTemplate jdbc;

    public DataMultiplier(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** 경력의 원본 줄마다 사본을 copies 개 만든다(이미 있는 사본은 다시 복제하지 않는다. 사본이 있으면 먼저 {@link #removeCopies}). 돌려주는 값: 넣은 줄 수. */
    public int multiplyExperienced(int copies) {
        return clone(EXPERIENCED, EXPERIENCED_IDS, EXPERIENCED_LABELS, copies);
    }

    /** 신입의 원본 줄마다(모든 시즌) 사본을 copies 개 만든다. 같은 시즌 안에 지원자와 조가 늘어난다. */
    public int multiplyNewGrad(int copies) {
        return clone(NEW_GRAD, NEW_GRAD_IDS, NEW_GRAD_LABELS, copies);
    }

    /**
     * 경력 사본의 면접일을 사본 번호에 따라 흩는다(-45일 ~ +29일). 지난 면접 · 오늘 뒤의 면접 · "마지막 면접일 + 30일이 지나 숨기는 지원자"가 섞인다.
     * 원본 줄은 건드리지 않는다. {@link #multiplyExperienced} 뒤에 부른다.
     */
    public void spreadExperiencedDates() {
        // 사본 번호 × 7 을 75 로 나눈 나머지: 번호가 이웃한 사본끼리도 날짜가 멀리 떨어진다(사본이 열두 개뿐이어도 숨기는 것과 보이는 것이 섞인다)
        String shift = "MOD(CAST(SUBSTR(APLCNT_NO, LOCATE('~', APLCNT_NO) + 1) AS INT) * 7, 75) - 45";
        jdbc.update("UPDATE ITV_EXP_INTV_SCHD SET STRT_DT = DATEADD(DAY, " + shift + ", STRT_DT),"
                + " END_DT = DATEADD(DAY, " + shift + ", END_DT) WHERE APLCNT_NO LIKE '%~%'");
    }

    /** 경력 사본 가운데 일부를 지움 표시한다(지원자 번호의 사본 번호가 divisor 의 배수인 지원자와 그 면접 일정). 지운 줄이 목록에서 빠지는지 볼 때 쓴다. */
    public void markSomeExperiencedDeleted(int divisor) {
        String picked = "APLCNT_NO LIKE '%~%' AND MOD(CAST(SUBSTR(APLCNT_NO, LOCATE('~', APLCNT_NO) + 1) AS INT), " + divisor + ") = 0";
        jdbc.update("UPDATE ITV_EXP_INTV_SCHD SET DEL_YN = 'Y' WHERE " + picked);
        jdbc.update("UPDATE ITV_EXP_APLCNT_MST SET DEL_YN = 'Y' WHERE " + picked);
    }

    /** 불린 사본을 모두 지운다(원본은 남는다). 다른 테스트가 같은 DB 를 쓰므로 견주기가 끝나면 부른다. */
    public void removeCopies() {
        jdbc.execute("SET REFERENTIAL_INTEGRITY FALSE");
        try {
            removeCopies(EXPERIENCED, EXPERIENCED_IDS, EXPERIENCED_LABELS);
            removeCopies(NEW_GRAD, NEW_GRAD_IDS, NEW_GRAD_LABELS);
        } finally {
            jdbc.execute("SET REFERENTIAL_INTEGRITY TRUE");
        }
    }

    // ---- 안쪽 ----

    private int clone(List<String> tables, String idPrefixes, List<String> labels, int copies) {
        if (copies < 1) {
            return 0;
        }
        int inserted = 0;
        jdbc.execute("SET REFERENTIAL_INTEGRITY FALSE");
        try {
            for (String table : tables) {
                List<String> names = new ArrayList<String>();
                List<String> values = new ArrayList<String>();
                for (Map<String, Object> column : columns(table)) {
                    String name = String.valueOf(column.get("COLUMN_NAME"));
                    names.add(name);
                    values.add(copyOf(name, String.valueOf(column.get("DATA_TYPE")), idPrefixes, labels));
                }
                String isCopy = copyCondition(table, "T.", idPrefixes, labels);
                inserted += jdbc.update("INSERT INTO " + table + " (" + String.join(", ", names) + ") SELECT " + String.join(", ", values)
                        + " FROM " + table + " T CROSS JOIN SYSTEM_RANGE(1, " + copies + ") R" + (isCopy == null ? "" : " WHERE NOT (" + isCopy + ")"));
            }
        } finally {
            jdbc.execute("SET REFERENTIAL_INTEGRITY TRUE");
        }
        return inserted;
    }

    /** 사본의 그 칸에 넣을 값의 식. */
    private static String copyOf(String name, String type, String idPrefixes, List<String> labels) {
        String c = "T." + name;
        if (labels.contains(name)) {
            return c + " || '~' || R.X";
        }
        if (type.startsWith("CHARACTER VARYING")) {
            return "CASE WHEN REGEXP_LIKE(" + c + ", '^(" + idPrefixes + ")[0-9]{16}$') THEN SUBSTR(" + c + ", 1, 3)"
                    + " || '9' || LPAD(CAST(R.X AS VARCHAR), 7, '0') || SUBSTR(" + c + ", 12) ELSE " + c + " END";
        }
        return c;
    }

    private void removeCopies(List<String> tables, String idPrefixes, List<String> labels) {
        for (String table : tables) {
            String isCopy = copyCondition(table, "", idPrefixes, labels);
            if (isCopy != null) {
                jdbc.update("DELETE FROM " + table + " WHERE " + isCopy);
            }
        }
    }

    /** 사본인 줄의 조건: 이름표 칸에 ~ 가 있거나, 우리 ID 의 날짜 자리가 9 로 시작한다. 볼 칸이 없으면 null. */
    private String copyCondition(String table, String alias, String idPrefixes, List<String> labels) {
        List<String> conditions = new ArrayList<String>();
        for (Map<String, Object> column : columns(table)) {
            String name = alias + column.get("COLUMN_NAME");
            if (labels.contains(String.valueOf(column.get("COLUMN_NAME")))) {
                conditions.add("COALESCE(" + name + " LIKE '%~%', FALSE)");
            } else if (String.valueOf(column.get("DATA_TYPE")).startsWith("CHARACTER VARYING")) {
                // 빈 칸(NULL)은 사본이 아닌 것으로 본다(NULL 을 그대로 두면 조건 전체가 NULL 이 되어 그 줄이 복제에서 빠진다)
                conditions.add("COALESCE(REGEXP_LIKE(" + name + ", '^(" + idPrefixes + ")9[0-9]{15}$'), FALSE)");
            }
        }
        return conditions.isEmpty() ? null : String.join(" OR ", conditions);
    }

    private List<Map<String, Object>> columns(String table) {
        return jdbc.queryForList("SELECT COLUMN_NAME, DATA_TYPE FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA = 'PUBLIC' AND TABLE_NAME = ?"
                + " ORDER BY ORDINAL_POSITION", table);
    }
}
