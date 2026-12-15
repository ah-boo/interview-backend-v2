-- 새 구상(docs/20261204/system-db.md)의 시스템 관리 표 3개(권한 · 권한 연결 · 질문 은행)와 처음 값. Oracle 19c.
-- tools/db/build-system-20261204.js 가 만든다. 손으로 고치지 않는다.
-- 2026-12-15: 코드 관리를 없애 코드 그룹 · 코드 표(common_code_group · common_code)와 그 처음 값을 이 파일에서 손으로 지웠다(API 명세 16장).
-- 시퀀스는 sequences.sql 이, 에이전트 표는 agent-db.sql 이 먼저 만든다(질문 은행이 agent 를 가리킨다).
-- 사용자 · 부서는 사내 USERS · DEPARTMENT 를 읽기만 하므로 여기서 만들지 않는다.

-- 권한
CREATE TABLE permission (
  permission_code VARCHAR2(30 CHAR) NOT NULL,
  permission_name VARCHAR2(100 CHAR) NOT NULL,
  description     VARCHAR2(1000 CHAR),
  sort_order      NUMBER(10) NOT NULL,
  is_enabled      VARCHAR2(1 CHAR) DEFAULT 'Y' NOT NULL,
  is_deleted      VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  created_by      VARCHAR2(30 CHAR) NOT NULL,
  created_at      TIMESTAMP NOT NULL,
  updated_by      VARCHAR2(30 CHAR) NOT NULL,
  updated_at      TIMESTAMP NOT NULL,
  CONSTRAINT permission_primary_key PRIMARY KEY (permission_code),
  CONSTRAINT permission_check_1 CHECK (is_deleted IN ('Y', 'N')),
  CONSTRAINT permission_check_2 CHECK (is_enabled IN ('Y', 'N')),
  CONSTRAINT permission_check_3 CHECK (sort_order >= 1)
);
COMMENT ON TABLE permission IS '권한';
COMMENT ON COLUMN permission.permission_code IS '권한 코드. 기본 키. 프로그램이 이 값으로 권한을 판단한다(ADMIN · INTERVIEWER)';
COMMENT ON COLUMN permission.permission_name IS '화면에 보이는 이름';
COMMENT ON COLUMN permission.description IS '이 권한으로 할 수 있는 일';
COMMENT ON COLUMN permission.sort_order IS '화면에 보이는 순서';
COMMENT ON COLUMN permission.is_enabled IS '사용 여부';
COMMENT ON COLUMN permission.is_deleted IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값)';
COMMENT ON COLUMN permission.created_by IS '등록아이디. 넣은 관리자의 사번. 설치할 때 · 일정으로 넣은 줄은 SYSTEM';
COMMENT ON COLUMN permission.created_at IS '등록일';
COMMENT ON COLUMN permission.updated_by IS '수정아이디. 처음 넣을 때는 등록아이디와 같다';
COMMENT ON COLUMN permission.updated_at IS '수정일. 처음 넣을 때는 등록일과 같다';

-- 권한 연결
CREATE TABLE permission_assignment (
  permission_assignment_id VARCHAR2(20 CHAR) NOT NULL,
  permission_code          VARCHAR2(30 CHAR) NOT NULL,
  employee_number          VARCHAR2(30 CHAR),
  department_code          VARCHAR2(30 CHAR),
  grant_source             VARCHAR2(30 CHAR) NOT NULL,
  start_at                 TIMESTAMP NOT NULL,
  end_at                   TIMESTAMP,
  is_deleted               VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  created_by               VARCHAR2(30 CHAR) NOT NULL,
  created_at               TIMESTAMP NOT NULL,
  updated_by               VARCHAR2(30 CHAR) NOT NULL,
  updated_at               TIMESTAMP NOT NULL,
  CONSTRAINT permission_assignment_primary_key PRIMARY KEY (permission_assignment_id),
  CONSTRAINT permission_assignment_check_1 CHECK (is_deleted IN ('Y', 'N')),
  CONSTRAINT permission_assignment_check_2 CHECK (REGEXP_LIKE(permission_assignment_id, '^PMA[0-9]{16}$')),
  CONSTRAINT permission_assignment_check_3 CHECK ((employee_number IS NOT NULL AND department_code IS NULL) OR (employee_number IS NULL AND department_code IS NOT NULL)),
  CONSTRAINT permission_assignment_check_4 CHECK (department_code IS NULL OR grant_source = 'MANUAL'),
  CONSTRAINT permission_assignment_check_5 CHECK (grant_source IN ('MANUAL', 'NEW_GRAD_SCHEDULE', 'EXPERIENCED_SCHEDULE')),
  CONSTRAINT permission_assignment_check_6 CHECK (end_at IS NULL OR end_at > start_at)
);
COMMENT ON TABLE permission_assignment IS '권한 연결';
COMMENT ON COLUMN permission_assignment.permission_assignment_id IS '권한 연결 ID. PMA + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리. 예 PMA2026120500000001. 공용 시퀀스 common_sequence';
COMMENT ON COLUMN permission_assignment.permission_code IS '준 권한 → permission.permission_code';
COMMENT ON COLUMN permission_assignment.employee_number IS '받은 사람의 사번 → 사내 USERS.EMP_NO(외래 키 없음). 개인에게 줄 때만';
COMMENT ON COLUMN permission_assignment.department_code IS '받은 부서의 코드 → 사내 DEPARTMENT.DEPT_CODE(외래 키 없음). 부서에 줄 때만';
COMMENT ON COLUMN permission_assignment.grant_source IS '받은 곳 MANUAL(관리자가 줌) · NEW_GRAD_SCHEDULE(신입 일정) · EXPERIENCED_SCHEDULE(경력 일정)';
COMMENT ON COLUMN permission_assignment.start_at IS '쓰기 시작하는 때';
COMMENT ON COLUMN permission_assignment.end_at IS '이때부터 못 쓴다(이 시각은 포함하지 않음). 만료일이 12/18이면 12/19 00:00:00. NULL = 기한 없음';
COMMENT ON COLUMN permission_assignment.is_deleted IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값)';
COMMENT ON COLUMN permission_assignment.created_by IS '등록아이디. 넣은 관리자의 사번. 설치할 때 · 일정으로 넣은 줄은 SYSTEM';
COMMENT ON COLUMN permission_assignment.created_at IS '등록일';
COMMENT ON COLUMN permission_assignment.updated_by IS '수정아이디. 처음 넣을 때는 등록아이디와 같다';
COMMENT ON COLUMN permission_assignment.updated_at IS '수정일. 처음 넣을 때는 등록일과 같다';
-- ID: 'PMA' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0')
ALTER TABLE permission_assignment ADD CONSTRAINT permission_assignment_permission_code_foreign_key FOREIGN KEY (permission_code) REFERENCES permission(permission_code);
CREATE UNIQUE INDEX permission_assignment_target_unique ON permission_assignment (permission_code, NVL(employee_number, '-'), NVL(department_code, '-'), grant_source);
CREATE INDEX permission_assignment_employee_number_index ON permission_assignment (employee_number);
CREATE INDEX permission_assignment_department_code_index ON permission_assignment (department_code);

