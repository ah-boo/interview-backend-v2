# -*- coding: utf-8 -*-
"""Oracle 기준 DB 명세서(ERD + 테이블 명세서)를 만든다.
쓰는 것: db/oracle/schema.sql(표 · 칸 · 기본 키 · 유니크 · 인덱스), db/oracle/design-constraints.sql(CHECK · 외래 키 · 함수 인덱스 · 시퀀스),
칸 설명: db/oracle/changes/*.sql 의 COMMENT(최신) > docs/db-v2/20261204/*.sql 의 COMMENT > 엔티티 Javadoc.
사용(레포 맨 위에서): python db/oracle/gen_db_spec.py  → docs/db-spec-oracle.md 를 다시 쓴다.
표준 라이브러리만 쓴다(Python 3.6 이상). schema.sql · design-constraints.sql 을 먼저 다시 만든 뒤 돌린다.
"""
import glob
import io
import os
import re
import sys
from collections import OrderedDict

ROOT = sys.argv[1] if len(sys.argv) > 1 else os.path.normpath(os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..'))
OUT = sys.argv[2] if len(sys.argv) > 2 else os.path.join(ROOT, 'docs', 'db-spec-oracle.md')


def read(p):
    return io.open(os.path.join(ROOT, p), encoding='utf-8').read()


# ---------- schema.sql ----------
sch = read('db/oracle/schema.sql')
tables = OrderedDict()
for m in re.finditer(r'create table (\w+) \((.*?)\n    \);', sch, re.S):
    cols, pk = [], []
    for line in m.group(2).split('\n'):
        line = line.strip().rstrip(',')
        if not line:
            continue
        if line.startswith('primary key'):
            pk = [c.strip() for c in re.search(r'\((.*)\)', line).group(1).split(',')]
            continue
        parts = line.split()
        name = parts[0]
        rest = ' '.join(parts[1:])
        notnull = rest.endswith('not null')
        typ = rest[:-len('not null')].strip() if notnull else rest
        cols.append({'name': name, 'type': typ.upper(), 'notnull': notnull})
    tables[m.group(1)] = {'cols': cols, 'pk': pk, 'uk': [], 'fk': [], 'ck': [], 'ix': []}
tables = OrderedDict(sorted(tables.items()))

seqs = re.findall(r'create sequence (\w+)', sch)
for m in re.finditer(r'alter table (\w+)\s+add constraint (\w+) unique \((.*?)\);', sch, re.S):
    tables[m.group(1)]['uk'].append((m.group(2), [c.strip() for c in m.group(3).split(',')]))
for m in re.finditer(r'create (unique )?index (\w+) on (\w+) \((.*?)\);', sch):
    tables[m.group(3)]['ix'].append((m.group(2), m.group(4), bool(m.group(1))))

# ---------- design-constraints.sql ----------
dc = read('db/oracle/design-constraints.sql')
seq_alter = re.findall(r'ALTER SEQUENCE (\w+) (.*?);', dc)
for m in re.finditer(r'ALTER TABLE (\w+) ADD CONSTRAINT (\w+) (CHECK|FOREIGN KEY) (.*?);\s*$', dc, re.M):
    t, name, kind, body = m.groups()
    if t not in tables:
        continue
    if kind == 'CHECK':
        tables[t]['ck'].append((name, body.strip()))
    else:
        fm = re.match(r'\((.*?)\) REFERENCES (\w+)\s*\((.*?)\)', body)
        tables[t]['fk'].append((name, [c.strip() for c in fm.group(1).split(',')], fm.group(2), [c.strip() for c in fm.group(3).split(',')]))
for m in re.finditer(r'CREATE (UNIQUE )?INDEX (\w+) ON (\w+) \((.*)\);\s*$', dc, re.M):
    if m.group(3) in tables:
        tables[m.group(3)]['ix'].append((m.group(2), m.group(4), bool(m.group(1))))

# ---------- 설명 ----------
col_doc, tab_doc = {}, {}
AUDIT = {
    'created_at': '등록일시', 'created_by': '등록아이디. 사번(서버가 넣은 줄은 SYSTEM)',
    'updated_at': '수정일시', 'updated_by': '수정아이디. 마지막으로 고친(지우기 포함) 사람의 사번',
    'is_deleted': '삭제 유무. Y 면 지운 줄(줄을 지우지 않고 표시만 한다)',
}

# 3) 엔티티 Javadoc(가장 약함)
for f in glob.glob(os.path.join(ROOT, 'src/main/java/**/*.java'), recursive=True):
    s = io.open(f, encoding='utf-8').read()
    tm = re.search(r'@Table\(name = "(\w+)"', s)
    if not tm:
        continue
    t = tm.group(1)
    cm = re.search(r'/\*\*(.*?)\*/\s*(?:@\w+(?:\([^)]*\))?\s*)*public class', s, re.S)
    if cm:
        txt = re.sub(r'\s*\n\s*\*\s?', ' ', cm.group(1)).strip()
        tab_doc.setdefault(t, ('entity', re.sub(r'\{@link (\w+)\}', r'\1', txt)))
    for fm in re.finditer(r'/\*\*(.*?)\*/((?:\s*@[^\n]*)+)', s, re.S):
        col = re.search(r'@(?:Column|JoinColumn)\(name = "(\w+)"', fm.group(2))
        if col:
            txt = re.sub(r'\s*\n\s*\*\s?', ' ', fm.group(1)).strip()
            txt = re.sub(r'\{@link (\w+)\}', r'\1', txt)
            col_doc.setdefault((t, col.group(1)), ('entity', txt))


def put_comment(t, c, txt, src):
    col_doc[(t.lower(), c.lower())] = (src, txt.replace("''", "'"))


# 2) 설계 SQL, 1) 바꾸기 SQL(날짜순, 늦은 것이 이긴다)
for f in sorted(glob.glob(os.path.join(ROOT, 'docs/db-v2/20261204/*.sql'))):
    s = io.open(f, encoding='utf-8').read()
    for m in re.finditer(r"COMMENT ON COLUMN (\w+)\.(\w+) IS '((?:[^']|'')*)'", s):
        put_comment(m.group(1), m.group(2), m.group(3), 'design')
    for m in re.finditer(r"COMMENT ON TABLE (\w+) IS '((?:[^']|'')*)'", s):
        tab_doc[m.group(1).lower()] = ('design', m.group(2).replace("''", "'"))
TOKEN = re.compile(r"'((?:[^']|'')*)'|t\(\s*(\w+|'\w+')\s*\)|(\w+)|(\|\|)|(,)|(\))", re.S)


def eval_expr(s, pos, var):
    """PL/SQL 글자 잇기('..' || t(x) || y)를 풀어 (값, 끝난 자리). 쉼표 · 닫는 괄호 · 세미콜론에서 멈춘다."""
    out = []
    while True:
        m = re.compile(r"\s*").match(s, pos)
        pos = m.end()
        if pos >= len(s) or s[pos] in ',);':
            return ''.join(out), pos
        m = TOKEN.match(s, pos)
        if not m:
            return ''.join(out), pos
        if m.group(1) is not None:
            out.append(m.group(1).replace("''", "'"))
        elif m.group(2):
            ref = m.group(2)
            out.append(ref.strip("'") if ref.startswith("'") else var.get(ref, '?'))
        elif m.group(3):
            out.append(var.get(m.group(3), '?'))
        pos = m.end()


STMT = re.compile(r"\b(\w+)\s*(?:VARCHAR2\(\d+\)\s*)?:=\s*'(\w+)'\s*;|EXECUTE IMMEDIATE (?='COMMENT ON)|\badd_column\(", re.S)
for f in sorted(glob.glob(os.path.join(ROOT, 'db/oracle/changes/*.sql'))):
    s = io.open(f, encoding='utf-8').read()
    s = re.sub(r'--[^\n]*', '', s)
    var = {}
    for m in STMT.finditer(s):
        if m.group(1):
            var[m.group(1)] = m.group(2)
            continue
        if m.group(0).startswith('EXECUTE'):
            sql, _ = eval_expr(s, m.end(), var)
            cm = re.match(r"COMMENT ON COLUMN (\w+)\.(\w+) IS '(.*)'$", sql, re.S)
            if cm:
                put_comment(cm.group(1), cm.group(2), cm.group(3), 'change')
            tm2 = re.match(r"COMMENT ON TABLE (\w+) IS '(.*)'$", sql, re.S)
            if tm2:
                tab_doc[tm2.group(1).lower()] = ('change', tm2.group(2).replace("''", "'"))
            continue
        args, pos = [], m.end()
        while True:
            v, pos = eval_expr(s, pos, var)
            args.append(v)
            if pos >= len(s) or s[pos] != ',':
                break
            pos += 1
        if len(args) == 4 and '?' not in args[0]:
            put_comment(args[0], args[1], args[3], 'change')


def describe(t, c):
    if (t, c) in col_doc:
        return col_doc[(t, c)][1]
    return AUDIT.get(c, '')


LOGICAL = {  # 주석이 문장으로 시작해 논리명을 뽑지 못한 칸(설명의 첫 말에서 옮김)
    'agent_id': '에이전트 ID', 'ai_model_name': 'AI 모델 이름', 'content': '내용', 'creation_cause': '만든 까닭',
    'employee_number': '사번', 'extraction_status': '추출 상태', 'generation_result': '상태 · 결과', 'generation_status': '상태',
    'grant_source': '받은 곳', 'import_status': '불러오기 상태', 'include_quote': '인용 넣기', 'include_unknown': '확인 안 됨 넣기',
    'match_status': '맞춘 결과', 'origin_kind': '출처', 'prompt_version': '지시문 판', 'report_status': '상태',
    'session_status': '상태', 'skip_reason': '만들지 않은 까닭', 'speaker': '말한 사람', 'speaker_method': '말한 사람 판정 방법',
    'untyped_applicant_count': '유형 없는 지원자 수', 'usage_status': '쓴 결과',
}


def split_logical(txt):
    """'에이전트 ID. AGT + ...' → ('에이전트 ID', 'AGT + ...'). 괄호 밖 첫 마침표에서 자른다."""
    depth = 0
    for i, ch in enumerate(txt):
        if ch in '([':
            depth += 1
        elif ch in ')]':
            depth = max(0, depth - 1)
        elif ch == '.' and depth == 0 and (i + 1 == len(txt) or txt[i + 1] == ' '):
            head = txt[:i].strip()
            if len(head) <= 40:
                if '→' in head:
                    a, b = head.split('→', 1)
                    return a.strip(), ('→' + b + '. ' + txt[i + 1:].strip()).strip()
                return head, txt[i + 1:].strip()
            break
    if len(txt) <= 40:
        return txt, ''
    if '→' in txt:
        head = txt.split('→', 1)[0].strip()
        if 0 < len(head) <= 40:
            return head, '→' + txt.split('→', 1)[1]
    return '', txt


def cell(s):
    return s.replace('|', '\\|').replace('\n', ' ').strip()


def short_table_doc(t):
    d = tab_doc.get(t)
    if not d:
        return ''
    txt = d[1]
    if d[0] == 'entity':
        txt = re.split(r'(?<=[다음])\. ', txt)[0]
        txt = txt.rstrip('.')
    return txt


# ---------- 영역 ----------
AREAS = [
    ('공통 · 시스템', 'common', lambda t: t.startswith('common_code') or t.startswith('permission')),
    ('에이전트 · 질문 설정 · 페르소나', 'agent', lambda t: t in ('agent', 'question_type', 'question_generation_setting', 'question_bank',
                                                       'report_setting', 'report_item', 'follow_up_setting', 'persona')),
    ('신입 채용 시즌 · 지원자 · 일정', 'newgrad-applicant', lambda t: t.startswith('new_grad_recruitment') or t.startswith('new_grad_applicant')
                                                      or t.startswith('new_grad_interviewer')),
    ('신입 리포트 · 질문', 'newgrad-generation', lambda t: t.startswith('new_grad_')),
    ('경력 지원자 · 가져오기', 'exp-applicant', lambda t: t.startswith('experienced_applicant')),
    ('경력 리포트 · 질문', 'exp-generation', lambda t: t in ('experienced_pre_interview_report', 'experienced_pre_interview_report_attachment',
                                                     'experienced_interview_kind_report', 'experienced_check_point',
                                                     'experienced_question_set', 'experienced_question')),
    ('경력 면접 일정 · 면접 방 · 면접 후', 'exp-room', lambda t: t.startswith('experienced_')),
]
area_of = OrderedDict()
for t in tables:
    for title, key, fn in AREAS:
        if fn(t):
            area_of[t] = key
            break
    else:
        area_of[t] = 'etc'
unassigned = [t for t, a in area_of.items() if a == 'etc']
assert not unassigned, unassigned


def mtype(c):
    return re.match(r'[A-Z0-9]+', c['type']).group(0)


def keys_of(t, c):
    k = []
    tb = tables[t]
    if c in tb['pk']:
        k.append('PK')
    if any(c in f[1] for f in tb['fk']):
        k.append('FK')
    if any(c in u[1] for u in tb['uk']):
        k.append('UK')
    return k


def erd(area_key):
    own = [t for t in tables if area_of[t] == area_key]
    rels, stubs = [], OrderedDict()
    for t in own:
        for name, cols, rt, rcols in tables[t]['fk']:
            nullable = any(not next(x for x in tables[t]['cols'] if x['name'] == c)['notnull'] for c in cols)
            card = '|o--o{' if nullable else '||--o{'
            rels.append('    %s %s %s : "%s"' % (rt, card, t, ', '.join(cols)))
            if rt not in own:
                stubs[rt] = True
    out = ['```mermaid', 'erDiagram']
    for t in own:
        out.append('    %s {' % t)
        for c in tables[t]['cols']:
            k = keys_of(t, c['name'])
            if not k:
                continue
            out.append('        %s %s %s' % (mtype(c), c['name'], ', '.join(k)))
        others = sum(1 for c in tables[t]['cols'] if not keys_of(t, c['name']))
        if others:
            out.append('        _ etc "그 밖의 칸 %d개"' % others)
        out.append('    }')
    for t in stubs:
        out.append('    %s {' % t)
        for c in tables[t]['cols']:
            if c['name'] in tables[t]['pk']:
                out.append('        %s %s PK' % (mtype(c), c['name']))
        out.append('    }')
    out += rels
    out.append('```')
    return out, list(stubs)


# ---------- 문서 ----------
L = []
w = L.append
ncols = sum(len(v['cols']) for v in tables.values())
nfk = sum(len(v['fk']) for v in tables.values())
nck = sum(len(v['ck']) for v in tables.values())
nuk = sum(len(v['uk']) for v in tables.values())
nix = sum(len(v['ix']) for v in tables.values())
w('# DB 명세서 (Oracle): ERD · 테이블 명세서')
w('')
w('> 기준: 2026-12-15 `디비변경-화면변경` 브랜치(이식 P037 까지). **Oracle 19c 에 만들어지는 모양 그대로** 적었다: 타입은 Oracle 타입, 제약 · 인덱스 이름은 Oracle 에 걸리는 이름이다.')
w('>')
w('> 만든 법: 아래 파일에서 뽑아 만들었다(손으로 쓰지 않는다). 스키마가 바뀌면 `./gradlew generateOracleSchema generateDesignConstraints` 뒤에 레포 맨 위에서 `python db/oracle/gen_db_spec.py` 로 다시 뽑는다.')
w('> - 표 · 칸 · 타입 · NOT NULL · 기본 키 · 유니크 · 인덱스: `db/oracle/schema.sql`(엔티티에서 `./gradlew generateOracleSchema` 로 나온 것)')
w('> - CHECK · 외래 키 · 함수 인덱스 · 시퀀스 설정: `db/oracle/design-constraints.sql`(`./gradlew generateDesignConstraints`)')
w('> - 논리명 · 설명: Oracle 칸 주석(`COMMENT ON COLUMN`). 단계별 바꾸기 SQL(`db/oracle/changes/`)의 것이 설계 SQL(`docs/db-v2/20261204/`)의 것보다 앞선다. 주석이 없는 칸은 엔티티의 설명을 옮겼다.')
w('>')
w('> 개발 DB 처럼 표 이름에 접두사(`DEV_` 등)를 붙인 곳은 표 · 제약 · 인덱스 이름 앞에 그 접두사가 붙는다. 표와 칸이 왜 그런 모양인지(결정 · 이력)는 [database.md](database.md), 업무 흐름으로 본 그림은 [erd.md](erd.md).')
w('')
w('## 목차')
w('')
w('1. [요약](#1-요약)')
w('2. [공통 규칙](#2-공통-규칙)')
w('3. [ERD](#3-erd)')
w('4. [테이블 목록](#4-테이블-목록)')
w('5. [테이블 명세](#5-테이블-명세)')
w('')
w('## 1. 요약')
w('')
w('| 항목 | 수 |')
w('|---|---|')
w('| 표 | %d |' % len(tables))
w('| 칸 | %d |' % ncols)
w('| 기본 키 | %d |' % sum(1 for v in tables.values() if v['pk']))
w('| 외래 키 | %d |' % nfk)
w('| 유니크 제약 | %d |' % nuk)
w('| CHECK 제약 | %d |' % nck)
w('| 인덱스(유니크 인덱스 포함, 기본 키 · 유니크 제약의 인덱스 제외) | %d |' % nix)
w('| 시퀀스 | %d |' % len(seqs))
w('')
w('## 2. 공통 규칙')
w('')
w('- **타입**: 글자는 `VARCHAR2(n CHAR)`(글자 수 기준), 긴 글은 `CLOB`, 숫자는 `NUMBER(p)` · `NUMBER(p,s)`, 때는 `TIMESTAMP`. 참 · 거짓은 `VARCHAR2(1 CHAR)` 에 `Y` · `N` 을 넣고 CHECK 로 막는다.')
w('- **공통 칸**(거의 모든 표): `created_at` 등록일시, `created_by` 등록아이디(사번, 서버가 넣은 줄은 `SYSTEM`), `updated_at` 수정일시, `updated_by` 수정아이디, `is_deleted` 삭제 유무(Y/N). 줄은 지우지 않고 `is_deleted = Y` 로 표시한다.')
w('- **기본 키 제약 이름**: `schema.sql` 이 이름 없이 만들어 Oracle 이 `SYS_C…` 로 붙인다. 아래 명세의 "기본 키"에는 칸만 적었다.')
w('- **글자 ID**: 접두사 3자 + 만든 날짜 8자리(YYYYMMDD) + 시퀀스 8자리(예 `NGK2026121500000001`). 접두사와 형식은 표마다 CHECK(`REGEXP_LIKE`)로 막는다.')
w('- **외래 키**: 엔티티끼리 연관을 두지 않고 번호만 저장한다. 외래 키는 `design-constraints.sql` 이 건다(이 문서의 FK).')
w('')
w('### 시퀀스')
w('')
w('| 시퀀스 | 설정 | 쓰는 ID 접두사 |')
w('|---|---|---|')
use = {'common_sequence': 'AGT(에이전트) · QTP(질문 유형) · QBK(질문 은행) · RPI(리포트 항목) · PSN(페르소나) · PMA(권한 부여)',
       'new_grad_sequence': 'NGR(채용 시즌) · NGP(사전 리포트) · NGK(면접 종류별 리포트)',
       'experienced_sequence': 'EXI(불러오기) · EXA(첨부) · EPR(사전 리포트) · EKR(면접 종류별 리포트) · EIV(면접 일정) · ERM(면접 방) · EUT(발화) · EFR(꼬리 질문 추천) · EAM(물었음)',
       'question_sequence': 'NGQ · NGI · NGC(신입 묶음 · 질문 · 확인할 점), EQS · EQI · ECP(경력 묶음 · 질문 · 확인할 점)'}
alt = dict(seq_alter)
for s in seqs:
    w('| `%s` | `START WITH 1 INCREMENT BY 1 %s` | %s |' % (s, alt.get(s, ''), use.get(s, '')))
w('')
w('## 3. ERD')
w('')
w('영역마다 그림 하나다. 칸은 키(PK · FK · UK)만 그렸고, 나머지 칸은 "그 밖의 칸 n개"로 줄였다(전체는 5절). 다른 영역의 표는 기본 키만 있는 상자로 그렸다.')
w('')
w('선: `||--o{` 는 "하나에 여러 개"(FK 칸 NOT NULL), `|o--o{` 는 FK 칸이 비어 있을 수 있음. 선의 글은 FK 칸이다.')
w('')
for i, (title, key, _) in enumerate(AREAS, 1):
    own = [t for t in tables if area_of[t] == key]
    w('### 3.%d %s' % (i, title))
    w('')
    w('표 %d개: %s' % (len(own), ', '.join('`%s`' % t for t in own)))
    w('')
    lines, stubs = erd(key)
    L.extend(lines)
    w('')
w('## 4. 테이블 목록')
w('')
w('| 영역 | 표 | 논리명 | 칸 | 기본 키 | FK | 참조됨 |')
w('|---|---|---|---|---|---|---|')
refd = {}
for t, v in tables.items():
    for f in v['fk']:
        refd[f[2]] = refd.get(f[2], 0) + 1
area_title = {k: tt for tt, k, _ in AREAS}
for t, v in tables.items():
    w('| %s | [`%s`](#%s) | %s | %d | %s | %d | %d |' % (area_title[area_of[t]], t, t.replace('_', '_'), cell(short_table_doc(t)), len(v['cols']),
                                               ', '.join(v['pk']), len(v['fk']), refd.get(t, 0)))
w('')
w('## 5. 테이블 명세')
w('')
missing = []
for i, (title, key, _) in enumerate(AREAS, 1):
    w('### 5.%d %s' % (i, title))
    w('')
    for t in [x for x in tables if area_of[x] == key]:
        v = tables[t]
        w('<a id="%s"></a>' % t)
        w('')
        w('#### `%s`' % t)
        w('')
        d = short_table_doc(t)
        if d:
            w('%s' % cell(d))
            w('')
        w('| No | 칸 | 논리명 | 타입 | NULL | 키 | 설명 |')
        w('|---|---|---|---|---|---|---|')
        for n, c in enumerate(v['cols'], 1):
            txt = describe(t, c['name'])
            if not txt:
                missing.append((t, c['name']))
            logical, rest = split_logical(txt)
            if '→' in logical:
                logical, more = logical.split('→', 1)
                logical, rest = logical.strip(), ('→' + more + ('. ' + rest if rest else '')).strip()
            if not logical:
                logical = LOGICAL.get(c['name'], '')
            w('| %d | `%s` | %s | %s | %s | %s | %s |' % (n, c['name'], cell(logical), c['type'], 'N' if c['notnull'] else 'Y',
                                                     ', '.join(keys_of(t, c['name'])), cell(rest)))
        w('')
        w('- 기본 키: (%s)' % ', '.join('`%s`' % c for c in v['pk']))
        for name, cols, rt, rcols in v['fk']:
            w('- FK `%s`: (%s) → `%s`(%s)' % (name, ', '.join(cols), rt, ', '.join(rcols)))
        for name, cols in v['uk']:
            w('- 유니크 `%s`: (%s)' % (name, ', '.join(cols)))
        for name, body, uq in v['ix']:
            w('- %s `%s`: (%s)' % ('유니크 인덱스' if uq else '인덱스', name, cell(body)))
        for name, body in v['ck']:
            w('- CHECK `%s`: `%s`' % (name, cell(body)))
        w('')

io.open(OUT, 'w', encoding='utf-8', newline='\n').write('\n'.join(L) + '\n')
print('tables', len(tables), 'cols', ncols, 'fk', nfk, 'ck', nck, 'uk', nuk, 'ix', nix)
srcs = {}
for t, v in tables.items():
    for c in v['cols']:
        k = (t, c['name'])
        s = col_doc[k][0] if k in col_doc else ('audit' if c['name'] in AUDIT else 'none')
        srcs[s] = srcs.get(s, 0) + 1
print('desc sources', srcs)
print('missing', missing[:40], len(missing))
print('tables without doc', [t for t in tables if t not in tab_doc])
