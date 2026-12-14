package com.interview.newgrad;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.JdbcTemplate;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.common.Times;
import com.interview.support.ApiTestSupport;
import com.interview.support.DataMultiplier;

/**
 * 신입 목록을 섞은 데이터에서 돌려 보는 테스트의 공통 바탕: 진행 중인 시즌 둘(기본 시즌 + 새 시즌)에 조를 만들고 불린 뒤 여러 경우를 섞는다(계획 3절).
 * 섞는 것(사본에만): 날짜 없는 조 · 지난 조 · 지운 조 · 지운 면접위원 줄 · 지운 지원자 · 기본사항이 없는 지원자 · 지운 지원자 일정.
 * 원본에는 지원자 표에 없는 접수번호(파일의 이름만 있다)와 숫자가 든 조 코드(A2 · A10)가 있다. 끝나면 사본과 새 시즌을 지운다.
 */
abstract class NewGradMixedDataSupport extends ApiTestSupport {

    protected static final String ADMIN_BASE = "/api/v1/new-grad";

    @Autowired
    protected NewGradStore rowStore;
    @Autowired
    protected NewGradSeasons rowSeasons;
    @Autowired
    protected DataMultiplier multiplier;
    @Autowired
    protected JdbcTemplate jdbc;
    private Map<String, List<ObjectNode>> rowsBefore;
    /** 둘째 시즌의 ID({@link #prepareMixedSchedule} 뒤에 있다). */
    protected String season;

    @BeforeEach
    void setAsideApplicantRows() {
        rowsBefore = NewGradTestRows.setAside(rowStore, rowSeasons);
    }

    @AfterEach
    void removeCopiesAndSeason() throws Exception {
        multiplier.removeCopies();
        if (season != null) {
            api(HttpMethod.DELETE, login("E1001"), ADMIN_BASE + "/seasons/" + season, null);
        }
        NewGradTestRows.putBack(rowStore, rowSeasons, rowsBefore);
    }

    /** 불리기 전에 원본에 더 만들 것(질문 만들기 같은 것). 여기서 만든 줄도 함께 복제된다. */
    protected void beforeMultiply(String admin) throws Exception {
    }

    protected static byte[] xlsx(String[] headers, String[][] rows) throws Exception {
        return sheet(headers, rows);
    }

