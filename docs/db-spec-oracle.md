# DB 명세서 (Oracle): ERD · 테이블 명세서

> 기준: 2026-12-17 `명명규칙-테이블재설계` 브랜치(명명 규칙 [db-naming-rule.md](db-naming-rule.md) 적용, 유니크 없음). **Oracle 19c 에 만들어지는 모양 그대로** 적었다: 타입은 Oracle 타입, 제약 · 인덱스 이름은 Oracle 에 걸리는 이름이다.
>
> 만든 법: 아래 파일에서 뽑아 만들었다(손으로 쓰지 않는다). 스키마가 바뀌면 `./gradlew generateOracleSchema generateDesignConstraints` 뒤에 레포 맨 위에서 `python db/oracle/gen_db_spec.py` 로 다시 뽑는다.
> - 표 · 칸 · 타입 · NOT NULL · 기본 키 · 인덱스: `db/oracle/schema.sql`(엔티티에서 `./gradlew generateOracleSchema` 로 나온 것)
> - CHECK · 참조(주석) · 기본값 · 엔티티로 적지 못한 인덱스 · 시퀀스 설정 · 칸 설명: `db/oracle/design-constraints.sql`(`./gradlew generateDesignConstraints`)
> - 논리명 · 설명: Oracle 칸 주석(`COMMENT ON COLUMN`). 설계 SQL(`docs/db-v2/20261204/*.sql`)에서 읽는다(같은 주석을 `design-constraints.sql` 이 Oracle 에 건다). 주석은 `논리명. 설명` 꼴로 쓴다: 첫 마침표 앞이 논리명(짧은 명사)이고 뒤가 설명이다(2026-12-17 에 시스템과 비교해 고쳤다).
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
| 표 | 55 |
| 칸 | 891 |
| 기본 키 | 55 |
| 외래 키 제약(걸지 않는다. 2026-12-22) | 0 |
| 다른 표를 가리키는 칸(참조. 제약 없음) | 66 |
| 유니크 제약(쓰지 않는다. 2026-12-17) | 0 |
| CHECK 제약 | 218 |
| 인덱스(기본 키의 인덱스 제외) | 87 |
| 시퀀스 | 4 |

## 2. 공통 규칙

- **타입**: 글자는 `VARCHAR2(n CHAR)`(글자 수 기준), 긴 글은 `CLOB`, 숫자는 `NUMBER(p)` · `NUMBER(p,s)`, 때는 `TIMESTAMP`. 참 · 거짓은 `VARCHAR2(1 CHAR)` 에 `Y` · `N` 을 넣고 CHECK 로 막는다.
- **공통 칸**(거의 모든 표): `REG_ID` 등록아이디(녹스아이디, 서버가 넣은 줄은 `SYSTEM`), `REG_DT` 등록일시, `UPD_ID` 수정아이디, `UPD_DT` 수정일시, `DEL_YN` 삭제 유무(Y/N). 표의 맨 끝에 이 순서로 둔다. 줄은 지우지 않고 `DEL_YN = Y` 로 표시한다.
- **이름**: 표 `ITV_…`, 기본 키 `PK_표`, CHECK `CK_표_번호`, 인덱스 `IX_표_번호`. 유니크(UK)는 쓰지 않는다(겹침은 서버가 막는다). 아래 명세의 "기본 키"에는 칸만 적었다.
- **기본값**: 칸의 DEFAULT 는 `design-constraints.sql` 이 건다(`ALTER TABLE … MODIFY`). 값은 설계 SQL(`docs/db-v2/20261204/*.sql`)에 있다.
- **글자 ID**: 접두사 3자 + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 8자리(예 `NGK2026121500000001`). 접두사와 형식은 표마다 CHECK(`REGEXP_LIKE`)로 막는다.
- **참조**: 엔티티끼리 연관을 두지 않고 번호만 저장한다. **외래 키 제약은 걸지 않는다**(2026-12-22 결정). 이 문서의 참조 · FK 는 어느 칸이 어느 표를 가리키는지만 보여 준다. 맞추는 것은 서버가 한다.

### 시퀀스

| 시퀀스 | 설정 | 쓰는 ID 접두사 |
|---|---|---|
| `ITV_CMN_SEQ` | `START WITH 1 INCREMENT BY 1 MINVALUE 1 MAXVALUE 99999999 CYCLE CACHE 20` | AGT(에이전트) · QTP(질문 유형) · RPI(리포트 항목) · PSN(페르소나) · PMA(권한 부여) · PMT(프롬프트) |
| `ITV_EXP_SEQ` | `START WITH 1 INCREMENT BY 1 MINVALUE 1 MAXVALUE 99999999 CYCLE CACHE 20` | EXI(불러오기) · EXA(첨부) · EPR(사전 리포트) · EKR(면접 종류별 리포트) · EIV(면접 일정) · ERM(면접 방) · EUT(발화) · EFR(꼬리 질문 추천) · EAM(물었음) · EJD(JD) |
| `ITV_NEW_SEQ` | `START WITH 1 INCREMENT BY 1 MINVALUE 1 MAXVALUE 99999999 CYCLE CACHE 20` | NGR(채용 시즌) · NGP(사전 리포트) · NGK(면접 종류별 리포트) · NJD(JD) |
| `ITV_QST_SEQ` | `START WITH 1 INCREMENT BY 1 MINVALUE 1 MAXVALUE 99999999 CYCLE CACHE 20` | NGQ · NGI(신입 묶음 · 질문), EQS · EQI(경력 묶음 · 질문) |

## 3. ERD

영역마다 그림 하나다. 칸은 키(PK)와 다른 표를 가리키는 칸(FK 로 표시. 제약은 없다)만 그렸고, 나머지 칸은 "그 밖의 칸 n개"로 줄였다(전체는 5절). 다른 영역의 표는 기본 키만 있는 상자로 그렸다.

선: `||--o{` 는 "하나에 여러 개"(가리키는 칸이 NOT NULL), `|o--o{` 는 그 칸이 비어 있을 수 있음. 선의 글은 가리키는 칸이다.

### 3.1 공통 · 시스템

표 3개: `ITV_GEN_REQ`, `ITV_PERM_ASGN`, `ITV_PERM_MST`

```mermaid
erDiagram
    ITV_GEN_REQ {
        VARCHAR2 GEN_REQ_ID PK
        VARCHAR2 RECRT_ID FK
        _ etc "그 밖의 칸 19개"
    }
    ITV_PERM_ASGN {
        VARCHAR2 PERM_ASGN_ID PK
        VARCHAR2 PERM_CD FK
        _ etc "그 밖의 칸 10개"
    }
    ITV_PERM_MST {
        VARCHAR2 PERM_CD PK
        _ etc "그 밖의 칸 9개"
    }
    ITV_NEW_RECRT_MST {
        VARCHAR2 RECRT_ID PK
    }
    ITV_NEW_RECRT_MST |o--o{ ITV_GEN_REQ : "RECRT_ID"
    ITV_PERM_MST ||--o{ ITV_PERM_ASGN : "PERM_CD"
```

### 3.2 에이전트 · 질문 설정 · 페르소나

표 8개: `ITV_AGENT_MST`, `ITV_FLW_SET`, `ITV_PERSONA_MST`, `ITV_PROMPT_MST`, `ITV_QST_GEN_SET`, `ITV_QST_TYPE`, `ITV_RPT_ITM`, `ITV_RPT_SET`

```mermaid
erDiagram
    ITV_AGENT_MST {
        VARCHAR2 AGENT_ID PK
        _ etc "그 밖의 칸 11개"
    }
    ITV_FLW_SET {
        VARCHAR2 AGENT_ID PK, FK
        _ etc "그 밖의 칸 8개"
    }
    ITV_PERSONA_MST {
        VARCHAR2 PERSONA_ID PK
        _ etc "그 밖의 칸 13개"
    }
    ITV_PROMPT_MST {
        VARCHAR2 PROMPT_ID PK
        _ etc "그 밖의 칸 11개"
    }
    ITV_QST_GEN_SET {
        VARCHAR2 AGENT_ID PK, FK
        _ etc "그 밖의 칸 8개"
    }
    ITV_QST_TYPE {
        VARCHAR2 QST_TYPE_ID PK
        VARCHAR2 AGENT_ID FK
        _ etc "그 밖의 칸 20개"
    }
    ITV_RPT_ITM {
        VARCHAR2 RPT_ITM_ID PK
        VARCHAR2 AGENT_ID FK
        _ etc "그 밖의 칸 8개"
    }
    ITV_RPT_SET {
        VARCHAR2 AGENT_ID PK, FK
        _ etc "그 밖의 칸 10개"
    }
    ITV_AGENT_MST ||--o{ ITV_FLW_SET : "AGENT_ID"
    ITV_AGENT_MST ||--o{ ITV_QST_GEN_SET : "AGENT_ID"
    ITV_QST_GEN_SET ||--o{ ITV_QST_TYPE : "AGENT_ID"
    ITV_RPT_SET ||--o{ ITV_RPT_ITM : "AGENT_ID"
    ITV_AGENT_MST ||--o{ ITV_RPT_SET : "AGENT_ID"
```

### 3.3 신입 채용 시즌 · 지원자 · 일정 · JD

표 14개: `ITV_NEW_APLCNT_ACT`, `ITV_NEW_APLCNT_AWD`, `ITV_NEW_APLCNT_CARR`, `ITV_NEW_APLCNT_CERT`, `ITV_NEW_APLCNT_CRS`, `ITV_NEW_APLCNT_EDU`, `ITV_NEW_APLCNT_ESSAY`, `ITV_NEW_APLCNT_INFO`, `ITV_NEW_APLCNT_MST`, `ITV_NEW_APLCNT_SCHD`, `ITV_NEW_INTVR_GRP`, `ITV_NEW_INTVR_SCHD`, `ITV_NEW_JD_MST`, `ITV_NEW_RECRT_MST`

```mermaid
erDiagram
    ITV_NEW_APLCNT_ACT {
        VARCHAR2 RECRT_ID PK, FK
        VARCHAR2 APLCNT_NO PK
        NUMBER SEQ PK
        _ etc "그 밖의 칸 12개"
    }
    ITV_NEW_APLCNT_AWD {
        VARCHAR2 RECRT_ID PK, FK
        VARCHAR2 APLCNT_NO PK
        NUMBER SEQ PK
        _ etc "그 밖의 칸 10개"
    }
    ITV_NEW_APLCNT_CARR {
        VARCHAR2 RECRT_ID PK, FK
        VARCHAR2 APLCNT_NO PK
        NUMBER SEQ PK
        _ etc "그 밖의 칸 15개"
    }
    ITV_NEW_APLCNT_CERT {
        VARCHAR2 RECRT_ID PK, FK
        VARCHAR2 APLCNT_NO PK
        NUMBER SEQ PK
        _ etc "그 밖의 칸 13개"
    }
    ITV_NEW_APLCNT_CRS {
        VARCHAR2 RECRT_ID PK, FK
        VARCHAR2 APLCNT_NO PK
        NUMBER SEQ PK
        _ etc "그 밖의 칸 16개"
    }
    ITV_NEW_APLCNT_EDU {
        VARCHAR2 RECRT_ID PK, FK
        VARCHAR2 APLCNT_NO PK
        NUMBER SEQ PK
        _ etc "그 밖의 칸 24개"
    }
    ITV_NEW_APLCNT_ESSAY {
        VARCHAR2 RECRT_ID PK, FK
        VARCHAR2 APLCNT_NO PK
        _ etc "그 밖의 칸 13개"
    }
    ITV_NEW_APLCNT_INFO {
        VARCHAR2 RECRT_ID PK, FK
        VARCHAR2 APLCNT_NO PK
        _ etc "그 밖의 칸 64개"
    }
    ITV_NEW_APLCNT_MST {
        VARCHAR2 RECRT_ID PK, FK
        VARCHAR2 APLCNT_NO PK
        _ etc "그 밖의 칸 16개"
    }
    ITV_NEW_APLCNT_SCHD {
        VARCHAR2 RECRT_ID PK, FK
        VARCHAR2 INTV_TYPE_CD PK
        VARCHAR2 APLCNT_NO PK
        _ etc "그 밖의 칸 11개"
    }
    ITV_NEW_INTVR_GRP {
        VARCHAR2 RECRT_ID PK, FK
        VARCHAR2 INTV_TYPE_CD PK
        VARCHAR2 GRP_CD PK
        _ etc "그 밖의 칸 6개"
    }
    ITV_NEW_INTVR_SCHD {
        VARCHAR2 RECRT_ID PK, FK
        VARCHAR2 INTV_TYPE_CD PK
        VARCHAR2 GRP_CD PK
        VARCHAR2 USR_ID PK
        _ etc "그 밖의 칸 7개"
    }
    ITV_NEW_JD_MST {
        VARCHAR2 JD_ID PK
        _ etc "그 밖의 칸 12개"
    }
    ITV_NEW_RECRT_MST {
        VARCHAR2 RECRT_ID PK
        _ etc "그 밖의 칸 9개"
    }
    ITV_NEW_RECRT_MST ||--o{ ITV_NEW_APLCNT_ACT : "RECRT_ID"
    ITV_NEW_RECRT_MST ||--o{ ITV_NEW_APLCNT_AWD : "RECRT_ID"
    ITV_NEW_RECRT_MST ||--o{ ITV_NEW_APLCNT_CARR : "RECRT_ID"
    ITV_NEW_RECRT_MST ||--o{ ITV_NEW_APLCNT_CERT : "RECRT_ID"
    ITV_NEW_RECRT_MST ||--o{ ITV_NEW_APLCNT_CRS : "RECRT_ID"
    ITV_NEW_RECRT_MST ||--o{ ITV_NEW_APLCNT_EDU : "RECRT_ID"
    ITV_NEW_RECRT_MST ||--o{ ITV_NEW_APLCNT_ESSAY : "RECRT_ID"
    ITV_NEW_RECRT_MST ||--o{ ITV_NEW_APLCNT_INFO : "RECRT_ID"
    ITV_NEW_RECRT_MST ||--o{ ITV_NEW_APLCNT_MST : "RECRT_ID"
    ITV_NEW_RECRT_MST ||--o{ ITV_NEW_APLCNT_SCHD : "RECRT_ID"
    ITV_NEW_RECRT_MST ||--o{ ITV_NEW_INTVR_GRP : "RECRT_ID"
    ITV_NEW_RECRT_MST ||--o{ ITV_NEW_INTVR_SCHD : "RECRT_ID"
```

### 3.4 신입 리포트 · 질문

표 5개: `ITV_NEW_PRE_RPT`, `ITV_NEW_QST_ASK`, `ITV_NEW_QST_DTL`, `ITV_NEW_QST_MST`, `ITV_NEW_TYPE_RPT`

```mermaid
erDiagram
    ITV_NEW_PRE_RPT {
        VARCHAR2 PRE_RPT_ID PK
        VARCHAR2 RECRT_ID FK
        _ etc "그 밖의 칸 18개"
    }
    ITV_NEW_QST_ASK {
        VARCHAR2 QST_ID PK, FK
        VARCHAR2 USR_ID PK
        _ etc "그 밖의 칸 5개"
    }
    ITV_NEW_QST_DTL {
        VARCHAR2 QST_ID PK
        VARCHAR2 QST_SET_ID FK
        VARCHAR2 PRNT_QST_ID FK
        VARCHAR2 QST_TYPE_ID FK
        VARCHAR2 DFLT_QST_ID FK
        VARCHAR2 COPY_FROM_QST_ID FK
        _ etc "그 밖의 칸 14개"
    }
    ITV_NEW_QST_MST {
        VARCHAR2 QST_SET_ID PK
        VARCHAR2 RECRT_ID FK
        VARCHAR2 AGENT_ID FK
        VARCHAR2 PERSONA_ID FK
        VARCHAR2 DFLT_QST_SET_ID FK
        VARCHAR2 BASE_QST_SET_ID FK
        VARCHAR2 PRE_RPT_ID FK
        VARCHAR2 TYPE_RPT_ID FK
        _ etc "그 밖의 칸 19개"
    }
    ITV_NEW_TYPE_RPT {
        VARCHAR2 TYPE_RPT_ID PK
        VARCHAR2 RECRT_ID FK
        VARCHAR2 AGENT_ID FK
        VARCHAR2 PRE_RPT_ID FK
        _ etc "그 밖의 칸 20개"
    }
    ITV_NEW_RECRT_MST {
        VARCHAR2 RECRT_ID PK
    }
    ITV_QST_TYPE {
        VARCHAR2 QST_TYPE_ID PK
    }
    ITV_PERSONA_MST {
        VARCHAR2 PERSONA_ID PK
    }
    ITV_AGENT_MST {
        VARCHAR2 AGENT_ID PK
    }
    ITV_NEW_RECRT_MST ||--o{ ITV_NEW_PRE_RPT : "RECRT_ID"
    ITV_NEW_QST_DTL ||--o{ ITV_NEW_QST_ASK : "QST_ID"
    ITV_NEW_QST_MST ||--o{ ITV_NEW_QST_DTL : "QST_SET_ID"
    ITV_NEW_QST_DTL |o--o{ ITV_NEW_QST_DTL : "PRNT_QST_ID"
    ITV_NEW_QST_DTL |o--o{ ITV_NEW_QST_DTL : "COPY_FROM_QST_ID"
    ITV_NEW_QST_DTL |o--o{ ITV_NEW_QST_DTL : "DFLT_QST_ID"
    ITV_QST_TYPE |o--o{ ITV_NEW_QST_DTL : "QST_TYPE_ID"
    ITV_NEW_RECRT_MST ||--o{ ITV_NEW_QST_MST : "RECRT_ID"
    ITV_NEW_PRE_RPT |o--o{ ITV_NEW_QST_MST : "PRE_RPT_ID"
    ITV_NEW_TYPE_RPT |o--o{ ITV_NEW_QST_MST : "TYPE_RPT_ID"
    ITV_NEW_QST_MST |o--o{ ITV_NEW_QST_MST : "BASE_QST_SET_ID"
    ITV_NEW_QST_MST |o--o{ ITV_NEW_QST_MST : "DFLT_QST_SET_ID"
    ITV_PERSONA_MST |o--o{ ITV_NEW_QST_MST : "PERSONA_ID"
    ITV_AGENT_MST ||--o{ ITV_NEW_QST_MST : "AGENT_ID"
    ITV_NEW_RECRT_MST ||--o{ ITV_NEW_TYPE_RPT : "RECRT_ID"
    ITV_AGENT_MST ||--o{ ITV_NEW_TYPE_RPT : "AGENT_ID"
    ITV_NEW_PRE_RPT |o--o{ ITV_NEW_TYPE_RPT : "PRE_RPT_ID"
```

### 3.5 경력 지원자 · 가져오기 · JD

표 11개: `ITV_EXP_APLCNT_ACT`, `ITV_EXP_APLCNT_ATCH`, `ITV_EXP_APLCNT_EDU`, `ITV_EXP_APLCNT_IMP`, `ITV_EXP_APLCNT_IMP_RSLT`, `ITV_EXP_APLCNT_LANG_CERT`, `ITV_EXP_APLCNT_MOTV`, `ITV_EXP_APLCNT_MST`, `ITV_EXP_APLCNT_RSCH_CARR`, `ITV_EXP_APLCNT_WORK_CARR`, `ITV_EXP_JD_MST`

```mermaid
erDiagram
    ITV_EXP_APLCNT_ACT {
        VARCHAR2 APLCNT_NO PK
        NUMBER SEQ PK
        _ etc "그 밖의 칸 10개"
    }
    ITV_EXP_APLCNT_ATCH {
        VARCHAR2 ATCH_ID PK
        _ etc "그 밖의 칸 21개"
    }
    ITV_EXP_APLCNT_EDU {
        VARCHAR2 APLCNT_NO PK
        NUMBER SEQ PK
        _ etc "그 밖의 칸 19개"
    }
    ITV_EXP_APLCNT_IMP {
        VARCHAR2 IMP_ID PK
        _ etc "그 밖의 칸 17개"
    }
    ITV_EXP_APLCNT_IMP_RSLT {
        VARCHAR2 IMP_ID PK, FK
        VARCHAR2 APLCNT_NO PK
        _ etc "그 밖의 칸 10개"
    }
    ITV_EXP_APLCNT_LANG_CERT {
        VARCHAR2 APLCNT_NO PK
        NUMBER SEQ PK
        _ etc "그 밖의 칸 9개"
    }
    ITV_EXP_APLCNT_MOTV {
        VARCHAR2 APLCNT_NO PK
        NUMBER SEQ PK
        _ etc "그 밖의 칸 7개"
    }
    ITV_EXP_APLCNT_MST {
        VARCHAR2 APLCNT_NO PK
        _ etc "그 밖의 칸 21개"
    }
    ITV_EXP_APLCNT_RSCH_CARR {
        VARCHAR2 APLCNT_NO PK
        NUMBER SEQ PK
        _ etc "그 밖의 칸 10개"
    }
    ITV_EXP_APLCNT_WORK_CARR {
        VARCHAR2 APLCNT_NO PK
        NUMBER SEQ PK
        _ etc "그 밖의 칸 14개"
    }
    ITV_EXP_JD_MST {
        VARCHAR2 JD_ID PK
        _ etc "그 밖의 칸 17개"
    }
    ITV_EXP_APLCNT_IMP ||--o{ ITV_EXP_APLCNT_IMP_RSLT : "IMP_ID"
```

### 3.6 경력 리포트 · 질문

표 5개: `ITV_EXP_PRE_RPT`, `ITV_EXP_PRE_RPT_ATCH`, `ITV_EXP_QST_DTL`, `ITV_EXP_QST_MST`, `ITV_EXP_TYPE_RPT`

```mermaid
erDiagram
    ITV_EXP_PRE_RPT {
        VARCHAR2 PRE_RPT_ID PK
        _ etc "그 밖의 칸 17개"
    }
    ITV_EXP_PRE_RPT_ATCH {
        VARCHAR2 PRE_RPT_ID PK, FK
        VARCHAR2 ATCH_ID PK, FK
        _ etc "그 밖의 칸 8개"
    }
    ITV_EXP_QST_DTL {
        VARCHAR2 QST_ID PK
        VARCHAR2 QST_SET_ID FK
        VARCHAR2 PRNT_QST_ID FK
        VARCHAR2 QST_TYPE_ID FK
        VARCHAR2 DFLT_QST_ID FK
        VARCHAR2 COPY_FROM_QST_ID FK
        _ etc "그 밖의 칸 14개"
    }
    ITV_EXP_QST_MST {
        VARCHAR2 QST_SET_ID PK
        VARCHAR2 AGENT_ID FK
        VARCHAR2 PERSONA_ID FK
        VARCHAR2 DFLT_QST_SET_ID FK
        VARCHAR2 BASE_QST_SET_ID FK
        VARCHAR2 PRE_RPT_ID FK
        VARCHAR2 TYPE_RPT_ID FK
        _ etc "그 밖의 칸 18개"
    }
    ITV_EXP_TYPE_RPT {
        VARCHAR2 TYPE_RPT_ID PK
        VARCHAR2 AGENT_ID FK
        VARCHAR2 PRE_RPT_ID FK
        _ etc "그 밖의 칸 19개"
    }
    ITV_EXP_APLCNT_ATCH {
        VARCHAR2 ATCH_ID PK
    }
    ITV_QST_TYPE {
        VARCHAR2 QST_TYPE_ID PK
    }
    ITV_AGENT_MST {
        VARCHAR2 AGENT_ID PK
    }
    ITV_PERSONA_MST {
        VARCHAR2 PERSONA_ID PK
    }
    ITV_EXP_PRE_RPT ||--o{ ITV_EXP_PRE_RPT_ATCH : "PRE_RPT_ID"
    ITV_EXP_APLCNT_ATCH ||--o{ ITV_EXP_PRE_RPT_ATCH : "ATCH_ID"
    ITV_EXP_QST_MST ||--o{ ITV_EXP_QST_DTL : "QST_SET_ID"
    ITV_EXP_QST_DTL |o--o{ ITV_EXP_QST_DTL : "PRNT_QST_ID"
    ITV_EXP_QST_DTL |o--o{ ITV_EXP_QST_DTL : "COPY_FROM_QST_ID"
    ITV_QST_TYPE |o--o{ ITV_EXP_QST_DTL : "QST_TYPE_ID"
    ITV_EXP_QST_DTL |o--o{ ITV_EXP_QST_DTL : "DFLT_QST_ID"
    ITV_AGENT_MST ||--o{ ITV_EXP_QST_MST : "AGENT_ID"
    ITV_PERSONA_MST |o--o{ ITV_EXP_QST_MST : "PERSONA_ID"
    ITV_EXP_PRE_RPT |o--o{ ITV_EXP_QST_MST : "PRE_RPT_ID"
    ITV_EXP_TYPE_RPT |o--o{ ITV_EXP_QST_MST : "TYPE_RPT_ID"
    ITV_EXP_QST_MST |o--o{ ITV_EXP_QST_MST : "BASE_QST_SET_ID"
    ITV_EXP_QST_MST |o--o{ ITV_EXP_QST_MST : "DFLT_QST_SET_ID"
    ITV_AGENT_MST ||--o{ ITV_EXP_TYPE_RPT : "AGENT_ID"
    ITV_EXP_PRE_RPT |o--o{ ITV_EXP_TYPE_RPT : "PRE_RPT_ID"
```

### 3.7 경력 면접 일정 · 면접 방 · 면접 후

표 9개: `ITV_EXP_FLW_ADPT`, `ITV_EXP_FLW_RCMD`, `ITV_EXP_INTV_RPT`, `ITV_EXP_INTV_SCHD`, `ITV_EXP_INTV_SCHD_INTVR`, `ITV_EXP_INTV_SESS`, `ITV_EXP_INTV_UTTR`, `ITV_EXP_MAIL_SEND`, `ITV_EXP_QST_ASK`

```mermaid
erDiagram
    ITV_EXP_FLW_ADPT {
        VARCHAR2 RCMD_ID PK, FK
        VARCHAR2 USR_ID PK
        _ etc "그 밖의 칸 6개"
    }
    ITV_EXP_FLW_RCMD {
        VARCHAR2 RCMD_ID PK
        VARCHAR2 INTV_SESS_ID FK
        VARCHAR2 UTTR_ID FK
        VARCHAR2 QST_ID FK
        VARCHAR2 PREP_QST_ID FK
        _ etc "그 밖의 칸 11개"
    }
    ITV_EXP_INTV_RPT {
        VARCHAR2 INTV_ID PK, FK
        _ etc "그 밖의 칸 15개"
    }
    ITV_EXP_INTV_SCHD {
        VARCHAR2 INTV_ID PK
        VARCHAR2 AGENT_ID FK
        _ etc "그 밖의 칸 12개"
    }
    ITV_EXP_INTV_SCHD_INTVR {
        VARCHAR2 INTV_ID PK, FK
        VARCHAR2 USR_ID PK
        _ etc "그 밖의 칸 7개"
    }
    ITV_EXP_INTV_SESS {
        VARCHAR2 INTV_SESS_ID PK
        VARCHAR2 INTV_ID FK
        _ etc "그 밖의 칸 12개"
    }
    ITV_EXP_INTV_UTTR {
        VARCHAR2 UTTR_ID PK
        VARCHAR2 INTV_SESS_ID FK
        VARCHAR2 QST_ID FK
        _ etc "그 밖의 칸 13개"
    }
    ITV_EXP_MAIL_SEND {
        VARCHAR2 INTV_ID PK, FK
        VARCHAR2 USR_ID PK
        _ etc "그 밖의 칸 14개"
    }
    ITV_EXP_QST_ASK {
        VARCHAR2 ASK_MARK_ID PK
        VARCHAR2 QST_ID FK
        VARCHAR2 RCMD_ID FK
        _ etc "그 밖의 칸 7개"
    }
    ITV_EXP_QST_DTL {
        VARCHAR2 QST_ID PK
    }
    ITV_AGENT_MST {
        VARCHAR2 AGENT_ID PK
    }
    ITV_EXP_FLW_RCMD ||--o{ ITV_EXP_FLW_ADPT : "RCMD_ID"
    ITV_EXP_INTV_SESS ||--o{ ITV_EXP_FLW_RCMD : "INTV_SESS_ID"
    ITV_EXP_INTV_UTTR |o--o{ ITV_EXP_FLW_RCMD : "UTTR_ID"
    ITV_EXP_QST_DTL |o--o{ ITV_EXP_FLW_RCMD : "QST_ID"
    ITV_EXP_QST_DTL |o--o{ ITV_EXP_FLW_RCMD : "PREP_QST_ID"
    ITV_EXP_INTV_SCHD ||--o{ ITV_EXP_INTV_RPT : "INTV_ID"
    ITV_AGENT_MST |o--o{ ITV_EXP_INTV_SCHD : "AGENT_ID"
    ITV_EXP_INTV_SCHD ||--o{ ITV_EXP_INTV_SCHD_INTVR : "INTV_ID"
    ITV_EXP_INTV_SCHD ||--o{ ITV_EXP_INTV_SESS : "INTV_ID"
    ITV_EXP_INTV_SESS ||--o{ ITV_EXP_INTV_UTTR : "INTV_SESS_ID"
    ITV_EXP_QST_DTL |o--o{ ITV_EXP_INTV_UTTR : "QST_ID"
    ITV_EXP_INTV_RPT ||--o{ ITV_EXP_MAIL_SEND : "INTV_ID"
    ITV_EXP_QST_DTL |o--o{ ITV_EXP_QST_ASK : "QST_ID"
    ITV_EXP_FLW_RCMD |o--o{ ITV_EXP_QST_ASK : "RCMD_ID"
```

## 4. 테이블 목록

