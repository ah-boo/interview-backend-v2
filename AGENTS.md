# AGENTS.md — interview-backend

면접 지원 서비스의 백엔드(Spring). 이 파일은 AI 코딩 도구가 작업 전에 읽는 규칙이다. 사람에게도 같은 규칙이다.
답변·주석·문서·오류 메시지는 **한국어**, 코드 식별자는 영어로 쓴다.

## 1. 스택 (바꾸지 않는다)

Java 8 · Spring Boot 2.7.5 · Gradle 7.5.1(wrapper) · Spring Data JPA(Hibernate 5.6) · MyBatis(조회 전용, `mybatis-spring-boot-starter` 2.3.2) · Oracle(운영) / H2 Oracle 호환 모드(local·test)
· Redis Sentinel · JWT(jjwt 0.11.5) · Apache POI 5.2.3 · springdoc-openapi-ui 1.7.0(API 문서 화면) · ShedLock 4.48.0(주기 작업의 잠금) · Lombok · JUnit 5

- **쓰기는 JPA, 여러 표를 묶는 조회는 MyBatis** 로 나눈다(2026-12-04 결정. 새 DB 설계가 표 51개(2026-12-18 에 경력 JD 와 신입 다시 만들기 예약, 2026-12-23 에 신입 JD 와 프롬프트를 더해 55개) · 표 사이 참조 66개로 정규화되어 조인이 많은 목록 · 검색 · 집계를 JPQL 만으로 쓰기 어렵다). 어느 쪽에 무엇을 쓰는지와 지킬 것은 2.1절. MyBatis 는 사내 다른 프로젝트가 이미 쓰고 있어 사내 미러에 있다. 의존성과 설정은 첫 매퍼(면접위원 권한의 근거. `experienced.common.mapper.ExperiencedGrantQueryMapper` · `newgrad.common.mapper.NewGradGrantQueryMapper`)를 만들 때 더했다(2026-12-06).

## 2. 금지 사항

