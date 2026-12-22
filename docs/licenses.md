# interview-backend-v2 오픈소스 라이선스 목록

- 기준: `build.gradle`(Spring Boot 2.7.5, Java 8)의 의존성을 Gradle로 풀어 낸 결과
- 모듈 수: 141개 (직접 의존 19개, 간접 의존 122개). 실행 113개, 개발 28개
- 2026-12-22: 주기 작업의 잠금(ShedLock)을 붙이면서 3개가 늘었다(`net.javacrumbs.shedlock:shedlock-spring` · `shedlock-provider-jdbc-template` 과 그것이 끌어오는 `shedlock-core`. 모두 Apache-2.0)
- 2026-12-06: 조회 매퍼(MyBatis)를 붙이면서 4개가 늘었다(`org.mybatis.spring.boot:mybatis-spring-boot-starter` 와 그것이 끌어오는 3개. 모두 Apache-2.0)
- 2026-11-30: API 문서 화면(Swagger UI)을 붙이면서 8개가 늘었다(`org.springdoc:springdoc-openapi-ui` 와 그것이 끌어오는 7개. 모두 Apache-2.0)
- 구분: 실행 = `runtimeClasspath`에 있는 것(배포하는 jar에 들어간다). 개발(테스트) = `testRuntimeClasspath`에만 있는 것. 개발(컴파일 전용) = `compileClasspath`·`annotationProcessor`에만 있는 것(lombok)
- 버전을 적지 않은 직접 의존은 Spring Boot 2.7.5의 의존성 관리가 정한 버전이다

## 1. 직접 의존 (build.gradle에 적힌 것)

| 패키지 | 버전 | 라이선스 | 구분(실행/개발) |
| --- | --- | --- | --- |
| com.fasterxml.jackson.dataformat:jackson-dataformat-yaml | 2.13.4 | Apache-2.0 | 실행 |
| com.h2database:h2 | 2.1.214 | MPL-2.0 / EPL-1.0 (둘 중 선택) | 실행 |
| com.oracle.database.jdbc:ojdbc8 | 21.5.0.0 | Oracle Free Use Terms and Conditions (오픈소스 아님, 무료 사용 약관) | 실행 |
| io.jsonwebtoken:jjwt-api | 0.11.5 | Apache-2.0 | 실행 |
| io.jsonwebtoken:jjwt-impl | 0.11.5 | Apache-2.0 | 실행 |
| io.jsonwebtoken:jjwt-jackson | 0.11.5 | Apache-2.0 | 실행 |
| net.javacrumbs.shedlock:shedlock-provider-jdbc-template | 4.48.0 | Apache-2.0 | 실행 |
| net.javacrumbs.shedlock:shedlock-spring | 4.48.0 | Apache-2.0 | 실행 |
| org.apache.poi:poi-ooxml | 5.2.3 | Apache-2.0 | 실행 |
| org.mybatis.spring.boot:mybatis-spring-boot-starter | 2.3.2 | Apache-2.0 | 실행 |
| org.springdoc:springdoc-openapi-ui | 1.7.0 | Apache-2.0 | 실행 |
| org.springframework.boot:spring-boot-starter-data-jpa | 2.7.5 | Apache-2.0 | 실행 |
| org.springframework.boot:spring-boot-starter-data-redis | 2.7.5 | Apache-2.0 | 실행 |
| org.springframework.boot:spring-boot-starter-security | 2.7.5 | Apache-2.0 | 실행 |
| org.springframework.boot:spring-boot-starter-validation | 2.7.5 | Apache-2.0 | 실행 |
| org.springframework.boot:spring-boot-starter-web | 2.7.5 | Apache-2.0 | 실행 |
| org.projectlombok:lombok | 1.18.24 | MIT | 개발(컴파일 전용) |
| org.springframework.boot:spring-boot-starter-test | 2.7.5 | Apache-2.0 | 개발(테스트) |
| org.springframework.security:spring-security-test | 5.7.4 | Apache-2.0 | 개발(테스트) |

## 2. 간접 의존

