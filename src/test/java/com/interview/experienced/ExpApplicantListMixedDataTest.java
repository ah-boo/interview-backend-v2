package com.interview.experienced;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.fasterxml.jackson.databind.JsonNode;
import com.interview.support.ListParity;

/**
 * 관리자 > 경력 > 지원자 · 질문 목록("전체는 좁은 칸만, 보일 쪽만 자세히" 읽는다. ExpApplicantList)을 섞은 데이터에서 돌려 본다:
 * 매퍼의 SQL 이 조건마다 실제로 돈다.
 * 질문 묶음의 여러 상태(실패 · 다시 시도 · 만드는 중 · 개수 부족 · 대체 질문 · 묶음 없음)와 첨부파일의 여러 상태
 * (글자 적음 · 실패 · 받기 전 · 받기 실패 · 추출 중 · 파일 없음)를 섞고, 검색어 · 유형 · 상태 거르기 · 페이지를 바꾼다.
 * 옮길 때(2026-12-06)는 채용 전체를 통째로 읽어 만든 옛 응답과 한 글자도 다르지 않음을 여기서 견주었다. 옛 구현은 지웠다.
 */
class ExpApplicantListMixedDataTest extends ExpMixedDataSupport {

    @Autowired
    private ExperiencedApplicantService applicantService;

