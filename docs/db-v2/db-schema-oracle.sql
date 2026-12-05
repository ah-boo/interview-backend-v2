-- DSInterview DB 생성 스크립트 (Oracle 19c)
-- 이 파일은 손으로 고치지 않는다. docs/20261201/db-design.md 를 고친 뒤 node tools/db/build-oracle-ddl.js 로 다시 만든다.
-- 표 53개. 번호 칸(id)이 있는 표는 표마다 시퀀스(표_sequence)로 번호를 매긴다. 사내 유저 · 부서 표로는 외래 키를 걸지 않는다.

-- permission: 권한
CREATE SEQUENCE permission_sequence START WITH 1 INCREMENT BY 50;
CREATE TABLE permission (
  id                           NUMBER(19) DEFAULT permission_sequence.NEXTVAL NOT NULL,
  permission_code              VARCHAR2(30 CHAR) NOT NULL,
  permission_name              VARCHAR2(100 CHAR) NOT NULL,
  description                  VARCHAR2(1000 CHAR),
  sort_order                   NUMBER(10) NOT NULL,
  is_enabled                   VARCHAR2(1 CHAR) NOT NULL,
  created_at                   TIMESTAMP NOT NULL,
  created_by                   VARCHAR2(30 CHAR),
  updated_at                   TIMESTAMP,
  updated_by                   VARCHAR2(30 CHAR),
  CONSTRAINT permission_primary_key PRIMARY KEY (id),
  CONSTRAINT permission_permission_code_unique UNIQUE (permission_code),
  CONSTRAINT permission_is_enabled_check CHECK (is_enabled IN ('Y', 'N'))
);
COMMENT ON TABLE permission IS '권한';
COMMENT ON COLUMN permission.id IS '기본 키. 표의 시퀀스(표_sequence)로 매긴다';
COMMENT ON COLUMN permission.permission_code IS '권한 코드. 겹치지 않는다. 프로그램은 이 값으로 권한을 판단한다';
COMMENT ON COLUMN permission.permission_name IS '화면에 보이는 이름';
COMMENT ON COLUMN permission.description IS '이 권한으로 할 수 있는 일';
COMMENT ON COLUMN permission.sort_order IS '화면에 보이는 순서';
COMMENT ON COLUMN permission.is_enabled IS '사용 여부. Y = 사용, N = 사용 안 함';
COMMENT ON COLUMN permission.created_at IS '등록일. 만든 때';
COMMENT ON COLUMN permission.created_by IS '등록자. 만든 사람의 사번. 설치할 때 넣은 줄은 NULL';
COMMENT ON COLUMN permission.updated_at IS '마지막으로 고친 때';
COMMENT ON COLUMN permission.updated_by IS '마지막으로 고친 사람의 사번';

-- permission_assignment: 권한 연결
CREATE SEQUENCE permission_assignment_sequence START WITH 1 INCREMENT BY 50;
CREATE TABLE permission_assignment (
  id                           NUMBER(19) DEFAULT permission_assignment_sequence.NEXTVAL NOT NULL,
  permission_id                NUMBER(19) NOT NULL,
  employee_number              VARCHAR2(30 CHAR),
  department_code              VARCHAR2(30 CHAR),
  grant_source                 VARCHAR2(30 CHAR) NOT NULL,
  start_at                     TIMESTAMP NOT NULL,
  end_at                       TIMESTAMP,
  created_at                   TIMESTAMP NOT NULL,
  created_by                   VARCHAR2(30 CHAR),
  updated_at                   TIMESTAMP,
  updated_by                   VARCHAR2(30 CHAR),
  CONSTRAINT permission_assignment_primary_key PRIMARY KEY (id),
  CONSTRAINT permission_assignment_target_unique UNIQUE (permission_id, employee_number, department_code, grant_source),
  CONSTRAINT permission_assignment_one_target_check CHECK ((employee_number IS NOT NULL AND department_code IS NULL) OR (employee_number IS NULL AND department_code IS NOT NULL)),
  CONSTRAINT permission_assignment_department_manual_check CHECK (department_code IS NULL OR grant_source = 'MANUAL'),
  CONSTRAINT permission_assignment_grant_source_check CHECK (grant_source IN ('MANUAL', 'NEW_GRAD_SCHEDULE', 'EXPERIENCED_SCHEDULE')),
  CONSTRAINT permission_assignment_period_check CHECK (end_at IS NULL OR end_at > start_at)
);
CREATE INDEX permission_assignment_employee_number_index ON permission_assignment (employee_number);
CREATE INDEX permission_assignment_department_code_index ON permission_assignment (department_code);
COMMENT ON TABLE permission_assignment IS '권한 연결';
COMMENT ON COLUMN permission_assignment.id IS '기본 키. 표의 시퀀스(표_sequence)로 매긴다';
COMMENT ON COLUMN permission_assignment.permission_id IS '준 권한 → permission.id';
COMMENT ON COLUMN permission_assignment.employee_number IS '받은 사람의 사번 → 사내 유저 표. 개인에게 줄 때만 채운다 (임시: 키 칸 이름)';
COMMENT ON COLUMN permission_assignment.department_code IS '받은 부서의 코드 → 사내 부서 표. 부서에 줄 때만 채운다 (임시: 키 칸 이름)';
COMMENT ON COLUMN permission_assignment.grant_source IS '어디서 받았나(아래 값)';
COMMENT ON COLUMN permission_assignment.start_at IS '쓰기 시작하는 때';
COMMENT ON COLUMN permission_assignment.end_at IS '이때부터 못 쓴다(이 시각은 포함하지 않음). 만료일이 12/18이면 12/19 00:00:00. NULL = 기한 없음';
COMMENT ON COLUMN permission_assignment.created_at IS '등록일. 처음 준 때';
COMMENT ON COLUMN permission_assignment.created_by IS '등록자. 준 사람의 사번. 일정으로 받은 줄은 NULL';
COMMENT ON COLUMN permission_assignment.updated_at IS '마지막으로 고친 때(만료일을 다시 계산했을 때 등)';
COMMENT ON COLUMN permission_assignment.updated_by IS '마지막으로 고친 사람의 사번. 일정으로 고친 것은 NULL';

-- new_grad_recruitment: 채용 시즌
CREATE SEQUENCE new_grad_recruitment_sequence START WITH 1 INCREMENT BY 50;
CREATE TABLE new_grad_recruitment (
  id                           NUMBER(19) DEFAULT new_grad_recruitment_sequence.NEXTVAL NOT NULL,
  recruitment_name             VARCHAR2(60 CHAR) NOT NULL,
  recruitment_year             NUMBER(4) NOT NULL,
  recruitment_half             VARCHAR2(2 CHAR) NOT NULL,
  status                       VARCHAR2(20 CHAR) NOT NULL,
  closed_at                    TIMESTAMP,
  closed_by                    VARCHAR2(30 CHAR),
  is_deleted                   VARCHAR2(1 CHAR) NOT NULL,
  deleted_date                 VARCHAR2(8 CHAR),
  deleted_by                   VARCHAR2(30 CHAR),
  regeneration_scheduled_at    TIMESTAMP,
  regeneration_requested_at    TIMESTAMP,
  regeneration_requested_by    VARCHAR2(30 CHAR),
  created_at                   TIMESTAMP NOT NULL,
  created_by                   VARCHAR2(30 CHAR) NOT NULL,
  updated_at                   TIMESTAMP,
  updated_by                   VARCHAR2(30 CHAR),
  CONSTRAINT new_grad_recruitment_primary_key PRIMARY KEY (id),
  CONSTRAINT new_grad_recruitment_recruitment_year_check CHECK (recruitment_year BETWEEN 2000 AND 2100),
  CONSTRAINT new_grad_recruitment_recruitment_half_check CHECK (recruitment_half IN ('H1', 'H2')),
  CONSTRAINT new_grad_recruitment_status_check CHECK (status IN ('OPEN', 'CLOSED')),
  CONSTRAINT new_grad_recruitment_closed_check CHECK ((status = 'OPEN' AND closed_at IS NULL AND closed_by IS NULL) OR (status = 'CLOSED' AND closed_at IS NOT NULL)),
  CONSTRAINT new_grad_recruitment_is_deleted_check CHECK (is_deleted IN ('Y', 'N')),
  CONSTRAINT new_grad_recruitment_deleted_check CHECK ((is_deleted = 'N' AND deleted_date IS NULL AND deleted_by IS NULL) OR (is_deleted = 'Y' AND REGEXP_LIKE(deleted_date, '^[0-9]{8}$') AND deleted_by IS NOT NULL)),
  CONSTRAINT new_grad_recruitment_regeneration_schedule_check CHECK ((regeneration_scheduled_at IS NULL AND regeneration_requested_at IS NULL AND regeneration_requested_by IS NULL) OR (regeneration_scheduled_at IS NOT NULL AND regeneration_requested_at IS NOT NULL AND regeneration_requested_by IS NOT NULL))
);
CREATE INDEX new_grad_recruitment_status_closed_at_index ON new_grad_recruitment (status, closed_at);
CREATE UNIQUE INDEX new_grad_recruitment_recruitment_name_unique ON new_grad_recruitment (CASE WHEN is_deleted = 'N' THEN recruitment_name END);
COMMENT ON TABLE new_grad_recruitment IS '채용 시즌';
COMMENT ON COLUMN new_grad_recruitment.id IS '기본 키. 표의 시퀀스(표_sequence)로 매긴다. 신입 표들이 recruitment_id 로 가리킨다';
COMMENT ON COLUMN new_grad_recruitment.recruitment_name IS '채용 시즌 이름(예 "2026년 하반기 신입 채용"). 화면이 연도 · 반기로 이름을 제안하고 관리자가 고칠 수 있다. 지우지 않은 시즌끼리 겹치지 않는다';
COMMENT ON COLUMN new_grad_recruitment.recruitment_year IS '연도(2000 ~ 2100)';
COMMENT ON COLUMN new_grad_recruitment.recruitment_half IS '반기. H1(상반기) · H2(하반기)';
COMMENT ON COLUMN new_grad_recruitment.status IS '상태. OPEN(진행 중) · CLOSED(마감). 만들 때 OPEN';
COMMENT ON COLUMN new_grad_recruitment.closed_at IS '마감한 때. 자동 마감은 마지막 면접일의 다음 날 00:00, 관리자가 마감하면 누른 때. 진행 중이면 NULL';
COMMENT ON COLUMN new_grad_recruitment.closed_by IS '마감한 관리자의 사번. 자동 마감이면 NULL. 진행 중이면 NULL';
COMMENT ON COLUMN new_grad_recruitment.is_deleted IS '삭제 유무. Y = 지운 시즌, N = 지금 시즌. 만들 때 N 으로 넣는다';
COMMENT ON COLUMN new_grad_recruitment.deleted_date IS '삭제일. ''YYYYMMDD'' 여덟 자리(예 ''20261203''). 삭제 유무가 N 이면 NULL';
COMMENT ON COLUMN new_grad_recruitment.deleted_by IS '지운 관리자의 사번. 삭제 유무가 N 이면 NULL (임시)';
COMMENT ON COLUMN new_grad_recruitment.regeneration_scheduled_at IS '예약한 "확인 필요 모두 다시 만들기"를 시작할 때. 예약이 없으면 NULL(규칙 13)';
COMMENT ON COLUMN new_grad_recruitment.regeneration_requested_at IS '그 예약을 한 때';
COMMENT ON COLUMN new_grad_recruitment.regeneration_requested_by IS '그 예약을 한 관리자의 사번';
COMMENT ON COLUMN new_grad_recruitment.created_at IS '등록일. 만든 때';
COMMENT ON COLUMN new_grad_recruitment.created_by IS '등록자. 만든 관리자의 사번';
COMMENT ON COLUMN new_grad_recruitment.updated_at IS '마지막으로 고친 때. 아래 "고친 일시"의 일들';
COMMENT ON COLUMN new_grad_recruitment.updated_by IS '마지막으로 고친 관리자의 사번';

-- new_grad_applicant_upload: 신입 지원자 파일을 올린 기록
CREATE SEQUENCE new_grad_applicant_upload_sequence START WITH 1 INCREMENT BY 50;
CREATE TABLE new_grad_applicant_upload (
  id                           NUMBER(19) DEFAULT new_grad_applicant_upload_sequence.NEXTVAL NOT NULL,
  recruitment_id               NUMBER(19) NOT NULL,
  information_kind             VARCHAR2(30 CHAR) NOT NULL,
  file_name                    VARCHAR2(300 CHAR) NOT NULL,
  row_count                    NUMBER(10) NOT NULL,
  kept_applicant_count         NUMBER(10) NOT NULL,
  created_at                   TIMESTAMP NOT NULL,
  created_by                   VARCHAR2(30 CHAR) NOT NULL,
  CONSTRAINT new_grad_applicant_upload_primary_key PRIMARY KEY (id),
  CONSTRAINT new_grad_applicant_upload_information_kind_check CHECK (information_kind IN ('APPLICANT', 'EDUCATION', 'COURSE', 'CERTIFICATE', 'AWARD', 'ACTIVITY', 'CAREER', 'ESSAY'))
);
CREATE INDEX new_grad_applicant_upload_recruitment_information_kind_index ON new_grad_applicant_upload (recruitment_id, information_kind, created_at);
COMMENT ON TABLE new_grad_applicant_upload IS '신입 지원자 파일을 올린 기록';
COMMENT ON COLUMN new_grad_applicant_upload.id IS '기본 키. 표의 시퀀스(표_sequence)로 매긴다';
COMMENT ON COLUMN new_grad_applicant_upload.recruitment_id IS '어느 채용 시즌에 올렸나 → new_grad_recruitment.id(2026-12-03)';
COMMENT ON COLUMN new_grad_applicant_upload.information_kind IS '어느 정보의 파일인가(아래 값)';
COMMENT ON COLUMN new_grad_applicant_upload.file_name IS '올린 파일 이름';
COMMENT ON COLUMN new_grad_applicant_upload.row_count IS '파일에서 읽은 줄 수';
COMMENT ON COLUMN new_grad_applicant_upload.kept_applicant_count IS '면접일이 지나 앞의 줄을 그대로 둔 지원자 수';
COMMENT ON COLUMN new_grad_applicant_upload.created_at IS '등록일. 올린 때';
COMMENT ON COLUMN new_grad_applicant_upload.created_by IS '등록자. 올린 사람의 사번';

-- new_grad_applicant: 신입 기본사항
CREATE TABLE new_grad_applicant (
  recruitment_id               NUMBER(19) NOT NULL,
  upload_id                    NUMBER(19) NOT NULL,
  applicant_number             VARCHAR2(20 CHAR) NOT NULL,
  name                         VARCHAR2(50 CHAR) NOT NULL,
  applicant_type               VARCHAR2(20 CHAR) NOT NULL,
  apply_division               VARCHAR2(50 CHAR),
  job_group                    VARCHAR2(50 CHAR),
  job_category                 VARCHAR2(50 CHAR),
  major_field                  VARCHAR2(50 CHAR),
  hobby_and_skill              VARCHAR2(200 CHAR),
  respected_person             VARCHAR2(100 CHAR),
  respected_reason             CLOB,
  test_type                    VARCHAR2(50 CHAR),
  final_education              VARCHAR2(50 CHAR),
  apply_education              VARCHAR2(50 CHAR),
  main_activities              CLOB,
  created_at                   TIMESTAMP NOT NULL,
  created_by                   VARCHAR2(30 CHAR) NOT NULL,
  CONSTRAINT new_grad_applicant_primary_key PRIMARY KEY (recruitment_id, applicant_number),
  CONSTRAINT new_grad_applicant_applicant_type_check CHECK (applicant_type IN ('OPEN', 'INTERN', 'SCHOLARSHIP'))
);
COMMENT ON TABLE new_grad_applicant IS '신입 기본사항';
COMMENT ON COLUMN new_grad_applicant.recruitment_id IS '채용 시즌 → new_grad_recruitment.id';
COMMENT ON COLUMN new_grad_applicant.upload_id IS '넣은 올리기';
COMMENT ON COLUMN new_grad_applicant.applicant_number IS '접수번호. 채용 시즌과 함께 기본 키';
COMMENT ON COLUMN new_grad_applicant.name IS '이름';
COMMENT ON COLUMN new_grad_applicant.applicant_type IS '유형 코드 OPEN(공채) · INTERN(인턴) · SCHOLARSHIP(장학생)';
COMMENT ON COLUMN new_grad_applicant.apply_division IS '지원부문';
COMMENT ON COLUMN new_grad_applicant.job_group IS '그룹직군';
COMMENT ON COLUMN new_grad_applicant.job_category IS '지원직군';
COMMENT ON COLUMN new_grad_applicant.major_field IS '전공계열';
COMMENT ON COLUMN new_grad_applicant.hobby_and_skill IS '취미및특기';
COMMENT ON COLUMN new_grad_applicant.respected_person IS '존경인물';
COMMENT ON COLUMN new_grad_applicant.respected_reason IS '존경이유';
COMMENT ON COLUMN new_grad_applicant.test_type IS '검사유형';
COMMENT ON COLUMN new_grad_applicant.final_education IS '최종학력';
COMMENT ON COLUMN new_grad_applicant.apply_education IS '지원학력';
COMMENT ON COLUMN new_grad_applicant.main_activities IS '주요활동사항';
COMMENT ON COLUMN new_grad_applicant.created_at IS '등록일. 그 줄을 넣은 때(올린 때)';
COMMENT ON COLUMN new_grad_applicant.created_by IS '등록자. 그 줄을 넣은 사람(올린 관리자)의 사번';

-- new_grad_applicant_education: 신입 학력사항
CREATE TABLE new_grad_applicant_education (
  recruitment_id               NUMBER(19) NOT NULL,
  upload_id                    NUMBER(19) NOT NULL,
  applicant_number             VARCHAR2(20 CHAR) NOT NULL,
  sequence_number              NUMBER(10) NOT NULL,
  education_level              VARCHAR2(30 CHAR),
  admission_year_month         VARCHAR2(7 CHAR),
  graduation_year_month        VARCHAR2(7 CHAR),
  graduation_status            VARCHAR2(20 CHAR),
  school_name                  VARCHAR2(100 CHAR),
  is_apply_education           VARCHAR2(1 CHAR),
  major_field                  VARCHAR2(50 CHAR),
  major_name                   VARCHAR2(100 CHAR),
  college_name                 VARCHAR2(100 CHAR),
  grade_point_maximum          NUMBER(3,2),
  grade_point_earned           NUMBER(3,2),
  grade_point_converted        NUMBER(5,2),
  academic_note                CLOB,
  graduate_detail_major        VARCHAR2(100 CHAR),
  graduate_thesis_title        VARCHAR2(300 CHAR),
  advisor                      VARCHAR2(50 CHAR),
  created_at                   TIMESTAMP NOT NULL,
  created_by                   VARCHAR2(30 CHAR) NOT NULL,
  CONSTRAINT new_grad_applicant_education_primary_key PRIMARY KEY (recruitment_id, applicant_number, sequence_number),
  CONSTRAINT new_grad_applicant_education_is_apply_education_check CHECK (is_apply_education IS NULL OR is_apply_education IN ('Y', 'N'))
);
COMMENT ON TABLE new_grad_applicant_education IS '신입 학력사항';
COMMENT ON COLUMN new_grad_applicant_education.recruitment_id IS '채용 시즌 → new_grad_recruitment.id';
COMMENT ON COLUMN new_grad_applicant_education.upload_id IS '넣은 올리기';
COMMENT ON COLUMN new_grad_applicant_education.applicant_number IS '접수번호';
COMMENT ON COLUMN new_grad_applicant_education.sequence_number IS '순서';
COMMENT ON COLUMN new_grad_applicant_education.education_level IS '학력';
COMMENT ON COLUMN new_grad_applicant_education.admission_year_month IS '입학년월';
COMMENT ON COLUMN new_grad_applicant_education.graduation_year_month IS '졸업년월';
COMMENT ON COLUMN new_grad_applicant_education.graduation_status IS '졸업여부(졸업 · 졸업예정 · 재학 · 중퇴)';
COMMENT ON COLUMN new_grad_applicant_education.school_name IS '학교명';
COMMENT ON COLUMN new_grad_applicant_education.is_apply_education IS '지원학력여부 Y · N';
COMMENT ON COLUMN new_grad_applicant_education.major_field IS '전공계열';
COMMENT ON COLUMN new_grad_applicant_education.major_name IS '전공명';
COMMENT ON COLUMN new_grad_applicant_education.college_name IS '단과대학';
COMMENT ON COLUMN new_grad_applicant_education.grade_point_maximum IS '만점학점';
COMMENT ON COLUMN new_grad_applicant_education.grade_point_earned IS '취득학점';
COMMENT ON COLUMN new_grad_applicant_education.grade_point_converted IS '환산학점';
COMMENT ON COLUMN new_grad_applicant_education.academic_note IS '학업과정중특이사항';
COMMENT ON COLUMN new_grad_applicant_education.graduate_detail_major IS '석사이상세부전공';
COMMENT ON COLUMN new_grad_applicant_education.graduate_thesis_title IS '석사이상논문명';
COMMENT ON COLUMN new_grad_applicant_education.advisor IS '지도교수';
COMMENT ON COLUMN new_grad_applicant_education.created_at IS '등록일. 그 줄을 넣은 때(올린 때)';
COMMENT ON COLUMN new_grad_applicant_education.created_by IS '등록자. 그 줄을 넣은 사람(올린 관리자)의 사번';

