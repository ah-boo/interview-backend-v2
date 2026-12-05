# DSInterview DB 설계

> 마지막 갱신: 2026-12-05(페르소나 배지 색을 코드 그룹 `BADGE_COLOR` 로 · 코드 값 · 그룹 코드 30자. 백엔드 수정 목록 `handoff-db-design-from-backend-20261205.md` 반영)
>
> 설계가 끝난 DB만 적는다. 표를 하나 정할 때마다 1절 · 2절 · 3절을 함께 고친다.
>
> 전체 표와 표 사이의 관계는 먼저 같은 폴더의 `db-entity-erd.md`(엔티티 정의와 ERD)에서 정하고, 이 문서에는 상세 설계를 적는다(2026-12-01 사용자 지시로 순서를 바꿈). 개발 규칙과 아직 정하지 않은 것은 같은 폴더의 `db-rules.md` 에 있다. `docs/db-erd.md` 는 처음 초안이라 참고만 한다.
>
> - 대상 DB는 **Oracle 19c** 다(2026-12-01 사용자 확인). 이름은 128자까지 쓸 수 있다.
> - **번호 칸 `id` 는 다른 표가 가리키는 표에만 둔다**(2026-12-02 사용자 결정, Oracle 기준으로 다시 정함). 다른 표가 가리키는 표, 지난 것을 남겨 같은 키로 줄이 여럿인 표, 받은 키가 바뀌거나 형식을 모르는 표가 여기에 든다. 받은 키가 있고 아무도 가리키지 않는 표(원본 · 이어 주는 표 · 면접 종류마다 한 줄인 설정)는 `id` 없이 받은 키를 기본 키로 쓴다. 쓰이지 않는 기본 키 인덱스를 만들지 않기 위해서다.
> - **번호는 표마다 시퀀스로 매긴다**(2026-12-02 사용자 결정). 이름은 `표_sequence`, `INCREMENT BY 50`. `id` 칸의 기본값이 그 시퀀스의 다음 값(`DEFAULT 표_sequence.NEXTVAL`)이라 SQL로 줄을 넣을 때 번호를 적지 않아도 된다. 개발팀 코드(JPA)는 같은 시퀀스에서 50개씩 받아 쓰므로(`allocationSize = 50`) 여러 줄을 한 번에 저장할 수 있다. IDENTITY를 쓰면 이 일괄 저장이 꺼진다. 한 번에 받는 수를 바꾸면 시퀀스와 코드를 함께 고친다. 번호는 1, 51, 101 … 처럼 건너뛸 수 있다.
> - 제약 이름은 약어 없이 `표_primary_key`, `표_칸_unique`, `표_칸_check`, `표_칸_foreign_key`, 인덱스는 `표_칸_index` 로 붙인다.
> - 외래 키: **우리 표끼리는 건다**(예 `permission_id`, `upload_id`). 사내 표(유저 · 부서)로는 걸지 않는다 **(임시)**. 접수번호처럼 글자로 잇는 곳도 걸지 않는다.
> - **외래 키 칸의 인덱스**(2026-12-04 사용자가 권장안대로 정함): 가리켜지는 줄을 지우는 일이 있거나 그 칸으로 찾는 화면이 있으면, 외래 키 칸이 앞에 오는 인덱스(기본 키 · 유니크 · 인덱스 가운데 하나)를 둔다. Oracle은 가리켜지는 줄을 지울 때 가리키는 표를 찾아보는데, 인덱스가 없으면 그 표를 처음부터 끝까지 읽고 그동안 그 표 전체를 잠가 다른 쓰기를 막는다. 가리켜지는 줄을 지우지 않고 그 칸으로 찾지도 않는 외래 키에는 두지 않는다(올린 기록을 가리키는 `upload_id` 11곳, `applicant.applicant_type_id`). 올린 기록이나 유형을 지우는 일을 만들면 그때 인덱스를 더한다(`db-rules.md` 0절 14번).
> - 생성 스크립트: 같은 폴더의 `db-schema-oracle.sql`. 이 문서의 표별 설명에서 `node tools/db/build-oracle-ddl.js` 로 만든다. 표를 고치면 이 도구의 제약 목록도 함께 고치고 다시 만든다.
> - 형식은 Oracle 기준으로 적는다(PoC와 같은 DB). **시간은 `TIMESTAMP`, 글자는 `VARCHAR2`** 로 쓴다(2026-12-01 사용자 결정). 날짜만 필요한 값도 `TIMESTAMP` 로 둔다. 예 · 아니오 값(사용 여부 등)은 `VARCHAR2(1 CHAR)` 에 `Y` · `N` 으로 저장한다(2026-12-01 사용자 결정. 화면의 Y · N과 같게). 예외: 한글 약 1,300자(4,000바이트)를 넘을 수 있는 긴 글(에세이 · 상세 설명 등)은 `CLOB` 으로 둔다(2026-12-01 사용자 결정). 일이 없는 년월('2024-03')은 시간이 아니므로 `VARCHAR2(7 CHAR)` 글자로 둔다.
> - 지원자 원본(받은 정보)은 **신입 · 경력을 나눠** 저장한다. 들어오는 길(신입은 엑셀, 경력은 채용 시스템)과 키(접수번호 · 지원자ID)와 칸이 다르기 때문이다. 면접 · 질문 · 사전 리포트 · 면접 방 · 리포트는 신입 · 경력 공통의 지원자 표(`applicant`) 하나를 가리키게 한다(2026-12-01 사용자 결정).
> - 표별 설명의 `NULL` 열은 그 칸에 NULL을 허용하는지다. `Y` = 허용, `N` = 반드시 채움(NOT NULL). 값이 없는 것은 "빈칸"이라 하지 않고 `NULL` 이라고 쓴다(2026-12-01 사용자 결정).
> - **모든 표에 등록일 `created_at`(TIMESTAMP, NOT NULL)과 등록자 `created_by`(VARCHAR2(30 CHAR), 사번)를 둔다**(2026-12-01 사용자 결정). 시스템이 넣은 줄(설치할 때의 처음 값, 일정으로 받은 권한)은 등록자가 NULL이다.
> - 표 · 칸 이름은 약어를 쓰지 않는다. 번호 칸은 `id` 라고 쓴다(2026-12-01). 다른 표의 번호를 가리키는 칸은 `가리키는 표_id` 다.
> - 이미 있는 표(사내 유저 표 `USER` · 부서 표 `DEPARTMENT`)는 이 문서에서 설계하지 않는다. 연결하는 모습만 그림에 보인다.
> - **(임시)** 라고 적은 것은 확인을 받기 전에 권장안으로 넣은 것이다. 확인되면 표시를 뗀다.
> - **고친 일시 · 고친 사람**(`updated_at` · `updated_by`)은 화면에서 줄을 고치는 표에만 둔다. 지우고 다시 넣는 표(지원자 원본 등)와 고치지 않는 표에는 두지 않는다(2026-12-02 사용자가 권장안대로 정함).
> - **코드 값**(상태 · 구분처럼 정해진 값)은 `VARCHAR2` 영문 코드로 저장한다. 한국어 이름 · 순서 · 배지 색은 **공통 코드 표 둘**(`common_code_group` · `common_code`, 3.59 · 3.60)에 둔다(2026-12-03 사용자 결정. 2026-12-02의 "공통 코드 표를 두지 않는다"를 바꿨다). 관리자가 화면에서 코드 그룹을 더하고, 어느 그룹에나 코드를 더한다(2026-12-03 사용자 결정). 프로그램이 값을 보고 동작하는 칸은 허용 값을 지금처럼 `CHECK (칸 IN (...))` 로도 막는다(2026-12-03 사용자가 권장안대로 정함. 그런 그룹에 화면에서 더한 코드는 프로그램과 제약을 함께 고쳐야 쓰인다 **(임시)**). 관리자가 늘리는 목록 가운데 딸린 설정이 있는 것(유형 · 면접 종류 · 페르소나)은 코드가 아니라 표다.
> - **지우기**: 지난 것을 남기기로 정한 곳(사전 리포트 · 질문 묶음의 "지금 쓰는지", 공통 코드의 사용 여부)만 남기고, 나머지는 줄을 실제로 지운다. "지움 표시" 칸을 따로 두지 않는다(2026-12-02 사용자가 권장안대로 정함). **다만 신입 채용 시즌(`new_grad_recruitment`)에는 삭제 유무 · 삭제일 칸을 둔다**(2026-12-03 사용자 결정). 시즌을 지우면 시즌 한 줄에만 표시하고, 그 아래 신입 지원자 · 일정 · 질문의 줄은 그대로 두되 어디에도 보이지 않는다(3.2a).
> - **신입은 채용 시즌 아래에 있다**(2026-12-03 사용자 결정): 신입 지원자 정보 여덟 표 · 지원자 파일을 올린 기록 · 신입 면접 일정 표 넷은 `recruitment_id` 로 채용 시즌(3.2a)을 가리키고, 공통 지원자(3.24)는 신입이면 `new_grad_recruitment_id` 를 가진다. 같은 접수번호가 다른 채용 시즌에 있을 수 있다. 경력은 채용 시즌이 없다.
> - **설계 순서**: 다른 표가 많이 가리키는 표부터 한다. 에이전트 설정 → 페르소나 → 지원자와 면접 → 사전 리포트 · 질문 → 신입 일정 → 경력 지원자 · 첨부파일 → 경력 일정(2026-12-02 사용자가 권장안대로 정함).

## 1. ERD

### 1.1 사람과 권한

권한은 개인(사번)이나 부서(부서 코드)에 연결한다. 연결 한 줄은 둘 가운데 하나만 가리킨다. 사내 표로는 외래 키를 걸지 않으므로 점선이다. 그림의 `USER` · `DEPARTMENT` 는 이미 있는 사내 유저 표 · 부서 표다(2026-12-01 사용자 확인). 키 칸 이름은 받아서 고친다 **(임시)**.

```mermaid
erDiagram
    permission ||--o{ permission_assignment : "permission_id"
    USER |o..o{ permission_assignment : "employee_number"
    DEPARTMENT |o..o{ permission_assignment : "department_code"
    DEPARTMENT ||..o{ USER : "department_code"

    permission {
        NUMBER id PK
        VARCHAR2 permission_code UK
        VARCHAR2 permission_name
        VARCHAR2 description
        NUMBER sort_order
        VARCHAR2 is_enabled
        TIMESTAMP created_at
        VARCHAR2 created_by
        TIMESTAMP updated_at
        VARCHAR2 updated_by
    }
    permission_assignment {
        NUMBER id PK
        NUMBER permission_id FK
        VARCHAR2 employee_number FK "개인일 때만"
        VARCHAR2 department_code FK "부서일 때만"
        VARCHAR2 grant_source
        TIMESTAMP start_at
        TIMESTAMP end_at
        TIMESTAMP created_at
        VARCHAR2 created_by
        TIMESTAMP updated_at
        VARCHAR2 updated_by
    }
    USER {
        VARCHAR2 employee_number PK "이미 있는 표"
        VARCHAR2 department_code
    }
    DEPARTMENT {
        VARCHAR2 department_code PK "이미 있는 표"
    }
```

### 1.2 신입 지원자 정보 등록

관리자가 올린 엑셀 파일 8개(정보 하나 = 파일 하나)를 받은 구조대로 줄 단위로 저장한다. 모든 줄은 채용 시즌 하나에 속하고(`recruitment_id`, 2026-12-03), 줄마다 어느 파일에서 왔는지(`upload_id`)를 남긴다. 기본사항과 나머지 일곱 표는 (채용 시즌, 접수번호(`applicant_number`))로 이어지고, 외래 키는 걸지 않는다(점선). 나머지 일곱 표는 기본사항보다 먼저 올라올 수 있어 기본사항이 없을 수도 있다. 그림에는 키 칸만 보이고, 칸 전체는 3절에 있다.

```mermaid
erDiagram
    new_grad_recruitment ||--o{ new_grad_applicant_upload : "recruitment_id"
    new_grad_recruitment ||--o{ new_grad_applicant : "recruitment_id"
    new_grad_recruitment ||--o{ new_grad_applicant_education : "recruitment_id"
    new_grad_recruitment ||--o{ new_grad_applicant_course : "recruitment_id"
    new_grad_recruitment ||--o{ new_grad_applicant_certificate : "recruitment_id"
    new_grad_recruitment ||--o{ new_grad_applicant_award : "recruitment_id"
    new_grad_recruitment ||--o{ new_grad_applicant_activity : "recruitment_id"
    new_grad_recruitment ||--o{ new_grad_applicant_career : "recruitment_id"
    new_grad_recruitment ||--o{ new_grad_applicant_essay : "recruitment_id"
    new_grad_applicant_upload ||--o{ new_grad_applicant : "upload_id"
    new_grad_applicant_upload ||--o{ new_grad_applicant_education : "upload_id"
    new_grad_applicant_upload ||--o{ new_grad_applicant_course : "upload_id"
    new_grad_applicant_upload ||--o{ new_grad_applicant_certificate : "upload_id"
    new_grad_applicant_upload ||--o{ new_grad_applicant_award : "upload_id"
    new_grad_applicant_upload ||--o{ new_grad_applicant_activity : "upload_id"
    new_grad_applicant_upload ||--o{ new_grad_applicant_career : "upload_id"
    new_grad_applicant_upload ||--o{ new_grad_applicant_essay : "upload_id"
    new_grad_applicant |o..o{ new_grad_applicant_education : "recruitment_id + applicant_number"
    new_grad_applicant |o..o{ new_grad_applicant_course : "recruitment_id + applicant_number"
    new_grad_applicant |o..o{ new_grad_applicant_certificate : "recruitment_id + applicant_number"
    new_grad_applicant |o..o{ new_grad_applicant_award : "recruitment_id + applicant_number"
    new_grad_applicant |o..o{ new_grad_applicant_activity : "recruitment_id + applicant_number"
    new_grad_applicant |o..o{ new_grad_applicant_career : "recruitment_id + applicant_number"
    new_grad_applicant |o..o| new_grad_applicant_essay : "recruitment_id + applicant_number"

    new_grad_recruitment {
        NUMBER id PK
        VARCHAR2 recruitment_name
        NUMBER recruitment_year
        VARCHAR2 recruitment_half
        VARCHAR2 status
        VARCHAR2 is_deleted
        VARCHAR2 deleted_date
    }
    new_grad_applicant_upload {
        NUMBER id PK
        NUMBER recruitment_id FK
        VARCHAR2 information_kind
        VARCHAR2 file_name
        TIMESTAMP created_at
        VARCHAR2 created_by
    }
    new_grad_applicant {
        NUMBER recruitment_id PK, FK
        VARCHAR2 applicant_number PK
        NUMBER upload_id FK
        VARCHAR2 name
        VARCHAR2 applicant_type
    }
    new_grad_applicant_education {
        NUMBER recruitment_id PK, FK
        VARCHAR2 applicant_number PK
        NUMBER sequence_number PK
        NUMBER upload_id FK
    }
    new_grad_applicant_course {
        NUMBER recruitment_id PK, FK
        VARCHAR2 applicant_number PK
        NUMBER sequence_number PK
        NUMBER upload_id FK
    }
    new_grad_applicant_certificate {
        NUMBER recruitment_id PK, FK
        VARCHAR2 applicant_number PK
        NUMBER sequence_number PK
        NUMBER upload_id FK
    }
    new_grad_applicant_award {
        NUMBER recruitment_id PK, FK
        VARCHAR2 applicant_number PK
        NUMBER sequence_number PK
        NUMBER upload_id FK
    }
    new_grad_applicant_activity {
        NUMBER recruitment_id PK, FK
        VARCHAR2 applicant_number PK
        NUMBER sequence_number PK
        NUMBER upload_id FK
    }
    new_grad_applicant_career {
        NUMBER recruitment_id PK, FK
        VARCHAR2 applicant_number PK
        NUMBER sequence_number PK
        NUMBER upload_id FK
    }
    new_grad_applicant_essay {
        NUMBER recruitment_id PK, FK
        VARCHAR2 applicant_number PK
        NUMBER upload_id FK
    }
```

### 1.3 에이전트 설정 · 페르소나

유형 아래에 면접 종류가 매달리고, 면접 종류 하나가 에이전트 하나다. 질문 준비 · 꼬리 질문 추천 · 리포트 작성은 면접 종류마다 한 줄이다(1 : 1). 질문 유형은 질문 준비에, 리포트 항목은 리포트 작성에 매달린다. 질문 준비는 페르소나를 가리키지 않는다(2026-12-03 기본 페르소나를 없앰). 그림에는 키 칸만 보이고, 칸 전체는 3절에 있다.

```mermaid
erDiagram
    applicant_type ||--o{ interview_kind : "applicant_type_id"
    interview_kind ||--|| question_generation_setting : "interview_kind_id"
    question_generation_setting ||--o{ question_type : "question_generation_setting_id"
    interview_kind ||--|| follow_up_setting : "interview_kind_id"
    interview_kind ||--|| report_setting : "interview_kind_id"
    report_setting ||--o{ report_item : "report_setting_id"

    applicant_type {
        NUMBER id PK
        VARCHAR2 track
        VARCHAR2 applicant_type_code UK
        VARCHAR2 applicant_type_name
    }
    interview_kind {
        NUMBER id PK
        NUMBER applicant_type_id FK
        VARCHAR2 interview_kind_code
        VARCHAR2 interview_kind_name
        VARCHAR2 is_ai_enabled
        VARCHAR2 is_enabled
    }
    question_generation_setting {
        NUMBER interview_kind_id PK, FK
        NUMBER max_question_count
        NUMBER expected_follow_up_count
    }
    question_type {
        NUMBER id PK
        NUMBER question_generation_setting_id FK
        NUMBER priority_order
        VARCHAR2 question_type_name
        VARCHAR2 target_kind
    }
    follow_up_setting {
        NUMBER interview_kind_id PK, FK
        NUMBER recommendation_count
    }
    report_setting {
        NUMBER interview_kind_id PK, FK
    }
    report_item {
        NUMBER id PK
        NUMBER report_setting_id FK
        NUMBER sort_order
        VARCHAR2 item_name
    }
    persona {
        NUMBER id PK
        VARCHAR2 persona_name UK
        VARCHAR2 is_enabled
    }
```

### 1.4 지원자와 면접 · 사전 리포트 · 질문

지원자를 올리거나 가져오면 공통 지원자 한 줄과 그 유형의 면접 종류마다 면접 한 줄을 만든다. 사전 리포트는 지원자마다, 질문 묶음은 면접 × 만든 쪽(기본 / 면접위원)마다 만들고, 다시 만들면 지난 것을 남긴다. 기본 묶음을 만들 때 질문 유형마다 대상 조건에 해당하는지 판단한 결과를 남긴다. 신입 · 경력 원본과는 (구분, 원본 키) 글자로 잇는다(점선). 신입은 채용 시즌도 함께 본다: 공통 지원자의 (`new_grad_recruitment_id`, `applicant_number`) = 신입 기본사항의 (`recruitment_id`, `applicant_number`)(2026-12-03). 신입은 기본사항을 올리면 늘 공통 지원자를 만들고(1 : 1), 경력은 경력유형을 모르면 만들지 않는다(1 : 0..1).

```mermaid
erDiagram
    applicant_type ||--o{ applicant : "applicant_type_id"
    new_grad_recruitment |o--o{ applicant : "new_grad_recruitment_id"
    new_grad_applicant ||..|| applicant : "new_grad_recruitment_id + applicant_number"
    experienced_applicant ||..o| applicant : "applicant_number"
    applicant ||--o{ interview : "applicant_id"
    interview_kind ||--o{ interview : "interview_kind_id"
    applicant ||--o{ pre_interview_report : "applicant_id"
    interview ||--o{ interview_question_set : "interview_id"
    pre_interview_report |o--o{ interview_question_set : "pre_interview_report_id"
    persona |o--o{ interview_question_set : "persona_id"
    USER |o..o{ interview_question_set : "interviewer_employee_number"
    interview_question_set ||--o{ interview_question : "interview_question_set_id"
    question_type |o--o{ interview_question : "question_type_id"
    interview_question |o--o{ interview_question : "parent_question_id"
    interview_question_set ||--o{ question_type_judgment : "interview_question_set_id"
    question_type |o--o{ question_type_judgment : "question_type_id"

    applicant {
        NUMBER id PK
        VARCHAR2 track
        NUMBER new_grad_recruitment_id FK
        VARCHAR2 applicant_number
        NUMBER applicant_type_id FK
    }
    interview {
        NUMBER id PK
        NUMBER applicant_id FK
        NUMBER interview_kind_id FK
        TIMESTAMP interview_at
    }
    pre_interview_report {
        NUMBER id PK
        NUMBER applicant_id FK
        VARCHAR2 generation_status
        VARCHAR2 is_current
        VARCHAR2 needs_regeneration
    }
    interview_question_set {
        NUMBER id PK
        NUMBER interview_id FK
        VARCHAR2 creator_kind
        VARCHAR2 interviewer_employee_number
        NUMBER persona_id FK
        NUMBER pre_interview_report_id FK
        NUMBER base_question_set_id FK
        VARCHAR2 regeneration_scope
        VARCHAR2 generation_result
        VARCHAR2 is_current
    }
    interview_question {
        NUMBER id PK
        NUMBER interview_question_set_id FK
        NUMBER parent_question_id FK
        NUMBER question_type_id FK
        NUMBER copied_from_question_id FK
        NUMBER sequence_number
    }
    question_type_judgment {
        NUMBER interview_question_set_id PK, FK
        NUMBER priority_order PK
        NUMBER question_type_id FK
        VARCHAR2 judgment_result
    }
```

### 1.5 신입 면접 일정

일정 파일 네 개(인성 · 직무 면접마다 지원자 일정 · 면접위원 일정)와 화면의 조 고치기가 지금 일정만 저장하고, 할 때마다 기록을 한 줄 남긴다. 일정이 바뀌면 면접의 면접일과 면접 × 면접위원(신입 · 경력 공통)을 맞춘다. 일정 표 넷은 채용 시즌(`recruitment_id`) 아래에 있고, 조는 (채용 시즌, 면접 종류, 조 코드)로 가린다(2026-12-03). 다른 채용 시즌은 같은 조 코드를 다시 쓴다.

```mermaid
erDiagram
    new_grad_recruitment ||--o{ new_grad_schedule_upload : "recruitment_id"
    new_grad_recruitment ||--o{ new_grad_interviewer_group : "recruitment_id"
    new_grad_recruitment ||--o{ new_grad_applicant_schedule : "recruitment_id"
    new_grad_recruitment ||--o{ new_grad_interviewer_schedule : "recruitment_id"
    new_grad_schedule_upload ||--o{ new_grad_interviewer_group : "upload_id"
    new_grad_schedule_upload ||--o{ new_grad_applicant_schedule : "upload_id"
    new_grad_schedule_upload ||--o{ new_grad_interviewer_schedule : "upload_id"
    new_grad_interviewer_group ||..o{ new_grad_applicant_schedule : "recruitment_id + interview_kind_code + group_code"
    new_grad_interviewer_group ||..o{ new_grad_interviewer_schedule : "recruitment_id + interview_kind_code + group_code"
    new_grad_applicant |o..o| new_grad_applicant_schedule : "recruitment_id + applicant_number"
    USER ||..o{ new_grad_interviewer_schedule : "employee_number"
    interview ||--o{ interview_interviewer : "interview_id"
    USER ||..o{ interview_interviewer : "employee_number"

    new_grad_recruitment {
        NUMBER id PK
        VARCHAR2 status
        VARCHAR2 is_deleted
    }
    new_grad_schedule_upload {
        NUMBER id PK
        NUMBER recruitment_id FK
        VARCHAR2 interview_kind_code
        VARCHAR2 change_kind
        VARCHAR2 file_name
        VARCHAR2 group_code
    }
    new_grad_interviewer_group {
        NUMBER recruitment_id PK, FK
        VARCHAR2 interview_kind_code PK
        VARCHAR2 group_code PK
        NUMBER upload_id FK
        TIMESTAMP interview_at
        NUMBER version
    }
    new_grad_applicant_schedule {
        NUMBER recruitment_id PK, FK
        VARCHAR2 interview_kind_code PK
        VARCHAR2 applicant_number PK
        NUMBER upload_id FK
        VARCHAR2 group_code
        NUMBER interview_order
    }
    new_grad_interviewer_schedule {
        NUMBER recruitment_id PK, FK
        VARCHAR2 interview_kind_code PK
        VARCHAR2 group_code PK
        VARCHAR2 employee_number PK
        NUMBER upload_id FK
    }
    interview_interviewer {
        NUMBER interview_id PK, FK
        VARCHAR2 employee_number PK
        VARCHAR2 assignment_source
    }
```

### 1.6 경력 지원자 정보 · 첨부파일

채용 시스템에서 전체를 받아 지문으로 견주고, 바뀐 지원자만 바꾼다. 원본 표는 지원자ID(`applicant_number`) 글자로 이어진다(점선). 가져온 기록은 다른 표와 잇지 않는다. 사전 리포트가 첨부파일을 어떻게 썼는지는 사전 리포트 × 첨부파일에 남긴다.

```mermaid
erDiagram
    experienced_applicant ||..o{ experienced_applicant_education : "applicant_number"
    experienced_applicant ||..o{ experienced_applicant_work_career : "applicant_number"
    experienced_applicant ||..o{ experienced_applicant_research_career : "applicant_number"
    experienced_applicant ||..o{ experienced_applicant_language_certificate : "applicant_number"
    experienced_applicant ||..o{ experienced_applicant_activity : "applicant_number"
    experienced_applicant ||..o{ experienced_applicant_attachment : "applicant_number"
    pre_interview_report ||--o{ pre_interview_report_attachment : "pre_interview_report_id"
    experienced_applicant_attachment |o--o{ pre_interview_report_attachment : "attachment_id"

    experienced_applicant_import {
        NUMBER id PK
        VARCHAR2 import_status
        TIMESTAMP finished_at
    }
    experienced_applicant {
        VARCHAR2 applicant_number PK
        VARCHAR2 career_type
        VARCHAR2 information_fingerprint
    }
    experienced_applicant_education {
        VARCHAR2 applicant_number PK
        NUMBER sequence_number PK
    }
    experienced_applicant_work_career {
        VARCHAR2 applicant_number PK
        NUMBER sequence_number PK
    }
    experienced_applicant_research_career {
        VARCHAR2 applicant_number PK
        NUMBER sequence_number PK
    }
    experienced_applicant_language_certificate {
        VARCHAR2 applicant_number PK
        NUMBER sequence_number PK
    }
    experienced_applicant_activity {
        VARCHAR2 applicant_number PK
        NUMBER sequence_number PK
    }
    experienced_applicant_attachment {
        NUMBER id PK
        VARCHAR2 applicant_number
        NUMBER sequence_number
        VARCHAR2 file_fingerprint
        VARCHAR2 extraction_status
        NUMBER extraction_round
    }
    pre_interview_report_attachment {
        NUMBER id PK
        NUMBER pre_interview_report_id FK
        NUMBER attachment_id FK
        VARCHAR2 usage_status
        NUMBER used_extraction_round
    }
```

### 1.7 경력 면접 일정

지원자 정보를 가져올 때 함께 들어온다. 지원자 + 면접 종류가 같은 면접 줄에 맞추고, 면접일과 면접 × 면접위원을 채운다.

```mermaid
erDiagram
    experienced_applicant ||..o{ experienced_interview_schedule : "applicant_number"
    experienced_interview_schedule |o--o| interview : "interview_id"
    experienced_interview_schedule ||--o{ experienced_interview_schedule_interviewer : "schedule_id"
    USER ||..o{ experienced_interview_schedule_interviewer : "employee_number"
    interview ||--o{ interview_interviewer : "interview_id"

    experienced_interview_schedule {
        NUMBER id PK
        VARCHAR2 schedule_number UK
        VARCHAR2 applicant_number
        VARCHAR2 interview_kind_code
        TIMESTAMP start_at
        NUMBER interview_id FK
        VARCHAR2 match_status
    }
    experienced_interview_schedule_interviewer {
        NUMBER schedule_id PK, FK
        VARCHAR2 employee_number PK
    }
    interview_interviewer {
        NUMBER interview_id PK, FK
        VARCHAR2 employee_number PK
    }
```

### 1.8 면접 진행 · 면접 뒤 (경력)

면접 방에서 받아 적은 말과 꼬리 질문 추천은 면접위원 모두가 같이 보고, 채택 · 물었음 · 메모는 면접위원마다 따로다. 물었음 표시 한 줄은 면접 질문 또는 꼬리 질문 추천 가운데 하나를 가리킨다. 면접 방이 끝나면 AI 리포트를 만들고 면접위원마다 메일을 보낸다.

```mermaid
erDiagram
    interview ||--o| interview_session : "interview_id"
    USER |o..o{ interview_session : "main_interviewer_employee_number"
    interview_session ||--o{ interview_utterance : "interview_session_id"
    interview_question |o--o{ interview_utterance : "interview_question_id"
    interview_session ||--o{ follow_up_recommendation : "interview_session_id"
    interview_utterance |o--o{ follow_up_recommendation : "interview_utterance_id"
    interview_question |o--o{ follow_up_recommendation : "interview_question_id"
    follow_up_recommendation ||--o{ follow_up_adoption : "follow_up_recommendation_id"
    USER ||..o{ follow_up_adoption : "employee_number"
    interview_question |o--o{ question_asked_mark : "interview_question_id"
    follow_up_recommendation |o--o{ question_asked_mark : "follow_up_recommendation_id"
    USER ||..o{ question_asked_mark : "employee_number"
    interview ||--o{ interviewer_memo : "interview_id"
    USER ||..o{ interviewer_memo : "employee_number"
    interview ||--o{ interview_evaluation : "interview_id"
    report_item |o--o{ interview_evaluation : "report_item_id"
    USER ||..o{ interview_evaluation : "employee_number"
    interview ||--o| interview_report : "interview_id"
    interview_report ||--o{ mail_delivery : "interview_report_id"
    USER ||..o{ mail_delivery : "employee_number"

    interview_session {
        NUMBER id PK
        NUMBER interview_id FK
        VARCHAR2 session_status
        VARCHAR2 main_interviewer_employee_number
    }
    interview_utterance {
        NUMBER id PK
        NUMBER interview_session_id FK
        NUMBER sequence_number
        VARCHAR2 speaker
        NUMBER interview_question_id FK
    }
    follow_up_recommendation {
        NUMBER id PK
        NUMBER interview_session_id FK
        NUMBER interview_utterance_id FK
        NUMBER interview_question_id FK
        VARCHAR2 origin_kind
        NUMBER prepared_question_id FK
    }
    follow_up_adoption {
        NUMBER follow_up_recommendation_id PK, FK
        VARCHAR2 employee_number PK
        VARCHAR2 adoption_method
    }
    question_asked_mark {
        NUMBER id PK
        VARCHAR2 employee_number
        NUMBER interview_question_id FK
        NUMBER follow_up_recommendation_id FK
    }
    interviewer_memo {
        NUMBER interview_id PK, FK
        VARCHAR2 employee_number PK
    }
    interview_evaluation {
        NUMBER id PK
        NUMBER interview_id FK
        VARCHAR2 employee_number
        NUMBER report_item_id FK
        VARCHAR2 report_item_name
    }
    interview_report {
        NUMBER interview_id PK, FK
        VARCHAR2 report_status
        NUMBER attempt_count
    }
    mail_delivery {
        NUMBER interview_report_id PK, FK
        VARCHAR2 employee_number PK
        VARCHAR2 delivery_status
    }
```

### 1.9 공통 코드

화면과 프로그램에 박혀 있던 값(상태 · 구분 · 고르는 목록)을 한곳에서 관리하는 표 둘이다(2026-12-03 사용자 결정). 코드는 번호가 아니라 그룹 코드로 그룹에 이어진다. 다른 표는 코드 값을 글자로 저장할 뿐 이 표들로 외래 키를 걸지 않는다 **(임시)**.

```mermaid
erDiagram
    common_code_group ||--o{ common_code : "group_code"

    common_code_group {
        VARCHAR2 group_code PK
        VARCHAR2 group_name
    }
    common_code {
        VARCHAR2 group_code PK, FK
        VARCHAR2 code PK
        VARCHAR2 code_name
        VARCHAR2 extra_value_1
        VARCHAR2 extra_value_2
        VARCHAR2 extra_value_3
        VARCHAR2 is_enabled
    }
```

## 2. 표 목록

