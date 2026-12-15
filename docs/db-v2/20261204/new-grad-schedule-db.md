# 신입 면접 일정 DB(새 구상)

> **지난 설계 기록(2026-12-15)**: 이 문서는 그때 정한 것과 이유의 기록이다. 그 뒤에 바뀐 것이 모두 반영돼 있지는 않다. 지금 DB 의 모양은 `docs/db-spec-oracle.md`(명세) · `docs/database.md`(결정) · `db/oracle/schema.sql` 을 본다.
>
> 작성: 2026-12-04 · 브랜치 `db-review-20261204` · 기준: 사용자가 준 업로드 항목 목록(`upload-items.md` "면접" 절)과 `../20261201/db-design.md` 3.31 ~ 3.34
>
> 표별 칸(3절)과 생성 스크립트(`new-grad-schedule-db.sql`)는 `tools/db/build-newgrad-schedule-20261204.js` 가 한 곳에서 만든다. 칸을 바꿀 때는 그 스크립트를 고치고 `node tools/db/build-newgrad-schedule-20261204.js` 를 돌린다.
>
> **표시**: **(결정)** 사용자가 정한 것 · **(권장)** 확인받지 않은 내 권장 · **(임시)** 내가 임의로 정한 것 · **(확인 필요)** 파일 항목의 뜻을 아직 모르는 것.

## 1. 구성

신입 면접 일정은 표 **3개**다. 2026-12-04 권장안(표 4개)으로 정했다가, 같은 날 사용자 지시 "일정 올린 기록 테이블은 삭제하자"로 일정 올린 기록 표를 뺐다 **(결정)**. 모두 채용 시즌(`new_grad_recruitment`, `new-grad-db.md` 3.1) 아래에 있다.

| # | 표 | 화면 이름 | 채우는 것 | 키 |
|---|---|---|---|---|
| 1 | `new_grad_interviewer_group` | 평가위원조 | 조 하나에 한 줄 | (시즌, 면접 종류, 조 코드) |
| 2 | `new_grad_applicant_schedule` | 지원자 일정 | 임원면접(지원자) 파일 · 조 고치기 | (시즌, 면접 종류, 접수번호) |
| 3 | `new_grad_interviewer_schedule` | 면접위원 일정 | 면접위원(면접관) 파일 · 조 고치기 | (시즌, 면접 종류, 조 코드, 사번) |

```mermaid
erDiagram
    new_grad_recruitment ||--o{ new_grad_interviewer_group : "recruitment_id"
    new_grad_interviewer_group ||..o{ new_grad_applicant_schedule : "시즌 · 면접 종류 · 조 코드"
    new_grad_interviewer_group ||..o{ new_grad_interviewer_schedule : "시즌 · 면접 종류 · 조 코드"
    new_grad_applicant ||..o{ new_grad_applicant_schedule : "시즌 · 접수번호"

    new_grad_interviewer_group {
        VARCHAR2 recruitment_id PK, FK
        VARCHAR2 interview_kind_code PK
        VARCHAR2 group_code PK "평가위원조"
        TIMESTAMP interview_at "면접일"
    }
    new_grad_applicant_schedule {
        VARCHAR2 recruitment_id PK, FK
        VARCHAR2 interview_kind_code PK
        VARCHAR2 applicant_number PK "접수번호"
        VARCHAR2 group_code "평가위원조"
        NUMBER interview_order "평가조"
        VARCHAR2 time_slot "시각 오전 · 오후"
    }
    new_grad_interviewer_schedule {
        VARCHAR2 recruitment_id PK, FK
        VARCHAR2 interview_kind_code PK
        VARCHAR2 group_code PK "평가위원조"
        VARCHAR2 employee_number PK "사번"
        VARCHAR2 knox_id
    }
```

실선은 외래 키, 점선은 외래 키 없이 글자로 잇는다. 그림에는 주요 칸만 적었다. 모든 표에 끝 다섯 칸(삭제 유무 · 등록아이디 · 등록일 · 수정아이디 · 수정일)이 있다. 2 · 3번 표도 채용 시즌을 외래 키로 가리킨다.