| 영역 | 표 | 논리명 | 칸 | 기본 키 | 참조 | 참조됨 |
|---|---|---|---|---|---|---|
| 에이전트 · 질문 설정 · 페르소나 | [`ITV_AGENT_MST`](#ITV_AGENT_MST) | 에이전트 | 12 | AGENT_ID | 0 | 8 |
| 경력 지원자 · 가져오기 · JD | [`ITV_EXP_APLCNT_ACT`](#ITV_EXP_APLCNT_ACT) | 경력 면담지원활동 | 12 | APLCNT_NO, SEQ | 0 | 0 |
| 경력 지원자 · 가져오기 · JD | [`ITV_EXP_APLCNT_ATCH`](#ITV_EXP_APLCNT_ATCH) | 경력 첨부파일 | 22 | ATCH_ID | 0 | 1 |
| 경력 지원자 · 가져오기 · JD | [`ITV_EXP_APLCNT_EDU`](#ITV_EXP_APLCNT_EDU) | 경력 학력 | 21 | APLCNT_NO, SEQ | 0 | 0 |
| 경력 지원자 · 가져오기 · JD | [`ITV_EXP_APLCNT_IMP`](#ITV_EXP_APLCNT_IMP) | 경력 불러오기 기록 | 18 | IMP_ID | 0 | 1 |
| 경력 지원자 · 가져오기 · JD | [`ITV_EXP_APLCNT_IMP_RSLT`](#ITV_EXP_APLCNT_IMP_RSLT) | 경력 불러오기 결과 | 12 | IMP_ID, APLCNT_NO | 1 | 0 |
| 경력 지원자 · 가져오기 · JD | [`ITV_EXP_APLCNT_LANG_CERT`](#ITV_EXP_APLCNT_LANG_CERT) | 경력 어학자격 | 11 | APLCNT_NO, SEQ | 0 | 0 |
| 경력 지원자 · 가져오기 · JD | [`ITV_EXP_APLCNT_MOTV`](#ITV_EXP_APLCNT_MOTV) | 경력 지원동기 | 9 | APLCNT_NO, SEQ | 0 | 0 |
| 경력 지원자 · 가져오기 · JD | [`ITV_EXP_APLCNT_MST`](#ITV_EXP_APLCNT_MST) | 경력 지원자 | 22 | APLCNT_NO | 0 | 0 |
| 경력 지원자 · 가져오기 · JD | [`ITV_EXP_APLCNT_RSCH_CARR`](#ITV_EXP_APLCNT_RSCH_CARR) | 경력 연구경력 | 12 | APLCNT_NO, SEQ | 0 | 0 |
| 경력 지원자 · 가져오기 · JD | [`ITV_EXP_APLCNT_WORK_CARR`](#ITV_EXP_APLCNT_WORK_CARR) | 경력 근무경력 | 16 | APLCNT_NO, SEQ | 0 | 0 |
| 경력 면접 일정 · 면접 방 · 면접 후 | [`ITV_EXP_FLW_ADPT`](#ITV_EXP_FLW_ADPT) | 경력 꼬리 질문 채택 | 8 | RCMD_ID, USR_ID | 1 | 0 |
| 경력 면접 일정 · 면접 방 · 면접 후 | [`ITV_EXP_FLW_RCMD`](#ITV_EXP_FLW_RCMD) | 경력 꼬리 질문 추천 | 16 | RCMD_ID | 4 | 2 |
| 경력 면접 일정 · 면접 방 · 면접 후 | [`ITV_EXP_INTV_RPT`](#ITV_EXP_INTV_RPT) | 경력 AI 리포트 | 16 | INTV_ID | 1 | 1 |
| 경력 면접 일정 · 면접 방 · 면접 후 | [`ITV_EXP_INTV_SCHD`](#ITV_EXP_INTV_SCHD) | 경력 면접 일정 | 14 | INTV_ID | 1 | 3 |
| 경력 면접 일정 · 면접 방 · 면접 후 | [`ITV_EXP_INTV_SCHD_INTVR`](#ITV_EXP_INTV_SCHD_INTVR) | 경력 면접 일정 면접위원 | 9 | INTV_ID, USR_ID | 1 | 0 |
| 경력 면접 일정 · 면접 방 · 면접 후 | [`ITV_EXP_INTV_SESS`](#ITV_EXP_INTV_SESS) | 경력 면접 방 | 14 | INTV_SESS_ID | 1 | 2 |
| 경력 면접 일정 · 면접 방 · 면접 후 | [`ITV_EXP_INTV_UTTR`](#ITV_EXP_INTV_UTTR) | 경력 받아 적은 말 | 16 | UTTR_ID | 2 | 1 |
| 경력 지원자 · 가져오기 · JD | [`ITV_EXP_JD_MST`](#ITV_EXP_JD_MST) | 경력 JD | 18 | JD_ID | 0 | 0 |
| 경력 면접 일정 · 면접 방 · 면접 후 | [`ITV_EXP_MAIL_SEND`](#ITV_EXP_MAIL_SEND) | 경력 메일 발송 | 16 | INTV_ID, USR_ID | 1 | 0 |
| 경력 리포트 · 질문 | [`ITV_EXP_PRE_RPT`](#ITV_EXP_PRE_RPT) | 경력 사전 리포트 | 18 | PRE_RPT_ID | 0 | 3 |
| 경력 리포트 · 질문 | [`ITV_EXP_PRE_RPT_ATCH`](#ITV_EXP_PRE_RPT_ATCH) | 경력 사전 리포트 첨부파일 | 10 | PRE_RPT_ID, ATCH_ID | 2 | 0 |
| 경력 면접 일정 · 면접 방 · 면접 후 | [`ITV_EXP_QST_ASK`](#ITV_EXP_QST_ASK) | 경력 물었음 표시 | 10 | ASK_MARK_ID | 2 | 0 |
| 경력 리포트 · 질문 | [`ITV_EXP_QST_DTL`](#ITV_EXP_QST_DTL) | 경력 면접 질문 | 20 | QST_ID | 5 | 7 |
| 경력 리포트 · 질문 | [`ITV_EXP_QST_MST`](#ITV_EXP_QST_MST) | 경력 질문 묶음 | 25 | QST_SET_ID | 6 | 3 |
| 경력 리포트 · 질문 | [`ITV_EXP_TYPE_RPT`](#ITV_EXP_TYPE_RPT) | 경력 면접 종류별 리포트 | 22 | TYPE_RPT_ID | 2 | 1 |
| 에이전트 · 질문 설정 · 페르소나 | [`ITV_FLW_SET`](#ITV_FLW_SET) | 꼬리 질문 추천 설정 | 9 | AGENT_ID | 1 | 0 |
| 공통 · 시스템 | [`ITV_GEN_REQ`](#ITV_GEN_REQ) | 생성 요청 | 21 | GEN_REQ_ID | 1 | 0 |
| 신입 채용 시즌 · 지원자 · 일정 · JD | [`ITV_NEW_APLCNT_ACT`](#ITV_NEW_APLCNT_ACT) | 신입 대내외활동 | 15 | RECRT_ID, APLCNT_NO, SEQ | 1 | 0 |
| 신입 채용 시즌 · 지원자 · 일정 · JD | [`ITV_NEW_APLCNT_AWD`](#ITV_NEW_APLCNT_AWD) | 신입 수상경력 | 13 | RECRT_ID, APLCNT_NO, SEQ | 1 | 0 |
| 신입 채용 시즌 · 지원자 · 일정 · JD | [`ITV_NEW_APLCNT_CARR`](#ITV_NEW_APLCNT_CARR) | 신입 경력사항 | 18 | RECRT_ID, APLCNT_NO, SEQ | 1 | 0 |
| 신입 채용 시즌 · 지원자 · 일정 · JD | [`ITV_NEW_APLCNT_CERT`](#ITV_NEW_APLCNT_CERT) | 신입 어학및자격사항 | 16 | RECRT_ID, APLCNT_NO, SEQ | 1 | 0 |
| 신입 채용 시즌 · 지원자 · 일정 · JD | [`ITV_NEW_APLCNT_CRS`](#ITV_NEW_APLCNT_CRS) | 신입 입력과목 | 19 | RECRT_ID, APLCNT_NO, SEQ | 1 | 0 |
| 신입 채용 시즌 · 지원자 · 일정 · JD | [`ITV_NEW_APLCNT_EDU`](#ITV_NEW_APLCNT_EDU) | 신입 학력사항 | 27 | RECRT_ID, APLCNT_NO, SEQ | 1 | 0 |
| 신입 채용 시즌 · 지원자 · 일정 · JD | [`ITV_NEW_APLCNT_ESSAY`](#ITV_NEW_APLCNT_ESSAY) | 신입 에세이 | 15 | RECRT_ID, APLCNT_NO | 1 | 0 |
| 신입 채용 시즌 · 지원자 · 일정 · JD | [`ITV_NEW_APLCNT_INFO`](#ITV_NEW_APLCNT_INFO) | 신입 기본사항 | 66 | RECRT_ID, APLCNT_NO | 1 | 0 |
| 신입 채용 시즌 · 지원자 · 일정 · JD | [`ITV_NEW_APLCNT_MST`](#ITV_NEW_APLCNT_MST) | 신입 지원자 | 18 | RECRT_ID, APLCNT_NO | 1 | 0 |
| 신입 채용 시즌 · 지원자 · 일정 · JD | [`ITV_NEW_APLCNT_SCHD`](#ITV_NEW_APLCNT_SCHD) | 신입 지원자 일정 | 14 | RECRT_ID, INTV_TYPE_CD, APLCNT_NO | 1 | 0 |
| 신입 채용 시즌 · 지원자 · 일정 · JD | [`ITV_NEW_INTVR_GRP`](#ITV_NEW_INTVR_GRP) | 평가위원조 | 9 | RECRT_ID, INTV_TYPE_CD, GRP_CD | 1 | 0 |
| 신입 채용 시즌 · 지원자 · 일정 · JD | [`ITV_NEW_INTVR_SCHD`](#ITV_NEW_INTVR_SCHD) | 신입 면접위원 일정 | 11 | RECRT_ID, INTV_TYPE_CD, GRP_CD, USR_ID | 1 | 0 |
| 신입 채용 시즌 · 지원자 · 일정 · JD | [`ITV_NEW_JD_MST`](#ITV_NEW_JD_MST) | 신입 JD | 13 | JD_ID | 0 | 0 |
| 신입 리포트 · 질문 | [`ITV_NEW_PRE_RPT`](#ITV_NEW_PRE_RPT) | 신입 사전 리포트 | 20 | PRE_RPT_ID | 1 | 2 |
| 신입 리포트 · 질문 | [`ITV_NEW_QST_ASK`](#ITV_NEW_QST_ASK) | 신입 물었음 표시 | 7 | QST_ID, USR_ID | 1 | 0 |
| 신입 리포트 · 질문 | [`ITV_NEW_QST_DTL`](#ITV_NEW_QST_DTL) | 신입 면접 질문 | 20 | QST_ID | 5 | 4 |
| 신입 리포트 · 질문 | [`ITV_NEW_QST_MST`](#ITV_NEW_QST_MST) | 신입 질문 묶음 | 27 | QST_SET_ID | 7 | 3 |
| 신입 채용 시즌 · 지원자 · 일정 · JD | [`ITV_NEW_RECRT_MST`](#ITV_NEW_RECRT_MST) | 채용 시즌 | 10 | RECRT_ID | 0 | 16 |
| 신입 리포트 · 질문 | [`ITV_NEW_TYPE_RPT`](#ITV_NEW_TYPE_RPT) | 신입 면접 종류별 리포트 | 24 | TYPE_RPT_ID | 3 | 1 |
| 공통 · 시스템 | [`ITV_PERM_ASGN`](#ITV_PERM_ASGN) | 권한 연결 | 12 | PERM_ASGN_ID | 1 | 0 |
| 공통 · 시스템 | [`ITV_PERM_MST`](#ITV_PERM_MST) | 권한 | 10 | PERM_CD | 0 | 1 |
| 에이전트 · 질문 설정 · 페르소나 | [`ITV_PERSONA_MST`](#ITV_PERSONA_MST) | 페르소나 | 14 | PERSONA_ID | 0 | 2 |
| 에이전트 · 질문 설정 · 페르소나 | [`ITV_PROMPT_MST`](#ITV_PROMPT_MST) | 프롬프트 | 12 | PROMPT_ID | 0 | 0 |
| 에이전트 · 질문 설정 · 페르소나 | [`ITV_QST_GEN_SET`](#ITV_QST_GEN_SET) | 질문 준비 설정 | 9 | AGENT_ID | 1 | 1 |
| 에이전트 · 질문 설정 · 페르소나 | [`ITV_QST_TYPE`](#ITV_QST_TYPE) | 질문 유형 | 22 | QST_TYPE_ID | 1 | 2 |
| 에이전트 · 질문 설정 · 페르소나 | [`ITV_RPT_ITM`](#ITV_RPT_ITM) | 리포트 항목 | 10 | RPT_ITM_ID | 1 | 0 |
| 에이전트 · 질문 설정 · 페르소나 | [`ITV_RPT_SET`](#ITV_RPT_SET) | 리포트 작성 설정 | 11 | AGENT_ID | 1 | 1 |

## 5. 테이블 명세

### 5.1 공통 · 시스템

<a id="ITV_GEN_REQ"></a>

#### `ITV_GEN_REQ`

**생성 요청** · 사전 리포트 · 질문 만들기의 요청 하나가 한 줄(2026-12-29). 어느 길로 들어온 요청이든 이 표에 서고, 서버가 급한 정도 · 시작 일시 순으로 한 줄씩 꺼내 Agent 를 부른다. 신입 · 경력이 같이 쓴다. 끝난 줄도 남긴다(무엇이 언제 돌았는지의 기록)

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `GEN_REQ_ID` | 생성 요청 ID | VARCHAR2(20 CHAR) | N | PK | GRQ + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리. 예 GRQ2026122900000001. 공용 시퀀스 ITV_CMN_SEQ |
| 2 | `RECRT_ID` | 채용 시즌 ID | VARCHAR2(20 CHAR) | Y | 참조 | 신입만 → ITV_NEW_RECRT_MST.RECRT_ID. 경력은 NULL |
| 3 | `APLCNT_NO` | 지원자 번호 | VARCHAR2(20 CHAR) | N |  | 신입은 접수번호(→ ITV_NEW_APLCNT_MST.APLCNT_NO), 경력은 지원자 ID(→ ITV_EXP_APLCNT_MST.APLCNT_NO) |
| 4 | `TRACK` | 구분 | VARCHAR2(20 CHAR) | N |  | NEW_GRAD(신입) · EXPERIENCED(경력) |
| 5 | `REQ_TYPE` | 요청 구분 | VARCHAR2(20 CHAR) | N |  | APPLICANT(지원자 한 명: 차례가 오면 그때 만들 것을 다시 보고 아래 조각 줄로 펼친다) · REPORT(사전 리포트의 공통 부분) · KIND(면접 종류별 리포트) · SET(질문 묶음) · SELECTED(고른 질문만 다시 만들기) |
| 6 | `INTV_TYPE_CD` | 면접 종류 코드 | VARCHAR2(30 CHAR) | Y |  | 지원자 줄에서 그 면접 종류만 만들 때(예 JOB · PERSONALITY). 모든 면접 종류면 NULL. 조각 줄은 NULL |
| 7 | `TRGT_ID` | 대상 ID | VARCHAR2(20 CHAR) | Y |  | 조각 줄이 만드는 결과 줄의 ID(사전 리포트 · 면접 종류별 리포트 · 질문 묶음 표의 기본 키. 구분 · 요청 구분으로 어느 표인지 안다). 지원자 줄은 NULL |
| 8 | `PRIO` | 우선순위 | NUMBER(2) | N |  | 작을수록 먼저 돈다. 1 = 사람이 한 명을 눌렀다(기술면접이 끝나 만드는 HR면접 것 포함) · 2 = 사람이 여러 명을 한꺼번에 눌렀다 · 예약 · 3 = 서버가 스스로 만든다. 넣을 때 3(기본값) |
| 9 | `REQ_CAUSE` | 요청 원인 | VARCHAR2(30 CHAR) | N |  | 들어온 길. 조각 줄: MANUAL(한 명을 누름) · BULK(여러 명을 누름) · AUTO(서버가 스스로) · PREVIOUS_INTERVIEW(기술면접이 끝남), 또는 낳은 지원자 줄의 값. 지원자 줄: NIGHT(신입 저녁 자동 생성) · RESERVED(모두 다시 만들기: 지금 · 예약) · FILL(사전 리포트가 없는 지원자 모두 만들기) · IMPORT(경력 가져오기 뒤) · ATTACHMENT(경력 첨부파일이 끝난 뒤) |
| 10 | `REQ_GRP_ID` | 요청 그룹 ID | VARCHAR2(20 CHAR) | Y |  | 이 줄을 낳은 맨 처음 줄의 생성 요청 ID(지원자 줄을 펼쳐 생긴 조각, 조각을 돌리다 생긴 조각). 스스로 맨 처음이면 NULL → ITV_GEN_REQ.GEN_REQ_ID |
| 11 | `STRT_DT` | 시작 일시 | TIMESTAMP | N |  | 이때부터 돌 수 있다. 바로 돌 것은 넣은 때, 예약은 예약한 시각, 서버가 스스로 만드는 지원자 줄은 자동 생성 시간대의 시작(기본 21:00). 다시 시도를 기다리는 줄은 다음에 시도할 때 |
| 12 | `REQ_STAT` | 요청 상태 | VARCHAR2(20 CHAR) | N |  | PENDING(차례를 기다림) · RUNNING(돌리는 중) · RETRY(다시 시도를 기다림) · SUCCEEDED(됨) · FAILED(끝내 실패) · SKIPPED(만들 것이 없어 건너뜀 · 취소). 넣을 때 PENDING(기본값) |
| 13 | `ATMPT_CNT` | 시도 횟수 | NUMBER(3) | N |  | 서버가 이 줄을 가져간 횟수. 넣을 때 0(기본값) |
| 14 | `LAST_ATMPT_DT` | 마지막 시도 일시 | TIMESTAMP | Y |  | 가져간 때. 돌리는 동안 서버가 주기적으로 새로 적는다(오래 그대로면 서버가 멈춘 것으로 보고 실패로 돌린다). 가져간 적이 없으면 NULL |
| 15 | `FAIL_RSN` | 실패 사유 | VARCHAR2(1000 CHAR) | Y |  | 다시 시도를 기다리거나 실패 · 건너뜀으로 끝난 까닭. 없으면 NULL |
| 16 | `END_DT` | 종료 일시 | TIMESTAMP | Y |  | 됨 · 실패 · 건너뜀으로 끝난 때. 아직 안 끝났으면 NULL |
| 17 | `REG_ID` | 등록아이디 | VARCHAR2(75 CHAR) | N |  | 요청한 사람의 녹스아이디. 서버가 스스로 넣은 줄은 SYSTEM |
| 18 | `REG_DT` | 등록일 | TIMESTAMP | N |  | 줄을 넣은 때(요청한 때) |
| 19 | `UPD_ID` | 수정아이디 | VARCHAR2(75 CHAR) | N |  | 마지막으로 고친 사람(취소한 관리자의 녹스아이디). 서버가 상태를 바꾸면 SYSTEM. 처음 넣을 때는 등록아이디와 같다 |
| 20 | `UPD_DT` | 수정일 | TIMESTAMP | N |  | 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |
| 21 | `DEL_YN` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지금은 지우지 않아 늘 N 이다(공통 칸이라 둔다) |

- 기본 키 `PK_ITV_GEN_REQ`: (`GEN_REQ_ID`)
- 참조(제약 없음): (RECRT_ID) → `ITV_NEW_RECRT_MST`(RECRT_ID)
- 인덱스 `IX_ITV_GEN_REQ_01`: (REQ_STAT, STRT_DT)
- 인덱스 `IX_ITV_GEN_REQ_02`: (TRGT_ID)
- 인덱스 `IX_ITV_GEN_REQ_03`: (TRACK, APLCNT_NO)
- CHECK `CK_ITV_GEN_REQ_01`: `(DEL_YN IN ('Y', 'N'))`
- CHECK `CK_ITV_GEN_REQ_02`: `(REGEXP_LIKE(GEN_REQ_ID, '^GRQ[0-9]{16}$'))`
- CHECK `CK_ITV_GEN_REQ_03`: `(TRACK IN ('NEW_GRAD', 'EXPERIENCED'))`
- CHECK `CK_ITV_GEN_REQ_04`: `(REQ_TYPE IN ('APPLICANT', 'REPORT', 'KIND', 'SET', 'SELECTED'))`
- CHECK `CK_ITV_GEN_REQ_05`: `(REQ_STAT IN ('PENDING', 'RUNNING', 'RETRY', 'SUCCEEDED', 'FAILED', 'SKIPPED'))`
- CHECK `CK_ITV_GEN_REQ_06`: `(PRIO BETWEEN 1 AND 3)`
- CHECK `CK_ITV_GEN_REQ_07`: `((REQ_TYPE = 'APPLICANT' AND TRGT_ID IS NULL) OR (REQ_TYPE <> 'APPLICANT' AND TRGT_ID IS NOT NULL))`

<a id="ITV_PERM_ASGN"></a>

#### `ITV_PERM_ASGN`

**권한 연결** · 사람 또는 부서에 권한을 준 것 하나가 한 줄. 거두거나 만료되면 줄을 실제로 지운다

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `PERM_ASGN_ID` | 권한 연결 ID | VARCHAR2(20 CHAR) | N | PK | PMA + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리. 예 PMA2026120500000001. 공용 시퀀스 ITV_CMN_SEQ |
| 2 | `PERM_CD` | 권한 코드 | VARCHAR2(30 CHAR) | N | 참조 | 준 권한 → ITV_PERM_MST.PERM_CD |
| 3 | `USR_ID` | 녹스아이디 | VARCHAR2(75 CHAR) | Y |  | 받은 사람의 녹스아이디 → 사내 USERS.KNOX_ID(외래 키 없음). 개인에게 줄 때만 |
| 4 | `DEPT_CD` | 부서 코드 | VARCHAR2(120 CHAR) | Y |  | 받은 부서의 코드 → 사내 DEPARTMENT.DEPT_CODE(외래 키 없음). 부서에 줄 때만 |
| 5 | `GRANT_SRC` | 받은 곳 | VARCHAR2(30 CHAR) | N |  | MANUAL(관리자가 줌) · NEW_GRAD_SCHEDULE(신입 일정) · EXPERIENCED_SCHEDULE(경력 일정) |
| 6 | `STRT_DT` | 시작 일시 | TIMESTAMP | N |  | 쓰기 시작하는 때 |
| 7 | `END_DT` | 종료 일시 | TIMESTAMP | Y |  | 이때부터 못 쓴다(이 시각은 포함하지 않음). 만료일이 12/18이면 12/19 00:00:00. NULL = 기한 없음 |
| 8 | `REG_ID` | 등록아이디 | VARCHAR2(75 CHAR) | N |  | 넣은 관리자의 녹스아이디. 설치할 때 · 일정으로 넣은 줄은 SYSTEM |
| 9 | `REG_DT` | 등록일 | TIMESTAMP | N |  |  |
| 10 | `UPD_ID` | 수정아이디 | VARCHAR2(75 CHAR) | N |  | 처음 넣을 때는 등록아이디와 같다 |
| 11 | `UPD_DT` | 수정일 | TIMESTAMP | N |  | 처음 넣을 때는 등록일과 같다 |
| 12 | `DEL_YN` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | 늘 N(거두기 · 만료는 줄을 실제로 지운다. 공통 칸이라 둔다) |

- 기본 키 `PK_ITV_PERM_ASGN`: (`PERM_ASGN_ID`)
- 참조(제약 없음): (PERM_CD) → `ITV_PERM_MST`(PERM_CD)
- 인덱스 `IX_ITV_PERM_ASGN_01`: (USR_ID)
- 인덱스 `IX_ITV_PERM_ASGN_02`: (DEPT_CD)
- CHECK `CK_ITV_PERM_ASGN_01`: `(DEL_YN IN ('Y', 'N'))`
- CHECK `CK_ITV_PERM_ASGN_02`: `(REGEXP_LIKE(PERM_ASGN_ID, '^PMA[0-9]{16}$'))`
- CHECK `CK_ITV_PERM_ASGN_03`: `((USR_ID IS NOT NULL AND DEPT_CD IS NULL) OR (USR_ID IS NULL AND DEPT_CD IS NOT NULL))`
- CHECK `CK_ITV_PERM_ASGN_04`: `(DEPT_CD IS NULL OR GRANT_SRC = 'MANUAL')`
- CHECK `CK_ITV_PERM_ASGN_05`: `(GRANT_SRC IN ('MANUAL', 'NEW_GRAD_SCHEDULE', 'EXPERIENCED_SCHEDULE'))`
- CHECK `CK_ITV_PERM_ASGN_06`: `(END_DT IS NULL OR END_DT > STRT_DT)`

<a id="ITV_PERM_MST"></a>

#### `ITV_PERM_MST`

**권한** · 권한 하나가 한 줄(ADMIN · INTERVIEWER 두 줄). 서버가 뜰 때 넣는다

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `PERM_CD` | 권한 코드 | VARCHAR2(30 CHAR) | N | PK | 기본 키. 프로그램이 이 값으로 권한을 판단한다(ADMIN · INTERVIEWER) |
| 2 | `USE_YN` | 사용 여부 | VARCHAR2(1 CHAR) | N |  | 서버가 뜰 때 넣기만 하고 지금은 읽는 곳이 없다 |
| 3 | `PERM_NM` | 권한 이름 | VARCHAR2(100 CHAR) | N |  | 서버가 뜰 때 넣기만 하고 지금은 읽는 곳이 없다 |
| 4 | `DSCR` | 설명 | VARCHAR2(1000 CHAR) | Y |  | 이 권한으로 할 수 있는 일. 서버가 뜰 때 넣기만 하고 지금은 읽는 곳이 없다 |
| 5 | `SORT_SEQ` | 보이는 순서 | NUMBER(10,0) | N |  | 서버가 뜰 때 넣기만 하고 지금은 읽는 곳이 없다 |
| 6 | `REG_ID` | 등록아이디 | VARCHAR2(75 CHAR) | N |  | 늘 SYSTEM(서버가 뜰 때 넣는다) |
| 7 | `REG_DT` | 등록일 | TIMESTAMP | N |  |  |
| 8 | `UPD_ID` | 수정아이디 | VARCHAR2(75 CHAR) | N |  | 처음 넣을 때는 등록아이디와 같다 |
| 9 | `UPD_DT` | 수정일 | TIMESTAMP | N |  | 처음 넣을 때는 등록일과 같다 |
| 10 | `DEL_YN` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값) |

- 기본 키 `PK_ITV_PERM_MST`: (`PERM_CD`)
- CHECK `CK_ITV_PERM_MST_01`: `(DEL_YN IN ('Y', 'N'))`
- CHECK `CK_ITV_PERM_MST_02`: `(USE_YN IN ('Y', 'N'))`
- CHECK `CK_ITV_PERM_MST_03`: `(SORT_SEQ >= 1)`

### 5.2 에이전트 · 질문 설정 · 페르소나

<a id="ITV_AGENT_MST"></a>

#### `ITV_AGENT_MST`

**에이전트** · 구분(신입 · 경력) × 지원자 유형 × 면접 종류 하나가 한 줄. 질문 준비 · 꼬리 질문 추천 · 리포트 작성 설정의 주인이다

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `AGENT_ID` | 에이전트 ID | VARCHAR2(20 CHAR) | N | PK | AGT + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리. 예 AGT2026120400000001. 공용 시퀀스 ITV_CMN_SEQ |
| 2 | `TRACK` | 구분 | VARCHAR2(20 CHAR) | N |  | NEW_GRAD(신입) · EXPERIENCED(경력) |
| 3 | `APLCNT_TYPE` | 유형 코드 | VARCHAR2(30 CHAR) | N |  | 서버 enum ApplicantType 의 이름만 넣는다(DB의 CHECK · 외래 키는 두지 않고 서버가 확인한다. 구분은 그 유형의 구분과 같아야 한다). 신입 OPEN · INTERN · SCHOLARSHIP, 경력 PHD · CAREER · CAREER_PHD · CAREER_MASTER |
| 4 | `INTV_TYPE_CD` | 면접 종류 코드 | VARCHAR2(30 CHAR) | N |  | 처음 두 면접 종류는 신입 PERSONALITY(임원면접) · JOB(기술면접), 경력 HR(HR면접) · TECH(기술면접)(2026-12-24 경력 코드를 따로 정함). 경력은 관리자가 채용 시스템의 면접 종류 코드를 적는다(영문 대문자 · 숫자 · _ · -, 30자). 신입은 시스템이 KIND_ + 에이전트 ID 의 숫자 16자리로 붙인다 |
| 5 | `INTV_TYPE_NM` | 면접 종류 이름 | VARCHAR2(100 CHAR) | N |  | 예 신입 임원면접, 경력 HR면접. 화면은 20자까지 받는다 |
| 6 | `USE_YN` | 사용 여부 | VARCHAR2(1 CHAR) | N |  | N 이면 새 질문을 만들지 않는다(이미 만든 질문은 계속 보인다). 새로 더하면 N. 경력은 면접 방 · AI 리포트도 막는다 |
| 7 | `AI_USE_YN` | 면접 AI 사용 여부 | VARCHAR2(1 CHAR) | N |  | Y 면 면접 방에서 녹음을 글로 받고 실시간 꼬리 질문을 추천하고 면접 뒤 AI 리포트를 만든다. 신입은 면접 방이 없어 늘 N(서버가 막는다. 2026-12-15) |
| 8 | `REG_ID` | 등록아이디 | VARCHAR2(75 CHAR) | N |  | 넣은 관리자의 녹스아이디. 설치할 때 넣은 처음 값은 SYSTEM |
| 9 | `REG_DT` | 등록일 | TIMESTAMP | N |  | 넣은 때 |
| 10 | `UPD_ID` | 수정아이디 | VARCHAR2(75 CHAR) | N |  | 마지막으로 고친 관리자의 녹스아이디. 처음 넣을 때는 등록아이디와 같다 |
| 11 | `UPD_DT` | 수정일 | TIMESTAMP | N |  | 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |
| 12 | `DEL_YN` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다 |

- 기본 키 `PK_ITV_AGENT_MST`: (`AGENT_ID`)
- 인덱스 `IX_ITV_AGENT_MST_01`: (APLCNT_TYPE)
- CHECK `CK_ITV_AGENT_MST_01`: `(DEL_YN IN ('Y', 'N'))`
- CHECK `CK_ITV_AGENT_MST_02`: `(REGEXP_LIKE(AGENT_ID, '^AGT[0-9]{16}$'))`
- CHECK `CK_ITV_AGENT_MST_03`: `(TRACK IN ('NEW_GRAD', 'EXPERIENCED'))`
- CHECK `CK_ITV_AGENT_MST_04`: `(REGEXP_LIKE(INTV_TYPE_CD, '^[A-Z0-9_-]{1,30}$'))`
- CHECK `CK_ITV_AGENT_MST_05`: `(AI_USE_YN IN ('Y', 'N'))`
- CHECK `CK_ITV_AGENT_MST_06`: `(USE_YN IN ('Y', 'N'))`

<a id="ITV_FLW_SET"></a>

#### `ITV_FLW_SET`

**꼬리 질문 추천 설정** · 에이전트마다 한 줄. 면접 중 실시간 추천의 개수 · 지침

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `AGENT_ID` | 에이전트 ID | VARCHAR2(20 CHAR) | N | PK, 참조 | 기본 키. 어느 에이전트의 설정인가(1 : 1) → ITV_AGENT_MST.AGENT_ID |
| 2 | `GEN_GUIDE` | 꼬리 질문 생성 지침 | CLOB | N |  | AI에게 주는 지침 |
| 3 | `RCMD_CNT` | 추천 꼬리 질문 수 | NUMBER(1) | N |  | 1~3 |
| 4 | `BAN_QST` | 금지 질문 | VARCHAR2(1000 CHAR) | Y |  | 면접 중 |
| 5 | `REG_ID` | 등록아이디 | VARCHAR2(75 CHAR) | N |  | 넣은 관리자의 녹스아이디. 설치할 때 넣은 처음 값은 SYSTEM |
| 6 | `REG_DT` | 등록일 | TIMESTAMP | N |  | 넣은 때 |
| 7 | `UPD_ID` | 수정아이디 | VARCHAR2(75 CHAR) | N |  | 마지막으로 고친 관리자의 녹스아이디. 처음 넣을 때는 등록아이디와 같다 |
| 8 | `UPD_DT` | 수정일 | TIMESTAMP | N |  | 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |
| 9 | `DEL_YN` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다 |

- 기본 키 `PK_ITV_FLW_SET`: (`AGENT_ID`)
- 참조(제약 없음): (AGENT_ID) → `ITV_AGENT_MST`(AGENT_ID)
- CHECK `CK_ITV_FLW_SET_01`: `(DEL_YN IN ('Y', 'N'))`
- CHECK `CK_ITV_FLW_SET_02`: `(RCMD_CNT BETWEEN 1 AND 3)`

<a id="ITV_PERSONA_MST"></a>

#### `ITV_PERSONA_MST`

**페르소나** · 면접 페르소나 하나가 한 줄(말투 · 질문 길이 · 지침). 질문의 페르소나 묶음을 만들 때 쓴다

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `PERSONA_ID` | 페르소나 ID | VARCHAR2(20 CHAR) | N | PK | PSN + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리(앞을 0으로 채움). 예 PSN2026120400000001. 공용 시퀀스 ITV_CMN_SEQ 를 쓴다(sequences.md) |
| 2 | `USE_YN` | 사용 여부 | VARCHAR2(1 CHAR) | N |  | N 이면 칩에 보이지 않고 페르소나 묶음을 만들지 않는다. Y 인 것은 다섯까지(서버가 검사. 2026-12-15) |
| 3 | `PERSONA_NM` | 페르소나 이름 | VARCHAR2(100 CHAR) | N |  | 지우지 않은 페르소나끼리 겹치지 않는다. 화면은 20자까지 받는다 |
| 4 | `DSCR` | 설명 | VARCHAR2(1000 CHAR) | N |  | 면접위원이 페르소나를 고를 때 보는 문장. 화면은 120자까지 받는다 |
| 5 | `INTV_STYLE` | 면접 스타일 | VARCHAR2(1000 CHAR) | N |  | AI에게 그대로 주는 지시문("~를 묻고, ~하면 ~를 다시 묻는다") |
| 6 | `QST_LEN` | 질문 길이 | VARCHAR2(10 CHAR) | N |  | SHORT(짧게) · MEDIUM(보통) · LONG(자세히) |
| 7 | `FLW_GUIDE` | 꼬리 질문 가이드 | VARCHAR2(1000 CHAR) | Y |  | 경우별(답변이 모호하면 · 성과가 과해 보이면 · 답변이 충분하면) 여러 줄 |
| 8 | `GUARD_RULE` | 지침 | VARCHAR2(1000 CHAR) | Y |  | 이 페르소나만의 지침(예: 모든 지원자에게 같은 표현으로 묻는다) |
| 9 | `BADGE_TONE` | 이름 배지의 색 | VARCHAR2(30 CHAR) | N |  | NAVY · GREEN · GRAY · TEAL · SKY · VIOLET · PLUM · OLIVE · BROWN · SLATE(서버 enum BadgeColor). 관리자가 페르소나를 더하거나 고칠 때 고른다. 처음 값은 다음 차례 색(persona-db.md 2절 7번) |
| 10 | `REG_ID` | 등록아이디 | VARCHAR2(75 CHAR) | N |  | 만든 관리자의 녹스아이디. 설치할 때 넣은 처음 값은 SYSTEM |
| 11 | `REG_DT` | 등록일 | TIMESTAMP | N |  | 만든 때 |
| 12 | `UPD_ID` | 수정아이디 | VARCHAR2(75 CHAR) | N |  | 마지막으로 고친(끄기 · 지우기 포함) 관리자의 녹스아이디. 처음 넣을 때는 등록아이디와 같다 |
| 13 | `UPD_DT` | 수정일 | TIMESTAMP | N |  | 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |
| 14 | `DEL_YN` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 페르소나, Y = 지운 페르소나. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다 |

- 기본 키 `PK_ITV_PERSONA_MST`: (`PERSONA_ID`)
- CHECK `CK_ITV_PERSONA_MST_01`: `(DEL_YN IN ('Y', 'N'))`
- CHECK `CK_ITV_PERSONA_MST_02`: `(REGEXP_LIKE(PERSONA_ID, '^PSN[0-9]{16}$'))`
- CHECK `CK_ITV_PERSONA_MST_03`: `(QST_LEN IN ('SHORT', 'MEDIUM', 'LONG'))`
- CHECK `CK_ITV_PERSONA_MST_04`: `(USE_YN IN ('Y', 'N'))`
- CHECK `CK_ITV_PERSONA_MST_05`: `(BADGE_TONE IN ('NAVY', 'GREEN', 'GRAY', 'TEAL', 'SKY', 'VIOLET', 'PLUM', 'OLIVE', 'BROWN', 'SLATE'))`

<a id="ITV_PROMPT_MST"></a>

#### `ITV_PROMPT_MST`

**프롬프트** · AI 작업에 보내는 시스템 · 사용자 프롬프트 한 벌이 한 줄. Agent 가 작업 ID 로 읽어 가고(2026-12-24) 맞는 줄이 없으면 Agent 의 파일 프롬프트를 쓴다. 쓰는 화면은 없다

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `PROMPT_ID` | 프롬프트 ID | VARCHAR2(20 CHAR) | N | PK | PMT + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리. 예 PMT2026122300000001. 공용 시퀀스 ITV_CMN_SEQ |
| 2 | `TASK_ID` | 작업 ID | VARCHAR2(50 CHAR) | N |  | 프롬프트를 쓰는 AI 작업의 이름(Agent 가 정한다. 예 key_career, question, evaluation_report) |
| 3 | `APLCNT_TYPE` | 지원자 유형 | VARCHAR2(50 CHAR) | Y |  | Agent 쪽 값이다(NEW_GRAD · EXPERIENCED). 비면 모두에 적용 |
| 4 | `DTL_TYPE` | 상세 구분 | VARCHAR2(50 CHAR) | Y |  | Agent 쪽 값이다(예 OPEN_RECRUIT, CORP_CAREER). 비면 모두에 적용 |
| 5 | `INTV_TYPE` | 면접 종류 | VARCHAR2(50 CHAR) | Y |  | Agent 쪽 값이다(JOB · PERSONALITY. 경력의 TECH · HR 이 아니다). 비면 모두에 적용 |
| 6 | `SYSTEM_PROMPT` | 시스템 프롬프트 | CLOB | Y |  | AI 에 시스템 메시지로 보내는 글 |
| 7 | `USR_PROMPT` | 사용자 프롬프트 | CLOB | Y |  | AI 에 사용자 메시지로 보내는 글 |
| 8 | `REG_ID` | 등록아이디 | VARCHAR2(75 CHAR) | N |  | 넣은 관리자의 녹스아이디. 설치할 때 넣은 처음 값은 SYSTEM |
| 9 | `REG_DT` | 등록일 | TIMESTAMP | N |  | 넣은 때 |
| 10 | `UPD_ID` | 수정아이디 | VARCHAR2(75 CHAR) | N |  | 마지막으로 고친 관리자의 녹스아이디. 처음 넣을 때는 등록아이디와 같다 |
| 11 | `UPD_DT` | 수정일 | TIMESTAMP | N |  | 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |
| 12 | `DEL_YN` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다 |

- 기본 키 `PK_ITV_PROMPT_MST`: (`PROMPT_ID`)
- CHECK `CK_ITV_PROMPT_MST_01`: `(DEL_YN IN ('Y', 'N'))`
- CHECK `CK_ITV_PROMPT_MST_02`: `(REGEXP_LIKE(PROMPT_ID, '^PMT[0-9]{16}$'))`

<a id="ITV_QST_GEN_SET"></a>

#### `ITV_QST_GEN_SET`

**질문 준비 설정** · 에이전트마다 한 줄. 최대 질문 수 · 예상 꼬리 질문 수 · 공통 금지 질문

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `AGENT_ID` | 에이전트 ID | VARCHAR2(20 CHAR) | N | PK, 참조 | 기본 키. 어느 에이전트의 질문 준비인가(1 : 1) → ITV_AGENT_MST.AGENT_ID |
| 2 | `MAX_QST_CNT` | 최대 질문 수 | NUMBER(2) | N |  | 1~10. 처음 5. 신입은 사용 중인 질문 유형마다 만드는 수(2026-12-28), 경력은 면접 종류 하나의 전체 수 |
| 3 | `EXPT_FLW_CNT` | 예상 꼬리 질문 수 | NUMBER(1) | N |  | 0~4. 처음 2 |
| 4 | `BAN_QST` | 금지 질문 | VARCHAR2(1000 CHAR) | Y |  | 공통 금지 질문. 이 에이전트의 모든 질문 유형에 쓴다 |
| 5 | `REG_ID` | 등록아이디 | VARCHAR2(75 CHAR) | N |  | 넣은 관리자의 녹스아이디. 설치할 때 넣은 처음 값은 SYSTEM |
| 6 | `REG_DT` | 등록일 | TIMESTAMP | N |  | 넣은 때 |
| 7 | `UPD_ID` | 수정아이디 | VARCHAR2(75 CHAR) | N |  | 마지막으로 고친 관리자의 녹스아이디. 처음 넣을 때는 등록아이디와 같다 |
| 8 | `UPD_DT` | 수정일 | TIMESTAMP | N |  | 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |
| 9 | `DEL_YN` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다 |

- 기본 키 `PK_ITV_QST_GEN_SET`: (`AGENT_ID`)
- 참조(제약 없음): (AGENT_ID) → `ITV_AGENT_MST`(AGENT_ID)
- CHECK `CK_ITV_QST_GEN_SET_01`: `(DEL_YN IN ('Y', 'N'))`
- CHECK `CK_ITV_QST_GEN_SET_02`: `(MAX_QST_CNT BETWEEN 1 AND 10)`
- CHECK `CK_ITV_QST_GEN_SET_03`: `(EXPT_FLW_CNT BETWEEN 0 AND 4)`

<a id="ITV_QST_TYPE"></a>

#### `ITV_QST_TYPE`

**질문 유형** · 에이전트의 질문 유형 하나가 한 줄(대상 조건 · 생성 기준 · 우선순위). 질문을 만들 때 유형마다 질문이 나온다

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `QST_TYPE_ID` | 질문 유형 ID | VARCHAR2(20 CHAR) | N | PK | QTP + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리. 예 QTP2026120400000001. 공용 시퀀스 ITV_CMN_SEQ |
| 2 | `AGENT_ID` | 에이전트 ID | VARCHAR2(20 CHAR) | N | 참조 | 어느 질문 준비의 질문 유형인가(2026-12-01 사용자 결정: 질문 유형은 질문 준비에 연결) → ITV_QST_GEN_SET.AGENT_ID |
| 3 | `USE_YN` | 사용 여부 | VARCHAR2(1 CHAR) | N |  | N 이면 질문을 만들 때 건너뛴다. 새로 더하면 Y(목업과 같다) |
| 4 | `FILL_ONLY_YN` | 모자랄 때만 | VARCHAR2(1 CHAR) | N |  | Y 면 다른 질문 유형으로 최대 질문 수를 채우지 못할 때만 쓴다 |
| 5 | `SORT_SEQ` | 보이는 순서 | NUMBER(10,0) | N |  | 1부터. 서버가 빈틈없이 다시 매긴다 |
| 6 | `PRIO_RANK` | 순위 | NUMBER(10,0) | N |  | 1부터. 같은 수면 같은 순위 묶음(묶음 안의 차례는 뜻이 없다). SORT_SEQ 순으로 줄지 않고 하나씩만 는다 |
| 7 | `GRP_NM` | 묶음 이름 | VARCHAR2(50 CHAR) | Y |  | 같은 순위의 줄은 같은 값. 묶음이 한 줄이면 비워도 된다. 예 경험 심층형 |
| 8 | `QST_TYPE_NM` | 질문 유형 이름 | VARCHAR2(100 CHAR) | N |  | 지우지 않은 것끼리, 같은 에이전트 안에서 겹치지 않는다 |
| 9 | `DSCR` | 설명 | VARCHAR2(500 CHAR) | N |  | 어떤 지원자에게 맞는 질문인가 |
| 10 | `PURP` | 확인하려는 것 | VARCHAR2(200 CHAR) | Y |  | 신입은 이 글로 지원자마다 확인할 점을 쓴다. 예 개인 역할, 협업 |
| 11 | `GEN_CRIT` | 질문 생성 기준 | CLOB | N |  | "이렇게 물어라" |
| 12 | `TRGT_TYPE` | 질문 대상 | VARCHAR2(10 CHAR) | N |  | RULE(조건에 해당하는 지원자) · ALL(모든 지원자) |
| 13 | `TRGT_RULE` | 대상 조건 | VARCHAR2(1000 CHAR) | Y |  | 「지원자 정보.항목」을 넣은 글 그대로. ALL 이면 NULL |
| 14 | `UNSURE_ACTN` | 애매할 때 처리 | VARCHAR2(10 CHAR) | N |  | SKIP(질문 만들지 않음) · ASK(질문 만들기) |
| 15 | `QST_EXMPL` | 질문 예시 | VARCHAR2(1000 CHAR) | Y |  | 한 줄에 하나 |
| 16 | `FLBK_QST` | 대체 질문 | VARCHAR2(500 CHAR) | Y |  | AI가 질문을 못 만들 때 넣는다 |
| 17 | `BAN_QST` | 금지 질문 | VARCHAR2(1000 CHAR) | Y |  | 이 질문 유형의 금지 질문 |
| 18 | `REG_ID` | 등록아이디 | VARCHAR2(75 CHAR) | N |  | 넣은 관리자의 녹스아이디. 설치할 때 넣은 처음 값은 SYSTEM |
| 19 | `REG_DT` | 등록일 | TIMESTAMP | N |  | 넣은 때 |
| 20 | `UPD_ID` | 수정아이디 | VARCHAR2(75 CHAR) | N |  | 마지막으로 고친 관리자의 녹스아이디. 처음 넣을 때는 등록아이디와 같다 |
| 21 | `UPD_DT` | 수정일 | TIMESTAMP | N |  | 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |
| 22 | `DEL_YN` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다 |

- 기본 키 `PK_ITV_QST_TYPE`: (`QST_TYPE_ID`)
- 참조(제약 없음): (AGENT_ID) → `ITV_QST_GEN_SET`(AGENT_ID)
- 인덱스 `IX_ITV_QST_TYPE_01`: (AGENT_ID, SORT_SEQ)
- CHECK `CK_ITV_QST_TYPE_01`: `(DEL_YN IN ('Y', 'N'))`
- CHECK `CK_ITV_QST_TYPE_02`: `(REGEXP_LIKE(QST_TYPE_ID, '^QTP[0-9]{16}$'))`
- CHECK `CK_ITV_QST_TYPE_03`: `(TRGT_TYPE IN ('RULE', 'ALL'))`
- CHECK `CK_ITV_QST_TYPE_04`: `(UNSURE_ACTN IN ('SKIP', 'ASK'))`
- CHECK `CK_ITV_QST_TYPE_05`: `((TRGT_TYPE = 'RULE' AND TRGT_RULE IS NOT NULL) OR (TRGT_TYPE = 'ALL' AND TRGT_RULE IS NULL))`
- CHECK `CK_ITV_QST_TYPE_06`: `(SORT_SEQ >= 1)`
- CHECK `CK_ITV_QST_TYPE_07`: `(USE_YN IN ('Y', 'N'))`
- CHECK `CK_ITV_QST_TYPE_08`: `(PRIO_RANK >= 1)`
- CHECK `CK_ITV_QST_TYPE_09`: `(FILL_ONLY_YN IN ('Y', 'N'))`

<a id="ITV_RPT_ITM"></a>

#### `ITV_RPT_ITM`

**리포트 항목** · 리포트 작성 설정의 항목 하나가 한 줄. 지금은 저장 · 조회만 한다(나중에 쓸 예정)

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `RPT_ITM_ID` | 리포트 항목 ID | VARCHAR2(20 CHAR) | N | PK | RPI + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리. 예 RPI2026120400000001. 공용 시퀀스 ITV_CMN_SEQ |
| 2 | `AGENT_ID` | 에이전트 ID | VARCHAR2(20 CHAR) | N | 참조 | 어느 리포트 작성의 항목인가 → ITV_RPT_SET.AGENT_ID |
| 3 | `SORT_SEQ` | 보이는 순서 | NUMBER(10,0) | N |  | 리포트에 나오는 순서(1부터) |
| 4 | `ITM_NM` | 리포트 항목 이름 | VARCHAR2(100 CHAR) | N |  | 지우지 않은 것끼리, 같은 에이전트 안에서 겹치지 않는다. 지금은 관리자 화면에서 저장 · 조회만 한다(AI 리포트 요청에 싣지 않는다. 나중에 쓸 예정) |
| 5 | `DSCR` | 기준 | VARCHAR2(500 CHAR) | Y |  | 무엇을 보는 항목인가(화면 "기준") |
| 6 | `REG_ID` | 등록아이디 | VARCHAR2(75 CHAR) | N |  | 넣은 관리자의 녹스아이디. 설치할 때 넣은 처음 값은 SYSTEM |
| 7 | `REG_DT` | 등록일 | TIMESTAMP | N |  | 넣은 때 |
| 8 | `UPD_ID` | 수정아이디 | VARCHAR2(75 CHAR) | N |  | 마지막으로 고친 관리자의 녹스아이디. 처음 넣을 때는 등록아이디와 같다 |
| 9 | `UPD_DT` | 수정일 | TIMESTAMP | N |  | 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |
| 10 | `DEL_YN` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다 |

- 기본 키 `PK_ITV_RPT_ITM`: (`RPT_ITM_ID`)
- 참조(제약 없음): (AGENT_ID) → `ITV_RPT_SET`(AGENT_ID)
- 인덱스 `IX_ITV_RPT_ITM_01`: (AGENT_ID, SORT_SEQ)
- CHECK `CK_ITV_RPT_ITM_01`: `(DEL_YN IN ('Y', 'N'))`
- CHECK `CK_ITV_RPT_ITM_02`: `(REGEXP_LIKE(RPT_ITM_ID, '^RPI[0-9]{16}$'))`
- CHECK `CK_ITV_RPT_ITM_03`: `(SORT_SEQ >= 1)`

<a id="ITV_RPT_SET"></a>

#### `ITV_RPT_SET`

**리포트 작성 설정** · 에이전트마다 한 줄. 지금은 관리자 화면에서 저장 · 조회만 한다(나중에 쓸 예정)

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `AGENT_ID` | 에이전트 ID | VARCHAR2(20 CHAR) | N | PK, 참조 | 기본 키. 어느 에이전트의 설정인가(1 : 1) → ITV_AGENT_MST.AGENT_ID |
| 2 | `GOOD_INCL_YN` | 잘 드러남 넣기 | VARCHAR2(1 CHAR) | N |  | 리포트 항목마다 "잘 드러남"을 쓰는가(API include.good) |
| 3 | `WEAK_INCL_YN` | 미흡 넣기 | VARCHAR2(1 CHAR) | N |  | 리포트 항목마다 "미흡"을 쓰는가(API include.bad) |
| 4 | `UNKN_INCL_YN` | 확인 안 됨 넣기 | VARCHAR2(1 CHAR) | N |  | 리포트 항목마다 "확인 안 됨"을 쓰는가(API include.unknown) |
| 5 | `QUOTE_INCL_YN` | 인용 넣기 | VARCHAR2(1 CHAR) | N |  | 리포트 항목마다 근거가 된 답변을 인용하는가(API include.quote) |
| 6 | `WRT_GUIDE` | 리포트 작성 지침 | CLOB | N |  | 지금은 관리자 화면에서 저장 · 조회만 한다(AI 리포트 요청에 싣지 않는다. 나중에 쓸 예정) |
| 7 | `REG_ID` | 등록아이디 | VARCHAR2(75 CHAR) | N |  | 넣은 관리자의 녹스아이디. 설치할 때 넣은 처음 값은 SYSTEM |
| 8 | `REG_DT` | 등록일 | TIMESTAMP | N |  | 넣은 때 |
| 9 | `UPD_ID` | 수정아이디 | VARCHAR2(75 CHAR) | N |  | 마지막으로 고친 관리자의 녹스아이디. 처음 넣을 때는 등록아이디와 같다 |
| 10 | `UPD_DT` | 수정일 | TIMESTAMP | N |  | 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |
| 11 | `DEL_YN` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다 |

- 기본 키 `PK_ITV_RPT_SET`: (`AGENT_ID`)
- 참조(제약 없음): (AGENT_ID) → `ITV_AGENT_MST`(AGENT_ID)
- CHECK `CK_ITV_RPT_SET_01`: `(DEL_YN IN ('Y', 'N'))`
- CHECK `CK_ITV_RPT_SET_02`: `(GOOD_INCL_YN IN ('Y', 'N'))`
- CHECK `CK_ITV_RPT_SET_03`: `(WEAK_INCL_YN IN ('Y', 'N'))`
- CHECK `CK_ITV_RPT_SET_04`: `(UNKN_INCL_YN IN ('Y', 'N'))`
- CHECK `CK_ITV_RPT_SET_05`: `(QUOTE_INCL_YN IN ('Y', 'N'))`
- CHECK `CK_ITV_RPT_SET_06`: `(GOOD_INCL_YN = 'Y' OR WEAK_INCL_YN = 'Y' OR UNKN_INCL_YN = 'Y' OR QUOTE_INCL_YN = 'Y')`

### 5.3 신입 채용 시즌 · 지원자 · 일정 · JD

<a id="ITV_NEW_APLCNT_ACT"></a>

#### `ITV_NEW_APLCNT_ACT`

**신입 대내외활동** · 지원자당 여러 줄

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `RECRT_ID` | 채용 시즌 ID | VARCHAR2(20 CHAR) | N | PK, 참조 | → ITV_NEW_RECRT_MST.RECRT_ID |
| 2 | `APLCNT_NO` | 접수번호 | VARCHAR2(20 CHAR) | N | PK |  |
| 3 | `SEQ` | 순번 | NUMBER(10,0) | N | PK | 파일의 "순서"(수상 · 활동은 "입력순서", 경력은 "경력입력순서") 값. 비었거나 그 지원자 안에서 겹치면 서버가 다음 번호를 매긴다 |
| 4 | `CTGR_CD` | 구분코드 | VARCHAR2(20 CHAR) | Y |  | 파일의 GBNCD 열. 구분의 코드로 본다(확인 필요). 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다) |
| 5 | `CTGR` | 구분 | VARCHAR2(20 CHAR) | Y |  |  |
| 6 | `ACT_TYPE` | 활동구분 | VARCHAR2(30 CHAR) | Y |  |  |
| 7 | `STRT_YYYYMM` | 시작년월 | VARCHAR2(6 CHAR) | Y |  | 'YYYYMM' |
| 8 | `END_YYYYMM` | 종료년월 | VARCHAR2(6 CHAR) | Y |  | 'YYYYMM' |
| 9 | `ACT_NM` | 활동명 | VARCHAR2(200 CHAR) | Y |  |  |
| 10 | `ACT_DTL` | 활동상세설명 | CLOB | Y |  |  |
| 11 | `REG_ID` | 등록아이디 | VARCHAR2(75 CHAR) | N |  | 이 줄을 올린 관리자의 녹스아이디. 다시 올리면 지우고 새로 넣으므로 바뀐다(면접일이 지난 지원자의 줄은 그대로 둔다). 견본은 SYSTEM |
| 12 | `REG_DT` | 등록일 | TIMESTAMP | N |  | 이 줄을 올린 때. 다시 올리면 지우고 새로 넣으므로 바뀐다(면접일이 지난 지원자의 줄은 그대로 둔다) |
| 13 | `UPD_ID` | 수정아이디 | VARCHAR2(75 CHAR) | N |  | 지금은 늘 등록아이디와 같다(줄을 고치지 않고 지우고 새로 넣는다) |
| 14 | `UPD_DT` | 수정일 | TIMESTAMP | N |  | 지금은 늘 등록일과 같다 |
| 15 | `DEL_YN` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지금은 늘 N: 다시 올리면 그 줄을 실제로 지우고 새로 넣는다(2026-12-15) |

- 기본 키 `PK_ITV_NEW_APLCNT_ACT`: (`RECRT_ID`, `APLCNT_NO`, `SEQ`)
- 참조(제약 없음): (RECRT_ID) → `ITV_NEW_RECRT_MST`(RECRT_ID)
- 인덱스 `IX_ITV_NEW_APLCNT_ACT_01`: (RECRT_ID, REG_DT)
- CHECK `CK_ITV_NEW_APLCNT_ACT_01`: `(DEL_YN IN ('Y', 'N'))`

<a id="ITV_NEW_APLCNT_AWD"></a>

#### `ITV_NEW_APLCNT_AWD`

**신입 수상경력** · 지원자당 여러 줄

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `RECRT_ID` | 채용 시즌 ID | VARCHAR2(20 CHAR) | N | PK, 참조 | → ITV_NEW_RECRT_MST.RECRT_ID |
| 2 | `APLCNT_NO` | 접수번호 | VARCHAR2(20 CHAR) | N | PK |  |
| 3 | `SEQ` | 순번 | NUMBER(10,0) | N | PK | 파일의 "순서"(수상 · 활동은 "입력순서", 경력은 "경력입력순서") 값. 비었거나 그 지원자 안에서 겹치면 서버가 다음 번호를 매긴다 |
| 4 | `AWD_TYPE` | 구분 | VARCHAR2(20 CHAR) | Y |  |  |
| 5 | `AWD_YYYYMM` | 수상년월 | VARCHAR2(6 CHAR) | Y |  | 'YYYYMM' |
| 6 | `AWD_NM` | 수상명 | VARCHAR2(200 CHAR) | Y |  |  |
| 7 | `AWD_ORG` | 수상단체 | VARCHAR2(100 CHAR) | Y |  |  |
| 8 | `AWD_DTL` | 수상상세설명 | CLOB | Y |  |  |
| 9 | `REG_ID` | 등록아이디 | VARCHAR2(75 CHAR) | N |  | 이 줄을 올린 관리자의 녹스아이디. 다시 올리면 지우고 새로 넣으므로 바뀐다(면접일이 지난 지원자의 줄은 그대로 둔다). 견본은 SYSTEM |
| 10 | `REG_DT` | 등록일 | TIMESTAMP | N |  | 이 줄을 올린 때. 다시 올리면 지우고 새로 넣으므로 바뀐다(면접일이 지난 지원자의 줄은 그대로 둔다) |
| 11 | `UPD_ID` | 수정아이디 | VARCHAR2(75 CHAR) | N |  | 지금은 늘 등록아이디와 같다(줄을 고치지 않고 지우고 새로 넣는다) |
| 12 | `UPD_DT` | 수정일 | TIMESTAMP | N |  | 지금은 늘 등록일과 같다 |
| 13 | `DEL_YN` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지금은 늘 N: 다시 올리면 그 줄을 실제로 지우고 새로 넣는다(2026-12-15) |

- 기본 키 `PK_ITV_NEW_APLCNT_AWD`: (`RECRT_ID`, `APLCNT_NO`, `SEQ`)
- 참조(제약 없음): (RECRT_ID) → `ITV_NEW_RECRT_MST`(RECRT_ID)
- 인덱스 `IX_ITV_NEW_APLCNT_AWD_01`: (RECRT_ID, REG_DT)
- CHECK `CK_ITV_NEW_APLCNT_AWD_01`: `(DEL_YN IN ('Y', 'N'))`

<a id="ITV_NEW_APLCNT_CARR"></a>

#### `ITV_NEW_APLCNT_CARR`

**신입 경력사항** · 지원자당 여러 줄. 인턴 · 재직 경력(경력 채용의 근무경력 표와 다른 표다)

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `RECRT_ID` | 채용 시즌 ID | VARCHAR2(20 CHAR) | N | PK, 참조 | → ITV_NEW_RECRT_MST.RECRT_ID |
| 2 | `APLCNT_NO` | 접수번호 | VARCHAR2(20 CHAR) | N | PK |  |
| 3 | `SEQ` | 순번 | NUMBER(10,0) | N | PK | 파일의 "순서"(수상 · 활동은 "입력순서", 경력은 "경력입력순서") 값. 비었거나 그 지원자 안에서 겹치면 서버가 다음 번호를 매긴다 |
| 4 | `CMPNY_NM` | 근무처 | VARCHAR2(100 CHAR) | Y |  |  |
| 5 | `EMPL_YN` | 재직여부 | VARCHAR2(1 CHAR) | Y |  | Y · N |
| 6 | `ENTR_YYYYMM` | 입사년월 | VARCHAR2(6 CHAR) | Y |  | 'YYYYMM' |
| 7 | `RETR_YYYYMM` | 퇴직년월 | VARCHAR2(6 CHAR) | Y |  | 'YYYYMM'. 재직 중이면 NULL |
| 8 | `DEPT` | 부서명 | VARCHAR2(100 CHAR) | Y |  |  |
| 9 | `POS` | 직위 | VARCHAR2(50 CHAR) | Y |  |  |
| 10 | `JOB_DUTY` | 직무 | VARCHAR2(100 CHAR) | Y |  |  |
| 11 | `LOC` | 소재지 | VARCHAR2(100 CHAR) | Y |  | 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다) |
| 12 | `INTERN_YN` | 인턴여부 | VARCHAR2(1 CHAR) | Y |  | Y · N |
| 13 | `CARR_DTL` | 경력상세설명 | CLOB | Y |  |  |
| 14 | `REG_ID` | 등록아이디 | VARCHAR2(75 CHAR) | N |  | 이 줄을 올린 관리자의 녹스아이디. 다시 올리면 지우고 새로 넣으므로 바뀐다(면접일이 지난 지원자의 줄은 그대로 둔다). 견본은 SYSTEM |
| 15 | `REG_DT` | 등록일 | TIMESTAMP | N |  | 이 줄을 올린 때. 다시 올리면 지우고 새로 넣으므로 바뀐다(면접일이 지난 지원자의 줄은 그대로 둔다) |
| 16 | `UPD_ID` | 수정아이디 | VARCHAR2(75 CHAR) | N |  | 지금은 늘 등록아이디와 같다(줄을 고치지 않고 지우고 새로 넣는다) |
| 17 | `UPD_DT` | 수정일 | TIMESTAMP | N |  | 지금은 늘 등록일과 같다 |
| 18 | `DEL_YN` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지금은 늘 N: 다시 올리면 그 줄을 실제로 지우고 새로 넣는다(2026-12-15) |

- 기본 키 `PK_ITV_NEW_APLCNT_CARR`: (`RECRT_ID`, `APLCNT_NO`, `SEQ`)
- 참조(제약 없음): (RECRT_ID) → `ITV_NEW_RECRT_MST`(RECRT_ID)
- 인덱스 `IX_ITV_NEW_APLCNT_CARR_01`: (RECRT_ID, REG_DT)
- CHECK `CK_ITV_NEW_APLCNT_CARR_01`: `(DEL_YN IN ('Y', 'N'))`
- CHECK `CK_ITV_NEW_APLCNT_CARR_02`: `(EMPL_YN IS NULL OR EMPL_YN IN ('Y', 'N'))`
- CHECK `CK_ITV_NEW_APLCNT_CARR_03`: `(INTERN_YN IS NULL OR INTERN_YN IN ('Y', 'N'))`

<a id="ITV_NEW_APLCNT_CERT"></a>

#### `ITV_NEW_APLCNT_CERT`

**신입 어학및자격사항** · 지원자당 여러 줄

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `RECRT_ID` | 채용 시즌 ID | VARCHAR2(20 CHAR) | N | PK, 참조 | → ITV_NEW_RECRT_MST.RECRT_ID |
| 2 | `APLCNT_NO` | 접수번호 | VARCHAR2(20 CHAR) | N | PK |  |
| 3 | `SEQ` | 순번 | NUMBER(10,0) | N | PK | 파일에 순서 열이 없어 지원자마다 파일의 줄 순서대로 1부터 매긴다 |
| 4 | `CTGR` | 구분값 | VARCHAR2(20 CHAR) | Y |  | 파일의 "구분값"(또는 "GBN") 열. 값이 어학이면 사전 리포트의 이력에 어학, 아니면 자격으로 보인다(열의 뜻은 확인 필요) |
| 5 | `CERT_NM` | 자격종류 | VARCHAR2(100 CHAR) | Y |  |  |
| 6 | `CERT_GRD` | 자격등급 | VARCHAR2(30 CHAR) | Y |  |  |
| 7 | `SCORE` | 자격취득점수 | NUMBER(6,1) | Y |  |  |
| 8 | `MAX_SCORE` | 자격만점 | NUMBER(6,1) | Y |  |  |
| 9 | `ACQ_DT` | 취득일자 | TIMESTAMP | Y |  |  |
| 10 | `CERT_NO` | 취득번호 | VARCHAR2(50 CHAR) | Y |  | 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다) |
| 11 | `TEST_LOC` | 응시장소 | VARCHAR2(100 CHAR) | Y |  | 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다) |
| 12 | `REG_ID` | 등록아이디 | VARCHAR2(75 CHAR) | N |  | 이 줄을 올린 관리자의 녹스아이디. 다시 올리면 지우고 새로 넣으므로 바뀐다(면접일이 지난 지원자의 줄은 그대로 둔다). 견본은 SYSTEM |
| 13 | `REG_DT` | 등록일 | TIMESTAMP | N |  | 이 줄을 올린 때. 다시 올리면 지우고 새로 넣으므로 바뀐다(면접일이 지난 지원자의 줄은 그대로 둔다) |
| 14 | `UPD_ID` | 수정아이디 | VARCHAR2(75 CHAR) | N |  | 지금은 늘 등록아이디와 같다(줄을 고치지 않고 지우고 새로 넣는다) |
| 15 | `UPD_DT` | 수정일 | TIMESTAMP | N |  | 지금은 늘 등록일과 같다 |
| 16 | `DEL_YN` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지금은 늘 N: 다시 올리면 그 줄을 실제로 지우고 새로 넣는다(2026-12-15) |

- 기본 키 `PK_ITV_NEW_APLCNT_CERT`: (`RECRT_ID`, `APLCNT_NO`, `SEQ`)
- 참조(제약 없음): (RECRT_ID) → `ITV_NEW_RECRT_MST`(RECRT_ID)
- 인덱스 `IX_ITV_NEW_APLCNT_CERT_01`: (RECRT_ID, REG_DT)
- CHECK `CK_ITV_NEW_APLCNT_CERT_01`: `(DEL_YN IN ('Y', 'N'))`

<a id="ITV_NEW_APLCNT_CRS"></a>

#### `ITV_NEW_APLCNT_CRS`

**신입 입력과목** · 지원자당 여러 줄. 수강 과목과 학점 · 성적

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `RECRT_ID` | 채용 시즌 ID | VARCHAR2(20 CHAR) | N | PK, 참조 | → ITV_NEW_RECRT_MST.RECRT_ID |
| 2 | `APLCNT_NO` | 접수번호 | VARCHAR2(20 CHAR) | N | PK |  |
| 3 | `SEQ` | 순번 | NUMBER(10,0) | N | PK | 파일에 순서 열이 없어 지원자마다 파일의 줄 순서대로 1부터 매긴다 |
| 4 | `CRS_TYPE` | 구분 | VARCHAR2(20 CHAR) | Y |  | 전공필수 · 전공선택 등 |
| 5 | `SCHL_GRD` | 학년 | NUMBER(2) | Y |  |  |
| 6 | `CRS_YYYY` | 수강년도 | NUMBER(4) | Y |  |  |
| 7 | `SEM` | 학기 | VARCHAR2(10 CHAR) | Y |  |  |
| 8 | `CRS_NM` | 전공과목명 | VARCHAR2(100 CHAR) | Y |  |  |
| 9 | `CRDT` | 이수학점 | NUMBER(3,1) | Y |  | 파일의 "취득학점" 열(예 3) |
| 10 | `GRD` | 성적 | VARCHAR2(5 CHAR) | Y |  | 파일의 "취득학점_1" 열(예 A+) |
| 11 | `RMK` | 비고 | VARCHAR2(200 CHAR) | Y |  |  |
| 12 | `SCHL_NM` | 학교 | VARCHAR2(100 CHAR) | Y |  |  |
| 13 | `MAJOR_FIELD` | 전공계열 | VARCHAR2(50 CHAR) | Y |  |  |
| 14 | `MAJOR_NM` | 전공 | VARCHAR2(100 CHAR) | Y |  |  |
| 15 | `REG_ID` | 등록아이디 | VARCHAR2(75 CHAR) | N |  | 이 줄을 올린 관리자의 녹스아이디. 다시 올리면 지우고 새로 넣으므로 바뀐다(면접일이 지난 지원자의 줄은 그대로 둔다). 견본은 SYSTEM |
| 16 | `REG_DT` | 등록일 | TIMESTAMP | N |  | 이 줄을 올린 때. 다시 올리면 지우고 새로 넣으므로 바뀐다(면접일이 지난 지원자의 줄은 그대로 둔다) |
| 17 | `UPD_ID` | 수정아이디 | VARCHAR2(75 CHAR) | N |  | 지금은 늘 등록아이디와 같다(줄을 고치지 않고 지우고 새로 넣는다) |
| 18 | `UPD_DT` | 수정일 | TIMESTAMP | N |  | 지금은 늘 등록일과 같다 |
| 19 | `DEL_YN` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지금은 늘 N: 다시 올리면 그 줄을 실제로 지우고 새로 넣는다(2026-12-15) |

- 기본 키 `PK_ITV_NEW_APLCNT_CRS`: (`RECRT_ID`, `APLCNT_NO`, `SEQ`)
- 참조(제약 없음): (RECRT_ID) → `ITV_NEW_RECRT_MST`(RECRT_ID)
- 인덱스 `IX_ITV_NEW_APLCNT_CRS_01`: (RECRT_ID, REG_DT)
- CHECK `CK_ITV_NEW_APLCNT_CRS_01`: `(DEL_YN IN ('Y', 'N'))`

<a id="ITV_NEW_APLCNT_EDU"></a>

#### `ITV_NEW_APLCNT_EDU`

**신입 학력사항** · 지원자당 여러 줄(파일의 한 줄이 한 줄)

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `RECRT_ID` | 채용 시즌 ID | VARCHAR2(20 CHAR) | N | PK, 참조 | → ITV_NEW_RECRT_MST.RECRT_ID |
| 2 | `APLCNT_NO` | 접수번호 | VARCHAR2(20 CHAR) | N | PK |  |
| 3 | `SEQ` | 순번 | NUMBER(10,0) | N | PK | 파일의 "순서"(수상 · 활동은 "입력순서", 경력은 "경력입력순서") 값. 비었거나 그 지원자 안에서 겹치면 서버가 다음 번호를 매긴다 |
| 4 | `EDU_LVL` | 학력 | VARCHAR2(30 CHAR) | Y |  |  |
| 5 | `ADMS_YYYYMM` | 입학년월 | VARCHAR2(6 CHAR) | Y |  | 'YYYYMM' |
| 6 | `GRDT_YYYYMM` | 졸업년월 | VARCHAR2(6 CHAR) | Y |  | 'YYYYMM' |
| 7 | `GRDT_STAT` | 졸업여부 | VARCHAR2(20 CHAR) | Y |  |  |
| 8 | `SCHL_CD` | 학교코드 | VARCHAR2(20 CHAR) | Y |  | 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다) |
| 9 | `SCHL_NM` | 학교명 | VARCHAR2(100 CHAR) | Y |  |  |
| 10 | `APLY_EDU_YN` | 지원학력여부 | VARCHAR2(1 CHAR) | Y |  | Y · N |
| 11 | `MAJOR_FIELD` | 전공계열 | VARCHAR2(50 CHAR) | Y |  |  |
| 12 | `MAJOR_NM` | 전공명 | VARCHAR2(100 CHAR) | Y |  |  |
| 13 | `COLG_NM` | 단과대학 | VARCHAR2(100 CHAR) | Y |  |  |
| 14 | `GPA_MAX` | 만점학점 | NUMBER(3,2) | Y |  |  |
| 15 | `GPA_EARN` | 취득학점 | NUMBER(3,2) | Y |  |  |
| 16 | `GPA_CONV` | 환산학점 | NUMBER(5,2) | Y |  |  |
| 17 | `ACAD_NOTE` | 학업과정중특기사항 | CLOB | Y |  | 고객 엑셀의 열 이름을 따른다(파일에 따라 "학업과정중특이사항"으로도 와서 둘 다 받는다. 실제 이름은 확인 필요) |
| 18 | `GRAD_DTL_MAJOR` | 석사이상세부전공 | VARCHAR2(100 CHAR) | Y |  |  |
| 19 | `GRAD_THESIS_TITLE` | 석사이상논문명 | VARCHAR2(300 CHAR) | Y |  |  |
| 20 | `ADVSR` | 지도교수 | VARCHAR2(50 CHAR) | Y |  |  |
| 21 | `ADVSR_ENC` | 지도교수 암호문 | VARCHAR2(300 CHAR) | Y |  | ADVSR 을 암호화한 값(열쇠가 있으면 되돌린다). 지금은 늘 NULL: 사내에서 암호화를 붙일 때 채우고, 그 뒤 평문 칸 ADVSR 을 지운다(2026-12-17) |
| 22 | `ADVSR_HASH` | 지도교수 해시 | VARCHAR2(300 CHAR) | Y |  | ADVSR 의 해시 값(되돌릴 수 없다). 같은 값을 찾을 때 쓴다. 지금은 늘 NULL: 사내에서 암호화를 붙일 때 채운다(2026-12-17) |
| 23 | `REG_ID` | 등록아이디 | VARCHAR2(75 CHAR) | N |  | 이 줄을 올린 관리자의 녹스아이디. 다시 올리면 지우고 새로 넣으므로 바뀐다(면접일이 지난 지원자의 줄은 그대로 둔다). 견본은 SYSTEM |
| 24 | `REG_DT` | 등록일 | TIMESTAMP | N |  | 이 줄을 올린 때. 다시 올리면 지우고 새로 넣으므로 바뀐다(면접일이 지난 지원자의 줄은 그대로 둔다) |
| 25 | `UPD_ID` | 수정아이디 | VARCHAR2(75 CHAR) | N |  | 지금은 늘 등록아이디와 같다(줄을 고치지 않고 지우고 새로 넣는다) |
| 26 | `UPD_DT` | 수정일 | TIMESTAMP | N |  | 지금은 늘 등록일과 같다 |
| 27 | `DEL_YN` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지금은 늘 N: 다시 올리면 그 줄을 실제로 지우고 새로 넣는다(2026-12-15) |

- 기본 키 `PK_ITV_NEW_APLCNT_EDU`: (`RECRT_ID`, `APLCNT_NO`, `SEQ`)
- 참조(제약 없음): (RECRT_ID) → `ITV_NEW_RECRT_MST`(RECRT_ID)
- 인덱스 `IX_ITV_NEW_APLCNT_EDU_01`: (RECRT_ID, REG_DT)
- CHECK `CK_ITV_NEW_APLCNT_EDU_01`: `(DEL_YN IN ('Y', 'N'))`
- CHECK `CK_ITV_NEW_APLCNT_EDU_02`: `(APLY_EDU_YN IS NULL OR APLY_EDU_YN IN ('Y', 'N'))`

<a id="ITV_NEW_APLCNT_ESSAY"></a>

#### `ITV_NEW_APLCNT_ESSAY`

**신입 에세이** · 지원자당 한 줄. 주제 넷과 에세이 넷

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `RECRT_ID` | 채용 시즌 ID | VARCHAR2(20 CHAR) | N | PK, 참조 | → ITV_NEW_RECRT_MST.RECRT_ID |
| 2 | `APLCNT_NO` | 접수번호 | VARCHAR2(20 CHAR) | N | PK |  |
| 3 | `ESSAY_TOPIC_1` | 에세이주제1 | VARCHAR2(500 CHAR) | Y |  |  |
| 4 | `ESSAY_1` | 에세이1 | CLOB | Y |  |  |
| 5 | `ESSAY_TOPIC_2` | 에세이주제2 | VARCHAR2(500 CHAR) | Y |  |  |
| 6 | `ESSAY_2` | 에세이2 | CLOB | Y |  |  |
| 7 | `ESSAY_TOPIC_3` | 에세이주제3 | VARCHAR2(500 CHAR) | Y |  |  |
| 8 | `ESSAY_3` | 에세이3 | CLOB | Y |  |  |
| 9 | `ESSAY_TOPIC_4` | 에세이주제4 | VARCHAR2(500 CHAR) | Y |  |  |
| 10 | `ESSAY_4` | 에세이4 | CLOB | Y |  |  |
| 11 | `REG_ID` | 등록아이디 | VARCHAR2(75 CHAR) | N |  | 이 줄을 올린 관리자의 녹스아이디. 다시 올리면 지우고 새로 넣으므로 바뀐다(면접일이 지난 지원자의 줄은 그대로 둔다). 견본은 SYSTEM |
| 12 | `REG_DT` | 등록일 | TIMESTAMP | N |  | 이 줄을 올린 때. 다시 올리면 지우고 새로 넣으므로 바뀐다(면접일이 지난 지원자의 줄은 그대로 둔다) |
| 13 | `UPD_ID` | 수정아이디 | VARCHAR2(75 CHAR) | N |  | 지금은 늘 등록아이디와 같다(줄을 고치지 않고 지우고 새로 넣는다) |
| 14 | `UPD_DT` | 수정일 | TIMESTAMP | N |  | 지금은 늘 등록일과 같다 |
| 15 | `DEL_YN` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지금은 늘 N: 다시 올리면 그 줄을 실제로 지우고 새로 넣는다(2026-12-15) |

- 기본 키 `PK_ITV_NEW_APLCNT_ESSAY`: (`RECRT_ID`, `APLCNT_NO`)
- 참조(제약 없음): (RECRT_ID) → `ITV_NEW_RECRT_MST`(RECRT_ID)
- 인덱스 `IX_ITV_NEW_APLCNT_ESSAY_01`: (RECRT_ID, REG_DT)
- CHECK `CK_ITV_NEW_APLCNT_ESSAY_01`: `(DEL_YN IN ('Y', 'N'))`

<a id="ITV_NEW_APLCNT_INFO"></a>

#### `ITV_NEW_APLCNT_INFO`

**신입 기본사항** · 지원자당 한 줄. 기본사항 파일의 나머지 칸(지원자 표와 함께 바뀐다)

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `RECRT_ID` | 채용 시즌 ID | VARCHAR2(20 CHAR) | N | PK, 참조 | → ITV_NEW_RECRT_MST.RECRT_ID |
| 2 | `APLCNT_NO` | 접수번호 | VARCHAR2(20 CHAR) | N | PK |  |
| 3 | `PROG_STAGE` | 진행단계 | VARCHAR2(50 CHAR) | Y |  | 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다) |
| 4 | `PASS_STAT` | 합불상태 | VARCHAR2(50 CHAR) | Y |  | 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다) |
| 5 | `APLY_DIV_1` | 지원부문_1 | VARCHAR2(50 CHAR) | Y |  | 파일의 "지원부문_1" 열. 지원부문과 별도 항목(뜻 확인 필요). 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다) |
| 6 | `JOB_GRP_1` | 그룹직군_1 | VARCHAR2(50 CHAR) | Y |  | 파일의 "그룹직군_1" 열. 그룹직군과 별도 항목(뜻 확인 필요). 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다) |
| 7 | `MAJOR_FIELD` | 전공계열 | VARCHAR2(50 CHAR) | Y |  |  |
| 8 | `DSRD_JOB_1` | 희망직군1 | VARCHAR2(50 CHAR) | Y |  | 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다) |
| 9 | `DSRD_JOB_2` | 희망직군2 | VARCHAR2(50 CHAR) | Y |  | 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다) |
| 10 | `DSRD_JOB_3` | 희망직군3 | VARCHAR2(50 CHAR) | Y |  | 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다) |
| 11 | `DSRD_RGN_1` | 희망지역1 | VARCHAR2(50 CHAR) | Y |  | 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다) |
| 12 | `DSRD_RGN_2` | 희망지역2 | VARCHAR2(50 CHAR) | Y |  | 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다) |
| 13 | `DSRD_RGN_3` | 희망지역3 | VARCHAR2(50 CHAR) | Y |  | 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다) |
| 14 | `HOBBY_SKILL` | 취미및특기 | VARCHAR2(200 CHAR) | Y |  |  |
| 15 | `RSPCT_PERSON` | 존경인물 | VARCHAR2(100 CHAR) | Y |  |  |
| 16 | `RSPCT_RSN` | 존경이유 | CLOB | Y |  |  |
| 17 | `TEST_TYPE` | 검사유형 | VARCHAR2(50 CHAR) | Y |  |  |
| 18 | `JOB_POST_NO` | 지원공고번호 | VARCHAR2(50 CHAR) | Y |  | 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다) |
| 19 | `FINAL_EDU` | 최종학력 | VARCHAR2(50 CHAR) | Y |  |  |
| 20 | `APLY_EDU` | 지원학력 | VARCHAR2(50 CHAR) | Y |  |  |
| 21 | `ADMS_YYYYMM` | 입학년월 | VARCHAR2(6 CHAR) | Y |  | 'YYYYMM'. 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다) |
| 22 | `GRDT_YYYYMM` | 졸업년월 | VARCHAR2(6 CHAR) | Y |  | 'YYYYMM'. 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다) |
| 23 | `GRDT_STAT` | 졸업여부 | VARCHAR2(20 CHAR) | Y |  | 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다) |
| 24 | `SCHL_NM` | 학교명 | VARCHAR2(100 CHAR) | Y |  | 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다) |
| 25 | `MAJOR_NM` | 전공명 | VARCHAR2(100 CHAR) | Y |  | 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다) |
| 26 | `COLG_NM` | 단과대학 | VARCHAR2(100 CHAR) | Y |  | 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다) |
| 27 | `GPA_MAX` | 만점학점 | NUMBER(3,2) | Y |  | 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다) |
| 28 | `GPA_EARN` | 취득학점 | NUMBER(3,2) | Y |  | 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다) |
| 29 | `GPA_CONV` | 환산학점 | NUMBER(5,2) | Y |  | 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다) |
| 30 | `ACAD_NOTE` | 학업과정중특기사항 | CLOB | Y |  | 고객 엑셀의 열 이름을 따른다(파일에 따라 "학업과정중특이사항"으로도 와서 둘 다 받는다. 실제 이름은 확인 필요). 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다) |
| 31 | `GRAD_DTL_MAJOR` | 석사이상세부전공 | VARCHAR2(100 CHAR) | Y |  | 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다) |
| 32 | `GRAD_THESIS_TITLE` | 석사이상논문명 | VARCHAR2(300 CHAR) | Y |  | 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다) |
| 33 | `ADVSR` | 지도교수 | VARCHAR2(50 CHAR) | Y |  | 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다) |
| 34 | `ADVSR_ENC` | 지도교수 암호문 | VARCHAR2(300 CHAR) | Y |  | ADVSR 을 암호화한 값(열쇠가 있으면 되돌린다). 지금은 늘 NULL: 사내에서 암호화를 붙일 때 채우고, 그 뒤 평문 칸 ADVSR 을 지운다(2026-12-17) |
| 35 | `ADVSR_HASH` | 지도교수 해시 | VARCHAR2(300 CHAR) | Y |  | ADVSR 의 해시 값(되돌릴 수 없다). 같은 값을 찾을 때 쓴다. 지금은 늘 NULL: 사내에서 암호화를 붙일 때 채운다(2026-12-17) |
| 36 | `MAJOR_CRDT` | 전공이수학점 | NUMBER(5,1) | Y |  | 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다) |
| 37 | `MAJOR_GPA_AVG` | 전공평균평점 | NUMBER(5,2) | Y |  | 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다) |
| 38 | `MAJOR_GPA_MAX` | 전공만점 | NUMBER(5,2) | Y |  | 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다) |
| 39 | `MAJOR_GPA_CONV` | 전공환산학점 | NUMBER(5,2) | Y |  | 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다) |
| 40 | `LBRL_CRDT` | 교양기타이수학점 | NUMBER(5,1) | Y |  | 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다) |
| 41 | `LBRL_GPA_AVG` | 교양기타평균평점 | NUMBER(5,2) | Y |  | 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다) |
| 42 | `LBRL_GPA_MAX` | 교양기타만점 | NUMBER(5,2) | Y |  | 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다) |
| 43 | `LBRL_GPA_CONV` | 교양기타환산학점 | NUMBER(5,2) | Y |  | 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다) |
| 44 | `TOT_CRDT` | 전체이수학점 | NUMBER(5,1) | Y |  | 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다) |
| 45 | `TOT_GPA_AVG` | 전체평균평점 | NUMBER(5,2) | Y |  | 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다) |
| 46 | `TOT_GPA_MAX` | 전체만점 | NUMBER(5,2) | Y |  | 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다) |
| 47 | `TOT_GPA_CONV` | 전체환산학점 | NUMBER(5,2) | Y |  | 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다) |
| 48 | `MAIN_ACT` | 주요활동사항 | CLOB | Y |  |  |
| 49 | `MIL_SVC_STAT` | 병역사항 | VARCHAR2(20 CHAR) | Y |  | 군필 · 미필 · 면제 · 비대상. 2026-12-15 블라인드에서 뺐다: 화면 · AI 에 값을 주지 않고, 서버가 최대 공백 기간(개월)을 셀 때만 쓴다 |
| 50 | `MIL_EXMP_TYPE` | 비대상면제구분 | VARCHAR2(20 CHAR) | Y |  | 2026-12-15 블라인드에서 뺐다: 저장만 하고 화면 · AI 에는 주지 않는다. 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다) |
| 51 | `MIL_EXMP_RSN` | 면제세부사유 | VARCHAR2(200 CHAR) | Y |  | 2026-12-15 블라인드에서 뺐다: 저장만 하고 화면 · AI 에는 주지 않는다. 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다) |
| 52 | `MIL_BRANCH` | 군별 | VARCHAR2(20 CHAR) | Y |  | 2026-12-15 블라인드에서 뺐다: 저장만 하고 화면 · AI 에는 주지 않는다. 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다) |
| 53 | `MIL_DSCHG_TYPE` | 전역구분 | VARCHAR2(20 CHAR) | Y |  | 2026-12-15 블라인드에서 뺐다: 저장만 하고 화면 · AI 에는 주지 않는다. 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다) |
| 54 | `MIL_DSCHG_RANK` | 전역계급 | VARCHAR2(20 CHAR) | Y |  | 2026-12-15 블라인드에서 뺐다: 저장만 하고 화면 · AI 에는 주지 않는다. 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다) |
| 55 | `MIL_ENLST_DT` | 입대일 | TIMESTAMP | Y |  | 2026-12-15 블라인드에서 뺐다: 화면 · AI 에 값을 주지 않고, 서버가 최대 공백 기간(개월)을 셀 때만 쓴다 |
| 56 | `MIL_DSCHG_DT` | 전역일 | TIMESTAMP | Y |  | 2026-12-15 블라인드에서 뺐다: 화면 · AI 에 값을 주지 않고, 서버가 최대 공백 기간(개월)을 셀 때만 쓴다 |
| 57 | `REQD_LANG` | 필수어학 | VARCHAR2(100 CHAR) | Y |  | 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다) |
| 58 | `REQD_LANG_TEST_DT` | 필수어학 응시일자 | TIMESTAMP | Y |  | 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다) |
| 59 | `REQD_LANG_GRD` | 필수어학 등급 | VARCHAR2(30 CHAR) | Y |  | 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다) |
| 60 | `REQD_LANG_TEST_LOC` | 필수어학 응시장소 | VARCHAR2(100 CHAR) | Y |  | 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다) |
| 61 | `REQD_LANG_CERT_NO` | 필수어학 자격번호 | VARCHAR2(50 CHAR) | Y |  | 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다) |
| 62 | `REG_ID` | 등록아이디 | VARCHAR2(75 CHAR) | N |  | 이 줄을 올린 관리자의 녹스아이디. 다시 올리면 지우고 새로 넣으므로 바뀐다(면접일이 지난 지원자의 줄은 그대로 둔다). 견본은 SYSTEM |
| 63 | `REG_DT` | 등록일 | TIMESTAMP | N |  | 이 줄을 올린 때. 다시 올리면 지우고 새로 넣으므로 바뀐다(면접일이 지난 지원자의 줄은 그대로 둔다) |
| 64 | `UPD_ID` | 수정아이디 | VARCHAR2(75 CHAR) | N |  | 지금은 늘 등록아이디와 같다(줄을 고치지 않고 지우고 새로 넣는다) |
| 65 | `UPD_DT` | 수정일 | TIMESTAMP | N |  | 지금은 늘 등록일과 같다 |
| 66 | `DEL_YN` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지금은 늘 N: 다시 올리면 그 줄을 실제로 지우고 새로 넣는다(2026-12-15) |

- 기본 키 `PK_ITV_NEW_APLCNT_INFO`: (`RECRT_ID`, `APLCNT_NO`)
- 참조(제약 없음): (RECRT_ID) → `ITV_NEW_RECRT_MST`(RECRT_ID)
- 인덱스 `IX_ITV_NEW_APLCNT_INFO_01`: (RECRT_ID, REG_DT)
- CHECK `CK_ITV_NEW_APLCNT_INFO_01`: `(DEL_YN IN ('Y', 'N'))`

<a id="ITV_NEW_APLCNT_MST"></a>

#### `ITV_NEW_APLCNT_MST`

**신입 지원자** · 시즌마다 지원자 한 명이 한 줄. 기본사항 파일을 올릴 때 생긴다. 다시 올리면 지우고 새로 넣는다

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `RECRT_ID` | 채용 시즌 ID | VARCHAR2(20 CHAR) | N | PK, 참조 | → ITV_NEW_RECRT_MST.RECRT_ID |
| 2 | `APLCNT_NO` | 접수번호 | VARCHAR2(20 CHAR) | N | PK |  |
| 3 | `APLCNT_TYPE` | 유형 코드 | VARCHAR2(30 CHAR) | Y |  | 신입 셋(OPEN 공채 · INTERN 인턴 · SCHOLARSHIP 장학생. 서버 enum ApplicantType). 기본사항을 올릴 때 서버가 채용차수 RECRT_RND 로 정한다(짝은 서버 설정 newgrad-columns.yml 의 round-types. 짝이 없거나 비면 OPEN. 2026-12-21). 파일의 유형 열은 읽지 않는다. 질문 만들기가 이 유형의 에이전트 설정을 쓴다. DB의 CHECK 는 두지 않는다 |
| 4 | `NM` | 이름 | VARCHAR2(50 CHAR) | N |  | 파일에 비어 있으면 접수번호를 넣는다 |
| 5 | `NM_ENC` | 이름 암호문 | VARCHAR2(300 CHAR) | Y |  | NM 을 암호화한 값(열쇠가 있으면 되돌린다). 지금은 늘 NULL: 사내에서 암호화를 붙일 때 채우고, 그 뒤 평문 칸 NM 을 지운다(2026-12-17) |
| 6 | `NM_HASH` | 이름 해시 | VARCHAR2(300 CHAR) | Y |  | NM 의 해시 값(되돌릴 수 없다). 같은 값을 찾을 때 쓴다. 지금은 늘 NULL: 사내에서 암호화를 붙일 때 채운다(2026-12-17) |
| 7 | `CMPNY_NM` | 지원회사명 | VARCHAR2(100 CHAR) | Y |  | 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다) |
| 8 | `RECRT_YYYY` | 채용년도 | NUMBER(4) | Y |  | 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다) |
| 9 | `RECRT_CTGR` | 채용구분 | VARCHAR2(50 CHAR) | Y |  | 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다) |
| 10 | `RECRT_RND` | 채용차수 | VARCHAR2(20 CHAR) | Y |  | 엑셀 파일의 값 그대로. 서버가 이 값으로 유형 APLCNT_TYPE 을 정한다(2026-12-21). 화면 · AI 에 그대로 보내지는 않는다 |
| 11 | `APLY_DIV` | 지원부문 | VARCHAR2(50 CHAR) | Y |  | 지원한 사업부. 신입 JD(ITV_NEW_JD_MST)의 같은 칸과 맞춰 JD 를 찾는다(2026-12-23) |
| 12 | `JOB_GRP` | 그룹직군 | VARCHAR2(50 CHAR) | Y |  |  |
| 13 | `JOB_CTGR` | 지원직군 | VARCHAR2(50 CHAR) | Y |  | 지원한 직무. 신입 JD(ITV_NEW_JD_MST)의 같은 칸과 맞춰 JD 를 찾는다(2026-12-23) |
| 14 | `REG_ID` | 등록아이디 | VARCHAR2(75 CHAR) | N |  | 이 줄을 올린 관리자의 녹스아이디. 다시 올리면 지우고 새로 넣으므로 바뀐다(면접일이 지난 지원자의 줄은 그대로 둔다). 견본은 SYSTEM |
| 15 | `REG_DT` | 등록일 | TIMESTAMP | N |  | 이 줄을 올린 때. 다시 올리면 지우고 새로 넣으므로 바뀐다(면접일이 지난 지원자의 줄은 그대로 둔다) |
| 16 | `UPD_ID` | 수정아이디 | VARCHAR2(75 CHAR) | N |  | 지금은 늘 등록아이디와 같다(줄을 고치지 않고 지우고 새로 넣는다) |
| 17 | `UPD_DT` | 수정일 | TIMESTAMP | N |  | 지금은 늘 등록일과 같다 |
| 18 | `DEL_YN` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지금은 늘 N: 다시 올리면 그 줄을 실제로 지우고 새로 넣는다(2026-12-15) |

