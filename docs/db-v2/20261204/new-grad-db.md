# 신입 지원자 DB(새 구상)

> **지난 설계 기록(2026-12-15)**: 이 문서는 그때 정한 것과 이유의 기록이다. 그 뒤에 바뀐 것이 모두 반영돼 있지는 않다. 지금 DB 의 모양은 `docs/db-spec-oracle.md`(명세) · `docs/database.md`(결정) · `db/oracle/schema.sql` 을 본다.
>
> 작성: 2026-12-04 · 브랜치 `db-review-20261204` · 기준: 사용자가 준 업로드 항목 목록(`upload-items.md`)과 같은 날 이야기한 것(`upload-items-vs-db.md` 3a절)
>
> 표별 칸(3절)과 생성 스크립트(`new-grad-db.sql`)는 `tools/db/build-newgrad-20261204.js` 가 한 곳에서 만든다. 칸을 바꿀 때는 그 스크립트를 고치고 `node tools/db/build-newgrad-20261204.js` 를 돌린다.
>
> **표시**: **(결정)** 사용자가 정한 것 · **(권장)** 내가 권한 것으로 아직 확인받지 않은 것 · **(임시)** 내가 임의로 정한 것.

## 1. 구성

신입 지원자 정보는 표 **9개**다 **(결정, 2026-12-04 사용자 제안)**. 모든 표를 접수번호로 잇는다.

| # | 표 | 화면 이름 | 원본 파일 | 한 지원자의 줄 |
|---|---|---|---|---|
| 1 | `new_grad_applicant` | 신입 지원자 | 기본사항 | 1 |
| 2 | `new_grad_applicant_basic` | 기본사항 | 기본사항 | 1 |
| 3 | `new_grad_applicant_education` | 학력사항 | 학력사항 | 여러 줄 |
| 4 | `new_grad_applicant_course` | 입력과목 | 입력과목 | 여러 줄 |
| 5 | `new_grad_applicant_certificate` | 어학및자격사항 | 어학및자격사항 | 여러 줄 |
| 6 | `new_grad_applicant_award` | 수상경력 | 수상경력 | 여러 줄 |
| 7 | `new_grad_applicant_activity` | 대내외활동 | 대내외활동 | 여러 줄 |
| 8 | `new_grad_applicant_career` | 경력사항 | 경력사항 | 여러 줄 |
| 9 | `new_grad_applicant_essay` | 에세이 | 에세이 | 1 |

```mermaid
erDiagram
    new_grad_recruitment ||--o{ new_grad_applicant : "recruitment_id"
    new_grad_applicant ||..|| new_grad_applicant_basic : "접수번호"
    new_grad_applicant ||..o{ new_grad_applicant_education : "접수번호"
    new_grad_applicant ||..o{ new_grad_applicant_course : "접수번호"
    new_grad_applicant ||..o{ new_grad_applicant_certificate : "접수번호"
    new_grad_applicant ||..o{ new_grad_applicant_award : "접수번호"
    new_grad_applicant ||..o{ new_grad_applicant_activity : "접수번호"
    new_grad_applicant ||..o{ new_grad_applicant_career : "접수번호"
    new_grad_applicant ||..o| new_grad_applicant_essay : "접수번호"

    new_grad_recruitment {
        VARCHAR2 recruitment_id PK "NGR + 날짜 + 순번"
        VARCHAR2 recruitment_name UK "시즌 이름"
        NUMBER recruitment_year "연도"
        VARCHAR2 recruitment_half "반기 H1 · H2"
        VARCHAR2 status "OPEN · CLOSED"
        TIMESTAMP closed_at "마감일(마지막 면접일 다음 날)"
        TIMESTAMP regeneration_scheduled_at
        TIMESTAMP regeneration_requested_at
        VARCHAR2 regeneration_requested_by
        VARCHAR2 is_deleted "Y · N"
        VARCHAR2 created_by
        TIMESTAMP created_at
        VARCHAR2 updated_by
        TIMESTAMP updated_at
    }
    new_grad_applicant {
        VARCHAR2 recruitment_id PK, FK
        VARCHAR2 applicant_number PK "접수번호"
        VARCHAR2 name "이름"
        VARCHAR2 applicant_type "유형"
        VARCHAR2 company_name "지원회사명"
        NUMBER recruitment_year "채용년도"
        VARCHAR2 recruitment_category "채용구분"
        VARCHAR2 recruitment_round "채용차수"
        VARCHAR2 apply_division "지원부문"
        VARCHAR2 job_group "그룹직군"
        VARCHAR2 job_category "지원직군"
    }
    new_grad_applicant_basic {
        VARCHAR2 recruitment_id PK, FK
        VARCHAR2 applicant_number PK
        VARCHAR2 etc "기본사항 나머지 58칸(3.3)"
    }
    new_grad_applicant_education {
        VARCHAR2 recruitment_id PK, FK
        VARCHAR2 applicant_number PK
        NUMBER sequence_number PK "순서"
    }
    new_grad_applicant_course {
        VARCHAR2 recruitment_id PK, FK
        VARCHAR2 applicant_number PK
        NUMBER sequence_number PK "줄 순서"
    }
    new_grad_applicant_certificate {
        VARCHAR2 recruitment_id PK, FK
        VARCHAR2 applicant_number PK
        NUMBER sequence_number PK "줄 순서"
    }
    new_grad_applicant_award {
        VARCHAR2 recruitment_id PK, FK
        VARCHAR2 applicant_number PK
        NUMBER sequence_number PK "입력순서"
    }
    new_grad_applicant_activity {
        VARCHAR2 recruitment_id PK, FK
        VARCHAR2 applicant_number PK
        NUMBER sequence_number PK "입력순서"
    }
    new_grad_applicant_career {
        VARCHAR2 recruitment_id PK, FK
        VARCHAR2 applicant_number PK
        NUMBER sequence_number PK "경력입력순서"
    }
    new_grad_applicant_essay {
        VARCHAR2 recruitment_id PK, FK
        VARCHAR2 applicant_number PK
    }
```

실선은 외래 키, 점선은 외래 키 없이 (채용 시즌, 접수번호) 글자로 잇는다는 뜻이다(2절 5번). 그림에는 키 칸만 적었다. 모든 칸은 3절에 있다. 2 ~ 9번 표도 모두 `recruitment_id` 로 채용 시즌을 가리키지만(외래 키), 그림이 복잡해지지 않게 선은 1번 표에만 그렸다.

### 1.1 채용 시즌 표

채용 시즌 표(`new_grad_recruitment`)는 `../20261201/db-design.md` 3.2a의 표를 가져와 이 구상에서 다시 정의한다. 칸은 3.1에 있다. 바꾼 것(2026-12-04 사용자 지시):

- **키 이름과 형식**: `id` NUMBER(19) → `recruitment_id` VARCHAR2(20 CHAR) **(결정)**. 값은 `NGR2026120400000001` 같은 모양이다. `NGR` + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리(앞을 0으로 채움)다 **(결정: 처음에 4자리로 정했다가 2026-12-04 시퀀스를 넷으로 나눠 쓰기로 하면서 8자리, `sequences.md`)**. 매기는 방법은 3.1. 신입 표 9개의 `recruitment_id` 도 같은 형식이다.
- **끝 다섯 칸의 순서**: 삭제 유무 · 등록아이디 · 등록일 · 수정아이디 · 수정일 순서로 옮겼다(다른 표와 같게). **삭제일 · 지운 사람 칸은 뺐다(결정, 2026-12-04 사용자 "삭제할 때 수정자 정보 남기니깐")**: 지우면 삭제 유무를 `Y` 로 바꾸고 수정아이디 · 수정일에 지운 사람 · 때를 남긴다. 지운 시즌은 더 고치지 않으므로 그 값이 그대로 남는다. `CHECK (is_deleted = 'N' OR (updated_by IS NOT NULL AND updated_at IS NOT NULL))`.
- **마감일(결정)**: `closed_at` 은 "마감한 때"가 아니라 마감일(그 시즌의 가장 마지막 면접일 다음 날 00:00, 2026-12-05 바꿈. 처음에는 + 3일)이다. 다시 열기는 없다. 면접 일정이 들어올 때마다 고친다. 마감한 사람 칸(`closed_by`)은 뺐다. 상세는 3.1.
- **상태에 준비 중을 더했다(결정)**: 준비 중 · 진행 중 · 마감. 반기와 상태는 코드로 관리한다(`codes.md` 2.1 · 2.2). 준비 중이 진행 중으로 바뀌는 때는 권장안(지원자 파일을 처음 올릴 때)으로 넣었다.
- 그 밖의 마감 · 지우기 · 다시 만들기 예약 규칙과 제약은 3.2a와 같다.