| 표 | 무엇 | 가리키는 표 |
|---|---|---|
| `permission` | 권한의 종류(관리자 · 면접위원) | - |
| `permission_assignment` | 권한을 개인 또는 부서에 연결한 것. 받은 곳 · 기간을 함께 둔다 | `permission`, 사내 유저 표, 사내 부서 표 |
| `new_grad_recruitment` | 신입 채용 시즌(채용 한 번. 진행 중 · 마감, 지우면 삭제 표시) | - |
| `new_grad_applicant_upload` | 신입 지원자 파일을 올린 기록(올릴 때마다 한 줄) | `new_grad_recruitment` |
| `new_grad_applicant` | 신입 기본사항(채용 시즌마다 지원자당 1줄) | `new_grad_recruitment`, `new_grad_applicant_upload` |
| `new_grad_applicant_education` | 신입 학력사항 | `new_grad_recruitment`, `new_grad_applicant_upload`, `new_grad_applicant`(접수번호) |
| `new_grad_applicant_course` | 신입 입력과목(수강과목) | `new_grad_recruitment`, `new_grad_applicant_upload`, `new_grad_applicant`(접수번호) |
| `new_grad_applicant_certificate` | 신입 어학및자격사항 | `new_grad_recruitment`, `new_grad_applicant_upload`, `new_grad_applicant`(접수번호) |
| `new_grad_applicant_award` | 신입 수상경력 | `new_grad_recruitment`, `new_grad_applicant_upload`, `new_grad_applicant`(접수번호) |
| `new_grad_applicant_activity` | 신입 대내외활동 | `new_grad_recruitment`, `new_grad_applicant_upload`, `new_grad_applicant`(접수번호) |
| `new_grad_applicant_career` | 신입 경력사항 | `new_grad_recruitment`, `new_grad_applicant_upload`, `new_grad_applicant`(접수번호) |
| `new_grad_applicant_essay` | 신입 에세이(지원자당 1줄) | `new_grad_recruitment`, `new_grad_applicant_upload`, `new_grad_applicant`(접수번호) |
| `applicant_type` | 유형(구분별. 신입 공채 · 경력 신입박사 등) | - |
| `interview_kind` | 면접 종류(유형마다, 하나 = 에이전트 하나) | `applicant_type` |
| `question_generation_setting` | 질문 준비(면접 종류마다 1줄) | `interview_kind` |
| `question_type` | 질문 유형(질문 준비마다 여러 개, 우선순위 순) | `question_generation_setting` |
| `follow_up_setting` | 꼬리 질문 추천(면접 종류마다 1줄) | `interview_kind` |
| `report_setting` | 리포트 작성(면접 종류마다 1줄) | `interview_kind` |
| `report_item` | 리포트 항목(리포트 작성마다 여러 개) | `report_setting` |
| `persona` | 페르소나(모든 면접 종류가 같이 쓴다) | - |
| `applicant` | 공통 지원자(신입 · 경력, 지원자당 1줄. 신입은 채용 시즌마다) | `applicant_type`, `new_grad_recruitment`(신입만), 신입 · 경력 원본(원본 키) |
| `interview` | 면접(지원자 × 면접 종류) | `applicant`, `interview_kind` |
| `pre_interview_report` | 사전 리포트(지원자마다, 다시 만들면 한 줄 더) | `applicant` |
| `interview_question_set` | 질문 묶음(기본 / 면접위원, 다시 만들면 한 줄 더) | `interview`, `persona`, `pre_interview_report`, 사내 유저 표 |
| `interview_question` | 면접 질문(예상 꼬리 질문 포함) | `interview_question_set`, `interview_question`, `question_type` |
| `question_type_judgment` | 질문 유형 판단 결과(기본 묶음 × 질문 유형) | `interview_question_set`, `question_type` |
| `new_grad_schedule_upload` | 신입 일정을 올리거나 고친 기록 | `new_grad_recruitment` |
| `new_grad_interviewer_group` | 평가위원조(면접 종류 · 조 코드 · 면접일. 면접 종류마다 조가 따로) | `new_grad_recruitment`, `new_grad_schedule_upload` |
| `new_grad_applicant_schedule` | 신입 지원자 일정(조 · 순번) | `new_grad_recruitment`, `new_grad_schedule_upload`, 평가위원조(조 코드), 신입 기본사항(접수번호) |
| `new_grad_interviewer_schedule` | 신입 면접위원 일정(조 · 사번) | `new_grad_recruitment`, `new_grad_schedule_upload`, 평가위원조(조 코드), 사내 유저 표 |
| `interview_interviewer` | 면접 × 면접위원(신입 · 경력 공통) | `interview`, 사내 유저 표 |
| `experienced_applicant_import` | 경력 지원자 정보를 가져온 기록 | - |
| `experienced_applicant` | 경력 기본사항(지원자당 1줄, 지문) | - |
| `experienced_applicant_education` | 경력 학력 | `experienced_applicant`(지원자ID) |
| `experienced_applicant_work_career` | 경력 기업 경력 | `experienced_applicant`(지원자ID) |
| `experienced_applicant_research_career` | 경력 연구 경력 | `experienced_applicant`(지원자ID) |
| `experienced_applicant_language_certificate` | 경력 어학 · 자격 | `experienced_applicant`(지원자ID) |
| `experienced_applicant_activity` | 경력 활동(면담 · 지원활동) | `experienced_applicant`(지원자ID) |
| `experienced_applicant_attachment` | 경력 첨부파일(원본 정보 + 마지막 추출 결과) | `experienced_applicant`(지원자ID) |
| `pre_interview_report_attachment` | 사전 리포트 × 첨부파일(쓴 회차 / 쓰지 못함) | `pre_interview_report`, `experienced_applicant_attachment` |
| `experienced_interview_schedule` | 경력 면접 일정(채용 시스템이 준 면접 한 건) | `interview`, `experienced_applicant`(지원자ID) |
| `experienced_interview_schedule_interviewer` | 경력 면접 일정 × 면접위원 | `experienced_interview_schedule`, 사내 유저 표 |
| `interview_session` | 면접 방(경력 면접 한 건에 하나) | `interview`, 사내 유저 표(메인 면접위원) |
| `interview_utterance` | 받아 적은 말 | `interview_session`, `interview_question` |
| `follow_up_recommendation` | 실시간 꼬리 질문 추천(면접위원 모두가 같이 봄) | `interview_session`, `interview_utterance`, `interview_question` |
| `follow_up_adoption` | 꼬리 질문 채택(면접위원마다) | `follow_up_recommendation`, 사내 유저 표 |
| `question_asked_mark` | 물었음 표시(면접위원마다, 면접 질문 또는 추천 가운데 하나) | `interview_question`, `follow_up_recommendation`, 사내 유저 표 |
| `interviewer_memo` | 면접위원 메모(면접 × 면접위원) | `interview`, 사내 유저 표 |
| `interview_evaluation` | 면접 평가(경력 면접 × 면접위원 × 리포트 항목, 2026-12-03) | `interview`, `report_item`, 사내 유저 표 |
| `interview_report` | AI 리포트(면접 한 건에 하나, 내용은 한 칸) | `interview` |
| `mail_delivery` | 리포트 메일 발송(면접위원마다) | `interview_report`, 사내 유저 표 |
| `common_code_group` | 코드 그룹(값 목록 하나. 예: 질문 생성 결과) | - |
| `common_code` | 코드(그룹 안의 값 하나. 이름 · 추가 내용 세 칸 · 순서 · 사용 여부) | `common_code_group`(그룹 코드) |

## 3. 표별 설명

### 3.1 `permission` — 권한

시스템에서 쓰는 권한의 종류. 화면에서 더하지 않고, 처음 설치할 때 넣는다.

| 칸 | 형식 | NULL | 뜻 |
|---|---|---|---|
| `id` | NUMBER(19) | N | 기본 키. 표의 시퀀스(`표_sequence`)로 매긴다 |
| `permission_code` | VARCHAR2(30 CHAR) | N | 권한 코드. 겹치지 않는다. 프로그램은 이 값으로 권한을 판단한다 |
| `permission_name` | VARCHAR2(100 CHAR) | N | 화면에 보이는 이름 |
| `description` | VARCHAR2(1000 CHAR) | Y | 이 권한으로 할 수 있는 일 |
| `sort_order` | NUMBER(10) | N | 화면에 보이는 순서 |
| `is_enabled` | VARCHAR2(1 CHAR) | N | 사용 여부. `Y` = 사용, `N` = 사용 안 함 |
| `created_at` | TIMESTAMP | N | 등록일. 만든 때 |
| `created_by` | VARCHAR2(30 CHAR) | Y | 등록자. 만든 사람의 사번. 설치할 때 넣은 줄은 NULL |
| `updated_at` | TIMESTAMP | Y | 마지막으로 고친 때 |
| `updated_by` | VARCHAR2(30 CHAR) | Y | 마지막으로 고친 사람의 사번 |

- 제약: 기본 키 `id`, 유니크 `permission_code`, `is_enabled IN ('Y', 'N')`.
- 처음 값(설치할 때 넣는다):

  | `permission_code` | `permission_name` | `sort_order` | `description` |
  |---|---|---|---|
  | `ADMIN` | 관리자 | 1 | 에이전트 · 지원자 · 면접 일정 · 시스템 관리를 모두 쓴다 |
  | `INTERVIEWER` | 면접위원 | 2 | 맡은 면접의 사전 리포트 · 질문 · 면접 방 · 리포트를 본다 |

- 코드 값은 PoC와 목업의 역할 값(`ADMIN` · `INTERVIEWER`)과 같게 둔다.
- 권한 종류는 이 둘로 시작한다. 메뉴별 · 구분별처럼 더 잘게 나누는 권한은 필요해지면 줄을 더한다 **(임시)**.

### 3.2 `permission_assignment` — 권한 연결

권한을 **개인 한 명 또는 부서 하나**에 준 기록. 어떤 사람이 가진 권한은 **개인으로 받은 줄과 그 사람의 부서로 받은 줄을 합친 것**이다.

| 칸 | 형식 | NULL | 뜻 |
|---|---|---|---|
| `id` | NUMBER(19) | N | 기본 키. 표의 시퀀스(`표_sequence`)로 매긴다 |
| `permission_id` | NUMBER(19) | N | 준 권한 → `permission.id` |
| `employee_number` | VARCHAR2(30 CHAR) | Y | 받은 사람의 사번 → 사내 유저 표. 개인에게 줄 때만 채운다 **(임시: 키 칸 이름)** |
| `department_code` | VARCHAR2(30 CHAR) | Y | 받은 부서의 코드 → 사내 부서 표. 부서에 줄 때만 채운다 **(임시: 키 칸 이름)** |
| `grant_source` | VARCHAR2(30 CHAR) | N | 어디서 받았나(아래 값) |
| `start_at` | TIMESTAMP | N | 쓰기 시작하는 때 |
| `end_at` | TIMESTAMP | Y | 이때부터 못 쓴다(이 시각은 포함하지 않음). 만료일이 12/18이면 12/19 00:00:00. NULL = 기한 없음 |
| `created_at` | TIMESTAMP | N | 등록일. 처음 준 때 |
| `created_by` | VARCHAR2(30 CHAR) | Y | 등록자. 준 사람의 사번. 일정으로 받은 줄은 NULL |
| `updated_at` | TIMESTAMP | Y | 마지막으로 고친 때(만료일을 다시 계산했을 때 등) |
| `updated_by` | VARCHAR2(30 CHAR) | Y | 마지막으로 고친 사람의 사번. 일정으로 고친 것은 NULL |

`grant_source` 값:

| 값 | 뜻 | 대상 | `end_at` |
|---|---|---|---|
| `MANUAL` | 관리자가 화면에서 줌. **관리자 권한에만 쓴다**(규칙 11) | 개인 또는 부서 | 보통 NULL(기한 없음) |
| `NEW_GRAD_SCHEDULE` | 신입 면접 일정(면접위원 파일)에 들어와 받음 | 개인만 | 만료일(신입 마지막 면접일 + 3일)의 다음 날 00:00:00 |
| `EXPERIENCED_SCHEDULE` | 경력 면접 일정(채용 시스템)에 들어와 받음 | 개인만 | 만료일(경력 마지막 면접일 + 3일)의 다음 날 00:00:00 |

제약:

- 기본 키 `id`.
- **둘 중 하나만**: `employee_number` 와 `department_code` 가운데 정확히 하나만 채운다.
  `CHECK ((employee_number IS NOT NULL AND department_code IS NULL) OR (employee_number IS NULL AND department_code IS NOT NULL))`
- **부서는 관리자가 준 것만**: `CHECK (department_code IS NULL OR grant_source = 'MANUAL')`
- `CHECK (grant_source IN ('MANUAL', 'NEW_GRAD_SCHEDULE', 'EXPERIENCED_SCHEDULE'))`
- `CHECK (end_at IS NULL OR end_at > start_at)`
- 유니크 (`permission_id`, `employee_number`, `department_code`, `grant_source`): 같은 권한을 같은 대상에게 같은 곳에서 두 번 주지 않는다.
- 연결: `permission_id` → `permission.id`(외래 키), `employee_number` → 사내 유저 표, `department_code` → 사내 부서 표. 사내 표로는 외래 키를 걸지 않는다 **(임시)**.
- 찾기용 인덱스: `employee_number`, `department_code`.

규칙:

1. **권한 확인**: `start_at` ≤ 지금 < `end_at`(NULL이면 끝 없음)인 줄만 센다. 그 사람의 사번으로 된 줄 + 그 사람의 부서 코드로 된 줄을 모두 센다.
2. **부서는 그 부서만** 받는다. 하위 부서는 따로 연결한다 **(임시)**.
3. **면접위원 권한 만료**(2026-11-27 결정)
   - 일정을 받을 때마다 일정에 든 사람의 줄을 받은 곳별로 만들거나 `end_at` 을 다시 계산한다.
   - 신입 줄과 경력 줄이 따로 있으므로, 둘 가운데 늦은 만료일까지 쓸 수 있다.
   - 일정에서 빠진 사람의 줄은 그대로 둔다.
   - 신입 일정은 진행 중이고 지우지 않은 채용 시즌의 것만 센다. 마감하거나 지운 시즌의 일정으로 이미 받은 권한은 거두지 않는다(2026-12-03. 3.2a의 11번).
   - "+3일"은 설정 값으로 둔다(PoC `app.grant.days`).
   - 면접일이 없는 신입 조(3.32)의 면접위원은 세지 않는다. 그 조에 면접일이 생기면 그때 줄을 만든다(2026-12-03).
4. **권한 상태는 저장하지 않는다.** 사용 중 · 곧 만료(3일 안) · 없음은 지금 시각과 `end_at` 으로 계산한다. "회수됨"은 없앴다(2026-12-02 사용자 결정. 만료되거나 거둔 줄은 지우므로 남지 않는다).
5. **로그인**: 쓸 수 있는 줄(규칙 1)이 하나도 없으면 403 `GRANT_NONE` "면접위원 권한이 없습니다. 면접 일정에 들어가면 권한이 생깁니다." **(임시: 글)** 로 막는다. `GRANT_EXPIRED` 는 없앴다(2026-12-02). 로그인해 있는 동안 만료되면 다음 요청부터 403으로 막는다.
6. **만료와 거두기는 줄을 지운다**(2026-12-02 사용자 결정 "회수를 시키는 게 맞다"). 지난 권한의 기록은 남기지 않는다.
   - 만료: 매일 0시에 도는 작업이 `end_at` ≤ 지금인 줄을 지운다. 이 작업이 늦거나 실패해도 규칙 1이 시각으로 보므로 만료된 줄은 쓰이지 않는다.
   - 거두기: 관리자가 거두면 그 자리에서 줄을 지운다.
   - 일정이 다시 들어올 때 만료됐지만 아직 지워지지 않은 줄이 있으면 그 줄의 `end_at` 을 다시 계산해 고쳐 쓴다(유니크 때문에 새로 넣지 않는다).
   - 권한을 지워도 그 사람이 남긴 면접위원 메모 · 다시 만든 질문 묶음 · 물었음 표시 · 채택은 지우지 않는다(사번 글자만 가진다).
   - 누가 언제 권한을 받고 잃었는지가 필요하면 서버의 운영 로그에 남긴다. 상세는 `handoff-permission-auto-delete.md`.
7. **한 사람이 여러 권한**을 가질 수 있다. 관리자이면서 면접위원 일정에 든 사람은 두 줄이 모두 남고, 화면은 관리자로 보여 준다.
8. **관리자는 한 명 이상**(`LAST_ADMIN`): 지금 쓸 수 있는 관리자를 셀 때 부서로 받은 사람도 센다. 자기 권한은 스스로 바꾸지 못한다(`SELF_ROLE`).
9. **처음 관리자**: 설치할 때 관리자 줄 하나를 넣는다(사번은 그때 정한다).
10. **퇴사한 사람**: 사내 유저 표에 재직 여부가 있으면 그것을 함께 본다. 없으면 관리자가 거둔다 **(임시: 사내 표 확인 필요)**.
11. **면접위원 권한은 일정으로만 생긴다**(2026-12-03 사용자가 권장안대로 정함).
    - 관리자가 화면에서 주는 줄(`MANUAL`)은 관리자 권한(`ADMIN`)뿐이다. 서버가 막는다. 권한은 번호로 이어져 있어 DB 검사(CHECK)로는 막지 않는다.
    - 화면의 "관리자로 바꾸기" = 관리자 줄(`MANUAL`)을 넣는다. "면접위원으로 바꾸기" = 그 사람의 관리자 줄을 지운다. 면접위원 줄은 건드리지 않는다.
    - 관리자 줄을 지운 사람이 일정에 들어 있으면 남은 면접위원 줄로 면접위원으로 쓴다. 쓸 수 있는 줄이 없으면 권한이 없는 사람이 되어 사용자 목록에 나오지 않고, 다음에 일정에 들어가면 다시 나온다. 그래서 "맡은 면접 없음" 상태는 두지 않는다.
    - 부서로 받은 관리자는 개인 화면에서 바꾸지 않는다(부서 줄은 부서로만 지운다).
12. **화면의 "마지막 면접일"**(사용자와 권한 표의 "…까지 · 마지막 면접 MM.DD")은 저장하지 않고 읽을 때 센다(2026-12-03): 신입은 진행 중이고 지우지 않은 시즌에서 그 사람이 든 평가위원조(3.34 → 3.32)의 면접일 가운데 가장 늦은 날, 경력은 경력 면접 일정 × 면접위원(3.47 → 3.46)의 면접일 가운데 가장 늦은 날이다. `end_at` 에서 거꾸로 계산하지 않는다("+3일" 설정을 바꾸면 틀린다).

PoC와 다른 점:

- PoC는 역할 · 만료일을 사용자 표(`IV_USER_ACCOUNT`의 `ROLE_CODE`, `GRANT_*` 세 칸)에 두었다. 사내 유저 표는 고칠 수 없으므로 이 표로 옮겼다.
- PoC는 일정이 들어오면 사용자를 새로 만든다(`ensureInterviewer`). 여기서는 사용자를 만들지 않고 이 표에 줄을 더한다.
- PoC의 `ROLE_BY` 는 사람 이름 글자이고, 일정으로 받으면 "면접 일정"이라는 글자가 들어간다. 여기서는 사번(`created_by`)과 받은 곳(`grant_source`)으로 나눴다.
- 부서에 권한 주기는 PoC에 없던 것이다.
- PoC의 담당 직무 코드(`JOB_CODES`)는 가져오지 않았다.
- PoC는 예 · 아니오 값을 숫자 1 · 0(`NUMBER(1)`)으로 저장한다. 여기서는 `Y` · `N` 글자로 저장한다.

### 3.2a `new_grad_recruitment` — 채용 시즌

신입 채용 한 번이다(사용자는 "채용 마스터"라고 불렀다). 신입의 지원자 · 면접 일정은 모두 채용 시즌 아래에 있다(2026-12-03 사용자 결정 "삭제 관리를 위해 채용 마스터를 만들고 하위에 지원자 면접위원을 매칭하는 방식"). 관리자 화면에서 신입 메뉴를 누르면 채용 시즌 목록이 보이고, 한 줄을 누르면 그 시즌의 지원자 · 질문 · 면접 일정 화면으로 간다. 경력은 채용 시즌이 없다(채용 시스템에서 가져온다. 2026-12-03 사용자가 권장안대로 정함).

절 번호: 신입 표들이 이 표를 가리키므로 신입 표보다 앞에 둔다. 다른 문서(`docs/dev-reference-v2.md` 등)가 3.3 뒤의 절 번호를 가리키고 있어, 번호를 밀지 않고 "3.2a"로 붙였다 **(임시)**.

| 칸 | 형식 | NULL | 뜻 |
|---|---|---|---|
| `id` | NUMBER(19) | N | 기본 키. 표의 시퀀스(`표_sequence`)로 매긴다. 신입 표들이 `recruitment_id` 로 가리킨다 |
| `recruitment_name` | VARCHAR2(60 CHAR) | N | 채용 시즌 이름(예 "2026년 하반기 신입 채용"). 화면이 연도 · 반기로 이름을 제안하고 관리자가 고칠 수 있다. 지우지 않은 시즌끼리 겹치지 않는다 |
| `recruitment_year` | NUMBER(4) | N | 연도(2000 ~ 2100) |
| `recruitment_half` | VARCHAR2(2 CHAR) | N | 반기. `H1`(상반기) · `H2`(하반기) |
| `status` | VARCHAR2(20 CHAR) | N | 상태. `OPEN`(진행 중) · `CLOSED`(마감). 만들 때 `OPEN` |
| `closed_at` | TIMESTAMP | Y | 마감한 때. 자동 마감은 마지막 면접일의 다음 날 00:00, 관리자가 마감하면 누른 때. 진행 중이면 NULL |
| `closed_by` | VARCHAR2(30 CHAR) | Y | 마감한 관리자의 사번. 자동 마감이면 NULL. 진행 중이면 NULL |
| `is_deleted` | VARCHAR2(1 CHAR) | N | 삭제 유무. `Y` = 지운 시즌, `N` = 지금 시즌. 만들 때 `N` 으로 넣는다 |
| `deleted_date` | VARCHAR2(8 CHAR) | Y | 삭제일. `'YYYYMMDD'` 여덟 자리(예 `'20261203'`). 삭제 유무가 `N` 이면 NULL |
| `deleted_by` | VARCHAR2(30 CHAR) | Y | 지운 관리자의 사번. 삭제 유무가 `N` 이면 NULL **(임시)** |
| `regeneration_scheduled_at` | TIMESTAMP | Y | 예약한 "확인 필요 모두 다시 만들기"를 시작할 때. 예약이 없으면 NULL(규칙 13) |
| `regeneration_requested_at` | TIMESTAMP | Y | 그 예약을 한 때 |
| `regeneration_requested_by` | VARCHAR2(30 CHAR) | Y | 그 예약을 한 관리자의 사번 |
| `created_at` | TIMESTAMP | N | 등록일. 만든 때 |
| `created_by` | VARCHAR2(30 CHAR) | N | 등록자. 만든 관리자의 사번 |
| `updated_at` | TIMESTAMP | Y | 마지막으로 고친 때. 아래 "고친 일시"의 일들 |
| `updated_by` | VARCHAR2(30 CHAR) | Y | 마지막으로 고친 관리자의 사번 |

- 제약: 기본 키 `id`, `CHECK (recruitment_year BETWEEN 2000 AND 2100)`, `CHECK (recruitment_half IN ('H1', 'H2'))`, `CHECK (status IN ('OPEN', 'CLOSED'))`, `CHECK (is_deleted IN ('Y', 'N'))`.
  - **상태와 마감 칸**: `CHECK ((status = 'OPEN' AND closed_at IS NULL AND closed_by IS NULL) OR (status = 'CLOSED' AND closed_at IS NOT NULL))`. 마감한 사람은 자동 마감이면 NULL이라 막지 않는다.
  - **삭제 유무와 삭제 칸**: `CHECK ((is_deleted = 'N' AND deleted_date IS NULL AND deleted_by IS NULL) OR (is_deleted = 'Y' AND REGEXP_LIKE(deleted_date, '^[0-9]{8}$') AND deleted_by IS NOT NULL))`
  - **예약 칸 셋은 함께 채우거나 함께 비운다**: `CHECK ((regeneration_scheduled_at IS NULL AND regeneration_requested_at IS NULL AND regeneration_requested_by IS NULL) OR (regeneration_scheduled_at IS NOT NULL AND regeneration_requested_at IS NOT NULL AND regeneration_requested_by IS NOT NULL))`
  - **지우지 않은 시즌끼리 이름이 겹치지 않는다**: 함수 유니크 인덱스 `new_grad_recruitment_recruitment_name_unique` `(CASE WHEN is_deleted = 'N' THEN recruitment_name END)`. 지운 시즌과는 같은 이름을 다시 쓸 수 있다.
- 찾기용 인덱스: (`status`, `closed_at`). 자동 마감 작업이 진행 중인 시즌을 고르고, 목록이 마감한 지 30일이 지난 시즌을 거를 때 쓴다 **(임시. 줄이 한 해에 몇 줄뿐이라 없어도 된다)**.
- 코드 값: 반기와 상태는 공통 코드(3.59 · 3.60)의 그룹 `RECRUITMENT_HALF`(상반기 · 하반기) · `RECRUITMENT_STATUS`(진행 중 · 마감)에 이름을 둔다 **(임시: 그룹 코드)**. 프로그램이 값을 보고 동작하는 칸이라 `CHECK` 로도 막는다(머리의 규칙).
- **삭제 유무 · 삭제일**: 같은 날 앞서 만든 "신규 채용"(3.4)의 형식(`'YYYYMMDD'` 글자)을 그대로 쓴다(2026-12-03 사용자 결정). "날짜만 필요한 값도 `TIMESTAMP`"라는 규칙(`db-rules.md` 0절 4번)의 예외다. 지운 사람(`deleted_by`)은 "신규 채용"에 없던 칸으로, 지운 시즌을 나중에 찾을 때를 위해 더했다 **(임시)**.
- **고친 일시 · 고친 사람**: 관리자의 마감 · 다시 열기 · 지우기 때 고친다. **자동 마감 때도 고친다**: 고친 일시 = 마감 일시(마지막 면접일 다음 날 0시), 고친 사람 = NULL(화면의 "수정" 열에 "자동 마감"으로 보인다. 2026-12-03 목업과 맞춤). 그리고 **그 시즌의 데이터가 바뀔 때도 고친다**: 지원자 파일 · 일정 파일 올리기, 조 고치기, 질문 다시 만들기(전체 · 고른 질문), "확인 필요 모두 다시 만들기" 예약 · 예약 취소. **관리자가 한 일만 센다**: 면접위원이 자기 질문을 다시 만든 것은 고치지 않는다(관리자 목록에 면접위원이 고친 사람으로 보이지 않게. 목업과 같다). 시즌 목록의 "수정" 열(마지막으로 고친 때 · 사람)이 이 두 칸이기 때문이다 **(임시)**. 만들 때는 NULL이고, 목록은 NULL이면 등록일 · 등록자를 보인다 **(임시)**. 자동 마감 · 저녁 자동 생성처럼 사람이 하지 않은 일은 고치지 않는다 **(임시)**(`db-rules.md` 13절 40번).
- 목록에 보이는 수(지원자 수 · 유형 · 조 수 · 면접위원 수 · 첫 면접일 · 마지막 면접일 · 면접이 남은 지원자 수)는 저장하지 않고 읽을 때 그 시즌의 표에서 센다. **마지막 면접일**은 그 시즌의 평가위원조(3.32, 인성 · 직무를 합쳐서)의 `interview_at` 가운데 가장 늦은 날이다. 조가 없으면 마지막 면접일도 없다.

규칙(2026-12-03. 2 · 3 · 6 · 7 · 8 · 10번의 진행 중 여럿 · 시즌 아래 · 마감 · 지우기 · 면접위원 화면 · 경력은 사용자가 권장안대로 정했다. 5번의 자동 마감과 9번의 30일 숨김은 같은 날 사용자 결정 "마지막 면접일 기준 다음날 마감으로 상태값이 변하고 마감 후 30일이 지나면 목록에서 보이지 않도록"):

1. **만들기**: 관리자가 이름 · 연도 · 반기를 적는다. 화면은 연도 · 반기로 "2026년 하반기 신입 채용" 같은 이름을 제안하고, 관리자가 고칠 수 있다. 상태는 `OPEN` 으로 들어간다. 이름이 비면 400 `SEASON_NAME_REQUIRED`, 60자를 넘으면 400 `SEASON_NAME_TOO_LONG`, 연도가 2000 ~ 2100 밖이면 400 `SEASON_YEAR_INVALID`, 반기가 `H1` · `H2` 가 아니면 400 `SEASON_HALF_INVALID`, 지우지 않은 시즌과 이름이 겹치면 409 `SEASON_NAME_TAKEN`. 만든 뒤에 이름 · 연도 · 반기를 고치는 기능은 없다.
2. **진행 중인 시즌은 여럿일 수 있다.** 예: 하반기 공채와 인턴 채용을 함께 진행한다. 같은 연도 · 반기의 시즌도 여럿일 수 있다(이름만 달라야 한다).
3. **신입 데이터는 모두 시즌 아래에 있다.** 신입 지원자 정보 여덟 표 · 지원자 파일을 올린 기록 · 면접 일정 표 넷은 `recruitment_id` 로 이 표를 가리키고(외래 키), 공통 지원자는 신입이면 `new_grad_recruitment_id` 로 가리킨다(3.24). 면접 · 사전 리포트 · 질문 · 판단 결과 · 면접 × 면접위원은 공통 지원자 · 면접을 거쳐 시즌을 안다(칸을 두지 않는다). 화면의 주소는 `/new-grad/seasons/{시즌 번호}/…` 이고, 서버는 그 시즌 안의 줄만 읽고 바꾼다. 같은 접수번호가 다른 시즌에 있으면 다른 지원자다.
4. **읽기는 늘 지우지 않은 시즌을 거친다.** 지운 시즌(`is_deleted = 'Y'`)의 번호로 부르면 404 `SEASON_NOT_FOUND`.
5. **자동 마감**: 매일 00:00에 도는 작업이, 진행 중인 시즌 가운데 마지막 면접일이 오늘보다 앞인 시즌을 `CLOSED` 로 바꾼다. `closed_at` = 마지막 면접일의 다음 날 00:00, `closed_by` = NULL(NULL이 자동 마감이라는 뜻이다). 예: 마지막 면접일이 12/03이면 12/04 00:00에 마감된다. 조가 없어 마지막 면접일이 없는 시즌은 마감되지 않고 진행 중으로 남는다. 작업이 하루 걸렀으면 다음 작업이 같은 값으로 마감한다(마감한 때는 작업이 돈 때가 아니라 마지막 면접일로 정한다).
6. **마감**(`CLOSED`): 관리자도 언제든 마감할 수 있다(`closed_at` = 누른 때, `closed_by` = 그 사번). 마감한 시즌은 보기만 된다. 서버는 지원자 파일 올리기 · 일정 파일 올리기 · 조 고치기 · 질문 다시 만들기(전체 · 고른 질문)를 409 `SEASON_CLOSED` 로 막는다. 저녁 자동 생성은 그 시즌의 지원자를 고르지 않고, 예약해 둔 "모두 다시 만들기"는 없앤다. 이미 돌고 있던 질문 작업은 끝까지 하고 결과를 남긴다 **(임시)**. 마감한 시즌을 다시 마감하면 409 `SEASON_ALREADY_CLOSED`.
7. **다시 열기**: 마감한 시즌만 `OPEN` 으로 되돌리고 `closed_at` · `closed_by` 를 NULL로 비운다. **마지막 면접일이 없거나 오늘이거나 뒤일 때만** 다시 열 수 있다. 마지막 면접일이 지났으면 면접이 모두 끝나 지원자가 모두 잠겼고, 열어도 다음 자동 마감이 다시 닫으므로 409 `SEASON_REOPEN_ENDED` 로 막는다 **(임시: 코드)**. 진행 중인 시즌이면 409 `SEASON_ALREADY_OPEN`. 지운 시즌은 다시 열 수 없다(404 `SEASON_NOT_FOUND`).
8. **지우기**: 시즌 한 줄에만 `is_deleted = 'Y'`, `deleted_date = 오늘('YYYYMMDD')`, `deleted_by` 를 적는다. 진행 중 · 마감 어느 쪽이든 지울 수 있다. **그 아래 줄(지원자 · 올린 기록 · 일정 · 공통 지원자 · 면접 · 사전 리포트 · 질문)은 지우지도, 표시하지도 않는다.** 모두 시즌을 거쳐 읽으므로 어디에도 보이지 않는다: 시즌 목록, 지원자 · 질문 탭, 면접 일정 탭, 면접위원 화면, 권한 계산, 저녁 자동 생성, 자동 마감. 지운 시즌을 보거나 되살리는 화면은 없다(`db-rules.md` 13절 32번). 지운 줄을 언제 실제로 지울지는 정하지 않았다(13절 33번).
9. **마감한 지 30일이 지나면 목록에서 숨긴다**: 시즌 목록은 마감한 시즌 가운데 오늘이 (`closed_at` 의 날짜 + 30일)보다 뒤인 시즌을 보이지 않는다. 예: 12/04에 마감하면 01/03까지 보이고 01/04부터 숨는다. 저장하는 칸이 없고 읽을 때 정한다. 지우기(8번)와 다르다: 줄과 그 아래 데이터는 그대로이고 상태도 `CLOSED` 그대로다. 숨은 시즌도 주소(`/new-grad/seasons/{시즌 번호}`)로 열면 보기만 할 수 있다 **(임시)**. 다시 열면(7번) 진행 중이 되어 다시 보인다. 숨은 시즌을 모아 보는 화면과 30일을 바꿀 수 있게 할지는 정하지 않았다(`db-rules.md` 13절 38 · 39번).
10. **면접위원 화면**: 진행 중이고 지우지 않은 시즌의 조만 보인다. 마감 · 지운 시즌의 조를 부르면 404 `SEASON_NOT_OPEN`.
11. **면접위원 권한**(3.2): 신입 일정으로 받는 권한(`NEW_GRAD_SCHEDULE`)의 만료일은 진행 중이고 지우지 않은 시즌의 일정만으로 계산한다. 이미 받은 권한은 거두지 않는다. 마감하거나 지운 시즌에만 든 면접위원의 줄은 고치지 않아 앞서 정한 만료일까지 쓴다(일정에서 빠진 사람의 줄을 그대로 두는 것과 같은 기준). 다른 진행 중 시즌에도 든 면접위원은 다시 계산하므로 만료일이 앞당겨질 수 있다 **(임시. `db-rules.md` 13절 37번)**. 다시 열면 그 시즌의 일정을 다시 센다. 자동 마감은 마지막 면접일 뒤에 일어나므로 권한을 앞당기지 않는다.
12. **경력은 바뀌지 않는다.** 경력 지원자 · 일정은 채용 시즌 없이 채용 시스템에서 가져온다(`db-rules.md` 13절 34번).
13. **"확인 필요 모두 다시 만들기" 예약**(2026-12-03 사용자가 권장안대로 정함): 시즌마다 하나뿐이라 따로 표를 두지 않고 이 표의 예약 칸 셋에 둔다.
    - 예약하면 세 칸을 채운다. 다시 예약하면 덮어쓴다. 취소하거나 시즌을 마감 · 지우면 세 칸을 비운다.
    - 예약 시각이 되면 서버가 그 시즌 지원자의 지금 쓰는 기본 질문 묶음 가운데 "확인 필요"(`SHORT` · `FALLBACK` · `FAILED`)인 것과 묶음이 없는 면접을 "다시 만들 것"(`needs_regeneration` = `Y`, 까닭 `MANUAL`)으로 표시하고, 저녁 자동 생성이 다시 만든다(3.26의 2번). 잠긴 면접은 빼고 센다. 칸은 다음 예약 · 취소 · 마감 때까지 남겨 "시작함"을 보인다.
    - 저녁 자동 생성의 설정(켜짐 · 시간대 · 동시 수)은 화면에서 고치지 않으므로 DB가 아니라 서버 설정 파일에 둔다. 만든 수 · 실패 수 · 남은 수는 질문 묶음 표에서 읽을 때 세고, "잠시 멈춤"은 서버가 돌고 있는 동안의 상태라 저장하지 않는다(`db-rules.md` 13절 8 · 27번).

