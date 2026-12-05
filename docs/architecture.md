# 구조

## 1. 역할

- 백엔드는 **기록의 주인**이다. DB 에 쓰는 것은 백엔드뿐이고, Agent 는 DB 에 닿지 않는다.
- Agent 는 **AI 만** 한다. 요약·질문·채점·보고서는 입력을 주면 결과를 돌려주는 호출이고, 실시간 방(STT·꼬리질문)만 Agent 가 상태를 가진다.
- 오래 걸리는 AI 호출은 백엔드가 **작업(AiJob)** 으로 관리하고, 프론트는 작업 상태를 조회한다.

## 2. 패키지

기능 단위 패키지다. 한 패키지에 그 기능의 controller / service / repository / entity / dto 가 모두 있다.

| 패키지 | 주요 클래스 | API 명세 |
| --- | --- | --- |
| `common` | `ApiException`, `GlobalExceptionHandler`, `PageResponse`, `ListResponse`, `Times`, `Chunks`, `JsonNodeConverter`, `H2OracleModeDialect`, `HealthController` | 1, 2.9 |
| `auth` | `SecurityConfig`, `JwtTokenService`, `AuthService`, `TokenStore`, `AuthProvider`, `SecretsGuard` | 2.1 |
| `user` | `UserAccount`, `InterviewerController` | 2.4 |
| `recruitment` | `Recruitment`, `JobPosting`, `RecruitmentController` | 2.2 |
| `candidate` | `Candidate`, `CandidateProfile`, `ApplicantType`, `CandidateService` / `imports.CandidateImportService`, `imports.CandidateSource` | 2.3 |
| `upload` | `ExcelCandidateSource`, `ExcelMappingLoader`, `UploadService`, `SampleExcelGenerator` | 2.3 |
| `matching` | `AutoAssignmentService`, `InterviewerMatcher`, `JdBasedInterviewerMatcher` | 2.4 |
| `interview` | `Interview`, `InterviewAssignee`, `InterviewService`, `InterviewAssembler`, `InterviewAccess`, `InterviewContext`, `LiveProperties`, `InterviewPersonas` | 2.5 |
| `persona` | `Persona`, `PersonaService`(규칙과 `Resolver`), `PersonaController`, `PersonaInitializer`, `PersonaDefaults` | 2.12 |
| `code` | `CodeGroup`, `CommonCode`, `CodeService`, `CodeController`, `CodeInitializer`, `CodeDefaults` | 16 |
| `briefing` | `Briefing`, `BriefingService`, `BriefingJobHandler` | 2.6 |
| `question` / `questionbank` | `Question`, `QuestionService`, `QuestionFeedback`, `QuestionFeedbackService` / `QuestionBankItem` | 2.6, 2.9 |
| `room` | `Room`, `Utterance`, `FollowUp`, `RoomEvent`, `RoomService`, `TranscriptService`, `RoomTicketService` | 2.7 |
| `internal` | `InternalRoomController`, `InternalRoomService`, `InternalKeyFilter` | 5 |
| `evaluation` | `EvalCriterion`, `InterviewerEvaluation`, `AiEvaluation`, `EvaluationService`, `AiEvaluationJobHandler`, `EvaluationProperties` | 2.8 |
| `report` | `Report`, `ReportService`, `ReportJobHandler` | 2.8 |
| `job` | `AiJob`, `AiJobService`, `AiJobRunner`, `AiJobRecovery`, `AiJobHandler` | 2.8 |
| `agent` | `AgentClient`, `HttpAgentClient`, `FakeAgentClient`, `dto.AgentDtos` | 4 |
| `dashboard` | `DashboardService` | 2.9 |
| `adminstats` | `AdminStatsController`, `OperationsService`, `QualityService`, `InterviewerStatsService`, `OperationsProperties` | 2.11 |
| `systemstatus` | `SystemStatusController`, `SystemStatusService`, `ServiceStatus` | 2.13 |
| `seed` | `LocalSeedRunner` | - |

엔티티끼리는 JPA 연관(`@ManyToOne`)을 걸지 않고 id(`Long`)로만 가리킨다. 그래서 DB 에 FK 제약이 없다(정합성은 서비스 코드가 지킨다).

