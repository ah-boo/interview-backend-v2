# AGENTS.md — interview-backend

면접 지원 서비스의 백엔드(Spring). 이 파일은 AI 코딩 도구가 작업 전에 읽는 규칙이다. 사람에게도 같은 규칙이다.
답변·주석·문서·오류 메시지는 **한국어**, 코드 식별자는 영어로 쓴다.

## 1. 스택 (바꾸지 않는다)

Java 8 · Spring Boot 2.7.5 · Gradle 7.5.1(wrapper) · Spring Data JPA(Hibernate 5.6) · MyBatis(조회 전용, `mybatis-spring-boot-starter` 2.3.2) · Oracle(운영) / H2 Oracle 호환 모드(local·test)
· Redis Sentinel · JWT(jjwt 0.11.5) · Apache POI 5.2.3 · springdoc-openapi-ui 1.7.0(API 문서 화면) · Lombok · JUnit 5

- **쓰기는 JPA, 여러 표를 묶는 조회는 MyBatis** 로 나눈다(2026-12-04 결정. 새 DB 설계가 표 53개 · 외래 키 67개로 정규화되어 조인이 많은 목록 · 검색 · 집계를 JPQL 만으로 쓰기 어렵다). 어느 쪽에 무엇을 쓰는지와 지킬 것은 2.1절. MyBatis 는 사내 다른 프로젝트가 이미 쓰고 있어 사내 미러에 있다. 의존성은 첫 매퍼를 만드는 PR 에서 `build.gradle` 에 한 줄로 더한다.

## 2. 금지 사항

