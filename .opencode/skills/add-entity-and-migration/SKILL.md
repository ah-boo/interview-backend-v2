---
name: add-entity-and-migration
description: JPA 엔티티(테이블)를 새로 만들거나 컬럼을 추가·변경할 때 쓴다. Oracle 에서 깨지지 않게 하는 규칙, db/oracle/schema.sql · 설계 제약 · DB 명세서 재생성, 사내 DB 를 통째로 다시 만드는 절차를 담고 있다.
---

# 엔티티 추가·변경과 스키마 반영

local 은 H2(Oracle 호환 모드)라 Oracle 에서만 나는 문제가 로컬에서 안 보인다. 아래 규칙을 지키고 `OracleSchemaTest` 로 확인한다.

## 1. 엔티티 틀

모든 표가 새 DB 설계(글자 ID, `is_deleted`, 등록 · 수정 네 칸)를 따른다. 실제 예는 `agentconfig/Agent.java`, `user/PermissionAssignment.java` 다(2026-12-06 에 마지막 `IV_` 표를 걷어냈다).

```java
@Entity
@Table(name = "something",
        uniqueConstraints = @UniqueConstraint(name = "something_target_unique", columnNames = { "agent_id", "item_name" }),
        indexes = @Index(name = "something_agent_id_index", columnList = "agent_id"))
@Getter
@Setter
@NoArgsConstructor
public class Something extends AuditedRow {         // is_deleted 와 등록 · 수정 네 칸(stamp · touch 로 채운다)

    @Id
    @GeneratedValue(generator = "somethingId")
    @GenericGenerator(name = "somethingId", strategy = DatedIdGenerator.STRATEGY, parameters = {
            @Parameter(name = "sequence_name", value = "common_sequence"),
            @Parameter(name = "increment_size", value = "1"),
            @Parameter(name = DatedIdGenerator.PREFIX, value = "SMT") })   // 머리글자 3 + 날짜 8 + 번호 8
    @Column(name = "something_id", length = 20)
    private String id;

    @Column(name = "agent_id", nullable = false, length = 20)
    private String agentId;                         // 다른 표는 글자 ID 로만 가리킨다(@ManyToOne 금지)

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private SomethingStatus status;

    @Column(name = "item_name", length = 200)
    private String itemName;

    @Lob
    @Column(name = "body_text")
    private String bodyText;                        // 1000자를 넘을 수 있는 글

    @Lob
    @Convert(converter = JsonNodeConverter.class)
    @Column(name = "detail_json")
    private JsonNode detail;                        // JSON 모양 데이터
}
```

## 2. Oracle 주의점

| 규칙 | 이유 |
| --- | --- |
| 테이블 이름에 `IV_` 접두사를 붙이지 않는다(새 DB 설계의 이름. 2026-12-06 에 마지막 `IV_` 표를 걷어냈다) | 새 DB 설계(`docs/db-v2/`)를 따른다 |
| 테이블·컬럼·인덱스·유니크·시퀀스 이름은 **128자 이내** | Oracle 12.2 부터의 한도. `@Column(name=…)`, `@Index(name=…)`, `@UniqueConstraint(name=…)` 를 직접 적는다 |
| 예약어를 이름으로 쓰지 않는다: USER, COMMENT, SIZE, LEVEL, DATE, NUMBER, ROW, MODE, TYPE, FILE, ORDER, VALUE, KEY, TEXT, START, SESSION, RESOURCE, ACCESS ... | DDL·쿼리가 깨진다. `INTERVIEW_TYPE`, `ROW_NO`, `SOURCE_KIND`, `QUESTION_TEXT`, `ORDER_NO` 처럼 바꾼다 |
| PK 는 새 DB 설계의 글자 ID(`common.DatedIdGenerator` 와 공유 시퀀스. `agentconfig/Agent.java` 를 본뜬다). `GenerationType.IDENTITY`, `AUTO` 금지 | Oracle·H2 모두에서 같은 동작 |
| 문자열 `length` 는 **1000 이하**. 더 길면 `@Lob` | VARCHAR2 한도는 4000바이트, 한글은 3바이트 |
| 자유 입력 문자열 컬럼에 `nullable = false` 를 걸지 않는다 | Oracle 에서 빈 문자열은 NULL 이라 `""` 저장이 실패한다 |
| enum 은 `@Enumerated(EnumType.STRING)`, `length = 20` 정도 | 순서(ORDINAL)로 저장하면 값 추가 때 깨진다 |
| `boolean` 칸은 이름을 `is_…` 로 하고 `@Convert(converter = YnConverter.class)` 를 단다 | `Y` · `N` 한 글자로 저장한다(설계의 CHECK) |
| 시각은 `LocalDateTime`, 날짜는 `LocalDate`. 컬럼 이름은 `…_AT`, `…_DT` | `DATE` 를 이름으로 못 쓴다. 시간대는 `Times` 가 처리한다 |
| `@ManyToOne` / `@OneToMany` 를 쓰지 않는다 | 이 레포의 규칙(패키지 간 결합, 지연 로딩 문제 방지). FK 제약도 만들지 않는다 |
| JSON 은 CLOB + `JsonNodeConverter`. DB 에서 JSON 내부를 조건으로 조회하지 않는다 | Oracle 버전에 따라 JSON 함수가 다르다. 조회 조건이 될 값은 별도 컬럼으로 뺀다 |
| CLOB 컬럼을 `where`, `order by`, `distinct`, `group by` 에 쓰지 않는다 | Oracle 이 허용하지 않는다 |

