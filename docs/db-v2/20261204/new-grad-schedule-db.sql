-- 새 구상(docs/20261204/new-grad-schedule-db.md)의 신입 면접 일정 표 3개. Oracle 19c.
-- tools/db/build-newgrad-schedule-20261204.js 가 만든다. 손으로 고치지 않는다.
-- 채용 시즌(ITV_NEW_RECRT_MST)은 new-grad-db.sql 이 먼저 만든다.
-- 2026-12-19 손으로 바꿈(사용자 결정): 계정(녹스아이디)이 들어가는 칸을 사용자 ID 로 — EMP_NO → USR_ID, MAIN_INTVR_EMP_NO → MAIN_INTVR_ID, RECRTR_EMP_NO → RECRTR_ID. 면접위원 표의 KNOX_ID(USR_ID 와 같은 값)는 지웠다.

-- 평가위원조
CREATE TABLE ITV_NEW_INTVR_GRP (
  RECRT_ID     VARCHAR2(20 CHAR) NOT NULL,
  INTV_TYPE_CD VARCHAR2(30 CHAR) NOT NULL,
  GRP_CD       VARCHAR2(30 CHAR) NOT NULL,
  INTV_DT      TIMESTAMP,
  REG_ID       VARCHAR2(75 CHAR) NOT NULL,
  REG_DT       TIMESTAMP NOT NULL,
  UPD_ID       VARCHAR2(75 CHAR) NOT NULL,
  UPD_DT       TIMESTAMP NOT NULL,
  DEL_YN       VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  CONSTRAINT PK_ITV_NEW_INTVR_GRP PRIMARY KEY (RECRT_ID, INTV_TYPE_CD, GRP_CD),
  CONSTRAINT CK_ITV_NEW_INTVR_GRP_01 CHECK (DEL_YN IN ('Y', 'N')),
  CONSTRAINT CK_ITV_NEW_INTVR_GRP_02 CHECK (INTV_TYPE_CD IN ('PERSONALITY', 'JOB'))
);
COMMENT ON TABLE ITV_NEW_INTVR_GRP IS '평가위원조. 시즌 · 면접 종류마다 조 하나가 한 줄(면접일). 일정 파일을 올릴 때 생긴다';
COMMENT ON COLUMN ITV_NEW_INTVR_GRP.RECRT_ID IS '채용 시즌 ID. → ITV_NEW_RECRT_MST.RECRT_ID(new-grad-db.md 3.1)';
COMMENT ON COLUMN ITV_NEW_INTVR_GRP.INTV_TYPE_CD IS '면접 종류 코드. PERSONALITY(임원면접) · JOB(기술면접). 파일 안의 열이 아니라 올릴 때 고른 값이 정한다(2026-12-03 결정. 2026-12-21 부터 파일마다 고른다)';
COMMENT ON COLUMN ITV_NEW_INTVR_GRP.GRP_CD IS '평가위원조 코드. 같은 시즌 · 같은 면접 종류 안에서 겹치지 않는다(인성 A1과 직무 A1은 다른 조)';
COMMENT ON COLUMN ITV_NEW_INTVR_GRP.INTV_DT IS '면접일. 그날 00:00. 지원자 일정 파일의 면접일자에서 정한다. 면접위원 파일만 들어와 아직 모르면 NULL';
COMMENT ON COLUMN ITV_NEW_INTVR_GRP.REG_ID IS '등록아이디. 넣은 관리자의 녹스아이디. 시스템이 넣으면 SYSTEM';
COMMENT ON COLUMN ITV_NEW_INTVR_GRP.REG_DT IS '등록일. 넣은 때';
COMMENT ON COLUMN ITV_NEW_INTVR_GRP.UPD_ID IS '수정아이디. 마지막으로 고친 관리자의 녹스아이디. 처음 넣을 때는 등록아이디와 같다. 시스템이 고치면 SYSTEM';
COMMENT ON COLUMN ITV_NEW_INTVR_GRP.UPD_DT IS '수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다. 조의 지원자 · 면접위원 줄이 바뀔 때에도 고친다(화면이 그사이 다른 사람이 고쳤는지 볼 때 쓴다)';
COMMENT ON COLUMN ITV_NEW_INTVR_GRP.DEL_YN IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값)';
-- 참조(제약 없음): ITV_NEW_INTVR_GRP(RECRT_ID) -> ITV_NEW_RECRT_MST(RECRT_ID)

