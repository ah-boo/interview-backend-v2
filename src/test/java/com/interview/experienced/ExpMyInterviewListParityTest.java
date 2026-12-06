package com.interview.experienced;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.concurrent.Callable;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.JdbcTemplate;

import com.fasterxml.jackson.databind.JsonNode;
import com.interview.auth.CurrentUser;
import com.interview.support.ApiTestSupport;
import com.interview.support.DataMultiplier;
import com.interview.support.ListParity;
import com.interview.user.UserRole;

/**
 * 견주기(계획 2단계): 면접위원의 내 경력 면접 목록을 조회 매퍼로 읽은 것(ExpMyInterviewList)이
 * 스냅숏으로 만든 옛 응답(ExperiencedMyService.interviewsBySnapshot)과 한 글자도 다르지 않다.
 * 불린 견본에 지난 면접 · 오늘 뒤의 면접 · 숨기는 지원자 · 지운 일정 · 지운 지원자 · 지운 면접위원 줄 · 끝난 면접(리포트 작업의 여러 상태)을 섞어 본다.
 */
class ExpMyInterviewListParityTest extends ApiTestSupport {

    private static final String ADMIN_BASE = "/api/v1/experienced";
    /** 다른 테스트가 만든 방이 복제되어 이미 있는 면접은 건너뛴다. */
    private static final String NO_ROOM = " AND NOT EXISTS (SELECT 1 FROM EXPERIENCED_INTERVIEW_SESSION R WHERE R.INTERVIEW_ID = S.INTERVIEW_ID)";

    @Autowired
    private ExperiencedMyService myService;
    @Autowired
    private ExpMyInterviewList newList;
    @Autowired
    private DataMultiplier multiplier;
    @Autowired
    private JdbcTemplate jdbc;

    @AfterEach
    void cleanUp() {
        multiplier.removeCopies();
    }