-- new_grad_applicant_course: 신입 입력과목(수강과목)
CREATE TABLE new_grad_applicant_course (
  recruitment_id               NUMBER(19) NOT NULL,
  upload_id                    NUMBER(19) NOT NULL,
  applicant_number             VARCHAR2(20 CHAR) NOT NULL,
  sequence_number              NUMBER(10) NOT NULL,
  grade_year                   NUMBER(2),
  course_year                  NUMBER(4),
  semester                     VARCHAR2(10 CHAR),
  course_type                  VARCHAR2(20 CHAR),
  course_name                  VARCHAR2(100 CHAR),
  credit                       NUMBER(3,1),
  grade                        VARCHAR2(5 CHAR),
  remark                       VARCHAR2(200 CHAR),
  school_name                  VARCHAR2(100 CHAR),
  major_field                  VARCHAR2(50 CHAR),
  major_name                   VARCHAR2(100 CHAR),
  created_at                   TIMESTAMP NOT NULL,
  created_by                   VARCHAR2(30 CHAR) NOT NULL,
  CONSTRAINT new_grad_applicant_course_primary_key PRIMARY KEY (recruitment_id, applicant_number, sequence_number)
);
COMMENT ON TABLE new_grad_applicant_course IS '신입 입력과목(수강과목)';
COMMENT ON COLUMN new_grad_applicant_course.recruitment_id IS '채용 시즌 → new_grad_recruitment.id';
COMMENT ON COLUMN new_grad_applicant_course.upload_id IS '넣은 올리기';
COMMENT ON COLUMN new_grad_applicant_course.applicant_number IS '접수번호';
COMMENT ON COLUMN new_grad_applicant_course.sequence_number IS '순번. 받은 구조에 없어 올린 파일의 줄 순서대로 1부터 매긴다';
COMMENT ON COLUMN new_grad_applicant_course.grade_year IS '학년';
COMMENT ON COLUMN new_grad_applicant_course.course_year IS '수강년도';
COMMENT ON COLUMN new_grad_applicant_course.semester IS '학기';
COMMENT ON COLUMN new_grad_applicant_course.course_type IS '구분(전공필수 · 전공선택 등)';
COMMENT ON COLUMN new_grad_applicant_course.course_name IS '전공과목명';
COMMENT ON COLUMN new_grad_applicant_course.credit IS '이수학점(예 3)';
COMMENT ON COLUMN new_grad_applicant_course.grade IS '성적(예 A+)';
COMMENT ON COLUMN new_grad_applicant_course.remark IS '비고';
COMMENT ON COLUMN new_grad_applicant_course.school_name IS '학교';
COMMENT ON COLUMN new_grad_applicant_course.major_field IS '전공계열';
COMMENT ON COLUMN new_grad_applicant_course.major_name IS '전공';
COMMENT ON COLUMN new_grad_applicant_course.created_at IS '등록일. 그 줄을 넣은 때(올린 때)';
COMMENT ON COLUMN new_grad_applicant_course.created_by IS '등록자. 그 줄을 넣은 사람(올린 관리자)의 사번';

-- new_grad_applicant_certificate: 신입 어학및자격사항
CREATE TABLE new_grad_applicant_certificate (
  recruitment_id               NUMBER(19) NOT NULL,
  upload_id                    NUMBER(19) NOT NULL,
  applicant_number             VARCHAR2(20 CHAR) NOT NULL,
  sequence_number              NUMBER(10) NOT NULL,
  category                     VARCHAR2(20 CHAR),
  certificate_name             VARCHAR2(100 CHAR),
  certificate_grade            VARCHAR2(30 CHAR),
  score                        NUMBER(6,1),
  maximum_score                NUMBER(6,1),
  acquired_at                  TIMESTAMP,
  certificate_number           VARCHAR2(50 CHAR),
  test_location                VARCHAR2(100 CHAR),
  created_at                   TIMESTAMP NOT NULL,
  created_by                   VARCHAR2(30 CHAR) NOT NULL,
  CONSTRAINT new_grad_applicant_certificate_primary_key PRIMARY KEY (recruitment_id, applicant_number, sequence_number)
);
COMMENT ON TABLE new_grad_applicant_certificate IS '신입 어학및자격사항';
COMMENT ON COLUMN new_grad_applicant_certificate.recruitment_id IS '채용 시즌 → new_grad_recruitment.id';
COMMENT ON COLUMN new_grad_applicant_certificate.upload_id IS '넣은 올리기';
COMMENT ON COLUMN new_grad_applicant_certificate.applicant_number IS '접수번호';
COMMENT ON COLUMN new_grad_applicant_certificate.sequence_number IS '순번. 받은 구조에 없어 올린 파일의 줄 순서대로 1부터 매긴다';
COMMENT ON COLUMN new_grad_applicant_certificate.category IS '구분값(어학 · 자격증)';
COMMENT ON COLUMN new_grad_applicant_certificate.certificate_name IS '자격종류';
COMMENT ON COLUMN new_grad_applicant_certificate.certificate_grade IS '자격등급';
COMMENT ON COLUMN new_grad_applicant_certificate.score IS '자격취득점수';
COMMENT ON COLUMN new_grad_applicant_certificate.maximum_score IS '자격만점';
COMMENT ON COLUMN new_grad_applicant_certificate.acquired_at IS '취득일자';
COMMENT ON COLUMN new_grad_applicant_certificate.certificate_number IS '취득번호';
COMMENT ON COLUMN new_grad_applicant_certificate.test_location IS '응시장소';
COMMENT ON COLUMN new_grad_applicant_certificate.created_at IS '등록일. 그 줄을 넣은 때(올린 때)';
COMMENT ON COLUMN new_grad_applicant_certificate.created_by IS '등록자. 그 줄을 넣은 사람(올린 관리자)의 사번';

-- new_grad_applicant_award: 신입 수상경력
CREATE TABLE new_grad_applicant_award (
  recruitment_id               NUMBER(19) NOT NULL,
  upload_id                    NUMBER(19) NOT NULL,
  applicant_number             VARCHAR2(20 CHAR) NOT NULL,
  sequence_number              NUMBER(10) NOT NULL,
  award_type                   VARCHAR2(20 CHAR),
  award_year_month             VARCHAR2(7 CHAR),
  award_name                   VARCHAR2(200 CHAR),
  award_organization           VARCHAR2(100 CHAR),
  award_detail                 CLOB,
  created_at                   TIMESTAMP NOT NULL,
  created_by                   VARCHAR2(30 CHAR) NOT NULL,
  CONSTRAINT new_grad_applicant_award_primary_key PRIMARY KEY (recruitment_id, applicant_number, sequence_number)
);
COMMENT ON TABLE new_grad_applicant_award IS '신입 수상경력';
COMMENT ON COLUMN new_grad_applicant_award.recruitment_id IS '채용 시즌 → new_grad_recruitment.id';
COMMENT ON COLUMN new_grad_applicant_award.upload_id IS '넣은 올리기';
COMMENT ON COLUMN new_grad_applicant_award.applicant_number IS '접수번호';
COMMENT ON COLUMN new_grad_applicant_award.sequence_number IS '입력순서';
COMMENT ON COLUMN new_grad_applicant_award.award_type IS '구분(교내 · 교외)';
COMMENT ON COLUMN new_grad_applicant_award.award_year_month IS '수상년월';
COMMENT ON COLUMN new_grad_applicant_award.award_name IS '수상명';
COMMENT ON COLUMN new_grad_applicant_award.award_organization IS '수상단체';
COMMENT ON COLUMN new_grad_applicant_award.award_detail IS '수상상세설명';
COMMENT ON COLUMN new_grad_applicant_award.created_at IS '등록일. 그 줄을 넣은 때(올린 때)';
COMMENT ON COLUMN new_grad_applicant_award.created_by IS '등록자. 그 줄을 넣은 사람(올린 관리자)의 사번';

-- new_grad_applicant_activity: 신입 대내외활동
CREATE TABLE new_grad_applicant_activity (
  recruitment_id               NUMBER(19) NOT NULL,
  upload_id                    NUMBER(19) NOT NULL,
  applicant_number             VARCHAR2(20 CHAR) NOT NULL,
  sequence_number              NUMBER(10) NOT NULL,
  category                     VARCHAR2(20 CHAR),
  activity_type                VARCHAR2(30 CHAR),
  start_year_month             VARCHAR2(7 CHAR),
  end_year_month               VARCHAR2(7 CHAR),
  activity_name                VARCHAR2(200 CHAR),
  activity_detail              CLOB,
  created_at                   TIMESTAMP NOT NULL,
  created_by                   VARCHAR2(30 CHAR) NOT NULL,
  CONSTRAINT new_grad_applicant_activity_primary_key PRIMARY KEY (recruitment_id, applicant_number, sequence_number)
);
COMMENT ON TABLE new_grad_applicant_activity IS '신입 대내외활동';
COMMENT ON COLUMN new_grad_applicant_activity.recruitment_id IS '채용 시즌 → new_grad_recruitment.id';
COMMENT ON COLUMN new_grad_applicant_activity.upload_id IS '넣은 올리기';
COMMENT ON COLUMN new_grad_applicant_activity.applicant_number IS '접수번호';
COMMENT ON COLUMN new_grad_applicant_activity.sequence_number IS '입력순서';
COMMENT ON COLUMN new_grad_applicant_activity.category IS '구분(교내 · 교외)';
COMMENT ON COLUMN new_grad_applicant_activity.activity_type IS '활동구분(동아리 · 봉사 · 공모전 등)';
COMMENT ON COLUMN new_grad_applicant_activity.start_year_month IS '시작년월';
COMMENT ON COLUMN new_grad_applicant_activity.end_year_month IS '종료년월';
COMMENT ON COLUMN new_grad_applicant_activity.activity_name IS '활동명';
COMMENT ON COLUMN new_grad_applicant_activity.activity_detail IS '활동상세설명';
COMMENT ON COLUMN new_grad_applicant_activity.created_at IS '등록일. 그 줄을 넣은 때(올린 때)';
COMMENT ON COLUMN new_grad_applicant_activity.created_by IS '등록자. 그 줄을 넣은 사람(올린 관리자)의 사번';

-- new_grad_applicant_career: 신입 경력사항
CREATE TABLE new_grad_applicant_career (
  recruitment_id               NUMBER(19) NOT NULL,
  upload_id                    NUMBER(19) NOT NULL,
  applicant_number             VARCHAR2(20 CHAR) NOT NULL,
  sequence_number              NUMBER(10) NOT NULL,
  company_name                 VARCHAR2(100 CHAR),
  department                   VARCHAR2(100 CHAR),
  position                     VARCHAR2(50 CHAR),
  job_duty                     VARCHAR2(100 CHAR),
  location                     VARCHAR2(100 CHAR),
  is_intern                    VARCHAR2(1 CHAR),
  career_detail                CLOB,
  created_at                   TIMESTAMP NOT NULL,
  created_by                   VARCHAR2(30 CHAR) NOT NULL,
  CONSTRAINT new_grad_applicant_career_primary_key PRIMARY KEY (recruitment_id, applicant_number, sequence_number),
  CONSTRAINT new_grad_applicant_career_is_intern_check CHECK (is_intern IS NULL OR is_intern IN ('Y', 'N'))
);
COMMENT ON TABLE new_grad_applicant_career IS '신입 경력사항';
COMMENT ON COLUMN new_grad_applicant_career.recruitment_id IS '채용 시즌 → new_grad_recruitment.id';
COMMENT ON COLUMN new_grad_applicant_career.upload_id IS '넣은 올리기';
COMMENT ON COLUMN new_grad_applicant_career.applicant_number IS '접수번호';
COMMENT ON COLUMN new_grad_applicant_career.sequence_number IS '경력입력순서';
COMMENT ON COLUMN new_grad_applicant_career.company_name IS '근무처';
COMMENT ON COLUMN new_grad_applicant_career.department IS '부서명';
COMMENT ON COLUMN new_grad_applicant_career.position IS '직위';
COMMENT ON COLUMN new_grad_applicant_career.job_duty IS '직무';
COMMENT ON COLUMN new_grad_applicant_career.location IS '소재지';
COMMENT ON COLUMN new_grad_applicant_career.is_intern IS '인턴여부 Y · N';
COMMENT ON COLUMN new_grad_applicant_career.career_detail IS '경력상세설명';
COMMENT ON COLUMN new_grad_applicant_career.created_at IS '등록일. 그 줄을 넣은 때(올린 때)';
COMMENT ON COLUMN new_grad_applicant_career.created_by IS '등록자. 그 줄을 넣은 사람(올린 관리자)의 사번';

-- new_grad_applicant_essay: 신입 에세이
CREATE TABLE new_grad_applicant_essay (
  recruitment_id               NUMBER(19) NOT NULL,
  upload_id                    NUMBER(19) NOT NULL,
  applicant_number             VARCHAR2(20 CHAR) NOT NULL,
  essay_topic_1                VARCHAR2(500 CHAR),
  essay_1                      CLOB,
  essay_topic_2                VARCHAR2(500 CHAR),
  essay_2                      CLOB,
  essay_topic_3                VARCHAR2(500 CHAR),
  essay_3                      CLOB,
  essay_topic_4                VARCHAR2(500 CHAR),
  essay_4                      CLOB,
  created_at                   TIMESTAMP NOT NULL,
  created_by                   VARCHAR2(30 CHAR) NOT NULL,
  CONSTRAINT new_grad_applicant_essay_primary_key PRIMARY KEY (recruitment_id, applicant_number)
);
COMMENT ON TABLE new_grad_applicant_essay IS '신입 에세이';
COMMENT ON COLUMN new_grad_applicant_essay.recruitment_id IS '채용 시즌 → new_grad_recruitment.id';
COMMENT ON COLUMN new_grad_applicant_essay.upload_id IS '넣은 올리기';
COMMENT ON COLUMN new_grad_applicant_essay.applicant_number IS '접수번호. 채용 시즌과 함께 기본 키';
COMMENT ON COLUMN new_grad_applicant_essay.essay_topic_1 IS '에세이주제1';
COMMENT ON COLUMN new_grad_applicant_essay.essay_1 IS '에세이1';
COMMENT ON COLUMN new_grad_applicant_essay.essay_topic_2 IS '에세이주제2';
COMMENT ON COLUMN new_grad_applicant_essay.essay_2 IS '에세이2';
COMMENT ON COLUMN new_grad_applicant_essay.essay_topic_3 IS '에세이주제3';
COMMENT ON COLUMN new_grad_applicant_essay.essay_3 IS '에세이3';
COMMENT ON COLUMN new_grad_applicant_essay.essay_topic_4 IS '에세이주제4';
COMMENT ON COLUMN new_grad_applicant_essay.essay_4 IS '에세이4';
COMMENT ON COLUMN new_grad_applicant_essay.created_at IS '등록일. 그 줄을 넣은 때(올린 때)';
COMMENT ON COLUMN new_grad_applicant_essay.created_by IS '등록자. 그 줄을 넣은 사람(올린 관리자)의 사번';

-- applicant_type: 유형
CREATE SEQUENCE applicant_type_sequence START WITH 1 INCREMENT BY 50;
CREATE TABLE applicant_type (
  id                           NUMBER(19) DEFAULT applicant_type_sequence.NEXTVAL NOT NULL,
  track                        VARCHAR2(20 CHAR) NOT NULL,
  applicant_type_code          VARCHAR2(30 CHAR) NOT NULL,
  applicant_type_name          VARCHAR2(50 CHAR) NOT NULL,
  sort_order                   NUMBER(10) NOT NULL,
  created_at                   TIMESTAMP NOT NULL,
  created_by                   VARCHAR2(30 CHAR),
  CONSTRAINT applicant_type_primary_key PRIMARY KEY (id),
  CONSTRAINT applicant_type_applicant_type_code_unique UNIQUE (applicant_type_code),
  CONSTRAINT applicant_type_track_check CHECK (track IN ('NEW_GRAD', 'EXPERIENCED'))
);
COMMENT ON TABLE applicant_type IS '유형';
COMMENT ON COLUMN applicant_type.id IS '기본 키. 표의 시퀀스(표_sequence)로 매긴다';
COMMENT ON COLUMN applicant_type.track IS '구분. NEW_GRAD(신입) · EXPERIENCED(경력)';
COMMENT ON COLUMN applicant_type.applicant_type_code IS '유형 코드. 겹치지 않는다. 신입 원본의 유형 칸, 경력 원본의 경력 구분 칸과 같은 값이다';
COMMENT ON COLUMN applicant_type.applicant_type_name IS '화면에 보이는 이름';
COMMENT ON COLUMN applicant_type.sort_order IS '화면에 보이는 순서';
COMMENT ON COLUMN applicant_type.created_at IS '등록일. 넣은 때';
COMMENT ON COLUMN applicant_type.created_by IS '등록자. 설치할 때 넣은 줄은 NULL';

-- interview_kind: 면접 종류
CREATE SEQUENCE interview_kind_sequence START WITH 1 INCREMENT BY 50;
CREATE TABLE interview_kind (
  id                           NUMBER(19) DEFAULT interview_kind_sequence.NEXTVAL NOT NULL,
  applicant_type_id            NUMBER(19) NOT NULL,
  interview_kind_code          VARCHAR2(30 CHAR) NOT NULL,
  interview_kind_name          VARCHAR2(100 CHAR) NOT NULL,
  sort_order                   NUMBER(10) NOT NULL,
  is_ai_enabled                VARCHAR2(1 CHAR) NOT NULL,
  is_enabled                   VARCHAR2(1 CHAR) NOT NULL,
  has_been_enabled             VARCHAR2(1 CHAR) NOT NULL,
  created_at                   TIMESTAMP NOT NULL,
  created_by                   VARCHAR2(30 CHAR),
  updated_at                   TIMESTAMP,
  updated_by                   VARCHAR2(30 CHAR),
  CONSTRAINT interview_kind_primary_key PRIMARY KEY (id),
  CONSTRAINT interview_kind_code_unique UNIQUE (applicant_type_id, interview_kind_code),
  CONSTRAINT interview_kind_name_unique UNIQUE (applicant_type_id, interview_kind_name),
  CONSTRAINT interview_kind_is_ai_enabled_check CHECK (is_ai_enabled IS NULL OR is_ai_enabled IN ('Y', 'N')),
  CONSTRAINT interview_kind_is_enabled_check CHECK (is_enabled IS NULL OR is_enabled IN ('Y', 'N')),
  CONSTRAINT interview_kind_has_been_enabled_check CHECK (has_been_enabled IS NULL OR has_been_enabled IN ('Y', 'N'))
);
COMMENT ON TABLE interview_kind IS '면접 종류';
COMMENT ON COLUMN interview_kind.id IS '기본 키. 표의 시퀀스(표_sequence)로 매긴다';
COMMENT ON COLUMN interview_kind.applicant_type_id IS '어느 유형의 면접 종류인가 → applicant_type.id';
COMMENT ON COLUMN interview_kind.interview_kind_code IS '면접 종류 코드. 경력은 채용 시스템이 면접 일정에 주는 면접 종류 코드와 같다(관리자가 적는다). 신입은 시스템이 붙인다';
COMMENT ON COLUMN interview_kind.interview_kind_name IS '화면에 보이는 이름(예: 인성 면접)';
COMMENT ON COLUMN interview_kind.sort_order IS '유형 안의 순서';
COMMENT ON COLUMN interview_kind.is_ai_enabled IS '면접 AI 사용 여부. Y 면 면접 방에서 녹음을 글로 받고 실시간 꼬리 질문을 추천한다';
COMMENT ON COLUMN interview_kind.is_enabled IS '사용 여부. N 이면 새 질문을 만들지 않는다';
COMMENT ON COLUMN interview_kind.has_been_enabled IS '사용 여부를 켠 적이 있는가. Y 면 꺼도 이미 만든 질문이 화면에 보인다';
COMMENT ON COLUMN interview_kind.created_at IS '등록일. 더한 때';
COMMENT ON COLUMN interview_kind.created_by IS '등록자. 더한 관리자의 사번. 설치할 때 넣은 줄은 NULL';
COMMENT ON COLUMN interview_kind.updated_at IS '마지막으로 고친 때';
COMMENT ON COLUMN interview_kind.updated_by IS '마지막으로 고친 사람의 사번';

-- question_generation_setting: 질문 준비
CREATE TABLE question_generation_setting (
  interview_kind_id            NUMBER(19) NOT NULL,
  max_question_count           NUMBER(2) NOT NULL,
  expected_follow_up_count     NUMBER(1) NOT NULL,
  banned_question              VARCHAR2(1000 CHAR),
  created_at                   TIMESTAMP NOT NULL,
  created_by                   VARCHAR2(30 CHAR),
  updated_at                   TIMESTAMP,
  updated_by                   VARCHAR2(30 CHAR),
  CONSTRAINT question_generation_setting_primary_key PRIMARY KEY (interview_kind_id),
  CONSTRAINT question_generation_setting_max_question_count_check CHECK (max_question_count BETWEEN 1 AND 10),
  CONSTRAINT question_generation_setting_expected_follow_up_count_check CHECK (expected_follow_up_count BETWEEN 0 AND 4)
);
COMMENT ON TABLE question_generation_setting IS '질문 준비';
COMMENT ON COLUMN question_generation_setting.interview_kind_id IS '기본 키. 어느 면접 종류의 질문 준비인가 → interview_kind.id(1 : 1)';
COMMENT ON COLUMN question_generation_setting.max_question_count IS '최대 질문 수(1~10)';
COMMENT ON COLUMN question_generation_setting.expected_follow_up_count IS '질문마다 예상 꼬리 질문 수(0~4)';
COMMENT ON COLUMN question_generation_setting.banned_question IS '공통 금지 질문. 이 면접 종류의 모든 질문 유형에 쓴다';
COMMENT ON COLUMN question_generation_setting.created_at IS '등록일. 면접 종류를 더할 때 함께 만든 때';
COMMENT ON COLUMN question_generation_setting.created_by IS '등록자. 설치할 때 넣은 줄은 NULL';
COMMENT ON COLUMN question_generation_setting.updated_at IS '마지막으로 고친 때';
COMMENT ON COLUMN question_generation_setting.updated_by IS '마지막으로 고친 사람의 사번';