쿼리를 함께 만든다면:

- 저장 · 한 표 조회는 JPQL·파생 쿼리·`Specification`. 여러 표를 묶는 조회는 MyBatis 조회 매퍼(skill `add-query-mapper`). 그 밖의 SQL 은 쓰지 않는다.
- 표 · 칸 이름을 바꾸면 매퍼 XML(`src/main/resources/mapper`)에서 그 이름을 찾아 함께 고친다. `OracleSchemaTest` 는 XML 을 보지 않는다.
- `IN (:ids)` 는 `Chunks.of(ids)` 로 나눈다(1000개 한도).
- 빈 문자열과의 비교(`= ''`)에 기대지 않는다. 파라미터가 null 일 수 있는 조건은 `Specification` 으로 조립한다.
- 대량 삭제는 `@Modifying(clearAutomatically = true, flushAutomatically = true) @Query("delete from …")`.

## 3. 리포지토리

- 엔티티와 같은 패키지에 **최상위 인터페이스**로 만든다(다른 클래스 안의 중첩 인터페이스는 Spring Data 가 찾지 못한다).
- `extends JpaRepository<Something, String>`, 조건 조합이 필요하면 `JpaSpecificationExecutor<Something>` 도.

## 4. 스키마 반영

```bash
./gradlew generateOracleSchema      # db/oracle/schema.sql 을 다시 만든다 (DB 연결 불필요)
./gradlew test --tests '*OracleSchemaTest*'
```

- 엔티티의 `@Table` · 시퀀스 이름과 `schema.sql` 에는 환경 접두사(`DEV_`)를 적지 않는다. 접두사는 설정(`app.db.table-prefix`)이 붙인다. 개발 DB 에 돌릴 스크립트는 `./gradlew generatePrefixedSchema` 로 만든다(`build/db/oracle-prefixed`).
- `schema.sql` 은 손으로 고치지 않는다. 병합 충돌이 나면 양쪽 엔티티를 살린 뒤 다시 생성한다.
- `OracleSchemaTest` 가 검사하는 것: 옛 접두사 `IV_` 를 쓰지 않았는지, 이름 128자, 예약어, VARCHAR 길이 1000, `schema.sql` 이 엔티티와 같은지.
- local DB(`./data/`. 표 이름 앞에 `DEV_` 가 붙는다)는 `ddl-auto=update` 라 **컬럼 추가**는 자동 반영된다. 이름 변경·삭제·타입 변경은 반영되지 않으니 `data/` 를 지우고 다시 띄운다.

## 5. 사내 DB 에 반영 (통째로 다시 만들기)

2026-12-15 부터 사내 DB 는 지운 뒤 통째로 다시 만든다(`docs/database.md` 3장). ALTER 문이나 변경 SQL(`db/oracle/changes/`)을 만들지 않는다.

1. `./gradlew generateOracleSchema generateDesignConstraints` 로 `schema.sql` · `design-constraints.sql` 을 다시 만든다.
2. 표 · 칸 · 제약 · 칸 설명이 바뀌었으면 설계 SQL(`docs/db-v2/20261204/*.sql`)도 같이 고친다(제약은 여기서 나오고, 명세서의 칸 설명도 여기 `COMMENT` 에서 읽는다). 새 칸은 순서에 맞는 자리에 넣는다: 기본 키 → 외래 키 → 구분자 → 나머지 → 공통 다섯 칸(`created_by` · `created_at` · `updated_by` · `updated_at` · `is_deleted`).
3. 레포 맨 위에서 `python db/oracle/gen_db_spec.py` 로 `docs/db-spec-oracle.md` 를 다시 만든다.
4. 표를 더하거나 없앴으면 `db/oracle/reset-app-tables.sql` 의 목록을 고친다(없앤 표는 목록에 남긴다).
5. 사내에서 `reset-app-tables.sql` → `schema.sql` → `design-constraints.sql` 순으로 돌린다(데이터가 모두 사라진다).

## 6. 체크리스트

- [ ] 이름 규칙(`IV_` 접두사 없음, 128자, 예약어 아님)을 지켰다
- [ ] 글자 ID PK(`DatedIdGenerator`)
- [ ] 문자열 길이 1000 이하 또는 `@Lob`
- [ ] 연관 매핑 없이 id 로만 가리킨다
- [ ] `./gradlew generateOracleSchema` 를 돌려 `schema.sql` 을 함께 커밋한다
- [ ] 설계 SQL(`docs/db-v2/20261204/*.sql`)과 `design-constraints.sql` · `docs/db-spec-oracle.md` 를 맞췄다
- [ ] 표를 더하거나 없앴으면 `reset-app-tables.sql` 목록을 고쳤다
- [ ] `docs/database.md` 의 테이블 표를 고쳤다
- [ ] local 화면에 보여야 하면 그 기능의 견본(`newgrad.NewGradSeed`, `experienced.ExperiencedSeed`. 질문 유형은 `seed/LocalSeedRunner`. 사람은 `resources/people/` 의 견본)에 가짜 데이터를 더했다
- [ ] `./gradlew build` 통과