- 기본 키 `PK_ITV_NEW_APLCNT_MST`: (`RECRT_ID`, `APLCNT_NO`)
- 참조(제약 없음): (RECRT_ID) → `ITV_NEW_RECRT_MST`(RECRT_ID)
- 인덱스 `IX_ITV_NEW_APLCNT_MST_01`: (RECRT_ID, REG_DT)
- CHECK `CK_ITV_NEW_APLCNT_MST_01`: `(DEL_YN IN ('Y', 'N'))`

<a id="ITV_NEW_APLCNT_SCHD"></a>

#### `ITV_NEW_APLCNT_SCHD`

**신입 지원자 일정** · 시즌 · 면접 종류마다 지원자 한 명이 한 줄. 어느 조의 몇 번째인가

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `RECRT_ID` | 채용 시즌 ID | VARCHAR2(20 CHAR) | N | PK, 참조 | → ITV_NEW_RECRT_MST.RECRT_ID(new-grad-db.md 3.1) |
| 2 | `INTV_TYPE_CD` | 면접 종류 코드 | VARCHAR2(30 CHAR) | N | PK | PERSONALITY(임원면접) · JOB(기술면접). 파일 안의 열이 아니라 올릴 때 고른 값이 정한다(2026-12-03 결정. 2026-12-21 부터 파일마다 고른다) |
| 3 | `APLCNT_NO` | 접수번호 | VARCHAR2(20 CHAR) | N | PK | 같은 시즌 · 같은 면접 종류 안에서 겹치지 않는다(지원자는 면접 종류마다 한 조) |
| 4 | `GRP_CD` | 평가위원조 코드 | VARCHAR2(30 CHAR) | N |  |  |
| 5 | `INTV_SEQ` | 조 안의 순번 | NUMBER(5) | N |  | 1부터. 파일의 "평가조" 열로 읽는다(열의 뜻은 확인 필요). 화면에서 조를 고치면 서버가 1부터 다시 매긴다 |
| 6 | `TIME_SLOT` | 시간 | VARCHAR2(10 CHAR) | Y |  | 파일의 "시간" 열 글자 "오전" · "오후" 그대로. 다른 글자면 파일을 받지 않는다(400 TIME_SLOT_INVALID). 빈 칸은 NULL. 화면에는 내지 않고 엑셀로 돌려줄 때 쓴다 |
| 7 | `FILE_APLCNT_NM` | 파일에 적힌 이름 | VARCHAR2(50 CHAR) | Y |  | 신입 지원자 표에 그 접수번호가 없을 때만 화면 · 내려받는 엑셀에 쓴다. 조 고치기로 넣은 지원자는 NULL |
| 8 | `FILE_APLCNT_NM_ENC` | 파일에 적힌 이름 암호문 | VARCHAR2(300 CHAR) | Y |  | FILE_APLCNT_NM 을 암호화한 값(열쇠가 있으면 되돌린다). 지금은 늘 NULL: 사내에서 암호화를 붙일 때 채우고, 그 뒤 평문 칸 FILE_APLCNT_NM 을 지운다(2026-12-17) |
| 9 | `FILE_APLCNT_NM_HASH` | 파일에 적힌 이름 해시 | VARCHAR2(300 CHAR) | Y |  | FILE_APLCNT_NM 의 해시 값(되돌릴 수 없다). 같은 값을 찾을 때 쓴다. 지금은 늘 NULL: 사내에서 암호화를 붙일 때 채운다(2026-12-17) |
| 10 | `REG_ID` | 등록아이디 | VARCHAR2(75 CHAR) | N |  | 넣은 관리자의 녹스아이디. 시스템이 넣으면 SYSTEM |
| 11 | `REG_DT` | 등록일 | TIMESTAMP | N |  | 넣은 때 |
| 12 | `UPD_ID` | 수정아이디 | VARCHAR2(75 CHAR) | N |  | 마지막으로 고친 관리자의 녹스아이디. 처음 넣을 때는 등록아이디와 같다. 시스템이 고치면 SYSTEM |
| 13 | `UPD_DT` | 수정일 | TIMESTAMP | N |  | 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |
| 14 | `DEL_YN` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값) |