-- question_type: 질문 유형
CREATE SEQUENCE question_type_sequence START WITH 1 INCREMENT BY 50;
CREATE TABLE question_type (
  id                           NUMBER(19) DEFAULT question_type_sequence.NEXTVAL NOT NULL,
  question_generation_setting_id NUMBER(19) NOT NULL,
  priority_order               NUMBER(10) NOT NULL,
  question_type_name           VARCHAR2(100 CHAR) NOT NULL,
  description                  VARCHAR2(500 CHAR) NOT NULL,
  generation_criteria          CLOB NOT NULL,
  target_kind                  VARCHAR2(10 CHAR) NOT NULL,
  target_rule                  VARCHAR2(1000 CHAR),
  unsure_action                VARCHAR2(10 CHAR) NOT NULL,
  tested_target_rule           VARCHAR2(1000 CHAR),
  question_examples            VARCHAR2(1000 CHAR),
  fallback_question            VARCHAR2(500 CHAR),
  banned_question              VARCHAR2(1000 CHAR),
  is_enabled                   VARCHAR2(1 CHAR) NOT NULL,
  created_at                   TIMESTAMP NOT NULL,
  created_by                   VARCHAR2(30 CHAR),
  updated_at                   TIMESTAMP,
  updated_by                   VARCHAR2(30 CHAR),
  CONSTRAINT question_type_primary_key PRIMARY KEY (id),
  CONSTRAINT question_type_name_unique UNIQUE (question_generation_setting_id, question_type_name),
  CONSTRAINT question_type_is_enabled_check CHECK (is_enabled IS NULL OR is_enabled IN ('Y', 'N')),
  CONSTRAINT question_type_target_kind_check CHECK (target_kind IN ('RULE', 'ALL')),
  CONSTRAINT question_type_unsure_action_check CHECK (unsure_action IN ('SKIP', 'ASK')),
  CONSTRAINT question_type_target_rule_check CHECK ((target_kind = 'RULE' AND target_rule IS NOT NULL) OR (target_kind = 'ALL' AND target_rule IS NULL AND tested_target_rule IS NULL))
);
COMMENT ON TABLE question_type IS '질문 유형';
COMMENT ON COLUMN question_type.id IS '기본 키. 표의 시퀀스(표_sequence)로 매긴다';
COMMENT ON COLUMN question_type.question_generation_setting_id IS '어느 질문 준비의 질문 유형인가 → question_generation_setting.interview_kind_id';
COMMENT ON COLUMN question_type.priority_order IS '우선순위(1부터). 최대 질문 수를 넘으면 앞 순위부터 쓴다';
COMMENT ON COLUMN question_type.question_type_name IS '질문 유형 이름';
COMMENT ON COLUMN question_type.description IS '설명(어떤 지원자에게 맞는 질문인가)';
COMMENT ON COLUMN question_type.generation_criteria IS '질문 생성 기준("이렇게 물어라")';
COMMENT ON COLUMN question_type.target_kind IS '질문 대상. RULE(조건에 해당하는 지원자) · ALL(모든 지원자)';
COMMENT ON COLUMN question_type.target_rule IS '대상 조건. 「지원자 정보.항목」을 넣은 글 그대로(예: 「학력사항.환산학점」이 4.3 이상인 지원자). AI에게 이 글이 그대로 간다. ALL 이면 NULL';
COMMENT ON COLUMN question_type.unsure_action IS '판단이 애매하면. SKIP(질문 만들지 않음) · ASK(질문 만들기)';
COMMENT ON COLUMN question_type.tested_target_rule IS '마지막으로 테스트한 대상 조건 글. 지금 target_rule 과 다르면 화면이 "테스트 안 함"으로 보인다. 테스트한 적이 없거나 ALL 이면 NULL';
COMMENT ON COLUMN question_type.question_examples IS '질문 예시. 한 줄에 하나';
COMMENT ON COLUMN question_type.fallback_question IS '대체 질문. AI가 질문을 못 만들 때 넣는다';
COMMENT ON COLUMN question_type.banned_question IS '이 질문 유형의 금지 질문';
COMMENT ON COLUMN question_type.is_enabled IS '사용 여부. N 이면 질문을 만들 때 건너뛴다';
COMMENT ON COLUMN question_type.created_at IS '등록일. 더한 때';
COMMENT ON COLUMN question_type.created_by IS '등록자. 더한 관리자의 사번';
COMMENT ON COLUMN question_type.updated_at IS '마지막으로 고친 때';
COMMENT ON COLUMN question_type.updated_by IS '마지막으로 고친 사람의 사번';

-- follow_up_setting: 꼬리 질문 추천
CREATE TABLE follow_up_setting (
  interview_kind_id            NUMBER(19) NOT NULL,
  generation_guide             CLOB NOT NULL,
  recommendation_count         NUMBER(1) NOT NULL,
  use_persona_tone             VARCHAR2(1 CHAR) NOT NULL,
  banned_question              VARCHAR2(1000 CHAR),
  created_at                   TIMESTAMP NOT NULL,
  created_by                   VARCHAR2(30 CHAR),
  updated_at                   TIMESTAMP,
  updated_by                   VARCHAR2(30 CHAR),
  CONSTRAINT follow_up_setting_primary_key PRIMARY KEY (interview_kind_id),
  CONSTRAINT follow_up_setting_recommendation_count_check CHECK (recommendation_count BETWEEN 1 AND 3),
  CONSTRAINT follow_up_setting_use_persona_tone_check CHECK (use_persona_tone IS NULL OR use_persona_tone IN ('Y', 'N'))
);
COMMENT ON TABLE follow_up_setting IS '꼬리 질문 추천';
COMMENT ON COLUMN follow_up_setting.interview_kind_id IS '기본 키. 어느 면접 종류의 설정인가 → interview_kind.id(1 : 1)';
COMMENT ON COLUMN follow_up_setting.generation_guide IS 'AI에게 주는 지침';
COMMENT ON COLUMN follow_up_setting.recommendation_count IS '한 번에 추천할 꼬리 질문 수(1~3)';
COMMENT ON COLUMN follow_up_setting.use_persona_tone IS '페르소나 반영. Y 면 그 면접위원의 질문 묶음 페르소나(면접 스타일 · 꼬리 질문 가이드 · 지침)를 따라 추천한다 (임시). 2026-12-02부터 페르소나에 말투 칸이 없어(모든 페르소나가 정중한 존댓말) 뜻을 바꿨다. 칸 이름은 그대로 둔다';
COMMENT ON COLUMN follow_up_setting.banned_question IS '금지 질문(면접 중)';
COMMENT ON COLUMN follow_up_setting.created_at IS '등록일';
COMMENT ON COLUMN follow_up_setting.created_by IS '등록자. 설치할 때 넣은 줄은 NULL';
COMMENT ON COLUMN follow_up_setting.updated_at IS '마지막으로 고친 때';
COMMENT ON COLUMN follow_up_setting.updated_by IS '마지막으로 고친 사람의 사번';

-- report_setting: 리포트 작성
CREATE TABLE report_setting (
  interview_kind_id            NUMBER(19) NOT NULL,
  include_good                 VARCHAR2(1 CHAR) NOT NULL,
  include_weak                 VARCHAR2(1 CHAR) NOT NULL,
  include_unknown              VARCHAR2(1 CHAR) NOT NULL,
  include_quote                VARCHAR2(1 CHAR) NOT NULL,
  writing_guide                CLOB NOT NULL,
  created_at                   TIMESTAMP NOT NULL,
  created_by                   VARCHAR2(30 CHAR),
  updated_at                   TIMESTAMP,
  updated_by                   VARCHAR2(30 CHAR),
  CONSTRAINT report_setting_primary_key PRIMARY KEY (interview_kind_id),
  CONSTRAINT report_setting_include_good_check CHECK (include_good IS NULL OR include_good IN ('Y', 'N')),
  CONSTRAINT report_setting_include_weak_check CHECK (include_weak IS NULL OR include_weak IN ('Y', 'N')),
  CONSTRAINT report_setting_include_unknown_check CHECK (include_unknown IS NULL OR include_unknown IN ('Y', 'N')),
  CONSTRAINT report_setting_include_quote_check CHECK (include_quote IS NULL OR include_quote IN ('Y', 'N')),
  CONSTRAINT report_setting_include_one_check CHECK (include_good = 'Y' OR include_weak = 'Y' OR include_unknown = 'Y' OR include_quote = 'Y')
);
COMMENT ON TABLE report_setting IS '리포트 작성';
COMMENT ON COLUMN report_setting.interview_kind_id IS '기본 키. 어느 면접 종류의 설정인가 → interview_kind.id(1 : 1)';
COMMENT ON COLUMN report_setting.include_good IS '리포트 항목마다 "잘 드러남"을 쓰는가';
COMMENT ON COLUMN report_setting.include_weak IS '리포트 항목마다 "미흡"을 쓰는가';
COMMENT ON COLUMN report_setting.include_unknown IS '리포트 항목마다 "확인 안 됨"을 쓰는가';
COMMENT ON COLUMN report_setting.include_quote IS '리포트 항목마다 근거가 된 답변을 인용하는가';
COMMENT ON COLUMN report_setting.writing_guide IS '리포트 작성 지침';
COMMENT ON COLUMN report_setting.created_at IS '등록일';
COMMENT ON COLUMN report_setting.created_by IS '등록자. 설치할 때 넣은 줄은 NULL';
COMMENT ON COLUMN report_setting.updated_at IS '마지막으로 고친 때(리포트 항목을 고친 때 포함)';
COMMENT ON COLUMN report_setting.updated_by IS '마지막으로 고친 사람의 사번';

-- report_item: 리포트 항목
CREATE SEQUENCE report_item_sequence START WITH 1 INCREMENT BY 50;
CREATE TABLE report_item (
  id                           NUMBER(19) DEFAULT report_item_sequence.NEXTVAL NOT NULL,
  report_setting_id            NUMBER(19) NOT NULL,
  sort_order                   NUMBER(10) NOT NULL,
  item_name                    VARCHAR2(100 CHAR) NOT NULL,
  description                  VARCHAR2(500 CHAR),
  created_at                   TIMESTAMP NOT NULL,
  created_by                   VARCHAR2(30 CHAR),
  updated_at                   TIMESTAMP,
  updated_by                   VARCHAR2(30 CHAR),
  CONSTRAINT report_item_primary_key PRIMARY KEY (id),
  CONSTRAINT report_item_item_name_unique UNIQUE (report_setting_id, item_name)
);
COMMENT ON TABLE report_item IS '리포트 항목';
COMMENT ON COLUMN report_item.id IS '기본 키. 표의 시퀀스(표_sequence)로 매긴다';
COMMENT ON COLUMN report_item.report_setting_id IS '어느 리포트 작성의 항목인가 → report_setting.interview_kind_id';
COMMENT ON COLUMN report_item.sort_order IS '리포트에 나오는 순서(1부터)';
COMMENT ON COLUMN report_item.item_name IS '리포트 항목 이름';
COMMENT ON COLUMN report_item.description IS '무엇을 보는 항목인가';
COMMENT ON COLUMN report_item.created_at IS '등록일. 더한 때';
COMMENT ON COLUMN report_item.created_by IS '등록자. 설치할 때 넣은 줄은 NULL';
COMMENT ON COLUMN report_item.updated_at IS '마지막으로 고친 때';
COMMENT ON COLUMN report_item.updated_by IS '마지막으로 고친 사람의 사번';

-- persona: 페르소나
CREATE SEQUENCE persona_sequence START WITH 1 INCREMENT BY 50;
CREATE TABLE persona (
  id                           NUMBER(19) DEFAULT persona_sequence.NEXTVAL NOT NULL,
  persona_name                 VARCHAR2(100 CHAR) NOT NULL,
  description                  VARCHAR2(1000 CHAR) NOT NULL,
  interview_style              VARCHAR2(1000 CHAR) NOT NULL,
  question_length              VARCHAR2(10 CHAR) NOT NULL,
  follow_up_guide              VARCHAR2(1000 CHAR),
  guard_rule                   VARCHAR2(1000 CHAR),
  badge_tone                   VARCHAR2(30 CHAR) NOT NULL,
  is_enabled                   VARCHAR2(1 CHAR) NOT NULL,
  created_at                   TIMESTAMP NOT NULL,
  created_by                   VARCHAR2(30 CHAR),
  updated_at                   TIMESTAMP,
  updated_by                   VARCHAR2(30 CHAR),
  CONSTRAINT persona_primary_key PRIMARY KEY (id),
  CONSTRAINT persona_persona_name_unique UNIQUE (persona_name),
  CONSTRAINT persona_question_length_check CHECK (question_length IN ('SHORT', 'MEDIUM', 'LONG')),
  CONSTRAINT persona_is_enabled_check CHECK (is_enabled IS NULL OR is_enabled IN ('Y', 'N'))
);
COMMENT ON TABLE persona IS '페르소나';
COMMENT ON COLUMN persona.id IS '기본 키. 표의 시퀀스(표_sequence)로 매긴다';
COMMENT ON COLUMN persona.persona_name IS '페르소나 이름. 겹치지 않는다';
COMMENT ON COLUMN persona.description IS '설명. 면접위원이 페르소나를 고를 때 보는 문장';
COMMENT ON COLUMN persona.interview_style IS '면접 스타일. AI에게 그대로 주는 지시문("~를 묻고, ~하면 ~를 다시 묻는다")';
COMMENT ON COLUMN persona.question_length IS '질문 길이. SHORT(짧게) · MEDIUM(보통) · LONG(자세히)';
COMMENT ON COLUMN persona.follow_up_guide IS '꼬리 질문 가이드. 경우별(답변이 모호하면 · 성과가 과해 보이면 · 답변이 충분하면) 여러 줄';
COMMENT ON COLUMN persona.guard_rule IS '이 페르소나만의 지침(예: 모든 지원자에게 같은 표현으로 묻는다)';
COMMENT ON COLUMN persona.badge_tone IS '이름 배지의 색. 코드 그룹 BADGE_COLOR(3.60 끝)의 코드 값(예 NAVY). 관리자가 페르소나 추가 · 수정 팝업에서 고른다';
COMMENT ON COLUMN persona.is_enabled IS '사용 여부. N 이면 고를 수 없다';
COMMENT ON COLUMN persona.created_at IS '등록일';
COMMENT ON COLUMN persona.created_by IS '등록자. 설치할 때 넣은 줄은 NULL';
COMMENT ON COLUMN persona.updated_at IS '마지막으로 고친 때';
COMMENT ON COLUMN persona.updated_by IS '마지막으로 고친 사람의 사번';

-- applicant: 공통 지원자
CREATE SEQUENCE applicant_sequence START WITH 1 INCREMENT BY 50;
CREATE TABLE applicant (
  id                           NUMBER(19) DEFAULT applicant_sequence.NEXTVAL NOT NULL,
  track                        VARCHAR2(20 CHAR) NOT NULL,
  new_grad_recruitment_id      NUMBER(19),
  applicant_number             VARCHAR2(20 CHAR) NOT NULL,
  applicant_type_id            NUMBER(19) NOT NULL,
  created_at                   TIMESTAMP NOT NULL,
  created_by                   VARCHAR2(30 CHAR),
  CONSTRAINT applicant_primary_key PRIMARY KEY (id),
  CONSTRAINT applicant_recruitment_track_applicant_number_unique UNIQUE (new_grad_recruitment_id, track, applicant_number),
  CONSTRAINT applicant_track_check CHECK (track IN ('NEW_GRAD', 'EXPERIENCED')),
  CONSTRAINT applicant_new_grad_recruitment_check CHECK ((track = 'NEW_GRAD' AND new_grad_recruitment_id IS NOT NULL) OR (track = 'EXPERIENCED' AND new_grad_recruitment_id IS NULL))
);
COMMENT ON TABLE applicant IS '공통 지원자';
COMMENT ON COLUMN applicant.id IS '기본 키. 표의 시퀀스(표_sequence)로 매긴다';
COMMENT ON COLUMN applicant.track IS '구분. NEW_GRAD(신입) · EXPERIENCED(경력)';
COMMENT ON COLUMN applicant.new_grad_recruitment_id IS '신입의 채용 시즌 → new_grad_recruitment.id. 신입은 반드시 채우고 경력은 NULL(2026-12-03)';
COMMENT ON COLUMN applicant.applicant_number IS '원본 키. 신입은 접수번호(채용 시즌 안에서 겹치지 않는다), 경력은 지원자ID';
COMMENT ON COLUMN applicant.applicant_type_id IS '지금 유형 → applicant_type.id';
COMMENT ON COLUMN applicant.created_at IS '등록일. 처음 올리거나 가져온 때';
COMMENT ON COLUMN applicant.created_by IS '등록자. 올리거나 가져온 관리자의 사번';

-- interview: 면접
CREATE SEQUENCE interview_sequence START WITH 1 INCREMENT BY 50;
CREATE TABLE interview (
  id                           NUMBER(19) DEFAULT interview_sequence.NEXTVAL NOT NULL,
  applicant_id                 NUMBER(19) NOT NULL,
  interview_kind_id            NUMBER(19) NOT NULL,
  interview_at                 TIMESTAMP,
  created_at                   TIMESTAMP NOT NULL,
  created_by                   VARCHAR2(30 CHAR),
  updated_at                   TIMESTAMP,
  updated_by                   VARCHAR2(30 CHAR),
  CONSTRAINT interview_primary_key PRIMARY KEY (id),
  CONSTRAINT interview_applicant_kind_unique UNIQUE (applicant_id, interview_kind_id)
);
CREATE INDEX interview_interview_at_index ON interview (interview_at);
CREATE INDEX interview_interview_kind_id_index ON interview (interview_kind_id);
COMMENT ON TABLE interview IS '면접';
COMMENT ON COLUMN interview.id IS '기본 키. 표의 시퀀스(표_sequence)로 매긴다';
COMMENT ON COLUMN interview.applicant_id IS '누구의 면접인가 → applicant.id';
COMMENT ON COLUMN interview.interview_kind_id IS '어느 면접 종류인가 → interview_kind.id';
COMMENT ON COLUMN interview.interview_at IS '면접일. 날짜만 쓰고 시각은 00:00이다. 일정이 없으면 NULL. 경력의 시작 · 끝 시각과 장소는 경력 면접 일정 표에 있다';
COMMENT ON COLUMN interview.created_at IS '등록일. 만든 때';
COMMENT ON COLUMN interview.created_by IS '등록자. 지원자를 올리거나 가져온 관리자의 사번. 면접 종류를 더해 생긴 줄은 그 관리자';
COMMENT ON COLUMN interview.updated_at IS '마지막으로 면접일이 바뀐 때';
COMMENT ON COLUMN interview.updated_by IS '그 일정을 올리거나 고친 관리자의 사번. 경력 일정을 가져와 바뀐 것은 가져온 관리자';

-- pre_interview_report: 사전 리포트
CREATE SEQUENCE pre_interview_report_sequence START WITH 1 INCREMENT BY 50;
CREATE TABLE pre_interview_report (
  id                           NUMBER(19) DEFAULT pre_interview_report_sequence.NEXTVAL NOT NULL,
  applicant_id                 NUMBER(19) NOT NULL,
  generation_status            VARCHAR2(20 CHAR) NOT NULL,
  content                      CLOB,
  failure_reason               VARCHAR2(1000 CHAR),
  ai_model_name                VARCHAR2(100 CHAR),
  creation_cause               VARCHAR2(30 CHAR) NOT NULL,
  is_current                   VARCHAR2(1 CHAR) NOT NULL,
  needs_regeneration           VARCHAR2(1 CHAR) NOT NULL,
  needs_regeneration_cause     VARCHAR2(30 CHAR),
  generated_at                 TIMESTAMP,
  created_at                   TIMESTAMP NOT NULL,
  created_by                   VARCHAR2(30 CHAR),
  CONSTRAINT pre_interview_report_primary_key PRIMARY KEY (id),
  CONSTRAINT pre_interview_report_generation_status_check CHECK (generation_status IN ('RUNNING', 'SUCCEEDED', 'FAILED')),
  CONSTRAINT pre_interview_report_creation_cause_check CHECK (creation_cause IN ('FIRST', 'APPLICANT_INFO_CHANGED', 'ATTACHMENT_CHANGED', 'MANUAL')),
  CONSTRAINT pre_interview_report_needs_regeneration_cause_check CHECK (needs_regeneration_cause IS NULL OR needs_regeneration_cause IN ('FIRST', 'APPLICANT_INFO_CHANGED', 'ATTACHMENT_CHANGED', 'MANUAL')),
  CONSTRAINT pre_interview_report_is_current_check CHECK (is_current IS NULL OR is_current IN ('Y', 'N')),
  CONSTRAINT pre_interview_report_needs_regeneration_check CHECK (needs_regeneration IS NULL OR needs_regeneration IN ('Y', 'N')),
  CONSTRAINT pre_interview_report_needs_regeneration_reason_check CHECK (needs_regeneration = 'N' OR needs_regeneration_cause IS NOT NULL)
);
CREATE INDEX pre_interview_report_applicant_id_index ON pre_interview_report (applicant_id);
CREATE UNIQUE INDEX pre_interview_report_current_unique ON pre_interview_report (CASE WHEN is_current = 'Y' THEN applicant_id END);
COMMENT ON TABLE pre_interview_report IS '사전 리포트';
COMMENT ON COLUMN pre_interview_report.id IS '기본 키. 표의 시퀀스(표_sequence)로 매긴다';
COMMENT ON COLUMN pre_interview_report.applicant_id IS '누구의 사전 리포트인가 → applicant.id';
COMMENT ON COLUMN pre_interview_report.generation_status IS '만든 결과. RUNNING(만드는 중) · SUCCEEDED(만들어짐) · FAILED(실패)';
COMMENT ON COLUMN pre_interview_report.content IS '사전 리포트 전체. 한 줄 요약 · 핵심 · 확인할 점 · 이력을 JSON 하나로 담는다(아래). 만드는 중이거나 실패했으면 NULL';
COMMENT ON COLUMN pre_interview_report.failure_reason IS '실패한 까닭';
COMMENT ON COLUMN pre_interview_report.ai_model_name IS '만들 때 쓴 AI 모델 이름(예: Gemma 4). 시작하기 전에 실패했으면 NULL';
COMMENT ON COLUMN pre_interview_report.creation_cause IS '만든 까닭(3.26의 4번)';
COMMENT ON COLUMN pre_interview_report.is_current IS '지금 쓰는 사전 리포트인가';
COMMENT ON COLUMN pre_interview_report.needs_regeneration IS '다시 만들 것인가';
COMMENT ON COLUMN pre_interview_report.needs_regeneration_cause IS '다시 만들 까닭(3.26의 4번)';
COMMENT ON COLUMN pre_interview_report.generated_at IS '다 만든 때';
COMMENT ON COLUMN pre_interview_report.created_at IS '등록일. 만들기 시작한 때';
COMMENT ON COLUMN pre_interview_report.created_by IS '등록자. 다시 만들기를 누른 사람의 사번. 저녁 자동 생성은 NULL';

