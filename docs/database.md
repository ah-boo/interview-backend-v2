# 데이터베이스

표 사이의 관계를 그린 그림은 [erd.md](erd.md)에 있다(표 42개. `db/oracle/schema.sql` 에서 뽑았다).

## 1. 테이블

모두 `IV_` 접두사. PK 는 `ID`(NUMBER(19)), 테이블마다 시퀀스 `<테이블>_SEQ`. FK 제약은 없다(id 로만 가리킨다).

| 테이블 | 엔티티 | 내용 | 유니크 |
| --- | --- | --- | --- |
| `IV_USER_ACCOUNT` | `user.UserAccount` | 사용자(면접관·관리자), 담당 직무 코드 | `EMPLOYEE_NO` |
| `IV_RECRUITMENT` | `recruitment.Recruitment` | 채용(공고), 트랙 | |
| `IV_JOB_POSTING` | `recruitment.JobPosting` | 채용별 직무와 JD(`JD_TEXT` CLOB) | `RECRUITMENT_ID, JOB_CODE` |
| `IV_CANDIDATE` | `candidate.Candidate` | 면접자. `PROFILE_JSON`(CLOB), `BLINDED_FIELDS`, `APPLICANT_KIND`(면접자 유형, 모르면 NULL) | `RECRUITMENT_ID, APPLICANT_NO` |
| `IV_UPLOAD_BATCH` | `upload.UploadBatch` | 업로드 이력(행 수) | |
| `IV_UPLOAD_ERROR` | `upload.UploadError` | 업로드 실패 행 | |
| `IV_INTERVIEW` | `interview.Interview` | 면접(유형, 차수, 방식, 상태, 일정), `PERSONA_ID`(고른 페르소나, 고르지 않았으면 NULL) | |
| `persona` | `persona.Persona` | 면접 페르소나. **새 구상을 따르는 첫 표**(`docs/db-v2/20261204/persona-db.md`. 2026-12-05). 기본 키는 글자 ID `persona_id`(`PSN` + 만든 날짜 8자리 + 공용 시퀀스 `common_sequence` 번호 8자리). 지우면 줄을 지우지 않고 `is_deleted` 를 `Y` 로 바꾼다. 등록 · 수정 네 칸은 비우지 않는다(서버가 넣은 견본은 `SYSTEM`). 만든 순서는 등록일, 같으면 ID 순서. `badge_tone` 은 배지 색 코드(코드 그룹 `BADGE_COLOR`, 30자) | 없음(설계는 지우지 않은 것끼리의 이름을 함수 유니크 인덱스로 막는다. JPA · H2 로는 적을 수 없어 서버 검사만 있다) |
| `common_code_group` | `code.CodeGroup` | 코드 그룹(새 DB 설계 3.59). 기본 키는 그룹 코드 `group_code`(번호 칸 없음) | `group_name` |
| `common_code` | `code.CommonCode` | 코드(새 DB 설계 3.60). 기본 키는 `group_code` + `code`. 추가 내용 `extra_value_1~3`, 사용 여부 `is_enabled`(Y · N) | `group_code, code_name` |
| `agent` | `agentconfig.Agent` | 에이전트(구분 × 지원자 유형 × 면접 종류 하나). **새 구상의 표**(`docs/db-v2/20261204/agent-db.md`. 2026-12-05). 기본 키는 글자 ID `agent_id`(`AGT` + 만든 날짜 8자리 + 공용 시퀀스 번호 8자리). 면접 종류 코드 `interview_kind_code`(신입은 서버가 `KIND_` + ID 의 날짜 · 번호 16자리로 붙인다). 유형 `applicant_type` 은 `CHECK` 없이 코드 그룹 `APPLICANT_TYPE` 으로만 관리한다(서버가 그 그룹에 있는지, 구분이 추가 내용 1 과 같은지 확인), 면접 AI 사용 `is_ai_enabled`, 사용 `is_enabled`, 사용한 적 `has_been_enabled`(Y · N). 지우면 `is_deleted` 를 `Y` 로(설정 다섯 표도 함께). 처음 열넷(코드 그룹의 유형마다 인성 · 직무)은 서버가 뜰 때 넣는다(`SYSTEM`) | 지우지 않은 줄에서 `applicant_type` + 이름, `applicant_type` + 코드(코드가 검사한다) |
| `question_generation_setting` | `agentconfig.QuestionGenerationSetting` | 질문 생성 설정과 공통 금지 질문. 에이전트마다 한 줄(기본 키 `agent_id`). 저장한 사람 · 때를 설정과 금지 질문에 따로 둔다(비우지 않는다. 사번 자리가 `SYSTEM` 이면 저장한 적 없음) | |
| `question_type` | `agentconfig.QuestionType` | 질문 유형. 글자 ID `question_type_id`(`QTP…`). 대상 조건은 글 한 덩이: `target_kind`(RULE · ALL), `target_rule`, `unsure_action`(SKIP · ASK), 마지막으로 테스트한 글 `tested_target_rule` | 지우지 않은 줄에서 `agent_id` + 이름(코드가 검사한다) |
| `follow_up_setting` | `agentconfig.FollowUpSetting` | 꼬리 질문 추천 설정. 에이전트마다 한 줄(기본 키 `agent_id`). 기본값으로 채운 줄은 수정아이디가 `SYSTEM`(= 저장한 적 없음) | |
| `report_setting` | `agentconfig.ReportSetting` | 리포트 작성 설정. 에이전트마다 한 줄(기본 키 `agent_id`) | |
| `report_item` | `agentconfig.ReportItem` | 리포트 항목. 글자 ID `report_item_id`(`RPI…`). 저장할 때 ID 를 주고받아 있던 줄은 고치고 보내지 않은 줄만 지움 표시한다(평가가 항목 ID 를 가리킬 수 있게) | 지우지 않은 줄에서 `agent_id` + 이름(코드가 검사한다) |
| `new_grad_recruitment` | `newgrad.NewGradRecruitment` | 채용 시즌(신입 채용 한 번). **새 구상의 표**(`docs/db-v2/20261204/new-grad-db.md` 3.1. 2026-12-05). 기본 키는 글자 ID `recruitment_id`(`NGR` + 만든 날짜 8자리 + 신입용 시퀀스 `new_grad_sequence` 번호 8자리). 상태 `status`(READY · OPEN · CLOSED. 기본사항을 처음 올리면 OPEN, 다시 열기 없음), 반기 `recruitment_half`(H1 · H2), 마감일 `closed_at`(마지막 면접일 + `app.new-grad.close-days`(기본 3)일. 면접 일정이 바뀔 때마다 다시 넣는다. 진행 중인 시즌은 마감일 다음 날부터 저절로 마감된다: `app.new-grad.auto-close`), 다시 만들기 예약 세 칸(질문 만들기를 옮길 때부터 쓴다). 지우면 `is_deleted` 를 `Y` 로. 기본 시즌 하나는 서버가 뜰 때 넣는다(`SYSTEM`) | 지우지 않은 줄에서 이름(코드가 검사한다) |
| `new_grad_applicant` | `newgrad.NewGradApplicant` | 신입 지원자(채용 시즌마다 지원자당 한 줄). 기본 키 (`recruitment_id`, `applicant_number`). 이름, 유형 `applicant_type`(OPEN · INTERN · SCHOLARSHIP), 채용 구분 넷, 지원부문 · 그룹직군 · 지원직군. 기본사항을 올릴 때만 만든다. 다시 올리면 줄을 실제로 지우고 새로 넣는다(등록 · 수정 칸은 올린 사람의 사번 · 때) | 기본 키 |
| `new_grad_applicant_basic` | `newgrad.NewGradApplicantBasic` | 기본사항의 나머지 칸(지원자당 한 줄. 신입 지원자 표와 함께 바뀐다). 병역 여덟 칸과 `school_region` 은 자리만 있고 값은 넣지 않는다(블라인드 열은 읽지 않는다) | 기본 키 |
| `new_grad_applicant_education` · `_course` · `_certificate` · `_award` · `_activity` · `_career` | `newgrad.NewGradApplicantEducation` 등 | 학력사항 · 입력과목 · 어학및자격사항 · 수상경력 · 대내외활동 · 경력사항(지원자당 여러 줄). 기본 키 (`recruitment_id`, `applicant_number`, `sequence_number`). 순서 번호는 파일의 순서 칸이고, 없거나 겹치면 서버가 매긴다. 년월은 `YYYYMM`, 여부는 `Y` · `N`. 학력사항의 `school_region` · `school_region_code` 는 값을 넣지 않는다 | 기본 키 |
| `new_grad_applicant_essay` | `newgrad.NewGradApplicantEssay` | 에세이(지원자당 한 줄: 주제 · 에세이 1 ~ 4) | 기본 키 |
| `new_grad_interviewer_group` | `newgrad.NewGradInterviewerGroup` | 평가위원조(조 하나에 한 줄). **새 구상의 표**(`docs/db-v2/20261204/new-grad-schedule-db.md`. 2026-12-05). 기본 키 (`recruitment_id`, `interview_kind_code`, `group_code`). 면접 종류는 `PERSONALITY`(인성) · `JOB`(직무)이고 일정 파일을 넣은 칸이 정한다. 면접일 `interview_at`(조마다 하나, 그날 00:00. 면접위원 파일만 들어왔으면 NULL). 조의 지원자 · 면접위원 줄이 바뀌면 수정일을 바꾼다(겹쳐 고치기를 이 값으로 막는다) | 기본 키 |
| `new_grad_applicant_schedule` | `newgrad.NewGradApplicantSchedule` | 지원자 일정(시즌 · 면접 종류마다 지원자당 한 줄). 기본 키 (`recruitment_id`, `interview_kind_code`, `applicant_number`). 조 코드, 면접 순서 `interview_order`, 시간 `time_slot`(오전 · 오후), 파일에 적힌 이름 `file_applicant_name`(지원자 표에 없는 접수번호를 화면에 보일 때만 쓴다). 지원부문 · 직군 · 전공은 저장하지 않고 지원자 표에서 읽는다. 다시 올리거나 조를 고치면 달라진 줄만 실제로 지우고 새로 넣는다 | 기본 키, (`recruitment_id`, `interview_kind_code`, `group_code`, `interview_order`) |
| `new_grad_interviewer_schedule` | `newgrad.NewGradInterviewerSchedule` | 면접위원 일정(조마다 면접위원당 한 줄). 기본 키 (`recruitment_id`, `interview_kind_code`, `group_code`, `employee_number`). 녹스아이디 `knox_id`. 이름 · 부서는 저장하지 않고 사용자 표에서 읽는다. 평가위원번호도 저장하지 않는다(조 안에서 사번 순서). 면접위원 권한의 근거다(`newgrad.NewGradGrantSource`: 마감하지 않은 시즌의 두 면접 종류). 사번으로 찾는 인덱스가 있다 | 기본 키 |
| `new_grad_pre_interview_report` | `newgrad.NewGradPreInterviewReport` | 신입 사전 리포트(채용 시즌 · 지원자마다. 다시 만들면 줄이 는다). **새 구상의 표**(`docs/db-v2/20261204/new-grad-generation-db.md`. 2026-12-05). 기본 키는 글자 ID `pre_interview_report_id`(`NGP` + 날짜 + 신입용 시퀀스). 상태 `generation_status`(RUNNING · RETRY · SUCCEEDED · FAILED), 시도 횟수 · 마지막 시도 · 다음 시도, 내용 `content`(CLOB JSON: 요약과 `excluded`), 실패 까닭, 모델 이름, 만든 까닭 `creation_cause`(FIRST · APPLICANT_INFO_CHANGED · MANUAL), 지금 쓰는 줄 `is_current`, 다시 만들 것 `needs_regeneration`(+ 까닭) | 기본 키, (`recruitment_id`, `applicant_number`), (`generation_status`, `next_attempt_at`) |
| `new_grad_question_set` | `newgrad.NewGradQuestionSet` | 신입 질문 묶음(채용 시즌 · 에이전트 · 지원자 · 만든 쪽마다. 다시 만들면 줄이 는다). 기본 키는 글자 ID `question_set_id`(`NGQ` + 날짜 + 질문용 시퀀스). 만든 쪽 `creator_kind`(DEFAULT 기본 · INTERVIEWER 면접위원이 다시 만든 것 + `interviewer_employee_number`), 페르소나, 참고한 사전 리포트, 목표 질문 수, 결과 `generation_result`(RUNNING · RETRY · OK · SHORT · FALLBACK · FAILED), 시도 횟수 · 마지막 시도 · 다음 시도, 실패 까닭, 만든 까닭, 지금 쓰는 줄, 다시 만들 것. `regeneration_scope` · `base_question_set_id`(고른 질문만 다시 만들기)는 자리만 있다 | 기본 키, (`recruitment_id`, `agent_id`, `applicant_number`), (`generation_result`, `next_attempt_at`) 등 |
| `new_grad_question` | `newgrad.NewGradQuestion` | 신입 질문과 예상 꼬리 질문(꼬리 질문은 `parent_question_id` 로 질문을 가리킨다). 기본 키는 글자 ID `question_id`(`NGI` + 날짜 + 질문용 시퀀스). 질문 유형(번호 · 만든 때의 이름 · 우선순위. Agent 가 이름만 돌려주어 이름이 같은 유형을 찾아 잇는다), 순서, 문장, 참고한 지원자 정보(아직 비어 있다), 대체 질문 여부 | 기본 키, (`question_set_id`, `parent_question_id`, `sequence_number`) 등 |
| `new_grad_question_type_judgment` | `newgrad.NewGradQuestionTypeJudgment` | 질문 유형별 판단 결과(묶음마다 우선순위당 한 줄: HIT · MISS · UNKNOWN · VALUE_MISMATCH). 기본 키 (`question_set_id`, `priority_order`). **아직 채우지 않는다**(Agent 가 판단 결과를 돌려주지 않는다) | 기본 키 |
| `IV_INTERVIEW_ASSIGNEE` | `interview.InterviewAssignee` | 면접관 배정(`MATCHED_BY`) | `INTERVIEW_ID, USER_ID` |
| `IV_BRIEFING` | `briefing.Briefing` | 사전 리포트. `SUMMARY_JSON`(CLOB), `PERSONA_ID`(만들 때 적용한 페르소나, 없었으면 NULL) | `INTERVIEW_ID` |
| `IV_QUESTION` | `question.Question` | 면접별 질문. 예상 꼬리질문은 `SOURCE_KIND` = FOLLOW_UP, `PARENT_QUESTION_ID` = 그 질문, `CATEGORY` = "예상 꼬리질문" | |
| `IV_QUESTION_FEEDBACK` | `question.QuestionFeedback` | 준비된 질문에 대한 면접관의 의견(`OVERALL`, `VOTES_JSON` CLOB) | `INTERVIEW_ID, USER_ID` |
| `IV_QUESTION_BANK` | `questionbank.QuestionBankItem` | 질문 은행 | |
| `IV_ROOM` | `room.Room` | 면접 방 | `INTERVIEW_ID` |
| `IV_UTTERANCE` | `room.Utterance` | 확정 전사(`RAW_TEXT`, `REFINED_TEXT` CLOB, `SOURCE_KIND` LIVE/POST) | `ROOM_ID, SEQ_NO` |
| `IV_FOLLOW_UP` | `room.FollowUp` | 꼬리질문 후보 | |
| `IV_ROOM_EVENT` | `room.RoomEvent` | 방 이벤트 기록 | |
| `IV_EVAL_CRITERION` | `evaluation.EvalCriterion` | 평가 항목(트랙·유형별 기준 데이터) | `TRACK, INTERVIEW_TYPE, CODE` |
| `IV_EVALUATION` | `evaluation.InterviewerEvaluation` | 면접관 평가(메모, `SCORES_JSON`) | `INTERVIEW_ID, USER_ID` |
| `IV_AI_EVALUATION` | `evaluation.AiEvaluation` | AI 참고 평가 | `INTERVIEW_ID` |
| `IV_REPORT` | `report.Report` | 보고서 버전(`CONTENT_JSON` CLOB) | `INTERVIEW_ID, VERSION_NO` |
| `IV_AI_JOB` | `job.AiJob` | AI 작업 상태 | |

