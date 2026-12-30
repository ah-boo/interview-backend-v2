# 경력: 채용 시스템의 뷰에서 불러오기

경력 지원자 정보 · 첨부파일의 목록 · 면접 일정을 채용 시스템 DB 의 뷰에서 읽고, 첨부파일의 원본은 파일 키로 하나씩 API 로 받는다(2026-12-09).
채용 시스템의 DB 는 우리 DB 와 **주소 · 계정이 다르다**. 그래서 뷰 전용 연결을 하나 더 둔다.

**지금 뷰 이름 · 칸 이름 · 파일 API 의 모양은 지어낸 것이다.** 실제 것은 사내에서 맞춘다. 맞출 곳은 1장의 네 곳이고, Java 코드는 보통 고치지 않는다.

## 1. 사내에서 바꿀 곳

| 무엇 | 어디 | 어떻게 |
| --- | --- | --- |
| 가져오는 곳을 뷰로 | 환경변수 `EXPERIENCED_SOURCE` | `view` (`app.experienced.source`. 기본은 지어낸 견본 `fake`) |
| 뷰의 접속 정보 | 환경변수 `EXP_VIEW_DB_URL` · `EXP_VIEW_DB_USERNAME` · `EXP_VIEW_DB_PASSWORD` | 값은 코드 · 설정 파일 · 문서에 적지 않는다. 주소가 둘이면 3장 |
| 뷰 이름 | `application.yml` 의 `app.experienced.view.names.*` | 열 개(2장). `스키마.뷰` 로 적어도 된다 |
| 칸 이름 | `src/main/resources/recruit-view/ExperiencedViewQueryMapper.xml` | 각 줄의 `AS` **앞**을 실제 칸 이름으로 바꾼다. `AS` 뒤는 우리가 받는 칸 이름이라 바꾸지 않는다 |
| 파일 API | 환경변수 `EXP_FILE_API_URL` · `EXP_FILE_API_KEY`, `application.yml` 의 `app.experienced.attachment-api.*` | 4장 |

`source=view` 인데 접속 정보 · 뷰 이름 · 파일 API 의 주소가 비어 있으면 서버가 뜨지 않고, 무엇이 비었는지 알려 준다.
채용 시스템의 DB 에는 서버가 뜰 때 연결하지 않는다(불러오기를 누를 때, 그리고 매일 저녁 7시 30분의 정해진 가져오기 때 연결한다. `ExpAutoSync`. 2026-12-17). 그 DB 가 잠깐 죽어 있어도 서버는 뜬다.

## 2. 뷰와 칸

뷰 열 개를 읽는다. 아래 칸 이름은 "우리가 받는 이름"(조회 XML 의 `AS` 뒤)이다.

| 설정의 이름(`names.*`) | 지어낸 뷰 이름 | 한 줄 | 칸 |
| --- | --- | --- | --- |
| `applicant` | `V_EXP_APPLICANT` | 지원자 하나 | `applicant_id`, `name`, `sourcing_channel`, `apply_dept_code`, `apply_dept_name`, `dept_code`, `large_job_code`, `middle_job_code`, `small_job_code`(사업부 · 대 · 중 · 소직무 코드. 경력 JD 를 찾는다. 2026-12-18), `recruiter_code`, `data_base_date`, `source_updated_at`(기준일), `military_status`, `military_period`(저장하고, 경력의 공백 기간을 셀 때만 쓴다. 화면 · AI 에는 주지 않는다) |
| `education` | `V_EXP_EDUCATION` | 학력 하나 | `applicant_id`, `seq`, `edu_level`, `is_final_education`, `is_integrated_phd`, `school_name`, `school_location`, `major_field`, `major_name`, `admission_date`, `graduation_date`, `graduation_status`, `advisor`, `lab_name` |
| `work-career` | `V_EXP_WORK_CAREER` | 근무경력 하나 | `applicant_id`, `seq`, `company_name`, `is_employed`, `join_date`, `leave_date`, `is_main_career`, `job_title`, `job_duty`, `work_country`, `responsibilities` |
| `research-career` | `V_EXP_RESEARCH_CAREER` | 연구경력 하나 | `applicant_id`, `seq`, `research_org`, `start_date`, `end_date`, `research_title`, `research_detail` |
| `language-cert` | `V_EXP_LANGUAGE_CERT` | 어학자격 하나 | `applicant_id`, `seq`, `category`, `cert_name`, `language`, `grade_score` |
| `activity` | `V_EXP_ACTIVITY` | 면담/지원활동 하나 | `applicant_id`, `seq`, `activity_type`, `activity_name`, `start_date`, `end_date`, `activity_detail` |
| `motivation` | `V_EXP_MOTIVATION` | 지원동기 문항 하나 | `applicant_id`, `item_name`, `content` |
| `attachment` | `V_EXP_ATTACHMENT` | 첨부파일 하나(목록) | `applicant_id`, `seq`, `doc_type`, `file_name`, `file_key`, `file_size` |
| `interview` | `V_EXP_INTERVIEW` | 면접 하나 | `interview_id`, `applicant_id`, `interview_type`, `interview_date`, `start_time`, `end_time`, `room_name` |
| `interviewer` | `V_EXP_INTERVIEWER` | 면접의 면접위원 하나 | `interview_id`, `employee_no`, `name`, `dept_name`, `knox_id` |