신입에는 면접 한 건 · 면접 × 면접위원 표를 따로 두지 않는다. 면접 한 건은 지원자 일정의 (시즌, 면접 종류, 접수번호) 한 줄이고, 그 면접의 면접위원은 같은 조의 면접위원 일정이다(`../20261201/` 의 공용 `interview` · `interview_interviewer` 는 새 구상에 없다).

## 2. 공통 규칙

1. **신입 지원자 DB와 같은 규칙(결정)**: 채용 시즌 키 `recruitment_id` VARCHAR2(20 CHAR), 모든 표의 끝 다섯 칸(모두 NOT NULL, 처음엔 수정 값 = 등록 값, 시스템이 한 일은 `SYSTEM`), 올린 기록 번호(`upload_id`)는 줄마다 두지 않는다(`new-grad-db.md` 2절 8번).
2. **면접 종류마다 일정이 따로다(결정, 2026-12-03)**: 면접 종류는 인성 면접(`PERSONALITY`) · 직무 면접(`JOB`) 둘이고, 면접 종류마다 지원자 일정 · 면접위원 파일을 따로 올려 일정 파일은 네 칸이다. 면접 종류는 파일 안의 열이 아니라 **파일을 넣은 칸이 정한다**. 같은 조 코드(A1)라도 인성 A1과 직무 A1은 다른 조다. 받은 목록의 파일 이름은 "임원면접(지원자)" 하나뿐이므로, 같은 양식을 면접 종류마다 올린다고 본다 **(확인 필요)**.
3. **면접 종류 코드는 코드로 관리한다(결정, 2026-12-04)**: 코드 그룹 `NEW_GRAD_INTERVIEW_KIND`(`codes.md` 2.5). 프로그램이 값을 보므로 `CHECK` 로도 두 값만 받는다. 면접 종류 표(`../20261201/` 3.16)와 어떻게 이을지는 유형 표를 볼 때 함께 정한다(`codes.md` 3절 4번, 보류).
4. **신입 지원자 표와의 연결**: (채용 시즌, 접수번호) 글자로 잇는다. 신입 지원자 표에 없는 접수번호도 받는다(파일을 올리는 순서를 자유롭게 두기 위해서. `../20261201/db-rules.md` 7절 9번).

### 2.1 올리기 · 다시 올리기

1. 파일 하나 = (면접 종류, 지원자 일정 또는 면접위원) 칸 하나. 채용 시즌 하나에 올린다. 마감한 시즌에는 올릴 수 없다(409 `SEASON_CLOSED`).
2. **다시 올리면 지우고 새로 넣는다(결정)**: 그 시즌 · 그 면접 종류의 지원자 일정(또는 면접위원 일정) 줄을 실제로 지우고(DELETE) 파일의 줄을 새로 넣는다(한 트랜잭션). 다른 면접 종류의 줄은 건드리지 않는다.
   - **지우는 범위(확인 필요)**: 파일에 든 유형의 지원자 줄만인지(2026-12-03 결정), 그 면접 종류 전체인지. 신입 지원자 DB의 같은 질문(`new-grad-db.md` 2.1의 3번)과 함께 정한다. 일정 파일에는 유형 칸이 없어, 유형만 지운다면 접수번호로 신입 지원자 표에서 유형을 읽는다.
3. **면접일이 지난 조는 그대로 둔다**: 그 조의 지원자 · 면접위원 줄을 지우지 않고, 파일에 그 조가 있어도 바꾸지 않는다. 몇 조를 그대로 두었는지는 올린 자리에서 화면에 알린다.
4. **올린 기록은 따로 남기지 않는다(결정, 2026-12-04)**. 화면의 일정 파일 네 칸에 보이는 "누가 언제 올렸나"는 그 시즌 · 그 칸의 표에서 등록아이디 · 등록일이 가장 늦은 줄로 보인다. 올린 파일 이름 · 읽은 줄 수 · 면접일이 지나 그대로 둔 조 수는 남지 않는다(올린 그 자리에서 화면에 알리기만 한다). 줄이 하나도 없는 칸은 "올리지 않음"이다.

