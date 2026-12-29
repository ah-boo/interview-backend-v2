-- 새 구상(docs/20261204/experienced-db.md)의 경력 표 25개(2026-12-18 JD 더함). Oracle 19c. 불러오기 기록을 먼저 만든다(기본사항 · 결과가 가리킨다).
-- tools/db/build-experienced-20261204.js 가 만든다. 손으로 고치지 않는다.
-- 시퀀스는 sequences.sql 이, 에이전트 표는 agent-db.sql 이 먼저 만든다(면접 일정이 agent 를 가리킨다).
-- 2026-12-15 손으로 더함(사용자 결정: 경력도 신입과 같은 구조. 만드는 순서: 공통 사전 리포트 → 면접 종류별 요약 + 확인할 점 → 질문):
--   면접 종류별 리포트 ITV_EXP_TYPE_RPT, 그 칸 experienced_check_point, 사전 리포트 · 질문 묶음의 PROMPT_VER,
--   질문 묶음의 TYPE_RPT_ID, 질문의 check_point_id. 질문의 FIRST_QST_SCORE · EXPT_ANS_TYPE · EVAL_GUIDE(E2).
--   페르소나 묶음(E3): 질문 묶음 creator_kind PERSONA · DFLT_QST_SET_ID(check_3 · check_4 바꿈, check_14, current_unique 에 페르소나), 질문 DFLT_QST_ID · check_8.
--   면접위원 묶음 없앰(E4-2): 질문 묶음 interviewer_employee_number · check_4 지움, check_3 은 DEFAULT · PERSONA, current_unique 에서 사번 뺌.
--   만든 쪽 칸 없앰(E4-3): 질문 묶음 creator_kind · check_3 지움. 기본 · 페르소나 묶음은 DFLT_QST_SET_ID 로 가른다(check_14 · current_unique 바꿈).
--   12/14 설계 맞추기(P036): 기본사항 IMP_ID · 그 외래 키 · 인덱스 지움, 꼬리 질문 추천에 AI_MODEL_NM · PROMPT_VER, AI 리포트에 PROMPT_VER.
--   질문의 generated_question_set_id(P037): AI가 실제로 만든 묶음. 외래 키 · 인덱스 · check_9.
-- 2026-12-15 손으로 더함: ITV_EXP_APLCNT_MST 에 병역 칸 둘(MIL_SVC_STAT · MIL_PERIOD). 블라인드에서 빼 저장만 한다(사용자 결정).
-- 2026-12-15 손으로 바꿈(사용자 결정. 신입과 같다): 표 experienced_check_point 와 질문의 check_point_id(· check_6 · 외래 키 · 인덱스)를 지우고,
--   요약과 확인할 점을 면접 종류별 리포트의 JSON 칸 둘(SUMM_ITM · CHK_PNT)에 넣는다. 질문은 질문 유형으로 찾는다.
-- 2026-12-15 손으로 바꿈(사용자 결정. 신입과 같다): 질문의 generated_question_set_id(· check_9 · 외래 키 · 인덱스)와 referenced_information 을 지웠다.
-- 2026-12-15 손으로 더함(신입과 같다): 질문의 check_10(꼬리 질문은 준비된 질문 칸 7개가 비어 있다).
-- 2026-12-15 손으로 더함(신입과 같다): 면접 종류별 리포트의 CARR_SUMM.
-- 2026-12-16 손으로 바꿈(DB 재점검): 읽는 곳이 없는 칸 둘(첨부파일의 뽑힌 글자 수, AI 리포트의 참고한 질문 수)과 쓰이지 않거나 겹치는 인덱스 셋
--   (기본사항의 유형, 꼬리 질문 추천의 방, 물었음 표시의 사번)을 지우고, RAW_TXT 의 NOT NULL 을 뺐다(엔티티와 같게).
-- 2026-12-16 손으로 바꿈(사용자 결정): 첨부파일의 file_fingerprint(내용 지문)를 지웠다. 읽는 곳이 없었다.
-- 2026-12-18 손으로 더함(사용자 결정): 경력 JD 표 ITV_EXP_JD_MST. 기본 키는 우리 ID(JD_ID), JD 고유코드 JOB_NO 는 일반 칸(겹침은 서버가 확인).
--   사업부는 사내 DEPARTMENT.DEPT_CODE 와 맞춘다. 담당업무 · 필요역량 · 우대역량은 VARCHAR2(4000 BYTE)(한글 약 1333자. 우리 규칙 1000자의 예외).
-- 2026-12-18 손으로 더함(사용자 결정): 기본사항 ITV_EXP_APLCNT_MST 에 JD 를 찾을 코드 넷(DEPT_CD · LRG_JOB_CD · MID_JOB_CD · SML_JOB_CD). 채용 시스템 뷰에서 받는다.
-- 2026-12-19 손으로 바꿈(사용자 결정): 계정(녹스아이디)이 들어가는 칸을 사용자 ID 로 — EMP_NO → USR_ID, MAIN_INTVR_EMP_NO → MAIN_INTVR_ID, RECRTR_EMP_NO → RECRTR_ID. 면접위원 표의 KNOX_ID(USR_ID 와 같은 값)는 지웠다.
-- 2026-12-24 손으로 바꿈(사용자 결정: 새 Agent 로 옮긴다. 칸은 그대로 두고 넣는 모양만 바꾼다. 신입과 같다): 사전 리포트는 면접 종류마다 새 Agent 가 만든다.
--   핵심 이력은 CARR_SUMM, 검증해야 할 내용은 CHK_PNT 에 넣고, SUMM_ITM 과 ITV_EXP_PRE_RPT 의 CONT · AI_MODEL_NM · PROMPT_VER 는 비운다. 칸 설명만 고쳤다.
-- 2026-12-24 손으로 더함(사용자 결정 "추천대로": 선정 근거는 신입과 같은 이름): 질문 ITV_EXP_QST_DTL 에 RATNL(선정 근거). 꼬리 질문 줄은 비운다(check_8 에 더함).

-- 경력 불러오기 기록
CREATE TABLE ITV_EXP_APLCNT_IMP (
  IMP_ID            VARCHAR2(20 CHAR) NOT NULL,
  IMP_TYPE          VARCHAR2(20 CHAR) NOT NULL,
  IMP_STAT          VARCHAR2(20 CHAR) NOT NULL,
  FAIL_RSN          VARCHAR2(1000 CHAR),
  RCV_APLCNT_CNT    NUMBER(10),
  NEW_APLCNT_CNT    NUMBER(10),
  UPD_APLCNT_CNT    NUMBER(10),
  EXIST_APLCNT_CNT  NUMBER(10),
  NOTYPE_APLCNT_CNT NUMBER(10),
  NEW_ATCH_CNT      NUMBER(10),
  RCV_SCHD_CNT      NUMBER(10),
  SCHD_ALERT_CNT    NUMBER(10),
  FIN_DT            TIMESTAMP,
  REG_ID            VARCHAR2(75 CHAR) NOT NULL,
  REG_DT            TIMESTAMP NOT NULL,
  UPD_ID            VARCHAR2(75 CHAR) NOT NULL,
  UPD_DT            TIMESTAMP NOT NULL,
  DEL_YN            VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  CONSTRAINT PK_ITV_EXP_APLCNT_IMP PRIMARY KEY (IMP_ID),
  CONSTRAINT CK_ITV_EXP_APLCNT_IMP_01 CHECK (DEL_YN IN ('Y', 'N')),
  CONSTRAINT CK_ITV_EXP_APLCNT_IMP_02 CHECK (REGEXP_LIKE(IMP_ID, '^EXI[0-9]{16}$')),
  CONSTRAINT CK_ITV_EXP_APLCNT_IMP_03 CHECK (IMP_STAT IN ('RUNNING', 'SUCCEEDED', 'FAILED')),
  CONSTRAINT CK_ITV_EXP_APLCNT_IMP_04 CHECK ((IMP_STAT = 'RUNNING' AND FIN_DT IS NULL) OR (IMP_STAT <> 'RUNNING' AND FIN_DT IS NOT NULL)),
  CONSTRAINT CK_ITV_EXP_APLCNT_IMP_05 CHECK (IMP_TYPE IN ('APPLICANT', 'SCHEDULE'))
);
COMMENT ON TABLE ITV_EXP_APLCNT_IMP IS '경력 불러오기 기록. 채용 시스템 뷰에서 지원자 정보 또는 면접 일정을 한 번 받은 것이 한 줄(버튼 또는 매일 작업. 한 번 누르면 두 줄). 받은 수와 성공 · 실패';
COMMENT ON COLUMN ITV_EXP_APLCNT_IMP.IMP_ID IS '불러오기 기록 ID. EXI + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리. 예 EXI2026120500000001. 시퀀스 ITV_EXP_SEQ';
COMMENT ON COLUMN ITV_EXP_APLCNT_IMP.IMP_TYPE IS '불러오기 종류. APPLICANT(지원자 정보 받기) · SCHEDULE(면접 일정 받기). 둘은 따로 돌고 따로 성공 · 실패한다(2026-12-17)';
COMMENT ON COLUMN ITV_EXP_APLCNT_IMP.IMP_STAT IS '불러오기 상태. 결과 RUNNING(불러오는 중) · SUCCEEDED(성공) · FAILED(실패)';
COMMENT ON COLUMN ITV_EXP_APLCNT_IMP.FAIL_RSN IS '실패 까닭. 뷰에 연결하지 못함 등';
COMMENT ON COLUMN ITV_EXP_APLCNT_IMP.RCV_APLCNT_CNT IS '받은 지원자 수. 채용 시스템에서 읽은 지원자 수(기준일이 읽는 범위 안인 지원자). 면접 일정 받기면 NULL';
COMMENT ON COLUMN ITV_EXP_APLCNT_IMP.NEW_APLCNT_CNT IS '새로 받은 지원자 수';
COMMENT ON COLUMN ITV_EXP_APLCNT_IMP.UPD_APLCNT_CNT IS '수정된 지원자 수. 받은 내용이 우리가 받아 둔 것과 달라 지우고 새로 만든 지원자 수(2026-12-17)';
COMMENT ON COLUMN ITV_EXP_APLCNT_IMP.EXIST_APLCNT_CNT IS '건너뛴 지원자 수. 우리 쪽에 이미 있고 바뀐 것이 없어(또는 면접일이 지났거나 면접을 시작해) 건너뛴 지원자 수';
COMMENT ON COLUMN ITV_EXP_APLCNT_IMP.NOTYPE_APLCNT_CNT IS '유형 없는 지원자 수. 유형을 정할 수 없는 지원자 수(화면 알림 "유형을 정할 수 없는 지원자 N명")';
COMMENT ON COLUMN ITV_EXP_APLCNT_IMP.NEW_ATCH_CNT IS '새 첨부파일 수. 새로 받은 지원자의 첨부파일 목록 수와 수정된 지원자의 넣은 · 바뀐 · 지운 첨부파일 수(원본은 트랜잭션 뒤에 받는다)';
COMMENT ON COLUMN ITV_EXP_APLCNT_IMP.RCV_SCHD_CNT IS '받은 면접 일정 수. 면접일이 받는 날이거나 그 뒤인 일정. 지원자 정보 받기면 NULL';
COMMENT ON COLUMN ITV_EXP_APLCNT_IMP.SCHD_ALERT_CNT IS '일정 알림 수. 그때 지우지 않은 면접 일정 가운데 맞춘 결과가 MATCHED 가 아닌 수';
COMMENT ON COLUMN ITV_EXP_APLCNT_IMP.FIN_DT IS '완료 일시. 끝난 때. 불러오는 중이면 NULL';
COMMENT ON COLUMN ITV_EXP_APLCNT_IMP.REG_ID IS '등록아이디. 불러오기를 누른 관리자의 녹스아이디. 작업이 불러왔으면 SYSTEM';
COMMENT ON COLUMN ITV_EXP_APLCNT_IMP.REG_DT IS '등록일. 넣은 때';
COMMENT ON COLUMN ITV_EXP_APLCNT_IMP.UPD_ID IS '수정아이디. 마지막으로 고친 사람의 녹스아이디(작업이면 SYSTEM). 처음 넣을 때는 등록아이디와 같다';
COMMENT ON COLUMN ITV_EXP_APLCNT_IMP.UPD_DT IS '수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다';
COMMENT ON COLUMN ITV_EXP_APLCNT_IMP.DEL_YN IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다';
-- ID: 'EXI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(ITV_EXP_SEQ.NEXTVAL, 8, '0')
CREATE INDEX IX_ITV_EXP_APLCNT_IMP_01 ON ITV_EXP_APLCNT_IMP (REG_DT);

-- 경력 기본사항
CREATE TABLE ITV_EXP_APLCNT_MST (
  APLCNT_NO     VARCHAR2(20 CHAR) NOT NULL,
  APLCNT_TYPE   VARCHAR2(30 CHAR),
  NM            VARCHAR2(50 CHAR) NOT NULL,
  NM_ENC        VARCHAR2(300 CHAR),
  NM_HASH       VARCHAR2(300 CHAR),
  SRCNG_CHNL    VARCHAR2(50 CHAR),
  APLY_DEPT_CD  VARCHAR2(30 CHAR),
  APLY_DEPT_NM  VARCHAR2(100 CHAR),
  DEPT_CD       VARCHAR2(120 CHAR),
  LRG_JOB_CD    VARCHAR2(30 CHAR),
  MID_JOB_CD    VARCHAR2(30 CHAR),
  SML_JOB_CD    VARCHAR2(30 CHAR),
  RECRTR_ID     VARCHAR2(75 CHAR),
  DATA_BASE_DT  TIMESTAMP,
  SRC_UPD_DT    TIMESTAMP,
  MIL_SVC_STAT  VARCHAR2(20 CHAR),
  MIL_PERIOD    VARCHAR2(50 CHAR),
  REG_ID        VARCHAR2(75 CHAR) NOT NULL,
  REG_DT        TIMESTAMP NOT NULL,
  UPD_ID        VARCHAR2(75 CHAR) NOT NULL,
  UPD_DT        TIMESTAMP NOT NULL,
  DEL_YN        VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  CONSTRAINT PK_ITV_EXP_APLCNT_MST PRIMARY KEY (APLCNT_NO),
  CONSTRAINT CK_ITV_EXP_APLCNT_MST_01 CHECK (DEL_YN IN ('Y', 'N'))
);
COMMENT ON TABLE ITV_EXP_APLCNT_MST IS '경력 지원자. 지원자 한 명(지원 한 건)이 한 줄. 처음 불러올 때 생기고, 채용 시스템에서 수정되면 다시 불러올 때 고친다. 그 밖에는 고치지 않는다';
COMMENT ON COLUMN ITV_EXP_APLCNT_MST.APLCNT_NO IS '지원자ID. 기본 키. 채용 시스템이 지원 한 건마다 새로 만든다(같은 사람이 다시 지원해도 새 ID라 다른 지원자로 본다. 2026-12-05 사용자)';
COMMENT ON COLUMN ITV_EXP_APLCNT_MST.APLCNT_TYPE IS '유형 코드. 경력 넷(PHD · CAREER · CAREER_PHD · CAREER_MASTER. 서버 enum ApplicantType). 받을 때(새로 받을 때와 수정된 내용을 받을 때) 서버가 학력 · 근무경력으로 정한다. 어느 유형에도 맞지 않으면 NULL. 화면에 보이는 정보이고, 에이전트는 둘로 묶어 찾는다(2026-12-29): PHD · NULL 은 에이전트 유형 PHD, 나머지 셋은 CAREER';
COMMENT ON COLUMN ITV_EXP_APLCNT_MST.NM IS '이름';
COMMENT ON COLUMN ITV_EXP_APLCNT_MST.NM_ENC IS '이름 암호문. NM 을 암호화한 값(열쇠가 있으면 되돌린다). 지금은 늘 NULL: 사내에서 암호화를 붙일 때 채우고, 그 뒤 평문 칸 NM 을 지운다(2026-12-17)';
COMMENT ON COLUMN ITV_EXP_APLCNT_MST.NM_HASH IS '이름 해시. NM 의 해시 값(되돌릴 수 없다). 같은 값을 찾을 때 쓴다. 지금은 늘 NULL: 사내에서 암호화를 붙일 때 채운다(2026-12-17)';
COMMENT ON COLUMN ITV_EXP_APLCNT_MST.SRCNG_CHNL IS '발굴경로. 헤드헌터 · 추천 · 직접지원 등';
COMMENT ON COLUMN ITV_EXP_APLCNT_MST.APLY_DEPT_CD IS '지원부서코드. DB 뷰라 코드도 받는다(2026-12-05 사용자)';
COMMENT ON COLUMN ITV_EXP_APLCNT_MST.APLY_DEPT_NM IS '지원부서명. 화면에 보이는 값';
COMMENT ON COLUMN ITV_EXP_APLCNT_MST.DEPT_CD IS '부서 코드. 지원한 사업부 → 사내 DEPARTMENT.DEPT_CODE(외래 키 없음). 채용 시스템 뷰의 dept_code. 경력 JD(ITV_EXP_JD_MST)의 같은 칸과 맞춰 JD 를 찾는다(2026-12-18)';
COMMENT ON COLUMN ITV_EXP_APLCNT_MST.LRG_JOB_CD IS '대직무 코드. 커리어스의 대직무. 채용 시스템 뷰의 large_job_code. JD 를 찾을 때 쓴다(2026-12-18)';
COMMENT ON COLUMN ITV_EXP_APLCNT_MST.MID_JOB_CD IS '중직무 코드. 공채 등록용 중직무. 채용 시스템 뷰의 middle_job_code. JD 를 찾을 때 쓴다(2026-12-18)';
COMMENT ON COLUMN ITV_EXP_APLCNT_MST.SML_JOB_CD IS '소직무 코드. 공채 등록용 소직무. 채용 시스템 뷰의 small_job_code. JD 를 찾을 때 쓴다(2026-12-18)';
COMMENT ON COLUMN ITV_EXP_APLCNT_MST.RECRTR_ID IS '채용담당자 ID. 뷰의 recruiter_code. 채용 시스템이 녹스아이디로 준다(2026-12-19 확인). 사내 USERS 에서 찾은 녹스아이디를 넣는다(지금은 화면 · AI 에 쓰지 않는다)';
COMMENT ON COLUMN ITV_EXP_APLCNT_MST.DATA_BASE_DT IS '데이터기준일. 뷰의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다)';
COMMENT ON COLUMN ITV_EXP_APLCNT_MST.SRC_UPD_DT IS '원본 기준일. 채용 시스템 뷰의 기준일(수정일이 있으면 수정일, 없으면 등록일. 시각까지). 불러올 때 읽는 범위를 거르는 값이고 참고용이다. 수정됐는지는 받은 내용을 우리 DB 의 것과 칸마다 비교해 가른다(2026-12-17)';
COMMENT ON COLUMN ITV_EXP_APLCNT_MST.MIL_SVC_STAT IS '병역사항. 병역구분. 채용 시스템 뷰의 military_status(20자까지). 값은 화면 · AI 에 주지 않고 서버가 최대 공백 기간(개월)을 셀 때만 쓴다(2026-12-15)';
COMMENT ON COLUMN ITV_EXP_APLCNT_MST.MIL_PERIOD IS '병역기간. 채용 시스템 뷰의 military_period(글자 그대로. 50자까지). 값은 화면 · AI 에 주지 않고 서버가 최대 공백 기간(개월)을 셀 때만 쓴다(2026-12-15)';
COMMENT ON COLUMN ITV_EXP_APLCNT_MST.REG_ID IS '등록아이디. 불러오기를 누른 관리자의 녹스아이디. 작업이 불러왔으면 SYSTEM';
COMMENT ON COLUMN ITV_EXP_APLCNT_MST.REG_DT IS '등록일. 넣은 때';
COMMENT ON COLUMN ITV_EXP_APLCNT_MST.UPD_ID IS '수정아이디. 마지막으로 고친 사람의 녹스아이디(작업이면 SYSTEM). 처음 넣을 때는 등록아이디와 같다';
COMMENT ON COLUMN ITV_EXP_APLCNT_MST.UPD_DT IS '수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다';
COMMENT ON COLUMN ITV_EXP_APLCNT_MST.DEL_YN IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다';

