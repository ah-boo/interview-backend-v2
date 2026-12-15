# DB 명세서 (Oracle): ERD · 테이블 명세서

> 기준: 2026-12-15 `디비변경-화면변경` 브랜치(이식 P037 까지). **Oracle 19c 에 만들어지는 모양 그대로** 적었다: 타입은 Oracle 타입, 제약 · 인덱스 이름은 Oracle 에 걸리는 이름이다.
>
> 만든 법: 아래 파일에서 뽑아 만들었다(손으로 쓰지 않는다). 스키마가 바뀌면 `./gradlew generateOracleSchema generateDesignConstraints` 뒤에 레포 맨 위에서 `python db/oracle/gen_db_spec.py` 로 다시 뽑는다.
> - 표 · 칸 · 타입 · NOT NULL · 기본 키 · 유니크 · 인덱스: `db/oracle/schema.sql`(엔티티에서 `./gradlew generateOracleSchema` 로 나온 것)
> - CHECK · 외래 키 · 함수 인덱스 · 시퀀스 설정: `db/oracle/design-constraints.sql`(`./gradlew generateDesignConstraints`)
> - 논리명 · 설명: Oracle 칸 주석(`COMMENT ON COLUMN`). 단계별 바꾸기 SQL(`db/oracle/changes/`)의 것이 설계 SQL(`docs/db-v2/20261204/`)의 것보다 앞선다. 주석이 없는 칸은 엔티티의 설명을 옮겼다.
>
> 개발 DB 처럼 표 이름에 접두사(`DEV_` 등)를 붙인 곳은 표 · 제약 · 인덱스 이름 앞에 그 접두사가 붙는다. 표와 칸이 왜 그런 모양인지(결정 · 이력)는 [database.md](database.md), 업무 흐름으로 본 그림은 [erd.md](erd.md).

## 목차

