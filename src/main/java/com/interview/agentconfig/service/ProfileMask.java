package com.interview.agentconfig.service;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Agent 로 가는 지원자 프로필의 글(에세이 · 연구기관 · 첨부파일의 글 등)에서 지원자 이름 · 학교명 · 연락처를 가린다(2026-12-23 사용자 결정:
 * 첨부파일의 글도 보내되 학교명은 보내지 않는다). 성별 · 나이 · 가족 같은 블라인드 항목이 든 문장은 Agent 가 지원자 자료를 받을 때 가린다(config/blind_rules.yaml. API 명세 18장 머리말).
 * shortcut: 학교의 별칭 · 영문 줄임말과 집 주소, 다른 글자에 바로 붙은 두 글자 이름은 가리지 못한다. 사내에서 먼저 만든 개인정보 정규식을 옮겨 올 때 여기에 더한다.
 */
public final class ProfileMask {

    /** 가린 자리에 넣는 말. 괄호를 치면 AI 가 "'[학교]'로만 적혀 있다"처럼 지원자가 그렇게 쓴 것으로 읽는다. */
    static final String NAME = "지원자";
    static final String SCHOOL = "학교";
    static final String CONTACT = "연락처";
    /** 가리고 나니 가린 말만 남은 값("수상단체: 학교"). 남은 정보가 없어 그 항목을 싣지 않는다. */
    private static final Pattern ONLY_MASKS = Pattern.compile("[\\s\\p{Punct}·]*(?:(?:" + NAME + "|" + SCHOOL + "|" + CONTACT + ")[\\s\\p{Punct}·]*)+");

    private static final Pattern ANY_SCHOOL = Pattern.compile("[가-힣A-Za-z0-9]{1,20}(?:대학교|고등학교)"
            + "|(?:[A-Z][\\w.&'-]{0,30} ){0,6}University(?: of(?: [A-Z][\\w.-]{0,30}){1,4})?");
    /** 전화번호 사이에 오는 것: "010 - 1234 - 5678", "010) 1234-5678", "+82 (0)10-…". */
    private static final String GAP = "[\\s\\u00a0().\\u2013-]{0,3}";
    private static final Pattern ANY_CONTACT = Pattern.compile("[\\w.+-]{1,64}@[\\w-]{1,64}(?:\\.[\\w-]+)+"
            + "|(?<!\\d)\\d{6}\\s*-\\s*[0-9*]{7}(?![0-9*])"
            + "|(?<!\\d)(?:\\+82" + GAP + "0?" + GAP + "|0)1[016-9]" + GAP + "\\d{3,4}" + GAP + "\\d{4}(?!\\d)"
            // 지역번호는 사이가 있을 때만. "2020-02 2021-2023" 같은 날짜는 앞의 숫자로 가린다
            + "|(?<!\\d)(?<!\\d[./-])0(?:2|[3-8]\\d\\d?)[\\s()\\u2013-]{1,3}\\d{3,4}[\\s.\\u2013-]{1,3}\\d{4}(?!\\d)");
    private static final String NAME_START = "(?:(?<![가-힣])|(?<=성명|이름|이력서))";

    private ProfileMask() {
    }

    /** profile 의 모든 글을 가린 새 프로필. name: 지원자 이름, schools: 그 지원자의 학력 줄에 있는 학교명. 숫자(시스템 계산)는 그대로다. */
    public static Map<String, Object> mask(Map<String, Object> profile, String name, Collection<String> schools) {
        Map<Pattern, String> rules = new LinkedHashMap<Pattern, String>();
        rules.put(ANY_CONTACT, CONTACT);
        // 긴 이름부터: "한국대학교 부설 연구소"처럼 다른 학교명을 품은 이름이 먼저 지워지게
        List<String> known = new ArrayList<String>(schools);
        Collections.sort(known, Comparator.comparingInt(String::length).reversed());
        for (String school : known) {
            String s = school.trim();
            if (s.length() < 2) {
                continue;
            }
            rules.put(knownSchool(s), SCHOOL);
            if (s.endsWith("대학교")) {
                // 줄여 쓴 "한국대 · 한국대학원". 뒤에 다른 글자가 이어지면("한국대표") 학교가 아니다
                rules.put(Pattern.compile(Pattern.quote(s.substring(0, s.length() - 2))
                        + "(?:학원|(?![가-힣])|(?=에서|에 |의 |를 |와 |졸업))"), SCHOOL);
            }
        }
        rules.put(ANY_SCHOOL, SCHOOL);
        String n = name == null ? "" : name.trim();
        if (n.length() >= 2) {
            rules.put(nameOf(n), NAME);
        }
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        for (Map.Entry<String, Object> e : profile.entrySet()) {
            Object masked = walk(e.getValue(), rules);
            if (!gone(e.getValue(), masked)) {
                out.put(e.getKey(), masked);
            }
        }
        return out;
    }

