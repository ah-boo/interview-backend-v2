# 새로 구상하는 DB 설계(2026-12-04 ~)

2026-12-04 사용자 지시 "지금부터 새롭게 구상하는 내용은 새롭게 폴더를 만들자"로 만든 폴더다. 브랜치는 `db-review-20261204`.

- 출발점: 사용자가 준 채용 파일 업로드 항목 목록(`upload-items.md`). 이 목록으로 지원자 정보 표를 다시 구성한다. 신입부터 하나씩 이야기해 정한다.
- **개발 사본 메모(2026-12-11)**: 이 폴더는 설계 레포 `db-review-20261204` 의 `docs/20261204/` 를 옮긴 사본이다. 설명 문서(`.md`)는 2026-12-11 원본과 같다.
  - **`.sql` 은 지금 코드에 맞춘 판이다.** 2026-12-09 "질문마다 페르소나"(질문 줄의 `persona_id` · `generated_question_set_id`, 묶음의 `persona_id` 없앰)는 아직 코드 · `db/oracle/schema.sql` 에 넣지 않아, `experienced-db.sql` · `new-grad-generation-db.sql` 은 그 전 모양이다. `tools/DesignConstraintsGenerator` 가 이 폴더의 `.sql` 을 `schema.sql` 과 견주어 `db/oracle/design-constraints.sql` 을 만들기 때문이다. 코드에 넣을 때 원본 `.sql` 로 바꾼다.
  - 그래서 `experienced-db.md` · `new-grad-generation-db.md` · `persona-db.md` · `tables.md` 가 말하는 질문 줄의 페르소나 칸은 아직 코드에 없다.
  - **2026-12-15**: 그 가운데 질문 줄의 `generated_question_set_id`(AI가 실제로 만든 묶음)는 코드 · `.sql` 에 넣었다(이식 P037. `check_9`). 질문 줄의 `persona_id` 는 넣지 않는다: 2026-12-15 에 면접위원 묶음을 없애고 페르소나를 페르소나 묶음(`persona_id` · `default_question_set_id`)으로 남기기로 해, 질문마다의 페르소나가 필요 없다. 페르소나 묶음의 줄은 `generated_question_set_id` 가 그 페르소나 묶음이다.
  - 원본에만 있는 `alter-20261209-question-persona*.sql` · `comments*.sql` 은 옮기지 않았다(이 폴더의 `.sql` 은 모두 위 도구가 읽는다).
- 지금까지의 설계(`../20261201/`)는 참고용이다. 이 폴더에서 새로 정한 것이 그와 다르면 이 폴더의 것을 따른다. `../20261201/` 의 문서는 사용자가 말할 때만 고친다.

