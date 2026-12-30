# interview-backend

면접 지원 웹 애플리케이션의 백엔드. 지원자·면접 일정·질문·면접 방·리포트의 **기록을 맡는다**(DB 에 쓰는 것은 이 서비스뿐이다).
AI(요약, 질문, STT, 보고서)는 별도 서비스인 Agent 가 하고, 백엔드는 Agent 를 부르고 결과를 저장한다.

```
브라우저(Vue) ──REST /api/v1 (JWT)──▶ 백엔드(이 레포) ── JPA ──▶ Oracle (local 은 H2)
     │                                   │  ▲
     │                          X-API-Key│  │ 저장 · 조회 /internal/v1
     └──WebSocket (입장권)──────────────▶ Agent(Python) ──▶ 사내 LLM / Whisper
```

- 스택: Java 8, Spring Boot 2.7.5, Gradle 7.5.1, Spring Data JPA, MyBatis(조회 전용), Oracle, Redis(Sentinel), JWT(jjwt), Apache POI
- API 명세: [docs/contract/api-contract.md](docs/contract/api-contract.md) (세 레포 공통 문서의 복사본)
- AI 코딩 도구(OpenCode)용 규칙: [AGENTS.md](AGENTS.md), 작업 절차: `.opencode/skills/`

## 빠른 시작 (local)

JDK 8 만 있으면 된다. Oracle·Redis·Agent 없이 뜬다.

```bash
./gradlew bootRun          # local 프로파일, 포트 8080
```

```bash
curl http://localhost:8080/api/v1/health
# {"status":"UP","agent":"DOWN"}   ← Agent 가 없으면 DOWN. 백엔드는 정상이다.

curl -X POST http://localhost:8080/api/v1/auth/dev-login \
     -H "Content-Type: application/json" -d '{"employeeNo":"E1001"}'
# accessToken 을 받아 Authorization: Bearer <토큰> 으로 쓴다.

curl -H "Authorization: Bearer <토큰>" http://localhost:8080/api/v1/experienced/applicants
```

- 처음 뜰 때 가짜 시드 데이터가 들어간다: 질문 유형 견본(`LocalSeedRunner`). 사람은 사내 표를 흉내 낸 H2 의 `DEV_USERS` · `DEV_DEPARTMENT`(견본 `resources/people/` 을 넣는다. 재직 · 휴직만 사람)이고, `E1001` 김서연이 처음 관리자(`app.permission.initial-admins`), `E1002`~`E1006` 은 견본 일정으로 면접위원 권한을 받는다. 신입 · 경력의 지원자 · 일정 · 질문은 각 기능의 견본(`NewGradSeed`, `ExperiencedSeed`)이 넣는다.
- DB 파일은 `./data/` 에 생긴다. 지우면 시드부터 다시 시작한다. 표 이름 앞에는 `DEV_` 가 붙는다(개발 서버와 같다. `DB_TABLE_PREFIX`). 예전에 만든 `data/` 폴더가 있으면 스키마나 값이 지금과 달라 읽을 때 오류가 날 수 있다. 서버를 끄고 `data/` 를 지운 뒤 다시 띄운다([docs/setup.md](docs/setup.md) 2장).
- Agent 없이 AI 호출(사전 리포트·질문·면접 뒤 리포트)까지 보려면 가짜 Agent 로 띄운다: `AGENT_MODE=fake ./gradlew bootRun`. 가짜 Agent 는 페르소나가 전달되는 것이 보이도록 준비된 질문 앞에 `[페르소나 이름]`을 붙인다(실제 Agent 는 페르소나를 반영한다: 면접 전 질문은 2026-11-30 부터, 면접 중 꼬리 질문 추천은 2026-12-06 부터)

## 명령어

