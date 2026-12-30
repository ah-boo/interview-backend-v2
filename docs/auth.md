# 인증과 권한

## 1. 세 가지 인증

| 구간 | 수단 | 비밀값 | 코드 |
| --- | --- | --- | --- |
| 프론트 → 백엔드 `/api/v1/**` | `Authorization: Bearer <access 토큰>` (JWT, HS256) | `JWT_SECRET` | `auth.service.JwtAuthenticationFilter`, `auth.service.JwtTokenService` |
| Agent ↔ 백엔드 `/internal/v1/**` | `X-API-Key` 헤더(백엔드는 `X-Internal-Key` 도 받는다. 값은 같다) | `INTERNAL_API_KEY` (양방향 같은 값) | `internal.InternalKeyFilter`, `agent.HttpAgentClient` |
| 프론트 → Agent WebSocket | 방 입장권(JWT, HS256, 5분) | `ROOM_TICKET_SECRET` (백엔드만 쓴다. Agent 는 `POST /internal/v1/interviews/{EIV}/ticket/verify` 로 묻는다) | `experienced.room.service.ExpRoomService.ticket` |

인증 없이 열린 경로: `/api/v1/health`, `/api/v1/auth/**`. API 문서 화면(`/swagger-ui.html`, `/v3/api-docs/**`)도 켜져 있으면 인증 없이 열린다. 그 밖의 경로는 모두 거부한다(`SecurityConfig`).

## 2. 토큰

| 토큰 | 모양 | 수명 | 저장 |
| --- | --- | --- | --- |
| access | JWT. 클레임 `sub`(직원 ID = 녹스아이디. 2026-12-06 사용자 id 에서 사번으로, 2026-12-18 녹스아이디로), `name`, `role`, `iat`, `exp` | 1800초 (`app.security.access-ttl-seconds`) | 서버에 저장하지 않는다 |
| refresh | 무작위 문자열(JWT 아님) | 14일 (`app.security.refresh-ttl-seconds`) | `TokenStore` (local 메모리, dev/prod Redis) |

- `POST /auth/refresh { refreshToken }` → 새 access + **새 refresh**. 쓴 refresh 토큰은 바로 폐기한다(rotation).
- `POST /auth/logout { refreshToken }` → refresh 토큰 폐기. access 토큰은 만료될 때까지 유효하다(최대 30분).
- 사용자의 역할이 바뀌어도 이미 발급된 access 토큰에는 만료 전까지 옛 역할이 남는다. 부서에 관리자 권한을 주거나 뺄 때도 같다(그 부서 사람이 이미 받은 토큰은 최대 30분 동안 옛 역할로 통한다. 2026-12-19 확인).
- **부서 관리자**: 사람의 부서 코드(`USERS.DEPT_CODE`)가 관리자 권한을 받은 부서 코드(`ITV_PERM_ASGN.DEPT_CD`)와 정확히 같을 때만 관리자다(`user.service.DepartmentAdmins`). 상위 부서에 준 권한은 하위 부서 사람에게 미치지 않는다(`docs/inhouse-hr-tables.md` 3장 · 6장).

오류 응답:

| 상황 | HTTP | code |
| --- | --- | --- |
| 토큰 없음, 서명 불일치, 형식 오류 | 401 | `UNAUTHORIZED` |
| access 토큰 만료 | 401 | `TOKEN_EXPIRED` → 프론트가 refresh 를 부른다 |
| refresh 토큰이 없거나 만료·폐기됨 | 401 | `UNAUTHORIZED` → 다시 로그인 |
| 권한 없음(ADMIN 전용, 면접위원이 아닌 면접) | 403 | `FORBIDDEN` |

## 3. dev-login (local 전용)

`POST /api/v1/auth/dev-login { "employeeNo": "E1001" }` → 토큰 응답.

- 적은 Knox ID(앞뒤 빈칸만 뺀다. 2026-12-18 부터 대문자로 바꾸지 않는다)를 암호 없이 믿는다. 사람 정보가 대소문자를 가리지 않고 찾아 USERS 의 값으로 토큰을 만든다. 들어올 수 있는지는 `AuthService.issue(녹스아이디)` 가 본다: 사내 사람 정보(`user.service.PersonDirectory`)에 없으면 401, 쓸 수 있는 권한 줄(개인 관리자 · 부서 관리자 · 면접위원. `ITV_PERM_ASGN`)이 없으면 403 `GRANT_NONE`. 응답의 `user` 는 사람 정보와 권한 줄로 만든다(사용자 표 `IV_USER_ACCOUNT` 는 읽지 않는다. 2026-12-06).
- `DevLoginController`, `DevLoginAuthProvider` 에 `@Profile("local")` 이 붙어 있어 **다른 프로파일에서는 빈이 만들어지지 않고 경로가 404** 다.
- 견본 Knox ID 는 [setup.md](setup.md) 의 표를 본다.

