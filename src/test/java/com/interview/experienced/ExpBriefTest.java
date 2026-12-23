package com.interview.experienced;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collections;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.common.json.Json;
import com.interview.experienced.generation.service.ExpBrief;

/** 경력 사전 리포트 머리의 최종학력 · 총경력(API 명세 11.2. 2026-12-15). */
class ExpBriefTest {

    private static ObjectNode row(String... kv) {
        ObjectNode o = Json.object();
        for (int i = 0; i < kv.length; i += 2) {
            o.put(kv[i], kv[i + 1]);
        }
        return o;
    }

    @Test
    void finalEducationIsTheHighestDegree() {
        assertThat(ExpBrief.finalEducation(Arrays.asList(row("edu_level", "학사", "graduation_status", "졸업"),
                row("edu_level", "석사", "graduation_status", "졸업")))).isEqualTo("석사 졸업");
        assertThat(ExpBrief.finalEducation(Arrays.asList(row("edu_level", "석사", "graduation_status", "졸업"),
                row("edu_level", "석박사", "is_integrated_phd", "Y", "graduation_status", "수료")))).isEqualTo("박사 수료");
        assertThat(ExpBrief.finalEducation(Collections.<ObjectNode>emptyList())).isEmpty();
    }

    @Test
    void totalCareerAddsWorkPeriods() {
        LocalDate today = LocalDate.of(2026, 12, 15);
        assertThat(ExpBrief.totalCareer(Collections.<ObjectNode>emptyList(), today)).isEqualTo("없음");
        assertThat(ExpBrief.totalCareer(Arrays.asList(row("join_date", "2020-03-01", "leave_date", "2023-02-28"),
                row("join_date", "2023-04-01", "is_employed", "Y")), today)).isEqualTo("6년 9개월");
        assertThat(ExpBrief.totalCareer(Arrays.asList(row("join_date", "2026-07-01", "leave_date", "2026-09-30")), today)).isEqualTo("3개월");
        assertThat(ExpBrief.totalCareer(Arrays.asList(row("company_name", "가상회사"), row("company_name", "가상회사2")), today)).isEqualTo("2건");
    }
}
