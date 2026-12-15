-- 새 구상(docs/20261204/new-grad-db.md)의 채용 시즌 표와 신입 지원자 표 9개. Oracle 19c.
-- 처음에는 도구(tools/db/build-newgrad-20261204.js. 레포에 없다)로 만들었고, 지금은 이 파일을 손으로 고친다(2026-12-15).
-- 지원자 파일을 올린 기록 표(new_grad_applicant_upload)는 두지 않는다(2026-12-04).
-- 채용 시즌의 연도 recruitment_year · 반기 recruitment_half 칸과 그 CHECK(check_3 · check_4)는 2026-12-15 에 없앴다(등록 팝업에서 뺐다. 제약 이름은 다시 매기지 않았다).
-- 같은 날 마감일 closed_at 을 면접 시작일 interview_start_date · 면접 종료일 interview_end_date 로 바꿨다(상태를 면접 날짜로 정한다).

-- 채용 시즌
CREATE TABLE new_grad_recruitment (
  recruitment_id            VARCHAR2(20 CHAR) NOT NULL,
  recruitment_name          VARCHAR2(60 CHAR) NOT NULL,
  applicant_type            VARCHAR2(30 CHAR) NOT NULL,
  status                    VARCHAR2(20 CHAR) NOT NULL,
  interview_start_date      DATE,
  interview_end_date        DATE,
  regeneration_scheduled_at TIMESTAMP,
  regeneration_requested_at TIMESTAMP,
  regeneration_requested_by VARCHAR2(30 CHAR),
  is_deleted                VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  created_by                VARCHAR2(30 CHAR) NOT NULL,
  created_at                TIMESTAMP NOT NULL,
  updated_by                VARCHAR2(30 CHAR) NOT NULL,
  updated_at                TIMESTAMP NOT NULL,
  CONSTRAINT new_grad_recruitment_primary_key PRIMARY KEY (recruitment_id),
  CONSTRAINT new_grad_recruitment_check_1 CHECK (is_deleted IN ('Y', 'N')),
  CONSTRAINT new_grad_recruitment_check_2 CHECK (REGEXP_LIKE(recruitment_id, '^NGR[0-9]{16}$')),
  CONSTRAINT new_grad_recruitment_check_5 CHECK (status IN ('READY', 'OPEN', 'CLOSED')),
  CONSTRAINT new_grad_recruitment_check_6 CHECK ((regeneration_scheduled_at IS NULL AND regeneration_requested_at IS NULL AND regeneration_requested_by IS NULL) OR (regeneration_scheduled_at IS NOT NULL AND regeneration_requested_at IS NOT NULL AND regeneration_requested_by IS NOT NULL))
);
COMMENT ON TABLE new_grad_recruitment IS '채용 시즌';
COMMENT ON COLUMN new_grad_recruitment.recruitment_id IS '채용 시즌 ID. NGR + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리(앞을 0으로 채움). 예 NGR2026120400000001. 만들 때 매기고 바꾸지 않는다';
COMMENT ON COLUMN new_grad_recruitment.recruitment_name IS '채용 시즌 이름(예 "2026년 하반기 신입 채용"). 지우지 않은 시즌끼리 겹치지 않는다';
COMMENT ON COLUMN new_grad_recruitment.applicant_type IS '신입 유형 코드 OPEN(공채) · INTERN(인턴) · SCHOLARSHIP(장학생). 만들 때 꼭 고르고 바꾸지 않는다. 그 시즌 지원자 모두의 유형이다(2026-12-14). DB의 CHECK 는 두지 않고 서버가 enum ApplicantType 으로 확인한다'
COMMENT ON COLUMN new_grad_recruitment.status IS '상태 READY(면접 준비) · OPEN(면접 진행) · CLOSED(마감). 면접 날짜로만 바뀐다: 면접 시작일 전이거나 일정이 없으면 READY, 오늘이 면접 시작일 ~ 종료일이면 OPEN, 종료일 다음 날 CLOSED(하루 한 번 00:10 작업. 수정아이디 SYSTEM). 관리자가 직접 CLOSED 로 바꿀 수 있고(날짜는 그대로. 마감한 시즌은 자동 작업이 건드리지 않는다) 다시 열지 않는다(2026-12-15)';
COMMENT ON COLUMN new_grad_recruitment.interview_start_date IS '면접 시작일. 이 시즌 조 가운데 가장 이른 면접일. 면접 일정을 올리거나 고칠 때마다 서버가 다시 넣는다. 일정이 없으면 NULL. 관리자가 직접 마감해도 바꾸지 않는다(2026-12-15)';
COMMENT ON COLUMN new_grad_recruitment.interview_end_date IS '면접 종료일. 이 시즌 조 가운데 가장 늦은 면접일. 일정이 바뀔 때마다 다시 넣는다(관리자가 직접 마감해도 바꾸지 않는다). 다음 날 자동 마감, 이날 + 30일이 지나면 자동으로 지운다(일정 없이 마감했으면 마감한 날 + 30일). 일정이 없으면 NULL(2026-12-15. 마감일 closed_at 을 대신한다)';
COMMENT ON COLUMN new_grad_recruitment.regeneration_scheduled_at IS '예약한 "확인 필요 모두 다시 만들기"를 시작할 때. 예약이 없으면 NULL';
COMMENT ON COLUMN new_grad_recruitment.regeneration_requested_at IS '그 예약을 한 때';
COMMENT ON COLUMN new_grad_recruitment.regeneration_requested_by IS '그 예약을 한 관리자의 사번';
COMMENT ON COLUMN new_grad_recruitment.is_deleted IS '삭제 유무. N = 지금 시즌, Y = 지운 시즌. 만들 때 N(기본값). 관리자가 지우거나, 마감한 시즌의 마감일 + 30일이 지나면 서버가 Y 로 바꾼다(수정아이디 SYSTEM. 2026-12-15). 지운 사람 · 때는 수정아이디 · 수정일에 남는다(지운 시즌은 더 고치지 않는다). 그 아래 지원자 · 일정 · 질문 줄은 바꾸지 않는다';
COMMENT ON COLUMN new_grad_recruitment.created_by IS '등록아이디. 만든 관리자의 사번';
COMMENT ON COLUMN new_grad_recruitment.created_at IS '등록일. 만든 때';
COMMENT ON COLUMN new_grad_recruitment.updated_by IS '수정아이디. 마지막으로 고친 관리자의 사번(마감 · 지우기 · 이 시즌의 올리기 · 조 고치기 · 다시 만들기). 만들 때는 등록아이디와 같다. 자동 마감 · 자동 삭제처럼 시스템이 고치면 SYSTEM';
COMMENT ON COLUMN new_grad_recruitment.updated_at IS '수정일. 마지막으로 고친 때. 만들 때는 등록일과 같다';
CREATE UNIQUE INDEX new_grad_recruitment_recruitment_name_unique ON new_grad_recruitment (CASE WHEN is_deleted = 'N' THEN recruitment_name END);
CREATE INDEX new_grad_recruitment_status_interview_end_date_index ON new_grad_recruitment (status, interview_end_date);
-- ID: 'NGR' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(new_grad_sequence.NEXTVAL, 8, '0'). 시퀀스는 sequences.sql 이 먼저 만든다

