-- 새 구상(docs/20261204/persona-db.md)의 페르소나 표. Oracle 19c.
-- tools/db/build-persona-20261204.js 가 만든다. 손으로 고치지 않는다.
-- 시퀀스는 sequences.sql 이 먼저 만든다. 질문 묶음(new-grad-generation-db.sql)보다 먼저 돌린다.

-- 페르소나
CREATE TABLE ITV_PERSONA_MST (
  PERSONA_ID VARCHAR2(20 CHAR) NOT NULL,
  USE_YN     VARCHAR2(1 CHAR) DEFAULT 'Y' NOT NULL,
  PERSONA_NM VARCHAR2(100 CHAR) NOT NULL,
  DSCR       VARCHAR2(1000 CHAR) NOT NULL,
  INTV_STYLE VARCHAR2(1000 CHAR) NOT NULL,
  QST_LEN    VARCHAR2(10 CHAR) NOT NULL,
  FLW_GUIDE  VARCHAR2(1000 CHAR),
  GUARD_RULE VARCHAR2(1000 CHAR),
  BADGE_TONE VARCHAR2(30 CHAR) NOT NULL,
  REG_ID     VARCHAR2(75 CHAR) NOT NULL,
  REG_DT     TIMESTAMP NOT NULL,
  UPD_ID     VARCHAR2(75 CHAR) NOT NULL,
  UPD_DT     TIMESTAMP NOT NULL,
  DEL_YN     VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  CONSTRAINT PK_ITV_PERSONA_MST PRIMARY KEY (PERSONA_ID),
  CONSTRAINT CK_ITV_PERSONA_MST_01 CHECK (DEL_YN IN ('Y', 'N')),
  CONSTRAINT CK_ITV_PERSONA_MST_02 CHECK (REGEXP_LIKE(PERSONA_ID, '^PSN[0-9]{16}$')),
  CONSTRAINT CK_ITV_PERSONA_MST_03 CHECK (QST_LEN IN ('SHORT', 'MEDIUM', 'LONG')),
  CONSTRAINT CK_ITV_PERSONA_MST_04 CHECK (USE_YN IN ('Y', 'N')),
  CONSTRAINT CK_ITV_PERSONA_MST_05 CHECK (BADGE_TONE IN ('NAVY', 'GREEN', 'GRAY', 'TEAL', 'SKY', 'VIOLET', 'PLUM', 'OLIVE', 'BROWN', 'SLATE'))
);
COMMENT ON TABLE ITV_PERSONA_MST IS '페르소나. 면접 페르소나 하나가 한 줄(말투 · 질문 길이 · 지침). 질문의 페르소나 묶음을 만들 때 쓴다';
COMMENT ON COLUMN ITV_PERSONA_MST.PERSONA_ID IS '페르소나 ID. PSN + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리(앞을 0으로 채움). 예 PSN2026120400000001. 공용 시퀀스 ITV_CMN_SEQ 를 쓴다(sequences.md)';
COMMENT ON COLUMN ITV_PERSONA_MST.USE_YN IS '사용 여부. N 이면 칩에 보이지 않고 페르소나 묶음을 만들지 않는다. Y 인 것은 다섯까지(서버가 검사. 2026-12-15)';
COMMENT ON COLUMN ITV_PERSONA_MST.PERSONA_NM IS '페르소나 이름. 지우지 않은 페르소나끼리 겹치지 않는다. 화면은 20자까지 받는다';
COMMENT ON COLUMN ITV_PERSONA_MST.DSCR IS '설명. 면접위원이 페르소나를 고를 때 보는 문장. 화면은 120자까지 받는다';
COMMENT ON COLUMN ITV_PERSONA_MST.INTV_STYLE IS '면접 스타일. AI에게 그대로 주는 지시문("~를 묻고, ~하면 ~를 다시 묻는다")';
COMMENT ON COLUMN ITV_PERSONA_MST.QST_LEN IS '질문 길이. SHORT(짧게) · MEDIUM(보통) · LONG(자세히)';
COMMENT ON COLUMN ITV_PERSONA_MST.FLW_GUIDE IS '꼬리 질문 가이드. 경우별(답변이 모호하면 · 성과가 과해 보이면 · 답변이 충분하면) 여러 줄';
COMMENT ON COLUMN ITV_PERSONA_MST.GUARD_RULE IS '지침. 이 페르소나만의 지침(예: 모든 지원자에게 같은 표현으로 묻는다)';
COMMENT ON COLUMN ITV_PERSONA_MST.BADGE_TONE IS '이름 배지의 색. NAVY · GREEN · GRAY · TEAL · SKY · VIOLET · PLUM · OLIVE · BROWN · SLATE(서버 enum BadgeColor). 관리자가 페르소나를 더하거나 고칠 때 고른다. 처음 값은 다음 차례 색(persona-db.md 2절 7번)';
COMMENT ON COLUMN ITV_PERSONA_MST.REG_ID IS '등록아이디. 만든 관리자의 녹스아이디. 설치할 때 넣은 처음 값은 SYSTEM';
COMMENT ON COLUMN ITV_PERSONA_MST.REG_DT IS '등록일. 만든 때';
COMMENT ON COLUMN ITV_PERSONA_MST.UPD_ID IS '수정아이디. 마지막으로 고친(끄기 · 지우기 포함) 관리자의 녹스아이디. 처음 넣을 때는 등록아이디와 같다';
COMMENT ON COLUMN ITV_PERSONA_MST.UPD_DT IS '수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다';
COMMENT ON COLUMN ITV_PERSONA_MST.DEL_YN IS '삭제 유무. N = 쓰는 페르소나, Y = 지운 페르소나. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다';
-- ID: 'PSN' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(ITV_CMN_SEQ.NEXTVAL, 8, '0')

