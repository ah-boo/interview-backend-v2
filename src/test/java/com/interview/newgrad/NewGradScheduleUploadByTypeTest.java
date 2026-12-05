package com.interview.newgrad;

import com.fasterxml.jackson.databind.node.ObjectNode;
import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.HashMap;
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
 * 저장된 파일을 따로 들어 두고 비운 뒤, 끝날 때 들어 둔 것으로 되돌린다(NewGradUploadByTypeTest 와 같은 방식).
 */
class NewGradScheduleUploadByTypeTest extends ApiTestSupport {

    private static final String BASE = "/api/v1/new-grad";
    private static final String[] BASIC = { "접수번호", "이름", "유형" };
    private static final String[] APPLICANTS = { "접수번호", "이름", "평가위원조", "평가조", "면접일자" };
    private static final String[] MEMBERS = { "평가위원조", "평가위원번호", "사번", "이름" };
    private static final String[] TOUCHED = { NewGradKinds.APPLICANT, NewGradKinds.SCHEDULE_APPLICANT, NewGradKinds.SCHEDULE_INTERVIEWER };

    @Autowired
    private NewGradFileRepository fileRepository;

    private final Map<String, NewGradFile> before = new HashMap<String, NewGradFile>();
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
        before.clear();
        for (String kind : TOUCHED) {
            NewGradFile f = fileRepository.findByKind(kind).orElse(null);
            if (f != null) {
                before.put(kind, copy(f));
                fileRepository.delete(f);
            }
        }
    }

    @AfterEach
    void putStoredFilesBack() {
        NewGradTestRows.putBack(rowStore, rowSeasons, rowsBefore);
        for (String kind : TOUCHED) {
            NewGradFile now = fileRepository.findByKind(kind).orElse(null);
            if (now != null) {
                fileRepository.delete(now);
            }
            if (before.containsKey(kind)) {
                fileRepository.save(before.get(kind));
            }
        }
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

    /** 조 고치기: 화면이 읽은 버전이 지금과 다르면(그 사이에 다른 사람이 고쳤다) 받지 않는다. 먼저 저장한 사람의 것이 남는다. */
    @Test
    void savingAGroupWithAnOldVersionIsRejected() throws Exception {
        String admin = login("E1001");
        seed(admin);
        String seen = apiGet(admin, BASE + "/schedule").expect(200).json.get("version").asText();
        assertThat(seen).isNotEmpty();

        // 두 사람이 같은 화면(같은 버전)을 보고 있다. 첫 사람이 SA1 의 순번을 바꾼다
        api(HttpMethod.PUT, admin, BASE + "/schedule/groups/SA1",
                "{\"version\":\"" + seen + "\",\"interviewers\":[{\"employeeNo\":\"E1002\"}],\"applicants\":[\"SY-1002\",\"SY-1001\"]}").expect(200);
        String after = apiGet(admin, BASE + "/schedule").expect(200).json.get("version").asText();
        assertThat(after).isNotEqualTo(seen);

        // 둘째 사람이 옛 버전으로 SB1 을 고치려 한다: 거절되고 아무것도 바뀌지 않는다
        JsonNode stale = api(HttpMethod.PUT, admin, BASE + "/schedule/groups/SB1",
                "{\"version\":\"" + seen + "\",\"interviewers\":[],\"applicants\":[]}").expect(409).json;
        assertThat(stale.get("code").asText()).isEqualTo("SCHEDULE_CHANGED");
        assertThat(applicantsOf(admin, "SB1")).containsExactly("SY-2001");
        assertThat(membersOf(admin, "SB1")).containsExactly("E1003");
        assertThat(applicantsOf(admin, "SA1")).containsExactly("SY-1002", "SY-1001");
        assertThat(apiGet(admin, BASE + "/schedule").expect(200).json.get("version").asText()).isEqualTo(after);

        // 새로 읽은 버전으로는 된다
        api(HttpMethod.PUT, admin, BASE + "/schedule/groups/SB1",
                "{\"version\":\"" + after + "\",\"interviewers\":[{\"employeeNo\":\"E1003\"}],\"applicants\":[]}").expect(200);
        assertThat(applicantsOf(admin, "SB1")).isEmpty();

        // 일정 파일을 올려도 버전이 바뀐다
        String before = apiGet(admin, BASE + "/schedule").expect(200).json.get("version").asText();
        upload(admin, "INTERVIEWER", null, MEMBERS, new String[][] { { "SA1", "1", "E1003", "이하린" } }).expect(200);
        String changed = apiGet(admin, BASE + "/schedule").expect(200).json.get("version").asText();
        assertThat(changed).isNotEqualTo(before);
        // 내용이 같은 파일을 다시 올리면 줄이 그대로라 버전도 그대로다
        upload(admin, "INTERVIEWER", null, MEMBERS, new String[][] { { "SA1", "1", "E1003", "이하린" } }).expect(200);
        assertThat(apiGet(admin, BASE + "/schedule").expect(200).json.get("version").asText()).isEqualTo(changed);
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

    private static NewGradFile copy(NewGradFile f) {
        NewGradFile c = new NewGradFile();
        c.setKind(f.getKind());
        c.setFileName(f.getFileName());
        c.setRows(f.getRows() == null ? null : f.getRows().deepCopy());
        c.setRowCount(f.getRowCount());
        c.setUploadedAt(f.getUploadedAt());
        c.setUploadedBy(f.getUploadedBy());
        c.setEdits(f.getEdits());
        c.setEditedAt(f.getEditedAt());
        c.setEditedBy(f.getEditedBy());
        c.setKept(f.getKept());
        c.setBlindedFields(f.getBlindedFields() == null ? new ArrayList<String>() : new ArrayList<String>(f.getBlindedFields()));
        return c;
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
