package com.interview.newgrad;

import com.fasterxml.jackson.databind.node.ObjectNode;
import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;

import com.fasterxml.jackson.databind.JsonNode;
import com.interview.common.Times;
import com.interview.support.ApiTestSupport;

/**
 * 신입 면접 일정 파일(지원자 일정, 면접위원)을 유형(공채 · 인턴 · 장학생)을 골라 올릴 때: 그 유형의 줄만 바뀌고 다른 유형의 줄은 그대로다.
 * 올린 파일은 종류마다 하나라 다른 테스트와 같은 줄을 본다. 그래서 테스트마다 시작할 때 이 테스트가 올리는 세 종류(기본사항, 일정 두 가지)의
 * 저장된 줄을 따로 들어 두고 비운 뒤, 끝날 때 들어 둔 것으로 되돌린다(NewGradUploadByTypeTest 와 같은 방식).
 */
class NewGradScheduleUploadByTypeTest extends ApiTestSupport {

    private static final String BASE = "/api/v1/new-grad";
    private static final String[] BASIC = { "접수번호", "이름", "유형" };
    private static final String[] APPLICANTS = { "접수번호", "이름", "평가위원조", "평가조", "면접일자" };
    private static final String[] MEMBERS = { "평가위원조", "평가위원번호", "사번", "이름" };

    private String day;

    @Autowired
    private NewGradStore rowStore;
    @Autowired
    private NewGradSeasons rowSeasons;
    private Map<String, List<ObjectNode>> rowsBefore;

    @BeforeEach
    void setAsideStoredFiles() {
        rowsBefore = NewGradTestRows.setAside(rowStore, rowSeasons);
        day = Times.today().plusDays(6).toString();
    }

    @AfterEach
    void putStoredFilesBack() {
        NewGradTestRows.putBack(rowStore, rowSeasons, rowsBefore);
    }

    @Test
    void uploadingScheduleFilesForOneTypeKeepsTheOtherTypes() throws Exception {
        String admin = login("E1001");
        seed(admin);

        // 인턴의 지원자 일정만 다시 올린다: 인턴 지원자가 새 조(SB2)로 가고 공채의 줄은 그대로다
        JsonNode up = upload(admin, "APPLICANT", "INTERN", APPLICANTS, new String[][] { { "SY-2001", "인턴하나", "SB2", "1", day } }).expect(200).json;
        assertThat(up.get("applicantType").asText()).isEqualTo("INTERN");
        assertThat(up.get("keptOtherRows").asInt()).isEqualTo(2);
        assertThat(up.get("rows").asInt()).isEqualTo(3);
        assertThat(applicantsOf(admin, "SA1")).containsExactlyInAnyOrder("SY-1001", "SY-1002");
        assertThat(applicantsOf(admin, "SB2")).containsExactly("SY-2001");
        assertThat(applicantsOf(admin, "SB1")).isEmpty();

        // 인턴의 면접위원만 올린다: 공채 조(SA1)의 면접위원은 그대로다. 지원자가 없는 조(SB1)의 줄도 건드리지 않는다
        JsonNode members = upload(admin, "INTERVIEWER", "INTERN", MEMBERS, new String[][] { { "SB2", "1", "E1003", "이하린" } }).expect(200).json;
        assertThat(members.get("applicantType").asText()).isEqualTo("INTERN");
        assertThat(members.get("keptOtherRows").asInt()).isEqualTo(2);
        assertThat(members.get("rows").asInt()).isEqualTo(3);
        assertThat(membersOf(admin, "SA1")).containsExactly("E1002");
        assertThat(membersOf(admin, "SB2")).containsExactly("E1003");

        // 인턴의 면접위원을 다시 올리면 인턴 조의 줄만 바뀐다
        JsonNode again = upload(admin, "INTERVIEWER", "INTERN", MEMBERS, new String[][] { { "SB2", "1", "E1002", "박준호" }, { "SB2", "2", "E1003", "이하린" } })
                .expect(200).json;
        assertThat(again.get("keptOtherRows").asInt()).isEqualTo(2);
        assertThat(membersOf(admin, "SB2")).containsExactlyInAnyOrder("E1002", "E1003");
        assertThat(membersOf(admin, "SA1")).containsExactly("E1002");
    }

