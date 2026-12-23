package com.interview.newgrad.generation.service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.newgrad.generation.dto.NewGradReportStateRow;

/**
 * 지원자 탭의 "사전 리포트 생성 상태" 요약(API 명세의 briefSummary. 2026-12-16).
 * 지원자마다의 상태는 목록 줄의 briefState 와 같은 규칙이다: 가장 최근 줄이 만드는 중 · 다시 시도 기다림이면 RUNNING,
 * 아니고 지금 쓰는 줄이 있으면 READY, 아니고 가장 최근 줄이 실패면 FAILED, 그 밖에는 NONE.
 */
public final class NewGradBriefSummary {

    private static final class One {
        boolean current;
        String latestStatus;
        java.time.LocalDateTime latestAt;
        String latestId;
    }

    private final Map<String, One> byApplicant = new HashMap<String, One>();

    public NewGradBriefSummary(List<NewGradReportStateRow> rows) {
        for (NewGradReportStateRow r : rows) {
            // 면접 종류별 리포트의 줄(에이전트가 있다)은 지원자 × 에이전트마다 따로 본다(2026-12-18)
            String key = r.getAgentId() == null ? r.getApplicantNumber() : kindKey(r.getApplicantNumber(), r.getAgentId());
            One of = byApplicant.get(key);
            if (of == null) {
                of = new One();
                byApplicant.put(key, of);
            }
            if ("Y".equals(r.getIsCurrent())) {
                of.current = true;
            }
            int c = of.latestAt == null ? 1 : r.getCreatedAt().compareTo(of.latestAt);
            if (c > 0 || (c == 0 && r.getPreInterviewReportId().compareTo(of.latestId) > 0)) {
                of.latestAt = r.getCreatedAt();
                of.latestId = r.getPreInterviewReportId();
                of.latestStatus = r.getGenerationStatus();
            }
        }
    }

    /** 그 지원자의 상태: RUNNING · READY · FAILED · NONE. */
    public String stateOf(String applicantNumber) {
        One of = byApplicant.get(applicantNumber);
        if (of == null) {
            return "NONE";
        }
        if ("RUNNING".equals(of.latestStatus) || "RETRY".equals(of.latestStatus)) {
            return "RUNNING";
        }
        if (of.current) {
            return "READY";
        }
        return "FAILED".equals(of.latestStatus) ? "FAILED" : "NONE";
    }

    private static String kindKey(String applicantNumber, String agentId) {
        return applicantNumber + "\n" + agentId;
    }

    /** 그 지원자 × 면접 종류(에이전트)의 리포트 상태(면접 종류별 리포트의 줄로 만들었을 때). 규칙은 stateOf 와 같다. */
    public String stateOf(String applicantNumber, String agentId) {
        return stateOf(kindKey(applicantNumber, agentId));
    }

    /** 그 지원자 × 면접 종류(에이전트)의 가장 최근 리포트 줄을 만든 때(없으면 null). */
    java.time.LocalDateTime latestAt(String applicantNumber, String agentId) {
        return latestAt(kindKey(applicantNumber, agentId));
    }

    /** 그 지원자의 가장 최근 사전 리포트 줄을 만든 때(없으면 null). */
    java.time.LocalDateTime latestAt(String applicantNumber) {
        One of = byApplicant.get(applicantNumber);
        return of == null ? null : of.latestAt;
    }

    /** 그 지원자들의 수를 세어 { total, ready, running, failed, none } 을 적는다. */
    public void write(ObjectNode out, List<String> applicantNumbers) {
        int ready = 0;
        int running = 0;
        int failed = 0;
        int none = 0;
        for (String no : applicantNumbers) {
            String st = stateOf(no);
            if ("READY".equals(st)) {
                ready++;
            } else if ("RUNNING".equals(st)) {
                running++;
            } else if ("FAILED".equals(st)) {
                failed++;
            } else {
                none++;
            }
        }
        out.put("total", applicantNumbers.size());
        out.put("ready", ready);
        out.put("running", running);
        out.put("failed", failed);
        out.put("none", none);
    }
}