| 패키지 | 버전 | 라이선스 | 구분(실행/개발) |
| --- | --- | --- | --- |
| antlr:antlr | 2.7.7 | BSD (조항 수는 POM에 없음) | 실행 |
| ch.qos.logback:logback-classic | 1.2.11 | EPL-1.0 / LGPL (둘 중 선택. LGPL 버전은 POM에 없음) | 실행 |
| ch.qos.logback:logback-core | 1.2.11 | EPL-1.0 / LGPL (둘 중 선택. LGPL 버전은 POM에 없음) | 실행 |
| com.fasterxml.jackson.core:jackson-annotations | 2.13.4 | Apache-2.0 | 실행 |
| com.fasterxml.jackson.core:jackson-core | 2.13.4 | Apache-2.0 | 실행 |
| com.fasterxml.jackson.core:jackson-databind | 2.13.4.2 | Apache-2.0 | 실행 |
| com.fasterxml.jackson.datatype:jackson-datatype-jdk8 | 2.13.4 | Apache-2.0 | 실행 |
| com.fasterxml.jackson.datatype:jackson-datatype-jsr310 | 2.13.4 | Apache-2.0 | 실행 |
| com.fasterxml.jackson.module:jackson-module-parameter-names | 2.13.4 | Apache-2.0 | 실행 |
| com.fasterxml.jackson:jackson-bom | 2.13.4 | Apache-2.0 | 실행 |
| com.fasterxml:classmate | 1.5.1 | Apache-2.0 | 실행 |
| com.github.virtuald:curvesapi | 1.07 | BSD (조항 수는 POM에 없음) | 실행 |
| com.sun.activation:jakarta.activation | 1.2.2 | EDL-1.0 | 실행 |
| com.sun.istack:istack-commons-runtime | 3.0.12 | EDL-1.0 | 실행 |
| com.zaxxer:HikariCP | 4.0.3 | Apache-2.0 | 실행 |
| com.zaxxer:SparseBitSet | 1.2 | Apache-2.0 | 실행 |
| commons-codec:commons-codec | 1.15 | Apache-2.0 | 실행 |
| commons-io:commons-io | 2.11.0 | Apache-2.0 | 실행 |
| io.lettuce:lettuce-core | 6.1.10.RELEASE | Apache-2.0 | 실행 |
| io.swagger.core.v3:swagger-annotations | 2.2.9 | Apache-2.0 | 실행 |
| io.swagger.core.v3:swagger-core | 2.2.9 | Apache-2.0 | 실행 |
| io.swagger.core.v3:swagger-models | 2.2.9 | Apache-2.0 | 실행 |
| io.netty:netty-buffer | 4.1.84.Final | Apache-2.0 | 실행 |
| io.netty:netty-codec | 4.1.84.Final | Apache-2.0 | 실행 |
| io.netty:netty-common | 4.1.84.Final | Apache-2.0 | 실행 |
| io.netty:netty-handler | 4.1.84.Final | Apache-2.0 | 실행 |
| io.netty:netty-resolver | 4.1.84.Final | Apache-2.0 | 실행 |
| io.netty:netty-transport | 4.1.84.Final | Apache-2.0 | 실행 |
| io.netty:netty-transport-native-unix-common | 4.1.84.Final | Apache-2.0 | 실행 |
| io.projectreactor:reactor-core | 3.4.24 | Apache-2.0 | 실행 |
| jakarta.annotation:jakarta.annotation-api | 1.3.5 | EPL-2.0 / GPL-2.0 with Classpath Exception (둘 중 선택) | 실행 |
| jakarta.persistence:jakarta.persistence-api | 2.2.3 | EPL-2.0 / EDL-1.0 (둘 중 선택) | 실행 |
| jakarta.transaction:jakarta.transaction-api | 1.3.3 | EPL-2.0 / GPL-2.0 with Classpath Exception (둘 중 선택) | 실행 |
| jakarta.validation:jakarta.validation-api | 2.0.2 | Apache-2.0 | 실행 |
| jakarta.xml.bind:jakarta.xml.bind-api | 2.3.3 | EDL-1.0 | 실행 |
| net.bytebuddy:byte-buddy | 1.12.18 | Apache-2.0 | 실행 |
| net.javacrumbs.shedlock:shedlock-core | 4.48.0 | Apache-2.0 | 실행 |
| org.apache.commons:commons-collections4 | 4.4 | Apache-2.0 | 실행 |
| org.apache.commons:commons-compress | 1.21 | Apache-2.0 | 실행 |
| org.apache.commons:commons-lang3 | 3.12.0 | Apache-2.0 | 실행 |
| org.apache.commons:commons-math3 | 3.6.1 | Apache-2.0 | 실행 |
| org.apache.logging.log4j:log4j-api | 2.17.2 | Apache-2.0 | 실행 |
| org.apache.logging.log4j:log4j-to-slf4j | 2.17.2 | Apache-2.0 | 실행 |
| org.apache.poi:poi | 5.2.3 | Apache-2.0 | 실행 |
| org.apache.poi:poi-ooxml-lite | 5.2.3 | Apache-2.0 | 실행 |
| org.apache.tomcat.embed:tomcat-embed-core | 9.0.68 | Apache-2.0 | 실행 |
| org.apache.tomcat.embed:tomcat-embed-el | 9.0.68 | Apache-2.0 | 실행 |
| org.apache.tomcat.embed:tomcat-embed-websocket | 9.0.68 | Apache-2.0 | 실행 |
| org.apache.xmlbeans:xmlbeans | 5.1.1 | Apache-2.0 | 실행 |
| org.aspectj:aspectjweaver | 1.9.7 | EPL-2.0 | 실행 |
| org.glassfish.jaxb:jaxb-runtime | 2.3.7 | EDL-1.0 | 실행 |
| org.glassfish.jaxb:txw2 | 2.3.7 | EDL-1.0 | 실행 |
| org.hibernate.common:hibernate-commons-annotations | 5.1.2.Final | LGPL-2.1-or-later | 실행 |
| org.hibernate.validator:hibernate-validator | 6.2.5.Final | Apache-2.0 | 실행 |
| org.hibernate:hibernate-core | 5.6.12.Final | LGPL-2.1-or-later | 실행 |
| org.jboss.logging:jboss-logging | 3.4.3.Final | Apache-2.0 | 실행 |
| org.jboss:jandex | 2.4.2.Final | Apache-2.0 | 실행 |
| org.reactivestreams:reactive-streams | 1.0.4 | MIT | 실행 |
| org.mybatis.spring.boot:mybatis-spring-boot-autoconfigure | 2.3.2 | Apache-2.0 | 실행 |
| org.mybatis:mybatis | 3.5.14 | Apache-2.0 | 실행 |
| org.mybatis:mybatis-spring | 2.1.2 | Apache-2.0 | 실행 |
| org.slf4j:jul-to-slf4j | 1.7.36 | MIT | 실행 |
| org.slf4j:slf4j-api | 1.7.36 | MIT | 실행 |
| org.springframework.boot:spring-boot | 2.7.5 | Apache-2.0 | 실행 |
| org.springframework.boot:spring-boot-autoconfigure | 2.7.5 | Apache-2.0 | 실행 |
| org.springframework.boot:spring-boot-starter | 2.7.5 | Apache-2.0 | 실행 |
| org.springframework.boot:spring-boot-starter-aop | 2.7.5 | Apache-2.0 | 실행 |
| org.springframework.boot:spring-boot-starter-jdbc | 2.7.5 | Apache-2.0 | 실행 |
| org.springframework.boot:spring-boot-starter-json | 2.7.5 | Apache-2.0 | 실행 |
| org.springframework.boot:spring-boot-starter-logging | 2.7.5 | Apache-2.0 | 실행 |
| org.springframework.boot:spring-boot-starter-tomcat | 2.7.5 | Apache-2.0 | 실행 |
| org.springframework.data:spring-data-commons | 2.7.5 | Apache-2.0 | 실행 |
| org.springframework.data:spring-data-jpa | 2.7.5 | Apache-2.0 | 실행 |
| org.springframework.data:spring-data-keyvalue | 2.7.5 | Apache-2.0 | 실행 |
| org.springframework.data:spring-data-redis | 2.7.5 | Apache-2.0 | 실행 |
| org.springframework.security:spring-security-config | 5.7.4 | Apache-2.0 | 실행 |
| org.springframework.security:spring-security-core | 5.7.4 | Apache-2.0 | 실행 |
| org.springframework.security:spring-security-crypto | 5.7.4 | Apache-2.0 | 실행 |
| org.springdoc:springdoc-openapi-common | 1.7.0 | Apache-2.0 | 실행 |
| org.springdoc:springdoc-openapi-webmvc-core | 1.7.0 | Apache-2.0 | 실행 |
| org.springframework.security:spring-security-web | 5.7.4 | Apache-2.0 | 실행 |
| org.springframework:spring-aop | 5.3.23 | Apache-2.0 | 실행 |
| org.springframework:spring-aspects | 5.3.23 | Apache-2.0 | 실행 |
| org.springframework:spring-beans | 5.3.23 | Apache-2.0 | 실행 |
| org.springframework:spring-context | 5.3.23 | Apache-2.0 | 실행 |
| org.springframework:spring-context-support | 5.3.23 | Apache-2.0 | 실행 |
| org.springframework:spring-core | 5.3.23 | Apache-2.0 | 실행 |
| org.springframework:spring-expression | 5.3.23 | Apache-2.0 | 실행 |
| org.springframework:spring-jcl | 5.3.23 | Apache-2.0 | 실행 |
| org.springframework:spring-jdbc | 5.3.23 | Apache-2.0 | 실행 |
| org.springframework:spring-orm | 5.3.23 | Apache-2.0 | 실행 |
| org.springframework:spring-oxm | 5.3.23 | Apache-2.0 | 실행 |
| org.springframework:spring-tx | 5.3.23 | Apache-2.0 | 실행 |
| org.springframework:spring-web | 5.3.23 | Apache-2.0 | 실행 |
| org.springframework:spring-webmvc | 5.3.23 | Apache-2.0 | 실행 |
| org.webjars:swagger-ui | 4.18.2 | Apache-2.0 | 실행 |
| org.yaml:snakeyaml | 1.30 | Apache-2.0 | 실행 |
| com.jayway.jsonpath:json-path | 2.7.0 | Apache-2.0 | 개발(테스트) |
| com.vaadin.external.google:android-json | 0.0.20131108.vaadin1 | Apache-2.0 | 개발(테스트) |
| jakarta.activation:jakarta.activation-api | 1.2.2 | EDL-1.0 | 개발(테스트) |
| net.bytebuddy:byte-buddy-agent | 1.12.18 | Apache-2.0 | 개발(테스트) |
| net.minidev:accessors-smart | 2.4.8 | Apache-2.0 | 개발(테스트) |
| net.minidev:json-smart | 2.4.8 | Apache-2.0 | 개발(테스트) |
| org.assertj:assertj-core | 3.22.0 | Apache-2.0 | 개발(테스트) |
| org.hamcrest:hamcrest | 2.2 | BSD-3-Clause | 개발(테스트) |
| org.junit.jupiter:junit-jupiter | 5.8.2 | EPL-2.0 | 개발(테스트) |
| org.junit.jupiter:junit-jupiter-api | 5.8.2 | EPL-2.0 | 개발(테스트) |
| org.junit.jupiter:junit-jupiter-engine | 5.8.2 | EPL-2.0 | 개발(테스트) |
| org.junit.jupiter:junit-jupiter-params | 5.8.2 | EPL-2.0 | 개발(테스트) |
| org.junit.platform:junit-platform-commons | 1.8.2 | EPL-2.0 | 개발(테스트) |
| org.junit.platform:junit-platform-engine | 1.8.2 | EPL-2.0 | 개발(테스트) |
| org.junit:junit-bom | 5.8.2 | EPL-2.0 | 개발(테스트) |
| org.mockito:mockito-core | 4.5.1 | MIT | 개발(테스트) |
| org.mockito:mockito-junit-jupiter | 4.5.1 | MIT | 개발(테스트) |
| org.objenesis:objenesis | 3.2 | Apache-2.0 | 개발(테스트) |
| org.opentest4j:opentest4j | 1.2.0 | Apache-2.0 | 개발(테스트) |
| org.ow2.asm:asm | 9.1 | BSD-3-Clause | 개발(테스트) |
| org.skyscreamer:jsonassert | 1.5.1 | Apache-2.0 | 개발(테스트) |
| org.springframework.boot:spring-boot-test | 2.7.5 | Apache-2.0 | 개발(테스트) |
| org.springframework.boot:spring-boot-test-autoconfigure | 2.7.5 | Apache-2.0 | 개발(테스트) |
| org.springframework:spring-test | 5.3.23 | Apache-2.0 | 개발(테스트) |
| org.xmlunit:xmlunit-core | 2.9.0 | Apache-2.0 | 개발(테스트) |

