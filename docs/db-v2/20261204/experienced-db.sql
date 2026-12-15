-- 새 구상(docs/20261204/experienced-db.md)의 경력 표 28개(2026-12-15 둘 더함). Oracle 19c. 불러오기 기록을 먼저 만든다(기본사항 · 결과가 가리킨다).
-- tools/db/build-experienced-20261204.js 가 만든다. 손으로 고치지 않는다.
-- 시퀀스는 sequences.sql 이, 에이전트 표는 agent-db.sql 이 먼저 만든다(면접 일정이 agent 를 가리킨다).
-- 2026-12-15 손으로 더함(사용자 결정: 경력도 신입과 같은 구조. 만드는 순서: 공통 사전 리포트 → 면접 종류별 요약 + 확인할 점 → 질문):
--   면접 종류별 리포트 experienced_interview_kind_report, 그 칸 experienced_check_point, 사전 리포트 · 질문 묶음의 prompt_version,
--   질문 묶음의 kind_report_id, 질문의 check_point_id. 질문의 first_question_score · expected_answer_types · evaluation_guide(E2).
--   페르소나 묶음(E3): 질문 묶음 creator_kind PERSONA · default_question_set_id(check_3 · check_4 바꿈, check_14, current_unique 에 페르소나), 질문 default_question_id · check_8.
--   면접위원 묶음 없앰(E4-2): 질문 묶음 interviewer_employee_number · check_4 지움, check_3 은 DEFAULT · PERSONA, current_unique 에서 사번 뺌.
--   만든 쪽 칸 없앰(E4-3): 질문 묶음 creator_kind · check_3 지움. 기본 · 페르소나 묶음은 default_question_set_id 로 가른다(check_14 · current_unique 바꿈).
--   12/14 설계 맞추기(P036): 기본사항 import_id · 그 외래 키 · 인덱스 지움, 꼬리 질문 추천에 ai_model_name · prompt_version, AI 리포트에 prompt_version.
--   질문의 generated_question_set_id(P037): AI가 실제로 만든 묶음. 외래 키 · 인덱스 · check_9.
-- 2026-12-15 손으로 더함: experienced_applicant 에 병역 칸 둘(military_service_status · military_period). 블라인드에서 빼 저장만 한다(사용자 결정).

-- 경력 불러오기 기록
CREATE TABLE experienced_applicant_import (
  import_id                VARCHAR2(20 CHAR) NOT NULL,
  import_status            VARCHAR2(20 CHAR) NOT NULL,
  failure_reason           VARCHAR2(1000 CHAR),
  received_applicant_count NUMBER(10),
  new_applicant_count      NUMBER(10),
  existing_applicant_count NUMBER(10),
  untyped_applicant_count  NUMBER(10),
  new_attachment_count     NUMBER(10),
  received_schedule_count  NUMBER(10),
  schedule_alert_count     NUMBER(10),
  finished_at              TIMESTAMP,
  is_deleted               VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  created_by               VARCHAR2(30 CHAR) NOT NULL,
  created_at               TIMESTAMP NOT NULL,
  updated_by               VARCHAR2(30 CHAR) NOT NULL,
  updated_at               TIMESTAMP NOT NULL,
  CONSTRAINT exp_applicant_import_primary_key PRIMARY KEY (import_id),
  CONSTRAINT exp_applicant_import_check_1 CHECK (is_deleted IN ('Y', 'N')),
  CONSTRAINT exp_applicant_import_check_2 CHECK (REGEXP_LIKE(import_id, '^EXI[0-9]{16}$')),
  CONSTRAINT exp_applicant_import_check_3 CHECK (import_status IN ('RUNNING', 'SUCCEEDED', 'FAILED')),
  CONSTRAINT exp_applicant_import_check_4 CHECK ((import_status = 'RUNNING' AND finished_at IS NULL) OR (import_status <> 'RUNNING' AND finished_at IS NOT NULL))
);
COMMENT ON TABLE experienced_applicant_import IS '경력 불러오기 기록';
COMMENT ON COLUMN experienced_applicant_import.import_id IS '불러오기 기록 ID. EXI + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리. 예 EXI2026120500000001. 시퀀스 experienced_sequence';
COMMENT ON COLUMN experienced_applicant_import.import_status IS '결과 RUNNING(불러오는 중) · SUCCEEDED(성공) · FAILED(실패)';
COMMENT ON COLUMN experienced_applicant_import.failure_reason IS '실패한 까닭(뷰에 연결하지 못함 등)';
COMMENT ON COLUMN experienced_applicant_import.received_applicant_count IS '받은 지원자 수';
COMMENT ON COLUMN experienced_applicant_import.new_applicant_count IS '새로 받은 지원자 수';
COMMENT ON COLUMN experienced_applicant_import.existing_applicant_count IS '우리 쪽에 이미 있어 건너뛴 지원자 수';
COMMENT ON COLUMN experienced_applicant_import.untyped_applicant_count IS '유형을 정할 수 없는 지원자 수(화면 알림 "유형을 정할 수 없는 지원자 N명")';
COMMENT ON COLUMN experienced_applicant_import.new_attachment_count IS '새로 받은 지원자의 첨부파일 수(트랜잭션 뒤에 받는다)';
COMMENT ON COLUMN experienced_applicant_import.received_schedule_count IS '받은 면접 일정 수';
COMMENT ON COLUMN experienced_applicant_import.schedule_alert_count IS '면접 일정에서 알린 건수(맞춤 결과가 MATCHED 가 아닌 것)';
COMMENT ON COLUMN experienced_applicant_import.finished_at IS '끝난 때. 불러오는 중이면 NULL';
COMMENT ON COLUMN experienced_applicant_import.is_deleted IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다';
COMMENT ON COLUMN experienced_applicant_import.created_by IS '등록아이디. 불러오기를 누른 관리자의 사번. 작업이 불러왔으면 SYSTEM';
COMMENT ON COLUMN experienced_applicant_import.created_at IS '등록일. 넣은 때';
COMMENT ON COLUMN experienced_applicant_import.updated_by IS '수정아이디. 마지막으로 고친 사람의 사번(작업이면 SYSTEM). 처음 넣을 때는 등록아이디와 같다';
COMMENT ON COLUMN experienced_applicant_import.updated_at IS '수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다';
-- ID: 'EXI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(experienced_sequence.NEXTVAL, 8, '0')
CREATE UNIQUE INDEX exp_applicant_import_running_unique ON experienced_applicant_import (CASE WHEN import_status = 'RUNNING' THEN 'RUNNING' END);
CREATE INDEX exp_applicant_import_created_at_index ON experienced_applicant_import (created_at);

-- 경력 기본사항
CREATE TABLE experienced_applicant (
  applicant_number      VARCHAR2(20 CHAR) NOT NULL,
  name                  VARCHAR2(50 CHAR) NOT NULL,
  sourcing_channel      VARCHAR2(50 CHAR),
  apply_department_code VARCHAR2(20 CHAR),
  apply_department_name VARCHAR2(100 CHAR),
  recruiter_code        VARCHAR2(30 CHAR),
  data_base_at          TIMESTAMP,
  military_service_status VARCHAR2(20 CHAR),
  military_period       VARCHAR2(50 CHAR),
  applicant_type        VARCHAR2(30 CHAR),
  is_deleted            VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  created_by            VARCHAR2(30 CHAR) NOT NULL,
  created_at            TIMESTAMP NOT NULL,
  updated_by            VARCHAR2(30 CHAR) NOT NULL,
  updated_at            TIMESTAMP NOT NULL,
  CONSTRAINT exp_applicant_primary_key PRIMARY KEY (applicant_number),
  CONSTRAINT exp_applicant_check_1 CHECK (is_deleted IN ('Y', 'N'))
);
COMMENT ON TABLE experienced_applicant IS '경력 기본사항';
COMMENT ON COLUMN experienced_applicant.applicant_number IS '지원자ID. 기본 키. 채용 시스템이 지원 한 건마다 새로 만든다(같은 사람이 다시 지원해도 새 ID라 다른 지원자로 본다. 2026-12-05 사용자)';
COMMENT ON COLUMN experienced_applicant.name IS '이름';
COMMENT ON COLUMN experienced_applicant.sourcing_channel IS '발굴경로(헤드헌터 · 추천 · 직접지원 등)';
COMMENT ON COLUMN experienced_applicant.apply_department_code IS '지원부서코드. DB 뷰라 코드도 받는다(2026-12-05 사용자)';
COMMENT ON COLUMN experienced_applicant.apply_department_name IS '지원부서명. 화면에 보이는 값';
COMMENT ON COLUMN experienced_applicant.recruiter_code IS '채용담당자 사번. 이름은 저장하지 않고 화면에서 사용자 표로 찾는다(없으면 -. 2026-12-05 사용자)';
COMMENT ON COLUMN experienced_applicant.data_base_at IS '데이터기준일';
COMMENT ON COLUMN experienced_applicant.military_service_status IS '병역구분(채용 시스템 뷰의 military_status). 2026-12-15 블라인드에서 빼 저장만 한다: 화면 · AI 에는 주지 않는다';
COMMENT ON COLUMN experienced_applicant.military_period IS '병역기간(채용 시스템 뷰의 military_period. 글자 그대로). 2026-12-15 블라인드에서 빼 저장만 한다: 화면 · AI 에는 주지 않는다';
COMMENT ON COLUMN experienced_applicant.applicant_type IS '유형 코드. 경력 넷(PHD · CAREER · CAREER_PHD · CAREER_MASTER. 서버 enum ApplicantType). 불러올 때 서버가 학력 · 근무경력으로 정한다(2절 3번). 어느 유형에도 맞지 않으면 NULL';
COMMENT ON COLUMN experienced_applicant.is_deleted IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다';
COMMENT ON COLUMN experienced_applicant.created_by IS '등록아이디. 불러오기를 누른 관리자의 사번. 작업이 불러왔으면 SYSTEM';
COMMENT ON COLUMN experienced_applicant.created_at IS '등록일. 넣은 때';
COMMENT ON COLUMN experienced_applicant.updated_by IS '수정아이디. 마지막으로 고친 사람의 사번(작업이면 SYSTEM). 처음 넣을 때는 등록아이디와 같다';
COMMENT ON COLUMN experienced_applicant.updated_at IS '수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다';
CREATE INDEX exp_applicant_applicant_type_index ON experienced_applicant (applicant_type);

-- 경력 학력
CREATE TABLE experienced_applicant_education (
  applicant_number   VARCHAR2(20 CHAR) NOT NULL,
  sequence_number    NUMBER(10) NOT NULL,
  education_level    VARCHAR2(30 CHAR),
  is_final_education VARCHAR2(1 CHAR),
  is_integrated_phd  VARCHAR2(1 CHAR),
  school_name        VARCHAR2(100 CHAR),
  school_location    VARCHAR2(100 CHAR),
  major_field        VARCHAR2(50 CHAR),
  major_name         VARCHAR2(100 CHAR),
  admission_at       TIMESTAMP,
  graduation_at      TIMESTAMP,
  graduation_status  VARCHAR2(20 CHAR),
  advisor            VARCHAR2(50 CHAR),
  lab_name           VARCHAR2(100 CHAR),
  is_deleted         VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  created_by         VARCHAR2(30 CHAR) NOT NULL,
  created_at         TIMESTAMP NOT NULL,
  updated_by         VARCHAR2(30 CHAR) NOT NULL,
  updated_at         TIMESTAMP NOT NULL,
  CONSTRAINT exp_applicant_education_primary_key PRIMARY KEY (applicant_number, sequence_number),
  CONSTRAINT exp_applicant_education_check_1 CHECK (is_deleted IN ('Y', 'N')),
  CONSTRAINT exp_applicant_education_check_2 CHECK (is_final_education IS NULL OR is_final_education IN ('Y', 'N')),
  CONSTRAINT exp_applicant_education_check_3 CHECK (is_integrated_phd IS NULL OR is_integrated_phd IN ('Y', 'N'))
);
COMMENT ON TABLE experienced_applicant_education IS '경력 학력';
COMMENT ON COLUMN experienced_applicant_education.applicant_number IS '지원자ID. 채용 시스템이 지원 한 건마다 새로 만든다(같은 사람이 다시 지원해도 새 ID. 2026-12-05 사용자)';
COMMENT ON COLUMN experienced_applicant_education.sequence_number IS '순번. 뷰가 준 값 그대로';
COMMENT ON COLUMN experienced_applicant_education.education_level IS '구분(학사 · 석사 · 박사 · 석박사통합 등). 받은 글자 그대로';
COMMENT ON COLUMN experienced_applicant_education.is_final_education IS '최종학력 Y · N';
COMMENT ON COLUMN experienced_applicant_education.is_integrated_phd IS '석박사통합 Y · N';
COMMENT ON COLUMN experienced_applicant_education.school_name IS '학교명';
COMMENT ON COLUMN experienced_applicant_education.school_location IS '소재지';
COMMENT ON COLUMN experienced_applicant_education.major_field IS '전공계열';
COMMENT ON COLUMN experienced_applicant_education.major_name IS '전공';
COMMENT ON COLUMN experienced_applicant_education.admission_at IS '입학일(그 날 00:00)';
COMMENT ON COLUMN experienced_applicant_education.graduation_at IS '졸업일(받은 날 그대로)';
COMMENT ON COLUMN experienced_applicant_education.graduation_status IS '졸업여부(졸업 · 수료 · 재학 · 중퇴). 받은 글자 그대로. 유형 판정은 "졸업"만 인정한다';
COMMENT ON COLUMN experienced_applicant_education.advisor IS '지도교수';
COMMENT ON COLUMN experienced_applicant_education.lab_name IS '연구실';
COMMENT ON COLUMN experienced_applicant_education.is_deleted IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다';
COMMENT ON COLUMN experienced_applicant_education.created_by IS '등록아이디. 불러오기를 누른 관리자의 사번. 작업이 불러왔으면 SYSTEM';
COMMENT ON COLUMN experienced_applicant_education.created_at IS '등록일. 넣은 때';
COMMENT ON COLUMN experienced_applicant_education.updated_by IS '수정아이디. 마지막으로 고친 사람의 사번(작업이면 SYSTEM). 처음 넣을 때는 등록아이디와 같다';
COMMENT ON COLUMN experienced_applicant_education.updated_at IS '수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다';

