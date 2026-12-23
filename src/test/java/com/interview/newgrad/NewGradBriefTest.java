package com.interview.newgrad;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collections;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.common.json.Json;
import com.interview.newgrad.generation.service.NewGradBrief;

/** 사전 리포트 머리의 최종학력 · 총경력(API 명세 10.2. 2026-12-15). */
class NewGradBriefTest {

    private static ObjectNode row(String... kv) {
        ObjectNode o = Json.object();
        for (int i = 0; i < kv.length; i += 2) {
            o.put(kv[i], kv[i + 1]);
        }
        return o;
    }

    @Test
    void finalEducationIsTheHighestLevel() {
        assertThat(NewGradBrief.finalEducation(Arrays.asList(row("edu_level", "학사", "graduation_status", "졸업"),
                row("edu_level", "석사", "graduation_status", "졸업예정")), "")).isEqualTo("석사 졸업예정");
        assertThat(NewGradBrief.finalEducation(Collections.<ObjectNode>emptyList(), "대학교(4년)")).isEqualTo("대학교(4년)");
    }

    @Test
    void totalCareerAddsPeriodsAndMarksInternOnly() {
        LocalDate today = LocalDate.of(2026, 12, 15);
        assertThat(NewGradBrief.totalCareer(Collections.<ObjectNode>emptyList(), today)).isEqualTo("없음");
        assertThat(NewGradBrief.totalCareer(Arrays.asList(row("is_intern", "Y", "join_year_month", "2025-01", "leave_year_month", "2025-06"),
                row("is_intern", "Y", "join_year_month", "2025-07", "leave_year_month", "2025-08")), today)).isEqualTo("인턴 8개월");
        assertThat(NewGradBrief.totalCareer(Arrays.asList(row("is_intern", "N", "join_year_month", "2025-01", "is_employed", "Y")), today))
                .isEqualTo("2년");
        assertThat(NewGradBrief.totalCareer(Arrays.asList(row("is_intern", "N", "join_year_month", "2024-10", "leave_year_month", "2025-12"),
                row("is_intern", "Y")), today)).isEqualTo("1년 3개월");
        assertThat(NewGradBrief.totalCareer(Arrays.asList(row("is_intern", "Y"), row("is_intern", "Y")), today)).isEqualTo("인턴 2건");
    }
}