| 파일 | 내용 |
|---|---|
| `tables.md` | **표 한눈에 보기**: 표 54개를 영역별로 표 이름 · 한국어 이름 · 칸 수 · 기본 키 · 가리키는 표로. `tools/db/build-table-list-20261204.js` 가 생성 스크립트에서 만든다 |
| `upload-items.md` | 사용자가 준 "채용 파일 업로드 항목 정리"(신입 8 · 면접 일정 2 · 경력 8 파일). 원문 그대로 |
| `upload-items-vs-db.md` | 위 목록과 `../20261201/` 설계의 차이, 지금까지 이야기한 것(3a절), 정할 것(4절) |
| `new-grad-db.md` | 신입 지원자 DB 새 구상(표 10개: 채용 시즌 · 신입 지원자 · 파일마다 표 여덟, 공통 규칙, 표별 칸, 정할 것) |
| `new-grad-db.sql` | 위 표 10개의 Oracle 생성 스크립트. `tools/db/build-newgrad-20261204.js` 가 문서의 표별 칸과 함께 만든다 |
| `codes.md` | 코드로 관리하는 항목(코드 그룹 · 코드 · 상태가 바뀌는 때) |
| `new-grad-schedule-db.md` | 신입 면접 일정 DB 새 구상(표 3개, 올리기 · 조 · 다른 표 맞추기 규칙, 정할 것) |
| `new-grad-schedule-db.sql` | 위 표 3개의 Oracle 생성 스크립트. `tools/db/build-newgrad-schedule-20261204.js` 가 만든다 |
| `new-grad-generation-db.md` | 신입 사전 리포트 · 질문 묶음 · 질문 · 물었음 표시 DB 새 구상(표 4개, 질문마다 페르소나(2026-12-09), 상태와 다시 시도, 저장하지 않고 계산하는 상태, 정할 것) |
| `new-grad-generation-db.sql` | 위 표 4개의 Oracle 생성 스크립트. `tools/db/build-newgrad-generation-20261204.js` 가 만든다 |
| `sequences.md` | 공유 시퀀스 넷(신입용 · 경력용 · 질문용 · 공용)과 ID 모양, 키가 겹치지 않는 까닭 |
| `sequences.sql` | 위 시퀀스 넷의 Oracle 생성 스크립트. 다른 생성 스크립트보다 먼저 돌린다 |
| `persona-db.md` | 페르소나 DB 새 구상(표 1개, 지우기 · 끄기 규칙, 처음 값, 정할 것) |
| `persona-db.sql` | 위 표의 Oracle 생성 스크립트와 처음 값 다섯. `tools/db/build-persona-20261204.js` 가 만든다 |
| `agent-db.md` | 에이전트 관리 DB 새 구상(목업 · `../20261201/` 대조 분석, 표 6개, 추가 · 복사 · 지우기 규칙, 정할 것) |
| `system-db.md` | 시스템 관리 DB 새 구상(사용자 · 부서는 사내 표를 읽기만, 권한 · 권한 연결 · 질문 은행 · 코드 그룹 · 코드 표 5개, AI 작업 표는 두지 않음. 질문 은행 · 코드 그룹 · 코드 표는 2026-12-15 에 없앴다) |
| `system-db.sql` | 위 표 가운데 2개(권한 · 권한 연결)의 Oracle 생성 스크립트와 처음 값(권한 둘 · 처음 관리자). 질문 은행 · 코드 그룹 · 코드 표는 2026-12-15 에 손으로 지웠다. `tools/db/build-system-20261204.js` 가 만든다 |
| `iv-retirement.md` | 개발 레포의 옛 `IV_` 표 30개를 걷어내는 순서와 대신하는 새 표(2026-12-05 결정. 옛 데이터는 옮기지 않음) |
| `experienced-db.md` | 경력 지원자 DB 새 구상(2026-12-05 정한 것, 표 25개: 지원자 정보 · 불러오기 · 면접 일정, 면접 전 사전 리포트 · 질문, 면접 중 · 뒤 면접 방부터 메일까지. 뷰 불러오기 · 새 지원자만 받기 · 유형 판정 · 30일 뒤 숨기기, 정할 것) |
| `experienced-db.sql` | 위 표 25개의 Oracle 생성 스크립트. `tools/db/build-experienced-20261204.js` 가 만든다 |
| `agent-db.sql` | 위 표 6개의 Oracle 생성 스크립트와 처음 에이전트 14개(유형 7 × 인성 · 직무). `tools/db/build-agent-20261204.js` 가 만든다 |

표는 모두 54개다: 신입 지원자 10 · 신입 면접 일정 3 · 신입 사전 리포트와 질문 4 · 페르소나 1 · 에이전트 6 · 시스템 관리 5 · 경력 25(질문 유형 판단 결과 표 둘은 2026-12-11 사용자 결정으로 뺐다) (시퀀스 넷은 따로). 사용자 · 부서는 사내 표(`USERS` · `DEPARTMENT`)를 읽기만 한다.

생성 스크립트를 돌리는 순서: `sequences.sql` → `new-grad-db.sql` → `persona-db.sql` → `agent-db.sql` → `system-db.sql` → `experienced-db.sql` → `new-grad-schedule-db.sql` → `new-grad-generation-db.sql`(앞의 표를 외래 키로 가리키므로. 질문 묶음이 에이전트를, 질문 줄이 페르소나 · 질문 유형을, 경력 면접 일정 · 질문 묶음 · 질문 줄이 에이전트 · 페르소나 · 질문 유형 · 리포트 항목을 가리킨다).

`comments.sql` · `comments-dev.sql`: 이미 만든 DB에 표 · 칸 설명(COMMENT)만 다시 넣는 스크립트(표 54개 · 설명 866줄, 2026-12-07 · 12-09 · 12-11 다시 만듦). `-dev` 는 사내 개발 DB처럼 표 이름 앞에 `DEV_` 가 붙은 표용이다. 각 생성 스크립트의 COMMENT 문을 `tools/db/build-comments-20261204.js` 가 모은다. 생성 스크립트를 다시 만들면 이것도 다시 돌린다.

`alter-20261209-question-persona.sql` · `-dev.sql`: 이미 만든 DB를 2026-12-09 "질문마다 페르소나" 설계로 바꾸는 변경 스크립트(질문 줄에 `persona_id` · `generated_question_set_id` 를 더해 채우고, 묶음의 `persona_id` 를 지운다). `tools/db/build-alter-20261209-question-persona.js` 가 만든다. 한 번만 돌린다.