-- 경력 근무경력
CREATE TABLE experienced_applicant_work_career (
  applicant_number VARCHAR2(20 CHAR) NOT NULL,
  sequence_number  NUMBER(10) NOT NULL,
  company_name     VARCHAR2(100 CHAR),
  is_employed      VARCHAR2(1 CHAR),
  join_at          TIMESTAMP,
  leave_at         TIMESTAMP,
  is_main_career   VARCHAR2(1 CHAR),
  job_title        VARCHAR2(50 CHAR),
  job_duty         VARCHAR2(100 CHAR),
  work_country     VARCHAR2(50 CHAR),
  responsibilities CLOB,
  is_deleted       VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  created_by       VARCHAR2(30 CHAR) NOT NULL,
  created_at       TIMESTAMP NOT NULL,
  updated_by       VARCHAR2(30 CHAR) NOT NULL,
  updated_at       TIMESTAMP NOT NULL,
  CONSTRAINT exp_applicant_work_career_primary_key PRIMARY KEY (applicant_number, sequence_number),
  CONSTRAINT exp_applicant_work_career_check_1 CHECK (is_deleted IN ('Y', 'N')),
  CONSTRAINT exp_applicant_work_career_check_2 CHECK (is_employed IS NULL OR is_employed IN ('Y', 'N')),
  CONSTRAINT exp_applicant_work_career_check_3 CHECK (is_main_career IS NULL OR is_main_career IN ('Y', 'N'))
);
COMMENT ON TABLE experienced_applicant_work_career IS '경력 근무경력';
COMMENT ON COLUMN experienced_applicant_work_career.applicant_number IS '지원자ID. 채용 시스템이 지원 한 건마다 새로 만든다(같은 사람이 다시 지원해도 새 ID. 2026-12-05 사용자)';
COMMENT ON COLUMN experienced_applicant_work_career.sequence_number IS '순번. 뷰가 준 값 그대로';
COMMENT ON COLUMN experienced_applicant_work_career.company_name IS '기업명';
COMMENT ON COLUMN experienced_applicant_work_career.is_employed IS '재직여부 Y · N';
COMMENT ON COLUMN experienced_applicant_work_career.join_at IS '입사일';
COMMENT ON COLUMN experienced_applicant_work_career.leave_at IS '퇴사일. 재직 중이면 NULL';
COMMENT ON COLUMN experienced_applicant_work_career.is_main_career IS '대표경력 Y · N';
COMMENT ON COLUMN experienced_applicant_work_career.job_title IS '직책';
COMMENT ON COLUMN experienced_applicant_work_career.job_duty IS '직무';
COMMENT ON COLUMN experienced_applicant_work_career.work_country IS '근무국가';
COMMENT ON COLUMN experienced_applicant_work_career.responsibilities IS '담당업무';
COMMENT ON COLUMN experienced_applicant_work_career.is_deleted IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다';
COMMENT ON COLUMN experienced_applicant_work_career.created_by IS '등록아이디. 불러오기를 누른 관리자의 사번. 작업이 불러왔으면 SYSTEM';
COMMENT ON COLUMN experienced_applicant_work_career.created_at IS '등록일. 넣은 때';
COMMENT ON COLUMN experienced_applicant_work_career.updated_by IS '수정아이디. 마지막으로 고친 사람의 사번(작업이면 SYSTEM). 처음 넣을 때는 등록아이디와 같다';
COMMENT ON COLUMN experienced_applicant_work_career.updated_at IS '수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다';

-- 경력 연구경력
CREATE TABLE experienced_applicant_research_career (
  applicant_number      VARCHAR2(20 CHAR) NOT NULL,
  sequence_number       NUMBER(10) NOT NULL,
  research_organization VARCHAR2(100 CHAR),
  start_at              TIMESTAMP,
  end_at                TIMESTAMP,
  research_title        VARCHAR2(300 CHAR),
  research_detail       CLOB,
  is_deleted            VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  created_by            VARCHAR2(30 CHAR) NOT NULL,
  created_at            TIMESTAMP NOT NULL,
  updated_by            VARCHAR2(30 CHAR) NOT NULL,
  updated_at            TIMESTAMP NOT NULL,
  CONSTRAINT exp_applicant_research_career_primary_key PRIMARY KEY (applicant_number, sequence_number),
  CONSTRAINT exp_applicant_research_career_check_1 CHECK (is_deleted IN ('Y', 'N'))
);
COMMENT ON TABLE experienced_applicant_research_career IS '경력 연구경력';
COMMENT ON COLUMN experienced_applicant_research_career.applicant_number IS '지원자ID. 채용 시스템이 지원 한 건마다 새로 만든다(같은 사람이 다시 지원해도 새 ID. 2026-12-05 사용자)';
COMMENT ON COLUMN experienced_applicant_research_career.sequence_number IS '순번. 뷰가 준 값 그대로';
COMMENT ON COLUMN experienced_applicant_research_career.research_organization IS '연구기관';
COMMENT ON COLUMN experienced_applicant_research_career.start_at IS '시작일';
COMMENT ON COLUMN experienced_applicant_research_career.end_at IS '종료일(받은 날 그대로)';
COMMENT ON COLUMN experienced_applicant_research_career.research_title IS '연구제목';
COMMENT ON COLUMN experienced_applicant_research_career.research_detail IS '연구내용';
COMMENT ON COLUMN experienced_applicant_research_career.is_deleted IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다';
COMMENT ON COLUMN experienced_applicant_research_career.created_by IS '등록아이디. 불러오기를 누른 관리자의 사번. 작업이 불러왔으면 SYSTEM';
COMMENT ON COLUMN experienced_applicant_research_career.created_at IS '등록일. 넣은 때';
COMMENT ON COLUMN experienced_applicant_research_career.updated_by IS '수정아이디. 마지막으로 고친 사람의 사번(작업이면 SYSTEM). 처음 넣을 때는 등록아이디와 같다';
COMMENT ON COLUMN experienced_applicant_research_career.updated_at IS '수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다';

-- 경력 어학자격
CREATE TABLE experienced_applicant_language_certificate (
  applicant_number VARCHAR2(20 CHAR) NOT NULL,
  sequence_number  NUMBER(10) NOT NULL,
  category         VARCHAR2(20 CHAR),
  certificate_name VARCHAR2(100 CHAR),
  language         VARCHAR2(30 CHAR),
  grade_score      VARCHAR2(30 CHAR),
  is_deleted       VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  created_by       VARCHAR2(30 CHAR) NOT NULL,
  created_at       TIMESTAMP NOT NULL,
  updated_by       VARCHAR2(30 CHAR) NOT NULL,
  updated_at       TIMESTAMP NOT NULL,
  CONSTRAINT exp_applicant_language_certificate_primary_key PRIMARY KEY (applicant_number, sequence_number),
  CONSTRAINT exp_applicant_language_certificate_check_1 CHECK (is_deleted IN ('Y', 'N'))
);
COMMENT ON TABLE experienced_applicant_language_certificate IS '경력 어학자격';
COMMENT ON COLUMN experienced_applicant_language_certificate.applicant_number IS '지원자ID. 채용 시스템이 지원 한 건마다 새로 만든다(같은 사람이 다시 지원해도 새 ID. 2026-12-05 사용자)';
COMMENT ON COLUMN experienced_applicant_language_certificate.sequence_number IS '순번. 뷰가 준 값 그대로(항목 목록에는 없고 뷰에 있다)';
COMMENT ON COLUMN experienced_applicant_language_certificate.category IS '구분(어학 · 자격증)';
COMMENT ON COLUMN experienced_applicant_language_certificate.certificate_name IS '종류(TOEIC, OPIc 등)';
COMMENT ON COLUMN experienced_applicant_language_certificate.language IS '언어';
COMMENT ON COLUMN experienced_applicant_language_certificate.grade_score IS '등급점수(등급 · 점수 섞임. 예 900 / IH)';
COMMENT ON COLUMN experienced_applicant_language_certificate.is_deleted IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다';
COMMENT ON COLUMN experienced_applicant_language_certificate.created_by IS '등록아이디. 불러오기를 누른 관리자의 사번. 작업이 불러왔으면 SYSTEM';
COMMENT ON COLUMN experienced_applicant_language_certificate.created_at IS '등록일. 넣은 때';
COMMENT ON COLUMN experienced_applicant_language_certificate.updated_by IS '수정아이디. 마지막으로 고친 사람의 사번(작업이면 SYSTEM). 처음 넣을 때는 등록아이디와 같다';
COMMENT ON COLUMN experienced_applicant_language_certificate.updated_at IS '수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다';

-- 경력 면담지원활동
CREATE TABLE experienced_applicant_activity (
  applicant_number VARCHAR2(20 CHAR) NOT NULL,
  sequence_number  NUMBER(10) NOT NULL,
  activity_type    VARCHAR2(30 CHAR),
  activity_name    VARCHAR2(200 CHAR),
  start_at         TIMESTAMP,
  end_at           TIMESTAMP,
  activity_detail  CLOB,
  is_deleted       VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  created_by       VARCHAR2(30 CHAR) NOT NULL,
  created_at       TIMESTAMP NOT NULL,
  updated_by       VARCHAR2(30 CHAR) NOT NULL,
  updated_at       TIMESTAMP NOT NULL,
  CONSTRAINT exp_applicant_activity_primary_key PRIMARY KEY (applicant_number, sequence_number),
  CONSTRAINT exp_applicant_activity_check_1 CHECK (is_deleted IN ('Y', 'N'))
);
COMMENT ON TABLE experienced_applicant_activity IS '경력 면담지원활동';
COMMENT ON COLUMN experienced_applicant_activity.applicant_number IS '지원자ID. 채용 시스템이 지원 한 건마다 새로 만든다(같은 사람이 다시 지원해도 새 ID. 2026-12-05 사용자)';
COMMENT ON COLUMN experienced_applicant_activity.sequence_number IS '순번. 뷰가 준 값 그대로';
COMMENT ON COLUMN experienced_applicant_activity.activity_type IS '활동구분(면담 · 지원활동 등)';
COMMENT ON COLUMN experienced_applicant_activity.activity_name IS '활동명';
COMMENT ON COLUMN experienced_applicant_activity.start_at IS '활동기간 시작';
COMMENT ON COLUMN experienced_applicant_activity.end_at IS '활동기간 종료(받은 날 그대로)';
COMMENT ON COLUMN experienced_applicant_activity.activity_detail IS '활동내용';
COMMENT ON COLUMN experienced_applicant_activity.is_deleted IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다';
COMMENT ON COLUMN experienced_applicant_activity.created_by IS '등록아이디. 불러오기를 누른 관리자의 사번. 작업이 불러왔으면 SYSTEM';
COMMENT ON COLUMN experienced_applicant_activity.created_at IS '등록일. 넣은 때';
COMMENT ON COLUMN experienced_applicant_activity.updated_by IS '수정아이디. 마지막으로 고친 사람의 사번(작업이면 SYSTEM). 처음 넣을 때는 등록아이디와 같다';
COMMENT ON COLUMN experienced_applicant_activity.updated_at IS '수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다';

-- 경력 지원동기
CREATE TABLE experienced_applicant_motivation (
  applicant_number VARCHAR2(20 CHAR) NOT NULL,
  sequence_number  NUMBER(10) NOT NULL,
  item_name        VARCHAR2(200 CHAR),
  content          CLOB,
  is_deleted       VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  created_by       VARCHAR2(30 CHAR) NOT NULL,
  created_at       TIMESTAMP NOT NULL,
  updated_by       VARCHAR2(30 CHAR) NOT NULL,
  updated_at       TIMESTAMP NOT NULL,
  CONSTRAINT exp_applicant_motivation_primary_key PRIMARY KEY (applicant_number, sequence_number),
  CONSTRAINT exp_applicant_motivation_check_1 CHECK (is_deleted IN ('Y', 'N'))
);
COMMENT ON TABLE experienced_applicant_motivation IS '경력 지원동기';
COMMENT ON COLUMN experienced_applicant_motivation.applicant_number IS '지원자ID. 채용 시스템이 지원 한 건마다 새로 만든다(같은 사람이 다시 지원해도 새 ID. 2026-12-05 사용자)';
COMMENT ON COLUMN experienced_applicant_motivation.sequence_number IS '순번. 원본에 없어 받은 순서대로 1부터 우리가 붙인다. 이 표를 가리키는 표가 없어 불러올 때마다 바뀌어도 된다';
COMMENT ON COLUMN experienced_applicant_motivation.item_name IS '항목(문항 제목. 예 지원 동기)';
COMMENT ON COLUMN experienced_applicant_motivation.content IS '내용(지원자가 쓴 글). 블라인드 정보가 섞여 있어도 받은 그대로 둔다(거르는 것은 질문을 만들 때 AI 쪽)';
COMMENT ON COLUMN experienced_applicant_motivation.is_deleted IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다';
COMMENT ON COLUMN experienced_applicant_motivation.created_by IS '등록아이디. 불러오기를 누른 관리자의 사번. 작업이 불러왔으면 SYSTEM';
COMMENT ON COLUMN experienced_applicant_motivation.created_at IS '등록일. 넣은 때';
COMMENT ON COLUMN experienced_applicant_motivation.updated_by IS '수정아이디. 마지막으로 고친 사람의 사번(작업이면 SYSTEM). 처음 넣을 때는 등록아이디와 같다';
COMMENT ON COLUMN experienced_applicant_motivation.updated_at IS '수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다';

-- 경력 첨부파일
CREATE TABLE experienced_applicant_attachment (
  attachment_id             VARCHAR2(20 CHAR) NOT NULL,
  applicant_number          VARCHAR2(20 CHAR) NOT NULL,
  sequence_number           NUMBER(10) NOT NULL,
  source_file_key           VARCHAR2(200 CHAR) NOT NULL,
  document_type             VARCHAR2(30 CHAR),
  file_name                 VARCHAR2(255 CHAR) NOT NULL,
  file_size                 NUMBER(19),
  file_kind                 VARCHAR2(20 CHAR) NOT NULL,
  file_fingerprint          VARCHAR2(64 CHAR),
  storage_path              VARCHAR2(500 CHAR),
  extraction_status         VARCHAR2(20 CHAR) DEFAULT 'WAITING' NOT NULL,
  extraction_method         VARCHAR2(10 CHAR),
  extracted_character_count NUMBER(10),
  extracted_text            CLOB,
  failure_reason            VARCHAR2(1000 CHAR),
  extraction_round          NUMBER(5) DEFAULT 1 NOT NULL,
  last_attempted_at         TIMESTAMP,
  extracted_at              TIMESTAMP,
  is_deleted                VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  created_by                VARCHAR2(30 CHAR) NOT NULL,
  created_at                TIMESTAMP NOT NULL,
  updated_by                VARCHAR2(30 CHAR) NOT NULL,
  updated_at                TIMESTAMP NOT NULL,
  CONSTRAINT exp_applicant_attachment_primary_key PRIMARY KEY (attachment_id),
  CONSTRAINT exp_applicant_attachment_check_1 CHECK (is_deleted IN ('Y', 'N')),
  CONSTRAINT exp_applicant_attachment_check_2 CHECK (REGEXP_LIKE(attachment_id, '^EXA[0-9]{16}$')),
  CONSTRAINT exp_applicant_attachment_check_3 CHECK (file_kind IN ('WORD', 'PPT', 'PDF', 'IMAGE', 'OTHER')),
  CONSTRAINT exp_applicant_attachment_check_4 CHECK (extraction_status IN ('WAITING', 'DOWNLOAD_FAILED', 'RUNNING', 'OK', 'LOW', 'FAILED')),
  CONSTRAINT exp_applicant_attachment_check_5 CHECK (extraction_method IS NULL OR extraction_method IN ('TEXT', 'OCR')),
  CONSTRAINT exp_applicant_attachment_check_6 CHECK (extraction_round >= 1),
  CONSTRAINT exp_applicant_attachment_check_7 CHECK (extraction_status IN ('WAITING', 'DOWNLOAD_FAILED') OR storage_path IS NOT NULL)
);
COMMENT ON TABLE experienced_applicant_attachment IS '경력 첨부파일';
COMMENT ON COLUMN experienced_applicant_attachment.attachment_id IS '첨부파일 ID. EXA + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리. 예 EXA2026120500000001. 시퀀스 experienced_sequence';
COMMENT ON COLUMN experienced_applicant_attachment.applicant_number IS '지원자ID. 채용 시스템이 지원 한 건마다 새로 만든다(같은 사람이 다시 지원해도 새 ID. 2026-12-05 사용자)';
COMMENT ON COLUMN experienced_applicant_attachment.sequence_number IS '순번. 뷰가 준 값 그대로';
COMMENT ON COLUMN experienced_applicant_attachment.source_file_key IS '원본 파일 키. API로 그 파일을 받을 때 쓰는 뷰의 값 (임시: 칸 이름 · 길이는 뷰를 받고 맞춘다)';
COMMENT ON COLUMN experienced_applicant_attachment.document_type IS '문서유형(이력서 · 경력기술서 · 포트폴리오 등)';
COMMENT ON COLUMN experienced_applicant_attachment.file_name IS '파일명';
COMMENT ON COLUMN experienced_applicant_attachment.file_size IS '파일크기(byte). 뷰가 준 값';
COMMENT ON COLUMN experienced_applicant_attachment.file_kind IS '원본 형식 WORD · PPT · PDF · IMAGE · OTHER. 파일명의 확장자로 정한다';
COMMENT ON COLUMN experienced_applicant_attachment.file_fingerprint IS '받은 파일 내용의 SHA-256 64자. 기록으로만 남긴다. 받기 전 · 받기 실패면 NULL';
COMMENT ON COLUMN experienced_applicant_attachment.storage_path IS '파일 저장소 안의 원본 위치. 받기 전 · 받기 실패면 NULL';
COMMENT ON COLUMN experienced_applicant_attachment.extraction_status IS '상태 WAITING(받기 전) · DOWNLOAD_FAILED(받기 실패) · RUNNING(추출 중) · OK(정상) · LOW(글자 적음) · FAILED(추출 실패)';
COMMENT ON COLUMN experienced_applicant_attachment.extraction_method IS '추출 방법 TEXT(텍스트 추출) · OCR. 추출을 시작하기 전에는 NULL';
COMMENT ON COLUMN experienced_applicant_attachment.extracted_character_count IS '뽑힌 글자 수';
COMMENT ON COLUMN experienced_applicant_attachment.extracted_text IS '뽑힌 글. 사람이 고치지 않는다(2026-11-27 사용자 결정)';
COMMENT ON COLUMN experienced_applicant_attachment.failure_reason IS '받기 실패 · 추출 실패 · 글자 적음의 까닭';
COMMENT ON COLUMN experienced_applicant_attachment.extraction_round IS '추출 회차. 처음 1, 다시 받거나 다시 추출할 때마다 1씩 늘린다';
COMMENT ON COLUMN experienced_applicant_attachment.last_attempted_at IS '마지막으로 받기 · 추출을 시작한 때. 받기 전이면 NULL. 받는 중 · 추출 중에 멈춘 줄을 다시 집어 가는 데 쓴다(2절 11번)';
COMMENT ON COLUMN experienced_applicant_attachment.extracted_at IS '마지막 추출이 끝난 때';
COMMENT ON COLUMN experienced_applicant_attachment.is_deleted IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다';
COMMENT ON COLUMN experienced_applicant_attachment.created_by IS '등록아이디. 불러오기를 누른 관리자의 사번. 작업이 불러왔으면 SYSTEM';
COMMENT ON COLUMN experienced_applicant_attachment.created_at IS '등록일. 넣은 때';
COMMENT ON COLUMN experienced_applicant_attachment.updated_by IS '수정아이디. 마지막으로 고친 사람의 사번(작업이면 SYSTEM). 처음 넣을 때는 등록아이디와 같다';
COMMENT ON COLUMN experienced_applicant_attachment.updated_at IS '수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다';
-- ID: 'EXA' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(experienced_sequence.NEXTVAL, 8, '0')
CREATE UNIQUE INDEX exp_applicant_attachment_sequence_unique ON experienced_applicant_attachment (CASE WHEN is_deleted = 'N' THEN applicant_number END, CASE WHEN is_deleted = 'N' THEN sequence_number END);
CREATE INDEX exp_applicant_attachment_applicant_number_index ON experienced_applicant_attachment (applicant_number);
CREATE INDEX exp_applicant_attachment_extraction_status_last_attempted_at_index ON experienced_applicant_attachment (extraction_status, last_attempted_at);

