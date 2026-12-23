package com.interview.agentconfig.service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 지원자 한 명의 기간으로 시스템 계산 값을 낸다(대상 조건의 「시스템 계산.…」. API 명세 4.1. 2026-12-16).
 * 달 단위로 센다. 날짜가 빠져 알 수 없으면 null 을 준다: 틀린 개월 수를 주면 AI 가 그대로 믿는다.
 * 군 복무 기간은 공백을 세는 데만 쓴다. 병역 값은 AI 로 가지 않는다(2026-12-15 사용자 결정).
 */
public final class ApplicantMonths {

    private static final Pattern YEAR_MONTH = Pattern.compile("(\\d{4})\\D{0,3}(\\d{1,2})");

    private final int base;
    private final List<int[]> ranges = new ArrayList<int[]>();
    /** 시작을 모르고 끝만 아는 학업. 가장 이른 기간일 때만 쓸 수 있다. */
    private final List<Integer> endsOnly = new ArrayList<Integer>();
    private boolean unknown;
    private boolean studying;
    private Integer lastGraduation;

    /** today: 세는 기준일(질문을 만드는 날). */
    public ApplicantMonths(LocalDate today) {
        this.base = today.getYear() * 12 + today.getMonthValue() - 1;
    }

    /** 학력 한 줄. status 는 졸업여부(졸업 · 졸업예정 · 재학 · 휴학 · 수료 · 중퇴). */
    public ApplicantMonths education(String from, String to, String status) {
        String st = status == null ? "" : status.replace(" ", "");
        Integer f = month(from);
        Integer t = month(to);
        boolean attending = st.contains("재학") || st.contains("휴학") || st.contains("예정");
        boolean left = st.contains("중퇴") || st.contains("수료");
        if (t == null ? attending : t.intValue() > base) {
            studying = true;
        } else if (t != null && !left && !st.contains("재학") && !st.contains("휴학")) {
            lastGraduation = lastGraduation == null ? t : Integer.valueOf(Math.max(lastGraduation.intValue(), t.intValue()));
        }
        if (f != null && (t != null || attending)) {
            add(f.intValue(), t == null ? base : t.intValue());
        } else if (f == null && t != null) {
            endsOnly.add(t);
        } else {
            unknown = true;
        }
        return this;
    }

    /** 근무 한 줄. 재직 중이거나 퇴사일이 없으면 이번 달까지로 본다(총 경력과 같다). */
    public ApplicantMonths work(String from, String to, boolean employed) {
        Integer f = month(from);
        if (f == null) {
            unknown = true;
            return this;
        }
        Integer t = employed ? null : month(to);
        add(f.intValue(), t == null ? base : t.intValue());
        return this;
    }

    /** 연구 한 줄. 시작일이 없으면 세지 않는다. */
    public ApplicantMonths research(String from, String to) {
        return month(from) == null ? this : work(from, to, false);
    }

    /** 군 복무. 다녀왔는데(미필 · 면제 · 비대상이 아닌데) 기간을 모르면 공백을 알 수 없다. */
    public ApplicantMonths military(String status, String from, String to) {
        String st = status == null ? "" : status.replace(" ", "");
        Integer f = month(from);
        Integer t = month(to);
        boolean served = !st.isEmpty() && !st.contains("미필") && !st.contains("면제") && !st.contains("비대상") && !st.contains("해당없음");
        if (f != null) {
            add(f.intValue(), t == null ? base : t.intValue());
        } else if (served || t != null) {
            unknown = true;
        }
        return this;
    }

    /** 기간 글 하나로 적힌 군 복무(예 "2010-03 ~ 2011-12"). */
    public ApplicantMonths military(String status, String period) {
        Matcher m = YEAR_MONTH.matcher(period == null ? "" : period);
        String from = m.find() ? m.group() : "";
        String to = m.find() ? m.group() : "";
        return military(status, from, to);
    }

    /** 기간과 기간 사이의 가장 긴 빈 달 수. 마지막 기간 뒤는 세지 않는다. 알 수 없거나 기간이 하나도 없으면 null. */
    public Integer maxGap() {
        List<int[]> all = new ArrayList<int[]>(ranges);
        for (Integer end : endsOnly) {
            all.add(new int[] { end.intValue(), end.intValue() });
        }
        if (unknown || all.isEmpty()) {
            return null;
        }
        Collections.sort(all, Comparator.comparingInt((int[] r) -> r[0]));
        for (Integer end : endsOnly) {
            if (all.get(0)[0] < end.intValue()) {
                return null;
            }
        }
        int gap = 0;
        int until = all.get(0)[1];
        for (int[] r : all) {
            gap = Math.max(gap, r[0] - until - 1);
            until = Math.max(until, r[1]);
        }
        return Integer.valueOf(gap);
    }

    /** 가장 늦은 졸업부터 이번 달까지의 달 수. 다니는 중 · 졸업예정이면 0, 졸업을 알 수 없으면 null. */
    public Integer sinceGraduation() {
        if (studying) {
            return Integer.valueOf(0);
        }
        return lastGraduation == null ? null : Integer.valueOf(base - lastGraduation.intValue());
    }

    private void add(int from, int to) {
        ranges.add(new int[] { from, Math.max(from, to) });
    }

    /** "2024-03-01" · "2024-03" · "202403" 을 달 수(연 * 12 + 월 - 1)로. 알 수 없으면 null. */
    private static Integer month(String date) {
        Matcher m = YEAR_MONTH.matcher(date == null ? "" : date);
        if (!m.find()) {
            return null;
        }
        int month = Integer.parseInt(m.group(2));
        return month < 1 || month > 12 ? null : Integer.valueOf(Integer.parseInt(m.group(1)) * 12 + month - 1);
    }
}
