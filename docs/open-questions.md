# 가정으로 구현한 것과 바꿀 위치

현업·다른 팀의 답이 없어 가정으로 구현한 것들이다. 답이 오면 "바꿀 위치"를 고치고 이 표에서 지운다.

## 1. 현업에 물어야 하는 것

| # | 가정 | 바꿀 위치 |
| --- | --- | --- |
| 15 | 음성은 백엔드에 저장하지 않는다(전사만). 전사·보고서의 보관 기간과 삭제 절차는 없다 | 새 기능 |
| 45 | 페르소나: 이름 중복은 앞뒤 공백을 뗀 글자가 같은 것. 질문 길이가 SHORT · MEDIUM · LONG 이 아니면 MEDIUM 으로 저장한다. 배지 색은 고정 목록의 색이다(enum `BadgeColor`. 2026-12-15) | `PersonaService` |
| 55 | 경력 불러오기(2026-12-05. 새 구상 `docs/db-v2/20261204/experienced-db.md`): 채용 시스템의 뷰를 아직 받지 못해 가져오는 곳은 견본이고, 줄의 칸 이름도 견본의 것이다. 유형 판정에 쓰는 글자("박사" · "석사" · "석박사통합", 졸업여부 "졸업")는 뷰를 받은 뒤 맞춘다. 칸 길이보다 긴 글은 자르지 않고 `EXP_VALUE_TOO_LONG` 으로 불러오기를 멈춘다(2026-12-17. 앞에는 잘라 저장했다. `ExpRows.fit`). 채용담당자의 이름은 아직 화면에 내보내지 않는다(ID 만 저장). 뷰를 읽는 구현(`app.experienced.source=view`. 2026-12-09)의 뷰 이름 · 칸 이름도 지어낸 것이다: 실제 것은 설정과 조회 XML 에서 맞춘다(`docs/experienced-view.md`) | `experienced.ExpTypes`, `ExpRows`, `FakeExperiencedSource`, `ViewExperiencedSource` |
| 56 | 경력 면접 일정(2026-12-05. 새 구상 2절 6번 · 3.11 · 3.12절): 일정은 표 둘(`ITV_EXP_INTV_SCHD`, `ITV_EXP_INTV_SCHD_INTVR`)에 있다. 정한 것: "면접 방을 시작한 일정"은 그 면접의 방(`ITV_EXP_INTV_SESS`)이 진행 중이거나 끝난 것이다. 겹친 일정은 시작이 빠른 것(같으면 면접ID가 앞선 것)을 맞춘다. 다시 등록된 면접(2026-12-18 사용자 결정): 진행하지 않은(면접 방을 시작하지 않은) 일정이 다시 등록되면 바꾼다(2026-12-18): 같은 면접ID 로 면접 날짜가 바뀌어 오면 그 날짜로 고치고, 면접 시각이 지난 뒤 같은 지원자 · 같은 면접 종류의 뒤 일정이 다른 면접ID 로 오면 옛 일정을 지움 표시한다. 진행한 면접이 있으면 같은 지원자 · 같은 면접 종류로 새로 온 일정은 저장하지 않는다. "진행한 면접"은 면접 방을 시작했거나 면접위원이 한 명이라도 참석했다는 것이다. "면접 시각이 지났다"는 끝 시각(없으면 시작 시각)이 받는 때보다 앞인 것이다(날짜가 아니다. 받기가 하루 한 번이라 날짜로 보면 다음 날로 다시 잡힌 면접이 그날 낮에 열리지 않는다). 규칙으로 받지 않은 줄의 수는 남기지 않고, 받은 일정 수에도 세지 않는다. 필수 칸이 빈 줄, 면접ID가 겹친 줄은 받지 않고 넘긴다(수를 따로 남기지 않는다). 칸보다 긴 값은 자르거나 넘기지 않고 `EXP_VALUE_TOO_LONG` 으로 멈춘다(2026-12-17). 받은 면접위원의 이름 · 부서는 쓰지 않는다(사내 사람 정보 `PersonDirectory` 에서 읽는다). 면접위원의 순서는 녹스아이디 순이다(받은 순서를 둘 칸이 없다). 지원동기는 저장하고 건수만 보인다(지원자 화면 · 질문 만들기에는 아직 쓰지 않는다) | `experienced.ExpInterviewSchedules`, `ExpImporter` |
| 61 | 경력 JD 맞추기(2026-12-18): 지원자 뷰의 `dept_code` · `large_job_code` · `middle_job_code` · `small_job_code` 는 지어낸 칸 이름이다. 실제 뷰의 칸 이름, 사업부 코드가 사내 `DEPARTMENT.DEPT_CODE` 와 같은 값인지, 직무 코드가 JD 표(`ITV_EXP_JD_MST`)의 코드와 같은 체계인지 사내에서 확인한다. 코드 넷으로 JD 를 고르는 규칙은 2026-12-18 에 정했다(넷 모두 같아야 맞음, 여럿이면 수정일이 늦은 것, 없으면 JD 없이. `experienced/ExpJobDescriptions`) | `src/main/resources/recruit-view/ExperiencedViewQueryMapper.xml` 의 `applicants`, `experienced/ExpRows` |
| 62 | 경력 HR면접을 기술면접 뒤에 만들기(2026-12-21. API 명세 11.3 · 4.1). 명세에 없어 정한 것: ① 예정한 끝 시각은 일정의 끝 시각 칸, 없으면 면접일의 끝(다음 날 0시)이다(면접 길이 설정이 없다). ② 기술면접이 진행 중이면 끝 시각이 지나도 기다리고, 끝났으면 AI 리포트 작업이 끝날 때까지(성공 · 끝내 실패) 기다린다. 리포트를 만들지 않는 면접(SKIPPED)은 끝나면 바로 만든다. ③ HR면접과 기술면접의 시작 시각이 같으면 기다리지 않는다. 짝이 맞지 않은 HR 일정은 없는 것으로 본다. ④ 리포트 작업이 끝났을 때 HR면접 것이 이미 있으면 실을 리포트가 있을 때만 다시 만든다(리포트가 끝내 실패했으면 그대로 둔다). 만드는 중이면 건너뛴다(그 리포트는 다음에 다시 만들 때 실린다). 처음 리포트(받아 적은 말)와 다시 받아 적은 말의 리포트가 각각 끝날 때마다 다시 만든다. ⑤ 리포트를 다시 만드는 중이어도 앞에 만든 내용이 있으면 그것을 싣는다. ⑥ 설정을 끄면 `previousInterviews` 도 싣지 않고 화면의 `previousInterview` 도 null 이다. ⑦ 불러오는 동안 HR면접 것을 미루는 표시는 그 서버의 메모리에만 있다(서버가 여러 대면 다른 서버에서 끝난 첨부파일 추출이 일정을 받기 전에 HR면접 것을 시작할 수 있다. 그때는 기술면접의 리포트가 끝날 때 다시 만든다). ⑧ 기다리는 면접 종류는 면접 종류별 건수에서 정상(`ok`) 쪽에 들어간다 | `experienced/ExpQuestions`(`waitingFor` · `scheduledEnd`), `ExpAutoGeneration`, `ExpPreviousInterviews`, `ExpReportWork` |
| 57 | 경력 첨부파일(2026-12-05. 새 구상 3.8절): 원본을 두는 파일 저장소는 서버의 폴더 하나(`LocalAttachmentStore`)로 가정했다. 저장소의 종류와 보관 기간은 정해지지 않았다. 원본 파일 키(`file_key`)의 모양은 견본의 것("지원자ID/순번")이고 뷰를 받은 뒤 맞춘다. 원본 받기는 가져오는 곳의 `openAttachment` 한 번이고 다시 시도는 없다(받기 실패는 화면의 다시 추출로 다시 받는다). 암호가 걸린 파일을 채용 시스템에서 바꿔도 다시 받는 길은 없다(받은 원본이 있으면 다시 받지 않는다). 원본을 받는 API 의 모양(`GET` 한 번, 헤더의 키, 응답 본문 = 파일. 2026-12-09)은 지어낸 것이다: 받는 방법을 받으면 설정이나 `ExperiencedFileApiClient` 를 맞춘다(`docs/experienced-view.md` 4장) | `experienced.ExpAttachments`, `LocalAttachmentStore`, `FakeExperiencedSource`, `ExperiencedFileApiClient` |
| 58 | 경력 사전 리포트 · 질문 만들기(2026-12-05. 새 구상 2절 9번 · 3.13 ~ 3.17절). **정해지지 않은 것: 첨부파일에서 뽑은 글을 Agent 로 보낼지.** 지금은 보내지 않는다(글 안에 이름 · 블라인드 항목이 있을 수 있고, 가리는 일은 사내에서 먼저 만든 것을 옮겨 오기로 했다. Agent 요청 4.1 에도 실을 칸이 없다). 그래서 사전 리포트 × 첨부파일 줄은 "그때 어느 파일을 쓸 수 있었는가"만 남기고, 다시 추출로 다시 만든 사전 리포트의 내용은 지원자 정보가 같으면 앞의 것과 같을 수 있다. 정한 것: (1) 다시 추출로 다시 만드는 것의 "면접일이 지났다"는 화면의 잠금과 같이 본다(면접일이 오늘이거나 지났거나, 면접을 시작했거나, 지원자의 마지막 면접일이 지났다). (2) 면접 일정이 없어도 유형에 맞는 면접 종류마다 질문을 만든다(2026-12-17. `ExpAutoGeneration`. 앞에는 맞춰진 일정이 없으면 만들지 않고 다시 만들기도 409 `QUESTION_NO_SCHEDULE` 로 받지 않았다. 그 오류 코드는 없앴다). (3) 스스로 만든 줄의 등록아이디는 불러오기 · 다시 추출을 누른 사람의 녹스아이디다(멈춘 추출을 실패로 돌린 뒤에 만든 것은 `SYSTEM`). (4) 사전 리포트를 만드는 Agent 호출이 떠 있는 사이에 다시 추출이 끝나면 그 사전 리포트는 앞의 첨부파일로 만든 것으로 남고, 다음 다시 추출 · 불러오기 때 다시 만든다. (5) 면접 방은 질문 묶음 표를 바로 읽는다(지금 쓰는 기본 묶음. 2026-12-15 부터 모든 면접위원이 같고, 페르소나를 고르면 글만 바뀐다. `ExpRoomQuestions`). (6) 면접위원의 다시 만들기는 2026-12-15 에 없앴다(앞에는 이유 · 메모를 받기만 하고 두지 않았다). (7) 질문 은행은 새 만들기에서 쓰지 않는다(신입과 같다). (8) 질문 유형별 판단 결과 표는 비어 있다 | `experienced.ExpGeneration`, `ExpAutoGeneration`, `ExpQuestions` |
| 59 | 경력 면접 중 · 뒤(2026-12-06. 새 구상 2절 10 · 11번 · 3.18 ~ 3.26절, API 명세 17장): 면접 방 · 받아 적기 · 꼬리 질문 추천 · 채택 · 물었음 · AI 리포트 · 메일은 경력의 표 위에서(내 메모는 2026-12-16 에 없앴다) 바로 돈다. 정한 것: 질문 목록 · 물었음 · 채택은 면접위원마다 따로이고, 마이크 입장권을 받은 사람이 메인 면접위원이다(진행 중에는 바뀌지 않는다). Agent 가 맞춘 질문 · `QUESTION_ASKED` 는 메인 면접위원의 물었음으로만 남는다(메인이 없으면 남기지 않는다). `QUESTION_ASKED` 밖의 방 이벤트는 로그만 남긴다(표가 없다). AI 리포트는 합격 여부를 정하지 않고, AI 참고 평가(옛 기능)는 없다. 메일은 REFINED 리포트가 저장될 때마다 면접위원마다 다시 PENDING 으로 둔다(다시 만들면 다시 보낸다) | `experienced.ExpRoomService`, `ExpRoomQuestions`, `ExpRoomCallbacks`, `ExpReportWork`, `ExpMailWork` |