-- 경력 학력
CREATE TABLE ITV_EXP_APLCNT_EDU (
  APLCNT_NO    VARCHAR2(20 CHAR) NOT NULL,
  SEQ          NUMBER(10) NOT NULL,
  EDU_LVL      VARCHAR2(30 CHAR),
  FINAL_EDU_YN VARCHAR2(1 CHAR),
  INTG_PHD_YN  VARCHAR2(1 CHAR),
  SCHL_NM      VARCHAR2(100 CHAR),
  SCHL_LOC     VARCHAR2(100 CHAR),
  MAJOR_FIELD  VARCHAR2(50 CHAR),
  MAJOR_NM     VARCHAR2(100 CHAR),
  ADMS_DT      TIMESTAMP,
  GRDT_DT      TIMESTAMP,
  GRDT_STAT    VARCHAR2(20 CHAR),
  ADVSR        VARCHAR2(50 CHAR),
  ADVSR_ENC    VARCHAR2(300 CHAR),
  ADVSR_HASH   VARCHAR2(300 CHAR),
  LAB_NM       VARCHAR2(100 CHAR),
  REG_ID       VARCHAR2(75 CHAR) NOT NULL,
  REG_DT       TIMESTAMP NOT NULL,
  UPD_ID       VARCHAR2(75 CHAR) NOT NULL,
  UPD_DT       TIMESTAMP NOT NULL,
  DEL_YN       VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  CONSTRAINT PK_ITV_EXP_APLCNT_EDU PRIMARY KEY (APLCNT_NO, SEQ),
  CONSTRAINT CK_ITV_EXP_APLCNT_EDU_01 CHECK (DEL_YN IN ('Y', 'N')),
  CONSTRAINT CK_ITV_EXP_APLCNT_EDU_02 CHECK (FINAL_EDU_YN IS NULL OR FINAL_EDU_YN IN ('Y', 'N')),
  CONSTRAINT CK_ITV_EXP_APLCNT_EDU_03 CHECK (INTG_PHD_YN IS NULL OR INTG_PHD_YN IN ('Y', 'N'))
);
COMMENT ON TABLE ITV_EXP_APLCNT_EDU IS '경력 학력. 지원자당 여러 줄';
COMMENT ON COLUMN ITV_EXP_APLCNT_EDU.APLCNT_NO IS '지원자ID. 채용 시스템이 지원 한 건마다 새로 만든다(같은 사람이 다시 지원해도 새 ID. 2026-12-05 사용자)';
COMMENT ON COLUMN ITV_EXP_APLCNT_EDU.SEQ IS '순번. 뷰가 준 값. 없거나 그 지원자 안에서 겹치면 서버가 이어서 매긴다';
COMMENT ON COLUMN ITV_EXP_APLCNT_EDU.EDU_LVL IS '학력 구분. 학사 · 석사 · 박사 · 석박사통합 등 받은 글자 그대로(유형을 정할 때 박사 · 석박사통합 · 석사를 본다. 실제 글자는 뷰를 받고 맞춘다)';
COMMENT ON COLUMN ITV_EXP_APLCNT_EDU.FINAL_EDU_YN IS '최종학력 여부. Y · N(다른 값은 NULL)';
COMMENT ON COLUMN ITV_EXP_APLCNT_EDU.INTG_PHD_YN IS '석박사통합 여부. Y · N(다른 값은 NULL). Y 면 유형을 정할 때 박사로 본다';
COMMENT ON COLUMN ITV_EXP_APLCNT_EDU.SCHL_NM IS '학교명';
COMMENT ON COLUMN ITV_EXP_APLCNT_EDU.SCHL_LOC IS '소재지. 뷰의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다)';
COMMENT ON COLUMN ITV_EXP_APLCNT_EDU.MAJOR_FIELD IS '전공계열';
COMMENT ON COLUMN ITV_EXP_APLCNT_EDU.MAJOR_NM IS '전공';
COMMENT ON COLUMN ITV_EXP_APLCNT_EDU.ADMS_DT IS '입학일. 그 날 00:00';
COMMENT ON COLUMN ITV_EXP_APLCNT_EDU.GRDT_DT IS '졸업일. 받은 날 그대로';
COMMENT ON COLUMN ITV_EXP_APLCNT_EDU.GRDT_STAT IS '졸업여부. 졸업 · 수료 · 재학 · 중퇴. 받은 글자 그대로. 유형 판정은 "졸업"만 인정한다';
COMMENT ON COLUMN ITV_EXP_APLCNT_EDU.ADVSR IS '지도교수';
COMMENT ON COLUMN ITV_EXP_APLCNT_EDU.ADVSR_ENC IS '지도교수 암호문. ADVSR 을 암호화한 값(열쇠가 있으면 되돌린다). 지금은 늘 NULL: 사내에서 암호화를 붙일 때 채우고, 그 뒤 평문 칸 ADVSR 을 지운다(2026-12-17)';
COMMENT ON COLUMN ITV_EXP_APLCNT_EDU.ADVSR_HASH IS '지도교수 해시. ADVSR 의 해시 값(되돌릴 수 없다). 같은 값을 찾을 때 쓴다. 지금은 늘 NULL: 사내에서 암호화를 붙일 때 채운다(2026-12-17)';
COMMENT ON COLUMN ITV_EXP_APLCNT_EDU.LAB_NM IS '연구실';
COMMENT ON COLUMN ITV_EXP_APLCNT_EDU.REG_ID IS '등록아이디. 불러오기를 누른 관리자의 녹스아이디. 작업이 불러왔으면 SYSTEM';
COMMENT ON COLUMN ITV_EXP_APLCNT_EDU.REG_DT IS '등록일. 넣은 때';
COMMENT ON COLUMN ITV_EXP_APLCNT_EDU.UPD_ID IS '수정아이디. 마지막으로 고친 사람의 녹스아이디(작업이면 SYSTEM). 처음 넣을 때는 등록아이디와 같다';
COMMENT ON COLUMN ITV_EXP_APLCNT_EDU.UPD_DT IS '수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다';
COMMENT ON COLUMN ITV_EXP_APLCNT_EDU.DEL_YN IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다';

-- 경력 근무경력
CREATE TABLE ITV_EXP_APLCNT_WORK_CARR (
  APLCNT_NO    VARCHAR2(20 CHAR) NOT NULL,
  SEQ          NUMBER(10) NOT NULL,
  CMPNY_NM     VARCHAR2(100 CHAR),
  EMPL_YN      VARCHAR2(1 CHAR),
  ENTR_DT      TIMESTAMP,
  RETR_DT      TIMESTAMP,
  MAIN_CARR_YN VARCHAR2(1 CHAR),
  JOB_TITLE    VARCHAR2(50 CHAR),
  JOB_DUTY     VARCHAR2(100 CHAR),
  WORK_CNTRY   VARCHAR2(50 CHAR),
  RESP         CLOB,
  REG_ID       VARCHAR2(75 CHAR) NOT NULL,
  REG_DT       TIMESTAMP NOT NULL,
  UPD_ID       VARCHAR2(75 CHAR) NOT NULL,
  UPD_DT       TIMESTAMP NOT NULL,
  DEL_YN       VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  CONSTRAINT PK_ITV_EXP_APLCNT_WORK_CARR PRIMARY KEY (APLCNT_NO, SEQ),
  CONSTRAINT CK_ITV_EXP_APLCNT_WORK_CARR_01 CHECK (DEL_YN IN ('Y', 'N')),
  CONSTRAINT CK_ITV_EXP_APLCNT_WORK_CARR_02 CHECK (EMPL_YN IS NULL OR EMPL_YN IN ('Y', 'N')),
  CONSTRAINT CK_ITV_EXP_APLCNT_WORK_CARR_03 CHECK (MAIN_CARR_YN IS NULL OR MAIN_CARR_YN IN ('Y', 'N'))
);
COMMENT ON TABLE ITV_EXP_APLCNT_WORK_CARR IS '경력 근무경력. 지원자당 여러 줄. 회사 근무 이력';
COMMENT ON COLUMN ITV_EXP_APLCNT_WORK_CARR.APLCNT_NO IS '지원자ID. 채용 시스템이 지원 한 건마다 새로 만든다(같은 사람이 다시 지원해도 새 ID. 2026-12-05 사용자)';
COMMENT ON COLUMN ITV_EXP_APLCNT_WORK_CARR.SEQ IS '순번. 뷰가 준 값. 없거나 그 지원자 안에서 겹치면 서버가 이어서 매긴다';
COMMENT ON COLUMN ITV_EXP_APLCNT_WORK_CARR.CMPNY_NM IS '기업명';
COMMENT ON COLUMN ITV_EXP_APLCNT_WORK_CARR.EMPL_YN IS '재직여부. Y · N';
COMMENT ON COLUMN ITV_EXP_APLCNT_WORK_CARR.ENTR_DT IS '입사일';
COMMENT ON COLUMN ITV_EXP_APLCNT_WORK_CARR.RETR_DT IS '퇴사일. 재직 중이면 NULL';
COMMENT ON COLUMN ITV_EXP_APLCNT_WORK_CARR.MAIN_CARR_YN IS '대표경력. Y · N';
COMMENT ON COLUMN ITV_EXP_APLCNT_WORK_CARR.JOB_TITLE IS '직책';
COMMENT ON COLUMN ITV_EXP_APLCNT_WORK_CARR.JOB_DUTY IS '직무';
COMMENT ON COLUMN ITV_EXP_APLCNT_WORK_CARR.WORK_CNTRY IS '근무국가';
COMMENT ON COLUMN ITV_EXP_APLCNT_WORK_CARR.RESP IS '담당업무';
COMMENT ON COLUMN ITV_EXP_APLCNT_WORK_CARR.REG_ID IS '등록아이디. 불러오기를 누른 관리자의 녹스아이디. 작업이 불러왔으면 SYSTEM';
COMMENT ON COLUMN ITV_EXP_APLCNT_WORK_CARR.REG_DT IS '등록일. 넣은 때';
COMMENT ON COLUMN ITV_EXP_APLCNT_WORK_CARR.UPD_ID IS '수정아이디. 마지막으로 고친 사람의 녹스아이디(작업이면 SYSTEM). 처음 넣을 때는 등록아이디와 같다';
COMMENT ON COLUMN ITV_EXP_APLCNT_WORK_CARR.UPD_DT IS '수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다';
COMMENT ON COLUMN ITV_EXP_APLCNT_WORK_CARR.DEL_YN IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다';

-- 경력 연구경력
CREATE TABLE ITV_EXP_APLCNT_RSCH_CARR (
  APLCNT_NO  VARCHAR2(20 CHAR) NOT NULL,
  SEQ        NUMBER(10) NOT NULL,
  RSCH_ORG   VARCHAR2(100 CHAR),
  STRT_DT    TIMESTAMP,
  END_DT     TIMESTAMP,
  RSCH_TITLE VARCHAR2(300 CHAR),
  RSCH_DTL   CLOB,
  REG_ID     VARCHAR2(75 CHAR) NOT NULL,
  REG_DT     TIMESTAMP NOT NULL,
  UPD_ID     VARCHAR2(75 CHAR) NOT NULL,
  UPD_DT     TIMESTAMP NOT NULL,
  DEL_YN     VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  CONSTRAINT PK_ITV_EXP_APLCNT_RSCH_CARR PRIMARY KEY (APLCNT_NO, SEQ),
  CONSTRAINT CK_ITV_EXP_APLCNT_RSCH_CARR_01 CHECK (DEL_YN IN ('Y', 'N'))
);
COMMENT ON TABLE ITV_EXP_APLCNT_RSCH_CARR IS '경력 연구경력. 지원자당 여러 줄. 연구 과제 이력';
COMMENT ON COLUMN ITV_EXP_APLCNT_RSCH_CARR.APLCNT_NO IS '지원자ID. 채용 시스템이 지원 한 건마다 새로 만든다(같은 사람이 다시 지원해도 새 ID. 2026-12-05 사용자)';
COMMENT ON COLUMN ITV_EXP_APLCNT_RSCH_CARR.SEQ IS '순번. 뷰가 준 값. 없거나 그 지원자 안에서 겹치면 서버가 이어서 매긴다';
COMMENT ON COLUMN ITV_EXP_APLCNT_RSCH_CARR.RSCH_ORG IS '연구기관';
COMMENT ON COLUMN ITV_EXP_APLCNT_RSCH_CARR.STRT_DT IS '시작일';
COMMENT ON COLUMN ITV_EXP_APLCNT_RSCH_CARR.END_DT IS '종료일. 받은 날 그대로';
COMMENT ON COLUMN ITV_EXP_APLCNT_RSCH_CARR.RSCH_TITLE IS '연구제목';
COMMENT ON COLUMN ITV_EXP_APLCNT_RSCH_CARR.RSCH_DTL IS '연구내용';
COMMENT ON COLUMN ITV_EXP_APLCNT_RSCH_CARR.REG_ID IS '등록아이디. 불러오기를 누른 관리자의 녹스아이디. 작업이 불러왔으면 SYSTEM';
COMMENT ON COLUMN ITV_EXP_APLCNT_RSCH_CARR.REG_DT IS '등록일. 넣은 때';
COMMENT ON COLUMN ITV_EXP_APLCNT_RSCH_CARR.UPD_ID IS '수정아이디. 마지막으로 고친 사람의 녹스아이디(작업이면 SYSTEM). 처음 넣을 때는 등록아이디와 같다';
COMMENT ON COLUMN ITV_EXP_APLCNT_RSCH_CARR.UPD_DT IS '수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다';
COMMENT ON COLUMN ITV_EXP_APLCNT_RSCH_CARR.DEL_YN IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다';

-- 경력 어학자격
CREATE TABLE ITV_EXP_APLCNT_LANG_CERT (
  APLCNT_NO VARCHAR2(20 CHAR) NOT NULL,
  SEQ       NUMBER(10) NOT NULL,
  CTGR      VARCHAR2(20 CHAR),
  CERT_NM   VARCHAR2(100 CHAR),
  LANG      VARCHAR2(30 CHAR),
  GRD_SCORE VARCHAR2(30 CHAR),
  REG_ID    VARCHAR2(75 CHAR) NOT NULL,
  REG_DT    TIMESTAMP NOT NULL,
  UPD_ID    VARCHAR2(75 CHAR) NOT NULL,
  UPD_DT    TIMESTAMP NOT NULL,
  DEL_YN    VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  CONSTRAINT PK_ITV_EXP_APLCNT_LANG_CERT PRIMARY KEY (APLCNT_NO, SEQ),
  CONSTRAINT CK_ITV_EXP_APLCNT_LANG_CERT_01 CHECK (DEL_YN IN ('Y', 'N'))
);
COMMENT ON TABLE ITV_EXP_APLCNT_LANG_CERT IS '경력 어학자격. 지원자당 여러 줄';
COMMENT ON COLUMN ITV_EXP_APLCNT_LANG_CERT.APLCNT_NO IS '지원자ID. 채용 시스템이 지원 한 건마다 새로 만든다(같은 사람이 다시 지원해도 새 ID. 2026-12-05 사용자)';
COMMENT ON COLUMN ITV_EXP_APLCNT_LANG_CERT.SEQ IS '순번. 뷰가 준 값. 없거나 그 지원자 안에서 겹치면 서버가 이어서 매긴다';
COMMENT ON COLUMN ITV_EXP_APLCNT_LANG_CERT.CTGR IS '구분. 어학 · 자격증';
COMMENT ON COLUMN ITV_EXP_APLCNT_LANG_CERT.CERT_NM IS '종류. TOEIC, OPIc 등';
COMMENT ON COLUMN ITV_EXP_APLCNT_LANG_CERT.LANG IS '언어';
COMMENT ON COLUMN ITV_EXP_APLCNT_LANG_CERT.GRD_SCORE IS '등급점수. 등급 · 점수 섞임. 예 900 / IH';
COMMENT ON COLUMN ITV_EXP_APLCNT_LANG_CERT.REG_ID IS '등록아이디. 불러오기를 누른 관리자의 녹스아이디. 작업이 불러왔으면 SYSTEM';
COMMENT ON COLUMN ITV_EXP_APLCNT_LANG_CERT.REG_DT IS '등록일. 넣은 때';
COMMENT ON COLUMN ITV_EXP_APLCNT_LANG_CERT.UPD_ID IS '수정아이디. 마지막으로 고친 사람의 녹스아이디(작업이면 SYSTEM). 처음 넣을 때는 등록아이디와 같다';
COMMENT ON COLUMN ITV_EXP_APLCNT_LANG_CERT.UPD_DT IS '수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다';
COMMENT ON COLUMN ITV_EXP_APLCNT_LANG_CERT.DEL_YN IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다';

-- 경력 면담지원활동
CREATE TABLE ITV_EXP_APLCNT_ACT (
  APLCNT_NO VARCHAR2(20 CHAR) NOT NULL,
  SEQ       NUMBER(10) NOT NULL,
  ACT_TYPE  VARCHAR2(30 CHAR),
  ACT_NM    VARCHAR2(200 CHAR),
  STRT_DT   TIMESTAMP,
  END_DT    TIMESTAMP,
  ACT_DTL   CLOB,
  REG_ID    VARCHAR2(75 CHAR) NOT NULL,
  REG_DT    TIMESTAMP NOT NULL,
  UPD_ID    VARCHAR2(75 CHAR) NOT NULL,
  UPD_DT    TIMESTAMP NOT NULL,
  DEL_YN    VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  CONSTRAINT PK_ITV_EXP_APLCNT_ACT PRIMARY KEY (APLCNT_NO, SEQ),
  CONSTRAINT CK_ITV_EXP_APLCNT_ACT_01 CHECK (DEL_YN IN ('Y', 'N'))
);
COMMENT ON TABLE ITV_EXP_APLCNT_ACT IS '경력 면담지원활동. 지원자당 여러 줄. 채용 과정의 면담 · 지원 활동 기록';
COMMENT ON COLUMN ITV_EXP_APLCNT_ACT.APLCNT_NO IS '지원자ID. 채용 시스템이 지원 한 건마다 새로 만든다(같은 사람이 다시 지원해도 새 ID. 2026-12-05 사용자)';
COMMENT ON COLUMN ITV_EXP_APLCNT_ACT.SEQ IS '순번. 뷰가 준 값. 없거나 그 지원자 안에서 겹치면 서버가 이어서 매긴다';
COMMENT ON COLUMN ITV_EXP_APLCNT_ACT.ACT_TYPE IS '활동구분. 면담 · 지원활동 등';
COMMENT ON COLUMN ITV_EXP_APLCNT_ACT.ACT_NM IS '활동명';
COMMENT ON COLUMN ITV_EXP_APLCNT_ACT.STRT_DT IS '활동기간 시작';
COMMENT ON COLUMN ITV_EXP_APLCNT_ACT.END_DT IS '활동기간 종료. 받은 날 그대로';
COMMENT ON COLUMN ITV_EXP_APLCNT_ACT.ACT_DTL IS '활동내용';
COMMENT ON COLUMN ITV_EXP_APLCNT_ACT.REG_ID IS '등록아이디. 불러오기를 누른 관리자의 녹스아이디. 작업이 불러왔으면 SYSTEM';
COMMENT ON COLUMN ITV_EXP_APLCNT_ACT.REG_DT IS '등록일. 넣은 때';
COMMENT ON COLUMN ITV_EXP_APLCNT_ACT.UPD_ID IS '수정아이디. 마지막으로 고친 사람의 녹스아이디(작업이면 SYSTEM). 처음 넣을 때는 등록아이디와 같다';
COMMENT ON COLUMN ITV_EXP_APLCNT_ACT.UPD_DT IS '수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다';
COMMENT ON COLUMN ITV_EXP_APLCNT_ACT.DEL_YN IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다';

