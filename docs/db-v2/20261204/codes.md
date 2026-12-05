# 코드로 관리하는 항목(새 구상)

> 작성: 2026-12-04 · 브랜치 `db-review-20261204` · 2026-12-04 사용자 지시 "코드로 관리할 항목들은 따로 정리하자"
>
> 코드는 시스템 관리 > 코드 관리의 공통 코드 두 표에 둔다: 코드 그룹(`common_code_group`) · 코드(`common_code`). 표 구조는 `system-db.md` 3.4 · 3.5(`../20261201/db-design.md` 3.59 · 3.60에 끝 다섯 칸을 붙인 것, 2026-12-05 사용자 "새 규칙대로")다. 이 문서의 1절 그룹 목록과 2절 그룹별 표("순서 | 코드 | 이름"으로 시작하는 표)는 `tools/db/build-system-20261204.js` 가 읽어 처음 값으로 넣는다. 표 모양을 바꿀 때는 스크립트를 다시 돌려 확인한다.
>
> **표시**: **(결정)** 사용자가 정한 것 · **(권장)** 확인받지 않은 내 권장 · **(임시)** 내가 임의로 정한 것.

## 0. 규칙

1. 코드 값(영문 대문자 · 숫자 · 밑줄)을 표의 칸에 저장하고, 화면의 이름(한국어)과 순서는 코드 표에서 읽는다.
2. 프로그램이 값을 보고 동작하는 그룹(아래 "프로그램이 봄"이 Y)은 저장하는 칸에 `CHECK` 도 둔다. 관리자가 코드 관리 화면에서 그 그룹에 코드를 더해도 프로그램과 `CHECK` 를 함께 고치기 전에는 저장되지 않는다(`../20261201/db-rules.md` 13절 28번과 같다).
3. 저장하는 칸에서 코드 표로 외래 키는 걸지 않는다(`../20261201/db-rules.md` 13절 24번과 같다).
4. 그룹 코드 · 코드 값은 **(임시)** 이름이다. 화면 이름은 사용자가 말한 그대로다.
5. **그룹 코드 · 코드 값은 30자까지다**(2026-12-05 사용자 "니 제안대로 하자". 그전 50자). 관리자가 직접 적는다(2026-12-03 결정 그대로). 코드 값을 그대로 받는 칸(예: 페르소나 배지 색)은 30자로 둔다. "그룹 약자_번호"로 붙이는 안은 프로그램이 읽는 코드의 뜻이 안 보여 택하지 않았다.

## 1. 그룹 목록

