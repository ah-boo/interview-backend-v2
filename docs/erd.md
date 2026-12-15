# DB 구조 그림 (ERD)

> 다루는 것: 표와 그 사이의 관계. `db/oracle/schema.sql` 에서 뽑아 만든 그림이다(2026-11-30. 2026-12-06 에 옛 `IV_` 표를 걷어낸 것을, 2026-12-15 에 12/14 ~ 15 의 바뀜(면접 종류별 리포트 · 확인할 점, 페르소나 묶음, 면접위원 묶음 · 만든 쪽 칸 없앰, 경력 기본사항 `import_id` 없앰)을 반영했다). 표와 칸의 설명은 [database.md](database.md).
>
> **`schema.sql` 에는 외래 키가 없다.** 프로젝트 규칙(엔티티 사이의 연관 금지)대로 번호만 저장한다. 아래의 선은 번호 칸의 이름으로 본 논리적 관계다. 설계의 외래 키 64개는 `db/oracle/design-constraints.sql` 이 건다(그 밖의 관계는 코드가 지킨다).
>
> 선 읽는 법: `||--o{` 는 "하나에 여러 개", `||--o|` 는 "하나에 많아야 하나", 왼쪽이 `|o` 면 그 번호가 비어 있을 수 있다. 칸의 `PK` 는 기본 키, `FK` 는 다른 표의 번호를 담는 칸이다.
>
> 스키마를 바꾸면 `./gradlew generateOracleSchema` 로 `schema.sql` 을 다시 만든 뒤 이 그림도 고친다.
>
> `persona` 는 새 DB 설계(`docs/db-v2/`)로 옮긴 표라 이름이 소문자이고 IV_ 가 없다(2026-12-04). 2026-12-05에 새 구상(`docs/db-v2/20261204/persona-db.md`)으로 다시 옮겨 ID 가 글자(`persona_id`)이고 삭제 유무 칸이 있다. 페르소나를 가리키는 `PERSONA_ID` 칸도 모두 글자다. 같은 날 더한 코드 표 `common_code_group` · `common_code` 는 이 그림에 아직 없다(`docs/db-v2/db-entity-erd.md` 에 있다). 권한 표 `permission` · `permission_assignment` 와 신입 물었음 표 `new_grad_question_asked_mark` 도 그림에는 없고 6절 표 목록에만 있다.

## 1. 한눈에

2026-12-06 에 옛 공통 표(`IV_RECRUITMENT`, `IV_CANDIDATE`, `IV_INTERVIEW`, `IV_BRIEFING`, `IV_QUESTION`, `IV_ROOM`, `IV_UTTERANCE`, `IV_FOLLOW_UP`, `IV_EVALUATION`, `IV_REPORT`, `IV_AI_JOB`, `IV_MAIL_DELIVERY`, 엑셀 올리기 · 신입 · 경력 앞 판의 표 등)를 걷어냈다. 남은 `IV_` 표는 없다(사용자 표 `IV_USER_ACCOUNT` 도 같은 날 없앴고, 질문 은행은 새 구상의 `question_bank` 로 바꿨다). 그 밖은 새 구상의 표다.

- 에이전트 관리(2절): `agent` 와 설정 다섯 표. 신입 · 경력의 질문 묶음이 에이전트(면접 종류)를 가리킨다.
- 관리자 신입(3절): 채용 시즌 → 지원자 · 면접 일정 · 사전 리포트 · 질문. 신입은 면접 방이 없다.
- 관리자 경력(4절): 지원자 · 첨부파일 · 불러오기 → 면접 일정(면접 키 `EIV…`) → 사전 리포트 · 질문 → 면접 방(`experienced_interview_session`) · 받아 적은 말 · 꼬리 질문 추천 · 채택 · 물었음 · 메모 · 평가 · AI 리포트 · 메일.
- 사용자 · 권한: `permission`, `permission_assignment`. 사람은 사내 `USERS`(읽기만)의 사번 글자로 이어진다(5절). 사용자 표 `IV_USER_ACCOUNT` 는 2026-12-06 에 없앴다.

