# 표 한눈에 보기 (새 설계, 2026-12-04 ~)

> 이 문서는 `tools/db/build-table-list-20261204.js` 가 각 영역의 생성 스크립트(`.sql`)를 읽어 만든다. 손으로 고치지 않는다. 칸 하나하나의 뜻은 영역 문서의 표별 칸을 본다.
>
> 표는 모두 54개다: 신입 지원자 10 · 신입 면접 일정 3 · 신입 사전 리포트와 질문 4 · 페르소나 1 · 에이전트 6 · 시스템 관리 5 · 경력 25. 칸 수는 끝 다섯 칸(삭제 유무 · 등록아이디 · 등록일 · 수정아이디 · 수정일)을 포함한다. 사용자 · 부서는 사내 표를 읽기만 하므로 여기 없다.
>
> "가리키는 표"는 외래 키(다른 표의 줄을 가리키는 칸, DB가 지키는 연결)만 적는다. 지원자 정보 표들은 일부러 외래 키 없이 지원자 번호 글자로 기본 표와 잇는다(신입은 채용 시즌만 외래 키). 그래서 "없음"이어도 지원자 번호로 이어진 표가 있다.

| 영역 | 표 수 | 문서 |
|---|---|---|
| 신입 지원자 | 10 | [`new-grad-db.md`](new-grad-db.md) |
| 신입 면접 일정 | 3 | [`new-grad-schedule-db.md`](new-grad-schedule-db.md) |
| 신입 사전 리포트와 질문 | 4 | [`new-grad-generation-db.md`](new-grad-generation-db.md) |
| 페르소나 | 1 | [`persona-db.md`](persona-db.md) |
| 에이전트 | 6 | [`agent-db.md`](agent-db.md) |
| 시스템 관리 | 5 | [`system-db.md`](system-db.md) |
| 경력 | 25 | [`experienced-db.md`](experienced-db.md) |

## 1. 신입 지원자 (표 10개)

| # | 표 | 이름 | 칸 | 기본 키 | 가리키는 표 |
|---|---|---|---|---|---|
| 1 | `new_grad_recruitment` | 채용 시즌 | 14 | `recruitment_id` | 없음 |
| 2 | `new_grad_applicant` | 신입 지원자 | 16 | `recruitment_id, applicant_number` | `new_grad_recruitment` |
| 3 | `new_grad_applicant_basic` | 기본사항 | 65 | `recruitment_id, applicant_number` | `new_grad_recruitment` |
| 4 | `new_grad_applicant_education` | 학력사항 | 27 | `recruitment_id, applicant_number, sequence_number` | `new_grad_recruitment` |
| 5 | `new_grad_applicant_course` | 입력과목 | 19 | `recruitment_id, applicant_number, sequence_number` | `new_grad_recruitment` |
| 6 | `new_grad_applicant_certificate` | 어학및자격사항 | 16 | `recruitment_id, applicant_number, sequence_number` | `new_grad_recruitment` |
| 7 | `new_grad_applicant_award` | 수상경력 | 14 | `recruitment_id, applicant_number, sequence_number` | `new_grad_recruitment` |
| 8 | `new_grad_applicant_activity` | 대내외활동 | 15 | `recruitment_id, applicant_number, sequence_number` | `new_grad_recruitment` |
| 9 | `new_grad_applicant_career` | 경력사항 | 18 | `recruitment_id, applicant_number, sequence_number` | `new_grad_recruitment` |
| 10 | `new_grad_applicant_essay` | 에세이 | 16 | `recruitment_id, applicant_number` | `new_grad_recruitment` |

## 2. 신입 면접 일정 (표 3개)

| # | 표 | 이름 | 칸 | 기본 키 | 가리키는 표 |
|---|---|---|---|---|---|
| 1 | `new_grad_interviewer_group` | 평가위원조 | 9 | `recruitment_id, interview_kind_code, group_code` | `new_grad_recruitment` |
| 2 | `new_grad_applicant_schedule` | 지원자 일정 | 12 | `recruitment_id, interview_kind_code, applicant_number` | `new_grad_recruitment` |
| 3 | `new_grad_interviewer_schedule` | 면접위원 일정 | 10 | `recruitment_id, interview_kind_code, group_code, employee_number` | `new_grad_recruitment` |

