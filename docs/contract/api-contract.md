# API 명세 (세 레포 공통)

> 다루는 것: 프론트 ↔ 백엔드 REST, 프론트 ↔ Agent WebSocket, 백엔드 ↔ Agent 내부 API.
>
> 이 파일이 원본이다. 각 레포의 `docs/contract/api-contract.md`는 이 파일의 복사본이며, API 명세를 바꿀 때는 세 레포에 같은 내용을 같은 날 반영한다(절차는 [06-collaboration.md](06-collaboration.md)).

## 0. 한눈에

```
브라우저(Vue) ──REST /api/v1 (JWT)──────────────▶ 백엔드(Spring)  ── JPA ──▶ Oracle
     │                                              │  ▲
     │                                  내부 REST   │  │ 내부 REST (콜백)
     │                              X-Internal-Key  ▼  │
     └──WebSocket /ws/v1/rooms/{id} (입장권)────▶ Agent(FastAPI) ──▶ 사내 LLM / Whisper
                                                     │
                                                   Redis (방 상태, 이벤트 중계)
```

| 구간 | 프로토콜 | 인증 | 기본 주소(로컬) |
| --- | --- | --- | --- |
| 프론트 → 백엔드 | REST JSON | `Authorization: Bearer <accessToken>` | `http://localhost:8080/api/v1` |
| 프론트 → Agent | WebSocket | 백엔드가 발급한 방 입장권(ticket) | `ws://localhost:8000/ws/v1/rooms/{roomId}` |
| 백엔드 → Agent | REST JSON | `X-Internal-Key` | `http://localhost:8000/internal/v1` |
| Agent → 백엔드 | REST JSON | `X-Internal-Key` | `http://localhost:8080/internal/v1` |

역할 원칙:

- **백엔드가 기록의 주인이다.** DB에 쓰는 것은 백엔드뿐이다. Agent는 DB에 닿지 않는다.
- **Agent는 AI만 한다.** 요약·질문·채점·보고서 API는 입력을 받아 결과를 돌려주는 순수 함수처럼 동작한다(상태 없음). 실시간 방만 상태가 있고, 그 상태는 Redis에 둔다.
- 오래 걸리는 AI 작업은 백엔드가 작업(`AiJob`)으로 관리하고, 프론트는 작업 상태를 조회한다.

## 1. 공통 규칙

- JSON 필드는 camelCase. 시각은 ISO-8601 오프셋 포함(`2026-11-13T14:00:00+09:00`). id는 숫자(Long).
- 목록 응답은 `{ "items": [...], "page": 0, "size": 20, "total": 132 }`. 페이지가 없는 목록은 `{ "items": [...] }`.
- 오류 응답(모든 구간 공통):

```json
{ "code": "CANDIDATE_NOT_FOUND", "message": "면접자를 찾을 수 없습니다.", "details": {} }
```

| HTTP | 쓰는 경우 |
| --- | --- |
| 400 | 입력 형식 오류 (`VALIDATION_FAILED`) |
| 401 | 토큰 없음·만료 (`UNAUTHORIZED`, `TOKEN_EXPIRED`) |
| 403 | 권한 없음 (`FORBIDDEN`) |
| 404 | 대상 없음 (`*_NOT_FOUND`) |
| 409 | 상태 충돌 (`ROOM_ALREADY_LIVE`, `INTERVIEW_ALREADY_EXISTS` 등) |
| 502 | Agent·모델 호출 실패 (`AGENT_UNAVAILABLE`, `MODEL_FAILED`) |

### 열거형

| 이름 | 값 |
| --- | --- |
| `Track` | `NEW_GRAD`(신입), `EXPERIENCED`(경력) |
| `InterviewType` | `JOB`(직무), `PERSONALITY`(인성). 신입도 경력도 면접은 이 두 가지다(2026-11-18 확인. `PT`와 `PORTFOLIO`는 없앴다) |
| `InterviewMode` | `OFFLINE`(대면), `ONLINE`(화상) |
| `InterviewStatus` | `WAITING`(일정 전), `SCHEDULED`, `IN_PROGRESS`, `EVALUATING`, `DONE`, `CANCELED` |
| `RoomStatus` | `CREATED`, `LIVE`, `ENDED` |
| `Speaker` | `INTERVIEWER`, `CANDIDATE`, `UNKNOWN` |
| `SpeakerMethod` | `MANUAL`(면접관이 지정), `QUESTION_MATCH`(질문 유사도), `RULE`(말투·문형 규칙), `LLM`(문맥 판정), `CHANNEL`(마이크·트랙 분리), `NONE` |
| `QuestionSource` | `JD`, `RESUME`, `BANK`, `FOLLOW_UP`, `MANUAL` |
| `JobStatus` | `PENDING`, `RUNNING`, `SUCCEEDED`, `FAILED` |
| `JobType` | `BRIEFING`, `AI_EVALUATION`, `REPORT` |
| `ReportBasis` | `LIVE`(실시간 전사 기반 초안), `REFINED`(사후 STT 보정본 기반) |
| `ReportDetail` | `BRIEF`(신입), `DETAILED`(경력) |
| `UserRole` | `ADMIN`, `INTERVIEWER` |
| `MatchedBy` | `JD`(JD 기반 자동), `MANUAL`, `IMPORT`(엑셀로 들어옴) |
| `ApplicantType` | 면접자 유형. 신입: `SCHOLARSHIP`(장학생), `OPEN`(공채), `INTERN`(인턴 전환). 경력: `CAREER`(일반 경력), `PHD`(박사), `CAREER_MASTER`(경력 석사). 모르면 null |
| `FeedbackOverall` | `GOOD`(도움이 됐다), `SOSO`(보통), `BAD`(도움이 안 됐다) |
| `QuestionVote` | `UP`, `DOWN` |
| `ServiceStatus` | `OK`, `DEGRADED`(느리거나 일부 실패), `DOWN` |

## 2. 프론트 → 백엔드 (`/api/v1`)

### 2.1 인증

| 메서드 | 경로 | 설명 |
| --- | --- | --- |
| POST | `/auth/dev-login` | **local 프로파일 전용.** `{ "employeeNo": "E1001" }` → 토큰 |
| GET | `/auth/sso/login` | **ad 프로파일.** AD SSO로 보냄 (자리만 있음) |
| POST | `/auth/refresh` | `{ "refreshToken" }` → 새 토큰 |
| POST | `/auth/logout` | refresh 토큰 폐기 |
| GET | `/me` | 로그인한 사용자 |

```json
// 토큰 응답
{ "accessToken": "...", "refreshToken": "...", "expiresIn": 1800,
  "user": { "id": 1, "employeeNo": "E1001", "name": "김서연", "department": "People팀", "role": "ADMIN", "jobCodes": ["SW"] } }
```

### 2.2 채용(공고)과 직무

| 메서드 | 경로 | 설명 |
| --- | --- | --- |
| GET | `/recruitments?track=` | 목록 |
| POST | `/recruitments` | `{ "title", "track", "startDate", "endDate" }` (ADMIN) |
| GET | `/recruitments/{id}` | 상세 + 집계(`candidateCount`, `interviewCount`, `doneCount`) |
| GET | `/recruitments/{id}/jobs` | 직무(JD) 목록 |
| POST | `/recruitments/{id}/jobs` | `{ "jobCode", "title", "jdText" }` (ADMIN) |
| PUT | `/jobs/{id}` | JD 수정 (ADMIN) |

### 2.3 면접자 업로드와 목록

| 메서드 | 경로 | 설명 |
| --- | --- | --- |
| POST | `/recruitments/{id}/uploads` | multipart `file`(xlsx). 행 단위로 처리하고 실패 행은 오류로 남긴다 (ADMIN) |
| GET | `/recruitments/{id}/uploads` | 업로드 이력 (ADMIN) |
| GET | `/uploads/{id}` | 업로드 한 건과 오류 목록 (ADMIN) |
| GET | `/uploads/template` | 샘플 엑셀 내려받기 (ADMIN) |
| GET | `/recruitments/{id}/candidates?jobCode=&applicantType=&q=&status=&type=&page=&size=` | 면접자 목록. `status`와 `type`(`InterviewType`)은 "지금 차수" 면접의 값으로 거른다. `applicantType`(`ApplicantType`)은 면접자 유형으로 거른다 |
| GET | `/candidates/{id}` | 면접자 상세 |
| GET | `/candidates/{id}/progress` | 전형 진행(면접 차수별 상태). 경력 화면의 진행 표시에 쓴다 |

```json
// UploadBatch
{ "id": 12, "fileName": "2026하반기_면접대상자.xlsx", "uploadedAt": "...", "uploadedBy": "김서연",
  "totalRows": 50, "successRows": 47, "failedRows": 3,
  "errors": [ { "rowNumber": 14, "column": "지원직무코드", "value": "XX", "message": "등록되지 않은 직무 코드입니다." } ] }
```

```json
// Candidate (목록 항목)
{ "id": 101, "applicantNo": "2026H-00014", "name": "이도윤", "track": "NEW_GRAD", "applicantType": "OPEN",
  "jobCode": "SW", "jobTitle": "SW개발", "interviewers": [ { "id": 1, "name": "김서연" } ],
  "briefingStatus": "SUCCEEDED", "currentStage": { "type": "JOB", "status": "SCHEDULED" } }
```

```json
// Candidate (상세). profile은 블라인드 항목이 이미 빠진 값이다.
{ "id": 101, "applicantNo": "...", "name": "이도윤", "track": "NEW_GRAD", "applicantType": "OPEN", "jobCode": "SW", "jobTitle": "SW개발",
  "profile": { "education": [ { "school": "...", "major": "...", "degree": "학사", "gpa": "3.9/4.5" } ],
               "courses": ["자료구조", "운영체제"], "essays": [ { "title": "지원동기", "text": "..." } ],
               "projects": [ { "title": "...", "text": "..." } ], "careers": [ { "company": "...", "role": "...", "period": "...", "text": "..." } ],
               "certificates": ["정보처리기사"], "extra": {} },
  "blindedFields": ["gender", "birthDate", "family"],
  "interviews": [ /* Interview 요약 */ ] }
```

### 2.4 면접관 매칭

| 메서드 | 경로 | 설명 |
| --- | --- | --- |
| POST | `/recruitments/{id}/assignments/auto` | JD 기반 임시 매칭 실행(면접관 `jobCodes` ↔ 면접자 `jobCode`, 부하 균등). 결과 요약 반환 (ADMIN). 면접이 없는 면접자에게는 직무(`JOB`) → 인성(`PERSONALITY`) 두 건을 만든다. 2026-11-18 회의에서 자동 매칭은 필요 없다고 해, 매칭 파일을 받는 통로가 생기면 없앤다(2.14) |
| PUT | `/interviews/{id}/interviewers` | `{ "interviewerIds": [1,2] }` 수동 지정 (ADMIN) |
| GET | `/interviewers?jobCode=` | 면접관 목록 |

### 2.5 면접

