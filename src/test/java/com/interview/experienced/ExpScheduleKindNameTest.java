package com.interview.experienced;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Collections;

import org.junit.jupiter.api.Test;

import com.interview.agentconfig.dto.AgentConfigDtos;
import com.interview.agentconfig.dto.InterviewType;
import com.interview.agentconfig.dto.Track;
import com.interview.experienced.schedule.service.ExpSchedule;

/** 경력 면접 종류의 이름(2026-12-17 기술면접 · HR면접): 에이전트가 있으면 그 이름, 없으면 경력의 처음 이름, 모르는 코드면 코드. */
class ExpScheduleKindNameTest {

    @Test
    void usesExperiencedNamesWhenNoAgentMatches() {
        assertThat(ExpSchedule.kindName(null, "JOB")).isEqualTo("기술면접");
        assertThat(ExpSchedule.kindName(null, "PERSONALITY")).isEqualTo("HR면접");
        assertThat(ExpSchedule.kindName(null, "EXECUTIVE")).isEqualTo("EXECUTIVE");
        AgentConfigDtos.AgentDto agent = new AgentConfigDtos.AgentDto("AGT2026121700000001", Track.EXPERIENCED, "CAREER", "JOB", "실무 면접",
                2, true, true, Collections.emptyList(), 5, 2, 2, 4, null, false);
        assertThat(ExpSchedule.kindName(agent, "JOB")).isEqualTo("실무 면접");
    }

    @Test
    void newGradKeepsItsNames() {
        assertThat(InterviewType.firstName(Track.NEW_GRAD, "JOB")).isEqualTo("기술면접");
        assertThat(InterviewType.firstName(Track.NEW_GRAD, "PERSONALITY")).isEqualTo("임원면접");
    }
}
