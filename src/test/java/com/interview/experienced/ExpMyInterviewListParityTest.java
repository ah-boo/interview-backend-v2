package com.interview.experienced;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.fasterxml.jackson.databind.JsonNode;
import com.interview.auth.CurrentUser;
import com.interview.support.ListParity;
import com.interview.user.UserRole;

/**
 * 견주기(계획 2단계): 면접위원의 내 경력 면접 목록을 조회 매퍼로 읽은 것(ExpMyInterviewList)이
 * 스냅숏으로 만든 옛 응답(ExperiencedMyService.interviewsBySnapshot)과 한 글자도 다르지 않다.
 * 불린 견본에 지난 면접 · 오늘 뒤의 면접 · 숨기는 지원자 · 지운 일정 · 지운 지원자 · 지운 면접위원 줄 · 끝난 면접(리포트 작업의 여러 상태)을 섞어 본다.
 */
class ExpMyInterviewListParityTest extends ExpParitySupport {


    @Autowired
    private ExperiencedMyService myService;
    @Autowired
    private ExpMyInterviewList newList;

    @Test
    void mapperListEqualsSnapshotListForEveryInterviewer() throws Exception {
        prepareMixedData();

        List<String> interviewers = jdbc.queryForList("SELECT DISTINCT EMPLOYEE_NUMBER FROM EXPERIENCED_INTERVIEW_SCHEDULE_INTERVIEWER ORDER BY 1", String.class);
        assertThat(interviewers).isNotEmpty();
        interviewers.add("T9102"); // 면접이 없는 사람
        int rows = 0;
        int done = 0;
        for (String employeeNo : interviewers) {
            final CurrentUser user = new CurrentUser(employeeNo, "견주기", UserRole.INTERVIEWER);
            // 리포트 작업기가 뒤에서 줄의 상태를 바꿀 수 있어, 그 사이 데이터가 바뀌었으면 다시 견준다
            JsonNode old = ListParity.assertSameStable("내 경력 면접 목록 " + employeeNo, () -> myService.interviewsBySnapshot(user), () -> newList.list(user));
            rows += old.get("items").size();
            for (JsonNode item : old.get("items")) {
                done += "DONE".equals(item.path("status").asText()) ? 1 : 0;
            }
        }
        // 견준 줄이 넉넉하고 끝난 면접(리포트가 붙는 줄)도 들어 있다
        assertThat(rows).isGreaterThan(200);
        assertThat(done).isGreaterThan(10);
        // 화면 경로도 같은 것을 준다
        final String first = interviewers.get(0);
        final String token = login(first);
        ListParity.assertSameStable("화면 경로 " + first, () -> myService.interviewsBySnapshot(new CurrentUser(first, "견주기", UserRole.INTERVIEWER)),
                () -> apiGet(token, "/api/v1/me/experienced/interviews").expect(200).json);
    }
}
