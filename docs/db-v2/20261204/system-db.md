# 시스템 관리 DB(새 구상): 사용자 · 권한 · 질문 은행 · 코드

> **지난 설계 기록(2026-12-15)**: 이 문서는 그때 정한 것과 이유의 기록이다. 그 뒤에 바뀐 것이 모두 반영돼 있지는 않다. 지금 DB 의 모양은 `docs/db-spec-oracle.md`(명세) · `docs/database.md`(결정) · `db/oracle/schema.sql` 을 본다.
>
> 작성: 2026-12-05 · 브랜치 `db-review-20261204` · 개발 세션 요청(옛 `IV_` 표 걷어내기)의 4번 "공용 표의 자리"를 사용자와 정한 것.
>
> **2026-12-15 없앰(질문 은행)**: 질문 은행 화면 · API 와 그 표(`question_bank`, 3.3절)를 없앴다(API 명세 9.5). 3.3절은 그 전의 설계 기록이다.
>
> **2026-12-15 없앰**: 코드 관리 메뉴와 코드 그룹 · 코드 표(`common_code_group` · `common_code`)를 없앴다(API 명세 16장). 이 문서는 그 전의 설계 기록이다. 코드 값은 그대로 쓰고, 지원자 유형 · 배지 색 · 질문 은행 분야는 백엔드 enum(`ApplicantType` · `BadgeColor` · `QuestionBankField`), 화면 이름 · 색은 frontend `lib/labels.js` 가 정본이다.
>
> 기준: 2026-12-05 사용자 결정(0절), `../20261201/db-design.md` 3.1 · 3.2, 목업 시스템 관리 > 사용자(`frontend/src/features/admin/UsersTab.vue`) · 질문 은행(`QuestionBankTab.vue`) · 코드 관리. 코드 그룹 · 코드는 `../20261201/db-design.md` 3.59 · 3.60.
>
> 표별 칸(3절)과 생성 스크립트(`system-db.sql`)는 `tools/db/build-system-20261204.js` 가 한 곳에서 만든다.
>
> **표시**: **(결정)** 사용자가 정한 것 · **(권장)** 확인받지 않은 내 권장 · **(임시)** 내가 임의로 정한 것.

## 0. 2026-12-05 · 12-06에 정한 것

| # | 무엇 | 정한 것 |
|---|---|---|
| 1 | 사용자 · 부서 | **우리 쪽에 표를 두지 않는다.** 사내 `USERS` · `DEPARTMENT` 를 읽기만 한다. 개발 쪽 `IV_USER_ACCOUNT` 는 없앤다 **(결정)** |
| 2 | 권한 | `../20261201/` 의 권한 · 권한 연결 두 표와 규칙을 그대로 쓰고 새 규칙(끝 다섯 칸 · 글자 ID)만 맞춘다 **(결정)** |
| 3 | 질문 은행 | 표를 새로 둔다(분야 · 분류 · 에이전트 · 질문 글) **(결정)** |
| 4 | AI 작업 | 작업 대기열 표를 두지 않는다. 각 결과 줄(사전 리포트 · 질문 묶음 · 첨부파일 · AI 리포트 · 메일)이 상태와 다시 시도 칸을 가지고, `experienced-db.md` 2절 11번의 가져가는 규칙으로 겹침을 막는다. 개발 쪽 `IV_AI_JOB` 은 없앤다 **(결정)** |
| 5 | 코드 그룹 · 코드 | `../20261201/` 3.59 · 3.60의 구조 · 규칙을 그대로 쓰고 끝 다섯 칸(삭제 유무 · 등록 · 수정)을 붙인다. 처음 값(그룹 30 · 코드 116)은 `codes.md` 에서 읽어 설치할 때 `SYSTEM` 으로 넣는다 **(결정, 2026-12-05 사용자 "새 규칙대로")** |
| 6 | 화면이 코드를 읽는 규칙 | 코드 값은 프로그램에 고정하고, 화면의 이름 · 순서 · 배지 색은 코드 표에서 읽는다. 로그인한 뒤 `GET /codes`(제안 값)로 한 번 받아 두고, 읽지 못하면 화면에 적어 둔 이름으로 보인다. 사용을 끈 코드는 고르는 칸에서만 빠진다 **(결정, 2026-12-06 사용자 "권장대로 하자")**. 자세한 것은 `codes.md` 0.1절 |
| 7 | 상태 배지 색 | 색도 코드로 관리한다. 코드 그룹 `STATUS_COLOR`(색 여섯, 실제 색 RGB는 추가 내용)를 두고, 코드 표의 배지 색 칸(`badge_tone`)에는 그 색 코드를 적는다. 일곱 이름을 막던 `CHECK` 는 없앴다. 페르소나 이름 배지 색(`BADGE_COLOR`)과는 따로 둔다 **(결정, 2026-12-06 사용자 "권장쪽으로 수정하자")**. 자세한 것은 `codes.md` 2.29 |

