# -*- coding: utf-8 -*-
"""DB 표 · 칸을 뜻 · 옛 이름 · 새 이름으로 찾는다(2026-12-17). 칸 이름을 추측하지 않으려고 쓴다.

쓰는 법(레포 맨 위에서. 표준 라이브러리만 쓴다):
  python db/naming/find.py 지원부서            한글 뜻으로 찾기(논리명 · 설명 · 약어 사전)
  python db/naming/find.py applicant_number    옛 이름(풀어 쓴 영어)으로 찾기
  python db/naming/find.py STRT_DT             새 칸 이름으로 찾기(그 칸이 있는 표를 모두 보인다)
  python db/naming/find.py ITV_EXP_INTV_SESS   표 이름을 주면 그 표의 칸을 모두 보인다
  python db/naming/find.py 면접 방 상태         낱말을 여럿 주면 모두 들어 있는 것만
  python db/naming/find.py DEL_YN 경력          칸 이름과 한글 낱말을 섞어 줘도 된다
  python db/naming/find.py --full STRT_DT      설명을 자르지 않고 보인다(칸이 10개 이하로 나오면 늘 자르지 않는다)

읽는 파일: db/oracle/schema.sql(표 · 칸 · 타입), docs/db-v2/20261204/*.sql(칸 설명 "논리명. 설명"),
db/naming/names.tsv(옛 이름 → 새 이름), db/naming/abbreviations.tsv(약어 사전).
찾는 칸이 없으면 지어내지 않는다: 새 칸은 skill add-entity-and-migration 으로 만든다.
"""
import glob
import io
import os
import re
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))


def read(path):
    return io.open(os.path.join(ROOT, path), encoding='utf-8').read()


def load():
    tables = {}  # 표 -> [(칸, 타입, NULL 허용)]
    for name, body in re.findall(r'create table (\w+) \((.*?)\n    \);', read('db/oracle/schema.sql'), re.S):
        cols = []
        for line in body.split('\n'):
            parts = line.strip().rstrip(',').split()
            if parts and parts[0] != 'constraint':
                kind = parts[1] + (' ' + parts[2] if '(' in parts[1] and ')' not in parts[1] else '')
                cols.append((parts[0], kind, 'not null' not in line))
        tables[name] = cols
    col_doc, tab_doc = {}, {}
    for path in sorted(glob.glob(os.path.join(ROOT, 'docs/db-v2/20261204/*.sql'))):
        text = io.open(path, encoding='utf-8').read()
        for m in re.finditer(r"COMMENT ON COLUMN (\w+)\.(\w+) IS '((?:[^']|'')*)'", text):
            col_doc[(m.group(1), m.group(2))] = m.group(3).replace("''", "'")
        for m in re.finditer(r"COMMENT ON TABLE (\w+) IS '((?:[^']|'')*)'", text):
            tab_doc[m.group(1)] = m.group(2).replace("''", "'")
    old_table, old_column = {}, {}  # 새 이름 -> 옛 이름들
    for line in read('db/naming/names.tsv').split('\n')[1:]:
        f = line.rstrip('\r').split('\t')
        if len(f) >= 3:
            (old_table if f[0] == 'table' else old_column).setdefault(f[2], []).append(f[1])
    abbreviations = []
    for line in read('db/naming/abbreviations.tsv').split('\n')[1:]:
        f = line.rstrip('\r').split('\t')
        if len(f) >= 3:
            abbreviations.append((f[0], f[1], f[2]))
    return tables, col_doc, tab_doc, old_table, old_column, abbreviations


def logical(text):
    """'논리명. 설명' 에서 논리명을 뗀다(괄호 밖 첫 마침표)."""
    depth = 0
    for i, ch in enumerate(text):
        if ch in '([':
            depth += 1
        elif ch in ')]':
            depth = max(0, depth - 1)
        elif ch == '.' and depth == 0 and (i + 1 == len(text) or text[i + 1] == ' '):
            return text[:i].strip(), text[i + 1:].strip()
    return text.strip(), ''