- **Java 8 문법만.** `var`, `record`, text block(`"""`), switch 식, `List.of`/`Map.of`, `String.isBlank()`, `Optional.isEmpty()`, `stream().toList()` 금지. `javax.*` 를 쓴다(`jakarta.*` 아님).
- **SQL 은 MyBatis XML 매퍼의 조회에만 쓴다.** `@Query(nativeQuery = true)`, `JdbcTemplate`, `createNativeQuery`, MyBatis 애너테이션 SQL(`@Select` 등), MyBatis 로 하는 쓰기(`insert` · `update` · `delete`)는 쓰지 않는다. 쓰기와 한 표 조회는 JPA(파생 쿼리 · JPQL · `Specification`)로 한다. 규칙은 2.1절. 예외 한 곳: `common/JobConfig` 가 주기 작업 잠금(ShedLock)의 `LockProvider` 에 넘기려고 `JdbcTemplate` 을 만든다(SQL 은 라이브러리 안에 있고 우리가 쓰지 않는다. 표 이름의 접두사는 거기서 붙인다). 다른 곳에서는 만들지 않는다.
- **Oracle 에서 깨지는 것 금지** (이름 규칙과 VARCHAR 길이는 `OracleSchemaTest` 가 검사한다):
  - **표 · 칸 · 제약 · 인덱스 이름은 명명 규칙(`docs/db-naming-rule.md`. 2026-12-17 확정)을 따른다.** 표는 `ITV_` + 영역(`NEW` 신입 · `EXP` 경력 · 없음) + 주제 + 끝말(`MST` · `INFO` · `DTL` · `ITM` · `SET`)이고 26자까지, 칸은 대문자 약어 + 종류 끝말(`_ID` · `_NO` · `_NM` · `_CD` · `_TYPE` · `_STAT` · `_DT` · `_YN` · `_CNT` · `_SEQ` · `_TXT`)이고 30자까지다. 공통 칸은 `REG_ID` · `REG_DT` · `UPD_ID` · `UPD_DT` · `DEL_YN`(표의 맨 끝), 제약 · 인덱스는 `PK_표` · `CK_표_번호` · `IX_표_번호`(유니크와 **외래 키는 걸지 않는다**. 외래 키는 2026-12-22 결정. 가리키는 관계는 설계 SQL 의 `-- 참조(제약 없음)` 주석으로 적는다. DB 가 막지 않으므로 밖에서 받은 ID 는 저장 전에 확인하고, 다른 표가 가리키는 줄은 실제로 지우지 않는다: `docs/database.md` 3장 "참조 점검"), 시퀀스는 `ITV_NEW_SEQ` · `ITV_EXP_SEQ` · `ITV_QST_SEQ` · `ITV_CMN_SEQ` 다.
  - **이름을 지어내지 않는다. 사전을 먼저 본다.** 약어는 `db/naming/abbreviations.tsv`(규칙 문서 3장)에서 고르고, 새 표 · 칸 이름은 규칙 문서의 부록 A · B 에 올린 뒤 `python db/naming/build_names.py` 로 `db/naming/names.tsv` 를 다시 만든다. 사전에 없는 낱말이 필요하면 사람에게 묻는다(`OracleSchemaTest` 가 사전 · 문서에 없는 이름을 막는다).
  - **개인정보 칸은 `_ENC`(암호문) · `_HASH`(해시) 칸과 함께 만든다**(2026-12-17 결정. 규칙 문서 2.6절): 사람 이름 · 메일 · 전화번호 · 주민번호 · 계좌번호 · 생일. 예: `NM` → `NM_ENC` · `NM_HASH`, 둘 다 `VARCHAR2(300 CHAR)`, NULL 허용. **지금은 칸만 두고 비워 둔다. 개발은 평문 칸으로 한다**(새 칸을 채우거나 읽는 코드를 만들지 않는다. 암호화와 평문 칸 삭제는 사내에서 한다: `docs/database.md`). `PersonalColumnTest` 가 검사한다. 새 `_NM` 칸은 사람 이름인지 먼저 정한다.
  - **유니크(UK)를 쓰지 않는다**(2026-12-17 결정): `unique = true`, `@UniqueConstraint`, 설계 SQL 의 `UNIQUE` 제약 · 유니크 인덱스 모두. 겹치면 안 되는 값은 서버가 저장 전에 조회로 확인하고(한 서버 안에서는 잠금으로 차례를 세운다), 찾는 속도가 필요하면 일반 인덱스를 둔다. DB 가 겹침을 막지 않으므로 서버를 여러 대 띄우면 겹칠 수 있다(`docs/setup.md`).
  - **칸의 기본값(DEFAULT)은 설계 SQL 에 적는다.** `design-constraints.sql` 이 `ALTER TABLE … MODIFY (칸 DEFAULT 값)` 으로 DB 에 건다(2026-12-17). 엔티티의 처음 값과 같게 둔다.
  - **환경 접두사(개발 · 로컬 `DEV_`)는 설정으로만 붙는다**(2026-12-07. 개발과 운영이 같은 DB 계정을 쓴다). 엔티티의 `@Table` · 시퀀스 이름, 원본 스크립트(`db/oracle`), 설계 문서에는 접두사를 적지 않는다. 값은 `app.db.table-prefix`(`DB_TABLE_PREFIX`. dev · local 의 기본 `DEV_`, prod · 테스트는 빈 값) 하나이고 `common/TablePrefixConfig` 가 JPA 와 MyBatis 에 넣는다. **매퍼 XML 의 표 이름 앞에는 늘 `${tablePrefix}` 를 쓴다**(`FROM ${tablePrefix}ITV_NEW_APLCNT_MST a`. `TablePrefixTest` 가 검사한다. 채용 시스템 뷰 매퍼는 예외다: 2.1절). 개발 DB 에 돌릴 스크립트는 `./gradlew generatePrefixedSchema` 로 만든다(`build/db/oracle-prefixed`).
  - **표 · 칸 설명(`COMMENT ON TABLE` · `COMMENT ON COLUMN`)은 `논리명. 설명` 꼴로 쓴다**(2026-12-17): 첫 마침표 앞이 논리명이다. 표 설명에는 한 줄이 무엇인지 · 생기는 때 · 비슷한 표와의 차이를 적는다. 논리명은 짧은 명사로 쓰고(`에이전트 ID`, `실패 까닭`. 문장 · 값 목록 · 괄호를 넣지 않는다. 20자까지), 값 목록 · 누가 언제 넣는지 · 쓰이는 곳은 설명에 적는다. 같은 칸은 표가 달라도 같은 논리명을 쓴다(파일 · 뷰의 열 이름을 그대로 옮긴 칸은 그 이름). 코드가 바뀌어 값 목록 · 넣는 때 · 지시문 판이 달라지면 설명도 함께 고친다. 논리명이 비었거나 길면 `gen_db_spec.py` 가 멈춘다.
  - **이미 있는 표 · 칸을 쓸 때는 이름을 추측하지 않는다**(2026-12-17): 약어 이름은 뜻이 보이지 않는다(`STRT_DT` 시작 시각, `STRT_ID` 시작을 누른 사람). 쓰기 전에 `python db/naming/find.py 낱말`(한글 뜻 · 옛 이름 · 새 이름 · 표 이름)로 찾고 칸 설명의 값 목록 · 넣는 때 · 쓰임을 읽는다. 없으면 지어내지 않는다. 절차는 skill `find-db-column`.
  - 예약어를 이름으로 쓰지 않는다: USER, COMMENT, SIZE, LEVEL, DATE, NUMBER, ROW, MODE, TYPE, FILE, ORDER, VALUE ... (`INTV_TYPE_CD`, `SORT_SEQ`, `ORGN_TYPE` 처럼 끝말을 붙인다)
  - PK 는 새 DB 설계의 글자 ID(머리글자 3 + 날짜 8 + 번호 8, `common.DatedIdGenerator` 와 공유 시퀀스)다. 기준 표는 설계의 키를 그대로 쓴다(예: `ITV_PERM_MST.PERM_CD`). `IDENTITY` 금지.
  - `VARCHAR` 길이는 1000 이하(한글 3바이트 × 1000 < Oracle 한도 4000바이트). 더 길면 `@Lob`. 예외: 경력 JD(`ITV_EXP_JD_MST`)의 담당업무 · 필요역량 · 우대역량 세 칸은 사용자 결정으로 `VARCHAR2(4000 BYTE)`(`columnDefinition`. 한글 약 1333자)이고, 넣는 쪽이 UTF-8 바이트 길이를 재서 넘으면 멈춘다(2026-12-18).
  - 빈 문자열은 Oracle 에서 NULL 이다. 자유 입력 문자열 컬럼에 `nullable = false` 를 걸지 않는다. `'' = ''` 같은 비교에 기대지 않는다.
  - `IN (...)` 에 1000개 넘게 넣지 않는다 → `Chunks.of(ids)` 로 나눈다.
  - **사내에 이미 있는 표는 예외다**(2026-12-18): 사내 사람 · 부서 표 `USERS` · `DEPARTMENT` 를 흉내 낸 엔티티(`user.entity.HrUser` · `HrDepartment`)는 표 · 칸 이름이 사내 그대로이고(명명 규칙 · `_ENC` · `_HASH` 를 따르지 않는다) `@InhouseTable` · `@Immutable` 을 붙인다. `schema.sql` · 설계 제약 · `reset-app-tables.sql` 과 그 검사에서 빠지고, 개발 DB 용 스크립트는 `db/oracle/inhouse/hr-tables.sql`, 검사는 `InhouseTableTest` 다. 환경 접두사는 다른 표처럼 붙는다. 읽기만 한다(`docs/database.md` "사내 표"). 주기 작업의 잠금 표 `SHEDLOCK`(2026-12-22. ShedLock 라이브러리의 표. 엔티티 `common.SchedulerLockRow`, 스크립트 `db/oracle/inhouse/shedlock.sql`)도 같은 예외다. 이 표는 라이브러리가 읽고 쓰고, 우리 코드는 엔티티로 읽지도 쓰지도 않는다(`docs/database.md` "주기 작업의 잠금 표").
  - **모든 표가 새 DB 설계의 규칙을 따른다**(2026-12-06 에 마지막 `IV_` 표를 걷어냈다. 지금 DB 의 정본은 `db/oracle/schema.sql` · `db/oracle/design-constraints.sql` 이다. `docs/db-v2/20261204/` 의 SQL 파일은 `design-constraints.sql` 을 만드는 입력이고 글 문서는 지난 설계 기록이다). 예 · 아니오는 `YnConverter`. 새 표도 같은 규칙으로 만든다(`OracleSchemaTest` 가 모든 표를 이 규칙으로 검사한다).
  - **새 구상(`docs/db-v2/20261204/`)이 있는 표는 그 구상에서 나왔다**(2026-12-05. 그 뒤의 바뀜은 `docs/database.md` 에 있고 폴더의 글 문서는 원칙적으로 고치지 않는다. 다만 신입 면접 일정 문서는 2026-12-21 ~ 22 의 올리기 규칙을 2.1절에 덧붙였다. 예전 설계 `docs/db-v2/db-design.md` 등은 2026-12-15 에 지웠다). 지금은 `persona`, 에이전트 관리의 여섯 표(`docs/db-v2/20261204/agent-db.md`)와 프롬프트 표 `ITV_PROMPT_MST`(2026-12-23), 신입 다시 만들기 예약 표 `ITV_NEW_REGEN_SCHD`, 권한 표 둘(`system-db.sql`), 신입의 채용 시즌과 지원자 표 아홉(`docs/db-v2/20261204/new-grad-db.md`. 2026-12-23 에 신입 JD `ITV_NEW_JD_MST` 를 더했다. 지원자와는 지원부문 · 지원직군으로만 맞춘다(시즌마다 두지 않고 최신 것만 둔다). 데이터는 `db/newgrad-jd/` 의 md 에서 만든 INSERT 문으로 넣는다. 리포트 · 질문에는 2026-12-24 부터 쓴다: Agent 가 `GET /internal/v1/jobs/{지원자 pk}/jd` 로 읽어 간다. `NewGradAgentLookup.jobDescription`), 신입 면접 일정의 표 셋(`docs/db-v2/20261204/new-grad-schedule-db.md`), 신입 질문 만들기의 표 다섯(`docs/db-v2/20261204/new-grad-generation-db.md`), 경력의 지원자 표 일곱과 불러오기 표 둘· 첨부파일 표 · 면접 일정 표 둘 · 질문 만들기의 표 다섯 · 면접 중 · 뒤의 표 일곱(`docs/db-v2/20261204/experienced-db.sql` 의 25개 모두. 2026-12-18 에 경력 JD `ITV_EXP_JD_MST` 를 더했다. 지원자의 코드 넷이 모두 맞는 JD 를 Agent 가 사전 리포트 · 질문을 만들 때 조회로 읽어 간다(API 명세 18.5. 기술면접에만 쓴다) `ExpJobDescriptions`. 면접 방 · 받아 적기 · 리포트 작업 · 메일 발송도 `experienced` 패키지가 이 표로 스스로 돌린다. 아래 `experienced` 줄)이다. 글자 ID(머리글자 3 + 날짜 8 + 번호 8, `common.DatedIdGenerator` 와 공유 시퀀스 넷), 지우기는 줄을 지우지 않고 `DEL_YN` 를 `Y` 로, 등록 · 수정 네 칸은 비우지 않는다(서버가 넣은 줄은 `SYSTEM`).