## 1. 사내 표(읽기만)

2026-12-05 사용자가 준 구성. 우리 쪽에서 만들거나 고치지 않는다.

| 표 | 칸 | 뜻 |
|---|---|---|
| `DEPARTMENT` | `DEPT_CODE` | 부서코드 |
| | `DEPT_NAME` | 부서명 |
| `USERS` | `EMP_NO` | 사번(유저코드) |
| | `KNOX_ID` | 녹스아이디 |
| | `DEPT_CODE` | 부서코드 |
| | `DEPT_NAME` | 부서명 |
| | `NAME` | 이름 |
| | `MAIL` | 메일 주소(사용자 말 "mail이였을꺼야". 칸 이름 확인 필요 **(임시)**) |

- **우리 표가 가리키는 칸**: 사번 칸(`created_by` · `employee_number` · `recruiter_employee_number` 등)은 `USERS.EMP_NO`, 부서 칸(`department_code`)은 `DEPARTMENT.DEPT_CODE`. 사내 표로는 외래 키를 걸지 않는다.
- **이름 · 부서 보이기**: 읽을 때 `USERS` 에서 찾는다. 없으면(퇴사 등) 이름 자리에 `-`(`new-grad-db.md` 2절 8번). `SYSTEM` 은 "저장한 적 없음" 등 그 자리의 뜻으로 보인다.
- **메일 주소**: 메일을 보낼 때 `USERS.MAIL` 을 읽어 메일 발송 줄(`experienced_mail_delivery.recipient_email`)에 남긴다.
- **로그인**: 사내 인증으로 들어온 사번이 `USERS` 에 있고 쓸 수 있는 권한 줄(2절 1번)이 있어야 들어온다. `USERS` 에 없으면 들어오지 못한다.
- 재직 여부 칸은 없다. 퇴사하면 `USERS` 에서 빠지는 것으로 본다 **(임시: 확인 필요)**.
- 사내 표를 어떻게 읽는지(같은 DB의 뷰 · 시노님 · DB 링크)는 개발 환경에서 정한다.

## 2. 권한 규칙

`../20261201/db-design.md` 3.2의 규칙 1 ~ 12를 그대로 따른다. 줄여 적는다.