### 2.2 평가위원조 · 면접일

1. 조의 면접일은 지원자 일정 파일의 "면접일자"에서 정한다. **한 조에 다른 면접일이 섞이면 파일을 거절한다**(조마다 면접일 하나, `../20261201/` 3.32와 같다) **(확인 필요: 한 조가 여러 날 면접하는 일이 있는지)**.
2. **면접일이 없는 조**: 면접위원 파일에만 있는 조 코드는 거절하지 않고 면접일 NULL로 받는다. 지원자 일정 파일이 들어와 면접일이 생기면 채운다. 이런 조의 면접위원에게는 아직 면접위원 권한을 주지 않는다.
3. **잠김**: 면접일이 오늘보다 앞인 조는 고칠 수 없다(409 `SCHEDULE_LOCKED`). 오늘의 조는 고칠 수 있다. 잠김은 저장하지 않고 읽을 때 정한다.
4. **마감일 다시 계산**: 일정 파일을 올리거나 조를 고치면 채용 시즌의 마감일(`closed_at`)을 그 시즌 조 가운데 가장 늦은 면접일 다음 날 00:00으로 다시 넣는다(`new-grad-db.md` 3.1). 면접일이 있는 조가 하나도 없으면 NULL.
5. **동시 수정 막기(수정일로, 결정 2026-12-04)**: 화면은 조를 읽을 때의 평가위원조 수정일(`updated_at`)을 함께 보내고, 서버는 지금 수정일과 다르면 409 `SCHEDULE_CHANGED` "다른 사람이 먼저 고쳤습니다. 다시 읽어 주세요."로 막는다. 맞으면 고치고 수정일 · 수정아이디를 바꾼다. 따로 두던 `version` 칸은 뺐다(같은 1/1000초 안에 두 번 고치는 일은 사람이 고치는 화면이라 없다고 본다).

### 2.3 조 고치기와 다른 표 맞추기

1. 조를 고치면 그 조의 지원자 · 면접위원 줄을 지우고 새로 넣는다. 고친 사람 · 때는 그 줄들과 평가위원조의 수정아이디 · 수정일에 남는다.
2. **다른 조에서 지원자 옮겨 오기**: 지원자는 면접 종류마다 한 조에만 있으므로 원래 조에서 빼고 남은 지원자의 순번을 1부터 다시 매긴다. 두 조 모두 수정일 · 수정아이디를 바꾸고, 화면이 보낸 두 조의 수정일이 하나라도 다르면 409 `SCHEDULE_CHANGED`. 원래 조가 잠겼으면 옮길 수 없다(409 `SCHEDULE_LOCKED`).
3. 일정이 바뀌면 함께 맞춘다: 면접위원 권한의 만료일(`system-db.md` 2절 3번), 채용 시즌의 마감일(4번). 면접일 · 면접위원은 일정 표 자체이므로 따로 맞출 표가 없다. 면접일이 지난 조는 바꾸지 않는다.

## 3. 표별 칸

<!-- 표별 칸: tools/db/build-newgrad-schedule-20261204.js 가 만든다. 손으로 고치지 않는다 -->

### 3.1 `new_grad_interviewer_group` — 평가위원조

조 하나에 한 줄. 조의 면접일과 동시 수정 막기용 번호를 둔다. 조에서 지원자를 모두 빼도 조는 남는다.