-- 신입 지원자
CREATE TABLE new_grad_applicant (
  recruitment_id       VARCHAR2(20 CHAR) NOT NULL,
  applicant_number     VARCHAR2(20 CHAR) NOT NULL,
  name                 VARCHAR2(50 CHAR) NOT NULL,
  company_name         VARCHAR2(100 CHAR),
  recruitment_year     NUMBER(4),
  recruitment_category VARCHAR2(50 CHAR),
  recruitment_round    VARCHAR2(20 CHAR),
  apply_division       VARCHAR2(50 CHAR),
  job_group            VARCHAR2(50 CHAR),
  job_category         VARCHAR2(50 CHAR),
  is_deleted           VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  created_by           VARCHAR2(30 CHAR) NOT NULL,
  created_at           TIMESTAMP NOT NULL,
  updated_by           VARCHAR2(30 CHAR) NOT NULL,
  updated_at           TIMESTAMP NOT NULL,
  CONSTRAINT new_grad_applicant_primary_key PRIMARY KEY (recruitment_id, applicant_number),
  CONSTRAINT new_grad_applicant_check_1 CHECK (is_deleted IN ('Y', 'N'))
);
COMMENT ON TABLE new_grad_applicant IS '신입 지원자';
COMMENT ON COLUMN new_grad_applicant.recruitment_id IS '채용 시즌 → new_grad_recruitment.recruitment_id(3.1)';
COMMENT ON COLUMN new_grad_applicant.applicant_number IS '접수번호';
COMMENT ON COLUMN new_grad_applicant.name IS '이름';
COMMENT ON COLUMN new_grad_applicant.company_name IS '지원회사명';
COMMENT ON COLUMN new_grad_applicant.recruitment_year IS '채용년도';
COMMENT ON COLUMN new_grad_applicant.recruitment_category IS '채용구분';
COMMENT ON COLUMN new_grad_applicant.recruitment_round IS '채용차수';
COMMENT ON COLUMN new_grad_applicant.apply_division IS '지원부문';
COMMENT ON COLUMN new_grad_applicant.job_group IS '그룹직군';
COMMENT ON COLUMN new_grad_applicant.job_category IS '지원직군';
COMMENT ON COLUMN new_grad_applicant.is_deleted IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지금은 늘 N: 다시 올리면 그 줄을 실제로 지우고 새로 넣는다(2026-12-15)';
COMMENT ON COLUMN new_grad_applicant.created_by IS '등록아이디. 이 줄을 넣은 관리자(마지막으로 올린 사람)의 사번. 다시 올리면 새로 넣으므로 바뀐다. 시스템이 넣으면 SYSTEM';
COMMENT ON COLUMN new_grad_applicant.created_at IS '등록일. 이 줄을 넣은 때(마지막으로 올린 때. 다시 올리면 새로 넣으므로 바뀐다)';
COMMENT ON COLUMN new_grad_applicant.updated_by IS '수정아이디. 마지막으로 고친 관리자의 사번. 처음 넣을 때는 등록아이디와 같다. 시스템이 고치면 SYSTEM';
COMMENT ON COLUMN new_grad_applicant.updated_at IS '수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다';
ALTER TABLE new_grad_applicant ADD CONSTRAINT new_grad_applicant_recruitment_id_foreign_key FOREIGN KEY (recruitment_id) REFERENCES new_grad_recruitment(recruitment_id);

