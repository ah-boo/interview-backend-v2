package com.interview.newgrad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.interview.newgrad.applicant.service.NewGradColumns;

/** 채용차수 → 신입 유형 짝(newgrad-columns.yml 의 round-types. 2026-12-21)을 읽는 규칙. */
class NewGradRoundTypesTest {

    @Test
    void roundsAreComparedWithoutSpacesAndCase() {
        Map<String, List<String>> byType = new LinkedHashMap<String, List<String>>();
        byType.put("OPEN", Arrays.asList("1차", "2 차"));
        byType.put("INTERN", Arrays.asList("intern-a"));
        Map<String, String> rounds = NewGradColumns.roundTypes(byType);
        assertThat(rounds.get(NewGradColumns.roundKey("2차"))).as("공백은 떼고 비교한다").isEqualTo("OPEN");
        assertThat(rounds.get(NewGradColumns.roundKey(" 1 차 "))).isEqualTo("OPEN");
        assertThat(rounds.get(NewGradColumns.roundKey("INTERN-A"))).as("대소문자를 가리지 않는다").isEqualTo("INTERN");
        assertThat(rounds.get(NewGradColumns.roundKey("3차"))).as("짝이 없으면 없다(부르는 쪽이 공채로 본다)").isNull();
        assertThat(NewGradColumns.roundTypes(null)).isEmpty();
    }

    /** 채용차수는 숫자로 온다(2026-12-21. 65 · 64 처럼 온다): 같은 숫자끼리만 짝이 맞는다. */
    @Test
    void numericRoundsMatchOnlyTheSameNumber() {
        Map<String, List<String>> byType = new LinkedHashMap<String, List<String>>();
        byType.put("OPEN", Arrays.asList("64", "65"));
        byType.put("INTERN", Arrays.asList("6"));
        Map<String, String> rounds = NewGradColumns.roundTypes(byType);
        assertThat(rounds.get(NewGradColumns.roundKey("65"))).isEqualTo("OPEN");
        assertThat(rounds.get(NewGradColumns.roundKey(" 6 "))).as("공백은 뗀다").isEqualTo("INTERN");
        assertThat(rounds.get(NewGradColumns.roundKey("66"))).as("짝이 없는 숫자").isNull();
        assertThat(rounds.get(NewGradColumns.roundKey("5"))).as("65 의 일부가 맞는 것으로 보지 않는다").isNull();
    }

    @Test
    void badTablesStopTheServer() {
        Map<String, List<String>> career = new LinkedHashMap<String, List<String>>();
        career.put("CAREER", Arrays.asList("1차"));
        assertThatThrownBy(() -> NewGradColumns.roundTypes(career)).as("경력 유형").hasMessageContaining("신입 유형이 아닙니다");

        Map<String, List<String>> twice = new LinkedHashMap<String, List<String>>();
        twice.put("OPEN", Arrays.asList("1차"));
        twice.put("INTERN", Arrays.asList("1 차"));
        assertThatThrownBy(() -> NewGradColumns.roundTypes(twice)).as("두 유형에 같은 차수").hasMessageContaining("함께 있습니다");

        Map<String, List<String>> blank = new LinkedHashMap<String, List<String>>();
        blank.put("OPEN", Arrays.asList(" "));
        assertThatThrownBy(() -> NewGradColumns.roundTypes(blank)).hasMessageContaining("빈 차수");
    }
}
