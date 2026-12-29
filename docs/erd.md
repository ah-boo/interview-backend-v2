# DB 구조 그림 (ERD)

> 다루는 것: 표와 그 사이의 관계. `db/oracle/schema.sql` 에서 뽑아 만든 그림이다(2026-11-30. 2026-12-06 에 옛 `IV_` 표를 걷어낸 것을, 2026-12-15 에 12/14 ~ 15 의 바뀜(면접 종류별 리포트 · 확인할 점, 페르소나 묶음, 면접위원 묶음 · 만든 쪽 칸 없앰, 경력 기본사항 `IMP_ID` 없앰, 질문 은행 표 · `ITV_AGENT_MST.has_been_enabled` · `ITV_FLW_SET.use_persona_tone` 없앰)을, 2026-12-16 에 경력 면접 평가 표 `experienced_interview_evaluation` · 면접위원 메모 표 `experienced_interviewer_memo` 없앰을 반영했다). 표와 칸의 설명은 [database.md](database.md).
>
> **`schema.sql` 에는 외래 키가 없다.** 프로젝트 규칙(엔티티 사이의 연관 금지)대로 번호만 저장한다. 아래의 선은 번호 칸의 이름으로 본 논리적 관계다. `design-constraints.sql` 도 외래 키를 걸지 않는다(2026-12-22 결정). 관계는 모두 코드가 지킨다.
>
> 선 읽는 법: `||--o{` 는 "하나에 여러 개", `||--o|` 는 "하나에 많아야 하나", 왼쪽이 `|o` 면 그 번호가 비어 있을 수 있다. 칸의 `PK` 는 기본 키, `FK` 는 다른 표의 번호를 담는 칸이다(제약이 걸렸다는 뜻이 아니다).
>
> 스키마를 바꾸면 `./gradlew generateOracleSchema` 로 `schema.sql` 을 다시 만든 뒤 이 그림도 고친다.
>
> **2026-12-17: 표 · 칸 이름을 명명 규칙([db-naming-rule.md](db-naming-rule.md))의 이름으로 모두 바꿨다**(`ITV_NEW_APLCNT_MST`, `REG_DT` 등. 옛 이름과의 짝은 `db/naming/names.tsv`). 같은 날 유니크(UK)를 모두 뺐다: 아래에서 "겹치지 않는다"고 적은 것은 서버가 지키는 규칙이고 DB 제약이 아니다. 영역별 그림은 자동으로 만드는 [db-spec-oracle.md](db-spec-oracle.md) 3장에도 있다. 같은 날 개인정보 칸 여덟 곳에 `_ENC`(암호문) · `_HASH`(해시) 칸을 더했다(지금은 비어 있다. [database.md](database.md) "개인정보 암호화를 붙일 때").
>
> 페르소나 표(`ITV_PERSONA_MST`)는 새 DB 설계(`docs/db-v2/`)로 맨 먼저 옮긴 표다(2026-12-04). 2026-12-05에 새 구상(`docs/db-v2/20261204/persona-db.md`)으로 다시 옮겨 ID 가 글자(`PERSONA_ID`)이고 삭제 유무 칸이 있다. 페르소나를 가리키는 `PERSONA_ID` 칸도 모두 글자다. 같은 날 더한 코드 표 `common_code_group` · `common_code` 는 2026-12-15 에 없앴다. 권한 표 `ITV_PERM_MST` · `ITV_PERM_ASGN` 와 신입 물었음 표 `ITV_NEW_QST_ASK` 도 그림에는 없고 6절 표 목록에만 있다.

## 1. 한눈에

2026-12-06 에 옛 공통 표(`IV_RECRUITMENT`, `IV_CANDIDATE`, `IV_INTERVIEW`, `IV_BRIEFING`, `IV_QUESTION`, `IV_ROOM`, `IV_UTTERANCE`, `IV_FOLLOW_UP`, `IV_EVALUATION`, `IV_REPORT`, `IV_AI_JOB`, `IV_MAIL_DELIVERY`, 엑셀 올리기 · 신입 · 경력 앞 판의 표 등)를 걷어냈다. 남은 `IV_` 표는 없다(사용자 표 `IV_USER_ACCOUNT` 도 같은 날 없앴고, 질문 은행은 새 구상의 `question_bank` 로 바꿨다). 그 밖은 새 구상의 표다.

- 에이전트 관리(2절): `ITV_AGENT_MST` 와 설정 다섯 표. 신입 · 경력의 질문 묶음이 에이전트(면접 종류)를 가리킨다.
- 관리자 신입(3절): 채용 시즌 → 지원자 · 면접 일정 · 사전 리포트 · 질문. 신입은 면접 방이 없다.
- 관리자 경력(4절): 지원자 · 첨부파일 · 불러오기 → 면접 일정(면접 키 `EIV…`) → 사전 리포트 · 질문 → 면접 방(`ITV_EXP_INTV_SESS`) · 받아 적은 말 · 꼬리 질문 추천 · 채택 · 물었음 · AI 리포트 · 메일.
- 사용자 · 권한: `ITV_PERM_MST`, `ITV_PERM_ASGN`. 사람은 사내 `USERS`(읽기만)의 녹스아이디 글자로 이어진다(5절). 사용자 표 `IV_USER_ACCOUNT` 는 2026-12-06 에 없앴다.

## 2. 에이전트 관리