## 3. 교체 지점

| 무엇을 | 인터페이스 | 지금의 구현 | 바꾸는 법 |
| --- | --- | --- | --- |
| Agent 호출 | `agent.AgentClient` | `HttpAgentClient`(기본), `FakeAgentClient` | `app.agent.mode=http\|fake` (`AGENT_MODE`) |
| 면접자 입력 경로 | `candidate.imports.CandidateSource` | `upload.ExcelCandidateSource`, `candidate.imports.ApiCandidateSource`(변환만 있고 엔드포인트 없음) | 새 구현 + 컨트롤러. 저장은 모두 `CandidateImportService.importRows` |
| refresh 토큰 저장 | `auth.TokenStore` | `InMemoryTokenStore`, `RedisTokenStore` | `app.token-store.type=memory\|redis` |
| 로그인 방법 | `auth.AuthProvider` | `DevLoginAuthProvider`(local), `AdSsoAuthProvider`(ad, 미구현) | 프로파일. [auth.md](auth.md) |
| 면접관 매칭 | `matching.InterviewerMatcher` | `JdBasedInterviewerMatcher` | 새 구현 + `app.matching.strategy` |
| AI 작업 실행 | `job.AiJobHandler` | 브리핑, AI 평가, 보고서 | `JobType` 추가 + 새 구현 |
| 엑셀 컬럼·블라인드 항목 | `excel-mapping.yml` | - | 파일 수정. [excel-upload.md](excel-upload.md) |
| 트랙별 Agent 제한 시간 | `app.agent.new-grad.*`, `app.agent.experienced.*` | 신입 120초, 경력 보고서 3600초 | 설정값 |
| 트랙별 실시간 기능 사용 | `app.live.new-grad-enabled`, `app.live.experienced-enabled` (`interview.LiveProperties`) | 신입 끔, 경력 켬 | 설정값 |
| AI 참고 평가를 볼 수 있는 사람 | `app.evaluation.ai-visible-to` (`evaluation.EvaluationProperties`) | `ADMIN` | 설정값(`ADMIN` \| `ALL`) |

## 4. 흐름

### 면접 전

```
POST /recruitments/{id}/uploads
  ExcelCandidateSource.read()            엑셀 → CandidateRow (블라인드 컬럼은 읽지 않음)
  CandidateImportService.importRows()    행 검증, 저장(같은 수험번호는 갱신)
  UploadService                          IV_UPLOAD_BATCH, 실패 행은 IV_UPLOAD_ERROR

POST /recruitments/{id}/assignments/auto
  AutoAssignmentService                  면접 없는 면접자에게 기본 면접 생성(app.matching.*-plan: 직무 → 인성, 상태 WAITING)
                                         면접관 없는 면접에 InterviewerMatcher 로 배정
                                         (app.features.auto-briefing-on-match) 새 면접의 BRIEFING 작업 접수

BRIEFING 작업 (BriefingJobHandler)
  BriefingService.buildRequest()         profile(블라인드 제외) + JD + 질문 은행 + 면접자 유형 + 적용되는 페르소나
                                         실시간 기능을 쓰지 않는 면접이면 predictedFollowUps: 3
  AgentClient.createBriefing()
  BriefingService.saveResult()           요약 저장, 질문(JD·RESUME·BANK)과 예상 꼬리질문 교체

PUT /interviews/{id}/persona
  InterviewService.setPersona()          방이 LIVE·ENDED 면 409. 적용되는 페르소나가 바뀌었고 사전 리포트가 이미 있으면
                                         BRIEFING 작업을 다시 접수. 만드는 작업이 돌고 있으면 접수하지 않는다.
                                         그 작업이 끝났을 때 시작할 때 적용한 페르소나(IV_BRIEFING.PERSONA_ID)와 지금의 것이 다르면
                                         한 번 더 접수한다(BriefingJobHandler.onFinished → regenerateIfPersonaChanged)
```

