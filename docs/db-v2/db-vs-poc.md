# PoC DB와 새 DB 설계 비교

> 작성: 2026-12-02
>
> - **PoC**: 개발팀 `interview-backend-v2` 커밋 `9426e52`(2026-11-30)의 `db/oracle/schema.sql`. 표 42개. JPA 엔티티에서 자동으로 만든 것이다.
> - **새 설계**: 같은 폴더의 `db-design.md` · `db-schema-oracle.sql`. 표 48개.
> - 이 문서는 다른 점만 적는다. 새 설계의 칸 하나하나의 뜻은 `db-design.md` 3절에 있다.
> - 2026-12-03 고침: 신입 채용 시즌(`new_grad_recruitment`)을 더하고, 같은 날 만든 "신규 채용"의 삭제 표시를 뺐다(1절 16 · 17번, 2절의 `IV_RECRUITMENT`, `IV_CANDIDATE` · `IV_NG_GROUP` 의 짝, 4.9, 4.13). 표 수와 0절 · 4절의 셈은 위 기준(12/02) 그대로다.
> - 2026-12-03 고침: 질문 준비의 기본 페르소나(`default_persona_id`)를 없앴다(사용자 결정 "기본페르소나 지정 부분을 삭제해주고". 3.4의 `IV_QUESTION_SETTING`, 4.8의 페르소나). 0절의 외래 키 수는 위 기준 그대로다.

## 0. 한눈에

| | PoC | 새 설계 |
|---|---|---|
| 표 수 | 42 | 48 |
| 그대로 옮긴 표 | - | 없음(모든 표의 이름이나 칸이 바뀌었다) |
| 새 표로 이어진 PoC 표 | 29 | 47개 표가 받는다(나누거나 합쳐서) |
| 뺐거나 아직 설계하지 않은 PoC 표 | 13(뺌 11 · 아직 2) | - |
| PoC에 근거가 없는 새 표 | - | 1(`pre_interview_report_attachment`) |
| 외래 키 | 0 | 47 |
| 검사 규칙(CHECK) | 0 | 표마다(코드 값 · Y/N · 범위) |
| 번호 칸 `id` | 모든 표(42) | 다른 표가 가리키는 표에만(22) |

가장 큰 차이 셋:

1. **지원자 정보를 JSON 덩어리 대신 줄 단위 표로 둔다.** PoC는 신입 파일 하나 · 경력 표 하나를 통째로 JSON 한 칸에 넣었다(`IV_NG_FILE.ROWS_JSON`, `IV_EX_TABLE.ROWS_JSON`, `IV_CANDIDATE.PROFILE_JSON`). 새 설계는 받은 DB 구조대로 신입 8표 · 경력 7표로 둔다.
2. **지난 것을 줄로 남긴다.** PoC는 사전 리포트 · 질문 묶음이 면접마다 하나(유니크)이고 다시 만들면 덮어쓴다. 새 설계는 다시 만들 때마다 한 줄을 더하고 "지금 쓰는지"(`is_current`)로 고른다.
3. **사람과 권한을 사내 표에 맡긴다.** PoC는 자기 사용자 표(`IV_USER_ACCOUNT`)에 역할 · 만료일을 두었다. 새 설계는 사용자 표를 만들지 않고 사내 `USER` · `DEPARTMENT` 표를 사번 · 부서 코드로 가리키며, 권한은 권한 표 둘에 둔다.

## 1. 모든 표에 걸친 규칙의 차이

| # | 무엇 | PoC | 새 설계 |
|---|---|---|---|
| 1 | 표 이름 | `IV_` 로 시작, 약어(`NG`, `EX`, `QSET`, `QTYPE`) | 접두 없음, 약어 없음(`new_grad_`, `experienced_`, `question_set`, `question_type`) |
| 2 | 칸 이름 | 약어(`SEQ_NO`, `ORDER_NO`, `SORT_NO`, `_MS`) | 약어 없음(`sequence_number`, `sort_order`, `_milliseconds`) |
| 3 | 번호 칸 | 모든 표에 `ID` | 다른 표가 가리키는 표 · 받은 키가 없는 표에만 `id`. 나머지 26개는 받은 키가 기본 키 |
| 4 | 번호 매기기 | 표마다 시퀀스 `_SEQ`, 1씩 | 표마다 시퀀스 `_sequence`, **50씩**, `id` 기본값이 `NEXTVAL`(JPA `allocationSize = 50` 과 맞춘다) |
| 5 | 외래 키 | **없음**(번호로만 가리킨다) | **우리 표끼리 47개.** 사내 표 · 글자 키(접수번호 · 지원자ID)로는 걸지 않는다 |
| 6 | 검사 규칙 | 없음(값 검사는 프로그램만) | 코드 값은 `CHECK (칸 IN (...))`, Y/N, 숫자 범위, "둘 중 하나만" 같은 조건 |
| 7 | 예 · 아니오 | `NUMBER(1)` 1 · 0 | `VARCHAR2(1 CHAR)` `Y` · `N` |
| 8 | 날짜 | `TIMESTAMP` 와 `DATE` 섞임(`IV_NG_GROUP.INTERVIEW_DATE`, `IV_USER_ACCOUNT.GRANT_*`, `IV_RECRUITMENT.START_DT`) | 모두 `TIMESTAMP`, 이름은 `_at`. 년월만 있는 원본은 `VARCHAR2(7)` |
| 9 | 사람 | 이름 글자 `VARCHAR2(100)`(`REQUESTED_BY`, `SAVED_BY`, `UPDATED_BY` 등) 또는 사용자 번호 `USER_ID` | 모두 **사번** `VARCHAR2(30 CHAR)` |
| 10 | 등록일 · 등록자 | 표마다 다름(없는 표도 많다) | **모든 표에** `created_at`(NOT NULL) · `created_by` |
| 11 | 고친 일시 · 사람 | 표마다 다름 | 화면에서 고치는 표에만 `updated_at` · `updated_by` |
| 12 | 긴 글 | CLOB을 넓게 씀(금지 질문 · 질문 예시 · 대체 질문 · 받아 적은 말까지) | 한글 1,300자를 넘을 수 있는 글만 CLOB. 나머지는 `VARCHAR2` |
| 13 | JSON 칸 | 원본 · 프로필 · 사전 리포트 · 질문 · 평가 · 리포트 · 방 기록 등 10여 곳 | **사전 리포트 `content` · AI 리포트 `content` 두 곳만** |
| 14 | 쉼표로 이은 목록 | `JOB_CODES`, `BLINDED_FIELDS`, `EXCLUDED_FIELDS`, `FIELD_KEYS`, `REASONS` | `regeneration_reasons`, `referenced_information` 둘만 |
| 15 | 블라인드 칸 | 받은 뒤 버리고, 버린 칸 이름을 `BLINDED_FIELDS` 에 적는다 | 처음부터 읽지 않는다. 버린 칸 이름도 적지 않는다(정해진 칸이라서) |
| 16 | 채용 시즌 | `IV_RECRUITMENT` 가 있고 지원자 · 면접이 `RECRUITMENT_ID` 를 가진다 | **신입만 채용 시즌(`new_grad_recruitment`)으로 나눈다**(2026-12-03 사용자 결정. 그 전에는 "나누지 않는다"). 신입 원본 · 일정 · 공통 지원자가 가리키고, 면접 · 질문은 공통 지원자를 거친다. 진행 중 · 마감(마지막 면접일 다음 날 자동 마감), 마감 30일 뒤 목록에서 숨김, 지우면 삭제 표시. 경력은 나누지 않는다 |
| 17 | 지우기 | 규칙 없음 | 지난 것을 남기기로 정한 곳(사전 리포트 · 질문 묶음)만 남기고 나머지는 실제로 지운다. 권한은 만료되면 지운다(2026-12-02). 신입 채용 시즌만 지울 때 줄을 남기고 삭제 유무 · 삭제일을 적는다. 그 아래 줄은 그대로 두고 보이지 않는다(2026-12-03) |
| 18 | 제약 이름 | `UK_IV_...`, `IX_IV_...`(30자 맞춤 약어) | `표_칸_unique`, `표_칸_index`(약어 없음. 19c는 128자) |
| 19 | 스키마를 만드는 법 | 엔티티 → Hibernate가 `schema.sql` 생성, 앱은 `ddl-auto=validate` | 설계 문서 → `build-oracle-ddl.js` 가 스크립트 생성. **개발팀 엔티티를 이 스크립트에 맞춰 고쳐야 `validate` 가 통과한다** |
| 20 | 시간대 | 업무 시간대(Asia/Seoul)의 값을 시간대 없이 저장(`database.md` 에 적힘) | 같은 방식으로 쓸 것이나 아직 설계 문서에 적지 않았다 |

