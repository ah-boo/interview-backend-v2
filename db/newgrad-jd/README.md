# 신입 JD 데이터 (ITV_NEW_JD_MST)

공채 JD 자료(PPT)에서 뽑은 글과, 그것을 신입 JD 표에 넣는 INSERT 문이다(2026-12-23). 사내로 함께 가져간다.

| 파일 | 내용 |
| --- | --- |
| `jd-2026-2h.md` | '26 하반기 공채 JD 자료(슬라이드 38장)에서 뽑은 글. 사업부 6곳 · 직무 11개. **원본은 이 파일이다** |
| `make_sql.py` | md → INSERT 문(표준 라이브러리만) |
| `newgrad-jd.sql` | 만들어진 INSERT 문 11건. 접두사 없음(운영용). 손으로 고치지 않는다 |

## 넣기

- 운영: `newgrad-jd.sql` 을 돌린다.
- 개발 DB(표 접두사 `DEV_`): `python db/newgrad-jd/make_sql.py DEV_` 로 `newgrad-jd-DEV_.sql` 을 만들어 돌린다(저장소에 넣지 않는다).
- **최신 것만 둔다**: 스크립트가 표의 줄을 모두 지우고 새로 넣는다. 다시 돌려도 된다. 끝에서 COMMIT 한다. SQL*Plus 에서는 중간에 오류가 나면 모두 되돌리고 멈춘다(`WHENEVER SQLERROR`).
- 파일은 UTF-8 이다. SQL*Plus 는 `NLS_LANG=.AL32UTF8` 로 돌린다. DBeaver 는 스크립트로 실행한다. `SET DEFINE OFF;` · `WHENEVER …;` 두 줄은 SQL*Plus 명령이라 DBeaver 에서 오류가 나면 그 두 줄만 건너뛴다(각각 한 문장이라 `DELETE` 는 그대로 돈다). 돌린 뒤 `SELECT COUNT(*) FROM ITV_NEW_JD_MST;` 가 11 인지 본다(더 많으면 지우지 않고 또 넣은 것이다). 이때는 자동 COMMIT 을 끄고, 오류가 나면 ROLLBACK 한다.
- `JD_ID` 는 `'NJD' + 오늘 날짜 + ITV_NEW_SEQ` 다(서버가 만드는 ID 와 같은 꼴).

## 칸에 들어가는 것

| 칸 | md 의 어디 |
| --- | --- |
| `APLY_DIV` · `JOB_CTGR` | 슬라이드 제목의 `사업부 > 직무`. 지원자의 지원부문 · 지원직군과 글자가 정확히 같아야 맞는다 |
| `JOB_DSCR_TXT` | 직무 첫 장의 소개 글(한 줄로 이었다) |
| `RESP_TXT` | Role |
| `RCMD_CRS_TXT` | Recommended Subject |
| `NEED_CMPTNC_TXT` | Requirements |
| `PREF_CMPTNC_TXT` | Pluses |

넣지 않는 것: 근무지, Career Vision(표에 칸이 없다). md 에는 남아 있다.

## 다음 공채 때

새 자료에서 뽑은 md 를 `jd-연도-반기.md` 로 넣고 앞의 md 를 지운 뒤(`jd-*.md` 는 하나만 둔다) `python db/newgrad-jd/make_sql.py` 를 돌린다. 제목이 `## 슬라이드 N — 사업부 > 직무`, 구역이 `### Role` 등인 모양을 지켜야 한다. 빈 칸이 있으면 스크립트가 멈춘다. 자료에서 한 항목이 두 줄로 나뉜 것은 md 에서 한 줄로 잇는다.

## 확인한 것 · 못 한 것

- H2(Oracle 호환 모드)에서 11건이 들어가는 것을 확인했다. 다만 H2 에 `TO_CLOB` 이 없어 그 함수만 뺀 사본으로 돌렸다. **실제 Oracle 에서는 아직 돌리지 않았다.**
- 지원자 파일의 지원부문 · 지원직군에 실제로 오는 글자가 이 자료의 표기(예 `메모리사업부`, `CTO_반도체연구소`)와 같은지는 사내에서 확인한다. 다르면 md 의 제목을 그 글자로 고치고 다시 만든다.
