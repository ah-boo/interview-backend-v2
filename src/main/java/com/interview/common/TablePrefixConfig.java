package com.interview.common;

import java.util.Arrays;
import java.util.List;
import java.util.Properties;

import org.hibernate.boot.model.naming.PhysicalNamingStrategy;
import org.mybatis.spring.boot.autoconfigure.ConfigurationCustomizer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

/**
 * 표 이름의 환경 접두사(2026-12-07). 개발과 운영이 같은 DB 계정을 쓰므로 개발(dev)의 표 · 시퀀스에만 `DEV_` 를 붙인다.
 *
 * 값은 `app.db.table-prefix`(환경변수 `DB_TABLE_PREFIX`) 하나다. 두 곳이 이 값을 쓴다.
 * - JPA: {@link TablePrefixNamingStrategy} 가 표 · 시퀀스 이름 앞에 붙인다.
 * - MyBatis: 매퍼 XML 의 `${tablePrefix}` 자리에 넣는다(XML 을 읽을 때 한 번 바뀐다. 요청 값이 아니라 설정값이다).
 *
 * 서버가 뜰 때 막는 것:
 * - dev 프로파일인데 접두사가 비었다: 운영의 표를 읽고 쓰게 된다.
 * - prod 프로파일인데 접두사가 있다: 운영은 접두사 없는 표를 쓴다.
 */
@Configuration
public class TablePrefixConfig {

    /** 매퍼 XML 에서 쓰는 변수 이름: `FROM ${tablePrefix}new_grad_applicant a`. */
    public static final String VARIABLE = "tablePrefix";

    private final String prefix;

    public TablePrefixConfig(@Value("${app.db.table-prefix:}") String prefix, Environment environment) {
        this.prefix = checked(prefix == null ? "" : prefix.trim(), Arrays.asList(environment.getActiveProfiles()));
    }

    /** 접두사의 모양과 프로파일을 본다. 맞으면 그대로 돌려준다. */
    static String checked(String prefix, List<String> profiles) {
        if (!prefix.isEmpty() && !prefix.matches("[A-Za-z][A-Za-z0-9]{0,9}_")) {
            throw new IllegalStateException("표 접두사(app.db.table-prefix)는 영문자로 시작하는 영문 · 숫자 10자 이내에 밑줄로 끝나야 합니다(예: DEV_): " + prefix);
        }
        if (profiles.contains("dev") && prefix.isEmpty()) {
            throw new IllegalStateException("dev 프로파일에는 표 접두사가 있어야 합니다(app.db.table-prefix. 기본 DEV_). 비우면 운영과 같은 표를 씁니다.");
        }
        if (profiles.contains("prod") && !prefix.isEmpty()) {
            throw new IllegalStateException("prod 프로파일에는 표 접두사를 넣지 않습니다(app.db.table-prefix): " + prefix);
        }
        return prefix;
    }

    @Bean
    public PhysicalNamingStrategy tablePrefixNamingStrategy() {
        return new TablePrefixNamingStrategy(prefix);
    }

    @Bean
    public ConfigurationCustomizer tablePrefixForMappers() {
        return configuration -> {
            Properties variables = configuration.getVariables() == null ? new Properties() : configuration.getVariables();
            variables.setProperty(VARIABLE, prefix);
            configuration.setVariables(variables);
        };
    }
}