    /** 시즌 둘에 조와 지원자를 만들고 불려 섞는다. */
    protected void prepareMixedSchedule() throws Exception {
        final String admin = login("E1001");
        String past = Times.today().minusDays(2).toString();
        String soon = Times.today().plusDays(5).toString();
        String later = Times.today().plusDays(9).toString();
        String[] seatHeaders = { "번호", "이름", "접수번호", "부문", "직군", "전공계열", "평가위원조", "평가조", "면접일자", "시간" };
        String[] memberHeaders = { "번호", "평가위원조", "평가위원번호", "평가위원아이디", "구분", "사번", "이름", "회사명", "부서명", "녹스아이디" };
        String[] applicantHeaders = { "applicant_no", "name", "applicant_type", "apply_division", "job_category", "major_field", "final_education" };

        // 기본 시즌: 조 A2 · A10(코드의 숫자 순서를 본다) · 지난 조 P1. PG-0005 는 지원자 표에 없다(파일의 이름만 있다)
        uploadTo(admin, ADMIN_BASE + "/schedule-files", "일정_지원자.xlsx", sheet(seatHeaders,
                new String[][] { { "1", "견주기둘", "PG-0002", "부문값", "회로설계", "전기전자", "A2", "2", soon, "오전" },
                        { "2", "견주기하나", "PG-0001", "부문값", "회로설계", "전기전자", "A2", "1", soon, "오전" },
                        { "3", "견주기셋", "PG-0003", "부문값", "회로설계", "전기전자", "A10", "1", soon, "오후" },
                        { "4", "견주기넷", "PG-0004", "부문값", "회로설계", "전기전자", "P1", "1", past, "오전" },
                        { "5", "파일이름만", "PG-0005", "부문값", "회로설계", "전기전자", "A2", "3", soon, "오전" } }),
                "kind", "APPLICANT").expect(200);
        uploadTo(admin, ADMIN_BASE + "/schedule-files", "일정_면접위원.xlsx", sheet(memberHeaders,
                new String[][] { { "1", "A2", "1", "A2-1", "", "E1003", "이하린", "가상회사", "HW설계팀", "" },
                        { "2", "A2", "2", "A2-2", "", "E1002", "박준호", "가상회사", "SW개발1팀", "" },
                        { "3", "A10", "1", "A10-1", "", "E1002", "박준호", "가상회사", "SW개발1팀", "" },
                        { "4", "P1", "1", "P1-1", "", "E1002", "박준호", "가상회사", "SW개발1팀", "" },
                        { "5", "P1", "2", "P1-2", "", "T9101", "견본", "가상회사", "견본부서", "" } }),
                "kind", "INTERVIEWER").expect(200);
        uploadTo(admin, ADMIN_BASE + "/applicant-files", "기본사항.xlsx", sheet(applicantHeaders,
                new String[][] { { "PG-0001", "견주기하나", "OPEN", "가상사업부", "회로설계", "전기전자", "학사" },
                        { "PG-0002", "견주기둘", "OPEN", "가상사업부", "공정", "화학", "석사" },
                        { "PG-0003", "견주기셋", "OPEN", "가상사업부", "회로설계", "전기전자", "학사" },
                        { "PG-0004", "견주기넷", "OPEN", "가상사업부", "회로설계", "전기전자", "학사" } }),
                "table", "applicant").expect(200);

        // 둘째 시즌: 같은 조 코드가 직무 면접과 인성 면접에 따로 있다(같은 날 · 더 늦은 날)
        ObjectNode body = objectMapper.createObjectNode();
        body.put("name", "내 조 견주기 시즌 " + System.nanoTime());
        body.put("year", 2027);
        body.put("half", "H1");
        body.put("applicantType", "OPEN");
        season = api(HttpMethod.POST, admin, ADMIN_BASE + "/seasons", body.toString()).expect(201).json.get("id").asText();
        String adminSeason = ADMIN_BASE + "/seasons/" + season;
        uploadTo(admin, adminSeason + "/schedule-files?interviewType=JOB", "직무_지원자.xlsx", sheet(seatHeaders,
                new String[][] { { "1", "시즌둘하나", "QG-0001", "부문값", "회로설계", "전기전자", "A2", "1", soon, "오전" },
                        { "2", "시즌둘둘", "QG-0002", "부문값", "회로설계", "전기전자", "B1", "1", later, "오전" } }),
                "kind", "APPLICANT").expect(200);
        uploadTo(admin, adminSeason + "/schedule-files?interviewType=JOB", "직무_면접위원.xlsx", sheet(memberHeaders,
                new String[][] { { "1", "A2", "1", "A2-1", "", "E1003", "이하린", "가상회사", "HW설계팀", "" },
                        { "2", "B1", "1", "B1-1", "", "E1002", "박준호", "가상회사", "SW개발1팀", "" },
                        { "3", "B1", "2", "B1-2", "", "E1003", "이하린", "가상회사", "HW설계팀", "" } }),
                "kind", "INTERVIEWER").expect(200);
        uploadTo(admin, adminSeason + "/schedule-files?interviewType=PERSONALITY", "인성_지원자.xlsx", sheet(seatHeaders,
                new String[][] { { "1", "시즌둘하나", "QG-0001", "부문값", "회로설계", "전기전자", "A2", "1", soon, "오후" } }), "kind", "APPLICANT")
                        .expect(200);
        uploadTo(admin, adminSeason + "/schedule-files?interviewType=PERSONALITY", "인성_면접위원.xlsx", sheet(memberHeaders,
                new String[][] { { "1", "A2", "1", "A2-1", "", "E1002", "박준호", "가상회사", "SW개발1팀", "" },
                        { "2", "A2", "2", "A2-2", "", "E1003", "이하린", "가상회사", "HW설계팀", "" } }),
                "kind", "INTERVIEWER").expect(200);
        uploadTo(admin, adminSeason + "/applicant-files", "기본사항.xlsx", sheet(applicantHeaders,
                new String[][] { { "QG-0001", "시즌둘하나", "OPEN", "가상사업부", "회로설계", "전기전자", "학사" },
                        { "QG-0002", "시즌둘둘", "OPEN", "가상사업부", "회로설계", "전기전자", "학사" } }),
                "table", "applicant").expect(200);

        // 불리고 섞는다(사본에만: 조 코드 · 접수번호가 ~k 로 끝난다)
        beforeMultiply(admin);
        multiplier.multiplyNewGrad(9);
        jdbc.update("UPDATE NEW_GRAD_INTERVIEWER_GROUP SET INTERVIEW_AT = NULL WHERE GROUP_CODE LIKE '%~2'");
        jdbc.update("UPDATE NEW_GRAD_INTERVIEWER_GROUP SET INTERVIEW_AT = DATEADD(DAY, -20, INTERVIEW_AT) WHERE GROUP_CODE LIKE '%~3'");
        jdbc.update("UPDATE NEW_GRAD_INTERVIEWER_GROUP SET IS_DELETED = 'Y' WHERE GROUP_CODE LIKE '%~4'");
        jdbc.update("UPDATE NEW_GRAD_INTERVIEWER_SCHEDULE SET IS_DELETED = 'Y' WHERE GROUP_CODE LIKE '%~5' AND EMPLOYEE_NUMBER = 'E1003'");
        jdbc.update("UPDATE NEW_GRAD_APPLICANT SET IS_DELETED = 'Y' WHERE APPLICANT_NUMBER LIKE '%~6'");
        jdbc.update("UPDATE NEW_GRAD_APPLICANT_BASIC SET IS_DELETED = 'Y' WHERE APPLICANT_NUMBER LIKE '%~7'");
        jdbc.update("UPDATE NEW_GRAD_APPLICANT_SCHEDULE SET IS_DELETED = 'Y' WHERE APPLICANT_NUMBER LIKE '%0001~8'");
        jdbc.update("UPDATE NEW_GRAD_INTERVIEWER_GROUP SET INTERVIEW_AT = DATEADD(DAY, 1, INTERVIEW_AT) WHERE GROUP_CODE LIKE '%~9'");
    }

    private static byte[] sheet(String[] headers, String[][] rows) throws Exception {
        try (org.apache.poi.xssf.usermodel.XSSFWorkbook wb = new org.apache.poi.xssf.usermodel.XSSFWorkbook();
                java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream()) {
            org.apache.poi.ss.usermodel.Sheet sheet = wb.createSheet("Sheet1");
            org.apache.poi.ss.usermodel.Row header = sheet.createRow(0);
            for (int i = 0; i < headers.length; i++) {
                header.createCell(i).setCellValue(headers[i]);
            }
            for (int r = 0; r < rows.length; r++) {
                org.apache.poi.ss.usermodel.Row row = sheet.createRow(r + 1);
                for (int i = 0; i < rows[r].length; i++) {
                    row.createCell(i).setCellValue(rows[r][i]);
                }
            }
            wb.write(out);
            return out.toByteArray();
        }
    }
}
