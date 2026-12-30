-- 새 구상(docs/20261204/new-grad-db.md)의 채용 시즌 표와 신입 지원자 표 9개. Oracle 19c.
-- 처음에는 도구(tools/db/build-newgrad-20261204.js. 레포에 없다)로 만들었고, 지금은 이 파일을 손으로 고친다(2026-12-15).
-- 지원자 파일을 올린 기록 표(new_grad_applicant_upload)는 두지 않는다(2026-12-04).
-- 채용 시즌의 연도 RECRT_YYYY · 반기 recruitment_half 칸과 그 CHECK(check_3 · check_4)는 2026-12-15 에 없앴다(등록 팝업에서 뺐다. 제약 이름은 다시 매기지 않았다).
-- 같은 날 마감일 closed_at 을 면접 시작일 INTV_STRT_DT · 면접 종료일 INTV_END_DT 로 바꿨다(상태를 면접 날짜로 정한다).
-- 블라인드라 늘 비어 있던 칸 셋(기본사항의 학교지역, 학력사항의 학교지역 · 학교지역코드)은 2026-12-16 에 없앴다.
-- 2026-12-23 손으로 더함(사용자 결정): 신입 JD 표 ITV_NEW_JD_MST. 지원자와는 지원부문(사업부) · 지원직군(직무)으로만 맞춘다(시즌마다 두지 않고 최신 것만 둔다).
-- 채용 시즌의 유형 APLCNT_TYPE 은 2026-12-21 에 없앴다(등록 팝업에서 뺐다). 유형은 신입 지원자 표의 APLCNT_TYPE 으로 옮겼다(채용차수로 지원자마다 정한다).

-- 채용 시즌
CREATE TABLE ITV_NEW_RECRT_MST (
  RECRT_ID      VARCHAR2(20 CHAR) NOT NULL,
  STAT          VARCHAR2(20 CHAR) NOT NULL,
  RECRT_NM      VARCHAR2(60 CHAR) NOT NULL,
  INTV_STRT_DT  DATE,
  INTV_END_DT   DATE,
  REG_ID        VARCHAR2(75 CHAR) NOT NULL,
  REG_DT        TIMESTAMP NOT NULL,
  UPD_ID        VARCHAR2(75 CHAR) NOT NULL,
  UPD_DT        TIMESTAMP NOT NULL,
  DEL_YN        VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  CONSTRAINT PK_ITV_NEW_RECRT_MST PRIMARY KEY (RECRT_ID),
  CONSTRAINT CK_ITV_NEW_RECRT_MST_01 CHECK (DEL_YN IN ('Y', 'N')),
  CONSTRAINT CK_ITV_NEW_RECRT_MST_02 CHECK (REGEXP_LIKE(RECRT_ID, '^NGR[0-9]{16}$')),
  CONSTRAINT CK_ITV_NEW_RECRT_MST_03 CHECK (STAT IN ('READY', 'OPEN', 'CLOSED'))
);
COMMENT ON TABLE ITV_NEW_RECRT_MST IS '채용 시즌. 신입 채용 한 번이 한 줄. 지원자 · 일정 · 리포트 · 질문이 모두 시즌 아래에 있다';
COMMENT ON COLUMN ITV_NEW_RECRT_MST.RECRT_ID IS '채용 시즌 ID. NGR + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리(앞을 0으로 채움). 예 NGR2026120400000001. 만들 때 매기고 바꾸지 않는다';
COMMENT ON COLUMN ITV_NEW_RECRT_MST.STAT IS '상태. READY(면접 준비) · OPEN(면접 진행) · CLOSED(마감). 만들 때 READY. 면접 일정을 올리거나 고칠 때 바로 READY · OPEN 을 맞추고(시작일 전이거나 일정이 없으면 READY), 하루 한 번(00:10 과 서버가 뜬 직후) 날짜로 맞춘다: 종료일 다음 날 CLOSED(수정아이디 SYSTEM). 관리자가 직접 CLOSED 로 바꿀 수 있고(날짜는 그대로) 다시 열지 않는다. 마감하면 다시 만들기 예약을 비운다';
COMMENT ON COLUMN ITV_NEW_RECRT_MST.RECRT_NM IS '채용 시즌 이름. 예 "2026년 하반기 신입 채용". 60자까지. 지우지 않은 시즌끼리 겹치지 않는다(서버가 저장 전에 확인한다. DB 제약은 없다)';
COMMENT ON COLUMN ITV_NEW_RECRT_MST.INTV_STRT_DT IS '면접 시작일. 이 시즌 조 가운데 가장 이른 면접일. 면접 일정을 올리거나 고칠 때마다 서버가 다시 넣는다. 일정이 없으면 NULL. 관리자가 직접 마감해도 바꾸지 않는다(2026-12-15)';
COMMENT ON COLUMN ITV_NEW_RECRT_MST.INTV_END_DT IS '면접 종료일. 이 시즌 조 가운데 가장 늦은 면접일. 일정이 바뀔 때마다 다시 넣는다(관리자가 직접 마감해도 바꾸지 않는다). 다음 날 자동 마감, 이날 + 30일이 지나면 자동으로 지운다(일정 없이 마감했으면 마감한 날 + 30일). 일정이 없으면 NULL';
COMMENT ON COLUMN ITV_NEW_RECRT_MST.REG_ID IS '등록아이디. 만든 관리자의 녹스아이디. 서버가 만든 기본 시즌은 SYSTEM';
COMMENT ON COLUMN ITV_NEW_RECRT_MST.REG_DT IS '등록일. 만든 때';
COMMENT ON COLUMN ITV_NEW_RECRT_MST.UPD_ID IS '수정아이디. 마지막으로 고친 관리자의 녹스아이디(마감 · 지우기 · 지원자 파일 올리기 · 면접 일정 올리기 · 조 고치기). 만들 때는 등록아이디와 같다. 자동 상태 바꾸기 · 자동 삭제 · 견본 넣기는 SYSTEM';
COMMENT ON COLUMN ITV_NEW_RECRT_MST.UPD_DT IS '수정일. 마지막으로 고친 때. 만들 때는 등록일과 같다';
COMMENT ON COLUMN ITV_NEW_RECRT_MST.DEL_YN IS '삭제 유무. N = 지금 시즌, Y = 지운 시즌. 만들 때 N(기본값). 관리자가 지우거나, 마감한 시즌의 면접 종료일 + 30일(일정 없이 마감했으면 마감한 날 + 30일)이 지나면 서버가 Y 로 바꾼다(수정아이디 SYSTEM). 지울 때 다시 만들기 예약 세 칸도 비운다. 지운 사람 · 때는 수정아이디 · 수정일에 남는다. 그 아래 지원자 · 일정 · 질문 줄은 바꾸지 않는다';

-- 다시 만들기 예약(2026-12-18. 앞에는 채용 시즌 줄의 예약 칸 넷에 시즌마다 하나만 두었다. 예약 칸의 CHECK 였던 CK_ITV_NEW_RECRT_MST_04 도 함께 없앴다)
CREATE TABLE ITV_NEW_REGEN_SCHD (
  RECRT_ID      VARCHAR2(20 CHAR) NOT NULL,
  INTV_TYPE_CD  VARCHAR2(30 CHAR) NOT NULL,
  REGEN_SCHD_DT TIMESTAMP NOT NULL,
  REGEN_REQ_DT  TIMESTAMP NOT NULL,
  REGEN_REQ_ID  VARCHAR2(75 CHAR) NOT NULL,
  REG_ID        VARCHAR2(75 CHAR) NOT NULL,
  REG_DT        TIMESTAMP NOT NULL,
  UPD_ID        VARCHAR2(75 CHAR) NOT NULL,
  UPD_DT        TIMESTAMP NOT NULL,
  DEL_YN        VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  CONSTRAINT PK_ITV_NEW_REGEN_SCHD PRIMARY KEY (RECRT_ID, INTV_TYPE_CD),
  CONSTRAINT CK_ITV_NEW_REGEN_SCHD_01 CHECK (DEL_YN IN ('Y', 'N'))
);
COMMENT ON TABLE ITV_NEW_REGEN_SCHD IS '신입 다시 만들기 예약. 채용 시즌 · 면접 종류마다 예약 하나가 한 줄(2026-12-18). 관리자가 지원자 탭의 질문 "n명 다시 만들기" · "전체 다시 만들기"를 누를 때 생기고, 다 접수했거나 취소 · 시즌 마감 · 시즌 지우기 때 줄을 지운다. 직무 예약과 인성 예약은 서로 건드리지 않는다';
COMMENT ON COLUMN ITV_NEW_REGEN_SCHD.RECRT_ID IS '채용 시즌 ID. → ITV_NEW_RECRT_MST.RECRT_ID';
COMMENT ON COLUMN ITV_NEW_REGEN_SCHD.INTV_TYPE_CD IS '면접 종류 코드. 그 예약이 다시 만드는 면접 종류(예 JOB · PERSONALITY). 신입 에이전트에 있는 면접 종류다(유형은 지원자마다 다르다. 2026-12-21). 예약은 그 면접 종류의 리포트를 먼저 다시 만들고 그것으로 질문을 만든다';
COMMENT ON COLUMN ITV_NEW_REGEN_SCHD.REGEN_SCHD_DT IS '다시 만들기 예약 시작일시. "확인 필요 모두 다시 만들기"를 시작할 때. 시작 시각을 주지 않으면 누른 때, 주면 그 시각(지났으면 내일). 같은 면접 종류로 다시 누르면 바뀐다';
COMMENT ON COLUMN ITV_NEW_REGEN_SCHD.REGEN_REQ_DT IS '다시 만들기 예약 요청일시. 그 예약을 한 때. 이 뒤에 만든 질문 묶음은 이 예약이 다시 접수하지 않는다';
COMMENT ON COLUMN ITV_NEW_REGEN_SCHD.REGEN_REQ_ID IS '다시 만들기 예약 요청자 녹스아이디. 그 예약을 한 관리자. 예약이 접수하는 질문 묶음의 만든 사람이 된다';
COMMENT ON COLUMN ITV_NEW_REGEN_SCHD.REG_ID IS '등록아이디. 예약한 관리자의 녹스아이디';
COMMENT ON COLUMN ITV_NEW_REGEN_SCHD.REG_DT IS '등록일. 처음 예약한 때';
COMMENT ON COLUMN ITV_NEW_REGEN_SCHD.UPD_ID IS '수정아이디. 마지막으로 예약을 바꾼 관리자의 녹스아이디. 처음 넣을 때는 등록아이디와 같다';
COMMENT ON COLUMN ITV_NEW_REGEN_SCHD.UPD_DT IS '수정일. 마지막으로 예약을 바꾼 때. 처음 넣을 때는 등록일과 같다';
COMMENT ON COLUMN ITV_NEW_REGEN_SCHD.DEL_YN IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 예약은 줄을 실제로 지우므로 늘 N 이다';
-- 참조(제약 없음): ITV_NEW_REGEN_SCHD(RECRT_ID) -> ITV_NEW_RECRT_MST(RECRT_ID)
CREATE INDEX IX_ITV_NEW_RECRT_MST_01 ON ITV_NEW_RECRT_MST (STAT, INTV_END_DT);
-- ID: 'NGR' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(ITV_NEW_SEQ.NEXTVAL, 8, '0'). 시퀀스는 sequences.sql 이 먼저 만든다

