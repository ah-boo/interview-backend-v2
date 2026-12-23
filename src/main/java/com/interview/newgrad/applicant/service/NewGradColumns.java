package com.interview.newgrad.applicant.service;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import javax.annotation.PostConstruct;

import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;
import org.springframework.stereotype.Component;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import com.interview.newgrad.common.service.NewGradKinds;
import com.interview.newgrad.common.service.NewGradProperties;
import com.interview.newgrad.common.service.NewGradTypes;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.Setter;

/**
 * 시작할 때 열 표(newgrad-columns.yml)를 읽는다. 위치는 app.new-grad.columns-location
 * (운영에서 file:/경로/newgrad-columns.yml 로 바꾸면 재배포 없이 열 이름을 고칠 수 있다).
 * 같은 파일의 round-types 는 기본사항의 채용차수 → 신입 유형 짝이다(2026-12-21. {@link #typeOfRound}).
 */
@Component
@RequiredArgsConstructor
public class NewGradColumns {

    private final ResourceLoader resourceLoader;
    private final NewGradProperties props;

    private Map<String, List<Column>> files = new LinkedHashMap<String, List<Column>>();

    /** 채용차수(비교용으로 다듬은 값) → 신입 유형 코드(2026-12-21). */
    private Map<String, String> roundTypes = new HashMap<String, String>();

    @Getter
    @Setter
    public static class Table {
        private Map<String, List<Column>> files = new LinkedHashMap<String, List<Column>>();
        /** 신입 유형 코드 → 그 유형인 채용차수 값들(2026-12-21). 짝이 없는 차수 · 빈 칸은 공채. */
        @JsonProperty("round-types")
        private Map<String, List<String>> roundTypes = new LinkedHashMap<String, List<String>>();
    }

    @Getter
    @Setter
    public static class Column {
        /** 행의 키. 열 이름으로도 받는다. */
        private String key;
        /** 열 이름의 다른 표기(한국어). */
        private List<String> names = new ArrayList<String>();
        /** text | int | number | date | ym(년월) | yn(여부) */
        private String kind = "text";
        /** 지원자 정보 8종에서 그 값을 넣는 DB 칸 이름. 적지 않으면 key 와 같다({@link NewGradRowMapper}). */
        private String column;
        private boolean required;
        /** 블라인드 항목의 이름. 있으면 값을 읽지 않는다. */
        private String blind;

        boolean matches(String header) {
            String h = squash(header);
            if (h.isEmpty()) {
                return false;
            }
            if (h.equalsIgnoreCase(squash(key))) {
                return true;
            }
            for (String n : names) {
                if (h.equalsIgnoreCase(squash(n))) {
                    return true;
                }
            }
            return false;
        }

        /** 그 값을 넣는 DB 칸 이름. */
        String storeColumn() {
            return column == null || column.trim().isEmpty() ? key : column.trim();
        }

        /** 오류 글에 쓰는 열 이름: 한국어 표기가 있으면 그것. */
        String label() {
            return names.isEmpty() ? key : names.get(0);
        }
    }

    @PostConstruct
    public void load() {
        Resource resource = resourceLoader.getResource(props.getColumnsLocation());
        ObjectMapper yaml = new ObjectMapper(new YAMLFactory()).configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, true);
        try (InputStream in = resource.getInputStream()) {
            Table table = yaml.readValue(in, Table.class);
            for (String[] t : NewGradKinds.APPLICANT_TABLES) {
                require(table, t[0]);
            }
            require(table, NewGradKinds.SCHEDULE_APPLICANT);
            require(table, NewGradKinds.SCHEDULE_INTERVIEWER);
            this.files = table.getFiles();
            this.roundTypes = roundTypes(table.getRoundTypes());
        } catch (IOException e) {
            throw new IllegalStateException("신입 파일의 열 표를 읽을 수 없습니다: " + props.getColumnsLocation(), e);
        }
    }

    /** round-types 를 차수 → 유형으로 뒤집는다. 신입 유형이 아닌 코드, 빈 차수, 두 유형에 든 차수가 있으면 서버가 뜨지 않는다. */
    public static Map<String, String> roundTypes(Map<String, List<String>> byType) {
        Map<String, String> out = new HashMap<String, String>();
        if (byType == null) {
            return out;
        }
        List<String> codes = NewGradTypes.codes();
        for (Map.Entry<String, List<String>> e : byType.entrySet()) {
            String code = e.getKey() == null ? "" : e.getKey().trim();
            if (!codes.contains(code)) {
                throw new IllegalStateException("신입 파일의 열 표: round-types 의 " + e.getKey() + " 는 신입 유형이 아닙니다(" + codes + ").");
            }
            if (e.getValue() == null) {
                continue;
            }
            for (String round : e.getValue()) {
                String k = roundKey(round);
                if (k.isEmpty()) {
                    throw new IllegalStateException("신입 파일의 열 표: round-types 의 " + code + " 에 빈 차수가 있습니다.");
                }
                String before = out.put(k, code);
                if (before != null && !before.equals(code)) {
                    throw new IllegalStateException("신입 파일의 열 표: 채용차수 " + round + " 가 " + before + " 와 " + code + " 에 함께 있습니다.");
                }
            }
        }
        return out;
    }

    /**
     * 채용차수를 비교하는 값: 공백을 모두 떼고 대문자로. 채용차수는 숫자로 온다(2026-12-21 사용자. 65 · 64 처럼 오고 앞에 0 을 붙여 오지 않는다).
     */
    public static String roundKey(String round) {
        return squash(round).toUpperCase(Locale.ROOT);
    }

    /** 그 채용차수의 신입 유형 코드. 짝이 없거나 비었으면 null(부르는 쪽이 공채로 본다). */
    public String typeOfRound(String round) {
        String k = roundKey(round);
        return k.isEmpty() ? null : roundTypes.get(k);
    }

    private static void require(Table table, String kind) {
        List<Column> columns = table.getFiles().get(kind);
        if (columns == null || columns.isEmpty()) {
            throw new IllegalStateException("신입 파일의 열 표에 " + kind + " 가 없습니다.");
        }
        for (Column c : columns) {
            if (c.getKey() == null || c.getKey().trim().isEmpty()) {
                throw new IllegalStateException("신입 파일의 열 표: key 가 빈 열이 있습니다(" + kind + ").");
            }
        }
    }

    /** 그 종류의 열. 모르는 종류면 빈 목록. */
    public List<Column> of(String kind) {
        List<Column> columns = files.get(kind);
        return columns == null ? new ArrayList<Column>() : columns;
    }

    static String squash(String s) {
        return s == null ? "" : s.replaceAll("\\s+", "");
    }
}
