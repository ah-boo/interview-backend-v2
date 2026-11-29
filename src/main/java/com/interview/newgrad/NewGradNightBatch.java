package com.interview.newgrad;

import org.springframework.stereotype.Component;

import com.interview.briefing.NightBatchSource;

import lombok.RequiredArgsConstructor;

/** 저녁 자동 생성에 신입 지원자의 "아직 만들지 않은 질문"을 댄다. */
@Component
@RequiredArgsConstructor
class NewGradNightBatch implements NightBatchSource {

    private final NewGradApplicantService applicantService;

    @Override
    public String nearestPending() {
        return applicantService.nearestMissing(false);
    }

    @Override
    public boolean submitNearest() {
        return applicantService.nearestMissing(true) != null;
    }

    @Override
    public int pendingCount() {
        return applicantService.missingCount();
    }
}