신입 지원자 표의 채용년도 · 채용구분 · 채용차수(파일의 값)와 이 표의 연도 · 반기(관리자가 정한 값)는 따로다. 파일 값으로 시즌을 검사할지는 4절 6번에서 정한다.

**지원자 파일을 올린 기록 표는 두지 않는다(결정, 2026-12-04 사용자 "빼줘". 일정 올린 기록과 같게)**: `../20261201/` 3.3 `new_grad_applicant_upload` 를 쓰지 않는다. 화면의 "지원자 파일" 카드(정보마다 누가 언제 올렸나)는 그 시즌 · 그 정보의 표에서 등록아이디 · 등록일이 가장 늦은 줄로 보인다(기본사항은 기본사항 표). 줄이 없으면 "올리지 않음". 올린 파일 이름 · 읽은 줄 수 · 그대로 둔 지원자 수는 남지 않고, 올린 그 자리에서 화면에 알리기만 한다.

`../20261201/` 의 `new_grad_applicant`(3.5)는 이 구성의 1 · 2번으로 나뉜다.

## 2. 공통 규칙

1. **키(결정, 2026-12-04 사용자가 권장안대로 정함)**: 기본 키는 (`recruitment_id`, `applicant_number`), 여러 줄인 표는 (`recruitment_id`, `applicant_number`, `sequence_number`)다. 사용자는 "접수번호로 잇는다"고 했다. 같은 접수번호가 다른 채용 시즌에 다시 나올 수 있으므로(2026-12-03 결정) 채용 시즌을 함께 둔다. 접수번호가 채용이 바뀌어도 겹치지 않는다고 확인되면 접수번호만으로 줄인다.
2. **신입 지원자 표에 두는 것(결정 · 권장)**: 사용자가 말한 "지원구분, 이름, 전체 공통항목". 여러 파일에 반복되는 채용 구분 넷(지원회사명 · 채용년도 · 채용구분 · 채용차수), 이름, 지원부문 · 그룹직군 · 지원직군과 유형이다. 값은 기본사항 파일에서 읽는다. 다른 파일에 같은 항목이 있어도 읽지 않는다 **(권장)**. 파일마다 값이 다를 때 어느 것을 믿을지 정하지 않아도 되게 하려는 것이다.
3. **저장하지 않는 것(권장)**:
   - 주민번호 · 생년월일: 접수번호로 잇는다. 읽지도 저장하지도 않는다.
   - 블라인드: 국적(`../20261201/` 3.4의 4번과 같다).
   - **병역 8개(병역사항 ~ 전역일)는 기본사항 표에 저장한다(결정, 2026-12-04 사용자 "기본 정보의 병역사항은 넣어주자")**. 전에는 블라인드라 뺐다. **일단 저장만 한다(결정, 2026-12-04)**: 사전 리포트 · 질문 만들기 · 면접위원 화면에 보내지 않고, 쓸지는 필요할 때 정한다(4절 9번).
   - **기본사항의 지원학력 학교 정보 14개(입학년월 ~ 지도교수)도 저장한다(결정, 2026-12-04 사용자 "일단은 저장해두고 필요시 사용여부를 정하자")**. 전에는 학력사항과 겹친다고 뺐다. 범위 안의 학교지역도 저장한다. **학력사항의 학교지역 · 학교지역코드도 저장한다(결정, 2026-12-04 사용자 "일단 저장하자")**. 이 14개도 쓸지는 필요할 때 정한다.
   - 개인 연락 · 민감 정보: 주소 · 연락처 · 이메일, 보훈 · 장애 · 저소득층.
   - 면접 · 질문에 쓰지 않는 것: 정보제공동의회사, 적성검사 응시 정보(응시지역 · 응시언어 · 영어사유 · 도움여부 · 요청사항).
   - 표마다 무엇을 뺐는지는 3절에 적었다.
4. **유형(결정 · 권장)**: 기본사항의 값으로 서버가 유형(공채 · 인턴 · 장학생)을 정해 신입 지원자 표 `applicant_type` 에 넣는다 **(결정)**. 어느 항목의 어떤 값이 어느 유형인지는 아직 모른다(채용구분인지도 확실하지 않다). 유형 코드 자체도 코드로 관리한다(코드 그룹 `APPLICANT_TYPE`, `codes.md` 2.3, 결정 2026-12-04. 처음 이름 `NEW_GRAD_APPLICANT_TYPE`). 판정 규칙은 코드 관리의 코드 그룹 하나에 둔다 **(권장)**:
   - 그룹 코드 `NEW_GRAD_APPLICANT_TYPE_RULE`, 이름 "신입 유형 판정" **(임시)**.
   - 코드 하나 = 규칙 하나. 추가 내용 1 = 기본사항 항목 이름(예 "채용구분"), 추가 내용 2 = 그 값, 추가 내용 3 = 유형 코드(`OPEN` · `INTERN` · `SCHOLARSHIP`). 순서가 앞인 규칙부터 맞춰 보고 처음 맞는 것을 쓴다.
   - 어느 규칙에도 맞지 않는 줄이 있으면 파일 전체를 거절한다(400 `APPLICANT_TYPE_INVALID`). 규칙이 하나도 없으면 기본사항을 올릴 수 없다(400 `APPLICANT_TYPE_RULE_EMPTY` **(임시)**).
5. **외래 키**: 모든 표 → 채용 시즌. 2 ~ 9번 표에서 1번 표로는 외래 키를 걸지 않는다 **(권장)**. 기본사항에 없는 접수번호의 줄도 받아 두고 화면에 "기본사항에 없는 접수번호 N명"으로 알리기 위해서다(`../20261201/` 3.4의 5번과 같다).
6. **형식**: 날짜 → `TIMESTAMP`, 긴 글 → `CLOB`, 년월 → `VARCHAR2(6 CHAR)`('YYYYMM', 예 `202603`. 2026-12-04 사용자 지시로 'YYYY-MM' 에서 바꿨다), 여부 → `VARCHAR2(1 CHAR)` `Y` · `N`. `../20261201/` 에 있던 칸은 그 형식 그대로다. **새로 생긴 칸의 길이 · 자리는 임시다**(값을 받아 보고 맞춘다).
7. **칸 이름**: 영어 단어를 줄이지 않는다(`../20261201/db-rules.md` 0절). 원본 항목 이름은 3절 표의 "원본 항목" 열에 적는다. 2026-12-02의 "원본 항목 이름을 적지 않는다"(`../20261201/db-rules.md` 0절 13번)는 항목 목록을 받았으므로 이 구상에서는 쓰지 않는다 **(권장)**.
8. **모든 표의 끝 다섯 칸(결정, 2026-12-04 사용자 지시)**: 삭제 유무(`is_deleted`), 등록아이디(`created_by`), 등록일(`created_at`), 수정아이디(`updated_by`), 수정일(`updated_at`). 사용자가 말한 순서대로 둔다. **다섯 칸 모두 비워 두지 않는다(NOT NULL)**.
   - 처음 넣을 때 수정아이디 · 수정일은 등록아이디 · 등록일과 같은 값을 넣는다(결정).
   - 사람이 아니라 시스템이 한 일(자동 마감 같은 일)은 사번 대신 `SYSTEM` 을 넣는다(결정. 값의 글자는 **(임시)**).
   - 화면에 등록 · 수정한 사람을 보일 때는 사번으로 사용자 표에서 이름을 찾는다. 사용자 표에 그 사번이 없으면(퇴사 등) 이름 자리에 `-` 를 보인다(결정, 2026-12-05 사용자 지시).
   - 삭제 유무는 `Y` · `N`, 넣을 때 `N`(기본값). 화면 · 질문 만들기 · 사전 리포트는 `N` 인 줄만 읽는다. 채용 시즌은 지우면 `Y` 가 되고, 지운 사람 · 때는 수정아이디 · 수정일에 남는다.
   - 신입 표 9개는 다시 올릴 때 줄을 실제로 지우고 새로 넣는다(2.1). 그래서 올리기만으로는 삭제 유무가 `Y` 인 줄이 생기지 않는다. 지원자 한 명을 화면에서 빼는 기능을 만들면 그때 쓴다.
   - **올린 기록 번호(`upload_id`)는 두지 않는다(결정, 2026-12-04 사용자 "기존 정보를 다 지우고 다시 업로드하기 때문에 필요 없어")**. 그 줄을 누가 언제 넣었는지는 등록아이디 · 등록일에 있다.
