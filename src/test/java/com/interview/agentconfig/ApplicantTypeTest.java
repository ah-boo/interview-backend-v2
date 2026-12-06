package com.interview.agentconfig;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** 면접자 유형(API 명세의 ApplicantType)의 이름 읽기. */
class ApplicantTypeTest {

    @Test
    void parsesKoreanLabelsAndEnumNames() {
        assertThat(ApplicantType.parse("장학생")).isEqualTo(ApplicantType.SCHOLARSHIP);
        assertThat(ApplicantType.parse("공채")).isEqualTo(ApplicantType.OPEN);
        assertThat(ApplicantType.parse("인턴 전환")).isEqualTo(ApplicantType.INTERN);
        assertThat(ApplicantType.parse("인턴전환")).isEqualTo(ApplicantType.INTERN);
        assertThat(ApplicantType.parse("일반 경력")).isEqualTo(ApplicantType.CAREER);
        assertThat(ApplicantType.parse("박사")).isEqualTo(ApplicantType.PHD);
        assertThat(ApplicantType.parse("경력 석사")).isEqualTo(ApplicantType.CAREER_MASTER);
        assertThat(ApplicantType.parse("career_master")).isEqualTo(ApplicantType.CAREER_MASTER);
        assertThat(ApplicantType.parse("모르는값")).isNull();
        assertThat(ApplicantType.parse("  ")).isNull();
        assertThat(ApplicantType.parse(null)).isNull();
    }
}
