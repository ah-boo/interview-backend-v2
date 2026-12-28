-- 새 구상(docs/20261204/new-grad-generation-db.md)의 신입 사전 리포트 · 질문 묶음 · 질문 · 물었음 표시와 면접 종류별 리포트 표 5개. Oracle 19c.
-- tools/db/build-newgrad-generation-20261204.js 가 만든다. 손으로 고치지 않는다.
-- 2026-12-14 손으로 더함(사용자 결정. 만드는 순서: 공통 사전 리포트 → 면접 종류별 요약 + 확인할 점 → 질문):
--   면접 종류별 리포트 ITV_NEW_TYPE_RPT, 그 칸 new_grad_check_point, 질문 묶음의 TYPE_RPT_ID, 질문의 check_point_id.
-- 2026-12-15 손으로 더함(P037): 질문의 generated_question_set_id(AI가 실제로 만든 묶음) · 외래 키 · 인덱스 · check_9.
-- 2026-12-15 손으로 바꿈(사용자 결정): 표 new_grad_check_point 와 질문의 check_point_id(· check_6 · 외래 키 · 인덱스)를 지우고,
--   요약과 확인할 점을 면접 종류별 리포트의 JSON 칸 둘(SUMM_ITM · CHK_PNT)에 넣는다. 질문은 질문 유형으로 찾는다.
-- 시퀀스는 sequences.sql, 채용 시즌(ITV_NEW_RECRT_MST)은 new-grad-db.sql 이 먼저 만든다.
-- 2026-12-19 손으로 바꿈(사용자 결정): 계정(녹스아이디)이 들어가는 칸을 사용자 ID 로 — EMP_NO → USR_ID, MAIN_INTVR_EMP_NO → MAIN_INTVR_ID, RECRTR_EMP_NO → RECRTR_ID. 면접위원 표의 KNOX_ID(USR_ID 와 같은 값)는 지웠다.
-- 2026-12-15 손으로 바꿈(사용자 결정): 질문의 generated_question_set_id(· check_9 · 외래 키 · 인덱스)와 referenced_information 을 지웠다(읽는 곳이 없거나 늘 비어 있었다).
-- 2026-12-15 손으로 더함(사용자 결정: 질문과 꼬리 질문은 한 표에 둔다): 질문의 check_10(꼬리 질문은 준비된 질문 칸 7개가 비어 있다).
-- 2026-12-15 손으로 더함(사용자 결정): 면접 종류별 리포트의 CARR_SUMM(그 면접 종류에서 볼 학력 · 경력 요약).
-- 2026-12-24 손으로 바꿈(사용자 결정: 새 Agent 로 옮긴다. 칸은 그대로 두고 넣는 모양만 바꾼다): 사전 리포트는 새 Agent 가 만든다.
--   핵심 이력은 CARR_SUMM, 검증해야 할 내용은 CHK_PNT 에 넣고, SUMM_ITM 과 ITV_NEW_PRE_RPT.CONT 는 비운다. 칸 설명만 고쳤다.

