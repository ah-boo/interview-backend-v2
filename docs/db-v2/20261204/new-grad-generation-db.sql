-- 새 구상(docs/20261204/new-grad-generation-db.md)의 신입 사전 리포트 · 질문 묶음 · 질문 · 물었음 표시와 면접 종류별 리포트 표 5개. Oracle 19c.
-- tools/db/build-newgrad-generation-20261204.js 가 만든다. 손으로 고치지 않는다.
-- 2026-12-14 손으로 더함(사용자 결정. 만드는 순서: 공통 사전 리포트 → 면접 종류별 요약 + 확인할 점 → 질문):
--   면접 종류별 리포트 new_grad_interview_kind_report, 그 칸 new_grad_check_point, 질문 묶음의 kind_report_id, 질문의 check_point_id.
-- 2026-12-15 손으로 더함(P037): 질문의 generated_question_set_id(AI가 실제로 만든 묶음) · 외래 키 · 인덱스 · check_9.
-- 2026-12-15 손으로 바꿈(사용자 결정): 표 new_grad_check_point 와 질문의 check_point_id(· check_6 · 외래 키 · 인덱스)를 지우고,
--   요약과 확인할 점을 면접 종류별 리포트의 JSON 칸 둘(summary_items · check_points)에 넣는다. 질문은 질문 유형으로 찾는다.
-- 시퀀스는 sequences.sql, 채용 시즌(new_grad_recruitment)은 new-grad-db.sql 이 먼저 만든다.
-- 2026-12-15 손으로 바꿈(사용자 결정): 질문의 generated_question_set_id(· check_9 · 외래 키 · 인덱스)와 referenced_information 을 지웠다(읽는 곳이 없거나 늘 비어 있었다).
-- 2026-12-15 손으로 더함(사용자 결정: 질문과 꼬리 질문은 한 표에 둔다): 질문의 check_10(꼬리 질문은 준비된 질문 칸 7개가 비어 있다).
-- 2026-12-15 손으로 더함(사용자 결정): 면접 종류별 리포트의 career_summary(그 면접 종류에서 볼 학력 · 경력 요약).

