package com.interview.experienced;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.interview.interview.ScheduleSource;

import lombok.RequiredArgsConstructor;

/** 경력: 가져온 일정으로 만든 면접은 일정이 가져온 줄에 있다. */
@Component
@RequiredArgsConstructor
public class ExperiencedScheduleSource implements ScheduleSource {

    private final ExpInterviewLinkRepository linkRepository;

    @Override
    @Transactional(readOnly = true)
    public boolean owns(Long interviewId) {
        return linkRepository.findByInterviewId(interviewId).isPresent();
    }
}