## 2. 다른 레포·인프라와 맞춰야 하는 것

| # | 가정 | 바꿀 위치 |
| --- | --- | --- |
| 16 | AD SSO 방식(SAML / OIDC / Kerberos)을 모른다. 처음 로그인한 사람을 자동 등록할지, 역할·담당 직무를 어디서 받을지도 미정 | `AdSsoAuthProvider`, `SsoLoginController` ([auth.md](auth.md)) |
| 17 | 사용자 표는 없다(2026-12-06). dev/prod 의 처음 관리자는 `INITIAL_ADMINS` 로 넣고, 그 뒤는 관리자 화면(`/admin/users`)과 면접 일정이 권한 줄을 만든다. 사람 정보는 사내 `USERS` · `DEPARTMENT` 표를 읽는다(2026-12-18 `user.DbPersonDirectory`. 표 정의는 사용자가 주었다). 실제 사내 표에서 읽어 보지는 못했다. 사람은 녹스아이디(`USERS.KNOX_ID`)로 찾는다(2026-12-18). 채용 시스템 뷰의 채용담당자 `recruiter_code` 는 녹스아이디로 내려온다(2026-12-19 사용자 확인). 계정은 USERS 에서 찾은 녹스아이디만 넣는다(2026-12-19. `docs/inhouse-hr-tables.md`) | `db/oracle/inhouse/hr-tables.sql`, `app.hr.mode` |
| 18 | Oracle 은 12c 이상(`fetch first` 문법). 실제 Oracle 에서 실행해 보지 못했다 | `application-dev.yml` 의 `database-platform` ([database.md](database.md)) |
| 19 | Redis 는 Sentinel 구성, refresh 토큰 저장에만 쓴다. 실제 Redis 에서 실행해 보지 못했다 | `RedisTokenStore`, `application-dev.yml` |
| 20 | 스키마가 바뀌면 사내 DB 는 통째로 다시 만든다(2026-12-15 결정. `reset-app-tables.sql` → `schema.sql` → `design-constraints.sql`. 앞에는 차이를 손으로 ALTER 문으로 옮겼다). Flyway 등은 쓰지 않는다 | [database.md](database.md) 3장 |
| 21 | 서버가 다시 떠도 따로 복구하지 않는다. 신입 · 경력의 사전 리포트 · 질문과 경력 AI 리포트 · 메일은 표의 상태로 다시 시도하고, RUNNING 인 채 정해 둔 시간(`stale-minutes`, 메일은 `app.mail.stuck-seconds`)이 지난 줄은 멈춘 것으로 본다. 고른 질문 · 예상 꼬리 질문만 다시 만들기는 예외다(2026-12-10): 고른 ID 가 그 서버의 메모리에만 있어 서버가 다시 뜨면 이어 만들지 못하고, `selected-stale-minutes`(12분) 뒤 실패로 둔다(앞의 묶음이 그대로 보인다) | `newgrad.NewGradGeneration`, `experienced.ExpGeneration`, `ExpReportWork`, `ExpMailWork` |
| 23 | 방 종료 뒤 Agent `finalize` 가 실패해도 이미 저장된 전사로 AI 리포트를 만든다 | `experienced.ExpReportWork` |
| 25 | 사후 STT 보정본이 오면 전사를 통째로 바꾸고 AI 리포트를 보정 전사로 다시 만든다(REFINED). 보정본이 온 뒤에 늦게 도착한 실시간 전사는 버린다 | `experienced.ExpRoomCallbacks` |
| 50 | 브리핑 요청의 `applicantType`·`persona`·`predictedFollowUps`, 방 context 의 `persona`, `/health` 의 `llmStatus`·`sttStatus` 는 API 명세에 "Agent 에 아직 반영하지 않았다"고 적혀 있다. 2026-11-30에 Agent 가 `persona` 와 `predictedFollowUps`(`questions[].followUps`)를 반영했다(사내 모델로 확인하지 못했다). 나머지(`applicantType`, 방 context 의 `persona`, `/health` 의 상태)도 2026-12-06 에 Agent 가 반영했다(가짜 모델로만 확인). 같은 날 백엔드는 `applicantType` 을 유형 코드 그대로 보내고(전에는 옛 enum 에 없는 `CAREER_PHD` 가 빠졌다) 유형 이름 `applicantTypeName`(enum `ApplicantType` 의 이름. 코드 관리는 2026-12-15 에 없앴다. `AgentConfigService.applicantTypeName`)을 함께 보낸다. 응답의 `summary.checkItems` 는 명세에서 없앴다(읽는 곳이 없었다) | `agent/dto/AgentDtos`, `HttpAgentClient.health`, `newgrad.NewGradGeneration` · `experienced.ExpGeneration` 의 `baseRequest` |
| 51 | 시스템 상태의 `waits` 는 다 만든 경력 AI 리포트만, 리포트 줄이 생긴 때(면접을 끝낸 때)부터 다 만든 때까지로 센다(`ExperiencedStatusService`). `DB` 는 집계 쿼리가 되면 OK, 예외면 DOWN 이고 그때 `waits`·`queue`·`dailySessions` 는 빈 목록이다. 응답은 5초 동안 기억한다(`checkedAt` 이 실제로 확인한 시각). Agent 의 `/health` 결과도 `HttpAgentClient` 가 5초 동안 기억한다 | `SystemStatusService`, `HttpAgentClient.health` |
| 52 | 시스템 상태의 `detail` 글자는 DB "면접 데이터 저장소", STT "면접 중의 말을 글로 옮김"으로 뒀다(프런트엔드 모의 데이터의 "Oracle", "Whisper" 는 실제로 쓰는 제품을 백엔드가 알 수 없어 쓰지 않았다) | `SystemStatusService` |