## 2. 표 짝 지도

| PoC 표 | 새 표 | 판정 |
|---|---|---|
| `IV_USER_ACCOUNT` | `permission` · `permission_assignment` + 사내 `USER` | 나눠서 고침 |
| `IV_RECRUITMENT` | `new_grad_recruitment`(신입만) | 고침(2026-12-03. 그 전에는 뺌) |
| `IV_JOB_POSTING` | - | 뺌 |
| `IV_CANDIDATE` | `applicant` + 신입 원본 8표 + 경력 원본 6표 | 나눠서 고침 |
| `IV_NG_FILE` | `new_grad_applicant_upload` + 신입 원본 8표 | 나눠서 고침 |
| `IV_UPLOAD_BATCH` · `IV_UPLOAD_ERROR` | - | 뺌 |
| `IV_EX_TABLE` | 경력 원본 6표 | 나눠서 고침 |
| `IV_EX_SYNC` | `experienced_applicant_import` | 고침 |
| `IV_EX_ATTACH` | `experienced_applicant_attachment` | 고침 |
| `IV_RECRUIT_TYPE` | `applicant_type` | 고침 |
| `IV_INTERVIEW_KIND` | `interview_kind` | 고침 |
| `IV_QUESTION_SETTING` | `question_generation_setting` | 고침 |
| `IV_QUESTION_TYPE` | `question_type` | 고침 |
| `IV_QTYPE_CONDITION` | - | 뺌 |
| `IV_FOLLOW_UP_SETTING` | `follow_up_setting` | 고침 |
| `IV_REPORT_SETTING` | `report_setting` | 고침 |
| `IV_REPORT_ITEM` | `report_item` | 고침 |
| `IV_PERSONA` | `persona` | 고침 |
| `IV_INTERVIEW` | `interview` | 고침 |
| `IV_INTERVIEW_ASSIGNEE` | `interview_interviewer` | 고침 |
| `IV_NG_GROUP` | `new_grad_interviewer_group` (+ 신입 일정 3표) | 고침 |
| `IV_EX_INTERVIEW` | `experienced_interview_schedule` (+ 면접위원 표) | 고침 |
| `IV_BRIEFING` | `pre_interview_report` | 고침 |
| `IV_NG_QSET` · `IV_EX_QSET` · `IV_MY_QSET` | `interview_question_set` | 합침 |
| `IV_QUESTION` | `interview_question` (+ 물었음 표시) | 고침 |
| `IV_QUESTION_FEEDBACK` | - | 뺌 |
| `IV_QUESTION_BANK` | - | 아직(미정 16번) |
| `IV_NG_REGEN_PLAN` | - | 아직(미정 8번) |
| `IV_ROOM` | `interview_session` | 고침 |
| `IV_ROOM_EVENT` | - | 뺌 |
| `IV_UTTERANCE` | `interview_utterance` | 고침 |
| `IV_FOLLOW_UP` | `follow_up_recommendation` + `follow_up_adoption` + `question_asked_mark` | 나눠서 고침 |
| `IV_MY_MEMO` | `interviewer_memo` | 고침 |
| `IV_REPORT` | `interview_report` | 고침 |
| `IV_AI_JOB` | - (상태를 각 표에 둔다) | 뺌 |
| `IV_MAIL_DELIVERY` | `mail_delivery` | 고침 |
| `IV_EVAL_CRITERION` · `IV_EVALUATION` · `IV_AI_EVALUATION` | - | 뺌(4차 미팅 D6: 평가 기능 제외) |

