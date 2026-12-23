---
name: add-entity-and-migration
description: JPA 엔티티(테이블)를 새로 만들거나 컬럼을 추가·변경할 때 쓴다. Oracle 에서 깨지지 않게 하는 규칙, db/oracle/schema.sql · 설계 제약 · DB 명세서 재생성, 사내 DB 를 통째로 다시 만드는 절차를 담고 있다.
---

# 엔티티 추가·변경과 스키마 반영

local 은 H2(Oracle 호환 모드)라 Oracle 에서만 나는 문제가 로컬에서 안 보인다. 아래 규칙을 지키고 `OracleSchemaTest` 로 확인한다.

## 1. 엔티티 틀

모든 표가 새 DB 설계(글자 ID, `DEL_YN`, 등록 · 수정 네 칸)와 **명명 규칙(`docs/db-naming-rule.md`. 2026-12-17)**을 따른다. 이름은 짓지 않고 찾는다: 표 · 칸 이름은 규칙 문서의 부록 A · B 에 먼저 올리고(약어는 3장의 사전에서 고른다. 사전에 없는 낱말이면 사람에게 묻는다), `python db/naming/build_names.py` 로 `db/naming/*.tsv` 를 다시 만든 뒤 엔티티에 적는다. 실제 예는 `agentconfig/entity/Agent.java`, `user/entity/PermissionAssignment.java` 다(2026-12-06 에 마지막 `IV_` 표를 걷어냈다).

```java
@Entity
@Table(name = "ITV_SMTH_MST",                       // ITV_ + 영역(NEW · EXP · 없음) + 주제 + 끝말(MST · INFO · DTL · ITM · SET). 26자까지
        indexes = @Index(name = "IX_ITV_SMTH_MST_01", columnList = "AGENT_ID"))   // IX_표_번호. 유니크는 쓰지 않는다
@Getter
@Setter
@NoArgsConstructor
public class Something extends AuditedRow {         // DEL_YN 와 등록 · 수정 네 칸(stamp · touch 로 채운다)

    @Id
    @GeneratedValue(generator = "somethingId")
    @GenericGenerator(name = "somethingId", strategy = DatedIdGenerator.STRATEGY, parameters = {
            @Parameter(name = "sequence_name", value = "ITV_CMN_SEQ"),
            @Parameter(name = "increment_size", value = "1"),
            @Parameter(name = DatedIdGenerator.PREFIX, value = "SMT") })   // 머리글자 3 + 날짜 8 + 번호 8
    @Column(name = "SMTH_ID", length = 20)
    private String id;

    @Column(name = "AGENT_ID", nullable = false, length = 20)
    private String agentId;                         // 다른 표는 글자 ID 로만 가리킨다(@ManyToOne 금지)

    @Enumerated(EnumType.STRING)
    @Column(name = "SMTH_STAT", nullable = false, length = 20)
    private SomethingStatus status;

    @Column(name = "ITM_NM", length = 200)
    private String itemName;

    @Lob
    @Column(name = "BODY_TXT")
    private String bodyText;                        // 1000자를 넘을 수 있는 글

    @Lob
    @Convert(converter = JsonNodeConverter.class)
    @Column(name = "DTL_JSON")
    private JsonNode detail;                        // JSON 모양 데이터
}
```

## 2. Oracle 주의점