-- interview_question_set: 질문 묶음
CREATE SEQUENCE interview_question_set_sequence START WITH 1 INCREMENT BY 50;
CREATE TABLE interview_question_set (
  id                           NUMBER(19) DEFAULT interview_question_set_sequence.NEXTVAL NOT NULL,
  interview_id                 NUMBER(19) NOT NULL,
  creator_kind                 VARCHAR2(20 CHAR) NOT NULL,
  interviewer_employee_number  VARCHAR2(30 CHAR),
  persona_id                   NUMBER(19),
  pre_interview_report_id      NUMBER(19),
  regeneration_scope           VARCHAR2(20 CHAR) NOT NULL,
  base_question_set_id         NUMBER(19),
  target_question_count        NUMBER(2) NOT NULL,
  generation_result            VARCHAR2(20 CHAR) NOT NULL,
  failure_reason               VARCHAR2(1000 CHAR),
  ai_model_name                VARCHAR2(100 CHAR),
  creation_cause               VARCHAR2(30 CHAR) NOT NULL,
  is_current                   VARCHAR2(1 CHAR) NOT NULL,
  needs_regeneration           VARCHAR2(1 CHAR) NOT NULL,
  needs_regeneration_cause     VARCHAR2(30 CHAR),
  generated_at                 TIMESTAMP,
  created_at                   TIMESTAMP NOT NULL,
  created_by                   VARCHAR2(30 CHAR),
  CONSTRAINT interview_question_set_primary_key PRIMARY KEY (id),
  CONSTRAINT interview_question_set_creator_kind_check CHECK (creator_kind IN ('DEFAULT', 'INTERVIEWER')),
  CONSTRAINT interview_question_set_creator_employee_check CHECK ((creator_kind = 'DEFAULT' AND interviewer_employee_number IS NULL) OR (creator_kind = 'INTERVIEWER' AND interviewer_employee_number IS NOT NULL)),
  CONSTRAINT interview_question_set_target_question_count_check CHECK (target_question_count BETWEEN 1 AND 10),
  CONSTRAINT interview_question_set_generation_result_check CHECK (generation_result IN ('RUNNING', 'OK', 'SHORT', 'FALLBACK', 'FAILED')),
  CONSTRAINT interview_question_set_creation_cause_check CHECK (creation_cause IN ('FIRST', 'APPLICANT_INFO_CHANGED', 'ATTACHMENT_CHANGED', 'MANUAL')),
  CONSTRAINT interview_question_set_needs_regeneration_cause_check CHECK (needs_regeneration_cause IS NULL OR needs_regeneration_cause IN ('FIRST', 'APPLICANT_INFO_CHANGED', 'ATTACHMENT_CHANGED', 'MANUAL')),
  CONSTRAINT interview_question_set_is_current_check CHECK (is_current IS NULL OR is_current IN ('Y', 'N')),
  CONSTRAINT interview_question_set_needs_regeneration_check CHECK (needs_regeneration IS NULL OR needs_regeneration IN ('Y', 'N')),
  CONSTRAINT interview_question_set_needs_regeneration_default_check CHECK (needs_regeneration = 'N' OR (creator_kind = 'DEFAULT' AND needs_regeneration_cause IS NOT NULL)),
  CONSTRAINT interview_question_set_regeneration_scope_check CHECK (regeneration_scope IN ('ALL', 'SELECTED')),
  CONSTRAINT interview_question_set_base_question_set_check CHECK ((regeneration_scope = 'ALL' AND base_question_set_id IS NULL) OR (regeneration_scope = 'SELECTED' AND base_question_set_id IS NOT NULL))
);
CREATE INDEX interview_question_set_interview_id_index ON interview_question_set (interview_id);
CREATE INDEX interview_question_set_persona_id_index ON interview_question_set (persona_id);
CREATE INDEX interview_question_set_pre_interview_report_id_index ON interview_question_set (pre_interview_report_id);
CREATE INDEX interview_question_set_base_question_set_id_index ON interview_question_set (base_question_set_id);
CREATE UNIQUE INDEX interview_question_set_current_unique ON interview_question_set (CASE WHEN is_current = 'Y' THEN interview_id END, CASE WHEN is_current = 'Y' THEN NVL(interviewer_employee_number, '-') END);
COMMENT ON TABLE interview_question_set IS '질문 묶음';
COMMENT ON COLUMN interview_question_set.id IS '기본 키. 표의 시퀀스(표_sequence)로 매긴다';
COMMENT ON COLUMN interview_question_set.interview_id IS '어느 면접의 질문인가 → interview.id';
COMMENT ON COLUMN interview_question_set.creator_kind IS '만든 쪽. DEFAULT(기본) · INTERVIEWER(면접위원)';
COMMENT ON COLUMN interview_question_set.interviewer_employee_number IS '면접위원 묶음을 만든 면접위원의 사번. 기본 묶음은 NULL';
COMMENT ON COLUMN interview_question_set.persona_id IS '만들 때 쓴 페르소나 → persona.id. NULL = 페르소나 없이';
COMMENT ON COLUMN interview_question_set.pre_interview_report_id IS '만들 때 쓴 사전 리포트 → pre_interview_report.id. 사전 리포트를 못 만들었으면 NULL';
COMMENT ON COLUMN interview_question_set.regeneration_scope IS '다시 만든 범위. ALL(전체. 처음 만든 것과 저녁 자동 생성도) · SELECTED(고른 질문만. 3.26의 6번)';
COMMENT ON COLUMN interview_question_set.base_question_set_id IS '고른 질문만 다시 만들었을 때 바탕이 된 묶음 → interview_question_set.id. ALL 이면 NULL';
COMMENT ON COLUMN interview_question_set.target_question_count IS '목표 질문 수. 만들기 시작할 때 질문 준비의 최대 질문 수(1~10)를 옮겨 적는다';
COMMENT ON COLUMN interview_question_set.generation_result IS '만든 결과. RUNNING(만드는 중) · OK(정상) · SHORT(개수 부족) · FALLBACK(대체 질문이 들어감) · FAILED(실패)';
COMMENT ON COLUMN interview_question_set.failure_reason IS '실패 · 개수 부족의 까닭';
COMMENT ON COLUMN interview_question_set.ai_model_name IS '만들 때 쓴 AI 모델 이름. 시작하기 전에 실패했으면 NULL';
COMMENT ON COLUMN interview_question_set.creation_cause IS '만든 까닭(3.26의 4번)';
COMMENT ON COLUMN interview_question_set.is_current IS '지금 쓰는 묶음인가';
COMMENT ON COLUMN interview_question_set.needs_regeneration IS '다시 만들 것인가. 기본 묶음에만 쓴다';
COMMENT ON COLUMN interview_question_set.needs_regeneration_cause IS '다시 만들 까닭';
COMMENT ON COLUMN interview_question_set.generated_at IS '다 만든 때';
COMMENT ON COLUMN interview_question_set.created_at IS '등록일. 만들기 시작한 때';
COMMENT ON COLUMN interview_question_set.created_by IS '등록자. 다시 만들기를 누른 사람(관리자 · 면접위원)의 사번. 저녁 자동 생성은 NULL';

-- interview_question: 면접 질문
CREATE SEQUENCE interview_question_sequence START WITH 1 INCREMENT BY 50;
CREATE TABLE interview_question (
  id                           NUMBER(19) DEFAULT interview_question_sequence.NEXTVAL NOT NULL,
  interview_question_set_id    NUMBER(19) NOT NULL,
  parent_question_id           NUMBER(19),
  question_type_id             NUMBER(19),
  question_type_name           VARCHAR2(100 CHAR),
  question_type_priority       NUMBER(10),
  copied_from_question_id      NUMBER(19),
  sequence_number              NUMBER(3) NOT NULL,
  question_text                VARCHAR2(1000 CHAR) NOT NULL,
  referenced_information       VARCHAR2(500 CHAR),
  is_fallback                  VARCHAR2(1 CHAR) NOT NULL,
  created_at                   TIMESTAMP NOT NULL,
  created_by                   VARCHAR2(30 CHAR),
  CONSTRAINT interview_question_primary_key PRIMARY KEY (id),
  CONSTRAINT interview_question_is_fallback_check CHECK (is_fallback IS NULL OR is_fallback IN ('Y', 'N'))
);
CREATE INDEX interview_question_interview_question_set_id_index ON interview_question (interview_question_set_id);
CREATE INDEX interview_question_parent_question_id_index ON interview_question (parent_question_id);
CREATE INDEX interview_question_question_type_id_index ON interview_question (question_type_id);
CREATE INDEX interview_question_copied_from_question_id_index ON interview_question (copied_from_question_id);
COMMENT ON TABLE interview_question IS '면접 질문';
COMMENT ON COLUMN interview_question.id IS '기본 키. 표의 시퀀스(표_sequence)로 매긴다';
COMMENT ON COLUMN interview_question.interview_question_set_id IS '어느 묶음의 질문인가 → interview_question_set.id';
COMMENT ON COLUMN interview_question.parent_question_id IS '예상 꼬리 질문이면 위 질문 → interview_question.id. 준비된 질문은 NULL';
COMMENT ON COLUMN interview_question.question_type_id IS '어느 질문 유형으로 만들었나 → question_type.id. 예상 꼬리 질문이거나, 질문 유형 없이 지원자 정보만 보고 만들었거나(3.28의 만든 결과 기준 5), 질문 유형이 지워졌으면 NULL';
COMMENT ON COLUMN interview_question.question_type_name IS '만든 때의 질문 유형 이름. 질문 유형을 고치거나 지워도 남는다';
COMMENT ON COLUMN interview_question.question_type_priority IS '만든 때의 질문 유형 우선순위. 화면의 "우선순위 n"이다(2026-12-03. 면접위원 묶음에는 판단 결과가 없어 여기에 옮겨 적는다). 예상 꼬리 질문이거나 질문 유형 없이 만들었으면 NULL. 고른 질문만 다시 만들 때 옮겨 적는 줄은 바탕 줄의 값을 그대로 쓴다';
COMMENT ON COLUMN interview_question.copied_from_question_id IS '고른 질문만 다시 만들 때 바탕 묶음에서 그대로 옮겨 적은 줄이면 그 줄 → interview_question.id. NULL = 이 묶음에서 AI가 만든 줄(2026-12-03. 3.26의 6번)';
COMMENT ON COLUMN interview_question.sequence_number IS '순서. 준비된 질문은 묶음 안, 예상 꼬리 질문은 위 질문 안에서 1부터';
COMMENT ON COLUMN interview_question.question_text IS '질문 글';
COMMENT ON COLUMN interview_question.referenced_information IS '참고한 지원자 정보. AI가 본 정보의 이름을 쉼표로 잇는다(예: 학력, 대내외활동, 첨부파일)';
COMMENT ON COLUMN interview_question.is_fallback IS '대체 질문인가(AI가 못 만들어 질문 유형의 대체 질문을 넣음)';
COMMENT ON COLUMN interview_question.created_at IS '등록일. 묶음과 같은 때';
COMMENT ON COLUMN interview_question.created_by IS '등록자. 묶음과 같은 사람';

-- question_type_judgment: 질문 유형 판단 결과
CREATE TABLE question_type_judgment (
  interview_question_set_id    NUMBER(19) NOT NULL,
  priority_order               NUMBER(10) NOT NULL,
  question_type_id             NUMBER(19),
  question_type_name           VARCHAR2(100 CHAR) NOT NULL,
  target_kind                  VARCHAR2(10 CHAR) NOT NULL,
  target_rule                  VARCHAR2(1000 CHAR),
  judgment_result              VARCHAR2(20 CHAR) NOT NULL,
  judgment_reason              VARCHAR2(1000 CHAR),
  is_question_made             VARCHAR2(1 CHAR) NOT NULL,
  created_at                   TIMESTAMP NOT NULL,
  created_by                   VARCHAR2(30 CHAR),
  CONSTRAINT question_type_judgment_primary_key PRIMARY KEY (interview_question_set_id, priority_order),
  CONSTRAINT question_type_judgment_target_kind_check CHECK (target_kind IN ('RULE', 'ALL')),
  CONSTRAINT question_type_judgment_judgment_result_check CHECK (judgment_result IN ('HIT', 'MISS', 'UNKNOWN', 'VALUE_MISMATCH')),
  CONSTRAINT question_type_judgment_is_question_made_check CHECK (is_question_made IS NULL OR is_question_made IN ('Y', 'N')),
  CONSTRAINT question_type_judgment_all_target_check CHECK (target_kind = 'RULE' OR (judgment_result = 'HIT' AND target_rule IS NULL)),
  CONSTRAINT question_type_judgment_question_made_check CHECK (judgment_result IN ('HIT', 'UNKNOWN') OR is_question_made = 'N')
);
CREATE INDEX question_type_judgment_question_type_id_index ON question_type_judgment (question_type_id);
COMMENT ON TABLE question_type_judgment IS '질문 유형 판단 결과';
COMMENT ON COLUMN question_type_judgment.interview_question_set_id IS '어느 질문 묶음을 만들 때의 판단인가 → interview_question_set.id. 기본 묶음만';
COMMENT ON COLUMN question_type_judgment.priority_order IS '판단한 때의 질문 유형 우선순위';
COMMENT ON COLUMN question_type_judgment.question_type_id IS '어느 질문 유형인가 → question_type.id. 질문 유형을 지우면 NULL';
COMMENT ON COLUMN question_type_judgment.question_type_name IS '판단한 때의 질문 유형 이름';
COMMENT ON COLUMN question_type_judgment.target_kind IS '판단한 때의 질문 대상. RULE · ALL';
COMMENT ON COLUMN question_type_judgment.target_rule IS '판단한 때의 대상 조건 글. ALL 이면 NULL';
COMMENT ON COLUMN question_type_judgment.judgment_result IS '판단 결과. HIT(해당) · MISS(해당 없음) · UNKNOWN(판단 불가) · VALUE_MISMATCH(값 불일치)';
COMMENT ON COLUMN question_type_judgment.judgment_reason IS '근거. 판단에 쓴 지원자 정보의 실제 값(예: 환산학점 4.48 · 졸업여부 졸업예정). ALL 이면 NULL';
COMMENT ON COLUMN question_type_judgment.is_question_made IS '이 질문 유형으로 질문을 만들었나';
COMMENT ON COLUMN question_type_judgment.created_at IS '등록일. 판단한 때';
COMMENT ON COLUMN question_type_judgment.created_by IS '등록자. 묶음과 같은 사람(저녁 자동 생성이면 NULL)';

-- new_grad_schedule_upload: 신입 일정을 올리거나 고친 기록
CREATE SEQUENCE new_grad_schedule_upload_sequence START WITH 1 INCREMENT BY 50;
CREATE TABLE new_grad_schedule_upload (
  id                           NUMBER(19) DEFAULT new_grad_schedule_upload_sequence.NEXTVAL NOT NULL,
  recruitment_id               NUMBER(19) NOT NULL,
  interview_kind_code          VARCHAR2(30 CHAR) NOT NULL,
  change_kind                  VARCHAR2(30 CHAR) NOT NULL,
  file_name                    VARCHAR2(300 CHAR),
  group_code                   VARCHAR2(30 CHAR),
  row_count                    NUMBER(10) NOT NULL,
  kept_group_count             NUMBER(10) NOT NULL,
  created_at                   TIMESTAMP NOT NULL,
  created_by                   VARCHAR2(30 CHAR) NOT NULL,
  CONSTRAINT new_grad_schedule_upload_primary_key PRIMARY KEY (id),
  CONSTRAINT new_grad_schedule_upload_change_kind_check CHECK (change_kind IN ('APPLICANT_SCHEDULE_FILE', 'INTERVIEWER_SCHEDULE_FILE', 'GROUP_EDIT')),
  CONSTRAINT new_grad_schedule_upload_interview_kind_check CHECK (interview_kind_code IN ('PERSONALITY', 'JOB')),
  CONSTRAINT new_grad_schedule_upload_file_or_group_check CHECK ((change_kind = 'GROUP_EDIT' AND group_code IS NOT NULL AND file_name IS NULL) OR (change_kind <> 'GROUP_EDIT' AND file_name IS NOT NULL AND group_code IS NULL))
);
CREATE INDEX new_grad_schedule_upload_recruitment_change_kind_index ON new_grad_schedule_upload (recruitment_id, change_kind, created_at);
COMMENT ON TABLE new_grad_schedule_upload IS '신입 일정을 올리거나 고친 기록';
COMMENT ON COLUMN new_grad_schedule_upload.id IS '기본 키. 표의 시퀀스(표_sequence)로 매긴다';
COMMENT ON COLUMN new_grad_schedule_upload.recruitment_id IS '어느 채용 시즌의 일정인가 → new_grad_recruitment.id(2026-12-03)';
COMMENT ON COLUMN new_grad_schedule_upload.interview_kind_code IS '면접 종류 코드. PERSONALITY(인성 면접) · JOB(직무 면접). 올린 파일의 칸, 또는 고친 조의 면접 종류(파일 안의 열이 아니다. 2026-12-03 사용자 결정)';
COMMENT ON COLUMN new_grad_schedule_upload.change_kind IS '무엇을 했나. APPLICANT_SCHEDULE_FILE(지원자 일정 파일) · INTERVIEWER_SCHEDULE_FILE(면접위원 일정 파일) · GROUP_EDIT(화면에서 조 고치기)';
COMMENT ON COLUMN new_grad_schedule_upload.file_name IS '올린 파일 이름. 조 고치기는 NULL';
COMMENT ON COLUMN new_grad_schedule_upload.group_code IS '고친 조의 평가위원조 코드. 파일 올리기는 NULL';
COMMENT ON COLUMN new_grad_schedule_upload.row_count IS '바뀐 줄 수(파일에서 읽은 줄 수, 조 고치기는 그 조의 지원자 + 면접위원 수)';
COMMENT ON COLUMN new_grad_schedule_upload.kept_group_count IS '면접일이 지나 그대로 둔 조 수. 조 고치기는 0';
COMMENT ON COLUMN new_grad_schedule_upload.created_at IS '등록일. 올리거나 고친 때';
COMMENT ON COLUMN new_grad_schedule_upload.created_by IS '등록자. 올리거나 고친 관리자의 사번';

-- new_grad_interviewer_group: 평가위원조
CREATE TABLE new_grad_interviewer_group (
  recruitment_id               NUMBER(19) NOT NULL,
  upload_id                    NUMBER(19) NOT NULL,
  interview_kind_code          VARCHAR2(30 CHAR) NOT NULL,
  group_code                   VARCHAR2(30 CHAR) NOT NULL,
  interview_at                 TIMESTAMP,
  version                      NUMBER(10) NOT NULL,
  created_at                   TIMESTAMP NOT NULL,
  created_by                   VARCHAR2(30 CHAR) NOT NULL,
  updated_at                   TIMESTAMP,
  updated_by                   VARCHAR2(30 CHAR),
  CONSTRAINT new_grad_interviewer_group_primary_key PRIMARY KEY (recruitment_id, interview_kind_code, group_code),
  CONSTRAINT new_grad_interviewer_group_interview_kind_check CHECK (interview_kind_code IN ('PERSONALITY', 'JOB'))
);
COMMENT ON TABLE new_grad_interviewer_group IS '평가위원조';
COMMENT ON COLUMN new_grad_interviewer_group.recruitment_id IS '채용 시즌 → new_grad_recruitment.id. 기본 키';
COMMENT ON COLUMN new_grad_interviewer_group.upload_id IS '이 조를 마지막으로 바꾼 올리기 · 고치기 → new_grad_schedule_upload.id';
COMMENT ON COLUMN new_grad_interviewer_group.interview_kind_code IS '면접 종류 코드. PERSONALITY(인성 면접) · JOB(직무 면접). 일정 파일을 넣은 칸이 정한다(파일 안의 열이 아니다. 2026-12-03 사용자 결정). 기본 키';
COMMENT ON COLUMN new_grad_interviewer_group.group_code IS '평가위원조 코드. 기본 키. 같은 채용 시즌 · 같은 면접 종류 안에서 겹치지 않는다(인성 A1과 직무 A1은 따로 있다. 다른 시즌은 같은 조 코드를 다시 쓴다)';
COMMENT ON COLUMN new_grad_interviewer_group.interview_at IS '면접일. 날짜만 쓰고 시각은 00:00이다. 면접위원 파일만 들어와 아직 모르면 NULL(2026-12-03 사용자가 권장안대로 정함)';
COMMENT ON COLUMN new_grad_interviewer_group.version IS '고칠 때마다 1씩 늘린다. 두 사람이 같은 조를 함께 고치는 것을 막는다(409 SCHEDULE_CHANGED)';
COMMENT ON COLUMN new_grad_interviewer_group.created_at IS '등록일. 처음 들어온 때';
COMMENT ON COLUMN new_grad_interviewer_group.created_by IS '등록자. 처음 올린 관리자의 사번';
COMMENT ON COLUMN new_grad_interviewer_group.updated_at IS '마지막으로 고친 때';
COMMENT ON COLUMN new_grad_interviewer_group.updated_by IS '마지막으로 고친 관리자의 사번';

-- new_grad_applicant_schedule: 신입 지원자 일정
CREATE TABLE new_grad_applicant_schedule (
  recruitment_id               NUMBER(19) NOT NULL,
  upload_id                    NUMBER(19) NOT NULL,
  interview_kind_code          VARCHAR2(30 CHAR) NOT NULL,
  applicant_number             VARCHAR2(20 CHAR) NOT NULL,
  group_code                   VARCHAR2(30 CHAR) NOT NULL,
  interview_order              NUMBER(5) NOT NULL,
  time_slot                    VARCHAR2(10 CHAR),
  file_applicant_name          VARCHAR2(50 CHAR),
  created_at                   TIMESTAMP NOT NULL,
  created_by                   VARCHAR2(30 CHAR) NOT NULL,
  CONSTRAINT new_grad_applicant_schedule_primary_key PRIMARY KEY (recruitment_id, interview_kind_code, applicant_number),
  CONSTRAINT new_grad_applicant_schedule_group_order_unique UNIQUE (recruitment_id, interview_kind_code, group_code, interview_order),
  CONSTRAINT new_grad_applicant_schedule_interview_kind_check CHECK (interview_kind_code IN ('PERSONALITY', 'JOB')),
  CONSTRAINT new_grad_applicant_schedule_time_slot_check CHECK (time_slot IS NULL OR time_slot IN ('AM', 'PM'))
);
COMMENT ON TABLE new_grad_applicant_schedule IS '신입 지원자 일정';
COMMENT ON COLUMN new_grad_applicant_schedule.recruitment_id IS '채용 시즌 → new_grad_recruitment.id. 기본 키';
COMMENT ON COLUMN new_grad_applicant_schedule.upload_id IS '이 줄을 넣은 올리기 · 고치기 → new_grad_schedule_upload.id';
COMMENT ON COLUMN new_grad_applicant_schedule.interview_kind_code IS '면접 종류 코드. PERSONALITY(인성 면접) · JOB(직무 면접). 일정 파일을 넣은 칸이 정한다(파일 안의 열이 아니다. 2026-12-03 사용자 결정). 기본 키';
COMMENT ON COLUMN new_grad_applicant_schedule.applicant_number IS '접수번호. 기본 키. 같은 채용 시즌 · 같은 면접 종류 안에서 겹치지 않는다(지원자마다 면접 종류별로 한 조. 인성 조와 직무 조가 다를 수 있다)';
COMMENT ON COLUMN new_grad_applicant_schedule.group_code IS '평가위원조 코드';
COMMENT ON COLUMN new_grad_applicant_schedule.interview_order IS '평가조. 조 안의 순번(1부터)';
COMMENT ON COLUMN new_grad_applicant_schedule.time_slot IS '시간. AM(오전) · PM(오후). 저장하고 엑셀로 돌려주기만 하고 화면에는 내지 않는다(2026-11-27 사용자 지시)';
COMMENT ON COLUMN new_grad_applicant_schedule.file_applicant_name IS '일정 파일에 적힌 이름. 신입 기본사항에 그 접수번호가 없을 때만 화면 · 내려받는 엑셀에 쓴다(2026-12-03 사용자가 권장안대로 정함). 조 고치기로 새로 넣은 지원자는 기본사항에서 고르므로 NULL';
COMMENT ON COLUMN new_grad_applicant_schedule.created_at IS '등록일. 넣은 때';
COMMENT ON COLUMN new_grad_applicant_schedule.created_by IS '등록자. 올리거나 고친 관리자의 사번';