정확한 컬럼은 `db/oracle/schema.sql` 을 본다(자동 생성본).

### 규칙

- 열거형은 이름 문자열(VARCHAR2(20))로 저장한다.
- JSON 모양 데이터는 CLOB 에 JSON 문자열로 저장한다(`JsonNodeConverter`, `CandidateProfileConverter`). DB 에서 JSON 내부를 조건으로 조회하지 않는다.
- 짧은 문자열 목록(직무 코드, 블라인드 키)은 쉼표로 이어 VARCHAR2 한 컬럼에 저장한다(`StringListConverter`).
- 시각은 업무 시간대(`app.time-zone`, 기본 Asia/Seoul)의 값으로 TIMESTAMP 에 저장한다(시간대 정보 없음).
- VARCHAR2 는 `(n CHAR)` 로 만들어지고 n 은 1000 이하다. 한글 1000자는 UTF-8 로 3000바이트라 Oracle 한도(4000바이트) 안에 든다.
- boolean 은 NUMBER(1,0).
- 면접 유형(`INTERVIEW_TYPE`)의 값은 `JOB`, `PERSONALITY` 두 가지다. 다른 값이 든 행은 읽을 때 오류가 난다.
- 코드 그룹 "배지 색"(`BADGE_COLOR`)과 색 열 가지, "유형"(`APPLICANT_TYPE`. 추가 내용 1 = 구분)과 유형 일곱은 그 그룹이 없으면 서버가 뜰 때 넣는다(모든 프로파일. `code.CodeInitializer`). 에이전트의 처음 값보다 먼저 넣는다. 다른 그룹은 그 값을 쓰는 표를 새 설계로 옮길 때 함께 넣는다.
- 견본 페르소나 다섯 가지는 `persona` 가 비어 있으면(지움 표시한 줄도 없으면) 서버가 뜰 때 넣는다(모든 프로파일). 2026-12-05에 페르소나 ID 가 숫자에서 글자로 바뀌어, 그 전에 만든 local 의 파일 H2(`data/`)는 표 모양이 맞지 않는다. `data/` 를 지우고(또는 옮겨 두고) 새로 띄운다. local 의 파일 H2(`data/`)에 옛 `IV_PERSONA` 가 남아 있어도 쓰지 않는다. 면접 · 브리핑 · 다시 만든 질문에 남은 옛 페르소나 번호는 가리키는 것이 없어 기본 선택을 따른다(지우고 새로 띄우려면 `data/` 를 지운다).
- 평가 항목(`IV_EVAL_CRITERION`)은 표가 비어 있으면 서버가 뜰 때 처음 값을 넣는다(모든 프로파일. `evaluation/EvalCriterionInitializer`. 2026-11-29). 처음 값은 `app.evaluation.criteria-location`(기본 `classpath:eval-criteria.yml`)의 파일에서 읽는다. 들어 있는 값은 지어낸 견본이라, 사내에서는 그 파일을 현업의 실제 평가 항목으로 바꾼 뒤 띄운다(`file:/경로/eval-criteria.yml`). 표에 한 줄이라도 있으면 넣지 않는다(이미 넣은 항목을 바꾸려면 DB 에서 고친다).
- 조회 방식(2026-12-04 결정): 저장 · 한 표 조회는 JPA, 두 표 이상을 묶는 목록 · 검색 · 페이지 · 집계는 MyBatis XML 매퍼(`src/main/resources/mapper`)다. 매퍼의 SQL 은 Oracle 19c 와 H2 Oracle 호환 모드 양쪽에서 돌아야 한다. 규칙은 `AGENTS.md` 2.1절, 절차는 skill `add-query-mapper`. 매퍼 XML 의 표 · 칸 이름은 `OracleSchemaTest` · `validate` 가 검사하지 않으므로, Oracle 에서 확인할 때 매퍼를 쓰는 화면을 한 번씩 연다.
- 그 밖의 기준 데이터(`IV_USER_ACCOUNT`, `IV_QUESTION_BANK`, 채용·직무)는 local 에서만 시드로 들어간다. dev/prod 에는 **사용자를 넣는 수단이 아직 없다**([open-questions.md](open-questions.md)).

