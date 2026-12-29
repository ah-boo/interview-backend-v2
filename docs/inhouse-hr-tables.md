# 사내 사람 · 부서 표 (USERS · DEPARTMENT)

2026-12-18 작성. 사내 인사 시스템이 가진 사람 표 `USERS` 와 부서 표 `DEPARTMENT` 를 우리 서비스가 어떻게 쓰는지 한곳에 모은 문서다.
표 정의(칸 · 길이 · 설명)의 정본은 `db/oracle/inhouse/hr-tables.sql` 이고, 이 문서와 다르면 그 파일이 맞다.

## 1. 요점

- 두 표는 **사내 인사 시스템의 표**다. 우리는 **읽기만** 한다(만들기 · 고치기 · 지우기 없음).
- 사내에서 우리 표와 **같은 스키마(DB 계정)** 에 있다. 시노님이나 다른 계정 이름이 필요 없다.
- 표 · 칸 이름은 **사내 그대로**다. 우리 명명 규칙(`ITV_` …)과 개인정보 `_ENC` · `_HASH` 칸 규칙을 따르지 않는다.
- **사람은 녹스아이디(`USERS.KNOX_ID`)로 찾는다**(2026-12-18 결정. 사내 시스템이 계정을 녹스아이디로 넘긴다). `USERS.EMP_NO`(사번)는 쓰지 않는다.
- **재직(`STATUS = '0'`) · 휴직(`'3'`)인 사람만** 사람으로 본다(2026-12-19 사용자 결정: 휴직자는 재직처럼). 퇴직(`DA`)은 표에 있어도 없는 사람과 같다.
- **계정을 넣을 때는 USERS 에서 찾은 녹스아이디만 넣는다(2026-12-19 사용자 규칙).** 밖에서 받은 글자(채용 시스템 뷰 · 올린 파일 · 설정)를 그대로 넣지 않고, USERS 에서 찾아 **USERS 에 적힌 `KNOX_ID` 값**을 넣는다. 없으면 넣지 않는다(4장).
- **이름 · 부서 · 메일 같은 개인 정보는 우리 표에 두지 않고** 저장된 ID 로 USERS 에서 읽는다(3장).
- 부서는 부서코드(`DEPARTMENT.DEPT_CODE`)로 가리킨다.
- 우리 표에서 두 표로 **외래 키를 걸지 않는다**. 맞추기는 서버(Java)가 한다. SQL 조인은 없다.

## 2. 표 정의

길이는 바이트다(사내 정의 그대로).

### 2.1 USERS (사람. 직원 한 명이 한 줄)

| 칸 | 형 | NULL | 뜻 | 우리 서비스가 쓰는가 |
|---|---|---|---|---|
| `EMP_NO` | VARCHAR2(60) | N (PK) | 사번 | 쓰지 않는다 |
| `USER_ID` | VARCHAR2(60) | Y | EPID | 쓰지 않는다 |
| `CAREER_LEVEL` | VARCHAR2(60) | Y | CL 정보 | 쓰지 않는다 |
| `CAREER_LEVEL_NAME` | VARCHAR2(300) | Y | 경력단계명 | 쓰지 않는다 |
| `DEPT_CODE` | VARCHAR2(120) | Y | 공식부서코드 → `DEPARTMENT.DEPT_CODE` | 부서로 받은 권한 확인, 부서의 사람 수 |
| `DEPT_NAME` | VARCHAR2(900) | Y | 공식부서 이름 | 화면의 부서 이름 |
| `EMAIL` | VARCHAR2(450) | Y | 메일 주소 | 경력 리포트 메일의 받는 사람 주소 |
| `JOB_CODE` | VARCHAR2(60) | Y | 소직무코드 | 쓰지 않는다 |
| `JOB_NAME` | VARCHAR2(300) | Y | 소직무 이름 | 쓰지 않는다 |
| `KNOX_ID` | VARCHAR2(75) | Y | 녹스아이디 | **사람을 찾는 열쇠** |
| `NAME` | VARCHAR2(300) | Y | 이름 | 화면의 이름 |
| `RESPONSIBILITY` | VARCHAR2(300) | Y | 직책 | 쓰지 않는다 |
| `STATUS` | VARCHAR2(60) | Y | 상태: `0` 재직, `3` 휴직, `DA` 퇴직 | `0` · `3` 만 사람으로 본다(2026-12-19 휴직자는 재직처럼) |
| `SUB_DEPT_CODE` | VARCHAR2(120) | Y | 소파트코드 | 쓰지 않는다 |
| `SUB_DEPT_NAME` | VARCHAR2(300) | Y | 소파트 이름 | 쓰지 않는다 |

