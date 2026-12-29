package com.interview.newgrad.generation.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import com.interview.briefing.GenRequest;
import com.interview.briefing.GenRequestHandler;
import com.interview.common.Times;
import com.interview.newgrad.applicant.service.NewGradApplicantService;

import lombok.RequiredArgsConstructor;

/**
 * 신입 사전 리포트 · 질문 만들기의 요청 줄(표 ITV_GEN_REQ)을 돌린다(2026-12-29. 차례는 briefing.GenRequestDispatcher 가 정한다.
 * 앞에는 서버 메모리의 줄에 온 순서대로 섰다). 다시 시도할 때가 된 줄과 멈춘 줄은 주기적으로 본다(`app.new-grad.generation.poll-millis`).
 */
@Component
@RequiredArgsConstructor
public class NewGradGenerationRunner implements GenRequestHandler {

    private static final Logger log = LoggerFactory.getLogger(NewGradGenerationRunner.class);

    private final NewGradGeneration generation;
    private final NewGradApplicantService applicantService;
    private final NewGradBriefFill briefFill;

    @Override
    public String track() {
        return GenRequest.NEW_GRAD;
    }

    @Override
    public boolean canRun(GenRequest request) {
        return GenRequest.APPLICANT.equals(request.getRequestType()) || generation.canRun(request.getRequestType(), request.getTargetId());
    }

    @Override
    public Outcome run(GenRequest request) {
        String type = request.getRequestType();
        String id = request.getTargetId();
        if (GenRequest.APPLICANT.equals(type)) {
            return expand(request) > 0 ? Outcome.done() : Outcome.skipped();
        }
        if (GenRequest.REPORT.equals(type)) {
            generation.executeReport(id);
        } else if (GenRequest.KIND.equals(type)) {
            generation.executeKind(id);
        } else if (GenRequest.SELECTED.equals(type)) {
            generation.executeSelected(id);
        } else {
            generation.executeSet(id);
        }
        return generation.outcomeOf(type, id);
    }

    /** 지원자 줄을 펼친다: 들어온 길마다 그 지원자에게 지금 만들 것을 다시 보고 접수한다(조각 줄이 선다). 접수한 수. */
    private int expand(GenRequest request) {
        String cause = request.getCause();
        String season = request.getRecruitmentId();
        String no = request.getApplicantNumber();
        if (GenRequest.CAUSE_NIGHT.equals(cause)) {
            return applicantService.submitNightOf(season, no);
        }
        if (GenRequest.CAUSE_RESERVED.equals(cause)) {
            return applicantService.submitRegenOf(season, no, request.getInterviewKindCode(), request.getCreatedBy(), request.getCreatedAt());
        }
        if (GenRequest.CAUSE_FILL.equals(cause)) {
            return briefFill.submitOf(season, no, request.getInterviewKindCode(), request.getCreatedBy(), request.getCreatedAt());
        }
        return 0;
    }

    @Override
    public GenRequest prefer(java.util.List<GenRequest> due) {
        return applicantService.nearest(due);
    }

    /** 도는 때는 scheduler.Schedules 에 적혀 있다. */
    public void poll() {
        try {
            generation.sweep(Times.now());
        } catch (RuntimeException e) {
            log.warn("신입 질문 만들기의 다시 시도 확인에 실패했습니다. 다음 차례에 다시 봅니다.", e);
        }
    }
}
