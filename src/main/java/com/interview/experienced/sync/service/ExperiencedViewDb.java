package com.interview.experienced.sync.service;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.sql.Clob;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.function.Function;
import java.util.regex.Pattern;

import javax.annotation.PreDestroy;

import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.mapping.Environment;
import org.apache.ibatis.session.Configuration;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactory;
import org.apache.ibatis.session.SqlSessionFactoryBuilder;
import org.apache.ibatis.transaction.jdbc.JdbcTransactionFactory;
import org.apache.ibatis.type.JdbcType;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.DefaultResourceLoader;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.common.json.Json;
import com.interview.experienced.common.service.ExperiencedProperties;
import com.interview.experienced.sync.mapper.ExperiencedViewQueryMapper;
import com.zaxxer.hikari.HikariDataSource;

/**
 * 채용 시스템의 뷰를 읽는 DB 연결(app.experienced.source=view 일 때만 있다. 설정은 app.experienced.view.*. `docs/experienced-view.md`).
 * 우리 DB(spring.datasource)와 주소 · 계정이 다른 두 번째 연결이다.
 * - 연결과 MyBatis 를 이 클래스 안에만 둔다(스프링 빈으로 내놓지 않는다). 빈으로 내놓으면 스프링이 우리 DB 의 연결 · JPA · 조회 매퍼를
 *   스스로 만들지 않게 된다. 그래서 우리 DB 쪽 설정은 그대로다.
 * - 읽기만 한다(SELECT). 우리 DB 의 트랜잭션과 따로 돈다: 뷰를 모두 읽은 뒤에 불러오기의 저장이 시작된다({@link ExperiencedSyncService}).
 * - 서버가 뜰 때 연결하지 않는다. 채용 시스템의 DB 가 잠깐 죽어 있어도 서버는 뜨고, 불러오기를 누를 때 연결한다.
 * - 주 · 예비 두 주소는 접속 문자열 하나에 함께 적는다(전환은 JDBC 드라이버가 한다).
 */
@Component
@ConditionalOnProperty(prefix = "app.experienced", name = "source", havingValue = "view")
public class ExperiencedViewDb {

    /** 뷰 이름의 모양: `뷰`, `스키마.뷰`, 뒤에 `@DB링크`. 설정값이지만 SQL 에 그대로 들어가므로 모양을 본다. */
    private static final Pattern VIEW_NAME = Pattern
            .compile("[A-Za-z][A-Za-z0-9_$#]*(\\.[A-Za-z][A-Za-z0-9_$#]*)?(@[A-Za-z][A-Za-z0-9_$#.]*)?");
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");

    private final HikariDataSource dataSource;
    private final SqlSessionFactory sessions;

    public ExperiencedViewDb(ExperiencedProperties props) {
        ExperiencedProperties.View view = props.getView();
        if (blank(view.getUrl()) || blank(view.getUsername())) {
            throw new IllegalStateException("app.experienced.source=view 인데 채용 시스템 뷰의 접속 정보가 비어 있습니다. "
                    + "환경변수 EXP_VIEW_DB_URL · EXP_VIEW_DB_USERNAME · EXP_VIEW_DB_PASSWORD 를 넣어 주세요(app.experienced.view.*).");
        }
        Properties variables = variables(view.getNames());
        this.dataSource = dataSource(view);
        try {
            this.sessions = sessions(view, variables, dataSource);
        } catch (RuntimeException e) {
            dataSource.close();
            throw e;
        }
    }

    /** 매퍼 XML 의 `${…View}` 자리에 들어갈 뷰 이름. 비었거나 이름의 모양이 아니면 뜨지 않는다. */
    static Properties variables(ExperiencedProperties.Names names) {
        Map<String, String> byVariable = new LinkedHashMap<String, String>();
        byVariable.put("applicantView", names.getApplicant());
        byVariable.put("educationView", names.getEducation());
        byVariable.put("workCareerView", names.getWorkCareer());
        byVariable.put("researchCareerView", names.getResearchCareer());
        byVariable.put("languageCertView", names.getLanguageCert());
        byVariable.put("activityView", names.getActivity());
        byVariable.put("motivationView", names.getMotivation());
        byVariable.put("attachmentView", names.getAttachment());
        byVariable.put("interviewView", names.getInterview());
        byVariable.put("interviewerView", names.getInterviewer());
        Properties variables = new Properties();
        for (Map.Entry<String, String> e : byVariable.entrySet()) {
            String name = e.getValue() == null ? "" : e.getValue().trim();
            if (!VIEW_NAME.matcher(name).matches()) {
                throw new IllegalStateException("채용 시스템 뷰의 이름(app.experienced.view.names.*)이 비었거나 이름의 모양이 아닙니다(`뷰` 또는 `스키마.뷰`): "
                        + e.getKey() + " = " + name);
            }
            variables.setProperty(e.getKey(), name);
        }
        return variables;
    }

