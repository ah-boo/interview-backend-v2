package com.interview.newgrad;

import java.util.ArrayList;
import java.util.List;

import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;

import com.fasterxml.jackson.databind.node.ObjectNode;

/**
 * 신입 지원자의 유형. 코드 그룹 APPLICANT_TYPE 에서 추가 내용 1 이 NEW_GRAD 인 코드다(`docs/db-v2/20261204/codes.md` 2.3,
 * `new-grad-db.md`. 2026-12-05: 표의 CHECK 를 두지 않고 코드로만 관리한다. 유형을 늘릴 때 코드만 더하면 된다).
 * 처음 값은 공채(OPEN) · 인턴(INTERN) · 장학생(SCHOLARSHIP). 지원자의 유형은 채용 시즌의 유형이다(2026-12-14. 파일의 "유형" 칸은 읽지 않는다).
 * 코드 그룹은 {@link NewGradTypeSource} 가 읽어 준다. 요청 하나 안에서는 한 번만 읽는다.
 */
final class NewGradTypes {

    /** 코드 그룹을 읽지 못할 때(스프링 없이 부를 때) 쓰는 처음 값. [코드, 화면 이름] */
    private static final String[][] DEFAULTS = { { "OPEN", "공채" }, { "INTERN", "인턴" }, { "SCHOLARSHIP", "장학생" } };

    private static final String REQUEST_KEY = NewGradTypes.class.getName() + ".types";

    /** 요청 밖(시작할 때의 작업)에서 읽은 것을 잠깐 기억해 두는 시간. 줄마다 코드 표를 다시 읽지 않게 한다. */
    private static final long KEEP_MILLIS = 2000L;

    /** 신입 유형을 읽어 주는 곳: [코드, 화면 이름] 목록. */
    interface Source {
        List<String[]> newGradTypes();
    }

    private static volatile Source source;
    private static volatile List<String[]> kept;
    private static volatile long keptAt;

    static void source(Source s) {
        source = s;
        kept = null;
    }

    /** 지금의 신입 유형: [코드, 화면 이름], 코드 그룹의 순서대로. */
    @SuppressWarnings("unchecked")
    private static List<String[]> types() {
        Source s = source;
        if (s == null) {
            return defaults();
        }
        RequestAttributes request = RequestContextHolder.getRequestAttributes();
        if (request != null) {
            Object cached = request.getAttribute(REQUEST_KEY, RequestAttributes.SCOPE_REQUEST);
            if (cached != null) {
                return (List<String[]>) cached;
            }
            List<String[]> read = s.newGradTypes();
            request.setAttribute(REQUEST_KEY, read, RequestAttributes.SCOPE_REQUEST);
            return read;
        }
        List<String[]> k = kept;
        long now = System.currentTimeMillis();
        if (k == null || now - keptAt > KEEP_MILLIS) {
            k = s.newGradTypes();
            kept = k;
            keptAt = now;
        }
        return k;
    }

    private static List<String[]> defaults() {
        List<String[]> list = new ArrayList<String[]>();
        for (String[] t : DEFAULTS) {
            list.add(t);
        }
        return list;
    }

    /** 오류 글에 늘어놓는 건수. 넘는 것은 "외 N건"으로 줄인다(ExcelNewGradFileReader 와 같다). */
    private static final int MESSAGE_ITEMS = 5;

    private NewGradTypes() {
    }

    /** 신입의 유형 코드(코드 그룹의 순서대로). */
    static List<String> codes() {
        List<String> codes = new ArrayList<String>();
        for (String[] t : types()) {
            codes.add(t[0]);
        }
        return codes;
    }

    /** 지원자 줄의 유형 코드: 시즌의 유형이다(2026-12-14. NewGradStore 가 줄에 넣는다). 비어 있으면 공채(NewGradCandidates.typeCode 와 같다). */
    static String of(ObjectNode applicantRow) {
        return NewGradCandidates.typeCode(applicantRow);
    }

    /** 오류 글에 늘어놓을 것을 쉼표로 잇는다(넘는 것은 "외 N건"). */
    static String listed(List<String> items) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < items.size() && i < MESSAGE_ITEMS; i++) {
            sb.append(i > 0 ? ", " : "").append(items.get(i));
        }
        if (items.size() > MESSAGE_ITEMS) {
            sb.append(" 외 ").append(items.size() - MESSAGE_ITEMS).append("건");
        }
        return sb.toString();
    }
}