**읽는 범위(2026-12-17)**

- **지원자 정보**는 기준일(`source_updated_at`)이 읽는 범위 안인 지원자와 그 지원자의 줄만 읽는다. 읽는 범위는 처음에는 최근 1년(`app.experienced.initial-window-days`), 그 뒤에는 최근 7일(`app.experienced.sync-window-days`. 마지막 성공이 그보다 오래됐으면 그때부터)다. 기준일은 **수정일이 있으면 수정일, 없으면 등록일**이고 시각까지 있어야 한다. 조회 XML 의 두 곳(`changedApplicants` 조각과 `applicants`)에서 실제 칸 이름으로 바꾼다. 뷰가 등록일 · 수정일을 따로 주면 `COALESCE(a.수정일, a.등록일)` 로 적는다.
- 서버는 읽은 지원자를 우리 쪽과 **내용으로 비교한다**: 없으면 새로 받고, 받은 내용(정보 일곱 가지와 첨부파일 목록)이 우리 DB 의 것과 하나라도 다르면(순서대로 칸마다 비교한다. `ExpCompare`) 그 지원자의 첨부파일 · 사전 리포트 · 질문을 지우고 새로 만든다. 기준일은 읽는 범위만 거른다. 그래서 **7일 넘게 지난 지원자의 이력서 · 경력이 바뀌었는데 기준일이 그대로면 읽히지 않아 알 수 없다**(그런 뷰라면 `sync-window-days` 를 늘리거나, 조회 XML 에서 그 뷰들의 수정일 가운데 가장 늦은 값을 기준일로 준다. 확인 필요). 파일 키 · 이름 · 크기가 모두 같고 내용만 바뀐 첨부파일도 알 수 없다.
- **받은 값은 자르지 않는다(2026-12-17).** 뷰의 값이 우리 칸보다 길면 저장하지 않고 불러오기가 실패한다(`EXP_VALUE_TOO_LONG`. 화면의 실패 까닭과 불러오기 기록 `FAIL_RSN` 에 어느 지원자의 어느 칸이 몇 자인지 남는다). **사내에서 뷰의 칸 크기와 우리 표의 칸 크기를 먼저 맞춘다**: 우리 쪽 크기는 `docs/db-spec-oracle.md` 의 경력 표(기본사항 ~ 첨부파일, 면접 일정의 장소 · 면접위원 Knox ID)에 있고, 코드에서는 `ExpRows` 의 `fit(줄, 칸, 글자 수)` 에 같은 숫자가 있다. 칸을 키우면 엔티티 `@Column(length)` · 설계 SQL · `fit` 의 숫자를 함께 고친다.
- **면접 일정**은 면접일(`interview_date`)이 받는 날이거나 그 뒤인 것만 읽는다(조회 XML 의 `fromToday` 조각. 면접일 칸이 글자면 `#{from}` 을 `#{fromText}` 로 바꾼다). 처음 들여올 때 지난 일정까지 받으려면 `app.experienced.schedule-past-days` 를 늘린다.
- **면접위원**은 받은 면접 일정을 하나씩 돌며 그 면접 키(`interview_id`)로 읽는다(2026-12-17 사용자 결정. 조회 XML 의 `interviewers` 는 `면접 키 = ?` 하나다). 일정이 N건이면 면접위원 조회가 N번 나가므로, 면접위원 뷰가 면접 키로 빨리 찾아지는지 사내에서 본다(느리면 `ViewExperiencedSource.fetchInterviews` 에서 묶어 읽게 고친다). 받은 면접위원은 우리 쪽의 그 일정 면접위원과 녹스아이디로 비교해 새 사람은 넣고, 빠진 사람은 지우고, 남는 사람은 그대로 둔다(2026-12-19 녹스아이디 칸을 사용자 ID 한 칸으로 합쳐 따로 고칠 칸이 없다. 이름 · 부서는 저장하지 않는다). 면접 키 · 지원자ID · 면접 종류 · 녹스아이디가 우리 칸보다 길면 조용히 빼지 않고 `EXP_VALUE_TOO_LONG` 으로 멈춘다.
- **면접위원은 `knox_id` 로 가리킨다(2026-12-18 사용자).** 우리 표의 사용자 ID `USR_ID` 에 `knox_id` 값을 넣고(2026-12-19 칸 이름을 바꾸고 같은 값이던 `KNOX_ID` 칸은 지웠다) `employee_no` 는 읽지 않는다. `knox_id` 가 빈 면접위원이 있으면 빼지 않고 불러오기가 멈춘다(409 `EXP_VALUE_MISSING`). 75자보다 길면 `EXP_VALUE_TOO_LONG`. **받은 `knox_id` 는 사내 USERS(재직 · 휴직)에서 찾아 USERS 의 값으로 저장한다(2026-12-19 사용자 규칙). 대소문자는 가리지 않는다. 없는 ID 가 하나라도 있으면 아무것도 저장하지 않고 멈춘다(409 `EXP_INTERVIEWER_NOT_FOUND`. 어느 지원자의 어떤 ID 인지 알린다).** 채용담당자 `recruiter_code` 도 녹스아이디로 내려오고(2026-12-19 확인) 같은 규칙이다: USERS 의 값으로 저장하고, 없으면 지원자 가져오기를 멈춘다(409 `EXP_RECRUITER_NOT_FOUND`). 빈 값은 그대로 받는다.