    @Test
    void listsApplicantsForEveryFilterAndPageOnMixedData() throws Exception {
        prepareMixedData();
        // 보이는 사본: 3(24일 전) · 4(17일 전) · 6(3일 전) · 9(18일 뒤) · 8(11일 뒤, 유형 없음). 바탕이 사본의 면접을 모두 끝낸 것으로 만들어 질문이 다 잠긴다.
        // 사본 9 는 방을 지워 시작 전으로 돌린다(잠기지 않은 지원자가 있어야 "확인 필요"가 나온다)
        jdbc.update("UPDATE EXPERIENCED_INTERVIEW_SESSION SET IS_DELETED = 'Y' WHERE INTERVIEW_ID LIKE '___90000009%'");
        // 질문 묶음의 상태를 섞는다(사본에만. 묶음 ID 는 EQS9 + 사본 번호 7자리 + 끝 번호. 만들지 못한 묶음은 "지금 쓰는 묶음"일 수 없다 — 설계의 CHECK)
        String firstAgent = " AND AGENT_ID = (SELECT MIN(AGENT_ID) FROM EXPERIENCED_QUESTION_SET WHERE DEFAULT_QUESTION_SET_ID IS NULL AND QUESTION_SET_ID LIKE 'EQS9%')";
        jdbc.update("UPDATE EXPERIENCED_QUESTION_SET SET GENERATION_RESULT = 'FAILED', FAILURE_REASON = '모델이 응답하지 않았습니다', ATTEMPT_COUNT = 3,"
                + " NEXT_ATTEMPT_AT = NULL, IS_CURRENT = 'N' WHERE DEFAULT_QUESTION_SET_ID IS NULL AND QUESTION_SET_ID LIKE 'EQS90000003%'");
        jdbc.update("UPDATE EXPERIENCED_QUESTION_SET SET GENERATION_RESULT = 'RUNNING', LAST_ATTEMPTED_AT = CURRENT_TIMESTAMP WHERE DEFAULT_QUESTION_SET_ID IS NULL AND QUESTION_SET_ID LIKE 'EQS90000003%'" + firstAgent);
        jdbc.update("UPDATE EXPERIENCED_QUESTION_SET SET GENERATION_RESULT = 'RETRY', FAILURE_REASON = '잠시 뒤 다시', ATTEMPT_COUNT = 1,"
                + " NEXT_ATTEMPT_AT = DATEADD(DAY, 1, CURRENT_TIMESTAMP), IS_CURRENT = 'N' WHERE DEFAULT_QUESTION_SET_ID IS NULL AND QUESTION_SET_ID LIKE 'EQS90000004%'");
        jdbc.update("UPDATE EXPERIENCED_QUESTION_SET SET GENERATION_RESULT = 'SHORT', FAILURE_REASON = '질문이 모자랍니다' WHERE DEFAULT_QUESTION_SET_ID IS NULL AND QUESTION_SET_ID LIKE 'EQS90000006%'");
        jdbc.update("UPDATE EXPERIENCED_QUESTION_SET SET IS_DELETED = 'Y' WHERE DEFAULT_QUESTION_SET_ID IS NULL AND QUESTION_SET_ID LIKE 'EQS90000006%'" + firstAgent);
        jdbc.update("UPDATE EXPERIENCED_QUESTION_SET SET GENERATION_RESULT = 'FALLBACK' WHERE DEFAULT_QUESTION_SET_ID IS NULL AND QUESTION_SET_ID LIKE 'EQS90000009%'");
        // 기본 묶음만 고친다(페르소나 묶음은 기본 묶음을 가리켜야 하고 목록 · 요약은 기본 묶음만 센다. 2026-12-15)
        // 사본 9 의 한 면접 종류: 지금 쓰는 묶음은 그대로 두고, 화면에서 다시 만들다 실패한 더 새 묶음을 더한다(지난 결과를 보여 주는 중 · 다시 만든 횟수 · 다시 만든 사람)
        jdbc.update("INSERT INTO EXPERIENCED_QUESTION_SET (QUESTION_SET_ID, APPLICANT_NUMBER, AGENT_ID, PRE_INTERVIEW_REPORT_ID, REGENERATION_SCOPE,"
                + " TARGET_QUESTION_COUNT, GENERATION_RESULT, ATTEMPT_COUNT, LAST_ATTEMPTED_AT, FAILURE_REASON, CREATION_CAUSE, IS_CURRENT,"
                + " IS_DELETED, CREATED_BY, CREATED_AT, UPDATED_BY, UPDATED_AT)"
                + " SELECT 'EQS90000098' || SUBSTR(QUESTION_SET_ID, 12), APPLICANT_NUMBER, AGENT_ID, PRE_INTERVIEW_REPORT_ID, 'ALL',"
                + " TARGET_QUESTION_COUNT, 'FAILED', 2, CURRENT_TIMESTAMP, '다시 만들지 못했습니다', 'MANUAL', 'N',"
                + " 'N', 'E1001', DATEADD(DAY, 1, CREATED_AT), 'E1001', CURRENT_TIMESTAMP"
                + " FROM EXPERIENCED_QUESTION_SET WHERE DEFAULT_QUESTION_SET_ID IS NULL AND QUESTION_SET_ID LIKE 'EQS90000009%' AND IS_CURRENT = 'Y'" + firstAgent);
        // 첨부파일의 상태를 섞는다(사본에만. 지원자 번호가 ~k 로 끝난다)
        jdbc.update("UPDATE EXPERIENCED_APPLICANT_ATTACHMENT SET EXTRACTION_STATUS = 'LOW', FAILURE_REASON = '글자가 적습니다' WHERE APPLICANT_NUMBER LIKE '%~3'"
                + " AND SEQUENCE_NUMBER = 1");
        jdbc.update("UPDATE EXPERIENCED_APPLICANT_ATTACHMENT SET EXTRACTION_STATUS = 'RUNNING' WHERE APPLICANT_NUMBER LIKE '%~4' AND SEQUENCE_NUMBER = 1");
        jdbc.update("UPDATE EXPERIENCED_APPLICANT_ATTACHMENT SET IS_DELETED = 'Y' WHERE APPLICANT_NUMBER LIKE '%~6'");
        jdbc.update("UPDATE EXPERIENCED_APPLICANT_ATTACHMENT SET EXTRACTION_STATUS = 'WAITING', EXTRACTION_METHOD = NULL WHERE APPLICANT_NUMBER LIKE '%~8'"
                + " AND SEQUENCE_NUMBER = 1");
        jdbc.update("UPDATE EXPERIENCED_APPLICANT_ATTACHMENT SET EXTRACTION_STATUS = 'FAILED', FAILURE_REASON = '열 수 없는 파일입니다', EXTRACTED_TEXT = NULL"
                + " WHERE APPLICANT_NUMBER LIKE '%~8' AND SEQUENCE_NUMBER = 2");
        jdbc.update("UPDATE EXPERIENCED_APPLICANT_ATTACHMENT SET EXTRACTION_STATUS = 'DOWNLOAD_FAILED', FAILURE_REASON = '받지 못했습니다', EXTRACTION_METHOD = NULL"
                + " WHERE APPLICANT_NUMBER LIKE '%~9' AND SEQUENCE_NUMBER = 1");
        // 숨기는 지원자(사본 2)의 잘못 추출된 파일은 건수에 들어가지 않는다
        jdbc.update("UPDATE EXPERIENCED_APPLICANT_ATTACHMENT SET EXTRACTION_STATUS = 'FAILED', FAILURE_REASON = '지난 면접' WHERE APPLICANT_NUMBER LIKE '%~2'");

        JsonNode whole = applicantService.list(null, null, null, null, null, Integer.valueOf(0), Integer.valueOf(100000));
        assertThat(whole.get("total").asInt()).isGreaterThan(50);
        // 여러 상태가 실제로 들어 있다
        JsonNode qs = whole.get("questionSummary");
        assertThat(qs.get("total").asInt()).isEqualTo(whole.get("total").asInt());
        assertThat(qs.get("ok").asInt()).isGreaterThan(0);
        assertThat(qs.get("check").asInt()).isGreaterThan(0);
        assertThat(qs.get("running").asInt()).isGreaterThan(0);
        assertThat(qs.get("locked").asInt()).isGreaterThan(0);
        for (String st : new String[] { "OK", "SHORT", "FALLBACK", "FAILED", "NONE", "RUNNING", "RETRY" }) {
            assertThat(qs.get("byStatus").get(st).asInt()).as(st).isGreaterThan(0);
        }
        JsonNode fs = whole.get("attachmentSummary");
        assertThat(fs.get("total").asInt()).isGreaterThan(50);
        for (String st : new String[] { "OK", "LOW", "FAILED", "RUNNING" }) {
            assertThat(fs.get("byStatus").get(st).asInt()).as(st).isGreaterThan(0);
        }
        assertThat(fs.get("noFile").asInt()).isGreaterThan(0);
        assertThat(fs.get("running").asInt()).isGreaterThan(0);
        assertThat(fs.get("check").asInt()).isGreaterThan(0);
        assertThat(fs.get("lockedIssues").asInt()).isGreaterThan(0);
        assertThat(whole.get("checkCount").asInt()).isGreaterThan(0);

        // 검색어 · 유형으로 쓸 값(첫 줄에서)
        JsonNode first = whole.get("items").get(0);
        String name = first.get("name").asText();
        String id = whole.get("items").get(whole.get("items").size() / 2).get("applicantId").asText();
        String type = "";
        for (JsonNode item : whole.get("items")) {
            if (type.isEmpty()) {
                type = item.get("applicantType").asText();
            }
        }
        assertThat(name).isNotEmpty();
        assertThat(type).isNotEmpty();

        // q, applicantType, questionState, needsCheck, page, size
        List<Object[]> cases = new ArrayList<Object[]>();
        cases.add(new Object[] { null, null, null, null, null, null });
        cases.add(new Object[] { "", "", "", "", Integer.valueOf(0), Integer.valueOf(100000) });
        for (String t : new String[] { type, " " + type + " ", "NONE", "없는유형" }) {
            cases.add(new Object[] { null, t, null, null, null, null });
            cases.add(new Object[] { null, t, "CHECK", null, Integer.valueOf(0), Integer.valueOf(7) });
            cases.add(new Object[] { null, t, null, "Y", Integer.valueOf(2), Integer.valueOf(7) });
        }
        for (String q : new String[] { name.substring(0, 1), " " + name + " ", id.toUpperCase(), id.toLowerCase().substring(3), "~1", "~8", "%", "_", "없는이름" }) {
            cases.add(new Object[] { q, null, null, null, null, null });
            cases.add(new Object[] { q, null, "CHECK", null, Integer.valueOf(0), Integer.valueOf(5) });
            cases.add(new Object[] { q, type, null, "Y", Integer.valueOf(0), Integer.valueOf(5) });
        }
        for (String state : new String[] { "CHECK", "OK", "RUNNING", " CHECK " }) {
            cases.add(new Object[] { null, null, state, null, null, null });
            cases.add(new Object[] { null, null, state, "Y", Integer.valueOf(0), Integer.valueOf(100000) });
        }
        for (String needs : new String[] { "Y", "N", "y" }) {
            cases.add(new Object[] { null, null, null, needs, Integer.valueOf(0), Integer.valueOf(100000) });
        }
        // 페이지(0부터 센다): 셋째 쪽, 마지막 쪽 근처, 넘친 쪽, 크기 0 · 음수
        cases.add(new Object[] { null, null, null, null, Integer.valueOf(2), Integer.valueOf(20) });
        cases.add(new Object[] { null, null, null, null, Integer.valueOf(4), Integer.valueOf(20) });
        cases.add(new Object[] { null, null, null, null, Integer.valueOf(999), Integer.valueOf(20) });
        cases.add(new Object[] { null, null, null, null, Integer.valueOf(0), Integer.valueOf(0) });
        cases.add(new Object[] { null, null, null, null, Integer.valueOf(-1), Integer.valueOf(-5) });

        int withRows = 0;
        for (Object[] c : cases) {
            String what = "경력 지원자 목록 q=[" + c[0] + "] type=[" + c[1] + "] questionState=[" + c[2] + "] needsCheck=[" + c[3] + "] page=" + c[4] + " size="
                    + c[5];
            JsonNode now = applicantService.list((String) c[0], (String) c[1], (String) c[2], (String) c[3], null, (Integer) c[4], (Integer) c[5]);
            withRows += now.get("items").size() > 0 ? 1 : 0;
            // 거른 건수는 전체를 넘지 않고, 한 쪽의 줄 수는 건수와 쪽 크기를 넘지 않는다
            assertThat(now.get("total").asInt()).as(what).isLessThanOrEqualTo(whole.get("total").asInt());
            assertThat(now.get("items").size()).as(what).isLessThanOrEqualTo(Math.min(now.get("total").asInt(), now.get("size").asInt()));
            // 요약은 거르기 전 전체의 것이다(뒤에서 도는 작업기가 상태를 바꿀 수 있어 전체 수만 본다)
            assertThat(now.get("questionSummary").get("total")).as(what).isEqualTo(whole.get("questionSummary").get("total"));
            for (JsonNode item : now.get("items")) {
                if ("CHECK".equals(c[2])) {
                    assertThat(item.get("questionState").asText()).as(what).isEqualTo("CHECK");
                }
            }
        }
        assertThat(withRows).isGreaterThan(20).isLessThan(cases.size());

        // 화면 경로도 같은 것을 준다
        String admin = login("E1001");
        final String pickedType = type;
        ListParity.assertSameStable("화면 경로", () -> applicantService.list(null, pickedType, null, "Y", null, Integer.valueOf(0), Integer.valueOf(10)),
                () -> apiGet(admin, ADMIN_BASE + "/applicants?applicantType=" + pickedType + "&needsCheck=Y&page=0&size=10").expect(200).json);
    }
}
