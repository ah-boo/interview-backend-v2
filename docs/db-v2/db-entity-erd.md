# DSInterview 엔티티 정의와 ERD

> 작성: 2026-12-01 · 고침: 2026-12-02(점검: 영역 사이 연결 맞춤) · 2026-12-03(새 목업 기준: 질문 유형의 대상 조건, 페르소나 칸, 판단 결과 표 / 공통 코드 영역 / 코드 그룹을 화면에서 더함 / 코드 값을 직접 적음 / 신입 채용 시즌 / 질문 준비의 기본 페르소나를 없앰) · 2026-12-04(목업 대조 점검 반영: 면접 평가 엔티티 추가. db-vs-mockup-20261203.md)
>
> 사용자가 정한 엔티티(표)와 그 연결을 영역별로 적는다. 칸과 형식은 상세 설계 때 정한다. 개발 때 쓰는 규칙과 아직 정하지 않은 것은 같은 폴더의 `db-rules.md` 에, 표마다의 칸 · 형식 · 제약(상세 설계)은 `db-design.md` 에 적는다.

## 1. 권한

### 1.1 엔티티

| # | 엔티티 | 이름 | 무엇을 저장하나 | 연결 |
|---|---|---|---|---|
| 1 | 권한 | `permission` | 권한 정보. 예: 관리자, 면접위원 | - |
| 2 | 권한 연결 | `permission_assignment` | 권한을 개인 또는 부서에 연결한 것. 한 줄은 개인과 부서 가운데 하나만 가리킨다 | 권한, 사내 유저, 사내 부서 |
| - | 사내 유저 | `USER` (이미 있는 표) | 사원 정보. 새로 만들지 않고 연결만 한다 | 사내 부서 |
| - | 사내 부서 | `DEPARTMENT` (이미 있는 표) | 부서 정보. 새로 만들지 않고 연결만 한다 | - |

### 1.2 ERD

| 앞 | 뒤 | 관계 |
|---|---|---|
| 권한 | 권한 연결 | 1 : N |
| 사내 유저 | 권한 연결 | 1 : N (개인에게 줄 때, 사번으로 잇는다) |
| 사내 부서 | 권한 연결 | 1 : N (부서에 줄 때, 부서 코드로 잇는다) |
| 사내 부서 | 사내 유저 | 1 : N (사내 표끼리. 부서 코드로 잇는다) |

```
권한
 └ 권한 연결 ─┬ 사내 유저 (개인)
             └ 사내 부서 (부서)
```

```mermaid
erDiagram
    permission ||--o{ permission_assignment : "1 : N"
    USER |o..o{ permission_assignment : "개인 1 : N"
    DEPARTMENT |o..o{ permission_assignment : "부서 1 : N"
    DEPARTMENT ||..o{ USER : "1 : N"
```

## 2. 에이전트 설정

### 2.1 엔티티

| # | 엔티티 | 이름 | 무엇을 저장하나 | 연결 |
|---|---|---|---|---|
| 1 | 유형 | `applicant_type` | 구분별 유형 정보. 예: 신입 - 공채, 경력 - 신입박사 | - |
| 2 | 면접 종류 | `interview_kind` | 유형마다 있는 면접 종류. 면접 종류 하나가 에이전트 하나다 | 유형 |
| 3 | 질문 준비 | `question_generation_setting` | 질문 생성에 필요한 값. 최대 질문 수, 질문마다 예상 꼬리 질문 수, 공통 금지 질문. 기본 페르소나는 없앴다(2026-12-03 사용자 결정 "기본페르소나 지정 부분을 삭제해주고") | 면접 종류 |
| 4 | 질문 유형 | `question_type` | 질문 유형. 질문 생성 기준, 질문 대상(조건에 해당하는 지원자 / 모든 지원자)과 대상 조건 글, 판단이 애매할 때, 마지막으로 테스트한 글 | 질문 준비 |
| 5 | 꼬리 질문 추천 | `follow_up_setting` | 꼬리 질문 추천 설정 | 면접 종류 |
| 6 | 리포트 작성 | `report_setting` | 리포트 작성 설정 | 면접 종류 |
| 7 | 리포트 항목 | `report_item` | 리포트 항목 | 리포트 작성 |

### 2.2 ERD

| 앞 | 뒤 | 관계 |
|---|---|---|
| 유형 | 면접 종류 | 1 : N |
| 면접 종류 | 질문 준비 | 1 : 1 |
| 질문 준비 | 질문 유형 | 1 : N |
| 면접 종류 | 꼬리 질문 추천 | 1 : 1 |
| 면접 종류 | 리포트 작성 | 1 : 1 |
| 리포트 작성 | 리포트 항목 | 1 : N |

```
유형
 └ 면접 종류 (= 에이전트)
    ├ 질문 준비
    │  └ 질문 유형
    ├ 꼬리 질문 추천
    └ 리포트 작성
       └ 리포트 항목
```

```mermaid
erDiagram
    applicant_type ||--o{ interview_kind : "유형 1 : N 면접 종류"
    interview_kind ||--|| question_generation_setting : "1 : 1"
    question_generation_setting ||--o{ question_type : "1 : N"
    interview_kind ||--|| follow_up_setting : "1 : 1"
    interview_kind ||--|| report_setting : "1 : 1"
    report_setting ||--o{ report_item : "1 : N"
```

## 3. 페르소나

### 3.1 엔티티

| # | 엔티티 | 이름 | 무엇을 저장하나 | 연결 |
|---|---|---|---|---|
| 1 | 페르소나 | `persona` | 페르소나 정보. 설명, 면접 스타일(AI 지시문), 질문 길이, 꼬리 질문 가이드, 지침. 모든 면접 종류가 같이 쓴다 | - |

### 3.2 ERD

페르소나는 표 하나만 가진다. 질문 묶음(6절)만 페르소나를 가리킨다. 질문 준비가 가리키던 기본 페르소나는 2026-12-03에 없앴다.