## 3. 라이선스별 개수

| 라이선스 | 전체 | 그중 실행 |
| --- | --- | --- |
| Apache-2.0 | 108 | 93 |
| EPL-2.0 | 8 | 1 |
| MIT | 6 | 3 |
| EDL-1.0 | 6 | 5 |
| EPL-1.0 / LGPL (둘 중 선택. LGPL 버전은 POM에 없음) | 2 | 2 |
| EPL-2.0 / GPL-2.0 with Classpath Exception (둘 중 선택) | 2 | 2 |
| LGPL-2.1-or-later | 2 | 2 |
| BSD (조항 수는 POM에 없음) | 2 | 2 |
| BSD-3-Clause | 2 | 0 |
| EPL-2.0 / EDL-1.0 (둘 중 선택) | 1 | 1 |
| MPL-2.0 / EPL-1.0 (둘 중 선택) | 1 | 1 |
| Oracle Free Use Terms and Conditions (오픈소스 아님, 무료 사용 약관) | 1 | 1 |
| 합계 | 141 | 113 |

## 4. 카피레프트(GPL, AGPL, LGPL, MPL, EPL, CDDL)

아래 16개가 해당한다. AGPL과 CDDL은 없다. GPL은 단독으로는 없고 "EPL-2.0 또는 GPL-2.0 with Classpath Exception" 선택형으로만 있다.