| 메서드 | 경로 | 설명 |
| --- | --- | --- |
| GET | `/interviews?mine=&date=&status=&recruitmentId=&page=&size=` | 면접 목록. `mine=true`면 내가 면접관인 것 |
| POST | `/candidates/{id}/interviews` | `{ "type", "mode", "scheduledAt", "durationMinutes" }` 면접 등록(1인당 여러 건) (ADMIN) |
| GET | `/interviews/{id}` | 상세 |
| PATCH | `/interviews/{id}` | 일정·상태 수정 |
| PUT | `/interviews/{id}/persona` | `{ "personaId": 3 }` 이 면접의 페르소나를 고른다(2.12). 배정된 면접관 또는 ADMIN. 적용되는 페르소나가 실제로 바뀌고 사전 리포트가 이미 있으면 새 페르소나로 준비된 질문을 다시 만드는 작업을 시작한다(2.6의 `target: QUESTIONS`와 같다. 요약은 그대로 둔다. 그동안 `briefingStatus`는 `PENDING` 또는 `RUNNING`. 이미 돌고 있는 브리핑 작업이 있으면 그 작업이 끝난 뒤 페르소나가 달라졌을 때 한 번 더 만든다). `personaId`가 없으면 `400 VALIDATION_FAILED`, 방이 `LIVE`·`ENDED`면 `409 PERSONA_LOCKED`, 없는 id면 `404 PERSONA_NOT_FOUND`, 쓰지 않는 페르소나면 `400 PERSONA_NOT_AVAILABLE`. 응답은 Interview |

```json
// Interview
{ "id": 501, "candidate": { "id": 101, "name": "이도윤", "applicantNo": "...", "jobTitle": "SW개발", "applicantType": "OPEN" },
  "track": "NEW_GRAD", "type": "JOB", "seq": 1, "mode": "OFFLINE", "status": "SCHEDULED",
  "scheduledAt": "...", "durationMinutes": 30,
  "interviewers": [ { "id": 1, "name": "김서연", "matchedBy": "JD" } ],
  "roomId": 9001, "roomStatus": "CREATED",
  "briefingStatus": "SUCCEEDED", "reportStatus": null, "reportBasis": null,
  "liveEnabled": false,
  "persona": { "id": 3, "name": "경험 행동형", "tone": "ok", "questionType": "행동 사례 질문", "followUpType": "빠진 단계 보완" } }
```

- `liveEnabled`: 이 면접에서 실시간 기능(녹음, 전사, 꼬리질문 제안, 면접 뒤 보고서)을 쓰는가. 트랙으로 정한다: 신입은 기본이 `false`(2026-11-18 회의. 백엔드 설정 `app.live.new-grad-enabled`), 경력은 기본이 `true`(`app.live.experienced-enabled`). 면접 방식(대면·화상)이나 면접 한 건 단위로는 나누지 않는다. `false`인 면접은 방을 열고 시작·종료할 수 있지만 입장권을 주지 않고(2.7), 종료해도 AI 평가와 보고서를 만들지 않는다.
- `persona`: 이 면접에 적용되는 페르소나의 요약. 고른 것이 없으면 기본 선택(2.12). 쓰는 페르소나가 하나도 없으면 null이다(마지막 하나는 끄거나 지울 수 없어 보통은 생기지 않는다).

### 2.6 사전 리포트(브리핑)와 질문

| 메서드 | 경로 | 설명 |
| --- | --- | --- |
| GET | `/interviews/{id}/briefing` | 사전 리포트. 없으면 `status: null` |
| POST | `/interviews/{id}/briefing/generate` | 생성·재생성. 본문(선택) `{ "target": "ALL" \| "SUMMARY" \| "QUESTIONS" }`. 없으면 `ALL`. 모르는 값이면 `400 VALIDATION_FAILED`. `202 { "jobId" }` |
| GET | `/interviews/{id}/questions` | 준비된 질문 + 면접 중 추가된 질문 |
| POST | `/interviews/{id}/questions` | `{ "text", "category" }` 수동 추가(`source: MANUAL`) |
| PATCH | `/questions/{id}` | `{ "text"?, "orderNo"?, "asked"?, "hidden"? }` |
| GET | `/interviews/{id}/question-feedback` | 준비된 질문이 도움이 됐는지에 대한 내 의견. 없으면 `overall: null`, `votes: []` |
| PUT | `/interviews/{id}/question-feedback` | `{ "overall": "GOOD" \| "SOSO" \| "BAD" \| null, "votes": [ { "questionId": 7001, "vote": "UP" \| "DOWN" } ] }` 내 의견을 통째로 바꿔 저장한다. 배정된 면접관 또는 ADMIN. 다른 면접의 질문이거나 같은 `questionId`가 두 번 오면 `400 VALIDATION_FAILED` |

```json
// Briefing
{ "status": "SUCCEEDED", "generatedAt": "...", "model": "fake-llm",
  "summary": { "headline": "임베디드 프로젝트 경험이 뚜렷한 SW 지원자",
               "keyPoints": ["..."], "strengths": ["..."], "checkPoints": ["..."],
               "timeline": [ { "period": "2024.03~2024.12", "text": "캡스톤 ..." } ],
               "checkItems": [ { "text": "유실률 개선에서 본인이 한 일", "evidenceFrom": "자기소개서", "evidence": "근거가 된 문장", "questionOrder": 1 } ] },
  "excluded": ["gender", "family"],
  "generating": null,
  "previousRoundChecks": { "seq": 1, "type": "JOB", "items": ["정합성 문제를 실제로 겪은 사례"] } }
```

- `target`(생성 요청): `ALL`은 요약과 준비된 질문을 모두 만든다. `SUMMARY`는 요약만 바꾸고 질문은 그대로 둔다. `QUESTIONS`는 준비된 질문만 바꾸고 요약과 `generatedAt`은 그대로 둔다. 질문을 바꿀 때 이미 물은 질문은 남는다.
- `generating`: 만드는 중(`status`가 `PENDING`·`RUNNING`)이면 무엇을 만드는지(`ALL`·`SUMMARY`·`QUESTIONS`), 아니면 null. 다시 만드는 동안에도 `summary`에는 예전 요약이 온다. 화면은 이 값으로 요약 쪽과 질문 쪽 가운데 어디에 "만드는 중"을 보일지 정한다.
- `summary.checkItems`(선택): 확인할 점마다 근거가 된 이력서 문장과, 그것을 확인하는 준비된 질문의 `orderNo`(`questionOrder`. 없으면 null. 준비된 질문은 `orderNo` 1부터 Agent가 준 순서대로 저장된다). Agent가 주면 그대로 전한다. 없으면 필드가 없고 화면은 `checkPoints`를 쓴다.
- `previousRoundChecks`: 같은 면접자의 바로 앞 차수(`seq`가 하나 작은) 면접에 보고서가 있으면 그 최신 보고서의 `nextRoundChecks`. 앞 차수가 없거나 취소됐거나 항목이 없으면 null. 백엔드가 채우며, 사전 리포트가 아직 없어도(`status: null`) 이 값은 온다.
- `parentQuestionId`가 있는 질문은 그 질문에서 나온 꼬리질문이다. 면접 중에 채택한 꼬리질문(category "꼬리질문")과, 면접 전에 만든 예상 꼬리질문(category "예상 꼬리질문". 실시간 기능을 쓰지 않는 면접에서 질문마다 미리 만든다. 4.1) 두 가지가 있고 둘 다 `source`는 `FOLLOW_UP`이다. 브리핑을 다시 만들어 부모 질문이 사라지면 이미 물은 예상 꼬리질문은 `parentQuestionId`가 null로 남는다.

```json
// QuestionFeedback
{ "interviewId": 501, "overall": "GOOD", "votes": [ { "questionId": 7001, "vote": "UP" } ], "updatedAt": "..." }
```

```json
// Question
{ "id": 7001, "interviewId": 501, "source": "RESUME", "category": "프로젝트", "text": "캡스톤에서 맡은 역할은?",
  "intent": "기여도 확인", "orderNo": 3, "asked": false, "askedAtSeq": null, "hidden": false, "parentQuestionId": null }
```

### 2.7 면접 방

| 메서드 | 경로 | 설명 |
| --- | --- | --- |
| POST | `/interviews/{id}/room` | 방 만들기(이미 있으면 그 방) |
| GET | `/rooms/{id}` | 방 상태 |
| POST | `/rooms/{id}/start` | `CREATED → LIVE`, 면접 `IN_PROGRESS` |
| POST | `/rooms/{id}/end` | `LIVE → ENDED`, 면접 `EVALUATING`. Agent에 마무리 요청, AI 평가와 보고서(LIVE 기반) 작업 시작. `liveEnabled: false`인 면접은 상태만 바꾸고 Agent를 부르지 않으며 AI 평가와 보고서를 만들지 않는다 |
| POST | `/rooms/{id}/ticket` | `{ "audio": true }` → 입장권. `audio: true`는 마이크를 보내는 단말(방마다 하나). 실시간 기능을 쓰지 않는 면접(`liveEnabled: false`)이면 `409 LIVE_DISABLED` |
| GET | `/rooms/{id}/utterances?afterSeq=` | 저장된 전사(새로 고침·재접속 복구용) |
| GET | `/rooms/{id}/follow-ups` | 저장된 꼬리질문 후보 |
| POST | `/follow-ups/{id}/use` | 꼬리질문 후보를 질문으로 채택(`source: FOLLOW_UP` 질문 생성) |

```json
// Ticket
{ "ticket": "<JWT, 5분>", "agentWsUrl": "ws://localhost:8000/ws/v1/rooms/9001", "expiresIn": 300 }
```

입장권 JWT(HS256, 비밀키 `ROOM_TICKET_SECRET`은 백엔드와 Agent가 공유) 클레임: `sub`(사용자 id), `name`, `roomId`, `audio`(boolean), `exp`.

```json
// Utterance
{ "seq": 12, "speaker": "CANDIDATE", "speakerMethod": "LLM", "rawText": "어 그 캡스톤에서는 제가",
  "refinedText": "캡스톤에서는 제가 펌웨어를 맡았습니다.", "startMs": 184200, "endMs": 191800,
  "matchedQuestionId": null, "source": "LIVE" }
```

### 2.8 평가와 보고서

| 메서드 | 경로 | 설명 |
| --- | --- | --- |
| GET | `/interviews/{id}/criteria` | 평가 항목(트랙·면접 유형별) |
| GET | `/interviews/{id}/my-evaluation` | 내 평가(메모 포함) |
| PUT | `/interviews/{id}/my-evaluation` | `{ "memo", "scores": [ { "criterionCode", "score", "comment" } ], "grade", "submitted" }`. 면접 중에도 자동 저장에 쓴다 |
| GET | `/interviews/{id}/ai-evaluation` | AI 참고 평가. 기본 설정에서는 ADMIN만 볼 수 있고 면접관은 `403 FORBIDDEN`이다(2026-11-18 회의: AI 점수와 등급은 HR만 본다. 백엔드 설정 `app.evaluation.ai-visible-to=ADMIN\|ALL`) |
| GET | `/interviews/{id}/report` | 최신 보고서 |
| GET | `/interviews/{id}/report/versions` | 버전 목록(LIVE 초안 → REFINED 보정본) |
| POST | `/interviews/{id}/report/regenerate` | `202 { "jobId" }`. 실시간 기능을 쓰지 않는 면접(`liveEnabled: false`)이면 `409 LIVE_DISABLED` |
| GET | `/ai-jobs/{jobId}` | AI 작업 상태 |
| GET | `/interviews/{id}/jobs` | 이 면접의 작업들 |

```json
// AiEvaluation
{ "status": "SUCCEEDED", "model": "fake-llm", "generatedAt": "...",
  "scores": [ { "criterionCode": "PROBLEM_SOLVING", "criterionName": "문제 해결", "score": 4, "maxScore": 5,
                "rationale": "...", "evidenceSeqs": [12, 18] } ],
  "overallComment": "..." }
```