PoC에 같은 이름의 표가 없는 새 표 가운데 47개는 PoC의 표나 JSON 칸을 나눈 것이다.
- 신입 지원자 원본 8표 · 신입 일정 3표: `IV_NG_FILE` 의 JSON(신입 정보 파일 8종 + 일정 파일 `SCHEDULE_APPLICANT` · `SCHEDULE_INTERVIEWER`)
- 경력 원본: `IV_EX_TABLE` 의 JSON
- 권한 2표: `IV_USER_ACCOUNT` 의 역할 · 만료일 칸
- 채택 · 물었음 표시: `IV_FOLLOW_UP.IS_USED`, `IV_QUESTION.IS_ASKED`
- 경력 일정 × 면접위원: `IV_INTERVIEW_ASSIGNEE` 에 바로 넣던 경력 면접위원

PoC에 근거가 전혀 없는 표는 `pre_interview_report_attachment`(사전 리포트가 첨부파일을 어떻게 썼는지) 하나다.

## 3. 영역별 칸의 차이

### 3.1 사람과 권한

`IV_USER_ACCOUNT` → `permission` · `permission_assignment`

| PoC | 새 설계 |
|---|---|
| 사용자 표를 우리가 가진다(`EMPLOYEE_NO`, `NAME`, `DEPARTMENT`, `IS_ACTIVE`) | 만들지 않는다. 이름 · 부서 · 재직 여부는 사내 `USER` 에서 읽는다 |
| 역할 하나 `ROLE_CODE`(한 사람 한 역할) | 권한 연결 줄 여러 개. 한 사람이 관리자 · 면접위원을 함께 가질 수 있다 |
| 부서에 권한 주기 없음 | **개인 또는 부서**에 준다 |
| 만료일 `GRANT_EXPIRES_ON` 하나, 마지막 면접일 `GRANT_NEW_GRAD_LAST` · `GRANT_EXPERIENCED_LAST` | 받은 곳(`MANUAL` · `NEW_GRAD_SCHEDULE` · `EXPERIENCED_SCHEDULE`)마다 한 줄, 기간 `start_at` · `end_at`. 마지막 면접일은 저장하지 않고 면접 표에서 계산 |
| 만료돼도 남는다(로그인 `GRANT_EXPIRED`) | **만료 · 거두기 = 줄 삭제**(로그인은 `GRANT_NONE` 하나). 전달 문서 `handoff-permission-auto-delete.md` |
| 일정이 들어오면 사용자를 새로 만든다 | 사용자를 만들지 않고 권한 줄만 더한다 |
| 담당 직무 코드 `JOB_CODES` | 뺌 |
| `ROLE_AT` · `ROLE_BY`(이름 글자, "면접 일정") | `created_at/by` · `updated_at/by`(사번) + `grant_source` |

### 3.2 지원자 원본

**신입** `IV_NG_FILE`(파일 종류마다 한 줄, `ROWS_JSON`) → `new_grad_applicant_upload` + 8표

| PoC | 새 설계 |
|---|---|
| 정보 종류마다 시스템 전체에 한 줄(유니크 `FILE_KIND`). 마지막 올리기만 남는다 | 올릴 때마다 기록 한 줄(`new_grad_applicant_upload`), 내용은 8표에 줄 단위 |
| 파일 내용을 JSON 한 칸에 통째로 | 받은 DB 구조(`docs/schema-newgrad-applicant.sql`)대로 칸마다 |
| `EDITED_AT/BY`, `EDIT_COUNT`(화면에서 고친 기록) | 없음(원본은 화면에서 고치지 않는다) |
| `KEPT_COUNT` | `kept_applicant_count` |
| 올린 범위 없음 | 올린 범위 칸 없음(2026-12-03에 `applicant_type_scope` 를 뺌. 파일의 유형 값을 읽어 파일에 든 유형의 줄만 바꾼다) |
| 줄마다 출처 없음 | 줄마다 `upload_id`(어느 올리기에서 왔나) |

**경력** `IV_EX_TABLE`(표 종류마다 한 줄, `ROWS_JSON`) → 경력 원본 6표

| PoC | 새 설계 |
|---|---|
| 매번 전체를 다시 쓴다 | **지원자 정보 지문**(`information_fingerprint`, SHA-256)으로 견주어 바뀐 지원자만 바꾼다 |
| 표 종류마다 JSON 한 칸 | 받은 DB 구조(`docs/schema-experienced-applicant.sql`)대로 칸마다 |
| - | `last_received_at` · `information_changed_at` |

**공통 지원자** `IV_CANDIDATE` → `applicant`

| PoC | 새 설계 |
|---|---|
| 이름 · 직무 · 프로필 JSON · 블라인드 칸 목록을 가진다 | **원본 키만**(구분 + 접수번호/지원자ID + 유형). 이름 같은 정보는 원본 표에만 |
| `RECRUITMENT_ID`(채용 시즌) | 신입만 `new_grad_recruitment_id`(경력은 NULL. 2026-12-03) |
| `JOB_CODE` · `JOB_TITLE` | 없음 |
| `APPLICANT_KIND`(유형, 모르면 NULL) | `applicant_type_id`(NOT NULL, 유형 표를 가리킨다). 경력유형을 모르면 줄을 만들지 않는다 |
| `SOURCE_KIND` | 없음(`track` 으로 충분) |
| 유니크 (`RECRUITMENT_ID`, `APPLICANT_NO`) | 유니크 (`new_grad_recruitment_id`, `track`, `applicant_number`)(2026-12-03, 칸 순서는 2026-12-04) |

**올리기 오류 기록** `IV_UPLOAD_BATCH` · `IV_UPLOAD_ERROR`: 뺌. 파일 전체가 거절된 올리기는 아무것도 바뀌지 않으므로 남기지 않는다. 행마다의 오류도 저장하지 않는다.

### 3.3 경력 가져오기 · 첨부파일

`IV_EX_SYNC` → `experienced_applicant_import`

| PoC | 새 설계 |
|---|---|
| 수 넷(지원자 · 더함 · 면접 · 그대로 둠) | 수 여덟(받음 · 새로 옴 · 바뀜 · 그대로 · 빠짐 · 잠김 · 첨부파일 · 일정 알림) |
| 성공한 것만 | 상태 `RUNNING` · `SUCCEEDED` · `FAILED`, 실패 까닭, 끝난 때. 동시에 하나만 |

`IV_EX_ATTACH` → `experienced_applicant_attachment`

