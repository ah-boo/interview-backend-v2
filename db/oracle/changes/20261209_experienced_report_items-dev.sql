-- 경력 에이전트의 리포트 항목을 새 견본(글로벌인재포털의 평가 항목)으로 바꾼다(2026-12-09). 개발 DB(DEV_ 접두사)용 판.
-- 운영용 원본은 같은 폴더의 20261209_experienced_report_items.sql 이다. 두 파일은 표 · 시퀀스 이름의 DEV_ 만 다르다. 하나를 고치면 다른 것도 고친다.
--
-- 언제 쓰나: 2026-12-09 전의 판으로 에이전트를 넣은 스키마에 한 번. 그 뒤에 처음 설치한 스키마는 이미 새 항목이라 바뀌는 줄이 없다.
-- 무엇을:   경력(track = 'EXPERIENCED') 에이전트의 리포트 항목을 면접 종류에 맞춰 바꾼다.
--            - 직무 면접(interview_kind_code = 'JOB'):
--                옛 항목 Job Description · 보유역량 FIT
--             →  보유 역량 및 업무 경험 및 성과 · 보유기술/자격증/외국어 · 조직적응 · 종합의견
--            - 인성 면접(interview_kind_code = 'PERSONALITY'):
--                옛 항목 협업과 소통 · 이직 동기 · 조직 적응
--             →  직무 및 경력에 대한 이해 · 성격/문화적 적합성/열정/소통 · 지식/경험/창의성 · 종합의견
--            신입 에이전트와, 관리자가 더한 다른 면접 종류는 건드리지 않는다.
-- 어떻게:   옛 항목 줄은 지움 표시(is_deleted = 'Y')하고 새 항목 줄을 넣는다(지우지 않는다).
--            경력 면접 평가(experienced_interview_evaluation)가 옛 항목 ID 를 가리키고 항목 이름 · 순서를 따로 들고 있어서,
--            이미 적은 평가는 옛 항목 이름 그대로 남는다. 리포트 작성 탭의 저장 규칙(docs/db-v2/20261204/agent-db.md 2절 10번)과 같은 방식이다.
-- 건너뛰는 에이전트: 지금 항목이 옛 견본과 꼭 같지 않으면(관리자가 항목을 고쳐 저장했으면) 바꾸지 않는다.
--            건너뛴 에이전트는 끝에 DBMS_OUTPUT 으로 적는다. 그 에이전트는 화면(에이전트 관리 › 리포트 작성 › 기본값으로 되돌리기)에서 바꾼다.
-- 이미 만든 AI 리포트: 바뀌지 않는다(만들 때의 항목으로 저장되어 있다). 이 뒤에 만드는 리포트부터 새 항목을 쓴다.
-- 새 줄의 사번: SYSTEM(설치할 때 넣은 값과 같다). 리포트 작성 탭의 "마지막 저장"(report_setting)은 건드리지 않는다.
-- 다시 돌려도 된다: 이미 바뀐 에이전트는 옛 견본과 같지 않으므로 건너뛴다(건너뜀 목록에 나온다).
-- 개발 DB(DEV_ 접두사): 같은 폴더의 20261209_experienced_report_items-dev.sql 을 쓴다(표 · 시퀀스 이름만 DEV_ 를 붙인 판).
--            ./gradlew generatePrefixedSchema 가 만든 판은 쓰지 않는다. 그 도구는 표를 만드는 문장의 이름만 바꾸고 SELECT · UPDATE · INSERT 안의 이름은 바꾸지 않는다.
-- 확인하지 못했다: 이 PC 에 Oracle 이 없어 실제 Oracle 에서 돌려 보지 못했다. 먼저 개발 스키마에서 돌려 본다.
--            같은 일을 하는 H2 용 문장으로 로컬 DB 에서만 확인했다.

SET SERVEROUTPUT ON

DECLARE
  TYPE names IS TABLE OF VARCHAR2(100);
  TYPE texts IS TABLE OF VARCHAR2(500);
  changed NUMBER := 0;
  skipped NUMBER := 0;

  -- 이 에이전트의 지우지 않은 항목이 옛 견본(old_names, 순서 그대로)과 꼭 같은가
  FUNCTION same_as(p_agent VARCHAR2, old_names names) RETURN BOOLEAN IS
    n NUMBER := 0;
  BEGIN
    FOR r IN (SELECT item_name FROM DEV_report_item WHERE agent_id = p_agent AND is_deleted = 'N' ORDER BY sort_order) LOOP
      n := n + 1;
      IF n > old_names.COUNT OR r.item_name <> old_names(n) THEN
        RETURN FALSE;
      END IF;
    END LOOP;
    RETURN n = old_names.COUNT;
  END;

  PROCEDURE replace_items(p_kind VARCHAR2, old_names names, new_names names, new_texts texts) IS
  BEGIN
    FOR a IN (SELECT agent_id FROM DEV_agent WHERE track = 'EXPERIENCED' AND interview_kind_code = p_kind AND is_deleted = 'N' ORDER BY agent_id) LOOP
      IF same_as(a.agent_id, old_names) THEN
        UPDATE DEV_report_item SET is_deleted = 'Y', updated_by = 'SYSTEM', updated_at = SYSTIMESTAMP
         WHERE agent_id = a.agent_id AND is_deleted = 'N';
        FOR i IN 1 .. new_names.COUNT LOOP
          INSERT INTO DEV_report_item (report_item_id, agent_id, sort_order, item_name, description, is_deleted, created_by, created_at, updated_by, updated_at)
          VALUES ('RPI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(DEV_common_sequence.NEXTVAL, 8, '0'), a.agent_id, i, new_names(i), new_texts(i), 'N', 'SYSTEM', SYSTIMESTAMP, 'SYSTEM', SYSTIMESTAMP);
        END LOOP;
        changed := changed + 1;
      ELSE
        skipped := skipped + 1;
        DBMS_OUTPUT.PUT_LINE('건너뜀(항목이 옛 견본과 다름): ' || a.agent_id || ' ' || p_kind);
      END IF;
    END LOOP;
  END;
BEGIN
  replace_items('JOB',
    names('Job Description', '보유역량 FIT'),
    names('보유 역량 및 업무 경험 및 성과', '보유기술/자격증/외국어', '조직적응', '종합의견'),
    texts('보유한 역량과 업무 경험, 성과를 구체적인 사례와 결과로 설명하는가',
          '직무에 필요한 기술 · 자격증 · 외국어를 실제로 쓴 수준이 확인되는가',
          '새 조직의 방식에 맞추고 구성원과 함께 일한 경험이 있는가',
          '직무 면접 전체를 종합한 의견'));
  replace_items('PERSONALITY',
    names('협업과 소통', '이직 동기', '조직 적응'),
    names('직무 및 경력에 대한 이해', '성격/문화적 적합성/열정/소통', '지식/경험/창의성', '종합의견'),
    texts('지원한 직무를 정확히 알고 자신의 경력과 이어서 설명하는가',
          '성격과 일하는 방식이 조직과 맞고, 일에 대한 열정과 소통하는 방식이 드러나는가',
          '가진 지식과 경험을 새로운 문제에 자기 방식으로 적용한 사례가 있는가',
          '인성 면접 전체를 종합한 의견'));
  COMMIT;
  DBMS_OUTPUT.PUT_LINE('바꾼 에이전트 ' || changed || '개, 건너뛴 에이전트 ' || skipped || '개');
END;
/
