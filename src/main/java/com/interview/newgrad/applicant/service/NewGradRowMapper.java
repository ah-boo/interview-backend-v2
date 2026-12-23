package com.interview.newgrad.applicant.service;

import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.annotation.PostConstruct;
import javax.persistence.Column;
import javax.persistence.Lob;

import org.springframework.stereotype.Component;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.agentconfig.entity.AuditedRow;
import com.interview.common.ApiException;
import com.interview.common.json.Json;
import com.interview.newgrad.applicant.entity.NewGradApplicant;
import com.interview.newgrad.applicant.entity.NewGradApplicantActivity;
import com.interview.newgrad.applicant.entity.NewGradApplicantAward;
import com.interview.newgrad.applicant.entity.NewGradApplicantBasic;
import com.interview.newgrad.applicant.entity.NewGradApplicantCareer;
import com.interview.newgrad.applicant.entity.NewGradApplicantCertificate;
import com.interview.newgrad.applicant.entity.NewGradApplicantCourse;
import com.interview.newgrad.applicant.entity.NewGradApplicantEducation;
import com.interview.newgrad.applicant.entity.NewGradApplicantEssay;
import com.interview.newgrad.applicant.entity.NewGradApplicantRow;
import com.interview.newgrad.applicant.entity.NewGradApplicantSeqRow;
import com.interview.newgrad.common.service.NewGradKinds;
import com.interview.newgrad.common.service.NewGradStore;
import com.interview.newgrad.generation.service.NewGradCandidates;

import lombok.RequiredArgsConstructor;

/**
 * 지원자 정보 8종의 줄({ 키: 값 })과 신입 지원자 표 9개의 줄(엔티티)을 서로 바꾼다.
 * 어느 키가 어느 칸인지는 열 표(newgrad-columns.yml)의 column 이 정한다(적지 않으면 key 와 같다).
 * 신입의 나머지 코드는 앞과 같이 키로 줄을 읽으므로, 저장하는 모양이 바뀌어도 그 코드는 그대로다.
 *
 * <p>값 맞추기: 글자는 칸의 길이까지만, 년월(ym)은 YYYYMM 으로 넣고 YYYY-MM 으로 꺼낸다, 여부(yn)는 Y · N,
 * 날짜(date)는 그날 0시, 숫자는 칸의 소수 자리로 반올림한다. 숫자가 칸의 자릿수를 넘으면 파일을 받지 않는다(400 VALUE_OUT_OF_RANGE).
 * 블라인드 열(생년월일 · 국적 · 학교지역)은 표에 칸이 없다. 병역은 2026-12-15 부터 저장한다(화면 · AI 에는 주지 않는다).
 */
@Component
@RequiredArgsConstructor
public class NewGradRowMapper {

    /** 종류 → 그 줄이 들어가는 표(기본사항만 둘이다). */
    private static final Map<String, Class<?>[]> TABLES;
    static {
        Map<String, Class<?>[]> t = new LinkedHashMap<String, Class<?>[]>();
        t.put(NewGradKinds.APPLICANT, new Class<?>[] { NewGradApplicant.class, NewGradApplicantBasic.class });
        t.put(NewGradKinds.EDUCATION, new Class<?>[] { NewGradApplicantEducation.class });
        t.put(NewGradKinds.COURSE, new Class<?>[] { NewGradApplicantCourse.class });
        t.put(NewGradKinds.CERTIFICATE, new Class<?>[] { NewGradApplicantCertificate.class });
        t.put(NewGradKinds.AWARD, new Class<?>[] { NewGradApplicantAward.class });
        t.put(NewGradKinds.ACTIVITY, new Class<?>[] { NewGradApplicantActivity.class });
        t.put(NewGradKinds.CAREER, new Class<?>[] { NewGradApplicantCareer.class });
        t.put(NewGradKinds.ESSAY, new Class<?>[] { NewGradApplicantEssay.class });
        TABLES = Collections.unmodifiableMap(t);
    }
    private static final String KEY_COLUMN = "APLCNT_NO";
    private static final String SEQ_COLUMN = "SEQ";
    private static final Pattern YEAR_MONTH = Pattern.compile("^(\\d{4})\\D{0,3}(\\d{1,2})");

    private final NewGradColumns columns;
    private final Map<String, List<Binding>> bindings = new HashMap<String, List<Binding>>();

    /** 열 하나 ↔ 칸 하나. */
    private static final class Binding {
        String key;
        String kind;
        String label;
        /** 그 종류의 표 가운데 몇 번째 표의 칸인가. */
        int table;
        Field field;
        int length;
        int precision;
        int scale;
        boolean lob;
    }

    @PostConstruct
    void load() {
        for (Map.Entry<String, Class<?>[]> e : TABLES.entrySet()) {
            List<Binding> list = new ArrayList<Binding>();
            for (NewGradColumns.Column c : columns.of(e.getKey())) {
                if (c.getBlind() != null || KEY_COLUMN.equals(c.storeColumn())) {
                    continue;
                }
                Binding b = bind(e.getValue(), c);
                if (b == null) {
                    throw new IllegalStateException("신입 파일의 열 표: " + e.getKey() + " 의 " + c.getKey() + " 를 넣을 칸(" + c.storeColumn()
                            + ")이 표에 없습니다. column 을 확인해 주세요.");
                }
                list.add(b);
            }
            bindings.put(e.getKey(), list);
        }
    }