| PoC | 새 설계 |
|---|---|
| 가져올 때마다 모두 다시 추출 | **파일 지문**(`file_fingerprint`)이 바뀐 파일만 추출 |
| 원본 정보 없음(문서유형 · 파일명 · 크기 · 위치) | `document_type`, `file_name`, `file_size`, `file_kind`, `storage_path`(원본은 파일 저장소) |
| `STATUS`, `REASON_CODE` | `extraction_status`(`RUNNING` · `OK` · `LOW` · `FAILED`), `extraction_failure_reason`(글) |
| `ROUND_NO`, `REEXTRACTED_BY`(이름 글자), `STARTED_AT` | `extraction_round`, `extracted_by`(사번), `STARTED_AT` 없음 |
| - | `extracted_character_count`(뽑힌 글자 수) |
| 사전 리포트가 어떤 첨부파일을 썼는지 남지 않는다 | **새 표 `pre_interview_report_attachment`**: 사전 리포트마다 첨부파일마다 쓴 회차 / 쓰지 못함 |

### 3.4 에이전트 설정 · 페르소나

`IV_RECRUIT_TYPE` → `applicant_type`: `IS_ENABLED` 뺌(유형을 끄는 화면이 없음). 유니크가 (`TRACK`, `TYPE_CODE`) → `applicant_type_code` 하나. `SORT_NO` → `sort_order`.

`IV_INTERVIEW_KIND` → `interview_kind`

| PoC | 새 설계 |
|---|---|
| `KIND_CODE` NULL 허용 | `interview_kind_code` NOT NULL(경력은 관리자가 채용 시스템 코드, 신입은 `KIND_` + 번호) |
| `IS_LIVE_ENABLED` | `is_ai_enabled` |
| `IS_EVER_USED` | `has_been_enabled` |
| 등록 · 고친 칸 없음 | `created_at/by`, `updated_at/by` |

`IV_QUESTION_SETTING` → `question_generation_setting`

| PoC | 새 설계 |
|---|---|
| 자기 `ID` + 유니크 `INTERVIEW_KIND_ID` | 기본 키 = `interview_kind_id`(1 : 1) |
| `MAX_QUESTIONS` · `MAX_FOLLOW_UPS` NULL 허용 | NOT NULL + 범위 검사(1~10, 0~4) |
| `PERSONA_ID` | 뺌(2026-12-03 기본 페르소나를 없앰. 페르소나는 질문 묶음에) |
| 금지 질문 `BAN_TEXT` CLOB, 저장한 때를 따로(`BAN_AT/BY`, `SAVED_AT/BY`) | `banned_question` VARCHAR2(1000), 고친 때 하나(`updated_at/by`) |

`IV_QUESTION_TYPE` → `question_type`

| PoC | 새 설계 |
|---|---|
| 면접 종류를 가리킨다(`INTERVIEW_KIND_ID`) | **질문 준비를 가리킨다**(`question_generation_setting_id`, 2026-12-01 사용자 결정) |
| `CONDITION_JOIN`(AND/OR) + 조건 표 `IV_QTYPE_CONDITION` | **둘 다 뺌**(대상 조건은 개발에서 뺀다, 2026-12-01) |
| `CRITERIA` NULL 허용 | `generation_criteria` NOT NULL |
| `DESCRIPTION` 1000자 NULL 허용 | 500자 NOT NULL |
| `EXAMPLES` · `FALLBACK_TEXT` · `BAN_TEXT` CLOB | VARCHAR2(1000 · 500 · 1000) |
| 이름 겹침 막지 않음 | 유니크 (질문 준비, 이름) |

`IV_FOLLOW_UP_SETTING` → `follow_up_setting`: 기본 키 = 면접 종류. `PROMPT_TEXT`(NULL 허용) → `generation_guide`(NOT NULL), `RECOMMEND_COUNT` → `recommendation_count`(1~3 검사), `IS_PERSONA_TONE` → `use_persona_tone`, `BAN_TEXT` CLOB → `banned_question` VARCHAR2.

`IV_REPORT_SETTING` → `report_setting`: 기본 키 = 면접 종류. `INCLUDE_BAD` → `include_weak`. "넷 가운데 하나 이상 Y" 검사를 더함. `PROMPT_TEXT` → `writing_guide`(NOT NULL).

`IV_REPORT_ITEM` → `report_item`: 리포트 작성을 가리키는 칸은 같다. 유니크 (리포트 작성, 이름)를 더함. `DESCRIPTION` 1000 → 500자. 저장할 때 항목을 지우고 다시 넣지 않고, 있던 항목은 `id` 를 두고 고친다.

`IV_PERSONA` → `persona`

| PoC | 새 설계 |
|---|---|
| `QUESTION_KIND`, `FOLLOW_UP_KIND`, `FIT_NOTE`, `GUARD_NOTE`, `TONE` | `question_style`, `follow_up_style`, `suitable_situation`, `guard_rule`, `badge_tone`(NOT NULL, 배지 색 코드 `BADGE_COLOR`) |
| `IS_RECOMMENDED` | 뺌 |
| 고친 칸 없음 | `updated_at/by`, `created_by` |
| 가리키는 곳이 있어도 지울 수 있다 | 질문 준비 · 질문 묶음이 가리키면 지우지 못하고 사용을 끈다 |

### 3.5 면접 · 일정

`IV_INTERVIEW` → `interview`

| PoC | 새 설계 |
|---|---|
| 면접 종류를 글자로(`INTERVIEW_TYPE` JOB · PERSONALITY), `TRACK` | `interview_kind_id`(면접 종류 표를 가리킨다). 구분은 지원자에서 읽는다 |
| `STATUS`(취소 포함) | **상태 칸 없음.** 경력의 진행은 면접 방에서 읽고, 취소는 두지 않는다 |
| `SCHEDULED_AT`(시각), `DURATION_MINUTES` | `interview_at`(날짜만). 경력의 시작 · 끝 · 장소는 경력 일정 표에 |
| `INTERVIEW_MODE`, `SEQ_NO`(차수), `PERSONA_ID`, `RECRUITMENT_ID` | 모두 뺌 |
| 면접을 일정이 들어올 때 만든다(경력) | **지원자를 올리거나 가져올 때** 그 유형의 면접 종류마다 만든다 |
| 유니크 없음 | 유니크 (지원자, 면접 종류) |

