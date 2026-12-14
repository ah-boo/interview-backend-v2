-- 신입 사전 리포트 · 질문 묶음을 12/14 설계에 맞춘다: prompt_version 더함, needs_regeneration_cause 뺌(2026-12-15. 이식 P029).
--
-- 언제 쓰나: P028 까지 적용한 스키마에 이 판의 backend 를 올리기 전에 한 번. 새 backend 는 ddl-auto=validate 라 prompt_version 칸이 없으면 뜨지 않는다.
--            처음 설치하는 스키마에는 필요 없다(지금 schema.sql · design-constraints.sql 에 들어 있다).
-- 무엇을:
--   더함 prompt_version VARCHAR2(30 CHAR): new_grad_pre_interview_report, new_grad_question_set(면접 종류별 리포트에는 이미 있다).
--        지금 있는 줄은 NULL(그때의 지시문 판을 모른다). 새 줄부터 서버가 정한 글자를 넣는다.
--   지움 needs_regeneration_cause 와 그 CHECK:
--        new_grad_pre_interview_report(check_8 · check_11), new_grad_interview_kind_report(check_8 · check_11), new_grad_question_set(check_13)
--        다시 만들 것이 켜지는 까닭은 "지원자 정보가 바뀜" 하나뿐이라 칸이 필요 없다(12/14 설계 6-1 의 5절 3번).
--   바꿈 new_grad_question_set check_16: 다시 만들 것은 기본 묶음에만(까닭 칸 조건을 뺀다)
-- 개발 DB:  표 이름에 접두사가 붙어 있으면(DEV_ 등) 아래 prefix 값을 바꾼다(제약 · 인덱스 이름에도 같은 접두사를 붙인다).
-- 다시 돌려도 된다: 더하는 칸은 있으면, 지우는 칸 · 제약은 없으면 건너뛰고, 바꾸는 제약은 지우고 다시 만든다.
-- 확인하지 못했다: 외부 PC 에 Oracle 이 없어 실제 Oracle 에서 돌려 보지 못했다. 먼저 개발 스키마에서 돌려 본다.

SET SERVEROUTPUT ON

DECLARE
  prefix VARCHAR2(10) := '';
  r VARCHAR2(128) := 'new_grad_pre_interview_report';
  k VARCHAR2(128) := 'new_grad_interview_kind_report';
  s VARCHAR2(128) := 'new_grad_question_set';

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

  PROCEDURE drop_column(tbl VARCHAR2, col VARCHAR2) IS
    x NUMBER;
  BEGIN
    SELECT COUNT(*) INTO x FROM user_tab_columns WHERE table_name = t(tbl) AND column_name = UPPER(col);
    IF x > 0 THEN
      EXECUTE IMMEDIATE 'ALTER TABLE ' || t(tbl) || ' DROP COLUMN ' || col;
      DBMS_OUTPUT.PUT_LINE('칸 지움: ' || t(tbl) || '.' || UPPER(col));
    ELSE
      DBMS_OUTPUT.PUT_LINE('칸 없음(건너뜀): ' || t(tbl) || '.' || UPPER(col));
    END IF;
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
BEGIN
  -- 1. prompt_version
  add_column(r, 'prompt_version', 'VARCHAR2(30 CHAR)');
  add_column(s, 'prompt_version', 'VARCHAR2(30 CHAR)');

  -- 2. needs_regeneration_cause: 그 칸을 쓰는 제약을 먼저 바꾸거나 지운다
  drop_constraint(r, 'new_grad_pre_interview_report_check_8');
  drop_constraint(r, 'new_grad_pre_interview_report_check_11');
  drop_constraint(k, 'new_grad_interview_kind_report_check_8');
  drop_constraint(k, 'new_grad_interview_kind_report_check_11');
  drop_constraint(s, 'new_grad_question_set_check_13');
  replace_constraint(s, 'new_grad_question_set_check_16', 'CHECK (needs_regeneration = ''N'' OR default_question_set_id IS NULL)');
  drop_column(r, 'needs_regeneration_cause');
  drop_column(k, 'needs_regeneration_cause');
  drop_column(s, 'needs_regeneration_cause');

  EXECUTE IMMEDIATE 'COMMENT ON COLUMN ' || t(r) || '.prompt_version IS ''만들 때 쓴 지시문 판(서버가 정한 글자, 예 common-report-v1. 2026-12-15). 시작하기 전에 실패했으면 NULL. 그 전에 만든 줄은 NULL''';
  EXECUTE IMMEDIATE 'COMMENT ON COLUMN ' || t(s) || '.prompt_version IS ''만들 때 쓴 지시문 판(서버가 정한 글자. 기본 묶음 questions-v1, 페르소나 묶음 restyle-v1. 2026-12-15). 시작하기 전에 실패했으면 NULL. 그 전에 만든 줄은 NULL''';
  COMMIT;
END;
/