-- 사전 리포트
CREATE TABLE ITV_NEW_PRE_RPT (
  PRE_RPT_ID    VARCHAR2(20 CHAR) NOT NULL,
  RECRT_ID      VARCHAR2(20 CHAR) NOT NULL,
  APLCNT_NO     VARCHAR2(20 CHAR) NOT NULL,
  CUR_YN        VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  GEN_STAT      VARCHAR2(20 CHAR) NOT NULL,
  CRT_CAUSE     VARCHAR2(30 CHAR) NOT NULL,
  REGEN_NEED_YN VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  ATMPT_CNT     NUMBER(3) DEFAULT 1 NOT NULL,
  LAST_ATMPT_DT TIMESTAMP NOT NULL,
  NEXT_ATMPT_DT TIMESTAMP,
  CONT          CLOB,
  FAIL_RSN      VARCHAR2(1000 CHAR),
  AI_MODEL_NM   VARCHAR2(100 CHAR),
  PROMPT_VER    VARCHAR2(30 CHAR),
  GEN_DT        TIMESTAMP,
  REG_ID        VARCHAR2(75 CHAR) NOT NULL,
  REG_DT        TIMESTAMP NOT NULL,
  UPD_ID        VARCHAR2(75 CHAR) NOT NULL,
  UPD_DT        TIMESTAMP NOT NULL,
  DEL_YN        VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  CONSTRAINT PK_ITV_NEW_PRE_RPT PRIMARY KEY (PRE_RPT_ID),
  CONSTRAINT CK_ITV_NEW_PRE_RPT_01 CHECK (DEL_YN IN ('Y', 'N')),
  CONSTRAINT CK_ITV_NEW_PRE_RPT_02 CHECK (REGEXP_LIKE(PRE_RPT_ID, '^NGP[0-9]{16}$')),
  CONSTRAINT CK_ITV_NEW_PRE_RPT_03 CHECK (GEN_STAT IN ('RUNNING', 'RETRY', 'SUCCEEDED', 'FAILED')),
  CONSTRAINT CK_ITV_NEW_PRE_RPT_04 CHECK ((GEN_STAT = 'RETRY' AND NEXT_ATMPT_DT IS NOT NULL) OR (GEN_STAT <> 'RETRY' AND NEXT_ATMPT_DT IS NULL)),
  CONSTRAINT CK_ITV_NEW_PRE_RPT_05 CHECK (CUR_YN = 'N' OR GEN_STAT = 'SUCCEEDED'),
  CONSTRAINT CK_ITV_NEW_PRE_RPT_06 CHECK (ATMPT_CNT >= 1),
  CONSTRAINT CK_ITV_NEW_PRE_RPT_07 CHECK (CRT_CAUSE IN ('FIRST', 'APPLICANT_INFO_CHANGED', 'MANUAL')),
  CONSTRAINT CK_ITV_NEW_PRE_RPT_08 CHECK (CUR_YN IN ('Y', 'N')),
  CONSTRAINT CK_ITV_NEW_PRE_RPT_09 CHECK (REGEN_NEED_YN IN ('Y', 'N'))
);
COMMENT ON TABLE ITV_NEW_PRE_RPT IS '신입 사전 리포트. 지원자의 사전 리포트를 한 번 만든 것이 한 줄. 2026-12-24 부터 AI 를 지원자마다 한 번 부르는 작업의 상태(만드는 중 · 다시 시도 · 실패)를 들고, 내용은 면접 종류별 리포트(ITV_NEW_TYPE_RPT)에 있다. 다시 만들면 줄이 늘고 지금 쓰는 줄은 현재 여부 Y';
COMMENT ON COLUMN ITV_NEW_PRE_RPT.PRE_RPT_ID IS '사전 리포트 ID. NGP + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리(앞을 0으로 채움). 예 NGP2026120400000001. 만들 때 매기고 바꾸지 않는다';
COMMENT ON COLUMN ITV_NEW_PRE_RPT.RECRT_ID IS '채용 시즌 ID. → ITV_NEW_RECRT_MST.RECRT_ID(new-grad-db.md 3.1)';
COMMENT ON COLUMN ITV_NEW_PRE_RPT.APLCNT_NO IS '접수번호. 신입 지원자 표와 (시즌, 접수번호) 글자로 잇는다(외래 키 없음, 2.3의 1번)';
COMMENT ON COLUMN ITV_NEW_PRE_RPT.CUR_YN IS '현재 여부. 지금 쓰는 줄인가. 다 만든 줄만 Y 가 될 수 있다';
COMMENT ON COLUMN ITV_NEW_PRE_RPT.GEN_STAT IS '생성 상태. RUNNING(만드는 중) · RETRY(다시 시도 기다림) · SUCCEEDED(만들어짐) · FAILED(실패)';
COMMENT ON COLUMN ITV_NEW_PRE_RPT.CRT_CAUSE IS '만든 까닭. FIRST(처음) · APPLICANT_INFO_CHANGED(지원자 정보가 바뀜) · MANUAL(사람이 다시 만들기를 누름)';
COMMENT ON COLUMN ITV_NEW_PRE_RPT.REGEN_NEED_YN IS '다시 만들기 필요 여부. 다시 만들 것인가';
COMMENT ON COLUMN ITV_NEW_PRE_RPT.ATMPT_CNT IS '시도 횟수. 이 한 번 만들기에 시도한 횟수. 시작할 때 1, 다시 시도할 때마다 1씩 는다. 최대는 서버 설정(임시 3번)';
COMMENT ON COLUMN ITV_NEW_PRE_RPT.LAST_ATMPT_DT IS '마지막 시도 일시. 마지막으로 시도를 시작한 때. 처음에는 등록일과 같다. 서버의 줄에서 차례를 기다리는 동안에는 맡은 서버가 주기적으로 새로 적는다(2026-12-25). 만드는 중이 오래 끝나지 않는 줄을 찾는 데 쓴다';
COMMENT ON COLUMN ITV_NEW_PRE_RPT.NEXT_ATMPT_DT IS '다음 시도 일시. 다음에 다시 시도할 때. 다시 시도 기다림(RETRY)일 때만 채운다';
COMMENT ON COLUMN ITV_NEW_PRE_RPT.CONT IS '내용. 2026-12-27 부터 만든 줄은 학력 · 경력 요약(JSON 하나: headline · career[label · text]. 지원자마다 AI 를 한 번 불러 만든다. 못 만들었으면 NULL). 2026-12-24 ~ 26 에 만든 줄은 늘 NULL(면접 종류마다의 내용은 ITV_NEW_TYPE_RPT 에 있다). 그전에 만든 줄은 사전 리포트 전체(JSON 하나: headline · keyPoints · strengths · checkPoints · timeline · excluded). 다 만들기 전 · 실패는 NULL';
COMMENT ON COLUMN ITV_NEW_PRE_RPT.FAIL_RSN IS '실패 까닭. 다시 시도 기다림 · 실패면 마지막 오류. 다 만들면 NULL';
COMMENT ON COLUMN ITV_NEW_PRE_RPT.AI_MODEL_NM IS 'AI 모델 이름. 만들 때 쓴 모델. 다 만든 줄만 채운다(만드는 중 · 실패는 NULL)';
COMMENT ON COLUMN ITV_NEW_PRE_RPT.PROMPT_VER IS '지시문 판. 만들 때 쓴 지시문 판(서버가 정한 글자. 지금 new-agent-report-v1, 그전 common-report-v2). 다 만든 줄만 채운다(만드는 중 · 실패는 NULL)';
COMMENT ON COLUMN ITV_NEW_PRE_RPT.GEN_DT IS '생성 완료 일시. 다 만든 때. 결과가 나오면 채운다';
COMMENT ON COLUMN ITV_NEW_PRE_RPT.REG_ID IS '등록아이디. 만들기를 누른 사람의 녹스아이디. 저녁 자동 생성은 SYSTEM';
COMMENT ON COLUMN ITV_NEW_PRE_RPT.REG_DT IS '등록일. 만들기 시작한 때';
COMMENT ON COLUMN ITV_NEW_PRE_RPT.UPD_ID IS '수정아이디. 마지막으로 고친 사람의 녹스아이디. 처음 넣을 때는 등록아이디와 같다. 다시 시도 · 상태 바꾸기 등 시스템이 고치면 SYSTEM';
COMMENT ON COLUMN ITV_NEW_PRE_RPT.UPD_DT IS '수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다';
COMMENT ON COLUMN ITV_NEW_PRE_RPT.DEL_YN IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값)';
-- ID: 'NGP' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(ITV_NEW_SEQ.NEXTVAL, 8, '0'). 시퀀스는 sequences.sql 이 먼저 만든다
-- 참조(제약 없음): ITV_NEW_PRE_RPT(RECRT_ID) -> ITV_NEW_RECRT_MST(RECRT_ID)
CREATE INDEX IX_ITV_NEW_PRE_RPT_01 ON ITV_NEW_PRE_RPT (RECRT_ID, APLCNT_NO);
CREATE INDEX IX_ITV_NEW_PRE_RPT_02 ON ITV_NEW_PRE_RPT (GEN_STAT, NEXT_ATMPT_DT);