`IV_INTERVIEW_ASSIGNEE` → `interview_interviewer`: 기본 키 (면접, 사번). `USER_ID` → `employee_number`, `MATCHED_BY` → `assignment_source`. **PoC는 경력만 넣어 신입 면접위원이 권한 확인에서 막혔다. 새 설계는 신입 · 경력 모두 넣는다.**

`IV_NG_GROUP` → `new_grad_interviewer_group` + 새 표 셋

| PoC | 새 설계 |
|---|---|
| 조 코드 · 면접일(`DATE`)만 | 기본 키 (채용 시즌, 면접 종류, 조 코드), `interview_at`(TIMESTAMP), `version`(함께 고치기 막기), 마지막으로 바꾼 올리기(2026-12-03에 채용 시즌 아래로 옮김) |
| 지원자 · 면접위원의 조 배정은 `IV_NG_FILE` 의 일정 파일 JSON 안(`SCHEDULE_APPLICANT` · `SCHEDULE_INTERVIEWER`) | `new_grad_applicant_schedule`(지원자 → 조 · 순번 · 오전/오후), `new_grad_interviewer_schedule`(조 → 사번 · 녹스아이디). 둘 다 채용 시즌을 기본 키의 앞 칸으로 가진다(2026-12-03) |
| 올린 기록 없음 | `new_grad_schedule_upload`(파일 올리기 · 조 고치기마다 한 줄. 올린 범위 칸은 두지 않는다 — 2026-12-03에 뺐다) |
| 일정 파일 둘, 한 조가 모든 면접 종류를 맡음 | 면접 종류(인성 · 직무)마다 파일 둘, 모두 넷. 일정 표 넷에 `interview_kind_code`, 조는 (면접 종류, 조 코드)로 가린다(2026-12-03 사용자 결정) |

`IV_EX_INTERVIEW` → `experienced_interview_schedule` + `experienced_interview_schedule_interviewer`

| PoC | 새 설계 |
|---|---|
| `SOURCE_INTERVIEW_ID` | `schedule_number`(유니크) |
| `INTERVIEW_ID` NOT NULL(일정 = 면접) | NULL 허용 + `match_status`(`MATCHED` · `DUPLICATE` · `UNKNOWN_KIND` · `NO_APPLICANT`). 맞는 면접 줄이 없는 일정도 남긴다 |
| `ROOM_NAME` | `place_name` |
| 시각 없음(면접 표에) | `start_at` · `end_at` |
| 면접위원은 배정 표에 바로 | 일정의 면접위원을 따로 표로 두고, 거기서 면접 × 면접위원을 채운다 |
| `APPLICANT_ID` · 면접 종류 코드 없음 | `applicant_number`, `interview_kind_code` |

### 3.6 사전 리포트 · 질문

`IV_BRIEFING` → `pre_interview_report`

| PoC | 새 설계 |
|---|---|
| **면접마다 하나**(유니크 `INTERVIEW_ID`) | **지원자마다**, 다시 만들면 한 줄 더(`is_current`) |
| `PERSONA_ID` | 뺌(페르소나는 질문 묶음에) |
| `EXCLUDED_FIELDS` | 뺌(블라인드 칸은 넣지 않는다) |
| `SUMMARY_JSON` | `content`(JSON 모양을 문서에 정함) |
| `STATUS` | `generation_status`(`RUNNING` · `SUCCEEDED` · `FAILED`) + `failure_reason` |
| - | `creation_cause`, `needs_regeneration` · `needs_regeneration_cause`, `created_at/by` |

`IV_NG_QSET` · `IV_EX_QSET` · `IV_MY_QSET` → `interview_question_set` 하나

| PoC | 새 설계 |
|---|---|
| 신입 · 경력 · 내 묶음이 표 셋 | 한 표, `creator_kind`(`DEFAULT` · `INTERVIEWER`) + `interviewer_employee_number` |
| 면접마다 하나(유니크), 회차 `ROUND_NO` 로 덮어씀 | 다시 만들 때마다 한 줄, `is_current` |
| 내 묶음은 질문을 `QUESTIONS_JSON` 한 칸에 | 모든 묶음의 질문이 `interview_question` 줄 |
| `TARGET_COUNT` | `target_question_count`(1~10 검사) |
| `MAX_FOLLOW_UPS`(만들 때의 예상 꼬리 질문 수) | **옮겨 적지 않는다**(목표 질문 수만 옮겨 적는다) |
| `REASONS`, `NOTE_TEXT`(내 묶음) | `regeneration_reasons`, `regeneration_note` |
| `REQUESTED_AT/BY`(이름 글자) | `created_at/by`(사번) |
| - | `persona_id`(기본 묶음도), `pre_interview_report_id`, `generation_result`(`RUNNING` · `OK` · `SHORT` · `FALLBACK` · `FAILED`), `failure_reason`, `ai_model_name`, `creation_cause`, `needs_regeneration` |

`IV_QUESTION` → `interview_question`

| PoC | 새 설계 |
|---|---|
| 면접을 가리킨다(`INTERVIEW_ID`) | 질문 묶음을 가리킨다 |
| `CATEGORY`(글) | `question_type_id`(외래 키) + `question_type_name`(만든 때 이름) |
| `INTENT`(목업에서는 "참고한 지원자 정보: …") | `referenced_information` |
| `SOURCE_KIND`(QUESTION_TYPE / FOLLOW_UP) | 뺌(`parent_question_id` 가 있으면 예상 꼬리 질문) |
| `IS_ASKED`, `ASKED_AT_SEQ`(질문마다 하나) | **새 표 `question_asked_mark`**(면접위원마다) |
| `IS_HIDDEN`(예상 꼬리 질문 숨김) | 뺌. 채택(`follow_up_adoption`)이 있으면 그 면접위원에게 보인다 |
| `IS_FALLBACK` NULL 허용 | NOT NULL |

`IV_QUESTION_FEEDBACK`(면접위원의 질문 의견 · 투표 JSON): 뺌. 지금 목업 화면에 없다.

`IV_QUESTION_BANK`(질문 은행): 아직 설계하지 않았다(미정 16번).

`IV_NG_REGEN_PLAN`(신입 "모두 다시 만들기" 예약): 아직 설계하지 않았다(미정 8번).

### 3.7 면접 진행 (면접 방)