-- 경력 불러오기 결과(지원자별)
CREATE TABLE experienced_applicant_import_result (
  import_id        VARCHAR2(20 CHAR) NOT NULL,
  applicant_number VARCHAR2(20 CHAR) NOT NULL,
  result_code      VARCHAR2(20 CHAR) NOT NULL,
  applicant_name   VARCHAR2(50 CHAR),
  applicant_type   VARCHAR2(30 CHAR),
  is_deleted       VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  created_by       VARCHAR2(30 CHAR) NOT NULL,
  created_at       TIMESTAMP NOT NULL,
  updated_by       VARCHAR2(30 CHAR) NOT NULL,
  updated_at       TIMESTAMP NOT NULL,
  CONSTRAINT exp_applicant_import_result_primary_key PRIMARY KEY (import_id, applicant_number),
  CONSTRAINT exp_applicant_import_result_check_1 CHECK (is_deleted IN ('Y', 'N')),
  CONSTRAINT exp_applicant_import_result_check_2 CHECK (result_code IN ('NEW', 'EXISTS')),
  CONSTRAINT exp_applicant_import_result_check_3 CHECK (result_code = 'NEW' OR applicant_type IS NULL)
);
COMMENT ON TABLE experienced_applicant_import_result IS '경력 불러오기 결과(지원자별)';
COMMENT ON COLUMN experienced_applicant_import_result.import_id IS '어느 불러오기인가 → experienced_applicant_import.import_id';
COMMENT ON COLUMN experienced_applicant_import_result.applicant_number IS '지원자ID. 채용 시스템이 지원 한 건마다 새로 만든다(같은 사람이 다시 지원해도 새 ID. 2026-12-05 사용자)';
COMMENT ON COLUMN experienced_applicant_import_result.result_code IS '결과 NEW(새로 받음) · EXISTS(우리 쪽에 이미 있어 건너뜀)';
COMMENT ON COLUMN experienced_applicant_import_result.applicant_name IS '그때 뷰의 이름. 건너뛴 지원자도 목록에서 누구인지 보이게 남긴다';
COMMENT ON COLUMN experienced_applicant_import_result.applicant_type IS 'NEW 이면 그때 정한 유형 코드(유형이 없으면 NULL). EXISTS 이면 NULL';
COMMENT ON COLUMN experienced_applicant_import_result.is_deleted IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다';
COMMENT ON COLUMN experienced_applicant_import_result.created_by IS '등록아이디. 불러오기를 누른 관리자의 사번. 작업이 불러왔으면 SYSTEM';
COMMENT ON COLUMN experienced_applicant_import_result.created_at IS '등록일. 넣은 때';
COMMENT ON COLUMN experienced_applicant_import_result.updated_by IS '수정아이디. 마지막으로 고친 사람의 사번(작업이면 SYSTEM). 처음 넣을 때는 등록아이디와 같다';
COMMENT ON COLUMN experienced_applicant_import_result.updated_at IS '수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다';
ALTER TABLE experienced_applicant_import_result ADD CONSTRAINT exp_applicant_import_result_import_id_foreign_key FOREIGN KEY (import_id) REFERENCES experienced_applicant_import(import_id);
CREATE INDEX exp_applicant_import_result_applicant_number_index ON experienced_applicant_import_result (applicant_number);

-- 경력 면접 일정
CREATE TABLE experienced_interview_schedule (
  interview_id        VARCHAR2(20 CHAR) NOT NULL,
  schedule_number     VARCHAR2(30 CHAR) NOT NULL,
  applicant_number    VARCHAR2(20 CHAR) NOT NULL,
  interview_kind_code VARCHAR2(30 CHAR) NOT NULL,
  start_at            TIMESTAMP NOT NULL,
  end_at              TIMESTAMP,
  place_name          VARCHAR2(100 CHAR),
  agent_id            VARCHAR2(20 CHAR),
  match_status        VARCHAR2(20 CHAR) NOT NULL,
  is_deleted          VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  created_by          VARCHAR2(30 CHAR) NOT NULL,
  created_at          TIMESTAMP NOT NULL,
  updated_by          VARCHAR2(30 CHAR) NOT NULL,
  updated_at          TIMESTAMP NOT NULL,
  CONSTRAINT exp_interview_schedule_primary_key PRIMARY KEY (interview_id),
  CONSTRAINT exp_interview_schedule_check_1 CHECK (is_deleted IN ('Y', 'N')),
  CONSTRAINT exp_interview_schedule_check_2 CHECK (REGEXP_LIKE(interview_id, '^EIV[0-9]{16}$')),
  CONSTRAINT exp_interview_schedule_check_3 CHECK (match_status IN ('MATCHED', 'DUPLICATE', 'UNKNOWN_KIND', 'NO_TYPE', 'NO_APPLICANT')),
  CONSTRAINT exp_interview_schedule_check_4 CHECK ((match_status = 'MATCHED' AND agent_id IS NOT NULL) OR (match_status <> 'MATCHED' AND agent_id IS NULL)),
  CONSTRAINT exp_interview_schedule_check_5 CHECK (end_at IS NULL OR end_at > start_at)
);
COMMENT ON TABLE experienced_interview_schedule IS '경력 면접 일정';
COMMENT ON COLUMN experienced_interview_schedule.interview_id IS '면접 키. 우리가 만든다. 화면 주소 · Agent 연결 · 면접 방 · 메모 · 평가 · 리포트 · 메일이 이 키를 쓴다(2026-12-05 사용자 "면접 키값을 우리가 만들어 사용하고 채용면접시스템에서 주는 건 기록용으로"). EIV + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리. 예 EIV2026120500000001. 시퀀스 experienced_sequence';
COMMENT ON COLUMN experienced_interview_schedule.schedule_number IS '채용 면접 시스템의 면접ID. 기록용. 다시 불러올 때 같은 면접을 찾는 데만 쓴다';
COMMENT ON COLUMN experienced_interview_schedule.applicant_number IS '지원자ID. 채용 시스템이 지원 한 건마다 새로 만든다(같은 사람이 다시 지원해도 새 ID. 2026-12-05 사용자)';
COMMENT ON COLUMN experienced_interview_schedule.interview_kind_code IS '면접 종류 코드. 경력 에이전트의 면접 종류 코드(agent.interview_kind_code)와 견준다';
COMMENT ON COLUMN experienced_interview_schedule.start_at IS '시작 시각(면접일 포함)';
COMMENT ON COLUMN experienced_interview_schedule.end_at IS '끝 시각(이 시각은 포함하지 않음)';
COMMENT ON COLUMN experienced_interview_schedule.place_name IS '장소';
COMMENT ON COLUMN experienced_interview_schedule.agent_id IS '맞춘 에이전트 → agent.agent_id. 지원자의 유형 + 면접 종류 코드로 찾는다. 맞추지 못했으면 NULL';
COMMENT ON COLUMN experienced_interview_schedule.match_status IS '맞춘 결과 MATCHED(맞춤) · DUPLICATE(같은 지원자의 같은 면접 종류가 이미 있음) · UNKNOWN_KIND(그 유형에 없는 면접 종류) · NO_TYPE(지원자의 유형을 정하지 못함) · NO_APPLICANT(기본사항에 없는 지원자)';
COMMENT ON COLUMN experienced_interview_schedule.is_deleted IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다';
COMMENT ON COLUMN experienced_interview_schedule.created_by IS '등록아이디. 불러오기를 누른 관리자의 사번. 작업이 불러왔으면 SYSTEM';
COMMENT ON COLUMN experienced_interview_schedule.created_at IS '등록일. 넣은 때';
COMMENT ON COLUMN experienced_interview_schedule.updated_by IS '수정아이디. 마지막으로 고친 사람의 사번(작업이면 SYSTEM). 처음 넣을 때는 등록아이디와 같다';
COMMENT ON COLUMN experienced_interview_schedule.updated_at IS '수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다';
-- ID: 'EIV' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(experienced_sequence.NEXTVAL, 8, '0')
ALTER TABLE experienced_interview_schedule ADD CONSTRAINT exp_interview_schedule_agent_id_foreign_key FOREIGN KEY (agent_id) REFERENCES agent(agent_id);
CREATE UNIQUE INDEX exp_interview_schedule_source_unique ON experienced_interview_schedule (schedule_number);
CREATE UNIQUE INDEX exp_interview_schedule_matched_unique ON experienced_interview_schedule (CASE WHEN match_status = 'MATCHED' AND is_deleted = 'N' THEN applicant_number END, CASE WHEN match_status = 'MATCHED' AND is_deleted = 'N' THEN agent_id END);
CREATE INDEX exp_interview_schedule_applicant_number_index ON experienced_interview_schedule (applicant_number);
CREATE INDEX exp_interview_schedule_start_at_index ON experienced_interview_schedule (start_at);
CREATE INDEX exp_interview_schedule_agent_id_index ON experienced_interview_schedule (agent_id);

-- 경력 면접 일정 × 면접위원
CREATE TABLE experienced_interview_schedule_interviewer (
  interview_id    VARCHAR2(20 CHAR) NOT NULL,
  employee_number VARCHAR2(30 CHAR) NOT NULL,
  knox_id         VARCHAR2(50 CHAR),
  is_deleted      VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  created_by      VARCHAR2(30 CHAR) NOT NULL,
  created_at      TIMESTAMP NOT NULL,
  updated_by      VARCHAR2(30 CHAR) NOT NULL,
  updated_at      TIMESTAMP NOT NULL,
  CONSTRAINT exp_interview_schedule_interviewer_primary_key PRIMARY KEY (interview_id, employee_number),
  CONSTRAINT exp_interview_schedule_interviewer_check_1 CHECK (is_deleted IN ('Y', 'N'))
);
COMMENT ON TABLE experienced_interview_schedule_interviewer IS '경력 면접 일정 × 면접위원';
COMMENT ON COLUMN experienced_interview_schedule_interviewer.interview_id IS '어느 면접인가 → experienced_interview_schedule.interview_id';
COMMENT ON COLUMN experienced_interview_schedule_interviewer.employee_number IS '면접위원 사번. 이름 · 부서는 저장하지 않고 사용자 표에서 찾는다(없으면 -)';
COMMENT ON COLUMN experienced_interview_schedule_interviewer.knox_id IS '녹스아이디';
COMMENT ON COLUMN experienced_interview_schedule_interviewer.is_deleted IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다';
COMMENT ON COLUMN experienced_interview_schedule_interviewer.created_by IS '등록아이디. 불러오기를 누른 관리자의 사번. 작업이 불러왔으면 SYSTEM';
COMMENT ON COLUMN experienced_interview_schedule_interviewer.created_at IS '등록일. 넣은 때';
COMMENT ON COLUMN experienced_interview_schedule_interviewer.updated_by IS '수정아이디. 마지막으로 고친 사람의 사번(작업이면 SYSTEM). 처음 넣을 때는 등록아이디와 같다';
COMMENT ON COLUMN experienced_interview_schedule_interviewer.updated_at IS '수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다';
ALTER TABLE experienced_interview_schedule_interviewer ADD CONSTRAINT exp_interview_schedule_interviewer_interview_id_foreign_key FOREIGN KEY (interview_id) REFERENCES experienced_interview_schedule(interview_id);
CREATE INDEX exp_interview_schedule_interviewer_employee_number_index ON experienced_interview_schedule_interviewer (employee_number);