-- 면접 종류별 리포트(2026-12-14 사용자 결정: 면접별 요약과 면접 중 핵심 검증사항을 지원자 × 면접 종류마다 한 묶음으로)
CREATE TABLE ITV_NEW_TYPE_RPT (
  TYPE_RPT_ID   VARCHAR2(20 CHAR) NOT NULL,
  RECRT_ID      VARCHAR2(20 CHAR) NOT NULL,
  APLCNT_NO     VARCHAR2(20 CHAR) NOT NULL,
  AGENT_ID      VARCHAR2(20 CHAR) NOT NULL,
  PRE_RPT_ID    VARCHAR2(20 CHAR),
  CUR_YN        VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  GEN_STAT      VARCHAR2(20 CHAR) NOT NULL,
  CRT_CAUSE     VARCHAR2(30 CHAR) NOT NULL,
  REGEN_NEED_YN VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  ATMPT_CNT     NUMBER(3) DEFAULT 1 NOT NULL,
  LAST_ATMPT_DT TIMESTAMP NOT NULL,
  NEXT_ATMPT_DT TIMESTAMP,
  FAIL_RSN      VARCHAR2(1000 CHAR),
  SUMM_ITM      CLOB,
  CHK_PNT       CLOB,
  CARR_SUMM     CLOB,
  AI_MODEL_NM   VARCHAR2(100 CHAR),
  PROMPT_VER    VARCHAR2(30 CHAR),
  GEN_DT        TIMESTAMP,
  REG_ID        VARCHAR2(75 CHAR) NOT NULL,
  REG_DT        TIMESTAMP NOT NULL,
  UPD_ID        VARCHAR2(75 CHAR) NOT NULL,
  UPD_DT        TIMESTAMP NOT NULL,
  DEL_YN        VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  CONSTRAINT PK_ITV_NEW_TYPE_RPT PRIMARY KEY (TYPE_RPT_ID),
  CONSTRAINT CK_ITV_NEW_TYPE_RPT_01 CHECK (DEL_YN IN ('Y', 'N')),
  CONSTRAINT CK_ITV_NEW_TYPE_RPT_02 CHECK (REGEXP_LIKE(TYPE_RPT_ID, '^NGK[0-9]{16}$')),
  CONSTRAINT CK_ITV_NEW_TYPE_RPT_03 CHECK (GEN_STAT IN ('RUNNING', 'RETRY', 'SUCCEEDED', 'FAILED')),
  CONSTRAINT CK_ITV_NEW_TYPE_RPT_04 CHECK ((GEN_STAT = 'RETRY' AND NEXT_ATMPT_DT IS NOT NULL) OR (GEN_STAT <> 'RETRY' AND NEXT_ATMPT_DT IS NULL)),
  CONSTRAINT CK_ITV_NEW_TYPE_RPT_05 CHECK (CUR_YN = 'N' OR GEN_STAT = 'SUCCEEDED'),
  CONSTRAINT CK_ITV_NEW_TYPE_RPT_06 CHECK (ATMPT_CNT >= 1),
  CONSTRAINT CK_ITV_NEW_TYPE_RPT_07 CHECK (CRT_CAUSE IN ('FIRST', 'APPLICANT_INFO_CHANGED', 'MANUAL')),
  CONSTRAINT CK_ITV_NEW_TYPE_RPT_08 CHECK (CUR_YN IN ('Y', 'N')),
  CONSTRAINT CK_ITV_NEW_TYPE_RPT_09 CHECK (REGEN_NEED_YN IN ('Y', 'N'))
);
COMMENT ON TABLE ITV_NEW_TYPE_RPT IS '신입 면접 종류별 리포트. 지원자 × 면접 종류의 핵심 이력 · 검증해야 할 내용을 한 번 만든 것이 한 줄(2026-12-24 전에는 요약 · 확인할 점). 사전 리포트의 AI 호출 한 번이 면접 종류마다 한 줄씩 채운다. 다시 만들면 줄이 는다';
COMMENT ON COLUMN ITV_NEW_TYPE_RPT.TYPE_RPT_ID IS '면접 종류별 리포트 ID. NGK + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리(앞을 0으로 채움). 예 NGK2026121400000001';
COMMENT ON COLUMN ITV_NEW_TYPE_RPT.RECRT_ID IS '채용 시즌 ID. → ITV_NEW_RECRT_MST.RECRT_ID';
COMMENT ON COLUMN ITV_NEW_TYPE_RPT.APLCNT_NO IS '접수번호. 신입 지원자 표와 (시즌, 접수번호) 글자로 잇는다(외래 키 없음)';
COMMENT ON COLUMN ITV_NEW_TYPE_RPT.AGENT_ID IS '에이전트 ID. 면접 종류 → ITV_AGENT_MST.AGENT_ID. 지원자 × 면접 종류마다 따로 만든다';
COMMENT ON COLUMN ITV_NEW_TYPE_RPT.PRE_RPT_ID IS '사전 리포트 ID. 만들 때 쓴 사전 리포트(공통 부분) → ITV_NEW_PRE_RPT.PRE_RPT_ID. 없었거나 실패했으면 NULL';
COMMENT ON COLUMN ITV_NEW_TYPE_RPT.CUR_YN IS '현재 여부. 지금 쓰는 줄인가. 다 만든 줄만 Y 가 될 수 있다. (시즌, 접수번호, 에이전트)마다 하나';
COMMENT ON COLUMN ITV_NEW_TYPE_RPT.GEN_STAT IS '생성 상태. RUNNING(만드는 중) · RETRY(다시 시도 기다림) · SUCCEEDED(만들어짐) · FAILED(실패). 요약과 확인할 점이 모두 끝나야 SUCCEEDED';
COMMENT ON COLUMN ITV_NEW_TYPE_RPT.CRT_CAUSE IS '만든 까닭. FIRST(처음) · APPLICANT_INFO_CHANGED(지원자 정보가 바뀜) · MANUAL(사람이 다시 만들기를 누름)';
COMMENT ON COLUMN ITV_NEW_TYPE_RPT.REGEN_NEED_YN IS '다시 만들기 필요 여부. 다시 만들 것인가(지원자 정보가 바뀜)';
COMMENT ON COLUMN ITV_NEW_TYPE_RPT.ATMPT_CNT IS '시도 횟수. 이 한 번 만들기에 시도한 횟수. 시작할 때 1, 다시 시도할 때마다 1씩 는다';
COMMENT ON COLUMN ITV_NEW_TYPE_RPT.LAST_ATMPT_DT IS '마지막 시도 일시. 마지막으로 시도를 시작한 때. 서버의 줄에서 차례를 기다리는 동안에는 맡은 서버가 주기적으로 새로 적는다(2026-12-25)';
COMMENT ON COLUMN ITV_NEW_TYPE_RPT.NEXT_ATMPT_DT IS '다음 시도 일시. 다음에 다시 시도할 때. 다시 시도 기다림(RETRY)일 때만 채운다';
COMMENT ON COLUMN ITV_NEW_TYPE_RPT.FAIL_RSN IS '실패 까닭. 다시 시도 기다림 · 실패면 마지막 오류';
COMMENT ON COLUMN ITV_NEW_TYPE_RPT.SUMM_ITM IS '요약. 화면의 경험기반 행동 · 역량 요약 / 전문지식 · 실무역량 요약. JSON 배열 [{ questionTypeId, questionTypeName, summary, sources[] }]: 질문 유형마다 하나, 질문을 고를 차례대로. 다 만들기 전 · 실패는 NULL(2026-12-15). 2026-12-24 부터 만든 줄은 늘 NULL(요약 칸이 없다)';
COMMENT ON COLUMN ITV_NEW_TYPE_RPT.CHK_PNT IS '면접 중 핵심 검증사항. 화면의 검증해야 할 내용. JSON 배열 [{ questionTypeId, questionTypeName, issue, reason, priority, evidence[{ source, quote }] }]: 우선순위가 높은 것부터(2026-12-24). 그전에 만든 줄은 [{ questionTypeId, questionTypeName, title, content }]. 다 만들기 전 · 실패는 NULL';
COMMENT ON COLUMN ITV_NEW_TYPE_RPT.CARR_SUMM IS '학력 · 경력 요약. 화면의 핵심 이력. JSON 배열 [{ title, summary, evidence[{ source, quote }] }](2026-12-24). 그전에 만든 줄은 그 면접 종류에서 볼 학력 · 경력 요약 JSON { headline, text }. 다 만들기 전 · 실패는 NULL';
COMMENT ON COLUMN ITV_NEW_TYPE_RPT.AI_MODEL_NM IS 'AI 모델 이름. 만들 때 쓴 모델. 다 만든 줄만 채운다(만드는 중 · 실패는 NULL)';
COMMENT ON COLUMN ITV_NEW_TYPE_RPT.PROMPT_VER IS '지시문 판. 서버가 정한 글자(지금 new-agent-report-v1, 그전 kind-report-v4). Agent 를 부르기 직전에 넣는다. 그 전에 실패했으면 NULL';
COMMENT ON COLUMN ITV_NEW_TYPE_RPT.GEN_DT IS '생성 완료 일시. 다 만든 때. 결과가 나오면 채운다';
COMMENT ON COLUMN ITV_NEW_TYPE_RPT.REG_ID IS '등록아이디. 만들기를 누른 사람의 녹스아이디. 저녁 자동 생성은 SYSTEM';
COMMENT ON COLUMN ITV_NEW_TYPE_RPT.REG_DT IS '등록일. 만들기 시작한 때';
COMMENT ON COLUMN ITV_NEW_TYPE_RPT.UPD_ID IS '수정아이디. 마지막으로 고친 사람의 녹스아이디. 처음 넣을 때는 등록아이디와 같다. 다시 시도 · 상태 바꾸기 등 시스템이 고치면 SYSTEM';
COMMENT ON COLUMN ITV_NEW_TYPE_RPT.UPD_DT IS '수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다';
COMMENT ON COLUMN ITV_NEW_TYPE_RPT.DEL_YN IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값)';
-- ID: 'NGK' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(ITV_NEW_SEQ.NEXTVAL, 8, '0'). 시퀀스는 sequences.sql 이 먼저 만든다
-- 참조(제약 없음): ITV_NEW_TYPE_RPT(RECRT_ID) -> ITV_NEW_RECRT_MST(RECRT_ID)
-- 참조(제약 없음): ITV_NEW_TYPE_RPT(AGENT_ID) -> ITV_AGENT_MST(AGENT_ID)
-- 참조(제약 없음): ITV_NEW_TYPE_RPT(PRE_RPT_ID) -> ITV_NEW_PRE_RPT(PRE_RPT_ID)
CREATE INDEX IX_ITV_NEW_TYPE_RPT_01 ON ITV_NEW_TYPE_RPT (RECRT_ID, APLCNT_NO);
CREATE INDEX IX_ITV_NEW_TYPE_RPT_02 ON ITV_NEW_TYPE_RPT (AGENT_ID);
CREATE INDEX IX_ITV_NEW_TYPE_RPT_03 ON ITV_NEW_TYPE_RPT (PRE_RPT_ID);
CREATE INDEX IX_ITV_NEW_TYPE_RPT_04 ON ITV_NEW_TYPE_RPT (GEN_STAT, NEXT_ATMPT_DT);

