# 경력 지원자 DB(새 구상)

> **지난 설계 기록(2026-12-15)**: 이 문서는 그때 정한 것과 이유의 기록이다. 그 뒤에 바뀐 것이 모두 반영돼 있지는 않다. 지금 DB 의 모양은 `docs/db-spec-oracle.md`(명세) · `docs/database.md`(결정) · `db/oracle/schema.sql` 을 본다.
>
> 작성: 2026-12-05 · 브랜치 `db-review-20261204` · 2026-12-05 사용자 "우리 채용담당자의 경력 지원자 관리의 디비를 한번 다시 검토해볼까?"
>
> 기준: 2026-12-05 사용자와 하나씩 정한 것(0절), 경력 파일 항목(`upload-items.md` "경력", 파일 8개 · 항목 64개), 목업 경력 화면(`frontend/src/features/experienced` — 지원자 · 면접 일정 · 리포트 탭, 모의 서버 `/experienced/…`). 참고: `../20261201/db-design.md` 3.36 ~ 3.47.
>
> 범위: 경력의 모든 표. 지원자 정보 · 첨부파일 · 불러오기 · 면접 일정(1 ~ 12), 면접 전 사전 리포트 · 질문(13 ~ 16), 면접 중 · 뒤 면접 방 · 받아 적은 말 · 꼬리 질문 · 메모 · 평가 · AI 리포트 · 메일(17 ~ 25).
>
> 표별 칸(3절)과 생성 스크립트(`experienced-db.sql`)는 `tools/db/build-experienced-20261204.js` 가 한 곳에서 만든다. 칸을 바꿀 때는 그 스크립트를 고치고 `node tools/db/build-experienced-20261204.js` 를 돌린다.
>
> **표시**: **(결정)** 사용자가 정한 것 · **(권장)** 확인받지 않은 내 권장 · **(임시)** 내가 임의로 정한 것.

## 0. 2026-12-05에 정한 것

| # | 무엇 | 정한 것 |
|---|---|---|
| 1 | 받는 방식 | API가 아니라 **채용 시스템 DB의 뷰(view)를 우리가 조회**한다. 정해 둔 시각에 도는 작업 또는 "불러오기" 버튼. 뷰의 구성은 경력 파일 8개와 비슷하다 **(결정)** |
| 2 | 첨부파일 | **목록은 뷰로, 원본 파일은 하나씩 API로** 받는다. 우리가 글자를 뽑는다(추출 · OCR, 11/27 결정 유지). 원본 파일 키 칸, 받기 전 · 받기 실패 상태 **(결정)**. 바뀐 파일을 뷰의 목록 값으로 찾던 것은 9번(새 지원자만 받음)으로 필요 없어졌다 |
| 3 | 지원동기 | 표를 새로 둔다. 문항마다 한 줄 **(결정)** |
| 4 | 지원부서 · 채용담당자 | DB로 받으므로 지원부서는 코드 · 이름 두 칸. 채용담당자는 사번(이름은 사용자 표에서 찾고, 없으면 `-`) **(결정)** |
| 5 | 어학자격 순번 | 뷰에 순번이 있다. 받은 순번을 쓴다 **(결정)** |
| 6 | 면접 일정 | 채용 면접 시스템의 뷰로, 같은 불러오기에서 받는다. `../20261201/` 의 두 표를 그대로 쓴다. 내부에서 보고 다시 고칠 수 있다 **(결정, 표는 임시)** |
| 7 | 유형 | 코드(`APPLICANT_TYPE` 경력 넷)로 관리하고, 불러올 때 서버가 학력 · 근무경력으로 정한다(2절 3번) **(결정)** |
| 8 | 다시 지원 | 같은 사람이 다시 지원해도 지원자ID가 새로 생긴다. 다른 지원자로 본다 **(결정)** |
| 9 | 이미 있는 지원자 | 불러올 때 우리 쪽 경력 기본사항과 견주어 **새 지원자만 받고**, 이미 있는 지원자는 건너뛴다. 새로 받았는지 건너뛰었는지 지원자별로 기록한다. 뷰에 고친 날짜 같은 값이 없을 수 있어서다 **(결정)** |
| 10 | 화면에서 숨기기 | 최종 면접이 끝나고 30일이 지나면 화면에서 보이지 않게 한다 **(결정)** |
| 11 | 사전 리포트 · 질문 표 | 신입과 같은 모양의 **경력 전용 표**로 따로 둔다 **(결정)** |
| 12 | 질문을 만드는 면접 종류 | 사전 리포트는 새 지원자의 첨부파일 처리가 끝나면 만들고, 질문 묶음은 **면접 일정이 맞춰진 면접 종류만** 만든다 **(결정)** |
| 13 | 다시 추출한 뒤 | 사전 리포트 · 기본 질문 묶음을 **자동으로 다시 만들어 덮어쓴다** **(결정)** |
| 14 | 면접 한 건 | 면접 일정 한 줄. 한 사람이 인성 · 직무를 보면 면접이 둘이다 **(결정)** |
| 14a | 면접 키 | 면접 키는 **우리가 만든다**(`interview_id`, `EIV` + 날짜 + 순번). 채용 면접 시스템의 면접ID(`schedule_number`)는 기록용으로 저장한다. 화면 · Agent도 이 키를 쓴다 **(결정)** |
| 15 | 면접 평가 | 적은 면접위원 본인만 본다. **관리자도 볼 수 없다** **(결정, "일단")** |
| 16 | 받아 적은 말 | **보관 기간을 두지 않고 남긴다**. 필요하면 나중에 지운다 **(결정)** |

## 1. 구성

표 **25개**. 경력에는 채용 시즌이 없고, 지원자ID 하나로 지원자를 구분한다(0절 8번). 아래 첫 표는 지원자 정보 · 불러오기 · 면접 일정(1 ~ 12)이고, 면접 전 · 중 · 뒤 표(13 ~ 25)는 그 아래 둘째 표다. 질문 유형 판단 결과 표는 2026-12-11 사용자 결정으로 뺐다(신입 `new-grad-generation-db.md` 1절과 같다).

| # | 표 | 원본 | 한 줄 | 키 |
|---|---|---|---|---|
| 1 | `experienced_applicant` | 기본사항 | 지원자 | `applicant_number`(지원자ID) |
| 2 | `experienced_applicant_education` | 학력 | 학력 하나 | (지원자ID, 순번) |
| 3 | `experienced_applicant_work_career` | 근무경력 | 근무경력 하나 | (지원자ID, 순번) |
| 4 | `experienced_applicant_research_career` | 연구경력 | 연구경력 하나 | (지원자ID, 순번) |
| 5 | `experienced_applicant_language_certificate` | 어학자격 | 어학 · 자격 하나 | (지원자ID, 순번) |
| 6 | `experienced_applicant_activity` | 면담지원활동 | 활동 하나 | (지원자ID, 순번) |
| 7 | `experienced_applicant_motivation` | 지원동기 | 문항 하나 | (지원자ID, 우리가 붙인 순번) |
| 8 | `experienced_applicant_attachment` | 관련문서 | 첨부파일 하나 | `attachment_id`(`EXA` + 날짜 + 순번) |
| 9 | `experienced_applicant_import` | - | 불러오기 한 번 | `import_id`(`EXI` + 날짜 + 순번) |
| 10 | `experienced_applicant_import_result` | - | 불러오기 × 지원자(새로 받음 · 건너뜀) | (불러오기 ID, 지원자ID) |
| 11 | `experienced_interview_schedule` | 면접 일정 뷰 | 면접 한 건 | `interview_id`(`EIV` + 날짜 + 순번). 면접ID는 기록용 |
| 12 | `experienced_interview_schedule_interviewer` | 면접 일정 뷰 | 면접 × 면접위원 | (면접 키, 사번) |

```mermaid
erDiagram
    experienced_applicant ||..o{ experienced_applicant_education : "지원자ID"
    experienced_applicant ||..o{ experienced_applicant_work_career : "지원자ID"
    experienced_applicant ||..o{ experienced_applicant_research_career : "지원자ID"
    experienced_applicant ||..o{ experienced_applicant_language_certificate : "지원자ID"
    experienced_applicant ||..o{ experienced_applicant_activity : "지원자ID"
    experienced_applicant ||..o{ experienced_applicant_motivation : "지원자ID"
    experienced_applicant ||..o{ experienced_applicant_attachment : "지원자ID"
    experienced_applicant ||..o{ experienced_interview_schedule : "지원자ID"
    experienced_interview_schedule ||--o{ experienced_interview_schedule_interviewer : "interview_id"
    experienced_applicant_import ||--o{ experienced_applicant_import_result : "import_id"
    agent |o--o{ experienced_interview_schedule : "agent_id"

    experienced_applicant {
        VARCHAR2 applicant_number PK "지원자ID"
        VARCHAR2 name
        VARCHAR2 apply_department_code
        VARCHAR2 apply_department_name
        VARCHAR2 recruiter_employee_number "사번"
        VARCHAR2 applicant_type "코드 APPLICANT_TYPE 서버 판정"
    }
    experienced_applicant_attachment {
        VARCHAR2 attachment_id PK "EXA + 날짜 + 순번"
        VARCHAR2 applicant_number
        NUMBER sequence_number
        VARCHAR2 source_file_key "API로 받을 때"
        VARCHAR2 extraction_status
        CLOB extracted_text
    }
    experienced_interview_schedule {
        VARCHAR2 interview_id PK "EIV + 날짜 + 순번"
        VARCHAR2 schedule_number "면접ID 기록용"
        VARCHAR2 applicant_number
        VARCHAR2 interview_kind_code
        TIMESTAMP start_at
        VARCHAR2 agent_id FK
        VARCHAR2 match_status
    }
```

**면접 전 · 중 · 뒤(13 ~ 25)**

| # | 표 | 한 줄 | 키 |
|---|---|---|---|
| 13 | `experienced_pre_interview_report` | 지원자 한 명의 사전 리포트를 한 번 만든 것 | `EPR` + 날짜 + 순번 |
| 14 | `experienced_pre_interview_report_attachment` | 사전 리포트가 첨부파일 하나를 어떻게 썼는지 | (사전 리포트, 첨부파일) |
| 15 | `experienced_question_set` | 지원자 × 면접 종류(에이전트)의 질문을 한 번 만든 것(기본 · 면접위원) | `EQS` + 날짜 + 순번(질문용 시퀀스) |
| 16 | `experienced_question` | 묶음 안의 질문 하나(준비된 질문 · 예상 꼬리 질문) | `EQI` + 날짜 + 순번(질문용 시퀀스) |
| 17 | `experienced_interview_session` | 면접 한 건의 방 | `ERM` + 날짜 + 순번 |
| 18 | `experienced_interview_utterance` | 받아 적은 말 한 토막 | `EUT` + 날짜 + 순번 |
| 19 | `experienced_follow_up_recommendation` | AI가 추천한 꼬리 질문 하나 | `EFR` + 날짜 + 순번 |
| 20 | `experienced_follow_up_adoption` | 면접위원이 추천을 채택한 것 | (추천, 사번) |
| 21 | `experienced_question_asked_mark` | 면접위원의 물었음 표시 | `EAM` + 날짜 + 순번 |
| 22 | `experienced_interviewer_memo` | 면접위원의 메모 | (면접 키, 사번) |
| 23 | `experienced_interview_evaluation` | 면접위원이 리포트 항목마다 적은 평가 | (면접 키, 사번, 리포트 항목) |
| 24 | `experienced_interview_report` | 면접 한 건의 AI 리포트 | 면접 키 |
| 25 | `experienced_mail_delivery` | AI 리포트를 면접위원에게 보내는 메일 | (면접 키, 사번) |

```mermaid
erDiagram
    experienced_applicant ||..o{ experienced_pre_interview_report : "지원자ID"
    experienced_pre_interview_report ||--o{ experienced_pre_interview_report_attachment : "pre_interview_report_id"
    experienced_applicant_attachment ||--o{ experienced_pre_interview_report_attachment : "attachment_id"
    experienced_applicant ||..o{ experienced_question_set : "지원자ID"
    agent ||--o{ experienced_question_set : "agent_id"
    experienced_pre_interview_report |o--o{ experienced_question_set : "pre_interview_report_id"
    experienced_question_set ||--o{ experienced_question : "question_set_id"
    experienced_question_set ||--o{ experienced_question : "generated_question_set_id"
    persona |o--o{ experienced_question : "persona_id"
    experienced_interview_schedule ||--o| experienced_interview_session : "interview_id"
    experienced_interview_session ||--o{ experienced_interview_utterance : "interview_session_id"
    experienced_interview_session ||--o{ experienced_follow_up_recommendation : "interview_session_id"
    experienced_follow_up_recommendation ||--o{ experienced_follow_up_adoption : "recommendation_id"
    experienced_question |o--o{ experienced_question_asked_mark : "question_id"
    experienced_follow_up_recommendation |o--o{ experienced_question_asked_mark : "recommendation_id"
    experienced_interview_schedule ||--o{ experienced_interviewer_memo : "interview_id"
    experienced_interview_schedule ||--o{ experienced_interview_evaluation : "interview_id"
    report_item ||--o{ experienced_interview_evaluation : "report_item_id"
    experienced_interview_schedule ||--o| experienced_interview_report : "interview_id"
    experienced_interview_report ||--o{ experienced_mail_delivery : "interview_id"
```


- 점선: 외래 키 없이 지원자ID 글자로 잇는다(신입과 같다. `../20261201/` 3.36의 7번). 지원동기 · 면접 일정이 기본사항에 없는 지원자ID로 와도 받아 두고 알리기 위해서다.
- ID는 경력용 시퀀스 `experienced_sequence` 를 쓴다. 질문 묶음 · 질문(`EQS` · `EQI`)만 질문용 시퀀스 `question_sequence` 를 쓴다(`sequences.md`). 머리글자 `EXA` · `EXI` · `EIV` · `EPR` · `EQS` · `EQI` · `ERM` · `EUT` · `EFR` · `EAM` 은 **(임시)**. 지원자는 뷰의 지원자ID를 그대로 키로 쓴다. 면접 일정은 우리가 면접 키(`EIV`)를 만들고 뷰의 면접ID는 기록용으로 둔다(2026-12-05 사용자).
- 모든 표 끝에 다섯 칸(삭제 유무 · 등록 · 수정)을 붙이고 비우지 않는다(`new-grad-db.md` 2절 8번). 작업이 불러왔으면 등록 · 수정아이디는 `SYSTEM`.

## 2. 규칙

1. **불러오기**(목업 `POST /experienced/applicant-sync`): 정해 둔 시각의 작업 또는 관리자의 "불러오기" 버튼이 채용 시스템의 뷰를 조회한다 **(결정)**.
   - 한 번에 하나만 돈다. 불러오는 중이면 409 `IMPORT_RUNNING`(3.9의 함수 유니크 인덱스가 막는다).
   - 새 지원자의 정보 · 첨부파일 목록, 그리고 면접 일정을 한 트랜잭션에서 넣고 바꾸고, 불러오기 기록에 수를 남긴다. 실패하면 모두 되돌린다.
   - 뷰의 칸과 우리 칸의 짝은 실제 뷰 정의를 받은 뒤 맞춘다. 지금은 경력 파일 8개의 항목을 기준으로 둔다(3절 표의 "원본 항목" 열) **(임시)**.
2. **새 지원자만 받는다(결정, 2026-12-05 사용자 "우리 쪽에 정보가 있는 사람들은 받아오면 안 되니까", "새 지원자만 받음")**:
   - 뷰의 지원자ID를 우리 경력 기본사항(지움 표시한 줄 포함)과 견준다. 우리 쪽에 없는 지원자만 일곱 표(기본사항 · 학력 · 근무경력 · 연구경력 · 어학자격 · 면담지원활동 · 지원동기)와 첨부파일 목록에 넣는다.
   - 우리 쪽에 이미 있는 지원자는 정보 · 첨부파일을 다시 받지 않는다. 그래서 채용 시스템에서 나중에 고친 내용(학력 정정, 첨부파일 추가 등)은 들어오지 않는다. 뷰에 고친 날짜 같은 값이 없을 수 있어 이렇게 정했다. DB를 더 본 뒤 바꿀 수 있다(사용자 "우선은").
   - **기록**: 뷰에 있던 지원자마다 불러오기 결과(3.10)에 한 줄 남긴다. 새로 받았으면 `NEW`, 이미 있어 건너뛰었으면 `EXISTS`. 화면은 "새로 받음 N명 · 이미 있어 건너뜀 N명"과 그 목록을 보인다.
   - 이번에 뷰에 오지 않은 지원자도 그대로 둔다(지우지 않는다) **(권장)**.
   - 뷰에서 우리 쪽에 없는 지원자를 고르는 방법(뷰를 모두 읽고 견줄지, 우리 지원자ID 목록을 넘겨 걸러 읽을지)은 뷰를 받고 정한다.
3. **유형 판정(결정, 2026-12-05 사용자)**: 불러올 때 서버 코드가 학력 · 근무경력으로 정해 `applicant_type` 에 코드를 넣는다. 관리자가 고치는 코드 그룹이 아니라 서버 코드에 둔다.

   | 유형 | 학력 | 근무경력 |
   |---|---|---|
   | `CAREER_PHD`(기업경력+박사) | 박사 졸업 있음 | 있음 |
   | `CAREER_MASTER`(기업경력+석사) | 박사 졸업 없음, 석사 졸업 있음 | 있음 |
   | `CAREER`(기업경력) | 박사 · 석사 졸업 없음 | 있음 |
   | `PHD`(신입박사) | 박사 졸업 있음 | 없음 |
   | (유형 없음, NULL) | 박사 졸업 없음 | 없음 |

   - **학위**: 학력 표에 그 구분(학사 · 석사 · 박사)의 줄이 있고 **졸업여부가 "졸업"** 이어야 인정한다. 수료 · 재학 · 중퇴는 인정하지 않는다. 그래서 박사 수료 + 석사 졸업이면 석사다(사용자 예).
   - **석박사통합**: 박사로 본다(졸업 조건 같음). 구분이 "석박사통합"이거나 석박사통합이 `Y` 인 줄.
   - **근무경력**: 근무경력 표에 줄이 하나라도 있으면 있음(재직 중 포함). 연구경력은 근무경력이 아니다.
   - 유형이 없는 지원자: 정보는 저장하고, 면접 일정은 `NO_TYPE` 으로 맞추지 않으며, 불러오기 결과에 "유형을 정할 수 없는 지원자 N명"으로 알린다.
   - 유형은 처음 받을 때 한 번 정한다(이미 있는 지원자는 다시 받지 않으므로 바뀌지 않는다).
   - "구분" · "졸업여부"에 실제로 오는 글자(예 "박사" · "졸업")는 뷰를 받고 맞춘다 **(임시)**.
