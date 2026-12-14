# 데이터베이스

표 사이의 관계를 그린 그림은 [erd.md](erd.md)에 있다(`db/oracle/schema.sql` 에서 뽑았다).

## 1. 테이블

옛 `IV_` 표는 2026-12-06 에 모두 걷어냈다(`IV_QUESTION_BANK` 는 `question_bank` 로, 사용자 표 `IV_USER_ACCOUNT` 는 사내 사람 정보 `user.PersonDirectory` 와 권한 표로 바꿨다). 모두 새 구상의 표다(이름이 소문자, `IV_` 없음, 글자 ID 또는 복합 키).

| 테이블 | 엔티티 | 내용 | 유니크 |
| --- | --- | --- | --- |
| `persona` | `persona.Persona` | 면접 페르소나. **새 구상을 따르는 첫 표**(`docs/db-v2/20261204/persona-db.md`. 2026-12-05). 기본 키는 글자 ID `persona_id`(`PSN` + 만든 날짜 8자리 + 공용 시퀀스 `common_sequence` 번호 8자리). 지우면 줄을 지우지 않고 `is_deleted` 를 `Y` 로 바꾼다. 등록 · 수정 네 칸은 비우지 않는다(서버가 넣은 견본은 `SYSTEM`). 만든 순서는 등록일, 같으면 ID 순서. `badge_tone` 은 배지 색 코드(코드 그룹 `BADGE_COLOR`, 30자) | 없음(설계는 지우지 않은 것끼리의 이름을 함수 유니크 인덱스로 막는다. JPA · H2 로는 적을 수 없어 서버 검사만 있다) |
| `common_code_group` | `code.CodeGroup` | 코드 그룹(새 DB 구상 `system-db.md` 3.4). 기본 키는 그룹 코드 `group_code`(번호 칸 없음). 그룹 이름은 지우지 않은 그룹끼리 겹치지 않는다(설계의 함수 유니크 인덱스는 엔티티로 적을 수 없어 `schema.sql` 에 없다. 서버 검사 `CodeService`. Oracle 에는 `docs/db-v2/20261204/system-db.sql` 의 `common_code_group_name_unique` 를 따로 만든다) | 기본 키 |
| `permission` · `permission_assignment` | `user.Permission` · `user.PermissionAssignment` | 권한(ADMIN · INTERVIEWER)과 권한 연결(`PMA`. 사람 또는 부서 × 권한 × 받은 곳). 새 구상 `system-db.md` 2절 · 3.1 · 3.2(2026-12-05). 2026-12-06 부터 역할 · 면접위원 권한의 원본이다(`user.PermissionService`): 권한 두 줄과 처음 관리자(설정 `app.permission.initial-admins`)는 서버가 뜰 때 넣고(`user.PermissionInitializer`), 개인 관리자 줄은 받은 곳 `MANUAL` · 끝 없음, 면접위원 줄은 받은 곳(신입 · 경력 일정)마다 하나 · 끝 = 만료일 다음 날 0시, 끝난 줄은 `app.permission.expire-poll-millis` 마다 지운다(서버 로그에 남긴다). 사람은 사번으로 가리킨다. 사용자 표는 없다(2026-12-06 `IV_USER_ACCOUNT` 를 없앰). 같은 (권한, 사람 또는 부서, 받은 곳)은 한 줄뿐이다: 동시에 로그인해 면접위원 줄이 겹쳐 생기던 것을 막는다(2026-12-06 점검 M1). 설계는 NVL 함수 유니크 인덱스지만 사번 · 부서 코드 가운데 하나는 늘 비어 있어 여러 칸 유니크 제약과 같다. 늦게 넣은 쪽은 제약에 걸려 되돌려지고 `GrantService.sync` 가 다시 맞춘다(관리자가 주는 줄은 409 `CONFLICT`) | `permission_code, employee_number, department_code, grant_source`(유니크 `permission_assignment_target_unique`) |
| `question_bank` | `questionbank.QuestionBankEntry` | 질문 은행(`QBK`. 에이전트 · 분야 · 분류 · 질문 글). 새 구상 `system-db.md` 3.3(2026-12-05). 질문 은행 화면 · API(명세 9.5)와 경력 면접 방 context 가 쓴다(2026-12-06). 지우면 지움 표시 | 없음(같은 에이전트의 지우지 않은 같은 글은 서버 검사 `QuestionBankService`, 409 `BANK_QUESTION_EXISTS`. Oracle 에는 `system-db.sql` 의 `question_bank_text_unique` 를 따로 만든다) |
| `common_code` | `code.CommonCode` | 코드(새 DB 구상 `system-db.md` 3.5). 기본 키는 `group_code` + `code`. 추가 내용 `extra_value_1~3`, 사용 여부 `is_enabled`(Y · N). 코드 이름은 그룹 안에서 지우지 않은 코드끼리 겹치지 않는다(`schema.sql` 에 없다. 서버 검사 `CodeService`. Oracle 에는 `system-db.sql` 의 `common_code_name_unique` 를 따로 만든다) | 기본 키 |
| `agent` | `agentconfig.Agent` | 에이전트(구분 × 지원자 유형 × 면접 종류 하나). **새 구상의 표**(`docs/db-v2/20261204/agent-db.md`. 2026-12-05). 기본 키는 글자 ID `agent_id`(`AGT` + 만든 날짜 8자리 + 공용 시퀀스 번호 8자리). 면접 종류 코드 `interview_kind_code`(신입은 서버가 `KIND_` + ID 의 날짜 · 번호 16자리로 붙인다). 유형 `applicant_type` 은 `CHECK` 없이 코드 그룹 `APPLICANT_TYPE` 으로만 관리한다(서버가 그 그룹에 있는지, 구분이 추가 내용 1 과 같은지 확인), 면접 AI 사용 `is_ai_enabled`, 사용 `is_enabled`, 사용한 적 `has_been_enabled`(Y · N). 지우면 `is_deleted` 를 `Y` 로(설정 다섯 표도 함께). 처음 열넷(코드 그룹의 유형마다 인성 · 직무)은 서버가 뜰 때 넣는다(`SYSTEM`) | 지우지 않은 줄에서 `applicant_type` + 이름, `applicant_type` + 코드(코드가 검사한다) |
| `question_generation_setting` | `agentconfig.QuestionGenerationSetting` | 질문 생성 설정과 공통 금지 질문. 에이전트마다 한 줄(기본 키 `agent_id`). 저장한 사람 · 때를 설정과 금지 질문에 따로 둔다(비우지 않는다. 사번 자리가 `SYSTEM` 이면 저장한 적 없음) | |
| `question_type` | `agentconfig.QuestionType` | 질문 유형. 글자 ID `question_type_id`(`QTP…`). 대상 조건은 글 한 덩이: `target_kind`(RULE · ALL), `target_rule`, `unsure_action`(SKIP · ASK), 마지막으로 테스트한 글 `tested_target_rule` | 지우지 않은 줄에서 `agent_id` + 이름(코드가 검사한다) |
| `follow_up_setting` | `agentconfig.FollowUpSetting` | 꼬리 질문 추천 설정. 에이전트마다 한 줄(기본 키 `agent_id`). 기본값으로 채운 줄은 수정아이디가 `SYSTEM`(= 저장한 적 없음) | |
| `report_setting` | `agentconfig.ReportSetting` | 리포트 작성 설정. 에이전트마다 한 줄(기본 키 `agent_id`) | |
| `report_item` | `agentconfig.ReportItem` | 리포트 항목. 글자 ID `report_item_id`(`RPI…`). 저장할 때 ID 를 주고받아 있던 줄은 고치고 보내지 않은 줄만 지움 표시한다(평가가 항목 ID 를 가리킬 수 있게) | 지우지 않은 줄에서 `agent_id` + 이름(코드가 검사한다) |
| `new_grad_recruitment` | `newgrad.NewGradRecruitment` | 채용 시즌(신입 채용 한 번). **새 구상의 표**(`docs/db-v2/20261204/new-grad-db.md` 3.1. 2026-12-05). 기본 키는 글자 ID `recruitment_id`(`NGR` + 만든 날짜 8자리 + 신입용 시퀀스 `new_grad_sequence` 번호 8자리). 상태 `status`(READY · OPEN · CLOSED. 기본사항을 처음 올리면 OPEN, 다시 열기 없음), 반기 `recruitment_half`(H1 · H2), 신입 유형 `applicant_type`(2026-12-14. 만들 때 사용 중인 신입 유형 하나를 고르고 바꾸지 않는다. CHECK 없이 코드로 검사. 기본 시즌은 `app.new-grad.default-season-type`(기본 OPEN). 지원자의 유형은 아직 지원자 표의 값), 마감일 `closed_at`(마지막 면접일 + `app.new-grad.close-days`(기본 3)일. 면접 일정이 바뀔 때마다 다시 넣는다. 진행 중인 시즌은 마감일 다음 날부터 저절로 마감된다: `app.new-grad.auto-close`), 다시 만들기 예약 세 칸(`newgrad.NewGradRegenPlanRunner` 가 쓴다). 지우면 `is_deleted` 를 `Y` 로. 기본 시즌 하나는 서버가 뜰 때 넣는다(`SYSTEM`) | 지우지 않은 줄에서 이름(코드가 검사한다) |
| `new_grad_applicant` | `newgrad.NewGradApplicant` | 신입 지원자(채용 시즌마다 지원자당 한 줄). 기본 키 (`recruitment_id`, `applicant_number`). 이름, 유형 `applicant_type`(OPEN · INTERN · SCHOLARSHIP), 채용 구분 넷, 지원부문 · 그룹직군 · 지원직군. 기본사항을 올릴 때만 만든다. 다시 올리면 줄을 실제로 지우고 새로 넣는다(등록 · 수정 칸은 올린 사람의 사번 · 때) | 기본 키 |
| `new_grad_applicant_basic` | `newgrad.NewGradApplicantBasic` | 기본사항의 나머지 칸(지원자당 한 줄. 신입 지원자 표와 함께 바뀐다). 병역 여덟 칸과 `school_region` 은 자리만 있고 값은 넣지 않는다(블라인드 열은 읽지 않는다) | 기본 키 |
| `new_grad_applicant_education` · `_course` · `_certificate` · `_award` · `_activity` · `_career` | `newgrad.NewGradApplicantEducation` 등 | 학력사항 · 입력과목 · 어학및자격사항 · 수상경력 · 대내외활동 · 경력사항(지원자당 여러 줄). 기본 키 (`recruitment_id`, `applicant_number`, `sequence_number`). 순서 번호는 파일의 순서 칸이고, 없거나 겹치면 서버가 매긴다. 년월은 `YYYYMM`, 여부는 `Y` · `N`. 학력사항의 `school_region` · `school_region_code` 는 값을 넣지 않는다 | 기본 키 |
| `new_grad_applicant_essay` | `newgrad.NewGradApplicantEssay` | 에세이(지원자당 한 줄: 주제 · 에세이 1 ~ 4) | 기본 키 |
| `new_grad_interviewer_group` | `newgrad.NewGradInterviewerGroup` | 평가위원조(조 하나에 한 줄). **새 구상의 표**(`docs/db-v2/20261204/new-grad-schedule-db.md`. 2026-12-05). 기본 키 (`recruitment_id`, `interview_kind_code`, `group_code`). 면접 종류는 `PERSONALITY`(인성) · `JOB`(직무)이고 일정 파일을 넣은 칸이 정한다. 면접일 `interview_at`(조마다 하나, 그날 00:00. 면접위원 파일만 들어왔으면 NULL). 조의 지원자 · 면접위원 줄이 바뀌면 수정일을 바꾼다(겹쳐 고치기를 이 값으로 막는다) | 기본 키 |
| `new_grad_applicant_schedule` | `newgrad.NewGradApplicantSchedule` | 지원자 일정(시즌 · 면접 종류마다 지원자당 한 줄). 기본 키 (`recruitment_id`, `interview_kind_code`, `applicant_number`). 조 코드, 면접 순서 `interview_order`, 시간 `time_slot`(오전 · 오후), 파일에 적힌 이름 `file_applicant_name`(지원자 표에 없는 접수번호를 화면에 보일 때만 쓴다). 지원부문 · 직군 · 전공은 저장하지 않고 지원자 표에서 읽는다. 다시 올리거나 조를 고치면 달라진 줄만 실제로 지우고 새로 넣는다 | 기본 키, (`recruitment_id`, `interview_kind_code`, `group_code`, `interview_order`) |
| `new_grad_interviewer_schedule` | `newgrad.NewGradInterviewerSchedule` | 면접위원 일정(조마다 면접위원당 한 줄). 기본 키 (`recruitment_id`, `interview_kind_code`, `group_code`, `employee_number`). 녹스아이디 `knox_id`. 이름 · 부서는 저장하지 않고 사내 사람 정보(`user.PersonDirectory`)에서 읽는다. 평가위원번호도 저장하지 않는다(조 안에서 사번 순서). 면접위원 권한의 근거다(`newgrad.NewGradGrantSource`: 마감하지 않은 시즌의 두 면접 종류). 사번으로 찾는 인덱스가 있다 | 기본 키 |
| `new_grad_pre_interview_report` | `newgrad.NewGradPreInterviewReport` | 신입 사전 리포트(채용 시즌 · 지원자마다. 다시 만들면 줄이 는다). **새 구상의 표**(`docs/db-v2/20261204/new-grad-generation-db.md`. 2026-12-05). 기본 키는 글자 ID `pre_interview_report_id`(`NGP` + 날짜 + 신입용 시퀀스). 상태 `generation_status`(RUNNING · RETRY · SUCCEEDED · FAILED), 시도 횟수 · 마지막 시도 · 다음 시도, 내용 `content`(CLOB JSON: 요약과 `excluded`), 실패 까닭, 모델 이름, 만든 까닭 `creation_cause`(FIRST · APPLICANT_INFO_CHANGED · MANUAL), 지금 쓰는 줄 `is_current`, 다시 만들 것 `needs_regeneration`(+ 까닭) | 기본 키, (`recruitment_id`, `applicant_number`), (`generation_status`, `next_attempt_at`) |
| `new_grad_interview_kind_report` | `newgrad.NewGradKindReport` | 신입 면접 종류별 리포트(채용 시즌 · 지원자 · 에이전트마다. 다시 만들면 줄이 는다. 2026-12-14 사용자 결정). 사전 리포트(공통 부분) 다음에 만든다: 그 면접 종류의 질문 유형마다 요약 한 칸과 확인할 점 하나. 기본 키는 글자 ID `kind_report_id`(`NGK` + 날짜 + 신입용 시퀀스). 상태 · 다시 시도 · 지금 쓰는 줄은 사전 리포트와 같다. `pre_interview_report_id` 는 만들 때 쓴 사전 리포트 |
| `new_grad_check_point` | `newgrad.NewGradCheckPoint` | 면접 종류별 리포트의 칸: 질문 유형 하나의 요약(`summary` · `sources`. 화면의 경험기반 행동 · 역량 요약 / 전문지식 · 실무역량 요약)과 확인할 점(`title` · `content`. 화면의 면접 중 핵심 검증사항). 기본 키는 글자 ID `check_point_id`(`NGC` + 날짜 + 질문용 시퀀스). 리포트마다 질문 유형 하나에 하나. 질문은 `new_grad_question.check_point_id` 로 가리킨다 |
| `new_grad_question_set` | `newgrad.NewGradQuestionSet` | 신입 질문 묶음(채용 시즌 · 에이전트 · 지원자 · 만든 쪽마다. 다시 만들면 줄이 는다). 기본 키는 글자 ID `question_set_id`(`NGQ` + 날짜 + 질문용 시퀀스). 기본 묶음 · 페르소나 묶음은 `default_question_set_id` 로 가른다(NULL = 기본, 값 = 그 기본 묶음의 말투를 바꾼 페르소나 묶음. 만든 쪽 칸 `creator_kind` · 면접위원 묶음 · `interviewer_employee_number` 는 2026-12-15 에 없앴다), 페르소나, 참고한 사전 리포트, 목표 질문 수, 결과 `generation_result`(RUNNING · RETRY · OK · SHORT · FALLBACK · FAILED), 시도 횟수 · 마지막 시도 · 다음 시도, 실패 까닭, 만든 까닭, 지금 쓰는 줄, 다시 만들 것. 고른 질문 · 예상 꼬리 질문만 다시 만들면 범위가 `SELECTED` 이고 `base_question_set_id` 가 바탕 묶음을 가리킨다(2026-12-06. 2026-12-09 부터 다른 스레드에서 만든다) | 기본 키, (`recruitment_id`, `agent_id`, `applicant_number`), (`generation_result`, `next_attempt_at`) 등 |
| `new_grad_question` | `newgrad.NewGradQuestion` | 신입 질문과 예상 꼬리 질문(꼬리 질문은 `parent_question_id` 로 질문을 가리킨다). 기본 키는 글자 ID `question_id`(`NGI` + 날짜 + 질문용 시퀀스). 질문 유형(번호 · 만든 때의 이름 · 우선순위. Agent 가 이름만 돌려주어 이름이 같은 유형을 찾아 잇는다), 순서, 문장, 참고한 지원자 정보(아직 비어 있다), 대체 질문 여부. `copied_from_question_id`: 고른 질문만 다시 만들 때 그대로 둔 질문은 새 묶음에 옮겨 적고 이 칸에 원래 질문 ID 를 넣는다. 면접위원 화면은 이 칸을 거슬러 올라가 원래 묶음을 찾아 질문마다의 페르소나와 "다시 만든 질문" 표시를 정한다(2026-12-10. 질문 줄에 페르소나 칸은 없다. `NewGradQuestions.markMine`) | 기본 키, (`question_set_id`, `parent_question_id`, `sequence_number`) 등 |
| `new_grad_question_asked_mark` | `newgrad.NewGradQuestionAskedMark` | 조면접에서 면접위원마다의 물었음 표시(새 구상 `new-grad-generation-db.md` 3.4. 2026-12-05). 기본 키 (질문, 사번). 면접위원 > 신입의 `…/asked` API 가 읽고 쓴다(`newgrad.NewGradAskedMarks`. API 명세 12.1). 표시를 끄면 줄을 지운다 | - |
| `experienced_applicant` | `experienced.ExpApplicant` | 경력 기본사항(지원자당 한 줄). **새 구상의 표**(`docs/db-v2/20261204/experienced-db.md`. 2026-12-05). 기본 키는 채용 시스템의 지원자ID `applicant_number`. 이름, 발굴경로, 지원부서 코드 · 이름, 채용담당자 사번, 데이터기준일, 유형 `applicant_type`(PHD · CAREER · CAREER_PHD · CAREER_MASTER. 불러올 때 서버가 학력 · 근무경력으로 정한다. 맞는 유형이 없으면 NULL). 받은 불러오기 칸 `import_id` 는 2026-12-15 에 없앴다(불러오기 결과의 NEW 줄로 안다). 처음 받은 뒤에는 다시 받지 않는다. 성별 · 국적 · 병역 칸은 없다(블라인드) | 기본 키 |
| `experienced_applicant_education` · `_work_career` · `_research_career` · `_language_certificate` · `_activity` · `_motivation` | `experienced.ExpApplicantEducation` 등 | 학력 · 근무경력 · 연구경력 · 어학자격 · 면담지원활동 · 지원동기(지원자당 여러 줄). 기본 키 (`applicant_number`, `sequence_number`). 순번은 받은 값이고 없거나 겹치면 서버가 매긴다(지원동기는 받은 순서대로 서버가 매긴다). 기본사항과는 외래 키 없이 지원자ID 로 잇는다. 날짜는 그 날 0시로 저장한다 | 기본 키 |
| `experienced_applicant_attachment` | `experienced.ExpAttachment` | 경력 첨부파일(파일 하나에 한 줄. 목록과 마지막 추출 결과). 기본 키는 글자 ID `attachment_id`(`EXA` + 날짜 + 경력용 시퀀스). 지원자ID · 순번, 원본 파일 키 `source_file_key`(원본을 받을 때 쓴다), 문서유형, 파일명 · 크기, 원본 형식 `file_kind`, 받은 내용의 지문 `file_fingerprint`(SHA-256), 저장소 안의 위치 `storage_path`, 상태 `extraction_status`(WAITING · DOWNLOAD_FAILED · RUNNING · OK · LOW · FAILED), 추출 방법, 글자 수, 뽑힌 글(CLOB), 까닭, 회차 `extraction_round`(1부터). 원본 파일은 파일 저장소(`AttachmentStore`)에 있다. 지우지 않은 줄끼리 (지원자ID, 순번)이 겹치지 않는 것은 서버가 지킨다(설계의 함수 유니크 인덱스는 `schema.sql` 에 없다. Oracle 에는 `experienced-db.sql` 의 것을 따로 만든다) | `applicant_number, sequence_number`(유니크 아님) |
| `experienced_interview_schedule` | `experienced.ExpInterviewSchedule` | 경력 면접 일정(면접 한 번에 한 줄). 기본 키는 우리가 만드는 면접 키 `interview_id`(`EIV` + 날짜 + 번호. 2026-12-05 새 구상). 채용 시스템의 면접ID `schedule_number` 는 기록용(유니크)이고 다시 불러올 때 같은 면접을 찾는 데만 쓴다. 면접위원 · 면접 방 · 메모 · 평가 · AI 리포트 · 메일 표는 면접 키로 잇는다. 지원자ID, 면접 종류 코드, 시작 · 끝 시각(끝은 시작보다 늦을 때만), 장소, 맞춘 에이전트 `agent_id`, 맞춘 결과 `match_status`(MATCHED · DUPLICATE · UNKNOWN_KIND · NO_TYPE · NO_APPLICANT. 맞췄을 때만 `agent_id` 가 있다). 불러올 때마다 갱신한다: 면접ID로 견주어 고치고 · 넣고 · 오지 않은 줄은 지움 표시. 면접일이 지났거나 면접 방을 시작한 일정은 바꾸지 않는다(`ExpInterviewSchedules`). 지원자 한 명의 한 면접 종류에 맞춘 일정이 하나뿐인 것은 서버가 지킨다(설계의 함수 유니크 인덱스 `exp_interview_schedule_matched_unique` 와 CHECK 제약, `agent_id` 외래 키는 `schema.sql` 에 없다. `docs/db-v2/20261204/experienced-db.sql` 의 것을 Oracle 에 따로 만든다) | `applicant_number` · `start_at` · `agent_id`(유니크 아님) |
| `experienced_interview_schedule_interviewer` | `experienced.ExpInterviewScheduleInterviewer` | 경력 면접 일정 × 면접위원. 기본 키 (`interview_id`, `employee_number`). 녹스아이디. 이름 · 부서는 저장하지 않고 사내 사람 정보(`user.PersonDirectory`)에서 찾는다(없으면 `-`). 불러올 때 그 일정의 줄을 실제로 지우고 다시 넣는다 | `employee_number`(유니크 아님) |
| `experienced_pre_interview_report` | `experienced.ExpPreInterviewReport` | 경력 지원자 한 명의 사전 리포트를 한 번 만든 것(ID `EPR…`). 상태 `generation_status`(RUNNING · RETRY · SUCCEEDED · FAILED), 시도 횟수 · 마지막 시도 · 다음 시도, 내용 `content`(CLOB JSON: headline · keyPoints · checkPoints · … · excluded), 실패 까닭, 모델 이름, 만든 까닭 `creation_cause`(FIRST · ATTACHMENT_CHANGED · MANUAL), 지금 쓰는 줄 `is_current`(지원자마다 하나. 다 만든 줄만. 서버가 지킨다), 만든 때. 다시 만들면 새 줄, 다시 시도하면 같은 줄을 고친다. "다시 만들 것" 칸은 없다(다시 추출이 끝나면 바로 다시 만든다. `ExpAutoGeneration`) | `applicant_number` · (`generation_status`, `next_attempt_at`) |
| `experienced_pre_interview_report_attachment` | `experienced.ExpPreInterviewReportAttachment` | 사전 리포트 × 그때의 첨부파일. 기본 키 (`pre_interview_report_id`, `attachment_id`). 파일 이름, 쓰임 `usage_status`(USED · FAILED · LOW · DOWNLOAD_FAILED), 쓴 추출 회차 `used_extraction_round`(USED 일 때만). Agent 를 부르기 직전에 적는다(다시 시도하면 그때의 것으로 다시 적는다). 가장 최근 사전 리포트의 이 줄들과 지금의 첨부파일이 다르면 다시 만든다 | `attachment_id` |
| `experienced_interview_kind_report` | `experienced.ExpKindReport` | 경력 면접 종류별 리포트(지원자 · 에이전트마다. 다시 만들면 줄이 는다. 2026-12-15 사용자 결정: 경력도 신입과 같은 구조). 사전 리포트(공통 부분) 다음에 만들고, 질문은 이 리포트의 확인할 점에서 만든다. ID `EKR…`, 상태 · 시도 · 지금 쓰는 줄은 사전 리포트와 같다. 쓴 공통 리포트 `pre_interview_report_id`, 지시문 판 `prompt_version`, 만든 까닭(FIRST · ATTACHMENT_CHANGED · MANUAL) | `applicant_number`, `agent_id`, `pre_interview_report_id`, (`generation_status`, `next_attempt_at`) |
| `experienced_check_point` | `experienced.ExpCheckPoint` | 면접 종류별 리포트의 칸: 질문 유형 하나의 요약(`summary` · `sources`)과 확인할 점(`title` · `content`. 만들지 못했으면 둘 다 NULL). ID `ECP…`. 리포트마다 질문 유형 하나에 하나, 순서 `sequence_number`. 질문은 `experienced_question.check_point_id` 로 이 줄을 가리킨다 | `question_type_id` |
| `experienced_question_set` | `experienced.ExpQuestionSet` | 경력 지원자 × 에이전트(면접 종류)의 질문을 한 번 만든 것(ID `EQS…`). 기본 · 페르소나 묶음은 `default_question_set_id`(페르소나 묶음이 바꾼 기본 묶음. NULL = 기본 묶음)로 가른다(만든 쪽 칸 `creator_kind` · 면접위원 묶음과 그 사번 칸은 2026-12-15 에 없앴다), 페르소나, 쓴 사전 리포트, 목표 질문 수(1 ~ 10), 결과 `generation_result`(RUNNING · RETRY · OK · SHORT · FALLBACK · FAILED), 시도 횟수 · 마지막 시도 · 다음 시도, 실패 까닭, 모델 이름, 만든 까닭, 지금 쓰는 줄 `is_current`((지원자, 에이전트, 페르소나 묶음의 페르소나)마다 하나), 만든 때. 면접 일정이 맞춰진(MATCHED) 면접 종류만 만든다. 면접과는 잇지 않는다((지원자, 에이전트)로 맞춘 일정에서 찾는다). 고른 질문 · 예상 꼬리 질문만 다시 만들면 범위가 `SELECTED` 이고 `base_question_set_id` 가 바탕 묶음을 가리킨다(2026-12-06. 2026-12-09 부터 다른 스레드에서 만든다) | (`applicant_number`, `agent_id`) · `agent_id` · (`generation_result`, `next_attempt_at`) · `pre_interview_report_id` · `base_question_set_id` · `persona_id` |
| `experienced_question` | `experienced.ExpQuestion` | 묶음의 질문과 예상 꼬리 질문(ID `EQI…`). 꼬리 질문은 `parent_question_id` 로 질문을 가리킨다. 질문 유형 ID · 이름 · 우선순위(만든 때의 것을 옮겨 적는다), 순서, 글(1000자), 참고한 지원자 정보, 대체 질문 여부. 결과가 나올 때 한꺼번에 넣는다. `copied_from_question_id`: 고른 질문만 다시 만들 때 그대로 둔 질문은 새 묶음에 옮겨 적고 이 칸에 원래 질문 ID 를 넣는다. 면접위원 화면은 이 칸을 거슬러 올라가 원래 묶음을 찾아 질문마다의 페르소나와 "다시 만든 질문" 표시를 정한다(2026-12-10. 질문 줄에 페르소나 칸은 없다. `ExpQuestions.markMine`) | `question_set_id` · `parent_question_id` · `question_type_id` · `copied_from_question_id` |
| `experienced_interview_session` | `experienced.ExpInterviewSession` | 경력 면접 한 건(면접 키 `EIV…`)의 방. 기본 키는 글자 ID `interview_session_id`(`ERM` + 날짜 + 경력용 시퀀스). 상태 `session_status`(CREATED · LIVE · ENDED), 메인 면접위원(마이크 입장권을 받은 사람)의 사번, 시작 · 끝낸 때와 사람, 다시 받아 적은 모델. 면접 방 API 가 바로 쓴다(`ExpRoomService`. API 명세 17장). 면접 하나에 방 하나인 것은 서버가 지킨다(방을 열 때 그 면접 일정 줄을 잠근다 `ExpRoomAccess.lock`. 설계의 함수 유니크 인덱스 `exp_interview_session_schedule_unique` 는 `schema.sql` 에 없다. Oracle 에는 `docs/db-v2/20261204/experienced-db.sql` 의 것을 따로 만든다) | `interview_id` |
| `experienced_interview_utterance` | `experienced.ExpInterviewUtterance` | 받아 적은 말 한 토막(`EUT`). 방 안의 (받아 적은 곳 `transcript_source` LIVE · POST, 순번)이 겹치지 않는다. 글은 1000자까지(넘으면 자른다). `question_id` 는 Agent 가 맞춘 준비된 질문(`EQI`. 설계의 외래 키 대상. 채택한 추천 `EFR` 이나 모르는 ID 면 비운다. 2026-12-06). Agent 콜백이 바로 쓴다(`ExpRoomCallbacks`). 다시 받아 적은 말(POST)이 오면 그것을 쓰고, 그 뒤에 늦게 온 실시간 말은 버린다. 보관 기간 없음 | 유니크 하나 · `question_id` |
| `experienced_follow_up_recommendation` | `experienced.ExpFollowUpRecommendation` | AI 가 추천한 꼬리 질문(`EFR`). Agent 콜백이 바로 넣는다. 출처 `origin_kind`(ANSWER · PREPARED. PREPARED 는 메인 면접위원 목록의 예상 꼬리 질문 `prepared_question_id` 를 가리킨다), Agent 의 추천 번호 `agent_recommendation_key`(방 안에서 같은 번호를 다시 받으면 새로 넣지 않는다. 설계의 함수 유니크 인덱스는 `schema.sql` 에 없고 서버가 지킨다) | `interview_session_id, agent_recommendation_key` · `utterance_id` · `question_id` · `prepared_question_id` |
| `experienced_follow_up_adoption` | `experienced.ExpFollowUpAdoption` | 면접위원이 추천을 채택한 것. 기본 키 (`recommendation_id`, `employee_number`). 채택은 면접위원마다 따로다. `adoption_method` CLICK · SPOKEN(`POST /follow-ups/{EFR}/use`). 같은 채택이 겹쳐 들어와도 한 줄이다(그 면접 일정 줄을 잠근다) | - |
| `experienced_question_asked_mark` | `experienced.ExpQuestionAskedMark` | 면접위원마다의 물었음 표시(`EAM`). 질문(`EQI`) 또는 채택한 추천(`EFR`)마다 한 줄. `PATCH /questions/{id}` 와, Agent 가 맞춘 질문(메인 면접위원의 것)이 넣는다. 표시를 끄면 줄을 지운다(`ExpRoomQuestions`, `ExpRoomService`). 면접위원마다 한 질문에 한 줄인 것은 서버가 지킨다(그 면접 일정 줄을 잠근다. 설계의 함수 유니크 인덱스 둘은 `schema.sql` 에 없다) | `employee_number, question_id` · `employee_number, recommendation_id` · `question_id` · `recommendation_id` |
| `experienced_interviewer_memo` | `experienced.ExpInterviewerMemo` | 면접위원의 메모. 기본 키 (`interview_id`, `employee_number`). 내 메모 API(`/interviews/{EIV}/my-memo`)가 읽고 쓴다(다 지우면 NULL) | - |
| `experienced_interview_evaluation` | `experienced.ExpInterviewEvaluation` | 면접위원이 리포트 항목마다 적은 평가 글(1,000자). 기본 키 (`interview_id`, `employee_number`, `report_item_id`). 처음 적을 때의 항목 이름 · 순서를 함께 둔다. 글을 다 지우면 지움 표시, 다시 적으면 되살린다. **적은 본인만 본다**. 이 표가 원본이다(`ExpEvaluations`) | `report_item_id` |
| `experienced_interview_report` | `experienced.ExpInterviewReport` | 경력 면접 한 건의 AI 리포트. 기본 키 `interview_id`. 상태 `report_status`(PENDING · RUNNING · RETRY · SUCCEEDED · FAILED · SKIPPED), 내용 `content`(CLOB), 참고한 질문 수, 모델, 시도 횟수 · 마지막 시도 · 다음 시도, 실패 까닭, 만들지 않은 까닭 `skip_reason`(NO_AGENT · AGENT_OFF · LIVE_OFF). 방이 끝나면 넣고 `ExpReportWork` 가 조건을 단 고치기로 가져가 만든다. 관리자 > 경력 > 면접 평가와 면접위원 화면이 읽는다 | `report_status, next_attempt_at` |
| `experienced_mail_delivery` | `experienced.ExpMailDelivery` | AI 리포트를 면접위원에게 보내는 메일. 기본 키 (`interview_id`, `employee_number`). 상태 · 시도 횟수 · 마지막 시도 · 다음 시도 · 실패 까닭 · 보낸 때 · 받는 사람 주소 `recipient_email`(보낼 때 사내 사람 정보에서 읽어 남긴다. 2026-12-06). 제목 · 본문은 두지 않는다. `ExpMailWork` 가 넣고 보낸다([mail.md](mail.md)) | `delivery_status, next_attempt_at` |
| `experienced_applicant_import` | `experienced.ExpImport` | 경력 불러오기 기록(한 번에 한 줄). 기본 키는 글자 ID `import_id`(`EXI` + 날짜 + 경력용 시퀀스). 상태 `import_status`(RUNNING · SUCCEEDED · FAILED), 실패한 까닭, 수 일곱(받은 · 새로 받은 · 건너뛴 · 유형 없는 지원자, 새 첨부파일, 받은 면접 일정, 일정 알림. 끝날 때 채우고 실패하면 NULL), 끝난 때. 등록아이디가 사번이면 버튼, SYSTEM 이면 작업. 불러오는 중인 줄은 하나뿐이다(설계의 함수 유니크 인덱스는 엔티티로 적을 수 없어 `schema.sql` 에 없다. 서버 검사 `ExpImports`. Oracle 에는 `docs/db-v2/20261204/experienced-db.sql` 의 `exp_applicant_import_running_unique` 를 따로 만든다) | 기본 키 |
| `experienced_applicant_import_result` | `experienced.ExpImportResult` | 불러오기 × 받은 지원자 한 명의 결과. 기본 키 (`import_id`, `applicant_number`). `result_code`(NEW 새로 받음 · EXISTS 이미 있어 건너뜀), 그때의 이름, NEW 이면 그때 정한 유형 | 기본 키 |

