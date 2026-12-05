-- 새 구상(docs/20261204/new-grad-generation-db.md)의 신입 사전 리포트 · 질문 묶음 · 질문 · 판단 결과 · 물었음 표시 표 5개. Oracle 19c.
-- tools/db/build-newgrad-generation-20261204.js 가 만든다. 손으로 고치지 않는다.
-- 시퀀스는 sequences.sql, 채용 시즌(new_grad_recruitment)은 new-grad-db.sql 이 먼저 만든다.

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
  creation_cause           VARCHAR2(30 CHAR) NOT NULL,
  is_current               VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  needs_regeneration       VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  needs_regeneration_cause VARCHAR2(30 CHAR),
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
  CONSTRAINT new_grad_pre_interview_report_check_8 CHECK (needs_regeneration_cause IS NULL OR needs_regeneration_cause IN ('FIRST', 'APPLICANT_INFO_CHANGED', 'MANUAL')),
  CONSTRAINT new_grad_pre_interview_report_check_9 CHECK (is_current IN ('Y', 'N')),
  CONSTRAINT new_grad_pre_interview_report_check_10 CHECK (needs_regeneration IN ('Y', 'N')),
  CONSTRAINT new_grad_pre_interview_report_check_11 CHECK (needs_regeneration = 'N' OR needs_regeneration_cause IS NOT NULL)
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
COMMENT ON COLUMN new_grad_pre_interview_report.creation_cause IS '만든 까닭. FIRST(처음) · APPLICANT_INFO_CHANGED(지원자 정보가 바뀜) · MANUAL(사람이 다시 만들기를 누름)';
COMMENT ON COLUMN new_grad_pre_interview_report.is_current IS '지금 쓰는 줄인가. 다 만든 줄만 Y 가 될 수 있다(2.2의 1번)';
COMMENT ON COLUMN new_grad_pre_interview_report.needs_regeneration IS '다시 만들 것인가(2.3의 2번)';
COMMENT ON COLUMN new_grad_pre_interview_report.needs_regeneration_cause IS '다시 만들 까닭. 만든 까닭과 같은 값';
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

