-- 옛 IV_ 표와 시퀀스를 지운다(2026-12-06).
--
-- 언제 쓰나: 옛 판(2026-12-03 전의 main. 표 이름이 IV_ 로 시작)으로 만든 스키마에 지금 판을 올릴 때 한 번.
--            처음 설치하는 스키마(옛 판이 돈 적이 없는 스키마)에는 필요 없다.
-- 무엇을:   옛 판의 schema.sql 이 만들던 표 42개와 시퀀스 42개. 지금 판은 이 가운데 어느 것도 읽거나 쓰지 않는다.
--            (목록은 db/oracle/schema.sql 의 git 기록 전체에서 "한 번이라도 있었고 지금은 없는 것"으로 뽑았다.)
-- 옛 데이터: 옮기지 않고 지운다(docs/db-v2/20261204/iv-retirement.md 의 결정 6번. 2026-12-05). 되살릴 수 없으니 필요하면 먼저 백업한다.
-- 순서:     1) 앱을 멈춘다  2) 이 파일  3) db/oracle/schema.sql(새 표)  4) db/oracle/design-constraints.sql(설계의 제약 · 인덱스)
--            5) 환경변수를 바꾼다(docs/auth.md 6절: JWT_SECRET 새 값, Redis 의 iv:refresh:* 지우기)  6) 앱을 띄운다
-- 다시 돌려도 된다: 이미 없는 표 · 시퀀스는 건너뛴다.
-- 확인하지 못했다: 이 PC 에 Oracle 이 없어 실제 Oracle 에서 돌려 보지 못했다. 먼저 개발 스키마에서 돌려 본다.

SET SERVEROUTPUT ON

DECLARE
  TYPE names IS TABLE OF VARCHAR2(128);
  old_tables names := names(
    'IV_AI_EVALUATION', 'IV_AI_JOB', 'IV_BRIEFING', 'IV_CANDIDATE',
    'IV_EVALUATION', 'IV_EVAL_CRITERION', 'IV_EX_ATTACH', 'IV_EX_INTERVIEW',
    'IV_EX_QSET', 'IV_EX_SYNC', 'IV_EX_TABLE', 'IV_FOLLOW_UP',
    'IV_FOLLOW_UP_SETTING', 'IV_INTERVIEW', 'IV_INTERVIEW_ASSIGNEE', 'IV_INTERVIEW_KIND',
    'IV_JOB_POSTING', 'IV_MAIL_DELIVERY', 'IV_MY_MEMO', 'IV_MY_QSET',
    'IV_NG_FILE', 'IV_NG_GROUP', 'IV_NG_QSET', 'IV_NG_REGEN_PLAN',
    'IV_PERSONA', 'IV_QTYPE_CONDITION', 'IV_QUESTION', 'IV_QUESTION_BANK',
    'IV_QUESTION_FEEDBACK', 'IV_QUESTION_SETTING', 'IV_QUESTION_TYPE', 'IV_RECRUITMENT',
    'IV_RECRUIT_TYPE', 'IV_REPORT', 'IV_REPORT_ITEM', 'IV_REPORT_SETTING',
    'IV_ROOM', 'IV_ROOM_EVENT', 'IV_UPLOAD_BATCH', 'IV_UPLOAD_ERROR',
    'IV_USER_ACCOUNT', 'IV_UTTERANCE'
  );
  old_sequences names := names(
    'IV_AI_EVALUATION_SEQ', 'IV_AI_JOB_SEQ', 'IV_BRIEFING_SEQ', 'IV_CANDIDATE_SEQ',
    'IV_EVALUATION_SEQ', 'IV_EVAL_CRITERION_SEQ', 'IV_EX_ATTACH_SEQ', 'IV_EX_INTERVIEW_SEQ',
    'IV_EX_QSET_SEQ', 'IV_EX_SYNC_SEQ', 'IV_EX_TABLE_SEQ', 'IV_FOLLOW_UP_SEQ',
    'IV_FOLLOW_UP_SETTING_SEQ', 'IV_INTERVIEW_ASSIGNEE_SEQ', 'IV_INTERVIEW_KIND_SEQ', 'IV_INTERVIEW_SEQ',
    'IV_JOB_POSTING_SEQ', 'IV_MAIL_DELIVERY_SEQ', 'IV_MY_MEMO_SEQ', 'IV_MY_QSET_SEQ',
    'IV_NG_FILE_SEQ', 'IV_NG_GROUP_SEQ', 'IV_NG_QSET_SEQ', 'IV_NG_REGEN_PLAN_SEQ',
    'IV_PERSONA_SEQ', 'IV_QTYPE_CONDITION_SEQ', 'IV_QUESTION_BANK_SEQ', 'IV_QUESTION_FEEDBACK_SEQ',
    'IV_QUESTION_SEQ', 'IV_QUESTION_SETTING_SEQ', 'IV_QUESTION_TYPE_SEQ', 'IV_RECRUITMENT_SEQ',
    'IV_RECRUIT_TYPE_SEQ', 'IV_REPORT_ITEM_SEQ', 'IV_REPORT_SEQ', 'IV_REPORT_SETTING_SEQ',
    'IV_ROOM_EVENT_SEQ', 'IV_ROOM_SEQ', 'IV_UPLOAD_BATCH_SEQ', 'IV_UPLOAD_ERROR_SEQ',
    'IV_USER_ACCOUNT_SEQ', 'IV_UTTERANCE_SEQ'
  );
  dropped_tables PLS_INTEGER := 0;
  dropped_sequences PLS_INTEGER := 0;
BEGIN
  FOR i IN 1 .. old_tables.COUNT LOOP
    BEGIN
      EXECUTE IMMEDIATE 'DROP TABLE ' || old_tables(i) || ' CASCADE CONSTRAINTS PURGE';
      dropped_tables := dropped_tables + 1;
    EXCEPTION
      WHEN OTHERS THEN
        IF SQLCODE != -942 THEN  -- ORA-00942: 표가 없다(이미 지웠다)
          RAISE;
        END IF;
    END;
  END LOOP;
  FOR i IN 1 .. old_sequences.COUNT LOOP
    BEGIN
      EXECUTE IMMEDIATE 'DROP SEQUENCE ' || old_sequences(i);
      dropped_sequences := dropped_sequences + 1;
    EXCEPTION
      WHEN OTHERS THEN
        IF SQLCODE != -2289 THEN  -- ORA-02289: 시퀀스가 없다(이미 지웠다)
          RAISE;
        END IF;
    END;
  END LOOP;
  DBMS_OUTPUT.PUT_LINE('지운 표 ' || dropped_tables || '개, 시퀀스 ' || dropped_sequences || '개');
END;
/

-- 남은 것이 없는지 확인한다(0줄이어야 한다)
SELECT object_type, object_name FROM user_objects
 WHERE object_name LIKE 'IV\_%' ESCAPE '\' AND object_type IN ('TABLE', 'SEQUENCE')
 ORDER BY object_type, object_name;
