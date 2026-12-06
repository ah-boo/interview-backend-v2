package com.interview.newgrad;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.fasterxml.jackson.databind.JsonNode;
import com.interview.support.ListParity;

/**
 * 견주기(계획 7단계): 관리자 > 신입 > 면접 일정을 "지원자는 일정 화면이 쓰는 칸만 조회 매퍼로" 읽어 만든 응답이
 * 지원자 정보를 통째로 읽어 만든 옛 응답(NewGradScheduleService.scheduleBySnapshot)과 한 글자도 다르지 않다.
 * 시즌 둘 × 면접 종류(없음 · 인성 · 직무 · 전체)를 본다. 섞는 것은 {@link NewGradParitySupport}.
 */
class NewGradScheduleParityTest extends NewGradParitySupport {

    @Autowired
    private NewGradScheduleService scheduleService;

    @Test
    void narrowApplicantScheduleEqualsSnapshotScheduleForEverySeasonAndKind() throws Exception {
        prepareMixedSchedule();
        String defaultSeason = rowSeasons.defaultSeason().getId();
        int groups = 0;
        int unassigned = 0;
        int unknown = 0;
        int locked = 0;
        for (String seasonId : new String[] { null, defaultSeason, season }) {
            for (String type : new String[] { null, "", "PERSONALITY", "JOB", "ALL", " ALL " }) {
                JsonNode old = scheduleService.scheduleBySnapshot(seasonId, type);
                JsonNode now = scheduleService.schedule(seasonId, type);
                ListParity.assertSame("신입 면접 일정 season=[" + seasonId + "] interviewType=[" + type + "]", old, now);
                groups += old.get("items").size();
                unassigned += old.get("unassigned").size();
                unknown += old.get("summary").get("unknownApplicants").asInt();
                locked += old.get("summary").get("lockedGroups").asInt();
            }
        }
        // 조 · 조가 없는 지원자 · 지원자 표에 없는 접수번호 · 지난 조가 실제로 들어 있다(빈 것끼리 같다고 통과하지 않게)
        assertThat(groups).isGreaterThan(100);
        assertThat(unassigned).isGreaterThan(0);
        assertThat(unknown).isGreaterThan(0);
        assertThat(locked).isGreaterThan(0);

        // 화면 경로도 같은 것을 준다
        String admin = login("E1001");
        ListParity.assertSame("화면 경로(기본 시즌)", scheduleService.scheduleBySnapshot(null, "ALL"),
                apiGet(admin, ADMIN_BASE + "/schedule?interviewType=ALL").expect(200).json);
        ListParity.assertSame("화면 경로(둘째 시즌)", scheduleService.scheduleBySnapshot(season, "JOB"),
                apiGet(admin, ADMIN_BASE + "/seasons/" + season + "/schedule?interviewType=JOB").expect(200).json);
    }
}