-- 질문 묶음
CREATE TABLE ITV_NEW_QST_MST (
  QST_SET_ID      VARCHAR2(20 CHAR) NOT NULL,
  RECRT_ID        VARCHAR2(20 CHAR) NOT NULL,
  APLCNT_NO       VARCHAR2(20 CHAR) NOT NULL,
  AGENT_ID        VARCHAR2(20 CHAR) NOT NULL,
  PERSONA_ID      VARCHAR2(20 CHAR),
  DFLT_QST_SET_ID VARCHAR2(20 CHAR),
  BASE_QST_SET_ID VARCHAR2(20 CHAR),
  PRE_RPT_ID      VARCHAR2(20 CHAR),
  TYPE_RPT_ID     VARCHAR2(20 CHAR),
  CUR_YN          VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  GEN_RSLT        VARCHAR2(20 CHAR) NOT NULL,
  CRT_CAUSE       VARCHAR2(30 CHAR) NOT NULL,
  REGEN_SCOPE     VARCHAR2(20 CHAR) NOT NULL,
  REGEN_NEED_YN   VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  TRGT_QST_CNT    NUMBER(3) NOT NULL,
  ATMPT_CNT       NUMBER(3) DEFAULT 1 NOT NULL,
  LAST_ATMPT_DT   TIMESTAMP NOT NULL,
  NEXT_ATMPT_DT   TIMESTAMP,
  FAIL_RSN        VARCHAR2(1000 CHAR),
  AI_MODEL_NM     VARCHAR2(100 CHAR),
  PROMPT_VER      VARCHAR2(30 CHAR),
  GEN_DT          TIMESTAMP,
  REG_ID          VARCHAR2(75 CHAR) NOT NULL,
  REG_DT          TIMESTAMP NOT NULL,
  UPD_ID          VARCHAR2(75 CHAR) NOT NULL,
  UPD_DT          TIMESTAMP NOT NULL,
  DEL_YN          VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  CONSTRAINT PK_ITV_NEW_QST_MST PRIMARY KEY (QST_SET_ID),
  CONSTRAINT CK_ITV_NEW_QST_MST_01 CHECK (DEL_YN IN ('Y', 'N')),
  CONSTRAINT CK_ITV_NEW_QST_MST_02 CHECK (REGEXP_LIKE(QST_SET_ID, '^NGQ[0-9]{16}$')),
  CONSTRAINT CK_ITV_NEW_QST_MST_03 CHECK (REGEN_SCOPE IN ('ALL', 'SELECTED')),
  CONSTRAINT CK_ITV_NEW_QST_MST_04 CHECK ((REGEN_SCOPE = 'ALL' AND BASE_QST_SET_ID IS NULL) OR (REGEN_SCOPE = 'SELECTED' AND BASE_QST_SET_ID IS NOT NULL)),
  CONSTRAINT CK_ITV_NEW_QST_MST_05 CHECK (TRGT_QST_CNT BETWEEN 1 AND 999),
  CONSTRAINT CK_ITV_NEW_QST_MST_06 CHECK (GEN_RSLT IN ('RUNNING', 'RETRY', 'OK', 'SHORT', 'FALLBACK', 'FAILED')),
  CONSTRAINT CK_ITV_NEW_QST_MST_07 CHECK ((GEN_RSLT = 'RETRY' AND NEXT_ATMPT_DT IS NOT NULL) OR (GEN_RSLT <> 'RETRY' AND NEXT_ATMPT_DT IS NULL)),
  CONSTRAINT CK_ITV_NEW_QST_MST_08 CHECK (CUR_YN = 'N' OR GEN_RSLT IN ('OK', 'SHORT', 'FALLBACK')),
  CONSTRAINT CK_ITV_NEW_QST_MST_09 CHECK (ATMPT_CNT >= 1),
  CONSTRAINT CK_ITV_NEW_QST_MST_10 CHECK (CRT_CAUSE IN ('FIRST', 'APPLICANT_INFO_CHANGED', 'MANUAL')),
  CONSTRAINT CK_ITV_NEW_QST_MST_11 CHECK (CUR_YN IN ('Y', 'N')),
  CONSTRAINT CK_ITV_NEW_QST_MST_12 CHECK (REGEN_NEED_YN IN ('Y', 'N')),
  CONSTRAINT CK_ITV_NEW_QST_MST_13 CHECK (REGEN_NEED_YN = 'N' OR DFLT_QST_SET_ID IS NULL),
  CONSTRAINT CK_ITV_NEW_QST_MST_14 CHECK (DFLT_QST_SET_ID IS NULL OR PERSONA_ID IS NOT NULL)
);
COMMENT ON TABLE ITV_NEW_QST_MST IS '신입 질문 묶음. 지원자 × 면접 종류의 질문을 한 번 만든 것이 한 줄(기본 묶음, 또는 페르소나마다 말투를 바꾼 페르소나 묶음). 질문 글은 질문 표에 있다';
COMMENT ON COLUMN ITV_NEW_QST_MST.QST_SET_ID IS '질문 묶음 ID. NGQ + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리(앞을 0으로 채움). 예 NGQ2026120400000001. 만들 때 매기고 바꾸지 않는다';
COMMENT ON COLUMN ITV_NEW_QST_MST.RECRT_ID IS '채용 시즌 ID. → ITV_NEW_RECRT_MST.RECRT_ID(new-grad-db.md 3.1)';
COMMENT ON COLUMN ITV_NEW_QST_MST.APLCNT_NO IS '접수번호. 신입 지원자 표와 (시즌, 접수번호) 글자로 잇는다(외래 키 없음, 2.3의 1번)';
COMMENT ON COLUMN ITV_NEW_QST_MST.AGENT_ID IS '에이전트 ID. 어느 에이전트(유형 × 면접 종류)로 만든 질문인가 → ITV_AGENT_MST.AGENT_ID(agent-db.md). 면접 일정과는 ITV_AGENT_MST.INTV_TYPE_CD 로 잇는다(2026-12-04 에이전트 설계: 신입에도 새 면접 종류를 더할 수 있어 면접 종류 코드 대신)';
COMMENT ON COLUMN ITV_NEW_QST_MST.PERSONA_ID IS '페르소나 ID. 만들 때 쓴 페르소나 → ITV_PERSONA_MST.PERSONA_ID(persona-db.md). NULL = 페르소나 없이(2026-12-15 부터 기본 묶음은 늘 NULL). 페르소나 묶음은 반드시';
COMMENT ON COLUMN ITV_NEW_QST_MST.DFLT_QST_SET_ID IS '기본 묶음 ID. 페르소나 묶음이 말투를 바꾼 기본 묶음 → ITV_NEW_QST_MST.QST_SET_ID(2026-12-15). 페르소나 묶음만 채운다. NULL = 기본 묶음, 값이 있으면 페르소나 묶음';
COMMENT ON COLUMN ITV_NEW_QST_MST.BASE_QST_SET_ID IS '바탕 묶음 ID. 고른 질문만 다시 만들 때 바탕 묶음 → ITV_NEW_QST_MST.QST_SET_ID. ALL 이면 NULL';
COMMENT ON COLUMN ITV_NEW_QST_MST.PRE_RPT_ID IS '사전 리포트 ID. 만들 때 쓴 사전 리포트 → ITV_NEW_PRE_RPT.PRE_RPT_ID. 리포트가 실패했으면 NULL';
COMMENT ON COLUMN ITV_NEW_QST_MST.TYPE_RPT_ID IS '면접 종류별 리포트 ID. 만들 때 쓴 면접 종류별 리포트 → ITV_NEW_TYPE_RPT.TYPE_RPT_ID. 없었거나 실패했으면 NULL(확인할 점 없이 만든 묶음)';
COMMENT ON COLUMN ITV_NEW_QST_MST.CUR_YN IS '현재 여부. 지금 쓰는 줄인가. 다 만든 줄만 Y 가 될 수 있다';
COMMENT ON COLUMN ITV_NEW_QST_MST.GEN_RSLT IS '생성 결과. 상태 · 결과. RUNNING(만드는 중) · RETRY(다시 시도 기다림) · OK(정상) · SHORT(개수 부족) · FALLBACK(대체 질문이 들어감) · FAILED(실패)';
COMMENT ON COLUMN ITV_NEW_QST_MST.CRT_CAUSE IS '만든 까닭. FIRST(처음) · APPLICANT_INFO_CHANGED(지원자 정보가 바뀜) · MANUAL(사람이 다시 만들기를 누름)';
COMMENT ON COLUMN ITV_NEW_QST_MST.REGEN_SCOPE IS '만든 범위. ALL(전체. 처음 · 저녁 자동 생성 · 페르소나 묶음도) · SELECTED(고른 질문만 다시 만듦. 바탕 묶음이 꼭 있다)';
COMMENT ON COLUMN ITV_NEW_QST_MST.REGEN_NEED_YN IS '다시 만들기 필요 여부. 다시 만들 것인가';
COMMENT ON COLUMN ITV_NEW_QST_MST.TRGT_QST_CNT IS '목표 질문 수. 1~999. 만들기 시작할 때의 사용 중인 질문 유형 수 × 질문 준비의 질문 수를 적는다(2026-12-28 부터 질문 유형마다 그 수만큼 만든다. 사용 중인 유형이 없으면 질문 수 그대로)';
COMMENT ON COLUMN ITV_NEW_QST_MST.ATMPT_CNT IS '시도 횟수. 이 한 번 만들기에 시도한 횟수. 시작할 때 1, 다시 시도할 때마다 1씩 는다. 최대는 서버 설정(임시 3번)';
COMMENT ON COLUMN ITV_NEW_QST_MST.LAST_ATMPT_DT IS '마지막 시도 일시. 마지막으로 시도를 시작한 때. 처음에는 등록일과 같다. 서버의 줄에서 차례를 기다리는 동안에는 맡은 서버가 주기적으로 새로 적는다(2026-12-25). 만드는 중이 오래 끝나지 않는 줄을 찾는 데 쓴다';
COMMENT ON COLUMN ITV_NEW_QST_MST.NEXT_ATMPT_DT IS '다음 시도 일시. 다음에 다시 시도할 때. 다시 시도 기다림(RETRY)일 때만 채운다';
COMMENT ON COLUMN ITV_NEW_QST_MST.FAIL_RSN IS '실패 까닭. 다시 시도 기다림 · 실패는 마지막 오류. 다 만든 줄에도 개수 부족(SHORT) · 대체 질문(FALLBACK)의 까닭, 기본 질문이 그사이 바뀌어 쓰지 않는 페르소나 묶음의 까닭을 적는다. 그 밖에는 NULL';
COMMENT ON COLUMN ITV_NEW_QST_MST.AI_MODEL_NM IS 'AI 모델 이름. 만들 때 쓴 모델. 다 만든 줄만 채운다(만드는 중 · 실패는 NULL)';
COMMENT ON COLUMN ITV_NEW_QST_MST.PROMPT_VER IS '지시문 판. 새 Agent 가 만든 묶음은 기본 · 페르소나 묶음 모두 new-agent-questions-v1(서버가 정한 글자. 2026-12-24 앞의 줄은 questions-v2 · restyle-v1). 다 만든 줄만 채운다(만드는 중 · 실패는 NULL)';
COMMENT ON COLUMN ITV_NEW_QST_MST.GEN_DT IS '생성 완료 일시. 다 만든 때. 결과가 나오면 채운다';
COMMENT ON COLUMN ITV_NEW_QST_MST.REG_ID IS '등록아이디. 만들기를 누른 사람의 녹스아이디. 저녁 자동 생성은 SYSTEM · 페르소나 묶음(과 그 질문)은 늘 SYSTEM';
COMMENT ON COLUMN ITV_NEW_QST_MST.REG_DT IS '등록일. 만들기 시작한 때';
COMMENT ON COLUMN ITV_NEW_QST_MST.UPD_ID IS '수정아이디. 마지막으로 고친 사람의 녹스아이디. 처음 넣을 때는 등록아이디와 같다. 다시 시도 · 상태 바꾸기 등 시스템이 고치면 SYSTEM';
COMMENT ON COLUMN ITV_NEW_QST_MST.UPD_DT IS '수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다';
COMMENT ON COLUMN ITV_NEW_QST_MST.DEL_YN IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값)';
-- ID: 'NGQ' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(ITV_QST_SEQ.NEXTVAL, 8, '0'). 시퀀스는 sequences.sql 이 먼저 만든다
-- 참조(제약 없음): ITV_NEW_QST_MST(RECRT_ID) -> ITV_NEW_RECRT_MST(RECRT_ID)
-- 참조(제약 없음): ITV_NEW_QST_MST(PRE_RPT_ID) -> ITV_NEW_PRE_RPT(PRE_RPT_ID)
-- 참조(제약 없음): ITV_NEW_QST_MST(TYPE_RPT_ID) -> ITV_NEW_TYPE_RPT(TYPE_RPT_ID)
-- 참조(제약 없음): ITV_NEW_QST_MST(BASE_QST_SET_ID) -> ITV_NEW_QST_MST(QST_SET_ID)
-- 참조(제약 없음): ITV_NEW_QST_MST(DFLT_QST_SET_ID) -> ITV_NEW_QST_MST(QST_SET_ID)
-- 참조(제약 없음): ITV_NEW_QST_MST(PERSONA_ID) -> ITV_PERSONA_MST(PERSONA_ID)
-- 참조(제약 없음): ITV_NEW_QST_MST(AGENT_ID) -> ITV_AGENT_MST(AGENT_ID)
CREATE INDEX IX_ITV_NEW_QST_MST_01 ON ITV_NEW_QST_MST (RECRT_ID, AGENT_ID, APLCNT_NO);
CREATE INDEX IX_ITV_NEW_QST_MST_02 ON ITV_NEW_QST_MST (AGENT_ID);
CREATE INDEX IX_ITV_NEW_QST_MST_03 ON ITV_NEW_QST_MST (GEN_RSLT, NEXT_ATMPT_DT);
CREATE INDEX IX_ITV_NEW_QST_MST_04 ON ITV_NEW_QST_MST (PRE_RPT_ID);
CREATE INDEX IX_ITV_NEW_QST_MST_05 ON ITV_NEW_QST_MST (TYPE_RPT_ID);
CREATE INDEX IX_ITV_NEW_QST_MST_06 ON ITV_NEW_QST_MST (BASE_QST_SET_ID);
CREATE INDEX IX_ITV_NEW_QST_MST_07 ON ITV_NEW_QST_MST (PERSONA_ID);
CREATE INDEX IX_ITV_NEW_QST_MST_08 ON ITV_NEW_QST_MST (DFLT_QST_SET_ID);