`IV_ROOM` → `interview_session`

| PoC | 새 설계 |
|---|---|
| `STATUS` | `session_status`(`CREATED` · `LIVE` · `ENDED`) + 검사(시작했으면 시작 때 있음) |
| `ENDED_BY_USER_ID`(사용자 번호) | `ended_by`(사번), `started_by` 더함 |
| 메인 면접위원 없음 | `main_interviewer_employee_number`(마이크를 맡은 사람) |
| `POST_STT_MODEL` | `speech_recognition_model_name` |

`IV_ROOM_EVENT`(방 기록, JSON): 뺌. 시작 · 끝은 면접 방에 있고, 마이크 끊김 같은 오류는 운영 로그로 충분하다.

`IV_UTTERANCE` → `interview_utterance`

| PoC | 새 설계 |
|---|---|
| `RAW_TEXT` · `REFINED_TEXT` CLOB | VARCHAR2(1000). 넘으면 Agent가 다음 토막으로 나눈다 |
| `SOURCE_KIND`(LIVE / POST: 면접 중 받아 적기 / 끝난 뒤 다시 받아 적기) | **뺌** |
| `MATCHED_QUESTION_ID` | `interview_question_id`(외래 키) |
| `START_MS` · `END_MS` NUMBER(19) | `start_offset_milliseconds` · `end_offset_milliseconds` NUMBER(10) |
| `SPEAKER_METHOD` NOT NULL | NULL 허용, 다섯 값 검사 |
| `SAVED_AT` | `created_at`. 말한 사람을 고치면 `updated_at/by` |

`IV_FOLLOW_UP` → 표 셋

| PoC | 새 설계 |
|---|---|
| 추천 하나에 `IS_USED` 하나(면접위원 구분 없음) | 추천 `follow_up_recommendation` + **채택 `follow_up_adoption`(면접위원마다, 눌러서 / 말로)** + **물었음 `question_asked_mark`** |
| `BASED_ON_SEQ`(말 순번) | `interview_utterance_id`(외래 키) |
| `QUESTION_ID` | `interview_question_id` + 미리 만든 예상 꼬리 질문이면 `prepared_question_id` |
| `CLIENT_ID`(Agent가 보낸 중복 막기 값) | **뺌** |
| `RATIONALE` 1000자 | 500자 |
| `ORIGIN_KIND` | `PREPARED` · `ANSWER` 두 값 검사 |

`IV_MY_MEMO` → `interviewer_memo`: 기본 키 (면접, 사번). `USER_ID` → `employee_number`, `SAVED_AT` → `updated_at`. 등록일 · 등록자 더함.

### 3.8 면접 뒤

`IV_REPORT` → `interview_report`

| PoC | 새 설계 |
|---|---|
| 버전마다 한 줄(유니크 면접 + `VERSION_NO`) | **면접마다 한 줄**(기본 키 = 면접). 다시 만들기 버튼이 없다 |
| `BASIS`, `DETAIL_LEVEL` | 뺌 |
| 작업 상태는 `IV_AI_JOB` | `report_status`(6값) · `attempt_count` · `next_attempt_at` · `failure_reason` 을 이 표에 |
| `CONTENT_JSON` | `content`(JSON 모양을 문서에 정함) |
| - | `referenced_question_count` |

`IV_AI_JOB`(AI 작업 공통 상태 · 작업자 · 입력값): 뺌. 사전 리포트 · 질문 묶음 · 첨부파일 추출 · AI 리포트 · 메일은 각자 표에 상태를 둔다. `WORKER_ID`(어느 서버가 잡았나) · `PAYLOAD` 는 두지 않는다.

`IV_MAIL_DELIVERY` → `mail_delivery`

| PoC | 새 설계 |
|---|---|
| 면접을 가리킨다, 유니크 (면접, 사번) | AI 리포트를 가리킨다, 기본 키 (리포트, 사번) |
| `SUBJECT`, `BODY`, `RECIPIENT_NAME` 저장 | 뺌(리포트 내용에서 그때 만든다) |
| `RECIPIENT_ID` | `recipient_email` |
| `ATTEMPTS`, `NEXT_RETRY_AT`, `ERROR_MESSAGE` | `attempt_count`, `next_attempt_at`, `failure_reason` |
| `UPDATED_AT` | 뺌 |

### 3.9 평가 (뺌)

`IV_EVAL_CRITERION` · `IV_EVALUATION` · `IV_AI_EVALUATION`: 4차 미팅 D6(평가 기능 제외)에 따라 모두 뺐다. 리포트 항목(`report_item`)은 평가 항목이 아니라 AI 리포트를 나눠 정리하는 기준이다.

## 4. 구조가 다른 종류별로 본 차이

3절은 영역(화면 단위)으로 나눴다. 이 절은 같은 차이를 **구조가 어떻게 바뀌었는지**로 다시 묶는다. 한 표가 여러 종류에 들어갈 수 있다.

### 4.1 한눈에

| 종류 | 무엇이 바뀌었나 | 해당 수 |
|---|---|---|
| A. 나눔 | PoC 표 하나 → 새 표 여럿 | 5 |
| B. 합침 | PoC 표 여럿 → 새 표 하나 | 1 |
| C. JSON 칸 → 표 | 덩어리 글자 한 칸 → 줄 단위 표 | 4 |
| D. 칸 → 표 | 줄 안의 예 · 아니오 · 날짜 칸 → 따로 된 표 | 4 |
| E. 표 → 칸 | 따로 된 표 → 다른 표의 칸 | 2 |
| F. 한 줄의 뜻(단위) | 같은 표인데 무엇마다 한 줄인지가 다름 | 7 |
| G. 가리키는 대상 | 무엇을 가리키는지가 다름 | 8 |
| H. 기본 키 | 번호 대신 받은 키 · 부모 키 | 26개 표 |
| I. 지난 것 | 덮어쓰기 ↔ 줄로 남기기 | 5 |
| J. 줄이 생기는 때 | 언제 줄을 만드나 | 4 |
| K. 무결성 | DB가 지키는 규칙 | 4 |
| L. 없앤 축 | 데이터를 나누던 기준을 없앰 | 4 |

### 4.2 A. 나눔 (표 하나 → 여럿)