| 앞 | 뒤 | 관계 |
|---|---|---|
| 페르소나 | 질문 묶음(6절) | 1 : N (그 묶음을 만들 때 쓴 페르소나) |

```
페르소나
 └ 질문 묶음 (그 묶음을 만들 때 쓴 페르소나로 가리킴)
```

```mermaid
erDiagram
    persona |o--o{ interview_question_set : "만들 때 쓴 페르소나 1 : N"
```

## 4. 신입 지원자 등록

관리자가 신입 지원자 엑셀 파일 8개(정보 하나 = 파일 하나)를 올려 저장한다.

**신입은 채용 시즌 아래에 있다**(2026-12-03 사용자 결정 "삭제 관리를 위해 채용 마스터를 만들고 하위에 지원자 면접위원을 매칭하는 방식"). 관리자가 채용 시즌을 만들고 그 시즌에 파일을 올린다. 신입 지원자 표와 면접 일정 표(7절)는 모두 채용 시즌을 가리키고, 같은 접수번호가 다른 시즌에 있을 수 있다. 채용 시즌은 진행 중 · 마감 두 상태이고, 진행 중인 시즌은 여럿일 수 있다. 마지막 면접일의 다음 날 자동으로 마감되고, 마감한 지 30일이 지나면 목록에서 숨는다. 지우면 시즌 한 줄에만 삭제 표시를 하고, 그 아래 줄은 그대로 두되 보이지 않는다. 경력에는 채용 시즌이 없다. 규칙은 `db-rules.md` 4절.

### 4.1 엔티티

| # | 엔티티 | 이름 | 무엇을 저장하나 | 연결 |
|---|---|---|---|---|
| 1 | 채용 시즌 | `new_grad_recruitment` | 신입 채용 한 번(사용자는 "채용 마스터"라고 불렀다). 이름 · 연도 · 반기 · 상태(진행 중 · 마감) · 마감한 때와 사람(자동 마감은 사람 없음) · 삭제 유무 · 삭제일(2026-12-03) | - |
| 2 | 올린 기록 | `new_grad_applicant_upload` | 엑셀 파일을 올릴 때마다 한 줄. 어떤 정보 · 파일 이름 · 행 수 · 올린 사람 | 채용 시즌 |
| 3 | 기본사항 | `new_grad_applicant` | 신입 지원자 한 명(채용 시즌마다) | 채용 시즌, 올린 기록 |
| 4 | 학력사항 | `new_grad_applicant_education` | 학력 하나 | 채용 시즌, 올린 기록, 기본사항 |
| 5 | 입력과목 | `new_grad_applicant_course` | 과목 하나 | 채용 시즌, 올린 기록, 기본사항 |
| 6 | 어학및자격 | `new_grad_applicant_certificate` | 어학 · 자격 하나 | 채용 시즌, 올린 기록, 기본사항 |
| 7 | 수상경력 | `new_grad_applicant_award` | 수상 하나 | 채용 시즌, 올린 기록, 기본사항 |
| 8 | 대내외활동 | `new_grad_applicant_activity` | 활동 하나 | 채용 시즌, 올린 기록, 기본사항 |
| 9 | 경력사항 | `new_grad_applicant_career` | 경력 하나 | 채용 시즌, 올린 기록, 기본사항 |
| 10 | 에세이 | `new_grad_applicant_essay` | 지원자 한 명의 에세이 | 채용 시즌, 올린 기록, 기본사항 |

### 4.2 ERD

| 앞 | 뒤 | 관계 |
|---|---|---|
| 채용 시즌 | 올린 기록 · 기본사항 · 학력사항 · 입력과목 · 어학및자격 · 수상경력 · 대내외활동 · 경력사항 · 에세이 | 각각 1 : N (줄마다 어느 채용 시즌의 것인지) |
| 올린 기록 | 기본사항 · 학력사항 · 입력과목 · 어학및자격 · 수상경력 · 대내외활동 · 경력사항 · 에세이 | 각각 1 : N (줄마다 어느 파일에서 왔는지) |
| 기본사항 | 학력사항 · 입력과목 · 어학및자격 · 수상경력 · 대내외활동 · 경력사항 | 각각 0..1 : N (채용 시즌 + 접수번호로 잇는다. 기본사항보다 먼저 올라온 줄은 기본사항이 없을 수 있다) |
| 기본사항 | 에세이 | 0..1 : 0..1 (채용 시즌 + 접수번호로 잇는다. 기본사항이 없을 수 있는 것은 위와 같다) |

```
채용 시즌 (진행 중 · 마감, 삭제 표시)
 └ (올린 기록과 8표 모두) 어느 시즌의 것인지

올린 기록
 └ (8표 모두) 어느 파일에서 왔는지

기본사항 (채용 시즌 + 접수번호)
 ├ 학력사항
 ├ 입력과목
 ├ 어학및자격
 ├ 수상경력
 ├ 대내외활동
 ├ 경력사항
 └ 에세이 (지원자당 하나)
```

