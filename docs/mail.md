# 메일 발송

경력 면접이 끝나면 AI 리포트를 그 면접의 면접위원에게 메일로 보낸다. 신입 면접은 보내지 않는다(2026-11-28 사용자 결정).

## 언제 보내는가

1. 면접 방을 끝낸다 → 면접 직후의 초안 리포트가 만들어진다(실시간 전사 기준, LIVE). **이때는 보내지 않는다.**
2. Agent 가 면접 전체 음성을 다시 받아 적어 백엔드에 보낸다(`PUT /internal/v1/rooms/{roomId}/refined-transcript`).
3. `experienced.report.service.ExpReportWork` 가 그 전사로 리포트를 다시 만든다(REFINED).
4. 그 리포트가 저장되면 `experienced.report.service.ExpMailWork` 가 그 면접(일정)의 면접위원마다 `ITV_EXP_MAIL_SEND` 에 한 줄(PENDING)을 넣는다. 이미 줄이 있으면 다시 PENDING 으로 둔다.
5. `ExpMailWork` 가 `poll-millis` 마다 보낼 때가 된 줄을 조건을 단 고치기로 가져가(RUNNING) `mail.MailSender` 로 보낸다.

- 다시 받아 적은 전사가 오지 않는다고 Agent 가 알리면(`POST_STT_FAILED` 의 `willRetry: false`. API 명세 17.4. 2026-12-24) 면접 중에 받아 적은 말로 만든 리포트로 보낸다(`ExpReportWork.noRefined`). 본문에는 그렇게 만들었다고 적는다. 메일 줄은 리포트가 `SUCCEEDED` 일 때만 가져간다.
- 그 알림도 오지 않으면(Agent 가 죽었다 · 백엔드가 오래 멈췄다) 메일 줄이 생기지 않는다. 화면에는 면접위원마다 "대기"(PENDING)로 보인다.
- 같은 보정 전사를 다시 받으면(Agent 가 답을 못 받아 다시 보냄) 리포트 · 메일을 다시 만들지 않는다(`ExpRoomCallbacks.replaceRefined`). 리포트가 실패로 끝나 있을 때만 다시 만든다.
- 실패하면 `retry-delay-seconds` 뒤에 다시 보내고(RETRY), `max-attempts` 번 모두 실패하면 FAILED 로 남는다(관리자 화면의 "확인 필요").
- 받는 사람은 가져온 일정의 면접위원(녹스아이디 `knox_id`. 2026-12-18 부터 사람 ID 도 녹스아이디)이다. 제목 · 본문은 보낼 때 리포트에서 만들고 표에 두지 않는다. 본문: 한 줄 총평, 전체 의견, 핵심 검증사항 확인 결과(있을 때. 2026-12-16), 항목별 정리.
- 메일 주소는 보낼 때마다 사내 사람 정보(USERS)에서 읽는다(`user.service.PersonDirectory`. 2026-12-06, 새 DB 구상 `experienced-db.md` 3.25). 읽은 주소로 보내고 발송 줄의 `RCPT_EMAIL` 에 남긴다. 줄을 넣을 때는 주소를 남기지 않는다. 주소가 없으면 "받는 사람의 메일 주소가 없습니다"를 까닭으로 실패한 것으로 보고 다시 시도한다(`max-attempts` 번까지).
- 주소는 `USERS.EMAIL` 이다(`user.service.DbPersonDirectory`. 2026-12-18). 재직 · 휴직이 아닌 사람(퇴직 등)은 찾지 못하므로 주소가 없다. 로컬 · 테스트의 견본 사람(리소스 `people/sample-people.tsv`)은 지어낸 주소(`녹스아이디 소문자@example.com`)를 가진다.

## 설정 (`app.mail.*`)

| 값 | 뜻 | 기본 |
| --- | --- | --- |
| `mode` | `off` 보내지 않는다 · `log` 보내지 않고 로그에만 남긴다 · `knox` 사내 메일 | `off` (환경 변수 `MAIL_MODE`) |
| `max-attempts` | 한 통을 보내는 시도의 최대 횟수 | 3 |
| `retry-delay-seconds` | 실패한 뒤 다시 보내기까지 | 300 |
| `poll-enabled`, `poll-millis` | 보낼 메일을 찾는 주기적인 작업과 그 주기 | true, 30000 |
| `stuck-seconds` | "보내는 중"으로 이보다 오래 남으면 다시 보낸다(서버가 중간에 멈춘 경우). 설계의 멈춘 작업 기준(30분, 리포트 · 첨부파일과 같다) | 1800 |