## 3. API 명세에 모양이 없어 이 레포가 정한 것

처음 API 명세가 정하지 않아 이 레포가 정한 모양이다. **API 명세 2.10 "응답 모양 보충"에 반영됐다.** 바꿀 때는 API 변경 절차를 따른다. 공통 오류 코드 가운데 `METHOD_NOT_ALLOWED`, `INTERNAL_ERROR`, `CONFLICT` 는 아직 API 명세에 없다.

| 항목 | 정한 모양 |
| --- | --- |
| 생성 응답의 HTTP 코드 | API 명세가 202 로 정한 것 외에는 모두 200. 삭제는 204 |
| Agent 콜백의 응답 본문 | utterances·follow-ups `{ saved }`, refined-transcript `{ saved, jobId }`(`jobId` 는 다시 만드는 AI 리포트의 면접 키 `EIV…`), events `{ ok }` |
| 추가 오류 코드 | `SSO_NOT_IMPLEMENTED`(501), `METHOD_NOT_ALLOWED`(405), `INTERNAL_ERROR`(500), DB 제약(외래 키 · CHECK)에 걸린 저장은 `409 CONFLICT`. 유니크 제약은 없다(2026-12-17). 겹침은 서버가 저장 전에 확인한다(페르소나 이름은 `PERSONA_NAME_TAKEN`) |

