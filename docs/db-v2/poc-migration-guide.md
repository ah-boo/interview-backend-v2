# PoC를 새 DB 설계로 바꾸는 가이드 (바이브코딩용)

> 작성: 2026-12-02
>
> - **바꿀 것**: 개발팀 PoC 서버 `interview-backend-v2`(Java 8 · Spring Boot 2.7 · JPA · Oracle, 커밋 `9426e52` 기준. 소스 356개 · 테스트 60개 · 표 42개)
> - **기준**: 같은 폴더의 DB 설계 문서 넷 — `db-design.md`(표별 칸 · 제약), `db-rules.md`(규칙 · 미정), `db-entity-erd.md`(엔티티 · 연결), `db-schema-oracle.sql`(생성 스크립트, 표 48개)
> - **함께 볼 것**: `db-vs-poc.md`(PoC와 다른 점 전체), `handoff-permission-auto-delete.md`(권한 자동 삭제)
> - **바이브코딩**: AI 코딩 도구(Claude Code, opencode 등)에 단계별로 맡기고 사람은 결과를 확인하는 방식이다. 이 문서는 사람이 AI에게 무엇을 어떤 순서로 맡기고, 무엇을 확인할지를 적는다.

## 0. 한 줄 요약

**DB 설계 문서를 정답으로 놓고, 영역 12단계로 나눠 PoC 엔티티와 그것을 쓰는 코드를 바꾼다.** 각 단계가 끝날 때마다 빌드와 테스트가 통과해야 한다. 데이터는 옮기지 않는다. 아직 운영 데이터가 없으므로 새 스크립트로 DB를 처음부터 만든다.

## 1. 시작 전에 끝낼 것 (막히는 것)

아래가 끝나지 않으면 해당 단계에서 AI가 임의로 정하게 된다. **설계 쪽에서 먼저 정해 문서에 반영한 뒤 시작한다.**

| # | 정할 것 | 막히는 단계 | 지금 상태 |
|---|---|---|---|
| 1 | 점검 ①(일정 떼어 낼 때 `match_status`) · ②(권한 자동 삭제)를 `db-design.md` · `db-rules.md` 에 반영 | 7 · 8 | 정함, 문서 반영 전 |
| 2 | 점검 ③ 경력 "면접일이 지난 지원자" 기준, ④ "만드는 중" 줄 하나만, ⑤ 다음 채용 때 키 겹침, 외래 키 인덱스 9개 | 3 · 5 · 6 | 정하지 않음 |
| 3 | PoC 비교에서 나온 6가지(받아 적은 말 LIVE/POST, 추천 `CLIENT_ID`, 예상 꼬리 질문 수, 만들지 않음 까닭, 시간대 규칙, 엔티티 맞추기 순서) | 6 · 9 · 10 | 정하지 않음 |
| 4 | 사내 `USER` · `DEPARTMENT` 표의 실제 이름 · 키 칸 · 재직 여부 칸 | 8 | 받지 못함 |
| 5 | 질문 은행 표, AI 작업 영역(신입 "모두 다시 만들기" 예약) | 11 | 설계 전. 그때까지 PoC 표(`IV_QUESTION_BANK` · `IV_NG_REGEN_PLAN`)를 그대로 둔다 |
| 6 | 사내 Oracle의 `COMPATIBLE` 값이 12.2 이상인지(이름 128자를 쓰려면 필요) | 0 | 확인 전 |
| 7 | 개발팀 합의: `AGENTS.md` 의 DB 규칙이 바뀐다(3절) | 0 | 합의 전. 조회 규칙(3절 13번, MyBatis)만 2026-12-04에 백엔드 `AGENTS.md` 에 먼저 반영했다 |

## 2. 큰 원칙