`off` 일 때는 메일 줄을 넣지 않고, 화면에는 SKIPPED(`MAIL_OFF`)로 보인다.
local 에서 흐름을 보려면 `MAIL_MODE=log` 로 띄운다(로그에 받는 사람 Knox ID 와 제목만 남는다).

## 사내 메일(녹스 메일)을 붙이는 법

**고칠 파일은 `mail/KnoxMailSender.java` 하나다.** 발송 기록, 다시 시도, 화면의 상태는 이미 되어 있다.

1. `KnoxMailSender.send(MailMessage message)` 를 채운다. 지금은 "아직 연결되지 않았습니다"라는 오류를 던진다.
   - `message.getRecipientId()` : 받는 사람의 녹스 아이디(메일 주소가 아니다)
   - `message.getRecipientEmail()` : 받는 사람의 메일 주소(보낼 때 사내 사람 정보에서 읽은 것. 위 `PersonDirectory`)
   - `message.getEmployeeNo()`, `getRecipientName()` : 받는 사람의 직원 ID(녹스아이디)와 이름
   - `message.getSubject()`, `getBody()` : 제목과 본문(줄바꿈이 있는 보통 글)
2. 접속 주소 · 인증 값 · 메일 도메인 · 보내는 사람 같은 사내 값은 코드에 적지 않는다. 설정 클래스(예: `mail/KnoxMailProperties`, `app.mail.knox.*`)를 만들어 환경 변수로 받는다. 이 레포는 공개 저장소다.
3. 보내지 못하면 `MailSendException` 을 던진다. 메시지는 관리자 화면(경력 > AI 리포트)에 그대로 보이므로 사람이 읽을 수 있게 쓴다.
4. **보내는 호출에 시간 제한(접속 · 응답)을 꼭 건다.** 메일은 주기 작업 스레드에서 한 통씩 직접 보낸다(`ExpMailWork.runOnce`). 그 스레드는 하나라서, 메일 서버가 답하지 않는데 제한이 없으면 다른 주기 작업이 모두 멈춘다(2026-12-22 점검). 제한에 걸리면 `MailSendException` 을 던진다(다시 시도한다).
5. `MAIL_MODE=knox` 로 띄운다.

알아 둘 것:

- `send` 는 요청 스레드가 아닌 곳(주기적인 작업)에서 한 통씩 불린다. 오래 걸려도 화면은 멈추지 않지만, 한 통이 끝나야 다음 통을 보낸다. 연결 제한 시간을 둔다.
- 보낸 직후 서버가 멈추면 같은 메일이 한 번 더 불릴 수 있다.
- 본문에는 지원자 이름과 리포트 내용이 들어 있다. 로그에 본문을 남기지 않는다.

## 본문

`ExpMailWork.body(...)` 가 리포트의 내용으로 만든다: 지원자 이름, 면접 일시와 장소, 한 줄 요약, 전체 의견, 핵심 검증사항 확인 결과(있을 때), 리포트 항목마다 잘 드러난 부분 · "미흡:" · "확인 안 됨:" 줄(글이 있는 것만. 2026-12-25)과 근거 한 줄. 모양을 바꾸려면 이 메서드만 고친다.

## 정해지지 않은 것

- 다시 받아 적은 전사도, 오지 않는다는 알림도 오지 않은 면접(Agent 가 죽은 경우 등)을 어떻게 할지: 지금은 계속 "대기"다. 면접 중의 글로 만든 리포트가 실패로 끝난 면접의 메일 줄도 "대기"로 남는다.
- 본문의 모양(보통 글인지 HTML 인지, 리포트 전체를 넣을지 화면 주소만 넣을지), 제목의 형식, 보내는 사람.
- 관리자가 실패한 메일을 화면에서 다시 보내는 기능은 없다.
