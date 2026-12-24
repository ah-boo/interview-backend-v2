# 에이전트 관리 DB(새 구상)

> **지난 설계 기록(2026-12-15)**: 이 문서는 그때 정한 것과 이유의 기록이다. 그 뒤에 바뀐 것이 모두 반영돼 있지는 않다. 지금 DB 의 모양은 `docs/db-spec-oracle.md`(명세) · `docs/database.md`(결정) · `db/oracle/schema.sql` 을 본다.
>
> **2026-12-19 사람 ID**: 사람은 사번이 아니라 녹스아이디(사내 `USERS.KNOX_ID`)로 가리킨다(2026-12-18 결정. 칸 이름은 2026-12-19 에 `USR_ID` · `…_ID`, 길이 75자). 아래 글에 남은 "사번"은 그때의 표현이고 지금은 녹스아이디로 읽는다. 표별 칸의 형식과 직원 칸 설명은 2026-12-19 에 설계 SQL 에 맞췄다(없어진 칸 · 새 칸은 그대로다. 지금 모양은 `docs/db-spec-oracle.md`). 규칙은 `docs/inhouse-hr-tables.md`.
>
> **2026-12-15 없앰(대상 조건 테스트)**: 에이전트 관리의 "실제 지원자로 테스트"와 `ITV_QST_TYPE.tested_target_rule`(마지막으로 테스트한 대상 조건 글) 칸을 없앴다. `question_type_check_5` 는 `tested_target_rule` 조건을 뺐다. 아래 2절의 테스트 설명은 그 전의 기록이다.
>
> **2026-12-15 없앰**: `ITV_AGENT_MST.has_been_enabled`(사용 여부를 켠 적이 있는가)와 `ITV_FLW_SET.use_persona_tone`(페르소나 반영) 칸, 그 CHECK(`agent_check_8` · `agent_check_9` · `follow_up_setting_check_3`)를 없앴다. 질문을 보여 주는 면접 종류는 "사용 중이거나 만든 질문이 있는 것"으로 서버가 센다. 면접 중 꼬리 질문 추천은 질문 묶음의 페르소나를 늘 따른다. 질문 은행(쓰인 곳의 하나)도 없앴다. 생성 스크립트 `agent-db.sql` 은 손으로 고쳤고, 아래 3절의 두 칸은 지운 줄로 남긴다.
>
> **2026-12-23 더함(프롬프트)**: 프롬프트를 관리하는 표 `ITV_PROMPT_MST` 를 `agent-db.sql` 에 더했다. 이 문서의 표별 칸(3절)에는 없다. 칸과 결정은 `docs/database.md` · `docs/db-spec-oracle.md` 를 본다.
>
> 작성: 2026-12-04 · 브랜치 `db-review-20261204` · 2026-12-04 사용자 지시 "에이전트 관리 부분을 다시 한번 정밀 분석하고 설계를 진행해보자"
>
> 기준: 목업 에이전트 화면(`frontend/src/features/agent` — 목록 · 면접 종류 추가/고치기 · 질문 준비 · 꼬리 질문 추천 · 리포트 작성 탭)과 모의 서버(`mocks/server.js` 의 `/agents…`, `mocks/data.js` 의 `agents` · `followUpDefault` · `reportDefault`). 참고: `../20261201/db-design.md` 3.14 ~ 3.21.
>
> 표별 칸(3절)과 생성 스크립트(`agent-db.sql`)는 `tools/db/build-agent-20261204.js` 가 한 곳에서 만든다. 칸을 바꿀 때는 그 스크립트를 고치고 `node tools/db/build-agent-20261204.js` 를 돌린다.
>
> **표시**: **(결정)** 사용자가 정한 것 · **(권장)** 확인받지 않은 내 권장 · **(임시)** 내가 임의로 정한 것.

## 0. 분석 요약 — 목업과 `../20261201/` 설계를 견준 결과

| # | 무엇 | 목업 | `../20261201/` | 새 구상 |
|---|---|---|---|---|
| 1 | 유형(공채 · 인턴 · … · 기업경력+석사) | 에이전트 줄의 코드 값. 유형을 더하거나 고치는 화면이 없다 | 표 `APLCNT_TYPE`(번호 키) | **코드 그룹 `APPLICANT_TYPE`** 로 두고 표를 없앤다 **(결정, 4절 1번)** |
| 2 | 면접 종류 = 에이전트 | 에이전트 한 줄(구분 · 유형 · 면접 종류 코드 · 이름 · 순서 · 면접 AI · 사용 · 켠 적) | 표 `interview_kind` | 표 **`ITV_AGENT_MST`** 한 줄. 칸은 목업 그대로, 키는 글자 ID |
| 3 | 신입에 새 면접 종류 | 더할 수 있다(코드 `KIND`+번호). 신입 일정 파일은 인성 · 직무 두 칸뿐이라 새 면접 종류에는 일정이 없다 | 같다 | 같다. 그래서 신입 질문 묶음은 면접 종류 코드(인성 · 직무만 받던 `CHECK`) 대신 **에이전트 ID** 를 가리키게 바꾼다(2절 6번) |
| 4 | 질문 준비의 저장 | 공통 금지 질문과 질문 생성 설정을 따로 저장하고 "누가 언제"를 따로 보인다 | 한 줄, 고친 때 하나 | 한 줄, **저장 칸을 둘로** 나눈다(3.2) |
| 5 | 질문 유형 지우기 | 바로 지운다 | 실제 삭제 + 질문의 `QST_TYPE_ID` 를 NULL로 | **지움 표시**. 질문이 계속 가리킨다(NULL로 바꾸지 않는다) |
| 6 | 리포트 항목 | 항목마다 ID를 주고받는다. 있던 ID는 고치고, 없는 ID는 새로 | 같다 | 같다. 빠진 항목은 지움 표시 |
| 7 | 면접 종류 지우기 | 쓰인 곳(질문 · 경력 면접 일정 · 질문 은행)이 있으면 409 `AGENT_IN_USE`, 유형의 마지막이면 409 `AGENT_LAST` | 같다 | 같다. 지우면 지움 표시(설정 줄 · 질문 유형 · 리포트 항목도 함께) |
| 8 | 설정 복사(면접 종류를 더할 때) | 질문 유형을 복사할 때 마지막으로 테스트한 글도 그대로 옮긴다 | "지우는 쪽 권장, 미정" | **목업대로 옮긴다** (4절 3번) |
| 9 | 기본값으로 되돌리기 | 서버가 정한 기본값(`/follow-up/default` · `/report/default`) | 프로그램에 둔다 | 같다. DB에 두지 않는다 |
| 10 | 이름 길이 | 면접 종류 이름 20자 | 100자 | DB 100자, 화면 20자(페르소나와 같은 방식) |