-- 처음 값(목업의 견본 다섯)
INSERT INTO ITV_PERSONA_MST (PERSONA_ID, PERSONA_NM, DSCR, INTV_STYLE, QST_LEN, FLW_GUIDE, GUARD_RULE, BADGE_TONE, USE_YN, DEL_YN, REG_ID, REG_DT, UPD_ID, UPD_DT) VALUES ('PSN' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(ITV_CMN_SEQ.NEXTVAL, 8, '0'), '전통형', '이력서 순서대로 학력, 경력, 자격을 차례로 확인합니다.', '질문 유형이 정한 질문을 표준 문장 그대로 묻고, 답변에서 기간 · 수치 · 역할 중 빠진 사실만 짧게 다시 묻는다.', 'MEDIUM', '답변이 모호하면 기간, 수치, 역할 중 빠진 것을 하나만 묻는다.' || CHR(10) || '성과가 과해 보이면 이력서 내용과 다르면 그 차이만 짧게 확인한다.' || CHR(10) || '답변이 충분하면 다음 이력 항목으로 넘어간다.', '모든 지원자에게 같은 표현으로 묻는다.', 'NAVY', 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO ITV_PERSONA_MST (PERSONA_ID, PERSONA_NM, DSCR, INTV_STYLE, QST_LEN, FLW_GUIDE, GUARD_RULE, BADGE_TONE, USE_YN, DEL_YN, REG_ID, REG_DT, UPD_ID, UPD_DT) VALUES ('PSN' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(ITV_CMN_SEQ.NEXTVAL, 8, '0'), '행동 탐색형', '"~했던 경험을 말해 주세요"로 실제 사례를 끝까지 파고듭니다.', '질문 주제를 실제로 있었던 사례로 바꿔 묻고, 상황 · 과제 · 행동 · 결과 중 빠진 단계를 다시 묻는다.', 'LONG', '답변이 모호하면 "우리"나 "열심히"가 나오면 본인이 한 행동을 다시 묻는다.' || CHR(10) || '성과가 과해 보이면 성과 숫자가 크면 본인 기여분이 얼마인지 나눠서 묻는다.' || CHR(10) || '답변이 충분하면 결과에서 배운 점이나 다음에 바꿀 점을 묻는다.', '가정이 아니라 실제로 있었던 일만 묻는다.', 'GREEN', 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO ITV_PERSONA_MST (PERSONA_ID, PERSONA_NM, DSCR, INTV_STYLE, QST_LEN, FLW_GUIDE, GUARD_RULE, BADGE_TONE, USE_YN, DEL_YN, REG_ID, REG_DT, UPD_ID, UPD_DT) VALUES ('PSN' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(ITV_CMN_SEQ.NEXTVAL, 8, '0'), '상황 가정형', '질문 주제를 입사 후 겪을 만한 상황으로 바꿔 어떻게 할지 묻습니다.', '질문 주제를 입사 후 생길 법한 가정 상황으로 바꿔 묻고, 조건을 바꿔도 판단 기준이 유지되는지 확인한다.', 'MEDIUM', '답변이 모호하면 같은 상황에서 가장 먼저 할 행동을 묻는다.' || CHR(10) || '성과가 과해 보이면 시간, 자원, 사람 중 하나를 줄여 다시 묻는다.' || CHR(10) || '답변이 충분하면 다른 사람이 반대하면 어떻게 할지 묻는다.', '정답이 정해진 상황은 만들지 않는다.', 'GRAY', 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO ITV_PERSONA_MST (PERSONA_ID, PERSONA_NM, DSCR, INTV_STYLE, QST_LEN, FLW_GUIDE, GUARD_RULE, BADGE_TONE, USE_YN, DEL_YN, REG_ID, REG_DT, UPD_ID, UPD_DT) VALUES ('PSN' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(ITV_CMN_SEQ.NEXTVAL, 8, '0'), '기술 심층형', '질문 주제는 그대로 두고, 답변의 근거와 판단 기준을 한 단계씩 더 파고듭니다.', '답변의 근거를 구체적인 사례, 수치, 판단 기준으로 한 단계씩 더 파고들고, 다른 선택지와 비교한 이유를 묻는다.', 'MEDIUM', '답변이 모호하면 무엇을 근거로 그렇게 판단했는지 구체적인 사례를 묻는다.' || CHR(10) || '성과가 과해 보이면 수치가 나오면 어떻게 측정했는지 묻는다.' || CHR(10) || '답변이 충분하면 다른 선택지와 비교해 그 선택을 한 이유를 묻는다.', '질문 유형의 주제를 벗어나 기술 지식 시험으로 바꾸지 않는다.', 'NAVY', 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO ITV_PERSONA_MST (PERSONA_ID, PERSONA_NM, DSCR, INTV_STYLE, QST_LEN, FLW_GUIDE, GUARD_RULE, BADGE_TONE, USE_YN, DEL_YN, REG_ID, REG_DT, UPD_ID, UPD_DT) VALUES ('PSN' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(ITV_CMN_SEQ.NEXTVAL, 8, '0'), '컬처핏형', '일하는 방식과 가치관이 조직과 맞는지 대화하듯 확인합니다.', '질문 주제에서 지원자가 중요하게 본 가치와 동기를 묻고, 그 가치가 일하는 방식으로 어떻게 이어지는지 다시 묻는다.', 'MEDIUM', '답변이 모호하면 왜 그 선택을 했는지 이유를 묻는다.' || CHR(10) || '성과가 과해 보이면 성과보다 과정에서 중요했던 점을 묻는다.' || CHR(10) || '답변이 충분하면 우리 조직에서 같은 상황이면 어떨지 묻는다.', '종교, 가족 관계, 사생활은 묻지 않는다. 특정 성향을 정답으로 보지 않는다.', 'GREEN', 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
COMMIT;