| 칸 | 형식 | NULL | 뜻 | 원본 항목 |
|---|---|---|---|---|
| `recruitment_id` | VARCHAR2(20 CHAR) | N | 채용 시즌 → `new_grad_recruitment.recruitment_id`(`new-grad-db.md` 3.1) | - |
| `interview_kind_code` | VARCHAR2(30 CHAR) | N | 면접 종류 코드 `PERSONALITY`(인성 면접) · `JOB`(직무 면접). 코드 그룹 `NEW_GRAD_INTERVIEW_KIND`(codes.md 2.5). 파일 안의 열이 아니라 파일을 넣은 칸이 정한다(2026-12-03 결정) | (넣은 칸) |
| `group_code` | VARCHAR2(30 CHAR) | N | 평가위원조 코드. 같은 시즌 · 같은 면접 종류 안에서 겹치지 않는다(인성 A1과 직무 A1은 다른 조) | 평가위원조 |
| `interview_at` | TIMESTAMP | Y | 면접일(그날 00:00). 지원자 일정 파일의 면접일자에서 정한다. 면접위원 파일만 들어와 아직 모르면 NULL | 면접일자 |
| `is_deleted` | VARCHAR2(1 CHAR) | N | 삭제 유무. `N` = 쓰는 줄, `Y` = 지운 줄. 넣을 때 `N`(기본값) | - |
| `created_by` | VARCHAR2(30 CHAR) | N | 등록아이디. 넣은 관리자의 사번. 시스템이 넣으면 `SYSTEM` | - |
| `created_at` | TIMESTAMP | N | 등록일. 넣은 때 | - |
| `updated_by` | VARCHAR2(30 CHAR) | N | 수정아이디. 마지막으로 고친 관리자의 사번. 처음 넣을 때는 등록아이디와 같다. 시스템이 고치면 `SYSTEM` | - |
| `updated_at` | TIMESTAMP | N | 수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 | - |

- 제약: 기본 키 (`recruitment_id`, `interview_kind_code`, `group_code`), `CHECK (is_deleted IN ('Y', 'N'))`, `CHECK (interview_kind_code IN ('PERSONALITY', 'JOB'))`.
- 외래 키: `recruitment_id` → `new_grad_recruitment.recruitment_id`.
- 다른 표와는 (`recruitment_id`, `interview_kind_code`, `group_code`) 글자로 잇는다(외래 키 없음).

### 3.2 `new_grad_applicant_schedule` — 지원자 일정

원본 파일: 임원면접(지원자)(10개). 지원자 한 명이 면접 종류마다 어느 조의 몇 번째인지. 지원자 일정 파일(임원면접(지원자))과 화면의 조 고치기가 채운다.

| 칸 | 형식 | NULL | 뜻 | 원본 항목 |
|---|---|---|---|---|
| `recruitment_id` | VARCHAR2(20 CHAR) | N | 채용 시즌 → `new_grad_recruitment.recruitment_id`(`new-grad-db.md` 3.1) | - |
| `interview_kind_code` | VARCHAR2(30 CHAR) | N | 면접 종류 코드 `PERSONALITY`(인성 면접) · `JOB`(직무 면접). 코드 그룹 `NEW_GRAD_INTERVIEW_KIND`(codes.md 2.5). 파일 안의 열이 아니라 파일을 넣은 칸이 정한다(2026-12-03 결정) | (넣은 칸) |
| `applicant_number` | VARCHAR2(20 CHAR) | N | 접수번호. 같은 시즌 · 같은 면접 종류 안에서 겹치지 않는다(지원자는 면접 종류마다 한 조) | 접수번호 |
| `group_code` | VARCHAR2(30 CHAR) | N | 평가위원조 코드 | 평가위원조 |
| `interview_order` | NUMBER(5) | N | 조 안의 순번(1부터). 파일의 "평가조"로 본다 **(확인 필요)** | 평가조 |
| `time_slot` | VARCHAR2(10 CHAR) | Y | 시각. 파일의 글자 "오전" · "오후"를 그대로 저장한다(2026-12-04 사용자 결정). 다른 글자면 파일을 거절한다(400 `TIME_SLOT_INVALID` **(임시)**). 빈 칸은 NULL. 화면에는 내지 않고 엑셀로 돌려줄 때 그대로 쓴다 | 시각 |
| `file_applicant_name` | VARCHAR2(50 CHAR) | Y | 파일에 적힌 이름. 신입 지원자 표에 그 접수번호가 없을 때만 화면 · 내려받는 엑셀에 쓴다. 조 고치기로 넣은 지원자는 NULL | 한글성명 |
| `is_deleted` | VARCHAR2(1 CHAR) | N | 삭제 유무. `N` = 쓰는 줄, `Y` = 지운 줄. 넣을 때 `N`(기본값) | - |
| `created_by` | VARCHAR2(30 CHAR) | N | 등록아이디. 넣은 관리자의 사번. 시스템이 넣으면 `SYSTEM` | - |
| `created_at` | TIMESTAMP | N | 등록일. 넣은 때 | - |
| `updated_by` | VARCHAR2(30 CHAR) | N | 수정아이디. 마지막으로 고친 관리자의 사번. 처음 넣을 때는 등록아이디와 같다. 시스템이 고치면 `SYSTEM` | - |
| `updated_at` | TIMESTAMP | N | 수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 | - |