4. **최종 면접 30일 뒤 화면에서 숨기기(결정, 2026-12-05 사용자)**:
   - 최종 면접일 = 그 지원자의 맞춘(`MATCHED`) · 지우지 않은 면접 일정 가운데 가장 늦은 시작 시각의 날짜.
   - 최종 면접일 + 30일이 지난 다음 날 0시부터 관리자 · 면접위원의 모든 화면(목록 · 검색 · 면접 일정 · 리포트)에서 보이지 않는다. 예 최종 면접 12월 1일 → 12월 31일까지 보이고 2027년 1월 1일부터 안 보인다 **(임시: 날짜 세는 법)**.
   - 저장하지 않고 읽을 때 계산한다(3.11 `applicant_number` 인덱스). DB의 줄은 지우지 않는다.
   - 30일은 서버 설정 값으로 둔다 **(임시)**. 관리자가 화면에서 바꾸게 할지는 정하지 않았다.
   - 면접 일정이 하나도 맞춰지지 않은 지원자는 이 규칙에 걸리지 않아 계속 보인다.
5. **첨부파일(결정, 2026-12-05)**:
   - 목록은 뷰로 받고(새 지원자만), 원본 파일은 원본 파일 키(`source_file_key`)로 API를 불러 하나씩 받는다.
   - **상태**: 줄은 `WAITING`(받기 전)으로 넣고, 불러오기 트랜잭션이 끝난 뒤 따로 받는다. 받으면 `RUNNING` → 추출 결과(`OK` · `LOW` · `FAILED`), 받지 못하면 `DOWNLOAD_FAILED`.
   - **다시 추출**(목업 `…/attachments/re-extract`): 받기 실패한 파일이면 파일부터 다시 받는다. 회차 + 1, 다시 누른 사람은 수정아이디에 남는다. 추출이 실패하거나 정상이던 것이 글자 적음으로 나오면 앞의 글과 상태를 그대로 두고 까닭만 적는다(2026-12-16). 글이 달라졌으면 사전 리포트 · 기본 질문 묶음을 자동으로 다시 만든다(9번의 3, 2026-12-05 사용자 결정. `../20261201/db-rules.md` 9절 4번의 "다시 만들지 않는다"는 바뀌었다).
   - **면접일이 지난 지원자의 잠금(결정, 2026-11-27 목업 결정을 2026-12-05 설계에 넣음, 사용자 "권장대로")**: 그 지원자의 맞춘 면접 일정 가운데 가장 늦은 면접일의 다음 날 0시부터 첨부파일 다시 추출을 막는다(409 `APPLICANT_CLOSED` "면접일이 지난 지원자는 고칠 수 없습니다." **(임시: 글)**). 면접 일정이 없는 지원자는 잠기지 않는다. 저장하지 않고 읽을 때 계산한다. 질문 다시 만들기는 따로 면접 당일부터 막는다(9번).
   - 받기 전(`WAITING`) · 추출 중(`RUNNING`)인 파일은 다시 추출할 수 없다(409 `EXTRACT_RUNNING` **(임시)**). 받기 실패(`DOWNLOAD_FAILED`)는 실패와 함께 "확인 필요"로 센다(목업과 같다, 2026-12-06 대조).
   - 받은 파일의 내용 지문(`file_fingerprint`)은 2026-12-16 에 지웠다(사용자 결정. 기록으로만 남기고 읽는 곳이 없었다).
   - 뷰에 `파일내용_원문`(이미 뽑은 글)이 있어도 저장하지 않는다. 같은 파일의 글이 둘이 되지 않게 우리가 뽑은 글만 쓴다.
6. **면접 일정(결정, 표는 임시)**:
   - 같은 불러오기에서 뷰로 받는다. 지원자 정보와 달리 **불러올 때마다 갱신한다**(일정은 자주 바뀐다) **(권장)**. 채용 면접 시스템의 면접ID로 견주어 바뀐 줄은 고치고, 새 줄은 넣고, 오지 않은 줄은 지움 표시한다. 면접일이 지났거나 면접 방을 시작한 일정은 바꾸지 않는다.
   - **맞추기**: 지원자의 유형 + 면접 종류 코드로 경력 에이전트(`agent`, 지우지 않은 줄)를 찾아 `agent_id` 를 넣는다. `../20261201/` 에서는 공통 면접 줄(`interview.id`)을 가리켰지만, 새 구상에는 그 표가 없어 에이전트를 가리킨다 **(권장)**.
   - 면접위원은 그 일정의 줄을 실제로 지우고 새로 넣는다.
7. **등록 · 수정한 사람의 이름**: 사번만 저장하고 이름은 사용자 표에서 찾는다. 없으면 `-`(`new-grad-db.md` 2절 8번). 채용담당자 · 면접위원도 같다.
8. **권한**: 경력 지원자 관리의 모든 읽기 · 쓰기는 관리자만. 면접위원은 자기 사번이 들어간 일정의 지원자만 읽는다. 면접위원의 메모 · 평가는 적은 본인만 본다(관리자도 볼 수 없다. 2026-12-05 사용자 "일단").
9. **면접 전: 사전 리포트 · 질문(결정, 2026-12-05)**: 신입(`new-grad-generation-db.md` 2절)과 같은 규칙을 쓴다. 상태와 다시 시도(최대 3번, 간격 5분, 30분 멈춤), 지금 쓰는 줄 · 지난 줄, 질문은 결과가 나올 때 한꺼번에 넣는다. 경력에서 다른 것:
   1. **사전 리포트를 만드는 때**: 새 지원자를 받은 뒤 그 지원자의 첨부파일이 모두 끝난 상태(`OK` · `LOW` · `FAILED` · `DOWNLOAD_FAILED`)가 되면 만든다. 쓰지 못한 파일은 빼고 만들고 사전 리포트 × 첨부파일(3.14)에 남긴다.
   2. **질문 묶음을 만드는 때**: 면접 일정이 맞춰진(`MATCHED`) 면접 종류만, 사전 리포트가 끝난 뒤 만든다. 일정이 나중에 맞춰지면 그때 만든다. 유형이 없는 지원자는 사전 리포트 · 질문을 만들지 않는다.
   3. **다시 추출한 뒤(결정, 사용자 "다시 추출했으면 그냥 덮어 쓰는 게 맞을 것 같아")**: 다시 추출이 끝나 **쓰는 파일이나 글이 달라졌으면**(`extracted_text_round`) 그 지원자의 사전 리포트와 기본 질문 묶음을 자동으로 다시 만든다(까닭 `ATTACHMENT_CHANGED`). 글이 같으면 그대로 둔다. 질문이 잠긴 면접 종류가 하나라도 있으면 사전 리포트와 질문을 모두 그대로 둔다. 만드는 중에 추출이 끝났으면 만들기가 끝난 뒤 다시 견준다(2026-12-16 사용자 결정). 새로 만든 것이 지금 쓰는 줄이 되고 앞의 것은 지난 줄로 남는다. 맞는 에이전트가 없거나 사용 여부가 `N` 인 면접 종류는 다시 만들지 않는다(목업과 같다, 2026-12-06 대조). 그래서 "다시 만들 것" 칸(신입의 `needs_regeneration`)을 두지 않는다.
   4. **면접위원 묶음**은 다시 만들지 않는다. 그 면접의 지금 쓰는 기본 묶음이 면접위원 묶음보다 늦게 만들어졌으면 "기본 질문이 새로 만들어졌다"를 보인다(저장하지 않고 계산).
   5. 만든 까닭은 `FIRST` · `ATTACHMENT_CHANGED` · `MANUAL` 셋이다(신입의 지원자 정보가 바뀜은 없다. 경력 지원자 정보는 다시 받지 않는다).
   6a. **처음 질문으로 · 물었음 표시 · 질문마다 페르소나**: 신입과 같다(`new-grad-generation-db.md` 2.2의 6 · 7 · 8번. 8번은 2026-12-09, 요청에 `interviewType` 이 없는 것만 다르다). 경력의 물었음 표시는 꼬리 질문 추천도 가리키는데, 추천의 표시는 묶음이 바뀌어도 옮기거나 지우지 않는다(추천은 면접 방에 붙는다).
   6b. **사전 리포트와 질문을 따로 다시 만들기(결정, 2026-12-09)**: 신입과 같다(`new-grad-generation-db.md` 2.2의 9번 · 2.5 "사전 리포트를 다시 만들기 전에 만든 질문"). 경로는 `POST /experienced/applicants/{지원자ID}/pre-interview-report/regenerate`. 다시 추출한 뒤의 자동 생성(3번)은 전처럼 사전 리포트와 질문을 함께 만든다.
   6. 질문 묶음과 면접은 따로 잇지 않는다. 지원자 한 명의 한 면접 종류에는 맞춘 일정이 하나뿐이라 (지원자ID, 에이전트)로 찾는다.
10. **면접 중 · 뒤(결정, 2026-12-05)**: 경력만 쓴다. "면접 한 건"은 면접 일정 한 줄이고 우리가 만든 면접 키(`interview_id`)로 가리킨다. 채용 면접 시스템의 면접ID는 기록용이다(2026-12-05 사용자). 화면 주소(`/interviews/면접 키`)와 Agent 연결도 이 키를 쓴다. 한 사람이 인성 · 직무를 보면 면접이 둘이고, 방 · 말 · 메모 · 평가 · AI 리포트 · 메일이 면접마다 따로 생긴다.
    1. 면접 방 · 메모 · 평가 · AI 리포트는 면접 키를 가리키고, 받아 적은 말 · 꼬리 질문 추천은 면접 방을, 채택은 추천을, 메일은 AI 리포트를 가리킨다. 면접의 질문은 (지원자ID, 에이전트)의 지금 쓰는 질문 묶음이다.
    2. 면접 방을 시작하면 그 면접의 일정 · 면접위원 · 질문 묶음을 바꾸지 않는다(다시 불러와도, 다시 추출해도).
    3. AI 리포트 · 메일의 상태와 다시 시도는 `../20261201/` 3.49의 4번 그대로다(`PENDING` · `RUNNING` · `RETRY` · `SUCCEEDED` · `FAILED` · `SKIPPED`).
    4. 받아 적은 말은 보관 기간 없이 남긴다. 기간이 정해지면 면접 방 단위로 지우는 작업을 더한다.
    5. 물었음 표시는 지우면 줄을 실제로 지운다(지움 표시를 쓰지 않는 예외). 나머지는 지움 표시다.
    6. 면접 평가 · 메모 · 채택 · 물었음 표시는 그 면접의 면접위원(면접 일정 × 면접위원)만 적는다.
    6a. 한 면접의 면접위원은 사번 순으로 보인다. 받은 순서는 저장하지 않는다(결정, 2026-12-05 사용자 "경력 면접위원 순서는 그냥 사번 순으로").
    7. **이 표들이 원본이다(2026-12-05 사용자 "보완해줘", 개발 세션 요청)**: 면접 방 · 받아 적은 말 · 꼬리 질문 추천 · 채택 · 물었음 표시 · 메모 · AI 리포트 · 메일은 면접 중에 바로 이 표에 쓴다. 옛 `IV_ROOM` · `IV_UTTERANCE` · `IV_FOLLOW_UP` · `IV_MY_MEMO` · `IV_REPORT` · `IV_MAIL_DELIVERY` · `IV_AI_JOB` 에 쓰고 옮겨 적는 방식은 없앤다. 방 · 질문은 글자 ID(`ERM` · `EQI`)로 화면 · Agent에 준다.
11. **작업을 가져가는 규칙(겹침 방지, 2026-12-05 사용자 "보완해줘")**: 서버가 여러 대 돌아도 한 작업을 한 서버만 하게 한다. 칸을 더하지 않고 조건을 단 고치기로 막는다.
    1. 가져가기: `UPDATE … SET 상태 = 'RUNNING', last_attempted_at = SYSTIMESTAMP, attempt_count = attempt_count + 1 WHERE 키 = :키 AND 상태 IN (가져갈 수 있는 상태)`. 바뀐 줄이 1개면 그 서버가 하고, 0개면 다른 서버가 가져간 것이라 건너뛴다.
    2. 가져갈 수 있는 상태: AI 리포트 · 메일은 `PENDING` · 기다림이 지난 `RETRY`, 사전 리포트 · 질문 묶음은 기다림이 지난 `RETRY`, 첨부파일은 `WAITING` 과 아직 시작하지 않은 `RUNNING`(`last_attempted_at` 이 NULL. 추출 순서를 기다린다. 2026-12-16).
    3. 멈춘 작업: 하는 중(`RUNNING`)인데 `last_attempted_at` 이 30분 **(임시)** 넘게 지난 줄은 서버가 멈춘 것으로 보고 오류로 친다(다시 시도 기다림 또는 실패). 그래서 AI 리포트 · 메일 · 첨부파일에 `last_attempted_at` 을 더했다(사전 리포트 · 질문 묶음에는 이미 있다).
    4. 여러 줄을 한꺼번에 찾을 때는 `SELECT … FOR UPDATE SKIP LOCKED` 로 다른 서버가 잡은 줄을 건너뛴다.
    5. 불러오기는 "불러오는 중은 하나뿐" 유니크 인덱스(3.9)로 이미 막혀 있다.
11a. **시스템 계산 값의 기준일 (결정, 2026-12-05 사용자 "권장대로 하자")**: 대상 조건에 쓰는 "졸업 후 경과(개월)"는 최종 졸업일부터 기준일까지의 개월 수다. 기준일은 뷰에 지원일(지원 접수일)이 있으면 그 날, 없으면 우리가 그 지원자를 불러온 날(기본사항 줄의 등록일)이다. 지원일 칸은 뷰 정의를 받아 본 뒤 기본사항 표에 더한다(4절 1번). 신입도 같다(`new-grad-db.md` 2절 9번).

## 3. 표별 칸

<!-- 표별 칸: tools/db/build-experienced-20261204.js 가 만든다. 손으로 고치지 않는다 -->

### 3.1 `experienced_applicant` — 경력 기본사항

지원자당 1줄. 뷰의 기본사항과 우리가 정한 값(유형). 처음 받은 뒤에는 다시 받지 않는다(2절 2번). 원본: 기본사항(11).

