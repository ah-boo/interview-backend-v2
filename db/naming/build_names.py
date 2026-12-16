# -*- coding: utf-8 -*-
"""명명 규칙 문서(docs/db-naming-rule.md)의 표에서 이름 정본 파일 둘을 뽑고 검사한다.
  db/naming/abbreviations.tsv  낱말 → 약어 → 한글 뜻 (3장)
  db/naming/names.tsv          종류(table|column) → 옛 이름 → 새 이름 → 한글 이름 (부록 A · B)
사용(레포 맨 위에서): python db/naming/build_names.py [문서 경로]
표준 라이브러리만 쓴다. 이름을 더하거나 바꿀 때는 문서의 표를 고치고 이 스크립트를 다시 돌린다.
"""
import io
import os
import re
import sys

ROOT = os.path.normpath(os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..'))
DOC = sys.argv[1] if len(sys.argv) > 1 else os.path.join(ROOT, 'docs', 'db-naming-rule.md')
RESERVED = set('ACCESS ADD ALL ALTER AND ANY AS ASC AUDIT BETWEEN BY CHAR CHECK CLUSTER COLUMN COMMENT COMPRESS CONNECT CREATE CURRENT DATE DECIMAL DEFAULT DELETE DESC DISTINCT DROP ELSE EXCLUSIVE EXISTS FILE FLOAT FOR FROM GRANT GROUP HAVING IDENTIFIED IMMEDIATE IN INCREMENT INDEX INITIAL INSERT INTEGER INTERSECT INTO IS LEVEL LIKE LOCK LONG MAXEXTENTS MINUS MLSLABEL MODE MODIFY NOAUDIT NOCOMPRESS NOT NOWAIT NULL NUMBER OF OFFLINE ON ONLINE OPTION OR ORDER PCTFREE PRIOR PUBLIC RAW RENAME RESOURCE REVOKE ROW ROWID ROWNUM ROWS SELECT SESSION SET SHARE SIZE SMALLINT START SUCCESSFUL SYNONYM SYSDATE TABLE THEN TO TRIGGER UID UNION UNIQUE UPDATE USER VALIDATE VALUES VARCHAR VARCHAR2 VIEW WHENEVER WHERE WITH TYPE VALUE'.split())


# 낱말 사전(3장)에는 없지만 규칙(2장 · 3장의 "따로 정한 것")이 정한 토막: 시스템 코드, 영역, 종류 끝말.
RULE_WORDS = [
    ('(system)', 'ITV', u'시스템 코드'), ('(experienced)', 'EXP', u'영역: 경력'), ('(common)', 'CMN', u'영역: 공통(시퀀스)'),
    ('(master)', 'MST', u'끝말: 대표'), ('(information)', 'INFO', u'끝말: 정보'), ('(yes/no)', 'YN', u'끝말: 여부'),
    ('(year_month)', 'YYYYMM', u'끝말: 연월'), ('(grade_point)', 'GPA', u'학점'), ('(follow_up)', 'FLW', u'꼬리 질문'),
    ('(speech_recognition)', 'STT', u'음성 인식'),
]


def main():
    text = io.open(DOC, encoding='utf-8').read().replace('\r\n', '\n')
    abbr = []
    part = text[text.index('## 3. 약어 사전'):text.index('## 4.')]
    for line in part.split('\n'):
        cells = [c.strip() for c in line.strip().strip('|').split('|')]
        if len(cells) == 6 and cells[0] not in ('낱말', '---'):
            for word, korean, code in (cells[0:3], cells[3:6]):
                if word:
                    abbr.append((word, code.strip('`'), korean))
    names = []
    for kind, start, end in (('table', '## 부록 A.', '## 부록 B.'), ('column', '## 부록 B.', None)):
        part = text[text.index(start):(text.index(end) if end else len(text))]
        for line in part.split('\n'):
            cells = [c.strip() for c in line.strip().strip('|').split('|')]
            if len(cells) >= 4 and cells[0 if kind == 'column' else 1].startswith('`'):
                old, new, korean = (cells[0], cells[1], cells[2]) if kind == 'column' else (cells[1], cells[2], cells[3])
                names.append((kind, old.strip('`'), new.strip('`'), korean))
    problems = []
    have = set(code for _, code, _ in abbr)
    for word, code, korean in RULE_WORDS:
        if code not in have:
            abbr.append((word, code, korean))
    codes = set(code for _, code, _ in abbr)
    for kind, old, new, _ in names:
        limit = 26 if kind == 'table' else 30
        if len(new) > limit:
            problems.append('%s 가 %d자를 넘는다: %s' % (new, limit, old))
        if not re.match(r'^[A-Z][A-Z0-9_]*$', new):
            problems.append('대문자 · 숫자 · _ 가 아니다: %s' % new)
        if new in RESERVED:
            problems.append('Oracle 예약어다: %s(%s)' % (new, old))
        if kind == 'table' and not new.startswith('ITV_'):
            problems.append('표 이름이 ITV_ 로 시작하지 않는다: %s' % new)
        for token in new.split('_'):
            if token not in codes and not token.isdigit():
                problems.append('사전에 없는 약어 %s: %s(%s)' % (token, new, old))
    for kind in ('table', 'column'):
        olds = [n[1] for n in names if n[0] == kind]
        if len(olds) != len(set(olds)):
            problems.append('%s 의 옛 이름이 겹친다' % kind)
    news = [n[2] for n in names if n[0] == 'table']
    if len(news) != len(set(news)):
        problems.append('새 표 이름이 겹친다')
    with io.open(os.path.join(ROOT, 'db', 'naming', 'abbreviations.tsv'), 'w', encoding='utf-8', newline='\n') as out:
        out.write(u'word\tabbreviation\tkorean\n')
        for row in sorted(set(abbr)):
            out.write(u'\t'.join(row) + u'\n')
    with io.open(os.path.join(ROOT, 'db', 'naming', 'names.tsv'), 'w', encoding='utf-8', newline='\n') as out:
        out.write(u'kind\told_name\tnew_name\tkorean\n')
        for row in names:
            out.write(u'\t'.join(row) + u'\n')
    print('약어 %d개, 표 %d개, 칸 %d가지' % (len(set(abbr)), len(news), len(names) - len(news)))
    for p in problems:
        print('문제: ' + p)
    return 1 if problems else 0


if __name__ == '__main__':
    sys.exit(main())
