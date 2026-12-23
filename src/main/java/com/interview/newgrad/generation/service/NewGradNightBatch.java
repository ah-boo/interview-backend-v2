package com.interview.newgrad.generation.service;

import java.time.LocalDateTime;

import org.springframework.stereotype.Component;

import com.interview.briefing.NightBatchSource;
import com.interview.newgrad.applicant.service.NewGradApplicantService;

import lombok.RequiredArgsConstructor;

/**
 * 저녁 자동 생성에 신입 지원자의 "만들 질문"을 댄다: 마감하지 않은 모든 채용 시즌에서, 아직 만들지 않은 것과 지원자 정보가 바뀌어 다시 만들 것.
 * 신입은 사전 리포트 작업(AI 작업 표)을 거치지 않으므로 만드는 중인 수 · 실패 · 시간대 건수도 여기서 알려 준다({@link NewGradGeneration}).
 */
@Component
@RequiredArgsConstructor
class NewGradNightBatch implements NightBatchSource {

    private final NewGradApplicantService applicantService;
    private final NewGradGeneration generation;

    @Override
    public String nearestPending() {
        return applicantService.nearestPending(false);
    }

    @Override
    public boolean submitNearest() {
        return applicantService.nearestPending(true) != null;
    }

    @Override
    public int pendingCount() {
        return applicantService.pendingCount();
    }

    @Override
    public long activeCount() {
        return generation.activeCount();
    }

    @Override
    public LocalDateTime lastFinishedIfFailed() {
        return generation.lastFinishedIfFailed();
    }

    @Override
    public long[] countsCreatedBetween(LocalDateTime from, LocalDateTime to) {
        return generation.countsCreatedBetween(from, to);
    }

    @Override
    public LocalDateTime lastSucceededCreatedBetween(LocalDateTime from, LocalDateTime to) {
        return generation.lastSucceededCreatedBetween(from, to);
    }
}
