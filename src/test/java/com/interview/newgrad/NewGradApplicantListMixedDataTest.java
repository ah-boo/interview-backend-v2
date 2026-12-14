package com.interview.newgrad;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;

import com.fasterxml.jackson.databind.JsonNode;
import com.interview.support.ListParity;

/**
 * 관리자 > 신입 > 지원자 · 질문 목록("전체는 좁은 칸과 질문 묶음만, 보일 쪽만 자세히" 읽는다. NewGradApplicantList)을 섞은 데이터에서 돌려 본다.
 * 준비는 {@link NewGradMixedDataSupport}(시즌 둘 · 지난 조 · 날짜 없는 조 · 지운 지원자 · 기본사항 없는 지원자)에 질문 묶음과 학력을 더하고,
 * 묶음의 여러 상태(실패 · 다시 시도 · 만드는 중 · 개수 부족 · 대체 질문 · 묶음 없음 · 다시 만들다 실패 · 다시 만들 것 표시)를 섞는다.
 * 옮길 때(2026-12-06)는 시즌을 통째로 읽어 만든 옛 응답과 한 글자도 다르지 않음을 여기서 견주었다. 옛 구현은 지웠다.
 */
class NewGradApplicantListMixedDataTest extends NewGradMixedDataSupport {

    @Autowired
    private NewGradApplicantService applicantService;

    /** 원본 지원자의 질문을 만들고 학력을 올린다(사본에도 복제된다). PG-0004 는 면접일이 지나 잠겼다: 만들지 않은 채 둔다. */
    @Override
    protected void beforeMultiply(final String admin) throws Exception {
        uploadTo(admin, ADMIN_BASE + "/applicant-files", "학력.xlsx", xlsx(new String[] { "접수번호", "순서", "학교명" },
                new String[][] { { "PG-0001", "1", "가상대학교" }, { "PG-0001", "2", "가상대학원" }, { "PG-0003", "1", "견본대학교" } }),
                "table", "applicant_education").expect(200);
        for (final String no : new String[] { "PG-0001", "PG-0002", "PG-0003" }) {
            api(HttpMethod.POST, admin, ADMIN_BASE + "/applicants/" + no + "/questions/regenerate", "{}").expect(200);
            await("질문 만들기 " + no, new Callable<Boolean>() {
                @Override
                public Boolean call() throws Exception {
                    return "OK".equals(apiGet(admin, ADMIN_BASE + "/applicants/" + no).json.path("questionState").asText());
                }
            });
        }
    }

