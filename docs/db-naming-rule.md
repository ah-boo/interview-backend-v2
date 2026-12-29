# DB 명명 규칙

> 2026-12-16 초안, **2026-12-17 확정 · 적용**(초안의 선택을 그대로 확정했다. 4장).
> 대상: 면접 지원 서비스 백엔드(interview-backend-v2)의 Oracle 표 55개, 칸 약 600개(공통 다섯 칸 빼고. 이름 332가지).
> **이름의 정본은 이 문서의 표다.** 3장과 부록 A · B 를 고친 뒤 `python db/naming/build_names.py` 를 돌리면 `db/naming/abbreviations.tsv` · `names.tsv` 가 다시 만들어지고, 빌드(`OracleSchemaTest`)가 엔티티의 이름을 이 파일로 검사한다.
> "지금" 열은 2026-12-17 까지 쓰던 옛 이름이다(옛 문서 · 옛 DB 를 읽을 때 찾아보는 용도).

## 1. 왜 바꾸나

- 지금 이름은 LLM 과 사람이 바로 읽도록 영어 낱말을 풀어 썼다(`new_grad_applicant.next_attempt_at`).
- 사내 다른 시스템은 "대문자 + 표준 약어 + 종류 끝말" 규칙을 쓴다(`WWR_WORKWEAR_MST`, `REG_DT`, `USE_YN`). 이 규칙에 맞추라는 요청을 받았다.
- 이 문서는 그 규칙과, 규칙을 우리 DB 에 적용한 이름을 적는다.

## 2. 규칙

### 2.1 공통

- 대문자 영어와 숫자, `_` 만 쓴다.
- 낱말은 3장의 약어 사전에 있는 약어로 쓴다. 사전에 없는 낱말은 먼저 사전에 더하고 쓴다(같은 낱말을 사람마다 다르게 줄이지 않기 위해서다).
- 표 이름은 26자, 칸 이름은 30자 이내로 한다(개발 DB 는 표 앞에 `DEV_` 가 더 붙는다).
- Oracle 예약어를 이름으로 쓰지 않는다(`DESC`, `ORDER`, `DATE`, `LEVEL` 등).

### 2.2 표

`시스템 코드` + `영역` + `주제` + `종류 끝말`

| 자리 | 값 | 설명 |
|---|---|---|
| 시스템 코드 | `ITV` | 모든 표에 붙인다. 옛 표의 `IV_` 와 겹치지 않는다 |
| 영역 | `NEW` · `EXP` · 없음 | 신입 · 경력 · 공통 |
| 주제 | 약어 | `APLCNT`(지원자), `INTV`(면접), `QST`(질문), `RPT`(리포트) 등 |
| 종류 끝말 | `MST` · `INFO` · `DTL` · `ITM` · `SET` | 대표 · 정보 · 상세 · 항목 · 설정. 주제만으로 뜻이 분명하면 붙이지 않는다 |

예: `ITV_NEW_APLCNT_MST`(신입 지원자), `ITV_EXP_QST_DTL`(경력 질문), `ITV_RPT_ITM`(리포트 항목)

### 2.3 칸

`수식어` + `종류 끝말`. 맨 끝 낱말이 값의 종류를 나타낸다.

| 끝말 | 뜻 | 지금 | 바꾼 이름 |
|---|---|---|---|
| `_ID` | 시스템이 붙인 식별자, 사람(사용자 ID. 값은 사내 USERS 에서 찾은 녹스아이디, 2026-12-19) | `question_id`, `created_by` | `QST_ID`, `REG_ID` |
| `_NO` | 업무에서 쓰는 번호 | `applicant_number` | `APLCNT_NO` |
| `_NM` | 이름 | `company_name` | `CMPNY_NM` |
| `_CD` | 코드 | `department_code` | `DEPT_CD` |
| `_TYPE` | 구분 · 종류 | `interview_kind_code`, `file_kind` | `INTV_TYPE_CD`, `FILE_TYPE` |
| `_STAT` | 상태 | `generation_status` | `GEN_STAT` |
| `_DT` | 일시 · 날짜 | `next_attempt_at` | `NEXT_ATMPT_DT` |
| `_YYYY` · `_MM` · `_DD` · `_YYYYMM` | 연 · 월 · 일 · 연월 | `recruitment_year`, `award_year_month` | `RECRT_YYYY`, `AWD_YYYYMM` |
| `_YN` | 여부(Y/N) | `is_main_career` | `MAIN_CARR_YN` |
| `_CNT` | 개수 | `attempt_count` | `ATMPT_CNT` |
| `_SEQ` | 순번 | `sort_order` | `SORT_SEQ` |
| `_TXT` · `_CONT` | 긴 글 · 내용 | `question_text` | `QST_TXT` |
| `_ENC` · `_HASH` | 개인정보의 암호문 · 해시(2.6절) | - | `NM_ENC`, `NM_HASH` |

### 2.4 공통 칸

모든 표의 맨 끝에 이 순서로 둔다.

| 지금 | 바꾼 이름 | 뜻 |
|---|---|---|
| `created_by` | `REG_ID` | 등록자 ID |
| `created_at` | `REG_DT` | 등록일 |
| `updated_by` | `UPD_ID` | 수정자 ID |
| `updated_at` | `UPD_DT` | 수정일 |
| `is_deleted` | `DEL_YN` | 삭제 여부 |

사용 여부(`is_enabled`)는 `USE_YN` 이다.

### 2.5 제약 · 인덱스 · 시퀀스

받은 예시에는 없어서 우리가 정했다. **유니크(UK)는 쓰지 않는다**(2026-12-17 결정. 겹치면 안 되는 것은 서버가 저장 전에 확인한다). **외래 키(FK)도 걸지 않는다**(2026-12-22 결정. 가리키는 관계는 설계 SQL 의 `-- 참조(제약 없음): 표(칸) -> 표(칸)` 주석으로 적고, 맞추는 것은 서버가 한다).

| 종류 | 규칙 | 예 |
|---|---|---|
| 기본 키 | `PK_` + 표 | `PK_ITV_NEW_APLCNT_MST` |
| CHECK | `CK_` + 표 + `_번호` | `CK_ITV_PERSONA_MST_01` |
| 인덱스 | `IX_` + 표 + `_번호` | `IX_ITV_EXP_INTV_SCHD_01` |

번호는 설계 SQL(`docs/db-v2/20261204/*.sql`)에 적힌 순서다. **인덱스는 엔티티의 `@Index` 와 설계 SQL 양쪽에 같은 이름 · 같은 칸으로 적는다**(2026-12-17. 번호 이름은 겹치기 쉬워, 이름만 같고 칸이 다르면 `generateDesignConstraints` 가 멈춘다). 엔티티로 적을 수 없는 인덱스만 설계 SQL 에만 둔다.

| 종류 | 규칙 | 예 |
|---|---|---|
| 시퀀스 | `ITV_` + 영역 + `_SEQ` | `ITV_NEW_SEQ`, `ITV_EXP_SEQ`, `ITV_QST_SEQ`, `ITV_CMN_SEQ` |

### 2.6 개인정보 칸 (2026-12-17 결정)

**사람 이름 · 메일 · 전화번호 · 주민번호 · 계좌번호 · 생일**을 저장하는 칸을 만들 때는 같은 표에 칸 둘을 꼭 함께 만든다.

| 칸 | 뜻 | 형 |
|---|---|---|
| `원래 칸_ENC` | 암호문. 열쇠가 있으면 원래 값으로 되돌린다(화면에 보여 줄 때 쓴다) | `VARCHAR2(300 CHAR)` |
| `원래 칸_HASH` | 해시. 되돌릴 수 없다. 같은 값을 찾을 때만 쓴다 | `VARCHAR2(300 CHAR)` |