- 제약: 기본 키 (`recruitment_id`, `interview_kind_code`, `applicant_number`), 유니크 (`recruitment_id`, `interview_kind_code`, `group_code`, `interview_order`), `CHECK (is_deleted IN ('Y', 'N'))`, `CHECK (interview_kind_code IN ('PERSONALITY', 'JOB'))`, `CHECK (time_slot IS NULL OR time_slot IN ('오전', '오후'))`.
- 외래 키: `recruitment_id` → `new_grad_recruitment.recruitment_id`.
- 유니크 (`recruitment_id`, `interview_kind_code`, `group_code`, `interview_order`): 조 안에서 순번이 겹치지 않는다. 조로 찾을 때도 쓰인다.
- 신입 지원자 표와는 (채용 시즌, 접수번호), 평가위원조와는 (채용 시즌, 면접 종류, 조 코드) 글자로 잇는다. 신입 지원자 표에 없는 접수번호도 받는다.
- 저장하지 않는 원본 항목:
  - NO.: 줄 번호라 저장하지 않는다
  - 부문 · 직군 · 전공계열: 저장하지 않는다. 화면 · 내려받는 엑셀은 신입 지원자 표 · 기본사항 표와 (시즌, 접수번호)로 이어 읽는다. 기본사항에 없는 지원자는 비어 보인다(결정, 2026-12-05 사용자 "지원자 디비랑 동일한 정보가 있기 때문에 따로 저장할 필요가 없을 듯")
  - 면접일자: 평가위원조 표에 둔다(조마다 하나)

### 3.3 `new_grad_interviewer_schedule` — 면접위원 일정

원본 파일: 면접위원(면접관)(14개). 면접위원 한 명이 면접 종류마다 어느 조에 들었는지. 면접위원 파일(면접위원(면접관))과 화면의 조 고치기가 채운다.

| 칸 | 형식 | NULL | 뜻 | 원본 항목 |
|---|---|---|---|---|
| `recruitment_id` | VARCHAR2(20 CHAR) | N | 채용 시즌 → `new_grad_recruitment.recruitment_id`(`new-grad-db.md` 3.1) | - |
| `interview_kind_code` | VARCHAR2(30 CHAR) | N | 면접 종류 코드 `PERSONALITY`(인성 면접) · `JOB`(직무 면접). 코드 그룹 `NEW_GRAD_INTERVIEW_KIND`(codes.md 2.5). 파일 안의 열이 아니라 파일을 넣은 칸이 정한다(2026-12-03 결정) | (넣은 칸) |
| `group_code` | VARCHAR2(30 CHAR) | N | 평가위원조 코드 | 평가위원조 |
| `employee_number` | VARCHAR2(30 CHAR) | N | 사번 → 사내 유저 표(외래 키 없음) | 사번 |
| `knox_id` | VARCHAR2(50 CHAR) | Y | 녹스아이디 | KnoxID |
| `is_deleted` | VARCHAR2(1 CHAR) | N | 삭제 유무. `N` = 쓰는 줄, `Y` = 지운 줄. 넣을 때 `N`(기본값) | - |
| `created_by` | VARCHAR2(30 CHAR) | N | 등록아이디. 넣은 관리자의 사번. 시스템이 넣으면 `SYSTEM` | - |
| `created_at` | TIMESTAMP | N | 등록일. 넣은 때 | - |
| `updated_by` | VARCHAR2(30 CHAR) | N | 수정아이디. 마지막으로 고친 관리자의 사번. 처음 넣을 때는 등록아이디와 같다. 시스템이 고치면 `SYSTEM` | - |
| `updated_at` | TIMESTAMP | N | 수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 | - |

