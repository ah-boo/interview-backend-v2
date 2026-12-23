package com.interview.experienced.sync.service;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import javax.persistence.Column;

import com.interview.experienced.applicant.entity.ExpApplicantSeqRow;
import com.interview.experienced.common.service.ExpRows;

/**
 * 채용 시스템에서 다시 받은 지원자와 우리 DB 의 그 지원자를 칸마다 비교한다(2026-12-17 사용자 결정: 지문 칸을 두지 않고 자바에서 직접 비교).
 * 받은 줄은 저장할 때와 같은 변환({@link ExpRows})을 거친 엔티티로 만들어 비교하므로, 날짜 형처럼 모양만 다른 것은 차이로 잡히지 않는다.
 * 하나라도 다르면 수정된 지원자다({@link ExpImporter#runApplicants}).
 */
public final class ExpCompare {

    private ExpCompare() {
    }

    /**
     * 기본사항에서 비교하지 않는 칸: 키, 서버가 정하는 유형, 채용 시스템의 기준일 · 데이터기준일(내용이 같아도 바뀐다),
     * 암호문 · 해시 칸(`_ENC` · `_HASH`)은 여기 적지 않아도 모든 표에서 비교하지 않는다({@link #content}).
     */
    public static final Set<String> APPLICANT_SKIP = new HashSet<String>(Arrays.asList("applicantNumber", "applicantType", "sourceUpdatedAt", "dataBaseAt"));

    private static final Set<String> NONE = Collections.<String>emptySet();

    /** 엔티티가 직접 가진 저장 칸(@Column)의 값을 차례로 이은 글. 공통 칸(등록 · 수정 · 지움)은 부모에 있어 들어가지 않는다. */
    public static String content(Object entity, Set<String> skip) {
        StringBuilder sb = new StringBuilder();
        for (Field f : entity.getClass().getDeclaredFields()) {
            Column column = f.getAnnotation(Column.class);
            if (Modifier.isStatic(f.getModifiers()) || column == null || skip.contains(f.getName())) {
                continue;
            }
            // 암호문 · 해시 칸은 비교 대상이 아니다: 비교는 평문 값으로 한다(2026-12-17 사용자 결정. 이름 · 지도교수 등 모든 표)
            String name = column.name().toUpperCase(java.util.Locale.ROOT);
            if (name.endsWith("_ENC") || name.endsWith("_HASH")) {
                continue;
            }
            f.setAccessible(true);
            try {
                sb.append(f.getName()).append('=').append(text(f.get(entity))).append('\u0001');
            } catch (IllegalAccessException e) {
                throw new IllegalStateException(e);
            }
        }
        return sb.toString();
    }

    /** 비교할 때의 값: 빈 글자와 null 은 같다(Oracle 은 빈 글자를 NULL 로 저장한다). 숫자는 끝의 0 을 떼고 본다. */
    public static String text(Object v) {
        if (v == null) {
            return "";
        }
        if (v instanceof BigDecimal) {
            return ((BigDecimal) v).stripTrailingZeros().toPlainString();
        }
        return v.toString();
    }

    /** 지원자당 여러 줄인 표(학력 ~ 지원동기): 줄 수가 같고, 순번 순으로 놓았을 때 순번과 모든 칸이 같다. */
    public static <T extends ExpApplicantSeqRow> boolean sameRows(List<T> ours, List<T> theirs) {
        if (ours.size() != theirs.size()) {
            return false;
        }
        List<T> a = sorted(ours);
        List<T> b = sorted(theirs);
        for (int i = 0; i < a.size(); i++) {
            if (!a.get(i).getSequenceNumber().equals(b.get(i).getSequenceNumber()) || !content(a.get(i), NONE).equals(content(b.get(i), NONE))) {
                return false;
            }
        }
        return true;
    }

    private static <T extends ExpApplicantSeqRow> List<T> sorted(List<T> rows) {
        List<T> out = new ArrayList<T>(rows);
        Collections.sort(out, new Comparator<T>() {
            @Override
            public int compare(T x, T y) {
                return x.getSequenceNumber().compareTo(y.getSequenceNumber());
            }
        });
        return out;
    }
}