-- new_grad_interviewer_schedule: 신입 면접위원 일정
CREATE TABLE new_grad_interviewer_schedule (
  recruitment_id               NUMBER(19) NOT NULL,
  upload_id                    NUMBER(19) NOT NULL,
  interview_kind_code          VARCHAR2(30 CHAR) NOT NULL,
  group_code                   VARCHAR2(30 CHAR) NOT NULL,
  employee_number              VARCHAR2(30 CHAR) NOT NULL,
  knox_id                      VARCHAR2(50 CHAR),
  created_at                   TIMESTAMP NOT NULL,
  created_by                   VARCHAR2(30 CHAR) NOT NULL,
  CONSTRAINT new_grad_interviewer_schedule_primary_key PRIMARY KEY (recruitment_id, interview_kind_code, group_code, employee_number),
  CONSTRAINT new_grad_interviewer_schedule_interview_kind_check CHECK (interview_kind_code IN ('PERSONALITY', 'JOB'))
);
CREATE INDEX new_grad_interviewer_schedule_employee_number_index ON new_grad_interviewer_schedule (employee_number);
COMMENT ON TABLE new_grad_interviewer_schedule IS '신입 면접위원 일정';
COMMENT ON COLUMN new_grad_interviewer_schedule.recruitment_id IS '채용 시즌 → new_grad_recruitment.id. 기본 키';
COMMENT ON COLUMN new_grad_interviewer_schedule.upload_id IS '이 줄을 넣은 올리기 · 고치기 → new_grad_schedule_upload.id';
COMMENT ON COLUMN new_grad_interviewer_schedule.interview_kind_code IS '면접 종류 코드. PERSONALITY(인성 면접) · JOB(직무 면접). 일정 파일을 넣은 칸이 정한다(파일 안의 열이 아니다. 2026-12-03 사용자 결정). 기본 키';
COMMENT ON COLUMN new_grad_interviewer_schedule.group_code IS '평가위원조 코드. 기본 키';
COMMENT ON COLUMN new_grad_interviewer_schedule.employee_number IS '사번 → 사내 유저 표. 기본 키';
COMMENT ON COLUMN new_grad_interviewer_schedule.knox_id IS '녹스아이디';
COMMENT ON COLUMN new_grad_interviewer_schedule.created_at IS '등록일. 넣은 때';
COMMENT ON COLUMN new_grad_interviewer_schedule.created_by IS '등록자. 올리거나 고친 관리자의 사번';

-- interview_interviewer: 면접 × 면접위원
CREATE TABLE interview_interviewer (
  interview_id                 NUMBER(19) NOT NULL,
  employee_number              VARCHAR2(30 CHAR) NOT NULL,
  assignment_source            VARCHAR2(30 CHAR) NOT NULL,
  created_at                   TIMESTAMP NOT NULL,
  created_by                   VARCHAR2(30 CHAR),
  CONSTRAINT interview_interviewer_primary_key PRIMARY KEY (interview_id, employee_number),
  CONSTRAINT interview_interviewer_assignment_source_check CHECK (assignment_source IN ('NEW_GRAD_SCHEDULE', 'EXPERIENCED_SCHEDULE'))
);
CREATE INDEX interview_interviewer_employee_number_index ON interview_interviewer (employee_number);
COMMENT ON TABLE interview_interviewer IS '면접 × 면접위원';
COMMENT ON COLUMN interview_interviewer.interview_id IS '어느 면접인가 → interview.id';
COMMENT ON COLUMN interview_interviewer.employee_number IS '면접위원의 사번 → 사내 유저 표';
COMMENT ON COLUMN interview_interviewer.assignment_source IS '어디서 채웠나. NEW_GRAD_SCHEDULE(신입 일정) · EXPERIENCED_SCHEDULE(경력 일정)';
COMMENT ON COLUMN interview_interviewer.created_at IS '등록일. 채운 때';
COMMENT ON COLUMN interview_interviewer.created_by IS '등록자. 일정을 올리거나 고치거나 가져온 관리자의 사번';

-- experienced_applicant: 경력 기본사항
CREATE TABLE experienced_applicant (
  applicant_number             VARCHAR2(20 CHAR) NOT NULL,
  name                         VARCHAR2(50 CHAR) NOT NULL,
  sourcing_channel             VARCHAR2(50 CHAR),
  apply_department_code        VARCHAR2(20 CHAR),
  apply_department_name        VARCHAR2(100 CHAR),
  recruiter_code               VARCHAR2(20 CHAR),
  career_type                  VARCHAR2(30 CHAR),
  data_base_at                 TIMESTAMP,
  information_fingerprint      VARCHAR2(64 CHAR) NOT NULL,
  last_received_at             TIMESTAMP NOT NULL,
  information_changed_at       TIMESTAMP,
  created_at                   TIMESTAMP NOT NULL,
  created_by                   VARCHAR2(30 CHAR),
  CONSTRAINT experienced_applicant_primary_key PRIMARY KEY (applicant_number)
);
COMMENT ON TABLE experienced_applicant IS '경력 기본사항';
COMMENT ON COLUMN experienced_applicant.applicant_number IS '지원자ID. 기본 키';
COMMENT ON COLUMN experienced_applicant.name IS '이름';
COMMENT ON COLUMN experienced_applicant.sourcing_channel IS '발굴경로(헤드헌터 · 추천 · 직접지원 등)';
COMMENT ON COLUMN experienced_applicant.apply_department_code IS '지원부서코드';
COMMENT ON COLUMN experienced_applicant.apply_department_name IS '지원부서명';
COMMENT ON COLUMN experienced_applicant.recruiter_code IS '채용담당자코드';
COMMENT ON COLUMN experienced_applicant.career_type IS '경력유형. 유형 코드(applicant_type.applicant_type_code)와 같은 값';
COMMENT ON COLUMN experienced_applicant.data_base_at IS '데이터기준일';
COMMENT ON COLUMN experienced_applicant.information_fingerprint IS '지원자 정보 지문. 기본사항 + 다섯 표의 내용을 합쳐 SHA-256으로 만든 64자';
COMMENT ON COLUMN experienced_applicant.last_received_at IS '마지막으로 받은 때(지문이 같아도 고친다)';
COMMENT ON COLUMN experienced_applicant.information_changed_at IS '지문이 마지막으로 바뀐 때. 처음 받은 뒤 바뀐 적이 없으면 NULL';
COMMENT ON COLUMN experienced_applicant.created_at IS '등록일. 처음 받은 때';
COMMENT ON COLUMN experienced_applicant.created_by IS '등록자. 처음 가져오기를 누른 관리자의 사번';

-- experienced_applicant_education: 경력 학력
CREATE TABLE experienced_applicant_education (
  applicant_number             VARCHAR2(20 CHAR) NOT NULL,
  sequence_number              NUMBER(10) NOT NULL,
  education_level              VARCHAR2(30 CHAR),
  is_final_education           VARCHAR2(1 CHAR),
  is_integrated_phd            VARCHAR2(1 CHAR),
  school_name                  VARCHAR2(100 CHAR),
  school_location              VARCHAR2(100 CHAR),
  major_field                  VARCHAR2(50 CHAR),
  major_name                   VARCHAR2(100 CHAR),
  admission_at                 TIMESTAMP,
  graduation_at                TIMESTAMP,
  graduation_status            VARCHAR2(20 CHAR),
  advisor                      VARCHAR2(50 CHAR),
  lab_name                     VARCHAR2(100 CHAR),
  created_at                   TIMESTAMP NOT NULL,
  created_by                   VARCHAR2(30 CHAR),
  CONSTRAINT experienced_applicant_education_primary_key PRIMARY KEY (applicant_number, sequence_number),
  CONSTRAINT experienced_applicant_education_is_final_education_check CHECK (is_final_education IS NULL OR is_final_education IN ('Y', 'N')),
  CONSTRAINT experienced_applicant_education_is_integrated_phd_check CHECK (is_integrated_phd IS NULL OR is_integrated_phd IN ('Y', 'N'))
);
COMMENT ON TABLE experienced_applicant_education IS '경력 학력';
COMMENT ON COLUMN experienced_applicant_education.applicant_number IS '지원자ID';
COMMENT ON COLUMN experienced_applicant_education.sequence_number IS '순번';
COMMENT ON COLUMN experienced_applicant_education.education_level IS '구분(학사 · 석사 · 박사 등)';
COMMENT ON COLUMN experienced_applicant_education.is_final_education IS '최종학력';
COMMENT ON COLUMN experienced_applicant_education.is_integrated_phd IS '석박사통합';
COMMENT ON COLUMN experienced_applicant_education.school_name IS '학교명';
COMMENT ON COLUMN experienced_applicant_education.school_location IS '소재지';
COMMENT ON COLUMN experienced_applicant_education.major_field IS '전공계열';
COMMENT ON COLUMN experienced_applicant_education.major_name IS '전공';
COMMENT ON COLUMN experienced_applicant_education.admission_at IS '입학일';
COMMENT ON COLUMN experienced_applicant_education.graduation_at IS '졸업일';
COMMENT ON COLUMN experienced_applicant_education.graduation_status IS '졸업여부(졸업 · 수료 · 재학 · 중퇴)';
COMMENT ON COLUMN experienced_applicant_education.advisor IS '지도교수';
COMMENT ON COLUMN experienced_applicant_education.lab_name IS '연구실';
COMMENT ON COLUMN experienced_applicant_education.created_at IS '등록일. 그 줄을 넣은 때';
COMMENT ON COLUMN experienced_applicant_education.created_by IS '등록자. 그때 가져오기를 누른 관리자의 사번';

-- experienced_applicant_work_career: 경력 기업 경력
CREATE TABLE experienced_applicant_work_career (
  applicant_number             VARCHAR2(20 CHAR) NOT NULL,
  sequence_number              NUMBER(10) NOT NULL,
  company_name                 VARCHAR2(100 CHAR),
  is_employed                  VARCHAR2(1 CHAR),
  join_at                      TIMESTAMP,
  leave_at                     TIMESTAMP,
  is_main_career               VARCHAR2(1 CHAR),
  job_title                    VARCHAR2(50 CHAR),
  job_duty                     VARCHAR2(100 CHAR),
  work_country                 VARCHAR2(50 CHAR),
  responsibilities             CLOB,
  created_at                   TIMESTAMP NOT NULL,
  created_by                   VARCHAR2(30 CHAR),
  CONSTRAINT experienced_applicant_work_career_primary_key PRIMARY KEY (applicant_number, sequence_number),
  CONSTRAINT experienced_applicant_work_career_is_employed_check CHECK (is_employed IS NULL OR is_employed IN ('Y', 'N')),
  CONSTRAINT experienced_applicant_work_career_is_main_career_check CHECK (is_main_career IS NULL OR is_main_career IN ('Y', 'N'))
);
COMMENT ON TABLE experienced_applicant_work_career IS '경력 기업 경력';
COMMENT ON COLUMN experienced_applicant_work_career.applicant_number IS '지원자ID';
COMMENT ON COLUMN experienced_applicant_work_career.sequence_number IS '순번';
COMMENT ON COLUMN experienced_applicant_work_career.company_name IS '기업명';
COMMENT ON COLUMN experienced_applicant_work_career.is_employed IS '재직여부';
COMMENT ON COLUMN experienced_applicant_work_career.join_at IS '입사일';
COMMENT ON COLUMN experienced_applicant_work_career.leave_at IS '퇴사일. 재직 중이면 NULL';
COMMENT ON COLUMN experienced_applicant_work_career.is_main_career IS '대표경력';
COMMENT ON COLUMN experienced_applicant_work_career.job_title IS '직책';
COMMENT ON COLUMN experienced_applicant_work_career.job_duty IS '직무';
COMMENT ON COLUMN experienced_applicant_work_career.work_country IS '근무국가';
COMMENT ON COLUMN experienced_applicant_work_career.responsibilities IS '담당업무';
COMMENT ON COLUMN experienced_applicant_work_career.created_at IS '등록일. 그 줄을 넣은 때';
COMMENT ON COLUMN experienced_applicant_work_career.created_by IS '등록자. 그때 가져오기를 누른 관리자의 사번';

-- experienced_applicant_research_career: 경력 연구 경력
CREATE TABLE experienced_applicant_research_career (
  applicant_number             VARCHAR2(20 CHAR) NOT NULL,
  sequence_number              NUMBER(10) NOT NULL,
  research_organization        VARCHAR2(100 CHAR),
  start_at                     TIMESTAMP,
  end_at                       TIMESTAMP,
  research_title               VARCHAR2(300 CHAR),
  research_detail              CLOB,
  created_at                   TIMESTAMP NOT NULL,
  created_by                   VARCHAR2(30 CHAR),
  CONSTRAINT experienced_applicant_research_career_primary_key PRIMARY KEY (applicant_number, sequence_number)
);
COMMENT ON TABLE experienced_applicant_research_career IS '경력 연구 경력';
COMMENT ON COLUMN experienced_applicant_research_career.applicant_number IS '지원자ID';
COMMENT ON COLUMN experienced_applicant_research_career.sequence_number IS '순번';
COMMENT ON COLUMN experienced_applicant_research_career.research_organization IS '연구기관';
COMMENT ON COLUMN experienced_applicant_research_career.start_at IS '시작일';
COMMENT ON COLUMN experienced_applicant_research_career.end_at IS '종료일(받은 날 그대로)';
COMMENT ON COLUMN experienced_applicant_research_career.research_title IS '연구제목';
COMMENT ON COLUMN experienced_applicant_research_career.research_detail IS '연구내용';
COMMENT ON COLUMN experienced_applicant_research_career.created_at IS '등록일. 그 줄을 넣은 때';
COMMENT ON COLUMN experienced_applicant_research_career.created_by IS '등록자. 그때 가져오기를 누른 관리자의 사번';

-- experienced_applicant_language_certificate: 경력 어학 · 자격
CREATE TABLE experienced_applicant_language_certificate (
  applicant_number             VARCHAR2(20 CHAR) NOT NULL,
  sequence_number              NUMBER(10) NOT NULL,
  category                     VARCHAR2(20 CHAR),
  certificate_name             VARCHAR2(100 CHAR),
  language                     VARCHAR2(30 CHAR),
  grade_score                  VARCHAR2(30 CHAR),
  created_at                   TIMESTAMP NOT NULL,
  created_by                   VARCHAR2(30 CHAR),
  CONSTRAINT experienced_applicant_language_certificate_primary_key PRIMARY KEY (applicant_number, sequence_number)
);
COMMENT ON TABLE experienced_applicant_language_certificate IS '경력 어학 · 자격';
COMMENT ON COLUMN experienced_applicant_language_certificate.applicant_number IS '지원자ID';
COMMENT ON COLUMN experienced_applicant_language_certificate.sequence_number IS '순번. 받은 구조에 없어 받은 목록의 순서대로 1부터 매긴다';
COMMENT ON COLUMN experienced_applicant_language_certificate.category IS '구분(어학 · 자격증)';
COMMENT ON COLUMN experienced_applicant_language_certificate.certificate_name IS '종류(TOEIC, OPIc 등)';
COMMENT ON COLUMN experienced_applicant_language_certificate.language IS '언어';
COMMENT ON COLUMN experienced_applicant_language_certificate.grade_score IS '등급점수(등급 · 점수 섞임. 예: 900 / IH)';
COMMENT ON COLUMN experienced_applicant_language_certificate.created_at IS '등록일. 그 줄을 넣은 때';
COMMENT ON COLUMN experienced_applicant_language_certificate.created_by IS '등록자. 그때 가져오기를 누른 관리자의 사번';

-- experienced_applicant_activity: 경력 활동
CREATE TABLE experienced_applicant_activity (
  applicant_number             VARCHAR2(20 CHAR) NOT NULL,
  sequence_number              NUMBER(10) NOT NULL,
  activity_type                VARCHAR2(30 CHAR),
  activity_name                VARCHAR2(200 CHAR),
  start_at                     TIMESTAMP,
  end_at                       TIMESTAMP,
  activity_detail              CLOB,
  created_at                   TIMESTAMP NOT NULL,
  created_by                   VARCHAR2(30 CHAR),
  CONSTRAINT experienced_applicant_activity_primary_key PRIMARY KEY (applicant_number, sequence_number)
);
COMMENT ON TABLE experienced_applicant_activity IS '경력 활동';
COMMENT ON COLUMN experienced_applicant_activity.applicant_number IS '지원자ID';
COMMENT ON COLUMN experienced_applicant_activity.sequence_number IS '순번';
COMMENT ON COLUMN experienced_applicant_activity.activity_type IS '활동구분(면담 · 지원활동 등)';
COMMENT ON COLUMN experienced_applicant_activity.activity_name IS '활동명';
COMMENT ON COLUMN experienced_applicant_activity.start_at IS '활동기간 시작';
COMMENT ON COLUMN experienced_applicant_activity.end_at IS '활동기간 종료(받은 날 그대로)';
COMMENT ON COLUMN experienced_applicant_activity.activity_detail IS '활동내용';
COMMENT ON COLUMN experienced_applicant_activity.created_at IS '등록일. 그 줄을 넣은 때';
COMMENT ON COLUMN experienced_applicant_activity.created_by IS '등록자. 그때 가져오기를 누른 관리자의 사번';

-- experienced_applicant_attachment: 경력 첨부파일
CREATE SEQUENCE experienced_applicant_attachment_sequence START WITH 1 INCREMENT BY 50;
CREATE TABLE experienced_applicant_attachment (
  id                           NUMBER(19) DEFAULT experienced_applicant_attachment_sequence.NEXTVAL NOT NULL,
  applicant_number             VARCHAR2(20 CHAR) NOT NULL,
  sequence_number              NUMBER(10) NOT NULL,
  document_type                VARCHAR2(30 CHAR),
  file_name                    VARCHAR2(255 CHAR) NOT NULL,
  file_size                    NUMBER(19),
  file_kind                    VARCHAR2(20 CHAR) NOT NULL,
  file_fingerprint             VARCHAR2(64 CHAR) NOT NULL,
  storage_path                 VARCHAR2(500 CHAR) NOT NULL,
  extraction_status            VARCHAR2(20 CHAR) NOT NULL,
  extraction_method            VARCHAR2(10 CHAR),
  extracted_character_count    NUMBER(10),
  extracted_text               CLOB,
  extraction_failure_reason    VARCHAR2(1000 CHAR),
  extraction_round             NUMBER(5) NOT NULL,
  extracted_at                 TIMESTAMP,
  extracted_by                 VARCHAR2(30 CHAR),
  created_at                   TIMESTAMP NOT NULL,
  created_by                   VARCHAR2(30 CHAR),
  CONSTRAINT experienced_applicant_attachment_primary_key PRIMARY KEY (id),
  CONSTRAINT experienced_applicant_attachment_sequence_unique UNIQUE (applicant_number, sequence_number),
  CONSTRAINT experienced_applicant_attachment_file_kind_check CHECK (file_kind IN ('WORD', 'PPT', 'PDF', 'IMAGE', 'OTHER')),
  CONSTRAINT experienced_applicant_attachment_extraction_status_check CHECK (extraction_status IN ('RUNNING', 'OK', 'LOW', 'FAILED')),
  CONSTRAINT experienced_applicant_attachment_extraction_method_check CHECK (extraction_method IS NULL OR extraction_method IN ('TEXT', 'OCR')),
  CONSTRAINT experienced_applicant_attachment_extraction_round_check CHECK (extraction_round >= 1)
);
COMMENT ON TABLE experienced_applicant_attachment IS '경력 첨부파일';
COMMENT ON COLUMN experienced_applicant_attachment.id IS '기본 키. 표의 시퀀스(표_sequence)로 매긴다';
COMMENT ON COLUMN experienced_applicant_attachment.applicant_number IS '지원자ID';
COMMENT ON COLUMN experienced_applicant_attachment.sequence_number IS '순번';
COMMENT ON COLUMN experienced_applicant_attachment.document_type IS '문서유형(이력서 · 경력기술서 · 포트폴리오 등)';
COMMENT ON COLUMN experienced_applicant_attachment.file_name IS '파일명';
COMMENT ON COLUMN experienced_applicant_attachment.file_size IS '파일크기(byte)';
COMMENT ON COLUMN experienced_applicant_attachment.file_kind IS '원본 형식. WORD · PPT · PDF · IMAGE · OTHER(파일 이름의 확장자로 정한다)';
COMMENT ON COLUMN experienced_applicant_attachment.file_fingerprint IS '파일 지문. 원본 파일 내용의 SHA-256 64자';
COMMENT ON COLUMN experienced_applicant_attachment.storage_path IS '파일 저장소 안의 원본 위치';
COMMENT ON COLUMN experienced_applicant_attachment.extraction_status IS '추출 결과. RUNNING(추출 중) · OK(정상) · LOW(글자 적음) · FAILED(실패)';
COMMENT ON COLUMN experienced_applicant_attachment.extraction_method IS '추출 방법. TEXT(텍스트 추출) · OCR. 추출을 시작하기 전에는 NULL';
COMMENT ON COLUMN experienced_applicant_attachment.extracted_character_count IS '뽑힌 글자 수';
COMMENT ON COLUMN experienced_applicant_attachment.extracted_text IS '뽑힌 글. 사람이 고치지 않는다(2026-11-27 사용자 결정)';
COMMENT ON COLUMN experienced_applicant_attachment.extraction_failure_reason IS '실패 · 글자 적음의 까닭';
COMMENT ON COLUMN experienced_applicant_attachment.extraction_round IS '추출 회차. 처음 1, 다시 추출할 때마다 1씩 늘린다';
COMMENT ON COLUMN experienced_applicant_attachment.extracted_at IS '마지막 추출이 끝난 때';
COMMENT ON COLUMN experienced_applicant_attachment.extracted_by IS '다시 추출을 누른 관리자의 사번. 가져오기에서 저절로 추출했으면 NULL';
COMMENT ON COLUMN experienced_applicant_attachment.created_at IS '등록일. 처음 받은 때';
COMMENT ON COLUMN experienced_applicant_attachment.created_by IS '등록자. 처음 가져오기를 누른 관리자의 사번';