1. **권한 확인**: `start_at` ≤ 지금 < `end_at`(NULL이면 끝 없음)인 줄만 센다. 그 사람의 사번 줄 + 그 사람의 부서(`USERS.DEPT_CODE`) 줄을 합친다.
2. **관리자 권한**은 관리자가 화면에서 개인 또는 부서에 준다(`MANUAL`). **면접위원 권한은 일정으로만 생긴다**(신입 면접위원 일정 · 경력 면접 일정). 관리자가 면접위원 권한을 손으로 주지 않는다(서버가 막는다).
3. **면접위원 권한 만료**: 일정을 받을 때마다 받은 곳별로 줄을 만들거나 `end_at` 을 다시 계산한다. 만료일 = 그 사람의 마지막 면접일 + 3일 **(설정 값)** 의 다음 날 0시. 신입 줄과 경력 줄이 따로라 늦은 쪽까지 쓴다. 일정에서 빠진 사람의 줄은 그대로 둔다. 일정으로 넣은 줄의 등록 · 수정아이디는 `SYSTEM`.
4. **만료 · 거두기는 줄을 지운다**: 매일 0시 작업이 `end_at` ≤ 지금인 줄을 지운다. 관리자가 거두면 그 자리에서 지운다. 지난 권한의 기록은 서버 운영 로그에 남긴다.
5. **권한 상태는 저장하지 않는다**: 사용 중 · 곧 만료(3일 안) · 없음은 지금 시각과 `end_at` 으로 계산한다. 화면의 "마지막 면접일"도 읽을 때 센다.
6. **관리자는 한 명 이상**(409 `LAST_ADMIN`), 자기 권한은 스스로 바꾸지 못한다(409 `SELF_ROLE`). 부서로 받은 관리자도 센다.
7. **한 사람이 여러 권한**을 가질 수 있다. 관리자이면서 일정에 든 사람은 관리자로 보인다.
8. **처음 관리자**: 설치할 때 한 줄을 넣는다(3.6).

## 3. 표별 칸

<!-- 표별 칸: tools/db/build-system-20261204.js 가 만든다. 손으로 고치지 않는다 -->

### 3.1 `permission` — 권한

시스템에서 쓰는 권한의 종류. 화면에서 더하지 않고 설치할 때 넣는다. 처음 두 줄뿐이라 권한 코드를 키로 쓴다(2026-12-05).

| 칸 | 형식 | NULL | 기본값 | 뜻 |
|---|---|---|---|---|
| `permission_code` | VARCHAR2(30 CHAR) | N |  | 권한 코드. 기본 키. 프로그램이 이 값으로 권한을 판단한다(`ADMIN` · `INTERVIEWER`) |
| `permission_name` | VARCHAR2(100 CHAR) | N |  | 화면에 보이는 이름 |
| `description` | VARCHAR2(1000 CHAR) | Y |  | 이 권한으로 할 수 있는 일 |
| `sort_order` | NUMBER(10) | N |  | 화면에 보이는 순서 |
| `is_enabled` | VARCHAR2(1 CHAR) | N | `'Y'` | 사용 여부 |
| `is_deleted` | VARCHAR2(1 CHAR) | N | `'N'` | 삭제 유무. `N` = 쓰는 줄, `Y` = 지운 줄. 넣을 때 `N`(기본값) |
| `created_by` | VARCHAR2(30 CHAR) | N |  | 등록아이디. 넣은 관리자의 사번. 설치할 때 · 일정으로 넣은 줄은 `SYSTEM` |
| `created_at` | TIMESTAMP | N |  | 등록일 |
| `updated_by` | VARCHAR2(30 CHAR) | N |  | 수정아이디. 처음 넣을 때는 등록아이디와 같다 |
| `updated_at` | TIMESTAMP | N |  | 수정일. 처음 넣을 때는 등록일과 같다 |

- 제약:
  - 기본 키 (`permission_code`)
  - `CHECK (is_deleted IN ('Y', 'N'))`
  - `CHECK (is_enabled IN ('Y', 'N'))`
  - `CHECK (sort_order >= 1)`
- 외래 키: 없음.
- 권한을 더 잘게 나누면(메뉴별 · 구분별) 줄을 더한다 **(임시)**.

### 3.2 `permission_assignment` — 권한 연결

권한을 개인 한 명 또는 부서 하나에 준 기록. 어떤 사람이 가진 권한은 개인으로 받은 줄과 그 사람의 부서로 받은 줄을 합친 것이다. 규칙은 2절.