## 1. 구성

표 **6개**. 에이전트 한 줄에 설정 세 줄(1 : 1)이 붙고, 질문 준비 아래 질문 유형, 리포트 작성 아래 리포트 항목이 여러 개 붙는다.

| # | 표 | 화면 | 한 줄 | 키 |
|---|---|---|---|---|
| 1 | `ITV_AGENT_MST` | 에이전트 목록 · 면접 종류 추가 | 면접 종류 하나 = 에이전트 하나 | `AGENT_ID`(`AGT` + 날짜 + 순번) |
| 2 | `ITV_QST_GEN_SET` | 질문 준비 탭(질문 유형 뺀 나머지) | 에이전트마다 하나 | `AGENT_ID` |
| 3 | `ITV_QST_TYPE` | 질문 준비 탭의 목록 · 질문 유형 팝업 | 질문 유형 하나 | `QST_TYPE_ID`(`QTP` + 날짜 + 순번) |
| 4 | `ITV_FLW_SET` | 꼬리 질문 추천 탭 | 에이전트마다 하나 | `AGENT_ID` |
| 5 | `ITV_RPT_SET` | 리포트 작성 탭(항목 뺀 나머지) | 에이전트마다 하나 | `AGENT_ID` |
| 6 | `ITV_RPT_ITM` | 리포트 작성 탭의 항목 목록 | 리포트 항목 하나 | `RPT_ITM_ID`(`RPI` + 날짜 + 순번) |

```mermaid
erDiagram
    ITV_AGENT_MST ||--|| ITV_QST_GEN_SET : "AGENT_ID"
    ITV_AGENT_MST ||--|| ITV_FLW_SET : "AGENT_ID"
    ITV_AGENT_MST ||--|| ITV_RPT_SET : "AGENT_ID"
    ITV_QST_GEN_SET ||--o{ ITV_QST_TYPE : "AGENT_ID"
    ITV_RPT_SET ||--o{ ITV_RPT_ITM : "AGENT_ID"
    ITV_AGENT_MST ||--o{ ITV_NEW_QST_MST : "AGENT_ID"
    ITV_QST_TYPE |o--o{ ITV_NEW_QST_DTL : "QST_TYPE_ID"

    ITV_AGENT_MST {
        VARCHAR2 AGENT_ID PK "AGT + 날짜 + 순번"
        VARCHAR2 TRACK "NEW_GRAD EXPERIENCED"
        VARCHAR2 APLCNT_TYPE "코드 APPLICANT_TYPE"
        VARCHAR2 INTV_TYPE_CD
        VARCHAR2 INTV_TYPE_NM
        NUMBER SORT_SEQ
        VARCHAR2 AI_USE_YN
        VARCHAR2 USE_YN
    }
    ITV_QST_TYPE {
        VARCHAR2 QST_TYPE_ID PK "QTP + 날짜 + 순번"
        VARCHAR2 AGENT_ID FK
        NUMBER priority_order
        VARCHAR2 QST_TYPE_NM
        CLOB GEN_CRIT
        VARCHAR2 TRGT_TYPE "RULE ALL"
        VARCHAR2 TRGT_RULE
        VARCHAR2 UNSURE_ACTN "SKIP ASK"
    }
    ITV_RPT_ITM {
        VARCHAR2 RPT_ITM_ID PK "RPI + 날짜 + 순번"
        VARCHAR2 AGENT_ID FK
        NUMBER SORT_SEQ
        VARCHAR2 ITM_NM
    }
```

- 설정 세 표의 기본 키는 `AGENT_ID` 하나다(1 : 1이 저절로 지켜진다). 질문 유형은 질문 준비를, 리포트 항목은 리포트 작성을 가리킨다(2026-12-01 사용자 결정 그대로). 값은 모두 같은 에이전트 ID다.
- ID는 모두 공용 시퀀스 `ITV_CMN_SEQ` 를 쓴다(`sequences.md`). 머리글자 `AGT` · `QTP` · `RPI` 는 **(임시)**.

## 2. 규칙

1. **면접 종류 하나 = 에이전트 하나**(2026-11-26 · 11-27 사용자 결정). 유형마다 처음에는 둘(신입 인성 면접 · 직무 면접, 경력 HR면접 · 기술면접)이고, 관리자가 더하고 지우고 이름을 고친다.
2. **면접 종류를 더할 때**(목업 `POST /agents`): 같은 트랜잭션에서 에이전트 한 줄과 설정 세 줄을 만든다. 새로 더한 면접 종류의 사용 여부는 `N`(설정을 마친 뒤 켠다), 순서는 유형의 맨 뒤.
   - 다른 면접 종류의 설정을 복사할 수 있다(같은 구분만. 다르면 400 `COPY_TRACK_MISMATCH`). 고를 수 있는 부분: 질문(질문 유형 · 질문 생성 설정 · 공통 금지 질문) · 꼬리 질문 추천 · 리포트 작성. 질문 유형과 리포트 항목은 새 ID로 복사한다. 면접 AI 사용 여부는 따로 주지 않으면 복사한 곳의 값.
   - 복사하지 않은 부분은 프로그램의 기본값(3.7 처음 값과 같은 값)으로 채운다. 질문 유형은 비어 있다.