-- 질문 묶음
CREATE TABLE new_grad_question_set (
  question_set_id             VARCHAR2(20 CHAR) NOT NULL,
  recruitment_id              VARCHAR2(20 CHAR) NOT NULL,
  agent_id                    VARCHAR2(20 CHAR) NOT NULL,
  applicant_number            VARCHAR2(20 CHAR) NOT NULL,
  creator_kind                VARCHAR2(20 CHAR) NOT NULL,
  interviewer_employee_number VARCHAR2(30 CHAR),
  persona_id                  VARCHAR2(20 CHAR),
  pre_interview_report_id     VARCHAR2(20 CHAR),
  regeneration_scope          VARCHAR2(20 CHAR) NOT NULL,
  base_question_set_id        VARCHAR2(20 CHAR),
  target_question_count       NUMBER(2) NOT NULL,
  generation_result           VARCHAR2(20 CHAR) NOT NULL,
  attempt_count               NUMBER(2) DEFAULT 1 NOT NULL,
  last_attempted_at           TIMESTAMP NOT NULL,
  next_attempt_at             TIMESTAMP,
  failure_reason              VARCHAR2(1000 CHAR),
  ai_model_name               VARCHAR2(100 CHAR),
  creation_cause              VARCHAR2(30 CHAR) NOT NULL,
  is_current                  VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  needs_regeneration          VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  needs_regeneration_cause    VARCHAR2(30 CHAR),
  generated_at                TIMESTAMP,
  is_deleted                  VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  created_by                  VARCHAR2(30 CHAR) NOT NULL,
  created_at                  TIMESTAMP NOT NULL,
  updated_by                  VARCHAR2(30 CHAR) NOT NULL,
  updated_at                  TIMESTAMP NOT NULL,
  CONSTRAINT new_grad_question_set_primary_key PRIMARY KEY (question_set_id),
  CONSTRAINT new_grad_question_set_check_1 CHECK (is_deleted IN ('Y', 'N')),
  CONSTRAINT new_grad_question_set_check_2 CHECK (REGEXP_LIKE(question_set_id, '^NGQ[0-9]{16}$')),
  CONSTRAINT new_grad_question_set_check_3 CHECK (creator_kind IN ('DEFAULT', 'INTERVIEWER')),
  CONSTRAINT new_grad_question_set_check_4 CHECK ((creator_kind = 'DEFAULT' AND interviewer_employee_number IS NULL) OR (creator_kind = 'INTERVIEWER' AND interviewer_employee_number IS NOT NULL)),
  CONSTRAINT new_grad_question_set_check_5 CHECK (regeneration_scope IN ('ALL', 'SELECTED')),
  CONSTRAINT new_grad_question_set_check_6 CHECK ((regeneration_scope = 'ALL' AND base_question_set_id IS NULL) OR (regeneration_scope = 'SELECTED' AND base_question_set_id IS NOT NULL)),
  CONSTRAINT new_grad_question_set_check_7 CHECK (target_question_count BETWEEN 1 AND 10),
  CONSTRAINT new_grad_question_set_check_8 CHECK (generation_result IN ('RUNNING', 'RETRY', 'OK', 'SHORT', 'FALLBACK', 'FAILED')),
  CONSTRAINT new_grad_question_set_check_9 CHECK ((generation_result = 'RETRY' AND next_attempt_at IS NOT NULL) OR (generation_result <> 'RETRY' AND next_attempt_at IS NULL)),
  CONSTRAINT new_grad_question_set_check_10 CHECK (is_current = 'N' OR generation_result IN ('OK', 'SHORT', 'FALLBACK')),
  CONSTRAINT new_grad_question_set_check_11 CHECK (attempt_count >= 1),
  CONSTRAINT new_grad_question_set_check_12 CHECK (creation_cause IN ('FIRST', 'APPLICANT_INFO_CHANGED', 'MANUAL')),
  CONSTRAINT new_grad_question_set_check_13 CHECK (needs_regeneration_cause IS NULL OR needs_regeneration_cause IN ('FIRST', 'APPLICANT_INFO_CHANGED', 'MANUAL')),
  CONSTRAINT new_grad_question_set_check_14 CHECK (is_current IN ('Y', 'N')),
  CONSTRAINT new_grad_question_set_check_15 CHECK (needs_regeneration IN ('Y', 'N')),
  CONSTRAINT new_grad_question_set_check_16 CHECK (needs_regeneration = 'N' OR (creator_kind = 'DEFAULT' AND needs_regeneration_cause IS NOT NULL))
);
COMMENT ON TABLE new_grad_question_set IS '질문 묶음';
COMMENT ON COLUMN new_grad_question_set.question_set_id IS '질문 묶음 ID. NGQ + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리(앞을 0으로 채움). 예 NGQ2026120400000001. 만들 때 매기고 바꾸지 않는다';
COMMENT ON COLUMN new_grad_question_set.recruitment_id IS '채용 시즌 → new_grad_recruitment.recruitment_id(new-grad-db.md 3.1)';
COMMENT ON COLUMN new_grad_question_set.agent_id IS '어느 에이전트(유형 × 면접 종류)로 만든 질문인가 → agent.agent_id(agent-db.md). 면접 일정과는 agent.interview_kind_code 로 잇는다(2026-12-04 에이전트 설계: 신입에도 새 면접 종류를 더할 수 있어 면접 종류 코드 대신)';
COMMENT ON COLUMN new_grad_question_set.applicant_number IS '접수번호. 신입 지원자 표와 (시즌, 접수번호) 글자로 잇는다(외래 키 없음, 2.3의 1번)';
COMMENT ON COLUMN new_grad_question_set.creator_kind IS '만든 쪽. DEFAULT(기본) · INTERVIEWER(면접위원)';
COMMENT ON COLUMN new_grad_question_set.interviewer_employee_number IS '면접위원 묶음을 만든 면접위원의 사번(사내 유저 표, 외래 키 없음). 기본 묶음은 NULL';
COMMENT ON COLUMN new_grad_question_set.persona_id IS '만들 때 쓴 페르소나 → persona.persona_id(persona-db.md). NULL = 페르소나 없이';
COMMENT ON COLUMN new_grad_question_set.pre_interview_report_id IS '만들 때 쓴 사전 리포트 → new_grad_pre_interview_report.pre_interview_report_id. 리포트가 실패했으면 NULL';
COMMENT ON COLUMN new_grad_question_set.regeneration_scope IS '만든 범위. ALL(전체. 처음 · 저녁 자동 생성도) · SELECTED(고른 질문만, ../20261201/ 3.26의 6번)';
COMMENT ON COLUMN new_grad_question_set.base_question_set_id IS '고른 질문만 다시 만들 때 바탕 묶음 → new_grad_question_set.question_set_id. ALL 이면 NULL';
COMMENT ON COLUMN new_grad_question_set.target_question_count IS '목표 질문 수(1~10). 만들기 시작할 때 질문 준비의 최대 질문 수를 옮겨 적는다';
COMMENT ON COLUMN new_grad_question_set.generation_result IS '상태 · 결과. RUNNING(만드는 중) · RETRY(다시 시도 기다림) · OK(정상) · SHORT(개수 부족) · FALLBACK(대체 질문이 들어감) · FAILED(실패). 코드 그룹 QUESTION_RESULT(codes.md 2.7)';
COMMENT ON COLUMN new_grad_question_set.attempt_count IS '이 한 번 만들기에 시도한 횟수. 시작할 때 1, 다시 시도할 때마다 1씩 는다(2.1). 최대는 서버 설정(임시 3번)';
COMMENT ON COLUMN new_grad_question_set.last_attempted_at IS '마지막으로 시도를 시작한 때. 처음에는 등록일과 같다. 만드는 중이 오래 끝나지 않는 줄을 찾는 데 쓴다';
COMMENT ON COLUMN new_grad_question_set.next_attempt_at IS '다음에 다시 시도할 때. 다시 시도 기다림(RETRY)일 때만 채운다';
COMMENT ON COLUMN new_grad_question_set.failure_reason IS '실패 까닭. 다시 시도 기다림 · 실패면 마지막 오류. 질문 묶음은 개수 부족의 까닭도 적는다';
COMMENT ON COLUMN new_grad_question_set.ai_model_name IS '만들 때 쓴 AI 모델 이름. 시작하기 전에 실패했으면 NULL';
COMMENT ON COLUMN new_grad_question_set.creation_cause IS '만든 까닭. FIRST(처음) · APPLICANT_INFO_CHANGED(지원자 정보가 바뀜) · MANUAL(사람이 다시 만들기를 누름)';
COMMENT ON COLUMN new_grad_question_set.is_current IS '지금 쓰는 줄인가. 다 만든 줄만 Y 가 될 수 있다(2.2의 1번)';
COMMENT ON COLUMN new_grad_question_set.needs_regeneration IS '다시 만들 것인가(2.3의 2번)';
COMMENT ON COLUMN new_grad_question_set.needs_regeneration_cause IS '다시 만들 까닭. 만든 까닭과 같은 값';
COMMENT ON COLUMN new_grad_question_set.generated_at IS '다 만든 때. 결과가 나오면 채운다';
COMMENT ON COLUMN new_grad_question_set.is_deleted IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값)';
COMMENT ON COLUMN new_grad_question_set.created_by IS '등록아이디. 만들기를 누른 사람의 사번. 저녁 자동 생성은 SYSTEM';
COMMENT ON COLUMN new_grad_question_set.created_at IS '등록일. 만들기 시작한 때';
COMMENT ON COLUMN new_grad_question_set.updated_by IS '수정아이디. 마지막으로 고친 사람의 사번. 처음 넣을 때는 등록아이디와 같다. 다시 시도 · 상태 바꾸기 등 시스템이 고치면 SYSTEM';
COMMENT ON COLUMN new_grad_question_set.updated_at IS '수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다';
-- ID: 'NGQ' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(question_sequence.NEXTVAL, 8, '0'). 시퀀스는 sequences.sql 이 먼저 만든다
ALTER TABLE new_grad_question_set ADD CONSTRAINT new_grad_question_set_recruitment_id_foreign_key FOREIGN KEY (recruitment_id) REFERENCES new_grad_recruitment(recruitment_id);
ALTER TABLE new_grad_question_set ADD CONSTRAINT new_grad_question_set_pre_interview_report_id_foreign_key FOREIGN KEY (pre_interview_report_id) REFERENCES new_grad_pre_interview_report(pre_interview_report_id);
ALTER TABLE new_grad_question_set ADD CONSTRAINT new_grad_question_set_base_question_set_id_foreign_key FOREIGN KEY (base_question_set_id) REFERENCES new_grad_question_set(question_set_id);
ALTER TABLE new_grad_question_set ADD CONSTRAINT new_grad_question_set_persona_id_foreign_key FOREIGN KEY (persona_id) REFERENCES persona(persona_id);
ALTER TABLE new_grad_question_set ADD CONSTRAINT new_grad_question_set_agent_id_foreign_key FOREIGN KEY (agent_id) REFERENCES agent(agent_id);
CREATE UNIQUE INDEX new_grad_question_set_current_unique ON new_grad_question_set (CASE WHEN is_current = 'Y' AND is_deleted = 'N' THEN recruitment_id END, CASE WHEN is_current = 'Y' AND is_deleted = 'N' THEN agent_id END, CASE WHEN is_current = 'Y' AND is_deleted = 'N' THEN applicant_number END, CASE WHEN is_current = 'Y' AND is_deleted = 'N' THEN NVL(interviewer_employee_number, '-') END);
CREATE INDEX new_grad_question_set_recruitment_id_agent_id_applicant_number_index ON new_grad_question_set (recruitment_id, agent_id, applicant_number);
CREATE INDEX new_grad_question_set_agent_id_index ON new_grad_question_set (agent_id);
CREATE INDEX new_grad_question_set_generation_result_next_attempt_at_index ON new_grad_question_set (generation_result, next_attempt_at);
CREATE INDEX new_grad_question_set_pre_interview_report_id_index ON new_grad_question_set (pre_interview_report_id);
CREATE INDEX new_grad_question_set_base_question_set_id_index ON new_grad_question_set (base_question_set_id);
CREATE INDEX new_grad_question_set_persona_id_index ON new_grad_question_set (persona_id);