| # | 그룹 코드 | 그룹 이름 | 쓰는 칸 | 프로그램이 봄 | 근거 |
|---|---|---|---|---|---|
| 1 | `RECRUITMENT_HALF` | 채용 시즌 반기 | `new_grad_recruitment.recruitment_half` | N | **(결정)** 2026-12-04 |
| 2 | `RECRUITMENT_STATUS` | 채용 시즌 상태 | `new_grad_recruitment.status` | Y | **(결정)** 2026-12-04 |
| 3 | `APPLICANT_TYPE` | 유형 | `new_grad_applicant.applicant_type` · `agent.applicant_type` · `experienced_applicant.applicant_type` | Y | **(결정)** 2026-12-04. 신입 · 경력을 한 그룹으로 합치고 유형 표를 두지 않는다(같은 날 사용자 "그렇게 확정하자") |
| 4 | `NEW_GRAD_APPLICANT_TYPE_RULE` | 신입 유형 판정 | (칸 없음. 기본사항을 올릴 때 서버가 읽는다) | Y | **(권장)** `new-grad-db.md` 2절 4번 |
| 5 | `NEW_GRAD_INTERVIEW_KIND` | 신입 면접 종류 | 평가위원조 · 지원자 일정 · 면접위원 일정 · 질문 묶음의 `interview_kind_code` | Y | **(결정)** 2026-12-04 |
| 6 | `REPORT_GENERATION_STATUS` | 사전 리포트 상태 | `new_grad_pre_interview_report.generation_status` · 경력 `experienced_pre_interview_report.generation_status` | Y | **(권장)** `new-grad-generation-db.md` 2.1 |
| 7 | `QUESTION_RESULT` | 질문 생성 결과 | `new_grad_question_set.generation_result` · 경력 `experienced_question_set.generation_result` | Y | **(결정)** 2026-12-04. 목업 코드 관리와 같은 그룹 코드 |
| 8 | `GENERATION_CAUSE` | 만든 까닭 | 신입 두 표의 `creation_cause` · `needs_regeneration_cause`, 경력 두 표의 `creation_cause` | Y | **(권장)** 같은 곳 2.2 |
| 9 | `JUDGMENT_RESULT` | 판단 결과 | `new_grad_question_type_judgment.judgment_result` · 경력 `experienced_question_type_judgment.judgment_result` | Y | **(권장)** 같은 곳 3.4 |
| 10 | `QUESTION_LENGTH` | 질문 길이 | `persona.question_length` | Y | **(권장)** `persona-db.md` 2절 8번 |
| 11 | `QUESTION_TARGET` | 질문 대상 | `new_grad_question_type_judgment.target_kind` · `question_type.target_kind` · 경력 `experienced_question_type_judgment.target_kind` (질문 유형 표를 다시 정하면 그 표의 칸도) | Y | **(결정)** 2026-12-04. 목업 코드 관리와 같은 그룹 |
| 12 | `BADGE_COLOR` | 배지 색 | `persona.badge_tone` | N | **(결정)** 2026-12-04 사용자 "배지색을 코드값으로 관리하고 선택하는 화면을 만들자" |
| 13 | `TRACK` | 구분 | `agent.track` | Y | **(권장)** `agent-db.md` |
| 14 | `RULE_UNSURE` | 애매할 때 | `question_type.unsure_action` | Y | **(권장)** `agent-db.md`. 목업 코드 관리와 같은 그룹 코드 |
| 15 | `ATTACHMENT_STATUS` | 첨부파일 상태 | `experienced_applicant_attachment.extraction_status` | Y | **(권장)** 2026-12-05 경력 설계(`experienced-db.md`). 사용자 "옮기자" |
| 16 | `EXTRACTION_METHOD` | 추출 방법 | `experienced_applicant_attachment.extraction_method` | Y | **(권장)** 2026-12-05 경력 설계(`experienced-db.md`). 사용자 "옮기자" |
| 17 | `FILE_KIND` | 원본 형식 | `experienced_applicant_attachment.file_kind` | Y | **(권장)** 2026-12-05 경력 설계(`experienced-db.md`). 사용자 "옮기자" |
| 18 | `ATTACHMENT_USAGE` | 첨부파일을 쓴 결과 | `experienced_pre_interview_report_attachment.usage_status` | Y | **(권장)** 2026-12-05 경력 설계(`experienced-db.md`). 사용자 "옮기자" |
| 19 | `IMPORT_STATUS` | 불러오기 결과 | `experienced_applicant_import.import_status` | Y | **(권장)** 2026-12-05 경력 설계(`experienced-db.md`). 사용자 "옮기자" |
| 20 | `IMPORT_RESULT` | 지원자별 불러오기 결과 | `experienced_applicant_import_result.result_code` | Y | **(권장)** 2026-12-05 경력 설계(`experienced-db.md`). 사용자 "옮기자" |
| 21 | `SCHEDULE_MATCH` | 일정 맞춤 결과 | `experienced_interview_schedule.match_status` | Y | **(권장)** 2026-12-05 경력 설계(`experienced-db.md`). 사용자 "옮기자" |
| 22 | `SESSION_STATUS` | 면접 방 상태 | `experienced_interview_session.session_status` | Y | **(권장)** 2026-12-05 경력 설계(`experienced-db.md`). 사용자 "옮기자" |
| 23 | `SPEAKER` | 말한 사람 | `experienced_interview_utterance.speaker` | Y | **(권장)** 2026-12-05 경력 설계(`experienced-db.md`). 사용자 "옮기자" |
| 24 | `REPORT_JOB` | AI 리포트 상태 | `experienced_interview_report.report_status` | Y | **(권장)** 2026-12-05 경력 설계(`experienced-db.md`). 사용자 "옮기자" |
| 25 | `REPORT_SKIP_REASON` | 리포트를 만들지 않은 까닭 | `experienced_interview_report.skip_reason` | Y | **(권장)** 2026-12-05 경력 설계(`experienced-db.md`). 사용자 "옮기자" |
| 26 | `GRANT_SOURCE` | 권한을 받은 곳 | `permission_assignment.grant_source` | Y | **(결정)** 2026-12-05 `system-db.md` 사용자 "권장안대로" |
| 27 | `QUESTION_BANK_FIELD` | 질문 은행 분야 | `question_bank.job_field` | N | **(결정)** 2026-12-05 `system-db.md` |
| 28 | `MAIL_JOB` | 메일 발송 상태 | `experienced_mail_delivery.delivery_status` | Y | **(권장)** 2026-12-05 `REPORT_JOB` 과 나눔(목업 그대로) |

## 2. 그룹별 코드

### 2.1 `RECRUITMENT_HALF` — 채용 시즌 반기

| 순서 | 코드 | 이름 |
|---|---|---|
| 1 | `H1` | 상반기 |
| 2 | `H2` | 하반기 |