3. **면접 종류 코드**: 경력은 관리자가 채용 시스템의 면접 종류 코드를 적는다(영문 대문자 · 숫자 · `_` · `-`, 30자). 신입은 시스템이 붙인다: `KIND_` + 그 에이전트 ID의 날짜 · 번호 16자리(결정, 2026-12-05). 예 에이전트 `AGT2026120500000123` → `KIND_2026120500000123`(21자). 에이전트 ID가 겹치지 않으므로 시퀀스가 한 바퀴 돌아도 코드가 겹치지 않는다(번호 8자리만 쓰면 99,999,999 다음에 같은 코드가 나온다). 목업은 아직 `KIND` + 번호다. 신입 일정 파일은 인성(`PERSONALITY`) · 직무(`JOB`) 두 칸뿐이라 새 신입 면접 종류에는 면접 일정이 생기지 않는다(목업과 같다).
4. **고치기**(목업 `PATCH /agents/:id`): 이름은 언제나. 코드는 경력만, 쓰인 곳이 없을 때만(신입이면 400 "신입의 면접 종류 코드는 시스템이 정합니다.", 쓰였으면 409 `AGENT_IN_USE`). 면접 AI 사용 여부 · 사용 여부는 언제나. 사용을 켜면 `has_been_enabled` = `Y`.
5. **지우기**(목업 `DELETE /agents/:id`): 유형의 마지막 면접 종류면 409 `AGENT_LAST` "유형마다 면접 종류가 하나는 있어야 합니다." 쓰인 곳이 있으면 409 `AGENT_IN_USE` "…이 있어 지울 수 없습니다. 대신 사용 여부를 N으로 바꿔 주세요."
   - **쓰인 곳**(목업 `agentUse`): 이 에이전트로 만든 질문 묶음(신입 `ITV_NEW_QST_MST.AGENT_ID`, 경력 `ITV_EXP_QST_MST.AGENT_ID`), 경력 면접 일정(`ITV_EXP_INTV_SCHD.AGENT_ID`), 질문 은행의 질문. 저장하지 않고 읽을 때 센다.
   - 지울 때는 에이전트 · 설정 세 줄 · 질문 유형 · 리포트 항목을 한 트랜잭션에서 **지움 표시**한다(실제로 지우지 않는다).
6. **신입 질문 묶음은 에이전트를 가리킨다(권장, `new-grad-generation-db.md` 3.2를 바꿈)**: 전에는 질문 묶음이 면접 종류 코드(`PERSONALITY` · `JOB` 만 받는 `CHECK`)를 가졌다. 목업은 신입에도 새 면접 종류를 더하고 그 면접 종류로 질문을 만들므로, 질문 묶음이 `AGENT_ID`(외래 키)를 갖게 바꿨다. 면접 일정과는 `ITV_AGENT_MST.INTV_TYPE_CD` 로 잇는다(인성 · 직무만 일정이 있다).
7. **질문 유형**(목업 질문 준비 탭 · 질문 유형 팝업):
   - 이름 · 설명 · 질문 생성 기준은 필수, `RULE` 이면 대상 조건도 필수(400 `VALIDATION`). 같은 에이전트 안에 같은 이름이 있으면 409 `QUESTION_TYPE_EXISTS`. 글 길이는 이름 100 · 설명 500 · 대상 조건 1000 · 질문 예시 1000 · 대체 질문 500 · 금지 질문 1000자(400 `TEXT_TOO_LONG`). 질문 생성 기준은 CLOB이라 막지 않는다.
   - 새로 더하면 맨 아래 우선순위. 순서를 바꾸면(목업 `POST …/order`, 모든 ID를 한꺼번에) 서버가 1부터 다시 매긴다. ID가 빠지거나 남으면 400.
   - **지우면 지움 표시**(목업은 바로 지움). 이미 만든 질문이 그 ID를 계속 가리킨다. 그래서 `../20261201/` 의 "지우기 전에 질문의 `QST_TYPE_ID` 를 NULL로"는 없앤다. 질문에는 만든 때의 이름 · 우선순위를 옮겨 적어 두므로 질문 유형을 고쳐도 지난 질문은 바뀌지 않는다.
   - **다른 면접 종류에서 가져오기**(목업 `…/import`): 같은 구분의 다른 면접 종류(다른 유형 포함)의 질문 유형을 새 ID로 맨 아래에 복사한다. 같은 이름이 있으면 " (가져옴)", 그래도 있으면 " (가져옴 2)" … 를 붙이고(100자를 넘으면 앞 이름을 줄인다), `tested_target_rule` 은 NULL로 둔다. 원래 줄과 잇지 않는다.
   - 대상 조건 테스트 결과는 저장하지 않는다. 테스트한 글만 저장할 때 `tested_target_rule` 에 남긴다. 목록의 상태(수정 필요 · 기준 확인 필요 · 테스트 안 함)도 저장하지 않고 읽을 때 정한다.
   - 대상 조건에서 고를 수 있는 지원자 정보와 항목(목업 `GET …/applicant-sources`)은 표로 두지 않고 서버 코드가 준다(`../20261201/db-rules.md` 2절 8번 그대로). 2026-12-16 부터 같은 목록으로 Agent 에 보내는 지원자 프로필도 만든다(`ApplicantSources.profile`).
8. **질문 생성 설정**: 최대 질문 수 1~10, 예상 꼬리 질문 수 0~4. 벗어나면 400 "질문은 1~10개, 예상 꼬리 질문은 0~4개 사이에서 정해 주세요." 공통 금지 질문은 1000자.
9. **꼬리 질문 추천**: 지침 필수(400 "AI에게 주는 지침을 적어 주세요."), 추천 수 1~3, 금지 질문 1000자. 테스트(샘플 답변으로 추천 보기)는 저장하지 않는다. 면접 AI 사용 여부가 `N` 이면 테스트는 409 `LIVE_DISABLED`.
10. **리포트 작성**: 화면은 탭 전체(항목 목록 · 정리할 내용 넷 · 지침)를 한 번에 저장한다.
    - 항목은 하나 이상, 이름 필수(400), 같은 이름이면 409 `REPORT_ITEM_EXISTS`, 이름 100 · 기준 500자. 정리할 내용 넷 가운데 하나 이상(400). 지침 필수(400).
    - 항목마다 ID를 주고받는다: 이 에이전트에 있던 ID면 그 줄을 고치고(순서 · 이름 · 기준), 없는 ID면 새 줄(다른 에이전트에서 가져온 것 · 기본값 포함), 보내지 않은 항목은 지움 표시. 모두 지우고 다시 넣지 않는다(경력 면접 평가가 항목 ID를 가리키므로).
    - **저장 순서(결정, 2026-12-05)**: 그때는 이름 유니크 인덱스가 있었고 줄마다 검사해서, 두 항목의 이름을 맞바꾸거나 지운 항목의 이름을 다른 항목에 주면 중간에 걸렸다. 그래서 한 트랜잭션 안에서 다음 순서로 저장하기로 했다. 2026-12-17 에 유니크 인덱스를 뺐다(이름 겹침은 서버가 지킨다. DB 제약은 없다).
      1. 보내지 않은 항목을 지움 표시한다.
      2. 이름이 바뀌는 항목의 이름을 잠시 임시 이름(그 줄의 `RPT_ITM_ID`, 겹치지 않는다)으로 바꾼다.
      3. 고치는 항목에 최종 이름 · 순서 · 기준을 넣고, 새 항목을 넣는다.
    - 같은 에이전트의 리포트 작성을 두 사람이 동시에 저장하지 않도록 저장 처음에 `ITV_RPT_SET` 의 그 줄을 잠근다(`SELECT … FOR UPDATE`).