정확한 컬럼은 `db/oracle/schema.sql` 을 본다(자동 생성본).

### 규칙

- 열거형은 이름 문자열(VARCHAR2(20))로 저장한다.
- JSON 모양 데이터는 CLOB 에 JSON 문자열로 저장한다(`JsonNodeConverter`). DB 에서 JSON 내부를 조건으로 조회하지 않는다.
- 시각은 업무 시간대(`app.time-zone`, 기본 Asia/Seoul)의 값으로 TIMESTAMP 에 저장한다(시간대 정보 없음).
- VARCHAR2 는 `(n CHAR)` 로 만들어지고 n 은 1000 이하다. 한글 1000자는 UTF-8 로 3000바이트라 Oracle 한도(4000바이트) 안에 든다.
- 예 · 아니오는 `Y` · `N` 한 글자(VARCHAR2(1))로 저장한다(`YnConverter`).
- **설계와 아직 다른 것(2026-12-11)**: 설계의 2026-12-09 "질문마다 페르소나"(질문 줄의 `persona_id` · `generated_question_set_id`, 묶음의 `persona_id` 없앰)는 표에 넣지 않았다. 지금은 묶음의 `persona_id` 와 옮겨 적은 질문의 연결로 같은 화면을 만든다. 설계 사본 `docs/db-v2/20261204/` 의 SQL 파일도 그래서 그 전 모양이다(그 폴더 README).
- 코드 그룹 30개와 그 코드 116개(새 구상 `system-db.sql` 의 시드. 2026-12-06 부터. 상태 배지 색 `STATUS_COLOR` · 추천 출처 · 말한 사람을 알아낸 방법 포함)는 그 그룹이 없으면 서버가 뜰 때 넣는다(모든 프로파일. `code.CodeInitializer`). 값은 리소스 `src/main/resources/code/code-defaults.tsv` 에 있고, 설계의 시드를 고치면 함께 고친다. 이미 있는 그룹은 건드리지 않는다. 에이전트의 처음 값보다 먼저 넣는다. 배지 색(`badge_tone`)은 `STATUS_COLOR` 의 코드를 가리키고, 앞 판의 시드로 들어가 아무도 고치지 않은 코드의 빈 배지 색은 서버가 뜰 때 시드 값으로 채운다. 화면은 `GET /api/v1/codes` 로 코드 전체를 읽어 이름 · 순서 · 배지 색을 쓴다(API 명세 16장).
- 견본 페르소나 다섯 가지는 `persona` 가 비어 있으면(지움 표시한 줄도 없으면) 서버가 뜰 때 넣는다(모든 프로파일). 2026-12-05에 페르소나 ID 가 숫자에서 글자로 바뀌어, 그 전에 만든 local 의 파일 H2(`data/`)는 표 모양이 맞지 않는다. `data/` 를 지우고(또는 옮겨 두고) 새로 띄운다. local 의 파일 H2(`data/`)에 옛 `IV_PERSONA` 가 남아 있어도 쓰지 않는다.
- 조회 방식(2026-12-04 결정): 저장 · 한 표 조회는 JPA, 두 표 이상을 묶는 목록 · 검색 · 페이지 · 집계는 MyBatis XML 매퍼(`src/main/resources/mapper`)다. 첫 매퍼는 면접위원 권한의 근거(사번마다 마지막 면접일)다(2026-12-06. `experienced.ExperiencedGrantQueryMapper`, `newgrad.NewGradGrantQueryMapper`. 로그인할 때마다 일정 표를 통째로 읽던 것을 `GROUP BY` 한 번으로 바꿨다. 의존성 · 설정 · 폴더도 이때 더했다). 둘째는 면접위원의 내 경력 면접 목록이다(2026-12-06. `experienced.ExperiencedMyQueryMapper` · `ExpMyInterviewList`. 섞은 데이터에서 돌려 보는 테스트는 `ExpMyInterviewListMixedDataTest`. "30일 뒤 숨기기" 규칙이 이 매퍼의 SQL 과 `ExpStore.Snapshot.hidden` 두 곳에 있다: 바꿀 때 함께 고친다). 셋째는 관리자 > 경력 > 면접 일정이다(2026-12-06. `experienced.ExperiencedScheduleQueryMapper` · `ExpScheduleList`. 테스트 `ExpScheduleListMixedDataTest`. 한 줄을 만드는 곳은 `ExpScheduleItems` 로 내 면접 목록과 함께 쓴다. 숨기기 규칙이 이 매퍼의 SQL 에도 있다). 이 API 는 2026-12-07 부터 기간(`from` · `to`)과 쪽(`page` · `size`)을 받는다. 하나도 주지 않을 때만 일정 전부가 응답에 실린다. 넷째는 경력 AI 리포트 목록이다(2026-12-06. 끝난 면접만 같은 매퍼의 `findEnded` 로 읽는다. 상태 판정 · 건수 · 페이지는 전과 같은 코드가 한다: 건수가 거르기 전 전체의 것이고, 숨기는 지원자의 면접은 빠져 읽는 줄이 쌓이지 않는다. 테스트 `ExpReportListMixedDataTest`). 다섯째는 경력 지원자 목록이다(2026-12-06. `experienced.ExperiencedApplicantQueryMapper` · `ExpApplicantList`. 전체 지원자는 상태를 가르는 좁은 칸만 매퍼로 읽어 건수를 세고, 화면에 보일 쪽의 지원자만 자세히 읽는다. 상태 판정은 전과 같은 코드가 한다. 숨기기 규칙이 이 매퍼의 SQL 에도 있다. 테스트 `ExpApplicantListMixedDataTest`). 여섯째는 면접위원의 내 신입 조 목록이다(2026-12-06. `newgrad.NewGradMyQueryMapper` · `NewGradMyGroupList`. 진행 중인 시즌에서 내가 면접위원인 조와 그 조의 지원자 · 면접위원만 읽는다. 테스트 `NewGradMyGroupListMixedDataTest`). 일곱째는 관리자 > 신입 > 면접 일정이다(2026-12-06. `newgrad.NewGradScheduleQueryMapper` · `NewGradStore.scheduleSnapshot`. 지원자는 일정 화면이 쓰는 칸만 읽는다. 테스트 `NewGradScheduleMixedDataTest`). 여덟째는 관리자 > 신입 > 지원자 · 질문 목록이다(2026-12-06. `newgrad.NewGradApplicantList`. 새 매퍼는 없다: 시즌 전체는 일곱째의 좁은 칸과 질문 묶음만 읽어 건수를 세고, 화면에 보일 쪽의 지원자만 지원자 정보를 읽는다. 사전 리포트의 내용은 읽지 않는다. 상태 판정은 전과 같은 코드가 한다. 테스트 `NewGradApplicantListMixedDataTest`). 이것으로 목록 화면은 모두 옮겼다. 옮기기 전에는 표를 통째로 읽어 메모리에서 걸러 데이터가 늘면 무거웠다(2026-12-06 에 쟀다: 지원자 약 1천 명에서 요청 하나가 300MB 가까이, 1만 명에서 3GB 를 잡았다). 옮길 때마다 옛 구현을 옆에 두고 불린 · 섞은 데이터에서 옛 응답과 새 응답이 한 글자도 다르지 않음을 견준 뒤, 옛 구현은 지웠다(2026-12-06). 그때의 테스트는 같은 데이터에서 새 구현을 조건마다 돌려 보는 테스트(`…MixedDataTest`)로 남겼다: 매퍼의 SQL 이 H2 에서 조건마다 실제로 돈다. 지원자 한 명의 팝업 · 찾기 · 내려받기는 2026-12-07 에 좁혔다(아래 두 항목. 이때 매퍼 `newgrad.NewGradQuestionQueryMapper` 를 더해 조회 매퍼 XML 은 여덟이다). 조 고치기의 저장 · 일정 파일 올리기 · 다시 만들기 예약은 아직 한 시즌을 통째로 읽는다. 재는 도구는 `src/test/java/com/interview/tools/ListScaleProbe`(`LIST_SCALE=1,40,170 ./gradlew test --tests "com.interview.tools.ListScaleProbe"`. 결과는 `build/list-scale.md`), 데이터 불리기는 `src/test/java/com/interview/support/DataMultiplier`, 조회를 또 옮길 때 옛 응답과 새 응답을 견주는 것은 `src/test/java/com/interview/support/ListParity` 다(옛 구현을 옆에 두고 견준 뒤 지운다). 매퍼의 SQL 은 Oracle 19c 와 H2 Oracle 호환 모드 양쪽에서 돌아야 한다. 규칙은 `AGENTS.md` 2.1절, 절차는 skill `add-query-mapper`. 매퍼 XML 의 표 · 칸 이름은 `OracleSchemaTest` · `validate` 가 검사하지 않으므로, Oracle 에서 확인할 때 매퍼를 쓰는 화면을 한 번씩 연다.
- 지원자 한 명을 다루는 것은 그 지원자의 줄만 읽는다(2026-12-07. 접수번호 · 지원자 ID 로 `… applicant_number IN (…)`). 대상: 관리자 지원자 팝업과 한 명 다시 만들기 · 고른 질문 다시 만들기 · 다시 추출(신입 `NewGradApplicantService`, 경력 `ExperiencedApplicantService`), 면접위원의 신입 조 지원자 · 다시 만들기 · 처음 질문으로 · 물었음 표시(`NewGradMyService`), 경력 면접 화면 · 다시 만들기 · 처음 질문으로 · 평가(`ExperiencedMyService`. 면접 키로 지원자를 먼저 찾는다 `ExpStore.forInterview`), 관리자 면접 평가 상세(`ExperiencedScheduleService.report`), 뒤에서 도는 사전 리포트 · 질문 만들기(`NewGradGeneration`, `ExpGeneration`). 앞 판은 시즌(경력은 전체) 지원자 모두의 지원자 정보 8종을 읽은 뒤 한 명을 골랐다. 신입의 면접 일정은 조와 면접일을 가르는 데 쓰여 시즌 전체를 그대로 읽는다(칸이 적다). 읽은 양은 `NewGradOneApplicantReadTest` · `ExperiencedOneInterviewReadTest` 가 Hibernate 통계로 센다(`support.EntityLoads`).
- 시즌(경력은 전체) 지원자를 훑어 상태 · 건수만 내는 곳은 좁은 칸과 집계만 읽는다(2026-12-07. 데이터가 많을 때 느렸다). 신입 시즌 목록 · 시즌 하나, 면접위원의 조 하나 · 물었음, 면접 일정의 면접위원 · 지원자 찾기 · 내려받기는 지원자를 일정 화면의 칸만 읽고(`NewGradStore.scheduleSnapshot`), 저녁 자동 생성의 남은 수 · 다음 하나 · 예약의 다음 하나 · 질문 내려받기는 질문 묶음만 읽는다(`NewGradQuestions.stateContext`. 접수할 하나는 그 지원자만 다시 읽어 접수한다). 경력 불러오기 카드의 줄 수는 COUNT 한 번이다(`ExperiencedApplicantQueryMapper.countImportView`). 시즌 전체 · 많은 지원자의 질문 수는 묶음과 질문을 묶어 한 번에 센다(`NewGradQuestionQueryMapper.countMainsOfSeason`, `ExperiencedApplicantQueryMapper.countMainsOfCurrentSets`. 앞 판은 묶음 ID 를 500개씩 IN 으로 넘겨 여러 번 셌고 시간 대부분이 여기였다). 경력은 지원자가 IN 한 번의 수(`Chunks.IN_LIMIT`)보다 많으면 질문 묶음 · 면접 방도 한 번에 읽어 거른다. 같은 결과인지는 `ExpImportViewMixedDataTest` · `ExpQuestionCountParityTest` · `NewGradOneApplicantReadTest` 가 본다.
- 경력의 숨기기 · 잠금이 보는 "마지막 면접일"은 맞춰진 일정(`match_status` = `MATCHED`)만으로 센다(2026-12-07. 새 구상 `experienced-db.md` 2절 4번). 겹친 일정 · 없는 면접 종류의 일정만 있는 지원자는 숨기지 않는다. 같은 규칙이 매퍼 셋(`ExperiencedScheduleQueryMapper` · `ExperiencedApplicantQueryMapper` · `ExperiencedMyQueryMapper`)과 `ExpStore.Snapshot` 에 있어 함께 고친다.
- 경력 일정 화면의 면접 종류는 일정 줄의 `agent_id`(불러올 때 맞춰 저장한 것)로 찾는다(2026-12-07). 면접 방 · 질문이 그 값을 쓰므로 화면도 같은 것을 보인다. `agent_id` 가 빈 줄(맞추지 못한 일정)만 유형 + 면접 종류 코드로 찾는다.
- 면접위원의 "처음 질문으로"는 다시 만든 질문 묶음을 지우지 않고 지난 줄(`is_current` = N)로 둔다(2026-12-07. 신입 · 경력. 새 구상 `new-grad-generation-db.md` 2절 6번). 질문 줄도 그대로다. 신입은 그 묶음의 질문에 한 물었음 표시만 지운다. 그래서 다시 만든 횟수는 이어서 세고, 지난 묶음이 쓴 에이전트 · 페르소나는 쓰인 것으로 남는다.
- 시퀀스 넷의 설정(1 ~ 99,999,999, 순환, 캐시 20. 새 구상 `sequences.md`)은 `schema.sql` 이 아니라 `design-constraints.sql` 의 첫 묶음(`ALTER SEQUENCE` 네 줄)이 넣는다(2026-12-07). `schema.sql` 은 Hibernate 가 `start with 1 increment by 1` 로만 만들기 때문이다. 서버도 번호를 8자리로 맞추므로(`DatedIdGenerator`) 이 문장을 돌리기 전에도 ID 는 깨지지 않는다.
- `permission_assignment` 의 `permission_code` 인덱스는 뺐다(2026-12-07. 설계에 없다. 유니크 제약이 같은 칸으로 시작한다). 앞 판의 `schema.sql` 로 만든 스키마에서는 `db/oracle/changes/20261207_drop_permission_code_index.sql` 을 한 번 돌린다.
- 처음 코드(`CodeDefaults`)에 새 코드가 생기면, 이미 있는 그룹에도 서버가 뜰 때 그 코드만 끝 순서로 더한다(2026-12-07). 있는 코드는 건드리지 않고, 지움 표시한 그룹 · 코드는 되살리지 않는다.
- 마감한 신입 채용 시즌을 목록에서 숨기는 30일은 마감일(`closed_at`)이 아니라 마감한 때(마감으로 바꾼 줄의 `updated_at`)부터 센다(2026-12-07. 새 구상 `new-grad-db.md` 3.1).
- 그 밖의 기준 데이터(`question_bank`)는 local 에서만 시드로 들어간다(`LocalSeedRunner`. 질문 은행은 비어 있을 때 기업경력의 직무 · 인성 면접 에이전트에 견본을 단다).
- 2026-12-06 전에 만든 local 의 파일 H2(`data/`)에는 걷어낸 `IV_` 표가 남아 있다. 쓰지 않지만 Oracle 과 맞추려면 `data/` 를 지우고 새로 띄운다. dev/prod 의 처음 관리자는 `INITIAL_ADMINS`(`app.permission.initial-admins`)로 넣고, 그 뒤는 관리자 화면(`/admin/users`)과 면접 일정이 권한 줄을 만든다. 사람 정보는 사내 USERS 를 읽는 `PersonDirectory` 구현이 있어야 한다([open-questions.md](open-questions.md)).