- 채용 시즌을 만들 때 고른다. 화면이 연도 · 반기로 시즌 이름을 제안한다(`../20261201/` 3.2a).
- 프로그램이 값을 보고 동작하지 않으므로 반기를 더할 수 있다. 다만 지금 `CHECK (recruitment_half IN ('H1', 'H2'))` 가 있으므로 더하려면 `CHECK` 도 고친다 **(임시: CHECK를 둘지)**.

### 2.2 `RECRUITMENT_STATUS` — 채용 시즌 상태

| 순서 | 코드 | 이름 | 뜻 |
|---|---|---|---|
| 1 | `READY` | 준비 중 | 만들었지만 아직 지원자 파일을 올리지 않은 시즌 **(권장: 뜻)** |
| 2 | `OPEN` | 진행 중 | 지원자 · 일정을 올리고 질문을 만들고 면접을 보는 시즌 |
| 3 | `CLOSED` | 마감 | 보기만 되는 시즌 |

상태가 바뀌는 때 **(권장, 확인 전)**:

| 지금 | 다음 | 언제 | 누가 |
|---|---|---|---|
| (없음) | 준비 중 | 시즌을 만들 때 | 관리자 |
| 준비 중 | 진행 중 | 그 시즌에 지원자 파일(기본사항)을 처음 올릴 때 | 서버가 저절로 |
| 진행 중 | 마감 | 관리자가 마감할 때, 또는 마감일(마지막 면접일 다음 날 00:00)이 되었을 때(자동 마감, 2026-12-05 결정) | 관리자 · 서버(`SYSTEM`) |

- **다시 열기는 없다(결정 2026-12-04)**: 마감에서 진행 중으로 돌아가지 않는다.

- 준비 중에도 파일을 올릴 수 있다(올리면 진행 중이 된다). 마감한 시즌에는 올릴 수 없다(409 `SEASON_CLOSED`).
- 준비 중인 시즌은 면접일이 없으므로 자동 마감 대상이 아니다. 준비 중에서 바로 마감할 수 있다 **(임시: 2026-12-05 목업이 허용으로 반영)**. `CHECK` 는 막지 않는다.
- `CHECK (status IN ('READY', 'OPEN', 'CLOSED'))`. 마감일(`closed_at`)은 상태와 따로 채운다(면접 일정의 마지막 면접일 다음 날 00:00, `new-grad-db.md` 3.1). 마감한 사람 칸은 없고, 누가 마감했는지는 수정아이디에 남는다(자동 마감은 `SYSTEM`).
- `../20261201/` 3.2a는 진행 중 · 마감 둘이었다. 준비 중은 새로 생겼다.

### 2.3 `APPLICANT_TYPE` — 유형 (결정: 신입 · 경력 한 그룹)

| 순서 | 코드 | 이름 | 추가 내용 1: 구분 |
|---|---|---|---|
| 1 | `OPEN` | 공채 | `NEW_GRAD` |
| 2 | `INTERN` | 인턴 | `NEW_GRAD` |
| 3 | `SCHOLARSHIP` | 장학생 | `NEW_GRAD` |
| 4 | `PHD` | 신입박사 | `EXPERIENCED` |
| 5 | `CAREER` | 기업경력 | `EXPERIENCED` |
| 6 | `CAREER_PHD` | 기업경력+박사 | `EXPERIENCED` |
| 7 | `CAREER_MASTER` | 기업경력+석사 | `EXPERIENCED` |

- 신입 지원자 표 · 에이전트 표의 `applicant_type` 에 코드를 저장한다. 두 표 모두 `CHECK` 를 두지 않고 이 코드 그룹으로만 관리한다(2026-12-05 사용자 "코드로 관리하자". 유형을 늘릴 때 코드만 더하면 되게). 서버가 넣을 때 코드 그룹에 있는지, 구분이 추가 내용 1과 맞는지(신입 지원자 표는 `NEW_GRAD`) 확인한다. 칸 길이는 둘 다 30자(코드 최대 길이).
- 처음 이름은 `NEW_GRAD_APPLICANT_TYPE`(신입 셋)이었다. 에이전트를 다시 정하며(2026-12-04) 유형 표(`../20261201/` 3.15)를 두지 않고 이 그룹으로 합쳤다(2026-12-04 사용자 "그렇게 확정하자", `agent-db.md` 4절 1번). 유형을 더하거나 고치는 화면이 목업에 없고, 유형마다 딸린 설정은 모두 에이전트에 붙어 있어서다.
- 경력 지원자 표의 `applicant_type` 은 불러올 때 서버가 학력 · 근무경력으로 정한다(`experienced-db.md` 2절 3번, 2026-12-05 사용자). 맞는 유형이 없으면 NULL.
- 추가 내용 1 = 구분 코드(2.13). 코드 그룹 설명에 "추가 내용 1 = 구분"이라고 적는다. 경력 코드 글자(`PHD` 등)는 **(임시)** 다.

