# 구조

## 1. 역할

- 백엔드는 **기록의 주인**이다. DB 에 쓰는 것은 백엔드뿐이고, Agent 는 DB 에 닿지 않는다.
- Agent 는 **AI 만** 한다. 면접 뒤 리포트는 입력을 주면 결과를 돌려주는 호출이다. 사전 리포트 · 질문은 지원자 pk 와 유형만 주고, 필요한 자료는 Agent 가 백엔드의 조회(`internal/AgentLookupController`. API 명세 18.3)로 읽어 간다(2026-12-24). 실시간 방(STT·꼬리질문)만 Agent 가 상태를 가진다.
- 오래 걸리는 AI 호출은 그 기능의 표에 상태(만드는 중 · 다시 시도 · 실패)를 두고 백엔드가 스레드풀에서 부른다. 프론트는 그 표의 상태를 조회한다.

## 2. 패키지

업무로 먼저 나누고 그 아래를 계층(controller · service · repository · mapper · entity · dto)으로 나눈다(2026-12-23). 예: 경력 면접 일정은 `experienced/schedule/` 아래 controller → service → mapper → dto 순으로 따라간다. 빈 폴더는 두지 않는다. 폴더 규칙과 업무 폴더의 목록은 `AGENTS.md` 3장, 지켜지는지는 `tools/PackageStructureTest` 가 본다.

| 패키지 | 주요 클래스 | API 명세 |
| --- | --- | --- |
| `common` | `ApiException`, `GlobalExceptionHandler`, `PageResponse`, `ListResponse`, `Times`, `Chunks`, `JsonNodeConverter`, `YnConverter`, `DatedIdGenerator`, `H2OracleModeDialect`, `TablePrefixConfig` · `TablePrefixNamingStrategy`(표 접두사. [database.md](database.md) 3장), `HealthController`, `JobConfig`(AI 호출 스레드풀 `aiJobExecutor` 와 사전 리포트 · 질문 전용 줄 `aiGenerationExecutor`, `app.jobs.*`. 이 밖에 경력 첨부파일 추출 전용 스레드풀 `app.experienced.extract-threads` 와 채용 시스템 뷰 전용 연결 풀 `app.experienced.view.max-pool-size` 가 따로 있다) | 1, 2.9 |
| `auth` | `SecurityConfig`, `JwtTokenService`, `AuthService`, `TokenStore`, `AuthProvider`, `SecretsGuard` | 2.1 |
| `user` | `PersonDirectory`, `PermissionService`, `GrantService`, `GrantSource`, `AdminUserController`, `AdminDepartmentController` | 2.4, 8 |
| `persona` | `Persona`, `PersonaService`(사용 중 다섯 개 한도, `updatedAt` 으로 동시 수정 막기. 2026-12-15), `PersonaController`, `PersonaInitializer`, `PersonaDefaults`, `BadgeColor` | 2.12 |
| `agentconfig` | `Agent`, `AgentConfigService`, `AgentConfigController`, `Track`, `InterviewType`, `ApplicantType` | 7 |
| `briefing` | `BriefingNightBatch`, `BriefingNightController`, `NightBatchSource` | 14 |
| `newgrad` | `NewGradApplicantController`, `NewGradQuestionController`, `NewGradScheduleController`, `NewGradSeasonController`, `NewGradMyController`, `NewGradGeneration`, `NewGradAgentLookup`(Agent 가 읽어 가는 조회. 18.3), `NewGradNightBatch`, `NewGradGrantSource` | 10, 12 |
| `experienced` | 관리자: `ExperiencedApplicantController`, `ExperiencedSyncController`, `ExperiencedScheduleController`, `ExpImporter`, `ExpAttachments`, `ExpInterviewSchedules`, `ExpGeneration` · `ExpGenerationRunner`(고른 질문만 다시 만들기를 다른 스레드에서), `ExpAgentLookup` · `ExpPreviousInterviews`(Agent 가 읽어 가는 조회 · 앞선 기술면접 결과. 18.5). 채용 시스템의 뷰(2026-12-09. [experienced-view.md](experienced-view.md)): `ExperiencedSyncService`, `ViewExperiencedSource`, `ExperiencedViewDb`, `ExperiencedFileApiClient`. 면접위원: `ExperiencedMyController`. 면접 방: `ExpRoomController`, `ExpRoomService`, `ExpRoomAccess`, `ExpRoomQuestions`. Agent 콜백: `ExpInternalRoomController`, `ExpRoomCallbacks`. 면접 뒤: `ExpReportWork`, `ExpMailWork`. 그 밖: `ExperiencedGrantSource`, `ExperiencedStatusService`, `ExpExtractRecovery`(멈춘 첨부파일 받기 · 추출 되돌리기), `ExperiencedSourceGuard`(prod 에서 견본 연동 막기) | 5, 11, 12, 17 |
| `mail` | `MailSender`, `LogMailSender`, `KnoxMailSender`, `MailMessage`, `MailProperties` | - |
| `internal` | `InternalKeyFilter`, `AgentLookupController`(Agent 가 읽는 조회. 18.3) | 5 · 18 |
| `agent` | `AgentClient`, `HttpAgentClient`, `FakeAgentClient`, `dto.AgentDtos`(면접 방 · 면접 뒤 리포트), `dto.NewGradAgentDtos`(사전 리포트 · 질문. 18장), `dto.AgentLookupDtos`(Agent 가 받아 가는 조회. 18.3) | 4 · 18 |
| `systemstatus` | `SystemStatusController`, `SystemStatusService`, `ServiceStatus`, `AiModelController` | 2.13, 13 |
| `scheduler` | `Schedules`(주기 작업의 목록: 언제 도는지와 잠금) | - |
| `apidocs` | `ApiDocsConfig` | - |
| `seed` | `LocalSeedRunner` | - |

엔티티끼리는 JPA 연관(`@ManyToOne`)을 걸지 않고 id 로만 가리킨다.

## 3. 교체 지점

