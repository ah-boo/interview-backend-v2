-- 새 구상(docs/20261204/agent-db.md)의 에이전트 관리 표 6개와 처음 값. Oracle 19c.
-- tools/db/build-agent-20261204.js 가 만든다. 손으로 고치지 않는다.
-- 시퀀스는 sequences.sql 이 먼저 만든다. 신입 질문(new-grad-generation-db.sql)보다 먼저 돌린다.

-- 에이전트(면접 종류)
CREATE TABLE agent (
  agent_id            VARCHAR2(20 CHAR) NOT NULL,
  track               VARCHAR2(20 CHAR) NOT NULL,
  applicant_type      VARCHAR2(30 CHAR) NOT NULL,
  interview_kind_code VARCHAR2(30 CHAR) NOT NULL,
  interview_kind_name VARCHAR2(100 CHAR) NOT NULL,
  sort_order          NUMBER(10) NOT NULL,
  is_ai_enabled       VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  is_enabled          VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  has_been_enabled    VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  is_deleted          VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  created_by          VARCHAR2(30 CHAR) NOT NULL,
  created_at          TIMESTAMP NOT NULL,
  updated_by          VARCHAR2(30 CHAR) NOT NULL,
  updated_at          TIMESTAMP NOT NULL,
  CONSTRAINT agent_primary_key PRIMARY KEY (agent_id),
  CONSTRAINT agent_check_1 CHECK (is_deleted IN ('Y', 'N')),
  CONSTRAINT agent_check_2 CHECK (REGEXP_LIKE(agent_id, '^AGT[0-9]{16}$')),
  CONSTRAINT agent_check_3 CHECK (track IN ('NEW_GRAD', 'EXPERIENCED')),
  CONSTRAINT agent_check_4 CHECK (REGEXP_LIKE(interview_kind_code, '^[A-Z0-9_-]{1,30}$')),
  CONSTRAINT agent_check_5 CHECK (sort_order >= 1),
  CONSTRAINT agent_check_6 CHECK (is_ai_enabled IN ('Y', 'N')),
  CONSTRAINT agent_check_7 CHECK (is_enabled IN ('Y', 'N')),
  CONSTRAINT agent_check_8 CHECK (has_been_enabled IN ('Y', 'N')),
  CONSTRAINT agent_check_9 CHECK (is_enabled = 'N' OR has_been_enabled = 'Y')
);
COMMENT ON TABLE agent IS '에이전트(면접 종류)';
COMMENT ON COLUMN agent.agent_id IS '에이전트 ID. AGT + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리. 예 AGT2026120400000001. 공용 시퀀스 common_sequence';
COMMENT ON COLUMN agent.track IS '구분 NEW_GRAD(신입) · EXPERIENCED(경력). 코드 그룹 TRACK(codes.md 2.13)';
COMMENT ON COLUMN agent.applicant_type IS '유형 코드. 코드 그룹 APPLICANT_TYPE(codes.md 2.3)의 코드만 넣는다(DB의 CHECK · 외래 키는 두지 않고 서버가 코드 그룹에서 확인한다. 구분은 그 코드의 추가 내용 1과 같아야 한다). 처음 값: 신입 OPEN · INTERN · SCHOLARSHIP, 경력 PHD · CAREER · CAREER_PHD · CAREER_MASTER';
COMMENT ON COLUMN agent.interview_kind_code IS '면접 종류 코드. 처음 두 면접 종류는 PERSONALITY(인성) · JOB(직무). 경력은 관리자가 채용 시스템의 면접 종류 코드를 적는다(영문 대문자 · 숫자 · _ · -, 30자). 신입은 시스템이 붙인다(2절 3번)';
COMMENT ON COLUMN agent.interview_kind_name IS '면접 종류 이름(예 인성 면접). 화면은 20자까지 받는다';
COMMENT ON COLUMN agent.sort_order IS '유형 안의 순서(1부터). 더하면 맨 뒤';
COMMENT ON COLUMN agent.is_ai_enabled IS '면접 AI 사용 여부. Y 면 면접 방에서 녹음을 글로 받고 실시간 꼬리 질문을 추천한다';
COMMENT ON COLUMN agent.is_enabled IS '사용 여부. N 이면 새 질문을 만들지 않는다. 새로 더하면 N';
COMMENT ON COLUMN agent.has_been_enabled IS '사용 여부를 켠 적이 있는가(목업 everUsed). 켜면 Y 가 되고 다시 N 이 되지 않는다';
COMMENT ON COLUMN agent.is_deleted IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다';
COMMENT ON COLUMN agent.created_by IS '등록아이디. 넣은 관리자의 사번. 설치할 때 넣은 처음 값은 SYSTEM';
COMMENT ON COLUMN agent.created_at IS '등록일. 넣은 때';
COMMENT ON COLUMN agent.updated_by IS '수정아이디. 마지막으로 고친 관리자의 사번. 처음 넣을 때는 등록아이디와 같다';
COMMENT ON COLUMN agent.updated_at IS '수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다';
-- ID: 'AGT' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0')
CREATE UNIQUE INDEX agent_code_unique ON agent (CASE WHEN is_deleted = 'N' THEN applicant_type END, CASE WHEN is_deleted = 'N' THEN interview_kind_code END);
CREATE UNIQUE INDEX agent_name_unique ON agent (CASE WHEN is_deleted = 'N' THEN applicant_type END, CASE WHEN is_deleted = 'N' THEN interview_kind_name END);
CREATE INDEX agent_applicant_type_sort_order_index ON agent (applicant_type, sort_order);