에이전트(구분 × 지원자 유형 × 면접 종류) → 질문 생성 설정 · 질문 유형 · 꼬리 질문 추천 설정 · 리포트 작성 설정 · 리포트 항목.
새 구상(`docs/db-v2/20261204/agent-db.md`)을 따르는 표 여섯이다(2026-12-05): 이름은 `ITV_` 로 시작하는 대문자다(2026-12-17). ID 는 글자(`AGT` · `QTP` · `RPI` + 만든 날짜 8자리 + 공용 시퀀스 번호 8자리),
지우면 줄을 지우지 않고 `DEL_YN` 를 `Y` 로 바꾸며, 등록 · 수정 네 칸은 비우지 않는다(서버가 넣은 줄은 `SYSTEM`). 설정 세 표는 에이전트마다 줄이 하나씩 반드시 있어 기본 키가 `AGENT_ID` 다.
지원자 유형은 표가 아니라 enum `ApplicantType`(2026-12-15)의 이름( 공채 · 인턴 · 장학생 · 신입박사 · 기업경력 · 기업경력+박사 · 기업경력+석사)다. 표에 `CHECK` 를 두지 않고 서버가 고정 목록으로 확인한다. 경력의 넷은 지원자에게 붙는 유형이고, 에이전트 표(`ITV_AGENT_MST`)에는 둘만 들어간다(2026-12-29 고객 요청): `PHD`(신입박사(석사). 신입박사 · 유형 없음이 쓴다) · `CAREER`(기업체. 기업경력 · +박사 · +석사가 쓴다). 지원자 유형 → 에이전트 유형은 `ExpTypes.agentType` 이 바꾼다.
리포트 항목은 이름이 겹치지 않게(지우지 않은 줄에서 에이전트 + 이름. 서버가 검사한다) 지움 표시 → 임시 이름(그 줄의 ID) → 최종 이름 순서로 저장하고, 저장 처음에 `ITV_RPT_SET` 의 그 줄을 잠근다.

```mermaid
erDiagram
    ITV_AGENT_MST ||--|| ITV_QST_GEN_SET : "AGENT_ID"
    ITV_AGENT_MST ||--o{ ITV_QST_TYPE : "AGENT_ID"
    ITV_AGENT_MST ||--|| ITV_FLW_SET : "AGENT_ID"
    ITV_AGENT_MST ||--|| ITV_RPT_SET : "AGENT_ID"
    ITV_AGENT_MST ||--o{ ITV_RPT_ITM : "AGENT_ID"
    ITV_AGENT_MST {
        string AGENT_ID PK
        string TRACK
        string APLCNT_TYPE
        string INTV_TYPE_CD
        string INTV_TYPE_NM
        string AI_USE_YN
        string USE_YN
        string DEL_YN
        string REG_ID
        datetime REG_DT
        string UPD_ID
        datetime UPD_DT
    }
    ITV_QST_GEN_SET {
        string AGENT_ID PK
        number MAX_QST_CNT
        number EXPT_FLW_CNT
        string BAN_QST
        string DEL_YN
        string REG_ID
        datetime REG_DT
        string UPD_ID
        datetime UPD_DT
    }
    ITV_QST_TYPE {
        string QST_TYPE_ID PK
        string AGENT_ID FK
        number SORT_SEQ
        number PRIO_RANK
        string GRP_NM
        string QST_TYPE_NM
        string DSCR
        string PURP
        text GEN_CRIT
        string TRGT_TYPE
        string TRGT_RULE
        string UNSURE_ACTN
        string QST_EXMPL
        string FLBK_QST
        string BAN_QST
        string FILL_ONLY_YN
        string USE_YN
        string DEL_YN
        string REG_ID
        datetime REG_DT
        string UPD_ID
        datetime UPD_DT
    }
    ITV_FLW_SET {
        string AGENT_ID PK
        text GEN_GUIDE
        number RCMD_CNT
        string BAN_QST
        string DEL_YN
        string REG_ID
        datetime REG_DT
        string UPD_ID
        datetime UPD_DT
    }
    ITV_RPT_SET {
        string AGENT_ID PK
        string GOOD_INCL_YN
        string WEAK_INCL_YN
        string UNKN_INCL_YN
        string QUOTE_INCL_YN
        text WRT_GUIDE
        string DEL_YN
        string REG_ID
        datetime REG_DT
        string UPD_ID
        datetime UPD_DT
    }
    ITV_RPT_ITM {
        string RPT_ITM_ID PK
        string AGENT_ID FK
        number SORT_SEQ
        string ITM_NM
        string DSCR
        string DEL_YN
        string REG_ID
        datetime REG_DT
        string UPD_ID
        datetime UPD_DT
    }
    ITV_PROMPT_MST {
        string PROMPT_ID PK
        string TASK_ID
        string APLCNT_TYPE
        string DTL_TYPE
        string INTV_TYPE
        text SYSTEM_PROMPT
        text USR_PROMPT
        string DEL_YN
        string REG_ID
        datetime REG_DT
        string UPD_ID
        datetime UPD_DT
    }
```

프롬프트(`ITV_PROMPT_MST`. 2026-12-23)는 위 그림에 선이 없다. 에이전트를 포함해 다른 표를 가리키지 않는다. 칸: `PROMPT_ID`(`PMT…`), 작업 ID `TASK_ID`, 지원자 유형 `APLCNT_TYPE`, 상세 구분 `DTL_TYPE`, 면접 종류 `INTV_TYPE`, 시스템 프롬프트 `SYSTEM_PROMPT` · 사용자 프롬프트 `USR_PROMPT`(CLOB), 공통 다섯 칸. Agent 가 작업 이름으로 읽어 간다(API 명세 18.3. 2026-12-24). 쓰는 화면은 없다.

## 3. 관리자 신입

채용 시즌과 지원자 정보는 새 구상(`docs/db-v2/20261204/new-grad-db.md`)의 표 열이다(2026-12-05): 채용 시즌 → 신입 지원자 → 정보마다 한 표.
지원자 표 아홉은 (채용 시즌, 접수번호[, 순서 번호])가 기본 키이고, 다시 올리면 줄을 실제로 지우고 새로 넣는다. 지원자 표끼리는 외래 키 없이 접수번호 글자로 잇는다
(기본사항에 없는 접수번호의 줄도 받아 둔다). 칸이 많은 표는 키 칸과 몇 칸만 그렸다. 모든 칸은 `db/oracle/schema.sql` 과 설계 문서에 있다.

