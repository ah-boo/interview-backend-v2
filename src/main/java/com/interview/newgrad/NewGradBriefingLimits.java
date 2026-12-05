package com.interview.newgrad;

import org.springframework.stereotype.Component;

import com.interview.briefing.BriefingLimits;

import lombok.RequiredArgsConstructor;

/**
 * 신입 지원자 파일로 만든 면접의 질문 수: 만들기를 접수할 때 적어 둔 에이전트의 질문 생성 설정(최대 질문 수, 예상 꼬리 질문 수)을 쓴다.
 * 기록(IV_NG_QSET)이 없는 면접은 맡지 않는다(null → app.briefing.* 을 쓴다).
 */
@Component
@RequiredArgsConstructor
public class NewGradBriefingLimits implements BriefingLimits {

    private final NewGradLegacyQuestionSetRepository setRepository;

    @Override
    public Limits limitsFor(Long interviewId) {
        NewGradLegacyQuestionSet record = setRepository.findByInterviewId(interviewId).orElse(null);
        return record == null ? null : new Limits(record.getTarget(), record.getMaxFollowUps());
    }
}
