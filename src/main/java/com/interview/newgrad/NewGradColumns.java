package com.interview.newgrad;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.annotation.PostConstruct;

import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;
import org.springframework.stereotype.Component;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.Setter;

/**
 * 시작할 때 열 표(newgrad-columns.yml)를 읽는다. 위치는 app.new-grad.columns-location
 * (운영에서 file:/경로/newgrad-columns.yml 로 바꾸면 재배포 없이 열 이름을 고칠 수 있다).
 */
@Component
@RequiredArgsConstructor
public class NewGradColumns {

    private final ResourceLoader resourceLoader;
    private final NewGradProperties props;

    private Map<String, List<Column>> files = new LinkedHashMap<String, List<Column>>();

    @Getter
    @Setter
    public static class Table {
        private Map<String, List<Column>> files = new LinkedHashMap<String, List<Column>>();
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
        } catch (IOException e) {
            throw new IllegalStateException("신입 파일의 열 표를 읽을 수 없습니다: " + props.getColumnsLocation(), e);
        }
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