### 2.2 DEPARTMENT (부서. 부서 하나가 한 줄)

| 칸 | 형 | NULL | 뜻 | 우리 서비스가 쓰는가 |
|---|---|---|---|---|
| `DEPT_CODE` | VARCHAR2(120) | N (PK) | 부서코드 | 부서 찾기 · 부서에 권한 주기 |
| `COMPANY_CODE` | VARCHAR2(12) | Y | 회사코드 | 쓰지 않는다 |
| `COMPANY_NAME` | VARCHAR2(900) | Y | 회사명 | 쓰지 않는다 |
| `DEPT_BLD_NO` | VARCHAR2(60) | Y | 부서정렬순서 | 부서 찾기 결과의 순서 |
| `DEPT_FULL_PATH` | VARCHAR2(600) | Y | 부서 전체 경로 | 쓰지 않는다 |
| `DEPT_NAME` | VARCHAR2(900) | Y | 부서명 | 부서 찾기 · 화면의 부서 이름 |
| `DIV_CD` | VARCHAR2(60) | Y | 사업부코드 | 쓰지 않는다 |
| `KNOX_DEPT_CODE` | VARCHAR2(300) | Y | 녹스부서코드 | 쓰지 않는다 |
| `LR_DEPT_EXST_YN` | VARCHAR2(3) | Y | 하위 부서 존재여부 | 쓰지 않는다 |
| `MANAGER_EMP_NO` | VARCHAR2(60) | Y | 부서장 사번 | 쓰지 않는다 |
| `MANAGER_KNOX_ID` | VARCHAR2(75) | Y | 부서장 녹스아이디 | 쓰지 않는다 |
| `MANAGER_NAME` | VARCHAR2(300) | Y | 부서장 이름 | 쓰지 않는다 |
| `UPPER_DEPT_ID` | VARCHAR2(120) | Y | 상위 조직 아이디 | 쓰지 않는다 |
| `UPPER_DEPT_NAME` | VARCHAR2(900) | Y | 상위 조직명 | 쓰지 않는다 |

## 3. 어떻게 읽나

모든 읽기는 `user.service.PersonDirectory` 한 곳을 거친다(구현 `user.service.DbPersonDirectory`, 설정 `app.hr.mode=db`. 설정이 없어도 db).

