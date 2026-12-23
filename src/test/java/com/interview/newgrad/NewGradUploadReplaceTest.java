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

import com.fasterxml.jackson.databind.JsonNode;
import com.interview.newgrad.common.service.NewGradStore;
import com.interview.newgrad.season.service.NewGradSeasons;
import com.interview.support.ApiTestSupport;

/**
 * 신입 지원자 파일 올리기(2026-12-14): 다시 올리면 그 정보 전체가 바뀐다. 지원자의 유형은 기본사항의 채용차수로 정한다(2026-12-21. 파일의 "유형" 열은 읽지 않는다).
 * 어느 파일이든 먼저 올릴 수 있다.
 * 올린 파일은 종류마다 하나라 다른 테스트와 같은 줄을 본다. 그래서 테스트마다 시작할 때 이 테스트가 올리는 두 종류(기본사항, 학력사항)의
 * 저장된 줄을 따로 들어 두고 비운 뒤, 끝날 때 들어 둔 것으로 되돌린다(앞 테스트의 지원자가 섞이지 않고, 뒤 테스트가 보는 줄도 바뀌지 않는다).
 * 일정 파일은 건드리지 않는다. 이 테스트의 접수번호(TY-)는 일정에 없어 "면접일이 지난 지원자"가 되지 않는다.
 */
class NewGradUploadReplaceTest extends ApiTestSupport {

    private static final String BASE = "/api/v1/new-grad";
    private static final String[] BASIC = { "접수번호", "이름", "유형" };
    private static final String[] EDUCATION = { "접수번호", "순서", "학교명" };


    @Autowired
    private NewGradStore rowStore;
    @Autowired
    private NewGradSeasons rowSeasons;
    private Map<String, List<ObjectNode>> rowsBefore;

    @BeforeEach
    void setAsideStoredFiles() {
        rowsBefore = NewGradTestRows.setAside(rowStore, rowSeasons);
    }

    @AfterEach
    void putStoredFilesBack() {
        NewGradTestRows.putBack(rowStore, rowSeasons, rowsBefore);
    }

    @Test
    void typeColumnIsIgnoredAndEveryApplicantHasTheSeasonType() throws Exception {
        String admin = login("E1001");
        // 기본 시즌은 공채(OPEN) 시즌이다. 파일의 유형 값은 무엇이든 받는다(거르지 않는다)
        JsonNode up = uploadBasic(admin, new String[][] { { "TY-0001", "유형하나", "공채" }, { "TY-0002", "유형둘", "인턴" },
                { "TY-0003", "유형셋", "아무 값" }, { "TY-0004", "", "" } }).expect(200).json;
        assertThat(up.get("rows").asInt()).isEqualTo(4);
        assertThat(up.has("applicantType")).isFalse();
        assertThat(up.has("applicantTypes")).isFalse();
        assertThat(up.has("keptOtherRows")).isFalse();
        JsonNode all = apiGet(admin, BASE + "/applicants?size=100").expect(200).json.get("items");
        for (String no : new String[] { "TY-0001", "TY-0002", "TY-0003", "TY-0004" }) {
            assertThat(find(all, no).get("applicantType").asText()).as(no).isEqualTo("OPEN");
        }
        assertThat(find(all, "TY-0004").get("name").asText()).as("빈 이름은 접수번호").isEqualTo("TY-0004");
        assertThat(numbers(admin, "INTERN")).isEmpty();
    }

    @Test
    void uploadingAgainReplacesTheWholeTable() throws Exception {
        String admin = login("E1001");
        uploadBasic(admin, new String[][] { { "TY-1001", "하나", "공채" }, { "TY-1002", "둘", "인턴" }, { "TY-1003", "셋", "장학생" } }).expect(200);
        uploadEducation(admin, new String[][] { { "TY-1001", "1", "가대학교" }, { "TY-1002", "1", "나대학교" }, { "TY-9999", "1", "다대학교" } })
                .expect(200);
        assertThat(orphanRows(admin)).as("기본사항에 없는 접수번호의 줄").isEqualTo(1);

        // 기본사항을 둘로 다시 올린다: 빠진 지원자는 목록에서 없어진다(유형과 상관없이 전체가 바뀐다)
        JsonNode again = uploadBasic(admin, new String[][] { { "TY-1002", "둘", "인턴" }, { "TY-1004", "넷", "공채" } }).expect(200).json;
        assertThat(again.get("rows").asInt()).isEqualTo(2);
        assertThat(numbers(admin, "")).containsExactly("TY-1002", "TY-1004");

        // 학력을 하나로 다시 올린다: 기본사항에 없는 접수번호의 앞 줄까지 모두 지운다
        JsonNode edu = uploadEducation(admin, new String[][] { { "TY-1004", "1", "라대학교" } }).expect(200).json;
        assertThat(edu.get("rows").asInt()).isEqualTo(1);
        assertThat(educationCount(admin, "TY-1002")).isZero();
        assertThat(educationCount(admin, "TY-1004")).isEqualTo(1);
        assertThat(orphanRows(admin)).isZero();
    }

    @Test
    void anyFileCanComeBeforeTheBasicFile() throws Exception {
        String admin = login("E1001");
        // 기본사항이 없어도 받는다(2026-12-14 "기본사항을 먼저 올린다"를 없앴다)
        JsonNode edu = uploadEducation(admin, new String[][] { { "TY-2001", "1", "가대학교" } }).expect(200).json;
        assertThat(edu.get("rows").asInt()).isEqualTo(1);
        assertThat(orphanRows(admin)).isEqualTo(1);
        uploadBasic(admin, new String[][] { { "TY-2001", "하나", "" } }).expect(200);
        assertThat(orphanRows(admin)).isZero();
        assertThat(educationCount(admin, "TY-2001")).isEqualTo(1);
    }

    // ---- 도우미 ----

    private Result uploadBasic(String token, String[][] rows) throws Exception {
        return uploadTo(token, BASE + "/applicant-files", "기본사항.xlsx", sheet(BASIC, rows), "table", "applicant");
    }

    private Result uploadEducation(String token, String[][] rows) throws Exception {
        return uploadTo(token, BASE + "/applicant-files", "학력.xlsx", sheet(EDUCATION, rows), "table", "applicant_education");
    }

    private int orphanRows(String token) throws Exception {
        return apiGet(token, BASE + "/applicant-files").expect(200).json.get("orphanRows").asInt();
    }

    /** 유형 탭에 나오는 접수번호(목록의 순서대로). type 이 비면 전체. */
    private List<String> numbers(String token, String type) throws Exception {
        List<String> out = new ArrayList<String>();
        for (JsonNode item : apiGet(token, BASE + "/applicants?size=100&applicantType=" + type).expect(200).json.get("items")) {
            out.add(item.get("applicantNo").asText());
        }
        return out;
    }

    private int educationCount(String token, String applicantNo) throws Exception {
        return find(apiGet(token, BASE + "/applicants?size=100").expect(200).json.get("items"), applicantNo).get("counts").get("education")
                .asInt();
    }

    private static JsonNode find(JsonNode items, String applicantNo) {
        for (JsonNode item : items) {
            if (applicantNo.equals(item.get("applicantNo").asText())) {
                return item;
            }
        }
        throw new AssertionError("목록에 없는 접수번호: " + applicantNo);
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