def main(argv):
    full = '--full' in argv
    words = [a for a in argv if not a.startswith('--')]
    if not words:
        print(__doc__)
        return 1
    tables, col_doc, tab_doc, old_table, old_column, abbreviations = load()
    out = []

    def show_column(table, col, kind, nullable, cut):
        name, rest = logical(col_doc.get((table, col), ''))
        if cut and len(rest) > 110:
            rest = rest[:110] + ' … (잘렸다. --full 로 모두 본다)'
        out.append('  %s.%s  %s%s  [%s]' % (table, col, kind, '' if nullable else ' NOT NULL', name))
        if rest:
            out.append('      ' + rest)

    # 표 이름을 그대로 준 경우: 그 표의 칸을 모두 보인다
    exact = [w for w in words if w.upper() in tables]
    if len(words) == 1 and exact:
        table = words[0].upper()
        name, rest = logical(tab_doc.get(table, ''))
        out.append('표 %s  [%s]  옛 이름 %s  (칸 %d개)' % (table, name, ', '.join(old_table.get(table, ['-'])), len(tables[table])))
        if rest:
            out.append('  ' + rest)
        for col, kind, nullable in tables[table]:
            show_column(table, col, kind, nullable, not full)
        print('\n'.join(out))
        return 0

    low = [w.lower() for w in words]

    def hit(*texts):
        hay = ' '.join(t for t in texts if t).lower()
        return all(w in hay for w in low)

    found_tables = [t for t in sorted(tables) if hit(t, tab_doc.get(t, ''), ' '.join(old_table.get(t, [])))]
    if found_tables:
        out.append('== 표 %d개 ==' % len(found_tables))
        for t in found_tables:
            name, rest = logical(tab_doc.get(t, ''))
            out.append('  %s  [%s]  옛 이름 %s' % (t, name, ', '.join(old_table.get(t, ['-']))))
            if rest:
                out.append('      ' + rest)
    # 칸: 이름이 맞는 것을 먼저, 그다음 논리명, 마지막에 설명에만 나오는 것
    by_name, by_logical, by_text = [], [], []
    for t in sorted(tables):
        for col, kind, nullable in tables[t]:
            doc = col_doc.get((t, col), '')
            name = logical(doc)[0]
            olds = ' '.join(old_column.get(col, []))
            row = (t, col, kind, nullable)
            if hit(col, olds):
                by_name.append(row)
            elif hit(name, logical(tab_doc.get(t, ''))[0] if len(low) > 1 else ''):
                by_logical.append(row)
            elif hit(doc, col, olds, t, logical(tab_doc.get(t, ''))[0]):  # 칸 이름과 한글 낱말을 섞어 줘도 찾는다(DEL_YN 경력)
                by_text.append(row)
    limit = 400 if full else 40
    cut = not full and len(by_name) + len(by_logical) + len(by_text) > 10  # 몇 개 안 나오면 값 목록이 끊기지 않게 다 보인다
    for title, rows in (('칸 이름 · 옛 이름이 맞는 것', by_name), ('논리명이 맞는 것', by_logical), ('설명에 나오는 것', by_text)):
        if rows:
            out.append('== %s %d개 ==' % (title, len(rows)))
            for row in rows[:limit]:
                show_column(*(row + (cut,)))
            if len(rows) > limit:
                out.append('  … %d개 더 있다. 낱말을 더 주거나 --full 을 쓴다' % (len(rows) - limit))
    found_abbr = [a for a in abbreviations if hit(a[0], a[1], a[2])]
    if found_abbr:
        out.append('== 약어 사전 %d개 ==' % len(found_abbr))
        for word, abbr, korean in found_abbr[:30]:
            out.append('  %s = %s (%s)' % (abbr, word, korean))
    if not out:
        out.append('찾지 못했다: %s' % ' '.join(words))
        out.append('이름을 지어내지 않는다. 다른 낱말로 다시 찾거나(한글 뜻 · 옛 영어 이름), 정말 없는 칸이면 skill add-entity-and-migration 으로 만든다.')
    print('\n'.join(out))
    return 0


if __name__ == '__main__':
    if hasattr(sys.stdout, 'reconfigure'):
        sys.stdout.reconfigure(encoding='utf-8')
    sys.exit(main(sys.argv[1:]))