| 명령 | 하는 일 |
| --- | --- |
| `./gradlew build` | 컴파일 + 테스트 + jar |
| `./gradlew test` | 테스트만 (메모리 H2 + Fake Agent) |
| `./gradlew bootRun` | local 로 실행 |
| `./gradlew generateOracleSchema` | 엔티티로부터 `db/oracle/schema.sql` 을 다시 만든다 |
| `./gradlew generateDesignConstraints` | 설계 SQL 에만 있는 기본값 · CHECK · 인덱스를 `db/oracle/design-constraints.sql` 로, 부모 없는 줄을 찾는 점검 SQL 을 `db/oracle/check-references.sql` 로 다시 만든다 |
| `./gradlew generatePrefixedSchema` | 개발 DB 용: `db/oracle` 의 스크립트에 표 접두사 `DEV_` 를 붙여 `build/db/oracle-prefixed/` 에 만든다(다른 접두사는 `-PtablePrefix=QA_`) |
| `./gradlew makeLocalRecruitDb` | 로컬에서 채용 시스템 뷰를 흉내 낸 두 번째 DB 를 만든다(`docs/experienced-view.md`) |
| `python db/newgrad-jd/make_sql.py` | 신입 JD 의 INSERT 문 `db/newgrad-jd/newgrad-jd.sql` 을 md 에서 다시 만든다(개발 DB 용은 뒤에 `DEV_`) |
| `python db/prompt/make_sql.py` | 프롬프트의 INSERT 문 `db/prompt/prompt.sql` 을 json 에서 다시 만든다(개발 DB 용은 뒤에 `DEV_`) |

## 프로파일

| 프로파일 | DB | 토큰 저장소 | 로그인 | 비고 |
| --- | --- | --- | --- | --- |
| `local` | H2 (Oracle 호환 모드, 파일 `./data/`), `ddl-auto=update` | 메모리 | dev-login | 시드 데이터. `bootRun` 의 기본값 |
| `dev` | Oracle, `ddl-auto=validate` | Redis Sentinel | (ad 와 함께) | 개발 서버. 개발용 기본 비밀키면 시작을 거부한다 |
| `prod` | Oracle, `ddl-auto=validate` | Redis Sentinel | (ad 와 함께) | 개발용 기본 비밀키면 시작을 거부한다 |
| `ad` | - | - | AD SSO **자리만 있음** | `prod,ad` 처럼 함께 켠다. [docs/auth.md](docs/auth.md) |

jar 로 실행할 때는 프로파일을 반드시 지정한다: `SPRING_PROFILES_ACTIVE=prod,ad java -jar build/libs/interview-backend-0.1.0.jar`

## 환경변수

| 이름 | 쓰는 프로파일 | 기본값 | 설명 |
| --- | --- | --- | --- |
| `SPRING_PROFILES_ACTIVE` | 전부 | (bootRun 은 `local`) | 프로파일 |
| `SERVER_PORT` | 전부 | `8080` | 포트 |
| `JWT_SECRET` | 전부 | local 만 개발용 값 | access 토큰 서명 키(HS256, 32바이트 이상) |
| `INTERNAL_API_KEY` | 전부 | `dev-internal-key` | 백엔드 ↔ Agent 의 `X-API-Key`. Agent 의 `SERVICE_API_KEY` · `BACKEND_API_KEY` 에 같은 값을 넣는다 |
| `ROOM_TICKET_SECRET` | 전부 | `dev-room-ticket-secret-change-me-32bytes!!` | 방 입장권 서명 키. 백엔드만 쓴다(Agent 는 입장권이 맞는지 백엔드에 묻는다. 2026-12-30) |
| `CORS_ALLOWED_ORIGINS` | 전부 | `http://localhost:5173` | 쉼표로 여러 개. prod 는 필수 |
| `AGENT_MODE` | local · dev | `http` | `http` 또는 `fake`(prod 는 늘 `http`) |
| `AGENT_BASE_URL` | 전부 | `http://localhost:8000` | 백엔드 → Agent REST 주소. prod 는 필수 |
| `AGENT_WS_BASE_URL` | 전부 | `ws://localhost:8000` | 프론트가 붙을 Agent WebSocket 주소(입장권 응답에 실린다). prod 는 필수 |
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | dev, prod | 없음 | Oracle 접속 |
| `HR_MODE` | 전부 | `db` | 사내 사람 · 부서를 읽는 곳(`db` = `USERS` · `DEPARTMENT` 표, `fake` = 지어낸 견본). [docs/inhouse-hr-tables.md](docs/inhouse-hr-tables.md) |
| `DB_POOL_SIZE` | dev, prod | 20 / 30 | 커넥션 풀 크기 |
| `DB_TABLE_PREFIX` | dev, local | `DEV_`(prod · 테스트는 빈 값) | 표 · 시퀀스 이름 앞에 붙이는 환경 접두사(`app.db.table-prefix`). 개발과 운영이 같은 DB 계정을 써서 개발 · 로컬의 것만 가른다. dev 인데 비었거나 prod 인데 값이 있으면 서버가 뜨지 않는다 |
| `REDIS_SENTINEL_MASTER`, `REDIS_SENTINEL_NODES` | dev, prod | 없음 | 예: `mymaster`, `h1:26379,h2:26379,h3:26379` |
| `REDIS_PASSWORD`, `REDIS_SENTINEL_PASSWORD` | dev, prod | 빈 값 | Redis / Sentinel 암호 |
| `APP_INSTANCE_ID` | 전부 | 호스트 이름 | 서버 이름(`app.jobs.instance-id`) |
| `INITIAL_ADMINS` | dev, prod | 빈 값(local 은 설정에 `E1001`) | 처음 관리자의 Knox ID(쉼표로 여럿). 사내 USERS(재직 · 휴직)에서 찾아 그 값으로 넣고, 못 찾으면 넣지 않고 로그에 남긴다(2026-12-19). 서버가 뜰 때 개인 관리자 줄이 없으면 넣는다(`app.permission.initial-admins`) |
| `MAIL_MODE` | 전부 | `off` | 메일 보내기(`off`, `log`, `knox`). [docs/mail.md](docs/mail.md) |
| `API_DOCS_ENABLED` | 전부 | local 은 `true`, 그 밖은 `false` | API 문서 화면(Swagger UI, `/swagger-ui.html`)을 켠다. 꺼져 있으면 그 주소가 없다(404) |