| 패키지 | 버전 | 라이선스(POM에 적힌 글자) | 구분 |
| --- | --- | --- | --- |
| ch.qos.logback:logback-classic | 1.2.11 | Eclipse Public License - v 1.0 / GNU Lesser General Public License | 실행 |
| ch.qos.logback:logback-core | 1.2.11 | Eclipse Public License - v 1.0 / GNU Lesser General Public License | 실행 |
| com.h2database:h2 | 2.1.214 | MPL 2.0 / EPL 1.0 | 실행 |
| jakarta.annotation:jakarta.annotation-api | 1.3.5 | EPL 2.0 / GPL2 w/ CPE | 실행 |
| jakarta.persistence:jakarta.persistence-api | 2.2.3 | Eclipse Public License v. 2.0 / Eclipse Distribution License v. 1.0 | 실행 |
| jakarta.transaction:jakarta.transaction-api | 1.3.3 | EPL 2.0 / GPL2 w/ CPE | 실행 |
| org.aspectj:aspectjweaver | 1.9.7 | Eclipse Public License - v 2.0 | 실행 |
| org.hibernate.common:hibernate-commons-annotations | 5.1.2.Final | GNU Library General Public License v2.1 or later | 실행 |
| org.hibernate:hibernate-core | 5.6.12.Final | GNU Library General Public License v2.1 or later | 실행 |
| org.junit.jupiter:junit-jupiter | 5.8.2 | Eclipse Public License v2.0 | 개발(테스트) |
| org.junit.jupiter:junit-jupiter-api | 5.8.2 | Eclipse Public License v2.0 | 개발(테스트) |
| org.junit.jupiter:junit-jupiter-engine | 5.8.2 | Eclipse Public License v2.0 | 개발(테스트) |
| org.junit.jupiter:junit-jupiter-params | 5.8.2 | Eclipse Public License v2.0 | 개발(테스트) |
| org.junit.platform:junit-platform-commons | 1.8.2 | Eclipse Public License v2.0 | 개발(테스트) |
| org.junit.platform:junit-platform-engine | 1.8.2 | Eclipse Public License v2.0 | 개발(테스트) |
| org.junit:junit-bom | 5.8.2 | Eclipse Public License v2.0 | 개발(테스트) |