    @Test
    void listsApplicantsForEveryFilterAndPageOnMixedData() throws Exception {
        prepareMixedSchedule();
        // 질문 묶음의 상태를 섞는다(사본에만. 묶음 ID 는 NGQ9 + 사본 번호 7자리 + 끝 번호. 만들지 못한 묶음은 "지금 쓰는 묶음"일 수 없다 — 설계의 CHECK).
        // 뒤에서 도는 작업기가 가져가지 못하게: 다시 시도는 내일, 만드는 중은 방금 시도한 것으로 둔다
        String firstAgent = " AND AGENT_ID = (SELECT MIN(AGENT_ID) FROM NEW_GRAD_QUESTION_SET WHERE QUESTION_SET_ID LIKE 'NGQ9%')";
        jdbc.update("UPDATE NEW_GRAD_QUESTION_SET SET GENERATION_RESULT = 'FAILED', FAILURE_REASON = '모델이 응답하지 않았습니다', ATTEMPT_COUNT = 3,"
                + " IS_CURRENT = 'N' WHERE QUESTION_SET_ID LIKE 'NGQ90000001%' AND DEFAULT_QUESTION_SET_ID IS NULL");
        jdbc.update("UPDATE NEW_GRAD_QUESTION_SET SET GENERATION_RESULT = 'RUNNING', LAST_ATTEMPTED_AT = CURRENT_TIMESTAMP"
                + " WHERE QUESTION_SET_ID LIKE 'NGQ90000001%' AND DEFAULT_QUESTION_SET_ID IS NULL" + firstAgent);
        jdbc.update("UPDATE NEW_GRAD_QUESTION_SET SET GENERATION_RESULT = 'RETRY', FAILURE_REASON = '잠시 뒤 다시', ATTEMPT_COUNT = 1,"
                + " NEXT_ATTEMPT_AT = DATEADD(DAY, 1, CURRENT_TIMESTAMP), IS_CURRENT = 'N' WHERE QUESTION_SET_ID LIKE 'NGQ90000002%' AND DEFAULT_QUESTION_SET_ID IS NULL");
        jdbc.update("UPDATE NEW_GRAD_QUESTION_SET SET GENERATION_RESULT = 'SHORT', FAILURE_REASON = '질문이 모자랍니다' WHERE QUESTION_SET_ID LIKE 'NGQ90000003%' AND DEFAULT_QUESTION_SET_ID IS NULL");
        jdbc.update("UPDATE NEW_GRAD_QUESTION_SET SET GENERATION_RESULT = 'FALLBACK' WHERE QUESTION_SET_ID LIKE 'NGQ90000005%' AND DEFAULT_QUESTION_SET_ID IS NULL");
        jdbc.update("UPDATE NEW_GRAD_QUESTION_SET SET IS_DELETED = 'Y' WHERE QUESTION_SET_ID LIKE 'NGQ90000005%' AND DEFAULT_QUESTION_SET_ID IS NULL" + firstAgent);
        jdbc.update("UPDATE NEW_GRAD_QUESTION_SET SET NEEDS_REGENERATION = 'Y', NEEDS_REGENERATION_CAUSE = 'APPLICANT_INFO_CHANGED'"
                + " WHERE QUESTION_SET_ID LIKE 'NGQ90000008%' AND DEFAULT_QUESTION_SET_ID IS NULL");
        // 사본 9 의 한 면접 종류: 지금 쓰는 묶음은 그대로 두고, 화면에서 다시 만들다 실패한 더 새 묶음을 더한다
        jdbc.update("INSERT INTO NEW_GRAD_QUESTION_SET (QUESTION_SET_ID, RECRUITMENT_ID, AGENT_ID, APPLICANT_NUMBER, PRE_INTERVIEW_REPORT_ID,"
                + " REGENERATION_SCOPE, TARGET_QUESTION_COUNT, GENERATION_RESULT, ATTEMPT_COUNT, LAST_ATTEMPTED_AT, FAILURE_REASON, CREATION_CAUSE,"
                + " IS_CURRENT, NEEDS_REGENERATION, IS_DELETED, CREATED_BY, CREATED_AT, UPDATED_BY, UPDATED_AT)"
                + " SELECT 'NGQ90000098' || SUBSTR(QUESTION_SET_ID, 12), RECRUITMENT_ID, AGENT_ID, APPLICANT_NUMBER, PRE_INTERVIEW_REPORT_ID,"
                + " 'ALL', TARGET_QUESTION_COUNT, 'FAILED', 2, CURRENT_TIMESTAMP, '다시 만들지 못했습니다', 'MANUAL',"
                + " 'N', 'N', 'N', 'E1001', DATEADD(DAY, 1, CREATED_AT), 'E1001', CURRENT_TIMESTAMP"
                + " FROM NEW_GRAD_QUESTION_SET WHERE QUESTION_SET_ID LIKE 'NGQ90000009%' AND IS_CURRENT = 'Y' AND DEFAULT_QUESTION_SET_ID IS NULL" + firstAgent);

        JsonNode whole = applicantService.list(null, null, null, null, null, Integer.valueOf(0), Integer.valueOf(100000));
        assertThat(whole.get("total").asInt()).isGreaterThan(30);
        // 여러 상태가 실제로 들어 있다
        JsonNode qs = whole.get("questionSummary");
        assertThat(qs.get("ok").asInt()).isGreaterThan(0);
        assertThat(qs.get("check").asInt()).isGreaterThan(0);
        assertThat(qs.get("running").asInt()).isGreaterThan(0);
        assertThat(qs.get("locked").asInt()).isGreaterThan(0);
        for (String st : new String[] { "OK", "SHORT", "FALLBACK", "FAILED", "NONE", "RUNNING", "RETRY" }) {
            assertThat(qs.get("byStatus").get(st).asInt()).as(st).isGreaterThan(0);
        }
        assertThat(whole.get("applyDivisions").size()).isGreaterThan(0);
        int withEducation = 0;
        String name = "";
        String division = "";
        for (JsonNode item : whole.get("items")) {
            withEducation += item.get("counts").get("education").asInt() > 0 ? 1 : 0;
            name = name.isEmpty() ? item.get("name").asText() : name;
            division = division.isEmpty() ? item.get("applyDivision").asText() : division;
        }
        assertThat(withEducation).isGreaterThan(5);
        assertThat(name).isNotEmpty();
        assertThat(division).isNotEmpty();
        String id = whole.get("items").get(whole.get("items").size() / 2).get("applicantNo").asText();

        // season, q, applicantType, applyDivision, questionState, page, size
        List<Object[]> cases = new ArrayList<Object[]>();
        for (String s : new String[] { null, season }) {
            cases.add(new Object[] { s, null, null, null, null, null, null });
            cases.add(new Object[] { s, "", "", "", "", Integer.valueOf(0), Integer.valueOf(100000) });
            for (String t : new String[] { "OPEN", " OPEN ", "INTERN", "없는유형" }) {
                cases.add(new Object[] { s, null, t, null, null, null, null });
                cases.add(new Object[] { s, null, t, null, "CHECK", Integer.valueOf(0), Integer.valueOf(7) });
            }
            for (String d : new String[] { division, " " + division + " ", "없는부문" }) {
                cases.add(new Object[] { s, null, null, d, null, Integer.valueOf(1), Integer.valueOf(7) });
            }
            for (String q : new String[] { name.substring(0, 1), " " + name + " ", id.toUpperCase(), id.toLowerCase().substring(3), "~1", "~7", "%", "_",
                    "없는이름" }) {
                cases.add(new Object[] { s, q, null, null, null, null, null });
                cases.add(new Object[] { s, q, "OPEN", division, "CHECK", Integer.valueOf(0), Integer.valueOf(5) });
            }
            for (String state : new String[] { "CHECK", "OK", "RUNNING", " CHECK " }) {
                cases.add(new Object[] { s, null, null, null, state, Integer.valueOf(0), Integer.valueOf(100000) });
            }
            // 페이지(0부터 센다): 뒤쪽, 넘친 쪽, 크기 0 · 음수
            cases.add(new Object[] { s, null, null, null, null, Integer.valueOf(1), Integer.valueOf(20) });
            cases.add(new Object[] { s, null, null, null, null, Integer.valueOf(999), Integer.valueOf(20) });
            cases.add(new Object[] { s, null, null, null, null, Integer.valueOf(0), Integer.valueOf(0) });
            cases.add(new Object[] { s, null, null, null, null, Integer.valueOf(-1), Integer.valueOf(-5) });
        }

        int withRows = 0;
        // 둘째 시즌은 기본 시즌보다 작다: 넘지 않는지 볼 전체 수는 두 시즌 가운데 큰 쪽이다
        int all = Math.max(whole.get("total").asInt(),
                applicantService.list(season, null, null, null, null, Integer.valueOf(0), Integer.valueOf(100000)).get("total").asInt());
        for (Object[] c : cases) {
            String what = "신입 지원자 목록 season=[" + c[0] + "] q=[" + c[1] + "] type=[" + c[2] + "] division=[" + c[3] + "] questionState=[" + c[4]
                    + "] page=" + c[5] + " size=" + c[6];
            JsonNode now = applicantService.list((String) c[0], (String) c[1], (String) c[2], (String) c[3], (String) c[4], (Integer) c[5], (Integer) c[6]);
            withRows += now.get("items").size() > 0 ? 1 : 0;
            // 거른 건수는 전체를 넘지 않고, 한 쪽의 줄 수는 건수와 쪽 크기를 넘지 않는다
            assertThat(now.get("total").asInt()).as(what).isLessThanOrEqualTo(all);
            assertThat(now.get("items").size()).as(what).isLessThanOrEqualTo(Math.min(now.get("total").asInt(), now.get("size").asInt()));
            // 요약과 지원부문 목록은 거르기 전 시즌 전체의 것이다
            if (c[0] == null) {
                assertThat(now.get("questionSummary").get("total")).as(what).isEqualTo(whole.get("questionSummary").get("total"));
                assertThat(now.get("applyDivisions")).as(what).isEqualTo(whole.get("applyDivisions"));
            }
            // 거른 대로 나온다
            for (JsonNode item : now.get("items")) {
                if ("CHECK".equals(c[4])) {
                    assertThat(item.get("questionState").asText()).as(what).isEqualTo("CHECK");
                }
                if (c[3] != null && !((String) c[3]).trim().isEmpty()) {
                    assertThat(item.get("applyDivision").asText()).as(what).isEqualTo(((String) c[3]).trim());
                }
            }
        }
        assertThat(withRows).isGreaterThan(20).isLessThan(cases.size());

        // 화면 경로도 같은 것을 준다
        final String admin = login("E1001");
        ListParity.assertSameStable("화면 경로",
                () -> applicantService.list(null, null, "OPEN", null, "CHECK", Integer.valueOf(0), Integer.valueOf(10)),
                () -> apiGet(admin, ADMIN_BASE + "/applicants?applicantType=OPEN&questionState=CHECK&page=0&size=10").expect(200).json);
    }
}
