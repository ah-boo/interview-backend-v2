package com.interview.newgrad;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.interview.agentconfig.dto.AgentConfigDtos;
import com.interview.agentconfig.dto.Track;
import com.interview.agentconfig.service.QuestionPrepService;
import com.interview.newgrad.generation.service.NewGradGeneration;

/** 신입의 목표 질문 수(사용 중인 질문 유형의 순위 묶음 수 × 설정의 질문 수)와 개수 부족의 기준(70%). */
class NewGradTargetCountTest {

    @Test
    void targetCountsRankGroupsInUse() {
        assertThat(target(10, type(1, true), type(2, true), type(2, true), type(3, true), type(4, true))).isEqualTo(40);
        assertThat(target(10, type(1, true), type(2, false))).as("쓰지 않는 유형뿐인 묶음은 세지 않는다").isEqualTo(10);
        assertThat(target(5)).as("질문 유형이 없으면 설정의 질문 수").isEqualTo(5);
    }

    @Test
    void shortWhenNotOverSeventyPercent() {
        assertThat(QuestionPrepService.isShort(7, 10)).as("딱 70% 도 부족").isTrue();
        assertThat(QuestionPrepService.isShort(8, 10)).isFalse();
        assertThat(QuestionPrepService.isShort(3, 5)).isTrue();
        assertThat(QuestionPrepService.isShort(4, 5)).isFalse();
        assertThat(QuestionPrepService.isShort(35, 50)).isTrue();
        assertThat(QuestionPrepService.isShort(36, 50)).isFalse();
        assertThat(QuestionPrepService.isShort(1, 1)).isFalse();
    }

    private static AgentConfigDtos.QuestionTypeBrief type(int rank, boolean enabled) {
        return new AgentConfigDtos.QuestionTypeBrief("QTP" + rank, "유형", enabled, rank);
    }

    private static int target(int maxQuestions, AgentConfigDtos.QuestionTypeBrief... types) {
        List<AgentConfigDtos.QuestionTypeBrief> list = Arrays.asList(types);
        return NewGradGeneration.targetOf(new AgentConfigDtos.AgentDto("AGT1", Track.NEW_GRAD, "OPEN", "JOB", "기술면접", 1, false, true, list,
                maxQuestions, 2, 2, 0, null, false));
    }
}
