-- 경력 면접위원 묶음 없애기(2026-12-15. 면접위원의 경력 질문 다시 만들기를 없앤 뒤(이식 P033) 남은 줄과 칸을 정리한다. 이식 P034. 신입 P027 과 같다).
--
-- 언제 쓰나: P033 까지 적용한 스키마에 이 판의 backend 를 올리기 전에 한 번(backend 를 내려 둔 채로).
--            처음 설치하는 스키마에는 필요 없다(지금 schema.sql · design-constraints.sql 에 들어 있다).
-- 무엇을:
--   면접 방 기록을 먼저 다시 잇는다. 면접위원 묶음의 질문을 가리키는
--     experienced_interview_utterance.question_id, experienced_follow_up_recommendation.question_id · prepared_question_id 는
--     그 질문이 옮겨 적은 원래 질문(copied_from_question_id 를 거슬러 올라간 것)으로 바꾼다.
--     이을 곳이 없으면 question_id 는 비우고, 추천한 예상 꼬리 질문(prepared_question_id. 비울 수 없다)이면
--     그 추천의 물었음 표시 · 채택 · 추천 줄을 지운다.
--   지움(줄): creator_kind = 'INTERVIEWER' 인 experienced_question_set 줄, 그 묶음의 experienced_question 줄,
--             그 질문에 한 experienced_question_asked_mark 줄. 지운 줄(is_deleted = 'Y')도 함께 지운다.
--   experienced_question_set
--     지움 check_4(면접위원 사번 규칙), 칸 interviewer_employee_number
--     바꿈 check_3: creator_kind IN ('DEFAULT', 'PERSONA')
--     바꿈 current_unique 인덱스: 면접위원 사번 칸을 뺀다
-- 되돌릴 수 없다: 지운 줄은 돌아오지 않는다. 필요하면 돌리기 전에 여섯 표(질문 묶음 · 질문 · 물었음 표시 · 받아 적은 말 · 꼬리 질문 추천 · 채택)를 내보내 둔다.
-- 개발 DB:  표 이름에 접두사가 붙어 있으면(DEV_ 등) 아래 prefix 값을 바꾼다(제약 · 인덱스 이름에도 같은 접두사를 붙인다).
-- 다시 돌려도 된다: 지울 줄 · 칸 · 제약이 없으면 건너뛰고, 바꾸는 제약 · 인덱스는 지우고 다시 만든다.
--                   creator_kind 칸이 이미 없으면(뒤의 변경을 먼저 돌렸다) 줄 지우기는 건너뛴다.
-- 확인하지 못했다: 외부 PC 에 Oracle 이 없어 실제 Oracle 에서 돌려 보지 못했다. 먼저 개발 스키마에서 돌려 본다.

SET SERVEROUTPUT ON

DECLARE
  prefix VARCHAR2(10) := '';
  s VARCHAR2(128) := 'experienced_question_set';
  q VARCHAR2(128) := 'experienced_question';
  m VARCHAR2(128) := 'experienced_question_asked_mark';
  u VARCHAR2(128) := 'experienced_interview_utterance';
  r VARCHAR2(128) := 'experienced_follow_up_recommendation';
  a VARCHAR2(128) := 'experienced_follow_up_adoption';
  iq VARCHAR2(1000);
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

  -- 면접 방 기록의 칸(col)이 면접위원 묶음의 질문을 가리키면 그 질문이 옮겨 적은 원래 질문으로 바꾼다(여러 번 옮겨 적었으면 거슬러 올라간다)
  PROCEDURE repoint(tbl VARCHAR2, col VARCHAR2) IS
    total NUMBER := 0;
  BEGIN
    FOR pass IN 1 .. 20 LOOP
      EXECUTE IMMEDIATE 'UPDATE ' || t(tbl) || ' x SET ' || col || ' = (SELECT c.copied_from_question_id FROM ' || t(q)
        || ' c WHERE c.question_id = x.' || col || ') WHERE x.' || col || ' IN (' || iq || ')'
        || ' AND EXISTS (SELECT 1 FROM ' || t(q) || ' c WHERE c.question_id = x.' || col || ' AND c.copied_from_question_id IS NOT NULL)';
      n := SQL%ROWCOUNT;
      total := total + n;
      EXIT WHEN n = 0;
    END LOOP;
    DBMS_OUTPUT.PUT_LINE('다시 이음: ' || t(tbl) || '.' || UPPER(col) || ' ' || total || '줄');
  END;
