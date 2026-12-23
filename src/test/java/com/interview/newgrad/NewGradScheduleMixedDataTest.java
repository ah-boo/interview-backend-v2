package com.interview.newgrad;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.fasterxml.jackson.databind.JsonNode;
import com.interview.newgrad.schedule.service.NewGradScheduleService;
import com.interview.support.ListParity;

/**
 * 관리자 > 신입 > 면접 일정(지원자는 일정 화면이 쓰는 칸만 조회 매퍼로 읽는다)을 섞은 데이터에서 돌려 본다.
 * 시즌 둘 × 면접 종류(없음 · 인성 · 직무 · 전체)를 본다. 섞는 것은 {@link NewGradMixedDataSupport}.
 * 옮길 때(2026-12-06)는 지원자 정보를 통째로 읽어 만든 옛 응답과 한 글자도 다르지 않음을 여기서 견주었다. 옛 구현은 지웠다.
 */
class NewGradScheduleMixedDataTest extends NewGradMixedDataSupport {

    @Autowired
    private NewGradScheduleService scheduleService;

    @Test
    void showsScheduleForEverySeasonAndKindOnMixedData() throws Exception {
        prepareMixedSchedule();
        String defaultSeason = rowSeasons.defaultSeason().getId();
        int groups = 0;
        int unassigned = 0;
        int unknown = 0;
        int locked = 0;
        for (String seasonId : new String[] { null, defaultSeason, season }) {
            for (String type : new String[] { null, "", "PERSONALITY", "JOB", "ALL", " ALL " }) {
                JsonNode now = scheduleService.schedule(seasonId, type);
                groups += now.get("items").size();
                unassigned += now.get("unassigned").size();
                unknown += now.get("summary").get("unknownApplicants").asInt();
                locked += now.get("summary").get("lockedGroups").asInt();
            }
        }
        // 조 · 조가 없는 지원자 · 지원자 표에 없는 접수번호 · 지난 조가 실제로 들어 있다
        assertThat(groups).isGreaterThan(100);
        assertThat(unassigned).isGreaterThan(0);
        assertThat(unknown).isGreaterThan(0);
        assertThat(locked).isGreaterThan(0);

        // 화면 경로도 같은 것을 준다
        String admin = login("E1001");
        ListParity.assertSame("화면 경로(기본 시즌)", scheduleService.schedule(null, "ALL"),
                apiGet(admin, ADMIN_BASE + "/schedule?interviewType=ALL").expect(200).json);
        ListParity.assertSame("화면 경로(둘째 시즌)", scheduleService.schedule(season, "JOB"),
                apiGet(admin, ADMIN_BASE + "/seasons/" + season + "/schedule?interviewType=JOB").expect(200).json);
    }
}