## 4. 없앤 것

2026-12-06 에 옛 공통 면접 기능(채용 · 면접자 · 엑셀 올리기 · 자동 매칭 · 면접 · 브리핑 · 질문 · 면접 방 · 평가 · 보고서 · AI 작업 · 대시보드 · 관리자 집계 · 질문 피드백)을 걷어내면서 그 기능에만 걸린 가정(앞 판의 1 ~ 14, 22, 24, 26 ~ 49, 53, 54번)과 응답 모양을 지웠다.

## 5. 새 DB 구상에 맞춘 것

| # | 가정 | 바꿀 위치 |
| --- | --- | --- |
| 60 | 새 구상의 2026-12-05 21:32 판(옛 `IV_` 표 걷어내기 계획 `iv-retirement.md`(2026-12-15 에 지움) · `system-db.md`)에서 표 · 칸만 먼저 맞췄다: 경력 면접 키 `INTV_ID`(`EIV`. 일정 표의 기본 키, 자식 표 여섯이 이 키로 잇는다. 채용 시스템의 면접ID 는 기록용), `LAST_ATMPT_DT`(첨부파일 · AI 리포트 · 메일), `TRNSCR_SRC`(받아 적은 말), 코드 표 둘의 끝 다섯 칸(서버가 넣은 줄은 `SYSTEM`. 응답의 `updatedAt` · `updatedBy` 는 앞과 같이 비워서 준다), 새 표 넷(`ITV_PERM_MST` · `ITV_PERM_ASGN` · `question_bank` · `ITV_NEW_QST_ASK`. 2026-12-06 부터 썼고, `question_bank` 와 코드 표 둘은 2026-12-15 에 없앴다). 2026-12-06 에 한 것: 경력 면접 방 · Agent 콜백이 면접 키(`EIV…`) · 방 ID(`ERM…`)를 쓴다(API 명세 17장), 옛 `IV_` 표 걷어내기(`IV_USER_ACCOUNT` 도 같은 날 없앴다. `IV_QUESTION_BANK` 는 질문 은행을 `question_bank` 로 바꾸며 걷어냈다), AI 리포트 · 메일의 `LAST_ATMPT_DT` 을 쓰는 가져가기, 면접 뒤 다시 받아 적기(`TRNSCR_SRC` = `POST`), `permission` · `ITV_PERM_ASGN` 를 역할 · 면접위원 권한의 원본으로 쓰기(회수됨 · `GRANT_EXPIRED` 를 없앰. API 명세 8장). **아직 하지 않은 것**: 코드 그룹 신입 시즌 마감일(마지막 면접일 다음 날 0시. API 명세 10.4 는 + 3일), 숫자 칸의 자릿수(설계 `NUMBER(1~5)`, 생성 스크립트 `number(10,0)`), `ITV_EXP_INTV_UTTR.RAW_TXT` 의 NOT NULL(빈 글이 Oracle 에서 NULL 이라 비울 수 있게 두었다). 로컬 H2 파일 DB(`data/interview.mv.db`)는 기본 키가 바뀌어 지우고 다시 띄워야 한다 | `experienced/ExpInterviewSchedule`, `user/Permission`, `newgrad/NewGradQuestionAskedMark`(`code` · `questionbank` 패키지는 2026-12-15 에 없앴다) |