-- 기본사항
CREATE TABLE new_grad_applicant_basic (
  recruitment_id                       VARCHAR2(20 CHAR) NOT NULL,
  applicant_number                     VARCHAR2(20 CHAR) NOT NULL,
  progress_stage                       VARCHAR2(50 CHAR),
  pass_status                          VARCHAR2(50 CHAR),
  apply_division_1                     VARCHAR2(50 CHAR),
  job_group_1                          VARCHAR2(50 CHAR),
  major_field                          VARCHAR2(50 CHAR),
  desired_job_1                        VARCHAR2(50 CHAR),
  desired_job_2                        VARCHAR2(50 CHAR),
  desired_job_3                        VARCHAR2(50 CHAR),
  desired_region_1                     VARCHAR2(50 CHAR),
  desired_region_2                     VARCHAR2(50 CHAR),
  desired_region_3                     VARCHAR2(50 CHAR),
  hobby_and_skill                      VARCHAR2(200 CHAR),
  respected_person                     VARCHAR2(100 CHAR),
  respected_reason                     CLOB,
  test_type                            VARCHAR2(50 CHAR),
  job_posting_number                   VARCHAR2(50 CHAR),
  final_education                      VARCHAR2(50 CHAR),
  apply_education                      VARCHAR2(50 CHAR),
  admission_year_month                 VARCHAR2(6 CHAR),
  graduation_year_month                VARCHAR2(6 CHAR),
  graduation_status                    VARCHAR2(20 CHAR),
  school_name                          VARCHAR2(100 CHAR),
  major_name                           VARCHAR2(100 CHAR),
  college_name                         VARCHAR2(100 CHAR),
  school_region                        VARCHAR2(50 CHAR),
  grade_point_maximum                  NUMBER(3,2),
  grade_point_earned                   NUMBER(3,2),
  grade_point_converted                NUMBER(5,2),
  academic_note                        CLOB,
  graduate_detail_major                VARCHAR2(100 CHAR),
  graduate_thesis_title                VARCHAR2(300 CHAR),
  advisor                              VARCHAR2(50 CHAR),
  major_credit                         NUMBER(5,1),
  major_grade_point_average            NUMBER(5,2),
  major_grade_point_maximum            NUMBER(5,2),
  major_grade_point_converted          NUMBER(5,2),
  liberal_credit                       NUMBER(5,1),
  liberal_grade_point_average          NUMBER(5,2),
  liberal_grade_point_maximum          NUMBER(5,2),
  liberal_grade_point_converted        NUMBER(5,2),
  total_credit                         NUMBER(5,1),
  total_grade_point_average            NUMBER(5,2),
  total_grade_point_maximum            NUMBER(5,2),
  total_grade_point_converted          NUMBER(5,2),
  main_activities                      CLOB,
  military_service_status              VARCHAR2(20 CHAR),
  military_exemption_type              VARCHAR2(20 CHAR),
  military_exemption_reason            VARCHAR2(200 CHAR),
  military_branch                      VARCHAR2(20 CHAR),
  military_discharge_type              VARCHAR2(20 CHAR),
  military_discharge_rank              VARCHAR2(20 CHAR),
  military_enlisted_at                 TIMESTAMP,
  military_discharged_at               TIMESTAMP,
  required_language                    VARCHAR2(100 CHAR),
  required_language_test_at            TIMESTAMP,
  required_language_grade              VARCHAR2(30 CHAR),
  required_language_test_location      VARCHAR2(100 CHAR),
  required_language_certificate_number VARCHAR2(50 CHAR),
  is_deleted                           VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  created_by                           VARCHAR2(30 CHAR) NOT NULL,
  created_at                           TIMESTAMP NOT NULL,
  updated_by                           VARCHAR2(30 CHAR) NOT NULL,
  updated_at                           TIMESTAMP NOT NULL,
  CONSTRAINT new_grad_applicant_basic_primary_key PRIMARY KEY (recruitment_id, applicant_number),
  CONSTRAINT new_grad_applicant_basic_check_1 CHECK (is_deleted IN ('Y', 'N'))
);
COMMENT ON TABLE new_grad_applicant_basic IS '기본사항';
COMMENT ON COLUMN new_grad_applicant_basic.recruitment_id IS '채용 시즌 → new_grad_recruitment.recruitment_id(3.1)';
COMMENT ON COLUMN new_grad_applicant_basic.applicant_number IS '접수번호';
COMMENT ON COLUMN new_grad_applicant_basic.progress_stage IS '진행단계';
COMMENT ON COLUMN new_grad_applicant_basic.pass_status IS '합불상태';
COMMENT ON COLUMN new_grad_applicant_basic.apply_division_1 IS '지원부문_1(지원부문과 별도 항목. 뜻 확인 필요)';
COMMENT ON COLUMN new_grad_applicant_basic.job_group_1 IS '그룹직군_1(그룹직군과 별도 항목. 뜻 확인 필요)';
COMMENT ON COLUMN new_grad_applicant_basic.major_field IS '전공계열';
COMMENT ON COLUMN new_grad_applicant_basic.desired_job_1 IS '희망직군1';
COMMENT ON COLUMN new_grad_applicant_basic.desired_job_2 IS '희망직군2';
COMMENT ON COLUMN new_grad_applicant_basic.desired_job_3 IS '희망직군3';
COMMENT ON COLUMN new_grad_applicant_basic.desired_region_1 IS '희망지역1';
COMMENT ON COLUMN new_grad_applicant_basic.desired_region_2 IS '희망지역2';
COMMENT ON COLUMN new_grad_applicant_basic.desired_region_3 IS '희망지역3';
COMMENT ON COLUMN new_grad_applicant_basic.hobby_and_skill IS '취미및특기';
COMMENT ON COLUMN new_grad_applicant_basic.respected_person IS '존경인물';
COMMENT ON COLUMN new_grad_applicant_basic.respected_reason IS '존경이유';
COMMENT ON COLUMN new_grad_applicant_basic.test_type IS '검사유형';
COMMENT ON COLUMN new_grad_applicant_basic.job_posting_number IS '지원공고번호';
COMMENT ON COLUMN new_grad_applicant_basic.final_education IS '최종학력';
COMMENT ON COLUMN new_grad_applicant_basic.apply_education IS '지원학력';
COMMENT ON COLUMN new_grad_applicant_basic.admission_year_month IS '입학년월 ''YYYYMM''';
COMMENT ON COLUMN new_grad_applicant_basic.graduation_year_month IS '졸업년월 ''YYYYMM''';
COMMENT ON COLUMN new_grad_applicant_basic.graduation_status IS '졸업여부';
COMMENT ON COLUMN new_grad_applicant_basic.school_name IS '학교명';
COMMENT ON COLUMN new_grad_applicant_basic.major_name IS '전공명';
COMMENT ON COLUMN new_grad_applicant_basic.college_name IS '단과대학';
COMMENT ON COLUMN new_grad_applicant_basic.school_region IS '학교지역. 블라인드라 넣지 않는다(파일에 있어도 읽지 않는다. newgrad-columns.yml. 2026-12-15)';
COMMENT ON COLUMN new_grad_applicant_basic.grade_point_maximum IS '만점학점';
COMMENT ON COLUMN new_grad_applicant_basic.grade_point_earned IS '취득학점';
COMMENT ON COLUMN new_grad_applicant_basic.grade_point_converted IS '환산학점';
COMMENT ON COLUMN new_grad_applicant_basic.academic_note IS '학업과정중특기사항';
COMMENT ON COLUMN new_grad_applicant_basic.graduate_detail_major IS '석사이상세부전공';
COMMENT ON COLUMN new_grad_applicant_basic.graduate_thesis_title IS '석사이상논문명';
COMMENT ON COLUMN new_grad_applicant_basic.advisor IS '지도교수';
COMMENT ON COLUMN new_grad_applicant_basic.major_credit IS '전공이수학점';
COMMENT ON COLUMN new_grad_applicant_basic.major_grade_point_average IS '전공평균평점';
COMMENT ON COLUMN new_grad_applicant_basic.major_grade_point_maximum IS '전공만점';
COMMENT ON COLUMN new_grad_applicant_basic.major_grade_point_converted IS '전공환산학점';
COMMENT ON COLUMN new_grad_applicant_basic.liberal_credit IS '교양기타이수학점';
COMMENT ON COLUMN new_grad_applicant_basic.liberal_grade_point_average IS '교양기타평균평점';
COMMENT ON COLUMN new_grad_applicant_basic.liberal_grade_point_maximum IS '교양기타만점';
COMMENT ON COLUMN new_grad_applicant_basic.liberal_grade_point_converted IS '교양기타환산학점';
COMMENT ON COLUMN new_grad_applicant_basic.total_credit IS '전체이수학점';
COMMENT ON COLUMN new_grad_applicant_basic.total_grade_point_average IS '전체평균평점';
COMMENT ON COLUMN new_grad_applicant_basic.total_grade_point_maximum IS '전체만점';
COMMENT ON COLUMN new_grad_applicant_basic.total_grade_point_converted IS '전체환산학점';
COMMENT ON COLUMN new_grad_applicant_basic.main_activities IS '주요활동사항';
COMMENT ON COLUMN new_grad_applicant_basic.military_service_status IS '병역사항(군필 · 미필 · 면제 · 비대상). 2026-12-15 블라인드에서 뺐다: 저장만 하고 화면 · AI 에는 주지 않는다';
COMMENT ON COLUMN new_grad_applicant_basic.military_exemption_type IS '비대상면제구분. 2026-12-15 블라인드에서 뺐다: 저장만 하고 화면 · AI 에는 주지 않는다';
COMMENT ON COLUMN new_grad_applicant_basic.military_exemption_reason IS '면제세부사유. 2026-12-15 블라인드에서 뺐다: 저장만 하고 화면 · AI 에는 주지 않는다';
COMMENT ON COLUMN new_grad_applicant_basic.military_branch IS '군별. 2026-12-15 블라인드에서 뺐다: 저장만 하고 화면 · AI 에는 주지 않는다';
COMMENT ON COLUMN new_grad_applicant_basic.military_discharge_type IS '전역구분. 2026-12-15 블라인드에서 뺐다: 저장만 하고 화면 · AI 에는 주지 않는다';
COMMENT ON COLUMN new_grad_applicant_basic.military_discharge_rank IS '전역계급. 2026-12-15 블라인드에서 뺐다: 저장만 하고 화면 · AI 에는 주지 않는다';
COMMENT ON COLUMN new_grad_applicant_basic.military_enlisted_at IS '입대일. 2026-12-15 블라인드에서 뺐다: 저장만 하고 화면 · AI 에는 주지 않는다';
COMMENT ON COLUMN new_grad_applicant_basic.military_discharged_at IS '전역일. 2026-12-15 블라인드에서 뺐다: 저장만 하고 화면 · AI 에는 주지 않는다';
COMMENT ON COLUMN new_grad_applicant_basic.required_language IS '필수어학';
COMMENT ON COLUMN new_grad_applicant_basic.required_language_test_at IS '필수어학 응시일자';
COMMENT ON COLUMN new_grad_applicant_basic.required_language_grade IS '필수어학 등급';
COMMENT ON COLUMN new_grad_applicant_basic.required_language_test_location IS '필수어학 응시장소';
COMMENT ON COLUMN new_grad_applicant_basic.required_language_certificate_number IS '필수어학 자격번호';
COMMENT ON COLUMN new_grad_applicant_basic.is_deleted IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지금은 늘 N: 다시 올리면 그 줄을 실제로 지우고 새로 넣는다(2026-12-15)';
COMMENT ON COLUMN new_grad_applicant_basic.created_by IS '등록아이디. 이 줄을 넣은 관리자(마지막으로 올린 사람)의 사번. 다시 올리면 새로 넣으므로 바뀐다. 시스템이 넣으면 SYSTEM';
COMMENT ON COLUMN new_grad_applicant_basic.created_at IS '등록일. 이 줄을 넣은 때(마지막으로 올린 때. 다시 올리면 새로 넣으므로 바뀐다)';
COMMENT ON COLUMN new_grad_applicant_basic.updated_by IS '수정아이디. 마지막으로 고친 관리자의 사번. 처음 넣을 때는 등록아이디와 같다. 시스템이 고치면 SYSTEM';
COMMENT ON COLUMN new_grad_applicant_basic.updated_at IS '수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다';
ALTER TABLE new_grad_applicant_basic ADD CONSTRAINT new_grad_applicant_basic_recruitment_id_foreign_key FOREIGN KEY (recruitment_id) REFERENCES new_grad_recruitment(recruitment_id);

