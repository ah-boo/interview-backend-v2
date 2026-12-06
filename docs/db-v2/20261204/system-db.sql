-- 새 구상(docs/20261204/system-db.md)의 시스템 관리 표 5개(권한 · 권한 연결 · 질문 은행 · 코드 그룹 · 코드)와 처음 값. Oracle 19c.
-- tools/db/build-system-20261204.js 가 만든다. 손으로 고치지 않는다.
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
COMMENT ON COLUMN permission_assignment.grant_source IS '받은 곳 MANUAL(관리자가 줌) · NEW_GRAD_SCHEDULE(신입 일정) · EXPERIENCED_SCHEDULE(경력 일정). 코드 그룹 GRANT_SOURCE';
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
COMMENT ON COLUMN question_bank.job_field IS '분야(예 SW · AI · HW). 코드 그룹 QUESTION_BANK_FIELD. 관리자가 코드 관리에서 더한다';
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

-- 코드 그룹
CREATE TABLE common_code_group (
  group_code  VARCHAR2(30 CHAR) NOT NULL,
  group_name  VARCHAR2(100 CHAR) NOT NULL,
  description VARCHAR2(1000 CHAR),
  sort_order  NUMBER(10) NOT NULL,
  is_deleted  VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  created_by  VARCHAR2(30 CHAR) NOT NULL,
  created_at  TIMESTAMP NOT NULL,
  updated_by  VARCHAR2(30 CHAR) NOT NULL,
  updated_at  TIMESTAMP NOT NULL,
  CONSTRAINT common_code_group_primary_key PRIMARY KEY (group_code),
  CONSTRAINT common_code_group_check_1 CHECK (is_deleted IN ('Y', 'N')),
  CONSTRAINT common_code_group_check_2 CHECK (REGEXP_LIKE(group_code, '^[A-Z][A-Z0-9_]*$')),
  CONSTRAINT common_code_group_check_3 CHECK (sort_order >= 1)
);
COMMENT ON TABLE common_code_group IS '코드 그룹';
COMMENT ON COLUMN common_code_group.group_code IS '그룹 코드. 기본 키. 영문 대문자로 시작하고 영문 대문자 · 숫자 · 밑줄만(예 QUESTION_RESULT). 관리자가 더할 때 적고 바꾸지 않는다(코드가 이 값으로 그룹을 가리킨다)';
COMMENT ON COLUMN common_code_group.group_name IS '그룹 이름(예: 질문 생성 결과). 지우지 않은 그룹끼리 겹치지 않는다';
COMMENT ON COLUMN common_code_group.description IS '어디에 쓰는지. 추가 내용 칸을 쓰는 그룹은 칸마다 무엇을 적는지도 적는다(예 "추가 내용 1 = 구분")';
COMMENT ON COLUMN common_code_group.sort_order IS '목록 순서. 화면에서 더한 그룹은 맨 아래';
COMMENT ON COLUMN common_code_group.is_deleted IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값)';
COMMENT ON COLUMN common_code_group.created_by IS '등록아이디. 넣은 관리자의 사번. 설치할 때 · 일정으로 넣은 줄은 SYSTEM';
COMMENT ON COLUMN common_code_group.created_at IS '등록일';
COMMENT ON COLUMN common_code_group.updated_by IS '수정아이디. 처음 넣을 때는 등록아이디와 같다';
COMMENT ON COLUMN common_code_group.updated_at IS '수정일. 처음 넣을 때는 등록일과 같다';
CREATE UNIQUE INDEX common_code_group_name_unique ON common_code_group (CASE WHEN is_deleted = 'N' THEN group_name END);

