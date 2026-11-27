package com.interview.agentconfig;

import org.springframework.stereotype.Component;

import com.interview.common.ApiException;
import com.interview.recruitment.Track;

import lombok.RequiredArgsConstructor;

/** 면접 종류(에이전트)와 그 유형을 찾는다. 이 패키지의 서비스들이 함께 쓴다. */
@Component
@RequiredArgsConstructor
class InterviewKinds {

    private final InterviewKindRepository kindRepository;
    private final RecruitTypeRepository recruitTypeRepository;

    InterviewKind get(Long id) {
        return kindRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound("AGENT_NOT_FOUND", "에이전트를 찾을 수 없습니다."));
    }

    /** 구분 · 유형 코드 · 면접 종류 코드로 면접 종류를 찾는다. 하나라도 없거나 맞는 것이 없으면 null. */
    InterviewKind find(Track track, String typeCode, String kindCode) {
        if (track == null || typeCode == null || kindCode == null) {
            return null;
        }
        RecruitType type = recruitTypeRepository.findByTrackAndCode(track, typeCode).orElse(null);
        return type == null ? null : kindRepository.findByRecruitTypeIdAndCode(type.getId(), kindCode).orElse(null);
    }

    RecruitType typeOf(InterviewKind kind) {
        return recruitTypeRepository.findById(kind.getRecruitTypeId())
                .orElseThrow(() -> new IllegalStateException("면접 종류 " + kind.getId() + " 의 유형이 없습니다."));
    }
}