-- 신입 JD(2026-12-23 사용자 결정. 공채 JD 자료의 직무 하나가 한 줄. 최신 것만 둔다. 지원자와는 지원부문 · 지원직군으로 맞춘다)
CREATE TABLE ITV_NEW_JD_MST (
  JD_ID           VARCHAR2(20 CHAR) NOT NULL,
  APLY_DIV        VARCHAR2(50 CHAR),
  JOB_CTGR        VARCHAR2(50 CHAR),
  JOB_DSCR_TXT    VARCHAR2(1000 CHAR),
  RESP_TXT        CLOB,
  RCMD_CRS_TXT    CLOB,
  NEED_CMPTNC_TXT CLOB,
  PREF_CMPTNC_TXT CLOB,
  REG_ID          VARCHAR2(75 CHAR) NOT NULL,
  REG_DT          TIMESTAMP NOT NULL,
  UPD_ID          VARCHAR2(75 CHAR) NOT NULL,
  UPD_DT          TIMESTAMP NOT NULL,
  DEL_YN          VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  CONSTRAINT PK_ITV_NEW_JD_MST PRIMARY KEY (JD_ID),
  CONSTRAINT CK_ITV_NEW_JD_MST_01 CHECK (DEL_YN IN ('Y', 'N'))
);
COMMENT ON TABLE ITV_NEW_JD_MST IS '신입 JD. 사업부 × 직무 하나가 한 줄(공채 JD 자료의 직무 한 개). 채용 시즌마다 두지 않고 최신 것만 둔다. 직무 소개 · 담당업무 · 추천 과목 · 필요역량 · 우대역량을 담는다. 지원자와는 지원부문 · 지원직군이 모두 같을 때 맞는다. 경력 JD(ITV_EXP_JD_MST)는 코드 넷으로 맞춘다. 넣는 길(화면 · 파일)은 아직 정하지 않았다(2026-12-23)';
COMMENT ON COLUMN ITV_NEW_JD_MST.JD_ID IS 'JD ID. 우리가 붙인 ID(NJD + 날짜 8 + 번호 8)';
COMMENT ON COLUMN ITV_NEW_JD_MST.APLY_DIV IS '지원부문. JD 의 사업부(예 메모리사업부). 지원자의 지원부문(ITV_NEW_APLCNT_MST.APLY_DIV)과 글자가 정확히 같아야 맞는다. 유니크 제약이 없어 같은 지원부문 · 지원직군이 겹치지 않게 넣기 전에 확인한다(있으면 그 줄을 고친다)';
COMMENT ON COLUMN ITV_NEW_JD_MST.JOB_CTGR IS '지원직군. JD 의 직무(예 반도체공정설계). 지원자의 지원직군(ITV_NEW_APLCNT_MST.JOB_CTGR)과 글자가 정확히 같아야 맞는다';
COMMENT ON COLUMN ITV_NEW_JD_MST.JOB_DSCR_TXT IS '직무 소개. 그 직무가 하는 일을 한두 문장으로 적은 글';
COMMENT ON COLUMN ITV_NEW_JD_MST.RESP_TXT IS '담당업무. 자료의 Role. 소제목과 항목을 글 그대로 담는다(자르지 않는다)';
COMMENT ON COLUMN ITV_NEW_JD_MST.RCMD_CRS_TXT IS '추천 과목. 자료의 Recommended Subject. 전공마다 과목을 글 그대로 담는다';
COMMENT ON COLUMN ITV_NEW_JD_MST.NEED_CMPTNC_TXT IS '필요역량. 자료의 Requirements';
COMMENT ON COLUMN ITV_NEW_JD_MST.PREF_CMPTNC_TXT IS '우대역량. 자료의 Pluses';
COMMENT ON COLUMN ITV_NEW_JD_MST.REG_ID IS '등록아이디. 넣은 사람의 녹스아이디. 서버가 넣었으면 SYSTEM';
COMMENT ON COLUMN ITV_NEW_JD_MST.REG_DT IS '등록일. 넣은 때';
COMMENT ON COLUMN ITV_NEW_JD_MST.UPD_ID IS '수정아이디. 마지막으로 고친 사람의 녹스아이디. 처음 넣을 때는 등록아이디와 같다';
COMMENT ON COLUMN ITV_NEW_JD_MST.UPD_DT IS '수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다';
COMMENT ON COLUMN ITV_NEW_JD_MST.DEL_YN IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다';
CREATE INDEX IX_ITV_NEW_JD_MST_01 ON ITV_NEW_JD_MST (APLY_DIV, JOB_CTGR);

-- 신입 지원자
CREATE TABLE ITV_NEW_APLCNT_MST (
  RECRT_ID   VARCHAR2(20 CHAR) NOT NULL,
  APLCNT_NO  VARCHAR2(20 CHAR) NOT NULL,
  APLCNT_TYPE VARCHAR2(30 CHAR),
  NM         VARCHAR2(50 CHAR) NOT NULL,
  NM_ENC     VARCHAR2(300 CHAR),
  NM_HASH    VARCHAR2(300 CHAR),
  CMPNY_NM   VARCHAR2(100 CHAR),
  RECRT_YYYY NUMBER(4),
  RECRT_CTGR VARCHAR2(50 CHAR),
  RECRT_RND  VARCHAR2(20 CHAR),
  APLY_DIV   VARCHAR2(50 CHAR),
  JOB_GRP    VARCHAR2(50 CHAR),
  JOB_CTGR   VARCHAR2(50 CHAR),
  REG_ID     VARCHAR2(75 CHAR) NOT NULL,
  REG_DT     TIMESTAMP NOT NULL,
  UPD_ID     VARCHAR2(75 CHAR) NOT NULL,
  UPD_DT     TIMESTAMP NOT NULL,
  DEL_YN     VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  CONSTRAINT PK_ITV_NEW_APLCNT_MST PRIMARY KEY (RECRT_ID, APLCNT_NO),
  CONSTRAINT CK_ITV_NEW_APLCNT_MST_01 CHECK (DEL_YN IN ('Y', 'N'))
);
CREATE INDEX IX_ITV_NEW_APLCNT_MST_01 ON ITV_NEW_APLCNT_MST (RECRT_ID, REG_DT);

