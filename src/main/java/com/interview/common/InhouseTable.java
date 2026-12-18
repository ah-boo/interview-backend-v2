package com.interview.common;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 사내 DB 에 이미 있는 표를 흉내 낸 엔티티에 붙인다(2026-12-18. 예: 사내 사람 · 부서 USERS · DEPARTMENT).
 * <ul>
 * <li>표 · 칸 이름은 사내 이름 그대로다. 우리 명명 규칙(ITV_ …)을 따르지 않는다. 환경 접두사(DEV_)는 다른 표처럼 설정으로 붙는다.</li>
 * <li>우리가 만들지 않는다: schema.sql · design-constraints.sql · reset-app-tables.sql 과 그 검사(OracleSchemaTest 등)에서 빠진다.
 *     로컬 · 테스트의 H2 에서만 Hibernate 가 만들고, 사내 개발 DB 에는 db/oracle/inhouse/ 의 스크립트로 사람이 만든다.</li>
 * <li>읽기만 한다. 엔티티에 {@code @Immutable} 을 함께 붙인다(로컬 견본을 넣는 것만 예외).</li>
 * </ul>
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
public @interface InhouseTable {
}
