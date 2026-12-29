# 설치와 실행

## 1. 필요한 것

| 무엇 | 버전 | 비고 |
| --- | --- | --- |
| JDK | 8 | `java -version` 이 1.8 이어야 한다. `JAVA_HOME` 설정 |
| Gradle | 7.5.1 | 설치하지 않는다. `./gradlew`(wrapper)가 받는다 |
| Oracle, Redis | - | local 에서는 필요 없다 |
| Agent | - | 없어도 뜬다(`health` 의 `agent` 가 `DOWN`, AI 호출은 실패로 남고 다시 시도한다) |

## 2. local 실행

```bash
./gradlew bootRun                    # Windows: gradlew.bat bootRun
```

- 포트 8080, 프로파일 `local`.
- API 문서 화면(Swagger UI): `http://localhost:8080/swagger-ui.html`. 코드에서 뽑은 API 목록이고 그 자리에서 불러 볼 수 있다. 위쪽에서 묶음을 고른다: 화면이 부르는 API(`/api/v1`), Agent 가 부르는 API(`/internal/v1`). 불러 보려면 auth 묶음의 `dev-login` 으로 받은 `accessToken` 을 Authorize 에 넣는다. local 에서만 켜져 있다. dev · prod 에서 잠깐 보려면 `API_DOCS_ENABLED=true` 로 띄우고, 본 뒤에는 끈다(로그인 없이 API 목록이 보인다). API 명세의 원본은 여전히 `docs/contract/api-contract.md` 다: 응답을 JSON 그대로 돌려주는 곳은 이 화면에 칸의 이름이 나오지 않는다.
- DB: `./data/interview.mv.db` (H2 파일, Oracle 호환 모드). 스키마는 자동 생성(`ddl-auto=update`). 표 · 시퀀스 이름 앞에 `DEV_` 가 붙는다(2026-12-07. 개발 서버와 같다). 그 전에 만든 `data/` 에는 접두사 없는 옛 표가 남고 새 표는 견본부터 다시 채워진다. 옛 표를 없애려면 `data/` 를 지운다. **2026-12-17 에 표 · 칸 이름이 모두 바뀌었다(명명 규칙 `DEV_ITV_…`).** 그 전에 만든 `data/` 로 띄우면 옛 표(`DEV_NEW_GRAD_…`) 옆에 빈 새 표가 생기고 견본이 다시 들어가 앞의 로컬 데이터가 보이지 않는다. `data/` 를 지우고(또는 옮겨 두고) 띄운다. **2026-12-19 에 직원 칸 이름이 바뀌었다(`EMP_NO` → `USR_ID`, `…_EMP_NO` → `…_ID`).** `ddl-auto=update` 는 칸을 더하기만 하고 이름을 바꾸거나 지우지 않아, 그 전에 만든 `data/` 로 띄우면 옛 칸(NOT NULL)이 남아 저장이 실패한다. 이때도 `data/` 를 옮겨 두고 새로 만든다. 칸 길이만 바뀐 것(2026-12-19 `ITV_PERM_ASGN.DEPT_CD` 30 → 120자)도 저절로 늘지 않으므로 새로 만들거나 H2 에서 `ALTER TABLE DEV_ITV_PERM_ASGN ALTER COLUMN DEPT_CD VARCHAR2(120 CHAR)` 를 돌린다. **2026-12-25 에 평가 가이드 칸(`EVAL_GUIDE`)을 400 → 1,000자로 늘렸다.** `ddl-auto=update` 는 칸의 길이를 늘리지 않아, 그 전에 만든 `data/` 로 띄우면 400자가 넘는 평가 가이드를 저장할 때 오류가 나고 그 질문 만들기는 끝내 실패한다. `data/` 를 지우고(또는 옮겨 두고) 띄운다.
- 빈 DB 면 시드 데이터가 들어간다. 다시 넣으려면 서버를 끄고 `data/` 폴더를 지운다.
- 시드는 질문 유형 견본(`LocalSeedRunner`)이다(질문 은행은 2026-12-15 에 없앴다). 사람은 H2 의 `DEV_USERS` · `DEV_DEPARTMENT` 표(사내 표를 흉내 낸 것)에서 읽고, 표가 비었으면 견본(`resources/people/sample-people.tsv` · `sample-departments.tsv`)을 넣는다(`user.service.HrSampleSeed`. 2026-12-18). 견본 파일을 고쳤으면 두 표를 비우고 다시 띄운다. 신입 · 경력의 지원자 · 일정 · 질문은 각 기능의 견본(`NewGradSeed`, `ExperiencedSeed`. `app.new-grad.seed.*`, `app.experienced.seed.*`)이 넣는다.
- Agent 없이 AI 호출(사전 리포트 · 질문 · 면접 뒤 리포트)까지 보려면: `AGENT_MODE=fake ./gradlew bootRun` (PowerShell: `$env:AGENT_MODE='fake'; .\gradlew.bat bootRun`)

