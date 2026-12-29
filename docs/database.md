# 데이터베이스

표 사이의 관계를 그린 그림은 [erd.md](erd.md)에 있다(`db/oracle/schema.sql` 에서 뽑았다). Oracle 기준의 칸 전체 명세(타입 · NULL · 키 · 제약 · 인덱스 · 칸 주석)와 영역별 ERD 는 [db-spec-oracle.md](db-spec-oracle.md).

## 1. 테이블

옛 `IV_` 표는 2026-12-06 에 모두 걷어냈다(`IV_QUESTION_BANK` 는 `question_bank` 로 옮겼다가 2026-12-15 에 질문 은행과 함께 없앴다. 사용자 표 `IV_USER_ACCOUNT` 는 사내 사람 정보 `user.service.PersonDirectory` 와 권한 표로 바꿨다). 모두 새 구상의 표다(글자 ID 또는 복합 키).

**이름은 명명 규칙을 따른다(2026-12-17. [db-naming-rule.md](db-naming-rule.md)).** 표는 `ITV_` 로 시작하는 대문자 약어 이름이고(옛 이름 `new_grad_applicant` → `ITV_NEW_APLCNT_MST`), 칸 · 제약 · 인덱스 · 시퀀스도 같은 규칙이다. 옛 이름과 새 이름의 짝은 `db/naming/names.tsv` 에 있다. 엔티티의 Java 필드 이름과 API 응답은 바뀌지 않았다.

**칸 설명은 `논리명. 설명` 꼴이다(2026-12-17 점검).** 설계 SQL 의 칸 설명 803개(그때 기준. 지금은 880개)를 코드와 한 칸씩 비교해 고쳤다(400여 칸): 논리명을 짧은 명사로 통일했고(문장 · 값 목록은 설명으로 옮겼다), 코드와 달라진 설명을 맞췄다(지시문 판, 등록아이디에 들어가는 값, 줄을 실제로 지우는 표의 삭제 유무, 병역 칸의 쓰임, 저장만 하는 칸 등). 결과는 [db-spec-oracle.md](db-spec-oracle.md) 에 나온다. 표 설명 51개도 같은 꼴로 보강했다(`논리명. 한 줄이 무엇인가 · 생기는 때 · 비슷한 표와의 차이`. 신입 표의 논리명에는 "신입"을 붙였다). 표 · 칸은 `python db/naming/find.py 낱말` 로 찾는다(skill `find-db-column`). 같은 날 정한 것(사용자): 엑셀 · 뷰의 내용을 우선 저장해 두는 칸(신입 지원자 55칸, 경력의 채용담당자 ID · 데이터기준일 · 학교 소재지)은 설명에 그렇게 적는다. 경력 지원동기는 우선 저장하고 나중에 질문을 만들 때 쓴다. 리포트 작성 설정(`ITV_RPT_SET` · `ITV_RPT_ITM`)은 2026-12-25 부터 경력의 면접 뒤 리포트가 쓴다(API 명세 4.3 의 `reportSetting`). **남은 확인**: 엑셀 열의 뜻 넷은 현업에 묻는다(docs 레포 `05-open-questions.md` 84번). 권한 표(`ITV_PERM_MST`)의 이름 · 설명 · 순서 · 사용 여부는 읽는 곳이 없어 나중에 점검한다. 경력 뷰의 실제 글자(학력 구분 · 졸업여부) · `file_key` 길이는 실제 뷰와 비교해 맞춘다. 받아 적은 말의 시작 · 끝 시점의 기준("방을 시작한 때부터")은 Agent 쪽을 확인하고 고친다.

**외래 키(FK)는 걸지 않는다(2026-12-22 결정).** 어느 칸이 어느 표를 가리키는지는 설계 SQL 의 `-- 참조(제약 없음)` 주석 66줄(정본), 칸 설명(COMMENT), [db-spec-oracle.md](db-spec-oracle.md) 의 "참조"에 남긴다. DB 가 막아 주던 것은 서버 · 테스트 · 점검 SQL 이 나눠 맡는다(3장 "참조 점검").

**유니크(UK)는 쓰지 않는다(2026-12-17 결정).** 엔티티의 유니크 제약과 설계의 함수 유니크 인덱스 21개를 모두 뺐다(찾는 데 쓰이던 것은 일반 인덱스로 남겼다). "겹치지 않는다"는 규칙은 모두 서버가 지킨다: 저장 전에 조회로 확인하고, 한 서버 안의 동시 요청은 잠금으로 차례를 세운다(권한 줄은 `GrantService.syncInTurn`, 면접 방 · 물었음 표시는 면접 일정 줄 잠금). **DB 가 겹침을 막지 않으므로 서버를 여러 대 띄우면 같은 줄이 겹쳐 생길 수 있다**(`docs/setup.md`).

