-- 새 구상(docs/20261204/agent-db.md)의 에이전트 관리 표 6개와 처음 값. Oracle 19c.
-- tools/db/build-agent-20261204.js 가 만든다. 손으로 고치지 않는다.
-- 2026-12-14 손으로 고침(12/14 DB 설계 agent.md · 참고 목업 v4 · v9 의 에이전트 관리): agent.sort_order 없앰(에이전트 ID 순),
--   question_generation_setting 의 저장 칸 넷 없앰(끝 다섯 칸으로), question_type 의 priority_order → sort_order(보이는 순서) + priority_rank(순위 묶음),
--   question_type 에 purpose · group_name · is_fill_only 더함.
-- 시퀀스는 sequences.sql 이 먼저 만든다. 신입 질문(new-grad-generation-db.sql)보다 먼저 돌린다.

-- 에이전트(면접 종류)
CREATE TABLE agent (
  agent_id            VARCHAR2(20 CHAR) NOT NULL,
  track               VARCHAR2(20 CHAR) NOT NULL,
  applicant_type      VARCHAR2(30 CHAR) NOT NULL,
  interview_kind_code VARCHAR2(30 CHAR) NOT NULL,
  interview_kind_name VARCHAR2(100 CHAR) NOT NULL,
  is_enabled          VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  is_ai_enabled       VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  created_by          VARCHAR2(30 CHAR) NOT NULL,
  created_at          TIMESTAMP NOT NULL,
  updated_by          VARCHAR2(30 CHAR) NOT NULL,
  updated_at          TIMESTAMP NOT NULL,
  is_deleted          VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  CONSTRAINT agent_primary_key PRIMARY KEY (agent_id),
  CONSTRAINT agent_check_1 CHECK (is_deleted IN ('Y', 'N')),
  CONSTRAINT agent_check_2 CHECK (REGEXP_LIKE(agent_id, '^AGT[0-9]{16}$')),
  CONSTRAINT agent_check_3 CHECK (track IN ('NEW_GRAD', 'EXPERIENCED')),
  CONSTRAINT agent_check_4 CHECK (REGEXP_LIKE(interview_kind_code, '^[A-Z0-9_-]{1,30}$')),
  CONSTRAINT agent_check_6 CHECK (is_ai_enabled IN ('Y', 'N')),
  CONSTRAINT agent_check_7 CHECK (is_enabled IN ('Y', 'N'))
);
COMMENT ON TABLE agent IS '에이전트(면접 종류)';
COMMENT ON COLUMN agent.agent_id IS '에이전트 ID. AGT + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리. 예 AGT2026120400000001. 공용 시퀀스 common_sequence';
COMMENT ON COLUMN agent.track IS '구분 NEW_GRAD(신입) · EXPERIENCED(경력)';
COMMENT ON COLUMN agent.applicant_type IS '유형 코드. 서버 enum ApplicantType 의 이름만 넣는다(DB의 CHECK · 외래 키는 두지 않고 서버가 확인한다. 구분은 그 유형의 구분과 같아야 한다). 신입 OPEN · INTERN · SCHOLARSHIP, 경력 PHD · CAREER · CAREER_PHD · CAREER_MASTER';
COMMENT ON COLUMN agent.interview_kind_code IS '면접 종류 코드. 처음 두 면접 종류는 PERSONALITY(인성) · JOB(직무). 경력은 관리자가 채용 시스템의 면접 종류 코드를 적는다(영문 대문자 · 숫자 · _ · -, 30자). 신입은 시스템이 붙인다(2절 3번)';
COMMENT ON COLUMN agent.interview_kind_name IS '면접 종류 이름(예 인성 면접). 화면은 20자까지 받는다';
COMMENT ON COLUMN agent.is_enabled IS '사용 여부. N 이면 새 질문을 만들지 않는다(이미 만든 질문은 계속 보인다). 새로 더하면 N';
COMMENT ON COLUMN agent.is_ai_enabled IS '면접 AI 사용 여부. Y 면 면접 방에서 녹음을 글로 받고 실시간 꼬리 질문을 추천한다. 신입은 면접 방이 없어 늘 N(서버가 막는다. 2026-12-15)';
COMMENT ON COLUMN agent.created_by IS '등록아이디. 넣은 관리자의 사번. 설치할 때 넣은 처음 값은 SYSTEM';
COMMENT ON COLUMN agent.created_at IS '등록일. 넣은 때';
COMMENT ON COLUMN agent.updated_by IS '수정아이디. 마지막으로 고친 관리자의 사번. 처음 넣을 때는 등록아이디와 같다';
COMMENT ON COLUMN agent.updated_at IS '수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다';
COMMENT ON COLUMN agent.is_deleted IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다';
-- ID: 'AGT' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0')
CREATE UNIQUE INDEX agent_code_unique ON agent (CASE WHEN is_deleted = 'N' THEN applicant_type END, CASE WHEN is_deleted = 'N' THEN interview_kind_code END);
CREATE UNIQUE INDEX agent_name_unique ON agent (CASE WHEN is_deleted = 'N' THEN applicant_type END, CASE WHEN is_deleted = 'N' THEN interview_kind_name END);
CREATE INDEX agent_applicant_type_index ON agent (applicant_type);