-- 면접 질문
CREATE TABLE ITV_NEW_QST_DTL (
  QST_ID           VARCHAR2(20 CHAR) NOT NULL,
  QST_SET_ID       VARCHAR2(20 CHAR) NOT NULL,
  PRNT_QST_ID      VARCHAR2(20 CHAR),
  QST_TYPE_ID      VARCHAR2(20 CHAR),
  DFLT_QST_ID      VARCHAR2(20 CHAR),
  COPY_FROM_QST_ID VARCHAR2(20 CHAR),
  FLBK_YN          VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  SEQ              NUMBER(3) NOT NULL,
  QST_TYPE_NM      VARCHAR2(100 CHAR),
  QST_TYPE_PRIO    NUMBER(10),
  QST_TXT          VARCHAR2(1000 CHAR) NOT NULL,
  FIRST_QST_SCORE  NUMBER(3),
  EXPT_ANS_TYPE    VARCHAR2(400 CHAR),
  EVAL_GUIDE       VARCHAR2(1000 CHAR),
  RATNL            VARCHAR2(1000 CHAR),
  REG_ID           VARCHAR2(75 CHAR) NOT NULL,
  REG_DT           TIMESTAMP NOT NULL,
  UPD_ID           VARCHAR2(75 CHAR) NOT NULL,
  UPD_DT           TIMESTAMP NOT NULL,
  DEL_YN           VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  CONSTRAINT PK_ITV_NEW_QST_DTL PRIMARY KEY (QST_ID),
  CONSTRAINT CK_ITV_NEW_QST_DTL_01 CHECK (DEL_YN IN ('Y', 'N')),
  CONSTRAINT CK_ITV_NEW_QST_DTL_02 CHECK (REGEXP_LIKE(QST_ID, '^NGI[0-9]{16}$')),
  CONSTRAINT CK_ITV_NEW_QST_DTL_03 CHECK (FLBK_YN IN ('Y', 'N')),
  CONSTRAINT CK_ITV_NEW_QST_DTL_04 CHECK (SEQ >= 1),
  CONSTRAINT CK_ITV_NEW_QST_DTL_05 CHECK (PRNT_QST_ID IS NULL OR PRNT_QST_ID <> QST_ID),
  CONSTRAINT CK_ITV_NEW_QST_DTL_06 CHECK (FIRST_QST_SCORE IS NULL OR (FIRST_QST_SCORE BETWEEN 0 AND 100)),
  CONSTRAINT CK_ITV_NEW_QST_DTL_07 CHECK (DFLT_QST_ID IS NULL OR DFLT_QST_ID <> QST_ID),
  CONSTRAINT CK_ITV_NEW_QST_DTL_08 CHECK (PRNT_QST_ID IS NULL OR (QST_TYPE_ID IS NULL AND QST_TYPE_NM IS NULL AND QST_TYPE_PRIO IS NULL AND FLBK_YN = 'N' AND FIRST_QST_SCORE IS NULL AND EXPT_ANS_TYPE IS NULL AND EVAL_GUIDE IS NULL AND RATNL IS NULL))
);
COMMENT ON TABLE ITV_NEW_QST_DTL IS '신입 면접 질문. 묶음 안의 질문 하나 또는 예상 꼬리 질문 하나가 한 줄';
COMMENT ON COLUMN ITV_NEW_QST_DTL.QST_ID IS '질문 ID. NGI + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리(앞을 0으로 채움). 예 NGI2026120400000001. 만들 때 매기고 바꾸지 않는다';
COMMENT ON COLUMN ITV_NEW_QST_DTL.QST_SET_ID IS '질문 묶음 ID. 어느 묶음의 질문인가 → ITV_NEW_QST_MST.QST_SET_ID';
COMMENT ON COLUMN ITV_NEW_QST_DTL.PRNT_QST_ID IS '위 질문 ID. 예상 꼬리 질문이면 위 질문 → ITV_NEW_QST_DTL.QST_ID. 준비된 질문은 NULL. 꼬리 질문이면 질문 유형 · 우선순위 · 대체 질문 · 첫 질문 지수 · 예상 답변 유형 · 평가 가이드 · 선정 근거는 비어 있다(CK_ITV_NEW_QST_DTL_08. 2026-12-15)';
COMMENT ON COLUMN ITV_NEW_QST_DTL.QST_TYPE_ID IS '질문 유형 ID. 어느 질문 유형으로 만들었나 → ITV_QST_TYPE.QST_TYPE_ID(agent-db.md). 예상 꼬리 질문이나 질문 유형 없이 만든 질문은 NULL. 질문 유형을 지워도(지움 표시) 그대로 가리킨다';
COMMENT ON COLUMN ITV_NEW_QST_DTL.DFLT_QST_ID IS '기본 질문 ID. 페르소나 묶음의 줄이면 짝인 기본 묶음의 줄 → ITV_NEW_QST_DTL.QST_ID(2026-12-15). 순서 · 유형 · 확인할 점은 그 줄과 같고 글만 다르다. 그 밖에는 NULL';
COMMENT ON COLUMN ITV_NEW_QST_DTL.COPY_FROM_QST_ID IS '옮겨 적은 원래 질문 ID. 고른 질문만 다시 만들 때 바탕 묶음에서 그대로 옮겨 적은 줄이면 그 줄 → ITV_NEW_QST_DTL.QST_ID. NULL = 이 묶음에서 AI가 만든 줄';
COMMENT ON COLUMN ITV_NEW_QST_DTL.FLBK_YN IS '대체 질문 여부. 대체 질문인가(AI가 못 만들어 질문 유형의 대체 질문을 넣음)';
COMMENT ON COLUMN ITV_NEW_QST_DTL.SEQ IS '순번. 준비된 질문은 묶음 안, 예상 꼬리 질문은 위 질문 안에서 1부터';
COMMENT ON COLUMN ITV_NEW_QST_DTL.QST_TYPE_NM IS '질문 유형 이름. 만든 때의 질문 유형 이름. 질문 유형을 고치거나 지워도 남는다';
COMMENT ON COLUMN ITV_NEW_QST_DTL.QST_TYPE_PRIO IS '질문 유형 우선순위. 만든 때의 질문 유형 우선순위(화면의 "우선순위 n"). 예상 꼬리 질문이거나 질문 유형 없이 만들었으면 NULL';
COMMENT ON COLUMN ITV_NEW_QST_DTL.QST_TXT IS '질문 글';
COMMENT ON COLUMN ITV_NEW_QST_DTL.FIRST_QST_SCORE IS '첫 질문 지수. 0 ~ 100. 면접의 첫 질문으로 얼마나 알맞은가(AI가 매김). 대체 질문이 아닌 준비된 질문만(옮겨 적은 줄 · 페르소나 줄은 원래 줄의 값), 그 밖에는 NULL(2026-12-15. v9 목업의 질문 상세). 새 Agent 로 만든 질문에는 없다(NULL. 2026-12-24)';
COMMENT ON COLUMN ITV_NEW_QST_DTL.EXPT_ANS_TYPE IS '예상 답변 유형. AI가 쓴 줄들을 줄바꿈으로 잇는다(0 ~ 4줄). 대체 질문이 아닌 준비된 질문만(옮겨 적은 줄 · 페르소나 줄은 원래 줄의 값)(2026-12-15). 새 Agent 로 만든 질문에는 없다(NULL. 2026-12-24)';
COMMENT ON COLUMN ITV_NEW_QST_DTL.EVAL_GUIDE IS '평가 가이드. 답을 볼 기준을 줄바꿈으로 잇는다(0 ~ 4줄). 대체 질문이 아닌 준비된 질문만(옮겨 적은 줄 · 페르소나 줄은 원래 줄의 값)(2026-12-15). 새 Agent 로 만든 질문은 한 문단이다(2026-12-24)';
COMMENT ON COLUMN ITV_NEW_QST_DTL.RATNL IS '선정 근거. AI가 이 질문을 고른 까닭(새 Agent 의 rationale. 2026-12-24). 준비된 질문만(옮겨 적은 줄 · 페르소나 줄은 원래 줄의 값), 예상 꼬리 질문과 앞의 방식으로 만든 질문은 NULL';
COMMENT ON COLUMN ITV_NEW_QST_DTL.REG_ID IS '등록아이디. 만들기를 누른 사람의 녹스아이디. 저녁 자동 생성은 SYSTEM · 페르소나 묶음(과 그 질문)은 늘 SYSTEM';
COMMENT ON COLUMN ITV_NEW_QST_DTL.REG_DT IS '등록일. 만들기 시작한 때';
COMMENT ON COLUMN ITV_NEW_QST_DTL.UPD_ID IS '수정아이디. 마지막으로 고친 사람의 녹스아이디. 처음 넣을 때는 등록아이디와 같다. 다시 시도 · 상태 바꾸기 등 시스템이 고치면 SYSTEM';
COMMENT ON COLUMN ITV_NEW_QST_DTL.UPD_DT IS '수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다';
COMMENT ON COLUMN ITV_NEW_QST_DTL.DEL_YN IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값)';
-- ID: 'NGI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(ITV_QST_SEQ.NEXTVAL, 8, '0'). 시퀀스는 sequences.sql 이 먼저 만든다
-- 참조(제약 없음): ITV_NEW_QST_DTL(QST_SET_ID) -> ITV_NEW_QST_MST(QST_SET_ID)
-- 참조(제약 없음): ITV_NEW_QST_DTL(PRNT_QST_ID) -> ITV_NEW_QST_DTL(QST_ID)
-- 참조(제약 없음): ITV_NEW_QST_DTL(COPY_FROM_QST_ID) -> ITV_NEW_QST_DTL(QST_ID)
-- 참조(제약 없음): ITV_NEW_QST_DTL(DFLT_QST_ID) -> ITV_NEW_QST_DTL(QST_ID)
-- 참조(제약 없음): ITV_NEW_QST_DTL(QST_TYPE_ID) -> ITV_QST_TYPE(QST_TYPE_ID)
CREATE INDEX IX_ITV_NEW_QST_DTL_01 ON ITV_NEW_QST_DTL (QST_SET_ID, PRNT_QST_ID, SEQ);
CREATE INDEX IX_ITV_NEW_QST_DTL_02 ON ITV_NEW_QST_DTL (PRNT_QST_ID);
CREATE INDEX IX_ITV_NEW_QST_DTL_03 ON ITV_NEW_QST_DTL (COPY_FROM_QST_ID);
CREATE INDEX IX_ITV_NEW_QST_DTL_04 ON ITV_NEW_QST_DTL (DFLT_QST_ID);
CREATE INDEX IX_ITV_NEW_QST_DTL_05 ON ITV_NEW_QST_DTL (QST_TYPE_ID);

