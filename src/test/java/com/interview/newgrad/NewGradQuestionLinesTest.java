package com.interview.newgrad;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;

import org.junit.jupiter.api.Test;

import com.interview.newgrad.generation.service.NewGradQuestions;

/** 여러 줄을 줄바꿈 글 한 칸으로 잇는 규칙(2026-12-15). 칸 길이를 넘는 줄은 통째로 뺀다. */
class NewGradQuestionLinesTest {

    @Test
    void blankLinesAreDroppedAndInnerBreaksBecomeSpaces() {
        assertThat(NewGradQuestions.joinLines(Arrays.asList(" 경험을\n 설명 ", "", null, "팀 성과"), 400)).isEqualTo("경험을 설명\n팀 성과");
    }

    @Test
    void linesThatDoNotFitAreLeftOutAndNothingLeftIsNull() {
        String a = repeat('가', 250);
        String b = repeat('나', 200);
        assertThat(NewGradQuestions.joinLines(Arrays.asList(a, b), 400)).isEqualTo(a);
        assertThat(NewGradQuestions.joinLines(Arrays.asList(" ", ""), 400)).isNull();
        assertThat(NewGradQuestions.joinLines(null, 400)).isNull();
    }

    private static String repeat(char c, int n) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < n; i++) {
            out.append(c);
        }
        return out.toString();
    }
}