- **실시간 기능 사용 여부(`liveEnabled`)**: 트랙으로 정한다(`LiveProperties`). 면접마다 따로 켜고 끄는 값은 없다. 쓰지 않는 면접은 입장권과 보고서 다시 만들기가 `409 LIVE_DISABLED` 이고, 방을 끝내도 AI 작업을 접수하지 않으며, 대시보드의 보고서 대기에 들어가지 않고, 운영 현황판에서는 시작 지연(`NOT_STARTED`)과 시간 초과(`OVERTIME`)만 붙는다(`SILENT`·`NO_AUDIO`·`STT_BACKLOG`·`AGENT_DOWN`·`JOB_FAILED` 는 붙지 않고 `silentMinutes` 는 0).
- **적용되는 페르소나**: `PersonaService.Resolver` 가 정한다. 면접에 고른 것(`IV_INTERVIEW.PERSONA_ID`)이 쓰는 중이면 그것, 꺼졌거나 고르지 않았으면 기본 선택(쓰는 것 가운데 가장 먼저 만든 것). 방이 LIVE·ENDED 면 꺼졌어도 고른 것 그대로. Interview 응답, 브리핑 요청, 방 context 가 같은 규칙을 쓴다(`InterviewAssembler`, `InterviewContext.Loader`).
- **요약과 질문을 따로 다시 만들기**: 브리핑 생성 요청의 `target`(`ALL`·`SUMMARY`·`QUESTIONS`, `BriefingTarget`)을 작업(AiJob)의 payload 에 적어 두고, 결과를 저장할 때 그 부분만 바꾼다(`BriefingService.saveResult`). Agent 에는 `parts` 로 알린다. 만드는 중에 무엇을 만드는지는 가장 최근 브리핑 작업의 payload 에서 읽어 응답의 `generating` 으로 준다. 페르소나를 바꿨을 때는 질문만 다시 만든다.
- **예상 꼬리질문**: 브리핑 응답의 `questions[].followUps` 를 그 질문을 부모(`parentQuestionId`)로 하는 `FOLLOW_UP` 질문(category "예상 꼬리질문")으로 저장한다. 순서는 준비된 질문(1부터) → 남긴 질문 → 예상 꼬리질문. 브리핑을 다시 만들면 아직 묻지 않은 준비된 질문과 예상 꼬리질문을 지우고 새것으로 바꾼다. 이미 물은 것은 남는다(부모 질문이 지워졌으면 부모 없이 남는다) (`QuestionService.replaceGenerated`).
- **견본 페르소나**: 서버가 뜰 때 `persona` 가 비어 있으면 다섯 가지를 넣는다(`PersonaInitializer`, 모든 프로파일).

### 면접 중

```
POST /interviews/{id}/room        방 생성(이미 있으면 그 방), CREATED
POST /rooms/{id}/ticket           입장권 JWT(5분) + agentWsUrl. 실시간 기능을 쓰지 않는 면접이면 409 LIVE_DISABLED
POST /rooms/{id}/start            CREATED → LIVE, 면접 IN_PROGRESS
(Agent) GET  /internal/v1/rooms/{id}/context          방을 열 때 한 번
(Agent) POST /internal/v1/rooms/{id}/utterances       확정 전사. (roomId, seq) 같으면 덮어씀
(Agent) POST /internal/v1/rooms/{id}/follow-ups       꼬리질문 후보
PUT /interviews/{id}/my-evaluation                    면접관 메모·점수 자동 저장
```

### 면접 후

```
POST /rooms/{id}/end              LIVE → ENDED, 면접 EVALUATING, AI_EVALUATION 작업 접수
                                  (실시간 기능을 쓰지 않는 면접은 상태만 바꾸고 작업을 접수하지 않는다)
  AiEvaluationJobHandler            payload { finalizeRoomId, reportBasis: "LIVE" }
    AgentClient.finalizeRoom()        실패해도 계속 진행(IV_ROOM_EVENT 에 FINALIZE_FAILED)
    AgentClient.evaluate()            → IV_AI_EVALUATION
    onFinished()                      성공·실패와 무관하게 REPORT 작업 접수 { basis: LIVE }
  ReportJobHandler
    AgentClient.createReport()        detail: 신입 BRIEF, 경력 DETAILED
    ReportService.saveNewVersion()    IV_REPORT 새 버전

(Agent) PUT /internal/v1/rooms/{id}/refined-transcript
  TranscriptService.replaceRefined()  전사 전체 교체, source=POST
  AI_EVALUATION 작업 접수 { reportBasis: REFINED }
    → 보정 전사로 AI 평가를 다시 하고(발화 번호가 바뀌므로) → REPORT { basis: REFINED } → 보고서 새 버전
  초안(LIVE) 작업이 보정본보다 늦게 끝나면 그 초안은 저장하지 않는다(ReportService.saveNewVersion)

PUT /interviews/{id}/my-evaluation { submitted: true }
  배정된 면접관이 모두 제출하면 면접 DONE
```

