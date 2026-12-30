package com.interview.agentconfig.service;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;

import lombok.Getter;
import lombok.Setter;

/**
 * Agent 로 가는 지원자 프로필에서 블라인드 항목(성별 · 나이 · 가족 등)을 거른다(2026-12-30. 앞에는 Agent 가 하던 일이다. 규칙은 resources/blind_rules.yml).
 * 금지 이름의 칸은 값과 함께 지우고, 글에서 금지 항목이 든 문장은 가린다. 가린 표시만 남은 값과 그래서 비게 된 줄은 싣지 않는다
 * (표시만 든 값은 AI 가 지원자가 그렇게 적은 것으로 읽는다). 이름 · 학교명 · 연락처는 {@link ProfileMask} 가 가린다.
 */
@Component
public class BlindFilter {

    private static final String MARK = "[블라인드 처리됨]";
    private static final Pattern SENTENCE = Pattern.compile("[^.!?\\n]+[.!?]*\\s*|\\n+");

    private final List<Topic> topics;

    @Getter
    @Setter
    static class Rules {
        private String version;
        private List<Topic> topics = new ArrayList<Topic>();
    }

    @Getter
    @Setter
    static class Topic {
        private String code;
        private String label;
        private String description;
        @JsonProperty("profile_keys")
        private List<String> profileKeys = new ArrayList<String>();
        private List<String> keywords = new ArrayList<String>();
        private List<String> patterns = new ArrayList<String>();
        private List<String> allow = new ArrayList<String>();
        /** keywords 와 patterns 를 하나로 컴파일한 것. */
        private Pattern forbidden;
    }

    public BlindFilter() {
        try (InputStream in = new ClassPathResource("blind_rules.yml").getInputStream()) {
            topics = new ObjectMapper(new YAMLFactory()).readValue(in, Rules.class).getTopics();
        } catch (IOException e) {
            throw new IllegalStateException("블라인드 규칙(blind_rules.yml)을 읽을 수 없습니다.", e);
        }
        for (Topic t : topics) {
            List<String> parts = new ArrayList<String>(t.getPatterns());
            for (String k : t.getKeywords()) {
                parts.add(Pattern.quote(k));
            }
            t.setForbidden(Pattern.compile("(?:" + String.join(")|(?:", parts) + ")", Pattern.UNICODE_CHARACTER_CLASS));
        }
    }

    /** 거른 새 프로필. 받은 것은 바꾸지 않는다. */
    public Map<String, Object> filter(Map<String, Object> profile) {
        Object out = walk(profile);
        Map<String, Object> kept = new LinkedHashMap<String, Object>();
        if (out != null) {
            for (Map.Entry<?, ?> e : ((Map<?, ?>) out).entrySet()) {
                kept.put(String.valueOf(e.getKey()), e.getValue());
            }
        }
        return kept;
    }

    /** 거른 값. 가린 표시만 남았거나 그래서 비게 되었으면 null(싣지 않는다). 처음부터 비어 있던 것은 그대로 둔다. */
    private Object walk(Object node) {
        if (node instanceof Map) {
            Map<Object, Object> out = new LinkedHashMap<Object, Object>();
            for (Map.Entry<?, ?> e : ((Map<?, ?>) node).entrySet()) {
                if (forbiddenKey(String.valueOf(e.getKey()))) {
                    continue;
                }
                Object value = walk(e.getValue());
                if (value != null || e.getValue() == null) {
                    out.put(e.getKey(), value);
                }
            }
            return out.isEmpty() && !((Map<?, ?>) node).isEmpty() ? null : out;
        }
        if (node instanceof List) {
            List<Object> out = new ArrayList<Object>();
            for (Object x : (List<?>) node) {
                Object value = walk(x);
                if (value != null || x == null) {
                    out.add(value);
                }
            }
            return out.isEmpty() && !((List<?>) node).isEmpty() ? null : out;
        }
        if (node instanceof String) {
            String masked = mask((String) node);
            return MARK.equals(masked) ? null : masked;
        }
        return node;
    }

    private boolean forbiddenKey(String key) {
        String k = key.toLowerCase(Locale.ROOT);
        for (Topic t : topics) {
            for (String p : t.getProfileKeys()) {
                if (k.equals(p.toLowerCase(Locale.ROOT))) {
                    return true;
                }
            }
        }
        return false;
    }

    /** 금지 항목이 든 문장을 통째로 가린다. 이어진 문장은 표시를 한 번만 남긴다. 걸린 것이 없으면 받은 글 그대로. */
    private String mask(String text) {
        StringBuilder out = new StringBuilder();
        boolean masked = false;
        boolean lastMasked = false;
        Matcher m = SENTENCE.matcher(text);
        while (m.find()) {
            String sentence = m.group();
            if (!hits(sentence)) {
                out.append(sentence);
                lastMasked = false;
                continue;
            }
            if (!lastMasked) {
                int end = sentence.length();
                while (end > 0 && Character.isWhitespace(sentence.charAt(end - 1))) {
                    end--;
                }
                out.append(MARK).append(end == sentence.length() ? " " : sentence.substring(end));
            }
            masked = true;
            lastMasked = true;
        }
        return masked ? out.toString().trim() : text;
    }

    private boolean hits(String sentence) {
        for (Topic t : topics) {
            List<int[]> allowed = null;
            Matcher m = t.getForbidden().matcher(sentence);
            // 겹쳐 나오는 것도 보게 한 글자씩 옮겨 가며 찾는다("나노조립 … 노조"의 뒤의 것)
            for (int from = 0; from <= sentence.length() && m.find(from); from = m.start() + 1) {
                if (allowed == null) {
                    allowed = spans(t.getAllow(), sentence);
                }
                boolean ok = false;
                for (int[] a : allowed) {
                    ok |= a[0] < m.end() && m.start() < a[1];
                }
                if (!ok) {
                    return true;
                }
            }
        }
        return false;
    }

    private static List<int[]> spans(List<String> words, String text) {
        List<int[]> out = new ArrayList<int[]>();
        for (String w : words) {
            for (int at = text.indexOf(w); at >= 0; at = text.indexOf(w, at + 1)) {
                out.add(new int[] { at, at + w.length() });
            }
        }
        return out;
    }
}