| PoC | 새 설계 | 나눈 까닭 |
|---|---|---|
| `IV_USER_ACCOUNT` | `permission` + `permission_assignment` + 사내 `USER` | 사람 정보는 사내 표에 있고, 권한은 개인 · 부서에 여러 개 줄 수 있어야 한다 |
| `IV_CANDIDATE` | `applicant` + 신입 원본 8표 + 경력 원본 6표 | 신입 · 경력의 들어오는 길 · 키 · 칸이 다르다. 면접부터는 공통 표 하나로 가리킨다 |
| `IV_FOLLOW_UP` | `follow_up_recommendation` + `follow_up_adoption` + `question_asked_mark` | 추천은 모두가 같이 보고, 채택 · 물었음은 면접위원마다 따로다 |
| `IV_EX_INTERVIEW` | `experienced_interview_schedule` + `experienced_interview_schedule_interviewer` | 받은 일정의 면접위원을 원본 그대로 남기고, 거기서 공통 표를 채운다 |
| `IV_NG_GROUP` | `new_grad_interviewer_group` + `new_grad_applicant_schedule` + `new_grad_interviewer_schedule` + `new_grad_schedule_upload` | PoC는 조만 표이고 배정은 파일 JSON 안에 있었다 |

### 4.3 B. 합침 (여럿 → 하나)

| PoC | 새 설계 | 합친 까닭 |
|---|---|---|
| `IV_NG_QSET` · `IV_EX_QSET` · `IV_MY_QSET` | `interview_question_set` | 신입 · 경력 · 면접위원 묶음의 모양이 같다. 만든 쪽(`creator_kind`)으로 나눈다. 받아 적은 말 · 추천 · 물었음이 한 질문 표만 가리키면 된다 |

### 4.4 C. JSON 칸 → 줄 단위 표

| PoC 칸 | 새 설계 | 얻는 것 |
|---|---|---|
| `IV_NG_FILE.ROWS_JSON`(정보 파일 8종 · 일정 파일 2종) | 신입 원본 8표, 신입 일정 2표 | 지원자 한 명만 찾거나 바꿀 수 있다. 면접일이 지난 지원자의 줄만 남길 수 있다 |
| `IV_EX_TABLE.ROWS_JSON` | 경력 원본 6표 | 지원자마다 지문으로 견주어 바뀐 사람만 바꾼다 |
| `IV_MY_QSET.QUESTIONS_JSON` | `interview_question` 줄 | 면접위원이 다시 만든 질문도 받아 적은 말 · 추천 · 물었음이 가리킬 수 있다 |
| `IV_CANDIDATE.PROFILE_JSON` | 없앰(원본 표에서 읽는다) | 같은 정보를 두 곳에 두지 않는다 |

JSON으로 남긴 곳은 둘이다: `pre_interview_report.content`, `interview_report.content`. 둘 다 AI가 만든 결과를 보여 주기만 하고 DB에서 찾지 않는다.

### 4.5 D. 칸 → 표

| PoC 칸 | 새 표 | 까닭 |
|---|---|---|
| `IV_USER_ACCOUNT.GRANT_EXPIRES_ON` · `GRANT_NEW_GRAD_LAST` · `GRANT_EXPERIENCED_LAST` | `permission_assignment`(받은 곳마다 한 줄) | 신입 · 경력에서 받은 권한을 따로 다룬다 |
| `IV_FOLLOW_UP.IS_USED` | `follow_up_adoption` | 면접위원마다 채택이 다르다 |
| `IV_QUESTION.IS_ASKED` · `ASKED_AT_SEQ` | `question_asked_mark` | 면접위원마다 물었음이 다르고, 답변에서 만든 꼬리 질문에도 표시한다 |
| `IV_QUESTION.IS_HIDDEN` | `follow_up_adoption`(채택하면 그 면접위원에게 보인다) | 숨김도 면접위원마다 다르다 |

### 4.6 E. 표 → 칸

| PoC 표 | 새 설계의 칸 | 까닭 |
|---|---|---|
| `IV_AI_JOB`(공통 작업 상태) | 각 표의 상태 칸: `pre_interview_report.generation_status`, `interview_question_set.generation_result`, `experienced_applicant_attachment.extraction_status`, `interview_report.report_status` · `attempt_count` · `next_attempt_at`, `mail_delivery.delivery_status` … | 공통 표에 두면 상태가 두 곳으로 갈라진다 |
| `IV_ROOM_EVENT`(방 기록) | `interview_session.started_at/by` · `ended_at/by` | 남길 것은 시작 · 끝뿐이고 나머지는 운영 로그로 충분하다 |

### 4.7 F. 한 줄의 뜻(단위)이 바뀜

| 표 | PoC: 무엇마다 한 줄 | 새 설계: 무엇마다 한 줄 |
|---|---|---|
| 사전 리포트 | 면접마다 하나 | 지원자마다, 다시 만들 때마다 한 줄 |
| 질문 묶음 | 면접마다 하나(내 묶음은 면접 × 사용자마다 하나) | 면접 × 만든 쪽마다, 다시 만들 때마다 한 줄 |
| AI 리포트 | 면접 × 버전마다 | 면접마다 하나 |
| 메일 | 면접 × 사번 | AI 리포트 × 사번 |
| 물었음 | 질문마다 하나(칸) | 질문 × 면접위원마다 |
| 신입 원본 기록 | 정보 종류마다 시스템 전체에 하나 | 올릴 때마다 한 줄 |
| 권한 | 사람마다 하나(칸) | 사람(또는 부서) × 권한 × 받은 곳마다 |

### 4.8 G. 가리키는 대상이 바뀜

| 칸 | PoC가 가리키던 것 | 새 설계가 가리키는 것 |
|---|---|---|
| 질문 유형 | 면접 종류(`INTERVIEW_KIND_ID`) | 질문 준비(`question_generation_setting_id`) |
| 면접 질문 | 면접(`INTERVIEW_ID`) | 질문 묶음(`interview_question_set_id`) |
| 메일 | 면접 | AI 리포트 |
| 꼬리 질문 추천의 근거 | 말 순번 숫자(`BASED_ON_SEQ`) | 받아 적은 말의 번호(`interview_utterance_id`, 외래 키) |
| 면접의 면접 종류 | 글자 `INTERVIEW_TYPE`(JOB · PERSONALITY 고정) | 면접 종류 표(`interview_kind_id`). 관리자가 더한 면접 종류도 담긴다 |
| 사람 | 사용자 번호 `USER_ID` 또는 이름 글자 | 사번(사내 `USER`) |
| 페르소나 | 면접(`IV_INTERVIEW.PERSONA_ID`) · 사전 리포트 | 질문 묶음(만들 때 쓴 것). 질문 준비의 기본 페르소나는 2026-12-03에 없앴다 |
| 질문 묶음의 근거 | 없음 | 사전 리포트(`pre_interview_report_id`) |