-- 경력 지원동기
CREATE TABLE ITV_EXP_APLCNT_MOTV (
  APLCNT_NO VARCHAR2(20 CHAR) NOT NULL,
  SEQ       NUMBER(10) NOT NULL,
  ITM_NM    VARCHAR2(200 CHAR),
  CONT      CLOB,
  REG_ID    VARCHAR2(75 CHAR) NOT NULL,
  REG_DT    TIMESTAMP NOT NULL,
  UPD_ID    VARCHAR2(75 CHAR) NOT NULL,
  UPD_DT    TIMESTAMP NOT NULL,
  DEL_YN    VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  CONSTRAINT PK_ITV_EXP_APLCNT_MOTV PRIMARY KEY (APLCNT_NO, SEQ),
  CONSTRAINT CK_ITV_EXP_APLCNT_MOTV_01 CHECK (DEL_YN IN ('Y', 'N'))
);
COMMENT ON TABLE ITV_EXP_APLCNT_MOTV IS '경력 지원동기. 지원자당 여러 줄(문항 하나가 한 줄). 지금은 저장하고 건수만 센다(나중에 질문을 만들 때 쓸 예정)';
COMMENT ON COLUMN ITV_EXP_APLCNT_MOTV.APLCNT_NO IS '지원자ID. 채용 시스템이 지원 한 건마다 새로 만든다(같은 사람이 다시 지원해도 새 ID. 2026-12-05 사용자)';
COMMENT ON COLUMN ITV_EXP_APLCNT_MOTV.SEQ IS '순번. 원본에 없어 받은 순서대로 1부터 우리가 붙인다. 이 표를 가리키는 표가 없어 불러올 때마다 바뀌어도 된다';
COMMENT ON COLUMN ITV_EXP_APLCNT_MOTV.ITM_NM IS '항목. 문항 제목(예 지원 동기)';
COMMENT ON COLUMN ITV_EXP_APLCNT_MOTV.CONT IS '내용. 지원자가 쓴 글. 받은 그대로 둔다. 지금은 저장하고 건수만 센다. 나중에 질문을 만들 때 쓸 예정이다(지금은 화면 · AI 로 가지 않는다)';
COMMENT ON COLUMN ITV_EXP_APLCNT_MOTV.REG_ID IS '등록아이디. 불러오기를 누른 관리자의 녹스아이디. 작업이 불러왔으면 SYSTEM';
COMMENT ON COLUMN ITV_EXP_APLCNT_MOTV.REG_DT IS '등록일. 넣은 때';
COMMENT ON COLUMN ITV_EXP_APLCNT_MOTV.UPD_ID IS '수정아이디. 마지막으로 고친 사람의 녹스아이디(작업이면 SYSTEM). 처음 넣을 때는 등록아이디와 같다';
COMMENT ON COLUMN ITV_EXP_APLCNT_MOTV.UPD_DT IS '수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다';
COMMENT ON COLUMN ITV_EXP_APLCNT_MOTV.DEL_YN IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다';

-- 경력 첨부파일
CREATE TABLE ITV_EXP_APLCNT_ATCH (
  ATCH_ID       VARCHAR2(20 CHAR) NOT NULL,
  APLCNT_NO     VARCHAR2(20 CHAR) NOT NULL,
  SEQ           NUMBER(10) NOT NULL,
  DOC_TYPE      VARCHAR2(30 CHAR),
  FILE_TYPE     VARCHAR2(20 CHAR) NOT NULL,
  EXTR_STAT     VARCHAR2(20 CHAR) DEFAULT 'WAITING' NOT NULL,
  EXTR_MTHD     VARCHAR2(10 CHAR),
  SRC_FILE_KEY  VARCHAR2(200 CHAR) NOT NULL,
  FILE_NM       VARCHAR2(255 CHAR) NOT NULL,
  FILE_SIZE     NUMBER(19),
  STRG_PATH     VARCHAR2(500 CHAR),
  EXTR_TXT      CLOB,
  FAIL_RSN      VARCHAR2(1000 CHAR),
  EXTR_RND      NUMBER(5) DEFAULT 1 NOT NULL,
  EXTR_TXT_RND  NUMBER(5),
  LAST_ATMPT_DT TIMESTAMP,
  EXTR_DT       TIMESTAMP,
  REG_ID        VARCHAR2(75 CHAR) NOT NULL,
  REG_DT        TIMESTAMP NOT NULL,
  UPD_ID        VARCHAR2(75 CHAR) NOT NULL,
  UPD_DT        TIMESTAMP NOT NULL,
  DEL_YN        VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  CONSTRAINT PK_ITV_EXP_APLCNT_ATCH PRIMARY KEY (ATCH_ID),
  CONSTRAINT CK_ITV_EXP_APLCNT_ATCH_01 CHECK (DEL_YN IN ('Y', 'N')),
  CONSTRAINT CK_ITV_EXP_APLCNT_ATCH_02 CHECK (REGEXP_LIKE(ATCH_ID, '^EXA[0-9]{16}$')),
  CONSTRAINT CK_ITV_EXP_APLCNT_ATCH_03 CHECK (FILE_TYPE IN ('WORD', 'PPT', 'PDF', 'IMAGE', 'OTHER')),
  CONSTRAINT CK_ITV_EXP_APLCNT_ATCH_04 CHECK (EXTR_STAT IN ('WAITING', 'DOWNLOAD_FAILED', 'RUNNING', 'OK', 'LOW', 'FAILED')),
  CONSTRAINT CK_ITV_EXP_APLCNT_ATCH_05 CHECK (EXTR_MTHD IS NULL OR EXTR_MTHD IN ('TEXT', 'OCR')),
  CONSTRAINT CK_ITV_EXP_APLCNT_ATCH_06 CHECK (EXTR_RND >= 1),
  CONSTRAINT CK_ITV_EXP_APLCNT_ATCH_07 CHECK (EXTR_STAT IN ('WAITING', 'DOWNLOAD_FAILED') OR STRG_PATH IS NOT NULL)
);
COMMENT ON TABLE ITV_EXP_APLCNT_ATCH IS '경력 첨부파일. 첨부파일 하나가 한 줄. 파일 정보와 마지막 글 추출 결과';
COMMENT ON COLUMN ITV_EXP_APLCNT_ATCH.ATCH_ID IS '첨부파일 ID. EXA + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리. 예 EXA2026120500000001. 시퀀스 ITV_EXP_SEQ';
COMMENT ON COLUMN ITV_EXP_APLCNT_ATCH.APLCNT_NO IS '지원자ID. 채용 시스템이 지원 한 건마다 새로 만든다(같은 사람이 다시 지원해도 새 ID. 2026-12-05 사용자)';
COMMENT ON COLUMN ITV_EXP_APLCNT_ATCH.SEQ IS '순번. 뷰가 준 값. 0 이하이거나 그 지원자 안에서 겹치는 줄은 받지 않는다';
COMMENT ON COLUMN ITV_EXP_APLCNT_ATCH.DOC_TYPE IS '문서유형. 이력서 · 경력기술서 · 포트폴리오 등';
COMMENT ON COLUMN ITV_EXP_APLCNT_ATCH.FILE_TYPE IS '원본 형식. WORD(doc · docx) · PPT(ppt · pptx) · PDF · IMAGE(jpg · jpeg · png) · OTHER. 파일명의 확장자로 정한다';
COMMENT ON COLUMN ITV_EXP_APLCNT_ATCH.EXTR_STAT IS '추출 상태. WAITING(받기 전) · DOWNLOAD_FAILED(받기 실패) · RUNNING(추출 중) · OK(정상) · LOW(글자 적음) · FAILED(추출 실패)';
COMMENT ON COLUMN ITV_EXP_APLCNT_ATCH.EXTR_MTHD IS '추출 방법. TEXT(텍스트 추출) · OCR. 추출을 시작하기 전에는 NULL';
COMMENT ON COLUMN ITV_EXP_APLCNT_ATCH.SRC_FILE_KEY IS '원본 파일 키. 원본을 받을 때 파일 API 에 넘기는 뷰의 file_key(200자까지. 길이는 실제 뷰를 받고 맞춘다). 비어 있으면 지원자ID/순번';
COMMENT ON COLUMN ITV_EXP_APLCNT_ATCH.FILE_NM IS '파일명';
COMMENT ON COLUMN ITV_EXP_APLCNT_ATCH.FILE_SIZE IS '파일크기. byte. 뷰가 준 값';
COMMENT ON COLUMN ITV_EXP_APLCNT_ATCH.STRG_PATH IS '저장 위치. 파일 저장소 안의 원본 위치. 받기 전 · 받기 실패면 NULL';
COMMENT ON COLUMN ITV_EXP_APLCNT_ATCH.EXTR_TXT IS '뽑힌 글. 사람이 고치지 않는다(2026-11-27 사용자 결정)';
COMMENT ON COLUMN ITV_EXP_APLCNT_ATCH.FAIL_RSN IS '실패 까닭. 받기 실패 · 추출 실패 · 글자 적음의 까닭. 다시 추출이 앞만 못해 앞의 글을 그대로 둔 때에도 적는다(그때 상태는 OK · LOW. 2026-12-16)';
COMMENT ON COLUMN ITV_EXP_APLCNT_ATCH.EXTR_RND IS '추출 회차. 처음 1, 화면에서 다시 추출을 누를 때마다 1씩 늘린다(원본이 없으면 파일부터 다시 받는다)';
COMMENT ON COLUMN ITV_EXP_APLCNT_ATCH.EXTR_TXT_RND IS '글 추출 회차. 지금 글(EXTR_TXT)을 처음 뽑은 회차. 글이 없으면 NULL. 다시 추출한 글이 앞과 같으면 그대로 둔다(사전 리포트가 쓴 글이 바뀌었는지 견줄 때 쓴다. 2026-12-16)';
COMMENT ON COLUMN ITV_EXP_APLCNT_ATCH.LAST_ATMPT_DT IS '마지막 시도 일시. 마지막으로 받기 · 추출을 시작한 때. 받기 전이거나 순서를 기다리면 NULL(다시 추출을 누르면 NULL 로 되돌린다). 시작한 뒤 오래 멈춘 줄은 실패로 돌리고, 시작하지 못한 줄은 다시 맡긴다';
COMMENT ON COLUMN ITV_EXP_APLCNT_ATCH.EXTR_DT IS '추출 종료 일시. 마지막 받기 · 추출이 끝난 때(받기 실패 · 멈춤 처리 포함)';
COMMENT ON COLUMN ITV_EXP_APLCNT_ATCH.REG_ID IS '등록아이디. 불러오기를 누른 관리자의 녹스아이디. 작업이 불러왔으면 SYSTEM';
COMMENT ON COLUMN ITV_EXP_APLCNT_ATCH.REG_DT IS '등록일. 넣은 때';
COMMENT ON COLUMN ITV_EXP_APLCNT_ATCH.UPD_ID IS '수정아이디. 마지막으로 고친 사람의 녹스아이디(작업이면 SYSTEM). 처음 넣을 때는 등록아이디와 같다';
COMMENT ON COLUMN ITV_EXP_APLCNT_ATCH.UPD_DT IS '수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다';
COMMENT ON COLUMN ITV_EXP_APLCNT_ATCH.DEL_YN IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다';
-- ID: 'EXA' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(ITV_EXP_SEQ.NEXTVAL, 8, '0')
CREATE INDEX IX_ITV_EXP_APLCNT_ATCH_01 ON ITV_EXP_APLCNT_ATCH (APLCNT_NO);
CREATE INDEX IX_ITV_EXP_APLCNT_ATCH_02 ON ITV_EXP_APLCNT_ATCH (EXTR_STAT, LAST_ATMPT_DT);
CREATE INDEX IX_ITV_EXP_APLCNT_ATCH_03 ON ITV_EXP_APLCNT_ATCH (APLCNT_NO, SEQ);

-- 경력 불러오기 결과(지원자별)
CREATE TABLE ITV_EXP_APLCNT_IMP_RSLT (
  IMP_ID      VARCHAR2(20 CHAR) NOT NULL,
  APLCNT_NO   VARCHAR2(20 CHAR) NOT NULL,
  RSLT_CD     VARCHAR2(20 CHAR) NOT NULL,
  APLCNT_TYPE VARCHAR2(30 CHAR),
  APLCNT_NM   VARCHAR2(50 CHAR),
  APLCNT_NM_ENC VARCHAR2(300 CHAR),
  APLCNT_NM_HASH VARCHAR2(300 CHAR),
  REG_ID      VARCHAR2(75 CHAR) NOT NULL,
  REG_DT      TIMESTAMP NOT NULL,
  UPD_ID      VARCHAR2(75 CHAR) NOT NULL,
  UPD_DT      TIMESTAMP NOT NULL,
  DEL_YN      VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  CONSTRAINT PK_ITV_EXP_APLCNT_IMP_RSLT PRIMARY KEY (IMP_ID, APLCNT_NO),
  CONSTRAINT CK_ITV_EXP_APLCNT_IMP_RSLT_01 CHECK (DEL_YN IN ('Y', 'N')),
  CONSTRAINT CK_ITV_EXP_APLCNT_IMP_RSLT_02 CHECK (RSLT_CD IN ('NEW', 'UPDATED', 'EXISTS')),
  CONSTRAINT CK_ITV_EXP_APLCNT_IMP_RSLT_03 CHECK (RSLT_CD IN ('NEW', 'UPDATED') OR APLCNT_TYPE IS NULL)
);
COMMENT ON TABLE ITV_EXP_APLCNT_IMP_RSLT IS '경력 불러오기 결과. 불러오기 한 번 × 그때 뷰에 있던 지원자 한 명이 한 줄(새로 받음 · 이미 있음)';
COMMENT ON COLUMN ITV_EXP_APLCNT_IMP_RSLT.IMP_ID IS '불러오기 기록 ID. 어느 불러오기인가 → ITV_EXP_APLCNT_IMP.IMP_ID';
COMMENT ON COLUMN ITV_EXP_APLCNT_IMP_RSLT.APLCNT_NO IS '지원자ID. 채용 시스템이 지원 한 건마다 새로 만든다(같은 사람이 다시 지원해도 새 ID. 2026-12-05 사용자)';
COMMENT ON COLUMN ITV_EXP_APLCNT_IMP_RSLT.RSLT_CD IS '결과 코드. NEW(새로 받음) · UPDATED(받은 내용이 달라 지우고 새로 만듦. 2026-12-17) · EXISTS(내용이 같거나 면접일이 지나 · 면접을 시작해 건너뜀)';
COMMENT ON COLUMN ITV_EXP_APLCNT_IMP_RSLT.APLCNT_TYPE IS '유형 코드. NEW · UPDATED 이면 그때 정한 유형(없으면 NULL). EXISTS 이면 NULL';
COMMENT ON COLUMN ITV_EXP_APLCNT_IMP_RSLT.APLCNT_NM IS '지원자 이름. 그때 뷰의 이름(50자까지). 화면의 불러오기 결과에는 NEW 줄만 보인다(2026-12-07)';
COMMENT ON COLUMN ITV_EXP_APLCNT_IMP_RSLT.APLCNT_NM_ENC IS '지원자 이름 암호문. APLCNT_NM 을 암호화한 값(열쇠가 있으면 되돌린다). 지금은 늘 NULL: 사내에서 암호화를 붙일 때 채우고, 그 뒤 평문 칸 APLCNT_NM 을 지운다(2026-12-17)';
COMMENT ON COLUMN ITV_EXP_APLCNT_IMP_RSLT.APLCNT_NM_HASH IS '지원자 이름 해시. APLCNT_NM 의 해시 값(되돌릴 수 없다). 같은 값을 찾을 때 쓴다. 지금은 늘 NULL: 사내에서 암호화를 붙일 때 채운다(2026-12-17)';
COMMENT ON COLUMN ITV_EXP_APLCNT_IMP_RSLT.REG_ID IS '등록아이디. 불러오기를 누른 관리자의 녹스아이디. 작업이 불러왔으면 SYSTEM';
COMMENT ON COLUMN ITV_EXP_APLCNT_IMP_RSLT.REG_DT IS '등록일. 넣은 때';
COMMENT ON COLUMN ITV_EXP_APLCNT_IMP_RSLT.UPD_ID IS '수정아이디. 마지막으로 고친 사람의 녹스아이디(작업이면 SYSTEM). 처음 넣을 때는 등록아이디와 같다';
COMMENT ON COLUMN ITV_EXP_APLCNT_IMP_RSLT.UPD_DT IS '수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다';
COMMENT ON COLUMN ITV_EXP_APLCNT_IMP_RSLT.DEL_YN IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다';
-- 참조(제약 없음): ITV_EXP_APLCNT_IMP_RSLT(IMP_ID) -> ITV_EXP_APLCNT_IMP(IMP_ID)
CREATE INDEX IX_ITV_EXP_APLCNT_IMP_RSLT_01 ON ITV_EXP_APLCNT_IMP_RSLT (APLCNT_NO);