### 3.3 `new_grad_applicant_upload` — 신입 지원자 파일을 올린 기록

관리자가 신입 지원자 파일 하나를 올릴 때마다 한 줄. 파일 내용 대신 무엇을 언제 누가 올렸는지 남긴다. 화면(신입 > 채용 시즌 > 지원자 · 질문 > "지원자 파일" 카드)에는 그 시즌의 정보마다 가장 최근 줄을 보인다.

| 칸 | 형식 | NULL | 뜻 |
|---|---|---|---|
| `id` | NUMBER(19) | N | 기본 키. 표의 시퀀스(`표_sequence`)로 매긴다 |
| `recruitment_id` | NUMBER(19) | N | 어느 채용 시즌에 올렸나 → `new_grad_recruitment.id`(2026-12-03) |
| `information_kind` | VARCHAR2(30 CHAR) | N | 어느 정보의 파일인가(아래 값) |
| `file_name` | VARCHAR2(300 CHAR) | N | 올린 파일 이름 |
| `row_count` | NUMBER(10) | N | 파일에서 읽은 줄 수 |
| `kept_applicant_count` | NUMBER(10) | N | 면접일이 지나 앞의 줄을 그대로 둔 지원자 수 |
| `created_at` | TIMESTAMP | N | 등록일. 올린 때 |
| `created_by` | VARCHAR2(30 CHAR) | N | 등록자. 올린 사람의 사번 |

`information_kind` 값:

| 값 | 화면 이름 | 채우는 표 |
|---|---|---|
| `APPLICANT` | 기본사항 | `new_grad_applicant` |
| `EDUCATION` | 학력사항 | `new_grad_applicant_education` |
| `COURSE` | 입력과목 | `new_grad_applicant_course` |
| `CERTIFICATE` | 어학및자격사항 | `new_grad_applicant_certificate` |
| `AWARD` | 수상경력 | `new_grad_applicant_award` |
| `ACTIVITY` | 대내외활동 | `new_grad_applicant_activity` |
| `CAREER` | 경력사항 | `new_grad_applicant_career` |
| `ESSAY` | 에세이 | `new_grad_applicant_essay` |

- 제약: 기본 키 `id`, `CHECK (information_kind IN (위 여덟 값))`, 외래 키 `recruitment_id` → `new_grad_recruitment.id`.
- **올린 범위의 유형 칸(`applicant_type_scope`)은 뺐다**(2026-12-03 사용자 결정). 지원자 파일을 올릴 때 범위를 고르지 않고, 파일의 유형 값으로 바꿀 줄을 정한다(3.4의 올리기 규칙 2). 파일에 어떤 유형이 들어 있었는지는 따로 저장하지 않는다.
- 찾기용 인덱스: (`recruitment_id`, `information_kind`, `created_at`)(그 시즌의 정보마다 가장 최근 줄).
- 파일 전체가 거절된 올리기(엑셀이 아님 · 알 수 없는 유형 · 유형이 빈 줄 · 마감한 시즌의 409 `SEASON_CLOSED`)는 아무것도 바뀌지 않으므로 이 표에도 남기지 않는다.
- 기본사항에 없는 접수번호의 줄 수(화면의 주황 안내)는 저장하지 않고 읽을 때 센다.

### 3.4 신입 지원자 정보 여덟 표의 공통 규칙

`new_grad_applicant` 와 그 아래 일곱 표에 함께 쓰는 것. 칸은 2026-11-26에 받은 신입 지원자 DB 구조(`docs/schema-newgrad-applicant.sql`)를 따르고, 아래만 바꿨다(2026-12-01 사용자 결정).

1. **표 이름**: 경력과 나누기 위해 `new_grad_` 로 시작한다.
2. **칸 이름**: 약어 없이 우리가 정했다. 엑셀 항목이 어떤 이름 · 모양으로 들어오는지 아직 모르므로, 원본 항목과 칸의 짝은 양식을 받은 뒤 개발할 때 정한다. 그래서 표에 원본 이름을 적지 않는다(2026-12-02 사용자 결정).
3. **더한 칸**: 모든 표에 `recruitment_id`(채용 시즌 → `new_grad_recruitment.id`, 외래 키. 2026-12-03), `upload_id`(그 줄을 넣은 올리기 → `new_grad_applicant_upload.id`, 외래 키), `created_at` · `created_by`(등록일 · 등록자 = 그 줄을 넣은 올리기의 때와 사람). **번호 칸 `id` 는 두지 않는다**(2026-12-02 사용자 결정). 기본 키는 기본사항 · 에세이는 (채용 시즌, 접수번호), 나머지는 (채용 시즌, 접수번호, 순번)이다. 같은 접수번호가 다른 채용 시즌에 있을 수 있다(2026-12-03). 순번이 없는 입력과목 · 어학및자격은 올릴 때 파일의 줄 순서대로 순번을 매긴다.
4. **뺀 칸(블라인드)**: 생년월일, 국적, 병역 8칸(병역사항 · 비대상면제구분 · 면제세부사유 · 군별 · 전역구분 · 전역계급 · 입대일 · 전역일), 학교지역. 엑셀에 있어도 읽지 않고 저장하지 않는다. 사전 리포트에서도 빼는 칸이다(PoC와 같음).
5. **형식**: 날짜 → `TIMESTAMP`, 긴 글(`TEXT`) → `CLOB`, 년월 → `VARCHAR2(7 CHAR)`('YYYY-MM'), 여부 → `VARCHAR2(1 CHAR)` `Y` · `N`, 소수 → `NUMBER(전체 자리, 소수 자리)`, 글자 길이는 받은 구조 그대로 `VARCHAR2(n CHAR)`.
6. **채용 시즌**: 채용 시즌(`new_grad_recruitment`, 3.2a)으로 나눈다(2026-12-03 사용자 결정. 그 전에는 "나누지 않는다. 신입 지원자는 한 묶음"이었다). 여덟 표의 줄은 모두 한 시즌에 속한다.

올리기 규칙:

1. 파일 하나 = 정보 하나. 지원자 파일은 채용 시즌 하나(주소의 시즌)에 올린다. 올리면 `new_grad_applicant_upload` 에 한 줄을 넣고, 그 시즌의 그 정보의 표에서 바꿀 줄을 지운 뒤 새 줄을 넣는다(한 트랜잭션). 다른 시즌의 줄은 건드리지 않는다. 마감한 시즌에는 올릴 수 없다(409 `SEASON_CLOSED`, 3.2a의 6번).
2. 바꿀 줄(2026-12-03 사용자 결정. 올릴 범위를 고르지 않는다): 서버가 **파일의 유형 값**을 읽어 **파일에 든 유형의 지원자 줄만** 바꾼다. 파일에 없는 유형의 줄은 그대로 둔다. 예: 인턴만 든 파일을 올리면 인턴 지원자의 줄만 바뀌고 공채 · 장학생의 줄은 그대로다. 세 유형이 모두 든 파일이면 그 표 전체가 바뀐다.
   - 기본사항: 앞 줄 가운데 유형이 파일에 든 유형인 줄을 지우고 새 줄을 넣는다. 새 줄과 접수번호가 같은 앞 줄은 유형이 달라도 새 줄로 바뀐다(유형이 바뀐 지원자).
   - 나머지 일곱 표: 기본사항에서 유형이 파일에 든 유형인 지원자의 줄을 지우고 새 줄을 넣는다. 기본사항에 없는 접수번호의 앞 줄은 그대로 두되, 같은 접수번호가 새 파일에 있으면 새 줄로 바뀐다 **(임시)**. 이 파일들의 유형 값은 바꿀 줄을 정하는 데만 쓰고 저장하지 않는다(지원자의 유형은 기본사항의 것이다).
   - 나머지 일곱 파일에도 유형 값이 있다는 것은 사용자의 설명이다(2026-12-03 "올리는 파일에 유형값 키가 존재"). 받은 DB 구조(11/26)에는 기본사항에만 유형이 있었으므로 양식을 받으면 확인한다(`db-rules.md` 13절 35번).
3. **면접일이 지난 지원자의 줄은 지우지 않고 그대로 둔다.** 그 줄의 `upload_id` · `created_at` · `created_by` 도 앞의 것 그대로다. 면접일은 면접 표(`interview.interview_at`, 3.25)에서 읽는다. 인성 · 직무의 면접일이 다를 수 있으므로 **그 지원자 면접 가운데 가장 늦은 면접일**이 지났으면 "지났다"로 본다(2026-12-03. 목업과 같다). 면접일이 없는 면접은 세지 않는다.
4. 유형 값은 엑셀의 한글(공채 · 인턴 · 인턴 전환 · 장학생)을 코드로 바꿔 저장한다. "인턴 전환"은 인턴(`INTERN`)으로 저장한다(목업과 같다). 알 수 없는 값이면 파일 전체를 거절하고(400 `APPLICANT_TYPE_INVALID`), 유형이 빈 줄이 있어도 거절한다(400 `APPLICANT_TYPE_REQUIRED` **(임시)**. 유형으로 바꿀 줄을 정하므로 비워 둘 수 없다). "고른 유형과 다른 줄"의 거절(`APPLICANT_TYPE_MISMATCH`)은 범위를 고르지 않게 되어 없앴다(2026-12-03).
5. 나머지 일곱 표는 기본사항에 없는 접수번호의 줄도 받는다(기본사항보다 먼저 올라올 수 있다). 그래서 접수번호에 외래 키를 걸지 않는다.
6. 지원자 목록에는 그 채용 시즌의 기본사항에 있는 사람만 나온다.
7. 신입 · 경력 공통의 지원자 표(`applicant`, 3.24)와 면접 표(`interview`, 3.25)는 기본사항을 올릴 때 함께 맞춘다.

채용 시즌 규칙(2026-12-03 사용자 결정. 시즌 자체의 규칙은 3.2a):

1. 여덟 표와 올린 기록의 줄은 모두 한 채용 시즌에 속한다. 올리기 · 읽기는 그 시즌 안에서만 하고, 다른 시즌의 줄은 건드리지 않는다. 올리기 규칙 5번의 "기본사항에 없는 접수번호"도 그 시즌의 기본사항에 없는 것을 말한다.
2. 같은 접수번호가 다른 채용 시즌에 올라오면 다른 지원자다. 기본사항 · 공통 지원자 · 면접 · 질문이 시즌마다 따로 생기고, 앞 시즌의 질문과 면접일은 따라오지 않는다.
3. 마감한 시즌은 보기만 된다. 지운 시즌의 줄은 그대로 남고 어디에도 보이지 않는다(3.2a의 6 · 8번).
4. **"신규 채용"은 채용 시즌으로 바꿨다**(2026-12-03 사용자 결정): 같은 날 만든 "신규 채용"(지금 신입 지원자와 면접 일정을 모두 지우는 단추)은 화면에서 주석 처리했고(필요 없으면 나중에 지운다), 신입 기본사항 · 평가위원조 · 지원자 일정 · 면접위원 일정에 두었던 삭제 유무 · 삭제일 칸은 뺐다. 그 설계는 이 문서의 커밋 `cb5014d` 판에 있다.

### 3.5 `new_grad_applicant` — 신입 기본사항

채용 시즌마다 지원자당 1줄.

| 칸 | 형식 | NULL | 뜻 |
|---|---|---|---|
| `recruitment_id` | NUMBER(19) | N | 채용 시즌 → `new_grad_recruitment.id` |
| `upload_id` | NUMBER(19) | N | 넣은 올리기 |
| `applicant_number` | VARCHAR2(20 CHAR) | N | 접수번호. 채용 시즌과 함께 기본 키 |
| `name` | VARCHAR2(50 CHAR) | N | 이름 |
| `applicant_type` | VARCHAR2(20 CHAR) | N | 유형 코드 `OPEN`(공채) · `INTERN`(인턴) · `SCHOLARSHIP`(장학생) |
| `apply_division` | VARCHAR2(50 CHAR) | Y | 지원부문 |
| `job_group` | VARCHAR2(50 CHAR) | Y | 그룹직군 |
| `job_category` | VARCHAR2(50 CHAR) | Y | 지원직군 |
| `major_field` | VARCHAR2(50 CHAR) | Y | 전공계열 |
| `hobby_and_skill` | VARCHAR2(200 CHAR) | Y | 취미및특기 |
| `respected_person` | VARCHAR2(100 CHAR) | Y | 존경인물 |
| `respected_reason` | CLOB | Y | 존경이유 |
| `test_type` | VARCHAR2(50 CHAR) | Y | 검사유형 |
| `final_education` | VARCHAR2(50 CHAR) | Y | 최종학력 |
| `apply_education` | VARCHAR2(50 CHAR) | Y | 지원학력 |
| `main_activities` | CLOB | Y | 주요활동사항 |
| `created_at` | TIMESTAMP | N | 등록일. 그 줄을 넣은 때(올린 때) |
| `created_by` | VARCHAR2(30 CHAR) | N | 등록자. 그 줄을 넣은 사람(올린 관리자)의 사번 |

- 제약: 기본 키 (`recruitment_id`, `applicant_number`), `CHECK (applicant_type IN ('OPEN', 'INTERN', 'SCHOLARSHIP'))`.
- 유형 코드는 유형 표(`applicant_type.applicant_type_code`, 3.15)의 코드와 같다.
- 뺀 칸: 생년월일, 국적, 병역 8칸(3.4의 4).

### 3.6 `new_grad_applicant_education` — 신입 학력사항

지원자당 여러 줄.

| 칸 | 형식 | NULL | 뜻 |
|---|---|---|---|
| `recruitment_id` | NUMBER(19) | N | 채용 시즌 → `new_grad_recruitment.id` |
| `upload_id` | NUMBER(19) | N | 넣은 올리기 |
| `applicant_number` | VARCHAR2(20 CHAR) | N | 접수번호 |
| `sequence_number` | NUMBER(10) | N | 순서 |
| `education_level` | VARCHAR2(30 CHAR) | Y | 학력 |
| `admission_year_month` | VARCHAR2(7 CHAR) | Y | 입학년월 |
| `graduation_year_month` | VARCHAR2(7 CHAR) | Y | 졸업년월 |
| `graduation_status` | VARCHAR2(20 CHAR) | Y | 졸업여부(졸업 · 졸업예정 · 재학 · 중퇴) |
| `school_name` | VARCHAR2(100 CHAR) | Y | 학교명 |
| `is_apply_education` | VARCHAR2(1 CHAR) | Y | 지원학력여부 `Y` · `N` |
| `major_field` | VARCHAR2(50 CHAR) | Y | 전공계열 |
| `major_name` | VARCHAR2(100 CHAR) | Y | 전공명 |
| `college_name` | VARCHAR2(100 CHAR) | Y | 단과대학 |
| `grade_point_maximum` | NUMBER(3,2) | Y | 만점학점 |
| `grade_point_earned` | NUMBER(3,2) | Y | 취득학점 |
| `grade_point_converted` | NUMBER(5,2) | Y | 환산학점 |
| `academic_note` | CLOB | Y | 학업과정중특이사항 |
| `graduate_detail_major` | VARCHAR2(100 CHAR) | Y | 석사이상세부전공 |
| `graduate_thesis_title` | VARCHAR2(300 CHAR) | Y | 석사이상논문명 |
| `advisor` | VARCHAR2(50 CHAR) | Y | 지도교수 |
| `created_at` | TIMESTAMP | N | 등록일. 그 줄을 넣은 때(올린 때) |
| `created_by` | VARCHAR2(30 CHAR) | N | 등록자. 그 줄을 넣은 사람(올린 관리자)의 사번 |

- 제약: 기본 키 (`recruitment_id`, `applicant_number`, `sequence_number`), `CHECK (is_apply_education IS NULL OR is_apply_education IN ('Y', 'N'))`.
- 뺀 칸: 학교지역(3.4의 4).

### 3.7 `new_grad_applicant_course` — 신입 입력과목(수강과목)

지원자당 여러 줄. 받은 구조에 순서 칸이 없어 올릴 때 순번을 매긴다.

| 칸 | 형식 | NULL | 뜻 |
|---|---|---|---|
| `recruitment_id` | NUMBER(19) | N | 채용 시즌 → `new_grad_recruitment.id` |
| `upload_id` | NUMBER(19) | N | 넣은 올리기 |
| `applicant_number` | VARCHAR2(20 CHAR) | N | 접수번호 |
| `sequence_number` | NUMBER(10) | N | 순번. 받은 구조에 없어 올린 파일의 줄 순서대로 1부터 매긴다 |
| `grade_year` | NUMBER(2) | Y | 학년 |
| `course_year` | NUMBER(4) | Y | 수강년도 |
| `semester` | VARCHAR2(10 CHAR) | Y | 학기 |
| `course_type` | VARCHAR2(20 CHAR) | Y | 구분(전공필수 · 전공선택 등) |
| `course_name` | VARCHAR2(100 CHAR) | Y | 전공과목명 |
| `credit` | NUMBER(3,1) | Y | 이수학점(예 3) |
| `grade` | VARCHAR2(5 CHAR) | Y | 성적(예 A+) |
| `remark` | VARCHAR2(200 CHAR) | Y | 비고 |
| `school_name` | VARCHAR2(100 CHAR) | Y | 학교 |
| `major_field` | VARCHAR2(50 CHAR) | Y | 전공계열 |
| `major_name` | VARCHAR2(100 CHAR) | Y | 전공 |
| `created_at` | TIMESTAMP | N | 등록일. 그 줄을 넣은 때(올린 때) |
| `created_by` | VARCHAR2(30 CHAR) | N | 등록자. 그 줄을 넣은 사람(올린 관리자)의 사번 |

- 제약: 기본 키 (`recruitment_id`, `applicant_number`, `sequence_number`). 접수번호로 찾을 때 이 기본 키 인덱스를 쓴다.

### 3.8 `new_grad_applicant_certificate` — 신입 어학및자격사항

지원자당 여러 줄. 받은 구조에 순서 칸이 없어 올릴 때 순번을 매긴다.

| 칸 | 형식 | NULL | 뜻 |
|---|---|---|---|
| `recruitment_id` | NUMBER(19) | N | 채용 시즌 → `new_grad_recruitment.id` |
| `upload_id` | NUMBER(19) | N | 넣은 올리기 |
| `applicant_number` | VARCHAR2(20 CHAR) | N | 접수번호 |
| `sequence_number` | NUMBER(10) | N | 순번. 받은 구조에 없어 올린 파일의 줄 순서대로 1부터 매긴다 |
| `category` | VARCHAR2(20 CHAR) | Y | 구분값(어학 · 자격증) |
| `certificate_name` | VARCHAR2(100 CHAR) | Y | 자격종류 |
| `certificate_grade` | VARCHAR2(30 CHAR) | Y | 자격등급 |
| `score` | NUMBER(6,1) | Y | 자격취득점수 |
| `maximum_score` | NUMBER(6,1) | Y | 자격만점 |
| `acquired_at` | TIMESTAMP | Y | 취득일자 |
| `certificate_number` | VARCHAR2(50 CHAR) | Y | 취득번호 |
| `test_location` | VARCHAR2(100 CHAR) | Y | 응시장소 |
| `created_at` | TIMESTAMP | N | 등록일. 그 줄을 넣은 때(올린 때) |
| `created_by` | VARCHAR2(30 CHAR) | N | 등록자. 그 줄을 넣은 사람(올린 관리자)의 사번 |

- 제약: 기본 키 (`recruitment_id`, `applicant_number`, `sequence_number`). 접수번호로 찾을 때 이 기본 키 인덱스를 쓴다.

### 3.9 `new_grad_applicant_award` — 신입 수상경력

지원자당 여러 줄.

| 칸 | 형식 | NULL | 뜻 |
|---|---|---|---|
| `recruitment_id` | NUMBER(19) | N | 채용 시즌 → `new_grad_recruitment.id` |
| `upload_id` | NUMBER(19) | N | 넣은 올리기 |
| `applicant_number` | VARCHAR2(20 CHAR) | N | 접수번호 |
| `sequence_number` | NUMBER(10) | N | 입력순서 |
| `award_type` | VARCHAR2(20 CHAR) | Y | 구분(교내 · 교외) |
| `award_year_month` | VARCHAR2(7 CHAR) | Y | 수상년월 |
| `award_name` | VARCHAR2(200 CHAR) | Y | 수상명 |
| `award_organization` | VARCHAR2(100 CHAR) | Y | 수상단체 |
| `award_detail` | CLOB | Y | 수상상세설명 |
| `created_at` | TIMESTAMP | N | 등록일. 그 줄을 넣은 때(올린 때) |
| `created_by` | VARCHAR2(30 CHAR) | N | 등록자. 그 줄을 넣은 사람(올린 관리자)의 사번 |

- 제약: 기본 키 (`recruitment_id`, `applicant_number`, `sequence_number`).

### 3.10 `new_grad_applicant_activity` — 신입 대내외활동

지원자당 여러 줄.

| 칸 | 형식 | NULL | 뜻 |
|---|---|---|---|
| `recruitment_id` | NUMBER(19) | N | 채용 시즌 → `new_grad_recruitment.id` |
| `upload_id` | NUMBER(19) | N | 넣은 올리기 |
| `applicant_number` | VARCHAR2(20 CHAR) | N | 접수번호 |
| `sequence_number` | NUMBER(10) | N | 입력순서 |
| `category` | VARCHAR2(20 CHAR) | Y | 구분(교내 · 교외) |
| `activity_type` | VARCHAR2(30 CHAR) | Y | 활동구분(동아리 · 봉사 · 공모전 등) |
| `start_year_month` | VARCHAR2(7 CHAR) | Y | 시작년월 |
| `end_year_month` | VARCHAR2(7 CHAR) | Y | 종료년월 |
| `activity_name` | VARCHAR2(200 CHAR) | Y | 활동명 |
| `activity_detail` | CLOB | Y | 활동상세설명 |
| `created_at` | TIMESTAMP | N | 등록일. 그 줄을 넣은 때(올린 때) |
| `created_by` | VARCHAR2(30 CHAR) | N | 등록자. 그 줄을 넣은 사람(올린 관리자)의 사번 |

- 제약: 기본 키 (`recruitment_id`, `applicant_number`, `sequence_number`).

### 3.11 `new_grad_applicant_career` — 신입 경력사항

지원자당 여러 줄.

| 칸 | 형식 | NULL | 뜻 |
|---|---|---|---|
| `recruitment_id` | NUMBER(19) | N | 채용 시즌 → `new_grad_recruitment.id` |
| `upload_id` | NUMBER(19) | N | 넣은 올리기 |
| `applicant_number` | VARCHAR2(20 CHAR) | N | 접수번호 |
| `sequence_number` | NUMBER(10) | N | 경력입력순서 |
| `company_name` | VARCHAR2(100 CHAR) | Y | 근무처 |
| `department` | VARCHAR2(100 CHAR) | Y | 부서명 |
| `position` | VARCHAR2(50 CHAR) | Y | 직위 |
| `job_duty` | VARCHAR2(100 CHAR) | Y | 직무 |
| `location` | VARCHAR2(100 CHAR) | Y | 소재지 |
| `is_intern` | VARCHAR2(1 CHAR) | Y | 인턴여부 `Y` · `N` |
| `career_detail` | CLOB | Y | 경력상세설명 |
| `created_at` | TIMESTAMP | N | 등록일. 그 줄을 넣은 때(올린 때) |
| `created_by` | VARCHAR2(30 CHAR) | N | 등록자. 그 줄을 넣은 사람(올린 관리자)의 사번 |

- 제약: 기본 키 (`recruitment_id`, `applicant_number`, `sequence_number`), `CHECK (is_intern IS NULL OR is_intern IN ('Y', 'N'))`.

### 3.12 `new_grad_applicant_essay` — 신입 에세이

지원자당 1줄. 엑셀이 한 줄에 주제와 글 네 쌍을 담아 오므로 받은 모양대로 둔다.

| 칸 | 형식 | NULL | 뜻 |
|---|---|---|---|
| `recruitment_id` | NUMBER(19) | N | 채용 시즌 → `new_grad_recruitment.id` |
| `upload_id` | NUMBER(19) | N | 넣은 올리기 |
| `applicant_number` | VARCHAR2(20 CHAR) | N | 접수번호. 채용 시즌과 함께 기본 키 |
| `essay_topic_1` | VARCHAR2(500 CHAR) | Y | 에세이주제1 |
| `essay_1` | CLOB | Y | 에세이1 |
| `essay_topic_2` | VARCHAR2(500 CHAR) | Y | 에세이주제2 |
| `essay_2` | CLOB | Y | 에세이2 |
| `essay_topic_3` | VARCHAR2(500 CHAR) | Y | 에세이주제3 |
| `essay_3` | CLOB | Y | 에세이3 |
| `essay_topic_4` | VARCHAR2(500 CHAR) | Y | 에세이주제4 |
| `essay_4` | CLOB | Y | 에세이4 |
| `created_at` | TIMESTAMP | N | 등록일. 그 줄을 넣은 때(올린 때) |
| `created_by` | VARCHAR2(30 CHAR) | N | 등록자. 그 줄을 넣은 사람(올린 관리자)의 사번 |

- 제약: 기본 키 (`recruitment_id`, `applicant_number`).

### 3.13 신입 지원자 정보 등록에서 PoC와 다른 점

- PoC는 파일 하나를 JSON 덩어리 한 칸에 통째로 넣고(`IV_NG_FILE.ROWS_JSON`), 정보 종류마다 시스템 전체에 한 줄만 둔다. 여기서는 받은 구조대로 줄 단위 표로 둔다. 지원자 한 명을 찾거나 고칠 때 파일 전체를 다시 쓰지 않는다.
- PoC는 같은 정보를 요약한 사본(`IV_CANDIDATE.PROFILE_JSON`)도 저장한다. 여기서는 원본 표만 두고, 요약이 필요하면 원본에서 만든다. 공통 지원자 표(3.24)에도 이름 같은 지원자 정보를 복사하지 않는다(2026-12-02 사용자가 권장안대로 정함).
- PoC는 마지막 올리기만 남긴다(`UPLOADED_AT` · `UPLOADED_BY` 는 이름 글자). 여기서는 올릴 때마다 한 줄씩, 사람은 사번으로 남긴다.
- PoC는 채용(`IV_RECRUITMENT`)을 두고 지원자가 채용 번호(`RECRUITMENT_ID`)를 가진다. 여기서도 신입은 채용 시즌(`new_grad_recruitment`, 3.2a) 아래에 두고 여덟 표 · 올린 기록이 가리킨다(2026-12-03 사용자 결정). PoC와 달리 진행 중 · 마감 상태, 자동 마감, 삭제 표시를 둔다. 경력은 시즌이 없다.
- 블라인드 칸을 버리는 것은 PoC와 같다. PoC는 버린 칸의 이름을 따로 적어 두지만(`BLINDED_FIELDS`), 여기서는 버리는 칸이 정해져 있어 적지 않는다.

### 3.14 에이전트 설정 일곱 표의 공통 규칙

`applicant_type` 부터 `report_item` 까지 함께 쓰는 것. 엔티티와 연결은 `db-entity-erd.md` 2절, 규칙은 `db-rules.md` 2절이다. 칸은 목업의 에이전트 화면(목록 · 질문 준비 · 꼬리 질문 추천 · 리포트 작성 탭)과 PoC 표를 견주어 정했다.

1. **면접 종류 하나 = 에이전트 하나.** 면접 종류를 더하면 같은 트랜잭션에서 질문 준비 · 꼬리 질문 추천 · 리포트 작성을 한 줄씩 만든다. 값은 다른 에이전트에서 복사하거나(목업의 "설정 복사") 프로그램의 기본값으로 채운다. 질문 유형을 복사할 때 목업은 마지막으로 테스트한 글(`tested_target_rule`)도 그대로 옮기지만, 질문 유형 가져오기(3.18)는 지운다. 복사도 지우는 쪽을 권한다(다른 유형의 지원자로 테스트한 것이므로). 아직 정하지 않았다(`db-rules.md` 13절 22번).
2. **면접 종류를 지울 때**는 그 면접 종류의 세 설정 줄과 그 아래 질문 유형 · 리포트 항목을 같은 트랜잭션에서 먼저 지운다. 외래 키에 `ON DELETE CASCADE` 를 걸지 않고 프로그램이 지운다.
3. **"기본값으로 되돌리기"의 기본값**(꼬리 질문 지침 · 리포트 항목 · 리포트 작성 지침)은 DB에 두지 않고 프로그램에 둔다. 설치할 때 넣는 처음 값도 같은 기본값이다.
4. **입력 범위**(최대 질문 수 1~10, 예상 꼬리 질문 수 0~4, 한 번에 추천할 꼬리 질문 수 1~3)는 `CHECK` 로도 막는다. 범위를 바꾸면 화면 · 서버 · 제약을 함께 고친다.
5. **대상 조건은 질문 유형의 글 한 칸이다**(2026-12-03 사용자 결정. 2026-12-01의 "대상 조건은 두지 않는다"를 바꿨다. 3.18). 대상 조건 표와 조건 방식(AND/OR) 칸은 여전히 없다. "참고할 지원자 정보"도 따로 두지 않고 대상 조건 글 안의 「」가 대신한다. AI는 질문을 만들 때 지원자 정보 전체(블라인드 칸 뺌)를 본다(2026-12-02 사용자가 권장안대로 정함).
6. 사람은 사번으로 남긴다(`created_by` · `updated_by`). PoC는 사람 이름 글자다.

### 3.15 `applicant_type` — 유형

구분(신입 · 경력) 아래의 지원자 갈래. 화면에서 더하지 않고, 처음 설치할 때 넣는다.

