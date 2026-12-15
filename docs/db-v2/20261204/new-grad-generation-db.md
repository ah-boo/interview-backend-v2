# 신입 사전 리포트 · 질문 DB(새 구상)

> **지난 설계 기록(2026-12-15)**: 이 문서는 그때 정한 것과 이유의 기록이다. 그 뒤에 바뀐 것이 모두 반영돼 있지는 않다. 지금 DB 의 모양은 `docs/db-spec-oracle.md`(명세) · `docs/database.md`(결정) · `db/oracle/schema.sql` 을 본다.
>
> 작성: 2026-12-04 · 브랜치 `db-review-20261204` · 기준: `../20261201/db-design.md` 3.26 ~ 3.30, 2026-12-04 사용자 지시 "지원자 질문 화면을 보면 상태값을 저장하는게 필요할 것 같은데 … 리포트나 질문이 정상적으로 만들어 졌는지 상태값, 실패했다면 몇번 정도 재시도 했는지 값등"
>
> 표별 칸(3절)과 생성 스크립트(`new-grad-generation-db.sql`)는 `tools/db/build-newgrad-generation-20261204.js` 가 한 곳에서 만든다. 칸을 바꿀 때는 그 스크립트를 고치고 `node tools/db/build-newgrad-generation-20261204.js` 를 돌린다.
>
> **표시**: **(결정)** 사용자가 정한 것 · **(권장)** 확인받지 않은 내 권장 · **(임시)** 내가 임의로 정한 것.

## 1. 구성

신입 지원자의 사전 리포트 · 질문 묶음 · 질문 · 물었음 표시를 표 **4개**에 둔다. 질문(3.3)은 2026-12-04 사용자 "질문에 대한 설계는 안들어가 있는거 같은데??"로 더했다. 질문 유형 판단 결과 표는 2026-12-11 사용자 결정으로 뺐다 **(결정)**: 보여 줄 화면이 없고, 개발 코드 · AI가 쓰거나 읽지 않는다. 대상 조건 판단(값 불일치면 그 질문 유형으로 만들지 않음)은 질문을 만드는 그때 하고 결과를 저장하지 않는다. 그래서 "왜 이 질문 유형의 질문이 없나"의 근거는 남지 않는다. 필요해지면 그때 다시 만든다. 저장하는 것과 저장하지 않는 것은 2026-12-04 사용자가 권장안대로 정했다 **(결정)**.

| 저장하는가 | 무엇 | 어디에 |
|---|---|---|
| 저장한다 | 사전 리포트 · 질문을 만든 상태, 시도한 횟수, 마지막 시도 때, 다음 시도 때, 실패 까닭 | 아래 표 2개 |
| 저장하지 않고 계산한다 | 올라온 정보(시즌에 어느 파일을 누가 언제 올렸나) | 지원자 정보 표 8개의 줄 · 등록아이디 · 등록일(2.5) |
| 저장하지 않고 계산한다 | 지원자 한 사람의 종합 상태(화면 목록의 한 줄 상태) | 아래 표 2개의 지금 쓰는 줄과 가장 최근 줄(2.5) |

| # | 표 | 화면 이름 | 한 줄 | 키 |
|---|---|---|---|---|
| 1 | `new_grad_pre_interview_report` | 사전 리포트 | 지원자 한 명의 사전 리포트를 한 번 만든 것 | `pre_interview_report_id`(`NGP` + 날짜 + 순번) |
| 2 | `new_grad_question_set` | 질문 묶음 | 지원자 한 명 × 면접 종류 하나의 질문을 한 번 만든 것(기본 묶음 · 면접위원 묶음) | `question_set_id`(`NGQ` + 날짜 + 순번) |
| 3 | `new_grad_question` | 면접 질문 | 묶음 안의 질문 하나(준비된 질문 · 예상 꼬리 질문) | `question_id`(`NGI` + 날짜 + 순번) |
| 4 | `new_grad_question_asked_mark` | 물었음 표시 | 조면접에서 면접위원 한 명이 질문 하나를 물었다고 표시한 것(2026-12-05 사용자 결정) | (`question_id`, `employee_number`) |

```mermaid
erDiagram
    new_grad_recruitment ||--o{ new_grad_pre_interview_report : "recruitment_id"
    new_grad_recruitment ||--o{ new_grad_question_set : "recruitment_id"
    new_grad_applicant ||..o{ new_grad_pre_interview_report : "시즌 · 접수번호"
    agent ||--o{ new_grad_question_set : "agent_id"
    new_grad_applicant_schedule ||..o{ new_grad_question_set : "시즌 · 면접 종류 코드 · 접수번호"
    new_grad_pre_interview_report |o--o{ new_grad_question_set : "pre_interview_report_id"
    new_grad_question_set |o--o{ new_grad_question_set : "base_question_set_id"
    new_grad_question_set ||--o{ new_grad_question : "question_set_id"
    new_grad_question |o--o{ new_grad_question : "parent_question_id"
    new_grad_question_set ||--o{ new_grad_question : "generated_question_set_id"
    persona |o--o{ new_grad_question : "persona_id"
    new_grad_question ||--o{ new_grad_question_asked_mark : "question_id"

    new_grad_pre_interview_report {
        VARCHAR2 pre_interview_report_id PK "NGP + 날짜 + 순번"
        VARCHAR2 recruitment_id FK
        VARCHAR2 applicant_number "접수번호"
        VARCHAR2 generation_status "RUNNING RETRY SUCCEEDED FAILED"
        NUMBER attempt_count "시도 횟수"
        TIMESTAMP last_attempted_at
        TIMESTAMP next_attempt_at
        CLOB content
        VARCHAR2 is_current
    }
    new_grad_question_set {
        VARCHAR2 question_set_id PK "NGQ + 날짜 + 순번"
        VARCHAR2 recruitment_id FK
        VARCHAR2 agent_id FK "유형 × 면접 종류"
        VARCHAR2 applicant_number "접수번호"
        VARCHAR2 generation_result "RUNNING RETRY OK SHORT FALLBACK FAILED"
        NUMBER attempt_count "시도 횟수"
        TIMESTAMP last_attempted_at
        TIMESTAMP next_attempt_at
        VARCHAR2 pre_interview_report_id FK
        VARCHAR2 base_question_set_id FK
        VARCHAR2 is_current
    }
    new_grad_question {
        VARCHAR2 question_id PK "NGI + 날짜 + 순번"
        VARCHAR2 question_set_id FK
        VARCHAR2 parent_question_id FK "예상 꼬리 질문의 위 질문"
        VARCHAR2 copied_from_question_id FK
        VARCHAR2 persona_id FK "만들 때 쓴 페르소나"
        VARCHAR2 generated_question_set_id FK "AI가 만든 묶음"
        NUMBER sequence_number
        VARCHAR2 question_text
        VARCHAR2 is_fallback
    }
    new_grad_question_asked_mark {
        VARCHAR2 question_id PK, FK
        VARCHAR2 employee_number PK "면접위원 사번"
    }
```