## 2. local: H2 (Oracle 호환 모드)

```
jdbc:h2:file:./data/interview;MODE=Oracle;DEFAULT_NULL_ORDERING=HIGH;AUTO_SERVER=TRUE
```

- `MODE=Oracle`: Oracle 문법·동작에 가깝게 한다. `DEFAULT_NULL_ORDERING=HIGH`: NULL 정렬을 Oracle 처럼(오름차순에서 맨 뒤).
- 방언은 `com.interview.common.H2OracleModeDialect`: H2 방언에서 페이지 문법만 `offset ? rows fetch next ? rows only` 로 바꾼 것이다(Oracle 호환 모드의 H2 가 `limit ?` 를 받지 않는다).
- H2 는 Oracle 이 아니다. 호환 모드로도 못 잡는 것: 빈 문자열 = NULL, VARCHAR2 4000바이트 한도, 식별자 30자 한도(12.1 이하), `IN` 1000개 한도. 이것들은 AGENTS.md 의 규칙과 `OracleSchemaTest` 로 막는다.

## 3. Oracle 로 전환 (dev / prod)

1. **스키마 만들기**: `db/oracle/schema.sql` 을 대상 스키마에서 실행한다(시퀀스 → 테이블 → 인덱스·유니크). 이어서 `db/oracle/design-constraints.sql` 을 실행한다(2026-12-06): 새 DB 설계(`docs/db-v2/20261204/*.sql`)에는 있고 엔티티로는 적을 수 없어 `schema.sql` 에 없는 CHECK 201개 · 외래 키 60개 · 유니크 인덱스 22개(함수 인덱스) · 인덱스 5개다. 표가 비어 있을 때 돌린다. 옛 판(표 이름이 `IV_` 로 시작)이 돌던 스키마라면 먼저 `db/oracle/changes/20261206_drop_iv_tables.sql` 로 옛 표 42개와 시퀀스 42개를 지운다(옛 데이터는 옮기지 않는다).
2. **환경변수**: `SPRING_PROFILES_ACTIVE=dev`(또는 `prod`), `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`. 개발(dev)은 표 이름에 `DEV_` 가 붙으므로 스크립트도 접두사를 붙인 판을 돌린다(아래 "운영과 개발이 DB 를 같이 쓴다").
3. 앱은 `ddl-auto=validate` 로 뜬다. 테이블·컬럼이 엔티티와 다르면 시작하지 못한다(오류 메시지에 어긋난 컬럼이 나온다).
4. 드라이버는 `ojdbc8`(Spring Boot 가 버전을 관리), 방언은 `Oracle12cDialect`(12c 이상의 `fetch first` 페이지 문법을 쓴다. 11g 면 `application-dev.yml` 의 `database-platform` 을 `Oracle10gDialect` 로 바꾼다).