## 3. 신입 사전 리포트와 질문 (표 4개)

| # | 표 | 이름 | 칸 | 기본 키 | 가리키는 표 |
|---|---|---|---|---|---|
| 1 | `new_grad_pre_interview_report` | 사전 리포트 | 20 | `pre_interview_report_id` | `new_grad_recruitment` |
| 2 | `new_grad_question_set` | 질문 묶음 | 26 | `question_set_id` | `new_grad_recruitment` · `new_grad_pre_interview_report` · `agent` · (자기 자신) |
| 3 | `new_grad_question` | 면접 질문 | 18 | `question_id` | `new_grad_question_set` · `question_type` · `persona` · (자기 자신) |
| 4 | `new_grad_question_asked_mark` | 물었음 표시 | 7 | `question_id, employee_number` | `new_grad_question` |

## 4. 페르소나 (표 1개)

| # | 표 | 이름 | 칸 | 기본 키 | 가리키는 표 |
|---|---|---|---|---|---|
| 1 | `persona` | 페르소나 | 14 | `persona_id` | 없음 |

## 5. 에이전트 (표 6개)

| # | 표 | 이름 | 칸 | 기본 키 | 가리키는 표 |
|---|---|---|---|---|---|
| 1 | `agent` | 에이전트(면접 종류) | 14 | `agent_id` | 없음 |
| 2 | `question_generation_setting` | 질문 준비 | 13 | `agent_id` | `agent` |
| 3 | `question_type` | 질문 유형 | 19 | `question_type_id` | `question_generation_setting` |
| 4 | `follow_up_setting` | 꼬리 질문 추천 | 10 | `agent_id` | `agent` |
| 5 | `report_setting` | 리포트 작성 | 11 | `agent_id` | `agent` |
| 6 | `report_item` | 리포트 항목 | 10 | `report_item_id` | `report_setting` |

## 6. 시스템 관리 (표 5개)

| # | 표 | 이름 | 칸 | 기본 키 | 가리키는 표 |
|---|---|---|---|---|---|
| 1 | `permission` | 권한 | 10 | `permission_code` | 없음 |
| 2 | `permission_assignment` | 권한 연결 | 12 | `permission_assignment_id` | `permission` |
| 3 | ~~`question_bank`~~ | 질문 은행(2026-12-15 없앰) | 10 | `question_bank_id` | `agent` |
| 4 | ~~`common_code_group`~~ | 코드 그룹(2026-12-15 없앰) | 9 | `group_code` | 없음 |
| 5 | ~~`common_code`~~ | 코드(2026-12-15 없앰) | 15 | `group_code, code` | `common_code_group` |

## 7. 경력 (표 25개)