1. **DB 설계 문서가 정답이다.** AI가 표 · 칸 · 형식 · 제약을 바꾸고 싶어 하면 멈추고 사람에게 묻게 한다. 바꿔야 하면 설계 문서를 먼저 고치고 생성 스크립트를 다시 만든다(`node tools/db/build-oracle-ddl.js`).
2. **API 명세는 될 수 있으면 그대로 둔다.** DB가 바뀌어도 화면이 받는 모양은 서버가 맞춰 준다. 바꿔야 하는 곳은 8절에 모았고, `AGENTS.md` 6장의 API 변경 절차(명세 PR 먼저)를 따른다.
3. **데이터는 옮기지 않는다.** 운영 데이터가 없으므로 `ALTER` 로 옮기는 스크립트를 쓰지 않는다. 새 스크립트로 처음부터 만든다. local의 시드(`seed/LocalSeedRunner`)는 단계마다 새 표에 맞춰 고친다.
4. **한 단계가 끝나면 빌드가 통과한다.** 단계 중간에는 옛 `IV_` 표와 새 표가 섞여 있어도 된다. 다만 `./gradlew build` 가 깨진 채로 다음 단계로 가지 않는다.
5. **PoC의 다른 규칙은 그대로다**: Java 8 문법, 엔티티끼리 `@ManyToOne` 금지(번호 · 키 값으로만 가리킨다), 블라인드 항목 금지, 기능 패키지 규칙, PR 300줄 안팎.
   - **조회 규칙만 바뀌었다**(2026-12-04 사용자 결정): 쓰기는 JPA, **두 표 이상을 묶는 목록 · 검색 · 페이지 · 집계는 MyBatis XML 매퍼**다. 그 밖의 SQL(`nativeQuery`, `JdbcTemplate`, MyBatis 쓰기 · 애너테이션 SQL)은 여전히 쓰지 않는다. 새 설계가 표 53개 · 외래 키 67개 · 복합 키 표가 많아 조인이 많은 화면(채용 시즌 목록의 집계, 시즌별 지원자 목록, 면접위원의 내 면접 목록, 사용자와 권한)을 JPQL만으로 쓰기 어렵기 때문이다. MyBatis는 사내 다른 프로젝트가 쓰고 있어 사내 미러에 있다. 규칙의 원본은 백엔드 `AGENTS.md` 2.1절, 절차는 백엔드 skill `add-query-mapper` 다(백엔드 브랜치 `feature/new-mockup-db-20261203` 에 반영).
6. **AI 로직은 손대지 않는다.** Agent(`interview-agent-v2`)와 주고받는 모양이 바뀌는 곳만 8절에 적었다.

## 3. 바뀌는 개발 규칙 (`AGENTS.md` 에서 고칠 것)

| # | PoC 규칙 | 새 규칙 | 고칠 곳 |
|---|---|---|---|
| 1 | 표 이름은 `IV_` 로 시작 | 접두 없음, 약어 없음 | `AGENTS.md` 2장, `OracleSchemaTest` |
| 2 | 이름 30자 이내 | 128자 이내(가장 긴 것 67자). `COMPATIBLE` ≥ 12.2 필요 | `AGENTS.md` 2장, `OracleSchemaTest` |
| 3 | `@SequenceGenerator(allocationSize = 1)`, 시퀀스 `IV_X_SEQ` | `allocationSize = 50`, 시퀀스 `표_sequence`. `id` 가 없는 표는 `@Id` 에 받은 키 · 부모 키(생성기 없음) | `AGENTS.md` 2장, 엔티티 |
| 4 | boolean = `NUMBER(1)` | `VARCHAR2(1 CHAR)` `Y` · `N`. 공통 변환기 `YnConverter`(`Boolean` ↔ `"Y"/"N"`)를 `@Convert` 로 쓴다. Hibernate의 `yes_no` 형은 `CHAR(1)` 로 잡혀 `validate` 에서 어긋날 수 있어 쓰지 않는다 | `common/json` 옆에 변환기, 엔티티 |
| 5 | 사람 = 이름 글자 · 사용자 번호 | 사번 `String`(`VARCHAR2(30 CHAR)`). 이름 · 부서는 저장하지 않고 사내 표에서 읽는다 | 엔티티, 서비스 |
| 6 | 등록 · 고친 칸이 표마다 다름 | 모든 표 `created_at`(NOT NULL) · `created_by`. 화면에서 고치는 표만 `updated_at` · `updated_by`. 공통 처리(`@PrePersist` · `@PreUpdate` 또는 JPA Auditing + 지금 사용자의 사번)로 채운다. 시스템이 넣는 줄은 `created_by` NULL | 공통 부품 |
| 7 | 스키마 원본 = 엔티티 → `generateOracleSchema` | **원본 = 설계 문서 → `db-schema-oracle.sql`.** 백엔드 `db/oracle/schema.sql` 은 이 파일을 그대로 복사한다. `generateOracleSchema` 와 `schemaFileIsUpToDate` 는 "엔티티와 `schema.sql` 의 표 · 칸 · 형식 · NULL이 같은지" 견주는 테스트로 바꾼다 | `tools/OracleSchemaGenerator`, `OracleSchemaTest`, `docs/database.md` |
| 8 | DB에 외래 키 · 검사 규칙 없음 | DB에 외래 키 47개 · 검사 규칙 · 함수 유니크 인덱스가 있다. 코드는 여전히 연관 없이 번호로 가리키되, **지우는 순서를 지켜야 한다**(설계 문서의 "지울 때" 순서) | 서비스 |
| 9 | 자유 입력 칸에 `nullable = false` 금지(빈 문자열 = NULL) | 설계에는 NOT NULL 글 칸이 있다(질문 생성 기준, 꼬리 질문 지침, 리포트 작성 지침, 질문 글 등). **서버가 저장 전에 빈 글을 400 으로 막는다.** 엔티티에는 설계대로 `nullable = false` 를 단다 | 서비스, 요청 검증 |
| 10 | 날짜 칸 `LocalDate`(`DATE`) 섞임 | 모두 `LocalDateTime`(`TIMESTAMP`). 날짜만 쓰는 값은 그날 00:00. 끝 시각(`end_at`)은 포함하지 않는다 | 엔티티 |
| 11 | 열거형 = 문자열 | 같다(`@Enumerated(EnumType.STRING)`). 값은 설계 문서의 CHECK 목록과 글자까지 같아야 한다 | 엔티티 |
| 12 | 쉼표 목록 `StringListConverter` | 두 칸(`regeneration_reasons`, `referenced_information`)만 쓴다 | 엔티티 |
| 13 | 네이티브 SQL 금지(JPQL · 파생 쿼리 · `Specification` 만) | **반영함(2026-12-04)**: 쓰기와 한 표 조회는 JPA, 여러 표를 묶는 조회는 MyBatis XML 매퍼(`src/main/resources/mapper/<기능>/…QueryMapper.xml`, 결과는 `…Row` DTO, `#{}` 만, Oracle · H2 양쪽에서 도는 SQL만). **매퍼 XML의 표 · 칸 이름은 스키마 비교 테스트와 `validate` 가 잡지 못한다** — 표를 옮길 때 매퍼도 함께 고치고, 매퍼마다 H2 실행 테스트를 둔다 | `AGENTS.md` 1 · 2 · 2.1장, skill `add-query-mapper` |