이 PC 에 Oracle 이 없어 실제 Oracle 에서의 실행(스키마 생성, validate, 쿼리)은 **확인하지 못했다**. 반입 후 가장 먼저 확인할 것이다.

### schema.sql 을 다시 만드는 법

```bash
./gradlew generateOracleSchema
```

- `src/test/java/com/interview/tools/OracleSchemaGenerator` 가 엔티티를 스캔해 Hibernate 의 스키마 생성 결과를 Oracle 방언으로 출력한다. DB 연결이 필요 없다.
- 엔티티를 바꾸고 다시 만들지 않으면 `OracleSchemaTest.schemaFileIsUpToDate` 가 실패한다.
- 이 파일에는 표 접두사가 없다(운영용). 개발 DB 에는 `./gradlew generatePrefixedSchema` 로 만든 판을 돌린다(아래 "운영과 개발이 DB 를 같이 쓴다").

### 설계의 제약 · 인덱스 (design-constraints.sql)

```bash
./gradlew generateDesignConstraints
```

- `src/test/java/com/interview/tools/DesignConstraintsGenerator` 가 설계 SQL 과 `schema.sql` 을 견주어, 설계에만 있는 CHECK · 외래 키 · 인덱스를 `db/oracle/design-constraints.sql` 로 만든다. 엔티티나 설계 SQL 을 바꾸고 다시 만들지 않으면 `DesignConstraintsTest.fileIsUpToDate` 가 실패한다.
- **테스트 전체가 이 제약이 걸린 DB 에서 돈다**(`src/test/java/com/interview/support/DesignConstraintsOnH2`. 테스트 프로파일에서 서버가 뜰 때 H2 에 건다). 서버가 설계를 어기는 줄을 쓰면 그 기능의 테스트가 실패한다. 2026-12-06 에 처음 걸었을 때 실제 문제 둘을 찾아 고쳤다: 면접일이 앞당겨진 권한 줄의 끝이 시작보다 앞서는 것(`PermissionService.sync`), AI 리포트 · 메일을 다시 시도하려고 가져갈 때 다음 시도 때를 비우지 않는 것(`ExpInterviewReportRepository.claim`, `ExpMailDeliveryRepository.claim`).
- H2 가 받지 못하는 것은 함수 유니크 인덱스 22개뿐이다(`CASE WHEN` · `NVL`). 이것은 Oracle 에서만 걸리고, 그 규칙(지우지 않은 줄끼리 이름이 겹치지 않음 등)은 서버 검사와 잠금으로 지킨다.
- 부모 줄 없이 견본 줄만 넣는 테스트는 `ApiTestSupport.withoutForeignKeys` 로 그 넣기 동안만 외래 키 검사를 끈다. 서버 코드가 쓰는 줄에는 쓰지 않는다.
- 실제 Oracle 에서는 돌려 보지 못했다(정규식 CHECK 등 Oracle 문법은 설계 SQL 그대로다).
- **엔티티의 인덱스 이름은 설계의 이름과 같게 적는다**(2026-12-07). 견주기가 이름으로 하는 것이라, 이름만 다른 같은 칸의 인덱스가 엔티티에 있으면 두 파일에 함께 들어가고 Oracle 은 같은 칸 목록의 인덱스를 두 번 받지 않는다(ORA-01408. H2 는 받아 줘서 테스트 DB 로는 드러나지 않는다). 전에는 16개 가운데 11개가 그랬다(신입 사전 리포트 2 · 질문 묶음 4 · 질문 2, 경력 면접 방 · AI 리포트 · 메일 발송 하나씩). 엔티티 이름을 설계 이름으로 바꿨고, 만드는 도구는 이름이 달라도 같은 표 · 같은 칸의 인덱스 · 유니크 제약 · 기본 키가 `schema.sql` 에 있으면 그 인덱스를 넣지 않는다. 그런 것이 다시 생기면 `DesignConstraintsTest.designIndexesDoNotRepeatAnIndexTheSchemaAlreadyHasUnderAnotherName` 이 실패한다. 옛 이름으로 이미 만든 스키마가 있다면 그 11개는 이름만 다르다(`ALTER INDEX … RENAME TO …` 로 맞추거나 그대로 둬도 동작은 같다).
- **여러 서버가 같은 줄을 함께 가져가지 않게 하는 것은 조건부 UPDATE 다**(설계 `experienced-db.md` 2절 11번. JPQL `@Modifying`, 바뀐 줄이 1이면 내 것). AI 리포트 · 메일(`claim`), 사전 리포트 · 질문 묶음의 다시 시도(`claimRetry`. 경력 · 신입 넷. 2026-12-07: 전에는 읽고 나서 저장해 서버 둘이 같은 줄을 함께 돌릴 수 있었다. 범위가 `SELECTED` 인 질문 묶음은 다시 시도하지 않는다: 고른 질문 ID 가 그 서버의 메모리에만 있어, 만드는 중인 채 `selected-stale-minutes`(12분)가 지나면 실패로 둔다. 2026-12-10), 경력 첨부파일의 받기(`ExpAttachmentRepository.claimDownload`. 2026-12-07)가 그렇다.
- 경력 첨부파일의 `last_attempted_at` 은 받기 · 추출을 시작할 때 적는다(2026-12-07. 전에는 비어 있었다). 추출 중인 채 이 때부터 `app.experienced.extract-stuck-minutes` 가 지난 줄은 실패로 돌리고, 받기 전인 채 오래 남은 줄 가운데 받기를 시작한 적이 없는 것(`last_attempted_at` 이 비었다. 받기를 접수한 서버가 멈췄다)은 주기 작업(`ExpExtractRecovery`)이 다시 가져가 받고, 받기를 시작한 적이 있는 것(받다가 멈췄다)은 받기 실패(`DOWNLOAD_FAILED`)로 돌린다(2026-12-07. 시도 횟수 칸이 없어 다시 받게 두면 끝없이 되풀이된다). 받은 원본을 저장소에 두지 못한 것도 받기 실패로 적는다. 받기 실패는 화면의 다시 추출로 파일부터 다시 받는다.
- 받아 적은 말(`experienced_interview_utterance`)은 설계의 CHECK 가 받는 값으로 맞춰 넣는다(`ExpRoomCallbacks`. 2026-12-07): 모르는 화자는 `UNKNOWN`, 모르는 판정 방법 · `NONE` 은 비움, 말이 빈 줄은 넣지 않는다(원문이 비고 보정 글만 있으면 그 글을 원문 칸에 둔다). 원문 칸에 `nullable = false` 는 걸지 않았다(자유 입력 글자 칸. AGENTS.md 2장).