1. [요약](#1-요약)
2. [공통 규칙](#2-공통-규칙)
3. [ERD](#3-erd)
4. [테이블 목록](#4-테이블-목록)
5. [테이블 명세](#5-테이블-명세)

## 1. 요약

| 항목 | 수 |
|---|---|
| 표 | 58 |
| 칸 | 893 |
| 기본 키 | 58 |
| 외래 키 | 78 |
| 유니크 제약 | 8 |
| CHECK 제약 | 230 |
| 인덱스(유니크 인덱스 포함, 기본 키 · 유니크 제약의 인덱스 제외) | 113 |
| 시퀀스 | 4 |

## 2. 공통 규칙

- **타입**: 글자는 `VARCHAR2(n CHAR)`(글자 수 기준), 긴 글은 `CLOB`, 숫자는 `NUMBER(p)` · `NUMBER(p,s)`, 때는 `TIMESTAMP`. 참 · 거짓은 `VARCHAR2(1 CHAR)` 에 `Y` · `N` 을 넣고 CHECK 로 막는다.
- **공통 칸**(거의 모든 표): `created_at` 등록일시, `created_by` 등록아이디(사번, 서버가 넣은 줄은 `SYSTEM`), `updated_at` 수정일시, `updated_by` 수정아이디, `is_deleted` 삭제 유무(Y/N). 줄은 지우지 않고 `is_deleted = Y` 로 표시한다.
- **기본 키 제약 이름**: `schema.sql` 이 이름 없이 만들어 Oracle 이 `SYS_C…` 로 붙인다. 아래 명세의 "기본 키"에는 칸만 적었다.
- **글자 ID**: 접두사 3자 + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 8자리(예 `NGK2026121500000001`). 접두사와 형식은 표마다 CHECK(`REGEXP_LIKE`)로 막는다.
- **외래 키**: 엔티티끼리 연관을 두지 않고 번호만 저장한다. 외래 키는 `design-constraints.sql` 이 건다(이 문서의 FK).

### 시퀀스

| 시퀀스 | 설정 | 쓰는 ID 접두사 |
|---|---|---|
| `common_sequence` | `START WITH 1 INCREMENT BY 1 MINVALUE 1 MAXVALUE 99999999 CYCLE CACHE 20` | AGT(에이전트) · QTP(질문 유형) · QBK(질문 은행) · RPI(리포트 항목) · PSN(페르소나) · PMA(권한 부여) |
| `experienced_sequence` | `START WITH 1 INCREMENT BY 1 MINVALUE 1 MAXVALUE 99999999 CYCLE CACHE 20` | EXI(불러오기) · EXA(첨부) · EPR(사전 리포트) · EKR(면접 종류별 리포트) · EIV(면접 일정) · ERM(면접 방) · EUT(발화) · EFR(꼬리 질문 추천) · EAM(물었음) |
| `new_grad_sequence` | `START WITH 1 INCREMENT BY 1 MINVALUE 1 MAXVALUE 99999999 CYCLE CACHE 20` | NGR(채용 시즌) · NGP(사전 리포트) · NGK(면접 종류별 리포트) |
| `question_sequence` | `START WITH 1 INCREMENT BY 1 MINVALUE 1 MAXVALUE 99999999 CYCLE CACHE 20` | NGQ · NGI · NGC(신입 묶음 · 질문 · 확인할 점), EQS · EQI · ECP(경력 묶음 · 질문 · 확인할 점) |

## 3. ERD

영역마다 그림 하나다. 칸은 키(PK · FK · UK)만 그렸고, 나머지 칸은 "그 밖의 칸 n개"로 줄였다(전체는 5절). 다른 영역의 표는 기본 키만 있는 상자로 그렸다.

선: `||--o{` 는 "하나에 여러 개"(FK 칸 NOT NULL), `|o--o{` 는 FK 칸이 비어 있을 수 있음. 선의 글은 FK 칸이다.

### 3.1 공통 · 시스템

표 4개: `common_code`, `common_code_group`, `permission`, `permission_assignment`

```mermaid
erDiagram
    common_code {
        VARCHAR2 code PK
        VARCHAR2 group_code PK, FK
        _ etc "그 밖의 칸 13개"
    }
    common_code_group {
        VARCHAR2 group_code PK
        _ etc "그 밖의 칸 8개"
    }
    permission {
        VARCHAR2 permission_code PK
        _ etc "그 밖의 칸 9개"
    }
    permission_assignment {
        VARCHAR2 permission_assignment_id PK
        VARCHAR2 department_code UK
        VARCHAR2 employee_number UK
        VARCHAR2 grant_source UK
        VARCHAR2 permission_code FK, UK
        _ etc "그 밖의 칸 7개"
    }
    common_code_group ||--o{ common_code : "group_code"
    permission ||--o{ permission_assignment : "permission_code"
```

### 3.2 에이전트 · 질문 설정 · 페르소나

표 8개: `agent`, `follow_up_setting`, `persona`, `question_bank`, `question_generation_setting`, `question_type`, `report_item`, `report_setting`

```mermaid
erDiagram
    agent {
        VARCHAR2 agent_id PK
        _ etc "그 밖의 칸 12개"
    }
    follow_up_setting {
        VARCHAR2 agent_id PK, FK
        _ etc "그 밖의 칸 9개"
    }
    persona {
        VARCHAR2 persona_id PK
        _ etc "그 밖의 칸 13개"
    }
    question_bank {
        VARCHAR2 question_bank_id PK
        VARCHAR2 agent_id FK
        _ etc "그 밖의 칸 8개"
    }
    question_generation_setting {
        VARCHAR2 agent_id PK, FK
        _ etc "그 밖의 칸 8개"
    }
    question_type {
        VARCHAR2 question_type_id PK
        VARCHAR2 agent_id FK
        _ etc "그 밖의 칸 21개"
    }
    report_item {
        VARCHAR2 report_item_id PK
        VARCHAR2 agent_id FK
        _ etc "그 밖의 칸 8개"
    }
    report_setting {
        VARCHAR2 agent_id PK, FK
        _ etc "그 밖의 칸 10개"
    }
    agent ||--o{ follow_up_setting : "agent_id"
    agent ||--o{ question_bank : "agent_id"
    agent ||--o{ question_generation_setting : "agent_id"
    question_generation_setting ||--o{ question_type : "agent_id"
    report_setting ||--o{ report_item : "agent_id"
    agent ||--o{ report_setting : "agent_id"
```

### 3.3 신입 채용 시즌 · 지원자 · 일정

표 13개: `new_grad_applicant`, `new_grad_applicant_activity`, `new_grad_applicant_award`, `new_grad_applicant_basic`, `new_grad_applicant_career`, `new_grad_applicant_certificate`, `new_grad_applicant_course`, `new_grad_applicant_education`, `new_grad_applicant_essay`, `new_grad_applicant_schedule`, `new_grad_interviewer_group`, `new_grad_interviewer_schedule`, `new_grad_recruitment`

```mermaid
erDiagram
    new_grad_applicant {
        VARCHAR2 applicant_number PK
        VARCHAR2 recruitment_id PK, FK
        _ etc "그 밖의 칸 13개"
    }
    new_grad_applicant_activity {
        VARCHAR2 applicant_number PK
        VARCHAR2 recruitment_id PK, FK
        NUMBER sequence_number PK
        _ etc "그 밖의 칸 12개"
    }
    new_grad_applicant_award {
        VARCHAR2 applicant_number PK
        VARCHAR2 recruitment_id PK, FK
        NUMBER sequence_number PK
        _ etc "그 밖의 칸 11개"
    }
    new_grad_applicant_basic {
        VARCHAR2 applicant_number PK
        VARCHAR2 recruitment_id PK, FK
        _ etc "그 밖의 칸 63개"
    }
    new_grad_applicant_career {
        VARCHAR2 applicant_number PK
        VARCHAR2 recruitment_id PK, FK
        NUMBER sequence_number PK
        _ etc "그 밖의 칸 15개"
    }
    new_grad_applicant_certificate {
        VARCHAR2 applicant_number PK
        VARCHAR2 recruitment_id PK, FK
        NUMBER sequence_number PK
        _ etc "그 밖의 칸 13개"
    }
    new_grad_applicant_course {
        VARCHAR2 applicant_number PK
        VARCHAR2 recruitment_id PK, FK
        NUMBER sequence_number PK
        _ etc "그 밖의 칸 16개"
    }
    new_grad_applicant_education {
        VARCHAR2 applicant_number PK
        VARCHAR2 recruitment_id PK, FK
        NUMBER sequence_number PK
        _ etc "그 밖의 칸 24개"
    }
    new_grad_applicant_essay {
        VARCHAR2 applicant_number PK
        VARCHAR2 recruitment_id PK, FK
        _ etc "그 밖의 칸 14개"
    }
    new_grad_applicant_schedule {
        VARCHAR2 applicant_number PK
        VARCHAR2 interview_kind_code PK, UK
        VARCHAR2 recruitment_id PK, FK, UK
        VARCHAR2 group_code UK
        NUMBER interview_order UK
        _ etc "그 밖의 칸 7개"
    }
    new_grad_interviewer_group {
        VARCHAR2 group_code PK
        VARCHAR2 interview_kind_code PK
        VARCHAR2 recruitment_id PK, FK
        _ etc "그 밖의 칸 6개"
    }
    new_grad_interviewer_schedule {
        VARCHAR2 employee_number PK
        VARCHAR2 group_code PK
        VARCHAR2 interview_kind_code PK
        VARCHAR2 recruitment_id PK, FK
        _ etc "그 밖의 칸 6개"
    }
    new_grad_recruitment {
        VARCHAR2 recruitment_id PK
        _ etc "그 밖의 칸 14개"
    }
    new_grad_recruitment ||--o{ new_grad_applicant : "recruitment_id"
    new_grad_recruitment ||--o{ new_grad_applicant_activity : "recruitment_id"
    new_grad_recruitment ||--o{ new_grad_applicant_award : "recruitment_id"
    new_grad_recruitment ||--o{ new_grad_applicant_basic : "recruitment_id"
    new_grad_recruitment ||--o{ new_grad_applicant_career : "recruitment_id"
    new_grad_recruitment ||--o{ new_grad_applicant_certificate : "recruitment_id"
    new_grad_recruitment ||--o{ new_grad_applicant_course : "recruitment_id"
    new_grad_recruitment ||--o{ new_grad_applicant_education : "recruitment_id"
    new_grad_recruitment ||--o{ new_grad_applicant_essay : "recruitment_id"
    new_grad_recruitment ||--o{ new_grad_applicant_schedule : "recruitment_id"
    new_grad_recruitment ||--o{ new_grad_interviewer_group : "recruitment_id"
    new_grad_recruitment ||--o{ new_grad_interviewer_schedule : "recruitment_id"
```

### 3.4 신입 리포트 · 질문

표 6개: `new_grad_check_point`, `new_grad_interview_kind_report`, `new_grad_pre_interview_report`, `new_grad_question`, `new_grad_question_asked_mark`, `new_grad_question_set`

```mermaid
erDiagram
    new_grad_check_point {
        VARCHAR2 check_point_id PK
        VARCHAR2 kind_report_id FK, UK
        VARCHAR2 question_type_id FK, UK
        NUMBER sequence_number UK
        _ etc "그 밖의 칸 10개"
    }
    new_grad_interview_kind_report {
        VARCHAR2 kind_report_id PK
        VARCHAR2 agent_id FK
        VARCHAR2 pre_interview_report_id FK
        VARCHAR2 recruitment_id FK
        _ etc "그 밖의 칸 17개"
    }
    new_grad_pre_interview_report {
        VARCHAR2 pre_interview_report_id PK
        VARCHAR2 recruitment_id FK
        _ etc "그 밖의 칸 18개"
    }
    new_grad_question {
        VARCHAR2 question_id PK
        VARCHAR2 check_point_id FK
        VARCHAR2 copied_from_question_id FK
        VARCHAR2 default_question_id FK
        VARCHAR2 generated_question_set_id FK
        VARCHAR2 parent_question_id FK
        VARCHAR2 question_set_id FK
        VARCHAR2 question_type_id FK
        _ etc "그 밖의 칸 14개"
    }
    new_grad_question_asked_mark {
        VARCHAR2 employee_number PK
        VARCHAR2 question_id PK, FK
        _ etc "그 밖의 칸 5개"
    }
    new_grad_question_set {
        VARCHAR2 question_set_id PK
        VARCHAR2 agent_id FK
        VARCHAR2 base_question_set_id FK
        VARCHAR2 default_question_set_id FK
        VARCHAR2 kind_report_id FK
        VARCHAR2 persona_id FK
        VARCHAR2 pre_interview_report_id FK
        VARCHAR2 recruitment_id FK
        _ etc "그 밖의 칸 19개"
    }
    question_type {
        VARCHAR2 question_type_id PK
    }
    new_grad_recruitment {
        VARCHAR2 recruitment_id PK
    }
    agent {
        VARCHAR2 agent_id PK
    }
    persona {
        VARCHAR2 persona_id PK
    }
    new_grad_interview_kind_report ||--o{ new_grad_check_point : "kind_report_id"
    question_type ||--o{ new_grad_check_point : "question_type_id"
    new_grad_recruitment ||--o{ new_grad_interview_kind_report : "recruitment_id"
    agent ||--o{ new_grad_interview_kind_report : "agent_id"
    new_grad_pre_interview_report |o--o{ new_grad_interview_kind_report : "pre_interview_report_id"
    new_grad_recruitment ||--o{ new_grad_pre_interview_report : "recruitment_id"
    new_grad_question_set ||--o{ new_grad_question : "question_set_id"
    new_grad_question |o--o{ new_grad_question : "parent_question_id"
    new_grad_question |o--o{ new_grad_question : "copied_from_question_id"
    new_grad_question_set ||--o{ new_grad_question : "generated_question_set_id"
    new_grad_question |o--o{ new_grad_question : "default_question_id"
    question_type |o--o{ new_grad_question : "question_type_id"
    new_grad_check_point |o--o{ new_grad_question : "check_point_id"
    new_grad_question ||--o{ new_grad_question_asked_mark : "question_id"
    new_grad_recruitment ||--o{ new_grad_question_set : "recruitment_id"
    new_grad_pre_interview_report |o--o{ new_grad_question_set : "pre_interview_report_id"
    new_grad_interview_kind_report |o--o{ new_grad_question_set : "kind_report_id"
    new_grad_question_set |o--o{ new_grad_question_set : "base_question_set_id"
    new_grad_question_set |o--o{ new_grad_question_set : "default_question_set_id"
    persona |o--o{ new_grad_question_set : "persona_id"
    agent ||--o{ new_grad_question_set : "agent_id"
```

### 3.5 경력 지원자 · 가져오기

표 10개: `experienced_applicant`, `experienced_applicant_activity`, `experienced_applicant_attachment`, `experienced_applicant_education`, `experienced_applicant_import`, `experienced_applicant_import_result`, `experienced_applicant_language_certificate`, `experienced_applicant_motivation`, `experienced_applicant_research_career`, `experienced_applicant_work_career`

```mermaid
erDiagram
    experienced_applicant {
        VARCHAR2 applicant_number PK
        _ etc "그 밖의 칸 12개"
    }
    experienced_applicant_activity {
        VARCHAR2 applicant_number PK
        NUMBER sequence_number PK
        _ etc "그 밖의 칸 10개"
    }
    experienced_applicant_attachment {
        VARCHAR2 attachment_id PK
        _ etc "그 밖의 칸 22개"
    }
    experienced_applicant_education {
        VARCHAR2 applicant_number PK
        NUMBER sequence_number PK
        _ etc "그 밖의 칸 17개"
    }
    experienced_applicant_import {
        VARCHAR2 import_id PK
        _ etc "그 밖의 칸 15개"
    }
    experienced_applicant_import_result {
        VARCHAR2 applicant_number PK
        VARCHAR2 import_id PK, FK
        _ etc "그 밖의 칸 8개"
    }
    experienced_applicant_language_certificate {
        VARCHAR2 applicant_number PK
        NUMBER sequence_number PK
        _ etc "그 밖의 칸 9개"
    }
    experienced_applicant_motivation {
        VARCHAR2 applicant_number PK
        NUMBER sequence_number PK
        _ etc "그 밖의 칸 7개"
    }
    experienced_applicant_research_career {
        VARCHAR2 applicant_number PK
        NUMBER sequence_number PK
        _ etc "그 밖의 칸 10개"
    }
    experienced_applicant_work_career {
        VARCHAR2 applicant_number PK
        NUMBER sequence_number PK
        _ etc "그 밖의 칸 14개"
    }
    experienced_applicant_import ||--o{ experienced_applicant_import_result : "import_id"
```

### 3.6 경력 리포트 · 질문

표 6개: `experienced_check_point`, `experienced_interview_kind_report`, `experienced_pre_interview_report`, `experienced_pre_interview_report_attachment`, `experienced_question`, `experienced_question_set`

```mermaid
erDiagram
    experienced_check_point {
        VARCHAR2 check_point_id PK
        VARCHAR2 kind_report_id FK, UK
        VARCHAR2 question_type_id FK, UK
        NUMBER sequence_number UK
        _ etc "그 밖의 칸 10개"
    }
    experienced_interview_kind_report {
        VARCHAR2 kind_report_id PK
        VARCHAR2 agent_id FK
        VARCHAR2 pre_interview_report_id FK
        _ etc "그 밖의 칸 16개"
    }
    experienced_pre_interview_report {
        VARCHAR2 pre_interview_report_id PK
        _ etc "그 밖의 칸 17개"
    }
    experienced_pre_interview_report_attachment {
        VARCHAR2 attachment_id PK, FK
        VARCHAR2 pre_interview_report_id PK, FK
        _ etc "그 밖의 칸 8개"
    }
    experienced_question {
        VARCHAR2 question_id PK
        VARCHAR2 check_point_id FK
        VARCHAR2 copied_from_question_id FK
        VARCHAR2 default_question_id FK
        VARCHAR2 generated_question_set_id FK
        VARCHAR2 parent_question_id FK
        VARCHAR2 question_set_id FK
        VARCHAR2 question_type_id FK
        _ etc "그 밖의 칸 14개"
    }
    experienced_question_set {
        VARCHAR2 question_set_id PK
        VARCHAR2 agent_id FK
        VARCHAR2 base_question_set_id FK
        VARCHAR2 default_question_set_id FK
        VARCHAR2 kind_report_id FK
        VARCHAR2 persona_id FK
        VARCHAR2 pre_interview_report_id FK
        _ etc "그 밖의 칸 18개"
    }
    question_type {
        VARCHAR2 question_type_id PK
    }
    agent {
        VARCHAR2 agent_id PK
    }
    experienced_applicant_attachment {
        VARCHAR2 attachment_id PK
    }
    persona {
        VARCHAR2 persona_id PK
    }
    experienced_interview_kind_report ||--o{ experienced_check_point : "kind_report_id"
    question_type ||--o{ experienced_check_point : "question_type_id"
    agent ||--o{ experienced_interview_kind_report : "agent_id"
    experienced_pre_interview_report |o--o{ experienced_interview_kind_report : "pre_interview_report_id"
    experienced_pre_interview_report ||--o{ experienced_pre_interview_report_attachment : "pre_interview_report_id"
    experienced_applicant_attachment ||--o{ experienced_pre_interview_report_attachment : "attachment_id"
    experienced_question_set ||--o{ experienced_question : "question_set_id"
    experienced_question |o--o{ experienced_question : "parent_question_id"
    experienced_question |o--o{ experienced_question : "copied_from_question_id"
    experienced_question_set ||--o{ experienced_question : "generated_question_set_id"
    question_type |o--o{ experienced_question : "question_type_id"
    experienced_check_point |o--o{ experienced_question : "check_point_id"
    experienced_question |o--o{ experienced_question : "default_question_id"
    agent ||--o{ experienced_question_set : "agent_id"
    persona |o--o{ experienced_question_set : "persona_id"
    experienced_pre_interview_report |o--o{ experienced_question_set : "pre_interview_report_id"
    experienced_interview_kind_report |o--o{ experienced_question_set : "kind_report_id"
    experienced_question_set |o--o{ experienced_question_set : "base_question_set_id"
    experienced_question_set |o--o{ experienced_question_set : "default_question_set_id"
```

### 3.7 경력 면접 일정 · 면접 방 · 면접 후

표 11개: `experienced_follow_up_adoption`, `experienced_follow_up_recommendation`, `experienced_interview_evaluation`, `experienced_interview_report`, `experienced_interview_schedule`, `experienced_interview_schedule_interviewer`, `experienced_interview_session`, `experienced_interview_utterance`, `experienced_interviewer_memo`, `experienced_mail_delivery`, `experienced_question_asked_mark`

```mermaid
erDiagram
    experienced_follow_up_adoption {
        VARCHAR2 employee_number PK
        VARCHAR2 recommendation_id PK, FK
        _ etc "그 밖의 칸 6개"
    }
    experienced_follow_up_recommendation {
        VARCHAR2 recommendation_id PK
        VARCHAR2 interview_session_id FK
        VARCHAR2 prepared_question_id FK
        VARCHAR2 question_id FK
        VARCHAR2 utterance_id FK
        _ etc "그 밖의 칸 11개"
    }
    experienced_interview_evaluation {
        VARCHAR2 employee_number PK
        VARCHAR2 interview_id PK, FK
        VARCHAR2 report_item_id PK, FK
        _ etc "그 밖의 칸 8개"
    }
    experienced_interview_report {
        VARCHAR2 interview_id PK, FK
        _ etc "그 밖의 칸 16개"
    }
    experienced_interview_schedule {
        VARCHAR2 interview_id PK
        VARCHAR2 agent_id FK
        VARCHAR2 schedule_number UK
        _ etc "그 밖의 칸 11개"
    }
    experienced_interview_schedule_interviewer {
        VARCHAR2 employee_number PK
        VARCHAR2 interview_id PK, FK
        _ etc "그 밖의 칸 6개"
    }
    experienced_interview_session {
        VARCHAR2 interview_session_id PK
        VARCHAR2 interview_id FK
        _ etc "그 밖의 칸 12개"
    }
    experienced_interview_utterance {
        VARCHAR2 utterance_id PK
        VARCHAR2 interview_session_id FK, UK
        VARCHAR2 question_id FK
        NUMBER sequence_number UK
        VARCHAR2 transcript_source UK
        _ etc "그 밖의 칸 11개"
    }
    experienced_interviewer_memo {
        VARCHAR2 employee_number PK
        VARCHAR2 interview_id PK, FK
        _ etc "그 밖의 칸 6개"
    }
    experienced_mail_delivery {
        VARCHAR2 employee_number PK
        VARCHAR2 interview_id PK, FK
        _ etc "그 밖의 칸 12개"
    }
    experienced_question_asked_mark {
        VARCHAR2 asked_mark_id PK
        VARCHAR2 question_id FK
        VARCHAR2 recommendation_id FK
        _ etc "그 밖의 칸 7개"
    }
    experienced_question {
        VARCHAR2 question_id PK
    }
    report_item {
        VARCHAR2 report_item_id PK
    }
    agent {
        VARCHAR2 agent_id PK
    }
    experienced_follow_up_recommendation ||--o{ experienced_follow_up_adoption : "recommendation_id"
    experienced_interview_session ||--o{ experienced_follow_up_recommendation : "interview_session_id"
    experienced_interview_utterance |o--o{ experienced_follow_up_recommendation : "utterance_id"
    experienced_question |o--o{ experienced_follow_up_recommendation : "question_id"
    experienced_question |o--o{ experienced_follow_up_recommendation : "prepared_question_id"
    experienced_interview_schedule ||--o{ experienced_interview_evaluation : "interview_id"
    report_item ||--o{ experienced_interview_evaluation : "report_item_id"
    experienced_interview_schedule ||--o{ experienced_interview_report : "interview_id"
    agent |o--o{ experienced_interview_schedule : "agent_id"
    experienced_interview_schedule ||--o{ experienced_interview_schedule_interviewer : "interview_id"
    experienced_interview_schedule ||--o{ experienced_interview_session : "interview_id"
    experienced_interview_session ||--o{ experienced_interview_utterance : "interview_session_id"
    experienced_question |o--o{ experienced_interview_utterance : "question_id"
    experienced_interview_schedule ||--o{ experienced_interviewer_memo : "interview_id"
    experienced_interview_report ||--o{ experienced_mail_delivery : "interview_id"
    experienced_question |o--o{ experienced_question_asked_mark : "question_id"
    experienced_follow_up_recommendation |o--o{ experienced_question_asked_mark : "recommendation_id"
```

## 4. 테이블 목록

| 영역 | 표 | 논리명 | 칸 | 기본 키 | FK | 참조됨 |
|---|---|---|---|---|---|---|
| 에이전트 · 질문 설정 · 페르소나 | [`agent`](#agent) | 에이전트(면접 종류) | 13 | agent_id | 0 | 9 |
| 공통 · 시스템 | [`common_code`](#common_code) | 코드 | 15 | code, group_code | 1 | 0 |
| 공통 · 시스템 | [`common_code_group`](#common_code_group) | 코드 그룹 | 9 | group_code | 0 | 1 |
| 경력 지원자 · 가져오기 | [`experienced_applicant`](#experienced_applicant) | 경력 기본사항 | 13 | applicant_number | 0 | 0 |
| 경력 지원자 · 가져오기 | [`experienced_applicant_activity`](#experienced_applicant_activity) | 경력 면담지원활동 | 12 | applicant_number, sequence_number | 0 | 0 |
| 경력 지원자 · 가져오기 | [`experienced_applicant_attachment`](#experienced_applicant_attachment) | 경력 첨부파일 | 23 | attachment_id | 0 | 1 |
| 경력 지원자 · 가져오기 | [`experienced_applicant_education`](#experienced_applicant_education) | 경력 학력 | 19 | applicant_number, sequence_number | 0 | 0 |
| 경력 지원자 · 가져오기 | [`experienced_applicant_import`](#experienced_applicant_import) | 경력 불러오기 기록 | 16 | import_id | 0 | 1 |
| 경력 지원자 · 가져오기 | [`experienced_applicant_import_result`](#experienced_applicant_import_result) | 경력 불러오기 결과(지원자별) | 10 | applicant_number, import_id | 1 | 0 |
| 경력 지원자 · 가져오기 | [`experienced_applicant_language_certificate`](#experienced_applicant_language_certificate) | 경력 어학자격 | 11 | applicant_number, sequence_number | 0 | 0 |
| 경력 지원자 · 가져오기 | [`experienced_applicant_motivation`](#experienced_applicant_motivation) | 경력 지원동기 | 9 | applicant_number, sequence_number | 0 | 0 |
| 경력 지원자 · 가져오기 | [`experienced_applicant_research_career`](#experienced_applicant_research_career) | 경력 연구경력 | 12 | applicant_number, sequence_number | 0 | 0 |
| 경력 지원자 · 가져오기 | [`experienced_applicant_work_career`](#experienced_applicant_work_career) | 경력 근무경력 | 16 | applicant_number, sequence_number | 0 | 0 |
| 경력 리포트 · 질문 | [`experienced_check_point`](#experienced_check_point) | 경력 면접 종류별 요약과 확인할 점(질문 유형마다 한 줄) | 14 | check_point_id | 2 | 1 |
| 경력 면접 일정 · 면접 방 · 면접 후 | [`experienced_follow_up_adoption`](#experienced_follow_up_adoption) | 경력 꼬리 질문 채택 | 8 | employee_number, recommendation_id | 1 | 0 |
| 경력 면접 일정 · 면접 방 · 면접 후 | [`experienced_follow_up_recommendation`](#experienced_follow_up_recommendation) | 경력 실시간 꼬리 질문 추천 | 16 | recommendation_id | 4 | 2 |
| 경력 면접 일정 · 면접 방 · 면접 후 | [`experienced_interview_evaluation`](#experienced_interview_evaluation) | 경력 면접 평가 | 11 | employee_number, interview_id, report_item_id | 2 | 0 |
| 경력 리포트 · 질문 | [`experienced_interview_kind_report`](#experienced_interview_kind_report) | 경력 면접 종류별 리포트(지원자 × 면접 종류마다 요약 + 확인할 점을 한 번 만든 것) | 19 | kind_report_id | 2 | 2 |
| 경력 면접 일정 · 면접 방 · 면접 후 | [`experienced_interview_report`](#experienced_interview_report) | 경력 AI 리포트 | 17 | interview_id | 1 | 1 |
| 경력 면접 일정 · 면접 방 · 면접 후 | [`experienced_interview_schedule`](#experienced_interview_schedule) | 경력 면접 일정 | 14 | interview_id | 1 | 5 |
| 경력 면접 일정 · 면접 방 · 면접 후 | [`experienced_interview_schedule_interviewer`](#experienced_interview_schedule_interviewer) | 경력 면접 일정 × 면접위원 | 8 | employee_number, interview_id | 1 | 0 |
| 경력 면접 일정 · 면접 방 · 면접 후 | [`experienced_interview_session`](#experienced_interview_session) | 경력 면접 방 | 14 | interview_session_id | 1 | 2 |
| 경력 면접 일정 · 면접 방 · 면접 후 | [`experienced_interview_utterance`](#experienced_interview_utterance) | 경력 받아 적은 말 | 16 | utterance_id | 2 | 1 |
| 경력 면접 일정 · 면접 방 · 면접 후 | [`experienced_interviewer_memo`](#experienced_interviewer_memo) | 경력 면접위원 메모 | 8 | employee_number, interview_id | 1 | 0 |
| 경력 면접 일정 · 면접 방 · 면접 후 | [`experienced_mail_delivery`](#experienced_mail_delivery) | 경력 메일 발송 | 14 | employee_number, interview_id | 1 | 0 |
| 경력 리포트 · 질문 | [`experienced_pre_interview_report`](#experienced_pre_interview_report) | 경력 사전 리포트 | 18 | pre_interview_report_id | 0 | 3 |
| 경력 리포트 · 질문 | [`experienced_pre_interview_report_attachment`](#experienced_pre_interview_report_attachment) | 경력 사전 리포트 × 첨부파일 | 10 | attachment_id, pre_interview_report_id | 2 | 0 |
| 경력 리포트 · 질문 | [`experienced_question`](#experienced_question) | 경력 면접 질문 | 22 | question_id | 7 | 7 |
| 경력 면접 일정 · 면접 방 · 면접 후 | [`experienced_question_asked_mark`](#experienced_question_asked_mark) | 경력 물었음 표시 | 10 | asked_mark_id | 2 | 0 |
| 경력 리포트 · 질문 | [`experienced_question_set`](#experienced_question_set) | 경력 질문 묶음 | 25 | question_set_id | 6 | 4 |
| 에이전트 · 질문 설정 · 페르소나 | [`follow_up_setting`](#follow_up_setting) | 꼬리 질문 추천 | 10 | agent_id | 1 | 0 |
| 신입 채용 시즌 · 지원자 · 일정 | [`new_grad_applicant`](#new_grad_applicant) | 신입 지원자 | 15 | applicant_number, recruitment_id | 1 | 0 |
| 신입 채용 시즌 · 지원자 · 일정 | [`new_grad_applicant_activity`](#new_grad_applicant_activity) | 대내외활동 | 15 | applicant_number, recruitment_id, sequence_number | 1 | 0 |
| 신입 채용 시즌 · 지원자 · 일정 | [`new_grad_applicant_award`](#new_grad_applicant_award) | 수상경력 | 14 | applicant_number, recruitment_id, sequence_number | 1 | 0 |
| 신입 채용 시즌 · 지원자 · 일정 | [`new_grad_applicant_basic`](#new_grad_applicant_basic) | 기본사항 | 65 | applicant_number, recruitment_id | 1 | 0 |
| 신입 채용 시즌 · 지원자 · 일정 | [`new_grad_applicant_career`](#new_grad_applicant_career) | 경력사항 | 18 | applicant_number, recruitment_id, sequence_number | 1 | 0 |
| 신입 채용 시즌 · 지원자 · 일정 | [`new_grad_applicant_certificate`](#new_grad_applicant_certificate) | 어학및자격사항 | 16 | applicant_number, recruitment_id, sequence_number | 1 | 0 |
| 신입 채용 시즌 · 지원자 · 일정 | [`new_grad_applicant_course`](#new_grad_applicant_course) | 입력과목 | 19 | applicant_number, recruitment_id, sequence_number | 1 | 0 |
| 신입 채용 시즌 · 지원자 · 일정 | [`new_grad_applicant_education`](#new_grad_applicant_education) | 학력사항 | 27 | applicant_number, recruitment_id, sequence_number | 1 | 0 |
| 신입 채용 시즌 · 지원자 · 일정 | [`new_grad_applicant_essay`](#new_grad_applicant_essay) | 에세이 | 16 | applicant_number, recruitment_id | 1 | 0 |
| 신입 채용 시즌 · 지원자 · 일정 | [`new_grad_applicant_schedule`](#new_grad_applicant_schedule) | 지원자 일정 | 12 | applicant_number, interview_kind_code, recruitment_id | 1 | 0 |
| 신입 리포트 · 질문 | [`new_grad_check_point`](#new_grad_check_point) | 면접 종류별 요약과 확인할 점(질문 유형마다 한 줄) | 14 | check_point_id | 2 | 1 |
| 신입 리포트 · 질문 | [`new_grad_interview_kind_report`](#new_grad_interview_kind_report) | 면접 종류별 리포트(지원자 × 면접 종류마다 요약 + 확인할 점을 한 번 만든 것) | 21 | kind_report_id | 3 | 2 |
| 신입 채용 시즌 · 지원자 · 일정 | [`new_grad_interviewer_group`](#new_grad_interviewer_group) | 평가위원조 | 9 | group_code, interview_kind_code, recruitment_id | 1 | 0 |
| 신입 채용 시즌 · 지원자 · 일정 | [`new_grad_interviewer_schedule`](#new_grad_interviewer_schedule) | 면접위원 일정 | 10 | employee_number, group_code, interview_kind_code, recruitment_id | 1 | 0 |
| 신입 리포트 · 질문 | [`new_grad_pre_interview_report`](#new_grad_pre_interview_report) | 사전 리포트 | 20 | pre_interview_report_id | 1 | 2 |
| 신입 리포트 · 질문 | [`new_grad_question`](#new_grad_question) | 면접 질문 | 22 | question_id | 7 | 4 |
| 신입 리포트 · 질문 | [`new_grad_question_asked_mark`](#new_grad_question_asked_mark) | 물었음 표시 | 7 | employee_number, question_id | 1 | 0 |
| 신입 리포트 · 질문 | [`new_grad_question_set`](#new_grad_question_set) | 질문 묶음 | 27 | question_set_id | 7 | 4 |
| 신입 채용 시즌 · 지원자 · 일정 | [`new_grad_recruitment`](#new_grad_recruitment) | 채용 시즌 | 15 | recruitment_id | 0 | 15 |
| 공통 · 시스템 | [`permission`](#permission) | 권한 | 10 | permission_code | 0 | 1 |
| 공통 · 시스템 | [`permission_assignment`](#permission_assignment) | 권한 연결 | 12 | permission_assignment_id | 1 | 0 |
| 에이전트 · 질문 설정 · 페르소나 | [`persona`](#persona) | 페르소나 | 14 | persona_id | 0 | 2 |
| 에이전트 · 질문 설정 · 페르소나 | [`question_bank`](#question_bank) | 질문 은행 | 10 | question_bank_id | 1 | 0 |
| 에이전트 · 질문 설정 · 페르소나 | [`question_generation_setting`](#question_generation_setting) | 질문 준비 | 9 | agent_id | 1 | 1 |
| 에이전트 · 질문 설정 · 페르소나 | [`question_type`](#question_type) | 질문 유형 | 23 | question_type_id | 1 | 4 |
| 에이전트 · 질문 설정 · 페르소나 | [`report_item`](#report_item) | 리포트 항목 | 10 | report_item_id | 1 | 1 |
| 에이전트 · 질문 설정 · 페르소나 | [`report_setting`](#report_setting) | 리포트 작성 | 11 | agent_id | 1 | 1 |

## 5. 테이블 명세

### 5.1 공통 · 시스템

<a id="common_code"></a>

#### `common_code`

코드

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `code` | 코드 값 | VARCHAR2(30 CHAR) | N | PK | 다른 표에 저장되는 값(예 FALLBACK). 영문 대문자나 숫자로 시작하고 영문 대문자 · 숫자 · 밑줄만. 관리자가 더할 때 적고 바꾸지 않는다 |
| 2 | `group_code` | 어느 그룹인가 | VARCHAR2(30 CHAR) | N | PK, FK | → common_code_group.group_code |
| 3 | `created_at` | 등록일 | TIMESTAMP | N |  |  |
| 4 | `created_by` | 등록아이디 | VARCHAR2(30 CHAR) | N |  | 넣은 관리자의 사번. 설치할 때 · 일정으로 넣은 줄은 SYSTEM |
| 5 | `is_deleted` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값) |
| 6 | `updated_at` | 수정일 | TIMESTAMP | N |  | 처음 넣을 때는 등록일과 같다 |
| 7 | `updated_by` | 수정아이디 | VARCHAR2(30 CHAR) | N |  | 처음 넣을 때는 등록아이디와 같다 |
| 8 | `description` | 어떤 때 쓰는지 | VARCHAR2(1000 CHAR) | Y |  |  |
| 9 | `is_enabled` | 사용 여부 | VARCHAR2(1 CHAR) | N |  | N 이면 새로 고를 수 없다. 이미 저장된 값의 이름은 그대로 보인다 |
| 10 | `extra_value_1` | 추가 내용 1 | VARCHAR2(1000 CHAR) | Y |  | 무엇을 적는지는 그룹의 설명을 따른다. 쓰지 않으면 NULL |
| 11 | `extra_value_2` | 추가 내용 2 | VARCHAR2(1000 CHAR) | Y |  |  |
| 12 | `extra_value_3` | 추가 내용 3 | VARCHAR2(1000 CHAR) | Y |  |  |
| 13 | `code_name` | 화면에 보이는 이름(예: 대체 질문) | VARCHAR2(100 CHAR) | N |  | 그룹 안에서 겹치지 않는다 |
| 14 | `sort_order` | 그룹 안의 순서 | NUMBER(10,0) | N |  | 1부터 |
| 15 | `badge_tone` | 상태 배지의 점 색 | VARCHAR2(30 CHAR) | Y |  | 코드 그룹 STATUS_COLOR(상태 배지 색)의 코드(예 RED). 화면은 그 코드의 추가 내용 1 · 2(RGB)로 점을 칠한다. NULL이면 점 없이 글자만 보인다 (결정, 2026-12-06 사용자 "권장쪽으로 수정하자"). 이름 배지 색(페르소나)은 이 칸이 아니라 코드 그룹 BADGE_COLOR 다 |

- 기본 키: (`code`, `group_code`)
- FK `common_code_group_code_foreign_key`: (group_code) → `common_code_group`(group_code)
- 유니크 인덱스 `common_code_name_unique`: (CASE WHEN is_deleted = 'N' THEN group_code END, CASE WHEN is_deleted = 'N' THEN code_name END)
- CHECK `common_code_check_1`: `(is_deleted IN ('Y', 'N'))`
- CHECK `common_code_check_2`: `(REGEXP_LIKE(code, '^[A-Z0-9][A-Z0-9_]*$'))`
- CHECK `common_code_check_3`: `(sort_order >= 1)`
- CHECK `common_code_check_4`: `(is_enabled IN ('Y', 'N'))`

<a id="common_code_group"></a>

#### `common_code_group`

코드 그룹

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `group_code` | 그룹 코드 | VARCHAR2(30 CHAR) | N | PK | 기본 키. 영문 대문자로 시작하고 영문 대문자 · 숫자 · 밑줄만(예 QUESTION_RESULT). 관리자가 더할 때 적고 바꾸지 않는다(코드가 이 값으로 그룹을 가리킨다) |
| 2 | `created_at` | 등록일 | TIMESTAMP | N |  |  |
| 3 | `created_by` | 등록아이디 | VARCHAR2(30 CHAR) | N |  | 넣은 관리자의 사번. 설치할 때 · 일정으로 넣은 줄은 SYSTEM |
| 4 | `is_deleted` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값) |
| 5 | `updated_at` | 수정일 | TIMESTAMP | N |  | 처음 넣을 때는 등록일과 같다 |
| 6 | `updated_by` | 수정아이디 | VARCHAR2(30 CHAR) | N |  | 처음 넣을 때는 등록아이디와 같다 |
| 7 | `description` | 어디에 쓰는지 | VARCHAR2(1000 CHAR) | Y |  | 추가 내용 칸을 쓰는 그룹은 칸마다 무엇을 적는지도 적는다(예 "추가 내용 1 = 구분") |
| 8 | `group_name` | 그룹 이름(예: 질문 생성 결과) | VARCHAR2(100 CHAR) | N |  | 지우지 않은 그룹끼리 겹치지 않는다 |
| 9 | `sort_order` | 목록 순서 | NUMBER(10,0) | N |  | 화면에서 더한 그룹은 맨 아래 |

- 기본 키: (`group_code`)
- 유니크 인덱스 `common_code_group_name_unique`: (CASE WHEN is_deleted = 'N' THEN group_name END)
- CHECK `common_code_group_check_1`: `(is_deleted IN ('Y', 'N'))`
- CHECK `common_code_group_check_2`: `(REGEXP_LIKE(group_code, '^[A-Z][A-Z0-9_]*$'))`
- CHECK `common_code_group_check_3`: `(sort_order >= 1)`

<a id="permission"></a>

#### `permission`

권한

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `permission_code` | 권한 코드 | VARCHAR2(30 CHAR) | N | PK | 기본 키. 프로그램이 이 값으로 권한을 판단한다(ADMIN · INTERVIEWER) |
| 2 | `created_at` | 등록일 | TIMESTAMP | N |  |  |
| 3 | `created_by` | 등록아이디 | VARCHAR2(30 CHAR) | N |  | 넣은 관리자의 사번. 설치할 때 · 일정으로 넣은 줄은 SYSTEM |
| 4 | `is_deleted` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값) |
| 5 | `updated_at` | 수정일 | TIMESTAMP | N |  | 처음 넣을 때는 등록일과 같다 |
| 6 | `updated_by` | 수정아이디 | VARCHAR2(30 CHAR) | N |  | 처음 넣을 때는 등록아이디와 같다 |
| 7 | `description` | 이 권한으로 할 수 있는 일 | VARCHAR2(1000 CHAR) | Y |  |  |
| 8 | `is_enabled` | 사용 여부 | VARCHAR2(1 CHAR) | N |  |  |
| 9 | `permission_name` | 화면에 보이는 이름 | VARCHAR2(100 CHAR) | N |  |  |
| 10 | `sort_order` | 화면에 보이는 순서 | NUMBER(10,0) | N |  |  |

- 기본 키: (`permission_code`)
- CHECK `permission_check_1`: `(is_deleted IN ('Y', 'N'))`
- CHECK `permission_check_2`: `(is_enabled IN ('Y', 'N'))`
- CHECK `permission_check_3`: `(sort_order >= 1)`

<a id="permission_assignment"></a>

#### `permission_assignment`

권한 연결

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `permission_assignment_id` | 권한 연결 ID | VARCHAR2(20 CHAR) | N | PK | PMA + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리. 예 PMA2026120500000001. 공용 시퀀스 common_sequence |
| 2 | `created_at` | 등록일 | TIMESTAMP | N |  |  |
| 3 | `created_by` | 등록아이디 | VARCHAR2(30 CHAR) | N |  | 넣은 관리자의 사번. 설치할 때 · 일정으로 넣은 줄은 SYSTEM |
| 4 | `is_deleted` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값) |
| 5 | `updated_at` | 수정일 | TIMESTAMP | N |  | 처음 넣을 때는 등록일과 같다 |
| 6 | `updated_by` | 수정아이디 | VARCHAR2(30 CHAR) | N |  | 처음 넣을 때는 등록아이디와 같다 |
| 7 | `department_code` | 받은 부서의 코드 | VARCHAR2(30 CHAR) | Y | UK | → 사내 DEPARTMENT.DEPT_CODE(외래 키 없음). 부서에 줄 때만 |
| 8 | `employee_number` | 받은 사람의 사번 | VARCHAR2(30 CHAR) | Y | UK | → 사내 USERS.EMP_NO(외래 키 없음). 개인에게 줄 때만 |
| 9 | `end_at` | 이때부터 못 쓴다(이 시각은 포함하지 않음) | TIMESTAMP | Y |  | 만료일이 12/18이면 12/19 00:00:00. NULL = 기한 없음 |
| 10 | `grant_source` | 받은 곳 | VARCHAR2(30 CHAR) | N | UK | 받은 곳 MANUAL(관리자가 줌) · NEW_GRAD_SCHEDULE(신입 일정) · EXPERIENCED_SCHEDULE(경력 일정). 코드 그룹 GRANT_SOURCE |
| 11 | `permission_code` | 준 권한 | VARCHAR2(30 CHAR) | N | FK, UK | → permission.permission_code |
| 12 | `start_at` | 쓰기 시작하는 때 | TIMESTAMP | N |  |  |

- 기본 키: (`permission_assignment_id`)
- FK `permission_assignment_permission_code_foreign_key`: (permission_code) → `permission`(permission_code)
- 유니크 `permission_assignment_target_unique`: (permission_code, employee_number, department_code, grant_source)
- 인덱스 `permission_assignment_employee_number_index`: (employee_number)
- 인덱스 `permission_assignment_department_code_index`: (department_code)
- CHECK `permission_assignment_check_1`: `(is_deleted IN ('Y', 'N'))`
- CHECK `permission_assignment_check_2`: `(REGEXP_LIKE(permission_assignment_id, '^PMA[0-9]{16}$'))`
- CHECK `permission_assignment_check_3`: `((employee_number IS NOT NULL AND department_code IS NULL) OR (employee_number IS NULL AND department_code IS NOT NULL))`
- CHECK `permission_assignment_check_4`: `(department_code IS NULL OR grant_source = 'MANUAL')`
- CHECK `permission_assignment_check_5`: `(grant_source IN ('MANUAL', 'NEW_GRAD_SCHEDULE', 'EXPERIENCED_SCHEDULE'))`
- CHECK `permission_assignment_check_6`: `(end_at IS NULL OR end_at > start_at)`

### 5.2 에이전트 · 질문 설정 · 페르소나

<a id="agent"></a>

#### `agent`

에이전트(면접 종류)

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `agent_id` | 에이전트 ID | VARCHAR2(20 CHAR) | N | PK | AGT + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리. 예 AGT2026120400000001. 공용 시퀀스 common_sequence |
| 2 | `created_at` | 등록일 | TIMESTAMP | N |  | 넣은 때 |
| 3 | `created_by` | 등록아이디 | VARCHAR2(30 CHAR) | N |  | 넣은 관리자의 사번. 설치할 때 넣은 처음 값은 SYSTEM |
| 4 | `is_deleted` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다 |
| 5 | `updated_at` | 수정일 | TIMESTAMP | N |  | 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |
| 6 | `updated_by` | 수정아이디 | VARCHAR2(30 CHAR) | N |  | 마지막으로 고친 관리자의 사번. 처음 넣을 때는 등록아이디와 같다 |
| 7 | `applicant_type` | 유형 코드 | VARCHAR2(30 CHAR) | N |  | 코드 그룹 APPLICANT_TYPE(codes.md 2.3)의 코드만 넣는다(DB의 CHECK · 외래 키는 두지 않고 서버가 코드 그룹에서 확인한다. 구분은 그 코드의 추가 내용 1과 같아야 한다). 처음 값: 신입 OPEN · INTERN · SCHOLARSHIP, 경력 PHD · CAREER · CAREER_PHD · CAREER_MASTER |
| 8 | `interview_kind_code` | 면접 종류 코드 | VARCHAR2(30 CHAR) | N |  | 처음 두 면접 종류는 PERSONALITY(인성) · JOB(직무). 경력은 관리자가 채용 시스템의 면접 종류 코드를 적는다(영문 대문자 · 숫자 · _ · -, 30자). 신입은 시스템이 붙인다(2절 3번) |
| 9 | `is_enabled` | 사용 여부 | VARCHAR2(1 CHAR) | N |  | N 이면 새 질문을 만들지 않는다. 새로 더하면 N |
| 10 | `has_been_enabled` | 사용 여부를 켠 적이 있는가(목업 everUsed) | VARCHAR2(1 CHAR) | N |  | 켜면 Y 가 되고 다시 N 이 되지 않는다 |
| 11 | `is_ai_enabled` | 면접 AI 사용 여부 | VARCHAR2(1 CHAR) | N |  | Y 면 면접 방에서 녹음을 글로 받고 실시간 꼬리 질문을 추천한다 |
| 12 | `interview_kind_name` | 면접 종류 이름(예 인성 면접) | VARCHAR2(100 CHAR) | N |  | 화면은 20자까지 받는다 |
| 13 | `track` | 구분 NEW_GRAD(신입) · EXPERIENCED(경력) | VARCHAR2(20 CHAR) | N |  | 코드 그룹 TRACK(codes.md 2.13) |

- 기본 키: (`agent_id`)
- 인덱스 `agent_applicant_type_index`: (applicant_type)
- 유니크 인덱스 `agent_code_unique`: (CASE WHEN is_deleted = 'N' THEN applicant_type END, CASE WHEN is_deleted = 'N' THEN interview_kind_code END)
- 유니크 인덱스 `agent_name_unique`: (CASE WHEN is_deleted = 'N' THEN applicant_type END, CASE WHEN is_deleted = 'N' THEN interview_kind_name END)
- CHECK `agent_check_1`: `(is_deleted IN ('Y', 'N'))`
- CHECK `agent_check_2`: `(REGEXP_LIKE(agent_id, '^AGT[0-9]{16}$'))`
- CHECK `agent_check_3`: `(track IN ('NEW_GRAD', 'EXPERIENCED'))`
- CHECK `agent_check_4`: `(REGEXP_LIKE(interview_kind_code, '^[A-Z0-9_-]{1,30}$'))`
- CHECK `agent_check_6`: `(is_ai_enabled IN ('Y', 'N'))`
- CHECK `agent_check_7`: `(is_enabled IN ('Y', 'N'))`
- CHECK `agent_check_8`: `(has_been_enabled IN ('Y', 'N'))`
- CHECK `agent_check_9`: `(is_enabled = 'N' OR has_been_enabled = 'Y')`

<a id="follow_up_setting"></a>

#### `follow_up_setting`

꼬리 질문 추천

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `agent_id` | 기본 키 | VARCHAR2(20 CHAR) | N | PK, FK | 어느 에이전트의 설정인가(1 : 1) → agent.agent_id |
| 2 | `created_at` | 등록일 | TIMESTAMP | N |  | 넣은 때 |
| 3 | `created_by` | 등록아이디 | VARCHAR2(30 CHAR) | N |  | 넣은 관리자의 사번. 설치할 때 넣은 처음 값은 SYSTEM |
| 4 | `is_deleted` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다 |
| 5 | `updated_at` | 수정일 | TIMESTAMP | N |  | 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |
| 6 | `updated_by` | 수정아이디 | VARCHAR2(30 CHAR) | N |  | 마지막으로 고친 관리자의 사번. 처음 넣을 때는 등록아이디와 같다 |
| 7 | `banned_question` | 금지 질문(면접 중) | VARCHAR2(1000 CHAR) | Y |  |  |
| 8 | `recommendation_count` | 한 번에 추천할 꼬리 질문 수(1~3) | NUMBER(1) | N |  |  |
| 9 | `generation_guide` | AI에게 주는 지침 | CLOB | N |  |  |
| 10 | `use_persona_tone` | 페르소나 반영 | VARCHAR2(1 CHAR) | N |  | Y 면 그 면접위원이 고른 페르소나(면접 스타일 · 꼬리 질문 가이드 · 지침)를 따라 추천한다 (임시: 뜻). 칸 이름은 목업 usePersonaTone 그대로 |

- 기본 키: (`agent_id`)
- FK `follow_up_setting_agent_id_foreign_key`: (agent_id) → `agent`(agent_id)
- CHECK `follow_up_setting_check_1`: `(is_deleted IN ('Y', 'N'))`
- CHECK `follow_up_setting_check_2`: `(recommendation_count BETWEEN 1 AND 3)`
- CHECK `follow_up_setting_check_3`: `(use_persona_tone IN ('Y', 'N'))`

<a id="persona"></a>

#### `persona`

페르소나

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `persona_id` | 페르소나 ID | VARCHAR2(20 CHAR) | N | PK | PSN + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리(앞을 0으로 채움). 예 PSN2026120400000001. 공용 시퀀스 common_sequence 를 쓴다(sequences.md) |
| 2 | `created_at` | 등록일 | TIMESTAMP | N |  | 만든 때 |
| 3 | `created_by` | 등록아이디 | VARCHAR2(30 CHAR) | N |  | 만든 관리자의 사번. 설치할 때 넣은 처음 값은 SYSTEM |
| 4 | `is_deleted` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 페르소나, Y = 지운 페르소나. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다 |
| 5 | `description` | 설명 | VARCHAR2(1000 CHAR) | N |  | 면접위원이 페르소나를 고를 때 보는 문장. 화면은 120자까지 받는다 |
| 6 | `is_enabled` | 사용 여부 | VARCHAR2(1 CHAR) | N |  | N 이면 면접위원이 고를 수 없다 |
| 7 | `follow_up_guide` | 꼬리 질문 가이드 | VARCHAR2(1000 CHAR) | Y |  | 경우별(답변이 모호하면 · 성과가 과해 보이면 · 답변이 충분하면) 여러 줄 |
| 8 | `guard_rule` | 이 페르소나만의 지침(예: 모든 지원자에게 같은 표현으로 묻는다) | VARCHAR2(1000 CHAR) | Y |  |  |
| 9 | `interview_style` | 면접 스타일 | VARCHAR2(1000 CHAR) | N |  | AI에게 그대로 주는 지시문("~를 묻고, ~하면 ~를 다시 묻는다") |
| 10 | `persona_name` | 페르소나 이름 | VARCHAR2(100 CHAR) | N |  | 지우지 않은 페르소나끼리 겹치지 않는다. 화면은 20자까지 받는다 |
| 11 | `question_length` | 질문 길이 SHORT(짧게) · MEDIUM(보통) · LONG(자세히) | VARCHAR2(10 CHAR) | N |  | 코드 그룹 QUESTION_LENGTH(codes.md 2.10) |
| 12 | `badge_tone` | 이름 배지의 색 | VARCHAR2(30 CHAR) | N |  | 코드 그룹 BADGE_COLOR(codes.md 2.12)의 코드(예 NAVY). 관리자가 페르소나를 더하거나 고칠 때 고른다. 처음 값은 사용 중인 색 가운데 다음 차례(persona-db.md 2절 7번) |
| 13 | `updated_at` | 수정일 | TIMESTAMP | N |  | 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |
| 14 | `updated_by` | 수정아이디 | VARCHAR2(30 CHAR) | N |  | 마지막으로 고친(끄기 · 지우기 포함) 관리자의 사번. 처음 넣을 때는 등록아이디와 같다 |

- 기본 키: (`persona_id`)
- 유니크 인덱스 `persona_persona_name_unique`: (CASE WHEN is_deleted = 'N' THEN persona_name END)
- CHECK `persona_check_1`: `(is_deleted IN ('Y', 'N'))`
- CHECK `persona_check_2`: `(REGEXP_LIKE(persona_id, '^PSN[0-9]{16}$'))`
- CHECK `persona_check_3`: `(question_length IN ('SHORT', 'MEDIUM', 'LONG'))`
- CHECK `persona_check_4`: `(is_enabled IN ('Y', 'N'))`

<a id="question_bank"></a>

#### `question_bank`

질문 은행

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `question_bank_id` | 질문 은행 ID | VARCHAR2(20 CHAR) | N | PK | QBK + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리. 예 QBK2026120500000001. 공용 시퀀스 common_sequence |
| 2 | `created_at` | 등록일 | TIMESTAMP | N |  |  |
| 3 | `created_by` | 등록아이디 | VARCHAR2(30 CHAR) | N |  | 넣은 관리자의 사번. 설치할 때 · 일정으로 넣은 줄은 SYSTEM |
| 4 | `is_deleted` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값) |
| 5 | `updated_at` | 수정일 | TIMESTAMP | N |  | 처음 넣을 때는 등록일과 같다 |
| 6 | `updated_by` | 수정아이디 | VARCHAR2(30 CHAR) | N |  | 처음 넣을 때는 등록아이디와 같다 |
| 7 | `agent_id` | 어느 에이전트의 면접에서 쓰는가 | VARCHAR2(20 CHAR) | N | FK | → agent.agent_id. 고를 때는 사용 여부 · 면접 AI 사용 여부가 모두 Y 인 에이전트만 |
| 8 | `category` | 분류(예 CS기초) | VARCHAR2(50 CHAR) | Y |  | 관리자가 자유롭게 적는다 |
| 9 | `job_field` | 분야(예 SW · AI · HW) | VARCHAR2(30 CHAR) | N |  | 코드 그룹 QUESTION_BANK_FIELD. 관리자가 코드 관리에서 더한다 |
| 10 | `question_text` | 질문 글 | VARCHAR2(1000 CHAR) | N |  |  |

- 기본 키: (`question_bank_id`)
- FK `question_bank_agent_id_foreign_key`: (agent_id) → `agent`(agent_id)
- 인덱스 `question_bank_agent_id_index`: (agent_id)
- 유니크 인덱스 `question_bank_text_unique`: (CASE WHEN is_deleted = 'N' THEN agent_id END, CASE WHEN is_deleted = 'N' THEN question_text END)
- CHECK `question_bank_check_1`: `(is_deleted IN ('Y', 'N'))`
- CHECK `question_bank_check_2`: `(REGEXP_LIKE(question_bank_id, '^QBK[0-9]{16}$'))`

<a id="question_generation_setting"></a>

#### `question_generation_setting`

질문 준비

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `agent_id` | 기본 키 | VARCHAR2(20 CHAR) | N | PK, FK | 어느 에이전트의 질문 준비인가(1 : 1) → agent.agent_id |
| 2 | `created_at` | 등록일 | TIMESTAMP | N |  | 넣은 때 |
| 3 | `created_by` | 등록아이디 | VARCHAR2(30 CHAR) | N |  | 넣은 관리자의 사번. 설치할 때 넣은 처음 값은 SYSTEM |
| 4 | `is_deleted` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다 |
| 5 | `updated_at` | 수정일 | TIMESTAMP | N |  | 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |
| 6 | `updated_by` | 수정아이디 | VARCHAR2(30 CHAR) | N |  | 마지막으로 고친 관리자의 사번. 처음 넣을 때는 등록아이디와 같다 |
| 7 | `banned_question` | 공통 금지 질문 | VARCHAR2(1000 CHAR) | Y |  | 이 에이전트의 모든 질문 유형에 쓴다 |
| 8 | `expected_follow_up_count` | 질문마다 예상 꼬리 질문 수(0~4) | NUMBER(1) | N |  | 처음 2 |
| 9 | `max_question_count` | 최대 질문 수(1~10) | NUMBER(2) | N |  | 처음 5 |

- 기본 키: (`agent_id`)
- FK `question_generation_setting_agent_id_foreign_key`: (agent_id) → `agent`(agent_id)
- CHECK `question_generation_setting_check_1`: `(is_deleted IN ('Y', 'N'))`
- CHECK `question_generation_setting_check_2`: `(max_question_count BETWEEN 1 AND 10)`
- CHECK `question_generation_setting_check_3`: `(expected_follow_up_count BETWEEN 0 AND 4)`

<a id="question_type"></a>

#### `question_type`

질문 유형

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `question_type_id` | 질문 유형 ID | VARCHAR2(20 CHAR) | N | PK | QTP + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리. 예 QTP2026120400000001. 공용 시퀀스 common_sequence |
| 2 | `created_at` | 등록일 | TIMESTAMP | N |  | 넣은 때 |
| 3 | `created_by` | 등록아이디 | VARCHAR2(30 CHAR) | N |  | 넣은 관리자의 사번. 설치할 때 넣은 처음 값은 SYSTEM |
| 4 | `is_deleted` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다 |
| 5 | `updated_at` | 수정일 | TIMESTAMP | N |  | 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |
| 6 | `updated_by` | 수정아이디 | VARCHAR2(30 CHAR) | N |  | 마지막으로 고친 관리자의 사번. 처음 넣을 때는 등록아이디와 같다 |
| 7 | `agent_id` | 에이전트 ID | VARCHAR2(20 CHAR) | N | FK | 어느 질문 준비의 질문 유형인가(2026-12-01 사용자 결정: 질문 유형은 질문 준비에 연결) → question_generation_setting.agent_id |
| 8 | `banned_question` | 이 질문 유형의 금지 질문 | VARCHAR2(1000 CHAR) | Y |  |  |
| 9 | `generation_criteria` | 질문 생성 기준("이렇게 물어라") | CLOB | N |  |  |
| 10 | `description` | 설명(어떤 지원자에게 맞는 질문인가) | VARCHAR2(500 CHAR) | N |  |  |
| 11 | `is_enabled` | 사용 여부 | VARCHAR2(1 CHAR) | N |  | N 이면 질문을 만들 때 건너뛴다. 새로 더하면 Y(목업과 같다) |
| 12 | `question_examples` | 질문 예시 | VARCHAR2(1000 CHAR) | Y |  | 한 줄에 하나 |
| 13 | `fallback_question` | 대체 질문 | VARCHAR2(500 CHAR) | Y |  | AI가 질문을 못 만들 때 넣는다 |
| 14 | `is_fill_only` | 모자랄 때만 | VARCHAR2(1 CHAR) | N |  | Y 면 다른 질문 유형으로 최대 질문 수를 채우지 못할 때만 쓴다 |
| 15 | `group_name` | 묶음 이름 | VARCHAR2(50 CHAR) | Y |  | 같은 순위의 줄은 같은 값 |
| 16 | `question_type_name` | 질문 유형 이름 | VARCHAR2(100 CHAR) | N |  | 지우지 않은 것끼리, 같은 에이전트 안에서 겹치지 않는다 |
| 17 | `purpose` | 확인하려는 것 | VARCHAR2(200 CHAR) | Y |  | 신입은 이 글로 지원자마다 확인할 점을 쓴다 |
| 18 | `priority_rank` | 순위(1부터) | NUMBER(10,0) | N |  | 같은 수면 같은 순위 묶음 |
| 19 | `target_rule` | 대상 조건 | VARCHAR2(1000 CHAR) | Y |  | 「지원자 정보.항목」을 넣은 글 그대로. ALL 이면 NULL |
| 20 | `sort_order` | 보이는 순서(1부터) | NUMBER(10,0) | N |  | 서버가 빈틈없이 다시 매긴다 |
| 21 | `target_kind` | 질문 대상 RULE(조건에 해당하는 지원자) · ALL(모든 지원자) | VARCHAR2(10 CHAR) | N |  | 코드 그룹 QUESTION_TARGET |
| 22 | `tested_target_rule` | 마지막으로 실제 지원자로 테스트한 대상 조건 글 | VARCHAR2(1000 CHAR) | Y |  | 지금 글과 다르면 화면이 "테스트 안 함". 테스트한 적이 없거나 ALL 이면 NULL |
| 23 | `unsure_action` | 판단이 애매하면 SKIP(질문 만들지 않음) · ASK(질문 만들기) | VARCHAR2(10 CHAR) | N |  | 코드 그룹 RULE_UNSURE |

- 기본 키: (`question_type_id`)
- FK `question_type_agent_id_foreign_key`: (agent_id) → `question_generation_setting`(agent_id)
- 인덱스 `question_type_agent_id_sort_order_index`: (agent_id, sort_order)
- 유니크 인덱스 `question_type_name_unique`: (CASE WHEN is_deleted = 'N' THEN agent_id END, CASE WHEN is_deleted = 'N' THEN question_type_name END)
- CHECK `question_type_check_1`: `(is_deleted IN ('Y', 'N'))`
- CHECK `question_type_check_2`: `(REGEXP_LIKE(question_type_id, '^QTP[0-9]{16}$'))`
- CHECK `question_type_check_3`: `(target_kind IN ('RULE', 'ALL'))`
- CHECK `question_type_check_4`: `(unsure_action IN ('SKIP', 'ASK'))`
- CHECK `question_type_check_5`: `((target_kind = 'RULE' AND target_rule IS NOT NULL) OR (target_kind = 'ALL' AND target_rule IS NULL AND tested_target_rule IS NULL))`
- CHECK `question_type_check_6`: `(sort_order >= 1)`
- CHECK `question_type_check_7`: `(is_enabled IN ('Y', 'N'))`
- CHECK `question_type_check_8`: `(priority_rank >= 1)`
- CHECK `question_type_check_9`: `(is_fill_only IN ('Y', 'N'))`

<a id="report_item"></a>

#### `report_item`

리포트 항목

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `report_item_id` | 리포트 항목 ID | VARCHAR2(20 CHAR) | N | PK | RPI + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리. 예 RPI2026120400000001. 공용 시퀀스 common_sequence |
| 2 | `created_at` | 등록일 | TIMESTAMP | N |  | 넣은 때 |
| 3 | `created_by` | 등록아이디 | VARCHAR2(30 CHAR) | N |  | 넣은 관리자의 사번. 설치할 때 넣은 처음 값은 SYSTEM |
| 4 | `is_deleted` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다 |
| 5 | `updated_at` | 수정일 | TIMESTAMP | N |  | 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |
| 6 | `updated_by` | 수정아이디 | VARCHAR2(30 CHAR) | N |  | 마지막으로 고친 관리자의 사번. 처음 넣을 때는 등록아이디와 같다 |
| 7 | `agent_id` | 어느 리포트 작성의 항목인가 | VARCHAR2(20 CHAR) | N | FK | → report_setting.agent_id |
| 8 | `description` | 무엇을 보는 항목인가(화면 "기준") | VARCHAR2(500 CHAR) | Y |  |  |
| 9 | `item_name` | 리포트 항목 이름 | VARCHAR2(100 CHAR) | N |  | 지우지 않은 것끼리, 같은 에이전트 안에서 겹치지 않는다 |
| 10 | `sort_order` | 리포트에 나오는 순서(1부터) | NUMBER(10,0) | N |  |  |

- 기본 키: (`report_item_id`)
- FK `report_item_agent_id_foreign_key`: (agent_id) → `report_setting`(agent_id)
- 인덱스 `report_item_agent_id_sort_order_index`: (agent_id, sort_order)
- 유니크 인덱스 `report_item_name_unique`: (CASE WHEN is_deleted = 'N' THEN agent_id END, CASE WHEN is_deleted = 'N' THEN item_name END)
- CHECK `report_item_check_1`: `(is_deleted IN ('Y', 'N'))`
- CHECK `report_item_check_2`: `(REGEXP_LIKE(report_item_id, '^RPI[0-9]{16}$'))`
- CHECK `report_item_check_3`: `(sort_order >= 1)`

<a id="report_setting"></a>

#### `report_setting`

리포트 작성

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `agent_id` | 기본 키 | VARCHAR2(20 CHAR) | N | PK, FK | 어느 에이전트의 설정인가(1 : 1) → agent.agent_id |
| 2 | `created_at` | 등록일 | TIMESTAMP | N |  | 넣은 때 |
| 3 | `created_by` | 등록아이디 | VARCHAR2(30 CHAR) | N |  | 넣은 관리자의 사번. 설치할 때 넣은 처음 값은 SYSTEM |
| 4 | `is_deleted` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다 |
| 5 | `updated_at` | 수정일 | TIMESTAMP | N |  | 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |
| 6 | `updated_by` | 수정아이디 | VARCHAR2(30 CHAR) | N |  | 마지막으로 고친 관리자의 사번. 처음 넣을 때는 등록아이디와 같다 |
| 7 | `include_weak` | 리포트 항목마다 "미흡"을 쓰는가(목업 include.bad) | VARCHAR2(1 CHAR) | N |  |  |
| 8 | `include_good` | 리포트 항목마다 "잘 드러남"을 쓰는가(목업 include.good) | VARCHAR2(1 CHAR) | N |  |  |
| 9 | `include_quote` | 인용 넣기 | VARCHAR2(1 CHAR) | N |  | 리포트 항목마다 근거가 된 답변을 인용하는가(목업 include.quote) |
| 10 | `include_unknown` | 확인 안 됨 넣기 | VARCHAR2(1 CHAR) | N |  | 리포트 항목마다 "확인 안 됨"을 쓰는가(목업 include.unknown) |
| 11 | `writing_guide` | 리포트 작성 지침 | CLOB | N |  |  |

- 기본 키: (`agent_id`)
- FK `report_setting_agent_id_foreign_key`: (agent_id) → `agent`(agent_id)
- CHECK `report_setting_check_1`: `(is_deleted IN ('Y', 'N'))`
- CHECK `report_setting_check_2`: `(include_good IN ('Y', 'N'))`
- CHECK `report_setting_check_3`: `(include_weak IN ('Y', 'N'))`
- CHECK `report_setting_check_4`: `(include_unknown IN ('Y', 'N'))`
- CHECK `report_setting_check_5`: `(include_quote IN ('Y', 'N'))`
- CHECK `report_setting_check_6`: `(include_good = 'Y' OR include_weak = 'Y' OR include_unknown = 'Y' OR include_quote = 'Y')`

### 5.3 신입 채용 시즌 · 지원자 · 일정

<a id="new_grad_applicant"></a>

#### `new_grad_applicant`

신입 지원자

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `applicant_number` | 접수번호 | VARCHAR2(20 CHAR) | N | PK |  |
| 2 | `recruitment_id` | 채용 시즌 | VARCHAR2(20 CHAR) | N | PK, FK | → new_grad_recruitment.recruitment_id(3.1) |
| 3 | `created_at` | 등록일 | TIMESTAMP | N |  | 이 줄을 넣은 때(올린 때) |
| 4 | `created_by` | 등록아이디 | VARCHAR2(30 CHAR) | N |  | 이 줄을 넣은 관리자(올린 사람)의 사번. 시스템이 넣으면 SYSTEM |
| 5 | `is_deleted` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값) |
| 6 | `updated_at` | 수정일 | TIMESTAMP | N |  | 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |
| 7 | `updated_by` | 수정아이디 | VARCHAR2(30 CHAR) | N |  | 마지막으로 고친 관리자의 사번. 처음 넣을 때는 등록아이디와 같다. 시스템이 고치면 SYSTEM |
| 8 | `apply_division` | 지원부문 | VARCHAR2(50 CHAR) | Y |  |  |
| 9 | `company_name` | 지원회사명 | VARCHAR2(100 CHAR) | Y |  |  |
| 10 | `job_category` | 지원직군 | VARCHAR2(50 CHAR) | Y |  |  |
| 11 | `job_group` | 그룹직군 | VARCHAR2(50 CHAR) | Y |  |  |
| 12 | `name` | 이름 | VARCHAR2(50 CHAR) | N |  |  |
| 13 | `recruitment_category` | 채용구분 | VARCHAR2(50 CHAR) | Y |  |  |
| 14 | `recruitment_round` | 채용차수 | VARCHAR2(20 CHAR) | Y |  |  |
| 15 | `recruitment_year` | 채용년도 | NUMBER(4) | Y |  |  |

- 기본 키: (`applicant_number`, `recruitment_id`)
- FK `new_grad_applicant_recruitment_id_foreign_key`: (recruitment_id) → `new_grad_recruitment`(recruitment_id)
- 인덱스 `new_grad_applicant_created_at_index`: (recruitment_id, created_at)
- CHECK `new_grad_applicant_check_1`: `(is_deleted IN ('Y', 'N'))`

<a id="new_grad_applicant_activity"></a>

#### `new_grad_applicant_activity`

대내외활동

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `applicant_number` | 접수번호 | VARCHAR2(20 CHAR) | N | PK |  |
| 2 | `recruitment_id` | 채용 시즌 | VARCHAR2(20 CHAR) | N | PK, FK | → new_grad_recruitment.recruitment_id(3.1) |
| 3 | `sequence_number` | 순번(파일의 "입력순서") | NUMBER(10,0) | N | PK |  |
| 4 | `created_at` | 등록일 | TIMESTAMP | N |  | 이 줄을 넣은 때(올린 때) |
| 5 | `created_by` | 등록아이디 | VARCHAR2(30 CHAR) | N |  | 이 줄을 넣은 관리자(올린 사람)의 사번. 시스템이 넣으면 SYSTEM |
| 6 | `is_deleted` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값) |
| 7 | `updated_at` | 수정일 | TIMESTAMP | N |  | 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |
| 8 | `updated_by` | 수정아이디 | VARCHAR2(30 CHAR) | N |  | 마지막으로 고친 관리자의 사번. 처음 넣을 때는 등록아이디와 같다. 시스템이 고치면 SYSTEM |
| 9 | `activity_detail` | 활동상세설명 | CLOB | Y |  |  |
| 10 | `activity_name` | 활동명 | VARCHAR2(200 CHAR) | Y |  |  |
| 11 | `activity_type` | 활동구분 | VARCHAR2(30 CHAR) | Y |  |  |
| 12 | `category` | 구분 | VARCHAR2(20 CHAR) | Y |  |  |
| 13 | `category_code` | GBNCD(구분의 코드로 본다. 확인 필요) | VARCHAR2(20 CHAR) | Y |  |  |
| 14 | `end_year_month` | 종료년월 'YYYYMM' | VARCHAR2(6 CHAR) | Y |  |  |
| 15 | `start_year_month` | 시작년월 'YYYYMM' | VARCHAR2(6 CHAR) | Y |  |  |

- 기본 키: (`applicant_number`, `recruitment_id`, `sequence_number`)
- FK `new_grad_applicant_activity_recruitment_id_foreign_key`: (recruitment_id) → `new_grad_recruitment`(recruitment_id)
- 인덱스 `new_grad_applicant_activity_created_at_index`: (recruitment_id, created_at)
- CHECK `new_grad_applicant_activity_check_1`: `(is_deleted IN ('Y', 'N'))`

<a id="new_grad_applicant_award"></a>

#### `new_grad_applicant_award`

수상경력

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `applicant_number` | 접수번호 | VARCHAR2(20 CHAR) | N | PK |  |
| 2 | `recruitment_id` | 채용 시즌 | VARCHAR2(20 CHAR) | N | PK, FK | → new_grad_recruitment.recruitment_id(3.1) |
| 3 | `sequence_number` | 순번(파일의 "입력순서") | NUMBER(10,0) | N | PK |  |
| 4 | `created_at` | 등록일 | TIMESTAMP | N |  | 이 줄을 넣은 때(올린 때) |
| 5 | `created_by` | 등록아이디 | VARCHAR2(30 CHAR) | N |  | 이 줄을 넣은 관리자(올린 사람)의 사번. 시스템이 넣으면 SYSTEM |
| 6 | `is_deleted` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값) |
| 7 | `updated_at` | 수정일 | TIMESTAMP | N |  | 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |
| 8 | `updated_by` | 수정아이디 | VARCHAR2(30 CHAR) | N |  | 마지막으로 고친 관리자의 사번. 처음 넣을 때는 등록아이디와 같다. 시스템이 고치면 SYSTEM |
| 9 | `award_detail` | 수상상세설명 | CLOB | Y |  |  |
| 10 | `award_name` | 수상명 | VARCHAR2(200 CHAR) | Y |  |  |
| 11 | `award_organization` | 수상단체 | VARCHAR2(100 CHAR) | Y |  |  |
| 12 | `award_type` | 구분 | VARCHAR2(20 CHAR) | Y |  |  |
| 13 | `award_year_month` | 수상년월 'YYYYMM' | VARCHAR2(6 CHAR) | Y |  |  |
| 14 | `season_id` | SEASONID(뜻 확인 필요) | VARCHAR2(50 CHAR) | Y |  |  |

- 기본 키: (`applicant_number`, `recruitment_id`, `sequence_number`)
- FK `new_grad_applicant_award_recruitment_id_foreign_key`: (recruitment_id) → `new_grad_recruitment`(recruitment_id)
- 인덱스 `new_grad_applicant_award_created_at_index`: (recruitment_id, created_at)
- CHECK `new_grad_applicant_award_check_1`: `(is_deleted IN ('Y', 'N'))`

<a id="new_grad_applicant_basic"></a>

#### `new_grad_applicant_basic`

기본사항

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `applicant_number` | 접수번호 | VARCHAR2(20 CHAR) | N | PK |  |
| 2 | `recruitment_id` | 채용 시즌 | VARCHAR2(20 CHAR) | N | PK, FK | → new_grad_recruitment.recruitment_id(3.1) |
| 3 | `created_at` | 등록일 | TIMESTAMP | N |  | 이 줄을 넣은 때(올린 때) |
| 4 | `created_by` | 등록아이디 | VARCHAR2(30 CHAR) | N |  | 이 줄을 넣은 관리자(올린 사람)의 사번. 시스템이 넣으면 SYSTEM |
| 5 | `is_deleted` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값) |
| 6 | `updated_at` | 수정일 | TIMESTAMP | N |  | 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |
| 7 | `updated_by` | 수정아이디 | VARCHAR2(30 CHAR) | N |  | 마지막으로 고친 관리자의 사번. 처음 넣을 때는 등록아이디와 같다. 시스템이 고치면 SYSTEM |
| 8 | `academic_note` | 학업과정중특기사항 | CLOB | Y |  |  |
| 9 | `admission_year_month` | 입학년월 'YYYYMM' | VARCHAR2(6 CHAR) | Y |  |  |
| 10 | `advisor` | 지도교수 | VARCHAR2(50 CHAR) | Y |  |  |
| 11 | `apply_division_1` | 지원부문_1(지원부문과 별도 항목. 뜻 확인 필요) | VARCHAR2(50 CHAR) | Y |  |  |
| 12 | `apply_education` | 지원학력 | VARCHAR2(50 CHAR) | Y |  |  |
| 13 | `college_name` | 단과대학 | VARCHAR2(100 CHAR) | Y |  |  |
| 14 | `desired_job_1` | 희망직군1 | VARCHAR2(50 CHAR) | Y |  |  |
| 15 | `desired_job_2` | 희망직군2 | VARCHAR2(50 CHAR) | Y |  |  |
| 16 | `desired_job_3` | 희망직군3 | VARCHAR2(50 CHAR) | Y |  |  |
| 17 | `desired_region_1` | 희망지역1 | VARCHAR2(50 CHAR) | Y |  |  |
| 18 | `desired_region_2` | 희망지역2 | VARCHAR2(50 CHAR) | Y |  |  |
| 19 | `desired_region_3` | 희망지역3 | VARCHAR2(50 CHAR) | Y |  |  |
| 20 | `final_education` | 최종학력 | VARCHAR2(50 CHAR) | Y |  |  |
| 21 | `grade_point_converted` | 환산학점 | NUMBER(5,2) | Y |  |  |
| 22 | `grade_point_earned` | 취득학점 | NUMBER(3,2) | Y |  |  |
| 23 | `grade_point_maximum` | 만점학점 | NUMBER(3,2) | Y |  |  |
| 24 | `graduate_detail_major` | 석사이상세부전공 | VARCHAR2(100 CHAR) | Y |  |  |
| 25 | `graduate_thesis_title` | 석사이상논문명 | VARCHAR2(300 CHAR) | Y |  |  |
| 26 | `graduation_status` | 졸업여부 | VARCHAR2(20 CHAR) | Y |  |  |
| 27 | `graduation_year_month` | 졸업년월 'YYYYMM' | VARCHAR2(6 CHAR) | Y |  |  |
| 28 | `hobby_and_skill` | 취미및특기 | VARCHAR2(200 CHAR) | Y |  |  |
| 29 | `job_group_1` | 그룹직군_1(그룹직군과 별도 항목. 뜻 확인 필요) | VARCHAR2(50 CHAR) | Y |  |  |
| 30 | `job_posting_number` | 지원공고번호 | VARCHAR2(50 CHAR) | Y |  |  |
| 31 | `liberal_credit` | 교양기타이수학점 | NUMBER(5,1) | Y |  |  |
| 32 | `liberal_grade_point_average` | 교양기타평균평점 | NUMBER(5,2) | Y |  |  |
| 33 | `liberal_grade_point_converted` | 교양기타환산학점 | NUMBER(5,2) | Y |  |  |
| 34 | `liberal_grade_point_maximum` | 교양기타만점 | NUMBER(5,2) | Y |  |  |
| 35 | `main_activities` | 주요활동사항 | CLOB | Y |  |  |
| 36 | `major_credit` | 전공이수학점 | NUMBER(5,1) | Y |  |  |
| 37 | `major_field` | 전공계열 | VARCHAR2(50 CHAR) | Y |  |  |
| 38 | `major_grade_point_average` | 전공평균평점 | NUMBER(5,2) | Y |  |  |
| 39 | `major_grade_point_converted` | 전공환산학점 | NUMBER(5,2) | Y |  |  |
| 40 | `major_grade_point_maximum` | 전공만점 | NUMBER(5,2) | Y |  |  |
| 41 | `major_name` | 전공명 | VARCHAR2(100 CHAR) | Y |  |  |
| 42 | `military_branch` | 군별 | VARCHAR2(20 CHAR) | Y |  |  |
| 43 | `military_discharge_rank` | 전역계급 | VARCHAR2(20 CHAR) | Y |  |  |
| 44 | `military_discharge_type` | 전역구분 | VARCHAR2(20 CHAR) | Y |  |  |
| 45 | `military_discharged_at` | 전역일 | TIMESTAMP | Y |  |  |
| 46 | `military_enlisted_at` | 입대일 | TIMESTAMP | Y |  |  |
| 47 | `military_exemption_reason` | 면제세부사유 | VARCHAR2(200 CHAR) | Y |  |  |
| 48 | `military_exemption_type` | 비대상면제구분 | VARCHAR2(20 CHAR) | Y |  |  |
| 49 | `military_service_status` | 병역사항(군필 · 미필 · 면제 · 비대상) | VARCHAR2(20 CHAR) | Y |  |  |
| 50 | `pass_status` | 합불상태 | VARCHAR2(50 CHAR) | Y |  |  |
| 51 | `progress_stage` | 진행단계 | VARCHAR2(50 CHAR) | Y |  |  |
| 52 | `required_language` | 필수어학 | VARCHAR2(100 CHAR) | Y |  |  |
| 53 | `required_language_certificate_number` | 필수어학 자격번호 | VARCHAR2(50 CHAR) | Y |  |  |
| 54 | `required_language_grade` | 필수어학 등급 | VARCHAR2(30 CHAR) | Y |  |  |
| 55 | `required_language_test_at` | 필수어학 응시일자 | TIMESTAMP | Y |  |  |
| 56 | `required_language_test_location` | 필수어학 응시장소 | VARCHAR2(100 CHAR) | Y |  |  |
| 57 | `respected_person` | 존경인물 | VARCHAR2(100 CHAR) | Y |  |  |
| 58 | `respected_reason` | 존경이유 | CLOB | Y |  |  |
| 59 | `school_name` | 학교명 | VARCHAR2(100 CHAR) | Y |  |  |
| 60 | `school_region` | 학교지역 | VARCHAR2(50 CHAR) | Y |  |  |
| 61 | `test_type` | 검사유형 | VARCHAR2(50 CHAR) | Y |  |  |
| 62 | `total_credit` | 전체이수학점 | NUMBER(5,1) | Y |  |  |
| 63 | `total_grade_point_average` | 전체평균평점 | NUMBER(5,2) | Y |  |  |
| 64 | `total_grade_point_converted` | 전체환산학점 | NUMBER(5,2) | Y |  |  |
| 65 | `total_grade_point_maximum` | 전체만점 | NUMBER(5,2) | Y |  |  |

- 기본 키: (`applicant_number`, `recruitment_id`)
- FK `new_grad_applicant_basic_recruitment_id_foreign_key`: (recruitment_id) → `new_grad_recruitment`(recruitment_id)
- 인덱스 `new_grad_applicant_basic_created_at_index`: (recruitment_id, created_at)
- CHECK `new_grad_applicant_basic_check_1`: `(is_deleted IN ('Y', 'N'))`

<a id="new_grad_applicant_career"></a>

#### `new_grad_applicant_career`

경력사항

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `applicant_number` | 접수번호 | VARCHAR2(20 CHAR) | N | PK |  |
| 2 | `recruitment_id` | 채용 시즌 | VARCHAR2(20 CHAR) | N | PK, FK | → new_grad_recruitment.recruitment_id(3.1) |
| 3 | `sequence_number` | 순번(파일의 "경력입력순서") | NUMBER(10,0) | N | PK |  |
| 4 | `created_at` | 등록일 | TIMESTAMP | N |  | 이 줄을 넣은 때(올린 때) |
| 5 | `created_by` | 등록아이디 | VARCHAR2(30 CHAR) | N |  | 이 줄을 넣은 관리자(올린 사람)의 사번. 시스템이 넣으면 SYSTEM |
| 6 | `is_deleted` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값) |
| 7 | `updated_at` | 수정일 | TIMESTAMP | N |  | 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |
| 8 | `updated_by` | 수정아이디 | VARCHAR2(30 CHAR) | N |  | 마지막으로 고친 관리자의 사번. 처음 넣을 때는 등록아이디와 같다. 시스템이 고치면 SYSTEM |
| 9 | `career_detail` | 경력상세설명 | CLOB | Y |  |  |
| 10 | `company_name` | 근무처 | VARCHAR2(100 CHAR) | Y |  |  |
| 11 | `department` | 부서명 | VARCHAR2(100 CHAR) | Y |  |  |
| 12 | `is_employed` | 재직여부 Y · N | VARCHAR2(1 CHAR) | Y |  |  |
| 13 | `is_intern` | 인턴여부 Y · N | VARCHAR2(1 CHAR) | Y |  |  |
| 14 | `job_duty` | 직무 | VARCHAR2(100 CHAR) | Y |  |  |
| 15 | `join_year_month` | 입사년월 'YYYYMM' | VARCHAR2(6 CHAR) | Y |  |  |
| 16 | `leave_year_month` | 퇴직년월 'YYYYMM' | VARCHAR2(6 CHAR) | Y |  | 재직 중이면 NULL |
| 17 | `location` | 소재지 | VARCHAR2(100 CHAR) | Y |  |  |
| 18 | `position` | 직위 | VARCHAR2(50 CHAR) | Y |  |  |

- 기본 키: (`applicant_number`, `recruitment_id`, `sequence_number`)
- FK `new_grad_applicant_career_recruitment_id_foreign_key`: (recruitment_id) → `new_grad_recruitment`(recruitment_id)
- 인덱스 `new_grad_applicant_career_created_at_index`: (recruitment_id, created_at)
- CHECK `new_grad_applicant_career_check_1`: `(is_deleted IN ('Y', 'N'))`
- CHECK `new_grad_applicant_career_check_2`: `(is_employed IS NULL OR is_employed IN ('Y', 'N'))`
- CHECK `new_grad_applicant_career_check_3`: `(is_intern IS NULL OR is_intern IN ('Y', 'N'))`

<a id="new_grad_applicant_certificate"></a>

#### `new_grad_applicant_certificate`

어학및자격사항

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `applicant_number` | 접수번호 | VARCHAR2(20 CHAR) | N | PK |  |
| 2 | `recruitment_id` | 채용 시즌 | VARCHAR2(20 CHAR) | N | PK, FK | → new_grad_recruitment.recruitment_id(3.1) |
| 3 | `sequence_number` | 순번(올릴 때 파일의 줄 순서대로 매김) | NUMBER(10,0) | N | PK |  |
| 4 | `created_at` | 등록일 | TIMESTAMP | N |  | 이 줄을 넣은 때(올린 때) |
| 5 | `created_by` | 등록아이디 | VARCHAR2(30 CHAR) | N |  | 이 줄을 넣은 관리자(올린 사람)의 사번. 시스템이 넣으면 SYSTEM |
| 6 | `is_deleted` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값) |
| 7 | `updated_at` | 수정일 | TIMESTAMP | N |  | 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |
| 8 | `updated_by` | 수정아이디 | VARCHAR2(30 CHAR) | N |  | 마지막으로 고친 관리자의 사번. 처음 넣을 때는 등록아이디와 같다. 시스템이 고치면 SYSTEM |
| 9 | `acquired_at` | 취득일자 | TIMESTAMP | Y |  |  |
| 10 | `category` | GBN(어학 · 자격증 구분으로 본다. 확인 필요) | VARCHAR2(20 CHAR) | Y |  |  |
| 11 | `certificate_grade` | 자격등급 | VARCHAR2(30 CHAR) | Y |  |  |
| 12 | `certificate_name` | 자격종류 | VARCHAR2(100 CHAR) | Y |  |  |
| 13 | `certificate_number` | 취득번호 | VARCHAR2(50 CHAR) | Y |  |  |
| 14 | `maximum_score` | 자격만점 | NUMBER(6,1) | Y |  |  |
| 15 | `score` | 자격취득점수 | NUMBER(6,1) | Y |  |  |
| 16 | `test_location` | 응시장소 | VARCHAR2(100 CHAR) | Y |  |  |

- 기본 키: (`applicant_number`, `recruitment_id`, `sequence_number`)
- FK `new_grad_applicant_certificate_recruitment_id_foreign_key`: (recruitment_id) → `new_grad_recruitment`(recruitment_id)
- 인덱스 `new_grad_applicant_certificate_created_at_index`: (recruitment_id, created_at)
- CHECK `new_grad_applicant_certificate_check_1`: `(is_deleted IN ('Y', 'N'))`

<a id="new_grad_applicant_course"></a>

#### `new_grad_applicant_course`

입력과목

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `applicant_number` | 접수번호 | VARCHAR2(20 CHAR) | N | PK |  |
| 2 | `recruitment_id` | 채용 시즌 | VARCHAR2(20 CHAR) | N | PK, FK | → new_grad_recruitment.recruitment_id(3.1) |
| 3 | `sequence_number` | 순번(올릴 때 파일의 줄 순서대로 매김) | NUMBER(10,0) | N | PK |  |
| 4 | `created_at` | 등록일 | TIMESTAMP | N |  | 이 줄을 넣은 때(올린 때) |
| 5 | `created_by` | 등록아이디 | VARCHAR2(30 CHAR) | N |  | 이 줄을 넣은 관리자(올린 사람)의 사번. 시스템이 넣으면 SYSTEM |
| 6 | `is_deleted` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값) |
| 7 | `updated_at` | 수정일 | TIMESTAMP | N |  | 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |
| 8 | `updated_by` | 수정아이디 | VARCHAR2(30 CHAR) | N |  | 마지막으로 고친 관리자의 사번. 처음 넣을 때는 등록아이디와 같다. 시스템이 고치면 SYSTEM |
| 9 | `course_name` | 전공과목명 | VARCHAR2(100 CHAR) | Y |  |  |
| 10 | `course_type` | 구분(전공필수 · 전공선택 등) | VARCHAR2(20 CHAR) | Y |  |  |
| 11 | `course_year` | 수강년도 | NUMBER(4) | Y |  |  |
| 12 | `credit` | 취득학점(이수학점, 예 3) | NUMBER(3,1) | Y |  |  |
| 13 | `grade` | 취득학점_1(성적, 예 A+) | VARCHAR2(5 CHAR) | Y |  |  |
| 14 | `grade_year` | 학년 | NUMBER(2) | Y |  |  |
| 15 | `major_field` | 전공계열 | VARCHAR2(50 CHAR) | Y |  |  |
| 16 | `major_name` | 전공 | VARCHAR2(100 CHAR) | Y |  |  |
| 17 | `remark` | 비고 | VARCHAR2(200 CHAR) | Y |  |  |
| 18 | `school_name` | 학교 | VARCHAR2(100 CHAR) | Y |  |  |
| 19 | `semester` | 학기 | VARCHAR2(10 CHAR) | Y |  |  |

- 기본 키: (`applicant_number`, `recruitment_id`, `sequence_number`)
- FK `new_grad_applicant_course_recruitment_id_foreign_key`: (recruitment_id) → `new_grad_recruitment`(recruitment_id)
- 인덱스 `new_grad_applicant_course_created_at_index`: (recruitment_id, created_at)
- CHECK `new_grad_applicant_course_check_1`: `(is_deleted IN ('Y', 'N'))`

<a id="new_grad_applicant_education"></a>

#### `new_grad_applicant_education`

학력사항

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `applicant_number` | 접수번호 | VARCHAR2(20 CHAR) | N | PK |  |
| 2 | `recruitment_id` | 채용 시즌 | VARCHAR2(20 CHAR) | N | PK, FK | → new_grad_recruitment.recruitment_id(3.1) |
| 3 | `sequence_number` | 순번(파일의 "순서") | NUMBER(10,0) | N | PK |  |
| 4 | `created_at` | 등록일 | TIMESTAMP | N |  | 이 줄을 넣은 때(올린 때) |
| 5 | `created_by` | 등록아이디 | VARCHAR2(30 CHAR) | N |  | 이 줄을 넣은 관리자(올린 사람)의 사번. 시스템이 넣으면 SYSTEM |
| 6 | `is_deleted` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값) |
| 7 | `updated_at` | 수정일 | TIMESTAMP | N |  | 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |
| 8 | `updated_by` | 수정아이디 | VARCHAR2(30 CHAR) | N |  | 마지막으로 고친 관리자의 사번. 처음 넣을 때는 등록아이디와 같다. 시스템이 고치면 SYSTEM |
| 9 | `academic_note` | 학업과정중특기사항 | CLOB | Y |  |  |
| 10 | `admission_year_month` | 입학년월 'YYYYMM' | VARCHAR2(6 CHAR) | Y |  |  |
| 11 | `advisor` | 지도교수 | VARCHAR2(50 CHAR) | Y |  |  |
| 12 | `college_name` | 단과대학 | VARCHAR2(100 CHAR) | Y |  |  |
| 13 | `education_level` | 학력 | VARCHAR2(30 CHAR) | Y |  |  |
| 14 | `grade_point_converted` | 환산학점 | NUMBER(5,2) | Y |  |  |
| 15 | `grade_point_earned` | 취득학점 | NUMBER(3,2) | Y |  |  |
| 16 | `grade_point_maximum` | 만점학점 | NUMBER(3,2) | Y |  |  |
| 17 | `graduate_detail_major` | 석사이상세부전공 | VARCHAR2(100 CHAR) | Y |  |  |
| 18 | `graduate_thesis_title` | 석사이상논문명 | VARCHAR2(300 CHAR) | Y |  |  |
| 19 | `graduation_status` | 졸업여부 | VARCHAR2(20 CHAR) | Y |  |  |
| 20 | `graduation_year_month` | 졸업년월 'YYYYMM' | VARCHAR2(6 CHAR) | Y |  |  |
| 21 | `is_apply_education` | 지원학력여부 Y · N | VARCHAR2(1 CHAR) | Y |  |  |
| 22 | `major_field` | 전공계열 | VARCHAR2(50 CHAR) | Y |  |  |
| 23 | `major_name` | 전공명 | VARCHAR2(100 CHAR) | Y |  |  |
| 24 | `school_code` | 학교코드 | VARCHAR2(20 CHAR) | Y |  |  |
| 25 | `school_name` | 학교명 | VARCHAR2(100 CHAR) | Y |  |  |
| 26 | `school_region` | 학교지역 | VARCHAR2(50 CHAR) | Y |  |  |
| 27 | `school_region_code` | 학교지역코드 | VARCHAR2(20 CHAR) | Y |  |  |

- 기본 키: (`applicant_number`, `recruitment_id`, `sequence_number`)
- FK `new_grad_applicant_education_recruitment_id_foreign_key`: (recruitment_id) → `new_grad_recruitment`(recruitment_id)
- 인덱스 `new_grad_applicant_education_created_at_index`: (recruitment_id, created_at)
- CHECK `new_grad_applicant_education_check_1`: `(is_deleted IN ('Y', 'N'))`
- CHECK `new_grad_applicant_education_check_2`: `(is_apply_education IS NULL OR is_apply_education IN ('Y', 'N'))`

<a id="new_grad_applicant_essay"></a>

#### `new_grad_applicant_essay`

에세이

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `applicant_number` | 접수번호 | VARCHAR2(20 CHAR) | N | PK |  |
| 2 | `recruitment_id` | 채용 시즌 | VARCHAR2(20 CHAR) | N | PK, FK | → new_grad_recruitment.recruitment_id(3.1) |
| 3 | `created_at` | 등록일 | TIMESTAMP | N |  | 이 줄을 넣은 때(올린 때) |
| 4 | `created_by` | 등록아이디 | VARCHAR2(30 CHAR) | N |  | 이 줄을 넣은 관리자(올린 사람)의 사번. 시스템이 넣으면 SYSTEM |
| 5 | `is_deleted` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값) |
| 6 | `updated_at` | 수정일 | TIMESTAMP | N |  | 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |
| 7 | `updated_by` | 수정아이디 | VARCHAR2(30 CHAR) | N |  | 마지막으로 고친 관리자의 사번. 처음 넣을 때는 등록아이디와 같다. 시스템이 고치면 SYSTEM |
| 8 | `essay_1` | 에세이1 | CLOB | Y |  |  |
| 9 | `essay_2` | 에세이2 | CLOB | Y |  |  |
| 10 | `essay_3` | 에세이3 | CLOB | Y |  |  |
| 11 | `essay_4` | 에세이4 | CLOB | Y |  |  |
| 12 | `essay_topic_1` | 에세이주제1 | VARCHAR2(500 CHAR) | Y |  |  |
| 13 | `essay_topic_2` | 에세이주제2 | VARCHAR2(500 CHAR) | Y |  |  |
| 14 | `essay_topic_3` | 에세이주제3 | VARCHAR2(500 CHAR) | Y |  |  |
| 15 | `essay_topic_4` | 에세이주제4 | VARCHAR2(500 CHAR) | Y |  |  |
| 16 | `rw` | RW(뜻 확인 필요) | VARCHAR2(50 CHAR) | Y |  |  |

- 기본 키: (`applicant_number`, `recruitment_id`)
- FK `new_grad_applicant_essay_recruitment_id_foreign_key`: (recruitment_id) → `new_grad_recruitment`(recruitment_id)
- 인덱스 `new_grad_applicant_essay_created_at_index`: (recruitment_id, created_at)
- CHECK `new_grad_applicant_essay_check_1`: `(is_deleted IN ('Y', 'N'))`

<a id="new_grad_applicant_schedule"></a>

#### `new_grad_applicant_schedule`

지원자 일정

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `applicant_number` | 접수번호 | VARCHAR2(20 CHAR) | N | PK | 같은 시즌 · 같은 면접 종류 안에서 겹치지 않는다(지원자는 면접 종류마다 한 조) |
| 2 | `interview_kind_code` | 면접 종류 코드 PERSONALITY(인성 면접) · JOB(직무 면접) | VARCHAR2(30 CHAR) | N | PK, UK | 코드 그룹 NEW_GRAD_INTERVIEW_KIND(codes.md 2.5). 파일 안의 열이 아니라 파일을 넣은 칸이 정한다(2026-12-03 결정) |
| 3 | `recruitment_id` | 채용 시즌 | VARCHAR2(20 CHAR) | N | PK, FK, UK | → new_grad_recruitment.recruitment_id(new-grad-db.md 3.1) |
| 4 | `created_at` | 등록일 | TIMESTAMP | N |  | 넣은 때 |
| 5 | `created_by` | 등록아이디 | VARCHAR2(30 CHAR) | N |  | 넣은 관리자의 사번. 시스템이 넣으면 SYSTEM |
| 6 | `is_deleted` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값) |
| 7 | `updated_at` | 수정일 | TIMESTAMP | N |  | 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |
| 8 | `updated_by` | 수정아이디 | VARCHAR2(30 CHAR) | N |  | 마지막으로 고친 관리자의 사번. 처음 넣을 때는 등록아이디와 같다. 시스템이 고치면 SYSTEM |
| 9 | `file_applicant_name` | 파일에 적힌 이름 | VARCHAR2(50 CHAR) | Y |  | 신입 지원자 표에 그 접수번호가 없을 때만 화면 · 내려받는 엑셀에 쓴다. 조 고치기로 넣은 지원자는 NULL |
| 10 | `group_code` | 평가위원조 코드 | VARCHAR2(30 CHAR) | N | UK |  |
| 11 | `interview_order` | 조 안의 순번(1부터) | NUMBER(5) | N | UK | 파일의 "평가조"로 본다 (확인 필요) |
| 12 | `time_slot` | 시각 | VARCHAR2(10 CHAR) | Y |  | 파일의 글자 "오전" · "오후"를 그대로 저장한다(2026-12-04 사용자 결정). 다른 글자면 파일을 거절한다(400 TIME_SLOT_INVALID (임시)). 빈 칸은 NULL. 화면에는 내지 않고 엑셀로 돌려줄 때 그대로 쓴다 |

- 기본 키: (`applicant_number`, `interview_kind_code`, `recruitment_id`)
- FK `new_grad_applicant_schedule_recruitment_id_foreign_key`: (recruitment_id) → `new_grad_recruitment`(recruitment_id)
- 유니크 `new_grad_applicant_schedule_unique_1`: (recruitment_id, interview_kind_code, group_code, interview_order)
- CHECK `new_grad_applicant_schedule_check_1`: `(is_deleted IN ('Y', 'N'))`
- CHECK `new_grad_applicant_schedule_check_2`: `(interview_kind_code IN ('PERSONALITY', 'JOB'))`
- CHECK `new_grad_applicant_schedule_check_3`: `(time_slot IS NULL OR time_slot IN ('오전', '오후'))`

<a id="new_grad_interviewer_group"></a>

#### `new_grad_interviewer_group`

평가위원조

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `group_code` | 평가위원조 코드 | VARCHAR2(30 CHAR) | N | PK | 같은 시즌 · 같은 면접 종류 안에서 겹치지 않는다(인성 A1과 직무 A1은 다른 조) |
| 2 | `interview_kind_code` | 면접 종류 코드 PERSONALITY(인성 면접) · JOB(직무 면접) | VARCHAR2(30 CHAR) | N | PK | 코드 그룹 NEW_GRAD_INTERVIEW_KIND(codes.md 2.5). 파일 안의 열이 아니라 파일을 넣은 칸이 정한다(2026-12-03 결정) |
| 3 | `recruitment_id` | 채용 시즌 | VARCHAR2(20 CHAR) | N | PK, FK | → new_grad_recruitment.recruitment_id(new-grad-db.md 3.1) |
| 4 | `created_at` | 등록일 | TIMESTAMP | N |  | 넣은 때 |
| 5 | `created_by` | 등록아이디 | VARCHAR2(30 CHAR) | N |  | 넣은 관리자의 사번. 시스템이 넣으면 SYSTEM |
| 6 | `is_deleted` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값) |
| 7 | `updated_at` | 수정일 | TIMESTAMP | N |  | 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |
| 8 | `updated_by` | 수정아이디 | VARCHAR2(30 CHAR) | N |  | 마지막으로 고친 관리자의 사번. 처음 넣을 때는 등록아이디와 같다. 시스템이 고치면 SYSTEM |
| 9 | `interview_at` | 면접일(그날 00:00) | TIMESTAMP | Y |  | 지원자 일정 파일의 면접일자에서 정한다. 면접위원 파일만 들어와 아직 모르면 NULL |

- 기본 키: (`group_code`, `interview_kind_code`, `recruitment_id`)
- FK `new_grad_interviewer_group_recruitment_id_foreign_key`: (recruitment_id) → `new_grad_recruitment`(recruitment_id)
- CHECK `new_grad_interviewer_group_check_1`: `(is_deleted IN ('Y', 'N'))`
- CHECK `new_grad_interviewer_group_check_2`: `(interview_kind_code IN ('PERSONALITY', 'JOB'))`

<a id="new_grad_interviewer_schedule"></a>

#### `new_grad_interviewer_schedule`

면접위원 일정

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `employee_number` | 사번 | VARCHAR2(30 CHAR) | N | PK | → 사내 유저 표(외래 키 없음) |
| 2 | `group_code` | 평가위원조 코드 | VARCHAR2(30 CHAR) | N | PK |  |
| 3 | `interview_kind_code` | 면접 종류 코드 PERSONALITY(인성 면접) · JOB(직무 면접) | VARCHAR2(30 CHAR) | N | PK | 코드 그룹 NEW_GRAD_INTERVIEW_KIND(codes.md 2.5). 파일 안의 열이 아니라 파일을 넣은 칸이 정한다(2026-12-03 결정) |
| 4 | `recruitment_id` | 채용 시즌 | VARCHAR2(20 CHAR) | N | PK, FK | → new_grad_recruitment.recruitment_id(new-grad-db.md 3.1) |
| 5 | `created_at` | 등록일 | TIMESTAMP | N |  | 넣은 때 |
| 6 | `created_by` | 등록아이디 | VARCHAR2(30 CHAR) | N |  | 넣은 관리자의 사번. 시스템이 넣으면 SYSTEM |
| 7 | `is_deleted` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값) |
| 8 | `updated_at` | 수정일 | TIMESTAMP | N |  | 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |
| 9 | `updated_by` | 수정아이디 | VARCHAR2(30 CHAR) | N |  | 마지막으로 고친 관리자의 사번. 처음 넣을 때는 등록아이디와 같다. 시스템이 고치면 SYSTEM |
| 10 | `knox_id` | 녹스아이디 | VARCHAR2(50 CHAR) | Y |  |  |

- 기본 키: (`employee_number`, `group_code`, `interview_kind_code`, `recruitment_id`)
- FK `new_grad_interviewer_schedule_recruitment_id_foreign_key`: (recruitment_id) → `new_grad_recruitment`(recruitment_id)
- 인덱스 `new_grad_interviewer_schedule_employee_number_index`: (employee_number)
- CHECK `new_grad_interviewer_schedule_check_1`: `(is_deleted IN ('Y', 'N'))`
- CHECK `new_grad_interviewer_schedule_check_2`: `(interview_kind_code IN ('PERSONALITY', 'JOB'))`

<a id="new_grad_recruitment"></a>

#### `new_grad_recruitment`

채용 시즌

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `recruitment_id` | 채용 시즌 ID | VARCHAR2(20 CHAR) | N | PK | NGR + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리(앞을 0으로 채움). 예 NGR2026120400000001. 만들 때 매기고 바꾸지 않는다 |
| 2 | `created_at` | 등록일 | TIMESTAMP | N |  | 만든 때 |
| 3 | `created_by` | 등록아이디 | VARCHAR2(30 CHAR) | N |  | 만든 관리자의 사번 |
| 4 | `is_deleted` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 지금 시즌, Y = 지운 시즌. 만들 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다(지운 시즌은 더 고치지 않는다) |
| 5 | `updated_at` | 수정일 | TIMESTAMP | N |  | 마지막으로 고친 때. 만들 때는 등록일과 같다 |
| 6 | `updated_by` | 수정아이디 | VARCHAR2(30 CHAR) | N |  | 마지막으로 고친 관리자의 사번(마감 · 지우기 · 이 시즌의 올리기 · 조 고치기 · 다시 만들기). 만들 때는 등록아이디와 같다. 자동 마감처럼 시스템이 고치면 SYSTEM |
| 7 | `applicant_type` | 신입 유형 코드 | VARCHAR2(30 CHAR) | N |  | 코드 그룹 APPLICANT_TYPE(codes.md 2.3)의 신입 코드(추가 내용 1 = NEW_GRAD)만 넣는다. 만들 때 꼭 고르고 바꾸지 않는다. 그 시즌 지원자 모두의 유형이다(2026-12-14). DB의 CHECK 는 두지 않고 서버가 코드 그룹에서 확인한다 |
| 8 | `closed_at` | 마감일 | TIMESTAMP | Y |  | 이 시즌 면접 일정의 가장 마지막 면접일 다음 날 00:00. 이때 자동 마감한다. 면접 일정을 올리거나 고칠 때마다 서버가 다시 계산해 고친다. 일정이 없으면 NULL |
| 9 | `recruitment_half` | 반기 H1(상반기) · H2(하반기) | VARCHAR2(2 CHAR) | N |  | 코드 그룹 RECRUITMENT_HALF(codes.md 2.1) |
| 10 | `recruitment_name` | 채용 시즌 이름(예 "2026년 하반기 신입 채용") | VARCHAR2(60 CHAR) | N |  | 지우지 않은 시즌끼리 겹치지 않는다 |
| 11 | `regeneration_requested_at` | 그 예약을 한 때 | TIMESTAMP | Y |  |  |
| 12 | `regeneration_requested_by` | 그 예약을 한 관리자의 사번 | VARCHAR2(30 CHAR) | Y |  |  |
| 13 | `regeneration_scheduled_at` | 예약한 "확인 필요 모두 다시 만들기"를 시작할 때 | TIMESTAMP | Y |  | 예약이 없으면 NULL |
| 14 | `status` | 상태 READY(준비 중) · OPEN(진행 중) · CLOSED(마감) | VARCHAR2(20 CHAR) | N |  | 코드 그룹 RECRUITMENT_STATUS(codes.md 2.2). 만들 때 READY, 지원자 파일을 처음 올리면 OPEN |
| 15 | `recruitment_year` | 연도(2000 ~ 2100) | NUMBER(4) | N |  |  |

- 기본 키: (`recruitment_id`)
- 인덱스 `new_grad_recruitment_status_closed_at_index`: (status, closed_at)
- 유니크 인덱스 `new_grad_recruitment_recruitment_name_unique`: (CASE WHEN is_deleted = 'N' THEN recruitment_name END)
- CHECK `new_grad_recruitment_check_1`: `(is_deleted IN ('Y', 'N'))`
- CHECK `new_grad_recruitment_check_2`: `(REGEXP_LIKE(recruitment_id, '^NGR[0-9]{16}$'))`
- CHECK `new_grad_recruitment_check_3`: `(recruitment_year BETWEEN 2000 AND 2100)`
- CHECK `new_grad_recruitment_check_4`: `(recruitment_half IN ('H1', 'H2'))`
- CHECK `new_grad_recruitment_check_5`: `(status IN ('READY', 'OPEN', 'CLOSED'))`
- CHECK `new_grad_recruitment_check_6`: `((regeneration_scheduled_at IS NULL AND regeneration_requested_at IS NULL AND regeneration_requested_by IS NULL) OR (regeneration_scheduled_at IS NOT NULL AND regeneration_requested_at IS NOT NULL AND regeneration_requested_by IS NOT NULL))`

### 5.4 신입 리포트 · 질문

<a id="new_grad_check_point"></a>

#### `new_grad_check_point`

면접 종류별 요약과 확인할 점(질문 유형마다 한 줄)

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `check_point_id` | 확인할 점 ID | VARCHAR2(20 CHAR) | N | PK | NGC + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리(앞을 0으로 채움). 예 NGC2026121400000001 |
| 2 | `created_at` | 등록일 | TIMESTAMP | N |  | 만들기 시작한 때 |
| 3 | `created_by` | 등록아이디 | VARCHAR2(30 CHAR) | N |  | 만들기를 누른 사람의 사번. 저녁 자동 생성은 SYSTEM |
| 4 | `is_deleted` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값) |
| 5 | `updated_at` | 수정일 | TIMESTAMP | N |  | 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |
| 6 | `updated_by` | 수정아이디 | VARCHAR2(30 CHAR) | N |  | 마지막으로 고친 사람의 사번. 처음 넣을 때는 등록아이디와 같다. 다시 시도 · 상태 바꾸기 등 시스템이 고치면 SYSTEM |
| 7 | `content` | 확인할 점의 설명: 무엇을 물어 확인할지 | VARCHAR2(1000 CHAR) | Y |  |  |
| 8 | `kind_report_id` | 어느 면접 종류별 리포트의 칸인가 | VARCHAR2(20 CHAR) | N | FK, UK | → new_grad_interview_kind_report.kind_report_id |
| 9 | `question_type_id` | 어느 질문 유형의 칸인가 | VARCHAR2(20 CHAR) | N | FK, UK | → question_type.question_type_id. 리포트마다 질문 유형 하나에 하나 |
| 10 | `question_type_name` | 만든 때의 질문 유형 이름(화면의 배지) | VARCHAR2(100 CHAR) | N |  |  |
| 11 | `sequence_number` | 리포트 안의 순서(질문 유형의 순서, 1부터) | NUMBER(3) | N | UK |  |
| 12 | `sources` | 요약의 근거가 된 지원자 정보 항목 이름을 쉼표로 이은 것 | VARCHAR2(500 CHAR) | Y |  |  |
| 13 | `summary` | 요약: 이 질문 유형과 관계있는, 지원자 정보에 적힌 사실 1 ~ 2문장 | VARCHAR2(1000 CHAR) | N |  |  |
| 14 | `title` | 확인할 점의 제목(면접 중 핵심 검증사항) | VARCHAR2(200 CHAR) | Y |  | 만들지 못했으면 NULL |

- 기본 키: (`check_point_id`)
- FK `new_grad_check_point_kind_report_id_foreign_key`: (kind_report_id) → `new_grad_interview_kind_report`(kind_report_id)
- FK `new_grad_check_point_question_type_id_foreign_key`: (question_type_id) → `question_type`(question_type_id)
- 유니크 `new_grad_check_point_order_unique`: (kind_report_id, sequence_number)
- 유니크 `new_grad_check_point_type_unique`: (kind_report_id, question_type_id)
- 인덱스 `new_grad_check_point_question_type_id_index`: (question_type_id)
- CHECK `new_grad_check_point_check_1`: `(is_deleted IN ('Y', 'N'))`
- CHECK `new_grad_check_point_check_2`: `(REGEXP_LIKE(check_point_id, '^NGC[0-9]{16}$'))`
- CHECK `new_grad_check_point_check_3`: `(sequence_number >= 1)`
- CHECK `new_grad_check_point_check_4`: `((title IS NULL AND content IS NULL) OR (title IS NOT NULL AND content IS NOT NULL))`

<a id="new_grad_interview_kind_report"></a>

#### `new_grad_interview_kind_report`

면접 종류별 리포트(지원자 × 면접 종류마다 요약 + 확인할 점을 한 번 만든 것)

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `kind_report_id` | 면접 종류별 리포트 ID | VARCHAR2(20 CHAR) | N | PK | NGK + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리(앞을 0으로 채움). 예 NGK2026121400000001 |
| 2 | `created_at` | 등록일 | TIMESTAMP | N |  | 만들기 시작한 때 |
| 3 | `created_by` | 등록아이디 | VARCHAR2(30 CHAR) | N |  | 만들기를 누른 사람의 사번. 저녁 자동 생성은 SYSTEM |
| 4 | `is_deleted` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값) |
| 5 | `updated_at` | 수정일 | TIMESTAMP | N |  | 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |
| 6 | `updated_by` | 수정아이디 | VARCHAR2(30 CHAR) | N |  | 마지막으로 고친 사람의 사번. 처음 넣을 때는 등록아이디와 같다. 다시 시도 · 상태 바꾸기 등 시스템이 고치면 SYSTEM |
| 7 | `agent_id` | 면접 종류 | VARCHAR2(20 CHAR) | N | FK | → agent.agent_id. 지원자 × 면접 종류마다 따로 만든다 |
| 8 | `ai_model_name` | 만들 때 쓴 AI 모델 이름 | VARCHAR2(100 CHAR) | Y |  | 시작하기 전에 실패했으면 NULL |
| 9 | `applicant_number` | 접수번호 | VARCHAR2(20 CHAR) | N |  | 신입 지원자 표와 (시즌, 접수번호) 글자로 잇는다(외래 키 없음) |
| 10 | `attempt_count` | 이 한 번 만들기에 시도한 횟수 | NUMBER(2) | N |  | 시작할 때 1, 다시 시도할 때마다 1씩 는다 |
| 11 | `creation_cause` | 만든 까닭 | VARCHAR2(30 CHAR) | N |  | FIRST(처음) · APPLICANT_INFO_CHANGED(지원자 정보가 바뀜) · MANUAL(사람이 다시 만들기를 누름) |
| 12 | `is_current` | 지금 쓰는 줄인가 | VARCHAR2(1 CHAR) | N |  | 다 만든 줄만 Y 가 될 수 있다. (시즌, 접수번호, 에이전트)마다 하나 |
| 13 | `failure_reason` | 실패 까닭 | VARCHAR2(1000 CHAR) | Y |  | 다시 시도 기다림 · 실패면 마지막 오류 |
| 14 | `generated_at` | 다 만든 때 | TIMESTAMP | Y |  | 결과가 나오면 채운다 |
| 15 | `generation_status` | 상태 | VARCHAR2(20 CHAR) | N |  | RUNNING(만드는 중) · RETRY(다시 시도 기다림) · SUCCEEDED(만들어짐) · FAILED(실패). 요약과 확인할 점이 모두 끝나야 SUCCEEDED |
| 16 | `last_attempted_at` | 마지막으로 시도를 시작한 때 | TIMESTAMP | N |  |  |
| 17 | `needs_regeneration` | 다시 만들 것인가(지원자 정보가 바뀜) | VARCHAR2(1 CHAR) | N |  |  |
| 18 | `next_attempt_at` | 다음에 다시 시도할 때 | TIMESTAMP | Y |  | 다시 시도 기다림(RETRY)일 때만 채운다 |
| 19 | `pre_interview_report_id` | 만들 때 쓴 사전 리포트(공통 부분) | VARCHAR2(20 CHAR) | Y | FK | → new_grad_pre_interview_report.pre_interview_report_id. 없었거나 실패했으면 NULL |
| 20 | `prompt_version` | 지시문 판 | VARCHAR2(30 CHAR) | Y |  | 만들 때 쓴 지시문 판(서버가 정한 글자, 예 kind-report-v1). 시작하기 전에 실패했으면 NULL |
| 21 | `recruitment_id` | 채용 시즌 | VARCHAR2(20 CHAR) | N | FK | → new_grad_recruitment.recruitment_id |

- 기본 키: (`kind_report_id`)
- FK `new_grad_interview_kind_report_recruitment_id_foreign_key`: (recruitment_id) → `new_grad_recruitment`(recruitment_id)
- FK `new_grad_interview_kind_report_agent_id_foreign_key`: (agent_id) → `agent`(agent_id)
- FK `new_grad_interview_kind_report_pre_interview_report_id_foreign_key`: (pre_interview_report_id) → `new_grad_pre_interview_report`(pre_interview_report_id)
- 인덱스 `new_grad_interview_kind_report_recruitment_id_applicant_number_index`: (recruitment_id, applicant_number)
- 인덱스 `new_grad_interview_kind_report_agent_id_index`: (agent_id)
- 인덱스 `new_grad_interview_kind_report_pre_interview_report_id_index`: (pre_interview_report_id)
- 인덱스 `new_grad_interview_kind_report_generation_status_next_attempt_at_index`: (generation_status, next_attempt_at)
- 유니크 인덱스 `new_grad_interview_kind_report_current_unique`: (CASE WHEN is_current = 'Y' AND is_deleted = 'N' THEN recruitment_id END, CASE WHEN is_current = 'Y' AND is_deleted = 'N' THEN applicant_number END, CASE WHEN is_current = 'Y' AND is_deleted = 'N' THEN agent_id END)
- CHECK `new_grad_interview_kind_report_check_1`: `(is_deleted IN ('Y', 'N'))`
- CHECK `new_grad_interview_kind_report_check_2`: `(REGEXP_LIKE(kind_report_id, '^NGK[0-9]{16}$'))`
- CHECK `new_grad_interview_kind_report_check_3`: `(generation_status IN ('RUNNING', 'RETRY', 'SUCCEEDED', 'FAILED'))`
- CHECK `new_grad_interview_kind_report_check_4`: `((generation_status = 'RETRY' AND next_attempt_at IS NOT NULL) OR (generation_status <> 'RETRY' AND next_attempt_at IS NULL))`
- CHECK `new_grad_interview_kind_report_check_5`: `(is_current = 'N' OR generation_status = 'SUCCEEDED')`
- CHECK `new_grad_interview_kind_report_check_6`: `(attempt_count >= 1)`
- CHECK `new_grad_interview_kind_report_check_7`: `(creation_cause IN ('FIRST', 'APPLICANT_INFO_CHANGED', 'MANUAL'))`
- CHECK `new_grad_interview_kind_report_check_9`: `(is_current IN ('Y', 'N'))`
- CHECK `new_grad_interview_kind_report_check_10`: `(needs_regeneration IN ('Y', 'N'))`

<a id="new_grad_pre_interview_report"></a>

#### `new_grad_pre_interview_report`

사전 리포트

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `pre_interview_report_id` | 사전 리포트 ID | VARCHAR2(20 CHAR) | N | PK | NGP + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리(앞을 0으로 채움). 예 NGP2026120400000001. 만들 때 매기고 바꾸지 않는다 |
| 2 | `created_at` | 등록일 | TIMESTAMP | N |  | 만들기 시작한 때 |
| 3 | `created_by` | 등록아이디 | VARCHAR2(30 CHAR) | N |  | 만들기를 누른 사람의 사번. 저녁 자동 생성은 SYSTEM |
| 4 | `is_deleted` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값) |
| 5 | `updated_at` | 수정일 | TIMESTAMP | N |  | 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |
| 6 | `updated_by` | 수정아이디 | VARCHAR2(30 CHAR) | N |  | 마지막으로 고친 사람의 사번. 처음 넣을 때는 등록아이디와 같다. 다시 시도 · 상태 바꾸기 등 시스템이 고치면 SYSTEM |
| 7 | `ai_model_name` | 만들 때 쓴 AI 모델 이름 | VARCHAR2(100 CHAR) | Y |  | 시작하기 전에 실패했으면 NULL |
| 8 | `applicant_number` | 접수번호 | VARCHAR2(20 CHAR) | N |  | 신입 지원자 표와 (시즌, 접수번호) 글자로 잇는다(외래 키 없음, 2.3의 1번) |
| 9 | `attempt_count` | 이 한 번 만들기에 시도한 횟수 | NUMBER(2) | N |  | 시작할 때 1, 다시 시도할 때마다 1씩 는다(2.1). 최대는 서버 설정(임시 3번) |
| 10 | `content` | 사전 리포트 전체(JSON 하나) | CLOB | Y |  | 모양은 ../20261201/ 3.27과 같다. 다 만들기 전 · 실패는 NULL |
| 11 | `creation_cause` | 만든 까닭 | VARCHAR2(30 CHAR) | N |  | FIRST(처음) · APPLICANT_INFO_CHANGED(지원자 정보가 바뀜) · MANUAL(사람이 다시 만들기를 누름) |
| 12 | `is_current` | 지금 쓰는 줄인가 | VARCHAR2(1 CHAR) | N |  | 다 만든 줄만 Y 가 될 수 있다(2.2의 1번) |
| 13 | `failure_reason` | 실패 까닭 | VARCHAR2(1000 CHAR) | Y |  | 다시 시도 기다림 · 실패면 마지막 오류. 질문 묶음은 개수 부족의 까닭도 적는다 |
| 14 | `generated_at` | 다 만든 때 | TIMESTAMP | Y |  | 결과가 나오면 채운다 |
| 15 | `generation_status` | 상태 | VARCHAR2(20 CHAR) | N |  | RUNNING(만드는 중) · RETRY(다시 시도 기다림) · SUCCEEDED(만들어짐) · FAILED(실패) |
| 16 | `last_attempted_at` | 마지막으로 시도를 시작한 때 | TIMESTAMP | N |  | 처음에는 등록일과 같다. 만드는 중이 오래 끝나지 않는 줄을 찾는 데 쓴다 |
| 17 | `needs_regeneration` | 다시 만들 것인가(2.3의 2번) | VARCHAR2(1 CHAR) | N |  |  |
| 18 | `next_attempt_at` | 다음에 다시 시도할 때 | TIMESTAMP | Y |  | 다시 시도 기다림(RETRY)일 때만 채운다 |
| 19 | `prompt_version` | 지시문 판 | VARCHAR2(30 CHAR) | Y |  | 만들 때 쓴 지시문 판(서버가 정한 글자, 예 common-report-v1. 2026-12-15). 시작하기 전에 실패했으면 NULL. 그 전에 만든 줄은 NULL |
| 20 | `recruitment_id` | 채용 시즌 | VARCHAR2(20 CHAR) | N | FK | → new_grad_recruitment.recruitment_id(new-grad-db.md 3.1) |

- 기본 키: (`pre_interview_report_id`)
- FK `new_grad_pre_interview_report_recruitment_id_foreign_key`: (recruitment_id) → `new_grad_recruitment`(recruitment_id)
- 인덱스 `new_grad_pre_interview_report_recruitment_id_applicant_number_index`: (recruitment_id, applicant_number)
- 인덱스 `new_grad_pre_interview_report_generation_status_next_attempt_at_index`: (generation_status, next_attempt_at)
- 유니크 인덱스 `new_grad_pre_interview_report_current_unique`: (CASE WHEN is_current = 'Y' AND is_deleted = 'N' THEN recruitment_id END, CASE WHEN is_current = 'Y' AND is_deleted = 'N' THEN applicant_number END)
- CHECK `new_grad_pre_interview_report_check_1`: `(is_deleted IN ('Y', 'N'))`
- CHECK `new_grad_pre_interview_report_check_2`: `(REGEXP_LIKE(pre_interview_report_id, '^NGP[0-9]{16}$'))`
- CHECK `new_grad_pre_interview_report_check_3`: `(generation_status IN ('RUNNING', 'RETRY', 'SUCCEEDED', 'FAILED'))`
- CHECK `new_grad_pre_interview_report_check_4`: `((generation_status = 'RETRY' AND next_attempt_at IS NOT NULL) OR (generation_status <> 'RETRY' AND next_attempt_at IS NULL))`
- CHECK `new_grad_pre_interview_report_check_5`: `(is_current = 'N' OR generation_status = 'SUCCEEDED')`
- CHECK `new_grad_pre_interview_report_check_6`: `(attempt_count >= 1)`
- CHECK `new_grad_pre_interview_report_check_7`: `(creation_cause IN ('FIRST', 'APPLICANT_INFO_CHANGED', 'MANUAL'))`
- CHECK `new_grad_pre_interview_report_check_9`: `(is_current IN ('Y', 'N'))`
- CHECK `new_grad_pre_interview_report_check_10`: `(needs_regeneration IN ('Y', 'N'))`

<a id="new_grad_question"></a>

#### `new_grad_question`

면접 질문

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `question_id` | 질문 ID | VARCHAR2(20 CHAR) | N | PK | NGI + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리(앞을 0으로 채움). 예 NGI2026120400000001. 만들 때 매기고 바꾸지 않는다 |
| 2 | `created_at` | 등록일 | TIMESTAMP | N |  | 만들기 시작한 때 |
| 3 | `created_by` | 등록아이디 | VARCHAR2(30 CHAR) | N |  | 만들기를 누른 사람의 사번. 저녁 자동 생성은 SYSTEM |
| 4 | `is_deleted` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값) |
| 5 | `updated_at` | 수정일 | TIMESTAMP | N |  | 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |
| 6 | `updated_by` | 수정아이디 | VARCHAR2(30 CHAR) | N |  | 마지막으로 고친 사람의 사번. 처음 넣을 때는 등록아이디와 같다. 다시 시도 · 상태 바꾸기 등 시스템이 고치면 SYSTEM |
| 7 | `check_point_id` | 바탕 확인할 점 | VARCHAR2(20 CHAR) | Y | FK | → new_grad_check_point.check_point_id. 확인할 점에서 만든 준비된 질문만 채운다 |
| 8 | `copied_from_question_id` | 고른 질문만 다시 만들 때 바탕 묶음에서 그대로 옮겨 적은 줄이면 그 줄 | VARCHAR2(20 CHAR) | Y | FK | → new_grad_question.question_id. NULL = 이 묶음에서 AI가 만든 줄 |
| 9 | `default_question_id` | 페르소나 묶음의 줄이면 짝인 기본 묶음의 줄 | VARCHAR2(20 CHAR) | Y | FK | → new_grad_question.question_id(2026-12-15). 순서 · 유형 · 확인할 점은 그 줄과 같고 글만 다르다. 그 밖에는 NULL |
| 10 | `evaluation_guide` | 평가 가이드 | VARCHAR2(400 CHAR) | Y |  | 답을 볼 기준을 줄바꿈으로 잇는다(0 ~ 4줄). 확인할 점에서 만든 준비된 질문만(2026-12-15) |
| 11 | `expected_answer_types` | 예상 답변 유형 | VARCHAR2(400 CHAR) | Y |  | AI가 쓴 줄들을 줄바꿈으로 잇는다(0 ~ 4줄). 확인할 점에서 만든 준비된 질문만(2026-12-15) |
| 12 | `is_fallback` | 대체 질문인가(AI가 못 만들어 질문 유형의 대체 질문을 넣음) | VARCHAR2(1 CHAR) | N |  |  |
| 13 | `first_question_score` | 첫 질문 지수 0 ~ 100 | NUMBER(3) | Y |  | 면접의 첫 질문으로 얼마나 알맞은가(AI가 매김). 확인할 점에서 만든 준비된 질문만, 그 밖에는 NULL(2026-12-15. v9 목업의 질문 상세) |
| 14 | `generated_question_set_id` | 이 줄을 AI가 실제로 만든 묶음 | VARCHAR2(20 CHAR) | N | FK | → new_grad_question_set.question_set_id(2026-12-15). 옮겨 적지 않은 줄은 자기 묶음, 옮겨 적은 줄은 바탕 줄의 값. 페르소나 묶음의 줄은 그 페르소나 묶음 |
| 15 | `parent_question_id` | 예상 꼬리 질문이면 위 질문 | VARCHAR2(20 CHAR) | Y | FK | → new_grad_question.question_id. 준비된 질문은 NULL |
| 16 | `question_set_id` | 어느 묶음의 질문인가 | VARCHAR2(20 CHAR) | N | FK | → new_grad_question_set.question_set_id |
| 17 | `question_text` | 질문 글 | VARCHAR2(1000 CHAR) | N |  |  |
| 18 | `question_type_id` | 어느 질문 유형으로 만들었나 | VARCHAR2(20 CHAR) | Y | FK | → question_type.question_type_id(agent-db.md). 예상 꼬리 질문이나 질문 유형 없이 만든 질문은 NULL. 질문 유형을 지워도(지움 표시) 그대로 가리킨다 |
| 19 | `question_type_name` | 만든 때의 질문 유형 이름 | VARCHAR2(100 CHAR) | Y |  | 질문 유형을 고치거나 지워도 남는다 |
| 20 | `question_type_priority` | 만든 때의 질문 유형 우선순위(화면의 "우선순위 n") | NUMBER(10,0) | Y |  | 예상 꼬리 질문이거나 질문 유형 없이 만들었으면 NULL |
| 21 | `referenced_information` | 참고한 지원자 정보 | VARCHAR2(500 CHAR) | Y |  | AI가 본 정보의 이름을 쉼표로 잇는다(예: 학력, 대내외활동) |
| 22 | `sequence_number` | 순서 | NUMBER(3) | N |  | 준비된 질문은 묶음 안, 예상 꼬리 질문은 위 질문 안에서 1부터 |

- 기본 키: (`question_id`)
- FK `new_grad_question_question_set_id_foreign_key`: (question_set_id) → `new_grad_question_set`(question_set_id)
- FK `new_grad_question_parent_question_id_foreign_key`: (parent_question_id) → `new_grad_question`(question_id)
- FK `new_grad_question_copied_from_question_id_foreign_key`: (copied_from_question_id) → `new_grad_question`(question_id)
- FK `new_grad_question_generated_question_set_id_foreign_key`: (generated_question_set_id) → `new_grad_question_set`(question_set_id)
- FK `new_grad_question_default_question_id_foreign_key`: (default_question_id) → `new_grad_question`(question_id)
- FK `new_grad_question_question_type_id_foreign_key`: (question_type_id) → `question_type`(question_type_id)
- FK `new_grad_question_check_point_id_foreign_key`: (check_point_id) → `new_grad_check_point`(check_point_id)
- 인덱스 `new_grad_question_set_index`: (question_set_id, parent_question_id, sequence_number)
- 인덱스 `new_grad_question_parent_question_id_index`: (parent_question_id)
- 인덱스 `new_grad_question_copied_from_question_id_index`: (copied_from_question_id)
- 인덱스 `new_grad_question_default_question_id_index`: (default_question_id)
- 인덱스 `new_grad_question_question_type_id_index`: (question_type_id)
- 인덱스 `new_grad_question_check_point_id_index`: (check_point_id)
- 인덱스 `new_grad_question_generated_question_set_id_index`: (generated_question_set_id)
- 유니크 인덱스 `new_grad_question_order_unique`: (question_set_id, NVL(parent_question_id, '-'), sequence_number)
- CHECK `new_grad_question_check_1`: `(is_deleted IN ('Y', 'N'))`
- CHECK `new_grad_question_check_2`: `(REGEXP_LIKE(question_id, '^NGI[0-9]{16}$'))`
- CHECK `new_grad_question_check_3`: `(is_fallback IN ('Y', 'N'))`
- CHECK `new_grad_question_check_4`: `(sequence_number >= 1)`
- CHECK `new_grad_question_check_5`: `(parent_question_id IS NULL OR parent_question_id <> question_id)`
- CHECK `new_grad_question_check_6`: `(check_point_id IS NULL OR (parent_question_id IS NULL AND is_fallback = 'N'))`
- CHECK `new_grad_question_check_7`: `(first_question_score IS NULL OR (first_question_score BETWEEN 0 AND 100))`
- CHECK `new_grad_question_check_8`: `(default_question_id IS NULL OR default_question_id <> question_id)`
- CHECK `new_grad_question_check_9`: `((copied_from_question_id IS NULL AND generated_question_set_id = question_set_id) OR (copied_from_question_id IS NOT NULL AND generated_question_set_id <> question_set_id))`

<a id="new_grad_question_asked_mark"></a>

#### `new_grad_question_asked_mark`

물었음 표시

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `employee_number` | 사번 | VARCHAR2(30 CHAR) | N | PK | 표시한 면접위원의 사번(사내 유저 표 USERS.EMP_NO, 외래 키 없음). 그 면접의 면접위원만 |
| 2 | `question_id` | 물은 질문(준비된 질문 · 예상 꼬리 질문) | VARCHAR2(20 CHAR) | N | PK, FK | → new_grad_question.question_id |
| 3 | `created_at` | 등록일 | TIMESTAMP | N |  | 만들기 시작한 때 |
| 4 | `created_by` | 등록아이디 | VARCHAR2(30 CHAR) | N |  | 만들기를 누른 사람의 사번. 저녁 자동 생성은 SYSTEM |
| 5 | `is_deleted` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값) |
| 6 | `updated_at` | 수정일 | TIMESTAMP | N |  | 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |
| 7 | `updated_by` | 수정아이디 | VARCHAR2(30 CHAR) | N |  | 마지막으로 고친 사람의 사번. 처음 넣을 때는 등록아이디와 같다. 다시 시도 · 상태 바꾸기 등 시스템이 고치면 SYSTEM |

- 기본 키: (`employee_number`, `question_id`)
- FK `new_grad_question_asked_mark_question_id_foreign_key`: (question_id) → `new_grad_question`(question_id)
- 인덱스 `new_grad_question_asked_mark_employee_number_index`: (employee_number)
- CHECK `new_grad_question_asked_mark_check_1`: `(is_deleted IN ('Y', 'N'))`

<a id="new_grad_question_set"></a>

#### `new_grad_question_set`

질문 묶음

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `question_set_id` | 질문 묶음 ID | VARCHAR2(20 CHAR) | N | PK | NGQ + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리(앞을 0으로 채움). 예 NGQ2026120400000001. 만들 때 매기고 바꾸지 않는다 |
| 2 | `created_at` | 등록일 | TIMESTAMP | N |  | 만들기 시작한 때 |
| 3 | `created_by` | 등록아이디 | VARCHAR2(30 CHAR) | N |  | 만들기를 누른 사람의 사번. 저녁 자동 생성은 SYSTEM |
| 4 | `is_deleted` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값) |
| 5 | `updated_at` | 수정일 | TIMESTAMP | N |  | 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |
| 6 | `updated_by` | 수정아이디 | VARCHAR2(30 CHAR) | N |  | 마지막으로 고친 사람의 사번. 처음 넣을 때는 등록아이디와 같다. 다시 시도 · 상태 바꾸기 등 시스템이 고치면 SYSTEM |
| 7 | `agent_id` | 어느 에이전트(유형 × 면접 종류)로 만든 질문인가 | VARCHAR2(20 CHAR) | N | FK | → agent.agent_id(agent-db.md). 면접 일정과는 agent.interview_kind_code 로 잇는다(2026-12-04 에이전트 설계: 신입에도 새 면접 종류를 더할 수 있어 면접 종류 코드 대신) |
| 8 | `ai_model_name` | 만들 때 쓴 AI 모델 이름 | VARCHAR2(100 CHAR) | Y |  | 시작하기 전에 실패했으면 NULL |
| 9 | `applicant_number` | 접수번호 | VARCHAR2(20 CHAR) | N |  | 신입 지원자 표와 (시즌, 접수번호) 글자로 잇는다(외래 키 없음, 2.3의 1번) |
| 10 | `attempt_count` | 이 한 번 만들기에 시도한 횟수 | NUMBER(2) | N |  | 시작할 때 1, 다시 시도할 때마다 1씩 는다(2.1). 최대는 서버 설정(임시 3번) |
| 11 | `base_question_set_id` | 고른 질문만 다시 만들 때 바탕 묶음 | VARCHAR2(20 CHAR) | Y | FK | → new_grad_question_set.question_set_id. ALL 이면 NULL |
| 12 | `creation_cause` | 만든 까닭 | VARCHAR2(30 CHAR) | N |  | FIRST(처음) · APPLICANT_INFO_CHANGED(지원자 정보가 바뀜) · MANUAL(사람이 다시 만들기를 누름) |
| 13 | `is_current` | 지금 쓰는 줄인가 | VARCHAR2(1 CHAR) | N |  | 다 만든 줄만 Y 가 될 수 있다(2.2의 1번) |
| 14 | `default_question_set_id` | 페르소나 묶음이 말투를 바꾼 기본 묶음 | VARCHAR2(20 CHAR) | Y | FK | → new_grad_question_set.question_set_id(2026-12-15). 페르소나 묶음만 채운다 |
| 15 | `failure_reason` | 실패 까닭 | VARCHAR2(1000 CHAR) | Y |  | 다시 시도 기다림 · 실패면 마지막 오류. 질문 묶음은 개수 부족의 까닭도 적는다 |
| 16 | `generated_at` | 다 만든 때 | TIMESTAMP | Y |  | 결과가 나오면 채운다 |
| 17 | `generation_result` | 상태 · 결과 | VARCHAR2(20 CHAR) | N |  | RUNNING(만드는 중) · RETRY(다시 시도 기다림) · OK(정상) · SHORT(개수 부족) · FALLBACK(대체 질문이 들어감) · FAILED(실패). 코드 그룹 QUESTION_RESULT(codes.md 2.7) |
| 18 | `kind_report_id` | 만들 때 쓴 면접 종류별 리포트 | VARCHAR2(20 CHAR) | Y | FK | → new_grad_interview_kind_report.kind_report_id. 없었거나 실패했으면 NULL |
| 19 | `last_attempted_at` | 마지막으로 시도를 시작한 때 | TIMESTAMP | N |  | 처음에는 등록일과 같다. 만드는 중이 오래 끝나지 않는 줄을 찾는 데 쓴다 |
| 20 | `needs_regeneration` | 다시 만들 것인가(2.3의 2번) | VARCHAR2(1 CHAR) | N |  |  |
| 21 | `next_attempt_at` | 다음에 다시 시도할 때 | TIMESTAMP | Y |  | 다시 시도 기다림(RETRY)일 때만 채운다 |
| 22 | `persona_id` | 만들 때 쓴 페르소나 | VARCHAR2(20 CHAR) | Y | FK | → persona.persona_id(persona-db.md). NULL = 페르소나 없이(2026-12-15 부터 기본 묶음은 늘 NULL). 페르소나 묶음은 반드시 |
| 23 | `pre_interview_report_id` | 만들 때 쓴 사전 리포트 | VARCHAR2(20 CHAR) | Y | FK | → new_grad_pre_interview_report.pre_interview_report_id. 리포트가 실패했으면 NULL |
| 24 | `prompt_version` | 지시문 판 | VARCHAR2(30 CHAR) | Y |  | 만들 때 쓴 지시문 판(서버가 정한 글자. 기본 묶음 questions-v1, 페르소나 묶음 restyle-v1. 2026-12-15). 시작하기 전에 실패했으면 NULL. 그 전에 만든 줄은 NULL |
| 25 | `recruitment_id` | 채용 시즌 | VARCHAR2(20 CHAR) | N | FK | → new_grad_recruitment.recruitment_id(new-grad-db.md 3.1) |
| 26 | `regeneration_scope` | 만든 범위 | VARCHAR2(20 CHAR) | N |  | ALL(전체. 처음 · 저녁 자동 생성도) · SELECTED(고른 질문만, ../20261201/ 3.26의 6번) |
| 27 | `target_question_count` | 목표 질문 수(1~10) | NUMBER(2) | N |  | 만들기 시작할 때 질문 준비의 최대 질문 수를 옮겨 적는다 |

- 기본 키: (`question_set_id`)
- FK `new_grad_question_set_recruitment_id_foreign_key`: (recruitment_id) → `new_grad_recruitment`(recruitment_id)
- FK `new_grad_question_set_pre_interview_report_id_foreign_key`: (pre_interview_report_id) → `new_grad_pre_interview_report`(pre_interview_report_id)
- FK `new_grad_question_set_kind_report_id_foreign_key`: (kind_report_id) → `new_grad_interview_kind_report`(kind_report_id)
- FK `new_grad_question_set_base_question_set_id_foreign_key`: (base_question_set_id) → `new_grad_question_set`(question_set_id)
- FK `new_grad_question_set_default_question_set_id_foreign_key`: (default_question_set_id) → `new_grad_question_set`(question_set_id)
- FK `new_grad_question_set_persona_id_foreign_key`: (persona_id) → `persona`(persona_id)
- FK `new_grad_question_set_agent_id_foreign_key`: (agent_id) → `agent`(agent_id)
- 인덱스 `new_grad_question_set_recruitment_id_agent_id_applicant_number_index`: (recruitment_id, agent_id, applicant_number)
- 인덱스 `new_grad_question_set_agent_id_index`: (agent_id)
- 인덱스 `new_grad_question_set_generation_result_next_attempt_at_index`: (generation_result, next_attempt_at)
- 인덱스 `new_grad_question_set_pre_interview_report_id_index`: (pre_interview_report_id)
- 인덱스 `new_grad_question_set_kind_report_id_index`: (kind_report_id)
- 인덱스 `new_grad_question_set_base_question_set_id_index`: (base_question_set_id)
- 인덱스 `new_grad_question_set_persona_id_index`: (persona_id)
- 인덱스 `new_grad_question_set_default_question_set_id_index`: (default_question_set_id)
- 유니크 인덱스 `new_grad_question_set_current_unique`: (CASE WHEN is_current = 'Y' AND is_deleted = 'N' THEN recruitment_id END, CASE WHEN is_current = 'Y' AND is_deleted = 'N' THEN agent_id END, CASE WHEN is_current = 'Y' AND is_deleted = 'N' THEN applicant_number END, CASE WHEN is_current = 'Y' AND is_deleted = 'N' THEN CASE WHEN default_question_set_id IS NOT NULL THEN persona_id ELSE '-' END END)
- CHECK `new_grad_question_set_check_1`: `(is_deleted IN ('Y', 'N'))`
- CHECK `new_grad_question_set_check_2`: `(REGEXP_LIKE(question_set_id, '^NGQ[0-9]{16}$'))`
- CHECK `new_grad_question_set_check_5`: `(regeneration_scope IN ('ALL', 'SELECTED'))`
- CHECK `new_grad_question_set_check_6`: `((regeneration_scope = 'ALL' AND base_question_set_id IS NULL) OR (regeneration_scope = 'SELECTED' AND base_question_set_id IS NOT NULL))`
- CHECK `new_grad_question_set_check_7`: `(target_question_count BETWEEN 1 AND 10)`
- CHECK `new_grad_question_set_check_8`: `(generation_result IN ('RUNNING', 'RETRY', 'OK', 'SHORT', 'FALLBACK', 'FAILED'))`
- CHECK `new_grad_question_set_check_9`: `((generation_result = 'RETRY' AND next_attempt_at IS NOT NULL) OR (generation_result <> 'RETRY' AND next_attempt_at IS NULL))`
- CHECK `new_grad_question_set_check_10`: `(is_current = 'N' OR generation_result IN ('OK', 'SHORT', 'FALLBACK'))`
- CHECK `new_grad_question_set_check_11`: `(attempt_count >= 1)`
- CHECK `new_grad_question_set_check_12`: `(creation_cause IN ('FIRST', 'APPLICANT_INFO_CHANGED', 'MANUAL'))`
- CHECK `new_grad_question_set_check_14`: `(is_current IN ('Y', 'N'))`
- CHECK `new_grad_question_set_check_15`: `(needs_regeneration IN ('Y', 'N'))`
- CHECK `new_grad_question_set_check_16`: `(needs_regeneration = 'N' OR default_question_set_id IS NULL)`
- CHECK `new_grad_question_set_check_17`: `(default_question_set_id IS NULL OR persona_id IS NOT NULL)`

### 5.5 경력 지원자 · 가져오기

<a id="experienced_applicant"></a>

#### `experienced_applicant`

경력 기본사항

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `applicant_number` | 지원자ID | VARCHAR2(20 CHAR) | N | PK | 기본 키. 채용 시스템이 지원 한 건마다 새로 만든다(같은 사람이 다시 지원해도 새 ID라 다른 지원자로 본다. 2026-12-05 사용자) |
| 2 | `created_at` | 등록일 | TIMESTAMP | N |  | 넣은 때 |
| 3 | `created_by` | 등록아이디 | VARCHAR2(30 CHAR) | N |  | 불러오기를 누른 관리자의 사번. 작업이 불러왔으면 SYSTEM |
| 4 | `is_deleted` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다 |
| 5 | `updated_at` | 수정일 | TIMESTAMP | N |  | 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |
| 6 | `updated_by` | 수정아이디 | VARCHAR2(30 CHAR) | N |  | 마지막으로 고친 사람의 사번(작업이면 SYSTEM). 처음 넣을 때는 등록아이디와 같다 |
| 7 | `applicant_type` | 유형 코드 | VARCHAR2(30 CHAR) | Y |  | 코드 그룹 APPLICANT_TYPE 의 경력 넷(PHD · CAREER · CAREER_PHD · CAREER_MASTER). 불러올 때 서버가 학력 · 근무경력으로 정한다(2절 3번). 어느 유형에도 맞지 않으면 NULL |
| 8 | `apply_department_code` | 지원부서코드 | VARCHAR2(20 CHAR) | Y |  | DB 뷰라 코드도 받는다(2026-12-05 사용자) |
| 9 | `apply_department_name` | 지원부서명 | VARCHAR2(100 CHAR) | Y |  | 화면에 보이는 값 |
| 10 | `data_base_at` | 데이터기준일 | TIMESTAMP | Y |  |  |
| 11 | `name` | 이름 | VARCHAR2(50 CHAR) | N |  |  |
| 12 | `recruiter_code` | 채용담당자 사번 | VARCHAR2(30 CHAR) | Y |  | 이름은 저장하지 않고 화면에서 사용자 표로 찾는다(없으면 -. 2026-12-05 사용자) |
| 13 | `sourcing_channel` | 발굴경로(헤드헌터 · 추천 · 직접지원 등) | VARCHAR2(50 CHAR) | Y |  |  |

- 기본 키: (`applicant_number`)
- 인덱스 `exp_applicant_applicant_type_index`: (applicant_type)
- CHECK `exp_applicant_check_1`: `(is_deleted IN ('Y', 'N'))`

<a id="experienced_applicant_activity"></a>

#### `experienced_applicant_activity`

경력 면담지원활동

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `applicant_number` | 지원자ID | VARCHAR2(20 CHAR) | N | PK | 채용 시스템이 지원 한 건마다 새로 만든다(같은 사람이 다시 지원해도 새 ID. 2026-12-05 사용자) |
| 2 | `sequence_number` | 순번 | NUMBER(10,0) | N | PK | 뷰가 준 값 그대로 |
| 3 | `created_at` | 등록일 | TIMESTAMP | N |  | 넣은 때 |
| 4 | `created_by` | 등록아이디 | VARCHAR2(30 CHAR) | N |  | 불러오기를 누른 관리자의 사번. 작업이 불러왔으면 SYSTEM |
| 5 | `is_deleted` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다 |
| 6 | `updated_at` | 수정일 | TIMESTAMP | N |  | 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |
| 7 | `updated_by` | 수정아이디 | VARCHAR2(30 CHAR) | N |  | 마지막으로 고친 사람의 사번(작업이면 SYSTEM). 처음 넣을 때는 등록아이디와 같다 |
| 8 | `activity_detail` | 활동내용 | CLOB | Y |  |  |
| 9 | `activity_name` | 활동명 | VARCHAR2(200 CHAR) | Y |  |  |
| 10 | `activity_type` | 활동구분(면담 · 지원활동 등) | VARCHAR2(30 CHAR) | Y |  |  |
| 11 | `end_at` | 활동기간 종료(받은 날 그대로) | TIMESTAMP | Y |  |  |
| 12 | `start_at` | 활동기간 시작 | TIMESTAMP | Y |  |  |

- 기본 키: (`applicant_number`, `sequence_number`)
- CHECK `exp_applicant_activity_check_1`: `(is_deleted IN ('Y', 'N'))`

<a id="experienced_applicant_attachment"></a>

#### `experienced_applicant_attachment`

경력 첨부파일

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `attachment_id` | 첨부파일 ID | VARCHAR2(20 CHAR) | N | PK | EXA + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리. 예 EXA2026120500000001. 시퀀스 experienced_sequence |
| 2 | `created_at` | 등록일 | TIMESTAMP | N |  | 넣은 때 |
| 3 | `created_by` | 등록아이디 | VARCHAR2(30 CHAR) | N |  | 불러오기를 누른 관리자의 사번. 작업이 불러왔으면 SYSTEM |
| 4 | `is_deleted` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다 |
| 5 | `updated_at` | 수정일 | TIMESTAMP | N |  | 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |
| 6 | `updated_by` | 수정아이디 | VARCHAR2(30 CHAR) | N |  | 마지막으로 고친 사람의 사번(작업이면 SYSTEM). 처음 넣을 때는 등록아이디와 같다 |
| 7 | `applicant_number` | 지원자ID | VARCHAR2(20 CHAR) | N |  | 채용 시스템이 지원 한 건마다 새로 만든다(같은 사람이 다시 지원해도 새 ID. 2026-12-05 사용자) |
| 8 | `extracted_character_count` | 뽑힌 글자 수 | NUMBER(10,0) | Y |  |  |
| 9 | `document_type` | 문서유형(이력서 · 경력기술서 · 포트폴리오 등) | VARCHAR2(30 CHAR) | Y |  |  |
| 10 | `extracted_at` | 마지막 추출이 끝난 때 | TIMESTAMP | Y |  |  |
| 11 | `failure_reason` | 받기 실패 · 추출 실패 · 글자 적음의 까닭 | VARCHAR2(1000 CHAR) | Y |  |  |
| 12 | `file_fingerprint` | 받은 파일 내용의 SHA-256 64자 | VARCHAR2(64 CHAR) | Y |  | 기록으로만 남긴다. 받기 전 · 받기 실패면 NULL |
| 13 | `file_kind` | 원본 형식 WORD · PPT · PDF · IMAGE · OTHER | VARCHAR2(20 CHAR) | N |  | 파일명의 확장자로 정한다 |
| 14 | `file_name` | 파일명 | VARCHAR2(255 CHAR) | N |  |  |
| 15 | `file_size` | 파일크기(byte) | NUMBER(19,0) | Y |  | 뷰가 준 값 |
| 16 | `last_attempted_at` | 마지막으로 받기 · 추출을 시작한 때 | TIMESTAMP | Y |  | 받기 전이면 NULL. 받는 중 · 추출 중에 멈춘 줄을 다시 집어 가는 데 쓴다(2절 11번) |
| 17 | `extraction_method` | 추출 방법 TEXT(텍스트 추출) · OCR | VARCHAR2(10 CHAR) | Y |  | 추출을 시작하기 전에는 NULL |
| 18 | `extraction_round` | 추출 회차 | NUMBER(5) | N |  | 처음 1, 다시 받거나 다시 추출할 때마다 1씩 늘린다 |
| 19 | `sequence_number` | 순번 | NUMBER(10,0) | N |  | 뷰가 준 값 그대로 |
| 20 | `source_file_key` | 원본 파일 키 | VARCHAR2(200 CHAR) | N |  | API로 그 파일을 받을 때 쓰는 뷰의 값 (임시: 칸 이름 · 길이는 뷰를 받고 맞춘다) |
| 21 | `extraction_status` | 추출 상태 | VARCHAR2(20 CHAR) | N |  | 상태 WAITING(받기 전) · DOWNLOAD_FAILED(받기 실패) · RUNNING(추출 중) · OK(정상) · LOW(글자 적음) · FAILED(추출 실패) |
| 22 | `storage_path` | 파일 저장소 안의 원본 위치 | VARCHAR2(500 CHAR) | Y |  | 받기 전 · 받기 실패면 NULL |
| 23 | `extracted_text` | 뽑힌 글 | CLOB | Y |  | 사람이 고치지 않는다(2026-11-27 사용자 결정) |

- 기본 키: (`attachment_id`)
- 인덱스 `exp_applicant_attachment_applicant_number_index`: (applicant_number, sequence_number)
- 유니크 인덱스 `exp_applicant_attachment_sequence_unique`: (CASE WHEN is_deleted = 'N' THEN applicant_number END, CASE WHEN is_deleted = 'N' THEN sequence_number END)
- 인덱스 `exp_applicant_attachment_extraction_status_last_attempted_at_index`: (extraction_status, last_attempted_at)
- CHECK `exp_applicant_attachment_check_1`: `(is_deleted IN ('Y', 'N'))`
- CHECK `exp_applicant_attachment_check_2`: `(REGEXP_LIKE(attachment_id, '^EXA[0-9]{16}$'))`
- CHECK `exp_applicant_attachment_check_3`: `(file_kind IN ('WORD', 'PPT', 'PDF', 'IMAGE', 'OTHER'))`
- CHECK `exp_applicant_attachment_check_4`: `(extraction_status IN ('WAITING', 'DOWNLOAD_FAILED', 'RUNNING', 'OK', 'LOW', 'FAILED'))`
- CHECK `exp_applicant_attachment_check_5`: `(extraction_method IS NULL OR extraction_method IN ('TEXT', 'OCR'))`
- CHECK `exp_applicant_attachment_check_6`: `(extraction_round >= 1)`
- CHECK `exp_applicant_attachment_check_7`: `(extraction_status IN ('WAITING', 'DOWNLOAD_FAILED') OR storage_path IS NOT NULL)`

<a id="experienced_applicant_education"></a>

#### `experienced_applicant_education`

경력 학력

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `applicant_number` | 지원자ID | VARCHAR2(20 CHAR) | N | PK | 채용 시스템이 지원 한 건마다 새로 만든다(같은 사람이 다시 지원해도 새 ID. 2026-12-05 사용자) |
| 2 | `sequence_number` | 순번 | NUMBER(10,0) | N | PK | 뷰가 준 값 그대로 |
| 3 | `created_at` | 등록일 | TIMESTAMP | N |  | 넣은 때 |
| 4 | `created_by` | 등록아이디 | VARCHAR2(30 CHAR) | N |  | 불러오기를 누른 관리자의 사번. 작업이 불러왔으면 SYSTEM |
| 5 | `is_deleted` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다 |
| 6 | `updated_at` | 수정일 | TIMESTAMP | N |  | 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |
| 7 | `updated_by` | 수정아이디 | VARCHAR2(30 CHAR) | N |  | 마지막으로 고친 사람의 사번(작업이면 SYSTEM). 처음 넣을 때는 등록아이디와 같다 |
| 8 | `admission_at` | 입학일(그 날 00:00) | TIMESTAMP | Y |  |  |
| 9 | `advisor` | 지도교수 | VARCHAR2(50 CHAR) | Y |  |  |
| 10 | `education_level` | 구분(학사 · 석사 · 박사 · 석박사통합 등) | VARCHAR2(30 CHAR) | Y |  | 받은 글자 그대로 |
| 11 | `is_final_education` | 최종학력 Y · N | VARCHAR2(1 CHAR) | Y |  |  |
| 12 | `graduation_at` | 졸업일(받은 날 그대로) | TIMESTAMP | Y |  |  |
| 13 | `graduation_status` | 졸업여부(졸업 · 수료 · 재학 · 중퇴) | VARCHAR2(20 CHAR) | Y |  | 받은 글자 그대로. 유형 판정은 "졸업"만 인정한다 |
| 14 | `is_integrated_phd` | 석박사통합 Y · N | VARCHAR2(1 CHAR) | Y |  |  |
| 15 | `lab_name` | 연구실 | VARCHAR2(100 CHAR) | Y |  |  |
| 16 | `major_field` | 전공계열 | VARCHAR2(50 CHAR) | Y |  |  |
| 17 | `major_name` | 전공 | VARCHAR2(100 CHAR) | Y |  |  |
| 18 | `school_location` | 소재지 | VARCHAR2(100 CHAR) | Y |  |  |
| 19 | `school_name` | 학교명 | VARCHAR2(100 CHAR) | Y |  |  |

- 기본 키: (`applicant_number`, `sequence_number`)
- CHECK `exp_applicant_education_check_1`: `(is_deleted IN ('Y', 'N'))`
- CHECK `exp_applicant_education_check_2`: `(is_final_education IS NULL OR is_final_education IN ('Y', 'N'))`
- CHECK `exp_applicant_education_check_3`: `(is_integrated_phd IS NULL OR is_integrated_phd IN ('Y', 'N'))`

<a id="experienced_applicant_import"></a>

#### `experienced_applicant_import`

경력 불러오기 기록

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `import_id` | 불러오기 기록 ID | VARCHAR2(20 CHAR) | N | PK | EXI + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리. 예 EXI2026120500000001. 시퀀스 experienced_sequence |
| 2 | `created_at` | 등록일 | TIMESTAMP | N |  | 넣은 때 |
| 3 | `created_by` | 등록아이디 | VARCHAR2(30 CHAR) | N |  | 불러오기를 누른 관리자의 사번. 작업이 불러왔으면 SYSTEM |
| 4 | `is_deleted` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다 |
| 5 | `updated_at` | 수정일 | TIMESTAMP | N |  | 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |
| 6 | `updated_by` | 수정아이디 | VARCHAR2(30 CHAR) | N |  | 마지막으로 고친 사람의 사번(작업이면 SYSTEM). 처음 넣을 때는 등록아이디와 같다 |
| 7 | `existing_applicant_count` | 우리 쪽에 이미 있어 건너뛴 지원자 수 | NUMBER(10,0) | Y |  |  |
| 8 | `failure_reason` | 실패한 까닭(뷰에 연결하지 못함 등) | VARCHAR2(1000 CHAR) | Y |  |  |
| 9 | `finished_at` | 끝난 때 | TIMESTAMP | Y |  | 불러오는 중이면 NULL |
| 10 | `new_applicant_count` | 새로 받은 지원자 수 | NUMBER(10,0) | Y |  |  |
| 11 | `new_attachment_count` | 새로 받은 지원자의 첨부파일 수(트랜잭션 뒤에 받는다) | NUMBER(10,0) | Y |  |  |
| 12 | `received_applicant_count` | 받은 지원자 수 | NUMBER(10,0) | Y |  |  |
| 13 | `received_schedule_count` | 받은 면접 일정 수 | NUMBER(10,0) | Y |  |  |
| 14 | `schedule_alert_count` | 면접 일정에서 알린 건수(맞춤 결과가 MATCHED 가 아닌 것) | NUMBER(10,0) | Y |  |  |
| 15 | `import_status` | 불러오기 상태 | VARCHAR2(20 CHAR) | N |  | 결과 RUNNING(불러오는 중) · SUCCEEDED(성공) · FAILED(실패) |
| 16 | `untyped_applicant_count` | 유형 없는 지원자 수 | NUMBER(10,0) | Y |  | 유형을 정할 수 없는 지원자 수(화면 알림 "유형을 정할 수 없는 지원자 N명") |

- 기본 키: (`import_id`)
- 인덱스 `exp_applicant_import_created_at_index`: (created_at)
- 유니크 인덱스 `exp_applicant_import_running_unique`: (CASE WHEN import_status = 'RUNNING' THEN 'RUNNING' END)
- CHECK `exp_applicant_import_check_1`: `(is_deleted IN ('Y', 'N'))`
- CHECK `exp_applicant_import_check_2`: `(REGEXP_LIKE(import_id, '^EXI[0-9]{16}$'))`
- CHECK `exp_applicant_import_check_3`: `(import_status IN ('RUNNING', 'SUCCEEDED', 'FAILED'))`
- CHECK `exp_applicant_import_check_4`: `((import_status = 'RUNNING' AND finished_at IS NULL) OR (import_status <> 'RUNNING' AND finished_at IS NOT NULL))`

<a id="experienced_applicant_import_result"></a>

#### `experienced_applicant_import_result`

경력 불러오기 결과(지원자별)

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `applicant_number` | 지원자ID | VARCHAR2(20 CHAR) | N | PK | 채용 시스템이 지원 한 건마다 새로 만든다(같은 사람이 다시 지원해도 새 ID. 2026-12-05 사용자) |
| 2 | `import_id` | 어느 불러오기인가 | VARCHAR2(20 CHAR) | N | PK, FK | → experienced_applicant_import.import_id |
| 3 | `created_at` | 등록일 | TIMESTAMP | N |  | 넣은 때 |
| 4 | `created_by` | 등록아이디 | VARCHAR2(30 CHAR) | N |  | 불러오기를 누른 관리자의 사번. 작업이 불러왔으면 SYSTEM |
| 5 | `is_deleted` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다 |
| 6 | `updated_at` | 수정일 | TIMESTAMP | N |  | 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |
| 7 | `updated_by` | 수정아이디 | VARCHAR2(30 CHAR) | N |  | 마지막으로 고친 사람의 사번(작업이면 SYSTEM). 처음 넣을 때는 등록아이디와 같다 |
| 8 | `applicant_name` | 그때 뷰의 이름 | VARCHAR2(50 CHAR) | Y |  | 건너뛴 지원자도 목록에서 누구인지 보이게 남긴다 |
| 9 | `applicant_type` | NEW 이면 그때 정한 유형 코드(유형이 없으면 NULL) | VARCHAR2(30 CHAR) | Y |  | EXISTS 이면 NULL |
| 10 | `result_code` | 결과 NEW(새로 받음) · EXISTS(우리 쪽에 이미 있어 건너뜀) | VARCHAR2(20 CHAR) | N |  |  |

- 기본 키: (`applicant_number`, `import_id`)
- FK `exp_applicant_import_result_import_id_foreign_key`: (import_id) → `experienced_applicant_import`(import_id)
- 인덱스 `exp_applicant_import_result_applicant_number_index`: (applicant_number)
- CHECK `exp_applicant_import_result_check_1`: `(is_deleted IN ('Y', 'N'))`
- CHECK `exp_applicant_import_result_check_2`: `(result_code IN ('NEW', 'EXISTS'))`
- CHECK `exp_applicant_import_result_check_3`: `(result_code = 'NEW' OR applicant_type IS NULL)`

<a id="experienced_applicant_language_certificate"></a>

#### `experienced_applicant_language_certificate`

경력 어학자격

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `applicant_number` | 지원자ID | VARCHAR2(20 CHAR) | N | PK | 채용 시스템이 지원 한 건마다 새로 만든다(같은 사람이 다시 지원해도 새 ID. 2026-12-05 사용자) |
| 2 | `sequence_number` | 순번 | NUMBER(10,0) | N | PK | 뷰가 준 값 그대로(항목 목록에는 없고 뷰에 있다) |
| 3 | `created_at` | 등록일 | TIMESTAMP | N |  | 넣은 때 |
| 4 | `created_by` | 등록아이디 | VARCHAR2(30 CHAR) | N |  | 불러오기를 누른 관리자의 사번. 작업이 불러왔으면 SYSTEM |
| 5 | `is_deleted` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다 |
| 6 | `updated_at` | 수정일 | TIMESTAMP | N |  | 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |
| 7 | `updated_by` | 수정아이디 | VARCHAR2(30 CHAR) | N |  | 마지막으로 고친 사람의 사번(작업이면 SYSTEM). 처음 넣을 때는 등록아이디와 같다 |
| 8 | `category` | 구분(어학 · 자격증) | VARCHAR2(20 CHAR) | Y |  |  |
| 9 | `certificate_name` | 종류(TOEIC, OPIc 등) | VARCHAR2(100 CHAR) | Y |  |  |
| 10 | `grade_score` | 등급점수(등급 · 점수 섞임. 예 900 / IH) | VARCHAR2(30 CHAR) | Y |  |  |
| 11 | `language` | 언어 | VARCHAR2(30 CHAR) | Y |  |  |

- 기본 키: (`applicant_number`, `sequence_number`)
- CHECK `exp_applicant_language_certificate_check_1`: `(is_deleted IN ('Y', 'N'))`

<a id="experienced_applicant_motivation"></a>

#### `experienced_applicant_motivation`

경력 지원동기

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `applicant_number` | 지원자ID | VARCHAR2(20 CHAR) | N | PK | 채용 시스템이 지원 한 건마다 새로 만든다(같은 사람이 다시 지원해도 새 ID. 2026-12-05 사용자) |
| 2 | `sequence_number` | 순번 | NUMBER(10,0) | N | PK | 원본에 없어 받은 순서대로 1부터 우리가 붙인다. 이 표를 가리키는 표가 없어 불러올 때마다 바뀌어도 된다 |
| 3 | `created_at` | 등록일 | TIMESTAMP | N |  | 넣은 때 |
| 4 | `created_by` | 등록아이디 | VARCHAR2(30 CHAR) | N |  | 불러오기를 누른 관리자의 사번. 작업이 불러왔으면 SYSTEM |
| 5 | `is_deleted` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다 |
| 6 | `updated_at` | 수정일 | TIMESTAMP | N |  | 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |
| 7 | `updated_by` | 수정아이디 | VARCHAR2(30 CHAR) | N |  | 마지막으로 고친 사람의 사번(작업이면 SYSTEM). 처음 넣을 때는 등록아이디와 같다 |
| 8 | `content` | 내용(지원자가 쓴 글) | CLOB | Y |  | 블라인드 정보가 섞여 있어도 받은 그대로 둔다(거르는 것은 질문을 만들 때 AI 쪽) |
| 9 | `item_name` | 항목(문항 제목. 예 지원 동기) | VARCHAR2(200 CHAR) | Y |  |  |

- 기본 키: (`applicant_number`, `sequence_number`)
- CHECK `exp_applicant_motivation_check_1`: `(is_deleted IN ('Y', 'N'))`

<a id="experienced_applicant_research_career"></a>

#### `experienced_applicant_research_career`

경력 연구경력

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `applicant_number` | 지원자ID | VARCHAR2(20 CHAR) | N | PK | 채용 시스템이 지원 한 건마다 새로 만든다(같은 사람이 다시 지원해도 새 ID. 2026-12-05 사용자) |
| 2 | `sequence_number` | 순번 | NUMBER(10,0) | N | PK | 뷰가 준 값 그대로 |
| 3 | `created_at` | 등록일 | TIMESTAMP | N |  | 넣은 때 |
| 4 | `created_by` | 등록아이디 | VARCHAR2(30 CHAR) | N |  | 불러오기를 누른 관리자의 사번. 작업이 불러왔으면 SYSTEM |
| 5 | `is_deleted` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다 |
| 6 | `updated_at` | 수정일 | TIMESTAMP | N |  | 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |
| 7 | `updated_by` | 수정아이디 | VARCHAR2(30 CHAR) | N |  | 마지막으로 고친 사람의 사번(작업이면 SYSTEM). 처음 넣을 때는 등록아이디와 같다 |
| 8 | `end_at` | 종료일(받은 날 그대로) | TIMESTAMP | Y |  |  |
| 9 | `research_detail` | 연구내용 | CLOB | Y |  |  |
| 10 | `research_organization` | 연구기관 | VARCHAR2(100 CHAR) | Y |  |  |
| 11 | `research_title` | 연구제목 | VARCHAR2(300 CHAR) | Y |  |  |
| 12 | `start_at` | 시작일 | TIMESTAMP | Y |  |  |

- 기본 키: (`applicant_number`, `sequence_number`)
- CHECK `exp_applicant_research_career_check_1`: `(is_deleted IN ('Y', 'N'))`

<a id="experienced_applicant_work_career"></a>

#### `experienced_applicant_work_career`

경력 근무경력

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `applicant_number` | 지원자ID | VARCHAR2(20 CHAR) | N | PK | 채용 시스템이 지원 한 건마다 새로 만든다(같은 사람이 다시 지원해도 새 ID. 2026-12-05 사용자) |
| 2 | `sequence_number` | 순번 | NUMBER(10,0) | N | PK | 뷰가 준 값 그대로 |
| 3 | `created_at` | 등록일 | TIMESTAMP | N |  | 넣은 때 |
| 4 | `created_by` | 등록아이디 | VARCHAR2(30 CHAR) | N |  | 불러오기를 누른 관리자의 사번. 작업이 불러왔으면 SYSTEM |
| 5 | `is_deleted` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다 |
| 6 | `updated_at` | 수정일 | TIMESTAMP | N |  | 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |
| 7 | `updated_by` | 수정아이디 | VARCHAR2(30 CHAR) | N |  | 마지막으로 고친 사람의 사번(작업이면 SYSTEM). 처음 넣을 때는 등록아이디와 같다 |
| 8 | `company_name` | 기업명 | VARCHAR2(100 CHAR) | Y |  |  |
| 9 | `is_employed` | 재직여부 Y · N | VARCHAR2(1 CHAR) | Y |  |  |
| 10 | `job_duty` | 직무 | VARCHAR2(100 CHAR) | Y |  |  |
| 11 | `job_title` | 직책 | VARCHAR2(50 CHAR) | Y |  |  |
| 12 | `join_at` | 입사일 | TIMESTAMP | Y |  |  |
| 13 | `leave_at` | 퇴사일 | TIMESTAMP | Y |  | 재직 중이면 NULL |
| 14 | `is_main_career` | 대표경력 Y · N | VARCHAR2(1 CHAR) | Y |  |  |
| 15 | `responsibilities` | 담당업무 | CLOB | Y |  |  |
| 16 | `work_country` | 근무국가 | VARCHAR2(50 CHAR) | Y |  |  |

- 기본 키: (`applicant_number`, `sequence_number`)
- CHECK `exp_applicant_work_career_check_1`: `(is_deleted IN ('Y', 'N'))`
- CHECK `exp_applicant_work_career_check_2`: `(is_employed IS NULL OR is_employed IN ('Y', 'N'))`
- CHECK `exp_applicant_work_career_check_3`: `(is_main_career IS NULL OR is_main_career IN ('Y', 'N'))`

### 5.6 경력 리포트 · 질문

<a id="experienced_check_point"></a>

#### `experienced_check_point`

경력 면접 종류별 요약과 확인할 점(질문 유형마다 한 줄)

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `check_point_id` | 확인할 점 ID | VARCHAR2(20 CHAR) | N | PK | ECP + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리(앞을 0으로 채움). 예 ECP2026121500000001. 시퀀스 question_sequence |
| 2 | `created_at` | 등록일 | TIMESTAMP | N |  | 만들기 시작한 때 |
| 3 | `created_by` | 등록아이디 | VARCHAR2(30 CHAR) | N |  | 만들기를 누른 사람의 사번. 작업이 만들었으면 SYSTEM |
| 4 | `is_deleted` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값) |
| 5 | `updated_at` | 수정일 | TIMESTAMP | N |  | 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |
| 6 | `updated_by` | 수정아이디 | VARCHAR2(30 CHAR) | N |  | 마지막으로 고친 사람의 사번. 처음 넣을 때는 등록아이디와 같다. 다시 시도 · 상태 바꾸기 등 시스템이 고치면 SYSTEM |
| 7 | `content` | 확인할 점의 설명: 무엇을 물어 확인할지 | VARCHAR2(1000 CHAR) | Y |  |  |
| 8 | `kind_report_id` | 어느 면접 종류별 리포트의 칸인가 | VARCHAR2(20 CHAR) | N | FK, UK | → experienced_interview_kind_report.kind_report_id |
| 9 | `question_type_id` | 어느 질문 유형의 칸인가 | VARCHAR2(20 CHAR) | N | FK, UK | → question_type.question_type_id. 리포트마다 질문 유형 하나에 하나 |
| 10 | `question_type_name` | 만든 때의 질문 유형 이름(화면의 배지) | VARCHAR2(100 CHAR) | N |  |  |
| 11 | `sequence_number` | 리포트 안의 순서(질문 유형의 순서, 1부터) | NUMBER(3) | N | UK |  |
| 12 | `sources` | 요약의 근거가 된 지원자 정보 항목 이름을 쉼표로 이은 것 | VARCHAR2(500 CHAR) | Y |  |  |
| 13 | `summary` | 요약: 이 질문 유형과 관계있는, 지원자 정보에 적힌 사실 1 ~ 2문장 | VARCHAR2(1000 CHAR) | N |  |  |
| 14 | `title` | 확인할 점의 제목 | VARCHAR2(200 CHAR) | Y |  | 만들지 못했으면 NULL |

- 기본 키: (`check_point_id`)
- FK `exp_check_point_kind_report_id_foreign_key`: (kind_report_id) → `experienced_interview_kind_report`(kind_report_id)
- FK `exp_check_point_question_type_id_foreign_key`: (question_type_id) → `question_type`(question_type_id)
- 유니크 `exp_check_point_order_unique`: (kind_report_id, sequence_number)
- 유니크 `exp_check_point_type_unique`: (kind_report_id, question_type_id)
- 인덱스 `exp_check_point_question_type_id_index`: (question_type_id)
- CHECK `exp_check_point_check_1`: `(is_deleted IN ('Y', 'N'))`
- CHECK `exp_check_point_check_2`: `(REGEXP_LIKE(check_point_id, '^ECP[0-9]{16}$'))`
- CHECK `exp_check_point_check_3`: `(sequence_number >= 1)`
- CHECK `exp_check_point_check_4`: `((title IS NULL AND content IS NULL) OR (title IS NOT NULL AND content IS NOT NULL))`

<a id="experienced_interview_kind_report"></a>

#### `experienced_interview_kind_report`

경력 면접 종류별 리포트(지원자 × 면접 종류마다 요약 + 확인할 점을 한 번 만든 것)

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `kind_report_id` | 면접 종류별 리포트 ID | VARCHAR2(20 CHAR) | N | PK | EKR + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리(앞을 0으로 채움). 예 EKR2026121500000001. 시퀀스 experienced_sequence |
| 2 | `created_at` | 등록일 | TIMESTAMP | N |  | 만들기 시작한 때 |
| 3 | `created_by` | 등록아이디 | VARCHAR2(30 CHAR) | N |  | 만들기를 누른 사람의 사번. 작업이 만들었으면 SYSTEM |
| 4 | `is_deleted` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값) |
| 5 | `updated_at` | 수정일 | TIMESTAMP | N |  | 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |
| 6 | `updated_by` | 수정아이디 | VARCHAR2(30 CHAR) | N |  | 마지막으로 고친 사람의 사번. 처음 넣을 때는 등록아이디와 같다. 다시 시도 · 상태 바꾸기 등 시스템이 고치면 SYSTEM |
| 7 | `agent_id` | 면접 종류 | VARCHAR2(20 CHAR) | N | FK | → agent.agent_id. 지원자 × 면접 종류마다 따로 만든다 |
| 8 | `ai_model_name` | 만들 때 쓴 AI 모델 이름 | VARCHAR2(100 CHAR) | Y |  | 시작하기 전에 실패했으면 NULL |
| 9 | `applicant_number` | 지원자ID | VARCHAR2(20 CHAR) | N |  | 경력 지원자 표와 글자로 잇는다(외래 키 없음) |
| 10 | `attempt_count` | 이 한 번 만들기에 시도한 횟수 | NUMBER(2) | N |  | 시작할 때 1, 다시 시도할 때마다 1씩 는다 |
| 11 | `creation_cause` | 만든 까닭 | VARCHAR2(30 CHAR) | N |  | FIRST(처음) · ATTACHMENT_CHANGED(다시 추출해 첨부파일이 바뀜, 자동) · MANUAL(사람이 다시 만들기를 누름) |
| 12 | `is_current` | 지금 쓰는 줄인가 | VARCHAR2(1 CHAR) | N |  | 다 만든 줄만 Y 가 될 수 있다. (지원자ID, 에이전트)마다 하나 |
| 13 | `failure_reason` | 실패 까닭 | VARCHAR2(1000 CHAR) | Y |  | 다시 시도 기다림 · 실패면 마지막 오류 |
| 14 | `generated_at` | 다 만든 때 | TIMESTAMP | Y |  | 결과가 나오면 채운다 |
| 15 | `generation_status` | 상태 | VARCHAR2(20 CHAR) | N |  | RUNNING(만드는 중) · RETRY(다시 시도 기다림) · SUCCEEDED(만들어짐) · FAILED(실패). 요약과 확인할 점이 모두 끝나야 SUCCEEDED |
| 16 | `last_attempted_at` | 마지막으로 시도를 시작한 때 | TIMESTAMP | N |  |  |
| 17 | `next_attempt_at` | 다음에 다시 시도할 때 | TIMESTAMP | Y |  | 다시 시도 기다림(RETRY)일 때만 채운다 |
| 18 | `pre_interview_report_id` | 만들 때 쓴 사전 리포트(공통 부분) | VARCHAR2(20 CHAR) | Y | FK | → experienced_pre_interview_report.pre_interview_report_id. 없었거나 실패했으면 NULL |
| 19 | `prompt_version` | 지시문 판 | VARCHAR2(30 CHAR) | Y |  | 만들 때 쓴 지시문 판(서버가 정한 글자, 예 kind-report-v1). 시작하기 전에 실패했으면 NULL |

- 기본 키: (`kind_report_id`)
- FK `exp_interview_kind_report_agent_id_foreign_key`: (agent_id) → `agent`(agent_id)
- FK `exp_interview_kind_report_pre_interview_report_id_foreign_key`: (pre_interview_report_id) → `experienced_pre_interview_report`(pre_interview_report_id)
- 인덱스 `exp_interview_kind_report_applicant_number_index`: (applicant_number)
- 인덱스 `exp_interview_kind_report_agent_id_index`: (agent_id)
- 인덱스 `exp_interview_kind_report_pre_interview_report_id_index`: (pre_interview_report_id)
- 인덱스 `exp_interview_kind_report_generation_status_next_attempt_at_index`: (generation_status, next_attempt_at)
- 유니크 인덱스 `exp_interview_kind_report_current_unique`: (CASE WHEN is_current = 'Y' AND is_deleted = 'N' THEN applicant_number END, CASE WHEN is_current = 'Y' AND is_deleted = 'N' THEN agent_id END)
- CHECK `exp_interview_kind_report_check_1`: `(is_deleted IN ('Y', 'N'))`
- CHECK `exp_interview_kind_report_check_2`: `(REGEXP_LIKE(kind_report_id, '^EKR[0-9]{16}$'))`
- CHECK `exp_interview_kind_report_check_3`: `(generation_status IN ('RUNNING', 'RETRY', 'SUCCEEDED', 'FAILED'))`
- CHECK `exp_interview_kind_report_check_4`: `((generation_status = 'RETRY' AND next_attempt_at IS NOT NULL) OR (generation_status <> 'RETRY' AND next_attempt_at IS NULL))`
- CHECK `exp_interview_kind_report_check_5`: `(is_current = 'N' OR generation_status = 'SUCCEEDED')`
- CHECK `exp_interview_kind_report_check_6`: `(attempt_count >= 1)`
- CHECK `exp_interview_kind_report_check_7`: `(creation_cause IN ('FIRST', 'ATTACHMENT_CHANGED', 'MANUAL'))`
- CHECK `exp_interview_kind_report_check_8`: `(is_current IN ('Y', 'N'))`

<a id="experienced_pre_interview_report"></a>

#### `experienced_pre_interview_report`

경력 사전 리포트

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `pre_interview_report_id` | 사전 리포트 ID | VARCHAR2(20 CHAR) | N | PK | EPR + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리. 예 EPR2026120500000001. 시퀀스 experienced_sequence |
| 2 | `created_at` | 등록일 | TIMESTAMP | N |  | 넣은 때 |
| 3 | `created_by` | 등록아이디 | VARCHAR2(30 CHAR) | N |  | 불러오기를 누른 관리자의 사번. 작업이 불러왔으면 SYSTEM |
| 4 | `is_deleted` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다 |
| 5 | `updated_at` | 수정일 | TIMESTAMP | N |  | 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |
| 6 | `updated_by` | 수정아이디 | VARCHAR2(30 CHAR) | N |  | 마지막으로 고친 사람의 사번(작업이면 SYSTEM). 처음 넣을 때는 등록아이디와 같다 |
| 7 | `ai_model_name` | 만들 때 쓴 AI 모델 이름 | VARCHAR2(100 CHAR) | Y |  |  |
| 8 | `applicant_number` | 지원자ID | VARCHAR2(20 CHAR) | N |  | 채용 시스템이 지원 한 건마다 새로 만든다(같은 사람이 다시 지원해도 새 ID. 2026-12-05 사용자) |
| 9 | `attempt_count` | 이 한 번 만들기에 시도한 횟수 | NUMBER(2) | N |  | 시작할 때 1, 다시 시도할 때마다 1씩 는다. 최대는 서버 설정(임시 3번) |
| 10 | `content` | 사전 리포트 전체(JSON 하나. 모양은 신입과 같다) | CLOB | Y |  | 다 만들기 전 · 실패는 NULL |
| 11 | `creation_cause` | 만든 까닭 | VARCHAR2(30 CHAR) | N |  | 만든 까닭 FIRST(처음) · ATTACHMENT_CHANGED(다시 추출해 첨부파일이 바뀜, 자동) · MANUAL(사람이 다시 만들기를 누름) |
| 12 | `is_current` | 지금 쓰는 줄인가 | VARCHAR2(1 CHAR) | N |  | 다 만든 줄만 Y |
| 13 | `failure_reason` | 실패 까닭 | VARCHAR2(1000 CHAR) | Y |  | 질문 묶음은 개수 부족의 까닭도 적는다 |
| 14 | `generated_at` | 다 만든 때 | TIMESTAMP | Y |  |  |
| 15 | `generation_status` | 상태 | VARCHAR2(20 CHAR) | N |  | 상태 RUNNING(만드는 중) · RETRY(다시 시도 기다림) · SUCCEEDED(만들어짐) · FAILED(실패) |
| 16 | `last_attempted_at` | 마지막으로 시도를 시작한 때 | TIMESTAMP | N |  |  |
| 17 | `next_attempt_at` | 다음에 다시 시도할 때 | TIMESTAMP | Y |  | RETRY 일 때만 |
| 18 | `prompt_version` | 지시문 판 | VARCHAR2(30 CHAR) | Y |  | 만들 때 쓴 지시문 판(서버가 정한 글자, common-report-v1. 2026-12-15). 그 전에 만든 줄은 NULL |

- 기본 키: (`pre_interview_report_id`)
- 인덱스 `exp_pre_interview_report_applicant_number_index`: (applicant_number)
- 인덱스 `exp_pre_interview_report_generation_status_next_attempt_at_index`: (generation_status, next_attempt_at)
- 유니크 인덱스 `exp_pre_interview_report_current_unique`: (CASE WHEN is_current = 'Y' AND is_deleted = 'N' THEN applicant_number END)
- CHECK `exp_pre_interview_report_check_1`: `(is_deleted IN ('Y', 'N'))`
- CHECK `exp_pre_interview_report_check_2`: `(REGEXP_LIKE(pre_interview_report_id, '^EPR[0-9]{16}$'))`
- CHECK `exp_pre_interview_report_check_3`: `(generation_status IN ('RUNNING', 'RETRY', 'SUCCEEDED', 'FAILED'))`
- CHECK `exp_pre_interview_report_check_4`: `((generation_status = 'RETRY' AND next_attempt_at IS NOT NULL) OR (generation_status <> 'RETRY' AND next_attempt_at IS NULL))`
- CHECK `exp_pre_interview_report_check_5`: `(is_current = 'N' OR generation_status = 'SUCCEEDED')`
- CHECK `exp_pre_interview_report_check_6`: `(attempt_count >= 1)`
- CHECK `exp_pre_interview_report_check_7`: `(creation_cause IN ('FIRST', 'ATTACHMENT_CHANGED', 'MANUAL'))`
- CHECK `exp_pre_interview_report_check_8`: `(is_current IN ('Y', 'N'))`

<a id="experienced_pre_interview_report_attachment"></a>

#### `experienced_pre_interview_report_attachment`

경력 사전 리포트 × 첨부파일

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `attachment_id` | 어느 첨부파일인가 | VARCHAR2(20 CHAR) | N | PK, FK | → experienced_applicant_attachment.attachment_id. 첨부파일은 지움 표시만 하므로 비지 않는다 |
| 2 | `pre_interview_report_id` | 어느 사전 리포트인가 | VARCHAR2(20 CHAR) | N | PK, FK | → experienced_pre_interview_report.pre_interview_report_id |
| 3 | `created_at` | 등록일 | TIMESTAMP | N |  | 넣은 때 |
| 4 | `created_by` | 등록아이디 | VARCHAR2(30 CHAR) | N |  | 불러오기를 누른 관리자의 사번. 작업이 불러왔으면 SYSTEM |
| 5 | `is_deleted` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다 |
| 6 | `updated_at` | 수정일 | TIMESTAMP | N |  | 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |
| 7 | `updated_by` | 수정아이디 | VARCHAR2(30 CHAR) | N |  | 마지막으로 고친 사람의 사번(작업이면 SYSTEM). 처음 넣을 때는 등록아이디와 같다 |
| 8 | `file_name` | 그때의 파일명 | VARCHAR2(255 CHAR) | N |  |  |
| 9 | `usage_status` | 쓴 결과 | VARCHAR2(20 CHAR) | N |  | 어떻게 썼나 USED(썼다) · FAILED(추출 실패라 뺌) · LOW(글자 적음이라 뺌) · DOWNLOAD_FAILED(받지 못해 뺌) |
| 10 | `used_extraction_round` | 쓴 추출 회차 | NUMBER(5) | Y |  | 쓰지 못했으면 NULL |

- 기본 키: (`attachment_id`, `pre_interview_report_id`)
- FK `exp_pre_interview_report_attachment_pre_interview_report_id_foreign_key`: (pre_interview_report_id) → `experienced_pre_interview_report`(pre_interview_report_id)
- FK `exp_pre_interview_report_attachment_attachment_id_foreign_key`: (attachment_id) → `experienced_applicant_attachment`(attachment_id)
- 인덱스 `exp_pre_interview_report_attachment_attachment_id_index`: (attachment_id)
- CHECK `exp_pre_interview_report_attachment_check_1`: `(is_deleted IN ('Y', 'N'))`
- CHECK `exp_pre_interview_report_attachment_check_2`: `(usage_status IN ('USED', 'FAILED', 'LOW', 'DOWNLOAD_FAILED'))`
- CHECK `exp_pre_interview_report_attachment_check_3`: `((usage_status = 'USED' AND used_extraction_round IS NOT NULL) OR (usage_status <> 'USED' AND used_extraction_round IS NULL))`

<a id="experienced_question"></a>

#### `experienced_question`

경력 면접 질문

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `question_id` | 질문 ID | VARCHAR2(20 CHAR) | N | PK | EQI + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리. 예 EQI2026120500000001. 시퀀스 question_sequence |
| 2 | `created_at` | 등록일 | TIMESTAMP | N |  | 넣은 때 |
| 3 | `created_by` | 등록아이디 | VARCHAR2(30 CHAR) | N |  | 불러오기를 누른 관리자의 사번. 작업이 불러왔으면 SYSTEM |
| 4 | `is_deleted` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다 |
| 5 | `updated_at` | 수정일 | TIMESTAMP | N |  | 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |
| 6 | `updated_by` | 수정아이디 | VARCHAR2(30 CHAR) | N |  | 마지막으로 고친 사람의 사번(작업이면 SYSTEM). 처음 넣을 때는 등록아이디와 같다 |
| 7 | `check_point_id` | 바탕 확인할 점 | VARCHAR2(20 CHAR) | Y | FK | → experienced_check_point.check_point_id. 확인할 점에서 만든 준비된 질문만 채운다 |
| 8 | `copied_from_question_id` | 고른 질문만 다시 만들 때 바탕 묶음에서 옮겨 적은 줄 | VARCHAR2(20 CHAR) | Y | FK | → experienced_question.question_id |
| 9 | `default_question_id` | 페르소나 묶음의 줄이면 짝인 기본 묶음의 줄 | VARCHAR2(20 CHAR) | Y | FK | → experienced_question.question_id(2026-12-15). 순서 · 유형 · 확인할 점은 그 줄과 같고 글만 다르다. 그 밖에는 NULL |
| 10 | `evaluation_guide` | 평가 가이드 | VARCHAR2(400 CHAR) | Y |  | 답을 볼 기준을 줄바꿈으로 잇는다(0 ~ 4줄). 확인할 점에서 만든 준비된 질문만(2026-12-15) |
| 11 | `expected_answer_types` | 예상 답변 유형 | VARCHAR2(400 CHAR) | Y |  | AI가 쓴 줄들을 줄바꿈으로 잇는다(0 ~ 4줄). 확인할 점에서 만든 준비된 질문만(2026-12-15) |
| 12 | `is_fallback` | 대체 질문인가 | VARCHAR2(1 CHAR) | N |  |  |
| 13 | `first_question_score` | 첫 질문 지수 0 ~ 100 | NUMBER(3) | Y |  | 면접의 첫 질문으로 얼마나 알맞은가(AI가 매김). 확인할 점에서 만든 준비된 질문만, 그 밖에는 NULL(2026-12-15. 신입과 같다) |
| 14 | `generated_question_set_id` | 이 줄을 AI가 실제로 만든 묶음 | VARCHAR2(20 CHAR) | N | FK | → experienced_question_set.question_set_id(2026-12-15). 옮겨 적지 않은 줄은 자기 묶음, 옮겨 적은 줄은 바탕 줄의 값. 페르소나 묶음의 줄은 그 페르소나 묶음 |
| 15 | `parent_question_id` | 예상 꼬리 질문이면 위 질문 | VARCHAR2(20 CHAR) | Y | FK | → experienced_question.question_id. 준비된 질문은 NULL |
| 16 | `question_set_id` | 어느 묶음의 질문인가 | VARCHAR2(20 CHAR) | N | FK | → experienced_question_set.question_set_id |
| 17 | `question_text` | 질문 글 | VARCHAR2(1000 CHAR) | N |  |  |
| 18 | `question_type_id` | 어느 질문 유형으로 만들었나 | VARCHAR2(20 CHAR) | Y | FK | → question_type.question_type_id. 예상 꼬리 질문 · 질문 유형 없이 만든 질문은 NULL |
| 19 | `question_type_name` | 만든 때의 질문 유형 이름 | VARCHAR2(100 CHAR) | Y |  |  |
| 20 | `question_type_priority` | 만든 때의 질문 유형 우선순위 | NUMBER(10,0) | Y |  |  |
| 21 | `referenced_information` | 참고한 지원자 정보(예: 근무경력, 첨부파일 이력서) | VARCHAR2(500 CHAR) | Y |  |  |
| 22 | `sequence_number` | 순서 | NUMBER(3) | N |  | 준비된 질문은 묶음 안, 예상 꼬리 질문은 위 질문 안에서 1부터 |

- 기본 키: (`question_id`)
- FK `exp_question_question_set_id_foreign_key`: (question_set_id) → `experienced_question_set`(question_set_id)
- FK `exp_question_parent_question_id_foreign_key`: (parent_question_id) → `experienced_question`(question_id)
- FK `exp_question_copied_from_question_id_foreign_key`: (copied_from_question_id) → `experienced_question`(question_id)
- FK `exp_question_generated_question_set_id_foreign_key`: (generated_question_set_id) → `experienced_question_set`(question_set_id)
- FK `exp_question_question_type_id_foreign_key`: (question_type_id) → `question_type`(question_type_id)
- FK `exp_question_check_point_id_foreign_key`: (check_point_id) → `experienced_check_point`(check_point_id)
- FK `exp_question_default_question_id_foreign_key`: (default_question_id) → `experienced_question`(question_id)
- 인덱스 `exp_question_set_index`: (question_set_id, parent_question_id, sequence_number)
- 인덱스 `exp_question_parent_question_id_index`: (parent_question_id)
- 인덱스 `exp_question_copied_from_question_id_index`: (copied_from_question_id)
- 인덱스 `exp_question_default_question_id_index`: (default_question_id)
- 인덱스 `exp_question_question_type_id_index`: (question_type_id)
- 인덱스 `exp_question_check_point_id_index`: (check_point_id)
- 인덱스 `exp_question_generated_question_set_id_index`: (generated_question_set_id)
- 유니크 인덱스 `exp_question_order_unique`: (question_set_id, NVL(parent_question_id, '-'), sequence_number)
- CHECK `exp_question_check_1`: `(is_deleted IN ('Y', 'N'))`
- CHECK `exp_question_check_2`: `(REGEXP_LIKE(question_id, '^EQI[0-9]{16}$'))`
- CHECK `exp_question_check_3`: `(is_fallback IN ('Y', 'N'))`
- CHECK `exp_question_check_4`: `(sequence_number >= 1)`
- CHECK `exp_question_check_5`: `(parent_question_id IS NULL OR parent_question_id <> question_id)`
- CHECK `exp_question_check_6`: `(check_point_id IS NULL OR (parent_question_id IS NULL AND is_fallback = 'N'))`
- CHECK `exp_question_check_7`: `(first_question_score IS NULL OR (first_question_score BETWEEN 0 AND 100))`
- CHECK `exp_question_check_8`: `(default_question_id IS NULL OR default_question_id <> question_id)`
- CHECK `exp_question_check_9`: `((copied_from_question_id IS NULL AND generated_question_set_id = question_set_id) OR (copied_from_question_id IS NOT NULL AND generated_question_set_id <> question_set_id))`

<a id="experienced_question_set"></a>

#### `experienced_question_set`

경력 질문 묶음

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `question_set_id` | 질문 묶음 ID | VARCHAR2(20 CHAR) | N | PK | EQS + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리. 예 EQS2026120500000001. 시퀀스 question_sequence |
| 2 | `created_at` | 등록일 | TIMESTAMP | N |  | 넣은 때 |
| 3 | `created_by` | 등록아이디 | VARCHAR2(30 CHAR) | N |  | 불러오기를 누른 관리자의 사번. 작업이 불러왔으면 SYSTEM |
| 4 | `is_deleted` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다 |
| 5 | `updated_at` | 수정일 | TIMESTAMP | N |  | 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |
| 6 | `updated_by` | 수정아이디 | VARCHAR2(30 CHAR) | N |  | 마지막으로 고친 사람의 사번(작업이면 SYSTEM). 처음 넣을 때는 등록아이디와 같다 |
| 7 | `agent_id` | 어느 에이전트(유형 × 면접 종류)의 질문인가 | VARCHAR2(20 CHAR) | N | FK | → agent.agent_id. 면접은 (지원자ID, 에이전트)로 맞춘 일정에서 찾는다 |
| 8 | `ai_model_name` | 만들 때 쓴 AI 모델 이름 | VARCHAR2(100 CHAR) | Y |  |  |
| 9 | `applicant_number` | 지원자ID | VARCHAR2(20 CHAR) | N |  | 채용 시스템이 지원 한 건마다 새로 만든다(같은 사람이 다시 지원해도 새 ID. 2026-12-05 사용자) |
| 10 | `attempt_count` | 이 한 번 만들기에 시도한 횟수 | NUMBER(2) | N |  | 시작할 때 1, 다시 시도할 때마다 1씩 는다. 최대는 서버 설정(임시 3번) |
| 11 | `base_question_set_id` | 고른 질문만 다시 만들 때 바탕 묶음 | VARCHAR2(20 CHAR) | Y | FK | → experienced_question_set.question_set_id. ALL 이면 NULL |
| 12 | `creation_cause` | 만든 까닭 | VARCHAR2(30 CHAR) | N |  | 만든 까닭 FIRST(처음) · ATTACHMENT_CHANGED(다시 추출해 첨부파일이 바뀜, 자동) · MANUAL(사람이 다시 만들기를 누름) |
| 13 | `is_current` | 지금 쓰는 줄인가 | VARCHAR2(1 CHAR) | N |  | 다 만든 줄만 Y |
| 14 | `default_question_set_id` | 페르소나 묶음이 말투를 바꾼 기본 묶음 | VARCHAR2(20 CHAR) | Y | FK | → experienced_question_set.question_set_id(2026-12-15). 페르소나 묶음만 채운다 |
| 15 | `failure_reason` | 실패 까닭 | VARCHAR2(1000 CHAR) | Y |  | 질문 묶음은 개수 부족의 까닭도 적는다 |
| 16 | `generated_at` | 다 만든 때 | TIMESTAMP | Y |  |  |
| 17 | `generation_result` | 상태 · 결과 | VARCHAR2(20 CHAR) | N |  | 상태 · 결과 RUNNING · RETRY · OK(정상) · SHORT(개수 부족) · FALLBACK(대체 질문) · FAILED. 코드 그룹 QUESTION_RESULT |
| 18 | `kind_report_id` | 만들 때 쓴 면접 종류별 리포트 | VARCHAR2(20 CHAR) | Y | FK | → experienced_interview_kind_report.kind_report_id. 없었거나 실패했으면 NULL |
| 19 | `last_attempted_at` | 마지막으로 시도를 시작한 때 | TIMESTAMP | N |  |  |
| 20 | `next_attempt_at` | 다음에 다시 시도할 때 | TIMESTAMP | Y |  | RETRY 일 때만 |
| 21 | `persona_id` | 만들 때 쓴 페르소나 | VARCHAR2(20 CHAR) | Y | FK | → persona.persona_id. NULL = 페르소나 없이(2026-12-15 부터 기본 묶음은 늘 NULL). 페르소나 묶음은 반드시 |
| 22 | `pre_interview_report_id` | 만들 때 쓴 사전 리포트 | VARCHAR2(20 CHAR) | Y | FK | → experienced_pre_interview_report.pre_interview_report_id. 리포트가 실패했으면 NULL |
| 23 | `prompt_version` | 지시문 판 | VARCHAR2(30 CHAR) | Y |  | 만들 때 쓴 지시문 판(서버가 정한 글자, questions-v1. 2026-12-15). 그 전에 만든 줄은 NULL |
| 24 | `regeneration_scope` | 만든 범위 ALL(전체) · SELECTED(고른 질문만) | VARCHAR2(20 CHAR) | N |  |  |
| 25 | `target_question_count` | 목표 질문 수(1~10) | NUMBER(2) | N |  | 질문 준비의 최대 질문 수를 옮겨 적는다 |

- 기본 키: (`question_set_id`)
- FK `exp_question_set_agent_id_foreign_key`: (agent_id) → `agent`(agent_id)
- FK `exp_question_set_persona_id_foreign_key`: (persona_id) → `persona`(persona_id)
- FK `exp_question_set_pre_interview_report_id_foreign_key`: (pre_interview_report_id) → `experienced_pre_interview_report`(pre_interview_report_id)
- FK `exp_question_set_kind_report_id_foreign_key`: (kind_report_id) → `experienced_interview_kind_report`(kind_report_id)
- FK `exp_question_set_base_question_set_id_foreign_key`: (base_question_set_id) → `experienced_question_set`(question_set_id)
- FK `exp_question_set_default_question_set_id_foreign_key`: (default_question_set_id) → `experienced_question_set`(question_set_id)
- 인덱스 `exp_question_set_applicant_number_agent_id_index`: (applicant_number, agent_id)
- 인덱스 `exp_question_set_agent_id_index`: (agent_id)
- 인덱스 `exp_question_set_generation_result_next_attempt_at_index`: (generation_result, next_attempt_at)
- 인덱스 `exp_question_set_pre_interview_report_id_index`: (pre_interview_report_id)
- 인덱스 `exp_question_set_kind_report_id_index`: (kind_report_id)
- 인덱스 `exp_question_set_base_question_set_id_index`: (base_question_set_id)
- 인덱스 `exp_question_set_persona_id_index`: (persona_id)
- 인덱스 `exp_question_set_default_question_set_id_index`: (default_question_set_id)
- 유니크 인덱스 `exp_question_set_current_unique`: (CASE WHEN is_current = 'Y' AND is_deleted = 'N' THEN applicant_number END, CASE WHEN is_current = 'Y' AND is_deleted = 'N' THEN agent_id END, CASE WHEN is_current = 'Y' AND is_deleted = 'N' THEN CASE WHEN default_question_set_id IS NOT NULL THEN persona_id ELSE '-' END END)
- CHECK `exp_question_set_check_1`: `(is_deleted IN ('Y', 'N'))`
- CHECK `exp_question_set_check_2`: `(REGEXP_LIKE(question_set_id, '^EQS[0-9]{16}$'))`
- CHECK `exp_question_set_check_5`: `(regeneration_scope IN ('ALL', 'SELECTED'))`
- CHECK `exp_question_set_check_6`: `((regeneration_scope = 'ALL' AND base_question_set_id IS NULL) OR (regeneration_scope = 'SELECTED' AND base_question_set_id IS NOT NULL))`
- CHECK `exp_question_set_check_7`: `(target_question_count BETWEEN 1 AND 10)`
- CHECK `exp_question_set_check_8`: `(generation_result IN ('RUNNING', 'RETRY', 'OK', 'SHORT', 'FALLBACK', 'FAILED'))`
- CHECK `exp_question_set_check_9`: `((generation_result = 'RETRY' AND next_attempt_at IS NOT NULL) OR (generation_result <> 'RETRY' AND next_attempt_at IS NULL))`
- CHECK `exp_question_set_check_10`: `(is_current = 'N' OR generation_result IN ('OK', 'SHORT', 'FALLBACK'))`
- CHECK `exp_question_set_check_11`: `(attempt_count >= 1)`
- CHECK `exp_question_set_check_12`: `(creation_cause IN ('FIRST', 'ATTACHMENT_CHANGED', 'MANUAL'))`
- CHECK `exp_question_set_check_13`: `(is_current IN ('Y', 'N'))`
- CHECK `exp_question_set_check_14`: `(default_question_set_id IS NULL OR persona_id IS NOT NULL)`

### 5.7 경력 면접 일정 · 면접 방 · 면접 후

<a id="experienced_follow_up_adoption"></a>

#### `experienced_follow_up_adoption`

경력 꼬리 질문 채택

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `employee_number` | 채택한 면접위원의 사번 | VARCHAR2(30 CHAR) | N | PK |  |
| 2 | `recommendation_id` | 어느 추천인가 | VARCHAR2(20 CHAR) | N | PK, FK | → experienced_follow_up_recommendation.recommendation_id |
| 3 | `created_at` | 등록일 | TIMESTAMP | N |  | 넣은 때 |
| 4 | `created_by` | 등록아이디 | VARCHAR2(30 CHAR) | N |  | 불러오기를 누른 관리자의 사번. 작업이 불러왔으면 SYSTEM |
| 5 | `is_deleted` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다 |
| 6 | `updated_at` | 수정일 | TIMESTAMP | N |  | 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |
| 7 | `updated_by` | 수정아이디 | VARCHAR2(30 CHAR) | N |  | 마지막으로 고친 사람의 사번(작업이면 SYSTEM). 처음 넣을 때는 등록아이디와 같다 |
| 8 | `adoption_method` | 채택 방법 CLICK(눌러서) · SPOKEN(말로 물어 저절로) | VARCHAR2(20 CHAR) | N |  |  |

- 기본 키: (`employee_number`, `recommendation_id`)
- FK `exp_follow_up_adoption_recommendation_id_foreign_key`: (recommendation_id) → `experienced_follow_up_recommendation`(recommendation_id)
- 인덱스 `exp_follow_up_adoption_employee_number_index`: (employee_number)
- CHECK `exp_follow_up_adoption_check_1`: `(is_deleted IN ('Y', 'N'))`
- CHECK `exp_follow_up_adoption_check_2`: `(adoption_method IN ('CLICK', 'SPOKEN'))`

<a id="experienced_follow_up_recommendation"></a>

#### `experienced_follow_up_recommendation`

경력 실시간 꼬리 질문 추천

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `recommendation_id` | 추천 ID | VARCHAR2(20 CHAR) | N | PK | EFR + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리. 예 EFR2026120500000001. 시퀀스 experienced_sequence |
| 2 | `created_at` | 등록일 | TIMESTAMP | N |  | 넣은 때 |
| 3 | `created_by` | 등록아이디 | VARCHAR2(30 CHAR) | N |  | 불러오기를 누른 관리자의 사번. 작업이 불러왔으면 SYSTEM |
| 4 | `is_deleted` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다 |
| 5 | `updated_at` | 수정일 | TIMESTAMP | N |  | 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |
| 6 | `updated_by` | 수정아이디 | VARCHAR2(30 CHAR) | N |  | 마지막으로 고친 사람의 사번(작업이면 SYSTEM). 처음 넣을 때는 등록아이디와 같다 |
| 7 | `agent_recommendation_key` | Agent가 실시간 이벤트에 붙인 추천 번호(예 f-3-1-0) | VARCHAR2(50 CHAR) | Y |  | 채택할 때 이 번호로 줄을 찾는다 |
| 8 | `ai_model_name` | AI 모델 이름 | VARCHAR2(100 CHAR) | Y |  | 추천을 만든 AI 모델 이름(Agent 가 저장 요청에 보낸 model. 12/14 설계 공통 규칙 B4, 2026-12-15) |
| 9 | `interview_session_id` | 어느 방의 추천인가 | VARCHAR2(20 CHAR) | N | FK | → experienced_interview_session.interview_session_id |
| 10 | `origin_kind` | 출처 | VARCHAR2(20 CHAR) | N |  | 출처 PREPARED(예상 꼬리 질문을 추천) · ANSWER(답변에서 새로 만듦). 코드 그룹 FOLLOW_UP_ORIGIN(codes.md 2.30, 2026-12-06) |
| 11 | `prepared_question_id` | 추천한 예상 꼬리 질문 | VARCHAR2(20 CHAR) | Y | FK | → experienced_question.question_id. PREPARED 일 때만 |
| 12 | `prompt_version` | 지시문 판 | VARCHAR2(30 CHAR) | Y |  | 추천을 만든 지시문 판(서버 글자 follow-up-v1. 2026-12-15) |
| 13 | `question_id` | 이어 묻는 질문 | VARCHAR2(20 CHAR) | Y | FK | → experienced_question.question_id. 모르면 NULL |
| 14 | `rationale` | 추천한 까닭 | VARCHAR2(500 CHAR) | Y |  |  |
| 15 | `recommendation_text` | 추천한 질문 글 | VARCHAR2(1000 CHAR) | N |  |  |
| 16 | `utterance_id` | 보고 만든 말 | VARCHAR2(20 CHAR) | Y | FK | → experienced_interview_utterance.utterance_id |

- 기본 키: (`recommendation_id`)
- FK `exp_follow_up_recommendation_interview_session_id_foreign_key`: (interview_session_id) → `experienced_interview_session`(interview_session_id)
- FK `exp_follow_up_recommendation_utterance_id_foreign_key`: (utterance_id) → `experienced_interview_utterance`(utterance_id)
- FK `exp_follow_up_recommendation_question_id_foreign_key`: (question_id) → `experienced_question`(question_id)
- FK `exp_follow_up_recommendation_prepared_question_id_foreign_key`: (prepared_question_id) → `experienced_question`(question_id)
- 인덱스 `exp_follow_up_recommendation_agent_key_index`: (interview_session_id, agent_recommendation_key)
- 인덱스 `exp_follow_up_recommendation_utterance_id_index`: (utterance_id)
- 인덱스 `exp_follow_up_recommendation_question_id_index`: (question_id)
- 인덱스 `exp_follow_up_recommendation_prepared_question_id_index`: (prepared_question_id)
- 유니크 인덱스 `exp_follow_up_recommendation_agent_key_unique`: (CASE WHEN agent_recommendation_key IS NOT NULL THEN interview_session_id END, agent_recommendation_key)
- 인덱스 `exp_follow_up_recommendation_interview_session_id_index`: (interview_session_id)
- CHECK `exp_follow_up_recommendation_check_1`: `(is_deleted IN ('Y', 'N'))`
- CHECK `exp_follow_up_recommendation_check_2`: `(REGEXP_LIKE(recommendation_id, '^EFR[0-9]{16}$'))`
- CHECK `exp_follow_up_recommendation_check_3`: `(origin_kind IN ('PREPARED', 'ANSWER'))`
- CHECK `exp_follow_up_recommendation_check_4`: `((origin_kind = 'PREPARED' AND prepared_question_id IS NOT NULL) OR (origin_kind = 'ANSWER' AND prepared_question_id IS NULL))`

<a id="experienced_interview_evaluation"></a>

#### `experienced_interview_evaluation`

경력 면접 평가

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `employee_number` | 적은 면접위원의 사번 | VARCHAR2(30 CHAR) | N | PK |  |
| 2 | `interview_id` | 어느 면접의 평가인가 | VARCHAR2(20 CHAR) | N | PK, FK | → experienced_interview_schedule.interview_id |
| 3 | `report_item_id` | 어느 리포트 항목의 평가인가 | VARCHAR2(20 CHAR) | N | PK, FK | → report_item.report_item_id. 리포트 항목은 지움 표시만 하므로 비지 않는다 |
| 4 | `created_at` | 등록일 | TIMESTAMP | N |  | 넣은 때 |
| 5 | `created_by` | 등록아이디 | VARCHAR2(30 CHAR) | N |  | 불러오기를 누른 관리자의 사번. 작업이 불러왔으면 SYSTEM |
| 6 | `is_deleted` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다 |
| 7 | `updated_at` | 수정일 | TIMESTAMP | N |  | 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |
| 8 | `updated_by` | 수정아이디 | VARCHAR2(30 CHAR) | N |  | 마지막으로 고친 사람의 사번(작업이면 SYSTEM). 처음 넣을 때는 등록아이디와 같다 |
| 9 | `evaluation_text` | 평가 글(1,000자까지) | VARCHAR2(1000 CHAR) | N |  |  |
| 10 | `report_item_name` | 처음 적은 때의 리포트 항목 이름(항목을 지워도 이 이름으로 보인다) | VARCHAR2(100 CHAR) | N |  |  |
| 11 | `report_item_sort_order` | 처음 적은 때의 리포트 항목 순서 | NUMBER(10,0) | N |  |  |

- 기본 키: (`employee_number`, `interview_id`, `report_item_id`)
- FK `exp_interview_evaluation_interview_id_foreign_key`: (interview_id) → `experienced_interview_schedule`(interview_id)
- FK `exp_interview_evaluation_report_item_id_foreign_key`: (report_item_id) → `report_item`(report_item_id)
- 인덱스 `exp_interview_evaluation_report_item_id_index`: (report_item_id)
- CHECK `exp_interview_evaluation_check_1`: `(is_deleted IN ('Y', 'N'))`

<a id="experienced_interview_report"></a>

#### `experienced_interview_report`

경력 AI 리포트

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `interview_id` | 기본 키 | VARCHAR2(20 CHAR) | N | PK, FK | 어느 면접의 리포트인가 → experienced_interview_schedule.interview_id(1 : 0..1) |
| 2 | `created_at` | 등록일 | TIMESTAMP | N |  | 넣은 때 |
| 3 | `created_by` | 등록아이디 | VARCHAR2(30 CHAR) | N |  | 불러오기를 누른 관리자의 사번. 작업이 불러왔으면 SYSTEM |
| 4 | `is_deleted` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다 |
| 5 | `updated_at` | 수정일 | TIMESTAMP | N |  | 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |
| 6 | `updated_by` | 수정아이디 | VARCHAR2(30 CHAR) | N |  | 마지막으로 고친 사람의 사번(작업이면 SYSTEM). 처음 넣을 때는 등록아이디와 같다 |
| 7 | `ai_model_name` | 만들 때 쓴 AI 모델 이름 | VARCHAR2(100 CHAR) | Y |  |  |
| 8 | `attempt_count` | 시도한 횟수 | NUMBER(3) | N |  | 처음 0 |
| 9 | `content` | 내용 | CLOB | Y |  | 리포트 전체(JSON 하나. 한 줄 제목 · 전체 의견 · 리포트 항목마다 잘 드러남 · 미흡 · 확인 안 됨 · 인용). 만들기 전이면 NULL |
| 10 | `failure_reason` | 마지막 실패 까닭 | VARCHAR2(1000 CHAR) | Y |  |  |
| 11 | `generated_at` | 다 만든 때 | TIMESTAMP | Y |  |  |
| 12 | `last_attempted_at` | 마지막으로 시도를 시작한 때 | TIMESTAMP | Y |  | 시작하기 전(PENDING)이면 NULL. 하는 중인 채로 오래 멈춘 작업을 찾는 데 쓴다(2절 11번) |
| 13 | `next_attempt_at` | 다음에 다시 시도할 때 | TIMESTAMP | Y |  | RETRY 일 때만 |
| 14 | `prompt_version` | 지시문 판 | VARCHAR2(30 CHAR) | Y |  | 만들 때 쓴 지시문 판(서버 글자 interview-report-v1. 12/14 설계 공통 규칙 B4, 2026-12-15) |
| 15 | `referenced_question_count` | 참고한 질문 수 | NUMBER(5) | Y |  |  |
| 16 | `report_status` | 상태 | VARCHAR2(20 CHAR) | N |  | 상태 PENDING(대기) · RUNNING(하는 중) · RETRY(다시 시도 기다림) · SUCCEEDED(됨) · FAILED(실패) · SKIPPED(하지 않음) |
| 17 | `skip_reason` | 만들지 않은 까닭 | VARCHAR2(30 CHAR) | Y |  | 만들지 않은 까닭 NO_AGENT(맞는 에이전트 없음) · AGENT_OFF(사용 여부 N) · LIVE_OFF(면접 AI 사용 여부 N). SKIPPED 일 때만 |

- 기본 키: (`interview_id`)
- FK `exp_interview_report_interview_id_foreign_key`: (interview_id) → `experienced_interview_schedule`(interview_id)
- 인덱스 `exp_interview_report_report_status_next_attempt_at_index`: (report_status, next_attempt_at)
- CHECK `exp_interview_report_check_1`: `(is_deleted IN ('Y', 'N'))`
- CHECK `exp_interview_report_check_2`: `(report_status IN ('PENDING', 'RUNNING', 'RETRY', 'SUCCEEDED', 'FAILED', 'SKIPPED'))`
- CHECK `exp_interview_report_check_3`: `(attempt_count >= 0)`
- CHECK `exp_interview_report_check_4`: `((report_status = 'RETRY' AND next_attempt_at IS NOT NULL) OR (report_status <> 'RETRY' AND next_attempt_at IS NULL))`
- CHECK `exp_interview_report_check_5`: `((report_status = 'SKIPPED' AND skip_reason IN ('NO_AGENT', 'AGENT_OFF', 'LIVE_OFF')) OR (report_status <> 'SKIPPED' AND skip_reason IS NULL))`

<a id="experienced_interview_schedule"></a>

#### `experienced_interview_schedule`

경력 면접 일정

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `interview_id` | 면접 키 | VARCHAR2(20 CHAR) | N | PK | 우리가 만든다. 화면 주소 · Agent 연결 · 면접 방 · 메모 · 평가 · 리포트 · 메일이 이 키를 쓴다(2026-12-05 사용자 "면접 키값을 우리가 만들어 사용하고 채용면접시스템에서 주는 건 기록용으로"). EIV + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리. 예 EIV2026120500000001. 시퀀스 experienced_sequence |
| 2 | `created_at` | 등록일 | TIMESTAMP | N |  | 넣은 때 |
| 3 | `created_by` | 등록아이디 | VARCHAR2(30 CHAR) | N |  | 불러오기를 누른 관리자의 사번. 작업이 불러왔으면 SYSTEM |
| 4 | `is_deleted` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다 |
| 5 | `updated_at` | 수정일 | TIMESTAMP | N |  | 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |
| 6 | `updated_by` | 수정아이디 | VARCHAR2(30 CHAR) | N |  | 마지막으로 고친 사람의 사번(작업이면 SYSTEM). 처음 넣을 때는 등록아이디와 같다 |
| 7 | `agent_id` | 맞춘 에이전트 | VARCHAR2(20 CHAR) | Y | FK | → agent.agent_id. 지원자의 유형 + 면접 종류 코드로 찾는다. 맞추지 못했으면 NULL |
| 8 | `applicant_number` | 지원자ID | VARCHAR2(20 CHAR) | N |  | 채용 시스템이 지원 한 건마다 새로 만든다(같은 사람이 다시 지원해도 새 ID. 2026-12-05 사용자) |
| 9 | `end_at` | 끝 시각(이 시각은 포함하지 않음) | TIMESTAMP | Y |  |  |
| 10 | `interview_kind_code` | 면접 종류 코드 | VARCHAR2(30 CHAR) | N |  | 경력 에이전트의 면접 종류 코드(agent.interview_kind_code)와 견준다 |
| 11 | `match_status` | 맞춘 결과 | VARCHAR2(20 CHAR) | N |  | 맞춘 결과 MATCHED(맞춤) · DUPLICATE(같은 지원자의 같은 면접 종류가 이미 있음) · UNKNOWN_KIND(그 유형에 없는 면접 종류) · NO_TYPE(지원자의 유형을 정하지 못함) · NO_APPLICANT(기본사항에 없는 지원자) |
| 12 | `place_name` | 장소 | VARCHAR2(100 CHAR) | Y |  |  |
| 13 | `schedule_number` | 채용 면접 시스템의 면접ID | VARCHAR2(30 CHAR) | N | UK | 기록용. 다시 불러올 때 같은 면접을 찾는 데만 쓴다 |
| 14 | `start_at` | 시작 시각(면접일 포함) | TIMESTAMP | N |  |  |

- 기본 키: (`interview_id`)
- FK `exp_interview_schedule_agent_id_foreign_key`: (agent_id) → `agent`(agent_id)
- 유니크 `exp_interview_schedule_source_unique`: (schedule_number)
- 인덱스 `exp_interview_schedule_applicant_number_index`: (applicant_number)
- 인덱스 `exp_interview_schedule_start_at_index`: (start_at)
- 인덱스 `exp_interview_schedule_agent_id_index`: (agent_id)
- 유니크 인덱스 `exp_interview_schedule_matched_unique`: (CASE WHEN match_status = 'MATCHED' AND is_deleted = 'N' THEN applicant_number END, CASE WHEN match_status = 'MATCHED' AND is_deleted = 'N' THEN agent_id END)
- CHECK `exp_interview_schedule_check_1`: `(is_deleted IN ('Y', 'N'))`
- CHECK `exp_interview_schedule_check_2`: `(REGEXP_LIKE(interview_id, '^EIV[0-9]{16}$'))`
- CHECK `exp_interview_schedule_check_3`: `(match_status IN ('MATCHED', 'DUPLICATE', 'UNKNOWN_KIND', 'NO_TYPE', 'NO_APPLICANT'))`
- CHECK `exp_interview_schedule_check_4`: `((match_status = 'MATCHED' AND agent_id IS NOT NULL) OR (match_status <> 'MATCHED' AND agent_id IS NULL))`
- CHECK `exp_interview_schedule_check_5`: `(end_at IS NULL OR end_at > start_at)`

<a id="experienced_interview_schedule_interviewer"></a>

#### `experienced_interview_schedule_interviewer`

경력 면접 일정 × 면접위원

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `employee_number` | 면접위원 사번 | VARCHAR2(30 CHAR) | N | PK | 이름 · 부서는 저장하지 않고 사용자 표에서 찾는다(없으면 -) |
| 2 | `interview_id` | 어느 면접인가 | VARCHAR2(20 CHAR) | N | PK, FK | → experienced_interview_schedule.interview_id |
| 3 | `created_at` | 등록일 | TIMESTAMP | N |  | 넣은 때 |
| 4 | `created_by` | 등록아이디 | VARCHAR2(30 CHAR) | N |  | 불러오기를 누른 관리자의 사번. 작업이 불러왔으면 SYSTEM |
| 5 | `is_deleted` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다 |
| 6 | `updated_at` | 수정일 | TIMESTAMP | N |  | 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |
| 7 | `updated_by` | 수정아이디 | VARCHAR2(30 CHAR) | N |  | 마지막으로 고친 사람의 사번(작업이면 SYSTEM). 처음 넣을 때는 등록아이디와 같다 |
| 8 | `knox_id` | 녹스아이디 | VARCHAR2(50 CHAR) | Y |  |  |

- 기본 키: (`employee_number`, `interview_id`)
- FK `exp_interview_schedule_interviewer_interview_id_foreign_key`: (interview_id) → `experienced_interview_schedule`(interview_id)
- 인덱스 `exp_interview_schedule_interviewer_employee_number_index`: (employee_number)
- CHECK `exp_interview_schedule_interviewer_check_1`: `(is_deleted IN ('Y', 'N'))`

<a id="experienced_interview_session"></a>

#### `experienced_interview_session`

경력 면접 방

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `interview_session_id` | 면접 방 ID | VARCHAR2(20 CHAR) | N | PK | ERM + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리. 예 ERM2026120500000001. 시퀀스 experienced_sequence |
| 2 | `created_at` | 등록일 | TIMESTAMP | N |  | 넣은 때 |
| 3 | `created_by` | 등록아이디 | VARCHAR2(30 CHAR) | N |  | 불러오기를 누른 관리자의 사번. 작업이 불러왔으면 SYSTEM |
| 4 | `is_deleted` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다 |
| 5 | `updated_at` | 수정일 | TIMESTAMP | N |  | 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |
| 6 | `updated_by` | 수정아이디 | VARCHAR2(30 CHAR) | N |  | 마지막으로 고친 사람의 사번(작업이면 SYSTEM). 처음 넣을 때는 등록아이디와 같다 |
| 7 | `ended_at` | 끝낸 때 | TIMESTAMP | Y |  |  |
| 8 | `ended_by` | 끝내기를 누른 면접위원의 사번 | VARCHAR2(30 CHAR) | Y |  |  |
| 9 | `interview_id` | 어느 면접의 방인가 | VARCHAR2(20 CHAR) | N | FK | → experienced_interview_schedule.interview_id(1 : 0..1) |
| 10 | `main_interviewer_employee_number` | 마이크를 맡은 면접위원(메인 면접위원)의 사번 | VARCHAR2(30 CHAR) | Y |  | 면접 AI를 쓰지 않거나 정하기 전이면 NULL |
| 11 | `session_status` | 상태 | VARCHAR2(20 CHAR) | N |  | 상태 CREATED(열었지만 시작 전) · LIVE(진행 중) · ENDED(끝남) |
| 12 | `speech_recognition_model_name` | 받아 적기에 쓴 음성 인식 모델 이름 | VARCHAR2(100 CHAR) | Y |  |  |
| 13 | `started_at` | 시작한 때 | TIMESTAMP | Y |  |  |
| 14 | `started_by` | 시작을 누른 면접위원의 사번 | VARCHAR2(30 CHAR) | Y |  |  |

- 기본 키: (`interview_session_id`)
- FK `exp_interview_session_interview_id_foreign_key`: (interview_id) → `experienced_interview_schedule`(interview_id)
- 인덱스 `exp_interview_session_interview_id_index`: (interview_id)
- 유니크 인덱스 `exp_interview_session_schedule_unique`: (CASE WHEN is_deleted = 'N' THEN interview_id END)
- CHECK `exp_interview_session_check_1`: `(is_deleted IN ('Y', 'N'))`
- CHECK `exp_interview_session_check_2`: `(REGEXP_LIKE(interview_session_id, '^ERM[0-9]{16}$'))`
- CHECK `exp_interview_session_check_3`: `(session_status IN ('CREATED', 'LIVE', 'ENDED'))`
- CHECK `exp_interview_session_check_4`: `(started_at IS NOT NULL OR session_status = 'CREATED')`
- CHECK `exp_interview_session_check_5`: `(ended_at IS NOT NULL OR session_status <> 'ENDED')`

<a id="experienced_interview_utterance"></a>

#### `experienced_interview_utterance`

경력 받아 적은 말

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `utterance_id` | 받아 적은 말 ID | VARCHAR2(20 CHAR) | N | PK | EUT + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리. 예 EUT2026120500000001. 시퀀스 experienced_sequence |
| 2 | `created_at` | 등록일 | TIMESTAMP | N |  | 넣은 때 |
| 3 | `created_by` | 등록아이디 | VARCHAR2(30 CHAR) | N |  | 불러오기를 누른 관리자의 사번. 작업이 불러왔으면 SYSTEM |
| 4 | `is_deleted` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다 |
| 5 | `updated_at` | 수정일 | TIMESTAMP | N |  | 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |
| 6 | `updated_by` | 수정아이디 | VARCHAR2(30 CHAR) | N |  | 마지막으로 고친 사람의 사번(작업이면 SYSTEM). 처음 넣을 때는 등록아이디와 같다 |
| 7 | `end_offset_milliseconds` | 방을 시작한 때부터 말이 끝난 때까지(1/1000초) | NUMBER(10) | Y |  |  |
| 8 | `interview_session_id` | 어느 방의 말인가 | VARCHAR2(20 CHAR) | N | FK, UK | → experienced_interview_session.interview_session_id |
| 9 | `question_id` | 어느 질문에 대한 말인가 | VARCHAR2(20 CHAR) | Y | FK | → experienced_question.question_id. 모르면 NULL |
| 10 | `raw_text` | 받아 적은 그대로의 글 | VARCHAR2(1000 CHAR) | Y |  | 1000자를 넘으면 받아 적는 쪽이 다음 토막으로 나눈다 |
| 11 | `refined_text` | 다듬은 글 | VARCHAR2(1000 CHAR) | Y |  | 다듬기 전이면 NULL |
| 12 | `sequence_number` | 방 · 출처 안의 순번(1부터) | NUMBER(10,0) | N | UK |  |
| 13 | `speaker` | 말한 사람 | VARCHAR2(20 CHAR) | N |  | 말한 사람 INTERVIEWER(면접위원) · CANDIDATE(지원자) · UNKNOWN(미확인) |
| 14 | `speaker_method` | 말한 사람 판정 방법 | VARCHAR2(20 CHAR) | Y |  | 말한 사람을 어떻게 알아냈나 MANUAL · QUESTION_MATCH · RULE · LLM · CHANNEL. 코드 그룹 SPEAKER_METHOD(codes.md 2.31, 2026-12-06) |
| 15 | `start_offset_milliseconds` | 방을 시작한 때부터 말이 시작된 때까지(1/1000초) | NUMBER(10) | Y |  |  |
| 16 | `transcript_source` | 어느 받아 적기의 결과인가 | VARCHAR2(10 CHAR) | N | UK | LIVE(면접 중 실시간) · POST(면접 뒤 전체 음성을 다시 받아 적음) (결정, 2026-12-05 사용자 "권장대로 하자") |

- 기본 키: (`utterance_id`)
- FK `exp_interview_utterance_interview_session_id_foreign_key`: (interview_session_id) → `experienced_interview_session`(interview_session_id)
- FK `exp_interview_utterance_question_id_foreign_key`: (question_id) → `experienced_question`(question_id)
- 유니크 `exp_interview_utterance_order_unique`: (interview_session_id, transcript_source, sequence_number)
- 인덱스 `exp_interview_utterance_question_id_index`: (question_id)
- CHECK `exp_interview_utterance_check_1`: `(is_deleted IN ('Y', 'N'))`
- CHECK `exp_interview_utterance_check_2`: `(REGEXP_LIKE(utterance_id, '^EUT[0-9]{16}$'))`
- CHECK `exp_interview_utterance_check_3`: `(transcript_source IN ('LIVE', 'POST'))`
- CHECK `exp_interview_utterance_check_4`: `(speaker IN ('INTERVIEWER', 'CANDIDATE', 'UNKNOWN'))`
- CHECK `exp_interview_utterance_check_5`: `(speaker_method IS NULL OR speaker_method IN ('MANUAL', 'QUESTION_MATCH', 'RULE', 'LLM', 'CHANNEL'))`

<a id="experienced_interviewer_memo"></a>

#### `experienced_interviewer_memo`

경력 면접위원 메모

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `employee_number` | 쓴 면접위원의 사번 | VARCHAR2(30 CHAR) | N | PK | 그 면접의 면접위원만 |
| 2 | `interview_id` | 어느 면접의 메모인가 | VARCHAR2(20 CHAR) | N | PK, FK | → experienced_interview_schedule.interview_id |
| 3 | `created_at` | 등록일 | TIMESTAMP | N |  | 넣은 때 |
| 4 | `created_by` | 등록아이디 | VARCHAR2(30 CHAR) | N |  | 불러오기를 누른 관리자의 사번. 작업이 불러왔으면 SYSTEM |
| 5 | `is_deleted` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다 |
| 6 | `updated_at` | 수정일 | TIMESTAMP | N |  | 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |
| 7 | `updated_by` | 수정아이디 | VARCHAR2(30 CHAR) | N |  | 마지막으로 고친 사람의 사번(작업이면 SYSTEM). 처음 넣을 때는 등록아이디와 같다 |
| 8 | `memo_text` | 메모 | CLOB | Y |  | 다 지우면 NULL |

- 기본 키: (`employee_number`, `interview_id`)
- FK `exp_interviewer_memo_interview_id_foreign_key`: (interview_id) → `experienced_interview_schedule`(interview_id)
- CHECK `exp_interviewer_memo_check_1`: `(is_deleted IN ('Y', 'N'))`

<a id="experienced_mail_delivery"></a>

#### `experienced_mail_delivery`

경력 메일 발송

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `employee_number` | 받는 면접위원의 사번 | VARCHAR2(30 CHAR) | N | PK |  |
| 2 | `interview_id` | 어느 리포트의 메일인가 | VARCHAR2(20 CHAR) | N | PK, FK | → experienced_interview_report.interview_id |
| 3 | `created_at` | 등록일 | TIMESTAMP | N |  | 넣은 때 |
| 4 | `created_by` | 등록아이디 | VARCHAR2(30 CHAR) | N |  | 불러오기를 누른 관리자의 사번. 작업이 불러왔으면 SYSTEM |
| 5 | `is_deleted` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다 |
| 6 | `updated_at` | 수정일 | TIMESTAMP | N |  | 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |
| 7 | `updated_by` | 수정아이디 | VARCHAR2(30 CHAR) | N |  | 마지막으로 고친 사람의 사번(작업이면 SYSTEM). 처음 넣을 때는 등록아이디와 같다 |
| 8 | `attempt_count` | 시도한 횟수 | NUMBER(3) | N |  | 처음 0 |
| 9 | `delivery_status` | 상태(AI 리포트와 같은 여섯 값) | VARCHAR2(20 CHAR) | N |  |  |
| 10 | `failure_reason` | 마지막 실패 까닭(예: 받는 사람의 메일 주소를 찾을 수 없습니다) | VARCHAR2(1000 CHAR) | Y |  |  |
| 11 | `last_attempted_at` | 마지막으로 시도를 시작한 때 | TIMESTAMP | Y |  | 시작하기 전(PENDING)이면 NULL. 하는 중인 채로 오래 멈춘 작업을 찾는 데 쓴다(2절 11번) |
| 12 | `next_attempt_at` | 다음에 다시 시도할 때 | TIMESTAMP | Y |  | RETRY 일 때만 |
| 13 | `recipient_email` | 보낸 주소 | VARCHAR2(200 CHAR) | Y |  | 보낼 때 사용자 표에서 읽어 남긴다 |
| 14 | `sent_at` | 보낸 때 | TIMESTAMP | Y |  |  |

- 기본 키: (`employee_number`, `interview_id`)
- FK `exp_mail_delivery_interview_id_foreign_key`: (interview_id) → `experienced_interview_report`(interview_id)
- 인덱스 `exp_mail_delivery_delivery_status_next_attempt_at_index`: (delivery_status, next_attempt_at)
- 인덱스 `exp_mail_delivery_employee_number_index`: (employee_number)
- CHECK `exp_mail_delivery_check_1`: `(is_deleted IN ('Y', 'N'))`
- CHECK `exp_mail_delivery_check_2`: `(delivery_status IN ('PENDING', 'RUNNING', 'RETRY', 'SUCCEEDED', 'FAILED', 'SKIPPED'))`
- CHECK `exp_mail_delivery_check_3`: `(attempt_count >= 0)`
- CHECK `exp_mail_delivery_check_4`: `((delivery_status = 'RETRY' AND next_attempt_at IS NOT NULL) OR (delivery_status <> 'RETRY' AND next_attempt_at IS NULL))`

<a id="experienced_question_asked_mark"></a>

#### `experienced_question_asked_mark`

경력 물었음 표시

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `asked_mark_id` | 물었음 표시 ID | VARCHAR2(20 CHAR) | N | PK | EAM + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리. 예 EAM2026120500000001. 시퀀스 experienced_sequence |
| 2 | `created_at` | 등록일 | TIMESTAMP | N |  | 넣은 때 |
| 3 | `created_by` | 등록아이디 | VARCHAR2(30 CHAR) | N |  | 불러오기를 누른 관리자의 사번. 작업이 불러왔으면 SYSTEM |
| 4 | `is_deleted` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다 |
| 5 | `updated_at` | 수정일 | TIMESTAMP | N |  | 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |
| 6 | `updated_by` | 수정아이디 | VARCHAR2(30 CHAR) | N |  | 마지막으로 고친 사람의 사번(작업이면 SYSTEM). 처음 넣을 때는 등록아이디와 같다 |
| 7 | `asked_at_sequence_number` | 표시한 때의 받아 적은 말 순번 | NUMBER(10,0) | Y |  |  |
| 8 | `employee_number` | 표시한 면접위원의 사번 | VARCHAR2(30 CHAR) | N |  |  |
| 9 | `question_id` | 물은 준비된 질문 · 예상 꼬리 질문 | VARCHAR2(20 CHAR) | Y | FK | → experienced_question.question_id |
| 10 | `recommendation_id` | 물은 꼬리 질문(답변에서 만든 것) | VARCHAR2(20 CHAR) | Y | FK | → experienced_follow_up_recommendation.recommendation_id |

- 기본 키: (`asked_mark_id`)
- FK `exp_question_asked_mark_question_id_foreign_key`: (question_id) → `experienced_question`(question_id)
- FK `exp_question_asked_mark_recommendation_id_foreign_key`: (recommendation_id) → `experienced_follow_up_recommendation`(recommendation_id)
- 인덱스 `exp_question_asked_mark_question_index`: (employee_number, question_id)
- 인덱스 `exp_question_asked_mark_recommendation_index`: (employee_number, recommendation_id)
- 인덱스 `exp_question_asked_mark_question_id_index`: (question_id)
- 인덱스 `exp_question_asked_mark_recommendation_id_index`: (recommendation_id)
- 유니크 인덱스 `exp_question_asked_mark_question_unique`: (CASE WHEN question_id IS NOT NULL THEN employee_number END, question_id)
- 유니크 인덱스 `exp_question_asked_mark_recommendation_unique`: (CASE WHEN recommendation_id IS NOT NULL THEN employee_number END, recommendation_id)
- 인덱스 `exp_question_asked_mark_employee_number_index`: (employee_number)
- CHECK `exp_question_asked_mark_check_1`: `(is_deleted IN ('Y', 'N'))`
- CHECK `exp_question_asked_mark_check_2`: `(REGEXP_LIKE(asked_mark_id, '^EAM[0-9]{16}$'))`
- CHECK `exp_question_asked_mark_check_3`: `((question_id IS NOT NULL AND recommendation_id IS NULL) OR (question_id IS NULL AND recommendation_id IS NOT NULL))`

