package com.interview.newgrad;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.interview.agent.dto.NewGradAgentDtos;
import com.interview.newgrad.generation.service.NewGradGeneration;

/** 신입 질문은 질문 유형마다 설정한 수만큼(2026-12-28): 개수가 모자란 까닭을 적는 규칙. 칸(1000자)을 넘겨도 글을 중간에서 자르지 않는다. */
class NewGradPerTypeCountTest {

    @Test
    void reasonListsEveryShortTypeWithTheAiReason() {
        assertThat(NewGradGeneration.shortReason(11, 15, Arrays.asList(
                shortage("프로젝트 경험 검증형", 3, 5, "지원자 자료에 프로젝트 경험이 한 건뿐입니다."), shortage("협업 경험", 3, 5, " "))))
                .isEqualTo("AI가 질문 15개 가운데 11개만 만들었습니다. [프로젝트 경험 검증형 3/5] 지원자 자료에 프로젝트 경험이 한 건뿐입니다. [협업 경험 3/5]");
        assertThat(NewGradGeneration.shortReason(4, 5, null)).isEqualTo("AI가 질문 5개 가운데 4개만 만들었습니다.");
    }

    @Test
    void reasonsThatDoNotFitAreLeftOutWholeNeverCutInTheMiddle() {
        List<NewGradAgentDtos.Shortage> many = new ArrayList<NewGradAgentDtos.Shortage>();
        StringBuilder longReason = new StringBuilder();
        for (int i = 0; i < 300; i++) {
            longReason.append('가');
        }
        for (int i = 1; i <= 60; i++) {
            many.add(shortage("유형" + i, 0, 5, longReason.toString()));
        }
        String reason = NewGradGeneration.shortReason(0, 300, many);
        assertThat(reason.length()).isLessThanOrEqualTo(1000);
        assertThat(reason).contains("[유형1 0/5] " + longReason).contains("[유형4 0/5] (이유 생략)").endsWith("개 유형.");
        assertThat(reason).doesNotContain("[유형60 ");
    }

    /** 저장할 때의 목표 수는 Agent 가 알려 준 값이다(2026-12-29): 기다리는 사이 설정이 바뀌어도 Agent 가 쓴 기준과 맞는다. 옛 Agent 는 주지 않는다. */
    @Test
    void targetAtSaveFollowsTheAgent() {
        assertThat(NewGradGeneration.targetAtSave(Integer.valueOf(15), 9)).isEqualTo(15);
        assertThat(NewGradGeneration.targetAtSave(Integer.valueOf(6), 9)).isEqualTo(6);
        assertThat(NewGradGeneration.targetAtSave(null, 9)).isEqualTo(9);
        assertThat(NewGradGeneration.targetAtSave(Integer.valueOf(0), 9)).isEqualTo(9);
        assertThat(NewGradGeneration.targetAtSave(Integer.valueOf(5000), 9)).isEqualTo(999);
    }

    private static NewGradAgentDtos.Shortage shortage(String name, int made, int target, String reason) {
        NewGradAgentDtos.Shortage s = new NewGradAgentDtos.Shortage();
        s.setQuestionTypeName(name);
        s.setMade(Integer.valueOf(made));
        s.setTarget(Integer.valueOf(target));
        s.setReason(reason);
        return s;
    }
}