| 하는 일 | 읽는 방법 |
|---|---|
| 밖에서 받은 ID 로 사람 한 명 찾기(로그인 · 토큰 다시 받기 · 관리자 추가 · 처음 관리자. `PersonDirectory.find`) | `KNOX_ID` = 받은 값(대소문자 무시) 이고 `STATUS` 가 `'0'` · `'3'`. 찾은 사람의 ID 는 **USERS 에 적힌 `KNOX_ID` 값 그대로**이고, 우리 표에는 이 값을 저장한다 |
| 밖에서 받은 여러 ID 를 USERS 의 값으로 바꾸기(경력 가져오기 · 신입 면접위원 파일. `PersonDirectory.resolveAll`. 2026-12-19) | `UPPER(KNOX_ID) IN (받은 값의 대문자 …)` 이고 `STATUS` 가 `'0'` · `'3'`. 500개씩 나눠 읽는다. 찾은 사람의 `KNOX_ID` 값을 저장하고, 못 찾은 것이 있으면 저장하지 않고 알린다 |
| 저장된 ID 로 사람 읽기(사용자 목록 · 일정의 면접위원 · 넣은 사람 이름 · 메일 주소 · 부서 관리자 확인. `findAll` · `findStored`. 2026-12-19 코드 검토) | 우리 표에 저장된 값으로 `KNOX_ID IN (...)` 이고 `STATUS` 가 `'0'` · `'3'`. **정확히 같은 값**으로 찾는다(대소문자를 가리지 않는 조회는 밖에서 값을 받는 곳에만 쓴다). 목록은 한 명씩 찾지 않고 묶어서 한 번에 읽는다. 500개씩 나눠 읽는다. 못 찾으면(퇴직 등) 이름 자리에 `-` |
| 같은 녹스아이디가 둘 | 재직 · 휴직자 가운데 같은 `KNOX_ID` 가 둘 이상이면 누구인지 모르므로 **찾지 못한 것으로 보고** 서버 로그에 경고를 남긴다 |
| 부서 찾기(관리자 > 사용자 > 부서에 권한 주기) | `DEPT_NAME` 또는 `DEPT_CODE` 에 찾는 말이 든 부서(대소문자 무시). `DEPT_BLD_NO`, `DEPT_CODE` 순 |
| 부서의 사람 수 | `USERS.DEPT_CODE` = 그 부서이고 `STATUS` 가 `'0'` · `'3'` 인 줄 수 |
| 부서에 로그인할 수 있는 사람이 있는가("관리자는 한 명 이상" 검사. `hasLoginMember`. 2026-12-19 코드 검토) | 그 부서 사람의 `KNOX_ID` 를 읽어 위의 "여러 ID 바꾸기"로 찾는다. 녹스아이디가 비었거나 다른 사람과 겹친 사람은 세지 않는다 |
| 권한 확인 | 그 사람의 녹스아이디로 받은 권한 줄 + 그 사람의 `USERS.DEPT_CODE` 로 받은 권한 줄을 합친다. 부서는 코드가 **정확히 같을 때만** 맞는다(`user.service.DepartmentAdmins`). 상위 부서(`UPPER_DEPT_ID`)에 준 권한은 하위 부서 사람에게 미치지 않고, 세부 파트(`SUB_DEPT_CODE`)는 보지 않는다 |
| 사람의 부서 이름 | `USERS.DEPT_NAME` 을 그대로 쓴다(`DEPARTMENT` 와 묶어 읽지 않는다). `DEPARTMENT` 는 부서 찾기 · 부서에 권한 주기 · 그 줄의 부서 이름에만 쓴다 |
| 메일 주소 | `USERS.EMAIL`. 퇴직자는 사람을 찾지 못해 주소가 없다 |

## 4. 우리 표에서 두 표를 가리키는 칸

**값은 녹스아이디**이고 칸 이름은 사용자 ID(`USR_ID`)다(2026-12-19 에 `EMP_NO` → `USR_ID`, `…_EMP_NO` → `…_ID` 로 바꾸고 면접위원 표의 `KNOX_ID` 칸은 지웠다). 녹스아이디 칸의 길이는 모두 75자(`USERS.KNOX_ID` 75바이트에 맞춤).

| 우리 표 | 칸 | 들어가는 값 |
|---|---|---|
| 우리 표 55개 모두 | `REG_ID` · `UPD_ID` | 넣은 · 고친 사람의 녹스아이디. 서버가 넣은 줄은 `SYSTEM` |
| `ITV_PERM_ASGN` | `USR_ID` | 개인에게 준 권한의 녹스아이디. 관리자 추가 · 처음 관리자 설정 모두 USERS 에서 찾은 값(처음 관리자는 못 찾으면 넣지 않고 로그에 남긴다) |
| `ITV_PERM_ASGN` | `DEPT_CD` | 부서에 준 권한의 **부서코드** → `DEPARTMENT.DEPT_CODE`. `DEPARTMENT` 에 있는 코드만 받는다. 길이 120자(`DEPARTMENT.DEPT_CODE` 120바이트에 맞춤. 2026-12-19 30자에서 늘림) |
| `ITV_NEW_INTVR_SCHD` | `USR_ID` | 신입 면접위원. 엑셀의 녹스아이디 열을 USERS 에서 찾은 값(못 찾으면 파일을 받지 않는다) |
| `ITV_NEW_QST_ASK` | `USR_ID` | 물었음 표시를 한 면접위원(로그인한 사람) |
| `ITV_GEN_REQ` | `REG_ID` | 사전 리포트 · 질문 만들기를 요청한 사람(예약 보기의 요청자. 서버가 스스로 넣은 줄은 SYSTEM). 2026-12-29 에 없앤 `ITV_NEW_REGEN_SCHD.REGEN_REQ_ID` 를 대신한다 |
| `ITV_EXP_INTV_SCHD_INTVR` | `USR_ID` | 경력 면접위원. 채용 시스템 뷰의 `knox_id` 를 USERS 에서 찾은 값(못 찾으면 가져오기를 멈춘다) |
| `ITV_EXP_INTV_SESS` | `MAIN_INTVR_ID` · `STRT_ID` · `END_ID` | 메인 면접위원, 면접 시작 · 끝을 누른 사람 |
| `ITV_EXP_QST_ASK` | `USR_ID` | 물었음 표시를 한 면접위원(로그인한 사람) |
| `ITV_EXP_FLW_ADPT` | `USR_ID` | 꼬리 질문을 채택한 면접위원(로그인한 사람) |
| `ITV_EXP_MAIL_SEND` | `USR_ID` | 메일 받는 면접위원(면접위원 표의 값) |
| `ITV_EXP_APLCNT_MST` | `RECRTR_ID` | 채용담당자. 채용 시스템이 녹스아이디로 준다(2026-12-19 확인). USERS 에서 찾은 값(못 찾으면 가져오기를 멈춘다. 빈 값은 그대로) |

