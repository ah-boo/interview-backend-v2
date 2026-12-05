# 가정으로 구현한 것과 바꿀 위치

현업·다른 팀의 답이 없어 가정으로 구현한 것들이다. 답이 오면 "바꿀 위치"를 고치고 이 표에서 지운다.

## 1. 현업에 물어야 하는 것

| # | 가정 | 바꿀 위치 |
| --- | --- | --- |
| 1 | 블라인드 항목은 성별, 생년월일, 가족사항, 사진, 주소, 출신지역, 나이. 값은 버리고 저장하지 않는다 | `excel-mapping.yml` 의 `blind: true` 항목 |
| 2 | 엑셀 컬럼은 수험번호, 성명, 지원직무코드, 지원직무명, 지원유형(선택), 최종학력, 학교명, 전공, 학점, 주요수강과목, 자기소개서1~3, 프로젝트경험, 경력사항, 자격증, 어학, 수상경력. 첫 시트, 1행이 헤더 | `excel-mapping.yml` |
| 3 | 자소서 문항 제목은 지원동기 / 직무 역량과 경험 / 입사 후 포부 | `excel-mapping.yml` 의 `title` |
| 4 | 같은 파일 안의 수험번호 중복은 뒤의 행을 오류로 본다. 이미 있는 수험번호는 갱신한다 | `CandidateImportService` |
| 5 | 직무명은 엑셀의 "지원직무명"이 아니라 등록된 직무(JD)의 제목을 쓴다 | `CandidateImportService` |
| 6 | 자동 매칭이 만드는 면접: 신입도 경력도 직무 → 인성(2026-11-18 확인). 면접관은 면접마다 2명 | `app.matching.*` (`application.yml`) |
| 7 | 매칭 기준은 면접관의 담당 직무 코드와 면접자의 직무 코드가 같은 것. 인성 면접도 같은 기준. 배정이 적은 사람부터 | `JdBasedInterviewerMatcher` (또는 새 `InterviewerMatcher`) |
| 8 | 신입은 대면 30분, 경력은 화상 60분이 기본 | `InterviewService.newInterview` |
| 9 | 평가 항목은 트랙·유형별 4개, 5점 만점. 시드는 신입 직무(문제 해결, 논리성, 직무 지식, 전달력), 경력 직무(직무 지식, 문제 해결, 전문성, 협업), 인성(트랙 공통). 등급(`grade`)은 자유 입력(20자) | `IV_EVAL_CRITERION` 데이터(시드: `LocalSeedRunner.seedCriteria`), `EvaluationService` |
| 10 | 면접은 배정된 면접관이 **모두** 평가를 제출하면 DONE. 보고서 완료 여부와는 무관 | `EvaluationService.completeIfAllSubmitted` |
| 11 | 제출한 평가도 다시 고칠 수 있다(잠그지 않는다) | `EvaluationService.saveMine` |
| 12 | 면접 단위 조회는 배정된 면접관과 ADMIN 만 한다(2026-11-29 결정. 전에는 로그인한 사용자 모두에게 열려 있었다). 면접자는 그 면접자의 면접 하나에라도 배정되면 모든 차수의 요약을 보고, 사전 리포트의 `previousRoundChecks` 는 앞 차수에 배정되지 않아도 본다 | `InterviewAccess.requireReadable`, `requireCandidateReadable` ([auth.md](auth.md) 5장) |
| 13 | 면접 등록(`POST /candidates/{id}/interviews`)은 ADMIN 만 가능(API 명세에 반영됨) | `InterviewController.create` 의 `@PreAuthorize` |
| 14 | 대시보드는 ADMIN 은 전체, 면접관은 자기 면접만 | `DashboardService` |
| 15 | 음성은 백엔드에 저장하지 않는다(전사만). 전사·보고서의 보관 기간과 삭제 절차는 없다 | 새 기능 |
| 42 | 실시간 기능 사용 여부(`liveEnabled`)는 트랙으로만 정한다(신입 끔, 경력 켬). 면접 방식(대면·화상)이나 면접 한 건 단위로는 나누지 않는다 | `app.live.*` (`LiveProperties`) |
| 43 | 면접자 유형은 트랙과 맞는지 검사하지 않는다(신입 채용에 "일반 경력"이 들어와도 그대로 저장). 엑셀의 모르는 값은 오류 없이 비워 두고, 유형 열이 없는 파일을 다시 올려도 이미 넣은 유형은 지우지 않는다 | `ApplicantType.parse`, `CandidateImportService` |
| 44 | AI 참고 평가 권한(`app.evaluation.ai-visible-to`)은 `GET /interviews/{id}/ai-evaluation` 에만 건다. 보고서 본문과 관리자 집계는 그대로다 | `AiEvaluationService.get` |
| 45 | 페르소나: 이름 중복은 앞뒤 공백을 뗀 글자가 같은 것. 질문 길이가 SHORT · MEDIUM · LONG 이 아니면 MEDIUM 으로 저장한다. 시작 전인 면접이 고른 페르소나를 지우면 그 면접은 기본 선택을 따른다. 배지 색은 코드 관리의 "배지 색" 그룹에서 사용 중인 코드다(`CodeService.enabledCodes`) | `PersonaService` |
| 46 | 페르소나를 고르지 않은 면접은 방이 LIVE·ENDED 여도 그때그때의 기본 선택을 보여 준다(시작할 때의 기본 선택을 기록해 두지 않는다) | `PersonaService.Resolver`, `InterviewPersonas` |
| 47 | 면접의 페르소나를 바꿔도 적용되는 페르소나가 그대로면(기본 선택과 같은 것을 고름) 질문을 다시 만들지 않는다. 바뀌었을 때 다시 만드는 것은 준비된 질문뿐이고 요약은 그대로 둔다(2026-11-19). 사전 리포트를 만드는 작업이 돌고 있으면 새 작업을 접수하지 않고, 그 작업이 성공으로 끝난 뒤 시작할 때의 페르소나와 지금의 페르소나가 다르면 한 번 더 만든다(실패로 끝나면 다시 만들지 않는다) | `InterviewService.setPersona`, `BriefingService.regenerateIfExists`, `BriefingService.regenerateIfPersonaChanged` |
| 48 | `previousRoundChecks` 의 "바로 앞 차수"는 차수(seq)가 정확히 하나 앞인 면접이다. 그 면접이 취소됐으면 더 앞의 차수를 찾지 않고 null | `ReportService.previousRoundChecks` |
| 49 | 질문 피드백의 `votes` 에 같은 질문이 두 번 오거나 빈(null) 항목이 오면 400. 의견을 줄 수 있는 질문의 종류는 가리지 않는다(그 면접의 질문이면 된다). 사전 리포트를 다시 만들어 사라진 질문의 의견은 조회에서 빼고 돌려준다(저장된 값은 다음 저장 때까지 그대로다) | `QuestionFeedbackService` |
| 53 | 실시간 기능을 쓰지 않는 면접(`liveEnabled: false`)의 운영 현황판 주의는 시작 지연과 시간 초과뿐이다. 가장 최근 AI 평가·보고서 작업이 실패한 것(`JOB_FAILED`)도 붙이지 않는다(그 면접은 그런 작업을 만들지 않으므로). `silentMinutes` 는 0 으로 둔다. 대시보드의 보고서 대기에도 넣지 않는다 | `OperationsService.toItem`, `DashboardService` |
| 54 | 실시간 기능을 쓰지 않는 면접의 `POST /interviews/{id}/report/regenerate` 는 `409 LIVE_DISABLED`. DB 제약(유니크 등)에 걸린 저장은 `409 CONFLICT` 로 답한다(페르소나 이름은 `PERSONA_NAME_TAKEN`). `CONFLICT` 는 아직 API 명세에 없는 코드다 | `ReportService.regenerate`, `GlobalExceptionHandler` |
| 55 | 경력 불러오기(2026-12-05. 새 구상 `docs/db-v2/20261204/experienced-db.md`): 채용 시스템의 뷰를 아직 받지 못해 가져오는 곳은 견본이고, 줄의 칸 이름도 견본의 것이다. 유형 판정에 쓰는 글자("박사" · "석사" · "석박사통합", 졸업여부 "졸업")는 뷰를 받은 뒤 맞춘다. 칸 길이보다 긴 글은 잘라 저장한다. 채용담당자의 이름은 아직 화면에 내보내지 않는다(사번만 저장) | `experienced.ExpTypes`, `ExpRows`, `FakeExperiencedSource` |
| 56 | 경력 면접 일정(2026-12-05. 새 구상 2절 6번 · 3.11 · 3.12절): 일정은 표 둘(`experienced_interview_schedule`, `_interviewer`)에 있다. 정한 것: "면접 방을 시작한 일정"은 우리 면접(`IV_INTERVIEW`)이 진행 중이거나 끝난 것으로 본다(경력의 방 표를 옮길 때 다시 맞춘다). 겹친 일정은 시작이 빠른 것(같으면 면접ID가 앞선 것)을 맞춘다. 필수 칸이 비었거나 칸보다 긴 줄, 면접ID가 겹친 줄은 받지 않고 넘긴다(수를 따로 남기지 않는다). 받은 면접위원의 이름 · 부서는 저장하지 않고, 사용자로 없는 면접위원을 더할 때만 쓴다. 면접위원의 순서는 사번 순이다(받은 순서를 둘 칸이 없다). 일정과 우리 면접을 잇는 표(`IV_EX_INTERVIEW`)는 방 · 리포트 표를 옮길 때까지 쓴다. 지원동기는 저장하고 건수만 보인다(지원자 화면 · 질문 만들기에는 아직 쓰지 않는다) | `experienced.ExpInterviewSchedules`, `ExpImporter` |
| 57 | 경력 첨부파일(2026-12-05. 새 구상 3.8절): 원본을 두는 파일 저장소는 서버의 폴더 하나(`LocalAttachmentStore`)로 가정했다. 저장소의 종류와 보관 기간은 정해지지 않았다. 원본 파일 키(`file_key`)의 모양은 견본의 것("지원자ID/순번")이고 뷰를 받은 뒤 맞춘다. 원본 받기는 가져오는 곳의 `openAttachment` 한 번이고 다시 시도는 없다(받기 실패는 화면의 다시 추출로 다시 받는다). 암호가 걸린 파일을 채용 시스템에서 바꿔도 다시 받는 길은 없다(받은 원본이 있으면 다시 받지 않는다). 다시 추출한 뒤 사전 리포트 · 질문을 저절로 다시 만드는 것은 사전 리포트 · 질문 표를 옮길 때 한다 | `experienced.ExpAttachments`, `LocalAttachmentStore`, `FakeExperiencedSource` |
| 58 | 경력 사전 리포트 · 질문 만들기(2026-12-05. 새 구상 2절 9번 · 3.13 ~ 3.17절). **정해지지 않은 것: 첨부파일에서 뽑은 글을 Agent 로 보낼지.** 지금은 보내지 않는다(글 안에 이름 · 블라인드 항목이 있을 수 있고, 가리는 일은 사내에서 먼저 만든 것을 옮겨 오기로 했다. Agent 요청 4.1 에도 실을 칸이 없다). 그래서 사전 리포트 × 첨부파일 줄은 "그때 어느 파일을 쓸 수 있었는가"만 남기고, 다시 추출로 다시 만든 사전 리포트의 내용은 지원자 정보가 같으면 앞의 것과 같을 수 있다. 정한 것: (1) 다시 추출로 다시 만드는 것의 "면접일이 지났다"는 화면의 잠금과 같이 본다(면접일이 오늘이거나 지났거나, 면접을 시작했거나, 지원자의 마지막 면접일이 지났다). (2) 맞춰진 일정이 없는 면접 종류는 `SKIPPED` 로 보이고 화면의 다시 만들기도 받지 않는다(409 `QUESTION_NO_SCHEDULE`). 앞 판에서 옮긴 질문은 일정이 없어도 그대로 보인다. (3) 스스로 만든 줄의 등록아이디는 불러오기 · 다시 추출을 누른 사람의 사번이다(멈춘 추출을 실패로 돌린 뒤에 만든 것은 `SYSTEM`). (4) 사전 리포트를 만드는 Agent 호출이 떠 있는 사이에 다시 추출이 끝나면 그 사전 리포트는 앞의 첨부파일로 만든 것으로 남고, 다음 다시 추출 · 불러오기 때 다시 만든다. (5) 기본 질문을 면접의 질문(`IV_BRIEFING` · `IV_QUESTION`)으로 옮겨 적는 것은 면접 방 · 면접 뒤의 표를 옮길 때까지다. 그때까지 기존 사전 리포트 API(2.6)나 저녁 자동 생성으로 그 면접의 질문을 다시 만들면 새 표와 달라진다. (6) 면접위원이 다시 만들 때의 이유 · 메모는 받기만 하고 두지 않는다(새 표에 칸이 없다. 신입과 같다). 앞 판에서 다시 만든 질문(`IV_MY_QSET`)은 옮기지 않고, 새 묶음이 없을 때 그대로 보인다. (7) 질문 은행은 새 만들기에서 쓰지 않는다(신입과 같다). (8) 질문 유형별 판단 결과 표는 비어 있다 | `experienced.ExpGeneration`, `ExpAutoGeneration`, `ExpQuestions`, `ExpLegacyQuestionMigration` |
| 59 | 경력 면접 중 · 뒤의 표 아홉(2026-12-05. 새 구상 2절 10번 · 3.18 ~ 3.26절). 면접 방 · 받아 적기 · 꼬리 질문 추천 · 리포트 작업 · 메일 발송은 공통 기능이 그대로 돌리고(방 번호 · 질문 번호가 숫자이고 화면 · Agent 가 그 번호를 쓴다) 경력의 표에는 옮겨 적는다. **정해지지 않은 것: 면접 방 API 를 경력의 표 위에서 바로 돌릴지**(방 · 질문 · 추천의 번호가 글자 ID 로 바뀌어 화면과 Agent 의 명세가 함께 바뀐다). 그 전까지 남는 차이: 시작한 사람 · 마이크를 맡은 사람은 비어 있다, 채택은 "눌러서"만 남는다, 물었음 표시 표는 쓰지 않는다(면접위원마다 표시하는 기능이 없다), AI 리포트는 스스로 다시 시도하지 않는다(RETRY 없음), 리포트 내용은 공통 리포트의 모양(리포트 항목마다의 잘 드러남 · 미흡 · 확인 안 됨이 아니다), 메모 화면은 아직 앞 판의 표를 읽는다. 서버가 두 대면 같은 방을 동시에 옮겨 적어 추천 줄이 겹칠 수 있다(한 대 안에서는 한 번에 하나씩 돈다) | `experienced/ExpInterviewRecords`, `ExpInterviewRecordListener` |

