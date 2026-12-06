package com.interview.experienced;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.Callable;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.JdbcTemplate;

import com.fasterxml.jackson.databind.JsonNode;
import com.interview.support.ApiTestSupport;
import com.interview.support.DataMultiplier;

/**
 * 경력 목록을 섞은 데이터에서 돌려 보는 테스트의 공통 바탕: 견본을 가져와 불리고 여러 경우를 섞는다(계획 3절).
 * 섞는 것: 지난 면접 · 오늘 뒤의 면접 · 숨기는 지원자 · 지운 일정 · 지운 지원자 · 지운 면접위원 줄 · 유형이 없는 지원자 · 끝 시각이 없는 일정 ·
 * 끝난 면접과 진행 중인 면접 · AI 리포트 작업의 여러 상태. 모두 사본에만 만든다(원본은 다른 테스트가 쓴다). 끝나면 사본을 지운다.
 * 면접일은 사본마다 흩어져(DataMultiplier.spreadExperiencedDates) 사본 1 · 2 · 11 · 12 는 30일이 지나 숨기는 지원자가 되고 3 ~ 10 은 보인다.
 */
abstract class ExpMixedDataSupport extends ApiTestSupport {

    protected static final String ADMIN_BASE = "/api/v1/experienced";
    /** 다른 테스트가 만든 방이 복제되어 이미 있는 면접은 건너뛴다. */
    private static final String NO_ROOM = " AND NOT EXISTS (SELECT 1 FROM EXPERIENCED_INTERVIEW_SESSION R WHERE R.INTERVIEW_ID = S.INTERVIEW_ID)";

    @Autowired
    protected DataMultiplier multiplier;
    @Autowired
    protected JdbcTemplate jdbc;

    @org.junit.jupiter.api.AfterEach
    void removeCopies() {
        multiplier.removeCopies();
    }

