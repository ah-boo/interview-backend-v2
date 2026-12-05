# DB 구조 그림 (ERD)

> 다루는 것: 표 82개와 그 사이의 관계. `db/oracle/schema.sql` 에서 뽑아 만든 그림이다(2026-11-30). 표와 칸의 설명은 [database.md](database.md).
>
> **표 사이에 외래 키가 없다.** 프로젝트 규칙(엔티티 사이의 연관 금지)대로 번호만 저장한다. 아래의 선은 번호 칸의 이름으로 본 논리적 관계이고, DB 가 지켜 주지 않는다(코드가 지킨다).
>
> 선 읽는 법: `||--o{` 는 "하나에 여러 개", `||--o|` 는 "하나에 많아야 하나", 왼쪽이 `|o` 면 그 번호가 비어 있을 수 있다. 칸의 `PK` 는 기본 키, `FK` 는 다른 표의 번호를 담는 칸이다.
>
> 스키마를 바꾸면 `./gradlew generateOracleSchema` 로 `schema.sql` 을 다시 만든 뒤 이 그림도 고친다.
>
> `persona` 는 새 DB 설계(`docs/db-v2/`)로 옮긴 표라 이름이 소문자이고 IV_ 가 없다(2026-12-04). 2026-12-05에 새 구상(`docs/db-v2/20261204/persona-db.md`)으로 다시 옮겨 ID 가 글자(`persona_id`)이고 삭제 유무 칸이 있다. 페르소나를 가리키는 `PERSONA_ID` 칸도 모두 글자다. 같은 날 더한 코드 표 `common_code_group` · `common_code` 는 이 그림에 아직 없다(`docs/db-v2/db-entity-erd.md` 에 있다).

## 1. 한눈에: 중심이 되는 표

면접(`IV_INTERVIEW`)이 가운데에 있다. 지원자와 채용이 그 위에, 사전 리포트 · 질문 · 방 · 평가 · 리포트 · 작업이 그 아래에 달린다. 번호 칸만 보인다.

```mermaid
erDiagram
    IV_RECRUITMENT ||--o{ IV_CANDIDATE : "RECRUITMENT_ID"
    IV_CANDIDATE ||--o{ IV_INTERVIEW : "CANDIDATE_ID"
    IV_RECRUITMENT ||--o{ IV_INTERVIEW : "RECRUITMENT_ID"
    IV_INTERVIEW ||--o{ IV_INTERVIEW_ASSIGNEE : "INTERVIEW_ID"
    IV_USER_ACCOUNT ||--o{ IV_INTERVIEW_ASSIGNEE : "USER_ID"
    IV_INTERVIEW ||--o| IV_BRIEFING : "INTERVIEW_ID"
    IV_INTERVIEW ||--o{ IV_QUESTION : "INTERVIEW_ID"
    IV_QUESTION |o--o{ IV_QUESTION : "PARENT_QUESTION_ID"
    IV_USER_ACCOUNT |o--o{ IV_ROOM : "ENDED_BY_USER_ID"
    IV_INTERVIEW ||--o| IV_ROOM : "INTERVIEW_ID"
    IV_QUESTION |o--o{ IV_UTTERANCE : "MATCHED_QUESTION_ID"
    IV_ROOM ||--o{ IV_UTTERANCE : "ROOM_ID"
    IV_QUESTION |o--o{ IV_FOLLOW_UP : "QUESTION_ID"
    IV_ROOM ||--o{ IV_FOLLOW_UP : "ROOM_ID"
    IV_INTERVIEW ||--o{ IV_EVALUATION : "INTERVIEW_ID"
    IV_USER_ACCOUNT ||--o{ IV_EVALUATION : "USER_ID"
    IV_INTERVIEW ||--o| IV_AI_EVALUATION : "INTERVIEW_ID"
    IV_INTERVIEW ||--o{ IV_REPORT : "INTERVIEW_ID"
    IV_INTERVIEW ||--o{ IV_AI_JOB : "INTERVIEW_ID"
    IV_INTERVIEW ||--o{ IV_MAIL_DELIVERY : "INTERVIEW_ID"
    IV_INTERVIEW ||--o| IV_NG_QSET : "INTERVIEW_ID"
    IV_INTERVIEW ||--o| IV_EX_QSET : "INTERVIEW_ID"
    IV_INTERVIEW ||--o| IV_EX_INTERVIEW : "INTERVIEW_ID"
    IV_INTERVIEW ||--o{ IV_MY_QSET : "INTERVIEW_ID"
    IV_USER_ACCOUNT ||--o{ IV_MY_QSET : "USER_ID"
    IV_INTERVIEW ||--o{ IV_MY_MEMO : "INTERVIEW_ID"
    IV_USER_ACCOUNT ||--o{ IV_MY_MEMO : "USER_ID"
```

## 2. 채용 · 지원자 · 면접

채용 공고와 직무, 지원자, 면접과 배정된 면접위원, 사용자.