| 무엇을 | 인터페이스 | 지금의 구현 | 바꾸는 법 |
| --- | --- | --- | --- |
| Agent 호출 | `agent.AgentClient` | `HttpAgentClient`(기본), `FakeAgentClient` | `app.agent.mode=http\|fake` (`AGENT_MODE`) |
| refresh 토큰 저장 | `auth.service.TokenStore` | `InMemoryTokenStore`, `RedisTokenStore` | `app.token-store.type=memory\|redis` |
| 로그인 방법 | `auth.service.AuthProvider` | `DevLoginAuthProvider`(local), `AdSsoAuthProvider`(ad, 미구현) | 프로파일. [auth.md](auth.md) |
| 신입 지원자 · 일정 파일 | `newgrad.applicant.service.NewGradFileReader` | `ExcelNewGradFileReader` | 열 이름은 `newgrad-columns.yml` |
| 경력 지원자 가져오기 | `experienced.sync.service.ExperiencedSource` | `FakeExperiencedSource`, `ViewExperiencedSource`(채용 시스템의 뷰. `docs/experienced-view.md`) | `app.experienced.source=fake\|view` |
| 면접위원 권한의 근거 | `user.service.GrantSource` | `newgrad.common.service.NewGradGrantSource`, `experienced.common.service.ExperiencedGrantSource` | `app.new-grad.grant-source`, `app.experienced.grant-source` |
| 메일 보내기 | `mail.MailSender` | `LogMailSender`, `KnoxMailSender`(자리) | `app.mail.mode=off\|log\|knox`. [mail.md](mail.md) |
| 트랙별 Agent 제한 시간 | `app.agent.new-grad.*`, `app.agent.experienced.*` | 사전 리포트 · 질문 300초(신입은 2026-12-25 에 120초에서 올림), 경력 보고서 3600초. 줄에서 기다린 시간은 들지 않는다(`docs/setup.md` 7장) | 설정값 |

## 4. 흐름

### 면접 전

- 신입: 관리자가 시즌마다 지원자 정보 파일과 면접 일정 파일을 올린다(`/new-grad/...`, `NewGradApplicantService`, `NewGradScheduleService`). 블라인드 열은 값을 읽지 않는다(`newgrad-columns.yml` 의 `blind`).
- 경력: 관리자가 채용 시스템에서 지원자 정보 · 첨부파일 · 면접 일정을 불러온다(`POST /experienced/applicant-sync`, `ExpImporter`). 일정 한 줄이 면접 하나이고 면접 키 `EIV…` 로 가리킨다(`ExpSchedule`).
- 사전 리포트와 질문은 아래 5장.

### 면접 중 (경력. 신입은 실시간 기능을 쓰지 않아 면접 방이 없다)

```
POST /interviews/{EIV}/room       방 생성(이미 있으면 그 방), CREATED. ExpRoomService
                                  면접일에 끝나지 않은 방이면 부른 면접위원의 참석(ATND_YN = Y)을 남긴다
POST /rooms/{ERM}/ticket          입장권 JWT(5분) + agentWsUrl. audio=true 를 받은 면접위원이 메인 면접위원
                                  실시간 기능을 쓰지 않는 면접이면 409 LIVE_DISABLED
POST /rooms/{ERM}/start           CREATED → LIVE(면접일에만, app.room.start-only-on-interview-day)
(Agent) GET  /internal/v1/rooms/{ERM}/context         방을 열 때 한 번. 질문은 메인 면접위원의 목록
                                                     숨겨 둔 예상 꼬리 질문(followUps) · 확인할 점 · 저장된 전사의 끝(2026-12-24)
(Agent) POST /internal/v1/rooms/{ERM}/utterances      확정 전사. (방, 순번) 같으면 덮어씀
(Agent) POST /internal/v1/rooms/{ERM}/follow-ups      꼬리질문 추천
POST /follow-ups/{EFR}/use        나의 채택. PATCH /questions/{id} 나의 물었음.
```

- 권한은 `ExpRoomAccess`: 그 면접(일정)의 면접위원만. 질문 목록 · 물었음 · 채택은 면접위원마다 따로다(`ExpRoomQuestions`). Agent 의 `matchedQuestionId` 와 `QUESTION_ASKED` 는 메인 면접위원의 물었음으로 남는다(`ExpRoomCallbacks`).

### 면접 후

```
POST /rooms/{ERM}/end             LIVE → ENDED. ITV_EXP_INTV_RPT 에 PENDING(실시간 기능을 쓰지 않으면 SKIPPED)
  ExpReportWork                   커밋 뒤 aiJobExecutor 에서, 또는 scheduler/Schedules 의 주기(app.experienced.report.poll-millis)로
                                  조건을 단 JPQL 고치기로 줄을 가져간다(PENDING · 때가 된 RETRY → RUNNING)
    AgentClient.finalizeRoom()      다시 받아 적은 전사가 아직 없으면 시도할 때마다. 실패해도 지금까지의 전사로 진행
    AgentClient.createReport()      detail DETAILED, basis LIVE. 사전 리포트의 확인할 점(ITV_EXP_TYPE_RPT.CHK_PNT)도 싣는다. 실패하면 RETRY(app.experienced.report.max-attempts · retry-seconds), 다 실패하면 FAILED
(Agent) PUT /internal/v1/rooms/{ERM}/refined-transcript
  ExpRoomCallbacks.replaceRefined() 전사 전체 교체, source=POST. 리포트 줄을 다시 PENDING → basis REFINED 로 다시 만든다
  REFINED 리포트가 저장되면        ExpMailWork 가 면접위원마다 ITV_EXP_MAIL_SEND 줄을 넣고 보낸다(app.mail 이 켜져 있을 때)
```

- RUNNING 인 채 `app.experienced.report.stale-minutes` 가 지난 줄은 멈춘 것으로 보고 다시 시도하거나 실패로 둔다. 이 서버가 지금 만들고 있는 시도는 빼고 본다(2026-12-22): 경력 리포트는 Agent 를 `app.agent.experienced.report-seconds`(3600초)까지 기다려서, 빼지 않으면 30분 넘게 걸리는 리포트가 살아 있는데도 다시 시도되고 먼저 것의 결과가 버려진다. 다른 서버가 만들고 있는 것은 알 수 없어 시간으로만 본다.

## 5. AI 호출과 상태

