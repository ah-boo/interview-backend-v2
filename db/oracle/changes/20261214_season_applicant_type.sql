-- 신입 채용 시즌에 유형 칸을 더한다(2026-12-14. 이식 P012).
--
-- 언제 쓰나: 2026-12-14 전의 schema.sql 로 만든 스키마에 이 판의 backend 를 올리기 전에 한 번.
--            새 backend 는 ddl-auto=validate 라 이 칸이 없으면 뜨지 않는다. 처음 설치하는 스키마에는 필요 없다(지금 schema.sql 에 들어 있다).
-- 무엇을:   더함 new_grad_recruitment.applicant_type VARCHAR2(30 CHAR) NOT NULL(CHECK 없음. 서버가 코드 표 APPLICANT_TYPE 으로 검사한다).
--            지움 없음. 다른 표 · 코드 · 인덱스는 바꾸지 않는다.
-- 이미 있는 시즌의 값: 그 시즌의 지우지 않은 지원자가 모두 한 유형이면 그 유형, 지원자가 없거나 유형이 섞여 있으면 OPEN(공채).
--            OPEN 으로 넣은 시즌은 끝에 DBMS_OUTPUT 으로 적는다. 유형은 만든 뒤에 바꾸는 화면이 없으니, 다른 값이어야 하면 사람이 UPDATE 한다.
--            지원자의 유형(new_grad_applicant.applicant_type)은 그대로 둔다(아직 쓴다).
-- 개발 DB:  표 이름에 접두사가 붙어 있으면(DEV_ 등) 아래 prefix 값을 바꾼다.
-- 다시 돌려도 된다: 칸이 이미 있으면 더하지 않고, 값이 찬 시즌은 건너뛰고, 이미 NOT NULL 이면 그대로 둔다.
-- 확인하지 못했다: 외부 PC 에 Oracle 이 없어 실제 Oracle 에서 돌려 보지 못했다. 먼저 개발 스키마에서 돌려 본다.

SET SERVEROUTPUT ON

DECLARE
  prefix VARCHAR2(10) := '';
  season_table VARCHAR2(128);
  applicant_table VARCHAR2(128);
  n NUMBER;
  nullable_flag VARCHAR2(1);
  filled NUMBER := 0;
  defaulted NUMBER := 0;
  TYPE ref_cursor IS REF CURSOR;
  seasons ref_cursor;
  season_id VARCHAR2(20);
  season_name VARCHAR2(60);
  type_count NUMBER;
  one_type VARCHAR2(30);
BEGIN
  season_table := UPPER(prefix) || 'NEW_GRAD_RECRUITMENT';
  applicant_table := UPPER(prefix) || 'NEW_GRAD_APPLICANT';

  -- 1. 칸 더하기(NULL 허용으로 먼저)
  SELECT COUNT(*) INTO n FROM user_tab_columns WHERE table_name = season_table AND column_name = 'APPLICANT_TYPE';
  IF n = 0 THEN
    EXECUTE IMMEDIATE 'ALTER TABLE ' || season_table || ' ADD (applicant_type VARCHAR2(30 CHAR))';
    DBMS_OUTPUT.PUT_LINE('칸 더함: ' || season_table || '.APPLICANT_TYPE');
  ELSE
    DBMS_OUTPUT.PUT_LINE('칸 있음(건너뜀): ' || season_table || '.APPLICANT_TYPE');
  END IF;

  -- 2. 이미 있는 시즌의 값 채우기
  OPEN seasons FOR 'SELECT recruitment_id, recruitment_name FROM ' || season_table || ' WHERE applicant_type IS NULL';
  LOOP
    FETCH seasons INTO season_id, season_name;
    EXIT WHEN seasons%NOTFOUND;
    EXECUTE IMMEDIATE 'SELECT COUNT(DISTINCT applicant_type), MAX(applicant_type) FROM ' || applicant_table
      || ' WHERE recruitment_id = :1 AND is_deleted = ''N''' INTO type_count, one_type USING season_id;
    IF type_count = 1 THEN
      EXECUTE IMMEDIATE 'UPDATE ' || season_table || ' SET applicant_type = :1 WHERE recruitment_id = :2' USING one_type, season_id;
      filled := filled + 1;
    ELSE
      EXECUTE IMMEDIATE 'UPDATE ' || season_table || ' SET applicant_type = ''OPEN'' WHERE recruitment_id = :1' USING season_id;
      defaulted := defaulted + 1;
      DBMS_OUTPUT.PUT_LINE('OPEN 으로 넣음(' || CASE WHEN type_count = 0 THEN '지원자 없음' ELSE '유형 ' || type_count || '가지' END || '): '
        || season_id || ' ' || season_name);
    END IF;
  END LOOP;
  CLOSE seasons;
  DBMS_OUTPUT.PUT_LINE('지원자 유형으로 채운 시즌 ' || filled || '개, OPEN 으로 넣은 시즌 ' || defaulted || '개');

  -- 3. NOT NULL 로
  SELECT nullable INTO nullable_flag FROM user_tab_columns WHERE table_name = season_table AND column_name = 'APPLICANT_TYPE';
  IF nullable_flag = 'Y' THEN
    EXECUTE IMMEDIATE 'ALTER TABLE ' || season_table || ' MODIFY (applicant_type NOT NULL)';
    DBMS_OUTPUT.PUT_LINE('NOT NULL 로 바꿈');
  END IF;
  COMMIT;
END;
/