COMMENT ON TABLE ITV_NEW_APLCNT_MST IS '신입 지원자. 시즌마다 지원자 한 명이 한 줄. 기본사항 파일을 올릴 때 생긴다. 다시 올리면 지우고 새로 넣는다';
COMMENT ON COLUMN ITV_NEW_APLCNT_MST.RECRT_ID IS '채용 시즌 ID. → ITV_NEW_RECRT_MST.RECRT_ID';
COMMENT ON COLUMN ITV_NEW_APLCNT_MST.APLCNT_NO IS '접수번호';
COMMENT ON COLUMN ITV_NEW_APLCNT_MST.APLCNT_TYPE IS '유형 코드. 신입 셋(OPEN 공채 · INTERN 인턴 · SCHOLARSHIP 장학생. 서버 enum ApplicantType). 기본사항을 올릴 때 서버가 채용차수 RECRT_RND 로 정한다(짝은 서버 설정 newgrad-columns.yml 의 round-types. 짝이 없거나 비면 OPEN. 2026-12-21). 파일의 유형 열은 읽지 않는다. 질문 만들기가 이 유형의 에이전트 설정을 쓴다. DB의 CHECK 는 두지 않는다';
COMMENT ON COLUMN ITV_NEW_APLCNT_MST.NM IS '이름. 파일에 비어 있으면 접수번호를 넣는다';
COMMENT ON COLUMN ITV_NEW_APLCNT_MST.NM_ENC IS '이름 암호문. NM 을 암호화한 값(열쇠가 있으면 되돌린다). 지금은 늘 NULL: 사내에서 암호화를 붙일 때 채우고, 그 뒤 평문 칸 NM 을 지운다(2026-12-17)';
COMMENT ON COLUMN ITV_NEW_APLCNT_MST.NM_HASH IS '이름 해시. NM 의 해시 값(되돌릴 수 없다). 같은 값을 찾을 때 쓴다. 지금은 늘 NULL: 사내에서 암호화를 붙일 때 채운다(2026-12-17)';
COMMENT ON COLUMN ITV_NEW_APLCNT_MST.CMPNY_NM IS '지원회사명. 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다)';
COMMENT ON COLUMN ITV_NEW_APLCNT_MST.RECRT_YYYY IS '채용년도. 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다)';
COMMENT ON COLUMN ITV_NEW_APLCNT_MST.RECRT_CTGR IS '채용구분. 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다)';
COMMENT ON COLUMN ITV_NEW_APLCNT_MST.RECRT_RND IS '채용차수. 엑셀 파일의 값 그대로. 서버가 이 값으로 유형 APLCNT_TYPE 을 정한다(2026-12-21). 화면 · AI 에 그대로 보내지는 않는다';
COMMENT ON COLUMN ITV_NEW_APLCNT_MST.APLY_DIV IS '지원부문. 지원한 사업부. 신입 JD(ITV_NEW_JD_MST)의 같은 칸과 맞춰 JD 를 찾는다(2026-12-23)';
COMMENT ON COLUMN ITV_NEW_APLCNT_MST.JOB_GRP IS '그룹직군';
COMMENT ON COLUMN ITV_NEW_APLCNT_MST.JOB_CTGR IS '지원직군. 지원한 직무. 신입 JD(ITV_NEW_JD_MST)의 같은 칸과 맞춰 JD 를 찾는다(2026-12-23)';
COMMENT ON COLUMN ITV_NEW_APLCNT_MST.REG_ID IS '등록아이디. 이 줄을 올린 관리자의 녹스아이디. 다시 올리면 지우고 새로 넣으므로 바뀐다(면접일이 지난 지원자의 줄은 그대로 둔다). 견본은 SYSTEM';
COMMENT ON COLUMN ITV_NEW_APLCNT_MST.REG_DT IS '등록일. 이 줄을 올린 때. 다시 올리면 지우고 새로 넣으므로 바뀐다(면접일이 지난 지원자의 줄은 그대로 둔다)';
COMMENT ON COLUMN ITV_NEW_APLCNT_MST.UPD_ID IS '수정아이디. 지금은 늘 등록아이디와 같다(줄을 고치지 않고 지우고 새로 넣는다)';
COMMENT ON COLUMN ITV_NEW_APLCNT_MST.UPD_DT IS '수정일. 지금은 늘 등록일과 같다';
COMMENT ON COLUMN ITV_NEW_APLCNT_MST.DEL_YN IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지금은 늘 N: 다시 올리면 그 줄을 실제로 지우고 새로 넣는다(2026-12-15)';
-- 참조(제약 없음): ITV_NEW_APLCNT_MST(RECRT_ID) -> ITV_NEW_RECRT_MST(RECRT_ID)

-- 기본사항
CREATE TABLE ITV_NEW_APLCNT_INFO (
  RECRT_ID           VARCHAR2(20 CHAR) NOT NULL,
  APLCNT_NO          VARCHAR2(20 CHAR) NOT NULL,
  PROG_STAGE         VARCHAR2(50 CHAR),
  PASS_STAT          VARCHAR2(50 CHAR),
  APLY_DIV_1         VARCHAR2(50 CHAR),
  JOB_GRP_1          VARCHAR2(50 CHAR),
  MAJOR_FIELD        VARCHAR2(50 CHAR),
  DSRD_JOB_1         VARCHAR2(50 CHAR),
  DSRD_JOB_2         VARCHAR2(50 CHAR),
  DSRD_JOB_3         VARCHAR2(50 CHAR),
  DSRD_RGN_1         VARCHAR2(50 CHAR),
  DSRD_RGN_2         VARCHAR2(50 CHAR),
  DSRD_RGN_3         VARCHAR2(50 CHAR),
  HOBBY_SKILL        VARCHAR2(200 CHAR),
  RSPCT_PERSON       VARCHAR2(100 CHAR),
  RSPCT_RSN          CLOB,
  TEST_TYPE          VARCHAR2(50 CHAR),
  JOB_POST_NO        VARCHAR2(50 CHAR),
  FINAL_EDU          VARCHAR2(50 CHAR),
  APLY_EDU           VARCHAR2(50 CHAR),
  ADMS_YYYYMM        VARCHAR2(6 CHAR),
  GRDT_YYYYMM        VARCHAR2(6 CHAR),
  GRDT_STAT          VARCHAR2(20 CHAR),
  SCHL_NM            VARCHAR2(100 CHAR),
  MAJOR_NM           VARCHAR2(100 CHAR),
  COLG_NM            VARCHAR2(100 CHAR),
  GPA_MAX            NUMBER(3,2),
  GPA_EARN           NUMBER(3,2),
  GPA_CONV           NUMBER(5,2),
  ACAD_NOTE          CLOB,
  GRAD_DTL_MAJOR     VARCHAR2(100 CHAR),
  GRAD_THESIS_TITLE  VARCHAR2(300 CHAR),
  ADVSR              VARCHAR2(50 CHAR),
  ADVSR_ENC          VARCHAR2(300 CHAR),
  ADVSR_HASH         VARCHAR2(300 CHAR),
  MAJOR_CRDT         NUMBER(5,1),
  MAJOR_GPA_AVG      NUMBER(5,2),
  MAJOR_GPA_MAX      NUMBER(5,2),
  MAJOR_GPA_CONV     NUMBER(5,2),
  LBRL_CRDT          NUMBER(5,1),
  LBRL_GPA_AVG       NUMBER(5,2),
  LBRL_GPA_MAX       NUMBER(5,2),
  LBRL_GPA_CONV      NUMBER(5,2),
  TOT_CRDT           NUMBER(5,1),
  TOT_GPA_AVG        NUMBER(5,2),
  TOT_GPA_MAX        NUMBER(5,2),
  TOT_GPA_CONV       NUMBER(5,2),
  MAIN_ACT           CLOB,
  MIL_SVC_STAT       VARCHAR2(20 CHAR),
  MIL_EXMP_TYPE      VARCHAR2(20 CHAR),
  MIL_EXMP_RSN       VARCHAR2(200 CHAR),
  MIL_BRANCH         VARCHAR2(20 CHAR),
  MIL_DSCHG_TYPE     VARCHAR2(20 CHAR),
  MIL_DSCHG_RANK     VARCHAR2(20 CHAR),
  MIL_ENLST_DT       TIMESTAMP,
  MIL_DSCHG_DT       TIMESTAMP,
  REQD_LANG          VARCHAR2(100 CHAR),
  REQD_LANG_TEST_DT  TIMESTAMP,
  REQD_LANG_GRD      VARCHAR2(30 CHAR),
  REQD_LANG_TEST_LOC VARCHAR2(100 CHAR),
  REQD_LANG_CERT_NO  VARCHAR2(50 CHAR),
  REG_ID             VARCHAR2(75 CHAR) NOT NULL,
  REG_DT             TIMESTAMP NOT NULL,
  UPD_ID             VARCHAR2(75 CHAR) NOT NULL,
  UPD_DT             TIMESTAMP NOT NULL,
  DEL_YN             VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  CONSTRAINT PK_ITV_NEW_APLCNT_INFO PRIMARY KEY (RECRT_ID, APLCNT_NO),
  CONSTRAINT CK_ITV_NEW_APLCNT_INFO_01 CHECK (DEL_YN IN ('Y', 'N'))
);
CREATE INDEX IX_ITV_NEW_APLCNT_INFO_01 ON ITV_NEW_APLCNT_INFO (RECRT_ID, REG_DT);