로그인(dev-login)에 쓰는 견본 Knox ID(사내 사람 정보 견본의 `KNOX_ID` 에 있고 권한 줄이 있어야 들어온다. 2026-12-18 부터 사람 ID 는 녹스아이디):

| Knox ID | 이름 | 권한 |
| --- | --- | --- |
| E1001 | 김서연 | 관리자(처음 관리자 설정 `app.permission.initial-admins`) |
| E1002 ~ E1006 | 박준호 · 이하린 · 최민재 · 정유진 · 한지후 | 면접위원(견본 일정으로 받는다) |
| E1009 | 배성훈 | 없음(맡은 면접이 없는 견본. 로그인하면 403 `GRANT_NONE`. 로그인 화면의 견본 버튼) |

확인:

```bash
curl http://localhost:8080/api/v1/health
TOKEN=$(curl -s -X POST http://localhost:8080/api/v1/auth/dev-login \
  -H "Content-Type: application/json" -d '{"employeeNo":"E1001"}' | sed 's/.*"accessToken":"\([^"]*\)".*/\1/')
curl -H "Authorization: Bearer $TOKEN" "http://localhost:8080/api/v1/new-grad/applicants"
curl -H "Authorization: Bearer $TOKEN" "http://localhost:8080/api/v1/experienced/applicants"
curl -H "Authorization: Bearer $TOKEN" "http://localhost:8080/api/v1/experienced/schedule"
```

신입은 실시간 기능을 쓰지 않아 면접 방이 없다. 면접 방 · 전사 · 면접 뒤 리포트는 경력 면접 일정(면접 키 `EIV…`)으로 본다(API 명세 17장).

Windows 의 Git Bash 에서 `curl -d '{"한글":...}'` 처럼 한글을 명령줄에 직접 쓰면 인코딩이 깨져 400 이 날 수 있다. 본문을 UTF-8 파일로 만들어 `--data-binary @파일` 로 보낸다.

## 3. 세 서비스를 함께 띄울 때

| 서비스 | 주소 | 맞춰야 하는 값 |
| --- | --- | --- |
| 프론트(Vite) | `http://localhost:5173` | 백엔드의 `CORS_ALLOWED_ORIGINS` |
| 백엔드 | `http://localhost:8080` | - |
| Agent | `http://localhost:8000` | `INTERNAL_API_KEY`, `ROOM_TICKET_SECRET` 이 백엔드와 같아야 한다 |

비밀키(`INTERNAL_API_KEY`, `ROOM_TICKET_SECRET`)와 주소는 기본값끼리 이미 맞춰져 있다. 하나는 바꿔야 한다: Agent 의 `BACKEND_MODE` 는 기본값이 `fake`(가짜 백엔드)라, `BACKEND_MODE=http` 로 띄워야 Agent 가 이 백엔드에서 방 정보를 읽고 전사·꼬리질문을 저장한다(agent 레포 `docs/setup.md` 3장). 사전 리포트 · 질문도 같다: `fake` 이면 Agent 가 제 견본 지원자만 알아, 이 백엔드의 지원자로 만들면 실패한다.