11. **기본값으로 되돌리기**(꼬리 질문 지침 · 리포트 항목 · 리포트 작성 지침): 기본값은 DB에 두지 않고 프로그램에 둔다(목업 `…/default`). 설치할 때 넣는 처음 값(3.7)도 같은 값이다.
12. **질문이 잠긴 뒤에 설정을 바꾸면**: 이미 만든 질문은 질문 표에 저장되어 있으므로 바뀌지 않는다(목업의 `freezeLocked` 는 목업이 질문을 저장하지 않아서 하는 흉내다).
13. **권한**: 에이전트 관리의 모든 읽기 · 쓰기는 관리자만(목업 `adminOnly`).
14. **"저장한 적 없음"(결정, 2026-12-05 사용자 "자동으로 생성되었으면 시스템으로 저장되어 있어도 문제 될꺼 없는데")**: 설정 세 표 모두 같은 방식이다. 설치할 때나 면접 종류를 더할 때 시스템이 만든 줄은 사번 자리에 `SYSTEM` 을 넣고, 화면은 그 사번이 `SYSTEM` 이면 "저장한 적 없음"(질문 생성 설정은 "기본값")으로 보인다. 질문 준비는 두 부분을 따로 저장하므로 두 저장 칸(`question_setting_updated_by` · `banned_question_updated_by`)으로, 꼬리 질문 추천 · 리포트 작성은 수정아이디(`UPD_ID`)로 가른다. 저장 칸도 비워 두지 않는다(NOT NULL).
15. **등록 · 수정한 사람의 이름(결정, 2026-12-05)**: 사번만 저장하고 이름은 읽을 때 사용자 표에서 찾는다. 사용자 표에 그 사번이 없으면(퇴사 등) 이름 자리에 `-` 를 보인다. `SYSTEM` 은 14번처럼 "저장한 적 없음"으로 보인다. 공통 규칙은 `new-grad-db.md` 2절 8번.

## 3. 표별 칸

<!-- 표별 칸: tools/db/build-agent-20261204.js 가 만든다. 손으로 고치지 않는다 -->

### 3.1 `ITV_AGENT_MST` — 에이전트(면접 종류)

유형 아래의 면접 종류 하나 = 에이전트 하나. 관리자가 유형마다 더하고 지우고 이름을 고친다(2026-11-27 사용자 결정). 목업 `/agents` 의 한 줄.