```mermaid
erDiagram
    ITV_NEW_RECRT_MST ||--o{ ITV_NEW_APLCNT_MST : "RECRT_ID"
    ITV_NEW_APLCNT_MST ||..|| ITV_NEW_APLCNT_INFO : "접수번호"
    ITV_NEW_APLCNT_MST ||..o{ ITV_NEW_APLCNT_EDU : "접수번호"
    ITV_NEW_APLCNT_MST ||..o{ ITV_NEW_APLCNT_CRS : "접수번호"
    ITV_NEW_APLCNT_MST ||..o{ ITV_NEW_APLCNT_CERT : "접수번호"
    ITV_NEW_APLCNT_MST ||..o{ ITV_NEW_APLCNT_AWD : "접수번호"
    ITV_NEW_APLCNT_MST ||..o{ ITV_NEW_APLCNT_ACT : "접수번호"
    ITV_NEW_APLCNT_MST ||..o{ ITV_NEW_APLCNT_CARR : "접수번호"
    ITV_NEW_APLCNT_MST ||..o| ITV_NEW_APLCNT_ESSAY : "접수번호"
    ITV_NEW_RECRT_MST {
        string RECRT_ID PK
        string RECRT_NM
        string STAT
        date INTV_STRT_DT
        date INTV_END_DT
        string DEL_YN
        string REG_ID
        datetime REG_DT
        string UPD_ID
        datetime UPD_DT
    }
    ITV_NEW_APLCNT_MST {
        string RECRT_ID PK
        string APLCNT_NO PK
        string APLCNT_TYPE
        string NM
        string NM_ENC
        string NM_HASH
        string CMPNY_NM
        number RECRT_YYYY
        string RECRT_CTGR
        string RECRT_RND
        string APLY_DIV
        string JOB_GRP
        string JOB_CTGR
        string DEL_YN
        string REG_ID
        datetime REG_DT
        string UPD_ID
        datetime UPD_DT
    }
    ITV_NEW_APLCNT_INFO {
        string RECRT_ID PK
        string APLCNT_NO PK
        string MAJOR_FIELD
        string FINAL_EDU
        string APLY_EDU
        text MAIN_ACT
        string ADVSR
        string ADVSR_ENC
        string ADVSR_HASH
        string etc "나머지 52칸"
        string DEL_YN
        string REG_ID
        datetime REG_DT
        string UPD_ID
        datetime UPD_DT
    }
    ITV_NEW_APLCNT_EDU {
        string RECRT_ID PK
        string APLCNT_NO PK
        number SEQ PK
        string EDU_LVL
        string SCHL_NM
        string MAJOR_NM
        string ADVSR
        string ADVSR_ENC
        string ADVSR_HASH
        string etc "나머지 13칸"
        string DEL_YN
        string REG_ID
        datetime REG_DT
        string UPD_ID
        datetime UPD_DT
    }
    ITV_NEW_APLCNT_CRS {
        string RECRT_ID PK
        string APLCNT_NO PK
        number SEQ PK
        string CRS_NM
        number CRDT
        string GRD
        string etc "나머지 8칸"
        string DEL_YN
        string REG_ID
        datetime REG_DT
        string UPD_ID
        datetime UPD_DT
    }
    ITV_NEW_APLCNT_CERT {
        string RECRT_ID PK
        string APLCNT_NO PK
        number SEQ PK
        string CTGR
        string CERT_NM
        string CERT_GRD
        number SCORE
        number MAX_SCORE
        datetime ACQ_DT
        string CERT_NO
        string TEST_LOC
        string DEL_YN
        string REG_ID
        datetime REG_DT
        string UPD_ID
        datetime UPD_DT
    }
    ITV_NEW_APLCNT_AWD {
        string RECRT_ID PK
        string APLCNT_NO PK
        number SEQ PK
        string AWD_TYPE
        string AWD_YYYYMM
        string AWD_NM
        string AWD_ORG
        text AWD_DTL
        string DEL_YN
        string REG_ID
        datetime REG_DT
        string UPD_ID
        datetime UPD_DT
    }
    ITV_NEW_APLCNT_ACT {
        string RECRT_ID PK
        string APLCNT_NO PK
        number SEQ PK
        string CTGR_CD
        string CTGR
        string ACT_TYPE
        string STRT_YYYYMM
        string END_YYYYMM
        string ACT_NM
        text ACT_DTL
        string DEL_YN
        string REG_ID
        datetime REG_DT
        string UPD_ID
        datetime UPD_DT
    }
    ITV_NEW_APLCNT_CARR {
        string RECRT_ID PK
        string APLCNT_NO PK
        number SEQ PK
        string CMPNY_NM
        string DEPT
        string POS
        string JOB_DUTY
        text CARR_DTL
        string etc "나머지 5칸"
        string DEL_YN
        string REG_ID
        datetime REG_DT
        string UPD_ID
        datetime UPD_DT
    }
    ITV_NEW_APLCNT_ESSAY {
        string RECRT_ID PK
        string APLCNT_NO PK
        string ESSAY_TOPIC_1
        text ESSAY_1
        string etc "주제 · 에세이 2 ~ 4"
        string DEL_YN
        string REG_ID
        datetime REG_DT
        string UPD_ID
        datetime UPD_DT
    }
```

신입 JD(`ITV_NEW_JD_MST`. 2026-12-23)는 위 그림에 선이 없다. 채용 시즌에 매이지 않고 사업부 × 직무마다 최신 한 줄만 두며, 지원자와는 지원부문 · 지원직군의 글자로 이어진다(5장). 칸: `JD_ID`, `APLY_DIV`, `JOB_CTGR`, 직무 소개 `JOB_DSCR_TXT`, 담당업무 `RESP_TXT` · 추천 과목 `RCMD_CRS_TXT` · 필요역량 `NEED_CMPTNC_TXT` · 우대역량 `PREF_CMPTNC_TXT`(넷은 CLOB), 공통 다섯 칸. 데이터는 `db/newgrad-jd/` 의 INSERT 문으로 넣는다.