## 2. 다른 레포·인프라와 맞춰야 하는 것

| # | 가정 | 바꿀 위치 |
| --- | --- | --- |
| 16 | AD SSO 방식(SAML / OIDC / Kerberos)을 모른다. 처음 로그인한 사번을 자동 등록할지, 역할·담당 직무를 어디서 받을지도 미정 | `AdSsoAuthProvider`, `SsoLoginController` ([auth.md](auth.md)) |
| 17 | dev/prod 에 사용자·평가 항목·채용 같은 기준 데이터를 넣는 수단이 없다(local 시드뿐). 채용·직무·질문 은행은 API 로 넣을 수 있지만 사용자와 평가 항목은 API 가 없다 | 관리 API(API 변경) 또는 초기 데이터 SQL |
| 18 | Oracle 은 12c 이상(`fetch first` 문법). 실제 Oracle 에서 실행해 보지 못했다 | `application-dev.yml` 의 `database-platform` ([database.md](database.md)) |
| 19 | Redis 는 Sentinel 구성, refresh 토큰 저장에만 쓴다. 실제 Redis 에서 실행해 보지 못했다 | `RedisTokenStore`, `application-dev.yml` |
| 20 | 스키마 변경은 `schema.sql` 의 차이를 손으로 ALTER 문으로 옮긴다. Flyway 등은 쓰지 않는다 | [database.md](database.md) 3장 |
| 21 | 서버 재시작 때 끝나지 않은 AI 작업은 FAILED 로 바꾼다(재실행하지 않는다). 서버 이름은 호스트 이름 | `app.jobs.recovery`, `APP_INSTANCE_ID` |
| 22 | AI 작업은 실패해도 자동으로 다시 하지 않는다. 화면에서 다시 요청한다 | `AiJobRunner` |
| 23 | 방 종료 때 Agent `finalize` 가 실패해도 이미 저장된 전사로 AI 평가·보고서를 진행한다 | `AiEvaluationJobHandler` |
| 24 | `finalize` 가 응답하면 남은 음성의 전사가 이미 백엔드에 저장됐다고 본다(바로 AI 평가를 시작한다) | `AiEvaluationJobHandler` (필요하면 대기 추가) |
| 25 | 사후 STT 보정본이 오면 전사를 통째로 바꾸고(실시간 전사는 남기지 않는다) AI 평가와 보고서를 보정 전사로 다시 만든다(발화 번호가 바뀌어 근거 번호가 어긋나기 때문). 초안과 보정본 작업이 겹치면 늦게 끝난 초안 보고서는 저장하지 않는다 | `TranscriptService.replaceRefined`, `InternalRoomService.refinedTranscript` |
| 26 | 보정본이 온 뒤에 늦게 도착한 실시간 전사는 버린다 | `TranscriptService.saveLive` |
| 27 | 경력 면접자를 API 로 받는 경로는 변환(`ApiCandidateSource`)만 있고 엔드포인트가 없다 | `.opencode/skills/add-candidate-source` |
| 50 | 브리핑 요청의 `applicantType`·`persona`·`predictedFollowUps`, 방 context 의 `persona`, `/health` 의 `llmStatus`·`sttStatus` 는 API 명세에 "Agent 에 아직 반영하지 않았다"고 적혀 있다. 2026-11-30에 Agent 가 `persona` 와 `predictedFollowUps`(`questions[].followUps`)를 반영했다(사내 모델로 확인하지 못했다). 나머지(`applicantType`, 방 context 의 `persona`, `/health` 의 상태)는 백엔드가 보내고 읽을 준비만 돼 있다 | `agent/dto/AgentDtos`, `HttpAgentClient.health` |
| 51 | 시스템 상태의 `waits` 는 성공한(SUCCEEDED) 작업만, 접수(`createdAt`)부터 끝(`finishedAt`)까지의 시간으로 센다(대기열에서 기다린 시간 포함). `DB` 는 집계 쿼리가 되면 OK, 예외면 DOWN 이고 그때 `waits`·`queue`·`dailySessions` 는 빈 목록이다. 응답은 5초 동안 기억한다(`checkedAt` 이 실제로 확인한 시각). Agent 의 `/health` 결과도 `HttpAgentClient` 가 5초 동안 기억한다 | `SystemStatusService`, `HttpAgentClient.health` |
| 52 | 시스템 상태의 `detail` 글자는 DB "면접 데이터 저장소", STT "면접 중의 말을 글로 옮김"으로 뒀다(프런트엔드 모의 데이터의 "Oracle", "Whisper" 는 실제로 쓰는 제품을 백엔드가 알 수 없어 쓰지 않았다) | `SystemStatusService` |