### 이미 운영 중인 DB 를 바꿀 때

`schema.sql` 은 "처음부터 만드는" 스크립트다. 운영 DB 에는 통째로 실행하지 않는다.

**바뀐 것만 적용한다(2026-12-14 사용자 결정 "수정 단계에서 삭제 되고, 추가 된 것 들만 디비에 적용할 수 있게")**: DB 모양을 바꾸는 단계마다 아래 1 ~ 4 의 변경 SQL(`changes/`)을 만든다. 무엇을 더하고 지웠는지는 docs 레포 `porting/DB-CHANGES.md` 에 단계 순서대로 쌓는다.

**비상용 다시 만들기**: DB 가 꼬여 단계별 SQL 로 맞출 수 없을 때만 쓴다(데이터가 모두 사라진다): `db/oracle/reset-app-tables.sql`(앱 표 58개 · 시퀀스 넷을 지움. 사내 사용자 · 부서 표는 건드리지 않음. 개발 DB 는 파일 안의 `prefix` 를 `DEV_` 로) → `schema.sql` → `design-constraints.sql` → 앱을 띄운다(코드 · 에이전트 · 페르소나 · 처음 관리자는 앱이 넣는다). 표를 더하거나 없애면 이 파일의 목록도 고친다(빠지면 `OracleSchemaTest.resetScriptCoversEverySchemaObject` 가 실패한다. 없앤 표는 목록에 남긴다).

