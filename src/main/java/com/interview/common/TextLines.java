package com.interview.common;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 여러 줄 글을 칸 하나에 줄바꿈으로 이어 두고 다시 나눈다(질문의 예상 답변 유형 · 평가 가이드. 2026-12-15).
 * 신입 · 경력이 함께 쓴다.
 */
public final class TextLines {

    private TextLines() {
    }

    /**
     * 글 목록을 줄바꿈으로 잇는다. 빈 줄은 빼고, 한 줄 안의 줄바꿈은 빈칸으로 바꾼다.
     * max 자를 넘으면 들어가는 줄까지만 둔다. 남는 줄이 없으면 null.
     */
    public static String join(List<String> lines, int max) {
        StringBuilder out = new StringBuilder();
        for (String line : lines == null ? Collections.<String>emptyList() : lines) {
            String t = line == null ? "" : line.replaceAll("\\s+", " ").trim();
            if (t.isEmpty()) {
                continue;
            }
            int add = (out.length() == 0 ? 0 : 1) + t.length();
            if (out.length() + add > max) {
                break;
            }
            if (out.length() > 0) {
                out.append('\n');
            }
            out.append(t);
        }
        return out.length() == 0 ? null : out.toString();
    }

    /** 줄바꿈으로 이은 글을 줄 목록으로 나눈다(빈 줄은 뺀다). null 이면 빈 목록. */
    public static List<String> split(String joined) {
        List<String> out = new ArrayList<String>();
        if (joined == null) {
            return out;
        }
        for (String line : joined.split("\n")) {
            if (!line.trim().isEmpty()) {
                out.add(line.trim());
            }
        }
        return out;
    }
}
