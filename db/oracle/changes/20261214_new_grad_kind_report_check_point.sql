-- 신입 면접 종류별 리포트(면접별 요약 + 확인할 점) 표 둘을 더하고, 질문 묶음 · 질문이 그것을 가리키게 한다(2026-12-14. 이식 P017).
--
-- 만드는 순서(2026-12-14 사용자 결정): 사전 리포트(공통 부분) → 면접 종류별 리포트(질문 유형마다 요약 한 칸 + 확인할 점 하나) → 질문(확인할 점 하나에서 하나).
-- 언제 쓰나: 2026-12-14(P017) 전의 schema.sql 로 만든 스키마에 이 판의 backend 를 올리기 전에 한 번.
--            새 backend 는 ddl-auto=validate 라 아래 표 · 칸이 없으면 뜨지 않는다. 처음 설치하는 스키마에는 필요 없다(지금 schema.sql 과
--            design-constraints.sql 에 들어 있다).
-- 무엇을:   새 표 new_grad_interview_kind_report(지원자 × 면접 종류마다. ID 는 new_grad_sequence 로 NGK…)
--            새 표 new_grad_check_point(그 리포트의 칸: 질문 유형마다 요약 + 확인할 점. ID 는 question_sequence 로 NGC…)
--            더함 new_grad_question_set.kind_report_id VARCHAR2(20 CHAR), new_grad_question.check_point_id VARCHAR2(20 CHAR)
--            더함 CHECK 16개 · 유니크 3개 · 외래 키 7개 · 인덱스 7개(schema.sql · design-constraints.sql 과 같은 이름)
--            지움 없음. 사전 리포트 표(new_grad_pre_interview_report)는 바꾸지 않는다.
-- 이미 있는 줄: 지금까지 만든 질문은 확인할 점이 없다(kind_report_id · check_point_id NULL). 면접 종류별 리포트는 다음 저녁 자동 생성이나
--            "사전 리포트 다시 만들기" · 질문 다시 만들기 때 만들어진다.
-- 개발 DB:  표 이름에 접두사가 붙어 있으면(DEV_ 등) 아래 prefix 값을 바꾼다(제약 · 인덱스 이름에도 같은 접두사를 붙인다).
-- 다시 돌려도 된다: 표 · 칸 · 제약 · 인덱스가 이미 있으면 건너뛴다.
-- 확인하지 못했다: 외부 PC 에 Oracle 이 없어 실제 Oracle 에서 돌려 보지 못했다. 먼저 개발 스키마에서 돌려 본다.

SET SERVEROUTPUT ON

DECLARE
  prefix VARCHAR2(10) := '';
  n NUMBER;
  k VARCHAR2(128);
  c VARCHAR2(128);

  FUNCTION t(name VARCHAR2) RETURN VARCHAR2 IS
  BEGIN
    RETURN UPPER(prefix) || UPPER(name);
  END;

  PROCEDURE add_column(tbl VARCHAR2, col VARCHAR2, def VARCHAR2) IS
    x NUMBER;
  BEGIN
    SELECT COUNT(*) INTO x FROM user_tab_columns WHERE table_name = t(tbl) AND column_name = UPPER(col);
    IF x = 0 THEN
      EXECUTE IMMEDIATE 'ALTER TABLE ' || t(tbl) || ' ADD (' || col || ' ' || def || ')';
      DBMS_OUTPUT.PUT_LINE('칸 더함: ' || t(tbl) || '.' || UPPER(col));
    ELSE
      DBMS_OUTPUT.PUT_LINE('칸 있음(건너뜀): ' || t(tbl) || '.' || UPPER(col));
    END IF;
  END;

  PROCEDURE add_constraint(tbl VARCHAR2, name VARCHAR2, body VARCHAR2) IS
    x NUMBER;
  BEGIN
    SELECT COUNT(*) INTO x FROM user_constraints WHERE constraint_name = t(name);
    IF x = 0 THEN
      EXECUTE IMMEDIATE 'ALTER TABLE ' || t(tbl) || ' ADD CONSTRAINT ' || t(name) || ' ' || body;
      DBMS_OUTPUT.PUT_LINE('제약 더함: ' || t(name));
    END IF;
  END;

  PROCEDURE add_index(name VARCHAR2, tbl VARCHAR2, cols VARCHAR2, uniq BOOLEAN DEFAULT FALSE) IS
    x NUMBER;
  BEGIN
    SELECT COUNT(*) INTO x FROM user_indexes WHERE index_name = t(name);
    IF x = 0 THEN
      EXECUTE IMMEDIATE 'CREATE ' || CASE WHEN uniq THEN 'UNIQUE ' ELSE '' END || 'INDEX ' || t(name) || ' ON ' || t(tbl) || ' (' || cols || ')';
      DBMS_OUTPUT.PUT_LINE('인덱스 더함: ' || t(name));
    END IF;
  END;