-- pre_interview_report_attachment: 사전 리포트 × 첨부파일
CREATE SEQUENCE pre_interview_report_attachment_sequence START WITH 1 INCREMENT BY 50;
CREATE TABLE pre_interview_report_attachment (
  id                           NUMBER(19) DEFAULT pre_interview_report_attachment_sequence.NEXTVAL NOT NULL,
  pre_interview_report_id      NUMBER(19) NOT NULL,
  attachment_id                NUMBER(19),
  file_name                    VARCHAR2(255 CHAR) NOT NULL,
  usage_status                 VARCHAR2(20 CHAR) NOT NULL,
  used_extraction_round        NUMBER(5),
  created_at                   TIMESTAMP NOT NULL,
  created_by                   VARCHAR2(30 CHAR),
  CONSTRAINT pre_interview_report_attachment_primary_key PRIMARY KEY (id),
  CONSTRAINT pre_interview_report_attachment_usage_status_check CHECK (usage_status IN ('USED', 'FAILED', 'LOW')),
  CONSTRAINT pre_interview_report_attachment_used_round_check CHECK ((usage_status = 'USED' AND used_extraction_round IS NOT NULL) OR (usage_status <> 'USED' AND used_extraction_round IS NULL))
);
CREATE INDEX pre_interview_report_attachment_pre_interview_report_id_index ON pre_interview_report_attachment (pre_interview_report_id);
CREATE INDEX pre_interview_report_attachment_attachment_id_index ON pre_interview_report_attachment (attachment_id);
COMMENT ON TABLE pre_interview_report_attachment IS '사전 리포트 × 첨부파일';
COMMENT ON COLUMN pre_interview_report_attachment.id IS '기본 키. 표의 시퀀스(표_sequence)로 매긴다';
COMMENT ON COLUMN pre_interview_report_attachment.pre_interview_report_id IS '어느 사전 리포트인가 → pre_interview_report.id';
COMMENT ON COLUMN pre_interview_report_attachment.attachment_id IS '어느 첨부파일인가 → experienced_applicant_attachment.id. 그 뒤 파일이 없어졌으면 NULL';
COMMENT ON COLUMN pre_interview_report_attachment.file_name IS '그때의 파일명. 파일이 없어져도 남는다';
COMMENT ON COLUMN pre_interview_report_attachment.usage_status IS '어떻게 썼나. USED(썼다) · FAILED(추출 실패라 빼고 만듦) · LOW(글자 적음이라 빼고 만듦)';
COMMENT ON COLUMN pre_interview_report_attachment.used_extraction_round IS '쓴 추출 회차. 쓰지 못했으면 NULL';
COMMENT ON COLUMN pre_interview_report_attachment.created_at IS '등록일. 사전 리포트와 같은 때';
COMMENT ON COLUMN pre_interview_report_attachment.created_by IS '등록자. 사전 리포트와 같은 사람';

-- experienced_applicant_import: 경력 지원자 정보를 가져온 기록
CREATE SEQUENCE experienced_applicant_import_sequence START WITH 1 INCREMENT BY 50;
CREATE TABLE experienced_applicant_import (
  id                           NUMBER(19) DEFAULT experienced_applicant_import_sequence.NEXTVAL NOT NULL,
  import_status                VARCHAR2(20 CHAR) NOT NULL,
  failure_reason               VARCHAR2(1000 CHAR),
  received_applicant_count     NUMBER(10),
  new_applicant_count          NUMBER(10),
  changed_applicant_count      NUMBER(10),
  unchanged_applicant_count    NUMBER(10),
  removed_applicant_count      NUMBER(10),
  locked_applicant_count       NUMBER(10),
  changed_attachment_count     NUMBER(10),
  received_schedule_count      NUMBER(10),
  schedule_alert_count         NUMBER(10),
  finished_at                  TIMESTAMP,
  created_at                   TIMESTAMP NOT NULL,
  created_by                   VARCHAR2(30 CHAR),
  CONSTRAINT experienced_applicant_import_primary_key PRIMARY KEY (id),
  CONSTRAINT experienced_applicant_import_import_status_check CHECK (import_status IN ('RUNNING', 'SUCCEEDED', 'FAILED'))
);
CREATE INDEX experienced_applicant_import_created_at_index ON experienced_applicant_import (created_at);
COMMENT ON TABLE experienced_applicant_import IS '경력 지원자 정보를 가져온 기록';
COMMENT ON COLUMN experienced_applicant_import.id IS '기본 키. 표의 시퀀스(표_sequence)로 매긴다';
COMMENT ON COLUMN experienced_applicant_import.import_status IS '결과. RUNNING(가져오는 중) · SUCCEEDED(성공) · FAILED(실패)';
COMMENT ON COLUMN experienced_applicant_import.failure_reason IS '실패한 까닭(채용 시스템이 응답하지 않음 등)';
COMMENT ON COLUMN experienced_applicant_import.received_applicant_count IS '받은 지원자 수';
COMMENT ON COLUMN experienced_applicant_import.new_applicant_count IS '새로 온 지원자 수';
COMMENT ON COLUMN experienced_applicant_import.changed_applicant_count IS '지원자 정보 지문이 바뀐 지원자 수';
COMMENT ON COLUMN experienced_applicant_import.unchanged_applicant_count IS '그대로인 지원자 수';
COMMENT ON COLUMN experienced_applicant_import.removed_applicant_count IS '이번에 오지 않아 지운 지원자 수';
COMMENT ON COLUMN experienced_applicant_import.locked_applicant_count IS '면접일이 지나 바꾸지 않은 지원자 수';
COMMENT ON COLUMN experienced_applicant_import.changed_attachment_count IS '새로 오거나 지문이 바뀌어 추출하는 첨부파일 수';
COMMENT ON COLUMN experienced_applicant_import.received_schedule_count IS '받은 면접 일정 수(화면 알림 "면접 일정 N건". 2026-12-03 목업과 맞춤)';
COMMENT ON COLUMN experienced_applicant_import.schedule_alert_count IS '면접 일정에서 알린 건수(맞는 면접이 없거나 둘 옴, 3.46)';
COMMENT ON COLUMN experienced_applicant_import.finished_at IS '끝난 때. 가져오는 중이면 NULL';
COMMENT ON COLUMN experienced_applicant_import.created_at IS '등록일. 시작한 때';
COMMENT ON COLUMN experienced_applicant_import.created_by IS '등록자. 가져오기를 누른 관리자의 사번. 예약해서 저절로 돌았으면 NULL';

-- experienced_interview_schedule: 경력 면접 일정
CREATE SEQUENCE experienced_interview_schedule_sequence START WITH 1 INCREMENT BY 50;
CREATE TABLE experienced_interview_schedule (
  id                           NUMBER(19) DEFAULT experienced_interview_schedule_sequence.NEXTVAL NOT NULL,
  schedule_number              VARCHAR2(30 CHAR) NOT NULL,
  applicant_number             VARCHAR2(20 CHAR) NOT NULL,
  interview_kind_code          VARCHAR2(30 CHAR) NOT NULL,
  start_at                     TIMESTAMP NOT NULL,
  end_at                       TIMESTAMP,
  place_name                   VARCHAR2(100 CHAR),
  interview_id                 NUMBER(19),
  match_status                 VARCHAR2(20 CHAR) NOT NULL,
  created_at                   TIMESTAMP NOT NULL,
  created_by                   VARCHAR2(30 CHAR),
  CONSTRAINT experienced_interview_schedule_primary_key PRIMARY KEY (id),
  CONSTRAINT experienced_interview_schedule_schedule_number_unique UNIQUE (schedule_number),
  CONSTRAINT experienced_interview_schedule_interview_id_unique UNIQUE (interview_id),
  CONSTRAINT experienced_interview_schedule_match_status_check CHECK (match_status IN ('MATCHED', 'DUPLICATE', 'UNKNOWN_KIND', 'NO_APPLICANT')),
  CONSTRAINT experienced_interview_schedule_matched_interview_check CHECK ((match_status = 'MATCHED' AND interview_id IS NOT NULL) OR (match_status <> 'MATCHED' AND interview_id IS NULL)),
  CONSTRAINT experienced_interview_schedule_period_check CHECK (end_at IS NULL OR end_at > start_at)
);
CREATE INDEX experienced_interview_schedule_applicant_number_index ON experienced_interview_schedule (applicant_number);
CREATE INDEX experienced_interview_schedule_start_at_index ON experienced_interview_schedule (start_at);
COMMENT ON TABLE experienced_interview_schedule IS '경력 면접 일정';
COMMENT ON COLUMN experienced_interview_schedule.id IS '기본 키. 표의 시퀀스(표_sequence)로 매긴다';
COMMENT ON COLUMN experienced_interview_schedule.schedule_number IS '면접ID. 겹치지 않는다';
COMMENT ON COLUMN experienced_interview_schedule.applicant_number IS '지원자ID';
COMMENT ON COLUMN experienced_interview_schedule.interview_kind_code IS '면접 종류 코드';
COMMENT ON COLUMN experienced_interview_schedule.start_at IS '시작 시각(면접일 포함)';
COMMENT ON COLUMN experienced_interview_schedule.end_at IS '끝 시각(이 시각은 포함하지 않음)';
COMMENT ON COLUMN experienced_interview_schedule.place_name IS '장소';
COMMENT ON COLUMN experienced_interview_schedule.interview_id IS '맞춘 면접 줄 → interview.id. 맞추지 못했으면 NULL';
COMMENT ON COLUMN experienced_interview_schedule.match_status IS '면접 줄과 맞춘 결과(아래 값)';
COMMENT ON COLUMN experienced_interview_schedule.created_at IS '등록일. 그 줄을 넣은 때';
COMMENT ON COLUMN experienced_interview_schedule.created_by IS '등록자. 그때 가져오기를 누른 관리자의 사번';

-- experienced_interview_schedule_interviewer: 경력 면접 일정 × 면접위원
CREATE TABLE experienced_interview_schedule_interviewer (
  schedule_id                  NUMBER(19) NOT NULL,
  employee_number              VARCHAR2(30 CHAR) NOT NULL,
  knox_id                      VARCHAR2(50 CHAR),
  created_at                   TIMESTAMP NOT NULL,
  created_by                   VARCHAR2(30 CHAR),
  CONSTRAINT experienced_interview_schedule_interviewer_primary_key PRIMARY KEY (schedule_id, employee_number)
);
CREATE INDEX experienced_interview_schedule_interviewer_employee_number_index ON experienced_interview_schedule_interviewer (employee_number);
COMMENT ON TABLE experienced_interview_schedule_interviewer IS '경력 면접 일정 × 면접위원';
COMMENT ON COLUMN experienced_interview_schedule_interviewer.schedule_id IS '어느 일정인가 → experienced_interview_schedule.id';
COMMENT ON COLUMN experienced_interview_schedule_interviewer.employee_number IS '사번 → 사내 유저 표';
COMMENT ON COLUMN experienced_interview_schedule_interviewer.knox_id IS '녹스아이디';
COMMENT ON COLUMN experienced_interview_schedule_interviewer.created_at IS '등록일. 그 줄을 넣은 때';
COMMENT ON COLUMN experienced_interview_schedule_interviewer.created_by IS '등록자. 그때 가져오기를 누른 관리자의 사번';

-- interview_session: 면접 방
CREATE SEQUENCE interview_session_sequence START WITH 1 INCREMENT BY 50;
CREATE TABLE interview_session (
  id                           NUMBER(19) DEFAULT interview_session_sequence.NEXTVAL NOT NULL,
  interview_id                 NUMBER(19) NOT NULL,
  session_status               VARCHAR2(20 CHAR) NOT NULL,
  main_interviewer_employee_number VARCHAR2(30 CHAR),
  speech_recognition_model_name VARCHAR2(100 CHAR),
  started_at                   TIMESTAMP,
  started_by                   VARCHAR2(30 CHAR),
  ended_at                     TIMESTAMP,
  ended_by                     VARCHAR2(30 CHAR),
  created_at                   TIMESTAMP NOT NULL,
  created_by                   VARCHAR2(30 CHAR) NOT NULL,
  CONSTRAINT interview_session_primary_key PRIMARY KEY (id),
  CONSTRAINT interview_session_interview_id_unique UNIQUE (interview_id),
  CONSTRAINT interview_session_session_status_check CHECK (session_status IN ('CREATED', 'LIVE', 'ENDED')),
  CONSTRAINT interview_session_started_check CHECK (started_at IS NOT NULL OR session_status = 'CREATED'),
  CONSTRAINT interview_session_ended_check CHECK (ended_at IS NOT NULL OR session_status <> 'ENDED')
);
COMMENT ON TABLE interview_session IS '면접 방';
COMMENT ON COLUMN interview_session.id IS '기본 키';
COMMENT ON COLUMN interview_session.interview_id IS '어느 면접의 방인가 → interview.id. 겹치지 않는다(1 : 0..1)';
COMMENT ON COLUMN interview_session.session_status IS '상태. CREATED(열었지만 시작 전) · LIVE(진행 중) · ENDED(끝남)';
COMMENT ON COLUMN interview_session.main_interviewer_employee_number IS '마이크를 맡은 면접위원(메인 면접위원)의 사번. 면접 AI를 쓰지 않거나 아직 정하지 않았으면 NULL';
COMMENT ON COLUMN interview_session.speech_recognition_model_name IS '받아 적기에 쓴 음성 인식 모델 이름. 면접 AI를 쓰지 않으면 NULL';
COMMENT ON COLUMN interview_session.started_at IS '시작한 때';
COMMENT ON COLUMN interview_session.started_by IS '시작을 누른 면접위원의 사번';
COMMENT ON COLUMN interview_session.ended_at IS '끝낸 때';
COMMENT ON COLUMN interview_session.ended_by IS '끝내기를 누른 면접위원의 사번';
COMMENT ON COLUMN interview_session.created_at IS '등록일. 방을 처음 연 때';
COMMENT ON COLUMN interview_session.created_by IS '등록자. 방을 처음 연 면접위원의 사번';

-- interview_utterance: 받아 적은 말
CREATE SEQUENCE interview_utterance_sequence START WITH 1 INCREMENT BY 50;
CREATE TABLE interview_utterance (
  id                           NUMBER(19) DEFAULT interview_utterance_sequence.NEXTVAL NOT NULL,
  interview_session_id         NUMBER(19) NOT NULL,
  sequence_number              NUMBER(10) NOT NULL,
  speaker                      VARCHAR2(20 CHAR) NOT NULL,
  speaker_method               VARCHAR2(20 CHAR),
  raw_text                     VARCHAR2(1000 CHAR) NOT NULL,
  refined_text                 VARCHAR2(1000 CHAR),
  start_offset_milliseconds    NUMBER(10),
  end_offset_milliseconds      NUMBER(10),
  interview_question_id        NUMBER(19),
  created_at                   TIMESTAMP NOT NULL,
  created_by                   VARCHAR2(30 CHAR),
  updated_at                   TIMESTAMP,
  updated_by                   VARCHAR2(30 CHAR),
  CONSTRAINT interview_utterance_primary_key PRIMARY KEY (id),
  CONSTRAINT interview_utterance_sequence_unique UNIQUE (interview_session_id, sequence_number),
  CONSTRAINT interview_utterance_speaker_check CHECK (speaker IN ('INTERVIEWER', 'CANDIDATE', 'UNKNOWN')),
  CONSTRAINT interview_utterance_speaker_method_check CHECK (speaker_method IS NULL OR speaker_method IN ('MANUAL', 'QUESTION_MATCH', 'RULE', 'LLM', 'CHANNEL'))
);
CREATE INDEX interview_utterance_interview_question_id_index ON interview_utterance (interview_question_id);
COMMENT ON TABLE interview_utterance IS '받아 적은 말';
COMMENT ON COLUMN interview_utterance.id IS '기본 키';
COMMENT ON COLUMN interview_utterance.interview_session_id IS '어느 방의 말인가 → interview_session.id';
COMMENT ON COLUMN interview_utterance.sequence_number IS '방 안의 순번(1부터)';
COMMENT ON COLUMN interview_utterance.speaker IS '말한 사람. INTERVIEWER(면접위원) · CANDIDATE(지원자) · UNKNOWN(미확인)';
COMMENT ON COLUMN interview_utterance.speaker_method IS '말한 사람을 어떻게 알아냈나. MANUAL(사람이 지정) · QUESTION_MATCH(질문과 일치) · RULE(말투 규칙) · LLM(AI 문맥 판정) · CHANNEL(마이크 분리)';
COMMENT ON COLUMN interview_utterance.raw_text IS '받아 적은 그대로의 글';
COMMENT ON COLUMN interview_utterance.refined_text IS '다듬은 글. 다듬기 전이면 NULL';
COMMENT ON COLUMN interview_utterance.start_offset_milliseconds IS '방을 시작한 때부터 말이 시작된 때까지(1/1000초)';
COMMENT ON COLUMN interview_utterance.end_offset_milliseconds IS '방을 시작한 때부터 말이 끝난 때까지(1/1000초)';
COMMENT ON COLUMN interview_utterance.interview_question_id IS '어느 질문에 대한 말인가 → interview_question.id. 모르면 NULL';
COMMENT ON COLUMN interview_utterance.created_at IS '등록일. 받아 적은 때';
COMMENT ON COLUMN interview_utterance.created_by IS '등록자. 시스템이 넣으므로 NULL';
COMMENT ON COLUMN interview_utterance.updated_at IS '면접위원이 말한 사람을 고친 때';
COMMENT ON COLUMN interview_utterance.updated_by IS '말한 사람을 고친 면접위원의 사번';

-- follow_up_recommendation: 실시간 꼬리 질문 추천
CREATE SEQUENCE follow_up_recommendation_sequence START WITH 1 INCREMENT BY 50;
CREATE TABLE follow_up_recommendation (
  id                           NUMBER(19) DEFAULT follow_up_recommendation_sequence.NEXTVAL NOT NULL,
  interview_session_id         NUMBER(19) NOT NULL,
  interview_utterance_id       NUMBER(19),
  interview_question_id        NUMBER(19),
  origin_kind                  VARCHAR2(20 CHAR) NOT NULL,
  prepared_question_id         NUMBER(19),
  recommendation_text          VARCHAR2(1000 CHAR) NOT NULL,
  rationale                    VARCHAR2(500 CHAR),
  agent_recommendation_key     VARCHAR2(50 CHAR),
  created_at                   TIMESTAMP NOT NULL,
  created_by                   VARCHAR2(30 CHAR),
  CONSTRAINT follow_up_recommendation_primary_key PRIMARY KEY (id),
  CONSTRAINT follow_up_recommendation_origin_kind_check CHECK (origin_kind IN ('PREPARED', 'ANSWER')),
  CONSTRAINT follow_up_recommendation_prepared_question_check CHECK ((origin_kind = 'PREPARED' AND prepared_question_id IS NOT NULL) OR (origin_kind = 'ANSWER' AND prepared_question_id IS NULL))
);
CREATE INDEX follow_up_recommendation_interview_session_id_index ON follow_up_recommendation (interview_session_id);
CREATE INDEX follow_up_recommendation_interview_utterance_id_index ON follow_up_recommendation (interview_utterance_id);
CREATE INDEX follow_up_recommendation_interview_question_id_index ON follow_up_recommendation (interview_question_id);
CREATE INDEX follow_up_recommendation_prepared_question_id_index ON follow_up_recommendation (prepared_question_id);
CREATE UNIQUE INDEX follow_up_recommendation_agent_key_unique ON follow_up_recommendation (CASE WHEN agent_recommendation_key IS NOT NULL THEN interview_session_id END, agent_recommendation_key);
COMMENT ON TABLE follow_up_recommendation IS '실시간 꼬리 질문 추천';
COMMENT ON COLUMN follow_up_recommendation.id IS '기본 키';
COMMENT ON COLUMN follow_up_recommendation.interview_session_id IS '어느 방의 추천인가 → interview_session.id';
COMMENT ON COLUMN follow_up_recommendation.interview_utterance_id IS '보고 만든 말 → interview_utterance.id';
COMMENT ON COLUMN follow_up_recommendation.interview_question_id IS '이어 묻는 질문 → interview_question.id. 모르면 NULL';
COMMENT ON COLUMN follow_up_recommendation.origin_kind IS '출처. PREPARED(미리 만든 예상 꼬리 질문을 추천) · ANSWER(답변에서 새로 만듦)';
COMMENT ON COLUMN follow_up_recommendation.prepared_question_id IS '추천한 예상 꼬리 질문 → interview_question.id. PREPARED 일 때만 채운다';
COMMENT ON COLUMN follow_up_recommendation.recommendation_text IS '추천한 질문 글';
COMMENT ON COLUMN follow_up_recommendation.rationale IS '추천한 까닭(예: 판단한 근거의 수치 확인)';
COMMENT ON COLUMN follow_up_recommendation.agent_recommendation_key IS 'Agent가 실시간 이벤트에 붙인 추천 번호(예 f-3-1-0). 화면은 이 번호로 추천을 받고 채택할 때 이 번호로 서버의 줄을 찾는다(2026-12-03. 목업 clientId). Agent가 번호를 주지 않으면 NULL';
COMMENT ON COLUMN follow_up_recommendation.created_at IS '등록일. 추천한 때';
COMMENT ON COLUMN follow_up_recommendation.created_by IS '등록자. 면접위원이 "꼬리 질문 지금 만들기"를 눌렀으면 그 사번, 저절로 추천했으면 NULL';

-- follow_up_adoption: 꼬리 질문 채택
CREATE TABLE follow_up_adoption (
  follow_up_recommendation_id  NUMBER(19) NOT NULL,
  employee_number              VARCHAR2(30 CHAR) NOT NULL,
  adoption_method              VARCHAR2(20 CHAR) NOT NULL,
  created_at                   TIMESTAMP NOT NULL,
  created_by                   VARCHAR2(30 CHAR),
  CONSTRAINT follow_up_adoption_primary_key PRIMARY KEY (follow_up_recommendation_id, employee_number),
  CONSTRAINT follow_up_adoption_adoption_method_check CHECK (adoption_method IN ('CLICK', 'SPOKEN'))
);
CREATE INDEX follow_up_adoption_employee_number_index ON follow_up_adoption (employee_number);
COMMENT ON TABLE follow_up_adoption IS '꼬리 질문 채택';
COMMENT ON COLUMN follow_up_adoption.follow_up_recommendation_id IS '어느 추천인가 → follow_up_recommendation.id';
COMMENT ON COLUMN follow_up_adoption.employee_number IS '채택한 면접위원의 사번';
COMMENT ON COLUMN follow_up_adoption.adoption_method IS '채택 방법. CLICK(눌러서) · SPOKEN(말로 물어 저절로)';
COMMENT ON COLUMN follow_up_adoption.created_at IS '등록일. 채택한 때';
COMMENT ON COLUMN follow_up_adoption.created_by IS '등록자. 눌러서 채택했으면 그 면접위원의 사번, 말로 물어 저절로 채택했으면 NULL';