면접 일정도 새 구상(`docs/db-v2/20261204/new-grad-schedule-db.md`)의 표 셋이다(2026-12-05): 평가위원조 → 지원자 일정 · 면접위원 일정.
일정은 채용 시즌 · 면접 종류(`JOB` 직무 · `PERSONALITY` 인성. 보여 주는 순서도 직무 → 인성. 2026-12-18)마다 따로다. 같은 조 코드라도 직무 A1 과 인성 A1 은 다른 조다. 조의 면접일은 조 표에 하나만 둔다.
다시 올리거나 화면에서 조를 고치면 달라진 줄만 실제로 지우고 새로 넣는다. 조의 내용이 바뀌면 조의 수정일이 바뀐다(화면이 읽은 뒤에 다른 사람이 고쳤는지 이 값으로 안다).
지원자 · 면접위원 표와는 외래 키 없이 접수번호 · 녹스아이디 글자로 잇는다. 한 조 안에서 면접 순서는 겹치지 않는다(서버가 맞춘다. 인덱스만 있다).

```mermaid
erDiagram
    ITV_NEW_RECRT_MST ||--o{ ITV_NEW_INTVR_GRP : "RECRT_ID"
    ITV_NEW_INTVR_GRP ||..o{ ITV_NEW_APLCNT_SCHD : "면접 종류 + 조 코드"
    ITV_NEW_INTVR_GRP ||..o{ ITV_NEW_INTVR_SCHD : "면접 종류 + 조 코드"
    ITV_NEW_INTVR_GRP {
        string RECRT_ID PK
        string INTV_TYPE_CD PK
        string GRP_CD PK
        datetime INTV_DT
        string DEL_YN
        string REG_ID
        datetime REG_DT
        string UPD_ID
        datetime UPD_DT
    }
    ITV_NEW_APLCNT_SCHD {
        string RECRT_ID PK
        string INTV_TYPE_CD PK
        string APLCNT_NO PK
        string GRP_CD
        number INTV_SEQ
        string TIME_SLOT
        string FILE_APLCNT_NM
        string FILE_APLCNT_NM_ENC
        string FILE_APLCNT_NM_HASH
        string DEL_YN
        string REG_ID
        datetime REG_DT
        string UPD_ID
        datetime UPD_DT
    }
    ITV_NEW_INTVR_SCHD {
        string RECRT_ID PK
        string INTV_TYPE_CD PK
        string GRP_CD PK
        string USR_ID PK
        string ATND_YN
        datetime LAST_ATND_DT
        string DEL_YN
        string REG_ID
        datetime REG_DT
        string UPD_ID
        datetime UPD_DT
    }
```

### 신입 질문 만들기

사전 리포트(공통)는 지원자마다, 면접 종류별 리포트(요약 + 확인할 점)와 질문 묶음은 지원자 × 에이전트(면접 종류)마다 있고 다시 만들면 줄이 는다. 화면에는 "지금 쓰는 줄"(`CUR_YN` = Y)이 보인다(2026-12-14 ~ 15 갱신).

- 2026-12-24(새 Agent 로 옮김): 사전 리포트는 새 Agent 를 지원자마다 한 번 불러 만든다. 공통 사전 리포트 줄은 그 호출의 상태를 들고(`CONT` 는 2026-12-27 부터 AI 가 쓴 학력 · 경력 요약을 담는다. 못 만들면 비운다), 받은 면접 종류별 리포트를 `ITV_NEW_TYPE_RPT` 에 나눠 넣는다: 핵심 이력은 `CARR_SUMM`, 검증해야 할 내용은 `CHK_PNT`(`SUMM_ITM` 은 비운다). 칸은 그대로이고 넣는 모양만 바뀌었다.
- 만드는 순서: 학력 · 경력 요약(공통 사전 리포트의 `CONT`. 2026-12-27) → 면접 종류별 리포트(`ITV_NEW_TYPE_RPT`. 2026-12-24 부터 핵심 이력 `CARR_SUMM` 와 확인할 점 `CHK_PNT`. `SUMM_ITM` 은 비운다) → 질문(기본 묶음. 2026-12-24 부터 확인할 점에서 만들지 않는다. 새 Agent 가 질문마다 선정 근거 `RATNL` 을 쓴다) → 사용 중인 페르소나마다 말투만 바꾼 페르소나 묶음.
- 기본 묶음 · 페르소나 묶음은 `DFLT_QST_SET_ID` 로 가른다(NULL = 기본 묶음). 페르소나 묶음의 줄은 `DFLT_QST_ID` 로 짝인 기본 줄을 가리킨다. 면접위원이 다시 만든 묶음과 만든 쪽 칸(`creator_kind`)은 2026-12-15 에 없앴다.
- 고른 질문만 다시 만들면 그대로 둔 질문은 새 묶음에 옮겨 적고 `COPY_FROM_QST_ID` 로 바탕 줄을 가리킨다(2026-12-15 `generated_question_set_id` · `referenced_information` 을 지웠다).