| 칸 | 형식 | NULL | 기본값 | 뜻 |
|---|---|---|---|---|
| `permission_assignment_id` | VARCHAR2(20 CHAR) | N |  | 권한 연결 ID. `PMA` + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리. 예 `PMA2026120500000001`. 공용 시퀀스 `common_sequence` |
| `permission_code` | VARCHAR2(30 CHAR) | N |  | 준 권한 → `permission.permission_code` |
| `employee_number` | VARCHAR2(30 CHAR) | Y |  | 받은 사람의 사번 → 사내 `USERS.EMP_NO`(외래 키 없음). 개인에게 줄 때만 |
| `department_code` | VARCHAR2(30 CHAR) | Y |  | 받은 부서의 코드 → 사내 `DEPARTMENT.DEPT_CODE`(외래 키 없음). 부서에 줄 때만 |
| `grant_source` | VARCHAR2(30 CHAR) | N |  | 받은 곳 `MANUAL`(관리자가 줌) · `NEW_GRAD_SCHEDULE`(신입 일정) · `EXPERIENCED_SCHEDULE`(경력 일정). 코드 그룹 `GRANT_SOURCE` |
| `start_at` | TIMESTAMP | N |  | 쓰기 시작하는 때 |
| `end_at` | TIMESTAMP | Y |  | 이때부터 못 쓴다(이 시각은 포함하지 않음). 만료일이 12/18이면 12/19 00:00:00. NULL = 기한 없음 |
| `is_deleted` | VARCHAR2(1 CHAR) | N | `'N'` | 삭제 유무. `N` = 쓰는 줄, `Y` = 지운 줄. 넣을 때 `N`(기본값) |
| `created_by` | VARCHAR2(30 CHAR) | N |  | 등록아이디. 넣은 관리자의 사번. 설치할 때 · 일정으로 넣은 줄은 `SYSTEM` |
| `created_at` | TIMESTAMP | N |  | 등록일 |
| `updated_by` | VARCHAR2(30 CHAR) | N |  | 수정아이디. 처음 넣을 때는 등록아이디와 같다 |
| `updated_at` | TIMESTAMP | N |  | 수정일. 처음 넣을 때는 등록일과 같다 |

- 제약:
  - 기본 키 (`permission_assignment_id`)
  - `CHECK (is_deleted IN ('Y', 'N'))`
  - `CHECK (REGEXP_LIKE(permission_assignment_id, '^PMA[0-9]{16}$'))`
  - `CHECK ((employee_number IS NOT NULL AND department_code IS NULL) OR (employee_number IS NULL AND department_code IS NOT NULL))`
  - `CHECK (department_code IS NULL OR grant_source = 'MANUAL')`
  - `CHECK (grant_source IN ('MANUAL', 'NEW_GRAD_SCHEDULE', 'EXPERIENCED_SCHEDULE'))`
  - `CHECK (end_at IS NULL OR end_at > start_at)`
- ID 매기기: `'PMA' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0')`.
- 외래 키: `permission_code` → `permission.permission_code`.
- 유니크 인덱스 `target`: 같은 권한을 같은 대상에게 같은 곳에서 두 번 주지 않는다(빈 칸은 `-` 로 센다).
- 찾기용 인덱스: `employee_number`(로그인 · 내 권한), `department_code`(부서 권한). 권한 코드로 찾는 일은 `target` 인덱스가 맡는다.
- 만료 · 거두기는 줄을 실제로 지운다(지움 표시를 쓰지 않는 예외. 2026-12-02 사용자 결정 "회수를 시키는 게 맞다"). 그래서 삭제 유무는 늘 `N` 이다.

### 3.3 `question_bank` — 질문 은행