-- 질문 준비
CREATE TABLE question_generation_setting (
  agent_id                    VARCHAR2(20 CHAR) NOT NULL,
  max_question_count          NUMBER(2) DEFAULT 5 NOT NULL,
  expected_follow_up_count    NUMBER(1) DEFAULT 2 NOT NULL,
  banned_question             VARCHAR2(1000 CHAR),
  question_setting_updated_by VARCHAR2(30 CHAR) NOT NULL,
  question_setting_updated_at TIMESTAMP NOT NULL,
  banned_question_updated_by  VARCHAR2(30 CHAR) NOT NULL,
  banned_question_updated_at  TIMESTAMP NOT NULL,
  is_deleted                  VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  created_by                  VARCHAR2(30 CHAR) NOT NULL,
  created_at                  TIMESTAMP NOT NULL,
  updated_by                  VARCHAR2(30 CHAR) NOT NULL,
  updated_at                  TIMESTAMP NOT NULL,
  CONSTRAINT question_generation_setting_primary_key PRIMARY KEY (agent_id),
  CONSTRAINT question_generation_setting_check_1 CHECK (is_deleted IN ('Y', 'N')),
  CONSTRAINT question_generation_setting_check_2 CHECK (max_question_count BETWEEN 1 AND 10),
  CONSTRAINT question_generation_setting_check_3 CHECK (expected_follow_up_count BETWEEN 0 AND 4)
);
COMMENT ON TABLE question_generation_setting IS '질문 준비';
COMMENT ON COLUMN question_generation_setting.agent_id IS '기본 키. 어느 에이전트의 질문 준비인가(1 : 1) → agent.agent_id';
COMMENT ON COLUMN question_generation_setting.max_question_count IS '최대 질문 수(1~10). 처음 5';
COMMENT ON COLUMN question_generation_setting.expected_follow_up_count IS '질문마다 예상 꼬리 질문 수(0~4). 처음 2';
COMMENT ON COLUMN question_generation_setting.banned_question IS '공통 금지 질문. 이 에이전트의 모든 질문 유형에 쓴다';
COMMENT ON COLUMN question_generation_setting.question_setting_updated_by IS '질문 생성 설정(최대 질문 수 · 예상 꼬리 질문 수)을 마지막으로 저장한 관리자의 사번. 관리자가 저장한 적이 없으면 SYSTEM(화면은 "기본값")';
COMMENT ON COLUMN question_generation_setting.question_setting_updated_at IS '질문 생성 설정을 마지막으로 저장한 때';
COMMENT ON COLUMN question_generation_setting.banned_question_updated_by IS '공통 금지 질문을 마지막으로 저장한 관리자의 사번. 관리자가 저장한 적이 없으면 SYSTEM';
COMMENT ON COLUMN question_generation_setting.banned_question_updated_at IS '공통 금지 질문을 마지막으로 저장한 때';
COMMENT ON COLUMN question_generation_setting.is_deleted IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다';
COMMENT ON COLUMN question_generation_setting.created_by IS '등록아이디. 넣은 관리자의 사번. 설치할 때 넣은 처음 값은 SYSTEM';
COMMENT ON COLUMN question_generation_setting.created_at IS '등록일. 넣은 때';
COMMENT ON COLUMN question_generation_setting.updated_by IS '수정아이디. 마지막으로 고친 관리자의 사번. 처음 넣을 때는 등록아이디와 같다';
COMMENT ON COLUMN question_generation_setting.updated_at IS '수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다';
ALTER TABLE question_generation_setting ADD CONSTRAINT question_generation_setting_agent_id_foreign_key FOREIGN KEY (agent_id) REFERENCES agent(agent_id);

-- 질문 유형
CREATE TABLE question_type (
  question_type_id    VARCHAR2(20 CHAR) NOT NULL,
  agent_id            VARCHAR2(20 CHAR) NOT NULL,
  priority_order      NUMBER(10) NOT NULL,
  question_type_name  VARCHAR2(100 CHAR) NOT NULL,
  description         VARCHAR2(500 CHAR) NOT NULL,
  generation_criteria CLOB NOT NULL,
  target_kind         VARCHAR2(10 CHAR) NOT NULL,
  target_rule         VARCHAR2(1000 CHAR),
  unsure_action       VARCHAR2(10 CHAR) DEFAULT 'SKIP' NOT NULL,
  tested_target_rule  VARCHAR2(1000 CHAR),
  question_examples   VARCHAR2(1000 CHAR),
  fallback_question   VARCHAR2(500 CHAR),
  banned_question     VARCHAR2(1000 CHAR),
  is_enabled          VARCHAR2(1 CHAR) DEFAULT 'Y' NOT NULL,
  is_deleted          VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  created_by          VARCHAR2(30 CHAR) NOT NULL,
  created_at          TIMESTAMP NOT NULL,
  updated_by          VARCHAR2(30 CHAR) NOT NULL,
  updated_at          TIMESTAMP NOT NULL,
  CONSTRAINT question_type_primary_key PRIMARY KEY (question_type_id),
  CONSTRAINT question_type_check_1 CHECK (is_deleted IN ('Y', 'N')),
  CONSTRAINT question_type_check_2 CHECK (REGEXP_LIKE(question_type_id, '^QTP[0-9]{16}$')),
  CONSTRAINT question_type_check_3 CHECK (target_kind IN ('RULE', 'ALL')),
  CONSTRAINT question_type_check_4 CHECK (unsure_action IN ('SKIP', 'ASK')),
  CONSTRAINT question_type_check_5 CHECK ((target_kind = 'RULE' AND target_rule IS NOT NULL) OR (target_kind = 'ALL' AND target_rule IS NULL AND tested_target_rule IS NULL)),
  CONSTRAINT question_type_check_6 CHECK (priority_order >= 1),
  CONSTRAINT question_type_check_7 CHECK (is_enabled IN ('Y', 'N'))
);
COMMENT ON TABLE question_type IS '질문 유형';
COMMENT ON COLUMN question_type.question_type_id IS '질문 유형 ID. QTP + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리. 예 QTP2026120400000001. 공용 시퀀스 common_sequence';
COMMENT ON COLUMN question_type.agent_id IS '어느 질문 준비의 질문 유형인가(2026-12-01 사용자 결정: 질문 유형은 질문 준비에 연결) → question_generation_setting.agent_id';
COMMENT ON COLUMN question_type.priority_order IS '우선순위(1부터). 서버가 빈틈없이 다시 매긴다';
COMMENT ON COLUMN question_type.question_type_name IS '질문 유형 이름. 지우지 않은 것끼리, 같은 에이전트 안에서 겹치지 않는다';
COMMENT ON COLUMN question_type.description IS '설명(어떤 지원자에게 맞는 질문인가)';
COMMENT ON COLUMN question_type.generation_criteria IS '질문 생성 기준("이렇게 물어라")';
COMMENT ON COLUMN question_type.target_kind IS '질문 대상 RULE(조건에 해당하는 지원자) · ALL(모든 지원자). 코드 그룹 QUESTION_TARGET';
COMMENT ON COLUMN question_type.target_rule IS '대상 조건. 「지원자 정보.항목」을 넣은 글 그대로. ALL 이면 NULL';
COMMENT ON COLUMN question_type.unsure_action IS '판단이 애매하면 SKIP(질문 만들지 않음) · ASK(질문 만들기). 코드 그룹 RULE_UNSURE';
COMMENT ON COLUMN question_type.tested_target_rule IS '마지막으로 실제 지원자로 테스트한 대상 조건 글. 지금 글과 다르면 화면이 "테스트 안 함". 테스트한 적이 없거나 ALL 이면 NULL';
COMMENT ON COLUMN question_type.question_examples IS '질문 예시. 한 줄에 하나';
COMMENT ON COLUMN question_type.fallback_question IS '대체 질문. AI가 질문을 못 만들 때 넣는다';
COMMENT ON COLUMN question_type.banned_question IS '이 질문 유형의 금지 질문';
COMMENT ON COLUMN question_type.is_enabled IS '사용 여부. N 이면 질문을 만들 때 건너뛴다. 새로 더하면 Y(목업과 같다)';
COMMENT ON COLUMN question_type.is_deleted IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다';
COMMENT ON COLUMN question_type.created_by IS '등록아이디. 넣은 관리자의 사번. 설치할 때 넣은 처음 값은 SYSTEM';
COMMENT ON COLUMN question_type.created_at IS '등록일. 넣은 때';
COMMENT ON COLUMN question_type.updated_by IS '수정아이디. 마지막으로 고친 관리자의 사번. 처음 넣을 때는 등록아이디와 같다';
COMMENT ON COLUMN question_type.updated_at IS '수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다';
-- ID: 'QTP' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0')
ALTER TABLE question_type ADD CONSTRAINT question_type_agent_id_foreign_key FOREIGN KEY (agent_id) REFERENCES question_generation_setting(agent_id);
CREATE UNIQUE INDEX question_type_name_unique ON question_type (CASE WHEN is_deleted = 'N' THEN agent_id END, CASE WHEN is_deleted = 'N' THEN question_type_name END);
CREATE INDEX question_type_agent_id_priority_order_index ON question_type (agent_id, priority_order);

