package com.interview.newgrad;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.interview.interview.ScheduleSource;

import lombok.RequiredArgsConstructor;

/** 신입: 지원자 파일로 만든 면접은 면접일이 면접 일정 파일(평가위원조)에 있다. */
@Component
@RequiredArgsConstructor
public class NewGradScheduleSource implements ScheduleSource {

    private final NewGradLegacyQuestionSetRepository setRepository;

    @Override
    @Transactional(readOnly = true)
    public boolean owns(Long interviewId) {
        return setRepository.findByInterviewId(interviewId).isPresent();
    }
}