```mermaid
erDiagram
    IV_RECRUITMENT ||--o{ IV_JOB_POSTING : "RECRUITMENT_ID"
    IV_RECRUITMENT ||--o{ IV_CANDIDATE : "RECRUITMENT_ID"
    IV_CANDIDATE ||--o{ IV_INTERVIEW : "CANDIDATE_ID"
    persona |o--o{ IV_INTERVIEW : "PERSONA_ID"
    IV_RECRUITMENT ||--o{ IV_INTERVIEW : "RECRUITMENT_ID"
    IV_INTERVIEW ||--o{ IV_INTERVIEW_ASSIGNEE : "INTERVIEW_ID"
    IV_USER_ACCOUNT ||--o{ IV_INTERVIEW_ASSIGNEE : "USER_ID"
    IV_RECRUITMENT {
        number ID PK
        datetime CREATED_AT
        date END_DT
        date START_DT
        string TITLE
        string TRACK
    }
    IV_JOB_POSTING {
        number ID PK
        text JD_TEXT
        string JOB_CODE
        number RECRUITMENT_ID FK
        string TITLE
        datetime UPDATED_AT
    }
    IV_CANDIDATE {
        number ID PK
        string APPLICANT_NO
        string APPLICANT_KIND
        string BLINDED_FIELDS
        datetime CREATED_AT
        string JOB_CODE
        string JOB_TITLE
        string NAME
        text PROFILE_JSON
        number RECRUITMENT_ID FK
        string SOURCE_KIND
        string TRACK
        datetime UPDATED_AT
    }
    IV_INTERVIEW {
        number ID PK
        number CANDIDATE_ID FK
        datetime CREATED_AT
        number DURATION_MINUTES
        string INTERVIEW_MODE
        string PERSONA_ID FK
        number RECRUITMENT_ID FK
        datetime SCHEDULED_AT
        number SEQ_NO
        string STATUS
        string TRACK
        string INTERVIEW_TYPE
    }
    IV_INTERVIEW_ASSIGNEE {
        number ID PK
        number INTERVIEW_ID FK
        string MATCHED_BY
        number USER_ID FK
    }
    IV_USER_ACCOUNT {
        number ID PK
        number IS_ACTIVE
        string DEPARTMENT
        string EMPLOYEE_NO
        date GRANT_EXPERIENCED_LAST
        date GRANT_EXPIRES_ON
        date GRANT_NEW_GRAD_LAST
        string JOB_CODES
        string NAME
        string ROLE_CODE
        datetime ROLE_AT
        string ROLE_BY
    }
    persona {
        string persona_id PK
        string persona_name
        string description
        string interview_style
        string question_length
        string follow_up_guide
        string guard_rule
        string badge_tone
        string is_enabled
        string is_deleted
        string created_by
        datetime created_at
        string updated_by
        datetime updated_at
    }
```

## 3. 사전 리포트 · 질문

면접마다의 요약과 질문, 질문 피드백, 질문 은행, 면접위원이 다시 만든 자기 질문과 메모.

```mermaid
erDiagram
    persona |o--o{ IV_INTERVIEW : "PERSONA_ID"
    IV_INTERVIEW ||--o| IV_BRIEFING : "INTERVIEW_ID"
    persona |o--o{ IV_BRIEFING : "PERSONA_ID"
    IV_INTERVIEW ||--o{ IV_QUESTION : "INTERVIEW_ID"
    IV_QUESTION |o--o{ IV_QUESTION : "PARENT_QUESTION_ID"
    IV_INTERVIEW ||--o{ IV_QUESTION_FEEDBACK : "INTERVIEW_ID"
    IV_USER_ACCOUNT ||--o{ IV_QUESTION_FEEDBACK : "USER_ID"
    agent |o--o{ IV_QUESTION_BANK : "INTERVIEW_KIND_ID"
    IV_INTERVIEW ||--o{ IV_MY_QSET : "INTERVIEW_ID"
    persona |o--o{ IV_MY_QSET : "PERSONA_ID"
    IV_USER_ACCOUNT ||--o{ IV_MY_QSET : "USER_ID"
    IV_INTERVIEW ||--o{ IV_MY_MEMO : "INTERVIEW_ID"
    IV_USER_ACCOUNT ||--o{ IV_MY_MEMO : "USER_ID"
    IV_INTERVIEW {
        number ID PK
        number CANDIDATE_ID FK
        string PERSONA_ID FK
        number RECRUITMENT_ID FK
    }
    IV_BRIEFING {
        number ID PK
        string EXCLUDED_FIELDS
        datetime GENERATED_AT
        number INTERVIEW_ID FK
        string MODEL_NAME
        string PERSONA_ID FK
        string STATUS
        text SUMMARY_JSON
    }
    IV_QUESTION {
        number ID PK
        number IS_ASKED
        number ASKED_AT_SEQ
        string CATEGORY
        datetime CREATED_AT
        number IS_FALLBACK
        number IS_HIDDEN
        string INTENT
        number INTERVIEW_ID FK
        number ORDER_NO
        number PARENT_QUESTION_ID FK
        string SOURCE_KIND
        string QUESTION_TEXT
    }
    IV_QUESTION_FEEDBACK {
        number ID PK
        number INTERVIEW_ID FK
        string OVERALL
        datetime UPDATED_AT
        number USER_ID FK
        text VOTES_JSON
    }
    IV_QUESTION_BANK {
        number ID PK
        number INTERVIEW_KIND_ID FK
        string CATEGORY
        datetime CREATED_AT
        string INTERVIEW_TYPE
        string JOB_CODE
        text SAMPLE_ANSWER
        string QUESTION_TEXT
    }
    IV_MY_QSET {
        number ID PK
        datetime CREATED_AT
        number INTERVIEW_ID FK
        string NOTE_TEXT
        string PERSONA_ID FK
        text QUESTIONS_JSON
        string REASONS
        number ROUND_NO
        number USER_ID FK
    }
    IV_MY_MEMO {
        number ID PK
        number INTERVIEW_ID FK
        text MEMO
        datetime SAVED_AT
        number USER_ID FK
    }
    IV_USER_ACCOUNT {
        number ID PK
    }
    persona {
        string persona_id PK
    }
    agent {
        string agent_id PK
    }
```

## 4. 면접 방

방, 방의 기록, 받아 적은 말, 꼬리 질문.

```mermaid
erDiagram
    IV_USER_ACCOUNT |o--o{ IV_ROOM : "ENDED_BY_USER_ID"
    IV_INTERVIEW ||--o| IV_ROOM : "INTERVIEW_ID"
    IV_ROOM ||--o{ IV_ROOM_EVENT : "ROOM_ID"
    IV_QUESTION |o--o{ IV_UTTERANCE : "MATCHED_QUESTION_ID"
    IV_ROOM ||--o{ IV_UTTERANCE : "ROOM_ID"
    IV_QUESTION |o--o{ IV_FOLLOW_UP : "QUESTION_ID"
    IV_ROOM ||--o{ IV_FOLLOW_UP : "ROOM_ID"
    IV_INTERVIEW ||--o{ IV_QUESTION : "INTERVIEW_ID"
    IV_QUESTION |o--o{ IV_QUESTION : "PARENT_QUESTION_ID"
    IV_INTERVIEW {
        number ID PK
        number CANDIDATE_ID FK
        string PERSONA_ID FK
        number RECRUITMENT_ID FK
    }
    IV_ROOM {
        number ID PK
        datetime CREATED_AT
        datetime ENDED_AT
        number ENDED_BY_USER_ID FK
        number INTERVIEW_ID FK
        string POST_STT_MODEL
        datetime STARTED_AT
        string STATUS
    }
    IV_ROOM_EVENT {
        number ID PK
        datetime CREATED_AT
        text DATA_JSON
        string MESSAGE
        number ROOM_ID FK
        string EVENT_TYPE
    }
    IV_UTTERANCE {
        number ID PK
        number END_MS
        number MATCHED_QUESTION_ID FK
        text RAW_TEXT
        text REFINED_TEXT
        number ROOM_ID FK
        datetime SAVED_AT
        number SEQ_NO
        string SOURCE_KIND
        string SPEAKER
        string SPEAKER_METHOD
        number START_MS
    }
    IV_FOLLOW_UP {
        number ID PK
        number BASED_ON_SEQ
        string CLIENT_ID
        datetime CREATED_AT
        string ORIGIN_KIND
        number QUESTION_ID FK
        string RATIONALE
        number ROOM_ID FK
        string FOLLOW_UP_TEXT
        number IS_USED
    }
    IV_QUESTION {
        number ID PK
        number INTERVIEW_ID FK
        number PARENT_QUESTION_ID FK
    }
    IV_USER_ACCOUNT {
        number ID PK
    }
```

