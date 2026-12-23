package com.interview.experienced;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.fasterxml.jackson.databind.JsonNode;
import com.interview.auth.dto.CurrentUser;
import com.interview.experienced.my.service.ExpMyInterviewList;
import com.interview.support.ListParity;
import com.interview.user.dto.UserRole;

/**
 * 면접위원의 내 경력 면접 목록(조회 매퍼로 읽는다. ExpMyInterviewList)을 섞은 데이터에서 돌려 본다: 매퍼의 SQL 이 조건마다 실제로 돈다.
 * 불린 견본에 지난 면접 · 오늘 뒤의 면접 · 숨기는 지원자 · 지운 일정 · 지운 지원자 · 지운 면접위원 줄 · 끝난 면접이 섞여 있다({@link ExpMixedDataSupport}).
 * 옮길 때(2026-12-06)는 스냅숏으로 만든 옛 응답과 한 글자도 다르지 않음을 여기서 견주었다. 옛 구현은 지웠다.
 */
class ExpMyInterviewListMixedDataTest extends ExpMixedDataSupport {

    @Autowired
    private ExpMyInterviewList list;

    @Test
    void listsMyInterviewsForEveryInterviewerOnMixedData() throws Exception {
        prepareMixedData();

        List<String> interviewers = jdbc.queryForList("SELECT DISTINCT USR_ID FROM ITV_EXP_INTV_SCHD_INTVR ORDER BY 1", String.class);
        assertThat(interviewers).isNotEmpty();
        interviewers.add("T9102"); // 면접이 없는 사람
        int rows = 0;
        int done = 0;
        int none = 0;
        for (String employeeNo : interviewers) {
            final CurrentUser user = new CurrentUser(employeeNo, "견주기", UserRole.INTERVIEWER);
            JsonNode mine = list.list(user);
            rows += mine.get("items").size();
            String before = "";
            for (JsonNode item : mine.get("items")) {
                done += "DONE".equals(item.path("status").asText()) ? 1 : 0;
                // 내가 면접위원인 면접만, 시각 순으로
                assertThat(item.toString()).as("내 면접 " + employeeNo).contains(employeeNo);
                assertThat(item.path("scheduledAt").asText("").compareTo(before)).isGreaterThanOrEqualTo(0);
                before = item.path("scheduledAt").asText("");
            }
            none += "T9102".equals(employeeNo) ? mine.get("items").size() : 0;
        }
        // 줄이 넉넉하고 끝난 면접(리포트가 붙는 줄)도 들어 있다. 면접이 없는 사람에게는 아무것도 안 나온다
        assertThat(rows).isGreaterThan(200);
        assertThat(done).isGreaterThan(10);
        assertThat(none).isEqualTo(0);
        // 화면 경로도 같은 것을 준다(뒤에서 도는 작업기가 줄을 바꿨으면 다시 견준다)
        final String first = interviewers.get(0);
        final String token = login(first);
        ListParity.assertSameStable("화면 경로 " + first, () -> list.list(new CurrentUser(first, "견주기", UserRole.INTERVIEWER)),
                () -> apiGet(token, "/api/v1/me/experienced/interviews").expect(200).json);
    }
}