| 테이블 | 엔티티 | 내용 | 인덱스 · 겹치면 안 되는 것(서버가 지킨다) |
| --- | --- | --- | --- |
| `ITV_PERSONA_MST` | `persona.entity.Persona` | 면접 페르소나. **새 구상을 따르는 첫 표**(`docs/db-v2/20261204/persona-db.md`. 2026-12-05). 기본 키는 글자 ID `PERSONA_ID`(`PSN` + 만든 날짜 8자리 + 공용 시퀀스 `ITV_CMN_SEQ` 번호 8자리). 지우면 줄을 지우지 않고 `DEL_YN` 를 `Y` 로 바꾼다. 등록 · 수정 네 칸은 비우지 않는다(서버가 넣은 견본은 `SYSTEM`). 만든 순서는 등록일, 같으면 ID 순서. `BADGE_TONE` 은 배지 색 코드(고정 목록 enum `BadgeColor`, 30자). 사용 중(`USE_YN` = `Y`)인 것은 다섯까지다(칸 · 제약 없이 서버가 센다. 2026-12-15). 동시 수정은 `UPD_DT` 으로 본다(409 `PERSONA_CHANGED`) | 지우지 않은 줄에서 이름(서버가 저장 전에 검사한다 `PersonaService`) |
| `ITV_PERM_MST` · `ITV_PERM_ASGN` | `user.entity.Permission` · `user.entity.PermissionAssignment` | 권한(ADMIN · INTERVIEWER)과 권한 연결(`PMA`. 사람 또는 부서 × 권한 × 받은 곳). 새 구상 `system-db.md` 2절 · 3.1 · 3.2(2026-12-05). 2026-12-06 부터 역할 · 면접위원 권한의 원본이다(`user.service.PermissionService`): 권한 두 줄과 처음 관리자(설정 `app.permission.initial-admins`)는 서버가 뜰 때 넣고(`user.service.PermissionInitializer`), 개인 관리자 줄은 받은 곳 `MANUAL` · 끝 없음, 면접위원 줄은 받은 곳(신입 · 경력 일정)마다 하나 · 끝 = 만료일 다음 날 0시, 끝난 줄은 `app.permission.expire-poll-millis` 마다 지운다(서버 로그에 남긴다). 사람은 녹스아이디로 가리킨다(칸 이름 `USR_ID`. 2026-12-19). 부서 줄의 `DEPT_CD` 는 사내 `DEPARTMENT.DEPT_CODE` 이고 120자다(2026-12-19 30자에서 늘림. `DEPARTMENT` 에 있는 코드만 받는다). 사람의 `USERS.DEPT_CODE` 와 정확히 같을 때만 그 부서 사람으로 본다(상위 부서의 권한은 하위 부서에 미치지 않는다). 사용자 표는 없다(2026-12-06 `IV_USER_ACCOUNT` 를 없앰). 같은 (권한, 사람 또는 부서, 받은 곳)은 한 줄뿐이다: 동시에 로그인해 면접위원 줄이 겹쳐 생기던 것을 막는다(2026-12-06 점검 M1). 2026-12-17 부터 유니크 없이 서버가 지킨다: 면접위원 줄 맞추기는 한 번에 하나씩 돈다(`GrantService.syncInTurn` 의 잠금. 한 서버 안에서만 통한다). 관리자가 주는 줄은 저장 전에 있는지 본다 | (`PERM_CD`, `USR_ID`, `DEPT_CD`, `GRANT_SRC`)이 겹치지 않는다(서버) |
| `ITV_AGENT_MST` | `agentconfig.entity.Agent` | 에이전트(구분 × 지원자 유형 × 면접 종류 하나). **새 구상의 표**(`docs/db-v2/20261204/agent-db.md`. 2026-12-05). 기본 키는 글자 ID `AGENT_ID`(`AGT` + 만든 날짜 8자리 + 공용 시퀀스 번호 8자리). 면접 종류 코드 `INTV_TYPE_CD`(신입은 서버가 `KIND_` + ID 의 날짜 · 번호 16자리로 붙인다). 유형 `APLCNT_TYPE` 은 `CHECK` 없이 서버 enum `ApplicantType` 으로만 관리한다(서버가 그 값인지, 구분이 그 유형의 구분과 같은지 확인. 2026-12-15 코드 그룹을 없앴다), 면접 AI 사용 `AI_USE_YN`(신입은 면접 방이 없어 늘 N. 서버가 막는다. 2026-12-15), 사용 `USE_YN`(Y · N. 사용한 적 `has_been_enabled` 는 2026-12-15 에 없앴다: 질문을 보여 주는 면접 종류는 "사용 중이거나 만든 질문이 있는 것"으로 서버가 센다). 지우면 `DEL_YN` 를 `Y` 로(설정 다섯 표도 함께). 처음 열(신입 세 유형 · 경력 두 묶음(신입박사(석사) · 기업체)마다 둘. 2026-12-29 전에는 유형 일곱에 열넷. 신입 임원면접 · 기술면접, 경력 HR면접 · 기술면접)은 서버가 뜰 때 넣는다(`SYSTEM`) | 지우지 않은 줄에서 `APLCNT_TYPE` + 이름, `APLCNT_TYPE` + 코드(코드가 검사한다) |
| `ITV_QST_GEN_SET` | `agentconfig.entity.QuestionGenerationSetting` | 질문 생성 설정과 공통 금지 질문. 에이전트마다 한 줄(기본 키 `AGENT_ID`). 저장한 사람 · 때는 수정아이디 · 수정일이다(`SYSTEM` 이면 저장한 적 없음) | |
| `ITV_QST_TYPE` | `agentconfig.entity.QuestionType` | 질문 유형. 글자 ID `QST_TYPE_ID`(`QTP…`). 대상 조건은 글 한 덩이: `TRGT_TYPE`(RULE · ALL), `TRGT_RULE`, `UNSURE_ACTN`(SKIP · ASK). 마지막으로 테스트한 글 `tested_target_rule` 은 실제 지원자로 테스트와 함께 2026-12-15 에 없앴다 | 지우지 않은 줄에서 `AGENT_ID` + 이름(코드가 검사한다) |
| `ITV_FLW_SET` | `agentconfig.entity.FollowUpSetting` | 꼬리 질문 추천 설정. 에이전트마다 한 줄(기본 키 `AGENT_ID`). 페르소나 반영 `use_persona_tone` 은 2026-12-15 에 없앴다(면접 중 추천은 질문 묶음의 페르소나를 늘 따른다). 기본값으로 채운 줄은 수정아이디가 `SYSTEM`(= 저장한 적 없음) | |
| `ITV_RPT_SET` | `agentconfig.entity.ReportSetting` | 리포트 작성 설정. 에이전트마다 한 줄(기본 키 `AGENT_ID`) | |
| `ITV_RPT_ITM` | `agentconfig.entity.ReportItem` | 리포트 항목. 글자 ID `RPT_ITM_ID`(`RPI…`). 저장할 때 ID 를 주고받아 있던 줄은 고치고 보내지 않은 줄만 지움 표시한다 | 지우지 않은 줄에서 `AGENT_ID` + 이름(코드가 검사한다) |
| `ITV_PROMPT_MST` | `agentconfig.entity.Prompt` | 프롬프트(2026-12-23 사용자 결정). AI 작업에 보내는 프롬프트 한 벌이 한 줄. 글자 ID `PROMPT_ID`(`PMT…`), 작업 ID `TASK_ID`, 지원자 유형 `APLCNT_TYPE`, 상세 구분 `DTL_TYPE`, 면접 종류 `INTV_TYPE`(넷 다 50자. 값 목록은 아직 정하지 않아 `CHECK` 가 없다. 작업 ID 만 NOT NULL 이고 나머지 셋은 비어 있을 수 있다), 시스템 프롬프트 `SYSTEM_PROMPT` · 사용자 프롬프트 `USR_PROMPT`(CLOB). 넣을 줄은 `db/prompt/`(새 Agent 의 기본 프롬프트 16건. 2026-12-24. 우리가 쓴 면접 뒤 리포트 총평 2026-12-25 · 학력 · 경력 요약 2026-12-27 · 신입 질문 2026-12-28 의 3건을 더해 19건)에 있다: 작업 이름이 `TASK_ID`, 유형 세 칸이 NULL 이면 "모두에 적용". Agent 가 프롬프트 조회(API 명세 18.3)로 읽는다 | 정하지 않았다(open-questions 66번) |
| `ITV_NEW_RECRT_MST` | `newgrad.season.entity.NewGradRecruitment` | 채용 시즌(신입 채용 한 번). **새 구상의 표**(`docs/db-v2/20261204/new-grad-db.md` 3.1. 2026-12-05). 기본 키는 글자 ID `RECRT_ID`(`NGR` + 만든 날짜 8자리 + 신입용 시퀀스 `ITV_NEW_SEQ` 번호 8자리). 상태 `STAT`(READY · OPEN · CLOSED. 면접 날짜로 바뀐다, 다시 열기 없음), 연도 · 반기 칸은 없다(2026-12-15 에 없앴다. 등록 팝업에서 뺐다), 유형 칸은 없다(2026-12-14 에 더했다가 2026-12-21 에 없앴다: 등록 팝업에서 뺐다. 유형은 지원자 표의 `APLCNT_TYPE`), 면접 시작일 · 종료일 `INTV_STRT_DT` · `INTV_END_DT`(그 시즌 조의 가장 이른 · 늦은 면접일. 면접 일정이 바뀔 때마다 다시 넣고, 직접 마감해도 날짜는 그대로. 2026-12-15 에 마감일 `closed_at` 을 바꿨다). 상태는 면접 날짜로 바뀐다: 시작일 전 `READY`(면접 준비), 면접 기간 `OPEN`(면접 진행), 종료일 다음 날 `CLOSED`(마감). 종료일 + 30일이 지나면 저절로 지워진다(시즌 줄의 `DEL_YN` 만 Y). 하루 한 번 00:10 작업: `app.new-grad.auto-close` · `auto-close-cron`. 다시 만들기 예약 칸은 2026-12-18 에 없앴다(표 `ITV_NEW_REGEN_SCHD` 로 옮겼다). 지우면 `DEL_YN` 를 `Y` 로. 기본 시즌 하나는 서버가 뜰 때 넣는다(`SYSTEM`) | 지우지 않은 줄에서 이름(코드가 검사한다) |
| `ITV_NEW_APLCNT_MST` | `newgrad.applicant.entity.NewGradApplicant` | 신입 지원자(채용 시즌마다 지원자당 한 줄). 기본 키 (`RECRT_ID`, `APLCNT_NO`). 이름 `NM`(`_ENC` · `_HASH` 칸이 함께 있다. 지금은 비어 있다: 3장 "개인정보 암호화를 붙일 때"), 유형 `APLCNT_TYPE`(2026-12-21. 기본사항을 올릴 때 서버가 채용차수 `RECRT_RND` 로 정한다: 짝은 `newgrad-columns.yml` 의 `round-types`, 짝이 없거나 비면 OPEN. CHECK 없음. 2026-12-14 ~ 12-20 에는 시즌의 유형이었다), 채용 구분 넷, 지원부문 · 그룹직군 · 지원직군. 기본사항을 올릴 때만 만든다. 다시 올리면 그 정보 · 그 칸을 통째로 바꾼다: 줄을 실제로 지우고 새로 넣는다(등록 · 수정 칸은 올린 사람의 녹스아이디 · 때. 2026-12-14 어느 파일이든 먼저 올릴 수 있다) | 기본 키 |
| `ITV_NEW_APLCNT_INFO` | `newgrad.applicant.entity.NewGradApplicantBasic` | 기본사항의 나머지 칸(지원자당 한 줄. 신입 지원자 표와 함께 바뀐다). 지도교수 `ADVSR` 에 `_ENC` · `_HASH` 칸이 있다(지금은 비어 있다). 학교지역은 블라인드라 칸이 없다(2026-12-16 에 지움). 병역 여덟 칸은 2026-12-15 부터 저장만 한다(화면 · AI 에는 주지 않는다) | 기본 키 |
| `ITV_NEW_APLCNT_EDU` · `ITV_NEW_APLCNT_CRS` · `ITV_NEW_APLCNT_CERT` · `ITV_NEW_APLCNT_AWD` · `ITV_NEW_APLCNT_ACT` · `ITV_NEW_APLCNT_CARR` | `newgrad.applicant.entity.NewGradApplicantEducation` 등 | 학력사항 · 입력과목 · 어학및자격사항 · 수상경력 · 대내외활동 · 경력사항(지원자당 여러 줄). 기본 키 (`RECRT_ID`, `APLCNT_NO`, `SEQ`). 순서 번호는 파일의 순서 칸이고, 없거나 겹치면 서버가 매긴다. 년월은 `YYYYMM`, 여부는 `Y` · `N`. 학력사항의 지도교수 `ADVSR` 에 `_ENC` · `_HASH` 칸이 있다(지금은 비어 있다). 학교지역은 블라인드라 칸이 없다(2026-12-16 에 지움) | 기본 키 |
| `ITV_NEW_APLCNT_ESSAY` | `newgrad.applicant.entity.NewGradApplicantEssay` | 에세이(지원자당 한 줄: 주제 · 에세이 1 ~ 4) | 기본 키 |
| `ITV_NEW_INTVR_GRP` | `newgrad.schedule.entity.NewGradInterviewerGroup` | 평가위원조(조 하나에 한 줄). **새 구상의 표**(`docs/db-v2/20261204/new-grad-schedule-db.md`. 2026-12-05). 기본 키 (`RECRT_ID`, `INTV_TYPE_CD`, `GRP_CD`). 면접 종류는 `PERSONALITY`(인성) · `JOB`(직무)이고 일정 파일을 올릴 때 파일마다 고른 값이 정한다(2026-12-21 부터. 같은 종류 파일 여러 개를 합쳐 넣고, 다시 올리면 파일에 든 조만 바꾸며 면접일이 지난 조는 그대로 둔다). 면접일 `INTV_DT`(조마다 하나, 그날 00:00. 면접위원 파일만 들어왔으면 NULL). 조의 지원자 · 면접위원 줄이 바뀌면 수정일을 바꾼다(겹쳐 고치기를 이 값으로 막는다) | 기본 키 |
| `ITV_NEW_APLCNT_SCHD` | `newgrad.schedule.entity.NewGradApplicantSchedule` | 지원자 일정(시즌 · 면접 종류마다 지원자당 한 줄). 기본 키 (`RECRT_ID`, `INTV_TYPE_CD`, `APLCNT_NO`). 조 코드, 면접 순서 `INTV_SEQ`, 시간 `TIME_SLOT`(오전 · 오후), 파일에 적힌 이름 `FILE_APLCNT_NM`(지원자 표에 없는 접수번호를 화면에 보일 때만 쓴다. `_ENC` · `_HASH` 칸이 있고 지금은 비어 있다). 지원부문 · 직군 · 전공은 저장하지 않고 지원자 표에서 읽는다. 다시 올리거나 조를 고치면 달라진 줄만 실제로 지우고 새로 넣는다 | 기본 키, (`RECRT_ID`, `INTV_TYPE_CD`, `GRP_CD`, `INTV_SEQ`) |
| `ITV_NEW_INTVR_SCHD` | `newgrad.schedule.entity.NewGradInterviewerSchedule` | 면접위원 일정(조마다 면접위원당 한 줄). 기본 키 (`RECRT_ID`, `INTV_TYPE_CD`, `GRP_CD`, `USR_ID`). 사용자 ID `USR_ID` 가 녹스아이디다(2026-12-19 `KNOX_ID` 칸은 같은 값이라 지웠다). 참석 여부 `ATND_YN`(2026-12-17. 면접일에 조 면접 화면에 들어오면 서버가 Y. 비어 있으면 아직 들어오지 않음이고 N 은 없다. 줄을 새로 넣어도 남는 사람의 것은 옮겨 담고, 면접 날짜가 바뀌면 비운다). 마지막 참석 일시 `LAST_ATND_DT`(2026-12-18. 참석한 면접위원의 화면이 면접일에 조 면접 화면에서 마지막으로 "지금 있다"고 알린 때. 이때부터 `app.presence.online-seconds`(기본 60초) 안이면 접속 중으로 본다. 조마다 따로다. 이 칸만 바꿀 때는 수정아이디 · 수정일을 바꾸지 않는다. 참석과 같이 옮겨 담고 같이 비운다). 이름 · 부서는 저장하지 않고 사내 사람 정보(`user.service.PersonDirectory`)에서 읽는다. 평가위원번호도 저장하지 않는다(조 안에서 녹스아이디 순서). 면접위원 권한의 근거다(`newgrad.common.service.NewGradGrantSource`: 지우지 않은 시즌의 두 면접 종류. 시즌을 마감했는지는 보지 않는다. 2026-12-23). 사용자 ID 로 찾는 인덱스가 있다 | 기본 키 |
| `ITV_NEW_PRE_RPT` | `newgrad.generation.entity.NewGradPreInterviewReport` | 신입 사전 리포트(채용 시즌 · 지원자마다. 다시 만들면 줄이 는다). **새 구상의 표**(`docs/db-v2/20261204/new-grad-generation-db.md`. 2026-12-05). 기본 키는 글자 ID `PRE_RPT_ID`(`NGP` + 날짜 + 신입용 시퀀스). 상태 `GEN_STAT`(RUNNING · RETRY · SUCCEEDED · FAILED), 시도 횟수 · 마지막 시도 · 다음 시도, 내용 `CONT`(CLOB JSON. 2026-12-27 부터 만든 줄은 학력 · 경력 요약 `{ headline, career[{ label, text }] }`: 지원자마다 AI 를 한 번 부른다. API 명세 18.7. 못 만들었으면 NULL. 12-24 ~ 26 에 만든 줄은 NULL, 그전의 줄은 요약과 `excluded`), 실패 까닭, 모델 이름, 지시문 판 `PROMPT_VER`(2026-12-15), 만든 까닭 `CRT_CAUSE`(FIRST · APPLICANT_INFO_CHANGED · MANUAL), 지금 쓰는 줄 `CUR_YN`, 다시 만들 것 `REGEN_NEED_YN`(까닭 칸 `needs_regeneration_cause` 는 2026-12-15 에 없앴다). 공통 줄만 담고, 면접 종류별 요약 · 확인할 점은 `ITV_NEW_TYPE_RPT` 의 JSON 칸 `SUMM_ITM` · `CHK_PNT` 에 있다(2026-12-14. 2026-12-15 표 `new_grad_check_point` 를 없앴다) | 기본 키, (`RECRT_ID`, `APLCNT_NO`), (`GEN_STAT`, `NEXT_ATMPT_DT`) **2026-12-24**: 새 Agent 를 지원자마다 한 번 부르는 작업의 상태를 든다. **2026-12-27** 부터 `CONT` 에 학력 · 경력 요약을 넣는다(면접 종류별 내용은 `ITV_NEW_TYPE_RPT` 에 있다). |
| `ITV_NEW_TYPE_RPT` | `newgrad.generation.entity.NewGradKindReport` | 신입 면접 종류별 리포트(채용 시즌 · 지원자 · 에이전트마다. 다시 만들면 줄이 는다. 2026-12-14 사용자 결정). 사전 리포트(공통 부분) 다음에 만든다: 그 면접 종류의 질문 유형마다 요약 한 칸과 확인할 점 하나를 JSON 칸 둘에 넣는다: `SUMM_ITM`(화면의 경험기반 행동 · 역량 요약 / 전문지식 · 실무역량 요약) · `CHK_PNT`(화면의 면접 중 핵심 검증사항). 2026-12-15 사용자 결정으로 표 `new_grad_check_point` 를 없앴다. `CARR_SUMM`: 그 면접 종류에서 볼 학력 · 경력 요약 `{ headline, text }`(AI 가 쓴다. 없으면 화면은 공통 이력. 2026-12-15). 기본 키는 글자 ID `TYPE_RPT_ID`(`NGK` + 날짜 + 신입용 시퀀스). 상태 · 다시 시도 · 지금 쓰는 줄은 사전 리포트와 같다. `PRE_RPT_ID` 는 만들 때 쓴 사전 리포트 **2026-12-24(새 Agent 로 옮김)**: 칸은 그대로 두고 넣는 모양만 바꿨다. 새로 만든 줄은 `CARR_SUMM` 에 핵심 이력 `[{ title, summary, evidence[] }]`, `CHK_PNT` 에 검증해야 할 내용 `[{ questionTypeId, questionTypeName, issue, reason, priority, evidence[] }]` 을 넣고 `SUMM_ITM` 은 비운다. 그전에 만든 줄은 앞의 모양 그대로다. |
| `ITV_NEW_QST_MST` | `newgrad.generation.entity.NewGradQuestionSet` | 신입 질문 묶음(채용 시즌 · 에이전트 · 지원자마다 기본 묶음 하나와 사용 중인 페르소나마다 페르소나 묶음 하나. 다시 만들면 줄이 는다). 기본 키는 글자 ID `QST_SET_ID`(`NGQ` + 날짜 + 질문용 시퀀스). 기본 묶음 · 페르소나 묶음은 `DFLT_QST_SET_ID` 로 가른다(NULL = 기본, 값 = 그 기본 묶음의 말투를 바꾼 페르소나 묶음. 만든 쪽 칸 `creator_kind` · 면접위원 묶음 · `interviewer_employee_number` 는 2026-12-15 에 없앴다), 페르소나, 참고한 사전 리포트 · 면접 종류별 리포트 `TYPE_RPT_ID`(2026-12-14), 목표 질문 수, 결과 `GEN_RSLT`(RUNNING · RETRY · OK · SHORT · FALLBACK · FAILED), 시도 횟수 · 마지막 시도 · 다음 시도, 실패 까닭, 모델 이름 · 지시문 판 `PROMPT_VER`(2026-12-15), 만든 까닭, 지금 쓰는 줄, 다시 만들 것. 고른 질문 · 예상 꼬리 질문만 다시 만들면 범위가 `SELECTED` 이고 `BASE_QST_SET_ID` 가 바탕 묶음을 가리킨다(2026-12-06. 2026-12-09 부터 다른 스레드에서 만든다). 2026-12-24: 신입 질문 묶음은 모두 새 Agent 가 만든다(기본 묶음 · 고른 것만 다시 만든 묶음 · 페르소나 묶음. `PROMPT_VER` = `new-agent-questions-v1`, 모델 이름은 비어 있다. 대체 질문이 없어 `FALLBACK` 은 앞 방식의 대체 질문을 옮겨 적은 묶음에만 나온다) | 기본 키, (`RECRT_ID`, `AGENT_ID`, `APLCNT_NO`), (`GEN_RSLT`, `NEXT_ATMPT_DT`) 등 |
| `ITV_NEW_QST_DTL` | `newgrad.generation.entity.NewGradQuestion` | 신입 질문과 예상 꼬리 질문(꼬리 질문은 `PRNT_QST_ID` 로 질문을 가리킨다). 기본 키는 글자 ID `QST_ID`(`NGI` + 날짜 + 질문용 시퀀스). 질문 유형(번호 · 만든 때의 이름 · 우선순위. Agent 가 질문 유형 ID 를 돌려주고, 그 에이전트의 질문 유형일 때만 잇는다(2026-12-24. 아니면 비운다)), 순서, 문장, 대체 질문 여부, 첫 질문 지수 · 예상 답변 유형 · 평가 가이드(2026-12-15). `COPY_FROM_QST_ID`: 고른 질문만 다시 만들 때 그대로 둔 질문은 새 묶음에 옮겨 적고 이 칸에 원래 질문 ID 를 넣는다. `DFLT_QST_ID`: 페르소나 묶음의 줄이면 짝인 기본 줄(2026-12-15). 질문 줄에 페르소나 칸은 없다(페르소나는 묶음에). 질문과 꼬리 질문은 한 표에 두고, 꼬리 질문은 질문 유형 · 우선순위 · 대체 질문 · 첫 질문 지수 · 예상 답변 유형 · 평가 가이드가 비어 있다(check_10. 2026-12-15 사용자 결정, 경력도 같다). 바탕 확인할 점은 묶음의 면접 종류별 리포트에서 같은 질문 유형의 것(대체 질문 · 꼬리 질문은 없다). `RATNL`(2026-12-24 사용자 결정): 선정 근거. 새 Agent 가 질문마다 쓴 "이 질문을 고른 까닭"(1000자). 준비된 질문에만 있고(꼬리 질문은 비어 있다. check_08), 옮겨 적은 줄 · 페르소나 줄은 원래 줄의 값이다. 새 Agent 로 만든 질문은 첫 질문 지수 · 예상 답변 유형이 비어 있고 평가 가이드는 한 문단이다 | 기본 키, (`QST_SET_ID`, `PRNT_QST_ID`, `SEQ`) 등 |
| `ITV_NEW_QST_ASK` | `newgrad.generation.entity.NewGradQuestionAskedMark` | 조면접에서 면접위원마다의 물었음 표시(새 구상 `new-grad-generation-db.md` 3.4. 2026-12-05). 기본 키 (질문, 사용자 ID). 면접위원 > 신입의 `…/asked` API 가 읽고 쓴다(`newgrad.generation.service.NewGradAskedMarks`. API 명세 12.1). 표시를 끄면 줄을 지운다 | - |
| `ITV_EXP_APLCNT_MST` | `experienced.applicant.entity.ExpApplicant` | 경력 지원자(지원자당 한 줄. 채용 시스템의 "기본사항"). **새 구상의 표**(`docs/db-v2/20261204/experienced-db.md`. 2026-12-05). 기본 키는 채용 시스템의 지원자ID `APLCNT_NO`. 채용 시스템의 기준일 `SRC_UPD_DT`(수정일이 있으면 수정일, 없으면 등록일. 읽는 범위를 거르는 참고 값). 수정됐는지는 다시 불러올 때 받은 내용을 이 표와 딸린 표의 값과 칸마다 비교해 가른다(다르면 지우고 새로 만든다. 2026-12-17). 이름 `NM`(`_ENC` · `_HASH` 칸이 있고 지금은 비어 있다), 발굴경로, 지원부서 코드 · 이름, 채용담당자 ID(`RECRTR_ID`), 데이터기준일, 유형 `APLCNT_TYPE`(PHD · CAREER · CAREER_PHD · CAREER_MASTER. 불러올 때 서버가 학력 · 근무경력으로 정한다. 맞는 유형이 없으면 NULL). 받은 불러오기 칸 `IMP_ID` 는 2026-12-15 에 없앴다(불러오기 결과의 NEW 줄로 안다). 처음 받은 뒤에는 채용 시스템에서 수정됐을 때만 다시 받는다(2026-12-17. 면접일이 지났거나 면접을 시작한 지원자는 그대로 둔다). 성별 · 국적 칸은 없다(블라인드). 병역구분 · 병역기간(`MIL_SVC_STAT` · `MIL_PERIOD`)은 2026-12-15 부터 저장만 한다(화면 · AI 에는 주지 않는다). JD 를 찾을 코드 넷(`DEPT_CD` 사업부 → 사내 `DEPARTMENT.DEPT_CODE`, `LRG_JOB_CD` · `MID_JOB_CD` · `SML_JOB_CD`)을 뷰에서 받아 저장한다(2026-12-18. 화면 · AI 로는 보내지 않는다. 값이 바뀌면 수정된 지원자다) | 기본 키 |
| `ITV_NEW_JD_MST` | `newgrad.generation.entity.NewGradJobDescription` | 신입 JD(직무 소개서. 2026-12-23 사용자 결정). 사업부 × 직무 하나가 한 줄(채용 시즌마다 두지 않고 최신 것만 둔다): 지원부문(`APLY_DIV` = 사업부), 지원직군(`JOB_CTGR` = 직무), 직무 소개(`JOB_DSCR_TXT`), 담당업무(`RESP_TXT`) · 추천 과목(`RCMD_CRS_TXT`) · 필요역량(`NEED_CMPTNC_TXT`) · 우대역량(`PREF_CMPTNC_TXT`. 넷 다 CLOB, 자르지 않는다). 지원자와는 지원부문 · 지원직군의 글자가 모두 같을 때 맞는다(시즌은 보지 않는다)(지원자 표 `ITV_NEW_APLCNT_MST` 의 같은 이름 칸. 코드가 없다). 기본 키는 우리 ID `JD_ID`(`NJD` + 날짜 8 + 번호 8). 유니크가 없어 겹침은 넣는 쪽이 확인한다. 데이터는 `db/newgrad-jd/` 의 INSERT 문으로 넣는다('26 하반기 공채 JD 11건. `db/newgrad-jd/README.md`). 화면에서 넣는 길은 아직 없다. 리포트 · 질문에는 2026-12-24 부터 쓴다: Agent 가 `GET /internal/v1/jobs/{지원자 pk}/jd` 로 읽어 간다(`NewGradAgentLookup.jobDescription`. 맞는 JD 가 없으면 지원직군 이름만 준다) |
| `ITV_NEW_REGEN_SCHD` | `newgrad.generation.entity.NewGradRegenPlan` | 예약한 "확인 필요 모두 다시 만들기"(2026-12-18 사용자 결정 "직무 · 인성별로". 앞에는 채용 시즌 줄의 예약 칸에 시즌마다 하나만 두었다). 기본 키 (`RECRT_ID`, `INTV_TYPE_CD`): 채용 시즌 × 면접 종류마다 하나. 시작 시각 `REGEN_SCHD_DT`, 요청 시각 `REGEN_REQ_DT`(이 뒤에 만든 묶음은 그 예약이 다시 접수하지 않는다), 요청자 `REGEN_REQ_ID`. `newgrad.generation.service.NewGradRegenPlanRunner` 가 읽어 차례로 접수한다. 다 접수했거나 취소 · 시즌 마감 · 시즌 지우기 때 줄을 실제로 지운다(같은 키로 다시 예약한다. `DEL_YN` 은 늘 N). 가리키는 표는 채용 시즌 하나 | - |
| `ITV_EXP_APLCNT_EDU` · `ITV_EXP_APLCNT_WORK_CARR` · `ITV_EXP_APLCNT_RSCH_CARR` · `ITV_EXP_APLCNT_LANG_CERT` · `ITV_EXP_APLCNT_ACT` · `ITV_EXP_APLCNT_MOTV` | `experienced.applicant.entity.ExpApplicantEducation` 등 | 학력 · 근무경력 · 연구경력 · 어학자격 · 면담지원활동 · 지원동기(지원자당 여러 줄). 기본 키 (`APLCNT_NO`, `SEQ`). 순번은 받은 값이고 없거나 겹치면 서버가 매긴다(지원동기는 받은 순서대로 서버가 매긴다). 기본사항과는 지원자ID 로 잇는다. 학력의 지도교수 `ADVSR` 에 `_ENC` · `_HASH` 칸이 있다(지금은 비어 있다). 날짜는 그 날 0시로 저장한다 | 기본 키 |
| `ITV_EXP_APLCNT_ATCH` | `experienced.attachment.entity.ExpAttachment` | 경력 첨부파일(파일 하나에 한 줄. 목록과 마지막 추출 결과). 기본 키는 글자 ID `ATCH_ID`(`EXA` + 날짜 + 경력용 시퀀스). 지원자ID · 순번, 원본 파일 키 `SRC_FILE_KEY`(원본을 받을 때 쓴다), 문서유형, 파일명 · 크기, 원본 형식 `FILE_TYPE`, 저장소 안의 위치 `STRG_PATH`, 상태 `EXTR_STAT`(WAITING · DOWNLOAD_FAILED · RUNNING · OK · LOW · FAILED), 추출 방법, 뽑힌 글(CLOB), 까닭, 회차 `EXTR_RND`(1부터), 지금 글을 처음 뽑은 회차 `EXTR_TXT_RND`(글이 바뀌었는지 견줄 때). 원본 파일은 파일 저장소(`AttachmentStore`)에 있다. 지우지 않은 줄끼리 (지원자ID, 순번)이 겹치지 않는 것은 서버가 지킨다 | `APLCNT_NO, SEQ` |
| `ITV_EXP_INTV_SCHD` | `experienced.schedule.entity.ExpInterviewSchedule` | 경력 면접 일정(면접 한 번에 한 줄). 기본 키는 우리가 만드는 면접 키 `INTV_ID`(`EIV` + 날짜 + 번호. 2026-12-05 새 구상). 채용 시스템의 면접ID `SCHD_NO` 는 기록용이고(인덱스) 다시 불러올 때 같은 면접을 찾는 데만 쓴다. 면접위원 · 면접 방 · AI 리포트 · 메일 표는 면접 키로 잇는다. 지원자ID, 면접 종류 코드, 시작 · 끝 시각(끝은 시작보다 늦을 때만), 장소, 맞춘 에이전트 `AGENT_ID`, 맞춘 결과 `MATCH_STAT`(MATCHED · DUPLICATE · UNKNOWN_KIND · NO_APPLICANT. `NO_TYPE` 은 값과 CHECK 에만 남아 있고 2026-12-29 부터 새로 넣지 않는다: 유형 없는 지원자도 신입박사(석사) 에이전트로 맞춘다. 맞췄을 때만 `AGENT_ID` 가 있다). 불러올 때마다 갱신한다: 면접ID로 견주어 고치고 · 넣고 · 오지 않은 줄은 지움 표시. 면접일이 지났거나 면접 방을 시작한 일정은 바꾸지 않는다. 다만 진행하지 않은(면접 방을 시작하지 않은) 일정이 다시 등록되면 바꾼다(2026-12-18): 같은 면접ID 로 면접 날짜가 바뀌어 오면 그 날짜로 고치고, 면접 시각이 지난 뒤 같은 지원자 · 같은 면접 종류의 뒤 일정이 다른 면접ID 로 오면 옛 일정을 지움 표시한다. 진행한 면접(면접 방을 시작했거나 면접위원이 한 명이라도 참석했다)이 있으면 같은 지원자 · 같은 면접 종류로 새로 온 일정은 저장하지 않는다(`ExpInterviewSchedules`. 설계 3.11절). 지원자 한 명의 한 면접 종류에 맞춘 일정이 하나뿐인 것은 서버가 지킨다(CHECK 제약은 `schema.sql` 에 없다. Oracle 에는 `design-constraints.sql` 이 건다) | (`APLCNT_NO`, `MATCH_STAT`, `STRT_DT`) · `STRT_DT` · `AGENT_ID` · `SCHD_NO` |
| `ITV_EXP_INTV_SCHD_INTVR` | `experienced.schedule.entity.ExpInterviewScheduleInterviewer` | 경력 면접 일정 × 면접위원. 기본 키 (`INTV_ID`, `USR_ID`). 사용자 ID 가 녹스아이디다(2026-12-19 `KNOX_ID` 칸은 지웠다). 참석 여부 `ATND_YN`(2026-12-17. 면접일에 끝나지 않은 면접 방을 열면 서버가 Y. 나머지 규칙은 신입과 같다. 다시 불러와도 남는 면접위원의 줄은 그대로 두므로 옮겨 담지 않는다). 마지막 참석 일시 `LAST_ATND_DT`(2026-12-18. 참석한 면접위원의 화면이 면접일에 면접 방에서 마지막으로 "지금 있다"고 알린 때. 규칙은 신입과 같다. 면접 날짜가 바뀌면 참석과 함께 비운다). 이름 · 부서는 저장하지 않고 사내 사람 정보(`user.service.PersonDirectory`)에서 찾는다(없으면 `-`). 일정에서 빠진 면접위원의 줄은 실제로 지운다 | `USR_ID` |
| `ITV_EXP_PRE_RPT` | `experienced.generation.entity.ExpPreInterviewReport` | 경력 지원자 한 명의 사전 리포트를 한 번 만든 것(ID `EPR…`). 상태 `GEN_STAT`(RUNNING · RETRY · SUCCEEDED · FAILED), 시도 횟수 · 마지막 시도 · 다음 시도, 내용 `CONT`(CLOB JSON: headline · keyPoints · checkPoints · … · excluded. 2026-12-24 ~ 26 에 만든 줄은 `CONT` 가 NULL 이고, 2026-12-27 부터 만든 줄의 `CONT` 는 학력 · 경력 요약 `{ headline, career[{ label, text }] }` 다(지원자마다 AI 를 한 번 부른다. API 명세 18.7. 못 만들었으면 NULL). 모델 이름 · `PROMPT_VER` 는 NULL 이다(상태와 그때의 첨부파일도 이 줄에 적는다. 핵심 이력 · 검증해야 할 내용은 `ITV_EXP_TYPE_RPT` 에 있고 그 줄의 `PROMPT_VER` 가 `new-agent-report-v1` 이다). `excluded` 는 그전에 만든 줄에만 있다), 실패 까닭, 모델 이름, 지시문 판 `PROMPT_VER`(2026-12-15), 만든 까닭 `CRT_CAUSE`(FIRST · ATTACHMENT_CHANGED · MANUAL · PREVIOUS_INTERVIEW: 기술면접의 AI 리포트가 끝나 HR면접 것을 다시 만듦. 2026-12-21), 지금 쓰는 줄 `CUR_YN`(지원자마다 하나. 다 만든 줄만. 서버가 지킨다), 만든 때. 다시 만들면 새 줄, 다시 시도하면 같은 줄을 고친다. "다시 만들 것" 칸은 없다(다시 추출이 끝나면 바로 다시 만든다. `ExpAutoGeneration`) | `APLCNT_NO` · (`GEN_STAT`, `NEXT_ATMPT_DT`) |
| `ITV_EXP_PRE_RPT_ATCH` | `experienced.generation.entity.ExpPreInterviewReportAttachment` | 사전 리포트 × 그때의 첨부파일. 기본 키 (`PRE_RPT_ID`, `ATCH_ID`). 파일 이름, 쓰임 `USE_STAT`(USED · FAILED · LOW · DOWNLOAD_FAILED), 쓴 추출 회차 `USED_EXTR_RND`(USED 일 때만). Agent 를 부르기 직전에 적는다(다시 시도하면 그때의 것으로 다시 적는다). 가장 최근 사전 리포트의 이 줄들과 지금의 첨부파일이 다르면 다시 만든다 | `ATCH_ID` |
| `ITV_EXP_TYPE_RPT` | `experienced.generation.entity.ExpKindReport` | 경력 면접 종류별 리포트(지원자 · 에이전트마다. 다시 만들면 줄이 는다. 2026-12-15 사용자 결정: 경력도 신입과 같은 구조). 사전 리포트(공통 부분) 다음에 만든다. 질문은 2026-12-24 부터 이 리포트의 확인할 점에서 만들지 않는다(Agent 가 지원자 정보를 읽어 따로 만든다. 묶음의 `TYPE_RPT_ID` 는 그때의 리포트를 가리킬 뿐이다). 요약 · 확인할 점은 JSON 칸 `SUMM_ITM` · `CHK_PNT`(신입과 같다. 2026-12-15 표 `experienced_check_point` 를 없앴다). 학력 · 경력 요약 `CARR_SUMM` 도 신입과 같다. ID `EKR…`, 상태 · 시도 · 지금 쓰는 줄은 사전 리포트와 같다. 쓴 공통 리포트 `PRE_RPT_ID`, 지시문 판 `PROMPT_VER`, 만든 까닭(FIRST · ATTACHMENT_CHANGED · MANUAL · PREVIOUS_INTERVIEW) **2026-12-24(새 Agent 로 옮김)**: 칸은 그대로 두고 넣는 모양만 바꿨다(신입과 같다). 새로 만든 줄은 `CARR_SUMM` 에 핵심 이력, `CHK_PNT` 에 검증해야 할 내용을 넣고 `SUMM_ITM` · `AI_MODEL_NM` 은 비운다. 이 줄이 면접 종류마다 새 Agent 를 부르고, 공통 줄 `ITV_EXP_PRE_RPT` 는 상태와 그때의 첨부파일, 학력 · 경력 요약(`CONT`. 2026-12-27. 18.7)을 적고 `AI_MODEL_NM` · `PROMPT_VER` 는 늘 NULL 이다. 그전에 만든 줄은 앞의 모양 그대로다. | `APLCNT_NO`, `AGENT_ID`, `PRE_RPT_ID`, (`GEN_STAT`, `NEXT_ATMPT_DT`) |
| `ITV_EXP_QST_MST` | `experienced.generation.entity.ExpQuestionSet` | 경력 지원자 × 에이전트(면접 종류)의 질문을 한 번 만든 것(ID `EQS…`). 기본 · 페르소나 묶음은 `DFLT_QST_SET_ID`(페르소나 묶음이 바꾼 기본 묶음. NULL = 기본 묶음)로 가른다(만든 쪽 칸 `creator_kind` · 면접위원 묶음과 그 사번 칸은 2026-12-15 에 없앴다), 페르소나, 쓴 사전 리포트 · 면접 종류별 리포트 `TYPE_RPT_ID`(2026-12-15), 목표 질문 수(1 ~ 20. 2026-12-29 앞에는 10까지), 결과 `GEN_RSLT`(RUNNING · RETRY · OK · SHORT · FALLBACK · FAILED), 시도 횟수 · 마지막 시도 · 다음 시도, 실패 까닭, 모델 이름 · 지시문 판 `PROMPT_VER`(2026-12-24 부터 `new-agent-questions-v1` 이고 모델 이름은 비어 있다. 새 Agent 는 대체 질문을 만들지 않아 `FALLBACK` 은 앞 방식의 대체 질문을 옮겨 적은 묶음에만 나온다), 만든 까닭, 지금 쓰는 줄 `CUR_YN`((지원자, 에이전트, 페르소나 묶음의 페르소나)마다 하나), 만든 때. 유형에 맞는 면접 종류마다 만든다(면접 일정이 없어도 만든다. 2026-12-17. 앞에는 일정이 맞춰진 면접 종류만 만들었다). 면접과는 잇지 않는다((지원자, 에이전트)로 맞춘 일정에서 찾는다). 고른 질문 · 예상 꼬리 질문만 다시 만들면 범위가 `SELECTED` 이고 `BASE_QST_SET_ID` 가 바탕 묶음을 가리킨다(2026-12-06. 2026-12-09 부터 다른 스레드에서 만든다) | (`APLCNT_NO`, `AGENT_ID`) · `AGENT_ID` · (`GEN_RSLT`, `NEXT_ATMPT_DT`) · `PRE_RPT_ID` · `BASE_QST_SET_ID` · `PERSONA_ID` |
| `ITV_EXP_QST_DTL` | `experienced.generation.entity.ExpQuestion` | 묶음의 질문과 예상 꼬리 질문(ID `EQI…`). 꼬리 질문은 `PRNT_QST_ID` 로 질문을 가리킨다. 질문 유형 ID · 이름 · 우선순위(만든 때의 것을 옮겨 적는다), 순서, 글(1000자), 대체 질문 여부, 첫 질문 지수 · 예상 답변 유형 · 평가 가이드(2026-12-15), 선정 근거 `RATNL`(2026-12-24. 새 Agent 가 만든 질문만. 꼬리 질문 줄은 비운다). 결과가 나올 때 한꺼번에 넣는다. `COPY_FROM_QST_ID`: 고른 질문만 다시 만들 때 그대로 둔 질문은 새 묶음에 옮겨 적고 이 칸에 원래 질문 ID 를 넣는다. `DFLT_QST_ID`: 페르소나 묶음의 줄이면 짝인 기본 줄. 질문 줄에 페르소나 칸은 없다(페르소나는 묶음에) | `QST_SET_ID` · `PRNT_QST_ID` · `QST_TYPE_ID` · `COPY_FROM_QST_ID` |
| `ITV_EXP_INTV_SESS` | `experienced.room.entity.ExpInterviewSession` | 경력 면접 한 건(면접 키 `EIV…`)의 방. 기본 키는 글자 ID `INTV_SESS_ID`(`ERM` + 날짜 + 경력용 시퀀스). 상태 `SESS_STAT`(CREATED · LIVE · ENDED), 메인 면접위원(마이크 입장권을 받은 사람)의 ID(`MAIN_INTVR_ID`), 시작 · 끝낸 때와 사람, 다시 받아 적은 모델. 면접 방 API 가 바로 쓴다(`ExpRoomService`. API 명세 17장). 면접 하나에 방 하나인 것은 서버가 지킨다(방을 열 때 그 면접 일정 줄을 잠근다 `ExpRoomAccess.lock`) | `INTV_ID` |
| `ITV_EXP_INTV_UTTR` | `experienced.room.entity.ExpInterviewUtterance` | 받아 적은 말 한 토막(`EUT`). 방 안의 (받아 적은 곳 `TRNSCR_SRC` LIVE · POST, 순번)이 겹치지 않는다. 글은 1000자까지(넘으면 자른다). `QST_ID` 는 Agent 가 맞춘 준비된 질문(`EQI`. 설계의 참조 대상. 채택한 추천 `EFR` 이나 모르는 ID 면 비운다. 2026-12-06). Agent 콜백이 바로 쓴다(`ExpRoomCallbacks`). 다시 받아 적은 말(POST)이 오면 그것을 쓰고, 그 뒤에 늦게 온 실시간 말은 버린다. 보관 기간 없음 | (`INTV_SESS_ID`, `TRNSCR_SRC`, 순번) · `QST_ID` |
| `ITV_EXP_FLW_RCMD` | `experienced.room.entity.ExpFollowUpRecommendation` | AI 가 추천한 꼬리 질문(`EFR`). Agent 콜백이 바로 넣는다. 출처 `ORGN_TYPE`(ANSWER · PREPARED. PREPARED 는 메인 면접위원 목록의 예상 꼬리 질문 `PREP_QST_ID` 를 가리킨다), Agent 의 추천 번호 `AGENT_RCMD_KEY`(방 안에서 같은 번호를 다시 받으면 새로 넣지 않는다. 서버가 지킨다), 모델 이름 `AI_MODEL_NM`(Agent 가 보낸 `model`) · 지시문 판 `PROMPT_VER`(`follow-up-v1`. 2026-12-15) | `INTV_SESS_ID, AGENT_RCMD_KEY` · `UTTR_ID` · `QST_ID` · `PREP_QST_ID` |
| `ITV_EXP_FLW_ADPT` | `experienced.room.entity.ExpFollowUpAdoption` | 면접위원이 추천을 채택한 것. 기본 키 (`RCMD_ID`, `USR_ID`). 채택은 면접위원마다 따로다. `ADPT_MTHD` CLICK · SPOKEN(`POST /follow-ups/{EFR}/use`). 같은 채택이 겹쳐 들어와도 한 줄이다(그 면접 일정 줄을 잠근다) | - |
| `ITV_EXP_QST_ASK` | `experienced.room.entity.ExpQuestionAskedMark` | 면접위원마다의 물었음 표시(`EAM`). 질문(`EQI`) 또는 채택한 추천(`EFR`)마다 한 줄. `PATCH /questions/{id}` 와, Agent 가 맞춘 질문(메인 면접위원의 것)이 넣는다. 표시를 끄면 줄을 지운다(`ExpRoomQuestions`, `ExpRoomService`). 면접위원마다 한 질문에 한 줄인 것은 서버가 지킨다(그 면접 일정 줄을 잠근다) | `USR_ID, QST_ID` · `USR_ID, RCMD_ID` · `QST_ID` · `RCMD_ID` |
| `ITV_EXP_INTV_RPT` | `experienced.report.entity.ExpInterviewReport` | 경력 면접 한 건의 AI 리포트. 기본 키 `INTV_ID`. 상태 `RPT_STAT`(PENDING · RUNNING · RETRY · SUCCEEDED · FAILED · SKIPPED), 내용 `CONT`(CLOB), 모델, 지시문 판 `PROMPT_VER`(`interview-report-v4`. 2026-12-25: 리포트 작성 설정대로 쓴다), 시도 횟수 · 마지막 시도 · 다음 시도, 실패 까닭, 만들지 않은 까닭 `SKIP_RSN`(NO_AGENT · AGENT_OFF · LIVE_OFF). 방이 끝나면 넣고 `ExpReportWork` 가 조건을 단 고치기로 가져가 만든다. 관리자 > 경력 > AI 리포트와 면접위원 화면이 읽는다 | `RPT_STAT, NEXT_ATMPT_DT` |
| `ITV_EXP_MAIL_SEND` | `experienced.report.entity.ExpMailDelivery` | AI 리포트를 면접위원에게 보내는 메일. 기본 키 (`INTV_ID`, `USR_ID`). 상태 · 시도 횟수 · 마지막 시도 · 다음 시도 · 실패 까닭 · 보낸 때 · 받는 사람 주소 `RCPT_EMAIL`(보낼 때 사내 사람 정보에서 읽어 남긴다. 2026-12-06. `_ENC` · `_HASH` 칸이 있고 지금은 비어 있다). 제목 · 본문은 두지 않는다. `ExpMailWork` 가 넣고 보낸다([mail.md](mail.md)) | `SEND_STAT, NEXT_ATMPT_DT` |
| `ITV_EXP_JD_MST` | `experienced.generation.entity.ExpJobDescription` | 경력 JD(직무기술서. 2026-12-18 사용자 결정). JD 하나가 한 줄: JD 고유코드(`JOB_NO`), 사업부(`DEPT_CD` → 사내 `DEPARTMENT.DEPT_CODE`. 채용 시스템이 준 값을 그대로 두고 `DEPARTMENT` 에 있는지는 확인하지 않는다), 대 · 중 · 소직무 코드와 이름, 담당업무 · 필요역량 · 우대역량. 기본 키는 우리 ID(`EJD…`), `JOB_NO` 는 일반 칸이라 겹침은 넣는 쪽이 확인한다. 세 글 칸은 `VARCHAR2(4000 BYTE)`(한글 약 1333자. 1000자 규칙의 예외)이고 넘으면 자르지 않고 멈춘다. 지원자(`ITV_EXP_APLCNT_MST`)의 같은 이름의 코드 넷(`DEPT_CD` · `LRG_JOB_CD` · `MID_JOB_CD` · `SML_JOB_CD`)으로 맞춘다. **쓰는 곳**(2026-12-18 사용자 결정. 2026-12-24 바뀜. `experienced.generation.service.ExpJobDescriptions` → `ExpAgentLookup.jobDescription`): Agent 가 기술면접의 사전 리포트 · 질문을 만들 때 `GET /internal/v1/jobs/{지원자 번호}/jd` 로 읽어 간다(API 명세 18.3 · 18.5). 요청에는 싣지 않는다. 코드 넷이 **모두** 같은 JD 만 맞고, 지원자의 코드가 비었거나 맞는 JD 가 없으면 지원부서 이름만 준다(글은 비어 있다). 여럿이면 수정일이 가장 늦은 것. 지운 JD(`DEL_YN = Y`)는 쓰지 않는다. HR면접에는 쓰지 않는다. 면접 중 · 면접 뒤 리포트에는 싣지 않는다(`jdText` 는 늘 빈 글). 이미 만든 리포트 · 질문은 JD 가 바뀌어도 그대로다. 실제 JD 는 사내에서 엑셀로 관리하다 직접 넣는다(넣는 화면 · API 는 없다) |
| `ITV_EXP_APLCNT_IMP` | `experienced.sync.entity.ExpImport` | 경력 불러오기 기록. 지원자 정보 받기 · 면접 일정 받기가 따로 한 줄씩이다(`IMP_TYPE` APPLICANT · SCHEDULE. 2026-12-17. 수정된 지원자 수 `UPD_APLCNT_CNT`). 기본 키는 글자 ID `IMP_ID`(`EXI` + 날짜 + 경력용 시퀀스). 상태 `IMP_STAT`(RUNNING · SUCCEEDED · FAILED), 실패한 까닭, 수 여덟(받은 · 새로 받은 · 수정된 · 건너뛴 · 유형 없는 지원자, 새 첨부파일, 받은 면접 일정, 일정 알림. 끝날 때 채우고 실패하면 NULL), 끝난 때. 등록아이디가 사람 ID 면 버튼, SYSTEM 이면 작업. 불러오는 중인 줄은 하나뿐이다(서버 검사 `ExpImports`) | 기본 키 |
| `ITV_EXP_APLCNT_IMP_RSLT` | `experienced.sync.entity.ExpImportResult` | 불러오기 × 받은 지원자 한 명의 결과. 기본 키 (`IMP_ID`, `APLCNT_NO`). `RSLT_CD`(NEW 새로 받음 · UPDATED 수정되어 정보를 바꿈(2026-12-17) · EXISTS 건너뜀), 그때의 이름 `APLCNT_NM`(`_ENC` · `_HASH` 칸이 있고 지금은 비어 있다), NEW 이면 그때 정한 유형 | 기본 키 |

정확한 컬럼은 `db/oracle/schema.sql` 을 본다(자동 생성본).

### 규칙

- 열거형은 이름 문자열(VARCHAR2(20))로 저장한다.
- JSON 모양 데이터는 CLOB 에 JSON 문자열로 저장한다(`JsonNodeConverter`). DB 에서 JSON 내부를 조건으로 조회하지 않는다.
- 시각은 업무 시간대(`app.time-zone`, 기본 Asia/Seoul)의 값으로 TIMESTAMP 에 저장한다(시간대 정보 없음).
- VARCHAR2 는 `(n CHAR)` 로 만들어지고 n 은 1000 이하다. 한글 1000자는 UTF-8 로 3000바이트라 Oracle 한도(4000바이트) 안에 든다.
- 예 · 아니오는 `Y` · `N` 한 글자(VARCHAR2(1))로 저장한다(`YnConverter`).
- **설계와 다른 것(2026-12-15 갱신)**: 설계의 2026-12-09 "질문마다 페르소나" 가운데 질문 줄의 `generated_question_set_id` 는 넣었다가 지웠다(2026-12-15: 읽는 곳이 없고 `COPY_FROM_QST_ID` 를 따라가면 같은 값이다. 늘 비어 있던 `referenced_information` 도 함께 지웠다). 질문 줄의 `PERSONA_ID` 는 넣지 않는다: 면접위원이 다시 만드는 묶음을 없애고(2026-12-15) 페르소나는 페르소나 묶음(`PERSONA_ID` · `DFLT_QST_SET_ID`)에 남긴다. 12/14 설계의 사전 리포트 `AGENT_ID`(공통 줄 · 면접 종류 줄) 대신 면접 종류별 리포트 표를 따로 둔다(`ITV_NEW_TYPE_RPT` · `ITV_EXP_TYPE_RPT`. 2026-12-14 결정). 설계 사본 `docs/db-v2/20261204/` README 에 적었다.
- 코드 그룹 · 코드 표(`common_code_group` · `common_code`)는 2026-12-15 에 없앴다(코드 관리 메뉴를 없앰. API 명세 16장). 프로그램이 값 목록으로 쓰던 지원자 유형 · 페르소나 배지 색은 enum(`agentconfig.dto.ApplicantType` · `persona.dto.BadgeColor`)으로 바꿨고(질문 은행 분야는 질문 은행과 함께 없앴다), 화면의 이름 · 색은 frontend `lib/labels.js` 가 정본이다. 사내 옛 DB 의 두 표는 `reset-app-tables.sql` 이 지운다(목록에 남겨 둠).
- 견본 페르소나 다섯 가지는 `ITV_PERSONA_MST` 가 비어 있으면(지움 표시한 줄도 없으면) 서버가 뜰 때 넣는다(모든 프로파일). 2026-12-05에 페르소나 ID 가 숫자에서 글자로 바뀌어, 그 전에 만든 local 의 파일 H2(`data/`)는 표 모양이 맞지 않는다. `data/` 를 지우고(또는 옮겨 두고) 새로 띄운다. local 의 파일 H2(`data/`)에 옛 `IV_PERSONA` 가 남아 있어도 쓰지 않는다.
- 조회 방식(2026-12-04 결정): 저장 · 한 표 조회는 JPA, 두 표 이상을 묶는 목록 · 검색 · 페이지 · 집계는 MyBatis XML 매퍼(`src/main/resources/mapper`)다. 첫 매퍼는 면접위원 권한의 근거(사람마다 마지막 면접일)다(2026-12-06. `experienced.common.mapper.ExperiencedGrantQueryMapper`, `newgrad.common.mapper.NewGradGrantQueryMapper`. 로그인할 때마다 일정 표를 통째로 읽던 것을 `GROUP BY` 한 번으로 바꿨다. 의존성 · 설정 · 폴더도 이때 더했다). 둘째는 면접위원의 내 경력 면접 목록이다(2026-12-06. `experienced.my.mapper.ExperiencedMyQueryMapper` · `ExpMyInterviewList`. 섞은 데이터에서 돌려 보는 테스트는 `ExpMyInterviewListMixedDataTest`. "30일 뒤 숨기기" 규칙이 이 매퍼의 SQL 과 `ExpStore.Snapshot.hidden` 두 곳에 있다: 바꿀 때 함께 고친다). 셋째는 관리자 > 경력 > 면접 일정이다(2026-12-06. `experienced.schedule.mapper.ExperiencedScheduleQueryMapper` · `ExpScheduleList`. 테스트 `ExpScheduleListMixedDataTest`. 한 줄을 만드는 곳은 `ExpScheduleItems` 로 내 면접 목록과 함께 쓴다. 숨기기 규칙이 이 매퍼의 SQL 에도 있다). 이 API 는 2026-12-07 부터 기간(`from` · `to`)과 쪽(`page` · `size`)을 받는다. 하나도 주지 않을 때만 일정 전부가 응답에 실린다. 넷째는 경력 AI 리포트 목록이다(2026-12-06. 끝난 면접만 같은 매퍼의 `findEnded` 로 읽는다. 상태 판정 · 건수 · 페이지는 전과 같은 코드가 한다: 건수가 거르기 전 전체의 것이고, 숨기는 지원자의 면접은 빠져 읽는 줄이 쌓이지 않는다. 테스트 `ExpReportListMixedDataTest`). 다섯째는 경력 지원자 목록이다(2026-12-06. `experienced.applicant.mapper.ExperiencedApplicantQueryMapper` · `ExpApplicantList`. 전체 지원자는 상태를 가르는 좁은 칸만 매퍼로 읽어 건수를 세고, 화면에 보일 쪽의 지원자만 자세히 읽는다. 상태 판정은 전과 같은 코드가 한다. 숨기기 규칙이 이 매퍼의 SQL 에도 있다. 테스트 `ExpApplicantListMixedDataTest`). 여섯째는 면접위원의 내 신입 조 목록이다(2026-12-06. `newgrad.my.mapper.NewGradMyQueryMapper` · `NewGradMyGroupList`. 지우지 않은 시즌에서 내가 면접위원인 조와 그 조의 지원자 · 면접위원만 읽는다(마감한 시즌의 조도 읽어 오고, 볼 수 있는 시즌인지는 `NewGradMyGroupList` 가 거른다. 2026-12-23). 테스트 `NewGradMyGroupListMixedDataTest`). 일곱째는 관리자 > 신입 > 면접 일정이다(2026-12-06. `newgrad.schedule.mapper.NewGradScheduleQueryMapper` · `NewGradStore.scheduleSnapshot`. 지원자는 일정 화면이 쓰는 칸만 읽는다. 테스트 `NewGradScheduleMixedDataTest`). 여덟째는 관리자 > 신입 > 지원자 · 질문 목록이다(2026-12-06. `newgrad.applicant.service.NewGradApplicantList`. 새 매퍼는 없다: 시즌 전체는 일곱째의 좁은 칸과 질문 묶음만 읽어 건수를 세고, 화면에 보일 쪽의 지원자만 지원자 정보를 읽는다. 사전 리포트의 내용은 읽지 않는다. 상태 판정은 전과 같은 코드가 한다. 테스트 `NewGradApplicantListMixedDataTest`). 이것으로 목록 화면은 모두 옮겼다. 옮기기 전에는 표를 통째로 읽어 메모리에서 걸러 데이터가 늘면 무거웠다(2026-12-06 에 쟀다: 지원자 약 1천 명에서 요청 하나가 300MB 가까이, 1만 명에서 3GB 를 잡았다). 옮길 때마다 옛 구현을 옆에 두고 불린 · 섞은 데이터에서 옛 응답과 새 응답이 한 글자도 다르지 않음을 견준 뒤, 옛 구현은 지웠다(2026-12-06). 그때의 테스트는 같은 데이터에서 새 구현을 조건마다 돌려 보는 테스트(`…MixedDataTest`)로 남겼다: 매퍼의 SQL 이 H2 에서 조건마다 실제로 돈다. 지원자 한 명의 팝업 · 찾기 · 내려받기는 2026-12-07 에 좁혔다(아래 두 항목. 이때 매퍼 `newgrad.generation.mapper.NewGradQuestionQueryMapper` 를 더해 조회 매퍼 XML 은 여덟이다). 조 고치기의 저장 · 일정 파일 올리기 · 다시 만들기 예약은 아직 한 시즌을 통째로 읽는다. 재는 도구는 `src/test/java/com/interview/tools/ListScaleProbe`(`LIST_SCALE=1,40,170 ./gradlew test --tests "com.interview.tools.ListScaleProbe"`. 결과는 `build/list-scale.md`), 데이터 불리기는 `src/test/java/com/interview/support/DataMultiplier`, 조회를 또 옮길 때 옛 응답과 새 응답을 견주는 것은 `src/test/java/com/interview/support/ListParity` 다(옛 구현을 옆에 두고 견준 뒤 지운다). 매퍼의 SQL 은 Oracle 19c 와 H2 Oracle 호환 모드 양쪽에서 돌아야 한다. 규칙은 `AGENTS.md` 2.1절, 절차는 skill `add-query-mapper`. 매퍼 XML 의 표 이름은 `TablePrefixTest`, 칸 이름은 `MapperColumnTest` 가 `schema.sql` 과 비교한다(2026-12-17). 별칭과 뜻이 맞는지는 검사되지 않으므로, Oracle 에서 확인할 때 매퍼를 쓰는 화면을 한 번씩 연다.
- 지원자 한 명을 다루는 것은 그 지원자의 줄만 읽는다(2026-12-07. 접수번호 · 지원자 ID 로 `… APLCNT_NO IN (…)`). 대상: 관리자 지원자 팝업과 한 명 다시 만들기 · 고른 질문 다시 만들기 · 다시 추출(신입 `NewGradApplicantService`, 경력 `ExperiencedApplicantService`), 면접위원의 신입 조 지원자 · 물었음 표시(`NewGradMyService`), 경력 면접 화면(`ExperiencedMyService`. 면접위원의 다시 만들기 · 처음 질문으로는 2026-12-15 에, 평가는 2026-12-16 에 없앴다. 면접 키로 지원자를 먼저 찾는다 `ExpStore.forInterview`), 관리자 AI 리포트 상세(`ExperiencedScheduleService.report`), 뒤에서 도는 사전 리포트 · 질문 만들기(`NewGradGeneration`, `ExpGeneration`). 앞 판은 시즌(경력은 전체) 지원자 모두의 지원자 정보 8종을 읽은 뒤 한 명을 골랐다. 신입의 면접 일정은 조와 면접일을 가르는 데 쓰여 시즌 전체를 그대로 읽는다(칸이 적다). 읽은 양은 `NewGradOneApplicantReadTest` · `ExperiencedOneInterviewReadTest` 가 Hibernate 통계로 센다(`support.EntityLoads`).
- 시즌(경력은 전체) 지원자를 훑어 상태 · 건수만 내는 곳은 좁은 칸과 집계만 읽는다(2026-12-07. 데이터가 많을 때 느렸다). 신입 시즌 목록 · 시즌 하나, 면접위원의 조 하나 · 물었음, 면접 일정의 면접위원 · 지원자 찾기 · 내려받기는 지원자를 일정 화면의 칸만 읽고(`NewGradStore.scheduleSnapshot`), 저녁 자동 생성의 남은 수 · 다음 하나 · 예약의 다음 하나 · 질문 내려받기는 질문 묶음만 읽는다(`NewGradQuestions.stateContext`. 접수할 하나는 그 지원자만 다시 읽어 접수한다). 경력 불러오기 카드의 줄 수는 COUNT 한 번이다(`ExperiencedApplicantQueryMapper.countImportView`). 시즌 전체 · 많은 지원자의 질문 수는 묶음과 질문을 묶어 한 번에 센다(`NewGradQuestionQueryMapper.countMainsOfSeason`, `ExperiencedApplicantQueryMapper.countMainsOfCurrentSets`. 앞 판은 묶음 ID 를 500개씩 IN 으로 넘겨 여러 번 셌고 시간 대부분이 여기였다). 경력은 지원자가 IN 한 번의 수(`Chunks.IN_LIMIT`)보다 많으면 질문 묶음 · 면접 방도 한 번에 읽어 거른다. 같은 결과인지는 `ExpImportViewMixedDataTest` · `ExpQuestionCountParityTest` · `NewGradOneApplicantReadTest` 가 본다.
- 경력의 숨기기 · 잠금이 보는 "마지막 면접일"은 맞춰진 일정(`MATCH_STAT` = `MATCHED`)만으로 센다(2026-12-07. 새 구상 `experienced-db.md` 2절 4번). 겹친 일정 · 없는 면접 종류의 일정만 있는 지원자는 숨기지 않는다. 같은 규칙이 매퍼 셋(`ExperiencedScheduleQueryMapper` · `ExperiencedApplicantQueryMapper` · `ExperiencedMyQueryMapper`)과 `ExpStore.Snapshot` 에 있어 함께 고친다.
- 경력 일정 화면의 면접 종류는 일정 줄의 `AGENT_ID`(불러올 때 맞춰 저장한 것)로 찾는다(2026-12-07). 면접 방 · 질문이 그 값을 쓰므로 화면도 같은 것을 보인다. `AGENT_ID` 가 빈 줄(맞추지 못한 일정)만 에이전트 유형(`ExpTypes.agentType`) + 면접 종류 코드로 찾는다. 지원자 줄이 없는 일정은 찾지 않는다(2026-12-29).
- (지난 기록. 면접위원의 다시 만들기 · "처음 질문으로"는 2026-12-15 에 없앴다) 면접위원의 "처음 질문으로"는 다시 만든 질문 묶음을 지우지 않고 지난 줄(`CUR_YN` = N)로 둔다(2026-12-07. 신입 · 경력. 새 구상 `new-grad-generation-db.md` 2절 6번). 질문 줄도 그대로다. 신입은 그 묶음의 질문에 한 물었음 표시만 지운다. 그래서 다시 만든 횟수는 이어서 세고, 지난 묶음이 쓴 에이전트 · 페르소나는 쓰인 것으로 남는다.
- 시퀀스 넷의 설정(1 ~ 99,999,999, 순환, 캐시 20. 새 구상 `sequences.md`)은 `schema.sql` 이 아니라 `design-constraints.sql` 의 첫 묶음(`ALTER SEQUENCE` 네 줄)이 넣는다(2026-12-07). `schema.sql` 은 Hibernate 가 `start with 1 increment by 1` 로만 만들기 때문이다. 서버도 번호를 8자리로 맞추므로(`DatedIdGenerator`) 이 문장을 돌리기 전에도 ID 는 깨지지 않는다.
- `ITV_PERM_ASGN` 의 `PERM_CD` 인덱스는 뺐다(2026-12-07. 설계에 없다).
- (지난 기록. 코드 표와 `CodeDefaults` 는 2026-12-15 에 없앴다) 처음 코드에 새 코드가 생기면, 이미 있는 그룹에도 서버가 뜰 때 그 코드만 끝 순서로 더한다(2026-12-07). 있는 코드는 건드리지 않고, 지움 표시한 그룹 · 코드는 되살리지 않는다.
- 마감한 신입 채용 시즌을 지우는 30일은 면접 종료일(`INTV_END_DT`. 직접 마감해도 그대로. 일정 없이 마감했으면 마감한 날)부터 센다(2026-12-15. 그전에는 마감한 때부터 세어 목록에서만 뺐다).
- 질문 은행 표(`question_bank`)는 2026-12-15 에 없앴다(화면 · API 명세 9.5 · 경력 면접 방 context 의 `questionBank` 도 함께). 사내 옛 DB 의 표는 `reset-app-tables.sql` 이 지운다(목록에 남겨 둠). local 시드(`LocalSeedRunner`)는 질문 유형 견본만 넣는다.
- 2026-12-06 전에 만든 local 의 파일 H2(`data/`)에는 걷어낸 `IV_` 표가 남아 있다. 쓰지 않지만 Oracle 과 맞추려면 `data/` 를 지우고 새로 띄운다. dev/prod 의 처음 관리자는 `INITIAL_ADMINS`(`app.permission.initial-admins`)로 넣고, 그 뒤는 관리자 화면(`/admin/users`)과 면접 일정이 권한 줄을 만든다. 사람 정보는 같은 DB 계정의 사내 `USERS` · `DEPARTMENT` 를 읽는다(아래 "사내 표").

### 사내 표 (USERS · DEPARTMENT. 2026-12-18)

두 표의 정의 · 읽는 법 · 가리키는 우리 칸 · 사내 확인할 것을 모은 문서는 [inhouse-hr-tables.md](inhouse-hr-tables.md) 다.

- 사내 인사 시스템의 사람 · 부서 표다. 우리는 **읽기만** 한다(`user.service.DbPersonDirectory`, `app.hr.mode=db`). 정의(칸 · 길이 · 설명)는 사용자가 주었고 정본은 `db/oracle/inhouse/hr-tables.sql`, 규칙은 새 구상 `db-v2/20261204/system-db.md` 1절이다.
- 표 · 칸 이름은 사내 그대로다(명명 규칙 `ITV_` … 를 따르지 않는다). 환경 접두사는 우리 표처럼 붙는다: 운영 `USERS` · `DEPARTMENT`, 개발 DB · 로컬 `DEV_USERS` · `DEV_DEPARTMENT`.
- **우리 스크립트에는 없다**: `schema.sql` · `design-constraints.sql` · `reset-app-tables.sql` 은 이 두 표를 만들거나 지우지 않는다. 엔티티(`user.entity.HrUser` · `HrDepartment`)에 `@InhouseTable` 을 붙여 스키마 만들기와 그 검사에서 뺀다. 칸 이름 · 길이가 스크립트와 같은지는 `InhouseTableTest` 가 본다.
- **개발 DB**: `./gradlew generatePrefixedSchema` 가 `build/db/oracle-prefixed` 의 `inhouse` 폴더에 만든 판(`DEV_USERS` · `DEV_DEPARTMENT`)으로 사람이 만들고 데이터를 넣는다. 표가 없으면 서버가 뜰 때 `validate` 에서 멈춘다.
- **운영 DB**: 이미 있는 표를 그대로 읽는다. 이 스크립트를 돌리지 않는다.
- **로컬 · 테스트(H2)**: Hibernate 가 엔티티로 표를 만들고, 표가 비었으면 `user.service.HrSampleSeed` 가 지어낸 견본(`resources/people/sample-people.tsv` · `sample-departments.tsv`)을 넣는다. 재직이 아닌 견본(휴직 `T9103` · 퇴직 `T9104`)도 있다.
- 재직(`STATUS = '0'`) · 휴직(`'3'`)인 사람만 사람으로 본다(2026-12-19 휴직자는 재직처럼). 퇴직은 로그인하지 못하고 이름 자리에 `-` 가 보인다.
- **사람은 녹스아이디로 찾는다**(2026-12-18 사용자: 사내 시스템이 계정을 녹스아이디로 넘긴다). 우리 표의 직원 칸(`USR_ID` · `REG_ID` · `UPD_ID` · `STRT_ID` · `END_ID` · `MAIN_INTVR_ID` · `RECRTR_ID` · `REGEN_REQ_ID`. 2026-12-19 에 `EMP_NO` · `…_EMP_NO` 를 `USR_ID` · `…_ID` 로 바꿨다)에는 녹스아이디가 들어가고 `USERS.KNOX_ID` 와 맞춘다. 계정을 넣을 때는 밖에서 받은 글자를 그대로 넣지 않고 사내 USERS 에서 찾은 녹스아이디(USERS 의 값)만 넣고, 이름 · 부서 · 메일은 저장하지 않고 그 ID 로 USERS 에서 읽는다(2026-12-19 사용자 규칙. 넣는 곳은 테스트 `tools/AccountColumnWriteTest` 의 목록에 있어야 한다. `docs/inhouse-hr-tables.md` 4장). 사람으로 보는 것은 재직 · 휴직자다(2026-12-19). 칸 길이는 75자다. 경력 뷰 · 신입 면접위원 파일도 녹스아이디를 받는다(빈 줄이 있으면 멈춘다). 로컬 견본은 `E1001` 같은 값이 사내 `USERS.KNOX_ID` 이고 `USERS.EMP_NO` 는 지어낸 숫자다.

### 주기 작업의 잠금 표 (SHEDLOCK. 2026-12-22)

서버가 여러 대여도 한 대만 돌아야 하는 주기 작업이 이 표의 줄을 먼저 차지한다(`common.JobConfig`. 작업 목록은 [architecture.md](architecture.md) 5장).

- ShedLock 라이브러리(`net.javacrumbs.shedlock` 4.48.0)가 정한 표다. 사내에서 받은 기본 레포가 이 라이브러리를 쓰고, 표도 사내의 우리 스키마에 이미 있다(2026-12-22 사용자 확인). 라이브러리가 읽고 쓰고, 우리 코드는 이 표를 직접 읽지도 쓰지도 않는다.
- 작업 하나가 한 줄이다. 줄은 서버가 넣는다.

  | 칸 | 종류 | 뜻 |
  | --- | --- | --- |
  | `NAME` | VARCHAR2(100) | 잠금 이름. 기본 키 |
  | `LOCK_UNTIL` | TIMESTAMP | 이 시각까지 잠겨 있다. 지났으면 누구나 차지할 수 있다 |
  | `LOCKED_AT` | TIMESTAMP | 마지막으로 잠근 시각 |
  | `LOCKED_BY` | VARCHAR2(255) | 마지막으로 잠근 서버 이름(`APP_INSTANCE_ID`. 기본은 호스트 이름) |

- **시각은 UTC 다**(Oracle. DB 의 시계로 적는다): 업무 시간대(한국)보다 9시간 이르게 보인다. 서버끼리 시계가 달라도 어긋나지 않게 하려는 것이다. 로컬 · 테스트의 H2 에서는 DB 의 현재 시각이다.
- **줄을 손으로 지우지 않는다.** 서버는 줄이 있다고 기억하고 있어, 지우면 서버를 다시 띄울 때까지 그 작업이 돌지 않는다. 잠금을 풀어야 하면 `LOCK_UNTIL` 을 지난 시각으로 고친다.
- 표 · 칸 이름은 라이브러리가 정한 그대로다(명명 규칙 `ITV_` … 를 따르지 않는다). 환경 접두사는 우리 표처럼 붙는다: 운영 `SHEDLOCK`, 개발 DB · 로컬 `DEV_SHEDLOCK`. **개발과 운영이 표를 같이 쓰면 안 된다**: 같은 DB 계정을 쓰므로(아래 "운영과 개발이 DB 를 같이 쓴다") 개발 서버가 잠근 동안 운영 서버가 그 작업을 건너뛴다.
- **우리 스크립트에는 없다**(사내 표와 같은 방식): 엔티티 `common.SchedulerLockRow` 에 `@InhouseTable` 을 붙여 `schema.sql` · 설계 제약 · `reset-app-tables.sql` 과 그 검사에서 뺀다. 개발 DB 용 정의는 `db/oracle/inhouse/shedlock.sql`, 칸이 엔티티와 같은지는 `InhouseTableTest` 가 본다.
- **개발 DB**: `./gradlew generatePrefixedSchema` 가 `build/db/oracle-prefixed` 의 `inhouse` 폴더에 만든 판(`DEV_SHEDLOCK`)으로 사람이 만든다. **운영 DB**: 이미 있는 표를 쓴다. dev · prod 는 표가 없거나 칸이 다르면 서버가 뜰 때 `validate` 에서 멈춘다. **로컬 · 테스트(H2)**: Hibernate 가 엔티티로 만든다.
- **사내에서 확인할 것**(외부에서는 볼 수 없었다): ① 기본 레포의 ShedLock 버전(다르면 `build.gradle` 의 두 줄을 그 값으로), ② 기본 레포에 잠금 설정(`@EnableSchedulerLock` · `LockProvider` 빈)이 이미 있는지와 그 표 이름(있으면 우리 `JobConfig.lockProvider` 는 물러나게 되어 있지만 설정이 읽히는 순서에 달렸으므로 한쪽만 남긴다. 그쪽이 접두사 없는 `SHEDLOCK` 을 쓰면 개발과 운영이 겹친다), ③ 표의 실제 칸 이름 · 종류(위 표와 같은지. `LOCKED_AT`), ④ `DEV_SHEDLOCK` 이 없으면 만들기. 실제 Oracle 에서는 돌려 보지 못했다.

## 2. local: H2 (Oracle 호환 모드)

```
jdbc:h2:file:./data/interview;MODE=Oracle;DEFAULT_NULL_ORDERING=HIGH;AUTO_SERVER=TRUE
```

- `MODE=Oracle`: Oracle 문법·동작에 가깝게 한다. `DEFAULT_NULL_ORDERING=HIGH`: NULL 정렬을 Oracle 처럼(오름차순에서 맨 뒤).
- 방언은 `com.interview.common.H2OracleModeDialect`: H2 방언에서 페이지 문법만 `offset ? rows fetch next ? rows only` 로 바꾼 것이다(Oracle 호환 모드의 H2 가 `limit ?` 를 받지 않는다).
- H2 는 Oracle 이 아니다. 호환 모드로도 못 잡는 것: 빈 문자열 = NULL, VARCHAR2 4000바이트 한도, 식별자 30자 한도(12.1 이하), `IN` 1000개 한도. 이것들은 AGENTS.md 의 규칙과 `OracleSchemaTest` 로 막는다.

## 3. Oracle 로 전환 (dev / prod)

1. **스키마 만들기**: `db/oracle/schema.sql` 을 대상 스키마에서 실행한다(시퀀스 → 테이블 → 인덱스). 이어서 `db/oracle/design-constraints.sql` 을 실행한다(2026-12-06): 새 DB 설계(`docs/db-v2/20261204/*.sql`)에는 있고 엔티티로는 적을 수 없어 `schema.sql` 에 없는 시퀀스 설정 4개 · 칸의 기본값(DEFAULT) 82개 · CHECK 212개 · 인덱스 4개와 표 · 칸 설명(COMMENT) 935개다(2026-12-28 기준. 유니크 인덱스는 없다. **외래 키도 걸지 않는다**: 2026-12-22 결정. 다른 표를 가리키는 칸 66개는 이 파일에 `-- 참조(제약 없음)` 주석으로만 적혀 있다). 표가 비어 있을 때 돌린다.
2. **환경변수**: `SPRING_PROFILES_ACTIVE=dev`(또는 `prod`), `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`. 개발(dev)은 표 이름에 `DEV_` 가 붙으므로 스크립트도 접두사를 붙인 판을 돌린다(아래 "운영과 개발이 DB 를 같이 쓴다").
3. 앱은 `ddl-auto=validate` 로 뜬다. 테이블·컬럼이 엔티티와 다르면 시작하지 못한다(오류 메시지에 어긋난 컬럼이 나온다).
4. 드라이버는 `ojdbc8`(Spring Boot 가 버전을 관리), 방언은 `Oracle12cDialect`(12c 이상의 `fetch first` 페이지 문법을 쓴다. 11g 면 `application-dev.yml` 의 `database-platform` 을 `Oracle10gDialect` 로 바꾼다).

이 PC 에 Oracle 이 없어 실제 Oracle 에서의 실행(스키마 생성, validate, 쿼리)은 **확인하지 못했다**. 반입 후 가장 먼저 확인할 것이다.

### schema.sql 을 다시 만드는 법

```bash
./gradlew generateOracleSchema
```

- `src/test/java/com/interview/tools/OracleSchemaGenerator` 가 엔티티를 스캔해 Hibernate 의 스키마 생성 결과를 Oracle 방언으로 출력한다. DB 연결이 필요 없다.
- **칸 순서**(2026-12-16 사용자 결정): 설계 SQL 의 순서를 그대로 따른다. 기본 키 → 다른 표를 가리키는 칸(지원자 · 면접위원 번호 포함) → 구분자(유형 · 종류 · 상태 · 사용 여부 등) → 나머지 → 등록아이디 · 등록일 · 수정아이디 · 수정일 · 삭제 유무. 새 칸은 설계 SQL 의 맞는 자리에 넣는다(`OracleSchemaTest.columnsFollowTheAgreedOrder`). 엔티티의 필드 순서와는 상관없다.
- 복합 기본 키의 칸도 설계 SQL 의 순서로 적는다(2026-12-16). Hibernate 는 알파벳순으로 적어, 그대로 두면 앞 칸(면접 키 · 채용 시즌 등)으로 찾는 조회가 인덱스를 타지 못한다. 로컬 · 테스트 H2 는 Hibernate 가 만든 순서 그대로다.
- 엔티티를 바꾸고 다시 만들지 않으면 `OracleSchemaTest.schemaFileIsUpToDate` 가 실패한다.
- 이 파일에는 표 접두사가 없다(운영용). 개발 DB 에는 `./gradlew generatePrefixedSchema` 로 만든 판을 돌린다(아래 "운영과 개발이 DB 를 같이 쓴다").

### 참조 점검 (check-references.sql)

외래 키가 없으므로(2026-12-22) 부모 없는 줄은 이렇게 막고 찾는다.

| 언제 생기나 | 무엇이 맡나 |
|---|---|
| 화면 · Agent 가 없는 ID 를 보냄 | 서버가 저장 전에 찾아 본다. 새 기능도 밖에서 받은 ID 는 꼭 확인한다 |
| 자식이 있는 부모를 지움 | 서버는 부모 줄을 실제로 지우지 않고 지움 표시(`DEL_YN = 'Y'`)만 한다. 채용 시즌 · 에이전트 · 질문 유형 · 페르소나 · 질문 묶음 · 리포트 · 면접 일정이 그렇다. 실제로 지우는 것은 아무도 가리키지 않는 줄뿐이다. 예외 하나: 받아 적은 말(`ITV_EXP_INTV_UTTR`)은 꼬리 질문 추천의 `UTTR_ID` 가 가리키는 표인데, 다시 받아 적은 말(POST)이 또 오면 먼저 온 POST 줄을 실제로 지운다. 추천은 실시간으로 받아 적은 말(LIVE)만 가리키므로 괜찮다. 추천을 POST 에도 붙이게 되면 이 지우기를 함께 고친다 |
| 코드를 잘못 짬 | 테스트 DB 에만 참조를 외래 키로 건다(`support.DesignConstraintsOnH2`). 그 기능의 테스트가 실패한다 |
| 사람이 SQL 로 넣거나 지움 | `db/oracle/check-references.sql` 을 돌려 찾는다 |

- **점검 SQL**: 참조 66개마다 부모 줄이 없는 줄 수를 센다. 조회만 한다. 결과가 한 줄도 없으면 정상이다. 개발 DB 에는 `./gradlew generatePrefixedSchema` 가 만든 판을 돌린다. `./gradlew generateDesignConstraints` 가 설계 SQL 의 참조 주석에서 만들므로 직접 고치지 않는다.
- **돌릴 때**: SQL 로 자료를 넣거나 지운 뒤, 서버를 반영한 뒤, 운영 중에는 한 달에 한 번.
- **나오면**: 바로 지우지 않는다. 어느 줄인지 보고(점검 SQL 의 그 참조 조건을 그대로 쓴다) 언제 누가 넣었는지(`REG_ID` · `REG_DT`) 확인한 뒤 사람이 고친다.
- **손으로 고칠 때의 차례**: 넣기는 부모부터, 지우기는 자식부터. 끝나면 점검 SQL 을 돌린다.
- 이미 외래 키가 걸린 DB 는 통째로 다시 만들 때 외래 키가 없어진다. 그 전까지 남아 있어도 서버는 똑같이 돈다.

#### 개발할 때 체크리스트

외래 키가 있으면 잘못된 저장이 오류로 멈추지만, 지금은 그대로 저장되고 나중에 화면에서 비어 보인다. DB 가 하던 확인을 서버 코드가 한다.

**저장**
- [ ] 화면 · Agent · 엑셀에서 받은 ID 는 저장 전에 그 줄이 있는지 조회했다. 새로 가리킬 때 지움 표시된 줄은 없는 것으로 본다. 예외: 지원자 번호는 지원자보다 먼저 올 수 있어 막지 않고, 받아 두고 세거나(신입 `orphanRows`) 표시한다(경력 일정 `NO_APPLICANT`)
- [ ] 없을 때 어떻게 할지 정했다: 화면 요청은 오류로 알리고, 받아 적은 말처럼 잃으면 안 되는 것은 ID 만 비우고 저장한다(비우는 예: `ExpRoomCallbacks.keepKnownQuestion`. 이 함수는 지움 표시를 보지 않는다)
- [ ] 부모와 자식을 함께 넣으면 한 트랜잭션으로 묶었다

**지우기**
- [ ] 다른 표가 가리키는 줄은 지움 표시만 한다. `delete` 를 새로 쓰면 설계 SQL 의 `-- 참조(제약 없음)` 주석에서 그 표를 가리키는 곳을 먼저 찾았다. 지원자 표와 신입 조 표는 이 주석에 없으니 `APLCNT_NO` · `GRP_CD` 를 쓰는 표도 찾았다
- [ ] 꼭 실제로 지워야 하면 자식부터 지운다

**조회**
- [ ] `JOIN` 은 짝이 없는 줄을 조용히 뺀다. 빠지면 안 되는 목록은 `LEFT JOIN` 을 쓰고, 부모가 없을 때의 빈 값을 처리했다
- [ ] 지움 표시된 줄을 걸렀다. `LEFT JOIN` 한 표의 `DEL_YN` 은 `WHERE` 가 아니라 `ON` 에 적는다(`WHERE` 에 적으면 짝이 없는 줄이 다시 빠진다). 부모가 지워졌는지도 본다: 채용 시즌을 지우면 시즌 줄에만 지움 표시가 되고 그 아래 줄은 그대로다

**표 · 칸을 더할 때**
- [ ] 가리키는 칸마다 설계 SQL 에 `-- 참조(제약 없음): 표(칸) -> 표(칸)` 주석을 적고, `DesignConstraintsTest` 의 참조 수를 고쳤다. **주석을 빠뜨린 것은 테스트가 알려 주지 못한다.** 코드 검토 때 본다
- [ ] 가리키는 칸에 인덱스가 있다

**테스트**
- [ ] 저장하는 기능은 **없는 ID 를 보내는** 테스트, 지우는 기능은 **자식이 있는 줄을 지우는** 테스트가 있다. 테스트 DB 의 외래 키는 부모 없는 줄을 실제로 쓸 때만 실패하므로, 있는 ID 만 보내면 확인을 빠뜨린 것이 드러나지 않는다
- [ ] 외래 키 오류가 나면 서버 코드를 고쳤다. `withoutForeignKeys` 는 견본을 넣을 때만 쓴다

**SQL 을 직접 돌릴 때**
- [ ] 지우는 SQL 은 서버를 모두 끄고 돌린다. 서버의 저장과 지우기가 겹치면 부모 없는 줄이 남을 수 있다
- [ ] 표를 일부만 다시 만들지 않는다. 예: 에이전트 표만 다시 만들면 ID 가 바뀌어 이미 만든 질문과 일정이 없는 에이전트를 가리킨다
- [ ] 끝나면 점검 SQL 을 돌렸다

**점검 SQL 과 테스트 DB 의 외래 키가 보지 못하는 것**
- 지원자 번호(`APLCNT_NO`)와 신입 조 코드(`GRP_CD`)로 이어진 표. 참조 주석에 없다. 신입은 파일을 어느 것부터든 올릴 수 있어 짝이 없는 줄이 정상일 때도 있다
- 지움 표시된 부모를 가리키는 줄. 부모 줄이 있는지만 본다

### 설계의 제약 · 인덱스 (design-constraints.sql)

```bash
./gradlew generateDesignConstraints
```

- `src/test/java/com/interview/tools/DesignConstraintsGenerator` 가 설계 SQL 과 `schema.sql` 을 견주어, 설계에만 있는 기본값 · CHECK · 인덱스와 표 · 칸 설명을 `db/oracle/design-constraints.sql` 로 만든다. 엔티티나 설계 SQL 을 바꾸고 다시 만들지 않으면 `DesignConstraintsTest.fileIsUpToDate` 가 실패한다.
- **테스트 전체가 이 제약이 걸린 DB 에서 돈다**(`src/test/java/com/interview/support/DesignConstraintsOnH2`. 테스트 프로파일에서 서버가 뜰 때 H2 에 건다). 서버가 설계를 어기는 줄을 쓰면 그 기능의 테스트가 실패한다. 2026-12-06 에 처음 걸었을 때 실제 문제 둘을 찾아 고쳤다: 면접일이 앞당겨진 권한 줄의 끝이 시작보다 앞서는 것(`PermissionService.sync`), AI 리포트 · 메일을 다시 시도하려고 가져갈 때 다음 시도 때를 비우지 않는 것(`ExpInterviewReportRepository.claim`, `ExpMailDeliveryRepository.claim`).
- H2 가 받지 못하는 것은 없다(2026-12-17. 전에는 함수 유니크 인덱스 21개가 Oracle 에서만 걸렸다. 유니크를 모두 빼면서 없어졌다). 칸의 기본값은 H2 문법(`ALTER TABLE … ALTER COLUMN … SET DEFAULT`)으로 바꿔 건다.
- 부모 줄 없이 견본 줄만 넣는 테스트는 `ApiTestSupport.withoutForeignKeys` 로 그 넣기 동안만 외래 키 검사를 끈다. 외래 키는 운영 DB 에 없고 테스트 DB 에만 있다(`support.DesignConstraintsOnH2` 가 설계의 참조 주석을 외래 키로 건다. 2026-12-22). 운영 DB 가 막아 주지 않으므로 서버가 부모 없는 줄을 쓰지 않는지 테스트에서 본다. 서버 코드가 쓰는 줄에는 쓰지 않는다.
- 실제 Oracle 에서는 돌려 보지 못했다(정규식 CHECK 등 Oracle 문법은 설계 SQL 그대로다).
- **엔티티의 인덱스 이름은 설계의 이름과 같게 적는다**(2026-12-07). 견주기가 이름으로 하는 것이라, 이름만 다른 같은 칸의 인덱스가 엔티티에 있으면 두 파일에 함께 들어가고 Oracle 은 같은 칸 목록의 인덱스를 두 번 받지 않는다(ORA-01408. H2 는 받아 줘서 테스트 DB 로는 드러나지 않는다). 전에는 16개 가운데 11개가 그랬다(신입 사전 리포트 2 · 질문 묶음 4 · 질문 2, 경력 면접 방 · AI 리포트 · 메일 발송 하나씩). 엔티티 이름을 설계 이름으로 바꿨고, 만드는 도구는 이름이 달라도 같은 표 · 같은 칸의 인덱스 · 기본 키가 `schema.sql` 에 있으면 그 인덱스를 넣지 않는다. 그런 것이 다시 생기면 `DesignConstraintsTest.designIndexesDoNotRepeatAnIndexTheSchemaAlreadyHasUnderAnotherName` 이 실패한다. 옛 이름으로 이미 만든 스키마가 있다면 그 11개는 이름만 다르다(`ALTER INDEX … RENAME TO …` 로 맞추거나 그대로 둬도 동작은 같다).
- **여러 서버가 같은 줄을 함께 가져가지 않게 하는 것은 조건부 UPDATE 다**(설계 `experienced-db.md` 2절 11번. JPQL `@Modifying`, 바뀐 줄이 1이면 내 것). AI 리포트 · 메일(`claim`), 사전 리포트 · 질문 묶음의 다시 시도(`claimRetry`. 경력 · 신입 넷. 2026-12-07: 전에는 읽고 나서 저장해 서버 둘이 같은 줄을 함께 돌릴 수 있었다. 범위가 `SELECTED` 인 질문 묶음은 다시 시도하지 않는다: 고른 질문 ID 가 그 서버의 메모리에만 있어, 만드는 중인 채 `selected-stale-minutes`(12분)가 지나면 실패로 둔다. 2026-12-10), 경력 첨부파일의 받기(`ExpAttachmentRepository.claim`. 2026-12-07)가 그렇다.
- 경력 첨부파일의 `LAST_ATMPT_DT` 은 받기 · 추출을 시작할 때 적는다(2026-12-07. 전에는 비어 있었다). 추출 중인 채 이 때부터 `app.experienced.extract-stuck-minutes` 가 지난 줄은 실패로 돌리고, 받기 전인 채 오래 남은 줄 가운데 받기를 시작한 적이 없는 것(`LAST_ATMPT_DT` 이 비었다. 받기를 접수한 서버가 멈췄다)은 주기 작업(`ExpExtractRecovery`)이 다시 가져가 받고, 받기를 시작한 적이 있는 것(받다가 멈췄다)은 받기 실패(`DOWNLOAD_FAILED`)로 돌린다(2026-12-07. 시도 횟수 칸이 없어 다시 받게 두면 끝없이 되풀이된다). 받은 원본을 저장소에 두지 못한 것도 받기 실패로 적는다. 받기 실패는 화면의 다시 추출로 파일부터 다시 받는다.
- 받아 적은 말(`ITV_EXP_INTV_UTTR`)은 설계의 CHECK 가 받는 값으로 맞춰 넣는다(`ExpRoomCallbacks`. 2026-12-07): 모르는 화자는 `UNKNOWN`, 모르는 판정 방법 · `NONE` 은 비움, 말이 빈 줄은 넣지 않는다(원문이 비고 보정 글만 있으면 그 글을 원문 칸에 둔다). 원문 칸에 `nullable = false` 는 걸지 않았다(자유 입력 글자 칸. AGENTS.md 2장).

### 이미 운영 중인 DB 를 바꿀 때

`schema.sql` 은 "처음부터 만드는" 스크립트다. 운영 DB 에는 통째로 실행하지 않는다.

**사내 DB 는 통째로 다시 만든다(2026-12-15 사용자 결정 "디비도 많이 변했으니깐 전체 삭제 후 저장할꺼야")**: 아래 "다시 만들기" 순서로 돌린다. 변경 SQL 을 만들지 않는다. 그 전(2026-12-06 ~ 15)의 단계별 변경 SQL `db/oracle/changes/` 21개는 2026-12-15 에 지웠다(git 기록에 있다. 거기에만 있던 칸 설명은 설계 SQL 로 옮겼다).

**다시 만들기**(데이터가 모두 사라진다): **서버를 모두 끈다**(켜 둔 채 만들면 권한 종류 표가 빈 사이에 권한 줄이 먼저 들어갈 수 있다. 외래 키가 없어 DB 가 막지 않는다) → `db/oracle/reset-app-tables.sql`(앱 표 55개와 없앤 옛 표, 시퀀스 넷을 지움. 사내 사용자 · 부서 표는 건드리지 않음. 개발 DB 는 파일 안의 `prefix` 를 `DEV_` 로) → `schema.sql` → `design-constraints.sql` → 앱을 띄운다(에이전트 · 페르소나 · 처음 관리자는 앱이 넣는다) → 신입 JD 를 넣는다(`db/newgrad-jd/newgrad-jd.sql`. 개발 DB 는 `python db/newgrad-jd/make_sql.py DEV_` 로 만든 판. 표를 다시 만들 때마다 다시 넣는다. 경력 JD 는 넣는 스크립트가 이 레포에 없다) → 프롬프트를 넣는다(`db/prompt/prompt.sql`. 개발 DB 는 `python db/prompt/make_sql.py DEV_` 로 만든 판. 넣지 않으면 Agent 가 자기 파일을 쓴다). 표를 더하거나 없애면 이 파일의 목록도 고친다(빠지면 `OracleSchemaTest.resetScriptCoversEverySchemaObject` 가 실패한다. 없앤 표는 목록에 남긴다).

실제 운영을 시작해 운영 데이터를 지켜야 하게 되면, 그때 ALTER 문을 쓰는 방식을 다시 정한다: 엔티티를 고치고 `./gradlew generateOracleSchema` → `git diff db/oracle/schema.sql` 로 차이를 보고 ALTER 문으로 옮긴다. 필수 칸은 NULL 허용으로 더하고 → 값을 채우고 → NOT NULL 로 바꾼다. 칸 이름 바꾸기 · 지우기는 두 번에 나눈다. 배포는 ALTER → 앱.

**경력 면접 종류 코드 바꾸기(2026-12-24)**: 경력의 면접 종류 코드가 `JOB` · `PERSONALITY` 에서 `TECH`(기술면접) · `HR`(HR면접)로 바뀌었다(신입은 그대로). 코드는 에이전트 표(`ITV_AGENT_MST.INTV_TYPE_CD`)와 경력 면접 일정(`ITV_EXP_INTV_SCHD.INTV_TYPE_CD`)에 저장돼 있어, 옛 코드가 든 DB 는 일정과 에이전트가 맞지 않는다. 고치는 SQL 은 두지 않는다: 위와 같이 DB 를 통째로 다시 만든다(개발 PC 의 H2 파일은 `data/` 폴더를 지우고 다시 띄운다). 아래 2026-12-17 의 SQL 은 옛 코드 때의 것이다.

**경력 면접 이름만 바꾸기(2026-12-17)**: 경력의 처음 이름이 HR면접(`PERSONALITY`) · 기술면접(`JOB`)으로 바뀌었다. 이름은 에이전트 표에 저장돼 있어, 이미 값이 든 DB 는 앱을 새로 띄워도 옛 이름 그대로다. 통째로 다시 만들면 새 이름으로 들어가므로 아래 SQL 은 필요 없다. 데이터를 남긴 채 이름만 바꿀 때 돌린다(개발 DB 는 표 이름 앞에 `DEV_` 를 붙인다). 처음 값 그대로인 줄만 바꾸고, 관리자가 고친 이름 · 기준과 신입은 건드리지 않는다. 같은 유형에 새 이름이 이미 있으면 그 에이전트는 건너뛴다. "종합의견" 기준은 이름이 새 이름인 에이전트의 것만 바꾼다(그래서 차례를 지킨다: 이름 → 기준). 이미 만든 리포트의 글은 바뀌지 않는다.

```sql
UPDATE ITV_AGENT_MST a
   SET INTV_TYPE_NM = CASE INTV_TYPE_CD WHEN 'JOB' THEN '기술면접' ELSE 'HR면접' END
 WHERE TRACK = 'EXPERIENCED'
   AND ((INTV_TYPE_CD = 'JOB' AND INTV_TYPE_NM = '직무 면접') OR (INTV_TYPE_CD = 'PERSONALITY' AND INTV_TYPE_NM = '인성 면접'))
   AND NOT EXISTS (SELECT 1 FROM ITV_AGENT_MST b
                    WHERE b.TRACK = a.TRACK AND b.APLCNT_TYPE = a.APLCNT_TYPE AND b.DEL_YN = 'N'
                      AND b.INTV_TYPE_NM = CASE a.INTV_TYPE_CD WHEN 'JOB' THEN '기술면접' ELSE 'HR면접' END);

UPDATE ITV_RPT_ITM
   SET DSCR = CASE DSCR WHEN '직무 면접 전체를 종합한 의견' THEN '기술면접 전체를 종합한 의견' ELSE 'HR면접 전체를 종합한 의견' END
 WHERE (DSCR = '직무 면접 전체를 종합한 의견' AND AGENT_ID IN (SELECT AGENT_ID FROM ITV_AGENT_MST WHERE TRACK = 'EXPERIENCED' AND INTV_TYPE_NM = '기술면접'))
    OR (DSCR = '인성 면접 전체를 종합한 의견' AND AGENT_ID IN (SELECT AGENT_ID FROM ITV_AGENT_MST WHERE TRACK = 'EXPERIENCED' AND INTV_TYPE_NM = 'HR면접'));

-- 옛 이름으로 남은 경력 에이전트. 나오면 같은 유형에 새 이름이 이미 있어 건너뛴 것이다. 화면(에이전트 관리)에서 고친다
SELECT APLCNT_TYPE, INTV_TYPE_CD, INTV_TYPE_NM FROM ITV_AGENT_MST
 WHERE TRACK = 'EXPERIENCED' AND DEL_YN = 'N' AND INTV_TYPE_NM IN ('직무 면접', '인성 면접');

COMMIT;
```

**신입 면접 이름만 바꾸기(2026-12-18)**: 신입의 처음 이름이 기술면접(`JOB`. 앞에는 직무 면접) · 임원면접(`PERSONALITY`. 앞에는 인성 면접)으로 바뀌었다(사용자 지시. 코드는 그대로다). 면접 일정 화면의 이름은 코드(`newgrad.common.service.NewGradKinds`)가 정해 앱을 새로 띄우면 바뀌지만, 지원자 · 질문 화면과 에이전트 관리의 이름은 에이전트 표에 저장돼 있어 이미 값이 든 DB 는 옛 이름 그대로다. 통째로 다시 만들면 새 이름으로 들어가므로 아래는 필요 없다. 그대로 둔 DB 는 화면(에이전트 관리에서 면접 종류 이름 고치기. `PATCH /api/v1/agents/{id}` 에 `{ "name": "기술면접" }`. 신입 유형 셋 × 둘 = 여섯 줄)에서 고치거나 아래를 한 번 돌린다(개발 DB 는 표 이름 앞에 `DEV_`). 관리자가 이름을 고친 줄과 같은 유형에 새 이름이 이미 있는 줄은 건드리지 않는다.

```sql
UPDATE ITV_AGENT_MST a
   SET INTV_TYPE_NM = CASE INTV_TYPE_CD WHEN 'JOB' THEN '기술면접' ELSE '임원면접' END
 WHERE TRACK = 'NEW_GRAD'
   AND ((INTV_TYPE_CD = 'JOB' AND INTV_TYPE_NM = '직무 면접') OR (INTV_TYPE_CD = 'PERSONALITY' AND INTV_TYPE_NM = '인성 면접'))
   AND NOT EXISTS (SELECT 1 FROM ITV_AGENT_MST b
                    WHERE b.TRACK = a.TRACK AND b.APLCNT_TYPE = a.APLCNT_TYPE AND b.DEL_YN = 'N'
                      AND b.INTV_TYPE_NM = CASE a.INTV_TYPE_CD WHEN 'JOB' THEN '기술면접' ELSE '임원면접' END);

-- 옛 이름으로 남은 신입 에이전트. 나오면 같은 유형에 새 이름이 이미 있어 건너뛴 것이다. 화면(에이전트 관리)에서 고친다
SELECT APLCNT_TYPE, INTV_TYPE_CD, INTV_TYPE_NM FROM ITV_AGENT_MST
 WHERE TRACK = 'NEW_GRAD' AND DEL_YN = 'N' AND INTV_TYPE_NM IN ('직무 면접', '인성 면접');

COMMIT;
```

Flyway 같은 마이그레이션 도구는 아직 넣지 않았다([open-questions.md](open-questions.md)).

### 개인정보 암호화를 붙일 때 (사내에서 한다)

2026-12-17 에 개인정보 칸 여덟 곳에 암호문(`_ENC`) · 해시(`_HASH`) 칸을 만들어 두었다(규칙: [db-naming-rule.md](db-naming-rule.md) 2.6절). **지금은 늘 비어 있고 서버는 평문 칸만 쓴다.**

| 표 | 평문 칸 | 값을 넣는 곳 |
|---|---|---|
| `ITV_NEW_APLCNT_MST` | `NM` | `newgrad/applicant/service/NewGradRowMapper`(엑셀 열 → 칸) |
| `ITV_NEW_APLCNT_INFO` · `ITV_NEW_APLCNT_EDU` | `ADVSR` | 위와 같다 |
| `ITV_NEW_APLCNT_SCHD` | `FILE_APLCNT_NM` | `newgrad/schedule/service/NewGradScheduleStore` |
| `ITV_EXP_APLCNT_MST` | `NM` | `experienced/common/service/ExpRows` |
| `ITV_EXP_APLCNT_EDU` | `ADVSR` | `experienced/common/service/ExpRows` |
| `ITV_EXP_APLCNT_IMP_RSLT` | `APLCNT_NM` | `experienced/sync/service/ExpImporter` |
| `ITV_EXP_MAIL_SEND` | `RCPT_EMAIL` | `experienced/report/service/ExpMailWork` |

순서:

1. 평문 칸에 값을 넣는 곳에서 `_ENC` · `_HASH` 도 채운다. 평문을 고치거나 비울 때 두 칸도 함께 바꾼다.
2. **경력 불러오기의 비교를 고친다**(`experienced/sync/service/ExpCompare`). 지금은 수정된 지원자인지를 평문 칸끼리 비교하고 `_ENC` · `_HASH` 칸은 비교에서 뺀다(2026-12-17 사용자 결정). 평문 칸을 지우면 이름 · 지도교수가 비교에서 빠지므로, 우리 쪽의 암호문을 평문으로 풀어 뷰에서 받은 평문과 비교하게 바꾼다(암호문끼리 · 해시끼리 비교하지 않는다. 같은 값이 같은 암호문이 된다는 보장이 없다).
3. 읽는 곳을 `_ENC` 를 풀어 쓰게 바꾼다. 아래 "읽는 곳" 두 표가 전부다(2026-12-17 기준. 그 뒤 늘었을 수 있으니 평문 칸을 지운 뒤 빌드로 한 번 더 확인한다: 남은 SQL 은 `MapperColumnTest` 가 잡는다).
4. **경력 면접 일정의 이름 검색을 다시 만든다**(`ExperiencedScheduleQueryMapper.xml` 의 `LOWER(a.NM) LIKE`). 암호문으로는 이름 일부로 찾을 수 없고 해시로는 똑같은 이름만 찾는다. 어떻게 할지는 정하지 않았다.
5. 화면 · 엑셀 · 메일 · AI 리포트가 제대로 나오는 것을 확인한 뒤 **평문 저장 코드와 평문 칸을 함께 지운다.** 엔티티 · 설계 SQL · 규칙 문서 부록 B 에서 함께 뺀다(skill `add-entity-and-migration`). 신입은 엑셀 열 표(`newgrad-columns.yml`)가 칸 이름으로 값을 넣으므로 함께 고친다(아래 주의).

**읽는 곳 - 조회 SQL** (`src/main/resources/mapper`). 여기서 읽은 이름은 화면 목록 · 일정 · 내려받기로 간다.

| 파일 | 조회 id(칸) |
|---|---|
| `ExperiencedApplicantQueryMapper.xml` | `findApplicants`(`NM`) |
| `ExperiencedMyQueryMapper.xml` | `findMyInterviews`(`NM`) |
| `ExperiencedScheduleQueryMapper.xml` | `nameMatches`(`NM`) · `scheduleColumns`(`NM`) · `findUnscheduled`(`NM`) |
| `NewGradMyQueryMapper.xml` | `findSeats`(`FILE_APLCNT_NM` · `NM`) |
| `NewGradScheduleQueryMapper.xml` | `findApplicants`(`NM`) |

**읽는 곳 - 엔티티(Java)**

| 파일 | 무엇을 | 쓰이는 곳 |
|---|---|---|
| `newgrad/applicant/service/NewGradRowMapper` 의 `toRow` | 신입 이름 · 지도교수 | 신입 지원자 정보 전체. 엑셀 열 표의 칸 이름으로 읽고 쓴다 |
| `newgrad/common/service/NewGradStore` · `newgrad/schedule/service/NewGradScheduleStore` | 파일에 적힌 이름 | 신입 일정 화면. `NewGradScheduleStore` 는 **일정을 다시 올릴 때 옛 값과 비교**하는 데도 쓴다 |
| `experienced/common/service/ExpRows` | 경력 이름 · 지도교수 | 경력 지원자 정보 전체 |
| `experienced/sync/service/ExpImporter` | 불러온 지원자 이름 | 경력 불러오기 결과 화면 |
| `experienced/report/service/ExpMailWork` | 경력 이름 | 리포트 메일의 제목 · 본문 |

- 옛 값과 비교할 때 암호문끼리 비교하지 않는다. 같은 이름도 암호화할 때마다 암호문이 달라지는 방식이면 늘 다르다고 나온다. 해시나 푼 값으로 비교한다.
- `newgrad-columns.yml` 의 `column: NM` 을 `NM_ENC` 로만 바꾸면 **평문이 `NM_ENC` 에 들어간다**(오류도 나지 않는다). `NewGradRowMapper` 에서 암호화하고 푸는 처리를 함께 넣는다.

**지원자 이름 `NM` 두 칸(`ITV_NEW_APLCNT_MST` · `ITV_EXP_APLCNT_MST`)은 조심한다.** 값이 꼭 있어야 하는 칸(`NOT NULL`)이라, 5번에서 저장 코드만 지우고 칸을 남기면 지원자 저장이 모두 실패한다. 나머지 여섯 칸은 비어 있어도 된다.

| 단계 | `NM`(평문) | `NM_ENC`(암호문) | 저장 |
|---|---|---|---|
| 지금 | 값 있음 | 비어 있음 | 된다 |
| 1 ~ 4번(둘 다 저장) | 값 있음 | 값 있음 | 된다 |
| 평문 저장 코드만 지우고 칸은 남김 | **비어 있음** | 값 있음 | **실패한다** |
| 5번(코드와 칸을 함께 지움) | 칸 없음 | 값 있음 | 된다 |

칸을 잠시 남기고 싶으면 먼저 `NOT NULL` 을 뺀다(엔티티의 `nullable = false`, 설계 SQL).

### 운영과 개발이 DB 를 같이 쓴다

- 운영과 개발이 같은 Oracle 계정을 쓴다(2026-12-06 확인. 계정을 더 만들 수 없다). 표는 아직 만들기 전이다.
- 같은 표를 두 서버가 함께 쓰면 안 된다. 주기적으로 도는 일(리포트 · 메일 · 질문 만들기 등)과 서버가 뜰 때 넣는 처음 값이 두 서버에서 같은 줄을 건드린다. 개발 서버의 가짜 연동(`app.experienced.source=fake` 등)과 메일 `log` 모드가 운영 데이터를 바꿀 수 있다.
- 그래서 개발 서버와 로컬의 표 · 시퀀스 이름 앞에 `DEV_` 를 붙여 나눈다(2026-12-07). 운영은 접두사가 없다. 로컬은 PC 의 H2 를 쓰지만 같은 접두사를 쓴다: 로컬 PC 를 공용 DB 에 붙여도 운영의 표를 건드리지 않는다. 2026-12-07 전에 만든 로컬 H2 파일(`data/`)에는 접두사 없는 옛 표가 남는다. 쓰지 않으니 `data/` 를 지우고 새로 띄운다.
  - 값은 설정 `app.db.table-prefix`(환경변수 `DB_TABLE_PREFIX`) 하나다. dev · local 프로파일의 기본이 `DEV_` 이고 prod 와 테스트(`application-test.yml`)는 비어 있다. dev 인데 비었거나 prod 인데 값이 있으면 서버가 뜨지 않는다(`common.TablePrefixConfig`).
  - JPA 는 이름 규칙(`common.TablePrefixNamingStrategy`)이 표 · 시퀀스 이름 앞에 붙인다. 엔티티와 설계 문서의 이름은 그대로다. MyBatis 는 매퍼 XML 의 `${tablePrefix}` 자리에 같은 값을 넣는다(XML 을 읽을 때 한 번).
  - 개발 DB 에 돌릴 스크립트: `./gradlew generatePrefixedSchema` 가 `db/oracle` 의 스크립트(`schema.sql` · `design-constraints.sql` · `check-references.sql` · `reset-app-tables.sql`)에 접두사를 붙여 `build/db/oracle-prefixed/` 에 만든다. 표 · 시퀀스뿐 아니라 제약 · 인덱스 이름에도 붙는다(Oracle 은 한 계정 안에서 이 이름들도 겹치면 안 된다). 원본은 운영용으로 접두사 없이 둔다. 이 도구는 표를 만드는 문장(create · alter · drop, 제약, 인덱스)의 이름과 조회문의 `FROM` 바로 뒤에 오는 우리 표(`ITV_…`) 이름만 바꾸고, `JOIN` · `UPDATE` · `INSERT` 안의 이름은 바꾸지 않는다. `reset-app-tables.sql` 은 파일 안의 `prefix` 값으로 접두사를 붙인다.
  - 확인한 것: H2 에 `DEV_` 를 넣고 DB 쪽(JPA · MyBatis)을 띄워 표 55개(사내 표를 흉내 낸 둘과 잠금 표까지 58개) · 시퀀스 4개가 접두사를 달고, 엔티티의 JPA 조회와 조회 매퍼 여덟 가운데 일곱(`NewGradQuestionQueryMapper` 는 이 테스트에 아직 넣지 않았다)의 모든 문장이 그 표로 가고, 설계의 제약도 접두사 붙은 이름으로 걸린다(`TablePrefixContextTest`). 서버 전체를 띄워 처음 값이 접두사 붙은 표에 들어가는 것은 만들 때 한 번 보았다(테스트로 남기지는 않았다). 실제 Oracle 에서는 돌려 보지 못했다.
  - 나뉘지 않는 것: Redis 의 키, 첨부파일 폴더(`app.experienced.attachment-dir`)는 접두사와 무관하다. 개발과 운영이 같은 Redis · 같은 폴더를 쓰지 않게 따로 둔다.
- 구조를 바꿀 때는 옛 판 앱과 새 판 앱이 둘 다 도는 변경(늘리기 · 더하기 · 느슨하게 하기)만 한다.

## 4. Redis Sentinel

백엔드는 Redis 를 **refresh 토큰 저장**에만 쓴다(`auth.service.RedisTokenStore`, 키 `iv:refresh:<토큰>`, 값 녹스아이디(2026-12-06 사용자 id 에서 사번으로, 2026-12-18 녹스아이디로 바꿈), TTL 14일). 방의 실시간 상태는 Agent 가 따로 Redis 에 둔다.

`application-dev.yml` / `application-prod.yml`:

```yaml
spring:
  redis:
    password: ${REDIS_PASSWORD:}
    timeout: 3s
    sentinel:
      master: ${REDIS_SENTINEL_MASTER}      # Sentinel 이 감시하는 마스터 이름
      nodes: ${REDIS_SENTINEL_NODES}        # host:port 를 쉼표로
      password: ${REDIS_SENTINEL_PASSWORD:} # Sentinel 자체에 암호가 있을 때
app:
  token-store:
    type: redis
```

- 클라이언트는 Lettuce(Spring Boot 기본). 연결은 처음 쓸 때 맺으므로 Redis 가 죽어 있어도 앱은 뜨지만, 로그인·토큰 갱신이 실패한다.
- Sentinel 이 아닌 단일 Redis 로 붙으려면 `sentinel` 블록 대신 `spring.redis.host`, `spring.redis.port` 를 쓴다.
- local 은 `app.token-store.type=memory` 라 Redis 를 쓰지 않는다(서버를 다시 띄우면 다시 로그인).
- 이 PC 에 Redis 가 없어 `RedisTokenStore` 는 **실행해 확인하지 못했다**.