-- 경력 사전 리포트
CREATE TABLE experienced_pre_interview_report (
  pre_interview_report_id VARCHAR2(20 CHAR) NOT NULL,
  applicant_number        VARCHAR2(20 CHAR) NOT NULL,
  generation_status       VARCHAR2(20 CHAR) NOT NULL,
  attempt_count           NUMBER(2) NOT NULL,
  last_attempted_at       TIMESTAMP NOT NULL,
  next_attempt_at         TIMESTAMP,
  content                 CLOB,
  failure_reason          VARCHAR2(1000 CHAR),
  ai_model_name           VARCHAR2(100 CHAR),
  prompt_version          VARCHAR2(30 CHAR),
  creation_cause          VARCHAR2(30 CHAR) NOT NULL,
  is_current              VARCHAR2(1 CHAR) NOT NULL,
  generated_at            TIMESTAMP,
  is_deleted              VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  created_by              VARCHAR2(30 CHAR) NOT NULL,
  created_at              TIMESTAMP NOT NULL,
  updated_by              VARCHAR2(30 CHAR) NOT NULL,
  updated_at              TIMESTAMP NOT NULL,
  CONSTRAINT exp_pre_interview_report_primary_key PRIMARY KEY (pre_interview_report_id),
  CONSTRAINT exp_pre_interview_report_check_1 CHECK (is_deleted IN ('Y', 'N')),
  CONSTRAINT exp_pre_interview_report_check_2 CHECK (REGEXP_LIKE(pre_interview_report_id, '^EPR[0-9]{16}$')),
  CONSTRAINT exp_pre_interview_report_check_3 CHECK (generation_status IN ('RUNNING', 'RETRY', 'SUCCEEDED', 'FAILED')),
  CONSTRAINT exp_pre_interview_report_check_4 CHECK ((generation_status = 'RETRY' AND next_attempt_at IS NOT NULL) OR (generation_status <> 'RETRY' AND next_attempt_at IS NULL)),
  CONSTRAINT exp_pre_interview_report_check_5 CHECK (is_current = 'N' OR generation_status = 'SUCCEEDED'),
  CONSTRAINT exp_pre_interview_report_check_6 CHECK (attempt_count >= 1),
  CONSTRAINT exp_pre_interview_report_check_7 CHECK (creation_cause IN ('FIRST', 'ATTACHMENT_CHANGED', 'MANUAL')),
  CONSTRAINT exp_pre_interview_report_check_8 CHECK (is_current IN ('Y', 'N'))
);
COMMENT ON TABLE experienced_pre_interview_report IS '경력 사전 리포트';
COMMENT ON COLUMN experienced_pre_interview_report.pre_interview_report_id IS '사전 리포트 ID. EPR + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리. 예 EPR2026120500000001. 시퀀스 experienced_sequence';
COMMENT ON COLUMN experienced_pre_interview_report.applicant_number IS '지원자ID. 채용 시스템이 지원 한 건마다 새로 만든다(같은 사람이 다시 지원해도 새 ID. 2026-12-05 사용자)';
COMMENT ON COLUMN experienced_pre_interview_report.generation_status IS '상태 RUNNING(만드는 중) · RETRY(다시 시도 기다림) · SUCCEEDED(만들어짐) · FAILED(실패)';
COMMENT ON COLUMN experienced_pre_interview_report.attempt_count IS '이 한 번 만들기에 시도한 횟수. 시작할 때 1, 다시 시도할 때마다 1씩 는다. 최대는 서버 설정(임시 3번)';
COMMENT ON COLUMN experienced_pre_interview_report.last_attempted_at IS '마지막으로 시도를 시작한 때';
COMMENT ON COLUMN experienced_pre_interview_report.next_attempt_at IS '다음에 다시 시도할 때. RETRY 일 때만';
COMMENT ON COLUMN experienced_pre_interview_report.content IS '사전 리포트 전체(JSON 하나. 모양은 신입과 같다). 다 만들기 전 · 실패는 NULL';
COMMENT ON COLUMN experienced_pre_interview_report.failure_reason IS '실패 까닭. 질문 묶음은 개수 부족의 까닭도 적는다';
COMMENT ON COLUMN experienced_pre_interview_report.ai_model_name IS '만들 때 쓴 AI 모델 이름';
COMMENT ON COLUMN experienced_pre_interview_report.prompt_version IS '만들 때 쓴 지시문 판(서버가 정한 글자, common-report-v1. 2026-12-15). 시작하기 전에 실패했으면 NULL. 그 전에 만든 줄은 NULL';
COMMENT ON COLUMN experienced_pre_interview_report.creation_cause IS '만든 까닭 FIRST(처음) · ATTACHMENT_CHANGED(다시 추출해 첨부파일이 바뀜, 자동) · MANUAL(사람이 다시 만들기를 누름)';
COMMENT ON COLUMN experienced_pre_interview_report.is_current IS '지금 쓰는 줄인가. 다 만든 줄만 Y';
COMMENT ON COLUMN experienced_pre_interview_report.generated_at IS '다 만든 때';
COMMENT ON COLUMN experienced_pre_interview_report.is_deleted IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다';
COMMENT ON COLUMN experienced_pre_interview_report.created_by IS '등록아이디. 불러오기를 누른 관리자의 사번. 작업이 불러왔으면 SYSTEM';
COMMENT ON COLUMN experienced_pre_interview_report.created_at IS '등록일. 넣은 때';
COMMENT ON COLUMN experienced_pre_interview_report.updated_by IS '수정아이디. 마지막으로 고친 사람의 사번(작업이면 SYSTEM). 처음 넣을 때는 등록아이디와 같다';
COMMENT ON COLUMN experienced_pre_interview_report.updated_at IS '수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다';
-- ID: 'EPR' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(experienced_sequence.NEXTVAL, 8, '0')
CREATE UNIQUE INDEX exp_pre_interview_report_current_unique ON experienced_pre_interview_report (CASE WHEN is_current = 'Y' AND is_deleted = 'N' THEN applicant_number END);
CREATE INDEX exp_pre_interview_report_applicant_number_index ON experienced_pre_interview_report (applicant_number);
CREATE INDEX exp_pre_interview_report_generation_status_next_attempt_at_index ON experienced_pre_interview_report (generation_status, next_attempt_at);

-- 경력 사전 리포트 × 첨부파일
CREATE TABLE experienced_pre_interview_report_attachment (
  pre_interview_report_id VARCHAR2(20 CHAR) NOT NULL,
  attachment_id           VARCHAR2(20 CHAR) NOT NULL,
  file_name               VARCHAR2(255 CHAR) NOT NULL,
  usage_status            VARCHAR2(20 CHAR) NOT NULL,
  used_extraction_round   NUMBER(5),
  is_deleted              VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  created_by              VARCHAR2(30 CHAR) NOT NULL,
  created_at              TIMESTAMP NOT NULL,
  updated_by              VARCHAR2(30 CHAR) NOT NULL,
  updated_at              TIMESTAMP NOT NULL,
  CONSTRAINT exp_pre_interview_report_attachment_primary_key PRIMARY KEY (pre_interview_report_id, attachment_id),
  CONSTRAINT exp_pre_interview_report_attachment_check_1 CHECK (is_deleted IN ('Y', 'N')),
  CONSTRAINT exp_pre_interview_report_attachment_check_2 CHECK (usage_status IN ('USED', 'FAILED', 'LOW', 'DOWNLOAD_FAILED')),
  CONSTRAINT exp_pre_interview_report_attachment_check_3 CHECK ((usage_status = 'USED' AND used_extraction_round IS NOT NULL) OR (usage_status <> 'USED' AND used_extraction_round IS NULL))
);
COMMENT ON TABLE experienced_pre_interview_report_attachment IS '경력 사전 리포트 × 첨부파일';
COMMENT ON COLUMN experienced_pre_interview_report_attachment.pre_interview_report_id IS '어느 사전 리포트인가 → experienced_pre_interview_report.pre_interview_report_id';
COMMENT ON COLUMN experienced_pre_interview_report_attachment.attachment_id IS '어느 첨부파일인가 → experienced_applicant_attachment.attachment_id. 첨부파일은 지움 표시만 하므로 비지 않는다';
COMMENT ON COLUMN experienced_pre_interview_report_attachment.file_name IS '그때의 파일명';
COMMENT ON COLUMN experienced_pre_interview_report_attachment.usage_status IS '어떻게 썼나 USED(썼다) · FAILED(추출 실패라 뺌) · LOW(글자 적음이라 뺌) · DOWNLOAD_FAILED(받지 못해 뺌)';
COMMENT ON COLUMN experienced_pre_interview_report_attachment.used_extraction_round IS '쓴 추출 회차. 쓰지 못했으면 NULL';
COMMENT ON COLUMN experienced_pre_interview_report_attachment.is_deleted IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다';
COMMENT ON COLUMN experienced_pre_interview_report_attachment.created_by IS '등록아이디. 불러오기를 누른 관리자의 사번. 작업이 불러왔으면 SYSTEM';
COMMENT ON COLUMN experienced_pre_interview_report_attachment.created_at IS '등록일. 넣은 때';
COMMENT ON COLUMN experienced_pre_interview_report_attachment.updated_by IS '수정아이디. 마지막으로 고친 사람의 사번(작업이면 SYSTEM). 처음 넣을 때는 등록아이디와 같다';
COMMENT ON COLUMN experienced_pre_interview_report_attachment.updated_at IS '수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다';
ALTER TABLE experienced_pre_interview_report_attachment ADD CONSTRAINT exp_pre_interview_report_attachment_pre_interview_report_id_foreign_key FOREIGN KEY (pre_interview_report_id) REFERENCES experienced_pre_interview_report(pre_interview_report_id);
ALTER TABLE experienced_pre_interview_report_attachment ADD CONSTRAINT exp_pre_interview_report_attachment_attachment_id_foreign_key FOREIGN KEY (attachment_id) REFERENCES experienced_applicant_attachment(attachment_id);
CREATE INDEX exp_pre_interview_report_attachment_attachment_id_index ON experienced_pre_interview_report_attachment (attachment_id);

-- 경력 면접 종류별 리포트(2026-12-15)
CREATE TABLE experienced_interview_kind_report (
  kind_report_id           VARCHAR2(20 CHAR) NOT NULL,
  applicant_number         VARCHAR2(20 CHAR) NOT NULL,
  agent_id                 VARCHAR2(20 CHAR) NOT NULL,
  pre_interview_report_id  VARCHAR2(20 CHAR),
  generation_status        VARCHAR2(20 CHAR) NOT NULL,
  attempt_count            NUMBER(2) DEFAULT 1 NOT NULL,
  last_attempted_at        TIMESTAMP NOT NULL,
  next_attempt_at          TIMESTAMP,
  failure_reason           VARCHAR2(1000 CHAR),
  ai_model_name            VARCHAR2(100 CHAR),
  prompt_version           VARCHAR2(30 CHAR),
  creation_cause           VARCHAR2(30 CHAR) NOT NULL,
  is_current               VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  generated_at             TIMESTAMP,
  is_deleted               VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  created_by               VARCHAR2(30 CHAR) NOT NULL,
  created_at               TIMESTAMP NOT NULL,
  updated_by               VARCHAR2(30 CHAR) NOT NULL,
  updated_at               TIMESTAMP NOT NULL,
  CONSTRAINT exp_interview_kind_report_primary_key PRIMARY KEY (kind_report_id),
  CONSTRAINT exp_interview_kind_report_check_1 CHECK (is_deleted IN ('Y', 'N')),
  CONSTRAINT exp_interview_kind_report_check_2 CHECK (REGEXP_LIKE(kind_report_id, '^EKR[0-9]{16}$')),
  CONSTRAINT exp_interview_kind_report_check_3 CHECK (generation_status IN ('RUNNING', 'RETRY', 'SUCCEEDED', 'FAILED')),
  CONSTRAINT exp_interview_kind_report_check_4 CHECK ((generation_status = 'RETRY' AND next_attempt_at IS NOT NULL) OR (generation_status <> 'RETRY' AND next_attempt_at IS NULL)),
  CONSTRAINT exp_interview_kind_report_check_5 CHECK (is_current = 'N' OR generation_status = 'SUCCEEDED'),
  CONSTRAINT exp_interview_kind_report_check_6 CHECK (attempt_count >= 1),
  CONSTRAINT exp_interview_kind_report_check_7 CHECK (creation_cause IN ('FIRST', 'ATTACHMENT_CHANGED', 'MANUAL')),
  CONSTRAINT exp_interview_kind_report_check_8 CHECK (is_current IN ('Y', 'N'))
);
COMMENT ON TABLE experienced_interview_kind_report IS '경력 면접 종류별 리포트(지원자 × 면접 종류마다 요약 + 확인할 점을 한 번 만든 것)';
COMMENT ON COLUMN experienced_interview_kind_report.kind_report_id IS '면접 종류별 리포트 ID. EKR + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리(앞을 0으로 채움). 예 EKR2026121500000001. 시퀀스 experienced_sequence';
COMMENT ON COLUMN experienced_interview_kind_report.applicant_number IS '지원자ID. 경력 지원자 표와 글자로 잇는다(외래 키 없음)';
COMMENT ON COLUMN experienced_interview_kind_report.agent_id IS '면접 종류 → agent.agent_id. 지원자 × 면접 종류마다 따로 만든다';
COMMENT ON COLUMN experienced_interview_kind_report.pre_interview_report_id IS '만들 때 쓴 사전 리포트(공통 부분) → experienced_pre_interview_report.pre_interview_report_id. 없었거나 실패했으면 NULL';
COMMENT ON COLUMN experienced_interview_kind_report.generation_status IS '상태. RUNNING(만드는 중) · RETRY(다시 시도 기다림) · SUCCEEDED(만들어짐) · FAILED(실패). 요약과 확인할 점이 모두 끝나야 SUCCEEDED';
COMMENT ON COLUMN experienced_interview_kind_report.attempt_count IS '이 한 번 만들기에 시도한 횟수. 시작할 때 1, 다시 시도할 때마다 1씩 는다';
COMMENT ON COLUMN experienced_interview_kind_report.last_attempted_at IS '마지막으로 시도를 시작한 때';
COMMENT ON COLUMN experienced_interview_kind_report.next_attempt_at IS '다음에 다시 시도할 때. 다시 시도 기다림(RETRY)일 때만 채운다';
COMMENT ON COLUMN experienced_interview_kind_report.failure_reason IS '실패 까닭. 다시 시도 기다림 · 실패면 마지막 오류';
COMMENT ON COLUMN experienced_interview_kind_report.ai_model_name IS '만들 때 쓴 AI 모델 이름. 시작하기 전에 실패했으면 NULL';
COMMENT ON COLUMN experienced_interview_kind_report.prompt_version IS '만들 때 쓴 지시문 판(서버가 정한 글자, 예 kind-report-v1). 시작하기 전에 실패했으면 NULL';
COMMENT ON COLUMN experienced_interview_kind_report.creation_cause IS '만든 까닭. FIRST(처음) · ATTACHMENT_CHANGED(다시 추출해 첨부파일이 바뀜, 자동) · MANUAL(사람이 다시 만들기를 누름)';
COMMENT ON COLUMN experienced_interview_kind_report.is_current IS '지금 쓰는 줄인가. 다 만든 줄만 Y 가 될 수 있다. (지원자ID, 에이전트)마다 하나';
COMMENT ON COLUMN experienced_interview_kind_report.generated_at IS '다 만든 때. 결과가 나오면 채운다';
COMMENT ON COLUMN experienced_interview_kind_report.is_deleted IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값)';
COMMENT ON COLUMN experienced_interview_kind_report.created_by IS '등록아이디. 만들기를 누른 사람의 사번. 작업이 만들었으면 SYSTEM';
COMMENT ON COLUMN experienced_interview_kind_report.created_at IS '등록일. 만들기 시작한 때';
COMMENT ON COLUMN experienced_interview_kind_report.updated_by IS '수정아이디. 마지막으로 고친 사람의 사번. 처음 넣을 때는 등록아이디와 같다. 다시 시도 · 상태 바꾸기 등 시스템이 고치면 SYSTEM';
COMMENT ON COLUMN experienced_interview_kind_report.updated_at IS '수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다';
-- ID: 'EKR' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(experienced_sequence.NEXTVAL, 8, '0'). 시퀀스는 sequences.sql 이 먼저 만든다
ALTER TABLE experienced_interview_kind_report ADD CONSTRAINT exp_interview_kind_report_agent_id_foreign_key FOREIGN KEY (agent_id) REFERENCES agent(agent_id);
ALTER TABLE experienced_interview_kind_report ADD CONSTRAINT exp_interview_kind_report_pre_interview_report_id_foreign_key FOREIGN KEY (pre_interview_report_id) REFERENCES experienced_pre_interview_report(pre_interview_report_id);
CREATE UNIQUE INDEX exp_interview_kind_report_current_unique ON experienced_interview_kind_report (CASE WHEN is_current = 'Y' AND is_deleted = 'N' THEN applicant_number END, CASE WHEN is_current = 'Y' AND is_deleted = 'N' THEN agent_id END);
CREATE INDEX exp_interview_kind_report_applicant_number_index ON experienced_interview_kind_report (applicant_number);
CREATE INDEX exp_interview_kind_report_agent_id_index ON experienced_interview_kind_report (agent_id);
CREATE INDEX exp_interview_kind_report_pre_interview_report_id_index ON experienced_interview_kind_report (pre_interview_report_id);
CREATE INDEX exp_interview_kind_report_generation_status_next_attempt_at_index ON experienced_interview_kind_report (generation_status, next_attempt_at);