- 오래 걸리는 Agent 호출은 그 기능의 표에 상태를 두고 `common.JobConfig` 의 스레드풀(`app.jobs.*`)에서 트랜잭션 밖으로 부른다. 저장만 트랜잭션으로 묶는다. **사전 리포트 · 질문은 전용 줄 `aiGenerationExecutor` 에서 한 번에 하나씩 만든다**(`app.jobs.generation-parallel`, 기본 1. 2026-12-25): 여러 명을 함께 보내면 LLM 앞에서 줄을 서다 모두 제한 시간에 걸렸다. 온 순서대로 하고, 기다리는 줄의 시각은 맡은 서버가 새로 적어 다른 서버가 멈춘 줄로 보지 않는다. 면접 뒤 리포트는 `aiJobExecutor` 라 이 줄 뒤에 서지 않는다. 쓰는 곳: 신입 사전 리포트 · 질문(`newgrad/generation/service/NewGradGeneration`), 경력 사전 리포트 · 질문(`experienced/generation/service/ExpGeneration`), 경력 면접 뒤 AI 리포트(`experienced/report/service/ExpReportWork`).
- **사전 리포트만 다시 만들기**(2026-12-09): 관리자의 지원자 팝업에서 `POST …/applicants/{id}/pre-interview-report/regenerate`(신입 · 경력). 면접일이 지나면(다음 날부터. 2026-12-16 바뀜) 409 `BRIEF_LOCKED`, 만드는 중이면 409 `BRIEF_RUNNING`. 팝업 응답의 `briefInfo.locked` · `lockedDate` 와 `interviews[].briefChanged`(질문이 앞의 사전 리포트로 만든 것인가)가 함께 생겼다.
- **경력 지원자 정보를 정해진 때에 가져오기**(2026-12-17 사용자 결정): `ExpAutoSync` 가 매일 저녁 7시 30분(업무 시간대. `app.experienced.auto-sync-cron`)에 `ExperiencedSyncService.sync` 를 부른다. 관리자가 "지원자 정보 가져오기"를 누른 것과 같다: **지원자 정보 받기**(채용 시스템의 기준일 = 수정일이 있으면 수정일, 없으면 등록일이 읽는 범위(처음 1년, 그 뒤 7일) 안인 지원자를 읽어 내용을 비교한다. 없는 지원자는 새로 받고, 내용이 하나라도 다른 지원자는 첨부파일 · 사전 리포트 · 질문을 지우고 새로 만든다 → 첨부파일 받기 · 추출 → 사전 리포트 · 면접 종류마다의 질문)와 **면접 일정 받기**(면접일이 받는 날이거나 그 뒤인 일정을 읽어 견주고, 면접위원은 받은 일정을 하나씩 돌며 그 면접 키로 읽어 녹스아이디로 비교한다. 다시 등록된 면접은 `ExpInterviewSchedules.refresh` 0단계가 정한다(2026-12-18): 진행하지 않고 면접 시각이 지난 일정은 뒤에 잡힌 일정으로 바꾸고, 진행한 면접이 있으면 새 일정은 저장하지 않는다)가 차례로 돈다. 한 번에 하나만 돈다(불러오는 중이면 409 `IMPORT_RUNNING`). "불러오는 중"으로 30분 넘게 남은 기록은 서버가 멈춘 것으로 보고 실패로 돌린 뒤 새로 시작하는데, **이 서버가 지금 돌리고 있는 것은 시간이 지나도 멈춘 것으로 보지 않는다**(2026-12-22. `ExpImports`). 다른 서버가 돌리는 것은 살아 있는지 알 수 없어 시간으로만 본다: 서버가 두 대고 한 번이 30분을 넘기면 다른 서버에서 누른 단추가 두 번째를 시작할 수 있다(실제로 걸리는 시간은 사내 뷰를 이은 뒤에 잰다). 비교에서 암호문 · 해시 칸(`_ENC` · `_HASH`)은 뺀다. 지우는 중에 뒤늦게 온 AI · 첨부파일 결과는 줄을 잠그고 읽어 지워졌으면 버린다(`findLocked`). 받은 값이 우리 칸보다 길면 자르지 않고 그 받기가 실패한다(`EXP_VALUE_TOO_LONG`). 둘은 기록이 따로 남고 따로 성공 · 실패한다(`ExperiencedSyncService`). 누른 사람은 시스템. 이미 가져오는 중이면 건너뛴다. 그 시각에 서버가 꺼져 있었으면 뜬 직후에 채워서 한 번 돈다(가장 최근의 정해진 때 뒤로 시작한 불러오기가 없거나 실패뿐일 때). 지원자 정보가 면접 일정보다 먼저 내려올 수 있어, 질문은 면접 일정이 없어도 만든다(2026-12-17 바뀜. 앞에는 일정이 맞춰진 면접 종류에만 만들었다). 서버가 여러 대여도 한 대만 가져온다(2026-12-22. 잠금 `exp-auto-sync`. 아래 "주기 작업의 잠금").
- **주기 작업의 목록**(2026-12-22): 서버가 스스로 도는 일 11개가 언제 도는지는 `scheduler/Schedules` 한 파일에 있다(사내 기본 레포가 스케줄러를 한 폴더에 모아 둔 것과 같은 자리. `@Scheduled` 는 이 패키지에만 둔다: `SchedulesTest`). 하는 일 · 켜고 끄는 설정 · 오류 처리는 기능 쪽 메서드에 있고, `Schedules` 는 때가 되면 그 메서드를 부르기만 한다. 스케줄러 스레드 설정이 없어 Spring Boot 기본값(1개)으로 차례로 돈다: 신입 접수 셋(저녁 자동 생성 · 예약 · 사전 리포트가 없는 지원자)은 "만드는 중인 수를 세고 접수"하므로 차례로 돌아야 동시 수를 넘기지 않는다(그래서 셋을 한 메서드 `Schedules.newGradSubmit` 에서 차례로 부른다). 대신 오래 걸리는 작업(경력 가져오기 · 메일 보내기)이 도는 동안 다른 주기 작업은 기다린다.
- **주기 작업의 잠금**(2026-12-22. ShedLock. `common.JobConfig`, 표는 [database.md](database.md) 의 "주기 작업의 잠금 표"): 서버가 여러 대여도 한 대만 돌아야 하는 주기 작업은 `scheduler/Schedules` 의 그 메서드에 `@SchedulerLock` 을 붙인다. 시작하기 전에 잠금 표에서 그 이름의 줄을 차지하고, 못 차지한 서버는 기다리지 않고 그 차례를 건너뛴다. 붙이지 않은 주기 작업은 잠그지 않는다. 지금 잠그는 것은 하루 한 번 도는 둘과 신입 접수 셋이다.

  | 작업 | 잠금 이름 | 도는 중에 서버가 죽으면 | 돈 뒤 잡고 있는 시간 |
  | --- | --- | --- | --- |
  | 경력 지원자 정보 가져오기(`experienced.sync.service.ExpAutoSync`. 매일 19:30) | `exp-auto-sync` | 30분 뒤에 풀린다(가져오는 중인 기록을 멈춘 것으로 보는 30분과 같다. 더 길면 도는 중에 죽은 서버를 다시 켰을 때 놓친 가져오기를 채우지 못한다) | 5분 |
  | 신입 채용 시즌 자동 마감 · 삭제(`newgrad.season.service.NewGradSeasonCloser`. 매일 00:10) | `newgrad-season-close` | 30분 뒤에 풀린다 | 5분 |
  | 신입 접수 셋: 예약한 "모두 다시 만들기" → 사전 리포트가 없는 지원자 → 저녁 자동 생성(15초마다. 한 메서드 `newGradSubmit` 에서 이 순서로 부른다) | `newgrad-submit` | 5분 뒤에 풀린다 | 없음(끝나면 바로 푼다) |

  "돈 뒤 5분"은 서버끼리 시계가 조금 달라 잇달아 두 번 도는 것을 막는다. 두 작업의 "서버가 뜬 직후 한 번"(`runOnStart`)도 같은 잠금을 쓰되 끝나면 바로 푼다(잡고 있으면 정해진 때 바로 앞에 서버를 켰을 때 그 차례가 건너뛰어진다). 그래서 두 대를 함께 켜도 시즌 마감은 동시에는 돌지 않는다(겹치면 한 대만 돌고, 겹치지 않으면 차례로 한 번씩 돈다. 결과는 같다). 화면의 "지원자 정보 가져오기" 단추는 잠금과 상관없이 돈다(이미 가져오는 중이면 409 `IMPORT_RUNNING`). 신입 접수 셋은 "만드는 중인 수를 세고, 모자라면 새 질문 묶음을 접수"한다. 세는 것과 접수가 따로이고 새 줄을 만드는 일이라(유니크가 없어 DB 가 겹침을 막지 못한다), 잠금이 없으면 두 대가 같은 순간에 세어 동시 수를 넘기고 같은 지원자의 질문을 두 번 만든다. 셋은 "동시에 만드는 수" 한 자리를 같이 쓰므로 한 메서드에서 차례로 부른다: **사람이 누른 것이 먼저다**(2026-12-22 사용자 결정. 예약 → 사전 리포트가 없는 지원자 → 저녁 자동 생성). 따로 돌리면 먼저 도는 쪽이 자리를 매번 가져가는데(밤에 저녁 자동 생성이 앞이면 예약이 그것이 끝날 때까지 밀린다), 어느 쪽이 앞인지가 서버를 켤 때마다 달라졌다. 보는 간격은 `app.new-grad.regen-plan.poll-millis` 하나다. 잠금은 주기 작업만 막는다: 화면에서 누른 만들기와 "사전 리포트 · 질문 n명 만들기" 단추를 누른 그 요청의 첫 접수는 잠금 밖이다. 나머지 주기 작업은 잠그지 않는다(2026-12-22 점검): 다시 시도 · AI 리포트 · 메일은 이미 있는 줄을 조건부 UPDATE 로 한 서버만 가져가고, 멈춘 추출 정리 · 끝난 권한 지우기는 겹쳐도 결과가 같다(권한 지우기는 겹치면 한쪽이 오류 로그를 남기고 다음 차례에 다시 돈다). 두 대일 때 남는 한계는 [setup.md](setup.md) 7장.