-- 물었음 표시
CREATE TABLE ITV_NEW_QST_ASK (
  QST_ID VARCHAR2(20 CHAR) NOT NULL,
  USR_ID VARCHAR2(75 CHAR) NOT NULL,
  REG_ID VARCHAR2(75 CHAR) NOT NULL,
  REG_DT TIMESTAMP NOT NULL,
  UPD_ID VARCHAR2(75 CHAR) NOT NULL,
  UPD_DT TIMESTAMP NOT NULL,
  DEL_YN VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  CONSTRAINT PK_ITV_NEW_QST_ASK PRIMARY KEY (QST_ID, USR_ID),
  CONSTRAINT CK_ITV_NEW_QST_ASK_01 CHECK (DEL_YN IN ('Y', 'N'))
);
COMMENT ON TABLE ITV_NEW_QST_ASK IS '신입 물었음 표시. 면접위원이 질문에 "물었음"을 표시한 것이 한 줄. 표시를 끄면 줄을 실제로 지운다';
COMMENT ON COLUMN ITV_NEW_QST_ASK.QST_ID IS '질문 ID. 물은 질문(준비된 질문 · 예상 꼬리 질문) → ITV_NEW_QST_DTL.QST_ID';
COMMENT ON COLUMN ITV_NEW_QST_ASK.USR_ID IS '면접위원 녹스아이디. 누구의 표시인가. 그 면접의 면접위원만. 사내 유저 표 USERS.KNOX_ID 의 값(외래 키 없음)';
COMMENT ON COLUMN ITV_NEW_QST_ASK.REG_ID IS '등록아이디. 표시한 면접위원의 녹스아이디';
COMMENT ON COLUMN ITV_NEW_QST_ASK.REG_DT IS '등록일. 표시한 때';
COMMENT ON COLUMN ITV_NEW_QST_ASK.UPD_ID IS '수정아이디. 등록아이디와 같다(표시는 고치지 않고, 끄면 줄을 지운다)';
COMMENT ON COLUMN ITV_NEW_QST_ASK.UPD_DT IS '수정일. 등록일과 같다(표시는 고치지 않고, 끄면 줄을 지운다)';
COMMENT ON COLUMN ITV_NEW_QST_ASK.DEL_YN IS '삭제 유무. 늘 N(표시를 끄면 줄을 실제로 지운다. 공통 칸이라 둔다)';
-- 참조(제약 없음): ITV_NEW_QST_ASK(QST_ID) -> ITV_NEW_QST_DTL(QST_ID)
CREATE INDEX IX_ITV_NEW_QST_ASK_01 ON ITV_NEW_QST_ASK (USR_ID);