```mermaid
erDiagram
    ITV_NEW_RECRT_MST ||--o{ ITV_NEW_PRE_RPT : "RECRT_ID"
    ITV_NEW_RECRT_MST ||--o{ ITV_NEW_QST_MST : "RECRT_ID"
    ITV_AGENT_MST ||--o{ ITV_NEW_QST_MST : "AGENT_ID"
    ITV_NEW_PRE_RPT ||--o{ ITV_NEW_QST_MST : "PRE_RPT_ID"
    ITV_NEW_PRE_RPT ||--o{ ITV_NEW_TYPE_RPT : "PRE_RPT_ID"
    ITV_AGENT_MST ||--o{ ITV_NEW_TYPE_RPT : "AGENT_ID"
    ITV_NEW_TYPE_RPT |o--o{ ITV_NEW_QST_MST : "TYPE_RPT_ID"
    ITV_NEW_QST_MST |o--o{ ITV_NEW_QST_MST : "DFLT_QST_SET_ID"
    ITV_NEW_QST_MST ||--o{ ITV_NEW_QST_DTL : "QST_SET_ID"
    ITV_NEW_QST_DTL ||--o{ ITV_NEW_QST_DTL : "PRNT_QST_ID"
    ITV_NEW_QST_DTL |o--o{ ITV_NEW_QST_DTL : "DFLT_QST_ID"
    ITV_NEW_PRE_RPT {
        string PRE_RPT_ID PK
        string RECRT_ID FK
        string APLCNT_NO
        string GEN_STAT
        number ATMPT_CNT
        datetime LAST_ATMPT_DT
        datetime NEXT_ATMPT_DT
        text CONT
        string FAIL_RSN
        string AI_MODEL_NM
        string CRT_CAUSE
        string CUR_YN
        string REGEN_NEED_YN
        datetime GEN_DT
        string PROMPT_VER
    }
    ITV_NEW_TYPE_RPT {
        string TYPE_RPT_ID PK
        string RECRT_ID FK
        string APLCNT_NO
        string AGENT_ID FK
        string PRE_RPT_ID FK
        text SUMM_ITM
        text CHK_PNT
        text CARR_SUMM
        string GEN_STAT
        number ATMPT_CNT
        datetime LAST_ATMPT_DT
        datetime NEXT_ATMPT_DT
        string FAIL_RSN
        string AI_MODEL_NM
        string PROMPT_VER
        string CRT_CAUSE
        string CUR_YN
        string REGEN_NEED_YN
        datetime GEN_DT
    }
    ITV_NEW_QST_MST {
        string QST_SET_ID PK
        string RECRT_ID FK
        string AGENT_ID FK
        string APLCNT_NO
        string PERSONA_ID FK
        string PRE_RPT_ID FK
        string REGEN_SCOPE
        string BASE_QST_SET_ID FK
        number TRGT_QST_CNT
        string GEN_RSLT
        number ATMPT_CNT
        datetime LAST_ATMPT_DT
        datetime NEXT_ATMPT_DT
        string FAIL_RSN
        string CRT_CAUSE
        string CUR_YN
        string REGEN_NEED_YN
        datetime GEN_DT
        string AI_MODEL_NM
        string DFLT_QST_SET_ID FK
        string TYPE_RPT_ID FK
        string PROMPT_VER
    }
    ITV_NEW_QST_DTL {
        string QST_ID PK
        string QST_SET_ID FK
        string PRNT_QST_ID FK
        string QST_TYPE_ID FK
        string QST_TYPE_NM
        number QST_TYPE_PRIO
        number SEQ
        string QST_TXT
        string FLBK_YN
        string COPY_FROM_QST_ID FK
        string DFLT_QST_ID FK
        string EVAL_GUIDE
        string EXPT_ANS_TYPE
        number FIRST_QST_SCORE
        string RATNL
    }
```

질문 만들기는 새 구상의 표 다섯이다(2026-12-05 셋, 2026-12-14 면접 종류별 리포트 · 확인할 점 더함. 위 "신입 질문 만들기" 그림). 다시 만들기 예약은 표 `ITV_NEW_REGEN_SCHD`(채용 시즌 × 면접 종류마다 하나. 2026-12-18. 기본 키 `RECRT_ID` + `INTV_TYPE_CD`, 칸 10개, 가리키는 표는 채용 시즌)에 둔다. 그림에는 넣지 않았다.

## 4. 관리자 경력

지원자 정보 일곱 가지와 첨부파일, 불러오기 기록 · 결과, 면접 일정 · 면접위원, 사전 리포트 · 면접 종류별 리포트 · 확인할 점 · 질문 만들기의 표 다섯(면접 종류별 리포트 · 확인할 점은 2026-12-15 더함), 면접 중 · 뒤의 표 일곱은 새 구상의 표 스물넷이다(2026-12-05. 2026-12-06 부터 면접 방 · 받아 적은 말 · 추천 · AI 리포트 · 메일도 이 표가 원본이다. 아래 "경력 지원자와 불러오기" 그림. `docs/db-v2/20261204/experienced-db.md`).

**경력 지원자와 불러오기(새 구상)**