-- 경력 면접 일정
CREATE TABLE ITV_EXP_INTV_SCHD (
  INTV_ID      VARCHAR2(20 CHAR) NOT NULL,
  AGENT_ID     VARCHAR2(20 CHAR),
  APLCNT_NO    VARCHAR2(20 CHAR) NOT NULL,
  INTV_TYPE_CD VARCHAR2(30 CHAR) NOT NULL,
  MATCH_STAT   VARCHAR2(20 CHAR) NOT NULL,
  SCHD_NO      VARCHAR2(30 CHAR) NOT NULL,
  STRT_DT      TIMESTAMP NOT NULL,
  END_DT       TIMESTAMP,
  PLACE_NM     VARCHAR2(100 CHAR),
  REG_ID       VARCHAR2(75 CHAR) NOT NULL,
  REG_DT       TIMESTAMP NOT NULL,
  UPD_ID       VARCHAR2(75 CHAR) NOT NULL,
  UPD_DT       TIMESTAMP NOT NULL,
  DEL_YN       VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  CONSTRAINT PK_ITV_EXP_INTV_SCHD PRIMARY KEY (INTV_ID),
  CONSTRAINT CK_ITV_EXP_INTV_SCHD_01 CHECK (DEL_YN IN ('Y', 'N')),
  CONSTRAINT CK_ITV_EXP_INTV_SCHD_02 CHECK (REGEXP_LIKE(INTV_ID, '^EIV[0-9]{16}$')),
  CONSTRAINT CK_ITV_EXP_INTV_SCHD_03 CHECK (MATCH_STAT IN ('MATCHED', 'DUPLICATE', 'UNKNOWN_KIND', 'NO_TYPE', 'NO_APPLICANT')),
  CONSTRAINT CK_ITV_EXP_INTV_SCHD_04 CHECK ((MATCH_STAT = 'MATCHED' AND AGENT_ID IS NOT NULL) OR (MATCH_STAT <> 'MATCHED' AND AGENT_ID IS NULL)),
  CONSTRAINT CK_ITV_EXP_INTV_SCHD_05 CHECK (END_DT IS NULL OR END_DT > STRT_DT)
);
COMMENT ON TABLE ITV_EXP_INTV_SCHD IS '경력 면접 일정. 면접 한 번이 한 줄. 불러올 때 생기고, 방 · 리포트 · 메일이 이 표의 면접 키로 이어진다';
COMMENT ON COLUMN ITV_EXP_INTV_SCHD.INTV_ID IS '면접 키. 우리가 만든다. 화면 주소 · Agent 연결 · 면접 방 · 리포트 · 메일이 이 키를 쓴다(2026-12-05 사용자 "면접 키값을 우리가 만들어 사용하고 채용면접시스템에서 주는 건 기록용으로"). EIV + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리. 예 EIV2026120500000001. 시퀀스 ITV_EXP_SEQ';
COMMENT ON COLUMN ITV_EXP_INTV_SCHD.AGENT_ID IS '에이전트 ID. 맞춘 에이전트 → ITV_AGENT_MST.AGENT_ID. 지원자의 유형 + 면접 종류 코드로 찾는다. 맞추지 못했으면 NULL';
COMMENT ON COLUMN ITV_EXP_INTV_SCHD.APLCNT_NO IS '지원자ID. 채용 시스템이 지원 한 건마다 새로 만든다(같은 사람이 다시 지원해도 새 ID. 2026-12-05 사용자)';
COMMENT ON COLUMN ITV_EXP_INTV_SCHD.INTV_TYPE_CD IS '면접 종류 코드. 기술면접 TECH · HR면접 HR(2026-12-24). 경력 에이전트의 면접 종류 코드(ITV_AGENT_MST.INTV_TYPE_CD)와 견준다';
COMMENT ON COLUMN ITV_EXP_INTV_SCHD.MATCH_STAT IS '맞춘 결과. MATCHED(맞춤) · DUPLICATE(같은 지원자의 같은 면접 종류가 이미 있음) · UNKNOWN_KIND(그 유형에 없는 면접 종류) · NO_TYPE(지원자의 유형을 정하지 못함) · NO_APPLICANT(기본사항에 없는 지원자)';
COMMENT ON COLUMN ITV_EXP_INTV_SCHD.SCHD_NO IS '채용 시스템 면접ID. 채용 면접 시스템의 면접ID. 기록용. 다시 불러올 때 같은 면접을 찾는 데만 쓴다';
COMMENT ON COLUMN ITV_EXP_INTV_SCHD.STRT_DT IS '시작 시각. 면접일 포함';
COMMENT ON COLUMN ITV_EXP_INTV_SCHD.END_DT IS '끝 시각. 이 시각은 포함하지 않는다. 뷰에 없거나 시작보다 늦지 않으면 NULL';
COMMENT ON COLUMN ITV_EXP_INTV_SCHD.PLACE_NM IS '장소';
COMMENT ON COLUMN ITV_EXP_INTV_SCHD.REG_ID IS '등록아이디. 불러오기를 누른 관리자의 녹스아이디. 작업이 불러왔으면 SYSTEM';
COMMENT ON COLUMN ITV_EXP_INTV_SCHD.REG_DT IS '등록일. 넣은 때';
COMMENT ON COLUMN ITV_EXP_INTV_SCHD.UPD_ID IS '수정아이디. 마지막으로 고친 사람의 녹스아이디(작업이면 SYSTEM). 처음 넣을 때는 등록아이디와 같다';
COMMENT ON COLUMN ITV_EXP_INTV_SCHD.UPD_DT IS '수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다';
COMMENT ON COLUMN ITV_EXP_INTV_SCHD.DEL_YN IS '삭제 유무. N = 쓰는 줄, Y = 이번 불러오기에 오지 않아 지운 줄(같은 면접ID가 다시 오면 N 으로 되살린다). 면접일이 지났거나 면접 방을 시작한 일정은 지우지 않는다(진행하지 않은 일정이 다른 면접ID 로 다시 등록되면 지운다. 새 일정이 함께 오는 동안에는 다시 와도 되살리지 않는다)';
-- ID: 'EIV' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(ITV_EXP_SEQ.NEXTVAL, 8, '0')
-- 참조(제약 없음): ITV_EXP_INTV_SCHD(AGENT_ID) -> ITV_AGENT_MST(AGENT_ID)
CREATE INDEX IX_ITV_EXP_INTV_SCHD_01 ON ITV_EXP_INTV_SCHD (SCHD_NO);
CREATE INDEX IX_ITV_EXP_INTV_SCHD_02 ON ITV_EXP_INTV_SCHD (APLCNT_NO, MATCH_STAT, STRT_DT);
CREATE INDEX IX_ITV_EXP_INTV_SCHD_03 ON ITV_EXP_INTV_SCHD (STRT_DT);
CREATE INDEX IX_ITV_EXP_INTV_SCHD_04 ON ITV_EXP_INTV_SCHD (AGENT_ID);

-- 경력 면접 일정 × 면접위원
CREATE TABLE ITV_EXP_INTV_SCHD_INTVR (
  INTV_ID VARCHAR2(20 CHAR) NOT NULL,
  USR_ID  VARCHAR2(75 CHAR) NOT NULL,
  ATND_YN VARCHAR2(1 CHAR),
  LAST_ATND_DT TIMESTAMP,
  REG_ID  VARCHAR2(75 CHAR) NOT NULL,
  REG_DT  TIMESTAMP NOT NULL,
  UPD_ID  VARCHAR2(75 CHAR) NOT NULL,
  UPD_DT  TIMESTAMP NOT NULL,
  DEL_YN  VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  CONSTRAINT PK_ITV_EXP_INTV_SCHD_INTVR PRIMARY KEY (INTV_ID, USR_ID),
  CONSTRAINT CK_ITV_EXP_INTV_SCHD_INTVR_01 CHECK (DEL_YN IN ('Y', 'N')),
  CONSTRAINT CK_ITV_EXP_INTV_SCHD_INTVR_02 CHECK (ATND_YN = 'Y')
);
COMMENT ON TABLE ITV_EXP_INTV_SCHD_INTVR IS '경력 면접 일정 면접위원. 면접 한 번 × 면접위원 한 명이 한 줄. 일정을 다시 받으면 빠진 사람은 지우고 새 사람은 넣고 남는 사람의 줄은 그대로 둔다. 면접위원 권한의 근거다';
COMMENT ON COLUMN ITV_EXP_INTV_SCHD_INTVR.INTV_ID IS '면접 키. 어느 면접인가 → ITV_EXP_INTV_SCHD.INTV_ID';
COMMENT ON COLUMN ITV_EXP_INTV_SCHD_INTVR.USR_ID IS '면접위원 녹스아이디. 이름 · 부서는 저장하지 않고 사내 사람 정보에서 찾는다(없으면 -)';
COMMENT ON COLUMN ITV_EXP_INTV_SCHD_INTVR.ATND_YN IS '참석 여부. Y = 면접위원이 면접일에 면접 방에 들어왔다(서버가 저절로 넣는다). 비어 있으면 아직 들어오지 않은 것이다. 불참이라는 뜻이 아니고 N 은 쓰지 않는다. 일정을 다시 받아도 남는 사람은 그대로 두고, 면접 날짜가 바뀌면 비운다';
COMMENT ON COLUMN ITV_EXP_INTV_SCHD_INTVR.LAST_ATND_DT IS '마지막 참석 일시. 참석(ATND_YN = Y)한 면접위원의 화면이 면접일에 면접 방에서 마지막으로 "지금 있다"고 알린 때(2026-12-18. 화면이 20초쯤마다 알린다). 이때부터 정해 둔 시간(기본 60초) 안이면 화면에 접속 중으로 보인다. 참석이 비어 있으면 이 칸도 비어 있다. 이 칸만 바꿀 때는 수정아이디 · 수정일을 바꾸지 않는다. 면접 날짜가 바뀌면 참석과 함께 비운다';
COMMENT ON COLUMN ITV_EXP_INTV_SCHD_INTVR.REG_ID IS '등록아이디. 불러오기를 누른 관리자의 녹스아이디. 작업이 불러왔으면 SYSTEM';
COMMENT ON COLUMN ITV_EXP_INTV_SCHD_INTVR.REG_DT IS '등록일. 그 면접위원이 그 일정에 처음 들어온 불러오기 때';
COMMENT ON COLUMN ITV_EXP_INTV_SCHD_INTVR.UPD_ID IS '수정아이디. 마지막으로 고친 사람의 녹스아이디(작업이면 SYSTEM, 참석이 기록되면 그 면접위원). 처음 넣을 때는 등록아이디와 같다';
COMMENT ON COLUMN ITV_EXP_INTV_SCHD_INTVR.UPD_DT IS '수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다';
COMMENT ON COLUMN ITV_EXP_INTV_SCHD_INTVR.DEL_YN IS '삭제 유무. 늘 N(일정에서 빠진 면접위원의 줄은 실제로 지운다)';
-- 참조(제약 없음): ITV_EXP_INTV_SCHD_INTVR(INTV_ID) -> ITV_EXP_INTV_SCHD(INTV_ID)
CREATE INDEX IX_ITV_EXP_INTV_SCHD_INTVR_01 ON ITV_EXP_INTV_SCHD_INTVR (USR_ID);

-- 경력 사전 리포트
CREATE TABLE ITV_EXP_PRE_RPT (
  PRE_RPT_ID    VARCHAR2(20 CHAR) NOT NULL,
  APLCNT_NO     VARCHAR2(20 CHAR) NOT NULL,
  CUR_YN        VARCHAR2(1 CHAR) NOT NULL,
  GEN_STAT      VARCHAR2(20 CHAR) NOT NULL,
  CRT_CAUSE     VARCHAR2(30 CHAR) NOT NULL,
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
  CONSTRAINT PK_ITV_EXP_PRE_RPT PRIMARY KEY (PRE_RPT_ID),
  CONSTRAINT CK_ITV_EXP_PRE_RPT_01 CHECK (DEL_YN IN ('Y', 'N')),
  CONSTRAINT CK_ITV_EXP_PRE_RPT_02 CHECK (REGEXP_LIKE(PRE_RPT_ID, '^EPR[0-9]{16}$')),
  CONSTRAINT CK_ITV_EXP_PRE_RPT_03 CHECK (GEN_STAT IN ('RUNNING', 'RETRY', 'SUCCEEDED', 'FAILED')),
  CONSTRAINT CK_ITV_EXP_PRE_RPT_04 CHECK ((GEN_STAT = 'RETRY' AND NEXT_ATMPT_DT IS NOT NULL) OR (GEN_STAT <> 'RETRY' AND NEXT_ATMPT_DT IS NULL)),
  CONSTRAINT CK_ITV_EXP_PRE_RPT_05 CHECK (CUR_YN = 'N' OR GEN_STAT = 'SUCCEEDED'),
  CONSTRAINT CK_ITV_EXP_PRE_RPT_06 CHECK (ATMPT_CNT >= 1),
  CONSTRAINT CK_ITV_EXP_PRE_RPT_07 CHECK (CRT_CAUSE IN ('FIRST', 'ATTACHMENT_CHANGED', 'MANUAL', 'PREVIOUS_INTERVIEW')),
  CONSTRAINT CK_ITV_EXP_PRE_RPT_08 CHECK (CUR_YN IN ('Y', 'N'))
);
COMMENT ON TABLE ITV_EXP_PRE_RPT IS '경력 사전 리포트. 지원자의 사전 리포트를 한 번 만든 것이 한 줄(공통 부분). 다시 만들면 줄이 늘고 지금 쓰는 줄은 현재 여부 Y';
COMMENT ON COLUMN ITV_EXP_PRE_RPT.PRE_RPT_ID IS '사전 리포트 ID. EPR + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리. 예 EPR2026120500000001. 시퀀스 ITV_EXP_SEQ';
COMMENT ON COLUMN ITV_EXP_PRE_RPT.APLCNT_NO IS '지원자ID. 채용 시스템이 지원 한 건마다 새로 만든다(같은 사람이 다시 지원해도 새 ID. 2026-12-05 사용자)';
COMMENT ON COLUMN ITV_EXP_PRE_RPT.CUR_YN IS '현재 여부. 지금 쓰는 줄인가. 다 만든 줄만 Y';
COMMENT ON COLUMN ITV_EXP_PRE_RPT.GEN_STAT IS '생성 상태. RUNNING(만드는 중) · RETRY(다시 시도 기다림) · SUCCEEDED(만들어짐) · FAILED(실패)';
COMMENT ON COLUMN ITV_EXP_PRE_RPT.CRT_CAUSE IS '만든 까닭. FIRST(처음) · ATTACHMENT_CHANGED(다시 추출해 첨부파일이 바뀜, 자동) · MANUAL(사람이 다시 만들기를 누름) · PREVIOUS_INTERVIEW(기술면접의 AI 리포트가 끝나 HR면접 것을 다시 만듦, 자동. 2026-12-21)';
COMMENT ON COLUMN ITV_EXP_PRE_RPT.ATMPT_CNT IS '시도 횟수. 이 한 번 만들기에 시도한 횟수. 시작할 때 1, 다시 시도할 때마다 1씩 는다. 최대는 서버 설정(임시 3번)';
COMMENT ON COLUMN ITV_EXP_PRE_RPT.LAST_ATMPT_DT IS '마지막 시도 일시. 마지막으로 시도를 시작한 때. 서버의 줄에서 차례를 기다리는 동안에는 맡은 서버가 주기적으로 새로 적는다(2026-12-25)';
COMMENT ON COLUMN ITV_EXP_PRE_RPT.NEXT_ATMPT_DT IS '다음 시도 일시. 다음에 다시 시도할 때. RETRY 일 때만';
COMMENT ON COLUMN ITV_EXP_PRE_RPT.CONT IS '내용. 2026-12-27 부터 만든 줄은 학력 · 경력 요약(JSON 하나: headline · career[label · text]. 지원자마다 AI 를 한 번 불러 만든다. 못 만들었으면 NULL). 2026-12-24 ~ 26 에 만든 줄은 늘 NULL(면접 종류마다의 내용은 ITV_EXP_TYPE_RPT 에 있다). 그전에 만든 줄은 사전 리포트 전체(JSON 하나: headline · keyPoints · strengths · checkPoints · timeline · excluded)';
COMMENT ON COLUMN ITV_EXP_PRE_RPT.FAIL_RSN IS '실패 까닭. 다시 시도 기다림 · 실패면 마지막 오류. 다 만들면 NULL';
COMMENT ON COLUMN ITV_EXP_PRE_RPT.AI_MODEL_NM IS 'AI 모델 이름. 2026-12-24 부터 만든 줄은 늘 NULL(학력 · 경력 요약의 모델은 적지 않는다). 그전에 만든 줄은 만들 때 쓴 모델';
COMMENT ON COLUMN ITV_EXP_PRE_RPT.PROMPT_VER IS '지시문 판. 2026-12-24 부터 만든 줄은 늘 NULL(학력 · 경력 요약에는 판을 두지 않았다). 그전에 만든 줄은 만들 때 쓴 지시문 판(common-report-v2)';
COMMENT ON COLUMN ITV_EXP_PRE_RPT.GEN_DT IS '생성 완료 일시. 다 만든 때';
COMMENT ON COLUMN ITV_EXP_PRE_RPT.REG_ID IS '등록아이디. 만들기를 시작한 사람의 녹스아이디(불러오기 · 다시 추출 · 다시 만들기를 누른 관리자). 작업이 시작했으면 SYSTEM';
COMMENT ON COLUMN ITV_EXP_PRE_RPT.REG_DT IS '등록일. 넣은 때';
COMMENT ON COLUMN ITV_EXP_PRE_RPT.UPD_ID IS '수정아이디. 마지막으로 고친 사람의 녹스아이디(작업이면 SYSTEM). 처음 넣을 때는 등록아이디와 같다';
COMMENT ON COLUMN ITV_EXP_PRE_RPT.UPD_DT IS '수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다';
COMMENT ON COLUMN ITV_EXP_PRE_RPT.DEL_YN IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다';
-- ID: 'EPR' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(ITV_EXP_SEQ.NEXTVAL, 8, '0')
CREATE INDEX IX_ITV_EXP_PRE_RPT_01 ON ITV_EXP_PRE_RPT (APLCNT_NO);
CREATE INDEX IX_ITV_EXP_PRE_RPT_02 ON ITV_EXP_PRE_RPT (GEN_STAT, NEXT_ATMPT_DT);