```json
// Report
{ "version": 2, "basis": "REFINED", "detail": "BRIEF", "status": "SUCCEEDED", "generatedAt": "...", "model": "fake-llm",
  "content": { /* 4.3의 ReportContent */ } }
```

```json
// Job
{ "id": 3301, "type": "REPORT", "status": "RUNNING", "interviewId": 501,
  "createdAt": "...", "startedAt": "...", "finishedAt": null, "errorCode": null, "errorMessage": null }
```

### 2.9 그 밖

| 메서드 | 경로 | 설명 |
| --- | --- | --- |
| GET | `/dashboard/summary?recruitmentId=` | 오늘 면접, 진행 중인 방, 평가 대기, 보고서 대기 수와 목록 |
| GET | `/question-bank?jobCode=&category=&q=` | 질문 은행 |
| POST | `/question-bank` | `{ "jobCode", "interviewType", "category", "text", "sampleAnswer"? }` (ADMIN) |
| POST | `/question-bank/from-question/{questionId}` | 면접에서 쓴 질문(2.6의 Question)을 은행에 담는다. 본문 `{ "text"?, "category"? }`(비우면 그 질문의 글·분류). 직무는 면접자의 지원 직무, 유형은 그 면접의 유형. 같은 직무에 같은 글이 있으면 새로 만들지 않고 그 항목을 돌려준다. 그 면접에 배정된 면접관과 ADMIN |
| DELETE | `/question-bank/{id}` | (ADMIN) |
| GET | `/health` | `{ "status": "UP", "agent": "UP" }` (인증 없음) |

### 2.10 응답 모양 보충

위 표에서 모양을 적지 않은 응답이다.

| 항목 | 모양 |
| --- | --- |
| `GET /dashboard/summary` | `{ date, todayCount, liveRoomCount, pendingEvaluationCount, pendingReportCount, todayInterviews[], liveRooms[], pendingEvaluations[], pendingReports[] }`. 목록 항목은 Interview, 각각 최대 100건. ADMIN은 전체, 면접관은 자기 면접 |
| `POST /recruitments/{id}/assignments/auto` | `{ candidateCount, createdInterviewCount, assignedInterviewCount, unassignedInterviewCount, briefingJobCount, unassigned[{ interviewId, candidateId, candidateName, jobCode, type }] }` |
| `GET /candidates/{id}/progress` | `{ candidateId, currentStage{ type, status }, items[{ interviewId, seq, type, mode, status, scheduledAt, reportStatus, current }] }` |
| Candidate 상세의 `interviews[]` | Interview 전체(2.5의 모양) |
| `GET /rooms/{id}`, 방 생성·시작·종료 응답 | `{ id, interviewId, status, createdAt, startedAt, endedAt, lastSeq, refined }` |
| `GET /rooms/{id}/follow-ups` 항목 | `{ id, clientId, basedOnSeq, text, rationale, used, questionId, createdAt }`. `clientId`는 WebSocket `followup.suggested`의 `items[].id`와 같다. `POST /follow-ups/{id}/use`의 `{id}`는 숫자 `id` |
| `GET /interviews/{id}/criteria` 항목 | `{ code, name, description, maxScore }` |
| `GET /interviews/{id}/my-evaluation` | `{ interviewId, memo, scores[{ criterionCode, score, comment }], grade, submitted, updatedAt, submittedAt }`. 없으면 빈 값 |
| `PUT /interviews/{id}/my-evaluation` | null인 필드는 바꾸지 않는다(일부만 보내도 된다). `grade`는 자유 문자열(20자) |
| `PATCH /interviews/{id}` 본문 | `{ scheduledAt?, durationMinutes?, mode?, status? }`. `WAITING`인 면접에 일정을 넣으면 `SCHEDULED` |
| `GET /interviews/{id}/report` (없음) | 모든 필드 null, `status`만 가장 최근 보고서 작업의 상태(없으면 null) |
| `GET /interviews/{id}/ai-evaluation` (없음) | `status`는 가장 최근 작업의 상태(없으면 null), `scores`는 빈 배열 |
| `GET /interviews/{id}/report/versions` | 최신 버전이 먼저. 항목은 Report 전체 |
| UploadBatch `errors[]` | 항목에 `code`(오류 코드)가 더 있다. 이력 목록에서는 `errors`가 빈 배열이고 한 건 조회에서 채워진다 |
| `GET /uploads/template` | 가상 50행 샘플. `?empty=true`면 열 이름만 |
| 면접자 목록의 `status`, `interviewers`, `briefingStatus`, `currentStage` | "지금 차수" 면접의 것. 지금 차수 = 끝나지 않은(DONE·CANCELED 아닌) 첫 면접. 남은 면접이 없으면 마지막으로 완료된(DONE) 면접. 취소된 면접은 세지 않으며, 모두 취소됐으면 지금 차수가 없다(`currentStage`는 null) |
| Interview의 `reportStatus` | 가장 최근 보고서 작업의 상태 |
| 생성 응답의 HTTP 코드 | 202로 적힌 것 외에는 200. 삭제는 204 |
| Agent 콜백(5장)의 응답 | utterances·follow-ups `{ saved }`, refined-transcript `{ saved, jobId }`, events `{ ok }` |
| 추가 오류 코드 | `CONFLICT`(409, 같은 것을 동시에 저장해 겹쳤을 때. 다시 보내면 된다), `ROOM_NOT_LIVE`, `ROOM_ALREADY_ENDED`, `INTERVIEW_CANCELED`, `JOB_ALREADY_EXISTS`, `FILE_UNREADABLE`, `SSO_NOT_IMPLEMENTED`(501) |

권한: 조회는 로그인한 사용자 모두(AI 참고 평가만 예외다. 2.8). 면접 단위의 쓰기(방, 평가, 질문, 브리핑 생성, 보고서 재생성, 면접 수정)는 배정된 면접관 또는 ADMIN. 면접은 배정된 면접관이 모두 평가를 제출하면 `DONE`이 된다.

### 2.11 관리자 집계 (ADMIN)

읽기 전용 집계다. 세 엔드포인트 모두 `recruitmentId`가 필수이고 ADMIN만 부를 수 있다. 비율은 0~1, 분모가 0이면 `null`. 평균·표준편차는 소수 둘째 자리까지.

| 메서드 | 경로 | 설명 |
| --- | --- | --- |
| GET | `/admin/operations?recruitmentId=&date=` | 당일 운영 현황판. `date`(YYYY-MM-DD)를 생략하면 오늘 |
| GET | `/admin/quality?recruitmentId=` | AI 품질 점검: AI 점수와 면접관 점수의 차이, 꼬리질문 채택률, 화자 판정, 질문 매칭, 보고서 소요 시간 |
| GET | `/admin/interviewer-stats?recruitmentId=` | 면접관 편차: 면접관별 점수 분포와 평균의 차이 |

```json
// GET /admin/operations
{ "date": "2026-11-13", "generatedAt": "...",
  "agent": { "status": "UP", "rooms": 3,
             "providers": [ { "role": "stt.live", "health": "OK", "waiting": 0 } ] },
  "summary": { "total": 40, "waiting": 0, "scheduled": 20, "live": 5, "evaluating": 3, "done": 12, "attention": 2 },
  "items": [ {
      "interview": { /* 2.5의 Interview */ },
      "startedAt": "...", "endedAt": null,
      "elapsedMinutes": 12,        // 방을 시작한 뒤 지난 시간(LIVE). 끝났으면 진행한 시간
      "lateMinutes": 0,            // 예정 시각보다 늦은 시간. 아직 시작 전이면 지금까지 늦은 시간
      "overtimeMinutes": 0,        // 예정 길이를 넘긴 시간
      "utteranceCount": 31, "lastUtteranceAt": "...",
      "silentMinutes": 0,          // LIVE일 때 마지막 전사(없으면 시작) 뒤 지난 시간
      "audioConnected": true,      // Agent가 아는 마이크 연결 상태. Agent가 그 방을 모르면 null
      "queueDepth": 0, "droppedChunks": 0,
      "alerts": ["OVERTIME"] } ] }
```

`alerts` 값(기준은 백엔드 설정 `app.operations.*`):

| 값 | 뜻 | 기본 기준 |
| --- | --- | --- |
| `NOT_STARTED` | 예정 시각이 지났는데 시작하지 않음 | 5분 |
| `OVERTIME` | 예정 길이를 넘겨 진행 중 | 5분 |
| `NO_AUDIO` | 진행 중인데 마이크 단말이 붙어 있지 않음 | Agent 기준 |
| `SILENT` | 진행 중인데 전사가 한동안 없음(마이크·STT 문제 가능성) | 3분 |
| `STT_BACKLOG` | 전사 대기가 밀리거나 건너뛴 구간이 있음 | 대기 5 이상 또는 건너뜀 1 이상 |
| `JOB_FAILED` | 이 면접의 가장 최근 AI 평가·보고서 작업이 실패 | - |
| `AGENT_DOWN` | Agent에 연결할 수 없음(진행 중인 방에만 붙는다) | - |

값이 없을 때: `elapsedMinutes`는 시작 전이면 null, `lateMinutes`·`overtimeMinutes`·`silentMinutes`·`queueDepth`·`droppedChunks`는 해당 없으면 0. Agent가 DOWN이면 `agent.rooms`는 null, `providers`는 빈 배열. 늦게 시작한 면접은 `lateMinutes`로만 알 수 있고 alert는 붙지 않는다(이미 시작했으므로). 전사 시각은 백엔드가 저장한 시각 기준이다.

`summary.attention`은 `alerts`가 하나라도 있는 면접 수다. `items`는 `alerts`가 있는 것 먼저, 그다음 예정 시각 순. Agent가 여러 대면 `agent`와 방별 연결 정보는 백엔드가 물어본 한 대의 것이라, 다른 대가 맡은 방은 `audioConnected: null`로 온다.

```json
// GET /admin/quality
{ "generatedAt": "...", "endedInterviewCount": 42,
  "scoreGap": {                       // AI 점수와 면접관 점수(제출된 평가의 평균). 면접 × 평가 항목 단위로 비교
    "comparedCount": 120,
    "meanDiff": 0.21,                 // AI - 면접관. 양수면 AI가 후하다
    "meanAbsDiff": 0.64,
    "withinOneRate": 0.91,            // 차이가 1점 이내인 비율
    "byCriterion": [ { "criterionCode": "PROBLEM_SOLVING", "criterionName": "문제 해결", "comparedCount": 30,
                       "aiMean": 3.8, "interviewerMean": 3.6, "meanDiff": 0.2, "meanAbsDiff": 0.6 } ] },
  "aiCoverage": { "expected": 168, "scored": 150, "rate": 0.89 },   // AI가 근거를 찾아 점수를 낸 항목의 비율
  "followUps": { "suggested": 310, "used": 58, "adoptionRate": 0.19, "roomCount": 40 },
  "speaker": { "utteranceCount": 2400,
               "byMethod": { "MANUAL": 35, "QUESTION_MATCH": 210, "RULE": 1900, "LLM": 240, "CHANNEL": 0, "NONE": 15 },
               "manualRate": 0.01,    // 사람이 화자를 지정하거나 고친 비율
               "unknownRate": 0.01 }, // 화자를 정하지 못한 비율
  "questions": { "prepared": 400, "asked": 260, "askedRate": 0.65, "autoMatched": 90, "autoMatchedRate": 0.35,
                 "bySource": [ { "source": "JD", "prepared": 120, "asked": 66, "askedRate": 0.55 } ] },  // 출처별 사용률
  "reports": { "liveCount": 42, "refinedCount": 40,
               "liveSecondsMedian": 38, "liveSecondsMax": 95,        // 방 종료 → 초안 보고서
               "refinedSecondsMedian": 240, "refinedSecondsMax": 610 }, // 방 종료 → 보정본 보고서
  "jobs": [ { "type": "REPORT", "succeeded": 82, "failed": 1 } ] }
```