    @Test
    void mapperListEqualsSnapshotListForEveryInterviewer() throws Exception {
        final String admin = login("E1001");
        api(HttpMethod.POST, admin, ADMIN_BASE + "/applicant-sync", null).expect(200);
        await("가져올 때 접수한 질문 만들기", new Callable<Boolean>() {
            @Override
            public Boolean call() throws Exception {
                JsonNode items = apiGet(admin, ADMIN_BASE + "/applicants?size=200").expect(200).json.get("items");
                for (JsonNode item : items) {
                    if ("RUNNING".equals(item.path("questionState").asText())) {
                        return Boolean.FALSE;
                    }
                }
                return items.size() > 0;
            }
        });

        // 불린다: 사본 12개씩. 면접일을 흩고(지난 면접 · 숨기는 지원자가 생긴다) 일부를 지운다
        multiplier.multiplyExperienced(12);
        multiplier.spreadExperiencedDates();
        multiplier.markSomeExperiencedDeleted(5);
        // 끝난 면접 · 진행 중인 면접을 사본에만 만든다(원본의 오늘 면접은 다른 테스트가 방을 여는 데 쓰므로 건드리지 않는다).
        // 방 ID 는 사본의 면접 키에서 머리글자만 바꾼 것(ERM9…)이라 사본 지우기가 함께 지운다
        String audit = "'N', 'SYSTEM', CURRENT_TIMESTAMP, 'SYSTEM', CURRENT_TIMESTAMP";
        jdbc.update("INSERT INTO EXPERIENCED_INTERVIEW_SESSION (INTERVIEW_SESSION_ID, INTERVIEW_ID, SESSION_STATUS, STARTED_AT, STARTED_BY, ENDED_AT, ENDED_BY,"
                + " IS_DELETED, CREATED_BY, CREATED_AT, UPDATED_BY, UPDATED_AT)"
                + " SELECT 'ERM' || SUBSTR(INTERVIEW_ID, 4), INTERVIEW_ID, 'ENDED', START_AT, 'K1001', DATEADD(MINUTE, 47, START_AT), 'K1001', " + audit
                + " FROM EXPERIENCED_INTERVIEW_SCHEDULE S WHERE (REGEXP_LIKE(INTERVIEW_ID, '^EIV9000000(1|2|3|6|7|9)')"
                + " OR REGEXP_LIKE(INTERVIEW_ID, '^EIV900000(10|12)'))" + NO_ROOM);
        jdbc.update("INSERT INTO EXPERIENCED_INTERVIEW_SESSION (INTERVIEW_SESSION_ID, INTERVIEW_ID, SESSION_STATUS, STARTED_AT, STARTED_BY,"
                + " IS_DELETED, CREATED_BY, CREATED_AT, UPDATED_BY, UPDATED_AT)"
                + " SELECT 'ERM' || SUBSTR(INTERVIEW_ID, 4), INTERVIEW_ID, 'LIVE', START_AT, 'K1001', " + audit
                + " FROM EXPERIENCED_INTERVIEW_SCHEDULE S WHERE REGEXP_LIKE(INTERVIEW_ID, '^EIV900000(11)')" + NO_ROOM);
        // 끝난 면접의 AI 리포트 작업 줄(기다림). 사본 12 는 줄 없이 둔다(줄이 없을 때의 모양을 본다)
        jdbc.update("INSERT INTO EXPERIENCED_INTERVIEW_REPORT (INTERVIEW_ID, REPORT_STATUS, ATTEMPT_COUNT, IS_DELETED, CREATED_BY, CREATED_AT, UPDATED_BY, UPDATED_AT)"
                + " SELECT INTERVIEW_ID, 'PENDING', 0, " + audit + " FROM EXPERIENCED_INTERVIEW_SCHEDULE S"
                + " WHERE (REGEXP_LIKE(INTERVIEW_ID, '^EIV9000000(1|2|3|6|7|9)') OR REGEXP_LIKE(INTERVIEW_ID, '^EIV900000(10)'))"
                + " AND NOT EXISTS (SELECT 1 FROM EXPERIENCED_INTERVIEW_REPORT P WHERE P.INTERVIEW_ID = S.INTERVIEW_ID)");
        // 더 섞는다(사본에만): 지원자 줄만 지운 것, 면접위원 줄을 지운 것, 유형이 없는 지원자, 끝 시각이 없는 일정, 리포트 작업의 여러 상태
        jdbc.update("UPDATE EXPERIENCED_APPLICANT SET IS_DELETED = 'Y' WHERE APPLICANT_NUMBER LIKE '%~7'");
        jdbc.update("UPDATE EXPERIENCED_INTERVIEW_SCHEDULE_INTERVIEWER SET IS_DELETED = 'Y' WHERE INTERVIEW_ID LIKE '___90000004%'"
                + " AND EMPLOYEE_NUMBER = (SELECT MIN(EMPLOYEE_NUMBER) FROM EXPERIENCED_INTERVIEW_SCHEDULE_INTERVIEWER)");
        jdbc.update("UPDATE EXPERIENCED_APPLICANT SET APPLICANT_TYPE = NULL WHERE APPLICANT_NUMBER LIKE '%~8'");
        jdbc.update("UPDATE EXPERIENCED_INTERVIEW_SCHEDULE SET END_AT = NULL WHERE APPLICANT_NUMBER LIKE '%~9'");
        jdbc.update("UPDATE EXPERIENCED_INTERVIEW_REPORT SET REPORT_STATUS = 'FAILED', FAILURE_REASON = '  모델이 응답하지 않았습니다  ', NEXT_ATTEMPT_AT = NULL,"
                + " ATTEMPT_COUNT = 3 WHERE INTERVIEW_ID LIKE '___90000001%'");
        jdbc.update("UPDATE EXPERIENCED_INTERVIEW_REPORT SET REPORT_STATUS = 'RETRY', NEXT_ATTEMPT_AT = CREATED_AT, ATTEMPT_COUNT = 1"
                + " WHERE INTERVIEW_ID LIKE '___90000002%'");
        jdbc.update("UPDATE EXPERIENCED_INTERVIEW_REPORT SET REPORT_STATUS = 'SUCCEEDED', GENERATED_AT = CREATED_AT, NEXT_ATTEMPT_AT = NULL, ATTEMPT_COUNT = 2"
                + " WHERE INTERVIEW_ID LIKE '___90000003%'");
        jdbc.update("UPDATE EXPERIENCED_INTERVIEW_REPORT SET IS_DELETED = 'Y' WHERE INTERVIEW_ID LIKE '___90000006%'");
        jdbc.update("UPDATE EXPERIENCED_INTERVIEW_REPORT SET REPORT_STATUS = 'SKIPPED', SKIP_REASON = 'LIVE_OFF' WHERE INTERVIEW_ID LIKE '___90000009%'");
        // 방이 지워진 면접은 시작 전으로 보인다
        jdbc.update("UPDATE EXPERIENCED_INTERVIEW_SESSION SET IS_DELETED = 'Y' WHERE INTERVIEW_ID LIKE '___90000007%'");
        // 섞인 것이 실제로 있는지(견주기가 빈 것끼리 같다고 통과하지 않게)
        assertThat(count("EXPERIENCED_INTERVIEW_SESSION WHERE SESSION_STATUS = 'ENDED'")).isGreaterThan(12);
        assertThat(count("EXPERIENCED_INTERVIEW_SCHEDULE WHERE START_AT < DATEADD(DAY, -31, CURRENT_TIMESTAMP)")).isGreaterThan(0);
        assertThat(count("EXPERIENCED_INTERVIEW_SCHEDULE WHERE IS_DELETED = 'Y'")).isGreaterThan(0);

        List<String> interviewers = jdbc.queryForList("SELECT DISTINCT EMPLOYEE_NUMBER FROM EXPERIENCED_INTERVIEW_SCHEDULE_INTERVIEWER ORDER BY 1", String.class);
        assertThat(interviewers).isNotEmpty();
        interviewers.add("T9102"); // 면접이 없는 사람
        int rows = 0;
        int done = 0;
        for (String employeeNo : interviewers) {
            CurrentUser user = new CurrentUser(employeeNo, "견주기", UserRole.INTERVIEWER);
            JsonNode old = myService.interviewsBySnapshot(user);
            JsonNode now = newList.list(user);
            ListParity.assertSame("내 경력 면접 목록 " + employeeNo, old, now);
            rows += old.get("items").size();
            for (JsonNode item : old.get("items")) {
                done += "DONE".equals(item.path("status").asText()) ? 1 : 0;
            }
        }
        // 견준 줄이 넉넉하고 끝난 면접(리포트가 붙는 줄)도 들어 있다
        assertThat(rows).isGreaterThan(200);
        assertThat(done).isGreaterThan(10);
        // 화면 경로도 같은 것을 준다
        String first = interviewers.get(0);
        ListParity.assertSame("화면 경로 " + first, myService.interviewsBySnapshot(new CurrentUser(first, "견주기", UserRole.INTERVIEWER)),
                apiGet(login(first), "/api/v1/me/experienced/interviews").expect(200).json);
    }

    private long count(String fromWhere) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM " + fromWhere, Long.class).longValue();
    }
}