## 5. 평가 · 리포트 · 작업 · 메일

평가 항목, 면접위원 평가, AI 참고 평가, 리포트, AI 작업, 리포트 메일.

```mermaid
erDiagram
    IV_INTERVIEW ||--o{ IV_EVALUATION : "INTERVIEW_ID"
    IV_USER_ACCOUNT ||--o{ IV_EVALUATION : "USER_ID"
    IV_INTERVIEW ||--o| IV_AI_EVALUATION : "INTERVIEW_ID"
    IV_INTERVIEW ||--o{ IV_REPORT : "INTERVIEW_ID"
    IV_INTERVIEW ||--o{ IV_AI_JOB : "INTERVIEW_ID"
    IV_INTERVIEW ||--o{ IV_MAIL_DELIVERY : "INTERVIEW_ID"
    IV_INTERVIEW {
        number ID PK
        number CANDIDATE_ID FK
        string PERSONA_ID FK
        number RECRUITMENT_ID FK
    }
    IV_EVAL_CRITERION {
        number ID PK
        string CODE
        string DESCRIPTION
        string INTERVIEW_TYPE
        number MAX_SCORE
        string NAME
        number ORDER_NO
        string TRACK
    }
    IV_EVALUATION {
        number ID PK
        string GRADE
        number INTERVIEW_ID FK
        text MEMO
        text SCORES_JSON
        number IS_SUBMITTED
        datetime SUBMITTED_AT
        datetime UPDATED_AT
        number USER_ID FK
    }
    IV_AI_EVALUATION {
        number ID PK
        datetime GENERATED_AT
        number INTERVIEW_ID FK
        string MODEL_NAME
        text OVERALL_COMMENT
        text SCORES_JSON
    }
    IV_REPORT {
        number ID PK
        string BASIS
        text CONTENT_JSON
        string DETAIL_LEVEL
        datetime GENERATED_AT
        number INTERVIEW_ID FK
        string MODEL_NAME
        number VERSION_NO
    }
    IV_AI_JOB {
        number ID PK
        datetime CREATED_AT
        string ERROR_CODE
        string ERROR_MESSAGE
        datetime FINISHED_AT
        number INTERVIEW_ID FK
        string PAYLOAD
        datetime STARTED_AT
        string STATUS
        string JOB_TYPE
        string WORKER_ID
    }
    IV_MAIL_DELIVERY {
        number ID PK
        number ATTEMPTS
        text BODY
        datetime CREATED_AT
        string EMPLOYEE_NO
        string ERROR_MESSAGE
        number INTERVIEW_ID FK
        datetime NEXT_RETRY_AT
        string RECIPIENT_ID
        string RECIPIENT_NAME
        datetime SENT_AT
        string STATUS
        string SUBJECT
        datetime UPDATED_AT
    }
    IV_USER_ACCOUNT {
        number ID PK
    }
```

## 6. 에이전트 관리

에이전트(구분 × 지원자 유형 × 면접 종류) → 질문 생성 설정 · 질문 유형 · 꼬리 질문 추천 설정 · 리포트 작성 설정 · 리포트 항목.
새 구상(`docs/db-v2/20261204/agent-db.md`)을 따르는 표 여섯이다(2026-12-05): 이름이 소문자이고 IV_ 가 없다. ID 는 글자(`AGT` · `QTP` · `RPI` + 만든 날짜 8자리 + 공용 시퀀스 번호 8자리),
지우면 줄을 지우지 않고 `is_deleted` 를 `Y` 로 바꾸며, 등록 · 수정 네 칸은 비우지 않는다(서버가 넣은 줄은 `SYSTEM`). 설정 세 표는 에이전트마다 줄이 하나씩 반드시 있어 기본 키가 `agent_id` 다.
지원자 유형은 표가 아니라 코드 그룹 `APPLICANT_TYPE` 의 코드(처음 값: 공채 · 인턴 · 장학생 · 신입박사 · 기업경력 · 기업경력+박사 · 기업경력+석사)다. 표에 `CHECK` 를 두지 않고 서버가 코드 그룹에서 확인한다.
리포트 항목은 이름 유니크(지우지 않은 줄에서 에이전트 + 이름) 때문에 지움 표시 → 임시 이름(그 줄의 ID) → 최종 이름 순서로 저장하고, 저장 처음에 `report_setting` 의 그 줄을 잠근다.