-- 코드
CREATE TABLE common_code (
  group_code    VARCHAR2(30 CHAR) NOT NULL,
  code          VARCHAR2(30 CHAR) NOT NULL,
  code_name     VARCHAR2(100 CHAR) NOT NULL,
  description   VARCHAR2(1000 CHAR),
  extra_value_1 VARCHAR2(1000 CHAR),
  extra_value_2 VARCHAR2(1000 CHAR),
  extra_value_3 VARCHAR2(1000 CHAR),
  badge_tone    VARCHAR2(30 CHAR),
  sort_order    NUMBER(10) NOT NULL,
  is_enabled    VARCHAR2(1 CHAR) DEFAULT 'Y' NOT NULL,
  is_deleted    VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  created_by    VARCHAR2(30 CHAR) NOT NULL,
  created_at    TIMESTAMP NOT NULL,
  updated_by    VARCHAR2(30 CHAR) NOT NULL,
  updated_at    TIMESTAMP NOT NULL,
  CONSTRAINT common_code_primary_key PRIMARY KEY (group_code, code),
  CONSTRAINT common_code_check_1 CHECK (is_deleted IN ('Y', 'N')),
  CONSTRAINT common_code_check_2 CHECK (REGEXP_LIKE(code, '^[A-Z0-9][A-Z0-9_]*$')),
  CONSTRAINT common_code_check_3 CHECK (sort_order >= 1),
  CONSTRAINT common_code_check_4 CHECK (is_enabled IN ('Y', 'N'))
);
COMMENT ON TABLE common_code IS '코드';
COMMENT ON COLUMN common_code.group_code IS '어느 그룹인가 → common_code_group.group_code';
COMMENT ON COLUMN common_code.code IS '코드 값. 다른 표에 저장되는 값(예 FALLBACK). 영문 대문자나 숫자로 시작하고 영문 대문자 · 숫자 · 밑줄만. 관리자가 더할 때 적고 바꾸지 않는다';
COMMENT ON COLUMN common_code.code_name IS '화면에 보이는 이름(예: 대체 질문). 그룹 안에서 겹치지 않는다';
COMMENT ON COLUMN common_code.description IS '어떤 때 쓰는지';
COMMENT ON COLUMN common_code.extra_value_1 IS '추가 내용 1. 무엇을 적는지는 그룹의 설명을 따른다. 쓰지 않으면 NULL';
COMMENT ON COLUMN common_code.extra_value_2 IS '추가 내용 2';
COMMENT ON COLUMN common_code.extra_value_3 IS '추가 내용 3';
COMMENT ON COLUMN common_code.badge_tone IS '상태 배지의 점 색. 코드 그룹 STATUS_COLOR(상태 배지 색)의 코드(예 RED). 화면은 그 코드의 추가 내용 1 · 2(RGB)로 점을 칠한다. NULL이면 점 없이 글자만 보인다 (결정, 2026-12-06 사용자 "권장쪽으로 수정하자"). 이름 배지 색(페르소나)은 이 칸이 아니라 코드 그룹 BADGE_COLOR 다';
COMMENT ON COLUMN common_code.sort_order IS '그룹 안의 순서. 1부터';
COMMENT ON COLUMN common_code.is_enabled IS '사용 여부. N 이면 새로 고를 수 없다. 이미 저장된 값의 이름은 그대로 보인다';
COMMENT ON COLUMN common_code.is_deleted IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값)';
COMMENT ON COLUMN common_code.created_by IS '등록아이디. 넣은 관리자의 사번. 설치할 때 · 일정으로 넣은 줄은 SYSTEM';
COMMENT ON COLUMN common_code.created_at IS '등록일';
COMMENT ON COLUMN common_code.updated_by IS '수정아이디. 처음 넣을 때는 등록아이디와 같다';
COMMENT ON COLUMN common_code.updated_at IS '수정일. 처음 넣을 때는 등록일과 같다';
ALTER TABLE common_code ADD CONSTRAINT common_code_group_code_foreign_key FOREIGN KEY (group_code) REFERENCES common_code_group(group_code);
CREATE UNIQUE INDEX common_code_name_unique ON common_code (CASE WHEN is_deleted = 'N' THEN group_code END, CASE WHEN is_deleted = 'N' THEN code_name END);

