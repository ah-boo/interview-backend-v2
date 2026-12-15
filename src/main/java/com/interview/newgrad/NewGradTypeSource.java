package com.interview.newgrad;

import org.springframework.stereotype.Component;

import com.interview.agentconfig.ApplicantType;
import com.interview.agentconfig.Track;

/** 새 채용 시즌에 고를 수 있는 신입 유형을 확인한다({@link ApplicantType} 가운데 구분이 신입인 것). */
@Component
class NewGradTypeSource {

    /** 새 채용 시즌에 고를 수 있는 신입 유형인가. */
    boolean selectable(String code) {
        ApplicantType t = ApplicantType.of(code);
        return t != null && t.getTrack() == Track.NEW_GRAD;
    }
}
