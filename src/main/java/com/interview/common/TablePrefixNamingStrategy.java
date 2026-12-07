package com.interview.common;

import org.hibernate.boot.model.naming.CamelCaseToUnderscoresNamingStrategy;
import org.hibernate.boot.model.naming.Identifier;
import org.hibernate.engine.jdbc.env.spi.JdbcEnvironment;

/**
 * 표 · 시퀀스 이름 앞에 환경 접두사를 붙인다(2026-12-07. 개발과 운영이 같은 DB 계정을 써서 개발의 것만 `DEV_` 로 가른다).
 *
 * - 접두사는 설정 `app.db.table-prefix` 하나에서만 온다({@link TablePrefixConfig}). 엔티티의 `@Table` · 시퀀스 이름에는 적지 않는다.
 * - 접두사가 비어 있으면 Spring Boot 의 기본 이름 규칙(CamelCaseToUnderscoresNamingStrategy)과 같다.
 * - 칸 이름에는 붙이지 않는다. 제약 · 인덱스 이름은 Hibernate 가 이 규칙을 거치지 않으므로 스크립트를 만들 때 붙인다(`./gradlew generatePrefixedSchema`).
 */
public class TablePrefixNamingStrategy extends CamelCaseToUnderscoresNamingStrategy {

    private final String prefix;

    public TablePrefixNamingStrategy(String prefix) {
        this.prefix = prefix == null ? "" : prefix;
    }

    public String prefix() {
        return prefix;
    }

    @Override
    public Identifier toPhysicalTableName(Identifier name, JdbcEnvironment jdbcEnvironment) {
        return prefixed(super.toPhysicalTableName(name, jdbcEnvironment));
    }

    @Override
    public Identifier toPhysicalSequenceName(Identifier name, JdbcEnvironment jdbcEnvironment) {
        return prefixed(super.toPhysicalSequenceName(name, jdbcEnvironment));
    }

    private Identifier prefixed(Identifier name) {
        if (name == null || prefix.isEmpty()) {
            return name;
        }
        return Identifier.toIdentifier(prefix + name.getText(), name.isQuoted());
    }
}