## 2. local: H2 (Oracle 호환 모드)

```
jdbc:h2:file:./data/interview;MODE=Oracle;DEFAULT_NULL_ORDERING=HIGH;AUTO_SERVER=TRUE
```

- `MODE=Oracle`: Oracle 문법·동작에 가깝게 한다. `DEFAULT_NULL_ORDERING=HIGH`: NULL 정렬을 Oracle 처럼(오름차순에서 맨 뒤).
- 방언은 `com.interview.common.H2OracleModeDialect`: H2 방언에서 페이지 문법만 `offset ? rows fetch next ? rows only` 로 바꾼 것이다(Oracle 호환 모드의 H2 가 `limit ?` 를 받지 않는다).
- H2 는 Oracle 이 아니다. 호환 모드로도 못 잡는 것: 빈 문자열 = NULL, VARCHAR2 4000바이트 한도, 식별자 30자 한도(12.1 이하), `IN` 1000개 한도. 이것들은 AGENTS.md 의 규칙과 `OracleSchemaTest` 로 막는다.

## 3. Oracle 로 전환 (dev / prod)

1. **스키마 만들기**: `db/oracle/schema.sql` 을 대상 스키마에서 실행한다(시퀀스 → 테이블 → 인덱스·유니크).
2. **환경변수**: `SPRING_PROFILES_ACTIVE=dev`(또는 `prod`), `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`.
3. 앱은 `ddl-auto=validate` 로 뜬다. 테이블·컬럼이 엔티티와 다르면 시작하지 못한다(오류 메시지에 어긋난 컬럼이 나온다).
4. 드라이버는 `ojdbc8`(Spring Boot 가 버전을 관리), 방언은 `Oracle12cDialect`(12c 이상의 `fetch first` 페이지 문법을 쓴다. 11g 면 `application-dev.yml` 의 `database-platform` 을 `Oracle10gDialect` 로 바꾼다).