- **엔티티 사이에 `@ManyToOne` 등 연관을 걸지 않는다.** 다른 엔티티는 `Long xxxId`(글자 ID 인 표는 `String xxxId`)로만 가리킨다(기능 패키지 간 결합과 지연 로딩 문제를 피한다).
- JSON 모양 데이터(profile, summary, content, scores)는 `@Lob @Convert(converter = JsonNodeConverter.class)` 로 CLOB 에 저장한다.
- **블라인드 항목(성별, 생년월일, 가족, 주소 등)을 저장·응답·Agent 요청에 넣지 않는다.** Agent 로 가는 DTO(`agent/dto/AgentDtos`)와 방 context 에 면접자 이름·수험번호를 넣지 않는다. 예외 하나(2026-12-24, API 명세 18.1 · 18.5): 신입 · 경력의 새 Agent 경로(`agent/dto/NewGradAgentDtos`)는 지원자 pk(신입 `시즌 ID:접수번호`, 경력 지원자 번호)를 보낸다. 접수번호 · 지원자 번호는 이 pk 로만 가고 프로필 · 다른 칸에는 넣지 않으며, 이름은 어디에도 넣지 않는다(Agent 가 AI 에 넣기 전에 pk 를 빼던 것은 2026-12-29 에 없앴다. 지금은 pk 가 AI 지시문에 들어가고, 그대로 두기로 했다(2026-12-29 사용자 결정: 번호만으로는 사람을 알 수 없고 블라인드 항목이 아니다). API 명세 18장 머리말). 바꿨으면 `BlindFieldTest`(신입) · `ExpAgentLookupTest`(경력)를 돌린다.
- API 명세(`docs/contract/api-contract.md`)의 경로·필드명·열거형을 임의로 바꾸지 않는다(6장 절차).
- 공용 파일에 기능별 내용을 쌓지 않는다: 거대한 enum 모음, 오류 코드 모음, 공용 설정 클래스를 만들지 않는다.
- 실제 사람의 정보, 사내 주소·비밀키를 코드·테스트·문서에 넣지 않는다. 시드와 샘플은 가짜 데이터만.
- git commit/push 는 사람이 요청했을 때만 한다.

## 2.1 조회 쿼리: JPA 와 MyBatis 나누기

**어느 쪽에 쓰나**

| 일 | 쓰는 것 |
| --- | --- |
| 저장 · 고치기 · 지우기(대량 삭제, 조건부 갱신 포함) | JPA. `@Modifying @Query` 의 JPQL 까지 |
| 한 표만 읽기, 번호 · 키로 읽기 | JPA repository(파생 쿼리 · JPQL) |
| 한 표에 조건이 여럿인 목록 | JPA `Specification` |
| **두 표 이상을 묶는 목록 · 검색 · 페이지, 집계(수 · 최댓값), 화면 하나에 필요한 값을 한 번에 읽기** | **MyBatis 조회 매퍼** |

헷갈리면 MyBatis 로 쓴다. 다만 같은 화면을 반은 JPQL, 반은 SQL 로 나눠 조립하지 않는다.

**파일과 이름**

- 매퍼 인터페이스는 주인 업무의 `mapper` 폴더에 `…QueryMapper` 로 둔다(`@Mapper`). 예: `newgrad/schedule/mapper/NewGradScheduleQueryMapper`.
- SQL 은 XML 에만 쓴다: `src/main/resources/mapper/<기능>/<매퍼 이름>.xml`. `namespace` 는 매퍼 인터페이스의 전체 이름.
- 결과는 그 업무의 `dto` 폴더에 둔 조회 전용 클래스(`…Row`)로 받는다. **엔티티로 받지 않는다**(JPA 영속성 컨텍스트와 어긋난다). `resultType` 에 그 클래스의 전체 이름을 쓴다. **SELECT 의 칸마다 `AS 필드를_밑줄로_쓴_이름` 별칭을 단다**(`a.APLCNT_NO AS applicant_number`. 2026-12-17): DB 칸 이름은 약어라 필드와 저절로 맞지 않고, `map-underscore-to-camel-case` 는 별칭을 필드에 맞춘다. 별칭이 빠지면 그 필드는 오류 없이 null 이 된다. `association` · `collection` 으로 중첩해 받지 않고 평평한 줄로 받아 서비스에서 묶는다.
- 매퍼는 그 기능의 service 만 부른다. 다른 기능의 데이터가 필요하면 지금처럼 그 기능의 service 를 부른다(다른 기능의 표를 조인하는 것은 된다. 그 매퍼의 주인은 화면의 주인 기능이다).

**Oracle 19c 와 H2(Oracle 호환 모드) 양쪽에서 돌아가는 SQL 만**

- 조인은 `JOIN … ON` / `LEFT JOIN … ON`. Oracle 의 `(+)` 조인을 쓰지 않는다.
- 페이지는 `OFFSET #{offset} ROWS FETCH NEXT #{size} ROWS ONLY`. `ROWNUM` 으로 자르지 않는다.
- 쓰지 않는 것(H2 에서 돌지 않거나 결과가 다르다): `CONNECT BY`, `PIVOT`, 힌트(`/*+ … */`), `SYSDATE` · `SYSTIMESTAMP`, `TO_DATE` · `TO_CHAR` 에 형식 글자 넣기. 지금 시각은 `Times.now()` 를 파라미터로 넘긴다. NULL 처리는 `COALESCE`, 분기는 `CASE`(`NVL` · `DECODE` 대신).
- `IN` 목록은 1000개 이하: 서비스에서 `Chunks.of(ids)` 로 나눠 여러 번 부르고 합친다. `foreach` 에 그대로 넘기지 않는다.
- CLOB 칸을 `WHERE` · `ORDER BY` · `GROUP BY` · `DISTINCT` 에 쓰지 않는다. 빈 문자열과의 비교(`= ''`)에 기대지 않는다(Oracle 에서 NULL).

**안전**