## 5. AI 작업(AiJob)

- `AiJobService.submit(type, interviewId, payload)` 가 `IV_AI_JOB` 에 PENDING 행을 만들고 이벤트를 낸다.
- `AiJobRunner` 가 **트랜잭션이 커밋된 뒤** 스레드풀(`aiJobExecutor`, `app.jobs.*`)에서 실행한다: PENDING → RUNNING → SUCCEEDED | FAILED.
- 실행기(`AiJobHandler`)는 Agent 호출을 트랜잭션 밖에서 하고, 결과 저장만 트랜잭션으로 묶는다.
- **저녁 자동 생성**(`briefing/BriefingNightBatch`, `app.briefing.night.*`. 2026-11-29): 신입의 질문 · 사전 리포트는 저녁에 만든다. 기본 21:00 ~ 06:00(업무 시간대)에, 아직 만든 적이 없는 것을 면접일이 가까운 것부터 접수한다. 사내 LLM 은 키마다 호출 제한이 있어 동시에 도는 수를 `parallel`(1 또는 2. Agent 가 쓰는 키의 수에 맞춘다)로 정해 두고, 기다리거나 돌고 있는 사전 리포트 작업이 그 수보다 적을 때만 모자란 만큼 접수한다. 시간대가 끝나면 새로 접수하지 않는다(돌던 것은 끝까지 돈다). 방금 끝난 작업이 실패였으면 `failure-pause-minutes`(기본 10분) 쉰다. 면접일이 오늘이거나 지난 것, 만들었다가 실패한 것은 고르지 않는다(실패한 것은 화면에서 다시 만든다). 대상은 `newgrad/NewGradNightBatch` 가 댄다.
- 경력은 수가 적어 저녁을 기다리지 않는다(`app.experienced.generate-on-sync: true`. 2026-12-05 부터 AI 작업을 거치지 않고 `experienced/ExpGeneration` 이 자기 표에 상태 · 다시 시도를 두고 만든다): 첨부파일이 모두 끝나면 사전 리포트를, 면접 일정이 맞춰진 면접 종류의 질문을 만들고, 다시 추출이 끝나면 둘 다 다시 만든다(`ExpAutoGeneration`). 신입은 올릴 때 접수하지 않는다(`app.new-grad.generate-on-upload: false`).
- 경력 면접 중 · 뒤의 기록(2026-12-05): 면접 방 · 받아 적기 · 꼬리 질문 추천 · 리포트 작업 · 메일 발송은 공통 기능이 돌린다. 그 기능이 바뀔 때 알림을 내고(`room/RoomChangedEvent` · `FollowUpUsedEvent`, `memo/MyMemoSavedEvent`, `job/AiJobChangedEvent`, `report/ReportSavedEvent`, `mail/MailDeliveryChangedEvent`), `experienced/ExpInterviewRecordListener` 가 알림을 낸 트랜잭션이 끝난 뒤에 듣고 `experienced/ExpInterviewRecords` 가 경력 면접(가져온 일정과 이어진 면접)의 것만 면접ID 로 경력의 표 아홉에 옮겨 적는다. 옮겨 적다 난 오류는 면접 방 · 작업을 실패시키지 않고, 놓친 것은 주기적으로 다시 맞춘다(`app.experienced.records.poll-millis`). 관리자 > 경력 > 면접 평가와 면접위원 화면은 AI 리포트 · 메일 상태를 경력의 표에서 읽는다. 면접위원의 면접 평가(리포트 항목마다 적는 글)는 경력의 표가 원본이다(`experienced/ExpEvaluations`).
- **예약한 "모두 다시 만들기"**(`newgrad/NewGradRegenPlanRunner`, 채용 시즌 줄 `new_grad_recruitment` 의 예약 칸 셋. 시즌마다 하나. 2026-11-29): 신입 화면의 "질문 n명 다시 만들기"는 지금 바로 만들거나 시각을 정해 예약할 수 있다. 어느 쪽이든 한꺼번에 접수하지 않는다(지금 바로는 누른 때부터). 그 시각부터 확인이 필요한 것(만들기 전, 개수 부족, 대체 질문, 실패)을 면접일이 가까운 것부터, 저녁 자동 생성과 같은 동시 수로 차례로 접수한다. 끝나는 시각은 없다(다 접수하면 예약이 지워진다). 한 예약에서 같은 것은 한 번만 접수한다.
- **신입의 사전 리포트 · 질문 만들기**(`newgrad/NewGradGeneration`, 표 `new_grad_pre_interview_report` · `new_grad_question_set` · `new_grad_question`. 2026-12-05): 신입은 AI 작업(`IV_AI_JOB`)과 면접 · 브리핑 · 질문 표를 거치지 않는다. 만들기를 시작하면 줄을 "만드는 중"으로 넣고 `aiJobExecutor` 에서 Agent 를 부른다(트랜잭션 밖). 사전 리포트(지원자마다 하나)가 먼저이고, 질문 묶음(지원자 × 면접 종류)은 리포트가 끝나면(성공 · 실패) 돈다. 오류가 나면 같은 줄로 다시 시도한다(`app.new-grad.generation.*`: 5분 뒤, 최대 3번, 만드는 중인 채 30분이 지나면 오류). 다 만든 줄만 "지금 쓰는 줄"이 되고, 실패하면 앞의 줄이 그대로 보인다. 지원자 정보를 다시 올려 내용이 바뀐 지원자의 줄은 "다시 만들 것"이 되어 저녁 자동 생성이 다시 만든다. 저녁 자동 생성 · 예약은 만드는 중인 묶음 수를 `NightBatchSource` 로 받아 동시 수에 넣는다.
- **면접위원의 신입 조 면접**(`newgrad/NewGradMyService`, `/me/new-grad/…`. 2026-12-05): 진행 중(OPEN)인 시즌의 조만 본다. 목록은 그런 시즌을 모두 훑고, 조 하나는 시즌 · 면접 종류 · 조 코드로 가린다(`/me/new-grad/seasons/{seasonId}/groups/{type}/{code}`). 조 면접에는 그 조의 면접 종류의 질문만 준다. 시즌 없는 앞 판의 경로(`/me/new-grad/groups/{code}`)는 프런트가 옮겨 간 뒤 없앴다.
- 작업을 한 번에 하나씩만 돌리는 따로 세운 줄은 없다. 지원자 한 명의 "다시 만들기"는 바로 접수되어 `aiJobExecutor` 에서 바로 돈다. 신입의 "모두 다시 만들기"는 위의 예약으로 차례로 돈다. 경력의 "모두 다시 만들기"는 전처럼 한꺼번에 접수된다(수가 적다).
- 실패하면 `errorCode`(`AGENT_UNAVAILABLE`, `MODEL_FAILED`, `JOB_FAILED`)와 `errorMessage` 가 남는다. 자동 재시도는 없다(화면에서 다시 요청).
- **재시작 복구**(`AiJobRecovery`): 서버가 뜰 때, 자기 `workerId`(`APP_INSTANCE_ID`, 기본 호스트 이름)로 남은 PENDING/RUNNING 작업을 `app.jobs.recovery` 에 따라 FAILED(`SERVER_RESTARTED`, 기본) 또는 재실행한다. 다른 서버의 작업은 건드리지 않는다.
- 상태를 보는 곳: `GET /ai-jobs/{jobId}`, `GET /interviews/{id}/jobs`, 그리고 Interview 의 `briefingStatus` / `reportStatus`.