- 제약: 기본 키 (`recruitment_id`, `interview_kind_code`, `group_code`, `employee_number`), `CHECK (is_deleted IN ('Y', 'N'))`, `CHECK (interview_kind_code IN ('PERSONALITY', 'JOB'))`.
- 외래 키: `recruitment_id` → `new_grad_recruitment.recruitment_id`.
- 찾기용 인덱스 `employee_number`: 내가 맡은 조 찾기(진행 중이고 지우지 않은 시즌의 줄만 쓴다).
- 한 면접위원이 여러 조에 들 수 있다(같은 날이어도 된다. 2026-12-03 현업 요청). 같은 조 안에서 사번이 겹치는 것만 막는다(기본 키).
- 저장하지 않는 원본 항목:
  - NO.: 줄 번호라 저장하지 않는다
  - 평가위원번호 · 평가위원ID · 구분 · 성명 · 생년월일(YYMMDD) · 회사명 · 부서명 · 최종로그아웃 · 마감여부: 저장하지 않는다. 이름 · 부서 · 메일은 사내 유저 표에서 읽는다. 내려받는 엑셀은 사번 · 녹스아이디와 사내 유저 표의 값으로 만들고, 저장하지 않은 칸(평가위원번호 · 구분 · 회사명 등)은 넣지 않는다. 조 안의 면접위원은 사번 순으로 보인다(결정, 2026-12-05 사용자. 평가위원번호를 저장하지 않으므로)
  - 직급명: 읽지도 않는다(2026-11-27 사용자 지시)

<!-- 표별 칸 끝 -->

## 4. 정할 것

1. ~~표 구성~~ **정함**(2026-12-04 표 3개. 일정 올린 기록은 뺐다).
2. 파일 항목의 뜻: "평가조"가 조 안의 순번인지. ~~"시각"~~ **정함**(2026-12-04 오전 · 오후 글자로 들어온다).
3. 더 저장할 항목: 지원자 파일의 부문 · 직군 · 전공계열, 면접위원 파일의 평가위원번호 · 평가위원ID · 구분 · 성명 · 생년월일 · 회사명 · 부서명 · 최종로그아웃 · 마감여부(직급명은 2026-11-27 "읽지도 않는다").
4. 면접일자를 조마다 하나로 둘지, 지원자 줄마다 둘지(2.2의 1번).
5. 다시 올릴 때 지우는 범위: 파일에 든 유형만 / 그 면접 종류 전체(2.1의 2번).
6. "임원면접" 양식 하나를 인성 · 직무에 같이 쓰는지(2절 2번).

## 5. `../20261201/` 설계와 다른 점

- 채용 시즌 키를 `recruitment_id` VARCHAR2(20 CHAR)로 바꿨다.
- 모든 표에 끝 다섯 칸(삭제 유무 · 등록아이디 · 등록일 · 수정아이디 · 수정일, 모두 NOT NULL)을 두었다. 전에는 등록 두 칸만 있거나(지원자 · 면접위원 일정, 올린 기록) 수정 두 칸이 NULL 가능했다(평가위원조).
- 평가위원조 · 지원자 일정 · 면접위원 일정에서 `upload_id` 를 뺐다.
- 평가위원조의 `version` 칸을 뺐다. 동시 수정은 수정일로 막는다.
- 일정 올린 기록 표(`../20261201/` 3.31)를 뺐다. 화면의 "누가 언제 올렸나"는 줄의 등록 칸으로 보이고, 파일 이름 · 줄 수 · 그대로 둔 조 수는 남기지 않는다.
- 원본 항목 이름을 3절 표에 적었다.
- 일정이 바뀌면 채용 시즌 마감일을 다시 계산한다(2.2의 4번).