-- 질문 은행
CREATE TABLE question_bank (
  question_bank_id VARCHAR2(20 CHAR) NOT NULL,
  agent_id         VARCHAR2(20 CHAR) NOT NULL,
  job_field        VARCHAR2(30 CHAR) NOT NULL,
  category         VARCHAR2(50 CHAR),
  question_text    VARCHAR2(1000 CHAR) NOT NULL,
  is_deleted       VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  created_by       VARCHAR2(30 CHAR) NOT NULL,
  created_at       TIMESTAMP NOT NULL,
  updated_by       VARCHAR2(30 CHAR) NOT NULL,
  updated_at       TIMESTAMP NOT NULL,
  CONSTRAINT question_bank_primary_key PRIMARY KEY (question_bank_id),
  CONSTRAINT question_bank_check_1 CHECK (is_deleted IN ('Y', 'N')),
  CONSTRAINT question_bank_check_2 CHECK (REGEXP_LIKE(question_bank_id, '^QBK[0-9]{16}$'))
);
COMMENT ON TABLE question_bank IS '질문 은행';
COMMENT ON COLUMN question_bank.question_bank_id IS '질문 은행 ID. QBK + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리. 예 QBK2026120500000001. 공용 시퀀스 common_sequence';
COMMENT ON COLUMN question_bank.agent_id IS '어느 에이전트의 면접에서 쓰는가 → agent.agent_id. 고를 때는 사용 여부 · 면접 AI 사용 여부가 모두 Y 인 에이전트만';
COMMENT ON COLUMN question_bank.job_field IS '분야 SW · AI · HW(서버 enum QuestionBankField)';
COMMENT ON COLUMN question_bank.category IS '분류(예 CS기초). 관리자가 자유롭게 적는다';
COMMENT ON COLUMN question_bank.question_text IS '질문 글';
COMMENT ON COLUMN question_bank.is_deleted IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값)';
COMMENT ON COLUMN question_bank.created_by IS '등록아이디. 넣은 관리자의 사번. 설치할 때 · 일정으로 넣은 줄은 SYSTEM';
COMMENT ON COLUMN question_bank.created_at IS '등록일';
COMMENT ON COLUMN question_bank.updated_by IS '수정아이디. 처음 넣을 때는 등록아이디와 같다';
COMMENT ON COLUMN question_bank.updated_at IS '수정일. 처음 넣을 때는 등록일과 같다';
-- ID: 'QBK' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0')
ALTER TABLE question_bank ADD CONSTRAINT question_bank_agent_id_foreign_key FOREIGN KEY (agent_id) REFERENCES agent(agent_id);
CREATE UNIQUE INDEX question_bank_text_unique ON question_bank (CASE WHEN is_deleted = 'N' THEN agent_id END, CASE WHEN is_deleted = 'N' THEN question_text END);
CREATE INDEX question_bank_agent_id_index ON question_bank (agent_id);

-- 처음 값
INSERT INTO permission (permission_code, permission_name, description, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('ADMIN', '관리자', '에이전트 · 지원자 · 면접 일정 · 시스템 관리를 모두 쓴다', 1, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO permission (permission_code, permission_name, description, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('INTERVIEWER', '면접위원', '맡은 면접의 사전 리포트 · 질문 · 면접 방 · 리포트를 본다', 2, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
-- 처음 관리자: 설치할 때 사번을 넣는다
INSERT INTO permission_assignment (permission_assignment_id, permission_code, employee_number, department_code, grant_source, start_at, end_at, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('PMA' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), 'ADMIN', '&first_admin_employee_number', NULL, 'MANUAL', SYSTIMESTAMP, NULL, 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
COMMIT;