- 기본 키 `PK_ITV_NEW_APLCNT_SCHD`: (`RECRT_ID`, `INTV_TYPE_CD`, `APLCNT_NO`)
- 참조(제약 없음): (RECRT_ID) → `ITV_NEW_RECRT_MST`(RECRT_ID)
- 인덱스 `IX_ITV_NEW_APLCNT_SCHD_01`: (RECRT_ID, INTV_TYPE_CD, GRP_CD, INTV_SEQ)
- CHECK `CK_ITV_NEW_APLCNT_SCHD_01`: `(DEL_YN IN ('Y', 'N'))`
- CHECK `CK_ITV_NEW_APLCNT_SCHD_02`: `(INTV_TYPE_CD IN ('PERSONALITY', 'JOB'))`
- CHECK `CK_ITV_NEW_APLCNT_SCHD_03`: `(TIME_SLOT IS NULL OR TIME_SLOT IN ('오전', '오후'))`

<a id="ITV_NEW_INTVR_GRP"></a>

#### `ITV_NEW_INTVR_GRP`

**평가위원조** · 시즌 · 면접 종류마다 조 하나가 한 줄(면접일). 일정 파일을 올릴 때 생긴다

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `RECRT_ID` | 채용 시즌 ID | VARCHAR2(20 CHAR) | N | PK, 참조 | → ITV_NEW_RECRT_MST.RECRT_ID(new-grad-db.md 3.1) |
| 2 | `INTV_TYPE_CD` | 면접 종류 코드 | VARCHAR2(30 CHAR) | N | PK | PERSONALITY(임원면접) · JOB(기술면접). 파일 안의 열이 아니라 올릴 때 고른 값이 정한다(2026-12-03 결정. 2026-12-21 부터 파일마다 고른다) |
| 3 | `GRP_CD` | 평가위원조 코드 | VARCHAR2(30 CHAR) | N | PK | 같은 시즌 · 같은 면접 종류 안에서 겹치지 않는다(인성 A1과 직무 A1은 다른 조) |
| 4 | `INTV_DT` | 면접일 | TIMESTAMP | Y |  | 그날 00:00. 지원자 일정 파일의 면접일자에서 정한다. 면접위원 파일만 들어와 아직 모르면 NULL |
| 5 | `REG_ID` | 등록아이디 | VARCHAR2(75 CHAR) | N |  | 넣은 관리자의 녹스아이디. 시스템이 넣으면 SYSTEM |
| 6 | `REG_DT` | 등록일 | TIMESTAMP | N |  | 넣은 때 |
| 7 | `UPD_ID` | 수정아이디 | VARCHAR2(75 CHAR) | N |  | 마지막으로 고친 관리자의 녹스아이디. 처음 넣을 때는 등록아이디와 같다. 시스템이 고치면 SYSTEM |
| 8 | `UPD_DT` | 수정일 | TIMESTAMP | N |  | 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다. 조의 지원자 · 면접위원 줄이 바뀔 때에도 고친다(화면이 그사이 다른 사람이 고쳤는지 볼 때 쓴다) |
| 9 | `DEL_YN` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값) |

- 기본 키 `PK_ITV_NEW_INTVR_GRP`: (`RECRT_ID`, `INTV_TYPE_CD`, `GRP_CD`)
- 참조(제약 없음): (RECRT_ID) → `ITV_NEW_RECRT_MST`(RECRT_ID)
- CHECK `CK_ITV_NEW_INTVR_GRP_01`: `(DEL_YN IN ('Y', 'N'))`
- CHECK `CK_ITV_NEW_INTVR_GRP_02`: `(INTV_TYPE_CD IN ('PERSONALITY', 'JOB'))`

<a id="ITV_NEW_INTVR_SCHD"></a>

#### `ITV_NEW_INTVR_SCHD`

**신입 면접위원 일정** · 조마다 면접위원 한 명이 한 줄. 면접위원 권한의 근거다

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `RECRT_ID` | 채용 시즌 ID | VARCHAR2(20 CHAR) | N | PK, 참조 | → ITV_NEW_RECRT_MST.RECRT_ID(new-grad-db.md 3.1) |
| 2 | `INTV_TYPE_CD` | 면접 종류 코드 | VARCHAR2(30 CHAR) | N | PK | PERSONALITY(임원면접) · JOB(기술면접). 파일 안의 열이 아니라 올릴 때 고른 값이 정한다(2026-12-03 결정. 2026-12-21 부터 파일마다 고른다) |
| 3 | `GRP_CD` | 평가위원조 코드 | VARCHAR2(30 CHAR) | N | PK |  |
| 4 | `USR_ID` | 면접위원 녹스아이디 | VARCHAR2(75 CHAR) | N | PK | 사내 유저 표 USERS.KNOX_ID 의 값(외래 키 없음) |
| 5 | `ATND_YN` | 참석 여부 | VARCHAR2(1 CHAR) | Y |  | Y = 면접위원이 면접일에 조 면접 화면에 들어왔다(서버가 저절로 넣는다). 비어 있으면 아직 들어오지 않은 것이다. 불참이라는 뜻이 아니고 N 은 쓰지 않는다. 일정을 다시 받아도 남는 사람은 그대로 두고, 면접 날짜가 바뀌면 비운다 |
| 6 | `LAST_ATND_DT` | 마지막 참석 일시 | TIMESTAMP | Y |  | 참석(ATND_YN = Y)한 면접위원의 화면이 면접일에 조 면접 화면에서 마지막으로 "지금 있다"고 알린 때(2026-12-18. 화면이 20초쯤마다 알린다). 이때부터 정해 둔 시간(기본 60초) 안이면 화면에 접속 중으로 보인다. 조(시즌 × 면접 종류 × 조)마다 따로다. 참석이 비어 있으면 이 칸도 비어 있다. 이 칸만 바꿀 때는 수정아이디 · 수정일을 바꾸지 않는다. 일정을 고쳐도 남는 사람의 값은 그대로 두고, 면접 날짜가 바뀌면 참석과 함께 비운다 |
| 7 | `REG_ID` | 등록아이디 | VARCHAR2(75 CHAR) | N |  | 넣은 관리자의 녹스아이디. 시스템이 넣으면 SYSTEM |
| 8 | `REG_DT` | 등록일 | TIMESTAMP | N |  | 넣은 때 |
| 9 | `UPD_ID` | 수정아이디 | VARCHAR2(75 CHAR) | N |  | 마지막으로 고친 관리자의 녹스아이디(참석이 기록되면 그 면접위원의 녹스아이디). 처음 넣을 때는 등록아이디와 같다. 시스템이 고치면 SYSTEM |
| 10 | `UPD_DT` | 수정일 | TIMESTAMP | N |  | 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |
| 11 | `DEL_YN` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값) |

- 기본 키 `PK_ITV_NEW_INTVR_SCHD`: (`RECRT_ID`, `INTV_TYPE_CD`, `GRP_CD`, `USR_ID`)
- 참조(제약 없음): (RECRT_ID) → `ITV_NEW_RECRT_MST`(RECRT_ID)
- 인덱스 `IX_ITV_NEW_INTVR_SCHD_01`: (USR_ID)
- CHECK `CK_ITV_NEW_INTVR_SCHD_01`: `(DEL_YN IN ('Y', 'N'))`
- CHECK `CK_ITV_NEW_INTVR_SCHD_02`: `(INTV_TYPE_CD IN ('PERSONALITY', 'JOB'))`
- CHECK `CK_ITV_NEW_INTVR_SCHD_03`: `(ATND_YN = 'Y')`

<a id="ITV_NEW_JD_MST"></a>

#### `ITV_NEW_JD_MST`

**신입 JD** · 사업부 × 직무 하나가 한 줄(공채 JD 자료의 직무 한 개). 채용 시즌마다 두지 않고 최신 것만 둔다. 직무 소개 · 담당업무 · 추천 과목 · 필요역량 · 우대역량을 담는다. 지원자와는 지원부문 · 지원직군이 모두 같을 때 맞는다. 경력 JD(ITV_EXP_JD_MST)는 코드 넷으로 맞춘다. 넣는 길(화면 · 파일)은 아직 정하지 않았다(2026-12-23)

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `JD_ID` | JD ID | VARCHAR2(20 CHAR) | N | PK | 우리가 붙인 ID(NJD + 날짜 8 + 번호 8) |
| 2 | `APLY_DIV` | 지원부문 | VARCHAR2(50 CHAR) | Y |  | JD 의 사업부(예 메모리사업부). 지원자의 지원부문(ITV_NEW_APLCNT_MST.APLY_DIV)과 글자가 정확히 같아야 맞는다. 유니크 제약이 없어 같은 지원부문 · 지원직군이 겹치지 않게 넣기 전에 확인한다(있으면 그 줄을 고친다) |
| 3 | `JOB_CTGR` | 지원직군 | VARCHAR2(50 CHAR) | Y |  | JD 의 직무(예 반도체공정설계). 지원자의 지원직군(ITV_NEW_APLCNT_MST.JOB_CTGR)과 글자가 정확히 같아야 맞는다 |
| 4 | `JOB_DSCR_TXT` | 직무 소개 | VARCHAR2(1000 CHAR) | Y |  | 그 직무가 하는 일을 한두 문장으로 적은 글 |
| 5 | `RESP_TXT` | 담당업무 | CLOB | Y |  | 자료의 Role. 소제목과 항목을 글 그대로 담는다(자르지 않는다) |
| 6 | `RCMD_CRS_TXT` | 추천 과목 | CLOB | Y |  | 자료의 Recommended Subject. 전공마다 과목을 글 그대로 담는다 |
| 7 | `NEED_CMPTNC_TXT` | 필요역량 | CLOB | Y |  | 자료의 Requirements |
| 8 | `PREF_CMPTNC_TXT` | 우대역량 | CLOB | Y |  | 자료의 Pluses |
| 9 | `REG_ID` | 등록아이디 | VARCHAR2(75 CHAR) | N |  | 넣은 사람의 녹스아이디. 서버가 넣었으면 SYSTEM |
| 10 | `REG_DT` | 등록일 | TIMESTAMP | N |  | 넣은 때 |
| 11 | `UPD_ID` | 수정아이디 | VARCHAR2(75 CHAR) | N |  | 마지막으로 고친 사람의 녹스아이디. 처음 넣을 때는 등록아이디와 같다 |
| 12 | `UPD_DT` | 수정일 | TIMESTAMP | N |  | 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |
| 13 | `DEL_YN` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다 |

- 기본 키 `PK_ITV_NEW_JD_MST`: (`JD_ID`)
- 인덱스 `IX_ITV_NEW_JD_MST_01`: (APLY_DIV, JOB_CTGR)
- CHECK `CK_ITV_NEW_JD_MST_01`: `(DEL_YN IN ('Y', 'N'))`

<a id="ITV_NEW_RECRT_MST"></a>

#### `ITV_NEW_RECRT_MST`

**채용 시즌** · 신입 채용 한 번이 한 줄. 지원자 · 일정 · 리포트 · 질문이 모두 시즌 아래에 있다

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `RECRT_ID` | 채용 시즌 ID | VARCHAR2(20 CHAR) | N | PK | NGR + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리(앞을 0으로 채움). 예 NGR2026120400000001. 만들 때 매기고 바꾸지 않는다 |
| 2 | `STAT` | 상태 | VARCHAR2(20 CHAR) | N |  | READY(면접 준비) · OPEN(면접 진행) · CLOSED(마감). 만들 때 READY. 면접 일정을 올리거나 고칠 때 바로 READY · OPEN 을 맞추고(시작일 전이거나 일정이 없으면 READY), 하루 한 번(00:10 과 서버가 뜬 직후) 날짜로 맞춘다: 종료일 다음 날 CLOSED(수정아이디 SYSTEM). 관리자가 직접 CLOSED 로 바꿀 수 있고(날짜는 그대로) 다시 열지 않는다. 마감하면 다시 만들기 예약을 비운다 |
| 3 | `RECRT_NM` | 채용 시즌 이름 | VARCHAR2(60 CHAR) | N |  | 예 "2026년 하반기 신입 채용". 60자까지. 지우지 않은 시즌끼리 겹치지 않는다(서버가 저장 전에 확인한다. DB 제약은 없다) |
| 4 | `INTV_STRT_DT` | 면접 시작일 | DATE | Y |  | 이 시즌 조 가운데 가장 이른 면접일. 면접 일정을 올리거나 고칠 때마다 서버가 다시 넣는다. 일정이 없으면 NULL. 관리자가 직접 마감해도 바꾸지 않는다(2026-12-15) |
| 5 | `INTV_END_DT` | 면접 종료일 | DATE | Y |  | 이 시즌 조 가운데 가장 늦은 면접일. 일정이 바뀔 때마다 다시 넣는다(관리자가 직접 마감해도 바꾸지 않는다). 다음 날 자동 마감, 이날 + 30일이 지나면 자동으로 지운다(일정 없이 마감했으면 마감한 날 + 30일). 일정이 없으면 NULL |
| 6 | `REG_ID` | 등록아이디 | VARCHAR2(75 CHAR) | N |  | 만든 관리자의 녹스아이디. 서버가 만든 기본 시즌은 SYSTEM |
| 7 | `REG_DT` | 등록일 | TIMESTAMP | N |  | 만든 때 |
| 8 | `UPD_ID` | 수정아이디 | VARCHAR2(75 CHAR) | N |  | 마지막으로 고친 관리자의 녹스아이디(마감 · 지우기 · 지원자 파일 올리기 · 면접 일정 올리기 · 조 고치기). 만들 때는 등록아이디와 같다. 자동 상태 바꾸기 · 자동 삭제 · 견본 넣기는 SYSTEM |
| 9 | `UPD_DT` | 수정일 | TIMESTAMP | N |  | 마지막으로 고친 때. 만들 때는 등록일과 같다 |
| 10 | `DEL_YN` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 지금 시즌, Y = 지운 시즌. 만들 때 N(기본값). 관리자가 지우거나, 마감한 시즌의 면접 종료일 + 30일(일정 없이 마감했으면 마감한 날 + 30일)이 지나면 서버가 Y 로 바꾼다(수정아이디 SYSTEM). 지울 때 다시 만들기 예약 세 칸도 비운다. 지운 사람 · 때는 수정아이디 · 수정일에 남는다. 그 아래 지원자 · 일정 · 질문 줄은 바꾸지 않는다 |

- 기본 키 `PK_ITV_NEW_RECRT_MST`: (`RECRT_ID`)
- 인덱스 `IX_ITV_NEW_RECRT_MST_01`: (STAT, INTV_END_DT)
- CHECK `CK_ITV_NEW_RECRT_MST_01`: `(DEL_YN IN ('Y', 'N'))`
- CHECK `CK_ITV_NEW_RECRT_MST_02`: `(REGEXP_LIKE(RECRT_ID, '^NGR[0-9]{16}$'))`
- CHECK `CK_ITV_NEW_RECRT_MST_03`: `(STAT IN ('READY', 'OPEN', 'CLOSED'))`

### 5.4 신입 리포트 · 질문

<a id="ITV_NEW_PRE_RPT"></a>

#### `ITV_NEW_PRE_RPT`

**신입 사전 리포트** · 지원자의 사전 리포트를 한 번 만든 것이 한 줄. 2026-12-24 부터 AI 를 지원자마다 한 번 부르는 작업의 상태(만드는 중 · 다시 시도 · 실패)를 들고, 내용은 면접 종류별 리포트(ITV_NEW_TYPE_RPT)에 있다. 다시 만들면 줄이 늘고 지금 쓰는 줄은 현재 여부 Y

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `PRE_RPT_ID` | 사전 리포트 ID | VARCHAR2(20 CHAR) | N | PK | NGP + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리(앞을 0으로 채움). 예 NGP2026120400000001. 만들 때 매기고 바꾸지 않는다 |
| 2 | `RECRT_ID` | 채용 시즌 ID | VARCHAR2(20 CHAR) | N | 참조 | → ITV_NEW_RECRT_MST.RECRT_ID(new-grad-db.md 3.1) |
| 3 | `APLCNT_NO` | 접수번호 | VARCHAR2(20 CHAR) | N |  | 신입 지원자 표와 (시즌, 접수번호) 글자로 잇는다(외래 키 없음, 2.3의 1번) |
| 4 | `CUR_YN` | 현재 여부 | VARCHAR2(1 CHAR) | N |  | 지금 쓰는 줄인가. 다 만든 줄만 Y 가 될 수 있다 |
| 5 | `GEN_STAT` | 생성 상태 | VARCHAR2(20 CHAR) | N |  | RUNNING(만드는 중) · RETRY(다시 시도 기다림) · SUCCEEDED(만들어짐) · FAILED(실패) |
| 6 | `CRT_CAUSE` | 만든 까닭 | VARCHAR2(30 CHAR) | N |  | FIRST(처음) · APPLICANT_INFO_CHANGED(지원자 정보가 바뀜) · MANUAL(사람이 다시 만들기를 누름) |
| 7 | `REGEN_NEED_YN` | 다시 만들기 필요 여부 | VARCHAR2(1 CHAR) | N |  | 다시 만들 것인가 |
| 8 | `ATMPT_CNT` | 시도 횟수 | NUMBER(3) | N |  | 이 한 번 만들기에 시도한 횟수. 시작할 때 1, 다시 시도할 때마다 1씩 는다. 최대는 서버 설정(임시 3번) |
| 9 | `LAST_ATMPT_DT` | 마지막 시도 일시 | TIMESTAMP | N |  | 마지막으로 시도를 시작한 때. 처음에는 등록일과 같다. 서버의 줄에서 차례를 기다리는 동안에는 맡은 서버가 주기적으로 새로 적는다(2026-12-25). 만드는 중이 오래 끝나지 않는 줄을 찾는 데 쓴다 |
| 10 | `NEXT_ATMPT_DT` | 다음 시도 일시 | TIMESTAMP | Y |  | 다음에 다시 시도할 때. 다시 시도 기다림(RETRY)일 때만 채운다 |
| 11 | `CONT` | 내용 | CLOB | Y |  | 2026-12-27 부터 만든 줄은 학력 · 경력 요약(JSON 하나: headline · career[label · text]. 지원자마다 AI 를 한 번 불러 만든다. 못 만들었으면 NULL). 2026-12-24 ~ 26 에 만든 줄은 늘 NULL(면접 종류마다의 내용은 ITV_NEW_TYPE_RPT 에 있다). 그전에 만든 줄은 사전 리포트 전체(JSON 하나: headline · keyPoints · strengths · checkPoints · timeline · excluded). 다 만들기 전 · 실패는 NULL |
| 12 | `FAIL_RSN` | 실패 까닭 | VARCHAR2(1000 CHAR) | Y |  | 다시 시도 기다림 · 실패면 마지막 오류. 다 만들면 NULL |
| 13 | `AI_MODEL_NM` | AI 모델 이름 | VARCHAR2(100 CHAR) | Y |  | 만들 때 쓴 모델. 다 만든 줄만 채운다(만드는 중 · 실패는 NULL) |
| 14 | `PROMPT_VER` | 지시문 판 | VARCHAR2(30 CHAR) | Y |  | 만들 때 쓴 지시문 판(서버가 정한 글자. 지금 new-agent-report-v1, 그전 common-report-v2). 다 만든 줄만 채운다(만드는 중 · 실패는 NULL) |
| 15 | `GEN_DT` | 생성 완료 일시 | TIMESTAMP | Y |  | 다 만든 때. 결과가 나오면 채운다 |
| 16 | `REG_ID` | 등록아이디 | VARCHAR2(75 CHAR) | N |  | 만들기를 누른 사람의 녹스아이디. 저녁 자동 생성은 SYSTEM |
| 17 | `REG_DT` | 등록일 | TIMESTAMP | N |  | 만들기 시작한 때 |
| 18 | `UPD_ID` | 수정아이디 | VARCHAR2(75 CHAR) | N |  | 마지막으로 고친 사람의 녹스아이디. 처음 넣을 때는 등록아이디와 같다. 다시 시도 · 상태 바꾸기 등 시스템이 고치면 SYSTEM |
| 19 | `UPD_DT` | 수정일 | TIMESTAMP | N |  | 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |
| 20 | `DEL_YN` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값) |