- 값은 `#{}` 로만 넘긴다. **`${}` 금지**(SQL 주입. 예외는 설정에서 오는 둘뿐이다: 표 이름 앞의 `${tablePrefix}`, 채용 시스템 뷰 매퍼의 뷰 이름). 정렬 칸을 바꿔야 하면 `<choose>` 에 칸을 하나씩 적고, 화면에서 받은 값은 Java 의 enum 으로 걸러 넘긴다.
- 블라인드 항목은 표에 없지만, 다른 표에서 가져오는 칸도 응답에 블라인드 항목이 섞이지 않는지 본다(`BlindFieldTest`).
- 조건은 `<where>` · `<if>` 로 조립한다. `1 = 1` 을 쓰지 않는다.

**트랜잭션**

- 조회 서비스 메서드는 `@Transactional(readOnly = true)`. JPA 와 MyBatis 는 같은 DataSource · 같은 트랜잭션을 쓴다.
- 같은 트랜잭션에서 JPA 로 저장한 뒤 MyBatis 로 다시 읽으면 아직 DB 에 가지 않은 변경은 보이지 않는다. 그럴 때는 읽기 전에 `entityManager.flush()` 를 부르거나, 저장과 조회를 나눈다.

**표 · 칸 이름이 바뀔 때**

- `OracleSchemaTest` 와 `validate` 는 엔티티만 본다. 매퍼 XML 의 표 이름은 `TablePrefixTest` 가 `schema.sql` 과 비교하지만(2026-12-17) 칸 이름은 `MapperColumnTest` 가 그 표에 있는지 본다(2026-12-17. 칸은 늘 대문자로 `별칭.칸` 이라고 적는다. 별칭은 괄호 범위로 찾는다). **별칭(`AS …`)과 뜻이 맞는지는 검사되지 않는다**(그 문장을 돌리는 테스트가 있어야 잡힌다). 칸은 skill `find-db-column` 으로 찾아 쓴다. 엔티티(표 · 칸)를 바꾸면 `src/main/resources/mapper` 에서 그 이름을 찾아 함께 고친다.
- 매퍼마다 H2 에서 실제로 실행하는 테스트를 둔다(조건 분기마다 한 번). Oracle 에서의 확인은 Oracle 확인 때 한다(`docs/database.md`).

**채용 시스템 뷰 매퍼(예외. 2026-12-09)**

경력 지원자를 불러올 때 읽는 채용 시스템의 뷰는 우리 DB 가 아니다(주소 · 계정이 다르다). 이 뷰를 읽는 매퍼 하나(`experienced.sync.mapper.ExperiencedViewQueryMapper`, XML 은 `src/main/resources/recruit-view/`)는 위 규칙 가운데 다음이 다르다. 다른 매퍼에는 이 예외를 쓰지 않는다.

- `${tablePrefix}` 를 쓰지 않는다(남의 뷰에는 환경 접두사가 없다). 뷰 이름은 설정값 `app.experienced.view.names.*` 가 `${…View}` 자리에 들어간다(요청 값이 아니라 설정값이고, 이름의 모양을 서버가 뜰 때 본다).
- `@Mapper` 를 붙이지 않고 `mapper/` 폴더에 두지 않는다. 뷰 전용 연결(`experienced.sync.service.ExperiencedViewDb`)이 따로 읽는다. 우리 DB 의 DataSource · 트랜잭션과 따로 돈다.
- 줄을 `…Row` 가 아니라 Map 으로 받는다(열 이름 = 가져온 줄의 칸 이름. 실제 뷰의 칸이 달라도 XML 만 고치게 하려는 것이다).
- Oracle 에서만 돈다. 실제 뷰의 값을 맞추는 데 필요하면 Oracle 의 함수(`TO_CHAR` 등)를 써도 된다.
- 읽기만 한다(SELECT). 블라인드 칸은 읽지 않는다. 사내에서 바꿀 곳은 `docs/experienced-view.md`.

**설정**(`application.yml` 에 있다. 2026-12-06)

```yaml
mybatis:
  mapper-locations: classpath:mapper/**/*.xml
  configuration:
    map-underscore-to-camel-case: true
    jdbc-type-for-null: 'NULL'   # Oracle 은 NULL 파라미터의 형을 모르면 오류(부적합한 열 유형: 1111)를 낸다
```

절차는 skill `add-query-mapper` 에 있다.

## 3. 패키지 규칙

**업무로 먼저 나누고, 그 아래를 계층으로 나눈다**(2026-12-23 사용자 결정. 사내와 같은 방식). 새 파일도 이 규칙대로 둔다. 어기면 `tools/PackageStructureTest` 가 빌드를 실패시키고 옮길 폴더를 알려 준다.

| 패키지 | 폴더 모양 | 업무 폴더 |
| --- | --- | --- |
| `experienced` | `experienced/<업무>/<계층>/` | `applicant`(지원자) · `attachment`(첨부파일) · `sync`(채용 시스템에서 가져오기) · `schedule`(면접 일정) · `generation`(사전 리포트 · 질문 만들기) · `room`(면접 방) · `report`(면접 뒤 리포트 · 메일) · `my`(면접위원 화면) · `common`(여러 업무가 함께 쓰는 것) |
| `newgrad` | `newgrad/<업무>/<계층>/` | `applicant`(지원자 · 엑셀 올리기) · `season`(채용 시즌) · `schedule`(면접 일정 · 평가위원조) · `generation` · `my` · `common` |
| `agentconfig` `auth` `persona` `systemstatus` `user` | `<패키지>/<계층>/` | 업무가 하나라 두지 않는다 |
| `agent` `apidocs` `briefing` `common` `internal` `mail` `scheduler` `seed` | 나누지 않는다 | - |

| 계층 폴더 | 넣는 것 |
| --- | --- |
| `controller` | `@RestController` 만. 업무마다 따로 둔다(여러 업무의 주소를 한 컨트롤러에 모으지 않는다) |
| `service` | 업무 로직, 주기 작업의 본문, 도우미, 바꿔 끼우는 인터페이스와 구현, 설정(`…Properties`) |
| `repository` | JPA 저장소 |
| `mapper` | MyBatis 조회 매퍼(`…QueryMapper`). SQL 은 `src/main/resources/mapper/<기능>/` |
| `entity` | `@Entity` 와 그 키(`…Key`) |
| `dto` | 값을 담는 것: 요청 · 응답의 모양, 조회 결과 `…Row`, enum. `vo` 폴더는 따로 두지 않는다(2026-12-23 사용자 결정). `…Row` 는 백엔드 안에서만 쓰고 응답으로 바로 내보내지 않는다. **새로 만드는 요청 · 응답은 `ObjectNode` 로 조립하지 않고 클래스로 만든다**(이미 `ObjectNode` 인 것은 그 화면을 고칠 때 바꾼다) |