-- 면접 질문
CREATE TABLE new_grad_question (
  question_id             VARCHAR2(20 CHAR) NOT NULL,
  question_set_id         VARCHAR2(20 CHAR) NOT NULL,
  parent_question_id      VARCHAR2(20 CHAR),
  question_type_id        VARCHAR2(20 CHAR),
  question_type_name      VARCHAR2(100 CHAR),
  question_type_priority  NUMBER(10),
  copied_from_question_id VARCHAR2(20 CHAR),
  sequence_number         NUMBER(3) NOT NULL,
  question_text           VARCHAR2(1000 CHAR) NOT NULL,
  referenced_information  VARCHAR2(500 CHAR),
  is_fallback             VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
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
  CONSTRAINT new_grad_question_check_5 CHECK (parent_question_id IS NULL OR parent_question_id <> question_id)
);
COMMENT ON TABLE new_grad_question IS '면접 질문';
COMMENT ON COLUMN new_grad_question.question_id IS '질문 ID. NGI + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리(앞을 0으로 채움). 예 NGI2026120400000001. 만들 때 매기고 바꾸지 않는다';
COMMENT ON COLUMN new_grad_question.question_set_id IS '어느 묶음의 질문인가 → new_grad_question_set.question_set_id';
COMMENT ON COLUMN new_grad_question.parent_question_id IS '예상 꼬리 질문이면 위 질문 → new_grad_question.question_id. 준비된 질문은 NULL';
COMMENT ON COLUMN new_grad_question.question_type_id IS '어느 질문 유형으로 만들었나 → question_type.question_type_id(agent-db.md). 예상 꼬리 질문이나 질문 유형 없이 만든 질문은 NULL. 질문 유형을 지워도(지움 표시) 그대로 가리킨다';
COMMENT ON COLUMN new_grad_question.question_type_name IS '만든 때의 질문 유형 이름. 질문 유형을 고치거나 지워도 남는다';
COMMENT ON COLUMN new_grad_question.question_type_priority IS '만든 때의 질문 유형 우선순위(화면의 "우선순위 n"). 예상 꼬리 질문이거나 질문 유형 없이 만들었으면 NULL';
COMMENT ON COLUMN new_grad_question.copied_from_question_id IS '고른 질문만 다시 만들 때 바탕 묶음에서 그대로 옮겨 적은 줄이면 그 줄 → new_grad_question.question_id. NULL = 이 묶음에서 AI가 만든 줄';
COMMENT ON COLUMN new_grad_question.sequence_number IS '순서. 준비된 질문은 묶음 안, 예상 꼬리 질문은 위 질문 안에서 1부터';
COMMENT ON COLUMN new_grad_question.question_text IS '질문 글';
COMMENT ON COLUMN new_grad_question.referenced_information IS '참고한 지원자 정보. AI가 본 정보의 이름을 쉼표로 잇는다(예: 학력, 대내외활동)';
COMMENT ON COLUMN new_grad_question.is_fallback IS '대체 질문인가(AI가 못 만들어 질문 유형의 대체 질문을 넣음)';
COMMENT ON COLUMN new_grad_question.is_deleted IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값)';
COMMENT ON COLUMN new_grad_question.created_by IS '등록아이디. 만들기를 누른 사람의 사번. 저녁 자동 생성은 SYSTEM';
COMMENT ON COLUMN new_grad_question.created_at IS '등록일. 만들기 시작한 때';
COMMENT ON COLUMN new_grad_question.updated_by IS '수정아이디. 마지막으로 고친 사람의 사번. 처음 넣을 때는 등록아이디와 같다. 다시 시도 · 상태 바꾸기 등 시스템이 고치면 SYSTEM';
COMMENT ON COLUMN new_grad_question.updated_at IS '수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다';
-- ID: 'NGI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(question_sequence.NEXTVAL, 8, '0'). 시퀀스는 sequences.sql 이 먼저 만든다
ALTER TABLE new_grad_question ADD CONSTRAINT new_grad_question_question_set_id_foreign_key FOREIGN KEY (question_set_id) REFERENCES new_grad_question_set(question_set_id);
ALTER TABLE new_grad_question ADD CONSTRAINT new_grad_question_parent_question_id_foreign_key FOREIGN KEY (parent_question_id) REFERENCES new_grad_question(question_id);
ALTER TABLE new_grad_question ADD CONSTRAINT new_grad_question_copied_from_question_id_foreign_key FOREIGN KEY (copied_from_question_id) REFERENCES new_grad_question(question_id);
ALTER TABLE new_grad_question ADD CONSTRAINT new_grad_question_question_type_id_foreign_key FOREIGN KEY (question_type_id) REFERENCES question_type(question_type_id);
CREATE UNIQUE INDEX new_grad_question_order_unique ON new_grad_question (question_set_id, NVL(parent_question_id, '-'), sequence_number);
CREATE INDEX new_grad_question_parent_question_id_index ON new_grad_question (parent_question_id);
CREATE INDEX new_grad_question_copied_from_question_id_index ON new_grad_question (copied_from_question_id);
CREATE INDEX new_grad_question_question_type_id_index ON new_grad_question (question_type_id);