값의 모양:

- 날짜(`…_date`)는 DATE 형이어도 되고 `YYYY-MM-DD` 글자여도 된다. 다른 모양의 글자면 조회 XML 에서 바꿔 준다.
- 시각(`start_time` · `end_time`)은 `HH:mm`, 면접 종류(`interview_type`)는 코드 `TECH`(기술면접) · `HR`(HR면접)(2026-12-24 바꿈. 앞에는 `JOB` · `PERSONALITY`).
- 예 · 아니오(`is_…`)는 `Y` · `N`. 다른 값이면 조회 XML 에서 `CASE` 로 바꿔 준다.
- 학력 구분(`edu_level`)의 글자("학사" · "석사" · "박사" …)는 유형 판정이 읽는다. 실제 글자가 다르면 `experienced/common/service/ExpTypes` 를 고친다(`docs/open-questions.md` 55번).
- 실제 뷰에 없는 칸은 조회 XML 에서 그 줄을 지운다(빈 값으로 저장된다). 있어야 하는 칸: `applicant_id`, 각 뷰의 `seq`, 첨부파일의 `file_key` · `file_name`, 면접 일정의 `interview_id` · `interview_date` · `start_time`.
- **블라인드 칸(성별 · 국적)은 읽지 않는다.** 병역(`military_status` · `military_period`)은 2026-12-15 부터 읽어 저장하고 공백 기간을 셀 때만 쓴다(화면 · AI 에는 주지 않는다. 실제 뷰에 없으면 조회 XML 에서 그 줄을 지운다). 실제 뷰에 있어도 조회 XML 에 적지 않는다(혹시 읽어 와도 `ExpImporter` 가 저장하기 전에 버린다. `app.experienced.blind-columns`).
- 뷰에 파일 내용이나 뽑아 둔 글이 있어도 읽지 않는다(우리가 뽑은 글만 쓴다).
- 면접위원이 면접 일정 뷰에 함께 들어 있다면(면접 × 면접위원이 한 줄) 조회 XML 의 `interviewers` 의 `FROM` 을 그 뷰로 바꾸고 `names.interviewer` 에 같은 뷰 이름을 넣는다.

조회 XML 은 Oracle 에서만 도는 채용 시스템의 뷰를 읽으므로, 다른 조회 매퍼와 달리 `${tablePrefix}` 를 쓰지 않고 Oracle 의 함수를 써도 된다(`AGENTS.md` 2.1절의 "채용 시스템 뷰 매퍼").

## 3. 주소가 둘일 때(주 · 예비)

개발은 주소가 하나이고 운영은 둘(주 DB, 문제가 생겼을 때 붙는 예비 DB)이다. **코드와 설정 파일은 같고 환경변수 `EXP_VIEW_DB_URL` 의 값만 다르다.**
운영은 접속 문자열 하나에 두 주소를 함께 적는다. 앞의 주소에 먼저 붙고, 안 되면 다음 주소로 넘어가는 것은 JDBC 드라이버가 한다.