COMMENT ON TABLE ITV_NEW_APLCNT_INFO IS '신입 기본사항. 지원자당 한 줄. 기본사항 파일의 나머지 칸(지원자 표와 함께 바뀐다)';
COMMENT ON COLUMN ITV_NEW_APLCNT_INFO.RECRT_ID IS '채용 시즌 ID. → ITV_NEW_RECRT_MST.RECRT_ID';
COMMENT ON COLUMN ITV_NEW_APLCNT_INFO.APLCNT_NO IS '접수번호';
COMMENT ON COLUMN ITV_NEW_APLCNT_INFO.PROG_STAGE IS '진행단계. 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다)';
COMMENT ON COLUMN ITV_NEW_APLCNT_INFO.PASS_STAT IS '합불상태. 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다)';
COMMENT ON COLUMN ITV_NEW_APLCNT_INFO.APLY_DIV_1 IS '지원부문_1. 파일의 "지원부문_1" 열. 지원부문과 별도 항목(뜻 확인 필요). 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다)';
COMMENT ON COLUMN ITV_NEW_APLCNT_INFO.JOB_GRP_1 IS '그룹직군_1. 파일의 "그룹직군_1" 열. 그룹직군과 별도 항목(뜻 확인 필요). 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다)';
COMMENT ON COLUMN ITV_NEW_APLCNT_INFO.MAJOR_FIELD IS '전공계열';
COMMENT ON COLUMN ITV_NEW_APLCNT_INFO.DSRD_JOB_1 IS '희망직군1. 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다)';
COMMENT ON COLUMN ITV_NEW_APLCNT_INFO.DSRD_JOB_2 IS '희망직군2. 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다)';
COMMENT ON COLUMN ITV_NEW_APLCNT_INFO.DSRD_JOB_3 IS '희망직군3. 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다)';
COMMENT ON COLUMN ITV_NEW_APLCNT_INFO.DSRD_RGN_1 IS '희망지역1. 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다)';
COMMENT ON COLUMN ITV_NEW_APLCNT_INFO.DSRD_RGN_2 IS '희망지역2. 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다)';
COMMENT ON COLUMN ITV_NEW_APLCNT_INFO.DSRD_RGN_3 IS '희망지역3. 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다)';
COMMENT ON COLUMN ITV_NEW_APLCNT_INFO.HOBBY_SKILL IS '취미및특기';
COMMENT ON COLUMN ITV_NEW_APLCNT_INFO.RSPCT_PERSON IS '존경인물';
COMMENT ON COLUMN ITV_NEW_APLCNT_INFO.RSPCT_RSN IS '존경이유';
COMMENT ON COLUMN ITV_NEW_APLCNT_INFO.TEST_TYPE IS '검사유형';
COMMENT ON COLUMN ITV_NEW_APLCNT_INFO.JOB_POST_NO IS '지원공고번호. 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다)';
COMMENT ON COLUMN ITV_NEW_APLCNT_INFO.FINAL_EDU IS '최종학력';
COMMENT ON COLUMN ITV_NEW_APLCNT_INFO.APLY_EDU IS '지원학력. 지원자 목록과 상세의 지원 학력에 보인다';
COMMENT ON COLUMN ITV_NEW_APLCNT_INFO.ADMS_YYYYMM IS '입학년월. ''YYYYMM''. 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다)';
COMMENT ON COLUMN ITV_NEW_APLCNT_INFO.GRDT_YYYYMM IS '졸업년월. ''YYYYMM''. 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다)';
COMMENT ON COLUMN ITV_NEW_APLCNT_INFO.GRDT_STAT IS '졸업여부. 지원학력의 졸업여부. 지원자 상세의 지원 학력에 지원학력과 함께 보인다(AI 에는 주지 않는다)';
COMMENT ON COLUMN ITV_NEW_APLCNT_INFO.SCHL_NM IS '학교명. 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다)';
COMMENT ON COLUMN ITV_NEW_APLCNT_INFO.MAJOR_NM IS '전공명. 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다)';
COMMENT ON COLUMN ITV_NEW_APLCNT_INFO.COLG_NM IS '단과대학. 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다)';
COMMENT ON COLUMN ITV_NEW_APLCNT_INFO.GPA_MAX IS '만점학점. 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다)';
COMMENT ON COLUMN ITV_NEW_APLCNT_INFO.GPA_EARN IS '취득학점. 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다)';
COMMENT ON COLUMN ITV_NEW_APLCNT_INFO.GPA_CONV IS '환산학점. 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다)';
COMMENT ON COLUMN ITV_NEW_APLCNT_INFO.ACAD_NOTE IS '학업과정중특기사항. 고객 엑셀의 열 이름을 따른다(파일에 따라 "학업과정중특이사항"으로도 와서 둘 다 받는다. 실제 이름은 확인 필요). 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다)';
COMMENT ON COLUMN ITV_NEW_APLCNT_INFO.GRAD_DTL_MAJOR IS '석사이상세부전공. 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다)';
COMMENT ON COLUMN ITV_NEW_APLCNT_INFO.GRAD_THESIS_TITLE IS '석사이상논문명. 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다)';
COMMENT ON COLUMN ITV_NEW_APLCNT_INFO.ADVSR IS '지도교수. 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다)';
COMMENT ON COLUMN ITV_NEW_APLCNT_INFO.ADVSR_ENC IS '지도교수 암호문. ADVSR 을 암호화한 값(열쇠가 있으면 되돌린다). 지금은 늘 NULL: 사내에서 암호화를 붙일 때 채우고, 그 뒤 평문 칸 ADVSR 을 지운다(2026-12-17)';
COMMENT ON COLUMN ITV_NEW_APLCNT_INFO.ADVSR_HASH IS '지도교수 해시. ADVSR 의 해시 값(되돌릴 수 없다). 같은 값을 찾을 때 쓴다. 지금은 늘 NULL: 사내에서 암호화를 붙일 때 채운다(2026-12-17)';
COMMENT ON COLUMN ITV_NEW_APLCNT_INFO.MAJOR_CRDT IS '전공이수학점. 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다)';
COMMENT ON COLUMN ITV_NEW_APLCNT_INFO.MAJOR_GPA_AVG IS '전공평균평점. 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다)';
COMMENT ON COLUMN ITV_NEW_APLCNT_INFO.MAJOR_GPA_MAX IS '전공만점. 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다)';
COMMENT ON COLUMN ITV_NEW_APLCNT_INFO.MAJOR_GPA_CONV IS '전공환산학점. 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다)';
COMMENT ON COLUMN ITV_NEW_APLCNT_INFO.LBRL_CRDT IS '교양기타이수학점. 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다)';
COMMENT ON COLUMN ITV_NEW_APLCNT_INFO.LBRL_GPA_AVG IS '교양기타평균평점. 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다)';
COMMENT ON COLUMN ITV_NEW_APLCNT_INFO.LBRL_GPA_MAX IS '교양기타만점. 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다)';
COMMENT ON COLUMN ITV_NEW_APLCNT_INFO.LBRL_GPA_CONV IS '교양기타환산학점. 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다)';
COMMENT ON COLUMN ITV_NEW_APLCNT_INFO.TOT_CRDT IS '전체이수학점. 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다)';
COMMENT ON COLUMN ITV_NEW_APLCNT_INFO.TOT_GPA_AVG IS '전체평균평점. 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다)';
COMMENT ON COLUMN ITV_NEW_APLCNT_INFO.TOT_GPA_MAX IS '전체만점. 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다)';
COMMENT ON COLUMN ITV_NEW_APLCNT_INFO.TOT_GPA_CONV IS '전체환산학점. 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다)';
COMMENT ON COLUMN ITV_NEW_APLCNT_INFO.MAIN_ACT IS '주요활동사항';
COMMENT ON COLUMN ITV_NEW_APLCNT_INFO.MIL_SVC_STAT IS '병역사항. 군필 · 미필 · 면제 · 비대상. 2026-12-15 블라인드에서 뺐다: 화면 · AI 에 값을 주지 않고, 서버가 최대 공백 기간(개월)을 셀 때만 쓴다';
COMMENT ON COLUMN ITV_NEW_APLCNT_INFO.MIL_EXMP_TYPE IS '비대상면제구분. 2026-12-15 블라인드에서 뺐다: 저장만 하고 화면 · AI 에는 주지 않는다. 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다)';
COMMENT ON COLUMN ITV_NEW_APLCNT_INFO.MIL_EXMP_RSN IS '면제세부사유. 2026-12-15 블라인드에서 뺐다: 저장만 하고 화면 · AI 에는 주지 않는다. 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다)';
COMMENT ON COLUMN ITV_NEW_APLCNT_INFO.MIL_BRANCH IS '군별. 2026-12-15 블라인드에서 뺐다: 저장만 하고 화면 · AI 에는 주지 않는다. 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다)';
COMMENT ON COLUMN ITV_NEW_APLCNT_INFO.MIL_DSCHG_TYPE IS '전역구분. 2026-12-15 블라인드에서 뺐다: 저장만 하고 화면 · AI 에는 주지 않는다. 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다)';
COMMENT ON COLUMN ITV_NEW_APLCNT_INFO.MIL_DSCHG_RANK IS '전역계급. 2026-12-15 블라인드에서 뺐다: 저장만 하고 화면 · AI 에는 주지 않는다. 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다)';
COMMENT ON COLUMN ITV_NEW_APLCNT_INFO.MIL_ENLST_DT IS '입대일. 2026-12-15 블라인드에서 뺐다: 화면 · AI 에 값을 주지 않고, 서버가 최대 공백 기간(개월)을 셀 때만 쓴다';
COMMENT ON COLUMN ITV_NEW_APLCNT_INFO.MIL_DSCHG_DT IS '전역일. 2026-12-15 블라인드에서 뺐다: 화면 · AI 에 값을 주지 않고, 서버가 최대 공백 기간(개월)을 셀 때만 쓴다';
COMMENT ON COLUMN ITV_NEW_APLCNT_INFO.REQD_LANG IS '필수어학. 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다)';
COMMENT ON COLUMN ITV_NEW_APLCNT_INFO.REQD_LANG_TEST_DT IS '필수어학 응시일자. 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다)';
COMMENT ON COLUMN ITV_NEW_APLCNT_INFO.REQD_LANG_GRD IS '필수어학 등급. 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다)';
COMMENT ON COLUMN ITV_NEW_APLCNT_INFO.REQD_LANG_TEST_LOC IS '필수어학 응시장소. 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다)';
COMMENT ON COLUMN ITV_NEW_APLCNT_INFO.REQD_LANG_CERT_NO IS '필수어학 자격번호. 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다)';
COMMENT ON COLUMN ITV_NEW_APLCNT_INFO.REG_ID IS '등록아이디. 이 줄을 올린 관리자의 녹스아이디. 다시 올리면 지우고 새로 넣으므로 바뀐다(면접일이 지난 지원자의 줄은 그대로 둔다). 견본은 SYSTEM';
COMMENT ON COLUMN ITV_NEW_APLCNT_INFO.REG_DT IS '등록일. 이 줄을 올린 때. 다시 올리면 지우고 새로 넣으므로 바뀐다(면접일이 지난 지원자의 줄은 그대로 둔다)';
COMMENT ON COLUMN ITV_NEW_APLCNT_INFO.UPD_ID IS '수정아이디. 지금은 늘 등록아이디와 같다(줄을 고치지 않고 지우고 새로 넣는다)';
COMMENT ON COLUMN ITV_NEW_APLCNT_INFO.UPD_DT IS '수정일. 지금은 늘 등록일과 같다';
COMMENT ON COLUMN ITV_NEW_APLCNT_INFO.DEL_YN IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지금은 늘 N: 다시 올리면 그 줄을 실제로 지우고 새로 넣는다(2026-12-15)';
-- 참조(제약 없음): ITV_NEW_APLCNT_INFO(RECRT_ID) -> ITV_NEW_RECRT_MST(RECRT_ID)