## 6. 권한

| 대상 | 규칙 | 코드 |
| --- | --- | --- |
| `/api/v1/health`, `/api/v1/auth/**` | 인증 없음 | `SecurityConfig` |
| 그 밖의 `/api/v1/**` | access 토큰(JWT) | `JwtAuthenticationFilter` |
| API 명세 표의 (ADMIN) | ADMIN 만 | 컨트롤러의 `@PreAuthorize("hasRole('ADMIN')")` |
| 방·꼬리질문 채택·평가·질문·브리핑 생성·보고서 재생성·면접 수정·질문을 은행에 담기 | 그 면접에 배정된 면접관 또는 ADMIN | `InterviewAccess.requireWritable` |
| 면접 단위 조회(면접, 사전 리포트, 질문, 평가, 보고서, 작업, 방·전사·꼬리질문 후보) | 그 면접에 배정된 면접관 또는 ADMIN. 면접자는 그 면접자의 면접 하나에라도 배정된 면접관. 면접·면접자 목록은 면접관에게 자신의 것만 | `InterviewAccess.requireReadable`, `requireCandidateReadable` |
| 그 밖의 조회(채용·직무, 면접관 목록, 질문 은행, 시스템 상태, 페르소나) | 로그인한 사용자 모두 | - |
| `/internal/v1/**` | `X-Internal-Key` | `InternalKeyFilter` |