- 예: `NM` → `NM_ENC` · `NM_HASH`. 원래 칸 바로 아래에 이 순서로 둔다. 둘 다 NULL 을 허용한다.
- **지금은 칸만 있고 비어 있다.** 저장 · 조회 · 검색은 모두 평문 칸(`NM` 등)으로 개발한다. 새 칸을 채우거나 읽는 코드를 만들지 않는다.
- 암호화는 사내에서 붙인다. 제대로 도는 것을 확인한 뒤 평문 칸을 지운다(고칠 곳: [database.md](database.md) "개인정보 암호화를 붙일 때"). `_ENC` · `_HASH` 만 남아도 검사를 통과한다.
- 길이는 원래 칸과 상관없이 모두 300자다(2026-12-17 사용자 결정). 암호문은 원래 값보다 길어진다. 사내 암호화 방식이 정해지면 가장 긴 값의 암호문이 들어가는지 확인한다.
- 해시는 열쇠를 섞는 방식(HMAC 등)이어야 한다. 이름 · 전화번호는 그냥 해시하면 대입해서 알아낼 수 있다.
- 대상이 아닌 것: 사번 · 녹스아이디(2026-12-17 사용자 결정), 지원자 번호(받은 목록에 없다), 존경인물 `RSPCT_PERSON`(대개 유명인의 이름이다. 2026-12-17 사용자 확인). 이력서 글 · 면접 대화 · 파일 이름처럼 글 속에 개인정보가 섞일 수 있는 칸은 이 규칙으로 다루지 않는다.
- `PersonalColumnTest` 가 검사한다: 이름이나 설명이 개인정보인 칸에 두 칸이 없으면 빌드가 실패한다. `_NM` 으로 끝나는 새 칸은 사람 이름인지 아닌지를 정해야 한다. 걸렸지만 개인정보가 아닌 칸(예: 메일 발송 여부)은 그 테스트의 예외 목록 `NOT_PERSONAL` 에 더한다. 이름과 설명에 드러나지 않는 개인정보는 잡지 못한다.

## 3. 약어 사전

낱말 253개다(`user` 는 2026-12-19, `task` · `system` 은 2026-12-23 에 더했다). **약어는 이번에 지은 것이다. 사내 표준 용어 사전이 있으면 그쪽 약어로 바꾼다.** 한글은 그 낱말이 우리 칸 이름에서 쓰이는 뜻이다.


| 낱말 | 한글 | 약어 | 낱말 | 한글 | 약어 |
|---|---|---|---|---|---|
| academic | 학업 | `ACAD` | mail | 메일 | `MAIL` |
| acquired | 취득 | `ACQ` | main | 주 | `MAIN` |
| action | 처리 | `ACTN` | major | 전공 | `MAJOR` |
| activities | 활동 | `ACT` | mark | 표시 | `MARK` |
| activity | 활동 | `ACT` | match | 매칭 | `MATCH` |
| admission | 입학 | `ADMS` | max | 최대 | `MAX` |
| adoption | 채택 | `ADPT` | maximum | 최대 | `MAX` |
| advisor | 지도교수 | `ADVSR` | method | 방식 | `MTHD` |
| agent | 에이전트 | `AGENT` | middle | 중 | `MID` |
| ai | AI | `AI` | military | 병역 | `MIL` |
| alert | 알림 | `ALERT` | milliseconds | 밀리초 | `MS` |
| answer | 답변 | `ANS` | model | 모델 | `MODEL` |
| applicant | 지원자 | `APLCNT` | month | 월 | `MM` |
| apply | 지원 | `APLY` | motivation | 지원동기 | `MOTV` |
| asked | 물음 | `ASK` | name | 명 | `NM` |
| assignment | 부여 | `ASGN` | needs | 필요 | `NEED` |
| attachment | 첨부 | `ATCH` | new | 신규 | `NEW` |
| attempt | 시도 | `ATMPT` | next | 다음 | `NEXT` |
| attempted | 시도 | `ATMPT` | note | 비고 | `NOTE` |
| attend | 참석 | `ATND` | number | 번호 | `NO` |
| average | 평균 | `AVG` | offset | 위치 | `OFST` |
| award | 수상 | `AWD` | only | 전용 | `ONLY` |
| badge | 배지 | `BADGE` | order | 순서 | `SEQ` |
| banned | 금지 | `BAN` | organization | 기관 | `ORG` |
| base | 기준 | `BASE` | origin | 출처 | `ORGN` |
| branch | 군별 | `BRANCH` | parent | 상위 | `PRNT` |
| career | 경력 | `CARR` | pass | 합격 | `PASS` |
| category | 분류 | `CTGR` | path | 경로 | `PATH` |
| cause | 원인 | `CAUSE` | period | 기간 | `PERIOD` |
| certificate | 자격 | `CERT` | permission | 권한 | `PERM` |
| channel | 경로 | `CHNL` | person | 인물 | `PERSON` |
| check | 확인 | `CHK` | persona | 페르소나 | `PERSONA` |
| code | 코드 | `CD` | phd | 박사 | `PHD` |
| college | 단과대학 | `COLG` | place | 장소 | `PLACE` |
| company | 회사 | `CMPNY` | point | 점 | `PNT` |
| competency | 역량 | `CMPTNC` | points | 사항 | `PNT` |
| content | 내용 | `CONT` | position | 직위 | `POS` |
| converted | 환산 | `CONV` | posting | 공고 | `POST` |
| copied | 복사 | `COPY` | pre | 사전 | `PRE` |
| count | 수 | `CNT` | preferred | 우대 | `PREF` |
| country | 국가 | `CNTRY` | prepared | 준비 | `PREP` |
| course | 과목 | `CRS` | priority | 우선순위 | `PRIO` |
| created | 등록 | `REG` | progress | 진행 | `PROG` |
| creation | 생성 | `CRT` | prompt | 프롬프트 | `PROMPT` |
| credit | 학점 | `CRDT` | purpose | 목적 | `PURP` |
| criteria | 기준 | `CRIT` | question | 질문 | `QST` |
| current | 현재 | `CUR` | quote | 인용 | `QUOTE` |
| data | 데이터 | `DATA` | rank | 계급 | `RANK` |
| date | 일자 | `DT` | rationale | 근거 | `RATNL` |
| day | 일 | `DD` | raw | 원본 | `RAW` |
| default | 기본 | `DFLT` | reason | 사유 | `RSN` |
| deleted | 삭제 | `DEL` | received | 수신 | `RCV` |
| delivery | 발송 | `SEND` | recipient | 수신자 | `RCPT` |
| department | 부서 | `DEPT` | recognition | 인식 | `RECOG` |
| description | 설명 | `DSCR` | recommendation | 추천 | `RCMD` |
| desired | 희망 | `DSRD` | recruiter | 채용담당자 | `RECRTR` |
| detail | 상세 | `DTL` | recruitment | 채용 | `RECRT` |
| discharge | 전역 | `DSCHG` | refined | 정제 | `RFN` |
| discharged | 전역 | `DSCHG` | regeneration | 재생성 | `REGEN` |
| division | 부문 | `DIV` | region | 지역 | `RGN` |
| document | 문서 | `DOC` | remark | 비고 | `RMK` |
| duty | 직무 | `DUTY` | report | 리포트 | `RPT` |
| earned | 취득 | `EARN` | requested | 요청 | `REQ` |
| education | 학력 | `EDU` | required | 필수 | `REQD` |
| email | 이메일 | `EMAIL` | research | 연구 | `RSCH` |
| employed | 재직 | `EMPL` | respect | 존경 | `RSPCT` |
| employee | 사원 | `EMP` | respected | 존경 | `RSPCT` |
| enabled | 사용 | `USE` | responsibilities | 담당업무 | `RESP` |
| encrypted | 암호문 | `ENC` | result | 결과 | `RSLT` |
| end | 종료 | `END` | round | 차수 | `RND` |
| ended | 종료 | `END` | rule | 규칙 | `RULE` |
| enlisted | 입대 | `ENLST` | schedule | 일정 | `SCHD` |
| essay | 에세이 | `ESSAY` | scheduled | 예약 | `SCHD` |
| evaluation | 평가 | `EVAL` | school | 학교 | `SCHL` |
| examples | 예시 | `EXMPL` | scope | 범위 | `SCOPE` |
| exemption | 면제 | `EXMP` | score | 점수 | `SCORE` |
| existing | 기존 | `EXIST` | season | 시즌 | `SEASON` |
| expected | 예상 | `EXPT` | semester | 학기 | `SEM` |
| extracted | 추출 | `EXTR` | sent | 발송 | `SEND` |
| extraction | 추출 | `EXTR` | sequence | 순번 | `SEQ` |
| failure | 실패 | `FAIL` | service | 복무 | `SVC` |
| fallback | 대체 | `FLBK` | session | 진행 | `SESS` |
| field | 분야 | `FIELD` | set | 묶음 | `SET` |
| file | 파일 | `FILE` | size | 크기 | `SIZE` |
| fill | 채움 | `FILL` | skill | 특기 | `SKILL` |
| final | 최종 | `FINAL` | skip | 건너뜀 | `SKIP` |
| finished | 완료 | `FIN` | slot | 구간 | `SLOT` |
| first | 첫 | `FIRST` | small | 소 | `SML` |
| from | 출처 | `FROM` | sort | 정렬 | `SORT` |
| generated | 생성 | `GEN` | source | 출처 | `SRC` |
| generation | 생성 | `GEN` | sourcing | 소싱 | `SRCNG` |
| good | 우수 | `GOOD` | speaker | 화자 | `SPKR` |
| grade | 등급 | `GRD` | speech | 음성 | `SPEECH` |
| graduate | 대학원 | `GRAD` | stage | 단계 | `STAGE` |
| graduation | 졸업 | `GRDT` | start | 시작 | `STRT` |
| grant | 부여 | `GRANT` | started | 시작 | `STRT` |
| group | 그룹 | `GRP` | status | 상태 | `STAT` |
| guard | 지침 | `GUARD` | storage | 저장 | `STRG` |
| guide | 가이드 | `GUIDE` | style | 스타일 | `STYLE` |
| hash | 해시 | `HASH` | summary | 요약 | `SUMM` |
| hobby | 취미 | `HOBBY` | target | 대상 | `TRGT` |
| id | ID | `ID` | test | 시험 | `TEST` |
| import | 가져오기 | `IMP` | text | 글 | `TXT` |
| include | 포함 | `INCL` | thesis | 논문 | `THESIS` |
| integrated | 통합 | `INTG` | time | 시간 | `TIME` |
| intern | 인턴 | `INTERN` | title | 제목 | `TITLE` |
| interview | 면접 | `INTV` | tone | 색조 | `TONE` |
| interviewer | 면접위원 | `INTVR` | topic | 주제 | `TOPIC` |
| item | 항목 | `ITM` | total | 전체 | `TOT` |
| items | 항목 | `ITM` | track | 트랙 | `TRACK` |
| jd | JD | `JD` | transcript | 전사 | `TRNSCR` |
| job | 직무 | `JOB` | type | 구분 | `TYPE` |
| join | 입사 | `ENTR` | types | 구분 | `TYPE` |
| key | 키 | `KEY` | unknown | 미확인 | `UNKN` |
| kind | 종류 | `TYPE` | unsure | 불확실 | `UNSURE` |
| knox | 녹스 | `KNOX` | untyped | 유형없음 | `NOTYPE` |
| lab | 연구실 | `LAB` | updated | 수정 | `UPD` |
| language | 어학 | `LANG` | usage | 사용 | `USE` |
| large | 대 | `LRG` | used | 사용한 | `USED` |
| last | 마지막 | `LAST` | utterance | 발화 | `UTTR` |
| leave | 퇴사 | `RETR` | version | 버전 | `VER` |
| length | 길이 | `LEN` | weak | 미흡 | `WEAK` |
| level | 수준 | `LVL` | work | 근무 | `WORK` |
| liberal | 교양 | `LBRL` | writing | 작성 | `WRT` |
| location | 소재지 | `LOC` | year | 연도 | `YYYY` |
| user | 사용자 | `USR` | task | 작업 | `TASK` |
| system | 시스템 | `SYSTEM` | request | 요청 | `REQ` |