```mermaid
erDiagram
    ITV_EXP_APLCNT_IMP ||--o{ ITV_EXP_APLCNT_IMP_RSLT : "IMP_ID"
    ITV_EXP_APLCNT_MST ||..o{ ITV_EXP_APLCNT_EDU : "APLCNT_NO"
    ITV_EXP_APLCNT_MST ||..o{ ITV_EXP_APLCNT_WORK_CARR : "APLCNT_NO"
    ITV_EXP_APLCNT_MST ||..o{ ITV_EXP_APLCNT_RSCH_CARR : "APLCNT_NO"
    ITV_EXP_APLCNT_MST ||..o{ ITV_EXP_APLCNT_LANG_CERT : "APLCNT_NO"
    ITV_EXP_APLCNT_MST ||..o{ ITV_EXP_APLCNT_ACT : "APLCNT_NO"
    ITV_EXP_APLCNT_MST ||..o{ ITV_EXP_APLCNT_MOTV : "APLCNT_NO"
    ITV_EXP_APLCNT_MST ||..o{ ITV_EXP_APLCNT_ATCH : "APLCNT_NO"
    ITV_EXP_APLCNT_MST ||..o{ ITV_EXP_INTV_SCHD : "APLCNT_NO"
    ITV_EXP_INTV_SCHD ||--o{ ITV_EXP_INTV_SCHD_INTVR : "INTV_ID"
    ITV_EXP_APLCNT_MST ||..o{ ITV_EXP_PRE_RPT : "APLCNT_NO"
    ITV_EXP_PRE_RPT ||--o{ ITV_EXP_PRE_RPT_ATCH : "PRE_RPT_ID"
    ITV_EXP_APLCNT_ATCH ||..o{ ITV_EXP_PRE_RPT_ATCH : "ATCH_ID"
    ITV_EXP_APLCNT_MST ||..o{ ITV_EXP_QST_MST : "APLCNT_NO"
    ITV_EXP_PRE_RPT ||..o{ ITV_EXP_QST_MST : "PRE_RPT_ID"
    ITV_EXP_PRE_RPT ||--o{ ITV_EXP_TYPE_RPT : "PRE_RPT_ID"
    ITV_EXP_TYPE_RPT |o--o{ ITV_EXP_QST_MST : "TYPE_RPT_ID"
    ITV_EXP_QST_MST |o--o{ ITV_EXP_QST_MST : "DFLT_QST_SET_ID"
    ITV_EXP_QST_MST ||--o{ ITV_EXP_QST_DTL : "QST_SET_ID"
    ITV_EXP_QST_DTL |o--o{ ITV_EXP_QST_DTL : "DFLT_QST_ID"
    ITV_EXP_INTV_SCHD ||..o| ITV_EXP_INTV_SESS : "INTV_ID"
    ITV_EXP_INTV_SESS ||..o{ ITV_EXP_INTV_UTTR : "INTV_SESS_ID"
    ITV_EXP_INTV_SESS ||..o{ ITV_EXP_FLW_RCMD : "INTV_SESS_ID"
    ITV_EXP_FLW_RCMD ||..o{ ITV_EXP_FLW_ADPT : "RCMD_ID"
    ITV_EXP_QST_DTL |o..o{ ITV_EXP_QST_ASK : "QST_ID"
    ITV_EXP_INTV_SCHD ||..o| ITV_EXP_INTV_RPT : "INTV_ID"
    ITV_EXP_INTV_RPT ||..o{ ITV_EXP_MAIL_SEND : "INTV_ID"
    ITV_EXP_APLCNT_MST {
        string APLCNT_NO PK
        string NM
        string NM_ENC
        string NM_HASH
        string APLY_DEPT_CD
        string APLY_DEPT_NM
        string RECRTR_ID
        string APLCNT_TYPE
    }
    ITV_EXP_APLCNT_EDU {
        string APLCNT_NO PK
        number SEQ PK
        string EDU_LVL
        string GRDT_STAT
        string INTG_PHD_YN
        string ADVSR
        string ADVSR_ENC
        string ADVSR_HASH
    }
    ITV_EXP_APLCNT_WORK_CARR {
        string APLCNT_NO PK
        number SEQ PK
        string CMPNY_NM
        string EMPL_YN
        text RESP
    }
    ITV_EXP_APLCNT_RSCH_CARR {
        string APLCNT_NO PK
        number SEQ PK
        string RSCH_TITLE
        text RSCH_DTL
    }
    ITV_EXP_APLCNT_LANG_CERT {
        string APLCNT_NO PK
        number SEQ PK
        string CERT_NM
        string GRD_SCORE
    }
    ITV_EXP_APLCNT_ACT {
        string APLCNT_NO PK
        number SEQ PK
        string ACT_NM
        text ACT_DTL
    }
    ITV_EXP_APLCNT_MOTV {
        string APLCNT_NO PK
        number SEQ PK
        string ITM_NM
        text CONT
    }
    ITV_EXP_APLCNT_ATCH {
        string ATCH_ID PK
        string APLCNT_NO
        number SEQ
        string SRC_FILE_KEY
        string FILE_TYPE
        string STRG_PATH
        string EXTR_STAT
        number EXTR_RND
        text EXTR_TXT
        number EXTR_TXT_RND
    }
    ITV_EXP_INTV_SCHD {
        string INTV_ID PK
        string SCHD_NO
        string APLCNT_NO
        string INTV_TYPE_CD
        datetime STRT_DT
        datetime END_DT
        string PLACE_NM
        string AGENT_ID
        string MATCH_STAT
    }
    ITV_EXP_INTV_SCHD_INTVR {
        string INTV_ID PK
        string USR_ID PK
        string ATND_YN
        datetime LAST_ATND_DT
    }
    ITV_EXP_PRE_RPT {
        string PRE_RPT_ID PK
        string APLCNT_NO
        string GEN_STAT
        number ATMPT_CNT
        datetime LAST_ATMPT_DT
        datetime NEXT_ATMPT_DT
        text CONT
        string FAIL_RSN
        string AI_MODEL_NM
        string CRT_CAUSE
        string CUR_YN
        datetime GEN_DT
        string PROMPT_VER
    }
    ITV_EXP_PRE_RPT_ATCH {
        string PRE_RPT_ID PK
        string ATCH_ID PK
        string FILE_NM
        string USE_STAT
        number USED_EXTR_RND
    }
    ITV_EXP_TYPE_RPT {
        string TYPE_RPT_ID PK
        string APLCNT_NO
        string AGENT_ID
        string PRE_RPT_ID
        text SUMM_ITM
        text CHK_PNT
        text CARR_SUMM
        string GEN_STAT
        number ATMPT_CNT
        datetime LAST_ATMPT_DT
        datetime NEXT_ATMPT_DT
        string FAIL_RSN
        string AI_MODEL_NM
        string PROMPT_VER
        string CRT_CAUSE
        string CUR_YN
        datetime GEN_DT
    }
    ITV_EXP_QST_MST {
        string QST_SET_ID PK
        string APLCNT_NO
        string AGENT_ID
        string PERSONA_ID
        string PRE_RPT_ID
        string REGEN_SCOPE
        string BASE_QST_SET_ID
        number TRGT_QST_CNT
        string GEN_RSLT
        number ATMPT_CNT
        datetime LAST_ATMPT_DT
        datetime NEXT_ATMPT_DT
        string FAIL_RSN
        string AI_MODEL_NM
        string CRT_CAUSE
        string CUR_YN
        datetime GEN_DT
        string DFLT_QST_SET_ID
        string TYPE_RPT_ID
        string PROMPT_VER
    }
    ITV_EXP_QST_DTL {
        string QST_ID PK
        string QST_SET_ID
        string PRNT_QST_ID
        string QST_TYPE_ID
        string QST_TYPE_NM
        number QST_TYPE_PRIO
        string COPY_FROM_QST_ID
        number SEQ
        string QST_TXT
        string FLBK_YN
        string DFLT_QST_ID
        string EVAL_GUIDE
        string EXPT_ANS_TYPE
        number FIRST_QST_SCORE
        string RATNL
    }
    ITV_EXP_INTV_SESS {
        string INTV_SESS_ID PK
        string INTV_ID
        string SESS_STAT
        datetime STRT_DT
        datetime END_DT
    }
    ITV_EXP_INTV_UTTR {
        string UTTR_ID PK
        string INTV_SESS_ID
        number SEQ
        string SPKR
        string QST_ID
    }
    ITV_EXP_FLW_RCMD {
        string RCMD_ID PK
        string INTV_SESS_ID
        string ORGN_TYPE
        string AGENT_RCMD_KEY
        string AI_MODEL_NM
        string PROMPT_VER
    }
    ITV_EXP_FLW_ADPT {
        string RCMD_ID PK
        string USR_ID PK
        string ADPT_MTHD
    }
    ITV_EXP_QST_ASK {
        string ASK_MARK_ID PK
        string USR_ID
        string QST_ID
        string RCMD_ID
    }
    ITV_EXP_INTV_RPT {
        string INTV_ID PK
        string RPT_STAT
        clob CONT
        datetime GEN_DT
        string AI_MODEL_NM
        string PROMPT_VER
    }
    ITV_EXP_MAIL_SEND {
        string INTV_ID PK
        string USR_ID PK
        string SEND_STAT
        string RCPT_EMAIL
        string RCPT_EMAIL_ENC
        string RCPT_EMAIL_HASH
        datetime SEND_DT
    }
    ITV_EXP_APLCNT_IMP {
        string IMP_ID PK
        string IMP_STAT
        number RCV_APLCNT_CNT
        number NEW_APLCNT_CNT
        number EXIST_APLCNT_CNT
        number NOTYPE_APLCNT_CNT
        datetime FIN_DT
    }
    ITV_EXP_APLCNT_IMP_RSLT {
        string IMP_ID PK
        string APLCNT_NO PK
        string RSLT_CD
        string APLCNT_TYPE
        string APLCNT_NM
        string APLCNT_NM_ENC
        string APLCNT_NM_HASH
    }
```

