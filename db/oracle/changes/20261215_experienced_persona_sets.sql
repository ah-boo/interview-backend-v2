-- 경력 페르소나 묶음(2026-12-15. 기본 질문의 말투만 페르소나마다 바꾼 묶음. 신입 P025 와 같다. 이식 P032, 경력 E3).
--
-- 언제 쓰나: P031 까지 적용한 스키마에 이 판의 backend 를 올리기 전에 한 번. 새 backend 는 ddl-auto=validate 라 아래 칸이 없으면 뜨지 않는다.
--            처음 설치하는 스키마에는 필요 없다(지금 schema.sql · design-constraints.sql 에 들어 있다).
-- 무엇을:
--   experienced_question_set
--     더함 default_question_set_id VARCHAR2(20 CHAR)(페르소나 묶음이 바탕으로 한 기본 묶음), 외래 키 · 찾기용 인덱스
--     바꿈 exp_question_set_check_3: creator_kind 에 'PERSONA'
--     바꿈 exp_question_set_check_4: 면접위원 사번이 비는 쪽을 DEFAULT · PERSONA 로
--     더함 exp_question_set_check_14: PERSONA 묶음 ⇔ persona_id · default_question_set_id 가 있다
--     바꿈 exp_question_set_current_unique 인덱스: 끝에 (PERSONA 면 persona_id, 아니면 '-')를 더한다(페르소나마다 지금 쓰는 묶음 하나)
--   experienced_question
--     더함 default_question_id VARCHAR2(20 CHAR)(페르소나 묶음의 줄 → 짝인 기본 줄), exp_question_check_8, 외래 키 · 찾기용 인덱스
--   지금 있는 줄은 그대로다(새 칸은 NULL). 기본 묶음의 persona_id 는 지우지 않는다(만들 때 쓴 페르소나의 기록이다).
-- 개발 DB:  표 이름에 접두사가 붙어 있으면(DEV_ 등) 아래 prefix 값을 바꾼다(제약 · 인덱스 이름에도 같은 접두사를 붙인다).
-- 다시 돌려도 된다: 더하는 것은 있으면 건너뛰고, 바꾸는 제약 · 인덱스는 지우고 다시 만든다.
-- 확인하지 못했다: 외부 PC 에 Oracle 이 없어 실제 Oracle 에서 돌려 보지 못했다. 먼저 개발 스키마에서 돌려 본다.
--            유니크 인덱스를 지우고 다시 만드는 사이에는 backend 를 내려 둔다.

SET SERVEROUTPUT ON

DECLARE
  prefix VARCHAR2(10) := '';
  s VARCHAR2(128) := 'experienced_question_set';
  q VARCHAR2(128) := 'experienced_question';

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
    ELSE
      DBMS_OUTPUT.PUT_LINE('제약 있음(건너뜀): ' || t(name));
    END IF;
  END;

  PROCEDURE replace_constraint(tbl VARCHAR2, name VARCHAR2, body VARCHAR2) IS
    x NUMBER;
  BEGIN
    SELECT COUNT(*) INTO x FROM user_constraints WHERE constraint_name = t(name);
    IF x > 0 THEN
      EXECUTE IMMEDIATE 'ALTER TABLE ' || t(tbl) || ' DROP CONSTRAINT ' || t(name);
    END IF;
    EXECUTE IMMEDIATE 'ALTER TABLE ' || t(tbl) || ' ADD CONSTRAINT ' || t(name) || ' ' || body;
    DBMS_OUTPUT.PUT_LINE('제약 바꿈: ' || t(name));
  END;

  PROCEDURE add_index(name VARCHAR2, tbl VARCHAR2, cols VARCHAR2) IS
    x NUMBER;
  BEGIN
    SELECT COUNT(*) INTO x FROM user_indexes WHERE index_name = t(name);
    IF x = 0 THEN
      EXECUTE IMMEDIATE 'CREATE INDEX ' || t(name) || ' ON ' || t(tbl) || ' (' || cols || ')';
      DBMS_OUTPUT.PUT_LINE('인덱스 더함: ' || t(name));
    ELSE
      DBMS_OUTPUT.PUT_LINE('인덱스 있음(건너뜀): ' || t(name));
    END IF;
  END;

  PROCEDURE replace_unique_index(name VARCHAR2, tbl VARCHAR2, cols VARCHAR2) IS
    x NUMBER;
  BEGIN
    SELECT COUNT(*) INTO x FROM user_indexes WHERE index_name = t(name);
    IF x > 0 THEN
      EXECUTE IMMEDIATE 'DROP INDEX ' || t(name);
    END IF;
    EXECUTE IMMEDIATE 'CREATE UNIQUE INDEX ' || t(name) || ' ON ' || t(tbl) || ' (' || cols || ')';
    DBMS_OUTPUT.PUT_LINE('인덱스 바꿈: ' || t(name));
  END;
