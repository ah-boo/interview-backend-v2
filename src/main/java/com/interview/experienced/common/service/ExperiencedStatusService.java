package com.interview.experienced.common.service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.interview.experienced.report.entity.ExpInterviewReport;
import com.interview.experienced.report.repository.ExpInterviewReportRepository;
import com.interview.experienced.room.entity.ExpInterviewSession;
import com.interview.experienced.room.repository.ExpInterviewSessionRepository;

/** 시스템 상태 화면(systemstatus)이 읽는 경력 면접의 집계: 면접 방을 시작한 때, AI 리포트 작업의 대기 · 걸린 시간. 읽기 전용. */
@Service
@Transactional(readOnly = true)
public class ExperiencedStatusService {

    private final ExpInterviewSessionRepository sessionRepository;
    private final ExpInterviewReportRepository reportRepository;

    public ExperiencedStatusService(ExpInterviewSessionRepository sessionRepository, ExpInterviewReportRepository reportRepository) {
        this.sessionRepository = sessionRepository;
        this.reportRepository = reportRepository;
    }

    /** from 이상 to 미만에 시작한 면접 방의 시작 시각. */
    public List<LocalDateTime> roomStartsBetween(LocalDateTime from, LocalDateTime to) {
        List<LocalDateTime> out = new ArrayList<LocalDateTime>();
        for (ExpInterviewSession s : sessionRepository.findByStartedAtGreaterThanEqualAndStartedAtLessThanAndDeletedFalse(from, to)) {
            out.add(s.getStartedAt());
        }
        return out;
    }

    /** AI 리포트 작업: { 기다림(PENDING · RETRY), 하는 중(RUNNING) }. */
    public long[] reportQueue() {
        return new long[] { reportRepository.countByReportStatusInAndDeletedFalse(Arrays.asList(ExpInterviewReport.PENDING, ExpInterviewReport.RETRY)),
                reportRepository.countByReportStatusInAndDeletedFalse(Arrays.asList(ExpInterviewReport.RUNNING)) };
    }

    /** 최근에 다 만든 AI 리포트(최근 것 먼저, 50건까지)가 줄이 생긴 때(면접을 끝낸 때)부터 다 만들 때까지 걸린 시간. */
    public List<Duration> recentReportDurations() {
        List<Duration> out = new ArrayList<Duration>();
        for (ExpInterviewReport r : reportRepository
                .findTop50ByReportStatusAndGeneratedAtIsNotNullAndDeletedFalseOrderByGeneratedAtDesc(ExpInterviewReport.SUCCEEDED)) {
            if (r.getCreatedAt() != null) {
                Duration d = Duration.between(r.getCreatedAt(), r.getGeneratedAt());
                out.add(d.isNegative() ? Duration.ZERO : d);
            }
        }
        return out;
    }
}