9. **시스템 계산 값의 기준일 (결정, 2026-12-05 사용자 "권장대로 하자")**: "졸업 후 경과(개월)"는 최종 졸업 연월부터 기준일까지의 개월 수다. 기준일은 기본사항 파일에 지원일이 있으면 그 날, 없으면 기본사항 줄의 등록일(올린 날)이다. 지원일 항목이 파일에 있는지는 받은 업로드 항목 목록(`upload-items.md`)에 없어 확인 전이다.

### 2.1 올리기

1. 파일 하나 = 정보 하나. 채용 시즌 하나에 올린다. 마감한 시즌에는 올릴 수 없다(409 `SEASON_CLOSED`).
2. **기본사항을 먼저 올린다(권장).** 그 시즌에 신입 지원자 줄이 하나도 없으면 다른 파일은 받지 않는다(409 `APPLICANT_BASIC_FIRST` **(임시)** "기본사항을 먼저 올려 주세요."). 다른 일곱 파일에는 유형이 없다고 보고, 접수번호로 신입 지원자 표에서 유형을 찾기 때문이다.
3. **기존 정보를 지우고 다시 넣는다(결정, 2026-12-04 사용자)**: 그 파일의 표에서 바꿀 줄을 실제로 지우고(DELETE) 파일의 줄을 새로 넣는다(한 트랜잭션). 새로 넣은 줄의 등록 · 수정 칸은 그 올리기의 사람 · 때다.
   - **바꿀 줄(권장, 확인 전)**: 파일에 든 유형의 지원자 줄(2026-12-03 "파일에 든 유형의 지원자 줄만 바꾼다"를 이어 감). 예: 인턴만 든 기본사항을 올리면 인턴 지원자 줄만 지우고 넣는다. 사용자가 말한 "다 지우고"가 그 시즌의 그 정보 전체라면 유형과 상관없이 모두 지운다.
   - 기본사항: 줄마다 유형을 정하고(2절 4번) 신입 지원자 표 · 기본사항 표를 함께 바꾼다. 앞에 있다가 새 파일에 없는 지원자는 신입 지원자 표에서도 빠진다(그 지원자의 면접 · 질문 처리는 `../20261201/` 3.24의 "지울 때"와 같다).
   - 나머지 일곱 파일: 파일의 접수번호를 신입 지원자 표에서 찾아 유형을 알아내고, 그 유형의 지원자 줄을 지우고 넣는다. 신입 지원자 표에 없는 접수번호의 줄도 받아 둔다.
4. 면접일이 지난 지원자의 줄은 지우지 않고 그대로 둔다(`../20261201/` 3.4 올리기 규칙 3과 같다).
5. 공통 지원자 표 · 면접 표는 새 구상에 없다. 사전 리포트 · 질문 묶음은 (시즌, 접수번호) 글자로 이 표를 가리킨다(`new-grad-generation-db.md` 2.3).


### 2.2 공통 지원자 표를 두지 않는다(결정)

`../20261201/` 의 공통 지원자 표(`applicant`, 3.24)와 면접 표는 새 구상에 두지 않는다. 신입 · 경력을 표부터 나눴고, 신입은 (시즌, 접수번호), 경력은 지원자ID · 면접 키로 잇는다(`iv-retirement.md` 1절, 2026-12-05). 그래서 유형은 신입 지원자 표 한 곳에만 있다.

## 3. 표별 칸

<!-- 표별 칸: tools/db/build-newgrad-20261204.js 가 만든다. 손으로 고치지 않는다 -->

### 3.1 `new_grad_recruitment` — 채용 시즌

신입 채용 한 번(예 2026년 하반기 신입 채용). 관리자가 신입 > 채용 시즌에서 만든다. 신입 표 9개가 `recruitment_id` 로 가리킨다. 마감 · 지우기 · 다시 만들기 예약 규칙은 `../20261201/db-design.md` 3.2a와 같다.

| 칸 | 형식 | NULL | 뜻 | 원본 항목 |
|---|---|---|---|---|
| `recruitment_id` | VARCHAR2(20 CHAR) | N | 채용 시즌 ID. `NGR` + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 번호 8자리(앞을 0으로 채움). 예 `NGR2026120400000001`. 만들 때 매기고 바꾸지 않는다 | - |
| `recruitment_name` | VARCHAR2(60 CHAR) | N | 채용 시즌 이름(예 "2026년 하반기 신입 채용"). 지우지 않은 시즌끼리 겹치지 않는다 | - |
| `recruitment_year` | NUMBER(4) | N | 연도(2000 ~ 2100) | - |
| `recruitment_half` | VARCHAR2(2 CHAR) | N | 반기 `H1`(상반기) · `H2`(하반기). 코드 그룹 `RECRUITMENT_HALF`(codes.md 2.1) | - |
| `status` | VARCHAR2(20 CHAR) | N | 상태 `READY`(준비 중) · `OPEN`(진행 중) · `CLOSED`(마감). 코드 그룹 `RECRUITMENT_STATUS`(codes.md 2.2). 만들 때 `READY`, 지원자 파일을 처음 올리면 `OPEN` | - |
| `closed_at` | TIMESTAMP | Y | 마감일. 이 시즌 면접 일정의 가장 마지막 면접일 다음 날 00:00. 이때 자동 마감한다. 면접 일정을 올리거나 고칠 때마다 서버가 다시 계산해 고친다. 일정이 없으면 NULL | - |
| `regeneration_scheduled_at` | TIMESTAMP | Y | 예약한 "확인 필요 모두 다시 만들기"를 시작할 때. 예약이 없으면 NULL | - |
| `regeneration_requested_at` | TIMESTAMP | Y | 그 예약을 한 때 | - |
| `regeneration_requested_by` | VARCHAR2(30 CHAR) | Y | 그 예약을 한 관리자의 사번 | - |
| `is_deleted` | VARCHAR2(1 CHAR) | N | 삭제 유무. `N` = 지금 시즌, `Y` = 지운 시즌. 만들 때 `N`(기본값). 지운 사람 · 때는 수정아이디 · 수정일에 남는다(지운 시즌은 더 고치지 않는다) | - |
| `created_by` | VARCHAR2(30 CHAR) | N | 등록아이디. 만든 관리자의 사번 | - |
| `created_at` | TIMESTAMP | N | 등록일. 만든 때 | - |
| `updated_by` | VARCHAR2(30 CHAR) | N | 수정아이디. 마지막으로 고친 관리자의 사번(마감 · 지우기 · 이 시즌의 올리기 · 조 고치기 · 다시 만들기). 만들 때는 등록아이디와 같다. 자동 마감처럼 시스템이 고치면 `SYSTEM` | - |
| `updated_at` | TIMESTAMP | N | 수정일. 마지막으로 고친 때. 만들 때는 등록일과 같다 | - |

- 제약: 기본 키 (`recruitment_id`), `CHECK (is_deleted IN ('Y', 'N'))`, `CHECK (REGEXP_LIKE(recruitment_id, '^NGR[0-9]{16}$'))`, `CHECK (recruitment_year BETWEEN 2000 AND 2100)`, `CHECK (recruitment_half IN ('H1', 'H2'))`, `CHECK (status IN ('READY', 'OPEN', 'CLOSED'))`, `CHECK ((regeneration_scheduled_at IS NULL AND regeneration_requested_at IS NULL AND regeneration_requested_by IS NULL) OR (regeneration_scheduled_at IS NOT NULL AND regeneration_requested_at IS NOT NULL AND regeneration_requested_by IS NOT NULL))`.
- **ID 매기기(결정, 2026-12-04 사용자 지시 "순번 대신 시퀀스, 빈자리는 0으로 채움")**: `'NGR' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(new_grad_sequence.NEXTVAL, 8, '0')`. 예 `NGR2026120400000001`.
  - 시퀀스는 신입용 공유 시퀀스 `new_grad_sequence`(1 ~ 99,999,999, 1씩, 다 쓰면 1로 돌아감)다. 신입 사전 리포트와 함께 쓴다(`sequences.md`, 결정 2026-12-04 사용자 "신입용 · 경력용 · 질문용 · 공용 시퀀스, 최대 8자리, 순환"). 그래서 번호가 4자리에서 8자리로 늘었다. 4자리로 자르면 공유 시퀀스의 큰 번호가 잘려 겹친다.
  - 시퀀스는 날짜가 바뀌어도 1로 돌아가지 않는다(결정, 2026-12-04 사용자 "이어지게 두어도 상관없어"). 다른 표와 나눠 쓰므로 시즌 ID의 번호는 띄엄띄엄이다. 번호는 겹치지 않게 하는 데만 쓰고 뜻을 두지 않는다.