```
jdbc:oracle:thin:@(DESCRIPTION=
  (FAILOVER=ON)(LOAD_BALANCE=OFF)
  (ADDRESS_LIST=
    (ADDRESS=(PROTOCOL=TCP)(HOST=<주 주소>)(PORT=<포트>))
    (ADDRESS=(PROTOCOL=TCP)(HOST=<예비 주소>)(PORT=<포트>)))
  (CONNECT_DATA=(SERVICE_NAME=<서비스 이름>)))
```

- `LOAD_BALANCE=OFF` 여야 늘 주 주소부터 붙는다.
- 두 주소의 서비스 이름이 다르면 모양이 달라진다. DBA 가 주는 이중화용 접속 문자열을 그대로 쓰는 것이 안전하다.
- 불러오기가 도는 중에 주 DB 가 죽으면 그 불러오기는 실패로 남는다(저장한 것은 없다). 다시 누르면 예비 DB 로 붙는다.
- 기다리는 시간: 연결 `app.experienced.view.connect-timeout-seconds`(기본 10초), 조회 하나 `query-timeout-seconds`(기본 120초).
- 전환은 H2 로 흉내 낼 수 없다. 사내에서 실제로 확인한다.

## 4. 첨부파일의 원본(파일 API)

목록은 뷰에서, 원본은 파일 키(`file_key`)로 하나씩 받는다(2026-12-05 결정). **받는 방법을 아직 받지 못해 API 의 모양은 지어낸 것이다.**

지어낸 모양: `GET {base-url}{path}` 의 `{fileKey}` 자리에 파일 키를 넣고(인코딩한다. 키 안의 `/` 는 `%2F`), 헤더 하나에 인증 키를 넣어 부르면, 응답 본문이 파일 내용 그대로 온다. 그 키의 파일이 없으면 404.

| 실제 API 가 다른 점 | 바꿀 곳 |
| --- | --- |
| 주소, 경로의 모양(예: `/download?key={fileKey}`), 헤더 이름, 인증 키, 제한 시간, 크기 제한 | 설정 `app.experienced.attachment-api.*`(`base-url`, `path`, `auth-header`, `auth-key`, `connect-timeout-seconds`, `read-timeout-seconds`, `max-bytes`) |
| 응답의 모양(예: JSON 안에 파일), 인증 방식(예: 토큰을 먼저 받는다) | `experienced/sync/service/ExperiencedFileApiClient` 의 `download` |
| API 가 아니라 공유 폴더 · 뷰에서 받는다 | 같은 `download` 를 그 방식으로 바꾼다 |

받은 뒤의 일은 바뀌지 않는다(`experienced/attachment/service/ExpAttachments`): 원본을 파일 저장소에 두고, 글자를 뽑고, 받지 못하면 "받기 실패"로 남기고, 화면의 "다시 추출"로 다시 받는다.
크기 제한(기본 20MB)을 넘거나 제한 시간 안에 오지 않은 파일도 받기 실패다.

따로 사내에서 정할 것:

- 글자 추출기는 여전히 견본이다(`app.experienced.extractor=fake`). 사내에서 먼저 만든 것을 옮겨 온다(`AGENTS.md` 4장).
- 원본을 두는 파일 저장소는 서버의 폴더 하나다(`app.experienced.attachment-dir`). 서버가 두 대면 같은 폴더(공유 저장소)를 보아야 한다. 보관 기간은 정해지지 않았다(`docs/open-questions.md` 57번).

## 5. 구조

```
ExperiencedSyncService ─ ExperiencedSource.fetchApplicants(since) · fetchInterviews(from)
                           └ ViewExperiencedSource (app.experienced.source=view)
                               ├ ExperiencedViewDb            뷰 전용 연결(HikariCP) + MyBatis. 스프링 빈으로 내놓지 않는다
                               │   └ ExperiencedViewQueryMapper  + resources/recruit-view/ExperiencedViewQueryMapper.xml
                               └ ExperiencedFileApiClient     첨부파일의 원본 하나 받기
```