### 2.4 `NEW_GRAD_APPLICANT_TYPE_RULE` — 신입 유형 판정 (권장)

기본사항의 값으로 유형(공채 · 인턴 · 장학생)을 정하는 규칙. 어느 항목인지 아직 모르므로 코드는 비워 두고, 정해지면 관리자가 코드 관리 화면에서 더한다.

| 칸 | 넣는 것 |
|---|---|
| 코드 | 규칙 이름(예 `RULE_01`) |
| 이름 | 규칙 설명(예 "채용구분이 인턴이면 인턴") |
| 추가 내용 1 | 기본사항 항목 이름(예 "채용구분") |
| 추가 내용 2 | 그 항목의 값(예 "인턴") |
| 추가 내용 3 | 유형 코드(2.3의 코드) |
| 순서 | 앞의 규칙부터 맞춰 보고 처음 맞는 것을 쓴다 |

- 쓰지 않는 규칙은 사용을 끈다. 사용 중인 규칙이 하나도 없으면 기본사항을 올릴 수 없다(400 `APPLICANT_TYPE_RULE_EMPTY` **(임시)**).
- 상세 규칙은 `new-grad-db.md` 2절 4번.

### 2.5 `NEW_GRAD_INTERVIEW_KIND` — 신입 면접 종류

| 순서 | 코드 | 이름 |
|---|---|---|
| 1 | `PERSONALITY` | 인성 면접 |
| 2 | `JOB` | 직무 면접 |

- 2026-12-04 사용자 지시 "평가위원조의 면접종류코드도 코드로 관리하자". 신입 면접 일정 표 셋(`new-grad-schedule-db.md`)의 `interview_kind_code` 에 저장한다.
- 일정 파일 네 칸과 조를 면접 종류로 나누고, 면접 줄 · 질문과 잇는 데 프로그램이 이 값을 보므로 `CHECK (interview_kind_code IN ('PERSONALITY', 'JOB'))` 도 둔다.
- **에이전트 표와의 관계(권장)**: 면접 종류는 에이전트 표(`agent-db.md`)의 줄이다. 에이전트의 `interview_kind_code` 는 신입 처음 두 줄이 이 그룹의 `PERSONALITY` · `JOB` 이고, 관리자가 더한 신입 면접 종류는 `KIND_` + 순번(임시)이다. 이 그룹은 **일정 파일의 두 칸**(인성 · 직무, 2026-12-03 결정)을 나누는 데만 쓰고, 질문 묶음은 면접 종류 코드 대신 에이전트 ID를 가리킨다(`agent-db.md` 2절 6번). 그래서 새로 더한 신입 면접 종류는 일정 파일에 칸이 없다(일정은 인성 · 직무만).

### 2.6 `REPORT_GENERATION_STATUS` — 사전 리포트 상태 (권장)

| 순서 | 코드 | 이름 |
|---|---|---|
| 1 | `RUNNING` | 만드는 중 |
| 2 | `RETRY` | 다시 시도 기다림 |
| 3 | `SUCCEEDED` | 만들어짐 |
| 4 | `FAILED` | 실패 |

- 상태가 바뀌는 때는 `new-grad-generation-db.md` 2.1. `RETRY` 는 2026-12-04에 새로 생겼다(시도 횟수를 남기기로 하면서).

### 2.7 `QUESTION_RESULT` — 질문 생성 결과 (결정)

2026-12-04 사용자 "반영해줘": 그룹 코드를 목업 코드 관리(`mocks/codes.js`)와 같은 `QUESTION_RESULT` 로 하고(처음 이름 `QUESTION_GENERATION_RESULT`), 화면에만 쓰는 두 값도 코드에 둔다.

| 순서 | 코드 | 이름 | 저장 |
|---|---|---|---|
| 1 | `OK` | 정상 | 저장 |
| 2 | `SHORT` | 개수 부족 | 저장 |
| 3 | `FALLBACK` | 대체 질문 | 저장 |
| 4 | `FAILED` | 실패 | 저장 |
| 5 | `NONE` | 만들기 전 | 화면만(지금 쓰는 기본 묶음이 없음) |
| 6 | `RUNNING` | 만드는 중 | 저장 |
| 7 | `RETRY` | 다시 시도 기다림 | 저장 |
| 8 | `SKIPPED` | 만들지 않음 | 화면만(에이전트의 사용 여부가 `N`) |

