# DB 설계 폴더(2026-12-04 ~ 12-15)

2026-12-04 에 새로 구상한 DB 설계를 담은 폴더다. **지금 DB 의 정본은 이 폴더가 아니다.**

| 무엇을 볼 때 | 정본 |
|---|---|
| 표 · 칸 · 타입 · 기본 키 · 인덱스(유니크는 쓰지 않는다. 2026-12-17) | `db/oracle/schema.sql`(엔티티에서 `./gradlew generateOracleSchema`) |
| CHECK · 참조(주석) · 기본값 · 엔티티로 적지 못한 인덱스 · 시퀀스 설정 · 설명 | `db/oracle/design-constraints.sql`(`./gradlew generateDesignConstraints`) |
| 표 · 칸 명세(논리명 · 설명 포함) | `docs/db-spec-oracle.md`(`python db/oracle/gen_db_spec.py`) |
| 표와 칸이 왜 그런 모양인지(결정 · 이력) | `docs/database.md` |
| 사내 DB 만들기 | `reset-app-tables.sql` → `schema.sql` → `design-constraints.sql`(통째로 다시 만든다) |

## 이 폴더의 `.sql` 8개: 지금도 쓴다

`tools/DesignConstraintsGenerator`(테스트 소스)가 이 `.sql` 을 `schema.sql` 과 견주어 `design-constraints.sql` 을 만들고, `gen_db_spec.py` 가 여기의 `COMMENT` 를 명세서의 논리명 · 설명으로 쓴다. 그래서 **표 · 칸 · 제약 · 칸 설명이 바뀌면 이 `.sql` 도 함께 고친다.**

- `sequences.sql`, `new-grad-db.sql`, `new-grad-schedule-db.sql`, `new-grad-generation-db.sql`, `persona-db.sql`, `agent-db.sql`, `system-db.sql`, `experienced-db.sql`
- 2026-12-16: 칸 설명은 `design-constraints.sql` 에도 들어가 Oracle 에 걸리고, 복합 기본 키의 칸 순서는 `schema.sql` 이 여기를 따른다.
- 2026-12-15 에 단계별 바꾸기 SQL(`db/oracle/changes/`)을 없애면서, 거기에만 있던 최신 칸 설명을 이 `.sql` 로 옮겼다.

## 이 폴더의 `.md`: 지난 설계 기록

영역별로 그때 정한 것과 이유를 적은 기록이다. 2026-12-19 에 표별 칸의 형식(직원 칸 75자 등)과 직원 칸 설명(사번 → 녹스아이디)만 설계 SQL 에 맞췄다. 그 뒤에 바뀐 것(코드 관리 · 질문 은행 · 면접위원 묶음 · 실제 지원자로 테스트 등을 없앰)이 모두 반영돼 있지는 않다. 지금 모양은 위의 정본을 본다.

**외래 키는 걸지 않는다(2026-12-22 결정).** 아래 기록의 "외래 키"와 그림의 FK 는 "그 표를 가리키는 칸"으로 읽는다. `.sql` 에는 `-- 참조(제약 없음): 표(칸) -> 표(칸)` 주석으로 적는다.

| 파일 | 내용 |
|---|---|
| `new-grad-db.md` | 신입 지원자(채용 시즌 · 지원자 · 파일마다 표) |
| `new-grad-schedule-db.md` | 신입 면접 일정 |
| `new-grad-generation-db.md` | 신입 사전 리포트 · 질문 묶음 · 질문 · 물었음 표시 |
| `experienced-db.md` | 경력 지원자 · 면접 일정 · 리포트 · 질문 · 면접 방 · 메일 |
| `agent-db.md` | 에이전트 관리 |
| `persona-db.md` | 페르소나 |
| `system-db.md` | 시스템 관리(권한) |
| `sequences.md` | 공유 시퀀스 넷과 ID 모양 |
| `upload-items.md` | 사용자가 준 "채용 파일 업로드 항목 정리"(원문 그대로) |

2026-12-15 에 지운 것(git 기록에 있다): `tables.md`(표 목록. 명세서가 대신한다), `codes.md`(코드 표를 없앰), `upload-items-vs-db.md`(12/04 대조), `iv-retirement.md`(옛 `IV_` 표 걷어내기를 마침).