| 칸 | 형식 | NULL | 기본값 | 뜻 | 원본 항목 |
|---|---|---|---|---|---|
| `applicant_number` | VARCHAR2(20 CHAR) | N |  | 지원자ID. 기본 키. 채용 시스템이 지원 한 건마다 새로 만든다(같은 사람이 다시 지원해도 새 ID라 다른 지원자로 본다. 2026-12-05 사용자) | 지원자ID |
| `name` | VARCHAR2(50 CHAR) | N |  | 이름 | 성명 |
| `sourcing_channel` | VARCHAR2(50 CHAR) | Y |  | 발굴경로(헤드헌터 · 추천 · 직접지원 등) | 발굴경로 |
| `apply_department_code` | VARCHAR2(20 CHAR) | Y |  | 지원부서코드. DB 뷰라 코드도 받는다(2026-12-05 사용자) | 지원부서 |
| `apply_department_name` | VARCHAR2(100 CHAR) | Y |  | 지원부서명. 화면에 보이는 값 | 지원부서 |
| `recruiter_employee_number` | VARCHAR2(30 CHAR) | Y |  | 채용담당자 사번. 이름은 저장하지 않고 화면에서 사용자 표로 찾는다(없으면 `-`. 2026-12-05 사용자) | 채용담당자 |
| `data_base_at` | TIMESTAMP | Y |  | 데이터기준일 | 데이터기준일 |
| `applicant_type` | VARCHAR2(30 CHAR) | Y |  | 유형 코드. 코드 그룹 `APPLICANT_TYPE` 의 경력 넷(`PHD` · `CAREER` · `CAREER_PHD` · `CAREER_MASTER`). 불러올 때 서버가 학력 · 근무경력으로 정한다(2절 3번). 어느 유형에도 맞지 않으면 NULL | - |
| `is_deleted` | VARCHAR2(1 CHAR) | N | `'N'` | 삭제 유무. `N` = 쓰는 줄, `Y` = 지운 줄. 넣을 때 `N`(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다 | - |
| `created_by` | VARCHAR2(30 CHAR) | N |  | 등록아이디. 넣은 사람의 사번(관리자 · 면접위원). 서버 작업(불러오기 · 자동 생성 · 면접 AI · 메일)이 넣었으면 `SYSTEM` | - |
| `created_at` | TIMESTAMP | N |  | 등록일. 넣은 때 | - |
| `updated_by` | VARCHAR2(30 CHAR) | N |  | 수정아이디. 마지막으로 고친 사람의 사번(작업이면 `SYSTEM`). 처음 넣을 때는 등록아이디와 같다 | - |
| `updated_at` | TIMESTAMP | N |  | 수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 | - |

- 제약:
  - 기본 키 (`applicant_number`)
  - `CHECK (is_deleted IN ('Y', 'N'))`
- 받은 불러오기 칸(`import_id`)은 2026-12-15 에 없앴다(12/14 설계 7번 2절 2번): 어느 불러오기에서 받았는지는 불러오기 결과의 `NEW` 줄에 있다.
- 뺀 원본 항목: 성별 · 국적 · 병역구분 · 병역기간(블라인드. `../20261201/db-rules.md` 8절 9번 그대로), 경력유형(유형은 서버가 학력 · 근무경력으로 정하므로 받지 않는다 **(권장)**).
- 유형 칸에는 `CHECK` 를 두지 않는다(코드 그룹으로만 관리. 2026-12-05 사용자 "코드로 관리하자").
- 찾기용 인덱스 `applicant_type`: 유형별 지원자 목록 · 질문 만들기.
- 받은 때 · 받게 한 사람은 등록일 · 등록아이디에 있다.

### 3.2 `experienced_applicant_education` — 경력 학력

지원자당 여러 줄. 유형 판정(박사 · 석사)에 쓴다. 원본: 학력(14).

| 칸 | 형식 | NULL | 기본값 | 뜻 | 원본 항목 |
|---|---|---|---|---|---|
| `applicant_number` | VARCHAR2(20 CHAR) | N |  | 지원자ID. 채용 시스템이 지원 한 건마다 새로 만든다(같은 사람이 다시 지원해도 새 ID. 2026-12-05 사용자) | 지원자ID |
| `sequence_number` | NUMBER(10) | N |  | 순번. 뷰가 준 값 그대로 | 순번 |
| `education_level` | VARCHAR2(30 CHAR) | Y |  | 구분(학사 · 석사 · 박사 · 석박사통합 등). 받은 글자 그대로 | 구분 |
| `is_final_education` | VARCHAR2(1 CHAR) | Y |  | 최종학력 `Y` · `N` | 최종학력 |
| `is_integrated_phd` | VARCHAR2(1 CHAR) | Y |  | 석박사통합 `Y` · `N` | 석박사통합 |
| `school_name` | VARCHAR2(100 CHAR) | Y |  | 학교명 | 학교명 |
| `school_location` | VARCHAR2(100 CHAR) | Y |  | 소재지 | 소재지 |
| `major_field` | VARCHAR2(50 CHAR) | Y |  | 전공계열 | 전공계열 |
| `major_name` | VARCHAR2(100 CHAR) | Y |  | 전공 | 전공 |
| `admission_at` | TIMESTAMP | Y |  | 입학일(그 날 00:00) | 입학일 |
| `graduation_at` | TIMESTAMP | Y |  | 졸업일(받은 날 그대로) | 졸업일 |
| `graduation_status` | VARCHAR2(20 CHAR) | Y |  | 졸업여부(졸업 · 수료 · 재학 · 중퇴). 받은 글자 그대로. 유형 판정은 "졸업"만 인정한다 | 졸업여부 |
| `advisor` | VARCHAR2(50 CHAR) | Y |  | 지도교수 | 지도교수 |
| `lab_name` | VARCHAR2(100 CHAR) | Y |  | 연구실 | 연구실 |
| `is_deleted` | VARCHAR2(1 CHAR) | N | `'N'` | 삭제 유무. `N` = 쓰는 줄, `Y` = 지운 줄. 넣을 때 `N`(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다 | - |
| `created_by` | VARCHAR2(30 CHAR) | N |  | 등록아이디. 넣은 사람의 사번(관리자 · 면접위원). 서버 작업(불러오기 · 자동 생성 · 면접 AI · 메일)이 넣었으면 `SYSTEM` | - |
| `created_at` | TIMESTAMP | N |  | 등록일. 넣은 때 | - |
| `updated_by` | VARCHAR2(30 CHAR) | N |  | 수정아이디. 마지막으로 고친 사람의 사번(작업이면 `SYSTEM`). 처음 넣을 때는 등록아이디와 같다 | - |
| `updated_at` | TIMESTAMP | N |  | 수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 | - |

- 제약:
  - 기본 키 (`applicant_number`, `sequence_number`)
  - `CHECK (is_deleted IN ('Y', 'N'))`
  - `CHECK (is_final_education IS NULL OR is_final_education IN ('Y', 'N'))`
  - `CHECK (is_integrated_phd IS NULL OR is_integrated_phd IN ('Y', 'N'))`
- 외래 키: 없음(기본사항과는 지원자ID 글자로 잇는다).

### 3.3 `experienced_applicant_work_career` — 경력 근무경력

지원자당 여러 줄. 줄이 하나라도 있으면 "근무경력 있음"(유형 판정). 원본: 근무경력(11).

| 칸 | 형식 | NULL | 기본값 | 뜻 | 원본 항목 |
|---|---|---|---|---|---|
| `applicant_number` | VARCHAR2(20 CHAR) | N |  | 지원자ID. 채용 시스템이 지원 한 건마다 새로 만든다(같은 사람이 다시 지원해도 새 ID. 2026-12-05 사용자) | 지원자ID |
| `sequence_number` | NUMBER(10) | N |  | 순번. 뷰가 준 값 그대로 | 순번 |
| `company_name` | VARCHAR2(100 CHAR) | Y |  | 기업명 | 기업명 |
| `is_employed` | VARCHAR2(1 CHAR) | Y |  | 재직여부 `Y` · `N` | 재직여부 |
| `join_at` | TIMESTAMP | Y |  | 입사일 | 입사일 |
| `leave_at` | TIMESTAMP | Y |  | 퇴사일. 재직 중이면 NULL | 퇴사일 |
| `is_main_career` | VARCHAR2(1 CHAR) | Y |  | 대표경력 `Y` · `N` | 대표경력 |
| `job_title` | VARCHAR2(50 CHAR) | Y |  | 직책 | 직책 |
| `job_duty` | VARCHAR2(100 CHAR) | Y |  | 직무 | 직무 |
| `work_country` | VARCHAR2(50 CHAR) | Y |  | 근무국가 | 근무국가 |
| `responsibilities` | CLOB | Y |  | 담당업무 | 담당업무_원문 |
| `is_deleted` | VARCHAR2(1 CHAR) | N | `'N'` | 삭제 유무. `N` = 쓰는 줄, `Y` = 지운 줄. 넣을 때 `N`(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다 | - |
| `created_by` | VARCHAR2(30 CHAR) | N |  | 등록아이디. 넣은 사람의 사번(관리자 · 면접위원). 서버 작업(불러오기 · 자동 생성 · 면접 AI · 메일)이 넣었으면 `SYSTEM` | - |
| `created_at` | TIMESTAMP | N |  | 등록일. 넣은 때 | - |
| `updated_by` | VARCHAR2(30 CHAR) | N |  | 수정아이디. 마지막으로 고친 사람의 사번(작업이면 `SYSTEM`). 처음 넣을 때는 등록아이디와 같다 | - |
| `updated_at` | TIMESTAMP | N |  | 수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 | - |

- 제약:
  - 기본 키 (`applicant_number`, `sequence_number`)
  - `CHECK (is_deleted IN ('Y', 'N'))`
  - `CHECK (is_employed IS NULL OR is_employed IN ('Y', 'N'))`
  - `CHECK (is_main_career IS NULL OR is_main_career IN ('Y', 'N'))`
- 외래 키: 없음(기본사항과는 지원자ID 글자로 잇는다).

### 3.4 `experienced_applicant_research_career` — 경력 연구경력

지원자당 여러 줄. 유형 판정에는 쓰지 않는다(근무경력이 아니다). 원본: 연구경력(7).

| 칸 | 형식 | NULL | 기본값 | 뜻 | 원본 항목 |
|---|---|---|---|---|---|
| `applicant_number` | VARCHAR2(20 CHAR) | N |  | 지원자ID. 채용 시스템이 지원 한 건마다 새로 만든다(같은 사람이 다시 지원해도 새 ID. 2026-12-05 사용자) | 지원자ID |
| `sequence_number` | NUMBER(10) | N |  | 순번. 뷰가 준 값 그대로 | 순번 |
| `research_organization` | VARCHAR2(100 CHAR) | Y |  | 연구기관 | 연구기관 |
| `start_at` | TIMESTAMP | Y |  | 시작일 | 시작일 |
| `end_at` | TIMESTAMP | Y |  | 종료일(받은 날 그대로) | 종료일 |
| `research_title` | VARCHAR2(300 CHAR) | Y |  | 연구제목 | 연구제목 |
| `research_detail` | CLOB | Y |  | 연구내용 | 연구내용_원문 |
| `is_deleted` | VARCHAR2(1 CHAR) | N | `'N'` | 삭제 유무. `N` = 쓰는 줄, `Y` = 지운 줄. 넣을 때 `N`(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다 | - |
| `created_by` | VARCHAR2(30 CHAR) | N |  | 등록아이디. 넣은 사람의 사번(관리자 · 면접위원). 서버 작업(불러오기 · 자동 생성 · 면접 AI · 메일)이 넣었으면 `SYSTEM` | - |
| `created_at` | TIMESTAMP | N |  | 등록일. 넣은 때 | - |
| `updated_by` | VARCHAR2(30 CHAR) | N |  | 수정아이디. 마지막으로 고친 사람의 사번(작업이면 `SYSTEM`). 처음 넣을 때는 등록아이디와 같다 | - |
| `updated_at` | TIMESTAMP | N |  | 수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 | - |

- 제약:
  - 기본 키 (`applicant_number`, `sequence_number`)
  - `CHECK (is_deleted IN ('Y', 'N'))`
- 외래 키: 없음(기본사항과는 지원자ID 글자로 잇는다).

### 3.5 `experienced_applicant_language_certificate` — 경력 어학자격

지원자당 여러 줄. 항목 목록에는 순번이 없지만 뷰에는 있다(2026-12-05 사용자 "순번이 있어"). 원본: 어학자격(5 + 순번).

| 칸 | 형식 | NULL | 기본값 | 뜻 | 원본 항목 |
|---|---|---|---|---|---|
| `applicant_number` | VARCHAR2(20 CHAR) | N |  | 지원자ID. 채용 시스템이 지원 한 건마다 새로 만든다(같은 사람이 다시 지원해도 새 ID. 2026-12-05 사용자) | 지원자ID |
| `sequence_number` | NUMBER(10) | N |  | 순번. 뷰가 준 값 그대로(항목 목록에는 없고 뷰에 있다) | 순번 |
| `category` | VARCHAR2(20 CHAR) | Y |  | 구분(어학 · 자격증) | 구분 |
| `certificate_name` | VARCHAR2(100 CHAR) | Y |  | 종류(TOEIC, OPIc 등) | 종류 |
| `language` | VARCHAR2(30 CHAR) | Y |  | 언어 | 언어 |
| `grade_score` | VARCHAR2(30 CHAR) | Y |  | 등급점수(등급 · 점수 섞임. 예 900 / IH) | 등급점수 |
| `is_deleted` | VARCHAR2(1 CHAR) | N | `'N'` | 삭제 유무. `N` = 쓰는 줄, `Y` = 지운 줄. 넣을 때 `N`(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다 | - |
| `created_by` | VARCHAR2(30 CHAR) | N |  | 등록아이디. 넣은 사람의 사번(관리자 · 면접위원). 서버 작업(불러오기 · 자동 생성 · 면접 AI · 메일)이 넣었으면 `SYSTEM` | - |
| `created_at` | TIMESTAMP | N |  | 등록일. 넣은 때 | - |
| `updated_by` | VARCHAR2(30 CHAR) | N |  | 수정아이디. 마지막으로 고친 사람의 사번(작업이면 `SYSTEM`). 처음 넣을 때는 등록아이디와 같다 | - |
| `updated_at` | TIMESTAMP | N |  | 수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 | - |

- 제약:
  - 기본 키 (`applicant_number`, `sequence_number`)
  - `CHECK (is_deleted IN ('Y', 'N'))`
- 외래 키: 없음(기본사항과는 지원자ID 글자로 잇는다).

### 3.6 `experienced_applicant_activity` — 경력 면담지원활동

지원자당 여러 줄. 원본: 면담지원활동(7).

| 칸 | 형식 | NULL | 기본값 | 뜻 | 원본 항목 |
|---|---|---|---|---|---|
| `applicant_number` | VARCHAR2(20 CHAR) | N |  | 지원자ID. 채용 시스템이 지원 한 건마다 새로 만든다(같은 사람이 다시 지원해도 새 ID. 2026-12-05 사용자) | 지원자ID |
| `sequence_number` | NUMBER(10) | N |  | 순번. 뷰가 준 값 그대로 | 순번 |
| `activity_type` | VARCHAR2(30 CHAR) | Y |  | 활동구분(면담 · 지원활동 등) | 활동구분 |
| `activity_name` | VARCHAR2(200 CHAR) | Y |  | 활동명 | 활동명 |
| `start_at` | TIMESTAMP | Y |  | 활동기간 시작 | 활동기간_시작 |
| `end_at` | TIMESTAMP | Y |  | 활동기간 종료(받은 날 그대로) | 활동기간_종료 |
| `activity_detail` | CLOB | Y |  | 활동내용 | 활동내용_원문 |
| `is_deleted` | VARCHAR2(1 CHAR) | N | `'N'` | 삭제 유무. `N` = 쓰는 줄, `Y` = 지운 줄. 넣을 때 `N`(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다 | - |
| `created_by` | VARCHAR2(30 CHAR) | N |  | 등록아이디. 넣은 사람의 사번(관리자 · 면접위원). 서버 작업(불러오기 · 자동 생성 · 면접 AI · 메일)이 넣었으면 `SYSTEM` | - |
| `created_at` | TIMESTAMP | N |  | 등록일. 넣은 때 | - |
| `updated_by` | VARCHAR2(30 CHAR) | N |  | 수정아이디. 마지막으로 고친 사람의 사번(작업이면 `SYSTEM`). 처음 넣을 때는 등록아이디와 같다 | - |
| `updated_at` | TIMESTAMP | N |  | 수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 | - |

- 제약:
  - 기본 키 (`applicant_number`, `sequence_number`)
  - `CHECK (is_deleted IN ('Y', 'N'))`
- 외래 키: 없음(기본사항과는 지원자ID 글자로 잇는다).

### 3.7 `experienced_applicant_motivation` — 경력 지원동기

지원자당 여러 줄(문항마다 한 줄). 새로 더한 표(2026-12-05 사용자 결정). 원본: 지원동기(3).

| 칸 | 형식 | NULL | 기본값 | 뜻 | 원본 항목 |
|---|---|---|---|---|---|
| `applicant_number` | VARCHAR2(20 CHAR) | N |  | 지원자ID. 채용 시스템이 지원 한 건마다 새로 만든다(같은 사람이 다시 지원해도 새 ID. 2026-12-05 사용자) | 지원자ID |
| `sequence_number` | NUMBER(10) | N |  | 순번. 원본에 없어 받은 순서대로 1부터 우리가 붙인다. 이 표를 가리키는 표가 없어 불러올 때마다 바뀌어도 된다 | - |
| `item_name` | VARCHAR2(200 CHAR) | Y |  | 항목(문항 제목. 예 지원 동기) | 항목 |
| `content` | CLOB | Y |  | 내용(지원자가 쓴 글). 블라인드 정보가 섞여 있어도 받은 그대로 둔다(거르는 것은 질문을 만들 때 AI 쪽) | 내용 |
| `is_deleted` | VARCHAR2(1 CHAR) | N | `'N'` | 삭제 유무. `N` = 쓰는 줄, `Y` = 지운 줄. 넣을 때 `N`(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다 | - |
| `created_by` | VARCHAR2(30 CHAR) | N |  | 등록아이디. 넣은 사람의 사번(관리자 · 면접위원). 서버 작업(불러오기 · 자동 생성 · 면접 AI · 메일)이 넣었으면 `SYSTEM` | - |
| `created_at` | TIMESTAMP | N |  | 등록일. 넣은 때 | - |
| `updated_by` | VARCHAR2(30 CHAR) | N |  | 수정아이디. 마지막으로 고친 사람의 사번(작업이면 `SYSTEM`). 처음 넣을 때는 등록아이디와 같다 | - |
| `updated_at` | TIMESTAMP | N |  | 수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 | - |

- 제약:
  - 기본 키 (`applicant_number`, `sequence_number`)
  - `CHECK (is_deleted IN ('Y', 'N'))`
- 외래 키: 없음(기본사항과는 지원자ID 글자로 잇는다).
- 키를 (지원자ID, 항목)으로 하지 않는다. 같은 제목의 문항이 두 번 오면 불러오기가 실패하기 때문이다.

### 3.8 `experienced_applicant_attachment` — 경력 첨부파일

첨부파일 하나. 목록은 뷰로, 원본 파일은 하나씩 API로 받는다(2026-12-05 사용자). 원본 파일은 파일 저장소에 두고 여기에는 원본 정보와 마지막 추출 결과만 둔다. 원본: 관련문서(6).

| 칸 | 형식 | NULL | 기본값 | 뜻 | 원본 항목 |
|---|---|---|---|---|---|
| `attachment_id` | VARCHAR2(20 CHAR) | N |  | 첨부파일 ID. `EXA` + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리. 예 `EXA2026120500000001`. 시퀀스 `experienced_sequence` | - |
| `applicant_number` | VARCHAR2(20 CHAR) | N |  | 지원자ID. 채용 시스템이 지원 한 건마다 새로 만든다(같은 사람이 다시 지원해도 새 ID. 2026-12-05 사용자) | 지원자ID |
| `sequence_number` | NUMBER(10) | N |  | 순번. 뷰가 준 값 그대로 | 순번 |
| `source_file_key` | VARCHAR2(200 CHAR) | N |  | 원본 파일 키. API로 그 파일을 받을 때 쓰는 뷰의 값 **(임시: 칸 이름 · 길이는 뷰를 받고 맞춘다)** | (뷰) |
| `document_type` | VARCHAR2(30 CHAR) | Y |  | 문서유형(이력서 · 경력기술서 · 포트폴리오 등) | 문서유형 |
| `file_name` | VARCHAR2(255 CHAR) | N |  | 파일명 | 파일명 |
| `file_size` | NUMBER(19) | Y |  | 파일크기(byte). 뷰가 준 값 | 파일크기 |
| `file_kind` | VARCHAR2(20 CHAR) | N |  | 원본 형식 `WORD` · `PPT` · `PDF` · `IMAGE` · `OTHER`. 파일명의 확장자로 정한다 | - |
| `storage_path` | VARCHAR2(500 CHAR) | Y |  | 파일 저장소 안의 원본 위치. 받기 전 · 받기 실패면 NULL | - |
| `extraction_status` | VARCHAR2(20 CHAR) | N | `'WAITING'` | 상태 `WAITING`(받기 전) · `DOWNLOAD_FAILED`(받기 실패) · `RUNNING`(추출 중) · `OK`(정상) · `LOW`(글자 적음) · `FAILED`(추출 실패) | - |
| `extraction_method` | VARCHAR2(10 CHAR) | Y |  | 추출 방법 `TEXT`(텍스트 추출) · `OCR`. 추출을 시작하기 전에는 NULL | - |
| `extracted_character_count` | NUMBER(10) | Y |  | 뽑힌 글자 수 | - |
| `extracted_text` | CLOB | Y |  | 뽑힌 글. 사람이 고치지 않는다(2026-11-27 사용자 결정) | - |
| `failure_reason` | VARCHAR2(1000 CHAR) | Y |  | 받기 실패 · 추출 실패 · 글자 적음의 까닭 | - |
| `extraction_round` | NUMBER(5) | N | `1` | 추출 회차. 처음 1, 다시 받거나 다시 추출할 때마다 1씩 늘린다 | - |
| `extracted_text_round` | NUMBER(5) | Y |  | 지금 글(`extracted_text`)을 처음 뽑은 회차. 글이 없으면 NULL. 다시 추출한 글이 앞과 같으면 그대로 둔다(사전 리포트가 쓴 글이 바뀌었는지 견줄 때 쓴다. 2026-12-16) | - |
| `last_attempted_at` | TIMESTAMP | Y |  | 마지막으로 받기 · 추출을 시작한 때. 받기 전이거나 추출 순서를 기다리면 NULL. 받는 중 · 추출 중에 멈춘 줄을 다시 집어 가는 데 쓴다(2절 11번) | - |
| `extracted_at` | TIMESTAMP | Y |  | 마지막 추출이 끝난 때 | - |
| `is_deleted` | VARCHAR2(1 CHAR) | N | `'N'` | 삭제 유무. `N` = 쓰는 줄, `Y` = 지운 줄. 넣을 때 `N`(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다 | - |
| `created_by` | VARCHAR2(30 CHAR) | N |  | 등록아이디. 넣은 사람의 사번(관리자 · 면접위원). 서버 작업(불러오기 · 자동 생성 · 면접 AI · 메일)이 넣었으면 `SYSTEM` | - |
| `created_at` | TIMESTAMP | N |  | 등록일. 넣은 때 | - |
| `updated_by` | VARCHAR2(30 CHAR) | N |  | 수정아이디. 마지막으로 고친 사람의 사번(작업이면 `SYSTEM`). 처음 넣을 때는 등록아이디와 같다 | - |
| `updated_at` | TIMESTAMP | N |  | 수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 | - |

- 제약:
  - 기본 키 (`attachment_id`)
  - `CHECK (is_deleted IN ('Y', 'N'))`
  - `CHECK (REGEXP_LIKE(attachment_id, '^EXA[0-9]{16}$'))`
  - `CHECK (file_kind IN ('WORD', 'PPT', 'PDF', 'IMAGE', 'OTHER'))`
  - `CHECK (extraction_status IN ('WAITING', 'DOWNLOAD_FAILED', 'RUNNING', 'OK', 'LOW', 'FAILED'))`
  - `CHECK (extraction_method IS NULL OR extraction_method IN ('TEXT', 'OCR'))`
  - `CHECK (extraction_round >= 1)`
  - `CHECK (extraction_status IN ('WAITING', 'DOWNLOAD_FAILED') OR storage_path IS NOT NULL)`
- ID 매기기: `'EXA' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(experienced_sequence.NEXTVAL, 8, '0')`.
- 외래 키: 없음(기본사항과는 지원자ID 글자로 잇는다).
- 찾기용 인덱스 (`extraction_status`, `last_attempted_at`): 받을 파일 · 멈춘 줄 찾기.
- 함수 유니크 인덱스 `sequence`: 지우지 않은 줄끼리 (지원자ID, 순번)이 겹치지 않는다.
- 뺀 원본 항목: 파일내용_원문(뷰에 있어도 저장하지 않고 우리가 뽑은 글만 쓴다. 2026-12-05 사용자).
- **원본 파일은 DB에 넣지 않는다.** 저장소의 종류는 개발 환경에서 정한다.
- 다시 추출한 사람은 수정아이디 · 수정일에 남는다(불러오기에서 저절로 했으면 `SYSTEM` 또는 불러오기를 누른 사람).
- 경력 사전 리포트가 이 ID를 가리킨다(경력 사전 리포트 · 질문 표를 다시 정할 때 외래 키를 건다. `../20261201/` 3.44).

### 3.9 `experienced_applicant_import` — 경력 불러오기 기록

불러오기(정해 둔 시각의 작업 또는 "불러오기" 버튼) 한 번에 한 줄. 화면의 "마지막으로 불러온 때"도 여기서 읽는다.

| 칸 | 형식 | NULL | 기본값 | 뜻 | 원본 항목 |
|---|---|---|---|---|---|
| `import_id` | VARCHAR2(20 CHAR) | N |  | 불러오기 기록 ID. `EXI` + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리. 예 `EXI2026120500000001`. 시퀀스 `experienced_sequence` | - |
| `import_status` | VARCHAR2(20 CHAR) | N |  | 결과 `RUNNING`(불러오는 중) · `SUCCEEDED`(성공) · `FAILED`(실패) | - |
| `failure_reason` | VARCHAR2(1000 CHAR) | Y |  | 실패한 까닭(뷰에 연결하지 못함 등) | - |
| `received_applicant_count` | NUMBER(10) | Y |  | 받은 지원자 수 | - |
| `new_applicant_count` | NUMBER(10) | Y |  | 새로 받은 지원자 수 | - |
| `existing_applicant_count` | NUMBER(10) | Y |  | 우리 쪽에 이미 있어 건너뛴 지원자 수 | - |
| `untyped_applicant_count` | NUMBER(10) | Y |  | 유형을 정할 수 없는 지원자 수(화면 알림 "유형을 정할 수 없는 지원자 N명") | - |
| `new_attachment_count` | NUMBER(10) | Y |  | 새로 받은 지원자의 첨부파일 수(트랜잭션 뒤에 받는다) | - |
| `received_schedule_count` | NUMBER(10) | Y |  | 받은 면접 일정 수 | - |
| `schedule_alert_count` | NUMBER(10) | Y |  | 면접 일정에서 알린 건수(맞춤 결과가 `MATCHED` 가 아닌 것) | - |
| `finished_at` | TIMESTAMP | Y |  | 끝난 때. 불러오는 중이면 NULL | - |
| `is_deleted` | VARCHAR2(1 CHAR) | N | `'N'` | 삭제 유무. `N` = 쓰는 줄, `Y` = 지운 줄. 넣을 때 `N`(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다 | - |
| `created_by` | VARCHAR2(30 CHAR) | N |  | 등록아이디. 넣은 사람의 사번(관리자 · 면접위원). 서버 작업(불러오기 · 자동 생성 · 면접 AI · 메일)이 넣었으면 `SYSTEM` | - |
| `created_at` | TIMESTAMP | N |  | 등록일. 넣은 때 | - |
| `updated_by` | VARCHAR2(30 CHAR) | N |  | 수정아이디. 마지막으로 고친 사람의 사번(작업이면 `SYSTEM`). 처음 넣을 때는 등록아이디와 같다 | - |
| `updated_at` | TIMESTAMP | N |  | 수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 | - |

- 제약:
  - 기본 키 (`import_id`)
  - `CHECK (is_deleted IN ('Y', 'N'))`
  - `CHECK (REGEXP_LIKE(import_id, '^EXI[0-9]{16}$'))`
  - `CHECK (import_status IN ('RUNNING', 'SUCCEEDED', 'FAILED'))`
  - `CHECK ((import_status = 'RUNNING' AND finished_at IS NULL) OR (import_status <> 'RUNNING' AND finished_at IS NOT NULL))`
- ID 매기기: `'EXI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(experienced_sequence.NEXTVAL, 8, '0')`.
- 외래 키: 없음(기본사항과는 지원자ID 글자로 잇는다).
- 함수 유니크 인덱스 `running`: `RUNNING` 인 줄은 하나뿐이다. 작업과 버튼이 겹치면 나중 것이 막힌다(409 `IMPORT_RUNNING`).
- 등록아이디: 버튼이면 누른 관리자의 사번, 작업이면 `SYSTEM`. 작업인지 버튼인지는 이것으로 가른다.
- 수는 끝날 때 채운다. 실패하면 그때까지 바꾼 것을 모두 되돌리고(한 트랜잭션), 수는 NULL로 둔다. 첨부파일 받기 · 추출은 트랜잭션이 끝난 뒤 따로 돈다(2절 5번).
- 찾기용 인덱스 `created_at`: 마지막으로 불러온 때 · 기록 목록.

### 3.10 `experienced_applicant_import_result` — 경력 불러오기 결과(지원자별)

불러오기 한 번 × 뷰에 있던 지원자 한 명. 새로 받았는지, 우리 쪽에 이미 있어 건너뛰었는지 남긴다(2026-12-05 사용자 "우리 쪽에 정보가 있는 사람들은 받아오면 안 되니까 그거에 대한 기록이 있으면 좋을 것 같아").

| 칸 | 형식 | NULL | 기본값 | 뜻 | 원본 항목 |
|---|---|---|---|---|---|
| `import_id` | VARCHAR2(20 CHAR) | N |  | 어느 불러오기인가 → `experienced_applicant_import.import_id` | - |
| `applicant_number` | VARCHAR2(20 CHAR) | N |  | 지원자ID. 채용 시스템이 지원 한 건마다 새로 만든다(같은 사람이 다시 지원해도 새 ID. 2026-12-05 사용자) | 지원자ID |
| `result_code` | VARCHAR2(20 CHAR) | N |  | 결과 `NEW`(새로 받음) · `EXISTS`(우리 쪽에 이미 있어 건너뜀) | - |
| `applicant_name` | VARCHAR2(50 CHAR) | Y |  | 그때 뷰의 이름. 건너뛴 지원자도 목록에서 누구인지 보이게 남긴다 | 성명 |
| `applicant_type` | VARCHAR2(30 CHAR) | Y |  | `NEW` 이면 그때 정한 유형 코드(유형이 없으면 NULL). `EXISTS` 이면 NULL | - |
| `is_deleted` | VARCHAR2(1 CHAR) | N | `'N'` | 삭제 유무. `N` = 쓰는 줄, `Y` = 지운 줄. 넣을 때 `N`(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다 | - |
| `created_by` | VARCHAR2(30 CHAR) | N |  | 등록아이디. 넣은 사람의 사번(관리자 · 면접위원). 서버 작업(불러오기 · 자동 생성 · 면접 AI · 메일)이 넣었으면 `SYSTEM` | - |
| `created_at` | TIMESTAMP | N |  | 등록일. 넣은 때 | - |
| `updated_by` | VARCHAR2(30 CHAR) | N |  | 수정아이디. 마지막으로 고친 사람의 사번(작업이면 `SYSTEM`). 처음 넣을 때는 등록아이디와 같다 | - |
| `updated_at` | TIMESTAMP | N |  | 수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 | - |

- 제약:
  - 기본 키 (`import_id`, `applicant_number`)
  - `CHECK (is_deleted IN ('Y', 'N'))`
  - `CHECK (result_code IN ('NEW', 'EXISTS'))`
  - `CHECK (result_code = 'NEW' OR applicant_type IS NULL)`
- 외래 키: `import_id` → `experienced_applicant_import.import_id`.
- 찾기용 인덱스 `applicant_number`: 지원자 한 명이 언제 받혔고 언제 건너뛰어졌는지.
- 유형을 정할 수 없는 새 지원자는 `result_code` = `NEW`, `applicant_type` = NULL 이다(불러오기 기록의 `untyped_applicant_count` 와 같다).
- 결과 코드는 프로그램이 값을 보고 화면에 나누어 보이므로 `CHECK` 를 둔다.

### 3.11 `experienced_interview_schedule` — 경력 면접 일정 **(임시)**

채용 면접 시스템의 뷰가 준 면접 한 건. 지원자 정보와 같은 불러오기에서 받고 화면에서는 보기만 한다(2026-12-05 사용자. 내부에서 보고 다시 고칠 수 있다). 원본: (면접 일정 뷰).

| 칸 | 형식 | NULL | 기본값 | 뜻 | 원본 항목 |
|---|---|---|---|---|---|
| `interview_id` | VARCHAR2(20 CHAR) | N |  | 면접 키. 우리가 만든다. 화면 주소 · Agent 연결 · 면접 방 · 메모 · 평가 · 리포트 · 메일이 이 키를 쓴다(2026-12-05 사용자 "면접 키값을 우리가 만들어 사용하고 채용면접시스템에서 주는 건 기록용으로"). `EIV` + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리. 예 `EIV2026120500000001`. 시퀀스 `experienced_sequence` | - |
| `schedule_number` | VARCHAR2(30 CHAR) | N |  | 채용 면접 시스템의 면접ID. 기록용. 다시 불러올 때 같은 면접을 찾는 데만 쓴다 | 면접ID |
| `applicant_number` | VARCHAR2(20 CHAR) | N |  | 지원자ID. 채용 시스템이 지원 한 건마다 새로 만든다(같은 사람이 다시 지원해도 새 ID. 2026-12-05 사용자) | 지원자ID |
| `interview_kind_code` | VARCHAR2(30 CHAR) | N |  | 면접 종류 코드. 경력 에이전트의 면접 종류 코드(`agent.interview_kind_code`)와 견준다 | 면접 종류 |
| `start_at` | TIMESTAMP | N |  | 시작 시각(면접일 포함) | 시작 시각 |
| `end_at` | TIMESTAMP | Y |  | 끝 시각(이 시각은 포함하지 않음) | 끝 시각 |
| `place_name` | VARCHAR2(100 CHAR) | Y |  | 장소 | 장소 |
| `agent_id` | VARCHAR2(20 CHAR) | Y |  | 맞춘 에이전트 → `agent.agent_id`. 지원자의 유형 + 면접 종류 코드로 찾는다. 맞추지 못했으면 NULL | - |
| `match_status` | VARCHAR2(20 CHAR) | N |  | 맞춘 결과 `MATCHED`(맞춤) · `DUPLICATE`(같은 지원자의 같은 면접 종류가 이미 있음) · `UNKNOWN_KIND`(그 유형에 없는 면접 종류) · `NO_TYPE`(지원자의 유형을 정하지 못함) · `NO_APPLICANT`(기본사항에 없는 지원자) | - |
| `is_deleted` | VARCHAR2(1 CHAR) | N | `'N'` | 삭제 유무. `N` = 쓰는 줄, `Y` = 지운 줄. 넣을 때 `N`(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다 | - |
| `created_by` | VARCHAR2(30 CHAR) | N |  | 등록아이디. 넣은 사람의 사번(관리자 · 면접위원). 서버 작업(불러오기 · 자동 생성 · 면접 AI · 메일)이 넣었으면 `SYSTEM` | - |
| `created_at` | TIMESTAMP | N |  | 등록일. 넣은 때 | - |
| `updated_by` | VARCHAR2(30 CHAR) | N |  | 수정아이디. 마지막으로 고친 사람의 사번(작업이면 `SYSTEM`). 처음 넣을 때는 등록아이디와 같다 | - |
| `updated_at` | TIMESTAMP | N |  | 수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 | - |

- 제약:
  - 기본 키 (`interview_id`)
  - `CHECK (is_deleted IN ('Y', 'N'))`
  - `CHECK (REGEXP_LIKE(interview_id, '^EIV[0-9]{16}$'))`
  - `CHECK (match_status IN ('MATCHED', 'DUPLICATE', 'UNKNOWN_KIND', 'NO_TYPE', 'NO_APPLICANT'))`
  - `CHECK ((match_status = 'MATCHED' AND agent_id IS NOT NULL) OR (match_status <> 'MATCHED' AND agent_id IS NULL))`
  - `CHECK (end_at IS NULL OR end_at > start_at)`
- ID 매기기: `'EIV' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(experienced_sequence.NEXTVAL, 8, '0')`.
- 외래 키: `agent_id` → `agent.agent_id`.
- 유니크 인덱스 `source`: 채용 면접 시스템의 면접ID는 겹치지 않는다(지운 줄 포함. 다시 오면 그 줄을 되살린다).
- 함수 유니크 인덱스 `matched`: 지원자 한 명의 한 면접 종류에는 맞춘 일정이 하나뿐이다(둘째부터는 `DUPLICATE`).
- 찾기용 인덱스: `applicant_number`(지원자 팝업), `start_at`(날짜별 일정), `agent_id`(외래 키 칸. 에이전트를 지울 때 "쓰인 곳"을 센다).
- "면접 종류 확인 필요" 알림: `UNKNOWN_KIND` 와 함께, 맞췄지만 그 에이전트가 사용 여부 `N` 이고 켠 적이 없는 일정도 알린다. 저장하지 않고 읽을 때 정한다(2026-12-03 목업과 같다).
- "일정이 없는 지원자"는 이 표에 맞춘 줄이 없는 경력 지원자다. 저장하지 않고 읽을 때 센다.

### 3.12 `experienced_interview_schedule_interviewer` — 경력 면접 일정 × 면접위원 **(임시)**

경력 면접 한 건에 들어가는 면접위원 한 명. 원본: (면접 일정 뷰).

| 칸 | 형식 | NULL | 기본값 | 뜻 | 원본 항목 |
|---|---|---|---|---|---|
| `interview_id` | VARCHAR2(20 CHAR) | N |  | 어느 면접인가 → `experienced_interview_schedule.interview_id` | 면접ID |
| `employee_number` | VARCHAR2(30 CHAR) | N |  | 면접위원 사번. 이름 · 부서는 저장하지 않고 사용자 표에서 찾는다(없으면 `-`) | 사번 |
| `knox_id` | VARCHAR2(50 CHAR) | Y |  | 녹스아이디 | 녹스아이디 |
| `is_deleted` | VARCHAR2(1 CHAR) | N | `'N'` | 삭제 유무. `N` = 쓰는 줄, `Y` = 지운 줄. 넣을 때 `N`(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다 | - |
| `created_by` | VARCHAR2(30 CHAR) | N |  | 등록아이디. 넣은 사람의 사번(관리자 · 면접위원). 서버 작업(불러오기 · 자동 생성 · 면접 AI · 메일)이 넣었으면 `SYSTEM` | - |
| `created_at` | TIMESTAMP | N |  | 등록일. 넣은 때 | - |
| `updated_by` | VARCHAR2(30 CHAR) | N |  | 수정아이디. 마지막으로 고친 사람의 사번(작업이면 `SYSTEM`). 처음 넣을 때는 등록아이디와 같다 | - |
| `updated_at` | TIMESTAMP | N |  | 수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 | - |

- 제약:
  - 기본 키 (`interview_id`, `employee_number`)
  - `CHECK (is_deleted IN ('Y', 'N'))`
- 외래 키: `interview_id` → `experienced_interview_schedule.interview_id`.
- 찾기용 인덱스 `employee_number`: 면접위원의 "내 경력 면접" 목록.
- 불러올 때 그 일정의 줄을 실제로 지우고 새로 넣는다.

### 3.13 `experienced_pre_interview_report` — 경력 사전 리포트

경력 지원자 한 명의 사전 리포트를 한 번 만든 것. 다시 만들면 새 줄, 다시 시도하면 같은 줄을 고친다(2절 9번).

| 칸 | 형식 | NULL | 기본값 | 뜻 | 원본 항목 |
|---|---|---|---|---|---|
| `pre_interview_report_id` | VARCHAR2(20 CHAR) | N |  | 사전 리포트 ID. `EPR` + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리. 예 `EPR2026120500000001`. 시퀀스 `experienced_sequence` | - |
| `applicant_number` | VARCHAR2(20 CHAR) | N |  | 지원자ID. 채용 시스템이 지원 한 건마다 새로 만든다(같은 사람이 다시 지원해도 새 ID. 2026-12-05 사용자) | 지원자ID |
| `generation_status` | VARCHAR2(20 CHAR) | N |  | 상태 `RUNNING`(만드는 중) · `RETRY`(다시 시도 기다림) · `SUCCEEDED`(만들어짐) · `FAILED`(실패) | - |
| `attempt_count` | NUMBER(2) | N |  | 이 한 번 만들기에 시도한 횟수. 시작할 때 1, 다시 시도할 때마다 1씩 는다. 최대는 서버 설정(임시 3번) | - |
| `last_attempted_at` | TIMESTAMP | N |  | 마지막으로 시도를 시작한 때 | - |
| `next_attempt_at` | TIMESTAMP | Y |  | 다음에 다시 시도할 때. `RETRY` 일 때만 | - |
| `content` | CLOB | Y |  | 사전 리포트 전체(JSON 하나. 모양은 신입과 같다). 다 만들기 전 · 실패는 NULL | - |
| `failure_reason` | VARCHAR2(1000 CHAR) | Y |  | 실패 까닭. 질문 묶음은 개수 부족의 까닭도 적는다 | - |
| `ai_model_name` | VARCHAR2(100 CHAR) | Y |  | 만들 때 쓴 AI 모델 이름 | - |
| `prompt_version` | VARCHAR2(30 CHAR) | Y |  | 만들 때 쓴 지시문 판(서버가 정한 글자, `common-report-v1`. 2026-12-15 더함). 그 전에 만든 줄은 NULL | - |
| `creation_cause` | VARCHAR2(30 CHAR) | N |  | 만든 까닭 `FIRST`(처음) · `ATTACHMENT_CHANGED`(다시 추출해 첨부파일이 바뀜, 자동) · `MANUAL`(사람이 다시 만들기를 누름) | - |
| `is_current` | VARCHAR2(1 CHAR) | N |  | 지금 쓰는 줄인가. 다 만든 줄만 `Y` | - |
| `generated_at` | TIMESTAMP | Y |  | 다 만든 때 | - |
| `is_deleted` | VARCHAR2(1 CHAR) | N | `'N'` | 삭제 유무. `N` = 쓰는 줄, `Y` = 지운 줄. 넣을 때 `N`(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다 | - |
| `created_by` | VARCHAR2(30 CHAR) | N |  | 등록아이디. 넣은 사람의 사번(관리자 · 면접위원). 서버 작업(불러오기 · 자동 생성 · 면접 AI · 메일)이 넣었으면 `SYSTEM` | - |
| `created_at` | TIMESTAMP | N |  | 등록일. 넣은 때 | - |
| `updated_by` | VARCHAR2(30 CHAR) | N |  | 수정아이디. 마지막으로 고친 사람의 사번(작업이면 `SYSTEM`). 처음 넣을 때는 등록아이디와 같다 | - |
| `updated_at` | TIMESTAMP | N |  | 수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 | - |

- 제약:
  - 기본 키 (`pre_interview_report_id`)
  - `CHECK (is_deleted IN ('Y', 'N'))`
  - `CHECK (REGEXP_LIKE(pre_interview_report_id, '^EPR[0-9]{16}$'))`
  - `CHECK (generation_status IN ('RUNNING', 'RETRY', 'SUCCEEDED', 'FAILED'))`
  - `CHECK ((generation_status = 'RETRY' AND next_attempt_at IS NOT NULL) OR (generation_status <> 'RETRY' AND next_attempt_at IS NULL))`
  - `CHECK (is_current = 'N' OR generation_status = 'SUCCEEDED')`
  - `CHECK (attempt_count >= 1)`
  - `CHECK (creation_cause IN ('FIRST', 'ATTACHMENT_CHANGED', 'MANUAL'))`
  - `CHECK (is_current IN ('Y', 'N'))`
- ID 매기기: `'EPR' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(experienced_sequence.NEXTVAL, 8, '0')`.
- 외래 키: 없음(기본사항과는 지원자ID 글자로 잇는다).
- 함수 유니크 인덱스 `current`: 지금 쓰는 줄은 지원자마다 하나.
- 찾기용 인덱스: `applicant_number`(지원자의 리포트), (`generation_status`, `next_attempt_at`)(다시 시도할 줄).

### 3.14 `experienced_pre_interview_report_attachment` — 경력 사전 리포트 × 첨부파일

사전 리포트 하나가 첨부파일 하나를 어떻게 썼는지. 사전 리포트를 만들기 시작할 때 그 지원자의 첨부파일마다 한 줄씩 넣는다.

| 칸 | 형식 | NULL | 기본값 | 뜻 | 원본 항목 |
|---|---|---|---|---|---|
| `pre_interview_report_id` | VARCHAR2(20 CHAR) | N |  | 어느 사전 리포트인가 → `experienced_pre_interview_report.pre_interview_report_id` | - |
| `attachment_id` | VARCHAR2(20 CHAR) | N |  | 어느 첨부파일인가 → `experienced_applicant_attachment.attachment_id`. 첨부파일은 지움 표시만 하므로 비지 않는다 | - |
| `file_name` | VARCHAR2(255 CHAR) | N |  | 그때의 파일명 | - |
| `usage_status` | VARCHAR2(20 CHAR) | N |  | 어떻게 썼나 `USED`(썼다) · `FAILED`(추출 실패라 뺌) · `LOW`(글자 적음이라 뺌) · `DOWNLOAD_FAILED`(받지 못해 뺌) | - |
| `used_extraction_round` | NUMBER(5) | Y |  | 쓴 추출 회차. 쓰지 못했으면 NULL | - |
| `is_deleted` | VARCHAR2(1 CHAR) | N | `'N'` | 삭제 유무. `N` = 쓰는 줄, `Y` = 지운 줄. 넣을 때 `N`(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다 | - |
| `created_by` | VARCHAR2(30 CHAR) | N |  | 등록아이디. 넣은 사람의 사번(관리자 · 면접위원). 서버 작업(불러오기 · 자동 생성 · 면접 AI · 메일)이 넣었으면 `SYSTEM` | - |
| `created_at` | TIMESTAMP | N |  | 등록일. 넣은 때 | - |
| `updated_by` | VARCHAR2(30 CHAR) | N |  | 수정아이디. 마지막으로 고친 사람의 사번(작업이면 `SYSTEM`). 처음 넣을 때는 등록아이디와 같다 | - |
| `updated_at` | TIMESTAMP | N |  | 수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 | - |

- 제약:
  - 기본 키 (`pre_interview_report_id`, `attachment_id`)
  - `CHECK (is_deleted IN ('Y', 'N'))`
  - `CHECK (usage_status IN ('USED', 'FAILED', 'LOW', 'DOWNLOAD_FAILED'))`
  - `CHECK ((usage_status = 'USED' AND used_extraction_round IS NOT NULL) OR (usage_status <> 'USED' AND used_extraction_round IS NULL))`
- 외래 키: `pre_interview_report_id` → `experienced_pre_interview_report.pre_interview_report_id`, `attachment_id` → `experienced_applicant_attachment.attachment_id`.
- 찾기용 인덱스 `attachment_id`: 외래 키 칸. 기본 키가 사전 리포트로 시작하므로 리포트로 찾는 인덱스는 따로 두지 않는다.
- `../20261201/` 3.44는 첨부파일이 실제로 지워져 NULL이 될 수 있어 번호 키를 두었다. 새 구상은 지움 표시만 하므로 (리포트, 첨부파일)을 기본 키로 쓴다.

### 3.14.1 `experienced_interview_kind_report` — 경력 면접 종류별 리포트 (2026-12-15 더함)

경력 지원자 한 명 × 면접 종류(에이전트) 하나의 면접 종류별 리포트를 한 번 만든 것(사용자 결정: 경력도 신입과 같은 구조. 신입 `new_grad_interview_kind_report` 와 같다).
만드는 순서는 공통 사전 리포트(3.13) → 이 리포트(질문 유형마다 요약 한 칸 + 확인할 점 하나, 3.14.2) → 질문 묶음(확인할 점 하나에서 질문 하나)이다.
기본 질문을 만들 때 함께 만든다: 그 면접 종류의 것이 없거나, 공통 사전 리포트를 새로 만드는 중일 때(처음 · 다시 추출 · 사전 리포트만 다시 만들기). 질문만 다시 만들 때는 지금 것을 그대로 쓴다.
다시 만들면 새 줄, 다시 시도하면 같은 줄을 고친다. 끝내 실패하면 질문은 확인할 점 없이 앞의 방식으로 만든다.

| 칸 | 형식 | NULL | 기본값 | 뜻 | 원본 항목 |
|---|---|---|---|---|---|
| `kind_report_id` | VARCHAR2(20 CHAR) | N |  | 면접 종류별 리포트 ID. `EKR` + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리. 예 `EKR2026121500000001`. 시퀀스 `experienced_sequence` | - |
| `applicant_number` | VARCHAR2(20 CHAR) | N |  | 지원자ID | 지원자ID |
| `agent_id` | VARCHAR2(20 CHAR) | N |  | 면접 종류 → `agent.agent_id` | - |
| `pre_interview_report_id` | VARCHAR2(20 CHAR) | Y |  | 만들 때 쓴 사전 리포트(공통 부분) → `experienced_pre_interview_report.pre_interview_report_id`. 없었거나 실패했으면 NULL | - |
| `generation_status` | VARCHAR2(20 CHAR) | N |  | 상태(3.13 과 같다). 요약과 확인할 점이 모두 끝나야 `SUCCEEDED` | - |
| `attempt_count` | NUMBER(2) | N | `1` | 시도 횟수(3.13 과 같다) | - |
| `last_attempted_at` | TIMESTAMP | N |  | 마지막으로 시도를 시작한 때 | - |
| `next_attempt_at` | TIMESTAMP | Y |  | 다음에 다시 시도할 때. `RETRY` 일 때만 | - |
| `failure_reason` | VARCHAR2(1000 CHAR) | Y |  | 실패 까닭 | - |
| `ai_model_name` | VARCHAR2(100 CHAR) | Y |  | 만들 때 쓴 AI 모델 이름 | - |
| `prompt_version` | VARCHAR2(30 CHAR) | Y |  | 만들 때 쓴 지시문 판(서버가 정한 글자, `kind-report-v1`) | - |
| `creation_cause` | VARCHAR2(30 CHAR) | N |  | 만든 까닭 `FIRST` · `ATTACHMENT_CHANGED` · `MANUAL`(질문 묶음과 같은 값. 처음 만들면 늘 `FIRST`) | - |
| `is_current` | VARCHAR2(1 CHAR) | N | `'N'` | 지금 쓰는 줄인가. 다 만든 줄만 `Y`. (지원자ID, 에이전트)마다 하나 | - |
| `generated_at` | TIMESTAMP | Y |  | 다 만든 때 | - |
| `is_deleted` | VARCHAR2(1 CHAR) | N | `'N'` | 삭제 유무. `N` = 쓰는 줄, `Y` = 지운 줄. 넣을 때 `N`(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다 | - |
| `created_by` | VARCHAR2(30 CHAR) | N |  | 등록아이디. 넣은 사람의 사번(관리자 · 면접위원). 서버 작업(불러오기 · 자동 생성 · 면접 AI · 메일)이 넣었으면 `SYSTEM` | - |
| `created_at` | TIMESTAMP | N |  | 등록일. 넣은 때 | - |
| `updated_by` | VARCHAR2(30 CHAR) | N |  | 수정아이디. 마지막으로 고친 사람의 사번(작업이면 `SYSTEM`). 처음 넣을 때는 등록아이디와 같다 | - |
| `updated_at` | TIMESTAMP | N |  | 수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 | - |

- 제약: 기본 키 (`kind_report_id`), `CHECK` 는 3.13 과 같은 것(ID 모양 `^EKR[0-9]{16}$`).
- ID 매기기: `'EKR' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(experienced_sequence.NEXTVAL, 8, '0')`.
- 외래 키: `agent_id` → `agent.agent_id`, `pre_interview_report_id` → `experienced_pre_interview_report.pre_interview_report_id`.
- 함수 유니크 인덱스 `current`: 지금 쓰는 줄은 (지원자ID, 에이전트)마다 하나.
- 찾기용 인덱스: `applicant_number`, `agent_id`, `pre_interview_report_id`, (`generation_status`, `next_attempt_at`).
- 신입과 다른 점: 채용 시즌 칸이 없고, "다시 만들 것"(`needs_regeneration`) 칸이 없다(경력은 첨부파일이 바뀌면 바로 다시 만든다).

### 3.14.2 `experienced_check_point` — 경력 면접 종류별 요약과 확인할 점 (2026-12-15 더함)

면접 종류별 리포트(3.14.1)의 한 칸: 질문 유형 하나의 요약(지원자 정보에 적힌 사실)과 확인할 점(면접에서 물어 확인할 것). 신입 `new_grad_check_point` 와 같다.
리포트가 다 만들어질 때 한꺼번에 넣는다. 질문은 확인할 점 하나에서 하나를 만들고 이 줄을 가리킨다(`experienced_question.check_point_id`).

| 칸 | 형식 | NULL | 기본값 | 뜻 | 원본 항목 |
|---|---|---|---|---|---|
| `check_point_id` | VARCHAR2(20 CHAR) | N |  | 확인할 점 ID. `ECP` + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리. 시퀀스 `question_sequence` | - |
| `kind_report_id` | VARCHAR2(20 CHAR) | N |  | 어느 면접 종류별 리포트의 칸인가 → `experienced_interview_kind_report.kind_report_id` | - |
| `sequence_number` | NUMBER(3) | N |  | 리포트 안의 순서(질문 유형의 순서, 1부터) | - |
| `question_type_id` | VARCHAR2(20 CHAR) | N |  | 어느 질문 유형의 칸인가 → `question_type.question_type_id`. 리포트마다 질문 유형 하나에 하나 | - |
| `question_type_name` | VARCHAR2(100 CHAR) | N |  | 만든 때의 질문 유형 이름 | - |
| `summary` | VARCHAR2(1000 CHAR) | N |  | 요약: 이 질문 유형과 관계있는, 지원자 정보에 적힌 사실 1 ~ 2문장 | - |
| `sources` | VARCHAR2(500 CHAR) | Y |  | 요약의 근거가 된 지원자 정보 항목 이름을 쉼표로 이은 것 | - |
| `title` | VARCHAR2(200 CHAR) | Y |  | 확인할 점의 제목. 만들지 못했으면 NULL | - |
| `content` | VARCHAR2(1000 CHAR) | Y |  | 확인할 점의 설명: 무엇을 물어 확인할지. 제목과 함께 차거나 함께 빈다 | - |
| `is_deleted` | VARCHAR2(1 CHAR) | N | `'N'` | 삭제 유무. `N` = 쓰는 줄, `Y` = 지운 줄. 넣을 때 `N`(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다 | - |
| `created_by` | VARCHAR2(30 CHAR) | N |  | 등록아이디. 넣은 사람의 사번(관리자 · 면접위원). 서버 작업(불러오기 · 자동 생성 · 면접 AI · 메일)이 넣었으면 `SYSTEM` | - |
| `created_at` | TIMESTAMP | N |  | 등록일. 넣은 때 | - |
| `updated_by` | VARCHAR2(30 CHAR) | N |  | 수정아이디. 마지막으로 고친 사람의 사번(작업이면 `SYSTEM`). 처음 넣을 때는 등록아이디와 같다 | - |
| `updated_at` | TIMESTAMP | N |  | 수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 | - |

- 제약: 기본 키 (`check_point_id`), `CHECK (REGEXP_LIKE(check_point_id, '^ECP[0-9]{16}$'))`, `CHECK (sequence_number >= 1)`, `CHECK ((title IS NULL AND content IS NULL) OR (title IS NOT NULL AND content IS NOT NULL))`, 유니크 (`kind_report_id`, `sequence_number`) · (`kind_report_id`, `question_type_id`).
- 외래 키: `kind_report_id` → `experienced_interview_kind_report.kind_report_id`, `question_type_id` → `question_type.question_type_id`.
- 찾기용 인덱스: `question_type_id`.

### 3.15 `experienced_question_set` — 경력 질문 묶음

경력 지원자 한 명 × 면접 종류(에이전트) 하나의 질문을 한 번 만든 것. 기본 묶음과 페르소나 묶음은 `default_question_set_id` 로 가른다(NULL = 기본 묶음, 값이 있으면 페르소나 묶음). 면접 일정이 맞춰진 면접 종류만 만든다(2026-12-05 사용자).

- **(2026-12-15 E4-3) 만든 쪽 칸 `creator_kind` 를 없앴다**(신입과 같다): 면접위원 묶음을 없애 기본 · 페르소나 묶음만 남아 `default_question_set_id` 로 가를 수 있다. check_3 을 지우고, check_14 는 `default_question_set_id IS NULL OR persona_id IS NOT NULL`, 지금 쓰는 묶음 인덱스의 끝은 (`default_question_set_id` 가 있으면 `persona_id`, 아니면 `-`)다. 이 아래의 `creator_kind` 이야기는 지난 기록이다.

- **(2026-12-15 E4-2) 면접위원 묶음을 없앴다**(사용자 "줄 지우고 칸도 없앰". 신입과 같다. 면접위원의 경력 질문 다시 만들기를 E4-1 에서 없앤 뒤): `INTERVIEWER` 줄과 그 질문 · 물었음 표시를 지우고, `interviewer_employee_number` 칸과 check_4 를 없앴다. 그 질문을 가리키던 면접 방 기록(받아 적은 말 · 꼬리 질문 추천)은 옮겨 적은 원래 질문으로 다시 잇고, 이을 곳이 없으면 비운다(추천한 예상 꼬리 질문이면 그 추천과 채택 · 물었음을 지운다). check_3 은 `('DEFAULT', 'PERSONA')`, 지금 쓰는 묶음 인덱스에서 면접위원 사번 칸을 뺐다. 이 아래 · 2절의 면접위원 묶음 이야기는 지난 기록이다.

| 칸 | 형식 | NULL | 기본값 | 뜻 | 원본 항목 |
|---|---|---|---|---|---|
| `question_set_id` | VARCHAR2(20 CHAR) | N |  | 질문 묶음 ID. `EQS` + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리. 예 `EQS2026120500000001`. 시퀀스 `question_sequence` | - |
| `applicant_number` | VARCHAR2(20 CHAR) | N |  | 지원자ID. 채용 시스템이 지원 한 건마다 새로 만든다(같은 사람이 다시 지원해도 새 ID. 2026-12-05 사용자) | 지원자ID |
| `agent_id` | VARCHAR2(20 CHAR) | N |  | 어느 에이전트(유형 × 면접 종류)의 질문인가 → `agent.agent_id`. 면접은 (지원자ID, 에이전트)로 맞춘 일정에서 찾는다 | - |
| `default_question_set_id` | VARCHAR2(20 CHAR) | Y |  | 페르소나 묶음이 말투를 바꾼 기본 묶음 → `experienced_question_set.question_set_id`(2026-12-15). 페르소나 묶음만 채운다. `CHECK (default_question_set_id IS NULL OR persona_id IS NOT NULL)`, 외래 키 · 찾기용 인덱스 | - |
| `pre_interview_report_id` | VARCHAR2(20 CHAR) | Y |  | 만들 때 쓴 사전 리포트 → `experienced_pre_interview_report.pre_interview_report_id`. 리포트가 실패했으면 NULL | - |
| `kind_report_id` | VARCHAR2(20 CHAR) | Y |  | 만들 때 쓴 면접 종류별 리포트 → `experienced_interview_kind_report.kind_report_id`. 없었거나 실패했으면 NULL(확인할 점 없이 만든 질문. 2026-12-15 더함) | - |
| `regeneration_scope` | VARCHAR2(20 CHAR) | N |  | 만든 범위 `ALL`(전체) · `SELECTED`(고른 질문만) | - |
| `base_question_set_id` | VARCHAR2(20 CHAR) | Y |  | 고른 질문만 다시 만들 때 바탕 묶음 → `experienced_question_set.question_set_id`. `ALL` 이면 NULL | - |
| `target_question_count` | NUMBER(2) | N |  | 목표 질문 수(1~10). 질문 준비의 최대 질문 수를 옮겨 적는다 | - |
| `generation_result` | VARCHAR2(20 CHAR) | N |  | 상태 · 결과 `RUNNING` · `RETRY` · `OK`(정상) · `SHORT`(개수 부족) · `FALLBACK`(대체 질문) · `FAILED`. 코드 그룹 `QUESTION_RESULT` | - |
| `attempt_count` | NUMBER(2) | N |  | 이 한 번 만들기에 시도한 횟수. 시작할 때 1, 다시 시도할 때마다 1씩 는다. 최대는 서버 설정(임시 3번) | - |
| `last_attempted_at` | TIMESTAMP | N |  | 마지막으로 시도를 시작한 때 | - |
| `next_attempt_at` | TIMESTAMP | Y |  | 다음에 다시 시도할 때. `RETRY` 일 때만 | - |
| `failure_reason` | VARCHAR2(1000 CHAR) | Y |  | 실패 까닭. 질문 묶음은 개수 부족의 까닭도 적는다 | - |
| `ai_model_name` | VARCHAR2(100 CHAR) | Y |  | 만들 때 쓴 AI 모델 이름 | - |
| `prompt_version` | VARCHAR2(30 CHAR) | Y |  | 만들 때 쓴 지시문 판(서버가 정한 글자, `questions-v1`. 2026-12-15 더함). 그 전에 만든 줄은 NULL | - |
| `creation_cause` | VARCHAR2(30 CHAR) | N |  | 만든 까닭 `FIRST`(처음) · `ATTACHMENT_CHANGED`(다시 추출해 첨부파일이 바뀜, 자동) · `MANUAL`(사람이 다시 만들기를 누름) | - |
| `is_current` | VARCHAR2(1 CHAR) | N |  | 지금 쓰는 줄인가. 다 만든 줄만 `Y` | - |
| `generated_at` | TIMESTAMP | Y |  | 다 만든 때 | - |
| `is_deleted` | VARCHAR2(1 CHAR) | N | `'N'` | 삭제 유무. `N` = 쓰는 줄, `Y` = 지운 줄. 넣을 때 `N`(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다 | - |
| `created_by` | VARCHAR2(30 CHAR) | N |  | 등록아이디. 넣은 사람의 사번(관리자 · 면접위원). 서버 작업(불러오기 · 자동 생성 · 면접 AI · 메일)이 넣었으면 `SYSTEM` | - |
| `created_at` | TIMESTAMP | N |  | 등록일. 넣은 때 | - |
| `updated_by` | VARCHAR2(30 CHAR) | N |  | 수정아이디. 마지막으로 고친 사람의 사번(작업이면 `SYSTEM`). 처음 넣을 때는 등록아이디와 같다 | - |
| `updated_at` | TIMESTAMP | N |  | 수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 | - |

- 제약:
  - 기본 키 (`question_set_id`)
  - `CHECK (is_deleted IN ('Y', 'N'))`
  - `CHECK (REGEXP_LIKE(question_set_id, '^EQS[0-9]{16}$'))`
  - `CHECK (regeneration_scope IN ('ALL', 'SELECTED'))`
  - `CHECK ((regeneration_scope = 'ALL' AND base_question_set_id IS NULL) OR (regeneration_scope = 'SELECTED' AND base_question_set_id IS NOT NULL))`
  - `CHECK (target_question_count BETWEEN 1 AND 10)`
  - `CHECK (generation_result IN ('RUNNING', 'RETRY', 'OK', 'SHORT', 'FALLBACK', 'FAILED'))`
  - `CHECK ((generation_result = 'RETRY' AND next_attempt_at IS NOT NULL) OR (generation_result <> 'RETRY' AND next_attempt_at IS NULL))`
  - `CHECK (is_current = 'N' OR generation_result IN ('OK', 'SHORT', 'FALLBACK'))`
  - `CHECK (attempt_count >= 1)`
  - `CHECK (creation_cause IN ('FIRST', 'ATTACHMENT_CHANGED', 'MANUAL'))`
  - `CHECK (is_current IN ('Y', 'N'))`
- ID 매기기: `'EQS' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(question_sequence.NEXTVAL, 8, '0')`.
- 외래 키: `agent_id` → `agent.agent_id`, `pre_interview_report_id` → `experienced_pre_interview_report.pre_interview_report_id`, `kind_report_id` → `experienced_interview_kind_report.kind_report_id`(찾기용 인덱스도 둔다), `base_question_set_id` → `experienced_question_set.question_set_id`.
- 함수 유니크 인덱스 `current`: 지금 쓰는 묶음은 (지원자ID, 에이전트, 페르소나 묶음의 페르소나)마다 하나(페르소나 묶음이 아니면 페르소나 자리를 `-` 로 센다. 2026-12-15. 같은 날 면접위원 사번 자리를 뺐다).
- 페르소나 묶음(2026-12-15. 신입과 같다): 기본 묶음이 지금 쓰는 줄이 되면 사용 중인 페르소나마다 말투만 바꾼 묶음을 만든다. 기본 묶음은 페르소나 없이 만든다. 불러오기 때 빠진 페르소나 묶음을 채운다.
- 찾기용 인덱스: (`applicant_number`, `agent_id`) 면접의 묶음, `agent_id`(에이전트를 지울 때 쓰였는지), (`generation_result`, `next_attempt_at`) 다시 시도할 줄, 외래 키 칸 둘.
- 면접위원 묶음은 늘 고른 질문만(`SELECTED`)이다(`CHECK`). 페르소나는 묶음이 아니라 질문 줄(3.16)에 둔다(신입과 같다) (결정, 2026-12-09 사용자 "권장안대로 수정해줘").
- 면접위원 묶음의 "기본 질문이 새로 만들어졌다" 표시는 저장하지 않는다. 그 면접의 지금 쓰는 기본 묶음이 면접위원 묶음보다 늦게 만들어졌으면 보인다(2절 9번).

### 3.16 `experienced_question` — 경력 면접 질문

질문 묶음 안의 질문 하나. 예상 꼬리 질문도 이 표에 두고 위 질문을 가리킨다. 결과가 나올 때 묶음의 상태와 한 트랜잭션에서 한꺼번에 넣는다. 받아 적은 말 · 꼬리 질문 추천 · 물었음 표시가 이 ID를 가리킨다.

| 칸 | 형식 | NULL | 기본값 | 뜻 | 원본 항목 |
|---|---|---|---|---|---|
| `question_id` | VARCHAR2(20 CHAR) | N |  | 질문 ID. `EQI` + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리. 예 `EQI2026120500000001`. 시퀀스 `question_sequence` | - |
| `question_set_id` | VARCHAR2(20 CHAR) | N |  | 어느 묶음의 질문인가 → `experienced_question_set.question_set_id` | - |
| `parent_question_id` | VARCHAR2(20 CHAR) | Y |  | 예상 꼬리 질문이면 위 질문 → `experienced_question.question_id`. 준비된 질문은 NULL | - |
| `question_type_id` | VARCHAR2(20 CHAR) | Y |  | 어느 질문 유형으로 만들었나 → `question_type.question_type_id`. 예상 꼬리 질문 · 질문 유형 없이 만든 질문은 NULL | - |
| `question_type_name` | VARCHAR2(100 CHAR) | Y |  | 만든 때의 질문 유형 이름 | - |
| `question_type_priority` | NUMBER(10) | Y |  | 만든 때의 질문 유형 우선순위 | - |
| `copied_from_question_id` | VARCHAR2(20 CHAR) | Y |  | 고른 질문만 다시 만들 때 바탕 묶음에서 옮겨 적은 줄 → `experienced_question.question_id` | - |
| `default_question_id` | VARCHAR2(20 CHAR) | Y |  | 페르소나 묶음의 줄이면 짝인 기본 묶음의 줄 → `experienced_question.question_id`(2026-12-15). 순서 · 유형 · 확인할 점은 그 줄과 같고 글만 다르다. `CHECK (default_question_id IS NULL OR default_question_id <> question_id)`, 외래 키 · 찾기용 인덱스 | - |
| `check_point_id` | VARCHAR2(20 CHAR) | Y |  | 바탕 확인할 점 → `experienced_check_point.check_point_id`. 확인할 점에서 만든 준비된 질문만 채운다(꼬리 질문 · 대체 질문은 NULL. 옮겨 적은 줄은 바탕 줄의 값. 2026-12-15 더함). `CHECK (check_point_id IS NULL OR (parent_question_id IS NULL AND is_fallback = 'N'))`, 외래 키 · 찾기용 인덱스 | - |
| `persona_id` | VARCHAR2(20 CHAR) | Y |  | 이 줄을 만들 때 쓴 페르소나 → `persona.persona_id`. NULL = 페르소나 없이(기본 묶음의 줄, 페르소나 없이 다시 만든 줄). 옮겨 적은 줄은 바탕 줄의 값을 그대로 옮긴다. 질문과 함께 새로 나온 예상 꼬리 질문에도 같은 페르소나를 적는다 (결정, 2026-12-09 사용자 "권장안대로 수정해줘") | - |
| `generated_question_set_id` | VARCHAR2(20 CHAR) | N |  | 이 줄을 AI가 실제로 만든 묶음 → `experienced_question_set.question_set_id`. 이 묶음에서 만든 줄은 자기 묶음, 옮겨 적은 줄은 바탕 줄의 값을 그대로 옮긴다. 그 묶음이 면접위원 묶음이면 "다시 만든 줄"이고, 예상 꼬리 질문의 값이 위 질문과 다르면 꼬리 질문만 따로 다시 만든 것이다 (결정, 2026-12-09 사용자 "권장안대로 수정해줘") | - |
| `sequence_number` | NUMBER(3) | N |  | 순서. 준비된 질문은 묶음 안, 예상 꼬리 질문은 위 질문 안에서 1부터 | - |
| `question_text` | VARCHAR2(1000 CHAR) | N |  | 질문 글 | - |
| `referenced_information` | VARCHAR2(500 CHAR) | Y |  | 참고한 지원자 정보(예: 근무경력, 첨부파일 이력서) | - |
| `first_question_score` | NUMBER(3) | Y |  | 첫 질문 지수 0 ~ 100. 면접의 첫 질문으로 얼마나 알맞은가(AI가 매김). 확인할 점에서 만든 준비된 질문만, 그 밖에는 NULL(2026-12-15. 신입과 같다). `CHECK (first_question_score IS NULL OR (first_question_score BETWEEN 0 AND 100))` | - |
| `expected_answer_types` | VARCHAR2(400 CHAR) | Y |  | 예상 답변 유형. AI가 쓴 줄들을 줄바꿈으로 잇는다(0 ~ 4줄). 확인할 점에서 만든 준비된 질문만(2026-12-15) | - |
| `evaluation_guide` | VARCHAR2(400 CHAR) | Y |  | 평가 가이드. 답을 볼 기준을 줄바꿈으로 잇는다(0 ~ 4줄). 확인할 점에서 만든 준비된 질문만(2026-12-15) | - |
| `is_fallback` | VARCHAR2(1 CHAR) | N |  | 대체 질문인가 | - |
| `is_deleted` | VARCHAR2(1 CHAR) | N | `'N'` | 삭제 유무. `N` = 쓰는 줄, `Y` = 지운 줄. 넣을 때 `N`(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다 | - |
| `created_by` | VARCHAR2(30 CHAR) | N |  | 등록아이디. 넣은 사람의 사번(관리자 · 면접위원). 서버 작업(불러오기 · 자동 생성 · 면접 AI · 메일)이 넣었으면 `SYSTEM` | - |
| `created_at` | TIMESTAMP | N |  | 등록일. 넣은 때 | - |
| `updated_by` | VARCHAR2(30 CHAR) | N |  | 수정아이디. 마지막으로 고친 사람의 사번(작업이면 `SYSTEM`). 처음 넣을 때는 등록아이디와 같다 | - |
| `updated_at` | TIMESTAMP | N |  | 수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 | - |

- 제약:
  - 기본 키 (`question_id`)
  - `CHECK (is_deleted IN ('Y', 'N'))`
  - `CHECK (REGEXP_LIKE(question_id, '^EQI[0-9]{16}$'))`
  - `CHECK (is_fallback IN ('Y', 'N'))`
  - `CHECK (sequence_number >= 1)`
  - `CHECK (parent_question_id IS NULL OR parent_question_id <> question_id)`
  - `CHECK ((copied_from_question_id IS NULL AND generated_question_set_id = question_set_id) OR (copied_from_question_id IS NOT NULL AND generated_question_set_id <> question_set_id))`
- ID 매기기: `'EQI' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(question_sequence.NEXTVAL, 8, '0')`.
- 외래 키: `question_set_id` → `experienced_question_set.question_set_id`, `parent_question_id` → `experienced_question.question_id`, `copied_from_question_id` → `experienced_question.question_id`, `question_type_id` → `question_type.question_type_id`, `persona_id` → `persona.persona_id`, `generated_question_set_id` → `experienced_question_set.question_set_id`.
- 함수 유니크 인덱스 `order`: 같은 묶음 · 같은 위 질문 안에서 순서가 겹치지 않는다. 묶음으로 찾을 때도 쓰인다.
- 찾기용 인덱스: 외래 키 칸 다섯(`persona_id` 는 페르소나를 지울 때 쓰는지 보기에도 쓴다).
- `CHECK`: 이 묶음에서 만든 줄(`copied_from_question_id` NULL)은 `generated_question_set_id` 가 자기 묶음이고, 옮겨 적은 줄은 다른 묶음이다.
- **질문마다 페르소나 (결정, 2026-12-09 사용자 "권장안대로 수정해줘")**: 면접위원의 다시 만들기는 늘 고른 질문 · 예상 꼬리 질문만이고(`SELECTED`), 한 요청에 페르소나는 하나다(없으면 페르소나 없이). 페르소나는 묶음이 아니라 질문 줄의 `persona_id` 에 남고, 옮겨 적을 때 `persona_id` · `generated_question_set_id` 를 그대로 옮기므로 여러 번 다시 만들어도 앞에서 다시 만든 줄의 페르소나가 남는다. 화면의 배지: 준비된 질문과 예상 꼬리 질문 모두 `generated_question_set_id` 의 묶음이 면접위원 묶음이면 배지를 붙인다(페르소나가 있으면 그 이름 · 색, 없으면 "다시 만듦"). 질문을 페르소나로 다시 만들면 함께 새로 나온 꼬리 질문에도 같은 배지가 붙는다(2026-12-09 사용자 "주 질문 꼬리 질문 모두 페르소나가 적용되어야", 목업 시안 ①). 꼬리 질문의 값이 위 질문과 다른지(따로 다시 만들었는지)는 띠의 "꼬리 질문 n개"(`regen.follows`)를 셀 때만 쓴다. 기본 묶음의 줄은 페르소나가 NULL이다(서버가 지킨다).

### 3.17 `experienced_interview_session` — 경력 면접 방

경력 면접 한 건(면접ID)의 방 하나. 그 면접의 면접위원이 처음 열 때 만든다.

| 칸 | 형식 | NULL | 기본값 | 뜻 | 원본 항목 |
|---|---|---|---|---|---|
| `interview_session_id` | VARCHAR2(20 CHAR) | N |  | 면접 방 ID. `ERM` + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리. 예 `ERM2026120500000001`. 시퀀스 `experienced_sequence` | - |
| `interview_id` | VARCHAR2(20 CHAR) | N |  | 어느 면접의 방인가 → `experienced_interview_schedule.interview_id`(1 : 0..1) | - |
| `session_status` | VARCHAR2(20 CHAR) | N |  | 상태 `CREATED`(열었지만 시작 전) · `LIVE`(진행 중) · `ENDED`(끝남) | - |
| `main_interviewer_employee_number` | VARCHAR2(30 CHAR) | Y |  | 마이크를 맡은 면접위원(메인 면접위원)의 사번. 면접 AI를 쓰지 않거나 정하기 전이면 NULL | - |
| `speech_recognition_model_name` | VARCHAR2(100 CHAR) | Y |  | 받아 적기에 쓴 음성 인식 모델 이름 | - |
| `started_at` | TIMESTAMP | Y |  | 시작한 때 | - |
| `started_by` | VARCHAR2(30 CHAR) | Y |  | 시작을 누른 면접위원의 사번 | - |
| `ended_at` | TIMESTAMP | Y |  | 끝낸 때 | - |
| `ended_by` | VARCHAR2(30 CHAR) | Y |  | 끝내기를 누른 면접위원의 사번 | - |
| `is_deleted` | VARCHAR2(1 CHAR) | N | `'N'` | 삭제 유무. `N` = 쓰는 줄, `Y` = 지운 줄. 넣을 때 `N`(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다 | - |
| `created_by` | VARCHAR2(30 CHAR) | N |  | 등록아이디. 넣은 사람의 사번(관리자 · 면접위원). 서버 작업(불러오기 · 자동 생성 · 면접 AI · 메일)이 넣었으면 `SYSTEM` | - |
| `created_at` | TIMESTAMP | N |  | 등록일. 넣은 때 | - |
| `updated_by` | VARCHAR2(30 CHAR) | N |  | 수정아이디. 마지막으로 고친 사람의 사번(작업이면 `SYSTEM`). 처음 넣을 때는 등록아이디와 같다 | - |
| `updated_at` | TIMESTAMP | N |  | 수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 | - |

- 제약:
  - 기본 키 (`interview_session_id`)
  - `CHECK (is_deleted IN ('Y', 'N'))`
  - `CHECK (REGEXP_LIKE(interview_session_id, '^ERM[0-9]{16}$'))`
  - `CHECK (session_status IN ('CREATED', 'LIVE', 'ENDED'))`
  - `CHECK (started_at IS NOT NULL OR session_status = 'CREATED')`
  - `CHECK (ended_at IS NOT NULL OR session_status <> 'ENDED')`
- ID 매기기: `'ERM' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(experienced_sequence.NEXTVAL, 8, '0')`.
- 외래 키: `interview_id` → `experienced_interview_schedule.interview_id`.
- 함수 유니크 인덱스 `schedule`: 면접 하나에 방 하나.
- 시작은 면접일에만(409 `INTERVIEW_NOT_TODAY`). 시작하면 그 면접의 일정 · 면접위원 · 질문 묶음을 바꾸지 않는다(다시 불러와도, 다시 추출해도).
- 끝내면 AI 리포트 줄을 `PENDING`(또는 `SKIPPED`)으로 넣는다.

### 3.18 `experienced_interview_utterance` — 경력 받아 적은 말

면접 방에서 받아 적은 말 한 토막. 면접 AI를 쓰는 면접에만 생긴다. 보관 기간을 두지 않고 남긴다(2026-12-05 사용자 "추후 필요하면 삭제").

| 칸 | 형식 | NULL | 기본값 | 뜻 | 원본 항목 |
|---|---|---|---|---|---|
| `utterance_id` | VARCHAR2(20 CHAR) | N |  | 받아 적은 말 ID. `EUT` + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리. 예 `EUT2026120500000001`. 시퀀스 `experienced_sequence` | - |
| `interview_session_id` | VARCHAR2(20 CHAR) | N |  | 어느 방의 말인가 → `experienced_interview_session.interview_session_id` | - |
| `transcript_source` | VARCHAR2(10 CHAR) | N | `'LIVE'` | 어느 받아 적기의 결과인가. `LIVE`(면접 중 실시간) · `POST`(면접 뒤 전체 음성을 다시 받아 적음) (결정, 2026-12-05 사용자 "권장대로 하자") | - |
| `sequence_number` | NUMBER(10) | N |  | 방 · 출처 안의 순번(1부터) | - |
| `speaker` | VARCHAR2(20 CHAR) | N |  | 말한 사람 `INTERVIEWER`(면접위원) · `CANDIDATE`(지원자) · `UNKNOWN`(미확인) | - |
| `speaker_method` | VARCHAR2(20 CHAR) | Y |  | 말한 사람을 어떻게 알아냈나 `MANUAL` · `QUESTION_MATCH` · `RULE` · `LLM` · `CHANNEL`. 코드 그룹 `SPEAKER_METHOD`(codes.md 2.31, 2026-12-06) | - |
| `raw_text` | VARCHAR2(1000 CHAR) | N |  | 받아 적은 그대로의 글. 1000자를 넘으면 받아 적는 쪽이 다음 토막으로 나눈다 | - |
| `refined_text` | VARCHAR2(1000 CHAR) | Y |  | 다듬은 글. 다듬기 전이면 NULL | - |
| `start_offset_milliseconds` | NUMBER(10) | Y |  | 방을 시작한 때부터 말이 시작된 때까지(1/1000초) | - |
| `end_offset_milliseconds` | NUMBER(10) | Y |  | 방을 시작한 때부터 말이 끝난 때까지(1/1000초) | - |
| `question_id` | VARCHAR2(20 CHAR) | Y |  | 어느 질문에 대한 말인가 → `experienced_question.question_id`. 모르면 NULL | - |
| `is_deleted` | VARCHAR2(1 CHAR) | N | `'N'` | 삭제 유무. `N` = 쓰는 줄, `Y` = 지운 줄. 넣을 때 `N`(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다 | - |
| `created_by` | VARCHAR2(30 CHAR) | N |  | 등록아이디. 넣은 사람의 사번(관리자 · 면접위원). 서버 작업(불러오기 · 자동 생성 · 면접 AI · 메일)이 넣었으면 `SYSTEM` | - |
| `created_at` | TIMESTAMP | N |  | 등록일. 넣은 때 | - |
| `updated_by` | VARCHAR2(30 CHAR) | N |  | 수정아이디. 마지막으로 고친 사람의 사번(작업이면 `SYSTEM`). 처음 넣을 때는 등록아이디와 같다 | - |
| `updated_at` | TIMESTAMP | N |  | 수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 | - |

- 제약:
  - 기본 키 (`utterance_id`)
  - `CHECK (is_deleted IN ('Y', 'N'))`
  - `CHECK (REGEXP_LIKE(utterance_id, '^EUT[0-9]{16}$'))`
  - `CHECK (transcript_source IN ('LIVE', 'POST'))`
  - `CHECK (speaker IN ('INTERVIEWER', 'CANDIDATE', 'UNKNOWN'))`
  - `CHECK (speaker_method IS NULL OR speaker_method IN ('MANUAL', 'QUESTION_MATCH', 'RULE', 'LLM', 'CHANNEL'))`
- ID 매기기: `'EUT' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(experienced_sequence.NEXTVAL, 8, '0')`.
- 외래 키: `interview_session_id` → `experienced_interview_session.interview_session_id`, `question_id` → `experienced_question.question_id`.
- 유니크 인덱스 `order`: 방 · 출처 안에서 순번이 겹치지 않는다. 방으로 찾을 때도 쓰인다.
- **두 받아 적기를 모두 남긴다**: 면접 중 화면은 `LIVE` 를 쓴다. 면접 뒤 다시 받아 적기가 끝나면 AI 리포트 · 기록 보기는 `POST` 를 쓰고, `POST` 가 없거나 실패했으면 `LIVE` 를 쓴다. 꼬리 질문 추천은 `LIVE` 토막을 가리킨다.
- 다시 받아 적으려면 면접이 끝날 때까지 음성을 남겨 둔다(Agent 쪽). 다시 받아 적기가 끝나면 음성은 지운다 **(권장)**. 출처는 화면에 이름으로 나오지 않는 내부 값이라 코드 그룹 없이 `CHECK` 만 둔다.
- 찾기용 인덱스 `question_id`: 질문마다 말 읽기 · 외래 키 칸.
- 면접위원이 말한 사람을 고치면 `speaker` · `speaker_method`(`MANUAL`)를 바꾸고 수정아이디 · 수정일에 남는다.

### 3.19 `experienced_follow_up_recommendation` — 경력 실시간 꼬리 질문 추천

면접 방에서 AI가 추천한 꼬리 질문 하나. 면접위원 모두가 같이 본다.

| 칸 | 형식 | NULL | 기본값 | 뜻 | 원본 항목 |
|---|---|---|---|---|---|
| `recommendation_id` | VARCHAR2(20 CHAR) | N |  | 추천 ID. `EFR` + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리. 예 `EFR2026120500000001`. 시퀀스 `experienced_sequence` | - |
| `interview_session_id` | VARCHAR2(20 CHAR) | N |  | 어느 방의 추천인가 → `experienced_interview_session.interview_session_id` | - |
| `utterance_id` | VARCHAR2(20 CHAR) | Y |  | 보고 만든 말 → `experienced_interview_utterance.utterance_id` | - |
| `question_id` | VARCHAR2(20 CHAR) | Y |  | 이어 묻는 질문 → `experienced_question.question_id`. 모르면 NULL | - |
| `origin_kind` | VARCHAR2(20 CHAR) | N |  | 출처 `PREPARED`(예상 꼬리 질문을 추천) · `ANSWER`(답변에서 새로 만듦). 코드 그룹 `FOLLOW_UP_ORIGIN`(codes.md 2.30, 2026-12-06) | - |
| `prepared_question_id` | VARCHAR2(20 CHAR) | Y |  | 추천한 예상 꼬리 질문 → `experienced_question.question_id`. `PREPARED` 일 때만 | - |
| `recommendation_text` | VARCHAR2(1000 CHAR) | N |  | 추천한 질문 글 | - |
| `rationale` | VARCHAR2(500 CHAR) | Y |  | 추천한 까닭 | - |
| `agent_recommendation_key` | VARCHAR2(50 CHAR) | Y |  | Agent가 실시간 이벤트에 붙인 추천 번호(예 `f-3-1-0`). 채택할 때 이 번호로 줄을 찾는다 | - |
| `ai_model_name` | VARCHAR2(100 CHAR) | Y |  | 추천을 만든 AI 모델 이름(Agent 가 저장 요청에 보낸 `model`. 12/14 설계 공통 규칙 B4, 2026-12-15) | - |
| `prompt_version` | VARCHAR2(30 CHAR) | Y |  | 추천을 만든 지시문 판(서버 글자 `follow-up-v1`. 2026-12-15) | - |
| `is_deleted` | VARCHAR2(1 CHAR) | N | `'N'` | 삭제 유무. `N` = 쓰는 줄, `Y` = 지운 줄. 넣을 때 `N`(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다 | - |
| `created_by` | VARCHAR2(30 CHAR) | N |  | 등록아이디. 넣은 사람의 사번(관리자 · 면접위원). 서버 작업(불러오기 · 자동 생성 · 면접 AI · 메일)이 넣었으면 `SYSTEM` | - |
| `created_at` | TIMESTAMP | N |  | 등록일. 넣은 때 | - |
| `updated_by` | VARCHAR2(30 CHAR) | N |  | 수정아이디. 마지막으로 고친 사람의 사번(작업이면 `SYSTEM`). 처음 넣을 때는 등록아이디와 같다 | - |
| `updated_at` | TIMESTAMP | N |  | 수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 | - |

- 제약:
  - 기본 키 (`recommendation_id`)
  - `CHECK (is_deleted IN ('Y', 'N'))`
  - `CHECK (REGEXP_LIKE(recommendation_id, '^EFR[0-9]{16}$'))`
  - `CHECK (origin_kind IN ('PREPARED', 'ANSWER'))`
  - `CHECK ((origin_kind = 'PREPARED' AND prepared_question_id IS NOT NULL) OR (origin_kind = 'ANSWER' AND prepared_question_id IS NULL))`
- ID 매기기: `'EFR' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(experienced_sequence.NEXTVAL, 8, '0')`.
- 외래 키: `interview_session_id` → `experienced_interview_session.interview_session_id`, `utterance_id` → `experienced_interview_utterance.utterance_id`, `question_id` → `experienced_question.question_id`, `prepared_question_id` → `experienced_question.question_id`.
- 함수 유니크 인덱스 `agent_key`: 한 방 안에서 Agent의 추천 번호가 겹치지 않는다.
- 한 번에 추천하는 수는 그 면접 종류의 꼬리 질문 추천 수(`follow_up_setting.recommendation_count`).

### 3.20 `experienced_follow_up_adoption` — 경력 꼬리 질문 채택

면접위원 한 명이 추천 하나를 채택해 자기 질문 목록에 넣은 것. 면접위원마다 따로다(2026-11-27 사용자 결정).

| 칸 | 형식 | NULL | 기본값 | 뜻 | 원본 항목 |
|---|---|---|---|---|---|
| `recommendation_id` | VARCHAR2(20 CHAR) | N |  | 어느 추천인가 → `experienced_follow_up_recommendation.recommendation_id` | - |
| `employee_number` | VARCHAR2(30 CHAR) | N |  | 채택한 면접위원의 사번 | - |
| `adoption_method` | VARCHAR2(20 CHAR) | N |  | 채택 방법 `CLICK`(눌러서) · `SPOKEN`(말로 물어 저절로) | - |
| `is_deleted` | VARCHAR2(1 CHAR) | N | `'N'` | 삭제 유무. `N` = 쓰는 줄, `Y` = 지운 줄. 넣을 때 `N`(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다 | - |
| `created_by` | VARCHAR2(30 CHAR) | N |  | 등록아이디. 넣은 사람의 사번(관리자 · 면접위원). 서버 작업(불러오기 · 자동 생성 · 면접 AI · 메일)이 넣었으면 `SYSTEM` | - |
| `created_at` | TIMESTAMP | N |  | 등록일. 넣은 때 | - |
| `updated_by` | VARCHAR2(30 CHAR) | N |  | 수정아이디. 마지막으로 고친 사람의 사번(작업이면 `SYSTEM`). 처음 넣을 때는 등록아이디와 같다 | - |
| `updated_at` | TIMESTAMP | N |  | 수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 | - |

- 제약:
  - 기본 키 (`recommendation_id`, `employee_number`)
  - `CHECK (is_deleted IN ('Y', 'N'))`
  - `CHECK (adoption_method IN ('CLICK', 'SPOKEN'))`
- 외래 키: `recommendation_id` → `experienced_follow_up_recommendation.recommendation_id`.
- 물었는지는 물었음 표시에 둔다.

### 3.21 `experienced_question_asked_mark` — 경력 물었음 표시

면접위원 한 명이 질문 하나에 "물었음"을 표시한 것. 한 줄은 면접 질문 또는 꼬리 질문 추천 가운데 하나만 가리킨다.

| 칸 | 형식 | NULL | 기본값 | 뜻 | 원본 항목 |
|---|---|---|---|---|---|
| `asked_mark_id` | VARCHAR2(20 CHAR) | N |  | 물었음 표시 ID. `EAM` + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리. 예 `EAM2026120500000001`. 시퀀스 `experienced_sequence` | - |
| `employee_number` | VARCHAR2(30 CHAR) | N |  | 표시한 면접위원의 사번 | - |
| `question_id` | VARCHAR2(20 CHAR) | Y |  | 물은 준비된 질문 · 예상 꼬리 질문 → `experienced_question.question_id` | - |
| `recommendation_id` | VARCHAR2(20 CHAR) | Y |  | 물은 꼬리 질문(답변에서 만든 것) → `experienced_follow_up_recommendation.recommendation_id` | - |
| `asked_at_sequence_number` | NUMBER(10) | Y |  | 표시한 때의 받아 적은 말 순번 | - |
| `is_deleted` | VARCHAR2(1 CHAR) | N | `'N'` | 삭제 유무. `N` = 쓰는 줄, `Y` = 지운 줄. 넣을 때 `N`(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다 | - |
| `created_by` | VARCHAR2(30 CHAR) | N |  | 등록아이디. 넣은 사람의 사번(관리자 · 면접위원). 서버 작업(불러오기 · 자동 생성 · 면접 AI · 메일)이 넣었으면 `SYSTEM` | - |
| `created_at` | TIMESTAMP | N |  | 등록일. 넣은 때 | - |
| `updated_by` | VARCHAR2(30 CHAR) | N |  | 수정아이디. 마지막으로 고친 사람의 사번(작업이면 `SYSTEM`). 처음 넣을 때는 등록아이디와 같다 | - |
| `updated_at` | TIMESTAMP | N |  | 수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 | - |

- 제약:
  - 기본 키 (`asked_mark_id`)
  - `CHECK (is_deleted IN ('Y', 'N'))`
  - `CHECK (REGEXP_LIKE(asked_mark_id, '^EAM[0-9]{16}$'))`
  - `CHECK ((question_id IS NOT NULL AND recommendation_id IS NULL) OR (question_id IS NULL AND recommendation_id IS NOT NULL))`
- ID 매기기: `'EAM' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(experienced_sequence.NEXTVAL, 8, '0')`.
- 외래 키: `question_id` → `experienced_question.question_id`, `recommendation_id` → `experienced_follow_up_recommendation.recommendation_id`.
- 함수 유니크 인덱스 둘: 면접위원마다 한 질문(추천)에 한 번.
- **표시를 지우면 줄을 실제로 지운다**(지움 표시를 쓰지 않는 예외. 다시 표시하면 새 줄).

### 3.22 `experienced_interviewer_memo` — 경력 면접위원 메모

> **2026-12-16 없앰.** 면접 방 · 면접 후 화면의 내 메모를 없애 이 표도 없앴다(설계 SQL · 엔티티 · API 명세 8장). 아래는 기록이다.

면접위원 한 명이 면접 한 건에 남긴 메모. 방을 열기 전에도 쓰고 면접 뒤에 본다. 본인만 본다.

| 칸 | 형식 | NULL | 기본값 | 뜻 | 원본 항목 |
|---|---|---|---|---|---|
| `interview_id` | VARCHAR2(20 CHAR) | N |  | 어느 면접의 메모인가 → `experienced_interview_schedule.interview_id` | - |
| `employee_number` | VARCHAR2(30 CHAR) | N |  | 쓴 면접위원의 사번. 그 면접의 면접위원만 | - |
| `memo_text` | CLOB | Y |  | 메모. 다 지우면 NULL | - |
| `is_deleted` | VARCHAR2(1 CHAR) | N | `'N'` | 삭제 유무. `N` = 쓰는 줄, `Y` = 지운 줄. 넣을 때 `N`(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다 | - |
| `created_by` | VARCHAR2(30 CHAR) | N |  | 등록아이디. 넣은 사람의 사번(관리자 · 면접위원). 서버 작업(불러오기 · 자동 생성 · 면접 AI · 메일)이 넣었으면 `SYSTEM` | - |
| `created_at` | TIMESTAMP | N |  | 등록일. 넣은 때 | - |
| `updated_by` | VARCHAR2(30 CHAR) | N |  | 수정아이디. 마지막으로 고친 사람의 사번(작업이면 `SYSTEM`). 처음 넣을 때는 등록아이디와 같다 | - |
| `updated_at` | TIMESTAMP | N |  | 수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 | - |

- 제약:
  - 기본 키 (`interview_id`, `employee_number`)
  - `CHECK (is_deleted IN ('Y', 'N'))`
- 외래 키: `interview_id` → `experienced_interview_schedule.interview_id`.
- AI 리포트에는 넣지 않는다.

### 3.23 `experienced_interview_evaluation` — 경력 면접 평가

> **2026-12-16 없앰.** 면접위원의 면접 후 평가 입력을 없애 이 표도 없앴다(설계 SQL · 엔티티 · API 명세 12.2). 아래는 기록이다.

면접위원 한 명이 면접 한 건에 리포트 항목 하나마다 적은 평가 글(2026-12-03 사용자 결정). **적은 면접위원 본인만 본다. 관리자도 볼 수 없다**(2026-12-05 사용자 "일단").

| 칸 | 형식 | NULL | 기본값 | 뜻 | 원본 항목 |
|---|---|---|---|---|---|
| `interview_id` | VARCHAR2(20 CHAR) | N |  | 어느 면접의 평가인가 → `experienced_interview_schedule.interview_id` | - |
| `employee_number` | VARCHAR2(30 CHAR) | N |  | 적은 면접위원의 사번 | - |
| `report_item_id` | VARCHAR2(20 CHAR) | N |  | 어느 리포트 항목의 평가인가 → `report_item.report_item_id`. 리포트 항목은 지움 표시만 하므로 비지 않는다 | - |
| `report_item_name` | VARCHAR2(100 CHAR) | N |  | 처음 적은 때의 리포트 항목 이름(항목을 지워도 이 이름으로 보인다) | - |
| `report_item_sort_order` | NUMBER(10) | N |  | 처음 적은 때의 리포트 항목 순서 | - |
| `evaluation_text` | VARCHAR2(1000 CHAR) | N |  | 평가 글(1,000자까지) | - |
| `is_deleted` | VARCHAR2(1 CHAR) | N | `'N'` | 삭제 유무. `N` = 쓰는 줄, `Y` = 지운 줄. 넣을 때 `N`(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다 | - |
| `created_by` | VARCHAR2(30 CHAR) | N |  | 등록아이디. 넣은 사람의 사번(관리자 · 면접위원). 서버 작업(불러오기 · 자동 생성 · 면접 AI · 메일)이 넣었으면 `SYSTEM` | - |
| `created_at` | TIMESTAMP | N |  | 등록일. 넣은 때 | - |
| `updated_by` | VARCHAR2(30 CHAR) | N |  | 수정아이디. 마지막으로 고친 사람의 사번(작업이면 `SYSTEM`). 처음 넣을 때는 등록아이디와 같다 | - |
| `updated_at` | TIMESTAMP | N |  | 수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 | - |

- 제약:
  - 기본 키 (`interview_id`, `employee_number`, `report_item_id`)
  - `CHECK (is_deleted IN ('Y', 'N'))`
- 외래 키: `interview_id` → `experienced_interview_schedule.interview_id`, `report_item_id` → `report_item.report_item_id`.
- 화면은 그 면접의 항목 평가를 한꺼번에 보낸다. 글이 있는 항목은 줄을 넣거나 고치고(지움 표시였으면 되살린다), 글을 다 지운 항목은 지움 표시한다.
- `../20261201/` 3.55a는 리포트 항목을 실제로 지워 NULL이 될 수 있어 번호 키를 두었다. 새 구상은 지움 표시만 하므로 (면접, 면접위원, 항목)을 기본 키로 쓴다.
- AI 리포트에는 넣지 않는다.

### 3.24 `experienced_interview_report` — 경력 AI 리포트

경력 면접 한 건의 AI 리포트. 면접 방이 끝나면 넣고 서버가 저절로 만든다. 다시 만들기 버튼이 없어 면접마다 한 줄이고, 다시 시도해도 같은 줄을 고친다.

| 칸 | 형식 | NULL | 기본값 | 뜻 | 원본 항목 |
|---|---|---|---|---|---|
| `interview_id` | VARCHAR2(20 CHAR) | N |  | 기본 키. 어느 면접의 리포트인가 → `experienced_interview_schedule.interview_id`(1 : 0..1) | - |
| `report_status` | VARCHAR2(20 CHAR) | N |  | 상태 `PENDING`(대기) · `RUNNING`(하는 중) · `RETRY`(다시 시도 기다림) · `SUCCEEDED`(됨) · `FAILED`(실패) · `SKIPPED`(하지 않음) | - |
| `content` | CLOB | Y |  | 리포트 전체(JSON 하나. 한 줄 제목 · 전체 의견 · 리포트 항목마다 잘 드러남 · 미흡 · 확인 안 됨 · 인용, 확인할 점마다 확인됐는지). 만들기 전이면 NULL | - |
| `referenced_question_count` | NUMBER(5) | Y |  | 참고한 질문 수 | - |
| `ai_model_name` | VARCHAR2(100 CHAR) | Y |  | 만들 때 쓴 AI 모델 이름 | - |
| `prompt_version` | VARCHAR2(30 CHAR) | Y |  | 만들 때 쓴 지시문 판(서버 글자 `interview-report-v2`. 12/14 설계 공통 규칙 B4, 2026-12-15) | - |
| `attempt_count` | NUMBER(3) | N |  | 시도한 횟수. 처음 0 | - |
| `last_attempted_at` | TIMESTAMP | Y |  | 마지막으로 시도를 시작한 때. 시작하기 전(`PENDING`)이면 NULL. 하는 중인 채로 오래 멈춘 작업을 찾는 데 쓴다(2절 11번) | - |
| `next_attempt_at` | TIMESTAMP | Y |  | 다음에 다시 시도할 때. `RETRY` 일 때만 | - |
| `failure_reason` | VARCHAR2(1000 CHAR) | Y |  | 마지막 실패 까닭 | - |
| `skip_reason` | VARCHAR2(30 CHAR) | Y |  | 만들지 않은 까닭 `NO_AGENT`(맞는 에이전트 없음) · `AGENT_OFF`(사용 여부 N) · `LIVE_OFF`(면접 AI 사용 여부 N). `SKIPPED` 일 때만 | - |
| `generated_at` | TIMESTAMP | Y |  | 다 만든 때 | - |
| `is_deleted` | VARCHAR2(1 CHAR) | N | `'N'` | 삭제 유무. `N` = 쓰는 줄, `Y` = 지운 줄. 넣을 때 `N`(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다 | - |
| `created_by` | VARCHAR2(30 CHAR) | N |  | 등록아이디. 넣은 사람의 사번(관리자 · 면접위원). 서버 작업(불러오기 · 자동 생성 · 면접 AI · 메일)이 넣었으면 `SYSTEM` | - |
| `created_at` | TIMESTAMP | N |  | 등록일. 넣은 때 | - |
| `updated_by` | VARCHAR2(30 CHAR) | N |  | 수정아이디. 마지막으로 고친 사람의 사번(작업이면 `SYSTEM`). 처음 넣을 때는 등록아이디와 같다 | - |
| `updated_at` | TIMESTAMP | N |  | 수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 | - |

- 제약:
  - 기본 키 (`interview_id`)
  - `CHECK (is_deleted IN ('Y', 'N'))`
  - `CHECK (report_status IN ('PENDING', 'RUNNING', 'RETRY', 'SUCCEEDED', 'FAILED', 'SKIPPED'))`
  - `CHECK (attempt_count >= 0)`
  - `CHECK ((report_status = 'RETRY' AND next_attempt_at IS NOT NULL) OR (report_status <> 'RETRY' AND next_attempt_at IS NULL))`
  - `CHECK ((report_status = 'SKIPPED' AND skip_reason IN ('NO_AGENT', 'AGENT_OFF', 'LIVE_OFF')) OR (report_status <> 'SKIPPED' AND skip_reason IS NULL))`
- 외래 키: `interview_id` → `experienced_interview_schedule.interview_id`.
- 찾기용 인덱스 (`report_status`, `next_attempt_at`): 다시 시도할 리포트 찾기.
- 이 표가 원본이다(옛 `IV_REPORT` · `IV_AI_JOB` 대신). 가져가는 규칙은 2절 11번.

### 3.25 `experienced_mail_delivery` — 경력 메일 발송

AI 리포트를 면접위원 한 명에게 보내는 메일 하나. 리포트가 만들어지면 그 면접의 면접위원마다 한 줄씩 넣는다. 리포트가 `SKIPPED` 이면 넣지 않는다.

| 칸 | 형식 | NULL | 기본값 | 뜻 | 원본 항목 |
|---|---|---|---|---|---|
| `interview_id` | VARCHAR2(20 CHAR) | N |  | 어느 리포트의 메일인가 → `experienced_interview_report.interview_id` | - |
| `employee_number` | VARCHAR2(30 CHAR) | N |  | 받는 면접위원의 사번 | - |
| `delivery_status` | VARCHAR2(20 CHAR) | N |  | 상태(AI 리포트와 같은 여섯 값) | - |
| `recipient_email` | VARCHAR2(200 CHAR) | Y |  | 보낸 주소. 보낼 때 사용자 표에서 읽어 남긴다 | - |
| `attempt_count` | NUMBER(3) | N |  | 시도한 횟수. 처음 0 | - |
| `last_attempted_at` | TIMESTAMP | Y |  | 마지막으로 시도를 시작한 때. 시작하기 전(`PENDING`)이면 NULL. 하는 중인 채로 오래 멈춘 작업을 찾는 데 쓴다(2절 11번) | - |
| `next_attempt_at` | TIMESTAMP | Y |  | 다음에 다시 시도할 때. `RETRY` 일 때만 | - |
| `failure_reason` | VARCHAR2(1000 CHAR) | Y |  | 마지막 실패 까닭(예: 받는 사람의 메일 주소를 찾을 수 없습니다) | - |
| `sent_at` | TIMESTAMP | Y |  | 보낸 때 | - |
| `is_deleted` | VARCHAR2(1 CHAR) | N | `'N'` | 삭제 유무. `N` = 쓰는 줄, `Y` = 지운 줄. 넣을 때 `N`(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다 | - |
| `created_by` | VARCHAR2(30 CHAR) | N |  | 등록아이디. 넣은 사람의 사번(관리자 · 면접위원). 서버 작업(불러오기 · 자동 생성 · 면접 AI · 메일)이 넣었으면 `SYSTEM` | - |
| `created_at` | TIMESTAMP | N |  | 등록일. 넣은 때 | - |
| `updated_by` | VARCHAR2(30 CHAR) | N |  | 수정아이디. 마지막으로 고친 사람의 사번(작업이면 `SYSTEM`). 처음 넣을 때는 등록아이디와 같다 | - |
| `updated_at` | TIMESTAMP | N |  | 수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 | - |

- 제약:
  - 기본 키 (`interview_id`, `employee_number`)
  - `CHECK (is_deleted IN ('Y', 'N'))`
  - `CHECK (delivery_status IN ('PENDING', 'RUNNING', 'RETRY', 'SUCCEEDED', 'FAILED', 'SKIPPED'))`
  - `CHECK (attempt_count >= 0)`
  - `CHECK ((delivery_status = 'RETRY' AND next_attempt_at IS NOT NULL) OR (delivery_status <> 'RETRY' AND next_attempt_at IS NULL))`
- 외래 키: `interview_id` → `experienced_interview_report.interview_id`.
- 메일 제목 · 본문은 저장하지 않는다. 리포트 내용에서 그때 만든다.
- 화면의 메일 칸은 리포트를 만들기 전에도 면접위원마다 "대기"를 보인다(줄이 없을 때 읽으면서 만드는 값).

<!-- 표별 칸 끝 -->

## 4. 정할 것

1. 뷰 정의를 받으면 맞출 것: 칸 이름 · 길이, 원본 파일 키와 파일 변경일, 학력 "구분" · "졸업여부"의 실제 글자, 면접 일정 뷰의 칸, 지원일(있으면 기본사항 표에 칸을 더한다, 2절 11a) **(임시)**.
2. 기본사항의 경력유형(원본 항목)을 받지 않는다. 유형은 서버가 정하므로 **(권장)**. 원본 값과 견주어 보고 싶다면 칸을 더한다.
3. 이번에 뷰에 오지 않은 지원자를 그대로 두는 것, 면접 일정은 불러올 때마다 갱신하는 것(2절 2 · 6번) **(권장)**. 30일의 날짜 세는 법 · 설정 위치(2절 4번) **(임시)**.
4. 이미 있는 지원자를 다시 받지 않는 것은 "우선"이다. 뷰를 더 본 뒤 고친 지원자를 다시 받는 방법(고친 날짜 칸, 관리자의 "다시 받기" 등)을 정할 수 있다.
5. 면접 일정이 공통 면접 줄 대신 에이전트를 가리키는 것(2절 6번) **(권장)**. 면접 일정 두 표는 내부에서 보고 다시 고칠 수 있다(사용자).
6. 머리글자 `EXA` · `EXI` **(임시)**.
7. 머리글자 `EIV` · `EPR` · `EQS` · `EQI` · `ERM` · `EUT` · `EFR` · `EAM` **(임시)**. 숫자 설정(다시 시도 3번 · 5분 · 30분)은 신입과 같다 **(임시)**.
8. 면접 평가를 관리자가 볼 수 없게 한 것은 "일단"이다(2026-12-05). 받아 적은 말은 보관 기간 없이 남긴다(0절 16번, 결정). 지울 때가 필요해지면 그때 정한다.

## 5. `../20261201/` 설계와 다른 점

- **받는 방식**: "채용 시스템에서 가져오기"를 채용 시스템 DB의 뷰 조회로 정했다(작업 또는 버튼). 가져온 기록 표 이름을 불러오기 기록(`experienced_applicant_import`)으로 두고 ID를 글자 ID로 바꿨다. 불러오는 중은 하나뿐임을 함수 유니크 인덱스로 막는다.
- **새 지원자만 받는다**: 지원자 정보 지문으로 바뀐 지원자를 고치고, 오지 않은 지원자를 지우던 것을 없앴다. 지문 · 마지막으로 받은 때 · 지문이 바뀐 때 칸을 빼고, 받은 불러오기(`import_id`)를 더했다. 지원자별 불러오기 결과 표(`experienced_applicant_import_result`)를 더했다. 불러오기 기록의 수도 새로 받음 · 건너뜀 · 유형 없음 · 첨부파일 · 일정으로 바꿨다.
- **최종 면접 30일 뒤 숨기기**를 더했다(저장하지 않고 계산).
- **지원동기 표를 더했다**(`experienced_applicant_motivation`).
- **유형**: 경력유형 원본 값(유형 표를 가리킴) 대신 서버가 학력 · 근무경력으로 정한 유형 코드(`applicant_type`)를 둔다.
- **어학자격**: 순번을 우리가 매기던 것을 뷰의 순번으로 바꿨다.
- **첨부파일**: 숫자 ID를 글자 ID(`EXA`)로, 원본 파일 키 칸을 더하고, 상태에 `WAITING` · `DOWNLOAD_FAILED` 를 더했다(넷 → 여섯). 새 지원자의 파일만 받으므로 바뀐 파일을 찾지 않는다(파일 지문은 기록으로만). 다시 추출한 사람(`extracted_by`)은 수정아이디로 옮겼다. 원본 파일을 받기 전에는 위치 · 지문이 비어 있을 수 있다.
- **면접 일정**: 숫자 ID를 우리가 만든 글자 면접 키(`EIV`)로 바꾸고, 채용 면접 시스템의 면접ID는 기록용 칸(유니크)으로 둔다. 면접위원 표도 면접 키로 잇는다. 공통 면접 줄 대신 에이전트에 맞추고, 맞춘 결과에 `NO_TYPE` 을 더했다.
- **사전 리포트 · 질문**: 신입 · 경력이 함께 쓰던 네 표와 사전 리포트 × 첨부파일을 경력 전용 다섯 표로 나눴다. 지원자 · 면접 번호 대신 지원자ID · 에이전트로 잇는다. 다시 추출하면 자동으로 다시 만들고("다시 만들 것" 칸 없음), 까닭에 `ATTACHMENT_CHANGED` 를 둔다. 사전 리포트 × 첨부파일은 번호 키 대신 (리포트, 첨부파일) 키, 쓴 상태에 `DOWNLOAD_FAILED` 를 더했다.
- **면접 중 · 뒤**: 아홉 표를 경력 전용(`experienced_`)으로 이름을 바꾸고, 면접 번호(`interview_id`) 대신 면접 일정의 면접 키로 잇는다. 번호 ID를 글자 ID(`ERM` · `EUT` · `EFR` · `EAM`)로 바꿨다. 면접 평가는 리포트 항목을 지움 표시만 하므로 번호 키 대신 (면접ID, 사번, 리포트 항목) 키를 쓴다.
- **면접 방 쪽 표를 원본으로 쓴다**: AI 리포트 · 메일 · 첨부파일에 마지막으로 시도를 시작한 때를 더하고, 여러 서버의 겹침을 조건을 단 고치기로 막는다(2절 10번 7, 11번).
- **질문마다 페르소나(2026-12-09)**: 질문 묶음의 `persona_id` 를 없애고 질문 줄에 `persona_id` · `generated_question_set_id` 를 더했다(신입과 같다, 2절 9번 6a).
- **모든 표**: 끝 다섯 칸을 붙이고 비우지 않는다. 작업이면 `SYSTEM`.