- `questions.autoMatchedRate`의 분모는 `asked`다(물은 질문 가운데 자동으로 인식된 비율).
- `questions.bySource`는 준비된 질문의 출처(`JD`, `RESUME`, `BANK`)마다 한 항목이고 이 순서로 항상 세 개가 온다. 그 출처의 질문이 없으면 수는 0, `askedRate`는 null. 세 항목의 `prepared`·`asked` 합은 위의 `prepared`·`asked`와 같다.
- `speaker`는 지금 저장된 전사(보정본이 있으면 보정본) 기준이다.

```json
// GET /admin/interviewer-stats
{ "generatedAt": "...",
  "overall": { "evaluationCount": 80, "meanScore": 3.62, "stdDev": 0.71 },   // 제출된 평가의 항목 점수 전체
  "items": [ {
      "interviewer": { "id": 2, "name": "박준호", "department": "SW개발1팀" },
      "assignedCount": 14, "submittedCount": 12, "pendingCount": 2,   // pending = 면접은 끝났는데 미제출
      "meanScore": 3.9, "stdDev": 0.5,
      "deviationFromOverall": 0.28,     // meanScore - overall.meanScore
      "deviationFromPeers": 0.35,       // 같은 면접을 본 다른 면접관들의 평균과의 차이의 평균. 비교할 면접이 없으면 null
      "peerComparedCount": 10,
      "scoreDistribution": { "1": 0, "2": 3, "3": 10, "4": 25, "5": 10 },
      "gradeDistribution": { "A": 4, "B": 6, "C": 2 },
      "byCriterion": [ { "criterionCode": "PROBLEM_SOLVING", "criterionName": "문제 해결", "meanScore": 4.0 } ] } ] }
```

제출된(`submitted: true`) 평가만 집계한다. `items`는 `submittedCount`가 많은 순. 점수가 없는 면접관도 배정이 있으면 포함한다(평균은 `null`).

### 2.12 면접 페르소나

면접관이 면접 전에 고르는 진행 방식이다. 페르소나는 준비된 질문과 꼬리질문의 표현만 바꾼다. 평가 항목과 금지 질문 검사는 모든 페르소나에서 같다.

| 메서드 | 경로 | 설명 |
| --- | --- | --- |
| GET | `/personas` | 전체 목록(쓰지 않는 것 포함), 만든 순서 |
| POST | `/admin/personas` | `{ "name", "description"?, "questionType"?, "followUpType"?, "fit"?, "guard"?, "tone"? }` 새 페르소나. 이름만 필수다. `enabled: true`, `recommended: false`, `custom: true`로 만든다 (ADMIN) |
| PATCH | `/admin/personas/{id}` | `{ "name"?, "description"?, "questionType"?, "followUpType"?, "fit"?, "guard"?, "tone"?, "recommended"?, "enabled"? }` 보낸 것만 바꾼다 (ADMIN) |
| DELETE | `/admin/personas/{id}` | 직접 만든 것(`custom: true`)만 지울 수 있다 (ADMIN) |
| PUT | `/interviews/{id}/persona` | 면접에 페르소나 고르기(2.5) |

```json
// Persona
{ "id": 3, "name": "경험 행동형", "description": "상황, 과제, 행동, 결과 순서로 실제 사례를 끌어냅니다.",
  "questionType": "행동 사례 질문", "followUpType": "빠진 단계 보완",
  "fit": "본인 역할과 실행의 구체성을 확인할 때", "guard": "가정이 아니라 실제로 있었던 일만 묻습니다.",
  "tone": "ok", "recommended": true, "enabled": true, "custom": false }
```

- `tone`은 화면의 표시 색 이름이다: `brand`, `ok`, `warn`, `bad`, `neutral`(기본).
- `recommended: true`로 바꾸면 `enabled`도 `true`가 되고, `enabled: false`로 바꾸면 `recommended`도 `false`가 된다.
- 기본 선택: 추천이면서 쓰는 페르소나 가운데 만든 순서가 가장 앞선 것. 추천이 없으면 쓰는 것 가운데 가장 앞선 것.
- 면접에 고른 페르소나가 나중에 꺼지거나 지워지면 그 면접은 기본 선택을 따른다. 방이 `LIVE`·`ENDED`인 면접은 고른 것이 꺼졌어도 그대로 보여 준다(지워졌으면 기본 선택). 고른 것이 없는 면접은 방 상태와 상관없이 그때의 기본 선택을 보여 준다.
- 기본 페르소나 다섯 가지(기술 심층형, 압박 검증형, 경험 행동형, 표준 구조화형, 편안한 대화형)는 표가 비어 있을 때 백엔드가 넣는다.
- 오류: `PERSONA_NOT_FOUND`(404), `PERSONA_NAME_REQUIRED`(400), `PERSONA_NAME_TAKEN`(409), `PERSONA_LAST_ONE`(409, 쓰는 페르소나가 하나뿐일 때 끄거나 지우려 함), `PERSONA_BUILT_IN`(409, 기본 페르소나를 지우려 함), `VALIDATION_FAILED`(400, 모르는 `tone`, `recommended: true`와 `enabled: false`를 함께 보냄). 면접에 고를 때의 오류(`PERSONA_LOCKED`, `PERSONA_NOT_AVAILABLE`)는 2.5.

### 2.13 시스템 상태

| 메서드 | 경로 | 설명 |
| --- | --- | --- |
| GET | `/system/status` | 서비스 연결 상태, 지금 요청하면 기다리는 시간, AI 작업 대기열, 일별 면접 세션. 로그인한 사용자 모두 |

```json
{ "checkedAt": "...",
  "services": [ { "key": "LLM", "name": "LLM", "detail": "질문 · 꼬리질문 · 보고서", "status": "DEGRADED", "note": "응답이 평소보다 느립니다." } ],
  "waits": [ { "key": "BRIEFING", "label": "사전 리포트와 질문 만들기", "seconds": 45, "usual": 30 } ],
  "queue": [ { "key": "BRIEFING", "label": "사전 리포트와 질문", "waiting": 3, "running": 2 } ],
  "dailySessions": [ { "date": "2026-11-18", "count": 5 } ] }
```

- `services[].key`: `BACKEND`, `DB`, `AGENT`, `STT`, `LLM`. `status`는 `ServiceStatus`. `STT`와 `LLM`은 Agent `/health` 응답의 `sttStatus`·`llmStatus`를 따르고, 그 값이 없으면 `AGENT`의 상태를 따른다.
- `waits`: AI 작업 종류(`JobType`)마다, 최근에 성공한 작업이 접수부터 끝까지 걸린 시간의 평균(초. 대기열에서 기다린 시간 포함). `seconds`는 가장 최근 5건, `usual`은 가장 최근 50건. 성공한 작업이 없는 종류는 빠진다.
- `queue`: AI 작업 종류마다 `PENDING`(`waiting`)과 `RUNNING`(`running`) 수.
- `dailySessions`: 오늘을 포함한 최근 7일에 시작한 면접 방의 수(날짜 오름차순, 채용 구분 없이 전체). 0건인 날도 넣어 항상 7개다. 마지막이 오늘이다.
- `DB`가 `DOWN`이면 `waits`·`queue`·`dailySessions`는 빈 목록이다.

### 2.14 아직 명세에 없는 화면 시안

프런트엔드의 모의 서버에만 있는 것이다. 만들기로 정해지면 이 문서에 먼저 넣는다.

- 관리 > AI 모델(작업별 모델 보기와 바꾸기): Agent가 실행 중에 모델을 바꾸는 기능이 먼저 필요하다.
- 관리 > 등록의 "매칭 파일 올리기"와 "채용 시스템에서 불러오기": 매칭 파일의 형식과 채용 시스템의 읽기 전용 DB 테이블을 받은 뒤 정한다. 그때까지 2.4의 임시 자동 매칭이 남아 있다.

## 3. 프론트 ↔ Agent WebSocket (`/ws/v1/rooms/{roomId}`)

방마다 여러 단말이 붙을 수 있다(면접관 여러 명의 노트북). 마이크를 보내는 단말은 방에 하나(`audio: true` 입장권)이고, 나머지는 듣기만 한다. 모든 서버 → 클라이언트 이벤트는 방의 모든 단말에 간다(서버가 여러 대여도 Redis로 중계).

### 3.1 클라이언트 → 서버

| 형식 | 내용 |
| --- | --- |
| 텍스트(JSON) | `{ "type": "auth", "ticket": "<JWT>" }` 연결 후 5초 안에 첫 메시지로 보낸다 |
| 바이너리 | 오디오 프레임. **PCM 16비트 리틀엔디언, 모노, 16kHz.** 프레임 길이는 자유(권장 100ms = 3200바이트). `audio: true` 단말만 |
| 텍스트 | `{ "type": "role", "role": "INTERVIEWER" \| "CANDIDATE" \| "AUTO" }` 지금부터의 말을 누구 것으로 볼지. `AUTO`면 자동 판정으로 돌아간다 |
| 텍스트 | `{ "type": "question.asked", "questionId": 7001 }` 면접관이 화면에서 "이 질문 했음"을 누름 |
| 텍스트 | `{ "type": "question.added", "questionId": 7010 }` 면접 중에 질문을 더했음(직접 추가, 꼬리질문 채택). Agent가 질문 목록을 다시 읽어 이 질문도 말로 인식한다 |
| 텍스트 | `{ "type": "followup.request" }` 지금까지의 대화로 꼬리질문을 바로 요청 |
| 텍스트 | `{ "type": "utterance.fix", "seq": 12, "speaker": "CANDIDATE" }` 화자를 사람이 고침 |
| 텍스트 | `{ "type": "ping" }` |

### 3.2 서버 → 클라이언트

```json
{ "type": "ready", "roomId": 9001, "audio": true, "sttModel": "whisper-large-v3", "llmModel": "...", "lastSeq": 0 }
{ "type": "transcript.partial", "seq": 13, "text": "그때 가장 어려웠던 건" }
{ "type": "transcript.final", "seq": 13, "speaker": "CANDIDATE", "speakerMethod": "LLM",
  "rawText": "...", "refinedText": "...", "startMs": 201000, "endMs": 214500 }
{ "type": "transcript.updated", "seq": 12, "speaker": "CANDIDATE", "speakerMethod": "MANUAL" }
{ "type": "question.matched", "seq": 14, "questionId": 7001, "similarity": 0.83 }
{ "type": "followup.suggested", "basedOnSeq": 13, "items": [ { "id": "f-13-1", "text": "...", "rationale": "..." } ] }
{ "type": "followup.matched", "seq": 15, "id": "f-13-1", "similarity": 0.81 }
{ "type": "status", "stt": "OK", "llm": "OK", "queueDepth": 0, "audioConnected": true }
{ "type": "error", "code": "STT_FAILED", "message": "...", "retryable": true }
{ "type": "pong" }
```

