package com.interview.common;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** 글자 ID 의 모양(`docs/db-v2/20261204/sequences.md` 2절): 머리글자 3 + 날짜 8 + 번호 8 = 19자. */
class DatedIdGeneratorTest {

    @Test
    void idIsPrefixDayAndEightDigits() {
        assertThat(DatedIdGenerator.format("PSN", "20261204", 1)).isEqualTo("PSN2026120400000001");
        assertThat(DatedIdGenerator.format("AGT", "20261205", 12345678)).isEqualTo("AGT2026120512345678");
        assertThat(DatedIdGenerator.format("PSN", "20261204", 99999999)).isEqualTo("PSN2026120499999999").hasSize(19);
    }

    /** 운영 DB 의 시퀀스는 99,999,999 다음 1로 돈다. 돌지 않는 시퀀스(로컬 H2)에서도 번호가 8자리를 넘지 않는다. */
    @Test
    void numberNeverExceedsEightDigits() {
        assertThat(DatedIdGenerator.format("PSN", "20261204", 100000000L)).isEqualTo("PSN2026120400000001");
        assertThat(DatedIdGenerator.format("PSN", "20261204", 100000001L)).isEqualTo("PSN2026120400000002");
        assertThat(DatedIdGenerator.format("PSN", "20261204", 199999998L)).isEqualTo("PSN2026120499999999");
    }
}