## 5. 번호가 아닌 값으로 이어진 것

번호(ID) 칸이 아니라 글자 값으로 이어져 있어 위 그림에 선이 없다.

| 어디 | 무엇으로 이어지나 |
| --- | --- |
| `ITV_NEW_APLCNT_SCHD.APLCNT_NO`, `ITV_NEW_INTVR_SCHD.USR_ID` | 일정의 지원자는 같은 시즌의 신입 지원자(접수번호), 면접위원은 사내 `USERS.KNOX_ID`(녹스아이디)와 글자로 이어진다. 지원자 표에 없는 접수번호도 받아 둔다 |
| `ITV_NEW_APLCNT_*.APLCNT_NO` | 신입 지원자 표 아홉이 (채용 시즌, 접수번호)로 이어진다. 설계의 참조는 채용 시즌으로만 적고 지원자 표끼리는 글자로 잇는다 |
| `ITV_NEW_JD_MST.APLY_DIV` · `JOB_CTGR` | 신입 지원자(`ITV_NEW_APLCNT_MST`)의 지원부문 · 지원직군과 글자로 이어진다(2026-12-23). 둘 다 정확히 같은 JD 가 그 지원자의 JD 다. 채용 시즌은 보지 않는다 |
| `ITV_EXP_JD_MST` 의 코드 넷(`DEPT_CD` · `LRG_JOB_CD` · `MID_JOB_CD` · `SML_JOB_CD`) | 경력 지원자(`ITV_EXP_APLCNT_MST`)의 같은 칸 넷과 이어진다(2026-12-18). 넷이 모두 같은 JD 가 그 지원자의 JD 다 |
| `ITV_NEW_APLCNT_SCHD.GRP_CD`, `ITV_NEW_INTVR_SCHD.GRP_CD` | 같은 시즌 · 같은 면접 종류의 평가위원조(`ITV_NEW_INTVR_GRP`) |
| `ITV_EXP_INTV_SCHD_INTVR.USR_ID`, `ITV_EXP_FLW_ADPT.USR_ID`, `ITV_EXP_QST_ASK.USR_ID`, `ITV_EXP_MAIL_SEND.USR_ID` | 사내 `USERS.KNOX_ID`(녹스아이디)와 글자로 이어진다 |
| `ITV_AGENT_MST.APLCNT_TYPE`, `ITV_AGENT_MST.INTV_TYPE_CD` | 지원자의 유형(enum `ApplicantType` 의 이름. 코드 그룹은 2026-12-15 에 없앴다)과 면접 종류 코드. 그 면접에 맞는 에이전트를 이 값으로 찾는다 |
| `REG_ID` · `UPD_ID` 칸(`REGEN_REQ_ID` 같은 `…_ID` 사번 칸 포함) | 사람의 녹스아이디를 글자로 적어 둔 것이다(서버가 넣은 줄은 `SYSTEM`). 사내 `USERS.KNOX_ID` 와 글자로 이어진다 |

## 6. 표 목록