- 기본 키 `PK_ITV_NEW_PRE_RPT`: (`PRE_RPT_ID`)
- 참조(제약 없음): (RECRT_ID) → `ITV_NEW_RECRT_MST`(RECRT_ID)
- 인덱스 `IX_ITV_NEW_PRE_RPT_01`: (RECRT_ID, APLCNT_NO)
- 인덱스 `IX_ITV_NEW_PRE_RPT_02`: (GEN_STAT, NEXT_ATMPT_DT)
- CHECK `CK_ITV_NEW_PRE_RPT_01`: `(DEL_YN IN ('Y', 'N'))`
- CHECK `CK_ITV_NEW_PRE_RPT_02`: `(REGEXP_LIKE(PRE_RPT_ID, '^NGP[0-9]{16}$'))`
- CHECK `CK_ITV_NEW_PRE_RPT_03`: `(GEN_STAT IN ('RUNNING', 'RETRY', 'SUCCEEDED', 'FAILED'))`
- CHECK `CK_ITV_NEW_PRE_RPT_04`: `((GEN_STAT = 'RETRY' AND NEXT_ATMPT_DT IS NOT NULL) OR (GEN_STAT <> 'RETRY' AND NEXT_ATMPT_DT IS NULL))`
- CHECK `CK_ITV_NEW_PRE_RPT_05`: `(CUR_YN = 'N' OR GEN_STAT = 'SUCCEEDED')`
- CHECK `CK_ITV_NEW_PRE_RPT_06`: `(ATMPT_CNT >= 1)`
- CHECK `CK_ITV_NEW_PRE_RPT_07`: `(CRT_CAUSE IN ('FIRST', 'APPLICANT_INFO_CHANGED', 'MANUAL'))`
- CHECK `CK_ITV_NEW_PRE_RPT_08`: `(CUR_YN IN ('Y', 'N'))`
- CHECK `CK_ITV_NEW_PRE_RPT_09`: `(REGEN_NEED_YN IN ('Y', 'N'))`

<a id="ITV_NEW_QST_ASK"></a>

#### `ITV_NEW_QST_ASK`

**신입 물었음 표시** · 면접위원이 질문에 "물었음"을 표시한 것이 한 줄. 표시를 끄면 줄을 실제로 지운다

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `QST_ID` | 질문 ID | VARCHAR2(20 CHAR) | N | PK, 참조 | 물은 질문(준비된 질문 · 예상 꼬리 질문) → ITV_NEW_QST_DTL.QST_ID |
| 2 | `USR_ID` | 면접위원 녹스아이디 | VARCHAR2(75 CHAR) | N | PK | 누구의 표시인가. 그 면접의 면접위원만. 사내 유저 표 USERS.KNOX_ID 의 값(외래 키 없음) |
| 3 | `REG_ID` | 등록아이디 | VARCHAR2(75 CHAR) | N |  | 표시한 면접위원의 녹스아이디 |
| 4 | `REG_DT` | 등록일 | TIMESTAMP | N |  | 표시한 때 |
| 5 | `UPD_ID` | 수정아이디 | VARCHAR2(75 CHAR) | N |  | 등록아이디와 같다(표시는 고치지 않고, 끄면 줄을 지운다) |
| 6 | `UPD_DT` | 수정일 | TIMESTAMP | N |  | 등록일과 같다(표시는 고치지 않고, 끄면 줄을 지운다) |
| 7 | `DEL_YN` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | 늘 N(표시를 끄면 줄을 실제로 지운다. 공통 칸이라 둔다) |

- 기본 키 `PK_ITV_NEW_QST_ASK`: (`QST_ID`, `USR_ID`)
- 참조(제약 없음): (QST_ID) → `ITV_NEW_QST_DTL`(QST_ID)
- 인덱스 `IX_ITV_NEW_QST_ASK_01`: (USR_ID)
- CHECK `CK_ITV_NEW_QST_ASK_01`: `(DEL_YN IN ('Y', 'N'))`

<a id="ITV_NEW_QST_DTL"></a>

#### `ITV_NEW_QST_DTL`

**신입 면접 질문** · 묶음 안의 질문 하나 또는 예상 꼬리 질문 하나가 한 줄

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `QST_ID` | 질문 ID | VARCHAR2(20 CHAR) | N | PK | NGI + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리(앞을 0으로 채움). 예 NGI2026120400000001. 만들 때 매기고 바꾸지 않는다 |
| 2 | `QST_SET_ID` | 질문 묶음 ID | VARCHAR2(20 CHAR) | N | 참조 | 어느 묶음의 질문인가 → ITV_NEW_QST_MST.QST_SET_ID |
| 3 | `PRNT_QST_ID` | 위 질문 ID | VARCHAR2(20 CHAR) | Y | 참조 | 예상 꼬리 질문이면 위 질문 → ITV_NEW_QST_DTL.QST_ID. 준비된 질문은 NULL. 꼬리 질문이면 질문 유형 · 우선순위 · 대체 질문 · 첫 질문 지수 · 예상 답변 유형 · 평가 가이드 · 선정 근거는 비어 있다(CK_ITV_NEW_QST_DTL_08. 2026-12-15) |
| 4 | `QST_TYPE_ID` | 질문 유형 ID | VARCHAR2(20 CHAR) | Y | 참조 | 어느 질문 유형으로 만들었나 → ITV_QST_TYPE.QST_TYPE_ID(agent-db.md). 예상 꼬리 질문이나 질문 유형 없이 만든 질문은 NULL. 질문 유형을 지워도(지움 표시) 그대로 가리킨다 |
| 5 | `DFLT_QST_ID` | 기본 질문 ID | VARCHAR2(20 CHAR) | Y | 참조 | 페르소나 묶음의 줄이면 짝인 기본 묶음의 줄 → ITV_NEW_QST_DTL.QST_ID(2026-12-15). 순서 · 유형 · 확인할 점은 그 줄과 같고 글만 다르다. 그 밖에는 NULL |
| 6 | `COPY_FROM_QST_ID` | 옮겨 적은 원래 질문 ID | VARCHAR2(20 CHAR) | Y | 참조 | 고른 질문만 다시 만들 때 바탕 묶음에서 그대로 옮겨 적은 줄이면 그 줄 → ITV_NEW_QST_DTL.QST_ID. NULL = 이 묶음에서 AI가 만든 줄 |
| 7 | `FLBK_YN` | 대체 질문 여부 | VARCHAR2(1 CHAR) | N |  | 대체 질문인가(AI가 못 만들어 질문 유형의 대체 질문을 넣음) |
| 8 | `SEQ` | 순번 | NUMBER(3) | N |  | 준비된 질문은 묶음 안, 예상 꼬리 질문은 위 질문 안에서 1부터 |
| 9 | `QST_TYPE_NM` | 질문 유형 이름 | VARCHAR2(100 CHAR) | Y |  | 만든 때의 질문 유형 이름. 질문 유형을 고치거나 지워도 남는다 |
| 10 | `QST_TYPE_PRIO` | 질문 유형 우선순위 | NUMBER(10,0) | Y |  | 만든 때의 질문 유형 우선순위(화면의 "우선순위 n"). 예상 꼬리 질문이거나 질문 유형 없이 만들었으면 NULL |
| 11 | `QST_TXT` | 질문 글 | VARCHAR2(1000 CHAR) | N |  |  |
| 12 | `FIRST_QST_SCORE` | 첫 질문 지수 | NUMBER(3) | Y |  | 0 ~ 100. 면접의 첫 질문으로 얼마나 알맞은가(AI가 매김). 대체 질문이 아닌 준비된 질문만(옮겨 적은 줄 · 페르소나 줄은 원래 줄의 값), 그 밖에는 NULL(2026-12-15. v9 목업의 질문 상세). 새 Agent 로 만든 질문에는 없다(NULL. 2026-12-24) |
| 13 | `EXPT_ANS_TYPE` | 예상 답변 유형 | VARCHAR2(400 CHAR) | Y |  | AI가 쓴 줄들을 줄바꿈으로 잇는다(0 ~ 4줄). 대체 질문이 아닌 준비된 질문만(옮겨 적은 줄 · 페르소나 줄은 원래 줄의 값)(2026-12-15). 새 Agent 로 만든 질문에는 없다(NULL. 2026-12-24) |
| 14 | `EVAL_GUIDE` | 평가 가이드 | VARCHAR2(1000 CHAR) | Y |  | 답을 볼 기준을 줄바꿈으로 잇는다(0 ~ 4줄). 대체 질문이 아닌 준비된 질문만(옮겨 적은 줄 · 페르소나 줄은 원래 줄의 값)(2026-12-15). 새 Agent 로 만든 질문은 한 문단이다(2026-12-24) |
| 15 | `RATNL` | 선정 근거 | VARCHAR2(1000 CHAR) | Y |  | AI가 이 질문을 고른 까닭(새 Agent 의 rationale. 2026-12-24). 준비된 질문만(옮겨 적은 줄 · 페르소나 줄은 원래 줄의 값), 예상 꼬리 질문과 앞의 방식으로 만든 질문은 NULL |
| 16 | `REG_ID` | 등록아이디 | VARCHAR2(75 CHAR) | N |  | 만들기를 누른 사람의 녹스아이디. 저녁 자동 생성은 SYSTEM · 페르소나 묶음(과 그 질문)은 늘 SYSTEM |
| 17 | `REG_DT` | 등록일 | TIMESTAMP | N |  | 만들기 시작한 때 |
| 18 | `UPD_ID` | 수정아이디 | VARCHAR2(75 CHAR) | N |  | 마지막으로 고친 사람의 녹스아이디. 처음 넣을 때는 등록아이디와 같다. 다시 시도 · 상태 바꾸기 등 시스템이 고치면 SYSTEM |
| 19 | `UPD_DT` | 수정일 | TIMESTAMP | N |  | 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |
| 20 | `DEL_YN` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값) |

- 기본 키 `PK_ITV_NEW_QST_DTL`: (`QST_ID`)
- 참조(제약 없음): (QST_SET_ID) → `ITV_NEW_QST_MST`(QST_SET_ID)
- 참조(제약 없음): (PRNT_QST_ID) → `ITV_NEW_QST_DTL`(QST_ID)
- 참조(제약 없음): (COPY_FROM_QST_ID) → `ITV_NEW_QST_DTL`(QST_ID)
- 참조(제약 없음): (DFLT_QST_ID) → `ITV_NEW_QST_DTL`(QST_ID)
- 참조(제약 없음): (QST_TYPE_ID) → `ITV_QST_TYPE`(QST_TYPE_ID)
- 인덱스 `IX_ITV_NEW_QST_DTL_01`: (QST_SET_ID, PRNT_QST_ID, SEQ)
- 인덱스 `IX_ITV_NEW_QST_DTL_02`: (PRNT_QST_ID)
- 인덱스 `IX_ITV_NEW_QST_DTL_03`: (COPY_FROM_QST_ID)
- 인덱스 `IX_ITV_NEW_QST_DTL_04`: (DFLT_QST_ID)
- 인덱스 `IX_ITV_NEW_QST_DTL_05`: (QST_TYPE_ID)
- CHECK `CK_ITV_NEW_QST_DTL_01`: `(DEL_YN IN ('Y', 'N'))`
- CHECK `CK_ITV_NEW_QST_DTL_02`: `(REGEXP_LIKE(QST_ID, '^NGI[0-9]{16}$'))`
- CHECK `CK_ITV_NEW_QST_DTL_03`: `(FLBK_YN IN ('Y', 'N'))`
- CHECK `CK_ITV_NEW_QST_DTL_04`: `(SEQ >= 1)`
- CHECK `CK_ITV_NEW_QST_DTL_05`: `(PRNT_QST_ID IS NULL OR PRNT_QST_ID <> QST_ID)`
- CHECK `CK_ITV_NEW_QST_DTL_06`: `(FIRST_QST_SCORE IS NULL OR (FIRST_QST_SCORE BETWEEN 0 AND 100))`
- CHECK `CK_ITV_NEW_QST_DTL_07`: `(DFLT_QST_ID IS NULL OR DFLT_QST_ID <> QST_ID)`
- CHECK `CK_ITV_NEW_QST_DTL_08`: `(PRNT_QST_ID IS NULL OR (QST_TYPE_ID IS NULL AND QST_TYPE_NM IS NULL AND QST_TYPE_PRIO IS NULL AND FLBK_YN = 'N' AND FIRST_QST_SCORE IS NULL AND EXPT_ANS_TYPE IS NULL AND EVAL_GUIDE IS NULL AND RATNL IS NULL))`

<a id="ITV_NEW_QST_MST"></a>

#### `ITV_NEW_QST_MST`

**신입 질문 묶음** · 지원자 × 면접 종류의 질문을 한 번 만든 것이 한 줄(기본 묶음, 또는 페르소나마다 말투를 바꾼 페르소나 묶음). 질문 글은 질문 표에 있다

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `QST_SET_ID` | 질문 묶음 ID | VARCHAR2(20 CHAR) | N | PK | NGQ + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리(앞을 0으로 채움). 예 NGQ2026120400000001. 만들 때 매기고 바꾸지 않는다 |
| 2 | `RECRT_ID` | 채용 시즌 ID | VARCHAR2(20 CHAR) | N | 참조 | → ITV_NEW_RECRT_MST.RECRT_ID(new-grad-db.md 3.1) |
| 3 | `APLCNT_NO` | 접수번호 | VARCHAR2(20 CHAR) | N |  | 신입 지원자 표와 (시즌, 접수번호) 글자로 잇는다(외래 키 없음, 2.3의 1번) |
| 4 | `AGENT_ID` | 에이전트 ID | VARCHAR2(20 CHAR) | N | 참조 | 어느 에이전트(유형 × 면접 종류)로 만든 질문인가 → ITV_AGENT_MST.AGENT_ID(agent-db.md). 면접 일정과는 ITV_AGENT_MST.INTV_TYPE_CD 로 잇는다(2026-12-04 에이전트 설계: 신입에도 새 면접 종류를 더할 수 있어 면접 종류 코드 대신) |
| 5 | `PERSONA_ID` | 페르소나 ID | VARCHAR2(20 CHAR) | Y | 참조 | 만들 때 쓴 페르소나 → ITV_PERSONA_MST.PERSONA_ID(persona-db.md). NULL = 페르소나 없이(2026-12-15 부터 기본 묶음은 늘 NULL). 페르소나 묶음은 반드시 |
| 6 | `DFLT_QST_SET_ID` | 기본 묶음 ID | VARCHAR2(20 CHAR) | Y | 참조 | 페르소나 묶음이 말투를 바꾼 기본 묶음 → ITV_NEW_QST_MST.QST_SET_ID(2026-12-15). 페르소나 묶음만 채운다. NULL = 기본 묶음, 값이 있으면 페르소나 묶음 |
| 7 | `BASE_QST_SET_ID` | 바탕 묶음 ID | VARCHAR2(20 CHAR) | Y | 참조 | 고른 질문만 다시 만들 때 바탕 묶음 → ITV_NEW_QST_MST.QST_SET_ID. ALL 이면 NULL |
| 8 | `PRE_RPT_ID` | 사전 리포트 ID | VARCHAR2(20 CHAR) | Y | 참조 | 만들 때 쓴 사전 리포트 → ITV_NEW_PRE_RPT.PRE_RPT_ID. 리포트가 실패했으면 NULL |
| 9 | `TYPE_RPT_ID` | 면접 종류별 리포트 ID | VARCHAR2(20 CHAR) | Y | 참조 | 만들 때 쓴 면접 종류별 리포트 → ITV_NEW_TYPE_RPT.TYPE_RPT_ID. 없었거나 실패했으면 NULL(확인할 점 없이 만든 묶음) |
| 10 | `CUR_YN` | 현재 여부 | VARCHAR2(1 CHAR) | N |  | 지금 쓰는 줄인가. 다 만든 줄만 Y 가 될 수 있다 |
| 11 | `GEN_RSLT` | 생성 결과 | VARCHAR2(20 CHAR) | N |  | 상태 · 결과. RUNNING(만드는 중) · RETRY(다시 시도 기다림) · OK(정상) · SHORT(개수 부족) · FALLBACK(대체 질문이 들어감) · FAILED(실패) |
| 12 | `CRT_CAUSE` | 만든 까닭 | VARCHAR2(30 CHAR) | N |  | FIRST(처음) · APPLICANT_INFO_CHANGED(지원자 정보가 바뀜) · MANUAL(사람이 다시 만들기를 누름) |
| 13 | `REGEN_SCOPE` | 만든 범위 | VARCHAR2(20 CHAR) | N |  | ALL(전체. 처음 · 저녁 자동 생성 · 페르소나 묶음도) · SELECTED(고른 질문만 다시 만듦. 바탕 묶음이 꼭 있다) |
| 14 | `REGEN_NEED_YN` | 다시 만들기 필요 여부 | VARCHAR2(1 CHAR) | N |  | 다시 만들 것인가 |
| 15 | `TRGT_QST_CNT` | 목표 질문 수 | NUMBER(3) | N |  | 1~999. 만들기 시작할 때의 사용 중인 질문 유형 수 × 질문 준비의 질문 수를 적는다(2026-12-28 부터 질문 유형마다 그 수만큼 만든다. 사용 중인 유형이 없으면 질문 수 그대로) |
| 16 | `ATMPT_CNT` | 시도 횟수 | NUMBER(3) | N |  | 이 한 번 만들기에 시도한 횟수. 시작할 때 1, 다시 시도할 때마다 1씩 는다. 최대는 서버 설정(임시 3번) |
| 17 | `LAST_ATMPT_DT` | 마지막 시도 일시 | TIMESTAMP | N |  | 마지막으로 시도를 시작한 때. 처음에는 등록일과 같다. 서버의 줄에서 차례를 기다리는 동안에는 맡은 서버가 주기적으로 새로 적는다(2026-12-25). 만드는 중이 오래 끝나지 않는 줄을 찾는 데 쓴다 |
| 18 | `NEXT_ATMPT_DT` | 다음 시도 일시 | TIMESTAMP | Y |  | 다음에 다시 시도할 때. 다시 시도 기다림(RETRY)일 때만 채운다 |
| 19 | `FAIL_RSN` | 실패 까닭 | VARCHAR2(1000 CHAR) | Y |  | 다시 시도 기다림 · 실패는 마지막 오류. 다 만든 줄에도 개수 부족(SHORT) · 대체 질문(FALLBACK)의 까닭, 기본 질문이 그사이 바뀌어 쓰지 않는 페르소나 묶음의 까닭을 적는다. 그 밖에는 NULL |
| 20 | `AI_MODEL_NM` | AI 모델 이름 | VARCHAR2(100 CHAR) | Y |  | 만들 때 쓴 모델. 다 만든 줄만 채운다(만드는 중 · 실패는 NULL) |
| 21 | `PROMPT_VER` | 지시문 판 | VARCHAR2(30 CHAR) | Y |  | 새 Agent 가 만든 묶음은 기본 · 페르소나 묶음 모두 new-agent-questions-v1(서버가 정한 글자. 2026-12-24 앞의 줄은 questions-v2 · restyle-v1). 다 만든 줄만 채운다(만드는 중 · 실패는 NULL) |
| 22 | `GEN_DT` | 생성 완료 일시 | TIMESTAMP | Y |  | 다 만든 때. 결과가 나오면 채운다 |
| 23 | `REG_ID` | 등록아이디 | VARCHAR2(75 CHAR) | N |  | 만들기를 누른 사람의 녹스아이디. 저녁 자동 생성은 SYSTEM · 페르소나 묶음(과 그 질문)은 늘 SYSTEM |
| 24 | `REG_DT` | 등록일 | TIMESTAMP | N |  | 만들기 시작한 때 |
| 25 | `UPD_ID` | 수정아이디 | VARCHAR2(75 CHAR) | N |  | 마지막으로 고친 사람의 녹스아이디. 처음 넣을 때는 등록아이디와 같다. 다시 시도 · 상태 바꾸기 등 시스템이 고치면 SYSTEM |
| 26 | `UPD_DT` | 수정일 | TIMESTAMP | N |  | 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |
| 27 | `DEL_YN` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값) |

- 기본 키 `PK_ITV_NEW_QST_MST`: (`QST_SET_ID`)
- 참조(제약 없음): (RECRT_ID) → `ITV_NEW_RECRT_MST`(RECRT_ID)
- 참조(제약 없음): (PRE_RPT_ID) → `ITV_NEW_PRE_RPT`(PRE_RPT_ID)
- 참조(제약 없음): (TYPE_RPT_ID) → `ITV_NEW_TYPE_RPT`(TYPE_RPT_ID)
- 참조(제약 없음): (BASE_QST_SET_ID) → `ITV_NEW_QST_MST`(QST_SET_ID)
- 참조(제약 없음): (DFLT_QST_SET_ID) → `ITV_NEW_QST_MST`(QST_SET_ID)
- 참조(제약 없음): (PERSONA_ID) → `ITV_PERSONA_MST`(PERSONA_ID)
- 참조(제약 없음): (AGENT_ID) → `ITV_AGENT_MST`(AGENT_ID)
- 인덱스 `IX_ITV_NEW_QST_MST_01`: (RECRT_ID, AGENT_ID, APLCNT_NO)
- 인덱스 `IX_ITV_NEW_QST_MST_02`: (AGENT_ID)
- 인덱스 `IX_ITV_NEW_QST_MST_03`: (GEN_RSLT, NEXT_ATMPT_DT)
- 인덱스 `IX_ITV_NEW_QST_MST_04`: (PRE_RPT_ID)
- 인덱스 `IX_ITV_NEW_QST_MST_05`: (TYPE_RPT_ID)
- 인덱스 `IX_ITV_NEW_QST_MST_06`: (BASE_QST_SET_ID)
- 인덱스 `IX_ITV_NEW_QST_MST_07`: (PERSONA_ID)
- 인덱스 `IX_ITV_NEW_QST_MST_08`: (DFLT_QST_SET_ID)
- CHECK `CK_ITV_NEW_QST_MST_01`: `(DEL_YN IN ('Y', 'N'))`
- CHECK `CK_ITV_NEW_QST_MST_02`: `(REGEXP_LIKE(QST_SET_ID, '^NGQ[0-9]{16}$'))`
- CHECK `CK_ITV_NEW_QST_MST_03`: `(REGEN_SCOPE IN ('ALL', 'SELECTED'))`
- CHECK `CK_ITV_NEW_QST_MST_04`: `((REGEN_SCOPE = 'ALL' AND BASE_QST_SET_ID IS NULL) OR (REGEN_SCOPE = 'SELECTED' AND BASE_QST_SET_ID IS NOT NULL))`
- CHECK `CK_ITV_NEW_QST_MST_05`: `(TRGT_QST_CNT BETWEEN 1 AND 999)`
- CHECK `CK_ITV_NEW_QST_MST_06`: `(GEN_RSLT IN ('RUNNING', 'RETRY', 'OK', 'SHORT', 'FALLBACK', 'FAILED'))`
- CHECK `CK_ITV_NEW_QST_MST_07`: `((GEN_RSLT = 'RETRY' AND NEXT_ATMPT_DT IS NOT NULL) OR (GEN_RSLT <> 'RETRY' AND NEXT_ATMPT_DT IS NULL))`
- CHECK `CK_ITV_NEW_QST_MST_08`: `(CUR_YN = 'N' OR GEN_RSLT IN ('OK', 'SHORT', 'FALLBACK'))`
- CHECK `CK_ITV_NEW_QST_MST_09`: `(ATMPT_CNT >= 1)`
- CHECK `CK_ITV_NEW_QST_MST_10`: `(CRT_CAUSE IN ('FIRST', 'APPLICANT_INFO_CHANGED', 'MANUAL'))`
- CHECK `CK_ITV_NEW_QST_MST_11`: `(CUR_YN IN ('Y', 'N'))`
- CHECK `CK_ITV_NEW_QST_MST_12`: `(REGEN_NEED_YN IN ('Y', 'N'))`
- CHECK `CK_ITV_NEW_QST_MST_13`: `(REGEN_NEED_YN = 'N' OR DFLT_QST_SET_ID IS NULL)`
- CHECK `CK_ITV_NEW_QST_MST_14`: `(DFLT_QST_SET_ID IS NULL OR PERSONA_ID IS NOT NULL)`

<a id="ITV_NEW_TYPE_RPT"></a>

#### `ITV_NEW_TYPE_RPT`

**신입 면접 종류별 리포트** · 지원자 × 면접 종류의 핵심 이력 · 검증해야 할 내용을 한 번 만든 것이 한 줄(2026-12-24 전에는 요약 · 확인할 점). 사전 리포트의 AI 호출 한 번이 면접 종류마다 한 줄씩 채운다. 다시 만들면 줄이 는다

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `TYPE_RPT_ID` | 면접 종류별 리포트 ID | VARCHAR2(20 CHAR) | N | PK | NGK + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리(앞을 0으로 채움). 예 NGK2026121400000001 |
| 2 | `RECRT_ID` | 채용 시즌 ID | VARCHAR2(20 CHAR) | N | 참조 | → ITV_NEW_RECRT_MST.RECRT_ID |
| 3 | `APLCNT_NO` | 접수번호 | VARCHAR2(20 CHAR) | N |  | 신입 지원자 표와 (시즌, 접수번호) 글자로 잇는다(외래 키 없음) |
| 4 | `AGENT_ID` | 에이전트 ID | VARCHAR2(20 CHAR) | N | 참조 | 면접 종류 → ITV_AGENT_MST.AGENT_ID. 지원자 × 면접 종류마다 따로 만든다 |
| 5 | `PRE_RPT_ID` | 사전 리포트 ID | VARCHAR2(20 CHAR) | Y | 참조 | 만들 때 쓴 사전 리포트(공통 부분) → ITV_NEW_PRE_RPT.PRE_RPT_ID. 없었거나 실패했으면 NULL |
| 6 | `CUR_YN` | 현재 여부 | VARCHAR2(1 CHAR) | N |  | 지금 쓰는 줄인가. 다 만든 줄만 Y 가 될 수 있다. (시즌, 접수번호, 에이전트)마다 하나 |
| 7 | `GEN_STAT` | 생성 상태 | VARCHAR2(20 CHAR) | N |  | RUNNING(만드는 중) · RETRY(다시 시도 기다림) · SUCCEEDED(만들어짐) · FAILED(실패). 요약과 확인할 점이 모두 끝나야 SUCCEEDED |
| 8 | `CRT_CAUSE` | 만든 까닭 | VARCHAR2(30 CHAR) | N |  | FIRST(처음) · APPLICANT_INFO_CHANGED(지원자 정보가 바뀜) · MANUAL(사람이 다시 만들기를 누름) |
| 9 | `REGEN_NEED_YN` | 다시 만들기 필요 여부 | VARCHAR2(1 CHAR) | N |  | 다시 만들 것인가(지원자 정보가 바뀜) |
| 10 | `ATMPT_CNT` | 시도 횟수 | NUMBER(3) | N |  | 이 한 번 만들기에 시도한 횟수. 시작할 때 1, 다시 시도할 때마다 1씩 는다 |
| 11 | `LAST_ATMPT_DT` | 마지막 시도 일시 | TIMESTAMP | N |  | 마지막으로 시도를 시작한 때. 서버의 줄에서 차례를 기다리는 동안에는 맡은 서버가 주기적으로 새로 적는다(2026-12-25) |
| 12 | `NEXT_ATMPT_DT` | 다음 시도 일시 | TIMESTAMP | Y |  | 다음에 다시 시도할 때. 다시 시도 기다림(RETRY)일 때만 채운다 |
| 13 | `FAIL_RSN` | 실패 까닭 | VARCHAR2(1000 CHAR) | Y |  | 다시 시도 기다림 · 실패면 마지막 오류 |
| 14 | `SUMM_ITM` | 요약 | CLOB | Y |  | 화면의 경험기반 행동 · 역량 요약 / 전문지식 · 실무역량 요약. JSON 배열 [{ questionTypeId, questionTypeName, summary, sources[] }]: 질문 유형마다 하나, 질문을 고를 차례대로. 다 만들기 전 · 실패는 NULL(2026-12-15). 2026-12-24 부터 만든 줄은 늘 NULL(요약 칸이 없다) |
| 15 | `CHK_PNT` | 면접 중 핵심 검증사항 | CLOB | Y |  | 화면의 검증해야 할 내용. JSON 배열 [{ questionTypeId, questionTypeName, issue, reason, priority, evidence[{ source, quote }] }]: 우선순위가 높은 것부터(2026-12-24). 그전에 만든 줄은 [{ questionTypeId, questionTypeName, title, content }]. 다 만들기 전 · 실패는 NULL |
| 16 | `CARR_SUMM` | 학력 · 경력 요약 | CLOB | Y |  | 화면의 핵심 이력. JSON 배열 [{ title, summary, evidence[{ source, quote }] }](2026-12-24). 그전에 만든 줄은 그 면접 종류에서 볼 학력 · 경력 요약 JSON { headline, text }. 다 만들기 전 · 실패는 NULL |
| 17 | `AI_MODEL_NM` | AI 모델 이름 | VARCHAR2(100 CHAR) | Y |  | 만들 때 쓴 모델. 다 만든 줄만 채운다(만드는 중 · 실패는 NULL) |
| 18 | `PROMPT_VER` | 지시문 판 | VARCHAR2(30 CHAR) | Y |  | 서버가 정한 글자(지금 new-agent-report-v1, 그전 kind-report-v4). Agent 를 부르기 직전에 넣는다. 그 전에 실패했으면 NULL |
| 19 | `GEN_DT` | 생성 완료 일시 | TIMESTAMP | Y |  | 다 만든 때. 결과가 나오면 채운다 |
| 20 | `REG_ID` | 등록아이디 | VARCHAR2(75 CHAR) | N |  | 만들기를 누른 사람의 녹스아이디. 저녁 자동 생성은 SYSTEM |
| 21 | `REG_DT` | 등록일 | TIMESTAMP | N |  | 만들기 시작한 때 |
| 22 | `UPD_ID` | 수정아이디 | VARCHAR2(75 CHAR) | N |  | 마지막으로 고친 사람의 녹스아이디. 처음 넣을 때는 등록아이디와 같다. 다시 시도 · 상태 바꾸기 등 시스템이 고치면 SYSTEM |
| 23 | `UPD_DT` | 수정일 | TIMESTAMP | N |  | 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |
| 24 | `DEL_YN` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값) |

- 기본 키 `PK_ITV_NEW_TYPE_RPT`: (`TYPE_RPT_ID`)
- 참조(제약 없음): (RECRT_ID) → `ITV_NEW_RECRT_MST`(RECRT_ID)
- 참조(제약 없음): (AGENT_ID) → `ITV_AGENT_MST`(AGENT_ID)
- 참조(제약 없음): (PRE_RPT_ID) → `ITV_NEW_PRE_RPT`(PRE_RPT_ID)
- 인덱스 `IX_ITV_NEW_TYPE_RPT_01`: (RECRT_ID, APLCNT_NO)
- 인덱스 `IX_ITV_NEW_TYPE_RPT_02`: (AGENT_ID)
- 인덱스 `IX_ITV_NEW_TYPE_RPT_03`: (PRE_RPT_ID)
- 인덱스 `IX_ITV_NEW_TYPE_RPT_04`: (GEN_STAT, NEXT_ATMPT_DT)
- CHECK `CK_ITV_NEW_TYPE_RPT_01`: `(DEL_YN IN ('Y', 'N'))`
- CHECK `CK_ITV_NEW_TYPE_RPT_02`: `(REGEXP_LIKE(TYPE_RPT_ID, '^NGK[0-9]{16}$'))`
- CHECK `CK_ITV_NEW_TYPE_RPT_03`: `(GEN_STAT IN ('RUNNING', 'RETRY', 'SUCCEEDED', 'FAILED'))`
- CHECK `CK_ITV_NEW_TYPE_RPT_04`: `((GEN_STAT = 'RETRY' AND NEXT_ATMPT_DT IS NOT NULL) OR (GEN_STAT <> 'RETRY' AND NEXT_ATMPT_DT IS NULL))`
- CHECK `CK_ITV_NEW_TYPE_RPT_05`: `(CUR_YN = 'N' OR GEN_STAT = 'SUCCEEDED')`
- CHECK `CK_ITV_NEW_TYPE_RPT_06`: `(ATMPT_CNT >= 1)`
- CHECK `CK_ITV_NEW_TYPE_RPT_07`: `(CRT_CAUSE IN ('FIRST', 'APPLICANT_INFO_CHANGED', 'MANUAL'))`
- CHECK `CK_ITV_NEW_TYPE_RPT_08`: `(CUR_YN IN ('Y', 'N'))`
- CHECK `CK_ITV_NEW_TYPE_RPT_09`: `(REGEN_NEED_YN IN ('Y', 'N'))`

### 5.5 경력 지원자 · 가져오기 · JD

<a id="ITV_EXP_APLCNT_ACT"></a>

#### `ITV_EXP_APLCNT_ACT`

**경력 면담지원활동** · 지원자당 여러 줄. 채용 과정의 면담 · 지원 활동 기록

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `APLCNT_NO` | 지원자ID | VARCHAR2(20 CHAR) | N | PK | 채용 시스템이 지원 한 건마다 새로 만든다(같은 사람이 다시 지원해도 새 ID. 2026-12-05 사용자) |
| 2 | `SEQ` | 순번 | NUMBER(10,0) | N | PK | 뷰가 준 값. 없거나 그 지원자 안에서 겹치면 서버가 이어서 매긴다 |
| 3 | `ACT_TYPE` | 활동구분 | VARCHAR2(30 CHAR) | Y |  | 면담 · 지원활동 등 |
| 4 | `ACT_NM` | 활동명 | VARCHAR2(200 CHAR) | Y |  |  |
| 5 | `STRT_DT` | 활동기간 시작 | TIMESTAMP | Y |  |  |
| 6 | `END_DT` | 활동기간 종료 | TIMESTAMP | Y |  | 받은 날 그대로 |
| 7 | `ACT_DTL` | 활동내용 | CLOB | Y |  |  |
| 8 | `REG_ID` | 등록아이디 | VARCHAR2(75 CHAR) | N |  | 불러오기를 누른 관리자의 녹스아이디. 작업이 불러왔으면 SYSTEM |
| 9 | `REG_DT` | 등록일 | TIMESTAMP | N |  | 넣은 때 |
| 10 | `UPD_ID` | 수정아이디 | VARCHAR2(75 CHAR) | N |  | 마지막으로 고친 사람의 녹스아이디(작업이면 SYSTEM). 처음 넣을 때는 등록아이디와 같다 |
| 11 | `UPD_DT` | 수정일 | TIMESTAMP | N |  | 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |
| 12 | `DEL_YN` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다 |

- 기본 키 `PK_ITV_EXP_APLCNT_ACT`: (`APLCNT_NO`, `SEQ`)
- CHECK `CK_ITV_EXP_APLCNT_ACT_01`: `(DEL_YN IN ('Y', 'N'))`

<a id="ITV_EXP_APLCNT_ATCH"></a>

#### `ITV_EXP_APLCNT_ATCH`

