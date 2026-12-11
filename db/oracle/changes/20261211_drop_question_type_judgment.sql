-- 질문 유형 판단 결과 표 둘을 지운다(2026-12-11).
--
-- 언제 쓰나: 2026-12-11 전의 schema.sql 로 만든 스키마에 지금 판을 올릴 때 한 번.
--            처음 설치하는 스키마에는 필요 없다(지금 schema.sql 에 이 표가 없다).
-- 무엇을:   new_grad_question_type_judgment, experienced_question_type_judgment.
--            보여 줄 화면이 없고 서버가 한 번도 줄을 넣지 않아 늘 비어 있었다(2026-12-11 사용자 결정으로 설계에서 뺐다).
--            코드 그룹 JUDGMENT_RESULT 도 이 표만 썼으므로 지운다.
-- 개발 DB:  표 이름에 접두사가 붙어 있으면(DEV_ 등) 아래 prefix 값을 바꾼다.
-- 다시 돌려도 된다: 이미 없는 표 · 코드는 건너뛴다.
-- 확인하지 못했다: 이 PC 에 Oracle 이 없어 실제 Oracle 에서 돌려 보지 못했다. 먼저 개발 스키마에서 돌려 본다.

SET SERVEROUTPUT ON

DECLARE
  prefix VARCHAR2(10) := '';
  TYPE names IS TABLE OF VARCHAR2(128);
  old_tables names := names('NEW_GRAD_QUESTION_TYPE_JUDGMENT', 'EXPERIENCED_QUESTION_TYPE_JUDGMENT');
  n NUMBER;
BEGIN
  FOR i IN 1 .. old_tables.COUNT LOOP
    SELECT COUNT(*) INTO n FROM user_tables WHERE table_name = UPPER(prefix) || old_tables(i);
    IF n = 1 THEN
      EXECUTE IMMEDIATE 'DROP TABLE ' || UPPER(prefix) || old_tables(i) || ' CASCADE CONSTRAINTS PURGE';
      DBMS_OUTPUT.PUT_LINE('지움: ' || UPPER(prefix) || old_tables(i));
    ELSE
      DBMS_OUTPUT.PUT_LINE('없음(건너뜀): ' || UPPER(prefix) || old_tables(i));
    END IF;
  END LOOP;

  SELECT COUNT(*) INTO n FROM user_tables WHERE table_name = UPPER(prefix) || 'COMMON_CODE';
  IF n = 1 THEN
    EXECUTE IMMEDIATE 'DELETE FROM ' || UPPER(prefix) || 'COMMON_CODE WHERE group_code = ''JUDGMENT_RESULT''';
    DBMS_OUTPUT.PUT_LINE('코드 지움: ' || SQL%ROWCOUNT || '줄');
    EXECUTE IMMEDIATE 'DELETE FROM ' || UPPER(prefix) || 'COMMON_CODE_GROUP WHERE group_code = ''JUDGMENT_RESULT''';
    DBMS_OUTPUT.PUT_LINE('코드 그룹 지움: ' || SQL%ROWCOUNT || '줄');
    COMMIT;
  END IF;
END;
/