-- 학력사항
CREATE TABLE new_grad_applicant_education (
  recruitment_id        VARCHAR2(20 CHAR) NOT NULL,
  applicant_number      VARCHAR2(20 CHAR) NOT NULL,
  sequence_number       NUMBER(10) NOT NULL,
  education_level       VARCHAR2(30 CHAR),
  admission_year_month  VARCHAR2(6 CHAR),
  graduation_year_month VARCHAR2(6 CHAR),
  graduation_status     VARCHAR2(20 CHAR),
  school_code           VARCHAR2(20 CHAR),
  school_name           VARCHAR2(100 CHAR),
  is_apply_education    VARCHAR2(1 CHAR),
  major_field           VARCHAR2(50 CHAR),
  major_name            VARCHAR2(100 CHAR),
  college_name          VARCHAR2(100 CHAR),
  school_region_code    VARCHAR2(20 CHAR),
  school_region         VARCHAR2(50 CHAR),
  grade_point_maximum   NUMBER(3,2),
  grade_point_earned    NUMBER(3,2),
  grade_point_converted NUMBER(5,2),
  academic_note         CLOB,
  graduate_detail_major VARCHAR2(100 CHAR),
  graduate_thesis_title VARCHAR2(300 CHAR),
  advisor               VARCHAR2(50 CHAR),
  is_deleted            VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  created_by            VARCHAR2(30 CHAR) NOT NULL,
  created_at            TIMESTAMP NOT NULL,
  updated_by            VARCHAR2(30 CHAR) NOT NULL,
  updated_at            TIMESTAMP NOT NULL,
  CONSTRAINT new_grad_applicant_education_primary_key PRIMARY KEY (recruitment_id, applicant_number, sequence_number),
  CONSTRAINT new_grad_applicant_education_check_1 CHECK (is_deleted IN ('Y', 'N')),
  CONSTRAINT new_grad_applicant_education_check_2 CHECK (is_apply_education IS NULL OR is_apply_education IN ('Y', 'N'))
);
COMMENT ON TABLE new_grad_applicant_education IS '학력사항';
COMMENT ON COLUMN new_grad_applicant_education.recruitment_id IS '채용 시즌 → new_grad_recruitment.recruitment_id(3.1)';
COMMENT ON COLUMN new_grad_applicant_education.applicant_number IS '접수번호';
COMMENT ON COLUMN new_grad_applicant_education.sequence_number IS '순번(파일의 "순서")';
COMMENT ON COLUMN new_grad_applicant_education.education_level IS '학력';
COMMENT ON COLUMN new_grad_applicant_education.admission_year_month IS '입학년월 ''YYYYMM''';
COMMENT ON COLUMN new_grad_applicant_education.graduation_year_month IS '졸업년월 ''YYYYMM''';
COMMENT ON COLUMN new_grad_applicant_education.graduation_status IS '졸업여부';
COMMENT ON COLUMN new_grad_applicant_education.school_code IS '학교코드';
COMMENT ON COLUMN new_grad_applicant_education.school_name IS '학교명';
COMMENT ON COLUMN new_grad_applicant_education.is_apply_education IS '지원학력여부 Y · N';
COMMENT ON COLUMN new_grad_applicant_education.major_field IS '전공계열';
COMMENT ON COLUMN new_grad_applicant_education.major_name IS '전공명';
COMMENT ON COLUMN new_grad_applicant_education.college_name IS '단과대학';
COMMENT ON COLUMN new_grad_applicant_education.school_region_code IS '학교지역코드. 블라인드라 넣지 않는다(파일에 있어도 읽지 않는다. newgrad-columns.yml. 2026-12-15)';
COMMENT ON COLUMN new_grad_applicant_education.school_region IS '학교지역. 블라인드라 넣지 않는다(파일에 있어도 읽지 않는다. newgrad-columns.yml. 2026-12-15)';
COMMENT ON COLUMN new_grad_applicant_education.grade_point_maximum IS '만점학점';
COMMENT ON COLUMN new_grad_applicant_education.grade_point_earned IS '취득학점';
COMMENT ON COLUMN new_grad_applicant_education.grade_point_converted IS '환산학점';
COMMENT ON COLUMN new_grad_applicant_education.academic_note IS '학업과정중특기사항';
COMMENT ON COLUMN new_grad_applicant_education.graduate_detail_major IS '석사이상세부전공';
COMMENT ON COLUMN new_grad_applicant_education.graduate_thesis_title IS '석사이상논문명';
COMMENT ON COLUMN new_grad_applicant_education.advisor IS '지도교수';
COMMENT ON COLUMN new_grad_applicant_education.is_deleted IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지금은 늘 N: 다시 올리면 그 줄을 실제로 지우고 새로 넣는다(2026-12-15)';
COMMENT ON COLUMN new_grad_applicant_education.created_by IS '등록아이디. 이 줄을 넣은 관리자(마지막으로 올린 사람)의 사번. 다시 올리면 새로 넣으므로 바뀐다. 시스템이 넣으면 SYSTEM';
COMMENT ON COLUMN new_grad_applicant_education.created_at IS '등록일. 이 줄을 넣은 때(마지막으로 올린 때. 다시 올리면 새로 넣으므로 바뀐다)';
COMMENT ON COLUMN new_grad_applicant_education.updated_by IS '수정아이디. 마지막으로 고친 관리자의 사번. 처음 넣을 때는 등록아이디와 같다. 시스템이 고치면 SYSTEM';
COMMENT ON COLUMN new_grad_applicant_education.updated_at IS '수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다';
ALTER TABLE new_grad_applicant_education ADD CONSTRAINT new_grad_applicant_education_recruitment_id_foreign_key FOREIGN KEY (recruitment_id) REFERENCES new_grad_recruitment(recruitment_id);