## 2. 에이전트 관리

에이전트(구분 × 지원자 유형 × 면접 종류) → 질문 생성 설정 · 질문 유형 · 꼬리 질문 추천 설정 · 리포트 작성 설정 · 리포트 항목.
새 구상(`docs/db-v2/20261204/agent-db.md`)을 따르는 표 여섯이다(2026-12-05): 이름이 소문자이고 IV_ 가 없다. ID 는 글자(`AGT` · `QTP` · `RPI` + 만든 날짜 8자리 + 공용 시퀀스 번호 8자리),
지우면 줄을 지우지 않고 `is_deleted` 를 `Y` 로 바꾸며, 등록 · 수정 네 칸은 비우지 않는다(서버가 넣은 줄은 `SYSTEM`). 설정 세 표는 에이전트마다 줄이 하나씩 반드시 있어 기본 키가 `agent_id` 다.
지원자 유형은 표가 아니라 enum `ApplicantType`(2026-12-15)의 이름( 공채 · 인턴 · 장학생 · 신입박사 · 기업경력 · 기업경력+박사 · 기업경력+석사)다. 표에 `CHECK` 를 두지 않고 서버가 고정 목록으로 확인한다.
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
        string banned_question
        string is_deleted
        string created_by
        datetime created_at
        string updated_by
        datetime updated_at
    }
    question_type {
        string question_type_id PK
        string agent_id FK
        number sort_order
        number priority_rank
        string group_name
        string question_type_name
        string description
        string purpose
        text generation_criteria
        string target_kind
        string target_rule
        string unsure_action
        string tested_target_rule
        string question_examples
        string fallback_question
        string banned_question
        string is_fill_only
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

## 3. 관리자 신입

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

사전 리포트(공통)는 지원자마다, 면접 종류별 리포트(요약 + 확인할 점)와 질문 묶음은 지원자 × 에이전트(면접 종류)마다 있고 다시 만들면 줄이 는다. 화면에는 "지금 쓰는 줄"(`is_current` = Y)이 보인다(2026-12-14 ~ 15 갱신).

- 만드는 순서: 공통 사전 리포트 → 면접 종류별 리포트(`new_grad_interview_kind_report`)와 질문 유형마다 확인할 점(`new_grad_check_point`) → 확인할 점에서 질문(기본 묶음) → 사용 중인 페르소나마다 말투만 바꾼 페르소나 묶음.
- 기본 묶음 · 페르소나 묶음은 `default_question_set_id` 로 가른다(NULL = 기본 묶음). 페르소나 묶음의 줄은 `default_question_id` 로 짝인 기본 줄을 가리킨다. 면접위원이 다시 만든 묶음과 만든 쪽 칸(`creator_kind`)은 2026-12-15 에 없앴다.
- 질문 줄의 `generated_question_set_id` 는 그 줄을 AI가 실제로 만든 묶음이다(고른 질문만 다시 만들면 옮겨 적은 줄은 바탕 줄의 값).

```mermaid
erDiagram
    new_grad_recruitment ||--o{ new_grad_pre_interview_report : "recruitment_id"
    new_grad_recruitment ||--o{ new_grad_question_set : "recruitment_id"
    agent ||--o{ new_grad_question_set : "agent_id"
    new_grad_pre_interview_report ||--o{ new_grad_question_set : "pre_interview_report_id"
    new_grad_pre_interview_report ||--o{ new_grad_interview_kind_report : "pre_interview_report_id"
    agent ||--o{ new_grad_interview_kind_report : "agent_id"
    new_grad_interview_kind_report ||--o{ new_grad_check_point : "kind_report_id"
    new_grad_interview_kind_report |o--o{ new_grad_question_set : "kind_report_id"
    new_grad_question_set |o--o{ new_grad_question_set : "default_question_set_id"
    new_grad_question_set ||--o{ new_grad_question : "question_set_id"
    new_grad_question_set ||--o{ new_grad_question : "generated_question_set_id"
    new_grad_check_point |o--o{ new_grad_question : "check_point_id"
    new_grad_question ||--o{ new_grad_question : "parent_question_id"
    new_grad_question |o--o{ new_grad_question : "default_question_id"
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
        datetime generated_at
        string prompt_version
    }
    new_grad_interview_kind_report {
        string kind_report_id PK
        string recruitment_id FK
        string applicant_number
        string agent_id FK
        string pre_interview_report_id FK
        string generation_status
        number attempt_count
        datetime last_attempted_at
        datetime next_attempt_at
        string failure_reason
        string ai_model_name
        string prompt_version
        string creation_cause
        string is_current
        string needs_regeneration
        datetime generated_at
    }
    new_grad_check_point {
        string check_point_id PK
        string kind_report_id FK
        string question_type_id FK
        string question_type_name
        number sequence_number
        text summary
        text sources
        string title
        text content
    }
    new_grad_question_set {
        string question_set_id PK
        string recruitment_id FK
        string agent_id FK
        string applicant_number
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
        string ai_model_name
        string default_question_set_id FK
        string kind_report_id FK
        string prompt_version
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
        string check_point_id FK
        string copied_from_question_id FK
        string default_question_id FK
        string evaluation_guide
        string expected_answer_types
        number first_question_score
        string generated_question_set_id FK
    }
```

질문 만들기는 새 구상의 표 다섯이다(2026-12-05 셋, 2026-12-14 면접 종류별 리포트 · 확인할 점 더함. 위 "신입 질문 만들기" 그림). 다시 만들기 예약은 채용 시즌 줄의 예약 칸 셋에 둔다(앞의 표 `IV_NG_REGEN_PLAN` 은 없앴다).

## 4. 관리자 경력

지원자 정보 일곱 가지와 첨부파일, 불러오기 기록 · 결과, 면접 일정 · 면접위원, 사전 리포트 · 면접 종류별 리포트 · 확인할 점 · 질문 만들기의 표 여섯(면접 종류별 리포트 · 확인할 점은 2026-12-15 더함), 면접 중 · 뒤의 표 아홉은 새 구상의 표 스물일곱이다(2026-12-05. 2026-12-06 부터 면접 방 · 받아 적은 말 · 추천 · AI 리포트 · 메일도 이 표가 원본이다. 아래 "경력 지원자와 불러오기" 그림. `docs/db-v2/20261204/experienced-db.md`).

**경력 지원자와 불러오기(새 구상)**

```mermaid
erDiagram
    experienced_applicant_import ||--o{ experienced_applicant_import_result : "import_id"
    experienced_applicant ||..o{ experienced_applicant_education : "applicant_number"
    experienced_applicant ||..o{ experienced_applicant_work_career : "applicant_number"
    experienced_applicant ||..o{ experienced_applicant_research_career : "applicant_number"
    experienced_applicant ||..o{ experienced_applicant_language_certificate : "applicant_number"
    experienced_applicant ||..o{ experienced_applicant_activity : "applicant_number"
    experienced_applicant ||..o{ experienced_applicant_motivation : "applicant_number"
    experienced_applicant ||..o{ experienced_applicant_attachment : "applicant_number"
    experienced_applicant ||..o{ experienced_interview_schedule : "applicant_number"
    experienced_interview_schedule ||--o{ experienced_interview_schedule_interviewer : "interview_id"
    experienced_applicant ||..o{ experienced_pre_interview_report : "applicant_number"
    experienced_pre_interview_report ||--o{ experienced_pre_interview_report_attachment : "pre_interview_report_id"
    experienced_applicant_attachment ||..o{ experienced_pre_interview_report_attachment : "attachment_id"
    experienced_applicant ||..o{ experienced_question_set : "applicant_number"
    experienced_pre_interview_report ||..o{ experienced_question_set : "pre_interview_report_id"
    experienced_pre_interview_report ||--o{ experienced_interview_kind_report : "pre_interview_report_id"
    experienced_interview_kind_report ||--o{ experienced_check_point : "kind_report_id"
    experienced_interview_kind_report |o--o{ experienced_question_set : "kind_report_id"
    experienced_question_set |o--o{ experienced_question_set : "default_question_set_id"
    experienced_question_set ||--o{ experienced_question : "question_set_id"
    experienced_question_set ||--o{ experienced_question : "generated_question_set_id"
    experienced_check_point |o--o{ experienced_question : "check_point_id"
    experienced_question |o--o{ experienced_question : "default_question_id"
    experienced_interview_schedule ||..o| experienced_interview_session : "interview_id"
    experienced_interview_session ||..o{ experienced_interview_utterance : "interview_session_id"
    experienced_interview_session ||..o{ experienced_follow_up_recommendation : "interview_session_id"
    experienced_follow_up_recommendation ||..o{ experienced_follow_up_adoption : "recommendation_id"
    experienced_question |o..o{ experienced_question_asked_mark : "question_id"
    experienced_interview_schedule ||..o{ experienced_interviewer_memo : "interview_id"
    experienced_interview_schedule ||..o{ experienced_interview_evaluation : "interview_id"
    experienced_interview_schedule ||..o| experienced_interview_report : "interview_id"
    experienced_interview_report ||..o{ experienced_mail_delivery : "interview_id"
    experienced_applicant {
        string applicant_number PK
        string name
        string apply_department_code
        string apply_department_name
        string recruiter_code
        string applicant_type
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
        string interview_id PK
        string schedule_number
        string applicant_number
        string interview_kind_code
        datetime start_at
        datetime end_at
        string place_name
        string agent_id
        string match_status
    }
    experienced_interview_schedule_interviewer {
        string interview_id PK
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
        string prompt_version
    }
    experienced_pre_interview_report_attachment {
        string pre_interview_report_id PK
        string attachment_id PK
        string file_name
        string usage_status
        number used_extraction_round
    }
    experienced_interview_kind_report {
        string kind_report_id PK
        string applicant_number
        string agent_id
        string pre_interview_report_id
        string generation_status
        number attempt_count
        datetime last_attempted_at
        datetime next_attempt_at
        string failure_reason
        string ai_model_name
        string prompt_version
        string creation_cause
        string is_current
        datetime generated_at
    }
    experienced_check_point {
        string check_point_id PK
        string kind_report_id
        string question_type_id
        string question_type_name
        number sequence_number
        text summary
        text sources
        string title
        text content
    }
    experienced_question_set {
        string question_set_id PK
        string applicant_number
        string agent_id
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
        string default_question_set_id
        string kind_report_id
        string prompt_version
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
        string check_point_id
        string default_question_id
        string evaluation_guide
        string expected_answer_types
        number first_question_score
        string generated_question_set_id
    }
    experienced_interview_session {
        string interview_session_id PK
        string interview_id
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
        string ai_model_name
        string prompt_version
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
        string interview_id PK
        string employee_number PK
        clob memo_text
    }
    experienced_interview_evaluation {
        string interview_id PK
        string employee_number PK
        string report_item_id PK
        string evaluation_text
    }
    experienced_interview_report {
        string interview_id PK
        string report_status
        clob content
        datetime generated_at
        string ai_model_name
        string prompt_version
    }
    experienced_mail_delivery {
        string interview_id PK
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

## 5. 번호가 아닌 값으로 이어진 것

번호(ID) 칸이 아니라 글자 값으로 이어져 있어 위 그림에 선이 없다.

| 어디 | 무엇으로 이어지나 |
| --- | --- |
| `new_grad_applicant_schedule.applicant_number`, `new_grad_interviewer_schedule.employee_number` | 일정의 지원자는 같은 시즌의 신입 지원자(접수번호), 면접위원은 사내 `USERS` 의 사번과 글자로 이어진다. 지원자 표에 없는 접수번호도 받아 둔다 |
| `new_grad_applicant_*.applicant_number` | 신입 지원자 표 아홉이 (채용 시즌, 접수번호)로 이어진다. 채용 시즌으로만 외래 키를 걸고 지원자 표끼리는 걸지 않는다 |
| `new_grad_applicant_schedule.group_code`, `new_grad_interviewer_schedule.group_code` | 같은 시즌 · 같은 면접 종류의 평가위원조(`new_grad_interviewer_group`) |
| `experienced_interview_schedule_interviewer.employee_number`, `experienced_follow_up_adoption.employee_number`, `experienced_question_asked_mark.employee_number`, `experienced_interviewer_memo.employee_number`, `experienced_interview_evaluation.employee_number`, `experienced_mail_delivery.employee_number` | 사내 `USERS` 의 사번과 글자로 이어진다 |
| `agent.applicant_type`, `agent.interview_kind_code` | 지원자의 유형(`APPLICANT_TYPE`)과 면접의 유형(`INTERVIEW_TYPE`)의 이름. 그 면접에 맞는 에이전트를 이 값으로 찾는다 |
| `created_by` · `updated_by` 칸(`regeneration_requested_by` 같은 `…_by` 칸 포함) | 사람의 사번을 글자로 적어 둔 것이다(서버가 넣은 줄은 `SYSTEM`). 사내 `USERS` 의 사번과 글자로 이어진다 |

## 6. 표 목록

| 표 | 칸 수 | 번호로 가리키는 표 |
| --- | --- | --- |
| `experienced_applicant` | 13 | - |
| `experienced_applicant_education` | 19 | - |
| `experienced_applicant_work_career` | 16 | - |
| `experienced_applicant_research_career` | 12 | - |
| `experienced_applicant_language_certificate` | 11 | - |
| `experienced_applicant_activity` | 12 | - |
| `experienced_applicant_motivation` | 9 | - |
| `experienced_applicant_attachment` | 23 | - |
| `experienced_interview_schedule` | 14 | - |
| `experienced_interview_schedule_interviewer` | 8 | - |
| `experienced_pre_interview_report` | 18 | - |
| `experienced_pre_interview_report_attachment` | 10 | - |
| `experienced_interview_kind_report` | 19 | - |
| `experienced_check_point` | 14 | - |
| `experienced_question_set` | 25 | - |
| `experienced_question` | 22 | - |
| `experienced_interview_session` | 14 | - |
| `experienced_interview_utterance` | 16 | - |
| `experienced_follow_up_recommendation` | 16 | - |
| `experienced_follow_up_adoption` | 8 | - |
| `experienced_question_asked_mark` | 10 | - |
| `experienced_interviewer_memo` | 8 | - |
| `experienced_interview_evaluation` | 11 | - |
| `experienced_interview_report` | 17 | - |
| `experienced_mail_delivery` | 14 | - |
| `experienced_applicant_import` | 16 | - |
| `experienced_applicant_import_result` | 10 | `experienced_applicant_import` |
| `persona` | 14 | - |
| `agent` | 13 | - |
| `question_generation_setting` | 9 | `agent` |
| `question_type` | 23 | `agent` |
| `follow_up_setting` | 10 | `agent` |
| `report_setting` | 11 | `agent` |
| `report_item` | 10 | `agent` |
| `new_grad_recruitment` | 15 | - |
| `new_grad_applicant` | 15 | `new_grad_recruitment` |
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
| `new_grad_interview_kind_report` | 21 | `new_grad_recruitment`, `agent`, `new_grad_pre_interview_report` |
| `new_grad_check_point` | 14 | `new_grad_interview_kind_report`, `question_type` |
| `new_grad_question_set` | 27 | `new_grad_recruitment`, `agent`, `new_grad_applicant`, `persona`, `new_grad_pre_interview_report`, `new_grad_interview_kind_report`, `new_grad_question_set` |
| `new_grad_question` | 22 | `new_grad_question_set`, `new_grad_question`, `question_type`, `new_grad_check_point` |
| `question_bank` | 10 | `agent` |
| `permission` | 10 | - |
| `permission_assignment` | 12 | `permission` |
| `new_grad_question_asked_mark` | 7 | `new_grad_question` |