-- 학력사항
CREATE TABLE ITV_NEW_APLCNT_EDU (
  RECRT_ID          VARCHAR2(20 CHAR) NOT NULL,
  APLCNT_NO         VARCHAR2(20 CHAR) NOT NULL,
  SEQ               NUMBER(10) NOT NULL,
  EDU_LVL           VARCHAR2(30 CHAR),
  ADMS_YYYYMM       VARCHAR2(6 CHAR),
  GRDT_YYYYMM       VARCHAR2(6 CHAR),
  GRDT_STAT         VARCHAR2(20 CHAR),
  SCHL_CD           VARCHAR2(20 CHAR),
  SCHL_NM           VARCHAR2(100 CHAR),
  APLY_EDU_YN       VARCHAR2(1 CHAR),
  MAJOR_FIELD       VARCHAR2(50 CHAR),
  MAJOR_NM          VARCHAR2(100 CHAR),
  COLG_NM           VARCHAR2(100 CHAR),
  GPA_MAX           NUMBER(3,2),
  GPA_EARN          NUMBER(3,2),
  GPA_CONV          NUMBER(5,2),
  ACAD_NOTE         CLOB,
  GRAD_DTL_MAJOR    VARCHAR2(100 CHAR),
  GRAD_THESIS_TITLE VARCHAR2(300 CHAR),
  ADVSR             VARCHAR2(50 CHAR),
  ADVSR_ENC         VARCHAR2(300 CHAR),
  ADVSR_HASH        VARCHAR2(300 CHAR),
  REG_ID            VARCHAR2(75 CHAR) NOT NULL,
  REG_DT            TIMESTAMP NOT NULL,
  UPD_ID            VARCHAR2(75 CHAR) NOT NULL,
  UPD_DT            TIMESTAMP NOT NULL,
  DEL_YN            VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  CONSTRAINT PK_ITV_NEW_APLCNT_EDU PRIMARY KEY (RECRT_ID, APLCNT_NO, SEQ),
  CONSTRAINT CK_ITV_NEW_APLCNT_EDU_01 CHECK (DEL_YN IN ('Y', 'N')),
  CONSTRAINT CK_ITV_NEW_APLCNT_EDU_02 CHECK (APLY_EDU_YN IS NULL OR APLY_EDU_YN IN ('Y', 'N'))
);
CREATE INDEX IX_ITV_NEW_APLCNT_EDU_01 ON ITV_NEW_APLCNT_EDU (RECRT_ID, REG_DT);

COMMENT ON TABLE ITV_NEW_APLCNT_EDU IS '신입 학력사항. 지원자당 여러 줄(파일의 한 줄이 한 줄)';
COMMENT ON COLUMN ITV_NEW_APLCNT_EDU.RECRT_ID IS '채용 시즌 ID. → ITV_NEW_RECRT_MST.RECRT_ID';
COMMENT ON COLUMN ITV_NEW_APLCNT_EDU.APLCNT_NO IS '접수번호';
COMMENT ON COLUMN ITV_NEW_APLCNT_EDU.SEQ IS '순번. 파일의 "순서"(수상 · 활동은 "입력순서", 경력은 "경력입력순서") 값. 비었거나 그 지원자 안에서 겹치면 서버가 다음 번호를 매긴다';
COMMENT ON COLUMN ITV_NEW_APLCNT_EDU.EDU_LVL IS '학력';
COMMENT ON COLUMN ITV_NEW_APLCNT_EDU.ADMS_YYYYMM IS '입학년월. ''YYYYMM''';
COMMENT ON COLUMN ITV_NEW_APLCNT_EDU.GRDT_YYYYMM IS '졸업년월. ''YYYYMM''';
COMMENT ON COLUMN ITV_NEW_APLCNT_EDU.GRDT_STAT IS '졸업여부';
COMMENT ON COLUMN ITV_NEW_APLCNT_EDU.SCHL_CD IS '학교코드. 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다)';
COMMENT ON COLUMN ITV_NEW_APLCNT_EDU.SCHL_NM IS '학교명';
COMMENT ON COLUMN ITV_NEW_APLCNT_EDU.APLY_EDU_YN IS '지원학력여부. Y · N';
COMMENT ON COLUMN ITV_NEW_APLCNT_EDU.MAJOR_FIELD IS '전공계열';
COMMENT ON COLUMN ITV_NEW_APLCNT_EDU.MAJOR_NM IS '전공명';
COMMENT ON COLUMN ITV_NEW_APLCNT_EDU.COLG_NM IS '단과대학';
COMMENT ON COLUMN ITV_NEW_APLCNT_EDU.GPA_MAX IS '만점학점';
COMMENT ON COLUMN ITV_NEW_APLCNT_EDU.GPA_EARN IS '취득학점';
COMMENT ON COLUMN ITV_NEW_APLCNT_EDU.GPA_CONV IS '환산학점';
COMMENT ON COLUMN ITV_NEW_APLCNT_EDU.ACAD_NOTE IS '학업과정중특기사항. 고객 엑셀의 열 이름을 따른다(파일에 따라 "학업과정중특이사항"으로도 와서 둘 다 받는다. 실제 이름은 확인 필요)';
COMMENT ON COLUMN ITV_NEW_APLCNT_EDU.GRAD_DTL_MAJOR IS '석사이상세부전공';
COMMENT ON COLUMN ITV_NEW_APLCNT_EDU.GRAD_THESIS_TITLE IS '석사이상논문명';
COMMENT ON COLUMN ITV_NEW_APLCNT_EDU.ADVSR IS '지도교수';
COMMENT ON COLUMN ITV_NEW_APLCNT_EDU.ADVSR_ENC IS '지도교수 암호문. ADVSR 을 암호화한 값(열쇠가 있으면 되돌린다). 지금은 늘 NULL: 사내에서 암호화를 붙일 때 채우고, 그 뒤 평문 칸 ADVSR 을 지운다(2026-12-17)';
COMMENT ON COLUMN ITV_NEW_APLCNT_EDU.ADVSR_HASH IS '지도교수 해시. ADVSR 의 해시 값(되돌릴 수 없다). 같은 값을 찾을 때 쓴다. 지금은 늘 NULL: 사내에서 암호화를 붙일 때 채운다(2026-12-17)';
COMMENT ON COLUMN ITV_NEW_APLCNT_EDU.REG_ID IS '등록아이디. 이 줄을 올린 관리자의 녹스아이디. 다시 올리면 지우고 새로 넣으므로 바뀐다(면접일이 지난 지원자의 줄은 그대로 둔다). 견본은 SYSTEM';
COMMENT ON COLUMN ITV_NEW_APLCNT_EDU.REG_DT IS '등록일. 이 줄을 올린 때. 다시 올리면 지우고 새로 넣으므로 바뀐다(면접일이 지난 지원자의 줄은 그대로 둔다)';
COMMENT ON COLUMN ITV_NEW_APLCNT_EDU.UPD_ID IS '수정아이디. 지금은 늘 등록아이디와 같다(줄을 고치지 않고 지우고 새로 넣는다)';
COMMENT ON COLUMN ITV_NEW_APLCNT_EDU.UPD_DT IS '수정일. 지금은 늘 등록일과 같다';
COMMENT ON COLUMN ITV_NEW_APLCNT_EDU.DEL_YN IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지금은 늘 N: 다시 올리면 그 줄을 실제로 지우고 새로 넣는다(2026-12-15)';
-- 참조(제약 없음): ITV_NEW_APLCNT_EDU(RECRT_ID) -> ITV_NEW_RECRT_MST(RECRT_ID)