| 칸 | 형식 | NULL | 기본값 | 뜻 |
|---|---|---|---|---|
| `AGENT_ID` | VARCHAR2(20 CHAR) | N |  | 에이전트 ID. `AGT` + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리. 예 `AGT2026120400000001`. 공용 시퀀스 `ITV_CMN_SEQ` |
| `TRACK` | VARCHAR2(20 CHAR) | N |  | 구분 `NEW_GRAD`(신입) · `EXPERIENCED`(경력). 코드 그룹 `TRACK`(codes.md 2.13) |
| `APLCNT_TYPE` | VARCHAR2(30 CHAR) | N |  | 유형 코드. 코드 그룹 `APPLICANT_TYPE`(codes.md 2.3)의 코드만 넣는다(DB의 `CHECK` · 외래 키는 두지 않고 서버가 코드 그룹에서 확인한다. 구분은 그 코드의 추가 내용 1과 같아야 한다). 처음 값: 신입 `OPEN` · `INTERN` · `SCHOLARSHIP`, 경력 `PHD` · `CAREER` · `CAREER_PHD` · `CAREER_MASTER` |
| `INTV_TYPE_CD` | VARCHAR2(30 CHAR) | N |  | 면접 종류 코드. 처음 두 면접 종류는 신입 `PERSONALITY`(임원면접) · `JOB`(기술면접), 경력 `HR`(HR면접) · `TECH`(기술면접)(2026-12-24 경력 코드를 따로 정함). 경력은 관리자가 채용 시스템의 면접 종류 코드를 적는다(영문 대문자 · 숫자 · `_` · `-`, 30자). 신입은 시스템이 붙인다(2절 3번) |
| `INTV_TYPE_NM` | VARCHAR2(100 CHAR) | N |  | 면접 종류 이름(예 신입 인성 면접, 경력 HR면접). 화면은 20자까지 받는다 |
| `SORT_SEQ` | NUMBER(10) | N |  | 유형 안의 순서(1부터). 더하면 맨 뒤 |
| `AI_USE_YN` | VARCHAR2(1 CHAR) | N | `'N'` | 면접 AI 사용 여부. `Y` 면 면접 방에서 녹음을 글로 받고 실시간 꼬리 질문을 추천한다 |
| `USE_YN` | VARCHAR2(1 CHAR) | N | `'N'` | 사용 여부. `N` 이면 새 질문을 만들지 않는다. 새로 더하면 `N` |
| ~~`has_been_enabled`~~ | VARCHAR2(1 CHAR) | N | `'N'` | (2026-12-15 없앰) 사용 여부를 켠 적이 있는가(목업 `everUsed`). 켜면 `Y` 가 되고 다시 `N` 이 되지 않는다 |
| `DEL_YN` | VARCHAR2(1 CHAR) | N | `'N'` | 삭제 유무. `N` = 쓰는 줄, `Y` = 지운 줄. 넣을 때 `N`(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다 |
| `REG_ID` | VARCHAR2(75 CHAR) | N |  | 등록아이디. 넣은 관리자의 녹스아이디. 설치할 때 넣은 처음 값은 `SYSTEM` |
| `REG_DT` | TIMESTAMP | N |  | 등록일. 넣은 때 |
| `UPD_ID` | VARCHAR2(75 CHAR) | N |  | 수정아이디. 마지막으로 고친 관리자의 녹스아이디. 처음 넣을 때는 등록아이디와 같다 |
| `UPD_DT` | TIMESTAMP | N |  | 수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |

- 제약:
  - 기본 키 (`AGENT_ID`)
  - `CHECK (DEL_YN IN ('Y', 'N'))`
  - `CHECK (REGEXP_LIKE(AGENT_ID, '^AGT[0-9]{16}$'))`
  - `CHECK (track IN ('NEW_GRAD', 'EXPERIENCED'))`
  - `CHECK (REGEXP_LIKE(INTV_TYPE_CD, '^[A-Z0-9_-]{1,30}$'))`
  - `CHECK (SORT_SEQ >= 1)`
  - `CHECK (AI_USE_YN IN ('Y', 'N'))`
  - `CHECK (USE_YN IN ('Y', 'N'))`
- ID 매기기: `'AGT' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(ITV_CMN_SEQ.NEXTVAL, 8, '0')`.
- 외래 키: 없음.
- 지우지 않은 면접 종류끼리, 같은 유형 안에서 코드와 이름이 각각 겹치지 않는다(목업 409 `AGENT_CODE_DUPLICATE` · `AGENT_NAME_DUPLICATE`). 서버가 지킨다. DB 제약은 없다(2026-12-17).
- 찾기용 인덱스 `IX_ITV_AGENT_MST_01` (`APLCNT_TYPE`): 유형의 면접 종류를 읽는다(목록 · 질문 만들기).
- 유형 코드가 구분을 정하므로 `TRACK` 은 겹친 값이다. 목록을 구분으로 나누는 데 쓰고, 둘이 어긋나지 않게 `CHECK` 로 묶는다.

### 3.2 `ITV_QST_GEN_SET` — 질문 준비

에이전트마다 한 줄. 질문 준비 탭에서 질문 유형을 뺀 나머지(공통 금지 질문, 질문 생성 설정).

| 칸 | 형식 | NULL | 기본값 | 뜻 |
|---|---|---|---|---|
| `AGENT_ID` | VARCHAR2(20 CHAR) | N |  | 기본 키. 어느 에이전트의 질문 준비인가(1 : 1) → `ITV_AGENT_MST.AGENT_ID` |
| `MAX_QST_CNT` | NUMBER(2) | N | `5` | 최대 질문 수(1~10). 처음 5 |
| `EXPT_FLW_CNT` | NUMBER(1) | N | `2` | 질문마다 예상 꼬리 질문 수(0~4). 처음 2 |
| `BAN_QST` | VARCHAR2(1000 CHAR) | Y |  | 공통 금지 질문. 이 에이전트의 모든 질문 유형에 쓴다 |
| `question_setting_updated_by` | VARCHAR2(30 CHAR) | N |  | 질문 생성 설정(최대 질문 수 · 예상 꼬리 질문 수)을 마지막으로 저장한 관리자의 사번. 관리자가 저장한 적이 없으면 `SYSTEM`(화면은 "기본값") |
| `question_setting_updated_at` | TIMESTAMP | N |  | 질문 생성 설정을 마지막으로 저장한 때 |
| `banned_question_updated_by` | VARCHAR2(30 CHAR) | N |  | 공통 금지 질문을 마지막으로 저장한 관리자의 사번. 관리자가 저장한 적이 없으면 `SYSTEM` |
| `banned_question_updated_at` | TIMESTAMP | N |  | 공통 금지 질문을 마지막으로 저장한 때 |
| `DEL_YN` | VARCHAR2(1 CHAR) | N | `'N'` | 삭제 유무. `N` = 쓰는 줄, `Y` = 지운 줄. 넣을 때 `N`(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다 |
| `REG_ID` | VARCHAR2(75 CHAR) | N |  | 등록아이디. 넣은 관리자의 녹스아이디. 설치할 때 넣은 처음 값은 `SYSTEM` |
| `REG_DT` | TIMESTAMP | N |  | 등록일. 넣은 때 |
| `UPD_ID` | VARCHAR2(75 CHAR) | N |  | 수정아이디. 마지막으로 고친 관리자의 녹스아이디. 처음 넣을 때는 등록아이디와 같다 |
| `UPD_DT` | TIMESTAMP | N |  | 수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |

- 제약:
  - 기본 키 (`AGENT_ID`)
  - `CHECK (DEL_YN IN ('Y', 'N'))`
  - `CHECK (MAX_QST_CNT BETWEEN 1 AND 10)`
  - `CHECK (EXPT_FLW_CNT BETWEEN 0 AND 4)`
- 외래 키: `AGENT_ID` → `ITV_AGENT_MST.AGENT_ID`.
- 목업은 공통 금지 질문과 질문 생성 설정을 따로 저장하고 "누가 언제 저장했나"를 따로 보인다. 그래서 둘의 저장 칸을 따로 둔다(끝 다섯 칸의 수정 칸은 둘 가운데 늦은 것과 같다).
- 기본 페르소나 칸은 없다(2026-12-03 사용자 결정으로 없앴다).
- "저장한 적 없음"은 저장 칸의 사번이 `SYSTEM` 인 것으로 가른다(2절 14번).

### 3.3 `ITV_QST_TYPE` — 질문 유형

질문 준비마다 여러 개. 질문의 종류(예 직무 전문성 검증)와 그 질문을 만드는 기준. 질문 준비 탭의 목록 · 질문 유형 팝업.

| 칸 | 형식 | NULL | 기본값 | 뜻 |
|---|---|---|---|---|
| `QST_TYPE_ID` | VARCHAR2(20 CHAR) | N |  | 질문 유형 ID. `QTP` + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리. 예 `QTP2026120400000001`. 공용 시퀀스 `ITV_CMN_SEQ` |
| `AGENT_ID` | VARCHAR2(20 CHAR) | N |  | 어느 질문 준비의 질문 유형인가(2026-12-01 사용자 결정: 질문 유형은 질문 준비에 연결) → `ITV_QST_GEN_SET.AGENT_ID` |
| `priority_order` | NUMBER(10) | N |  | 우선순위(1부터). 서버가 빈틈없이 다시 매긴다 |
| `QST_TYPE_NM` | VARCHAR2(100 CHAR) | N |  | 질문 유형 이름. 지우지 않은 것끼리, 같은 에이전트 안에서 겹치지 않는다 |
| `DSCR` | VARCHAR2(500 CHAR) | N |  | 설명(어떤 지원자에게 맞는 질문인가) |
| `GEN_CRIT` | CLOB | N |  | 질문 생성 기준("이렇게 물어라") |
| `TRGT_TYPE` | VARCHAR2(10 CHAR) | N |  | 질문 대상 `RULE`(조건에 해당하는 지원자) · `ALL`(모든 지원자). 코드 그룹 `QUESTION_TARGET` |
| `TRGT_RULE` | VARCHAR2(1000 CHAR) | Y |  | 대상 조건. 「지원자 정보.항목」을 넣은 글 그대로. `ALL` 이면 NULL |
| `UNSURE_ACTN` | VARCHAR2(10 CHAR) | N | `'SKIP'` | 판단이 애매하면 `SKIP`(질문 만들지 않음) · `ASK`(질문 만들기). 코드 그룹 `RULE_UNSURE` |
| ~~`tested_target_rule`~~ | VARCHAR2(1000 CHAR) | Y |  | (2026-12-15 없앰) 마지막으로 실제 지원자로 테스트한 대상 조건 글. 지금 글과 다르면 화면이 "테스트 안 함". 테스트한 적이 없거나 `ALL` 이면 NULL |
| `QST_EXMPL` | VARCHAR2(1000 CHAR) | Y |  | 질문 예시. 한 줄에 하나 |
| `FLBK_QST` | VARCHAR2(500 CHAR) | Y |  | 대체 질문. AI가 질문을 못 만들 때 넣는다 |
| `BAN_QST` | VARCHAR2(1000 CHAR) | Y |  | 이 질문 유형의 금지 질문 |
| `USE_YN` | VARCHAR2(1 CHAR) | N | `'Y'` | 사용 여부. `N` 이면 질문을 만들 때 건너뛴다. 새로 더하면 `Y`(목업과 같다) |
| `DEL_YN` | VARCHAR2(1 CHAR) | N | `'N'` | 삭제 유무. `N` = 쓰는 줄, `Y` = 지운 줄. 넣을 때 `N`(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다 |
| `REG_ID` | VARCHAR2(75 CHAR) | N |  | 등록아이디. 넣은 관리자의 녹스아이디. 설치할 때 넣은 처음 값은 `SYSTEM` |
| `REG_DT` | TIMESTAMP | N |  | 등록일. 넣은 때 |
| `UPD_ID` | VARCHAR2(75 CHAR) | N |  | 수정아이디. 마지막으로 고친 관리자의 녹스아이디. 처음 넣을 때는 등록아이디와 같다 |
| `UPD_DT` | TIMESTAMP | N |  | 수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |

- 제약:
  - 기본 키 (`QST_TYPE_ID`)
  - `CHECK (DEL_YN IN ('Y', 'N'))`
  - `CHECK (REGEXP_LIKE(QST_TYPE_ID, '^QTP[0-9]{16}$'))`
  - `CHECK (TRGT_TYPE IN ('RULE', 'ALL'))`
  - `CHECK (UNSURE_ACTN IN ('SKIP', 'ASK'))`
  - `CHECK ((TRGT_TYPE = 'RULE' AND TRGT_RULE IS NOT NULL) OR (TRGT_TYPE = 'ALL' AND TRGT_RULE IS NULL))`
  - `CHECK (priority_order >= 1)`
  - `CHECK (USE_YN IN ('Y', 'N'))`
- ID 매기기: `'QTP' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(ITV_CMN_SEQ.NEXTVAL, 8, '0')`.
- 외래 키: `AGENT_ID` → `ITV_QST_GEN_SET.AGENT_ID`.
- 같은 에이전트 안에서 지우지 않은 질문 유형끼리 이름이 겹치지 않는다(목업 409 `QUESTION_TYPE_EXISTS`). 서버가 지킨다. DB 제약은 없다(2026-12-17).
- 찾기용 인덱스 (`AGENT_ID`, `SORT_SEQ`): 질문 준비 목록 · 질문 만들기가 우선순위 순으로 읽는다.
- 신입 · 경력 면접 질문(`new-grad-generation-db.md` 3.3 · `experienced-db.md` 3.16)이 이 ID를 외래 키로 가리킨다.

### 3.4 `ITV_FLW_SET` — 꼬리 질문 추천

에이전트마다 한 줄. 면접 중 AI가 실시간 꼬리 질문을 추천하는 방법. 면접 AI 사용 여부가 `N` 인 에이전트도 줄을 가진다(쓰이지 않을 뿐).

| 칸 | 형식 | NULL | 기본값 | 뜻 |
|---|---|---|---|---|
| `AGENT_ID` | VARCHAR2(20 CHAR) | N |  | 기본 키. 어느 에이전트의 설정인가(1 : 1) → `ITV_AGENT_MST.AGENT_ID` |
| `GEN_GUIDE` | CLOB | N |  | AI에게 주는 지침 |
| `RCMD_CNT` | NUMBER(1) | N | `2` | 한 번에 추천할 꼬리 질문 수(1~3) |
| ~~`use_persona_tone`~~ | VARCHAR2(1 CHAR) | N | `'Y'` | (2026-12-15 없앰) 페르소나 반영. `Y` 면 그 면접위원이 고른 페르소나(면접 스타일 · 꼬리 질문 가이드 · 지침)를 따라 추천한다 **(임시: 뜻)**. 칸 이름은 목업 `usePersonaTone` 그대로 |
| `BAN_QST` | VARCHAR2(1000 CHAR) | Y |  | 금지 질문(면접 중) |
| `DEL_YN` | VARCHAR2(1 CHAR) | N | `'N'` | 삭제 유무. `N` = 쓰는 줄, `Y` = 지운 줄. 넣을 때 `N`(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다 |
| `REG_ID` | VARCHAR2(75 CHAR) | N |  | 등록아이디. 넣은 관리자의 녹스아이디. 설치할 때 넣은 처음 값은 `SYSTEM` |
| `REG_DT` | TIMESTAMP | N |  | 등록일. 넣은 때 |
| `UPD_ID` | VARCHAR2(75 CHAR) | N |  | 수정아이디. 마지막으로 고친 관리자의 녹스아이디. 처음 넣을 때는 등록아이디와 같다 |
| `UPD_DT` | TIMESTAMP | N |  | 수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |

- 제약:
  - 기본 키 (`AGENT_ID`)
  - `CHECK (DEL_YN IN ('Y', 'N'))`
  - `CHECK (RCMD_CNT BETWEEN 1 AND 3)`
- 외래 키: `AGENT_ID` → `ITV_AGENT_MST.AGENT_ID`.
- 관리자가 저장한 적이 없으면 수정아이디가 `SYSTEM`(처음 값)이다. 화면의 "저장한 적 없음"은 이것으로 가른다(2절 14번).
- **질문 하나에 자동으로 추천하는 최대 횟수는 칸으로 두지 않고 서버 설정이다 (결정, 2026-12-05 사용자 "권장대로 하자")**: 처음 값 2번 **(임시)**. 예 추천 수 2 · 최대 횟수 2면 질문 하나에 두 번까지, 한 번에 2개씩 추천한다. 관리자가 바꾸는 화면이 없어서다. 에이전트마다 다르게 하려면 이 표에 칸을 더한다. 개발 코드의 `app.experienced.follow-up-max` 와 같다.

### 3.5 `ITV_RPT_SET` — 리포트 작성

에이전트마다 한 줄. 면접 뒤 AI 리포트를 쓰는 방법. 리포트 항목은 `ITV_RPT_ITM` 에 따로 둔다.

| 칸 | 형식 | NULL | 기본값 | 뜻 |
|---|---|---|---|---|
| `AGENT_ID` | VARCHAR2(20 CHAR) | N |  | 기본 키. 어느 에이전트의 설정인가(1 : 1) → `ITV_AGENT_MST.AGENT_ID` |
| `GOOD_INCL_YN` | VARCHAR2(1 CHAR) | N |  | 리포트 항목마다 "잘 드러남"을 쓰는가(목업 `include.good`) |
| `WEAK_INCL_YN` | VARCHAR2(1 CHAR) | N |  | 리포트 항목마다 "미흡"을 쓰는가(목업 `include.bad`) |
| `UNKN_INCL_YN` | VARCHAR2(1 CHAR) | N |  | 리포트 항목마다 "확인 안 됨"을 쓰는가(목업 `include.unknown`) |
| `QUOTE_INCL_YN` | VARCHAR2(1 CHAR) | N |  | 리포트 항목마다 근거가 된 답변을 인용하는가(목업 `include.quote`) |
| `WRT_GUIDE` | CLOB | N |  | 리포트 작성 지침 |
| `DEL_YN` | VARCHAR2(1 CHAR) | N | `'N'` | 삭제 유무. `N` = 쓰는 줄, `Y` = 지운 줄. 넣을 때 `N`(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다 |
| `REG_ID` | VARCHAR2(75 CHAR) | N |  | 등록아이디. 넣은 관리자의 녹스아이디. 설치할 때 넣은 처음 값은 `SYSTEM` |
| `REG_DT` | TIMESTAMP | N |  | 등록일. 넣은 때 |
| `UPD_ID` | VARCHAR2(75 CHAR) | N |  | 수정아이디. 마지막으로 고친 관리자의 녹스아이디. 처음 넣을 때는 등록아이디와 같다 |
| `UPD_DT` | TIMESTAMP | N |  | 수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |

- 제약:
  - 기본 키 (`AGENT_ID`)
  - `CHECK (DEL_YN IN ('Y', 'N'))`
  - `CHECK (GOOD_INCL_YN IN ('Y', 'N'))`
  - `CHECK (WEAK_INCL_YN IN ('Y', 'N'))`
  - `CHECK (UNKN_INCL_YN IN ('Y', 'N'))`
  - `CHECK (QUOTE_INCL_YN IN ('Y', 'N'))`
  - `CHECK (GOOD_INCL_YN = 'Y' OR WEAK_INCL_YN = 'Y' OR UNKN_INCL_YN = 'Y' OR QUOTE_INCL_YN = 'Y')`
- 외래 키: `AGENT_ID` → `ITV_AGENT_MST.AGENT_ID`.
- 리포트 항목을 고쳐 저장해도 이 줄의 수정 칸을 함께 고친다(목업은 리포트 작성 탭 전체를 한 번에 저장하고 "누가 언제"를 하나로 보인다).
- 관리자가 저장한 적이 없으면 수정아이디가 `SYSTEM`(처음 값)이다. 화면의 "저장한 적 없음"은 이것으로 가른다(2절 14번).

### 3.6 `ITV_RPT_ITM` — 리포트 항목

리포트 작성마다 여러 개. AI 리포트를 나눠 정리하는 기준(예 직무 역량). 경력은 면접 후 평가 항목이기도 하다(2026-12-03 사용자 결정).

| 칸 | 형식 | NULL | 기본값 | 뜻 |
|---|---|---|---|---|
| `RPT_ITM_ID` | VARCHAR2(20 CHAR) | N |  | 리포트 항목 ID. `RPI` + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리. 예 `RPI2026120400000001`. 공용 시퀀스 `ITV_CMN_SEQ` |
| `AGENT_ID` | VARCHAR2(20 CHAR) | N |  | 어느 리포트 작성의 항목인가 → `ITV_RPT_SET.AGENT_ID` |
| `SORT_SEQ` | NUMBER(10) | N |  | 리포트에 나오는 순서(1부터) |
| `ITM_NM` | VARCHAR2(100 CHAR) | N |  | 리포트 항목 이름. 지우지 않은 것끼리, 같은 에이전트 안에서 겹치지 않는다 |
| `DSCR` | VARCHAR2(500 CHAR) | Y |  | 무엇을 보는 항목인가(화면 "기준") |
| `DEL_YN` | VARCHAR2(1 CHAR) | N | `'N'` | 삭제 유무. `N` = 쓰는 줄, `Y` = 지운 줄. 넣을 때 `N`(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다 |
| `REG_ID` | VARCHAR2(75 CHAR) | N |  | 등록아이디. 넣은 관리자의 녹스아이디. 설치할 때 넣은 처음 값은 `SYSTEM` |
| `REG_DT` | TIMESTAMP | N |  | 등록일. 넣은 때 |
| `UPD_ID` | VARCHAR2(75 CHAR) | N |  | 수정아이디. 마지막으로 고친 관리자의 녹스아이디. 처음 넣을 때는 등록아이디와 같다 |
| `UPD_DT` | TIMESTAMP | N |  | 수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |

- 제약:
  - 기본 키 (`RPT_ITM_ID`)
  - `CHECK (DEL_YN IN ('Y', 'N'))`
  - `CHECK (REGEXP_LIKE(RPT_ITM_ID, '^RPI[0-9]{16}$'))`
  - `CHECK (SORT_SEQ >= 1)`
- ID 매기기: `'RPI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(ITV_CMN_SEQ.NEXTVAL, 8, '0')`.
- 외래 키: `AGENT_ID` → `ITV_RPT_SET.AGENT_ID`.
- 같은 에이전트 안에서 지우지 않은 항목끼리 이름이 겹치지 않는다(목업 409 `REPORT_ITEM_EXISTS`). 서버가 지킨다. DB 제약은 없다(2026-12-17). 저장 순서는 2절 10번.
- 찾기용 인덱스 (`AGENT_ID`, `SORT_SEQ`): 리포트 작성 탭 · AI 리포트가 순서대로 읽는다.
- 경력 면접 평가가 이 ID를 가리킨다(경력 DB를 다시 정할 때 외래 키를 건다).

### 3.7 처음 값

설치할 때 등록아이디 `SYSTEM` 으로 넣는다(목업 `mocks/data.js` 그대로).

- 에이전트 14개: 유형 7개 × (`PERSONALITY` 순서 1, `JOB` 순서 2). 이름은 신입 인성 면접 · 직무 면접, 경력 HR면접 · 기술면접(2026-12-17 고객 요청). 면접 AI 사용 여부는 신입 `N` · 경력 `Y`, 사용 여부 `Y`, 켠 적 `Y`(2026-11-26 사용자 결정).
- 질문 준비: 최대 질문 수 5, 예상 꼬리 질문 수 2, 공통 금지 질문 없음, 두 저장 칸은 `SYSTEM` · 넣은 때.
- 꼬리 질문 추천: 지침 "답변에서 구체적이지 않은 부분을 찾아 사실과 본인의 역할을 확인하는 질문을 만든다.", 추천 수 2, 페르소나 반영 `Y`, 금지 질문은 경력만 "전 직장의 영업 비밀에 해당하는 내용은 묻지 않는다.".
- 리포트 작성: 잘 드러남 · 미흡 · 인용 `Y`, 확인 안 됨 `N`, 지침 "점수나 등급은 매기지 않는다. 리포트 항목마다 잘 드러난 부분과 미흡했던 부분을 서술하고 근거가 된 답변을 인용한다. 합격 여부 판단은 쓰지 않는다."
- 질문 유형: 없다(관리자가 넣는다. 목업의 견본 질문 유형은 화면을 보기 위한 것이다).
- 리포트 항목:

| 면접 종류 | 구분 | 항목(순서대로) |
|---|---|---|
| `PERSONALITY` | 신입 | 협업과 소통 · 태도와 책임감 · 가치관 |
| `PERSONALITY` | 경력 | 협업과 소통 · 이직 동기 · 조직 적응 |
| `JOB` | 신입 | 직무 역량 · 문제 해결 · 협업과 소통 |
| `JOB` | 경력 | Job Description · 보유역량 FIT |

<!-- 표별 칸 끝 -->

## 4. 정할 것

1. ~~유형을 코드로 둘지 표로 둘지~~ **정함(2026-12-04 사용자 "그렇게 확정하자")**: 코드 그룹 `APPLICANT_TYPE`(신입 · 경력 일곱, 추가 내용 1 = 구분)로 합치고 유형 표를 두지 않는다. 까닭: 목업에 유형을 더하거나 고치는 화면이 없고, 유형마다 딸린 설정은 모두 에이전트(면접 종류)에 붙어 있다. 신입 유형 코드 그룹 `NEW_GRAD_APPLICANT_TYPE` 은 이 그룹으로 합친다. 경력 유형 코드 글자(`PHD` 등)는 임시다.
2. 신입 질문 묶음이 면접 종류 코드 대신 에이전트 ID를 가리키게 한 것(2절 6번).
3. 면접 종류를 더할 때 설정을 복사하면 질문 유형의 "마지막으로 테스트한 글"도 옮길지. 목업대로 옮긴다(`../20261201/db-rules.md` 13절 22번은 "지우는 쪽 권장"이었다). 다른 유형의 지원자로 테스트한 글이라 "테스트 안 함"이 더 정확하다는 점은 남는다.
4. ~~신입 새 면접 종류의 코드 모양~~ **정함(2026-12-05)**: `KIND_` + 에이전트 ID의 날짜 · 번호 16자리(2절 3번). 남은 것: ID 머리글자 `AGT` · `QTP` · `RPI`(임시).
5. 꼬리 질문 추천의 "페르소나 반영"의 뜻(임시: 고른 페르소나의 면접 스타일 · 꼬리 질문 가이드 · 지침을 따른다).
6. 경력 면접 평가가 리포트 항목을 가리키는 외래 키 · 질문 은행이 에이전트를 가리키는 것은 그 표를 다시 정할 때.

## 5. `../20261201/` 설계와 다른 점

- 유형 표(`APLCNT_TYPE`)를 두지 않고 코드 그룹 `APPLICANT_TYPE` 으로 둔다(결정, 2026-12-04). 면접 종류 표(`interview_kind`)를 `ITV_AGENT_MST` 로 이름을 바꾸고 유형을 번호 대신 코드로, 구분 칸(`TRACK`)을 더했다.
- 기본 키를 번호(`id` · `interview_kind_id` NUMBER(19))에서 글자 ID(`AGENT_ID` · `QST_TYPE_ID` · `RPT_ITM_ID`, 공용 시퀀스)로 바꿨다. 설정 세 표 · 질문 유형 · 리포트 항목은 `AGENT_ID` 로 잇는다.
- 끝 다섯 칸을 붙이고 비우지 않는다. 처음 값의 등록아이디는 `SYSTEM`.
- 질문 준비에 저장 칸 둘(질문 생성 설정 · 공통 금지 질문)을 더했다(목업이 따로 보인다). 저장한 적이 없으면 NULL 대신 `SYSTEM`(2절 14번).
- 지우기를 모두 지움 표시로 바꾸고, 이름 · 코드 유니크를 지우지 않은 줄끼리만으로 바꿨다. 질문 유형을 지울 때 질문의 `QST_TYPE_ID` 를 NULL로 바꾸는 일을 없앴다.
- 질문 유형을 복사할 때 마지막으로 테스트한 글을 목업대로 옮긴다.
- 신입 질문 묶음이 에이전트 ID를 가리킨다(면접 종류 코드 대신).
- 새로 쓰는 `CHECK`: 면접 종류 코드 모양, 순서 ≥ 1, 사용 중이면 켠 적이 있음. 유형 코드는 `CHECK` 를 두지 않고 코드 그룹 `APPLICANT_TYPE` 으로만 관리한다(2026-12-05 사용자 "코드로 관리하자").
- 질문 유형의 사용 여부 기본값을 `Y` 로 했다(새 질문 유형은 켜진 채로. 2026-12-05 사용자 결정).
- (2026-12-17) 유니크 제약 · 유니크 인덱스를 모두 뺐다(겹침은 서버가 지킨다). 찾는 데 쓰이던 것은 일반 인덱스로 남겼다.
