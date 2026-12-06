package com.interview.newgrad;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.JdbcTemplate;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.auth.CurrentUser;
import com.interview.common.Times;
import com.interview.support.ApiTestSupport;
import com.interview.support.DataMultiplier;
import com.interview.support.ListParity;
import com.interview.user.UserRole;

/**
 * 견주기(계획 6단계): 면접위원의 내 신입 조 목록을 조회 매퍼로 읽은 것(NewGradMyGroupList)이
 * 시즌마다 일정과 지원자를 통째로 읽어 만든 옛 응답(NewGradMyService.groupsBySnapshot)과 한 글자도 다르지 않다.
 * 진행 중인 시즌 둘(기본 시즌 + 새 시즌)에 조를 만들고 불린 뒤, 날짜 없는 조 · 지난 조 · 지운 조 · 지운 면접위원 줄 · 지운 지원자 ·
 * 기본사항이 없는 지원자 · 지원자 표에 없는 접수번호 · 지운 지원자 일정을 섞어 본다.
 */
class NewGradMyGroupListParityTest extends ApiTestSupport {

    private static final String ADMIN_BASE = "/api/v1/new-grad";

    @Autowired
    private NewGradStore rowStore;
    @Autowired
    private NewGradSeasons rowSeasons;
    @Autowired
    private NewGradMyService myService;
    @Autowired
    private NewGradMyGroupList newList;
    @Autowired
    private DataMultiplier multiplier;
    @Autowired
    private JdbcTemplate jdbc;
    private Map<String, List<ObjectNode>> rowsBefore;

    @BeforeEach
    void setAsideApplicantRows() {
        rowsBefore = NewGradTestRows.setAside(rowStore, rowSeasons);
    }

    @AfterEach
    void putApplicantRowsBack() {
        multiplier.removeCopies();
        NewGradTestRows.putBack(rowStore, rowSeasons, rowsBefore);
    }

    @Test
    void mapperGroupsEqualSnapshotGroupsForEveryInterviewer() throws Exception {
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
        final String season = api(HttpMethod.POST, admin, ADMIN_BASE + "/seasons", body.toString()).expect(201).json.get("id").asText();
        try {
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
            multiplier.multiplyNewGrad(9);
            jdbc.update("UPDATE NEW_GRAD_INTERVIEWER_GROUP SET INTERVIEW_AT = NULL WHERE GROUP_CODE LIKE '%~2'");
            jdbc.update("UPDATE NEW_GRAD_INTERVIEWER_GROUP SET INTERVIEW_AT = DATEADD(DAY, -20, INTERVIEW_AT) WHERE GROUP_CODE LIKE '%~3'");
            jdbc.update("UPDATE NEW_GRAD_INTERVIEWER_GROUP SET IS_DELETED = 'Y' WHERE GROUP_CODE LIKE '%~4'");
            jdbc.update("UPDATE NEW_GRAD_INTERVIEWER_SCHEDULE SET IS_DELETED = 'Y' WHERE GROUP_CODE LIKE '%~5' AND EMPLOYEE_NUMBER = 'E1003'");
            jdbc.update("UPDATE NEW_GRAD_APPLICANT SET IS_DELETED = 'Y' WHERE APPLICANT_NUMBER LIKE '%~6'");
            jdbc.update("UPDATE NEW_GRAD_APPLICANT_BASIC SET IS_DELETED = 'Y' WHERE APPLICANT_NUMBER LIKE '%~7'");
            jdbc.update("UPDATE NEW_GRAD_APPLICANT_SCHEDULE SET IS_DELETED = 'Y' WHERE APPLICANT_NUMBER LIKE '%0001~8'");
            jdbc.update("UPDATE NEW_GRAD_INTERVIEWER_GROUP SET INTERVIEW_AT = DATEADD(DAY, 1, INTERVIEW_AT) WHERE GROUP_CODE LIKE '%~9'");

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
        } finally {
            multiplier.removeCopies();
            api(HttpMethod.DELETE, admin, ADMIN_BASE + "/seasons/" + season, null);
        }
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