지원자 번호(접수번호 · 지원자 ID)는 사람 표와 상관없고 그대로다.

계정 칸을 채우는 코드는 테스트 `tools/AccountColumnWriteTest` 의 목록에 있어야 한다(새 길목이 생기면 실패한다).

받는 값이 비었거나 USERS 에 없을 때:
- 경력 뷰의 면접위원 `knox_id` 가 비면 빼지 않고 불러오기가 멈춘다(409 `EXP_VALUE_MISSING`). 75자보다 길면 `EXP_VALUE_TOO_LONG`. USERS(재직 · 휴직)에 없으면 409 `EXP_INTERVIEWER_NOT_FOUND`, 채용담당자가 없으면 409 `EXP_RECRUITER_NOT_FOUND`(어느 지원자의 어떤 값인지 알린다). **채용담당자는 받은 지원자 모두를 검사한다**(이미 받은 지원자 · 면접일이 지난 지원자 포함). 퇴직한 채용담당자가 한 명이라도 있으면 채용 시스템에서 고칠 때까지 지원자 정보 받기 전체가 멈춘다(2026-12-19 사용자 규칙 "못 찾으면 멈추고 알림"의 결과. 코드 검토에서 확인).
- 신입 면접위원 엑셀에 녹스아이디 열이 없으면 400 `HEADER_MISSING`, 평가위원조는 있는데 녹스아이디가 빈 줄이 있으면 400 `KNOX_ID_MISSING`(줄 번호를 알려 준다), USERS(재직 · 휴직)에 없는 녹스아이디가 있으면 400 `KNOX_ID_NOT_FOUND`(줄 번호와 값). 사번 열은 읽지 않는다.

## 5. 환경마다

| 환경 | 표 이름 | 표를 누가 만드나 | 데이터 |
|---|---|---|---|
| 운영(prod) | `USERS` · `DEPARTMENT` | 이미 있다. **스크립트를 돌리지 않는다** | 사내 인사 데이터 |
| 개발 DB(dev) | `DEV_USERS` · `DEV_DEPARTMENT` | 사람이 `./gradlew generatePrefixedSchema` 로 만든 접두사 판(`build/db/oracle-prefixed` 의 `inhouse` 폴더)을 돌린다 | 사내에서 넣는다 |
| 로컬 · 테스트(H2) | 로컬 `DEV_`, 테스트는 접두사 없음 | Hibernate 가 엔티티(`user.entity.HrUser` · `HrDepartment`)로 만든다 | 표가 비었으면 `user.service.HrSampleSeed` 가 지어낸 견본(`src/main/resources/people/sample-people.tsv` · `sample-departments.tsv`)을 넣는다. 견본은 `E1001` 같은 값이 `KNOX_ID` 이고 `EMP_NO` 는 지어낸 숫자다 |