- **사전 리포트가 없는 지원자 모두 만들기**(2026-12-16. 신입): 지원자 탭의 단추. `POST /new-grad/pre-interview-reports/regenerate-missing`. 사전 리포트가 미생성 · 실패인 지원자의 사전 리포트를 만들고 이어서 잠기지 않은 모든 면접 종류의 질문을 다시 만든다. `NewGradBriefFill` 이 한 명씩 차례로 접수한다(동시 수는 `app.briefing.night.parallel`. 접수할 것은 메모리에만 있어 서버가 멈추면 남은 지원자는 접수되지 않는다. DB 칸을 더하지 않았다). 첫 지원자는 누를 때 바로, 나머지는 `app.new-grad.regen-plan.poll-millis`(15초)마다 앞의 것이 끝났는지 보고 접수한다. 2026-12-16 점검에서 고친 것: 다음 지원자 접수는 한 번에 하나만 돈다(누른 요청과 주기 작업, 두 번 누른 것이 겹쳐도 같은 지원자를 두 번 접수하지 않는다). 고른 지원자가 그 사이 다른 경로로 접수됐으면 그 지원자만 건너뛴다. 접수가 잇달아 5번 오류 나면 그 요청을 끝낸다(단추를 다시 누른다). 서버 한 대 기준이다(두 대일 때의 한계는 [setup.md](setup.md) 의 설정 표 아래).
- **면접 종류를 골라 한꺼번에 만들기(2026-12-18. 직무 · 인성 따로)**: `POST /new-grad/questions/regenerate-check` · `POST /experienced/questions/regenerate-check` · `POST /new-grad/pre-interview-reports/regenerate-missing` 가 `interviewType`(선택)을 받는다. 주면 그 면접 종류의 묶음만 고른다(`NewGradApplicantService.regenTarget` · `ExperiencedApplicantService.regenTarget`, 목록의 `interviewKinds[].regenTargets` 와 같은 규칙). "모두 다시 만들기"는 이때 그 면접 종류의 리포트(`ITV_*_TYPE_RPT`)를 먼저 다시 만들고(`NewGradGeneration` · `ExpGeneration` 의 `startDefault(…, renewKind)`), 질문 묶음은 만드는 중인 리포트를 기다렸다가 새 리포트로 만든다. 공통 부분은 쓸 수 있으면 그대로 쓴다. 신입의 예약은 시즌 × 면접 종류마다 하나다(표 `ITV_NEW_REGEN_SCHD`. 직무 예약과 인성 예약은 서로 건드리지 않는다. `interviewType` 을 주지 않으면 다시 만들 것이 있는 면접 종류마다 예약을 하나씩 만들고, 그때도 종류마다 리포트부터 다시 만든다). "사전 리포트가 없는 지원자 모두 만들기"는 시즌 × 면접 종류마다 따로 적어 둔다(`NewGradBriefFill`. 서버 메모리): 대상은 공통 부분이나 그 면접 종류의 리포트가 미생성 · 실패인 지원자고, 그 면접 종류의 리포트 · 질문만 만든다. 경력의 "모두 다시 만들기"와 "사전 리포트가 없는 지원자 모두 만들기"는 `interviewType` 을 주지 않으면 앞과 같다.
- **면접 종류의 순서(2026-12-18)**: 면접 종류를 늘어놓는 차례는 `agentconfig/dto/InterviewType.rank` 한 곳이 정한다: 직무(신입 `JOB` · 경력 `TECH`) → 인성(신입 `PERSONALITY` · 경력 `HR`) → 그 밖(에이전트 ID 순 = 더한 순서). 경력의 면접 종류 코드는 신입과 따로다(2026-12-24 사용자 결정): `TECH` 기술면접 · `HR` HR면접. DB · 화면 · 채용 시스템의 값은 이 코드이고, Agent 로 보낼 때만 `InterviewType.of` 로 `JOB` · `PERSONALITY` 로 바꾼다(API 명세 1장). 에이전트의 유형 안 순서(`Agents.siblings` · `Agents.sorted` → `AgentDto.order`)와 신입 일정의 면접 종류(`NewGradKinds.INTERVIEW_KINDS` · `kindOrder`)가 이것을 따르고, 지원자 목록 · 지원자 한 명의 면접 종류, 신입 면접 일정의 조 순서 · 일정 파일 칸, 엑셀에 넣을 줄(질문 · 일정)은 그 둘을 따른다. 처음 넣는 에이전트의 ID 는 앞과 같이 인성이 앞이다(순서는 ID 가 아니라 코드로 정한다).
- **잠금과 실패 규칙**(2026-12-16 사용자 결정): 질문 · 사전 리포트 다시 만들기는 면접일 **다음 날**부터 잠긴다(당일에는 만들 수 있다. 경력은 면접을 시작하면 당일이어도 잠긴다). 신입은 사전 리포트를 만들지 못하면 질문도 만들지 않는다(그 묶음은 다시 시도 없이 실패. 앞에는 리포트 없이 질문을 만들었다). **정하지 않은 것**(2026-12-16 점검에서 찾음. 사용자가 더 고민하기로 함): ① 신입은 면접 당일에 지원자 정보가 바뀐 파일을 다시 올리면 그날 밤 자동 생성이, 21시로 예약한 다시 만들기는 정상이 아닌 묶음을, 면접을 본 뒤에 새로 만든다. ② 경력은 면접 당일 방을 시작하기 직전에 건 다시 만들기가 방을 시작한 뒤에 끝나면 면접 도중에 질문이 바뀐다(끝낼 때 방을 시작했는지 다시 보지 않는다). ③ 사전 리포트가 없는 지원자가 모두 잠긴 사람뿐이면 "n명 만들기" 단추는 보이는데 누르면 409 `BRIEF_NOTHING` 이다.
- **고른 질문 · 고른 예상 꼬리 질문만 다시 만들기**(2026-12-09 · 12-10): 요청은 묶음 줄(범위 `SELECTED`)만 넣고 바로 돌아오고, 만들기는 다른 스레드에서 돈다(`NewGradGenerationRunner` · `ExpGenerationRunner` 의 `runSelected`). 만드는 동안 그 면접 종류는 `partialRunning` 이고 다시 만들기 요청은 409 `QUESTION_RUNNING` 이다. 통째 다시 만들기 · 예약 · 저녁 자동 생성은 그 면접 종류를 건너뛴다. 다시 시도하지 않는다(고른 ID 가 메모리에만 있다): 만드는 중인 채 `selected-stale-minutes`(12분)가 지나면 실패로 두고, 앞의 묶음이 그대로 보인다. 고른 것마다 새 Agent 를 하나씩 부른다(2026-12-24. 질문은 `regenerate_question`, `질문 id#f순번` 으로 고른 예상 꼬리 질문은 `regenerate_follow_up`. 신입은 `/new_grad/`, 경력은 `/experienced/` 아래). 만들지 못한 것은 앞의 글을 두고, 하나도 만들지 못했을 때만 실패다. 고른 질문만 다시 만든 묶음의 `briefChanged` 는 바탕 묶음을 따른다.
- **신입 사전 리포트는 새 Agent 가 만든다(2026-12-24. API 명세 18장)**: `NewGradGeneration` 이 지원자마다 Agent 의 `POST /new_grad/pre_report` 를 한 번 부른다(지원자 pk 와 유형만 보낸다). Agent 는 만드는 동안 `AgentLookupController` 의 조회로 지원자 자료를 읽어 가므로 호출은 트랜잭션 밖에서 한다. 받은 면접 종류별 리포트는 `ITV_NEW_TYPE_RPT` 줄에 나눠 넣는다(핵심 이력 `CARR_SUMM`, 검증해야 할 내용 `CHK_PNT`). 공통 줄 `ITV_NEW_PRE_RPT` 는 그 호출의 상태(다시 시도 · 실패)와 학력 · 경력 요약을 든다(2026-12-27. API 명세 18.7): `pre_report` 가 된 뒤에 `POST /new_grad/career_summary` 를 한 번 불러 받은 한 줄 요약과 줄을 `CONT` 에 넣는다. 못 만들면 다시 시도하지 않고 요약 없이 끝낸다(`callCareerSummary`. 이 줄의 다시 시도는 `pre_report` 의 것이라 요약이 그 횟수를 쓰지 않게 한다). 면접 종류 하나만 다시 만들 때는 그 줄이 직접 부르고 제 면접 종류 것만 쓴다. 경력은 아래의 순서다.
- **경력도 같은 조회를 받는다(2026-12-24. API 명세 18.5)**: `AgentLookupController` 가 `applicantType=EXPERIENCED` 를 받아 `experienced/generation/service/ExpAgentLookup`(지원자 자료 · JD)과 `QuestionPrepService`(질문 유형 · 생성 설정)로 넘긴다. 지원자 pk 는 지원자 번호 그대로이고, Agent 쪽 값은 우리 코드로 바꿔 찾는다(유형 `ExpTypes.fromAgent`, 면접 종류 `JOB` → `TECH` · `PERSONALITY` → `HR`). JD 조회의 주소에는 구분이 없어 경력 지원자 번호이면 경력 JD 로 답한다.
- **경력 사전 리포트도 새 Agent 가 만든다(2026-12-24. API 명세 18.5 · 11.2)**: `ExpGeneration.executeKind` 가 면접 종류별 줄마다 `POST /experienced/pre_report` 를 한 번 부르고(지원자 번호 · Agent 쪽 유형 `ExpTypes.toAgent` · 면접 유형만 보낸다), 받은 핵심 이력 · 검증해야 할 내용을 그 줄의 `CARR_SUMM` · `CHK_PNT` 에 넣는다. 공통 줄(`executeReport`)은 그때의 첨부파일을 적고 학력 · 경력 요약을 만든 뒤(2026-12-27. API 명세 18.7: `POST /experienced/career_summary` 를 지원자마다 한 번 불러 `CONT` 에 `{ headline, career[] }` 로 넣는다. 못 만들면 다시 시도를 기다리고, 마지막 시도에서도 못 만들면 요약 없이 끝낸다. 그래서 이 경로가 있는 Agent 를 백엔드보다 먼저 배포한다) 기다리던 면접 종류별 줄을 돌린다. 화면의 줄(`brief.careerSummary`)은 가져온 학력 줄 뒤에 이 줄을 붙여 만든다(`NewGradAgentDtos.CareerSummary.lines`). HR면접이 보는 기술면접의 결과는 요청에 자리가 없어 `ExpAgentLookup` 이 지원자 프로필의 「앞선 기술면접 결과」 항목으로 싣는다. 면접 방의 지원자 요약과 면접 뒤 리포트의 요약은 핵심 이력에서 옮긴다(`ExpReportWork.summaryOf`).
- **경력 질문 전체도 새 Agent 가 만든다(2026-12-24. API 명세 18.5 `POST /experienced/pre_questions`)**: 사전 리포트가 끝난 뒤 지원자 × 면접 종류마다 한 번 부른다(`ExpGeneration.run`. 지원자 번호 · Agent 쪽 유형 · 면접 유형만 보낸다. 면접 종류별 리포트가 실패했어도 만드는 것은 그대로다). 질문마다 선정 근거(`ITV_EXP_QST_DTL.RATNL`) · 예상 꼬리질문 · 평가 가이드(한 문단) · 첫 질문 지수(점수만 `FIRST_QST_SCORE` 에. 까닭은 저장하지 않는다)가 오고, 사용 중인 페르소나마다 말투를 바꾼 판이 함께 온다. 기본 묶음을 저장하는 트랜잭션에서 판이 다 온 페르소나의 묶음도 바로 넣는다(`saveNewQuestions` → `startPersonaSets`). 판이 오지 않았거나 모자란 페르소나의 묶음과 나중에 켠 질문 스타일의 묶음은 `runPersona` 가 `POST /experienced/persona_questions` 한 번으로 그 기본 묶음의 만드는 중인 페르소나 묶음을 모두 채운다(같은 기본 묶음의 일은 한 번에 하나만 돈다). "고른 질문만 다시 만들기"는 고른 것마다 `POST /experienced/regenerate_question` · `regenerate_follow_up` 을 차례로 부르고(`redo`. 지금 질문 전체를 함께 보내고, 앞에서 새로 만든 글도 넣어 보낸다), 다시 만든 질문에는 선정 근거 · 평가 가이드 · 첫 질문 지수가 새로 온다(질문 유형 · 순서는 그대로). 함께 온 판으로 페르소나 묶음도 바로 넣는다(고르지 않은 줄은 앞 페르소나 묶음에서 줄마다 옮겨 적는다). **앞의 방식(API 명세 4.1 ~ 4.1.2)은 지웠다(2026-12-24)**: `AgentClient` 의 `createBriefing` · `regenerateFollowUps` · `restyle`, 그 요청 · 응답(`AgentDtos` 의 브리핑 부분, `FollowUpRedoDtos`, `RestyleDtos`), 요청을 만들던 도우미(`QuestionPrepService.findFor`, `ExpJobDescriptions.textFor`, `BriefingProperties` 와 설정 `app.briefing.jd-question-count` · `resume-question-count`)가 없다. 가짜 Agent(`FakeAgentClient`)는 경력 질문 요청을 사전 리포트 요청과 따로 적는다(모양이 같다. `getExperiencedQuestionRequests`).
- **신입 질문도 새 Agent 가 만든다(2026-12-24. API 명세 18.2 `POST /new_grad/pre_questions`)**: 사전 리포트가 끝난 뒤 지원자 × 면접 종류마다 한 번 부른다(지원자 pk · 유형 · 면접 종류만 보낸다. 리포트가 실패하면 질문도 만들지 않는 것은 그대로다). 질문마다 선정 근거(`ITV_NEW_QST_DTL.RATNL`) · 예상 꼬리질문 · 평가 가이드(한 문단)가 오고, 사용 중인 페르소나마다 말투를 바꾼 판이 함께 온다. 기본 묶음을 저장하는 트랜잭션에서 판이 다 온 페르소나의 묶음도 바로 넣는다(`saveNewQuestions` → `startPersonaSets`). 판이 오지 않았거나 모자란 페르소나의 묶음은 `runPersona` 가 `POST /new_grad/persona_questions` 한 번으로 그 기본 묶음의 만드는 중인 페르소나 묶음을 모두 채운다(같은 기본 묶음의 일은 한 번에 하나만 돈다). "고른 질문만 다시 만들기"는 고른 것마다 `POST /new_grad/regenerate_question` · `regenerate_follow_up` 을 차례로 부르고(`redo`), 함께 온 판으로 페르소나 묶음도 바로 넣는다(고르지 않은 줄은 앞 페르소나 묶음에서 옮겨 적는다). 앞의 방식(4.1 ~ 4.1.2)은 지웠다. 새 Agent 는 질문을 검증해야 할 내용에서 만들지 않으므로(지원자 정보와 질문 유형에서 바로 만든다) 첫 질문 지수 · 예상 답변 유형 · 대체 질문이 없다. **질문 수(2026-12-28 사용자 결정)**: 신입은 사용 중인 질문 유형마다 설정의 질문 수만큼 만든다. 목표 수 `TRGT_QST_CNT` 는 만들기 시작할 때의 "사용 중인 유형 수 × 설정의 질문 수"다(`NewGradGeneration.targetOf`. 유형이 없으면 설정 값). 그 수를 채우지 못한 유형은 Agent 가 `shortages`(유형 · 만든 수 · 목표 수 · AI 가 적은 이유)로 알려 주고, 백엔드는 결과를 `SHORT` 로 두고 그 이유를 `FAIL_RSN` 에 적는다(`shortReason`. 1000자를 넘으면 글을 자르지 않고 뒤쪽 유형의 이유를 "(이유 생략)"으로 바꾼다). 다시 채워 달라고 한 번 더 부르지는 않는다. 경력은 앞과 같이 전체에서 설정의 수만큼이다.
- **만드는 순서(2026-12-14 신입, 12-15 경력)**: 공통 사전 리포트 → 면접 종류별 리포트(`ITV_NEW_TYPE_RPT` · `ITV_EXP_TYPE_RPT`: 2026-12-24 부터 핵심 이력과 검증해야 할 내용을 JSON 칸 `CARR_SUMM` · `CHK_PNT` 에. 그전의 줄은 질문 유형마다 요약 + 확인할 점이다) → 질문(기본 묶음. 페르소나 없이. 2026-12-24 부터 확인할 점에서 만들지 않는다) → 사용 중인 페르소나마다 말투만 바꾼 페르소나 묶음(2026-12-24 부터 글이 질문과 함께 온다. 위. 묶음의 `DFLT_QST_SET_ID`, 줄의 `DFLT_QST_ID`). 빠진 페르소나 묶음은 신입은 다시 만들 때, 경력은 불러오기 때 채운다. 지시문 판은 서버 글자로 줄에 남긴다(`PROMPT_VER`).
- **면접위원은 질문을 다시 만들지 않는다(2026-12-15. 12/14 설계 6-4)**: 면접위원 화면(신입 조 준비 · 조 면접, 경력 사전 리포트 · 면접 방)은 늘 기본 질문을 보이고, 면접위원이 고른 페르소나(`?personaId=`. 화면은 2026-12-23 부터 선택 상자다)면 그 페르소나 묶음의 글로 바꾼다(면접 방은 글만 바꾸고 질문 ID 는 기본 그대로: 물었음 · 채택 · Agent 맞추기 때문). 앞의 면접위원 묶음 · 만든 쪽 칸 `creator_kind` · 면접위원 사번 칸은 없앴고(2026-12-15. 그때의 변경 SQL 폴더 `db/oracle/changes/` 는 지웠다), 페르소나 지우기를 막던 409 `PERSONA_IN_USE` 도 없다.
- **저녁 자동 생성**(`briefing/BriefingNightBatch`, `app.briefing.night.*`. 2026-11-29): 신입의 질문 · 사전 리포트는 저녁에 만든다. 기본 21:00 ~ 06:00(업무 시간대)에, 아직 만든 적이 없는 것을 면접일이 가까운 것부터 접수한다. 사내 LLM 은 키마다 호출 제한이 있어 동시에 도는 수를 `parallel`(1 또는 2. Agent 가 쓰는 키의 수에 맞춘다)로 정해 두고, 기다리거나 돌고 있는 사전 리포트 작업이 그 수보다 적을 때만 모자란 만큼 접수한다. 시간대가 끝나면 새로 접수하지 않는다(돌던 것은 끝까지 돈다). 방금 끝난 작업이 실패였으면 `failure-pause-minutes`(기본 10분) 쉰다. 면접일이 오늘이거나 지난 것, 만들었다가 실패한 것은 고르지 않는다(실패한 것은 화면에서 다시 만든다). 대상은 `newgrad/generation/service/NewGradNightBatch` 가 댄다.
- 경력은 수가 적어 저녁을 기다리지 않는다(`app.experienced.generate-on-sync: true`. 2026-12-05 부터 AI 작업을 거치지 않고 `experienced/generation/service/ExpGeneration` 이 자기 표에 상태 · 다시 시도를 두고 만든다): 첨부파일이 모두 끝나면 사전 리포트를, 면접 종류마다의 질문을 만들고(면접 일정이 없어도. 2026-12-17), 다시 추출이 끝나거나 다시 불러온 지원자 정보가 바뀌면 둘 다 다시 만든다(`ExpAutoGeneration`). 신입은 올릴 때 접수하지 않는다(`app.new-grad.generate-on-upload: false`).
- **경력 HR면접은 기술면접 뒤에 만든다**(2026-12-21 사용자 결정. API 명세 11.3 · 18.5. `app.experienced.hr-after-job`, 기본 true): HR면접(`HR`)의 면접 종류별 리포트 · 질문은 그 지원자의 짝이 맞은(MATCHED) 기술면접(`TECH`)을 기다렸다가, 기술면접의 AI 리포트 작업이 끝나면(성공 · 끝내 실패 · 만들지 않음. `ExpReportWork` → `ExpAutoGeneration.previousInterviewSettled`) 그 리포트를 Agent 가 받아 가는 지원자 프로필에 실어 만든다(`ExpPreviousInterviews` → `ExpAgentLookup`. 글은 줄마다 300자 · 목록 5줄 · checkResults 10줄로 자른다). 기다리는 때: 기술면접을 시작하지 않았고 예정한 끝 시각(끝 시각 칸, 없으면 면접일의 끝)이 지나지 않았다 · 진행 중이다 · 끝났지만 AI 리포트 작업이 아직 돈다. 기술면접 일정이 없거나 HR면접이 먼저거나(같은 때 포함) 기술면접을 하지 않은 채 끝 시각이 지났으면 기다리지 않는다(끝 시각이 지난 것은 다음 불러오기 때 만든다). 리포트 작업이 끝났을 때 HR면접 것이 이미 있으면 잠기지 않았고 실을 리포트가 있을 때 면접 종류별 리포트부터 다시 만든다(까닭 `PREVIOUS_INTERVIEW`). 불러오기는 지원자 정보를 먼저, 면접 일정을 나중에 받으므로 그 사이에는 HR면접 것을 미뤄 두었다가 일정 받기가 끝난 뒤에 본다(`ExperiencedSyncService` → `ExpAutoGeneration.schedulesSettled`). 사람이 누르는 다시 만들기는 기다리지 않고, 끝난 기술면접의 AI 리포트가 있으면 싣는다. 기다리는 동안 그 면접 종류는 `status: NONE` · `waitingFor: "TECH"` 이고 확인 필요(`check` · 확인 필요 수 · `regenTargets` · regenerate-check)로 세지 않는다. 화면의 `previousInterview` 는 읽는 때의 리포트다(만들 때 실은 값을 따로 저장하지 않는다).
- **예약한 "모두 다시 만들기"**(`newgrad/generation/service/NewGradRegenPlanRunner`, 표 `ITV_NEW_REGEN_SCHD`. 시즌 × 면접 종류마다 하나. 2026-11-29, 면접 종류마다는 2026-12-18): 신입 화면의 "질문 n명 다시 만들기"는 지금 바로 만들거나 시각을 정해 예약할 수 있다. 어느 쪽이든 한꺼번에 접수하지 않는다(지금 바로는 누른 때부터). 그 시각부터 확인이 필요한 것(만들기 전, 개수 부족, 대체 질문, 실패)을 면접일이 가까운 것부터, 저녁 자동 생성과 같은 동시 수로 차례로 접수한다. 끝나는 시각은 없다(다 접수하면 예약이 지워진다). 한 예약에서 같은 것은 한 번만 접수한다. 동시 수는 예약 모두에 하나이고, 시작한 예약이 여럿이면 번갈아 하나씩 접수한다(차례는 서버 메모리에 둔다).
- **신입의 사전 리포트 · 질문 만들기**(`newgrad/generation/service/NewGradGeneration`, 표 `ITV_NEW_PRE_RPT` · `ITV_NEW_QST_MST` · `ITV_NEW_QST_DTL`. 2026-12-05): 신입은 AI 작업(`IV_AI_JOB`)과 면접 · 브리핑 · 질문 표를 거치지 않는다. 만들기를 시작하면 줄을 "만드는 중"으로 넣고 `aiGenerationExecutor` 에서 Agent 를 부른다(트랜잭션 밖). 사전 리포트(지원자마다 하나)가 먼저이고, 질문 묶음(지원자 × 면접 종류)은 리포트가 끝난 뒤에 돈다(지금 쓰는 리포트가 하나도 없으면 만들지 않고 실패로 둔다. 2026-12-16). 오류가 나면 같은 줄로 다시 시도한다(`app.new-grad.generation.*`: 5분 뒤, 최대 3번, 만드는 중인 채 30분이 지나면 오류). 다 만든 줄만 "지금 쓰는 줄"이 되고, 실패하면 앞의 줄이 그대로 보인다. 지원자 정보를 다시 올려 내용이 바뀐 지원자의 줄은 "다시 만들 것"이 되어 저녁 자동 생성이 다시 만든다. 저녁 자동 생성 · 예약은 만드는 중인 묶음 수를 `NightBatchSource` 로 받아 동시 수에 넣는다.
- **면접위원의 신입 조 면접**(`newgrad/my/service/NewGradMyService`, `/me/new-grad/…`. 2026-12-05): 마감하지 않은 시즌과, 신입 면접위원 권한이 남아 있으면 마감한 시즌의 조도 본다(2026-12-23). 목록은 그런 시즌을 모두 훑고, 조 하나는 시즌 · 면접 종류 · 조 코드로 가린다(`/me/new-grad/seasons/{seasonId}/groups/{type}/{code}`). 조 면접에는 그 조의 면접 종류의 질문만 준다. 시즌 없는 앞 판의 경로(`/me/new-grad/groups/{code}`)는 프런트가 옮겨 간 뒤 없앴다.
- **면접위원의 참석 기록(2026-12-17)**: 면접일에 면접 방에 들어온 면접위원의 일정 줄에 `ATND_YN = Y` 를 남긴다. 경력은 방을 여는 호출(`ExpRoomService.open`)이, 신입은 조 면접 화면이 열릴 때 부르는 `POST /me/new-grad/seasons/{seasonId}/groups/{type}/{code}/enter`(`NewGradMyService.enter`)가 한다. 비어 있으면 "아직 들어오지 않음"이고 불참 값은 없다. 일정이 바뀌어도 남는 사람의 값은 유지하고 면접 날짜가 바뀌면 비운다: 경력은 달라진 면접위원 줄만 고치고(`ExpInterviewSchedules.refresh`), 신입은 줄을 새로 넣으며 값을 옮겨 담는다(`NewGradScheduleStore.save`). 겹친 요청은 줄 잠금으로 세우고(경력 일정 줄, 신입 시즌 줄), 잠근 뒤에 면접 날짜를 DB 에서 다시 읽는다(`attendToday`). DB 에만 남기고 응답 · 화면에는 내지 않는다.
- **면접위원의 접속 중(2026-12-18)**: 면접 방 · 조 면접 화면이 20초쯤마다 "지금 있다"고 알리면(`POST /me/experienced/interviews/{EIV}/presence` → `ExperiencedMyService.presence`, `POST /me/new-grad/seasons/{seasonId}/groups/{type}/{code}/presence` → `NewGradMyService.presence`) 참석한 내 일정 줄의 마지막 참석 일시 `LAST_ATND_DT` 만 지금으로 바꾸고(줄 하나만 고치는 UPDATE. 줄을 만들지 않고 수정아이디 · 수정일은 그대로다. 일정 줄 · 시즌을 잠그지 않는다), 그 방 면접위원의 `{ employeeNo, name, attended, online, me }` 를 돌려준다. 마지막으로 알린 때부터 `app.presence.online-seconds`(기본 60초) 안이면 접속 중이다(`common/Presence`). 면접일에만 기록한다. 신입은 조(시즌 × 면접 종류 × 조)마다 따로이고, 아직 참석이 아니면 이 호출이 참석도 남긴다(`enter` 와 같은 길). 경력의 참석은 방 열기가 남긴다. 화면이 자주 부르므로 지원자 · 시즌 전체를 읽지 않는다(그 면접 · 그 조의 면접위원 줄만). 일정을 다시 받아도 남는 사람의 값은 그대로 두고 면접 날짜가 바뀌면 참석과 함께 비운다. 일정 다시 받기의 "달라졌는가" 비교에는 넣지 않는다. Agent 를 거치지 않는다. 관리자 일정 응답의 `interviewers[].attended` 로 참석을 본다(신입 `NewGradGroups`, 경력 `ExpSchedule.viewOf`).