    private static Binding bind(Class<?>[] tables, NewGradColumns.Column c) {
        for (int i = 0; i < tables.length; i++) {
            for (Class<?> type = tables[i]; type != null && type != AuditedRow.class && type != Object.class; type = type.getSuperclass()) {
                for (Field f : type.getDeclaredFields()) {
                    Column column = f.getAnnotation(Column.class);
                    if (column == null || !column.name().equals(c.storeColumn())) {
                        continue;
                    }
                    f.setAccessible(true);
                    Binding b = new Binding();
                    b.key = c.getKey();
                    b.kind = c.getKind() == null ? "text" : c.getKind();
                    b.label = c.label();
                    b.table = i;
                    b.field = f;
                    b.length = column.length();
                    b.precision = column.precision();
                    b.scale = column.scale();
                    b.lob = f.getAnnotation(Lob.class) != null;
                    return b;
                }
            }
        }
        return null;
    }

    public static boolean isApplicantKind(String kind) {
        return TABLES.containsKey(kind);
    }

    /** 순서 번호가 있는(지원자당 여러 줄인) 종류인가. */
    public static boolean hasSequence(String kind) {
        Class<?>[] tables = TABLES.get(kind);
        return tables != null && NewGradApplicantSeqRow.class.isAssignableFrom(tables[0]);
    }

    /** 그 종류의 표(엔티티 종류). 기본사항은 [신입 지원자, 기본사항]. */
    static Class<?>[] tables(String kind) {
        return TABLES.get(kind);
    }