| # | 표 | 이름 | 칸 | 기본 키 | 가리키는 표 |
|---|---|---|---|---|---|
| 1 | `experienced_applicant_import` | 경력 불러오기 기록 | 16 | `import_id` | 없음 |
| 2 | `experienced_applicant` | 경력 기본사항 | 14 | `applicant_number` | `experienced_applicant_import` |
| 3 | `experienced_applicant_education` | 경력 학력 | 19 | `applicant_number, sequence_number` | 없음 |
| 4 | `experienced_applicant_work_career` | 경력 근무경력 | 16 | `applicant_number, sequence_number` | 없음 |
| 5 | `experienced_applicant_research_career` | 경력 연구경력 | 12 | `applicant_number, sequence_number` | 없음 |
| 6 | `experienced_applicant_language_certificate` | 경력 어학자격 | 11 | `applicant_number, sequence_number` | 없음 |
| 7 | `experienced_applicant_activity` | 경력 면담지원활동 | 12 | `applicant_number, sequence_number` | 없음 |
| 8 | `experienced_applicant_motivation` | 경력 지원동기 | 9 | `applicant_number, sequence_number` | 없음 |
| 9 | `experienced_applicant_attachment` | 경력 첨부파일 | 23 | `attachment_id` | 없음 |
| 10 | `experienced_applicant_import_result` | 경력 불러오기 결과(지원자별) | 10 | `import_id, applicant_number` | `experienced_applicant_import` |
| 11 | `experienced_interview_schedule` | 경력 면접 일정 | 14 | `interview_id` | `agent` |
| 12 | `experienced_interview_schedule_interviewer` | 경력 면접 일정 × 면접위원 | 8 | `interview_id, employee_number` | `experienced_interview_schedule` |
| 13 | `experienced_pre_interview_report` | 경력 사전 리포트 | 17 | `pre_interview_report_id` | 없음 |
| 14 | `experienced_pre_interview_report_attachment` | 경력 사전 리포트 × 첨부파일 | 10 | `pre_interview_report_id, attachment_id` | `experienced_pre_interview_report` · `experienced_applicant_attachment` |
| 15 | `experienced_question_set` | 경력 질문 묶음 | 23 | `question_set_id` | `agent` · `experienced_pre_interview_report` · (자기 자신) |
| 16 | `experienced_question` | 경력 면접 질문 | 18 | `question_id` | `experienced_question_set` · `question_type` · `persona` · (자기 자신) |
| 17 | `experienced_interview_session` | 경력 면접 방 | 14 | `interview_session_id` | `experienced_interview_schedule` |
| 18 | `experienced_interview_utterance` | 경력 받아 적은 말 | 16 | `utterance_id` | `experienced_interview_session` · `experienced_question` |
| 19 | `experienced_follow_up_recommendation` | 경력 실시간 꼬리 질문 추천 | 14 | `recommendation_id` | `experienced_interview_session` · `experienced_interview_utterance` · `experienced_question` |
| 20 | `experienced_follow_up_adoption` | 경력 꼬리 질문 채택 | 8 | `recommendation_id, employee_number` | `experienced_follow_up_recommendation` |
| 21 | `experienced_question_asked_mark` | 경력 물었음 표시 | 10 | `asked_mark_id` | `experienced_question` · `experienced_follow_up_recommendation` |
| 22 | `experienced_interviewer_memo` | 경력 면접위원 메모 | 8 | `interview_id, employee_number` | `experienced_interview_schedule` |
| 23 | `experienced_interview_evaluation` | 경력 면접 평가 | 11 | `interview_id, employee_number, report_item_id` | `experienced_interview_schedule` · `report_item` |
| 24 | `experienced_interview_report` | 경력 AI 리포트 | 16 | `interview_id` | `experienced_interview_schedule` |
| 25 | `experienced_mail_delivery` | 경력 메일 발송 | 14 | `interview_id, employee_number` | `experienced_interview_report` |

## 8. 연관도

실선은 외래 키, 점선은 외래 키 없이 지원자 번호(신입은 시즌 · 접수번호, 경력은 지원자ID)로 잇는 연결이다. `||` 는 꼭 하나, `|o` 는 없을 수도 있음(잇는 칸이 비어도 됨), `o{` 는 여럿이다. 선 위의 글은 잇는 칸이다. 사내 표(사용자 · 부서)를 사번으로 읽는 연결은 그리지 않는다.

### 8.1 그림