- 실선은 외래 키, 점선은 외래 키 없이 글자로 잇는 것이다.
- **기본 키는 채용 시즌 ID와 같은 방식이다(결정, 2026-12-04 사용자 지시 "아이디를 숫자로 하지말고 채용시즌과 동일한 방식으로")**: 머리글자 3자리 + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호를 앞을 0으로 채워 붙인다. 머리글자는 사전 리포트 `NGP`, 질문 묶음 `NGQ`, 번호는 8자리다 **(결정, 2026-12-04 사용자 "그런식으로 만들자")**. 질문은 `NGI`(Interview question) **(임시: 머리글자)**. 물었음 표시는 다른 표가 가리키지 않아 ID 없이 (질문, 면접위원)이 키다. 질문 표에 칸을 더하지 않고 표를 따로 두는 것은 면접위원 여러 명이 같은 기본 묶음에 각자 표시하기 때문이다 **(결정, 2026-12-05 사용자 "권장대로 만들자")**. 예 `NGP2026120400000001`(19자리). 시퀀스는 표마다 두지 않고 공유 시퀀스를 쓴다: 사전 리포트는 신입용 `new_grad_sequence`, 질문 묶음 · 질문은 질문용 `question_sequence`(`sequences.md`, 결정 2026-12-04).
- **신입 전용 표로 둔다(권장)**. `../20261201/` 은 신입 · 경력이 함께 쓰는 표(`pre_interview_report` · `interview_question_set`)였고 지원자 번호(`applicant_id`) · 면접 번호(`interview_id`)로 이었다. 새 구상의 신입은 (채용 시즌, 접수번호)가 키이고, 면접 하나는 지원자 일정의 (시즌, 면접 종류, 접수번호) 한 줄이다(`new-grad-schedule-db.md` 3.2). 그래서 같은 글자 키로 잇는다. 경력은 경력 DB를 다시 정할 때 같은 모양의 표를 따로 둘지 함께 쓸지 정한다(4절 1번).
- 질문에는 채용 시즌 칸을 두지 않는다 **(권장)**. 묶음을 따라가면 나오고, 묶음이 채용 시즌으로 외래 키를 건다.
- 질문 유형(`question_type_id`) · 에이전트(`agent_id`)는 `agent-db.md`, 페르소나는 `persona-db.md` 로 다시 정해 글자 ID로 외래 키를 건다. 질문 묶음은 면접 종류 코드 대신 에이전트 ID를 가리킨다(`agent-db.md` 2절 6번: 신입에도 새 면접 종류를 더할 수 있어서).

## 2. 공통 규칙

### 2.1 상태와 다시 시도

두 표 모두 상태 칸 하나(사전 리포트 `generation_status`, 질문 묶음 `generation_result`)와 시도 칸 셋(`attempt_count` · `last_attempted_at` · `next_attempt_at`)을 둔다. 면접 뒤 AI 리포트 · 메일의 다시 시도(`../20261201/db-rules.md` 13절 3 · 8번)와 같은 방식이다 **(결정: 방식, 2026-12-04)**.

| 지금 | 다음 | 언제 | 바꾸는 칸 |
|---|---|---|---|
| (줄 없음) | 만드는 중 `RUNNING` | 만들기 시작(저녁 자동 생성 · 다시 만들기 · 고른 질문만 다시 만들기) | 새 줄. `attempt_count` = 1, `last_attempted_at` = 지금 |
| 만드는 중 | 결과 | AI가 결과를 냄. 사전 리포트 `SUCCEEDED`, 질문 묶음 `OK` · `SHORT` · `FALLBACK`(가르는 기준은 `../20261201/` 3.28) | `generated_at` = 지금. 같은 트랜잭션에서 이 줄을 지금 쓰는 줄로(2.2) |
| 만드는 중 | 다시 시도 기다림 `RETRY` | 오류가 났고 `attempt_count` 가 최대 시도 횟수보다 적다 | `next_attempt_at` = 지금 + 다시 시도 간격, `failure_reason` = 이번 오류 |
| 다시 시도 기다림 | 만드는 중 | `next_attempt_at` 이 지나 서버가 집어 감 | `attempt_count` + 1, `last_attempted_at` = 지금, `next_attempt_at` = NULL |
| 만드는 중 | 실패 `FAILED` | 오류가 났고 `attempt_count` 가 최대 시도 횟수에 이르렀다 | `failure_reason` = 마지막 오류 |

1. **오류로 보는 것(권장)**: AI가 응답하지 않음 · 시간 초과 · 결과 모양이 틀림 · 서버 오류. 질문 묶음은 질문을 **하나도** 만들지 못한 것도 오류로 본다(마지막 시도까지 그러면 `FAILED`).
2. **다시 시도하지 않는 것**: 질문 묶음의 개수 부족(`SHORT`) · 대체 질문(`FALLBACK`). 오류가 아니라 지원자 정보 · 질문 유형 때문에 생긴 결과라 다시 해도 같다.
3. **다시 시도는 같은 줄을 고친다.** 새 줄은 새로 만들 때(저녁 자동 생성, 다시 만들기, 고른 질문만 다시 만들기)만 넣는다. 그래서 `attempt_count` 는 "이 한 번 만들기에 몇 번 시도했나"다. 실패한 줄을 사람이 다시 만들면 새 줄이 `attempt_count` = 1부터 시작한다.
4. **숫자 설정(임시)**: 최대 시도 횟수 3번, 다시 시도 간격 5분, 만드는 중이 30분을 넘으면 서버가 멈춘 것으로 보고 오류로 친다(위 표의 "오류가 났고"로 간다). 화면에서 고치지 않는 숫자라 표에 두지 않고 서버 설정 파일에 둔다(`../20261201/db-rules.md` 13절 27번).
5. **사전 리포트가 먼저(권장)**: 기본 질문 묶음은 그 지원자의 사전 리포트가 `SUCCEEDED` 또는 `FAILED` 가 된 뒤에 만든다. 리포트가 다시 시도를 기다리는 동안에는 질문을 만들지 않는다. 리포트가 `FAILED` 면 리포트 없이 만든다(`pre_interview_report_id` NULL, `../20261201/` 과 같다).
6. 다시 시도는 사람이 누른 것이 아니므로 수정아이디는 `SYSTEM` 이다. 처음 줄의 등록아이디는 누른 사람의 사번, 저녁 자동 생성이면 `SYSTEM` 이다.
7. 다시 시도할 줄 찾기: `generation_status = 'RETRY' AND next_attempt_at <= SYSTIMESTAMP`(인덱스 (상태, `next_attempt_at`)). 멈춘 줄 찾기: `generation_status = 'RUNNING' AND last_attempted_at < SYSTIMESTAMP - 30분`.

### 2.2 지금 쓰는 줄 · 지난 줄

`../20261201/` 3.26의 1 ~ 7번을 그대로 따른다. 새 구상에서 달라지는 것만 적는다.

1. 지금 쓰는 줄(`is_current` = `Y`)은 다 만든 줄만 될 수 있다. 사전 리포트는 `SUCCEEDED`, 질문 묶음은 `OK` · `SHORT` · `FALLBACK`(`CHECK`). 만드는 중 · 다시 시도 기다림 · 실패한 줄은 지금 쓰는 줄이 아니고, 그동안 화면은 앞의 지금 쓰는 줄을 그대로 보여 준다.
2. 지금 쓰는 줄은 사전 리포트가 (시즌, 접수번호)마다 하나, 질문 묶음이 (시즌, 에이전트, 접수번호, 만든 면접위원)마다 하나다(함수 유니크 인덱스. 지운 줄은 세지 않는다).
3. 한 지원자에게 만드는 중 · 다시 시도 기다림인 줄은 사전 리포트 하나, 질문 묶음은 (에이전트, 만든 면접위원)마다 하나만 둔다. 이미 있으면 새로 만들지 않고 409 `GENERATION_RUNNING` **(임시)** 을 돌려준다. 서버가 검사한다(표의 제약으로는 걸지 않는다).
4. 까닭 코드에서 `ATTACHMENT_CHANGED`(첨부파일이 바뀜)는 경력에만 있어 뺐다. 신입은 `FIRST` · `APPLICANT_INFO_CHANGED` · `MANUAL` 셋이다.
5. 등록아이디가 비지 않는다. `../20261201/` 은 저녁 자동 생성의 등록자를 NULL로 두었으나, 새 구상의 공통 규칙대로 `SYSTEM` 을 넣는다.
6. **처음 질문으로(결정, 2026-12-05 사용자 "권장대로")**: 면접위원이 다시 만든 질문을 버리고 기본 질문으로 돌아가면, 그 면접위원의 지금 쓰는 묶음을 `is_current` = `N` 으로 바꾼다(지우지 않고 지난 줄로 남긴다). 그 뒤 화면은 지금 쓰는 기본 묶음을 보인다. 면접 방을 시작했거나 질문이 잠긴 뒤에는 할 수 없다.
7. **물었음 표시와 묶음(결정, 2026-12-05)**: 표시는 질문 줄(`question_id`)에 붙는다.
   - 면접위원이 새 묶음을 만들면(고른 질문만 다시 만들기), 그 면접위원이 바탕 묶음에 한 표시 가운데 그대로 옮겨 적은 질문(`copied_from_question_id`)의 표시만 새 질문 줄로 **옮긴다**(바탕 묶음의 표시는 지운다). 다시 만든 질문의 표시는 지운다. (면접위원이 모두 다시 만드는 경우는 2026-12-09에 없어졌다. 8번)
   - 처음 질문으로 돌아가면 그 면접위원 묶음의 질문에 한 표시를 지운다(줄을 실제로 지움). 표시는 옮겨 왔으므로 기본 묶음에도 내 표시가 남지 않는다(목업과 같다, 2026-12-05 목업 세션 반영 확인).
   - 예상 꼬리 질문을 표시하면 위 질문도 함께 표시한다. 위 질문의 표시를 풀면 그 예상 꼬리 질문의 표시도 함께 지운다. 서버가 한 트랜잭션에서 한다.