## 4. 테스트와 빌드

```bash
./gradlew test       # 메모리 H2(Oracle 호환 모드) + Fake Agent + 시드. 외부 서비스가 필요 없다
./gradlew build      # 테스트 포함. 결과 jar: build/libs/interview-backend-0.1.0.jar
```

테스트 보고서: `build/reports/tests/test/index.html`

## 5. dev / prod 실행

```bash
export SPRING_PROFILES_ACTIVE=prod,ad
export JWT_SECRET=...  INTERNAL_API_KEY=...  ROOM_TICKET_SECRET=...
export DB_URL=jdbc:oracle:thin:@//db-host:1521/SERVICE  DB_USERNAME=...  DB_PASSWORD=...
export REDIS_SENTINEL_MASTER=mymaster  REDIS_SENTINEL_NODES=h1:26379,h2:26379,h3:26379
export AGENT_BASE_URL=http://agent-host:8000  AGENT_WS_BASE_URL=wss://agent-host  CORS_ALLOWED_ORIGINS=https://front-host
export EXPERIENCED_SOURCE=view  EXP_VIEW_DB_URL=...  EXP_VIEW_DB_USERNAME=...  EXP_VIEW_DB_PASSWORD=...
export EXP_FILE_API_URL=...  EXP_FILE_API_KEY=...  INITIAL_ADMINS=녹스아이디
java -jar build/libs/interview-backend-0.1.0.jar
```

- `prod` 는 `app.experienced.source` 나 `app.experienced.extractor` 가 `fake`(둘 다 기본값)면 뜨지 않는다(`dev` 는 경고만). 첨부파일 글자 추출기의 실제 구현은 이 레포에 없다: 사내에서 붙이고 `application.yml` 의 `app.experienced.extractor` 를 그 값으로 바꾼다.
- 스키마는 먼저 `db/oracle/schema.sql` → `db/oracle/design-constraints.sql` 순서로 만든다(개발 DB 는 `DEV_` 를 붙인 판. [database.md](database.md) 3장). 앱은 `ddl-auto=validate` 로 맞는지 확인만 하고, 다르면 뜨지 않는다.
- `dev` 와 `prod`(= `local` 이 아닌 프로파일)에서는 `INTERNAL_API_KEY`, `ROOM_TICKET_SECRET` 이 개발용 기본값이면 시작을 거부한다. `INTERNAL_API_KEY` 는 16바이트 이상이어야 한다. 환경변수를 반드시 준다.
- dev-login 은 `local` 에서만 있다. `ad` 프로파일의 SSO 는 아직 자리만 있어서, **지금은 dev/prod 에서 로그인할 방법이 없다**([auth.md](auth.md)).
- 여러 대를 띄우면 서버마다 `APP_INSTANCE_ID` 를 다르게 준다(기본은 호스트 이름). 주기 작업의 잠금 표에 잠근 서버로 남는 이름이기도 하다.
- **DB 에 유니크(UK)가 없다(2026-12-17 결정). 겹침은 서버가 막고, 그 막기는 서버 한 대 기준이다.** 이름 · 권한 줄 · 면접 방 · 물었음 표시 · 불러오는 중인 줄처럼 "하나만 있어야 하는 것"은 서버가 저장 전에 조회로 확인하거나 그 서버 안의 잠금으로 차례를 세운다. DB 는 겹친 줄을 받는다. 그래서:
  - **처음에는 한 대만 먼저 띄운다.** 빈 DB 에 두 대가 함께 뜨면 처음 값(권한 두 줄 · 처음 관리자, 견본 페르소나, 에이전트 설정)이 두 번 들어갈 수 있다. 한 대가 다 뜬 뒤(처음 값이 들어간 뒤)에 나머지를 띄운다.
  - 두 대 이상이면 같은 일을 같은 순간에 두 서버가 받을 때 줄이 겹칠 수 있다(같은 이름의 페르소나 · 시즌을 두 사람이 동시에 저장, 같은 사람의 면접위원 권한 줄을 두 서버가 동시에 맞춤 등). 한 대일 때는 겹치지 않는다.
  - 겹친 줄이 생겼는지는 `GROUP BY … HAVING COUNT(*) > 1` 로 찾는다(지우지 않은 줄 `DEL_YN = 'N'` 기준). 여러 대로 운영하기 전에 DB 잠금(줄 잠금 · 조건부 UPDATE)으로 바꿀 곳을 먼저 정한다([database.md](database.md) 1장 머리말).