- `transcript.partial`은 다듬기 전의 임시 글자다. 같은 `seq`의 `transcript.final`이 오면 바꿔 그린다.
- `seq`는 방 안에서 1부터 늘어난다. 재접속하면 `ready.lastSeq`와 백엔드의 `/rooms/{id}/utterances?afterSeq=`로 빈 구간을 채운다.
- 오류 코드: `TICKET_INVALID`, `TICKET_EXPIRED`, `AUDIO_ALREADY_CONNECTED`, `ROOM_NOT_LIVE`, `STT_FAILED`, `LLM_FAILED`, `BACKEND_UNAVAILABLE`, `OVERLOADED`.
- 닫힘 코드: 4401(인증 실패), 4409(마이크 단말 중복), 4429(인스턴스가 받는 방 수 초과), 1000(정상. 방이 마무리(finalize)되면 Agent가 모든 단말을 1000으로 닫는다).
- `status`의 `stt`·`llm` 값: `OK` | `DEGRADED`(직전 호출 실패) | `DOWN`(연속 실패). `queueDepth`는 그 방에서 아직 끝나지 않은 발화 조각 수.
- `OVERLOADED` 오류는 방의 큐가 밀려 청크를 건너뛸 때 온다(연결은 유지된다). 건너뛴 구간은 사후 STT가 채운다.
- `followup.suggested`의 `items[].id`는 `f-<기준 seq>-<번호>` 형식이고, 백엔드 follow-ups의 `clientId`와 같다.
- `question.matched`의 `questionId`는 준비된 질문(2.6의 Question)의 id다. 질문 은행과의 유사도는 화자 판정에만 쓰이고 이 이벤트로는 오지 않는다.
- `followup.matched`는 면접관이 제안된 꼬리질문을 누르지 않고 (비슷하게) 말로 물었을 때 온다. `id`는 `followup.suggested`의 `items[].id`, `seq`는 그 말의 발화 번호다. 한 후보에 한 번만 온다. 한 말이 준비된 질문과 꼬리질문 후보 모두와 기준 이상으로 비슷하면 더 비슷한 쪽의 이벤트 하나만 온다(같으면 `question.matched`). 받은 프론트(마이크를 보내는 단말)는 누른 것과 같이 `POST /follow-ups/{id}/use`로 질문 목록에 올리고 "물었음"으로 표시한다.

## 4. 백엔드 → Agent (`/internal/v1`, `X-Internal-Key`)

모두 동기 호출이고 상태를 남기지 않는다. 백엔드는 트랙별 제한 시간으로 부른다(신입 보고서 120초, 경력 보고서 3600초까지 설정 가능).

| 메서드 | 경로 | 설명 |
| --- | --- | --- |
| GET | `/health` (접두사 없음) | `{ "status": "UP", "llm": "fake", "stt": "fake" }`. 선택 항목 `llmStatus`·`sttStatus`(`ServiceStatus`)가 있으면 백엔드의 시스템 상태(2.13)가 그 값을 쓴다(Agent에 아직 반영하지 않았다) |
| POST | `/internal/v1/briefings` | 사전 리포트와 질문 생성 |
| POST | `/internal/v1/evaluations` | AI 참고 평가 |
| POST | `/internal/v1/reports` | 면접 후 보고서 |
| POST | `/internal/v1/rooms/{roomId}/finalize` | 방 마무리(남은 음성 처리, 사후 STT 예약). `202` |
| POST | `/internal/v1/blind/check` | `{ "texts": [] }` → `{ clean, rulesVersion, results[{ index, clean, violations[{ topic, label, matched, ruleType }] }] }` (검수·테스트용) |
| GET | `/internal/v1/stats` | 운영·부하 테스트용: 방 수, 큐 깊이, provider 호출 수 |

### 4.1 `POST /internal/v1/briefings`

```json
// 요청
{ "track": "NEW_GRAD", "interviewType": "JOB", "jobTitle": "SW개발", "jdText": "...",
  "candidate": { "profile": { /* 2.3의 profile, 블라인드 제외본 */ } },
  "questionBank": [ { "id": 31, "category": "CS기초", "text": "..." } ],
  "questionCount": { "jd": 4, "resume": 6 },
  "applicantType": "OPEN",
  "persona": { "name": "경험 행동형", "description": "...", "questionType": "행동 사례 질문", "followUpType": "빠진 단계 보완", "guard": "..." },
  "predictedFollowUps": 3,
  "parts": ["QUESTIONS"] }
// 응답
{ "summary": { "headline": "...", "keyPoints": [], "strengths": [], "checkPoints": [], "timeline": [] },
  "questions": [ { "source": "RESUME", "category": "프로젝트", "text": "...", "intent": "...", "followUps": ["예상 꼬리질문"] } ],
  "excluded": ["family"], "model": "..." }
```

- `applicantType`, `persona`, `predictedFollowUps`는 선택 항목이다(없으면 지금까지와 같다). `applicantType`은 면접자 유형, `persona`는 이 면접에 적용할 페르소나다. Agent는 둘을 질문의 표현과 내용에 반영한다.
- `predictedFollowUps`: 질문마다 미리 만들 예상 꼬리질문의 수. 백엔드는 실시간 기능을 쓰지 않는 면접(`liveEnabled: false`)에서 3을 보내고, 그 밖에는 보내지 않는다. Agent는 그 수만큼 `questions[].followUps`에 글을 넣는다. 백엔드는 이것을 그 질문을 부모로 하는 `FOLLOW_UP` 질문으로 저장한다.
- `parts`(선택): 이번에 필요한 부분. `["SUMMARY"]` 또는 `["QUESTIONS"]`. 없으면 둘 다 만든다. 백엔드는 2.6의 `target`이 `SUMMARY`·`QUESTIONS`일 때만 보낸다. Agent는 필요 없는 부분을 만들지 않아도 된다(그 부분은 비워서 돌려준다). 둘 다 돌려줘도 백엔드는 요청한 부분만 저장한다.
- 응답의 `summary.checkItems`(선택)는 2.6의 모양이다.
- **Agent에 아직 반영하지 않았다(2026-11-18).** Agent는 모르는 요청 항목을 무시하므로 지금은 이 세 항목이 결과에 영향을 주지 않고, `followUps`와 `checkItems`도 오지 않는다.

### 4.2 `POST /internal/v1/evaluations`

```json
// 요청
{ "track": "NEW_GRAD", "interviewType": "JOB", "jobTitle": "...", "jdText": "...",
  "criteria": [ { "code": "PROBLEM_SOLVING", "name": "문제 해결", "description": "...", "maxScore": 5 } ],
  "transcript": [ { "seq": 1, "speaker": "INTERVIEWER", "text": "..." } ],
  "briefingSummary": { } }
// 응답
{ "scores": [ { "criterionCode": "PROBLEM_SOLVING", "score": 4, "rationale": "...", "evidenceSeqs": [12] } ],
  "overallComment": "...", "model": "..." }
```

근거 발화가 없는 평가 항목은 `scores`에서 빠지고, 어떤 항목을 뺐는지는 `overallComment`에 적힌다. 받는 쪽은 `scores`에 모든 항목이 있다고 가정하지 않는다.

### 4.3 `POST /internal/v1/reports`

```json
// 요청
{ "track": "EXPERIENCED", "detail": "DETAILED", "basis": "REFINED", "interviewType": "JOB", "jobTitle": "...", "jdText": "...",
  "transcript": [ ], "briefingSummary": { }, "aiEvaluation": { "scores": [], "overallComment": "" },
  "previousRounds": [ { "type": "JOB", "headline": "...", "checkPoints": [] } ] }
// 응답
{ "content": { /* ReportContent */ }, "model": "..." }
```

```json
// ReportContent
{ "headline": "한 줄 총평",
  "overallComment": "간단한 코멘트 (BRIEF는 3~5문장)",
  "strengths": ["..."], "concerns": ["..."],
  "qaHighlights": [ { "question": "...", "answerSummary": "...", "seqs": [12, 13] } ],
  // 아래는 DETAILED에서만 채운다. BRIEF에서는 빈 배열
  "competencies": [ { "name": "...", "assessment": "...", "evidence": ["..."] } ],
  "careerChecks": [ { "claim": "이력서의 주장", "finding": "면접에서 확인된 내용" } ],
  "nextRoundChecks": ["다음 차수에서 확인할 점"],
  "risks": ["..."] }
```

### 4.4 `POST /internal/v1/rooms/{roomId}/finalize`

```json
// 요청
{ "postStt": true }
// 응답 202
{ "flushed": true, "postSttScheduled": true, "audioRetention": "MEMORY_ONLY" }
```

`finalize`는 남은 음성의 처리와 저장을 끝낸 뒤 응답한다(백엔드가 응답 직후 초안 기준 평가를 시작하기 때문). Agent는 메모리(또는 설정된 저장소)에 모아 둔 방 전체 음성으로 사후 STT를 돌리고, 끝나면 5.3의 콜백을 부른 뒤 음성을 버린다(`audio.retention` 설정이 `MEMORY_ONLY`일 때).

## 5. Agent → 백엔드 (`/internal/v1`, `X-Internal-Key`)

| 메서드 | 경로 | 설명 |
| --- | --- | --- |
| GET | `/internal/v1/rooms/{roomId}/context` | 방을 열 때 한 번 읽는다 |
| POST | `/internal/v1/rooms/{roomId}/utterances` | 확정 전사 저장(묶음). `(roomId, seq)`가 같으면 덮어쓴다 |
| POST | `/internal/v1/rooms/{roomId}/follow-ups` | 꼬리질문 후보 저장 |
| PUT | `/internal/v1/rooms/{roomId}/refined-transcript` | 사후 STT 보정 전사 전체. `seq`는 1부터 다시 매긴다(실시간 전사의 seq와 다를 수 있다). 받으면 백엔드가 전사를 통째로 바꾸고, 보정 전사로 AI 평가를 다시 한 뒤 `REFINED` 보고서를 만든다 |
| POST | `/internal/v1/rooms/{roomId}/events` | `{ "type": "POST_STT_FAILED" \| "AUDIO_DROPPED" \| "QUESTION_ASKED", "message", "data" }` |

```json
// GET context 응답
{ "roomId": 9001, "interviewId": 501, "status": "LIVE", "track": "NEW_GRAD", "interviewType": "JOB", "mode": "OFFLINE",
  "jobTitle": "SW개발", "jdText": "...",
  "candidateBrief": "블라인드 처리된 지원자 요약 텍스트 (사전 리포트 headline + keyPoints)",
  "questions": [ { "id": 7001, "source": "RESUME", "category": "프로젝트", "text": "..." } ],
  "questionBank": [ { "id": 31, "category": "CS기초", "text": "..." } ],
  "persona": { "name": "경험 행동형", "description": "...", "questionType": "행동 사례 질문", "followUpType": "빠진 단계 보완", "guard": "..." } }
```

`persona`(선택)는 이 면접에 적용되는 페르소나다. Agent는 꼬리질문의 표현에 반영한다(Agent에 아직 반영하지 않았다).

```json
// POST utterances 요청
{ "items": [ { "seq": 12, "speaker": "CANDIDATE", "speakerMethod": "LLM", "rawText": "...", "refinedText": "...",
               "startMs": 184200, "endMs": 191800, "matchedQuestionId": null } ] }
// POST follow-ups 요청
{ "basedOnSeq": 13, "items": [ { "clientId": "f-13-1", "text": "...", "rationale": "..." } ] }
// PUT refined-transcript 요청
{ "sttModel": "whisper-large-v3", "items": [ { "seq": 1, "speaker": "INTERVIEWER", "speakerMethod": "QUESTION_MATCH",
               "rawText": "...", "refinedText": "...", "startMs": 0, "endMs": 5200, "matchedQuestionId": 7001 } ] }
```

## 6. 흐름 요약