- **지우지 않은 시즌끼리 이름이 겹치지 않는다**: 함수 유니크 인덱스 `new_grad_recruitment_recruitment_name_unique` `(CASE WHEN is_deleted = 'N' THEN recruitment_name END)`.
- **마감일(`closed_at`)**: 마감한 때가 아니라 **마감일**이다. **그 시즌의 가장 마지막 면접일 다음 날 00:00**이다 **(결정, 2026-12-05 사용자 "1번은 권장대로". 12/04의 "+3일"을 바꿈)**. 면접 일정(지원자 일정 · 면접위원 일정)을 올리거나 조를 고칠 때마다 서버가 다시 계산해 넣는다. 일정이 모두 없어지면 NULL. 상태와 상관없이 채운다.
  - 예: 마지막 면접일이 12/15이면 마감일은 12/16 00:00이다. 12/15 하루는 진행 중이다.
  - 자동 마감: 매일 0시 작업이 마감일이 지금 이하인 진행 중 시즌을 마감으로 바꾼다(수정아이디 `SYSTEM`). 목업의 자동 마감(마지막 면접일 다음 날)과 같다.
  - 면접위원 권한 만료(마지막 면접일 + 3일, `system-db.md` 2절 3번)와는 따로다.
  - 관리자가 직접 마감해도 마감일은 바꾸지 않는다. 누가 마감했는지는 수정아이디 · 수정일에 남는다(마감한 사람 칸 `closed_by` 는 뺐다, 결정 2026-12-04).
  - **다시 열기는 없다(결정 2026-12-04, 2026-12-05 다시 확인)**: 마감한 시즌은 다시 진행 중으로 돌리지 못한다. 마감한 시즌은 보기만 된다. 목업의 다시 열기는 뺀다.
  - **처음 상태는 준비 중(`READY`)**이다. 목업이 처음부터 진행 중으로 만드는 것은 설계에 맞춘다(2026-12-05).
  - 마감 30일 뒤 목록에서 숨기는 날은 `closed_at` 이 아니라 마감한 때(상태가 마감으로 바뀐 줄의 수정일)로 센다. 관리자가 일찍 마감하면 그날부터 센다 **(권장)**.
- 찾기용 인덱스: (`status`, `closed_at`)(자동 마감 작업, 마감 30일 뒤 숨김).

### 3.2 `new_grad_applicant` — 신입 지원자

원본 파일: 기본사항(지원자 줄을 만든다). 채용 시즌마다 지원자당 1줄. 여러 파일에 함께 나오는 공통 항목과 유형을 둔다. 목록 · 질문 · 면접 화면은 이 표를 읽는다. 목록의 전공계열 · 최종학력은 기본사항 표와 (시즌, 접수번호)로 이어 읽는다. **기본사항을 올릴 때만 줄을 만들고 고친다.**

| 칸 | 형식 | NULL | 뜻 | 원본 항목 |
|---|---|---|---|---|
| `recruitment_id` | VARCHAR2(20 CHAR) | N | 채용 시즌 → `new_grad_recruitment.recruitment_id`(3.1) | - |
| `applicant_number` | VARCHAR2(20 CHAR) | N | 접수번호 | 접수번호 |
| `name` | VARCHAR2(50 CHAR) | N | 이름 | 이름 |
| `applicant_type` | VARCHAR2(30 CHAR) | N | 유형 코드. 코드 그룹 `APPLICANT_TYPE`(codes.md 2.3)의 신입 코드(추가 내용 1 = `NEW_GRAD`)만 넣는다. DB의 `CHECK` 는 두지 않고 서버가 코드 그룹에서 확인한다(2026-12-05 사용자 "코드로 관리하자"). 처음 값: `OPEN`(공채) · `INTERN`(인턴) · `SCHOLARSHIP`(장학생). 기본사항의 값으로 서버가 정한다(규칙 4) | (판정) |
| `company_name` | VARCHAR2(100 CHAR) | Y | 지원회사명 | 지원회사명 |
| `recruitment_year` | NUMBER(4) | Y | 채용년도 | 채용년도 |
| `recruitment_category` | VARCHAR2(50 CHAR) | Y | 채용구분 | 채용구분 |
| `recruitment_round` | VARCHAR2(20 CHAR) | Y | 채용차수 | 채용차수 |
| `apply_division` | VARCHAR2(50 CHAR) | Y | 지원부문 | 지원부문 |
| `job_group` | VARCHAR2(50 CHAR) | Y | 그룹직군 | 그룹직군 |
| `job_category` | VARCHAR2(50 CHAR) | Y | 지원직군 | 지원직군 |
| `is_deleted` | VARCHAR2(1 CHAR) | N | 삭제 유무. `N` = 쓰는 줄, `Y` = 지운 줄. 넣을 때 `N`(기본값) | - |
| `created_by` | VARCHAR2(30 CHAR) | N | 등록아이디. 이 줄을 넣은 관리자(올린 사람)의 사번. 시스템이 넣으면 `SYSTEM` | - |
| `created_at` | TIMESTAMP | N | 등록일. 이 줄을 넣은 때(올린 때) | - |
| `updated_by` | VARCHAR2(30 CHAR) | N | 수정아이디. 마지막으로 고친 관리자의 사번. 처음 넣을 때는 등록아이디와 같다. 시스템이 고치면 `SYSTEM` | - |
| `updated_at` | TIMESTAMP | N | 수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 | - |

- 제약: 기본 키 (`recruitment_id`, `applicant_number`), `CHECK (is_deleted IN ('Y', 'N'))`.
- 외래 키: `recruitment_id` → `new_grad_recruitment.recruitment_id`.

### 3.3 `new_grad_applicant_basic` — 기본사항

원본 파일: 기본사항(90개). 채용 시즌마다 지원자당 1줄. 기본사항 파일에서 신입 지원자 표에 두지 않은 나머지 가운데 저장하는 것.