## 6. 권한

| 대상 | 규칙 | 코드 |
| --- | --- | --- |
| `/api/v1/health`, `/api/v1/auth/**`, 켜져 있을 때의 API 문서 화면(`/swagger-ui.html`, `/v3/api-docs/**`) | 인증 없음 | `SecurityConfig` |
| 그 밖의 `/api/v1/**` | access 토큰(JWT) | `JwtAuthenticationFilter` |
| API 명세 표의 (ADMIN) | ADMIN 만 | 컨트롤러의 `@PreAuthorize("hasRole('ADMIN')")` |
| 경력 면접 방 · 질문 · 물었음 · 채택 | 그 면접(일정)의 면접위원만(관리자도 면접위원이 아니면 403) | `ExpRoomAccess` |
| 내 면접(`/me/new-grad/…`, `/me/experienced/…`) | 그 조 · 면접의 면접위원. 경력 면접 키 찾기(`/me/experienced/interview-key`. 2026-12-18)도 같다: 면접 종류 코드 + 지원자 번호로 지우지 않은 일정을 찾아 그 면접 키를 준다. 짝이 맞은(`MATCHED`) 일정이 있으면 그것만 보고, 그렇게 고른 것이 둘 이상이면 409. 그 면접의 면접위원에게만 준다 | `NewGradMyService`, `ExperiencedMyService` |
| 그 밖의 조회(시스템 상태, 페르소나) | 로그인한 사용자 모두 | - |
| `/internal/v1/**` | `X-Internal-Key` 나 `X-API-Key`(같은 키. 새 Agent 는 뒤의 이름을 쓴다) | `InternalKeyFilter` |

