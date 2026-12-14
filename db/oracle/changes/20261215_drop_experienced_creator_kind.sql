-- 경력 질문 묶음의 만든 쪽 칸(creator_kind) 없애기(2026-12-15. 이식 P035. 신입 P028 과 같다).
--
-- 언제 쓰나: P034 까지 적용한 스키마에 이 판의 backend 를 올리기 전에 한 번(backend 를 내려 둔 채로). 새 backend 는 이 칸에 값을 넣지 않으므로
--            칸이 남아 있으면(NOT NULL) 질문을 만들 때 실패한다. 처음 설치하는 스키마에는 필요 없다(지금 schema.sql · design-constraints.sql 에 들어 있다).
-- 무엇을(experienced_question_set):
--   기본 묶음 · 페르소나 묶음은 이제 default_question_set_id 로 가른다(NULL = 기본 묶음, 값이 있으면 페르소나 묶음).
--   P032 의 check_14 가 PERSONA ⇔ default_question_set_id 를 지켜 왔으므로 지금 있는 줄은 고칠 것이 없다(먼저 확인만 한다).
--   바꿈 check_14: default_question_set_id 가 있으면 persona_id 도 있다
--   바꿈 current_unique 인덱스: 끝을 (default_question_set_id 가 있으면 persona_id, 아니면 '-')로
--   지움 check_3, 칸 creator_kind
--   12/15 전 기본 묶음의 persona_id(그때 쓴 페르소나)는 지우지 않는다.
-- 먼저 돌릴 것: P034 의 20261215_drop_experienced_interviewer_sets.sql(면접위원 묶음이 남아 있으면 멈춘다).
-- 개발 DB:  표 이름에 접두사가 붙어 있으면(DEV_ 등) 아래 prefix 값을 바꾼다(제약 · 인덱스 이름에도 같은 접두사를 붙인다).
-- 다시 돌려도 된다: 칸이 없으면 확인을 건너뛰고, 바꾸는 제약 · 인덱스는 지우고 다시 만든다.
-- 확인하지 못했다: 외부 PC 에 Oracle 이 없어 실제 Oracle 에서 돌려 보지 못했다. 먼저 개발 스키마에서 돌려 본다.

SET SERVEROUTPUT ON

DECLARE
  prefix VARCHAR2(10) := '';
  s VARCHAR2(128) := 'experienced_question_set';
  has_col NUMBER;
  bad NUMBER;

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
  SELECT COUNT(*) INTO has_col FROM user_tab_columns WHERE table_name = t(s) AND column_name = 'CREATOR_KIND';
  IF has_col > 0 THEN
    -- 면접위원 묶음이 남았거나 만든 쪽과 default_question_set_id 가 어긋난 줄이 있으면 멈춘다(P034 · P032 의 check_14 를 돌렸다면 없다)
    EXECUTE IMMEDIATE 'SELECT COUNT(*) FROM ' || t(s) || ' WHERE creator_kind NOT IN (''DEFAULT'', ''PERSONA'')'
      || ' OR (creator_kind = ''PERSONA'' AND default_question_set_id IS NULL)'
      || ' OR (creator_kind <> ''PERSONA'' AND default_question_set_id IS NOT NULL)' INTO bad;
    IF bad > 0 THEN
      RAISE_APPLICATION_ERROR(-20001, '면접위원 묶음이 남았거나 만든 쪽과 default_question_set_id 가 어긋난 줄이 ' || bad || '개 있다. P034 를 먼저 돌리거나 고친 뒤 다시 돌린다');
    END IF;
    DBMS_OUTPUT.PUT_LINE('확인: 만든 쪽과 default_question_set_id 가 맞다');
  END IF;
  replace_constraint(s, 'exp_question_set_check_14', 'CHECK (default_question_set_id IS NULL OR persona_id IS NOT NULL)');
  replace_unique_index('exp_question_set_current_unique', s,
    'CASE WHEN is_current = ''Y'' AND is_deleted = ''N'' THEN applicant_number END, '
    || 'CASE WHEN is_current = ''Y'' AND is_deleted = ''N'' THEN agent_id END, '
    || 'CASE WHEN is_current = ''Y'' AND is_deleted = ''N'' THEN CASE WHEN default_question_set_id IS NOT NULL THEN persona_id ELSE ''-'' END END');
  drop_constraint(s, 'exp_question_set_check_3');
  IF has_col > 0 THEN
    EXECUTE IMMEDIATE 'ALTER TABLE ' || t(s) || ' DROP COLUMN creator_kind';
    DBMS_OUTPUT.PUT_LINE('칸 지움: ' || t(s) || '.CREATOR_KIND');
  ELSE
    DBMS_OUTPUT.PUT_LINE('칸 없음(건너뜀): ' || t(s) || '.CREATOR_KIND');
  END IF;
  EXECUTE IMMEDIATE 'COMMENT ON COLUMN ' || t(s) || '.default_question_set_id IS ''페르소나 묶음이 말투를 바꾼 기본 묶음 → experienced_question_set.question_set_id(2026-12-15). 페르소나 묶음만 채운다. NULL = 기본 묶음, 값이 있으면 페르소나 묶음(만든 쪽 칸 creator_kind 는 2026-12-15 에 없앴다)''';
  COMMIT;
END;
/