- **빈 폴더를 만들지 않는다.** 계층 폴더는 그 계층의 첫 파일이 생길 때 만든다. `.gitkeep` 이나 `package-info` 로 자리만 잡아 두지 않는다. 마지막 파일을 옮기거나 지웠으면 폴더도 지운다.
- 어느 업무인지 모호하면 `common` 에 넣기 전에 **그 데이터의 주인 업무**를 먼저 찾는다. `common` 에는 두 업무 이상이 실제로 쓰거나 기능 전체에 걸친 것(설정 · 권한의 근거 · 집계)만 둔다.
- 다른 폴더에서 부르는 것만 `public` 으로 한다. 이름이 같은 메서드가 여럿이면 함께 맞춘다(일부만 `public` 이면 다른 것이 조용히 불릴 수 있다).
- 새 패키지나 업무 폴더를 더하면 위 표를 고친다. 새 패키지는 `PackageStructureTest` 의 목록에도 넣는다.
- 테스트는 업무로 나누지 않고 `src/test/java/com/interview/<패키지>/` 에 둔다.

패키지마다 하는 일:

| 패키지 | 내용 |
| --- | --- |
| `common` | ApiException, 오류·목록 응답, `Times`(시각), `Chunks`, JSON 변환기, 표 접두사(`TablePrefixConfig` · `TablePrefixNamingStrategy`), 스레드풀과 주기 작업의 잠금(`JobConfig`. 잠금 표의 엔티티 `SchedulerLockRow`). **여기에 기능 코드를 넣지 않는다** |
| `auth` `user` | JWT·보안 설정·TokenStore·AuthProvider / 사용자 |
| `persona` | 면접 페르소나(목록·관리, 기본 다섯 가지 넣기, 면접에 적용되는 페르소나 고르는 규칙) |
| `briefing` | 신입 질문 · 사전 리포트의 저녁 자동 생성(`BriefingNightBatch`). 질문 은행(`questionbank`)은 2026-12-15 에 없앴다 |
| `internal` | Agent 가 백엔드를 부를 때의 인증(`InternalKeyFilter`. 헤더는 X-Internal-Key 나 X-API-Key, 같은 키)과, Agent 가 사전 리포트 · 질문을 만드는 동안 읽는 조회(`AgentLookupController`. API 명세 18.3. 자료는 주인 기능의 service 가 만든다: `newgrad.generation.service.NewGradAgentLookup`, `experienced.generation.service.ExpAgentLookup`, `QuestionPrepService.lookupRules` · `lookupSetting`, `PersonaParts.lookup`. 응답 모양은 `agent.dto.AgentLookupDtos`). 면접 방이 읽고 저장하는 것(18.6)은 `experienced.room.controller.ExpInternalRoomController`, 그 조회 자료는 `experienced.room.service.ExpRoomLookup` |
| `agent` | Agent 클라이언트(`AgentClient`: HTTP, Fake) |
| `seed` | local 시드(질문 유형 견본. 질문 은행은 2026-12-15 에 없앴다. 사용자 표는 2026-12-06 에 없앴다: 사람은 `user.service.PersonDirectory`, 처음 관리자는 `app.permission.initial-admins`) |
| `mail` | 메일을 보내는 곳(`MailSender`, `MailMessage`, `MailProperties`). 발송 기록 · 다시 시도와 무엇을 누구에게 보낼지는 부르는 기능이 정한다(지금은 `experienced.report.service.ExpMailWork`: 경력 면접의 리포트, 표 `ITV_EXP_MAIL_SEND`) |
| `systemstatus` | 시스템 상태(서비스 연결, AI 리포트 작업 대기, 일별 면접 방 수)와 AI 모델 보기(`/admin/models`, Agent `/health` 의 `models` 를 옮긴다. 2026-12-30 부터 Agent 가 `models` 를 주지 않아 빈 목록이다). 읽기 전용. `experienced.common.service.ExperiencedStatusService` 의 집계와 `AgentClient.health()` 를 읽어 조립한다 |
| `scheduler` | 주기 작업의 목록(`Schedules`. 2026-12-22): 서버가 스스로 도는 일 11개가 언제 도는지와 잠금, 그리고 한 자리를 같이 쓰는 일의 순서(신입 접수 셋)만 적는다. **하는 일은 넣지 않는다**(기능 쪽 메서드를 부르기만 한다) |
| `agentconfig` | 에이전트 관리(면접 종류마다 질문 유형, 질문 생성 설정, 꼬리 질문 추천, 리포트 작성 설정). 관리자 전용 |
| `apidocs` | API 문서 화면(Swagger UI)의 설정. `springdoc.api-docs.enabled` 가 켜져 있을 때만 뜬다(local 의 기본). API 명세의 원본은 여전히 `docs/contract/api-contract.md` 다. 컨트롤러에 Swagger 애너테이션을 달지 않는다(설명은 문서에 쓴다) |
| `newgrad` | 관리자 > 신입: 채용 시즌, 시즌마다 지원자 정보 파일 8종(지원자 표 아홉)과 면접 일정 파일(인성 · 직무 × 지원자 · 면접위원. 일정 표 셋. 같은 종류 파일 여러 개를 합쳐 넣고, 다시 올리면 파일에 든 조만 바꾸며 면접일이 지난 조는 그대로 둔다. 2026-12-21 ~ 22), 평가위원조 보기와 고치기, 시즌의 마감일과 자동 마감, 시즌마다 지원자의 사전 리포트와 지원자 × 면접 종류의 면접 종류별 리포트 · 확인할 점 · 질문(질문 만들기의 표 다섯. 기본 묶음과 페르소나 묶음. 만들기 · 다시 시도는 `NewGradGeneration` 이 AI 작업 표를 거치지 않고 스스로 한다). 관리자 전용 |
| `experienced` | 관리자 > 경력: 채용 시스템에서 불러온 지원자 정보 일곱 가지(새 구상의 표 일곱. 없는 지원자는 새로 받고, 받은 내용이 하나라도 다른 지원자는 첨부파일 · 사전 리포트 · 질문을 지우고 새로 만든다(읽는 범위는 처음 1년, 그 뒤 7일. 우리 DB 의 값과 칸마다 직접 비교한다 `ExpCompare`. 받은 값은 자르지 않고, 우리 칸보다 길면 `EXP_VALUE_TOO_LONG` 으로 멈춘다. 2026-12-17). 지원자 정보 받기와 면접 일정 받기는 따로 돈다. 유형은 서버가 학력 · 근무경력으로 정한다 `ExpTypes`)와 불러오기 기록 · 지원자별 결과(표 둘. 불러오기 본문은 `ExpImporter`), 첨부파일(표 하나. 원본은 받아서 파일 저장소에 두고 글자를 뽑는다 `ExpAttachments`), 면접 일정과 면접위원(표 둘. 불러올 때마다 갱신하고 유형 + 면접 종류 코드로 에이전트를 맞춘다 `ExpInterviewSchedules`), 지원자의 사전 리포트와 지원자 × 면접 종류의 면접 종류별 리포트 · 확인할 점 · 질문(질문 만들기의 표 다섯. 기본 묶음과 페르소나 묶음. 만들기 · 다시 시도는 `ExpGeneration` 이 AI 작업 표를 거치지 않고 스스로 한다. 스스로 시작하는 규칙은 `ExpAutoGeneration`: 첨부파일이 모두 끝나면 사전 리포트, 유형에 맞는 면접 종류마다 질문(면접 일정이 없어도 만든다. 2026-12-17), 다시 추출이 끝나면 둘 다 다시. HR면접(HR) 것은 그 지원자의 기술면접(TECH)이 끝나 AI 리포트 작업이 끝난 뒤에 그 리포트를 Agent 가 읽어 가는 지원자 프로필에 실어 만든다(`ExpPreviousInterviews` → `ExpAgentLookup`)(2026-12-21. `app.experienced.hr-after-job`. `ExpPreviousInterviews`)), 첨부파일의 글자 추출, 면접 일정. 면접 중 · 뒤의 표 일곱은 이 패키지가 바로 쓴다(2026-12-06. 면접은 일정 한 줄이고 면접 키 `EIV…` 로 가리킨다 `ExpSchedule`): 면접 방 · 질문 목록 · 물었음 · 꼬리 질문 채택은 `ExpRoomController` · `ExpRoomService`(API 명세 17장. 권한은 `ExpRoomAccess`: 그 면접의 면접위원만. 질문 목록 · 물었음 · 채택은 면접위원마다 따로 `ExpRoomQuestions`, 마이크 입장권을 받은 사람이 메인 면접위원), Agent 가 부르는 것(방 정보 · 면접 기록 조회, 입장권 확인, 받아 적은 말 · 추천 저장)은 `ExpInternalRoomController` · `ExpRoomLookup` · `ExpRoomCallbacks`, 면접 뒤 AI 리포트는 `ExpReportWork`(표의 상태로 다시 시도. `common.JobConfig` 의 스레드풀), 리포트 메일은 `ExpMailWork`. 면접위원 권한의 근거는 `ExperiencedGrantSource`, 시스템 상태의 집계는 `ExperiencedStatusService`. 받기 · 추출이 멈춘 첨부파일을 되돌리는 주기 작업은 `ExpExtractRecovery`, prod 에서 견본 연동(가져오는 곳 · 추출기)으로 뜨지 않게 막는 것은 `ExperiencedSourceGuard`. 관리자 화면은 관리자 전용, 면접 방 · 내 화면은 그 면접의 면접위원 |

