package com.interview.experienced;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.fasterxml.jackson.databind.JsonNode;
import com.interview.support.ListParity;

/**
 * 관리자 > 경력 > AI 리포트 목록(끝난 면접만 조회 매퍼로 읽는다)을 섞은 데이터에서 돌려 본다: 매퍼의 SQL 이 조건마다 실제로 돈다.
 * 리포트 작업과 메일의 여러 상태(기다림 · 다시 시도 · 실패 · 완료 · 건너뜀 · 줄 없음 · 지운 줄)를 섞고, 상태 · 검색어 · 페이지를 바꾼다.
 * 옮길 때(2026-12-06)는 스냅숏으로 만든 옛 응답과 한 글자도 다르지 않음을 여기서 견주었다. 옛 구현은 지웠다.
 */
class ExpReportListMixedDataTest extends ExpMixedDataSupport {

    @Autowired
    private ExperiencedScheduleService scheduleService;

    @Test
    void listsReportsForEveryFilterAndPageOnMixedData() throws Exception {
        prepareMixedData();
        // 메일 줄을 섞는다(사본의 끝난 면접에만): 모두 보냄(사본 3) · 한 명 실패(사본 10) · 다시 시도 기다림(사본 8) · 지운 줄(사본 4)
        String audit = "'N', 'SYSTEM', CURRENT_TIMESTAMP, 'SYSTEM', CURRENT_TIMESTAMP";
        String insert = "INSERT INTO EXPERIENCED_MAIL_DELIVERY (INTERVIEW_ID, EMPLOYEE_NUMBER, DELIVERY_STATUS, ATTEMPT_COUNT, SENT_AT, FAILURE_REASON,"
                + " NEXT_ATTEMPT_AT, RECIPIENT_EMAIL, IS_DELETED, CREATED_BY, CREATED_AT, UPDATED_BY, UPDATED_AT) SELECT M.INTERVIEW_ID, M.EMPLOYEE_NUMBER, ";
        String from = " FROM EXPERIENCED_INTERVIEW_SCHEDULE_INTERVIEWER M WHERE M.IS_DELETED = 'N' AND NOT EXISTS (SELECT 1 FROM EXPERIENCED_MAIL_DELIVERY D"
                + " WHERE D.INTERVIEW_ID = M.INTERVIEW_ID AND D.EMPLOYEE_NUMBER = M.EMPLOYEE_NUMBER) AND M.INTERVIEW_ID LIKE ";
        jdbc.update(insert + "'SUCCEEDED', 1, CURRENT_TIMESTAMP, NULL, NULL, 'a@example.com', " + audit + from + "'___90000003%'");
        jdbc.update(insert + "'RETRY', 1, NULL, '  잠시 뒤 다시 보냅니다  ', CURRENT_TIMESTAMP, 'a@example.com', " + audit + from + "'___90000008%'");
        jdbc.update(insert + "'SUCCEEDED', 2, CURRENT_TIMESTAMP, NULL, NULL, 'a@example.com', " + audit + from + "'___90000010%'");
        jdbc.update("UPDATE EXPERIENCED_MAIL_DELIVERY SET DELIVERY_STATUS = 'FAILED', SENT_AT = NULL, FAILURE_REASON = '주소가 없습니다', ATTEMPT_COUNT = 3"
                + " WHERE INTERVIEW_ID LIKE '___90000010%' AND EMPLOYEE_NUMBER = (SELECT MIN(EMPLOYEE_NUMBER) FROM EXPERIENCED_MAIL_DELIVERY"
                + " WHERE INTERVIEW_ID LIKE '___90000010%')");
        jdbc.update(insert + "'SUCCEEDED', 1, CURRENT_TIMESTAMP, NULL, NULL, 'a@example.com', 'Y', 'SYSTEM', CURRENT_TIMESTAMP, 'SYSTEM', CURRENT_TIMESTAMP"
                + from + "'___90000004%'");
        // 사본 10 의 리포트는 다 만든 것으로(메일 한 명 실패 → 확인 필요)
        jdbc.update("UPDATE EXPERIENCED_INTERVIEW_REPORT SET REPORT_STATUS = 'SUCCEEDED', GENERATED_AT = CREATED_AT, ATTEMPT_COUNT = 1"
                + " WHERE INTERVIEW_ID LIKE '___90000010%'");

        JsonNode whole = scheduleService.reports(null, null, null, null);
        assertThat(whole.get("total").asInt()).isGreaterThan(40);
        // 네 상태가 모두 들어 있다
        JsonNode counts = whole.get("counts");
        assertThat(counts.get("ended").asInt()).isEqualTo(whole.get("total").asInt());
        assertThat(counts.get("running").asInt()).isGreaterThan(0);
        assertThat(counts.get("check").asInt()).isGreaterThan(0);
        assertThat(counts.get("skipped").asInt()).isGreaterThan(0);
        assertThat(counts.get("reportDone").asInt()).isGreaterThan(0);
        // 검색어로 쓸 이름과 지원자 ID(첫 쪽에서. 건수로 네 상태가 모두 있는 것은 위에서 봤다)
        String name = "";
        String id = "";
        for (JsonNode item : whole.get("items")) {
            if (name.isEmpty()) {
                name = item.get("applicant").get("name").asText();
                id = item.get("applicant").get("applicantId").asText();
            }
        }
        assertThat(name).isNotEmpty();

        List<Object[]> cases = new ArrayList<Object[]>();
        for (String state : new String[] { null, "", "RUNNING", "DONE", "CHECK", "SKIPPED", " CHECK ", "없는상태" }) {
            cases.add(new Object[] { null, state, null, null });
            cases.add(new Object[] { null, state, Integer.valueOf(1), Integer.valueOf(7) });
            cases.add(new Object[] { null, state, Integer.valueOf(2), Integer.valueOf(7) });
        }
        for (String q : new String[] { name.substring(0, 1), " " + name + " ", id.toUpperCase(), id.toLowerCase().substring(3), "~1", "%", "_", "없는이름" }) {
            cases.add(new Object[] { q, null, null, null });
            cases.add(new Object[] { q, "RUNNING", Integer.valueOf(1), Integer.valueOf(5) });
        }
        // 페이지: 마지막 쪽, 넘친 쪽, 0 · 음수, 아주 큰 크기
        cases.add(new Object[] { null, null, Integer.valueOf(3), Integer.valueOf(20) });
        cases.add(new Object[] { null, null, Integer.valueOf(999), Integer.valueOf(20) });
        cases.add(new Object[] { null, null, Integer.valueOf(0), Integer.valueOf(0) });
        cases.add(new Object[] { null, null, Integer.valueOf(-1), Integer.valueOf(-5) });
        cases.add(new Object[] { null, null, Integer.valueOf(1), Integer.valueOf(100000) });

        int withRows = 0;
        for (Object[] c : cases) {
            String what = "경력 AI 리포트 목록 q=[" + c[0] + "] state=[" + c[1] + "] page=" + c[2] + " size=" + c[3];
            JsonNode now = scheduleService.reports((String) c[0], (String) c[1], (Integer) c[2], (Integer) c[3]);
            withRows += now.get("items").size() > 0 ? 1 : 0;
            // 거른 건수는 전체를 넘지 않고, 한 쪽의 줄 수는 건수와 쪽 크기를 넘지 않는다
            assertThat(now.get("total").asInt()).as(what).isLessThanOrEqualTo(whole.get("total").asInt());
            assertThat(now.get("items").size()).as(what).isLessThanOrEqualTo(Math.min(now.get("total").asInt(), now.get("size").asInt()));
            // 건수(counts)는 거르기 전 전체의 것이다(뒤에서 도는 작업기가 상태를 바꿀 수 있어 끝난 면접 수만 본다)
            assertThat(now.get("counts").get("ended")).as(what).isEqualTo(whole.get("counts").get("ended"));
        }
        assertThat(withRows).isGreaterThan(15).isLessThan(cases.size());

        // 화면 경로도 같은 것을 준다
        String admin = login("E1001");
        ListParity.assertSameStable("화면 경로", () -> scheduleService.reports(null, "CHECK", Integer.valueOf(1), Integer.valueOf(10)),
                () -> apiGet(admin, ADMIN_BASE + "/reports?state=CHECK&page=1&size=10").expect(200).json);
    }
}