**경력 첨부파일** · 첨부파일 하나가 한 줄. 파일 정보와 마지막 글 추출 결과

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `ATCH_ID` | 첨부파일 ID | VARCHAR2(20 CHAR) | N | PK | EXA + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리. 예 EXA2026120500000001. 시퀀스 ITV_EXP_SEQ |
| 2 | `APLCNT_NO` | 지원자ID | VARCHAR2(20 CHAR) | N |  | 채용 시스템이 지원 한 건마다 새로 만든다(같은 사람이 다시 지원해도 새 ID. 2026-12-05 사용자) |
| 3 | `SEQ` | 순번 | NUMBER(10,0) | N |  | 뷰가 준 값. 0 이하이거나 그 지원자 안에서 겹치는 줄은 받지 않는다 |
| 4 | `DOC_TYPE` | 문서유형 | VARCHAR2(30 CHAR) | Y |  | 이력서 · 경력기술서 · 포트폴리오 등 |
| 5 | `FILE_TYPE` | 원본 형식 | VARCHAR2(20 CHAR) | N |  | WORD(doc · docx) · PPT(ppt · pptx) · PDF · IMAGE(jpg · jpeg · png) · OTHER. 파일명의 확장자로 정한다 |
| 6 | `EXTR_STAT` | 추출 상태 | VARCHAR2(20 CHAR) | N |  | WAITING(받기 전) · DOWNLOAD_FAILED(받기 실패) · RUNNING(추출 중) · OK(정상) · LOW(글자 적음) · FAILED(추출 실패) |
| 7 | `EXTR_MTHD` | 추출 방법 | VARCHAR2(10 CHAR) | Y |  | TEXT(텍스트 추출) · OCR. 추출을 시작하기 전에는 NULL |
| 8 | `SRC_FILE_KEY` | 원본 파일 키 | VARCHAR2(200 CHAR) | N |  | 원본을 받을 때 파일 API 에 넘기는 뷰의 file_key(200자까지. 길이는 실제 뷰를 받고 맞춘다). 비어 있으면 지원자ID/순번 |
| 9 | `FILE_NM` | 파일명 | VARCHAR2(255 CHAR) | N |  |  |
| 10 | `FILE_SIZE` | 파일크기 | NUMBER(19,0) | Y |  | byte. 뷰가 준 값 |
| 11 | `STRG_PATH` | 저장 위치 | VARCHAR2(500 CHAR) | Y |  | 파일 저장소 안의 원본 위치. 받기 전 · 받기 실패면 NULL |
| 12 | `EXTR_TXT` | 뽑힌 글 | CLOB | Y |  | 사람이 고치지 않는다(2026-11-27 사용자 결정) |
| 13 | `FAIL_RSN` | 실패 까닭 | VARCHAR2(1000 CHAR) | Y |  | 받기 실패 · 추출 실패 · 글자 적음의 까닭. 다시 추출이 앞만 못해 앞의 글을 그대로 둔 때에도 적는다(그때 상태는 OK · LOW. 2026-12-16) |
| 14 | `EXTR_RND` | 추출 회차 | NUMBER(5) | N |  | 처음 1, 화면에서 다시 추출을 누를 때마다 1씩 늘린다(원본이 없으면 파일부터 다시 받는다) |
| 15 | `EXTR_TXT_RND` | 글 추출 회차 | NUMBER(5) | Y |  | 지금 글(EXTR_TXT)을 처음 뽑은 회차. 글이 없으면 NULL. 다시 추출한 글이 앞과 같으면 그대로 둔다(사전 리포트가 쓴 글이 바뀌었는지 견줄 때 쓴다. 2026-12-16) |
| 16 | `LAST_ATMPT_DT` | 마지막 시도 일시 | TIMESTAMP | Y |  | 마지막으로 받기 · 추출을 시작한 때. 받기 전이거나 순서를 기다리면 NULL(다시 추출을 누르면 NULL 로 되돌린다). 시작한 뒤 오래 멈춘 줄은 실패로 돌리고, 시작하지 못한 줄은 다시 맡긴다 |
| 17 | `EXTR_DT` | 추출 종료 일시 | TIMESTAMP | Y |  | 마지막 받기 · 추출이 끝난 때(받기 실패 · 멈춤 처리 포함) |
| 18 | `REG_ID` | 등록아이디 | VARCHAR2(75 CHAR) | N |  | 불러오기를 누른 관리자의 녹스아이디. 작업이 불러왔으면 SYSTEM |
| 19 | `REG_DT` | 등록일 | TIMESTAMP | N |  | 넣은 때 |
| 20 | `UPD_ID` | 수정아이디 | VARCHAR2(75 CHAR) | N |  | 마지막으로 고친 사람의 녹스아이디(작업이면 SYSTEM). 처음 넣을 때는 등록아이디와 같다 |
| 21 | `UPD_DT` | 수정일 | TIMESTAMP | N |  | 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |
| 22 | `DEL_YN` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다 |

- 기본 키 `PK_ITV_EXP_APLCNT_ATCH`: (`ATCH_ID`)
- 인덱스 `IX_ITV_EXP_APLCNT_ATCH_03`: (APLCNT_NO, SEQ)
- 인덱스 `IX_ITV_EXP_APLCNT_ATCH_01`: (APLCNT_NO)
- 인덱스 `IX_ITV_EXP_APLCNT_ATCH_02`: (EXTR_STAT, LAST_ATMPT_DT)
- CHECK `CK_ITV_EXP_APLCNT_ATCH_01`: `(DEL_YN IN ('Y', 'N'))`
- CHECK `CK_ITV_EXP_APLCNT_ATCH_02`: `(REGEXP_LIKE(ATCH_ID, '^EXA[0-9]{16}$'))`
- CHECK `CK_ITV_EXP_APLCNT_ATCH_03`: `(FILE_TYPE IN ('WORD', 'PPT', 'PDF', 'IMAGE', 'OTHER'))`
- CHECK `CK_ITV_EXP_APLCNT_ATCH_04`: `(EXTR_STAT IN ('WAITING', 'DOWNLOAD_FAILED', 'RUNNING', 'OK', 'LOW', 'FAILED'))`
- CHECK `CK_ITV_EXP_APLCNT_ATCH_05`: `(EXTR_MTHD IS NULL OR EXTR_MTHD IN ('TEXT', 'OCR'))`
- CHECK `CK_ITV_EXP_APLCNT_ATCH_06`: `(EXTR_RND >= 1)`
- CHECK `CK_ITV_EXP_APLCNT_ATCH_07`: `(EXTR_STAT IN ('WAITING', 'DOWNLOAD_FAILED') OR STRG_PATH IS NOT NULL)`

<a id="ITV_EXP_APLCNT_EDU"></a>

#### `ITV_EXP_APLCNT_EDU`

**경력 학력** · 지원자당 여러 줄

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `APLCNT_NO` | 지원자ID | VARCHAR2(20 CHAR) | N | PK | 채용 시스템이 지원 한 건마다 새로 만든다(같은 사람이 다시 지원해도 새 ID. 2026-12-05 사용자) |
| 2 | `SEQ` | 순번 | NUMBER(10,0) | N | PK | 뷰가 준 값. 없거나 그 지원자 안에서 겹치면 서버가 이어서 매긴다 |
| 3 | `EDU_LVL` | 학력 구분 | VARCHAR2(30 CHAR) | Y |  | 학사 · 석사 · 박사 · 석박사통합 등 받은 글자 그대로(유형을 정할 때 박사 · 석박사통합 · 석사를 본다. 실제 글자는 뷰를 받고 맞춘다) |
| 4 | `FINAL_EDU_YN` | 최종학력 여부 | VARCHAR2(1 CHAR) | Y |  | Y · N(다른 값은 NULL) |
| 5 | `INTG_PHD_YN` | 석박사통합 여부 | VARCHAR2(1 CHAR) | Y |  | Y · N(다른 값은 NULL). Y 면 유형을 정할 때 박사로 본다 |
| 6 | `SCHL_NM` | 학교명 | VARCHAR2(100 CHAR) | Y |  |  |
| 7 | `SCHL_LOC` | 소재지 | VARCHAR2(100 CHAR) | Y |  | 뷰의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다) |
| 8 | `MAJOR_FIELD` | 전공계열 | VARCHAR2(50 CHAR) | Y |  |  |
| 9 | `MAJOR_NM` | 전공 | VARCHAR2(100 CHAR) | Y |  |  |
| 10 | `ADMS_DT` | 입학일 | TIMESTAMP | Y |  | 그 날 00:00 |
| 11 | `GRDT_DT` | 졸업일 | TIMESTAMP | Y |  | 받은 날 그대로 |
| 12 | `GRDT_STAT` | 졸업여부 | VARCHAR2(20 CHAR) | Y |  | 졸업 · 수료 · 재학 · 중퇴. 받은 글자 그대로. 유형 판정은 "졸업"만 인정한다 |
| 13 | `ADVSR` | 지도교수 | VARCHAR2(50 CHAR) | Y |  |  |
| 14 | `ADVSR_ENC` | 지도교수 암호문 | VARCHAR2(300 CHAR) | Y |  | ADVSR 을 암호화한 값(열쇠가 있으면 되돌린다). 지금은 늘 NULL: 사내에서 암호화를 붙일 때 채우고, 그 뒤 평문 칸 ADVSR 을 지운다(2026-12-17) |
| 15 | `ADVSR_HASH` | 지도교수 해시 | VARCHAR2(300 CHAR) | Y |  | ADVSR 의 해시 값(되돌릴 수 없다). 같은 값을 찾을 때 쓴다. 지금은 늘 NULL: 사내에서 암호화를 붙일 때 채운다(2026-12-17) |
| 16 | `LAB_NM` | 연구실 | VARCHAR2(100 CHAR) | Y |  |  |
| 17 | `REG_ID` | 등록아이디 | VARCHAR2(75 CHAR) | N |  | 불러오기를 누른 관리자의 녹스아이디. 작업이 불러왔으면 SYSTEM |
| 18 | `REG_DT` | 등록일 | TIMESTAMP | N |  | 넣은 때 |
| 19 | `UPD_ID` | 수정아이디 | VARCHAR2(75 CHAR) | N |  | 마지막으로 고친 사람의 녹스아이디(작업이면 SYSTEM). 처음 넣을 때는 등록아이디와 같다 |
| 20 | `UPD_DT` | 수정일 | TIMESTAMP | N |  | 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |
| 21 | `DEL_YN` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다 |

- 기본 키 `PK_ITV_EXP_APLCNT_EDU`: (`APLCNT_NO`, `SEQ`)
- CHECK `CK_ITV_EXP_APLCNT_EDU_01`: `(DEL_YN IN ('Y', 'N'))`
- CHECK `CK_ITV_EXP_APLCNT_EDU_02`: `(FINAL_EDU_YN IS NULL OR FINAL_EDU_YN IN ('Y', 'N'))`
- CHECK `CK_ITV_EXP_APLCNT_EDU_03`: `(INTG_PHD_YN IS NULL OR INTG_PHD_YN IN ('Y', 'N'))`

<a id="ITV_EXP_APLCNT_IMP"></a>

#### `ITV_EXP_APLCNT_IMP`

**경력 불러오기 기록** · 채용 시스템 뷰에서 지원자 정보 또는 면접 일정을 한 번 받은 것이 한 줄(버튼 또는 매일 작업. 한 번 누르면 두 줄). 받은 수와 성공 · 실패

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `IMP_ID` | 불러오기 기록 ID | VARCHAR2(20 CHAR) | N | PK | EXI + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리. 예 EXI2026120500000001. 시퀀스 ITV_EXP_SEQ |
| 2 | `IMP_TYPE` | 불러오기 종류 | VARCHAR2(20 CHAR) | N |  | APPLICANT(지원자 정보 받기) · SCHEDULE(면접 일정 받기). 둘은 따로 돌고 따로 성공 · 실패한다(2026-12-17) |
| 3 | `IMP_STAT` | 불러오기 상태 | VARCHAR2(20 CHAR) | N |  | 결과 RUNNING(불러오는 중) · SUCCEEDED(성공) · FAILED(실패) |
| 4 | `FAIL_RSN` | 실패 까닭 | VARCHAR2(1000 CHAR) | Y |  | 뷰에 연결하지 못함 등 |
| 5 | `RCV_APLCNT_CNT` | 받은 지원자 수 | NUMBER(10,0) | Y |  | 채용 시스템에서 읽은 지원자 수(기준일이 읽는 범위 안인 지원자). 면접 일정 받기면 NULL |
| 6 | `NEW_APLCNT_CNT` | 새로 받은 지원자 수 | NUMBER(10,0) | Y |  |  |
| 7 | `UPD_APLCNT_CNT` | 수정된 지원자 수 | NUMBER(10,0) | Y |  | 받은 내용이 우리가 받아 둔 것과 달라 지우고 새로 만든 지원자 수(2026-12-17) |
| 8 | `EXIST_APLCNT_CNT` | 건너뛴 지원자 수 | NUMBER(10,0) | Y |  | 우리 쪽에 이미 있고 바뀐 것이 없어(또는 면접일이 지났거나 면접을 시작해) 건너뛴 지원자 수 |
| 9 | `NOTYPE_APLCNT_CNT` | 유형 없는 지원자 수 | NUMBER(10,0) | Y |  | 유형을 정할 수 없는 지원자 수(화면 알림 "유형을 정할 수 없는 지원자 N명") |
| 10 | `NEW_ATCH_CNT` | 새 첨부파일 수 | NUMBER(10,0) | Y |  | 새로 받은 지원자의 첨부파일 목록 수와 수정된 지원자의 넣은 · 바뀐 · 지운 첨부파일 수(원본은 트랜잭션 뒤에 받는다) |
| 11 | `RCV_SCHD_CNT` | 받은 면접 일정 수 | NUMBER(10,0) | Y |  | 면접일이 받는 날이거나 그 뒤인 일정. 지원자 정보 받기면 NULL |
| 12 | `SCHD_ALERT_CNT` | 일정 알림 수 | NUMBER(10,0) | Y |  | 그때 지우지 않은 면접 일정 가운데 맞춘 결과가 MATCHED 가 아닌 수 |
| 13 | `FIN_DT` | 완료 일시 | TIMESTAMP | Y |  | 끝난 때. 불러오는 중이면 NULL |
| 14 | `REG_ID` | 등록아이디 | VARCHAR2(75 CHAR) | N |  | 불러오기를 누른 관리자의 녹스아이디. 작업이 불러왔으면 SYSTEM |
| 15 | `REG_DT` | 등록일 | TIMESTAMP | N |  | 넣은 때 |
| 16 | `UPD_ID` | 수정아이디 | VARCHAR2(75 CHAR) | N |  | 마지막으로 고친 사람의 녹스아이디(작업이면 SYSTEM). 처음 넣을 때는 등록아이디와 같다 |
| 17 | `UPD_DT` | 수정일 | TIMESTAMP | N |  | 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |
| 18 | `DEL_YN` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다 |

- 기본 키 `PK_ITV_EXP_APLCNT_IMP`: (`IMP_ID`)
- 인덱스 `IX_ITV_EXP_APLCNT_IMP_01`: (REG_DT)
- CHECK `CK_ITV_EXP_APLCNT_IMP_01`: `(DEL_YN IN ('Y', 'N'))`
- CHECK `CK_ITV_EXP_APLCNT_IMP_02`: `(REGEXP_LIKE(IMP_ID, '^EXI[0-9]{16}$'))`
- CHECK `CK_ITV_EXP_APLCNT_IMP_03`: `(IMP_STAT IN ('RUNNING', 'SUCCEEDED', 'FAILED'))`
- CHECK `CK_ITV_EXP_APLCNT_IMP_04`: `((IMP_STAT = 'RUNNING' AND FIN_DT IS NULL) OR (IMP_STAT <> 'RUNNING' AND FIN_DT IS NOT NULL))`
- CHECK `CK_ITV_EXP_APLCNT_IMP_05`: `(IMP_TYPE IN ('APPLICANT', 'SCHEDULE'))`

<a id="ITV_EXP_APLCNT_IMP_RSLT"></a>

#### `ITV_EXP_APLCNT_IMP_RSLT`

**경력 불러오기 결과** · 불러오기 한 번 × 그때 뷰에 있던 지원자 한 명이 한 줄(새로 받음 · 이미 있음)

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `IMP_ID` | 불러오기 기록 ID | VARCHAR2(20 CHAR) | N | PK, 참조 | 어느 불러오기인가 → ITV_EXP_APLCNT_IMP.IMP_ID |
| 2 | `APLCNT_NO` | 지원자ID | VARCHAR2(20 CHAR) | N | PK | 채용 시스템이 지원 한 건마다 새로 만든다(같은 사람이 다시 지원해도 새 ID. 2026-12-05 사용자) |
| 3 | `RSLT_CD` | 결과 코드 | VARCHAR2(20 CHAR) | N |  | NEW(새로 받음) · UPDATED(받은 내용이 달라 지우고 새로 만듦. 2026-12-17) · EXISTS(내용이 같거나 면접일이 지나 · 면접을 시작해 건너뜀) |
| 4 | `APLCNT_TYPE` | 유형 코드 | VARCHAR2(30 CHAR) | Y |  | NEW · UPDATED 이면 그때 정한 유형(없으면 NULL). EXISTS 이면 NULL |
| 5 | `APLCNT_NM` | 지원자 이름 | VARCHAR2(50 CHAR) | Y |  | 그때 뷰의 이름(50자까지). 화면의 불러오기 결과에는 NEW 줄만 보인다(2026-12-07) |
| 6 | `APLCNT_NM_ENC` | 지원자 이름 암호문 | VARCHAR2(300 CHAR) | Y |  | APLCNT_NM 을 암호화한 값(열쇠가 있으면 되돌린다). 지금은 늘 NULL: 사내에서 암호화를 붙일 때 채우고, 그 뒤 평문 칸 APLCNT_NM 을 지운다(2026-12-17) |
| 7 | `APLCNT_NM_HASH` | 지원자 이름 해시 | VARCHAR2(300 CHAR) | Y |  | APLCNT_NM 의 해시 값(되돌릴 수 없다). 같은 값을 찾을 때 쓴다. 지금은 늘 NULL: 사내에서 암호화를 붙일 때 채운다(2026-12-17) |
| 8 | `REG_ID` | 등록아이디 | VARCHAR2(75 CHAR) | N |  | 불러오기를 누른 관리자의 녹스아이디. 작업이 불러왔으면 SYSTEM |
| 9 | `REG_DT` | 등록일 | TIMESTAMP | N |  | 넣은 때 |
| 10 | `UPD_ID` | 수정아이디 | VARCHAR2(75 CHAR) | N |  | 마지막으로 고친 사람의 녹스아이디(작업이면 SYSTEM). 처음 넣을 때는 등록아이디와 같다 |
| 11 | `UPD_DT` | 수정일 | TIMESTAMP | N |  | 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |
| 12 | `DEL_YN` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다 |

- 기본 키 `PK_ITV_EXP_APLCNT_IMP_RSLT`: (`IMP_ID`, `APLCNT_NO`)
- 참조(제약 없음): (IMP_ID) → `ITV_EXP_APLCNT_IMP`(IMP_ID)
- 인덱스 `IX_ITV_EXP_APLCNT_IMP_RSLT_01`: (APLCNT_NO)
- CHECK `CK_ITV_EXP_APLCNT_IMP_RSLT_01`: `(DEL_YN IN ('Y', 'N'))`
- CHECK `CK_ITV_EXP_APLCNT_IMP_RSLT_02`: `(RSLT_CD IN ('NEW', 'UPDATED', 'EXISTS'))`
- CHECK `CK_ITV_EXP_APLCNT_IMP_RSLT_03`: `(RSLT_CD IN ('NEW', 'UPDATED') OR APLCNT_TYPE IS NULL)`

<a id="ITV_EXP_APLCNT_LANG_CERT"></a>

#### `ITV_EXP_APLCNT_LANG_CERT`

**경력 어학자격** · 지원자당 여러 줄

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `APLCNT_NO` | 지원자ID | VARCHAR2(20 CHAR) | N | PK | 채용 시스템이 지원 한 건마다 새로 만든다(같은 사람이 다시 지원해도 새 ID. 2026-12-05 사용자) |
| 2 | `SEQ` | 순번 | NUMBER(10,0) | N | PK | 뷰가 준 값. 없거나 그 지원자 안에서 겹치면 서버가 이어서 매긴다 |
| 3 | `CTGR` | 구분 | VARCHAR2(20 CHAR) | Y |  | 어학 · 자격증 |
| 4 | `CERT_NM` | 종류 | VARCHAR2(100 CHAR) | Y |  | TOEIC, OPIc 등 |
| 5 | `LANG` | 언어 | VARCHAR2(30 CHAR) | Y |  |  |
| 6 | `GRD_SCORE` | 등급점수 | VARCHAR2(30 CHAR) | Y |  | 등급 · 점수 섞임. 예 900 / IH |
| 7 | `REG_ID` | 등록아이디 | VARCHAR2(75 CHAR) | N |  | 불러오기를 누른 관리자의 녹스아이디. 작업이 불러왔으면 SYSTEM |
| 8 | `REG_DT` | 등록일 | TIMESTAMP | N |  | 넣은 때 |
| 9 | `UPD_ID` | 수정아이디 | VARCHAR2(75 CHAR) | N |  | 마지막으로 고친 사람의 녹스아이디(작업이면 SYSTEM). 처음 넣을 때는 등록아이디와 같다 |
| 10 | `UPD_DT` | 수정일 | TIMESTAMP | N |  | 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |
| 11 | `DEL_YN` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다 |

- 기본 키 `PK_ITV_EXP_APLCNT_LANG_CERT`: (`APLCNT_NO`, `SEQ`)
- CHECK `CK_ITV_EXP_APLCNT_LANG_CERT_01`: `(DEL_YN IN ('Y', 'N'))`

<a id="ITV_EXP_APLCNT_MOTV"></a>

#### `ITV_EXP_APLCNT_MOTV`

**경력 지원동기** · 지원자당 여러 줄(문항 하나가 한 줄). 지금은 저장하고 건수만 센다(나중에 질문을 만들 때 쓸 예정)

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `APLCNT_NO` | 지원자ID | VARCHAR2(20 CHAR) | N | PK | 채용 시스템이 지원 한 건마다 새로 만든다(같은 사람이 다시 지원해도 새 ID. 2026-12-05 사용자) |
| 2 | `SEQ` | 순번 | NUMBER(10,0) | N | PK | 원본에 없어 받은 순서대로 1부터 우리가 붙인다. 이 표를 가리키는 표가 없어 불러올 때마다 바뀌어도 된다 |
| 3 | `ITM_NM` | 항목 | VARCHAR2(200 CHAR) | Y |  | 문항 제목(예 지원 동기) |
| 4 | `CONT` | 내용 | CLOB | Y |  | 지원자가 쓴 글. 받은 그대로 둔다. 지금은 저장하고 건수만 센다. 나중에 질문을 만들 때 쓸 예정이다(지금은 화면 · AI 로 가지 않는다) |
| 5 | `REG_ID` | 등록아이디 | VARCHAR2(75 CHAR) | N |  | 불러오기를 누른 관리자의 녹스아이디. 작업이 불러왔으면 SYSTEM |
| 6 | `REG_DT` | 등록일 | TIMESTAMP | N |  | 넣은 때 |
| 7 | `UPD_ID` | 수정아이디 | VARCHAR2(75 CHAR) | N |  | 마지막으로 고친 사람의 녹스아이디(작업이면 SYSTEM). 처음 넣을 때는 등록아이디와 같다 |
| 8 | `UPD_DT` | 수정일 | TIMESTAMP | N |  | 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |
| 9 | `DEL_YN` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다 |

- 기본 키 `PK_ITV_EXP_APLCNT_MOTV`: (`APLCNT_NO`, `SEQ`)
- CHECK `CK_ITV_EXP_APLCNT_MOTV_01`: `(DEL_YN IN ('Y', 'N'))`

<a id="ITV_EXP_APLCNT_MST"></a>

#### `ITV_EXP_APLCNT_MST`

**경력 지원자** · 지원자 한 명(지원 한 건)이 한 줄. 처음 불러올 때 생기고, 채용 시스템에서 수정되면 다시 불러올 때 고친다. 그 밖에는 고치지 않는다

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `APLCNT_NO` | 지원자ID | VARCHAR2(20 CHAR) | N | PK | 기본 키. 채용 시스템이 지원 한 건마다 새로 만든다(같은 사람이 다시 지원해도 새 ID라 다른 지원자로 본다. 2026-12-05 사용자) |
| 2 | `APLCNT_TYPE` | 유형 코드 | VARCHAR2(30 CHAR) | Y |  | 경력 넷(PHD · CAREER · CAREER_PHD · CAREER_MASTER. 서버 enum ApplicantType). 받을 때(새로 받을 때와 수정된 내용을 받을 때) 서버가 학력 · 근무경력으로 정한다. 어느 유형에도 맞지 않으면 NULL |
| 3 | `NM` | 이름 | VARCHAR2(50 CHAR) | N |  |  |
| 4 | `NM_ENC` | 이름 암호문 | VARCHAR2(300 CHAR) | Y |  | NM 을 암호화한 값(열쇠가 있으면 되돌린다). 지금은 늘 NULL: 사내에서 암호화를 붙일 때 채우고, 그 뒤 평문 칸 NM 을 지운다(2026-12-17) |
| 5 | `NM_HASH` | 이름 해시 | VARCHAR2(300 CHAR) | Y |  | NM 의 해시 값(되돌릴 수 없다). 같은 값을 찾을 때 쓴다. 지금은 늘 NULL: 사내에서 암호화를 붙일 때 채운다(2026-12-17) |
| 6 | `SRCNG_CHNL` | 발굴경로 | VARCHAR2(50 CHAR) | Y |  | 헤드헌터 · 추천 · 직접지원 등 |
| 7 | `APLY_DEPT_CD` | 지원부서코드 | VARCHAR2(30 CHAR) | Y |  | DB 뷰라 코드도 받는다(2026-12-05 사용자) |
| 8 | `APLY_DEPT_NM` | 지원부서명 | VARCHAR2(100 CHAR) | Y |  | 화면에 보이는 값 |
| 9 | `DEPT_CD` | 부서 코드 | VARCHAR2(120 CHAR) | Y |  | 지원한 사업부 → 사내 DEPARTMENT.DEPT_CODE(외래 키 없음). 채용 시스템 뷰의 dept_code. 경력 JD(ITV_EXP_JD_MST)의 같은 칸과 맞춰 JD 를 찾는다(2026-12-18) |
| 10 | `LRG_JOB_CD` | 대직무 코드 | VARCHAR2(30 CHAR) | Y |  | 커리어스의 대직무. 채용 시스템 뷰의 large_job_code. JD 를 찾을 때 쓴다(2026-12-18) |
| 11 | `MID_JOB_CD` | 중직무 코드 | VARCHAR2(30 CHAR) | Y |  | 공채 등록용 중직무. 채용 시스템 뷰의 middle_job_code. JD 를 찾을 때 쓴다(2026-12-18) |
| 12 | `SML_JOB_CD` | 소직무 코드 | VARCHAR2(30 CHAR) | Y |  | 공채 등록용 소직무. 채용 시스템 뷰의 small_job_code. JD 를 찾을 때 쓴다(2026-12-18) |
| 13 | `RECRTR_ID` | 채용담당자 ID | VARCHAR2(75 CHAR) | Y |  | 뷰의 recruiter_code. 채용 시스템이 녹스아이디로 준다(2026-12-19 확인). 사내 USERS 에서 찾은 녹스아이디를 넣는다(지금은 화면 · AI 에 쓰지 않는다) |
| 14 | `DATA_BASE_DT` | 데이터기준일 | TIMESTAMP | Y |  | 뷰의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다) |
| 15 | `SRC_UPD_DT` | 원본 기준일 | TIMESTAMP | Y |  | 채용 시스템 뷰의 기준일(수정일이 있으면 수정일, 없으면 등록일. 시각까지). 불러올 때 읽는 범위를 거르는 값이고 참고용이다. 수정됐는지는 받은 내용을 우리 DB 의 것과 칸마다 비교해 가른다(2026-12-17) |
| 16 | `MIL_SVC_STAT` | 병역사항 | VARCHAR2(20 CHAR) | Y |  | 병역구분. 채용 시스템 뷰의 military_status(20자까지). 값은 화면 · AI 에 주지 않고 서버가 최대 공백 기간(개월)을 셀 때만 쓴다(2026-12-15) |
| 17 | `MIL_PERIOD` | 병역기간 | VARCHAR2(50 CHAR) | Y |  | 채용 시스템 뷰의 military_period(글자 그대로. 50자까지). 값은 화면 · AI 에 주지 않고 서버가 최대 공백 기간(개월)을 셀 때만 쓴다(2026-12-15) |
| 18 | `REG_ID` | 등록아이디 | VARCHAR2(75 CHAR) | N |  | 불러오기를 누른 관리자의 녹스아이디. 작업이 불러왔으면 SYSTEM |
| 19 | `REG_DT` | 등록일 | TIMESTAMP | N |  | 넣은 때 |
| 20 | `UPD_ID` | 수정아이디 | VARCHAR2(75 CHAR) | N |  | 마지막으로 고친 사람의 녹스아이디(작업이면 SYSTEM). 처음 넣을 때는 등록아이디와 같다 |
| 21 | `UPD_DT` | 수정일 | TIMESTAMP | N |  | 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |
| 22 | `DEL_YN` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다 |

- 기본 키 `PK_ITV_EXP_APLCNT_MST`: (`APLCNT_NO`)
- CHECK `CK_ITV_EXP_APLCNT_MST_01`: `(DEL_YN IN ('Y', 'N'))`

<a id="ITV_EXP_APLCNT_RSCH_CARR"></a>

#### `ITV_EXP_APLCNT_RSCH_CARR`

**경력 연구경력** · 지원자당 여러 줄. 연구 과제 이력

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `APLCNT_NO` | 지원자ID | VARCHAR2(20 CHAR) | N | PK | 채용 시스템이 지원 한 건마다 새로 만든다(같은 사람이 다시 지원해도 새 ID. 2026-12-05 사용자) |
| 2 | `SEQ` | 순번 | NUMBER(10,0) | N | PK | 뷰가 준 값. 없거나 그 지원자 안에서 겹치면 서버가 이어서 매긴다 |
| 3 | `RSCH_ORG` | 연구기관 | VARCHAR2(100 CHAR) | Y |  |  |
| 4 | `STRT_DT` | 시작일 | TIMESTAMP | Y |  |  |
| 5 | `END_DT` | 종료일 | TIMESTAMP | Y |  | 받은 날 그대로 |
| 6 | `RSCH_TITLE` | 연구제목 | VARCHAR2(300 CHAR) | Y |  |  |
| 7 | `RSCH_DTL` | 연구내용 | CLOB | Y |  |  |
| 8 | `REG_ID` | 등록아이디 | VARCHAR2(75 CHAR) | N |  | 불러오기를 누른 관리자의 녹스아이디. 작업이 불러왔으면 SYSTEM |
| 9 | `REG_DT` | 등록일 | TIMESTAMP | N |  | 넣은 때 |
| 10 | `UPD_ID` | 수정아이디 | VARCHAR2(75 CHAR) | N |  | 마지막으로 고친 사람의 녹스아이디(작업이면 SYSTEM). 처음 넣을 때는 등록아이디와 같다 |
| 11 | `UPD_DT` | 수정일 | TIMESTAMP | N |  | 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |
| 12 | `DEL_YN` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다 |

- 기본 키 `PK_ITV_EXP_APLCNT_RSCH_CARR`: (`APLCNT_NO`, `SEQ`)
- CHECK `CK_ITV_EXP_APLCNT_RSCH_CARR_01`: `(DEL_YN IN ('Y', 'N'))`

<a id="ITV_EXP_APLCNT_WORK_CARR"></a>

#### `ITV_EXP_APLCNT_WORK_CARR`

**경력 근무경력** · 지원자당 여러 줄. 회사 근무 이력

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `APLCNT_NO` | 지원자ID | VARCHAR2(20 CHAR) | N | PK | 채용 시스템이 지원 한 건마다 새로 만든다(같은 사람이 다시 지원해도 새 ID. 2026-12-05 사용자) |
| 2 | `SEQ` | 순번 | NUMBER(10,0) | N | PK | 뷰가 준 값. 없거나 그 지원자 안에서 겹치면 서버가 이어서 매긴다 |
| 3 | `CMPNY_NM` | 기업명 | VARCHAR2(100 CHAR) | Y |  |  |
| 4 | `EMPL_YN` | 재직여부 | VARCHAR2(1 CHAR) | Y |  | Y · N |
| 5 | `ENTR_DT` | 입사일 | TIMESTAMP | Y |  |  |
| 6 | `RETR_DT` | 퇴사일 | TIMESTAMP | Y |  | 재직 중이면 NULL |
| 7 | `MAIN_CARR_YN` | 대표경력 | VARCHAR2(1 CHAR) | Y |  | Y · N |
| 8 | `JOB_TITLE` | 직책 | VARCHAR2(50 CHAR) | Y |  |  |
| 9 | `JOB_DUTY` | 직무 | VARCHAR2(100 CHAR) | Y |  |  |
| 10 | `WORK_CNTRY` | 근무국가 | VARCHAR2(50 CHAR) | Y |  |  |
| 11 | `RESP` | 담당업무 | CLOB | Y |  |  |
| 12 | `REG_ID` | 등록아이디 | VARCHAR2(75 CHAR) | N |  | 불러오기를 누른 관리자의 녹스아이디. 작업이 불러왔으면 SYSTEM |
| 13 | `REG_DT` | 등록일 | TIMESTAMP | N |  | 넣은 때 |
| 14 | `UPD_ID` | 수정아이디 | VARCHAR2(75 CHAR) | N |  | 마지막으로 고친 사람의 녹스아이디(작업이면 SYSTEM). 처음 넣을 때는 등록아이디와 같다 |
| 15 | `UPD_DT` | 수정일 | TIMESTAMP | N |  | 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |
| 16 | `DEL_YN` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다 |

- 기본 키 `PK_ITV_EXP_APLCNT_WORK_CARR`: (`APLCNT_NO`, `SEQ`)
- CHECK `CK_ITV_EXP_APLCNT_WORK_CARR_01`: `(DEL_YN IN ('Y', 'N'))`
- CHECK `CK_ITV_EXP_APLCNT_WORK_CARR_02`: `(EMPL_YN IS NULL OR EMPL_YN IN ('Y', 'N'))`
- CHECK `CK_ITV_EXP_APLCNT_WORK_CARR_03`: `(MAIN_CARR_YN IS NULL OR MAIN_CARR_YN IN ('Y', 'N'))`

<a id="ITV_EXP_JD_MST"></a>

#### `ITV_EXP_JD_MST`

**경력 JD** · 직무기술서 하나가 한 줄. 사업부 · 대직무 · 중직무 · 소직무와 담당업무 · 필요역량 · 우대역량을 담는다. 넣는 길(화면 · 파일 · 채용 시스템)은 아직 정하지 않았다(2026-12-18)

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `JD_ID` | JD ID | VARCHAR2(20 CHAR) | N | PK | 우리가 붙인 ID(EJD + 날짜 8 + 번호 8) |
| 2 | `JOB_NO` | JD 고유코드 | VARCHAR2(30 CHAR) | N |  | 업무에서 쓰는 JD 의 코드. 유니크 제약이 없어 같은 코드가 겹치지 않게 서버가 넣기 전에 확인한다(지운 줄은 세지 않는다) |
| 3 | `DEPT_CD` | 부서 코드 | VARCHAR2(120 CHAR) | Y |  | JD 의 사업부 → 사내 DEPARTMENT.DEPT_CODE(외래 키 없음) |
| 4 | `DEPT_NM` | 부서명 | VARCHAR2(300 CHAR) | Y |  | JD 의 사업부 이름. 넣을 때의 값(사내 DEPARTMENT.DEPT_NAME 과 같은 길이) |
| 5 | `LRG_JOB_CD` | 대직무 코드 | VARCHAR2(30 CHAR) | Y |  | 커리어스의 대직무 |
| 6 | `LRG_JOB_NM` | 대직무명 | VARCHAR2(100 CHAR) | Y |  | 커리어스의 대직무 이름 |
| 7 | `MID_JOB_CD` | 중직무 코드 | VARCHAR2(30 CHAR) | Y |  | 공채 등록용 중직무 |
| 8 | `MID_JOB_NM` | 중직무명 | VARCHAR2(100 CHAR) | Y |  | 공채 등록용 중직무 이름 |
| 9 | `SML_JOB_CD` | 소직무 코드 | VARCHAR2(30 CHAR) | Y |  | 공채 등록용 소직무 |
| 10 | `SML_JOB_NM` | 소직무명 | VARCHAR2(100 CHAR) | Y |  | 공채 등록용 소직무 이름 |
| 11 | `RESP_TXT` | 담당업무 | VARCHAR2(4000 BYTE) | Y |  | 4000바이트(한글 약 1333자)까지. 더 길면 자르지 않고 넣지 않는다 |
| 12 | `NEED_CMPTNC_TXT` | 필요역량 | VARCHAR2(4000 BYTE) | Y |  | 4000바이트(한글 약 1333자)까지. 더 길면 자르지 않고 넣지 않는다 |
| 13 | `PREF_CMPTNC_TXT` | 우대역량 | VARCHAR2(4000 BYTE) | Y |  | 4000바이트(한글 약 1333자)까지. 더 길면 자르지 않고 넣지 않는다 |
| 14 | `REG_ID` | 등록아이디 | VARCHAR2(75 CHAR) | N |  | 넣은 사람의 녹스아이디. 서버가 넣었으면 SYSTEM |
| 15 | `REG_DT` | 등록일 | TIMESTAMP | N |  | 넣은 때 |
| 16 | `UPD_ID` | 수정아이디 | VARCHAR2(75 CHAR) | N |  | 마지막으로 고친 사람의 녹스아이디. 처음 넣을 때는 등록아이디와 같다 |
| 17 | `UPD_DT` | 수정일 | TIMESTAMP | N |  | 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |
| 18 | `DEL_YN` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다 |