-- 경력 면접 종류별 리포트의 칸: 질문 유형마다 요약 + 확인할 점(2026-12-15)
CREATE TABLE experienced_check_point (
  check_point_id     VARCHAR2(20 CHAR) NOT NULL,
  kind_report_id     VARCHAR2(20 CHAR) NOT NULL,
  sequence_number    NUMBER(3) NOT NULL,
  question_type_id   VARCHAR2(20 CHAR) NOT NULL,
  question_type_name VARCHAR2(100 CHAR) NOT NULL,
  summary            VARCHAR2(1000 CHAR) NOT NULL,
  sources            VARCHAR2(500 CHAR),
  title              VARCHAR2(200 CHAR),
  content            VARCHAR2(1000 CHAR),
  is_deleted         VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  created_by         VARCHAR2(30 CHAR) NOT NULL,
  created_at         TIMESTAMP NOT NULL,
  updated_by         VARCHAR2(30 CHAR) NOT NULL,
  updated_at         TIMESTAMP NOT NULL,
  CONSTRAINT exp_check_point_primary_key PRIMARY KEY (check_point_id),
  CONSTRAINT exp_check_point_check_1 CHECK (is_deleted IN ('Y', 'N')),
  CONSTRAINT exp_check_point_check_2 CHECK (REGEXP_LIKE(check_point_id, '^ECP[0-9]{16}$')),
  CONSTRAINT exp_check_point_check_3 CHECK (sequence_number >= 1),
  CONSTRAINT exp_check_point_check_4 CHECK ((title IS NULL AND content IS NULL) OR (title IS NOT NULL AND content IS NOT NULL)),
  CONSTRAINT exp_check_point_order_unique UNIQUE (kind_report_id, sequence_number),
  CONSTRAINT exp_check_point_type_unique UNIQUE (kind_report_id, question_type_id)
);
COMMENT ON TABLE experienced_check_point IS '경력 면접 종류별 요약과 확인할 점(질문 유형마다 한 줄)';
COMMENT ON COLUMN experienced_check_point.check_point_id IS '확인할 점 ID. ECP + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리(앞을 0으로 채움). 예 ECP2026121500000001. 시퀀스 question_sequence';
COMMENT ON COLUMN experienced_check_point.kind_report_id IS '어느 면접 종류별 리포트의 칸인가 → experienced_interview_kind_report.kind_report_id';
COMMENT ON COLUMN experienced_check_point.sequence_number IS '리포트 안의 순서(질문 유형의 순서, 1부터)';
COMMENT ON COLUMN experienced_check_point.question_type_id IS '어느 질문 유형의 칸인가 → question_type.question_type_id. 리포트마다 질문 유형 하나에 하나';
COMMENT ON COLUMN experienced_check_point.question_type_name IS '만든 때의 질문 유형 이름(화면의 배지)';
COMMENT ON COLUMN experienced_check_point.summary IS '요약. 이 질문 유형과 관계있는, 지원자 정보에 적힌 사실 1 ~ 2문장';
COMMENT ON COLUMN experienced_check_point.sources IS '근거 항목. 요약의 근거가 된 지원자 정보 항목 이름을 쉼표로 이은 것. 예 근무경력.담당업무';
COMMENT ON COLUMN experienced_check_point.title IS '확인할 점의 제목. 만들지 못했으면 NULL. 예 이직 사유';
COMMENT ON COLUMN experienced_check_point.content IS '확인할 점의 설명: 무엇을 물어 확인할지. 제목과 함께 차거나 함께 빈다';
COMMENT ON COLUMN experienced_check_point.is_deleted IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값)';
COMMENT ON COLUMN experienced_check_point.created_by IS '등록아이디. 만들기를 누른 사람의 사번. 작업이 만들었으면 SYSTEM';
COMMENT ON COLUMN experienced_check_point.created_at IS '등록일. 만들기 시작한 때';
COMMENT ON COLUMN experienced_check_point.updated_by IS '수정아이디. 마지막으로 고친 사람의 사번. 처음 넣을 때는 등록아이디와 같다. 다시 시도 · 상태 바꾸기 등 시스템이 고치면 SYSTEM';
COMMENT ON COLUMN experienced_check_point.updated_at IS '수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다';
-- ID: 'ECP' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(question_sequence.NEXTVAL, 8, '0'). 시퀀스는 sequences.sql 이 먼저 만든다
ALTER TABLE experienced_check_point ADD CONSTRAINT exp_check_point_kind_report_id_foreign_key FOREIGN KEY (kind_report_id) REFERENCES experienced_interview_kind_report(kind_report_id);
ALTER TABLE experienced_check_point ADD CONSTRAINT exp_check_point_question_type_id_foreign_key FOREIGN KEY (question_type_id) REFERENCES question_type(question_type_id);
CREATE INDEX exp_check_point_question_type_id_index ON experienced_check_point (question_type_id);

-- 경력 질문 묶음
CREATE TABLE experienced_question_set (
  question_set_id             VARCHAR2(20 CHAR) NOT NULL,
  applicant_number            VARCHAR2(20 CHAR) NOT NULL,
  agent_id                    VARCHAR2(20 CHAR) NOT NULL,
  persona_id                  VARCHAR2(20 CHAR),
  default_question_set_id     VARCHAR2(20 CHAR),
  pre_interview_report_id     VARCHAR2(20 CHAR),
  kind_report_id              VARCHAR2(20 CHAR),
  regeneration_scope          VARCHAR2(20 CHAR) NOT NULL,
  base_question_set_id        VARCHAR2(20 CHAR),
  target_question_count       NUMBER(2) NOT NULL,
  generation_result           VARCHAR2(20 CHAR) NOT NULL,
  attempt_count               NUMBER(2) NOT NULL,
  last_attempted_at           TIMESTAMP NOT NULL,
  next_attempt_at             TIMESTAMP,
  failure_reason              VARCHAR2(1000 CHAR),
  ai_model_name               VARCHAR2(100 CHAR),
  prompt_version              VARCHAR2(30 CHAR),
  creation_cause              VARCHAR2(30 CHAR) NOT NULL,
  is_current                  VARCHAR2(1 CHAR) NOT NULL,
  generated_at                TIMESTAMP,
  is_deleted                  VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  created_by                  VARCHAR2(30 CHAR) NOT NULL,
  created_at                  TIMESTAMP NOT NULL,
  updated_by                  VARCHAR2(30 CHAR) NOT NULL,
  updated_at                  TIMESTAMP NOT NULL,
  CONSTRAINT exp_question_set_primary_key PRIMARY KEY (question_set_id),
  CONSTRAINT exp_question_set_check_1 CHECK (is_deleted IN ('Y', 'N')),
  CONSTRAINT exp_question_set_check_2 CHECK (REGEXP_LIKE(question_set_id, '^EQS[0-9]{16}$')),
  CONSTRAINT exp_question_set_check_5 CHECK (regeneration_scope IN ('ALL', 'SELECTED')),
  CONSTRAINT exp_question_set_check_6 CHECK ((regeneration_scope = 'ALL' AND base_question_set_id IS NULL) OR (regeneration_scope = 'SELECTED' AND base_question_set_id IS NOT NULL)),
  CONSTRAINT exp_question_set_check_7 CHECK (target_question_count BETWEEN 1 AND 10),
  CONSTRAINT exp_question_set_check_8 CHECK (generation_result IN ('RUNNING', 'RETRY', 'OK', 'SHORT', 'FALLBACK', 'FAILED')),
  CONSTRAINT exp_question_set_check_9 CHECK ((generation_result = 'RETRY' AND next_attempt_at IS NOT NULL) OR (generation_result <> 'RETRY' AND next_attempt_at IS NULL)),
  CONSTRAINT exp_question_set_check_10 CHECK (is_current = 'N' OR generation_result IN ('OK', 'SHORT', 'FALLBACK')),
  CONSTRAINT exp_question_set_check_11 CHECK (attempt_count >= 1),
  CONSTRAINT exp_question_set_check_12 CHECK (creation_cause IN ('FIRST', 'ATTACHMENT_CHANGED', 'MANUAL')),
  CONSTRAINT exp_question_set_check_13 CHECK (is_current IN ('Y', 'N')),
  CONSTRAINT exp_question_set_check_14 CHECK (default_question_set_id IS NULL OR persona_id IS NOT NULL)
);
COMMENT ON TABLE experienced_question_set IS '경력 질문 묶음';
COMMENT ON COLUMN experienced_question_set.question_set_id IS '질문 묶음 ID. EQS + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리. 예 EQS2026120500000001. 시퀀스 question_sequence';
COMMENT ON COLUMN experienced_question_set.applicant_number IS '지원자ID. 채용 시스템이 지원 한 건마다 새로 만든다(같은 사람이 다시 지원해도 새 ID. 2026-12-05 사용자)';
COMMENT ON COLUMN experienced_question_set.agent_id IS '어느 에이전트(유형 × 면접 종류)의 질문인가 → agent.agent_id. 면접은 (지원자ID, 에이전트)로 맞춘 일정에서 찾는다';
COMMENT ON COLUMN experienced_question_set.persona_id IS '만들 때 쓴 페르소나 → persona.persona_id. NULL = 페르소나 없이(2026-12-15 부터 기본 묶음은 늘 NULL). 페르소나 묶음은 반드시';
COMMENT ON COLUMN experienced_question_set.default_question_set_id IS '페르소나 묶음이 말투를 바꾼 기본 묶음 → experienced_question_set.question_set_id(2026-12-15). 페르소나 묶음만 채운다. NULL = 기본 묶음, 값이 있으면 페르소나 묶음(만든 쪽 칸 creator_kind 는 2026-12-15 에 없앴다)';
COMMENT ON COLUMN experienced_question_set.pre_interview_report_id IS '만들 때 쓴 사전 리포트 → experienced_pre_interview_report.pre_interview_report_id. 리포트가 실패했으면 NULL';
COMMENT ON COLUMN experienced_question_set.kind_report_id IS '만들 때 쓴 면접 종류별 리포트 → experienced_interview_kind_report.kind_report_id. 없었거나 실패했으면 NULL(확인할 점 없이 만든 질문. 2026-12-15)';
COMMENT ON COLUMN experienced_question_set.regeneration_scope IS '만든 범위 ALL(전체) · SELECTED(고른 질문만)';
COMMENT ON COLUMN experienced_question_set.base_question_set_id IS '고른 질문만 다시 만들 때 바탕 묶음 → experienced_question_set.question_set_id. ALL 이면 NULL';
COMMENT ON COLUMN experienced_question_set.target_question_count IS '목표 질문 수(1~10). 질문 준비의 최대 질문 수를 옮겨 적는다';
COMMENT ON COLUMN experienced_question_set.generation_result IS '상태 · 결과 RUNNING · RETRY · OK(정상) · SHORT(개수 부족) · FALLBACK(대체 질문) · FAILED';
COMMENT ON COLUMN experienced_question_set.attempt_count IS '이 한 번 만들기에 시도한 횟수. 시작할 때 1, 다시 시도할 때마다 1씩 는다. 최대는 서버 설정(임시 3번)';
COMMENT ON COLUMN experienced_question_set.last_attempted_at IS '마지막으로 시도를 시작한 때';
COMMENT ON COLUMN experienced_question_set.next_attempt_at IS '다음에 다시 시도할 때. RETRY 일 때만';
COMMENT ON COLUMN experienced_question_set.failure_reason IS '실패 까닭. 질문 묶음은 개수 부족의 까닭도 적는다';
COMMENT ON COLUMN experienced_question_set.ai_model_name IS '만들 때 쓴 AI 모델 이름';
COMMENT ON COLUMN experienced_question_set.prompt_version IS '만들 때 쓴 지시문 판(서버가 정한 글자, questions-v1. 2026-12-15). 시작하기 전에 실패했으면 NULL. 그 전에 만든 줄은 NULL';
COMMENT ON COLUMN experienced_question_set.creation_cause IS '만든 까닭 FIRST(처음) · ATTACHMENT_CHANGED(다시 추출해 첨부파일이 바뀜, 자동) · MANUAL(사람이 다시 만들기를 누름)';
COMMENT ON COLUMN experienced_question_set.is_current IS '지금 쓰는 줄인가. 다 만든 줄만 Y';
COMMENT ON COLUMN experienced_question_set.generated_at IS '다 만든 때';
COMMENT ON COLUMN experienced_question_set.is_deleted IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다';
COMMENT ON COLUMN experienced_question_set.created_by IS '등록아이디. 불러오기를 누른 관리자의 사번. 작업이 불러왔으면 SYSTEM';
COMMENT ON COLUMN experienced_question_set.created_at IS '등록일. 넣은 때';
COMMENT ON COLUMN experienced_question_set.updated_by IS '수정아이디. 마지막으로 고친 사람의 사번(작업이면 SYSTEM). 처음 넣을 때는 등록아이디와 같다';
COMMENT ON COLUMN experienced_question_set.updated_at IS '수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다';
-- ID: 'EQS' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(question_sequence.NEXTVAL, 8, '0')
ALTER TABLE experienced_question_set ADD CONSTRAINT exp_question_set_agent_id_foreign_key FOREIGN KEY (agent_id) REFERENCES agent(agent_id);
ALTER TABLE experienced_question_set ADD CONSTRAINT exp_question_set_persona_id_foreign_key FOREIGN KEY (persona_id) REFERENCES persona(persona_id);
ALTER TABLE experienced_question_set ADD CONSTRAINT exp_question_set_pre_interview_report_id_foreign_key FOREIGN KEY (pre_interview_report_id) REFERENCES experienced_pre_interview_report(pre_interview_report_id);
ALTER TABLE experienced_question_set ADD CONSTRAINT exp_question_set_kind_report_id_foreign_key FOREIGN KEY (kind_report_id) REFERENCES experienced_interview_kind_report(kind_report_id);
ALTER TABLE experienced_question_set ADD CONSTRAINT exp_question_set_base_question_set_id_foreign_key FOREIGN KEY (base_question_set_id) REFERENCES experienced_question_set(question_set_id);
ALTER TABLE experienced_question_set ADD CONSTRAINT exp_question_set_default_question_set_id_foreign_key FOREIGN KEY (default_question_set_id) REFERENCES experienced_question_set(question_set_id);
CREATE UNIQUE INDEX exp_question_set_current_unique ON experienced_question_set (CASE WHEN is_current = 'Y' AND is_deleted = 'N' THEN applicant_number END, CASE WHEN is_current = 'Y' AND is_deleted = 'N' THEN agent_id END, CASE WHEN is_current = 'Y' AND is_deleted = 'N' THEN CASE WHEN default_question_set_id IS NOT NULL THEN persona_id ELSE '-' END END);
CREATE INDEX exp_question_set_applicant_number_agent_id_index ON experienced_question_set (applicant_number, agent_id);
CREATE INDEX exp_question_set_agent_id_index ON experienced_question_set (agent_id);
CREATE INDEX exp_question_set_generation_result_next_attempt_at_index ON experienced_question_set (generation_result, next_attempt_at);
CREATE INDEX exp_question_set_pre_interview_report_id_index ON experienced_question_set (pre_interview_report_id);
CREATE INDEX exp_question_set_kind_report_id_index ON experienced_question_set (kind_report_id);
CREATE INDEX exp_question_set_base_question_set_id_index ON experienced_question_set (base_question_set_id);
CREATE INDEX exp_question_set_persona_id_index ON experienced_question_set (persona_id);
CREATE INDEX exp_question_set_default_question_set_id_index ON experienced_question_set (default_question_set_id);