시스템 관리 > 질문 은행. 면접에서 자주 쓰는 질문을 에이전트마다 모아 둔다. 그 에이전트를 쓰는 면접에서 면접위원이 이 질문을 말하면 알아본다. 에이전트의 질문 유형으로 만드는 질문과는 따로다(2026-12-05 사용자 "권장안대로").

| 칸 | 형식 | NULL | 기본값 | 뜻 |
|---|---|---|---|---|
| `question_bank_id` | VARCHAR2(20 CHAR) | N |  | 질문 은행 ID. `QBK` + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리. 예 `QBK2026120500000001`. 공용 시퀀스 `common_sequence` |
| `agent_id` | VARCHAR2(20 CHAR) | N |  | 어느 에이전트의 면접에서 쓰는가 → `agent.agent_id`. 고를 때는 사용 여부 · 면접 AI 사용 여부가 모두 `Y` 인 에이전트만 |
| `job_field` | VARCHAR2(30 CHAR) | N |  | 분야(예 SW · AI · HW). 코드 그룹 `QUESTION_BANK_FIELD`. 관리자가 코드 관리에서 더한다 |
| `category` | VARCHAR2(50 CHAR) | Y |  | 분류(예 CS기초). 관리자가 자유롭게 적는다 |
| `question_text` | VARCHAR2(1000 CHAR) | N |  | 질문 글 |
| `is_deleted` | VARCHAR2(1 CHAR) | N | `'N'` | 삭제 유무. `N` = 쓰는 줄, `Y` = 지운 줄. 넣을 때 `N`(기본값) |
| `created_by` | VARCHAR2(30 CHAR) | N |  | 등록아이디. 넣은 관리자의 사번. 설치할 때 · 일정으로 넣은 줄은 `SYSTEM` |
| `created_at` | TIMESTAMP | N |  | 등록일 |
| `updated_by` | VARCHAR2(30 CHAR) | N |  | 수정아이디. 처음 넣을 때는 등록아이디와 같다 |
| `updated_at` | TIMESTAMP | N |  | 수정일. 처음 넣을 때는 등록일과 같다 |

- 제약:
  - 기본 키 (`question_bank_id`)
  - `CHECK (is_deleted IN ('Y', 'N'))`
  - `CHECK (REGEXP_LIKE(question_bank_id, '^QBK[0-9]{16}$'))`
- ID 매기기: `'QBK' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0')`.
- 외래 키: `agent_id` → `agent.agent_id`.
- 함수 유니크 인덱스 `text`: 같은 에이전트 안에서 지우지 않은 질문 글이 겹치지 않는다(409 `BANK_QUESTION_EXISTS` **(임시)**).
- 찾기용 인덱스 `agent_id`: 에이전트별 목록 · 에이전트를 지울 때 "쓰인 곳" 세기 · 외래 키 칸.
- 분야에는 `CHECK` 를 두지 않는다(프로그램이 값을 보고 동작하지 않는다. 관리자가 코드를 더한다).
- 지우면 지움 표시한다.

### 3.4 `common_code_group` — 코드 그룹

시스템 관리 > 코드 관리의 왼쪽 목록. 그룹 하나가 값 목록 하나다(예: 질문 생성 결과). 처음 줄은 설치할 때 넣고(3.6), 그 뒤에는 관리자가 화면에서 그룹을 더한다. 구조 · 규칙은 `../20261201/db-design.md` 3.59 그대로이고 끝 다섯 칸만 새 규칙으로 맞췄다(2026-12-05 사용자 "새 규칙대로").