8. **질문마다 페르소나 (결정, 2026-12-09 사용자 "권장안대로 수정해줘")**: 2026-12-09 목업 변경(사용자 "질문별로 페르소나를 적용 시킬 수 있게 수정할꺼야 / 페르소나 적용하기 버튼은 삭제하고 / 질문 개별 선택 후 다시 만들기 버튼을 하면 페르소나 선택 팝업이 뜨고 선택 후 질문을 재 생성할꺼야 / 그리고 질문별로 적용된 페르소나를 표시해 주도록")에 맞췄다.
   - 면접위원의 다시 만들기는 늘 고른 질문 · 예상 꼬리 질문만이다(묶음 `regeneration_scope` = `SELECTED`, `CHECK`). 질문 전부를 한 페르소나로 다시 만드는 "페르소나 적용하기"는 없앴다. 전체 선택이면 질문을 모두 고른 것이다.
   - 요청: `{ interviewType(신입만), questionIds[], personaId }`. `personaId` 가 없거나 NULL이면 페르소나 없이. 한 요청에 페르소나는 하나다. 고른 질문이 없으면 400 `QUESTION_REQUIRED` "다시 만들 질문을 골라 주세요." (`PERSONA_REQUIRED` 는 없앴다.) `PERSONA_NOT_AVAILABLE` · `QUESTION_CHANGED` · `REGEN_NO_AGENT` · `GROUP_CLOSED` · `REGEN_LOCKED` 는 그대로다.
   - 페르소나는 묶음이 아니라 **질문 줄**에 남는다(3.3 `persona_id`). 새 묶음에서 AI가 만든 줄은 그 요청의 페르소나와 `generated_question_set_id` = 새 묶음을 갖는다. 질문을 다시 만들면 그 예상 꼬리 질문도 함께 새로 나오고, 꼬리 질문 줄에도 같은 페르소나를 적는다. 고르지 않아 옮겨 적은 줄은 바탕 줄의 `persona_id` · `generated_question_set_id` 를 그대로 옮긴다. 그래서 질문 1을 A로 → 질문 2를 B로 → 꼬리 질문 하나를 페르소나 없이 다시 만들어도 앞의 기록이 남는다.
   - 화면의 배지(목업 `regenerated` · `persona` · `followRegenerated[]` · `followPersonas[]`): 준비된 질문과 예상 꼬리 질문 모두 `generated_question_set_id` 의 묶음이 면접위원 묶음이면 다시 만든 줄이고 배지를 붙인다(페르소나가 있으면 그 이름 · 색, 없으면 "다시 만듦"). 질문을 페르소나로 다시 만들면 함께 새로 나온 꼬리 질문에도 같은 배지가 붙는다(2026-12-09 사용자 "주 질문 꼬리 질문 모두 페르소나가 적용되어야", 목업 시안 ①). 꼬리 질문의 값이 위 질문과 다른지(따로 다시 만들었는지)는 띠의 "꼬리 질문 n개"(`regen.follows`)를 셀 때만 쓴다. 묶음의 `regen { at, round }` 는 지금 쓰는 면접위원 묶음의 등록일과, 바탕 묶음을 거슬러 센 면접위원 묶음의 수로 계산한다(저장하지 않음).
   - 처음 질문으로(6번)는 전처럼 면접위원 묶음 전체를 지난 줄로 만든다. 그 뒤로는 지금 쓰는 묶음에 그 페르소나가 없으므로 페르소나 지우기 검사(`persona-db.md` 2절 3번)에 걸리지 않는다.
   - 관리자의 다시 만들기(기본 묶음, 페르소나 없음)는 그대로다. 기본 묶음의 줄은 `persona_id` 가 NULL이다(서버가 지킨다).
9. **사전 리포트와 질문을 따로 다시 만들기 (결정, 2026-12-09 사용자 "1안으로 만들고" · "없애기")**: 2026-12-09 목업 변경(관리자 지원자 팝업)에 맞췄다. 칸 · 제약은 더하지 않는다.
   - **사전 리포트만**: 팝업 사전 리포트 카드의 "사전 리포트 다시 만들기"는 사전 리포트 줄만 새로 만든다(까닭 `MANUAL`). 질문 묶음은 새로 만들지 않고, 지금 쓰는 묶음은 앞의 사전 리포트를 가리킨 채로 남는다.
     - 경로: `POST /new-grad/applicants/{접수번호}/pre-interview-report/regenerate`(경력 `POST /experienced/applicants/{지원자ID}/pre-interview-report/regenerate`). 요청 본문 없음, 답은 지원자 팝업과 같은 모양. 관리자만.
     - 막는 때(409): `APPLICANT_CLOSED` "면접일이 지난 지원자의 정보는 고칠 수 없습니다." · `BRIEF_LOCKED` "면접일부터는 사전 리포트를 다시 만들 수 없습니다."(면접일이 된 면접 종류가 하나라도 있으면) · `BRIEF_RUNNING` "이미 사전 리포트를 만드는 중입니다."(만드는 중 · 다시 시도 기다림인 사전 리포트 줄이 있으면. 3번의 `GENERATION_RUNNING` 을 이 경로에서는 이 이름으로 쓴다, 목업과 같다).
   - **질문만**: 팝업에서 면접 종류 하나를 골라 하는 "질문 만들기"(질문이 없을 때) · "질문 다시 만들기"(개수 부족 · 대체 질문일 때) · 정상인 질문을 체크 칸으로 골라 다시 만들기(요청에 `interviewType` 이 있는 것)는 기본 질문 묶음만 새로 만든다. 새 묶음의 `pre_interview_report_id` 는 그때 지금 쓰는 사전 리포트다.
   - **함께**: 목록 줄의 "다시 만들기"(요청에 `interviewType` 이 없는 것) · 한꺼번에 다시 만들기 · 저녁 자동 생성은 전처럼 사전 리포트를 먼저 만들고 질문을 만든다(2.1의 5번).
   - 팝업에서 사전 리포트와 질문을 함께 만들던 "전체 다시 만들기"는 없앴다.
   - "사전 리포트를 다시 만들기 전에 만든 질문"이라는 안내는 저장하지 않고 질문 줄마다 계산한다(2.5).

### 2.3 지원자 정보를 다시 올릴 때

지원자 정보 표는 다시 올리면 줄을 지우고 다시 넣는다(`new-grad-db.md` 2.1의 3번). 그래서:

1. **외래 키 없이 글자로 잇는다.** 두 표는 신입 지원자 표 · 지원자 일정 표를 (시즌, 접수번호) 글자로 가리킨다(질문 묶음과 일정은 `agent.interview_kind_code` 를 거쳐 면접 종류까지). 외래 키를 걸면 다시 올릴 때 지원자 줄을 지울 수 없다. 채용 시즌으로만 외래 키를 건다.
2. **바뀐 지원자만 "다시 만들 것"을 켠다(권장)**: 서버가 지우기 전에 그 지원자의 옛 줄과 파일의 새 줄을 견주어, 바뀐 지원자의 지금 쓰는 사전 리포트 · 기본 질문 묶음에 `needs_regeneration` = `Y`, 까닭 `APPLICANT_INFO_CHANGED` 를 넣는다. 만드는 중 · 다시 시도 기다림인 줄에도 켠다(다 만들어 지금 쓰는 줄이 되면 다음 저녁 자동 생성이 다시 만든다). 수정아이디는 올린 관리자다.
3. **새 파일에서 빠진 지원자(권장)**: 그 지원자의 사전 리포트 · 질문 묶음을 지우지 않고 `is_deleted` = `Y` 로 바꾼다. 다시 올린 파일에 다시 들어오면 새로 만든다(지운 줄을 되살리지 않는다).
4. 면접일이 지난 지원자는 지원자 정보를 바꾸지 않으므로(`new-grad-db.md` 2.1의 4번) 두 표도 건드리지 않는다.

