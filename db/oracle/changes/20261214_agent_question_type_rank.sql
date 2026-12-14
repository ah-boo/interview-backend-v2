-- 에이전트 관리를 12/14 DB 설계(agent.md)와 참고 목업 v4 · v9 의 한 화면 에이전트 관리에 맞춘다(2026-12-14. 이식 P018).
--
-- 언제 쓰나: P017 까지 적용한 스키마에 이 판의 backend 를 올리기 전에 한 번. 새 backend 는 ddl-auto=validate 라 아래 칸이 없으면 뜨지 않는다.
--            처음 설치하는 스키마에는 필요 없다(지금 schema.sql · design-constraints.sql 에 들어 있다).
-- 무엇을:
--   question_type
--     더함 sort_order NUMBER(10) NOT NULL(보이는 순서), priority_rank NUMBER(10) NOT NULL(순위. 같은 수면 같은 순위 묶음),
--          group_name VARCHAR2(50 CHAR)(묶음 이름), purpose VARCHAR2(200 CHAR)(확인하려는 것), is_fill_only VARCHAR2(1 CHAR) DEFAULT 'N' NOT NULL(모자랄 때만)
--     값 채우기 sort_order = priority_rank = 지금의 priority_order(지금까지는 한 줄에 한 순위였다). group_name · purpose 는 NULL, is_fill_only 는 N
--     지움 priority_order(와 그 CHECK question_type_check_6 · 인덱스 question_type_agent_id_priority_order_index)
--     제약 question_type_check_6 CHECK (sort_order >= 1)(같은 이름으로 다시), question_type_check_8 CHECK (priority_rank >= 1),
--          question_type_check_9 CHECK (is_fill_only IN ('Y', 'N')), 인덱스 question_type_agent_id_sort_order_index (agent_id, sort_order)
--   agent
--     지움 sort_order(와 CHECK agent_check_5 · 인덱스 agent_applicant_type_sort_order_index). 유형 안의 순서는 에이전트 ID 순(= 더한 순서)으로 셈한다
--     더함 인덱스 agent_applicant_type_index (applicant_type)
--     ※ 지금 sort_order 순서와 ID 순서가 다르면 화면의 면접 종류 차례가 바뀐다. 아래 2번이 다른 곳을 DBMS_OUTPUT 으로 적는다(지우기 전에 본다).
--   question_generation_setting
--     지움 question_setting_updated_by · question_setting_updated_at · banned_question_updated_by · banned_question_updated_at
--     (생성 설정과 공통 금지 질문을 한 탭에서 저장한다. 마지막 저장은 끝 다섯 칸 updated_by · updated_at 으로 본다)
--   agent.has_been_enabled 는 그대로 둔다(신입 질문 · 경력 일정 화면이 쓴다. 12/14 설계와 다른 곳).
-- 개발 DB:  표 이름에 접두사가 붙어 있으면(DEV_ 등) 아래 prefix 값을 바꾼다(제약 · 인덱스 이름에도 같은 접두사를 붙인다).
-- 다시 돌려도 된다: 이미 바뀐 칸 · 제약 · 인덱스는 건너뛴다.
-- 확인하지 못했다: 외부 PC 에 Oracle 이 없어 실제 Oracle 에서 돌려 보지 못했다. 먼저 개발 스키마에서 돌려 본다.

SET SERVEROUTPUT ON