    @Test
    void scheduleFileOfAnotherTypeIsRejected() throws Exception {
        String admin = login("E1001");
        seed(admin);

        JsonNode body = upload(admin, "APPLICANT", "INTERN", APPLICANTS,
                new String[][] { { "SY-2001", "인턴하나", "SB1", "1", day }, { "SY-1001", "공채하나", "SB1", "2", day } }).expect(400).json;
        assertThat(body.get("code").asText()).isEqualTo("APPLICANT_TYPE_MISMATCH");
        assertThat(body.get("message").asText()).contains("인턴").contains("3행").contains("SY-1001").contains("공채").contains("전체");

        JsonNode members = upload(admin, "INTERVIEWER", "INTERN", MEMBERS, new String[][] { { "SA1", "1", "E1003", "이하린" } }).expect(400).json;
        assertThat(members.get("code").asText()).isEqualTo("APPLICANT_TYPE_MISMATCH");
        assertThat(members.get("message").asText()).contains("SA1").contains("공채");

        JsonNode unknown = upload(admin, "INTERVIEWER", "ELSE", MEMBERS, new String[][] { { "SB1", "1", "E1003", "이하린" } }).expect(400).json;
        assertThat(unknown.get("code").asText()).isEqualTo("APPLICANT_TYPE_INVALID");

        // 거절되면 아무것도 바뀌지 않는다
        assertThat(applicantsOf(admin, "SA1")).containsExactlyInAnyOrder("SY-1001", "SY-1002");
        assertThat(applicantsOf(admin, "SB1")).containsExactly("SY-2001");
        assertThat(membersOf(admin, "SA1")).containsExactly("E1002");
    }

    @Test
    void uploadWithoutTypeReplacesOnlyTheTypesInTheFile() throws Exception {
        String admin = login("E1001");
        seed(admin);
        // 유형을 주지 않으면 파일에 든 지원자의 유형(여기서는 인턴)만 바꾼다: 공채의 줄은 그대로다
        JsonNode up = upload(admin, "APPLICANT", null, APPLICANTS, new String[][] { { "SY-2001", "인턴하나", "SB2", "1", day } }).expect(200).json;
        assertThat(up.get("applicantType").isNull()).isTrue();
        assertThat(up.get("applicantTypes").toString()).contains("INTERN").doesNotContain("OPEN");
        assertThat(up.get("keptOtherRows").asInt()).isEqualTo(2);
        assertThat(up.get("rows").asInt()).isEqualTo(3);
        assertThat(applicantsOf(admin, "SA1")).containsExactlyInAnyOrder("SY-1001", "SY-1002");
        assertThat(applicantsOf(admin, "SB2")).containsExactly("SY-2001");
    }