-- 경력 면접 질문
CREATE TABLE experienced_question (
  question_id             VARCHAR2(20 CHAR) NOT NULL,
  question_set_id         VARCHAR2(20 CHAR) NOT NULL,
  parent_question_id      VARCHAR2(20 CHAR),
  question_type_id        VARCHAR2(20 CHAR),
  question_type_name      VARCHAR2(100 CHAR),
  question_type_priority  NUMBER(10),
  copied_from_question_id VARCHAR2(20 CHAR),
  generated_question_set_id VARCHAR2(20 CHAR) NOT NULL,
  default_question_id     VARCHAR2(20 CHAR),
  check_point_id          VARCHAR2(20 CHAR),
  sequence_number         NUMBER(3) NOT NULL,
  question_text           VARCHAR2(1000 CHAR) NOT NULL,
  referenced_information  VARCHAR2(500 CHAR),
  first_question_score    NUMBER(3),
  expected_answer_types   VARCHAR2(400 CHAR),
  evaluation_guide        VARCHAR2(400 CHAR),
  is_fallback             VARCHAR2(1 CHAR) NOT NULL,
  is_deleted              VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  created_by              VARCHAR2(30 CHAR) NOT NULL,
  created_at              TIMESTAMP NOT NULL,
  updated_by              VARCHAR2(30 CHAR) NOT NULL,
  updated_at              TIMESTAMP NOT NULL,
  CONSTRAINT exp_question_primary_key PRIMARY KEY (question_id),
  CONSTRAINT exp_question_check_1 CHECK (is_deleted IN ('Y', 'N')),
  CONSTRAINT exp_question_check_2 CHECK (REGEXP_LIKE(question_id, '^EQI[0-9]{16}$')),
  CONSTRAINT exp_question_check_3 CHECK (is_fallback IN ('Y', 'N')),
  CONSTRAINT exp_question_check_4 CHECK (sequence_number >= 1),
  CONSTRAINT exp_question_check_5 CHECK (parent_question_id IS NULL OR parent_question_id <> question_id),
  CONSTRAINT exp_question_check_6 CHECK (check_point_id IS NULL OR (parent_question_id IS NULL AND is_fallback = 'N')),
  CONSTRAINT exp_question_check_7 CHECK (first_question_score IS NULL OR (first_question_score BETWEEN 0 AND 100)),
  CONSTRAINT exp_question_check_8 CHECK (default_question_id IS NULL OR default_question_id <> question_id),
  CONSTRAINT exp_question_check_9 CHECK ((copied_from_question_id IS NULL AND generated_question_set_id = question_set_id) OR (copied_from_question_id IS NOT NULL AND generated_question_set_id <> question_set_id))
);
COMMENT ON TABLE experienced_question IS '경력 면접 질문';
COMMENT ON COLUMN experienced_question.question_id IS '질문 ID. EQI + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리. 예 EQI2026120500000001. 시퀀스 question_sequence';
COMMENT ON COLUMN experienced_question.question_set_id IS '어느 묶음의 질문인가 → experienced_question_set.question_set_id';
COMMENT ON COLUMN experienced_question.parent_question_id IS '예상 꼬리 질문이면 위 질문 → experienced_question.question_id. 준비된 질문은 NULL';
COMMENT ON COLUMN experienced_question.question_type_id IS '어느 질문 유형으로 만들었나 → question_type.question_type_id. 예상 꼬리 질문 · 질문 유형 없이 만든 질문은 NULL';
COMMENT ON COLUMN experienced_question.question_type_name IS '만든 때의 질문 유형 이름';
COMMENT ON COLUMN experienced_question.question_type_priority IS '만든 때의 질문 유형 우선순위';
COMMENT ON COLUMN experienced_question.copied_from_question_id IS '고른 질문만 다시 만들 때 바탕 묶음에서 옮겨 적은 줄 → experienced_question.question_id';
COMMENT ON COLUMN experienced_question.generated_question_set_id IS '이 줄을 AI가 실제로 만든 묶음 → experienced_question_set.question_set_id(2026-12-15). 옮겨 적지 않은 줄은 자기 묶음, 옮겨 적은 줄은 바탕 줄의 값. 페르소나 묶음의 줄은 그 페르소나 묶음';
COMMENT ON COLUMN experienced_question.default_question_id IS '페르소나 묶음의 줄이면 짝인 기본 묶음의 줄 → experienced_question.question_id(2026-12-15). 순서 · 유형 · 확인할 점은 그 줄과 같고 글만 다르다. 그 밖에는 NULL';
COMMENT ON COLUMN experienced_question.check_point_id IS '바탕 확인할 점 → experienced_check_point.check_point_id. 확인할 점에서 만든 준비된 질문만 채운다(꼬리 질문 · 대체 질문은 NULL. 2026-12-15). 옮겨 적은 줄은 바탕 줄의 값';
COMMENT ON COLUMN experienced_question.sequence_number IS '순서. 준비된 질문은 묶음 안, 예상 꼬리 질문은 위 질문 안에서 1부터';
COMMENT ON COLUMN experienced_question.question_text IS '질문 글';
COMMENT ON COLUMN experienced_question.referenced_information IS '참고한 지원자 정보(예: 근무경력, 첨부파일 이력서)';
COMMENT ON COLUMN experienced_question.first_question_score IS '첫 질문 지수 0 ~ 100. 면접의 첫 질문으로 얼마나 알맞은가(AI가 매김). 확인할 점에서 만든 준비된 질문만, 그 밖에는 NULL(2026-12-15. 신입과 같다)';
COMMENT ON COLUMN experienced_question.expected_answer_types IS '예상 답변 유형. AI가 쓴 줄들을 줄바꿈으로 잇는다(0 ~ 4줄). 확인할 점에서 만든 준비된 질문만(2026-12-15)';
COMMENT ON COLUMN experienced_question.evaluation_guide IS '평가 가이드. 답을 볼 기준을 줄바꿈으로 잇는다(0 ~ 4줄). 확인할 점에서 만든 준비된 질문만(2026-12-15)';
COMMENT ON COLUMN experienced_question.is_fallback IS '대체 질문인가';
COMMENT ON COLUMN experienced_question.is_deleted IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다';
COMMENT ON COLUMN experienced_question.created_by IS '등록아이디. 불러오기를 누른 관리자의 사번. 작업이 불러왔으면 SYSTEM';
COMMENT ON COLUMN experienced_question.created_at IS '등록일. 넣은 때';
COMMENT ON COLUMN experienced_question.updated_by IS '수정아이디. 마지막으로 고친 사람의 사번(작업이면 SYSTEM). 처음 넣을 때는 등록아이디와 같다';
COMMENT ON COLUMN experienced_question.updated_at IS '수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다';
-- ID: 'EQI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(question_sequence.NEXTVAL, 8, '0')
ALTER TABLE experienced_question ADD CONSTRAINT exp_question_question_set_id_foreign_key FOREIGN KEY (question_set_id) REFERENCES experienced_question_set(question_set_id);
ALTER TABLE experienced_question ADD CONSTRAINT exp_question_parent_question_id_foreign_key FOREIGN KEY (parent_question_id) REFERENCES experienced_question(question_id);
ALTER TABLE experienced_question ADD CONSTRAINT exp_question_copied_from_question_id_foreign_key FOREIGN KEY (copied_from_question_id) REFERENCES experienced_question(question_id);
ALTER TABLE experienced_question ADD CONSTRAINT exp_question_generated_question_set_id_foreign_key FOREIGN KEY (generated_question_set_id) REFERENCES experienced_question_set(question_set_id);
ALTER TABLE experienced_question ADD CONSTRAINT exp_question_question_type_id_foreign_key FOREIGN KEY (question_type_id) REFERENCES question_type(question_type_id);
ALTER TABLE experienced_question ADD CONSTRAINT exp_question_check_point_id_foreign_key FOREIGN KEY (check_point_id) REFERENCES experienced_check_point(check_point_id);
ALTER TABLE experienced_question ADD CONSTRAINT exp_question_default_question_id_foreign_key FOREIGN KEY (default_question_id) REFERENCES experienced_question(question_id);
CREATE UNIQUE INDEX exp_question_order_unique ON experienced_question (question_set_id, NVL(parent_question_id, '-'), sequence_number);
CREATE INDEX exp_question_parent_question_id_index ON experienced_question (parent_question_id);
CREATE INDEX exp_question_copied_from_question_id_index ON experienced_question (copied_from_question_id);
CREATE INDEX exp_question_generated_question_set_id_index ON experienced_question (generated_question_set_id);
CREATE INDEX exp_question_question_type_id_index ON experienced_question (question_type_id);
CREATE INDEX exp_question_check_point_id_index ON experienced_question (check_point_id);
CREATE INDEX exp_question_default_question_id_index ON experienced_question (default_question_id);

-- 경력 면접 방
CREATE TABLE experienced_interview_session (
  interview_session_id             VARCHAR2(20 CHAR) NOT NULL,
  interview_id                     VARCHAR2(20 CHAR) NOT NULL,
  session_status                   VARCHAR2(20 CHAR) NOT NULL,
  main_interviewer_employee_number VARCHAR2(30 CHAR),
  speech_recognition_model_name    VARCHAR2(100 CHAR),
  started_at                       TIMESTAMP,
  started_by                       VARCHAR2(30 CHAR),
  ended_at                         TIMESTAMP,
  ended_by                         VARCHAR2(30 CHAR),
  is_deleted                       VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  created_by                       VARCHAR2(30 CHAR) NOT NULL,
  created_at                       TIMESTAMP NOT NULL,
  updated_by                       VARCHAR2(30 CHAR) NOT NULL,
  updated_at                       TIMESTAMP NOT NULL,
  CONSTRAINT exp_interview_session_primary_key PRIMARY KEY (interview_session_id),
  CONSTRAINT exp_interview_session_check_1 CHECK (is_deleted IN ('Y', 'N')),
  CONSTRAINT exp_interview_session_check_2 CHECK (REGEXP_LIKE(interview_session_id, '^ERM[0-9]{16}$')),
  CONSTRAINT exp_interview_session_check_3 CHECK (session_status IN ('CREATED', 'LIVE', 'ENDED')),
  CONSTRAINT exp_interview_session_check_4 CHECK (started_at IS NOT NULL OR session_status = 'CREATED'),
  CONSTRAINT exp_interview_session_check_5 CHECK (ended_at IS NOT NULL OR session_status <> 'ENDED')
);
COMMENT ON TABLE experienced_interview_session IS '경력 면접 방';
COMMENT ON COLUMN experienced_interview_session.interview_session_id IS '면접 방 ID. ERM + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리. 예 ERM2026120500000001. 시퀀스 experienced_sequence';
COMMENT ON COLUMN experienced_interview_session.interview_id IS '어느 면접의 방인가 → experienced_interview_schedule.interview_id(1 : 0..1)';
COMMENT ON COLUMN experienced_interview_session.session_status IS '상태 CREATED(열었지만 시작 전) · LIVE(진행 중) · ENDED(끝남)';
COMMENT ON COLUMN experienced_interview_session.main_interviewer_employee_number IS '마이크를 맡은 면접위원(메인 면접위원)의 사번. 면접 AI를 쓰지 않거나 정하기 전이면 NULL';
COMMENT ON COLUMN experienced_interview_session.speech_recognition_model_name IS '받아 적기에 쓴 음성 인식 모델 이름';
COMMENT ON COLUMN experienced_interview_session.started_at IS '시작한 때';
COMMENT ON COLUMN experienced_interview_session.started_by IS '시작을 누른 면접위원의 사번';
COMMENT ON COLUMN experienced_interview_session.ended_at IS '끝낸 때';
COMMENT ON COLUMN experienced_interview_session.ended_by IS '끝내기를 누른 면접위원의 사번';
COMMENT ON COLUMN experienced_interview_session.is_deleted IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다';
COMMENT ON COLUMN experienced_interview_session.created_by IS '등록아이디. 불러오기를 누른 관리자의 사번. 작업이 불러왔으면 SYSTEM';
COMMENT ON COLUMN experienced_interview_session.created_at IS '등록일. 넣은 때';
COMMENT ON COLUMN experienced_interview_session.updated_by IS '수정아이디. 마지막으로 고친 사람의 사번(작업이면 SYSTEM). 처음 넣을 때는 등록아이디와 같다';
COMMENT ON COLUMN experienced_interview_session.updated_at IS '수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다';
-- ID: 'ERM' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(experienced_sequence.NEXTVAL, 8, '0')
ALTER TABLE experienced_interview_session ADD CONSTRAINT exp_interview_session_interview_id_foreign_key FOREIGN KEY (interview_id) REFERENCES experienced_interview_schedule(interview_id);
CREATE UNIQUE INDEX exp_interview_session_schedule_unique ON experienced_interview_session (CASE WHEN is_deleted = 'N' THEN interview_id END);
CREATE INDEX exp_interview_session_interview_id_index ON experienced_interview_session (interview_id);