- 다른 기능의 데이터가 필요하면 그 기능의 **service** 를 부른다. 읽기 전용 조립(예: `experienced.schedule.service.ExpSchedule`)만 repository 를 직접 쓴다.
- enum, 오류 코드, 설정(`@ConfigurationProperties`)은 **주인 기능의 패키지**에 둔다. 예: `InterviewType` → `agentconfig/dto`, `app.experienced.*` → `experienced/common/service/ExperiencedProperties`, `app.new-grad.*` → `newgrad/common/service/NewGradProperties`, `app.jobs.*` → `common/JobProperties`.
- 오류는 `ApiException.notFound("X_NOT_FOUND", "한국어 메시지")` 처럼 코드 문자열을 바로 쓴다. 응답 모양은 `{ code, message, details }` 로 고정.
- 시각: DB 는 `LocalDateTime`(`Times.now()`), 응답은 `OffsetDateTime`(`Times.toOffset`), 요청은 `Times.toLocal`.
- 목록 응답은 `ListResponse`(`{items}`) 또는 `PageResponse`(`{items,page,size,total}`).

## 4. 교체 지점 (인터페이스 + 설정)

| 인터페이스 | 구현 | 고르는 설정 |
| --- | --- | --- |
| `agent.AgentClient` | `HttpAgentClient`, `FakeAgentClient` | `app.agent.mode=http\|fake` |
| `auth.service.TokenStore` | `InMemoryTokenStore`, `RedisTokenStore` | `app.token-store.type=memory\|redis` |
| `auth.service.AuthProvider` | `DevLoginAuthProvider`(local), `AdSsoAuthProvider`(ad, 자리) | 프로파일 |
| `user.service.PersonDirectory` | `DbPersonDirectory`(같은 DB 계정의 사내 `USERS` · `DEPARTMENT` 표를 읽는다. 2026-12-18. 재직 `STATUS = '0'` · 휴직 `'3'` 만 사람(2026-12-19). **사람 ID 는 녹스아이디**(`USERS.KNOX_ID`. 2026-12-18): 우리 직원 칸(`USR_ID` · `REG_ID` 등. 75자. 2026-12-19 에 `EMP_NO` 를 `USR_ID` 로 바꿨다)에는 녹스아이디가 들어간다. **계정을 넣을 때는 밖에서 받은 글자를 그대로 넣지 않고 사내 USERS 에서 찾은 녹스아이디(USERS 의 값)만 넣고, 이름 · 부서 · 메일은 저장하지 않고 그 ID 로 USERS 에서 읽는다(2026-12-19 사용자 규칙. 넣는 곳은 테스트 `tools/AccountColumnWriteTest` 의 목록에 있어야 한다. `docs/inhouse-hr-tables.md` 4장).** 밖에서 받은 ID 여럿은 `PersonDirectory.resolveAll` 로 한 번에 찾는다. 표는 `user.entity.HrUser` · `HrDepartment`, 로컬 · 테스트는 H2 에 표를 만들고 견본을 넣는다 `user.service.HrSampleSeed`), `FakePersonDirectory`(같은 견본 `people/sample-people.tsv` · `people/sample-departments.tsv` 를 DB 없이 읽는다. 단위 테스트용). 이름 · 부서 보이기(없으면 `-`), 관리자 추가의 Knox ID 찾기, 부서 찾기 · 부서의 사람 수, 경력 리포트 메일의 받는 사람 주소(`USERS.EMAIL`). prod 에서 `fake` 면 뜨지 않고 dev 는 시작할 때 경고한다(`user.service.PersonDirectoryGuard`) | `app.hr.mode=db\|fake`(기본 db) |
| `user.service.GrantSource` | `newgrad.common.service.NewGradGrantSource`(신입 평가위원조의 면접위원과 면접일), `experienced.common.service.ExperiencedGrantSource`(경력 면접 일정의 면접위원과 면접일). 구현이 여럿이면 모두 읽어 합친다 | `app.new-grad.grant-source=true\|false`, `app.experienced.grant-source=true\|false` |
| `newgrad.applicant.service.NewGradFileReader` | `ExcelNewGradFileReader`(엑셀의 첫 행 = 열 이름. 열 표는 `newgrad-columns.yml`) | 구현은 하나만 뜬다. 열 이름만 바뀌면 `app.new-grad.columns-location` 의 파일을 고친다 |
| `experienced.sync.service.ExperiencedSource` | `FakeExperiencedSource`(지어낸 견본), `ViewExperiencedSource`(채용 시스템의 뷰를 읽고 첨부파일의 원본은 파일 API 로 받는다. 뷰 전용 연결 `ExperiencedViewDb`, 파일 받기 `ExperiencedFileApiClient`. 뷰 · 칸 · API 의 모양은 지어낸 것이고 사내에서 맞춘다 → `docs/experienced-view.md`. 2026-12-09) | `app.experienced.source=fake\|view`(`EXPERIENCED_SOURCE`) |
| `mail.MailSender` | `LogMailSender`(보내지 않고 로그만), `KnoxMailSender`(사내 메일. 자리만 있다. 사내에서 채운다 → `docs/mail.md`) | `app.mail.mode=off\|log\|knox`(기본 off: 보내지 않는다) |
| `experienced.attachment.service.AttachmentStore` | `LocalAttachmentStore`(서버의 폴더 하나 `app.experienced.attachment-dir`. 경력 첨부파일의 원본을 둔다. 원본은 DB 에 넣지 않는다. 서버가 두 대면 같은 폴더를 보아야 한다) | `app.experienced.attachment-store=local` |
| `experienced.attachment.service.AttachmentExtractor` | `FakeAttachmentExtractor`(견본의 글을 그대로 준다). 실제 추출기는 이 레포에 없다. **경력 이력서 처리는 사내에서 먼저 만든 것(여러 형식의 파일 → 파일마다 정규식으로 개인정보 블라인드 → LLM 으로 사전 리포트와 질문)을 기반으로 한다. 여기에 새로 만들지 말고 사내 것을 옮겨 온다**(2026-11-30 인수인계에서 정함. 그 문서 `19-handoff-2026-11-30.md` 는 2026-12-15 에 지웠다. git 기록에 있다) | `app.experienced.extractor=fake` |