```mermaid
erDiagram
    agent ||--|| question_generation_setting : "agent_id"
    agent ||--o{ question_type : "agent_id"
    agent ||--|| follow_up_setting : "agent_id"
    agent ||--|| report_setting : "agent_id"
    agent ||--o{ report_item : "agent_id"
    agent {
        string agent_id PK
        string track
        string applicant_type
        string interview_kind_code
        string interview_kind_name
        number sort_order
        string is_ai_enabled
        string is_enabled
        string has_been_enabled
        string is_deleted
        string created_by
        datetime created_at
        string updated_by
        datetime updated_at
    }
    question_generation_setting {
        string agent_id PK
        number max_question_count
        number expected_follow_up_count
        string question_setting_updated_by
        datetime question_setting_updated_at
        string banned_question
        string banned_question_updated_by
        datetime banned_question_updated_at
        string is_deleted
        string created_by
        datetime created_at
        string updated_by
        datetime updated_at
    }
    question_type {
        string question_type_id PK
        string agent_id FK
        number priority_order
        string question_type_name
        string description
        text generation_criteria
        string target_kind
        string target_rule
        string unsure_action
        string tested_target_rule
        string question_examples
        string fallback_question
        string banned_question
        string is_enabled
        string is_deleted
        string created_by
        datetime created_at
        string updated_by
        datetime updated_at
    }
    follow_up_setting {
        string agent_id PK
        text generation_guide
        number recommendation_count
        string use_persona_tone
        string banned_question
        string is_deleted
        string created_by
        datetime created_at
        string updated_by
        datetime updated_at
    }
    report_setting {
        string agent_id PK
        string include_good
        string include_weak
        string include_unknown
        string include_quote
        text writing_guide
        string is_deleted
        string created_by
        datetime created_at
        string updated_by
        datetime updated_at
    }
    report_item {
        string report_item_id PK
        string agent_id FK
        number sort_order
        string item_name
        string description
        string is_deleted
        string created_by
        datetime created_at
        string updated_by
        datetime updated_at
    }
```

## 7. 관리자 신입

채용 시즌과 지원자 정보는 새 구상(`docs/db-v2/20261204/new-grad-db.md`)의 표 열이다(2026-12-05): 채용 시즌 → 신입 지원자 → 정보마다 한 표.
지원자 표 아홉은 (채용 시즌, 접수번호[, 순서 번호])가 기본 키이고, 다시 올리면 줄을 실제로 지우고 새로 넣는다. 지원자 표끼리는 외래 키 없이 접수번호 글자로 잇는다
(기본사항에 없는 접수번호의 줄도 받아 둔다). 칸이 많은 표는 키 칸과 몇 칸만 그렸다. 모든 칸은 `db/oracle/schema.sql` 과 설계 문서에 있다.

```mermaid
erDiagram
    new_grad_recruitment ||--o{ new_grad_applicant : "recruitment_id"
    new_grad_applicant ||..|| new_grad_applicant_basic : "접수번호"
    new_grad_applicant ||..o{ new_grad_applicant_education : "접수번호"
    new_grad_applicant ||..o{ new_grad_applicant_course : "접수번호"
    new_grad_applicant ||..o{ new_grad_applicant_certificate : "접수번호"
    new_grad_applicant ||..o{ new_grad_applicant_award : "접수번호"
    new_grad_applicant ||..o{ new_grad_applicant_activity : "접수번호"
    new_grad_applicant ||..o{ new_grad_applicant_career : "접수번호"
    new_grad_applicant ||..o| new_grad_applicant_essay : "접수번호"
    new_grad_recruitment {
        string recruitment_id PK
        string recruitment_name
        number recruitment_year
        string recruitment_half
        string status
        datetime closed_at
        datetime regeneration_scheduled_at
        datetime regeneration_requested_at
        string regeneration_requested_by
        string is_deleted
        string created_by
        datetime created_at
        string updated_by
        datetime updated_at
    }
    new_grad_applicant {
        string recruitment_id PK
        string applicant_number PK
        string name
        string applicant_type
        string company_name
        number recruitment_year
        string recruitment_category
        string recruitment_round
        string apply_division
        string job_group
        string job_category
        string is_deleted
        string created_by
        datetime created_at
        string updated_by
        datetime updated_at
    }
    new_grad_applicant_basic {
        string recruitment_id PK
        string applicant_number PK
        string major_field
        string final_education
        string apply_education
        text main_activities
        string etc "나머지 54칸"
        string is_deleted
        string created_by
        datetime created_at
        string updated_by
        datetime updated_at
    }
    new_grad_applicant_education {
        string recruitment_id PK
        string applicant_number PK
        number sequence_number PK
        string education_level
        string school_name
        string major_name
        string etc "나머지 16칸"
        string is_deleted
        string created_by
        datetime created_at
        string updated_by
        datetime updated_at
    }
    new_grad_applicant_course {
        string recruitment_id PK
        string applicant_number PK
        number sequence_number PK
        string course_name
        number credit
        string grade
        string etc "나머지 8칸"
        string is_deleted
        string created_by
        datetime created_at
        string updated_by
        datetime updated_at
    }
    new_grad_applicant_certificate {
        string recruitment_id PK
        string applicant_number PK
        number sequence_number PK
        string category
        string certificate_name
        string certificate_grade
        number score
        number maximum_score
        datetime acquired_at
        string certificate_number
        string test_location
        string is_deleted
        string created_by
        datetime created_at
        string updated_by
        datetime updated_at
    }
    new_grad_applicant_award {
        string recruitment_id PK
        string applicant_number PK
        number sequence_number PK
        string award_type
        string award_year_month
        string award_name
        string award_organization
        text award_detail
        string season_id
        string is_deleted
        string created_by
        datetime created_at
        string updated_by
        datetime updated_at
    }
    new_grad_applicant_activity {
        string recruitment_id PK
        string applicant_number PK
        number sequence_number PK
        string category_code
        string category
        string activity_type
        string start_year_month
        string end_year_month
        string activity_name
        text activity_detail
        string is_deleted
        string created_by
        datetime created_at
        string updated_by
        datetime updated_at
    }
    new_grad_applicant_career {
        string recruitment_id PK
        string applicant_number PK
        number sequence_number PK
        string company_name
        string department
        string position
        string job_duty
        text career_detail
        string etc "나머지 5칸"
        string is_deleted
        string created_by
        datetime created_at
        string updated_by
        datetime updated_at
    }
    new_grad_applicant_essay {
        string recruitment_id PK
        string applicant_number PK
        string rw
        string essay_topic_1
        text essay_1
        string etc "주제 · 에세이 2 ~ 4"
        string is_deleted
        string created_by
        datetime created_at
        string updated_by
        datetime updated_at
    }
```