| 칸 | 형식 | NULL | 뜻 | 원본 항목 |
|---|---|---|---|---|
| `recruitment_id` | VARCHAR2(20 CHAR) | N | 채용 시즌 → `new_grad_recruitment.recruitment_id`(3.1) | - |
| `applicant_number` | VARCHAR2(20 CHAR) | N | 접수번호 | 접수번호 |
| `progress_stage` | VARCHAR2(50 CHAR) | Y | 진행단계 | 진행단계 |
| `pass_status` | VARCHAR2(50 CHAR) | Y | 합불상태 | 합불상태 |
| `apply_division_1` | VARCHAR2(50 CHAR) | Y | 지원부문_1(지원부문과 별도 항목. 뜻 확인 필요) | 지원부문_1 |
| `job_group_1` | VARCHAR2(50 CHAR) | Y | 그룹직군_1(그룹직군과 별도 항목. 뜻 확인 필요) | 그룹직군_1 |
| `major_field` | VARCHAR2(50 CHAR) | Y | 전공계열 | 전공계열 |
| `desired_job_1` | VARCHAR2(50 CHAR) | Y | 희망직군1 | 희망직군1 |
| `desired_job_2` | VARCHAR2(50 CHAR) | Y | 희망직군2 | 희망직군2 |
| `desired_job_3` | VARCHAR2(50 CHAR) | Y | 희망직군3 | 희망직군3 |
| `desired_region_1` | VARCHAR2(50 CHAR) | Y | 희망지역1 | 희망지역1 |
| `desired_region_2` | VARCHAR2(50 CHAR) | Y | 희망지역2 | 희망지역2 |
| `desired_region_3` | VARCHAR2(50 CHAR) | Y | 희망지역3 | 희망지역3 |
| `hobby_and_skill` | VARCHAR2(200 CHAR) | Y | 취미및특기 | 취미및특기 |
| `respected_person` | VARCHAR2(100 CHAR) | Y | 존경인물 | 존경인물 |
| `respected_reason` | CLOB | Y | 존경이유 | 존경이유 |
| `test_type` | VARCHAR2(50 CHAR) | Y | 검사유형 | 검사유형 |
| `job_posting_number` | VARCHAR2(50 CHAR) | Y | 지원공고번호 | 지원공고번호 |
| `final_education` | VARCHAR2(50 CHAR) | Y | 최종학력 | 최종학력 |
| `apply_education` | VARCHAR2(50 CHAR) | Y | 지원학력 | 지원학력 |
| `admission_year_month` | VARCHAR2(6 CHAR) | Y | 입학년월 'YYYYMM' | 입학년월 |
| `graduation_year_month` | VARCHAR2(6 CHAR) | Y | 졸업년월 'YYYYMM' | 졸업년월 |
| `graduation_status` | VARCHAR2(20 CHAR) | Y | 졸업여부 | 졸업여부 |
| `school_name` | VARCHAR2(100 CHAR) | Y | 학교명 | 학교명 |
| `major_name` | VARCHAR2(100 CHAR) | Y | 전공명 | 전공명 |
| `college_name` | VARCHAR2(100 CHAR) | Y | 단과대학 | 단과대학 |
| `school_region` | VARCHAR2(50 CHAR) | Y | 학교지역 | 학교지역 |
| `grade_point_maximum` | NUMBER(3,2) | Y | 만점학점 | 만점학점 |
| `grade_point_earned` | NUMBER(3,2) | Y | 취득학점 | 취득학점 |
| `grade_point_converted` | NUMBER(5,2) | Y | 환산학점 | 환산학점 |
| `academic_note` | CLOB | Y | 학업과정중특기사항 | 학업과정중특기사항 |
| `graduate_detail_major` | VARCHAR2(100 CHAR) | Y | 석사이상세부전공 | 석사이상세부전공 |
| `graduate_thesis_title` | VARCHAR2(300 CHAR) | Y | 석사이상논문명 | 석사이상논문명 |
| `advisor` | VARCHAR2(50 CHAR) | Y | 지도교수 | 지도교수 |
| `major_credit` | NUMBER(5,1) | Y | 전공이수학점 | 전공이수학점 |
| `major_grade_point_average` | NUMBER(5,2) | Y | 전공평균평점 | 전공평균평점 |
| `major_grade_point_maximum` | NUMBER(5,2) | Y | 전공만점 | 전공만점 |
| `major_grade_point_converted` | NUMBER(5,2) | Y | 전공환산학점 | 전공환산학점 |
| `liberal_credit` | NUMBER(5,1) | Y | 교양기타이수학점 | 교양기타이수학점 |
| `liberal_grade_point_average` | NUMBER(5,2) | Y | 교양기타평균평점 | 교양기타평균평점 |
| `liberal_grade_point_maximum` | NUMBER(5,2) | Y | 교양기타만점 | 교양기타만점 |
| `liberal_grade_point_converted` | NUMBER(5,2) | Y | 교양기타환산학점 | 교양기타환산학점 |
| `total_credit` | NUMBER(5,1) | Y | 전체이수학점 | 전체이수학점 |
| `total_grade_point_average` | NUMBER(5,2) | Y | 전체평균평점 | 전체평균평점 |
| `total_grade_point_maximum` | NUMBER(5,2) | Y | 전체만점 | 전체만점 |
| `total_grade_point_converted` | NUMBER(5,2) | Y | 전체환산학점 | 전체환산학점 |
| `main_activities` | CLOB | Y | 주요활동사항 | 주요활동사항 |
| `military_service_status` | VARCHAR2(20 CHAR) | Y | 병역사항(군필 · 미필 · 면제 · 비대상) | 병역사항 |
| `military_exemption_type` | VARCHAR2(20 CHAR) | Y | 비대상면제구분 | 비대상면제구분 |
| `military_exemption_reason` | VARCHAR2(200 CHAR) | Y | 면제세부사유 | 면제세부사유 |
| `military_branch` | VARCHAR2(20 CHAR) | Y | 군별 | 군별 |
| `military_discharge_type` | VARCHAR2(20 CHAR) | Y | 전역구분 | 전역구분 |
| `military_discharge_rank` | VARCHAR2(20 CHAR) | Y | 전역계급 | 전역계급 |
| `military_enlisted_at` | TIMESTAMP | Y | 입대일 | 입대일 |
| `military_discharged_at` | TIMESTAMP | Y | 전역일 | 전역일 |
| `required_language` | VARCHAR2(100 CHAR) | Y | 필수어학 | 필수어학 |
| `required_language_test_at` | TIMESTAMP | Y | 필수어학 응시일자 | 응시일자 |
| `required_language_grade` | VARCHAR2(30 CHAR) | Y | 필수어학 등급 | 등급 |
| `required_language_test_location` | VARCHAR2(100 CHAR) | Y | 필수어학 응시장소 | 응시장소 |
| `required_language_certificate_number` | VARCHAR2(50 CHAR) | Y | 필수어학 자격번호 | 자격번호 |
| `is_deleted` | VARCHAR2(1 CHAR) | N | 삭제 유무. `N` = 쓰는 줄, `Y` = 지운 줄. 넣을 때 `N`(기본값) | - |
| `created_by` | VARCHAR2(30 CHAR) | N | 등록아이디. 이 줄을 넣은 관리자(올린 사람)의 사번. 시스템이 넣으면 `SYSTEM` | - |
| `created_at` | TIMESTAMP | N | 등록일. 이 줄을 넣은 때(올린 때) | - |
| `updated_by` | VARCHAR2(30 CHAR) | N | 수정아이디. 마지막으로 고친 관리자의 사번. 처음 넣을 때는 등록아이디와 같다. 시스템이 고치면 `SYSTEM` | - |
| `updated_at` | TIMESTAMP | N | 수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 | - |

- 제약: 기본 키 (`recruitment_id`, `applicant_number`), `CHECK (is_deleted IN ('Y', 'N'))`.
- 외래 키: `recruitment_id` → `new_grad_recruitment.recruitment_id`. 접수번호로 신입 지원자 표에는 외래 키를 걸지 않는다(2절 5번).
- 저장하지 않는 원본 항목:
  - 지원회사명 · 채용년도 · 채용구분 · 채용차수: 신입 지원자 표에 한 번만 둔다
  - 접수번호: 키 칸
  - 생년월일: 저장하지 않는다(주민번호 · 생년월일. 접수번호로 잇는다)
  - 이름 · 지원부문 · 그룹직군 · 지원직군: 신입 지원자 표에 한 번만 둔다
  - 정보제공동의회사1 ~ 3: 저장하지 않는다(면접 · 질문에 쓰지 않는다)
  - 국적: 저장하지 않는다(블라인드)
  - 보훈구분 · 보훈번호 · 장애구분 · 장애등급: 저장하지 않는다(개인 연락 · 민감 정보)
  - 적성검사응시지역 · 응시언어 · 영어사유 · 도움여부 · 요청사항: 저장하지 않는다(면접 · 질문에 쓰지 않는다)
  - 저소득층여부 · 저소득층구분: 저장하지 않는다(개인 연락 · 민감 정보)
  - 우편번호 · 주소 · 주소상세 · 연락처 · 휴대폰 · 이메일1 · 이메일2: 저장하지 않는다(개인 연락 · 민감 정보)

### 3.4 `new_grad_applicant_education` — 학력사항

원본 파일: 학력사항(27개). 지원자당 여러 줄. 순번은 파일의 "순서"다.

