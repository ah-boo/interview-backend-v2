package com.interview.dashboard;

import java.util.ArrayList;
import java.util.List;

import javax.persistence.criteria.CriteriaBuilder;
import javax.persistence.criteria.CriteriaQuery;
import javax.persistence.criteria.Predicate;
import javax.persistence.criteria.Root;
import javax.persistence.criteria.Subquery;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.interview.auth.CurrentUser;
import com.interview.common.Times;
import com.interview.common.web.PageResponse;
import com.interview.evaluation.InterviewerEvaluation;
import com.interview.interview.Interview;
import com.interview.interview.InterviewAssembler;
import com.interview.interview.InterviewAssignee;
import com.interview.interview.InterviewDto;
import com.interview.interview.InterviewRepository;
import com.interview.interview.InterviewService;
import com.interview.interview.InterviewStatus;
import com.interview.interview.LiveProperties;
import com.interview.recruitment.Track;
import com.interview.report.Report;

import lombok.RequiredArgsConstructor;

/**
 * 대시보드 집계. ADMIN 은 전체, 면접관은 자신이 배정된 면접만 본다.
 * 오늘 면접 · 진행 중인 방 · 관리자의 평가 대기는 면접 목록 조회(InterviewService.list)를 그대로 쓴다.
 * 면접위원의 평가 대기와 보고서 대기는 "평가를 제출했는가", "보고서가 있는가"를 DB 에서 걸러야 해서 여기서 조건을 만든다.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class DashboardService {

    private static final int LIMIT = 100;

    private final InterviewService interviewService;
    private final InterviewRepository interviewRepository;
    private final InterviewAssembler assembler;
    private final LiveProperties liveProps;

    public DashboardSummary summary(Long recruitmentId, CurrentUser user) {
        boolean mine = !user.isAdmin();
        DashboardSummary summary = new DashboardSummary();
        summary.setDate(Times.today());

        PageResponse<InterviewDto> today = interviewService.list(mine, Times.today(), null, recruitmentId, 0, LIMIT, user);
        summary.setTodayInterviews(today.getItems());
        summary.setTodayCount(today.getTotal());

        PageResponse<InterviewDto> live = interviewService.list(mine, null, InterviewStatus.IN_PROGRESS, recruitmentId, 0,
                LIMIT, user);
        summary.setLiveRooms(live.getItems());
        summary.setLiveRoomCount(live.getTotal());

        // 2026-11-29 검토: 평가 대기와 보고서 대기는 DB 에서 세고 거른다.
        // 예전에는 EVALUATING · DONE 을 100건씩만 읽어 자바에서 걸렀기 때문에, 100건을 넘으면 건수가 틀리고 최근 면접이 빠졌다.
        if (mine) {
            // 면접위원: 내가 배정된 EVALUATING 면접 가운데 내가 아직 제출하지 않은 것.
            Page<Interview> notSubmitted = interviewRepository.findAll(pendingEvaluationOf(recruitmentId, user),
                    PageRequest.of(0, LIMIT, Sort.by(Sort.Order.asc("scheduledAt"), Sort.Order.asc("id"))));
            summary.setPendingEvaluations(assembler.toDtos(notSubmitted.getContent()));
            summary.setPendingEvaluationCount(notSubmitted.getTotalElements());
        } else {
            PageResponse<InterviewDto> evaluating = interviewService.list(mine, null, InterviewStatus.EVALUATING,
                    recruitmentId, 0, LIMIT, user);
            summary.setPendingEvaluations(evaluating.getItems());
            summary.setPendingEvaluationCount(evaluating.getTotal());
        }

        // 보고서 대기: 방이 끝난 면접(EVALUATING, DONE) 가운데 보고서가 아직 없는 것.
        // 실시간 기능을 쓰지 않는 면접(liveEnabled = false)은 보고서를 만들지 않으므로 대기로 세지 않는다.
        // 건수는 전체, 목록은 API 명세대로 최대 LIMIT 건. 최근 면접이 빠지지 않게 일정이 늦은 것부터 준다.
        List<Track> liveTracks = new ArrayList<Track>();
        for (Track track : Track.values()) {
            if (liveProps.enabledFor(track)) {
                liveTracks.add(track);
            }
        }
        if (!liveTracks.isEmpty()) {
            Page<Interview> pendingReports = interviewRepository.findAll(pendingReportOf(mine, recruitmentId, user, liveTracks),
                    PageRequest.of(0, LIMIT, Sort.by(Sort.Order.desc("scheduledAt"), Sort.Order.desc("id"))));
            summary.setPendingReports(assembler.toDtos(pendingReports.getContent()));
            summary.setPendingReportCount(pendingReports.getTotalElements());
        }
        return summary;
    }

    /** 내가 배정된 EVALUATING 면접 가운데 내가 제출한 평가가 없는 것. */
    private static Specification<Interview> pendingEvaluationOf(final Long recruitmentId, final CurrentUser user) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<Predicate>();
            predicates.add(cb.equal(root.get("status"), InterviewStatus.EVALUATING));
            Subquery<Long> submitted = query.subquery(Long.class);
            Root<InterviewerEvaluation> e = submitted.from(InterviewerEvaluation.class);
            submitted.select(e.<Long>get("id")).where(cb.equal(e.get("interviewId"), root.get("id")),
                    cb.equal(e.get("userId"), user.getId()), cb.isTrue(e.<Boolean>get("submitted")));
            predicates.add(cb.not(cb.exists(submitted)));
            scope(predicates, root, query, cb, true, recruitmentId, user);
            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    /** 방이 끝났고(EVALUATING, DONE) 실시간 기능을 쓰는 구분인데 보고서가 한 건도 없는 면접. */
    private static Specification<Interview> pendingReportOf(final boolean mine, final Long recruitmentId, final CurrentUser user,
            final List<Track> liveTracks) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<Predicate>();
            predicates.add(root.get("status").in(InterviewStatus.EVALUATING, InterviewStatus.DONE));
            predicates.add(root.get("track").in(liveTracks));
            Subquery<Long> report = query.subquery(Long.class);
            Root<Report> r = report.from(Report.class);
            report.select(r.<Long>get("id")).where(cb.equal(r.get("interviewId"), root.get("id")));
            predicates.add(cb.not(cb.exists(report)));
            scope(predicates, root, query, cb, mine, recruitmentId, user);
            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    /** 면접 목록 조회(InterviewService.list)와 같은 범위: 면접위원은 자신이 배정된 면접만, 채용을 주면 그 채용만. */
    private static void scope(List<Predicate> predicates, Root<Interview> root, CriteriaQuery<?> query, CriteriaBuilder cb,
            boolean mine, Long recruitmentId, CurrentUser user) {
        if (mine) {
            Subquery<Long> assigned = query.subquery(Long.class);
            Root<InterviewAssignee> a = assigned.from(InterviewAssignee.class);
            assigned.select(a.<Long>get("interviewId")).where(cb.equal(a.get("userId"), user.getId()));
            predicates.add(root.get("id").in(assigned));
        }
        if (recruitmentId != null) {
            predicates.add(cb.equal(root.get("recruitmentId"), recruitmentId));
        }
    }
}
