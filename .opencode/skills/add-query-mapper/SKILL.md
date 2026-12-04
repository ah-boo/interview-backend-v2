---
name: add-query-mapper
description: 여러 표를 묶는 목록 · 검색 · 페이지 · 집계 조회를 MyBatis XML 매퍼로 만들 때 쓴다. JPA 와 MyBatis 를 나누는 기준, 파일 위치, Oracle 19c 와 H2 양쪽에서 도는 SQL 규칙, 테스트 방법을 담고 있다.
---

# 조회 매퍼(MyBatis) 만들기

이 레포는 **쓰기는 JPA, 여러 표를 묶는 조회는 MyBatis** 다(2026-12-04 결정). 규칙의 원본은 `AGENTS.md` 2.1절이다. 이 문서와 다르면 `AGENTS.md` 가 맞다.

## 0. 이 skill 을 쓰는지 먼저 본다

| 하려는 것 | 쓰는 것 |
| --- | --- |
| 저장 · 고치기 · 지우기 | JPA. 이 skill 이 아니다(`add-entity-and-migration`) |
| 한 표를 번호 · 키로 읽기, 한 표의 조건 목록 | JPA repository · `Specification` |
| 두 표 이상을 묶는 목록 · 검색 · 페이지, 수 · 최댓값 같은 집계 | **이 skill** |

## 1. 처음 한 번만 (첫 매퍼를 만드는 PR)

이미 되어 있으면 건너뛴다(`build.gradle` 에 `mybatis-spring-boot-starter` 가 있는지 본다).

1. `build.gradle` 의 `dependencies` 에 한 줄을 더한다. 버전은 Spring Boot 2.7 · Java 8 에 맞는 2.3.x 다.
   ```groovy
   implementation 'org.mybatis.spring.boot:mybatis-spring-boot-starter:2.3.2'
   ```
2. `application.yml` 에 `AGENTS.md` 2.1절의 `mybatis:` 블록을 넣는다(`jdbc-type-for-null: 'NULL'` 을 빼먹지 않는다).
3. 공용 파일이므로 이 두 줄만 담은 작은 PR 로 먼저 합친다. 패키지를 더했으면 `docs/licenses.md` 와 공통 문서의 패키지 목록(`22-packages-…csv`)도 고친다.

## 2. 만드는 순서

1. **화면이 받는 모양을 확인한다**: API 명세(`docs/contract/api-contract.md`)의 응답 필드. 응답 DTO 는 바꾸지 않는다. 필요한 값이 명세에 없으면 멈추고 skill `change-api-contract`.
2. **조회 DTO 를 만든다**: 주인 기능 패키지에 `…Row`(DB 한 줄의 모양). 필드는 칸 이름을 camelCase 로 바꾼 것. `@Getter @Setter` + 기본 생성자.
3. **매퍼 인터페이스를 만든다**: 같은 패키지에 `@Mapper` 를 단 `…QueryMapper`. 메서드 인자는 `@Param` 으로 이름을 단다. 조건이 많으면 조건 객체 하나(`…Condition`)를 넘긴다.
4. **XML 을 만든다**: `src/main/resources/mapper/<기능>/<매퍼 이름>.xml`.
5. **서비스에서 부른다**: `@Transactional(readOnly = true)`. `Row` 를 응답 DTO 로 바꾸고, 여러 줄을 묶는 일(한 지원자의 면접 둘 등)은 여기서 한다. `IN` 목록은 `Chunks.of(ids)` 로 나눠 부른다.
6. **테스트를 쓴다**(4절).
7. `./gradlew build`.

## 3. XML 틀