그 밖의 설정(제한 시간, 스레드풀, 다시 시도 등)은 `src/main/resources/application.yml` 의 `app.*` 에 있다. 업무 규칙을 바꾸는 설정:

| 설정 | 기본값 | 뜻 |
| --- | --- | --- |
| `app.experienced.attachment-dir` | `./data/experienced-attachments` | 경력 첨부파일의 원본을 두는 폴더(파일 저장소 `app.experienced.attachment-store=local`). 원본은 DB 에 넣지 않는다. 서버가 두 대면 같은 폴더를 보아야 한다. 환경변수 `EXPERIENCED_ATTACHMENT_DIR` |
| `app.experienced.source` (`EXPERIENCED_SOURCE`) | `fake` | 경력 지원자 정보를 가져오는 곳. `view` 면 채용 시스템의 뷰를 읽는다(접속 정보 `EXP_VIEW_DB_URL` · `EXP_VIEW_DB_USERNAME` · `EXP_VIEW_DB_PASSWORD`, 파일 API `EXP_FILE_API_URL` · `EXP_FILE_API_KEY`). [docs/experienced-view.md](docs/experienced-view.md) |
| `app.room.start-only-on-interview-day` | `true` | 경력 면접 방을 면접일에만 시작하게 하는가(아니면 409 `INTERVIEW_NOT_TODAY`) |
| `app.new-grad.generation.selected-stale-minutes`, `app.experienced.generation.selected-stale-minutes` | `12`, `12` | 고른 질문만 다시 만들기가 만드는 중인 채 이 시간(분)을 넘기면 실패로 둔다(다시 시도하지 않는다) |
| `app.experienced.report.max-attempts`, `retry-seconds`, `stale-minutes` | `3`, `300`, `30` | 경력 면접 뒤 AI 리포트의 다시 시도 횟수 · 간격, 멈춘 것으로 보는 시간(`ExpReportWork`) |
| `app.mail.mode` | `off` | 경력 AI 리포트 메일을 보내는가. [docs/mail.md](docs/mail.md) |

실시간 기능(녹음, 전사, 꼬리질문 추천, 면접 뒤 리포트)을 쓰는지는 경력 면접 일정에 맞춰진 에이전트의 설정으로 정한다(`ExpRoomAccess`). 신입은 면접 방이 없다.

## 폴더 구조