BEGIN
  SELECT COUNT(*) INTO has_col FROM user_tab_columns WHERE table_name = t(s) AND column_name = 'CREATOR_KIND';
  IF has_col > 0 THEN
    iq := 'SELECT question_id FROM ' || t(q) || ' WHERE question_set_id IN (SELECT question_set_id FROM ' || t(s) || ' WHERE creator_kind = ''INTERVIEWER'')';

    -- 1. 면접 방 기록을 원래 질문으로 다시 잇는다
    repoint(u, 'question_id');
    repoint(r, 'question_id');
    repoint(r, 'prepared_question_id');
    EXECUTE IMMEDIATE 'UPDATE ' || t(u) || ' SET question_id = NULL WHERE question_id IN (' || iq || ')';
    DBMS_OUTPUT.PUT_LINE('받아 적은 말의 질문 비움: ' || SQL%ROWCOUNT || '줄');
    EXECUTE IMMEDIATE 'UPDATE ' || t(r) || ' SET question_id = NULL WHERE question_id IN (' || iq || ')';
    DBMS_OUTPUT.PUT_LINE('꼬리 질문 추천의 질문 비움: ' || SQL%ROWCOUNT || '줄');
    -- 이을 곳이 없는 예상 꼬리 질문 추천: 그 추천의 물었음 표시 · 채택 · 추천 줄을 지운다
    EXECUTE IMMEDIATE 'DELETE FROM ' || t(m) || ' WHERE recommendation_id IN (SELECT recommendation_id FROM ' || t(r)
      || ' WHERE prepared_question_id IN (' || iq || '))';
    DBMS_OUTPUT.PUT_LINE('추천의 물었음 표시 지움: ' || SQL%ROWCOUNT || '줄');
    EXECUTE IMMEDIATE 'DELETE FROM ' || t(a) || ' WHERE recommendation_id IN (SELECT recommendation_id FROM ' || t(r)
      || ' WHERE prepared_question_id IN (' || iq || '))';
    DBMS_OUTPUT.PUT_LINE('채택 지움: ' || SQL%ROWCOUNT || '줄');
    EXECUTE IMMEDIATE 'DELETE FROM ' || t(r) || ' WHERE prepared_question_id IN (' || iq || ')';
    DBMS_OUTPUT.PUT_LINE('꼬리 질문 추천 지움: ' || SQL%ROWCOUNT || '줄');

    -- 2. 면접위원 묶음의 물었음 표시 → 질문 → 묶음 순서로 지운다(외래 키). 질문을 가리키는 칸을 먼저 비운다
    EXECUTE IMMEDIATE 'DELETE FROM ' || t(m) || ' WHERE question_id IN (' || iq || ')';
    DBMS_OUTPUT.PUT_LINE('물었음 표시 지움: ' || SQL%ROWCOUNT || '줄');
    EXECUTE IMMEDIATE 'UPDATE ' || t(q) || ' SET copied_from_question_id = NULL WHERE copied_from_question_id IN (' || iq || ')';
    EXECUTE IMMEDIATE 'UPDATE ' || t(q) || ' SET parent_question_id = NULL WHERE parent_question_id IN (' || iq || ')';
    EXECUTE IMMEDIATE 'UPDATE ' || t(q) || ' SET default_question_id = NULL WHERE default_question_id IN (' || iq || ')';
    EXECUTE IMMEDIATE 'DELETE FROM ' || t(q) || ' WHERE question_set_id IN (SELECT question_set_id FROM ' || t(s) || ' WHERE creator_kind = ''INTERVIEWER'')';
    DBMS_OUTPUT.PUT_LINE('질문 지움: ' || SQL%ROWCOUNT || '줄');
    EXECUTE IMMEDIATE 'UPDATE ' || t(s) || ' SET base_question_set_id = NULL, regeneration_scope = ''ALL'''
      || ' WHERE creator_kind = ''INTERVIEWER'' OR base_question_set_id IN (SELECT question_set_id FROM ' || t(s) || ' WHERE creator_kind = ''INTERVIEWER'')';
    EXECUTE IMMEDIATE 'DELETE FROM ' || t(s) || ' WHERE creator_kind = ''INTERVIEWER''';
    DBMS_OUTPUT.PUT_LINE('면접위원 묶음 지움: ' || SQL%ROWCOUNT || '줄');
  ELSE
    DBMS_OUTPUT.PUT_LINE('creator_kind 칸 없음: 줄 지우기 건너뜀');
  END IF;

  -- 3. 제약 · 칸 · 인덱스
  drop_constraint(s, 'exp_question_set_check_4');
  IF has_col > 0 THEN
    replace_constraint(s, 'exp_question_set_check_3', 'CHECK (creator_kind IN (''DEFAULT'', ''PERSONA''))');
    replace_unique_index('exp_question_set_current_unique', s,
      'CASE WHEN is_current = ''Y'' AND is_deleted = ''N'' THEN applicant_number END, '
      || 'CASE WHEN is_current = ''Y'' AND is_deleted = ''N'' THEN agent_id END, '
      || 'CASE WHEN is_current = ''Y'' AND is_deleted = ''N'' THEN CASE WHEN creator_kind = ''PERSONA'' THEN persona_id ELSE ''-'' END END');
    EXECUTE IMMEDIATE 'COMMENT ON COLUMN ' || t(s) || '.creator_kind IS ''만든 쪽 DEFAULT(기본) · PERSONA(페르소나 묶음: 기본 묶음의 말투만 그 페르소나로 바꾼 것. 2026-12-15). 면접위원 묶음(INTERVIEWER)은 2026-12-15 에 없앴다''';
  END IF;
  SELECT COUNT(*) INTO n FROM user_tab_columns WHERE table_name = t(s) AND column_name = 'INTERVIEWER_EMPLOYEE_NUMBER';
  IF n > 0 THEN
    EXECUTE IMMEDIATE 'ALTER TABLE ' || t(s) || ' DROP COLUMN interviewer_employee_number';
    DBMS_OUTPUT.PUT_LINE('칸 지움: ' || t(s) || '.INTERVIEWER_EMPLOYEE_NUMBER');
  ELSE
    DBMS_OUTPUT.PUT_LINE('칸 없음(건너뜀): ' || t(s) || '.INTERVIEWER_EMPLOYEE_NUMBER');
  END IF;
  COMMIT;
END;
/