- 순서 1 ~ 6 · 8은 목업 그대로다. `RETRY` 는 2026-12-04에 새로 생겼다. 목업 세션 의견(2026-12-04): 설명 "만들지 못해 다시 시도할 차례를 기다린다", 화면 색은 경고(`warn`), 목업 코드 관리에서는 `RUNNING` 과 `SKIPPED` 사이에 둔다(이 표의 순서와 같다).
- 저장 칸(`generation_result`)의 `CHECK` 에는 저장하는 여섯만 둔다. `NONE` · `SKIPPED` 는 서버가 읽을 때 정해 화면에 준다(`new-grad-generation-db.md` 2.5).
- 개수 부족 · 대체 질문은 다시 시도하지 않는다(`new-grad-generation-db.md` 2.1의 2번).

### 2.8 `GENERATION_CAUSE` — 만든 까닭 (권장)

| 순서 | 코드 | 이름 |
|---|---|---|
| 1 | `FIRST` | 처음 |
| 2 | `APPLICANT_INFO_CHANGED` | 지원자 정보가 바뀜 |
| 3 | `MANUAL` | 다시 만들기를 누름 |
| 4 | `ATTACHMENT_CHANGED` | 첨부파일이 바뀜 |

- 신입은 `FIRST` · `APPLICANT_INFO_CHANGED` · `MANUAL`, 경력은 `FIRST` · `ATTACHMENT_CHANGED` · `MANUAL` 을 쓴다(각 표의 `CHECK`).
- 경력 사전 리포트 · 질문 묶음의 만든 까닭은 `FIRST` · `ATTACHMENT_CHANGED`(다시 추출해 첨부파일이 바뀜, 자동으로 다시 만듦) · `MANUAL` 셋이다(`experienced-db.md` 2절 9번, 2026-12-05).
- 질문 묶음의 만든 쪽(`DEFAULT` · `INTERVIEWER`)과 범위(`ALL` · `SELECTED`)는 화면에 이름으로 내지 않는 내부 값이라 코드 그룹에 두지 않고 `CHECK` 만 둔다 **(임시)**.

### 2.9 `JUDGMENT_RESULT` — 판단 결과 (권장)

| 순서 | 코드 | 이름 |
|---|---|---|
| 1 | `HIT` | 해당 |
| 2 | `MISS` | 해당 없음 |
| 3 | `UNKNOWN` | 판단 불가 |
| 4 | `VALUE_MISMATCH` | 값 불일치 |

- 뜻은 `../20261201/` 3.30의 4번. 질문 대상(`RULE` · `ALL`)은 2.11.

### 2.10 `QUESTION_LENGTH` — 질문 길이 (권장)

| 순서 | 코드 | 이름 |
|---|---|---|
| 1 | `SHORT` | 짧게 (한 문장) |
| 2 | `MEDIUM` | 보통 |
| 3 | `LONG` | 자세히 (배경 설명 포함) |

- 이름은 목업 `lib/labels.js` 의 `QUESTION_LENGTH` 그대로다. 페르소나의 이름 배지 색(`badge_tone`)은 화면 모양 값이라 코드 그룹에 두지 않는다 **(임시)**.

### 2.11 `QUESTION_TARGET` — 질문 대상 (결정)

| 순서 | 코드 | 이름 |
|---|---|---|
| 1 | `RULE` | 조건에 해당하는 지원자 |
| 2 | `ALL` | 모든 지원자 |

- 목업 코드 관리 · `lib/labels.js` 의 `QUESTION_TARGET` 그대로다(2026-12-04 사용자 "반영해줘").
- 지금은 판단 결과 표의 `target_kind`(판단한 때의 질문 대상을 옮겨 적은 값)에 쓴다. 질문 유형 표를 다시 정하면 그 표의 질문 대상 칸도 이 그룹을 쓴다. 프로그램이 값을 보므로 `CHECK (target_kind IN ('RULE', 'ALL'))` 도 둔다.

### 2.12 `BADGE_COLOR` — 배지 색 (결정: 그룹, 임시: 색 열 가지)

2026-12-04 사용자 지시 "배지색을 코드값으로 관리하고 선택하는 화면을 만들자. 목업에 어울리는 배지색 10개를 코드로 만들어줘". 이름 배지(지금은 페르소나)의 색을 관리자가 고른다.

| 순서 | 코드 | 이름 | 추가 내용 1: 밝은 화면 색(RGB) | 추가 내용 2: 어두운 화면 색(RGB) | 추가 내용 3: 화면 클래스 |
|---|---|---|---|---|---|
| 1 | `NAVY` | 남색 | `20 40 160` | `116 148 255` | `tone-brand` |
| 2 | `GREEN` | 초록 | `4 133 96` | `52 199 148` | `tone-ok` |
| 3 | `GRAY` | 회색 | `139 149 161` | `112 117 128` | `tone-neutral` |
| 4 | `TEAL` | 청록 | `13 128 140` | `45 190 200` | `tone-teal` |
| 5 | `SKY` | 하늘 | `2 132 199` | `56 189 248` | `tone-sky` |
| 6 | `VIOLET` | 보라 | `109 40 217` | `167 139 250` | `tone-violet` |
| 7 | `PLUM` | 자주 | `147 51 160` | `214 120 220` | `tone-plum` |
| 8 | `OLIVE` | 올리브 | `101 120 20` | `170 190 70` | `tone-olive` |
| 9 | `BROWN` | 갈색 | `120 80 50` | `196 150 110` | `tone-brown` |
| 10 | `SLATE` | 청회색 | `71 85 105` | `148 163 184` | `tone-slate` |

