package com.interview.support;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.TreeSet;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * 견주기: 옛 구현의 응답과 새 구현의 응답이 한 글자도 다르지 않은지 본다(목록 조회를 조회 매퍼로 옮길 때. 계획 3절).
 * 다르면 어디가 다른지(JSON 안의 자리와 두 값)를 앞에서부터 몇 개 알려 준다. 통째로 견준 결과만 보면 긴 목록에서 다른 곳을 찾기 어렵다.
 *
 * 쓰는 법:
 * <pre>ListParity.assertSame("경력 내 면접 목록 E1002", oldService.interviews(user), newService.interviews(user));</pre>
 * 배열은 순서까지 같아야 한다(목록의 정렬도 응답의 일부다). 객체는 칸의 순서를 보지 않는다.
 */
public final class ListParity {

    private static final int MAX_REPORTED = 8;

    private ListParity() {
    }

    /** 같지 않으면 다른 자리를 적어 실패한다. */
    public static void assertSame(String what, JsonNode expected, JsonNode actual) {
        List<String> differences = differences(expected, actual);
        if (!differences.isEmpty()) {
            throw new AssertionError(what + ": 옛 응답과 새 응답이 다르다(" + differences.size() + "곳 이상. 앞의 것부터)\n  " + String.join("\n  ", differences));
        }
    }

    /**
     * 뒤에서 도는 작업기가 있어도 견줄 수 있게: 옛 구현 → 새 구현 → 옛 구현 순서로 부르고, 두 옛 응답이 같을 때(그 사이 데이터가 바뀌지 않았을 때)만 견준다.
     * 테스트들은 메모리 DB 하나를 함께 쓰고, 앞선 테스트가 띄운 서버의 작업기(AI 리포트 · 질문 만들기 다시 시도)가 계속 돌며 줄의 상태를 바꾼다.
     * 옛 응답과 새 응답 사이에 그런 일이 생기면 구현이 같아도 응답이 다르다(2026-12-06 에 전체 빌드에서 가끔 실패했다).
     * 데이터가 바뀌었으면 다시 부른다(다섯 번까지). 돌려주는 값: 견준 옛 응답.
     */
    public static JsonNode assertSameStable(String what, java.util.concurrent.Callable<? extends JsonNode> oldCall,
            java.util.concurrent.Callable<? extends JsonNode> newCall) throws Exception {
        for (int attempt = 1;; attempt++) {
            JsonNode before = oldCall.call();
            JsonNode actual = newCall.call();
            JsonNode after = oldCall.call();
            if (differences(before, after).isEmpty()) {
                assertSame(what, before, actual);
                return before;
            }
            if (attempt >= 5) {
                throw new AssertionError(what + ": 견주는 동안 데이터가 계속 바뀌어 견줄 수 없다(옛 응답끼리도 다르다)");
            }
        }
    }

    /** 다른 자리들(최대 {@value #MAX_REPORTED}개). 같으면 빈 목록. "자리: 옛 값 → 새 값" 모양이다. */
    public static List<String> differences(JsonNode expected, JsonNode actual) {
        List<String> out = new ArrayList<String>();
        walk("$", expected, actual, out);
        return out;
    }

    private static void walk(String path, JsonNode a, JsonNode b, List<String> out) {
        if (out.size() >= MAX_REPORTED) {
            return;
        }
        if (a == null || b == null || a.isMissingNode() || b.isMissingNode()) {
            if (a != b && !(missing(a) && missing(b))) {
                out.add(path + ": " + show(a) + " → " + show(b));
            }
            return;
        }
        if (a.isObject() && b.isObject()) {
            TreeSet<String> names = new TreeSet<String>();
            for (Iterator<String> it = a.fieldNames(); it.hasNext();) {
                names.add(it.next());
            }
            for (Iterator<String> it = b.fieldNames(); it.hasNext();) {
                names.add(it.next());
            }
            for (String name : names) {
                walk(path + "." + name, a.get(name), b.get(name), out);
            }
            return;
        }
        if (a.isArray() && b.isArray()) {
            if (a.size() != b.size()) {
                out.add(path + ": 줄 수 " + a.size() + " → " + b.size());
            }
            for (int i = 0; i < Math.min(a.size(), b.size()); i++) {
                walk(path + "[" + i + "]", a.get(i), b.get(i), out);
            }
            return;
        }
        // 숫자는 값으로 견준다(메모리의 응답은 long, 글로 바꿨다 읽은 응답은 int 라 형만 다를 수 있다. JSON 으로는 같은 글자다)
        if (a.isNumber() && b.isNumber()) {
            if (a.decimalValue().compareTo(b.decimalValue()) != 0) {
                out.add(path + ": " + show(a) + " → " + show(b));
            }
            return;
        }
        if (!a.equals(b)) {
            out.add(path + ": " + show(a) + " → " + show(b));
        }
    }

    private static boolean missing(JsonNode n) {
        return n == null || n.isMissingNode();
    }

    private static String show(JsonNode n) {
        if (missing(n)) {
            return "(없음)";
        }
        String text = n.toString();
        return text.length() > 120 ? text.substring(0, 120) + "…" : text;
    }
}
