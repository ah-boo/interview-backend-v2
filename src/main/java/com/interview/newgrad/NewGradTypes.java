package com.interview.newgrad;

import java.util.ArrayList;
import java.util.List;

import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.common.ApiException;

/**
 * 신입 지원자의 유형. 코드 그룹 APPLICANT_TYPE 에서 추가 내용 1 이 NEW_GRAD 인 코드다(`docs/db-v2/20261204/codes.md` 2.3,
 * `new-grad-db.md`. 2026-12-05: 표의 CHECK 를 두지 않고 코드로만 관리한다. 유형을 늘릴 때 코드만 더하면 된다).
 * 처음 값은 공채(OPEN) · 인턴(INTERN) · 장학생(SCHOLARSHIP). 기본사항 파일의 "유형" 칸과 올리기의 applicantType 인자를 이 코드로 맞춘다.
 * 코드 그룹은 {@link NewGradTypeSource} 가 읽어 준다. 요청 하나 안에서는 한 번만 읽는다.
 */
final class NewGradTypes {

    /** 코드 그룹을 읽지 못할 때(스프링 없이 부를 때) 쓰는 처음 값. [코드, 화면 이름] */
    private static final String[][] DEFAULTS = { { "OPEN", "공채" }, { "INTERN", "인턴" }, { "SCHOLARSHIP", "장학생" } };

    /** 코드 이름 말고도 받아 주는 이름: [코드, 다른 이름]. 그 코드가 코드 그룹에 있을 때만 받는다. 이름은 공백을 빼고 견준다. */
    private static final String[][] ALIASES = { { "INTERN", "인턴전환" } };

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

    /** 적힌 글자 → 유형 코드. 코드(대소문자 무시)나 한글 이름(공백 무시)을 받는다. 비어 있거나 알 수 없으면 null. */
    static String code(String text) {
        String key = text == null ? "" : text.replaceAll("\\s+", "");
        if (key.isEmpty()) {
            return null;
        }
        List<String[]> types = types();
        for (String[] t : types) {
            if (t[0].equalsIgnoreCase(key) || t[1].replaceAll("\\s+", "").equals(key)) {
                return t[0];
            }
        }
        for (String[] alias : ALIASES) {
            if (alias[1].equals(key)) {
                for (String[] t : types) {
                    if (t[0].equals(alias[0])) {
                        return t[0];
                    }
                }
            }
        }
        return null;
    }

    /** 유형 코드의 화면 이름(공채 · 인턴 · 장학생). 모르는 코드는 그대로 돌려준다. */
    static String label(String code) {
        for (String[] t : types()) {
            if (t[0].equals(code)) {
                return t[1];
            }
        }
        return code;
    }

    /**
     * 저장돼 있는 기본사항 줄의 유형 코드. 비어 있으면 공채(NewGradCandidates.typeCode 와 같다).
     * 코드로 맞추기 전에 올린 줄에 한글 이름이 남아 있으면 코드로 읽는다(저장된 값은 고치지 않는다).
     */
    static String of(ObjectNode applicantRow) {
        String raw = NewGradCandidates.typeCode(applicantRow);
        String code = code(raw);
        return code == null ? raw : code;
    }

    /** 올리기의 applicantType 인자 → 유형 코드. 없거나 비어 있으면 null(고르지 않음). 모르는 값이면 400 APPLICANT_TYPE_INVALID. */
    static String chosen(String param) {
        if (param == null || param.trim().isEmpty()) {
            return null;
        }
        String code = code(param);
        if (code == null) {
            throw ApiException.badRequest("APPLICANT_TYPE_INVALID",
                    "알 수 없는 유형입니다: \"" + param.trim() + "\". " + joined(0) + " 가운데 하나여야 합니다.");
        }
        return code;
    }

    /**
     * 올린 기본사항 줄의 "유형" 칸을 코드로 맞춘다(줄을 바로 고친다).
     * - 알 수 없는 값이 있으면 400 APPLICANT_TYPE_INVALID(줄 번호와 값).
     * - chosen(고른 유형)이 있으면 빈 칸을 그 유형으로 채우고, 다른 유형인 줄이 있으면 400 APPLICANT_TYPE_MISMATCH.
     * - chosen 이 없으면 빈 칸은 그대로 둔다.
     *
     * @param lines rows 와 같은 순서의 엑셀 줄 번호. 없으면 첫 행이 열 이름인 것으로 보고 센다
     */
    static void normalize(List<ObjectNode> rows, List<Integer> lines, String chosen) {
        List<String> unknown = new ArrayList<String>();
        List<String> mismatched = new ArrayList<String>();
        for (int i = 0; i < rows.size(); i++) {
            ObjectNode row = rows.get(i);
            String raw = NewGradStore.s(row, "applicant_type");
            int line = lines != null && i < lines.size() ? lines.get(i).intValue() : i + 2;
            if (raw.isEmpty()) {
                if (chosen != null) {
                    row.put("applicant_type", chosen);
                }
                continue;
            }
            String code = code(raw);
            if (code == null) {
                unknown.add(line + "행 \"" + raw + "\"");
                continue;
            }
            row.put("applicant_type", code);
            if (chosen != null && !chosen.equals(code)) {
                mismatched.add(line + "행 \"" + raw + "\"");
            }
        }
        if (!unknown.isEmpty()) {
            throw ApiException.badRequest("APPLICANT_TYPE_INVALID",
                    "기본사항 파일에 알 수 없는 유형이 있습니다: " + listed(unknown) + ". " + joined(1) + " 가운데 하나로 적어 주세요.");
        }
        if (!mismatched.isEmpty()) {
            throw ApiException.badRequest("APPLICANT_TYPE_MISMATCH", "고른 유형은 " + label(chosen) + "인데 기본사항 파일에 다른 유형의 줄이 있습니다: "
                    + listed(mismatched) + ". 유형을 '전체'로 두고 올리거나 파일을 확인해 주세요.");
        }
    }

    /** 유형을 쉼표로 이은 글. index 0 = 코드, 1 = 화면 이름. */
    private static String joined(int index) {
        StringBuilder sb = new StringBuilder();
        for (String[] t : types()) {
            sb.append(sb.length() == 0 ? "" : ", ").append(t[index]);
        }
        return sb.toString();
    }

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
