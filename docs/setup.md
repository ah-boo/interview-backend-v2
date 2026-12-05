# 설치와 실행

## 1. 필요한 것

| 무엇 | 버전 | 비고 |
| --- | --- | --- |
| JDK | 8 | `java -version` 이 1.8 이어야 한다. `JAVA_HOME` 설정 |
| Gradle | 7.5.1 | 설치하지 않는다. `./gradlew`(wrapper)가 받는다 |
| Oracle, Redis | - | local 에서는 필요 없다 |
| Agent | - | 없어도 뜬다(`health` 의 `agent` 가 `DOWN`, AI 작업은 `AGENT_UNAVAILABLE` 로 실패) |

## 2. local 실행

```bash
./gradlew bootRun                    # Windows: gradlew.bat bootRun
```

- 포트 8080, 프로파일 `local`.
- API 문서 화면(Swagger UI): `http://localhost:8080/swagger-ui.html`. 코드에서 뽑은 API 목록이고 그 자리에서 불러 볼 수 있다. 위쪽에서 묶음을 고른다: 화면이 부르는 API(`/api/v1`), Agent 가 부르는 API(`/internal/v1`). 불러 보려면 auth 묶음의 `dev-login` 으로 받은 `accessToken` 을 Authorize 에 넣는다. local 에서만 켜져 있다. dev · prod 에서 잠깐 보려면 `API_DOCS_ENABLED=true` 로 띄우고, 본 뒤에는 끈다(로그인 없이 API 목록이 보인다). API 명세의 원본은 여전히 `docs/contract/api-contract.md` 다: 응답을 JSON 그대로 돌려주는 곳은 이 화면에 칸의 이름이 나오지 않는다.
- DB: `./data/interview.mv.db` (H2 파일, Oracle 호환 모드). 스키마는 자동 생성(`ddl-auto=update`).
- 빈 DB 면 시드 데이터가 들어간다. 다시 넣으려면 서버를 끄고 `data/` 폴더를 지운다.
- 시드는 기본 설정에 맞춰져 있다. 신입 채용(실시간 기능을 쓰지 않음)에는 사전 리포트, 준비된 질문과 예상 꼬리질문, 끝난 방, 면접관 평가만 있다. 진행 중인 방, 전사, 꼬리질문 후보, AI 평가, 보고서, AI 작업 기록은 경력 채용에 있다. 운영 현황·AI 품질·면접관 편차 화면은 경력 채용을 골라야 볼거리가 있다.
- 면접 유형에서 `PT`·`PORTFOLIO` 를 없애기 전에 만든 `data/` 는 그 값이 든 면접 행 때문에 읽을 때 오류가 난다. 서버를 끄고 `data/` 를 지운 뒤 다시 띄운다.
- 시드 면접의 날짜는 서버를 띄운 날로 옮겨진다(`app.seed.shift-dates-to-today`). 그래서 며칠 뒤에 띄워도 "오늘 면접"이 보인다.
- Agent 없이 AI 작업까지 보려면: `AGENT_MODE=fake ./gradlew bootRun` (PowerShell: `$env:AGENT_MODE='fake'; .\gradlew.bat bootRun`)

로그인(dev-login)에 쓰는 시드 사번:

| 사번 | 이름 | 역할 | 담당 직무 |
| --- | --- | --- | --- |
| E1001 | 김서연 | ADMIN | SW |
| E1002 | 박준호 | INTERVIEWER | SW, AI |
| E1003 | 이하린 | INTERVIEWER | HW |
| E1004 | 최민재 | INTERVIEWER | AI, SW |
| E1005 | 정유진 | INTERVIEWER | MGMT |
| E1006 | 한지후 | INTERVIEWER | SW, HW, MGMT |

확인:

```bash
curl http://localhost:8080/api/v1/health
TOKEN=$(curl -s -X POST http://localhost:8080/api/v1/auth/dev-login \
  -H "Content-Type: application/json" -d '{"employeeNo":"E1001"}' | sed 's/.*"accessToken":"\([^"]*\)".*/\1/')
curl -H "Authorization: Bearer $TOKEN" "http://localhost:8080/api/v1/recruitments"
curl -H "Authorization: Bearer $TOKEN" "http://localhost:8080/api/v1/recruitments/1/candidates?size=5"
curl -H "Authorization: Bearer $TOKEN" -o sample.xlsx "http://localhost:8080/api/v1/uploads/template"
curl -H "Authorization: Bearer $TOKEN" -F "file=@sample.xlsx" "http://localhost:8080/api/v1/recruitments/1/uploads"
```

샘플 엑셀의 직무 코드는 신입 공채용이다(`upload.SampleExcelGenerator`). 신입은 기본 설정(`app.live.new-grad-enabled=false`)에서 실시간 기능이 꺼져 있어, 올린 면접자로는 질문 화면과 평가 입력까지만 된다(입장권은 `409 LIVE_DISABLED`, 종료해도 AI 작업을 접수하지 않는다). 전사·보고서까지 보려면 경력 채용의 시드 면접으로 들어간다.

Windows 의 Git Bash 에서 `curl -d '{"한글":...}'` 처럼 한글을 명령줄에 직접 쓰면 인코딩이 깨져 400 이 날 수 있다. 본문을 UTF-8 파일로 만들어 `--data-binary @파일` 로 보낸다.