업무로 나누고 그 아래를 계층(`controller` · `service` · `repository` · `mapper` · `entity` · `dto`)으로 나눈다. 규칙과 업무 폴더의 목록은 [AGENTS.md](AGENTS.md) 3장에 있고, `PackageStructureTest` 가 검사한다.

```
src/main/java/com/interview/
  common/         오류 응답, 페이지 응답, 시각 변환, JSON 컬럼 변환기, 글자 ID, AI 호출 스레드풀(JobConfig), health
  auth/           JWT, 보안 설정, TokenStore(메모리/Redis), AuthProvider(dev-login/AD SSO 자리)
  user/           사내 사람 정보(PersonDirectory), 권한 표, 면접위원 권한(GrantSource), 관리자 · 부서 권한 주기
  persona/        면접 페르소나(목록, 관리자 관리, 기본 다섯 가지 넣기)
  agentconfig/    에이전트 관리(질문 유형, 질문 생성 · 꼬리 질문 · 리포트 설정)
  briefing/       신입 질문 · 사전 리포트의 저녁 자동 생성
  newgrad/        관리자 > 신입(시즌, 지원자 · 일정 파일, 사전 리포트 · 질문), 면접위원의 신입 조 면접
    applicant/ season/ schedule/ generation/ my/ common/
  experienced/    관리자 > 경력(가져오기, 첨부파일, 일정, 사전 리포트 · 질문), 면접 방 · Agent 콜백, 면접 뒤 리포트 · 메일
    applicant/ attachment/ sync/ schedule/ generation/ room/ report/ my/ common/
  mail/           메일을 보내는 곳(MailSender)
  agent/          Agent 클라이언트(HTTP / Fake)
  internal/       서버 사이 키 필터, Agent 가 읽는 조회
  systemstatus/   시스템 상태(서비스 연결, AI 리포트 대기, 일별 면접 방 수), AI 모델 보기. 읽기 전용
  scheduler/      주기 작업의 목록(언제 도는지와 잠금. 하는 일은 기능 쪽에 있다)
  apidocs/        API 문서 화면(Swagger UI) 설정
  seed/           local 시드 데이터(질문 유형 견본)
src/main/resources/
  application*.yml      프로파일별 설정
  newgrad-columns.yml   신입 파일의 열 이름(블라인드 열 포함)
  blind_rules.yml       AI 로 가는 자료에서 가릴 말(BlindFilter)
  people/               local 견본 사람 · 부서(사내에서는 USERS · DEPARTMENT 를 읽는다)
  mapper/               여러 표를 묶는 조회의 MyBatis XML(표 이름 앞에 ${tablePrefix})
  recruit-view/         채용 시스템의 뷰를 읽는 조회 XML(경력. docs/experienced-view.md)
src/test/java/com/interview/
  BlindFieldTest            블라인드 항목 누출 검사
  agent/HttpAgentClientTest, tools/OracleSchemaTest, tools/PersonalColumnTest(개인정보 칸의 _ENC · _HASH)
  support/ApiTestSupport     테스트 공용 도우미(로그인, 호출, 대기)
  tools/OracleSchemaGenerator  Oracle DDL 생성기
db/oracle/schema.sql    Oracle DDL (자동 생성)
db/newgrad-jd/           신입 JD 데이터(공채 JD 자료에서 뽑은 md → INSERT 문. make_sql.py)
db/prompt/               프롬프트 데이터(Agent 의 기본 프롬프트 16건 json → INSERT 문. make_sql.py)
docs/                   설계·설정 문서, API 명세 복사본
.opencode/skills/       OpenCode 작업 절차
```

## 문서

- [docs/architecture.md](docs/architecture.md) — 패키지, 흐름, 교체 지점
- [docs/setup.md](docs/setup.md) — 설치와 실행, 사내 내부망
- [docs/database.md](docs/database.md) — 테이블, Oracle 전환, Redis Sentinel
- [docs/auth.md](docs/auth.md) — JWT, dev-login, AD SSO 를 붙일 자리
- [docs/mail.md](docs/mail.md) — 메일 발송, 사내 메일을 붙이는 법
- [docs/open-questions.md](docs/open-questions.md) — 가정으로 구현한 것과 바꿀 위치