| 규칙 | 이유 |
| --- | --- |
| 표 이름은 `ITV_` 로 시작하는 대문자 이름, **26자 이내**. 칸 이름은 **30자 이내** | 명명 규칙(`docs/db-naming-rule.md`). 개발 DB 의 접두사 `DEV_` 를 붙여도 30자다. `@Table(name=…)`, `@Column(name=…)`, `@Index(name=…)` 를 대문자로 직접 적는다 |
| 이름의 낱말은 모두 약어 사전(`db/naming/abbreviations.tsv`)에 있어야 한다. 새 약어를 짓지 않는다 | 같은 낱말이 표마다 다른 약어가 되지 않게 한다. `OracleSchemaTest` 가 사전에 없는 낱말을 잡는다 |
| 칸 이름의 끝말: `_ID` · `_NO` · `_NM` · `_CD` · `_TYPE` · `_STAT` · `_DT`(날짜 · 시각 모두) · `_YN` · `_CNT` · `_SEQ` · `_TXT` | 규칙 2.3절. 한 낱말 칸(`TRACK` 등)은 끝말 없이 쓴다 |
| **사람 이름 · 메일 · 전화번호 · 주민번호 · 계좌번호 · 생일 칸은 `…_ENC` · `…_HASH` 칸(둘 다 `length = 300`)과 함께 만든다.** 원래 칸 바로 아래에 둔다. NULL 을 허용하고 비워 둔다. 저장 · 조회 코드는 평문 칸만 쓴다. 예: `newgrad/applicant/entity/NewGradApplicant.java` 의 `name` · `nameEncrypted` · `nameHash` | 2026-12-17 결정(규칙 문서 2.6절). 암호화는 사내에서 붙인다. `PersonalColumnTest` 가 빠진 칸을 잡는다 |
| **유니크(UK)를 쓰지 않는다**: `unique = true`, `@UniqueConstraint`, 설계 SQL 의 `UNIQUE` 모두 금지 | 2026-12-17 결정. 겹치면 안 되는 값은 서버가 저장 전에 조회로 확인한다(예: `persona/service/PersonaService`, `user/service/GrantService`). 빨리 찾아야 하면 일반 인덱스를 둔다 |
| 제약 · 인덱스 이름: `PK_표`, `CK_표_번호`, `IX_표_번호`(번호 두 자리) | 규칙 2.5절. 번호는 설계 SQL 에 적힌 순서다 |
| 예약어를 이름으로 쓰지 않는다: USER, COMMENT, SIZE, LEVEL, DATE, NUMBER, ROW, MODE, TYPE, FILE, ORDER, VALUE, KEY, TEXT, START, SESSION, RESOURCE, ACCESS ... | DDL·쿼리가 깨진다. `INTV_TYPE_CD`, `SORT_SEQ`, `ORGN_TYPE`, `QST_TXT` 처럼 끝말을 붙인 이름을 쓴다 |
| PK 는 새 DB 설계의 글자 ID(`common.DatedIdGenerator` 와 공유 시퀀스. `agentconfig/entity/Agent.java` 를 본뜬다). `GenerationType.IDENTITY`, `AUTO` 금지 | Oracle·H2 모두에서 같은 동작 |
| 문자열 `length` 는 **1000 이하**. 더 길면 `@Lob` | VARCHAR2 한도는 4000바이트, 한글은 3바이트 |
| 자유 입력 문자열 컬럼에 `nullable = false` 를 걸지 않는다 | Oracle 에서 빈 문자열은 NULL 이라 `""` 저장이 실패한다 |
| enum 은 `@Enumerated(EnumType.STRING)`, `length = 20` 정도 | 순서(ORDINAL)로 저장하면 값 추가 때 깨진다 |
| `boolean` 칸은 이름을 `…_YN` 으로 하고 `@Convert(converter = YnConverter.class)` 를 단다 | `Y` · `N` 한 글자로 저장한다(설계의 CHECK) |
| 시각은 `LocalDateTime`, 날짜는 `LocalDate`. 컬럼 이름은 둘 다 `…_DT` | `DATE` 를 이름으로 못 쓴다. 시간대는 `Times` 가 처리한다 |
| `@ManyToOne` / `@OneToMany` 를 쓰지 않는다 | 이 레포의 규칙(패키지 간 결합, 지연 로딩 문제 방지). 외래 키 제약도 걸지 않는다(2026-12-22 결정). 다른 표를 가리키는 칸은 설계 SQL 에 `-- 참조(제약 없음): 표(칸) -> 표(칸)` 주석으로 적는다. 테스트 DB 에만 외래 키로 걸려, 부모 없는 줄을 쓰면 테스트가 실패한다 |
| JSON 은 CLOB + `JsonNodeConverter`. DB 에서 JSON 내부를 조건으로 조회하지 않는다 | Oracle 버전에 따라 JSON 함수가 다르다. 조회 조건이 될 값은 별도 컬럼으로 뺀다 |
| CLOB 컬럼을 `where`, `order by`, `distinct`, `group by` 에 쓰지 않는다 | Oracle 이 허용하지 않는다 |

쿼리를 함께 만든다면:

- 저장 · 한 표 조회는 JPQL·파생 쿼리·`Specification`. 여러 표를 묶는 조회는 MyBatis 조회 매퍼(skill `add-query-mapper`). 그 밖의 SQL 은 쓰지 않는다.
- 표 · 칸 이름을 바꾸면 매퍼 XML(`src/main/resources/mapper`)에서 그 이름을 찾아 함께 고친다. 표 이름은 `TablePrefixTest`, 칸 이름은 `MapperColumnTest` 가 `schema.sql` 과 비교한다(2026-12-17). 별칭과 뜻이 맞는지는 그 문장을 돌리는 테스트가 있어야 잡힌다.
- `IN (:ids)` 는 `Chunks.of(ids)` 로 나눈다(1000개 한도).
- 빈 문자열과의 비교(`= ''`)에 기대지 않는다. 파라미터가 null 일 수 있는 조건은 `Specification` 으로 조립한다.
- 대량 삭제는 `@Modifying(clearAutomatically = true, flushAutomatically = true) @Query("delete from …")`.

## 3. 리포지토리

- 엔티티는 그 업무의 `entity` 폴더(키 `…Key` 도), 리포지토리는 `repository` 폴더에 **최상위 인터페이스**로 만든다(다른 클래스 안의 중첩 인터페이스는 Spring Data 가 찾지 못한다).
- `extends JpaRepository<Something, String>`, 조건 조합이 필요하면 `JpaSpecificationExecutor<Something>` 도.

## 4. 스키마 반영

```bash
./gradlew generateOracleSchema      # db/oracle/schema.sql 을 다시 만든다 (DB 연결 불필요)
./gradlew test --tests '*OracleSchemaTest*'
```