낱말 묶음과 따로 정한 것:

| 지금 | 바꾼 이름 | 까닭 |
|---|---|---|
| `…_at`, `…_date` | `…_DT` | 일시와 날짜를 같은 끝말로 쓴다 |
| `…_by` | `…_ID` | 값이 사용자 ID(녹스아이디)다 |
| `is_…` | `…_YN` | 여부 |
| `year` · `month` · `day` | `YYYY` · `MM` · `DD` | 사내 다른 시스템이 이렇게 쓴다 |
| `year_month` | `YYYYMM` | 연월 |
| `grade_year` | `SCHL_GRD` | 학년이다(연도가 아니라서 `YYYY` 를 쓰지 않는다) |
| `grade_point` | `GPA` | 학점 |
| `follow_up` | `FLW` | 꼬리 질문 |
| `pre_interview_report` | `PRE_RPT` | 사전 리포트 |
| `sequence_number`, `…_order` | `SEQ`, `…_SEQ` | 순번 |
| `needs_regeneration` | `REGEN_NEED_YN` | 여부 |
| `speech_recognition_model_name` | `STT_MODEL_NM` | 길이 |
| `join_…` / `leave_…` | `ENTR_…` / `RETR_…` | 입사 · 퇴사(`JOIN` 은 SQL 낱말) |

## 4. 정한 것 (2026-12-17)

초안의 물음 여덟 가지를 초안의 선택대로 확정했다. 사내 표준 용어 사전이 나오면 3장의 약어만 바꿔 다시 적용한다.

| # | 물음 | 정한 것 |
|---|---|---|
| 1 | 시스템 코드 `ITV` 를 써도 되나(사내에서 코드를 배정받아야 하나) | `ITV` |
| 2 | 사내 표준 용어 사전이 있나. 있으면 3장의 약어를 그것으로 바꾼다 | 없다고 보고 지음 |
| 3 | 종류 끝말(`MST` · `DTL` 등)을 모든 표에 붙여야 하나 | 뜻이 분명하면 생략 |
| 4 | `kind` 와 `type` 을 모두 `TYPE` 으로 합쳐도 되나 | 합침(한 표 안에서 겹치는 칸은 없다) |
| 5 | 일시(TIMESTAMP)와 날짜를 모두 `_DT` 로 써도 되나(`_DTM` 을 따로 쓰는 곳도 있다) | 모두 `_DT` |
| 6 | 낱말 하나짜리 칸(`name` → `NM`, `status` → `STAT`, `content` → `CONT`)을 그대로 둘까, 앞에 주제를 붙일까(`APLCNT_NM`) | 그대로 |
| 7 | 제약 · 인덱스 이름을 2.5절처럼 번호로 붙여도 되나 | 번호 |
| 8 | 뜻을 모르는 칸 `rw`, `season_id` 는 이름을 바꾸기 전에 지울까 | 지웠다(저장만 하고 읽는 곳이 없었다) |

함께 정한 것: 유니크(UK)를 쓰지 않는다. 설계의 기본값(DEFAULT)은 DB 에도 건다. 날짜 칸의 형은 그대로 둔다. `recruiter_code` 는 값이 사번이라 `RECRTR_EMP_NO` 로(2026-12-19 계정 칸을 사용자 ID 로 모으며 `RECRTR_ID` 로 바꿈), 리포트 설정의 포함 여부 넷은 여부 칸이라 `…_INCL_YN` 으로 한다.

## 5. 적용해서 바뀐 것