- 뷰 전용 연결과 MyBatis 는 `ExperiencedViewDb` 안에만 둔다. 스프링 빈(`DataSource` · `SqlSessionFactory`)으로 내놓으면 스프링이 우리 DB 의 연결 · JPA · 조회 매퍼를 스스로 만들지 않게 되기 때문이다. 그래서 우리 DB 쪽 설정은 그대로다.
- 뷰는 읽기만 한다. 우리 DB 의 트랜잭션과 따로 돈다: 지원자 정보 받기와 면접 일정 받기가 따로 돌고(2026-12-17), 각각 뷰를 읽은 뒤에 저장이 시작된다.
- 무엇을 어떻게 저장하는지(새로 받기 · 수정된 지원자 바꾸기, 유형 판정, 일정 갱신, 블라인드)는 견본일 때와 같다(`ExpImporter`. `docs/db-v2/20261204/experienced-db.md` 2절).
- `source=fake` 일 때는 위의 세 클래스가 뜨지 않는다(local · 테스트는 접속 정보 없이 돈다).

## 6. 테스트

| 테스트 | 보는 것 |
| --- | --- |
| `ViewExperiencedSourceTest` | 메모리 H2 에 지어낸 뷰를 만들어 견본의 줄을 넣고, 뷰 전용 연결로 읽은 줄이 견본과 같은지(블라인드 칸은 빼고). DATE · CLOB · 숫자의 모양, 면접위원 묶기, 설정이 빠졌을 때 |
| `ExperiencedFileApiClientTest` | 가짜 응답으로: 받기, 404, 서버 오류 · 제한 시간, 크기 제한, 경로 · 헤더 설정 |
| `ExpLateResultTest` | 결과를 적기 직전의 잠금 조회(`findLocked`)가 앞의 저장이 끝나기를 기다리고 그 뒤의 값을 보는지, 암호문 · 해시 칸이 지원자 비교에서 빠지는지 |
| `ExperiencedViewWiringTest` | 설정으로 견본 · 뷰 구현이 갈리는지, 뷰 전용 연결이 빈으로 보이지 않는지 |

사내에서 확인할 것(여기서 볼 수 없다): 실제 접속(방화벽 · 조회 권한), 실제 뷰의 이름 · 칸 · 값의 모양, 실제 파일 API, 주 · 예비 전환, Oracle 에서의 실행.

## 7. 로컬에서 뷰 연결을 눌러 보기 (2026-12-17)

local 은 견본(`source=fake`)이라 뷰를 읽는 코드를 타지 않는다. 뷰 연결을 눌러 보려면 채용 시스템을 흉내 낸 **두 번째 DB**를 만들어 붙인다(우리 DB `data/interview` 와 다른 파일 H2 다. 지어낸 데이터만 들어간다).

1. 두 번째 DB 만들기: `./gradlew makeLocalRecruitDb` → `data/recruit-view/recruit.mv.db`(표 `T_EXP_…` 와 그 위의 뷰 `V_EXP_…`. 견본 지원자 24명). 있던 것은 지우고 오늘 날짜 기준으로 다시 채운다(면접일 · 기준일이 오늘 기준이라 날이 지나면 다시 만든다). 서버가 떠 있으면 먼저 내린다.
2. 서버를 아래 환경 변수와 함께 띄운다(`./gradlew bootRun`).

| 환경 변수 | 값 |
| --- | --- |
| `EXPERIENCED_SOURCE` | `view` |
| `EXP_VIEW_DB_URL` | `jdbc:h2:file:<레포 경로>/data/recruit-view/recruit;MODE=Oracle;DEFAULT_NULL_ORDERING=HIGH;AUTO_SERVER=TRUE` |
| `EXP_VIEW_DB_USERNAME` | `sa` (비밀번호는 비운다) |
| `EXP_FILE_API_URL` | 아무 주소(예: `http://localhost:8089`). 비우면 서버가 뜨지 않는다 |

3. 관리자로 들어가 "지원자 정보 가져오기"를 누른다. 서버 기록에 `recruit-view - Start completed.` 가 보이면 두 번째 DB 에 붙은 것이다.
4. 두 번째 DB 의 값을 고치고(H2 콘솔이나 H2 Shell 로 같은 주소에 붙는다. `AUTO_SERVER=TRUE` 라 서버가 떠 있어도 된다. 표 `T_EXP_…` 를 고치면 뷰에 보인다) 다시 가져와 우리 DB 가 따라오는지 본다.

알아 둘 것:

- 첨부파일의 원본을 주는 API 는 없다. 그래서 **새로 들어오거나 수정된 지원자의 첨부파일은 "받기 실패"**로 남는다(지원자 · 일정 · 면접위원 · 질문 만들기는 된다).
- H2 는 Oracle 이 아니다. 실제 뷰의 이름 · 칸 · 형, 접속 권한, 주 · 예비 전환은 여전히 사내에서 본다(6장).