## 4. AD SSO 를 붙일 자리 (ad 프로파일, 미구현)

6~7주 차에 붙인다(공통 문서 `10-roadmap.md`). 사내에 AD SSO 연동이 일부 구현된 코드가 있으므로 그것을 먼저 읽고 옮긴다(skill `port-legacy-feature`). 붙기 전까지는 임시 로그인으로 개발한다.

지금 있는 것:

- `auth.service.AuthProvider` — "누구인지 확인"하는 인터페이스.
- `auth.service.AdSsoAuthProvider` (`@Profile("ad")`) — `authenticate()` 가 501 `SSO_NOT_IMPLEMENTED` 를 던진다.
- `auth.controller.SsoLoginController` (`@Profile("ad")`) — `GET /api/v1/auth/sso/login`. 지금은 위의 501 을 그대로 돌려준다.

붙이는 순서:

1. 사내 SSO 방식을 확인한다(SAML 2.0 / OIDC / Kerberos(SPNEGO) 중 무엇인지, 콜백 주소 등록 절차, 녹스아이디가 담기는 속성 이름).
2. 방식에 맞는 의존성을 `build.gradle` 에 추가한다(Java 8 · Spring Boot 2.7 호환 버전). 사내 미러에 있는지 먼저 확인한다.
3. `SsoLoginController.login()` 에서 SSO 로그인 화면으로 redirect 한다.
4. 콜백 엔드포인트를 `SsoLoginController` 에 추가한다(예: `GET /api/v1/auth/sso/callback`). `/api/v1/auth/**` 는 이미 인증 없이 열려 있다. **API 명세에 없는 경로이므로 API 변경 절차를 밟는다.**
5. `AdSsoAuthProvider.authenticate()` 에서 SSO 응답을 검증하고 녹스아이디를 꺼내 돌려준다(2026-12-18: 사내 시스템은 계정을 녹스아이디로 넘긴다).
6. `AuthService.issue(녹스아이디)` 가 사람 정보 · 권한 줄을 보고(위 개발용 로그인과 같다) 우리 토큰(access/refresh)을 만들어 프론트로 넘긴다. 넘기는 방법(redirect 의 fragment, 일회용 코드 교환 등)은 프론트와 정한다.
7. 그 뒤의 모든 API 인증은 지금과 같다(JWT). `SecurityConfig`, 필터, 컨트롤러는 고칠 필요가 없다.

정해야 할 것은 [open-questions.md](open-questions.md) 에 있다(처음 로그인한 사람을 자동 등록할지, 역할·담당 직무를 어디서 받을지).

## 5. 권한

- **ADMIN 전용**: API 명세 표에 (ADMIN) 이 붙은 엔드포인트. 컨트롤러 메서드의 `@PreAuthorize("hasRole('ADMIN')")`.
  관리자 > 신입(`/new-grad/**`), 관리자 > 경력(`/experienced/**`), 에이전트 관리, 사용자 · 부서 권한(`/admin/users`, `/admin/departments`),
  페르소나 관리(`POST /admin/personas`, `PATCH /admin/personas/{id}`, `DELETE /admin/personas/{id}`).
- **경력 면접 방**(API 명세 17장): 그 면접(경력 면접 일정 한 줄, 면접 키 `EIV…`)의 면접위원(일정의 면접위원 녹스아이디)만. 관리자도 면접위원이 아니면 `403 FORBIDDEN`. `experienced.room.service.ExpRoomAccess.require(interviewKey, user)`.
  방 생성 · 조회 · 시작 · 종료 · 입장권, 전사 · 꼬리질문 추천 조회, 채택, 질문 목록, 물었음 표시. 방은 그것이 속한 면접으로 본다(`ExpRoomAccess.interviewOfRoom`).
- **내 면접**(`/me/new-grad/**`, `/me/experienced/**`): 그 조 · 면접의 면접위원만. 서비스(`NewGradMyService`, `ExperiencedMyService`)가 저마다 "내 것인가"를 본다. 서버 안에서 읽는 것(AI 리포트, 메일)은 이 검사를 거치지 않는다. 경력의 면접 키 찾기(`GET /me/experienced/interview-key`. 2026-12-18)는 일정이 있는지를 먼저 보고 그 뒤에 "내 것인가"를 본다. 그래서 면접위원이 아닌 로그인 사용자도 답의 차이(404 `EXP_INTERVIEW_NOT_READY` / 404 `MY_INTERVIEW_NOT_FOUND`)로 그 지원자 · 그 면접 종류의 일정이 있는지는 알 수 있다(면접 키와 내용은 받지 못한다. 알고 둔 것이다).
- **관리자는 한 명 이상**(409 `LAST_ADMIN`): 관리자 권한을 바꾸는 일(역할 바꾸기 · 관리자 추가 · 관리자 부서 빼기)은 먼저 권한 줄 `ADMIN` 을 잠가(`PermissionService.lockAdminChanges`, `SELECT … FOR UPDATE`) 한 줄로 세운다. 그래서 관리자 둘이 서로를 동시에 내려도 한쪽은 `LAST_ADMIN` 이다. 남는 관리자는 사내 사람 정보에 있는 사람만 센다(퇴사자의 관리자 줄은 세지 않는다). 2026-12-06 점검 M2. 테스트 `LastAdminTest`.
- **그 밖의 조회**: 로그인한 사용자 모두.
  시스템 상태(`GET /system/status`), 페르소나 목록(`GET /personas`).