### 면접 전

1. ADMIN이 엑셀 업로드 → 백엔드가 행 단위로 면접자 저장, 실패 행은 오류 목록.
2. 자동 매칭 실행 → 면접(`Interview`, 직무 → 인성)과 면접관 배정 생성.
3. 면접마다 브리핑 작업 → 백엔드가 Agent `/briefings` 호출 → 요약과 질문 저장.

### 면접 중

0. 실시간 기능을 쓰지 않는 면접(`liveEnabled: false`, 신입 대면)은 아래 1~4를 하지 않는다. 방을 열어 준비된 질문과 예상 꼬리질문을 보며 진행하고, 메모와 평가만 저장한다.
1. 면접관이 방 입장 → `POST /rooms/{id}/ticket` → Agent WebSocket 연결, `auth`.
2. `POST /rooms/{id}/start`. 마이크 단말이 PCM을 보낸다.
3. Agent: 말소리 구간으로 자름 → Whisper → LLM 다듬기 → 화자 판정 → `transcript.final`. 면접관 말이면 준비된 질문·제안한 꼬리질문과 유사도 비교 → `question.matched` 또는 `followup.matched`. 지원자 답이 끝나면 꼬리질문 생성 → `followup.suggested`.
4. Agent는 확정 전사와 꼬리질문 후보를 백엔드에 저장(5장).
5. 면접관 메모는 프론트가 `PUT /my-evaluation`으로 자동 저장.

### 면접 후

1. `POST /rooms/{id}/end` → 백엔드가 Agent `finalize` 호출 → AI 평가 작업 → 보고서 작업(`LIVE`). `liveEnabled: false`인 면접은 상태만 `EVALUATING`으로 바뀐다.
2. Agent가 사후 STT를 끝내면 `PUT refined-transcript` → 백엔드가 전사를 바꾸고, AI 평가를 다시 한 뒤 `REFINED` 보고서를 새 버전으로 올린다. 화면은 "보정본으로 갱신됨"을 알린다. 초안 작업이 보정본보다 늦게 끝나면 그 초안은 저장하지 않는다(최신 버전이 초안으로 돌아가지 않게).
3. 경력(`DETAILED`)은 같은 흐름에서 상세 보고서를 만들며, 제한 시간이 길다.

## 7. 에이전트 관리 (제안. 새 목업 v2 기준, 세 레포 합의 전)

아직 세 레포가 합의하지 않은 제안이다. 화면의 모의 서버(`interview-frontend` 의 `src/mocks/server.js`)와 같은 모양으로 백엔드(`agentconfig` 패키지)에 먼저 만들었다. 합의하면서 바뀔 수 있다.

- **에이전트 = 면접 종류 하나.** 구분(`track`) → 유형(`applicantType`) → 면접 종류 여러 개. 면접 종류마다 질문 유형, 질문 생성 설정, 꼬리 질문 추천, 리포트 작성 설정을 가진다.
- 유형은 정해진 일곱 가지다: 신입 `OPEN` 공채 · `INTERN` 인턴 · `SCHOLARSHIP` 장학생, 경력 `PHD` 신입박사 · `CAREER` 기업경력 · `CAREER_PHD` 기업경력+박사 · `CAREER_MASTER` 기업경력+석사. 유형마다 면접 종류 둘(`PERSONALITY` 인성 면접, `JOB` 직무 면접)로 시작한다. 질문 유형은 빈 채로 시작한다.
- 경로의 기준은 `/api/v1`. **모두 ADMIN 만** 쓴다(아니면 `403 FORBIDDEN`). 없는 에이전트는 `404 AGENT_NOT_FOUND`.
- 이 절의 입력 오류 코드는 `VALIDATION` 이다(다른 절의 `VALIDATION_FAILED` 와 다르다. 합의할 때 하나로 맞춘다).
- 글 칸은 앞뒤 공백을 떼고 저장한다. 비어 있는 글은 응답에서 `""` 이다.

### 7.1 경로

| 메서드 | 경로 | 요청 | 응답 |
| --- | --- | --- | --- |
| GET | `/agents` | | `{ items: [Agent] }` 구분(신입 → 경력), 유형, 유형 안의 순서대로 |
| GET | `/agents/{id}` | | `Agent` |
| POST | `/agents` | `{ track, applicantType, name, code, liveEnabled, copyFrom }` | `Agent`(사용 여부 N) |
| PATCH | `/agents/{id}` | `{ name, code, liveEnabled, enabled }` 가운데 보낸 것만 | `Agent` |
| DELETE | `/agents/{id}` | | `{ "ok": true }` |
| GET | `/agents/{id}/question-types` | | `QuestionPrep` |
| PUT | `/agents/{id}/question-ban` | `{ ban }` | `QuestionPrep` |
| PUT | `/agents/{id}/question-setting` | `{ maxQuestions, maxFollowUps, personaId }` | `QuestionPrep` |
| POST | `/agents/{id}/question-types` | `QuestionTypeInput` | `QuestionType`(우선순위 맨 아래) |
| PUT | `/agents/{id}/question-types/{questionTypeId}` | `QuestionTypeInput` | `QuestionType` |
| DELETE | `/agents/{id}/question-types/{questionTypeId}` | | `204` |
| POST | `/agents/{id}/question-types/order` | `{ ids: [전체를 새 순서로] }` | `QuestionPrep` |
| GET | `/agents/{id}/follow-up` | | `FollowUpSetting` |
| GET | `/agents/{id}/follow-up/default` | | `{ prompt, count, usePersonaTone, ban }` |
| PUT | `/agents/{id}/follow-up` | `{ prompt, count, usePersonaTone, ban }` | `FollowUpSetting` |
| POST | `/agents/{id}/follow-up/test` | `{ answer, setting: { prompt, count, usePersonaTone, ban } }` | `{ items: ["꼬리 질문 글"] }` |
| GET | `/agents/{id}/report` | | `ReportSetting` |
| GET | `/agents/{id}/report/default` | | `{ items, include, prompt }` |
| PUT | `/agents/{id}/report` | `{ items: [{ name, description }], include, prompt }` | `ReportSetting` |

### 7.2 응답 모양

```json
// Agent
{ "id": 9, "track": "EXPERIENCED", "applicantType": "CAREER", "interviewType": "PERSONALITY", "name": "인성 면접", "order": 1,
  "liveEnabled": true, "enabled": true, "everUsed": true,
  "questionTypes": [ { "id": 41, "name": "지원 동기와 기대", "enabled": true } ],
  "maxQuestions": 5, "maxFollowUps": 2, "followUpCount": 2, "reportItemCount": 3,
  "use": { "applicants": 0, "interviews": 0, "bank": 0, "any": false }, "last": false }

// QuestionPrep
{ "ban": "", "banAt": null, "banBy": null,
  "items": [ QuestionType ],
  "setting": { "maxQuestions": 5, "maxFollowUps": 2, "personaId": null, "personaOff": false, "savedAt": null, "savedBy": null },
  "limits": { "maxQuestions": { "min": 1, "max": 10 }, "maxFollowUps": { "min": 0, "max": 4 } } }

// QuestionType
{ "id": 41, "name": "...", "description": "...", "criteria": "...", "conditionMode": "AND",
  "conditions": [ { "source": "지원자 정보의 키", "fields": ["항목의 키"], "condition": "조건 글" } ],
  "examples": "", "fallback": "", "ban": "", "enabled": true, "updatedAt": "2026-11-28T10:00:00+09:00", "updatedBy": "관리자 이름" }

// FollowUpSetting
{ "prompt": "...", "count": 2, "usePersonaTone": true, "ban": "", "updatedAt": null, "updatedBy": null }

// ReportSetting
{ "items": [ { "name": "직무 역량", "description": "..." } ],
  "include": { "good": true, "bad": true, "quote": true, "unknown": false },
  "prompt": "...", "updatedAt": null, "updatedBy": null }
```

- `Agent.interviewType` 은 면접 종류 코드, `name` 은 화면에 보이는 이름, `order` 는 유형 안의 순서다. `questionTypes` 는 우선순위 순이다.
- `Agent.followUpCount` 는 면접 중 한 번에 추천하는 꼬리 질문 수(`FollowUpSetting.count`), `reportItemCount` 는 리포트 항목 수다.
- `Agent.use` 는 이 면접 종류가 쓰인 곳이다: 이 면접 종류로 질문을 만든 지원자 수, 면접 일정 수, 질문 은행의 질문 수. **지금 백엔드는 모두 0 으로 준다**(지원자 · 면접 일정을 면접 종류에 잇는 저장과 질문 은행의 에이전트 연결이 아직 없다). `last` 는 유형의 마지막 면접 종류인가.
- `QuestionPrep.items` 의 순서가 우선순위다. `limits` 는 화면이 질문 수의 범위를 읽는 곳이다(백엔드 설정 `app.agent-config.*`).
- `setting.personaOff` 는 정해 둔 기본 페르소나가 지워졌거나 꺼져 있어 쓰이지 않는다는 뜻이고, 그때 `personaId` 는 `null` 이다.
- 저장한 적 없는 꼬리 질문 추천 · 리포트 작성 설정은 기본값이고 `updatedAt` · `updatedBy` 가 `null` 이다. `.../default` 의 응답에는 그 두 값이 없다.
- `updatedBy` · `banBy` · `savedBy` 는 저장한 사람의 이름이다.

### 7.3 규칙과 오류

**면접 종류 추가 (`POST /agents`)**

- `copyFrom` 은 `{ agentId, parts }` 또는 `null`. `parts` 는 `"QUESTION"`(질문 유형 · 질문 생성 설정 · 공통 금지 질문), `"FOLLOW_UP"`, `"REPORT"` 가운데 고른 것이고, 보내지 않으면 셋 다다. 복사한 질문 유형(대상 조건 포함)과 설정은 새 `id` 를 받는다. 저장한 적 없는 설정을 복사하면 그 기본값이 복사된다.
- `liveEnabled` 를 보내지 않으면 복사 원본의 값, 복사하지 않으면 `false`.
- 신입의 코드는 시스템이 `KIND{id}` 로 붙인다(보낸 `code` 는 쓰지 않는다). 경력은 `code` 가 필수이고 대문자로 바꿔 저장한다.
- 검사 순서와 오류:

| 상태 | code | 메시지 |
| --- | --- | --- |
| 400 | `VALIDATION` | 구분과 유형을 확인해 주세요. |
| 400 | `VALIDATION` | 면접 종류 코드를 적어 주세요. (경력인데 `code` 가 빔) |
| 400 | `VALIDATION` | 면접 종류 이름을 적어 주세요. |
| 400 | `VALIDATION` | 면접 종류 이름은 20자까지 쓸 수 있습니다. |
| 409 | `AGENT_NAME_DUPLICATE` | 같은 유형에 같은 이름의 면접 종류가 있습니다. |
| 400 | `VALIDATION` | 면접 종류 코드는 영문 대문자 · 숫자 · _ · - 로 30자까지 적어 주세요. |
| 409 | `AGENT_CODE_DUPLICATE` | 같은 유형에 같은 코드의 면접 종류가 있습니다. |
| 404 | `AGENT_NOT_FOUND` | 에이전트를 찾을 수 없습니다. (`copyFrom.agentId`) |
| 400 | `COPY_TRACK_MISMATCH` | 신입과 경력은 참고하는 지원자 정보가 달라 서로 복사할 수 없습니다. |

**고치기 (`PATCH /agents/{id}`)**

