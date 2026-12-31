---
name: add-query-mapper
description: 여러 표를 묶는 목록 · 검색 · 페이지 · 집계 조회를 MyBatis XML 매퍼로 만들 때 쓴다. JPA 와 MyBatis 를 나누는 기준, 파일 위치, Oracle 19c 와 H2 양쪽에서 도는 SQL 규칙, 테스트 방법을 담고 있다.
---

# 조회 매퍼(MyBatis) 만들기

이 레포는 **쓰기는 JPA, 여러 표를 묶는 조회는 MyBatis** 다(2026-12-04 결정). **칸 이름은 추측하지 않고 skill `find-db-column`(`python db/naming/find.py 낱말`)으로 찾아 쓴다**: `MapperColumnTest` 가 없는 칸과 별칭 없는 칸을 잡지만 뜻이 맞는지는 보지 못한다. 규칙의 원본은 `AGENTS.md` 2.1절이다. 이 문서와 다르면 `AGENTS.md` 가 맞다.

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
3. 공용 파일이므로 이 두 줄만 담은 작은 PR 로 먼저 합친다. 패키지를 더했으면 `docs/licenses.md` 와 공통 문서의 패키지 목록(`15-packages-2026-11-30.csv`)도 고친다.

## 2. 만드는 순서

1. **화면이 받는 모양을 확인한다**: API 명세(`docs/contract/api-contract.md`)의 응답 필드. 응답 DTO 는 바꾸지 않는다. 필요한 값이 명세에 없으면 멈추고 skill `change-api-contract`.
2. **조회 결과 클래스를 만든다**: 주인 업무의 `dto` 폴더에 `…Row`(DB 한 줄의 모양). 필드는 뜻을 풀어 쓴 camelCase(`applicantNumber`). DB 칸 이름은 약어(`APLCNT_NO`)라 필드와 저절로 맞지 않으므로 **SELECT 의 칸마다 `AS 필드를_밑줄로_쓴_이름` 별칭을 단다**(`a.APLCNT_NO AS applicant_number`. `map-underscore-to-camel-case` 가 별칭을 필드에 맞춘다. 2026-12-17). 별칭이 빠지면 그 필드는 오류 없이 null 이 된다. `@Getter @Setter` + 기본 생성자.
3. **매퍼 인터페이스를 만든다**: 주인 업무의 `mapper` 폴더에 `@Mapper` 를 단 `…QueryMapper`. 메서드 인자는 `@Param` 으로 이름을 단다. 조건이 많으면 조건 객체 하나(`…Condition`)를 넘긴다.
4. **XML 을 만든다**: `src/main/resources/mapper/<기능>/<매퍼 이름>.xml`.
5. **서비스에서 부른다**: `@Transactional(readOnly = true)`. `Row` 를 응답 DTO 로 바꾸고, 여러 줄을 묶는 일(한 지원자의 면접 둘 등)은 여기서 한다. `IN` 목록은 `Chunks.of(ids)` 로 나눠 부른다.
6. **테스트를 쓴다**(4절).
7. `./gradlew build`.

## 3. XML 틀

```xml
<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE mapper PUBLIC "-//mybatis.org//DTD Mapper 3.0//EN" "http://mybatis.org/dtd/mybatis-3-mapper.dtd">
<mapper namespace="com.interview.newgrad.schedule.mapper.NewGradScheduleQueryMapper">

  <!-- 면접 일정 화면이 지원자에서 쓰는 칸만 읽는다 -->
  <select id="findApplicants" resultType="com.interview.newgrad.applicant.dto.NewGradApplicantRefRow">
    SELECT a.APLCNT_NO AS applicant_number,
           a.NM AS name,
           a.APLY_DIV AS apply_division,
           a.JOB_CTGR AS job_category,
           b.MAJOR_FIELD AS major_field
      FROM ${tablePrefix}ITV_NEW_APLCNT_MST a
      LEFT JOIN ${tablePrefix}ITV_NEW_APLCNT_INFO b ON b.RECRT_ID = a.RECRT_ID
                                          AND b.APLCNT_NO = a.APLCNT_NO
                                          AND b.DEL_YN = 'N'
     WHERE a.RECRT_ID = #{recruitmentId}
       AND a.DEL_YN = 'N'
     ORDER BY a.APLCNT_NO
  </select>
</mapper>
```