-- 지원자 일정
CREATE TABLE ITV_NEW_APLCNT_SCHD (
  RECRT_ID       VARCHAR2(20 CHAR) NOT NULL,
  INTV_TYPE_CD   VARCHAR2(30 CHAR) NOT NULL,
  APLCNT_NO      VARCHAR2(20 CHAR) NOT NULL,
  GRP_CD         VARCHAR2(30 CHAR) NOT NULL,
  INTV_SEQ       NUMBER(5) NOT NULL,
  TIME_SLOT      VARCHAR2(10 CHAR),
  FILE_APLCNT_NM VARCHAR2(50 CHAR),
  FILE_APLCNT_NM_ENC VARCHAR2(300 CHAR),
  FILE_APLCNT_NM_HASH VARCHAR2(300 CHAR),
  REG_ID         VARCHAR2(75 CHAR) NOT NULL,
  REG_DT         TIMESTAMP NOT NULL,
  UPD_ID         VARCHAR2(75 CHAR) NOT NULL,
  UPD_DT         TIMESTAMP NOT NULL,
  DEL_YN         VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  CONSTRAINT PK_ITV_NEW_APLCNT_SCHD PRIMARY KEY (RECRT_ID, INTV_TYPE_CD, APLCNT_NO),
  CONSTRAINT CK_ITV_NEW_APLCNT_SCHD_01 CHECK (DEL_YN IN ('Y', 'N')),
  CONSTRAINT CK_ITV_NEW_APLCNT_SCHD_02 CHECK (INTV_TYPE_CD IN ('PERSONALITY', 'JOB')),
  CONSTRAINT CK_ITV_NEW_APLCNT_SCHD_03 CHECK (TIME_SLOT IS NULL OR TIME_SLOT IN ('오전', '오후'))
);
COMMENT ON TABLE ITV_NEW_APLCNT_SCHD IS '신입 지원자 일정. 시즌 · 면접 종류마다 지원자 한 명이 한 줄. 어느 조의 몇 번째인가';
COMMENT ON COLUMN ITV_NEW_APLCNT_SCHD.RECRT_ID IS '채용 시즌 ID. → ITV_NEW_RECRT_MST.RECRT_ID(new-grad-db.md 3.1)';
COMMENT ON COLUMN ITV_NEW_APLCNT_SCHD.INTV_TYPE_CD IS '면접 종류 코드. PERSONALITY(임원면접) · JOB(기술면접). 파일 안의 열이 아니라 올릴 때 고른 값이 정한다(2026-12-03 결정. 2026-12-21 부터 파일마다 고른다)';
COMMENT ON COLUMN ITV_NEW_APLCNT_SCHD.APLCNT_NO IS '접수번호. 같은 시즌 · 같은 면접 종류 안에서 겹치지 않는다(지원자는 면접 종류마다 한 조)';
COMMENT ON COLUMN ITV_NEW_APLCNT_SCHD.GRP_CD IS '평가위원조 코드';
COMMENT ON COLUMN ITV_NEW_APLCNT_SCHD.INTV_SEQ IS '조 안의 순번. 1부터. 파일의 "평가조" 열로 읽는다(열의 뜻은 확인 필요). 화면에서 조를 고치면 서버가 1부터 다시 매긴다';
COMMENT ON COLUMN ITV_NEW_APLCNT_SCHD.TIME_SLOT IS '시간. 파일의 "시간" 열 글자 "오전" · "오후" 그대로. 다른 글자면 파일을 받지 않는다(400 TIME_SLOT_INVALID). 빈 칸은 NULL. 화면에는 내지 않고 엑셀로 돌려줄 때 쓴다';
COMMENT ON COLUMN ITV_NEW_APLCNT_SCHD.FILE_APLCNT_NM IS '파일에 적힌 이름. 신입 지원자 표에 그 접수번호가 없을 때만 화면 · 내려받는 엑셀에 쓴다. 조 고치기로 넣은 지원자는 NULL';
COMMENT ON COLUMN ITV_NEW_APLCNT_SCHD.FILE_APLCNT_NM_ENC IS '파일에 적힌 이름 암호문. FILE_APLCNT_NM 을 암호화한 값(열쇠가 있으면 되돌린다). 지금은 늘 NULL: 사내에서 암호화를 붙일 때 채우고, 그 뒤 평문 칸 FILE_APLCNT_NM 을 지운다(2026-12-17)';
COMMENT ON COLUMN ITV_NEW_APLCNT_SCHD.FILE_APLCNT_NM_HASH IS '파일에 적힌 이름 해시. FILE_APLCNT_NM 의 해시 값(되돌릴 수 없다). 같은 값을 찾을 때 쓴다. 지금은 늘 NULL: 사내에서 암호화를 붙일 때 채운다(2026-12-17)';
COMMENT ON COLUMN ITV_NEW_APLCNT_SCHD.REG_ID IS '등록아이디. 넣은 관리자의 녹스아이디. 시스템이 넣으면 SYSTEM';
COMMENT ON COLUMN ITV_NEW_APLCNT_SCHD.REG_DT IS '등록일. 넣은 때';
COMMENT ON COLUMN ITV_NEW_APLCNT_SCHD.UPD_ID IS '수정아이디. 마지막으로 고친 관리자의 녹스아이디. 처음 넣을 때는 등록아이디와 같다. 시스템이 고치면 SYSTEM';
COMMENT ON COLUMN ITV_NEW_APLCNT_SCHD.UPD_DT IS '수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다';
COMMENT ON COLUMN ITV_NEW_APLCNT_SCHD.DEL_YN IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값)';
-- 참조(제약 없음): ITV_NEW_APLCNT_SCHD(RECRT_ID) -> ITV_NEW_RECRT_MST(RECRT_ID)