```mermaid
erDiagram
    new_grad_recruitment ||--o{ new_grad_applicant : "recruitment_id"
    new_grad_recruitment ||--o{ new_grad_applicant_basic : "recruitment_id"
    new_grad_applicant ||..o{ new_grad_applicant_basic : "시즌 · 접수번호"
    new_grad_recruitment ||--o{ new_grad_applicant_education : "recruitment_id"
    new_grad_applicant ||..o{ new_grad_applicant_education : "시즌 · 접수번호"
    new_grad_recruitment ||--o{ new_grad_applicant_course : "recruitment_id"
    new_grad_applicant ||..o{ new_grad_applicant_course : "시즌 · 접수번호"
    new_grad_recruitment ||--o{ new_grad_applicant_certificate : "recruitment_id"
    new_grad_applicant ||..o{ new_grad_applicant_certificate : "시즌 · 접수번호"
    new_grad_recruitment ||--o{ new_grad_applicant_award : "recruitment_id"
    new_grad_applicant ||..o{ new_grad_applicant_award : "시즌 · 접수번호"
    new_grad_recruitment ||--o{ new_grad_applicant_activity : "recruitment_id"
    new_grad_applicant ||..o{ new_grad_applicant_activity : "시즌 · 접수번호"
    new_grad_recruitment ||--o{ new_grad_applicant_career : "recruitment_id"
    new_grad_applicant ||..o{ new_grad_applicant_career : "시즌 · 접수번호"
    new_grad_recruitment ||--o{ new_grad_applicant_essay : "recruitment_id"
    new_grad_applicant ||..o{ new_grad_applicant_essay : "시즌 · 접수번호"
    new_grad_recruitment ||--o{ new_grad_interviewer_group : "recruitment_id"
    new_grad_recruitment ||--o{ new_grad_applicant_schedule : "recruitment_id"
    new_grad_applicant ||..o{ new_grad_applicant_schedule : "시즌 · 접수번호"
    new_grad_recruitment ||--o{ new_grad_interviewer_schedule : "recruitment_id"
    new_grad_recruitment ||--o{ new_grad_pre_interview_report : "recruitment_id"
    new_grad_applicant ||..o{ new_grad_pre_interview_report : "시즌 · 접수번호"
    new_grad_recruitment ||--o{ new_grad_question_set : "recruitment_id"
    new_grad_pre_interview_report |o--o{ new_grad_question_set : "pre_interview_report_id"
    new_grad_question_set |o--o{ new_grad_question_set : "base_question_set_id"
    agent ||--o{ new_grad_question_set : "agent_id"
    new_grad_applicant ||..o{ new_grad_question_set : "시즌 · 접수번호"
    new_grad_question_set ||--o{ new_grad_question : "question_set_id"
    new_grad_question |o--o{ new_grad_question : "parent_question_id"
    new_grad_question |o--o{ new_grad_question : "copied_from_question_id"
    question_type |o--o{ new_grad_question : "question_type_id"
    persona |o--o{ new_grad_question : "persona_id"
    new_grad_question_set ||--o{ new_grad_question : "generated_question_set_id"
    new_grad_question ||--o{ new_grad_question_asked_mark : "question_id"
    agent ||--o{ question_generation_setting : "agent_id"
    question_generation_setting ||--o{ question_type : "agent_id"
    agent ||--o{ follow_up_setting : "agent_id"
    agent ||--o{ report_setting : "agent_id"
    report_setting ||--o{ report_item : "agent_id"
    permission ||--o{ permission_assignment : "permission_code"
    agent ||--o{ question_bank : "agent_id"
    common_code_group ||--o{ common_code : "group_code"
    experienced_applicant_import ||--o{ experienced_applicant : "import_id"
    experienced_applicant ||..o{ experienced_applicant_education : "지원자ID"
    experienced_applicant ||..o{ experienced_applicant_work_career : "지원자ID"
    experienced_applicant ||..o{ experienced_applicant_research_career : "지원자ID"
    experienced_applicant ||..o{ experienced_applicant_language_certificate : "지원자ID"
    experienced_applicant ||..o{ experienced_applicant_activity : "지원자ID"
    experienced_applicant ||..o{ experienced_applicant_motivation : "지원자ID"
    experienced_applicant ||..o{ experienced_applicant_attachment : "지원자ID"
    experienced_applicant_import ||--o{ experienced_applicant_import_result : "import_id"
    experienced_applicant ||..o{ experienced_applicant_import_result : "지원자ID"
    agent |o--o{ experienced_interview_schedule : "agent_id"
    experienced_applicant ||..o{ experienced_interview_schedule : "지원자ID"
    experienced_interview_schedule ||--o{ experienced_interview_schedule_interviewer : "interview_id"
    experienced_applicant ||..o{ experienced_pre_interview_report : "지원자ID"
    experienced_pre_interview_report ||--o{ experienced_pre_interview_report_attachment : "pre_interview_report_id"
    experienced_applicant_attachment ||--o{ experienced_pre_interview_report_attachment : "attachment_id"
    agent ||--o{ experienced_question_set : "agent_id"
    experienced_pre_interview_report |o--o{ experienced_question_set : "pre_interview_report_id"
    experienced_question_set |o--o{ experienced_question_set : "base_question_set_id"
    experienced_applicant ||..o{ experienced_question_set : "지원자ID"
    experienced_question_set ||--o{ experienced_question : "question_set_id"
    experienced_question |o--o{ experienced_question : "parent_question_id"
    experienced_question |o--o{ experienced_question : "copied_from_question_id"
    question_type |o--o{ experienced_question : "question_type_id"
    persona |o--o{ experienced_question : "persona_id"
    experienced_question_set ||--o{ experienced_question : "generated_question_set_id"
    experienced_interview_schedule ||--o{ experienced_interview_session : "interview_id"
    experienced_interview_session ||--o{ experienced_interview_utterance : "interview_session_id"
    experienced_question |o--o{ experienced_interview_utterance : "question_id"
    experienced_interview_session ||--o{ experienced_follow_up_recommendation : "interview_session_id"
    experienced_interview_utterance |o--o{ experienced_follow_up_recommendation : "utterance_id"
    experienced_question |o--o{ experienced_follow_up_recommendation : "question_id"
    experienced_question |o--o{ experienced_follow_up_recommendation : "prepared_question_id"
    experienced_follow_up_recommendation ||--o{ experienced_follow_up_adoption : "recommendation_id"
    experienced_question |o--o{ experienced_question_asked_mark : "question_id"
    experienced_follow_up_recommendation |o--o{ experienced_question_asked_mark : "recommendation_id"
    experienced_interview_schedule ||--o{ experienced_interviewer_memo : "interview_id"
    experienced_interview_schedule ||--o{ experienced_interview_evaluation : "interview_id"
    report_item ||--o{ experienced_interview_evaluation : "report_item_id"
    experienced_interview_schedule ||--o{ experienced_interview_report : "interview_id"
    experienced_interview_report ||--o{ experienced_mail_delivery : "interview_id"
```