-- 사전 리포트
CREATE TABLE new_grad_pre_interview_report (
  pre_interview_report_id  VARCHAR2(20 CHAR) NOT NULL,
  recruitment_id           VARCHAR2(20 CHAR) NOT NULL,
  applicant_number         VARCHAR2(20 CHAR) NOT NULL,
  generation_status        VARCHAR2(20 CHAR) NOT NULL,
  attempt_count            NUMBER(2) DEFAULT 1 NOT NULL,
  last_attempted_at        TIMESTAMP NOT NULL,
  next_attempt_at          TIMESTAMP,
  content                  CLOB,
  failure_reason           VARCHAR2(1000 CHAR),
  ai_model_name            VARCHAR2(100 CHAR),
  prompt_version           VARCHAR2(30 CHAR),
  creation_cause           VARCHAR2(30 CHAR) NOT NULL,
  is_current               VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  needs_regeneration       VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  generated_at             TIMESTAMP,
  is_deleted               VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  created_by               VARCHAR2(30 CHAR) NOT NULL,
  created_at               TIMESTAMP NOT NULL,
  updated_by               VARCHAR2(30 CHAR) NOT NULL,
  updated_at               TIMESTAMP NOT NULL,
  CONSTRAINT new_grad_pre_interview_report_primary_key PRIMARY KEY (pre_interview_report_id),
  CONSTRAINT new_grad_pre_interview_report_check_1 CHECK (is_deleted IN ('Y', 'N')),
  CONSTRAINT new_grad_pre_interview_report_check_2 CHECK (REGEXP_LIKE(pre_interview_report_id, '^NGP[0-9]{16}$')),
  CONSTRAINT new_grad_pre_interview_report_check_3 CHECK (generation_status IN ('RUNNING', 'RETRY', 'SUCCEEDED', 'FAILED')),
  CONSTRAINT new_grad_pre_interview_report_check_4 CHECK ((generation_status = 'RETRY' AND next_attempt_at IS NOT NULL) OR (generation_status <> 'RETRY' AND next_attempt_at IS NULL)),
  CONSTRAINT new_grad_pre_interview_report_check_5 CHECK (is_current = 'N' OR generation_status = 'SUCCEEDED'),
  CONSTRAINT new_grad_pre_interview_report_check_6 CHECK (attempt_count >= 1),
  CONSTRAINT new_grad_pre_interview_report_check_7 CHECK (creation_cause IN ('FIRST', 'APPLICANT_INFO_CHANGED', 'MANUAL')),
  CONSTRAINT new_grad_pre_interview_report_check_9 CHECK (is_current IN ('Y', 'N')),
  CONSTRAINT new_grad_pre_interview_report_check_10 CHECK (needs_regeneration IN ('Y', 'N'))
);
COMMENT ON TABLE new_grad_pre_interview_report IS '사전 리포트';
COMMENT ON COLUMN new_grad_pre_interview_report.pre_interview_report_id IS '사전 리포트 ID. NGP + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리(앞을 0으로 채움). 예 NGP2026120400000001. 만들 때 매기고 바꾸지 않는다';
COMMENT ON COLUMN new_grad_pre_interview_report.recruitment_id IS '채용 시즌 → new_grad_recruitment.recruitment_id(new-grad-db.md 3.1)';
COMMENT ON COLUMN new_grad_pre_interview_report.applicant_number IS '접수번호. 신입 지원자 표와 (시즌, 접수번호) 글자로 잇는다(외래 키 없음, 2.3의 1번)';
COMMENT ON COLUMN new_grad_pre_interview_report.generation_status IS '상태. RUNNING(만드는 중) · RETRY(다시 시도 기다림) · SUCCEEDED(만들어짐) · FAILED(실패)';
COMMENT ON COLUMN new_grad_pre_interview_report.attempt_count IS '이 한 번 만들기에 시도한 횟수. 시작할 때 1, 다시 시도할 때마다 1씩 는다(2.1). 최대는 서버 설정(임시 3번)';
COMMENT ON COLUMN new_grad_pre_interview_report.last_attempted_at IS '마지막으로 시도를 시작한 때. 처음에는 등록일과 같다. 만드는 중이 오래 끝나지 않는 줄을 찾는 데 쓴다';
COMMENT ON COLUMN new_grad_pre_interview_report.next_attempt_at IS '다음에 다시 시도할 때. 다시 시도 기다림(RETRY)일 때만 채운다';
COMMENT ON COLUMN new_grad_pre_interview_report.content IS '사전 리포트 전체(JSON 하나). 모양은 ../20261201/ 3.27과 같다. 다 만들기 전 · 실패는 NULL';
COMMENT ON COLUMN new_grad_pre_interview_report.failure_reason IS '실패 까닭. 다시 시도 기다림 · 실패면 마지막 오류. 질문 묶음은 개수 부족의 까닭도 적는다';
COMMENT ON COLUMN new_grad_pre_interview_report.ai_model_name IS '만들 때 쓴 AI 모델 이름. 시작하기 전에 실패했으면 NULL';
COMMENT ON COLUMN new_grad_pre_interview_report.prompt_version IS '만들 때 쓴 지시문 판(서버가 정한 글자, 예 common-report-v1. 2026-12-15). 시작하기 전에 실패했으면 NULL. 그 전에 만든 줄은 NULL';
COMMENT ON COLUMN new_grad_pre_interview_report.creation_cause IS '만든 까닭. FIRST(처음) · APPLICANT_INFO_CHANGED(지원자 정보가 바뀜) · MANUAL(사람이 다시 만들기를 누름)';
COMMENT ON COLUMN new_grad_pre_interview_report.is_current IS '지금 쓰는 줄인가. 다 만든 줄만 Y 가 될 수 있다(2.2의 1번)';
COMMENT ON COLUMN new_grad_pre_interview_report.needs_regeneration IS '다시 만들 것인가(2.3의 2번)';
COMMENT ON COLUMN new_grad_pre_interview_report.generated_at IS '다 만든 때. 결과가 나오면 채운다';
COMMENT ON COLUMN new_grad_pre_interview_report.is_deleted IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값)';
COMMENT ON COLUMN new_grad_pre_interview_report.created_by IS '등록아이디. 만들기를 누른 사람의 사번. 저녁 자동 생성은 SYSTEM';
COMMENT ON COLUMN new_grad_pre_interview_report.created_at IS '등록일. 만들기 시작한 때';
COMMENT ON COLUMN new_grad_pre_interview_report.updated_by IS '수정아이디. 마지막으로 고친 사람의 사번. 처음 넣을 때는 등록아이디와 같다. 다시 시도 · 상태 바꾸기 등 시스템이 고치면 SYSTEM';
COMMENT ON COLUMN new_grad_pre_interview_report.updated_at IS '수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다';
-- ID: 'NGP' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(new_grad_sequence.NEXTVAL, 8, '0'). 시퀀스는 sequences.sql 이 먼저 만든다
ALTER TABLE new_grad_pre_interview_report ADD CONSTRAINT new_grad_pre_interview_report_recruitment_id_foreign_key FOREIGN KEY (recruitment_id) REFERENCES new_grad_recruitment(recruitment_id);
CREATE UNIQUE INDEX new_grad_pre_interview_report_current_unique ON new_grad_pre_interview_report (CASE WHEN is_current = 'Y' AND is_deleted = 'N' THEN recruitment_id END, CASE WHEN is_current = 'Y' AND is_deleted = 'N' THEN applicant_number END);
CREATE INDEX new_grad_pre_interview_report_recruitment_id_applicant_number_index ON new_grad_pre_interview_report (recruitment_id, applicant_number);
CREATE INDEX new_grad_pre_interview_report_generation_status_next_attempt_at_index ON new_grad_pre_interview_report (generation_status, next_attempt_at);