    /** 견본을 가져와 사본 12개씩으로 불리고 섞는다. */
    protected void prepareMixedData() throws Exception {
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

        // 위의 기다림만으로는 모자라다: 사전 리포트를 만드는 동안에는 질문 묶음 줄이 아직 없어 "만드는 중"으로 보이지 않는다.
        // 리포트 · 묶음 어느 쪽에도 만드는 중인 줄이 없고 줄 수가 1초 동안 그대로일 때까지 기다린다(만드는 중인 줄을 복제하면 견주는 도중에 상태가 바뀐다)
        final long[] seen = { -1L, 0L };
        await("질문 만들기가 모두 끝남", new Callable<Boolean>() {
            @Override
            public Boolean call() {
                long running = count("EXPERIENCED_PRE_INTERVIEW_REPORT WHERE GENERATION_STATUS = 'RUNNING'")
                        + count("EXPERIENCED_QUESTION_SET WHERE GENERATION_RESULT = 'RUNNING'");
                long rows = count("EXPERIENCED_PRE_INTERVIEW_REPORT") * 100000L + count("EXPERIENCED_QUESTION_SET");
                seen[1] = running == 0 && rows == seen[0] ? seen[1] + 1 : 0;
                seen[0] = rows;
                return seen[1] >= 10 ? Boolean.TRUE : Boolean.FALSE;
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
                + " FROM EXPERIENCED_INTERVIEW_SCHEDULE S WHERE (REGEXP_LIKE(INTERVIEW_ID, '^EIV9000000(1|2|3|4|6|7|8|9)')"
                + " OR REGEXP_LIKE(INTERVIEW_ID, '^EIV900000(10|12)'))" + NO_ROOM);
        jdbc.update("INSERT INTO EXPERIENCED_INTERVIEW_SESSION (INTERVIEW_SESSION_ID, INTERVIEW_ID, SESSION_STATUS, STARTED_AT, STARTED_BY,"
                + " IS_DELETED, CREATED_BY, CREATED_AT, UPDATED_BY, UPDATED_AT)"
                + " SELECT 'ERM' || SUBSTR(INTERVIEW_ID, 4), INTERVIEW_ID, 'LIVE', START_AT, 'K1001', " + audit
                + " FROM EXPERIENCED_INTERVIEW_SCHEDULE S WHERE REGEXP_LIKE(INTERVIEW_ID, '^EIV900000(11)')" + NO_ROOM);
        // 끝난 면접의 AI 리포트 작업 줄(기다림). 사본 12 는 줄 없이 둔다(줄이 없을 때의 모양을 본다)
        jdbc.update("INSERT INTO EXPERIENCED_INTERVIEW_REPORT (INTERVIEW_ID, REPORT_STATUS, ATTEMPT_COUNT, IS_DELETED, CREATED_BY, CREATED_AT, UPDATED_BY, UPDATED_AT)"
                + " SELECT INTERVIEW_ID, 'PENDING', 0, " + audit + " FROM EXPERIENCED_INTERVIEW_SCHEDULE S"
                + " WHERE (REGEXP_LIKE(INTERVIEW_ID, '^EIV9000000(1|2|3|4|6|7|8|9)') OR REGEXP_LIKE(INTERVIEW_ID, '^EIV900000(10)'))"
                + " AND NOT EXISTS (SELECT 1 FROM EXPERIENCED_INTERVIEW_REPORT P WHERE P.INTERVIEW_ID = S.INTERVIEW_ID)");
        // 더 섞는다(사본에만): 지원자 줄만 지운 것, 면접위원 줄을 지운 것, 유형이 없는 지원자, 끝 시각이 없는 일정, 리포트 작업의 여러 상태
        jdbc.update("UPDATE EXPERIENCED_APPLICANT SET IS_DELETED = 'Y' WHERE APPLICANT_NUMBER LIKE '%~7'");
        jdbc.update("UPDATE EXPERIENCED_INTERVIEW_SCHEDULE_INTERVIEWER SET IS_DELETED = 'Y' WHERE INTERVIEW_ID LIKE '___90000004%'"
                + " AND EMPLOYEE_NUMBER = (SELECT MIN(EMPLOYEE_NUMBER) FROM EXPERIENCED_INTERVIEW_SCHEDULE_INTERVIEWER)");
        jdbc.update("UPDATE EXPERIENCED_APPLICANT SET APPLICANT_TYPE = NULL WHERE APPLICANT_NUMBER LIKE '%~8'");
        jdbc.update("UPDATE EXPERIENCED_INTERVIEW_SCHEDULE SET END_AT = NULL WHERE APPLICANT_NUMBER LIKE '%~9'");
        jdbc.update("UPDATE EXPERIENCED_INTERVIEW_REPORT SET REPORT_STATUS = 'FAILED', FAILURE_REASON = '  모델이 응답하지 않았습니다  ', NEXT_ATTEMPT_AT = NULL,"
                + " ATTEMPT_COUNT = 3 WHERE INTERVIEW_ID LIKE '___90000001%' OR INTERVIEW_ID LIKE '___90000004%'");
        jdbc.update("UPDATE EXPERIENCED_INTERVIEW_REPORT SET REPORT_STATUS = 'RETRY', NEXT_ATTEMPT_AT = CREATED_AT, ATTEMPT_COUNT = 1"
                + " WHERE INTERVIEW_ID LIKE '___90000002%' OR INTERVIEW_ID LIKE '___90000008%'");
        jdbc.update("UPDATE EXPERIENCED_INTERVIEW_REPORT SET REPORT_STATUS = 'SUCCEEDED', GENERATED_AT = CREATED_AT, NEXT_ATTEMPT_AT = NULL, ATTEMPT_COUNT = 2"
                + " WHERE INTERVIEW_ID LIKE '___90000003%'");
        jdbc.update("UPDATE EXPERIENCED_INTERVIEW_REPORT SET IS_DELETED = 'Y' WHERE INTERVIEW_ID LIKE '___90000006%'");
        jdbc.update("UPDATE EXPERIENCED_INTERVIEW_REPORT SET REPORT_STATUS = 'SKIPPED', SKIP_REASON = 'LIVE_OFF' WHERE INTERVIEW_ID LIKE '___90000009%'");
        // 방이 지워진 면접은 시작 전으로 보인다
        jdbc.update("UPDATE EXPERIENCED_INTERVIEW_SESSION SET IS_DELETED = 'Y' WHERE INTERVIEW_ID LIKE '___90000007%'");
        // 섞인 것이 실제로 있는지(빈 목록만 보고 통과하지 않게)
        assertThat(count("EXPERIENCED_INTERVIEW_SESSION WHERE SESSION_STATUS = 'ENDED'")).isGreaterThan(12);
        assertThat(count("EXPERIENCED_INTERVIEW_SCHEDULE WHERE START_AT < DATEADD(DAY, -31, CURRENT_TIMESTAMP)")).isGreaterThan(0);
        assertThat(count("EXPERIENCED_INTERVIEW_SCHEDULE WHERE IS_DELETED = 'Y'")).isGreaterThan(0);
    }

    protected long count(String fromWhere) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM " + fromWhere, Long.class).longValue();
    }
}