**H2(local · test)에 대해**: 테스트는 지금처럼 H2 + `ddl-auto=create-drop`(엔티티에서 표를 만든다)으로 돌린다. 그래서 DB의 외래 키 · 검사 규칙 · 함수 인덱스는 H2 테스트에서 확인되지 않는다. 이것은 9절의 Oracle 확인으로 잡는다.

## 4. 0단계에서 만들 공통 부품

| 부품 | 하는 일 |
|---|---|
| `YnConverter` | `Boolean` ↔ `"Y"` / `"N"`. NULL은 NULL |
| 등록 · 고친 칸 채우기 | `created_at` · `created_by` · `updated_at` · `updated_by` 를 한 곳에서 채운다. 사번은 로그인한 사용자(`CurrentUser`)에서, 예약 작업 · Agent 콜백은 NULL |
| 시퀀스 규칙 | `@SequenceGenerator(name = "x", sequenceName = "표_sequence", allocationSize = 50)`. 예시 엔티티 하나를 만들어 AI가 따라 쓰게 한다 |
| 스키마 비교 테스트 | `schema.sql`(= `db-schema-oracle.sql` 복사본)을 읽어 엔티티의 표 · 칸 · 형식 · 길이 · NULL과 견준다. 아직 바꾸지 않은 `IV_` 표는 건너뛴다. 단계가 끝날 때마다 건너뛰는 목록이 줄어든다 |
| Oracle 확인 스크립트 | 컨테이너(예: `gvenzl/oracle-xe` 21 / 23 slim)에 `schema.sql` 을 실행하고, `ddl-auto=validate` 로 앱을 띄운다. 사내 19c와 판이 다르므로 마지막에 사내 개발 DB에서 한 번 더 한다 |

## 5. 단계

순서는 설계 순서(다른 표가 많이 가리키는 표부터)를 따르되, 지우기만 하면 되는 것을 앞에 둔다. 단계마다 PR을 여러 개로 나눈다(한 PR 300줄 안팎, 엔티티 → 서비스 → 테스트).

### 0단계 · 준비

- 할 일: 1절의 막히는 것 확인, 설계 문서 넷과 비교 문서를 백엔드 `docs/db-v2/` 에 복사, `AGENTS.md` 3절대로 고치기, 4절의 공통 부품, `db/oracle/schema.sql` 을 새 스크립트로 바꾸고 스키마 비교 테스트로 전환.
- 끝 조건: 빌드 통과(비교 테스트는 모든 `IV_` 표를 건너뛰는 상태).

### 1단계 · 뺄 기능 지우기