    private static HikariDataSource dataSource(ExperiencedProperties.View view) {
        HikariDataSource ds = new HikariDataSource();
        ds.setPoolName("recruit-view");
        ds.setJdbcUrl(view.getUrl().trim());
        ds.setUsername(view.getUsername().trim());
        ds.setPassword(view.getPassword());
        ds.setMaximumPoolSize(Math.max(1, view.getMaxPoolSize()));
        // 쓰지 않을 때는 연결을 잡고 있지 않는다(불러오기는 가끔 돈다)
        ds.setMinimumIdle(0);
        ds.setConnectionTimeout(Math.max(1, view.getConnectTimeoutSeconds()) * 1000L);
        // 서버가 뜰 때 연결해 보지 않는다
        ds.setInitializationFailTimeout(-1);
        return ds;
    }

    private static SqlSessionFactory sessions(ExperiencedProperties.View view, Properties variables, HikariDataSource dataSource) {
        Configuration configuration = new Configuration(new Environment("recruit-view", new JdbcTransactionFactory(), dataSource));
        configuration.setVariables(variables);
        configuration.setDefaultStatementTimeout(Integer.valueOf(Math.max(1, view.getQueryTimeoutSeconds())));
        configuration.setJdbcTypeForNull(JdbcType.NULL);
        // 값이 NULL 인 칸도 줄에 남긴다
        configuration.setCallSettersOnNulls(true);
        Resource xml = new DefaultResourceLoader().getResource(view.getMapperLocation());
        try (InputStream in = xml.getInputStream()) {
            new XMLMapperBuilder(in, configuration, xml.getDescription(), configuration.getSqlFragments()).parse();
        } catch (IOException e) {
            throw new IllegalStateException("채용 시스템 뷰의 조회 XML 을 읽지 못했습니다(app.experienced.view.mapper-location): " + view.getMapperLocation(), e);
        }
        if (!configuration.hasMapper(ExperiencedViewQueryMapper.class)) {
            throw new IllegalStateException("채용 시스템 뷰의 조회 XML 의 namespace 가 " + ExperiencedViewQueryMapper.class.getName() + " 이 아닙니다: "
                    + view.getMapperLocation());
        }
        return new SqlSessionFactoryBuilder().build(configuration);
    }

    /** 뷰 전용 연결 하나로 work 를 돌린다. 줄은 연결이 열려 있는 동안 {@link #rows} 로 바꿔 둔다(CLOB 은 연결이 닫히면 읽지 못한다). */
    <T> T read(Function<ExperiencedViewQueryMapper, T> work) {
        try (SqlSession session = sessions.openSession(true)) {
            return work.apply(session.getMapper(ExperiencedViewQueryMapper.class));
        }
    }

    /**
     * 조회한 줄을 가져온 줄의 모양으로 바꾼다: 칸 이름은 소문자, 숫자는 숫자, 날짜는 `YYYY-MM-DD`(시각이 있으면 `YYYY-MM-DDTHH:mm:ss`),
     * CLOB 은 글자, 나머지는 글자. NULL 은 NULL 로 둔다.
     */
    static List<ObjectNode> rows(List<Map<String, Object>> fetched) {
        List<ObjectNode> out = new ArrayList<ObjectNode>();
        if (fetched == null) {
            return out;
        }
        for (Map<String, Object> row : fetched) {
            if (row == null) {
                continue;
            }
            ObjectNode node = Json.object();
            for (Map.Entry<String, Object> e : row.entrySet()) {
                put(node, e.getKey().toLowerCase(Locale.ROOT), e.getValue());
            }
            out.add(node);
        }
        return out;
    }

    private static void put(ObjectNode node, String key, Object value) {
        if (value == null) {
            node.putNull(key);
        } else if (value instanceof BigDecimal) {
            BigDecimal number = (BigDecimal) value;
            if (number.scale() <= 0 || number.stripTrailingZeros().scale() <= 0) {
                node.put(key, number.longValue());
            } else {
                node.put(key, number);
            }
        } else if (value instanceof Number) {
            Number number = (Number) value;
            if (value instanceof Double || value instanceof Float) {
                node.put(key, number.doubleValue());
            } else {
                node.put(key, number.longValue());
            }
        } else if (value instanceof java.sql.Timestamp) {
            node.put(key, dateOrDateTime(((java.sql.Timestamp) value).toLocalDateTime()));
        } else if (value instanceof java.sql.Date) {
            node.put(key, ((java.sql.Date) value).toLocalDate().toString());
        } else if (value instanceof LocalDateTime) {
            node.put(key, dateOrDateTime((LocalDateTime) value));
        } else if (value instanceof LocalDate) {
            node.put(key, value.toString());
        } else if (value instanceof Clob) {
            node.put(key, text((Clob) value));
        } else {
            node.put(key, value.toString());
        }
    }

    /** Oracle 의 DATE 는 시각까지 온다. 자정이면 날짜만 쓴다. */
    private static String dateOrDateTime(LocalDateTime at) {
        return LocalTime.MIDNIGHT.equals(at.toLocalTime()) ? at.toLocalDate().toString() : at.format(DATE_TIME);
    }

    private static String text(Clob clob) {
        try {
            long length = clob.length();
            return length == 0 ? "" : clob.getSubString(1, (int) Math.min(length, Integer.MAX_VALUE));
        } catch (SQLException e) {
            throw new IllegalStateException("채용 시스템 뷰의 긴 글(CLOB)을 읽지 못했습니다.", e);
        }
    }

    private static boolean blank(String v) {
        return v == null || v.trim().isEmpty();
    }

    @PreDestroy
    public void close() {
        dataSource.close();
    }
}