-- 꼬리 질문 추천
CREATE TABLE follow_up_setting (
  agent_id             VARCHAR2(20 CHAR) NOT NULL,
  generation_guide     CLOB NOT NULL,
  recommendation_count NUMBER(1) DEFAULT 2 NOT NULL,
  use_persona_tone     VARCHAR2(1 CHAR) DEFAULT 'Y' NOT NULL,
  banned_question      VARCHAR2(1000 CHAR),
  is_deleted           VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  created_by           VARCHAR2(30 CHAR) NOT NULL,
  created_at           TIMESTAMP NOT NULL,
  updated_by           VARCHAR2(30 CHAR) NOT NULL,
  updated_at           TIMESTAMP NOT NULL,
  CONSTRAINT follow_up_setting_primary_key PRIMARY KEY (agent_id),
  CONSTRAINT follow_up_setting_check_1 CHECK (is_deleted IN ('Y', 'N')),
  CONSTRAINT follow_up_setting_check_2 CHECK (recommendation_count BETWEEN 1 AND 3),
  CONSTRAINT follow_up_setting_check_3 CHECK (use_persona_tone IN ('Y', 'N'))
);
COMMENT ON TABLE follow_up_setting IS '꼬리 질문 추천';
COMMENT ON COLUMN follow_up_setting.agent_id IS '기본 키. 어느 에이전트의 설정인가(1 : 1) → agent.agent_id';
COMMENT ON COLUMN follow_up_setting.generation_guide IS 'AI에게 주는 지침';
COMMENT ON COLUMN follow_up_setting.recommendation_count IS '한 번에 추천할 꼬리 질문 수(1~3)';
COMMENT ON COLUMN follow_up_setting.use_persona_tone IS '페르소나 반영. Y 면 그 면접위원이 고른 페르소나(면접 스타일 · 꼬리 질문 가이드 · 지침)를 따라 추천한다 (임시: 뜻). 칸 이름은 목업 usePersonaTone 그대로';
COMMENT ON COLUMN follow_up_setting.banned_question IS '금지 질문(면접 중)';
COMMENT ON COLUMN follow_up_setting.is_deleted IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다';
COMMENT ON COLUMN follow_up_setting.created_by IS '등록아이디. 넣은 관리자의 사번. 설치할 때 넣은 처음 값은 SYSTEM';
COMMENT ON COLUMN follow_up_setting.created_at IS '등록일. 넣은 때';
COMMENT ON COLUMN follow_up_setting.updated_by IS '수정아이디. 마지막으로 고친 관리자의 사번. 처음 넣을 때는 등록아이디와 같다';
COMMENT ON COLUMN follow_up_setting.updated_at IS '수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다';
ALTER TABLE follow_up_setting ADD CONSTRAINT follow_up_setting_agent_id_foreign_key FOREIGN KEY (agent_id) REFERENCES agent(agent_id);

-- 리포트 작성
CREATE TABLE report_setting (
  agent_id        VARCHAR2(20 CHAR) NOT NULL,
  include_good    VARCHAR2(1 CHAR) NOT NULL,
  include_weak    VARCHAR2(1 CHAR) NOT NULL,
  include_unknown VARCHAR2(1 CHAR) NOT NULL,
  include_quote   VARCHAR2(1 CHAR) NOT NULL,
  writing_guide   CLOB NOT NULL,
  is_deleted      VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  created_by      VARCHAR2(30 CHAR) NOT NULL,
  created_at      TIMESTAMP NOT NULL,
  updated_by      VARCHAR2(30 CHAR) NOT NULL,
  updated_at      TIMESTAMP NOT NULL,
  CONSTRAINT report_setting_primary_key PRIMARY KEY (agent_id),
  CONSTRAINT report_setting_check_1 CHECK (is_deleted IN ('Y', 'N')),
  CONSTRAINT report_setting_check_2 CHECK (include_good IN ('Y', 'N')),
  CONSTRAINT report_setting_check_3 CHECK (include_weak IN ('Y', 'N')),
  CONSTRAINT report_setting_check_4 CHECK (include_unknown IN ('Y', 'N')),
  CONSTRAINT report_setting_check_5 CHECK (include_quote IN ('Y', 'N')),
  CONSTRAINT report_setting_check_6 CHECK (include_good = 'Y' OR include_weak = 'Y' OR include_unknown = 'Y' OR include_quote = 'Y')
);
COMMENT ON TABLE report_setting IS '리포트 작성';
COMMENT ON COLUMN report_setting.agent_id IS '기본 키. 어느 에이전트의 설정인가(1 : 1) → agent.agent_id';
COMMENT ON COLUMN report_setting.include_good IS '리포트 항목마다 "잘 드러남"을 쓰는가(목업 include.good)';
COMMENT ON COLUMN report_setting.include_weak IS '리포트 항목마다 "미흡"을 쓰는가(목업 include.bad)';
COMMENT ON COLUMN report_setting.include_unknown IS '리포트 항목마다 "확인 안 됨"을 쓰는가(목업 include.unknown)';
COMMENT ON COLUMN report_setting.include_quote IS '리포트 항목마다 근거가 된 답변을 인용하는가(목업 include.quote)';
COMMENT ON COLUMN report_setting.writing_guide IS '리포트 작성 지침';
COMMENT ON COLUMN report_setting.is_deleted IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다';
COMMENT ON COLUMN report_setting.created_by IS '등록아이디. 넣은 관리자의 사번. 설치할 때 넣은 처음 값은 SYSTEM';
COMMENT ON COLUMN report_setting.created_at IS '등록일. 넣은 때';
COMMENT ON COLUMN report_setting.updated_by IS '수정아이디. 마지막으로 고친 관리자의 사번. 처음 넣을 때는 등록아이디와 같다';
COMMENT ON COLUMN report_setting.updated_at IS '수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다';
ALTER TABLE report_setting ADD CONSTRAINT report_setting_agent_id_foreign_key FOREIGN KEY (agent_id) REFERENCES agent(agent_id);