| 칸 | 형식 | NULL | 기본값 | 뜻 |
|---|---|---|---|---|
| `group_code` | VARCHAR2(30 CHAR) | N |  | 그룹 코드. 기본 키. 영문 대문자로 시작하고 영문 대문자 · 숫자 · 밑줄만(예 `QUESTION_RESULT`). 관리자가 더할 때 적고 바꾸지 않는다(코드가 이 값으로 그룹을 가리킨다) |
| `group_name` | VARCHAR2(100 CHAR) | N |  | 그룹 이름(예: 질문 생성 결과). 지우지 않은 그룹끼리 겹치지 않는다 |
| `description` | VARCHAR2(1000 CHAR) | Y |  | 어디에 쓰는지. 추가 내용 칸을 쓰는 그룹은 칸마다 무엇을 적는지도 적는다(예 "추가 내용 1 = 구분") |
| `sort_order` | NUMBER(10) | N |  | 목록 순서. 화면에서 더한 그룹은 맨 아래 |
| `is_deleted` | VARCHAR2(1 CHAR) | N | `'N'` | 삭제 유무. `N` = 쓰는 줄, `Y` = 지운 줄. 넣을 때 `N`(기본값) |
| `created_by` | VARCHAR2(30 CHAR) | N |  | 등록아이디. 넣은 관리자의 사번. 설치할 때 · 일정으로 넣은 줄은 `SYSTEM` |
| `created_at` | TIMESTAMP | N |  | 등록일 |
| `updated_by` | VARCHAR2(30 CHAR) | N |  | 수정아이디. 처음 넣을 때는 등록아이디와 같다 |
| `updated_at` | TIMESTAMP | N |  | 수정일. 처음 넣을 때는 등록일과 같다 |

- 제약:
  - 기본 키 (`group_code`)
  - `CHECK (is_deleted IN ('Y', 'N'))`
  - `CHECK (REGEXP_LIKE(group_code, '^[A-Z][A-Z0-9_]*$'))`
  - `CHECK (sort_order >= 1)`
- 외래 키: 없음.
- 함수 유니크 인덱스 `name`: 지우지 않은 그룹끼리 이름이 겹치지 않는다(409 `CODE_GROUP_NAME_TAKEN`).
- 그룹 코드는 지운 그룹과도 겹치지 않는다(기본 키). 지운 그룹의 코드를 다시 쓰지 않는다.
- 화면에서 그룹을 고치거나 지우지 않는다(`../20261201/` 3.59 규칙 4). 그래서 삭제 유무는 지금 늘 `N` 이고, 수정아이디 · 수정일은 등록과 같다. 지우기 · 고치기를 두게 되면 이 칸을 쓴다.
- 그룹을 더할 때의 확인과 오류(`CODE_GROUP_CODE_REQUIRED` 등)는 `../20261201/` 3.59 규칙 1 ~ 3 그대로다.

### 3.5 `common_code` — 코드

그룹 안의 값 하나. 시스템 관리 > 코드 관리의 오른쪽 표. 다른 표에는 코드 값(`code`)이 글자로 저장되고, 화면은 이 표에서 이름 · 순서 · 배지 색을 읽어 붙인다. 구조 · 규칙은 `../20261201/db-design.md` 3.60 그대로이고 끝 다섯 칸만 새 규칙으로 맞췄다(2026-12-05 사용자 "새 규칙대로").