### 4.9 H. 기본 키 방식

PoC는 모든 표가 번호 `ID` 를 기본 키로 쓰고, 진짜 키는 유니크로 따로 걸었다. 새 설계는 다른 표가 가리키지 않으면 진짜 키를 기본 키로 쓴다(26개 표).

| 기본 키로 쓰는 것 | 표 |
|---|---|
| 받은 키(접수번호 · 지원자ID [+ 순번]) | 신입 원본 8표, 경력 원본 6표, 신입 지원자 일정 |
| 부모의 번호(1 : 1) | 질문 준비 · 꼬리 질문 추천 · 리포트 작성(면접 종류), AI 리포트(면접) |
| 이어 주는 두 키 | 면접 × 면접위원, 신입 면접위원 일정, 경력 일정 × 면접위원, 채택, 메모, 메일 |
| 받은 코드 | 평가위원조(채용 시즌 + 면접 종류 + 조 코드) |

### 4.10 I. 지난 것을 다루는 방식

| 대상 | PoC | 새 설계 |
|---|---|---|
| 사전 리포트 | 덮어씀 | 줄로 남김(`is_current`) |
| 질문 묶음 | 회차 숫자만 올리고 덮어씀 | 줄로 남김(`is_current`) |
| AI 리포트 | 버전으로 남김 | 한 줄(다시 만들기가 없다) |
| 권한 | 만료돼도 남김 | 만료 · 거두기 = 지움 |
| 신입 원본 | 마지막 파일만 남김 | 지금 줄만 두되, 올린 기록은 올릴 때마다 남김 |

### 4.11 J. 줄이 생기는 때

| 대상 | PoC | 새 설계 |
|---|---|---|
| 면접 줄 | 일정이 들어올 때(경력) | 지원자를 올리거나 가져올 때, 그 유형의 면접 종류마다 |
| 경력 일정 | 면접 줄과 함께(맞는 면접이 있어야 한다) | 맞는 면접이 없어도 남기고 `match_status` 로 알린다 |
| 면접위원 사용자 | 일정이 들어오면 사용자를 만든다 | 사용자를 만들지 않고 권한 줄만 더한다 |
| 질문 묶음 | 면접마다 미리 | 처음 만들 때(줄이 없으면 "만들기 전") |

### 4.12 K. DB가 지키는 규칙(무결성)

| 규칙 | PoC | 새 설계 |
|---|---|---|
| 외래 키 | 0 | 47(우리 표끼리) |
| 검사 규칙 | 0 | 코드 값 · Y/N · 숫자 범위 · "둘 중 하나만" 등 |
| 지금 쓰는 줄은 하나 | 없음(유니크로 하나만 두었다) | 함수 유니크 인덱스(사전 리포트 · 질문 묶음) |
| 면접위원마다 한 번 | 유니크 | 같음. 물었음 표시는 대상이 둘이라 함수 유니크 인덱스 둘 |

### 4.13 L. 없앤 축

| 축 | PoC | 새 설계 |
|---|---|---|
| ~~채용 시즌~~ | `IV_RECRUITMENT`, 지원자 · 면접 · 올리기가 `RECRUITMENT_ID` 로 나뉨 | 2026-12-03부터 신입은 다시 채용 시즌으로 나눈다(1절 16번). 경력만 나누지 않는다 |
| 직무 | `IV_JOB_POSTING`(JD), 지원자 · 사용자 · 질문 은행의 `JOB_CODE` | 없다 |
| 면접 종류 고정 값 | `INTERVIEW_TYPE` JOB · PERSONALITY 둘 | 면접 종류 표(관리자가 더하고 뺀다) |
| 평가 | 평가 항목 · 면접위원 평가 · AI 평가 | 없다(4차 미팅 D6) |

## 5. 이 비교에서 새로 보인 것 (확인할 것)

PoC에는 있었는데 새 설계에서 빠진 것 가운데, 일부러 뺐다는 기록이 없는 것이다. 정해 주시면 설계에 반영한다.

| # | 빠진 것 | 왜 확인하나 |
|---|---|---|
| 1 | 받아 적은 말의 `SOURCE_KIND`(LIVE / POST) | PoC는 면접이 끝난 뒤 녹음을 다시 받아 적어(POST) 고친 글로 바꾼다. 새 설계도 음성 인식 모델 이름은 남기므로, 끝난 뒤 다시 받아 적기를 하면 구분 칸이 필요하다 |
| 2 | 꼬리 질문 추천의 `CLIENT_ID` | Agent가 같은 추천을 두 번 보내도 한 번만 저장하게 하는 값이다. 없으면 재전송 때 추천이 둘로 남는다 |
| 3 | 질문 묶음의 `MAX_FOLLOW_UPS` | 목표 질문 수는 옮겨 적는데 예상 꼬리 질문 수는 옮겨 적지 않는다. 화면에서 "꼬리 질문 2/2" 같은 표시를 하려면 필요하다 |
| 4 | AI 리포트의 "만들지 않음" 까닭 | 목업은 `skipReason` 을 보여 준다. 새 설계에는 `SKIPPED` 상태만 있고 까닭 칸이 없다(`failure_reason` 을 같이 쓸지 정한다) |
| 5 | 시간대 규칙 | PoC는 `database.md` 에 "Asia/Seoul 값을 시간대 없이 저장"을 적었다. 새 설계 규칙 문서에는 아직 없다 |
| 6 | 개발팀 엔티티 맞추기 | PoC는 엔티티 → 스크립트, 새 설계는 문서 → 스크립트다. 개발팀이 엔티티를 새 스크립트에 맞춰야 `ddl-auto=validate` 로 뜬다. 넘길 때 이 순서를 알려야 한다 |