## 6. 사내 내부망(반입 후)

- **Gradle 배포본**: `gradle/wrapper/gradle-wrapper.properties` 의 `distributionUrl` 을 사내 파일 서버 주소로 바꾸거나, 배포본 zip 을 `~/.gradle/wrapper/dists/` 에 미리 넣는다.
- **의존성**: 사내 Maven 미러를 쓴다.

  ```bash
  ./gradlew build -PmavenRepoUrl=http://사내저장소/repository/maven-public/
  ```

  매번 쓰기 싫으면 `~/.gradle/gradle.properties` 에 `mavenRepoUrl=...` 을 적는다. Gradle 플러그인(Spring Boot 플러그인)도 미러에서 받게 하려면 `settings.gradle` 맨 위에 `pluginManagement { repositories { maven { url '...' } } }` 를 더한다.
- 미러가 없으면 반입 전에 `~/.gradle/caches` 를 통째로 가져가고 `./gradlew build --offline` 으로 빌드한다.

## 7. 사내에서 정할 설정 (2026-11-29에 더한 것)

| 설정 | 기본 | 뜻 |
| --- | --- | --- |
| `app.briefing.night.enabled` · `start` · `end` | `true` · `21:00` · `06:00` | 자동 생성 시간대: 서버가 스스로 만드는 사전 리포트 · 질문(신입의 아직 만든 적이 없는 것, 경력의 작업이 가져온 것)을 이 시간대에 생성 요청 줄에서 한 명씩 만든다(2026-12-29 부터 경력도). `false` 면 신입은 스스로 만들지 않고, 경력은 가져온 뒤 바로 만든다 |
| `app.briefing.night.parallel` | `1` | 시스템 상태 화면에 보이는 값일 뿐이다(2026-12-29). 동시에 만드는 수는 아래 `app.jobs.generation-parallel` 하나가 정한다 |
| `app.jobs.generation-parallel` | `1` | 사전 리포트 · 질문을 동시에 만드는 수(서버가 여러 대여도 통틀어. 신입 · 경력을 합쳐서. 2026-12-29. 앞에는 서버마다였다). 나머지는 줄에서 기다린다. 이 줄은 길이를 막지 않고(`queue-capacity` 와 상관없다) 0 이하를 적어도 1 로 돈다(2026-12-27). Agent 가 LLM 키를 나눠 쓰면(`LLM_SERIAL_PER=key`) 키의 수까지 늘린다 |
| `app.jobs.request-poll-millis` · `request-stale-minutes` | `15000` · `30` | 생성 요청 줄(표 `ITV_GEN_REQ`. 2026-12-29)을 다시 보는 간격과, 돌리는 중인 채 이만큼 그대로인 줄을 멈춘 것으로 보고 실패로 돌리는 시간. 줄을 넣으면 바로 깨우므로 간격은 때가 된 예약 · 다시 시도와 다른 서버가 넣은 줄을 집는 데 쓰인다 |
| `app.agent.new-grad.briefing-seconds` · `app.agent.experienced.briefing-seconds` | `300` · `300` | 사전 리포트 · 질문을 만들 때 Agent 를 기다리는 시간(초). 사내 LLM 은 동시에 부르면 10분쯤 잠겨(2026-12-24) Agent 가 LLM 을 한 번에 하나만 부르게 켜는데, 백엔드도 한 번에 하나씩 보내므로 기다린 시간은 여기에 들지 않는다. **백엔드 서버가 여러 대이거나 면접 방 · 면접 뒤 리포트와 겹치면 Agent 앞에서 다시 줄을 서므로 600 쯤으로 올린다.** 모자라면 시간 초과로 실패하고 다시 시도해 줄이 더 길어진다(Agent `docs/concurrency.md` 2장) |
| `app.briefing.night.failure-pause-minutes` | `10` | 방금 끝난 조각이 실패였으면 다음 지원자 줄을 시작하기 전에 쉬는 시간(이미 시작한 지원자의 남은 조각과 다시 시도는 쉬지 않는다) |
| `app.new-grad.regen-plan.poll-millis` | `15000` | 신입 저녁 자동 생성이 만들 지원자를 살펴 생성 요청 줄에 세우는 간격(2026-12-29. 앞에는 예약 · n명 만들기 · 저녁 자동 생성을 이 간격으로 차례로 접수했다. `enabled` 는 없앴다: 예약 · n명 만들기는 누를 때 줄에 선다) |
| `app.experienced.auto-sync` · `auto-sync-cron` | `true` · `0 30 19 * * *` | 경력 지원자 정보를 매일 저녁 7시 30분(업무 시간대)에 스스로 가져온다(2026-12-17). 관리자가 "지원자 정보 가져오기"를 누른 것과 같고 누른 사람은 시스템으로 남는다. 이미 가져오는 중이면 건너뛴다. 그 시각에 서버가 꺼져 있었으면 뜬 직후에 채워서 한 번 돈다(가장 최근의 19:30 뒤로 시작한 불러오기가 없거나 실패뿐일 때. 단추로 가져온 것도 채운 것으로 친다). `false` 면 단추로만 가져온다 |
| `app.experienced.generate-on-sync` | `true` | 경력의 사전 리포트 · 기본 질문을 스스로 만든다(첨부파일이 모두 끝나면 사전 리포트, 면접 종류마다의 질문(면접 일정이 없어도. 2026-12-17), 다시 추출이 끝나거나 지원자 정보가 수정되면 둘 다 다시). `false` 면 화면의 "다시 만들기"로만 만든다 |
| `app.experienced.hr-after-job` | `true` | 경력 HR면접(`HR`)의 면접 종류별 리포트 · 질문을 그 지원자의 기술면접(`TECH`)이 끝난 뒤에, 기술면접의 AI 리포트를 Agent 가 읽어 가는 지원자 자료에 실어 만든다(2026-12-21. API 명세 11.3 · 18.5). `false` 면 지금까지와 같이 한꺼번에 만들고 앞 면접의 결과도 싣지 않는다 |
| `app.experienced.generation.max-attempts` · `retry-seconds` · `stale-minutes` · `selected-stale-minutes` · `poll-millis` | `3` · `300` · `30` · `12` · `30000` | 경력 사전 리포트 · 질문 만들기의 다시 시도(시도 횟수, 다시 시도까지 기다리는 시간, 멈춘 줄로 보는 시간, 고른 질문만 다시 만들기를 실패로 두는 시간, 확인 주기). 신입의 `app.new-grad.generation.*` 과 같은 뜻이다 |
| `app.experienced.report.max-attempts` · `retry-seconds` · `stale-minutes` · `poll-millis` | `3` · `300` · `30` · `30000` | 경력 면접 뒤 AI 리포트의 다시 시도(`experienced.report.service.ExpReportWork`). 뜻은 위와 같다 |
| `app.mail.mode` · `max-attempts` · `retry-delay-seconds` · `poll-millis` | `off` · `3` · `300` · `30000` | 경력 AI 리포트 메일([mail.md](mail.md)) |
| `app.new-grad.generate-on-upload` | `false` | 신입은 올릴 때 만들지 않는다(저녁 자동 생성이 만든다) |