- 개발 · 운영 서버는 뜰 때 엔티티와 표를 비교한다(`validate`). 표가 없거나 칸이 다르면 뜨지 않는다.
- 우리 스크립트(`schema.sql` · `design-constraints.sql` · `reset-app-tables.sql`)는 이 두 표를 **만들거나 지우지 않는다**. 엔티티에 `@InhouseTable` 을 붙여 스키마 만들기에서 뺐다. 실수로 들어가지 않았는지, 칸 이름 · 길이가 스크립트와 같은지는 `InhouseTableTest` 가 본다.
- 운영에서 `app.hr.mode=fake`(견본 읽기)이면 서버가 뜨지 않는다(`user.service.PersonDirectoryGuard`).

## 6. 사내에서 확인할 것

| 무엇 | 왜 |
|---|---|
| 재직 · 휴직자 가운데 같은 `KNOX_ID` 가 있는가 | 있으면 그 사람은 찾지 못한 것으로 보아 로그인하지 못한다 |
| `KNOX_ID` 가 빈 재직 · 휴직자가 있는가 | 그 사람은 찾을 수 없다 |
| `KNOX_ID` 값의 대소문자 | 찾을 때는 대소문자를 가리지 않고, 우리 표에는 USERS 의 값 그대로 저장한다(채용 시스템 · 엑셀이 다른 대소문자로 줘도 USERS 의 값으로 바꿔 넣는다. 2026-12-19). `UPPER(KNOX_ID)` 로 찾으므로 사람 수가 많으면 느린지 본다 |
| 휴직자의 `STATUS` 값이 `'3'` 하나인가 | 다른 값이 더 있으면 그 사람은 찾지 못한다 |
| 부서에 준 관리자 권한이 하위 부서까지 가야 하는가 | 지금은 코드가 정확히 같은 부서의 사람만 관리자가 된다(2026-12-19 확인). 상위 부서에 주고 하위 부서 사람도 관리자가 되게 하려면 `UPPER_DEPT_ID` 를 따라 올라가는 조회를 더해야 한다 |
| `USERS.DEPT_CODE` 가 `DEPARTMENT.DEPT_CODE` 에 모두 있는가, `USERS.DEPT_NAME` 이 `DEPARTMENT.DEPT_NAME` 과 같은가 | 사람의 부서 이름은 USERS 것을, 권한 줄의 부서 이름은 DEPARTMENT 것을 보인다. 다르면 같은 부서가 화면마다 다른 이름으로 보인다 |
| 채용 시스템의 채용담당자 · 면접위원에 퇴직자가 얼마나 있는가(처음 1년 치를 받을 때 특히) | 한 명이라도 있으면 그 받기가 멈춘다. 많으면 "그 지원자만 건너뛰고 알림" 같은 규칙으로 바꿀지 정한다 |
| 녹스아이디가 다른 사람에게 다시 쓰이는가 | 우리 표는 사람을 녹스아이디로만 가리킨다. 다시 쓰이면 새 사람이 앞사람의 관리자 권한과 기록을 이어받는다 |
| 부서 코드(`DEPT_CODE`)에 `%` · `;` · `/` · `\` 가 들어간 것이 있는가 | 부서 지우기는 코드를 주소에 넣는데, 서버의 기본 보안 검사가 이런 글자가 든 주소를 거절한다(로컬에서 500 · 400 확인). 그런 부서는 권한을 줄 수는 있고 뺄 수 없다 |
| 사내 개발 서버에서 견본 경력 데이터(`EXPERIENCED_SOURCE=fake`)를 쓸 것인가 | 견본의 면접위원 · 채용담당자 ID 가 실제 `DEV_USERS` 에 없으면 가져오기가 409 로 멈춘다. 견본 사람(`sample-people.tsv`)을 넣거나 채용 시스템 뷰를 쓴다 |
| `KNOX_ID` 에 인덱스가 있는가 | 저장된 ID 로는 `KNOX_ID IN (...)`(정확히 같은 값)으로 읽는다. 받은 정의에는 사번(PK) 인덱스뿐이라, 인덱스가 없으면 읽을 때마다 표 전체를 훑는다 |
| 실제 Oracle 에서 읽어 보기 | 외부 PC 에 Oracle 이 없어 H2 로만 확인했다 |

관련 문서: `docs/database.md`("사내 표"), `docs/db-v2/20261204/system-db.md` 1절, `docs/auth.md`, `docs/mail.md`, `docs/experienced-view.md`.