| 칸 | 형식 | NULL | 기본값 | 뜻 |
|---|---|---|---|---|
| `group_code` | VARCHAR2(30 CHAR) | N |  | 어느 그룹인가 → `common_code_group.group_code` |
| `code` | VARCHAR2(30 CHAR) | N |  | 코드 값. 다른 표에 저장되는 값(예 `FALLBACK`). 영문 대문자나 숫자로 시작하고 영문 대문자 · 숫자 · 밑줄만. 관리자가 더할 때 적고 바꾸지 않는다 |
| `code_name` | VARCHAR2(100 CHAR) | N |  | 화면에 보이는 이름(예: 대체 질문). 그룹 안에서 겹치지 않는다 |
| `description` | VARCHAR2(1000 CHAR) | Y |  | 어떤 때 쓰는지 |
| `extra_value_1` | VARCHAR2(1000 CHAR) | Y |  | 추가 내용 1. 무엇을 적는지는 그룹의 설명을 따른다. 쓰지 않으면 NULL |
| `extra_value_2` | VARCHAR2(1000 CHAR) | Y |  | 추가 내용 2 |
| `extra_value_3` | VARCHAR2(1000 CHAR) | Y |  | 추가 내용 3 |
| `badge_tone` | VARCHAR2(30 CHAR) | Y |  | 상태 배지의 점 색. 코드 그룹 `STATUS_COLOR`(상태 배지 색)의 코드(예 `RED`). 화면은 그 코드의 추가 내용 1 · 2(RGB)로 점을 칠한다. NULL이면 점 없이 글자만 보인다 (결정, 2026-12-06 사용자 "권장쪽으로 수정하자"). 이름 배지 색(페르소나)은 이 칸이 아니라 코드 그룹 `BADGE_COLOR` 다 |
| `sort_order` | NUMBER(10) | N |  | 그룹 안의 순서. 1부터 |
| `is_enabled` | VARCHAR2(1 CHAR) | N | `'Y'` | 사용 여부. `N` 이면 새로 고를 수 없다. 이미 저장된 값의 이름은 그대로 보인다 |
| `is_deleted` | VARCHAR2(1 CHAR) | N | `'N'` | 삭제 유무. `N` = 쓰는 줄, `Y` = 지운 줄. 넣을 때 `N`(기본값) |
| `created_by` | VARCHAR2(30 CHAR) | N |  | 등록아이디. 넣은 관리자의 사번. 설치할 때 · 일정으로 넣은 줄은 `SYSTEM` |
| `created_at` | TIMESTAMP | N |  | 등록일 |
| `updated_by` | VARCHAR2(30 CHAR) | N |  | 수정아이디. 처음 넣을 때는 등록아이디와 같다 |
| `updated_at` | TIMESTAMP | N |  | 수정일. 처음 넣을 때는 등록일과 같다 |

- 제약:
  - 기본 키 (`group_code`, `code`)
  - `CHECK (is_deleted IN ('Y', 'N'))`
  - `CHECK (REGEXP_LIKE(code, '^[A-Z0-9][A-Z0-9_]*$'))`
  - `CHECK (sort_order >= 1)`
  - `CHECK (is_enabled IN ('Y', 'N'))`
- 외래 키: `group_code` → `common_code_group.group_code`.
- 함수 유니크 인덱스 `name`: 그룹 안에서 지우지 않은 코드끼리 이름이 겹치지 않는다.
- 기본 키가 그룹 코드로 시작하므로 외래 키 칸(`group_code`) 인덱스를 따로 두지 않는다.
- **코드는 지우지 않고 사용을 끈다**(`is_enabled = 'N'`, 2026-12-03 사용자 결정). 다른 표에 이미 저장된 값의 이름을 계속 보여야 하기 때문이다. 그래서 삭제 유무는 늘 `N` 이다.
- 다른 표의 코드 칸에서 이 표로 외래 키를 걸지 않는다. 프로그램이 값을 보고 동작하는 칸은 그 표의 `CHECK` 로 막고, 나머지는 서버가 저장할 때 "그 그룹에 있고 사용 중인 코드인가"를 본다(`codes.md` 0절).
- 코드를 더하거나 고칠 때의 확인과 오류는 `../20261201/` 3.60 규칙 그대로다.
- **배지 색은 색 코드를 가리킨다 (결정, 2026-12-06 사용자 "권장쪽으로 수정하자")**: 실제 색(RGB)은 코드 그룹 `STATUS_COLOR` 의 코드 줄에만 있다. 관리자가 그 색의 RGB를 고치면 그 색을 쓰는 배지가 모두 바뀐다. 전에는 `brand` 등 일곱 이름을 `CHECK` 로 막고 RGB는 화면 프로그램에 두었다. 지금은 `CHECK` 를 두지 않고, 서버가 저장할 때 "`STATUS_COLOR` 에 있고 사용 중인 코드인가"를 본다(사용을 끈 색은 새로 고를 수 없고, 이미 그 색인 코드는 그대로 보인다). `STATUS_COLOR` 자기 코드의 이 칸은 NULL이다. 이름 배지 색을 따로 두는 까닭은 `codes.md` 2.29.