- **색을 고른 기준**: 목업의 배지는 색 면 없이 **작은 색 점 + 회색 글자**다(`main.css` 의 `.badge`). 그래서 점 하나로 서로 구별되는 색상(色相)을 골랐다. 1 ~ 3은 목업에 이미 있는 `brand` · `ok` · `neutral` 그대로이고, 4 ~ 10은 새로 더한 색이다. 어두운 화면 색은 목업의 다른 색처럼 밝기를 올린 값이다.
- **빼는 색**: 빨강 · 주황 · 분홍은 넣지 않는다. 목업에서 빨강(`bad`)은 오류, 주황(`warn`)은 경고, 분홍(`live`)은 "진행 중(깜빡임)"을 뜻해 이름 배지에 쓰면 상태로 잘못 읽힌다(2026-12-02 모양 점검과 같다).
- **추가 내용 세 칸**: 1 · 2는 화면이 점을 칠할 색, 3은 목업의 CSS 클래스 이름이다. 코드 그룹 설명에 "추가 내용 1 = 밝은 화면 RGB, 2 = 어두운 화면 RGB, 3 = 화면 클래스"라고 적는다. 관리자가 코드 관리에서 색을 더하면 화면은 추가 내용 1 · 2의 RGB로 점을 칠한다(클래스가 없어도 된다).
- **프로그램이 보지 않는다**: 색은 화면 모양에만 쓰이고 서버 동작이 달라지지 않는다. 그래서 `badge_tone` 에 `CHECK` 를 두지 않는다. 관리자가 코드를 더하면 바로 고를 수 있다. 사용을 끈 색은 새로 고를 수 없고, 이미 그 색인 페르소나는 그대로 보인다.
- `GRAY` 의 이름은 처음 "회색(점 없음)"이었으나, 목업 세션 의견(2026-12-04)에 따라 "회색"으로 하고 이름 배지에서는 회색 점을 그린다(상태 배지의 "점 없음"과 섞지 않는다).
- 색 이름 · RGB 값은 **(임시)** 다. 목업 화면으로 보고 고친다.

### 2.13 `TRACK` — 구분 (권장)

| 순서 | 코드 | 이름 |
|---|---|---|
| 1 | `NEW_GRAD` | 신입 |
| 2 | `EXPERIENCED` | 경력 |

- 에이전트 표의 `track` 에 저장한다. 신입 · 경력에 따라 질문 만들기 · 면접 AI가 다르게 동작하므로 `CHECK` 도 둔다. 유형 코드(2.3)의 추가 내용 1도 이 코드다.

### 2.14 `RULE_UNSURE` — 애매할 때 (권장)

| 순서 | 코드 | 이름 |
|---|---|---|
| 1 | `SKIP` | 질문 만들지 않음 |
| 2 | `ASK` | 질문 만들기 |

- 질문 유형 표의 `unsure_action` 에 저장한다. 대상 조건 판단이 "판단 불가"일 때 서버가 이 값을 보고 질문을 만들지 정하므로 `CHECK (unsure_action IN ('SKIP', 'ASK'))` 도 둔다. 그룹 코드는 목업 코드 관리(`mocks/codes.js`)와 같다.

### 2.15 `ATTACHMENT_STATUS` — 첨부파일 상태 (권장)

| 순서 | 코드 | 이름 | 뜻 |
|---|---|---|---|
| 1 | `WAITING` | 받기 전 | 목록은 받았고 파일은 아직 |
| 2 | `DOWNLOAD_FAILED` | 받기 실패 | API로 파일을 받지 못함 |
| 3 | `RUNNING` | 추출 중 | 파일을 받아 글자를 뽑는 중 |
| 4 | `OK` | 정상 | |
| 5 | `LOW` | 글자 적음 | 뽑힌 글자가 너무 적음 |
| 6 | `FAILED` | 실패 | 추출 실패 |

- 받기 전 → 추출 중 → 정상 · 글자 적음 · 실패, 받지 못하면 받기 실패. 다시 추출하면 받기 실패는 받기부터, 나머지는 추출 중으로 간다(`experienced-db.md` 2절 5번).

### 2.16 `EXTRACTION_METHOD` — 추출 방법 (권장)