-- 입력과목
CREATE TABLE new_grad_applicant_course (
  recruitment_id   VARCHAR2(20 CHAR) NOT NULL,
  applicant_number VARCHAR2(20 CHAR) NOT NULL,
  sequence_number  NUMBER(10) NOT NULL,
  grade_year       NUMBER(2),
  course_year      NUMBER(4),
  semester         VARCHAR2(10 CHAR),
  course_type      VARCHAR2(20 CHAR),
  course_name      VARCHAR2(100 CHAR),
  credit           NUMBER(3,1),
  grade            VARCHAR2(5 CHAR),
  remark           VARCHAR2(200 CHAR),
  school_name      VARCHAR2(100 CHAR),
  major_field      VARCHAR2(50 CHAR),
  major_name       VARCHAR2(100 CHAR),
  is_deleted       VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  created_by       VARCHAR2(30 CHAR) NOT NULL,
  created_at       TIMESTAMP NOT NULL,
  updated_by       VARCHAR2(30 CHAR) NOT NULL,
  updated_at       TIMESTAMP NOT NULL,
  CONSTRAINT new_grad_applicant_course_primary_key PRIMARY KEY (recruitment_id, applicant_number, sequence_number),
  CONSTRAINT new_grad_applicant_course_check_1 CHECK (is_deleted IN ('Y', 'N'))
);
COMMENT ON TABLE new_grad_applicant_course IS '입력과목';
COMMENT ON COLUMN new_grad_applicant_course.recruitment_id IS '채용 시즌 → new_grad_recruitment.recruitment_id(3.1)';
COMMENT ON COLUMN new_grad_applicant_course.applicant_number IS '접수번호';
COMMENT ON COLUMN new_grad_applicant_course.sequence_number IS '순번(올릴 때 파일의 줄 순서대로 매김)';
COMMENT ON COLUMN new_grad_applicant_course.grade_year IS '학년';
COMMENT ON COLUMN new_grad_applicant_course.course_year IS '수강년도';
COMMENT ON COLUMN new_grad_applicant_course.semester IS '학기';
COMMENT ON COLUMN new_grad_applicant_course.course_type IS '구분(전공필수 · 전공선택 등)';
COMMENT ON COLUMN new_grad_applicant_course.course_name IS '전공과목명';
COMMENT ON COLUMN new_grad_applicant_course.credit IS '취득학점(이수학점, 예 3)';
COMMENT ON COLUMN new_grad_applicant_course.grade IS '취득학점_1(성적, 예 A+)';
COMMENT ON COLUMN new_grad_applicant_course.remark IS '비고';
COMMENT ON COLUMN new_grad_applicant_course.school_name IS '학교';
COMMENT ON COLUMN new_grad_applicant_course.major_field IS '전공계열';
COMMENT ON COLUMN new_grad_applicant_course.major_name IS '전공';
COMMENT ON COLUMN new_grad_applicant_course.is_deleted IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지금은 늘 N: 다시 올리면 그 줄을 실제로 지우고 새로 넣는다(2026-12-15)';
COMMENT ON COLUMN new_grad_applicant_course.created_by IS '등록아이디. 이 줄을 넣은 관리자(마지막으로 올린 사람)의 사번. 다시 올리면 새로 넣으므로 바뀐다. 시스템이 넣으면 SYSTEM';
COMMENT ON COLUMN new_grad_applicant_course.created_at IS '등록일. 이 줄을 넣은 때(마지막으로 올린 때. 다시 올리면 새로 넣으므로 바뀐다)';
COMMENT ON COLUMN new_grad_applicant_course.updated_by IS '수정아이디. 마지막으로 고친 관리자의 사번. 처음 넣을 때는 등록아이디와 같다. 시스템이 고치면 SYSTEM';
COMMENT ON COLUMN new_grad_applicant_course.updated_at IS '수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다';
ALTER TABLE new_grad_applicant_course ADD CONSTRAINT new_grad_applicant_course_recruitment_id_foreign_key FOREIGN KEY (recruitment_id) REFERENCES new_grad_recruitment(recruitment_id);