-- 입력과목
CREATE TABLE ITV_NEW_APLCNT_CRS (
  RECRT_ID    VARCHAR2(20 CHAR) NOT NULL,
  APLCNT_NO   VARCHAR2(20 CHAR) NOT NULL,
  SEQ         NUMBER(10) NOT NULL,
  CRS_TYPE    VARCHAR2(20 CHAR),
  SCHL_GRD    NUMBER(2),
  CRS_YYYY    NUMBER(4),
  SEM         VARCHAR2(10 CHAR),
  CRS_NM      VARCHAR2(100 CHAR),
  CRDT        NUMBER(3,1),
  GRD         VARCHAR2(5 CHAR),
  RMK         VARCHAR2(200 CHAR),
  SCHL_NM     VARCHAR2(100 CHAR),
  MAJOR_FIELD VARCHAR2(50 CHAR),
  MAJOR_NM    VARCHAR2(100 CHAR),
  REG_ID      VARCHAR2(75 CHAR) NOT NULL,
  REG_DT      TIMESTAMP NOT NULL,
  UPD_ID      VARCHAR2(75 CHAR) NOT NULL,
  UPD_DT      TIMESTAMP NOT NULL,
  DEL_YN      VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  CONSTRAINT PK_ITV_NEW_APLCNT_CRS PRIMARY KEY (RECRT_ID, APLCNT_NO, SEQ),
  CONSTRAINT CK_ITV_NEW_APLCNT_CRS_01 CHECK (DEL_YN IN ('Y', 'N'))
);
CREATE INDEX IX_ITV_NEW_APLCNT_CRS_01 ON ITV_NEW_APLCNT_CRS (RECRT_ID, REG_DT);

COMMENT ON TABLE ITV_NEW_APLCNT_CRS IS '신입 입력과목. 지원자당 여러 줄. 수강 과목과 학점 · 성적';
COMMENT ON COLUMN ITV_NEW_APLCNT_CRS.RECRT_ID IS '채용 시즌 ID. → ITV_NEW_RECRT_MST.RECRT_ID';
COMMENT ON COLUMN ITV_NEW_APLCNT_CRS.APLCNT_NO IS '접수번호';
COMMENT ON COLUMN ITV_NEW_APLCNT_CRS.SEQ IS '순번. 파일에 순서 열이 없어 지원자마다 파일의 줄 순서대로 1부터 매긴다';
COMMENT ON COLUMN ITV_NEW_APLCNT_CRS.CRS_TYPE IS '구분. 전공필수 · 전공선택 등';
COMMENT ON COLUMN ITV_NEW_APLCNT_CRS.SCHL_GRD IS '학년';
COMMENT ON COLUMN ITV_NEW_APLCNT_CRS.CRS_YYYY IS '수강년도';
COMMENT ON COLUMN ITV_NEW_APLCNT_CRS.SEM IS '학기';
COMMENT ON COLUMN ITV_NEW_APLCNT_CRS.CRS_NM IS '전공과목명';
COMMENT ON COLUMN ITV_NEW_APLCNT_CRS.CRDT IS '이수학점. 파일의 "취득학점" 열(예 3)';
COMMENT ON COLUMN ITV_NEW_APLCNT_CRS.GRD IS '성적. 파일의 "취득학점_1" 열(예 A+)';
COMMENT ON COLUMN ITV_NEW_APLCNT_CRS.RMK IS '비고';
COMMENT ON COLUMN ITV_NEW_APLCNT_CRS.SCHL_NM IS '학교';
COMMENT ON COLUMN ITV_NEW_APLCNT_CRS.MAJOR_FIELD IS '전공계열';
COMMENT ON COLUMN ITV_NEW_APLCNT_CRS.MAJOR_NM IS '전공';
COMMENT ON COLUMN ITV_NEW_APLCNT_CRS.REG_ID IS '등록아이디. 이 줄을 올린 관리자의 녹스아이디. 다시 올리면 지우고 새로 넣으므로 바뀐다(면접일이 지난 지원자의 줄은 그대로 둔다). 견본은 SYSTEM';
COMMENT ON COLUMN ITV_NEW_APLCNT_CRS.REG_DT IS '등록일. 이 줄을 올린 때. 다시 올리면 지우고 새로 넣으므로 바뀐다(면접일이 지난 지원자의 줄은 그대로 둔다)';
COMMENT ON COLUMN ITV_NEW_APLCNT_CRS.UPD_ID IS '수정아이디. 지금은 늘 등록아이디와 같다(줄을 고치지 않고 지우고 새로 넣는다)';
COMMENT ON COLUMN ITV_NEW_APLCNT_CRS.UPD_DT IS '수정일. 지금은 늘 등록일과 같다';
COMMENT ON COLUMN ITV_NEW_APLCNT_CRS.DEL_YN IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지금은 늘 N: 다시 올리면 그 줄을 실제로 지우고 새로 넣는다(2026-12-15)';
-- 참조(제약 없음): ITV_NEW_APLCNT_CRS(RECRT_ID) -> ITV_NEW_RECRT_MST(RECRT_ID)

-- 어학및자격사항
CREATE TABLE ITV_NEW_APLCNT_CERT (
  RECRT_ID  VARCHAR2(20 CHAR) NOT NULL,
  APLCNT_NO VARCHAR2(20 CHAR) NOT NULL,
  SEQ       NUMBER(10) NOT NULL,
  CTGR      VARCHAR2(20 CHAR),
  CERT_NM   VARCHAR2(100 CHAR),
  CERT_GRD  VARCHAR2(30 CHAR),
  SCORE     NUMBER(6,1),
  MAX_SCORE NUMBER(6,1),
  ACQ_DT    TIMESTAMP,
  CERT_NO   VARCHAR2(50 CHAR),
  TEST_LOC  VARCHAR2(100 CHAR),
  REG_ID    VARCHAR2(75 CHAR) NOT NULL,
  REG_DT    TIMESTAMP NOT NULL,
  UPD_ID    VARCHAR2(75 CHAR) NOT NULL,
  UPD_DT    TIMESTAMP NOT NULL,
  DEL_YN    VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  CONSTRAINT PK_ITV_NEW_APLCNT_CERT PRIMARY KEY (RECRT_ID, APLCNT_NO, SEQ),
  CONSTRAINT CK_ITV_NEW_APLCNT_CERT_01 CHECK (DEL_YN IN ('Y', 'N'))
);
CREATE INDEX IX_ITV_NEW_APLCNT_CERT_01 ON ITV_NEW_APLCNT_CERT (RECRT_ID, REG_DT);

COMMENT ON TABLE ITV_NEW_APLCNT_CERT IS '신입 어학및자격사항. 지원자당 여러 줄';
COMMENT ON COLUMN ITV_NEW_APLCNT_CERT.RECRT_ID IS '채용 시즌 ID. → ITV_NEW_RECRT_MST.RECRT_ID';
COMMENT ON COLUMN ITV_NEW_APLCNT_CERT.APLCNT_NO IS '접수번호';
COMMENT ON COLUMN ITV_NEW_APLCNT_CERT.SEQ IS '순번. 파일에 순서 열이 없어 지원자마다 파일의 줄 순서대로 1부터 매긴다';
COMMENT ON COLUMN ITV_NEW_APLCNT_CERT.CTGR IS '구분값. 파일의 "구분값"(또는 "GBN") 열. 값이 어학이면 사전 리포트의 이력에 어학, 아니면 자격으로 보인다(열의 뜻은 확인 필요)';
COMMENT ON COLUMN ITV_NEW_APLCNT_CERT.CERT_NM IS '자격종류';
COMMENT ON COLUMN ITV_NEW_APLCNT_CERT.CERT_GRD IS '자격등급';
COMMENT ON COLUMN ITV_NEW_APLCNT_CERT.SCORE IS '자격취득점수';
COMMENT ON COLUMN ITV_NEW_APLCNT_CERT.MAX_SCORE IS '자격만점';
COMMENT ON COLUMN ITV_NEW_APLCNT_CERT.ACQ_DT IS '취득일자';
COMMENT ON COLUMN ITV_NEW_APLCNT_CERT.CERT_NO IS '취득번호. 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다)';
COMMENT ON COLUMN ITV_NEW_APLCNT_CERT.TEST_LOC IS '응시장소. 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다)';
COMMENT ON COLUMN ITV_NEW_APLCNT_CERT.REG_ID IS '등록아이디. 이 줄을 올린 관리자의 녹스아이디. 다시 올리면 지우고 새로 넣으므로 바뀐다(면접일이 지난 지원자의 줄은 그대로 둔다). 견본은 SYSTEM';
COMMENT ON COLUMN ITV_NEW_APLCNT_CERT.REG_DT IS '등록일. 이 줄을 올린 때. 다시 올리면 지우고 새로 넣으므로 바뀐다(면접일이 지난 지원자의 줄은 그대로 둔다)';
COMMENT ON COLUMN ITV_NEW_APLCNT_CERT.UPD_ID IS '수정아이디. 지금은 늘 등록아이디와 같다(줄을 고치지 않고 지우고 새로 넣는다)';
COMMENT ON COLUMN ITV_NEW_APLCNT_CERT.UPD_DT IS '수정일. 지금은 늘 등록일과 같다';
COMMENT ON COLUMN ITV_NEW_APLCNT_CERT.DEL_YN IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지금은 늘 N: 다시 올리면 그 줄을 실제로 지우고 새로 넣는다(2026-12-15)';
-- 참조(제약 없음): ITV_NEW_APLCNT_CERT(RECRT_ID) -> ITV_NEW_RECRT_MST(RECRT_ID)