- 대상: `evaluation` 패키지(`IV_EVAL_CRITERION` · `IV_EVALUATION` · `IV_AI_EVALUATION`), `question.QuestionFeedback`(`IV_QUESTION_FEEDBACK`), `room.RoomEvent`(`IV_ROOM_EVENT`).
- 함께 고칠 곳: 이 셋을 읽는 `dashboard` · `adminstats` 의 집계, `job` 의 AI 평가 실행기, 관련 API · 테스트 · 시드 · `eval-criteria.yml`.
- 영향: 평가 · 질문 의견 API가 없어진다. 지금 목업 화면에는 없으므로 화면 영향은 없다(8절).
- 끝 조건: 빌드 통과, 남은 코드에서 세 패키지 이름이 검색되지 않는다.

### 2단계 · 에이전트 설정 · 페르소나 (`agentconfig`, `persona`)

| PoC 엔티티 | 새 표 | 핵심 변경 |
|---|---|---|
| `RecruitType` | `applicant_type` | 이름 · 칸 바꿈, `is_enabled` 뺌 |
| `InterviewKind` | `interview_kind` | 코드 NOT NULL, 칸 이름 바꿈, 등록 · 고친 칸 |
| `QuestionSetting` | `question_generation_setting` | **기본 키 = `interview_kind_id`**(생성기 없음), `persona_id` 뺌(2026-12-03 기본 페르소나를 없앰) |
| `QuestionType` | `question_type` | **질문 준비를 가리킨다**, `condition_join` 뺌, CLOB → VARCHAR2 |
| `QuestionTypeCondition` | (뺌) | 대상 조건 표 · 화면 처리 지우기 |
| `FollowUpSetting` · `ReportSetting` | `follow_up_setting` · `report_setting` | 기본 키 = 면접 종류, `include_bad` → `include_weak` |
| `ReportItem` | `report_item` | 저장 때 있던 항목은 `id` 를 두고 고친다(모두 지우고 다시 넣지 않는다) |
| `Persona` | `persona` | 칸 이름 바꿈, `is_recommended` 뺌, 가리키는 곳이 있으면 지우지 않고 끈다 |

- 처음 값: 유형 7줄, 면접 종류 14줄, 설정 · 리포트 항목, 페르소나 다섯(설계 문서의 처음 값 표).
- 영향: API 응답 모양은 그대로 둔다. 대상 조건을 받는 API 필드는 받아도 무시하거나, 명세 절차로 뺀다.

### 3단계 · 공통 지원자와 면접 (`candidate`, `interview`, `recruitment`, `upload`, `matching`)

| PoC | 새 설계 | 핵심 변경 |
|---|---|---|
| `Candidate` | `applicant` | 원본 키 · 구분 · 유형만. 이름 등은 원본 표에서 읽는다(4 · 5단계 전까지는 임시로 PoC 원본 JSON에서 읽는다) |
| `Interview` | `interview` | `interview_kind_id`, `interview_at`(날짜만), **상태 칸 없음**, 유니크 (지원자, 면접 종류) |
| `Recruitment` | `new_grad_recruitment`(신입만, 4단계) | 2026-12-03부터 신입은 채용 시즌 아래에 있다(`db-design.md` 3.2a). 경력 쪽에서 `recruitmentId` 를 쓰는 곳은 뺀다. 쓰는 곳은 모두 44개 파일 |
| `JobPosting` | (뺌) | 직무가 없다 |
| `UploadBatch` · `UploadError` | (뺌) | 신입 올린 기록은 4단계의 `new_grad_applicant_upload` |
| `matching` 패키지 | (뺌) | 직무 코드 기반 자동 배정이 없다. 면접위원은 일정으로만 들어온다 |

- **면접 줄을 만드는 때**: 지원자를 올리거나 가져올 때 그 유형의 면접 종류마다 만든다. 면접 종류를 더하면 그 유형의 지원자마다 더한다.
- **상태(`InterviewStatus`, 24개 파일)**: 저장하지 않고 계산한다. 경력은 면접 방(`interview_session.session_status`, 9단계), 신입은 상태 없음. 9단계 전까지는 PoC `IV_ROOM` 에서 읽는다.
- 영향: 면접 목록 응답의 `status` 는 서버가 계산해 그대로 내보낸다(모양 유지). 취소 상태는 없어진다.

### 4단계 · 신입 지원자 원본 (`newgrad`)

