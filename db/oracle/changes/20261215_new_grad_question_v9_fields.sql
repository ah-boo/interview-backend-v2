-- 신입 질문에 첫 질문 지수 · 예상 답변 유형 · 평가 가이드를 더한다(2026-12-15. v9 목업의 질문 상세. 이식 P024).
--
-- 언제 쓰나: P023 까지 적용한 스키마에 이 판의 backend 를 올리기 전에 한 번. 새 backend 는 ddl-auto=validate 라 아래 칸이 없으면 뜨지 않는다.
--            처음 설치하는 스키마에는 필요 없다(지금 schema.sql · design-constraints.sql 에 들어 있다).
-- 무엇을:
--   new_grad_question
--     더함 first_question_score NUMBER(3)(첫 질문 지수 0 ~ 100), expected_answer_types VARCHAR2(400 CHAR)(예상 답변 유형, 줄바꿈으로 이음),
--          evaluation_guide VARCHAR2(400 CHAR)(평가 가이드, 줄바꿈으로 이음). 셋 다 NULL 가능. 지금 있는 줄은 NULL 로 둔다(다시 만들면 채워진다)
--     제약 new_grad_question_check_7 CHECK (first_question_score IS NULL OR (first_question_score BETWEEN 0 AND 100))
-- 개발 DB:  표 이름에 접두사가 붙어 있으면(DEV_ 등) 아래 prefix 값을 바꾼다(제약 이름에도 같은 접두사를 붙인다).
-- 다시 돌려도 된다: 이미 있는 칸 · 제약은 건너뛴다.
-- 확인하지 못했다: 외부 PC 에 Oracle 이 없어 실제 Oracle 에서 돌려 보지 못했다. 먼저 개발 스키마에서 돌려 본다.

SET SERVEROUTPUT ON

DECLARE
  prefix VARCHAR2(10) := '';
  q VARCHAR2(128) := 'new_grad_question';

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
BEGIN
  add_column(q, 'first_question_score', 'NUMBER(3)');
  add_column(q, 'expected_answer_types', 'VARCHAR2(400 CHAR)');
  add_column(q, 'evaluation_guide', 'VARCHAR2(400 CHAR)');
  add_constraint(q, 'new_grad_question_check_7', 'CHECK (first_question_score IS NULL OR (first_question_score BETWEEN 0 AND 100))');
  EXECUTE IMMEDIATE 'COMMENT ON COLUMN ' || t(q) || '.first_question_score IS ''첫 질문 지수 0 ~ 100. 면접의 첫 질문으로 얼마나 알맞은가(AI가 매김). 확인할 점에서 만든 준비된 질문만, 그 밖에는 NULL(2026-12-15. v9 목업의 질문 상세)''';
  EXECUTE IMMEDIATE 'COMMENT ON COLUMN ' || t(q) || '.expected_answer_types IS ''예상 답변 유형. AI가 쓴 줄들을 줄바꿈으로 잇는다(0 ~ 4줄). 확인할 점에서 만든 준비된 질문만(2026-12-15)''';
  EXECUTE IMMEDIATE 'COMMENT ON COLUMN ' || t(q) || '.evaluation_guide IS ''평가 가이드. 답을 볼 기준을 줄바꿈으로 잇는다(0 ~ 4줄). 확인할 점에서 만든 준비된 질문만(2026-12-15)''';
  COMMIT;
END;
/