### 2.4 질문과 다시 시도 (권장)

1. **질문 줄은 결과가 나올 때 한꺼번에 넣는다.** 묶음이 `OK` · `SHORT` · `FALLBACK` 이 되는 트랜잭션에서 그 묶음의 질문 줄을 모두 넣는다. 만드는 중 · 다시 시도 기다림 · 실패한 묶음에는 질문 줄이 없다. 그래서 다시 시도할 때 앞 시도의 반쯤 만든 질문을 치울 일이 없다.
2. 질문의 등록 · 수정 칸은 묶음과 같은 사람이다. 다시 시도로 넣은 줄은 `SYSTEM` 이다.
3. 묶음을 `is_deleted` = `Y` 로 바꿀 때(2.3의 3번) 그 묶음의 질문도 함께 `Y` 로 바꾼다.

### 2.5 저장하지 않고 계산하는 것

**올라온 정보(시즌마다)**: 지원자 정보 파일 8개마다 그 시즌의 줄이 있으면 "올림"으로 보여 준다. 누가 · 언제는 그 표에서 그 시즌의 가장 최근 `created_by` · `created_at` 이다(업로드 기록 표를 두지 않는 대신, 2026-12-04 결정).

```sql
SELECT MAX(created_at), MAX(created_by) KEEP (DENSE_RANK LAST ORDER BY created_at)
  FROM new_grad_applicant_award
 WHERE recruitment_id = :recruitment_id AND is_deleted = 'N';
```

- 한계: 지원자 한 사람에게 수상경력 줄이 없을 때, 수상경력이 없는 것인지 파일을 아직 올리지 않은 것인지는 사람마다 가르지 못한다. 그래서 "올라온 정보"는 시즌 단위로만 보여 준다. 시즌에 그 파일을 올렸는데 아무 줄도 없었다면(그 정보가 있는 지원자가 없음) "올리지 않음"으로 보인다 **(임시: 받아들임)**.

**지원자 한 사람의 종합 상태**: 그 지원자의 사전 리포트와 면접 종류마다 기본 질문 묶음에서 아래 순서로 처음 맞는 것을 보여 준다 **(권장)**.

| 순서 | 조건(지운 줄은 보지 않는다) | 화면 |
|---|---|---|
| 1 | 가장 최근 줄이 `RUNNING` | 만드는 중 |
| 2 | 가장 최근 줄이 `RETRY` | 다시 시도 기다림(n번 시도함, 다음 시도 hh:mm) |
| 3 | 가장 최근 줄이 `FAILED` | 실패(n번 시도함, 까닭). 앞의 지금 쓰는 줄이 있으면 "지난 결과를 보여 주는 중"을 붙인다 |
| 4 | 지금 쓰는 줄이 없다 | 만들기 전 |
| 5 | 지금 쓰는 질문 묶음이 `SHORT` · `FALLBACK` | 확인 필요(개수 부족 · 대체 질문) |
| 6 | 지금 쓰는 줄의 `needs_regeneration` = `Y` | 다시 만들 것 |
| 7 | 그 밖 | 준비됨 |

- 가장 최근 줄 = 그 지원자(질문 묶음은 그 면접 종류 · 기본 묶음)의 `created_at` 이 가장 늦은 줄.
- "만들지 않음"(면접 종류의 사용 여부가 `N`)은 `../20261201/` 3.28처럼 읽을 때 정한다.

**사전 리포트를 다시 만들기 전에 만든 질문(면접 종류마다, 목업 `briefChanged`, 2026-12-09)**: 관리자 팝업의 면접 종류 줄에 "사전 리포트를 다시 만들기 전에 만든 질문입니다" 한 줄을 보일지 정한다. 아래가 모두 맞으면 보인다.

1. 지금 쓰는 사전 리포트가 있고, 그 면접 종류의 지금 쓰는 기본 묶음이 만드는 중이 아니다.
2. 그 묶음의 질문 줄 가운데 하나라도, 그 줄을 실제로 만든 묶음(`generated_question_set_id`)의 `pre_interview_report_id` 가 지금 쓰는 사전 리포트가 아니고, 그 묶음의 `created_at` 이 지금 쓰는 사전 리포트의 `created_at` 보다 앞이다.

- 질문마다 보므로, 사전 리포트를 다시 만든 뒤 고른 질문만 다시 만들면 고르지 않아 옮겨 적은 줄 때문에 계속 보인다. 질문을 모두 골라 다시 만들면 사라진다.
- 사전 리포트를 함께 만드는 다시 만들기(2.2의 9번 "함께")는 새 묶음이 새 사전 리포트를 가리키므로 보이지 않는다(관리자가 사전 리포트만 바꾸려고 한 일이 아니다, 목업과 같다).
- 사전 리포트가 실패해 `pre_interview_report_id` 가 NULL인 묶음도 2번의 "지금 쓰는 사전 리포트가 아니다"에 든다. 그 묶음이 지금 쓰는 사전 리포트보다 뒤에 만들어졌으면 보이지 않는다.

## 3. 표별 칸

<!-- 표별 칸: tools/db/build-newgrad-generation-20261204.js 가 만든다. 손으로 고치지 않는다 -->

### 3.1 `new_grad_pre_interview_report` — 사전 리포트

신입 지원자 한 명의 사전 리포트를 한 번 만든 것. 다시 만들면 새 줄, 다시 시도하면 같은 줄을 고친다.

| 칸 | 형식 | NULL | 기본값 | 뜻 |
|---|---|---|---|---|
| `pre_interview_report_id` | VARCHAR2(20 CHAR) | N |  | 사전 리포트 ID. `NGP` + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리(앞을 0으로 채움). 예 `NGP2026120400000001`. 만들 때 매기고 바꾸지 않는다 |
| `recruitment_id` | VARCHAR2(20 CHAR) | N |  | 채용 시즌 → `new_grad_recruitment.recruitment_id`(`new-grad-db.md` 3.1) |
| `applicant_number` | VARCHAR2(20 CHAR) | N |  | 접수번호. 신입 지원자 표와 (시즌, 접수번호) 글자로 잇는다(외래 키 없음, 2.3의 1번) |
| `generation_status` | VARCHAR2(20 CHAR) | N |  | 상태. `RUNNING`(만드는 중) · `RETRY`(다시 시도 기다림) · `SUCCEEDED`(만들어짐) · `FAILED`(실패) |
| `attempt_count` | NUMBER(2) | N | `1` | 이 한 번 만들기에 시도한 횟수. 시작할 때 1, 다시 시도할 때마다 1씩 는다(2.1). 최대는 서버 설정(임시 3번) |
| `last_attempted_at` | TIMESTAMP | N |  | 마지막으로 시도를 시작한 때. 처음에는 등록일과 같다. 만드는 중이 오래 끝나지 않는 줄을 찾는 데 쓴다 |
| `next_attempt_at` | TIMESTAMP | Y |  | 다음에 다시 시도할 때. 다시 시도 기다림(`RETRY`)일 때만 채운다 |
| `content` | CLOB | Y |  | 사전 리포트 전체(JSON 하나). 모양은 `../20261201/` 3.27과 같다. 다 만들기 전 · 실패는 NULL |
| `failure_reason` | VARCHAR2(1000 CHAR) | Y |  | 실패 까닭. 다시 시도 기다림 · 실패면 마지막 오류. 질문 묶음은 개수 부족의 까닭도 적는다 |
| `ai_model_name` | VARCHAR2(100 CHAR) | Y |  | 만들 때 쓴 AI 모델 이름. 시작하기 전에 실패했으면 NULL |
| `prompt_version` | VARCHAR2(30 CHAR) | Y |  | 만들 때 쓴 지시문 판(서버가 정한 글자, 예 `common-report-v1`. 2026-12-15) |
| `creation_cause` | VARCHAR2(30 CHAR) | N |  | 만든 까닭. `FIRST`(처음) · `APPLICANT_INFO_CHANGED`(지원자 정보가 바뀜) · `MANUAL`(사람이 다시 만들기를 누름) |
| `is_current` | VARCHAR2(1 CHAR) | N | `'N'` | 지금 쓰는 줄인가. 다 만든 줄만 `Y` 가 될 수 있다(2.2의 1번) |
| `needs_regeneration` | VARCHAR2(1 CHAR) | N | `'N'` | 다시 만들 것인가(2.3의 2번) |
| `generated_at` | TIMESTAMP | Y |  | 다 만든 때. 결과가 나오면 채운다 |
| `is_deleted` | VARCHAR2(1 CHAR) | N | `'N'` | 삭제 유무. `N` = 쓰는 줄, `Y` = 지운 줄. 넣을 때 `N`(기본값) |
| `created_by` | VARCHAR2(30 CHAR) | N |  | 등록아이디. 만들기를 누른 사람의 사번. 저녁 자동 생성은 `SYSTEM` |
| `created_at` | TIMESTAMP | N |  | 등록일. 만들기 시작한 때 |
| `updated_by` | VARCHAR2(30 CHAR) | N |  | 수정아이디. 마지막으로 고친 사람의 사번. 처음 넣을 때는 등록아이디와 같다. 다시 시도 · 상태 바꾸기 등 시스템이 고치면 `SYSTEM` |
| `updated_at` | TIMESTAMP | N |  | 수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |

- 제약:
  - 기본 키 (`pre_interview_report_id`)
  - `CHECK (is_deleted IN ('Y', 'N'))`
  - `CHECK (REGEXP_LIKE(pre_interview_report_id, '^NGP[0-9]{16}$'))`
  - `CHECK (generation_status IN ('RUNNING', 'RETRY', 'SUCCEEDED', 'FAILED'))`
  - `CHECK ((generation_status = 'RETRY' AND next_attempt_at IS NOT NULL) OR (generation_status <> 'RETRY' AND next_attempt_at IS NULL))`
  - `CHECK (is_current = 'N' OR generation_status = 'SUCCEEDED')`
  - `CHECK (attempt_count >= 1)`
  - `CHECK (creation_cause IN ('FIRST', 'APPLICANT_INFO_CHANGED', 'MANUAL'))`
  - `CHECK (is_current IN ('Y', 'N'))`
  - `CHECK (needs_regeneration IN ('Y', 'N'))`
- ID 매기기: `'NGP' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(new_grad_sequence.NEXTVAL, 8, '0')`. 시퀀스(`new_grad_sequence`)는 다른 표와 나눠 쓰고, 날짜가 바뀌어도 이어지며, 99,999,999 다음은 1이다(`sequences.md`).
- 외래 키: `recruitment_id` → `new_grad_recruitment.recruitment_id`.
- 함수 유니크 인덱스 `current`: 지금 쓰는 줄은 (시즌, 접수번호)마다 하나(지운 줄은 세지 않는다).
- 찾기용 인덱스: (`recruitment_id`, `applicant_number`) 지원자의 리포트 찾기, (`generation_status`, `next_attempt_at`) 다시 시도할 줄 찾기(2.1의 7번).

### 3.2 `new_grad_question_set` — 질문 묶음

신입 지원자 한 명 × 면접 종류 하나의 질문을 한 번 만든 것. 기본 묶음(관리자 · 저녁 자동 생성)과 면접위원 묶음을 `creator_kind` 로 나눈다. 질문 한 줄은 `../20261201/` 3.29가 이 `question_set_id` 를 가리킨다.

| 칸 | 형식 | NULL | 기본값 | 뜻 |
|---|---|---|---|---|
| `question_set_id` | VARCHAR2(20 CHAR) | N |  | 질문 묶음 ID. `NGQ` + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리(앞을 0으로 채움). 예 `NGQ2026120400000001`. 만들 때 매기고 바꾸지 않는다 |
| `recruitment_id` | VARCHAR2(20 CHAR) | N |  | 채용 시즌 → `new_grad_recruitment.recruitment_id`(`new-grad-db.md` 3.1) |
| `agent_id` | VARCHAR2(20 CHAR) | N |  | 어느 에이전트(유형 × 면접 종류)로 만든 질문인가 → `agent.agent_id`(`agent-db.md`). 면접 일정과는 `agent.interview_kind_code` 로 잇는다(2026-12-04 에이전트 설계: 신입에도 새 면접 종류를 더할 수 있어 면접 종류 코드 대신) |
| `applicant_number` | VARCHAR2(20 CHAR) | N |  | 접수번호. 신입 지원자 표와 (시즌, 접수번호) 글자로 잇는다(외래 키 없음, 2.3의 1번) |
| `pre_interview_report_id` | VARCHAR2(20 CHAR) | Y |  | 만들 때 쓴 사전 리포트 → `new_grad_pre_interview_report.pre_interview_report_id`. 리포트가 실패했으면 NULL |
| `regeneration_scope` | VARCHAR2(20 CHAR) | N |  | 만든 범위. `ALL`(전체. 처음 · 저녁 자동 생성도) · `SELECTED`(고른 질문만, `../20261201/` 3.26의 6번) |
| `base_question_set_id` | VARCHAR2(20 CHAR) | Y |  | 고른 질문만 다시 만들 때 바탕 묶음 → `new_grad_question_set.question_set_id`. `ALL` 이면 NULL |
| `default_question_set_id` | VARCHAR2(20 CHAR) | Y |  | 페르소나 묶음이 말투를 바꾼 기본 묶음 → `new_grad_question_set.question_set_id`(2026-12-15). 페르소나 묶음만 채운다 |
| `target_question_count` | NUMBER(2) | N |  | 목표 질문 수(1~10). 만들기 시작할 때 질문 준비의 최대 질문 수를 옮겨 적는다 |
| `generation_result` | VARCHAR2(20 CHAR) | N |  | 상태 · 결과. `RUNNING`(만드는 중) · `RETRY`(다시 시도 기다림) · `OK`(정상) · `SHORT`(개수 부족) · `FALLBACK`(대체 질문이 들어감) · `FAILED`(실패). 코드 그룹 `QUESTION_RESULT`(codes.md 2.7) |
| `attempt_count` | NUMBER(2) | N | `1` | 이 한 번 만들기에 시도한 횟수. 시작할 때 1, 다시 시도할 때마다 1씩 는다(2.1). 최대는 서버 설정(임시 3번) |
| `last_attempted_at` | TIMESTAMP | N |  | 마지막으로 시도를 시작한 때. 처음에는 등록일과 같다. 만드는 중이 오래 끝나지 않는 줄을 찾는 데 쓴다 |
| `next_attempt_at` | TIMESTAMP | Y |  | 다음에 다시 시도할 때. 다시 시도 기다림(`RETRY`)일 때만 채운다 |
| `failure_reason` | VARCHAR2(1000 CHAR) | Y |  | 실패 까닭. 다시 시도 기다림 · 실패면 마지막 오류. 질문 묶음은 개수 부족의 까닭도 적는다 |
| `ai_model_name` | VARCHAR2(100 CHAR) | Y |  | 만들 때 쓴 AI 모델 이름. 시작하기 전에 실패했으면 NULL |
| `prompt_version` | VARCHAR2(30 CHAR) | Y |  | 만들 때 쓴 지시문 판(서버가 정한 글자. 기본 묶음 `questions-v1`, 페르소나 묶음 `restyle-v1`. 2026-12-15) |
| `creation_cause` | VARCHAR2(30 CHAR) | N |  | 만든 까닭. `FIRST`(처음) · `APPLICANT_INFO_CHANGED`(지원자 정보가 바뀜) · `MANUAL`(사람이 다시 만들기를 누름) |
| `is_current` | VARCHAR2(1 CHAR) | N | `'N'` | 지금 쓰는 줄인가. 다 만든 줄만 `Y` 가 될 수 있다(2.2의 1번) |
| `needs_regeneration` | VARCHAR2(1 CHAR) | N | `'N'` | 다시 만들 것인가(2.3의 2번) |
| `generated_at` | TIMESTAMP | Y |  | 다 만든 때. 결과가 나오면 채운다 |
| `is_deleted` | VARCHAR2(1 CHAR) | N | `'N'` | 삭제 유무. `N` = 쓰는 줄, `Y` = 지운 줄. 넣을 때 `N`(기본값) |
| `created_by` | VARCHAR2(30 CHAR) | N |  | 등록아이디. 만들기를 누른 사람의 사번. 저녁 자동 생성은 `SYSTEM` |
| `created_at` | TIMESTAMP | N |  | 등록일. 만들기 시작한 때 |
| `updated_by` | VARCHAR2(30 CHAR) | N |  | 수정아이디. 마지막으로 고친 사람의 사번. 처음 넣을 때는 등록아이디와 같다. 다시 시도 · 상태 바꾸기 등 시스템이 고치면 `SYSTEM` |
| `updated_at` | TIMESTAMP | N |  | 수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |

- 제약:
  - 기본 키 (`question_set_id`)
  - `CHECK (is_deleted IN ('Y', 'N'))`
  - `CHECK (REGEXP_LIKE(question_set_id, '^NGQ[0-9]{16}$'))`
  - `CHECK (creator_kind IN ('DEFAULT', 'INTERVIEWER'))`
  - `CHECK ((creator_kind = 'DEFAULT' AND interviewer_employee_number IS NULL) OR (creator_kind = 'INTERVIEWER' AND interviewer_employee_number IS NOT NULL))`
  - `CHECK (regeneration_scope IN ('ALL', 'SELECTED'))`
  - `CHECK ((regeneration_scope = 'ALL' AND base_question_set_id IS NULL) OR (regeneration_scope = 'SELECTED' AND base_question_set_id IS NOT NULL))`
  - `CHECK (target_question_count BETWEEN 1 AND 10)`
  - `CHECK (generation_result IN ('RUNNING', 'RETRY', 'OK', 'SHORT', 'FALLBACK', 'FAILED'))`
  - `CHECK ((generation_result = 'RETRY' AND next_attempt_at IS NOT NULL) OR (generation_result <> 'RETRY' AND next_attempt_at IS NULL))`
  - `CHECK (is_current = 'N' OR generation_result IN ('OK', 'SHORT', 'FALLBACK'))`
  - `CHECK (attempt_count >= 1)`
  - `CHECK (creation_cause IN ('FIRST', 'APPLICANT_INFO_CHANGED', 'MANUAL'))`
  - `CHECK (is_current IN ('Y', 'N'))`
  - `CHECK (needs_regeneration IN ('Y', 'N'))`
  - `CHECK (needs_regeneration = 'N' OR default_question_set_id IS NULL)`
  - `CHECK (creator_kind = 'DEFAULT' OR regeneration_scope = 'SELECTED')`
  - **(2026-12-15 넷째) 12/14 설계에 맞춤**: 사전 리포트 · 질문 묶음에 `prompt_version` 을 더했다(면접 종류별 리포트에는 이미 있었다). 세 표(사전 리포트 · 면접 종류별 리포트 · 질문 묶음)의 `needs_regeneration_cause` 와 그 CHECK 를 뺐다: 다시 만들 것이 켜지는 까닭이 "지원자 정보가 바뀜" 하나뿐이라, 다시 만들 때의 까닭은 `APPLICANT_INFO_CHANGED` 로 정한다.
  - **(2026-12-15 셋째) `creator_kind` 칸을 없앴다**(사용자 "creator_kind 관련해서 신입만 수정하자", 가르는 칸은 `default_question_set_id`): `default_question_set_id` 가 NULL 이면 기본 묶음, 값이 있으면 페르소나 묶음. check_3 지움, check_16 은 `default_question_set_id IS NULL`, check_17 은 `default_question_set_id IS NULL OR persona_id IS NOT NULL`, 지금 쓰는 묶음 인덱스 끝은 `CASE WHEN default_question_set_id IS NOT NULL THEN persona_id ELSE '-' END`. 12/15 전 기본 묶음의 `persona_id`(그때 쓴 페르소나)는 지우지 않아, 설계의 "함께 비거나 함께 찬다"는 걸지 않았다. 이 위 · 아래의 `creator_kind` 이야기는 지난 기록이다.
  - **(2026-12-15 둘째) 면접위원 묶음을 없앴다**(사용자 "줄 지우고 칸도 없앰". 12/14 설계 6-4 대로 면접위원의 신입 질문 다시 만들기를 없앤 뒤): `INTERVIEWER` 줄과 그 질문 · 물었음 표시를 지우고, `interviewer_employee_number` 칸과 check_4 를 없앴다. check_3 은 `('DEFAULT', 'PERSONA')`, 지금 쓰는 묶음 인덱스에서 면접위원 사번 칸을 뺐다. 이 위 · 아래의 면접위원 묶음 이야기는 지난 기록이다.
  - (2026-12-15) `creator_kind` 에 `PERSONA` 를 더하고, 면접위원 사번이 비는 쪽을 `DEFAULT` · `PERSONA` 로 넓혔다. `CHECK ((creator_kind = 'PERSONA' AND persona_id IS NOT NULL AND default_question_set_id IS NOT NULL) OR (creator_kind <> 'PERSONA' AND default_question_set_id IS NULL))`(`check_17`)
- ID 매기기: `'NGQ' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(question_sequence.NEXTVAL, 8, '0')`. 시퀀스(`question_sequence`)는 다른 표와 나눠 쓰고, 날짜가 바뀌어도 이어지며, 99,999,999 다음은 1이다(`sequences.md`).
- 외래 키: `recruitment_id` → `new_grad_recruitment.recruitment_id`, `pre_interview_report_id` → `new_grad_pre_interview_report.pre_interview_report_id`, `base_question_set_id` → `new_grad_question_set.question_set_id`, `agent_id` → `agent.agent_id`.
- 함수 유니크 인덱스 `current`: 지금 쓰는 묶음은 (시즌, 에이전트, 접수번호, 만든 면접위원)마다 하나(기본 묶음은 사번 자리를 `-` 로 센다. 지운 줄은 세지 않는다).
  - (2026-12-15) 페르소나 묶음은 페르소나마다 하나: 인덱스 끝에 `CASE WHEN creator_kind = 'PERSONA' THEN persona_id ELSE '-' END` 를 더했다. 찾기용 인덱스 `default_question_set_id` 를 더했다.
- 찾기용 인덱스: (`recruitment_id`, `agent_id`, `applicant_number`) 면접의 묶음 찾기, `agent_id`(에이전트를 지울 때 쓰였는지 보기), (`generation_result`, `next_attempt_at`) 다시 시도할 줄 찾기, 외래 키 칸 `pre_interview_report_id` · `base_question_set_id`.
- 면접위원 묶음은 늘 고른 질문만(`SELECTED`)이다(`CHECK`). 2026-12-09 전에는 묶음에 `persona_id` 를 두고 "페르소나 적용하기"로 전체를 다시 만들었으나 없앴다. 페르소나는 질문 줄(3.3)에 둔다 (결정, 2026-12-09 사용자 "권장안대로 수정해줘").
- 지원자 일정과는 (시즌, `agent.interview_kind_code`, 접수번호) 글자로 잇는다(외래 키 없음). 신입에 새로 더한 면접 종류는 일정이 없다.
- 잠기는 때 · 만든 결과를 가르는 기준 · 고른 질문만 다시 만들기는 `../20261201/` 3.26 · 3.28 그대로다.

### 3.3 `new_grad_question` — 면접 질문

질문 묶음 안의 질문 하나. 예상 꼬리 질문도 이 표에 두고 위 질문을 가리킨다. 결과가 나올 때 묶음의 상태와 한 트랜잭션에서 한꺼번에 넣는다(2.4). 물었음 표시(3.5)가 이 ID를 가리킨다.