- 기본 키 `PK_ITV_EXP_JD_MST`: (`JD_ID`)
- 인덱스 `IX_ITV_EXP_JD_MST_01`: (JOB_NO)
- CHECK `CK_ITV_EXP_JD_MST_01`: `(DEL_YN IN ('Y', 'N'))`

### 5.6 경력 리포트 · 질문

<a id="ITV_EXP_PRE_RPT"></a>

#### `ITV_EXP_PRE_RPT`

**경력 사전 리포트** · 지원자의 사전 리포트를 한 번 만든 것이 한 줄(공통 부분). 다시 만들면 줄이 늘고 지금 쓰는 줄은 현재 여부 Y

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `PRE_RPT_ID` | 사전 리포트 ID | VARCHAR2(20 CHAR) | N | PK | EPR + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리. 예 EPR2026120500000001. 시퀀스 ITV_EXP_SEQ |
| 2 | `APLCNT_NO` | 지원자ID | VARCHAR2(20 CHAR) | N |  | 채용 시스템이 지원 한 건마다 새로 만든다(같은 사람이 다시 지원해도 새 ID. 2026-12-05 사용자) |
| 3 | `CUR_YN` | 현재 여부 | VARCHAR2(1 CHAR) | N |  | 지금 쓰는 줄인가. 다 만든 줄만 Y |
| 4 | `GEN_STAT` | 생성 상태 | VARCHAR2(20 CHAR) | N |  | RUNNING(만드는 중) · RETRY(다시 시도 기다림) · SUCCEEDED(만들어짐) · FAILED(실패) |
| 5 | `CRT_CAUSE` | 만든 까닭 | VARCHAR2(30 CHAR) | N |  | FIRST(처음) · ATTACHMENT_CHANGED(다시 추출해 첨부파일이 바뀜, 자동) · MANUAL(사람이 다시 만들기를 누름) · PREVIOUS_INTERVIEW(기술면접의 AI 리포트가 끝나 HR면접 것을 다시 만듦, 자동. 2026-12-21) |
| 6 | `ATMPT_CNT` | 시도 횟수 | NUMBER(3) | N |  | 이 한 번 만들기에 시도한 횟수. 시작할 때 1, 다시 시도할 때마다 1씩 는다. 최대는 서버 설정(임시 3번) |
| 7 | `LAST_ATMPT_DT` | 마지막 시도 일시 | TIMESTAMP | N |  | 마지막으로 시도를 시작한 때. 서버의 줄에서 차례를 기다리는 동안에는 맡은 서버가 주기적으로 새로 적는다(2026-12-25) |
| 8 | `NEXT_ATMPT_DT` | 다음 시도 일시 | TIMESTAMP | Y |  | 다음에 다시 시도할 때. RETRY 일 때만 |
| 9 | `CONT` | 내용 | CLOB | Y |  | 2026-12-27 부터 만든 줄은 학력 · 경력 요약(JSON 하나: headline · career[label · text]. 지원자마다 AI 를 한 번 불러 만든다. 못 만들었으면 NULL). 2026-12-24 ~ 26 에 만든 줄은 늘 NULL(면접 종류마다의 내용은 ITV_EXP_TYPE_RPT 에 있다). 그전에 만든 줄은 사전 리포트 전체(JSON 하나: headline · keyPoints · strengths · checkPoints · timeline · excluded) |
| 10 | `FAIL_RSN` | 실패 까닭 | VARCHAR2(1000 CHAR) | Y |  | 다시 시도 기다림 · 실패면 마지막 오류. 다 만들면 NULL |
| 11 | `AI_MODEL_NM` | AI 모델 이름 | VARCHAR2(100 CHAR) | Y |  | 2026-12-24 부터 만든 줄은 늘 NULL(학력 · 경력 요약의 모델은 적지 않는다). 그전에 만든 줄은 만들 때 쓴 모델 |
| 12 | `PROMPT_VER` | 지시문 판 | VARCHAR2(30 CHAR) | Y |  | 2026-12-24 부터 만든 줄은 늘 NULL(학력 · 경력 요약에는 판을 두지 않았다). 그전에 만든 줄은 만들 때 쓴 지시문 판(common-report-v2) |
| 13 | `GEN_DT` | 생성 완료 일시 | TIMESTAMP | Y |  | 다 만든 때 |
| 14 | `REG_ID` | 등록아이디 | VARCHAR2(75 CHAR) | N |  | 만들기를 시작한 사람의 녹스아이디(불러오기 · 다시 추출 · 다시 만들기를 누른 관리자). 작업이 시작했으면 SYSTEM |
| 15 | `REG_DT` | 등록일 | TIMESTAMP | N |  | 넣은 때 |
| 16 | `UPD_ID` | 수정아이디 | VARCHAR2(75 CHAR) | N |  | 마지막으로 고친 사람의 녹스아이디(작업이면 SYSTEM). 처음 넣을 때는 등록아이디와 같다 |
| 17 | `UPD_DT` | 수정일 | TIMESTAMP | N |  | 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |
| 18 | `DEL_YN` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다 |

- 기본 키 `PK_ITV_EXP_PRE_RPT`: (`PRE_RPT_ID`)
- 인덱스 `IX_ITV_EXP_PRE_RPT_01`: (APLCNT_NO)
- 인덱스 `IX_ITV_EXP_PRE_RPT_02`: (GEN_STAT, NEXT_ATMPT_DT)
- CHECK `CK_ITV_EXP_PRE_RPT_01`: `(DEL_YN IN ('Y', 'N'))`
- CHECK `CK_ITV_EXP_PRE_RPT_02`: `(REGEXP_LIKE(PRE_RPT_ID, '^EPR[0-9]{16}$'))`
- CHECK `CK_ITV_EXP_PRE_RPT_03`: `(GEN_STAT IN ('RUNNING', 'RETRY', 'SUCCEEDED', 'FAILED'))`
- CHECK `CK_ITV_EXP_PRE_RPT_04`: `((GEN_STAT = 'RETRY' AND NEXT_ATMPT_DT IS NOT NULL) OR (GEN_STAT <> 'RETRY' AND NEXT_ATMPT_DT IS NULL))`
- CHECK `CK_ITV_EXP_PRE_RPT_05`: `(CUR_YN = 'N' OR GEN_STAT = 'SUCCEEDED')`
- CHECK `CK_ITV_EXP_PRE_RPT_06`: `(ATMPT_CNT >= 1)`
- CHECK `CK_ITV_EXP_PRE_RPT_07`: `(CRT_CAUSE IN ('FIRST', 'ATTACHMENT_CHANGED', 'MANUAL', 'PREVIOUS_INTERVIEW'))`
- CHECK `CK_ITV_EXP_PRE_RPT_08`: `(CUR_YN IN ('Y', 'N'))`

<a id="ITV_EXP_PRE_RPT_ATCH"></a>

#### `ITV_EXP_PRE_RPT_ATCH`

**경력 사전 리포트 첨부파일** · 사전 리포트 한 번 × 그때 쓴 첨부파일 하나가 한 줄. 첨부가 달라졌는지 비교하는 데 쓴다

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `PRE_RPT_ID` | 사전 리포트 ID | VARCHAR2(20 CHAR) | N | PK, 참조 | 어느 사전 리포트인가 → ITV_EXP_PRE_RPT.PRE_RPT_ID |
| 2 | `ATCH_ID` | 첨부파일 ID | VARCHAR2(20 CHAR) | N | PK, 참조 | 어느 첨부파일인가 → ITV_EXP_APLCNT_ATCH.ATCH_ID. 첨부파일은 지움 표시만 하므로 비지 않는다 |
| 3 | `USE_STAT` | 쓴 결과 | VARCHAR2(20 CHAR) | N |  | 어떻게 썼나 USED(썼다) · FAILED(추출 실패라 뺌) · LOW(글자 적음이라 뺌) · DOWNLOAD_FAILED(받지 못해 뺌) |
| 4 | `FILE_NM` | 그때의 파일명 | VARCHAR2(255 CHAR) | N |  |  |
| 5 | `USED_EXTR_RND` | 쓴 추출 회차 | NUMBER(5) | Y |  | 쓰지 못했으면 NULL |
| 6 | `REG_ID` | 등록아이디 | VARCHAR2(75 CHAR) | N |  | 그 사전 리포트의 등록아이디와 같다 |
| 7 | `REG_DT` | 등록일 | TIMESTAMP | N |  | 넣은 때 |
| 8 | `UPD_ID` | 수정아이디 | VARCHAR2(75 CHAR) | N |  | 마지막으로 고친 사람의 녹스아이디(작업이면 SYSTEM). 처음 넣을 때는 등록아이디와 같다 |
| 9 | `UPD_DT` | 수정일 | TIMESTAMP | N |  | 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |
| 10 | `DEL_YN` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | 늘 N(지울 때는 줄을 실제로 지운다) |

- 기본 키 `PK_ITV_EXP_PRE_RPT_ATCH`: (`PRE_RPT_ID`, `ATCH_ID`)
- 참조(제약 없음): (PRE_RPT_ID) → `ITV_EXP_PRE_RPT`(PRE_RPT_ID)
- 참조(제약 없음): (ATCH_ID) → `ITV_EXP_APLCNT_ATCH`(ATCH_ID)
- 인덱스 `IX_ITV_EXP_PRE_RPT_ATCH_01`: (ATCH_ID)
- CHECK `CK_ITV_EXP_PRE_RPT_ATCH_01`: `(DEL_YN IN ('Y', 'N'))`
- CHECK `CK_ITV_EXP_PRE_RPT_ATCH_02`: `(USE_STAT IN ('USED', 'FAILED', 'LOW', 'DOWNLOAD_FAILED'))`
- CHECK `CK_ITV_EXP_PRE_RPT_ATCH_03`: `((USE_STAT = 'USED' AND USED_EXTR_RND IS NOT NULL) OR (USE_STAT <> 'USED' AND USED_EXTR_RND IS NULL))`

<a id="ITV_EXP_QST_DTL"></a>

#### `ITV_EXP_QST_DTL`

**경력 면접 질문** · 묶음 안의 질문 하나 또는 예상 꼬리 질문 하나가 한 줄. 면접 전에 만든 것이다(면접 중 추천은 꼬리 질문 추천 표)

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `QST_ID` | 질문 ID | VARCHAR2(20 CHAR) | N | PK | EQI + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리. 예 EQI2026120500000001. 시퀀스 ITV_QST_SEQ |
| 2 | `QST_SET_ID` | 질문 묶음 ID | VARCHAR2(20 CHAR) | N | 참조 | 어느 묶음의 질문인가 → ITV_EXP_QST_MST.QST_SET_ID |
| 3 | `PRNT_QST_ID` | 위 질문 ID | VARCHAR2(20 CHAR) | Y | 참조 | 예상 꼬리 질문이면 위 질문 → ITV_EXP_QST_DTL.QST_ID. 준비된 질문은 NULL. 꼬리 질문이면 질문 유형 · 우선순위 · 대체 질문 · 첫 질문 지수 · 예상 답변 유형 · 평가 가이드 · 선정 근거는 비어 있다(CK_ITV_EXP_QST_DTL_08. 2026-12-15) |
| 4 | `QST_TYPE_ID` | 질문 유형 ID | VARCHAR2(20 CHAR) | Y | 참조 | 어느 질문 유형으로 만들었나 → ITV_QST_TYPE.QST_TYPE_ID. 예상 꼬리 질문 · 질문 유형 없이 만든 질문은 NULL |
| 5 | `DFLT_QST_ID` | 기본 질문 ID | VARCHAR2(20 CHAR) | Y | 참조 | 페르소나 묶음의 줄이면 짝인 기본 묶음의 줄 → ITV_EXP_QST_DTL.QST_ID(2026-12-15). 순서 · 유형 · 확인할 점은 그 줄과 같고 글만 다르다. 그 밖에는 NULL |
| 6 | `COPY_FROM_QST_ID` | 옮겨 적은 원래 질문 ID | VARCHAR2(20 CHAR) | Y | 참조 | 고른 질문만 다시 만들 때 바탕 묶음에서 옮겨 적은 줄 → ITV_EXP_QST_DTL.QST_ID |
| 7 | `FLBK_YN` | 대체 질문 여부 | VARCHAR2(1 CHAR) | N |  | 대체 질문인가 |
| 8 | `SEQ` | 순번 | NUMBER(3) | N |  | 준비된 질문은 묶음 안, 예상 꼬리 질문은 위 질문 안에서 1부터 |
| 9 | `QST_TYPE_NM` | 질문 유형 이름 | VARCHAR2(100 CHAR) | Y |  | 만든 때의 질문 유형 이름 |
| 10 | `QST_TYPE_PRIO` | 질문 유형 우선순위 | NUMBER(10,0) | Y |  | 만든 때의 질문 유형 우선순위 |
| 11 | `QST_TXT` | 질문 글 | VARCHAR2(1000 CHAR) | N |  |  |
| 12 | `FIRST_QST_SCORE` | 첫 질문 지수 | NUMBER(3) | Y |  | 0 ~ 100. 면접의 첫 질문으로 얼마나 알맞은가(AI가 매김). 확인할 점에서 만든 준비된 질문만, 그 밖에는 NULL(2026-12-15. 신입과 같다) |
| 13 | `EXPT_ANS_TYPE` | 예상 답변 유형 | VARCHAR2(400 CHAR) | Y |  | AI가 쓴 줄들을 줄바꿈으로 잇는다(0 ~ 4줄). 확인할 점에서 만든 준비된 질문만(2026-12-15) |
| 14 | `EVAL_GUIDE` | 평가 가이드 | VARCHAR2(1000 CHAR) | Y |  | 답을 볼 기준. 새 Agent 가 만든 질문은 한 문단(2026-12-24), 앞의 방식은 줄바꿈으로 이은 0 ~ 4줄. 준비된 질문만 |
| 15 | `RATNL` | 선정 근거 | VARCHAR2(1000 CHAR) | Y |  | AI가 이 질문을 고른 까닭(새 Agent 의 rationale. 2026-12-24. 신입과 같다). 준비된 질문만(옮겨 적은 줄 · 페르소나 줄은 원래 줄의 값), 예상 꼬리 질문과 앞의 방식으로 만든 질문은 NULL |
| 16 | `REG_ID` | 등록아이디 | VARCHAR2(75 CHAR) | N |  | 그 묶음의 등록아이디와 같다(페르소나 묶음의 줄은 SYSTEM) |
| 17 | `REG_DT` | 등록일 | TIMESTAMP | N |  | 넣은 때 |
| 18 | `UPD_ID` | 수정아이디 | VARCHAR2(75 CHAR) | N |  | 마지막으로 고친 사람의 녹스아이디(작업이면 SYSTEM). 처음 넣을 때는 등록아이디와 같다 |
| 19 | `UPD_DT` | 수정일 | TIMESTAMP | N |  | 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |
| 20 | `DEL_YN` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다 |

- 기본 키 `PK_ITV_EXP_QST_DTL`: (`QST_ID`)
- 참조(제약 없음): (QST_SET_ID) → `ITV_EXP_QST_MST`(QST_SET_ID)
- 참조(제약 없음): (PRNT_QST_ID) → `ITV_EXP_QST_DTL`(QST_ID)
- 참조(제약 없음): (COPY_FROM_QST_ID) → `ITV_EXP_QST_DTL`(QST_ID)
- 참조(제약 없음): (QST_TYPE_ID) → `ITV_QST_TYPE`(QST_TYPE_ID)
- 참조(제약 없음): (DFLT_QST_ID) → `ITV_EXP_QST_DTL`(QST_ID)
- 인덱스 `IX_ITV_EXP_QST_DTL_01`: (QST_SET_ID, PRNT_QST_ID, SEQ)
- 인덱스 `IX_ITV_EXP_QST_DTL_02`: (PRNT_QST_ID)
- 인덱스 `IX_ITV_EXP_QST_DTL_03`: (COPY_FROM_QST_ID)
- 인덱스 `IX_ITV_EXP_QST_DTL_05`: (DFLT_QST_ID)
- 인덱스 `IX_ITV_EXP_QST_DTL_04`: (QST_TYPE_ID)
- CHECK `CK_ITV_EXP_QST_DTL_01`: `(DEL_YN IN ('Y', 'N'))`
- CHECK `CK_ITV_EXP_QST_DTL_02`: `(REGEXP_LIKE(QST_ID, '^EQI[0-9]{16}$'))`
- CHECK `CK_ITV_EXP_QST_DTL_03`: `(FLBK_YN IN ('Y', 'N'))`
- CHECK `CK_ITV_EXP_QST_DTL_04`: `(SEQ >= 1)`
- CHECK `CK_ITV_EXP_QST_DTL_05`: `(PRNT_QST_ID IS NULL OR PRNT_QST_ID <> QST_ID)`
- CHECK `CK_ITV_EXP_QST_DTL_06`: `(FIRST_QST_SCORE IS NULL OR (FIRST_QST_SCORE BETWEEN 0 AND 100))`
- CHECK `CK_ITV_EXP_QST_DTL_07`: `(DFLT_QST_ID IS NULL OR DFLT_QST_ID <> QST_ID)`
- CHECK `CK_ITV_EXP_QST_DTL_08`: `(PRNT_QST_ID IS NULL OR (QST_TYPE_ID IS NULL AND QST_TYPE_NM IS NULL AND QST_TYPE_PRIO IS NULL AND FLBK_YN = 'N' AND FIRST_QST_SCORE IS NULL AND EXPT_ANS_TYPE IS NULL AND EVAL_GUIDE IS NULL AND RATNL IS NULL))`

<a id="ITV_EXP_QST_MST"></a>

#### `ITV_EXP_QST_MST`

**경력 질문 묶음** · 지원자 × 면접 종류의 질문을 한 번 만든 것이 한 줄(기본 묶음 또는 페르소나 묶음). 질문 글은 질문 표에 있다

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `QST_SET_ID` | 질문 묶음 ID | VARCHAR2(20 CHAR) | N | PK | EQS + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리. 예 EQS2026120500000001. 시퀀스 ITV_QST_SEQ |
| 2 | `APLCNT_NO` | 지원자ID | VARCHAR2(20 CHAR) | N |  | 채용 시스템이 지원 한 건마다 새로 만든다(같은 사람이 다시 지원해도 새 ID. 2026-12-05 사용자) |
| 3 | `AGENT_ID` | 에이전트 ID | VARCHAR2(20 CHAR) | N | 참조 | 어느 에이전트(유형 × 면접 종류)의 질문인가 → ITV_AGENT_MST.AGENT_ID. 면접은 (지원자ID, 에이전트)로 맞춘 일정에서 찾는다 |
| 4 | `PERSONA_ID` | 페르소나 ID | VARCHAR2(20 CHAR) | Y | 참조 | 만들 때 쓴 페르소나 → ITV_PERSONA_MST.PERSONA_ID. NULL = 페르소나 없이(2026-12-15 부터 기본 묶음은 늘 NULL). 페르소나 묶음은 반드시 |
| 5 | `DFLT_QST_SET_ID` | 기본 묶음 ID | VARCHAR2(20 CHAR) | Y | 참조 | 페르소나 묶음이 말투를 바꾼 기본 묶음 → ITV_EXP_QST_MST.QST_SET_ID(2026-12-15). 페르소나 묶음만 채운다. NULL = 기본 묶음, 값이 있으면 페르소나 묶음 |
| 6 | `BASE_QST_SET_ID` | 바탕 묶음 ID | VARCHAR2(20 CHAR) | Y | 참조 | 고른 질문만 다시 만들 때 바탕 묶음 → ITV_EXP_QST_MST.QST_SET_ID. ALL 이면 NULL |
| 7 | `PRE_RPT_ID` | 사전 리포트 ID | VARCHAR2(20 CHAR) | Y | 참조 | 만들 때 쓴 사전 리포트 → ITV_EXP_PRE_RPT.PRE_RPT_ID. 리포트가 실패했으면 NULL. 다 만들 때 적는다(만드는 중 · 실패한 묶음은 NULL). 페르소나 묶음은 기본 묶음의 값 |
| 8 | `TYPE_RPT_ID` | 면접 종류별 리포트 ID | VARCHAR2(20 CHAR) | Y | 참조 | 만들 때 쓴 면접 종류별 리포트 → ITV_EXP_TYPE_RPT.TYPE_RPT_ID. 없었거나 실패했으면 NULL(확인할 점 없이 만든 질문. 2026-12-15). 다 만들 때 적는다(만드는 중 · 실패한 묶음은 NULL). 페르소나 묶음은 기본 묶음의 값 |
| 9 | `CUR_YN` | 현재 여부 | VARCHAR2(1 CHAR) | N |  | 지금 쓰는 줄이면 Y. 다 만든 줄만 Y 가 된다. 페르소나 묶음은 다 만들어도 그사이 기본 묶음이 바뀌었으면 N |
| 10 | `GEN_RSLT` | 생성 결과 | VARCHAR2(20 CHAR) | N |  | 상태 · 결과 RUNNING · RETRY · OK(정상) · SHORT(개수 부족) · FALLBACK(대체 질문) · FAILED |
| 11 | `CRT_CAUSE` | 만든 까닭 | VARCHAR2(30 CHAR) | N |  | FIRST(처음) · ATTACHMENT_CHANGED(다시 추출해 첨부파일이 바뀜, 자동) · MANUAL(사람이 다시 만들기를 누름) · PREVIOUS_INTERVIEW(기술면접의 AI 리포트가 끝나 HR면접 것을 다시 만듦, 자동. 2026-12-21) |
| 12 | `REGEN_SCOPE` | 만든 범위 | VARCHAR2(20 CHAR) | N |  | ALL(전체) · SELECTED(고른 질문만) |
| 13 | `TRGT_QST_CNT` | 목표 질문 수 | NUMBER(2) | N |  | 1~10. 질문 준비의 최대 질문 수를 옮겨 적는다 |
| 14 | `ATMPT_CNT` | 시도 횟수 | NUMBER(3) | N |  | 이 한 번 만들기에 시도한 횟수. 시작할 때 1, 다시 시도할 때마다 1씩 는다. 최대는 서버 설정(임시 3번) |
| 15 | `LAST_ATMPT_DT` | 마지막 시도 일시 | TIMESTAMP | N |  | 마지막으로 시도를 시작한 때. 서버의 줄에서 차례를 기다리는 동안에는 맡은 서버가 주기적으로 새로 적는다(2026-12-25) |
| 16 | `NEXT_ATMPT_DT` | 다음 시도 일시 | TIMESTAMP | Y |  | 다음에 다시 시도할 때. RETRY 일 때만 |
| 17 | `FAIL_RSN` | 실패 까닭 | VARCHAR2(1000 CHAR) | Y |  | 다시 시도 기다림 · 실패는 마지막 오류. 다 만든 줄에도 개수 부족(SHORT) · 대체 질문(FALLBACK)의 까닭, 기본 질문이 그사이 바뀌어 쓰지 않는 페르소나 묶음의 까닭을 적는다. 그 밖에는 NULL |
| 18 | `AI_MODEL_NM` | AI 모델 이름 | VARCHAR2(100 CHAR) | Y |  | 만들 때 쓴 모델. 다 만든 줄만 채운다(만드는 중 · 실패는 NULL) |
| 19 | `PROMPT_VER` | 지시문 판 | VARCHAR2(30 CHAR) | Y |  | 새 Agent 가 만든 묶음은 기본 · 페르소나 묶음 모두 new-agent-questions-v1(서버가 정한 글자. 2026-12-24 앞의 줄은 questions-v4 · restyle-v1). 다 만든 줄만 채운다(만드는 중 · 실패는 NULL) |
| 20 | `GEN_DT` | 생성 완료 일시 | TIMESTAMP | Y |  | 다 만든 때 |
| 21 | `REG_ID` | 등록아이디 | VARCHAR2(75 CHAR) | N |  | 만들기를 시작한 사람의 녹스아이디(불러오기 · 다시 추출 · 다시 만들기를 누른 관리자). 작업이 시작했으면 SYSTEM. 페르소나 묶음은 늘 SYSTEM |
| 22 | `REG_DT` | 등록일 | TIMESTAMP | N |  | 넣은 때 |
| 23 | `UPD_ID` | 수정아이디 | VARCHAR2(75 CHAR) | N |  | 마지막으로 고친 사람의 녹스아이디(작업이면 SYSTEM). 처음 넣을 때는 등록아이디와 같다 |
| 24 | `UPD_DT` | 수정일 | TIMESTAMP | N |  | 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |
| 25 | `DEL_YN` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다 |

- 기본 키 `PK_ITV_EXP_QST_MST`: (`QST_SET_ID`)
- 참조(제약 없음): (AGENT_ID) → `ITV_AGENT_MST`(AGENT_ID)
- 참조(제약 없음): (PERSONA_ID) → `ITV_PERSONA_MST`(PERSONA_ID)
- 참조(제약 없음): (PRE_RPT_ID) → `ITV_EXP_PRE_RPT`(PRE_RPT_ID)
- 참조(제약 없음): (TYPE_RPT_ID) → `ITV_EXP_TYPE_RPT`(TYPE_RPT_ID)
- 참조(제약 없음): (BASE_QST_SET_ID) → `ITV_EXP_QST_MST`(QST_SET_ID)
- 참조(제약 없음): (DFLT_QST_SET_ID) → `ITV_EXP_QST_MST`(QST_SET_ID)
- 인덱스 `IX_ITV_EXP_QST_MST_01`: (APLCNT_NO, AGENT_ID)
- 인덱스 `IX_ITV_EXP_QST_MST_02`: (AGENT_ID)
- 인덱스 `IX_ITV_EXP_QST_MST_03`: (GEN_RSLT, NEXT_ATMPT_DT)
- 인덱스 `IX_ITV_EXP_QST_MST_04`: (PRE_RPT_ID)
- 인덱스 `IX_ITV_EXP_QST_MST_05`: (TYPE_RPT_ID)
- 인덱스 `IX_ITV_EXP_QST_MST_06`: (BASE_QST_SET_ID)
- 인덱스 `IX_ITV_EXP_QST_MST_07`: (PERSONA_ID)
- 인덱스 `IX_ITV_EXP_QST_MST_08`: (DFLT_QST_SET_ID)
- CHECK `CK_ITV_EXP_QST_MST_01`: `(DEL_YN IN ('Y', 'N'))`
- CHECK `CK_ITV_EXP_QST_MST_02`: `(REGEXP_LIKE(QST_SET_ID, '^EQS[0-9]{16}$'))`
- CHECK `CK_ITV_EXP_QST_MST_03`: `(REGEN_SCOPE IN ('ALL', 'SELECTED'))`
- CHECK `CK_ITV_EXP_QST_MST_04`: `((REGEN_SCOPE = 'ALL' AND BASE_QST_SET_ID IS NULL) OR (REGEN_SCOPE = 'SELECTED' AND BASE_QST_SET_ID IS NOT NULL))`
- CHECK `CK_ITV_EXP_QST_MST_05`: `(TRGT_QST_CNT BETWEEN 1 AND 10)`
- CHECK `CK_ITV_EXP_QST_MST_06`: `(GEN_RSLT IN ('RUNNING', 'RETRY', 'OK', 'SHORT', 'FALLBACK', 'FAILED'))`
- CHECK `CK_ITV_EXP_QST_MST_07`: `((GEN_RSLT = 'RETRY' AND NEXT_ATMPT_DT IS NOT NULL) OR (GEN_RSLT <> 'RETRY' AND NEXT_ATMPT_DT IS NULL))`
- CHECK `CK_ITV_EXP_QST_MST_08`: `(CUR_YN = 'N' OR GEN_RSLT IN ('OK', 'SHORT', 'FALLBACK'))`
- CHECK `CK_ITV_EXP_QST_MST_09`: `(ATMPT_CNT >= 1)`
- CHECK `CK_ITV_EXP_QST_MST_10`: `(CRT_CAUSE IN ('FIRST', 'ATTACHMENT_CHANGED', 'MANUAL', 'PREVIOUS_INTERVIEW'))`
- CHECK `CK_ITV_EXP_QST_MST_11`: `(CUR_YN IN ('Y', 'N'))`
- CHECK `CK_ITV_EXP_QST_MST_12`: `(DFLT_QST_SET_ID IS NULL OR PERSONA_ID IS NOT NULL)`

<a id="ITV_EXP_TYPE_RPT"></a>

#### `ITV_EXP_TYPE_RPT`

**경력 면접 종류별 리포트** · 지원자 × 면접 종류의 요약 · 확인할 점을 한 번 만든 것이 한 줄. 면접 전에 만든다(면접 뒤의 AI 리포트와 다른 표다)

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `TYPE_RPT_ID` | 면접 종류별 리포트 ID | VARCHAR2(20 CHAR) | N | PK | EKR + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리(앞을 0으로 채움). 예 EKR2026121500000001. 시퀀스 ITV_EXP_SEQ |
| 2 | `APLCNT_NO` | 지원자ID | VARCHAR2(20 CHAR) | N |  | 경력 지원자 표와 글자로 잇는다(외래 키 없음) |
| 3 | `AGENT_ID` | 에이전트 ID | VARCHAR2(20 CHAR) | N | 참조 | 면접 종류 → ITV_AGENT_MST.AGENT_ID. 지원자 × 면접 종류마다 따로 만든다 |
| 4 | `PRE_RPT_ID` | 사전 리포트 ID | VARCHAR2(20 CHAR) | Y | 참조 | 만들 때 쓴 사전 리포트(공통 부분) → ITV_EXP_PRE_RPT.PRE_RPT_ID. 없었거나 실패했으면 NULL |
| 5 | `CUR_YN` | 현재 여부 | VARCHAR2(1 CHAR) | N |  | 지금 쓰는 줄인가. 다 만든 줄만 Y 가 될 수 있다. (지원자ID, 에이전트)마다 하나 |
| 6 | `GEN_STAT` | 생성 상태 | VARCHAR2(20 CHAR) | N |  | RUNNING(만드는 중) · RETRY(다시 시도 기다림) · SUCCEEDED(만들어짐) · FAILED(실패). 요약과 확인할 점이 모두 끝나야 SUCCEEDED |
| 7 | `CRT_CAUSE` | 만든 까닭 | VARCHAR2(30 CHAR) | N |  | FIRST(처음) · ATTACHMENT_CHANGED(다시 추출해 첨부파일이 바뀜, 자동) · MANUAL(사람이 다시 만들기를 누름) · PREVIOUS_INTERVIEW(기술면접의 AI 리포트가 끝나 HR면접 것을 다시 만듦, 자동. 2026-12-21) |
| 8 | `ATMPT_CNT` | 시도 횟수 | NUMBER(3) | N |  | 이 한 번 만들기에 시도한 횟수. 시작할 때 1, 다시 시도할 때마다 1씩 는다 |
| 9 | `LAST_ATMPT_DT` | 마지막 시도 일시 | TIMESTAMP | N |  | 마지막으로 시도를 시작한 때. 서버의 줄에서 차례를 기다리는 동안에는 맡은 서버가 주기적으로 새로 적는다(2026-12-25) |
| 10 | `NEXT_ATMPT_DT` | 다음 시도 일시 | TIMESTAMP | Y |  | 다음에 다시 시도할 때. 다시 시도 기다림(RETRY)일 때만 채운다 |
| 11 | `FAIL_RSN` | 실패 까닭 | VARCHAR2(1000 CHAR) | Y |  | 다시 시도 기다림 · 실패면 마지막 오류 |
| 12 | `SUMM_ITM` | 요약 | CLOB | Y |  | 화면의 경험기반 행동 · 역량 요약 / 전문지식 · 실무역량 요약. JSON 배열 [{ questionTypeId, questionTypeName, summary, sources[] }]: 질문 유형마다 하나, 질문을 고를 차례대로. 다 만들기 전 · 실패는 NULL(2026-12-15). 2026-12-24 부터 만든 줄은 늘 NULL(요약 칸이 없다) |
| 13 | `CHK_PNT` | 면접 중 핵심 검증사항 | CLOB | Y |  | 화면의 검증해야 할 내용. JSON 배열 [{ questionTypeId, questionTypeName, issue, reason, priority, evidence[{ source, quote }] }]: 우선순위가 높은 것부터(2026-12-24). 그전에 만든 줄은 [{ questionTypeId, questionTypeName, title, content }]. 다 만들기 전 · 실패는 NULL |
| 14 | `CARR_SUMM` | 학력 · 경력 요약 | CLOB | Y |  | 화면의 핵심 이력. JSON 배열 [{ title, summary, evidence[{ source, quote }] }](2026-12-24). 그전에 만든 줄은 그 면접 종류에서 볼 학력 · 경력 요약 JSON { headline, text }. 다 만들기 전 · 실패는 NULL |
| 15 | `AI_MODEL_NM` | AI 모델 이름 | VARCHAR2(100 CHAR) | Y |  | 2026-12-24 부터 만든 줄은 늘 NULL(새 Agent 는 쓴 모델을 돌려주지 않는다). 그전에 만든 줄은 만들 때 쓴 모델 |
| 16 | `PROMPT_VER` | 지시문 판 | VARCHAR2(30 CHAR) | Y |  | 서버가 정한 글자(지금 new-agent-report-v1, 그전 kind-report-v6). Agent 를 부르기 직전에 넣는다. 그 전에 실패했으면 NULL |
| 17 | `GEN_DT` | 생성 완료 일시 | TIMESTAMP | Y |  | 다 만든 때. 결과가 나오면 채운다 |
| 18 | `REG_ID` | 등록아이디 | VARCHAR2(75 CHAR) | N |  | 만들기를 누른 사람의 녹스아이디. 작업이 만들었으면 SYSTEM |
| 19 | `REG_DT` | 등록일 | TIMESTAMP | N |  | 만들기 시작한 때 |
| 20 | `UPD_ID` | 수정아이디 | VARCHAR2(75 CHAR) | N |  | 마지막으로 고친 사람의 녹스아이디. 처음 넣을 때는 등록아이디와 같다. 다시 시도 · 상태 바꾸기 등 시스템이 고치면 SYSTEM |
| 21 | `UPD_DT` | 수정일 | TIMESTAMP | N |  | 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |
| 22 | `DEL_YN` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값) |

- 기본 키 `PK_ITV_EXP_TYPE_RPT`: (`TYPE_RPT_ID`)
- 참조(제약 없음): (AGENT_ID) → `ITV_AGENT_MST`(AGENT_ID)
- 참조(제약 없음): (PRE_RPT_ID) → `ITV_EXP_PRE_RPT`(PRE_RPT_ID)
- 인덱스 `IX_ITV_EXP_TYPE_RPT_01`: (APLCNT_NO)
- 인덱스 `IX_ITV_EXP_TYPE_RPT_02`: (AGENT_ID)
- 인덱스 `IX_ITV_EXP_TYPE_RPT_03`: (PRE_RPT_ID)
- 인덱스 `IX_ITV_EXP_TYPE_RPT_04`: (GEN_STAT, NEXT_ATMPT_DT)
- CHECK `CK_ITV_EXP_TYPE_RPT_01`: `(DEL_YN IN ('Y', 'N'))`
- CHECK `CK_ITV_EXP_TYPE_RPT_02`: `(REGEXP_LIKE(TYPE_RPT_ID, '^EKR[0-9]{16}$'))`
- CHECK `CK_ITV_EXP_TYPE_RPT_03`: `(GEN_STAT IN ('RUNNING', 'RETRY', 'SUCCEEDED', 'FAILED'))`
- CHECK `CK_ITV_EXP_TYPE_RPT_04`: `((GEN_STAT = 'RETRY' AND NEXT_ATMPT_DT IS NOT NULL) OR (GEN_STAT <> 'RETRY' AND NEXT_ATMPT_DT IS NULL))`
- CHECK `CK_ITV_EXP_TYPE_RPT_05`: `(CUR_YN = 'N' OR GEN_STAT = 'SUCCEEDED')`
- CHECK `CK_ITV_EXP_TYPE_RPT_06`: `(ATMPT_CNT >= 1)`
- CHECK `CK_ITV_EXP_TYPE_RPT_07`: `(CRT_CAUSE IN ('FIRST', 'ATTACHMENT_CHANGED', 'MANUAL', 'PREVIOUS_INTERVIEW'))`
- CHECK `CK_ITV_EXP_TYPE_RPT_08`: `(CUR_YN IN ('Y', 'N'))`

### 5.7 경력 면접 일정 · 면접 방 · 면접 후

<a id="ITV_EXP_FLW_ADPT"></a>

#### `ITV_EXP_FLW_ADPT`