- 보낸 것만 바꾼다. `enabled` 를 `true` 로 바꾸면 `everUsed` 가 `true` 가 되고, 다시 꺼도 `true` 로 남는다.
- 이름 · 코드의 검사는 추가와 같다(자기 자신은 빼고 본다).
- `400 VALIDATION` "신입의 면접 종류 코드는 시스템이 정합니다.", `409 AGENT_IN_USE` "이 면접 종류로 만든 질문이나 면접 일정이 있어 코드를 바꿀 수 없습니다."(쓰인 곳이 있는데 코드를 다른 값으로 바꿀 때).

**지우기 (`DELETE /agents/{id}`)**

- 면접 종류와 그 설정(질문 유형, 질문 생성 설정, 꼬리 질문 추천, 리포트 작성)을 함께 지운다.
- `409 AGENT_LAST` "유형마다 면접 종류가 하나는 있어야 합니다.", `409 AGENT_IN_USE` "이 면접 종류로 만든 질문(n명) · 면접 일정(n건) · 질문 은행의 질문(n개)이 있어 지울 수 없습니다. 대신 사용 여부를 N으로 바꿔 주세요."(0 인 것은 빼고 적는다).

**질문 준비**

- `QuestionTypeInput`: `{ name, description, criteria, conditionMode, conditions: [{ source, fields, condition }], examples, fallback, ban, enabled }`. `conditionMode` 는 `"OR"` 이 아니면 `"AND"`, `enabled` 는 `false` 가 아니면 `true`.
- 설정은 저장한 뒤에 만드는 질문부터 쓰인다. 이미 만든 질문은 바뀌지 않는다.

| 상태 | code | 메시지 |
| --- | --- | --- |
| 400 | `VALIDATION` | 질문 유형 이름, 설명, 질문 생성 기준을 채워 주세요. |
| 400 | `VALIDATION` | 대상 조건마다 지원자 정보, 항목, 조건을 채워 주세요. (조건이 없거나, 조건에 `source` · `fields` 하나 이상 · `condition` 이 빠짐) |
| 409 | `QUESTION_TYPE_EXISTS` | 같은 이름의 질문 유형이 이미 있습니다. (같은 에이전트 안에서) |
| 404 | `QUESTION_TYPE_NOT_FOUND` | 질문 유형을 찾을 수 없습니다. (다른 에이전트의 질문 유형도) |
| 400 | `VALIDATION` | 질문 유형 순서를 다시 확인해 주세요. (`ids` 에 빠지거나 남는 id) |
| 400 | `VALIDATION` | 질문은 1~10개, 예상 꼬리 질문은 0~4개 사이에서 정해 주세요. |
| 400 | `PERSONA_NOT_AVAILABLE` | 쓸 수 없는 페르소나입니다. (없거나 꺼 둔 페르소나) |

- 백엔드가 더한 검사(DB 칸의 길이): 질문 유형 이름 100자, 설명 1000자, 대상 조건의 지원자 정보 100자 · 조건 1000자, 한 조건의 항목 키를 쉼표로 이은 길이 1000자. 넘으면 `400 VALIDATION`. 항목 키에 쉼표가 있으면 대상 조건 오류로 답한다.

**꼬리 질문 추천**

- `PUT follow-up`: `prompt` 가 비면 `400 VALIDATION` "AI에게 주는 지침을 적어 주세요." `count` 는 1~3 으로 맞춘다(숫자가 아니거나 0 이면 1). `usePersonaTone` 은 `false` 가 아니면 `true`.
- 기본값: 지침 "답변에서 구체적이지 않은 부분을 찾아 사실과 본인의 역할을 확인하는 질문을 만든다.", 2개, 페르소나의 말투 반영 켬, 금지 질문은 경력만 "전 직장의 영업 비밀에 해당하는 내용은 묻지 않는다."
- `POST follow-up/test`: 저장하기 전의 값(`setting`)으로 꼬리 질문을 만들어 본다. 저장하지 않는다. `setting.count` 는 1~3 으로 맞추고, 응답의 글은 그 수까지다.
  - `409 LIVE_DISABLED` "면접 AI를 쓰지 않는 에이전트는 실시간 꼬리 질문이 없어 테스트할 수 없습니다.", `400 VALIDATION` "샘플 답변을 적어 주세요.", Agent 호출 실패는 `502`(`AGENT_UNAVAILABLE`, `MODEL_FAILED`).
  - 글은 Agent 가 만든다: 백엔드 → Agent `POST /internal/v1/follow-ups/test` (`X-Internal-Key`). 지원자 정보는 보내지 않는다.

```json
// POST /internal/v1/follow-ups/test 요청
{ "answer": "샘플 답변", "prompt": "지침", "count": 2, "ban": "", "track": "EXPERIENCED", "interviewTypeName": "직무 면접" }
// 응답
{ "items": ["꼬리 질문 글"] }
```

**리포트 작성**

- `PUT report` 의 검사 순서:

| 상태 | code | 메시지 |
| --- | --- | --- |
| 400 | `VALIDATION` | 리포트 항목의 이름을 채워 주세요. (항목이 없거나 이름이 빈 항목이 있음) |
| 409 | `REPORT_ITEM_EXISTS` | 같은 이름의 리포트 항목이 있습니다. |
| 400 | `VALIDATION` | 리포트 항목마다 정리할 내용을 하나 이상 골라 주세요. (`include` 가 모두 `false`) |
| 400 | `VALIDATION` | 리포트 작성 지침을 적어 주세요. |

- 저장하면 리포트 항목이 통째로 바뀐다. 순서가 리포트에 나오는 순서다. 백엔드가 더한 검사: 항목 이름 100자, 기준 1000자.
- 기본값: `include` 는 `good` · `bad` · `quote` 켬, `unknown` 끔. 지침 "점수나 등급은 매기지 않는다. 리포트 항목마다 잘 드러난 부분과 미흡했던 부분을 서술하고 근거가 된 답변을 인용한다. 합격 여부 판단은 쓰지 않는다." 리포트 항목은 면접 종류 코드가 `JOB` 이면 직무 역량 · 문제 해결 · 협업과 소통, 그 밖의 경력은 협업과 소통 · 이직 동기 · 조직 적응, 그 밖의 신입은 협업과 소통 · 태도와 책임감 · 가치관.

## 8. 사용자와 권한 · 내 메모 (제안. 새 목업 v2 기준, 세 레포 합의 전)

아직 세 레포가 합의하지 않은 제안이다. 화면의 모의 서버(`interview-frontend` 의 `src/mocks/server.js`)와 같은 모양으로 백엔드(`user` · `memo` 패키지)에 먼저 만들었다. 합의하면서 바뀔 수 있다.

- 경로의 기준은 `/api/v1`. 날짜는 `YYYY-MM-DD`, "오늘"은 서버의 업무 시간대(`app.time-zone`, 기본 Asia/Seoul)의 날짜다.
- 역할은 둘이다: `ADMIN`(관리자), `INTERVIEWER`(면접위원). 한 사람은 역할을 하나만 가진다.

### 8.1 경로

| 메서드 | 경로 | 요청 | 응답 |
| --- | --- | --- | --- |
| GET | `/admin/users` | | `{ items: [User] }` 관리자 먼저, 그 안에서는 이름 순(한글). 읽기 전에 면접위원 권한을 다시 맞춘다. **ADMIN** |
| GET | `/admin/users/lookup?employeeNo=` | | `{ employeeNo, name, department }` 인사 정보에서 찾은 한 사람. **ADMIN** |
| POST | `/admin/users` | `{ employeeNo, role }` (`role` 은 `ADMIN` 만) | `User`. 관리자 추가. **ADMIN** |
| PATCH | `/admin/users/{id}` | `{ role }` | `User`. 역할 바꾸기. **ADMIN** |
| GET | `/interviews/{id}/my-memo` | | `{ memo, savedAt }` 저장한 적이 없으면 `{ "memo": "", "savedAt": null }` |
| PUT | `/interviews/{id}/my-memo` | `{ memo }` | `{ memo, savedAt }` 저장한 값 |

- `/admin/users…` 는 관리자가 아니면 `403 FORBIDDEN`.
- 2.1 인증의 응답에 필드를 **더했다**(기존 필드는 그대로): 로그인 · 토큰 갱신 응답의 `user` 와 `GET /me` 에 `roleAt`, `roleBy`, `grant`.

### 8.2 응답 모양

```json
// User (사용자 목록의 한 줄, 추가 · 역할 바꾸기의 응답)
{
  "id": 2, "employeeNo": "E1002", "name": "박준호", "department": "SW개발1팀", "role": "INTERVIEWER", "jobCodes": ["SW", "AI"],
  "roleAt": "2026-11-27T10:00:00+09:00",   // 역할을 정한 때. 처음부터 있던 사용자는 null
  "roleBy": "김서연",                        // 역할을 정한 사람의 이름. 없으면 null
  "grant": Grant,                           // 면접위원 권한. 관리자는 null
  "me": false                               // 지금 로그인한 본인인가. 목록 · 추가 · 역할 바꾸기의 응답에만 있다(로그인 응답과 /me 에는 없다)
}

// Grant (면접위원 권한)
{
  "newGradLast": "2026-12-01",      // 신입 면접 가운데 마지막 면접일. 없으면 null
  "experiencedLast": "2026-12-03",  // 경력 면접 가운데 마지막 면접일. 없으면 null
  "lastDate": "2026-12-03",         // 둘 가운데 늦은 날
  "expiresOn": "2026-12-06",        // 만료일 = lastDate + 3일. 이날까지 쓸 수 있다
  "sources": ["NEW_GRAD", "EXPERIENCED"],   // 권한을 받은 곳(마지막 면접일이 있는 구분)
  "daysLeft": 8,                    // 오늘부터 만료일까지 남은 날. 만료일 당일이 0, 지났으면 음수
  "state": "ACTIVE"
}
// 맡은 면접이 한 번도 없었던 면접위원
{ "sources": [], "state": "NONE" }
```

| `state` | 뜻 |
| --- | --- |
| `ACTIVE` | 사용 중 |
| `SOON` | 곧 만료. 만료일까지 3일 안(`0 <= daysLeft <= 3`) |
| `REVOKED` | 회수됨. 만료일이 지남(`daysLeft < 0`) |
| `NONE` | 맡은 면접 없음. 권한을 받은 적이 없다 |

### 8.3 규칙과 오류

**면접위원 권한**

- 만료일 = 그 사람이 맡은 **마지막 면접일 + 3일**(신입 · 경력을 합쳐 가장 늦은 날). 만료일 당일까지 쓰고 그다음 날부터 `REVOKED` 다. 숫자는 백엔드 설정(`app.grant.days`, `app.grant.soon-days`)이다.
- 권한은 사용자 목록을 읽을 때와 로그인(토큰 갱신 포함)할 때 면접 일정으로 다시 맞춰 저장한다. 일정이 바뀌면 만료일도 바뀐다(면접이 늘면 늘고 당겨지면 준다). 면접에서 모두 빠진 사람은 앞서 받은 만료일을 그대로 둔다.
- 상태는 저장하지 않고 읽을 때 오늘 날짜로 계산한다.
- 관리자는 이 규칙을 받지 않는다(`grant: null`). 면접위원을 관리자로 바꾸면 기한이 없어지고, 관리자를 면접위원으로 바꾸면 저장된 권한으로 다시 본다(받은 적이 없으면 `NONE`).
- **지금 마지막 면접일을 읽는 곳**: 백엔드에 있는 면접(2.5)의 일정 시각(`scheduledAt`)과 배정된 면접위원이다. 구분은 면접의 `track`, 취소된(`CANCELED`) 면접과 일정이 없는 면접은 세지 않는다. 새 목업의 신입 평가위원조 · 경력 면접 일정은 아직 백엔드에 저장하지 않으므로, 생기면 읽는 곳을 더한다(`user.GrantSource`). 일정에만 있는 사람을 사용자로 저절로 더하는 것도 그때 만든다.