-- 면접 종류별 리포트(2026-12-14 사용자 결정: 면접별 요약과 면접 중 핵심 검증사항을 지원자 × 면접 종류마다 한 묶음으로)
CREATE TABLE new_grad_interview_kind_report (
  kind_report_id           VARCHAR2(20 CHAR) NOT NULL,
  recruitment_id           VARCHAR2(20 CHAR) NOT NULL,
  applicant_number         VARCHAR2(20 CHAR) NOT NULL,
  agent_id                 VARCHAR2(20 CHAR) NOT NULL,
  pre_interview_report_id  VARCHAR2(20 CHAR),
  generation_status        VARCHAR2(20 CHAR) NOT NULL,
  attempt_count            NUMBER(2) DEFAULT 1 NOT NULL,
  last_attempted_at        TIMESTAMP NOT NULL,
  next_attempt_at          TIMESTAMP,
  failure_reason           VARCHAR2(1000 CHAR),
  summary_items            CLOB,
  check_points             CLOB,
  career_summary           CLOB,
  ai_model_name            VARCHAR2(100 CHAR),
  prompt_version           VARCHAR2(30 CHAR),
  creation_cause           VARCHAR2(30 CHAR) NOT NULL,
  is_current               VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  needs_regeneration       VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  generated_at             TIMESTAMP,
  is_deleted               VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  created_by               VARCHAR2(30 CHAR) NOT NULL,
  created_at               TIMESTAMP NOT NULL,
  updated_by               VARCHAR2(30 CHAR) NOT NULL,
  updated_at               TIMESTAMP NOT NULL,
  CONSTRAINT new_grad_interview_kind_report_primary_key PRIMARY KEY (kind_report_id),
  CONSTRAINT new_grad_interview_kind_report_check_1 CHECK (is_deleted IN ('Y', 'N')),
  CONSTRAINT new_grad_interview_kind_report_check_2 CHECK (REGEXP_LIKE(kind_report_id, '^NGK[0-9]{16}$')),
  CONSTRAINT new_grad_interview_kind_report_check_3 CHECK (generation_status IN ('RUNNING', 'RETRY', 'SUCCEEDED', 'FAILED')),
  CONSTRAINT new_grad_interview_kind_report_check_4 CHECK ((generation_status = 'RETRY' AND next_attempt_at IS NOT NULL) OR (generation_status <> 'RETRY' AND next_attempt_at IS NULL)),
  CONSTRAINT new_grad_interview_kind_report_check_5 CHECK (is_current = 'N' OR generation_status = 'SUCCEEDED'),
  CONSTRAINT new_grad_interview_kind_report_check_6 CHECK (attempt_count >= 1),
  CONSTRAINT new_grad_interview_kind_report_check_7 CHECK (creation_cause IN ('FIRST', 'APPLICANT_INFO_CHANGED', 'MANUAL')),
  CONSTRAINT new_grad_interview_kind_report_check_9 CHECK (is_current IN ('Y', 'N')),
  CONSTRAINT new_grad_interview_kind_report_check_10 CHECK (needs_regeneration IN ('Y', 'N'))
);
COMMENT ON TABLE new_grad_interview_kind_report IS '면접 종류별 리포트(지원자 × 면접 종류마다 요약 + 확인할 점을 한 번 만든 것)';
COMMENT ON COLUMN new_grad_interview_kind_report.kind_report_id IS '면접 종류별 리포트 ID. NGK + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리(앞을 0으로 채움). 예 NGK2026121400000001';
COMMENT ON COLUMN new_grad_interview_kind_report.recruitment_id IS '채용 시즌 → new_grad_recruitment.recruitment_id';
COMMENT ON COLUMN new_grad_interview_kind_report.applicant_number IS '접수번호. 신입 지원자 표와 (시즌, 접수번호) 글자로 잇는다(외래 키 없음)';
COMMENT ON COLUMN new_grad_interview_kind_report.agent_id IS '면접 종류 → agent.agent_id. 지원자 × 면접 종류마다 따로 만든다';
COMMENT ON COLUMN new_grad_interview_kind_report.pre_interview_report_id IS '만들 때 쓴 사전 리포트(공통 부분) → new_grad_pre_interview_report.pre_interview_report_id. 없었거나 실패했으면 NULL';
COMMENT ON COLUMN new_grad_interview_kind_report.generation_status IS '상태. RUNNING(만드는 중) · RETRY(다시 시도 기다림) · SUCCEEDED(만들어짐) · FAILED(실패). 요약과 확인할 점이 모두 끝나야 SUCCEEDED';
COMMENT ON COLUMN new_grad_interview_kind_report.attempt_count IS '이 한 번 만들기에 시도한 횟수. 시작할 때 1, 다시 시도할 때마다 1씩 는다';
COMMENT ON COLUMN new_grad_interview_kind_report.last_attempted_at IS '마지막으로 시도를 시작한 때';
COMMENT ON COLUMN new_grad_interview_kind_report.next_attempt_at IS '다음에 다시 시도할 때. 다시 시도 기다림(RETRY)일 때만 채운다';
COMMENT ON COLUMN new_grad_interview_kind_report.failure_reason IS '실패 까닭. 다시 시도 기다림 · 실패면 마지막 오류';
COMMENT ON COLUMN new_grad_interview_kind_report.summary_items IS '요약(화면의 경험기반 행동 · 역량 요약 / 전문지식 · 실무역량 요약). JSON 배열 [{ questionTypeId, questionTypeName, summary, sources[] }]: 질문 유형마다 하나, 질문을 고를 차례대로. 다 만들기 전 · 실패는 NULL(2026-12-15. 그전에는 표 new_grad_check_point)';
COMMENT ON COLUMN new_grad_interview_kind_report.check_points IS '면접 중 핵심 검증사항. JSON 배열 [{ questionTypeId, questionTypeName, title, content }]: 만든 질문 유형만, 요약과 같은 차례. 질문은 묶음의 이 줄에서 같은 질문 유형의 것을 쓴다. 다 만들기 전 · 실패는 NULL(2026-12-15)';
COMMENT ON COLUMN new_grad_interview_kind_report.career_summary IS '그 면접 종류에서 볼 학력 · 경력 요약. JSON { headline, text }(화면 사전 리포트의 학력 · 경력 요약). AI 가 쓰지 않았거나 다 만들기 전 · 실패는 NULL이고, 그때 화면은 공통 이력을 보인다(2026-12-15)';
COMMENT ON COLUMN new_grad_interview_kind_report.ai_model_name IS '만들 때 쓴 AI 모델 이름. 시작하기 전에 실패했으면 NULL';
COMMENT ON COLUMN new_grad_interview_kind_report.prompt_version IS '만들 때 쓴 지시문 판(서버가 정한 글자, 예 kind-report-v2). 시작하기 전에 실패했으면 NULL';
COMMENT ON COLUMN new_grad_interview_kind_report.creation_cause IS '만든 까닭. FIRST(처음) · APPLICANT_INFO_CHANGED(지원자 정보가 바뀜) · MANUAL(사람이 다시 만들기를 누름)';
COMMENT ON COLUMN new_grad_interview_kind_report.is_current IS '지금 쓰는 줄인가. 다 만든 줄만 Y 가 될 수 있다. (시즌, 접수번호, 에이전트)마다 하나';
COMMENT ON COLUMN new_grad_interview_kind_report.needs_regeneration IS '다시 만들 것인가(지원자 정보가 바뀜)';
COMMENT ON COLUMN new_grad_interview_kind_report.generated_at IS '다 만든 때. 결과가 나오면 채운다';
COMMENT ON COLUMN new_grad_interview_kind_report.is_deleted IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값)';
COMMENT ON COLUMN new_grad_interview_kind_report.created_by IS '등록아이디. 만들기를 누른 사람의 사번. 저녁 자동 생성은 SYSTEM';
COMMENT ON COLUMN new_grad_interview_kind_report.created_at IS '등록일. 만들기 시작한 때';
COMMENT ON COLUMN new_grad_interview_kind_report.updated_by IS '수정아이디. 마지막으로 고친 사람의 사번. 처음 넣을 때는 등록아이디와 같다. 다시 시도 · 상태 바꾸기 등 시스템이 고치면 SYSTEM';
COMMENT ON COLUMN new_grad_interview_kind_report.updated_at IS '수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다';
-- ID: 'NGK' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(new_grad_sequence.NEXTVAL, 8, '0'). 시퀀스는 sequences.sql 이 먼저 만든다
ALTER TABLE new_grad_interview_kind_report ADD CONSTRAINT new_grad_interview_kind_report_recruitment_id_foreign_key FOREIGN KEY (recruitment_id) REFERENCES new_grad_recruitment(recruitment_id);
ALTER TABLE new_grad_interview_kind_report ADD CONSTRAINT new_grad_interview_kind_report_agent_id_foreign_key FOREIGN KEY (agent_id) REFERENCES agent(agent_id);
ALTER TABLE new_grad_interview_kind_report ADD CONSTRAINT new_grad_interview_kind_report_pre_interview_report_id_foreign_key FOREIGN KEY (pre_interview_report_id) REFERENCES new_grad_pre_interview_report(pre_interview_report_id);
CREATE UNIQUE INDEX new_grad_interview_kind_report_current_unique ON new_grad_interview_kind_report (CASE WHEN is_current = 'Y' AND is_deleted = 'N' THEN recruitment_id END, CASE WHEN is_current = 'Y' AND is_deleted = 'N' THEN applicant_number END, CASE WHEN is_current = 'Y' AND is_deleted = 'N' THEN agent_id END);
CREATE INDEX new_grad_interview_kind_report_recruitment_id_applicant_number_index ON new_grad_interview_kind_report (recruitment_id, applicant_number);
CREATE INDEX new_grad_interview_kind_report_agent_id_index ON new_grad_interview_kind_report (agent_id);
CREATE INDEX new_grad_interview_kind_report_pre_interview_report_id_index ON new_grad_interview_kind_report (pre_interview_report_id);
CREATE INDEX new_grad_interview_kind_report_generation_status_next_attempt_at_index ON new_grad_interview_kind_report (generation_status, next_attempt_at);

