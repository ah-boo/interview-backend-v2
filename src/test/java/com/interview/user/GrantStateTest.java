package com.interview.user;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.interview.user.dto.GrantDto;
import com.interview.user.dto.GrantState;

/** 면접위원 권한의 상태 계산: 쓸 수 있는 권한 줄에서 센 마지막 면접일 · 만료일과 "오늘"을 바꿔 가며 본다(Spring 없이). */
class GrantStateTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 11, 28);
    private static final int SOON_DAYS = 3;

    @Test
    void stateFollowsDaysLeftUntilExpiry() {
        // 마지막 면접 12.01 → 만료일 12.04: 오늘(11.28)부터 6일 남음
        GrantDto active = GrantDto.of(LocalDate.of(2026, 12, 1), null, LocalDate.of(2026, 12, 4), null, TODAY, SOON_DAYS);
        assertThat(active.getState()).isEqualTo(GrantState.ACTIVE);
        assertThat(active.getDaysLeft()).isEqualTo(6);

        // 만료일까지 4일 → 사용 중, 3일 → 곧 만료
        assertThat(GrantDto.of(TODAY.plusDays(1), null, TODAY.plusDays(4), null, TODAY, SOON_DAYS).getState()).isEqualTo(GrantState.ACTIVE);
        assertThat(GrantDto.of(TODAY, null, TODAY.plusDays(3), null, TODAY, SOON_DAYS).getState()).isEqualTo(GrantState.SOON);

        // 만료일 당일까지 쓸 수 있다(남은 날 0, 곧 만료). 그다음 날부터는 줄이 쓸 수 없게 되어 NONE 이다(GrantService · PermissionService)
        GrantDto lastDay = GrantDto.of(TODAY.minusDays(3), null, TODAY, null, TODAY, SOON_DAYS);
        assertThat(lastDay.getState()).isEqualTo(GrantState.SOON);
        assertThat(lastDay.getDaysLeft()).isEqualTo(0);
    }

    @Test
    void lastDateIsTheLaterOfBothTracksAndSourcesListThem() throws Exception {
        GrantDto grant = GrantDto.of(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 3), LocalDate.of(2026, 12, 4), LocalDate.of(2026, 12, 6), TODAY, SOON_DAYS);
        JsonNode json = new ObjectMapper().valueToTree(grant);
        assertThat(json.get("newGradLast").asText()).isEqualTo("2026-12-01");
        assertThat(json.get("experiencedLast").asText()).isEqualTo("2026-12-03");
        assertThat(json.get("lastDate").asText()).isEqualTo("2026-12-03");
        assertThat(json.get("newGradExpiresOn").asText()).isEqualTo("2026-12-04");
        assertThat(json.get("experiencedExpiresOn").asText()).isEqualTo("2026-12-06");
        assertThat(json.get("expiresOn").asText()).as("두 곳 가운데 늦은 만료일").isEqualTo("2026-12-06");
        assertThat(json.get("sources").toString()).isEqualTo("[\"NEW_GRAD_SCHEDULE\",\"EXPERIENCED_SCHEDULE\"]");
        assertThat(json.get("daysLeft").asInt()).isEqualTo(8);
        assertThat(json.get("state").asText()).isEqualTo("ACTIVE");

        JsonNode onlyExperienced = new ObjectMapper().valueToTree(GrantDto.of(null, LocalDate.of(2026, 12, 3), null, LocalDate.of(2026, 12, 6), TODAY, SOON_DAYS));
        assertThat(onlyExperienced.get("newGradLast").isNull()).isTrue();
        assertThat(onlyExperienced.get("newGradExpiresOn").isNull()).isTrue();
        assertThat(onlyExperienced.get("sources").toString()).isEqualTo("[\"EXPERIENCED_SCHEDULE\"]");
    }

    @Test
    void noUsableRowIsNone() throws Exception {
        GrantDto none = GrantDto.of(null, null, null, null, TODAY, SOON_DAYS);
        assertThat(none.getState()).isEqualTo(GrantState.NONE);
        assertThat(new ObjectMapper().writeValueAsString(none)).isEqualTo("{\"sources\":[],\"state\":\"NONE\"}");
        assertThat(new ObjectMapper().writeValueAsString(GrantDto.none())).isEqualTo("{\"sources\":[],\"state\":\"NONE\"}");
    }
}