| 칸 | 형식 | NULL | 뜻 |
|---|---|---|---|
| `id` | NUMBER(19) | N | 기본 키. 표의 시퀀스(`표_sequence`)로 매긴다 |
| `track` | VARCHAR2(20 CHAR) | N | 구분. `NEW_GRAD`(신입) · `EXPERIENCED`(경력) |
| `applicant_type_code` | VARCHAR2(30 CHAR) | N | 유형 코드. 겹치지 않는다. 신입 원본의 유형 칸, 경력 원본의 경력 구분 칸과 같은 값이다 |
| `applicant_type_name` | VARCHAR2(50 CHAR) | N | 화면에 보이는 이름 |
| `sort_order` | NUMBER(10) | N | 화면에 보이는 순서 |
| `created_at` | TIMESTAMP | N | 등록일. 넣은 때 |
| `created_by` | VARCHAR2(30 CHAR) | Y | 등록자. 설치할 때 넣은 줄은 NULL |

- 제약: 기본 키 `id`, 유니크 `applicant_type_code`, `CHECK (track IN ('NEW_GRAD', 'EXPERIENCED'))`.
- 화면에서 고치지 않으므로 고친 일시 · 고친 사람이 없다.
- 처음 값(설치할 때 넣는다):

  | `track` | `applicant_type_code` | `applicant_type_name` | `sort_order` |
  |---|---|---|---|
  | `NEW_GRAD` | `OPEN` | 공채 | 1 |
  | `NEW_GRAD` | `INTERN` | 인턴 | 2 |
  | `NEW_GRAD` | `SCHOLARSHIP` | 장학생 | 3 |
  | `EXPERIENCED` | `PHD` | 신입박사 | 4 |
  | `EXPERIENCED` | `CAREER` | 기업경력 | 5 |
  | `EXPERIENCED` | `CAREER_PHD` | 기업경력+박사 | 6 |
  | `EXPERIENCED` | `CAREER_MASTER` | 기업경력+석사 | 7 |

- 경력의 코드는 목업 값이다. 채용 시스템이 주는 경력 구분 값을 받으면 그 값으로 바꾼다(2026-12-02 사용자가 권장안대로 정함). 값은 아직 받지 못했다(`db-rules.md` 13절).

### 3.16 `interview_kind` — 면접 종류

유형 아래에 매달린 면접 하나. **면접 종류 하나가 에이전트 하나다.** 관리자가 더하고 지우고 이름을 고친다(2026-11-27 사용자 결정).

| 칸 | 형식 | NULL | 뜻 |
|---|---|---|---|
| `id` | NUMBER(19) | N | 기본 키. 표의 시퀀스(`표_sequence`)로 매긴다 |
| `applicant_type_id` | NUMBER(19) | N | 어느 유형의 면접 종류인가 → `applicant_type.id` |
| `interview_kind_code` | VARCHAR2(30 CHAR) | N | 면접 종류 코드. 경력은 채용 시스템이 면접 일정에 주는 면접 종류 코드와 같다(관리자가 적는다). 신입은 시스템이 붙인다 |
| `interview_kind_name` | VARCHAR2(100 CHAR) | N | 화면에 보이는 이름(예: 인성 면접) |
| `sort_order` | NUMBER(10) | N | 유형 안의 순서 |
| `is_ai_enabled` | VARCHAR2(1 CHAR) | N | 면접 AI 사용 여부. `Y` 면 면접 방에서 녹음을 글로 받고 실시간 꼬리 질문을 추천한다 |
| `is_enabled` | VARCHAR2(1 CHAR) | N | 사용 여부. `N` 이면 새 질문을 만들지 않는다 |
| `has_been_enabled` | VARCHAR2(1 CHAR) | N | 사용 여부를 켠 적이 있는가. `Y` 면 꺼도 이미 만든 질문이 화면에 보인다 |
| `created_at` | TIMESTAMP | N | 등록일. 더한 때 |
| `created_by` | VARCHAR2(30 CHAR) | Y | 등록자. 더한 관리자의 사번. 설치할 때 넣은 줄은 NULL |
| `updated_at` | TIMESTAMP | Y | 마지막으로 고친 때 |
| `updated_by` | VARCHAR2(30 CHAR) | Y | 마지막으로 고친 사람의 사번 |

- 제약: 기본 키 `id`, 유니크 (`applicant_type_id`, `interview_kind_code`), 유니크 (`applicant_type_id`, `interview_kind_name`), `is_ai_enabled` · `is_enabled` · `has_been_enabled` 는 `IN ('Y', 'N')`.
- 연결: `applicant_type_id` → `applicant_type.id`(외래 키).
- 처음 값: 유형마다 `PERSONALITY`(인성 면접, 순서 1) · `JOB`(직무 면접, 순서 2) 두 줄, 모두 14줄. 면접 AI 사용 여부는 신입 `N` · 경력 `Y`, 사용 여부는 모두 `Y`(2026-11-26 사용자 결정).

규칙:

1. **더하기**: 경력은 관리자가 코드를 적는다(채용 시스템의 면접 종류 코드). 신입은 `KIND_` + 번호로 시스템이 붙인다(2026-12-02 사용자가 권장안대로 정함). 더할 때 3.14의 1번대로 세 설정 줄을 함께 만든다. 새로 더한 면접 종류의 사용 여부는 `N` 이다(목업과 같다. 설정을 마친 뒤 켠다). 이미 올린 그 유형의 지원자마다 면접 줄을 더한다(`db-rules.md` 5절 2번).
2. **코드 고치기**: 경력만, 그 면접 종류가 쓰인 적이 없을 때만 고칠 수 있다(아래 3번의 "쓰였다").
3. **지우기**: 그 면접 종류가 **쓰였으면** 지우지 못한다(409 `AGENT_IN_USE`). 쓰였다 = 그 면접 종류의 면접에 질문 묶음이나 면접 일정(신입 일정 · 경력 면접 일정)이 있다(2026-12-03. 면접 줄만 보면 더하자마자 지원자마다 면접 줄이 생겨 지우지 못하므로 바꿨다. 목업과 같다). 질문 은행을 설계하면 그 면접 종류의 질문도 센다(`db-rules.md` 13절 16번). 지울 때 질문 묶음 · 일정이 없는 면접 줄은 함께 지운다. 유형의 마지막 면접 종류도 지우지 못한다(409 `AGENT_LAST`). 쓰인 적이 있는 면접 종류는 지우는 대신 사용 여부를 끈다.
4. **사용 여부를 끄면** 면접 줄과 이미 만든 질문은 그대로 두고 새 질문만 만들지 않는다(`db-rules.md` 5절 2번). 켜면 `has_been_enabled` 를 `Y` 로 바꾼다.
5. 쓰인 곳(지원자 수 · 면접 수 · 리포트 수)은 저장하지 않고 읽을 때 센다.

### 3.17 `question_generation_setting` — 질문 준비

면접 종류마다 한 줄. 에이전트 상세의 "질문 준비" 탭에서 질문 유형을 뺀 나머지 값.

| 칸 | 형식 | NULL | 뜻 |
|---|---|---|---|
| `interview_kind_id` | NUMBER(19) | N | 기본 키. 어느 면접 종류의 질문 준비인가 → `interview_kind.id`(1 : 1) |
| `max_question_count` | NUMBER(2) | N | 최대 질문 수(1~10) |
| `expected_follow_up_count` | NUMBER(1) | N | 질문마다 예상 꼬리 질문 수(0~4) |
| `banned_question` | VARCHAR2(1000 CHAR) | Y | 공통 금지 질문. 이 면접 종류의 모든 질문 유형에 쓴다 |
| `created_at` | TIMESTAMP | N | 등록일. 면접 종류를 더할 때 함께 만든 때 |
| `created_by` | VARCHAR2(30 CHAR) | Y | 등록자. 설치할 때 넣은 줄은 NULL |
| `updated_at` | TIMESTAMP | Y | 마지막으로 고친 때 |
| `updated_by` | VARCHAR2(30 CHAR) | Y | 마지막으로 고친 사람의 사번 |

- 제약: 기본 키 `interview_kind_id`(1 : 1이 저절로 지켜진다), `CHECK (max_question_count BETWEEN 1 AND 10)`, `CHECK (expected_follow_up_count BETWEEN 0 AND 4)`.
- 연결: `interview_kind_id` → `interview_kind.id`(외래 키).
- 처음 값: 면접 종류마다 최대 질문 수 5, 예상 꼬리 질문 수 2(목업의 기본값).
- 기본 페르소나 칸(`default_persona_id`)은 없앴다(2026-12-03 사용자 결정 "기본페르소나 지정 부분을 삭제해주고"). 시스템이 만드는 기본 묶음은 늘 페르소나 없이 만들고(`interview_question_set.persona_id` = NULL), 면접위원이 다시 만들 때 고른 페르소나만 질문 묶음에 남는다.
- 목업은 공통 금지 질문과 나머지 값을 따로 저장하고 저장한 때도 따로 보인다. 여기서는 한 줄이므로 고친 때가 하나다.

### 3.18 `question_type` — 질문 유형

질문 준비마다 여러 개. 질문의 종류(예: 직무 전문성 검증, 협업과 갈등 조정)와 그 질문을 만드는 기준.

| 칸 | 형식 | NULL | 뜻 |
|---|---|---|---|
| `id` | NUMBER(19) | N | 기본 키. 표의 시퀀스(`표_sequence`)로 매긴다 |
| `question_generation_setting_id` | NUMBER(19) | N | 어느 질문 준비의 질문 유형인가 → `question_generation_setting.interview_kind_id` |
| `priority_order` | NUMBER(10) | N | 우선순위(1부터). 최대 질문 수를 넘으면 앞 순위부터 쓴다 |
| `question_type_name` | VARCHAR2(100 CHAR) | N | 질문 유형 이름 |
| `description` | VARCHAR2(500 CHAR) | N | 설명(어떤 지원자에게 맞는 질문인가) |
| `generation_criteria` | CLOB | N | 질문 생성 기준("이렇게 물어라") |
| `target_kind` | VARCHAR2(10 CHAR) | N | 질문 대상. `RULE`(조건에 해당하는 지원자) · `ALL`(모든 지원자) |
| `target_rule` | VARCHAR2(1000 CHAR) | Y | 대상 조건. 「지원자 정보.항목」을 넣은 글 그대로(예: 「학력사항.환산학점」이 4.3 이상인 지원자). AI에게 이 글이 그대로 간다. `ALL` 이면 NULL |
| `unsure_action` | VARCHAR2(10 CHAR) | N | 판단이 애매하면. `SKIP`(질문 만들지 않음) · `ASK`(질문 만들기) |
| `tested_target_rule` | VARCHAR2(1000 CHAR) | Y | 마지막으로 테스트한 대상 조건 글. 지금 `target_rule` 과 다르면 화면이 "테스트 안 함"으로 보인다. 테스트한 적이 없거나 `ALL` 이면 NULL |
| `question_examples` | VARCHAR2(1000 CHAR) | Y | 질문 예시. 한 줄에 하나 |
| `fallback_question` | VARCHAR2(500 CHAR) | Y | 대체 질문. AI가 질문을 못 만들 때 넣는다 |
| `banned_question` | VARCHAR2(1000 CHAR) | Y | 이 질문 유형의 금지 질문 |
| `is_enabled` | VARCHAR2(1 CHAR) | N | 사용 여부. `N` 이면 질문을 만들 때 건너뛴다 |
| `created_at` | TIMESTAMP | N | 등록일. 더한 때 |
| `created_by` | VARCHAR2(30 CHAR) | Y | 등록자. 더한 관리자의 사번 |
| `updated_at` | TIMESTAMP | Y | 마지막으로 고친 때 |
| `updated_by` | VARCHAR2(30 CHAR) | Y | 마지막으로 고친 사람의 사번 |

- 제약: 기본 키 `id`, 유니크 (`question_generation_setting_id`, `question_type_name`), `is_enabled IN ('Y', 'N')`, `target_kind IN ('RULE', 'ALL')`, `unsure_action IN ('SKIP', 'ASK')`.
  - **대상과 대상 조건**: `CHECK ((target_kind = 'RULE' AND target_rule IS NOT NULL) OR (target_kind = 'ALL' AND target_rule IS NULL AND tested_target_rule IS NULL))`
- 연결: `question_generation_setting_id` → `question_generation_setting.interview_kind_id`(외래 키). 질문 준비의 기본 키가 면접 종류 번호이므로 이 칸의 값도 그 면접 종류 번호다. 그래도 가리키는 표는 질문 준비다(2026-12-01 사용자 결정: 질문 유형은 질문 준비에 연결).
- 처음 값: 없다. 관리자가 넣는다(목업의 견본 질문 유형은 화면을 보기 위한 것이다).
- 우선순위는 순서를 바꿀 때 여러 줄을 한꺼번에 고치므로 유니크를 걸지 않는다. 서버가 1부터 빈틈없이 다시 매긴다.
- 질문 유형을 지우면 이미 만든 면접 질문은 남는다. 면접 질문의 `question_type_id` 를 먼저 NULL로 바꾸고, 이름은 면접 질문의 `question_type_name` 에 남는다(3.29). 판단 결과(3.30)도 같다.
- **대상 조건은 글 한 칸이다**(2026-12-03 사용자 결정: 새 목업을 기준으로 DB를 고친다. 2026-12-01의 "대상 조건은 개발에서 뺀다"를 바꿨다. `db-rules.md` 2절 5번). 조건 표 · 조건 방식(AND/OR) 칸은 두지 않는다. 「」 안은 화면 이름(지원자 정보 이름 + 점 + 항목 이름)이다. 화면 이름과 실제 칸의 짝은 표로 두지 않고 서버 코드에 둔다 **(임시)**(`db-rules.md` 2절 8번). 서버는 1,000자를 넘으면 받지 않는다.
- 이 구분에 없는 항목이 든 글, 기준이 모호한 글도 저장은 막지 않는다(목업이 "그대로 저장"을 한 번 묻고 저장한다).
- 목록의 상태(수정 필요 · 기준 확인 필요 · 테스트 안 함)는 **저장하지 않는다.** 읽을 때 대상 조건 글과 `tested_target_rule` 로 정한다.
- 테스트(실제 지원자 6명으로 해당 여부 보기)의 결과는 저장하지 않는다. 테스트한 글만 `tested_target_rule` 에 남긴다(저장할 때 함께).
- 「시스템 계산.…」 항목(총 경력 · 최대 공백 기간 · 졸업 후 경과, 개월)은 저장하지 않고 판단할 때 서버가 원본에서 계산한다 **(임시)**(`db-rules.md` 2절 9번).
- 다른 면접 종류에서 가져오면 새 줄로 복사한다(같은 구분만). 같은 이름이 있으면 이름 뒤에 " (가져옴)"을 붙이고, `tested_target_rule` 은 NULL로 둔다. 원래 줄과는 잇지 않는다.

### 3.19 `follow_up_setting` — 꼬리 질문 추천

면접 종류마다 한 줄. 면접 중 AI가 실시간 꼬리 질문을 추천하는 방법.

| 칸 | 형식 | NULL | 뜻 |
|---|---|---|---|
| `interview_kind_id` | NUMBER(19) | N | 기본 키. 어느 면접 종류의 설정인가 → `interview_kind.id`(1 : 1) |
| `generation_guide` | CLOB | N | AI에게 주는 지침 |
| `recommendation_count` | NUMBER(1) | N | 한 번에 추천할 꼬리 질문 수(1~3) |
| `use_persona_tone` | VARCHAR2(1 CHAR) | N | 페르소나 반영. `Y` 면 그 면접위원의 질문 묶음 페르소나(면접 스타일 · 꼬리 질문 가이드 · 지침)를 따라 추천한다 **(임시)**. 2026-12-02부터 페르소나에 말투 칸이 없어(모든 페르소나가 정중한 존댓말) 뜻을 바꿨다. 칸 이름은 그대로 둔다 |
| `banned_question` | VARCHAR2(1000 CHAR) | Y | 금지 질문(면접 중) |
| `created_at` | TIMESTAMP | N | 등록일 |
| `created_by` | VARCHAR2(30 CHAR) | Y | 등록자. 설치할 때 넣은 줄은 NULL |
| `updated_at` | TIMESTAMP | Y | 마지막으로 고친 때 |
| `updated_by` | VARCHAR2(30 CHAR) | Y | 마지막으로 고친 사람의 사번 |

- 제약: 기본 키 `interview_kind_id`(1 : 1이 저절로 지켜진다), `CHECK (recommendation_count BETWEEN 1 AND 3)`, `use_persona_tone IN ('Y', 'N')`.
- 연결: `interview_kind_id` → `interview_kind.id`(외래 키).
- 처음 값: 지침 "답변에서 구체적이지 않은 부분을 찾아 사실과 본인의 역할을 확인하는 질문을 만든다.", 추천 수 2, 페르소나 반영 `Y`, 금지 질문은 경력만 "전 직장의 영업 비밀에 해당하는 내용은 묻지 않는다."(목업의 기본값).
- 면접 AI 사용 여부가 `N` 인 면접 종류도 이 줄을 가진다. 쓰이지 않을 뿐이다.

### 3.20 `report_setting` — 리포트 작성

면접 종류마다 한 줄. 면접 뒤 AI 리포트를 쓰는 방법. 리포트 항목은 `report_item` 에 따로 둔다.

| 칸 | 형식 | NULL | 뜻 |
|---|---|---|---|
| `interview_kind_id` | NUMBER(19) | N | 기본 키. 어느 면접 종류의 설정인가 → `interview_kind.id`(1 : 1) |
| `include_good` | VARCHAR2(1 CHAR) | N | 리포트 항목마다 "잘 드러남"을 쓰는가 |
| `include_weak` | VARCHAR2(1 CHAR) | N | 리포트 항목마다 "미흡"을 쓰는가 |
| `include_unknown` | VARCHAR2(1 CHAR) | N | 리포트 항목마다 "확인 안 됨"을 쓰는가 |
| `include_quote` | VARCHAR2(1 CHAR) | N | 리포트 항목마다 근거가 된 답변을 인용하는가 |
| `writing_guide` | CLOB | N | 리포트 작성 지침 |
| `created_at` | TIMESTAMP | N | 등록일 |
| `created_by` | VARCHAR2(30 CHAR) | Y | 등록자. 설치할 때 넣은 줄은 NULL |
| `updated_at` | TIMESTAMP | Y | 마지막으로 고친 때(리포트 항목을 고친 때 포함) |
| `updated_by` | VARCHAR2(30 CHAR) | Y | 마지막으로 고친 사람의 사번 |

- 제약: 기본 키 `interview_kind_id`(1 : 1이 저절로 지켜진다), 네 `include_` 칸은 `IN ('Y', 'N')`, **하나 이상 `Y`**: `CHECK (include_good = 'Y' OR include_weak = 'Y' OR include_unknown = 'Y' OR include_quote = 'Y')`.
- 연결: `interview_kind_id` → `interview_kind.id`(외래 키).
- 처음 값: 잘 드러남 · 미흡 · 인용 `Y`, 확인 안 됨 `N`, 지침 "점수나 등급은 매기지 않는다. 리포트 항목마다 잘 드러난 부분과 미흡했던 부분을 서술하고 근거가 된 답변을 인용한다. 합격 여부 판단은 쓰지 않는다."(목업의 기본값).
- 목업 · PoC의 `include.bad` 는 화면 이름("미흡")에 맞춰 `include_weak` 로 바꿨다.

### 3.21 `report_item` — 리포트 항목

리포트 작성마다 여러 개. AI 리포트를 나눠 정리하는 기준(예: 직무 역량, 문제 해결).

| 칸 | 형식 | NULL | 뜻 |
|---|---|---|---|
| `id` | NUMBER(19) | N | 기본 키. 표의 시퀀스(`표_sequence`)로 매긴다 |
| `report_setting_id` | NUMBER(19) | N | 어느 리포트 작성의 항목인가 → `report_setting.interview_kind_id` |
| `sort_order` | NUMBER(10) | N | 리포트에 나오는 순서(1부터) |
| `item_name` | VARCHAR2(100 CHAR) | N | 리포트 항목 이름 |
| `description` | VARCHAR2(500 CHAR) | Y | 무엇을 보는 항목인가 |
| `created_at` | TIMESTAMP | N | 등록일. 더한 때 |
| `created_by` | VARCHAR2(30 CHAR) | Y | 등록자. 설치할 때 넣은 줄은 NULL |
| `updated_at` | TIMESTAMP | Y | 마지막으로 고친 때 |
| `updated_by` | VARCHAR2(30 CHAR) | Y | 마지막으로 고친 사람의 사번 |

- 제약: 기본 키 `id`, 유니크 (`report_setting_id`, `item_name`).
- 연결: `report_setting_id` → `report_setting.interview_kind_id`(외래 키). 리포트 작성의 기본 키가 면접 종류 번호이므로 이 칸의 값도 그 면접 종류 번호다. 그래도 가리키는 표는 리포트 작성이다(2026-12-01 사용자 결정).
- 처음 값(목업의 기본값. 경력 직무 면접은 두 줄, 나머지는 세 줄):

  | 면접 종류 | 구분 | 항목(순서대로) |
  |---|---|---|
  | `JOB` | 신입 | 직무 역량 · 문제 해결 · 협업과 소통 |
  | `JOB` | 경력 | Job Description · 보유역량 FIT(2026-12-03 사용자 결정: 리포트 항목에 글로벌인재포털의 평가 항목을 넣는다. 경력 인성 면접의 항목은 아직 받지 못해 아래 견본 그대로다) |
  | `PERSONALITY` | 신입 | 협업과 소통 · 태도와 책임감 · 가치관 |
  | `PERSONALITY` | 경력 | 협업과 소통 · 이직 동기 · 조직 적응 |

규칙:

1. 화면은 항목 목록을 한꺼번에 저장한다. 서버는 **있던 항목은 `id` 를 그대로 두고 고치고**, 빠진 항목은 지우고, 새 항목은 더한다. 모두 지우고 다시 넣지 않는다(항목마다 고친 일시 · 고친 사람이 남게 하기 위해서다).
2. 리포트 항목은 하나 이상이어야 저장할 수 있다(목업과 같음).
3. AI 리포트는 이 표를 가리키지 않고, 만든 때의 항목 이름을 리포트 내용(JSON) 안에 남긴다(3.56). 그래서 항목을 고치거나 지워도 지난 리포트는 바뀌지 않는다.
4. **면접 평가(3.55a)는 이 표를 가리킨다**(2026-12-03 사용자 결정: 리포트 항목 = 경력 면접 후 평가 항목). 항목을 지우면 면접 평가의 `report_item_id` 를 먼저 NULL로 바꾼다. 경력 리포트 항목은 관리자가 글로벌인재포털의 평가 항목과 같게 적는다.

### 3.22 `persona` — 페르소나

이미 만든 질문을 어떻게 물을지 바꾸는 방식. 질문 유형(무엇을 · 누구에게)은 바꾸지 않는다. 말투는 모든 페르소나가 정중한 존댓말로 같다. 모든 면접 종류가 같이 쓴다. 질문 묶음(만들 때 쓴 페르소나)만 가리킨다(2026-12-03 질문 준비의 기본 페르소나를 없앰). 페르소나 메뉴에서 관리자가 고친다. 칸은 2026-12-02 목업(참고 목업의 페르소나 기능)을 따른다(2026-12-03 고침).

| 칸 | 형식 | NULL | 뜻 |
|---|---|---|---|
| `id` | NUMBER(19) | N | 기본 키. 표의 시퀀스(`표_sequence`)로 매긴다 |
| `persona_name` | VARCHAR2(100 CHAR) | N | 페르소나 이름. 겹치지 않는다 |
| `description` | VARCHAR2(1000 CHAR) | N | 설명. 면접위원이 페르소나를 고를 때 보는 문장 |
| `interview_style` | VARCHAR2(1000 CHAR) | N | 면접 스타일. AI에게 그대로 주는 지시문("~를 묻고, ~하면 ~를 다시 묻는다") |
| `question_length` | VARCHAR2(10 CHAR) | N | 질문 길이. `SHORT`(짧게) · `MEDIUM`(보통) · `LONG`(자세히) |
| `follow_up_guide` | VARCHAR2(1000 CHAR) | Y | 꼬리 질문 가이드. 경우별(답변이 모호하면 · 성과가 과해 보이면 · 답변이 충분하면) 여러 줄 |
| `guard_rule` | VARCHAR2(1000 CHAR) | Y | 이 페르소나만의 지침(예: 모든 지원자에게 같은 표현으로 묻는다) |
| `badge_tone` | VARCHAR2(30 CHAR) | N | 이름 배지의 색. 코드 그룹 `BADGE_COLOR`(3.60 끝)의 코드 값(예 `NAVY`). 관리자가 페르소나 추가 · 수정 팝업에서 고른다 |
| `is_enabled` | VARCHAR2(1 CHAR) | N | 사용 여부. `N` 이면 고를 수 없다 |
| `created_at` | TIMESTAMP | N | 등록일 |
| `created_by` | VARCHAR2(30 CHAR) | Y | 등록자. 설치할 때 넣은 줄은 NULL |
| `updated_at` | TIMESTAMP | Y | 마지막으로 고친 때 |
| `updated_by` | VARCHAR2(30 CHAR) | Y | 마지막으로 고친 사람의 사번 |

- 제약: 기본 키 `id`, 유니크 `persona_name`, `CHECK (question_length IN ('SHORT', 'MEDIUM', 'LONG'))`, `is_enabled IN ('Y', 'N')`. 배지 색에는 `CHECK` 를 두지 않는다(관리자가 코드를 더하므로 값이 늘어난다. 서버가 검사한다). 코드 표로 외래 키도 걸지 않는다(3.59 규칙 7).
- 처음 값: 목업의 견본 다섯(전통형 `NAVY` 보통 · 행동 탐색형 `GREEN` 자세히 · 상황 가정형 `GRAY` 보통 · 기술 심층형 `NAVY` 보통 · 컬처핏형 `GREEN` 보통), 모두 사용 `Y`. 글은 목업 `mocks/data.js` 그대로이고 생성 스크립트에 있다.
- 배지 색(2026-12-04 사용자 결정 "배지색을 코드값으로 관리하고 선택하는 화면을 만들자"): 관리자가 고른다. 새로 만들 때는 서버가 미리 골라 준다: 사용 중인 배지 색 코드를 순서(`sort_order`)대로 늘어놓고, 지우지 않은 페르소나 수를 색 개수로 나눈 나머지 자리의 색. 없는 코드나 **새로 고른** 색이 사용을 끈 색이면 400 `BADGE_COLOR_INVALID`. 지금 색과 같으면 사용 여부를 보지 않는다(이름만 고쳐 저장할 수 있게). 빨강 · 주황 · 분홍은 처음 값에 없다(오류 · 경고 · 진행 중의 색). 관리자가 더하는 것은 막지 않는다(2026-12-05 사용자 "니 제안대로 하자". 색 값만으로 뜻을 판단하기 어렵다).

규칙:

1. 이름이 겹치면 409 `PERSONA_NAME_TAKEN`, 비었으면 400 `PERSONA_NAME_REQUIRED`, 설명이 비면 400 `PERSONA_DESCRIPTION_REQUIRED`, 면접 스타일이 비면 400 `PERSONA_STYLE_REQUIRED`(목업과 같은 코드).
2. 페르소나가 **질문 묶음에 가리켜지고 있으면 지우지 못하고** 사용을 끈다(2026-12-02 사용자가 권장안대로 정함). 오류 코드는 409 `PERSONA_IN_USE` "쓰고 있는 페르소나는 지울 수 없습니다. 사용을 꺼 주세요." **(임시)**. 목업은 바로 지운다. 지난 질문 묶음이 어떤 페르소나로 만들었는지 남기기 위해서다.
3. 처음 넣은 페르소나는 지우지 못한다는 규칙(`is_custom`, `PERSONA_BUILT_IN`)과 사용 중인 것을 하나 이상 남긴다는 규칙(`PERSONA_LAST_ONE`)은 없앴다(2026-12-03. 2026-12-02 목업이 참고 목업의 페르소나 기능으로 바뀌며 뺐다). 면접위원의 전체 다시 만들기("페르소나 적용하기")는 페르소나를 꼭 하나 고른다(2026-12-03). 모두 끄면 페르소나 적용하기는 할 수 없고, 고른 질문만 다시 만들기(페르소나 없이)는 그대로 된다.
4. 사용을 끈 페르소나는 면접위원이 질문을 다시 만들 때 고를 수 없다. 이미 그 페르소나로 만든 질문 묶음은 그대로 둔다. 예전의 "기본 페르소나가 꺼졌으면 페르소나 없이 만든다"(2026-12-02)는 기본 페르소나를 없애며 함께 없앴다(2026-12-03).

### 3.23 에이전트 설정 · 페르소나에서 PoC와 다른 점

- 표 이름: PoC `IV_RECRUIT_TYPE` → `applicant_type`, `IV_INTERVIEW_KIND` → `interview_kind`, `IV_QUESTION_SETTING` → `question_generation_setting`. 나머지는 `IV_` 만 뗐다.
- PoC는 질문 유형이 면접 종류를 가리킨다(`IV_QUESTION_TYPE.INTERVIEW_KIND_ID`). 여기서는 질문 준비를 가리킨다(2026-12-01 사용자 결정).
- PoC의 대상 조건 표(`IV_QTYPE_CONDITION`)와 조건 방식 칸(`CONDITION_JOIN`)을 두지 않는다(2026-12-01 사용자 결정). 대신 대상 조건을 글 한 칸(`target_rule`)에 둔다(2026-12-03 사용자 결정).
- PoC 페르소나의 질문 방식 · 꼬리 질문 방식 · 어울리는 때 칸이 없다. 대신 면접 스타일 · 질문 길이 · 꼬리 질문 가이드를 둔다(2026-12-02 목업).
- PoC는 공통 금지 질문을 저장한 때 · 사람을 따로 둔다(`BAN_AT` · `BAN_BY`). 여기서는 질문 준비 한 줄의 고친 때 · 사람 하나다.
- PoC는 유형에 사용 여부(`IS_ENABLED`)가 있다. 목업에는 유형을 끄는 화면이 없어 두지 않았다.
- PoC의 페르소나 추천(`IS_RECOMMENDED`)은 목업에서 뺀 값이라 두지 않았다.
- PoC의 긴 글은 모두 `CLOB` 이다. 여기서는 긴 지침(질문 생성 기준 · 꼬리 질문 지침 · 리포트 작성 지침)만 `CLOB` 이고 나머지는 `VARCHAR2` 다.
- 예 · 아니오 값은 PoC의 숫자 1 · 0 대신 `Y` · `N` 이다. 사람은 PoC의 이름 글자 대신 사번이다.

### 3.24 `applicant` — 공통 지원자

신입 · 경력 공통의 지원자 한 명. 지원자를 올리거나 가져올 때 만든다(`db-rules.md` 5절 1번). 질문 · 사전 리포트 · 면접 방 · 리포트는 이 표와 면접 표를 가리킨다. 이름 같은 지원자 정보는 원본 표(신입 `new_grad_applicant`, 경력 `experienced_applicant`)에만 있고 여기에 복사하지 않는다(2026-12-02 사용자가 권장안대로 정함). 신입과 경력은 메뉴가 나뉘어 있어 각 화면이 자기 원본만 읽으면 된다.

| 칸 | 형식 | NULL | 뜻 |
|---|---|---|---|
| `id` | NUMBER(19) | N | 기본 키. 표의 시퀀스(`표_sequence`)로 매긴다 |
| `track` | VARCHAR2(20 CHAR) | N | 구분. `NEW_GRAD`(신입) · `EXPERIENCED`(경력) |
| `new_grad_recruitment_id` | NUMBER(19) | Y | 신입의 채용 시즌 → `new_grad_recruitment.id`. 신입은 반드시 채우고 경력은 NULL(2026-12-03) |
| `applicant_number` | VARCHAR2(20 CHAR) | N | 원본 키. 신입은 접수번호(채용 시즌 안에서 겹치지 않는다), 경력은 지원자ID |
| `applicant_type_id` | NUMBER(19) | N | 지금 유형 → `applicant_type.id` |
| `created_at` | TIMESTAMP | N | 등록일. 처음 올리거나 가져온 때 |
| `created_by` | VARCHAR2(30 CHAR) | Y | 등록자. 올리거나 가져온 관리자의 사번 |

- 제약: 기본 키 `id`, 유니크 (`new_grad_recruitment_id`, `track`, `applicant_number`)(`db-rules.md` 5절 5번. 채용 시즌을 앞에 둬서 그 시즌의 지원자 목록 찾기와 채용 시즌 외래 키를 이 유니크가 맡는다. 2026-12-04), `CHECK (track IN ('NEW_GRAD', 'EXPERIENCED'))`.
  - **신입만 채용 시즌**: `CHECK ((track = 'NEW_GRAD' AND new_grad_recruitment_id IS NOT NULL) OR (track = 'EXPERIENCED' AND new_grad_recruitment_id IS NULL))`
  - 유니크는 신입이면 (채용 시즌, 구분, 접수번호), 경력이면 (NULL, 구분, 지원자ID)가 겹치지 않게 막는다. Oracle은 일부 칸만 NULL인 유니크 키도 나머지 칸이 같으면 겹침으로 보므로, 경력 지원자ID도 한 줄만 있을 수 있다(2026-12-03. 그 전에는 (`track`, `applicant_number`)).