```xml
<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE mapper PUBLIC "-//mybatis.org//DTD Mapper 3.0//EN" "http://mybatis.org/dtd/mybatis-3-mapper.dtd">
<mapper namespace="com.interview.newgrad.NewGradApplicantQueryMapper">

  <!-- 시즌별 지원자 목록. 지운 시즌은 보이지 않는다 -->
  <select id="findApplicants" resultType="com.interview.newgrad.NewGradApplicantRow">
    SELECT a.applicant_number,
           a.name,
           a.applicant_type,
           p.id AS applicant_id
      FROM new_grad_applicant a
      JOIN new_grad_recruitment r ON r.id = a.recruitment_id AND r.is_deleted = 'N'
      LEFT JOIN applicant p ON p.new_grad_recruitment_id = a.recruitment_id
                           AND p.track = 'NEW_GRAD'
                           AND p.applicant_number = a.applicant_number
    <where>
      a.recruitment_id = #{c.recruitmentId}
      <if test="c.applicantType != null">
        AND a.applicant_type = #{c.applicantType}
      </if>
      <if test="c.keyword != null">
        AND (a.name LIKE '%' || #{c.keyword} || '%' OR a.applicant_number LIKE '%' || #{c.keyword} || '%')
      </if>
    </where>
    <choose>
      <when test="c.sort == 'NAME'">ORDER BY a.name, a.applicant_number</when>
      <otherwise>ORDER BY a.applicant_number</otherwise>
    </choose>
    OFFSET #{c.offset} ROWS FETCH NEXT #{c.size} ROWS ONLY
  </select>

  <select id="countApplicants" resultType="long">
    SELECT COUNT(*)
      FROM new_grad_applicant a
      JOIN new_grad_recruitment r ON r.id = a.recruitment_id AND r.is_deleted = 'N'
    <where>
      a.recruitment_id = #{c.recruitmentId}
      <if test="c.applicantType != null">AND a.applicant_type = #{c.applicantType}</if>
    </where>
  </select>
</mapper>
```

위 표 · 칸 이름은 새 DB 설계의 예시다. 실제로는 그때 엔티티가 쓰는 표 이름을 쓴다.

지킬 것(`AGENTS.md` 2.1절 요약):

- `#{}` 만. `${}` 금지. 정렬은 `<choose>` 로 칸을 하나씩 적고, 화면 값은 Java enum 으로 걸러 `c.sort` 에 넣는다.
- `JOIN … ON` 만(`(+)` 금지). 페이지는 `OFFSET … ROWS FETCH NEXT … ROWS ONLY`.
- `SYSDATE`, `CONNECT BY`, `PIVOT`, 힌트를 쓰지 않는다. 지금 시각은 `#{now}` 로 받는다(`Times.now()`).
- `NVL` · `DECODE` 대신 `COALESCE` · `CASE`.
- `insert` · `update` · `delete` 요소를 쓰지 않는다. 애너테이션 SQL(`@Select`)을 쓰지 않는다.
- 결과는 `Row` DTO 로만. `resultMap` 의 `association` · `collection` 으로 중첩하지 않는다.
- 공통 조건(지운 시즌 빼기, `is_current = 'Y'`)은 같은 XML 안의 `<sql id>` 로 묶을 수 있다. 여러 기능이 같이 쓰는 공용 XML 은 만들지 않는다.

## 4. 테스트

- `ApiTestSupport` 를 상속한 API 테스트로 화면 경로를 불러 결과를 확인하거나, 매퍼를 `@Autowired` 해 직접 부른다. 프로파일은 `local,test`(H2).
- **조건 분기(`<if>` · `<choose>`)마다 한 번은 실행한다.** MyBatis 는 XML 의 SQL 이 틀려도 부르기 전까지 모른다.
- 데이터는 테스트 안에서 만든다(다른 테스트가 만든 데이터에 기대지 않는다).
- 페이지: 첫 페이지와 마지막 페이지, 전체 수가 맞는지 본다.
- H2 에서 통과해도 Oracle 에서 다를 수 있다. Oracle 확인(`docs/database.md`)의 목록에 이 매퍼의 화면을 더한다.

## 5. 자주 틀리는 것

- 결과를 엔티티로 받는다 → `Row` DTO.
- JPA 로 저장한 직후 같은 트랜잭션에서 매퍼로 읽어 새 줄이 안 보인다 → 읽기 전에 `entityManager.flush()`, 또는 저장과 조회를 나눈다.
- 표 이름을 바꿨는데 XML 은 그대로다 → `OracleSchemaTest` 는 XML 을 보지 않는다. `src/main/resources/mapper` 에서 표 이름을 찾아 함께 고친다.
- NULL 파라미터로 Oracle 에서 "부적합한 열 유형: 1111" → `jdbc-type-for-null: 'NULL'` 설정을 확인한다.
- 목록에서 줄마다 매퍼를 다시 부른다(N+1) → 번호를 모아 `IN` 으로 한 번에(`Chunks.of`).
- `LIKE` 에 화면 값을 그대로 넣는다 → `%` · `_` 가 든 검색어도 동작은 하지만 뜻이 바뀐다. 필요하면 서비스에서 이스케이프하고 `ESCAPE '\'` 를 단다.