이 PC 에 Oracle 이 없어 실제 Oracle 에서의 실행(스키마 생성, validate, 쿼리)은 **확인하지 못했다**. 반입 후 가장 먼저 확인할 것이다.

### schema.sql 을 다시 만드는 법

```bash
./gradlew generateOracleSchema
```

- `src/test/java/com/interview/tools/OracleSchemaGenerator` 가 엔티티를 스캔해 Hibernate 의 스키마 생성 결과를 Oracle 방언으로 출력한다. DB 연결이 필요 없다.
- 엔티티를 바꾸고 다시 만들지 않으면 `OracleSchemaTest.schemaFileIsUpToDate` 가 실패한다.

### 이미 운영 중인 DB 를 바꿀 때

`schema.sql` 은 "처음부터 만드는" 스크립트다. 운영 DB 에는 통째로 실행하지 않는다.

1. 엔티티를 고치고 `./gradlew generateOracleSchema`.
2. `git diff db/oracle/schema.sql` 로 바뀐 부분을 본다.
3. 그 차이를 `ALTER TABLE ...` 문으로 옮겨 `db/oracle/changes/날짜_설명.sql` 로 저장한다(예: `20261120_add_interview_location.sql`). `db/oracle/changes/` 폴더는 아직 없다. 처음 쓰는 사람이 만든다.
4. 배포 순서: ALTER 실행 → 앱 배포. 컬럼 삭제·이름 변경은 두 번에 나눈다(새 컬럼 추가 → 앱 배포 → 옛 컬럼 삭제).

Flyway 같은 마이그레이션 도구는 아직 넣지 않았다([open-questions.md](open-questions.md)).

## 4. Redis Sentinel

백엔드는 Redis 를 **refresh 토큰 저장**에만 쓴다(`auth.RedisTokenStore`, 키 `iv:refresh:<토큰>`, 값 사용자 id, TTL 14일). 방의 실시간 상태는 Agent 가 따로 Redis 에 둔다.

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