```mermaid
erDiagram
    new_grad_recruitment ||--o{ new_grad_applicant_upload : "1 : N"
    new_grad_recruitment ||--o{ new_grad_applicant : "1 : N"
    new_grad_recruitment ||--o{ new_grad_applicant_education : "1 : N"
    new_grad_recruitment ||--o{ new_grad_applicant_course : "1 : N"
    new_grad_recruitment ||--o{ new_grad_applicant_certificate : "1 : N"
    new_grad_recruitment ||--o{ new_grad_applicant_award : "1 : N"
    new_grad_recruitment ||--o{ new_grad_applicant_activity : "1 : N"
    new_grad_recruitment ||--o{ new_grad_applicant_career : "1 : N"
    new_grad_recruitment ||--o{ new_grad_applicant_essay : "1 : N"
    new_grad_applicant_upload ||--o{ new_grad_applicant : "1 : N"
    new_grad_applicant_upload ||--o{ new_grad_applicant_education : "1 : N"
    new_grad_applicant_upload ||--o{ new_grad_applicant_course : "1 : N"
    new_grad_applicant_upload ||--o{ new_grad_applicant_certificate : "1 : N"
    new_grad_applicant_upload ||--o{ new_grad_applicant_award : "1 : N"
    new_grad_applicant_upload ||--o{ new_grad_applicant_activity : "1 : N"
    new_grad_applicant_upload ||--o{ new_grad_applicant_career : "1 : N"
    new_grad_applicant_upload ||--o{ new_grad_applicant_essay : "1 : N"
    new_grad_applicant |o..o{ new_grad_applicant_education : "채용 시즌 + 접수번호 0..1 : N"
    new_grad_applicant |o..o{ new_grad_applicant_course : "채용 시즌 + 접수번호 0..1 : N"
    new_grad_applicant |o..o{ new_grad_applicant_certificate : "채용 시즌 + 접수번호 0..1 : N"
    new_grad_applicant |o..o{ new_grad_applicant_award : "채용 시즌 + 접수번호 0..1 : N"
    new_grad_applicant |o..o{ new_grad_applicant_activity : "채용 시즌 + 접수번호 0..1 : N"
    new_grad_applicant |o..o{ new_grad_applicant_career : "채용 시즌 + 접수번호 0..1 : N"
    new_grad_applicant |o..o| new_grad_applicant_essay : "채용 시즌 + 접수번호 0..1 : 0..1"
```

## 5. 지원자와 면접 연결

지원자를 올리면(신입은 엑셀, 경력은 채용 시스템) 신입 · 경력 공통의 지원자 한 줄과, 그 유형의 면접 종류마다 면접 한 줄을 만든다. 질문 · 사전 리포트 · 면접 방 · 리포트는 신입 · 경력 구분 없이 이 두 표를 가리킨다. 규칙은 `db-rules.md` 5절.

### 5.1 엔티티

| # | 엔티티 | 이름 | 무엇을 저장하나 | 연결 |
|---|---|---|---|---|
| 1 | 공통 지원자 | `applicant` | 지원자 한 명. 구분 · 유형 · 원본 키(신입은 접수번호, 경력은 지원자ID). 신입은 채용 시즌도 가진다(2026-12-03) | 유형(2절), 채용 시즌(4절, 신입만), 신입 기본사항(4절), 경력 기본사항(8절) |
| 2 | 면접 | `interview` | 지원자 한 명의 면접 종류 하나. 면접일은 일정이 들어오면 채운다 | 공통 지원자, 면접 종류(2절) |

### 5.2 ERD

| 앞 | 뒤 | 관계 |
|---|---|---|
| 채용 시즌(4절) | 공통 지원자 | 0..1 : N (신입만 채용 시즌을 가리킨다. 경력은 없다) |
| 신입 기본사항(4절) | 공통 지원자 | 1 : 1 (채용 시즌 + 접수번호로 잇는다) |
| 경력 기본사항(8절) | 공통 지원자 | 1 : 0..1 (지원자ID로 잇는다. 경력유형을 모르면 공통 지원자를 만들지 않는다) |
| 유형(2절) | 공통 지원자 | 1 : N |
| 공통 지원자 | 면접 | 1 : N (그 유형의 면접 종류 수만큼) |
| 면접 종류(2절) | 면접 | 1 : N |

```
신입 기본사항 (채용 시즌 + 접수번호) ─┐
경력 기본사항 (지원자ID) ─┴▶ 공통 지원자 ◀── 유형
                              └ 면접 ◀── 면접 종류
                                 예) 공채 지원자 한 명 → 면접 2줄 (인성 · 직무)
```

```mermaid
erDiagram
    new_grad_recruitment |o--o{ applicant : "신입만 0..1 : N"
    new_grad_applicant ||..|| applicant : "채용 시즌 + 접수번호 1 : 1"
    experienced_applicant ||..o| applicant : "지원자ID 1 : 0..1"
    applicant_type ||--o{ applicant : "1 : N"
    applicant ||--o{ interview : "1 : N"
    interview_kind ||--o{ interview : "1 : N"
```

## 6. 사전 리포트와 면접 질문

사전 리포트는 지원자마다 만들고, 질문을 만들 때 그 사전 리포트를 함께 본다. 면접마다 시스템이 기본 질문을 만들고, 면접위원은 다른 페르소나로 질문을 다시 만들 수 있다. 다시 만든 질문은 그 면접위원에게만 보인다. 기본 질문과 다시 만든 질문을 같은 두 표에 담고, 질문 묶음의 "만든 쪽"으로 나눈다. 기본 묶음을 만들 때는 질문 유형마다 대상 조건에 해당하는지 판단한 결과를 남긴다(2026-12-03 사용자 결정). 규칙은 `db-rules.md` 6절.

### 6.1 엔티티

| # | 엔티티 | 이름 | 무엇을 저장하나 | 연결 |
|---|---|---|---|---|
| 1 | 사전 리포트 | `pre_interview_report` | 지원자 한 명의 사전 리포트 한 번. 내용 · 만든 때 · 쓴 AI 모델 · 다시 만든 사람 · 다시 만든 까닭(예: 바뀐 첨부파일), 지금 쓰는지(Y/N) | 공통 지원자(5절) |
| 2 | 질문 묶음 | `interview_question_set` | 한 번 만든 질문 한 벌. 만든 쪽(기본 / 면접위원), 면접위원 사번(기본이면 NULL), 페르소나, 그때 쓴 사전 리포트, 목표 질문 수, 결과, 쓴 AI 모델, 지금 쓰는지(Y/N), 다시 만든 범위(전체 / 고른 질문만)와 바탕 묶음(2026-12-03) | 면접(5절), 페르소나(3절), 사전 리포트, `USER`(1절, 사번) |
| 3 | 면접 질문 | `interview_question` | 질문 하나. 질문 유형 · 순서 · 참고한 지원자 정보 · 대체 질문 여부. 예상 꼬리 질문이면 어느 질문의 꼬리인지. 고른 질문만 다시 만들 때 바탕 묶음에서 옮겨 적은 줄이면 그 줄(2026-12-03) | 질문 묶음, 질문 유형(2절) |
| 4 | 판단 결과 | `question_type_judgment` | 기본 묶음 × 질문 유형마다 하나. 해당 · 해당 없음 · 판단 불가 · 값 불일치, 근거, 질문을 만들었는지. 판단한 때의 질문 유형 이름 · 대상 조건 글 | 질문 묶음, 질문 유형(2절) |