- 연결: `applicant_type_id` → `applicant_type.id`, `new_grad_recruitment_id` → `new_grad_recruitment.id`(외래 키). 원본 표와는 글자로 잇는다(외래 키 없음): 신입은 (`new_grad_recruitment_id`, `applicant_number`) = 신입 기본사항의 (`recruitment_id`, `applicant_number`), 경력은 `applicant_number` = 경력 기본사항의 지원자ID.
- 구분과 유형의 구분이 같아야 한다(`applicant.track` = `applicant_type.track`). 표가 달라 제약으로 막지 못하므로 서버가 맞춘다.
- 이 표는 화면에서 고치지 않는다. 다시 올리거나 가져왔더니 유형이 바뀌면 `applicant_type_id` 만 바꾼다(`db-rules.md` 5절 6번). 화면에서 고치는 표가 아니므로 고친 일시 · 고친 사람은 두지 않는다(`db-rules.md` 0절 9번). 언제 누가 올리거나 가져왔는지는 올린 기록(`new_grad_applicant_upload`) · 가져온 기록(`experienced_applicant_import`)에 남는다.
- **신입 채용 시즌**(2026-12-03 사용자 결정): 신입 줄은 채용 시즌을 가진다. 같은 접수번호라도 시즌이 다르면 다른 줄이다. 면접 · 사전 리포트 · 질문 · 판단 결과는 이 표를 거쳐 시즌을 알므로 칸을 두지 않는다. 시즌을 지우면 이 표와 그 아래 줄은 그대로 남고, 신입 화면과 자동 작업은 지우지 않은 시즌을 거쳐 읽으므로 보이지 않는다(3.2a의 8번).
- 지울 때(신입은 같은 채용 시즌에 다시 올렸더니, 경력은 다시 가져왔더니 빠진 지원자, 면접일 전): 그 지원자의 면접 줄을 모두 지우고(3.25의 "면접 줄을 지울 때"), 사전 리포트 × 첨부파일 → 사전 리포트를 지운 뒤 이 줄을 지운다(`db-rules.md` 5절 3번).

### 3.25 `interview` — 면접

지원자 한 명의 면접 종류 하나. 지원자를 올리거나 가져올 때 그 유형의 면접 종류마다 한 줄씩 만든다. 면접일은 일정이 들어오면 채운다.

| 칸 | 형식 | NULL | 뜻 |
|---|---|---|---|
| `id` | NUMBER(19) | N | 기본 키. 표의 시퀀스(`표_sequence`)로 매긴다 |
| `applicant_id` | NUMBER(19) | N | 누구의 면접인가 → `applicant.id` |
| `interview_kind_id` | NUMBER(19) | N | 어느 면접 종류인가 → `interview_kind.id` |
| `interview_at` | TIMESTAMP | Y | 면접일. 날짜만 쓰고 시각은 00:00이다. 일정이 없으면 NULL. 경력의 시작 · 끝 시각과 장소는 경력 면접 일정 표에 있다 |
| `created_at` | TIMESTAMP | N | 등록일. 만든 때 |
| `created_by` | VARCHAR2(30 CHAR) | Y | 등록자. 지원자를 올리거나 가져온 관리자의 사번. 면접 종류를 더해 생긴 줄은 그 관리자 |
| `updated_at` | TIMESTAMP | Y | 마지막으로 면접일이 바뀐 때 |
| `updated_by` | VARCHAR2(30 CHAR) | Y | 그 일정을 올리거나 고친 관리자의 사번. 경력 일정을 가져와 바뀐 것은 가져온 관리자 |

- 제약: 기본 키 `id`, 유니크 (`applicant_id`, `interview_kind_id`).
- 연결: `applicant_id` → `applicant.id`, `interview_kind_id` → `interview_kind.id`(외래 키).
- 찾기용 인덱스: `interview_at`(날짜별 면접 목록), `interview_kind_id`(면접 종류를 지울 때 그 종류의 면접 줄 찾기, 2026-12-04).
- **상태 칸이 없다.** 신입은 상태를 관리하지 않는다(4차 미팅 D5). 경력의 진행 중 · 끝남은 면접 방(`interview_session.session_status`, 3.50)에서 읽는다. "취소"도 두지 않는다(`db-rules.md` 10절 5번).
- **면접일이 지났는가**는 `interview_at` 과 오늘 날짜로 본다. 원본 · 일정 · 질문을 잠그는 규칙(`db-rules.md` 4절 5번 · 7절 5번 · 10절 7번)이 모두 이 칸을 쓴다.
- 면접 종류의 유형과 지원자의 유형이 같아야 한다. 서버가 맞춘다.
- **면접 줄을 지울 때**(빠진 지원자 · 유형이 바뀐 지원자, 면접일 전, `db-rules.md` 5절 3 · 6번): 면접위원 메모 → 면접 평가(3.55a. 면접이 끝난 뒤에만 생기므로 면접일 전에는 보통 없다) → 면접 질문 → 질문 묶음 → 면접 × 면접위원 순서로 먼저 지우고, 경력 면접 일정이 그 면접을 가리키면 `interview_id` 를 NULL로 바꾼 뒤 면접 줄을 지운다. 면접 방 · AI 리포트 · 메일은 면접일부터 생기므로 면접일 전에는 없다.

### 3.26 사전 리포트 · 질문 세 표의 공통 규칙

`pre_interview_report` · `interview_question_set` · `interview_question` 에 함께 쓰는 것. 규칙은 `db-rules.md` 6절이다. 판단 결과(3.30)는 기본 묶음에 딸려 묶음과 함께 남는다.

1. **지난 것을 남긴다.** 사전 리포트와 질문 묶음은 다시 만들면 새 줄을 넣고, 앞의 줄은 `is_current` 를 `N` 으로 바꾼다. 지금 쓰는 줄은 사전 리포트는 지원자마다 하나, 질문 묶음은 면접 × 만든 쪽(기본 / 그 면접위원)마다 하나다. 이것은 함수 인덱스(`CASE WHEN is_current = 'Y' THEN … END`)로 막는다.
2. **"다시 만들 것" 표시.** 지원자 정보 · 첨부파일이 바뀌면 지금 쓰는 사전 리포트 · 기본 질문 묶음의 `needs_regeneration` 을 `Y` 로 바꾸고 까닭을 남긴다(`db-rules.md` 5절 7번 · 8절 4번). 다음 저녁 자동 생성이 새 줄을 만들고, 새 줄의 `creation_cause` 에 그 까닭을 옮긴다. 화면은 다시 만들기 전까지 앞의 내용을 그대로 보여 준다.
3. **처음 만들기 전에는 줄이 없다**(2026-12-02 사용자가 권장안대로 정함). 질문 묶음이 없는 면접이 화면의 "만들기 전"이다. 면접 줄과 함께 빈 묶음을 미리 만들지 않는다. 저녁 자동 생성은 지금 쓰는 기본 묶음이 없거나 "다시 만들 것"인 면접을 고른다.
4. **까닭 코드**(`creation_cause` · `needs_regeneration_cause`): `FIRST`(처음) · `APPLICANT_INFO_CHANGED`(지원자 정보가 바뀜) · `ATTACHMENT_CHANGED`(첨부파일 원본이 바뀜) · `MANUAL`(사람이 다시 만들기를 누름).
5. 만드는 동안은 `RUNNING` 인 줄이 지금 쓰는 줄이 아니다. 다 만들어지면 그 줄을 `is_current` = `Y` 로, 앞의 줄을 `N` 으로 한 트랜잭션에서 바꾼다. 실패하면 앞의 줄을 그대로 쓴다(실패한 줄은 기록으로 남는다).
6. **고른 질문만 다시 만들기**(2026-12-03 사용자 지시 "선택한 질문들만 재 생성"). 관리자의 지원자 팝업과 면접위원의 질문 준비 화면(신입 조 준비 · 경력 면접 준비)에서 질문 · 예상 꼬리 질문을 골라 그것만 새로 만든다. 지난 것을 남기는 1번 규칙을 그대로 따른다.
   - 지금 쓰는 묶음(바탕 묶음)을 고치지 않고 **새 묶음을 한 줄 넣는다**. `regeneration_scope = 'SELECTED'`, `base_question_set_id` = 바탕 묶음, `creation_cause = 'MANUAL'`. `pre_interview_report_id` · `target_question_count` 는 바탕 묶음의 값을 옮겨 적는다. **사전 리포트는 다시 만들지 않는다.**
   - **누가 눌렀나에 따라 새 묶음의 주인이 다르다**(2026-12-03 사용자가 권장안대로 정함).
     - 관리자: 바탕은 기본 묶음이다. 새 묶음도 기본(`DEFAULT`, 사번 NULL)이고 페르소나는 바탕의 값을 옮겨 적는다. 그 면접의 기본 질문이 바뀐다.
     - 면접위원: 바탕은 그 면접위원의 지금 묶음이고, 없으면 기본 묶음이다. 새 묶음은 늘 **그 면접위원의 묶음**(`INTERVIEWER`, 누른 사람의 사번)이다. 페르소나는 바탕이 그 면접위원의 묶음이면 옮겨 적고, 기본 묶음이면 NULL이다. 기본 묶음과 다른 면접위원의 묶음은 바뀌지 않는다. 뒤에 관리자가 기본 묶음을 다시 만들어도 이 묶음은 옮겨 적은 사본이라 그대로다.
   - 고르지 않은 질문과 꼬리 질문은 새 묶음으로 **옮겨 적는다**(`copied_from_question_id` = 바탕 묶음의 그 줄). 고른 질문은 AI가 같은 질문 유형으로 새로 만들고(`copied_from_question_id` NULL), 그 꼬리 질문도 함께 새로 만든다. 꼬리 질문만 골랐으면 위 질문은 옮겨 적고 그 꼬리 질문만 새로 만든다. 순서(`sequence_number`)는 바탕 묶음과 같다.
   - 대상을 다시 판단하지 않는다. 새 묶음이 기본 묶음이면(관리자) 바탕 묶음의 판단 결과(3.30)를 새 묶음으로 옮겨 적는다. 새 묶음이 면접위원의 묶음이면 판단 결과를 옮기지 않는다(판단 결과는 기본 묶음에만 있다, 3.30 규칙 1).
   - `generation_result` 는 새 묶음의 질문으로 다시 정한다: 대체 질문이 남아 있으면 `FALLBACK`, 준비된 질문 수가 목표보다 적으면 `SHORT`(고른 것만 다시 만들어서는 모자란 질문을 채우지 않는다. 전체 다시 만들기로 채운다), 아니면 `OK`. AI가 고른 질문을 못 만들면 그 자리에 질문 유형의 대체 질문을 넣는다. 묶음 전체가 실패하면 5번처럼 바탕 묶음을 그대로 쓴다.
   - 서버는 고른 줄이 지금 쓰는 묶음의 줄인지 본다. 아니면 409 `QUESTION_CHANGED`(화면이 낡았다). 잠김 · 만드는 중은 전체 다시 만들기와 같은 409다.
   - 마감한 신입 채용 시즌의 지원자는 고른 질문만 다시 만들기도 막는다(409 `SEASON_CLOSED`, 3.2a의 6번).
   - 화면의 "다시 만듦"은 지금 쓰는 묶음이 `SELECTED` 이고 그 줄의 `copied_from_question_id` 가 NULL인 질문이다(마지막으로 고른 것만 표시한다). 결과 줄의 "n개 다시 만듦"은 그런 줄 가운데, 위 질문과 함께 새로 만든 꼬리 질문을 뺀 수다.

7. **신입 채용 시즌**(2026-12-03): 마감하거나 지운 시즌의 신입 지원자는 저녁 자동 생성이 고르지 않고, 사람이 다시 만들 수도 없다(3.2a의 6 · 8번). 이미 만든 사전 리포트 · 질문은 마감한 시즌에서는 그대로 보이고, 지운 시즌에서는 보이지 않는다.

### 3.27 `pre_interview_report` — 사전 리포트

지원자 한 명의 사전 리포트 한 번. 질문을 만들 때 함께 본다.

| 칸 | 형식 | NULL | 뜻 |
|---|---|---|---|
| `id` | NUMBER(19) | N | 기본 키. 표의 시퀀스(`표_sequence`)로 매긴다 |
| `applicant_id` | NUMBER(19) | N | 누구의 사전 리포트인가 → `applicant.id` |
| `generation_status` | VARCHAR2(20 CHAR) | N | 만든 결과. `RUNNING`(만드는 중) · `SUCCEEDED`(만들어짐) · `FAILED`(실패) |
| `content` | CLOB | Y | 사전 리포트 전체. 한 줄 요약 · 핵심 · 확인할 점 · 이력을 JSON 하나로 담는다(아래). 만드는 중이거나 실패했으면 NULL |
| `failure_reason` | VARCHAR2(1000 CHAR) | Y | 실패한 까닭 |
| `ai_model_name` | VARCHAR2(100 CHAR) | Y | 만들 때 쓴 AI 모델 이름(예: Gemma 4). 시작하기 전에 실패했으면 NULL |
| `creation_cause` | VARCHAR2(30 CHAR) | N | 만든 까닭(3.26의 4번) |
| `is_current` | VARCHAR2(1 CHAR) | N | 지금 쓰는 사전 리포트인가 |
| `needs_regeneration` | VARCHAR2(1 CHAR) | N | 다시 만들 것인가 |
| `needs_regeneration_cause` | VARCHAR2(30 CHAR) | Y | 다시 만들 까닭(3.26의 4번) |
| `generated_at` | TIMESTAMP | Y | 다 만든 때 |
| `created_at` | TIMESTAMP | N | 등록일. 만들기 시작한 때 |
| `created_by` | VARCHAR2(30 CHAR) | Y | 등록자. 다시 만들기를 누른 사람의 사번. 저녁 자동 생성은 NULL |

- 제약: 기본 키 `id`, `generation_status IN ('RUNNING', 'SUCCEEDED', 'FAILED')`, `creation_cause` · `needs_regeneration_cause` 는 3.26의 네 값, `is_current` · `needs_regeneration` 은 `IN ('Y', 'N')`, `CHECK (needs_regeneration = 'N' OR needs_regeneration_cause IS NOT NULL)`.
- 연결: `applicant_id` → `applicant.id`(외래 키).
- 지금 쓰는 줄은 지원자마다 하나: 함수 유니크 인덱스 `(CASE WHEN is_current = 'Y' THEN applicant_id END)`.
- 찾기용 인덱스: `applicant_id`.
- **사전 리포트는 한 칸으로 받는다**(2026-12-02 사용자 결정). `content` 의 모양: `{ "headline": 한 줄 요약, "points": [핵심 글, …], "checks": [확인할 점, …], "history": [{ "label": "학력", "text": "…" }, …] }`. AI가 만든 그대로 담고, 화면에 보이기만 하며 DB에서 찾지 않는다. 모양이 바뀌어도 표를 고치지 않아도 된다. 블라인드 칸(신입: 생년월일 · 국적 · 병역 · 학교지역, 경력: 성별 · 국적 · 병역)은 넣지 않는다. 화면의 "요약과 질문에서 제외한 항목"은 이 구분별 고정 목록이라 저장하지 않고 서버가 응답에 붙인다(2026-12-03).
- 사람이 고치지 않으므로 고친 일시 · 고친 사람이 없다. 상태 · "다시 만들 것" · 지금 쓰는지는 서버가 바꾼다.
- **AI 모델 이름을 남긴다**(2026-12-02 사용자가 권장안대로 정함). 작업마다 쓰는 모델은 Agent 설정 파일로 바뀔 수 있으므로(시스템 관리 > AI 모델 탭은 2026-11-28부터 보기 전용이다), 어떤 모델로 만든 결과인지 남겨 품질 문제를 따라간다(PoC `IV_BRIEFING.MODEL_NAME` 과 같다). 질문 묶음도 같다.
- 경력은 이 사전 리포트가 첨부파일을 어떻게 썼는지 `pre_interview_report_attachment`(3.44)에 남긴다.

### 3.28 `interview_question_set` — 질문 묶음

한 번 만든 질문 한 벌. 기본 묶음(시스템이 면접마다 만듦)과 면접위원 묶음(면접위원이 다른 페르소나로 다시 만듦)을 같은 표에 두고 `creator_kind` 로 나눈다.

| 칸 | 형식 | NULL | 뜻 |
|---|---|---|---|
| `id` | NUMBER(19) | N | 기본 키. 표의 시퀀스(`표_sequence`)로 매긴다 |
| `interview_id` | NUMBER(19) | N | 어느 면접의 질문인가 → `interview.id` |
| `creator_kind` | VARCHAR2(20 CHAR) | N | 만든 쪽. `DEFAULT`(기본) · `INTERVIEWER`(면접위원) |
| `interviewer_employee_number` | VARCHAR2(30 CHAR) | Y | 면접위원 묶음을 만든 면접위원의 사번. 기본 묶음은 NULL |
| `persona_id` | NUMBER(19) | Y | 만들 때 쓴 페르소나 → `persona.id`. NULL = 페르소나 없이 |
| `pre_interview_report_id` | NUMBER(19) | Y | 만들 때 쓴 사전 리포트 → `pre_interview_report.id`. 사전 리포트를 못 만들었으면 NULL |
| `regeneration_scope` | VARCHAR2(20 CHAR) | N | 다시 만든 범위. `ALL`(전체. 처음 만든 것과 저녁 자동 생성도) · `SELECTED`(고른 질문만. 3.26의 6번) |
| `base_question_set_id` | NUMBER(19) | Y | 고른 질문만 다시 만들었을 때 바탕이 된 묶음 → `interview_question_set.id`. `ALL` 이면 NULL |
| `target_question_count` | NUMBER(2) | N | 목표 질문 수. 만들기 시작할 때 질문 준비의 최대 질문 수(1~10)를 옮겨 적는다 |
| `generation_result` | VARCHAR2(20 CHAR) | N | 만든 결과. `RUNNING`(만드는 중) · `OK`(정상) · `SHORT`(개수 부족) · `FALLBACK`(대체 질문이 들어감) · `FAILED`(실패) |
| `failure_reason` | VARCHAR2(1000 CHAR) | Y | 실패 · 개수 부족의 까닭 |
| `ai_model_name` | VARCHAR2(100 CHAR) | Y | 만들 때 쓴 AI 모델 이름. 시작하기 전에 실패했으면 NULL |
| `creation_cause` | VARCHAR2(30 CHAR) | N | 만든 까닭(3.26의 4번) |
| `is_current` | VARCHAR2(1 CHAR) | N | 지금 쓰는 묶음인가 |
| `needs_regeneration` | VARCHAR2(1 CHAR) | N | 다시 만들 것인가. 기본 묶음에만 쓴다 |
| `needs_regeneration_cause` | VARCHAR2(30 CHAR) | Y | 다시 만들 까닭 |
| `generated_at` | TIMESTAMP | Y | 다 만든 때 |
| `created_at` | TIMESTAMP | N | 등록일. 만들기 시작한 때 |
| `created_by` | VARCHAR2(30 CHAR) | Y | 등록자. 다시 만들기를 누른 사람(관리자 · 면접위원)의 사번. 저녁 자동 생성은 NULL |

- 제약: 기본 키 `id`, `creator_kind IN ('DEFAULT', 'INTERVIEWER')`, `generation_result IN (위 다섯 값)`, `creation_cause` · `needs_regeneration_cause` 는 3.26의 네 값, Y · N 칸 둘.
  - **만든 쪽과 사번**: `CHECK ((creator_kind = 'DEFAULT' AND interviewer_employee_number IS NULL) OR (creator_kind = 'INTERVIEWER' AND interviewer_employee_number IS NOT NULL))`
  - **"다시 만들 것"은 기본 묶음만**: `CHECK (needs_regeneration = 'N' OR (creator_kind = 'DEFAULT' AND needs_regeneration_cause IS NOT NULL))`
  - **범위와 바탕 묶음**(2026-12-03): `CHECK (regeneration_scope IN ('ALL', 'SELECTED'))`, `CHECK ((regeneration_scope = 'ALL' AND base_question_set_id IS NULL) OR (regeneration_scope = 'SELECTED' AND base_question_set_id IS NOT NULL))`
- 연결: `interview_id` → `interview.id`, `persona_id` → `persona.id`, `pre_interview_report_id` → `pre_interview_report.id`, `base_question_set_id` → `interview_question_set.id`(외래 키). `interviewer_employee_number` → 사내 유저 표(외래 키 없음).
- 지금 쓰는 묶음은 면접 × 만든 쪽마다 하나: 함수 유니크 인덱스 `(CASE WHEN is_current = 'Y' THEN interview_id END, CASE WHEN is_current = 'Y' THEN NVL(interviewer_employee_number, '-') END)`.
- 찾기용 인덱스: `interview_id`, 외래 키 칸 셋 `persona_id`(페르소나를 지울 때 쓰는지 검사) · `pre_interview_report_id`(지원자를 지울 때) · `base_question_set_id`(면접을 지울 때)(2026-12-04).
- **목표 질문 수를 묶음에 옮겨 적는다**(2026-12-02 사용자가 권장안대로 정함). 화면은 개수 부족을 "만든 수 / 목표 질문 수"(예: `3/5`)로 보여 준다. 만든 수는 이 묶음의 준비된 질문(`parent_question_id` 가 NULL인 줄) 수다. 나중에 에이전트의 최대 질문 수를 바꿔도 지난 묶음의 목표는 바뀌지 않는다. `CHECK (target_question_count BETWEEN 1 AND 10)`.
- **만든 결과를 가르는 기준**(2026-12-03 사용자가 권장안대로 정함. 에이전트 > 질문 준비 탭의 설명 글을 따른다). 전체를 만들 때:
  1. 우선순위 순으로 대상 조건에 해당하는 질문 유형마다 질문을 만든다.
  2. 목표 질문 수보다 적으면 해당한 질문 유형 가운데 우선순위가 높은 것부터 질문을 더 만들어 채운다. 채웠으면 `OK`.
  3. 그래도 적으면 대체 질문 · 질문 예시를 우선순위 순으로 넣는다. 하나라도 넣었으면 `FALLBACK`.
  4. 그래도 목표보다 적으면 `SHORT`. 하나도 못 만들었으면 `FAILED`.
  5. 사용 중인 질문 유형이 없거나, 대상 조건에 해당하는 질문 유형이 하나도 없으면 질문 유형 없이 지원자 정보만 보고 목표 수만큼 만든다. 이 질문은 `question_type_id` · `question_type_name` 이 NULL이다(3.29). 채웠으면 `OK`.
- 화면의 "확인 필요"는 `SHORT` · `FALLBACK` · `FAILED` 와 "만들기 전"(지금 쓰는 기본 묶음이 없음)이다. "만들지 않음"(면접 종류의 사용 여부가 `N`)은 저장하지 않고 읽을 때 정한다.
- 면접위원 화면에는 그 면접위원의 지금 쓰는 묶음, 없으면 기본 묶음을 보여 준다(`db-rules.md` 6절 8번). 기본 질문으로 되돌리면 그 면접위원의 지금 쓰는 묶음을 `N` 으로 바꾼다.
- **질문이 잠기는 때는 묶음의 주인마다 다르다**(2026-12-03 사용자 결정: 면접위원이 다시 만든 질문은 그 사람에게만 보이므로 당일에도 다른 면접위원에게 영향이 없다).
  - 기본 묶음(관리자 · 저녁 자동 생성): **면접일부터** 새로 만들지 않는다. 모든 면접위원이 함께 보는 질문이기 때문이다.
  - 면접위원의 묶음(전체 · 고른 질문 다시 만들기, 기본 질문으로 되돌리기): 신입은 **면접일 다음 날부터**, 경력은 **면접 방을 시작하면**(3.50) 막는다. 면접일 당일에도 그 전까지는 된다.
- **다시 만드는 이유 · 메모 칸은 없앴다**(2026-12-03 사용자가 권장안대로 정함). 면접위원의 전체 다시 만들기가 "페르소나 적용하기"가 되면서 이유 · 직접 쓰기 칸을 뺐고(2026-12-03 사용자 지시), 고른 질문만 다시 만들기도 이유를 묻지 않는다. 입력하는 화면이 없어 두 칸(`regeneration_reasons` · `regeneration_note`)과 코드 그룹 "질문을 다시 만드는 이유"를 함께 뺐다.

### 3.29 `interview_question` — 면접 질문

질문 묶음 안의 질문 하나. 예상 꼬리 질문도 이 표에 두고 위 질문을 가리킨다.

| 칸 | 형식 | NULL | 뜻 |
|---|---|---|---|
| `id` | NUMBER(19) | N | 기본 키. 표의 시퀀스(`표_sequence`)로 매긴다 |
| `interview_question_set_id` | NUMBER(19) | N | 어느 묶음의 질문인가 → `interview_question_set.id` |
| `parent_question_id` | NUMBER(19) | Y | 예상 꼬리 질문이면 위 질문 → `interview_question.id`. 준비된 질문은 NULL |
| `question_type_id` | NUMBER(19) | Y | 어느 질문 유형으로 만들었나 → `question_type.id`. 예상 꼬리 질문이거나, 질문 유형 없이 지원자 정보만 보고 만들었거나(3.28의 만든 결과 기준 5), 질문 유형이 지워졌으면 NULL |
| `question_type_name` | VARCHAR2(100 CHAR) | Y | 만든 때의 질문 유형 이름. 질문 유형을 고치거나 지워도 남는다 |
| `question_type_priority` | NUMBER(10) | Y | 만든 때의 질문 유형 우선순위. 화면의 "우선순위 n"이다(2026-12-03. 면접위원 묶음에는 판단 결과가 없어 여기에 옮겨 적는다). 예상 꼬리 질문이거나 질문 유형 없이 만들었으면 NULL. 고른 질문만 다시 만들 때 옮겨 적는 줄은 바탕 줄의 값을 그대로 쓴다 |
| `copied_from_question_id` | NUMBER(19) | Y | 고른 질문만 다시 만들 때 바탕 묶음에서 그대로 옮겨 적은 줄이면 그 줄 → `interview_question.id`. NULL = 이 묶음에서 AI가 만든 줄(2026-12-03. 3.26의 6번) |
| `sequence_number` | NUMBER(3) | N | 순서. 준비된 질문은 묶음 안, 예상 꼬리 질문은 위 질문 안에서 1부터 |
| `question_text` | VARCHAR2(1000 CHAR) | N | 질문 글 |
| `referenced_information` | VARCHAR2(500 CHAR) | Y | 참고한 지원자 정보. AI가 본 정보의 이름을 쉼표로 잇는다(예: 학력, 대내외활동, 첨부파일) |
| `is_fallback` | VARCHAR2(1 CHAR) | N | 대체 질문인가(AI가 못 만들어 질문 유형의 대체 질문을 넣음) |
| `created_at` | TIMESTAMP | N | 등록일. 묶음과 같은 때 |
| `created_by` | VARCHAR2(30 CHAR) | Y | 등록자. 묶음과 같은 사람 |

- 제약: 기본 키 `id`, `is_fallback IN ('Y', 'N')`.
- 연결: `interview_question_set_id` → `interview_question_set.id`, `parent_question_id` → `interview_question.id`, `question_type_id` → `question_type.id`, `copied_from_question_id` → `interview_question.id`(외래 키).
- 옮겨 적은 꼬리 질문의 `parent_question_id` 는 새 묶음의 위 질문(옮겨 적었거나 새로 만든 줄)을 가리킨다. 바탕 묶음의 줄을 가리키지 않는다.
- 찾기용 인덱스: `interview_question_set_id`, `parent_question_id`, `question_type_id`(질문 유형을 지울 때 NULL로 바꿀 줄 찾기), `copied_from_question_id`(면접을 지울 때)(뒤의 둘은 2026-12-04).
- 사람이 질문을 고치거나 더하지 않는다(`db-rules.md` 6절 12번). 그래서 고친 일시 · 고친 사람이 없다.
- 질문 유형을 지울 때는 이 표에서 그 질문 유형을 가리키는 `question_type_id` 를 먼저 NULL로 바꾼다. 이름은 `question_type_name` 에 남아 있다.
- "왜 이 지원자에게 이 질문인가"(판단의 근거)는 이 표에 두지 않는다. 기본 묶음의 질문은 같은 묶음 · 같은 질문 유형의 판단 결과(3.30)와 이어 보여 준다.
- 면접 방의 받아 적은 말(3.51) · 꼬리 질문 추천(3.52) · 물었음 표시(3.54)가 이 표의 `id` 를 가리킨다. 그래서 묶음을 지우지 않고 남긴다.

### 3.30 `question_type_judgment` — 질문 유형 판단 결과

기본 질문 묶음을 만들 때 질문 유형마다 "이 지원자가 대상 조건에 해당하는가"를 판단한 결과. 지원자 질문 상세의 "질문 유형별 판단 결과"(해당 · 해당 없음 · 판단 불가 · 값 불일치와 근거)에 쓴다. 2026-12-03 사용자 결정으로 표를 둔다(참고 목업 12/2판의 기능. 우리 목업에는 화면이 아직 없다). 참고 목업은 AI 값과 원본 값이 다른 결과를 "확인 필요"라고 부르지만, 우리는 질문 생성 결과(개수 부족 · 대체 질문 · 실패 · 만들기 전)를 "확인 필요"로 묶어 부르므로 "값 불일치"라고 부른다(2026-12-03 사용자 결정).

| 칸 | 형식 | NULL | 뜻 |
|---|---|---|---|
| `interview_question_set_id` | NUMBER(19) | N | 어느 질문 묶음을 만들 때의 판단인가 → `interview_question_set.id`. 기본 묶음만 |
| `priority_order` | NUMBER(10) | N | 판단한 때의 질문 유형 우선순위 |
| `question_type_id` | NUMBER(19) | Y | 어느 질문 유형인가 → `question_type.id`. 질문 유형을 지우면 NULL |
| `question_type_name` | VARCHAR2(100 CHAR) | N | 판단한 때의 질문 유형 이름 |
| `target_kind` | VARCHAR2(10 CHAR) | N | 판단한 때의 질문 대상. `RULE` · `ALL` |
| `target_rule` | VARCHAR2(1000 CHAR) | Y | 판단한 때의 대상 조건 글. `ALL` 이면 NULL |
| `judgment_result` | VARCHAR2(20 CHAR) | N | 판단 결과. `HIT`(해당) · `MISS`(해당 없음) · `UNKNOWN`(판단 불가) · `VALUE_MISMATCH`(값 불일치) |
| `judgment_reason` | VARCHAR2(1000 CHAR) | Y | 근거. 판단에 쓴 지원자 정보의 실제 값(예: 환산학점 4.48 · 졸업여부 졸업예정). `ALL` 이면 NULL |
| `is_question_made` | VARCHAR2(1 CHAR) | N | 이 질문 유형으로 질문을 만들었나 |
| `created_at` | TIMESTAMP | N | 등록일. 판단한 때 |
| `created_by` | VARCHAR2(30 CHAR) | Y | 등록자. 묶음과 같은 사람(저녁 자동 생성이면 NULL) |

- 제약: 기본 키 (`interview_question_set_id`, `priority_order`), `target_kind IN ('RULE', 'ALL')`, `judgment_result IN (위 네 값)`, `is_question_made IN ('Y', 'N')`.
  - **모든 지원자이면 늘 해당**: `CHECK (target_kind = 'RULE' OR (judgment_result = 'HIT' AND target_rule IS NULL))`
  - **해당 없음 · 값 불일치이면 질문을 만들지 않는다**: `CHECK (judgment_result IN ('HIT', 'UNKNOWN') OR is_question_made = 'N')`
- 연결: `interview_question_set_id` → `interview_question_set.id`, `question_type_id` → `question_type.id`(외래 키).
- 찾기용 인덱스: `question_type_id`(질문 유형을 지울 때 NULL로 바꿀 줄 찾기, 2026-12-04). 묶음으로 찾을 때는 기본 키가 쓰인다.
- 아무 표도 이 표를 가리키지 않으므로 `id` 없이 (묶음, 우선순위)를 기본 키로 쓴다(머리말의 번호 칸 규칙). 묶음 안에서 우선순위는 겹치지 않는다(만들 때의 값을 옮겨 적는다). 기본 키가 묶음 번호로 시작하므로 묶음으로 찾는 인덱스를 따로 두지 않는다.
- 사람이 고치지 않으므로 고친 일시 · 고친 사람이 없다.

규칙:

1. **기본 묶음에만 둔다.** 저녁 자동 생성이나 다시 만들기로 기본 묶음(`creator_kind` = `DEFAULT`)을 만들 때, 그때 사용 중인 질문 유형마다 한 줄 넣는다. 면접위원 묶음은 페르소나로 묻는 방식만 바꾸고 대상을 다시 판단하지 않으므로 줄이 없다. 화면은 그 면접의 지금 쓰는 기본 묶음의 판단 결과를 보여 준다. DB가 기본 묶음인지 검사하지 못하므로 서버가 지킨다.
2. 사용 안 함(`is_enabled` = `N`)인 질문 유형은 판단하지 않아 줄이 없다.
3. 판단한 때의 이름 · 질문 대상 · 대상 조건 글을 옮겨 적는다. 질문 유형을 고치거나 지워도 지난 판단은 바뀌지 않는다.
4. **결과 넷**: `HIT` 해당 · `MISS` 해당 없음 · `UNKNOWN` 판단 불가(지원자 정보가 비었거나 기준에 걸침) · `VALUE_MISMATCH` 값 불일치(AI가 근거로 든 값과 서버가 원본에서 다시 읽거나 계산한 값이 다름). 값 불일치이면 그 질문 유형으로 질문을 만들지 않는다. 모든 지원자(`ALL`)인 질문 유형은 판단하지 않고 `HIT` 로 넣는다.
5. **질문을 만들었나**(`is_question_made`): 해당이어도 최대 질문 수에 걸려 만들지 않을 수 있고, 판단 불가여도 질문 유형의 "판단이 애매하면"이 `ASK` 면 만든다. 해당 없음 · 값 불일치이면 늘 `N` 이다(제약으로 막는다). 대체 질문(AI가 못 만들어 질문 유형의 대체 질문을 넣음)도 만든 것으로 본다. 화면이 "해당하지만 우선순위에 밀림"을 보일 수 있게 남긴다.
6. **근거**: 판단에 쓴 지원자 원본의 실제 값을 짧게 적는다(예: 환산학점 4.48 · 졸업여부 졸업예정). 값 불일치이면 두 값을 함께 적는다(예: AI 4.8 · 원본 4.48). 면접 질문과는 (묶음, 질문 유형)으로 이어 "왜 이 질문인가"를 보여 준다.
7. 지난 묶음을 지우지 않으므로 판단도 함께 남는다. 만드는 중(`RUNNING`)에 넣은 줄은 묶음이 실패해도 기록으로 남는다.
8. 질문 유형을 지울 때 이 표의 `question_type_id` 를 먼저 NULL로 바꾼다.

### 3.31 `new_grad_schedule_upload` — 신입 일정을 올리거나 고친 기록

신입 면접 일정 파일을 올리거나 화면에서 조를 고칠 때마다 한 줄. 지난 일정의 모습은 남기지 않고, 누가 · 언제 · 무엇을 했는지만 남긴다(`db-rules.md` 7절 4번).

**면접 종류마다 일정이 따로다**(2026-12-03 사용자 결정 "1번으로 수정하자"). 면접 종류는 인성 면접(`PERSONALITY`) · 직무 면접(`JOB`) 둘로 고정하고, 면접 종류마다 지원자 일정 · 면접위원 파일 두 개라서 일정 파일은 모두 네 개다. 면접 종류는 파일 안의 열이 아니라 **파일을 넣은 칸이 정한다**(같은 날 사용자 확인). 인성 면접과 직무 면접은 조를 따로 짜서, 같은 조 코드(A1)라도 인성 A1과 직무 A1은 다른 조다. 그래서 3.31 ~ 3.34의 표 넷에 `interview_kind_code` 를 두고, 조는 (`interview_kind_code`, `group_code`)로 가린다(`db-rules.md` 7절 2 · 8번).

**표 넷은 채용 시즌 아래에 있다**(2026-12-03 사용자 결정). 모두 `recruitment_id`(→ `new_grad_recruitment.id`, 3.2a)를 가지고, 조는 (채용 시즌, 면접 종류, 조 코드)로 가린다. 다른 시즌은 같은 조 코드(A1 · B1 …)를 다시 쓴다. 일정 파일 올리기 · 조 고치기는 주소의 시즌 안에서만 줄을 바꾸고, 마감한 시즌에서는 409 `SEASON_CLOSED` 로 막는다.

| 칸 | 형식 | NULL | 뜻 |
|---|---|---|---|
| `id` | NUMBER(19) | N | 기본 키. 표의 시퀀스(`표_sequence`)로 매긴다 |
| `recruitment_id` | NUMBER(19) | N | 어느 채용 시즌의 일정인가 → `new_grad_recruitment.id`(2026-12-03) |
| `interview_kind_code` | VARCHAR2(30 CHAR) | N | 면접 종류 코드. `PERSONALITY`(인성 면접) · `JOB`(직무 면접). 올린 파일의 칸, 또는 고친 조의 면접 종류(파일 안의 열이 아니다. 2026-12-03 사용자 결정) |
| `change_kind` | VARCHAR2(30 CHAR) | N | 무엇을 했나. `APPLICANT_SCHEDULE_FILE`(지원자 일정 파일) · `INTERVIEWER_SCHEDULE_FILE`(면접위원 일정 파일) · `GROUP_EDIT`(화면에서 조 고치기) |
| `file_name` | VARCHAR2(300 CHAR) | Y | 올린 파일 이름. 조 고치기는 NULL |
| `group_code` | VARCHAR2(30 CHAR) | Y | 고친 조의 평가위원조 코드. 파일 올리기는 NULL |
| `row_count` | NUMBER(10) | N | 바뀐 줄 수(파일에서 읽은 줄 수, 조 고치기는 그 조의 지원자 + 면접위원 수) |
| `kept_group_count` | NUMBER(10) | N | 면접일이 지나 그대로 둔 조 수. 조 고치기는 0 |
| `created_at` | TIMESTAMP | N | 등록일. 올리거나 고친 때 |
| `created_by` | VARCHAR2(30 CHAR) | N | 등록자. 올리거나 고친 관리자의 사번 |

- 제약: 기본 키 `id`, `change_kind IN (위 세 값)`, `CHECK (interview_kind_code IN ('PERSONALITY', 'JOB'))`, 외래 키 `recruitment_id` → `new_grad_recruitment.id`.
- **올린 범위의 유형 칸(`applicant_type_scope`)은 뺐다**(2026-12-03 사용자 지시 "신입의 면접일정 파일 올리기 화면에서도 올릴 범위를 삭제해줘"). 범위를 고르지 않고 파일에 든 지원자의 유형으로 바꿀 줄을 정한다(3.33의 "바꾸는 방법").
  - **파일과 조**: `CHECK ((change_kind = 'GROUP_EDIT' AND group_code IS NOT NULL AND file_name IS NULL) OR (change_kind <> 'GROUP_EDIT' AND file_name IS NOT NULL AND group_code IS NULL))`
- 찾기용 인덱스: (`recruitment_id`, `change_kind`, `created_at`).
- 파일 전체가 거절된 올리기(마감한 시즌의 409 `SEASON_CLOSED` 포함)는 아무것도 바뀌지 않으므로 남기지 않는다(신입 지원자 파일과 같다).

### 3.32 `new_grad_interviewer_group` — 평가위원조

신입 조 하나. 조에서 지원자를 모두 빼도 조의 면접일은 남고, 조 단위로 고치고 잠근다(`db-rules.md` 7절 3번).

| 칸 | 형식 | NULL | 뜻 |
|---|---|---|---|
| `recruitment_id` | NUMBER(19) | N | 채용 시즌 → `new_grad_recruitment.id`. 기본 키 |
| `upload_id` | NUMBER(19) | N | 이 조를 마지막으로 바꾼 올리기 · 고치기 → `new_grad_schedule_upload.id` |
| `interview_kind_code` | VARCHAR2(30 CHAR) | N | 면접 종류 코드. `PERSONALITY`(인성 면접) · `JOB`(직무 면접). 일정 파일을 넣은 칸이 정한다(파일 안의 열이 아니다. 2026-12-03 사용자 결정). 기본 키 |
| `group_code` | VARCHAR2(30 CHAR) | N | 평가위원조 코드. 기본 키. 같은 채용 시즌 · 같은 면접 종류 안에서 겹치지 않는다(인성 A1과 직무 A1은 따로 있다. 다른 시즌은 같은 조 코드를 다시 쓴다) |
| `interview_at` | TIMESTAMP | Y | 면접일. 날짜만 쓰고 시각은 00:00이다. 면접위원 파일만 들어와 아직 모르면 NULL(2026-12-03 사용자가 권장안대로 정함) |
| `version` | NUMBER(10) | N | 고칠 때마다 1씩 늘린다. 두 사람이 같은 조를 함께 고치는 것을 막는다(409 `SCHEDULE_CHANGED`) |
| `created_at` | TIMESTAMP | N | 등록일. 처음 들어온 때 |
| `created_by` | VARCHAR2(30 CHAR) | N | 등록자. 처음 올린 관리자의 사번 |
| `updated_at` | TIMESTAMP | Y | 마지막으로 고친 때 |
| `updated_by` | VARCHAR2(30 CHAR) | Y | 마지막으로 고친 관리자의 사번 |

- 제약: 기본 키 (`recruitment_id`, `interview_kind_code`, `group_code`), `CHECK (interview_kind_code IN ('PERSONALITY', 'JOB'))`.
- 번호 칸 `id` 를 두지 않는다. 다른 표가 번호로 가리키지 않는다(0절의 번호 규칙). 2026-12-03에 "신규 채용"으로 지운 조를 남기려고 `id` 를 두었다가, 채용 시즌으로 바꾸며 받은 키(시즌 · 면접 종류 · 조 코드)로 되돌렸다.
- 찾기용 인덱스는 따로 두지 않는다. 기본 키가 (시즌, 면접 종류, 조 코드)로 찾을 때 쓰인다. 시즌의 마지막 면접일(3.2a)도 기본 키의 앞 칸(`recruitment_id`)으로 그 시즌의 조를 읽어 구한다.
- 연결: `recruitment_id` → `new_grad_recruitment.id`, `upload_id` → `new_grad_schedule_upload.id`(외래 키). 지원자 일정 · 면접위원 일정과는 (`recruitment_id`, `interview_kind_code`, `group_code`) 글자로 잇는다.
- **잠김**: `interview_at` 이 오늘보다 앞이면 고칠 수 없다(409 `SCHEDULE_LOCKED`). 오늘의 조는 고칠 수 있다(2026-11-27 사용자 결정). 잠김은 저장하지 않고 읽을 때 정한다.
- 조의 면접일은 지원자 일정 파일의 면접일자에서 정한다. 한 조에 다른 면접일이 섞이면 파일을 거절한다.
- **면접일이 없는 조**(2026-12-03 사용자가 권장안대로 정함): 면접위원 파일에만 있는 조 코드는 거절하지 않고 `interview_at` NULL로 받는다. 파일을 올리는 순서를 자유롭게 두기 위해서다. 화면은 "면접일 없음"으로 보인다. 지원자 일정 파일이 들어와 면접일이 생기면 채운다.
  - 이런 조의 면접위원에게는 면접위원 권한을 주지 않는다(만료일을 셀 수 없다, 3.2 규칙 3). 면접일이 생기면 그때 준다.
  - 잠김(고치기 · 질문)은 걸리지 않는다. 시즌의 첫 · 마지막 면접일과 자동 마감에서도 뺀다.
- 마감한 시즌의 조는 고칠 수 없다(409 `SEASON_CLOSED`, 3.2a의 6번). 시즌의 조 가운데 가장 늦은 면접일이 그 시즌의 마지막 면접일이고, 그다음 날 시즌이 자동 마감된다(3.2a의 5번).

### 3.33 `new_grad_applicant_schedule` — 신입 지원자 일정

지원자 한 명이 어느 조, 몇 번째인지. 지원자 일정 파일과 화면의 조 고치기가 채운다.

| 칸 | 형식 | NULL | 뜻 |
|---|---|---|---|
| `recruitment_id` | NUMBER(19) | N | 채용 시즌 → `new_grad_recruitment.id`. 기본 키 |
| `upload_id` | NUMBER(19) | N | 이 줄을 넣은 올리기 · 고치기 → `new_grad_schedule_upload.id` |
| `interview_kind_code` | VARCHAR2(30 CHAR) | N | 면접 종류 코드. `PERSONALITY`(인성 면접) · `JOB`(직무 면접). 일정 파일을 넣은 칸이 정한다(파일 안의 열이 아니다. 2026-12-03 사용자 결정). 기본 키 |
| `applicant_number` | VARCHAR2(20 CHAR) | N | 접수번호. 기본 키. 같은 채용 시즌 · 같은 면접 종류 안에서 겹치지 않는다(지원자마다 면접 종류별로 한 조. 인성 조와 직무 조가 다를 수 있다) |
| `group_code` | VARCHAR2(30 CHAR) | N | 평가위원조 코드 |
| `interview_order` | NUMBER(5) | N | 평가조. 조 안의 순번(1부터) |
| `time_slot` | VARCHAR2(10 CHAR) | Y | 시간. `AM`(오전) · `PM`(오후). 저장하고 엑셀로 돌려주기만 하고 화면에는 내지 않는다(2026-11-27 사용자 지시) |
| `file_applicant_name` | VARCHAR2(50 CHAR) | Y | 일정 파일에 적힌 이름. 신입 기본사항에 그 접수번호가 없을 때만 화면 · 내려받는 엑셀에 쓴다(2026-12-03 사용자가 권장안대로 정함). 조 고치기로 새로 넣은 지원자는 기본사항에서 고르므로 NULL |
| `created_at` | TIMESTAMP | N | 등록일. 넣은 때 |
| `created_by` | VARCHAR2(30 CHAR) | N | 등록자. 올리거나 고친 관리자의 사번 |

- 제약: 기본 키 (`recruitment_id`, `interview_kind_code`, `applicant_number`), 유니크 (`recruitment_id`, `interview_kind_code`, `group_code`, `interview_order`)(조 안에서 순번이 겹치지 않는다), `CHECK (interview_kind_code IN ('PERSONALITY', 'JOB'))`, `CHECK (time_slot IS NULL OR time_slot IN ('AM', 'PM'))`.
- 번호 칸 `id` 를 두지 않는다(3.32와 같은 까닭으로 받은 키로 되돌렸다. 2026-12-03).
- 찾기용 인덱스는 따로 두지 않는다. 지원자로 찾을 때는 기본 키, 조로 찾을 때는 위 유니크 인덱스가 쓰인다.
- 연결: `recruitment_id` → `new_grad_recruitment.id`, `upload_id` → `new_grad_schedule_upload.id`(외래 키). 신입 기본사항과는 (채용 시즌, 접수번호)로, 평가위원조와는 (채용 시즌, 면접 종류, 조 코드)로 글자로 잇는다.
- **면접 줄과 잇기**: 같은 채용 시즌의 그 지원자(공통 지원자의 `new_grad_recruitment_id` 가 같은 줄)의, 이 줄의 면접 종류 코드와 같은 면접 종류(그 지원자의 유형에 매달린 `interview_kind` 의 `interview_kind_code`)의 면접 줄에 조의 면접일을 넣는다. 유형에 그 면접 종류가 없으면 면접 줄과 잇지 않고 화면에 알린다 **(임시)**.
- 파일의 번호 · 부문 · 직군 · 전공계열 · 면접일자는 저장하지 않는다. 부문 · 직군 · 전공계열은 신입 기본사항에 있고, 면접일자는 조(`new_grad_interviewer_group`)에 둔다. **이름만 `file_applicant_name` 에 저장한다**(2026-12-03): 기본사항에 없는 접수번호도 받으므로(아래), 그런 지원자를 관리자가 알아볼 수 있게 하기 위해서다. 기본사항에 그 접수번호가 있으면 기본사항의 이름을 쓴다. 조 고치기로 지원자를 다른 조로 옮기면 그 이름도 함께 옮겨 적는다.
- **바꾸는 방법**: 파일을 올리면 **그 면접 종류의 줄 가운데 파일에 든 유형의 줄**을 지우고 새로 넣는다(2026-12-03. 올릴 범위를 고르지 않는다. 다른 면접 종류의 줄은 건드리지 않는다). 일정 파일에는 유형 칸이 없어 유형은 신입 기본사항에서 읽는다: 지원자 일정 파일은 줄의 접수번호로, 면접위원 파일은 그 조에 든 지원자(지금 지원자 일정)로. 파일에 없는 유형의 줄은 그대로 둔다(세 유형이 모두 들었으면 표 전체). 기본사항에 없는 접수번호는 유형을 정하지 않고, 그 줄은 파일에 있으면 새로 넣고 없으면 세 유형이 모두 든 파일일 때만 지운다 **(임시)**. 조의 유형을 알 수 없으면(지원자 일정이 아직 없다) 면접위원 파일은 표 전체를 바꾼다 **(임시)**. 조를 고치면 그 조의 줄을 지우고 새로 넣는다. 면접일이 지난 조의 줄은 그대로 둔다. 그래서 고친 일시 · 고친 사람이 없다. 지우고 새로 넣는 줄은 모두 그 채용 시즌의 줄이다.
- 기본사항에 없는 접수번호(그 채용 시즌의 기본사항에 없는 것)도 받는다(`db-rules.md` 7절 9번).
- **다른 조에서 지원자를 옮겨 오기**(2026-12-03. 목업의 조 고치기 "옮겨 오기"): 지원자는 면접 종류마다 한 조에만 있으므로(기본 키), 옮겨 오면 원래 조도 바뀐다. 한 트랜잭션에서:
  - 원래 조에서 그 지원자 줄을 지우고 남은 지원자의 순번을 1부터 다시 매긴다. 옮겨 온 조에는 화면이 정한 순번으로 넣는다.
  - 두 조 모두 평가위원조(3.32)의 `version` 을 1 올리고 `upload_id` 를 이번 고치기로 바꾼다. 화면은 두 조의 `version` 을 함께 보내고, 어느 하나라도 다르면 409 `SCHEDULE_CHANGED`.
  - 올린 기록(3.31)은 조마다 한 줄씩 두 줄(`GROUP_EDIT`)을 넣는다.
  - 두 조의 면접 × 면접위원(3.35)과 그 지원자 면접의 면접일(3.25)을 새 조에 맞춘다.
  - 원래 조가 잠겼으면(면접일이 지남) 옮길 수 없다(409 `SCHEDULE_LOCKED`).

### 3.34 `new_grad_interviewer_schedule` — 신입 면접위원 일정

면접위원 한 명이 어느 조에 들었는지. 면접위원 일정 파일과 화면의 조 고치기가 채운다.

| 칸 | 형식 | NULL | 뜻 |
|---|---|---|---|
| `recruitment_id` | NUMBER(19) | N | 채용 시즌 → `new_grad_recruitment.id`. 기본 키 |
| `upload_id` | NUMBER(19) | N | 이 줄을 넣은 올리기 · 고치기 → `new_grad_schedule_upload.id` |
| `interview_kind_code` | VARCHAR2(30 CHAR) | N | 면접 종류 코드. `PERSONALITY`(인성 면접) · `JOB`(직무 면접). 일정 파일을 넣은 칸이 정한다(파일 안의 열이 아니다. 2026-12-03 사용자 결정). 기본 키 |
| `group_code` | VARCHAR2(30 CHAR) | N | 평가위원조 코드. 기본 키 |
| `employee_number` | VARCHAR2(30 CHAR) | N | 사번 → 사내 유저 표. 기본 키 |
| `knox_id` | VARCHAR2(50 CHAR) | Y | 녹스아이디 |
| `created_at` | TIMESTAMP | N | 등록일. 넣은 때 |
| `created_by` | VARCHAR2(30 CHAR) | N | 등록자. 올리거나 고친 관리자의 사번 |

- 제약: 기본 키 (`recruitment_id`, `interview_kind_code`, `group_code`, `employee_number`), `CHECK (interview_kind_code IN ('PERSONALITY', 'JOB'))`.
- 번호 칸 `id` 를 두지 않는다(3.32와 같은 까닭으로 받은 키로 되돌렸다. 2026-12-03).
- 연결: `recruitment_id` → `new_grad_recruitment.id`, `upload_id` → `new_grad_schedule_upload.id`(외래 키). 조 · 사내 유저 표와는 글자로 잇는다.
- 찾기용 인덱스: `employee_number`(내가 맡은 조 찾기. 진행 중이고 지우지 않은 채용 시즌의 줄만 쓴다, 3.2a의 10번). 조로 찾을 때는 기본 키가 쓰인다.
- 파일의 다른 칸(번호 · 평가위원번호 · 평가위원아이디 · 구분 · 이름 · 생년월일 · 회사명 · 부서명 · 직급명 · 최종로그아웃 · 마감여부)은 저장하지 않는다. 이름 · 부서는 사내 유저 표에서 읽는다. 직급명은 읽지도 않는다(2026-11-27 사용자 지시).
- 한 면접위원이 여러 조에 들 수 있다(같은 날이어도 된다. 2026-12-03 현업 요청). 진행 중인 시즌이 여럿이면 여러 시즌의 조에도 들 수 있다. 화면은 알리지 않고 막지도 않는다. 같은 조 안에서 사번이 겹치는 것만 막는다(기본 키).
- 바꾸는 방법은 지원자 일정과 같다(그 채용 시즌의 줄을 지우고 새로 넣는다).

### 3.35 `interview_interviewer` — 면접 × 면접위원

면접 한 건에 들어가는 면접위원 한 명. **신입 · 경력 모두 쓴다**(`db-rules.md` 7절 7번). 면접위원이 그 면접을 맡았는지는 이 표 하나로 확인한다.

| 칸 | 형식 | NULL | 뜻 |
|---|---|---|---|
| `interview_id` | NUMBER(19) | N | 어느 면접인가 → `interview.id` |
| `employee_number` | VARCHAR2(30 CHAR) | N | 면접위원의 사번 → 사내 유저 표 |
| `assignment_source` | VARCHAR2(30 CHAR) | N | 어디서 채웠나. `NEW_GRAD_SCHEDULE`(신입 일정) · `EXPERIENCED_SCHEDULE`(경력 일정) |
| `created_at` | TIMESTAMP | N | 등록일. 채운 때 |
| `created_by` | VARCHAR2(30 CHAR) | Y | 등록자. 일정을 올리거나 고치거나 가져온 관리자의 사번 |

- 제약: 기본 키 (`interview_id`, `employee_number`), `assignment_source IN (위 두 값)`.
- 연결: `interview_id` → `interview.id`(외래 키). 사내 유저 표로는 걸지 않는다.
- 찾기용 인덱스: `employee_number`(내가 맡은 면접 목록).
- **채우는 방법**
  - 신입: 지원자 일정 · 면접위원 일정 · 조 고치기가 바뀌면, 같은 채용 시즌에서 그 조 지원자의 **그 조와 같은 면접 종류의 면접 줄**에 그 조의 면접위원을 넣는다(`db-rules.md` 7절 8번. 2026-12-03부터 면접 종류마다 조가 따로다). 앞의 줄은 지우고 새로 넣는다.
  - 경력: 경력 면접 일정이 맞춰진 면접 줄에 그 일정의 면접위원을 넣는다(3.46, `db-rules.md` 10절 4번).
  - 면접일이 지났거나 면접 방을 시작한 면접의 줄은 바꾸지 않는다.
- 이 표가 바뀌면 면접위원 권한(`permission_assignment`, 3.2)의 만료일을 다시 계산한다. 신입은 진행 중이고 지우지 않은 채용 시즌의 면접만 센다(3.2a의 11번).
- 이 표에서 빠진 면접위원이 다시 만든 질문 묶음은 지우지 않는다(`db-rules.md` 10절 6번).

### 3.36 경력 지원자 정보 일곱 표의 공통 규칙

`experienced_applicant` 와 그 아래 다섯 표, 첨부파일 표에 함께 쓰는 것. 칸은 2026-11-26에 받은 경력 지원자 DB 구조(`docs/schema-experienced-applicant.sql`)를 따르고, 아래만 바꿨다. 규칙은 `db-rules.md` 8절이다.

1. **표 이름**: 신입과 나누기 위해 `experienced_` 로 시작한다.
2. **칸 이름**: 약어 없이 우리가 정했다. 채용 시스템이 어떤 이름 · 모양으로 주는지 아직 모르므로, 원본 항목과 칸의 짝은 받은 뒤 개발할 때 정한다(2026-12-02 사용자 결정). 지원자ID는 공통 지원자 표를 가리키는 칸(`applicant_id`)과 헷갈리지 않게 신입과 같이 `applicant_number` 로 둔다.
3. **더한 칸**: 모든 표에 `created_at` · `created_by`(그 줄을 넣은 가져오기의 때와 누른 관리자). 가져온 기록(`experienced_applicant_import`)과는 잇지 않는다(`db-rules.md` 8절 5번). **번호 칸 `id` 는 첨부파일에만 둔다**(사전 리포트 × 첨부파일이 가리킨다. 2026-12-02 사용자 결정). 나머지 기본 키는 기본사항은 지원자ID, 다섯 표는 (지원자ID, 순번)이다. 순번이 없는 어학 · 자격은 받을 때 순번을 매긴다.
4. **뺀 칸(블라인드)**: 성별, 국적, 병역구분, 병역기간(`db-rules.md` 8절 9번). 받아도 저장하지 않는다. 성별은 쓰는 화면이 없어 저장하지 않기로 했다(2026-12-02 사용자가 권장안대로 정함). 첨부문서의 "내용"(`content`)도 저장하지 않는다. 원본 파일을 받아 우리가 글자를 뽑는다(2026-11-27 사용자 결정).
5. **형식**: 날짜(`DATE`) → `TIMESTAMP`(그 날 00:00, 이름은 `_at`). 받은 날짜를 그대로 두므로 끝 날짜(졸업일 · 퇴사일 · 종료일)도 받은 날 그대로다. 우리가 정하는 기간의 "끝 시각은 포함하지 않음" 규칙과 다르다. 긴 글(`TEXT`) → `CLOB`, 여부 → `VARCHAR2(1 CHAR)` `Y` · `N`, 글자 길이는 받은 구조 그대로 `VARCHAR2(n CHAR)`.
6. **바꾸는 방법**: 지원자 정보 지문(3.37)이 바뀐 지원자는 기본사항 줄을 고치고, 아래 다섯 표의 그 지원자 줄을 지운 뒤 새로 넣는다. 지문이 같으면 아무것도 하지 않는다. 면접일이 지난 지원자는 바꾸지 않는다. 이번에 오지 않은 지원자는 면접일 전이면 여덟 표 모두에서 지운다(`db-rules.md` 8절 4번). 그래서 기본사항을 뺀 표에는 고친 일시 · 고친 사람이 없다.
7. 아래 다섯 표와 첨부파일 표는 지원자ID 글자로 기본사항과 잇는다(외래 키 없음). 받은 구조는 외래 키가 있지만, 신입과 같은 방식으로 맞췄다.

### 3.37 `experienced_applicant` — 경력 기본사항

지원자당 1줄.

| 칸 | 형식 | NULL | 뜻 |
|---|---|---|---|
| `applicant_number` | VARCHAR2(20 CHAR) | N | 지원자ID. 기본 키 |
| `name` | VARCHAR2(50 CHAR) | N | 이름 |
| `sourcing_channel` | VARCHAR2(50 CHAR) | Y | 발굴경로(헤드헌터 · 추천 · 직접지원 등) |
| `apply_department_code` | VARCHAR2(20 CHAR) | Y | 지원부서코드 |
| `apply_department_name` | VARCHAR2(100 CHAR) | Y | 지원부서명 |
| `recruiter_code` | VARCHAR2(20 CHAR) | Y | 채용담당자코드 |
| `career_type` | VARCHAR2(30 CHAR) | Y | 경력유형. 유형 코드(`applicant_type.applicant_type_code`)와 같은 값 |
| `data_base_at` | TIMESTAMP | Y | 데이터기준일 |
| `information_fingerprint` | VARCHAR2(64 CHAR) | N | 지원자 정보 지문. 기본사항 + 다섯 표의 내용을 합쳐 SHA-256으로 만든 64자 |
| `last_received_at` | TIMESTAMP | N | 마지막으로 받은 때(지문이 같아도 고친다) |
| `information_changed_at` | TIMESTAMP | Y | 지문이 마지막으로 바뀐 때. 처음 받은 뒤 바뀐 적이 없으면 NULL |
| `created_at` | TIMESTAMP | N | 등록일. 처음 받은 때 |
| `created_by` | VARCHAR2(30 CHAR) | Y | 등록자. 처음 가져오기를 누른 관리자의 사번 |

- 제약: 기본 키 `applicant_number`.
- 뺀 칸: 성별, 국적, 병역구분, 병역기간(3.36의 4).
- 경력유형이 비었거나 유형 표에 없는 값이면 이 줄은 넣되 공통 지원자 · 면접을 만들지 않고, 가져오기 결과에 알린다. 다음 가져오기에서 값이 맞으면 그때 만든다.
- 지문에 넣는 내용: 블라인드 칸을 뺀 받은 칸 전부. 줄의 순서에 따라 지문이 달라지지 않게 표마다 정해진 순서(순번, 어학 · 자격은 구분 · 종류 · 언어 · 등급점수)로 줄을 늘어놓고 만든다.
- 첨부파일은 지원자 정보 지문에 넣지 않고 파일마다 따로 견준다(3.43).

### 3.38 `experienced_applicant_education` — 경력 학력

| 칸 | 형식 | NULL | 뜻 |
|---|---|---|---|
| `applicant_number` | VARCHAR2(20 CHAR) | N | 지원자ID |
| `sequence_number` | NUMBER(10) | N | 순번 |
| `education_level` | VARCHAR2(30 CHAR) | Y | 구분(학사 · 석사 · 박사 등) |
| `is_final_education` | VARCHAR2(1 CHAR) | Y | 최종학력 |
| `is_integrated_phd` | VARCHAR2(1 CHAR) | Y | 석박사통합 |
| `school_name` | VARCHAR2(100 CHAR) | Y | 학교명 |
| `school_location` | VARCHAR2(100 CHAR) | Y | 소재지 |
| `major_field` | VARCHAR2(50 CHAR) | Y | 전공계열 |
| `major_name` | VARCHAR2(100 CHAR) | Y | 전공 |
| `admission_at` | TIMESTAMP | Y | 입학일 |
| `graduation_at` | TIMESTAMP | Y | 졸업일 |
| `graduation_status` | VARCHAR2(20 CHAR) | Y | 졸업여부(졸업 · 수료 · 재학 · 중퇴) |
| `advisor` | VARCHAR2(50 CHAR) | Y | 지도교수 |
| `lab_name` | VARCHAR2(100 CHAR) | Y | 연구실 |
| `created_at` | TIMESTAMP | N | 등록일. 그 줄을 넣은 때 |
| `created_by` | VARCHAR2(30 CHAR) | Y | 등록자. 그때 가져오기를 누른 관리자의 사번 |

- 제약: 기본 키 (`applicant_number`, `sequence_number`), `is_final_education` · `is_integrated_phd` 는 `IN ('Y', 'N')` 또는 NULL.

### 3.39 `experienced_applicant_work_career` — 경력 기업 경력

| 칸 | 형식 | NULL | 뜻 |
|---|---|---|---|
| `applicant_number` | VARCHAR2(20 CHAR) | N | 지원자ID |
| `sequence_number` | NUMBER(10) | N | 순번 |
| `company_name` | VARCHAR2(100 CHAR) | Y | 기업명 |
| `is_employed` | VARCHAR2(1 CHAR) | Y | 재직여부 |
| `join_at` | TIMESTAMP | Y | 입사일 |
| `leave_at` | TIMESTAMP | Y | 퇴사일. 재직 중이면 NULL |
| `is_main_career` | VARCHAR2(1 CHAR) | Y | 대표경력 |
| `job_title` | VARCHAR2(50 CHAR) | Y | 직책 |
| `job_duty` | VARCHAR2(100 CHAR) | Y | 직무 |
| `work_country` | VARCHAR2(50 CHAR) | Y | 근무국가 |
| `responsibilities` | CLOB | Y | 담당업무 |
| `created_at` | TIMESTAMP | N | 등록일. 그 줄을 넣은 때 |
| `created_by` | VARCHAR2(30 CHAR) | Y | 등록자. 그때 가져오기를 누른 관리자의 사번 |

- 제약: 기본 키 (`applicant_number`, `sequence_number`), `is_employed` · `is_main_career` 는 `IN ('Y', 'N')` 또는 NULL.

### 3.40 `experienced_applicant_research_career` — 경력 연구 경력

| 칸 | 형식 | NULL | 뜻 |
|---|---|---|---|
| `applicant_number` | VARCHAR2(20 CHAR) | N | 지원자ID |
| `sequence_number` | NUMBER(10) | N | 순번 |
| `research_organization` | VARCHAR2(100 CHAR) | Y | 연구기관 |
| `start_at` | TIMESTAMP | Y | 시작일 |
| `end_at` | TIMESTAMP | Y | 종료일(받은 날 그대로) |
| `research_title` | VARCHAR2(300 CHAR) | Y | 연구제목 |
| `research_detail` | CLOB | Y | 연구내용 |
| `created_at` | TIMESTAMP | N | 등록일. 그 줄을 넣은 때 |
| `created_by` | VARCHAR2(30 CHAR) | Y | 등록자. 그때 가져오기를 누른 관리자의 사번 |