    /** 학력 줄의 학교명. "가상 대학교"처럼 띄어 써도 같은 학교이고, 영문은 낱말일 때만이다(MIT 가 LIMIT 을 가리지 않게). */
    private static Pattern knownSchool(String school) {
        String s = school.replaceAll("\\s", "");
        String body = s.length() < 5 ? Pattern.quote(school) : letters(s, "\\s?");
        return Pattern.compile((latin(s.charAt(0)) ? "(?<![A-Za-z0-9])" : "") + body + (latin(s.charAt(s.length() - 1)) ? "(?![A-Za-z0-9])" : ""));
    }

    /**
     * 지원자 이름. "홍 길 동" · "홍 길동"도 같은 이름이지만 "이상 현상"은 이상현이 아니다.
     * 두 글자 이름은 흔한 낱말과 겹쳐("이용해") 낱말이거나 조사가 붙었을 때만 가린다.
     */
    private static Pattern nameOf(String name) {
        String n = name.replaceAll("\\s", "");
        if (!n.matches("[가-힣]{2,}")) {
            return Pattern.compile("(?<![A-Za-z가-힣])" + Pattern.quote(name) + "(?![A-Za-z])");
        }
        String spaced = letters(n, "\\s+") + "|" + n.charAt(0) + "\\s+" + n.substring(1)
                + (n.length() < 4 ? "" : "|" + n.substring(0, 2) + "\\s+" + n.substring(2));
        if (n.length() == 2) {
            return Pattern.compile(NAME_START + "(?:" + n + "|" + spaced + ")(?=(?:은|는|이|가|을|를|의|도|와|과|님|씨|에게|입니다|이며|이고)?(?![가-힣]))");
        }
        return Pattern.compile(n + "|" + NAME_START + "(?:" + spaced + ")");
    }

    private static String letters(String text, String between) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            sb.append(i == 0 ? "" : between).append(Pattern.quote(text.substring(i, i + 1)));
        }
        return sb.toString();
    }

    private static boolean latin(char c) {
        return c < 128 && Character.isLetterOrDigit(c);
    }

    /** 가리고 나니 남은 정보가 없는 값: 가린 말만 남은 글, 그래서 비게 된 줄 · 묶음. 가리기 전부터 그랬던 값은 그대로 둔다. */
    private static boolean gone(Object before, Object after) {
        if (after == null || after.equals(before)) {
            return false;
        }
        if (after instanceof String) {
            return ONLY_MASKS.matcher((String) after).matches();
        }
        return after instanceof Map ? ((Map<?, ?>) after).isEmpty() : after instanceof List && ((List<?>) after).isEmpty();
    }

    private static Object walk(Object value, Map<Pattern, String> rules) {
        if (value instanceof Map) {
            Map<Object, Object> out = new LinkedHashMap<Object, Object>();
            for (Map.Entry<?, ?> e : ((Map<?, ?>) value).entrySet()) {
                Object masked = walk(e.getValue(), rules);
                if (!gone(e.getValue(), masked)) {
                    out.put(e.getKey(), masked);
                }
            }
            return out;
        }
        if (value instanceof List) {
            List<Object> out = new ArrayList<Object>();
            for (Object v : (List<?>) value) {
                Object masked = walk(v, rules);
                if (!gone(v, masked)) {
                    out.add(masked);
                }
            }
            return out;
        }
        if (!(value instanceof String)) {
            return value;
        }
        String text = (String) value;
        for (Map.Entry<Pattern, String> rule : rules.entrySet()) {
            text = rule.getKey().matcher(text).replaceAll(Matcher.quoteReplacement(rule.getValue()));
        }
        return text;
    }
}