면접 일정도 새 구상(`docs/db-v2/20261204/new-grad-schedule-db.md`)의 표 셋이다(2026-12-05): 평가위원조 → 지원자 일정 · 면접위원 일정.
일정은 채용 시즌 · 면접 종류(`PERSONALITY` 인성 · `JOB` 직무)마다 따로다. 같은 조 코드라도 인성 A1 과 직무 A1 은 다른 조다. 조의 면접일은 조 표에 하나만 둔다.
다시 올리거나 화면에서 조를 고치면 달라진 줄만 실제로 지우고 새로 넣는다. 조의 내용이 바뀌면 조의 수정일이 바뀐다(화면이 읽은 뒤에 다른 사람이 고쳤는지 이 값으로 안다).
지원자 · 면접위원 표와는 외래 키 없이 접수번호 · 사번 글자로 잇는다. 한 조 안에서 면접 순서는 겹치지 않는다(유니크).

```mermaid
erDiagram
    new_grad_recruitment ||--o{ new_grad_interviewer_group : "recruitment_id"
    new_grad_interviewer_group ||..o{ new_grad_applicant_schedule : "면접 종류 + 조 코드"
    new_grad_interviewer_group ||..o{ new_grad_interviewer_schedule : "면접 종류 + 조 코드"
    new_grad_interviewer_group {
        string recruitment_id PK
        string interview_kind_code PK
        string group_code PK
        datetime interview_at
        string is_deleted
        string created_by
        datetime created_at
        string updated_by
        datetime updated_at
    }
    new_grad_applicant_schedule {
        string recruitment_id PK
        string interview_kind_code PK
        string applicant_number PK
        string group_code
        number interview_order
        string time_slot
        string file_applicant_name
        string is_deleted
        string created_by
        datetime created_at
        string updated_by
        datetime updated_at
    }
    new_grad_interviewer_schedule {
        string recruitment_id PK
        string interview_kind_code PK
        string group_code PK
        string employee_number PK
        string knox_id
        string is_deleted
        string created_by
        datetime created_at
        string updated_by
        datetime updated_at
    }
```

### 신입 질문 만들기

사전 리포트는 지원자마다, 질문 묶음은 지원자 × 에이전트(면접 종류) × 만든 쪽마다 있고 다시 만들면 줄이 는다. 화면에는 "지금 쓰는 줄"(`is_current` = Y)이 보인다.

```mermaid
erDiagram
    new_grad_recruitment ||--o{ new_grad_pre_interview_report : "recruitment_id"
    new_grad_recruitment ||--o{ new_grad_question_set : "recruitment_id"
    agent ||--o{ new_grad_question_set : "agent_id"
    new_grad_pre_interview_report ||--o{ new_grad_question_set : "pre_interview_report_id"
    new_grad_question_set ||--o{ new_grad_question : "question_set_id"
    new_grad_question ||--o{ new_grad_question : "parent_question_id"
    new_grad_question_set ||--o{ new_grad_question_type_judgment : "question_set_id"
    new_grad_pre_interview_report {
        string pre_interview_report_id PK
        string recruitment_id FK
        string applicant_number
        string generation_status
        number attempt_count
        datetime last_attempted_at
        datetime next_attempt_at
        text content
        string failure_reason
        string ai_model_name
        string creation_cause
        string is_current
        string needs_regeneration
        string needs_regeneration_cause
        datetime generated_at
    }
    new_grad_question_set {
        string question_set_id PK
        string recruitment_id FK
        string agent_id FK
        string applicant_number
        string creator_kind
        string interviewer_employee_number
        string persona_id FK
        string pre_interview_report_id FK
        string regeneration_scope
        string base_question_set_id FK
        number target_question_count
        string generation_result
        number attempt_count
        datetime last_attempted_at
        datetime next_attempt_at
        string failure_reason
        string creation_cause
        string is_current
        string needs_regeneration
        datetime generated_at
    }
    new_grad_question {
        string question_id PK
        string question_set_id FK
        string parent_question_id FK
        string question_type_id FK
        string question_type_name
        number question_type_priority
        number sequence_number
        string question_text
        string referenced_information
        string is_fallback
    }
    new_grad_question_type_judgment {
        string question_set_id PK
        number priority_order PK
        string question_type_id FK
        string judgment_result
    }
```

질문 만들기는 새 구상의 표 넷이다(2026-12-05. 아래 "신입 질문 만들기" 그림). 다시 만들기 예약은 채용 시즌 줄의 예약 칸 셋에 둔다(앞의 표 `IV_NG_REGEN_PLAN` 은 없앴다).
`IV_NG_QSET`(앞 판의 질문 만들기 기록)은 이제 쓰지 않는다: 서버가 뜰 때 남아 있는 줄의 질문을 기본 채용 시즌의 새 표로 옮기고 지운다.
`IV_NG_FILE`(올린 파일, 줄은 JSON) 과 `IV_NG_GROUP`(조의 날짜)은 이제 쓰지 않는다: 서버가 뜰 때 남아 있는 줄을 새 표로 옮기고 지운다(지원자 정보는 지원자 표로, 일정 파일 두 줄과 조의 날짜는 기본 채용 시즌의 인성 면접 일정으로). 옮길 것이 없어진 뒤에 표를 없앤다.

```mermaid
erDiagram
    IV_INTERVIEW ||--o| IV_NG_QSET : "INTERVIEW_ID"
    IV_NG_FILE {
        number ID PK
        string BLINDED_FIELDS
        datetime EDITED_AT
        string EDITED_BY
        number EDIT_COUNT
        string FILE_NAME
        number KEPT_COUNT
        string FILE_KIND
        number ROW_COUNT
        text ROWS_JSON
        datetime UPLOADED_AT
        string UPLOADED_BY
    }
    IV_NG_GROUP {
        number ID PK
        string GROUP_CODE
        date INTERVIEW_DATE
    }
    IV_NG_QSET {
        number ID PK
        number INTERVIEW_ID FK
        number MAX_FOLLOW_UPS
        datetime REQUESTED_AT
        string REQUESTED_BY
        number ROUND_NO
        number TARGET_COUNT
    }
    IV_INTERVIEW {
        number ID PK
        number CANDIDATE_ID FK
        string PERSONA_ID FK
        number RECRUITMENT_ID FK
    }
```

## 8. 관리자 경력