- 제약: 기본 키 (`applicant_number`, `sequence_number`).

### 3.41 `experienced_applicant_language_certificate` — 경력 어학 · 자격

받은 구조에 순번이 없어 받을 때 순번을 매긴다. 받을 때마다 순서가 바뀔 수 있어 줄마다 견주지 않고, 지원자 정보 지문은 지원자 단위로 만든다.

| 칸 | 형식 | NULL | 뜻 |
|---|---|---|---|
| `applicant_number` | VARCHAR2(20 CHAR) | N | 지원자ID |
| `sequence_number` | NUMBER(10) | N | 순번. 받은 구조에 없어 받은 목록의 순서대로 1부터 매긴다 |
| `category` | VARCHAR2(20 CHAR) | Y | 구분(어학 · 자격증) |
| `certificate_name` | VARCHAR2(100 CHAR) | Y | 종류(TOEIC, OPIc 등) |
| `language` | VARCHAR2(30 CHAR) | Y | 언어 |
| `grade_score` | VARCHAR2(30 CHAR) | Y | 등급점수(등급 · 점수 섞임. 예: 900 / IH) |
| `created_at` | TIMESTAMP | N | 등록일. 그 줄을 넣은 때 |
| `created_by` | VARCHAR2(30 CHAR) | Y | 등록자. 그때 가져오기를 누른 관리자의 사번 |

- 제약: 기본 키 (`applicant_number`, `sequence_number`).

### 3.42 `experienced_applicant_activity` — 경력 활동

| 칸 | 형식 | NULL | 뜻 |
|---|---|---|---|
| `applicant_number` | VARCHAR2(20 CHAR) | N | 지원자ID |
| `sequence_number` | NUMBER(10) | N | 순번 |
| `activity_type` | VARCHAR2(30 CHAR) | Y | 활동구분(면담 · 지원활동 등) |
| `activity_name` | VARCHAR2(200 CHAR) | Y | 활동명 |
| `start_at` | TIMESTAMP | Y | 활동기간 시작 |
| `end_at` | TIMESTAMP | Y | 활동기간 종료(받은 날 그대로) |
| `activity_detail` | CLOB | Y | 활동내용 |
| `created_at` | TIMESTAMP | N | 등록일. 그 줄을 넣은 때 |
| `created_by` | VARCHAR2(30 CHAR) | Y | 등록자. 그때 가져오기를 누른 관리자의 사번 |

- 제약: 기본 키 (`applicant_number`, `sequence_number`).

### 3.43 `experienced_applicant_attachment` — 경력 첨부파일

첨부파일 하나. 원본 파일은 서버의 파일 저장소에 두고, 여기에는 원본 정보와 **마지막 추출 결과**만 둔다(`db-rules.md` 8절 6 · 7번).

| 칸 | 형식 | NULL | 뜻 |
|---|---|---|---|
| `id` | NUMBER(19) | N | 기본 키. 표의 시퀀스(`표_sequence`)로 매긴다 |
| `applicant_number` | VARCHAR2(20 CHAR) | N | 지원자ID |
| `sequence_number` | NUMBER(10) | N | 순번 |
| `document_type` | VARCHAR2(30 CHAR) | Y | 문서유형(이력서 · 경력기술서 · 포트폴리오 등) |
| `file_name` | VARCHAR2(255 CHAR) | N | 파일명 |
| `file_size` | NUMBER(19) | Y | 파일크기(byte) |
| `file_kind` | VARCHAR2(20 CHAR) | N | 원본 형식. `WORD` · `PPT` · `PDF` · `IMAGE` · `OTHER`(파일 이름의 확장자로 정한다) |
| `file_fingerprint` | VARCHAR2(64 CHAR) | N | 파일 지문. 원본 파일 내용의 SHA-256 64자 |
| `storage_path` | VARCHAR2(500 CHAR) | N | 파일 저장소 안의 원본 위치 |
| `extraction_status` | VARCHAR2(20 CHAR) | N | 추출 결과. `RUNNING`(추출 중) · `OK`(정상) · `LOW`(글자 적음) · `FAILED`(실패) |
| `extraction_method` | VARCHAR2(10 CHAR) | Y | 추출 방법. `TEXT`(텍스트 추출) · `OCR`. 추출을 시작하기 전에는 NULL |
| `extracted_character_count` | NUMBER(10) | Y | 뽑힌 글자 수 |
| `extracted_text` | CLOB | Y | 뽑힌 글. 사람이 고치지 않는다(2026-11-27 사용자 결정) |
| `extraction_failure_reason` | VARCHAR2(1000 CHAR) | Y | 실패 · 글자 적음의 까닭 |
| `extraction_round` | NUMBER(5) | N | 추출 회차. 처음 1, 다시 추출할 때마다 1씩 늘린다 |
| `extracted_at` | TIMESTAMP | Y | 마지막 추출이 끝난 때 |
| `extracted_by` | VARCHAR2(30 CHAR) | Y | 다시 추출을 누른 관리자의 사번. 가져오기에서 저절로 추출했으면 NULL |
| `created_at` | TIMESTAMP | N | 등록일. 처음 받은 때 |
| `created_by` | VARCHAR2(30 CHAR) | Y | 등록자. 처음 가져오기를 누른 관리자의 사번 |

- 제약: 기본 키 `id`, 유니크 (`applicant_number`, `sequence_number`), `file_kind IN (위 다섯 값)`, `extraction_status IN (위 네 값)`, `extraction_method IS NULL OR extraction_method IN ('TEXT', 'OCR')`, `CHECK (extraction_round >= 1)`.
- 뺀 칸: 첨부문서의 내용(3.36의 4).
- **원본 파일은 DB에 넣지 않는다.** 저장소의 종류(서버 디스크 · 사내 파일 서버 등)는 개발 환경에서 정한다. `storage_path` 는 그 저장소 안의 위치다.
- **가져올 때**(`db-rules.md` 8절 4번)
  - 새 파일: 줄을 넣고 추출한다(회차 1).
  - 파일 지문이 다름: 파일을 바꾸고 다시 추출한다(회차 + 1). 사전 리포트 · 기본 질문 묶음을 "다시 만들 것"(`ATTACHMENT_CHANGED`)으로 표시한다.
  - 지문이 같음: 아무것도 하지 않는다.
  - 이번에 오지 않은 파일: 줄과 저장소의 원본을 지운다. 사전 리포트 × 첨부파일(3.44)의 그 줄은 `attachment_id` 를 NULL로 바꾸고 남긴다.
- **관리자가 다시 추출할 때**: 회차 + 1, `extracted_by` 에 사번. 사전 리포트 · 질문은 다시 만들지 않는다(`db-rules.md` 9절 4번).
- 면접일이 지난 지원자의 첨부파일은 바꾸거나 다시 추출하지 않는다.
- 추출 결과는 사람이 버튼을 눌러 바꾸지만 칸을 직접 고치지는 않으므로, 고친 일시 · 고친 사람 대신 `extracted_at` · `extracted_by` 를 둔다.

### 3.44 `pre_interview_report_attachment` — 사전 리포트 × 첨부파일

경력 사전 리포트 하나가 첨부파일 하나를 어떻게 썼는지. 사전 리포트를 만들 때 그 지원자의 첨부파일마다 한 줄씩 넣는다(`db-rules.md` 9절 5번).

| 칸 | 형식 | NULL | 뜻 |
|---|---|---|---|
| `id` | NUMBER(19) | N | 기본 키. 표의 시퀀스(`표_sequence`)로 매긴다 |
| `pre_interview_report_id` | NUMBER(19) | N | 어느 사전 리포트인가 → `pre_interview_report.id` |
| `attachment_id` | NUMBER(19) | Y | 어느 첨부파일인가 → `experienced_applicant_attachment.id`. 그 뒤 파일이 없어졌으면 NULL |
| `file_name` | VARCHAR2(255 CHAR) | N | 그때의 파일명. 파일이 없어져도 남는다 |
| `usage_status` | VARCHAR2(20 CHAR) | N | 어떻게 썼나. `USED`(썼다) · `FAILED`(추출 실패라 빼고 만듦) · `LOW`(글자 적음이라 빼고 만듦) |
| `used_extraction_round` | NUMBER(5) | Y | 쓴 추출 회차. 쓰지 못했으면 NULL |
| `created_at` | TIMESTAMP | N | 등록일. 사전 리포트와 같은 때 |
| `created_by` | VARCHAR2(30 CHAR) | Y | 등록자. 사전 리포트와 같은 사람 |

- 제약: 기본 키 `id`, `usage_status IN (위 세 값)`, `CHECK ((usage_status = 'USED' AND used_extraction_round IS NOT NULL) OR (usage_status <> 'USED' AND used_extraction_round IS NULL))`.
- 연결: `pre_interview_report_id` → `pre_interview_report.id`, `attachment_id` → `experienced_applicant_attachment.id`(외래 키).
- 찾기용 인덱스: `pre_interview_report_id`, `attachment_id`.
- (사전 리포트, 첨부파일)에 유니크를 걸지 않는다. 파일이 없어져 `attachment_id` 가 NULL이 된 줄이 한 사전 리포트에 둘 이상 남을 수 있는데, Oracle은 일부 칸만 NULL인 유니크 키도 겹침으로 막기 때문이다. 한 사전 리포트에 같은 첨부파일을 두 번 넣지 않는 것은 서버가 지킨다.
- **화면이 이 표로 아는 것**
  - 뺀 첨부파일: `usage_status` 가 `USED` 가 아닌 줄.
  - 사전 리포트를 만든 뒤 다시 추출된 첨부파일("바뀐 첨부파일"): 첨부파일의 지금 회차가 `used_extraction_round` 보다 크거나, 쓰지 못했던 파일이 지금은 정상인 것.
  - 질문 묶음은 자기가 가리키는 사전 리포트(3.28)를 거쳐 같은 것을 안다.
- 신입 사전 리포트에는 이 줄이 없다.

### 3.45 `experienced_applicant_import` — 경력 지원자 정보를 가져온 기록

"지원자 정보 가져오기"를 한 번 할 때마다 한 줄. 다른 표와 잇지 않는다(`db-rules.md` 8절 5번). 화면의 "마지막으로 가져온 때"도 이 표에서 읽는다.

| 칸 | 형식 | NULL | 뜻 |
|---|---|---|---|
| `id` | NUMBER(19) | N | 기본 키. 표의 시퀀스(`표_sequence`)로 매긴다 |
| `import_status` | VARCHAR2(20 CHAR) | N | 결과. `RUNNING`(가져오는 중) · `SUCCEEDED`(성공) · `FAILED`(실패) |
| `failure_reason` | VARCHAR2(1000 CHAR) | Y | 실패한 까닭(채용 시스템이 응답하지 않음 등) |
| `received_applicant_count` | NUMBER(10) | Y | 받은 지원자 수 |
| `new_applicant_count` | NUMBER(10) | Y | 새로 온 지원자 수 |
| `changed_applicant_count` | NUMBER(10) | Y | 지원자 정보 지문이 바뀐 지원자 수 |
| `unchanged_applicant_count` | NUMBER(10) | Y | 그대로인 지원자 수 |
| `removed_applicant_count` | NUMBER(10) | Y | 이번에 오지 않아 지운 지원자 수 |
| `locked_applicant_count` | NUMBER(10) | Y | 면접일이 지나 바꾸지 않은 지원자 수 |
| `changed_attachment_count` | NUMBER(10) | Y | 새로 오거나 지문이 바뀌어 추출하는 첨부파일 수 |
| `received_schedule_count` | NUMBER(10) | Y | 받은 면접 일정 수(화면 알림 "면접 일정 N건". 2026-12-03 목업과 맞춤) |
| `schedule_alert_count` | NUMBER(10) | Y | 면접 일정에서 알린 건수(맞는 면접이 없거나 둘 옴, 3.46) |
| `finished_at` | TIMESTAMP | Y | 끝난 때. 가져오는 중이면 NULL |
| `created_at` | TIMESTAMP | N | 등록일. 시작한 때 |
| `created_by` | VARCHAR2(30 CHAR) | Y | 등록자. 가져오기를 누른 관리자의 사번. 예약해서 저절로 돌았으면 NULL |

- 제약: 기본 키 `id`, `import_status IN (위 세 값)`.
- 찾기용 인덱스: `created_at`.
- 가져오기는 한 번에 하나만 돈다. `RUNNING` 인 줄이 있으면 새로 시작하지 않는다(409 `IMPORT_RUNNING`).
- 수들은 끝날 때 채운다. 실패하면 그때까지 바꾼 것을 모두 되돌리고(한 트랜잭션), 수는 NULL로 둔다.

### 3.46 `experienced_interview_schedule` — 경력 면접 일정

채용 시스템이 준 면접 한 건. 지원자 정보를 가져올 때 함께 들어오고 화면에서는 보기만 한다(`db-rules.md` 10절). 공통 표(면접의 면접일, 면접 × 면접위원)는 이 표에서 채운다.

| 칸 | 형식 | NULL | 뜻 |
|---|---|---|---|
| `id` | NUMBER(19) | N | 기본 키. 표의 시퀀스(`표_sequence`)로 매긴다 |
| `schedule_number` | VARCHAR2(30 CHAR) | N | 면접ID. 겹치지 않는다 |
| `applicant_number` | VARCHAR2(20 CHAR) | N | 지원자ID |
| `interview_kind_code` | VARCHAR2(30 CHAR) | N | 면접 종류 코드 |
| `start_at` | TIMESTAMP | N | 시작 시각(면접일 포함) |
| `end_at` | TIMESTAMP | Y | 끝 시각(이 시각은 포함하지 않음) |
| `place_name` | VARCHAR2(100 CHAR) | Y | 장소 |
| `interview_id` | NUMBER(19) | Y | 맞춘 면접 줄 → `interview.id`. 맞추지 못했으면 NULL |
| `match_status` | VARCHAR2(20 CHAR) | N | 면접 줄과 맞춘 결과(아래 값) |
| `created_at` | TIMESTAMP | N | 등록일. 그 줄을 넣은 때 |
| `created_by` | VARCHAR2(30 CHAR) | Y | 등록자. 그때 가져오기를 누른 관리자의 사번 |

`match_status` 값(`db-rules.md` 10절 3번):

| 값 | 뜻 | `interview_id` |
|---|---|---|
| `MATCHED` | 지원자 + 면접 종류가 같은 면접 줄에 맞췄다 | 채움 |
| `DUPLICATE` | 같은 지원자의 같은 면접 종류 일정이 이미 있다(먼저 온 것이 맞춰짐) | NULL |
| `UNKNOWN_KIND` | 그 지원자의 유형에 없는 면접 종류다 | NULL |
| `NO_APPLICANT` | 그 지원자의 면접 줄이 없다(경력유형을 모름 등) | NULL |

- 제약: 기본 키 `id`, 유니크 `schedule_number`, 유니크 `interview_id`(NULL은 여럿 있어도 된다), `match_status IN (위 네 값)`, `CHECK ((match_status = 'MATCHED' AND interview_id IS NOT NULL) OR (match_status <> 'MATCHED' AND interview_id IS NULL))`, `CHECK (end_at IS NULL OR end_at > start_at)`.
- 연결: `interview_id` → `interview.id`(외래 키). 경력 기본사항과는 지원자ID 글자로 잇는다.
- 찾기용 인덱스: `applicant_number`, `start_at`(날짜별 일정 보기).
- **맞춘 뒤 채우는 것**: 면접의 `interview_at` 에 `start_at` 의 날짜를 넣고, 면접 × 면접위원(3.35)을 이 일정의 면접위원으로 채운다.
- **다시 가져올 때**: 면접ID로 견주어 바뀐 줄을 고치고, 새 줄을 넣고, 오지 않은 줄을 지운다. 지운 일정의 면접은 면접일 · 면접위원만 비운다(`db-rules.md` 10절 5번). 면접일이 지났거나 면접 방을 시작한 면접의 일정은 바꾸지 않는다. 사람이 고치지 않으므로 고친 일시 · 고친 사람이 없다.
- "일정이 없는 지원자"는 이 표에 줄이 없는 경력 지원자다. 저장하지 않고 읽을 때 센다.
- **"면접 종류 확인 필요" 알림**(2026-12-03 목업과 맞춤): `UNKNOWN_KIND` 와 함께, 맞췄지만(`MATCHED`) 그 면접 종류가 사용 여부 `N` 이고 한 번도 켠 적이 없는(`has_been_enabled` = `N`) 일정도 화면에 알린다. 이 알림은 저장하지 않고 읽을 때 정한다.
- 받는 실제 값은 아직 확인하지 않았다. 지금 칸은 목업의 값이다(`db-rules.md` 13절 10번).

### 3.47 `experienced_interview_schedule_interviewer` — 경력 면접 일정 × 면접위원

경력 면접 한 건에 들어가는 면접위원 한 명.

| 칸 | 형식 | NULL | 뜻 |
|---|---|---|---|
| `schedule_id` | NUMBER(19) | N | 어느 일정인가 → `experienced_interview_schedule.id` |
| `employee_number` | VARCHAR2(30 CHAR) | N | 사번 → 사내 유저 표 |
| `knox_id` | VARCHAR2(50 CHAR) | Y | 녹스아이디 |
| `created_at` | TIMESTAMP | N | 등록일. 그 줄을 넣은 때 |
| `created_by` | VARCHAR2(30 CHAR) | Y | 등록자. 그때 가져오기를 누른 관리자의 사번 |

- 제약: 기본 키 (`schedule_id`, `employee_number`).
- 연결: `schedule_id` → `experienced_interview_schedule.id`(외래 키). 사내 유저 표로는 걸지 않는다.
- 찾기용 인덱스: `employee_number`.
- 면접위원의 이름 · 부서명은 저장하지 않는다. 사내 유저 표에서 읽는다.
- 다시 가져올 때 그 일정의 줄을 지우고 새로 넣는다.

### 3.48 지원자 · 면접 · 질문 · 일정에서 PoC와 다른 점

- **공통 지원자 · 면접**: PoC 면접 표(`IV_INTERVIEW`)는 상태(`STATUS`)를 두고, 경력 일정이 없어지면 면접을 취소로 바꾼다. 여기서는 신입 · 경력 모두 지원자를 올릴 때 면접 종류마다 면접 줄을 만들고, 상태 칸을 두지 않는다.
- **사전 리포트**: PoC `IV_BRIEFING` 은 면접마다 하나다. 여기서는 지원자마다이고, 다시 만들면 지난 것을 남긴다.
- **질문 묶음**: PoC는 신입 묶음(`IV_NG_QSET`) · 경력 묶음(`IV_EX_QSET`) · 내 묶음(`IV_MY_QSET`, 질문을 JSON 한 칸에 넣음)이 따로다. 여기서는 `interview_question_set` 하나에 만든 쪽으로 나누고, 질문은 줄 단위(`interview_question`)로 둔다.
- **면접 × 면접위원**: PoC `IV_INTERVIEW_ASSIGNEE` 는 경력만 넣어 신입 면접위원이 권한 확인에서 막혔다. 여기서는 신입 · 경력 모두 넣는다.
- **신입 일정**: PoC `IV_NG_GROUP` 은 조 코드와 면접일만 둔다. 여기서는 일정 올린 기록 · 지원자 일정 · 면접위원 일정을 줄 단위 표로 따로 두고, 넷 모두 채용 시즌 아래에 둔다(2026-12-03. 3.2a).
- **채용 시즌**: PoC는 채용(`IV_RECRUITMENT`)을 지원자 · 면접이 함께 가리킨다(`RECRUITMENT_ID`). 여기서는 신입만 채용 시즌(`new_grad_recruitment`)을 두고 신입 원본 · 일정 · 공통 지원자가 가리킨다. 면접 · 질문 표는 공통 지원자를 거쳐 시즌을 알고, 경력은 시즌이 없다(2026-12-03).
- **경력 원본**: PoC `IV_EX_TABLE` 은 표마다 JSON 한 칸에 통째로 넣고 매번 전부 다시 쓴다. 여기서는 줄 단위 표에 두고, 지문으로 견주어 바뀐 지원자만 바꾼다.
- **첨부파일**: PoC `IV_EX_ATTACH` 는 가져올 때마다 모두 다시 추출한다. 여기서는 파일 지문이 바뀐 파일만 추출하고, 원본 위치 · 회차를 둔다.
- **가져온 기록**: PoC `IV_EX_SYNC` 의 수(지원자 · 더함 · 면접 · 그대로 둠)를 늘려 새로 옴 · 바뀜 · 그대로 · 빠짐 · 잠김 · 첨부파일 · 일정 알림을 센다.

### 3.49 면접 진행 · 면접 뒤 아홉 표의 공통 규칙

면접 방부터 메일 발송까지 함께 쓰는 것. 엔티티와 연결은 `db-entity-erd.md` 11 · 12절, 규칙은 `db-rules.md` 11 · 12절이다. 칸은 목업의 면접 방 · 면접 후 화면, 경력 > 면접 평가 화면과 PoC 표(`IV_ROOM` · `IV_UTTERANCE` · `IV_FOLLOW_UP` · `IV_MY_MEMO` · `IV_REPORT` · `IV_MAIL_DELIVERY`)를 견주어 정했다.

1. **경력만 쓴다.** 신입 면접에는 이 표의 줄이 생기지 않는다(물었음 표시는 13절 4번이 정해지면 신입도 쓸 수 있다).
2. **번호 칸**: 다른 표가 가리키는 면접 방 · 받아 적은 말 · 꼬리 질문 추천과, 가리키는 칸이 둘 가운데 하나라 받은 키로 쓸 수 없는 물었음 표시, 가리키는 리포트 항목이 지워지면 NULL이 되는 면접 평가(3.55a, 2026-12-03)에 `id` 를 둔다. 채택 · 메모 · 메일은 (가리키는 줄, 사번)을, AI 리포트는 면접 번호를 기본 키로 쓴다.
3. **면접위원마다 따로인 표**(채택 · 물었음 표시 · 메모 · 면접 평가 · 메일)는 사번 칸 `employee_number` 를 가진다. 사내 유저 표로는 외래 키를 걸지 않는다.
4. **자동 작업의 상태**(AI 리포트 · 메일): `PENDING`(대기) · `RUNNING`(하는 중) · `RETRY`(실패해서 다시 시도를 기다림) · `SUCCEEDED`(됨) · `FAILED`(정한 횟수를 모두 실패) · `SKIPPED`(하지 않음). 다시 시도하는 횟수와 간격은 설정 값이다. 시도할 때마다 `attempt_count` 를 늘리고, 실패하면 `failure_reason` 과 `next_attempt_at` 을 채운다.

### 3.50 `interview_session` — 면접 방

경력 면접 한 건의 방 하나. 그 면접의 면접위원이 처음 열 때 만든다.

| 칸 | 형식 | NULL | 뜻 |
|---|---|---|---|
| `id` | NUMBER(19) | N | 기본 키 |
| `interview_id` | NUMBER(19) | N | 어느 면접의 방인가 → `interview.id`. 겹치지 않는다(1 : 0..1) |
| `session_status` | VARCHAR2(20 CHAR) | N | 상태. `CREATED`(열었지만 시작 전) · `LIVE`(진행 중) · `ENDED`(끝남) |
| `main_interviewer_employee_number` | VARCHAR2(30 CHAR) | Y | 마이크를 맡은 면접위원(메인 면접위원)의 사번. 면접 AI를 쓰지 않거나 아직 정하지 않았으면 NULL |
| `speech_recognition_model_name` | VARCHAR2(100 CHAR) | Y | 받아 적기에 쓴 음성 인식 모델 이름. 면접 AI를 쓰지 않으면 NULL |
| `started_at` | TIMESTAMP | Y | 시작한 때 |
| `started_by` | VARCHAR2(30 CHAR) | Y | 시작을 누른 면접위원의 사번 |
| `ended_at` | TIMESTAMP | Y | 끝낸 때 |
| `ended_by` | VARCHAR2(30 CHAR) | Y | 끝내기를 누른 면접위원의 사번 |
| `created_at` | TIMESTAMP | N | 등록일. 방을 처음 연 때 |
| `created_by` | VARCHAR2(30 CHAR) | N | 등록자. 방을 처음 연 면접위원의 사번 |

- 제약: 기본 키 `id`, 유니크 `interview_id`, `session_status IN ('CREATED', 'LIVE', 'ENDED')`, `CHECK (started_at IS NOT NULL OR session_status = 'CREATED')`, `CHECK (ended_at IS NOT NULL OR session_status <> 'ENDED')`.
- 연결: `interview_id` → `interview.id`(외래 키).
- 시작은 면접일에만 할 수 있다(409 `INTERVIEW_NOT_TODAY`). 시작하면 그 면접의 일정 · 면접위원 · 질문 묶음을 바꾸지 않는다.
- 끝내면 AI 리포트(3.56) 줄을 `PENDING` 으로 넣는다. 면접 종류의 면접 AI 사용 여부나 사용 여부가 `N` 이면 `SKIPPED` 로 넣는다.
- 시작 · 끝은 누른 사람과 때를 칸으로 두므로 고친 일시 · 고친 사람이 없다.

### 3.51 `interview_utterance` — 받아 적은 말

면접 방에서 받아 적은 말 한 토막. 면접 AI를 쓰는 면접에만 생긴다.

| 칸 | 형식 | NULL | 뜻 |
|---|---|---|---|
| `id` | NUMBER(19) | N | 기본 키 |
| `interview_session_id` | NUMBER(19) | N | 어느 방의 말인가 → `interview_session.id` |
| `sequence_number` | NUMBER(10) | N | 방 안의 순번(1부터) |
| `speaker` | VARCHAR2(20 CHAR) | N | 말한 사람. `INTERVIEWER`(면접위원) · `CANDIDATE`(지원자) · `UNKNOWN`(미확인) |
| `speaker_method` | VARCHAR2(20 CHAR) | Y | 말한 사람을 어떻게 알아냈나. `MANUAL`(사람이 지정) · `QUESTION_MATCH`(질문과 일치) · `RULE`(말투 규칙) · `LLM`(AI 문맥 판정) · `CHANNEL`(마이크 분리) |
| `raw_text` | VARCHAR2(1000 CHAR) | N | 받아 적은 그대로의 글 |
| `refined_text` | VARCHAR2(1000 CHAR) | Y | 다듬은 글. 다듬기 전이면 NULL |
| `start_offset_milliseconds` | NUMBER(10) | Y | 방을 시작한 때부터 말이 시작된 때까지(1/1000초) |
| `end_offset_milliseconds` | NUMBER(10) | Y | 방을 시작한 때부터 말이 끝난 때까지(1/1000초) |
| `interview_question_id` | NUMBER(19) | Y | 어느 질문에 대한 말인가 → `interview_question.id`. 모르면 NULL |
| `created_at` | TIMESTAMP | N | 등록일. 받아 적은 때 |
| `created_by` | VARCHAR2(30 CHAR) | Y | 등록자. 시스템이 넣으므로 NULL |
| `updated_at` | TIMESTAMP | Y | 면접위원이 말한 사람을 고친 때 |
| `updated_by` | VARCHAR2(30 CHAR) | Y | 말한 사람을 고친 면접위원의 사번 |

- 제약: 기본 키 `id`, 유니크 (`interview_session_id`, `sequence_number`), `speaker IN (위 세 값)`, `speaker_method IS NULL OR speaker_method IN (위 다섯 값)`.
- 연결: `interview_session_id` → `interview_session.id`, `interview_question_id` → `interview_question.id`(외래 키).
- 찾기용 인덱스: `interview_question_id`(2026-12-04). 지원자를 빼 면접 질문을 지울 때 이 큰 표를 처음부터 읽고 잠그지 않게 하고, 질문마다 받아 적은 말을 읽을 때도 쓴다. 방으로 찾을 때는 위 유니크가 쓰인다.
- 말이 1000자를 넘으면 받아 적는 쪽(Agent)이 다음 토막으로 나눈다.
- 면접위원이 화면에서 말한 사람을 고치면 `speaker` 와 `speaker_method`(`MANUAL`)를 바꾸고 고친 일시 · 고친 사람을 남긴다.

### 3.52 `follow_up_recommendation` — 실시간 꼬리 질문 추천

면접 방에서 AI가 추천한 꼬리 질문 하나. 면접위원 모두가 같이 본다.

| 칸 | 형식 | NULL | 뜻 |
|---|---|---|---|
| `id` | NUMBER(19) | N | 기본 키 |
| `interview_session_id` | NUMBER(19) | N | 어느 방의 추천인가 → `interview_session.id` |
| `interview_utterance_id` | NUMBER(19) | Y | 보고 만든 말 → `interview_utterance.id` |
| `interview_question_id` | NUMBER(19) | Y | 이어 묻는 질문 → `interview_question.id`. 모르면 NULL |
| `origin_kind` | VARCHAR2(20 CHAR) | N | 출처. `PREPARED`(미리 만든 예상 꼬리 질문을 추천) · `ANSWER`(답변에서 새로 만듦) |
| `prepared_question_id` | NUMBER(19) | Y | 추천한 예상 꼬리 질문 → `interview_question.id`. `PREPARED` 일 때만 채운다 |
| `recommendation_text` | VARCHAR2(1000 CHAR) | N | 추천한 질문 글 |
| `rationale` | VARCHAR2(500 CHAR) | Y | 추천한 까닭(예: 판단한 근거의 수치 확인) |
| `agent_recommendation_key` | VARCHAR2(50 CHAR) | Y | Agent가 실시간 이벤트에 붙인 추천 번호(예 `f-3-1-0`). 화면은 이 번호로 추천을 받고 채택할 때 이 번호로 서버의 줄을 찾는다(2026-12-03. 목업 `clientId`). Agent가 번호를 주지 않으면 NULL |
| `created_at` | TIMESTAMP | N | 등록일. 추천한 때 |
| `created_by` | VARCHAR2(30 CHAR) | Y | 등록자. 면접위원이 "꼬리 질문 지금 만들기"를 눌렀으면 그 사번, 저절로 추천했으면 NULL |

- 제약: 기본 키 `id`, `origin_kind IN ('PREPARED', 'ANSWER')`, `CHECK ((origin_kind = 'PREPARED' AND prepared_question_id IS NOT NULL) OR (origin_kind = 'ANSWER' AND prepared_question_id IS NULL))`, 한 방 안에서 Agent의 번호는 겹치지 않는다: 함수 유니크 인덱스 `(CASE WHEN agent_recommendation_key IS NOT NULL THEN interview_session_id END, agent_recommendation_key)`(번호가 NULL인 줄은 여럿 있어도 된다. 부분 NULL 복합 유니크는 Oracle이 견주므로 함수 인덱스로 한다).
- 연결: `interview_session_id` → `interview_session.id`, `interview_utterance_id` → `interview_utterance.id`, `interview_question_id` · `prepared_question_id` → `interview_question.id`(외래 키).
- 찾기용 인덱스: `interview_session_id`, 외래 키 칸 셋 `interview_utterance_id`(대화 기록에서 말마다 이어진 추천 찾기) · `interview_question_id` · `prepared_question_id`(면접 질문을 지울 때)(2026-12-04).
- 한 번에 추천하는 수는 그 면접 종류의 꼬리 질문 추천(`follow_up_setting.recommendation_count`)이다. 같은 말에 추천이 두 번 오면(저절로 + "지금 만들기") 둘 다 남긴다.
- 사람이 고치지 않으므로 고친 일시 · 고친 사람이 없다.

### 3.53 `follow_up_adoption` — 꼬리 질문 채택

면접위원 한 명이 추천 하나를 채택해 자기 질문 목록에 넣은 것. 면접위원마다 따로다(2026-11-27 사용자 결정).

| 칸 | 형식 | NULL | 뜻 |
|---|---|---|---|
| `follow_up_recommendation_id` | NUMBER(19) | N | 어느 추천인가 → `follow_up_recommendation.id` |
| `employee_number` | VARCHAR2(30 CHAR) | N | 채택한 면접위원의 사번 |
| `adoption_method` | VARCHAR2(20 CHAR) | N | 채택 방법. `CLICK`(눌러서) · `SPOKEN`(말로 물어 저절로) |
| `created_at` | TIMESTAMP | N | 등록일. 채택한 때 |
| `created_by` | VARCHAR2(30 CHAR) | Y | 등록자. 눌러서 채택했으면 그 면접위원의 사번, 말로 물어 저절로 채택했으면 NULL |

- 제약: 기본 키 (`follow_up_recommendation_id`, `employee_number`), `adoption_method IN ('CLICK', 'SPOKEN')`.
- 연결: `follow_up_recommendation_id` → `follow_up_recommendation.id`(외래 키).
- 찾기용 인덱스: `employee_number`.
- 물었는지는 이 표에 두지 않는다. 물었음 표시(3.54)에 둔다(`db-rules.md` 11절 6번).
- 미리 만든 예상 꼬리 질문을 채택하면 그 면접위원의 목록에 그 예상 꼬리 질문이 보인다(숨겨 두었던 것을 보이게 한다).

