# -*- coding: utf-8 -*-
"""옛 이름(풀어 쓴 소문자)을 명명 규칙의 새 이름으로 한 번에 바꾼다(2026-12-17 에 한 번 돌렸다. 기록으로 남긴다).
정본: db/naming/names.tsv (docs/db-naming-rule.md 의 부록 A · B 에서 build_names.py 가 뽑는다).
바꾸는 곳: 엔티티의 @Table · @Column · @Index · 시퀀스, 설계 SQL(docs/db-v2/20261204/*.sql) 과 그 설명 md,
          조회 매퍼 XML(별칭을 단다), 신입 엑셀 열 표(newgrad-columns.yml 의 column), gen_db_spec.py 의 칸 이름.
제약 · 인덱스 이름: PK_표, CK_표_번호, FK_표_번호, IX_표_번호(설계 SQL 에 적힌 순서. 엔티티의 인덱스는 같은 칸의 설계 이름을 쓴다).
사용(레포 맨 위에서): python db/naming/apply_names.py
옛 이름이 남아 있지 않으면 아무것도 바꾸지 않는다. 표준 라이브러리만 쓴다.
"""
import glob
import io
import os
import re
import sys

ROOT = os.path.normpath(os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..'))
DESIGN = 'docs/db-v2/20261204'
SEQUENCES = {'common_sequence': 'ITV_CMN_SEQ', 'new_grad_sequence': 'ITV_NEW_SEQ',
             'experienced_sequence': 'ITV_EXP_SEQ', 'question_sequence': 'ITV_QST_SEQ'}


def read(path):
    return io.open(os.path.join(ROOT, path), encoding='utf-8', newline='').read()


def write(path, text):
    io.open(os.path.join(ROOT, path), 'w', encoding='utf-8', newline='').write(text)


def load():
    tables, columns = {}, {}
    for line in io.open(os.path.join(ROOT, 'db/naming/names.tsv'), encoding='utf-8').read().split('\n')[1:]:
        cells = line.split('\t')
        if len(cells) >= 3:
            (tables if cells[0] == 'table' else columns)[cells[1]] = cells[2]
    return tables, columns


T, C = load()
WORD = re.compile(r'[A-Za-z_][A-Za-z_0-9]*')


def swap(text, mapping):
    """낱말 단위로 바꾼다."""
    return WORD.sub(lambda m: mapping.get(m.group(0), m.group(0)), text)


def outside_quotes(text, change, inside=None):
    """SQL 의 작은따옴표 글 밖에만 change 를, 안에는 inside 를 적용한다('' 는 따옴표 글자)."""
    parts = re.split(r"('(?:[^']|'')*')", text)
    for i, part in enumerate(parts):
        if i % 2 == 0:
            parts[i] = change(part)
        elif inside:
            parts[i] = inside(part)
    return ''.join(parts)


def in_text(text):
    """설명 글 안: 표 이름, 표.칸, 밑줄이 있는(여러 낱말) 칸 이름만 바꾼다. 한 낱말 칸(name, status …)은 보통 낱말일 수 있어 두지 않는다."""
    names = dict((k, v) for k, v in T.items() if '_' in k)  # agent · persona · permission 은 보통 낱말(파일 이름 등)일 수 있다
    names.update(SEQUENCES)
    names.update((k, v) for k, v in C.items() if '_' in k)
    text = re.sub(r'\b([a-z_0-9]+)\.([a-z_0-9]+)\b',
                  lambda m: (T[m.group(1)] + '.' + C.get(m.group(2), m.group(2))) if m.group(1) in T else m.group(0), text)
    return swap(text, names)


# ---------- 설계 SQL ----------
INDEX_NAMES = {}  # (새 표, 새 칸 목록) → 인덱스 이름
INDEX_COUNT = {}  # 새 표 → 지금까지 붙인 번호


def index_name(table, column_list):
    key = (table, re.sub(r'\s+', '', column_list))
    if key not in INDEX_NAMES:
        INDEX_COUNT[table] = INDEX_COUNT.get(table, 0) + 1
        INDEX_NAMES[key] = 'IX_%s_%02d' % (table, INDEX_COUNT[table])
    return INDEX_NAMES[key]


def design_sql(path):
    text = read(path)
    newline = '\r\n' if '\r\n' in text else '\n'
    both = dict(T)
    both.update(C)
    both.update(SEQUENCES)
    counts = {}
    table = None
    out = []
    for line in text.replace('\r\n', '\n').split('\n'):
        if line.startswith('--'):
            out.append(in_text(line))
            continue
        line = outside_quotes(line, lambda part: swap(part, both), in_text)
        m = re.match(r'^CREATE TABLE (\w+) \($', line)
        if m:
            table = m.group(1)
        elif line.startswith(');'):
            table = None
        m = re.match(r'^(\s+CONSTRAINT )\w+( PRIMARY KEY .*)$', line)
        if m and table:
            line = m.group(1) + 'PK_' + table + m.group(2)
        m = re.match(r'^(\s+CONSTRAINT )\w+( CHECK .*)$', line)
        if m and table:
            counts[('CK', table)] = counts.get(('CK', table), 0) + 1
            line = '%sCK_%s_%02d%s' % (m.group(1), table, counts[('CK', table)], m.group(2))
        m = re.match(r'^(ALTER TABLE (\w+) ADD CONSTRAINT )\w+( FOREIGN KEY .*)$', line)
        if m:
            counts[('FK', m.group(2))] = counts.get(('FK', m.group(2)), 0) + 1
            line = '%sFK_%s_%02d%s' % (m.group(1), m.group(2), counts[('FK', m.group(2))], m.group(3))
        m = re.match(r'^CREATE INDEX \w+ ON (\w+) \((.*)\);$', line)
        if m:
            line = 'CREATE INDEX %s ON %s (%s);' % (index_name(m.group(1), m.group(2)), m.group(1), m.group(2))
        out.append(line)
    write(path, newline.join(out))


# ---------- 엔티티 ----------
def entity(path):
    text = read(path)
    original = text
    found = re.search(r'@Table\(name = "(\w+)"', text)
    table = T.get(found.group(1), found.group(1)) if found else None
    text = re.sub(r'(@Table\(name = ")(\w+)(")', lambda m: m.group(1) + T.get(m.group(2), m.group(2)) + m.group(3), text)
    text = re.sub(r'(@Column\(name = ")(\w+)(")', lambda m: m.group(1) + C.get(m.group(2), m.group(2)) + m.group(3), text)
    text = re.sub(r'(name = "sequence_name", value = ")(\w+)(")', lambda m: m.group(1) + SEQUENCES.get(m.group(2), m.group(2)) + m.group(3), text)

    def index(m):
        columns = ', '.join(C.get(c.strip(), c.strip()) for c in m.group(2).split(','))
        return '@Index(name = "%s", columnList = "%s")' % (index_name(table, columns), columns)
    if table:
        text = re.sub(r'@Index\(name = "(\w+)", columnList = "([^"]+)"\)', index, text)
    if text != original:
        write(path, text)


# ---------- 조회 매퍼 ----------
def mapper(path):
    text = read(path)
    newline = '\r\n' if '\r\n' in text else '\n'
    out = []
    for line in text.replace('\r\n', '\n').split('\n'):
        if '<!--' in line or line.strip().startswith('-->') or not line.strip() or (out and in_comment(out)):
            out.append(line)
            continue
        line = re.sub(r'(\$\{tablePrefix\})(\w+)', lambda m: m.group(1) + T.get(m.group(2), m.group(2)), line)
        # 고르는 칸 한 줄("a.칸" 뿐인 줄): 필드 이름에 맞게 옛 이름을 별칭으로 단다
        bare = re.match(r'^(\s*(?:SELECT\s+(?:DISTINCT\s+)?)?)([A-Za-z]\w*)\.(\w+)(,?)\s*$', line)
        if bare and bare.group(3) in C:
            line = '%s%s.%s AS %s%s' % (bare.group(1), bare.group(2), C[bare.group(3)], bare.group(3), bare.group(4))
        else:
            line = outside_quotes(line, lambda part: re.sub(
                r'\b([A-Za-z]\w*)\.([a-z_0-9]+)\b', lambda m: m.group(1) + '.' + C.get(m.group(2), m.group(2)), part))
        out.append(line)
    write(path, newline.join(out))


def in_comment(lines):
    """앞 줄들에서 XML 주석이 열린 채인가."""
    joined = '\n'.join(lines)
    return joined.rfind('<!--') > joined.rfind('-->')


# ---------- 그 밖 ----------
def columns_yml(path):
    """신입 엑셀 열 표: 지원자 정보 8종의 줄마다 넣을 칸(column)을 새 이름으로 적는다(전에는 적지 않으면 key 와 같았다)."""
    text = read(path)
    newline = '\r\n' if '\r\n' in text else '\n'
    out = []
    applicant = False
    for line in text.replace('\r\n', '\n').split('\n'):
        section = re.match(r'^  (\w+):\s*$', line)
        if section:
            applicant = section.group(1).startswith('applicant')  # 지원자 정보 8종만. 일정 2종(SCHEDULE_…)은 칸에 바로 넣지 않는다
        m = re.match(r'^(\s+- \{ key: )(\w+)(.*) \}\s*$', line)
        if m and applicant and 'blind:' not in line:
            key, rest = m.group(2), m.group(3)
            explicit = re.search(r', column: (\w+)', rest)
            old = explicit.group(1) if explicit else key
            if old in C:
                rest = re.sub(r', column: \w+', '', rest) + ', column: ' + C[old]
                line = m.group(1) + key + rest + ' }'
        out.append(line)
    write(path, newline.join(out))


def replace_in(path, pairs):
    text = read(path)
    for old, new in pairs:
        if old not in text:
            sys.stderr.write('못 찾음: %s 의 %s\n' % (path, old))
        text = text.replace(old, new)
    write(path, text)


def main():
    os.chdir(ROOT)
    if 'CREATE TABLE ITV_' in read(DESIGN + '/persona-db.sql'):
        print('이미 새 이름입니다. 바꾸지 않습니다.')
        return 0
    for path in sorted(glob.glob(DESIGN + '/*.sql')):
        design_sql(path.replace('\\', '/'))
    for path in sorted(glob.glob(DESIGN + '/*.md')):
        path = path.replace('\\', '/')
        text = read(path)
        text = re.sub(r'`([a-z_0-9.]+)`', lambda m: '`' + in_text(C.get(m.group(1), T.get(m.group(1), m.group(1)))) + '`', text)
        both = dict(T)
        both.update(C)
        lines, mermaid = [], False
        for line in text.split('\n'):
            if line.startswith('```'):
                mermaid = line.startswith('```mermaid')
            lines.append(swap(line, both) if mermaid and not line.startswith('```') else in_text(line))
        write(path, '\n'.join(lines))
    for base, _, files in os.walk('src/main/java'):
        for name in sorted(files):
            if name.endswith('.java'):
                entity(os.path.join(base, name).replace('\\', '/'))
    for path in sorted(glob.glob('src/main/resources/mapper/*/*.xml')):
        mapper(path.replace('\\', '/'))
    columns_yml('src/main/resources/newgrad-columns.yml')
    replace_in('src/main/java/com/interview/newgrad/applicant/service/NewGradRowMapper.java', [
        ('KEY_COLUMN = "applicant_number"', 'KEY_COLUMN = "' + C['applicant_number'] + '"'),
        ('SEQ_COLUMN = "sequence_number"', 'SEQ_COLUMN = "' + C['sequence_number'] + '"')])
    spec = read('db/oracle/gen_db_spec.py')
    write('db/oracle/gen_db_spec.py', re.sub(r"'([a-z_0-9]+)': '", lambda m: "'" + C.get(m.group(1), T.get(m.group(1), m.group(1))) + "': '", spec))
    print('표 %d개, 칸 %d가지, 인덱스 %d개의 이름을 바꿨습니다.' % (len(T), len(C), len(INDEX_NAMES)))
    return 0


if __name__ == '__main__':
    sys.exit(main())
