package com.interview.newgrad;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.fasterxml.jackson.databind.JsonNode;
import com.interview.auth.CurrentUser;
import com.interview.support.ListParity;
import com.interview.user.UserRole;

/**
 * 견주기(계획 6단계): 면접위원의 내 신입 조 목록을 조회 매퍼로 읽은 것(NewGradMyGroupList)이
 * 시즌마다 일정과 지원자를 통째로 읽어 만든 옛 응답(NewGradMyService.groupsBySnapshot)과 한 글자도 다르지 않다.
 * 섞는 것은 {@link NewGradParitySupport}.
 */
class NewGradMyGroupListParityTest extends NewGradParitySupport {

    @Autowired
    private NewGradMyService myService;
    @Autowired
    private NewGradMyGroupList newList;

    @Test
    void mapperGroupsEqualSnapshotGroupsForEveryInterviewer() throws Exception {
        prepareMixedSchedule();
        List<String> interviewers = jdbc.queryForList("SELECT DISTINCT EMPLOYEE_NUMBER FROM NEW_GRAD_INTERVIEWER_SCHEDULE ORDER BY 1", String.class);
        assertThat(interviewers).contains("E1002", "E1003", "T9101");
        interviewers.add("T9102"); // 조가 없는 사람
        interviewers.add("E1001");
        int groups = 0;
        int seasons = 0;
        int undated = 0;
        for (String employeeNo : interviewers) {
            CurrentUser user = new CurrentUser(employeeNo, "견주기", UserRole.INTERVIEWER);
            JsonNode old = myService.groupsBySnapshot(user);
            JsonNode now = newList.groups(user);
            ListParity.assertSame("내 신입 조 " + employeeNo, old, now);
            groups += old.get("items").size();
            for (JsonNode item : old.get("items")) {
                seasons += season.equals(item.get("seasonId").asText()) ? 1 : 0;
                undated += item.get("date").isNull() ? 1 : 0;
            }
        }
        // 견준 조가 넉넉하고 둘째 시즌의 조 · 날짜 없는 조가 들어 있다(빈 것끼리 같다고 통과하지 않게)
        assertThat(groups).isGreaterThan(60);
        assertThat(seasons).isGreaterThan(10);
        assertThat(undated).isGreaterThan(0);

        // 화면 경로도 같은 것을 준다
        ListParity.assertSame("화면 경로 E1002", myService.groupsBySnapshot(new CurrentUser("E1002", "견주기", UserRole.INTERVIEWER)),
                apiGet(login("E1002"), "/api/v1/me/new-grad/groups").expect(200).json);
    }
}