## 3. API 명세에 모양이 없어 이 레포가 정한 것

처음 API 명세가 정하지 않아 이 레포가 정한 모양이다. **API 명세 2.10 "응답 모양 보충"에 반영됐다.** 바꿀 때는 API 변경 절차를 따른다. 다만 업로드·공통 오류 코드 가운데 `FILE_EMPTY`, `HEADER_MISSING`, `FILE_TOO_MANY_ROWS`, `FILE_TOO_LARGE`, `METHOD_NOT_ALLOWED`, `INTERNAL_ERROR`는 아직 API 명세에 없고 이 문서와 `excel-upload.md`에만 있다.

| 항목 | 정한 모양 |
| --- | --- |
| `GET /dashboard/summary` 응답 | `{ date, todayCount, liveRoomCount, pendingEvaluationCount, pendingReportCount, todayInterviews[], liveRooms[], pendingEvaluations[], pendingReports[] }`. 목록 항목은 Interview. 목록은 각각 최대 100건 |
| `POST /recruitments/{id}/assignments/auto` 응답 | `{ candidateCount, createdInterviewCount, assignedInterviewCount, unassignedInterviewCount, briefingJobCount, unassigned[{ interviewId, candidateId, candidateName, jobCode, type }] }` |
| `GET /candidates/{id}/progress` 응답 | `{ candidateId, currentStage{type,status}, items[{ interviewId, seq, type, mode, status, scheduledAt, reportStatus, current }] }` |
| `GET /rooms/{id}` 응답 | `{ id, interviewId, status, createdAt, startedAt, endedAt, lastSeq, refined }` |
| `GET /rooms/{id}/follow-ups` 항목 | `{ id, clientId, basedOnSeq, text, rationale, used, questionId, createdAt }` |
| `GET /interviews/{id}/criteria` 항목 | `{ code, name, description, maxScore }` |
| `GET /interviews/{id}/my-evaluation` 응답 | `{ interviewId, memo, scores[{criterionCode,score,comment}], grade, submitted, updatedAt, submittedAt }`. 없으면 빈 값 |
| `PUT /interviews/{id}/my-evaluation` | null 인 필드는 바꾸지 않는다(일부만 보내도 된다) |
| `PATCH /interviews/{id}` 본문 | `{ scheduledAt?, durationMinutes?, mode?, status? }`. WAITING 인 면접에 일정을 넣으면 SCHEDULED 가 된다 |
| `GET /interviews/{id}/report` (보고서 없음) | 모든 필드 null, `status` 만 가장 최근 보고서 작업의 상태(없으면 null) |
| `GET /interviews/{id}/ai-evaluation` (없음) | `status` 는 가장 최근 작업의 상태(없으면 null), `scores` 는 빈 배열 |
| `GET /interviews/{id}/report/versions` | 최신 버전이 먼저. 항목은 Report 전체(content 포함) |
| `GET /uploads/template` | 가짜 50행 샘플. `?empty=true` 면 헤더만 |
| UploadBatch 의 `errors[]` | API 명세의 필드에 `code` 를 더했다. 이력 목록(`GET /recruitments/{id}/uploads`)에서는 `errors` 가 빈 배열이다 |
| 면접자 목록의 `status`, `type` 파라미터 | "지금 차수" 면접의 `InterviewStatus`, `InterviewType` |
| 면접자 목록의 `interviewers`, `briefingStatus`, `currentStage` | "지금 차수" 면접의 것 |
| "지금 차수" | 끝나지 않은(DONE·CANCELED 아닌) 첫 면접. 모두 끝났으면 마지막으로 완료된(DONE) 면접(취소된 면접은 세지 않고, 모두 취소면 없음) |
| Interview 의 `reportStatus` | 가장 최근 보고서 작업의 상태 |
| 생성 응답의 HTTP 코드 | API 명세가 202 로 정한 것 외에는 모두 200. 삭제는 204 |
| Agent 콜백의 응답 본문 | utterances·follow-ups `{ saved }`, refined-transcript `{ saved, jobId }`, events `{ ok }` |
| 추가 오류 코드 | `ROOM_NOT_LIVE`, `ROOM_ALREADY_ENDED`, `INTERVIEW_CANCELED`, `JOB_ALREADY_EXISTS`(직무 코드 중복), `SSO_NOT_IMPLEMENTED`(501), `METHOD_NOT_ALLOWED`(405), `INTERNAL_ERROR`(500), 업로드 오류 코드([excel-upload.md](excel-upload.md)) |