DECLARE
  prefix VARCHAR2(10) := '';
  n NUMBER;
  q VARCHAR2(128);
  a VARCHAR2(128);
  s VARCHAR2(128);

  FUNCTION t(name VARCHAR2) RETURN VARCHAR2 IS
  BEGIN
    RETURN UPPER(prefix) || UPPER(name);
  END;

  FUNCTION has_column(tbl VARCHAR2, col VARCHAR2) RETURN BOOLEAN IS
    x NUMBER;
  BEGIN
    SELECT COUNT(*) INTO x FROM user_tab_columns WHERE table_name = t(tbl) AND column_name = UPPER(col);
    RETURN x > 0;
  END;

  PROCEDURE add_column(tbl VARCHAR2, col VARCHAR2, def VARCHAR2) IS
  BEGIN
    IF NOT has_column(tbl, col) THEN
      EXECUTE IMMEDIATE 'ALTER TABLE ' || t(tbl) || ' ADD (' || col || ' ' || def || ')';
      DBMS_OUTPUT.PUT_LINE('칸 더함: ' || t(tbl) || '.' || UPPER(col));
    END IF;
  END;

  PROCEDURE drop_column(tbl VARCHAR2, col VARCHAR2) IS
  BEGIN
    IF has_column(tbl, col) THEN
      EXECUTE IMMEDIATE 'ALTER TABLE ' || t(tbl) || ' DROP COLUMN ' || col;
      DBMS_OUTPUT.PUT_LINE('칸 지움: ' || t(tbl) || '.' || UPPER(col));
    END IF;
  END;

  PROCEDURE drop_constraint(tbl VARCHAR2, name VARCHAR2) IS
    x NUMBER;
  BEGIN
    SELECT COUNT(*) INTO x FROM user_constraints WHERE constraint_name = t(name);
    IF x > 0 THEN
      EXECUTE IMMEDIATE 'ALTER TABLE ' || t(tbl) || ' DROP CONSTRAINT ' || t(name);
      DBMS_OUTPUT.PUT_LINE('제약 지움: ' || t(name));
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

  PROCEDURE drop_index(name VARCHAR2) IS
    x NUMBER;
  BEGIN
    SELECT COUNT(*) INTO x FROM user_indexes WHERE index_name = t(name);
    IF x > 0 THEN
      EXECUTE IMMEDIATE 'DROP INDEX ' || t(name);
      DBMS_OUTPUT.PUT_LINE('인덱스 지움: ' || t(name));
    END IF;
  END;

  PROCEDURE add_index(name VARCHAR2, tbl VARCHAR2, cols VARCHAR2) IS
    x NUMBER;
  BEGIN
    SELECT COUNT(*) INTO x FROM user_indexes WHERE index_name = t(name);
    IF x = 0 THEN
      EXECUTE IMMEDIATE 'CREATE INDEX ' || t(name) || ' ON ' || t(tbl) || ' (' || cols || ')';
      DBMS_OUTPUT.PUT_LINE('인덱스 더함: ' || t(name));
    END IF;
  END;