-- 질문 묶음
CREATE TABLE new_grad_question_set (
  question_set_id             VARCHAR2(20 CHAR) NOT NULL,
  recruitment_id              VARCHAR2(20 CHAR) NOT NULL,
  agent_id                    VARCHAR2(20 CHAR) NOT NULL,
  applicant_number            VARCHAR2(20 CHAR) NOT NULL,
  persona_id                  VARCHAR2(20 CHAR),
  pre_interview_report_id     VARCHAR2(20 CHAR),
  kind_report_id              VARCHAR2(20 CHAR),
  regeneration_scope          VARCHAR2(20 CHAR) NOT NULL,
  base_question_set_id        VARCHAR2(20 CHAR),
  default_question_set_id     VARCHAR2(20 CHAR),
  target_question_count       NUMBER(2) NOT NULL,
  generation_result           VARCHAR2(20 CHAR) NOT NULL,
  attempt_count               NUMBER(2) DEFAULT 1 NOT NULL,
  last_attempted_at           TIMESTAMP NOT NULL,
  next_attempt_at             TIMESTAMP,
  failure_reason              VARCHAR2(1000 CHAR),
  ai_model_name               VARCHAR2(100 CHAR),
  prompt_version              VARCHAR2(30 CHAR),
  creation_cause              VARCHAR2(30 CHAR) NOT NULL,
  is_current                  VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  needs_regeneration          VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  generated_at                TIMESTAMP,
  is_deleted                  VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  created_by                  VARCHAR2(30 CHAR) NOT NULL,
  created_at                  TIMESTAMP NOT NULL,
  updated_by                  VARCHAR2(30 CHAR) NOT NULL,
  updated_at                  TIMESTAMP NOT NULL,
  CONSTRAINT new_grad_question_set_primary_key PRIMARY KEY (question_set_id),
  CONSTRAINT new_grad_question_set_check_1 CHECK (is_deleted IN ('Y', 'N')),
  CONSTRAINT new_grad_question_set_check_2 CHECK (REGEXP_LIKE(question_set_id, '^NGQ[0-9]{16}$')),
  CONSTRAINT new_grad_question_set_check_5 CHECK (regeneration_scope IN ('ALL', 'SELECTED')),
  CONSTRAINT new_grad_question_set_check_6 CHECK ((regeneration_scope = 'ALL' AND base_question_set_id IS NULL) OR (regeneration_scope = 'SELECTED' AND base_question_set_id IS NOT NULL)),
  CONSTRAINT new_grad_question_set_check_7 CHECK (target_question_count BETWEEN 1 AND 10),
  CONSTRAINT new_grad_question_set_check_8 CHECK (generation_result IN ('RUNNING', 'RETRY', 'OK', 'SHORT', 'FALLBACK', 'FAILED')),
  CONSTRAINT new_grad_question_set_check_9 CHECK ((generation_result = 'RETRY' AND next_attempt_at IS NOT NULL) OR (generation_result <> 'RETRY' AND next_attempt_at IS NULL)),
  CONSTRAINT new_grad_question_set_check_10 CHECK (is_current = 'N' OR generation_result IN ('OK', 'SHORT', 'FALLBACK')),
  CONSTRAINT new_grad_question_set_check_11 CHECK (attempt_count >= 1),
  CONSTRAINT new_grad_question_set_check_12 CHECK (creation_cause IN ('FIRST', 'APPLICANT_INFO_CHANGED', 'MANUAL')),
  CONSTRAINT new_grad_question_set_check_14 CHECK (is_current IN ('Y', 'N')),
  CONSTRAINT new_grad_question_set_check_15 CHECK (needs_regeneration IN ('Y', 'N')),
  CONSTRAINT new_grad_question_set_check_16 CHECK (needs_regeneration = 'N' OR default_question_set_id IS NULL),
  CONSTRAINT new_grad_question_set_check_17 CHECK (default_question_set_id IS NULL OR persona_id IS NOT NULL)
);
COMMENT ON TABLE new_grad_question_set IS '질문 묶음';
COMMENT ON COLUMN new_grad_question_set.question_set_id IS '질문 묶음 ID. NGQ + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리(앞을 0으로 채움). 예 NGQ2026120400000001. 만들 때 매기고 바꾸지 않는다';
COMMENT ON COLUMN new_grad_question_set.recruitment_id IS '채용 시즌 → new_grad_recruitment.recruitment_id(new-grad-db.md 3.1)';
COMMENT ON COLUMN new_grad_question_set.agent_id IS '어느 에이전트(유형 × 면접 종류)로 만든 질문인가 → agent.agent_id(agent-db.md). 면접 일정과는 agent.interview_kind_code 로 잇는다(2026-12-04 에이전트 설계: 신입에도 새 면접 종류를 더할 수 있어 면접 종류 코드 대신)';
COMMENT ON COLUMN new_grad_question_set.applicant_number IS '접수번호. 신입 지원자 표와 (시즌, 접수번호) 글자로 잇는다(외래 키 없음, 2.3의 1번)';
COMMENT ON COLUMN new_grad_question_set.persona_id IS '만들 때 쓴 페르소나 → persona.persona_id(persona-db.md). NULL = 페르소나 없이(2026-12-15 부터 기본 묶음은 늘 NULL). 페르소나 묶음은 반드시';
COMMENT ON COLUMN new_grad_question_set.pre_interview_report_id IS '만들 때 쓴 사전 리포트 → new_grad_pre_interview_report.pre_interview_report_id. 리포트가 실패했으면 NULL';
COMMENT ON COLUMN new_grad_question_set.kind_report_id IS '만들 때 쓴 면접 종류별 리포트 → new_grad_interview_kind_report.kind_report_id. 없었거나 실패했으면 NULL(확인할 점 없이 만든 묶음)';
COMMENT ON COLUMN new_grad_question_set.regeneration_scope IS '만든 범위. ALL(전체. 처음 · 저녁 자동 생성도) · SELECTED(고른 질문만, ../20261201/ 3.26의 6번)';
COMMENT ON COLUMN new_grad_question_set.base_question_set_id IS '고른 질문만 다시 만들 때 바탕 묶음 → new_grad_question_set.question_set_id. ALL 이면 NULL';
COMMENT ON COLUMN new_grad_question_set.default_question_set_id IS '페르소나 묶음이 말투를 바꾼 기본 묶음 → new_grad_question_set.question_set_id(2026-12-15). 페르소나 묶음만 채운다. NULL = 기본 묶음, 값이 있으면 페르소나 묶음(만든 쪽 칸 creator_kind 는 2026-12-15 에 없앴다)';
COMMENT ON COLUMN new_grad_question_set.target_question_count IS '목표 질문 수(1~10). 만들기 시작할 때 질문 준비의 최대 질문 수를 옮겨 적는다';
COMMENT ON COLUMN new_grad_question_set.generation_result IS '상태 · 결과. RUNNING(만드는 중) · RETRY(다시 시도 기다림) · OK(정상) · SHORT(개수 부족) · FALLBACK(대체 질문이 들어감) · FAILED(실패)';
COMMENT ON COLUMN new_grad_question_set.attempt_count IS '이 한 번 만들기에 시도한 횟수. 시작할 때 1, 다시 시도할 때마다 1씩 는다(2.1). 최대는 서버 설정(임시 3번)';
COMMENT ON COLUMN new_grad_question_set.last_attempted_at IS '마지막으로 시도를 시작한 때. 처음에는 등록일과 같다. 만드는 중이 오래 끝나지 않는 줄을 찾는 데 쓴다';
COMMENT ON COLUMN new_grad_question_set.next_attempt_at IS '다음에 다시 시도할 때. 다시 시도 기다림(RETRY)일 때만 채운다';
COMMENT ON COLUMN new_grad_question_set.failure_reason IS '실패 까닭. 다시 시도 기다림 · 실패면 마지막 오류. 질문 묶음은 개수 부족의 까닭도 적는다';
COMMENT ON COLUMN new_grad_question_set.ai_model_name IS '만들 때 쓴 AI 모델 이름. 시작하기 전에 실패했으면 NULL';
COMMENT ON COLUMN new_grad_question_set.prompt_version IS '만들 때 쓴 지시문 판(서버가 정한 글자. 기본 묶음 questions-v1, 페르소나 묶음 restyle-v1. 2026-12-15). 시작하기 전에 실패했으면 NULL. 그 전에 만든 줄은 NULL';
COMMENT ON COLUMN new_grad_question_set.creation_cause IS '만든 까닭. FIRST(처음) · APPLICANT_INFO_CHANGED(지원자 정보가 바뀜) · MANUAL(사람이 다시 만들기를 누름)';
COMMENT ON COLUMN new_grad_question_set.is_current IS '지금 쓰는 줄인가. 다 만든 줄만 Y 가 될 수 있다(2.2의 1번)';
COMMENT ON COLUMN new_grad_question_set.needs_regeneration IS '다시 만들 것인가(2.3의 2번)';
COMMENT ON COLUMN new_grad_question_set.generated_at IS '다 만든 때. 결과가 나오면 채운다';
COMMENT ON COLUMN new_grad_question_set.is_deleted IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값)';
COMMENT ON COLUMN new_grad_question_set.created_by IS '등록아이디. 만들기를 누른 사람의 사번. 저녁 자동 생성은 SYSTEM';
COMMENT ON COLUMN new_grad_question_set.created_at IS '등록일. 만들기 시작한 때';
COMMENT ON COLUMN new_grad_question_set.updated_by IS '수정아이디. 마지막으로 고친 사람의 사번. 처음 넣을 때는 등록아이디와 같다. 다시 시도 · 상태 바꾸기 등 시스템이 고치면 SYSTEM';
COMMENT ON COLUMN new_grad_question_set.updated_at IS '수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다';
-- ID: 'NGQ' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(question_sequence.NEXTVAL, 8, '0'). 시퀀스는 sequences.sql 이 먼저 만든다
ALTER TABLE new_grad_question_set ADD CONSTRAINT new_grad_question_set_recruitment_id_foreign_key FOREIGN KEY (recruitment_id) REFERENCES new_grad_recruitment(recruitment_id);
ALTER TABLE new_grad_question_set ADD CONSTRAINT new_grad_question_set_pre_interview_report_id_foreign_key FOREIGN KEY (pre_interview_report_id) REFERENCES new_grad_pre_interview_report(pre_interview_report_id);
ALTER TABLE new_grad_question_set ADD CONSTRAINT new_grad_question_set_kind_report_id_foreign_key FOREIGN KEY (kind_report_id) REFERENCES new_grad_interview_kind_report(kind_report_id);
ALTER TABLE new_grad_question_set ADD CONSTRAINT new_grad_question_set_base_question_set_id_foreign_key FOREIGN KEY (base_question_set_id) REFERENCES new_grad_question_set(question_set_id);
ALTER TABLE new_grad_question_set ADD CONSTRAINT new_grad_question_set_default_question_set_id_foreign_key FOREIGN KEY (default_question_set_id) REFERENCES new_grad_question_set(question_set_id);
ALTER TABLE new_grad_question_set ADD CONSTRAINT new_grad_question_set_persona_id_foreign_key FOREIGN KEY (persona_id) REFERENCES persona(persona_id);
ALTER TABLE new_grad_question_set ADD CONSTRAINT new_grad_question_set_agent_id_foreign_key FOREIGN KEY (agent_id) REFERENCES agent(agent_id);
CREATE UNIQUE INDEX new_grad_question_set_current_unique ON new_grad_question_set (CASE WHEN is_current = 'Y' AND is_deleted = 'N' THEN recruitment_id END, CASE WHEN is_current = 'Y' AND is_deleted = 'N' THEN agent_id END, CASE WHEN is_current = 'Y' AND is_deleted = 'N' THEN applicant_number END, CASE WHEN is_current = 'Y' AND is_deleted = 'N' THEN CASE WHEN default_question_set_id IS NOT NULL THEN persona_id ELSE '-' END END);
CREATE INDEX new_grad_question_set_recruitment_id_agent_id_applicant_number_index ON new_grad_question_set (recruitment_id, agent_id, applicant_number);
CREATE INDEX new_grad_question_set_agent_id_index ON new_grad_question_set (agent_id);
CREATE INDEX new_grad_question_set_generation_result_next_attempt_at_index ON new_grad_question_set (generation_result, next_attempt_at);
CREATE INDEX new_grad_question_set_pre_interview_report_id_index ON new_grad_question_set (pre_interview_report_id);
CREATE INDEX new_grad_question_set_kind_report_id_index ON new_grad_question_set (kind_report_id);
CREATE INDEX new_grad_question_set_base_question_set_id_index ON new_grad_question_set (base_question_set_id);
CREATE INDEX new_grad_question_set_persona_id_index ON new_grad_question_set (persona_id);
CREATE INDEX new_grad_question_set_default_question_set_id_index ON new_grad_question_set (default_question_set_id);