-- 경력 사전 리포트 × 첨부파일
CREATE TABLE ITV_EXP_PRE_RPT_ATCH (
  PRE_RPT_ID    VARCHAR2(20 CHAR) NOT NULL,
  ATCH_ID       VARCHAR2(20 CHAR) NOT NULL,
  USE_STAT      VARCHAR2(20 CHAR) NOT NULL,
  FILE_NM       VARCHAR2(255 CHAR) NOT NULL,
  USED_EXTR_RND NUMBER(5),
  REG_ID        VARCHAR2(75 CHAR) NOT NULL,
  REG_DT        TIMESTAMP NOT NULL,
  UPD_ID        VARCHAR2(75 CHAR) NOT NULL,
  UPD_DT        TIMESTAMP NOT NULL,
  DEL_YN        VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  CONSTRAINT PK_ITV_EXP_PRE_RPT_ATCH PRIMARY KEY (PRE_RPT_ID, ATCH_ID),
  CONSTRAINT CK_ITV_EXP_PRE_RPT_ATCH_01 CHECK (DEL_YN IN ('Y', 'N')),
  CONSTRAINT CK_ITV_EXP_PRE_RPT_ATCH_02 CHECK (USE_STAT IN ('USED', 'FAILED', 'LOW', 'DOWNLOAD_FAILED')),
  CONSTRAINT CK_ITV_EXP_PRE_RPT_ATCH_03 CHECK ((USE_STAT = 'USED' AND USED_EXTR_RND IS NOT NULL) OR (USE_STAT <> 'USED' AND USED_EXTR_RND IS NULL))
);
COMMENT ON TABLE ITV_EXP_PRE_RPT_ATCH IS '경력 사전 리포트 첨부파일. 사전 리포트 한 번 × 그때 쓴 첨부파일 하나가 한 줄. 첨부가 달라졌는지 비교하는 데 쓴다';
COMMENT ON COLUMN ITV_EXP_PRE_RPT_ATCH.PRE_RPT_ID IS '사전 리포트 ID. 어느 사전 리포트인가 → ITV_EXP_PRE_RPT.PRE_RPT_ID';
COMMENT ON COLUMN ITV_EXP_PRE_RPT_ATCH.ATCH_ID IS '첨부파일 ID. 어느 첨부파일인가 → ITV_EXP_APLCNT_ATCH.ATCH_ID. 첨부파일은 지움 표시만 하므로 비지 않는다';
COMMENT ON COLUMN ITV_EXP_PRE_RPT_ATCH.USE_STAT IS '쓴 결과. 어떻게 썼나 USED(썼다) · FAILED(추출 실패라 뺌) · LOW(글자 적음이라 뺌) · DOWNLOAD_FAILED(받지 못해 뺌)';
COMMENT ON COLUMN ITV_EXP_PRE_RPT_ATCH.FILE_NM IS '그때의 파일명';
COMMENT ON COLUMN ITV_EXP_PRE_RPT_ATCH.USED_EXTR_RND IS '쓴 추출 회차. 쓰지 못했으면 NULL';
COMMENT ON COLUMN ITV_EXP_PRE_RPT_ATCH.REG_ID IS '등록아이디. 그 사전 리포트의 등록아이디와 같다';
COMMENT ON COLUMN ITV_EXP_PRE_RPT_ATCH.REG_DT IS '등록일. 넣은 때';
COMMENT ON COLUMN ITV_EXP_PRE_RPT_ATCH.UPD_ID IS '수정아이디. 마지막으로 고친 사람의 녹스아이디(작업이면 SYSTEM). 처음 넣을 때는 등록아이디와 같다';
COMMENT ON COLUMN ITV_EXP_PRE_RPT_ATCH.UPD_DT IS '수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다';
COMMENT ON COLUMN ITV_EXP_PRE_RPT_ATCH.DEL_YN IS '삭제 유무. 늘 N(지울 때는 줄을 실제로 지운다)';
-- 참조(제약 없음): ITV_EXP_PRE_RPT_ATCH(PRE_RPT_ID) -> ITV_EXP_PRE_RPT(PRE_RPT_ID)
-- 참조(제약 없음): ITV_EXP_PRE_RPT_ATCH(ATCH_ID) -> ITV_EXP_APLCNT_ATCH(ATCH_ID)
CREATE INDEX IX_ITV_EXP_PRE_RPT_ATCH_01 ON ITV_EXP_PRE_RPT_ATCH (ATCH_ID);

-- 경력 면접 종류별 리포트(2026-12-15)
CREATE TABLE ITV_EXP_TYPE_RPT (
  TYPE_RPT_ID   VARCHAR2(20 CHAR) NOT NULL,
  APLCNT_NO     VARCHAR2(20 CHAR) NOT NULL,
  AGENT_ID      VARCHAR2(20 CHAR) NOT NULL,
  PRE_RPT_ID    VARCHAR2(20 CHAR),
  CUR_YN        VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  GEN_STAT      VARCHAR2(20 CHAR) NOT NULL,
  CRT_CAUSE     VARCHAR2(30 CHAR) NOT NULL,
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
  CONSTRAINT PK_ITV_EXP_TYPE_RPT PRIMARY KEY (TYPE_RPT_ID),
  CONSTRAINT CK_ITV_EXP_TYPE_RPT_01 CHECK (DEL_YN IN ('Y', 'N')),
  CONSTRAINT CK_ITV_EXP_TYPE_RPT_02 CHECK (REGEXP_LIKE(TYPE_RPT_ID, '^EKR[0-9]{16}$')),
  CONSTRAINT CK_ITV_EXP_TYPE_RPT_03 CHECK (GEN_STAT IN ('RUNNING', 'RETRY', 'SUCCEEDED', 'FAILED')),
  CONSTRAINT CK_ITV_EXP_TYPE_RPT_04 CHECK ((GEN_STAT = 'RETRY' AND NEXT_ATMPT_DT IS NOT NULL) OR (GEN_STAT <> 'RETRY' AND NEXT_ATMPT_DT IS NULL)),
  CONSTRAINT CK_ITV_EXP_TYPE_RPT_05 CHECK (CUR_YN = 'N' OR GEN_STAT = 'SUCCEEDED'),
  CONSTRAINT CK_ITV_EXP_TYPE_RPT_06 CHECK (ATMPT_CNT >= 1),
  CONSTRAINT CK_ITV_EXP_TYPE_RPT_07 CHECK (CRT_CAUSE IN ('FIRST', 'ATTACHMENT_CHANGED', 'MANUAL', 'PREVIOUS_INTERVIEW')),
  CONSTRAINT CK_ITV_EXP_TYPE_RPT_08 CHECK (CUR_YN IN ('Y', 'N'))
);
COMMENT ON TABLE ITV_EXP_TYPE_RPT IS '경력 면접 종류별 리포트. 지원자 × 면접 종류의 요약 · 확인할 점을 한 번 만든 것이 한 줄. 면접 전에 만든다(면접 뒤의 AI 리포트와 다른 표다)';
COMMENT ON COLUMN ITV_EXP_TYPE_RPT.TYPE_RPT_ID IS '면접 종류별 리포트 ID. EKR + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리(앞을 0으로 채움). 예 EKR2026121500000001. 시퀀스 ITV_EXP_SEQ';
COMMENT ON COLUMN ITV_EXP_TYPE_RPT.APLCNT_NO IS '지원자ID. 경력 지원자 표와 글자로 잇는다(외래 키 없음)';
COMMENT ON COLUMN ITV_EXP_TYPE_RPT.AGENT_ID IS '에이전트 ID. 면접 종류 → ITV_AGENT_MST.AGENT_ID. 지원자 × 면접 종류마다 따로 만든다';
COMMENT ON COLUMN ITV_EXP_TYPE_RPT.PRE_RPT_ID IS '사전 리포트 ID. 만들 때 쓴 사전 리포트(공통 부분) → ITV_EXP_PRE_RPT.PRE_RPT_ID. 없었거나 실패했으면 NULL';
COMMENT ON COLUMN ITV_EXP_TYPE_RPT.CUR_YN IS '현재 여부. 지금 쓰는 줄인가. 다 만든 줄만 Y 가 될 수 있다. (지원자ID, 에이전트)마다 하나';
COMMENT ON COLUMN ITV_EXP_TYPE_RPT.GEN_STAT IS '생성 상태. RUNNING(만드는 중) · RETRY(다시 시도 기다림) · SUCCEEDED(만들어짐) · FAILED(실패). 요약과 확인할 점이 모두 끝나야 SUCCEEDED';
COMMENT ON COLUMN ITV_EXP_TYPE_RPT.CRT_CAUSE IS '만든 까닭. FIRST(처음) · ATTACHMENT_CHANGED(다시 추출해 첨부파일이 바뀜, 자동) · MANUAL(사람이 다시 만들기를 누름) · PREVIOUS_INTERVIEW(기술면접의 AI 리포트가 끝나 HR면접 것을 다시 만듦, 자동. 2026-12-21)';
COMMENT ON COLUMN ITV_EXP_TYPE_RPT.ATMPT_CNT IS '시도 횟수. 이 한 번 만들기에 시도한 횟수. 시작할 때 1, 다시 시도할 때마다 1씩 는다';
COMMENT ON COLUMN ITV_EXP_TYPE_RPT.LAST_ATMPT_DT IS '마지막 시도 일시. 마지막으로 시도를 시작한 때. 서버의 줄에서 차례를 기다리는 동안에는 맡은 서버가 주기적으로 새로 적는다(2026-12-25)';
COMMENT ON COLUMN ITV_EXP_TYPE_RPT.NEXT_ATMPT_DT IS '다음 시도 일시. 다음에 다시 시도할 때. 다시 시도 기다림(RETRY)일 때만 채운다';
COMMENT ON COLUMN ITV_EXP_TYPE_RPT.FAIL_RSN IS '실패 까닭. 다시 시도 기다림 · 실패면 마지막 오류';
COMMENT ON COLUMN ITV_EXP_TYPE_RPT.SUMM_ITM IS '요약. 화면의 경험기반 행동 · 역량 요약 / 전문지식 · 실무역량 요약. JSON 배열 [{ questionTypeId, questionTypeName, summary, sources[] }]: 질문 유형마다 하나, 질문을 고를 차례대로. 다 만들기 전 · 실패는 NULL(2026-12-15). 2026-12-24 부터 만든 줄은 늘 NULL(요약 칸이 없다)';
COMMENT ON COLUMN ITV_EXP_TYPE_RPT.CHK_PNT IS '면접 중 핵심 검증사항. 화면의 검증해야 할 내용. JSON 배열 [{ questionTypeId, questionTypeName, issue, reason, priority, evidence[{ source, quote }] }]: 우선순위가 높은 것부터(2026-12-24). 그전에 만든 줄은 [{ questionTypeId, questionTypeName, title, content }]. 다 만들기 전 · 실패는 NULL';
COMMENT ON COLUMN ITV_EXP_TYPE_RPT.CARR_SUMM IS '학력 · 경력 요약. 화면의 핵심 이력. JSON 배열 [{ title, summary, evidence[{ source, quote }] }](2026-12-24). 그전에 만든 줄은 그 면접 종류에서 볼 학력 · 경력 요약 JSON { headline, text }. 다 만들기 전 · 실패는 NULL';
COMMENT ON COLUMN ITV_EXP_TYPE_RPT.AI_MODEL_NM IS 'AI 모델 이름. 2026-12-24 부터 만든 줄은 늘 NULL(새 Agent 는 쓴 모델을 돌려주지 않는다). 그전에 만든 줄은 만들 때 쓴 모델';
COMMENT ON COLUMN ITV_EXP_TYPE_RPT.PROMPT_VER IS '지시문 판. 서버가 정한 글자(지금 new-agent-report-v1, 그전 kind-report-v6). Agent 를 부르기 직전에 넣는다. 그 전에 실패했으면 NULL';
COMMENT ON COLUMN ITV_EXP_TYPE_RPT.GEN_DT IS '생성 완료 일시. 다 만든 때. 결과가 나오면 채운다';
COMMENT ON COLUMN ITV_EXP_TYPE_RPT.REG_ID IS '등록아이디. 만들기를 누른 사람의 녹스아이디. 작업이 만들었으면 SYSTEM';
COMMENT ON COLUMN ITV_EXP_TYPE_RPT.REG_DT IS '등록일. 만들기 시작한 때';
COMMENT ON COLUMN ITV_EXP_TYPE_RPT.UPD_ID IS '수정아이디. 마지막으로 고친 사람의 녹스아이디. 처음 넣을 때는 등록아이디와 같다. 다시 시도 · 상태 바꾸기 등 시스템이 고치면 SYSTEM';
COMMENT ON COLUMN ITV_EXP_TYPE_RPT.UPD_DT IS '수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다';
COMMENT ON COLUMN ITV_EXP_TYPE_RPT.DEL_YN IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값)';
-- ID: 'EKR' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(ITV_EXP_SEQ.NEXTVAL, 8, '0'). 시퀀스는 sequences.sql 이 먼저 만든다
-- 참조(제약 없음): ITV_EXP_TYPE_RPT(AGENT_ID) -> ITV_AGENT_MST(AGENT_ID)
-- 참조(제약 없음): ITV_EXP_TYPE_RPT(PRE_RPT_ID) -> ITV_EXP_PRE_RPT(PRE_RPT_ID)
CREATE INDEX IX_ITV_EXP_TYPE_RPT_01 ON ITV_EXP_TYPE_RPT (APLCNT_NO);
CREATE INDEX IX_ITV_EXP_TYPE_RPT_02 ON ITV_EXP_TYPE_RPT (AGENT_ID);
CREATE INDEX IX_ITV_EXP_TYPE_RPT_03 ON ITV_EXP_TYPE_RPT (PRE_RPT_ID);
CREATE INDEX IX_ITV_EXP_TYPE_RPT_04 ON ITV_EXP_TYPE_RPT (GEN_STAT, NEXT_ATMPT_DT);

-- 경력 질문 묶음
CREATE TABLE ITV_EXP_QST_MST (
  QST_SET_ID      VARCHAR2(20 CHAR) NOT NULL,
  APLCNT_NO       VARCHAR2(20 CHAR) NOT NULL,
  AGENT_ID        VARCHAR2(20 CHAR) NOT NULL,
  PERSONA_ID      VARCHAR2(20 CHAR),
  DFLT_QST_SET_ID VARCHAR2(20 CHAR),
  BASE_QST_SET_ID VARCHAR2(20 CHAR),
  PRE_RPT_ID      VARCHAR2(20 CHAR),
  TYPE_RPT_ID     VARCHAR2(20 CHAR),
  CUR_YN          VARCHAR2(1 CHAR) NOT NULL,
  GEN_RSLT        VARCHAR2(20 CHAR) NOT NULL,
  CRT_CAUSE       VARCHAR2(30 CHAR) NOT NULL,
  REGEN_SCOPE     VARCHAR2(20 CHAR) NOT NULL,
  TRGT_QST_CNT    NUMBER(2) NOT NULL,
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
  CONSTRAINT PK_ITV_EXP_QST_MST PRIMARY KEY (QST_SET_ID),
  CONSTRAINT CK_ITV_EXP_QST_MST_01 CHECK (DEL_YN IN ('Y', 'N')),
  CONSTRAINT CK_ITV_EXP_QST_MST_02 CHECK (REGEXP_LIKE(QST_SET_ID, '^EQS[0-9]{16}$')),
  CONSTRAINT CK_ITV_EXP_QST_MST_03 CHECK (REGEN_SCOPE IN ('ALL', 'SELECTED')),
  CONSTRAINT CK_ITV_EXP_QST_MST_04 CHECK ((REGEN_SCOPE = 'ALL' AND BASE_QST_SET_ID IS NULL) OR (REGEN_SCOPE = 'SELECTED' AND BASE_QST_SET_ID IS NOT NULL)),
  CONSTRAINT CK_ITV_EXP_QST_MST_05 CHECK (TRGT_QST_CNT BETWEEN 1 AND 20),
  CONSTRAINT CK_ITV_EXP_QST_MST_06 CHECK (GEN_RSLT IN ('RUNNING', 'RETRY', 'OK', 'SHORT', 'FALLBACK', 'FAILED')),
  CONSTRAINT CK_ITV_EXP_QST_MST_07 CHECK ((GEN_RSLT = 'RETRY' AND NEXT_ATMPT_DT IS NOT NULL) OR (GEN_RSLT <> 'RETRY' AND NEXT_ATMPT_DT IS NULL)),
  CONSTRAINT CK_ITV_EXP_QST_MST_08 CHECK (CUR_YN = 'N' OR GEN_RSLT IN ('OK', 'SHORT', 'FALLBACK')),
  CONSTRAINT CK_ITV_EXP_QST_MST_09 CHECK (ATMPT_CNT >= 1),
  CONSTRAINT CK_ITV_EXP_QST_MST_10 CHECK (CRT_CAUSE IN ('FIRST', 'ATTACHMENT_CHANGED', 'MANUAL', 'PREVIOUS_INTERVIEW')),
  CONSTRAINT CK_ITV_EXP_QST_MST_11 CHECK (CUR_YN IN ('Y', 'N')),
  CONSTRAINT CK_ITV_EXP_QST_MST_12 CHECK (DFLT_QST_SET_ID IS NULL OR PERSONA_ID IS NOT NULL)
);
COMMENT ON TABLE ITV_EXP_QST_MST IS '경력 질문 묶음. 지원자 × 면접 종류의 질문을 한 번 만든 것이 한 줄(기본 묶음 또는 페르소나 묶음). 질문 글은 질문 표에 있다';
COMMENT ON COLUMN ITV_EXP_QST_MST.QST_SET_ID IS '질문 묶음 ID. EQS + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리. 예 EQS2026120500000001. 시퀀스 ITV_QST_SEQ';
COMMENT ON COLUMN ITV_EXP_QST_MST.APLCNT_NO IS '지원자ID. 채용 시스템이 지원 한 건마다 새로 만든다(같은 사람이 다시 지원해도 새 ID. 2026-12-05 사용자)';
COMMENT ON COLUMN ITV_EXP_QST_MST.AGENT_ID IS '에이전트 ID. 어느 에이전트(유형 × 면접 종류)의 질문인가 → ITV_AGENT_MST.AGENT_ID. 면접은 (지원자ID, 에이전트)로 맞춘 일정에서 찾는다';
COMMENT ON COLUMN ITV_EXP_QST_MST.PERSONA_ID IS '페르소나 ID. 만들 때 쓴 페르소나 → ITV_PERSONA_MST.PERSONA_ID. NULL = 페르소나 없이(2026-12-15 부터 기본 묶음은 늘 NULL). 페르소나 묶음은 반드시';
COMMENT ON COLUMN ITV_EXP_QST_MST.DFLT_QST_SET_ID IS '기본 묶음 ID. 페르소나 묶음이 말투를 바꾼 기본 묶음 → ITV_EXP_QST_MST.QST_SET_ID(2026-12-15). 페르소나 묶음만 채운다. NULL = 기본 묶음, 값이 있으면 페르소나 묶음';
COMMENT ON COLUMN ITV_EXP_QST_MST.BASE_QST_SET_ID IS '바탕 묶음 ID. 고른 질문만 다시 만들 때 바탕 묶음 → ITV_EXP_QST_MST.QST_SET_ID. ALL 이면 NULL';
COMMENT ON COLUMN ITV_EXP_QST_MST.PRE_RPT_ID IS '사전 리포트 ID. 만들 때 쓴 사전 리포트 → ITV_EXP_PRE_RPT.PRE_RPT_ID. 리포트가 실패했으면 NULL. 다 만들 때 적는다(만드는 중 · 실패한 묶음은 NULL). 페르소나 묶음은 기본 묶음의 값';
COMMENT ON COLUMN ITV_EXP_QST_MST.TYPE_RPT_ID IS '면접 종류별 리포트 ID. 만들 때 쓴 면접 종류별 리포트 → ITV_EXP_TYPE_RPT.TYPE_RPT_ID. 없었거나 실패했으면 NULL(확인할 점 없이 만든 질문. 2026-12-15). 다 만들 때 적는다(만드는 중 · 실패한 묶음은 NULL). 페르소나 묶음은 기본 묶음의 값';
COMMENT ON COLUMN ITV_EXP_QST_MST.CUR_YN IS '현재 여부. 지금 쓰는 줄이면 Y. 다 만든 줄만 Y 가 된다. 페르소나 묶음은 다 만들어도 그사이 기본 묶음이 바뀌었으면 N';
COMMENT ON COLUMN ITV_EXP_QST_MST.GEN_RSLT IS '생성 결과. 상태 · 결과 RUNNING · RETRY · OK(정상) · SHORT(개수 부족) · FALLBACK(대체 질문) · FAILED';
COMMENT ON COLUMN ITV_EXP_QST_MST.CRT_CAUSE IS '만든 까닭. FIRST(처음) · ATTACHMENT_CHANGED(다시 추출해 첨부파일이 바뀜, 자동) · MANUAL(사람이 다시 만들기를 누름) · PREVIOUS_INTERVIEW(기술면접의 AI 리포트가 끝나 HR면접 것을 다시 만듦, 자동. 2026-12-21)';
COMMENT ON COLUMN ITV_EXP_QST_MST.REGEN_SCOPE IS '만든 범위. ALL(전체) · SELECTED(고른 질문만)';
COMMENT ON COLUMN ITV_EXP_QST_MST.TRGT_QST_CNT IS '목표 질문 수. 1~20(2026-12-29 앞에는 10까지). 질문 준비의 최대 질문 수를 옮겨 적는다';
COMMENT ON COLUMN ITV_EXP_QST_MST.ATMPT_CNT IS '시도 횟수. 이 한 번 만들기에 시도한 횟수. 시작할 때 1, 다시 시도할 때마다 1씩 는다. 최대는 서버 설정(임시 3번)';
COMMENT ON COLUMN ITV_EXP_QST_MST.LAST_ATMPT_DT IS '마지막 시도 일시. 마지막으로 시도를 시작한 때. 서버의 줄에서 차례를 기다리는 동안에는 맡은 서버가 주기적으로 새로 적는다(2026-12-25)';
COMMENT ON COLUMN ITV_EXP_QST_MST.NEXT_ATMPT_DT IS '다음 시도 일시. 다음에 다시 시도할 때. RETRY 일 때만';
COMMENT ON COLUMN ITV_EXP_QST_MST.FAIL_RSN IS '실패 까닭. 다시 시도 기다림 · 실패는 마지막 오류. 다 만든 줄에도 개수 부족(SHORT) · 대체 질문(FALLBACK)의 까닭, 기본 질문이 그사이 바뀌어 쓰지 않는 페르소나 묶음의 까닭을 적는다. 그 밖에는 NULL';
COMMENT ON COLUMN ITV_EXP_QST_MST.AI_MODEL_NM IS 'AI 모델 이름. 만들 때 쓴 모델. 다 만든 줄만 채운다(만드는 중 · 실패는 NULL)';
COMMENT ON COLUMN ITV_EXP_QST_MST.PROMPT_VER IS '지시문 판. 새 Agent 가 만든 묶음은 기본 · 페르소나 묶음 모두 new-agent-questions-v1(서버가 정한 글자. 2026-12-24 앞의 줄은 questions-v4 · restyle-v1). 다 만든 줄만 채운다(만드는 중 · 실패는 NULL)';
COMMENT ON COLUMN ITV_EXP_QST_MST.GEN_DT IS '생성 완료 일시. 다 만든 때';
COMMENT ON COLUMN ITV_EXP_QST_MST.REG_ID IS '등록아이디. 만들기를 시작한 사람의 녹스아이디(불러오기 · 다시 추출 · 다시 만들기를 누른 관리자). 작업이 시작했으면 SYSTEM. 페르소나 묶음은 늘 SYSTEM';
COMMENT ON COLUMN ITV_EXP_QST_MST.REG_DT IS '등록일. 넣은 때';
COMMENT ON COLUMN ITV_EXP_QST_MST.UPD_ID IS '수정아이디. 마지막으로 고친 사람의 녹스아이디(작업이면 SYSTEM). 처음 넣을 때는 등록아이디와 같다';
COMMENT ON COLUMN ITV_EXP_QST_MST.UPD_DT IS '수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다';
COMMENT ON COLUMN ITV_EXP_QST_MST.DEL_YN IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다';
-- ID: 'EQS' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(ITV_QST_SEQ.NEXTVAL, 8, '0')
-- 참조(제약 없음): ITV_EXP_QST_MST(AGENT_ID) -> ITV_AGENT_MST(AGENT_ID)
-- 참조(제약 없음): ITV_EXP_QST_MST(PERSONA_ID) -> ITV_PERSONA_MST(PERSONA_ID)
-- 참조(제약 없음): ITV_EXP_QST_MST(PRE_RPT_ID) -> ITV_EXP_PRE_RPT(PRE_RPT_ID)
-- 참조(제약 없음): ITV_EXP_QST_MST(TYPE_RPT_ID) -> ITV_EXP_TYPE_RPT(TYPE_RPT_ID)
-- 참조(제약 없음): ITV_EXP_QST_MST(BASE_QST_SET_ID) -> ITV_EXP_QST_MST(QST_SET_ID)
-- 참조(제약 없음): ITV_EXP_QST_MST(DFLT_QST_SET_ID) -> ITV_EXP_QST_MST(QST_SET_ID)
CREATE INDEX IX_ITV_EXP_QST_MST_01 ON ITV_EXP_QST_MST (APLCNT_NO, AGENT_ID);
CREATE INDEX IX_ITV_EXP_QST_MST_02 ON ITV_EXP_QST_MST (AGENT_ID);
CREATE INDEX IX_ITV_EXP_QST_MST_03 ON ITV_EXP_QST_MST (GEN_RSLT, NEXT_ATMPT_DT);
CREATE INDEX IX_ITV_EXP_QST_MST_04 ON ITV_EXP_QST_MST (PRE_RPT_ID);
CREATE INDEX IX_ITV_EXP_QST_MST_05 ON ITV_EXP_QST_MST (TYPE_RPT_ID);
CREATE INDEX IX_ITV_EXP_QST_MST_06 ON ITV_EXP_QST_MST (BASE_QST_SET_ID);
CREATE INDEX IX_ITV_EXP_QST_MST_07 ON ITV_EXP_QST_MST (PERSONA_ID);
CREATE INDEX IX_ITV_EXP_QST_MST_08 ON ITV_EXP_QST_MST (DFLT_QST_SET_ID);

