package com.interview.newgrad;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.fasterxml.jackson.databind.JsonNode;
import com.interview.auth.dto.CurrentUser;
import com.interview.newgrad.my.service.NewGradMyGroupList;
import com.interview.support.ListParity;
import com.interview.user.dto.UserRole;

/**
 * 면접위원의 내 신입 조 목록(조회 매퍼로 읽는다. NewGradMyGroupList)을 섞은 데이터에서 돌려 본다: 매퍼의 SQL 이 조건마다 실제로 돈다.
 * 섞는 것은 {@link NewGradMixedDataSupport}.
 * 옮길 때(2026-12-06)는 시즌마다 통째로 읽어 만든 옛 응답과 한 글자도 다르지 않음을 여기서 견주었다. 옛 구현은 지웠다.
 */
class NewGradMyGroupListMixedDataTest extends NewGradMixedDataSupport {

    @Autowired
    private NewGradMyGroupList list;

    @Test
    void listsMyGroupsForEveryInterviewerOnMixedData() throws Exception {
        prepareMixedSchedule();
        List<String> interviewers = jdbc.queryForList("SELECT DISTINCT USR_ID FROM ITV_NEW_INTVR_SCHD ORDER BY 1", String.class);
        assertThat(interviewers).contains("E1002", "E1003", "T9101");
        interviewers.add("T9102"); // 조가 없는 사람
        interviewers.add("E1001");
        int groups = 0;
        int seasons = 0;
        int undated = 0;
        int none = 0;
        for (String employeeNo : interviewers) {
            CurrentUser user = new CurrentUser(employeeNo, "견주기", UserRole.INTERVIEWER);
            JsonNode now = list.groups(user);
            groups += now.get("items").size();
            none += "T9102".equals(employeeNo) ? now.get("items").size() : 0;
            for (JsonNode item : now.get("items")) {
                seasons += season.equals(item.get("seasonId").asText()) ? 1 : 0;
                undated += item.get("date").isNull() ? 1 : 0;
            }
        }
        // 조가 넉넉하고 둘째 시즌의 조 · 날짜 없는 조가 들어 있다. 조가 없는 사람에게는 아무것도 안 나온다
        assertThat(none).isEqualTo(0);
        assertThat(groups).isGreaterThan(60);
        assertThat(seasons).isGreaterThan(10);
        assertThat(undated).isGreaterThan(0);

        // 화면 경로도 같은 것을 준다
        ListParity.assertSame("화면 경로 E1002", list.groups(new CurrentUser("E1002", "견주기", UserRole.INTERVIEWER)),
                apiGet(login("E1002"), "/api/v1/me/new-grad/groups").expect(200).json);
    }
}
