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

import com.fasterxml.jackson.databind.JsonNode;
import com.interview.support.ApiTestSupport;

/**
 * 신입 지원자 파일이 유형(공채 · 인턴 · 장학생)마다 따로 올 때: "유형" 칸을 코드로 맞추기, 유형을 골라 그 유형의 줄만 바꾸기.
 * 올린 파일은 종류마다 하나라 다른 테스트와 같은 줄을 본다. 그래서 테스트마다 시작할 때 이 테스트가 올리는 두 종류(기본사항, 학력사항)의
 * 저장된 파일을 따로 들어 두고 비운 뒤, 끝날 때 들어 둔 것으로 되돌린다(앞 테스트의 지원자가 섞이지 않고, 뒤 테스트가 보는 줄도 바뀌지 않는다).
 * 일정 파일은 건드리지 않는다. 이 테스트의 접수번호(TY-)는 일정에 없어 "면접일이 지난 지원자"가 되지 않는다.
 */
class NewGradUploadByTypeTest extends ApiTestSupport {

    private static final String BASE = "/api/v1/new-grad";
    private static final String[] BASIC = { "접수번호", "이름", "유형" };
    private static final String[] EDUCATION = { "접수번호", "순서", "학교명" };
    private static final String[] TOUCHED = { NewGradKinds.APPLICANT, NewGradKinds.EDUCATION };

    @Autowired
    private NewGradFileRepository fileRepository;

    private final Map<String, NewGradFile> before = new HashMap<String, NewGradFile>();

    @Autowired
    private NewGradStore rowStore;
    @Autowired
    private NewGradSeasons rowSeasons;
    private Map<String, List<ObjectNode>> rowsBefore;