BEGIN
  k := 'new_grad_interview_kind_report';
  c := 'new_grad_check_point';

  -- 1. 면접 종류별 리포트
  SELECT COUNT(*) INTO n FROM user_tables WHERE table_name = t(k);
  IF n = 0 THEN
    EXECUTE IMMEDIATE 'CREATE TABLE ' || t(k) || ' ('
      || ' kind_report_id VARCHAR2(20 CHAR) NOT NULL,'
      || ' recruitment_id VARCHAR2(20 CHAR) NOT NULL,'
      || ' applicant_number VARCHAR2(20 CHAR) NOT NULL,'
      || ' agent_id VARCHAR2(20 CHAR) NOT NULL,'
      || ' pre_interview_report_id VARCHAR2(20 CHAR),'
      || ' generation_status VARCHAR2(20 CHAR) NOT NULL,'
      || ' attempt_count NUMBER(2) DEFAULT 1 NOT NULL,'
      || ' last_attempted_at TIMESTAMP NOT NULL,'
      || ' next_attempt_at TIMESTAMP,'
      || ' failure_reason VARCHAR2(1000 CHAR),'
      || ' ai_model_name VARCHAR2(100 CHAR),'
      || ' prompt_version VARCHAR2(30 CHAR),'
      || ' creation_cause VARCHAR2(30 CHAR) NOT NULL,'
      || ' is_current VARCHAR2(1 CHAR) DEFAULT ''N'' NOT NULL,'
      || ' needs_regeneration VARCHAR2(1 CHAR) DEFAULT ''N'' NOT NULL,'
      || ' needs_regeneration_cause VARCHAR2(30 CHAR),'
      || ' generated_at TIMESTAMP,'
      || ' is_deleted VARCHAR2(1 CHAR) DEFAULT ''N'' NOT NULL,'
      || ' created_by VARCHAR2(30 CHAR) NOT NULL,'
      || ' created_at TIMESTAMP NOT NULL,'
      || ' updated_by VARCHAR2(30 CHAR) NOT NULL,'
      || ' updated_at TIMESTAMP NOT NULL,'
      || ' PRIMARY KEY (kind_report_id))';
    EXECUTE IMMEDIATE 'COMMENT ON TABLE ' || t(k) || ' IS ''면접 종류별 리포트(지원자 × 면접 종류마다 요약 + 확인할 점을 한 번 만든 것)''';
    DBMS_OUTPUT.PUT_LINE('표 만듦: ' || t(k));
  ELSE
    DBMS_OUTPUT.PUT_LINE('표 있음(건너뜀): ' || t(k));
  END IF;
  add_constraint(k, k || '_check_1', 'CHECK (is_deleted IN (''Y'', ''N''))');
  add_constraint(k, k || '_check_2', 'CHECK (REGEXP_LIKE(kind_report_id, ''^NGK[0-9]{16}$''))');
  add_constraint(k, k || '_check_3', 'CHECK (generation_status IN (''RUNNING'', ''RETRY'', ''SUCCEEDED'', ''FAILED''))');
  add_constraint(k, k || '_check_4',
    'CHECK ((generation_status = ''RETRY'' AND next_attempt_at IS NOT NULL) OR (generation_status <> ''RETRY'' AND next_attempt_at IS NULL))');
  add_constraint(k, k || '_check_5', 'CHECK (is_current = ''N'' OR generation_status = ''SUCCEEDED'')');
  add_constraint(k, k || '_check_6', 'CHECK (attempt_count >= 1)');
  add_constraint(k, k || '_check_7', 'CHECK (creation_cause IN (''FIRST'', ''APPLICANT_INFO_CHANGED'', ''MANUAL''))');
  add_constraint(k, k || '_check_8',
    'CHECK (needs_regeneration_cause IS NULL OR needs_regeneration_cause IN (''FIRST'', ''APPLICANT_INFO_CHANGED'', ''MANUAL''))');
  add_constraint(k, k || '_check_9', 'CHECK (is_current IN (''Y'', ''N''))');
  add_constraint(k, k || '_check_10', 'CHECK (needs_regeneration IN (''Y'', ''N''))');
  add_constraint(k, k || '_check_11', 'CHECK (needs_regeneration = ''N'' OR needs_regeneration_cause IS NOT NULL)');
  add_constraint(k, k || '_recruitment_id_foreign_key', 'FOREIGN KEY (recruitment_id) REFERENCES ' || t('new_grad_recruitment') || '(recruitment_id)');
  add_constraint(k, k || '_agent_id_foreign_key', 'FOREIGN KEY (agent_id) REFERENCES ' || t('agent') || '(agent_id)');
  add_constraint(k, k || '_pre_interview_report_id_foreign_key',
    'FOREIGN KEY (pre_interview_report_id) REFERENCES ' || t('new_grad_pre_interview_report') || '(pre_interview_report_id)');
  add_index(k || '_current_unique', k,
    'CASE WHEN is_current = ''Y'' AND is_deleted = ''N'' THEN recruitment_id END,'
    || ' CASE WHEN is_current = ''Y'' AND is_deleted = ''N'' THEN applicant_number END,'
    || ' CASE WHEN is_current = ''Y'' AND is_deleted = ''N'' THEN agent_id END', TRUE);
  add_index(k || '_recruitment_id_applicant_number_index', k, 'recruitment_id, applicant_number');
  add_index(k || '_agent_id_index', k, 'agent_id');
  add_index(k || '_pre_interview_report_id_index', k, 'pre_interview_report_id');
  add_index(k || '_generation_status_next_attempt_at_index', k, 'generation_status, next_attempt_at');

  -- 2. 그 리포트의 칸: 질문 유형마다 요약 + 확인할 점
  SELECT COUNT(*) INTO n FROM user_tables WHERE table_name = t(c);
  IF n = 0 THEN
    EXECUTE IMMEDIATE 'CREATE TABLE ' || t(c) || ' ('
      || ' check_point_id VARCHAR2(20 CHAR) NOT NULL,'
      || ' kind_report_id VARCHAR2(20 CHAR) NOT NULL,'
      || ' sequence_number NUMBER(3) NOT NULL,'
      || ' question_type_id VARCHAR2(20 CHAR) NOT NULL,'
      || ' question_type_name VARCHAR2(100 CHAR) NOT NULL,'
      || ' summary VARCHAR2(1000 CHAR) NOT NULL,'
      || ' sources VARCHAR2(500 CHAR),'
      || ' title VARCHAR2(200 CHAR),'
      || ' content VARCHAR2(1000 CHAR),'
      || ' is_deleted VARCHAR2(1 CHAR) DEFAULT ''N'' NOT NULL,'
      || ' created_by VARCHAR2(30 CHAR) NOT NULL,'
      || ' created_at TIMESTAMP NOT NULL,'
      || ' updated_by VARCHAR2(30 CHAR) NOT NULL,'
      || ' updated_at TIMESTAMP NOT NULL,'
      || ' PRIMARY KEY (check_point_id))';
    EXECUTE IMMEDIATE 'COMMENT ON TABLE ' || t(c) || ' IS ''면접 종류별 요약과 확인할 점(질문 유형마다 한 줄)''';
    EXECUTE IMMEDIATE 'COMMENT ON COLUMN ' || t(c) || '.summary IS ''요약: 이 질문 유형과 관계있는, 지원자 정보에 적힌 사실 1 ~ 2문장''';
    EXECUTE IMMEDIATE 'COMMENT ON COLUMN ' || t(c) || '.sources IS ''요약의 근거가 된 지원자 정보 항목 이름을 쉼표로 이은 것''';
    EXECUTE IMMEDIATE 'COMMENT ON COLUMN ' || t(c) || '.title IS ''확인할 점의 제목(면접 중 핵심 검증사항). 만들지 못했으면 NULL''';
    EXECUTE IMMEDIATE 'COMMENT ON COLUMN ' || t(c) || '.content IS ''확인할 점의 설명: 무엇을 물어 확인할지''';
    DBMS_OUTPUT.PUT_LINE('표 만듦: ' || t(c));
  ELSE
    DBMS_OUTPUT.PUT_LINE('표 있음(건너뜀): ' || t(c));
  END IF;
  add_constraint(c, c || '_order_unique', 'UNIQUE (kind_report_id, sequence_number)');
  add_constraint(c, c || '_type_unique', 'UNIQUE (kind_report_id, question_type_id)');
  add_constraint(c, c || '_check_1', 'CHECK (is_deleted IN (''Y'', ''N''))');
  add_constraint(c, c || '_check_2', 'CHECK (REGEXP_LIKE(check_point_id, ''^NGC[0-9]{16}$''))');
  add_constraint(c, c || '_check_3', 'CHECK (sequence_number >= 1)');
  add_constraint(c, c || '_check_4', 'CHECK ((title IS NULL AND content IS NULL) OR (title IS NOT NULL AND content IS NOT NULL))');
  add_constraint(c, c || '_kind_report_id_foreign_key', 'FOREIGN KEY (kind_report_id) REFERENCES ' || t(k) || '(kind_report_id)');
  add_constraint(c, c || '_question_type_id_foreign_key', 'FOREIGN KEY (question_type_id) REFERENCES ' || t('question_type') || '(question_type_id)');
  add_index(c || '_question_type_id_index', c, 'question_type_id');

  -- 3. 질문 묶음: 만들 때 쓴 면접 종류별 리포트
  add_column('new_grad_question_set', 'kind_report_id', 'VARCHAR2(20 CHAR)');
  EXECUTE IMMEDIATE 'COMMENT ON COLUMN ' || t('new_grad_question_set') || '.kind_report_id IS '
    || '''만들 때 쓴 면접 종류별 리포트 → new_grad_interview_kind_report.kind_report_id. 없었거나 실패했으면 NULL''';
  add_constraint('new_grad_question_set', 'new_grad_question_set_kind_report_id_foreign_key',
    'FOREIGN KEY (kind_report_id) REFERENCES ' || t(k) || '(kind_report_id)');
  add_index('new_grad_question_set_kind_report_id_index', 'new_grad_question_set', 'kind_report_id');

  -- 4. 질문: 바탕 확인할 점
  add_column('new_grad_question', 'check_point_id', 'VARCHAR2(20 CHAR)');
  EXECUTE IMMEDIATE 'COMMENT ON COLUMN ' || t('new_grad_question') || '.check_point_id IS '
    || '''바탕 확인할 점 → new_grad_check_point.check_point_id. 확인할 점에서 만든 준비된 질문만 채운다''';
  add_constraint('new_grad_question', 'new_grad_question_check_6',
    'CHECK (check_point_id IS NULL OR (parent_question_id IS NULL AND is_fallback = ''N''))');
  add_constraint('new_grad_question', 'new_grad_question_check_point_id_foreign_key',
    'FOREIGN KEY (check_point_id) REFERENCES ' || t(c) || '(check_point_id)');
  add_index('new_grad_question_check_point_id_index', 'new_grad_question', 'check_point_id');
  COMMIT;
END;
/