    /**
     * 조 고치기: 조마다의 수정일(updatedAt)로 그 사이에 다른 사람이 고쳤는지 본다(API 명세 10장. 2026-12-06 version 을 없앰).
     * 지원자를 데려오는 조는 sourceUpdatedAt 으로 그 조의 수정일도 본다. 먼저 저장한 사람의 것이 남는다.
     */
    @Test
    void savingAGroupWithAnOldUpdatedAtIsRejected() throws Exception {
        String admin = login("E1001");
        seed(admin);
        JsonNode read = apiGet(admin, BASE + "/schedule").expect(200).json;
        assertThat(read.has("version")).as("version 은 없앴다").isFalse();
        String a1 = group(admin, "SA1").get("updatedAt").asText();
        String b1 = group(admin, "SB1").get("updatedAt").asText();
        assertThat(a1).isNotEmpty();

        // 두 사람이 같은 화면을 보고 있다. 첫 사람이 SA1 의 순번을 바꾼다: SA1 의 수정일 · 고친 사람이 바뀐다
        JsonNode saved = api(HttpMethod.PUT, admin, BASE + "/schedule/groups/SA1",
                "{\"updatedAt\":\"" + a1 + "\",\"interviewers\":[{\"employeeNo\":\"E1002\"}],\"applicants\":[\"SY-1002\",\"SY-1001\"]}").expect(200).json;
        String a2 = saved.get("updatedAt").asText();
        assertThat(a2).isNotEqualTo(a1);
        assertThat(saved.get("updatedBy").asText()).isEqualTo("김서연");
        assertThat(group(admin, "SB1").get("updatedAt").asText()).as("다른 조의 수정일은 그대로").isEqualTo(b1);

        // 둘째 사람이 옛 수정일로 SA1 을 고치려 한다: 거절되고 아무것도 바뀌지 않는다
        JsonNode stale = api(HttpMethod.PUT, admin, BASE + "/schedule/groups/SA1",
                "{\"updatedAt\":\"" + a1 + "\",\"interviewers\":[],\"applicants\":[]}").expect(409).json;
        assertThat(stale.get("code").asText()).isEqualTo("SCHEDULE_CHANGED");
        assertThat(stale.get("message").asText()).isEqualTo("다른 사람이 먼저 고쳤습니다. 다시 읽어 주세요.");
        assertThat(applicantsOf(admin, "SA1")).containsExactly("SY-1002", "SY-1001");
        assertThat(membersOf(admin, "SA1")).containsExactly("E1002");

        // SB1 은 아무도 고치지 않았으니 둘째 사람이 읽은 수정일로 고칠 수 있다(조마다 따로 본다)
        String b2 = api(HttpMethod.PUT, admin, BASE + "/schedule/groups/SB1",
                "{\"updatedAt\":\"" + b1 + "\",\"interviewers\":[{\"employeeNo\":\"E1003\"}],\"applicants\":[\"SY-2001\"]}").expect(200).json.get("updatedAt")
                .asText();

        // SA1 의 지원자를 SB1 로 데려온다: 데려오는 조(SA1)의 수정일이 옛것이면 거절
        String move = "\"interviewers\":[{\"employeeNo\":\"E1003\"}],\"applicants\":[\"SY-2001\",\"SY-1001\"]";
        assertThat(api(HttpMethod.PUT, admin, BASE + "/schedule/groups/SB1",
                "{\"updatedAt\":\"" + b2 + "\",\"sourceUpdatedAt\":{\"SA1\":\"" + a1 + "\"}," + move + "}").expect(409).json.get("code").asText())
                .isEqualTo("SCHEDULE_CHANGED");
        assertThat(api(HttpMethod.PUT, admin, BASE + "/schedule/groups/SB1", "{\"updatedAt\":\"" + b2 + "\"," + move + "}").expect(409).json.get("code")
                .asText()).as("데려오는 조의 수정일을 보내지 않음").isEqualTo("SCHEDULE_CHANGED");
        assertThat(applicantsOf(admin, "SB1")).containsExactly("SY-2001");
        // 지금의 수정일이면 된다. 데려온 조의 수정일도 바뀐다
        api(HttpMethod.PUT, admin, BASE + "/schedule/groups/SB1", "{\"updatedAt\":\"" + b2 + "\",\"sourceUpdatedAt\":{\"SA1\":\"" + a2 + "\"}," + move + "}")
                .expect(200);
        assertThat(applicantsOf(admin, "SB1")).containsExactly("SY-2001", "SY-1001");
        assertThat(applicantsOf(admin, "SA1")).containsExactly("SY-1002");
        String a3 = group(admin, "SA1").get("updatedAt").asText();
        assertThat(a3).isNotEqualTo(a2);

        // updatedAt 을 보내지 않으면 견주지 않는다(앞 판의 화면)
        api(HttpMethod.PUT, admin, BASE + "/schedule/groups/SA1", "{\"interviewers\":[{\"employeeNo\":\"E1002\"}],\"applicants\":[\"SY-1002\"]}").expect(200);

        // 일정 파일을 올려 그 조의 줄이 바뀌면 그 조의 수정일도 바뀐다
        String before = group(admin, "SA1").get("updatedAt").asText();
        upload(admin, "INTERVIEWER", null, MEMBERS, new String[][] { { "SA1", "1", "E1003", "이하린" } }).expect(200);
        assertThat(group(admin, "SA1").get("updatedAt").asText()).isNotEqualTo(before);
    }