-- 경력 받아 적은 말
CREATE TABLE experienced_interview_utterance (
  utterance_id              VARCHAR2(20 CHAR) NOT NULL,
  interview_session_id      VARCHAR2(20 CHAR) NOT NULL,
  transcript_source         VARCHAR2(10 CHAR) DEFAULT 'LIVE' NOT NULL,
  sequence_number           NUMBER(10) NOT NULL,
  speaker                   VARCHAR2(20 CHAR) NOT NULL,
  speaker_method            VARCHAR2(20 CHAR),
  raw_text                  VARCHAR2(1000 CHAR) NOT NULL,
  refined_text              VARCHAR2(1000 CHAR),
  start_offset_milliseconds NUMBER(10),
  end_offset_milliseconds   NUMBER(10),
  question_id               VARCHAR2(20 CHAR),
  is_deleted                VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  created_by                VARCHAR2(30 CHAR) NOT NULL,
  created_at                TIMESTAMP NOT NULL,
  updated_by                VARCHAR2(30 CHAR) NOT NULL,
  updated_at                TIMESTAMP NOT NULL,
  CONSTRAINT exp_interview_utterance_primary_key PRIMARY KEY (utterance_id),
  CONSTRAINT exp_interview_utterance_check_1 CHECK (is_deleted IN ('Y', 'N')),
  CONSTRAINT exp_interview_utterance_check_2 CHECK (REGEXP_LIKE(utterance_id, '^EUT[0-9]{16}$')),
  CONSTRAINT exp_interview_utterance_check_3 CHECK (transcript_source IN ('LIVE', 'POST')),
  CONSTRAINT exp_interview_utterance_check_4 CHECK (speaker IN ('INTERVIEWER', 'CANDIDATE', 'UNKNOWN')),
  CONSTRAINT exp_interview_utterance_check_5 CHECK (speaker_method IS NULL OR speaker_method IN ('MANUAL', 'QUESTION_MATCH', 'RULE', 'LLM', 'CHANNEL'))
);
COMMENT ON TABLE experienced_interview_utterance IS '경력 받아 적은 말';
COMMENT ON COLUMN experienced_interview_utterance.utterance_id IS '받아 적은 말 ID. EUT + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리. 예 EUT2026120500000001. 시퀀스 experienced_sequence';
COMMENT ON COLUMN experienced_interview_utterance.interview_session_id IS '어느 방의 말인가 → experienced_interview_session.interview_session_id';
COMMENT ON COLUMN experienced_interview_utterance.transcript_source IS '어느 받아 적기의 결과인가. LIVE(면접 중 실시간) · POST(면접 뒤 전체 음성을 다시 받아 적음) (결정, 2026-12-05 사용자 "권장대로 하자")';
COMMENT ON COLUMN experienced_interview_utterance.sequence_number IS '방 · 출처 안의 순번(1부터)';
COMMENT ON COLUMN experienced_interview_utterance.speaker IS '말한 사람 INTERVIEWER(면접위원) · CANDIDATE(지원자) · UNKNOWN(미확인)';
COMMENT ON COLUMN experienced_interview_utterance.speaker_method IS '말한 사람을 어떻게 알아냈나 MANUAL · QUESTION_MATCH · RULE · LLM · CHANNEL';
COMMENT ON COLUMN experienced_interview_utterance.raw_text IS '받아 적은 그대로의 글. 1000자를 넘으면 받아 적는 쪽이 다음 토막으로 나눈다';
COMMENT ON COLUMN experienced_interview_utterance.refined_text IS '다듬은 글. 다듬기 전이면 NULL';
COMMENT ON COLUMN experienced_interview_utterance.start_offset_milliseconds IS '방을 시작한 때부터 말이 시작된 때까지(1/1000초)';
COMMENT ON COLUMN experienced_interview_utterance.end_offset_milliseconds IS '방을 시작한 때부터 말이 끝난 때까지(1/1000초)';
COMMENT ON COLUMN experienced_interview_utterance.question_id IS '어느 질문에 대한 말인가 → experienced_question.question_id. 모르면 NULL';
COMMENT ON COLUMN experienced_interview_utterance.is_deleted IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다';
COMMENT ON COLUMN experienced_interview_utterance.created_by IS '등록아이디. 불러오기를 누른 관리자의 사번. 작업이 불러왔으면 SYSTEM';
COMMENT ON COLUMN experienced_interview_utterance.created_at IS '등록일. 넣은 때';
COMMENT ON COLUMN experienced_interview_utterance.updated_by IS '수정아이디. 마지막으로 고친 사람의 사번(작업이면 SYSTEM). 처음 넣을 때는 등록아이디와 같다';
COMMENT ON COLUMN experienced_interview_utterance.updated_at IS '수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다';
-- ID: 'EUT' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(experienced_sequence.NEXTVAL, 8, '0')
ALTER TABLE experienced_interview_utterance ADD CONSTRAINT exp_interview_utterance_interview_session_id_foreign_key FOREIGN KEY (interview_session_id) REFERENCES experienced_interview_session(interview_session_id);
ALTER TABLE experienced_interview_utterance ADD CONSTRAINT exp_interview_utterance_question_id_foreign_key FOREIGN KEY (question_id) REFERENCES experienced_question(question_id);
CREATE UNIQUE INDEX exp_interview_utterance_order_unique ON experienced_interview_utterance (interview_session_id, transcript_source, sequence_number);
CREATE INDEX exp_interview_utterance_question_id_index ON experienced_interview_utterance (question_id);

-- 경력 실시간 꼬리 질문 추천
CREATE TABLE experienced_follow_up_recommendation (
  recommendation_id        VARCHAR2(20 CHAR) NOT NULL,
  interview_session_id     VARCHAR2(20 CHAR) NOT NULL,
  utterance_id             VARCHAR2(20 CHAR),
  question_id              VARCHAR2(20 CHAR),
  origin_kind              VARCHAR2(20 CHAR) NOT NULL,
  prepared_question_id     VARCHAR2(20 CHAR),
  recommendation_text      VARCHAR2(1000 CHAR) NOT NULL,
  rationale                VARCHAR2(500 CHAR),
  agent_recommendation_key VARCHAR2(50 CHAR),
  ai_model_name            VARCHAR2(100 CHAR),
  prompt_version           VARCHAR2(30 CHAR),
  is_deleted               VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  created_by               VARCHAR2(30 CHAR) NOT NULL,
  created_at               TIMESTAMP NOT NULL,
  updated_by               VARCHAR2(30 CHAR) NOT NULL,
  updated_at               TIMESTAMP NOT NULL,
  CONSTRAINT exp_follow_up_recommendation_primary_key PRIMARY KEY (recommendation_id),
  CONSTRAINT exp_follow_up_recommendation_check_1 CHECK (is_deleted IN ('Y', 'N')),
  CONSTRAINT exp_follow_up_recommendation_check_2 CHECK (REGEXP_LIKE(recommendation_id, '^EFR[0-9]{16}$')),
  CONSTRAINT exp_follow_up_recommendation_check_3 CHECK (origin_kind IN ('PREPARED', 'ANSWER')),
  CONSTRAINT exp_follow_up_recommendation_check_4 CHECK ((origin_kind = 'PREPARED' AND prepared_question_id IS NOT NULL) OR (origin_kind = 'ANSWER' AND prepared_question_id IS NULL))
);
COMMENT ON TABLE experienced_follow_up_recommendation IS '경력 실시간 꼬리 질문 추천';
COMMENT ON COLUMN experienced_follow_up_recommendation.recommendation_id IS '추천 ID. EFR + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리. 예 EFR2026120500000001. 시퀀스 experienced_sequence';
COMMENT ON COLUMN experienced_follow_up_recommendation.interview_session_id IS '어느 방의 추천인가 → experienced_interview_session.interview_session_id';
COMMENT ON COLUMN experienced_follow_up_recommendation.utterance_id IS '보고 만든 말 → experienced_interview_utterance.utterance_id';
COMMENT ON COLUMN experienced_follow_up_recommendation.question_id IS '이어 묻는 질문 → experienced_question.question_id. 모르면 NULL';
COMMENT ON COLUMN experienced_follow_up_recommendation.origin_kind IS '출처 PREPARED(예상 꼬리 질문을 추천) · ANSWER(답변에서 새로 만듦)';
COMMENT ON COLUMN experienced_follow_up_recommendation.prepared_question_id IS '추천한 예상 꼬리 질문 → experienced_question.question_id. PREPARED 일 때만';
COMMENT ON COLUMN experienced_follow_up_recommendation.recommendation_text IS '추천한 질문 글';
COMMENT ON COLUMN experienced_follow_up_recommendation.rationale IS '추천한 까닭';
COMMENT ON COLUMN experienced_follow_up_recommendation.agent_recommendation_key IS 'Agent가 실시간 이벤트에 붙인 추천 번호(예 f-3-1-0). 채택할 때 이 번호로 줄을 찾는다';
COMMENT ON COLUMN experienced_follow_up_recommendation.ai_model_name IS '추천을 만든 AI 모델 이름(Agent 가 저장 요청에 보낸 model. 12/14 설계 공통 규칙 B4, 2026-12-15)';
COMMENT ON COLUMN experienced_follow_up_recommendation.prompt_version IS '추천을 만든 지시문 판(서버 글자 follow-up-v1. 2026-12-15)';
COMMENT ON COLUMN experienced_follow_up_recommendation.is_deleted IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다';
COMMENT ON COLUMN experienced_follow_up_recommendation.created_by IS '등록아이디. 불러오기를 누른 관리자의 사번. 작업이 불러왔으면 SYSTEM';
COMMENT ON COLUMN experienced_follow_up_recommendation.created_at IS '등록일. 넣은 때';
COMMENT ON COLUMN experienced_follow_up_recommendation.updated_by IS '수정아이디. 마지막으로 고친 사람의 사번(작업이면 SYSTEM). 처음 넣을 때는 등록아이디와 같다';
COMMENT ON COLUMN experienced_follow_up_recommendation.updated_at IS '수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다';
-- ID: 'EFR' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(experienced_sequence.NEXTVAL, 8, '0')
ALTER TABLE experienced_follow_up_recommendation ADD CONSTRAINT exp_follow_up_recommendation_interview_session_id_foreign_key FOREIGN KEY (interview_session_id) REFERENCES experienced_interview_session(interview_session_id);
ALTER TABLE experienced_follow_up_recommendation ADD CONSTRAINT exp_follow_up_recommendation_utterance_id_foreign_key FOREIGN KEY (utterance_id) REFERENCES experienced_interview_utterance(utterance_id);
ALTER TABLE experienced_follow_up_recommendation ADD CONSTRAINT exp_follow_up_recommendation_question_id_foreign_key FOREIGN KEY (question_id) REFERENCES experienced_question(question_id);
ALTER TABLE experienced_follow_up_recommendation ADD CONSTRAINT exp_follow_up_recommendation_prepared_question_id_foreign_key FOREIGN KEY (prepared_question_id) REFERENCES experienced_question(question_id);
CREATE UNIQUE INDEX exp_follow_up_recommendation_agent_key_unique ON experienced_follow_up_recommendation (CASE WHEN agent_recommendation_key IS NOT NULL THEN interview_session_id END, agent_recommendation_key);
CREATE INDEX exp_follow_up_recommendation_interview_session_id_index ON experienced_follow_up_recommendation (interview_session_id);
CREATE INDEX exp_follow_up_recommendation_utterance_id_index ON experienced_follow_up_recommendation (utterance_id);
CREATE INDEX exp_follow_up_recommendation_question_id_index ON experienced_follow_up_recommendation (question_id);
CREATE INDEX exp_follow_up_recommendation_prepared_question_id_index ON experienced_follow_up_recommendation (prepared_question_id);

-- 경력 꼬리 질문 채택
CREATE TABLE experienced_follow_up_adoption (
  recommendation_id VARCHAR2(20 CHAR) NOT NULL,
  employee_number   VARCHAR2(30 CHAR) NOT NULL,
  adoption_method   VARCHAR2(20 CHAR) NOT NULL,
  is_deleted        VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  created_by        VARCHAR2(30 CHAR) NOT NULL,
  created_at        TIMESTAMP NOT NULL,
  updated_by        VARCHAR2(30 CHAR) NOT NULL,
  updated_at        TIMESTAMP NOT NULL,
  CONSTRAINT exp_follow_up_adoption_primary_key PRIMARY KEY (recommendation_id, employee_number),
  CONSTRAINT exp_follow_up_adoption_check_1 CHECK (is_deleted IN ('Y', 'N')),
  CONSTRAINT exp_follow_up_adoption_check_2 CHECK (adoption_method IN ('CLICK', 'SPOKEN'))
);
COMMENT ON TABLE experienced_follow_up_adoption IS '경력 꼬리 질문 채택';
COMMENT ON COLUMN experienced_follow_up_adoption.recommendation_id IS '어느 추천인가 → experienced_follow_up_recommendation.recommendation_id';
COMMENT ON COLUMN experienced_follow_up_adoption.employee_number IS '채택한 면접위원의 사번';
COMMENT ON COLUMN experienced_follow_up_adoption.adoption_method IS '채택 방법 CLICK(눌러서) · SPOKEN(말로 물어 저절로)';
COMMENT ON COLUMN experienced_follow_up_adoption.is_deleted IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다';
COMMENT ON COLUMN experienced_follow_up_adoption.created_by IS '등록아이디. 불러오기를 누른 관리자의 사번. 작업이 불러왔으면 SYSTEM';
COMMENT ON COLUMN experienced_follow_up_adoption.created_at IS '등록일. 넣은 때';
COMMENT ON COLUMN experienced_follow_up_adoption.updated_by IS '수정아이디. 마지막으로 고친 사람의 사번(작업이면 SYSTEM). 처음 넣을 때는 등록아이디와 같다';
COMMENT ON COLUMN experienced_follow_up_adoption.updated_at IS '수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다';
ALTER TABLE experienced_follow_up_adoption ADD CONSTRAINT exp_follow_up_adoption_recommendation_id_foreign_key FOREIGN KEY (recommendation_id) REFERENCES experienced_follow_up_recommendation(recommendation_id);
CREATE INDEX exp_follow_up_adoption_employee_number_index ON experienced_follow_up_adoption (employee_number);

-- 경력 물었음 표시
CREATE TABLE experienced_question_asked_mark (
  asked_mark_id            VARCHAR2(20 CHAR) NOT NULL,
  employee_number          VARCHAR2(30 CHAR) NOT NULL,
  question_id              VARCHAR2(20 CHAR),
  recommendation_id        VARCHAR2(20 CHAR),
  asked_at_sequence_number NUMBER(10),
  is_deleted               VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  created_by               VARCHAR2(30 CHAR) NOT NULL,
  created_at               TIMESTAMP NOT NULL,
  updated_by               VARCHAR2(30 CHAR) NOT NULL,
  updated_at               TIMESTAMP NOT NULL,
  CONSTRAINT exp_question_asked_mark_primary_key PRIMARY KEY (asked_mark_id),
  CONSTRAINT exp_question_asked_mark_check_1 CHECK (is_deleted IN ('Y', 'N')),
  CONSTRAINT exp_question_asked_mark_check_2 CHECK (REGEXP_LIKE(asked_mark_id, '^EAM[0-9]{16}$')),
  CONSTRAINT exp_question_asked_mark_check_3 CHECK ((question_id IS NOT NULL AND recommendation_id IS NULL) OR (question_id IS NULL AND recommendation_id IS NOT NULL))
);
COMMENT ON TABLE experienced_question_asked_mark IS '경력 물었음 표시';
COMMENT ON COLUMN experienced_question_asked_mark.asked_mark_id IS '물었음 표시 ID. EAM + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리. 예 EAM2026120500000001. 시퀀스 experienced_sequence';
COMMENT ON COLUMN experienced_question_asked_mark.employee_number IS '표시한 면접위원의 사번';
COMMENT ON COLUMN experienced_question_asked_mark.question_id IS '물은 준비된 질문 · 예상 꼬리 질문 → experienced_question.question_id';
COMMENT ON COLUMN experienced_question_asked_mark.recommendation_id IS '물은 꼬리 질문(답변에서 만든 것) → experienced_follow_up_recommendation.recommendation_id';
COMMENT ON COLUMN experienced_question_asked_mark.asked_at_sequence_number IS '표시한 때의 받아 적은 말 순번';
COMMENT ON COLUMN experienced_question_asked_mark.is_deleted IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다';
COMMENT ON COLUMN experienced_question_asked_mark.created_by IS '등록아이디. 불러오기를 누른 관리자의 사번. 작업이 불러왔으면 SYSTEM';
COMMENT ON COLUMN experienced_question_asked_mark.created_at IS '등록일. 넣은 때';
COMMENT ON COLUMN experienced_question_asked_mark.updated_by IS '수정아이디. 마지막으로 고친 사람의 사번(작업이면 SYSTEM). 처음 넣을 때는 등록아이디와 같다';
COMMENT ON COLUMN experienced_question_asked_mark.updated_at IS '수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다';
-- ID: 'EAM' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(experienced_sequence.NEXTVAL, 8, '0')
ALTER TABLE experienced_question_asked_mark ADD CONSTRAINT exp_question_asked_mark_question_id_foreign_key FOREIGN KEY (question_id) REFERENCES experienced_question(question_id);
ALTER TABLE experienced_question_asked_mark ADD CONSTRAINT exp_question_asked_mark_recommendation_id_foreign_key FOREIGN KEY (recommendation_id) REFERENCES experienced_follow_up_recommendation(recommendation_id);
CREATE UNIQUE INDEX exp_question_asked_mark_question_unique ON experienced_question_asked_mark (CASE WHEN question_id IS NOT NULL THEN employee_number END, question_id);
CREATE UNIQUE INDEX exp_question_asked_mark_recommendation_unique ON experienced_question_asked_mark (CASE WHEN recommendation_id IS NOT NULL THEN employee_number END, recommendation_id);
CREATE INDEX exp_question_asked_mark_question_id_index ON experienced_question_asked_mark (question_id);
CREATE INDEX exp_question_asked_mark_recommendation_id_index ON experienced_question_asked_mark (recommendation_id);
CREATE INDEX exp_question_asked_mark_employee_number_index ON experienced_question_asked_mark (employee_number);