- `NewGradFile`(`IV_NG_FILE`, JSON) → `new_grad_applicant_upload` + 8표(`new_grad_applicant` …). 일정 파일 2종은 7단계에서 옮긴다.
- **채용 시즌을 먼저 만든다**(2026-12-03. `db-design.md` 3.2a): 옮기는 신입 데이터는 진행 중(`OPEN`)인 채용 시즌 한 줄을 만들어 그 아래에 넣는다(올린 기록 · 8표 · 공통 지원자의 `new_grad_recruitment_id`, 7단계의 일정 표 넷) **(임의: 시즌 하나, 이름은 옮길 때 정한다)**. PoC `IV_RECRUITMENT` 의 신입 채용이 여럿이면 채용마다 시즌을 하나씩 만든다. 신입 기본 키는 (채용 시즌, 접수번호 [, 순번])이다.
- `ExcelNewGradFileReader` 는 줄을 JSON 대신 8표의 엔티티로 만든다. 블라인드 칸은 읽지 않는다. 순번이 없는 입력과목 · 어학및자격은 파일의 줄 순서대로 순번을 매긴다.
- **올리기 규칙**: 한 트랜잭션에서 올린 기록 한 줄 → 바꿀 줄 지우기 → 새 줄 넣기. 면접일이 지난 지원자의 줄은 남기고, **새 파일에 있는 그 지원자의 줄은 버린다**(그러지 않으면 기본 키가 부딪힌다). 유형을 골라 올리면 그 유형만.
- 기본사항을 올리면 3단계의 `applicant` · `interview` 를 맞춘다(빠진 지원자 · 유형이 바뀐 지원자는 설계 문서의 지우는 순서대로).
- 끝 조건: 견본 엑셀 8종을 올려 지원자 화면이 전과 같게 보인다.

### 5단계 · 경력 지원자 원본 · 첨부파일 (`experienced`)

- `ExpTable`(JSON) → 경력 원본 6표, `ExpSyncLog` → `experienced_applicant_import`, `ExpAttachment` → `experienced_applicant_attachment`.
- **지문**: 지원자마다 원본 6표의 내용을 정해진 순서로 늘어놓아 SHA-256을 만든다. 같으면 아무것도 하지 않고, 다르면 그 지원자의 줄을 바꾸고 사전 리포트 · 기본 질문 묶음을 "다시 만들 것"으로 표시한다(6단계 전까지는 표시만 건너뛴다).
- **첨부파일**: 파일 지문이 바뀐 파일만 다시 추출한다. 원본 파일은 DB에 넣지 않고 `storage_path` 에 둔다. 추출기(`AttachmentExtractor`)는 그대로(사내 것을 옮겨 오는 일은 이 가이드 밖).
- 가져오기는 한 번에 하나(`RUNNING` 이 있으면 409 `IMPORT_RUNNING`), 실패하면 모두 되돌린다.
- 경력유형을 모르면 원본만 넣고 공통 지원자 · 면접을 만들지 않는다.

### 6단계 · 사전 리포트 · 질문 (`briefing`, `question`, `myquestion`, 신입 · 경력의 질문 묶음)

| PoC | 새 설계 | 핵심 변경 |
|---|---|---|
| `Briefing` | `pre_interview_report` | **지원자마다**, 다시 만들면 한 줄 더(`is_current`), `content` JSON 하나 |
| `NewGradQuestionSet` · `ExpQuestionSet` · `MyQuestionSet` | `interview_question_set` | **셋을 하나로**, `creator_kind` · `interviewer_employee_number`, 다시 만들면 한 줄 더 |
| `Question` | `interview_question` | 질문 묶음을 가리킨다, 물었음 · 숨김 칸 뺌(9단계의 표로) |
| (없음) | `pre_interview_report_attachment` | 경력 사전 리포트를 만들 때 첨부파일마다 한 줄 |

- **지금 쓰는 줄 바꾸기**: 새 줄은 `RUNNING` 으로 넣고, 다 만들면 한 트랜잭션에서 새 줄 `is_current = Y`, 앞 줄 `N`. 실패하면 앞 줄을 그대로 쓴다.
- 옮기는 묶음은 다시 만든 범위(`regeneration_scope`)를 `ALL`, 바탕 묶음(`base_question_set_id`)과 질문의 옮겨 온 줄(`copied_from_question_id`)을 NULL로 넣는다. PoC에는 고른 질문만 다시 만들기가 없다(2026-12-03에 더한 칸. `db-design.md` 3.26의 6번).
- `MyQuestionSet.QUESTIONS_JSON` 은 `interview_question` 줄로 푼다. 면접위원 화면은 "내 지금 묶음, 없으면 기본 묶음".
- AI 작업 실행(`AiJobService`)은 10단계까지 그대로 쓰고, 결과만 새 표에 쓴다.
- 영향: 질문 응답 모양은 유지한다. "만든 수 / 목표"는 `target_question_count` 로 계산한다.

### 7단계 · 면접 일정 (`newgrad` 일정, `experienced` 일정, `interview.InterviewAssignee`)