-- 경력 면접 질문
CREATE TABLE ITV_EXP_QST_DTL (
  QST_ID           VARCHAR2(20 CHAR) NOT NULL,
  QST_SET_ID       VARCHAR2(20 CHAR) NOT NULL,
  PRNT_QST_ID      VARCHAR2(20 CHAR),
  QST_TYPE_ID      VARCHAR2(20 CHAR),
  DFLT_QST_ID      VARCHAR2(20 CHAR),
  COPY_FROM_QST_ID VARCHAR2(20 CHAR),
  FLBK_YN          VARCHAR2(1 CHAR) NOT NULL,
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
  CONSTRAINT PK_ITV_EXP_QST_DTL PRIMARY KEY (QST_ID),
  CONSTRAINT CK_ITV_EXP_QST_DTL_01 CHECK (DEL_YN IN ('Y', 'N')),
  CONSTRAINT CK_ITV_EXP_QST_DTL_02 CHECK (REGEXP_LIKE(QST_ID, '^EQI[0-9]{16}$')),
  CONSTRAINT CK_ITV_EXP_QST_DTL_03 CHECK (FLBK_YN IN ('Y', 'N')),
  CONSTRAINT CK_ITV_EXP_QST_DTL_04 CHECK (SEQ >= 1),
  CONSTRAINT CK_ITV_EXP_QST_DTL_05 CHECK (PRNT_QST_ID IS NULL OR PRNT_QST_ID <> QST_ID),
  CONSTRAINT CK_ITV_EXP_QST_DTL_06 CHECK (FIRST_QST_SCORE IS NULL OR (FIRST_QST_SCORE BETWEEN 0 AND 100)),
  CONSTRAINT CK_ITV_EXP_QST_DTL_07 CHECK (DFLT_QST_ID IS NULL OR DFLT_QST_ID <> QST_ID),
  CONSTRAINT CK_ITV_EXP_QST_DTL_08 CHECK (PRNT_QST_ID IS NULL OR (QST_TYPE_ID IS NULL AND QST_TYPE_NM IS NULL AND QST_TYPE_PRIO IS NULL AND FLBK_YN = 'N' AND FIRST_QST_SCORE IS NULL AND EXPT_ANS_TYPE IS NULL AND EVAL_GUIDE IS NULL AND RATNL IS NULL)),
);
COMMENT ON TABLE ITV_EXP_QST_DTL IS '경력 면접 질문. 묶음 안의 질문 하나 또는 예상 꼬리 질문 하나가 한 줄. 면접 전에 만든 것이다(면접 중 추천은 꼬리 질문 추천 표)';
COMMENT ON COLUMN ITV_EXP_QST_DTL.QST_ID IS '질문 ID. EQI + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리. 예 EQI2026120500000001. 시퀀스 ITV_QST_SEQ';
COMMENT ON COLUMN ITV_EXP_QST_DTL.QST_SET_ID IS '질문 묶음 ID. 어느 묶음의 질문인가 → ITV_EXP_QST_MST.QST_SET_ID';
COMMENT ON COLUMN ITV_EXP_QST_DTL.PRNT_QST_ID IS '위 질문 ID. 예상 꼬리 질문이면 위 질문 → ITV_EXP_QST_DTL.QST_ID. 준비된 질문은 NULL. 꼬리 질문이면 질문 유형 · 우선순위 · 대체 질문 · 첫 질문 지수 · 예상 답변 유형 · 평가 가이드 · 선정 근거는 비어 있다(CK_ITV_EXP_QST_DTL_08. 2026-12-15)';
COMMENT ON COLUMN ITV_EXP_QST_DTL.QST_TYPE_ID IS '질문 유형 ID. 어느 질문 유형으로 만들었나 → ITV_QST_TYPE.QST_TYPE_ID. 예상 꼬리 질문 · 질문 유형 없이 만든 질문은 NULL';
COMMENT ON COLUMN ITV_EXP_QST_DTL.DFLT_QST_ID IS '기본 질문 ID. 페르소나 묶음의 줄이면 짝인 기본 묶음의 줄 → ITV_EXP_QST_DTL.QST_ID(2026-12-15). 순서 · 유형 · 확인할 점은 그 줄과 같고 글만 다르다. 그 밖에는 NULL';
COMMENT ON COLUMN ITV_EXP_QST_DTL.COPY_FROM_QST_ID IS '옮겨 적은 원래 질문 ID. 고른 질문만 다시 만들 때 바탕 묶음에서 옮겨 적은 줄 → ITV_EXP_QST_DTL.QST_ID';
COMMENT ON COLUMN ITV_EXP_QST_DTL.FLBK_YN IS '대체 질문 여부. 대체 질문인가';
COMMENT ON COLUMN ITV_EXP_QST_DTL.SEQ IS '순번. 준비된 질문은 묶음 안, 예상 꼬리 질문은 위 질문 안에서 1부터';
COMMENT ON COLUMN ITV_EXP_QST_DTL.QST_TYPE_NM IS '질문 유형 이름. 만든 때의 질문 유형 이름';
COMMENT ON COLUMN ITV_EXP_QST_DTL.QST_TYPE_PRIO IS '질문 유형 우선순위. 만든 때의 질문 유형 우선순위';
COMMENT ON COLUMN ITV_EXP_QST_DTL.QST_TXT IS '질문 글';
COMMENT ON COLUMN ITV_EXP_QST_DTL.FIRST_QST_SCORE IS '첫 질문 지수. 0 ~ 100. 면접의 첫 질문으로 얼마나 알맞은가(AI가 매김). 확인할 점에서 만든 준비된 질문만, 그 밖에는 NULL(2026-12-15. 신입과 같다)';
COMMENT ON COLUMN ITV_EXP_QST_DTL.EXPT_ANS_TYPE IS '예상 답변 유형. AI가 쓴 줄들을 줄바꿈으로 잇는다(0 ~ 4줄). 확인할 점에서 만든 준비된 질문만(2026-12-15)';
COMMENT ON COLUMN ITV_EXP_QST_DTL.EVAL_GUIDE IS '평가 가이드. 답을 볼 기준. 새 Agent 가 만든 질문은 한 문단(2026-12-24), 앞의 방식은 줄바꿈으로 이은 0 ~ 4줄. 준비된 질문만';
COMMENT ON COLUMN ITV_EXP_QST_DTL.RATNL IS '선정 근거. AI가 이 질문을 고른 까닭(새 Agent 의 rationale. 2026-12-24. 신입과 같다). 준비된 질문만(옮겨 적은 줄 · 페르소나 줄은 원래 줄의 값), 예상 꼬리 질문과 앞의 방식으로 만든 질문은 NULL';
COMMENT ON COLUMN ITV_EXP_QST_DTL.REG_ID IS '등록아이디. 그 묶음의 등록아이디와 같다(페르소나 묶음의 줄은 SYSTEM)';
COMMENT ON COLUMN ITV_EXP_QST_DTL.REG_DT IS '등록일. 넣은 때';
COMMENT ON COLUMN ITV_EXP_QST_DTL.UPD_ID IS '수정아이디. 마지막으로 고친 사람의 녹스아이디(작업이면 SYSTEM). 처음 넣을 때는 등록아이디와 같다';
COMMENT ON COLUMN ITV_EXP_QST_DTL.UPD_DT IS '수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다';
COMMENT ON COLUMN ITV_EXP_QST_DTL.DEL_YN IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다';
-- ID: 'EQI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(ITV_QST_SEQ.NEXTVAL, 8, '0')
-- 참조(제약 없음): ITV_EXP_QST_DTL(QST_SET_ID) -> ITV_EXP_QST_MST(QST_SET_ID)
-- 참조(제약 없음): ITV_EXP_QST_DTL(PRNT_QST_ID) -> ITV_EXP_QST_DTL(QST_ID)
-- 참조(제약 없음): ITV_EXP_QST_DTL(COPY_FROM_QST_ID) -> ITV_EXP_QST_DTL(QST_ID)
-- 참조(제약 없음): ITV_EXP_QST_DTL(QST_TYPE_ID) -> ITV_QST_TYPE(QST_TYPE_ID)
-- 참조(제약 없음): ITV_EXP_QST_DTL(DFLT_QST_ID) -> ITV_EXP_QST_DTL(QST_ID)
CREATE INDEX IX_ITV_EXP_QST_DTL_01 ON ITV_EXP_QST_DTL (QST_SET_ID, PRNT_QST_ID, SEQ);
CREATE INDEX IX_ITV_EXP_QST_DTL_02 ON ITV_EXP_QST_DTL (PRNT_QST_ID);
CREATE INDEX IX_ITV_EXP_QST_DTL_03 ON ITV_EXP_QST_DTL (COPY_FROM_QST_ID);
CREATE INDEX IX_ITV_EXP_QST_DTL_04 ON ITV_EXP_QST_DTL (QST_TYPE_ID);
CREATE INDEX IX_ITV_EXP_QST_DTL_05 ON ITV_EXP_QST_DTL (DFLT_QST_ID);

-- 경력 면접 방
CREATE TABLE ITV_EXP_INTV_SESS (
  INTV_SESS_ID      VARCHAR2(20 CHAR) NOT NULL,
  INTV_ID           VARCHAR2(20 CHAR) NOT NULL,
  SESS_STAT         VARCHAR2(20 CHAR) NOT NULL,
  MAIN_INTVR_ID     VARCHAR2(75 CHAR),
  STT_MODEL_NM      VARCHAR2(100 CHAR),
  STRT_DT           TIMESTAMP,
  STRT_ID           VARCHAR2(75 CHAR),
  END_DT            TIMESTAMP,
  END_ID            VARCHAR2(75 CHAR),
  REG_ID            VARCHAR2(75 CHAR) NOT NULL,
  REG_DT            TIMESTAMP NOT NULL,
  UPD_ID            VARCHAR2(75 CHAR) NOT NULL,
  UPD_DT            TIMESTAMP NOT NULL,
  DEL_YN            VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  CONSTRAINT PK_ITV_EXP_INTV_SESS PRIMARY KEY (INTV_SESS_ID),
  CONSTRAINT CK_ITV_EXP_INTV_SESS_01 CHECK (DEL_YN IN ('Y', 'N')),
  CONSTRAINT CK_ITV_EXP_INTV_SESS_02 CHECK (REGEXP_LIKE(INTV_SESS_ID, '^ERM[0-9]{16}$')),
  CONSTRAINT CK_ITV_EXP_INTV_SESS_03 CHECK (SESS_STAT IN ('CREATED', 'LIVE', 'ENDED')),
  CONSTRAINT CK_ITV_EXP_INTV_SESS_04 CHECK (STRT_DT IS NOT NULL OR SESS_STAT = 'CREATED'),
  CONSTRAINT CK_ITV_EXP_INTV_SESS_05 CHECK (END_DT IS NOT NULL OR SESS_STAT <> 'ENDED')
);
COMMENT ON TABLE ITV_EXP_INTV_SESS IS '경력 면접 방. 면접 한 번의 방이 한 줄(면접 하나에 방 하나). 면접위원이 방을 열 때 생긴다';
COMMENT ON COLUMN ITV_EXP_INTV_SESS.INTV_SESS_ID IS '면접 방 ID. ERM + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리. 예 ERM2026120500000001. 시퀀스 ITV_EXP_SEQ';
COMMENT ON COLUMN ITV_EXP_INTV_SESS.INTV_ID IS '면접 키. 어느 면접의 방인가 → ITV_EXP_INTV_SCHD.INTV_ID(1 : 0..1)';
COMMENT ON COLUMN ITV_EXP_INTV_SESS.SESS_STAT IS '방 상태. CREATED(열었지만 시작 전) · LIVE(진행 중) · ENDED(끝남)';
COMMENT ON COLUMN ITV_EXP_INTV_SESS.MAIN_INTVR_ID IS '메인 면접위원 녹스아이디. 마이크를 맡은 면접위원(메인 면접위원)의 녹스아이디. 면접 AI를 쓰지 않거나 정하기 전이면 NULL';
COMMENT ON COLUMN ITV_EXP_INTV_SESS.STT_MODEL_NM IS '음성 인식 모델 이름. 면접 뒤 다시 받아 적은(POST) 모델. Agent 가 보내지 않으면 unknown. NULL = 아직 다시 받아 적지 않음(값이 있으면 늦게 온 실시간 받아 적기는 받지 않는다)';
COMMENT ON COLUMN ITV_EXP_INTV_SESS.STRT_DT IS '시작 일시. 시작한 때';
COMMENT ON COLUMN ITV_EXP_INTV_SESS.STRT_ID IS '시작자 녹스아이디. 시작을 누른 면접위원의 녹스아이디';
COMMENT ON COLUMN ITV_EXP_INTV_SESS.END_DT IS '종료 일시. 끝낸 때';
COMMENT ON COLUMN ITV_EXP_INTV_SESS.END_ID IS '종료자 녹스아이디. 끝내기를 누른 면접위원의 녹스아이디';
COMMENT ON COLUMN ITV_EXP_INTV_SESS.REG_ID IS '등록아이디. 방을 연 면접위원의 녹스아이디';
COMMENT ON COLUMN ITV_EXP_INTV_SESS.REG_DT IS '등록일. 넣은 때';
COMMENT ON COLUMN ITV_EXP_INTV_SESS.UPD_ID IS '수정아이디. 마지막으로 고친 사람의 녹스아이디(작업이면 SYSTEM). 처음 넣을 때는 등록아이디와 같다';
COMMENT ON COLUMN ITV_EXP_INTV_SESS.UPD_DT IS '수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다';
COMMENT ON COLUMN ITV_EXP_INTV_SESS.DEL_YN IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다';
-- ID: 'ERM' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(ITV_EXP_SEQ.NEXTVAL, 8, '0')
-- 참조(제약 없음): ITV_EXP_INTV_SESS(INTV_ID) -> ITV_EXP_INTV_SCHD(INTV_ID)
CREATE INDEX IX_ITV_EXP_INTV_SESS_01 ON ITV_EXP_INTV_SESS (INTV_ID);