### 6.2 ERD

| 앞 | 뒤 | 관계 |
|---|---|---|
| 공통 지원자(5절) | 사전 리포트 | 1 : N (다시 만들 때마다 한 줄) |
| 사전 리포트 | 질문 묶음 | 1 : N (그 묶음을 만들 때 쓴 사전 리포트) |
| 면접(5절) | 질문 묶음 | 1 : N (기본 묶음 + 면접위원마다의 묶음, 다시 만들 때마다 한 줄) |
| 페르소나(3절) | 질문 묶음 | 1 : N (그 묶음을 만들 때 쓴 페르소나) |
| `USER`(1절) | 질문 묶음 | 1 : N (면접위원 묶음만, 사번으로 잇는다. 기본 묶음은 NULL) |
| 질문 묶음 | 면접 질문 | 1 : N |
| 질문 유형(2절) | 면접 질문 | 1 : N |
| 면접 질문 | 면접 질문 | 1 : N (예상 꼬리 질문이 위 질문을 가리킨다) |
| 질문 묶음 | 판단 결과 | 1 : N (기본 묶음만, 질문 유형마다 한 줄) |
| 질문 유형(2절) | 판단 결과 | 1 : N |

```
공통 지원자
 ├ 사전 리포트 (지원자마다, 다시 만들면 한 줄 더)
 └ 면접

면접
 └ 질문 묶음 ◀── 페르소나, 사전 리포트 (그때 쓴 것)
    ├ 기본 묶음      : 시스템이 만듦, 면접마다
    │  └ 판단 결과 ◀── 질문 유형 (질문 유형마다 해당하는지)
    └ 면접위원 묶음  : 면접위원이 다시 만듦, 면접위원마다 ◀── USER (사번)
       └ 면접 질문 ◀── 질문 유형
          └ 예상 꼬리 질문 (같은 표)
```

```mermaid
erDiagram
    applicant ||--o{ pre_interview_report : "1 : N"
    pre_interview_report |o--o{ interview_question_set : "1 : N"
    interview ||--o{ interview_question_set : "1 : N"
    persona |o--o{ interview_question_set : "1 : N"
    USER |o..o{ interview_question_set : "면접위원 사번 1 : N"
    interview_question_set ||--o{ interview_question : "1 : N"
    question_type |o--o{ interview_question : "1 : N"
    interview_question |o--o{ interview_question : "예상 꼬리 질문 1 : N"
    interview_question_set ||--o{ question_type_judgment : "기본 묶음 1 : N"
    interview_question_set |o--o{ interview_question_set : "바탕 묶음 1 : N"
    interview_question |o--o{ interview_question : "옮겨 적은 줄 1 : N"
    question_type |o--o{ question_type_judgment : "1 : N"
```

## 7. 면접 일정 (신입)

관리자가 신입 면접 일정 엑셀 두 개(지원자 일정 · 면접위원 일정)를 올리고, 화면에서 조를 고친다. 일정이 들어오면 면접(5절)의 면접일을 채우고, 면접 × 면접위원과 면접위원 권한(1절)을 만든다. 면접 × 면접위원은 경력도 같이 쓴다(경력 일정은 10절). 일정 표 넷은 채용 시즌(4절) 아래에 있어 조는 (채용 시즌, 면접 종류, 조 코드)로 가리고, 다른 시즌은 같은 조 코드를 다시 쓴다(2026-12-03). 규칙은 `db-rules.md` 7절.

### 7.1 엔티티

| # | 엔티티 | 이름 | 무엇을 저장하나 | 연결 |
|---|---|---|---|---|
| 1 | 일정 올린 기록 | `new_grad_schedule_upload` | 일정 파일을 올리거나 조를 고칠 때마다 한 줄. 면접 종류(인성 / 직무) · 파일 종류(지원자 일정 / 면접위원 일정 / 조 고치기) · 파일 이름 · 한 사람 | 채용 시즌(4절) |
| 2 | 평가위원조 | `new_grad_interviewer_group` | 조 하나. 면접 종류 · 조 코드 · 면접일. 인성 면접과 직무 면접은 조가 따로라 같은 조 코드가 면접 종류마다 있다(2026-12-03). 시즌의 조 가운데 가장 늦은 면접일이 그 시즌의 마지막 면접일이다(자동 마감의 기준) | 채용 시즌(4절), 일정 올린 기록 |
| 3 | 지원자 일정 | `new_grad_applicant_schedule` | 지원자 한 명이 어느 조, 몇 번째(평가조), 오전/오후인지 | 채용 시즌(4절), 평가위원조, 신입 기본사항(4절, 접수번호), 일정 올린 기록 |
| 4 | 면접위원 일정 | `new_grad_interviewer_schedule` | 면접위원 한 명이 어느 조에 들었는지. 사번 · 녹스아이디 | 채용 시즌(4절), 평가위원조, `USER`(1절, 사번), 일정 올린 기록 |
| 5 | 면접 × 면접위원 | `interview_interviewer` | 면접 한 건에 들어가는 면접위원 한 명. 신입 · 경력 공통 | 면접(5절), `USER`(1절, 사번) |

### 7.2 ERD