-- 처음 값
INSERT INTO permission (permission_code, permission_name, description, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('ADMIN', '관리자', '에이전트 · 지원자 · 면접 일정 · 시스템 관리를 모두 쓴다', 1, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO permission (permission_code, permission_name, description, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('INTERVIEWER', '면접위원', '맡은 면접의 사전 리포트 · 질문 · 면접 방 · 리포트를 본다', 2, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
-- 처음 관리자: 설치할 때 사번을 넣는다
INSERT INTO permission_assignment (permission_assignment_id, permission_code, employee_number, department_code, grant_source, start_at, end_at, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('PMA' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(common_sequence.NEXTVAL, 8, '0'), 'ADMIN', '&first_admin_employee_number', NULL, 'MANUAL', SYSTIMESTAMP, NULL, 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
-- 코드 그룹 · 코드: docs/20261204/codes.md 에서 읽는다
INSERT INTO common_code_group (group_code, group_name, description, sort_order, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('RECRUITMENT_HALF', '채용 시즌 반기', '쓰는 칸: new_grad_recruitment.recruitment_half', 1, 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code_group (group_code, group_name, description, sort_order, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('RECRUITMENT_STATUS', '채용 시즌 상태', '쓰는 칸: new_grad_recruitment.status', 2, 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code_group (group_code, group_name, description, sort_order, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('APPLICANT_TYPE', '유형', '쓰는 칸: new_grad_applicant.applicant_type · agent.applicant_type · experienced_applicant.applicant_type. 추가 내용 1 = 구분', 3, 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code_group (group_code, group_name, description, sort_order, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('NEW_GRAD_APPLICANT_TYPE_RULE', '신입 유형 판정', '칸 없음. 기본사항을 올릴 때 서버가 읽는다', 4, 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code_group (group_code, group_name, description, sort_order, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('NEW_GRAD_INTERVIEW_KIND', '신입 면접 종류', '쓰는 칸: 평가위원조 · 지원자 일정 · 면접위원 일정 · 질문 묶음의 interview_kind_code', 5, 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code_group (group_code, group_name, description, sort_order, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('REPORT_GENERATION_STATUS', '사전 리포트 상태', '쓰는 칸: new_grad_pre_interview_report.generation_status · 경력 experienced_pre_interview_report.generation_status', 6, 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code_group (group_code, group_name, description, sort_order, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('QUESTION_RESULT', '질문 생성 결과', '쓰는 칸: new_grad_question_set.generation_result · 경력 experienced_question_set.generation_result', 7, 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code_group (group_code, group_name, description, sort_order, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('GENERATION_CAUSE', '만든 까닭', '쓰는 칸: 신입 두 표의 creation_cause · needs_regeneration_cause, 경력 두 표의 creation_cause', 8, 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code_group (group_code, group_name, description, sort_order, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('JUDGMENT_RESULT', '판단 결과', '쓰는 칸: new_grad_question_type_judgment.judgment_result · 경력 experienced_question_type_judgment.judgment_result', 9, 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code_group (group_code, group_name, description, sort_order, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('QUESTION_LENGTH', '질문 길이', '쓰는 칸: persona.question_length', 10, 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code_group (group_code, group_name, description, sort_order, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('QUESTION_TARGET', '질문 대상', '쓰는 칸: new_grad_question_type_judgment.target_kind · question_type.target_kind · 경력 experienced_question_type_judgment.target_kind (질문 유형 표를 다시 정하면 그 표의 칸도)', 11, 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code_group (group_code, group_name, description, sort_order, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('BADGE_COLOR', '배지 색', '쓰는 칸: persona.badge_tone. 추가 내용 1 = 밝은 화면 색(RGB). 추가 내용 2 = 어두운 화면 색(RGB). 추가 내용 3 = 화면 클래스', 12, 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code_group (group_code, group_name, description, sort_order, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('TRACK', '구분', '쓰는 칸: agent.track', 13, 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code_group (group_code, group_name, description, sort_order, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('RULE_UNSURE', '애매할 때', '쓰는 칸: question_type.unsure_action', 14, 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code_group (group_code, group_name, description, sort_order, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('ATTACHMENT_STATUS', '첨부파일 상태', '쓰는 칸: experienced_applicant_attachment.extraction_status', 15, 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code_group (group_code, group_name, description, sort_order, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('EXTRACTION_METHOD', '추출 방법', '쓰는 칸: experienced_applicant_attachment.extraction_method', 16, 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code_group (group_code, group_name, description, sort_order, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('FILE_KIND', '원본 형식', '쓰는 칸: experienced_applicant_attachment.file_kind', 17, 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code_group (group_code, group_name, description, sort_order, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('ATTACHMENT_USAGE', '첨부파일을 쓴 결과', '쓰는 칸: experienced_pre_interview_report_attachment.usage_status', 18, 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code_group (group_code, group_name, description, sort_order, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('IMPORT_STATUS', '불러오기 결과', '쓰는 칸: experienced_applicant_import.import_status', 19, 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code_group (group_code, group_name, description, sort_order, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('IMPORT_RESULT', '지원자별 불러오기 결과', '쓰는 칸: experienced_applicant_import_result.result_code', 20, 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code_group (group_code, group_name, description, sort_order, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('SCHEDULE_MATCH', '일정 맞춤 결과', '쓰는 칸: experienced_interview_schedule.match_status', 21, 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code_group (group_code, group_name, description, sort_order, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('SESSION_STATUS', '면접 방 상태', '쓰는 칸: experienced_interview_session.session_status', 22, 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code_group (group_code, group_name, description, sort_order, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('SPEAKER', '말한 사람', '쓰는 칸: experienced_interview_utterance.speaker', 23, 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code_group (group_code, group_name, description, sort_order, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('REPORT_JOB', 'AI 리포트 상태', '쓰는 칸: experienced_interview_report.report_status', 24, 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code_group (group_code, group_name, description, sort_order, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('REPORT_SKIP_REASON', '리포트를 만들지 않은 까닭', '쓰는 칸: experienced_interview_report.skip_reason', 25, 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code_group (group_code, group_name, description, sort_order, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('GRANT_SOURCE', '권한을 받은 곳', '쓰는 칸: permission_assignment.grant_source', 26, 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code_group (group_code, group_name, description, sort_order, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('QUESTION_BANK_FIELD', '질문 은행 분야', '쓰는 칸: question_bank.job_field', 27, 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code_group (group_code, group_name, description, sort_order, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('MAIL_JOB', '메일 발송 상태', '쓰는 칸: experienced_mail_delivery.delivery_status', 28, 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code_group (group_code, group_name, description, sort_order, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('STATUS_COLOR', '상태 배지 색', '쓰는 칸: common_code.badge_tone. 추가 내용 1 = 밝은 화면 색(RGB). 추가 내용 2 = 어두운 화면 색(RGB). 추가 내용 3 = 화면 클래스', 29, 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code_group (group_code, group_name, description, sort_order, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('FOLLOW_UP_ORIGIN', '꼬리 질문 추천 출처', '쓰는 칸: experienced_follow_up_recommendation.origin_kind', 30, 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code_group (group_code, group_name, description, sort_order, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('SPEAKER_METHOD', '말한 사람을 알아낸 방법', '쓰는 칸: experienced_interview_utterance.speaker_method', 31, 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('RECRUITMENT_HALF', 'H1', '상반기', NULL, NULL, NULL, NULL, NULL, 1, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('RECRUITMENT_HALF', 'H2', '하반기', NULL, NULL, NULL, NULL, NULL, 2, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('RECRUITMENT_STATUS', 'READY', '준비 중', '만들었지만 아직 지원자 파일을 올리지 않은 시즌', NULL, NULL, NULL, 'GRAY', 1, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('RECRUITMENT_STATUS', 'OPEN', '진행 중', '지원자 · 일정을 올리고 질문을 만들고 면접을 보는 시즌', NULL, NULL, NULL, 'BLUE', 2, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('RECRUITMENT_STATUS', 'CLOSED', '마감', '보기만 되는 시즌', NULL, NULL, NULL, NULL, 3, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('APPLICANT_TYPE', 'OPEN', '공채', NULL, 'NEW_GRAD', NULL, NULL, NULL, 1, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('APPLICANT_TYPE', 'INTERN', '인턴', NULL, 'NEW_GRAD', NULL, NULL, NULL, 2, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('APPLICANT_TYPE', 'SCHOLARSHIP', '장학생', NULL, 'NEW_GRAD', NULL, NULL, NULL, 3, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('APPLICANT_TYPE', 'PHD', '신입박사', NULL, 'EXPERIENCED', NULL, NULL, NULL, 4, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('APPLICANT_TYPE', 'CAREER', '기업경력', NULL, 'EXPERIENCED', NULL, NULL, NULL, 5, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('APPLICANT_TYPE', 'CAREER_PHD', '기업경력+박사', NULL, 'EXPERIENCED', NULL, NULL, NULL, 6, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('APPLICANT_TYPE', 'CAREER_MASTER', '기업경력+석사', NULL, 'EXPERIENCED', NULL, NULL, NULL, 7, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('NEW_GRAD_INTERVIEW_KIND', 'PERSONALITY', '인성 면접', NULL, NULL, NULL, NULL, NULL, 1, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('NEW_GRAD_INTERVIEW_KIND', 'JOB', '직무 면접', NULL, NULL, NULL, NULL, NULL, 2, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('REPORT_GENERATION_STATUS', 'RUNNING', '만드는 중', NULL, NULL, NULL, NULL, 'BLUE', 1, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('REPORT_GENERATION_STATUS', 'RETRY', '다시 시도 기다림', NULL, NULL, NULL, NULL, 'ORANGE', 2, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('REPORT_GENERATION_STATUS', 'SUCCEEDED', '만들어짐', NULL, NULL, NULL, NULL, 'GREEN', 3, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('REPORT_GENERATION_STATUS', 'FAILED', '실패', NULL, NULL, NULL, NULL, 'RED', 4, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('QUESTION_RESULT', 'OK', '정상', NULL, NULL, NULL, NULL, 'GREEN', 1, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('QUESTION_RESULT', 'SHORT', '개수 부족', NULL, NULL, NULL, NULL, 'ORANGE', 2, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('QUESTION_RESULT', 'FALLBACK', '대체 질문', NULL, NULL, NULL, NULL, 'ORANGE', 3, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('QUESTION_RESULT', 'FAILED', '실패', NULL, NULL, NULL, NULL, 'RED', 4, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('QUESTION_RESULT', 'NONE', '만들기 전', '화면만(지금 쓰는 기본 묶음이 없음)', NULL, NULL, NULL, 'GRAY', 5, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('QUESTION_RESULT', 'RUNNING', '만드는 중', NULL, NULL, NULL, NULL, 'BLUE', 6, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('QUESTION_RESULT', 'RETRY', '다시 시도 기다림', NULL, NULL, NULL, NULL, 'ORANGE', 7, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('QUESTION_RESULT', 'SKIPPED', '만들지 않음', '화면만(에이전트의 사용 여부가 N)', NULL, NULL, NULL, 'GRAY', 8, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('GENERATION_CAUSE', 'FIRST', '처음', NULL, NULL, NULL, NULL, NULL, 1, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('GENERATION_CAUSE', 'APPLICANT_INFO_CHANGED', '지원자 정보가 바뀜', NULL, NULL, NULL, NULL, NULL, 2, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('GENERATION_CAUSE', 'MANUAL', '다시 만들기를 누름', NULL, NULL, NULL, NULL, NULL, 3, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('GENERATION_CAUSE', 'ATTACHMENT_CHANGED', '첨부파일이 바뀜', NULL, NULL, NULL, NULL, NULL, 4, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('JUDGMENT_RESULT', 'HIT', '해당', NULL, NULL, NULL, NULL, 'GREEN', 1, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('JUDGMENT_RESULT', 'MISS', '해당 없음', NULL, NULL, NULL, NULL, 'GRAY', 2, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('JUDGMENT_RESULT', 'UNKNOWN', '판단 불가', NULL, NULL, NULL, NULL, 'ORANGE', 3, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('JUDGMENT_RESULT', 'VALUE_MISMATCH', '값 불일치', NULL, NULL, NULL, NULL, 'RED', 4, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('QUESTION_LENGTH', 'SHORT', '짧게 (한 문장)', NULL, NULL, NULL, NULL, NULL, 1, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('QUESTION_LENGTH', 'MEDIUM', '보통', NULL, NULL, NULL, NULL, NULL, 2, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('QUESTION_LENGTH', 'LONG', '자세히 (배경 설명 포함)', NULL, NULL, NULL, NULL, NULL, 3, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('QUESTION_TARGET', 'RULE', '조건에 해당하는 지원자', NULL, NULL, NULL, NULL, NULL, 1, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('QUESTION_TARGET', 'ALL', '모든 지원자', NULL, NULL, NULL, NULL, NULL, 2, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('BADGE_COLOR', 'NAVY', '남색', NULL, '20 40 160', '116 148 255', 'tone-brand', NULL, 1, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('BADGE_COLOR', 'GREEN', '초록', NULL, '4 133 96', '52 199 148', 'tone-ok', NULL, 2, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('BADGE_COLOR', 'GRAY', '회색', NULL, '139 149 161', '112 117 128', 'tone-neutral', NULL, 3, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('BADGE_COLOR', 'TEAL', '청록', NULL, '13 128 140', '45 190 200', 'tone-teal', NULL, 4, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('BADGE_COLOR', 'SKY', '하늘', NULL, '2 132 199', '56 189 248', 'tone-sky', NULL, 5, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('BADGE_COLOR', 'VIOLET', '보라', NULL, '109 40 217', '167 139 250', 'tone-violet', NULL, 6, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('BADGE_COLOR', 'PLUM', '자주', NULL, '147 51 160', '214 120 220', 'tone-plum', NULL, 7, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('BADGE_COLOR', 'OLIVE', '올리브', NULL, '101 120 20', '170 190 70', 'tone-olive', NULL, 8, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('BADGE_COLOR', 'BROWN', '갈색', NULL, '120 80 50', '196 150 110', 'tone-brown', NULL, 9, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('BADGE_COLOR', 'SLATE', '청회색', NULL, '71 85 105', '148 163 184', 'tone-slate', NULL, 10, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('TRACK', 'NEW_GRAD', '신입', NULL, NULL, NULL, NULL, 'BLUE', 1, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('TRACK', 'EXPERIENCED', '경력', NULL, NULL, NULL, NULL, 'GREEN', 2, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('RULE_UNSURE', 'SKIP', '질문 만들지 않음', NULL, NULL, NULL, NULL, NULL, 1, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('RULE_UNSURE', 'ASK', '질문 만들기', NULL, NULL, NULL, NULL, NULL, 2, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('ATTACHMENT_STATUS', 'WAITING', '받기 전', '목록은 받았고 파일은 아직', NULL, NULL, NULL, 'GRAY', 1, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('ATTACHMENT_STATUS', 'DOWNLOAD_FAILED', '받기 실패', 'API로 파일을 받지 못함', NULL, NULL, NULL, 'RED', 2, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('ATTACHMENT_STATUS', 'RUNNING', '추출 중', '파일을 받아 글자를 뽑는 중', NULL, NULL, NULL, 'BLUE', 3, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('ATTACHMENT_STATUS', 'OK', '정상', NULL, NULL, NULL, NULL, 'GREEN', 4, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('ATTACHMENT_STATUS', 'LOW', '글자 적음', '뽑힌 글자가 너무 적음', NULL, NULL, NULL, 'ORANGE', 5, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('ATTACHMENT_STATUS', 'FAILED', '실패', '추출 실패', NULL, NULL, NULL, 'RED', 6, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('EXTRACTION_METHOD', 'TEXT', '텍스트 추출', NULL, NULL, NULL, NULL, NULL, 1, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('EXTRACTION_METHOD', 'OCR', 'OCR', NULL, NULL, NULL, NULL, NULL, 2, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('FILE_KIND', 'WORD', '워드', NULL, NULL, NULL, NULL, NULL, 1, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('FILE_KIND', 'PPT', 'PPT', NULL, NULL, NULL, NULL, NULL, 2, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('FILE_KIND', 'PDF', 'PDF', NULL, NULL, NULL, NULL, NULL, 3, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('FILE_KIND', 'IMAGE', '이미지', NULL, NULL, NULL, NULL, NULL, 4, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('FILE_KIND', 'OTHER', '기타', NULL, NULL, NULL, NULL, NULL, 5, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('ATTACHMENT_USAGE', 'USED', '썼음', NULL, NULL, NULL, NULL, NULL, 1, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('ATTACHMENT_USAGE', 'FAILED', '추출 실패라 뺌', NULL, NULL, NULL, NULL, NULL, 2, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('ATTACHMENT_USAGE', 'LOW', '글자 적음이라 뺌', NULL, NULL, NULL, NULL, NULL, 3, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('ATTACHMENT_USAGE', 'DOWNLOAD_FAILED', '받지 못해 뺌', NULL, NULL, NULL, NULL, NULL, 4, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('IMPORT_STATUS', 'RUNNING', '불러오는 중', NULL, NULL, NULL, NULL, NULL, 1, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('IMPORT_STATUS', 'SUCCEEDED', '성공', NULL, NULL, NULL, NULL, NULL, 2, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('IMPORT_STATUS', 'FAILED', '실패', NULL, NULL, NULL, NULL, NULL, 3, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('IMPORT_RESULT', 'NEW', '새로 받음', NULL, NULL, NULL, NULL, NULL, 1, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('IMPORT_RESULT', 'EXISTS', '이미 있어 건너뜀', NULL, NULL, NULL, NULL, NULL, 2, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('SCHEDULE_MATCH', 'MATCHED', '맞춤', NULL, NULL, NULL, NULL, NULL, 1, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('SCHEDULE_MATCH', 'DUPLICATE', '같은 일정이 두 번 옴', NULL, NULL, NULL, NULL, NULL, 2, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('SCHEDULE_MATCH', 'UNKNOWN_KIND', '모르는 면접 종류', NULL, NULL, NULL, NULL, NULL, 3, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('SCHEDULE_MATCH', 'NO_TYPE', '유형을 정하지 못한 지원자', NULL, NULL, NULL, NULL, NULL, 4, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('SCHEDULE_MATCH', 'NO_APPLICANT', '기본사항에 없는 지원자', NULL, NULL, NULL, NULL, NULL, 5, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('SESSION_STATUS', 'CREATED', '시작 전', NULL, NULL, NULL, NULL, NULL, 1, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('SESSION_STATUS', 'LIVE', '진행 중', NULL, NULL, NULL, NULL, NULL, 2, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('SESSION_STATUS', 'ENDED', '끝남', NULL, NULL, NULL, NULL, NULL, 3, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('SPEAKER', 'INTERVIEWER', '면접위원', NULL, NULL, NULL, NULL, NULL, 1, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('SPEAKER', 'CANDIDATE', '지원자', NULL, NULL, NULL, NULL, 'BLUE', 2, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('SPEAKER', 'UNKNOWN', '미확인', NULL, NULL, NULL, NULL, 'ORANGE', 3, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('REPORT_JOB', 'PENDING', '대기', NULL, NULL, NULL, NULL, 'GRAY', 1, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('REPORT_JOB', 'RUNNING', '만드는 중', NULL, NULL, NULL, NULL, 'BLUE', 2, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('REPORT_JOB', 'RETRY', '다시 시도 예정', NULL, NULL, NULL, NULL, 'ORANGE', 3, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('REPORT_JOB', 'SUCCEEDED', '만들어짐', NULL, NULL, NULL, NULL, 'GREEN', 4, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('REPORT_JOB', 'FAILED', '실패', NULL, NULL, NULL, NULL, 'RED', 5, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('REPORT_JOB', 'SKIPPED', '만들지 않음', NULL, NULL, NULL, NULL, 'GRAY', 6, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('REPORT_SKIP_REASON', 'NO_AGENT', '맞는 에이전트 없음', NULL, NULL, NULL, NULL, NULL, 1, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('REPORT_SKIP_REASON', 'AGENT_OFF', '에이전트 사용 안 함', NULL, NULL, NULL, NULL, NULL, 2, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('REPORT_SKIP_REASON', 'LIVE_OFF', '면접 AI 사용 안 함', NULL, NULL, NULL, NULL, NULL, 3, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('GRANT_SOURCE', 'MANUAL', '관리자가 줌', NULL, NULL, NULL, NULL, NULL, 1, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('GRANT_SOURCE', 'NEW_GRAD_SCHEDULE', '신입 면접 일정', NULL, NULL, NULL, NULL, NULL, 2, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('GRANT_SOURCE', 'EXPERIENCED_SCHEDULE', '경력 면접 일정', NULL, NULL, NULL, NULL, NULL, 3, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('QUESTION_BANK_FIELD', 'SW', 'SW', NULL, NULL, NULL, NULL, NULL, 1, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('QUESTION_BANK_FIELD', 'AI', 'AI', NULL, NULL, NULL, NULL, NULL, 2, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('QUESTION_BANK_FIELD', 'HW', 'HW', NULL, NULL, NULL, NULL, NULL, 3, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('MAIL_JOB', 'PENDING', '대기', NULL, NULL, NULL, NULL, 'GRAY', 1, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('MAIL_JOB', 'RUNNING', '보내는 중', NULL, NULL, NULL, NULL, 'BLUE', 2, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('MAIL_JOB', 'RETRY', '다시 시도 예정', NULL, NULL, NULL, NULL, 'ORANGE', 3, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('MAIL_JOB', 'SUCCEEDED', '발송됨', NULL, NULL, NULL, NULL, 'GREEN', 4, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('MAIL_JOB', 'FAILED', '실패', NULL, NULL, NULL, NULL, 'RED', 5, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('MAIL_JOB', 'SKIPPED', '보내지 않음', NULL, NULL, NULL, NULL, 'GRAY', 6, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('STATUS_COLOR', 'BLUE', '파랑', '진행 중 · 기본', '20 40 160', '116 148 255', 'tone-brand', NULL, 1, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('STATUS_COLOR', 'GREEN', '초록', '정상 · 끝남', '4 133 96', '52 199 148', 'tone-ok', NULL, 2, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('STATUS_COLOR', 'ORANGE', '주황', '주의', '180 100 0', '240 178 50', 'tone-warn', NULL, 3, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('STATUS_COLOR', 'RED', '빨강', '실패. 글자도 빨갛게 보인다', '214 40 40', '246 110 110', 'tone-bad', NULL, 4, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('STATUS_COLOR', 'PINK', '분홍(깜빡임)', '지금 진행 중. 점이 깜빡이고 글자도 분홍이다', '224 36 74', '250 108 130', 'tone-live', NULL, 5, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('STATUS_COLOR', 'GRAY', '흐린 회색', '아직 · 하지 않음', '139 149 161', '112 117 128', NULL, NULL, 6, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('FOLLOW_UP_ORIGIN', 'PREPARED', '미리 만든 질문', '예상 꼬리 질문을 골라 추천', NULL, NULL, NULL, 'GRAY', 1, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('FOLLOW_UP_ORIGIN', 'ANSWER', '답변에서 만듦', '지원자의 답변을 듣고 새로 만들어 추천', NULL, NULL, NULL, 'BLUE', 2, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('SPEAKER_METHOD', 'MANUAL', '사람이 지정', NULL, NULL, NULL, NULL, NULL, 1, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('SPEAKER_METHOD', 'QUESTION_MATCH', '질문과 일치', NULL, NULL, NULL, NULL, NULL, 2, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('SPEAKER_METHOD', 'RULE', '말투 규칙', NULL, NULL, NULL, NULL, NULL, 3, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('SPEAKER_METHOD', 'LLM', 'AI 문맥 판정', NULL, NULL, NULL, NULL, NULL, 4, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
INSERT INTO common_code (group_code, code, code_name, description, extra_value_1, extra_value_2, extra_value_3, badge_tone, sort_order, is_enabled, is_deleted, created_by, created_at, updated_by, updated_at) VALUES ('SPEAKER_METHOD', 'CHANNEL', '마이크 분리', NULL, NULL, NULL, NULL, NULL, 5, 'Y', 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
COMMIT;