-- 경력 면접위원 메모
CREATE TABLE experienced_interviewer_memo (
  interview_id    VARCHAR2(20 CHAR) NOT NULL,
  employee_number VARCHAR2(30 CHAR) NOT NULL,
  memo_text       CLOB,
  is_deleted      VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  created_by      VARCHAR2(30 CHAR) NOT NULL,
  created_at      TIMESTAMP NOT NULL,
  updated_by      VARCHAR2(30 CHAR) NOT NULL,
  updated_at      TIMESTAMP NOT NULL,
  CONSTRAINT exp_interviewer_memo_primary_key PRIMARY KEY (interview_id, employee_number),
  CONSTRAINT exp_interviewer_memo_check_1 CHECK (is_deleted IN ('Y', 'N'))
);
COMMENT ON TABLE experienced_interviewer_memo IS '경력 면접위원 메모';
COMMENT ON COLUMN experienced_interviewer_memo.interview_id IS '어느 면접의 메모인가 → experienced_interview_schedule.interview_id';
COMMENT ON COLUMN experienced_interviewer_memo.employee_number IS '쓴 면접위원의 사번. 그 면접의 면접위원만';
COMMENT ON COLUMN experienced_interviewer_memo.memo_text IS '메모. 다 지우면 NULL';
COMMENT ON COLUMN experienced_interviewer_memo.is_deleted IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다';
COMMENT ON COLUMN experienced_interviewer_memo.created_by IS '등록아이디. 불러오기를 누른 관리자의 사번. 작업이 불러왔으면 SYSTEM';
COMMENT ON COLUMN experienced_interviewer_memo.created_at IS '등록일. 넣은 때';
COMMENT ON COLUMN experienced_interviewer_memo.updated_by IS '수정아이디. 마지막으로 고친 사람의 사번(작업이면 SYSTEM). 처음 넣을 때는 등록아이디와 같다';
COMMENT ON COLUMN experienced_interviewer_memo.updated_at IS '수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다';
ALTER TABLE experienced_interviewer_memo ADD CONSTRAINT exp_interviewer_memo_interview_id_foreign_key FOREIGN KEY (interview_id) REFERENCES experienced_interview_schedule(interview_id);

-- 경력 면접 평가
CREATE TABLE experienced_interview_evaluation (
  interview_id           VARCHAR2(20 CHAR) NOT NULL,
  employee_number        VARCHAR2(30 CHAR) NOT NULL,
  report_item_id         VARCHAR2(20 CHAR) NOT NULL,
  report_item_name       VARCHAR2(100 CHAR) NOT NULL,
  report_item_sort_order NUMBER(10) NOT NULL,
  evaluation_text        VARCHAR2(1000 CHAR) NOT NULL,
  is_deleted             VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  created_by             VARCHAR2(30 CHAR) NOT NULL,
  created_at             TIMESTAMP NOT NULL,
  updated_by             VARCHAR2(30 CHAR) NOT NULL,
  updated_at             TIMESTAMP NOT NULL,
  CONSTRAINT exp_interview_evaluation_primary_key PRIMARY KEY (interview_id, employee_number, report_item_id),
  CONSTRAINT exp_interview_evaluation_check_1 CHECK (is_deleted IN ('Y', 'N'))
);
COMMENT ON TABLE experienced_interview_evaluation IS '경력 면접 평가';
COMMENT ON COLUMN experienced_interview_evaluation.interview_id IS '어느 면접의 평가인가 → experienced_interview_schedule.interview_id';
COMMENT ON COLUMN experienced_interview_evaluation.employee_number IS '적은 면접위원의 사번';
COMMENT ON COLUMN experienced_interview_evaluation.report_item_id IS '어느 리포트 항목의 평가인가 → report_item.report_item_id. 리포트 항목은 지움 표시만 하므로 비지 않는다';
COMMENT ON COLUMN experienced_interview_evaluation.report_item_name IS '처음 적은 때의 리포트 항목 이름(항목을 지워도 이 이름으로 보인다)';
COMMENT ON COLUMN experienced_interview_evaluation.report_item_sort_order IS '처음 적은 때의 리포트 항목 순서';
COMMENT ON COLUMN experienced_interview_evaluation.evaluation_text IS '평가 글(1,000자까지)';
COMMENT ON COLUMN experienced_interview_evaluation.is_deleted IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다';
COMMENT ON COLUMN experienced_interview_evaluation.created_by IS '등록아이디. 불러오기를 누른 관리자의 사번. 작업이 불러왔으면 SYSTEM';
COMMENT ON COLUMN experienced_interview_evaluation.created_at IS '등록일. 넣은 때';
COMMENT ON COLUMN experienced_interview_evaluation.updated_by IS '수정아이디. 마지막으로 고친 사람의 사번(작업이면 SYSTEM). 처음 넣을 때는 등록아이디와 같다';
COMMENT ON COLUMN experienced_interview_evaluation.updated_at IS '수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다';
ALTER TABLE experienced_interview_evaluation ADD CONSTRAINT exp_interview_evaluation_interview_id_foreign_key FOREIGN KEY (interview_id) REFERENCES experienced_interview_schedule(interview_id);
ALTER TABLE experienced_interview_evaluation ADD CONSTRAINT exp_interview_evaluation_report_item_id_foreign_key FOREIGN KEY (report_item_id) REFERENCES report_item(report_item_id);
CREATE INDEX exp_interview_evaluation_report_item_id_index ON experienced_interview_evaluation (report_item_id);

-- 경력 AI 리포트
CREATE TABLE experienced_interview_report (
  interview_id              VARCHAR2(20 CHAR) NOT NULL,
  report_status             VARCHAR2(20 CHAR) NOT NULL,
  content                   CLOB,
  referenced_question_count NUMBER(5),
  ai_model_name             VARCHAR2(100 CHAR),
  prompt_version            VARCHAR2(30 CHAR),
  attempt_count             NUMBER(3) NOT NULL,
  last_attempted_at         TIMESTAMP,
  next_attempt_at           TIMESTAMP,
  failure_reason            VARCHAR2(1000 CHAR),
  skip_reason               VARCHAR2(30 CHAR),
  generated_at              TIMESTAMP,
  is_deleted                VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  created_by                VARCHAR2(30 CHAR) NOT NULL,
  created_at                TIMESTAMP NOT NULL,
  updated_by                VARCHAR2(30 CHAR) NOT NULL,
  updated_at                TIMESTAMP NOT NULL,
  CONSTRAINT exp_interview_report_primary_key PRIMARY KEY (interview_id),
  CONSTRAINT exp_interview_report_check_1 CHECK (is_deleted IN ('Y', 'N')),
  CONSTRAINT exp_interview_report_check_2 CHECK (report_status IN ('PENDING', 'RUNNING', 'RETRY', 'SUCCEEDED', 'FAILED', 'SKIPPED')),
  CONSTRAINT exp_interview_report_check_3 CHECK (attempt_count >= 0),
  CONSTRAINT exp_interview_report_check_4 CHECK ((report_status = 'RETRY' AND next_attempt_at IS NOT NULL) OR (report_status <> 'RETRY' AND next_attempt_at IS NULL)),
  CONSTRAINT exp_interview_report_check_5 CHECK ((report_status = 'SKIPPED' AND skip_reason IN ('NO_AGENT', 'AGENT_OFF', 'LIVE_OFF')) OR (report_status <> 'SKIPPED' AND skip_reason IS NULL))
);
COMMENT ON TABLE experienced_interview_report IS '경력 AI 리포트';
COMMENT ON COLUMN experienced_interview_report.interview_id IS '기본 키. 어느 면접의 리포트인가 → experienced_interview_schedule.interview_id(1 : 0..1)';
COMMENT ON COLUMN experienced_interview_report.report_status IS '상태 PENDING(대기) · RUNNING(하는 중) · RETRY(다시 시도 기다림) · SUCCEEDED(됨) · FAILED(실패) · SKIPPED(하지 않음)';
COMMENT ON COLUMN experienced_interview_report.content IS '리포트 전체(JSON 하나. 한 줄 제목 · 전체 의견 · 리포트 항목마다 잘 드러남 · 미흡 · 확인 안 됨 · 인용). 만들기 전이면 NULL';
COMMENT ON COLUMN experienced_interview_report.referenced_question_count IS '참고한 질문 수';
COMMENT ON COLUMN experienced_interview_report.ai_model_name IS '만들 때 쓴 AI 모델 이름';
COMMENT ON COLUMN experienced_interview_report.prompt_version IS '만들 때 쓴 지시문 판(서버 글자 interview-report-v1. 12/14 설계 공통 규칙 B4, 2026-12-15)';
COMMENT ON COLUMN experienced_interview_report.attempt_count IS '시도한 횟수. 처음 0';
COMMENT ON COLUMN experienced_interview_report.last_attempted_at IS '마지막으로 시도를 시작한 때. 시작하기 전(PENDING)이면 NULL. 하는 중인 채로 오래 멈춘 작업을 찾는 데 쓴다(2절 11번)';
COMMENT ON COLUMN experienced_interview_report.next_attempt_at IS '다음에 다시 시도할 때. RETRY 일 때만';
COMMENT ON COLUMN experienced_interview_report.failure_reason IS '마지막 실패 까닭';
COMMENT ON COLUMN experienced_interview_report.skip_reason IS '만들지 않은 까닭 NO_AGENT(맞는 에이전트 없음) · AGENT_OFF(사용 여부 N) · LIVE_OFF(면접 AI 사용 여부 N). SKIPPED 일 때만';
COMMENT ON COLUMN experienced_interview_report.generated_at IS '다 만든 때';
COMMENT ON COLUMN experienced_interview_report.is_deleted IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다';
COMMENT ON COLUMN experienced_interview_report.created_by IS '등록아이디. 불러오기를 누른 관리자의 사번. 작업이 불러왔으면 SYSTEM';
COMMENT ON COLUMN experienced_interview_report.created_at IS '등록일. 넣은 때';
COMMENT ON COLUMN experienced_interview_report.updated_by IS '수정아이디. 마지막으로 고친 사람의 사번(작업이면 SYSTEM). 처음 넣을 때는 등록아이디와 같다';
COMMENT ON COLUMN experienced_interview_report.updated_at IS '수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다';
ALTER TABLE experienced_interview_report ADD CONSTRAINT exp_interview_report_interview_id_foreign_key FOREIGN KEY (interview_id) REFERENCES experienced_interview_schedule(interview_id);
CREATE INDEX exp_interview_report_report_status_next_attempt_at_index ON experienced_interview_report (report_status, next_attempt_at);

-- 경력 메일 발송
CREATE TABLE experienced_mail_delivery (
  interview_id      VARCHAR2(20 CHAR) NOT NULL,
  employee_number   VARCHAR2(30 CHAR) NOT NULL,
  delivery_status   VARCHAR2(20 CHAR) NOT NULL,
  recipient_email   VARCHAR2(200 CHAR),
  attempt_count     NUMBER(3) NOT NULL,
  last_attempted_at TIMESTAMP,
  next_attempt_at   TIMESTAMP,
  failure_reason    VARCHAR2(1000 CHAR),
  sent_at           TIMESTAMP,
  is_deleted        VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  created_by        VARCHAR2(30 CHAR) NOT NULL,
  created_at        TIMESTAMP NOT NULL,
  updated_by        VARCHAR2(30 CHAR) NOT NULL,
  updated_at        TIMESTAMP NOT NULL,
  CONSTRAINT exp_mail_delivery_primary_key PRIMARY KEY (interview_id, employee_number),
  CONSTRAINT exp_mail_delivery_check_1 CHECK (is_deleted IN ('Y', 'N')),
  CONSTRAINT exp_mail_delivery_check_2 CHECK (delivery_status IN ('PENDING', 'RUNNING', 'RETRY', 'SUCCEEDED', 'FAILED', 'SKIPPED')),
  CONSTRAINT exp_mail_delivery_check_3 CHECK (attempt_count >= 0),
  CONSTRAINT exp_mail_delivery_check_4 CHECK ((delivery_status = 'RETRY' AND next_attempt_at IS NOT NULL) OR (delivery_status <> 'RETRY' AND next_attempt_at IS NULL))
);
COMMENT ON TABLE experienced_mail_delivery IS '경력 메일 발송';
COMMENT ON COLUMN experienced_mail_delivery.interview_id IS '어느 리포트의 메일인가 → experienced_interview_report.interview_id';
COMMENT ON COLUMN experienced_mail_delivery.employee_number IS '받는 면접위원의 사번';
COMMENT ON COLUMN experienced_mail_delivery.delivery_status IS '상태(AI 리포트와 같은 여섯 값)';
COMMENT ON COLUMN experienced_mail_delivery.recipient_email IS '보낸 주소. 보낼 때 사용자 표에서 읽어 남긴다';
COMMENT ON COLUMN experienced_mail_delivery.attempt_count IS '시도한 횟수. 처음 0';
COMMENT ON COLUMN experienced_mail_delivery.last_attempted_at IS '마지막으로 시도를 시작한 때. 시작하기 전(PENDING)이면 NULL. 하는 중인 채로 오래 멈춘 작업을 찾는 데 쓴다(2절 11번)';
COMMENT ON COLUMN experienced_mail_delivery.next_attempt_at IS '다음에 다시 시도할 때. RETRY 일 때만';
COMMENT ON COLUMN experienced_mail_delivery.failure_reason IS '마지막 실패 까닭(예: 받는 사람의 메일 주소를 찾을 수 없습니다)';
COMMENT ON COLUMN experienced_mail_delivery.sent_at IS '보낸 때';
COMMENT ON COLUMN experienced_mail_delivery.is_deleted IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다';
COMMENT ON COLUMN experienced_mail_delivery.created_by IS '등록아이디. 불러오기를 누른 관리자의 사번. 작업이 불러왔으면 SYSTEM';
COMMENT ON COLUMN experienced_mail_delivery.created_at IS '등록일. 넣은 때';
COMMENT ON COLUMN experienced_mail_delivery.updated_by IS '수정아이디. 마지막으로 고친 사람의 사번(작업이면 SYSTEM). 처음 넣을 때는 등록아이디와 같다';
COMMENT ON COLUMN experienced_mail_delivery.updated_at IS '수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다';
ALTER TABLE experienced_mail_delivery ADD CONSTRAINT exp_mail_delivery_interview_id_foreign_key FOREIGN KEY (interview_id) REFERENCES experienced_interview_report(interview_id);
CREATE INDEX exp_mail_delivery_delivery_status_next_attempt_at_index ON experienced_mail_delivery (delivery_status, next_attempt_at);
CREATE INDEX exp_mail_delivery_employee_number_index ON experienced_mail_delivery (employee_number);