-- 질문 유형 판단 결과
CREATE TABLE new_grad_question_type_judgment (
  question_set_id    VARCHAR2(20 CHAR) NOT NULL,
  priority_order     NUMBER(10) NOT NULL,
  question_type_id   VARCHAR2(20 CHAR) NOT NULL,
  question_type_name VARCHAR2(100 CHAR) NOT NULL,
  target_kind        VARCHAR2(10 CHAR) NOT NULL,
  target_rule        VARCHAR2(1000 CHAR),
  judgment_result    VARCHAR2(20 CHAR) NOT NULL,
  judgment_reason    VARCHAR2(1000 CHAR),
  is_question_made   VARCHAR2(1 CHAR) NOT NULL,
  is_deleted         VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  created_by         VARCHAR2(30 CHAR) NOT NULL,
  created_at         TIMESTAMP NOT NULL,
  updated_by         VARCHAR2(30 CHAR) NOT NULL,
  updated_at         TIMESTAMP NOT NULL,
  CONSTRAINT new_grad_question_type_judgment_primary_key PRIMARY KEY (question_set_id, priority_order),
  CONSTRAINT new_grad_question_type_judgment_check_1 CHECK (is_deleted IN ('Y', 'N')),
  CONSTRAINT new_grad_question_type_judgment_check_2 CHECK (target_kind IN ('RULE', 'ALL')),
  CONSTRAINT new_grad_question_type_judgment_check_3 CHECK (judgment_result IN ('HIT', 'MISS', 'UNKNOWN', 'VALUE_MISMATCH')),
  CONSTRAINT new_grad_question_type_judgment_check_4 CHECK (is_question_made IN ('Y', 'N')),
  CONSTRAINT new_grad_question_type_judgment_check_5 CHECK (target_kind = 'RULE' OR (judgment_result = 'HIT' AND target_rule IS NULL)),
  CONSTRAINT new_grad_question_type_judgment_check_6 CHECK (judgment_result IN ('HIT', 'UNKNOWN') OR is_question_made = 'N')
);
COMMENT ON TABLE new_grad_question_type_judgment IS '질문 유형 판단 결과';
COMMENT ON COLUMN new_grad_question_type_judgment.question_set_id IS '어느 질문 묶음을 만들 때의 판단인가 → new_grad_question_set.question_set_id. 기본 묶음만';
COMMENT ON COLUMN new_grad_question_type_judgment.priority_order IS '판단한 때의 질문 유형 우선순위';
COMMENT ON COLUMN new_grad_question_type_judgment.question_type_id IS '어느 질문 유형인가 → question_type.question_type_id(agent-db.md). 질문 유형을 지워도(지움 표시) 그대로 가리킨다';
COMMENT ON COLUMN new_grad_question_type_judgment.question_type_name IS '판단한 때의 질문 유형 이름';
COMMENT ON COLUMN new_grad_question_type_judgment.target_kind IS '판단한 때의 질문 대상. RULE(조건에 해당하는 지원자) · ALL(모든 지원자). 코드 그룹 QUESTION_TARGET(codes.md 2.11)';
COMMENT ON COLUMN new_grad_question_type_judgment.target_rule IS '판단한 때의 대상 조건 글. ALL 이면 NULL';
COMMENT ON COLUMN new_grad_question_type_judgment.judgment_result IS '판단 결과. HIT(해당) · MISS(해당 없음) · UNKNOWN(판단 불가) · VALUE_MISMATCH(값 불일치)';
COMMENT ON COLUMN new_grad_question_type_judgment.judgment_reason IS '근거. 판단에 쓴 지원자 정보의 실제 값(예: 환산학점 4.48 · 졸업여부 졸업예정). 값 불일치면 두 값을 함께. ALL 이면 NULL';
COMMENT ON COLUMN new_grad_question_type_judgment.is_question_made IS '이 질문 유형으로 질문을 만들었나(대체 질문도 만든 것으로 본다)';
COMMENT ON COLUMN new_grad_question_type_judgment.is_deleted IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값)';
COMMENT ON COLUMN new_grad_question_type_judgment.created_by IS '등록아이디. 만들기를 누른 사람의 사번. 저녁 자동 생성은 SYSTEM';
COMMENT ON COLUMN new_grad_question_type_judgment.created_at IS '등록일. 만들기 시작한 때';
COMMENT ON COLUMN new_grad_question_type_judgment.updated_by IS '수정아이디. 마지막으로 고친 사람의 사번. 처음 넣을 때는 등록아이디와 같다. 다시 시도 · 상태 바꾸기 등 시스템이 고치면 SYSTEM';
COMMENT ON COLUMN new_grad_question_type_judgment.updated_at IS '수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다';
ALTER TABLE new_grad_question_type_judgment ADD CONSTRAINT new_grad_question_type_judgment_question_set_id_foreign_key FOREIGN KEY (question_set_id) REFERENCES new_grad_question_set(question_set_id);
ALTER TABLE new_grad_question_type_judgment ADD CONSTRAINT new_grad_question_type_judgment_question_type_id_foreign_key FOREIGN KEY (question_type_id) REFERENCES question_type(question_type_id);
CREATE INDEX new_grad_question_type_judgment_question_type_id_index ON new_grad_question_type_judgment (question_type_id);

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
COMMENT ON COLUMN new_grad_question_asked_mark.is_deleted IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값)';
COMMENT ON COLUMN new_grad_question_asked_mark.created_by IS '등록아이디. 만들기를 누른 사람의 사번. 저녁 자동 생성은 SYSTEM';
COMMENT ON COLUMN new_grad_question_asked_mark.created_at IS '등록일. 만들기 시작한 때';
COMMENT ON COLUMN new_grad_question_asked_mark.updated_by IS '수정아이디. 마지막으로 고친 사람의 사번. 처음 넣을 때는 등록아이디와 같다. 다시 시도 · 상태 바꾸기 등 시스템이 고치면 SYSTEM';
COMMENT ON COLUMN new_grad_question_asked_mark.updated_at IS '수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다';
ALTER TABLE new_grad_question_asked_mark ADD CONSTRAINT new_grad_question_asked_mark_question_id_foreign_key FOREIGN KEY (question_id) REFERENCES new_grad_question(question_id);
CREATE INDEX new_grad_question_asked_mark_employee_number_index ON new_grad_question_asked_mark (employee_number);