| 앞 | 뒤 | 관계 |
|---|---|---|
| 채용 시즌(4절) | 일정 올린 기록 · 평가위원조 · 지원자 일정 · 면접위원 일정 | 각각 1 : N (줄마다 어느 채용 시즌의 것인지) |
| 일정 올린 기록 | 평가위원조 · 지원자 일정 · 면접위원 일정 | 각각 1 : N (줄마다 어느 올리기에서 왔는지) |
| 평가위원조 | 지원자 일정 | 1 : N (채용 시즌 + 면접 종류 + 조 코드로 잇는다) |
| 평가위원조 | 면접위원 일정 | 1 : N (채용 시즌 + 면접 종류 + 조 코드로 잇는다) |
| 신입 기본사항(4절) | 지원자 일정 | 0..1 : 0..1 (채용 시즌 + 접수번호로 잇는다. 일정에만 있는 접수번호도 받는다) |
| `USER`(1절) | 면접위원 일정 | 1 : N (사번으로 잇는다) |
| 면접(5절) | 면접 × 면접위원 | 1 : N |
| `USER`(1절) | 면접 × 면접위원 | 1 : N (사번으로 잇는다) |

```
채용 시즌(4절)
 └ 일정 올린 기록 · 평가위원조 · 지원자 일정 · 면접위원 일정 (모두 시즌 아래)

일정 올린 기록
평가위원조 (면접 종류 · 조 코드 · 면접일)  ※ 인성 A1 과 직무 A1 은 다른 조. 다른 시즌의 A1 도 다른 조
 ├ 지원자 일정 (접수번호 · 평가조 · 오전/오후) ──▶ 면접(5절)의 면접일을 채움
 └ 면접위원 일정 (사번 · 녹스아이디)            ──▶ 면접 × 면접위원, 면접위원 권한(1절)을 만듦

면접 (지원자 × 면접 종류)
 └ 면접 × 면접위원 ◀── USER (사번)
    예) 홍길동 × 인성 + 김위원(인성 A1 조) / 홍길동 × 직무 + 박위원(직무 C3 조)
```

```mermaid
erDiagram
    new_grad_recruitment ||--o{ new_grad_schedule_upload : "1 : N"
    new_grad_recruitment ||--o{ new_grad_interviewer_group : "1 : N"
    new_grad_recruitment ||--o{ new_grad_applicant_schedule : "1 : N"
    new_grad_recruitment ||--o{ new_grad_interviewer_schedule : "1 : N"
    new_grad_schedule_upload ||--o{ new_grad_interviewer_group : "1 : N"
    new_grad_schedule_upload ||--o{ new_grad_applicant_schedule : "1 : N"
    new_grad_schedule_upload ||--o{ new_grad_interviewer_schedule : "1 : N"
    new_grad_interviewer_group ||..o{ new_grad_applicant_schedule : "채용 시즌 + 면접 종류 + 조 코드 1 : N"
    new_grad_interviewer_group ||..o{ new_grad_interviewer_schedule : "채용 시즌 + 면접 종류 + 조 코드 1 : N"
    new_grad_applicant |o..o| new_grad_applicant_schedule : "채용 시즌 + 접수번호 0..1 : 0..1"
    USER ||..o{ new_grad_interviewer_schedule : "사번 1 : N"
    interview ||--o{ interview_interviewer : "1 : N"
    USER ||..o{ interview_interviewer : "사번 1 : N"
```

## 8. 경력 지원자 등록

관리자가 "지원자 정보 가져오기"를 누르면 서버가 채용 시스템 API에서 지원자 정보 전체를 받아 온다(면접 일정도 함께 온다. 일정은 10절). 받을 때마다 지난번에 받은 것과 지문으로 견주어 새로 온 · 바뀐 · 그대로인 · 빠진 지원자를 가린다. 첨부파일은 원본 파일을 받아 우리 시스템이 글자를 뽑는다. 규칙은 `db-rules.md` 8절.

### 8.1 엔티티

| # | 엔티티 | 이름 | 무엇을 저장하나 | 연결 |
|---|---|---|---|---|
| 1 | 가져온 기록 | `experienced_applicant_import` | 가져오기 한 번. 때 · 한 사람 · 성공/실패와 까닭 · 새로 옴 / 바뀜 / 그대로 / 빠짐 / 잠김(면접일 지남) 수 | - (다른 표와 잇지 않는다) |
| 2 | 경력 기본사항 | `experienced_applicant` | 경력 지원자 한 명. 받은 칸 + 지원자 정보 지문 · 마지막으로 받은 때 | 공통 지원자(5절) |
| 3 | 학력 | `experienced_applicant_education` | 학력 하나 | 경력 기본사항 |
| 4 | 기업 경력 | `experienced_applicant_work_career` | 기업 경력 하나 | 경력 기본사항 |
| 5 | 연구 경력 | `experienced_applicant_research_career` | 연구 경력 하나 | 경력 기본사항 |
| 6 | 어학 · 자격 | `experienced_applicant_language_certificate` | 어학 · 자격 하나 | 경력 기본사항 |
| 7 | 활동 | `experienced_applicant_activity` | 면담 · 지원활동 하나 | 경력 기본사항 |
| 8 | 첨부파일 | `experienced_applicant_attachment` | 첨부파일 하나. 문서 종류 · 파일 이름 · 크기 · 파일 지문 · 원본 위치 + 마지막 추출 결과(방법 · 결과 · 글자 수 · 뽑힌 글 · 회차 · 추출한 때 · 사람) | 경력 기본사항 |

### 8.2 ERD

| 앞 | 뒤 | 관계 |
|---|---|---|
| 경력 기본사항 | 학력 · 기업 경력 · 연구 경력 · 어학 · 자격 · 활동 · 첨부파일 | 각각 1 : N (지원자ID로 잇는다) |
| 경력 기본사항 | 공통 지원자(5절) | 1 : 0..1 (지원자ID로 잇는다. 경력유형을 모르면 공통 지원자를 만들지 않는다) |
| 가져온 기록 | - | 잇지 않는다 |

```
가져온 기록 (가져오기 한 번마다, 다른 표와 잇지 않음)

경력 기본사항 (지원자ID, 지원자 정보 지문) ──▶ 공통 지원자(5절)
 ├ 학력
 ├ 기업 경력
 ├ 연구 경력
 ├ 어학 · 자격
 ├ 활동
 └ 첨부파일 (파일 지문, 원본 위치, 마지막 추출 결과)
```