- **바뀌는 곳:** 엔티티의 표 · 칸 이름(51개 클래스), 조회 SQL(MyBatis XML 8개), 설계 SQL 7개, 생성물(`schema.sql` · `design-constraints.sql` · DB 명세서), 다시 만들기 스크립트, 이름을 다루는 도구와 테스트, 문서.
- **바뀌지 않는 곳:** Java 필드 이름(`nextAttemptAt`), API 응답의 필드 이름, 화면, Agent. DB 이름만 바꾼다.
- **DB:** 사내 DB 는 통째로 다시 만든다(데이터가 모두 지워진다). 옛 이름의 표는 지우는 목록에 남긴다.
- **조회 SQL:** 전에는 칸 이름이 필드 이름과 같아 자동으로 맞았다. 이름이 달라져 SELECT 의 칸마다 별칭을 적었다(`a.APLCNT_NO AS applicant_number`). 새 조회도 그렇게 쓴다(skill `add-query-mapper`).
- **이름이 대문자 그대로 나온다:** `common/TablePrefixNamingStrategy` 가 엔티티에 적은 이름의 대소문자를 바꾸지 않는다(Spring Boot 기본은 소문자로 바꾼다). `schema.sql` 에 규칙의 이름이 그대로 보인다.
- **기본 키에 이름이 붙는다:** `schema.sql` 이 `constraint PK_표 primary key (…)` 로 적는다(전에는 이름이 없어 Oracle 이 `SYS_C…` 로 지었다).
- **바꾼 방법:** 이 문서의 표 → `python db/naming/build_names.py` → `db/naming/abbreviations.tsv` · `names.tsv` → `python db/naming/apply_names.py`(한 번 돌렸다. 이미 새 이름이면 아무것도 하지 않는다).

## 6. LLM 과 함께 일할 때

약어는 LLM 이 뜻을 추측하거나 같은 낱말을 다르게 줄일 위험이 있다. 그래서 아래를 함께 두었다.

| 장치 | 역할 |
|---|---|
| 약어 사전 파일 `db/naming/abbreviations.tsv` | 낱말 → 약어. 이 문서 3장에서 `build_names.py` 가 뽑는다(정본은 이 문서). 새 이름은 여기서만 찾는다 |
| 이름 목록 `db/naming/names.tsv` | 옛 이름 → 새 이름(표 55개, 칸 332가지). 부록 A · B 에서 뽑는다. 새 표 · 칸은 부록에 먼저 올린다 |
| 자동 검사 | `OracleSchemaTest`: 사전에 없는 낱말, 부록에 없는 이름, 소문자, 길이(표 26 · 칸 30), `ITV_` 없는 표, 모양이 다른 인덱스 · 시퀀스 이름, 유니크가 있으면 빌드가 실패한다. `PersonalColumnTest`: 개인정보 칸에 `_ENC` · `_HASH` 가 없으면 실패한다(2.6절). `TablePrefixTest`: 매퍼 XML 의 표 이름이 `schema.sql` 에 있는지 본다 |
| 작업 지침 | `AGENTS.md` 2장과 엔티티 추가 절차(skill `add-entity-and-migration`)에 "이름을 지어내지 않는다. 사전을 먼저 본다"를 적었다 |
| 칸 설명 | 모든 칸의 한글 설명(COMMENT)과 DB 명세서는 그대로 둔다. 약어 옆에 뜻이 늘 있다 |
| Java 이름 | 엔티티의 필드 이름은 풀어 쓴 영어로 둔다. LLM 이 주로 읽는 코드는 지금과 같다 |

## 부록 A. 표 이름 (55개)

| 영역 | 지금 | 바꾼 이름 | 내용 |
|---|---|---|---|
| 공통 | `agent` | `ITV_AGENT_MST` | 에이전트 |
| 공통 | `persona` | `ITV_PERSONA_MST` | 페르소나 |
| 공통 | `permission` | `ITV_PERM_MST` | 권한 |
| 공통 | `permission_assignment` | `ITV_PERM_ASGN` | 권한 연결 |
| 공통 | `question_type` | `ITV_QST_TYPE` | 질문 유형 |
| 공통 | `question_generation_setting` | `ITV_QST_GEN_SET` | 질문 준비 설정 |
| 공통 | `follow_up_setting` | `ITV_FLW_SET` | 꼬리 질문 추천 설정 |
| 공통 | `report_setting` | `ITV_RPT_SET` | 리포트 작성 설정 |
| 공통 | `report_item` | `ITV_RPT_ITM` | 리포트 항목 |
| 공통 | `prompt` | `ITV_PROMPT_MST` | 프롬프트 |
| 공통 | `generation_request` | `ITV_GEN_REQ` | 생성 요청 |
| 신입 | `new_grad_recruitment` | `ITV_NEW_RECRT_MST` | 채용 시즌 |
| 신입 | `new_grad_applicant` | `ITV_NEW_APLCNT_MST` | 신입 지원자 |
| 신입 | `new_grad_applicant_basic` | `ITV_NEW_APLCNT_INFO` | 신입 기본사항 |
| 신입 | `new_grad_applicant_education` | `ITV_NEW_APLCNT_EDU` | 신입 학력사항 |
| 신입 | `new_grad_applicant_course` | `ITV_NEW_APLCNT_CRS` | 신입 입력과목 |
| 신입 | `new_grad_applicant_certificate` | `ITV_NEW_APLCNT_CERT` | 신입 어학및자격사항 |
| 신입 | `new_grad_applicant_award` | `ITV_NEW_APLCNT_AWD` | 신입 수상경력 |
| 신입 | `new_grad_applicant_activity` | `ITV_NEW_APLCNT_ACT` | 신입 대내외활동 |
| 신입 | `new_grad_applicant_career` | `ITV_NEW_APLCNT_CARR` | 신입 경력사항 |
| 신입 | `new_grad_applicant_essay` | `ITV_NEW_APLCNT_ESSAY` | 신입 에세이 |
| 신입 | `new_grad_applicant_schedule` | `ITV_NEW_APLCNT_SCHD` | 신입 지원자 일정 |
| 신입 | `new_grad_interviewer_group` | `ITV_NEW_INTVR_GRP` | 평가위원조 |
| 신입 | `new_grad_interviewer_schedule` | `ITV_NEW_INTVR_SCHD` | 신입 면접위원 일정 |
| 신입 | `new_grad_pre_interview_report` | `ITV_NEW_PRE_RPT` | 신입 사전 리포트 |
| 신입 | `new_grad_interview_kind_report` | `ITV_NEW_TYPE_RPT` | 신입 면접 종류별 리포트 |
| 신입 | `new_grad_question_set` | `ITV_NEW_QST_MST` | 신입 질문 묶음 |
| 신입 | `new_grad_question` | `ITV_NEW_QST_DTL` | 신입 면접 질문 |
| 신입 | `new_grad_question_asked_mark` | `ITV_NEW_QST_ASK` | 신입 물었음 표시 |
| 신입 | `new_grad_job_description` | `ITV_NEW_JD_MST` | 신입 JD |
| 경력 | `experienced_applicant` | `ITV_EXP_APLCNT_MST` | 경력 지원자 |
| 경력 | `experienced_applicant_education` | `ITV_EXP_APLCNT_EDU` | 경력 학력 |
| 경력 | `experienced_applicant_work_career` | `ITV_EXP_APLCNT_WORK_CARR` | 경력 근무경력 |
| 경력 | `experienced_applicant_research_career` | `ITV_EXP_APLCNT_RSCH_CARR` | 경력 연구경력 |
| 경력 | `experienced_applicant_language_certificate` | `ITV_EXP_APLCNT_LANG_CERT` | 경력 어학자격 |
| 경력 | `experienced_applicant_activity` | `ITV_EXP_APLCNT_ACT` | 경력 면담지원활동 |
| 경력 | `experienced_applicant_motivation` | `ITV_EXP_APLCNT_MOTV` | 경력 지원동기 |
| 경력 | `experienced_applicant_attachment` | `ITV_EXP_APLCNT_ATCH` | 경력 첨부파일 |
| 경력 | `experienced_applicant_import` | `ITV_EXP_APLCNT_IMP` | 경력 불러오기 기록 |
| 경력 | `experienced_applicant_import_result` | `ITV_EXP_APLCNT_IMP_RSLT` | 경력 불러오기 결과 |
| 경력 | `experienced_interview_schedule` | `ITV_EXP_INTV_SCHD` | 경력 면접 일정 |
| 경력 | `experienced_interview_schedule_interviewer` | `ITV_EXP_INTV_SCHD_INTVR` | 경력 면접 일정 면접위원 |
| 경력 | `experienced_interview_session` | `ITV_EXP_INTV_SESS` | 경력 면접 방 |
| 경력 | `experienced_interview_utterance` | `ITV_EXP_INTV_UTTR` | 경력 받아 적은 말 |
| 경력 | `experienced_interview_report` | `ITV_EXP_INTV_RPT` | 경력 AI 리포트 |
| 경력 | `experienced_pre_interview_report` | `ITV_EXP_PRE_RPT` | 경력 사전 리포트 |
| 경력 | `experienced_pre_interview_report_attachment` | `ITV_EXP_PRE_RPT_ATCH` | 경력 사전 리포트 첨부파일 |
| 경력 | `experienced_interview_kind_report` | `ITV_EXP_TYPE_RPT` | 경력 면접 종류별 리포트 |
| 경력 | `experienced_question_set` | `ITV_EXP_QST_MST` | 경력 질문 묶음 |
| 경력 | `experienced_question` | `ITV_EXP_QST_DTL` | 경력 면접 질문 |
| 경력 | `experienced_question_asked_mark` | `ITV_EXP_QST_ASK` | 경력 물었음 표시 |
| 경력 | `experienced_follow_up_recommendation` | `ITV_EXP_FLW_RCMD` | 경력 꼬리 질문 추천 |
| 경력 | `experienced_follow_up_adoption` | `ITV_EXP_FLW_ADPT` | 경력 꼬리 질문 채택 |
| 경력 | `experienced_mail_delivery` | `ITV_EXP_MAIL_SEND` | 경력 메일 발송 |
| 경력 | `experienced_job_description` | `ITV_EXP_JD_MST` | 경력 JD |

