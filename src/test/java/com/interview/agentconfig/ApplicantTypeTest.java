package com.interview.agentconfig;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import com.interview.agentconfig.dto.ApplicantType;
import com.interview.agentconfig.dto.Track;

/** 면접자 유형(API 명세의 ApplicantType)의 이름 읽기. */
class ApplicantTypeTest {

    @Test
    void parsesKoreanLabelsAndEnumNames() {
        assertThat(ApplicantType.parse("장학생")).isEqualTo(ApplicantType.SCHOLARSHIP);
        assertThat(ApplicantType.parse("공채")).isEqualTo(ApplicantType.OPEN);
        assertThat(ApplicantType.parse("인턴")).isEqualTo(ApplicantType.INTERN);
        assertThat(ApplicantType.parse("기업경력")).isEqualTo(ApplicantType.CAREER);
        assertThat(ApplicantType.parse("신입박사")).isEqualTo(ApplicantType.PHD);
        assertThat(ApplicantType.parse("기업경력 + 석사")).isEqualTo(ApplicantType.CAREER_MASTER);
        assertThat(ApplicantType.parse("career_master")).isEqualTo(ApplicantType.CAREER_MASTER);
        assertThat(ApplicantType.parse("모르는값")).isNull();
        assertThat(ApplicantType.parse("  ")).isNull();
        assertThat(ApplicantType.parse(null)).isNull();
    }

    /** 유형이 구분을 정한다. 저장된 값은 enum 이름 그대로만 읽는다. */
    @Test
    void typeKnowsItsTrack() {
        assertThat(ApplicantType.of("OPEN").getTrack()).isEqualTo(Track.NEW_GRAD);
        assertThat(ApplicantType.of("CAREER_PHD").getTrack()).isEqualTo(Track.EXPERIENCED);
        assertThat(ApplicantType.of("open")).isNull();
        assertThat(ApplicantType.values()).hasSize(7);
    }
}