-- 수상경력
CREATE TABLE ITV_NEW_APLCNT_AWD (
  RECRT_ID   VARCHAR2(20 CHAR) NOT NULL,
  APLCNT_NO  VARCHAR2(20 CHAR) NOT NULL,
  SEQ        NUMBER(10) NOT NULL,
  AWD_TYPE   VARCHAR2(20 CHAR),
  AWD_YYYYMM VARCHAR2(6 CHAR),
  AWD_NM     VARCHAR2(200 CHAR),
  AWD_ORG    VARCHAR2(100 CHAR),
  AWD_DTL    CLOB,
  REG_ID     VARCHAR2(75 CHAR) NOT NULL,
  REG_DT     TIMESTAMP NOT NULL,
  UPD_ID     VARCHAR2(75 CHAR) NOT NULL,
  UPD_DT     TIMESTAMP NOT NULL,
  DEL_YN     VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  CONSTRAINT PK_ITV_NEW_APLCNT_AWD PRIMARY KEY (RECRT_ID, APLCNT_NO, SEQ),
  CONSTRAINT CK_ITV_NEW_APLCNT_AWD_01 CHECK (DEL_YN IN ('Y', 'N'))
);
CREATE INDEX IX_ITV_NEW_APLCNT_AWD_01 ON ITV_NEW_APLCNT_AWD (RECRT_ID, REG_DT);

COMMENT ON TABLE ITV_NEW_APLCNT_AWD IS '신입 수상경력. 지원자당 여러 줄';
COMMENT ON COLUMN ITV_NEW_APLCNT_AWD.RECRT_ID IS '채용 시즌 ID. → ITV_NEW_RECRT_MST.RECRT_ID';
COMMENT ON COLUMN ITV_NEW_APLCNT_AWD.APLCNT_NO IS '접수번호';
COMMENT ON COLUMN ITV_NEW_APLCNT_AWD.SEQ IS '순번. 파일의 "순서"(수상 · 활동은 "입력순서", 경력은 "경력입력순서") 값. 비었거나 그 지원자 안에서 겹치면 서버가 다음 번호를 매긴다';
COMMENT ON COLUMN ITV_NEW_APLCNT_AWD.AWD_TYPE IS '구분';
COMMENT ON COLUMN ITV_NEW_APLCNT_AWD.AWD_YYYYMM IS '수상년월. ''YYYYMM''';
COMMENT ON COLUMN ITV_NEW_APLCNT_AWD.AWD_NM IS '수상명';
COMMENT ON COLUMN ITV_NEW_APLCNT_AWD.AWD_ORG IS '수상단체';
COMMENT ON COLUMN ITV_NEW_APLCNT_AWD.AWD_DTL IS '수상상세설명';
COMMENT ON COLUMN ITV_NEW_APLCNT_AWD.REG_ID IS '등록아이디. 이 줄을 올린 관리자의 녹스아이디. 다시 올리면 지우고 새로 넣으므로 바뀐다(면접일이 지난 지원자의 줄은 그대로 둔다). 견본은 SYSTEM';
COMMENT ON COLUMN ITV_NEW_APLCNT_AWD.REG_DT IS '등록일. 이 줄을 올린 때. 다시 올리면 지우고 새로 넣으므로 바뀐다(면접일이 지난 지원자의 줄은 그대로 둔다)';
COMMENT ON COLUMN ITV_NEW_APLCNT_AWD.UPD_ID IS '수정아이디. 지금은 늘 등록아이디와 같다(줄을 고치지 않고 지우고 새로 넣는다)';
COMMENT ON COLUMN ITV_NEW_APLCNT_AWD.UPD_DT IS '수정일. 지금은 늘 등록일과 같다';
COMMENT ON COLUMN ITV_NEW_APLCNT_AWD.DEL_YN IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지금은 늘 N: 다시 올리면 그 줄을 실제로 지우고 새로 넣는다(2026-12-15)';
-- 참조(제약 없음): ITV_NEW_APLCNT_AWD(RECRT_ID) -> ITV_NEW_RECRT_MST(RECRT_ID)

-- 대내외활동
CREATE TABLE ITV_NEW_APLCNT_ACT (
  RECRT_ID    VARCHAR2(20 CHAR) NOT NULL,
  APLCNT_NO   VARCHAR2(20 CHAR) NOT NULL,
  SEQ         NUMBER(10) NOT NULL,
  CTGR_CD     VARCHAR2(20 CHAR),
  CTGR        VARCHAR2(20 CHAR),
  ACT_TYPE    VARCHAR2(30 CHAR),
  STRT_YYYYMM VARCHAR2(6 CHAR),
  END_YYYYMM  VARCHAR2(6 CHAR),
  ACT_NM      VARCHAR2(200 CHAR),
  ACT_DTL     CLOB,
  REG_ID      VARCHAR2(75 CHAR) NOT NULL,
  REG_DT      TIMESTAMP NOT NULL,
  UPD_ID      VARCHAR2(75 CHAR) NOT NULL,
  UPD_DT      TIMESTAMP NOT NULL,
  DEL_YN      VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  CONSTRAINT PK_ITV_NEW_APLCNT_ACT PRIMARY KEY (RECRT_ID, APLCNT_NO, SEQ),
  CONSTRAINT CK_ITV_NEW_APLCNT_ACT_01 CHECK (DEL_YN IN ('Y', 'N'))
);
CREATE INDEX IX_ITV_NEW_APLCNT_ACT_01 ON ITV_NEW_APLCNT_ACT (RECRT_ID, REG_DT);

COMMENT ON TABLE ITV_NEW_APLCNT_ACT IS '신입 대내외활동. 지원자당 여러 줄';
COMMENT ON COLUMN ITV_NEW_APLCNT_ACT.RECRT_ID IS '채용 시즌 ID. → ITV_NEW_RECRT_MST.RECRT_ID';
COMMENT ON COLUMN ITV_NEW_APLCNT_ACT.APLCNT_NO IS '접수번호';
COMMENT ON COLUMN ITV_NEW_APLCNT_ACT.SEQ IS '순번. 파일의 "순서"(수상 · 활동은 "입력순서", 경력은 "경력입력순서") 값. 비었거나 그 지원자 안에서 겹치면 서버가 다음 번호를 매긴다';
COMMENT ON COLUMN ITV_NEW_APLCNT_ACT.CTGR_CD IS '구분코드. 파일의 GBNCD 열. 구분의 코드로 본다(확인 필요). 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다)';
COMMENT ON COLUMN ITV_NEW_APLCNT_ACT.CTGR IS '구분';
COMMENT ON COLUMN ITV_NEW_APLCNT_ACT.ACT_TYPE IS '활동구분';
COMMENT ON COLUMN ITV_NEW_APLCNT_ACT.STRT_YYYYMM IS '시작년월. ''YYYYMM''';
COMMENT ON COLUMN ITV_NEW_APLCNT_ACT.END_YYYYMM IS '종료년월. ''YYYYMM''';
COMMENT ON COLUMN ITV_NEW_APLCNT_ACT.ACT_NM IS '활동명';
COMMENT ON COLUMN ITV_NEW_APLCNT_ACT.ACT_DTL IS '활동상세설명';
COMMENT ON COLUMN ITV_NEW_APLCNT_ACT.REG_ID IS '등록아이디. 이 줄을 올린 관리자의 녹스아이디. 다시 올리면 지우고 새로 넣으므로 바뀐다(면접일이 지난 지원자의 줄은 그대로 둔다). 견본은 SYSTEM';
COMMENT ON COLUMN ITV_NEW_APLCNT_ACT.REG_DT IS '등록일. 이 줄을 올린 때. 다시 올리면 지우고 새로 넣으므로 바뀐다(면접일이 지난 지원자의 줄은 그대로 둔다)';
COMMENT ON COLUMN ITV_NEW_APLCNT_ACT.UPD_ID IS '수정아이디. 지금은 늘 등록아이디와 같다(줄을 고치지 않고 지우고 새로 넣는다)';
COMMENT ON COLUMN ITV_NEW_APLCNT_ACT.UPD_DT IS '수정일. 지금은 늘 등록일과 같다';
COMMENT ON COLUMN ITV_NEW_APLCNT_ACT.DEL_YN IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지금은 늘 N: 다시 올리면 그 줄을 실제로 지우고 새로 넣는다(2026-12-15)';
-- 참조(제약 없음): ITV_NEW_APLCNT_ACT(RECRT_ID) -> ITV_NEW_RECRT_MST(RECRT_ID)