-- 리포트 항목
CREATE TABLE report_item (
  report_item_id VARCHAR2(20 CHAR) NOT NULL,
  agent_id       VARCHAR2(20 CHAR) NOT NULL,
  sort_order     NUMBER(10) NOT NULL,
  item_name      VARCHAR2(100 CHAR) NOT NULL,
  description    VARCHAR2(500 CHAR),
  is_deleted     VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  created_by     VARCHAR2(30 CHAR) NOT NULL,
  created_at     TIMESTAMP NOT NULL,
  updated_by     VARCHAR2(30 CHAR) NOT NULL,
  updated_at     TIMESTAMP NOT NULL,
  CONSTRAINT report_item_primary_key PRIMARY KEY (report_item_id),
  CONSTRAINT report_item_check_1 CHECK (is_deleted IN ('Y', 'N')),
  CONSTRAINT report_item_check_2 CHECK (REGEXP_LIKE(report_item_id, '^RPI[0-9]{16}$')),
  CONSTRAINT report_item_check_3 CHECK (sort_order >= 1)
);
COMMENT ON TABLE report_item IS '리포트 항목';
COMMENT ON COLUMN report_item.report_item_id IS '리포트 항목 ID. RPI + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리. 예 RPI2026120400000001. 공용 시퀀스 common_sequence';
COMMENT ON COLUMN report_item.agent_id IS '어느 리포트 작성의 항목인가 → report_setting.agent_id';
COMMENT ON COLUMN report_item.sort_order IS '리포트에 나오는 순서(1부터)';
COMMENT ON COLUMN report_item.item_name IS '리포트 항목 이름. 지우지 않은 것끼리, 같은 에이전트 안에서 겹치지 않는다';
COMMENT ON COLUMN report_item.description IS '무엇을 보는 항목인가(화면 "기준")';
COMMENT ON COLUMN report_item.is_deleted IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다';
COMMENT ON COLUMN report_item.created_by IS '등록아이디. 넣은 관리자의 사번. 설치할 때 넣은 처음 값은 SYSTEM';
COMMENT ON COLUMN report_item.created_at IS '등록일. 넣은 때';
COMMENT ON COLUMN report_item.updated_by IS '수정아이디. 마지막으로 고친 관리자의 사번. 처음 넣을 때는 등록아이디와 같다';
COMMENT ON COLUMN report_item.updated_at IS '수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다';
-- ID: 'RPI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0')
ALTER TABLE report_item ADD CONSTRAINT report_item_agent_id_foreign_key FOREIGN KEY (agent_id) REFERENCES report_setting(agent_id);
CREATE UNIQUE INDEX report_item_name_unique ON report_item (CASE WHEN is_deleted = 'N' THEN agent_id END, CASE WHEN is_deleted = 'N' THEN item_name END);
CREATE INDEX report_item_agent_id_sort_order_index ON report_item (agent_id, sort_order);

-- 처음 값(목업의 에이전트 14개와 설정)
DECLARE
  v_agent_id VARCHAR2(20 CHAR);