| 순서 | 코드 | 이름 |
|---|---|---|
| 1 | `TEXT` | 텍스트 추출 |
| 2 | `OCR` | OCR |

- 워드 · PPT · PDF는 텍스트 추출, 이미지 · 스캔한 PDF는 OCR(2026-11-27 사용자 결정).

### 2.17 `FILE_KIND` — 원본 형식 (권장)

| 순서 | 코드 | 이름 |
|---|---|---|
| 1 | `WORD` | 워드 |
| 2 | `PPT` | PPT |
| 3 | `PDF` | PDF |
| 4 | `IMAGE` | 이미지 |
| 5 | `OTHER` | 기타 |

- 파일명의 확장자로 서버가 정한다. 확장자와 형식의 짝은 서버 코드에 둔다 **(권장)**.

### 2.18 `ATTACHMENT_USAGE` — 첨부파일을 쓴 결과 (권장)

| 순서 | 코드 | 이름 |
|---|---|---|
| 1 | `USED` | 썼음 |
| 2 | `FAILED` | 추출 실패라 뺌 |
| 3 | `LOW` | 글자 적음이라 뺌 |
| 4 | `DOWNLOAD_FAILED` | 받지 못해 뺌 |

### 2.19 `IMPORT_STATUS` — 불러오기 결과 (권장)

| 순서 | 코드 | 이름 |
|---|---|---|
| 1 | `RUNNING` | 불러오는 중 |
| 2 | `SUCCEEDED` | 성공 |
| 3 | `FAILED` | 실패 |

### 2.20 `IMPORT_RESULT` — 지원자별 불러오기 결과 (권장)

| 순서 | 코드 | 이름 |
|---|---|---|
| 1 | `NEW` | 새로 받음 |
| 2 | `EXISTS` | 이미 있어 건너뜀 |

- 2026-12-05 사용자 결정 "새 지원자만 받음"(`experienced-db.md` 2절 2번).

### 2.21 `SCHEDULE_MATCH` — 일정 맞춤 결과 (권장)

| 순서 | 코드 | 이름 |
|---|---|---|
| 1 | `MATCHED` | 맞춤 |
| 2 | `DUPLICATE` | 같은 일정이 두 번 옴 |
| 3 | `UNKNOWN_KIND` | 모르는 면접 종류 |
| 4 | `NO_TYPE` | 유형을 정하지 못한 지원자 |
| 5 | `NO_APPLICANT` | 기본사항에 없는 지원자 |

- 맞춤이 아닌 넷은 불러오기 결과에 알린다(`experienced-db.md` 2절 6번).

### 2.22 `SESSION_STATUS` — 면접 방 상태 (권장)

| 순서 | 코드 | 이름 |
|---|---|---|
| 1 | `CREATED` | 시작 전 |
| 2 | `LIVE` | 진행 중 |
| 3 | `ENDED` | 끝남 |

### 2.23 `SPEAKER` — 말한 사람 (권장)

| 순서 | 코드 | 이름 |
|---|---|---|
| 1 | `INTERVIEWER` | 면접위원 |
| 2 | `CANDIDATE` | 지원자 |
| 3 | `UNKNOWN` | 미확인 |

- 말한 사람을 알아낸 방법(`speaker_method`)은 화면에 이름으로 나오지 않아 코드로 두지 않는다(아래 "코드로 두지 않는 값").

### 2.24 `REPORT_JOB` — AI 리포트 상태 (권장)

| 순서 | 코드 | 이름 |
|---|---|---|
| 1 | `PENDING` | 대기 |
| 2 | `RUNNING` | 만드는 중 |
| 3 | `RETRY` | 다시 시도 예정 |
| 4 | `SUCCEEDED` | 만들어짐 |
| 5 | `FAILED` | 실패 |
| 6 | `SKIPPED` | 만들지 않음 |

- 그룹 코드 · 이름은 목업(`lib/labels.js` 의 `REPORT_JOB`, `mocks/codes.js`) 그대로다(2026-12-05. 처음에는 메일과 한 그룹 `JOB_STATUS` 로 "됨 · 하지 않음"이라 했으나 목업과 달라 나눴다). 메일 발송은 2.28.

### 2.25 `REPORT_SKIP_REASON` — 리포트를 만들지 않은 까닭 (권장)

| 순서 | 코드 | 이름 |
|---|---|---|
| 1 | `NO_AGENT` | 맞는 에이전트 없음 |
| 2 | `AGENT_OFF` | 에이전트 사용 안 함 |
| 3 | `LIVE_OFF` | 면접 AI 사용 안 함 |

### 2.26 `GRANT_SOURCE` — 권한을 받은 곳 (결정)

