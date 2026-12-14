-- 신입 면접위원 묶음 없애기(2026-12-15. 면접위원의 신입 질문 다시 만들기를 없앤 뒤 남은 줄과 칸을 정리한다. 이식 P027).
--
-- 언제 쓰나: P026 까지 적용한 스키마에 이 판의 backend 를 올리기 전에 한 번. 새 backend 는 ddl-auto=validate 라
--            interviewer_employee_number 칸이 남아 있어도 뜨지만, 남은 면접위원 묶음 줄이 새 CHECK 에 걸리므로 먼저 돌린다.
--            처음 설치하는 스키마에는 필요 없다(지금 schema.sql · design-constraints.sql 에 들어 있다).
-- 무엇을:
--   지움(줄): creator_kind = 'INTERVIEWER' 인 new_grad_question_set 줄, 그 묶음의 new_grad_question 줄,
--             그 질문에 한 new_grad_question_asked_mark 줄. 지운 줄(is_deleted = 'Y')도 함께 지운다.
--             다른 줄이 이 줄을 가리키면(copied_from_question_id · parent_question_id · base_question_set_id) 그 줄도 면접위원 묶음의 것이라 함께 지워진다.
--   new_grad_question_set
--     지움 check_4(면접위원 사번 규칙), 칸 interviewer_employee_number
--     바꿈 check_3: creator_kind IN ('DEFAULT', 'PERSONA')
--     바꿈 current_unique 인덱스: 면접위원 사번 칸을 뺀다
-- 되돌릴 수 없다: 지운 줄은 돌아오지 않는다. 필요하면 돌리기 전에 세 표를 내보내 둔다.
-- 개발 DB:  표 이름에 접두사가 붙어 있으면(DEV_ 등) 아래 prefix 값을 바꾼다(제약 · 인덱스 이름에도 같은 접두사를 붙인다).
-- 다시 돌려도 된다: 지울 줄 · 칸 · 제약이 없으면 건너뛰고, 바꾸는 제약 · 인덱스는 지우고 다시 만든다.
-- 확인하지 못했다: 외부 PC 에 Oracle 이 없어 실제 Oracle 에서 돌려 보지 못했다. 먼저 개발 스키마에서 돌려 본다.

SET SERVEROUTPUT ON

DECLARE
  prefix VARCHAR2(10) := '';
  s VARCHAR2(128) := 'new_grad_question_set';
  q VARCHAR2(128) := 'new_grad_question';
  m VARCHAR2(128) := 'new_grad_question_asked_mark';
  has_col NUMBER;
  n NUMBER;

  FUNCTION t(name VARCHAR2) RETURN VARCHAR2 IS
  BEGIN
    RETURN UPPER(prefix) || UPPER(name);
  END;

  PROCEDURE drop_constraint(tbl VARCHAR2, name VARCHAR2) IS
    x NUMBER;
  BEGIN
    SELECT COUNT(*) INTO x FROM user_constraints WHERE constraint_name = t(name);
    IF x > 0 THEN
      EXECUTE IMMEDIATE 'ALTER TABLE ' || t(tbl) || ' DROP CONSTRAINT ' || t(name);
      DBMS_OUTPUT.PUT_LINE('제약 지움: ' || t(name));
    ELSE
      DBMS_OUTPUT.PUT_LINE('제약 없음(건너뜀): ' || t(name));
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
  -- 1. 면접위원 묶음의 물었음 표시 → 질문 → 묶음 순서로 지운다(외래 키). 질문끼리 서로 가리키므로 가리키는 칸을 먼저 비운다
  EXECUTE IMMEDIATE 'DELETE FROM ' || t(m) || ' WHERE question_id IN (SELECT question_id FROM ' || t(q)
    || ' WHERE question_set_id IN (SELECT question_set_id FROM ' || t(s) || ' WHERE creator_kind = ''INTERVIEWER''))';
  n := SQL%ROWCOUNT;
  DBMS_OUTPUT.PUT_LINE('물었음 표시 지움: ' || n || '줄');
  EXECUTE IMMEDIATE 'UPDATE ' || t(q) || ' SET copied_from_question_id = NULL, parent_question_id = NULL'
    || ' WHERE question_set_id IN (SELECT question_set_id FROM ' || t(s) || ' WHERE creator_kind = ''INTERVIEWER'')';
  EXECUTE IMMEDIATE 'DELETE FROM ' || t(q) || ' WHERE question_set_id IN (SELECT question_set_id FROM ' || t(s) || ' WHERE creator_kind = ''INTERVIEWER'')';
  n := SQL%ROWCOUNT;
  DBMS_OUTPUT.PUT_LINE('질문 지움: ' || n || '줄');
  EXECUTE IMMEDIATE 'UPDATE ' || t(s) || ' SET base_question_set_id = NULL, regeneration_scope = ''ALL'' WHERE creator_kind = ''INTERVIEWER''';
  EXECUTE IMMEDIATE 'DELETE FROM ' || t(s) || ' WHERE creator_kind = ''INTERVIEWER''';
  n := SQL%ROWCOUNT;
  DBMS_OUTPUT.PUT_LINE('면접위원 묶음 지움: ' || n || '줄');

  -- 2. 제약 · 칸 · 인덱스
  drop_constraint(s, 'new_grad_question_set_check_4');
  replace_constraint(s, 'new_grad_question_set_check_3', 'CHECK (creator_kind IN (''DEFAULT'', ''PERSONA''))');
  replace_unique_index('new_grad_question_set_current_unique', s,
    'CASE WHEN is_current = ''Y'' AND is_deleted = ''N'' THEN recruitment_id END, '
    || 'CASE WHEN is_current = ''Y'' AND is_deleted = ''N'' THEN agent_id END, '
    || 'CASE WHEN is_current = ''Y'' AND is_deleted = ''N'' THEN applicant_number END, '
    || 'CASE WHEN is_current = ''Y'' AND is_deleted = ''N'' THEN CASE WHEN creator_kind = ''PERSONA'' THEN persona_id ELSE ''-'' END END');
  SELECT COUNT(*) INTO has_col FROM user_tab_columns WHERE table_name = t(s) AND column_name = 'INTERVIEWER_EMPLOYEE_NUMBER';
  IF has_col > 0 THEN
    EXECUTE IMMEDIATE 'ALTER TABLE ' || t(s) || ' DROP COLUMN interviewer_employee_number';
    DBMS_OUTPUT.PUT_LINE('칸 지움: ' || t(s) || '.INTERVIEWER_EMPLOYEE_NUMBER');
  ELSE
    DBMS_OUTPUT.PUT_LINE('칸 없음(건너뜀): ' || t(s) || '.INTERVIEWER_EMPLOYEE_NUMBER');
  END IF;

  EXECUTE IMMEDIATE 'COMMENT ON COLUMN ' || t(s) || '.creator_kind IS ''만든 쪽. DEFAULT(기본) · PERSONA(페르소나 묶음: 기본 묶음의 말투만 그 페르소나로 바꾼 것. 2026-12-15). 면접위원 묶음(INTERVIEWER)은 2026-12-15 에 없앴다''';
  COMMIT;
END;
/