새 구현을 붙일 때는 기존 구현을 고치지 말고 **새 클래스 + 설정값**으로 한다.

## 5. 기능을 추가하는 순서

1. API 명세를 확인한다. API 명세에 없는 API 면 먼저 6장 절차.
2. 주인 패키지와 업무 폴더를 정한다(3장의 표. 없으면 새로 만들고 표를 고친다). 엔티티 → repository → service → dto → controller 순으로 각 계층 폴더에 만든다. 여러 표를 묶는 조회면 repository 대신(또는 함께) 조회 매퍼를 만든다(2.1절).
3. 엔티티를 만들거나 바꿨으면 `./gradlew generateOracleSchema` 로 `db/oracle/schema.sql` 을 다시 만든다. 설계의 제약 · 인덱스가 달라졌으면 `./gradlew generateDesignConstraints` 도 돌린다(`DesignConstraintsTest` 가 알려 준다. 두 파일에는 접두사를 적지 않는다. 개발 DB 에 돌릴 판은 `./gradlew generatePrefixedSchema` 가 만든다. 테스트 DB 에는 설계의 CHECK 가 걸려 있고, 운영에는 없는 외래 키도 참조 주석대로 테스트에만 건다: `docs/database.md` 3장).
4. 권한을 건다: ADMIN 전용은 컨트롤러에 `@PreAuthorize("hasRole('ADMIN')")`, 면접 단위 쓰기는 서비스 첫 줄에 그 기능의 권한 확인(예: `ExpRoomAccess.require(interviewKey, user)`).
5. 오래 걸리는 Agent 호출은 요청 스레드에서 하지 않는다. 그 기능의 표에 상태를 두고 `common.JobConfig` 의 스레드풀에서 트랜잭션 밖으로 부른다(예: `experienced.report.service.ExpReportWork`, `newgrad.generation.service.NewGradGeneration`). Agent 호출은 트랜잭션 밖, 저장만 `@Transactional`. (신입 · 경력의 사전 리포트 · 질문 만들기는 자기 표에 상태 · 다시 시도를 두므로 `newgrad.generation.service.NewGradGeneration` · `experienced.generation.service.ExpGeneration` 이 전용 스레드풀(`aiGenerationExecutor`. `app.jobs.generation-parallel` 1)에서 스스로 돌린다.) **주기 작업의 도는 때(`@Scheduled`)는 `scheduler.Schedules` 한 곳에만 적는다**(2026-12-22. 사내 기본 레포와 같은 자리. `SchedulesTest` 가 본다): 하는 일은 기능 쪽의 public 메서드에 두고, `Schedules` 에는 때가 되면 그 메서드를 부르는 한 줄만 더한다. 켜고 끄는 설정과 오류 처리는 기능 쪽 메서드에 둔다. 서버가 여러 대여도 한 대만 돌아야 하면 `Schedules` 의 그 메서드에 `@SchedulerLock(name, lockAtMostFor, lockAtLeastFor)` 을 붙인다(ShedLock. 지금은 하루 한 번 도는 경력 가져오기 · 신입 시즌 마감 둘과, 잠금 하나를 같이 쓰는 신입 접수 셋). **"세고 나서 새 줄을 만드는" 주기 작업은 잠금이 있어야 한다**(유니크가 없어 겹침을 DB 가 막지 못한다). 이미 있는 줄을 조건부 UPDATE 로 가져가는 작업은 잠금이 없어도 된다. 잠겨 있으면 기다리지 않고 그 차례를 건너뛴다. 붙이는 메서드는 public 이어야 하고 같은 클래스 안에서 부르면 잠기지 않는다. `lockAtMostFor` 는 평소 걸리는 시간보다 훨씬 길게 잡는다(`docs/architecture.md` 5장).
6. 테스트를 쓴다(`ApiTestSupport` 를 상속하면 로그인·호출·대기 도우미가 있다). local 에서 화면이 보이게 하려면 그 기능의 견본(`newgrad.common.service.NewGradSeed`, `experienced.sync.service.ExperiencedSeed`. 질문 유형은 `seed/LocalSeedRunner`. 사람은 `resources/people/` 의 견본)에 가짜 데이터를 더한다.
7. 문서를 고친다(`docs/` 의 해당 파일, 필요하면 이 파일).
8. `./gradlew build` 가 통과하는지 확인한다.

자세한 절차는 `.opencode/skills/` 에 있다: `add-api-endpoint`, `add-entity-and-migration`, `find-db-column`, `add-query-mapper`, `change-api-contract`, `add-candidate-source`, `port-legacy-feature`. 하려는 일에 맞는 것을 모르겠으면 `dsinterview-skills` 를 본다.

## 6. API 변경 절차

- 원본은 세 레포 공통 문서(`docs/03-api-contract.md`)이고, 이 레포의 `docs/contract/api-contract.md` 는 복사본이다.
- API 명세를 바꿔야 하면: **코드부터 고치지 않는다.** 변경안(무엇을, 왜, 어느 레포가 영향받는지)을 적어 세 명이 합의 → API 명세 세 개(원본과 frontend · backend 의 복사본)를 같은 날 같은 내용으로, 문서만 담은 PR로 먼저 올린다(제목에 `[API 변경]`, 세 명 모두 확인) → 코드는 그 뒤에 레포마다 따로 올린다.
- 필드 **추가**는 하위 호환이다(먼저 백엔드가 내보내고 프론트가 나중에 쓴다). 이름 변경·삭제·의미 변경은 호환이 깨지므로 새 필드를 추가하고 옛 필드를 한동안 함께 둔다.
- API 명세에 모양이 안 적힌 응답(예: Agent 콜백의 응답 본문)은 `docs/open-questions.md` 에 적어 둔 모양을 따른다.

## 7. 명령어

```bash
./gradlew build                    # 컴파일 + 테스트 (끝내기 전에 반드시)
./gradlew test                     # 테스트만
./gradlew test --tests '*ExperiencedRoomFlow*'
./gradlew bootRun                  # local, 8080. Agent 없이 AI 작업까지: AGENT_MODE=fake ./gradlew bootRun
./gradlew generateOracleSchema     # db/oracle/schema.sql 다시 만들기
./gradlew generateDesignConstraints # db/oracle/design-constraints.sql(설계에만 있는 기본값 · CHECK · 인덱스) · check-references.sql(부모 없는 줄 점검) 다시 만들기
./gradlew generatePrefixedSchema   # 개발 DB 용: 표 접두사 DEV_ 를 붙인 스크립트를 build/db/oracle-prefixed 에 만들기
```