```mermaid
erDiagram
    experienced_applicant ||..o{ experienced_applicant_education : "지원자ID 1 : N"
    experienced_applicant ||..o{ experienced_applicant_work_career : "지원자ID 1 : N"
    experienced_applicant ||..o{ experienced_applicant_research_career : "지원자ID 1 : N"
    experienced_applicant ||..o{ experienced_applicant_language_certificate : "지원자ID 1 : N"
    experienced_applicant ||..o{ experienced_applicant_activity : "지원자ID 1 : N"
    experienced_applicant ||..o{ experienced_applicant_attachment : "지원자ID 1 : N"
    experienced_applicant ||..o| applicant : "지원자ID 1 : 0..1"
```

## 9. 경력 지원자와 면접 질문 연결

경력 지원자를 가져오면 신입과 같이 공통 지원자와 "그 유형의 면접 종류마다" 면접 줄을 만든다(5절). 순서는 가져오기 → 첨부파일 추출 → 사전 리포트 → 질문이다. 사전 리포트를 만들 때 어떤 첨부파일의 몇 회차 추출을 썼는지(또는 쓰지 못했는지) 남긴다. 질문은 신입과 같이 질문 묶음 → 면접 질문으로 들어간다(6절). 규칙은 `db-rules.md` 9절.

### 9.1 엔티티

| # | 엔티티 | 이름 | 무엇을 저장하나 | 연결 |
|---|---|---|---|---|
| 1 | 사전 리포트 × 첨부파일 | `pre_interview_report_attachment` | 사전 리포트 하나가 첨부파일 하나를 어떻게 썼는지. 쓴 추출 회차, 또는 쓰지 못함(실패 · 글자 적음) | 사전 리포트(6절), 첨부파일(8절) |

### 9.2 ERD

| 앞 | 뒤 | 관계 |
|---|---|---|
| 경력 기본사항(8절) | 공통 지원자(5절) | 1 : 0..1 (지원자ID로 잇는다. 경력유형을 모르면 만들지 않는다) |
| 공통 지원자(5절) | 면접(5절) | 1 : N (그 유형의 면접 종류마다) |
| 공통 지원자(5절) | 사전 리포트(6절) | 1 : N |
| 사전 리포트(6절) | 사전 리포트 × 첨부파일 | 1 : N (그 지원자의 첨부파일마다 한 줄) |
| 첨부파일(8절) | 사전 리포트 × 첨부파일 | 0..1 : N (파일이 없어지면 첨부파일 칸을 비우고 파일 이름만 남긴다) |
| 사전 리포트(6절) | 질문 묶음(6절) | 1 : N (그 묶음을 만들 때 쓴 사전 리포트) |
| 면접(5절) | 질문 묶음(6절) | 1 : N (기본 묶음 + 면접위원마다의 묶음) |
| 질문 묶음(6절) | 면접 질문(6절) | 1 : N |
| 면접 질문(6절) | 면접 질문(6절) | 1 : N (예상 꼬리 질문) |

```
경력 기본사항 ──▶ 공통 지원자 ──▶ 면접 (그 유형의 면접 종류마다)
                     │                └ 질문 묶음 ──▶ 그때 쓴 사전 리포트
                     │                   └ 면접 질문
                     │                      └ 예상 꼬리 질문 (같은 표)
                     └ 사전 리포트
                          └ 사전 리포트 × 첨부파일 ◀── 첨부파일 (쓴 회차 / 쓰지 못함)
```

```mermaid
erDiagram
    experienced_applicant ||..o| applicant : "지원자ID 1 : 0..1"
    applicant ||--o{ interview : "1 : N"
    applicant ||--o{ pre_interview_report : "1 : N"
    pre_interview_report ||--o{ pre_interview_report_attachment : "1 : N"
    experienced_applicant_attachment |o--o{ pre_interview_report_attachment : "0..1 : N"
    pre_interview_report |o--o{ interview_question_set : "1 : N"
    interview ||--o{ interview_question_set : "1 : N"
    interview_question_set ||--o{ interview_question : "1 : N"
    interview_question |o--o{ interview_question : "예상 꼬리 질문 1 : N"
```

## 10. 면접 일정 (경력)

경력 면접 일정은 지원자 정보를 가져올 때 채용 시스템에서 함께 들어오고, 우리 화면에서는 보기만 한다. 일정 한 건에 지원자 한 명과 면접위원 여러 명이 이어진다. 원본은 경력 일정 표에 두고, 공통 표(면접, 면접 × 면접위원)를 여기서 채운다. 규칙은 `db-rules.md` 10절.

### 10.1 엔티티

| # | 엔티티 | 이름 | 무엇을 저장하나 | 연결 |
|---|---|---|---|---|
| 1 | 경력 면접 일정 | `experienced_interview_schedule` | 채용 시스템이 준 면접 한 건. 면접ID · 면접 종류 코드 · 면접일 · 시작/끝 시각 · 장소 | 경력 기본사항(8절, 지원자ID), 면접(5절) |
| 2 | 경력 면접 일정 × 면접위원 | `experienced_interview_schedule_interviewer` | 그 면접 한 건에 들어가는 면접위원 한 명. 사번 · 녹스아이디 | 경력 면접 일정, `USER`(1절, 사번) |

### 10.2 ERD

| 앞 | 뒤 | 관계 |
|---|---|---|
| 경력 기본사항(8절) | 경력 면접 일정 | 1 : N (지원자ID로 잇는다) |
| 경력 면접 일정 | 경력 면접 일정 × 면접위원 | 1 : N |
| `USER`(1절) | 경력 면접 일정 × 면접위원 | 1 : N (사번으로 잇는다) |
| 경력 면접 일정 | 면접(5절) | 0..1 : 0..1 (지원자 + 면접 종류가 같은 면접 줄을 찾아 그 면접 번호를 가리키고, 면접일을 채운다. 맞는 면접 줄이 없는 일정, 일정이 없는 면접이 있을 수 있다) |
| 면접(5절) | 면접 × 면접위원(7절) | 1 : N (일정의 면접위원으로 채운다) |

