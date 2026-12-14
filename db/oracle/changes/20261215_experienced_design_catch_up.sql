-- 경력 표를 12/14 설계에 맞추기(2026-12-15. 이식 P036).
--
-- 언제 쓰나: P035 까지 적용한 스키마에 이 판의 backend 를 올리기 전에 한 번(backend 를 내려 둔 채로).
--            새 backend 는 기본사항의 import_id 에 값을 넣지 않으므로, 칸이 남아 있으면(NOT NULL) 지원자를 불러올 때 실패한다.
--            처음 설치하는 스키마에는 필요 없다(지금 schema.sql · design-constraints.sql 에 들어 있다).
-- 무엇을:
--   experienced_applicant              지움 외래 키 exp_applicant_import_id_foreign_key, 인덱스 exp_applicant_import_id_index, 칸 import_id
--                                      (어느 불러오기에서 받았는지는 experienced_applicant_import_result 의 NEW 줄에 남아 있다)
--   experienced_follow_up_recommendation 더함 ai_model_name VARCHAR2(100 CHAR), prompt_version VARCHAR2(30 CHAR)(비울 수 있음. 앞의 줄은 비어 있다)
--   experienced_interview_report       더함 prompt_version VARCHAR2(30 CHAR)(비울 수 있음. 앞의 줄은 비어 있다)
-- 되돌리기: 칸 import_id 를 지우면 값은 돌아오지 않는다. 필요하면 불러오기 결과의 NEW 줄(지원자ID → import_id)로 다시 채울 수 있다.
-- 개발 DB:  표 이름에 접두사가 붙어 있으면(DEV_ 등) 아래 prefix 값을 바꾼다(제약 · 인덱스 이름에도 같은 접두사를 붙인다).
-- 다시 돌려도 된다: 있는 칸은 더하지 않고, 없는 칸 · 제약 · 인덱스는 건너뛴다.
-- 확인하지 못했다: 외부 PC 에 Oracle 이 없어 실제 Oracle 에서 돌려 보지 못했다. 먼저 개발 스키마에서 돌려 본다.

SET SERVEROUTPUT ON

DECLARE
  prefix VARCHAR2(10) := '';

  FUNCTION t(name VARCHAR2) RETURN VARCHAR2 IS
  BEGIN
    RETURN UPPER(prefix) || UPPER(name);
  END;

  PROCEDURE add_column(tbl VARCHAR2, col VARCHAR2, def VARCHAR2, note VARCHAR2) IS
    x NUMBER;
  BEGIN
    SELECT COUNT(*) INTO x FROM user_tab_columns WHERE table_name = t(tbl) AND column_name = UPPER(col);
    IF x = 0 THEN
      EXECUTE IMMEDIATE 'ALTER TABLE ' || t(tbl) || ' ADD (' || col || ' ' || def || ')';
      DBMS_OUTPUT.PUT_LINE('칸 더함: ' || t(tbl) || '.' || UPPER(col));
    ELSE
      DBMS_OUTPUT.PUT_LINE('칸 있음(건너뜀): ' || t(tbl) || '.' || UPPER(col));
    END IF;
    EXECUTE IMMEDIATE 'COMMENT ON COLUMN ' || t(tbl) || '.' || col || ' IS ''' || note || '''';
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

  PROCEDURE drop_index(name VARCHAR2) IS
    x NUMBER;
  BEGIN
    SELECT COUNT(*) INTO x FROM user_indexes WHERE index_name = t(name);
    IF x > 0 THEN
      EXECUTE IMMEDIATE 'DROP INDEX ' || t(name);
      DBMS_OUTPUT.PUT_LINE('인덱스 지움: ' || t(name));
    ELSE
      DBMS_OUTPUT.PUT_LINE('인덱스 없음(건너뜀): ' || t(name));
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
BEGIN
  -- 1. 기본사항의 받은 불러오기 칸
  drop_constraint('experienced_applicant', 'exp_applicant_import_id_foreign_key');
  drop_index('exp_applicant_import_id_index');
  drop_column('experienced_applicant', 'import_id');

  -- 2. AI 가 만든 줄에 모델 · 지시문 판(12/14 설계 공통 규칙 B4)
  add_column('experienced_follow_up_recommendation', 'ai_model_name', 'VARCHAR2(100 CHAR)',
    '추천을 만든 AI 모델 이름(Agent 가 저장 요청에 보낸 model. 12/14 설계 공통 규칙 B4, 2026-12-15)');
  add_column('experienced_follow_up_recommendation', 'prompt_version', 'VARCHAR2(30 CHAR)',
    '추천을 만든 지시문 판(서버 글자 follow-up-v1. 2026-12-15)');
  add_column('experienced_interview_report', 'prompt_version', 'VARCHAR2(30 CHAR)',
    '만들 때 쓴 지시문 판(서버 글자 interview-report-v1. 12/14 설계 공통 규칙 B4, 2026-12-15)');
  COMMIT;
END;
/
