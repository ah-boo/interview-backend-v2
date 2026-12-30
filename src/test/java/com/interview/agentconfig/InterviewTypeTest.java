package com.interview.agentconfig;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import com.interview.agentconfig.dto.InterviewType;
import com.interview.agentconfig.dto.Track;
import com.interview.experienced.generation.service.ExpQuestions;

/** 면접 종류 코드는 구분마다 다르다(2026-12-24 사용자 결정): 신입 JOB · PERSONALITY, 경력 TECH · HR. Agent 로는 JOB · PERSONALITY 만 간다. */
class InterviewTypeTest {

    @Test
    void experiencedCodesAreTechAndHrAndMapToTheAgentTypes() {
        assertThat(InterviewType.JOB.code(Track.EXPERIENCED)).isEqualTo("TECH");
        assertThat(InterviewType.PERSONALITY.code(Track.EXPERIENCED)).isEqualTo("HR");
        assertThat(InterviewType.JOB.code(Track.NEW_GRAD)).isEqualTo("JOB");
        assertThat(InterviewType.PERSONALITY.code(Track.NEW_GRAD)).isEqualTo("PERSONALITY");

        assertThat(InterviewType.of("TECH")).isEqualTo(InterviewType.JOB);
        assertThat(InterviewType.of("HR")).isEqualTo(InterviewType.PERSONALITY);
        assertThat(InterviewType.of("JOB")).isEqualTo(InterviewType.JOB);
        assertThat(InterviewType.of("ETC")).isNull();
        assertThat(InterviewType.of(null)).isNull();

        assertThat(InterviewType.rank("TECH")).isLessThan(InterviewType.rank("HR"));
        assertThat(InterviewType.rank("HR")).isLessThan(InterviewType.rank("ETC"));
        assertThat(InterviewType.firstName(Track.EXPERIENCED, "HR")).isEqualTo("HR면접");
        assertThat(InterviewType.firstName(Track.EXPERIENCED, "TECH")).isEqualTo("기술면접");
    }

    @Test
    void experiencedGenerationDoesNotTakeTheNewGradCodes() {
        assertThat(ExpQuestions.interviewType("TECH")).isEqualTo(InterviewType.JOB);
        assertThat(ExpQuestions.interviewType("HR")).isEqualTo(InterviewType.PERSONALITY);
        assertThat(ExpQuestions.interviewType("JOB")).as("옛 코드는 경력의 면접 종류가 아니다").isNull();
        assertThat(ExpQuestions.interviewType("PERSONALITY")).isNull();
    }
}