-- question_asked_mark: 물었음 표시
CREATE SEQUENCE question_asked_mark_sequence START WITH 1 INCREMENT BY 50;
CREATE TABLE question_asked_mark (
  id                           NUMBER(19) DEFAULT question_asked_mark_sequence.NEXTVAL NOT NULL,
  employee_number              VARCHAR2(30 CHAR) NOT NULL,
  interview_question_id        NUMBER(19),
  follow_up_recommendation_id  NUMBER(19),
  asked_at_sequence_number     NUMBER(10),
  created_at                   TIMESTAMP NOT NULL,
  created_by                   VARCHAR2(30 CHAR),
  CONSTRAINT question_asked_mark_primary_key PRIMARY KEY (id),
  CONSTRAINT question_asked_mark_one_target_check CHECK ((interview_question_id IS NOT NULL AND follow_up_recommendation_id IS NULL) OR (interview_question_id IS NULL AND follow_up_recommendation_id IS NOT NULL))
);
CREATE INDEX question_asked_mark_interview_question_id_index ON question_asked_mark (interview_question_id);
CREATE INDEX question_asked_mark_follow_up_recommendation_id_index ON question_asked_mark (follow_up_recommendation_id);
CREATE INDEX question_asked_mark_employee_number_index ON question_asked_mark (employee_number);
CREATE UNIQUE INDEX question_asked_mark_question_unique ON question_asked_mark (CASE WHEN interview_question_id IS NOT NULL THEN employee_number END, interview_question_id);
CREATE UNIQUE INDEX question_asked_mark_recommendation_unique ON question_asked_mark (CASE WHEN follow_up_recommendation_id IS NOT NULL THEN employee_number END, follow_up_recommendation_id);
COMMENT ON TABLE question_asked_mark IS '물었음 표시';
COMMENT ON COLUMN question_asked_mark.id IS '기본 키';
COMMENT ON COLUMN question_asked_mark.employee_number IS '표시한 면접위원의 사번';
COMMENT ON COLUMN question_asked_mark.interview_question_id IS '물은 준비된 질문 · 예상 꼬리 질문 → interview_question.id';
COMMENT ON COLUMN question_asked_mark.follow_up_recommendation_id IS '물은 꼬리 질문(답변에서 만든 것) → follow_up_recommendation.id';
COMMENT ON COLUMN question_asked_mark.asked_at_sequence_number IS '표시한 때의 받아 적은 말 순번. 받아 적은 말이 없으면 NULL';
COMMENT ON COLUMN question_asked_mark.created_at IS '등록일. 표시한 때';
COMMENT ON COLUMN question_asked_mark.created_by IS '등록자. 눌러서 표시했으면 그 면접위원의 사번, 말로 물어 저절로 표시했으면 NULL';

-- interviewer_memo: 면접위원 메모
CREATE TABLE interviewer_memo (
  interview_id                 NUMBER(19) NOT NULL,
  employee_number              VARCHAR2(30 CHAR) NOT NULL,
  memo_text                    CLOB,
  created_at                   TIMESTAMP NOT NULL,
  created_by                   VARCHAR2(30 CHAR) NOT NULL,
  updated_at                   TIMESTAMP,
  updated_by                   VARCHAR2(30 CHAR),
  CONSTRAINT interviewer_memo_primary_key PRIMARY KEY (interview_id, employee_number)
);
COMMENT ON TABLE interviewer_memo IS '면접위원 메모';
COMMENT ON COLUMN interviewer_memo.interview_id IS '어느 면접의 메모인가 → interview.id';
COMMENT ON COLUMN interviewer_memo.employee_number IS '쓴 면접위원의 사번';
COMMENT ON COLUMN interviewer_memo.memo_text IS '메모. 다 지우면 NULL';
COMMENT ON COLUMN interviewer_memo.created_at IS '등록일. 처음 저장한 때';
COMMENT ON COLUMN interviewer_memo.created_by IS '등록자. 쓴 면접위원의 사번';
COMMENT ON COLUMN interviewer_memo.updated_at IS '마지막으로 저장한 때';
COMMENT ON COLUMN interviewer_memo.updated_by IS '마지막으로 저장한 사람의 사번(쓴 면접위원)';

-- interview_evaluation: 면접 평가
CREATE SEQUENCE interview_evaluation_sequence START WITH 1 INCREMENT BY 50;
CREATE TABLE interview_evaluation (
  id                           NUMBER(19) DEFAULT interview_evaluation_sequence.NEXTVAL NOT NULL,
  interview_id                 NUMBER(19) NOT NULL,
  employee_number              VARCHAR2(30 CHAR) NOT NULL,
  report_item_id               NUMBER(19),
  report_item_name             VARCHAR2(100 CHAR) NOT NULL,
  report_item_sort_order       NUMBER(10) NOT NULL,
  evaluation_text              VARCHAR2(1000 CHAR) NOT NULL,
  created_at                   TIMESTAMP NOT NULL,
  created_by                   VARCHAR2(30 CHAR) NOT NULL,
  updated_at                   TIMESTAMP,
  updated_by                   VARCHAR2(30 CHAR),
  CONSTRAINT interview_evaluation_primary_key PRIMARY KEY (id)
);
CREATE INDEX interview_evaluation_interview_employee_index ON interview_evaluation (interview_id, employee_number);
CREATE INDEX interview_evaluation_report_item_id_index ON interview_evaluation (report_item_id);
CREATE UNIQUE INDEX interview_evaluation_item_unique ON interview_evaluation (CASE WHEN report_item_id IS NOT NULL THEN interview_id END, CASE WHEN report_item_id IS NOT NULL THEN employee_number END, report_item_id);
COMMENT ON TABLE interview_evaluation IS '면접 평가';
COMMENT ON COLUMN interview_evaluation.id IS '기본 키. 표의 시퀀스(표_sequence)로 매긴다(리포트 항목이 지워지면 아래 키에 NULL이 생겨 받은 키로 쓸 수 없다)';
COMMENT ON COLUMN interview_evaluation.interview_id IS '어느 면접의 평가인가 → interview.id';
COMMENT ON COLUMN interview_evaluation.employee_number IS '적은 면접위원의 사번';
COMMENT ON COLUMN interview_evaluation.report_item_id IS '어느 리포트 항목의 평가인가 → report_item.id. 관리자가 그 항목을 지우면 NULL';
COMMENT ON COLUMN interview_evaluation.report_item_name IS '처음 적은 때의 리포트 항목 이름. 항목을 지워도 지난 평가를 이 이름으로 보인다';
COMMENT ON COLUMN interview_evaluation.report_item_sort_order IS '처음 적은 때의 리포트 항목 순서. 지운 항목의 평가를 늘어놓을 때 쓴다';
COMMENT ON COLUMN interview_evaluation.evaluation_text IS '평가 글(목업과 같이 1,000자까지)';
COMMENT ON COLUMN interview_evaluation.created_at IS '등록일. 처음 저장한 때';
COMMENT ON COLUMN interview_evaluation.created_by IS '등록자. 적은 면접위원의 사번';
COMMENT ON COLUMN interview_evaluation.updated_at IS '마지막으로 고친 때';
COMMENT ON COLUMN interview_evaluation.updated_by IS '마지막으로 고친 사람의 사번(적은 면접위원)';

-- interview_report: AI 리포트
CREATE TABLE interview_report (
  interview_id                 NUMBER(19) NOT NULL,
  report_status                VARCHAR2(20 CHAR) NOT NULL,
  content                      CLOB,
  referenced_question_count    NUMBER(5),
  ai_model_name                VARCHAR2(100 CHAR),
  attempt_count                NUMBER(3) NOT NULL,
  next_attempt_at              TIMESTAMP,
  failure_reason               VARCHAR2(1000 CHAR),
  skip_reason                  VARCHAR2(30 CHAR),
  generated_at                 TIMESTAMP,
  created_at                   TIMESTAMP NOT NULL,
  created_by                   VARCHAR2(30 CHAR),
  CONSTRAINT interview_report_primary_key PRIMARY KEY (interview_id),
  CONSTRAINT interview_report_report_status_check CHECK (report_status IN ('PENDING', 'RUNNING', 'RETRY', 'SUCCEEDED', 'FAILED', 'SKIPPED')),
  CONSTRAINT interview_report_attempt_count_check CHECK (attempt_count >= 0),
  CONSTRAINT interview_report_retry_check CHECK (report_status <> 'RETRY' OR next_attempt_at IS NOT NULL),
  CONSTRAINT interview_report_skip_reason_check CHECK ((report_status = 'SKIPPED' AND skip_reason IN ('NO_AGENT', 'AGENT_OFF', 'LIVE_OFF')) OR (report_status <> 'SKIPPED' AND skip_reason IS NULL))
);
CREATE INDEX interview_report_report_status_index ON interview_report (report_status, next_attempt_at);
COMMENT ON TABLE interview_report IS 'AI 리포트';
COMMENT ON COLUMN interview_report.interview_id IS '기본 키. 어느 면접의 리포트인가 → interview.id(1 : 0..1)';
COMMENT ON COLUMN interview_report.report_status IS '상태(3.49의 4번 여섯 값)';
COMMENT ON COLUMN interview_report.content IS '리포트 전체. 한 줄 제목 · 전체 의견 · 리포트 항목마다의 잘 드러남 · 미흡 · 확인 안 됨 · 인용을 JSON 하나로 담는다(아래). 만들기 전이면 NULL';
COMMENT ON COLUMN interview_report.referenced_question_count IS '참고한 질문 수(모든 면접위원의 질문에서 같은 질문 유형은 하나로 센다)';
COMMENT ON COLUMN interview_report.ai_model_name IS '만들 때 쓴 AI 모델 이름';
COMMENT ON COLUMN interview_report.attempt_count IS '시도한 횟수. 처음 0';
COMMENT ON COLUMN interview_report.next_attempt_at IS '다음에 다시 시도할 때. RETRY 일 때만 채운다';
COMMENT ON COLUMN interview_report.failure_reason IS '마지막 실패 까닭';
COMMENT ON COLUMN interview_report.skip_reason IS '만들지 않은 까닭. SKIPPED 일 때만 채운다: NO_AGENT(맞는 에이전트 없음) · AGENT_OFF(에이전트 사용 여부 N) · LIVE_OFF(면접 AI 사용 여부 N이라 녹음하지 않음). 그때의 설정으로 정해 남긴다(나중에 설정을 바꿔도 남게. 2026-12-03 목업과 맞춤)';
COMMENT ON COLUMN interview_report.generated_at IS '다 만든 때';
COMMENT ON COLUMN interview_report.created_at IS '등록일. 면접 방이 끝나 넣은 때';
COMMENT ON COLUMN interview_report.created_by IS '등록자. 시스템이 넣으므로 NULL';

-- mail_delivery: 메일 발송
CREATE TABLE mail_delivery (
  interview_report_id          NUMBER(19) NOT NULL,
  employee_number              VARCHAR2(30 CHAR) NOT NULL,
  delivery_status              VARCHAR2(20 CHAR) NOT NULL,
  recipient_email              VARCHAR2(200 CHAR),
  attempt_count                NUMBER(3) NOT NULL,
  next_attempt_at              TIMESTAMP,
  failure_reason               VARCHAR2(1000 CHAR),
  sent_at                      TIMESTAMP,
  created_at                   TIMESTAMP NOT NULL,
  created_by                   VARCHAR2(30 CHAR),
  CONSTRAINT mail_delivery_primary_key PRIMARY KEY (interview_report_id, employee_number),
  CONSTRAINT mail_delivery_delivery_status_check CHECK (delivery_status IN ('PENDING', 'RUNNING', 'RETRY', 'SUCCEEDED', 'FAILED', 'SKIPPED')),
  CONSTRAINT mail_delivery_attempt_count_check CHECK (attempt_count >= 0),
  CONSTRAINT mail_delivery_retry_check CHECK (delivery_status <> 'RETRY' OR next_attempt_at IS NOT NULL)
);
CREATE INDEX mail_delivery_delivery_status_index ON mail_delivery (delivery_status, next_attempt_at);
CREATE INDEX mail_delivery_employee_number_index ON mail_delivery (employee_number);
COMMENT ON TABLE mail_delivery IS '메일 발송';
COMMENT ON COLUMN mail_delivery.interview_report_id IS '어느 리포트의 메일인가 → interview_report.interview_id(리포트의 기본 키 = 면접 번호)';
COMMENT ON COLUMN mail_delivery.employee_number IS '받는 면접위원의 사번';
COMMENT ON COLUMN mail_delivery.delivery_status IS '상태(3.49의 4번 여섯 값)';
COMMENT ON COLUMN mail_delivery.recipient_email IS '보낸 주소. 보낼 때 사내 유저 표에서 읽어 남긴다';
COMMENT ON COLUMN mail_delivery.attempt_count IS '시도한 횟수. 처음 0';
COMMENT ON COLUMN mail_delivery.next_attempt_at IS '다음에 다시 시도할 때. RETRY 일 때만 채운다';
COMMENT ON COLUMN mail_delivery.failure_reason IS '마지막 실패 까닭(예: 받는 사람의 메일 주소를 찾을 수 없습니다)';
COMMENT ON COLUMN mail_delivery.sent_at IS '보낸 때';
COMMENT ON COLUMN mail_delivery.created_at IS '등록일. 넣은 때';
COMMENT ON COLUMN mail_delivery.created_by IS '등록자. 시스템이 넣으므로 NULL';

-- common_code_group: 코드 그룹
CREATE TABLE common_code_group (
  group_code                   VARCHAR2(30 CHAR) NOT NULL,
  group_name                   VARCHAR2(100 CHAR) NOT NULL,
  description                  VARCHAR2(1000 CHAR),
  sort_order                   NUMBER(10) NOT NULL,
  created_at                   TIMESTAMP NOT NULL,
  created_by                   VARCHAR2(30 CHAR),
  CONSTRAINT common_code_group_primary_key PRIMARY KEY (group_code),
  CONSTRAINT common_code_group_group_name_unique UNIQUE (group_name)
);
COMMENT ON TABLE common_code_group IS '코드 그룹';
COMMENT ON COLUMN common_code_group.group_code IS '기본 키. 그룹 코드. 영문 대문자로 시작하고 영문 대문자 · 숫자 · 밑줄만 쓴다(예: QUESTION_RESULT). 관리자가 그룹을 더할 때 적는다. 정한 뒤에는 바꾸지 않는다';
COMMENT ON COLUMN common_code_group.group_name IS '그룹 이름(예: 질문 생성 결과). 겹치지 않는다';
COMMENT ON COLUMN common_code_group.description IS '어디에 쓰는지. 추가 내용 칸을 쓰는 그룹은 칸마다 무엇을 적는지도 여기에 적는다';
COMMENT ON COLUMN common_code_group.sort_order IS '목록에 보이는 순서. 화면에서 더한 그룹은 맨 아래';
COMMENT ON COLUMN common_code_group.created_at IS '등록일';
COMMENT ON COLUMN common_code_group.created_by IS '등록자. 화면에서 그룹을 더한 관리자의 사번. 설치 · 배포할 때 넣은 줄은 NULL';

-- common_code: 코드
CREATE TABLE common_code (
  group_code                   VARCHAR2(30 CHAR) NOT NULL,
  code                         VARCHAR2(30 CHAR) NOT NULL,
  code_name                    VARCHAR2(100 CHAR) NOT NULL,
  description                  VARCHAR2(1000 CHAR),
  extra_value_1                VARCHAR2(1000 CHAR),
  extra_value_2                VARCHAR2(1000 CHAR),
  extra_value_3                VARCHAR2(1000 CHAR),
  badge_tone                   VARCHAR2(20 CHAR),
  sort_order                   NUMBER(10) NOT NULL,
  is_enabled                   VARCHAR2(1 CHAR) NOT NULL,
  created_at                   TIMESTAMP NOT NULL,
  created_by                   VARCHAR2(30 CHAR),
  updated_at                   TIMESTAMP,
  updated_by                   VARCHAR2(30 CHAR),
  CONSTRAINT common_code_primary_key PRIMARY KEY (group_code, code),
  CONSTRAINT common_code_code_name_unique UNIQUE (group_code, code_name),
  CONSTRAINT common_code_badge_tone_check CHECK (badge_tone IS NULL OR badge_tone IN ('brand', 'ok', 'warn', 'bad', 'live', 'idle', 'neutral')),
  CONSTRAINT common_code_is_enabled_check CHECK (is_enabled IN ('Y', 'N'))
);
COMMENT ON TABLE common_code IS '코드';
COMMENT ON COLUMN common_code.group_code IS '어느 그룹인지. common_code_group 의 group_code';
COMMENT ON COLUMN common_code.code IS '코드 값. 다른 표에 저장되는 값(예: FALLBACK). 관리자가 코드를 더할 때 적는다. 영문 대문자나 숫자로 시작하고 영문 대문자 · 숫자 · 밑줄만 쓴다. 정한 뒤에는 바꾸지 않는다';
COMMENT ON COLUMN common_code.code_name IS '화면에 보이는 이름(예: 대체 질문). 그룹 안에서 겹치지 않는다';
COMMENT ON COLUMN common_code.description IS '어떤 때 쓰는지';
COMMENT ON COLUMN common_code.extra_value_1 IS '추가 내용 1. 코드마다 더 적어 두는 값. 무엇을 적는지는 그룹의 설명을 따른다. 쓰지 않으면 NULL';
COMMENT ON COLUMN common_code.extra_value_2 IS '추가 내용 2';
COMMENT ON COLUMN common_code.extra_value_3 IS '추가 내용 3';
COMMENT ON COLUMN common_code.badge_tone IS '배지의 점 색. brand · ok · warn · bad · live · idle · neutral. NULL이면 배지 없이 글자만 보인다';
COMMENT ON COLUMN common_code.sort_order IS '그룹 안의 순서. 1부터';
COMMENT ON COLUMN common_code.is_enabled IS '사용 여부. N 이면 새로 고를 수 없다. 이미 저장된 값의 이름은 그대로 보인다';
COMMENT ON COLUMN common_code.created_at IS '등록일';
COMMENT ON COLUMN common_code.created_by IS '등록자. 화면에서 코드를 더한 관리자의 사번. 설치 · 배포할 때 넣은 줄은 NULL';
COMMENT ON COLUMN common_code.updated_at IS '마지막으로 고친 때';
COMMENT ON COLUMN common_code.updated_by IS '마지막으로 고친 사람의 사번';