| 칸 | 형식 | NULL | 뜻 | 원본 항목 |
|---|---|---|---|---|
| `recruitment_id` | VARCHAR2(20 CHAR) | N | 채용 시즌 → `new_grad_recruitment.recruitment_id`(3.1) | - |
| `applicant_number` | VARCHAR2(20 CHAR) | N | 접수번호 | 접수번호 |
| `sequence_number` | NUMBER(10) | N | 순번(파일의 "순서") | 순서 |
| `education_level` | VARCHAR2(30 CHAR) | Y | 학력 | 학력 |
| `admission_year_month` | VARCHAR2(6 CHAR) | Y | 입학년월 'YYYYMM' | 입학년월 |
| `graduation_year_month` | VARCHAR2(6 CHAR) | Y | 졸업년월 'YYYYMM' | 졸업년월 |
| `graduation_status` | VARCHAR2(20 CHAR) | Y | 졸업여부 | 졸업여부 |
| `school_code` | VARCHAR2(20 CHAR) | Y | 학교코드 | 학교코드 |
| `school_name` | VARCHAR2(100 CHAR) | Y | 학교명 | 학교명 |
| `is_apply_education` | VARCHAR2(1 CHAR) | Y | 지원학력여부 `Y` · `N` | 지원학력여부 |
| `major_field` | VARCHAR2(50 CHAR) | Y | 전공계열 | 전공계열 |
| `major_name` | VARCHAR2(100 CHAR) | Y | 전공명 | 전공명 |
| `college_name` | VARCHAR2(100 CHAR) | Y | 단과대학 | 단과대학 |
| `school_region_code` | VARCHAR2(20 CHAR) | Y | 학교지역코드 | 학교지역코드 |
| `school_region` | VARCHAR2(50 CHAR) | Y | 학교지역 | 학교지역 |
| `grade_point_maximum` | NUMBER(3,2) | Y | 만점학점 | 만점학점 |
| `grade_point_earned` | NUMBER(3,2) | Y | 취득학점 | 취득학점 |
| `grade_point_converted` | NUMBER(5,2) | Y | 환산학점 | 환산학점 |
| `academic_note` | CLOB | Y | 학업과정중특기사항 | 학업과정중특기사항 |
| `graduate_detail_major` | VARCHAR2(100 CHAR) | Y | 석사이상세부전공 | 석사이상세부전공 |
| `graduate_thesis_title` | VARCHAR2(300 CHAR) | Y | 석사이상논문명 | 석사이상논문명 |
| `advisor` | VARCHAR2(50 CHAR) | Y | 지도교수 | 지도교수 |
| `is_deleted` | VARCHAR2(1 CHAR) | N | 삭제 유무. `N` = 쓰는 줄, `Y` = 지운 줄. 넣을 때 `N`(기본값) | - |
| `created_by` | VARCHAR2(30 CHAR) | N | 등록아이디. 이 줄을 넣은 관리자(올린 사람)의 사번. 시스템이 넣으면 `SYSTEM` | - |
| `created_at` | TIMESTAMP | N | 등록일. 이 줄을 넣은 때(올린 때) | - |
| `updated_by` | VARCHAR2(30 CHAR) | N | 수정아이디. 마지막으로 고친 관리자의 사번. 처음 넣을 때는 등록아이디와 같다. 시스템이 고치면 `SYSTEM` | - |
| `updated_at` | TIMESTAMP | N | 수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 | - |

- 제약: 기본 키 (`recruitment_id`, `applicant_number`, `sequence_number`), `CHECK (is_deleted IN ('Y', 'N'))`, `CHECK (is_apply_education IS NULL OR is_apply_education IN ('Y', 'N'))`.
- 외래 키: `recruitment_id` → `new_grad_recruitment.recruitment_id`. 접수번호로 신입 지원자 표에는 외래 키를 걸지 않는다(2절 5번).
- 저장하지 않는 원본 항목:
  - 지원회사명 · 채용년도 · 채용구분 · 채용차수: 신입 지원자 표에 한 번만 둔다
  - 접수번호: 키 칸
  - 주민번호: 저장하지 않는다(주민번호 · 생년월일. 접수번호로 잇는다)
  - 이름: 신입 지원자 표에 한 번만 둔다

### 3.5 `new_grad_applicant_course` — 입력과목

원본 파일: 입력과목(21개). 지원자당 여러 줄. 파일에 순서 항목이 없어 올릴 때 파일의 줄 순서대로 순번을 매긴다.

| 칸 | 형식 | NULL | 뜻 | 원본 항목 |
|---|---|---|---|---|
| `recruitment_id` | VARCHAR2(20 CHAR) | N | 채용 시즌 → `new_grad_recruitment.recruitment_id`(3.1) | - |
| `applicant_number` | VARCHAR2(20 CHAR) | N | 접수번호 | 접수번호 |
| `sequence_number` | NUMBER(10) | N | 순번(올릴 때 파일의 줄 순서대로 매김) | - |
| `grade_year` | NUMBER(2) | Y | 학년 | 학년 |
| `course_year` | NUMBER(4) | Y | 수강년도 | 수강년도 |
| `semester` | VARCHAR2(10 CHAR) | Y | 학기 | 학기 |
| `course_type` | VARCHAR2(20 CHAR) | Y | 구분(전공필수 · 전공선택 등) | 구분 |
| `course_name` | VARCHAR2(100 CHAR) | Y | 전공과목명 | 전공과목명 |
| `credit` | NUMBER(3,1) | Y | 취득학점(이수학점, 예 3) | 취득학점 |
| `grade` | VARCHAR2(5 CHAR) | Y | 취득학점_1(성적, 예 A+) | 취득학점_1 |
| `remark` | VARCHAR2(200 CHAR) | Y | 비고 | 비고 |
| `school_name` | VARCHAR2(100 CHAR) | Y | 학교 | 학교 |
| `major_field` | VARCHAR2(50 CHAR) | Y | 전공계열 | 전공계열 |
| `major_name` | VARCHAR2(100 CHAR) | Y | 전공 | 전공 |
| `is_deleted` | VARCHAR2(1 CHAR) | N | 삭제 유무. `N` = 쓰는 줄, `Y` = 지운 줄. 넣을 때 `N`(기본값) | - |
| `created_by` | VARCHAR2(30 CHAR) | N | 등록아이디. 이 줄을 넣은 관리자(올린 사람)의 사번. 시스템이 넣으면 `SYSTEM` | - |
| `created_at` | TIMESTAMP | N | 등록일. 이 줄을 넣은 때(올린 때) | - |
| `updated_by` | VARCHAR2(30 CHAR) | N | 수정아이디. 마지막으로 고친 관리자의 사번. 처음 넣을 때는 등록아이디와 같다. 시스템이 고치면 `SYSTEM` | - |
| `updated_at` | TIMESTAMP | N | 수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 | - |

- 제약: 기본 키 (`recruitment_id`, `applicant_number`, `sequence_number`), `CHECK (is_deleted IN ('Y', 'N'))`.
- 외래 키: `recruitment_id` → `new_grad_recruitment.recruitment_id`. 접수번호로 신입 지원자 표에는 외래 키를 걸지 않는다(2절 5번).
- 저장하지 않는 원본 항목:
  - 회사 · 회사코드 · 채용년도 · 채용구분 · 채용차수 · 공고번호 · 지원부문: 신입 지원자 표에 한 번만 둔다
  - 접수번호: 키 칸
  - 주민번호: 저장하지 않는다(주민번호 · 생년월일. 접수번호로 잇는다)
  - 성명: 신입 지원자 표에 한 번만 둔다

### 3.6 `new_grad_applicant_certificate` — 어학및자격사항

원본 파일: 어학및자격사항(18개). 지원자당 여러 줄. 파일에 순서 항목이 없어 올릴 때 파일의 줄 순서대로 순번을 매긴다.

| 칸 | 형식 | NULL | 뜻 | 원본 항목 |
|---|---|---|---|---|
| `recruitment_id` | VARCHAR2(20 CHAR) | N | 채용 시즌 → `new_grad_recruitment.recruitment_id`(3.1) | - |
| `applicant_number` | VARCHAR2(20 CHAR) | N | 접수번호 | 접수번호 |
| `sequence_number` | NUMBER(10) | N | 순번(올릴 때 파일의 줄 순서대로 매김) | - |
| `category` | VARCHAR2(20 CHAR) | Y | GBN(어학 · 자격증 구분으로 본다. 확인 필요) | GBN |
| `certificate_name` | VARCHAR2(100 CHAR) | Y | 자격종류 | 자격종류 |
| `certificate_grade` | VARCHAR2(30 CHAR) | Y | 자격등급 | 자격등급 |
| `score` | NUMBER(6,1) | Y | 자격취득점수 | 자격취득점수 |
| `maximum_score` | NUMBER(6,1) | Y | 자격만점 | 자격만점 |
| `acquired_at` | TIMESTAMP | Y | 취득일자 | 취득일자 |
| `certificate_number` | VARCHAR2(50 CHAR) | Y | 취득번호 | 취득번호 |
| `test_location` | VARCHAR2(100 CHAR) | Y | 응시장소 | 응시장소 |
| `is_deleted` | VARCHAR2(1 CHAR) | N | 삭제 유무. `N` = 쓰는 줄, `Y` = 지운 줄. 넣을 때 `N`(기본값) | - |
| `created_by` | VARCHAR2(30 CHAR) | N | 등록아이디. 이 줄을 넣은 관리자(올린 사람)의 사번. 시스템이 넣으면 `SYSTEM` | - |
| `created_at` | TIMESTAMP | N | 등록일. 이 줄을 넣은 때(올린 때) | - |
| `updated_by` | VARCHAR2(30 CHAR) | N | 수정아이디. 마지막으로 고친 관리자의 사번. 처음 넣을 때는 등록아이디와 같다. 시스템이 고치면 `SYSTEM` | - |
| `updated_at` | TIMESTAMP | N | 수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 | - |