-- 면접위원 일정
CREATE TABLE ITV_NEW_INTVR_SCHD (
  RECRT_ID     VARCHAR2(20 CHAR) NOT NULL,
  INTV_TYPE_CD VARCHAR2(30 CHAR) NOT NULL,
  GRP_CD       VARCHAR2(30 CHAR) NOT NULL,
  USR_ID       VARCHAR2(75 CHAR) NOT NULL,
  ATND_YN      VARCHAR2(1 CHAR),
  LAST_ATND_DT TIMESTAMP,
  REG_ID       VARCHAR2(75 CHAR) NOT NULL,
  REG_DT       TIMESTAMP NOT NULL,
  UPD_ID       VARCHAR2(75 CHAR) NOT NULL,
  UPD_DT       TIMESTAMP NOT NULL,
  DEL_YN       VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  CONSTRAINT PK_ITV_NEW_INTVR_SCHD PRIMARY KEY (RECRT_ID, INTV_TYPE_CD, GRP_CD, USR_ID),
  CONSTRAINT CK_ITV_NEW_INTVR_SCHD_01 CHECK (DEL_YN IN ('Y', 'N')),
  CONSTRAINT CK_ITV_NEW_INTVR_SCHD_02 CHECK (INTV_TYPE_CD IN ('PERSONALITY', 'JOB')),
  CONSTRAINT CK_ITV_NEW_INTVR_SCHD_03 CHECK (ATND_YN = 'Y')
);
COMMENT ON TABLE ITV_NEW_INTVR_SCHD IS '신입 면접위원 일정. 조마다 면접위원 한 명이 한 줄. 면접위원 권한의 근거다';
COMMENT ON COLUMN ITV_NEW_INTVR_SCHD.RECRT_ID IS '채용 시즌 ID. → ITV_NEW_RECRT_MST.RECRT_ID(new-grad-db.md 3.1)';
COMMENT ON COLUMN ITV_NEW_INTVR_SCHD.INTV_TYPE_CD IS '면접 종류 코드. PERSONALITY(임원면접) · JOB(기술면접). 파일 안의 열이 아니라 올릴 때 고른 값이 정한다(2026-12-03 결정. 2026-12-21 부터 파일마다 고른다)';
COMMENT ON COLUMN ITV_NEW_INTVR_SCHD.GRP_CD IS '평가위원조 코드';
COMMENT ON COLUMN ITV_NEW_INTVR_SCHD.USR_ID IS '면접위원 녹스아이디. 사내 유저 표 USERS.KNOX_ID 의 값(외래 키 없음)';
COMMENT ON COLUMN ITV_NEW_INTVR_SCHD.ATND_YN IS '참석 여부. Y = 면접위원이 면접일에 조 면접 화면에 들어왔다(서버가 저절로 넣는다). 비어 있으면 아직 들어오지 않은 것이다. 불참이라는 뜻이 아니고 N 은 쓰지 않는다. 일정을 다시 받아도 남는 사람은 그대로 두고, 면접 날짜가 바뀌면 비운다';
COMMENT ON COLUMN ITV_NEW_INTVR_SCHD.LAST_ATND_DT IS '마지막 참석 일시. 참석(ATND_YN = Y)한 면접위원의 화면이 면접일에 조 면접 화면에서 마지막으로 "지금 있다"고 알린 때(2026-12-18. 화면이 20초쯤마다 알린다). 이때부터 정해 둔 시간(기본 60초) 안이면 화면에 접속 중으로 보인다. 조(시즌 × 면접 종류 × 조)마다 따로다. 참석이 비어 있으면 이 칸도 비어 있다. 이 칸만 바꿀 때는 수정아이디 · 수정일을 바꾸지 않는다. 일정을 고쳐도 남는 사람의 값은 그대로 두고, 면접 날짜가 바뀌면 참석과 함께 비운다';
COMMENT ON COLUMN ITV_NEW_INTVR_SCHD.REG_ID IS '등록아이디. 넣은 관리자의 녹스아이디. 시스템이 넣으면 SYSTEM';
COMMENT ON COLUMN ITV_NEW_INTVR_SCHD.REG_DT IS '등록일. 넣은 때';
COMMENT ON COLUMN ITV_NEW_INTVR_SCHD.UPD_ID IS '수정아이디. 마지막으로 고친 관리자의 녹스아이디(참석이 기록되면 그 면접위원의 녹스아이디). 처음 넣을 때는 등록아이디와 같다. 시스템이 고치면 SYSTEM';
COMMENT ON COLUMN ITV_NEW_INTVR_SCHD.UPD_DT IS '수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다';
COMMENT ON COLUMN ITV_NEW_INTVR_SCHD.DEL_YN IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값)';
-- 참조(제약 없음): ITV_NEW_INTVR_SCHD(RECRT_ID) -> ITV_NEW_RECRT_MST(RECRT_ID)
CREATE INDEX IX_ITV_NEW_INTVR_SCHD_01 ON ITV_NEW_INTVR_SCHD (USR_ID);
CREATE INDEX IX_ITV_NEW_APLCNT_SCHD_01 ON ITV_NEW_APLCNT_SCHD (RECRT_ID, INTV_TYPE_CD, GRP_CD, INTV_SEQ);