**로그인 막기** (`POST /auth/dev-login`, `GET /auth/sso/login`, `POST /auth/refresh`. 면접위원만)

| 상태 | code | 메시지 |
| --- | --- | --- |
| 403 | `GRANT_EXPIRED` | 면접위원 권한이 11.18 (수)에 끝났습니다. 관리자에게 문의해 주세요. (만료일을 `MM.DD (요일)` 로 적는다) |
| 403 | `GRANT_NONE` | 맡은 면접이 없어 면접위원 권한이 없습니다. 면접 일정에 들어가면 권한이 생깁니다. |

- 백엔드 설정 `app.grant.enforce-on-login=false` 로 끌 수 있다.

**인사 정보 찾기 · 관리자 추가** (사번은 앞뒤 공백을 떼고 대문자로 본다. 검사 순서대로)

| 상태 | code | 메시지 |
| --- | --- | --- |
| 409 | `USER_EXISTS` | 이미 등록된 사용자입니다. |
| 404 | `HR_NOT_FOUND` | 인사 정보에서 찾을 수 없는 사번입니다. |
| 400 | `ROLE_INVALID` | 면접위원은 면접 일정이 들어오면 저절로 추가됩니다. 여기서는 관리자만 추가합니다. (추가만. `role` 이 `ADMIN` 이 아님) |

- 이름과 부서는 인사 정보에서 가져온다. 인사 정보 연동 방식은 정해지지 않았고, 지금은 지어낸 견본 네 명(`E1010`~`E1013`)만 찾는다(`app.hr.mode=fake`).
- 추가한 사람의 `roleAt` · `roleBy` 는 지금 · 추가한 관리자의 이름이다.

**역할 바꾸기** (검사 순서대로)

| 상태 | code | 메시지 |
| --- | --- | --- |
| 404 | `USER_NOT_FOUND` | 사용자를 찾을 수 없습니다. |
| 400 | `ROLE_INVALID` | 역할을 골라 주세요. (`ADMIN`, `INTERVIEWER` 가 아님) |
| 409 | `SELF_ROLE` | 내 역할은 스스로 바꿀 수 없습니다. 다른 관리자에게 요청해 주세요. |
| 409 | `LAST_ADMIN` | 관리자가 한 명은 있어야 합니다. (하나 남은 관리자를 면접위원으로 바꿀 때) |

- 바꾸면 `roleAt` · `roleBy` 가 지금 · 바꾼 관리자의 이름이 된다. 바꾼 역할은 그 사용자가 다음에 토큰을 받을 때(로그인 · 토큰 갱신)부터 적용된다.

**내 메모**

- 면접 한 건에 면접위원마다 하나다. 적은 사람만 읽고 쓴다(다른 면접위원 · 관리자가 남의 메모를 읽는 경로는 없다).
- 내가 배정된 면접이 아니면 `404 MY_INTERVIEW_NOT_FOUND` "내가 면접위원인 면접이 아닙니다." 없는 면접도, 배정되지 않은 관리자도 같다.
- 4,000자까지다. 넘는 부분은 잘라서 저장한다(오류가 아니다. 백엔드 설정 `app.memo.max-length`). 앞뒤 공백은 떼지 않는다. `memo` 를 보내지 않으면 빈 메모로 저장한다.

## 9. 기존 API에 더한 값 (제안. 새 목업 v2 기준, 세 레포 합의 전)

- 새 목업 화면이 **이미 있는 API**에서 읽는 값 가운데 백엔드가 주지 않던 것을 더했다. 모두 **추가**다: 기존 필드 · 경로 · 열거형은 그대로이고, 새 값을 읽지 않는 쪽은 영향을 받지 않는다.
- 예외는 9.2 하나다. 면접 시작(`POST /rooms/{id}/start`)에 오류가 하나 늘었다(설정으로 끌 수 있다).
- 세 레포가 합의하면 해당 절(2.6 · 2.7 · 2.9 · 4.1 · 5)로 옮긴다.

### 9.1 방을 끝낸 사람 `endedBy` (2.7 방)

- `Room` 응답(`POST /interviews/{id}/room`, `GET /rooms/{id}`, `POST /rooms/{id}/start`, `POST /rooms/{id}/end`)에 `endedBy`: 면접을 끝낸 사용자의 이름. 끝나지 않았으면 `null`.
- `POST /rooms/{id}/end` 를 부른 사용자를 저장한다. 이 값이 생기기 전에 끝난 방과 끝낸 사용자를 찾을 수 없는 방도 `null`.

```json
{ "id": 21, "interviewId": 301, "status": "ENDED", "createdAt": "...", "startedAt": "...", "endedAt": "...",
  "endedBy": "가상이름", "lastSeq": 42, "refined": false }
```

### 9.2 면접일에만 시작 `INTERVIEW_NOT_TODAY` (2.7 방)

`POST /rooms/{id}/start` 의 검사 순서:

| 상태 | code | 메시지 |
| --- | --- | --- |
| 409 | `ROOM_ALREADY_LIVE` | 이미 진행 중인 방입니다. (기존) |
| 409 | `ROOM_ALREADY_ENDED` | 이미 종료된 방입니다. (기존) |
| 409 | `INTERVIEW_NOT_TODAY` | 면접일에만 면접을 시작할 수 있습니다. (추가) |

- 면접일 = 그 면접의 일정(`scheduledAt`)의 날짜. 한국 시간의 오늘과 날짜만 견준다(시각은 보지 않는다).
- 일정이 없는 면접(`scheduledAt: null`)은 면접일이 오늘이 아닌 것으로 본다(409).
- 방을 만들고 읽는 것, 입장권, 종료는 날짜를 보지 않는다.
- 백엔드 설정 `app.room.start-only-on-interview-day=false` 로 끌 수 있다(기본 `true`).

### 9.3 꼬리 질문의 출처 `origin` (2.7 방, 5 Agent → 백엔드)

- `FollowUp` 응답(`GET /rooms/{id}/follow-ups`)에 `origin`: `PREPARED`(질문을 만들 때 미리 붙여 둔 예상 꼬리 질문) | `ANSWER`(지원자의 답변을 듣고 만든 것).
- Agent 가 저장을 부탁할 때(`POST /internal/v1/rooms/{roomId}/follow-ups`) 항목마다 `origin` 을 보낼 수 있다. 보내지 않으면 `ANSWER` 로 저장한다. 두 값이 아니면 400.
- 이 값이 생기기 전에 저장된 꼬리 질문은 응답에서 `ANSWER` 로 준다.

```json
{ "basedOnSeq": 12, "items": [ { "clientId": "f-12-1", "text": "...", "rationale": "...", "origin": "PREPARED" } ] }
```

### 9.4 질문의 `fallback` · `expected` (2.6 질문, 4.1 사전 리포트)

- `Question` 응답에 두 값을 더했다.
  - `fallback`(boolean): 대체 질문인가. AI가 질문을 만들지 못해 질문 유형에 적어 둔 대체 질문을 넣은 것. 기본 `false`.
  - `expected`(boolean): 예상 꼬리 질문인가. 질문을 만들 때 미리 붙여 둔 꼬리 질문(`source: FOLLOW_UP`, `category: "예상 꼬리질문"`)이면 `true`. 저장하지 않고 응답을 만들 때 계산한다.
- Agent 의 사전 리포트 응답(4.1)의 `questions[]` 항목에 `fallback`(boolean)이 오면 그 질문에 저장한다. 없으면 `false`.
- 면접 중에 채택한 꼬리 질문, 직접 더한 질문, 이 값이 생기기 전에 저장된 질문은 `fallback: false`.

### 9.5 질문 은행과 에이전트 연결 `agentId` (2.9 질문 은행, 7 에이전트 관리)

- 질문 은행의 질문에 `agentId`(에이전트 = 7장의 면접 종류의 `id`. 없으면 `null`)를 더했다. 응답에 함께 온다.
- `GET /question-bank?agentId=`: 그 에이전트에 달린 질문만. 기존 `jobCode`, `category`, `q` 와 함께 쓸 수 있다.
- `POST /question-bank` 에 `agentId` 를 **보내면** 아래 순서로 검사하고, `interviewType` 은 보낸 값이 아니라 그 에이전트의 면접 종류 코드로 채운다(코드가 `JOB` · `PERSONALITY` 가 아니면 `null`).

| 상태 | code | 메시지 |
| --- | --- | --- |
| 400 | `BANK_AGENT` | 에이전트를 골라 주세요. (없는 에이전트) |
| 400 | `BANK_AGENT_OFF` | 면접 AI를 쓰는 에이전트만 고를 수 있습니다. (사용 여부나 면접 AI 사용 여부가 꺼져 있음) |
| 400 | `BANK_TEXT` | 질문을 적어 주세요. (`text` 가 비어 있음) |

- `agentId` 를 **보내지 않으면** 예전 그대로다(보낸 `interviewType` 을 넣고, `text` 가 비면 400 `VALIDATION_FAILED`). 면접에서 쓴 질문을 담는 것(`POST /question-bank/from-question/{questionId}`)도 그대로이고 `agentId` 는 `null` 이다.
- 에이전트의 `use.bank`(7.2)가 그 에이전트에 달린 질문 수가 된다. 질문이 달린 에이전트는 지우기(`DELETE /agents/{id}`)와 코드 바꾸기(`PATCH /agents/{id}` 의 `code`)가 409 `AGENT_IN_USE` 다. `use.applicants` · `use.interviews` 는 아직 0 이다.

### 9.6 방 정보(context)의 꼬리 질문 설정 `followUp` (5 Agent → 백엔드)

- `GET /internal/v1/rooms/{roomId}/context` 응답에 `followUp` 을 더했다: 그 면접에 맞는 에이전트(면접 종류)의 꼬리 질문 추천 설정(7장의 `GET /agents/{id}/follow-up`). 저장한 적이 없으면 그 기본값이다. 맞는 에이전트가 없으면 `null`.

```json
"followUp": { "prompt": "AI에게 주는 지침", "count": 2, "ban": "금지 질문" }
```

- 에이전트 찾기: 면접의 `track` + 지원자의 유형(`applicantType` 의 이름을 유형 코드로) + 면접의 종류(`interviewType` 의 이름을 면접 종류 코드로). 에이전트의 사용 여부 · 면접 AI 사용 여부는 여기서 보지 않는다.
- `null` 이 되는 경우: 지원자의 유형을 모를 때(`applicantType: null`), 유형이 그 `track` 의 것이 아닐 때, 그 유형에 `JOB` · `PERSONALITY` 코드의 면접 종류가 없을 때.
- 유형 코드 `CAREER_PHD`(기업경력+박사)는 지금의 `ApplicantType` 에 없어서 이 유형의 에이전트는 찾아지지 않는다.
- 이 응답에 지원자의 이름 · 번호 등 블라인드 항목은 더하지 않았다.
- 입장권의 `LIVE_DISABLED` 판단은 바꾸지 않았다. 지금처럼 백엔드 설정 `app.live.*`(구분별)로 정하고, 에이전트의 사용 여부 · 면접 AI 사용 여부는 보지 않는다.