오픈소스가 아닌 것:

- com.oracle.database.jdbc:ojdbc8 21.5.0.0: Oracle Free Use Terms and Conditions (FUTC) (실행). Oracle JDBC 드라이버의 무료 사용 약관이다.

## 5. 자료를 얻은 방법과 불확실한 점

- 좌표와 버전: `./gradlew dependencies --configuration <이름> --offline -q`를 `runtimeClasspath`, `testRuntimeClasspath`, `compileClasspath`, `annotationProcessor` 네 가지로 돌려 얻었다.
- 라이선스: 이 PC의 Gradle 캐시(`~/.gradle/caches/modules-2/files-2.1/<group>/<artifact>/<version>/*/*.pom`)에 있는 POM의 `<licenses>` 항목에서 읽었다. 본인 POM에 없으면 `<parent>`를 따라 올라가 상위 POM의 값을 썼다.
- 본인 POM에서 읽은 것 86개, 상위 POM에서 읽은 것 51개(2026-12-22 의 ShedLock 3개는 상위 POM `shedlock-parent` 에서 읽었다), 확인 못 함 0개.
- 표의 라이선스 이름은 POM에 적힌 글자를 SPDX 식 줄임말로 바꿔 적은 것이다(예: "The Apache Software License, Version 2.0" → Apache-2.0). 카피레프트에 해당하는 것은 4장에 POM의 글자를 그대로 적었다.
- 불확실한 점: POM에 적힌 값만 봤다. jar 안의 LICENSE·NOTICE 파일 본문은 확인하지 않았다. logback은 POM에 LGPL의 버전이 없고, antlr 2.7.7과 curvesapi는 "BSD License"라고만 적혀 있어 조항 수를 알 수 없다. `org.junit:junit-bom`은 버전 묶음(BOM)이라 jar가 없다.
- Gradle 플러그인(`org.springframework.boot` 2.7.5, `io.spring.dependency-management` 1.0.15.RELEASE)과 Gradle 자체(래퍼 7.5.1), 플러그인이 끌어오는 빌드용 모듈은 이 목록에 없다.