BEGIN
  -- NEW_GRAD OPEN PERSONALITY
  INSERT INTO agent (agent_id, track, applicant_type, interview_kind_code, interview_kind_name, sort_order, is_ai_enabled, is_enabled, has_been_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('AGT' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), 'NEW_GRAD', 'OPEN', 'PERSONALITY', '인성 면접', 1, 'N', 'Y', 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP) RETURNING agent_id INTO v_agent_id;
  INSERT INTO question_generation_setting (agent_id, max_question_count, expected_follow_up_count, question_setting_updated_by, question_setting_updated_at, banned_question_updated_by, banned_question_updated_at, is_deleted, created_by, created_at, updated_by, updated_at) VALUES (v_agent_id, 5, 2, 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP, 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO follow_up_setting (agent_id, generation_guide, recommendation_count, use_persona_tone, banned_question, is_deleted, created_by, created_at, updated_by, updated_at) VALUES (v_agent_id, '답변에서 구체적이지 않은 부분을 찾아 사실과 본인의 역할을 확인하는 질문을 만든다.', 2, 'Y', NULL, 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_setting (agent_id, include_good, include_weak, include_unknown, include_quote, writing_guide, is_deleted, created_by, created_at, updated_by, updated_at) VALUES (v_agent_id, 'Y', 'Y', 'N', 'Y', '점수나 등급은 매기지 않는다. 리포트 항목마다 잘 드러난 부분과 미흡했던 부분을 서술하고 근거가 된 답변을 인용한다. 합격 여부 판단은 쓰지 않는다.', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_item (report_item_id, agent_id, sort_order, item_name, description, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('RPI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), v_agent_id, 1, '협업과 소통', '갈등 상황에서 본인의 역할과 행동이 드러나는가', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_item (report_item_id, agent_id, sort_order, item_name, description, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('RPI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), v_agent_id, 2, '태도와 책임감', '맡은 일을 끝까지 해내고 결과에 책임지는 모습이 보이는가', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_item (report_item_id, agent_id, sort_order, item_name, description, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('RPI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), v_agent_id, 3, '가치관', '중요하게 여기는 원칙이 실제 선택과 행동으로 이어졌는가', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  -- NEW_GRAD OPEN JOB
  INSERT INTO agent (agent_id, track, applicant_type, interview_kind_code, interview_kind_name, sort_order, is_ai_enabled, is_enabled, has_been_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('AGT' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), 'NEW_GRAD', 'OPEN', 'JOB', '직무 면접', 2, 'N', 'Y', 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP) RETURNING agent_id INTO v_agent_id;
  INSERT INTO question_generation_setting (agent_id, max_question_count, expected_follow_up_count, question_setting_updated_by, question_setting_updated_at, banned_question_updated_by, banned_question_updated_at, is_deleted, created_by, created_at, updated_by, updated_at) VALUES (v_agent_id, 5, 2, 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP, 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO follow_up_setting (agent_id, generation_guide, recommendation_count, use_persona_tone, banned_question, is_deleted, created_by, created_at, updated_by, updated_at) VALUES (v_agent_id, '답변에서 구체적이지 않은 부분을 찾아 사실과 본인의 역할을 확인하는 질문을 만든다.', 2, 'Y', NULL, 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_setting (agent_id, include_good, include_weak, include_unknown, include_quote, writing_guide, is_deleted, created_by, created_at, updated_by, updated_at) VALUES (v_agent_id, 'Y', 'Y', 'N', 'Y', '점수나 등급은 매기지 않는다. 리포트 항목마다 잘 드러난 부분과 미흡했던 부분을 서술하고 근거가 된 답변을 인용한다. 합격 여부 판단은 쓰지 않는다.', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_item (report_item_id, agent_id, sort_order, item_name, description, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('RPI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), v_agent_id, 1, '직무 역량', '직무 지식과 경험을 구체적 사례로 설명하는가', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_item (report_item_id, agent_id, sort_order, item_name, description, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('RPI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), v_agent_id, 2, '문제 해결', '문제의 원인을 파악하고 해결한 과정이 논리적인가', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_item (report_item_id, agent_id, sort_order, item_name, description, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('RPI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), v_agent_id, 3, '협업과 소통', '함께 일하는 상황에서 본인의 역할과 행동이 드러나는가', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  -- NEW_GRAD INTERN PERSONALITY
  INSERT INTO agent (agent_id, track, applicant_type, interview_kind_code, interview_kind_name, sort_order, is_ai_enabled, is_enabled, has_been_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('AGT' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), 'NEW_GRAD', 'INTERN', 'PERSONALITY', '인성 면접', 1, 'N', 'Y', 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP) RETURNING agent_id INTO v_agent_id;
  INSERT INTO question_generation_setting (agent_id, max_question_count, expected_follow_up_count, question_setting_updated_by, question_setting_updated_at, banned_question_updated_by, banned_question_updated_at, is_deleted, created_by, created_at, updated_by, updated_at) VALUES (v_agent_id, 5, 2, 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP, 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO follow_up_setting (agent_id, generation_guide, recommendation_count, use_persona_tone, banned_question, is_deleted, created_by, created_at, updated_by, updated_at) VALUES (v_agent_id, '답변에서 구체적이지 않은 부분을 찾아 사실과 본인의 역할을 확인하는 질문을 만든다.', 2, 'Y', NULL, 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_setting (agent_id, include_good, include_weak, include_unknown, include_quote, writing_guide, is_deleted, created_by, created_at, updated_by, updated_at) VALUES (v_agent_id, 'Y', 'Y', 'N', 'Y', '점수나 등급은 매기지 않는다. 리포트 항목마다 잘 드러난 부분과 미흡했던 부분을 서술하고 근거가 된 답변을 인용한다. 합격 여부 판단은 쓰지 않는다.', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_item (report_item_id, agent_id, sort_order, item_name, description, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('RPI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), v_agent_id, 1, '협업과 소통', '갈등 상황에서 본인의 역할과 행동이 드러나는가', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_item (report_item_id, agent_id, sort_order, item_name, description, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('RPI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), v_agent_id, 2, '태도와 책임감', '맡은 일을 끝까지 해내고 결과에 책임지는 모습이 보이는가', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_item (report_item_id, agent_id, sort_order, item_name, description, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('RPI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), v_agent_id, 3, '가치관', '중요하게 여기는 원칙이 실제 선택과 행동으로 이어졌는가', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  -- NEW_GRAD INTERN JOB
  INSERT INTO agent (agent_id, track, applicant_type, interview_kind_code, interview_kind_name, sort_order, is_ai_enabled, is_enabled, has_been_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('AGT' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), 'NEW_GRAD', 'INTERN', 'JOB', '직무 면접', 2, 'N', 'Y', 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP) RETURNING agent_id INTO v_agent_id;
  INSERT INTO question_generation_setting (agent_id, max_question_count, expected_follow_up_count, question_setting_updated_by, question_setting_updated_at, banned_question_updated_by, banned_question_updated_at, is_deleted, created_by, created_at, updated_by, updated_at) VALUES (v_agent_id, 5, 2, 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP, 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO follow_up_setting (agent_id, generation_guide, recommendation_count, use_persona_tone, banned_question, is_deleted, created_by, created_at, updated_by, updated_at) VALUES (v_agent_id, '답변에서 구체적이지 않은 부분을 찾아 사실과 본인의 역할을 확인하는 질문을 만든다.', 2, 'Y', NULL, 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_setting (agent_id, include_good, include_weak, include_unknown, include_quote, writing_guide, is_deleted, created_by, created_at, updated_by, updated_at) VALUES (v_agent_id, 'Y', 'Y', 'N', 'Y', '점수나 등급은 매기지 않는다. 리포트 항목마다 잘 드러난 부분과 미흡했던 부분을 서술하고 근거가 된 답변을 인용한다. 합격 여부 판단은 쓰지 않는다.', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_item (report_item_id, agent_id, sort_order, item_name, description, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('RPI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), v_agent_id, 1, '직무 역량', '직무 지식과 경험을 구체적 사례로 설명하는가', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_item (report_item_id, agent_id, sort_order, item_name, description, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('RPI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), v_agent_id, 2, '문제 해결', '문제의 원인을 파악하고 해결한 과정이 논리적인가', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_item (report_item_id, agent_id, sort_order, item_name, description, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('RPI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), v_agent_id, 3, '협업과 소통', '함께 일하는 상황에서 본인의 역할과 행동이 드러나는가', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  -- NEW_GRAD SCHOLARSHIP PERSONALITY
  INSERT INTO agent (agent_id, track, applicant_type, interview_kind_code, interview_kind_name, sort_order, is_ai_enabled, is_enabled, has_been_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('AGT' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), 'NEW_GRAD', 'SCHOLARSHIP', 'PERSONALITY', '인성 면접', 1, 'N', 'Y', 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP) RETURNING agent_id INTO v_agent_id;
  INSERT INTO question_generation_setting (agent_id, max_question_count, expected_follow_up_count, question_setting_updated_by, question_setting_updated_at, banned_question_updated_by, banned_question_updated_at, is_deleted, created_by, created_at, updated_by, updated_at) VALUES (v_agent_id, 5, 2, 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP, 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO follow_up_setting (agent_id, generation_guide, recommendation_count, use_persona_tone, banned_question, is_deleted, created_by, created_at, updated_by, updated_at) VALUES (v_agent_id, '답변에서 구체적이지 않은 부분을 찾아 사실과 본인의 역할을 확인하는 질문을 만든다.', 2, 'Y', NULL, 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_setting (agent_id, include_good, include_weak, include_unknown, include_quote, writing_guide, is_deleted, created_by, created_at, updated_by, updated_at) VALUES (v_agent_id, 'Y', 'Y', 'N', 'Y', '점수나 등급은 매기지 않는다. 리포트 항목마다 잘 드러난 부분과 미흡했던 부분을 서술하고 근거가 된 답변을 인용한다. 합격 여부 판단은 쓰지 않는다.', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_item (report_item_id, agent_id, sort_order, item_name, description, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('RPI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), v_agent_id, 1, '협업과 소통', '갈등 상황에서 본인의 역할과 행동이 드러나는가', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_item (report_item_id, agent_id, sort_order, item_name, description, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('RPI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), v_agent_id, 2, '태도와 책임감', '맡은 일을 끝까지 해내고 결과에 책임지는 모습이 보이는가', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_item (report_item_id, agent_id, sort_order, item_name, description, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('RPI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), v_agent_id, 3, '가치관', '중요하게 여기는 원칙이 실제 선택과 행동으로 이어졌는가', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  -- NEW_GRAD SCHOLARSHIP JOB
  INSERT INTO agent (agent_id, track, applicant_type, interview_kind_code, interview_kind_name, sort_order, is_ai_enabled, is_enabled, has_been_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('AGT' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), 'NEW_GRAD', 'SCHOLARSHIP', 'JOB', '직무 면접', 2, 'N', 'Y', 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP) RETURNING agent_id INTO v_agent_id;
  INSERT INTO question_generation_setting (agent_id, max_question_count, expected_follow_up_count, question_setting_updated_by, question_setting_updated_at, banned_question_updated_by, banned_question_updated_at, is_deleted, created_by, created_at, updated_by, updated_at) VALUES (v_agent_id, 5, 2, 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP, 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO follow_up_setting (agent_id, generation_guide, recommendation_count, use_persona_tone, banned_question, is_deleted, created_by, created_at, updated_by, updated_at) VALUES (v_agent_id, '답변에서 구체적이지 않은 부분을 찾아 사실과 본인의 역할을 확인하는 질문을 만든다.', 2, 'Y', NULL, 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_setting (agent_id, include_good, include_weak, include_unknown, include_quote, writing_guide, is_deleted, created_by, created_at, updated_by, updated_at) VALUES (v_agent_id, 'Y', 'Y', 'N', 'Y', '점수나 등급은 매기지 않는다. 리포트 항목마다 잘 드러난 부분과 미흡했던 부분을 서술하고 근거가 된 답변을 인용한다. 합격 여부 판단은 쓰지 않는다.', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_item (report_item_id, agent_id, sort_order, item_name, description, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('RPI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), v_agent_id, 1, '직무 역량', '직무 지식과 경험을 구체적 사례로 설명하는가', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_item (report_item_id, agent_id, sort_order, item_name, description, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('RPI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), v_agent_id, 2, '문제 해결', '문제의 원인을 파악하고 해결한 과정이 논리적인가', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_item (report_item_id, agent_id, sort_order, item_name, description, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('RPI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), v_agent_id, 3, '협업과 소통', '함께 일하는 상황에서 본인의 역할과 행동이 드러나는가', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  -- EXPERIENCED PHD PERSONALITY
  INSERT INTO agent (agent_id, track, applicant_type, interview_kind_code, interview_kind_name, sort_order, is_ai_enabled, is_enabled, has_been_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('AGT' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), 'EXPERIENCED', 'PHD', 'PERSONALITY', '인성 면접', 1, 'Y', 'Y', 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP) RETURNING agent_id INTO v_agent_id;
  INSERT INTO question_generation_setting (agent_id, max_question_count, expected_follow_up_count, question_setting_updated_by, question_setting_updated_at, banned_question_updated_by, banned_question_updated_at, is_deleted, created_by, created_at, updated_by, updated_at) VALUES (v_agent_id, 5, 2, 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP, 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO follow_up_setting (agent_id, generation_guide, recommendation_count, use_persona_tone, banned_question, is_deleted, created_by, created_at, updated_by, updated_at) VALUES (v_agent_id, '답변에서 구체적이지 않은 부분을 찾아 사실과 본인의 역할을 확인하는 질문을 만든다.', 2, 'Y', '전 직장의 영업 비밀에 해당하는 내용은 묻지 않는다.', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_setting (agent_id, include_good, include_weak, include_unknown, include_quote, writing_guide, is_deleted, created_by, created_at, updated_by, updated_at) VALUES (v_agent_id, 'Y', 'Y', 'N', 'Y', '점수나 등급은 매기지 않는다. 리포트 항목마다 잘 드러난 부분과 미흡했던 부분을 서술하고 근거가 된 답변을 인용한다. 합격 여부 판단은 쓰지 않는다.', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_item (report_item_id, agent_id, sort_order, item_name, description, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('RPI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), v_agent_id, 1, '협업과 소통', '이해관계가 다른 상대와 일할 때 본인의 역할과 행동이 드러나는가', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_item (report_item_id, agent_id, sort_order, item_name, description, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('RPI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), v_agent_id, 2, '이직 동기', '회사를 옮긴 기준이 일관되고 이번 지원과 이어지는가', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_item (report_item_id, agent_id, sort_order, item_name, description, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('RPI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), v_agent_id, 3, '조직 적응', '새 조직의 방식에 맞추고 필요한 변화를 제안한 경험이 있는가', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  -- EXPERIENCED PHD JOB
  INSERT INTO agent (agent_id, track, applicant_type, interview_kind_code, interview_kind_name, sort_order, is_ai_enabled, is_enabled, has_been_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('AGT' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), 'EXPERIENCED', 'PHD', 'JOB', '직무 면접', 2, 'Y', 'Y', 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP) RETURNING agent_id INTO v_agent_id;
  INSERT INTO question_generation_setting (agent_id, max_question_count, expected_follow_up_count, question_setting_updated_by, question_setting_updated_at, banned_question_updated_by, banned_question_updated_at, is_deleted, created_by, created_at, updated_by, updated_at) VALUES (v_agent_id, 5, 2, 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP, 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO follow_up_setting (agent_id, generation_guide, recommendation_count, use_persona_tone, banned_question, is_deleted, created_by, created_at, updated_by, updated_at) VALUES (v_agent_id, '답변에서 구체적이지 않은 부분을 찾아 사실과 본인의 역할을 확인하는 질문을 만든다.', 2, 'Y', '전 직장의 영업 비밀에 해당하는 내용은 묻지 않는다.', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_setting (agent_id, include_good, include_weak, include_unknown, include_quote, writing_guide, is_deleted, created_by, created_at, updated_by, updated_at) VALUES (v_agent_id, 'Y', 'Y', 'N', 'Y', '점수나 등급은 매기지 않는다. 리포트 항목마다 잘 드러난 부분과 미흡했던 부분을 서술하고 근거가 된 답변을 인용한다. 합격 여부 판단은 쓰지 않는다.', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_item (report_item_id, agent_id, sort_order, item_name, description, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('RPI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), v_agent_id, 1, 'Job Description', '공고의 직무 내용과 지원자의 경력 · 경험이 맞는가', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_item (report_item_id, agent_id, sort_order, item_name, description, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('RPI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), v_agent_id, 2, '보유역량 FIT', '업무 경험/성과, 전문지식', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  -- EXPERIENCED CAREER PERSONALITY
  INSERT INTO agent (agent_id, track, applicant_type, interview_kind_code, interview_kind_name, sort_order, is_ai_enabled, is_enabled, has_been_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('AGT' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), 'EXPERIENCED', 'CAREER', 'PERSONALITY', '인성 면접', 1, 'Y', 'Y', 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP) RETURNING agent_id INTO v_agent_id;
  INSERT INTO question_generation_setting (agent_id, max_question_count, expected_follow_up_count, question_setting_updated_by, question_setting_updated_at, banned_question_updated_by, banned_question_updated_at, is_deleted, created_by, created_at, updated_by, updated_at) VALUES (v_agent_id, 5, 2, 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP, 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO follow_up_setting (agent_id, generation_guide, recommendation_count, use_persona_tone, banned_question, is_deleted, created_by, created_at, updated_by, updated_at) VALUES (v_agent_id, '답변에서 구체적이지 않은 부분을 찾아 사실과 본인의 역할을 확인하는 질문을 만든다.', 2, 'Y', '전 직장의 영업 비밀에 해당하는 내용은 묻지 않는다.', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_setting (agent_id, include_good, include_weak, include_unknown, include_quote, writing_guide, is_deleted, created_by, created_at, updated_by, updated_at) VALUES (v_agent_id, 'Y', 'Y', 'N', 'Y', '점수나 등급은 매기지 않는다. 리포트 항목마다 잘 드러난 부분과 미흡했던 부분을 서술하고 근거가 된 답변을 인용한다. 합격 여부 판단은 쓰지 않는다.', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_item (report_item_id, agent_id, sort_order, item_name, description, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('RPI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), v_agent_id, 1, '협업과 소통', '이해관계가 다른 상대와 일할 때 본인의 역할과 행동이 드러나는가', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_item (report_item_id, agent_id, sort_order, item_name, description, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('RPI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), v_agent_id, 2, '이직 동기', '회사를 옮긴 기준이 일관되고 이번 지원과 이어지는가', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_item (report_item_id, agent_id, sort_order, item_name, description, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('RPI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), v_agent_id, 3, '조직 적응', '새 조직의 방식에 맞추고 필요한 변화를 제안한 경험이 있는가', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  -- EXPERIENCED CAREER JOB
  INSERT INTO agent (agent_id, track, applicant_type, interview_kind_code, interview_kind_name, sort_order, is_ai_enabled, is_enabled, has_been_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('AGT' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), 'EXPERIENCED', 'CAREER', 'JOB', '직무 면접', 2, 'Y', 'Y', 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP) RETURNING agent_id INTO v_agent_id;
  INSERT INTO question_generation_setting (agent_id, max_question_count, expected_follow_up_count, question_setting_updated_by, question_setting_updated_at, banned_question_updated_by, banned_question_updated_at, is_deleted, created_by, created_at, updated_by, updated_at) VALUES (v_agent_id, 5, 2, 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP, 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO follow_up_setting (agent_id, generation_guide, recommendation_count, use_persona_tone, banned_question, is_deleted, created_by, created_at, updated_by, updated_at) VALUES (v_agent_id, '답변에서 구체적이지 않은 부분을 찾아 사실과 본인의 역할을 확인하는 질문을 만든다.', 2, 'Y', '전 직장의 영업 비밀에 해당하는 내용은 묻지 않는다.', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_setting (agent_id, include_good, include_weak, include_unknown, include_quote, writing_guide, is_deleted, created_by, created_at, updated_by, updated_at) VALUES (v_agent_id, 'Y', 'Y', 'N', 'Y', '점수나 등급은 매기지 않는다. 리포트 항목마다 잘 드러난 부분과 미흡했던 부분을 서술하고 근거가 된 답변을 인용한다. 합격 여부 판단은 쓰지 않는다.', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_item (report_item_id, agent_id, sort_order, item_name, description, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('RPI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), v_agent_id, 1, 'Job Description', '공고의 직무 내용과 지원자의 경력 · 경험이 맞는가', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_item (report_item_id, agent_id, sort_order, item_name, description, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('RPI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), v_agent_id, 2, '보유역량 FIT', '업무 경험/성과, 전문지식', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  -- EXPERIENCED CAREER_PHD PERSONALITY
  INSERT INTO agent (agent_id, track, applicant_type, interview_kind_code, interview_kind_name, sort_order, is_ai_enabled, is_enabled, has_been_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('AGT' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), 'EXPERIENCED', 'CAREER_PHD', 'PERSONALITY', '인성 면접', 1, 'Y', 'Y', 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP) RETURNING agent_id INTO v_agent_id;
  INSERT INTO question_generation_setting (agent_id, max_question_count, expected_follow_up_count, question_setting_updated_by, question_setting_updated_at, banned_question_updated_by, banned_question_updated_at, is_deleted, created_by, created_at, updated_by, updated_at) VALUES (v_agent_id, 5, 2, 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP, 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO follow_up_setting (agent_id, generation_guide, recommendation_count, use_persona_tone, banned_question, is_deleted, created_by, created_at, updated_by, updated_at) VALUES (v_agent_id, '답변에서 구체적이지 않은 부분을 찾아 사실과 본인의 역할을 확인하는 질문을 만든다.', 2, 'Y', '전 직장의 영업 비밀에 해당하는 내용은 묻지 않는다.', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_setting (agent_id, include_good, include_weak, include_unknown, include_quote, writing_guide, is_deleted, created_by, created_at, updated_by, updated_at) VALUES (v_agent_id, 'Y', 'Y', 'N', 'Y', '점수나 등급은 매기지 않는다. 리포트 항목마다 잘 드러난 부분과 미흡했던 부분을 서술하고 근거가 된 답변을 인용한다. 합격 여부 판단은 쓰지 않는다.', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_item (report_item_id, agent_id, sort_order, item_name, description, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('RPI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), v_agent_id, 1, '협업과 소통', '이해관계가 다른 상대와 일할 때 본인의 역할과 행동이 드러나는가', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_item (report_item_id, agent_id, sort_order, item_name, description, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('RPI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), v_agent_id, 2, '이직 동기', '회사를 옮긴 기준이 일관되고 이번 지원과 이어지는가', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_item (report_item_id, agent_id, sort_order, item_name, description, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('RPI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), v_agent_id, 3, '조직 적응', '새 조직의 방식에 맞추고 필요한 변화를 제안한 경험이 있는가', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  -- EXPERIENCED CAREER_PHD JOB
  INSERT INTO agent (agent_id, track, applicant_type, interview_kind_code, interview_kind_name, sort_order, is_ai_enabled, is_enabled, has_been_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('AGT' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), 'EXPERIENCED', 'CAREER_PHD', 'JOB', '직무 면접', 2, 'Y', 'Y', 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP) RETURNING agent_id INTO v_agent_id;
  INSERT INTO question_generation_setting (agent_id, max_question_count, expected_follow_up_count, question_setting_updated_by, question_setting_updated_at, banned_question_updated_by, banned_question_updated_at, is_deleted, created_by, created_at, updated_by, updated_at) VALUES (v_agent_id, 5, 2, 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP, 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO follow_up_setting (agent_id, generation_guide, recommendation_count, use_persona_tone, banned_question, is_deleted, created_by, created_at, updated_by, updated_at) VALUES (v_agent_id, '답변에서 구체적이지 않은 부분을 찾아 사실과 본인의 역할을 확인하는 질문을 만든다.', 2, 'Y', '전 직장의 영업 비밀에 해당하는 내용은 묻지 않는다.', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_setting (agent_id, include_good, include_weak, include_unknown, include_quote, writing_guide, is_deleted, created_by, created_at, updated_by, updated_at) VALUES (v_agent_id, 'Y', 'Y', 'N', 'Y', '점수나 등급은 매기지 않는다. 리포트 항목마다 잘 드러난 부분과 미흡했던 부분을 서술하고 근거가 된 답변을 인용한다. 합격 여부 판단은 쓰지 않는다.', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_item (report_item_id, agent_id, sort_order, item_name, description, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('RPI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), v_agent_id, 1, 'Job Description', '공고의 직무 내용과 지원자의 경력 · 경험이 맞는가', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_item (report_item_id, agent_id, sort_order, item_name, description, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('RPI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), v_agent_id, 2, '보유역량 FIT', '업무 경험/성과, 전문지식', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  -- EXPERIENCED CAREER_MASTER PERSONALITY
  INSERT INTO agent (agent_id, track, applicant_type, interview_kind_code, interview_kind_name, sort_order, is_ai_enabled, is_enabled, has_been_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('AGT' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), 'EXPERIENCED', 'CAREER_MASTER', 'PERSONALITY', '인성 면접', 1, 'Y', 'Y', 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP) RETURNING agent_id INTO v_agent_id;
  INSERT INTO question_generation_setting (agent_id, max_question_count, expected_follow_up_count, question_setting_updated_by, question_setting_updated_at, banned_question_updated_by, banned_question_updated_at, is_deleted, created_by, created_at, updated_by, updated_at) VALUES (v_agent_id, 5, 2, 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP, 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO follow_up_setting (agent_id, generation_guide, recommendation_count, use_persona_tone, banned_question, is_deleted, created_by, created_at, updated_by, updated_at) VALUES (v_agent_id, '답변에서 구체적이지 않은 부분을 찾아 사실과 본인의 역할을 확인하는 질문을 만든다.', 2, 'Y', '전 직장의 영업 비밀에 해당하는 내용은 묻지 않는다.', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_setting (agent_id, include_good, include_weak, include_unknown, include_quote, writing_guide, is_deleted, created_by, created_at, updated_by, updated_at) VALUES (v_agent_id, 'Y', 'Y', 'N', 'Y', '점수나 등급은 매기지 않는다. 리포트 항목마다 잘 드러난 부분과 미흡했던 부분을 서술하고 근거가 된 답변을 인용한다. 합격 여부 판단은 쓰지 않는다.', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_item (report_item_id, agent_id, sort_order, item_name, description, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('RPI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), v_agent_id, 1, '협업과 소통', '이해관계가 다른 상대와 일할 때 본인의 역할과 행동이 드러나는가', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_item (report_item_id, agent_id, sort_order, item_name, description, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('RPI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), v_agent_id, 2, '이직 동기', '회사를 옮긴 기준이 일관되고 이번 지원과 이어지는가', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_item (report_item_id, agent_id, sort_order, item_name, description, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('RPI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), v_agent_id, 3, '조직 적응', '새 조직의 방식에 맞추고 필요한 변화를 제안한 경험이 있는가', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  -- EXPERIENCED CAREER_MASTER JOB
  INSERT INTO agent (agent_id, track, applicant_type, interview_kind_code, interview_kind_name, sort_order, is_ai_enabled, is_enabled, has_been_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('AGT' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), 'EXPERIENCED', 'CAREER_MASTER', 'JOB', '직무 면접', 2, 'Y', 'Y', 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP) RETURNING agent_id INTO v_agent_id;
  INSERT INTO question_generation_setting (agent_id, max_question_count, expected_follow_up_count, question_setting_updated_by, question_setting_updated_at, banned_question_updated_by, banned_question_updated_at, is_deleted, created_by, created_at, updated_by, updated_at) VALUES (v_agent_id, 5, 2, 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP, 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO follow_up_setting (agent_id, generation_guide, recommendation_count, use_persona_tone, banned_question, is_deleted, created_by, created_at, updated_by, updated_at) VALUES (v_agent_id, '답변에서 구체적이지 않은 부분을 찾아 사실과 본인의 역할을 확인하는 질문을 만든다.', 2, 'Y', '전 직장의 영업 비밀에 해당하는 내용은 묻지 않는다.', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_setting (agent_id, include_good, include_weak, include_unknown, include_quote, writing_guide, is_deleted, created_by, created_at, updated_by, updated_at) VALUES (v_agent_id, 'Y', 'Y', 'N', 'Y', '점수나 등급은 매기지 않는다. 리포트 항목마다 잘 드러난 부분과 미흡했던 부분을 서술하고 근거가 된 답변을 인용한다. 합격 여부 판단은 쓰지 않는다.', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_item (report_item_id, agent_id, sort_order, item_name, description, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('RPI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), v_agent_id, 1, 'Job Description', '공고의 직무 내용과 지원자의 경력 · 경험이 맞는가', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_item (report_item_id, agent_id, sort_order, item_name, description, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('RPI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), v_agent_id, 2, '보유역량 FIT', '업무 경험/성과, 전문지식', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
END;
/
COMMIT;