## 부록 B. 칸 이름 (332가지)

같은 이름의 칸은 어느 표에서나 같은 새 이름을 쓴다. 한글 이름은 설계의 칸 설명에서 가져왔고, 설명이 길면 약어 사전의 한글 뜻을 이어 적었다. 자세한 뜻은 DB 명세서에 있다.

| 지금 | 바꾼 이름 | 한글 이름 | 쓰는 표 수 |
|---|---|---|---|
| `academic_note` | `ACAD_NOTE` | 학업과정중특기사항 | 2 |
| `acquired_at` | `ACQ_DT` | 취득일자 | 1 |
| `activity_detail` | `ACT_DTL` | 활동내용 | 2 |
| `activity_name` | `ACT_NM` | 활동명 | 2 |
| `activity_type` | `ACT_TYPE` | 활동구분 | 2 |
| `admission_at` | `ADMS_DT` | 입학일 | 1 |
| `admission_year_month` | `ADMS_YYYYMM` | 입학 연월 | 2 |
| `adoption_method` | `ADPT_MTHD` | 채택 방식 | 1 |
| `advisor` | `ADVSR` | 지도교수 | 3 |
| `advisor_encrypted` | `ADVSR_ENC` | 지도교수 암호문 | 3 |
| `advisor_hash` | `ADVSR_HASH` | 지도교수 해시 | 3 |
| `agent_id` | `AGENT_ID` | 에이전트 ID | 11 |
| `agent_recommendation_key` | `AGENT_RCMD_KEY` | 에이전트 추천 번호 | 1 |
| `ai_model_name` | `AI_MODEL_NM` | AI 모델명 | 8 |
| `applicant_name` | `APLCNT_NM` | 지원자 이름 | 1 |
| `applicant_name_encrypted` | `APLCNT_NM_ENC` | 지원자 이름 암호문 | 1 |
| `applicant_name_hash` | `APLCNT_NM_HASH` | 지원자 이름 해시 | 1 |
| `applicant_number` | `APLCNT_NO` | 지원자 번호(접수번호) | 27 |
| `applicant_type` | `APLCNT_TYPE` | 지원자 유형 | 5 |
| `apply_department_code` | `APLY_DEPT_CD` | 지원부서코드 | 1 |
| `apply_department_name` | `APLY_DEPT_NM` | 지원부서명 | 1 |
| `apply_division` | `APLY_DIV` | 지원부문 | 2 |
| `apply_division_1` | `APLY_DIV_1` | 지원부문_1 | 1 |
| `apply_education` | `APLY_EDU` | 지원학력 | 1 |
| `asked_at_sequence_number` | `ASK_SEQ` | 물은 때의 발화 순번 | 1 |
| `asked_mark_id` | `ASK_MARK_ID` | 물었음 표시 ID | 1 |
| `attachment_id` | `ATCH_ID` | 첨부파일 ID | 2 |
| `attempt_count` | `ATMPT_CNT` | 시도 횟수 | 9 |
| `award_detail` | `AWD_DTL` | 수상상세설명 | 1 |
| `award_name` | `AWD_NM` | 수상명 | 1 |
| `award_organization` | `AWD_ORG` | 수상단체 | 1 |
| `award_type` | `AWD_TYPE` | 수상 구분 | 1 |
| `award_year_month` | `AWD_YYYYMM` | 수상 연월 | 1 |
| `badge_tone` | `BADGE_TONE` | 이름 배지의 색 | 1 |
| `banned_question` | `BAN_QST` | 공통 금지 질문 | 3 |
| `base_question_set_id` | `BASE_QST_SET_ID` | 기준 질문 묶음 ID | 2 |
| `career_detail` | `CARR_DTL` | 경력상세설명 | 1 |
| `career_summary` | `CARR_SUMM` | 경력 요약 | 2 |
| `category` | `CTGR` | 분류 | 3 |
| `category_code` | `CTGR_CD` | 분류 코드 | 1 |
| `certificate_grade` | `CERT_GRD` | 자격등급 | 1 |
| `certificate_name` | `CERT_NM` | 자격명 | 2 |
| `certificate_number` | `CERT_NO` | 취득번호 | 1 |
| `check_points` | `CHK_PNT` | 핵심 검증사항 | 2 |
| `college_name` | `COLG_NM` | 단과대학 | 2 |
| `company_name` | `CMPNY_NM` | 기업명 | 3 |
| `content` | `CONT` | 내용 | 4 |
| `copied_from_question_id` | `COPY_FROM_QST_ID` | 복사 출처 질문 ID | 2 |
| `course_name` | `CRS_NM` | 전공과목명 | 1 |
| `course_type` | `CRS_TYPE` | 과목 구분 | 1 |
| `course_year` | `CRS_YYYY` | 수강년도 | 1 |
| `created_at` | `REG_DT` | 등록일 | 52 |
| `created_by` | `REG_ID` | 등록자 ID | 52 |
| `creation_cause` | `CRT_CAUSE` | 생성 원인 | 6 |
| `credit` | `CRDT` | 취득학점 | 1 |
| `data_base_at` | `DATA_BASE_DT` | 데이터기준일 | 1 |
| `default_question_id` | `DFLT_QST_ID` | 기본 질문 ID | 2 |
| `default_question_set_id` | `DFLT_QST_SET_ID` | 기본 질문 묶음 ID | 2 |
| `delivery_status` | `SEND_STAT` | 발송 상태 | 1 |
| `department` | `DEPT` | 부서명 | 1 |
| `department_code` | `DEPT_CD` | 부서 코드 | 3 |
| `description` | `DSCR` | 설명 | 4 |
| `desired_job_1` | `DSRD_JOB_1` | 희망직군1 | 1 |
| `desired_job_2` | `DSRD_JOB_2` | 희망직군2 | 1 |
| `desired_job_3` | `DSRD_JOB_3` | 희망직군3 | 1 |
| `desired_region_1` | `DSRD_RGN_1` | 희망지역1 | 1 |
| `desired_region_2` | `DSRD_RGN_2` | 희망지역2 | 1 |
| `desired_region_3` | `DSRD_RGN_3` | 희망지역3 | 1 |
| `document_type` | `DOC_TYPE` | 문서유형 | 1 |
| `education_level` | `EDU_LVL` | 학력 구분 | 2 |
| `end_at` | `END_DT` | 종료일 | 4 |
| `end_offset_milliseconds` | `END_OFST_MS` | 종료 위치(밀리초) | 1 |
| `end_year_month` | `END_YYYYMM` | 종료 연월 | 1 |
| `ended_at` | `END_DT` | 종료 일시 | 2 |
| `ended_by` | `END_ID` | 종료한 사람 ID | 1 |
| `essay_1` | `ESSAY_1` | 에세이1 | 1 |
| `essay_2` | `ESSAY_2` | 에세이2 | 1 |
| `essay_3` | `ESSAY_3` | 에세이3 | 1 |
| `essay_4` | `ESSAY_4` | 에세이4 | 1 |
| `essay_topic_1` | `ESSAY_TOPIC_1` | 에세이주제1 | 1 |
| `essay_topic_2` | `ESSAY_TOPIC_2` | 에세이주제2 | 1 |
| `essay_topic_3` | `ESSAY_TOPIC_3` | 에세이주제3 | 1 |
| `essay_topic_4` | `ESSAY_TOPIC_4` | 에세이주제4 | 1 |
| `evaluation_guide` | `EVAL_GUIDE` | 평가 가이드 | 2 |
| `existing_applicant_count` | `EXIST_APLCNT_CNT` | 기존 지원자 수 | 1 |
| `expected_answer_types` | `EXPT_ANS_TYPE` | 예상 답변 유형 | 2 |
| `expected_follow_up_count` | `EXPT_FLW_CNT` | 예상 꼬리질문 수 | 1 |
| `extracted_at` | `EXTR_DT` | 추출 일시 | 1 |
| `extracted_text` | `EXTR_TXT` | 추출한 글 | 1 |
| `extracted_text_round` | `EXTR_TXT_RND` | 추출한 글의 회차 | 1 |
| `extraction_method` | `EXTR_MTHD` | 추출 방식 | 1 |
| `extraction_round` | `EXTR_RND` | 추출 회차 | 1 |
| `extraction_status` | `EXTR_STAT` | 추출 상태 | 1 |
| `failure_reason` | `FAIL_RSN` | 실패 사유 | 11 |
| `fallback_question` | `FLBK_QST` | 대체 질문 | 1 |
| `file_applicant_name` | `FILE_APLCNT_NM` | 파일에 적힌 이름 | 1 |
| `file_applicant_name_encrypted` | `FILE_APLCNT_NM_ENC` | 파일에 적힌 이름 암호문 | 1 |
| `file_applicant_name_hash` | `FILE_APLCNT_NM_HASH` | 파일에 적힌 이름 해시 | 1 |
| `file_kind` | `FILE_TYPE` | 파일 종류 | 1 |
| `file_name` | `FILE_NM` | 파일명 | 2 |
| `file_size` | `FILE_SIZE` | 파일크기 | 1 |
| `final_education` | `FINAL_EDU` | 최종학력 | 1 |
| `finished_at` | `FIN_DT` | 완료 일시 | 1 |
| `first_question_score` | `FIRST_QST_SCORE` | 첫 질문 점수 | 2 |
| `follow_up_guide` | `FLW_GUIDE` | 꼬리 질문 가이드 | 1 |
| `generated_at` | `GEN_DT` | 생성 일시 | 7 |
| `generation_criteria` | `GEN_CRIT` | 질문 생성 기준 | 1 |
| `generation_guide` | `GEN_GUIDE` | 생성 가이드 | 1 |
| `generation_request_id` | `GEN_REQ_ID` | 생성 요청 ID | 1 |
| `generation_result` | `GEN_RSLT` | 생성 결과 | 2 |
| `generation_status` | `GEN_STAT` | 생성 상태 | 4 |
| `grade` | `GRD` | 취득학점_1(파일의 열 이름) | 1 |
| `grade_point_converted` | `GPA_CONV` | 환산학점 | 2 |
| `grade_point_earned` | `GPA_EARN` | 취득학점 | 2 |
| `grade_point_maximum` | `GPA_MAX` | 만점학점 | 2 |
| `grade_score` | `GRD_SCORE` | 등급점수 | 1 |
| `grade_year` | `SCHL_GRD` | 학년 | 1 |
| `graduate_detail_major` | `GRAD_DTL_MAJOR` | 석사이상세부전공 | 2 |
| `graduate_thesis_title` | `GRAD_THESIS_TITLE` | 석사이상논문명 | 2 |
| `graduation_at` | `GRDT_DT` | 졸업일 | 1 |
| `graduation_status` | `GRDT_STAT` | 졸업여부 | 3 |
| `graduation_year_month` | `GRDT_YYYYMM` | 졸업 연월 | 2 |
| `grant_source` | `GRANT_SRC` | 부여 근거 | 1 |
| `group_code` | `GRP_CD` | 평가위원조 코드 | 3 |
| `group_name` | `GRP_NM` | 조 이름 | 1 |
| `guard_rule` | `GUARD_RULE` | 지침 | 1 |
| `hobby_and_skill` | `HOBBY_SKILL` | 취미 · 특기 | 1 |
| `import_id` | `IMP_ID` | 가져오기 ID | 2 |
| `import_status` | `IMP_STAT` | 가져오기 상태 | 1 |
| `import_type` | `IMP_TYPE` | 가져오기 종류 | 1 |
| `include_good` | `GOOD_INCL_YN` | 우수 포함 | 1 |
| `include_quote` | `QUOTE_INCL_YN` | 인용 포함 | 1 |
| `include_unknown` | `UNKN_INCL_YN` | 미확인 포함 | 1 |
| `include_weak` | `WEAK_INCL_YN` | 미흡 포함 | 1 |
| `interview_at` | `INTV_DT` | 면접일 | 1 |
| `interview_end_date` | `INTV_END_DT` | 면접 종료일 | 1 |
| `interview_id` | `INTV_ID` | 면접 ID | 5 |
| `interview_kind_code` | `INTV_TYPE_CD` | 면접 종류 코드 | 6 |
| `interview_kind_name` | `INTV_TYPE_NM` | 면접 종류 이름 | 1 |
| `interview_order` | `INTV_SEQ` | 조 안의 순번 | 1 |
| `interview_session_id` | `INTV_SESS_ID` | 면접 진행 ID | 3 |
| `interview_start_date` | `INTV_STRT_DT` | 면접 시작일 | 1 |
| `interview_style` | `INTV_STYLE` | 면접 스타일 | 1 |
| `is_ai_enabled` | `AI_USE_YN` | AI 사용 여부 | 1 |
| `is_apply_education` | `APLY_EDU_YN` | 지원 학력 여부 | 1 |
| `is_attended` | `ATND_YN` | 참석 여부 | 2 |
| `is_current` | `CUR_YN` | 현재 여부 | 6 |
| `is_deleted` | `DEL_YN` | 삭제 여부 | 52 |
| `is_employed` | `EMPL_YN` | 재직 여부 | 2 |
| `is_enabled` | `USE_YN` | 사용 여부 | 4 |
| `is_fallback` | `FLBK_YN` | 대체 질문 여부 | 2 |
| `is_fill_only` | `FILL_ONLY_YN` | 채움 전용 여부 | 1 |
| `is_final_education` | `FINAL_EDU_YN` | 최종 학력 여부 | 1 |
| `is_integrated_phd` | `INTG_PHD_YN` | 통합 박사 여부 | 1 |
| `is_intern` | `INTERN_YN` | 인턴 여부 | 1 |
| `is_main_career` | `MAIN_CARR_YN` | 주 경력 여부 | 1 |
| `item_name` | `ITM_NM` | 리포트 항목 이름 | 2 |
| `job_category` | `JOB_CTGR` | 지원직군 | 2 |
| `job_duty` | `JOB_DUTY` | 직무 | 2 |
| `job_group` | `JOB_GRP` | 그룹직군 | 1 |
| `job_group_1` | `JOB_GRP_1` | 그룹직군_1 | 1 |
| `job_posting_number` | `JOB_POST_NO` | 지원공고번호 | 1 |
| `job_title` | `JOB_TITLE` | 직책 | 1 |
| `join_at` | `ENTR_DT` | 입사일 | 1 |
| `join_year_month` | `ENTR_YYYYMM` | 입사 연월 | 1 |
| `kind_report_id` | `TYPE_RPT_ID` | 종류별 리포트 ID | 4 |
| `lab_name` | `LAB_NM` | 연구실 | 1 |
| `language` | `LANG` | 언어 | 1 |
| `last_attempted_at` | `LAST_ATMPT_DT` | 마지막 시도 일시 | 10 |
| `last_attended_at` | `LAST_ATND_DT` | 마지막 참석 일시 | 2 |
| `leave_at` | `RETR_DT` | 퇴사일 | 1 |
| `leave_year_month` | `RETR_YYYYMM` | 퇴사 연월 | 1 |
| `liberal_credit` | `LBRL_CRDT` | 교양기타이수학점 | 1 |
| `liberal_grade_point_average` | `LBRL_GPA_AVG` | 교양기타평균평점 | 1 |
| `liberal_grade_point_converted` | `LBRL_GPA_CONV` | 교양기타환산학점 | 1 |
| `liberal_grade_point_maximum` | `LBRL_GPA_MAX` | 교양기타만점 | 1 |
| `location` | `LOC` | 소재지 | 1 |
| `main_activities` | `MAIN_ACT` | 주요활동사항 | 1 |
| `main_interviewer_id` | `MAIN_INTVR_ID` | 주 면접위원 ID | 1 |
| `major_credit` | `MAJOR_CRDT` | 전공이수학점 | 1 |
| `major_field` | `MAJOR_FIELD` | 전공계열 | 4 |
| `major_grade_point_average` | `MAJOR_GPA_AVG` | 전공평균평점 | 1 |
| `major_grade_point_converted` | `MAJOR_GPA_CONV` | 전공환산학점 | 1 |
| `major_grade_point_maximum` | `MAJOR_GPA_MAX` | 전공만점 | 1 |
| `major_name` | `MAJOR_NM` | 전공 | 4 |
| `match_status` | `MATCH_STAT` | 매칭 상태 | 1 |
| `max_question_count` | `MAX_QST_CNT` | 최대 질문 수 | 1 |
| `maximum_score` | `MAX_SCORE` | 자격만점 | 1 |
| `military_branch` | `MIL_BRANCH` | 군별 | 1 |
| `military_discharge_rank` | `MIL_DSCHG_RANK` | 전역계급 | 1 |
| `military_discharge_type` | `MIL_DSCHG_TYPE` | 전역구분 | 1 |
| `military_discharged_at` | `MIL_DSCHG_DT` | 전역일 | 1 |
| `military_enlisted_at` | `MIL_ENLST_DT` | 입대일 | 1 |
| `military_exemption_reason` | `MIL_EXMP_RSN` | 면제세부사유 | 1 |
| `military_exemption_type` | `MIL_EXMP_TYPE` | 비대상면제구분 | 1 |
| `military_period` | `MIL_PERIOD` | 병역기간 | 1 |
| `military_service_status` | `MIL_SVC_STAT` | 병역구분 | 2 |
| `name` | `NM` | 이름 | 2 |
| `name_encrypted` | `NM_ENC` | 이름 암호문 | 2 |
| `name_hash` | `NM_HASH` | 이름 해시 | 2 |
| `needs_regeneration` | `REGEN_NEED_YN` | 재생성 필요 여부 | 3 |
| `new_applicant_count` | `NEW_APLCNT_CNT` | 신규 지원자 수 | 1 |
| `new_attachment_count` | `NEW_ATCH_CNT` | 신규 첨부 수 | 1 |
| `next_attempt_at` | `NEXT_ATMPT_DT` | 다음 시도 일시 | 8 |
| `origin_kind` | `ORGN_TYPE` | 출처 종류 | 1 |
| `parent_question_id` | `PRNT_QST_ID` | 상위 질문 ID | 2 |
| `pass_status` | `PASS_STAT` | 합불상태 | 1 |
| `permission_assignment_id` | `PERM_ASGN_ID` | 권한 연결 ID | 1 |
| `permission_code` | `PERM_CD` | 권한 코드 | 2 |
| `permission_name` | `PERM_NM` | 권한명 | 1 |
| `persona_id` | `PERSONA_ID` | 페르소나 ID | 3 |
| `persona_name` | `PERSONA_NM` | 페르소나 이름 | 1 |
| `place_name` | `PLACE_NM` | 장소명 | 1 |
| `position` | `POS` | 직위 | 1 |
| `pre_interview_report_id` | `PRE_RPT_ID` | 사전 리포트 ID | 7 |
| `prepared_question_id` | `PREP_QST_ID` | 준비 질문 ID | 1 |
| `priority` | `PRIO` | 우선순위 | 1 |
| `priority_rank` | `PRIO_RANK` | 순위 | 1 |
| `progress_stage` | `PROG_STAGE` | 진행단계 | 1 |
| `prompt_version` | `PROMPT_VER` | 프롬프트 버전 | 8 |
| `purpose` | `PURP` | 확인 목적 | 1 |
| `question_examples` | `QST_EXMPL` | 질문 예시 | 1 |
| `question_id` | `QST_ID` | 질문 ID | 6 |
| `question_length` | `QST_LEN` | 질문 길이 | 1 |
| `question_set_id` | `QST_SET_ID` | 질문 묶음 ID | 4 |
| `question_text` | `QST_TXT` | 질문 내용 | 2 |
| `question_type_id` | `QST_TYPE_ID` | 질문 유형 ID | 3 |
| `question_type_name` | `QST_TYPE_NM` | 질문 유형 이름 | 3 |
| `question_type_priority` | `QST_TYPE_PRIO` | 질문 유형 우선순위 | 2 |
| `rationale` | `RATNL` | 추천 · 선정 근거 | 2 |
| `raw_text` | `RAW_TXT` | 원본 글 | 1 |
| `received_applicant_count` | `RCV_APLCNT_CNT` | 받은 지원자 수 | 1 |
| `received_schedule_count` | `RCV_SCHD_CNT` | 받은 일정 수 | 1 |
| `recipient_email` | `RCPT_EMAIL` | 수신자 이메일 | 1 |
| `recipient_email_encrypted` | `RCPT_EMAIL_ENC` | 수신자 이메일 암호문 | 1 |
| `recipient_email_hash` | `RCPT_EMAIL_HASH` | 수신자 이메일 해시 | 1 |
| `recommendation_count` | `RCMD_CNT` | 추천 횟수 | 1 |
| `recommendation_id` | `RCMD_ID` | 추천 ID | 3 |
| `recommendation_text` | `RCMD_TXT` | 추천 질문 내용 | 1 |
| `recruiter_id` | `RECRTR_ID` | 채용담당자 ID | 1 |
| `recruitment_category` | `RECRT_CTGR` | 채용구분 | 1 |
| `recruitment_id` | `RECRT_ID` | 채용 시즌 ID | 17 |
| `recruitment_name` | `RECRT_NM` | 채용 시즌 이름 | 1 |
| `recruitment_round` | `RECRT_RND` | 채용차수 | 1 |
| `recruitment_year` | `RECRT_YYYY` | 채용년도 | 1 |
| `refined_text` | `RFN_TXT` | 다듬은 글 | 1 |
| `regeneration_scope` | `REGEN_SCOPE` | 재생성 범위 | 2 |
| `remark` | `RMK` | 비고 | 1 |
| `report_item_id` | `RPT_ITM_ID` | 리포트 항목 ID | 1 |
| `report_status` | `RPT_STAT` | 리포트 상태 | 1 |
| `request_cause` | `REQ_CAUSE` | 요청 원인 | 1 |
| `request_group_id` | `REQ_GRP_ID` | 요청 그룹 ID | 1 |
| `request_status` | `REQ_STAT` | 요청 상태 | 1 |
| `request_type` | `REQ_TYPE` | 요청 구분 | 1 |
| `required_language` | `REQD_LANG` | 필수어학 | 1 |
| `required_language_certificate_number` | `REQD_LANG_CERT_NO` | 필수어학 자격번호 | 1 |
| `required_language_grade` | `REQD_LANG_GRD` | 필수어학 등급 | 1 |
| `required_language_test_at` | `REQD_LANG_TEST_DT` | 필수어학 응시일자 | 1 |
| `required_language_test_location` | `REQD_LANG_TEST_LOC` | 필수어학 응시장소 | 1 |
| `research_detail` | `RSCH_DTL` | 연구내용 | 1 |
| `research_organization` | `RSCH_ORG` | 연구기관 | 1 |
| `research_title` | `RSCH_TITLE` | 연구제목 | 1 |
| `respected_person` | `RSPCT_PERSON` | 존경인물 | 1 |
| `respected_reason` | `RSPCT_RSN` | 존경이유 | 1 |
| `responsibilities` | `RESP` | 담당업무 | 1 |
| `result_code` | `RSLT_CD` | 결과 코드 | 1 |
| `schedule_alert_count` | `SCHD_ALERT_CNT` | 일정 알림 수 | 1 |
| `schedule_number` | `SCHD_NO` | 일정 번호 | 1 |
| `school_code` | `SCHL_CD` | 학교코드 | 1 |
| `school_location` | `SCHL_LOC` | 학교 소재지 | 1 |
| `school_name` | `SCHL_NM` | 학교명 | 4 |
| `score` | `SCORE` | 점수 | 1 |
| `semester` | `SEM` | 학기 | 1 |
| `sent_at` | `SEND_DT` | 발송 일시 | 1 |
| `sequence_number` | `SEQ` | 순번 | 16 |
| `session_status` | `SESS_STAT` | 진행 상태 | 1 |
| `skip_reason` | `SKIP_RSN` | 건너뜀 사유 | 1 |
| `sort_order` | `SORT_SEQ` | 정렬 순번 | 3 |
| `source_file_key` | `SRC_FILE_KEY` | 원본 파일 키 | 1 |
| `source_updated_at` | `SRC_UPD_DT` | 원본 기준일 | 1 |
| `sourcing_channel` | `SRCNG_CHNL` | 발굴경로 | 1 |
| `speaker` | `SPKR` | 화자 | 1 |
| `speaker_method` | `SPKR_MTHD` | 화자 방식 | 1 |
| `speech_recognition_model_name` | `STT_MODEL_NM` | 음성 인식 모델명 | 1 |
| `start_at` | `STRT_DT` | 시작일 | 5 |
| `start_offset_milliseconds` | `STRT_OFST_MS` | 시작 위치(밀리초) | 1 |
| `start_year_month` | `STRT_YYYYMM` | 시작 연월 | 1 |
| `started_at` | `STRT_DT` | 시작 일시 | 1 |
| `started_by` | `STRT_ID` | 시작한 사람 ID | 1 |
| `status` | `STAT` | 상태 | 1 |
| `storage_path` | `STRG_PATH` | 저장 경로 | 1 |
| `summary_items` | `SUMM_ITM` | 요약 항목 | 2 |
| `target_id` | `TRGT_ID` | 대상 ID | 1 |
| `target_kind` | `TRGT_TYPE` | 대상 종류 | 1 |
| `target_question_count` | `TRGT_QST_CNT` | 목표 질문 수 | 2 |
| `target_rule` | `TRGT_RULE` | 대상 조건 | 1 |
| `test_location` | `TEST_LOC` | 응시장소 | 1 |
| `test_type` | `TEST_TYPE` | 검사유형 | 1 |
| `time_slot` | `TIME_SLOT` | 시간 구간 | 1 |
| `total_credit` | `TOT_CRDT` | 전체이수학점 | 1 |
| `total_grade_point_average` | `TOT_GPA_AVG` | 전체평균평점 | 1 |
| `total_grade_point_converted` | `TOT_GPA_CONV` | 전체환산학점 | 1 |
| `total_grade_point_maximum` | `TOT_GPA_MAX` | 전체만점 | 1 |
| `track` | `TRACK` | 트랙 | 2 |
| `transcript_source` | `TRNSCR_SRC` | 전사 출처 | 1 |
| `unsure_action` | `UNSURE_ACTN` | 불확실 처리 | 1 |
| `untyped_applicant_count` | `NOTYPE_APLCNT_CNT` | 유형없음 지원자 수 | 1 |
| `updated_applicant_count` | `UPD_APLCNT_CNT` | 수정된 지원자 수 | 1 |
| `updated_at` | `UPD_DT` | 수정일 | 52 |
| `updated_by` | `UPD_ID` | 수정자 ID | 52 |
| `usage_status` | `USE_STAT` | 사용 상태 | 1 |
| `used_extraction_round` | `USED_EXTR_RND` | 사용한 추출 회차 | 1 |
| `user_id` | `USR_ID` | 사용자 ID(녹스아이디) | 7 |
| `utterance_id` | `UTTR_ID` | 발화 ID | 2 |
| `work_country` | `WORK_CNTRY` | 근무국가 | 1 |
| `writing_guide` | `WRT_GUIDE` | 리포트 작성 지침 | 1 |
| `jd_id` | `JD_ID` | JD ID | 2 |
| `job_number` | `JOB_NO` | JD 고유코드 | 1 |
| `department_name` | `DEPT_NM` | 부서명 | 1 |
| `large_job_code` | `LRG_JOB_CD` | 대직무 코드 | 2 |
| `large_job_name` | `LRG_JOB_NM` | 대직무명 | 1 |
| `middle_job_code` | `MID_JOB_CD` | 중직무 코드 | 2 |
| `middle_job_name` | `MID_JOB_NM` | 중직무명 | 1 |
| `small_job_code` | `SML_JOB_CD` | 소직무 코드 | 2 |
| `small_job_name` | `SML_JOB_NM` | 소직무명 | 1 |
| `responsibilities_text` | `RESP_TXT` | 담당업무 | 2 |
| `needed_competency_text` | `NEED_CMPTNC_TXT` | 필요역량 | 2 |
| `preferred_competency_text` | `PREF_CMPTNC_TXT` | 우대역량 | 2 |
| `job_description_text` | `JOB_DSCR_TXT` | 직무 소개 | 1 |
| `recommended_course_text` | `RCMD_CRS_TXT` | 추천 과목 | 1 |
| `prompt_id` | `PROMPT_ID` | 프롬프트 ID | 1 |
| `task_id` | `TASK_ID` | 작업 ID | 1 |
| `detail_type` | `DTL_TYPE` | 상세 구분 | 1 |
| `interview_type` | `INTV_TYPE` | 면접 종류 | 1 |
| `system_prompt` | `SYSTEM_PROMPT` | 시스템 프롬프트 | 1 |
| `user_prompt` | `USR_PROMPT` | 사용자 프롬프트 | 1 |