## 3. 세 서비스를 함께 띄울 때

| 서비스 | 주소 | 맞춰야 하는 값 |
| --- | --- | --- |
| 프론트(Vite) | `http://localhost:5173` | 백엔드의 `CORS_ALLOWED_ORIGINS` |
| 백엔드 | `http://localhost:8080` | - |
| Agent | `http://localhost:8000` | `INTERNAL_API_KEY`, `ROOM_TICKET_SECRET` 이 백엔드와 같아야 한다 |

비밀키(`INTERNAL_API_KEY`, `ROOM_TICKET_SECRET`)와 주소는 기본값끼리 이미 맞춰져 있다. 하나는 바꿔야 한다: Agent 의 `BACKEND_MODE` 는 기본값이 `fake`(가짜 백엔드)라, `BACKEND_MODE=http` 로 띄워야 Agent 가 이 백엔드에서 방 정보를 읽고 전사·꼬리질문을 저장한다(agent 레포 `docs/setup.md` 3장).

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
java -jar build/libs/interview-backend-0.1.0.jar
```

- 스키마는 먼저 `db/oracle/schema.sql` 로 만든다([database.md](database.md)). 앱은 `ddl-auto=validate` 로 맞는지 확인만 하고, 다르면 뜨지 않는다.
- `dev` 와 `prod`(= `local` 이 아닌 프로파일)에서는 `INTERNAL_API_KEY`, `ROOM_TICKET_SECRET` 이 개발용 기본값이면 시작을 거부한다. `INTERNAL_API_KEY` 는 16바이트 이상이어야 한다. 환경변수를 반드시 준다.
- dev-login 은 `local` 에서만 있다. `ad` 프로파일의 SSO 는 아직 자리만 있어서, **지금은 dev/prod 에서 로그인할 방법이 없다**([auth.md](auth.md)).
- 여러 대를 띄우면 서버마다 `APP_INSTANCE_ID` 를 다르게 준다(기본은 호스트 이름).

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
| `app.evaluation.criteria-location`(`EVAL_CRITERIA_LOCATION`) | `classpath:eval-criteria.yml` | 평가 항목의 처음 값이 든 파일. 평가 항목 표가 비어 있을 때 한 번 넣는다. 들어 있는 값은 견본이니 처음 띄우기 전에 현업의 것으로 바꾼다(`file:/경로/eval-criteria.yml`) |
| `app.briefing.night.enabled` · `start` · `end` | `true` · `21:00` · `06:00` | 저녁 자동 생성: 이 시간대에 아직 만든 적이 없는 신입의 질문 · 사전 리포트를 면접일이 가까운 것부터 만든다 |
| `app.briefing.night.parallel` | `1` | 동시에 만드는 수(1 또는 2). Agent 가 쓰는 LLM 키의 수에 맞춘다 |
| `app.briefing.night.poll-millis` · `failure-pause-minutes` | `15000` · `10` | 앞의 것이 끝났는지 보는 간격, 실패한 뒤 쉬는 시간 |
| `app.new-grad.regen-plan.enabled` · `poll-millis` | `true` · `5000` | 신입의 "모두 다시 만들기"를 차례로 접수하는 일(지금 바로 · 시각을 정해) |
| `app.experienced.generate-on-sync` | `true` | 경력의 사전 리포트 · 기본 질문을 스스로 만든다(첨부파일이 모두 끝나면 사전 리포트, 일정이 맞춰진 면접 종류의 질문, 다시 추출이 끝나면 둘 다 다시). `false` 면 화면의 "다시 만들기"로만 만든다 |
| `app.experienced.generation.max-attempts` · `retry-seconds` · `stale-minutes` · `poll-millis` | `3` · `300` · `30` · `30000` | 경력 사전 리포트 · 질문 만들기의 다시 시도(시도 횟수, 다시 시도까지 기다리는 시간, 멈춘 줄로 보는 시간, 확인 주기). 신입의 `app.new-grad.generation.*` 과 같은 뜻이다 |
| `app.experienced.records.poll-millis` | `30000` | 경력 면접 중 · 뒤의 기록(면접 방 · AI 리포트 · 메일)을 경력의 표에 옮겨 적다 놓친 것을 다시 맞추는 주기. 보통은 바뀔 때 바로 옮겨 적는다 |
| `app.new-grad.generate-on-upload` | `false` | 신입은 올릴 때 만들지 않는다(저녁 자동 생성이 만든다) |

- 저녁 자동 생성과 예약의 상태는 시스템 관리 > 시스템 상태에서 본다(`GET /api/v1/admin/night-batch`).
- "모두 다시 만들기" 예약은 채용 시즌 줄(`new_grad_recruitment` 의 예약 칸 셋)에 둔다(2026-12-05. 앞의 표 `IV_NG_REGEN_PLAN` 은 없앴다).
- 신입의 사전 리포트 · 질문 만들기는 오류가 나면 다시 시도한다: `app.new-grad.generation.max-attempts`(3) · `retry-seconds`(300) · `stale-minutes`(30) · `poll-millis`(30000). 값은 임시다.
- 서버가 두 대면 저녁 자동 생성과 예약을 두 대가 각각 본다. 동시 수는 DB 를 보고 세지만 같은 순간에 보면 그 수를 넘겨 접수할 수 있다.