## 4. API 명세에 반영된 것

- AI 작업 조회 경로는 `GET /ai-jobs/{jobId}` 다. JD 수정(`PUT /jobs/{id}`)과 `{id}` 의 뜻이 섞이지 않게 나눴다.

## 5. 관리자 집계(API 명세 2.11)에서 가정한 것

| # | 가정 | 바꿀 위치 |
| --- | --- | --- |
| 28 | 주의 기준: 시작 지연 5분, 시간 초과 5분, 무전사 3분, STT 대기 5 이상 또는 건너뜀 1 이상 | `app.operations.*` |
| 29 | Agent 가 여러 대면 `stats` 는 백엔드가 물어본 한 대의 것이다. 다른 대가 맡은 방은 `audioConnected: null` 이고 `NO_AUDIO`·`STT_BACKLOG` 가 붙지 않는다. 진행 중인데 Agent 가 모르는 방(아무도 접속하지 않은 방)도 같은 이유로 `NO_AUDIO` 를 붙이지 않는다 | `OperationsService` (Agent 쪽에서 전체 방을 모아 주는 API 가 생기면 교체) |
| 30 | `elapsedMinutes` 는 시작 전이면 null. `lateMinutes`·`overtimeMinutes`·`silentMinutes`·`queueDepth`·`droppedChunks` 는 해당 없으면 0. Agent 가 DOWN 이면 `agent.rooms` 는 null, `providers` 는 빈 배열 | `OperationsService` |
| 31 | 현황판의 `summary.live` 는 면접 상태 IN_PROGRESS 의 수. 취소된 면접은 `total` 에만 든다 | `OperationsService` |
| 32 | `endedInterviewCount` 는 방이 ENDED 인 면접 수 | `QualityService` |
| 33 | "준비된 질문"은 브리핑이 만든 질문(JD·RESUME·BANK) 가운데 숨기지 않은 것. `autoMatched` 는 물은 질문 가운데 전사의 `matchedQuestionId` 로 걸린 것. `bySource` 는 같은 집계를 출처별로 나눈 것 | `QualityService`, `QuestionRepository` |
| 34 | `followUps.roomCount` 는 꼬리질문 제안이 한 건이라도 있었던 방의 수 | `FollowUpRepository.summarizeOfRecruitment` |
| 35 | `scoreGap.byCriterion` 은 항목 코드로 묶는다(트랙·유형이 달라도 코드가 같으면 한 줄). 정렬은 코드 순 | `QualityService` |
| 36 | 보고서 소요 시간은 방 종료 → 그 면접의 첫 LIVE / 첫 REFINED 보고서. 다시 만든 보고서는 세지 않는다 | `ReportRepository.firstGeneratedOfRecruitment` |
| 37 | 면접관 편차의 대상은 배정이 있거나 제출한 평가가 있는 사용자. `assignedCount` 는 취소된 면접을 뺀다. `pendingCount` 는 EVALUATING·DONE 인 배정 가운데 미제출 | `InterviewerStatsService` |
| 38 | `deviationFromPeers` 의 "다른 면접관들의 평균"은 면접관별 그 면접 평균의 평균. `scoreDistribution` 의 키는 1~최대 점수(반올림한 정수) | `InterviewerStatsService` |
| 39 | 비율도 소수 둘째 자리로 반올림한다(API 명세의 예시와 같다). 아주 작은 비율은 0.0 으로 보일 수 있다 | `StatMath.rate` |
| 40 | 집계 성능: 채용 한 건에 면접 1,000건·발화 수만 건을 가정했다. 호출마다 다시 계산하고 캐시는 없다. 점수 비교는 평가 행(면접 수 × 면접관 수)을 메모리로 읽는다. 실제 Oracle 에서의 실행 계획은 확인하지 못했다(`IV_UTTERANCE.MATCHED_QUESTION_ID` 에는 인덱스가 없다) | 느리면 짧은 캐시 또는 집계 테이블 |
| 41 | 시드의 진행 중 면접 두 건(경력 채용)은 서버를 처음 띄운 시각 기준으로 만들어진다. 시간이 지나면 초과·무전사 시간이 계속 늘어난다 | `LocalSeedRunner` (`data/` 를 지우면 다시 만들어진다) |
| 60 | 새 구상의 2026-12-05 21:32 판(`docs/db-v2/20261204/iv-retirement.md` · `system-db.md`)에서 표 · 칸만 먼저 맞췄다: 경력 면접 키 `interview_id`(`EIV`. 일정 표의 기본 키, 자식 표 여섯이 이 키로 잇는다. 채용 시스템의 면접ID 는 기록용), `last_attempted_at`(첨부파일 · AI 리포트 · 메일), `transcript_source`(받아 적은 말. 지금은 `LIVE` 만), 코드 표 둘의 끝 다섯 칸(서버가 넣은 줄은 `SYSTEM`. 응답의 `updatedAt` · `updatedBy` 는 앞과 같이 비워서 준다), 새 표 넷(`permission` · `permission_assignment` · `question_bank` · `new_grad_question_asked_mark`. 표만 있고 쓰는 코드는 없다). **아직 하지 않은 것**: 화면 · Agent 가 쓰는 면접 번호는 여전히 옛 숫자(`IV_INTERVIEW.id`)다(API 명세를 함께 바꿔야 한다), 옛 `IV_` 표 30개 걷어내기, `last_attempted_at` 을 쓰는 가져가기 규칙, 면접 뒤 다시 받아 적기(`POST`), 코드 그룹 28개의 처음 값, 신입 시즌 마감일(마지막 면접일 다음 날 0시. API 명세 10.4 는 + 3일), 숫자 칸의 자릿수(설계 `NUMBER(1~5)`, 생성 스크립트 `number(10,0)`), `experienced_interview_utterance.raw_text` 의 NOT NULL(빈 글이 Oracle 에서 NULL 이라 비울 수 있게 두었다). 로컬 H2 파일 DB(`data/interview.mv.db`)는 기본 키가 바뀌어 지우고 다시 띄워야 한다 | `experienced/ExpInterviewSchedule`, `code/CodeGroup`, `user/Permission`, `questionbank/QuestionBankEntry`, `newgrad/NewGradQuestionAskedMark` |
