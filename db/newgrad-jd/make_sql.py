# -*- coding: utf-8 -*-
"""공채 JD 자료에서 뽑은 md(jd-*.md)로 신입 JD 표 ITV_NEW_JD_MST 의 Oracle INSERT 문을 만든다(표준 라이브러리만).

    python db/newgrad-jd/make_sql.py            → newgrad-jd.sql (접두사 없음. 운영용 · 저장소에 넣는다)
    python db/newgrad-jd/make_sql.py DEV_       → newgrad-jd-DEV_.sql (개발 DB 용. 저장소에 넣지 않는다)

md 의 모양: "## 슬라이드 N — 사업부 > 직무" 제목 아래에 "### Role" · "### Recommended Subject" · "### Requirements" ·
"### Pluses" · "### Career Vision" 구역이 온다. 같은 사업부 > 직무의 슬라이드는 이어 붙인다(구역이 다음 장으로 넘어간다).
넣지 않는 것: 근무지, Career Vision(표에 칸이 없다. 2026-12-23 사용자 결정).
"""
import collections
import glob
import io
import os
import re
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
PREFIX = sys.argv[1] if len(sys.argv) > 1 else ''
WHO = 'SYSTEM'
SECTIONS = collections.OrderedDict([('Role', 'RESP_TXT'), ('Recommended Subject', 'RCMD_CRS_TXT'),
                                    ('Requirements', 'NEED_CMPTNC_TXT'), ('Pluses', 'PREF_CMPTNC_TXT'),
                                    ('Career Vision', None)])
TITLE = re.compile(u'^## 슬라이드 \\d+ — (.+?) > (.+?)\\s*$')


def parse(md):
    """(사업부, 직무) → {'intro': [줄], 'Role': [줄], ...}. 나온 차례를 지킨다."""
    jobs = collections.OrderedDict()
    key = section = None
    for line in md.replace('\r\n', '\n').split('\n'):
        if line.startswith('## '):
            m = TITLE.match(line)
            new = (m.group(1).strip(), m.group(2).strip()) if m else None
            if new != key:          # 같은 직무의 다음 장이면 구역을 이어 간다
                key, section = new, 'intro'
                if key:
                    assert key not in jobs, u'떨어진 장에 같은 직무가 또 나온다: %s > %s' % key
                    jobs[key] = collections.OrderedDict()
            continue
        if key is None:
            continue
        if line.startswith('### '):
            name = line[4:].strip()
            if name in SECTIONS:
                section = name
            continue                # 그 밖의 ### 는 사업부 이름 띠다(제목에 이미 있다)
        if re.match(u'^- (직무|근무지) ?:', line):
            continue
        jobs[key].setdefault(section, []).append(line.rstrip())
    return jobs


def body(lines):
    """구역의 글. 소제목(**…**)은 [ … ] 로, 빈 줄은 하나로 줄인다."""
    out = []
    for line in lines:
        line = re.sub(r'^\*\*(.+)\*\*$', r'[\1]', line)
        if line or (out and out[-1] and not out[-1].startswith('[')):   # 소제목 바로 아래의 빈 줄은 뺀다
            out.append(line)
    return '\n'.join(out).strip('\n')


def intro(lines):
    """직무 소개: 자료에서 줄이 나뉜 한 문단이라 한 줄로 잇는다."""
    return ' '.join(re.sub(r'^- ', '', l).strip() for l in lines if l.strip())


def q(text):
    return "'" + text.replace("'", "''") + "'"


def clob(text):
    """줄마다 글자 값 하나(값 하나는 4000바이트까지라). 줄바꿈은 CHR(10) 으로 이어 빈 줄에서 문장이 끊기지 않는다."""
    lines = text.split('\n')
    for l in lines:
        assert len(l.encode('utf-8')) < 3900, u'한 줄이 너무 길다: ' + l[:40]
    return ('\n    || CHR(10) || ').join(('TO_CLOB(%s)' if i == 0 else '%s') % q(l) for i, l in enumerate(lines))


def main():
    sources = sorted(glob.glob(os.path.join(HERE, 'jd-*.md')))
    assert len(sources) == 1, u'jd-*.md 는 하나만 둔다(최신 것만 넣는다): %s' % sources
    jobs = parse(io.open(sources[0], encoding='utf-8').read())
    table, seq = PREFIX + 'ITV_NEW_JD_MST', PREFIX + 'ITV_NEW_SEQ'
    out = [u'-- 신입 JD %d건(%s 에서 make_sql.py 가 만들었다. 손으로 고치지 않는다).' % (len(jobs), os.path.basename(sources[0])),
           u'-- 최신 것만 둔다: 표의 줄을 모두 지우고 새로 넣는다. 다시 돌려도 된다. 끝에서 COMMIT 한다.',
           u'-- SQL*Plus 는 NLS_LANG=.AL32UTF8 로 돌린다. 글 안의 & 를 묻지 않게 SET DEFINE OFF 를 둔다.',
           u'-- 중간에 오류가 나면 되돌리고 멈춘다(지운 채로 COMMIT 되지 않게).',
           'SET DEFINE OFF;', 'WHENEVER SQLERROR EXIT FAILURE ROLLBACK;',   # 끝의 ; : DBeaver 가 이 두 줄과 DELETE 를 한 문장으로 묶지 않게
           'DELETE FROM %s;' % table]
    report = []
    for (division, job), parts in jobs.items():
        row = collections.OrderedDict([('APLY_DIV', division), ('JOB_CTGR', job), ('JOB_DSCR_TXT', intro(parts.get('intro', [])))])
        for name, column in SECTIONS.items():
            if column:
                row[column] = body(parts.get(name, []))
        for column, value in row.items():
            assert value, u'%s > %s 의 %s 가 비었다' % (division, job, column)
        assert len(division) <= 50 and len(job) <= 50 and len(row['JOB_DSCR_TXT']) <= 1000, (division, job)
        values = [q(row['APLY_DIV']), q(row['JOB_CTGR']), q(row['JOB_DSCR_TXT'])] + [clob(row[c]) for c in SECTIONS.values() if c]
        out.append(u'-- %s > %s' % (division, job))
        out.append('INSERT INTO %s (JD_ID, %s, REG_ID, REG_DT, UPD_ID, UPD_DT, DEL_YN) VALUES (\n'
                   "    'NJD' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(%s.NEXTVAL, 8, '0'),\n    %s,\n"
                   "    '%s', SYSTIMESTAMP, '%s', SYSTIMESTAMP, 'N');"
                   % (table, ', '.join(row), seq, ',\n    '.join(values), WHO, WHO))
        report.append(u'%s > %s: %s' % (division, job, ' '.join(
            '%s=%dB' % (c, len(v.encode('utf-8'))) for c, v in row.items() if c.endswith('_TXT'))))
    out.append('COMMIT;')
    sql = '\n'.join(out) + '\n'
    # 스스로 확인: 줄 수, 빈 줄 없음(SQL*Plus 가 빈 줄에서 문장을 끊는다), 빼기로 한 구역이 섞이지 않음
    assert sql.count('INSERT INTO') == len(jobs) and '\n\n' not in sql
    assert 'Career Vision' not in sql and u'근무지 :' not in sql
    name = 'newgrad-jd%s.sql' % ('-' + PREFIX if PREFIX else '')
    io.open(os.path.join(HERE, name), 'w', encoding='utf-8', newline='\n').write(sql)
    print(u'%s: %d건' % (name, len(jobs)))
    print('\n'.join(report))


main()