```
경력 기본사항 (지원자ID)
 └ 경력 면접 일정 (면접ID · 면접 종류 · 면접일 · 시각 · 장소)
    ├ 경력 면접 일정 × 면접위원 (사번 · 녹스아이디) ◀── USER
    └──▶ 면접(5절) : 지원자 × 그 면접 종류인 줄에 면접일을 채움
            └ 면접 × 면접위원(7절) : 일정의 면접위원으로 채움 → 면접위원 권한(1절)
```

```mermaid
erDiagram
    experienced_applicant ||..o{ experienced_interview_schedule : "지원자ID 1 : N"
    experienced_interview_schedule ||--o{ experienced_interview_schedule_interviewer : "1 : N"
    USER ||..o{ experienced_interview_schedule_interviewer : "사번 1 : N"
    experienced_interview_schedule |o--o| interview : "면접일을 채움 0..1 : 0..1"
    interview ||--o{ interview_interviewer : "1 : N"
```

## 11. 면접 진행 (면접 방)

경력 면접은 면접위원이 면접 방을 열어 진행한다. 면접 AI를 쓰는 면접이면 말을 받아 적고 실시간 꼬리 질문을 추천한다. 받아 적은 말과 추천은 면접위원 모두가 같이 보고, 채택 · 물었음 · 메모는 면접위원마다 따로다. 신입은 조 면접이라 면접 방이 없다. 규칙은 `db-rules.md` 11절.

### 11.1 엔티티

| # | 엔티티 | 이름 | 무엇을 저장하나 | 연결 |
|---|---|---|---|---|
| 1 | 면접 방 | `interview_session` | 면접 한 건의 방 하나. 상태(만듦 · 진행 중 · 끝남), 시작 · 끝 때와 누른 사람, 마이크를 맡은 면접위원(메인 면접위원) | 면접(5절), `USER`(1절, 사번) |
| 2 | 받아 적은 말 | `interview_utterance` | 말 한 토막. 순번 · 때 · 글 · 말한 사람 · 어느 질문에 대한 말인지 | 면접 방, 면접 질문(6절) |
| 3 | 실시간 꼬리 질문 추천 | `follow_up_recommendation` | 추천 하나. 보고 만든 말, 이어 묻는 질문, 글, 까닭, 출처(미리 만든 예상 꼬리 질문 / 답변에서 새로 만듦). 미리 만든 것이면 그 예상 꼬리 질문 | 면접 방, 받아 적은 말, 면접 질문(6절) |
| 4 | 꼬리 질문 채택 | `follow_up_adoption` | 면접위원 한 명이 추천 하나를 채택해 자기 질문 목록에 넣은 것. 채택 방법(눌러서 / 말로 물어 저절로) | 꼬리 질문 추천, `USER`(1절, 사번) |
| 5 | 물었음 표시 | `question_asked_mark` | 면접위원 한 명이 질문 하나에 "물었음"을 표시한 것. 면접 질문 또는 꼬리 질문 추천 가운데 하나를 가리킨다. 그때의 말 순번 | 면접 질문(6절) 또는 꼬리 질문 추천, `USER`(1절, 사번) |
| 6 | 면접위원 메모 | `interviewer_memo` | 면접위원 한 명이 면접 한 건에 남긴 메모 | 면접(5절), `USER`(1절, 사번) |
| 7 | 면접 평가 | `interview_evaluation` | 경력 면접위원 한 명이 면접이 끝난 뒤 리포트 항목 하나마다 적은 평가 글. 그때의 항목 이름 · 순서를 옮겨 적는다(2026-12-03 사용자 결정. 4차 미팅의 "평가 제외"를 바꿨다) | 면접(5절), 리포트 항목(3절), `USER`(1절, 사번) |

### 11.2 ERD

| 앞 | 뒤 | 관계 |
|---|---|---|
| 면접(5절) | 면접 방 | 1 : 0..1 (경력만) |
| `USER`(1절) | 면접 방 | 1 : N (메인 면접위원, 사번으로 잇는다) |
| 면접 방 | 받아 적은 말 | 1 : N |
| 면접 질문(6절) | 받아 적은 말 | 0..1 : N (어느 질문에 대한 말인지. 모르면 없음) |
| 면접 방 | 꼬리 질문 추천 | 1 : N |
| 받아 적은 말 | 꼬리 질문 추천 | 0..1 : N (보고 만든 말) |
| 면접 질문(6절) | 꼬리 질문 추천 | 0..1 : N (이어 묻는 질문 / 미리 만든 예상 꼬리 질문) |
| 꼬리 질문 추천 | 꼬리 질문 채택 | 1 : N (면접위원마다) |
| `USER`(1절) | 꼬리 질문 채택 | 1 : N (사번으로 잇는다) |
| 면접 질문(6절) | 물었음 표시 | 0..1 : N (준비된 질문 · 예상 꼬리 질문) |
| 꼬리 질문 추천 | 물었음 표시 | 0..1 : N (답변에서 만든 꼬리 질문). 물었음 표시 한 줄은 둘 가운데 하나만 가리킨다 |
| `USER`(1절) | 물었음 표시 | 1 : N (사번으로 잇는다) |
| 면접(5절) | 면접위원 메모 | 1 : N (면접위원마다 하나) |
| `USER`(1절) | 면접위원 메모 | 1 : N (사번으로 잇는다) |
| 면접(5절) | 면접 평가 | 1 : N (면접위원 × 리포트 항목마다 하나) |
| 리포트 항목(3절) | 면접 평가 | 0..1 : N (항목을 지우면 없음. 그때의 이름이 남는다) |
| `USER`(1절) | 면접 평가 | 1 : N (사번으로 잇는다) |