| 순서 | 코드 | 이름 |
|---|---|---|
| 1 | `MANUAL` | 관리자가 줌 |
| 2 | `NEW_GRAD_SCHEDULE` | 신입 면접 일정 |
| 3 | `EXPERIENCED_SCHEDULE` | 경력 면접 일정 |

- 관리자가 주는 것은 관리자 권한뿐이고, 면접위원 권한은 일정으로만 생긴다(`system-db.md` 2절).

### 2.27 `QUESTION_BANK_FIELD` — 질문 은행 분야 (결정: 그룹, 임시: 처음 값)

| 순서 | 코드 | 이름 |
|---|---|---|
| 1 | `SW` | SW |
| 2 | `AI` | AI |
| 3 | `HW` | HW |

- 프로그램이 값을 보고 동작하지 않으므로 `CHECK` 를 두지 않는다. 관리자가 코드 관리에서 더한다. 처음 값은 목업 견본 그대로 **(임시)**.

### 2.28 `MAIL_JOB` — 메일 발송 상태 (권장)

| 순서 | 코드 | 이름 |
|---|---|---|
| 1 | `PENDING` | 대기 |
| 2 | `RUNNING` | 보내는 중 |
| 3 | `RETRY` | 다시 시도 예정 |
| 4 | `SUCCEEDED` | 발송됨 |
| 5 | `FAILED` | 실패 |
| 6 | `SKIPPED` | 보내지 않음 |

- 목업(`lib/labels.js` 의 `MAIL_JOB`) 그대로다(2026-12-05). 코드 값은 `REPORT_JOB` 과 같고 이름만 다르다. 저장하는 칸의 `CHECK` 도 같은 여섯이다.

### 코드로 두지 않는 값

- 질문 묶음의 만든 쪽(`creator_kind`) · 만든 범위(`regeneration_scope`): 화면에 이름으로 보이지 않는 내부 값이라 `CHECK` 만 둔다(2026-12-04 점검). 페르소나 배지 색은 2.12로 코드가 되었다.
- 지원자 파일의 학력구분 · 병역구분 같은 값: 채용 시스템이 정한 글자를 그대로 저장한다. 우리가 값을 정하지 않는다.
- 경력에서 화면에 이름으로 나오지 않는 내부 값: 추천 출처(`origin_kind`), 채택 방법(`adoption_method`), 말한 사람을 알아낸 방법(`speaker_method`), 받아 적은 말의 출처(`transcript_source`, 2026-12-05), 경력 질문 묶음의 만든 쪽 · 범위. `CHECK` 만 둔다(2026-12-05).
- 경력 뷰에서 받는 글자(발굴경로 · 문서유형 · 활동구분 · 어학/자격 구분): 화면에 보이기만 하므로 받은 글자 그대로 둔다(2026-12-05).
- 숫자 설정(경력 최종 면접 뒤 숨기기 30일, 다시 시도 3번 · 5분 · 멈춤 30분): 값 목록이 아니라 서버 설정에 둔다 **(임시)**.

- 신입 면접 시각(`new_grad_applicant_schedule.time_slot`): 파일의 글자 "오전" · "오후"를 그대로 저장한다(2026-12-04 사용자 결정). `CHECK (time_slot IS NULL OR time_slot IN ('오전', '오후'))`.

## 3. 정할 것

1. 채용 시즌 상태 "준비 중"의 뜻과 바뀌는 때(2.2). 권장은 "지원자 파일을 처음 올리면 저절로 진행 중".
2. 준비 중에서 바로 마감할 수 있는지(목업은 허용으로 반영, 임시).
3. 신입 유형 판정을 코드 그룹으로 둘지(2.4).
4. ~~신입 유형을 코드(2.3)와 유형 표(`../20261201/` 3.15) 가운데 어디에 둘지~~ **정함(2026-12-04 사용자 "그렇게 확정하자")**: 신입 · 경력 유형 일곱을 코드 그룹 `APPLICANT_TYPE` 하나로 합치고 유형 표를 두지 않는다. 그래서 면접 종류 · 에이전트 표가 유형 표의 번호 대신 유형 코드 글자를 가리킨다(외래 키 대신 서버가 검사. 신입 지원자 표 · 에이전트 표의 `CHECK` 는 2026-12-05에 뺐다). 남은 것: 경력 유형 코드 글자(임시).
5. 경력 학력의 "구분"(학사 · 석사 · 박사) · "졸업여부"(졸업)는 유형 판정에 쓴다(`experienced-db.md` 2절 3번). 뷰가 주는 글자를 받아 본 뒤, 원본 글자 → 학위로 바꾸는 표를 코드 그룹으로 둘지 정한다.
6. 2.15 ~ 2.25(경력 설계에서 생긴 그룹 열하나)의 그룹 코드 · 코드 · 이름 **(임시)**. 2026-12-05 사용자 "옮기자"로 목록에 올렸다.