| PoC | 새 설계 |
|---|---|
| `NewGradGroupMeta`(`IV_NG_GROUP`) + `IV_NG_FILE` 의 일정 JSON 2종 | `new_grad_interviewer_group`, `new_grad_applicant_schedule`, `new_grad_interviewer_schedule`, `new_grad_schedule_upload` |
| `ExpInterviewLink`(`IV_EX_INTERVIEW`) | `experienced_interview_schedule`(+ `match_status`), `experienced_interview_schedule_interviewer` |
| `InterviewAssignee` | `interview_interviewer`(**신입 · 경력 모두**) |

- 일정이 바뀌면 `interview.interview_at` 과 `interview_interviewer` 를 맞춘다. 면접일이 지났거나 면접 방을 시작한 면접은 바꾸지 않는다.
- 조 고치기는 `version` 으로 함께 고치기를 막는다(409 `SCHEDULE_CHANGED`).
- 신입 일정 표 넷은 채용 시즌(`recruitment_id`) 아래에 있다(2026-12-03. `db-design.md` 3.31 ~ 3.34). 세 일정 표의 기본 키는 (채용 시즌, 면접 종류, 조 코드 / 접수번호 / 조 코드 + 사번)이다. 옮기는 줄은 4단계에서 만든 시즌에 넣는다. 일정을 읽는 곳은 모두 시즌을 건다.
- 일정 표 넷에는 면접 종류 코드(`interview_kind_code`, `PERSONALITY` · `JOB`)가 있다(2026-12-03). PoC 일정에는 면접 종류가 없고 한 조가 모든 면접 종류를 맡았으므로, 옮길 때 조 · 지원자 일정 · 면접위원 일정의 줄을 **인성 · 직무 두 벌로 넣는다** **(임의)**. 올린 기록은 PoC에 없으니 옮기지 않는다.
- 일정을 떼어 낼 때는 `interview_id` NULL과 함께 `match_status` 를 `NO_APPLICANT` 로 바꾸고, 유형이 바뀐 지원자는 새 면접 줄을 만든 뒤 다시 맞춘다(점검 ①).

### 8단계 · 권한 (`user`, `auth`)

- `UserAccount`(`IV_USER_ACCOUNT`) → `permission` · `permission_assignment`. **사용자 표를 만들지 않는다.** 이름 · 부서 · 메일 주소는 `HrDirectory` 로 사내 `USER` 에서 읽는다(실제 구현은 1절 4번을 받은 뒤. local은 `FakeHrDirectory`).
- `GrantSource` 들은 권한 줄을 만들거나 `end_at` 을 다시 계산하는 쪽으로 바꾼다(받은 곳마다 한 줄).
- **만료 · 거두기 = 줄 삭제**: 매일 0시 예약 작업, 거두기는 바로 삭제. 권한 확인은 계속 시각으로 본다(`handoff-permission-auto-delete.md`).
- 로그인: `GRANT_EXPIRED` 를 없애고 `GRANT_NONE` 하나(API 변경 절차).
- 사용자와 권한 목록(권한 줄 + 사내 `USER` + 마지막 면접일 계산)은 MyBatis 조회 매퍼로 만든다(3절 13번).
- `UserAccount` 를 쓰는 파일 26개. `user_id`(번호)로 사람을 가리키던 곳은 모두 사번으로 바꾼다.

### 9단계 · 면접 방 (`room`, `memo`, `internal`)

| PoC | 새 설계 | 핵심 변경 |
|---|---|---|
| `Room` | `interview_session` | 상태 `CREATED` · `LIVE` · `ENDED`, 시작 · 끝낸 사번, 메인 면접위원 |
| `Utterance` | `interview_utterance` | 글 VARCHAR2(1000), 질문 외래 키, 말한 사람 고치기 |
| `FollowUp` | `follow_up_recommendation` + `follow_up_adoption` + `question_asked_mark` | **채택 · 물었음을 면접위원마다** |
| `MyMemo` | `interviewer_memo` | 기본 키 (면접, 사번) |

- Agent 콜백(`internal/InternalRoomController`)의 저장 대상이 바뀐다. 1절 3번(LIVE/POST 구분, `CLIENT_ID`)을 정한 뒤 한다.
- 3단계에서 임시로 `IV_ROOM` 에서 읽던 면접 상태를 여기로 옮긴다.

### 10단계 · 면접 뒤 (`report`, `mail`, `job`)