    @BeforeEach
    void setAsideStoredFiles() {
        rowsBefore = NewGradTestRows.setAside(rowStore, rowSeasons);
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
    void koreanTypeNamesAreStoredAsCodesAndShowUnderTheTypeTab() throws Exception {
        String admin = login("E1001");
        JsonNode up = uploadBasic(admin, null, new String[][] { { "TY-0001", "유형하나", "공채" }, { "TY-0002", "유형둘", "인턴" },
                { "TY-0003", "유형셋", "장학생" }, { "TY-0004", "유형넷", "인턴 전환" }, { "TY-0005", "유형다섯", "intern" },
                { "TY-0006", "유형여섯", "" } }).expect(200).json;
        assertThat(up.get("rows").asInt()).isEqualTo(6);
        assertThat(up.get("applicantType").isNull()).isTrue();
        assertThat(up.get("keptOtherRows").asInt()).isZero();

        assertThat(numbers(admin, "INTERN")).containsExactly("TY-0002", "TY-0004", "TY-0005");
        assertThat(numbers(admin, "SCHOLARSHIP")).containsExactly("TY-0003");
        assertThat(numbers(admin, "OPEN")).contains("TY-0001");
        JsonNode all = apiGet(admin, BASE + "/applicants?size=100").expect(200).json.get("items");
        assertThat(find(all, "TY-0004").get("applicantType").asText()).isEqualTo("INTERN");
        assertThat(find(all, "TY-0001").get("applicantType").asText()).isEqualTo("OPEN");
        assertThat(find(all, "TY-0006").get("applicantType").asText()).as("빈 칸은 공채로 저장한다(표의 유형 칸은 비울 수 없다)").isEqualTo("OPEN");
    }

    @Test
    void unknownTypeIsRejectedWithRowAndValue() throws Exception {
        String admin = login("E1001");
        JsonNode body = uploadBasic(admin, null, new String[][] { { "TY-0101", "아는유형", "공채" }, { "TY-0102", "모르는유형", "수시" } })
                .expect(400).json;
        assertThat(body.get("code").asText()).isEqualTo("APPLICANT_TYPE_INVALID");
        assertThat(body.get("message").asText()).contains("기본사항").contains("3행").contains("\"수시\"").contains("공채, 인턴, 장학생")
                .doesNotContain("2행");

        // 많으면 앞의 다섯 건과 "외 N건"
        String[][] many = new String[7][];
        for (int i = 0; i < many.length; i++) {
            many[i] = new String[] { "TY-020" + i, "모르는유형", "특채" + i };
        }
        assertThat(uploadBasic(admin, null, many).expect(400).json.get("message").asText()).contains("2행").contains("6행")
                .doesNotContain("7행").contains("외 2건");

        // 고른 유형(applicantType 인자)이 모르는 값이어도 같은 코드다
        JsonNode param = uploadBasic(admin, "ELSE", new String[][] { { "TY-0101", "아는유형", "공채" } }).expect(400).json;
        assertThat(param.get("code").asText()).isEqualTo("APPLICANT_TYPE_INVALID");
        assertThat(param.get("message").asText()).contains("ELSE");

        // 거절된 파일은 저장되지 않는다
        assertThat(apiGet(admin, BASE + "/applicant-files").expect(200).json.get("applicantCount").asInt()).isZero();
    }

    @Test
    void uploadingOneTypeKeepsTheOtherTypes() throws Exception {
        String admin = login("E1001");
        uploadBasic(admin, null, new String[][] { { "TY-1001", "공채하나", "공채" }, { "TY-1002", "공채둘", "OPEN" } }).expect(200);

        // 인턴 파일을 인턴으로 골라 올린다: 공채는 남고 인턴이 더해진다. 유형 칸이 빈 줄은 인턴이 된다
        JsonNode intern = uploadBasic(admin, "INTERN", new String[][] { { "TY-2001", "인턴하나", "" }, { "TY-2002", "인턴둘", "인턴" } })
                .expect(200).json;
        assertThat(intern.get("applicantType").asText()).isEqualTo("INTERN");
        assertThat(intern.get("keptOtherRows").asInt()).isEqualTo(2);
        assertThat(intern.get("rows").asInt()).isEqualTo(4);
        assertThat(numbers(admin, "OPEN")).containsExactly("TY-1001", "TY-1002");
        assertThat(numbers(admin, "INTERN")).containsExactly("TY-2001", "TY-2002");

        // 인턴을 다시 올리면 인턴만 바뀐다. 앞에서 공채였던 접수번호가 들어 있으면 새 줄이 이긴다(그 지원자의 유형이 바뀐다)
        JsonNode again = uploadBasic(admin, "intern", new String[][] { { "TY-2003", "인턴셋", "인턴 전환" }, { "TY-1002", "공채였던둘", "" } })
                .expect(200).json;
        assertThat(again.get("applicantType").asText()).isEqualTo("INTERN");
        assertThat(again.get("keptOtherRows").asInt()).isEqualTo(1);
        assertThat(again.get("rows").asInt()).isEqualTo(3);
        assertThat(numbers(admin, "OPEN")).containsExactly("TY-1001");
        assertThat(numbers(admin, "INTERN")).containsExactlyInAnyOrder("TY-2003", "TY-1002");
        assertThat(numbers(admin, "")).containsExactlyInAnyOrder("TY-1001", "TY-2003", "TY-1002");
        assertThat(find(apiGet(admin, BASE + "/applicants?size=100").expect(200).json.get("items"), "TY-1002").get("name").asText())
                .isEqualTo("공채였던둘");
    }

    @Test
    void rowOfAnotherTypeInAFileUploadedForOneTypeIsRejected() throws Exception {
        String admin = login("E1001");
        uploadBasic(admin, null, new String[][] { { "TY-5001", "공채하나", "공채" } }).expect(200);
        JsonNode body = uploadBasic(admin, "INTERN", new String[][] { { "TY-5002", "인턴하나", "인턴" }, { "TY-5003", "섞인공채", "공채" } })
                .expect(400).json;
        assertThat(body.get("code").asText()).isEqualTo("APPLICANT_TYPE_MISMATCH");
        assertThat(body.get("message").asText()).contains("인턴").contains("3행").contains("\"공채\"").contains("전체");
        // 거절되면 아무것도 바뀌지 않는다
        assertThat(numbers(admin, "")).containsExactly("TY-5001");
    }

    @Test
    void dependentFileUploadedForOneTypeKeepsRowsOfOtherTypes() throws Exception {
        String admin = login("E1001");
        uploadBasic(admin, null, new String[][] { { "TY-3001", "공채하나", "공채" }, { "TY-3002", "인턴하나", "인턴" } }).expect(200);
        // 학력: 공채 두 줄, 인턴 한 줄, 기본사항에 없는 접수번호 한 줄
        uploadEducation(admin, null, new String[][] { { "TY-3001", "1", "한빛대학교" }, { "TY-3001", "2", "한빛대학교 대학원" },
                { "TY-3002", "1", "새별대학교" }, { "TY-3999", "1", "누리대학교" } }).expect(200);

        JsonNode up = uploadEducation(admin, "INTERN", new String[][] { { "TY-3002", "1", "새별대학교" }, { "TY-3002", "2", "새별대학교 대학원" } })
                .expect(200).json;
        assertThat(up.get("applicantType").asText()).isEqualTo("INTERN");
        assertThat(up.get("keptOtherRows").asInt()).as("공채 지원자의 두 줄과 기본사항에 없는 접수번호의 한 줄").isEqualTo(3);
        assertThat(up.get("rows").asInt()).isEqualTo(5);
        assertThat(educationCount(admin, "TY-3001")).isEqualTo(2);
        assertThat(educationCount(admin, "TY-3002")).isEqualTo(2);

        // 새 파일에 든 접수번호의 앞 줄은 유형과 상관없이 새 줄로 바뀐다. 새 파일에 없는 인턴의 앞 줄은 지워진다
        JsonNode mixed = uploadEducation(admin, "INTERN", new String[][] { { "TY-3001", "1", "바뀐대학교" } }).expect(200).json;
        assertThat(mixed.get("keptOtherRows").asInt()).isEqualTo(1);
        assertThat(mixed.get("rows").asInt()).isEqualTo(2);
        assertThat(educationCount(admin, "TY-3001")).isEqualTo(1);
        assertThat(educationCount(admin, "TY-3002")).isZero();
    }

    @Test
    void uploadWithoutTypeReplacesOnlyTheTypesInTheFile() throws Exception {
        String admin = login("E1001");
        uploadBasic(admin, null, new String[][] { { "TY-4001", "공채하나", "공채" }, { "TY-4002", "인턴하나", "인턴" } }).expect(200);
        // 장학생만 든 파일: 공채 · 인턴의 앞 줄은 그대로 둔다
        JsonNode second = uploadBasic(admin, "", new String[][] { { "TY-4003", "장학하나", "장학생" } }).expect(200).json;
        assertThat(second.get("rows").asInt()).isEqualTo(3);
        assertThat(second.get("applicantType").isNull()).isTrue();
        assertThat(second.get("applicantTypes").toString()).isEqualTo("[\"SCHOLARSHIP\"]");
        assertThat(second.get("keptOtherRows").asInt()).isEqualTo(2);
        assertThat(numbers(admin, "")).containsExactly("TY-4001", "TY-4002", "TY-4003");
        assertThat(numbers(admin, "SCHOLARSHIP")).containsExactly("TY-4003");
        // 공채만 든 파일: 앞의 공채(TY-4001)는 빠지고 인턴 · 장학생은 그대로다
        JsonNode third = uploadBasic(admin, null, new String[][] { { "TY-4004", "공채둘", "공채" } }).expect(200).json;
        assertThat(third.get("keptOtherRows").asInt()).isEqualTo(2);
        assertThat(numbers(admin, "")).containsExactly("TY-4002", "TY-4003", "TY-4004");
        // 세 유형이 모두 든 파일: 전체가 바뀐다
        JsonNode all = uploadBasic(admin, null, new String[][] { { "TY-4005", "공채셋", "공채" }, { "TY-4006", "인턴둘", "인턴" },
                { "TY-4007", "장학둘", "장학생" } }).expect(200).json;
        assertThat(all.get("keptOtherRows").asInt()).isZero();
        assertThat(numbers(admin, "")).containsExactly("TY-4005", "TY-4006", "TY-4007");
    }

    // ---- 도우미 ----

    /** applicantType 이 null 이면 인자를 보내지 않는다. */
    private Result uploadBasic(String token, String applicantType, String[][] rows) throws Exception {
        return uploadTo(token, BASE + "/applicant-files" + (applicantType == null ? "" : "?applicantType=" + applicantType), "기본사항.xlsx",
                sheet(BASIC, rows), "table", "applicant");
    }

    private Result uploadEducation(String token, String applicantType, String[][] rows) throws Exception {
        return uploadTo(token, BASE + "/applicant-files" + (applicantType == null ? "" : "?applicantType=" + applicantType), "학력.xlsx",
                sheet(EDUCATION, rows), "table", "applicant_education");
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
