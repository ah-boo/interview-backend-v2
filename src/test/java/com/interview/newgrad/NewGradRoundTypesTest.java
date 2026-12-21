package com.interview.newgrad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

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

    /** 채용차수는 숫자로 온다(2026-12-21): 앞의 0 은 떼고 비교한다. 숫자가 아닌 값은 그대로 둔다. */
    @Test
    void numericRoundsIgnoreLeadingZeros() {
        Map<String, List<String>> byType = new LinkedHashMap<String, List<String>>();
        byType.put("OPEN", Arrays.asList("1", "2"));
        byType.put("INTERN", Arrays.asList("04"));
        Map<String, String> rounds = NewGradColumns.roundTypes(byType);
        assertThat(rounds.get(NewGradColumns.roundKey("01"))).isEqualTo("OPEN");
        assertThat(rounds.get(NewGradColumns.roundKey(" 4 "))).as("표에 04 로 적어도 4 와 같다").isEqualTo("INTERN");
        assertThat(rounds.get(NewGradColumns.roundKey("0"))).as("0 은 0 으로 남는다").isNull();
        assertThat(NewGradColumns.roundKey("0")).isEqualTo("0");
        assertThat(NewGradColumns.roundKey("10")).isEqualTo("10");
        assertThat(rounds.get(NewGradColumns.roundKey("12"))).as("짝이 없는 숫자").isNull();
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