지원자 정보 일곱 가지와 첨부파일, 불러오기 기록 · 결과, 면접 일정 · 면접위원, 사전 리포트 · 질문 만들기의 표 다섯, 면접 중 · 뒤의 표 아홉은 새 구상의 표 스물여섯이다(2026-12-05. 면접 방 · 받아 적은 말 · 추천 · AI 리포트 · 메일은 공통 표에서 옮겨 적는다. 아래 "경력 지원자와 불러오기" 그림. `docs/db-v2/20261204/experienced-db.md`).
`IV_EX_TABLE`(앞 판이 줄을 JSON 으로 저장하던 표)은 이제 쓰지 않는다. 남아 있는 줄은 서버가 뜰 때 새 표로 옮기고 지운다(`ExperiencedImportInitializer`). `IV_EX_ATTACH`(앞 판의 추출 결과)는 쓰지 않는다(`experienced_applicant_attachment` 로 바뀌었다). `IV_EX_SYNC`(가져온 기록)는 쓰지 않는다(`experienced_applicant_import` 로 바뀌었다).

**경력 지원자와 불러오기(새 구상)**

```mermaid
erDiagram
    experienced_applicant_import ||--o{ experienced_applicant : "import_id"
    experienced_applicant_import ||--o{ experienced_applicant_import_result : "import_id"
    experienced_applicant ||..o{ experienced_applicant_education : "applicant_number"
    experienced_applicant ||..o{ experienced_applicant_work_career : "applicant_number"
    experienced_applicant ||..o{ experienced_applicant_research_career : "applicant_number"
    experienced_applicant ||..o{ experienced_applicant_language_certificate : "applicant_number"
    experienced_applicant ||..o{ experienced_applicant_activity : "applicant_number"
    experienced_applicant ||..o{ experienced_applicant_motivation : "applicant_number"
    experienced_applicant ||..o{ experienced_applicant_attachment : "applicant_number"
    experienced_applicant ||..o{ experienced_interview_schedule : "applicant_number"
    experienced_interview_schedule ||--o{ experienced_interview_schedule_interviewer : "schedule_number"
    experienced_applicant ||..o{ experienced_pre_interview_report : "applicant_number"
    experienced_pre_interview_report ||--o{ experienced_pre_interview_report_attachment : "pre_interview_report_id"
    experienced_applicant_attachment ||..o{ experienced_pre_interview_report_attachment : "attachment_id"
    experienced_applicant ||..o{ experienced_question_set : "applicant_number"
    experienced_pre_interview_report ||..o{ experienced_question_set : "pre_interview_report_id"
    experienced_question_set ||--o{ experienced_question : "question_set_id"
    experienced_question_set ||--o{ experienced_question_type_judgment : "question_set_id"
    experienced_interview_schedule ||..o| experienced_interview_session : "schedule_number"
    experienced_interview_session ||..o{ experienced_interview_utterance : "interview_session_id"
    experienced_interview_session ||..o{ experienced_follow_up_recommendation : "interview_session_id"
    experienced_follow_up_recommendation ||..o{ experienced_follow_up_adoption : "recommendation_id"
    experienced_question |o..o{ experienced_question_asked_mark : "question_id"
    experienced_interview_schedule ||..o{ experienced_interviewer_memo : "schedule_number"
    experienced_interview_schedule ||..o{ experienced_interview_evaluation : "schedule_number"
    experienced_interview_schedule ||..o| experienced_interview_report : "schedule_number"
    experienced_interview_report ||..o{ experienced_mail_delivery : "schedule_number"
    experienced_applicant {
        string applicant_number PK
        string name
        string apply_department_code
        string apply_department_name
        string recruiter_code
        string applicant_type
        string import_id FK
    }
    experienced_applicant_education {
        string applicant_number PK
        number sequence_number PK
        string education_level
        string graduation_status
        string is_integrated_phd
    }
    experienced_applicant_work_career {
        string applicant_number PK
        number sequence_number PK
        string company_name
        string is_employed
        text responsibilities
    }
    experienced_applicant_research_career {
        string applicant_number PK
        number sequence_number PK
        string research_title
        text research_detail
    }
    experienced_applicant_language_certificate {
        string applicant_number PK
        number sequence_number PK
        string certificate_name
        string grade_score
    }
    experienced_applicant_activity {
        string applicant_number PK
        number sequence_number PK
        string activity_name
        text activity_detail
    }
    experienced_applicant_motivation {
        string applicant_number PK
        number sequence_number PK
        string item_name
        text content
    }
    experienced_applicant_attachment {
        string attachment_id PK
        string applicant_number
        number sequence_number
        string source_file_key
        string file_kind
        string storage_path
        string extraction_status
        number extraction_round
        text extracted_text
    }
    experienced_interview_schedule {
        string schedule_number PK
        string applicant_number
        string interview_kind_code
        datetime start_at
        datetime end_at
        string place_name
        string agent_id
        string match_status
    }
    experienced_interview_schedule_interviewer {
        string schedule_number PK
        string employee_number PK
        string knox_id
    }
    experienced_pre_interview_report {
        string pre_interview_report_id PK
        string applicant_number
        string generation_status
        number attempt_count
        datetime last_attempted_at
        datetime next_attempt_at
        text content
        string failure_reason
        string ai_model_name
        string creation_cause
        string is_current
        datetime generated_at
    }
    experienced_pre_interview_report_attachment {
        string pre_interview_report_id PK
        string attachment_id PK
        string file_name
        string usage_status
        number used_extraction_round
    }
    experienced_question_set {
        string question_set_id PK
        string applicant_number
        string agent_id
        string creator_kind
        string interviewer_employee_number
        string persona_id
        string pre_interview_report_id
        string regeneration_scope
        string base_question_set_id
        number target_question_count
        string generation_result
        number attempt_count
        datetime last_attempted_at
        datetime next_attempt_at
        string failure_reason
        string ai_model_name
        string creation_cause
        string is_current
        datetime generated_at
    }
    experienced_question {
        string question_id PK
        string question_set_id
        string parent_question_id
        string question_type_id
        string question_type_name
        number question_type_priority
        string copied_from_question_id
        number sequence_number
        string question_text
        string referenced_information
        string is_fallback
    }
    experienced_question_type_judgment {
        string question_set_id PK
        number priority_order PK
        string question_type_id
    }
    experienced_interview_session {
        string interview_session_id PK
        string schedule_number
        string session_status
        datetime started_at
        datetime ended_at
    }
    experienced_interview_utterance {
        string utterance_id PK
        string interview_session_id
        number sequence_number
        string speaker
        string question_id
    }
    experienced_follow_up_recommendation {
        string recommendation_id PK
        string interview_session_id
        string origin_kind
        string agent_recommendation_key
    }
    experienced_follow_up_adoption {
        string recommendation_id PK
        string employee_number PK
        string adoption_method
    }
    experienced_question_asked_mark {
        string asked_mark_id PK
        string employee_number
        string question_id
        string recommendation_id
    }
    experienced_interviewer_memo {
        string schedule_number PK
        string employee_number PK
        clob memo_text
    }
    experienced_interview_evaluation {
        string schedule_number PK
        string employee_number PK
        string report_item_id PK
        string evaluation_text
    }
    experienced_interview_report {
        string schedule_number PK
        string report_status
        clob content
        datetime generated_at
    }
    experienced_mail_delivery {
        string schedule_number PK
        string employee_number PK
        string delivery_status
        datetime sent_at
    }
    experienced_applicant_import {
        string import_id PK
        string import_status
        number received_applicant_count
        number new_applicant_count
        number existing_applicant_count
        number untyped_applicant_count
        datetime finished_at
    }
    experienced_applicant_import_result {
        string import_id PK
        string applicant_number PK
        string result_code
        string applicant_type
    }
```