-- 외래 키(우리 표끼리)
ALTER TABLE permission_assignment ADD CONSTRAINT permission_assignment_permission_id_foreign_key FOREIGN KEY (permission_id) REFERENCES permission(id);
ALTER TABLE new_grad_applicant_upload ADD CONSTRAINT new_grad_applicant_upload_recruitment_id_foreign_key FOREIGN KEY (recruitment_id) REFERENCES new_grad_recruitment(id);
ALTER TABLE new_grad_applicant ADD CONSTRAINT new_grad_applicant_recruitment_id_foreign_key FOREIGN KEY (recruitment_id) REFERENCES new_grad_recruitment(id);
ALTER TABLE new_grad_applicant ADD CONSTRAINT new_grad_applicant_upload_id_foreign_key FOREIGN KEY (upload_id) REFERENCES new_grad_applicant_upload(id);
ALTER TABLE new_grad_applicant_education ADD CONSTRAINT new_grad_applicant_education_recruitment_id_foreign_key FOREIGN KEY (recruitment_id) REFERENCES new_grad_recruitment(id);
ALTER TABLE new_grad_applicant_education ADD CONSTRAINT new_grad_applicant_education_upload_id_foreign_key FOREIGN KEY (upload_id) REFERENCES new_grad_applicant_upload(id);
ALTER TABLE new_grad_applicant_course ADD CONSTRAINT new_grad_applicant_course_recruitment_id_foreign_key FOREIGN KEY (recruitment_id) REFERENCES new_grad_recruitment(id);
ALTER TABLE new_grad_applicant_course ADD CONSTRAINT new_grad_applicant_course_upload_id_foreign_key FOREIGN KEY (upload_id) REFERENCES new_grad_applicant_upload(id);
ALTER TABLE new_grad_applicant_certificate ADD CONSTRAINT new_grad_applicant_certificate_recruitment_id_foreign_key FOREIGN KEY (recruitment_id) REFERENCES new_grad_recruitment(id);
ALTER TABLE new_grad_applicant_certificate ADD CONSTRAINT new_grad_applicant_certificate_upload_id_foreign_key FOREIGN KEY (upload_id) REFERENCES new_grad_applicant_upload(id);
ALTER TABLE new_grad_applicant_award ADD CONSTRAINT new_grad_applicant_award_recruitment_id_foreign_key FOREIGN KEY (recruitment_id) REFERENCES new_grad_recruitment(id);
ALTER TABLE new_grad_applicant_award ADD CONSTRAINT new_grad_applicant_award_upload_id_foreign_key FOREIGN KEY (upload_id) REFERENCES new_grad_applicant_upload(id);
ALTER TABLE new_grad_applicant_activity ADD CONSTRAINT new_grad_applicant_activity_recruitment_id_foreign_key FOREIGN KEY (recruitment_id) REFERENCES new_grad_recruitment(id);
ALTER TABLE new_grad_applicant_activity ADD CONSTRAINT new_grad_applicant_activity_upload_id_foreign_key FOREIGN KEY (upload_id) REFERENCES new_grad_applicant_upload(id);
ALTER TABLE new_grad_applicant_career ADD CONSTRAINT new_grad_applicant_career_recruitment_id_foreign_key FOREIGN KEY (recruitment_id) REFERENCES new_grad_recruitment(id);
ALTER TABLE new_grad_applicant_career ADD CONSTRAINT new_grad_applicant_career_upload_id_foreign_key FOREIGN KEY (upload_id) REFERENCES new_grad_applicant_upload(id);
ALTER TABLE new_grad_applicant_essay ADD CONSTRAINT new_grad_applicant_essay_recruitment_id_foreign_key FOREIGN KEY (recruitment_id) REFERENCES new_grad_recruitment(id);
ALTER TABLE new_grad_applicant_essay ADD CONSTRAINT new_grad_applicant_essay_upload_id_foreign_key FOREIGN KEY (upload_id) REFERENCES new_grad_applicant_upload(id);
ALTER TABLE interview_kind ADD CONSTRAINT interview_kind_applicant_type_id_foreign_key FOREIGN KEY (applicant_type_id) REFERENCES applicant_type(id);
ALTER TABLE question_generation_setting ADD CONSTRAINT question_generation_setting_interview_kind_id_foreign_key FOREIGN KEY (interview_kind_id) REFERENCES interview_kind(id);
ALTER TABLE question_type ADD CONSTRAINT question_type_question_generation_setting_id_foreign_key FOREIGN KEY (question_generation_setting_id) REFERENCES question_generation_setting(interview_kind_id);
ALTER TABLE follow_up_setting ADD CONSTRAINT follow_up_setting_interview_kind_id_foreign_key FOREIGN KEY (interview_kind_id) REFERENCES interview_kind(id);
ALTER TABLE report_setting ADD CONSTRAINT report_setting_interview_kind_id_foreign_key FOREIGN KEY (interview_kind_id) REFERENCES interview_kind(id);
ALTER TABLE report_item ADD CONSTRAINT report_item_report_setting_id_foreign_key FOREIGN KEY (report_setting_id) REFERENCES report_setting(interview_kind_id);
ALTER TABLE applicant ADD CONSTRAINT applicant_applicant_type_id_foreign_key FOREIGN KEY (applicant_type_id) REFERENCES applicant_type(id);
ALTER TABLE applicant ADD CONSTRAINT applicant_new_grad_recruitment_id_foreign_key FOREIGN KEY (new_grad_recruitment_id) REFERENCES new_grad_recruitment(id);
ALTER TABLE interview ADD CONSTRAINT interview_applicant_id_foreign_key FOREIGN KEY (applicant_id) REFERENCES applicant(id);
ALTER TABLE interview ADD CONSTRAINT interview_interview_kind_id_foreign_key FOREIGN KEY (interview_kind_id) REFERENCES interview_kind(id);
ALTER TABLE pre_interview_report ADD CONSTRAINT pre_interview_report_applicant_id_foreign_key FOREIGN KEY (applicant_id) REFERENCES applicant(id);
ALTER TABLE interview_question_set ADD CONSTRAINT interview_question_set_interview_id_foreign_key FOREIGN KEY (interview_id) REFERENCES interview(id);
ALTER TABLE interview_question_set ADD CONSTRAINT interview_question_set_persona_id_foreign_key FOREIGN KEY (persona_id) REFERENCES persona(id);
ALTER TABLE interview_question_set ADD CONSTRAINT interview_question_set_pre_interview_report_id_foreign_key FOREIGN KEY (pre_interview_report_id) REFERENCES pre_interview_report(id);
ALTER TABLE interview_question_set ADD CONSTRAINT interview_question_set_base_question_set_id_foreign_key FOREIGN KEY (base_question_set_id) REFERENCES interview_question_set(id);
ALTER TABLE interview_question ADD CONSTRAINT interview_question_interview_question_set_id_foreign_key FOREIGN KEY (interview_question_set_id) REFERENCES interview_question_set(id);
ALTER TABLE interview_question ADD CONSTRAINT interview_question_parent_question_id_foreign_key FOREIGN KEY (parent_question_id) REFERENCES interview_question(id);
ALTER TABLE interview_question ADD CONSTRAINT interview_question_question_type_id_foreign_key FOREIGN KEY (question_type_id) REFERENCES question_type(id);
ALTER TABLE interview_question ADD CONSTRAINT interview_question_copied_from_question_id_foreign_key FOREIGN KEY (copied_from_question_id) REFERENCES interview_question(id);
ALTER TABLE question_type_judgment ADD CONSTRAINT question_type_judgment_interview_question_set_id_foreign_key FOREIGN KEY (interview_question_set_id) REFERENCES interview_question_set(id);
ALTER TABLE question_type_judgment ADD CONSTRAINT question_type_judgment_question_type_id_foreign_key FOREIGN KEY (question_type_id) REFERENCES question_type(id);
ALTER TABLE new_grad_schedule_upload ADD CONSTRAINT new_grad_schedule_upload_recruitment_id_foreign_key FOREIGN KEY (recruitment_id) REFERENCES new_grad_recruitment(id);
ALTER TABLE new_grad_interviewer_group ADD CONSTRAINT new_grad_interviewer_group_recruitment_id_foreign_key FOREIGN KEY (recruitment_id) REFERENCES new_grad_recruitment(id);
ALTER TABLE new_grad_interviewer_group ADD CONSTRAINT new_grad_interviewer_group_upload_id_foreign_key FOREIGN KEY (upload_id) REFERENCES new_grad_schedule_upload(id);
ALTER TABLE new_grad_applicant_schedule ADD CONSTRAINT new_grad_applicant_schedule_recruitment_id_foreign_key FOREIGN KEY (recruitment_id) REFERENCES new_grad_recruitment(id);
ALTER TABLE new_grad_applicant_schedule ADD CONSTRAINT new_grad_applicant_schedule_upload_id_foreign_key FOREIGN KEY (upload_id) REFERENCES new_grad_schedule_upload(id);
ALTER TABLE new_grad_interviewer_schedule ADD CONSTRAINT new_grad_interviewer_schedule_recruitment_id_foreign_key FOREIGN KEY (recruitment_id) REFERENCES new_grad_recruitment(id);
ALTER TABLE new_grad_interviewer_schedule ADD CONSTRAINT new_grad_interviewer_schedule_upload_id_foreign_key FOREIGN KEY (upload_id) REFERENCES new_grad_schedule_upload(id);
ALTER TABLE interview_interviewer ADD CONSTRAINT interview_interviewer_interview_id_foreign_key FOREIGN KEY (interview_id) REFERENCES interview(id);
ALTER TABLE pre_interview_report_attachment ADD CONSTRAINT pre_interview_report_attachment_pre_interview_report_id_foreign_key FOREIGN KEY (pre_interview_report_id) REFERENCES pre_interview_report(id);
ALTER TABLE pre_interview_report_attachment ADD CONSTRAINT pre_interview_report_attachment_attachment_id_foreign_key FOREIGN KEY (attachment_id) REFERENCES experienced_applicant_attachment(id);
ALTER TABLE experienced_interview_schedule ADD CONSTRAINT experienced_interview_schedule_interview_id_foreign_key FOREIGN KEY (interview_id) REFERENCES interview(id);
ALTER TABLE experienced_interview_schedule_interviewer ADD CONSTRAINT experienced_interview_schedule_interviewer_schedule_id_foreign_key FOREIGN KEY (schedule_id) REFERENCES experienced_interview_schedule(id);
ALTER TABLE interview_session ADD CONSTRAINT interview_session_interview_id_foreign_key FOREIGN KEY (interview_id) REFERENCES interview(id);
ALTER TABLE interview_utterance ADD CONSTRAINT interview_utterance_interview_session_id_foreign_key FOREIGN KEY (interview_session_id) REFERENCES interview_session(id);
ALTER TABLE interview_utterance ADD CONSTRAINT interview_utterance_interview_question_id_foreign_key FOREIGN KEY (interview_question_id) REFERENCES interview_question(id);
ALTER TABLE follow_up_recommendation ADD CONSTRAINT follow_up_recommendation_interview_session_id_foreign_key FOREIGN KEY (interview_session_id) REFERENCES interview_session(id);
ALTER TABLE follow_up_recommendation ADD CONSTRAINT follow_up_recommendation_interview_utterance_id_foreign_key FOREIGN KEY (interview_utterance_id) REFERENCES interview_utterance(id);
ALTER TABLE follow_up_recommendation ADD CONSTRAINT follow_up_recommendation_interview_question_id_foreign_key FOREIGN KEY (interview_question_id) REFERENCES interview_question(id);
ALTER TABLE follow_up_recommendation ADD CONSTRAINT follow_up_recommendation_prepared_question_id_foreign_key FOREIGN KEY (prepared_question_id) REFERENCES interview_question(id);
ALTER TABLE follow_up_adoption ADD CONSTRAINT follow_up_adoption_follow_up_recommendation_id_foreign_key FOREIGN KEY (follow_up_recommendation_id) REFERENCES follow_up_recommendation(id);
ALTER TABLE question_asked_mark ADD CONSTRAINT question_asked_mark_interview_question_id_foreign_key FOREIGN KEY (interview_question_id) REFERENCES interview_question(id);
ALTER TABLE question_asked_mark ADD CONSTRAINT question_asked_mark_follow_up_recommendation_id_foreign_key FOREIGN KEY (follow_up_recommendation_id) REFERENCES follow_up_recommendation(id);
ALTER TABLE interviewer_memo ADD CONSTRAINT interviewer_memo_interview_id_foreign_key FOREIGN KEY (interview_id) REFERENCES interview(id);
ALTER TABLE interview_evaluation ADD CONSTRAINT interview_evaluation_interview_id_foreign_key FOREIGN KEY (interview_id) REFERENCES interview(id);
ALTER TABLE interview_evaluation ADD CONSTRAINT interview_evaluation_report_item_id_foreign_key FOREIGN KEY (report_item_id) REFERENCES report_item(id);
ALTER TABLE interview_report ADD CONSTRAINT interview_report_interview_id_foreign_key FOREIGN KEY (interview_id) REFERENCES interview(id);
ALTER TABLE mail_delivery ADD CONSTRAINT mail_delivery_interview_report_id_foreign_key FOREIGN KEY (interview_report_id) REFERENCES interview_report(interview_id);
ALTER TABLE common_code ADD CONSTRAINT common_code_group_code_foreign_key FOREIGN KEY (group_code) REFERENCES common_code_group(group_code);

-- 처음 값
INSERT INTO permission (permission_code, permission_name, description, sort_order, is_enabled, created_at) VALUES ('ADMIN', '관리자', '에이전트 · 지원자 · 면접 일정 · 시스템 관리를 모두 쓴다', 1, 'Y', SYSTIMESTAMP);
INSERT INTO permission (permission_code, permission_name, description, sort_order, is_enabled, created_at) VALUES ('INTERVIEWER', '면접위원', '맡은 면접의 사전 리포트 · 질문 · 면접 방 · 리포트를 본다', 2, 'Y', SYSTIMESTAMP);
INSERT INTO applicant_type (track, applicant_type_code, applicant_type_name, sort_order, created_at) VALUES ('NEW_GRAD', 'OPEN', '공채', 1, SYSTIMESTAMP);
INSERT INTO applicant_type (track, applicant_type_code, applicant_type_name, sort_order, created_at) VALUES ('NEW_GRAD', 'INTERN', '인턴', 2, SYSTIMESTAMP);
INSERT INTO applicant_type (track, applicant_type_code, applicant_type_name, sort_order, created_at) VALUES ('NEW_GRAD', 'SCHOLARSHIP', '장학생', 3, SYSTIMESTAMP);
INSERT INTO applicant_type (track, applicant_type_code, applicant_type_name, sort_order, created_at) VALUES ('EXPERIENCED', 'PHD', '신입박사', 4, SYSTIMESTAMP);
INSERT INTO applicant_type (track, applicant_type_code, applicant_type_name, sort_order, created_at) VALUES ('EXPERIENCED', 'CAREER', '기업경력', 5, SYSTIMESTAMP);
INSERT INTO applicant_type (track, applicant_type_code, applicant_type_name, sort_order, created_at) VALUES ('EXPERIENCED', 'CAREER_PHD', '기업경력+박사', 6, SYSTIMESTAMP);
INSERT INTO applicant_type (track, applicant_type_code, applicant_type_name, sort_order, created_at) VALUES ('EXPERIENCED', 'CAREER_MASTER', '기업경력+석사', 7, SYSTIMESTAMP);
INSERT INTO persona (persona_name, description, interview_style, question_length, follow_up_guide, guard_rule, badge_tone, is_enabled, created_at) VALUES ('전통형', '이력서 순서대로 학력, 경력, 자격을 차례로 확인합니다.', '질문 유형이 정한 질문을 표준 문장 그대로 묻고, 답변에서 기간 · 수치 · 역할 중 빠진 사실만 짧게 다시 묻는다.', 'MEDIUM', '답변이 모호하면 기간, 수치, 역할 중 빠진 것을 하나만 묻는다.' || CHR(10) || '성과가 과해 보이면 이력서 내용과 다르면 그 차이만 짧게 확인한다.' || CHR(10) || '답변이 충분하면 다음 이력 항목으로 넘어간다.', '모든 지원자에게 같은 표현으로 묻는다.', 'NAVY', 'Y', SYSTIMESTAMP);
INSERT INTO persona (persona_name, description, interview_style, question_length, follow_up_guide, guard_rule, badge_tone, is_enabled, created_at) VALUES ('행동 탐색형', '"~했던 경험을 말해 주세요"로 실제 사례를 끝까지 파고듭니다.', '질문 주제를 실제로 있었던 사례로 바꿔 묻고, 상황 · 과제 · 행동 · 결과 중 빠진 단계를 다시 묻는다.', 'LONG', '답변이 모호하면 "우리"나 "열심히"가 나오면 본인이 한 행동을 다시 묻는다.' || CHR(10) || '성과가 과해 보이면 성과 숫자가 크면 본인 기여분이 얼마인지 나눠서 묻는다.' || CHR(10) || '답변이 충분하면 결과에서 배운 점이나 다음에 바꿀 점을 묻는다.', '가정이 아니라 실제로 있었던 일만 묻는다.', 'GREEN', 'Y', SYSTIMESTAMP);
INSERT INTO persona (persona_name, description, interview_style, question_length, follow_up_guide, guard_rule, badge_tone, is_enabled, created_at) VALUES ('상황 가정형', '질문 주제를 입사 후 겪을 만한 상황으로 바꿔 어떻게 할지 묻습니다.', '질문 주제를 입사 후 생길 법한 가정 상황으로 바꿔 묻고, 조건을 바꿔도 판단 기준이 유지되는지 확인한다.', 'MEDIUM', '답변이 모호하면 같은 상황에서 가장 먼저 할 행동을 묻는다.' || CHR(10) || '성과가 과해 보이면 시간, 자원, 사람 중 하나를 줄여 다시 묻는다.' || CHR(10) || '답변이 충분하면 다른 사람이 반대하면 어떻게 할지 묻는다.', '정답이 정해진 상황은 만들지 않는다.', 'GRAY', 'Y', SYSTIMESTAMP);
INSERT INTO persona (persona_name, description, interview_style, question_length, follow_up_guide, guard_rule, badge_tone, is_enabled, created_at) VALUES ('기술 심층형', '질문 주제는 그대로 두고, 답변의 근거와 판단 기준을 한 단계씩 더 파고듭니다.', '답변의 근거를 구체적인 사례, 수치, 판단 기준으로 한 단계씩 더 파고들고, 다른 선택지와 비교한 이유를 묻는다.', 'MEDIUM', '답변이 모호하면 무엇을 근거로 그렇게 판단했는지 구체적인 사례를 묻는다.' || CHR(10) || '성과가 과해 보이면 수치가 나오면 어떻게 측정했는지 묻는다.' || CHR(10) || '답변이 충분하면 다른 선택지와 비교해 그 선택을 한 이유를 묻는다.', '질문 유형의 주제를 벗어나 기술 지식 시험으로 바꾸지 않는다.', 'NAVY', 'Y', SYSTIMESTAMP);
INSERT INTO persona (persona_name, description, interview_style, question_length, follow_up_guide, guard_rule, badge_tone, is_enabled, created_at) VALUES ('컬처핏형', '일하는 방식과 가치관이 조직과 맞는지 대화하듯 확인합니다.', '질문 주제에서 지원자가 중요하게 본 가치와 동기를 묻고, 그 가치가 일하는 방식으로 어떻게 이어지는지 다시 묻는다.', 'MEDIUM', '답변이 모호하면 왜 그 선택을 했는지 이유를 묻는다.' || CHR(10) || '성과가 과해 보이면 성과보다 과정에서 중요했던 점을 묻는다.' || CHR(10) || '답변이 충분하면 우리 조직에서 같은 상황이면 어떨지 묻는다.', '종교, 가족 관계, 사생활은 묻지 않는다. 특정 성향을 정답으로 보지 않는다.', 'GREEN', 'Y', SYSTIMESTAMP);
INSERT INTO interview_kind (applicant_type_id, interview_kind_code, interview_kind_name, sort_order, is_ai_enabled, is_enabled, has_been_enabled, created_at) SELECT id, 'PERSONALITY', '인성 면접', 1, CASE track WHEN 'EXPERIENCED' THEN 'Y' ELSE 'N' END, 'Y', 'Y', SYSTIMESTAMP FROM applicant_type;
INSERT INTO interview_kind (applicant_type_id, interview_kind_code, interview_kind_name, sort_order, is_ai_enabled, is_enabled, has_been_enabled, created_at) SELECT id, 'JOB', '직무 면접', 2, CASE track WHEN 'EXPERIENCED' THEN 'Y' ELSE 'N' END, 'Y', 'Y', SYSTIMESTAMP FROM applicant_type;
INSERT INTO question_generation_setting (interview_kind_id, max_question_count, expected_follow_up_count, created_at) SELECT id, 5, 2, SYSTIMESTAMP FROM interview_kind;
INSERT INTO follow_up_setting (interview_kind_id, generation_guide, recommendation_count, use_persona_tone, banned_question, created_at) SELECT k.id, '답변에서 구체적이지 않은 부분을 찾아 사실과 본인의 역할을 확인하는 질문을 만든다.', 2, 'Y', CASE t.track WHEN 'EXPERIENCED' THEN '전 직장의 영업 비밀에 해당하는 내용은 묻지 않는다.' END, SYSTIMESTAMP FROM interview_kind k JOIN applicant_type t ON t.id = k.applicant_type_id;
INSERT INTO report_setting (interview_kind_id, include_good, include_weak, include_unknown, include_quote, writing_guide, created_at) SELECT id, 'Y', 'Y', 'N', 'Y', '점수나 등급은 매기지 않는다. 리포트 항목마다 잘 드러난 부분과 미흡했던 부분을 서술하고 근거가 된 답변을 인용한다. 합격 여부 판단은 쓰지 않는다.', SYSTIMESTAMP FROM interview_kind;
INSERT INTO report_item (report_setting_id, sort_order, item_name, description, created_at) SELECT r.interview_kind_id, 1, '직무 역량', '직무 지식과 경험을 구체적 사례로 설명하는가', SYSTIMESTAMP FROM report_setting r JOIN interview_kind k ON k.id = r.interview_kind_id JOIN applicant_type t ON t.id = k.applicant_type_id WHERE k.interview_kind_code = 'JOB' AND t.track = 'NEW_GRAD';
INSERT INTO report_item (report_setting_id, sort_order, item_name, description, created_at) SELECT r.interview_kind_id, 2, '문제 해결', '문제의 원인을 파악하고 해결한 과정이 논리적인가', SYSTIMESTAMP FROM report_setting r JOIN interview_kind k ON k.id = r.interview_kind_id JOIN applicant_type t ON t.id = k.applicant_type_id WHERE k.interview_kind_code = 'JOB' AND t.track = 'NEW_GRAD';
INSERT INTO report_item (report_setting_id, sort_order, item_name, description, created_at) SELECT r.interview_kind_id, 3, '협업과 소통', '함께 일하는 상황에서 본인의 역할과 행동이 드러나는가', SYSTIMESTAMP FROM report_setting r JOIN interview_kind k ON k.id = r.interview_kind_id JOIN applicant_type t ON t.id = k.applicant_type_id WHERE k.interview_kind_code = 'JOB' AND t.track = 'NEW_GRAD';
INSERT INTO report_item (report_setting_id, sort_order, item_name, description, created_at) SELECT r.interview_kind_id, 1, 'Job Description', '공고의 직무 내용과 지원자의 경력 · 경험이 맞는가', SYSTIMESTAMP FROM report_setting r JOIN interview_kind k ON k.id = r.interview_kind_id JOIN applicant_type t ON t.id = k.applicant_type_id WHERE k.interview_kind_code = 'JOB' AND t.track = 'EXPERIENCED';
INSERT INTO report_item (report_setting_id, sort_order, item_name, description, created_at) SELECT r.interview_kind_id, 2, '보유역량 FIT', '업무 경험/성과, 전문지식', SYSTIMESTAMP FROM report_setting r JOIN interview_kind k ON k.id = r.interview_kind_id JOIN applicant_type t ON t.id = k.applicant_type_id WHERE k.interview_kind_code = 'JOB' AND t.track = 'EXPERIENCED';
INSERT INTO report_item (report_setting_id, sort_order, item_name, description, created_at) SELECT r.interview_kind_id, 1, '협업과 소통', '갈등 상황에서 본인의 역할과 행동이 드러나는가', SYSTIMESTAMP FROM report_setting r JOIN interview_kind k ON k.id = r.interview_kind_id JOIN applicant_type t ON t.id = k.applicant_type_id WHERE k.interview_kind_code = 'PERSONALITY' AND t.track = 'NEW_GRAD';
INSERT INTO report_item (report_setting_id, sort_order, item_name, description, created_at) SELECT r.interview_kind_id, 2, '태도와 책임감', '맡은 일을 끝까지 해내고 결과에 책임지는 모습이 보이는가', SYSTIMESTAMP FROM report_setting r JOIN interview_kind k ON k.id = r.interview_kind_id JOIN applicant_type t ON t.id = k.applicant_type_id WHERE k.interview_kind_code = 'PERSONALITY' AND t.track = 'NEW_GRAD';
INSERT INTO report_item (report_setting_id, sort_order, item_name, description, created_at) SELECT r.interview_kind_id, 3, '가치관', '중요하게 여기는 원칙이 실제 선택과 행동으로 이어졌는가', SYSTIMESTAMP FROM report_setting r JOIN interview_kind k ON k.id = r.interview_kind_id JOIN applicant_type t ON t.id = k.applicant_type_id WHERE k.interview_kind_code = 'PERSONALITY' AND t.track = 'NEW_GRAD';
INSERT INTO report_item (report_setting_id, sort_order, item_name, description, created_at) SELECT r.interview_kind_id, 1, '협업과 소통', '이해관계가 다른 상대와 일할 때 본인의 역할과 행동이 드러나는가', SYSTIMESTAMP FROM report_setting r JOIN interview_kind k ON k.id = r.interview_kind_id JOIN applicant_type t ON t.id = k.applicant_type_id WHERE k.interview_kind_code = 'PERSONALITY' AND t.track = 'EXPERIENCED';
INSERT INTO report_item (report_setting_id, sort_order, item_name, description, created_at) SELECT r.interview_kind_id, 2, '이직 동기', '회사를 옮긴 기준이 일관되고 이번 지원과 이어지는가', SYSTIMESTAMP FROM report_setting r JOIN interview_kind k ON k.id = r.interview_kind_id JOIN applicant_type t ON t.id = k.applicant_type_id WHERE k.interview_kind_code = 'PERSONALITY' AND t.track = 'EXPERIENCED';
INSERT INTO report_item (report_setting_id, sort_order, item_name, description, created_at) SELECT r.interview_kind_id, 3, '조직 적응', '새 조직의 방식에 맞추고 필요한 변화를 제안한 경험이 있는가', SYSTIMESTAMP FROM report_setting r JOIN interview_kind k ON k.id = r.interview_kind_id JOIN applicant_type t ON t.id = k.applicant_type_id WHERE k.interview_kind_code = 'PERSONALITY' AND t.track = 'EXPERIENCED';
COMMIT;