| 칸 | 형식 | NULL | 기본값 | 뜻 |
|---|---|---|---|---|
| `question_id` | VARCHAR2(20 CHAR) | N |  | 질문 ID. `NGI` + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리(앞을 0으로 채움). 예 `NGI2026120400000001`. 만들 때 매기고 바꾸지 않는다 |
| `question_set_id` | VARCHAR2(20 CHAR) | N |  | 어느 묶음의 질문인가 → `new_grad_question_set.question_set_id` |
| `parent_question_id` | VARCHAR2(20 CHAR) | Y |  | 예상 꼬리 질문이면 위 질문 → `new_grad_question.question_id`. 준비된 질문은 NULL |
| `question_type_id` | VARCHAR2(20 CHAR) | Y |  | 어느 질문 유형으로 만들었나 → `question_type.question_type_id`(`agent-db.md`). 예상 꼬리 질문이나 질문 유형 없이 만든 질문은 NULL. 질문 유형을 지워도(지움 표시) 그대로 가리킨다 |
| `question_type_name` | VARCHAR2(100 CHAR) | Y |  | 만든 때의 질문 유형 이름. 질문 유형을 고치거나 지워도 남는다 |
| `question_type_priority` | NUMBER(10) | Y |  | 만든 때의 질문 유형 우선순위(화면의 "우선순위 n"). 예상 꼬리 질문이거나 질문 유형 없이 만들었으면 NULL |
| `copied_from_question_id` | VARCHAR2(20 CHAR) | Y |  | 고른 질문만 다시 만들 때 바탕 묶음에서 그대로 옮겨 적은 줄이면 그 줄 → `new_grad_question.question_id`. NULL = 이 묶음에서 AI가 만든 줄 |
| `persona_id` | VARCHAR2(20 CHAR) | Y |  | 이 줄을 만들 때 쓴 페르소나 → `persona.persona_id`. NULL = 페르소나 없이(기본 묶음의 줄, 페르소나 없이 다시 만든 줄). 옮겨 적은 줄은 바탕 줄의 값을 그대로 옮긴다. 질문과 함께 새로 나온 예상 꼬리 질문에도 같은 페르소나를 적는다 (결정, 2026-12-09 사용자 "권장안대로 수정해줘") |
| `generated_question_set_id` | VARCHAR2(20 CHAR) | N |  | 이 줄을 AI가 실제로 만든 묶음 → `new_grad_question_set.question_set_id`. 이 묶음에서 만든 줄은 자기 묶음, 옮겨 적은 줄은 바탕 줄의 값을 그대로 옮긴다. 그 묶음이 면접위원 묶음이면 "다시 만든 줄"이고, 예상 꼬리 질문의 값이 위 질문과 다르면 꼬리 질문만 따로 다시 만든 것이다 (결정, 2026-12-09 사용자 "권장안대로 수정해줘") |
| `sequence_number` | NUMBER(3) | N |  | 순서. 준비된 질문은 묶음 안, 예상 꼬리 질문은 위 질문 안에서 1부터 |
| `question_text` | VARCHAR2(1000 CHAR) | N |  | 질문 글 |
| `referenced_information` | VARCHAR2(500 CHAR) | Y |  | 참고한 지원자 정보. AI가 본 정보의 이름을 쉼표로 잇는다(예: 학력, 대내외활동) |
| `is_fallback` | VARCHAR2(1 CHAR) | N | `'N'` | 대체 질문인가(AI가 못 만들어 질문 유형의 대체 질문을 넣음) |
| `default_question_id` | VARCHAR2(20 CHAR) | Y |  | 페르소나 묶음의 줄이면 짝인 기본 묶음의 줄 → `new_grad_question.question_id`(2026-12-15). 순서 · 유형 · 확인할 점은 그 줄과 같고 글만 다르다. 그 밖에는 NULL |
| `first_question_score` | NUMBER(3) | Y |  | 첫 질문 지수 0 ~ 100. 면접의 첫 질문으로 얼마나 알맞은가(AI가 매김). 확인할 점에서 만든 준비된 질문만, 그 밖에는 NULL (2026-12-15. v9 목업의 질문 상세, 사용자 "2-B 시작") |
| `expected_answer_types` | VARCHAR2(400 CHAR) | Y |  | 예상 답변 유형. AI가 쓴 줄들을 줄바꿈으로 잇는다(0 ~ 4줄). 확인할 점에서 만든 준비된 질문만 (2026-12-15. 사용자 "줄바꿈 글 칸") |
| `evaluation_guide` | VARCHAR2(400 CHAR) | Y |  | 평가 가이드. 답을 볼 기준을 줄바꿈으로 잇는다(0 ~ 4줄). 확인할 점에서 만든 준비된 질문만 (2026-12-15) |
| `is_deleted` | VARCHAR2(1 CHAR) | N | `'N'` | 삭제 유무. `N` = 쓰는 줄, `Y` = 지운 줄. 넣을 때 `N`(기본값) |
| `created_by` | VARCHAR2(30 CHAR) | N |  | 등록아이디. 만들기를 누른 사람의 사번. 저녁 자동 생성은 `SYSTEM` |
| `created_at` | TIMESTAMP | N |  | 등록일. 만들기 시작한 때 |
| `updated_by` | VARCHAR2(30 CHAR) | N |  | 수정아이디. 마지막으로 고친 사람의 사번. 처음 넣을 때는 등록아이디와 같다. 다시 시도 · 상태 바꾸기 등 시스템이 고치면 `SYSTEM` |
| `updated_at` | TIMESTAMP | N |  | 수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |

- 제약:
  - 기본 키 (`question_id`)
  - `CHECK (is_deleted IN ('Y', 'N'))`
  - `CHECK (REGEXP_LIKE(question_id, '^NGI[0-9]{16}$'))`
  - `CHECK (is_fallback IN ('Y', 'N'))`
  - `CHECK (first_question_score IS NULL OR (first_question_score BETWEEN 0 AND 100))` (2026-12-15)
  - `CHECK (default_question_id IS NULL OR default_question_id <> question_id)` (2026-12-15. `check_8`. 외래 키 · 찾기용 인덱스 `default_question_id` 도 더했다)
  - `CHECK (sequence_number >= 1)`
  - `CHECK (parent_question_id IS NULL OR parent_question_id <> question_id)`
  - `CHECK ((copied_from_question_id IS NULL AND generated_question_set_id = question_set_id) OR (copied_from_question_id IS NOT NULL AND generated_question_set_id <> question_set_id))`
- ID 매기기: `'NGI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(question_sequence.NEXTVAL, 8, '0')`. 시퀀스(`question_sequence`)는 다른 표와 나눠 쓰고, 날짜가 바뀌어도 이어지며, 99,999,999 다음은 1이다(`sequences.md`).
- 외래 키: `question_set_id` → `new_grad_question_set.question_set_id`, `parent_question_id` → `new_grad_question.question_id`, `copied_from_question_id` → `new_grad_question.question_id`, `question_type_id` → `question_type.question_type_id`, `persona_id` → `persona.persona_id`, `generated_question_set_id` → `new_grad_question_set.question_set_id`.
- 함수 유니크 인덱스 `order`: (`question_set_id`, `NVL(parent_question_id, '-')`, `sequence_number`). 같은 묶음 · 같은 위 질문 안에서 순서가 겹치지 않는다. 묶음으로 찾을 때도 이 인덱스가 쓰여 `question_set_id` 인덱스를 따로 두지 않는다.
- 찾기용 인덱스: `parent_question_id`(꼬리 질문), `copied_from_question_id`, `question_type_id`, `persona_id`(페르소나를 지울 때 쓰는지 보기), `generated_question_set_id`(외래 키 칸).
- `CHECK`: 이 묶음에서 만든 줄(`copied_from_question_id` NULL)은 `generated_question_set_id` 가 자기 묶음이고, 옮겨 적은 줄은 다른 묶음이다.
- **질문마다 페르소나 (결정, 2026-12-09 사용자 "권장안대로 수정해줘")**: 면접위원의 다시 만들기는 늘 고른 질문 · 예상 꼬리 질문만이고(`SELECTED`), 한 요청에 페르소나는 하나다(없으면 페르소나 없이). 페르소나는 묶음이 아니라 질문 줄의 `persona_id` 에 남고, 옮겨 적을 때 `persona_id` · `generated_question_set_id` 를 그대로 옮기므로 여러 번 다시 만들어도 앞에서 다시 만든 줄의 페르소나가 남는다. 화면의 배지: 준비된 질문과 예상 꼬리 질문 모두 `generated_question_set_id` 의 묶음이 면접위원 묶음이면 배지를 붙인다(페르소나가 있으면 그 이름 · 색, 없으면 "다시 만듦"). 질문을 페르소나로 다시 만들면 함께 새로 나온 꼬리 질문에도 같은 배지가 붙는다(2026-12-09 사용자 "주 질문 꼬리 질문 모두 페르소나가 적용되어야", 목업 시안 ①). 꼬리 질문의 값이 위 질문과 다른지(따로 다시 만들었는지)는 띠의 "꼬리 질문 n개"(`regen.follows`)를 셀 때만 쓴다. 기본 묶음의 줄은 페르소나가 NULL이다(서버가 지킨다).
- 옮겨 적은 꼬리 질문의 `parent_question_id` 는 새 묶음의 위 질문을 가리킨다(바탕 묶음의 줄을 가리키지 않는다).
- 채용 시즌 칸을 두지 않는다. 묶음(`question_set_id`)을 따라가면 나온다.
- 사람이 질문을 고치거나 더하지 않는다. 수정아이디 · 수정일은 등록과 같고, 지울 때(`is_deleted`)만 바뀐다.