- 컨트롤러에서 로그인 사용자는 `@AuthenticationPrincipal CurrentUser user` 로 받는다.

## 6. 비밀값 관리

- 비밀값은 환경변수로만 넣는다. 저장소에는 개발용 기본값만 있다.
- `auth.service.SecretsGuard` 가 시작할 때 검사한다: `JWT_SECRET`·`ROOM_TICKET_SECRET` 이 32바이트 미만이면 거부, `local` 이 아닌 프로파일(dev · prod)에서 `INTERNAL_API_KEY`·`ROOM_TICKET_SECRET` 이 개발용 기본값이거나 `INTERNAL_API_KEY` 가 16바이트 미만이면 거부, `local` 을 dev · prod 와 함께 켜면 거부.
- `JWT_SECRET` 을 바꾸면 발급된 access 토큰이 모두 무효가 된다(사용자는 refresh 로 다시 받는다).
- **옛 판이 돌던 서버에 이 판을 처음 올릴 때(2026-12-06 점검 M3)**: 2026-12-06 에 access 토큰의 `sub` 를 숫자 사용자 id 에서 사번으로 바꿨다. 토큰을 읽는 쪽은 서명과 만료만 보므로, 그대로 올리면 옛 토큰이 만료(최대 30분)까지 통한다. 그 사이 옛 토큰의 역할이 그대로 쓰이고, 등록 · 수정아이디에 숫자가 들어가고, 자기 역할 바꾸기 금지(`SELF_ROLE`)를 비켜 간다. 그래서 배포할 때 아래 두 가지를 한다(코드로 막지 않는다. 한 번뿐인 일이고, 이 판은 어차피 DB 를 새로 만드는 배포다).
  1. `JWT_SECRET` 을 새 값으로 바꾼다. 옛 access 토큰은 서명이 맞지 않아 401 이 되고 다시 로그인한다.
  2. Redis 의 refresh 토큰(키 `iv:refresh:*`)을 지운다. 옛 값은 숫자 id 라 남겨 두어도 401 이지만 쓸모없는 값을 남기지 않는다.
  - 처음 설치하는 서버(옛 판이 돈 적이 없는 서버)는 할 일이 없다. 앞으로 토큰 안의 모양을 또 바꿀 때도 같은 절차를 따른다.
- **사내 사람 정보**(2026-12-18): 기본(`app.hr.mode=db`, 설정이 없어도 db)은 같은 DB 계정의 `USERS` · `DEPARTMENT` 표를 읽는다(`user.service.DbPersonDirectory`. 개발 DB 는 접두사가 붙은 `DEV_USERS` · `DEV_DEPARTMENT`). 재직(`STATUS = '0'`) · 휴직(`'3'`. 2026-12-19)인 사람만 로그인할 수 있고, 사람은 녹스아이디(`USERS.KNOX_ID`)로 찾는다. 계정을 넣을 때는 밖에서 받은 글자를 그대로 넣지 않고 사내 USERS 에서 찾은 녹스아이디(USERS 의 값)만 넣고, 이름 · 부서 · 메일은 저장하지 않고 그 ID 로 USERS 에서 읽는다(2026-12-19 사용자 규칙. 넣는 곳은 테스트 `tools/AccountColumnWriteTest` 의 목록에 있어야 한다. `docs/inhouse-hr-tables.md` 4장). 견본(`app.hr.mode=fake`)이면 prod 는 뜨지 않고(`user.service.PersonDirectoryGuard`), dev 는 시작할 때 경고만 남긴다(2026-12-06 점검 M5).
- **경력의 지원자 정보 · 첨부파일 글자 추출이 견본이면**(`app.experienced.source=fake`, `app.experienced.extractor=fake`. 설정이 없어도 견본): prod 는 뜨지 않고(`experienced.sync.service.ExperiencedSourceGuard`), dev 는 시작할 때 경고만 남긴다. 사람 정보와 같은 기준이다(2026-12-06).
- CORS 허용 출처는 `CORS_ALLOWED_ORIGINS`(쉼표로 여러 개). `/api/**` 에만 적용된다.
