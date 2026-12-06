package com.interview.user;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/** 면접위원 권한의 상태 계산: 저장된 만료일과 "오늘"을 바꿔 가며 본다(Spring 없이). */
class GrantStateTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 11, 28);
    private static final int SOON_DAYS = 3;

    @Test
    void stateFollowsDaysLeftUntilExpiry() {
        // 마지막 면접 12.01 → 만료일 12.04: 오늘(11.28)부터 6일 남음
        GrantDto active = GrantDto.of(interviewer(LocalDate.of(2026, 12, 1), null, LocalDate.of(2026, 12, 4)), TODAY, SOON_DAYS);
        assertThat(active.getState()).isEqualTo(GrantState.ACTIVE);
        assertThat(active.getDaysLeft()).isEqualTo(6);

        // 만료일까지 4일 → 사용 중, 3일 → 곧 만료
        assertThat(GrantDto.of(interviewer(TODAY.plusDays(1), null, TODAY.plusDays(4)), TODAY, SOON_DAYS).getState())
                .isEqualTo(GrantState.ACTIVE);
        assertThat(GrantDto.of(interviewer(TODAY, null, TODAY.plusDays(3)), TODAY, SOON_DAYS).getState()).isEqualTo(GrantState.SOON);

        // 만료일 당일까지 쓸 수 있다(남은 날 0, 곧 만료)
        GrantDto lastDay = GrantDto.of(interviewer(TODAY.minusDays(3), null, TODAY), TODAY, SOON_DAYS);
        assertThat(lastDay.getState()).isEqualTo(GrantState.SOON);
        assertThat(lastDay.getDaysLeft()).isEqualTo(0);

        // 만료일 다음 날부터 회수됨
        GrantDto revoked = GrantDto.of(interviewer(TODAY.minusDays(4), null, TODAY.minusDays(1)), TODAY, SOON_DAYS);
        assertThat(revoked.getState()).isEqualTo(GrantState.REVOKED);
        assertThat(revoked.getDaysLeft()).isEqualTo(-1);

        // 같은 저장 값이라도 "오늘"이 지나가면 상태가 바뀐다
        UserAccount u = interviewer(LocalDate.of(2026, 12, 1), null, LocalDate.of(2026, 12, 4));
        assertThat(GrantDto.of(u, LocalDate.of(2026, 11, 30), SOON_DAYS).getState()).isEqualTo(GrantState.ACTIVE);
        assertThat(GrantDto.of(u, LocalDate.of(2026, 12, 1), SOON_DAYS).getState()).isEqualTo(GrantState.SOON);
        assertThat(GrantDto.of(u, LocalDate.of(2026, 12, 4), SOON_DAYS).getState()).isEqualTo(GrantState.SOON);
        assertThat(GrantDto.of(u, LocalDate.of(2026, 12, 5), SOON_DAYS).getState()).isEqualTo(GrantState.REVOKED);
    }

    @Test
    void lastDateIsTheLaterOfBothTracksAndSourcesListThem() throws Exception {
        GrantDto grant = GrantDto.of(interviewer(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 3), LocalDate.of(2026, 12, 6)),
                TODAY, SOON_DAYS);
        JsonNode json = new ObjectMapper().valueToTree(grant);
        assertThat(json.get("newGradLast").asText()).isEqualTo("2026-12-01");
        assertThat(json.get("experiencedLast").asText()).isEqualTo("2026-12-03");
        assertThat(json.get("lastDate").asText()).isEqualTo("2026-12-03");
        assertThat(json.get("expiresOn").asText()).isEqualTo("2026-12-06");
        assertThat(json.get("sources").toString()).isEqualTo("[\"NEW_GRAD_SCHEDULE\",\"EXPERIENCED_SCHEDULE\"]");
        assertThat(json.get("daysLeft").asInt()).isEqualTo(8);
        assertThat(json.get("state").asText()).isEqualTo("ACTIVE");

        JsonNode onlyExperienced = new ObjectMapper()
                .valueToTree(GrantDto.of(interviewer(null, LocalDate.of(2026, 12, 3), LocalDate.of(2026, 12, 6)), TODAY, SOON_DAYS));
        assertThat(onlyExperienced.get("newGradLast").isNull()).isTrue();
        assertThat(onlyExperienced.get("sources").toString()).isEqualTo("[\"EXPERIENCED_SCHEDULE\"]");
    }

    @Test
    void noGrantIsNoneAndAdminHasNoGrant() throws Exception {
        GrantDto none = GrantDto.of(interviewer(null, null, null), TODAY, SOON_DAYS);
        assertThat(none.getState()).isEqualTo(GrantState.NONE);
        assertThat(new ObjectMapper().writeValueAsString(none)).isEqualTo("{\"sources\":[],\"state\":\"NONE\"}");

        UserAccount admin = interviewer(TODAY, null, TODAY.plusDays(3));
        admin.setRole(UserRole.ADMIN);
        assertThat(GrantDto.of(admin, TODAY, SOON_DAYS)).isNull();
    }

    @Test
    void dayTextIsMonthDayAndKoreanWeekday() {
        assertThat(GrantService.dayText(LocalDate.of(2026, 11, 18))).isEqualTo("11.18 (수)");
        assertThat(GrantService.dayText(LocalDate.of(2026, 12, 6))).isEqualTo("12.06 (일)");
    }

    private static UserAccount interviewer(LocalDate newGradLast, LocalDate experiencedLast, LocalDate expiresOn) {
        UserAccount u = new UserAccount();
        u.setRole(UserRole.INTERVIEWER);
        u.setGrantNewGradLast(newGradLast);
        u.setGrantExperiencedLast(experiencedLast);
        u.setGrantExpiresOn(expiresOn);
        return u;
    }
}
