-- 앱 표 · 시퀀스를 모두 지운다(2026-12-14 ~). 사내 DB 를 새 판의 schema.sql 로 다시 만들기 전에 돌린다.
--
-- 언제 쓰나: DB 모양이 바뀌는 이식 단위(P012 ~)를 사내에 얹을 때마다 한 번. 순서는
--            (1) 이 파일 → (2) 그 판의 schema.sql → (3) design-constraints.sql → (4) 앱을 띄운다(처음 값은 앱이 넣는다).
--            2026-12-14 사용자 결정: 사내 DB 에는 개발 · 시험 데이터뿐이라 지워도 된다. 실제로 써야 하는 데이터가 생기면 쓰지 않는다.
-- 무엇을:   아래 목록의 표(지금 schema.sql 의 표 모두)와 시퀀스 넷. 데이터도 함께 사라진다. 되돌릴 수 없다.
--            사내 사용자 · 부서 표처럼 목록에 없는 표는 건드리지 않는다. 표를 더하거나 없애는 단위는 이 목록도 고친다
--            (없앤 표는 목록에 남겨 둔다: 옛 DB 에서 지우게).
-- 개발 DB:  표 이름에 접두사가 붙어 있으면(DEV_ 등) 아래 prefix 값을 바꾼다.
-- 다시 돌려도 된다: 이미 없는 표 · 시퀀스는 건너뛴다.
-- 확인하지 못했다: 외부 PC 에 Oracle 이 없어 실제 Oracle 에서 돌려 보지 못했다. 먼저 개발 스키마에서 돌려 본다.

SET SERVEROUTPUT ON

DECLARE
  prefix VARCHAR2(10) := '';
  TYPE names IS TABLE OF VARCHAR2(128);
  app_tables names := names(
    'AGENT', 'COMMON_CODE', 'COMMON_CODE_GROUP',
    'EXPERIENCED_APPLICANT', 'EXPERIENCED_APPLICANT_ACTIVITY', 'EXPERIENCED_APPLICANT_ATTACHMENT',
    'EXPERIENCED_APPLICANT_EDUCATION', 'EXPERIENCED_APPLICANT_IMPORT', 'EXPERIENCED_APPLICANT_IMPORT_RESULT',
    'EXPERIENCED_APPLICANT_LANGUAGE_CERTIFICATE', 'EXPERIENCED_APPLICANT_MOTIVATION', 'EXPERIENCED_APPLICANT_RESEARCH_CAREER',
    'EXPERIENCED_APPLICANT_WORK_CAREER', 'EXPERIENCED_FOLLOW_UP_ADOPTION', 'EXPERIENCED_FOLLOW_UP_RECOMMENDATION',
    'EXPERIENCED_INTERVIEW_EVALUATION', 'EXPERIENCED_INTERVIEW_REPORT', 'EXPERIENCED_INTERVIEW_SCHEDULE',
    'EXPERIENCED_INTERVIEW_SCHEDULE_INTERVIEWER', 'EXPERIENCED_INTERVIEW_SESSION', 'EXPERIENCED_INTERVIEW_UTTERANCE',
    'EXPERIENCED_INTERVIEWER_MEMO', 'EXPERIENCED_MAIL_DELIVERY', 'EXPERIENCED_PRE_INTERVIEW_REPORT',
    'EXPERIENCED_PRE_INTERVIEW_REPORT_ATTACHMENT', 'EXPERIENCED_QUESTION', 'EXPERIENCED_QUESTION_ASKED_MARK',
    'EXPERIENCED_QUESTION_SET', 'FOLLOW_UP_SETTING', 'NEW_GRAD_APPLICANT',
    'NEW_GRAD_APPLICANT_ACTIVITY', 'NEW_GRAD_APPLICANT_AWARD', 'NEW_GRAD_APPLICANT_BASIC',
    'NEW_GRAD_APPLICANT_CAREER', 'NEW_GRAD_APPLICANT_CERTIFICATE', 'NEW_GRAD_APPLICANT_COURSE',
    'NEW_GRAD_APPLICANT_EDUCATION', 'NEW_GRAD_APPLICANT_ESSAY', 'NEW_GRAD_APPLICANT_SCHEDULE',
    'NEW_GRAD_CHECK_POINT', 'NEW_GRAD_INTERVIEW_KIND_REPORT',
    'NEW_GRAD_INTERVIEWER_GROUP', 'NEW_GRAD_INTERVIEWER_SCHEDULE', 'NEW_GRAD_PRE_INTERVIEW_REPORT',
    'NEW_GRAD_QUESTION', 'NEW_GRAD_QUESTION_ASKED_MARK', 'NEW_GRAD_QUESTION_SET',
    'NEW_GRAD_RECRUITMENT', 'PERMISSION', 'PERMISSION_ASSIGNMENT',
    'PERSONA', 'QUESTION_BANK', 'QUESTION_GENERATION_SETTING',
    'QUESTION_TYPE', 'REPORT_ITEM', 'REPORT_SETTING');
  app_sequences names := names('COMMON_SEQUENCE', 'EXPERIENCED_SEQUENCE', 'NEW_GRAD_SEQUENCE', 'QUESTION_SEQUENCE');
  n NUMBER;
  dropped NUMBER := 0;
BEGIN
  FOR i IN 1 .. app_tables.COUNT LOOP
    SELECT COUNT(*) INTO n FROM user_tables WHERE table_name = UPPER(prefix) || app_tables(i);
    IF n = 1 THEN
      EXECUTE IMMEDIATE 'DROP TABLE ' || UPPER(prefix) || app_tables(i) || ' CASCADE CONSTRAINTS PURGE';
      dropped := dropped + 1;
    ELSE
      DBMS_OUTPUT.PUT_LINE('없음(건너뜀): ' || UPPER(prefix) || app_tables(i));
    END IF;
  END LOOP;
  DBMS_OUTPUT.PUT_LINE('지운 표: ' || dropped || '개');

  FOR i IN 1 .. app_sequences.COUNT LOOP
    SELECT COUNT(*) INTO n FROM user_sequences WHERE sequence_name = UPPER(prefix) || app_sequences(i);
    IF n = 1 THEN
      EXECUTE IMMEDIATE 'DROP SEQUENCE ' || UPPER(prefix) || app_sequences(i);
      DBMS_OUTPUT.PUT_LINE('시퀀스 지움: ' || UPPER(prefix) || app_sequences(i));
    ELSE
      DBMS_OUTPUT.PUT_LINE('없음(건너뜀): ' || UPPER(prefix) || app_sequences(i));
    END IF;
  END LOOP;
END;
/