1. 엔티티를 고치고 `./gradlew generateOracleSchema`.
2. `git diff db/oracle/schema.sql` 로 바뀐 부분을 본다.
3. 그 차이를 `ALTER TABLE ...` 문으로 옮겨 `db/oracle/changes/날짜_설명.sql` 로 저장한다(예: `20261120_add_interview_location.sql`). 지금 있는 것: `20261206_drop_iv_tables.sql`(옛 `IV_` 표 · 시퀀스 지우기), `20261207_drop_permission_code_index.sql`(권한 연결의 남는 인덱스 지우기), `20261209_experienced_report_items.sql` · `20261209_experienced_report_items-dev.sql`(경력 에이전트의 리포트 항목을 새 견본으로. 표는 그대로이고 데이터만 바꾼다), `20261211_drop_question_type_judgment.sql`(판단 결과 표 둘 지우기), `20261214_season_applicant_type.sql`(채용 시즌에 유형 칸. 이미 있는 시즌은 지원자 유형이 하나면 그 값, 아니면 OPEN).
   - 2026-12-14 부터는 한 파일에 `prefix` 변수를 두어 운영 · 개발 DB 에 같이 쓴다(표 이름을 문자열로 이어 붙여 `EXECUTE IMMEDIATE`). 이미 적용된 DB 에 다시 돌려도 되게 있는지 먼저 본다. 필수 칸은 NULL 허용으로 더하고 → 값을 채우고 → NOT NULL 로 바꾼다.