- `Report` → `interview_report`(면접마다 한 줄, 상태 · 시도 횟수 · 다음 시도 때를 표에), `MailDelivery` → `mail_delivery`(리포트 × 사번, 제목 · 본문 저장 안 함).
- **`AiJob`(`IV_AI_JOB`, 26개 파일) 없애기**: 각 표의 상태 칸(사전 리포트 · 질문 묶음 · 첨부파일 · AI 리포트 · 메일)을 예약 작업이 `PENDING` · `RETRY` 순으로 집어 처리한다. 여러 서버가 같은 줄을 잡지 않게, 잡을 때 상태를 `RUNNING` 으로 바꾸는 갱신이 한 줄만 성공하도록 한다(조건부 `UPDATE … WHERE status = 'PENDING'` 을 JPQL로).
- `systemstatus` 의 "AI 작업 대기" 집계는 각 표의 상태를 합쳐 계산한다.

### 11단계 · 마무리

- 남은 `IV_` 표: `IV_QUESTION_BANK` · `IV_NG_REGEN_PLAN`(설계 전이라 둔다). 나머지 `IV_` 엔티티 · 시퀀스가 없는지 확인.
- 스키마 비교 테스트에서 건너뛰는 표가 위 둘뿐인지 확인.
- 9절의 Oracle 확인, 화면 확인.
- `docs/database.md` · `docs/architecture.md` · `README.md` 를 새 구조로 고친다(`DocsReferenceTest` 통과).

## 6. 바이브코딩 하는 법

### 6.1 AI에게 주는 것

- 백엔드 저장소에 복사한 `docs/db-v2/`(설계 문서 넷 + 비교 문서 + 이 가이드). AI가 늘 읽도록 `AGENTS.md` 10장 문서 표에 더한다.
- 한 번에 **한 단계의 한 PR** 만 맡긴다. 단계 전체를 한 번에 맡기면 300줄 규칙을 넘고 확인이 어렵다.

### 6.2 프롬프트 틀

```
너는 interview-backend-v2 를 새 DB 설계로 옮기는 중이다.
기준: docs/db-v2/db-design.md 의 3.N ~ 3.M 절(표: a, b, c)과 docs/db-v2/db-rules.md 의 N절.
이번 범위: (예) 2단계 중 question_generation_setting · question_type 만.
지킬 것:
- AGENTS.md 를 먼저 읽는다. Java 8, @ManyToOne 금지. 저장은 JPA, 여러 표를 묶는 조회는 MyBatis 매퍼(AGENTS.md 2.1절), 그 밖의 SQL 금지.
- 표 · 칸 · 형식 · 길이 · NULL · 기본 키는 db-design.md 와 글자까지 같게. 다르게 하고 싶으면 멈추고 묻는다.
- API 응답 모양(docs/contract/api-contract.md)은 바꾸지 않는다. 바꿔야 하면 멈추고 묻는다.
- 옛 엔티티(IV_...)를 쓰던 서비스 · 테스트 · 시드를 모두 새 엔티티로 바꾼다.
끝 조건:
- ./gradlew build 통과, 스키마 비교 테스트에서 이번 표가 통과.
- 바꾼 파일 목록, 지운 것, 설계와 다르게 한 것(있으면)을 보고한다.
```

### 6.3 단계마다 사람이 확인할 것

| # | 확인 | 방법 |
|---|---|---|
| 1 | 표 · 칸이 설계와 같다 | 스키마 비교 테스트 결과 |
| 2 | 빌드 · 테스트 통과 | `./gradlew build` 결과를 PR에 붙인다 |
| 3 | 화면이 전과 같게 보인다 | local에서 `interview-frontend-v2` 를 붙여 그 영역 화면을 눌러 본다 |
| 4 | 블라인드 칸이 없다 | `BlindFieldTest`, 새 원본 표에 생년월일 · 병역 · 성별 칸이 없는지 |
| 5 | API 모양이 그대로다 | 명세와 응답 비교. 바뀐 곳은 8절 목록에 있는 것뿐인지 |
| 6 | 지우는 순서 | 지원자 · 면접 · 면접 종류를 지우는 테스트가 Oracle에서 외래 키에 걸리지 않는지(9절) |

### 6.4 AI가 자주 틀리는 것

- `IV_` 접두나 약어 이름을 되살린다 → 비교 테스트가 잡는다.
- `allocationSize = 1` 을 그대로 쓴다.
- boolean을 `NUMBER(1)` 로 둔다 → `YnConverter` 를 쓰게 한다.
- 사람을 이름 글자나 사용자 번호로 저장한다 → 사번.
- 질문 묶음 · 사전 리포트를 다시 만들 때 줄을 덮어쓴다 → 새 줄 + `is_current`.
- 1 : 1 설정 표에 `id` 와 시퀀스를 만든다 → 기본 키는 `interview_kind_id`.
- "편의상" 공통 지원자 표에 이름을 복사한다 → 원본 표에서 읽는다.
- H2에서 통과했다고 끝낸다 → 외래 키 · 검사 규칙은 Oracle에서만 걸린다.