-- 면접 질문
CREATE TABLE new_grad_question (
  question_id             VARCHAR2(20 CHAR) NOT NULL,
  question_set_id         VARCHAR2(20 CHAR) NOT NULL,
  parent_question_id      VARCHAR2(20 CHAR),
  question_type_id        VARCHAR2(20 CHAR),
  question_type_name      VARCHAR2(100 CHAR),
  question_type_priority  NUMBER(10),
  copied_from_question_id VARCHAR2(20 CHAR),
  default_question_id     VARCHAR2(20 CHAR),
  sequence_number         NUMBER(3) NOT NULL,
  question_text           VARCHAR2(1000 CHAR) NOT NULL,
  is_fallback             VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  first_question_score    NUMBER(3),
  expected_answer_types   VARCHAR2(400 CHAR),
  evaluation_guide        VARCHAR2(400 CHAR),
  is_deleted              VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  created_by              VARCHAR2(30 CHAR) NOT NULL,
  created_at              TIMESTAMP NOT NULL,
  updated_by              VARCHAR2(30 CHAR) NOT NULL,
  updated_at              TIMESTAMP NOT NULL,
  CONSTRAINT new_grad_question_primary_key PRIMARY KEY (question_id),
  CONSTRAINT new_grad_question_check_1 CHECK (is_deleted IN ('Y', 'N')),
  CONSTRAINT new_grad_question_check_2 CHECK (REGEXP_LIKE(question_id, '^NGI[0-9]{16}$')),
  CONSTRAINT new_grad_question_check_3 CHECK (is_fallback IN ('Y', 'N')),
  CONSTRAINT new_grad_question_check_4 CHECK (sequence_number >= 1),
  CONSTRAINT new_grad_question_check_5 CHECK (parent_question_id IS NULL OR parent_question_id <> question_id),
  CONSTRAINT new_grad_question_check_7 CHECK (first_question_score IS NULL OR (first_question_score BETWEEN 0 AND 100)),
  CONSTRAINT new_grad_question_check_8 CHECK (default_question_id IS NULL OR default_question_id <> question_id),
  CONSTRAINT new_grad_question_check_10 CHECK (parent_question_id IS NULL OR (question_type_id IS NULL AND question_type_name IS NULL AND question_type_priority IS NULL AND is_fallback = 'N' AND first_question_score IS NULL AND expected_answer_types IS NULL AND evaluation_guide IS NULL)),
);
COMMENT ON TABLE new_grad_question IS '면접 질문';
COMMENT ON COLUMN new_grad_question.question_id IS '질문 ID. NGI + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리(앞을 0으로 채움). 예 NGI2026120400000001. 만들 때 매기고 바꾸지 않는다';
COMMENT ON COLUMN new_grad_question.question_set_id IS '어느 묶음의 질문인가 → new_grad_question_set.question_set_id';
COMMENT ON COLUMN new_grad_question.parent_question_id IS '예상 꼬리 질문이면 위 질문 → new_grad_question.question_id. 준비된 질문은 NULL. 꼬리 질문이면 질문 유형 · 우선순위 · 대체 질문 · 첫 질문 지수 · 예상 답변 유형 · 평가 가이드는 비어 있다(check_10. 2026-12-15)';
COMMENT ON COLUMN new_grad_question.question_type_id IS '어느 질문 유형으로 만들었나 → question_type.question_type_id(agent-db.md). 예상 꼬리 질문이나 질문 유형 없이 만든 질문은 NULL. 질문 유형을 지워도(지움 표시) 그대로 가리킨다';
COMMENT ON COLUMN new_grad_question.question_type_name IS '만든 때의 질문 유형 이름. 질문 유형을 고치거나 지워도 남는다';
COMMENT ON COLUMN new_grad_question.question_type_priority IS '만든 때의 질문 유형 우선순위(화면의 "우선순위 n"). 예상 꼬리 질문이거나 질문 유형 없이 만들었으면 NULL';
COMMENT ON COLUMN new_grad_question.copied_from_question_id IS '고른 질문만 다시 만들 때 바탕 묶음에서 그대로 옮겨 적은 줄이면 그 줄 → new_grad_question.question_id. NULL = 이 묶음에서 AI가 만든 줄';
COMMENT ON COLUMN new_grad_question.default_question_id IS '페르소나 묶음의 줄이면 짝인 기본 묶음의 줄 → new_grad_question.question_id(2026-12-15). 순서 · 유형 · 확인할 점은 그 줄과 같고 글만 다르다. 그 밖에는 NULL';
COMMENT ON COLUMN new_grad_question.sequence_number IS '순서. 준비된 질문은 묶음 안, 예상 꼬리 질문은 위 질문 안에서 1부터';
COMMENT ON COLUMN new_grad_question.question_text IS '질문 글';
COMMENT ON COLUMN new_grad_question.is_fallback IS '대체 질문인가(AI가 못 만들어 질문 유형의 대체 질문을 넣음)';
COMMENT ON COLUMN new_grad_question.first_question_score IS '첫 질문 지수 0 ~ 100. 면접의 첫 질문으로 얼마나 알맞은가(AI가 매김). 확인할 점에서 만든 준비된 질문만, 그 밖에는 NULL(2026-12-15. v9 목업의 질문 상세)';
COMMENT ON COLUMN new_grad_question.expected_answer_types IS '예상 답변 유형. AI가 쓴 줄들을 줄바꿈으로 잇는다(0 ~ 4줄). 확인할 점에서 만든 준비된 질문만(2026-12-15)';
COMMENT ON COLUMN new_grad_question.evaluation_guide IS '평가 가이드. 답을 볼 기준을 줄바꿈으로 잇는다(0 ~ 4줄). 확인할 점에서 만든 준비된 질문만(2026-12-15)';
COMMENT ON COLUMN new_grad_question.is_deleted IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값)';
COMMENT ON COLUMN new_grad_question.created_by IS '등록아이디. 만들기를 누른 사람의 사번. 저녁 자동 생성은 SYSTEM';
COMMENT ON COLUMN new_grad_question.created_at IS '등록일. 만들기 시작한 때';
COMMENT ON COLUMN new_grad_question.updated_by IS '수정아이디. 마지막으로 고친 사람의 사번. 처음 넣을 때는 등록아이디와 같다. 다시 시도 · 상태 바꾸기 등 시스템이 고치면 SYSTEM';
COMMENT ON COLUMN new_grad_question.updated_at IS '수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다';
-- ID: 'NGI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(question_sequence.NEXTVAL, 8, '0'). 시퀀스는 sequences.sql 이 먼저 만든다
ALTER TABLE new_grad_question ADD CONSTRAINT new_grad_question_question_set_id_foreign_key FOREIGN KEY (question_set_id) REFERENCES new_grad_question_set(question_set_id);
ALTER TABLE new_grad_question ADD CONSTRAINT new_grad_question_parent_question_id_foreign_key FOREIGN KEY (parent_question_id) REFERENCES new_grad_question(question_id);
ALTER TABLE new_grad_question ADD CONSTRAINT new_grad_question_copied_from_question_id_foreign_key FOREIGN KEY (copied_from_question_id) REFERENCES new_grad_question(question_id);
ALTER TABLE new_grad_question ADD CONSTRAINT new_grad_question_default_question_id_foreign_key FOREIGN KEY (default_question_id) REFERENCES new_grad_question(question_id);
ALTER TABLE new_grad_question ADD CONSTRAINT new_grad_question_question_type_id_foreign_key FOREIGN KEY (question_type_id) REFERENCES question_type(question_type_id);
CREATE UNIQUE INDEX new_grad_question_order_unique ON new_grad_question (question_set_id, NVL(parent_question_id, '-'), sequence_number);
CREATE INDEX new_grad_question_parent_question_id_index ON new_grad_question (parent_question_id);
CREATE INDEX new_grad_question_copied_from_question_id_index ON new_grad_question (copied_from_question_id);
CREATE INDEX new_grad_question_default_question_id_index ON new_grad_question (default_question_id);
CREATE INDEX new_grad_question_question_type_id_index ON new_grad_question (question_type_id);