**경력 꼬리 질문 채택** · 면접위원 한 명이 추천 하나를 채택한 것이 한 줄

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `RCMD_ID` | 추천 ID | VARCHAR2(20 CHAR) | N | PK, 참조 | 어느 추천인가 → ITV_EXP_FLW_RCMD.RCMD_ID |
| 2 | `USR_ID` | 채택한 면접위원의 녹스아이디 | VARCHAR2(75 CHAR) | N | PK |  |
| 3 | `ADPT_MTHD` | 채택 방법 | VARCHAR2(20 CHAR) | N |  | CLICK(눌러서) · SPOKEN(말로 물어 저절로) |
| 4 | `REG_ID` | 등록아이디 | VARCHAR2(75 CHAR) | N |  | 채택한 면접위원의 녹스아이디 |
| 5 | `REG_DT` | 등록일 | TIMESTAMP | N |  | 넣은 때 |
| 6 | `UPD_ID` | 수정아이디 | VARCHAR2(75 CHAR) | N |  | 마지막으로 고친 사람의 녹스아이디(작업이면 SYSTEM). 처음 넣을 때는 등록아이디와 같다 |
| 7 | `UPD_DT` | 수정일 | TIMESTAMP | N |  | 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |
| 8 | `DEL_YN` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다 |

- 기본 키 `PK_ITV_EXP_FLW_ADPT`: (`RCMD_ID`, `USR_ID`)
- 참조(제약 없음): (RCMD_ID) → `ITV_EXP_FLW_RCMD`(RCMD_ID)
- 인덱스 `IX_ITV_EXP_FLW_ADPT_01`: (USR_ID)
- CHECK `CK_ITV_EXP_FLW_ADPT_01`: `(DEL_YN IN ('Y', 'N'))`
- CHECK `CK_ITV_EXP_FLW_ADPT_02`: `(ADPT_MTHD IN ('CLICK', 'SPOKEN'))`

<a id="ITV_EXP_FLW_RCMD"></a>

#### `ITV_EXP_FLW_RCMD`

**경력 꼬리 질문 추천** · 면접 중에 AI가 추천한 꼬리 질문 하나가 한 줄

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `RCMD_ID` | 추천 ID | VARCHAR2(20 CHAR) | N | PK | EFR + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리. 예 EFR2026120500000001. 시퀀스 ITV_EXP_SEQ |
| 2 | `INTV_SESS_ID` | 면접 방 ID | VARCHAR2(20 CHAR) | N | 참조 | 어느 방의 추천인가 → ITV_EXP_INTV_SESS.INTV_SESS_ID |
| 3 | `UTTR_ID` | 받아 적은 말 ID | VARCHAR2(20 CHAR) | Y | 참조 | 보고 만든 말 → ITV_EXP_INTV_UTTR.UTTR_ID |
| 4 | `QST_ID` | 질문 ID | VARCHAR2(20 CHAR) | Y | 참조 | 이어 묻는 질문 → ITV_EXP_QST_DTL.QST_ID. 모르면 NULL |
| 5 | `PREP_QST_ID` | 추천한 예상 꼬리 질문 | VARCHAR2(20 CHAR) | Y | 참조 | ITV_EXP_QST_DTL.QST_ID 를 가리킨다. 출처가 PREPARED 일 때만 |
| 6 | `ORGN_TYPE` | 출처 | VARCHAR2(20 CHAR) | N |  | PREPARED(예상 꼬리 질문을 추천) · ANSWER(답변에서 새로 만듦) |
| 7 | `AGENT_RCMD_KEY` | Agent 추천 번호 | VARCHAR2(50 CHAR) | Y |  | Agent 가 실시간 이벤트에 붙인 번호(예 f-3-1-0). 같은 추천을 다시 보내도 한 번만 넣는 데 쓴다 |
| 8 | `RCMD_TXT` | 추천한 질문 글 | VARCHAR2(1000 CHAR) | N |  |  |
| 9 | `RATNL` | 추천한 까닭 | VARCHAR2(500 CHAR) | Y |  |  |
| 10 | `AI_MODEL_NM` | AI 모델 이름 | VARCHAR2(100 CHAR) | Y |  | 추천을 만든 AI 모델 이름(Agent 가 저장 요청에 보낸 model. 12/14 설계 공통 규칙 B4, 2026-12-15) |
| 11 | `PROMPT_VER` | 지시문 판 | VARCHAR2(30 CHAR) | Y |  | 추천을 만든 지시문 판(서버 글자 follow-up-v1. 2026-12-15). 미리 만든 추천(PREPARED)은 비운다 |
| 12 | `REG_ID` | 등록아이디 | VARCHAR2(75 CHAR) | N |  | 늘 SYSTEM(Agent 가 보낸 것을 서버가 넣는다) |
| 13 | `REG_DT` | 등록일 | TIMESTAMP | N |  | 넣은 때 |
| 14 | `UPD_ID` | 수정아이디 | VARCHAR2(75 CHAR) | N |  | 마지막으로 고친 사람의 녹스아이디(작업이면 SYSTEM). 처음 넣을 때는 등록아이디와 같다 |
| 15 | `UPD_DT` | 수정일 | TIMESTAMP | N |  | 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |
| 16 | `DEL_YN` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다 |

- 기본 키 `PK_ITV_EXP_FLW_RCMD`: (`RCMD_ID`)
- 참조(제약 없음): (INTV_SESS_ID) → `ITV_EXP_INTV_SESS`(INTV_SESS_ID)
- 참조(제약 없음): (UTTR_ID) → `ITV_EXP_INTV_UTTR`(UTTR_ID)
- 참조(제약 없음): (QST_ID) → `ITV_EXP_QST_DTL`(QST_ID)
- 참조(제약 없음): (PREP_QST_ID) → `ITV_EXP_QST_DTL`(QST_ID)
- 인덱스 `IX_ITV_EXP_FLW_RCMD_01`: (INTV_SESS_ID, AGENT_RCMD_KEY)
- 인덱스 `IX_ITV_EXP_FLW_RCMD_02`: (UTTR_ID)
- 인덱스 `IX_ITV_EXP_FLW_RCMD_03`: (QST_ID)
- 인덱스 `IX_ITV_EXP_FLW_RCMD_04`: (PREP_QST_ID)
- CHECK `CK_ITV_EXP_FLW_RCMD_01`: `(DEL_YN IN ('Y', 'N'))`
- CHECK `CK_ITV_EXP_FLW_RCMD_02`: `(REGEXP_LIKE(RCMD_ID, '^EFR[0-9]{16}$'))`
- CHECK `CK_ITV_EXP_FLW_RCMD_03`: `(ORGN_TYPE IN ('PREPARED', 'ANSWER'))`
- CHECK `CK_ITV_EXP_FLW_RCMD_04`: `((ORGN_TYPE = 'PREPARED' AND PREP_QST_ID IS NOT NULL) OR (ORGN_TYPE = 'ANSWER' AND PREP_QST_ID IS NULL))`

<a id="ITV_EXP_INTV_RPT"></a>

#### `ITV_EXP_INTV_RPT`

**경력 AI 리포트** · 면접 한 번의 면접 뒤 리포트가 한 줄(면접 하나에 하나). 방이 끝나면 생긴다

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `INTV_ID` | 면접 키 | VARCHAR2(20 CHAR) | N | PK, 참조 | 기본 키. 어느 면접의 리포트인가 → ITV_EXP_INTV_SCHD.INTV_ID(1 : 0..1) |
| 2 | `RPT_STAT` | 리포트 상태 | VARCHAR2(20 CHAR) | N |  | PENDING(대기) · RUNNING(하는 중) · RETRY(다시 시도 기다림) · SUCCEEDED(됨) · FAILED(실패) · SKIPPED(하지 않음) |
| 3 | `CONT` | 내용 | CLOB | Y |  | 리포트 전체(JSON 하나. 한 줄 제목 · 전체 의견 · 리포트 항목마다 잘 드러남 · 미흡 · 확인 안 됨 · 인용, 확인할 점마다 확인됐는지). 만들기 전이면 NULL |
| 4 | `AI_MODEL_NM` | AI 모델 이름 | VARCHAR2(100 CHAR) | Y |  | 만들 때 쓴 AI 모델 이름 |
| 5 | `PROMPT_VER` | 지시문 판 | VARCHAR2(30 CHAR) | Y |  | 만들 때 쓴 지시문 판(서버 글자 interview-report-v4. 12/14 설계 공통 규칙 B4, 2026-12-15. v4 는 2026-12-25: 리포트 작성 설정대로 쓴다) |
| 6 | `ATMPT_CNT` | 시도 횟수 | NUMBER(3) | N |  | 처음 0. 시도를 시작할 때마다 1씩 는다. 다시 받아 적은 말이 와 다시 만들면 0. 최대는 서버 설정(지금 3번) |
| 7 | `LAST_ATMPT_DT` | 마지막 시도 일시 | TIMESTAMP | Y |  | 마지막으로 시도를 시작한 때. 시작하기 전(PENDING)이면 NULL. 하는 중인 채로 오래 멈춘 작업을 찾는 데 쓴다 |
| 8 | `NEXT_ATMPT_DT` | 다음 시도 일시 | TIMESTAMP | Y |  | 다음에 다시 시도할 때. RETRY 일 때만 |
| 9 | `FAIL_RSN` | 실패 까닭 | VARCHAR2(1000 CHAR) | Y |  |  |
| 10 | `SKIP_RSN` | 만들지 않은 까닭 | VARCHAR2(30 CHAR) | Y |  | NO_AGENT(맞는 에이전트 없음) · AGENT_OFF(사용 여부 N) · LIVE_OFF(면접 AI 사용 여부 N). SKIPPED 일 때만 |
| 11 | `GEN_DT` | 생성 완료 일시 | TIMESTAMP | Y |  | 다 만든 때 |
| 12 | `REG_ID` | 등록아이디 | VARCHAR2(75 CHAR) | N |  | 늘 SYSTEM(방이 끝나면 서버가 넣는다) |
| 13 | `REG_DT` | 등록일 | TIMESTAMP | N |  | 넣은 때 |
| 14 | `UPD_ID` | 수정아이디 | VARCHAR2(75 CHAR) | N |  | 마지막으로 고친 사람의 녹스아이디(작업이면 SYSTEM). 처음 넣을 때는 등록아이디와 같다 |
| 15 | `UPD_DT` | 수정일 | TIMESTAMP | N |  | 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |
| 16 | `DEL_YN` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다 |

- 기본 키 `PK_ITV_EXP_INTV_RPT`: (`INTV_ID`)
- 참조(제약 없음): (INTV_ID) → `ITV_EXP_INTV_SCHD`(INTV_ID)
- 인덱스 `IX_ITV_EXP_INTV_RPT_01`: (RPT_STAT, NEXT_ATMPT_DT)
- CHECK `CK_ITV_EXP_INTV_RPT_01`: `(DEL_YN IN ('Y', 'N'))`
- CHECK `CK_ITV_EXP_INTV_RPT_02`: `(RPT_STAT IN ('PENDING', 'RUNNING', 'RETRY', 'SUCCEEDED', 'FAILED', 'SKIPPED'))`
- CHECK `CK_ITV_EXP_INTV_RPT_03`: `(ATMPT_CNT >= 0)`
- CHECK `CK_ITV_EXP_INTV_RPT_04`: `((RPT_STAT = 'RETRY' AND NEXT_ATMPT_DT IS NOT NULL) OR (RPT_STAT <> 'RETRY' AND NEXT_ATMPT_DT IS NULL))`
- CHECK `CK_ITV_EXP_INTV_RPT_05`: `((RPT_STAT = 'SKIPPED' AND SKIP_RSN IN ('NO_AGENT', 'AGENT_OFF', 'LIVE_OFF')) OR (RPT_STAT <> 'SKIPPED' AND SKIP_RSN IS NULL))`

<a id="ITV_EXP_INTV_SCHD"></a>

#### `ITV_EXP_INTV_SCHD`

**경력 면접 일정** · 면접 한 번이 한 줄. 불러올 때 생기고, 방 · 리포트 · 메일이 이 표의 면접 키로 이어진다

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `INTV_ID` | 면접 키 | VARCHAR2(20 CHAR) | N | PK | 우리가 만든다. 화면 주소 · Agent 연결 · 면접 방 · 리포트 · 메일이 이 키를 쓴다(2026-12-05 사용자 "면접 키값을 우리가 만들어 사용하고 채용면접시스템에서 주는 건 기록용으로"). EIV + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리. 예 EIV2026120500000001. 시퀀스 ITV_EXP_SEQ |
| 2 | `AGENT_ID` | 에이전트 ID | VARCHAR2(20 CHAR) | Y | 참조 | 맞춘 에이전트 → ITV_AGENT_MST.AGENT_ID. 지원자의 유형 + 면접 종류 코드로 찾는다. 맞추지 못했으면 NULL |
| 3 | `APLCNT_NO` | 지원자ID | VARCHAR2(20 CHAR) | N |  | 채용 시스템이 지원 한 건마다 새로 만든다(같은 사람이 다시 지원해도 새 ID. 2026-12-05 사용자) |
| 4 | `INTV_TYPE_CD` | 면접 종류 코드 | VARCHAR2(30 CHAR) | N |  | 기술면접 TECH · HR면접 HR(2026-12-24). 경력 에이전트의 면접 종류 코드(ITV_AGENT_MST.INTV_TYPE_CD)와 견준다 |
| 5 | `MATCH_STAT` | 맞춘 결과 | VARCHAR2(20 CHAR) | N |  | MATCHED(맞춤) · DUPLICATE(같은 지원자의 같은 면접 종류가 이미 있음) · UNKNOWN_KIND(그 유형에 없는 면접 종류) · NO_TYPE(지원자의 유형을 정하지 못함) · NO_APPLICANT(기본사항에 없는 지원자) |
| 6 | `SCHD_NO` | 채용 시스템 면접ID | VARCHAR2(30 CHAR) | N |  | 채용 면접 시스템의 면접ID. 기록용. 다시 불러올 때 같은 면접을 찾는 데만 쓴다 |
| 7 | `STRT_DT` | 시작 시각 | TIMESTAMP | N |  | 면접일 포함 |
| 8 | `END_DT` | 끝 시각 | TIMESTAMP | Y |  | 이 시각은 포함하지 않는다. 뷰에 없거나 시작보다 늦지 않으면 NULL |
| 9 | `PLACE_NM` | 장소 | VARCHAR2(100 CHAR) | Y |  |  |
| 10 | `REG_ID` | 등록아이디 | VARCHAR2(75 CHAR) | N |  | 불러오기를 누른 관리자의 녹스아이디. 작업이 불러왔으면 SYSTEM |
| 11 | `REG_DT` | 등록일 | TIMESTAMP | N |  | 넣은 때 |
| 12 | `UPD_ID` | 수정아이디 | VARCHAR2(75 CHAR) | N |  | 마지막으로 고친 사람의 녹스아이디(작업이면 SYSTEM). 처음 넣을 때는 등록아이디와 같다 |
| 13 | `UPD_DT` | 수정일 | TIMESTAMP | N |  | 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |
| 14 | `DEL_YN` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 이번 불러오기에 오지 않아 지운 줄(같은 면접ID가 다시 오면 N 으로 되살린다). 면접일이 지났거나 면접 방을 시작한 일정은 지우지 않는다(진행하지 않은 일정이 다른 면접ID 로 다시 등록되면 지운다. 새 일정이 함께 오는 동안에는 다시 와도 되살리지 않는다) |

- 기본 키 `PK_ITV_EXP_INTV_SCHD`: (`INTV_ID`)
- 참조(제약 없음): (AGENT_ID) → `ITV_AGENT_MST`(AGENT_ID)
- 인덱스 `IX_ITV_EXP_INTV_SCHD_01`: (SCHD_NO)
- 인덱스 `IX_ITV_EXP_INTV_SCHD_02`: (APLCNT_NO, MATCH_STAT, STRT_DT)
- 인덱스 `IX_ITV_EXP_INTV_SCHD_03`: (STRT_DT)
- 인덱스 `IX_ITV_EXP_INTV_SCHD_04`: (AGENT_ID)
- CHECK `CK_ITV_EXP_INTV_SCHD_01`: `(DEL_YN IN ('Y', 'N'))`
- CHECK `CK_ITV_EXP_INTV_SCHD_02`: `(REGEXP_LIKE(INTV_ID, '^EIV[0-9]{16}$'))`
- CHECK `CK_ITV_EXP_INTV_SCHD_03`: `(MATCH_STAT IN ('MATCHED', 'DUPLICATE', 'UNKNOWN_KIND', 'NO_TYPE', 'NO_APPLICANT'))`
- CHECK `CK_ITV_EXP_INTV_SCHD_04`: `((MATCH_STAT = 'MATCHED' AND AGENT_ID IS NOT NULL) OR (MATCH_STAT <> 'MATCHED' AND AGENT_ID IS NULL))`
- CHECK `CK_ITV_EXP_INTV_SCHD_05`: `(END_DT IS NULL OR END_DT > STRT_DT)`

<a id="ITV_EXP_INTV_SCHD_INTVR"></a>

#### `ITV_EXP_INTV_SCHD_INTVR`

**경력 면접 일정 면접위원** · 면접 한 번 × 면접위원 한 명이 한 줄. 일정을 다시 받으면 빠진 사람은 지우고 새 사람은 넣고 남는 사람의 줄은 그대로 둔다. 면접위원 권한의 근거다

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `INTV_ID` | 면접 키 | VARCHAR2(20 CHAR) | N | PK, 참조 | 어느 면접인가 → ITV_EXP_INTV_SCHD.INTV_ID |
| 2 | `USR_ID` | 면접위원 녹스아이디 | VARCHAR2(75 CHAR) | N | PK | 이름 · 부서는 저장하지 않고 사내 사람 정보에서 찾는다(없으면 -) |
| 3 | `ATND_YN` | 참석 여부 | VARCHAR2(1 CHAR) | Y |  | Y = 면접위원이 면접일에 면접 방에 들어왔다(서버가 저절로 넣는다). 비어 있으면 아직 들어오지 않은 것이다. 불참이라는 뜻이 아니고 N 은 쓰지 않는다. 일정을 다시 받아도 남는 사람은 그대로 두고, 면접 날짜가 바뀌면 비운다 |
| 4 | `LAST_ATND_DT` | 마지막 참석 일시 | TIMESTAMP | Y |  | 참석(ATND_YN = Y)한 면접위원의 화면이 면접일에 면접 방에서 마지막으로 "지금 있다"고 알린 때(2026-12-18. 화면이 20초쯤마다 알린다). 이때부터 정해 둔 시간(기본 60초) 안이면 화면에 접속 중으로 보인다. 참석이 비어 있으면 이 칸도 비어 있다. 이 칸만 바꿀 때는 수정아이디 · 수정일을 바꾸지 않는다. 면접 날짜가 바뀌면 참석과 함께 비운다 |
| 5 | `REG_ID` | 등록아이디 | VARCHAR2(75 CHAR) | N |  | 불러오기를 누른 관리자의 녹스아이디. 작업이 불러왔으면 SYSTEM |
| 6 | `REG_DT` | 등록일 | TIMESTAMP | N |  | 그 면접위원이 그 일정에 처음 들어온 불러오기 때 |
| 7 | `UPD_ID` | 수정아이디 | VARCHAR2(75 CHAR) | N |  | 마지막으로 고친 사람의 녹스아이디(작업이면 SYSTEM, 참석이 기록되면 그 면접위원). 처음 넣을 때는 등록아이디와 같다 |
| 8 | `UPD_DT` | 수정일 | TIMESTAMP | N |  | 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |
| 9 | `DEL_YN` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | 늘 N(일정에서 빠진 면접위원의 줄은 실제로 지운다) |

- 기본 키 `PK_ITV_EXP_INTV_SCHD_INTVR`: (`INTV_ID`, `USR_ID`)
- 참조(제약 없음): (INTV_ID) → `ITV_EXP_INTV_SCHD`(INTV_ID)
- 인덱스 `IX_ITV_EXP_INTV_SCHD_INTVR_01`: (USR_ID)
- CHECK `CK_ITV_EXP_INTV_SCHD_INTVR_01`: `(DEL_YN IN ('Y', 'N'))`
- CHECK `CK_ITV_EXP_INTV_SCHD_INTVR_02`: `(ATND_YN = 'Y')`

<a id="ITV_EXP_INTV_SESS"></a>

#### `ITV_EXP_INTV_SESS`

**경력 면접 방** · 면접 한 번의 방이 한 줄(면접 하나에 방 하나). 면접위원이 방을 열 때 생긴다

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `INTV_SESS_ID` | 면접 방 ID | VARCHAR2(20 CHAR) | N | PK | ERM + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리. 예 ERM2026120500000001. 시퀀스 ITV_EXP_SEQ |
| 2 | `INTV_ID` | 면접 키 | VARCHAR2(20 CHAR) | N | 참조 | 어느 면접의 방인가 → ITV_EXP_INTV_SCHD.INTV_ID(1 : 0..1) |
| 3 | `SESS_STAT` | 방 상태 | VARCHAR2(20 CHAR) | N |  | CREATED(열었지만 시작 전) · LIVE(진행 중) · ENDED(끝남) |
| 4 | `MAIN_INTVR_ID` | 메인 면접위원 녹스아이디 | VARCHAR2(75 CHAR) | Y |  | 마이크를 맡은 면접위원(메인 면접위원)의 녹스아이디. 면접 AI를 쓰지 않거나 정하기 전이면 NULL |
| 5 | `STT_MODEL_NM` | 음성 인식 모델 이름 | VARCHAR2(100 CHAR) | Y |  | 면접 뒤 다시 받아 적은(POST) 모델. Agent 가 보내지 않으면 unknown. NULL = 아직 다시 받아 적지 않음(값이 있으면 늦게 온 실시간 받아 적기는 받지 않는다) |
| 6 | `STRT_DT` | 시작 일시 | TIMESTAMP | Y |  | 시작한 때 |
| 7 | `STRT_ID` | 시작자 녹스아이디 | VARCHAR2(75 CHAR) | Y |  | 시작을 누른 면접위원의 녹스아이디 |
| 8 | `END_DT` | 종료 일시 | TIMESTAMP | Y |  | 끝낸 때 |
| 9 | `END_ID` | 종료자 녹스아이디 | VARCHAR2(75 CHAR) | Y |  | 끝내기를 누른 면접위원의 녹스아이디 |
| 10 | `REG_ID` | 등록아이디 | VARCHAR2(75 CHAR) | N |  | 방을 연 면접위원의 녹스아이디 |
| 11 | `REG_DT` | 등록일 | TIMESTAMP | N |  | 넣은 때 |
| 12 | `UPD_ID` | 수정아이디 | VARCHAR2(75 CHAR) | N |  | 마지막으로 고친 사람의 녹스아이디(작업이면 SYSTEM). 처음 넣을 때는 등록아이디와 같다 |
| 13 | `UPD_DT` | 수정일 | TIMESTAMP | N |  | 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |
| 14 | `DEL_YN` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다 |

- 기본 키 `PK_ITV_EXP_INTV_SESS`: (`INTV_SESS_ID`)
- 참조(제약 없음): (INTV_ID) → `ITV_EXP_INTV_SCHD`(INTV_ID)
- 인덱스 `IX_ITV_EXP_INTV_SESS_01`: (INTV_ID)
- CHECK `CK_ITV_EXP_INTV_SESS_01`: `(DEL_YN IN ('Y', 'N'))`
- CHECK `CK_ITV_EXP_INTV_SESS_02`: `(REGEXP_LIKE(INTV_SESS_ID, '^ERM[0-9]{16}$'))`
- CHECK `CK_ITV_EXP_INTV_SESS_03`: `(SESS_STAT IN ('CREATED', 'LIVE', 'ENDED'))`
- CHECK `CK_ITV_EXP_INTV_SESS_04`: `(STRT_DT IS NOT NULL OR SESS_STAT = 'CREATED')`
- CHECK `CK_ITV_EXP_INTV_SESS_05`: `(END_DT IS NOT NULL OR SESS_STAT <> 'ENDED')`

<a id="ITV_EXP_INTV_UTTR"></a>

#### `ITV_EXP_INTV_UTTR`

**경력 받아 적은 말** · 방에서 받아 적은 말 한 토막이 한 줄. 실시간(LIVE)과 면접 뒤 다시 받아 적은 것(POST)이 따로 있다

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `UTTR_ID` | 받아 적은 말 ID | VARCHAR2(20 CHAR) | N | PK | EUT + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리. 예 EUT2026120500000001. 시퀀스 ITV_EXP_SEQ |
| 2 | `INTV_SESS_ID` | 면접 방 ID | VARCHAR2(20 CHAR) | N | 참조 | 어느 방의 말인가 → ITV_EXP_INTV_SESS.INTV_SESS_ID |
| 3 | `QST_ID` | 질문 ID | VARCHAR2(20 CHAR) | Y | 참조 | 어느 질문에 대한 말인가 → ITV_EXP_QST_DTL.QST_ID. 모르면 NULL |
| 4 | `TRNSCR_SRC` | 받아 적기 출처 | VARCHAR2(10 CHAR) | N |  | LIVE(면접 중 실시간) · POST(면접 뒤 전체 음성을 다시 받아 적음). POST 는 받을 때마다 앞의 줄을 실제로 지우고 새로 넣는다 |
| 5 | `SEQ` | 순번 | NUMBER(10,0) | N |  | 방 · 출처 안의 순번(1부터) |
| 6 | `SPKR` | 말한 사람 | VARCHAR2(20 CHAR) | N |  | INTERVIEWER(면접위원) · CANDIDATE(지원자) · UNKNOWN(미확인) |
| 7 | `SPKR_MTHD` | 말한 사람 판정 방법 | VARCHAR2(20 CHAR) | Y |  | 말한 사람을 어떻게 알아냈나 MANUAL · QUESTION_MATCH · RULE · LLM · CHANNEL |
| 8 | `RAW_TXT` | 받아 적은 글 | VARCHAR2(1000 CHAR) | Y |  | 받아 적은 그대로(비어 있으면 다듬은 글). 둘 다 빈 말은 넣지 않는다. 1000자를 넘는 부분은 서버가 자른다 |
| 9 | `RFN_TXT` | 다듬은 글 | VARCHAR2(1000 CHAR) | Y |  | 다듬기 전이면 NULL |
| 10 | `STRT_OFST_MS` | 말 시작 시점 | NUMBER(10) | Y |  | 방을 시작한 때부터 말이 시작된 때까지(1/1000초) |
| 11 | `END_OFST_MS` | 말 끝 시점 | NUMBER(10) | Y |  | 방을 시작한 때부터 말이 끝난 때까지(1/1000초) |
| 12 | `REG_ID` | 등록아이디 | VARCHAR2(75 CHAR) | N |  | 늘 SYSTEM(Agent 가 보낸 것을 서버가 넣는다) |
| 13 | `REG_DT` | 등록일 | TIMESTAMP | N |  | 넣은 때 |
| 14 | `UPD_ID` | 수정아이디 | VARCHAR2(75 CHAR) | N |  | 마지막으로 고친 사람의 녹스아이디(작업이면 SYSTEM). 처음 넣을 때는 등록아이디와 같다 |
| 15 | `UPD_DT` | 수정일 | TIMESTAMP | N |  | 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |
| 16 | `DEL_YN` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다 |

- 기본 키 `PK_ITV_EXP_INTV_UTTR`: (`UTTR_ID`)
- 참조(제약 없음): (INTV_SESS_ID) → `ITV_EXP_INTV_SESS`(INTV_SESS_ID)
- 참조(제약 없음): (QST_ID) → `ITV_EXP_QST_DTL`(QST_ID)
- 인덱스 `IX_ITV_EXP_INTV_UTTR_01`: (INTV_SESS_ID, TRNSCR_SRC, SEQ)
- 인덱스 `IX_ITV_EXP_INTV_UTTR_02`: (QST_ID)
- CHECK `CK_ITV_EXP_INTV_UTTR_01`: `(DEL_YN IN ('Y', 'N'))`
- CHECK `CK_ITV_EXP_INTV_UTTR_02`: `(REGEXP_LIKE(UTTR_ID, '^EUT[0-9]{16}$'))`
- CHECK `CK_ITV_EXP_INTV_UTTR_03`: `(TRNSCR_SRC IN ('LIVE', 'POST'))`
- CHECK `CK_ITV_EXP_INTV_UTTR_04`: `(SPKR IN ('INTERVIEWER', 'CANDIDATE', 'UNKNOWN'))`
- CHECK `CK_ITV_EXP_INTV_UTTR_05`: `(SPKR_MTHD IS NULL OR SPKR_MTHD IN ('MANUAL', 'QUESTION_MATCH', 'RULE', 'LLM', 'CHANNEL'))`

<a id="ITV_EXP_MAIL_SEND"></a>

#### `ITV_EXP_MAIL_SEND`

**경력 메일 발송** · 면접 한 번 × 받는 면접위원 한 명이 한 줄. AI 리포트 메일을 보낸 기록

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `INTV_ID` | 면접 키 | VARCHAR2(20 CHAR) | N | PK, 참조 | 어느 리포트의 메일인가 → ITV_EXP_INTV_RPT.INTV_ID |
| 2 | `USR_ID` | 받는 면접위원의 녹스아이디 | VARCHAR2(75 CHAR) | N | PK |  |
| 3 | `SEND_STAT` | 발송 상태 | VARCHAR2(20 CHAR) | N |  | PENDING(대기) · RUNNING(보내는 중) · RETRY(다시 시도 기다림) · SUCCEEDED(보냄) · FAILED(실패). SKIPPED 는 제약에만 있고 넣지 않는다(보내지 않는 면접은 줄이 없다) |
| 4 | `RCPT_EMAIL` | 보낸 주소 | VARCHAR2(200 CHAR) | Y |  | 보낼 때 사내 사람 정보에서 읽어 남긴다 |
| 5 | `RCPT_EMAIL_ENC` | 보낸 주소 암호문 | VARCHAR2(300 CHAR) | Y |  | RCPT_EMAIL 을 암호화한 값(열쇠가 있으면 되돌린다). 지금은 늘 NULL: 사내에서 암호화를 붙일 때 채우고, 그 뒤 평문 칸 RCPT_EMAIL 을 지운다(2026-12-17) |
| 6 | `RCPT_EMAIL_HASH` | 보낸 주소 해시 | VARCHAR2(300 CHAR) | Y |  | RCPT_EMAIL 의 해시 값(되돌릴 수 없다). 같은 값을 찾을 때 쓴다. 지금은 늘 NULL: 사내에서 암호화를 붙일 때 채운다(2026-12-17) |
| 7 | `ATMPT_CNT` | 시도 횟수 | NUMBER(3) | N |  | 처음 0. 시도를 시작할 때마다 1씩 는다. 다시 보내기를 걸면 0. 최대는 서버 설정(지금 3번) |
| 8 | `LAST_ATMPT_DT` | 마지막 시도 일시 | TIMESTAMP | Y |  | 마지막으로 시도를 시작한 때. 시작하기 전(PENDING)이면 NULL. 하는 중인 채로 오래 멈춘 작업을 찾는 데 쓴다 |
| 9 | `NEXT_ATMPT_DT` | 다음 시도 일시 | TIMESTAMP | Y |  | 다음에 다시 시도할 때. RETRY 일 때만 |
| 10 | `FAIL_RSN` | 실패 까닭 | VARCHAR2(1000 CHAR) | Y |  | 예: 받는 사람의 메일 주소가 없습니다 |
| 11 | `SEND_DT` | 발송 일시 | TIMESTAMP | Y |  | 보낸 때 |
| 12 | `REG_ID` | 등록아이디 | VARCHAR2(75 CHAR) | N |  | 늘 SYSTEM(리포트가 만들어지면 서버가 넣는다) |
| 13 | `REG_DT` | 등록일 | TIMESTAMP | N |  | 넣은 때 |
| 14 | `UPD_ID` | 수정아이디 | VARCHAR2(75 CHAR) | N |  | 마지막으로 고친 사람의 녹스아이디(작업이면 SYSTEM). 처음 넣을 때는 등록아이디와 같다 |
| 15 | `UPD_DT` | 수정일 | TIMESTAMP | N |  | 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |
| 16 | `DEL_YN` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다 |

- 기본 키 `PK_ITV_EXP_MAIL_SEND`: (`INTV_ID`, `USR_ID`)
- 참조(제약 없음): (INTV_ID) → `ITV_EXP_INTV_RPT`(INTV_ID)
- 인덱스 `IX_ITV_EXP_MAIL_SEND_01`: (SEND_STAT, NEXT_ATMPT_DT)
- 인덱스 `IX_ITV_EXP_MAIL_SEND_02`: (USR_ID)
- CHECK `CK_ITV_EXP_MAIL_SEND_01`: `(DEL_YN IN ('Y', 'N'))`
- CHECK `CK_ITV_EXP_MAIL_SEND_02`: `(SEND_STAT IN ('PENDING', 'RUNNING', 'RETRY', 'SUCCEEDED', 'FAILED', 'SKIPPED'))`
- CHECK `CK_ITV_EXP_MAIL_SEND_03`: `(ATMPT_CNT >= 0)`
- CHECK `CK_ITV_EXP_MAIL_SEND_04`: `((SEND_STAT = 'RETRY' AND NEXT_ATMPT_DT IS NOT NULL) OR (SEND_STAT <> 'RETRY' AND NEXT_ATMPT_DT IS NULL))`

<a id="ITV_EXP_QST_ASK"></a>

#### `ITV_EXP_QST_ASK`

**경력 물었음 표시** · 면접위원이 준비된 질문 또는 채택한 추천에 "물었음"을 표시한 것이 한 줄. 표시를 끄면 줄을 실제로 지운다

| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |
|---|---|---|---|---|---|---|
| 1 | `ASK_MARK_ID` | 물었음 표시 ID | VARCHAR2(20 CHAR) | N | PK | EAM + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리. 예 EAM2026120500000001. 시퀀스 ITV_EXP_SEQ |
| 2 | `USR_ID` | 면접위원 녹스아이디 | VARCHAR2(75 CHAR) | N |  | 누구의 표시인가(손으로 누른 사람. 받아 적은 말로 저절로 붙으면 메인 면접위원) |
| 3 | `QST_ID` | 질문 ID | VARCHAR2(20 CHAR) | Y | 참조 | 물은 준비된 질문 · 예상 꼬리 질문 → ITV_EXP_QST_DTL.QST_ID |
| 4 | `RCMD_ID` | 추천 ID | VARCHAR2(20 CHAR) | Y | 참조 | 물은 꼬리 질문(답변에서 만든 것) → ITV_EXP_FLW_RCMD.RCMD_ID |
| 5 | `ASK_SEQ` | 표시 때 말 순번 | NUMBER(10,0) | Y |  | 표시한 때의 받아 적은 말 순번 |
| 6 | `REG_ID` | 등록아이디 | VARCHAR2(75 CHAR) | N |  | 표시한 면접위원의 녹스아이디 |
| 7 | `REG_DT` | 등록일 | TIMESTAMP | N |  | 넣은 때 |
| 8 | `UPD_ID` | 수정아이디 | VARCHAR2(75 CHAR) | N |  | 마지막으로 고친 사람의 녹스아이디(작업이면 SYSTEM). 처음 넣을 때는 등록아이디와 같다 |
| 9 | `UPD_DT` | 수정일 | TIMESTAMP | N |  | 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 |
| 10 | `DEL_YN` | 삭제 유무 | VARCHAR2(1 CHAR) | N |  | 늘 N(지울 때는 줄을 실제로 지운다) |

- 기본 키 `PK_ITV_EXP_QST_ASK`: (`ASK_MARK_ID`)
- 참조(제약 없음): (QST_ID) → `ITV_EXP_QST_DTL`(QST_ID)
- 참조(제약 없음): (RCMD_ID) → `ITV_EXP_FLW_RCMD`(RCMD_ID)
- 인덱스 `IX_ITV_EXP_QST_ASK_03`: (USR_ID, QST_ID)
- 인덱스 `IX_ITV_EXP_QST_ASK_04`: (USR_ID, RCMD_ID)
- 인덱스 `IX_ITV_EXP_QST_ASK_01`: (QST_ID)
- 인덱스 `IX_ITV_EXP_QST_ASK_02`: (RCMD_ID)
- CHECK `CK_ITV_EXP_QST_ASK_01`: `(DEL_YN IN ('Y', 'N'))`
- CHECK `CK_ITV_EXP_QST_ASK_02`: `(REGEXP_LIKE(ASK_MARK_ID, '^EAM[0-9]{16}$'))`
- CHECK `CK_ITV_EXP_QST_ASK_03`: `((QST_ID IS NOT NULL AND RCMD_ID IS NULL) OR (QST_ID IS NULL AND RCMD_ID IS NOT NULL))`