## 7. 단계별 영향 한눈에

| 단계 | 패키지 | 없애는 PoC 표 | 새 표 | API 변경 |
|---|---|---|---|---|
| 0 | `common`, `tools`, 문서 | - | - | 없음 |
| 1 | `evaluation`, `question`, `room`, `dashboard`, `adminstats`, `job` | 평가 3, 질문 의견, 방 기록 | - | 평가 · 질문 의견 API 삭제 |
| 2 | `agentconfig`, `persona` | 9(대상 조건 포함) | 8 | 대상 조건 필드(있으면) |
| 3 | `candidate`, `interview`, `recruitment`, `upload`, `matching` | 6 | 2 | 채용 · 직무 API 삭제, 면접 취소 상태 없음 |
| 4 | `newgrad` | (`IV_NG_FILE` 의 정보 파일 부분) | 9 | 없음 |
| 5 | `experienced` | 3 | 8 | 가져오기 결과의 수(더하는 것) |
| 6 | `briefing`, `question`, `myquestion`, `newgrad`, `experienced` | 5 | 4 | 없음(모양 유지) |
| 7 | `newgrad`, `experienced`, `interview` | 3 (+ `IV_NG_FILE`) | 7 | 없음 |
| 8 | `user`, `auth` | 1 | 2 | `GRANT_EXPIRED` · `REVOKED` 삭제 |
| 9 | `room`, `memo`, `internal` | 4 | 6 | Agent 내부 API(1절 3번에 따라) |
| 10 | `report`, `mail`, `job`, `systemstatus` | 3 | 2 | 없음(모양 유지) |
| 11 | 문서 | - | - | 없음 |

(새 표 수는 단계마다 처음 만드는 표로, 모두 합쳐 48개다. 없애는 PoC 표는 모두 40개이고, 남는 PoC 표는 `IV_QUESTION_BANK` · `IV_NG_REGEN_PLAN` 둘이다.)

## 8. 화면 · Agent에 미치는 것

| 대상 | 바뀌는 것 | 단계 |
|---|---|---|
| 화면(`interview-frontend-v2`) | 시스템 관리 > 사용자와 권한의 "회수됨", 로그인의 `GRANT_EXPIRED` 글(`handoff-permission-auto-delete.md`) | 8 |
| 화면 | 평가 · 질문 의견 화면이 있으면 지운다(지금 목업에는 없다) | 1 |
| 화면 | 면접 상태에 "취소"가 없어진다 | 3 |
| Agent(`interview-agent-v2`) | 받아 적은 말 · 꼬리 질문 추천을 보내는 내부 API의 값(LIVE/POST, `CLIENT_ID`, 말 순번 → 말 번호) | 9 |
| Agent | 질문 생성 요청에 대상 조건 · "참고할 지원자 정보"를 넣지 않는다(지원자 정보 전체, 블라인드 뺌) | 2 · 6 |

## 9. Oracle에서 확인하기

H2 테스트로는 외래 키 · 검사 규칙 · 함수 유니크 인덱스 · 128자 이름을 확인할 수 없다. 단계 3 · 6 · 7 · 10이 끝날 때와 11단계에 다음을 한다.

1. Oracle 컨테이너에 `schema.sql` 을 실행한다. 오류 0.
2. 앱을 `ddl-auto=validate` 로 띄운다. 엔티티와 DB가 다르면 뜨지 않는다.
3. 견본 데이터로 흐름을 한 번 돈다: 신입 엑셀 8종 올리기 → 일정 2종 올리기 → 질문 만들기 → 다시 올려 지원자 빼기(지우는 순서) / 경력 가져오기 → 첨부파일 추출 → 질문 → 면접 방 → 리포트 → 메일.
4. 함수 유니크 인덱스 확인: 같은 지원자의 "지금 쓰는" 사전 리포트를 둘 넣으면 막히는지.
5. 마지막에 사내 19c 개발 DB에서 1 · 2를 한 번 더 한다.

## 10. 이 가이드에서 정하지 않은 것

- 사내 경력 이력서 처리(추출 · 블라인드)를 옮겨 오는 일: `AGENTS.md` 4장대로 따로 한다.
- 질문 은행 · 신입 "모두 다시 만들기" 예약: 설계가 끝나면 이 가이드에 단계를 더한다.
- 브랜치 운영: `AGENTS.md` 8장(작업 브랜치 → `dev`, 스쿼시)을 따른다. 단계 중간에도 `dev` 가 빌드되어야 하므로 위 단계 순서를 지킨다.