- 제약: 기본 키 (`recruitment_id`, `applicant_number`, `sequence_number`), `CHECK (is_deleted IN ('Y', 'N'))`.
- 외래 키: `recruitment_id` → `new_grad_recruitment.recruitment_id`. 접수번호로 신입 지원자 표에는 외래 키를 걸지 않는다(2절 5번).
- 저장하지 않는 원본 항목:
  - 지원회사명 · 채용년도 · 채용구분 · 채용차수 · 지원부문 · 그룹직군 · 지원직군: 신입 지원자 표에 한 번만 둔다
  - 접수번호: 키 칸
  - 생년월일: 저장하지 않는다(주민번호 · 생년월일. 접수번호로 잇는다)
  - 이름: 신입 지원자 표에 한 번만 둔다

### 3.7 `new_grad_applicant_award` — 수상경력

원본 파일: 수상경력(14개). 지원자당 여러 줄. 순번은 파일의 "입력순서"다.

| 칸 | 형식 | NULL | 뜻 | 원본 항목 |
|---|---|---|---|---|
| `recruitment_id` | VARCHAR2(20 CHAR) | N | 채용 시즌 → `new_grad_recruitment.recruitment_id`(3.1) | - |
| `applicant_number` | VARCHAR2(20 CHAR) | N | 접수번호 | 접수번호 |
| `sequence_number` | NUMBER(10) | N | 순번(파일의 "입력순서") | 입력순서 |
| `award_type` | VARCHAR2(20 CHAR) | Y | 구분 | 구분 |
| `award_year_month` | VARCHAR2(6 CHAR) | Y | 수상년월 'YYYYMM' | 수상년월 |
| `award_name` | VARCHAR2(200 CHAR) | Y | 수상명 | 수상명 |
| `award_organization` | VARCHAR2(100 CHAR) | Y | 수상단체 | 수상단체 |
| `award_detail` | CLOB | Y | 수상상세설명 | 수상상세설명 |
| `season_id` | VARCHAR2(50 CHAR) | Y | SEASONID(뜻 확인 필요) | SEASONID |
| `is_deleted` | VARCHAR2(1 CHAR) | N | 삭제 유무. `N` = 쓰는 줄, `Y` = 지운 줄. 넣을 때 `N`(기본값) | - |
| `created_by` | VARCHAR2(30 CHAR) | N | 등록아이디. 이 줄을 넣은 관리자(올린 사람)의 사번. 시스템이 넣으면 `SYSTEM` | - |
| `created_at` | TIMESTAMP | N | 등록일. 이 줄을 넣은 때(올린 때) | - |
| `updated_by` | VARCHAR2(30 CHAR) | N | 수정아이디. 마지막으로 고친 관리자의 사번. 처음 넣을 때는 등록아이디와 같다. 시스템이 고치면 `SYSTEM` | - |
| `updated_at` | TIMESTAMP | N | 수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 | - |

- 제약: 기본 키 (`recruitment_id`, `applicant_number`, `sequence_number`), `CHECK (is_deleted IN ('Y', 'N'))`.
- 외래 키: `recruitment_id` → `new_grad_recruitment.recruitment_id`. 접수번호로 신입 지원자 표에는 외래 키를 걸지 않는다(2절 5번).
- 저장하지 않는 원본 항목:
  - 지원회사명 · 채용년도 · 채용구분 · 채용차수: 신입 지원자 표에 한 번만 둔다
  - 접수번호: 키 칸
  - 생년월일: 저장하지 않는다(주민번호 · 생년월일. 접수번호로 잇는다)
  - 이름: 신입 지원자 표에 한 번만 둔다

### 3.8 `new_grad_applicant_activity` — 대내외활동

원본 파일: 대내외활동(19개). 지원자당 여러 줄. 순번은 파일의 "입력순서"다.

| 칸 | 형식 | NULL | 뜻 | 원본 항목 |
|---|---|---|---|---|
| `recruitment_id` | VARCHAR2(20 CHAR) | N | 채용 시즌 → `new_grad_recruitment.recruitment_id`(3.1) | - |
| `applicant_number` | VARCHAR2(20 CHAR) | N | 접수번호 | 접수번호 |
| `sequence_number` | NUMBER(10) | N | 순번(파일의 "입력순서") | 입력순서 |
| `category_code` | VARCHAR2(20 CHAR) | Y | GBNCD(구분의 코드로 본다. 확인 필요) | GBNCD |
| `category` | VARCHAR2(20 CHAR) | Y | 구분 | 구분 |
| `activity_type` | VARCHAR2(30 CHAR) | Y | 활동구분 | 활동구분 |
| `start_year_month` | VARCHAR2(6 CHAR) | Y | 시작년월 'YYYYMM' | 시작년월 |
| `end_year_month` | VARCHAR2(6 CHAR) | Y | 종료년월 'YYYYMM' | 종료년월 |
| `activity_name` | VARCHAR2(200 CHAR) | Y | 활동명 | 활동명 |
| `activity_detail` | CLOB | Y | 활동상세설명 | 활동상세설명 |
| `is_deleted` | VARCHAR2(1 CHAR) | N | 삭제 유무. `N` = 쓰는 줄, `Y` = 지운 줄. 넣을 때 `N`(기본값) | - |
| `created_by` | VARCHAR2(30 CHAR) | N | 등록아이디. 이 줄을 넣은 관리자(올린 사람)의 사번. 시스템이 넣으면 `SYSTEM` | - |
| `created_at` | TIMESTAMP | N | 등록일. 이 줄을 넣은 때(올린 때) | - |
| `updated_by` | VARCHAR2(30 CHAR) | N | 수정아이디. 마지막으로 고친 관리자의 사번. 처음 넣을 때는 등록아이디와 같다. 시스템이 고치면 `SYSTEM` | - |
| `updated_at` | TIMESTAMP | N | 수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 | - |

- 제약: 기본 키 (`recruitment_id`, `applicant_number`, `sequence_number`), `CHECK (is_deleted IN ('Y', 'N'))`.
- 외래 키: `recruitment_id` → `new_grad_recruitment.recruitment_id`. 접수번호로 신입 지원자 표에는 외래 키를 걸지 않는다(2절 5번).
- 저장하지 않는 원본 항목:
  - 지원회사명 · 채용년도 · 채용구분 · 채용차수 · 지원학력 · 지원부문 · 그룹직군 · 지원직군: 신입 지원자 표에 한 번만 둔다
  - 접수번호: 키 칸
  - 생년월일: 저장하지 않는다(주민번호 · 생년월일. 접수번호로 잇는다)
  - 이름: 신입 지원자 표에 한 번만 둔다

### 3.9 `new_grad_applicant_career` — 경력사항

원본 파일: 경력사항(21개). 지원자당 여러 줄. 순번은 파일의 "경력입력순서"다.

| 칸 | 형식 | NULL | 뜻 | 원본 항목 |
|---|---|---|---|---|
| `recruitment_id` | VARCHAR2(20 CHAR) | N | 채용 시즌 → `new_grad_recruitment.recruitment_id`(3.1) | - |
| `applicant_number` | VARCHAR2(20 CHAR) | N | 접수번호 | 접수번호 |
| `sequence_number` | NUMBER(10) | N | 순번(파일의 "경력입력순서") | 경력입력순서 |
| `company_name` | VARCHAR2(100 CHAR) | Y | 근무처 | 근무처 |
| `is_employed` | VARCHAR2(1 CHAR) | Y | 재직여부 `Y` · `N` | 재직여부 |
| `join_year_month` | VARCHAR2(6 CHAR) | Y | 입사년월 'YYYYMM' | 입사년월 |
| `leave_year_month` | VARCHAR2(6 CHAR) | Y | 퇴직년월 'YYYYMM'. 재직 중이면 NULL | 퇴직년월 |
| `department` | VARCHAR2(100 CHAR) | Y | 부서명 | 부서명 |
| `position` | VARCHAR2(50 CHAR) | Y | 직위 | 직위 |
| `job_duty` | VARCHAR2(100 CHAR) | Y | 직무 | 직무 |
| `location` | VARCHAR2(100 CHAR) | Y | 소재지 | 소재지 |
| `is_intern` | VARCHAR2(1 CHAR) | Y | 인턴여부 `Y` · `N` | 인턴여부 |
| `career_detail` | CLOB | Y | 경력상세설명 | 경력상세설명 |
| `is_deleted` | VARCHAR2(1 CHAR) | N | 삭제 유무. `N` = 쓰는 줄, `Y` = 지운 줄. 넣을 때 `N`(기본값) | - |
| `created_by` | VARCHAR2(30 CHAR) | N | 등록아이디. 이 줄을 넣은 관리자(올린 사람)의 사번. 시스템이 넣으면 `SYSTEM` | - |
| `created_at` | TIMESTAMP | N | 등록일. 이 줄을 넣은 때(올린 때) | - |
| `updated_by` | VARCHAR2(30 CHAR) | N | 수정아이디. 마지막으로 고친 관리자의 사번. 처음 넣을 때는 등록아이디와 같다. 시스템이 고치면 `SYSTEM` | - |
| `updated_at` | TIMESTAMP | N | 수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 | - |