-- 어학및자격사항
CREATE TABLE new_grad_applicant_certificate (
  recruitment_id     VARCHAR2(20 CHAR) NOT NULL,
  applicant_number   VARCHAR2(20 CHAR) NOT NULL,
  sequence_number    NUMBER(10) NOT NULL,
  category           VARCHAR2(20 CHAR),
  certificate_name   VARCHAR2(100 CHAR),
  certificate_grade  VARCHAR2(30 CHAR),
  score              NUMBER(6,1),
  maximum_score      NUMBER(6,1),
  acquired_at        TIMESTAMP,
  certificate_number VARCHAR2(50 CHAR),
  test_location      VARCHAR2(100 CHAR),
  is_deleted         VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  created_by         VARCHAR2(30 CHAR) NOT NULL,
  created_at         TIMESTAMP NOT NULL,
  updated_by         VARCHAR2(30 CHAR) NOT NULL,
  updated_at         TIMESTAMP NOT NULL,
  CONSTRAINT new_grad_applicant_certificate_primary_key PRIMARY KEY (recruitment_id, applicant_number, sequence_number),
  CONSTRAINT new_grad_applicant_certificate_check_1 CHECK (is_deleted IN ('Y', 'N'))
);
COMMENT ON TABLE new_grad_applicant_certificate IS '어학및자격사항';
COMMENT ON COLUMN new_grad_applicant_certificate.recruitment_id IS '채용 시즌 → new_grad_recruitment.recruitment_id(3.1)';
COMMENT ON COLUMN new_grad_applicant_certificate.applicant_number IS '접수번호';
COMMENT ON COLUMN new_grad_applicant_certificate.sequence_number IS '순번(올릴 때 파일의 줄 순서대로 매김)';
COMMENT ON COLUMN new_grad_applicant_certificate.category IS 'GBN(어학 · 자격증 구분으로 본다. 확인 필요)';
COMMENT ON COLUMN new_grad_applicant_certificate.certificate_name IS '자격종류';
COMMENT ON COLUMN new_grad_applicant_certificate.certificate_grade IS '자격등급';
COMMENT ON COLUMN new_grad_applicant_certificate.score IS '자격취득점수';
COMMENT ON COLUMN new_grad_applicant_certificate.maximum_score IS '자격만점';
COMMENT ON COLUMN new_grad_applicant_certificate.acquired_at IS '취득일자';
COMMENT ON COLUMN new_grad_applicant_certificate.certificate_number IS '취득번호';
COMMENT ON COLUMN new_grad_applicant_certificate.test_location IS '응시장소';
COMMENT ON COLUMN new_grad_applicant_certificate.is_deleted IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지금은 늘 N: 다시 올리면 그 줄을 실제로 지우고 새로 넣는다(2026-12-15)';
COMMENT ON COLUMN new_grad_applicant_certificate.created_by IS '등록아이디. 이 줄을 넣은 관리자(마지막으로 올린 사람)의 사번. 다시 올리면 새로 넣으므로 바뀐다. 시스템이 넣으면 SYSTEM';
COMMENT ON COLUMN new_grad_applicant_certificate.created_at IS '등록일. 이 줄을 넣은 때(마지막으로 올린 때. 다시 올리면 새로 넣으므로 바뀐다)';
COMMENT ON COLUMN new_grad_applicant_certificate.updated_by IS '수정아이디. 마지막으로 고친 관리자의 사번. 처음 넣을 때는 등록아이디와 같다. 시스템이 고치면 SYSTEM';
COMMENT ON COLUMN new_grad_applicant_certificate.updated_at IS '수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다';
ALTER TABLE new_grad_applicant_certificate ADD CONSTRAINT new_grad_applicant_certificate_recruitment_id_foreign_key FOREIGN KEY (recruitment_id) REFERENCES new_grad_recruitment(recruitment_id);

-- 수상경력
CREATE TABLE new_grad_applicant_award (
  recruitment_id     VARCHAR2(20 CHAR) NOT NULL,
  applicant_number   VARCHAR2(20 CHAR) NOT NULL,
  sequence_number    NUMBER(10) NOT NULL,
  award_type         VARCHAR2(20 CHAR),
  award_year_month   VARCHAR2(6 CHAR),
  award_name         VARCHAR2(200 CHAR),
  award_organization VARCHAR2(100 CHAR),
  award_detail       CLOB,
  season_id          VARCHAR2(50 CHAR),
  is_deleted         VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  created_by         VARCHAR2(30 CHAR) NOT NULL,
  created_at         TIMESTAMP NOT NULL,
  updated_by         VARCHAR2(30 CHAR) NOT NULL,
  updated_at         TIMESTAMP NOT NULL,
  CONSTRAINT new_grad_applicant_award_primary_key PRIMARY KEY (recruitment_id, applicant_number, sequence_number),
  CONSTRAINT new_grad_applicant_award_check_1 CHECK (is_deleted IN ('Y', 'N'))
);
COMMENT ON TABLE new_grad_applicant_award IS '수상경력';
COMMENT ON COLUMN new_grad_applicant_award.recruitment_id IS '채용 시즌 → new_grad_recruitment.recruitment_id(3.1)';
COMMENT ON COLUMN new_grad_applicant_award.applicant_number IS '접수번호';
COMMENT ON COLUMN new_grad_applicant_award.sequence_number IS '순번(파일의 "입력순서")';
COMMENT ON COLUMN new_grad_applicant_award.award_type IS '구분';
COMMENT ON COLUMN new_grad_applicant_award.award_year_month IS '수상년월 ''YYYYMM''';
COMMENT ON COLUMN new_grad_applicant_award.award_name IS '수상명';
COMMENT ON COLUMN new_grad_applicant_award.award_organization IS '수상단체';
COMMENT ON COLUMN new_grad_applicant_award.award_detail IS '수상상세설명';
COMMENT ON COLUMN new_grad_applicant_award.season_id IS 'SEASONID(뜻 확인 필요)';
COMMENT ON COLUMN new_grad_applicant_award.is_deleted IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지금은 늘 N: 다시 올리면 그 줄을 실제로 지우고 새로 넣는다(2026-12-15)';
COMMENT ON COLUMN new_grad_applicant_award.created_by IS '등록아이디. 이 줄을 넣은 관리자(마지막으로 올린 사람)의 사번. 다시 올리면 새로 넣으므로 바뀐다. 시스템이 넣으면 SYSTEM';
COMMENT ON COLUMN new_grad_applicant_award.created_at IS '등록일. 이 줄을 넣은 때(마지막으로 올린 때. 다시 올리면 새로 넣으므로 바뀐다)';
COMMENT ON COLUMN new_grad_applicant_award.updated_by IS '수정아이디. 마지막으로 고친 관리자의 사번. 처음 넣을 때는 등록아이디와 같다. 시스템이 고치면 SYSTEM';
COMMENT ON COLUMN new_grad_applicant_award.updated_at IS '수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다';
ALTER TABLE new_grad_applicant_award ADD CONSTRAINT new_grad_applicant_award_recruitment_id_foreign_key FOREIGN KEY (recruitment_id) REFERENCES new_grad_recruitment(recruitment_id);

