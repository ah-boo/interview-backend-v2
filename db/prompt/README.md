# 프롬프트 데이터 (ITV_PROMPT_MST)

새 Agent 서버의 기본 프롬프트 16건에 우리가 쓴 3건을 더한 19건과, 그것을 프롬프트 표에 넣는 INSERT 문이다(2026-12-24. 17건은 2026-12-25, 18건은 2026-12-27, 19건은 2026-12-28). 사내로 함께 가져간다.

Agent 는 작업을 할 때마다 이 표를 먼저 읽는다(`GET /internal/v1/prompts/{작업}`. API 명세 18.3). 맞는 줄이 없으면 Agent 에 함께 배포된 파일의 프롬프트를 쓴다. 19건은 그 파일과 같은 글이라 넣어도 결과는 같고, 표의 글을 고치면 길어야 60초 뒤부터 고친 글이 쓰인다. 지금 읽히는 것은 사전 리포트 · 질문의 12건(신입 질문 `question` / `NEW_GRAD` 포함. 2026-12-28), 면접 뒤 리포트의 2건(`evaluation_overview` · `evaluation_report`. 2026-12-25), 학력 · 경력 요약 1건(`career_summary`. 2026-12-27)이다(면접 중의 3건 · `report_diarize` 는 읽는 곳이 없다).

| 파일 | 내용 |
| --- | --- |
| `prompts.json` | 새 Agent 쪽에서 받은 등록용 자료(`dsinterview_prompts_seed.json` 그대로). 작업 12가지 · 16건. **원본은 이 파일이다** |
| `prompts-ours.json` | 우리가 쓴 프롬프트(같은 모양). 지금은 3건: 면접 뒤 리포트의 총평 `evaluation_overview`(Agent 의 `prompts/evaluation_overview/default.md` 와 같은 글. 2026-12-25)와 사전 리포트의 학력 · 경력 요약 `career_summary`(Agent 의 `prompts/career_summary/default.md` 와 같은 글. 2026-12-27. API 명세 18.7), 신입 질문 `question` / `NEW_GRAD`(Agent 의 `prompts/question/NEW_GRAD/default.md` 와 같은 글. 2026-12-28: 질문 유형마다 설정한 수만큼 만들고 못 채운 유형은 이유를 적는다. API 명세 18.2. **이 줄이 표에 없으면 신입도 모든 유형 공통인 `question` 줄(전체에서 그 수만큼)을 쓰게 되므로, 표를 쓰는 곳에서는 꼭 넣는다**). 새 Agent 쪽 자료를 새로 받아도 이 파일은 그대로 둔다 |
| `make_sql.py` | json → INSERT 문(표준 라이브러리만) |
| `prompt.sql` | 만들어진 INSERT 문 19건(두 json 을 합친 것). 접두사 없음(운영용). 손으로 고치지 않는다 |

## 넣기

- 운영: `prompt.sql` 을 돌린다.
- 개발 DB(표 접두사 `DEV_`): `python db/prompt/make_sql.py DEV_` 로 `prompt-DEV_.sql` 을 만들어 돌린다(저장소에 넣지 않는다).
- **표의 줄을 모두 지우고 새로 넣는다.** 다시 돌려도 19건이다. **화면에서 프롬프트를 고치기 시작한 뒤에는 돌리지 않는다**(고친 것이 사라진다).
- 그 뒤에 새 프롬프트 한 건만 넣어야 하면(예: 2026-12-28 에 더한 `question` / `NEW_GRAD`) `prompt.sql` 에서 그 건의 `INSERT` 문 하나만 골라 돌리고 `COMMIT` 한다. 맨 앞의 `DELETE` 문은 돌리지 않는다. 넣기 전에 같은 작업 · 유형 조합의 줄이 없는지 먼저 본다(아래 "같은 작업 · 유형 조합은 한 줄만 둔다").
- 끝에서 COMMIT 한다. SQL*Plus 에서는 중간에 오류가 나면 모두 되돌리고 멈춘다(`WHENEVER SQLERROR`).
- 파일은 UTF-8 이다. SQL*Plus 는 `NLS_LANG=.AL32UTF8` 로 돌린다. DBeaver 는 스크립트로 실행한다. `SET DEFINE OFF;` · `WHENEVER …;` 두 줄은 SQL*Plus 명령이라 DBeaver 에서 오류가 나면 그 두 줄만 건너뛴다(각각 한 문장이라 `DELETE` 는 그대로 돈다). 돌린 뒤 `SELECT COUNT(*) FROM ITV_PROMPT_MST;` 가 19 인지 본다(더 많으면 지우지 않고 또 넣은 것이다). 이때는 자동 COMMIT 을 끄고, 오류가 나면 ROLLBACK 한다.
- `PROMPT_ID` 는 `'PMT' + 오늘 날짜 + ITV_CMN_SEQ` 다(서버가 만드는 ID 와 같은 꼴).

## 칸에 들어가는 것

| 칸 | json 의 어디 | 값 |
| --- | --- | --- |
| `TASK_ID` | `task` | 작업 이름. `key_career` · `verification` · `question` · `question_regenerate` · `follow_up_regenerate` · `first_question_index` · `persona_question` · `live_refine` · `live_detect` · `live_followup` · `report_diarize` · `evaluation_report` · `evaluation_overview`(우리 것) · `career_summary`(우리 것) |
| `APLCNT_TYPE` | `applicant_type` | `NEW_GRAD` · `EXPERIENCED`(API 명세의 `Track` 과 같다) 또는 NULL |
| `DTL_TYPE` | `detail_type` | 19건 모두 NULL. 넣을 값은 정하지 않았다 |
| `INTV_TYPE` | `interview_type` | `JOB` · `PERSONALITY`(API 명세의 `InterviewType` 과 같다) 또는 NULL |
| `SYSTEM_PROMPT` | `system` | 글자 그대로 |
| `USR_PROMPT` | `user` | 글자 그대로 |

지키는 것(새 Agent 쪽이 정한 규칙):

- 글은 한 글자도 바꾸지 않는다. `{{ applicant | to_json }}` 같은 곳은 Agent 가 값을 채우는 자리다. 줄바꿈도 그대로 둔다.
- 유형 칸이 NULL 이면 "모두에 적용"이다. 빈 글자를 넣지 않는다.
- 같은 작업 · 유형 조합은 한 줄만 둔다. 표에 유니크 제약은 없고(DB 명명 규칙) 스크립트가 겹치면 멈춘다.

## 프롬프트가 바뀌면

`prompts.json` 을 새 것으로 바꾸고(우리 것은 `prompts-ours.json` 과 Agent 의 파일을 함께 고친다) `python db/prompt/make_sql.py` 를 돌린다. 스크립트가 만든 SQL 의 글을 다시 읽어 json 과 같은지 스스로 확인한다.

## 확인한 것 · 못 한 것

- H2(Oracle 호환 모드)에서 16건이 들어가고, 들어간 글이 json 과 글자까지 같으며(SHA-256), 두 번 돌려도 16건인 것을 확인했다(2026-12-24. 17건 · 18건 · 19건이 된 뒤에는 스크립트의 자체 확인만 돌렸다). 다만 H2 에 `TO_CLOB` 이 없어 그 함수만 뺀 사본으로 돌렸다. **실제 Oracle 에서는 아직 돌리지 않았다.**
- **넣어도 결과는 같다.** Agent 는 이 표를 먼저 읽지만(위) 19건은 Agent 의 파일과 같은 글이다. 표가 비어 있으면 파일의 프롬프트로 동작한다(open-questions 66번).