- 제약: 기본 키 (`recruitment_id`, `applicant_number`, `sequence_number`), `CHECK (is_deleted IN ('Y', 'N'))`, `CHECK (is_employed IS NULL OR is_employed IN ('Y', 'N'))`, `CHECK (is_intern IS NULL OR is_intern IN ('Y', 'N'))`.
- 외래 키: `recruitment_id` → `new_grad_recruitment.recruitment_id`. 접수번호로 신입 지원자 표에는 외래 키를 걸지 않는다(2절 5번).
- 저장하지 않는 원본 항목:
  - 지원회사명 · 채용년도 · 채용구분 · 채용차수 · 지원부문 · 그룹직군 · 지원직군: 신입 지원자 표에 한 번만 둔다
  - 접수번호: 키 칸
  - 주민번호: 저장하지 않는다(주민번호 · 생년월일. 접수번호로 잇는다)
  - 이름: 신입 지원자 표에 한 번만 둔다

### 3.10 `new_grad_applicant_essay` — 에세이

원본 파일: 에세이(16개). 채용 시즌마다 지원자당 1줄.

| 칸 | 형식 | NULL | 뜻 | 원본 항목 |
|---|---|---|---|---|
| `recruitment_id` | VARCHAR2(20 CHAR) | N | 채용 시즌 → `new_grad_recruitment.recruitment_id`(3.1) | - |
| `applicant_number` | VARCHAR2(20 CHAR) | N | 접수번호 | 접수번호 |
| `rw` | VARCHAR2(50 CHAR) | Y | RW(뜻 확인 필요) | RW |
| `essay_topic_1` | VARCHAR2(500 CHAR) | Y | 에세이주제1 | 에세이주제1 |
| `essay_1` | CLOB | Y | 에세이1 | 에세이1 |
| `essay_topic_2` | VARCHAR2(500 CHAR) | Y | 에세이주제2 | 에세이주제2 |
| `essay_2` | CLOB | Y | 에세이2 | 에세이2 |
| `essay_topic_3` | VARCHAR2(500 CHAR) | Y | 에세이주제3 | 에세이주제3 |
| `essay_3` | CLOB | Y | 에세이3 | 에세이3 |
| `essay_topic_4` | VARCHAR2(500 CHAR) | Y | 에세이주제4 | 에세이주제4 |
| `essay_4` | CLOB | Y | 에세이4 | 에세이4 |
| `is_deleted` | VARCHAR2(1 CHAR) | N | 삭제 유무. `N` = 쓰는 줄, `Y` = 지운 줄. 넣을 때 `N`(기본값) | - |
| `created_by` | VARCHAR2(30 CHAR) | N | 등록아이디. 이 줄을 넣은 관리자(올린 사람)의 사번. 시스템이 넣으면 `SYSTEM` | - |
| `created_at` | TIMESTAMP | N | 등록일. 이 줄을 넣은 때(올린 때) | - |
| `updated_by` | VARCHAR2(30 CHAR) | N | 수정아이디. 마지막으로 고친 관리자의 사번. 처음 넣을 때는 등록아이디와 같다. 시스템이 고치면 `SYSTEM` | - |
| `updated_at` | TIMESTAMP | N | 수정일. 마지막으로 고친 때. 처음 넣을 때는 등록일과 같다 | - |

- 제약: 기본 키 (`recruitment_id`, `applicant_number`), `CHECK (is_deleted IN ('Y', 'N'))`.
- 외래 키: `recruitment_id` → `new_grad_recruitment.recruitment_id`. 접수번호로 신입 지원자 표에는 외래 키를 걸지 않는다(2절 5번).
- 저장하지 않는 원본 항목:
  - 지원회사명 · 채용년도 · 채용구분 · 채용차수: 신입 지원자 표에 한 번만 둔다
  - 접수번호: 키 칸
  - 주민번호: 저장하지 않는다(주민번호 · 생년월일. 접수번호로 잇는다)
  - 이름: 신입 지원자 표에 한 번만 둔다

<!-- 표별 칸 끝 -->

## 4. 정할 것

1. ~~키를 (채용 시즌, 접수번호)로 할지~~ **정함**(2026-12-04 권장안대로, 2절 1번).
2. 유형 판정에 쓸 기본사항 항목과 값(2절 4번). 판정 규칙을 코드 그룹에 둘지.
3. 기본사항을 먼저 올리게 할지(2.1의 2번).
4. 저장하지 않는 항목(2절 3번, 3절의 표마다 목록)이 맞는지. 특히 진행단계 · 합불상태 · 희망직군 · 희망지역 · 필수어학은 저장하는 쪽으로 두었다.
5. 뜻을 모르는 항목: 지원부문_1 · 그룹직군_1, SEASONID, RW, GBN, GBNCD. 지금은 글자 그대로 저장한다.
6. 채용 구분 넷(지원회사명 · 채용년도 · 채용구분 · 채용차수)으로 올린 파일이 고른 채용 시즌의 것인지 검사할지. 지금은 저장만 한다.
7. ~~공통 지원자 표의 유형과의 관계(2.2)~~ 정함(2026-12-05): 공통 지원자 표를 두지 않는다.
8. 새로 생긴 칸의 길이 · 자리(2절 6번).
9. 저장만 한 항목(병역 8개, 기본사항의 학교 정보 14개, 학력사항 · 기본사항의 학교지역)을 쓸지. 쓰게 되면 블라인드 원칙(`../20261201/` 3.4의 4번)과 함께 본다.
10. ~~학력사항의 학교지역 · 학교지역코드도 저장할지~~ **정함**(2026-12-04 저장한다).

## 5. `../20261201/` 설계와 다른 점

- 기본사항 한 표(3.5)를 신입 지원자 · 기본사항 두 표로 나눴다.
- 유형을 파일의 "유형" 값이 아니라 기본사항의 값으로 판정해 넣는다. 다른 일곱 파일의 유형 값은 쓰지 않는다(`../20261201/db-rules.md` 13절 35번이 바뀐다).
- 기본사항을 먼저 올려야 다른 파일을 받는다(전에는 순서와 상관없이 받았다).
- 새로 저장하는 항목: 병역 8개, 기본사항의 지원학력 학교 정보 14개(학교지역 포함), 학력사항의 학교지역 · 학교지역코드, 채용 구분 넷, 진행단계 · 합불상태, 지원부문_1 · 그룹직군_1, 희망직군 · 희망지역, 지원공고번호, 전공 · 교양 · 전체 학점 12개, 필수어학 5개, 학교코드, SEASONID, GBNCD, RW, 경력사항의 재직여부 · 입사년월 · 퇴직년월.
- 원본 항목 이름을 문서에 적는다.
- 채용 시즌의 키를 `id` NUMBER(19)에서 `recruitment_id` VARCHAR2(20 CHAR)(`NGR2026120400000001` 모양)로 바꿨다. `../20261201/` 에서 채용 시즌을 가리키는 다른 표(공통 지원자 3.24의 `new_grad_recruitment_id`, 신입 일정 3.31 ~ 3.34)도 같은 형식으로 바꿔야 한다. 그 표들은 이 구상에서 다시 정할 때 함께 고친다.
- 모든 표에 삭제 유무 · 등록아이디 · 등록일 · 수정아이디 · 수정일을 두고 모두 비워 두지 않는다. 시스템이 한 일은 `SYSTEM`. 신입 표 9개에서 올린 기록 번호(`upload_id`)를 뺐다. 채용 시즌의 삭제일 · 지운 사람 칸을 뺐다.
- 지원자 파일을 올린 기록 표(`../20261201/` 3.3)를 쓰지 않는다. 채용 시즌 키를 가리키는 다른 표 목록에서도 빠진다.