-- 질문 준비
CREATE TABLE question_generation_setting (
  agent_id                    VARCHAR2(20 CHAR) NOT NULL,
  max_question_count          NUMBER(2) DEFAULT 5 NOT NULL,
  expected_follow_up_count    NUMBER(1) DEFAULT 2 NOT NULL,
  banned_question             VARCHAR2(1000 CHAR),
  created_by                  VARCHAR2(30 CHAR) NOT NULL,
  created_at                  TIMESTAMP NOT NULL,
  updated_by                  VARCHAR2(30 CHAR) NOT NULL,
  updated_at                  TIMESTAMP NOT NULL,
  is_deleted                  VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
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
COMMENT ON COLUMN question_generation_setting.created_by IS '등록아이디. 넣은 관리자의 사번. 설치할 때 넣은 처음 값은 SYSTEM';
COMMENT ON COLUMN question_generation_setting.created_at IS '등록일. 넣은 때';
COMMENT ON COLUMN question_generation_setting.updated_by IS '수정아이디. 마지막으로 고친 관리자의 사번. 처음 넣을 때는 등록아이디와 같다';
COMMENT ON COLUMN question_generation_setting.updated_at IS '수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다';
COMMENT ON COLUMN question_generation_setting.is_deleted IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다';
ALTER TABLE question_generation_setting ADD CONSTRAINT question_generation_setting_agent_id_foreign_key FOREIGN KEY (agent_id) REFERENCES agent(agent_id);

-- 질문 유형
CREATE TABLE question_type (
  question_type_id    VARCHAR2(20 CHAR) NOT NULL,
  agent_id            VARCHAR2(20 CHAR) NOT NULL,
  is_enabled          VARCHAR2(1 CHAR) DEFAULT 'Y' NOT NULL,
  is_fill_only        VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  sort_order          NUMBER(10) NOT NULL,
  priority_rank       NUMBER(10) NOT NULL,
  group_name          VARCHAR2(50 CHAR),
  question_type_name  VARCHAR2(100 CHAR) NOT NULL,
  description         VARCHAR2(500 CHAR) NOT NULL,
  purpose             VARCHAR2(200 CHAR),
  generation_criteria CLOB NOT NULL,
  target_kind         VARCHAR2(10 CHAR) NOT NULL,
  target_rule         VARCHAR2(1000 CHAR),
  unsure_action       VARCHAR2(10 CHAR) DEFAULT 'SKIP' NOT NULL,
  question_examples   VARCHAR2(1000 CHAR),
  fallback_question   VARCHAR2(500 CHAR),
  banned_question     VARCHAR2(1000 CHAR),
  created_by          VARCHAR2(30 CHAR) NOT NULL,
  created_at          TIMESTAMP NOT NULL,
  updated_by          VARCHAR2(30 CHAR) NOT NULL,
  updated_at          TIMESTAMP NOT NULL,
  is_deleted          VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  CONSTRAINT question_type_primary_key PRIMARY KEY (question_type_id),
  CONSTRAINT question_type_check_1 CHECK (is_deleted IN ('Y', 'N')),
  CONSTRAINT question_type_check_2 CHECK (REGEXP_LIKE(question_type_id, '^QTP[0-9]{16}$')),
  CONSTRAINT question_type_check_3 CHECK (target_kind IN ('RULE', 'ALL')),
  CONSTRAINT question_type_check_4 CHECK (unsure_action IN ('SKIP', 'ASK')),
  CONSTRAINT question_type_check_5 CHECK ((target_kind = 'RULE' AND target_rule IS NOT NULL) OR (target_kind = 'ALL' AND target_rule IS NULL)),
  CONSTRAINT question_type_check_6 CHECK (sort_order >= 1),
  CONSTRAINT question_type_check_7 CHECK (is_enabled IN ('Y', 'N')),
  CONSTRAINT question_type_check_8 CHECK (priority_rank >= 1),
  CONSTRAINT question_type_check_9 CHECK (is_fill_only IN ('Y', 'N'))
);
COMMENT ON TABLE question_type IS '질문 유형';
COMMENT ON COLUMN question_type.question_type_id IS '질문 유형 ID. QTP + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리. 예 QTP2026120400000001. 공용 시퀀스 common_sequence';
COMMENT ON COLUMN question_type.agent_id IS '어느 질문 준비의 질문 유형인가(2026-12-01 사용자 결정: 질문 유형은 질문 준비에 연결) → question_generation_setting.agent_id';
COMMENT ON COLUMN question_type.is_enabled IS '사용 여부. N 이면 질문을 만들 때 건너뛴다. 새로 더하면 Y(목업과 같다)';
COMMENT ON COLUMN question_type.is_fill_only IS '모자랄 때만. Y 면 다른 질문 유형으로 최대 질문 수를 채우지 못할 때만 쓴다';
COMMENT ON COLUMN question_type.sort_order IS '보이는 순서(1부터). 서버가 빈틈없이 다시 매긴다';
COMMENT ON COLUMN question_type.priority_rank IS '순위(1부터). 같은 수면 같은 순위 묶음(묶음 안의 차례는 뜻이 없다). sort_order 순으로 줄지 않고 하나씩만 는다';
COMMENT ON COLUMN question_type.group_name IS '묶음 이름. 같은 순위의 줄은 같은 값. 묶음이 한 줄이면 비워도 된다. 예 경험 심층형';
COMMENT ON COLUMN question_type.question_type_name IS '질문 유형 이름. 지우지 않은 것끼리, 같은 에이전트 안에서 겹치지 않는다';
COMMENT ON COLUMN question_type.description IS '설명(어떤 지원자에게 맞는 질문인가)';
COMMENT ON COLUMN question_type.purpose IS '확인하려는 것. 신입은 이 글로 지원자마다 확인할 점을 쓴다. 예 개인 역할, 협업';
COMMENT ON COLUMN question_type.generation_criteria IS '질문 생성 기준("이렇게 물어라")';
COMMENT ON COLUMN question_type.target_kind IS '질문 대상 RULE(조건에 해당하는 지원자) · ALL(모든 지원자)';
COMMENT ON COLUMN question_type.target_rule IS '대상 조건. 「지원자 정보.항목」을 넣은 글 그대로. ALL 이면 NULL';
COMMENT ON COLUMN question_type.unsure_action IS '판단이 애매하면 SKIP(질문 만들지 않음) · ASK(질문 만들기)';
COMMENT ON COLUMN question_type.question_examples IS '질문 예시. 한 줄에 하나';
COMMENT ON COLUMN question_type.fallback_question IS '대체 질문. AI가 질문을 못 만들 때 넣는다';
COMMENT ON COLUMN question_type.banned_question IS '이 질문 유형의 금지 질문';
COMMENT ON COLUMN question_type.created_by IS '등록아이디. 넣은 관리자의 사번. 설치할 때 넣은 처음 값은 SYSTEM';
COMMENT ON COLUMN question_type.created_at IS '등록일. 넣은 때';
COMMENT ON COLUMN question_type.updated_by IS '수정아이디. 마지막으로 고친 관리자의 사번. 처음 넣을 때는 등록아이디와 같다';
COMMENT ON COLUMN question_type.updated_at IS '수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다';
COMMENT ON COLUMN question_type.is_deleted IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다';
-- ID: 'QTP' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0')
ALTER TABLE question_type ADD CONSTRAINT question_type_agent_id_foreign_key FOREIGN KEY (agent_id) REFERENCES question_generation_setting(agent_id);
CREATE UNIQUE INDEX question_type_name_unique ON question_type (CASE WHEN is_deleted = 'N' THEN agent_id END, CASE WHEN is_deleted = 'N' THEN question_type_name END);
CREATE INDEX question_type_agent_id_sort_order_index ON question_type (agent_id, sort_order);

-- 꼬리 질문 추천
CREATE TABLE follow_up_setting (
  agent_id             VARCHAR2(20 CHAR) NOT NULL,
  generation_guide     CLOB NOT NULL,
  recommendation_count NUMBER(1) DEFAULT 2 NOT NULL,
  banned_question      VARCHAR2(1000 CHAR),
  created_by           VARCHAR2(30 CHAR) NOT NULL,
  created_at           TIMESTAMP NOT NULL,
  updated_by           VARCHAR2(30 CHAR) NOT NULL,
  updated_at           TIMESTAMP NOT NULL,
  is_deleted           VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  CONSTRAINT follow_up_setting_primary_key PRIMARY KEY (agent_id),
  CONSTRAINT follow_up_setting_check_1 CHECK (is_deleted IN ('Y', 'N')),
  CONSTRAINT follow_up_setting_check_2 CHECK (recommendation_count BETWEEN 1 AND 3)
);
COMMENT ON TABLE follow_up_setting IS '꼬리 질문 추천';
COMMENT ON COLUMN follow_up_setting.agent_id IS '기본 키. 어느 에이전트의 설정인가(1 : 1) → agent.agent_id';
COMMENT ON COLUMN follow_up_setting.generation_guide IS 'AI에게 주는 지침';
COMMENT ON COLUMN follow_up_setting.recommendation_count IS '한 번에 추천할 꼬리 질문 수(1~3)';
COMMENT ON COLUMN follow_up_setting.banned_question IS '금지 질문(면접 중)';
COMMENT ON COLUMN follow_up_setting.created_by IS '등록아이디. 넣은 관리자의 사번. 설치할 때 넣은 처음 값은 SYSTEM';
COMMENT ON COLUMN follow_up_setting.created_at IS '등록일. 넣은 때';
COMMENT ON COLUMN follow_up_setting.updated_by IS '수정아이디. 마지막으로 고친 관리자의 사번. 처음 넣을 때는 등록아이디와 같다';
COMMENT ON COLUMN follow_up_setting.updated_at IS '수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다';
COMMENT ON COLUMN follow_up_setting.is_deleted IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다';
ALTER TABLE follow_up_setting ADD CONSTRAINT follow_up_setting_agent_id_foreign_key FOREIGN KEY (agent_id) REFERENCES agent(agent_id);

-- 리포트 작성
CREATE TABLE report_setting (
  agent_id        VARCHAR2(20 CHAR) NOT NULL,
  include_good    VARCHAR2(1 CHAR) NOT NULL,
  include_weak    VARCHAR2(1 CHAR) NOT NULL,
  include_unknown VARCHAR2(1 CHAR) NOT NULL,
  include_quote   VARCHAR2(1 CHAR) NOT NULL,
  writing_guide   CLOB NOT NULL,
  created_by      VARCHAR2(30 CHAR) NOT NULL,
  created_at      TIMESTAMP NOT NULL,
  updated_by      VARCHAR2(30 CHAR) NOT NULL,
  updated_at      TIMESTAMP NOT NULL,
  is_deleted      VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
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
COMMENT ON COLUMN report_setting.created_by IS '등록아이디. 넣은 관리자의 사번. 설치할 때 넣은 처음 값은 SYSTEM';
COMMENT ON COLUMN report_setting.created_at IS '등록일. 넣은 때';
COMMENT ON COLUMN report_setting.updated_by IS '수정아이디. 마지막으로 고친 관리자의 사번. 처음 넣을 때는 등록아이디와 같다';
COMMENT ON COLUMN report_setting.updated_at IS '수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다';
COMMENT ON COLUMN report_setting.is_deleted IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다';
ALTER TABLE report_setting ADD CONSTRAINT report_setting_agent_id_foreign_key FOREIGN KEY (agent_id) REFERENCES agent(agent_id);

-- 리포트 항목
CREATE TABLE report_item (
  report_item_id VARCHAR2(20 CHAR) NOT NULL,
  agent_id       VARCHAR2(20 CHAR) NOT NULL,
  sort_order     NUMBER(10) NOT NULL,
  item_name      VARCHAR2(100 CHAR) NOT NULL,
  description    VARCHAR2(500 CHAR),
  created_by     VARCHAR2(30 CHAR) NOT NULL,
  created_at     TIMESTAMP NOT NULL,
  updated_by     VARCHAR2(30 CHAR) NOT NULL,
  updated_at     TIMESTAMP NOT NULL,
  is_deleted     VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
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
COMMENT ON COLUMN report_item.created_by IS '등록아이디. 넣은 관리자의 사번. 설치할 때 넣은 처음 값은 SYSTEM';
COMMENT ON COLUMN report_item.created_at IS '등록일. 넣은 때';
COMMENT ON COLUMN report_item.updated_by IS '수정아이디. 마지막으로 고친 관리자의 사번. 처음 넣을 때는 등록아이디와 같다';
COMMENT ON COLUMN report_item.updated_at IS '수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다';
COMMENT ON COLUMN report_item.is_deleted IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다';
-- ID: 'RPI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0')
ALTER TABLE report_item ADD CONSTRAINT report_item_agent_id_foreign_key FOREIGN KEY (agent_id) REFERENCES report_setting(agent_id);
CREATE UNIQUE INDEX report_item_name_unique ON report_item (CASE WHEN is_deleted = 'N' THEN agent_id END, CASE WHEN is_deleted = 'N' THEN item_name END);
CREATE INDEX report_item_agent_id_sort_order_index ON report_item (agent_id, sort_order);

-- 처음 값(목업의 에이전트 14개와 설정)
DECLARE
  v_agent_id VARCHAR2(20 CHAR);
BEGIN
  -- NEW_GRAD OPEN PERSONALITY
  INSERT INTO agent (agent_id, track, applicant_type, interview_kind_code, interview_kind_name, is_ai_enabled, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('AGT' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), 'NEW_GRAD', 'OPEN', 'PERSONALITY', '인성 면접', 'N', 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP) RETURNING agent_id INTO v_agent_id;
  INSERT INTO question_generation_setting (agent_id, max_question_count, expected_follow_up_count, is_deleted, created_by, created_at, updated_by, updated_at) VALUES (v_agent_id, 5, 2, 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO follow_up_setting (agent_id, generation_guide, recommendation_count, banned_question, is_deleted, created_by, created_at, updated_by, updated_at) VALUES (v_agent_id, '답변에서 구체적이지 않은 부분을 찾아 사실과 본인의 역할을 확인하는 질문을 만든다.', 2, NULL, 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_setting (agent_id, include_good, include_weak, include_unknown, include_quote, writing_guide, is_deleted, created_by, created_at, updated_by, updated_at) VALUES (v_agent_id, 'Y', 'Y', 'N', 'Y', '점수나 등급은 매기지 않는다. 리포트 항목마다 잘 드러난 부분과 미흡했던 부분을 서술하고 근거가 된 답변을 인용한다. 합격 여부 판단은 쓰지 않는다.', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_item (report_item_id, agent_id, sort_order, item_name, description, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('RPI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), v_agent_id, 1, '협업과 소통', '갈등 상황에서 본인의 역할과 행동이 드러나는가', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_item (report_item_id, agent_id, sort_order, item_name, description, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('RPI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), v_agent_id, 2, '태도와 책임감', '맡은 일을 끝까지 해내고 결과에 책임지는 모습이 보이는가', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_item (report_item_id, agent_id, sort_order, item_name, description, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('RPI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), v_agent_id, 3, '가치관', '중요하게 여기는 원칙이 실제 선택과 행동으로 이어졌는가', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  -- NEW_GRAD OPEN JOB
  INSERT INTO agent (agent_id, track, applicant_type, interview_kind_code, interview_kind_name, is_ai_enabled, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('AGT' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), 'NEW_GRAD', 'OPEN', 'JOB', '직무 면접', 'N', 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP) RETURNING agent_id INTO v_agent_id;
  INSERT INTO question_generation_setting (agent_id, max_question_count, expected_follow_up_count, is_deleted, created_by, created_at, updated_by, updated_at) VALUES (v_agent_id, 5, 2, 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO follow_up_setting (agent_id, generation_guide, recommendation_count, banned_question, is_deleted, created_by, created_at, updated_by, updated_at) VALUES (v_agent_id, '답변에서 구체적이지 않은 부분을 찾아 사실과 본인의 역할을 확인하는 질문을 만든다.', 2, NULL, 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_setting (agent_id, include_good, include_weak, include_unknown, include_quote, writing_guide, is_deleted, created_by, created_at, updated_by, updated_at) VALUES (v_agent_id, 'Y', 'Y', 'N', 'Y', '점수나 등급은 매기지 않는다. 리포트 항목마다 잘 드러난 부분과 미흡했던 부분을 서술하고 근거가 된 답변을 인용한다. 합격 여부 판단은 쓰지 않는다.', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_item (report_item_id, agent_id, sort_order, item_name, description, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('RPI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), v_agent_id, 1, '직무 역량', '직무 지식과 경험을 구체적 사례로 설명하는가', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_item (report_item_id, agent_id, sort_order, item_name, description, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('RPI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), v_agent_id, 2, '문제 해결', '문제의 원인을 파악하고 해결한 과정이 논리적인가', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_item (report_item_id, agent_id, sort_order, item_name, description, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('RPI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), v_agent_id, 3, '협업과 소통', '함께 일하는 상황에서 본인의 역할과 행동이 드러나는가', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  -- NEW_GRAD INTERN PERSONALITY
  INSERT INTO agent (agent_id, track, applicant_type, interview_kind_code, interview_kind_name, is_ai_enabled, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('AGT' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), 'NEW_GRAD', 'INTERN', 'PERSONALITY', '인성 면접', 'N', 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP) RETURNING agent_id INTO v_agent_id;
  INSERT INTO question_generation_setting (agent_id, max_question_count, expected_follow_up_count, is_deleted, created_by, created_at, updated_by, updated_at) VALUES (v_agent_id, 5, 2, 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO follow_up_setting (agent_id, generation_guide, recommendation_count, banned_question, is_deleted, created_by, created_at, updated_by, updated_at) VALUES (v_agent_id, '답변에서 구체적이지 않은 부분을 찾아 사실과 본인의 역할을 확인하는 질문을 만든다.', 2, NULL, 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_setting (agent_id, include_good, include_weak, include_unknown, include_quote, writing_guide, is_deleted, created_by, created_at, updated_by, updated_at) VALUES (v_agent_id, 'Y', 'Y', 'N', 'Y', '점수나 등급은 매기지 않는다. 리포트 항목마다 잘 드러난 부분과 미흡했던 부분을 서술하고 근거가 된 답변을 인용한다. 합격 여부 판단은 쓰지 않는다.', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_item (report_item_id, agent_id, sort_order, item_name, description, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('RPI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), v_agent_id, 1, '협업과 소통', '갈등 상황에서 본인의 역할과 행동이 드러나는가', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_item (report_item_id, agent_id, sort_order, item_name, description, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('RPI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), v_agent_id, 2, '태도와 책임감', '맡은 일을 끝까지 해내고 결과에 책임지는 모습이 보이는가', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_item (report_item_id, agent_id, sort_order, item_name, description, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('RPI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), v_agent_id, 3, '가치관', '중요하게 여기는 원칙이 실제 선택과 행동으로 이어졌는가', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  -- NEW_GRAD INTERN JOB
  INSERT INTO agent (agent_id, track, applicant_type, interview_kind_code, interview_kind_name, is_ai_enabled, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('AGT' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), 'NEW_GRAD', 'INTERN', 'JOB', '직무 면접', 'N', 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP) RETURNING agent_id INTO v_agent_id;
  INSERT INTO question_generation_setting (agent_id, max_question_count, expected_follow_up_count, is_deleted, created_by, created_at, updated_by, updated_at) VALUES (v_agent_id, 5, 2, 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO follow_up_setting (agent_id, generation_guide, recommendation_count, banned_question, is_deleted, created_by, created_at, updated_by, updated_at) VALUES (v_agent_id, '답변에서 구체적이지 않은 부분을 찾아 사실과 본인의 역할을 확인하는 질문을 만든다.', 2, NULL, 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_setting (agent_id, include_good, include_weak, include_unknown, include_quote, writing_guide, is_deleted, created_by, created_at, updated_by, updated_at) VALUES (v_agent_id, 'Y', 'Y', 'N', 'Y', '점수나 등급은 매기지 않는다. 리포트 항목마다 잘 드러난 부분과 미흡했던 부분을 서술하고 근거가 된 답변을 인용한다. 합격 여부 판단은 쓰지 않는다.', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_item (report_item_id, agent_id, sort_order, item_name, description, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('RPI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), v_agent_id, 1, '직무 역량', '직무 지식과 경험을 구체적 사례로 설명하는가', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_item (report_item_id, agent_id, sort_order, item_name, description, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('RPI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), v_agent_id, 2, '문제 해결', '문제의 원인을 파악하고 해결한 과정이 논리적인가', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_item (report_item_id, agent_id, sort_order, item_name, description, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('RPI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), v_agent_id, 3, '협업과 소통', '함께 일하는 상황에서 본인의 역할과 행동이 드러나는가', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  -- NEW_GRAD SCHOLARSHIP PERSONALITY
  INSERT INTO agent (agent_id, track, applicant_type, interview_kind_code, interview_kind_name, is_ai_enabled, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('AGT' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), 'NEW_GRAD', 'SCHOLARSHIP', 'PERSONALITY', '인성 면접', 'N', 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP) RETURNING agent_id INTO v_agent_id;
  INSERT INTO question_generation_setting (agent_id, max_question_count, expected_follow_up_count, is_deleted, created_by, created_at, updated_by, updated_at) VALUES (v_agent_id, 5, 2, 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO follow_up_setting (agent_id, generation_guide, recommendation_count, banned_question, is_deleted, created_by, created_at, updated_by, updated_at) VALUES (v_agent_id, '답변에서 구체적이지 않은 부분을 찾아 사실과 본인의 역할을 확인하는 질문을 만든다.', 2, NULL, 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_setting (agent_id, include_good, include_weak, include_unknown, include_quote, writing_guide, is_deleted, created_by, created_at, updated_by, updated_at) VALUES (v_agent_id, 'Y', 'Y', 'N', 'Y', '점수나 등급은 매기지 않는다. 리포트 항목마다 잘 드러난 부분과 미흡했던 부분을 서술하고 근거가 된 답변을 인용한다. 합격 여부 판단은 쓰지 않는다.', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_item (report_item_id, agent_id, sort_order, item_name, description, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('RPI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), v_agent_id, 1, '협업과 소통', '갈등 상황에서 본인의 역할과 행동이 드러나는가', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_item (report_item_id, agent_id, sort_order, item_name, description, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('RPI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), v_agent_id, 2, '태도와 책임감', '맡은 일을 끝까지 해내고 결과에 책임지는 모습이 보이는가', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_item (report_item_id, agent_id, sort_order, item_name, description, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('RPI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), v_agent_id, 3, '가치관', '중요하게 여기는 원칙이 실제 선택과 행동으로 이어졌는가', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  -- NEW_GRAD SCHOLARSHIP JOB
  INSERT INTO agent (agent_id, track, applicant_type, interview_kind_code, interview_kind_name, is_ai_enabled, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('AGT' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), 'NEW_GRAD', 'SCHOLARSHIP', 'JOB', '직무 면접', 'N', 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP) RETURNING agent_id INTO v_agent_id;
  INSERT INTO question_generation_setting (agent_id, max_question_count, expected_follow_up_count, is_deleted, created_by, created_at, updated_by, updated_at) VALUES (v_agent_id, 5, 2, 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO follow_up_setting (agent_id, generation_guide, recommendation_count, banned_question, is_deleted, created_by, created_at, updated_by, updated_at) VALUES (v_agent_id, '답변에서 구체적이지 않은 부분을 찾아 사실과 본인의 역할을 확인하는 질문을 만든다.', 2, NULL, 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_setting (agent_id, include_good, include_weak, include_unknown, include_quote, writing_guide, is_deleted, created_by, created_at, updated_by, updated_at) VALUES (v_agent_id, 'Y', 'Y', 'N', 'Y', '점수나 등급은 매기지 않는다. 리포트 항목마다 잘 드러난 부분과 미흡했던 부분을 서술하고 근거가 된 답변을 인용한다. 합격 여부 판단은 쓰지 않는다.', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_item (report_item_id, agent_id, sort_order, item_name, description, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('RPI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), v_agent_id, 1, '직무 역량', '직무 지식과 경험을 구체적 사례로 설명하는가', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_item (report_item_id, agent_id, sort_order, item_name, description, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('RPI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), v_agent_id, 2, '문제 해결', '문제의 원인을 파악하고 해결한 과정이 논리적인가', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_item (report_item_id, agent_id, sort_order, item_name, description, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('RPI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), v_agent_id, 3, '협업과 소통', '함께 일하는 상황에서 본인의 역할과 행동이 드러나는가', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  -- EXPERIENCED PHD PERSONALITY
  INSERT INTO agent (agent_id, track, applicant_type, interview_kind_code, interview_kind_name, is_ai_enabled, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('AGT' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), 'EXPERIENCED', 'PHD', 'PERSONALITY', '인성 면접', 'Y', 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP) RETURNING agent_id INTO v_agent_id;
  INSERT INTO question_generation_setting (agent_id, max_question_count, expected_follow_up_count, is_deleted, created_by, created_at, updated_by, updated_at) VALUES (v_agent_id, 5, 2, 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO follow_up_setting (agent_id, generation_guide, recommendation_count, banned_question, is_deleted, created_by, created_at, updated_by, updated_at) VALUES (v_agent_id, '답변에서 구체적이지 않은 부분을 찾아 사실과 본인의 역할을 확인하는 질문을 만든다.', 2, '전 직장의 영업 비밀에 해당하는 내용은 묻지 않는다.', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_setting (agent_id, include_good, include_weak, include_unknown, include_quote, writing_guide, is_deleted, created_by, created_at, updated_by, updated_at) VALUES (v_agent_id, 'Y', 'Y', 'N', 'Y', '점수나 등급은 매기지 않는다. 리포트 항목마다 잘 드러난 부분과 미흡했던 부분을 서술하고 근거가 된 답변을 인용한다. 합격 여부 판단은 쓰지 않는다.', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_item (report_item_id, agent_id, sort_order, item_name, description, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('RPI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), v_agent_id, 1, '직무 및 경력에 대한 이해', '지원한 직무를 정확히 알고 자신의 경력과 이어서 설명하는가', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_item (report_item_id, agent_id, sort_order, item_name, description, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('RPI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), v_agent_id, 2, '성격/문화적 적합성/열정/소통', '성격과 일하는 방식이 조직과 맞고, 일에 대한 열정과 소통하는 방식이 드러나는가', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_item (report_item_id, agent_id, sort_order, item_name, description, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('RPI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), v_agent_id, 3, '지식/경험/창의성', '가진 지식과 경험을 새로운 문제에 자기 방식으로 적용한 사례가 있는가', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_item (report_item_id, agent_id, sort_order, item_name, description, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('RPI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), v_agent_id, 4, '종합의견', '인성 면접 전체를 종합한 의견', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  -- EXPERIENCED PHD JOB
  INSERT INTO agent (agent_id, track, applicant_type, interview_kind_code, interview_kind_name, is_ai_enabled, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('AGT' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), 'EXPERIENCED', 'PHD', 'JOB', '직무 면접', 'Y', 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP) RETURNING agent_id INTO v_agent_id;
  INSERT INTO question_generation_setting (agent_id, max_question_count, expected_follow_up_count, is_deleted, created_by, created_at, updated_by, updated_at) VALUES (v_agent_id, 5, 2, 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO follow_up_setting (agent_id, generation_guide, recommendation_count, banned_question, is_deleted, created_by, created_at, updated_by, updated_at) VALUES (v_agent_id, '답변에서 구체적이지 않은 부분을 찾아 사실과 본인의 역할을 확인하는 질문을 만든다.', 2, '전 직장의 영업 비밀에 해당하는 내용은 묻지 않는다.', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_setting (agent_id, include_good, include_weak, include_unknown, include_quote, writing_guide, is_deleted, created_by, created_at, updated_by, updated_at) VALUES (v_agent_id, 'Y', 'Y', 'N', 'Y', '점수나 등급은 매기지 않는다. 리포트 항목마다 잘 드러난 부분과 미흡했던 부분을 서술하고 근거가 된 답변을 인용한다. 합격 여부 판단은 쓰지 않는다.', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_item (report_item_id, agent_id, sort_order, item_name, description, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('RPI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), v_agent_id, 1, '보유 역량 및 업무 경험 및 성과', '보유한 역량과 업무 경험, 성과를 구체적인 사례와 결과로 설명하는가', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_item (report_item_id, agent_id, sort_order, item_name, description, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('RPI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), v_agent_id, 2, '보유기술/자격증/외국어', '직무에 필요한 기술 · 자격증 · 외국어를 실제로 쓴 수준이 확인되는가', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_item (report_item_id, agent_id, sort_order, item_name, description, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('RPI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), v_agent_id, 3, '조직적응', '새 조직의 방식에 맞추고 구성원과 함께 일한 경험이 있는가', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_item (report_item_id, agent_id, sort_order, item_name, description, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('RPI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), v_agent_id, 4, '종합의견', '직무 면접 전체를 종합한 의견', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  -- EXPERIENCED CAREER PERSONALITY
  INSERT INTO agent (agent_id, track, applicant_type, interview_kind_code, interview_kind_name, is_ai_enabled, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('AGT' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), 'EXPERIENCED', 'CAREER', 'PERSONALITY', '인성 면접', 'Y', 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP) RETURNING agent_id INTO v_agent_id;
  INSERT INTO question_generation_setting (agent_id, max_question_count, expected_follow_up_count, is_deleted, created_by, created_at, updated_by, updated_at) VALUES (v_agent_id, 5, 2, 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO follow_up_setting (agent_id, generation_guide, recommendation_count, banned_question, is_deleted, created_by, created_at, updated_by, updated_at) VALUES (v_agent_id, '답변에서 구체적이지 않은 부분을 찾아 사실과 본인의 역할을 확인하는 질문을 만든다.', 2, '전 직장의 영업 비밀에 해당하는 내용은 묻지 않는다.', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_setting (agent_id, include_good, include_weak, include_unknown, include_quote, writing_guide, is_deleted, created_by, created_at, updated_by, updated_at) VALUES (v_agent_id, 'Y', 'Y', 'N', 'Y', '점수나 등급은 매기지 않는다. 리포트 항목마다 잘 드러난 부분과 미흡했던 부분을 서술하고 근거가 된 답변을 인용한다. 합격 여부 판단은 쓰지 않는다.', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_item (report_item_id, agent_id, sort_order, item_name, description, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('RPI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), v_agent_id, 1, '직무 및 경력에 대한 이해', '지원한 직무를 정확히 알고 자신의 경력과 이어서 설명하는가', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_item (report_item_id, agent_id, sort_order, item_name, description, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('RPI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), v_agent_id, 2, '성격/문화적 적합성/열정/소통', '성격과 일하는 방식이 조직과 맞고, 일에 대한 열정과 소통하는 방식이 드러나는가', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_item (report_item_id, agent_id, sort_order, item_name, description, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('RPI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), v_agent_id, 3, '지식/경험/창의성', '가진 지식과 경험을 새로운 문제에 자기 방식으로 적용한 사례가 있는가', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_item (report_item_id, agent_id, sort_order, item_name, description, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('RPI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), v_agent_id, 4, '종합의견', '인성 면접 전체를 종합한 의견', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  -- EXPERIENCED CAREER JOB
  INSERT INTO agent (agent_id, track, applicant_type, interview_kind_code, interview_kind_name, is_ai_enabled, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('AGT' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), 'EXPERIENCED', 'CAREER', 'JOB', '직무 면접', 'Y', 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP) RETURNING agent_id INTO v_agent_id;
  INSERT INTO question_generation_setting (agent_id, max_question_count, expected_follow_up_count, is_deleted, created_by, created_at, updated_by, updated_at) VALUES (v_agent_id, 5, 2, 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO follow_up_setting (agent_id, generation_guide, recommendation_count, banned_question, is_deleted, created_by, created_at, updated_by, updated_at) VALUES (v_agent_id, '답변에서 구체적이지 않은 부분을 찾아 사실과 본인의 역할을 확인하는 질문을 만든다.', 2, '전 직장의 영업 비밀에 해당하는 내용은 묻지 않는다.', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_setting (agent_id, include_good, include_weak, include_unknown, include_quote, writing_guide, is_deleted, created_by, created_at, updated_by, updated_at) VALUES (v_agent_id, 'Y', 'Y', 'N', 'Y', '점수나 등급은 매기지 않는다. 리포트 항목마다 잘 드러난 부분과 미흡했던 부분을 서술하고 근거가 된 답변을 인용한다. 합격 여부 판단은 쓰지 않는다.', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_item (report_item_id, agent_id, sort_order, item_name, description, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('RPI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), v_agent_id, 1, '보유 역량 및 업무 경험 및 성과', '보유한 역량과 업무 경험, 성과를 구체적인 사례와 결과로 설명하는가', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_item (report_item_id, agent_id, sort_order, item_name, description, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('RPI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), v_agent_id, 2, '보유기술/자격증/외국어', '직무에 필요한 기술 · 자격증 · 외국어를 실제로 쓴 수준이 확인되는가', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_item (report_item_id, agent_id, sort_order, item_name, description, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('RPI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), v_agent_id, 3, '조직적응', '새 조직의 방식에 맞추고 구성원과 함께 일한 경험이 있는가', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_item (report_item_id, agent_id, sort_order, item_name, description, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('RPI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), v_agent_id, 4, '종합의견', '직무 면접 전체를 종합한 의견', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  -- EXPERIENCED CAREER_PHD PERSONALITY
  INSERT INTO agent (agent_id, track, applicant_type, interview_kind_code, interview_kind_name, is_ai_enabled, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('AGT' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), 'EXPERIENCED', 'CAREER_PHD', 'PERSONALITY', '인성 면접', 'Y', 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP) RETURNING agent_id INTO v_agent_id;
  INSERT INTO question_generation_setting (agent_id, max_question_count, expected_follow_up_count, is_deleted, created_by, created_at, updated_by, updated_at) VALUES (v_agent_id, 5, 2, 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO follow_up_setting (agent_id, generation_guide, recommendation_count, banned_question, is_deleted, created_by, created_at, updated_by, updated_at) VALUES (v_agent_id, '답변에서 구체적이지 않은 부분을 찾아 사실과 본인의 역할을 확인하는 질문을 만든다.', 2, '전 직장의 영업 비밀에 해당하는 내용은 묻지 않는다.', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_setting (agent_id, include_good, include_weak, include_unknown, include_quote, writing_guide, is_deleted, created_by, created_at, updated_by, updated_at) VALUES (v_agent_id, 'Y', 'Y', 'N', 'Y', '점수나 등급은 매기지 않는다. 리포트 항목마다 잘 드러난 부분과 미흡했던 부분을 서술하고 근거가 된 답변을 인용한다. 합격 여부 판단은 쓰지 않는다.', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_item (report_item_id, agent_id, sort_order, item_name, description, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('RPI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), v_agent_id, 1, '직무 및 경력에 대한 이해', '지원한 직무를 정확히 알고 자신의 경력과 이어서 설명하는가', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_item (report_item_id, agent_id, sort_order, item_name, description, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('RPI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), v_agent_id, 2, '성격/문화적 적합성/열정/소통', '성격과 일하는 방식이 조직과 맞고, 일에 대한 열정과 소통하는 방식이 드러나는가', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_item (report_item_id, agent_id, sort_order, item_name, description, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('RPI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), v_agent_id, 3, '지식/경험/창의성', '가진 지식과 경험을 새로운 문제에 자기 방식으로 적용한 사례가 있는가', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_item (report_item_id, agent_id, sort_order, item_name, description, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('RPI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), v_agent_id, 4, '종합의견', '인성 면접 전체를 종합한 의견', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  -- EXPERIENCED CAREER_PHD JOB
  INSERT INTO agent (agent_id, track, applicant_type, interview_kind_code, interview_kind_name, is_ai_enabled, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('AGT' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), 'EXPERIENCED', 'CAREER_PHD', 'JOB', '직무 면접', 'Y', 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP) RETURNING agent_id INTO v_agent_id;
  INSERT INTO question_generation_setting (agent_id, max_question_count, expected_follow_up_count, is_deleted, created_by, created_at, updated_by, updated_at) VALUES (v_agent_id, 5, 2, 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO follow_up_setting (agent_id, generation_guide, recommendation_count, banned_question, is_deleted, created_by, created_at, updated_by, updated_at) VALUES (v_agent_id, '답변에서 구체적이지 않은 부분을 찾아 사실과 본인의 역할을 확인하는 질문을 만든다.', 2, '전 직장의 영업 비밀에 해당하는 내용은 묻지 않는다.', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_setting (agent_id, include_good, include_weak, include_unknown, include_quote, writing_guide, is_deleted, created_by, created_at, updated_by, updated_at) VALUES (v_agent_id, 'Y', 'Y', 'N', 'Y', '점수나 등급은 매기지 않는다. 리포트 항목마다 잘 드러난 부분과 미흡했던 부분을 서술하고 근거가 된 답변을 인용한다. 합격 여부 판단은 쓰지 않는다.', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_item (report_item_id, agent_id, sort_order, item_name, description, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('RPI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), v_agent_id, 1, '보유 역량 및 업무 경험 및 성과', '보유한 역량과 업무 경험, 성과를 구체적인 사례와 결과로 설명하는가', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_item (report_item_id, agent_id, sort_order, item_name, description, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('RPI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), v_agent_id, 2, '보유기술/자격증/외국어', '직무에 필요한 기술 · 자격증 · 외국어를 실제로 쓴 수준이 확인되는가', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_item (report_item_id, agent_id, sort_order, item_name, description, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('RPI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), v_agent_id, 3, '조직적응', '새 조직의 방식에 맞추고 구성원과 함께 일한 경험이 있는가', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_item (report_item_id, agent_id, sort_order, item_name, description, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('RPI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), v_agent_id, 4, '종합의견', '직무 면접 전체를 종합한 의견', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  -- EXPERIENCED CAREER_MASTER PERSONALITY
  INSERT INTO agent (agent_id, track, applicant_type, interview_kind_code, interview_kind_name, is_ai_enabled, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('AGT' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), 'EXPERIENCED', 'CAREER_MASTER', 'PERSONALITY', '인성 면접', 'Y', 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP) RETURNING agent_id INTO v_agent_id;
  INSERT INTO question_generation_setting (agent_id, max_question_count, expected_follow_up_count, is_deleted, created_by, created_at, updated_by, updated_at) VALUES (v_agent_id, 5, 2, 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO follow_up_setting (agent_id, generation_guide, recommendation_count, banned_question, is_deleted, created_by, created_at, updated_by, updated_at) VALUES (v_agent_id, '답변에서 구체적이지 않은 부분을 찾아 사실과 본인의 역할을 확인하는 질문을 만든다.', 2, '전 직장의 영업 비밀에 해당하는 내용은 묻지 않는다.', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_setting (agent_id, include_good, include_weak, include_unknown, include_quote, writing_guide, is_deleted, created_by, created_at, updated_by, updated_at) VALUES (v_agent_id, 'Y', 'Y', 'N', 'Y', '점수나 등급은 매기지 않는다. 리포트 항목마다 잘 드러난 부분과 미흡했던 부분을 서술하고 근거가 된 답변을 인용한다. 합격 여부 판단은 쓰지 않는다.', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_item (report_item_id, agent_id, sort_order, item_name, description, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('RPI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), v_agent_id, 1, '직무 및 경력에 대한 이해', '지원한 직무를 정확히 알고 자신의 경력과 이어서 설명하는가', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_item (report_item_id, agent_id, sort_order, item_name, description, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('RPI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), v_agent_id, 2, '성격/문화적 적합성/열정/소통', '성격과 일하는 방식이 조직과 맞고, 일에 대한 열정과 소통하는 방식이 드러나는가', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_item (report_item_id, agent_id, sort_order, item_name, description, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('RPI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), v_agent_id, 3, '지식/경험/창의성', '가진 지식과 경험을 새로운 문제에 자기 방식으로 적용한 사례가 있는가', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_item (report_item_id, agent_id, sort_order, item_name, description, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('RPI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), v_agent_id, 4, '종합의견', '인성 면접 전체를 종합한 의견', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  -- EXPERIENCED CAREER_MASTER JOB
  INSERT INTO agent (agent_id, track, applicant_type, interview_kind_code, interview_kind_name, is_ai_enabled, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('AGT' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), 'EXPERIENCED', 'CAREER_MASTER', 'JOB', '직무 면접', 'Y', 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP) RETURNING agent_id INTO v_agent_id;
  INSERT INTO question_generation_setting (agent_id, max_question_count, expected_follow_up_count, is_deleted, created_by, created_at, updated_by, updated_at) VALUES (v_agent_id, 5, 2, 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO follow_up_setting (agent_id, generation_guide, recommendation_count, banned_question, is_deleted, created_by, created_at, updated_by, updated_at) VALUES (v_agent_id, '답변에서 구체적이지 않은 부분을 찾아 사실과 본인의 역할을 확인하는 질문을 만든다.', 2, '전 직장의 영업 비밀에 해당하는 내용은 묻지 않는다.', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_setting (agent_id, include_good, include_weak, include_unknown, include_quote, writing_guide, is_deleted, created_by, created_at, updated_by, updated_at) VALUES (v_agent_id, 'Y', 'Y', 'N', 'Y', '점수나 등급은 매기지 않는다. 리포트 항목마다 잘 드러난 부분과 미흡했던 부분을 서술하고 근거가 된 답변을 인용한다. 합격 여부 판단은 쓰지 않는다.', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_item (report_item_id, agent_id, sort_order, item_name, description, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('RPI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), v_agent_id, 1, '보유 역량 및 업무 경험 및 성과', '보유한 역량과 업무 경험, 성과를 구체적인 사례와 결과로 설명하는가', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_item (report_item_id, agent_id, sort_order, item_name, description, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('RPI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), v_agent_id, 2, '보유기술/자격증/외국어', '직무에 필요한 기술 · 자격증 · 외국어를 실제로 쓴 수준이 확인되는가', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_item (report_item_id, agent_id, sort_order, item_name, description, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('RPI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), v_agent_id, 3, '조직적응', '새 조직의 방식에 맞추고 구성원과 함께 일한 경험이 있는가', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
  INSERT INTO report_item (report_item_id, agent_id, sort_order, item_name, description, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('RPI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), v_agent_id, 4, '종합의견', '직무 면접 전체를 종합한 의견', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
END;
/
COMMIT;