위는 실제 매퍼(`src/main/resources/mapper/newgrad/NewGradScheduleQueryMapper.xml`)를 줄인 것이다. 조건이 여럿이면 `<where>` · `<if>` 로 조립하고, 정렬 칸을 고르면 `<choose>`, 페이지는 `OFFSET #{offset} ROWS FETCH NEXT #{size} ROWS ONLY` 로 쓴다.

지킬 것(`AGENTS.md` 2.1절 요약):

- `#{}` 만. `${}` 금지(표 이름 앞의 `${tablePrefix}` 만 예외다. 설정에서 오는 값이다). 정렬은 `<choose>` 로 칸을 하나씩 적고, 화면 값은 Java enum 으로 걸러 `c.sort` 에 넣는다.
- `JOIN … ON` 만(`(+)` 금지). 페이지는 `OFFSET … ROWS FETCH NEXT … ROWS ONLY`.
- `SYSDATE`, `CONNECT BY`, `PIVOT`, 힌트를 쓰지 않는다. 지금 시각은 `#{now}` 로 받는다(`Times.now()`).
- `NVL` · `DECODE` 대신 `COALESCE` · `CASE`.
- `insert` · `update` · `delete` 요소를 쓰지 않는다. 애너테이션 SQL(`@Select`)을 쓰지 않는다.
- 표 · 칸 이름은 명명 규칙의 대문자 이름(`docs/db-naming-rule.md` 부록. 엔티티의 `@Table` · `@Column` 과 같다)으로 적고, SELECT 의 칸에는 별칭을 단다(2절 2번).
- 결과는 `Row` DTO 로만. `resultMap` 의 `association` · `collection` 으로 중첩하지 않는다.
- 공통 조건(지운 시즌 빼기, `CUR_YN = 'Y'`)은 같은 XML 안의 `<sql id>` 로 묶을 수 있다. 여러 기능이 같이 쓰는 공용 XML 은 만들지 않는다.

## 4. 테스트

- `ApiTestSupport` 를 상속한 API 테스트로 화면 경로를 불러 결과를 확인하거나, 매퍼를 `@Autowired` 해 직접 부른다. 프로파일은 `local,test`(H2).
- **조건 분기(`<if>` · `<choose>`)마다 한 번은 실행한다.** MyBatis 는 XML 의 SQL 이 틀려도 부르기 전까지 모른다.
- 데이터는 테스트 안에서 만든다(다른 테스트가 만든 데이터에 기대지 않는다).
- 페이지: 첫 페이지와 마지막 페이지, 전체 수가 맞는지 본다.
- H2 에서 통과해도 Oracle 에서 다를 수 있다. Oracle 확인(`docs/database.md`)의 목록에 이 매퍼의 화면을 더한다.

## 5. 자주 틀리는 것

- 결과를 엔티티로 받는다 → `Row` DTO.
- JPA 로 저장한 직후 같은 트랜잭션에서 매퍼로 읽어 새 줄이 안 보인다 → 읽기 전에 `entityManager.flush()`, 또는 저장과 조회를 나눈다.
- 표 이름 앞에 `${tablePrefix}` 를 빼먹었다 → 개발 서버(표 이름에 `DEV_` 가 붙는다)가 운영의 표를 읽는다. `FROM` · `JOIN` 뒤의 표 이름마다 붙인다(`TablePrefixTest` 가 검사한다. 값은 설정에서 오고 XML 을 읽을 때 바뀐다).
- 표 이름을 바꿨는데 XML 은 그대로다 → `OracleSchemaTest` 는 XML 을 보지 않는다. `src/main/resources/mapper` 에서 표 이름을 찾아 함께 고친다.
- NULL 파라미터로 Oracle 에서 "부적합한 열 유형: 1111" → `jdbc-type-for-null: 'NULL'` 설정을 확인한다.
- 목록에서 줄마다 매퍼를 다시 부른다(N+1) → 번호를 모아 `IN` 으로 한 번에(`Chunks.of`).
- `LIKE` 에 화면 값을 그대로 넣는다 → `%` · `_` 가 든 검색어도 동작은 하지만 뜻이 바뀐다. 필요하면 서비스에서 이스케이프하고 `ESCAPE '\'` 를 단다.