-- 경력 받아 적은 말
CREATE TABLE ITV_EXP_INTV_UTTR (
  UTTR_ID      VARCHAR2(20 CHAR) NOT NULL,
  INTV_SESS_ID VARCHAR2(20 CHAR) NOT NULL,
  QST_ID       VARCHAR2(20 CHAR),
  TRNSCR_SRC   VARCHAR2(10 CHAR) DEFAULT 'LIVE' NOT NULL,
  SEQ          NUMBER(10) NOT NULL,
  SPKR         VARCHAR2(20 CHAR) NOT NULL,
  SPKR_MTHD    VARCHAR2(20 CHAR),
  RAW_TXT      VARCHAR2(1000 CHAR),
  RFN_TXT      VARCHAR2(1000 CHAR),
  STRT_OFST_MS NUMBER(10),
  END_OFST_MS  NUMBER(10),
  REG_ID       VARCHAR2(75 CHAR) NOT NULL,
  REG_DT       TIMESTAMP NOT NULL,
  UPD_ID       VARCHAR2(75 CHAR) NOT NULL,
  UPD_DT       TIMESTAMP NOT NULL,
  DEL_YN       VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  CONSTRAINT PK_ITV_EXP_INTV_UTTR PRIMARY KEY (UTTR_ID),
  CONSTRAINT CK_ITV_EXP_INTV_UTTR_01 CHECK (DEL_YN IN ('Y', 'N')),
  CONSTRAINT CK_ITV_EXP_INTV_UTTR_02 CHECK (REGEXP_LIKE(UTTR_ID, '^EUT[0-9]{16}$')),
  CONSTRAINT CK_ITV_EXP_INTV_UTTR_03 CHECK (TRNSCR_SRC IN ('LIVE', 'POST')),
  CONSTRAINT CK_ITV_EXP_INTV_UTTR_04 CHECK (SPKR IN ('INTERVIEWER', 'CANDIDATE', 'UNKNOWN')),
  CONSTRAINT CK_ITV_EXP_INTV_UTTR_05 CHECK (SPKR_MTHD IS NULL OR SPKR_MTHD IN ('MANUAL', 'QUESTION_MATCH', 'RULE', 'LLM', 'CHANNEL'))
);
COMMENT ON TABLE ITV_EXP_INTV_UTTR IS '경력 받아 적은 말. 방에서 받아 적은 말 한 토막이 한 줄. 실시간(LIVE)과 면접 뒤 다시 받아 적은 것(POST)이 따로 있다';
COMMENT ON COLUMN ITV_EXP_INTV_UTTR.UTTR_ID IS '받아 적은 말 ID. EUT + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리. 예 EUT2026120500000001. 시퀀스 ITV_EXP_SEQ';
COMMENT ON COLUMN ITV_EXP_INTV_UTTR.INTV_SESS_ID IS '면접 방 ID. 어느 방의 말인가 → ITV_EXP_INTV_SESS.INTV_SESS_ID';
COMMENT ON COLUMN ITV_EXP_INTV_UTTR.QST_ID IS '질문 ID. 어느 질문에 대한 말인가 → ITV_EXP_QST_DTL.QST_ID. 모르면 NULL';
COMMENT ON COLUMN ITV_EXP_INTV_UTTR.TRNSCR_SRC IS '받아 적기 출처. LIVE(면접 중 실시간) · POST(면접 뒤 전체 음성을 다시 받아 적음). POST 는 받을 때마다 앞의 줄을 실제로 지우고 새로 넣는다';
COMMENT ON COLUMN ITV_EXP_INTV_UTTR.SEQ IS '순번. 방 · 출처 안의 순번(1부터)';
COMMENT ON COLUMN ITV_EXP_INTV_UTTR.SPKR IS '말한 사람. INTERVIEWER(면접위원) · CANDIDATE(지원자) · UNKNOWN(미확인)';
COMMENT ON COLUMN ITV_EXP_INTV_UTTR.SPKR_MTHD IS '말한 사람 판정 방법. 말한 사람을 어떻게 알아냈나 MANUAL · QUESTION_MATCH · RULE · LLM · CHANNEL';
COMMENT ON COLUMN ITV_EXP_INTV_UTTR.RAW_TXT IS '받아 적은 글. 받아 적은 그대로(비어 있으면 다듬은 글). 둘 다 빈 말은 넣지 않는다. 1000자를 넘는 부분은 서버가 자른다';
COMMENT ON COLUMN ITV_EXP_INTV_UTTR.RFN_TXT IS '다듬은 글. 다듬기 전이면 NULL';
COMMENT ON COLUMN ITV_EXP_INTV_UTTR.STRT_OFST_MS IS '말 시작 시점. 방을 시작한 때부터 말이 시작된 때까지(1/1000초)';
COMMENT ON COLUMN ITV_EXP_INTV_UTTR.END_OFST_MS IS '말 끝 시점. 방을 시작한 때부터 말이 끝난 때까지(1/1000초)';
COMMENT ON COLUMN ITV_EXP_INTV_UTTR.REG_ID IS '등록아이디. 늘 SYSTEM(Agent 가 보낸 것을 서버가 넣는다)';
COMMENT ON COLUMN ITV_EXP_INTV_UTTR.REG_DT IS '등록일. 넣은 때';
COMMENT ON COLUMN ITV_EXP_INTV_UTTR.UPD_ID IS '수정아이디. 마지막으로 고친 사람의 녹스아이디(작업이면 SYSTEM). 처음 넣을 때는 등록아이디와 같다';
COMMENT ON COLUMN ITV_EXP_INTV_UTTR.UPD_DT IS '수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다';
COMMENT ON COLUMN ITV_EXP_INTV_UTTR.DEL_YN IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다';
-- ID: 'EUT' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(ITV_EXP_SEQ.NEXTVAL, 8, '0')
-- 참조(제약 없음): ITV_EXP_INTV_UTTR(INTV_SESS_ID) -> ITV_EXP_INTV_SESS(INTV_SESS_ID)
-- 참조(제약 없음): ITV_EXP_INTV_UTTR(QST_ID) -> ITV_EXP_QST_DTL(QST_ID)
CREATE INDEX IX_ITV_EXP_INTV_UTTR_01 ON ITV_EXP_INTV_UTTR (INTV_SESS_ID, TRNSCR_SRC, SEQ);
CREATE INDEX IX_ITV_EXP_INTV_UTTR_02 ON ITV_EXP_INTV_UTTR (QST_ID);

-- 경력 실시간 꼬리 질문 추천
CREATE TABLE ITV_EXP_FLW_RCMD (
  RCMD_ID        VARCHAR2(20 CHAR) NOT NULL,
  INTV_SESS_ID   VARCHAR2(20 CHAR) NOT NULL,
  UTTR_ID        VARCHAR2(20 CHAR),
  QST_ID         VARCHAR2(20 CHAR),
  PREP_QST_ID    VARCHAR2(20 CHAR),
  ORGN_TYPE      VARCHAR2(20 CHAR) NOT NULL,
  AGENT_RCMD_KEY VARCHAR2(50 CHAR),
  RCMD_TXT       VARCHAR2(1000 CHAR) NOT NULL,
  RATNL          VARCHAR2(500 CHAR),
  AI_MODEL_NM    VARCHAR2(100 CHAR),
  PROMPT_VER     VARCHAR2(30 CHAR),
  REG_ID         VARCHAR2(75 CHAR) NOT NULL,
  REG_DT         TIMESTAMP NOT NULL,
  UPD_ID         VARCHAR2(75 CHAR) NOT NULL,
  UPD_DT         TIMESTAMP NOT NULL,
  DEL_YN         VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  CONSTRAINT PK_ITV_EXP_FLW_RCMD PRIMARY KEY (RCMD_ID),
  CONSTRAINT CK_ITV_EXP_FLW_RCMD_01 CHECK (DEL_YN IN ('Y', 'N')),
  CONSTRAINT CK_ITV_EXP_FLW_RCMD_02 CHECK (REGEXP_LIKE(RCMD_ID, '^EFR[0-9]{16}$')),
  CONSTRAINT CK_ITV_EXP_FLW_RCMD_03 CHECK (ORGN_TYPE IN ('PREPARED', 'ANSWER')),
  CONSTRAINT CK_ITV_EXP_FLW_RCMD_04 CHECK ((ORGN_TYPE = 'PREPARED' AND PREP_QST_ID IS NOT NULL) OR (ORGN_TYPE = 'ANSWER' AND PREP_QST_ID IS NULL))
);
COMMENT ON TABLE ITV_EXP_FLW_RCMD IS '경력 꼬리 질문 추천. 면접 중에 AI가 추천한 꼬리 질문 하나가 한 줄';
COMMENT ON COLUMN ITV_EXP_FLW_RCMD.RCMD_ID IS '추천 ID. EFR + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리. 예 EFR2026120500000001. 시퀀스 ITV_EXP_SEQ';
COMMENT ON COLUMN ITV_EXP_FLW_RCMD.INTV_SESS_ID IS '면접 방 ID. 어느 방의 추천인가 → ITV_EXP_INTV_SESS.INTV_SESS_ID';
COMMENT ON COLUMN ITV_EXP_FLW_RCMD.UTTR_ID IS '받아 적은 말 ID. 보고 만든 말 → ITV_EXP_INTV_UTTR.UTTR_ID';
COMMENT ON COLUMN ITV_EXP_FLW_RCMD.QST_ID IS '질문 ID. 이어 묻는 질문 → ITV_EXP_QST_DTL.QST_ID. 모르면 NULL';
COMMENT ON COLUMN ITV_EXP_FLW_RCMD.PREP_QST_ID IS '추천한 예상 꼬리 질문. ITV_EXP_QST_DTL.QST_ID 를 가리킨다. 출처가 PREPARED 일 때만';
COMMENT ON COLUMN ITV_EXP_FLW_RCMD.ORGN_TYPE IS '출처. PREPARED(예상 꼬리 질문을 추천) · ANSWER(답변에서 새로 만듦)';
COMMENT ON COLUMN ITV_EXP_FLW_RCMD.AGENT_RCMD_KEY IS 'Agent 추천 번호. Agent 가 실시간 이벤트에 붙인 번호(예 f-3-1-0). 같은 추천을 다시 보내도 한 번만 넣는 데 쓴다';
COMMENT ON COLUMN ITV_EXP_FLW_RCMD.RCMD_TXT IS '추천한 질문 글';
COMMENT ON COLUMN ITV_EXP_FLW_RCMD.RATNL IS '추천한 까닭';
COMMENT ON COLUMN ITV_EXP_FLW_RCMD.AI_MODEL_NM IS 'AI 모델 이름. 추천을 만든 AI 모델 이름(Agent 가 저장 요청에 보낸 model. 12/14 설계 공통 규칙 B4, 2026-12-15)';
COMMENT ON COLUMN ITV_EXP_FLW_RCMD.PROMPT_VER IS '지시문 판. 추천을 만든 지시문 판(서버 글자 follow-up-v1. 2026-12-15). 미리 만든 추천(PREPARED)은 비운다';
COMMENT ON COLUMN ITV_EXP_FLW_RCMD.REG_ID IS '등록아이디. 늘 SYSTEM(Agent 가 보낸 것을 서버가 넣는다)';
COMMENT ON COLUMN ITV_EXP_FLW_RCMD.REG_DT IS '등록일. 넣은 때';
COMMENT ON COLUMN ITV_EXP_FLW_RCMD.UPD_ID IS '수정아이디. 마지막으로 고친 사람의 녹스아이디(작업이면 SYSTEM). 처음 넣을 때는 등록아이디와 같다';
COMMENT ON COLUMN ITV_EXP_FLW_RCMD.UPD_DT IS '수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다';
COMMENT ON COLUMN ITV_EXP_FLW_RCMD.DEL_YN IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다';
-- ID: 'EFR' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(ITV_EXP_SEQ.NEXTVAL, 8, '0')
-- 참조(제약 없음): ITV_EXP_FLW_RCMD(INTV_SESS_ID) -> ITV_EXP_INTV_SESS(INTV_SESS_ID)
-- 참조(제약 없음): ITV_EXP_FLW_RCMD(UTTR_ID) -> ITV_EXP_INTV_UTTR(UTTR_ID)
-- 참조(제약 없음): ITV_EXP_FLW_RCMD(QST_ID) -> ITV_EXP_QST_DTL(QST_ID)
-- 참조(제약 없음): ITV_EXP_FLW_RCMD(PREP_QST_ID) -> ITV_EXP_QST_DTL(QST_ID)
CREATE INDEX IX_ITV_EXP_FLW_RCMD_01 ON ITV_EXP_FLW_RCMD (INTV_SESS_ID, AGENT_RCMD_KEY);
CREATE INDEX IX_ITV_EXP_FLW_RCMD_02 ON ITV_EXP_FLW_RCMD (UTTR_ID);
CREATE INDEX IX_ITV_EXP_FLW_RCMD_03 ON ITV_EXP_FLW_RCMD (QST_ID);
CREATE INDEX IX_ITV_EXP_FLW_RCMD_04 ON ITV_EXP_FLW_RCMD (PREP_QST_ID);

-- 경력 꼬리 질문 채택
CREATE TABLE ITV_EXP_FLW_ADPT (
  RCMD_ID   VARCHAR2(20 CHAR) NOT NULL,
  USR_ID    VARCHAR2(75 CHAR) NOT NULL,
  ADPT_MTHD VARCHAR2(20 CHAR) NOT NULL,
  REG_ID    VARCHAR2(75 CHAR) NOT NULL,
  REG_DT    TIMESTAMP NOT NULL,
  UPD_ID    VARCHAR2(75 CHAR) NOT NULL,
  UPD_DT    TIMESTAMP NOT NULL,
  DEL_YN    VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  CONSTRAINT PK_ITV_EXP_FLW_ADPT PRIMARY KEY (RCMD_ID, USR_ID),
  CONSTRAINT CK_ITV_EXP_FLW_ADPT_01 CHECK (DEL_YN IN ('Y', 'N')),
  CONSTRAINT CK_ITV_EXP_FLW_ADPT_02 CHECK (ADPT_MTHD IN ('CLICK', 'SPOKEN'))
);
COMMENT ON TABLE ITV_EXP_FLW_ADPT IS '경력 꼬리 질문 채택. 면접위원 한 명이 추천 하나를 채택한 것이 한 줄';
COMMENT ON COLUMN ITV_EXP_FLW_ADPT.RCMD_ID IS '추천 ID. 어느 추천인가 → ITV_EXP_FLW_RCMD.RCMD_ID';
COMMENT ON COLUMN ITV_EXP_FLW_ADPT.USR_ID IS '채택한 면접위원의 녹스아이디';
COMMENT ON COLUMN ITV_EXP_FLW_ADPT.ADPT_MTHD IS '채택 방법. CLICK(눌러서) · SPOKEN(말로 물어 저절로)';
COMMENT ON COLUMN ITV_EXP_FLW_ADPT.REG_ID IS '등록아이디. 채택한 면접위원의 녹스아이디';
COMMENT ON COLUMN ITV_EXP_FLW_ADPT.REG_DT IS '등록일. 넣은 때';
COMMENT ON COLUMN ITV_EXP_FLW_ADPT.UPD_ID IS '수정아이디. 마지막으로 고친 사람의 녹스아이디(작업이면 SYSTEM). 처음 넣을 때는 등록아이디와 같다';
COMMENT ON COLUMN ITV_EXP_FLW_ADPT.UPD_DT IS '수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다';
COMMENT ON COLUMN ITV_EXP_FLW_ADPT.DEL_YN IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다';
-- 참조(제약 없음): ITV_EXP_FLW_ADPT(RCMD_ID) -> ITV_EXP_FLW_RCMD(RCMD_ID)
CREATE INDEX IX_ITV_EXP_FLW_ADPT_01 ON ITV_EXP_FLW_ADPT (USR_ID);

-- 경력 물었음 표시
CREATE TABLE ITV_EXP_QST_ASK (
  ASK_MARK_ID VARCHAR2(20 CHAR) NOT NULL,
  USR_ID      VARCHAR2(75 CHAR) NOT NULL,
  QST_ID      VARCHAR2(20 CHAR),
  RCMD_ID     VARCHAR2(20 CHAR),
  ASK_SEQ     NUMBER(10),
  REG_ID      VARCHAR2(75 CHAR) NOT NULL,
  REG_DT      TIMESTAMP NOT NULL,
  UPD_ID      VARCHAR2(75 CHAR) NOT NULL,
  UPD_DT      TIMESTAMP NOT NULL,
  DEL_YN      VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  CONSTRAINT PK_ITV_EXP_QST_ASK PRIMARY KEY (ASK_MARK_ID),
  CONSTRAINT CK_ITV_EXP_QST_ASK_01 CHECK (DEL_YN IN ('Y', 'N')),
  CONSTRAINT CK_ITV_EXP_QST_ASK_02 CHECK (REGEXP_LIKE(ASK_MARK_ID, '^EAM[0-9]{16}$')),
  CONSTRAINT CK_ITV_EXP_QST_ASK_03 CHECK ((QST_ID IS NOT NULL AND RCMD_ID IS NULL) OR (QST_ID IS NULL AND RCMD_ID IS NOT NULL))
);
COMMENT ON TABLE ITV_EXP_QST_ASK IS '경력 물었음 표시. 면접위원이 준비된 질문 또는 채택한 추천에 "물었음"을 표시한 것이 한 줄. 표시를 끄면 줄을 실제로 지운다';
COMMENT ON COLUMN ITV_EXP_QST_ASK.ASK_MARK_ID IS '물었음 표시 ID. EAM + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리. 예 EAM2026120500000001. 시퀀스 ITV_EXP_SEQ';
COMMENT ON COLUMN ITV_EXP_QST_ASK.USR_ID IS '면접위원 녹스아이디. 누구의 표시인가(손으로 누른 사람. 받아 적은 말로 저절로 붙으면 메인 면접위원)';
COMMENT ON COLUMN ITV_EXP_QST_ASK.QST_ID IS '질문 ID. 물은 준비된 질문 · 예상 꼬리 질문 → ITV_EXP_QST_DTL.QST_ID';
COMMENT ON COLUMN ITV_EXP_QST_ASK.RCMD_ID IS '추천 ID. 물은 꼬리 질문(답변에서 만든 것) → ITV_EXP_FLW_RCMD.RCMD_ID';
COMMENT ON COLUMN ITV_EXP_QST_ASK.ASK_SEQ IS '표시 때 말 순번. 표시한 때의 받아 적은 말 순번';
COMMENT ON COLUMN ITV_EXP_QST_ASK.REG_ID IS '등록아이디. 표시한 면접위원의 녹스아이디';
COMMENT ON COLUMN ITV_EXP_QST_ASK.REG_DT IS '등록일. 넣은 때';
COMMENT ON COLUMN ITV_EXP_QST_ASK.UPD_ID IS '수정아이디. 마지막으로 고친 사람의 녹스아이디(작업이면 SYSTEM). 처음 넣을 때는 등록아이디와 같다';
COMMENT ON COLUMN ITV_EXP_QST_ASK.UPD_DT IS '수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다';
COMMENT ON COLUMN ITV_EXP_QST_ASK.DEL_YN IS '삭제 유무. 늘 N(지울 때는 줄을 실제로 지운다)';
-- ID: 'EAM' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(ITV_EXP_SEQ.NEXTVAL, 8, '0')
-- 참조(제약 없음): ITV_EXP_QST_ASK(QST_ID) -> ITV_EXP_QST_DTL(QST_ID)
-- 참조(제약 없음): ITV_EXP_QST_ASK(RCMD_ID) -> ITV_EXP_FLW_RCMD(RCMD_ID)
CREATE INDEX IX_ITV_EXP_QST_ASK_01 ON ITV_EXP_QST_ASK (QST_ID);
CREATE INDEX IX_ITV_EXP_QST_ASK_02 ON ITV_EXP_QST_ASK (RCMD_ID);
CREATE INDEX IX_ITV_EXP_QST_ASK_03 ON ITV_EXP_QST_ASK (USR_ID, QST_ID);
CREATE INDEX IX_ITV_EXP_QST_ASK_04 ON ITV_EXP_QST_ASK (USR_ID, RCMD_ID);