**앞 판의 줄(JSON. 옮긴 뒤에는 비어 있다), 면접 연결, 질문 만들기 기록(앞 판의 표. `IV_EX_QSET` 은 기본 질문을 면접의 질문으로 옮겨 적을 때의 질문 수 · 꼬리 질문 수만 담는다)**

```mermaid
erDiagram
    IV_INTERVIEW ||--o| IV_EX_INTERVIEW : "INTERVIEW_ID"
    IV_INTERVIEW ||--o| IV_EX_QSET : "INTERVIEW_ID"
    IV_EX_TABLE {
        number ID PK
        string BLINDED_FIELDS
        string TABLE_KIND
        number ROW_COUNT
        text ROWS_JSON
    }
    IV_EX_INTERVIEW {
        number ID PK
        string APPLICANT_ID
        number INTERVIEW_ID FK
        string ROOM_NAME
        string SOURCE_INTERVIEW_ID
    }
    IV_EX_QSET {
        number ID PK
        number INTERVIEW_ID FK
        number MAX_FOLLOW_UPS
        datetime REQUESTED_AT
        string REQUESTED_BY
        number ROUND_NO
        number TARGET_COUNT
    }
    IV_INTERVIEW {
        number ID PK
        number CANDIDATE_ID FK
        string PERSONA_ID FK
        number RECRUITMENT_ID FK
    }
```

## 9. 엑셀 올리기(예전 방식)

새 목업의 화면에서는 쓰지 않는다. 신입은 채용 시즌의 지원자 표(7절)로 올린다.

```mermaid
erDiagram
    IV_RECRUITMENT ||--o{ IV_UPLOAD_BATCH : "RECRUITMENT_ID"
    IV_USER_ACCOUNT |o--o{ IV_UPLOAD_BATCH : "UPLOADED_BY_ID"
    IV_UPLOAD_BATCH ||--o{ IV_UPLOAD_ERROR : "BATCH_ID"
    IV_UPLOAD_BATCH {
        number ID PK
        number FAILED_ROWS
        string FILE_NAME
        number RECRUITMENT_ID FK
        number SUCCESS_ROWS
        number TOTAL_ROWS
        datetime UPLOADED_AT
        number UPLOADED_BY_ID FK
        string UPLOADED_BY_NAME
    }
    IV_UPLOAD_ERROR {
        number ID PK
        number BATCH_ID FK
        string CELL_VALUE
        string ERROR_CODE
        string COLUMN_NAME
        string ERROR_MESSAGE
        number ROW_NO
    }
    IV_RECRUITMENT {
        number ID PK
    }
    IV_USER_ACCOUNT {
        number ID PK
    }
```

## 10. 번호가 아닌 값으로 이어진 것

번호(ID) 칸이 아니라 글자 값으로 이어져 있어 위 그림에 선이 없다.

| 어디 | 무엇으로 이어지나 |
| --- | --- |
| `IV_CANDIDATE.APPLICANT_NO` | 신입은 기본 채용 시즌의 신입 지원자(`new_grad_applicant.applicant_number`)의 접수번호, 경력은 경력 기본사항(`experienced_applicant.applicant_number`)의 지원자 ID |
| `new_grad_applicant_schedule.applicant_number`, `new_grad_interviewer_schedule.employee_number` | 일정의 지원자는 같은 시즌의 신입 지원자(접수번호), 면접위원은 사용자(`IV_USER_ACCOUNT.EMPLOYEE_NO`)와 글자로 이어진다. 지원자 표에 없는 접수번호도 받아 둔다 |
| `new_grad_applicant_*.applicant_number` | 신입 지원자 표 아홉이 (채용 시즌, 접수번호)로 이어진다. 채용 시즌으로만 외래 키를 걸고 지원자 표끼리는 걸지 않는다 |
| `new_grad_applicant_schedule.group_code`, `new_grad_interviewer_schedule.group_code` | 같은 시즌 · 같은 면접 종류의 평가위원조(`new_grad_interviewer_group`) |
| `IV_EX_INTERVIEW.SOURCE_INTERVIEW_ID`, `APPLICANT_ID` | 채용 시스템이 준 면접 번호와 지원자 ID(가져온 줄의 값) |
| `IV_EX_ATTACH.APPLICANT_ID` | 가져온 줄의 지원자 ID |
| `IV_CANDIDATE.JOB_CODE`, `IV_QUESTION_BANK.JOB_CODE` | `IV_JOB_POSTING.JOB_CODE`(같은 채용 안에서) |
| `IV_MAIL_DELIVERY.EMPLOYEE_NO` | `IV_USER_ACCOUNT.EMPLOYEE_NO` |
| `IV_EVAL_CRITERION` | 번호로 이어지지 않는다. 면접의 구분(`TRACK`)과 면접 유형(`INTERVIEW_TYPE`)이 같은 항목을 쓴다 |
| `agent.applicant_type`, `agent.interview_kind_code` | 지원자의 유형(`APPLICANT_TYPE`)과 면접의 유형(`INTERVIEW_TYPE`)의 이름. 그 면접에 맞는 에이전트를 이 값으로 찾는다 |
| `…_BY` 칸(`UPLOADED_BY`, `REQUESTED_BY`, `UPDATED_BY` 등) | 사람의 이름을 글자로 적어 둔 것이다(번호가 아니다) |