```
면접(5절)
 ├ 면접 방 (경력, 0..1) ◀── USER (메인 면접위원)
 │  ├ 받아 적은 말 ──▶ 면접 질문 (어느 질문에 대한 말)
 │  └ 꼬리 질문 추천 ──▶ 받아 적은 말 (보고 만든 말), 면접 질문 (이어 묻는 질문)
 │     └ 꼬리 질문 채택 (면접위원마다) ◀── USER
 ├ 면접위원 메모 (면접위원마다) ◀── USER
 └ 면접 평가 (면접위원 × 리포트 항목마다) ◀── USER, ──▶ 리포트 항목

물었음 표시 (면접위원마다) ◀── USER
 └──▶ 면접 질문 또는 꼬리 질문 추천 (둘 가운데 하나)
```

```mermaid
erDiagram
    interview ||--o| interview_session : "1 : 0..1"
    USER |o..o{ interview_session : "메인 면접위원 사번 1 : N"
    interview_session ||--o{ interview_utterance : "1 : N"
    interview_question |o--o{ interview_utterance : "어느 질문에 대한 말 0..1 : N"
    interview_session ||--o{ follow_up_recommendation : "1 : N"
    interview_utterance |o--o{ follow_up_recommendation : "보고 만든 말 0..1 : N"
    interview_question |o--o{ follow_up_recommendation : "이어 묻는 질문 0..1 : N"
    follow_up_recommendation ||--o{ follow_up_adoption : "1 : N"
    USER ||..o{ follow_up_adoption : "사번 1 : N"
    interview_question |o--o{ question_asked_mark : "준비된 질문 0..1 : N"
    follow_up_recommendation |o--o{ question_asked_mark : "답변에서 만든 꼬리 질문 0..1 : N"
    USER ||..o{ question_asked_mark : "사번 1 : N"
    interview ||--o{ interviewer_memo : "1 : N"
    USER ||..o{ interviewer_memo : "사번 1 : N"
    interview ||--o{ interview_evaluation : "1 : N"
    report_item |o--o{ interview_evaluation : "0..1 : N"
    USER ||..o{ interview_evaluation : "사번 1 : N"
```

## 12. 면접 뒤

경력 면접 방이 끝나면 서버가 AI 리포트를 만들고, 다 만들면 그 면접의 면접위원마다 메일로 보낸다. 실패하면 서버가 다시 시도한다. 리포트 내용은 사전 리포트처럼 한 칸으로 받는다. 규칙은 `db-rules.md` 12절.

### 12.1 엔티티

| # | 엔티티 | 이름 | 무엇을 저장하나 | 연결 |
|---|---|---|---|---|
| 1 | AI 리포트 | `interview_report` | 면접 한 건의 리포트. 내용(한 줄 제목 · 전체 의견 · 리포트 항목마다 잘 드러남 · 미흡 · 확인 안 됨 · 인용을 한 칸에), 참고한 질문 수, 쓴 AI 모델, 상태(대기 · 만드는 중 · 다시 시도 예정 · 만들어짐 · 실패 · 만들지 않음), 시도 횟수, 다음 시도 때, 실패 까닭 | 면접(5절) |
| 2 | 메일 발송 | `mail_delivery` | 면접위원 한 명에게 보내는 리포트 메일. 그때의 받는 주소, 상태, 시도 횟수, 다음 시도 때, 실패 까닭, 보낸 때 | AI 리포트, `USER`(1절, 사번) |

### 12.2 ERD

| 앞 | 뒤 | 관계 |
|---|---|---|
| 면접(5절) | AI 리포트 | 1 : 0..1 (경력만) |
| AI 리포트 | 메일 발송 | 1 : N (면접 × 면접위원(7절)의 면접위원마다) |
| `USER`(1절) | 메일 발송 | 1 : N (받는 면접위원, 사번으로 잇는다) |

```
면접(5절)
 └ AI 리포트 (0..1, 내용은 한 칸)
    └ 메일 발송 (면접위원마다) ◀── USER (받는 면접위원)
```

```mermaid
erDiagram
    interview ||--o| interview_report : "1 : 0..1"
    interview_report ||--o{ mail_delivery : "1 : N"
    USER ||..o{ mail_delivery : "받는 면접위원 사번 1 : N"
```

## 13. 공통 코드

화면과 프로그램에 박혀 있던 값(상태 · 구분 · 고르는 목록)을 코드로 꺼내 한곳에서 관리한다(2026-12-03 사용자 결정). 모든 영역이 같이 쓴다. 다른 표는 코드 값을 글자로 저장할 뿐 이 표들을 가리키지 않는다. 시스템 관리 > 코드 관리 탭에서 관리자가 코드 그룹을 더하고, 어느 그룹에나 코드를 더하고 고친다(2026-12-03 사용자 결정). 규칙은 `db-rules.md` 14절이다(그 문서의 13절은 "아직 정하지 않은 것"이라 번호가 하나 다르다).

### 13.1 엔티티

| # | 엔티티 | 이름 | 무엇을 저장하나 | 연결 |
|---|---|---|---|---|
| 1 | 코드 그룹 | `common_code_group` | 값 목록 하나(예: 질문 생성 결과, 추출 결과). 그룹 코드 · 이름 · 설명. 관리자가 화면에서 더한다 | - |
| 2 | 코드 | `common_code` | 그룹 안의 값 하나. 코드 값 · 이름 · 설명 · 추가 내용 세 칸 · 배지 색 · 순서 · 사용 여부 | 코드 그룹(그룹 코드) |

### 13.2 ERD

| 앞 | 뒤 | 관계 |
|---|---|---|
| 코드 그룹 | 코드 | 1 : N (그룹 코드로 잇는다. 번호 칸이 없다) |

```
코드 그룹 (그룹 코드)
 └ 코드 (그룹 코드 + 코드 값, 추가 내용 1 · 2 · 3)
```

```mermaid
erDiagram
    common_code_group ||--o{ common_code : "그룹 코드 1 : N"
```