-- 경력 면접위원 메모(experienced_interviewer_memo)는 2026-12-16 에 없앴다(면접 방 · 면접 후 화면의 내 메모를 없앰)

-- 경력 면접 평가(experienced_interview_evaluation)는 2026-12-16 에 없앴다(면접위원의 면접 후 평가 입력을 없앰)

-- 경력 AI 리포트
CREATE TABLE ITV_EXP_INTV_RPT (
  INTV_ID       VARCHAR2(20 CHAR) NOT NULL,
  RPT_STAT      VARCHAR2(20 CHAR) NOT NULL,
  CONT          CLOB,
  AI_MODEL_NM   VARCHAR2(100 CHAR),
  PROMPT_VER    VARCHAR2(30 CHAR),
  ATMPT_CNT     NUMBER(3) NOT NULL,
  LAST_ATMPT_DT TIMESTAMP,
  NEXT_ATMPT_DT TIMESTAMP,
  FAIL_RSN      VARCHAR2(1000 CHAR),
  SKIP_RSN      VARCHAR2(30 CHAR),
  GEN_DT        TIMESTAMP,
  REG_ID        VARCHAR2(75 CHAR) NOT NULL,
  REG_DT        TIMESTAMP NOT NULL,
  UPD_ID        VARCHAR2(75 CHAR) NOT NULL,
  UPD_DT        TIMESTAMP NOT NULL,
  DEL_YN        VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  CONSTRAINT PK_ITV_EXP_INTV_RPT PRIMARY KEY (INTV_ID),
  CONSTRAINT CK_ITV_EXP_INTV_RPT_01 CHECK (DEL_YN IN ('Y', 'N')),
  CONSTRAINT CK_ITV_EXP_INTV_RPT_02 CHECK (RPT_STAT IN ('PENDING', 'RUNNING', 'RETRY', 'SUCCEEDED', 'FAILED', 'SKIPPED')),
  CONSTRAINT CK_ITV_EXP_INTV_RPT_03 CHECK (ATMPT_CNT >= 0),
  CONSTRAINT CK_ITV_EXP_INTV_RPT_04 CHECK ((RPT_STAT = 'RETRY' AND NEXT_ATMPT_DT IS NOT NULL) OR (RPT_STAT <> 'RETRY' AND NEXT_ATMPT_DT IS NULL)),
  CONSTRAINT CK_ITV_EXP_INTV_RPT_05 CHECK ((RPT_STAT = 'SKIPPED' AND SKIP_RSN IN ('NO_AGENT', 'AGENT_OFF', 'LIVE_OFF')) OR (RPT_STAT <> 'SKIPPED' AND SKIP_RSN IS NULL))
);
COMMENT ON TABLE ITV_EXP_INTV_RPT IS '경력 AI 리포트. 면접 한 번의 면접 뒤 리포트가 한 줄(면접 하나에 하나). 방이 끝나면 생긴다';
COMMENT ON COLUMN ITV_EXP_INTV_RPT.INTV_ID IS '면접 키. 기본 키. 어느 면접의 리포트인가 → ITV_EXP_INTV_SCHD.INTV_ID(1 : 0..1)';
COMMENT ON COLUMN ITV_EXP_INTV_RPT.RPT_STAT IS '리포트 상태. PENDING(대기) · RUNNING(하는 중) · RETRY(다시 시도 기다림) · SUCCEEDED(됨) · FAILED(실패) · SKIPPED(하지 않음)';
COMMENT ON COLUMN ITV_EXP_INTV_RPT.CONT IS '내용. 리포트 전체(JSON 하나. 한 줄 제목 · 전체 의견 · 리포트 항목마다 잘 드러남 · 미흡 · 확인 안 됨 · 인용, 확인할 점마다 확인됐는지). 만들기 전이면 NULL';
COMMENT ON COLUMN ITV_EXP_INTV_RPT.AI_MODEL_NM IS 'AI 모델 이름. 만들 때 쓴 AI 모델 이름';
COMMENT ON COLUMN ITV_EXP_INTV_RPT.PROMPT_VER IS '지시문 판. 만들 때 쓴 지시문 판(서버 글자 interview-report-v4. 12/14 설계 공통 규칙 B4, 2026-12-15. v4 는 2026-12-25: 리포트 작성 설정대로 쓴다)';
COMMENT ON COLUMN ITV_EXP_INTV_RPT.ATMPT_CNT IS '시도 횟수. 처음 0. 시도를 시작할 때마다 1씩 는다. 다시 받아 적은 말이 와 다시 만들면 0. 최대는 서버 설정(지금 3번)';
COMMENT ON COLUMN ITV_EXP_INTV_RPT.LAST_ATMPT_DT IS '마지막 시도 일시. 마지막으로 시도를 시작한 때. 시작하기 전(PENDING)이면 NULL. 하는 중인 채로 오래 멈춘 작업을 찾는 데 쓴다';
COMMENT ON COLUMN ITV_EXP_INTV_RPT.NEXT_ATMPT_DT IS '다음 시도 일시. 다음에 다시 시도할 때. RETRY 일 때만';
COMMENT ON COLUMN ITV_EXP_INTV_RPT.FAIL_RSN IS '실패 까닭';
COMMENT ON COLUMN ITV_EXP_INTV_RPT.SKIP_RSN IS '만들지 않은 까닭. NO_AGENT(맞는 에이전트 없음) · AGENT_OFF(사용 여부 N) · LIVE_OFF(면접 AI 사용 여부 N). SKIPPED 일 때만';
COMMENT ON COLUMN ITV_EXP_INTV_RPT.GEN_DT IS '생성 완료 일시. 다 만든 때';
COMMENT ON COLUMN ITV_EXP_INTV_RPT.REG_ID IS '등록아이디. 늘 SYSTEM(방이 끝나면 서버가 넣는다)';
COMMENT ON COLUMN ITV_EXP_INTV_RPT.REG_DT IS '등록일. 넣은 때';
COMMENT ON COLUMN ITV_EXP_INTV_RPT.UPD_ID IS '수정아이디. 마지막으로 고친 사람의 녹스아이디(작업이면 SYSTEM). 처음 넣을 때는 등록아이디와 같다';
COMMENT ON COLUMN ITV_EXP_INTV_RPT.UPD_DT IS '수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다';
COMMENT ON COLUMN ITV_EXP_INTV_RPT.DEL_YN IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다';
-- 참조(제약 없음): ITV_EXP_INTV_RPT(INTV_ID) -> ITV_EXP_INTV_SCHD(INTV_ID)
CREATE INDEX IX_ITV_EXP_INTV_RPT_01 ON ITV_EXP_INTV_RPT (RPT_STAT, NEXT_ATMPT_DT);

-- 경력 메일 발송
CREATE TABLE ITV_EXP_MAIL_SEND (
  INTV_ID       VARCHAR2(20 CHAR) NOT NULL,
  USR_ID        VARCHAR2(75 CHAR) NOT NULL,
  SEND_STAT     VARCHAR2(20 CHAR) NOT NULL,
  RCPT_EMAIL    VARCHAR2(200 CHAR),
  RCPT_EMAIL_ENC VARCHAR2(300 CHAR),
  RCPT_EMAIL_HASH VARCHAR2(300 CHAR),
  ATMPT_CNT     NUMBER(3) NOT NULL,
  LAST_ATMPT_DT TIMESTAMP,
  NEXT_ATMPT_DT TIMESTAMP,
  FAIL_RSN      VARCHAR2(1000 CHAR),
  SEND_DT       TIMESTAMP,
  REG_ID        VARCHAR2(75 CHAR) NOT NULL,
  REG_DT        TIMESTAMP NOT NULL,
  UPD_ID        VARCHAR2(75 CHAR) NOT NULL,
  UPD_DT        TIMESTAMP NOT NULL,
  DEL_YN        VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  CONSTRAINT PK_ITV_EXP_MAIL_SEND PRIMARY KEY (INTV_ID, USR_ID),
  CONSTRAINT CK_ITV_EXP_MAIL_SEND_01 CHECK (DEL_YN IN ('Y', 'N')),
  CONSTRAINT CK_ITV_EXP_MAIL_SEND_02 CHECK (SEND_STAT IN ('PENDING', 'RUNNING', 'RETRY', 'SUCCEEDED', 'FAILED', 'SKIPPED')),
  CONSTRAINT CK_ITV_EXP_MAIL_SEND_03 CHECK (ATMPT_CNT >= 0),
  CONSTRAINT CK_ITV_EXP_MAIL_SEND_04 CHECK ((SEND_STAT = 'RETRY' AND NEXT_ATMPT_DT IS NOT NULL) OR (SEND_STAT <> 'RETRY' AND NEXT_ATMPT_DT IS NULL))
);
COMMENT ON TABLE ITV_EXP_MAIL_SEND IS '경력 메일 발송. 면접 한 번 × 받는 면접위원 한 명이 한 줄. AI 리포트 메일을 보낸 기록';
COMMENT ON COLUMN ITV_EXP_MAIL_SEND.INTV_ID IS '면접 키. 어느 리포트의 메일인가 → ITV_EXP_INTV_RPT.INTV_ID';
COMMENT ON COLUMN ITV_EXP_MAIL_SEND.USR_ID IS '받는 면접위원의 녹스아이디';
COMMENT ON COLUMN ITV_EXP_MAIL_SEND.SEND_STAT IS '발송 상태. PENDING(대기) · RUNNING(보내는 중) · RETRY(다시 시도 기다림) · SUCCEEDED(보냄) · FAILED(실패). SKIPPED 는 제약에만 있고 넣지 않는다(보내지 않는 면접은 줄이 없다)';
COMMENT ON COLUMN ITV_EXP_MAIL_SEND.RCPT_EMAIL IS '보낸 주소. 보낼 때 사내 사람 정보에서 읽어 남긴다';
COMMENT ON COLUMN ITV_EXP_MAIL_SEND.RCPT_EMAIL_ENC IS '보낸 주소 암호문. RCPT_EMAIL 을 암호화한 값(열쇠가 있으면 되돌린다). 지금은 늘 NULL: 사내에서 암호화를 붙일 때 채우고, 그 뒤 평문 칸 RCPT_EMAIL 을 지운다(2026-12-17)';
COMMENT ON COLUMN ITV_EXP_MAIL_SEND.RCPT_EMAIL_HASH IS '보낸 주소 해시. RCPT_EMAIL 의 해시 값(되돌릴 수 없다). 같은 값을 찾을 때 쓴다. 지금은 늘 NULL: 사내에서 암호화를 붙일 때 채운다(2026-12-17)';
COMMENT ON COLUMN ITV_EXP_MAIL_SEND.ATMPT_CNT IS '시도 횟수. 처음 0. 시도를 시작할 때마다 1씩 는다. 다시 보내기를 걸면 0. 최대는 서버 설정(지금 3번)';
COMMENT ON COLUMN ITV_EXP_MAIL_SEND.LAST_ATMPT_DT IS '마지막 시도 일시. 마지막으로 시도를 시작한 때. 시작하기 전(PENDING)이면 NULL. 하는 중인 채로 오래 멈춘 작업을 찾는 데 쓴다';
COMMENT ON COLUMN ITV_EXP_MAIL_SEND.NEXT_ATMPT_DT IS '다음 시도 일시. 다음에 다시 시도할 때. RETRY 일 때만';
COMMENT ON COLUMN ITV_EXP_MAIL_SEND.FAIL_RSN IS '실패 까닭. 예: 받는 사람의 메일 주소가 없습니다';
COMMENT ON COLUMN ITV_EXP_MAIL_SEND.SEND_DT IS '발송 일시. 보낸 때';
COMMENT ON COLUMN ITV_EXP_MAIL_SEND.REG_ID IS '등록아이디. 늘 SYSTEM(리포트가 만들어지면 서버가 넣는다)';
COMMENT ON COLUMN ITV_EXP_MAIL_SEND.REG_DT IS '등록일. 넣은 때';
COMMENT ON COLUMN ITV_EXP_MAIL_SEND.UPD_ID IS '수정아이디. 마지막으로 고친 사람의 녹스아이디(작업이면 SYSTEM). 처음 넣을 때는 등록아이디와 같다';
COMMENT ON COLUMN ITV_EXP_MAIL_SEND.UPD_DT IS '수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다';
COMMENT ON COLUMN ITV_EXP_MAIL_SEND.DEL_YN IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다';
-- 참조(제약 없음): ITV_EXP_MAIL_SEND(INTV_ID) -> ITV_EXP_INTV_RPT(INTV_ID)
CREATE INDEX IX_ITV_EXP_MAIL_SEND_01 ON ITV_EXP_MAIL_SEND (SEND_STAT, NEXT_ATMPT_DT);
CREATE INDEX IX_ITV_EXP_MAIL_SEND_02 ON ITV_EXP_MAIL_SEND (USR_ID);

-- 경력 JD
CREATE TABLE ITV_EXP_JD_MST (
  JD_ID           VARCHAR2(20 CHAR) NOT NULL,
  JOB_NO          VARCHAR2(30 CHAR) NOT NULL,
  DEPT_CD         VARCHAR2(120 CHAR),
  DEPT_NM         VARCHAR2(300 CHAR),
  LRG_JOB_CD      VARCHAR2(30 CHAR),
  LRG_JOB_NM      VARCHAR2(100 CHAR),
  MID_JOB_CD      VARCHAR2(30 CHAR),
  MID_JOB_NM      VARCHAR2(100 CHAR),
  SML_JOB_CD      VARCHAR2(30 CHAR),
  SML_JOB_NM      VARCHAR2(100 CHAR),
  RESP_TXT        VARCHAR2(4000 BYTE),
  NEED_CMPTNC_TXT VARCHAR2(4000 BYTE),
  PREF_CMPTNC_TXT VARCHAR2(4000 BYTE),
  REG_ID          VARCHAR2(75 CHAR) NOT NULL,
  REG_DT          TIMESTAMP NOT NULL,
  UPD_ID          VARCHAR2(75 CHAR) NOT NULL,
  UPD_DT          TIMESTAMP NOT NULL,
  DEL_YN          VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  CONSTRAINT PK_ITV_EXP_JD_MST PRIMARY KEY (JD_ID),
  CONSTRAINT CK_ITV_EXP_JD_MST_01 CHECK (DEL_YN IN ('Y', 'N'))
);
COMMENT ON TABLE ITV_EXP_JD_MST IS '경력 JD. 직무기술서 하나가 한 줄. 사업부 · 대직무 · 중직무 · 소직무와 담당업무 · 필요역량 · 우대역량을 담는다. 넣는 길(화면 · 파일 · 채용 시스템)은 아직 정하지 않았다(2026-12-18)';
COMMENT ON COLUMN ITV_EXP_JD_MST.JD_ID IS 'JD ID. 우리가 붙인 ID(EJD + 날짜 8 + 번호 8)';
COMMENT ON COLUMN ITV_EXP_JD_MST.JOB_NO IS 'JD 고유코드. 업무에서 쓰는 JD 의 코드. 유니크 제약이 없어 같은 코드가 겹치지 않게 서버가 넣기 전에 확인한다(지운 줄은 세지 않는다)';
COMMENT ON COLUMN ITV_EXP_JD_MST.DEPT_CD IS '부서 코드. JD 의 사업부 → 사내 DEPARTMENT.DEPT_CODE(외래 키 없음)';
COMMENT ON COLUMN ITV_EXP_JD_MST.DEPT_NM IS '부서명. JD 의 사업부 이름. 넣을 때의 값(사내 DEPARTMENT.DEPT_NAME 과 같은 길이)';
COMMENT ON COLUMN ITV_EXP_JD_MST.LRG_JOB_CD IS '대직무 코드. 커리어스의 대직무';
COMMENT ON COLUMN ITV_EXP_JD_MST.LRG_JOB_NM IS '대직무명. 커리어스의 대직무 이름';
COMMENT ON COLUMN ITV_EXP_JD_MST.MID_JOB_CD IS '중직무 코드. 공채 등록용 중직무';
COMMENT ON COLUMN ITV_EXP_JD_MST.MID_JOB_NM IS '중직무명. 공채 등록용 중직무 이름';
COMMENT ON COLUMN ITV_EXP_JD_MST.SML_JOB_CD IS '소직무 코드. 공채 등록용 소직무';
COMMENT ON COLUMN ITV_EXP_JD_MST.SML_JOB_NM IS '소직무명. 공채 등록용 소직무 이름';
COMMENT ON COLUMN ITV_EXP_JD_MST.RESP_TXT IS '담당업무. 4000바이트(한글 약 1333자)까지. 더 길면 자르지 않고 넣지 않는다';
COMMENT ON COLUMN ITV_EXP_JD_MST.NEED_CMPTNC_TXT IS '필요역량. 4000바이트(한글 약 1333자)까지. 더 길면 자르지 않고 넣지 않는다';
COMMENT ON COLUMN ITV_EXP_JD_MST.PREF_CMPTNC_TXT IS '우대역량. 4000바이트(한글 약 1333자)까지. 더 길면 자르지 않고 넣지 않는다';
COMMENT ON COLUMN ITV_EXP_JD_MST.REG_ID IS '등록아이디. 넣은 사람의 녹스아이디. 서버가 넣었으면 SYSTEM';
COMMENT ON COLUMN ITV_EXP_JD_MST.REG_DT IS '등록일. 넣은 때';
COMMENT ON COLUMN ITV_EXP_JD_MST.UPD_ID IS '수정아이디. 마지막으로 고친 사람의 녹스아이디. 처음 넣을 때는 등록아이디와 같다';
COMMENT ON COLUMN ITV_EXP_JD_MST.UPD_DT IS '수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다';
COMMENT ON COLUMN ITV_EXP_JD_MST.DEL_YN IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다';
CREATE INDEX IX_ITV_EXP_JD_MST_01 ON ITV_EXP_JD_MST (JOB_NO);