BEGIN
  q := 'question_type';
  a := 'agent';
  s := 'question_generation_setting';

  -- 1. question_type: 새 칸 → 값 채우기 → NOT NULL → 옛 칸 지우기
  add_column(q, 'sort_order', 'NUMBER(10)');
  add_column(q, 'priority_rank', 'NUMBER(10)');
  add_column(q, 'group_name', 'VARCHAR2(50 CHAR)');
  add_column(q, 'purpose', 'VARCHAR2(200 CHAR)');
  add_column(q, 'is_fill_only', 'VARCHAR2(1 CHAR) DEFAULT ''N''');
  IF has_column(q, 'priority_order') THEN
    EXECUTE IMMEDIATE 'UPDATE ' || t(q) || ' SET sort_order = NVL(sort_order, priority_order), priority_rank = NVL(priority_rank, priority_order)';
    DBMS_OUTPUT.PUT_LINE('값 채움(순서 · 순위 = priority_order): ' || SQL%ROWCOUNT || '줄');
  END IF;
  EXECUTE IMMEDIATE 'UPDATE ' || t(q) || ' SET is_fill_only = ''N'' WHERE is_fill_only IS NULL';
  -- priority_order 가 없던 줄(있을 수 없지만)은 ID 순으로 채운다
  EXECUTE IMMEDIATE 'MERGE INTO ' || t(q) || ' d USING (SELECT question_type_id, ROW_NUMBER() OVER (PARTITION BY agent_id ORDER BY question_type_id) rn FROM '
    || t(q) || ') r ON (d.question_type_id = r.question_type_id) WHEN MATCHED THEN UPDATE SET d.sort_order = NVL(d.sort_order, r.rn), d.priority_rank = NVL(d.priority_rank, r.rn)';
  FOR c IN (SELECT column_name FROM user_tab_columns WHERE table_name = t(q) AND column_name IN ('SORT_ORDER', 'PRIORITY_RANK', 'IS_FILL_ONLY') AND nullable = 'Y') LOOP
    EXECUTE IMMEDIATE 'ALTER TABLE ' || t(q) || ' MODIFY (' || c.column_name || ' NOT NULL)';
    DBMS_OUTPUT.PUT_LINE('NOT NULL: ' || t(q) || '.' || c.column_name);
  END LOOP;
  drop_index('question_type_agent_id_priority_order_index');
  -- check_6 은 priority_order 를 보던 제약이다. 같은 이름으로 sort_order 를 보게 다시 건다
  SELECT COUNT(*) INTO n FROM user_constraints
   WHERE constraint_name = t('question_type_check_6') AND UPPER(search_condition_vc) LIKE '%PRIORITY_ORDER%';
  IF n > 0 THEN
    drop_constraint(q, 'question_type_check_6');
  END IF;
  drop_column(q, 'priority_order');
  add_constraint(q, 'question_type_check_6', 'CHECK (sort_order >= 1)');
  add_constraint(q, 'question_type_check_8', 'CHECK (priority_rank >= 1)');
  add_constraint(q, 'question_type_check_9', 'CHECK (is_fill_only IN (''Y'', ''N''))');
  add_index('question_type_agent_id_sort_order_index', q, 'agent_id, sort_order');
  EXECUTE IMMEDIATE 'COMMENT ON COLUMN ' || t(q) || '.sort_order IS ''보이는 순서(1부터). 서버가 빈틈없이 다시 매긴다''';
  EXECUTE IMMEDIATE 'COMMENT ON COLUMN ' || t(q) || '.priority_rank IS ''순위(1부터). 같은 수면 같은 순위 묶음''';
  EXECUTE IMMEDIATE 'COMMENT ON COLUMN ' || t(q) || '.group_name IS ''묶음 이름. 같은 순위의 줄은 같은 값''';
  EXECUTE IMMEDIATE 'COMMENT ON COLUMN ' || t(q) || '.purpose IS ''확인하려는 것. 신입은 이 글로 지원자마다 확인할 점을 쓴다''';
  EXECUTE IMMEDIATE 'COMMENT ON COLUMN ' || t(q) || '.is_fill_only IS ''모자랄 때만. Y 면 다른 질문 유형으로 최대 질문 수를 채우지 못할 때만 쓴다''';

  -- 2. agent.sort_order: 지우기 전에 sort_order 차례와 ID 차례가 다른 유형을 적는다(지운 뒤에는 ID 차례로 보인다)
  IF has_column(a, 'sort_order') THEN
    -- 접두사가 붙은 표 이름은 정적 SQL 에 쓸 수 없어 동적 SQL 로 센다
    EXECUTE IMMEDIATE 'SELECT COUNT(*) FROM (SELECT applicant_type, ROW_NUMBER() OVER (PARTITION BY applicant_type ORDER BY sort_order, agent_id) a1, '
      || 'ROW_NUMBER() OVER (PARTITION BY applicant_type ORDER BY agent_id) a2 FROM ' || t(a) || ' WHERE is_deleted = ''N'') WHERE a1 <> a2' INTO n;
    IF n > 0 THEN
      DBMS_OUTPUT.PUT_LINE('알림: 면접 종류 ' || n || '개의 차례가 바뀝니다(sort_order 순 → 에이전트 ID 순). 화면의 면접 종류 탭 차례를 확인하세요.');
    END IF;
  END IF;
  drop_index('agent_applicant_type_sort_order_index');
  drop_constraint(a, 'agent_check_5');
  drop_column(a, 'sort_order');
  add_index('agent_applicant_type_index', a, 'applicant_type');

  -- 3. question_generation_setting: 따로 남기던 저장 칸 넷
  drop_column(s, 'question_setting_updated_by');
  drop_column(s, 'question_setting_updated_at');
  drop_column(s, 'banned_question_updated_by');
  drop_column(s, 'banned_question_updated_at');
  COMMIT;
END;
/