-- 대내외활동
CREATE TABLE new_grad_applicant_activity (
  recruitment_id   VARCHAR2(20 CHAR) NOT NULL,
  applicant_number VARCHAR2(20 CHAR) NOT NULL,
  sequence_number  NUMBER(10) NOT NULL,
  category_code    VARCHAR2(20 CHAR),
  category         VARCHAR2(20 CHAR),
  activity_type    VARCHAR2(30 CHAR),
  start_year_month VARCHAR2(6 CHAR),
  end_year_month   VARCHAR2(6 CHAR),
  activity_name    VARCHAR2(200 CHAR),
  activity_detail  CLOB,
  is_deleted       VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  created_by       VARCHAR2(30 CHAR) NOT NULL,
  created_at       TIMESTAMP NOT NULL,
  updated_by       VARCHAR2(30 CHAR) NOT NULL,
  updated_at       TIMESTAMP NOT NULL,
  CONSTRAINT new_grad_applicant_activity_primary_key PRIMARY KEY (recruitment_id, applicant_number, sequence_number),
  CONSTRAINT new_grad_applicant_activity_check_1 CHECK (is_deleted IN ('Y', 'N'))
);
COMMENT ON TABLE new_grad_applicant_activity IS '대내외활동';
COMMENT ON COLUMN new_grad_applicant_activity.recruitment_id IS '채용 시즌 → new_grad_recruitment.recruitment_id(3.1)';
COMMENT ON COLUMN new_grad_applicant_activity.applicant_number IS '접수번호';
COMMENT ON COLUMN new_grad_applicant_activity.sequence_number IS '순번(파일의 "입력순서")';
COMMENT ON COLUMN new_grad_applicant_activity.category_code IS 'GBNCD(구분의 코드로 본다. 확인 필요)';
COMMENT ON COLUMN new_grad_applicant_activity.category IS '구분';
COMMENT ON COLUMN new_grad_applicant_activity.activity_type IS '활동구분';
COMMENT ON COLUMN new_grad_applicant_activity.start_year_month IS '시작년월 ''YYYYMM''';
COMMENT ON COLUMN new_grad_applicant_activity.end_year_month IS '종료년월 ''YYYYMM''';
COMMENT ON COLUMN new_grad_applicant_activity.activity_name IS '활동명';
COMMENT ON COLUMN new_grad_applicant_activity.activity_detail IS '활동상세설명';
COMMENT ON COLUMN new_grad_applicant_activity.is_deleted IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지금은 늘 N: 다시 올리면 그 줄을 실제로 지우고 새로 넣는다(2026-12-15)';
COMMENT ON COLUMN new_grad_applicant_activity.created_by IS '등록아이디. 이 줄을 넣은 관리자(마지막으로 올린 사람)의 사번. 다시 올리면 새로 넣으므로 바뀐다. 시스템이 넣으면 SYSTEM';
COMMENT ON COLUMN new_grad_applicant_activity.created_at IS '등록일. 이 줄을 넣은 때(마지막으로 올린 때. 다시 올리면 새로 넣으므로 바뀐다)';
COMMENT ON COLUMN new_grad_applicant_activity.updated_by IS '수정아이디. 마지막으로 고친 관리자의 사번. 처음 넣을 때는 등록아이디와 같다. 시스템이 고치면 SYSTEM';
COMMENT ON COLUMN new_grad_applicant_activity.updated_at IS '수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다';
ALTER TABLE new_grad_applicant_activity ADD CONSTRAINT new_grad_applicant_activity_recruitment_id_foreign_key FOREIGN KEY (recruitment_id) REFERENCES new_grad_recruitment(recruitment_id);