-- 경력사항
CREATE TABLE ITV_NEW_APLCNT_CARR (
  RECRT_ID    VARCHAR2(20 CHAR) NOT NULL,
  APLCNT_NO   VARCHAR2(20 CHAR) NOT NULL,
  SEQ         NUMBER(10) NOT NULL,
  CMPNY_NM    VARCHAR2(100 CHAR),
  EMPL_YN     VARCHAR2(1 CHAR),
  ENTR_YYYYMM VARCHAR2(6 CHAR),
  RETR_YYYYMM VARCHAR2(6 CHAR),
  DEPT        VARCHAR2(100 CHAR),
  POS         VARCHAR2(50 CHAR),
  JOB_DUTY    VARCHAR2(100 CHAR),
  LOC         VARCHAR2(100 CHAR),
  INTERN_YN   VARCHAR2(1 CHAR),
  CARR_DTL    CLOB,
  REG_ID      VARCHAR2(75 CHAR) NOT NULL,
  REG_DT      TIMESTAMP NOT NULL,
  UPD_ID      VARCHAR2(75 CHAR) NOT NULL,
  UPD_DT      TIMESTAMP NOT NULL,
  DEL_YN      VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  CONSTRAINT PK_ITV_NEW_APLCNT_CARR PRIMARY KEY (RECRT_ID, APLCNT_NO, SEQ),
  CONSTRAINT CK_ITV_NEW_APLCNT_CARR_01 CHECK (DEL_YN IN ('Y', 'N')),
  CONSTRAINT CK_ITV_NEW_APLCNT_CARR_02 CHECK (EMPL_YN IS NULL OR EMPL_YN IN ('Y', 'N')),
  CONSTRAINT CK_ITV_NEW_APLCNT_CARR_03 CHECK (INTERN_YN IS NULL OR INTERN_YN IN ('Y', 'N'))
);
CREATE INDEX IX_ITV_NEW_APLCNT_CARR_01 ON ITV_NEW_APLCNT_CARR (RECRT_ID, REG_DT);

COMMENT ON TABLE ITV_NEW_APLCNT_CARR IS '신입 경력사항. 지원자당 여러 줄. 인턴 · 재직 경력(경력 채용의 근무경력 표와 다른 표다)';
COMMENT ON COLUMN ITV_NEW_APLCNT_CARR.RECRT_ID IS '채용 시즌 ID. → ITV_NEW_RECRT_MST.RECRT_ID';
COMMENT ON COLUMN ITV_NEW_APLCNT_CARR.APLCNT_NO IS '접수번호';
COMMENT ON COLUMN ITV_NEW_APLCNT_CARR.SEQ IS '순번. 파일의 "순서"(수상 · 활동은 "입력순서", 경력은 "경력입력순서") 값. 비었거나 그 지원자 안에서 겹치면 서버가 다음 번호를 매긴다';
COMMENT ON COLUMN ITV_NEW_APLCNT_CARR.CMPNY_NM IS '근무처';
COMMENT ON COLUMN ITV_NEW_APLCNT_CARR.EMPL_YN IS '재직여부. Y · N';
COMMENT ON COLUMN ITV_NEW_APLCNT_CARR.ENTR_YYYYMM IS '입사년월. ''YYYYMM''';
COMMENT ON COLUMN ITV_NEW_APLCNT_CARR.RETR_YYYYMM IS '퇴직년월. ''YYYYMM''. 재직 중이면 NULL';
COMMENT ON COLUMN ITV_NEW_APLCNT_CARR.DEPT IS '부서명';
COMMENT ON COLUMN ITV_NEW_APLCNT_CARR.POS IS '직위';
COMMENT ON COLUMN ITV_NEW_APLCNT_CARR.JOB_DUTY IS '직무';
COMMENT ON COLUMN ITV_NEW_APLCNT_CARR.LOC IS '소재지. 엑셀 파일의 내용을 우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다)';
COMMENT ON COLUMN ITV_NEW_APLCNT_CARR.INTERN_YN IS '인턴여부. Y · N';
COMMENT ON COLUMN ITV_NEW_APLCNT_CARR.CARR_DTL IS '경력상세설명';
COMMENT ON COLUMN ITV_NEW_APLCNT_CARR.REG_ID IS '등록아이디. 이 줄을 올린 관리자의 녹스아이디. 다시 올리면 지우고 새로 넣으므로 바뀐다(면접일이 지난 지원자의 줄은 그대로 둔다). 견본은 SYSTEM';
COMMENT ON COLUMN ITV_NEW_APLCNT_CARR.REG_DT IS '등록일. 이 줄을 올린 때. 다시 올리면 지우고 새로 넣으므로 바뀐다(면접일이 지난 지원자의 줄은 그대로 둔다)';
COMMENT ON COLUMN ITV_NEW_APLCNT_CARR.UPD_ID IS '수정아이디. 지금은 늘 등록아이디와 같다(줄을 고치지 않고 지우고 새로 넣는다)';
COMMENT ON COLUMN ITV_NEW_APLCNT_CARR.UPD_DT IS '수정일. 지금은 늘 등록일과 같다';
COMMENT ON COLUMN ITV_NEW_APLCNT_CARR.DEL_YN IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지금은 늘 N: 다시 올리면 그 줄을 실제로 지우고 새로 넣는다(2026-12-15)';
-- 참조(제약 없음): ITV_NEW_APLCNT_CARR(RECRT_ID) -> ITV_NEW_RECRT_MST(RECRT_ID)

-- 에세이
CREATE TABLE ITV_NEW_APLCNT_ESSAY (
  RECRT_ID      VARCHAR2(20 CHAR) NOT NULL,
  APLCNT_NO     VARCHAR2(20 CHAR) NOT NULL,
  ESSAY_TOPIC_1 VARCHAR2(500 CHAR),
  ESSAY_1       CLOB,
  ESSAY_TOPIC_2 VARCHAR2(500 CHAR),
  ESSAY_2       CLOB,
  ESSAY_TOPIC_3 VARCHAR2(500 CHAR),
  ESSAY_3       CLOB,
  ESSAY_TOPIC_4 VARCHAR2(500 CHAR),
  ESSAY_4       CLOB,
  REG_ID        VARCHAR2(75 CHAR) NOT NULL,
  REG_DT        TIMESTAMP NOT NULL,
  UPD_ID        VARCHAR2(75 CHAR) NOT NULL,
  UPD_DT        TIMESTAMP NOT NULL,
  DEL_YN        VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  CONSTRAINT PK_ITV_NEW_APLCNT_ESSAY PRIMARY KEY (RECRT_ID, APLCNT_NO),
  CONSTRAINT CK_ITV_NEW_APLCNT_ESSAY_01 CHECK (DEL_YN IN ('Y', 'N'))
);
CREATE INDEX IX_ITV_NEW_APLCNT_ESSAY_01 ON ITV_NEW_APLCNT_ESSAY (RECRT_ID, REG_DT);

COMMENT ON TABLE ITV_NEW_APLCNT_ESSAY IS '신입 에세이. 지원자당 한 줄. 주제 넷과 에세이 넷';
COMMENT ON COLUMN ITV_NEW_APLCNT_ESSAY.RECRT_ID IS '채용 시즌 ID. → ITV_NEW_RECRT_MST.RECRT_ID';
COMMENT ON COLUMN ITV_NEW_APLCNT_ESSAY.APLCNT_NO IS '접수번호';
COMMENT ON COLUMN ITV_NEW_APLCNT_ESSAY.ESSAY_TOPIC_1 IS '에세이주제1';
COMMENT ON COLUMN ITV_NEW_APLCNT_ESSAY.ESSAY_1 IS '에세이1';
COMMENT ON COLUMN ITV_NEW_APLCNT_ESSAY.ESSAY_TOPIC_2 IS '에세이주제2';
COMMENT ON COLUMN ITV_NEW_APLCNT_ESSAY.ESSAY_2 IS '에세이2';
COMMENT ON COLUMN ITV_NEW_APLCNT_ESSAY.ESSAY_TOPIC_3 IS '에세이주제3';
COMMENT ON COLUMN ITV_NEW_APLCNT_ESSAY.ESSAY_3 IS '에세이3';
COMMENT ON COLUMN ITV_NEW_APLCNT_ESSAY.ESSAY_TOPIC_4 IS '에세이주제4';
COMMENT ON COLUMN ITV_NEW_APLCNT_ESSAY.ESSAY_4 IS '에세이4';
COMMENT ON COLUMN ITV_NEW_APLCNT_ESSAY.REG_ID IS '등록아이디. 이 줄을 올린 관리자의 녹스아이디. 다시 올리면 지우고 새로 넣으므로 바뀐다(면접일이 지난 지원자의 줄은 그대로 둔다). 견본은 SYSTEM';
COMMENT ON COLUMN ITV_NEW_APLCNT_ESSAY.REG_DT IS '등록일. 이 줄을 올린 때. 다시 올리면 지우고 새로 넣으므로 바뀐다(면접일이 지난 지원자의 줄은 그대로 둔다)';
COMMENT ON COLUMN ITV_NEW_APLCNT_ESSAY.UPD_ID IS '수정아이디. 지금은 늘 등록아이디와 같다(줄을 고치지 않고 지우고 새로 넣는다)';
COMMENT ON COLUMN ITV_NEW_APLCNT_ESSAY.UPD_DT IS '수정일. 지금은 늘 등록일과 같다';
COMMENT ON COLUMN ITV_NEW_APLCNT_ESSAY.DEL_YN IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지금은 늘 N: 다시 올리면 그 줄을 실제로 지우고 새로 넣는다(2026-12-15)';
-- 참조(제약 없음): ITV_NEW_APLCNT_ESSAY(RECRT_ID) -> ITV_NEW_RECRT_MST(RECRT_ID)