### 8.2 글로 보기 (부모 표 → 그 표를 가리키는 표)

| 부모 표 | 이름 | 가리키는 표(잇는 칸) |
|---|---|---|
| `new_grad_recruitment` | 채용 시즌 | `new_grad_applicant`(recruitment_id) · `new_grad_applicant_basic`(recruitment_id) · `new_grad_applicant_education`(recruitment_id) · `new_grad_applicant_course`(recruitment_id) · `new_grad_applicant_certificate`(recruitment_id) · `new_grad_applicant_award`(recruitment_id) · `new_grad_applicant_activity`(recruitment_id) · `new_grad_applicant_career`(recruitment_id) · `new_grad_applicant_essay`(recruitment_id) · `new_grad_interviewer_group`(recruitment_id) · `new_grad_applicant_schedule`(recruitment_id) · `new_grad_interviewer_schedule`(recruitment_id) · `new_grad_pre_interview_report`(recruitment_id) · `new_grad_question_set`(recruitment_id) |
| `new_grad_applicant` | 신입 지원자 | `new_grad_applicant_basic`(시즌 · 접수번호, 점선) · `new_grad_applicant_education`(시즌 · 접수번호, 점선) · `new_grad_applicant_course`(시즌 · 접수번호, 점선) · `new_grad_applicant_certificate`(시즌 · 접수번호, 점선) · `new_grad_applicant_award`(시즌 · 접수번호, 점선) · `new_grad_applicant_activity`(시즌 · 접수번호, 점선) · `new_grad_applicant_career`(시즌 · 접수번호, 점선) · `new_grad_applicant_essay`(시즌 · 접수번호, 점선) · `new_grad_applicant_schedule`(시즌 · 접수번호, 점선) · `new_grad_pre_interview_report`(시즌 · 접수번호, 점선) · `new_grad_question_set`(시즌 · 접수번호, 점선) |
| `new_grad_pre_interview_report` | 사전 리포트 | `new_grad_question_set`(pre_interview_report_id) |
| `new_grad_question_set` | 질문 묶음 | (자기 자신)(base_question_set_id) · `new_grad_question`(question_set_id) · `new_grad_question`(generated_question_set_id) |
| `agent` | 에이전트(면접 종류) | `new_grad_question_set`(agent_id) · `question_generation_setting`(agent_id) · `follow_up_setting`(agent_id) · `report_setting`(agent_id) · `question_bank`(agent_id) · `experienced_interview_schedule`(agent_id) · `experienced_question_set`(agent_id) |
| `new_grad_question` | 면접 질문 | (자기 자신)(parent_question_id) · (자기 자신)(copied_from_question_id) · `new_grad_question_asked_mark`(question_id) |
| `question_type` | 질문 유형 | `new_grad_question`(question_type_id) · `experienced_question`(question_type_id) |
| `persona` | 페르소나 | `new_grad_question`(persona_id) · `experienced_question`(persona_id) |
| `question_generation_setting` | 질문 준비 | `question_type`(agent_id) |
| `report_setting` | 리포트 작성 | `report_item`(agent_id) |
| `permission` | 권한 | `permission_assignment`(permission_code) |
| `common_code_group` | 코드 그룹 | `common_code`(group_code) |
| `experienced_applicant_import` | 경력 불러오기 기록 | `experienced_applicant`(import_id) · `experienced_applicant_import_result`(import_id) |
| `experienced_applicant` | 경력 기본사항 | `experienced_applicant_education`(지원자ID, 점선) · `experienced_applicant_work_career`(지원자ID, 점선) · `experienced_applicant_research_career`(지원자ID, 점선) · `experienced_applicant_language_certificate`(지원자ID, 점선) · `experienced_applicant_activity`(지원자ID, 점선) · `experienced_applicant_motivation`(지원자ID, 점선) · `experienced_applicant_attachment`(지원자ID, 점선) · `experienced_applicant_import_result`(지원자ID, 점선) · `experienced_interview_schedule`(지원자ID, 점선) · `experienced_pre_interview_report`(지원자ID, 점선) · `experienced_question_set`(지원자ID, 점선) |
| `experienced_interview_schedule` | 경력 면접 일정 | `experienced_interview_schedule_interviewer`(interview_id) · `experienced_interview_session`(interview_id) · `experienced_interviewer_memo`(interview_id) · `experienced_interview_evaluation`(interview_id) · `experienced_interview_report`(interview_id) |
| `experienced_pre_interview_report` | 경력 사전 리포트 | `experienced_pre_interview_report_attachment`(pre_interview_report_id) · `experienced_question_set`(pre_interview_report_id) |
| `experienced_applicant_attachment` | 경력 첨부파일 | `experienced_pre_interview_report_attachment`(attachment_id) |
| `experienced_question_set` | 경력 질문 묶음 | (자기 자신)(base_question_set_id) · `experienced_question`(question_set_id) · `experienced_question`(generated_question_set_id) |
| `experienced_question` | 경력 면접 질문 | (자기 자신)(parent_question_id) · (자기 자신)(copied_from_question_id) · `experienced_interview_utterance`(question_id) · `experienced_follow_up_recommendation`(question_id) · `experienced_follow_up_recommendation`(prepared_question_id) · `experienced_question_asked_mark`(question_id) |
| `experienced_interview_session` | 경력 면접 방 | `experienced_interview_utterance`(interview_session_id) · `experienced_follow_up_recommendation`(interview_session_id) |
| `experienced_interview_utterance` | 경력 받아 적은 말 | `experienced_follow_up_recommendation`(utterance_id) |
| `experienced_follow_up_recommendation` | 경력 실시간 꼬리 질문 추천 | `experienced_follow_up_adoption`(recommendation_id) · `experienced_question_asked_mark`(recommendation_id) |
| `report_item` | 리포트 항목 | `experienced_interview_evaluation`(report_item_id) |
| `experienced_interview_report` | 경력 AI 리포트 | `experienced_mail_delivery`(interview_id) |

어느 표와도 잇지 않는 표: 없음.