-- 경력사항
CREATE TABLE new_grad_applicant_career (
  recruitment_id   VARCHAR2(20 CHAR) NOT NULL,
  applicant_number VARCHAR2(20 CHAR) NOT NULL,
  sequence_number  NUMBER(10) NOT NULL,
  company_name     VARCHAR2(100 CHAR),
  is_employed      VARCHAR2(1 CHAR),
  join_year_month  VARCHAR2(6 CHAR),
  leave_year_month VARCHAR2(6 CHAR),
  department       VARCHAR2(100 CHAR),
  position         VARCHAR2(50 CHAR),
  job_duty         VARCHAR2(100 CHAR),
  location         VARCHAR2(100 CHAR),
  is_intern        VARCHAR2(1 CHAR),
  career_detail    CLOB,
  is_deleted       VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  created_by       VARCHAR2(30 CHAR) NOT NULL,
  created_at       TIMESTAMP NOT NULL,
  updated_by       VARCHAR2(30 CHAR) NOT NULL,
  updated_at       TIMESTAMP NOT NULL,
  CONSTRAINT new_grad_applicant_career_primary_key PRIMARY KEY (recruitment_id, applicant_number, sequence_number),
  CONSTRAINT new_grad_applicant_career_check_1 CHECK (is_deleted IN ('Y', 'N')),
  CONSTRAINT new_grad_applicant_career_check_2 CHECK (is_employed IS NULL OR is_employed IN ('Y', 'N')),
  CONSTRAINT new_grad_applicant_career_check_3 CHECK (is_intern IS NULL OR is_intern IN ('Y', 'N'))
);
COMMENT ON TABLE new_grad_applicant_career IS '경력사항';
COMMENT ON COLUMN new_grad_applicant_career.recruitment_id IS '채용 시즌 → new_grad_recruitment.recruitment_id(3.1)';
COMMENT ON COLUMN new_grad_applicant_career.applicant_number IS '접수번호';
COMMENT ON COLUMN new_grad_applicant_career.sequence_number IS '순번(파일의 "경력입력순서")';
COMMENT ON COLUMN new_grad_applicant_career.company_name IS '근무처';
COMMENT ON COLUMN new_grad_applicant_career.is_employed IS '재직여부 Y · N';
COMMENT ON COLUMN new_grad_applicant_career.join_year_month IS '입사년월 ''YYYYMM''';
COMMENT ON COLUMN new_grad_applicant_career.leave_year_month IS '퇴직년월 ''YYYYMM''. 재직 중이면 NULL';
COMMENT ON COLUMN new_grad_applicant_career.department IS '부서명';
COMMENT ON COLUMN new_grad_applicant_career.position IS '직위';
COMMENT ON COLUMN new_grad_applicant_career.job_duty IS '직무';
COMMENT ON COLUMN new_grad_applicant_career.location IS '소재지';
COMMENT ON COLUMN new_grad_applicant_career.is_intern IS '인턴여부 Y · N';
COMMENT ON COLUMN new_grad_applicant_career.career_detail IS '경력상세설명';
COMMENT ON COLUMN new_grad_applicant_career.is_deleted IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지금은 늘 N: 다시 올리면 그 줄을 실제로 지우고 새로 넣는다(2026-12-15)';
COMMENT ON COLUMN new_grad_applicant_career.created_by IS '등록아이디. 이 줄을 넣은 관리자(마지막으로 올린 사람)의 사번. 다시 올리면 새로 넣으므로 바뀐다. 시스템이 넣으면 SYSTEM';
COMMENT ON COLUMN new_grad_applicant_career.created_at IS '등록일. 이 줄을 넣은 때(마지막으로 올린 때. 다시 올리면 새로 넣으므로 바뀐다)';
COMMENT ON COLUMN new_grad_applicant_career.updated_by IS '수정아이디. 마지막으로 고친 관리자의 사번. 처음 넣을 때는 등록아이디와 같다. 시스템이 고치면 SYSTEM';
COMMENT ON COLUMN new_grad_applicant_career.updated_at IS '수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다';
ALTER TABLE new_grad_applicant_career ADD CONSTRAINT new_grad_applicant_career_recruitment_id_foreign_key FOREIGN KEY (recruitment_id) REFERENCES new_grad_recruitment(recruitment_id);

-- 에세이
CREATE TABLE new_grad_applicant_essay (
  recruitment_id   VARCHAR2(20 CHAR) NOT NULL,
  applicant_number VARCHAR2(20 CHAR) NOT NULL,
  rw               VARCHAR2(50 CHAR),
  essay_topic_1    VARCHAR2(500 CHAR),
  essay_1          CLOB,
  essay_topic_2    VARCHAR2(500 CHAR),
  essay_2          CLOB,
  essay_topic_3    VARCHAR2(500 CHAR),
  essay_3          CLOB,
  essay_topic_4    VARCHAR2(500 CHAR),
  essay_4          CLOB,
  is_deleted       VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL,
  created_by       VARCHAR2(30 CHAR) NOT NULL,
  created_at       TIMESTAMP NOT NULL,
  updated_by       VARCHAR2(30 CHAR) NOT NULL,
  updated_at       TIMESTAMP NOT NULL,
  CONSTRAINT new_grad_applicant_essay_primary_key PRIMARY KEY (recruitment_id, applicant_number),
  CONSTRAINT new_grad_applicant_essay_check_1 CHECK (is_deleted IN ('Y', 'N'))
);
COMMENT ON TABLE new_grad_applicant_essay IS '에세이';
COMMENT ON COLUMN new_grad_applicant_essay.recruitment_id IS '채용 시즌 → new_grad_recruitment.recruitment_id(3.1)';
COMMENT ON COLUMN new_grad_applicant_essay.applicant_number IS '접수번호';
COMMENT ON COLUMN new_grad_applicant_essay.rw IS 'RW(뜻 확인 필요)';
COMMENT ON COLUMN new_grad_applicant_essay.essay_topic_1 IS '에세이주제1';
COMMENT ON COLUMN new_grad_applicant_essay.essay_1 IS '에세이1';
COMMENT ON COLUMN new_grad_applicant_essay.essay_topic_2 IS '에세이주제2';
COMMENT ON COLUMN new_grad_applicant_essay.essay_2 IS '에세이2';
COMMENT ON COLUMN new_grad_applicant_essay.essay_topic_3 IS '에세이주제3';
COMMENT ON COLUMN new_grad_applicant_essay.essay_3 IS '에세이3';
COMMENT ON COLUMN new_grad_applicant_essay.essay_topic_4 IS '에세이주제4';
COMMENT ON COLUMN new_grad_applicant_essay.essay_4 IS '에세이4';
COMMENT ON COLUMN new_grad_applicant_essay.is_deleted IS '삭제 유무. N = 쓰는 줄, Y = 지운 줄. 넣을 때 N(기본값). 지금은 늘 N: 다시 올리면 그 줄을 실제로 지우고 새로 넣는다(2026-12-15)';
COMMENT ON COLUMN new_grad_applicant_essay.created_by IS '등록아이디. 이 줄을 넣은 관리자(마지막으로 올린 사람)의 사번. 다시 올리면 새로 넣으므로 바뀐다. 시스템이 넣으면 SYSTEM';
COMMENT ON COLUMN new_grad_applicant_essay.created_at IS '등록일. 이 줄을 넣은 때(마지막으로 올린 때. 다시 올리면 새로 넣으므로 바뀐다)';
COMMENT ON COLUMN new_grad_applicant_essay.updated_by IS '수정아이디. 마지막으로 고친 관리자의 사번. 처음 넣을 때는 등록아이디와 같다. 시스템이 고치면 SYSTEM';
COMMENT ON COLUMN new_grad_applicant_essay.updated_at IS '수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다';
ALTER TABLE new_grad_applicant_essay ADD CONSTRAINT new_grad_applicant_essay_recruitment_id_foreign_key FOREIGN KEY (recruitment_id) REFERENCES new_grad_recruitment(recruitment_id);
