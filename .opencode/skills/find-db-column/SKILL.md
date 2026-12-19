---
name: find-db-column
description: DB 표나 칸을 읽거나 쓰는 코드를 만들기 전에 쓴다(조회 SQL, 엔티티 필드, 저장 · 고치기 로직, 테스트 SQL). 칸 이름이 약어(APLCNT_NO, STRT_DT)라 이름만 보고 뜻을 추측하면 틀린다. 뜻 · 옛 이름 · 새 이름으로 표와 칸을 찾고, 칸 설명에서 값 목록 · 넣는 때 · 쓰임을 확인한 뒤에 쓰는 절차를 담고 있다.
---

# DB 표 · 칸 찾기(이름을 추측하지 않는다)

2026-12-17 부터 표 · 칸 이름은 명명 규칙의 약어다(`ITV_EXP_INTV_SESS.STRT_ID`). **이름만 보고 뜻을 정하지 않는다.** `STRT_DT` 는 시작 시각이고 `STRT_ID` 는 시작을 누른 사람의 ID(녹스아이디)다. 규칙의 원본은 `AGENTS.md` 2장 · 2.1절과 `docs/db-naming-rule.md` 다.

## 언제 쓰는가

- 조회 매퍼(XML)에 칸을 적을 때, 테스트에 SQL 을 적을 때
- 서비스 코드에서 엔티티의 어느 필드를 읽고 쓸지 정할 때("이 값이 어디에 들어 있나")
- 새 칸이 필요해 보일 때(이미 있는 칸인지 먼저 본다)

## 절차

1. **찾는다**(레포 맨 위에서. 표준 라이브러리만 쓴다):

   ```
   python db/naming/find.py 지원부서            # 한글 뜻
   python db/naming/find.py applicant_number    # 옛 이름(풀어 쓴 영어) = 엔티티 필드를 밑줄로 쓴 이름
   python db/naming/find.py STRT_DT             # 새 칸 이름. 그 칸이 있는 표를 모두 보인다
   python db/naming/find.py ITV_EXP_INTV_SESS   # 표 이름. 그 표의 칸을 모두 보인다
   python db/naming/find.py 면접 방 상태         # 낱말 여럿 = 모두 들어 있는 것만
   python db/naming/find.py DEL_YN 경력          # 칸 이름과 한글 낱말을 섞어도 된다
   python db/naming/find.py --full STRT_DT      # 설명을 자르지 않고(`잘렸다` 가 보이면 이것으로 다시 본다)
   ```

   결과 한 줄은 `표.칸  타입  [논리명]` 이고 그 아래가 설명이다.

2. **설명을 읽고 고른다.** 이름이 비슷한 칸이 여럿 나오면 논리명이 아니라 설명으로 고른다. 설명에서 볼 것:
   - **값 목록**: `RUNNING · RETRY · SUCCEEDED · FAILED` 처럼 적힌 값만 온다. 코드에서 다른 글자와 비교하지 않는다.
   - **누가 언제 넣는가 · NULL 인 때**: "다 만든 줄만 채운다", "늘 SYSTEM", "지금은 늘 등록일과 같다" 같은 말이 있다. 이런 칸을 조건에 쓰면 뜻이 달라진다.
   - **삭제 유무(`DEL_YN`)**: 표마다 다르다. "늘 N(줄을 실제로 지운다)"인 표가 있다.
   - **쓰임**: "우선 저장해 두는 칸이다(지금은 화면 · AI 에 쓰지 않는다)"라고 적힌 칸은 화면 · AI 로 내보내기 전에 사람에게 묻는다(블라인드 채용).
   - **"확인 필요"**: 뜻이 아직 정해지지 않은 칸이다. 뜻을 정해서 쓰지 말고 묻는다.

3. **그대로 적는다.**
   - 매퍼 XML: `별칭.칸` 으로 적고 SELECT 에는 `AS 필드를_밑줄로_쓴_이름` 별칭을 단다(`a.APLCNT_NO AS applicant_number`). 표 이름 앞에는 `${tablePrefix}`. 자세한 것은 skill `add-query-mapper`.
   - Java: 엔티티의 필드 이름은 풀어 쓴 영어 그대로다(`applicantNumber`). 칸 이름으로 엔티티를 찾으려면 `@Column(name = "APLCNT_NO"` 를 찾는다.

4. **없으면 지어내지 않는다.** 다른 낱말로 다시 찾는다(한글 뜻, 옛 영어 이름, 화면에 보이는 이름). 정말 없는 칸이면 skill `add-entity-and-migration` 으로 만든다(약어는 `db/naming/abbreviations.tsv` 에서 찾는다).

## 검사가 잡는 것 · 못 잡는 것

| | 잡는 것 | 못 잡는 것 |
|---|---|---|
| `MapperColumnTest` | 매퍼 XML 에 그 표에 없는 칸을 적은 것, 별칭 없이 적은 칸, 소문자로 적은 칸, 그 자리에서 보이지 않는 별칭 | 있는 칸을 뜻을 잘못 알고 쓴 것, FROM 안의 SELECT · WITH 의 별칭으로 읽은 칸 |
| `OracleSchemaTest` | 규칙 · 약어 사전에 없는 표 · 칸 이름(엔티티) | 위와 같다 |
| `PersonalColumnTest` | 사람 이름 · 메일 · 전화번호 같은 개인정보 칸에 `_ENC` · `_HASH` 칸이 없는 것 | 이름과 설명에 드러나지 않는 개인정보 칸, 글 속에 섞인 개인정보 |
| `TablePrefixTest` | 매퍼의 없는 표 이름, `${tablePrefix}` 빠짐 | |

`MapperColumnTest` 가 정상 SQL 낱말을 막으면 그 테스트의 `WORDS` 에 더한다(칸 이름이면 `별칭.칸` 으로 고친다). `JOIN … USING (칸)` 은 별칭을 붙일 수 없어 쓰지 않고 `ON` 으로 적는다.

`…_ENC`(암호문) · `…_HASH`(해시) 칸은 지금 늘 비어 있다(2026-12-17). 조회 · 저장에는 평문 칸(`NM` · `ADVSR` 등)을 쓴다.

뜻이 맞는지는 검사가 보지 못한다. 그래서 2번(설명 읽기)을 건너뛰지 않고, 새 조회에는 그 조회를 돌려 값을 확인하는 테스트를 같이 쓴다.

## 설명이 코드와 다르면

설명이 낡았으면 코드를 그 설명에 맞추지 말고 **설명을 고친다**: 설계 SQL(`docs/db-v2/20261204/*.sql`)의 `COMMENT ON COLUMN` 을 `논리명. 설명` 꼴로 고치고 `./gradlew generateDesignConstraints` → `python db/oracle/gen_db_spec.py` 를 돌린다(`AGENTS.md` 2장).

## 끝내기 전에

- [ ] 쓴 칸마다 `find.py` 로 표 · 뜻을 확인했다(추측한 이름이 없다)
- [ ] 값 목록 · NULL 인 때 · 삭제 유무를 설명대로 다뤘다
- [ ] "확인 필요" · "우선 저장해 두는 칸"은 묻고 썼다
- [ ] `./gradlew test` 가 통과한다(`MapperColumnTest` 포함)
