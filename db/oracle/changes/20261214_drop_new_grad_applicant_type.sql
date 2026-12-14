-- 신입 지원자의 유형 칸과 "신입 유형 판정" 코드 그룹을 지운다(2026-12-14. 이식 P020. 12/14 DB 설계 new-grad-applicant.md · codes.md 4번).
--
-- 언제 쓰나: P019 까지 적용한 스키마에 이 판의 backend 를 올리기 전이나 뒤에 한 번.
--            새 backend 는 이 칸을 쓰지 않는다. 칸이 남아 있으면 NOT NULL 이라 지원자 기본사항을 올릴 때 넣기가 실패하므로, 올리기 전에 돌린다.
--            처음 설치하는 스키마에는 필요 없다(지금 schema.sql 에 이 칸이 없다).
-- 무엇을:
--   지움 new_grad_applicant.applicant_type(지원자의 유형은 채용 시즌의 유형 new_grad_recruitment.applicant_type 이다. P012 에서 더한 칸)
--   지움 코드 그룹 NEW_GRAD_APPLICANT_TYPE_RULE(코드가 있으면 코드도). 기본사항 파일의 유형 값을 읽지 않으므로 쓰는 곳이 없다.
--   다른 표 · 코드 · 인덱스는 바꾸지 않는다.
-- 지우기 전에: 지원자의 유형이 시즌의 유형과 다른 시즌을 DBMS_OUTPUT 으로 적는다(시즌별 건수). 지운 뒤에는 그 지원자들도 시즌의 유형으로 보이고,
--            질문 · 사전 리포트를 다시 만들면 시즌의 유형 에이전트로 만든다. 이미 만든 것은 그대로다.
--            시즌의 유형을 바꿔야 하면 지우기 전에 사람이 new_grad_recruitment.applicant_type 을 UPDATE 한다(화면에서는 바꿀 수 없다).
-- 개발 DB:  표 이름에 접두사가 붙어 있으면(DEV_ 등) 아래 prefix 값을 바꾼다.
-- 다시 돌려도 된다: 칸 · 코드 그룹이 이미 없으면 건너뛴다.
-- 확인하지 못했다: 외부 PC 에 Oracle 이 없어 실제 Oracle 에서 돌려 보지 못했다. 먼저 개발 스키마에서 돌려 본다.

SET SERVEROUTPUT ON

DECLARE
  prefix VARCHAR2(10) := '';
  season_table VARCHAR2(128);
  applicant_table VARCHAR2(128);
  code_table VARCHAR2(128);
  group_table VARCHAR2(128);
  n NUMBER;
  TYPE ref_cursor IS REF CURSOR;
  diffs ref_cursor;
  season_id VARCHAR2(20);
  season_name VARCHAR2(60);
  season_type VARCHAR2(30);
  other_count NUMBER;
BEGIN
  season_table := UPPER(prefix) || 'NEW_GRAD_RECRUITMENT';
  applicant_table := UPPER(prefix) || 'NEW_GRAD_APPLICANT';
  code_table := UPPER(prefix) || 'COMMON_CODE';
  group_table := UPPER(prefix) || 'COMMON_CODE_GROUP';

  -- 1. 지원자의 유형이 시즌의 유형과 다른 곳을 적는다(바꾸지 않는다)
  SELECT COUNT(*) INTO n FROM user_tab_columns WHERE table_name = applicant_table AND column_name = 'APPLICANT_TYPE';
  IF n > 0 THEN
    OPEN diffs FOR 'SELECT r.recruitment_id, r.recruitment_name, r.applicant_type, COUNT(*) FROM ' || season_table || ' r JOIN '
      || applicant_table || ' a ON a.recruitment_id = r.recruitment_id AND a.is_deleted = ''N'''
      || ' WHERE a.applicant_type <> r.applicant_type GROUP BY r.recruitment_id, r.recruitment_name, r.applicant_type ORDER BY r.recruitment_id';
    LOOP
      FETCH diffs INTO season_id, season_name, season_type, other_count;
      EXIT WHEN diffs%NOTFOUND;
      DBMS_OUTPUT.PUT_LINE('시즌의 유형(' || season_type || ')과 다른 지원자 ' || other_count || '명: ' || season_id || ' ' || season_name);
    END LOOP;
    CLOSE diffs;

    -- 2. 칸 지우기
    EXECUTE IMMEDIATE 'ALTER TABLE ' || applicant_table || ' DROP COLUMN applicant_type';
    DBMS_OUTPUT.PUT_LINE('칸 지움: ' || applicant_table || '.APPLICANT_TYPE');
  ELSE
    DBMS_OUTPUT.PUT_LINE('칸 없음(건너뜀): ' || applicant_table || '.APPLICANT_TYPE');
  END IF;

  -- 3. 코드 그룹 지우기(코드 먼저)
  EXECUTE IMMEDIATE 'DELETE FROM ' || code_table || ' WHERE group_code = ''NEW_GRAD_APPLICANT_TYPE_RULE''';
  n := SQL%ROWCOUNT;
  EXECUTE IMMEDIATE 'DELETE FROM ' || group_table || ' WHERE group_code = ''NEW_GRAD_APPLICANT_TYPE_RULE''';
  DBMS_OUTPUT.PUT_LINE('코드 그룹 NEW_GRAD_APPLICANT_TYPE_RULE 지움: 그룹 ' || SQL%ROWCOUNT || '줄, 코드 ' || n || '줄');
  COMMIT;
END;
/