- 엔티티의 `@Table` · 시퀀스 이름과 `schema.sql` 에는 환경 접두사(`DEV_`)를 적지 않는다. 접두사는 설정(`app.db.table-prefix`)이 붙인다. 개발 DB 에 돌릴 스크립트는 `./gradlew generatePrefixedSchema` 로 만든다(`build/db/oracle-prefixed`).
- `schema.sql` 은 손으로 고치지 않는다. 병합 충돌이 나면 양쪽 엔티티를 살린 뒤 다시 생성한다.
- `OracleSchemaTest` 가 검사하는 것: 명명 규칙(`ITV_` 시작, 대문자, 표 26자 · 칸 30자, 규칙 문서에 올린 이름, 약어 사전에 있는 낱말, 인덱스 · 시퀀스 이름 모양), 유니크가 없는지, 예약어, VARCHAR 길이 1000, 칸 순서(기본 키 → … → 공통 다섯 칸), `schema.sql` 이 엔티티와 같은지. 개인정보 칸의 `_ENC` · `_HASH` 는 `PersonalColumnTest` 가 본다.
- local DB(`./data/`. 표 이름 앞에 `DEV_` 가 붙는다)는 `ddl-auto=update` 라 **컬럼 추가**는 자동 반영된다. 이름 변경·삭제·타입 변경은 반영되지 않으니 `data/` 를 지우고 다시 띄운다.

## 5. 사내 DB 에 반영 (통째로 다시 만들기)

2026-12-15 부터 사내 DB 는 지운 뒤 통째로 다시 만든다(`docs/database.md` 3장). ALTER 문이나 변경 SQL(`db/oracle/changes/`)을 만들지 않는다.

1. `./gradlew generateOracleSchema generateDesignConstraints` 로 `schema.sql` · `design-constraints.sql` · `check-references.sql` 을 다시 만든다.
2. 표 · 칸 · 제약 · 칸 설명 · 기본값(DEFAULT)이 바뀌었으면 설계 SQL(`docs/db-v2/20261204/*.sql`)도 같이 고친다(제약 · 기본값은 여기서 나오고, 명세서의 칸 설명도 여기 `COMMENT` 에서 읽는다). 새 칸은 순서에 맞는 자리에 넣는다: 기본 키 → 다른 표를 가리키는 칸 → 구분자 → 나머지 → 공통 다섯 칸(`REG_ID` · `REG_DT` · `UPD_ID` · `UPD_DT` · `DEL_YN`).
3. 레포 맨 위에서 `python db/oracle/gen_db_spec.py` 로 `docs/db-spec-oracle.md` 를 다시 만든다.
4. 표를 더하거나 없앴거나 이름을 바꿨으면 `db/oracle/reset-app-tables.sql` 의 목록을 고친다(없앤 표 · 옛 이름은 목록에 남긴다).
5. 사내에서 서버를 모두 끄고 `reset-app-tables.sql` → `schema.sql` → `design-constraints.sql` 순으로 돌린다(데이터가 모두 사라진다).

## 6. 체크리스트

- [ ] 이름을 규칙 문서(`docs/db-naming-rule.md` 부록 A · B)에 올리고 `python db/naming/build_names.py` 를 돌렸다(약어는 사전에서. 예약어 아님)
- [ ] 개인정보 칸(사람 이름 · 메일 · 전화번호 · 주민번호 · 계좌번호 · 생일)이면 `_ENC` · `_HASH` 칸을 함께 만들었다(비워 둔다)
- [ ] 유니크를 쓰지 않았다(겹침은 서버가 저장 전에 확인한다)
- [ ] 새 표면 설계 SQL 의 표 설명을 `논리명. 한 줄이 무엇인가 · 생기는 때` 꼴로 썼고, 규칙 문서 부록 A 에 같은 논리명으로 올렸다
- [ ] 설계 SQL 의 칸 설명을 `논리명. 설명` 꼴로 썼다(논리명은 짧은 명사, 20자까지. 값 목록 · 넣는 때는 설명에). 고친 칸의 설명이 지금 코드와 맞는다
- [ ] 글자 ID PK(`DatedIdGenerator`)
- [ ] 문자열 길이 1000 이하 또는 `@Lob`
- [ ] 연관 매핑 없이 id 로만 가리킨다
- [ ] `./gradlew generateOracleSchema` 를 돌려 `schema.sql` 을 함께 커밋한다
- [ ] 설계 SQL(`docs/db-v2/20261204/*.sql`)과 `design-constraints.sql` · `docs/db-spec-oracle.md` 를 맞췄다
- [ ] 표를 더하거나 없앴으면 `reset-app-tables.sql` 목록을 고쳤다
- [ ] `docs/database.md` 의 테이블 표를 고쳤다
- [ ] local 화면에 보여야 하면 그 기능의 견본(`newgrad.common.service.NewGradSeed`, `experienced.sync.service.ExperiencedSeed`. 질문 유형은 `seed/LocalSeedRunner`. 사람은 `resources/people/` 의 견본)에 가짜 데이터를 더했다
- [ ] `./gradlew build` 통과