- 저녁 자동 생성과 예약의 상태는 시스템 관리 > 시스템 상태에서 본다(`GET /api/v1/admin/night-batch`).
- "모두 다시 만들기" 예약은 생성 요청 표 `ITV_GEN_REQ` 의 기다리는 지원자 줄이다(2026-12-29. 지원자 × 면접 종류마다 한 줄. 앞의 표 `ITV_NEW_REGEN_SCHD` 는 없앴다). 무엇이 언제 돌았고 왜 실패했는지도 이 표에 남는다.
- 신입의 사전 리포트 · 질문 만들기는 오류가 나면 다시 시도한다: `app.new-grad.generation.max-attempts`(3) · `retry-seconds`(300) · `stale-minutes`(30) · `poll-millis`(30000). 고른 질문만 다시 만들기는 다시 시도하지 않고 `selected-stale-minutes`(12)가 지나면 실패로 둔다. 값은 임시다.
- **하루 한 번 도는 두 작업은 서버가 두 대여도 한 대만 돈다**(2026-12-22. 경력 지원자 정보 가져오기 19:30 · 신입 채용 시즌 자동 마감 00:10): 잠금 표 `SHEDLOCK`(개발은 `DEV_SHEDLOCK`)의 줄을 먼저 차지한 서버만 돌고 다른 서버는 그 차례를 건너뛴다. 켜고 끄는 설정(`auto-sync` · `auto-close`)을 꺼 두어도 잠금 줄은 생긴다(일은 하지 않는다). 표가 없으면 서버가 뜨지 않는다. 표 · 사내에서 확인할 것은 [database.md](database.md) 의 "주기 작업의 잠금 표". 신입 저녁 자동 생성의 줄 세우기(15초마다)도 잠금 `newgrad-submit` 으로 한 번에 한 대만 한다. 나머지 주기 작업은 잠그지 않는다(한 줄을 한 서버만 가져가게 이미 막혀 있거나 겹쳐도 결과가 같다. [architecture.md](architecture.md) 5장).
- 서버가 두 대여도 생성 요청 줄은 하나이고, 통틀어 `app.jobs.generation-parallel` 개만 돈다(2026-12-29): 줄을 가져갈 때 잠금 표의 `generation-claim` 줄을 잠깐 잡고, 살아 있는 서버가 돌리는 줄이 그만큼 있으면 기다린다. 돌리던 서버가 죽거나 만드는 도중에 서버를 다시 시작하면 2분쯤 뒤에 다음 줄이 이어진다(끊긴 한 건은 `request-stale-minutes` 뒤 실패로 끝나고 다시 만든다). 돌리는 서버는 주기 작업 스레드에서 15초마다 "살아 있다"를 적는데, 그 스레드가 다른 일(저녁의 경력 가져오기 등)에 2분 넘게 잡혀 있으면 다른 서버가 죽은 것으로 보고 하나를 더 시작할 수 있다(그때도 Agent 의 `LLM_SERIAL` 이 LLM 호출은 하나씩으로 지킨다). 서버끼리 시계가 2분 넘게 어긋나면 이 판단이 틀어진다. 고른 질문만 다시 만들기는 고른 서버만 돌릴 수 있어 다른 서버가 줄을 돌리는 중에도 돈다(이것만은 동시에 둘이 될 수 있다).
- 저녁 자동 생성을 끄고(`app.briefing.night.enabled: false`) 서버를 띄우면, 켜져 있던 때 세워 둔 신입의 자동 줄은 뜰 때 그만둔다(2026-12-29). 경력의 자동 줄은 그대로 돈다(꺼져 있으면 경력은 기다리지 않고 만든다).
- 신입의 "사전 리포트 · 질문 n명 만들기"(`NewGradBriefFill`)는 2026-12-29 부터 누른 것을 생성 요청 표에 적는다(앞에는 그 서버의 메모리에만 적어 서버 한 대 기준이었다): 서버가 두 대여도 어느 서버든 차례로 접수하고, 서버를 다시 시작해도 남은 지원자가 이어서 접수된다. 고른 질문만 다시 만들기는 고른 ID 가 서버 메모리에 있어 여전히 요청을 받은 서버만 돌린다.
