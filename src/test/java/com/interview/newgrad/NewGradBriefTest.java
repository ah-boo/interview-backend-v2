package com.interview.newgrad;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collections;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.common.json.Json;
import com.interview.newgrad.generation.service.NewGradBrief;

/** 사전 리포트 머리의 지원 학력 · 총경력(API 명세 10.2. 2026-12-31). */
class NewGradBriefTest {

    private static ObjectNode row(String... kv) {
        ObjectNode o = Json.object();
        for (int i = 0; i < kv.length; i += 2) {
            o.put(kv[i], kv[i + 1]);
        }
        return o;
    }

    @Test
    void applyEducationComesFromTheBasicRow() {
        assertThat(NewGradBrief.applyEducation(row("final_education", "석사", "apply_education", "학사", "graduation_status", "졸업"))).isEqualTo("학사 졸업");
        assertThat(NewGradBrief.applyEducation(row("apply_education", "학사"))).isEqualTo("학사");
        assertThat(NewGradBrief.applyEducation(row("final_education", "석사", "graduation_status", "졸업"))).isEmpty();
    }

    @Test
    void totalCareerCountsEachMonthOnceAndShowsInternPart() {
        LocalDate today = LocalDate.of(2026, 12, 15);
        assertThat(NewGradBrief.totalCareer(Collections.<ObjectNode>emptyList(), today)).isEqualTo("경력없음");
        assertThat(NewGradBrief.totalCareer(Arrays.asList(row("is_intern", "Y", "join_year_month", "2025-01", "leave_year_month", "2025-06"),
                row("is_intern", "Y", "join_year_month", "2025-07", "leave_year_month", "2025-08")), today)).isEqualTo("8개월 (인턴 8개월)");
        assertThat(NewGradBrief.totalCareer(Arrays.asList(row("is_intern", "N", "join_year_month", "2025-01", "is_employed", "Y")), today))
                .isEqualTo("2년");
        assertThat(NewGradBrief.totalCareer(Arrays.asList(row("is_intern", "N", "join_year_month", "2024-10", "leave_year_month", "2025-12"),
                row("is_intern", "Y")), today)).isEqualTo("1년 3개월 (인턴 1건)");
        assertThat(NewGradBrief.totalCareer(Arrays.asList(row("is_intern", "Y"), row("is_intern", "Y")), today)).isEqualTo("2건 (인턴 2건)");
        // 인턴과 일반 경력
        assertThat(NewGradBrief.totalCareer(Arrays.asList(row("is_intern", "N", "join_year_month", "2024-01", "leave_year_month", "2025-02"),
                row("is_intern", "Y", "join_year_month", "2023-01", "leave_year_month", "2023-06")), today)).isEqualTo("1년 8개월 (인턴 6개월)");
        // 겹친 달은 한 번만
        assertThat(NewGradBrief.totalCareer(Arrays.asList(row("is_intern", "N", "join_year_month", "2024-01", "leave_year_month", "2024-06"),
                row("is_intern", "N", "join_year_month", "2024-04", "leave_year_month", "2024-09")), today)).isEqualTo("9개월");
        // 재직여부도 퇴직년월도 비었으면 세지 않는다
        assertThat(NewGradBrief.totalCareer(Arrays.asList(row("is_intern", "Y", "join_year_month", "2019-07")), today)).isEqualTo("1건 (인턴 1건)");
        // 퇴직년월이 미래면 이번 달까지만, 아직 시작하지 않았으면 세지 않는다
        assertThat(NewGradBrief.totalCareer(Arrays.asList(row("is_intern", "N", "join_year_month", "2026-11", "leave_year_month", "9999-12"),
                row("is_intern", "N", "join_year_month", "2027-01", "leave_year_month", "2027-02")), today)).isEqualTo("2개월");
        // 퇴사했는데 퇴직년월이 없으면 세지 않는다
        assertThat(NewGradBrief.totalCareer(Arrays.asList(row("is_intern", "N", "join_year_month", "2020-01", "is_employed", "N"),
                row("is_intern", "N", "join_year_month", "2024-01", "leave_year_month", "2024-03")), today)).isEqualTo("3개월");
    }
}