BEGIN
  add_column(s, 'default_question_set_id', 'VARCHAR2(20 CHAR)');
  replace_constraint(s, 'exp_question_set_check_3', 'CHECK (creator_kind IN (''DEFAULT'', ''INTERVIEWER'', ''PERSONA''))');
  replace_constraint(s, 'exp_question_set_check_4',
    'CHECK ((creator_kind IN (''DEFAULT'', ''PERSONA'') AND interviewer_employee_number IS NULL) OR (creator_kind = ''INTERVIEWER'' AND interviewer_employee_number IS NOT NULL))');
  add_constraint(s, 'exp_question_set_check_14',
    'CHECK ((creator_kind = ''PERSONA'' AND persona_id IS NOT NULL AND default_question_set_id IS NOT NULL) OR (creator_kind <> ''PERSONA'' AND default_question_set_id IS NULL))');
  add_constraint(s, 'exp_question_set_default_question_set_id_foreign_key',
    'FOREIGN KEY (default_question_set_id) REFERENCES ' || t(s) || '(question_set_id)');
  add_index('exp_question_set_default_question_set_id_index', s, 'default_question_set_id');
  replace_unique_index('exp_question_set_current_unique', s,
    'CASE WHEN is_current = ''Y'' AND is_deleted = ''N'' THEN applicant_number END, '
    || 'CASE WHEN is_current = ''Y'' AND is_deleted = ''N'' THEN agent_id END, '
    || 'CASE WHEN is_current = ''Y'' AND is_deleted = ''N'' THEN NVL(interviewer_employee_number, ''-'') END, '
    || 'CASE WHEN is_current = ''Y'' AND is_deleted = ''N'' THEN CASE WHEN creator_kind = ''PERSONA'' THEN persona_id ELSE ''-'' END END');

  add_column(q, 'default_question_id', 'VARCHAR2(20 CHAR)');
  add_constraint(q, 'exp_question_check_8', 'CHECK (default_question_id IS NULL OR default_question_id <> question_id)');
  add_constraint(q, 'exp_question_default_question_id_foreign_key',
    'FOREIGN KEY (default_question_id) REFERENCES ' || t(q) || '(question_id)');
  add_index('exp_question_default_question_id_index', q, 'default_question_id');

  EXECUTE IMMEDIATE 'COMMENT ON COLUMN ' || t(s) || '.creator_kind IS ''만든 쪽 DEFAULT(기본) · INTERVIEWER(면접위원) · PERSONA(페르소나 묶음: 기본 묶음의 말투만 그 페르소나로 바꾼 것. 2026-12-15)''';
  EXECUTE IMMEDIATE 'COMMENT ON COLUMN ' || t(s) || '.persona_id IS ''만들 때 쓴 페르소나 → persona.persona_id. NULL = 페르소나 없이(2026-12-15 부터 기본 묶음은 늘 NULL). 페르소나 묶음은 반드시''';
  EXECUTE IMMEDIATE 'COMMENT ON COLUMN ' || t(s) || '.default_question_set_id IS ''페르소나 묶음이 말투를 바꾼 기본 묶음 → experienced_question_set.question_set_id(2026-12-15). 페르소나 묶음만 채운다''';
  EXECUTE IMMEDIATE 'COMMENT ON COLUMN ' || t(q) || '.default_question_id IS ''페르소나 묶음의 줄이면 짝인 기본 묶음의 줄 → experienced_question.question_id(2026-12-15). 순서 · 유형 · 확인할 점은 그 줄과 같고 글만 다르다. 그 밖에는 NULL''';
  COMMIT;
END;
/