## 11. 표 목록

| 표 | 칸 수 | 번호로 가리키는 표 |
| --- | --- | --- |
| `IV_AI_EVALUATION` | 6 | `IV_INTERVIEW` |
| `IV_AI_JOB` | 11 | `IV_INTERVIEW` |
| `IV_BRIEFING` | 8 | `IV_INTERVIEW`, `persona` |
| `IV_CANDIDATE` | 13 | `IV_RECRUITMENT` |
| `IV_EVAL_CRITERION` | 8 | - |
| `IV_EVALUATION` | 9 | `IV_INTERVIEW`, `IV_USER_ACCOUNT` |
| `IV_EX_INTERVIEW` | 5 | `IV_INTERVIEW` |
| `IV_EX_QSET` | 7 | `IV_INTERVIEW` |
| `experienced_applicant` | 14 | `experienced_applicant_import` |
| `experienced_applicant_education` | 19 | - |
| `experienced_applicant_work_career` | 16 | - |
| `experienced_applicant_research_career` | 12 | - |
| `experienced_applicant_language_certificate` | 11 | - |
| `experienced_applicant_activity` | 12 | - |
| `experienced_applicant_motivation` | 9 | - |
| `experienced_applicant_attachment` | 22 | - |
| `experienced_interview_schedule` | 13 | - |
| `experienced_interview_schedule_interviewer` | 8 | - |
| `experienced_pre_interview_report` | 17 | - |
| `experienced_pre_interview_report_attachment` | 10 | - |
| `experienced_question_set` | 24 | - |
| `experienced_question` | 16 | - |
| `experienced_question_type_judgment` | 14 | - |
| `experienced_interview_session` | 14 | - |
| `experienced_interview_utterance` | 15 | - |
| `experienced_follow_up_recommendation` | 14 | - |
| `experienced_follow_up_adoption` | 8 | - |
| `experienced_question_asked_mark` | 10 | - |
| `experienced_interviewer_memo` | 8 | - |
| `experienced_interview_evaluation` | 11 | - |
| `experienced_interview_report` | 15 | - |
| `experienced_mail_delivery` | 13 | - |
| `experienced_applicant_import` | 16 | - |
| `experienced_applicant_import_result` | 10 | `experienced_applicant_import` |
| `IV_EX_TABLE` | 5 | - |
| `IV_FOLLOW_UP` | 10 | `IV_QUESTION`, `IV_ROOM` |
| `IV_INTERVIEW` | 12 | `IV_CANDIDATE`, `persona`, `IV_RECRUITMENT` |
| `IV_INTERVIEW_ASSIGNEE` | 4 | `IV_INTERVIEW`, `IV_USER_ACCOUNT` |
| `IV_JOB_POSTING` | 6 | `IV_RECRUITMENT` |
| `IV_MAIL_DELIVERY` | 14 | `IV_INTERVIEW` |
| `IV_MY_MEMO` | 5 | `IV_INTERVIEW`, `IV_USER_ACCOUNT` |
| `IV_MY_QSET` | 9 | `IV_INTERVIEW`, `persona`, `IV_USER_ACCOUNT` |
| `IV_NG_FILE` | 12 | - |
| `IV_NG_GROUP` | 3 | - |
| `IV_NG_QSET` | 7 | `IV_INTERVIEW` |
| `persona` | 12 | - |
| `agent` | 14 | - |
| `question_generation_setting` | 13 | `agent` |
| `question_type` | 19 | `agent` |
| `follow_up_setting` | 10 | `agent` |
| `report_setting` | 11 | `agent` |
| `report_item` | 10 | `agent` |
| `new_grad_recruitment` | 14 | - |
| `new_grad_applicant` | 16 | `new_grad_recruitment` |
| `new_grad_applicant_basic` | 65 | `new_grad_recruitment` |
| `new_grad_applicant_education` | 27 | `new_grad_recruitment` |
| `new_grad_applicant_course` | 19 | `new_grad_recruitment` |
| `new_grad_applicant_certificate` | 16 | `new_grad_recruitment` |
| `new_grad_applicant_award` | 14 | `new_grad_recruitment` |
| `new_grad_applicant_activity` | 15 | `new_grad_recruitment` |
| `new_grad_applicant_career` | 18 | `new_grad_recruitment` |
| `new_grad_applicant_essay` | 16 | `new_grad_recruitment` |
| `new_grad_interviewer_group` | 9 | `new_grad_recruitment` |
| `new_grad_applicant_schedule` | 12 | `new_grad_recruitment`, `new_grad_interviewer_group` |
| `new_grad_interviewer_schedule` | 10 | `new_grad_recruitment`, `new_grad_interviewer_group` |
| `new_grad_pre_interview_report` | 20 | `new_grad_recruitment`, `new_grad_applicant` |
| `new_grad_question_set` | 27 | `new_grad_recruitment`, `agent`, `new_grad_applicant`, `persona`, `new_grad_pre_interview_report`, `new_grad_question_set` |
| `new_grad_question` | 16 | `new_grad_question_set`, `new_grad_question`, `question_type` |
| `new_grad_question_type_judgment` | 14 | `new_grad_question_set`, `question_type` |
| `IV_QUESTION` | 13 | `IV_INTERVIEW`, `IV_QUESTION` |
| `IV_QUESTION_BANK` | 8 | `agent` |
| `IV_QUESTION_FEEDBACK` | 6 | `IV_INTERVIEW`, `IV_USER_ACCOUNT` |
| `IV_RECRUITMENT` | 6 | - |
| `IV_REPORT` | 8 | `IV_INTERVIEW` |
| `IV_ROOM` | 8 | `IV_INTERVIEW`, `IV_USER_ACCOUNT` |
| `IV_ROOM_EVENT` | 6 | `IV_ROOM` |
| `IV_UPLOAD_BATCH` | 9 | `IV_RECRUITMENT`, `IV_USER_ACCOUNT` |
| `IV_UPLOAD_ERROR` | 7 | `IV_UPLOAD_BATCH` |
| `IV_USER_ACCOUNT` | 12 | - |
| `IV_UTTERANCE` | 12 | `IV_QUESTION`, `IV_ROOM` |