    // ---- 도우미 ----

    /** 기본사항(공채 둘, 인턴 하나)과 일정 두 파일(공채 조 SA1, 인턴 조 SB1)을 유형 없이 올린다. */
    private void seed(String admin) throws Exception {
        uploadTo(admin, BASE + "/applicant-files", "기본사항.xlsx",
                sheet(BASIC, new String[][] { { "SY-1001", "공채하나", "공채" }, { "SY-1002", "공채둘", "공채" }, { "SY-2001", "인턴하나", "인턴" } }), "table",
                "applicant").expect(200);
        upload(admin, "APPLICANT", null, APPLICANTS, new String[][] { { "SY-1001", "공채하나", "SA1", "1", day }, { "SY-1002", "공채둘", "SA1", "2", day },
                { "SY-2001", "인턴하나", "SB1", "1", day } }).expect(200);
        upload(admin, "INTERVIEWER", null, MEMBERS, new String[][] { { "SA1", "1", "E1002", "박준호" }, { "SB1", "1", "E1003", "이하린" } }).expect(200);
    }

    /** applicantType 이 null 이면 인자를 보내지 않는다. */
    private Result upload(String token, String kind, String applicantType, String[] headers, String[][] rows) throws Exception {
        return uploadTo(token, BASE + "/schedule-files" + (applicantType == null ? "" : "?applicantType=" + applicantType), "일정.xlsx",
                sheet(headers, rows), "kind", kind);
    }

    /** 일정 응답에서 그 조. 없으면 null. */
    private JsonNode group(String token, String groupCode) throws Exception {
        for (JsonNode g : apiGet(token, BASE + "/schedule").expect(200).json.get("items")) {
            if (groupCode.equals(g.get("groupCode").asText())) {
                return g;
            }
        }
        return null;
    }

    private List<String> applicantsOf(String token, String groupCode) throws Exception {
        return valuesOf(token, groupCode, "applicants", "applicantNo");
    }

    private List<String> membersOf(String token, String groupCode) throws Exception {
        return valuesOf(token, groupCode, "interviewers", "employeeNo");
    }

    private List<String> valuesOf(String token, String groupCode, String list, String field) throws Exception {
        List<String> out = new ArrayList<String>();
        for (JsonNode g : apiGet(token, BASE + "/schedule").expect(200).json.get("items")) {
            if (groupCode.equals(g.get("groupCode").asText())) {
                for (JsonNode x : g.get(list)) {
                    out.add(x.get(field).asText());
                }
            }
        }
        return out;
    }

    private static byte[] sheet(String[] headers, String[][] rows) throws Exception {
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("Sheet1");
            Row header = sheet.createRow(0);
            for (int i = 0; i < headers.length; i++) {
                header.createCell(i).setCellValue(headers[i]);
            }
            for (int r = 0; r < rows.length; r++) {
                Row row = sheet.createRow(r + 1);
                for (int i = 0; i < rows[r].length; i++) {
                    row.createCell(i).setCellValue(rows[r][i]);
                }
            }
            wb.write(out);
            return out.toByteArray();
        }
    }
}
