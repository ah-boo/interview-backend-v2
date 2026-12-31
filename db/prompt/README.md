# 프롬프트 데이터 (ITV_PROMPT_MST)

Agent 서버의 기본 프롬프트 17건과, 그것을 프롬프트 표에 넣는 INSERT 문이다(2026-12-24. 2026-12-31 에 신입 질문용 `question` / `NEW_GRAD` 를 더했다: 신입은 순위 묶음마다 질문을 만든다. 우리가 더했던 3건은 2026-12-30 에 뺐다: Agent 를 고치지 않고 쓰기로 해 읽는 곳이 없다). 사내로 함께 가져간다.

Agent 는 작업을 할 때마다 이 표를 먼저 읽는다(`GET /internal/v1/prompts/{작업}`. API 명세 18.3). 맞는 줄이 없으면 Agent 에 함께 배포된 파일의 프롬프트를 쓴다. 17건은 그 파일과 같은 글이라 넣어도 결과는 같고, 표의 글을 고치면 길어야 60초 뒤부터 고친 글이 쓰인다. 사전 리포트 · 질문 · 면접 중 · 면접 뒤 리포트의 작업 12가지가 모두 읽는다.

| 파일 | 내용 |
| --- | --- |
| `prompts.json` | 새 Agent 쪽에서 받은 등록용 자료(`dsinterview_prompts_seed.json`)에 신입 질문용 1건을 더한 것. 작업 12가지 · 17건. **원본은 이 파일이다** |
| `make_sql.py` | json → INSERT 문(표준 라이브러리만) |
| `prompt.sql` | 만들어진 INSERT 문 17건. 접두사 없음(운영용). 손으로 고치지 않는다 |

## 넣기

- 운영: `prompt.sql` 을 돌린다.
- 개발 DB(표 접두사 `DEV_`): `python db/prompt/make_sql.py DEV_` 로 `prompt-DEV_.sql` 을 만들어 돌린다(저장소에 넣지 않는다).
- **표의 줄을 모두 지우고 새로 넣는다.** 다시 돌려도 17건이다. **옛 16건을 넣은 DB 는 다시 넣는다**(넣지 않으면 신입도 전체에서 그 수만 만들라는 옛 글이 쓰인다). **화면에서 프롬프트를 고치기 시작한 뒤에는 돌리지 않는다**(고친 것이 사라진다).
- 끝에서 COMMIT 한다. SQL*Plus 에서는 중간에 오류가 나면 모두 되돌리고 멈춘다(`WHENEVER SQLERROR`).
- 파일은 UTF-8 이다. SQL*Plus 는 `NLS_LANG=.AL32UTF8` 로 돌린다. DBeaver 는 스크립트로 실행한다. `SET DEFINE OFF;` · `WHENEVER …;` 두 줄은 SQL*Plus 명령이라 DBeaver 에서 오류가 나면 그 두 줄만 건너뛴다(각각 한 문장이라 `DELETE` 는 그대로 돈다). 돌린 뒤 `SELECT COUNT(*) FROM ITV_PROMPT_MST;` 가 17 인지 본다(더 많으면 지우지 않고 또 넣은 것이다). 이때는 자동 COMMIT 을 끄고, 오류가 나면 ROLLBACK 한다.
- `PROMPT_ID` 는 `'PMT' + 오늘 날짜 + ITV_CMN_SEQ` 다(서버가 만드는 ID 와 같은 꼴).

## 칸에 들어가는 것

| 칸 | json 의 어디 | 값 |
| --- | --- | --- |
| `TASK_ID` | `task` | 작업 이름. `key_career` · `verification` · `question` · `question_regenerate` · `follow_up_regenerate` · `first_question_index` · `persona_question` · `live_refine` · `live_detect` · `live_followup` · `report_diarize` · `evaluation_report` |
| `APLCNT_TYPE` | `applicant_type` | `NEW_GRAD` · `EXPERIENCED`(API 명세의 `Track` 과 같다) 또는 NULL |
| `DTL_TYPE` | `detail_type` | 17건 모두 NULL. 넣을 값은 정하지 않았다 |
| `INTV_TYPE` | `interview_type` | `JOB` · `PERSONALITY`(API 명세의 `InterviewType` 과 같다) 또는 NULL |
| `SYSTEM_PROMPT` | `system` | 글자 그대로 |
| `USR_PROMPT` | `user` | 글자 그대로 |

지키는 것(새 Agent 쪽이 정한 규칙):

- 글은 한 글자도 바꾸지 않는다. `{{ applicant | to_json }}` 같은 곳은 Agent 가 값을 채우는 자리다. 줄바꿈도 그대로 둔다.
- 유형 칸이 NULL 이면 "모두에 적용"이다. 빈 글자를 넣지 않는다.
- 같은 작업 · 유형 조합은 한 줄만 둔다. 표에 유니크 제약은 없고(DB 명명 규칙) 스크립트가 겹치면 멈춘다.

## 프롬프트가 바뀌면

`prompts.json` 을 새 것으로 바꾸고 `python db/prompt/make_sql.py` 를 돌린다. 스크립트가 만든 SQL 의 글을 다시 읽어 json 과 같은지 스스로 확인한다.

## 확인한 것 · 못 한 것

- H2(Oracle 호환 모드)에서 16건이 들어가고, 들어간 글이 json 과 글자까지 같으며(SHA-256), 두 번 돌려도 16건인 것을 확인했다(2026-12-24. 신입 질문용 1건은 더하기 전이다). 다만 H2 에 `TO_CLOB` 이 없어 그 함수만 뺀 사본으로 돌렸다. **실제 Oracle 에서는 아직 돌리지 않았다.**
- **넣어도 결과는 같다.** Agent 는 이 표를 먼저 읽지만(위) 17건은 Agent 의 파일과 같은 글이다. 표가 비어 있으면 파일의 프롬프트로 동작한다(open-questions 66번).
- **유형 칸에는 Agent 쪽 값만 넣는다**(`NEW_GRAD` · `EXPERIENCED`, `JOB` · `PERSONALITY`). 우리 코드 `TECH` · `HR` 이 한 줄이라도 있으면 그 작업의 만들기가 모두 실패한다(2026-12-30. API 명세 18.3).
