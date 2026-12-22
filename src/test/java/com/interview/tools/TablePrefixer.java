package com.interview.tools;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Oracle 스크립트(db/oracle 의 schema.sql · design-constraints.sql · check-references.sql · reset-app-tables.sql)의 표 · 시퀀스 · 제약 · 인덱스 이름 앞에 환경 접두사를 붙인다.
 * 개발과 운영이 같은 DB 계정을 써서 개발의 것만 `DEV_` 로 가른다(2026-12-07). Oracle 은 한 계정 안에서 제약 · 인덱스 이름도 겹치면 안 된다.
 *
 * 실행: ./gradlew generatePrefixedSchema            → build/db/oracle-prefixed/ 에 DEV_ 를 붙인 스크립트를 만든다.
 *       ./gradlew generatePrefixedSchema -PtablePrefix=QA_
 * 원본(db/oracle)은 접두사 없이 그대로 둔다(운영용). 붙인 것은 만들어 쓰고 저장소에 넣지 않는다.
 *
 * 이름이 오는 자리만 바꾼다(create/alter/drop table · sequence, create index … on …, drop index, constraint, references, comment on).
 * 조회문은 FROM 뒤의 우리 표(ITV_ 로 시작)만 바꾼다(check-references.sql. 2026-12-22).
 * 칸 이름, 글자 값, 주석 줄은 건드리지 않는다. 이미 붙은 이름에는 다시 붙이지 않는다.
 */
public final class TablePrefixer {

    private static final Pattern INDEX = Pattern.compile(
            "\\b(create\\s+(?:unique\\s+)?index\\s+)(\\w+)(\\s+on\\s+)(\\w+)", Pattern.CASE_INSENSITIVE);
    private static final Pattern NAMED = Pattern.compile(
            "\\b((?:create|alter|drop)\\s+(?:table|sequence)\\s+|drop\\s+index\\s+|comment\\s+on\\s+(?:table|column)\\s+|references\\s+|constraint\\s+)(\\w+)",
            Pattern.CASE_INSENSITIVE);
    /** 조회문의 표: FROM 뒤의 우리 표. */
    private static final Pattern FROM = Pattern.compile("\\b(FROM )(ITV_\\w+)");

    private TablePrefixer() {
    }

    public static void main(String[] args) throws IOException {
        String prefix = args.length > 0 ? args[0] : "DEV_";
        File from = new File(args.length > 1 ? args[1] : "db/oracle");
        File to = new File(args.length > 2 ? args[2] : "build/db/oracle-prefixed");
        if (!prefix.matches("[A-Za-z][A-Za-z0-9]{0,9}_")) {
            throw new IllegalArgumentException("접두사는 영문자로 시작하는 영문 · 숫자 10자 이내에 밑줄로 끝나야 합니다(예: DEV_): " + prefix);
        }
        copy(prefix, from, to);
        System.out.println("접두사 " + prefix + " 를 붙인 Oracle 스크립트: " + to.getAbsolutePath());
    }

    private static void copy(String prefix, File from, File to) throws IOException {
        File[] children = from.listFiles();
        if (children == null) {
            return;
        }
        to.mkdirs();
        for (File child : children) {
            if (child.isDirectory()) {
                copy(prefix, child, new File(to, child.getName()));
            } else if (child.getName().endsWith(".sql")) {
                String sql = new String(Files.readAllBytes(child.toPath()), StandardCharsets.UTF_8);
                String head = "-- 표 접두사 " + prefix + " 를 붙인 판(./gradlew generatePrefixedSchema). 원본: db/oracle/"
                        + (from.getName().equals("oracle") ? "" : from.getName() + "/") + child.getName() + "\n";
                Files.write(new File(to, child.getName()).toPath(), (head + apply(sql, prefix)).getBytes(StandardCharsets.UTF_8));
            }
        }
    }

    /** 스크립트(또는 문장 하나)의 이름 앞에 접두사를 붙인다. 접두사가 비었으면 그대로다. */
    public static String apply(String sql, String prefix) {
        if (prefix == null || prefix.isEmpty()) {
            return sql;
        }
        StringBuilder out = new StringBuilder(sql.length() + 4096);
        StringBuilder chunk = new StringBuilder();
        // 주석 줄은 그대로 두고, 그 사이의 문장 묶음만 바꾼다(문장이 여러 줄에 걸친다)
        for (String line : sql.split("\n", -1)) {
            if (line.trim().startsWith("--")) {
                out.append(names(chunk.toString(), prefix));
                chunk.setLength(0);
                out.append(line).append('\n');
            } else {
                chunk.append(line).append('\n');
            }
        }
        out.append(names(chunk.toString(), prefix));
        // 줄마다 붙인 '\n' 가운데 마지막 것은 원래 없던 것이다
        out.setLength(out.length() - 1);
        return out.toString();
    }

    private static String names(String sql, String prefix) {
        if (sql.isEmpty()) {
            return sql;
        }
        StringBuffer indexed = new StringBuffer();
        Matcher m = INDEX.matcher(sql);
        while (m.find()) {
            m.appendReplacement(indexed, Matcher.quoteReplacement(
                    m.group(1) + with(prefix, m.group(2)) + m.group(3) + with(prefix, m.group(4))));
        }
        m.appendTail(indexed);
        StringBuffer named = new StringBuffer();
        m = NAMED.matcher(indexed.toString());
        while (m.find()) {
            m.appendReplacement(named, Matcher.quoteReplacement(m.group(1) + with(prefix, m.group(2))));
        }
        m.appendTail(named);
        return FROM.matcher(named).replaceAll("$1" + Matcher.quoteReplacement(prefix) + "$2");
    }

    private static String with(String prefix, String name) {
        return name.regionMatches(true, 0, prefix, 0, prefix.length()) ? name : prefix + name;
    }
}