### 3.6 처음 값

설치할 때 등록아이디 · 수정아이디 `SYSTEM` 으로 넣는다.

- 권한: `ADMIN`(관리자, 순서 1, "에이전트 · 지원자 · 면접 일정 · 시스템 관리를 모두 쓴다"), `INTERVIEWER`(면접위원, 순서 2, "맡은 면접의 사전 리포트 · 질문 · 면접 방 · 리포트를 본다").
- 처음 관리자: 권한 연결 한 줄(`ADMIN`, `MANUAL`, 기한 없음). 사번은 설치할 때 정한다(스크립트의 `&first_admin_employee_number`).
- 질문 은행: 없다(관리자가 넣는다).
- 코드 그룹 30개 · 코드 116개: `codes.md` 1절의 그룹 목록과 2절의 그룹별 표를 이 스크립트가 읽어 넣는다. 그룹의 설명에는 쓰는 칸과 추가 내용 칸의 뜻을, 코드의 설명에는 표의 "뜻" 칸을 넣는다. 코드가 없는 그룹 `NEW_GRAD_APPLICANT_TYPE_RULE` 은 2026-12-14 에 지웠다(그룹 29개).
- 코드의 배지 색(`badge_tone`): `codes.md` 2절 표의 "배지 색" 칸을 넣는다(38개 코드. 목업 화면이 쓰던 색 그대로). 칸이 없거나 빈 코드는 NULL(점 없음) (결정, 2026-12-06 사용자 "권장쪽으로 수정하자").

<!-- 표별 칸 끝 -->

## 4. 정할 것

1. 사내 `USERS` 의 메일 칸 이름(`MAIL`), 재직 여부를 알 방법, 사내 표를 읽는 방법 **(임시)**.
2. 머리글자 `PMA` · `QBK` **(임시)**. 상태 배지 색(`STATUS_COLOR`)의 코드 값 · 이름 **(임시)**. 질문 은행 분야 코드(`QUESTION_BANK_FIELD`)의 처음 값(목업 SW · AI · HW) **(임시)**.
3. 질문 은행을 면접 방에서 알아보는 방법(받아 적은 말과 견주기)은 Agent 쪽 일이다. 알아본 기록을 남길지는 정하지 않았다.

## 5. `../20261201/` 설계와 다른 점

- 권한 종류 표의 숫자 ID를 없애고 권한 코드를 기본 키로 했다. 권한 연결은 권한 코드를 가리킨다.
- 권한 연결의 숫자 ID를 글자 ID(`PMA`)로 바꾸고, 끝 다섯 칸을 붙였다(일정으로 넣은 줄은 `SYSTEM`).
- 질문 은행 표를 새로 두었다(`../20261201/` 에는 없었다).
- 사내 유저 · 부서 표의 구성을 적었다(사용자가 준 것).
- 코드 그룹(3.59): 끝 다섯 칸을 붙였다(전에는 등록일 · 등록자만, 설치한 줄의 등록자는 NULL → `SYSTEM`). 그룹 이름 유니크를 지우지 않은 줄만 세는 함수 인덱스로 바꿨다. 그룹 코드 모양을 `CHECK` 로도 막는다.
- 코드(3.60): 삭제 유무를 붙이고 수정아이디 · 수정일을 NOT NULL로 했다(처음에는 등록과 같다). 코드 이름 유니크를 함수 인덱스로 바꿨다. 코드 모양을 `CHECK` 로도 막는다.
- 처음 값을 생성 스크립트에 넣었다(전에는 넣지 않았다). `codes.md` 가 한 곳의 원본이다.