### 3.54 `question_asked_mark` — 물었음 표시

면접위원 한 명이 질문 하나에 "물었음"을 표시한 것. 한 줄은 **면접 질문 또는 꼬리 질문 추천 가운데 하나**만 가리킨다(`db-rules.md` 11절 6 · 7번).

| 칸 | 형식 | NULL | 뜻 |
|---|---|---|---|
| `id` | NUMBER(19) | N | 기본 키 |
| `employee_number` | VARCHAR2(30 CHAR) | N | 표시한 면접위원의 사번 |
| `interview_question_id` | NUMBER(19) | Y | 물은 준비된 질문 · 예상 꼬리 질문 → `interview_question.id` |
| `follow_up_recommendation_id` | NUMBER(19) | Y | 물은 꼬리 질문(답변에서 만든 것) → `follow_up_recommendation.id` |
| `asked_at_sequence_number` | NUMBER(10) | Y | 표시한 때의 받아 적은 말 순번. 받아 적은 말이 없으면 NULL |
| `created_at` | TIMESTAMP | N | 등록일. 표시한 때 |
| `created_by` | VARCHAR2(30 CHAR) | Y | 등록자. 눌러서 표시했으면 그 면접위원의 사번, 말로 물어 저절로 표시했으면 NULL |

- 제약: 기본 키 `id`.
  - **둘 가운데 하나만**: `CHECK ((interview_question_id IS NOT NULL AND follow_up_recommendation_id IS NULL) OR (interview_question_id IS NULL AND follow_up_recommendation_id IS NOT NULL))`
  - **면접위원마다 한 번**: 함수 유니크 인덱스 둘 — `(CASE WHEN interview_question_id IS NOT NULL THEN employee_number END, interview_question_id)`, `(CASE WHEN follow_up_recommendation_id IS NOT NULL THEN employee_number END, follow_up_recommendation_id)`. 보통 유니크로 (사번, 질문)을 걸면 질문 칸이 NULL인 줄끼리 겹친다고 막히기 때문이다.
- 연결: `interview_question_id` → `interview_question.id`, `follow_up_recommendation_id` → `follow_up_recommendation.id`(외래 키).
- 찾기용 인덱스: `interview_question_id`, `follow_up_recommendation_id`, `employee_number`.
- **표시를 지우면 줄을 지운다**(`db-rules.md` 0절 11번).
- 면접 방이 아니라 질문에 붙는다. 어느 면접인지는 질문(→ 질문 묶음 → 면접) 또는 추천(→ 면접 방 → 면접)을 따라가면 나온다.

### 3.55 `interviewer_memo` — 면접위원 메모

면접위원 한 명이 면접 한 건에 남긴 메모. 방을 열기 전에도 쓰고, 면접 뒤 리포트 화면에서 본다.

| 칸 | 형식 | NULL | 뜻 |
|---|---|---|---|
| `interview_id` | NUMBER(19) | N | 어느 면접의 메모인가 → `interview.id` |
| `employee_number` | VARCHAR2(30 CHAR) | N | 쓴 면접위원의 사번 |
| `memo_text` | CLOB | Y | 메모. 다 지우면 NULL |
| `created_at` | TIMESTAMP | N | 등록일. 처음 저장한 때 |
| `created_by` | VARCHAR2(30 CHAR) | N | 등록자. 쓴 면접위원의 사번 |
| `updated_at` | TIMESTAMP | Y | 마지막으로 저장한 때 |
| `updated_by` | VARCHAR2(30 CHAR) | Y | 마지막으로 저장한 사람의 사번(쓴 면접위원) |

- 제약: 기본 키 (`interview_id`, `employee_number`).
- 연결: `interview_id` → `interview.id`(외래 키).
- 면접 × 면접위원(3.35)에 있는 면접위원만 쓸 수 있다. 다른 면접위원의 메모는 보이지 않는다.
- AI 리포트에는 넣지 않는다.

### 3.55a `interview_evaluation` — 면접 평가

경력 면접위원 한 명이 면접 한 건에 리포트 항목 하나마다 적은 평가 글(2026-12-03 사용자 결정 "평가를 입력하고 싶다고 말을 바꿨고 글로벌채용평가 항목이랑 동일하게 입력하게 해달라", "리포트 항목에 평가항목을 넣으면 될꺼야". 4차 미팅의 "평가 기능 제외"(D6)를 바꿨다). 화면은 면접위원 > 경력 > 면접 후의 오른쪽 "평가"다. 평가 항목은 따로 두지 않고 그 면접 종류의 리포트 항목(3.21)을 쓴다. 절 번호는 3.56 뒤의 번호를 밀지 않으려고 "3.55a"로 붙였다 **(임시)**.

| 칸 | 형식 | NULL | 뜻 |
|---|---|---|---|
| `id` | NUMBER(19) | N | 기본 키. 표의 시퀀스(`표_sequence`)로 매긴다(리포트 항목이 지워지면 아래 키에 NULL이 생겨 받은 키로 쓸 수 없다) |
| `interview_id` | NUMBER(19) | N | 어느 면접의 평가인가 → `interview.id` |
| `employee_number` | VARCHAR2(30 CHAR) | N | 적은 면접위원의 사번 |
| `report_item_id` | NUMBER(19) | Y | 어느 리포트 항목의 평가인가 → `report_item.id`. 관리자가 그 항목을 지우면 NULL |
| `report_item_name` | VARCHAR2(100 CHAR) | N | 처음 적은 때의 리포트 항목 이름. 항목을 지워도 지난 평가를 이 이름으로 보인다 |
| `report_item_sort_order` | NUMBER(10) | N | 처음 적은 때의 리포트 항목 순서. 지운 항목의 평가를 늘어놓을 때 쓴다 |
| `evaluation_text` | VARCHAR2(1000 CHAR) | N | 평가 글(목업과 같이 1,000자까지) |
| `created_at` | TIMESTAMP | N | 등록일. 처음 저장한 때 |
| `created_by` | VARCHAR2(30 CHAR) | N | 등록자. 적은 면접위원의 사번 |
| `updated_at` | TIMESTAMP | Y | 마지막으로 고친 때 |
| `updated_by` | VARCHAR2(30 CHAR) | Y | 마지막으로 고친 사람의 사번(적은 면접위원) |

- 제약: 기본 키 `id`.
  - **면접 × 면접위원 × 리포트 항목마다 한 줄**: 함수 유니크 인덱스 `(CASE WHEN report_item_id IS NOT NULL THEN interview_id END, CASE WHEN report_item_id IS NOT NULL THEN employee_number END, report_item_id)`. 항목이 지워져 `report_item_id` 가 NULL인 줄은 여럿 남아도 된다(부분 NULL 복합 유니크는 Oracle이 견주므로 함수 인덱스로 한다).
- 연결: `interview_id` → `interview.id`, `report_item_id` → `report_item.id`(외래 키). `employee_number` → 사내 유저 표(외래 키 없음).
- 찾기용 인덱스: (`interview_id`, `employee_number`)(내 평가 읽기), `report_item_id`(항목을 지울 때 NULL로 바꾸기).

규칙:

1. **누가 · 언제**: 면접 × 면접위원(3.35)에 있는 면접위원만 자기 평가를 적고 본다. 다른 면접위원의 평가는 보이지 않는다 **(임시: 관리자가 볼지는 정하지 않았다)**. 면접이 끝난 뒤(면접 방 `ENDED`, 3.50)에만 적을 수 있다(409 `EVAL_NOT_DONE` "면접이 끝난 뒤에 평가를 적을 수 있습니다."). 끝난 뒤에는 언제든 고칠 수 있다 **(임시: 마감 시점 미정)**.
2. **저장**: 화면은 그 면접의 항목 평가를 한꺼번에 보낸다(항목 번호 → 글). 서버는 글이 있는 항목은 줄을 넣거나 고치고, 글을 다 지운 항목은 줄을 지운다. 글은 1,000자를 넘으면 받지 않는다(400).
3. **보일 항목**: 지금 그 면접 종류의 리포트 항목(3.21) 순서대로 보이고, 평가가 있으면 채운다. 관리자가 항목 이름을 고쳐도 번호로 이어져 평가가 따라간다(이름은 지금 이름으로 보인다). 지운 항목의 평가는 `report_item_name` 으로 맨 아래에 보인다.
4. **리포트 항목을 지울 때**(3.21 규칙 1): 이 표에서 그 항목을 가리키는 `report_item_id` 를 먼저 NULL로 바꾼다.
5. AI 리포트(3.56)에는 넣지 않는다. 글로벌인재포털로 보낼지는 정하지 않았다(`db-rules.md` 13절 44번). 화면의 "글로벌인재포털 바로가기"는 링크일 뿐 저장하는 것이 없다.

### 3.56 `interview_report` — AI 리포트

경력 면접 한 건의 AI 리포트. 면접 방이 끝나면 넣고 서버가 저절로 만든다(`db-rules.md` 12절).

| 칸 | 형식 | NULL | 뜻 |
|---|---|---|---|
| `interview_id` | NUMBER(19) | N | 기본 키. 어느 면접의 리포트인가 → `interview.id`(1 : 0..1) |
| `report_status` | VARCHAR2(20 CHAR) | N | 상태(3.49의 4번 여섯 값) |
| `content` | CLOB | Y | 리포트 전체. 한 줄 제목 · 전체 의견 · 리포트 항목마다의 잘 드러남 · 미흡 · 확인 안 됨 · 인용을 JSON 하나로 담는다(아래). 만들기 전이면 NULL |
| `referenced_question_count` | NUMBER(5) | Y | 참고한 질문 수(모든 면접위원의 질문에서 같은 질문 유형은 하나로 센다) |
| `ai_model_name` | VARCHAR2(100 CHAR) | Y | 만들 때 쓴 AI 모델 이름 |
| `attempt_count` | NUMBER(3) | N | 시도한 횟수. 처음 0 |
| `next_attempt_at` | TIMESTAMP | Y | 다음에 다시 시도할 때. `RETRY` 일 때만 채운다 |
| `failure_reason` | VARCHAR2(1000 CHAR) | Y | 마지막 실패 까닭 |
| `skip_reason` | VARCHAR2(30 CHAR) | Y | 만들지 않은 까닭. `SKIPPED` 일 때만 채운다: `NO_AGENT`(맞는 에이전트 없음) · `AGENT_OFF`(에이전트 사용 여부 N) · `LIVE_OFF`(면접 AI 사용 여부 N이라 녹음하지 않음). 그때의 설정으로 정해 남긴다(나중에 설정을 바꿔도 남게. 2026-12-03 목업과 맞춤) |
| `generated_at` | TIMESTAMP | Y | 다 만든 때 |
| `created_at` | TIMESTAMP | N | 등록일. 면접 방이 끝나 넣은 때 |
| `created_by` | VARCHAR2(30 CHAR) | Y | 등록자. 시스템이 넣으므로 NULL |

- 제약: 기본 키 `interview_id`, `report_status IN (3.49의 4번 여섯 값)`, `CHECK (attempt_count >= 0)`, `CHECK (report_status <> 'RETRY' OR next_attempt_at IS NOT NULL)`, `CHECK ((report_status = 'SKIPPED' AND skip_reason IN ('NO_AGENT', 'AGENT_OFF', 'LIVE_OFF')) OR (report_status <> 'SKIPPED' AND skip_reason IS NULL))`.
- 연결: `interview_id` → `interview.id`(외래 키).
- 찾기용 인덱스: (`report_status`, `next_attempt_at`)(다시 시도할 리포트 찾기).
- **리포트는 한 칸으로 받는다**(`db-rules.md` 12절 5번). `content` 의 모양: `{ "headline": 한 줄 제목, "overall": 전체 의견, "items": [{ "name": 리포트 항목 이름, "description": 설명, "good": 잘 드러남, "weak": 미흡, "unknown": 확인 안 됨, "quote": 인용 }, …], "basis": { "interviewerCount": 참고한 면접위원 수, "questionCount": 서로 다른 질문 수, "askedCount": 물은 질문 수 } }`(`basis` 는 2026-12-03 목업과 맞춤. 화면의 "참고한 범위"다). 넣지 않기로 한 내용(리포트 작성의 `include_` 칸이 `N`)은 NULL이다. 항목 이름은 만든 때의 것이 남는다.
- 다시 만들기 버튼이 없으므로 한 면접에 한 줄이고, 다시 시도해도 같은 줄을 고친다. 사람이 고치지 않으므로 고친 일시 · 고친 사람이 없다.

### 3.57 `mail_delivery` — 메일 발송

AI 리포트를 면접위원 한 명에게 보내는 메일 하나. 리포트가 만들어지면 면접 × 면접위원(3.35)의 면접위원마다 한 줄씩 넣는다.

| 칸 | 형식 | NULL | 뜻 |
|---|---|---|---|
| `interview_report_id` | NUMBER(19) | N | 어느 리포트의 메일인가 → `interview_report.interview_id`(리포트의 기본 키 = 면접 번호) |
| `employee_number` | VARCHAR2(30 CHAR) | N | 받는 면접위원의 사번 |
| `delivery_status` | VARCHAR2(20 CHAR) | N | 상태(3.49의 4번 여섯 값) |
| `recipient_email` | VARCHAR2(200 CHAR) | Y | 보낸 주소. 보낼 때 사내 유저 표에서 읽어 남긴다 |
| `attempt_count` | NUMBER(3) | N | 시도한 횟수. 처음 0 |
| `next_attempt_at` | TIMESTAMP | Y | 다음에 다시 시도할 때. `RETRY` 일 때만 채운다 |
| `failure_reason` | VARCHAR2(1000 CHAR) | Y | 마지막 실패 까닭(예: 받는 사람의 메일 주소를 찾을 수 없습니다) |
| `sent_at` | TIMESTAMP | Y | 보낸 때 |
| `created_at` | TIMESTAMP | N | 등록일. 넣은 때 |
| `created_by` | VARCHAR2(30 CHAR) | Y | 등록자. 시스템이 넣으므로 NULL |

- 제약: 기본 키 (`interview_report_id`, `employee_number`), `delivery_status IN (3.49의 4번 여섯 값)`, `CHECK (attempt_count >= 0)`, `CHECK (delivery_status <> 'RETRY' OR next_attempt_at IS NOT NULL)`.
- 연결: `interview_report_id` → `interview_report.interview_id`(외래 키).
- 찾기용 인덱스: (`delivery_status`, `next_attempt_at`), `employee_number`(면접위원마다 받은 메일 찾기. 면접위원 화면의 "내 메일"은 2026-12-03에 뺐다).
- 메일 제목 · 본문은 저장하지 않는다. 리포트 내용에서 그때 만든다.
- 리포트가 `SKIPPED` 이면 메일 줄을 넣지 않는다.
- 화면의 메일 칸은 리포트를 만들기 전에도 면접위원마다 "대기"를 보인다. 줄이 없을 때 읽으면서 만드는 값이다(목업과 같은 모양. 2026-12-03).

### 3.58 면접 진행 · 면접 뒤에서 PoC와 다른 점

- **면접 방**: PoC `IV_ROOM` 은 끝낸 사람을 사용자 번호로 두고 메인 면접위원이 없다. 여기서는 시작 · 끝낸 사람을 사번으로, 메인 면접위원(마이크)을 칸으로 둔다. 방 기록(`IV_ROOM_EVENT`)은 두지 않는다.
- **꼬리 질문**: PoC `IV_FOLLOW_UP` 은 추천 하나에 채택 여부(`IS_USED`) 칸 하나라 면접위원마다 채택을 나누지 못한다. 여기서는 채택을 면접위원마다 따로 둔다(2026-11-27 사용자 결정).
- **물었음**: PoC는 질문 표의 칸(`IS_ASKED` · `ASKED_AT_SEQ`)이라 질문마다 하나다. 여기서는 면접위원마다 표시하고, 답변에서 만든 꼬리 질문에도 표시한다.
- **메모**: PoC `IV_MY_MEMO` 와 같다(사용자 번호 대신 사번).
- **AI 리포트**: PoC `IV_REPORT` 는 버전(`VERSION_NO`) · 근거(`BASIS`) · 자세히(`DETAIL_LEVEL`)를 두고 작업 상태는 `IV_AI_JOB` 에 둔다. 여기서는 다시 만들기가 없어 한 줄이고, 작업 상태를 리포트 표에 직접 둔다.
- **메일**: PoC `IV_MAIL_DELIVERY` 는 제목 · 본문 · 받는 사람 이름을 저장한다. 여기서는 받는 주소만 남기고 제목 · 본문은 저장하지 않는다.

### 3.59 `common_code_group` — 코드 그룹

화면과 프로그램에 박혀 있던 값(상태 · 구분 · 고르는 목록)을 코드로 꺼내 한곳에서 관리하려고 둔 표 둘 가운데 마스터다(2026-12-03 사용자 결정). 그룹 하나가 값 목록 하나다(예: 질문 생성 결과, 추출 결과). 시스템 관리 > 코드 관리 탭의 왼쪽 목록이다. 처음 줄은 설치 · 배포할 때 넣고, 그 뒤에는 관리자가 화면에서 그룹을 더한다(2026-12-03 사용자 결정 "그룹을 추가할 수 있게 하고 그룹별 코드도 추가할 수 있게 하자"). 화면에서 고치거나 지우지는 않는다. 규칙은 `db-rules.md` 14절이다.

| 칸 | 형식 | NULL | 뜻 |
|---|---|---|---|
| `group_code` | VARCHAR2(30 CHAR) | N | 기본 키. 그룹 코드. 영문 대문자로 시작하고 영문 대문자 · 숫자 · 밑줄만 쓴다(예: QUESTION_RESULT). 관리자가 그룹을 더할 때 적는다. 정한 뒤에는 바꾸지 않는다 |
| `group_name` | VARCHAR2(100 CHAR) | N | 그룹 이름(예: 질문 생성 결과). 겹치지 않는다 |
| `description` | VARCHAR2(1000 CHAR) | Y | 어디에 쓰는지. 추가 내용 칸을 쓰는 그룹은 칸마다 무엇을 적는지도 여기에 적는다 |
| `sort_order` | NUMBER(10) | N | 목록에 보이는 순서. 화면에서 더한 그룹은 맨 아래 |
| `created_at` | TIMESTAMP | N | 등록일 |
| `created_by` | VARCHAR2(30 CHAR) | Y | 등록자. 화면에서 그룹을 더한 관리자의 사번. 설치 · 배포할 때 넣은 줄은 NULL |

- 제약: 기본 키 `group_code`, 유니크 `group_name`.
- **번호 칸 `id` 를 두지 않는다.** 코드 표가 번호가 아니라 그룹 코드로 이 표를 가리킨다(2026-12-03 사용자 결정 "사용자나 연결하기 쉽게"). 코드 표만 봐도 어느 그룹인지 보인다. 그래서 그룹 코드는 정한 뒤에 바꾸지 않는다.
- **추가 내용 칸의 이름은 두지 않는다**(2026-12-03 사용자 결정 "common_code_group는 추가 내용 없어도 된다"). 코드의 추가 내용 세 칸에 무엇을 적는지는 이 표의 설명(`description`)에 글로 적는다.
- **코드를 더할 수 있는 그룹인지 나누는 칸(`is_code_addable`)은 뺐다**(2026-12-03 사용자 결정). 처음에는 그룹을 "추가 가능 · 고정"으로 나눴는데, 관리자가 어느 그룹에나 코드를 더하게 바꾸면서 없앴다.
- 고친 일시 · 고친 사람은 두지 않는다. 화면에서 그룹을 더하기만 하고 고치지 않기 때문이다(머리의 규칙). 그룹의 이름 · 설명을 화면에서 고치게 하면 그때 둔다(`db-rules.md` 13절 29번).
- 처음 값: 생성 스크립트에 아직 넣지 않았다. 목업의 견본은 그룹 19개(`frontend/src/mocks/codes.js`)다. 어떤 그룹을 넣을지는 개발하며 정한다(`db-rules.md` 13절 23번).

규칙:

1. **관리자가 화면에서 그룹을 더한다**(2026-12-03 사용자 결정). 그룹 코드 · 그룹 이름 · 설명을 받는다. 목록의 맨 아래 순서로 들어가고, 코드는 없는 채로 생긴다.
2. **그룹 코드는 관리자가 적는다**(2026-12-03. 사용자가 그 화면을 보고 코드 값도 같은 방식으로 적게 했다). 영문 대문자로 시작하고 영문 대문자 · 숫자 · 밑줄만 쓴다(30자까지). 비면 400 `CODE_GROUP_CODE_REQUIRED` "그룹 코드를 적어 주세요.", 모양이 틀리면 400 `CODE_GROUP_CODE_INVALID` "그룹 코드는 영문 대문자로 시작하고 영문 대문자 · 숫자 · 밑줄(_)만 쓸 수 있습니다.", 이미 있으면 409 `CODE_GROUP_CODE_TAKEN` "이미 있는 그룹 코드입니다."
3. 그룹 이름이 비면 400 `CODE_GROUP_NAME_REQUIRED` "그룹 이름을 적어 주세요.", 다른 그룹과 겹치면 409 `CODE_GROUP_NAME_TAKEN` "같은 이름의 코드 그룹이 이미 있습니다."
4. **그룹은 화면에서 고치거나 지우지 않는다.** 그룹 코드는 코드가 가리키는 값이라 바꾸지 않는다. 이름 · 설명 고치기와 그룹 지우기는 아직 정하지 않았다(`db-rules.md` 13절 29번).
5. **프로그램이 값을 보고 동작하는 칸(면접 상태, 질문 생성 결과 등)의 `CHECK` 허용 값은 그대로 둔다** **(임시)**. 그런 그룹에 화면에서 코드를 더해도 프로그램과 제약을 함께 고치기 전에는 그 값이 저장되지 않는다. 사용을 꺼도 프로그램은 그 값을 계속 쓴다. 화면에서 막거나 알릴지는 아직 정하지 않았다(`db-rules.md` 13절 28번).
6. **관리자가 더한 그룹의 값을 저장하는 칸에는 `CHECK` 를 두지 않는다.** 서버가 저장할 때 그 그룹에 있고 사용 중(`is_enabled = 'Y'`)인 코드인지 검사한다.
7. 코드 값을 저장하는 칸에서 코드 표로 외래 키를 걸지 않는다 **(임시)**. 칸 하나가 그룹 하나에 묶여 있어서, 걸려면 칸마다 그룹 코드 칸을 하나 더 둬야 하기 때문이다.

### 3.60 `common_code` — 코드

그룹 안의 값 하나다. 시스템 관리 > 코드 관리 탭의 오른쪽 표다. 다른 표에는 코드 값(`code`)이 글자로 저장되고, 화면은 이 표에서 이름 · 순서 · 배지 색을 읽어 붙인다. 코드마다 더 적어 둘 것이 있으면 추가 내용 세 칸에 적는다(2026-12-03 사용자 결정).

| 칸 | 형식 | NULL | 뜻 |
|---|---|---|---|
| `group_code` | VARCHAR2(30 CHAR) | N | 어느 그룹인지. common_code_group 의 group_code |
| `code` | VARCHAR2(30 CHAR) | N | 코드 값. 다른 표에 저장되는 값(예: FALLBACK). 관리자가 코드를 더할 때 적는다. 영문 대문자나 숫자로 시작하고 영문 대문자 · 숫자 · 밑줄만 쓴다. 정한 뒤에는 바꾸지 않는다 |
| `code_name` | VARCHAR2(100 CHAR) | N | 화면에 보이는 이름(예: 대체 질문). 그룹 안에서 겹치지 않는다 |
| `description` | VARCHAR2(1000 CHAR) | Y | 어떤 때 쓰는지 |
| `extra_value_1` | VARCHAR2(1000 CHAR) | Y | 추가 내용 1. 코드마다 더 적어 두는 값. 무엇을 적는지는 그룹의 설명을 따른다. 쓰지 않으면 NULL |
| `extra_value_2` | VARCHAR2(1000 CHAR) | Y | 추가 내용 2 |
| `extra_value_3` | VARCHAR2(1000 CHAR) | Y | 추가 내용 3 |
| `badge_tone` | VARCHAR2(20 CHAR) | Y | 배지의 점 색. brand · ok · warn · bad · live · idle · neutral. NULL이면 배지 없이 글자만 보인다 |
| `sort_order` | NUMBER(10) | N | 그룹 안의 순서. 1부터 |
| `is_enabled` | VARCHAR2(1 CHAR) | N | 사용 여부. N 이면 새로 고를 수 없다. 이미 저장된 값의 이름은 그대로 보인다 |
| `created_at` | TIMESTAMP | N | 등록일 |
| `created_by` | VARCHAR2(30 CHAR) | Y | 등록자. 화면에서 코드를 더한 관리자의 사번. 설치 · 배포할 때 넣은 줄은 NULL |
| `updated_at` | TIMESTAMP | Y | 마지막으로 고친 때 |
| `updated_by` | VARCHAR2(30 CHAR) | Y | 마지막으로 고친 사람의 사번 |

- 제약: 기본 키 (`group_code`, `code`), 유니크 (`group_code`, `code_name`), 외래 키 `group_code` → `common_code_group(group_code)`, `CHECK (badge_tone IS NULL OR badge_tone IN (...))`(값은 `brand` · `ok` · `warn` · `bad` · `live` · `idle` · `neutral`), `is_enabled IN ('Y', 'N')`.
- 번호 칸 `id` 를 두지 않는다. 다른 표가 이 표를 번호로 가리키지 않는다.
- 코드 값 · 그룹 코드의 길이는 30자다(2026-12-05 사용자 "니 제안대로 하자"). 서버가 `그룹 코드 + _ + 번호`를 붙이던 때에는 60자, 관리자가 직접 적게 바꾸며 50자(2026-12-03)였다. 코드 값을 그대로 받는 다른 표의 칸(예: 페르소나 배지 색)이 이 길이보다 짧으면 관리자가 더한 긴 코드를 저장하지 못하므로, 다른 코드 칸(30자)과 같게 줄였다. 가장 긴 코드가 13자쯤, 가장 긴 그룹 코드가 28자(`NEW_GRAD_APPLICANT_TYPE_RULE`)다. "그룹 약자_번호"로 붙이는 안은 프로그램이 읽는 코드(`FALLBACK` 등)의 뜻이 안 보이고 12/03 결정("코드도 직접 입력할 수 있도록")을 되돌리므로 택하지 않았다.
- 배지 색의 이름은 화면의 색 이름(`frontend/src/styles/main.css` 의 `tone-*`)과 같다. 다만 `idle` 은 main.css에 `tone-idle` 이 없어 기본 모양인 회색 점으로 그려진다(2026-12-03 확인). `neutral` 은 점 없는 배지다.
- 처음 값: 생성 스크립트에 아직 넣지 않았다(3.59와 같다). 목업의 견본은 코드 73개다. 다만 아래 "배지 색" 그룹은 페르소나가 쓰므로 처음 값을 정해 둔다.

규칙(모두 2026-12-03. "권장안"은 사용자가 권장안대로 정한 것):

1. **코드는 어느 그룹에나 더한다**(2026-12-03 사용자 결정. 처음에는 "추가 가능" 그룹에서만 더하게 했다).
2. **더할 때 코드 값과 이름을 관리자가 적는다**(2026-12-03 사용자 결정 "코드도 직접 입력할 수 있도록". 처음에는 이름만 받고 서버가 `그룹 코드_번호`를 붙였다). 코드 값은 영문 대문자나 숫자로 시작하고 영문 대문자 · 숫자 · 밑줄만 쓴다(30자까지. 숫자로 시작해도 되게 한 것은 **(임시)**). 비면 400 `CODE_REQUIRED` "코드 값을 적어 주세요.", 모양이 틀리면 400 `CODE_INVALID` "코드 값은 영문 대문자나 숫자로 시작하고 영문 대문자 · 숫자 · 밑줄(_)만 쓸 수 있습니다.", 그 그룹에 이미 있으면 409 `CODE_TAKEN` "같은 코드 값이 이 그룹에 이미 있습니다." 그룹의 맨 아래 순서로 들어가고, 사용 여부 `Y`, 배지 색 NULL이다.
3. 이름이 비면 400 `CODE_NAME_REQUIRED` "이름을 적어 주세요.", 그룹 안에서 겹치면 409 `CODE_NAME_TAKEN` "같은 이름의 코드가 이 그룹에 이미 있습니다."
4. **코드 값과 그룹은 고치지 못한다.** 고치는 것은 이름 · 설명 · 추가 내용 · 순서 · 사용 여부다. 사용 여부도 어느 그룹에서나 고친다(2026-12-03 사용자 결정).
5. **지우지 않고 사용을 끈다**(권장안). 지난 기록에 저장된 값의 이름이 계속 보여야 하기 때문이다. 사용을 끈 코드는 새로 고르는 목록에서 빠진다.
6. **배지 색은 화면에서 고치지 않는다**(권장안). 색에는 뜻이 있어(빨강 = 실패, 주황 = 확인할 것) 화면마다 같아야 한다. 설치 · 배포할 때 넣는다. 코드 관리 화면에는 보이지도 않는다(2026-12-03 사용자 지시로 "화면 모양" 열을 뺌). 다른 화면이 배지를 그릴 때 읽는다. 코드 그룹 `BADGE_COLOR`(이름 배지의 색, 아래)는 이와 다르다. 그 색은 추가 내용 1 · 2의 RGB에 있고 관리자가 더하고 고친다. 그 그룹의 코드는 이 표의 `badge_tone` 칸을 쓰지 않는다(NULL).
7. 순서 바꾸기는 그 그룹의 코드 값을 새 순서대로 모두 받아 1부터 다시 매긴다. 받은 목록이 그 그룹의 코드와 다르면 400 `CODE_ORDER_INVALID` "코드 순서가 맞지 않습니다. 다시 읽어 주세요."
8. **추가 내용**은 세 칸이고 칸마다 1,000자까지다. 칸의 이름은 저장하지 않는다(3.59). 화면에는 늘 "추가 내용 1 · 2 · 3"으로 보이고, 목록에는 값이 있는 칸만 보인다. 빈 글은 NULL로 저장한다.
9. 프로그램이 읽는 값(예: 확장자)을 추가 내용에 넣는 그룹은 형식 검사가 필요하다. 검사는 그룹마다 개발할 때 정한다 **(임시)**.
10. 없는 그룹은 404 `CODE_GROUP_NOT_FOUND`, 없는 코드는 404 `CODE_NOT_FOUND`. **더하기 · 고치기 · 순서 바꾸기는 관리자만 한다**(403 `FORBIDDEN`). **읽기는 로그인한 사람 모두** 한다: 면접위원 화면도 코드의 이름 · 색을 붙여야 하기 때문이다(2026-12-03. `db-rules.md` 14절 12번과 맞춤). 어느 그룹을 코드로 둘지는 아직 정하지 않았다(`db-rules.md` 13절 41번).

**코드 그룹 `BADGE_COLOR` — 배지 색(처음 값)**(2026-12-04 사용자 결정, 새 구상 `../20261204/codes.md` 2.12와 같다): 그룹 이름 "배지 색", 설명 "추가 내용 1 = 밝은 화면 RGB, 2 = 어두운 화면 RGB". 페르소나의 이름 배지 색(3.22 `badge_tone`)으로 고른다.

| 순서 | 코드 | 이름 | 추가 내용 1 (밝은 화면 RGB) | 추가 내용 2 (어두운 화면 RGB) |
|---|---|---|---|---|
| 1 | `NAVY` | 남색 | 20 40 160 | 116 148 255 |
| 2 | `GREEN` | 초록 | 4 133 96 | 52 199 148 |
| 3 | `GRAY` | 회색 | 139 149 161 | 112 117 128 |
| 4 | `TEAL` | 청록 | 13 128 140 | 45 190 200 |
| 5 | `SKY` | 하늘 | 2 132 199 | 56 189 248 |
| 6 | `VIOLET` | 보라 | 109 40 217 | 167 139 250 |
| 7 | `PLUM` | 자주 | 147 51 160 | 214 120 220 |
| 8 | `OLIVE` | 올리브 | 101 120 20 | 170 190 70 |
| 9 | `BROWN` | 갈색 | 120 80 50 | 196 150 110 |
| 10 | `SLATE` | 청회색 | 71 85 105 | 148 163 184 |

- 추가 내용 1 · 2는 비어 있거나 0 ~ 255의 수 셋을 빈칸으로 띄운 글이다. 아니면 400 `CODE_EXTRA_INVALID`. 색이 비어 있으면 화면은 회색 점으로 그린다.
- 추가 내용 3은 비워 둔다(목업만 화면 클래스 `tone-*` 를 적는다. 실제 화면은 RGB로 칠한다).