- **Java 8 문법만.** `var`, `record`, text block(`"""`), switch 식, `List.of`/`Map.of`, `String.isBlank()`, `Optional.isEmpty()`, `stream().toList()` 금지. `javax.*` 를 쓴다(`jakarta.*` 아님).
- **SQL 은 MyBatis XML 매퍼의 조회에만 쓴다.** `@Query(nativeQuery = true)`, `JdbcTemplate`, `createNativeQuery`, MyBatis 애너테이션 SQL(`@Select` 등), MyBatis 로 하는 쓰기(`insert` · `update` · `delete`)는 쓰지 않는다. 쓰기와 한 표 조회는 JPA(파생 쿼리 · JPQL · `Specification`)로 한다. 규칙은 2.1절.
- **Oracle 에서 깨지는 것 금지** (이름 규칙과 VARCHAR 길이는 `OracleSchemaTest` 가 검사한다):
  - 테이블 이름은 `IV_` 로 시작. 테이블·컬럼·인덱스·시퀀스 이름은 30자 이내.
  - 예약어를 이름으로 쓰지 않는다: USER, COMMENT, SIZE, LEVEL, DATE, NUMBER, ROW, MODE, TYPE, FILE, ORDER, VALUE ... (`INTERVIEW_TYPE`, `ROW_NO`, `SOURCE_KIND` 처럼 바꾼다)
  - PK 는 `@SequenceGenerator(allocationSize = 1)`. `IDENTITY` 금지.
  - `VARCHAR` 길이는 1000 이하(한글 3바이트 × 1000 < Oracle 한도 4000바이트). 더 길면 `@Lob`.
  - 빈 문자열은 Oracle 에서 NULL 이다. 자유 입력 문자열 컬럼에 `nullable = false` 를 걸지 않는다. `'' = ''` 같은 비교에 기대지 않는다.
  - `IN (...)` 에 1000개 넘게 넣지 않는다 → `Chunks.of(ids)` 로 나눈다.
  - **새 DB 설계(`docs/db-v2/`)로 옮긴 표는 그 설계를 따른다**(IV_ 없음, 이름 128자까지, 예 · 아니오는 `YnConverter`). 옮긴 표는 `OracleSchemaTest` 의 `NEW_DESIGN_TABLES` 에 더한다. 지금은 `persona`, `common_code_group`, `common_code` 와 에이전트 관리의 여섯 표(`agent`, `question_generation_setting`, `question_type`, `follow_up_setting`, `report_setting`, `report_item`), 신입의 채용 시즌 `new_grad_recruitment` 와 지원자 표 아홉(`new_grad_applicant`, `new_grad_applicant_basic` · `_education` · `_course` · `_certificate` · `_award` · `_activity` · `_career` · `_essay`), 신입 면접 일정의 표 셋(`new_grad_interviewer_group`, `new_grad_applicant_schedule`, `new_grad_interviewer_schedule`), 신입 질문 만들기의 표 넷(`new_grad_pre_interview_report`, `new_grad_question_set`, `new_grad_question`, `new_grad_question_type_judgment`), 경력의 지원자 표 일곱(`experienced_applicant`, `experienced_applicant_education` · `_work_career` · `_research_career` · `_language_certificate` · `_activity` · `_motivation`)과 불러오기 표 둘(`experienced_applicant_import`, `experienced_applicant_import_result`), 첨부파일 표(`experienced_applicant_attachment`), 면접 일정 표 둘(`experienced_interview_schedule`, `experienced_interview_schedule_interviewer`), 경력 질문 만들기의 표 다섯(`experienced_pre_interview_report`, `experienced_pre_interview_report_attachment`, `experienced_question_set`, `experienced_question`, `experienced_question_type_judgment`), 경력 면접 중 · 뒤의 표 아홉(`experienced_interview_session`, `experienced_interview_utterance`, `experienced_follow_up_recommendation`, `experienced_follow_up_adoption`, `experienced_question_asked_mark`, `experienced_interviewer_memo`, `experienced_interview_evaluation`, `experienced_interview_report`, `experienced_mail_delivery`, 2026-12-05 21:32 판에서 더한 표 넷(`new_grad_question_asked_mark`, `permission`, `permission_assignment`, `question_bank`. 뒤의 셋은 표만 있다)이다.
  - **새 구상(`docs/db-v2/20261204/`)이 있는 표는 그 구상을 따른다**(2026-12-05. 예전 설계 `docs/db-v2/db-design.md` 와 다르면 새 구상이 기준이다). 지금은 `persona`, 에이전트 관리의 여섯 표(`docs/db-v2/20261204/agent-db.md`), 신입의 채용 시즌과 지원자 표 아홉(`docs/db-v2/20261204/new-grad-db.md`), 신입 면접 일정의 표 셋(`docs/db-v2/20261204/new-grad-schedule-db.md`), 신입 질문 만들기의 표 넷(`docs/db-v2/20261204/new-grad-generation-db.md`), 경력의 지원자 표 일곱과 불러오기 표 둘· 첨부파일 표 · 면접 일정 표 둘 · 질문 만들기의 표 다섯 · 면접 중 · 뒤의 표 아홉(`docs/db-v2/20261204/experienced-db.md` 의 1 ~ 26번 표 모두. 다만 면접 방 · 받아 적기 · 리포트 작업 · 메일 발송은 아직 공통 기능이 돌리고 경력의 표에는 옮겨 적는다. 아래 `experienced` 줄)이다. 글자 ID(머리글자 3 + 날짜 8 + 번호 8, `common.DatedIdGenerator` 와 공유 시퀀스 넷), 지우기는 줄을 지우지 않고 `is_deleted` 를 `Y` 로, 등록 · 수정 네 칸은 비우지 않는다(서버가 넣은 줄은 `SYSTEM`).
- **엔티티 사이에 `@ManyToOne` 등 연관을 걸지 않는다.** 다른 엔티티는 `Long xxxId`(글자 ID 인 표는 `String xxxId`)로만 가리킨다(기능 패키지 간 결합과 지연 로딩 문제를 피한다).
- JSON 모양 데이터(profile, summary, content, scores)는 `@Lob @Convert(converter = JsonNodeConverter.class)` 로 CLOB 에 저장한다.
- **블라인드 항목(성별, 생년월일, 가족, 주소 등)을 저장·응답·Agent 요청에 넣지 않는다.** Agent 로 가는 DTO(`agent/dto/AgentDtos`)와 방 context 에 면접자 이름·수험번호를 넣지 않는다. 바꿨으면 `BlindFieldTest` 를 돌린다.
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

- 매퍼 인터페이스는 주인 기능 패키지에 `…QueryMapper` 로 둔다(`@Mapper`). 예: `newgrad` 의 `NewGradApplicantQueryMapper`.
- SQL 은 XML 에만 쓴다: `src/main/resources/mapper/<기능>/<매퍼 이름>.xml`. `namespace` 는 매퍼 인터페이스의 전체 이름.
- 결과는 그 패키지의 조회 전용 DTO(`…Row`)로 받는다. **엔티티로 받지 않는다**(JPA 영속성 컨텍스트와 어긋난다). `resultType` 에 DTO 를 쓰고, 열 이름은 `map-underscore-to-camel-case` 로 필드에 맞춘다. `association` · `collection` 으로 중첩해 받지 않고 평평한 줄로 받아 서비스에서 묶는다.
- 매퍼는 그 기능의 service 만 부른다. 다른 기능의 데이터가 필요하면 지금처럼 그 기능의 service 를 부른다(다른 기능의 표를 조인하는 것은 된다. 그 매퍼의 주인은 화면의 주인 기능이다).

**Oracle 19c 와 H2(Oracle 호환 모드) 양쪽에서 돌아가는 SQL 만**

- 조인은 `JOIN … ON` / `LEFT JOIN … ON`. Oracle 의 `(+)` 조인을 쓰지 않는다.
- 페이지는 `OFFSET #{offset} ROWS FETCH NEXT #{size} ROWS ONLY`. `ROWNUM` 으로 자르지 않는다.
- 쓰지 않는 것(H2 에서 돌지 않거나 결과가 다르다): `CONNECT BY`, `PIVOT`, 힌트(`/*+ … */`), `SYSDATE` · `SYSTIMESTAMP`, `TO_DATE` · `TO_CHAR` 에 형식 글자 넣기. 지금 시각은 `Times.now()` 를 파라미터로 넘긴다. NULL 처리는 `COALESCE`, 분기는 `CASE`(`NVL` · `DECODE` 대신).
- `IN` 목록은 1000개 이하: 서비스에서 `Chunks.of(ids)` 로 나눠 여러 번 부르고 합친다. `foreach` 에 그대로 넘기지 않는다.
- CLOB 칸을 `WHERE` · `ORDER BY` · `GROUP BY` · `DISTINCT` 에 쓰지 않는다. 빈 문자열과의 비교(`= ''`)에 기대지 않는다(Oracle 에서 NULL).

**안전**

- 값은 `#{}` 로만 넘긴다. **`${}` 금지**(SQL 주입). 정렬 칸을 바꿔야 하면 `<choose>` 에 칸을 하나씩 적고, 화면에서 받은 값은 Java 의 enum 으로 걸러 넘긴다.
- 블라인드 항목은 표에 없지만, 다른 표에서 가져오는 칸도 응답에 블라인드 항목이 섞이지 않는지 본다(`BlindFieldTest`).
- 조건은 `<where>` · `<if>` 로 조립한다. `1 = 1` 을 쓰지 않는다.

**트랜잭션**

- 조회 서비스 메서드는 `@Transactional(readOnly = true)`. JPA 와 MyBatis 는 같은 DataSource · 같은 트랜잭션을 쓴다.
- 같은 트랜잭션에서 JPA 로 저장한 뒤 MyBatis 로 다시 읽으면 아직 DB 에 가지 않은 변경은 보이지 않는다. 그럴 때는 읽기 전에 `entityManager.flush()` 를 부르거나, 저장과 조회를 나눈다.

**표 · 칸 이름이 바뀔 때**

- `OracleSchemaTest` 와 `validate` 는 엔티티만 본다. **매퍼 XML 의 표 · 칸 이름은 검사되지 않는다.** 엔티티(표)를 바꾸면 `src/main/resources/mapper` 에서 그 표 이름을 찾아 함께 고친다.
- 매퍼마다 H2 에서 실제로 실행하는 테스트를 둔다(조건 분기마다 한 번). Oracle 에서의 확인은 Oracle 확인 때 한다(`docs/database.md`).

**설정**(첫 매퍼를 만드는 PR 에서 `application.yml` 에 넣는다)

```yaml
mybatis:
  mapper-locations: classpath:mapper/**/*.xml
  configuration:
    map-underscore-to-camel-case: true
    jdbc-type-for-null: 'NULL'   # Oracle 은 NULL 파라미터의 형을 모르면 오류(부적합한 열 유형: 1111)를 낸다
```

절차는 skill `add-query-mapper` 에 있다.

## 3. 패키지 규칙

`com.interview.<feature>` 한 패키지 안에 그 기능의 controller / service / repository / entity / dto 를 **모두** 둔다(계층별 패키지 없음).

| 패키지 | 내용 |
| --- | --- |
| `common` | ApiException, 오류·목록 응답, `Times`(시각), `Chunks`, JSON 변환기. **여기에 기능 코드를 넣지 않는다** |
| `auth` `user` | JWT·보안 설정·TokenStore·AuthProvider / 사용자 |
| `recruitment` `candidate` `upload` `matching` `interview` | 면접 전 |
| `persona` | 면접 페르소나(목록·관리, 기본 다섯 가지 넣기, 면접에 적용되는 페르소나 고르는 규칙) |
| `code` | 코드 관리(코드 그룹과 코드. 그룹 · 코드 더하기, 이름 · 추가 내용 · 순서 · 사용 고치기). 다른 기능은 `CodeService` 로 코드를 읽는다(지금은 페르소나의 배지 색, 에이전트 관리의 유형 `APPLICANT_TYPE`) |
| `briefing` `question` `questionbank` | 사전 리포트와 질문(예상 꼬리질문, 질문 피드백 포함) |
| `room` `internal` | 면접 중(방·전사·꼬리질문) / Agent 콜백 |
| `evaluation` `report` `job` | 면접 후(평가·보고서) / AI 작업 |
| `agent` | Agent 클라이언트(`AgentClient`: HTTP, Fake) |
| `dashboard` `seed` | 집계 / local 시드 |
| `adminstats` | 관리자 집계(운영 현황판, AI 품질, 면접관 편차). 읽기 전용. 다른 기능의 repository 집계 쿼리를 읽어 조립한다 |
| `mail` | 메일 발송(발송 기록 `IV_MAIL_DELIVERY`, 주기적으로 보내기와 다시 시도, 보내는 곳 `MailSender`). 무엇을 누구에게 보낼지는 부르는 기능이 정한다(지금은 `experienced.ExperiencedMailService`: 경력 면접의 리포트) |
| `systemstatus` | 시스템 상태(서비스 연결, AI 작업 대기, 일별 면접 방 수)와 AI 모델 보기(`/admin/models`, Agent `/health` 의 `models` 를 옮긴다). 읽기 전용. `job`·`room` 의 집계 쿼리와 `AgentClient.health()` 를 읽어 조립한다 |
| `agentconfig` | 에이전트 관리(면접 종류마다 질문 유형, 질문 생성 설정, 꼬리 질문 추천, 리포트 작성 설정). 관리자 전용 |
| `apidocs` | API 문서 화면(Swagger UI)의 설정. `springdoc.api-docs.enabled` 가 켜져 있을 때만 뜬다(local 의 기본). API 명세의 원본은 여전히 `docs/contract/api-contract.md` 다. 컨트롤러에 Swagger 애너테이션을 달지 않는다(설명은 문서에 쓴다) |
| `memo` | 면접 방의 내 메모(면접위원마다 따로 저장하고 적은 사람만 본다) |
| `newgrad` | 관리자 > 신입: 채용 시즌, 시즌마다 지원자 정보 파일 8종(지원자 표 아홉)과 면접 일정 파일(인성 · 직무 × 지원자 · 면접위원. 일정 표 셋), 평가위원조 보기와 고치기, 시즌의 마감일과 자동 마감, 시즌마다 지원자의 사전 리포트와 지원자 × 면접 종류의 질문(질문 만들기의 표 넷. 만들기 · 다시 시도는 `NewGradGeneration` 이 AI 작업 표를 거치지 않고 스스로 한다). 관리자 전용 |
| `experienced` | 관리자 > 경력: 채용 시스템에서 불러온 지원자 정보 일곱 가지(새 구상의 표 일곱. 새 지원자만 받고, 유형은 서버가 학력 · 근무경력으로 정한다 `ExpTypes`)와 불러오기 기록 · 지원자별 결과(표 둘. 불러오기 본문은 `ExpImporter`), 첨부파일(표 하나. 원본은 받아서 파일 저장소에 두고 글자를 뽑는다 `ExpAttachments`), 면접 일정과 면접위원(표 둘. 불러올 때마다 갱신하고 유형 + 면접 종류 코드로 에이전트를 맞춘다 `ExpInterviewSchedules`), 지원자의 사전 리포트와 지원자 × 면접 종류의 질문(질문 만들기의 표 다섯. 만들기 · 다시 시도는 `ExpGeneration` 이 AI 작업 표를 거치지 않고 스스로 한다. 스스로 시작하는 규칙은 `ExpAutoGeneration`: 첨부파일이 모두 끝나면 사전 리포트, 일정이 맞춰진 면접 종류의 질문, 다시 추출이 끝나면 둘 다 다시. 기본 질문은 면접 방이 읽는 `IV_QUESTION` 에도 옮겨 적는다), 첨부파일의 글자 추출, 면접 일정과 면접 평가. 면접 중 · 뒤의 표 아홉: 면접 방 · 받아 적은 말 · 꼬리 질문 추천 · 채택 · 메모 · AI 리포트 · 메일은 공통 기능(`room` · `memo` · `job` · `report` · `mail`)이 돌리고, 그 기능이 내는 알림(`RoomChangedEvent` · `FollowUpUsedEvent` · `MyMemoSavedEvent` · `AiJobChangedEvent` · `ReportSavedEvent` · `MailDeliveryChangedEvent`)을 `ExpInterviewRecordListener` 가 듣고 `ExpInterviewRecords` 가 경력 면접의 것을 면접ID 로 새 표에 옮겨 적는다(놓친 것은 주기적으로 다시 맞춘다). 관리자 > 경력 > 면접 평가와 면접위원 화면의 AI 리포트 · 메일 상태는 새 표를 읽는다. 면접위원이 리포트 항목마다 적는 면접 평가(`ExpEvaluations`. 적은 본인만 본다)는 새 표에만 있다. 물었음 표시 표는 아직 쓰지 않는다. 관리자 전용 |
| `myquestion` | 면접위원마다 다시 만든 질문(면접 × 면접위원마다 하나. 내 화면에만 쓰인다). 앞 판의 것이다: 신입 조 면접과 경력 면접 전은 2026-12-05 부터 질문 묶음 표(`new_grad_question_set` · `experienced_question_set`)의 면접위원 묶음을 쓴다(`newgrad.NewGradMyService`, `experienced.ExperiencedMyService`). 경력 화면은 새 묶음이 없을 때만 앞 판에서 다시 만든 것을 읽는다. **다시 만들기는 요청 안에서 Agent 를 부른다**(5장 5번의 예외: 화면이 응답으로 새 질문을 받는다. Agent 호출은 트랜잭션 밖) |

- 다른 기능의 데이터가 필요하면 그 기능의 **service** 를 부른다. 읽기 전용 조립(`InterviewAssembler`)만 repository 를 직접 쓴다.
- enum, 오류 코드, 설정(`@ConfigurationProperties`)은 **주인 기능의 패키지**에 둔다. 예: `InterviewStatus` → `interview`, `app.matching.*` → `matching/MatchingProperties`, `app.live.*` → `interview/LiveProperties`, `app.evaluation.*` → `evaluation/EvaluationProperties`.
- 오류는 `ApiException.notFound("X_NOT_FOUND", "한국어 메시지")` 처럼 코드 문자열을 바로 쓴다. 응답 모양은 `{ code, message, details }` 로 고정.
- 시각: DB 는 `LocalDateTime`(`Times.now()`), 응답은 `OffsetDateTime`(`Times.toOffset`), 요청은 `Times.toLocal`.
- 목록 응답은 `ListResponse`(`{items}`) 또는 `PageResponse`(`{items,page,size,total}`).

## 4. 교체 지점 (인터페이스 + 설정)

| 인터페이스 | 구현 | 고르는 설정 |
| --- | --- | --- |
| `agent.AgentClient` | `HttpAgentClient`, `FakeAgentClient` | `app.agent.mode=http\|fake` |
| `candidate.imports.CandidateSource` | `upload.ExcelCandidateSource`, `ApiCandidateSource`(자리) | 호출하는 컨트롤러 |
| `auth.TokenStore` | `InMemoryTokenStore`, `RedisTokenStore` | `app.token-store.type=memory\|redis` |
| `auth.AuthProvider` | `DevLoginAuthProvider`(local), `AdSsoAuthProvider`(ad, 자리) | 프로파일 |
| `matching.InterviewerMatcher` | `JdBasedInterviewerMatcher` | `app.matching.strategy=jd` |
| `job.AiJobHandler` | 브리핑·AI 평가·보고서 실행기 | `JobType` |
| `user.HrDirectory` | `FakeHrDirectory`(지어낸 견본). 실제 인사 정보 연동은 아직 없다 | `app.hr.mode=fake` |
| `user.DepartmentDirectory` | `FakeDepartmentDirectory`(지어낸 견본 부서 여섯. 사람의 부서는 사용자의 부서 이름으로 찾는다). 부서에 관리자 권한 주기가 쓴다(2026-12-06). 사내 DEPARTMENT · USERS 표를 읽는 구현은 사내에서 붙인다 | `app.hr.mode=fake` |
| `user.GrantSource` | `InterviewGrantSource`(기존 면접의 면접위원 배정), `newgrad.NewGradGrantSource`(신입 평가위원조의 면접위원과 면접일). 구현이 여럿이면 모두 읽어 합친다 | `app.grant.interview-source=true\|false`, `app.new-grad.grant-source=true\|false` |
| `newgrad.NewGradFileReader` | `ExcelNewGradFileReader`(엑셀의 첫 행 = 열 이름. 열 표는 `newgrad-columns.yml`) | 구현은 하나만 뜬다. 열 이름만 바뀌면 `app.new-grad.columns-location` 의 파일을 고친다 |
| `briefing.BriefingLimits` | `newgrad.NewGradBriefingLimits` · `experienced.ExperiencedBriefingLimits`(경력 가져오기로 만든 면접은 에이전트의 질문 생성 설정을 쓴다. 신입은 2026-12-05 부터 면접을 만들지 않아 `NewGradBriefingLimits` 는 앞 판의 면접에만 닿는다). 값을 주는 구현이 없는 면접은 `app.briefing.*` | 구현이 맡는 면접인지로 정한다 |
| `experienced.ExperiencedSource` | `FakeExperiencedSource`(지어낸 견본). 고객 채용 시스템 연동은 아직 없다 | `app.experienced.source=fake` |
| `mail.MailSender` | `LogMailSender`(보내지 않고 로그만), `KnoxMailSender`(사내 메일. 자리만 있다. 사내에서 채운다 → `docs/mail.md`) | `app.mail.mode=off\|log\|knox`(기본 off: 보내지 않는다) |
| `interview.ScheduleSource` | `experienced.ExperiencedScheduleSource` · `newgrad.NewGradScheduleSource`(이 면접의 일정이 올린 줄에서 오는가). 구현이 여럿이면 하나라도 맡으면 "파일에서 온 면접"이다 | 그런 면접의 일정을 바꾸게 할지는 `app.interview.reschedule-from-file=false\|true` |
| `experienced.AttachmentStore` | `LocalAttachmentStore`(서버의 폴더 하나 `app.experienced.attachment-dir`. 경력 첨부파일의 원본을 둔다. 원본은 DB 에 넣지 않는다. 서버가 두 대면 같은 폴더를 보아야 한다) | `app.experienced.attachment-store=local` |
| `experienced.AttachmentExtractor` | `FakeAttachmentExtractor`(견본의 글을 그대로 준다). 실제 추출기는 이 레포에 없다. **경력 이력서 처리는 사내에서 먼저 만든 것(여러 형식의 파일 → 파일마다 정규식으로 개인정보 블라인드 → LLM 으로 사전 리포트와 질문)을 기반으로 한다. 여기에 새로 만들지 말고 사내 것을 옮겨 온다**(공통 문서 `19-handoff-2026-11-30.md` 6장) | `app.experienced.extractor=fake` |

새 구현을 붙일 때는 기존 구현을 고치지 말고 **새 클래스 + 설정값**으로 한다.

## 5. 기능을 추가하는 순서

1. API 명세를 확인한다. API 명세에 없는 API 면 먼저 6장 절차.
2. 주인 패키지를 정한다(없으면 새 패키지). 엔티티 → repository → service → dto → controller 순으로 만든다. 여러 표를 묶는 조회면 repository 대신(또는 함께) 조회 매퍼를 만든다(2.1절).
3. 엔티티를 만들거나 바꿨으면 `./gradlew generateOracleSchema` 로 `db/oracle/schema.sql` 을 다시 만든다.
4. 권한을 건다: ADMIN 전용은 컨트롤러에 `@PreAuthorize("hasRole('ADMIN')")`, 면접 단위 쓰기는 서비스 첫 줄에 `interviewAccess.requireWritable(interviewId, user)`.
5. 오래 걸리는 Agent 호출은 요청 스레드에서 하지 않는다. `AiJobService.submit(...)` + `AiJobHandler` 로 만든다. Agent 호출은 트랜잭션 밖, 저장만 `@Transactional`. (신입 · 경력의 사전 리포트 · 질문 만들기는 자기 표에 상태 · 다시 시도를 두므로 `newgrad.NewGradGeneration` · `experienced.ExpGeneration` 이 같은 스레드풀에서 스스로 돌린다.)
6. 테스트를 쓴다(`ApiTestSupport` 를 상속하면 로그인·호출·대기 도우미가 있다). local 에서 화면이 보이게 하려면 `seed/LocalSeedRunner` 에 가짜 데이터를 더한다.
7. 문서를 고친다(`docs/` 의 해당 파일, 필요하면 이 파일).
8. `./gradlew build` 가 통과하는지 확인한다.

자세한 절차는 `.opencode/skills/` 에 있다: `add-api-endpoint`, `add-entity-and-migration`, `add-query-mapper`, `change-api-contract`, `add-candidate-source`, `port-legacy-feature`. 하려는 일에 맞는 것을 모르겠으면 `dsinterview-skills` 를 본다.

## 6. API 변경 절차

- 원본은 세 레포 공통 문서(`docs/03-api-contract.md`)이고, 이 레포의 `docs/contract/api-contract.md` 는 복사본이다.
- API 명세를 바꿔야 하면: **코드부터 고치지 않는다.** 변경안(무엇을, 왜, 어느 레포가 영향받는지)을 적어 세 명이 합의 → API 명세 네 개(원본과 세 레포의 복사본)를 같은 날 같은 내용으로, 문서만 담은 PR로 먼저 올린다(제목에 `[API 변경]`, 세 명 모두 확인) → 코드는 그 뒤에 레포마다 따로 올린다.
- 필드 **추가**는 하위 호환이다(먼저 백엔드가 내보내고 프론트가 나중에 쓴다). 이름 변경·삭제·의미 변경은 호환이 깨지므로 새 필드를 추가하고 옛 필드를 한동안 함께 둔다.
- API 명세에 모양이 안 적힌 응답(예: 대시보드, 자동 매칭 결과)은 `docs/open-questions.md` 에 적어 둔 모양을 따른다.

## 7. 명령어

```bash
./gradlew build                    # 컴파일 + 테스트 (끝내기 전에 반드시)
./gradlew test                     # 테스트만
./gradlew test --tests '*CoreFlow*'
./gradlew bootRun                  # local, 8080. Agent 없이 AI 작업까지: AGENT_MODE=fake ./gradlew bootRun
./gradlew generateOracleSchema     # db/oracle/schema.sql 다시 만들기
```

- Windows 는 `gradlew.bat`. JDK 는 8 이어야 한다(`java -version`).
- `DocsReferenceTest` 는 이 파일 · README · `docs/` · `.opencode/skills/` 에 적힌 파일 이름이 실제로 있는지 본다. 파일을 옮기거나 지웠으면 문서도 같이 고친다.
- 테스트 프로파일은 `local,test`: 메모리 H2 + Fake Agent + 시드. 테스트 클래스들이 DB 를 공유하므로 **다른 테스트가 만든 데이터에 기대지 말고**, 필요한 데이터는 그 테스트 안에서 만든다.

## 8. 브랜치 규칙 (3명이 동시에 작업, `dev` + `main`)

- 길게 사는 브랜치는 둘이다. `dev`는 작업을 모으는 곳이고, `main`은 매주 화요일에 올리는 확인된 지점이다.
- 작업 브랜치는 `dev`에서 따서 하루 이틀 안에 PR로 `dev`에 합친다(스쿼시 병합: 작업 하나가 커밋 하나로 남는다). 오래 사는 작업 브랜치를 두지 않는다.
- `main`에는 직접 커밋하지 않는다. 화요일에 병합 담당이 세 서비스를 함께 띄워 확인한 뒤 `dev`를 `main`으로 올리고(일반 병합) 태그를 붙인다(예: `2026-w47`). 세 레포는 같은 날 같은 태그로 올린다.
- `dev`는 항상 빌드되고 테스트가 통과해야 한다. 깨졌으면 새 작업보다 복구가 먼저다.
- 작업 브랜치 이름은 `feat/<짧은-설명>`, `fix/<짧은-설명>`.
- PR은 작게 올린다(리뷰하는 사람이 15분 안에 읽을 크기, 한 가지 목적). 대략 300줄 이내다. PR 에 `./gradlew build` 결과를 붙인다.
- 커밋 메시지(= PR 제목)는 `<영역>: <무엇을 왜>` 한 줄, 한국어. 예: `speaker: 되묻기 구간 규칙 추가`. 영역은 기능 폴더나 패키지 이름이다. API 명세를 바꾸면 앞에 `[API 변경]`을 붙인다. `dev`에는 스쿼시로 합치므로 PR 제목이 그대로 커밋 한 줄이 된다.
- 리뷰는 1명, 영역이 다른 사람이 본다. API 명세를 바꾸는 PR은 세 명 모두 확인한다.
- 덜 끝난 기능은 **기능 플래그** 뒤에 두고 합친다: `application.yml` 의 `app.features.<이름>: false` → 코드에서 `@Value("${app.features.<이름>:false}")` 또는 `@ConditionalOnProperty`. 끝나면 플래그를 지운다.
- **공용 파일 수정을 최소화한다.** 충돌이 잦은 파일: `application.yml`, `build.gradle`, `SecurityConfig`, `LocalSeedRunner`, `excel-mapping.yml`, `db/oracle/schema.sql`, `AGENTS.md`.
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
| `interview-agent` (Python) | STT, 꼬리질문, 요약, 채점, 보고서 | 백엔드 → Agent: `agent/HttpAgentClient`. Agent → 백엔드: `internal/InternalRoomController`. 방 입장권 비밀키 공유 |

- **백엔드가 기록의 주인이다.** Agent 는 DB 에 닿지 않는다. Agent 가 저장할 것은 내부 API 로 백엔드에 보낸다.
- **AI 로직은 여기에 두지 않는다.** 프롬프트, 모델 호출, 유사도 계산, 텍스트 분석은 Agent 몫이다. 여기에는 저장·권한·업무 규칙만 둔다.
- Agent 없이 개발할 때는 `FakeAgentClient` 를 쓴다. API 명세 4장의 요청·응답 모양이 바뀌면 `AgentDtos`, `FakeAgentClient`, `HttpAgentClientTest` 를 함께 고친다.

## 10. 문서 위치

| 문서 | 내용 |
| --- | --- |
| `README.md` | 개요, 빠른 시작, 환경변수 |
| `docs/contract/api-contract.md` | API 명세(복사본) |
| `docs/architecture.md` | 패키지, 흐름, 교체 지점 |
| `docs/setup.md` | 설치·실행, 내부망 설정 |
| `docs/database.md` | 테이블, Oracle 전환, Redis Sentinel |
| `docs/auth.md` | JWT, dev-login, AD SSO 를 붙일 자리 |
| `docs/excel-upload.md` | 엑셀 매핑, 오류 코드 |
| `docs/mail.md` | 메일 발송(언제 보내는가, 설정, 사내 메일을 붙이는 법) |
| `docs/open-questions.md` | 가정으로 구현한 것과 바꿀 위치 |
| `docs/db-v2/` | 새 DB 설계(설계 · 규칙 · Oracle 스크립트 · ERD · 비교 · 옮기는 순서. 2026-12-04 공통 설계에서 복사). `20261204/` 는 그 뒤의 새 구상(페르소나 · 에이전트 · 신입 지원자 · 시퀀스 · 코드. 2026-12-05 복사)이고, 다르면 새 구상이 기준이다 |
| `.opencode/skills/*/SKILL.md` | 작업별 절차 |

문서는 사실만 간결하게 쓰고, 코드가 바뀌면 같은 PR 에서 고친다.