    /**
     * 줄 하나를 넣을 엔티티로 바꾼다(그 종류의 표마다 하나). 키 칸과 끝 다섯 칸을 채우고 새 줄로 표시한다.
     *
     * @param sequence 순서 번호(순서가 없는 종류면 null)
     * @param line     오류 글에 쓰는 엑셀 줄 번호(모르면 0)
     */
    public Object[] toEntities(String kind, String recruitmentId, ObjectNode row, Integer sequence, int line, String who, LocalDateTime now) {
        Class<?>[] tables = TABLES.get(kind);
        Object[] out = new Object[tables.length];
        String applicantNo = NewGradStore.s(row, "applicant_no");
        try {
            for (int i = 0; i < tables.length; i++) {
                Object entity = tables[i].getDeclaredConstructor().newInstance();
                if (entity instanceof NewGradApplicantSeqRow) {
                    NewGradApplicantSeqRow r = (NewGradApplicantSeqRow) entity;
                    r.setRecruitmentId(recruitmentId);
                    r.setApplicantNumber(applicantNo);
                    r.setSequenceNumber(sequence);
                    r.setFresh(true);
                } else {
                    NewGradApplicantRow r = (NewGradApplicantRow) entity;
                    r.setRecruitmentId(recruitmentId);
                    r.setApplicantNumber(applicantNo);
                    r.setFresh(true);
                }
                ((AuditedRow) entity).stamp(who, now);
                out[i] = entity;
            }
            for (Binding b : bindings.get(kind)) {
                if (SEQ_COLUMN.equals(columnName(b))) {
                    continue;
                }
                b.field.set(out[b.table], value(b, row.get(b.key), line));
            }
            if (out[0] instanceof NewGradApplicant) {
                // 유형은 파일의 열이 아니라 채용차수로 정한다(2026-12-21). 짝이 없거나 비면 공채
                ((NewGradApplicant) out[0]).setApplicantType(typeOf(row));
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("신입 지원자 줄을 만들 수 없습니다: " + kind, e);
        }
        return out;
    }

    /** DB 에서 읽은 줄(그 종류의 표마다 하나, 없는 표는 null)을 { 키: 값 } 으로 바꾼다. */
    public ObjectNode toRow(String kind, Object... entities) {
        ObjectNode row = Json.object();
        Object first = entities[0];
        if (first instanceof NewGradApplicantSeqRow) {
            row.put("applicant_no", ((NewGradApplicantSeqRow) first).getApplicantNumber());
        } else {
            row.put("applicant_no", ((NewGradApplicantRow) first).getApplicantNumber());
        }
        try {
            for (Binding b : bindings.get(kind)) {
                Object entity = b.table < entities.length ? entities[b.table] : null;
                Object v = entity == null ? null : b.field.get(entity);
                if (v == null) {
                    if (b.field.getType() == String.class || b.field.getType() == LocalDateTime.class) {
                        row.put(b.key, "");
                    } else {
                        row.putNull(b.key);
                    }
                } else if (v instanceof String) {
                    row.put(b.key, "ym".equals(b.kind) ? showYearMonth((String) v) : (String) v);
                } else if (v instanceof Integer) {
                    row.put(b.key, ((Integer) v).intValue());
                } else if (v instanceof BigDecimal) {
                    BigDecimal d = ((BigDecimal) v).stripTrailingZeros();
                    row.put(b.key, d.scale() < 0 ? d.setScale(0) : d);
                } else if (v instanceof LocalDateTime) {
                    row.put(b.key, ((LocalDateTime) v).toLocalDate().toString());
                }
            }
        } catch (IllegalAccessException e) {
            throw new IllegalStateException("신입 지원자 줄을 읽을 수 없습니다: " + kind, e);
        }
        if (first instanceof NewGradApplicant) {
            String type = ((NewGradApplicant) first).getApplicantType();
            row.put(APPLICANT_TYPE, type == null ? "" : type);
        }
        return row;
    }

    /** 지원자 줄의 유형 키(열 표에 없는 키다. 서버가 채용차수로 정한다. 2026-12-21). */
    public static final String APPLICANT_TYPE = "applicant_type";

    /** 기본사항 줄의 채용차수로 정한 신입 유형. 짝이 없거나 비면 공채({@link NewGradCandidates#DEFAULT_TYPE}). */
    String typeOf(JsonNode row) {
        String type = columns.typeOfRound(NewGradStore.s(row, "recruitment_round"));
        return type == null ? NewGradCandidates.DEFAULT_TYPE : type;
    }

    /** 채용차수로 유형을 찾지 못한(짝이 없거나 빈) 줄인가. 올리기 결과에 그 수를 알린다. */
    boolean roundUnmatched(JsonNode row) {
        return columns.typeOfRound(NewGradStore.s(row, "recruitment_round")) == null;
    }

    private static String columnName(Binding b) {
        return b.field.getAnnotation(Column.class).name();
    }

    private static Object value(Binding b, JsonNode node, int line) {
        if (node == null || node.isNull()) {
            return null;
        }
        String text = node.asText("").trim();
        Class<?> type = b.field.getType();
        if (type == String.class) {
            if (text.isEmpty()) {
                return null;
            }
            if ("ym".equals(b.kind)) {
                return storeYearMonth(text);
            }
            if ("yn".equals(b.kind)) {
                return yesNo(text);
            }
            return b.lob || text.length() <= b.length ? text : text.substring(0, b.length);
        }
        if (type == LocalDateTime.class) {
            try {
                return text.matches("\\d{4}-\\d{2}-\\d{2}") ? LocalDate.parse(text).atStartOfDay() : null;
            } catch (DateTimeParseException e) {
                return null;
            }
        }
        BigDecimal number;
        try {
            number = node.isNumber() ? node.decimalValue() : (text.isEmpty() ? null : new BigDecimal(text.replace(",", "")));
        } catch (NumberFormatException e) {
            number = null;
        }
        if (number == null) {
            return null;
        }
        if (type == Integer.class) {
            BigDecimal whole = number.setScale(0, RoundingMode.HALF_UP);
            if (whole.precision() > Math.min(b.precision <= 0 ? 9 : b.precision, 9)) {
                throw outOfRange(b, number.toPlainString(), line);
            }
            return Integer.valueOf(whole.intValue());
        }
        BigDecimal fitted = number.setScale(b.scale, RoundingMode.HALF_UP);
        if (fitted.precision() - fitted.scale() > b.precision - b.scale) {
            throw outOfRange(b, number.toPlainString(), line);
        }
        return fitted;
    }

    private static ApiException outOfRange(Binding b, String text, int line) {
        return ApiException.badRequest("VALUE_OUT_OF_RANGE", (line > 0 ? line + "행 " : "") + "\"" + b.label + "\" 칸의 값 " + text
                + " 이(가) 저장할 수 있는 자릿수를 넘습니다. 값을 확인한 뒤 다시 올려 주세요.");
    }

    /** 2020-03, 2020.3, 202003, 2020/03/01 → 202003. 년월로 읽을 수 없으면 null. */
    static String storeYearMonth(String text) {
        Matcher m = YEAR_MONTH.matcher(text == null ? "" : text.trim());
        if (!m.find()) {
            return null;
        }
        int month = Integer.parseInt(m.group(2));
        if (month < 1 || month > 12) {
            return null;
        }
        return m.group(1) + (month < 10 ? "0" : "") + month;
    }

    /** 202003 → 2020-03. 그 모양이 아니면 그대로. */
    static String showYearMonth(String stored) {
        return stored != null && stored.matches("\\d{6}") ? stored.substring(0, 4) + "-" + stored.substring(4) : stored;
    }

    /** 여부 칸: Y · N 으로 맞춘다. 알 수 없는 값은 비운다. */
    static String yesNo(String text) {
        String t = text == null ? "" : text.trim().toUpperCase();
        if (t.equals("Y") || t.equals("YES") || t.equals("TRUE") || t.equals("1") || t.equals("O") || t.equals("예") || t.equals("여")) {
            return "Y";
        }
        if (t.equals("N") || t.equals("NO") || t.equals("FALSE") || t.equals("0") || t.equals("X") || t.equals("아니오") || t.equals("아니요")
                || t.equals("부")) {
            return "N";
        }
        return null;
    }
}