| 표 | 칸 수 | 번호로 가리키는 표 |
| --- | --- | --- |
| `ITV_EXP_APLCNT_MST` | 22 | - |
| `ITV_EXP_APLCNT_EDU` | 21 | - |
| `ITV_EXP_APLCNT_WORK_CARR` | 16 | - |
| `ITV_EXP_APLCNT_RSCH_CARR` | 12 | - |
| `ITV_EXP_APLCNT_LANG_CERT` | 11 | - |
| `ITV_EXP_APLCNT_ACT` | 12 | - |
| `ITV_EXP_APLCNT_MOTV` | 9 | - |
| `ITV_EXP_JD_MST` | 18 | - |
| `ITV_EXP_APLCNT_ATCH` | 22 | - |
| `ITV_EXP_INTV_SCHD` | 14 | `ITV_AGENT_MST` |
| `ITV_EXP_INTV_SCHD_INTVR` | 9 | `ITV_EXP_INTV_SCHD` |
| `ITV_EXP_PRE_RPT` | 18 | - |
| `ITV_EXP_PRE_RPT_ATCH` | 10 | `ITV_EXP_PRE_RPT`, `ITV_EXP_APLCNT_ATCH` |
| `ITV_EXP_TYPE_RPT` | 22 | `ITV_AGENT_MST`, `ITV_EXP_PRE_RPT` |
| `ITV_EXP_QST_MST` | 25 | `ITV_AGENT_MST`, `ITV_PERSONA_MST`, `ITV_EXP_PRE_RPT`, `ITV_EXP_TYPE_RPT`, `ITV_EXP_QST_MST` |
| `ITV_EXP_QST_DTL` | 20 | `ITV_EXP_QST_MST`, `ITV_EXP_QST_DTL`, `ITV_QST_TYPE` |
| `ITV_EXP_INTV_SESS` | 14 | `ITV_EXP_INTV_SCHD` |
| `ITV_EXP_INTV_UTTR` | 16 | `ITV_EXP_INTV_SESS`, `ITV_EXP_QST_DTL` |
| `ITV_EXP_FLW_RCMD` | 16 | `ITV_EXP_INTV_SESS`, `ITV_EXP_INTV_UTTR`, `ITV_EXP_QST_DTL` |
| `ITV_EXP_FLW_ADPT` | 8 | `ITV_EXP_FLW_RCMD` |
| `ITV_EXP_QST_ASK` | 10 | `ITV_EXP_QST_DTL`, `ITV_EXP_FLW_RCMD` |
| `ITV_EXP_INTV_RPT` | 16 | `ITV_EXP_INTV_SCHD` |
| `ITV_EXP_MAIL_SEND` | 16 | `ITV_EXP_INTV_RPT` |
| `ITV_EXP_APLCNT_IMP` | 18 | - |
| `ITV_EXP_APLCNT_IMP_RSLT` | 12 | `ITV_EXP_APLCNT_IMP` |
| `ITV_PERSONA_MST` | 14 | - |
| `ITV_AGENT_MST` | 12 | - |
| `ITV_QST_GEN_SET` | 9 | `ITV_AGENT_MST` |
| `ITV_QST_TYPE` | 22 | `ITV_AGENT_MST` |
| `ITV_FLW_SET` | 9 | `ITV_AGENT_MST` |
| `ITV_RPT_SET` | 11 | `ITV_AGENT_MST` |
| `ITV_RPT_ITM` | 10 | `ITV_AGENT_MST` |
| `ITV_PROMPT_MST` | 12 | - |
| `ITV_NEW_RECRT_MST` | 10 | - |
| `ITV_NEW_APLCNT_MST` | 18 | `ITV_NEW_RECRT_MST` |
| `ITV_NEW_APLCNT_INFO` | 66 | `ITV_NEW_RECRT_MST` |
| `ITV_NEW_APLCNT_EDU` | 27 | `ITV_NEW_RECRT_MST` |
| `ITV_NEW_APLCNT_CRS` | 19 | `ITV_NEW_RECRT_MST` |
| `ITV_NEW_APLCNT_CERT` | 16 | `ITV_NEW_RECRT_MST` |
| `ITV_NEW_APLCNT_AWD` | 13 | `ITV_NEW_RECRT_MST` |
| `ITV_NEW_APLCNT_ACT` | 15 | `ITV_NEW_RECRT_MST` |
| `ITV_NEW_APLCNT_CARR` | 18 | `ITV_NEW_RECRT_MST` |
| `ITV_NEW_APLCNT_ESSAY` | 15 | `ITV_NEW_RECRT_MST` |
| `ITV_NEW_INTVR_GRP` | 9 | `ITV_NEW_RECRT_MST` |
| `ITV_NEW_REGEN_SCHD` | 10 | `ITV_NEW_RECRT_MST` |
| `ITV_NEW_JD_MST` | 13 | - |
| `ITV_NEW_APLCNT_SCHD` | 14 | `ITV_NEW_RECRT_MST`, `ITV_NEW_INTVR_GRP` |
| `ITV_NEW_INTVR_SCHD` | 11 | `ITV_NEW_RECRT_MST`, `ITV_NEW_INTVR_GRP` |
| `ITV_NEW_PRE_RPT` | 20 | `ITV_NEW_RECRT_MST`, `ITV_NEW_APLCNT_MST` |
| `ITV_NEW_TYPE_RPT` | 24 | `ITV_NEW_RECRT_MST`, `ITV_AGENT_MST`, `ITV_NEW_PRE_RPT` |
| `ITV_NEW_QST_MST` | 27 | `ITV_NEW_RECRT_MST`, `ITV_AGENT_MST`, `ITV_NEW_APLCNT_MST`, `ITV_PERSONA_MST`, `ITV_NEW_PRE_RPT`, `ITV_NEW_TYPE_RPT`, `ITV_NEW_QST_MST` |
| `ITV_NEW_QST_DTL` | 20 | `ITV_NEW_QST_MST`, `ITV_NEW_QST_DTL`, `ITV_QST_TYPE` |
| `ITV_PERM_MST` | 10 | - |
| `ITV_PERM_ASGN` | 12 | `ITV_PERM_MST` |
| `ITV_NEW_QST_ASK` | 7 | `ITV_NEW_QST_DTL` |