### 3.4 `new_grad_question_asked_mark` — 물었음 표시

조면접에서 면접위원 한 명이 질문 하나에 "물었음"을 표시한 것. 면접위원마다 따로 표시한다(2026-12-05 사용자 "각각의 면접관이 물어본걸 체크하기로 하였기 때문에 남겨야해"). 목업은 브라우저에만 두었다.

| 칸 | 형식 | NULL | 기본값 | 뜻 |
|---|---|---|---|---|
| `question_id` | VARCHAR2(20 CHAR) | N |  | 물은 질문(준비된 질문 · 예상 꼬리 질문) → `new_grad_question.question_id` |
| `employee_number` | VARCHAR2(30 CHAR) | N |  | 표시한 면접위원의 사번(사내 유저 표 `USERS.EMP_NO`, 외래 키 없음). 그 면접의 면접위원만 |
| `is_deleted` | VARCHAR2(1 CHAR) | N | `'N'` | 삭제 유무. `N` = 쓰는 줄, `Y` = 지운 줄. 넣을 때 `N`(기본값) |
| `created_by` | VARCHAR2(30 CHAR) | N |  | 등록아이디. 만들기를 누른 사람의 사번. 저녁 자동 생성은 `SYSTEM` |
| `created_at` | TIMESTAMP | N |  | 등록일. 만들기 시작한 때 |
| `updated_by` | VARCHAR2(30 CHAR) | N |  | 수정아이디. 마지막으로 고친 사람의 사번. 처음 넣을 때는 등록아이디와 같다. 다시 시도 · 상태 바꾸기 등 시스템이 고치면 `SYSTEM` |
| `updated_at` | TIMESTAMP | N |  | 수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |

- 제약:
  - 기본 키 (`question_id`, `employee_number`)
  - `CHECK (is_deleted IN ('Y', 'N'))`
- 외래 키: `question_id` → `new_grad_question.question_id`.
- 기본 키 (질문, 면접위원): 면접위원마다 한 질문에 한 번. 기본 키가 질문으로 시작하므로 질문으로 찾는 인덱스를 따로 두지 않는다.
- 찾기용 인덱스: `employee_number`(면접위원이 연 면접의 표시를 한꺼번에 읽기).
- **표시를 지우면 줄을 실제로 지운다**(지움 표시를 쓰지 않는 예외. 경력 물었음 표시 `experienced-db.md` 3.21과 같다). 다시 표시하면 새 줄이고, 등록일이 표시한 때다. `is_deleted` 는 늘 `N`.
- 채용 시즌 칸을 두지 않는다. 질문 → 묶음을 따라가면 나온다.
- 신입은 면접 중 꼬리 질문 추천을 저장하는 표가 없어 질문 표만 가리킨다. 추천을 저장하게 되면 경력처럼 추천 칸을 더한다.
- 등록아이디 · 수정아이디는 표시한 면접위원의 사번이다(끝 다섯 칸의 설명 가운데 "만들기를 누른 사람 · 저녁 자동 생성"은 이 표에 해당하지 않는다).
- 묶음이 바뀔 때 · 처음 질문으로 돌아갈 때 · 위 질문과 예상 꼬리 질문을 함께 표시하는 규칙은 2.2의 7번.

<!-- 표별 칸 끝 -->

## 4. 정할 것

1. ~~경력 지원자의 사전 리포트 · 질문 묶음을 신입과 따로 둘지 함께 쓸지~~ **정함**(2026-12-05 경력 설계: 같은 모양으로 따로, `experienced-db.md` 3.13 ~ 3.16).
2. ~~ID 머리글자와 번호 자리 수~~ **정함**(2026-12-04 `NGP` · `NGQ`, 8자리). 숫자 설정: 최대 시도 횟수(3번) · 다시 시도 간격(5분) · 멈춘 것으로 보는 때(30분)(2.1의 4번, 모두 임시).
3. 오류로 보는 것(2.1의 1번). 특히 질문을 하나도 못 만든 것을 다시 시도할지.
4. 다시 올릴 때 바뀐 지원자를 견주는 방법과, 빠진 지원자의 사전 리포트 · 질문을 지운 줄로 둘지(2.3의 2 · 3번).
5. ~~질문 유형 표를 다시 정하는 것~~ **했다**(`agent-db.md`, 2026-12-04).
6. 질문 ID 머리글자 `NGI`(임시).
7. 질문을 다시 시도와 어떻게 맞출지(2.4, 권장).
8. 사전 리포트를 다시 만드는 동안 그 지원자의 "질문만" 다시 만들기를 막을지(2.2의 9번). 목업은 막지 않고, 그때 지금 쓰는 (앞의) 사전 리포트로 만든다. 그래서 다 만든 뒤 2.5의 안내가 보일 수 있다 **(임시: 목업대로)**.

## 5. `../20261201/` 설계와 다른 점

- 신입 전용 표로 나눴다(`pre_interview_report` → `new_grad_pre_interview_report`, `interview_question_set` → `new_grad_question_set`, `interview_question` → `new_grad_question`).
- 질문 줄은 결과가 나올 때 한꺼번에 넣는다(2.4).
- 판단 결과 표(`../20261201/` 3.30)를 두지 않는다(2026-12-11 사용자 결정, 1절).
- 질문 묶음이 면접 종류 코드 대신 에이전트 ID를 가리킨다. 질문의 질문 유형은 글자 ID 외래 키이고, 질문 유형을 지워도(지움 표시) NULL로 바꾸지 않는다.
- 지원자 · 면접을 번호(`applicant_id` · `interview_id`) 대신 (시즌, 접수번호) · (시즌, 면접 종류, 접수번호) 글자로 잇고 외래 키를 걸지 않는다.
- 상태에 `RETRY`(다시 시도 기다림)를 더하고, 시도 칸 셋(`attempt_count` · `last_attempted_at` · `next_attempt_at`)을 더했다.
- 지금 쓰는 줄은 다 만든 줄만 될 수 있다는 것을 `CHECK` 로 걸었다.
- 기본 키를 번호(`id` NUMBER(19))에서 채용 시즌 ID와 같은 방식의 글자 ID(`pre_interview_report_id` · `question_set_id` VARCHAR2(20 CHAR))로 바꿨다(2026-12-04 사용자 지시). 이 ID를 가리키는 칸(`pre_interview_report_id` · `base_question_set_id`, 뒤에 다시 정할 질문 한 줄)도 같은 형식이다.
- 끝 다섯 칸(삭제 유무 · 등록 · 수정)을 붙이고 등록아이디를 비우지 않는다(자동 생성은 `SYSTEM`).
- 까닭 코드에서 `ATTACHMENT_CHANGED` 를 뺐다(경력 전용).
- 물었음 표시 표(`new_grad_question_asked_mark`, 3.4)를 더했다(2026-12-05. 면접위원마다 따로).
- **페르소나를 묶음에서 질문 줄로 옮겼다(2026-12-09)**: 묶음의 `persona_id` 를 없애고, 질문 줄에 `persona_id` · `generated_question_set_id` 를 더했다. 면접위원 묶음은 늘 고른 질문만이다(2.2의 8번). 이미 만든 DB는 `alter-20261209-question-persona.sql` 로 바꾼다.