-- 물었음 표시
CREATE TABLE new_grad_question_asked_mark (
  question_id     VARCHAR2(20 CHAR) NOT NULL,
  employee_number VARCHAR2(30 CHAR) NOT NULL,
  is_deleted      VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  created_by      VARCHAR2(30 CHAR) NOT NULL,
  created_at      TIMESTAMP NOT NULL,
  updated_by      VARCHAR2(30 CHAR) NOT NULL,
  updated_at      TIMESTAMP NOT NULL,
  CONSTRAINT new_grad_question_asked_mark_primary_key PRIMARY KEY (question_id, employee_number),
  CONSTRAINT new_grad_question_asked_mark_check_1 CHECK (is_deleted IN ('Y', 'N'))
);
COMMENT ON TABLE new_grad_question_asked_mark IS '물었음 표시';
COMMENT ON COLUMN new_grad_question_asked_mark.question_id IS '물은 질문(준비된 질문 · 예상 꼬리 질문) → new_grad_question.question_id';
COMMENT ON COLUMN new_grad_question_asked_mark.employee_number IS '표시한 면접위원의 사번(사내 유저 표 USERS.EMP_NO, 외래 키 없음). 그 면접의 면접위원만';
COMMENT ON COLUMN new_grad_question_asked_mark.is_deleted IS '삭제 유무. 늘 N(표시를 끄면 줄을 실제로 지운다. 공통 칸이라 둔다)';
COMMENT ON COLUMN new_grad_question_asked_mark.created_by IS '등록아이디. 표시한 면접위원의 사번';
COMMENT ON COLUMN new_grad_question_asked_mark.created_at IS '등록일. 표시한 때';
COMMENT ON COLUMN new_grad_question_asked_mark.updated_by IS '수정아이디. 등록아이디와 같다(표시는 고치지 않고, 끄면 줄을 지운다)';
COMMENT ON COLUMN new_grad_question_asked_mark.updated_at IS '수정일. 등록일과 같다(표시는 고치지 않고, 끄면 줄을 지운다)';
ALTER TABLE new_grad_question_asked_mark ADD CONSTRAINT new_grad_question_asked_mark_question_id_foreign_key FOREIGN KEY (question_id) REFERENCES new_grad_question(question_id);
CREATE INDEX new_grad_question_asked_mark_employee_number_index ON new_grad_question_asked_mark (employee_number);
