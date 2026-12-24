# -*- coding: utf-8 -*-
"""prompts.json(새 Agent 쪽에서 받은 것) + prompts-ours.json(우리가 더한 것)으로 프롬프트 표 ITV_PROMPT_MST 의 Oracle INSERT 문을 만든다(표준 라이브러리만).

    python db/prompt/make_sql.py            → prompt.sql (접두사 없음. 운영용 · 저장소에 넣는다)
    python db/prompt/make_sql.py DEV_       → prompt-DEV_.sql (개발 DB 용. 저장소에 넣지 않는다)

글은 한 글자도 바꾸지 않는다({{ … }} 는 Agent 가 값을 채우는 자리다). 유형 칸의 null 은 NULL 로 넣는다("모두에 적용").
"""
import io
import json
import os
import re
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
PREFIX = sys.argv[1] if len(sys.argv) > 1 else ''
WHO = 'SYSTEM'
TYPES = ['applicant_type', 'detail_type', 'interview_type']


def q(text):
    return 'NULL' if text is None else "'" + text.replace("'", "''") + "'"


def clob(text):
    """줄마다 글자 값 하나(값 하나는 4000바이트까지라). 줄바꿈은 CHR(10) 으로 이어 빈 줄에서 문장이 끊기지 않는다."""
    lines = text.split('\n')
    for l in lines:
        assert len(l.encode('utf-8')) < 3900, u'한 줄이 너무 길다: ' + l[:40]
    return ('\n    || CHR(10) || ').join(('TO_CLOB(%s)' if i == 0 else '%s') % q(l) for i, l in enumerate(lines))


def unclob(expr):
    """clob() 의 거꾸로. 만든 SQL 을 다시 읽어 원본과 같은지 볼 때 쓴다."""
    return '\n'.join(m.replace("''", "'") for m in re.findall(r"'((?:[^']|'')*)'", expr))


def main():
    rows = [r for name in ('prompts.json', 'prompts-ours.json') for r in json.load(io.open(os.path.join(HERE, name), encoding='utf-8'))]
    table, seq = PREFIX + 'ITV_PROMPT_MST', PREFIX + 'ITV_CMN_SEQ'
    out = [u'-- 프롬프트 %d건(prompts.json · prompts-ours.json 에서 make_sql.py 가 만들었다. 손으로 고치지 않는다).' % len(rows),
           u'-- 표의 줄을 모두 지우고 새로 넣는다. 화면에서 프롬프트를 고치기 시작한 뒤에는 돌리지 않는다(고친 것이 사라진다).',
           u'-- SQL*Plus 는 NLS_LANG=.AL32UTF8 로 돌린다. 글 안의 & 를 묻지 않게 SET DEFINE OFF 를 둔다.',
           u'-- 중간에 오류가 나면 되돌리고 멈춘다(지운 채로 COMMIT 되지 않게).',
           'SET DEFINE OFF;', 'WHENEVER SQLERROR EXIT FAILURE ROLLBACK;',   # 끝의 ; : DBeaver 가 이 두 줄과 DELETE 를 한 문장으로 묶지 않게
           'DELETE FROM %s;' % table]
    seen = set()
    for r in rows:
        key = (r['task'],) + tuple(r[t] for t in TYPES)
        assert key not in seen, u'같은 작업 · 유형 조합이 두 줄이다: %s' % (key,)
        seen.add(key)
        assert r['task'] and all(v is None or 0 < len(v) <= 50 for v in key), key   # 빈 글자는 안 된다(null 이 "모두")
        for part in ('system', 'user'):
            assert r[part].strip() and '\r' not in r[part], (key, part)
            assert unclob(clob(r[part])) == r[part], (key, part)
        out.append('-- %s' % ' / '.join(u'모두' if v is None else v for v in key))
        out.append('INSERT INTO %s (PROMPT_ID, TASK_ID, APLCNT_TYPE, DTL_TYPE, INTV_TYPE, SYSTEM_PROMPT, USR_PROMPT, '
                   'REG_ID, REG_DT, UPD_ID, UPD_DT, DEL_YN) VALUES (\n'
                   "    'PMT' || TO_CHAR(SYSDATE, 'YYYYMMDD') || LPAD(%s.NEXTVAL, 8, '0'),\n    %s,\n    %s,\n    %s,\n"
                   "    '%s', SYSTIMESTAMP, '%s', SYSTIMESTAMP, 'N');"
                   % (table, seq, ', '.join(q(v) for v in key), clob(r['system']), clob(r['user']), WHO, WHO))
    out.append('COMMIT;')
    sql = '\n'.join(out) + '\n'
    assert sql.count('INSERT INTO') == len(rows) and '\n\n' not in sql   # SQL*Plus 는 빈 줄에서 문장을 끊는다
    name = 'prompt%s.sql' % ('-' + PREFIX if PREFIX else '')
    io.open(os.path.join(HERE, name), 'w', encoding='utf-8', newline='\n').write(sql)
    print(u'%s: %d건' % (name, len(rows)))


main()
