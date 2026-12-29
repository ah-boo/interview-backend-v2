---
name: add-candidate-source
description: 지원자 입력 경로를 바꾸거나 늘릴 때 쓴다. 신입 지원자 · 일정 엑셀 양식(열 이름, 블라인드 열)이 바뀐 경우와, 경력 지원자를 채용 시스템에서 가져오는 구현을 붙이는 경우의 절차를 담고 있다. 경력은 채용 시스템의 읽기 전용 DB 테이블에서 읽기로 했다(11/18 회의. 받은 것은 아직 없다. 뷰를 읽는 구현 `ViewExperiencedSource` 는 지어낸 뷰 · 칸 이름으로 만들어 두었고, 기본은 견본 구현 `FakeExperiencedSource` 다).
---

# 지원자 입력 경로 변경·추가

옛 공통 엑셀 올리기(`CandidateSource`, 엑셀 매핑 파일)는 2026-12-06 에 없앴다. 지금 경로는 둘이다.

```
신입: 엑셀 파일 ─ NewGradFileReader.read()        파일 → 줄(키: 값) 목록   ← 읽는 방식(교체 지점)
                   └─ NewGradApplicantService / NewGradScheduleService   검증 + 저장(지원자 표 아홉, 일정 표 셋)
경력: ExperiencedSource.fetchApplicants(since) · fetchInterviews(from)   채용 시스템 → 줄 목록 ← 가져오는 곳(교체 지점)
                   └─ ExpImporter                   지원자 정보 받기(새로 받기 · 내용이 달라진 지원자는 지우고 새로 만들기, 유형 판정 ExpTypes, 첨부파일) · 면접 일정 받기
```

- `newgrad/applicant/service/NewGradFileReader` — 인터페이스. 구현은 `ExcelNewGradFileReader`(첫 행 = 열 이름). 열 표는 `src/main/resources/newgrad-columns.yml`(`app.new-grad.columns-location`)
- `newgrad/applicant/service/NewGradRowMapper` — 열 표의 `column` 을 DB 칸에 잇는다. 블라인드가 아닌 열의 칸이 표에 없으면 서버가 뜨지 않는다
- `experienced/sync/service/ExperiencedSource` — 인터페이스. 구현은 `FakeExperiencedSource`(`app.experienced.source=fake`)와 `ViewExperiencedSource`(`view`. 채용 시스템의 뷰 + 파일 API. 2026-12-09)
- 뷰 이름 · 칸 이름 · 접속 정보 · 파일 API 를 실제 것에 맞추는 일은 새 구현을 만들지 않는다: 설정과 조회 XML 만 고친다(`docs/experienced-view.md` 1장)
- `experienced/sync/service/ExpImporter` — 불러오기 본문. 블라인드 칸(`app.experienced.blind-columns`)은 저장하지 않는다

검증 · 저장 규칙은 서비스(`NewGradApplicantService`, `NewGradScheduleService`, `ExpImporter`) 한곳에 둔다. 읽는 쪽 구현마다 따로 만들지 않는다.

## A. 신입 엑셀 양식이 바뀌었다

대부분 **코드 수정 없이** `newgrad-columns.yml` 만 고치면 된다. 머리말에 규칙이 있다.

| 바뀐 것 | 고칠 곳 |
| --- | --- |
| 열 이름 | 그 열의 `names` 에 더한다 |
| 열 순서 | 고칠 것 없음(열 이름으로 찾는다) |
| 블라인드 열 추가 | `- { key: …, names: [국적], blind: nationality }` |
| 값 모양 | `kind`(text · int · number · date · ym · yn) |
| 필수 열 | `required: true`(없으면 400 `HEADER_MISSING`) |

주의:

- **열 표에 없는 열은 읽지 않고 버린다.** 새 열을 저장하려면 열 표에 더하고, 그 값을 넣을 DB 칸이 있어야 한다(없으면 skill `add-entity-and-migration` 으로 칸부터).
- 현업이 새 양식을 주면 **블라인드 대상인지부터** 확인한다. 애매하면 `blind` 로 두고 물어본다(버린 것은 다시 올리면 되지만, 저장한 것은 지워야 한다).
- 읽는 방식 자체가 달라지면(엑셀이 아닌 형식) `NewGradFileReader` 의 새 구현을 만들고 그 클래스를 빈으로 등록한다(구현은 하나만 뜬다).

## B. 경력 지원자를 채용 시스템에서 가져온다

1. **받는 방식 확인.** 뷰 테이블 · 전용 계정 · API 중 무엇인지, 줄의 칸 이름이 무엇인지. 칸 이름은 `ExperiencedSource` 의 주석과 `ExpKinds` 가 기준이다.
2. **`ExperiencedSource` 의 새 구현.** 기존 `FakeExperiencedSource` 를 고치지 않는다. `@ConditionalOnProperty(prefix = "app.experienced", name = "source", havingValue = "<새 값>")` 으로 고른다.
   - `fetchApplicants(since)`: 지원자 정보. 종류(`ExpKinds` 의 키) → 줄 목록. `fetchInterviews(from)`: 면접 일정 줄 목록(2026-12-17 에 둘로 나눴다). 칸 이름이 다르면 여기서 맞춘다.
   - `openAttachment(fileKey)`: 첨부파일 원본.
   - **블라인드**: 구현이 블라인드 칸을 주더라도 `ExpImporter` 가 저장 전에 버린다. 그래도 받지 않을 수 있으면 받지 않는다.
3. 사내 값(접속 주소, 계정)은 코드에 적지 않고 설정 클래스(`ExperiencedProperties`, `app.experienced.*`)와 환경변수로 받는다.
4. 유형 판정 글자(박사 · 석사 등)가 받은 값과 다르면 `ExpTypes` 를 고친다(`docs/open-questions.md` 55번).
5. **테스트.** `BlindFieldTest` 를 돌려 블라인드 값이 DB · 응답 · Agent 요청 · Agent 가 읽어 가는 지원자 정보에 남지 않는지 확인한다(경력은 `ExpAgentLookupTest`).

## C. 검증 · 저장 규칙을 바꾼다

- 신입: `NewGradApplicantService`(지원자 파일 8종), `NewGradScheduleService`(일정 파일). 다시 올리면 줄을 실제로 지우고 새로 넣는다. 지원자 파일은 그 시즌 · 그 정보의 표 전체를 새 파일의 줄로 바꾸고(면접일이 지난 지원자의 줄은 그대로), 일정 파일은 **파일에 든 조**만 바꾼다(같은 종류 파일 여러 개를 합쳐 받음. 면접일이 지난 조는 그대로. 2026-12-21 ~ 22).
- 경력: `ExpImporter`(없는 지원자는 새로 받고, 받은 내용이 우리 DB 의 것과 하나라도 다른 지원자(`ExpCompare` 가 칸마다 비교)는 딸린 것을 지우고(`wipe`) 새로 만든다 `runApplicants`. 저장하는 칸을 더하면 엔티티의 `@Column` 필드라 비교에 저절로 들어간다. 받은 글자는 `ExpRows.fit` 으로 넣는다(자르지 않는다. 칸보다 길면 `EXP_VALUE_TOO_LONG`), 일정은 따로 받아 갱신 `runSchedules` · `ExpInterviewSchedules`. 2026-12-17).
- 규칙을 바꾸면 `docs/open-questions.md` 1장도 고친다.

## 체크리스트

- [ ] 새 열 · 칸이 블라인드 대상인지 확인했다
- [ ] 검증 · 저장 규칙을 읽는 쪽 구현마다 따로 만들지 않았다
- [ ] `BlindFieldTest` 통과(블라인드 값이 DB · 응답 · Agent 요청 · Agent 가 읽어 가는 지원자 정보에 없다. 경력은 `ExpAgentLookupTest`)
- [ ] `./gradlew build` 통과