4. 배포 순서: ALTER 실행 → 앱 배포. 컬럼 삭제·이름 변경은 두 번에 나눈다(새 컬럼 추가 → 앱 배포 → 옛 컬럼 삭제).

Flyway 같은 마이그레이션 도구는 아직 넣지 않았다([open-questions.md](open-questions.md)).

### 운영과 개발이 DB 를 같이 쓴다

- 운영과 개발이 같은 Oracle 계정을 쓴다(2026-12-06 확인. 계정을 더 만들 수 없다). 표는 아직 만들기 전이다.
- 같은 표를 두 서버가 함께 쓰면 안 된다. 주기적으로 도는 일(리포트 · 메일 · 질문 만들기 등)과 서버가 뜰 때 넣는 처음 값이 두 서버에서 같은 줄을 건드린다. 개발 서버의 가짜 연동(`app.experienced.source=fake` 등)과 메일 `log` 모드가 운영 데이터를 바꿀 수 있다.
- 그래서 개발 서버와 로컬의 표 · 시퀀스 이름 앞에 `DEV_` 를 붙여 나눈다(2026-12-07). 운영은 접두사가 없다. 로컬은 PC 의 H2 를 쓰지만 같은 접두사를 쓴다: 로컬 PC 를 공용 DB 에 붙여도 운영의 표를 건드리지 않는다. 2026-12-07 전에 만든 로컬 H2 파일(`data/`)에는 접두사 없는 옛 표가 남는다. 쓰지 않으니 `data/` 를 지우고 새로 띄운다.
  - 값은 설정 `app.db.table-prefix`(환경변수 `DB_TABLE_PREFIX`) 하나다. dev · local 프로파일의 기본이 `DEV_` 이고 prod 와 테스트(`application-test.yml`)는 비어 있다. dev 인데 비었거나 prod 인데 값이 있으면 서버가 뜨지 않는다(`common.TablePrefixConfig`).
  - JPA 는 이름 규칙(`common.TablePrefixNamingStrategy`)이 표 · 시퀀스 이름 앞에 붙인다. 엔티티와 설계 문서의 이름은 그대로다. MyBatis 는 매퍼 XML 의 `${tablePrefix}` 자리에 같은 값을 넣는다(XML 을 읽을 때 한 번).
  - 개발 DB 에 돌릴 스크립트: `./gradlew generatePrefixedSchema` 가 `db/oracle` 의 스크립트(`schema.sql` · `design-constraints.sql` · `changes/`)에 접두사를 붙여 `build/db/oracle-prefixed/` 에 만든다. 표 · 시퀀스뿐 아니라 제약 · 인덱스 이름에도 붙는다(Oracle 은 한 계정 안에서 이 이름들도 겹치면 안 된다). 원본은 운영용으로 접두사 없이 둔다. 이 도구는 표를 만드는 문장(create · alter · drop, 제약, 인덱스)의 이름만 바꾸고 `SELECT` · `UPDATE` · `INSERT` 안의 이름은 바꾸지 않는다. 그래서 데이터를 바꾸는 변경 SQL 은 `DEV_` 를 붙인 판(파일 이름 끝 -dev)을 따로 둔다(예: `20261209_experienced_report_items-dev.sql`).
  - 확인한 것: H2 에 `DEV_` 를 넣고 DB 쪽(JPA · MyBatis)을 띄워 표 58개 · 시퀀스 4개가 접두사를 달고, 엔티티 58개의 JPA 조회와 조회 매퍼 여덟 가운데 일곱(`NewGradQuestionQueryMapper` 는 이 테스트에 아직 넣지 않았다)의 모든 문장이 그 표로 가고, 설계의 제약도 접두사 붙은 이름으로 걸린다(`TablePrefixContextTest`). 서버 전체를 띄워 처음 값이 접두사 붙은 표에 들어가는 것은 만들 때 한 번 보았다(테스트로 남기지는 않았다). 실제 Oracle 에서는 돌려 보지 못했다.
  - 나뉘지 않는 것: Redis 의 키, 첨부파일 폴더(`app.experienced.attachment-dir`)는 접두사와 무관하다. 개발과 운영이 같은 Redis · 같은 폴더를 쓰지 않게 따로 둔다.
