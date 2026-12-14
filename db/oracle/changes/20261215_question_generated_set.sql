-- 질문 줄에 "AI가 실제로 만든 묶음" 칸(generated_question_set_id) 더하기(2026-12-15. 이식 P037. 12/14 설계).
--
-- 언제 쓰나: P036 까지 적용한 스키마에 이 판의 backend 를 올리기 전에 한 번(backend 를 내려 둔 채로).
--            새 backend 는 이 칸이 없으면 질문을 넣을 때 실패한다. 처음 설치하는 스키마에는 필요 없다.
-- 무엇을(new_grad_question, experienced_question 둘 다):
--   1. 칸 generated_question_set_id VARCHAR2(20 CHAR) 를 비울 수 있게 더한다.
--   2. 값 채우기: 옮겨 적지 않은 줄(copied_from_question_id NULL)은 자기 묶음. 옮겨 적은 줄은 바탕 줄의 값(여러 번 옮겨 적었으면 거슬러 올라간다. 최대 20번).
--   3. 다 찼는지 확인한 뒤 NOT NULL 로 바꾸고, 외래 키(→ 질문 묶음) · 인덱스 · check_9 를 건다.
--      check_9: 옮겨 적지 않은 줄은 자기 묶음, 옮겨 적은 줄은 다른 묶음.
-- 개발 DB:  표 이름에 접두사가 붙어 있으면(DEV_ 등) 아래 prefix 값을 바꾼다(제약 · 인덱스 이름에도 같은 접두사를 붙인다).
-- 다시 돌려도 된다: 칸이 있으면 더하지 않고, 빈 줄만 채우고, 제약 · 인덱스는 없을 때만 건다.
-- 확인하지 못했다: 외부 PC 에 Oracle 이 없어 실제 Oracle 에서 돌려 보지 못했다. 먼저 개발 스키마에서 돌려 본다.

SET SERVEROUTPUT ON

DECLARE
  prefix VARCHAR2(10) := '';

  FUNCTION t(name VARCHAR2) RETURN VARCHAR2 IS
  BEGIN
    RETURN UPPER(prefix) || UPPER(name);
  END;

  PROCEDURE add_if_missing(sql_text VARCHAR2, name VARCHAR2, kind VARCHAR2) IS
    x NUMBER;
  BEGIN
    IF kind = 'INDEX' THEN
      SELECT COUNT(*) INTO x FROM user_indexes WHERE index_name = t(name);
    ELSE
      SELECT COUNT(*) INTO x FROM user_constraints WHERE constraint_name = t(name);
    END IF;
    IF x = 0 THEN
      EXECUTE IMMEDIATE sql_text;
      DBMS_OUTPUT.PUT_LINE(kind || ' 만듦: ' || t(name));
    ELSE
      DBMS_OUTPUT.PUT_LINE(kind || ' 있음(건너뜀): ' || t(name));
    END IF;
  END;

  PROCEDURE one(q VARCHAR2, s VARCHAR2, pre VARCHAR2) IS
    x NUMBER;
    n NUMBER;
    total NUMBER := 0;
  BEGIN
    SELECT COUNT(*) INTO x FROM user_tab_columns WHERE table_name = t(q) AND column_name = 'GENERATED_QUESTION_SET_ID';
    IF x = 0 THEN
      EXECUTE IMMEDIATE 'ALTER TABLE ' || t(q) || ' ADD (generated_question_set_id VARCHAR2(20 CHAR))';
      DBMS_OUTPUT.PUT_LINE('칸 더함: ' || t(q) || '.GENERATED_QUESTION_SET_ID');
    END IF;
    EXECUTE IMMEDIATE 'UPDATE ' || t(q) || ' SET generated_question_set_id = question_set_id'
      || ' WHERE generated_question_set_id IS NULL AND copied_from_question_id IS NULL';
    DBMS_OUTPUT.PUT_LINE('채움(자기 묶음): ' || SQL%ROWCOUNT || '줄');
    FOR pass IN 1 .. 20 LOOP
      EXECUTE IMMEDIATE 'UPDATE ' || t(q) || ' x SET generated_question_set_id = (SELECT c.generated_question_set_id FROM ' || t(q)
        || ' c WHERE c.question_id = x.copied_from_question_id) WHERE x.generated_question_set_id IS NULL'
        || ' AND EXISTS (SELECT 1 FROM ' || t(q) || ' c WHERE c.question_id = x.copied_from_question_id AND c.generated_question_set_id IS NOT NULL)';
      n := SQL%ROWCOUNT;
      total := total + n;
      EXIT WHEN n = 0;
    END LOOP;
    DBMS_OUTPUT.PUT_LINE('채움(옮겨 적은 줄): ' || total || '줄');
    EXECUTE IMMEDIATE 'SELECT COUNT(*) FROM ' || t(q) || ' WHERE generated_question_set_id IS NULL' INTO n;
    IF n > 0 THEN
      RAISE_APPLICATION_ERROR(-20001, t(q) || ' 에 채우지 못한 줄이 ' || n || '개 있다(바탕 줄이 없다). 확인한 뒤 다시 돌린다');
    END IF;
    SELECT COUNT(*) INTO x FROM user_tab_columns WHERE table_name = t(q) AND column_name = 'GENERATED_QUESTION_SET_ID' AND nullable = 'Y';
    IF x > 0 THEN
      EXECUTE IMMEDIATE 'ALTER TABLE ' || t(q) || ' MODIFY (generated_question_set_id NOT NULL)';
    END IF;
    add_if_missing('ALTER TABLE ' || t(q) || ' ADD CONSTRAINT ' || t(pre || '_generated_question_set_id_foreign_key')
      || ' FOREIGN KEY (generated_question_set_id) REFERENCES ' || t(s) || '(question_set_id)', pre || '_generated_question_set_id_foreign_key', 'FK');
    add_if_missing('CREATE INDEX ' || t(pre || '_generated_question_set_id_index') || ' ON ' || t(q) || ' (generated_question_set_id)',
      pre || '_generated_question_set_id_index', 'INDEX');
    add_if_missing('ALTER TABLE ' || t(q) || ' ADD CONSTRAINT ' || t(pre || '_check_9') || ' CHECK ((copied_from_question_id IS NULL AND generated_question_set_id = question_set_id)'
      || ' OR (copied_from_question_id IS NOT NULL AND generated_question_set_id <> question_set_id))', pre || '_check_9', 'CHECK');
    EXECUTE IMMEDIATE 'COMMENT ON COLUMN ' || t(q) || '.generated_question_set_id IS ''이 줄을 AI가 실제로 만든 묶음 → ' || s
      || '.question_set_id(2026-12-15). 옮겨 적지 않은 줄은 자기 묶음, 옮겨 적은 줄은 바탕 줄의 값. 페르소나 묶음의 줄은 그 페르소나 묶음''';
  END;
BEGIN
  one('new_grad_question', 'new_grad_question_set', 'new_grad_question');
  one('experienced_question', 'experienced_question_set', 'exp_question');
  COMMIT;
END;
/