- Windows 는 `gradlew.bat`. JDK 는 8 이어야 한다(`java -version`).
- `DocsReferenceTest` 는 이 파일 · README · `docs/` · `.opencode/skills/` 에 적힌 파일 이름이 실제로 있는지 본다. 파일을 옮기거나 지웠으면 문서도 같이 고친다.
- 테스트 프로파일은 `local,test`: 메모리 H2 + Fake Agent + 시드. 테스트 클래스들이 DB 를 공유하므로 **다른 테스트가 만든 데이터에 기대지 말고**, 필요한 데이터는 그 테스트 안에서 만든다.

## 8. 브랜치 규칙 (`main` 하나)

- 길게 사는 브랜치는 `main` 하나다(2026-12-18 에 실제에 맞춰 고쳤다. `dev` 브랜치와 주별 태그는 쓰지 않는다).
- 작업 브랜치는 `main`에서 따서 PR로 `main`에 합친다(일반 병합: 병합 커밋이 남는다). 오래 사는 작업 브랜치를 두지 않는다.
- `main`에는 직접 커밋하지 않는다. 여러 레포에 걸친 작업은 같은 이름의 브랜치로 올리고 함께 합친다.
- `main`은 항상 빌드되고 테스트가 통과해야 한다. 깨졌으면 새 작업보다 복구가 먼저다.
- 작업 브랜치 이름은 무엇을 하는지 알 수 있게 짧게 적는다. 한글 이름을 쓴다(예: `경력-면접-바로가기-주소`).
- PR은 작게 올린다(리뷰하는 사람이 15분 안에 읽을 크기, 한 가지 목적). 대략 300줄 이내다. PR 에 `./gradlew build` 결과를 붙인다.
- 커밋 메시지(= PR 제목)는 `<영역>: <무엇을 왜>` 한 줄, 한국어. 예: `speaker: 되묻기 구간 규칙 추가`. 영역은 기능 폴더나 패키지 이름이다. API 명세를 바꾸면 앞에 `[API 변경]`을 붙인다.
- 리뷰는 1명, 영역이 다른 사람이 본다. API 명세를 바꾸는 PR은 세 명 모두 확인한다.
- 덜 끝난 기능은 **기능 플래그** 뒤에 두고 합친다: `application.yml` 의 `app.features.<이름>: false` → 코드에서 `@Value("${app.features.<이름>:false}")` 또는 `@ConditionalOnProperty`. 끝나면 플래그를 지운다.
- **공용 파일 수정을 최소화한다.** 충돌이 잦은 파일: `application.yml`, `build.gradle`, `SecurityConfig`, `LocalSeedRunner`, `db/oracle/schema.sql`, `AGENTS.md`.
  - 이 파일들은 다른 변경과 섞지 말고 **작은 PR 로 먼저** 합친다.
  - `application.yml` 은 자기 기능의 `app.<feature>:` 블록만 건드린다.
  - `schema.sql` 은 손으로 고치지 않는다. 충돌이 나면 양쪽 엔티티를 합친 뒤 `./gradlew generateOracleSchema` 로 다시 만든다.
- 작업 중에 범위 밖의 아이디어나 개선점이 나오면 그 자리에서 만들지 않고 세 레포 공통 문서의 `09-backlog.md`(할 목록)에 적는다. 적는 법은 그 문서 맨 위에 있다.
- 다른 사람의 패키지를 고쳐야 하면 PR 설명에 적고 그 담당자에게 알린다. 리팩터링과 기능 변경을 한 PR 에 섞지 않는다.
- 합치기 전에 `./gradlew build`. 실패한 채로 합치지 않는다.

## 9. 다른 두 레포와의 관계

| 레포 | 역할 | 이 레포와의 접점 |
| --- | --- | --- |
| `interview-frontend` (Vue) | 화면 | `/api/v1/**` (JWT). CORS 허용 출처는 `app.security.cors-allowed-origins` |
| `interview-agent` (Python) | STT, 꼬리질문, 요약, 보고서 | 백엔드 → Agent: `agent/HttpAgentClient`. Agent → 백엔드: `experienced/room/controller/ExpInternalRoomController`(면접 방 콜백), `internal/AgentLookupController`(사전 리포트 · 질문을 만들 때 읽어 가는 조회. API 명세 18.3). 방 입장권은 Agent 가 `ticket/verify` 로 백엔드에 묻는다 |

- **백엔드가 기록의 주인이다.** Agent 는 DB 에 닿지 않는다. Agent 가 저장할 것은 내부 API 로 백엔드에 보낸다.
- **AI 로직은 여기에 두지 않는다.** 프롬프트, 모델 호출, 유사도 계산, 텍스트 분석은 Agent 몫이다. 여기에는 저장·권한·업무 규칙만 둔다.
- Agent 없이 개발할 때는 `FakeAgentClient` 를 쓴다. API 명세 18장의 요청·응답 모양이 바뀌면 `AgentDtos` · `NewGradAgentDtos`, `FakeAgentClient`, `HttpAgentClientTest` 를 함께 고친다.

## 10. 문서 위치

| 문서 | 내용 |
| --- | --- |
| `README.md` | 개요, 빠른 시작, 환경변수 |
| `docs/contract/api-contract.md` | API 명세(복사본) |
| `docs/architecture.md` | 패키지, 흐름, 교체 지점 |
| `docs/setup.md` | 설치·실행, 내부망 설정 |
| `docs/database.md` | 테이블, Oracle 전환, Redis Sentinel |
| `docs/inhouse-hr-tables.md` | 사내 사람 · 부서 표(USERS · DEPARTMENT): 정의, 읽는 법(녹스아이디 · 재직과 휴직만), 계정을 넣는 규칙, 가리키는 우리 칸, 사내 확인할 것 |
| `docs/auth.md` | JWT, dev-login, AD SSO 를 붙일 자리 |
| `docs/mail.md` | 메일 발송(언제 보내는가, 설정, 사내 메일을 붙이는 법) |
| `docs/experienced-view.md` | 경력: 채용 시스템의 뷰에서 불러오기(사내에서 바꿀 곳, 뷰와 칸, 주 · 예비 주소, 파일 API) |
| `docs/open-questions.md` | 가정으로 구현한 것과 바꿀 위치 |
| `docs/db-v2/` | `20261204/` 만 있다(2026-12-04 ~ 12-15 의 설계 폴더). **지금 DB 의 정본이 아니다**: 그 안의 SQL 파일 8개는 `design-constraints.sql` 을 만드는 입력이라 설계를 바꿀 때 고치고, 글 문서는 지난 설계 기록이다(`docs/db-v2/20261204/README.md`) |
| `.opencode/skills/*/SKILL.md` | 작업별 절차 |

문서는 사실만 간결하게 쓰고, 코드가 바뀌면 같은 PR 에서 고친다.