- 구조를 바꿀 때는 옛 판 앱과 새 판 앱이 둘 다 도는 변경(늘리기 · 더하기 · 느슨하게 하기)만 한다.

## 4. Redis Sentinel

백엔드는 Redis 를 **refresh 토큰 저장**에만 쓴다(`auth.RedisTokenStore`, 키 `iv:refresh:<토큰>`, 값 사번(2026-12-06 사용자 id 에서 바꿈), TTL 14일). 방의 실시간 상태는 Agent 가 따로 Redis 에 둔다.

`application-dev.yml` / `application-prod.yml`:

```yaml
spring:
  redis:
    password: ${REDIS_PASSWORD:}
    timeout: 3s
    sentinel:
      master: ${REDIS_SENTINEL_MASTER}      # Sentinel 이 감시하는 마스터 이름
      nodes: ${REDIS_SENTINEL_NODES}        # host:port 를 쉼표로
      password: ${REDIS_SENTINEL_PASSWORD:} # Sentinel 자체에 암호가 있을 때
app:
  token-store:
    type: redis
```

- 클라이언트는 Lettuce(Spring Boot 기본). 연결은 처음 쓸 때 맺으므로 Redis 가 죽어 있어도 앱은 뜨지만, 로그인·토큰 갱신이 실패한다.
- Sentinel 이 아닌 단일 Redis 로 붙으려면 `sentinel` 블록 대신 `spring.redis.host`, `spring.redis.port` 를 쓴다.
- local 은 `app.token-store.type=memory` 라 Redis 를 쓰지 않는다(서버를 다시 띄우면 다시 로그인).
- 이 PC 에 Redis 가 없어 `RedisTokenStore` 는 **실행해 확인하지 못했다**.