## 7. 블라인드

1. **업로드**: `excel-mapping.yml` 의 `blind: true` 컬럼은 셀을 읽지 않는다. 매핑에 없는 컬럼도 읽지 않는다. 어떤 항목이 있었는지만 `blindedFields`(키)로 남긴다.
2. **저장**: `CandidateProfile` 에는 블라인드 항목을 담을 필드가 없다.
3. **Agent 요청**: `AgentDtos` 에 면접자 이름·수험번호 필드가 없다. profile 만 간다.
4. **글 속의 표현**(자소서에 가족 이야기를 쓴 경우 등)은 Agent 가 걸러 `excluded` 로 알려 준다. 백엔드는 그것을 `blindedFields` 와 합쳐 브리핑의 `excluded` 로 보여 준다.
5. `BlindFieldTest` 가 DB·응답·Agent 요청·방 context 에 블라인드 값이 없는지 검사한다.

## 8. 관리자 집계 (adminstats)

API 명세 2.11 의 세 엔드포인트(`/admin/operations`, `/admin/quality`, `/admin/interviewer-stats`). ADMIN 전용, 읽기 전용이고 테이블을 새로 만들지 않는다.

- **조회 방식**: 면접 수와 무관하게 조회 횟수가 일정하다. 건수(전사, 꼬리질문, 질문, 작업, 보고서 시각)는 각 기능 repository 의 JPQL 집계(`count`, `group by`, `min`/`max`)로 가져오고, 채용 범위는 서브쿼리(`interviewId in (select i.id from Interview i where i.recruitmentId = :rid)`)로 건다. 발화를 엔티티로 읽지 않는다.
- **자바에서 계산하는 것**: 점수는 JSON(CLOB)에 들어 있어 DB 에서 집계할 수 없다. AI 평가와 제출된 면접관 평가 행을 한 번씩 읽어 계산한다(`ScoreJson`, `StatMath`).
- **운영 현황판**: `OperationsService` 가 먼저 트랜잭션 밖에서 `AgentClient.stats()`(Agent 의 `GET /internal/v1/stats`, 제한 시간 `app.agent.stats-timeout-seconds`)를 부르고, 그 뒤 DB 를 읽어 방별로 합친다. Agent 호출이 실패하면 `agent.status: "DOWN"` 으로 답하고 나머지는 그대로 돌려준다(진행 중인 방에 `AGENT_DOWN`).
- **주의 기준**: `app.operations.*`(`OperationsProperties`).
- **마지막 전사 시각**: `IV_UTTERANCE.SAVED_AT`(백엔드가 그 줄을 저장한 시각). 값이 없는 옛 행은 방 시작 시각 + 마지막 발화의 `endMs` 로 어림한다.