## 7. 블라인드

1. **올리기 · 가져오기**: 신입은 `newgrad-columns.yml` 의 `blind` 열을 읽지 않는다. 경력은 받은 블라인드 항목을 저장하지 않고 이름만 남긴다(`ExpCandidates`).
2. **Agent 로 가는 자료**: 지원자 프로필(Agent 가 읽어 가는 지원자 조회의 `profile`. API 명세 18.3 · 18.5)은 `agentconfig.service.ApplicantSources` 의 목록에 있는 항목만 싣는다. 값은 AI 가 그대로 옮겨도 되는 모양으로 바꿔 싣는다(2026-12-29): 개월 수는 `11년 8개월`, 0 은 `없음`, Y · N 은 사람 말로. 이름 · 수험번호 · 블라인드 · 병역은 목록에 없다(2026-12-16). 방 context 에도 넣지 않는다(`ExpRoomCallbacks`).
3. **글 속의 표현**(자소서에 가족 이야기를 쓴 경우 등)은 Agent 가 지원자 자료를 받을 때 가린다(2026-12-29. agent `app/dsagent/blind_guard.py`). 모델이 쓴 결과는 다시 검사하지 않고, 지원자 pk(접수번호 · 지원자 번호가 들어 있다)는 AI 지시문에서 빼지 않는다(그대로 두기로 했다. 2026-12-29 사용자 결정. API 명세 18장 머리말). `excluded` 는 2026-12-24 전에 만든 리포트에만 남아 있다. 글 속의 이름 · 학교명 · 연락처는 백엔드가 먼저 가린다(`ProfileMask`).
4. `BlindFieldTest` 가 DB · 응답 · Agent 요청 · 방 context 에 블라인드 값이 없는지 검사한다.
