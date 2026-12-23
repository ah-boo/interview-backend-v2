package com.interview.newgrad;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import java.util.Map;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.time.LocalDate;
import java.util.List;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.common.ApiException;
import com.interview.newgrad.applicant.service.NewGradFileReader;
import com.interview.newgrad.common.service.NewGradKinds;
import com.interview.newgrad.common.service.NewGradStore;
import com.interview.newgrad.season.service.NewGradSeasons;
import com.interview.support.ApiTestSupport;

/**
 * 신입 파일을 올릴 때의 검사(2026-11-29 검토 10 · 11번과 접수번호의 표시 서식).
 * 올린 파일은 종류마다 하나라 다른 테스트와 같은 줄을 본다. 그래서 받아들여지는 파일은 리더만 불러 확인하고(저장하지 않는다),
 * API 로는 거절되는 파일만 올린다(거절되면 아무것도 저장되지 않는다).
 */
class NewGradUploadCheckTest extends ApiTestSupport {

    @Autowired
    private NewGradStore rowStore;
    @Autowired
    private NewGradSeasons rowSeasons;
    private Map<String, List<ObjectNode>> rowsBefore;

    @BeforeEach
    void setAsideApplicantRows() {
        rowsBefore = NewGradTestRows.setAside(rowStore, rowSeasons);
    }

    @AfterEach
    void putApplicantRowsBack() {
        NewGradTestRows.putBack(rowStore, rowSeasons, rowsBefore);
    }

    private static final String BASE = "/api/v1/new-grad";
    private static final String[] SCHEDULE_HEADERS = { "접수번호", "이름", "평가위원조", "평가조", "면접일자" };

    @Autowired
    private NewGradFileReader reader;

    /** 수식 칸. */
    private static final class Formula {
        final String text;

        Formula(String text) {
            this.text = text;
        }
    }

    /** 표시 서식이 있는 숫자 칸. */
    private static final class Formatted {
        final double value;
        final String format;

        Formatted(double value, String format) {
            this.value = value;
            this.format = format;
        }
    }

    @Test
    void interviewDateInCommonShapesBecomesIsoDate() throws Exception {
        List<ObjectNode> rows = reader.read(NewGradKinds.SCHEDULE_APPLICANT, new ByteArrayInputStream(sheet(SCHEDULE_HEADERS,
                new Object[][] { { "DT-0001", "날짜하나", "DA1", "1", "2026-11-30" }, { "DT-0002", "날짜둘", "DA1", "2", "2026/11/30" },
                        { "DT-0003", "날짜셋", "DA1", "3", "2026.11.30" }, { "DT-0004", "날짜넷", "DA1", "4", "20261130" },
                        { "DT-0005", "날짜칸", "DA1", "5", LocalDate.of(2026, 11, 30) },
                        { "DT-0006", "숫자칸", "DA1", "6", Double.valueOf(20261130d) }, { "DT-0007", "한자리", "DA1", "7", "2026.1.5" },
                        { "DT-0008", "빈칸", "DA1", "8", "" } })))
                .getRows();
        assertThat(rows).hasSize(8);
        for (int i = 0; i < 6; i++) {
            assertThat(rows.get(i).get("interview_date").asText()).as("%d번째 줄", i + 1).isEqualTo("2026-11-30");
        }
        assertThat(rows.get(6).get("interview_date").asText()).isEqualTo("2026-01-05");
        assertThat(rows.get(7).get("interview_date").asText()).as("면접일자가 빈 줄은 앞의 방식대로 빈칸으로 받는다").isEmpty();
    }

    @Test
    void interviewDateThatIsNotADateIsRejectedWithRowAndValue() throws Exception {
        for (String bad : new String[] { "11/30", "11월 30일", "26.11.30", "2026-13-45", "2026-02-30", "내일" }) {
            ApiException e = rejected(NewGradKinds.SCHEDULE_APPLICANT, sheet(SCHEDULE_HEADERS,
                    new Object[][] { { "DT-0001", "날짜하나", "DA1", "1", "2026-11-30" }, { "DT-0002", "날짜둘", "DA1", "2", bad } }));
            assertThat(e).as("값: %s", bad).isNotNull();
            assertThat(e.getStatus().value()).isEqualTo(400);
            assertThat(e.getCode()).isEqualTo("INTERVIEW_DATE_INVALID");
            assertThat(e.getMessage()).contains("지원자 일정").contains("3행").contains("면접일자").contains("\"" + bad + "\"").contains("YYYY-MM-DD");
        }
        // 많으면 앞의 다섯 개와 "외 N건"
        Object[][] many = new Object[7][];
        for (int i = 0; i < many.length; i++) {
            many[i] = new Object[] { "DT-10" + i, "날짜", "DA1", String.valueOf(i + 1), "11/3" + i };
        }
        ApiException e = rejected(NewGradKinds.SCHEDULE_APPLICANT, sheet(SCHEDULE_HEADERS, many));
        assertThat(e.getMessage()).contains("2행").contains("6행").doesNotContain("7행").contains("외 2건");

        // 올리기 API 에서도 400 이다
        JsonNode body = uploadTo(login("E1001"), BASE + "/schedule-files", "일정.xlsx",
                sheet(SCHEDULE_HEADERS, new Object[][] { { "DT-0001", "날짜하나", "DA1", "1", "11/30" } }), "kind", "APPLICANT").expect(400).json;
        assertThat(body.get("code").asText()).isEqualTo("INTERVIEW_DATE_INVALID");
        assertThat(body.get("message").asText()).contains("2행").contains("11/30");
    }

    @Test
    void otherDateColumnsAreStillStoredAsWritten() throws Exception {
        // 면접일자가 아닌 날짜 칸(자격의 취득일자)은 앞의 방식대로: 맞출 수 있으면 맞추고 아니면 적힌 글자 그대로
        List<ObjectNode> rows = reader.read(NewGradKinds.CERTIFICATE, new ByteArrayInputStream(sheet(new String[] { "접수번호", "자격종류", "취득일자" },
                new Object[][] { { "DT-0001", "가상자격", "2024.03.02" }, { "DT-0001", "가상어학", "2024년 봄" } }))).getRows();
        assertThat(rows.get(0).get("acquired_date").asText()).isEqualTo("2024-03-02");
        assertThat(rows.get(1).get("acquired_date").asText()).isEqualTo("2024년 봄");
    }

    @Test
    void sameApplicantNoTwiceIsRejectedInOneRowPerApplicantFiles() throws Exception {
        ApiException basic = rejected(NewGradKinds.APPLICANT, sheet(new String[] { "접수번호", "이름" },
                new Object[][] { { "DP-0001", "겹침하나" }, { "DP-0002", "안겹침" }, { "DP-0001", "겹침둘" }, { "DP-0003", "겹침셋" },
                        { "DP-0003", "겹침넷" }, { "DP-0003", "겹침다섯" } }));
        assertThat(basic).isNotNull();
        assertThat(basic.getStatus().value()).isEqualTo(400);
        assertThat(basic.getCode()).isEqualTo("DUPLICATE_IN_FILE");
        assertThat(basic.getMessage()).contains("기본사항").contains("DP-0001(2, 4행)").contains("DP-0003(5, 6, 7행)").doesNotContain("DP-0002");

        ApiException schedule = rejected(NewGradKinds.SCHEDULE_APPLICANT, sheet(SCHEDULE_HEADERS,
                new Object[][] { { "DP-0001", "두조", "DA1", "1", "2026-11-30" }, { "DP-0001", "두조", "DB1", "1", "2026-11-30" } }));
        assertThat(schedule).isNotNull();
        assertThat(schedule.getCode()).isEqualTo("DUPLICATE_IN_FILE");
        assertThat(schedule.getMessage()).contains("지원자 일정").contains("DP-0001(2, 3행)");

        // 많으면 앞의 다섯 개와 "외 N건"
        Object[][] many = new Object[14][];
        for (int i = 0; i < many.length; i++) {
            many[i] = new Object[] { "DP-20" + (i / 2), "겹침" };
        }
        assertThat(rejected(NewGradKinds.APPLICANT, sheet(new String[] { "접수번호", "이름" }, many)).getMessage()).contains("DP-204(")
                .doesNotContain("DP-205(").contains("외 2건");

        // 올리기 API 에서도 400 이다
        String admin = login("E1001");
        assertThat(uploadTo(admin, BASE + "/applicant-files", "기본사항.xlsx",
                sheet(new String[] { "접수번호", "이름" }, new Object[][] { { "DP-0001", "겹침하나" }, { "DP-0001", "겹침둘" } }), "table", "applicant")
                        .expect(400).json.get("code").asText()).isEqualTo("DUPLICATE_IN_FILE");
        assertThat(uploadTo(admin, BASE + "/schedule-files", "일정.xlsx", sheet(SCHEDULE_HEADERS,
                new Object[][] { { "DP-0001", "두조", "DA1", "1", "2026-11-30" }, { "DP-0001", "두조", "DB1", "1", "2026-11-30" } }), "kind",
                "APPLICANT").expect(400).json.get("code").asText()).isEqualTo("DUPLICATE_IN_FILE");
    }

    @Test
    void filesWithSeveralRowsPerApplicantAreNotChecked() throws Exception {
        // 학력 · 면접위원 파일은 같은 접수번호 · 사번이 여러 줄인 것이 정상이다
        assertThat(reader.read(NewGradKinds.EDUCATION, new ByteArrayInputStream(sheet(new String[] { "접수번호", "순서", "학교명" },
                new Object[][] { { "DP-0001", "1", "한빛대학교" }, { "DP-0001", "2", "한빛대학교 대학원" } }))).getRows()).hasSize(2);
        assertThat(reader.read(NewGradKinds.SCHEDULE_INTERVIEWER, new ByteArrayInputStream(sheet(new String[] { "평가위원조", "녹스아이디", "이름" },
                new Object[][] { { "DA1", "E1002", "박준호" }, { "DB1", "E1002", "박준호" } }))).getRows()).hasSize(2);
    }

    /** 면접위원은 녹스아이디로 가리킨다(2026-12-18): 녹스아이디 열이 필수이고, 평가위원조는 있는데 녹스아이디가 빈 줄은 건너뛰지 않고 알린다. */
    @Test
    void interviewerFileNeedsAKnoxIdOnEveryRow() throws Exception {
        assertThatThrownBy(() -> reader.read(NewGradKinds.SCHEDULE_INTERVIEWER, new ByteArrayInputStream(sheet(new String[] { "평가위원조", "사번", "이름" },
                new Object[][] { { "DA1", "12345678", "박준호" } })))).isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getCode()).isEqualTo("HEADER_MISSING");
        assertThatThrownBy(() -> reader.read(NewGradKinds.SCHEDULE_INTERVIEWER, new ByteArrayInputStream(sheet(new String[] { "평가위원조", "녹스아이디", "사번" },
                new Object[][] { { "DA1", "E1002", "1" }, { "DA1", "", "2" }, { "", "", "" } })))).isInstanceOf(ApiException.class)
                .hasMessageContaining("3행").extracting(e -> ((ApiException) e).getCode()).isEqualTo("KNOX_ID_MISSING");
    }

    @Test
    void numericApplicantNoKeepsLeadingZerosAndFormulaCellsGiveTheirResult() throws Exception {
        List<ObjectNode> rows = reader.read(NewGradKinds.APPLICANT, new ByteArrayInputStream(sheet(new String[] { "접수번호", "이름" },
                new Object[][] { { new Formatted(123d, "000000"), "앞에영" }, { Double.valueOf(1001d), "그냥숫자" },
                        { Double.valueOf(123456789012d), "긴숫자" }, { new Formula("\"FM-\"&\"0001\""), new Formula("\"수식\"&\"이름\"") },
                        { new Formula("2000+2"), "숫자수식" } })))
                .getRows();
        assertThat(rows.get(0).get("applicant_no").asText()).as("표시 서식으로 채운 0 을 잃지 않는다").isEqualTo("000123");
        assertThat(rows.get(1).get("applicant_no").asText()).isEqualTo("1001");
        assertThat(rows.get(2).get("applicant_no").asText()).as("긴 숫자는 지수 표기가 되지 않는다").isEqualTo("123456789012");
        assertThat(rows.get(3).get("applicant_no").asText()).as("수식 칸은 수식이 아니라 결과").isEqualTo("FM-0001");
        assertThat(rows.get(3).get("name").asText()).isEqualTo("수식이름");
        assertThat(rows.get(4).get("applicant_no").asText()).isEqualTo("2002");

        // 숫자로 읽는 칸(순서, 학점)은 표시 서식과 상관없이 값 그대로다
        ObjectNode edu = reader.read(NewGradKinds.EDUCATION, new ByteArrayInputStream(sheet(new String[] { "접수번호", "순서", "취득학점", "만점학점" },
                new Object[][] { { "NM-0001", new Formatted(2d, "00"), new Formatted(3.95d, "0.0"), "4.5" } }))).getRows().get(0);
        assertThat(edu.get("seq").asInt()).isEqualTo(2);
        assertThat(edu.get("gpa_earned").decimalValue()).isEqualByComparingTo("3.95");
        assertThat(edu.get("gpa_max").decimalValue()).isEqualByComparingTo("4.5");
    }

    // ---- 도우미 ----

    /** 리더가 거절하면 그 예외, 받아들이면 null. */
    /** 년월 열의 날짜 칸은 표시 서식이 무엇이든 그 날짜의 년월로 읽는다(2026-12-23). */
    @Test
    void yearMonthDateCellIsReadFromItsDate() throws Exception {
        double march = org.apache.poi.ss.usermodel.DateUtil.getExcelDate(java.sql.Date.valueOf("2020-03-01"));
        List<ObjectNode> rows = reader.read(NewGradKinds.EDUCATION, new ByteArrayInputStream(sheet(new String[] { "접수번호", "학력", "입학년월" },
                new Object[][] { { "YM-1", "학사", new Formatted(march, "mmm-yy") }, { "YM-2", "학사", new Formatted(march, "yyyy-mm-dd") },
                        { "YM-3", "학사", "2020-03" }, { "YM-4", "학사", Double.valueOf(202003d) }, { "YM-5", "학사", "" } }))).getRows();
        for (int i = 0; i < 3; i++) {
            assertThat(rows.get(i).get("admission_ym").asText()).as("%d번째 줄", i + 1).isEqualTo("2020-03");
        }
        assertThat(rows.get(3).get("admission_ym").asText()).isEqualTo("202003");
        assertThat(rows.get(4).get("admission_ym").asText()).isEmpty();
    }

    /** 한국어 날짜 서식도 날짜 칸이다. 숫자에 년 · 월을 붙인 서식은 숫자 그대로 읽는다(2026-12-23). */
    @Test
    void koreanDateFormatsAreReadAsDates() throws Exception {
        double march = org.apache.poi.ss.usermodel.DateUtil.getExcelDate(java.sql.Date.valueOf("2020-03-05"));
        String[] formats = { "yyyy\"년\" m\"월\"", "[$-412]yyyy\"년\"\\ m\"월\";@", "yyyy\"년\" m\"월\" d\"일\"" };
        Object[][] cells = new Object[formats.length + 1][];
        for (int i = 0; i < formats.length; i++) {
            cells[i] = new Object[] { "KD-" + i, "학사", new Formatted(march, formats[i]) };
        }
        cells[formats.length] = new Object[] { "KD-N", "학사", new Formatted(202003d, "0000\"년\"00\"월\"") };
        List<ObjectNode> rows = reader.read(NewGradKinds.EDUCATION,
                new ByteArrayInputStream(sheet(new String[] { "접수번호", "학력", "입학년월" }, cells))).getRows();
        for (int i = 0; i < formats.length; i++) {
            assertThat(rows.get(i).get("admission_ym").asText()).as(formats[i]).isEqualTo("2020-03");
        }
        assertThat(rows.get(formats.length).get("admission_ym").asText()).isEqualTo("202003");
        // 년월일 열도 같다
        List<ObjectNode> dates = reader.read(NewGradKinds.CERTIFICATE, new ByteArrayInputStream(sheet(
                new String[] { "접수번호", "자격종류", "취득일자" }, new Object[][] { { "KD-D", "정보처리기사", new Formatted(march, formats[2]) } }))).getRows();
        assertThat(dates.get(0).get("acquired_date").asText()).isEqualTo("2020-03-05");
    }

    /** 서식 글자 없이 번호만 있는 한국 엑셀의 날짜 칸(값 · 수식), 빈칸을 가리키는 수식(2026-12-23). */
    @Test
    void koreanBuiltInDateFormatsAndEmptyFormulasAreRead() throws Exception {
        double march = org.apache.poi.ss.usermodel.DateUtil.getExcelDate(java.sql.Date.valueOf("2020-03-05"));
        int[] ids = { 27, 31, 34, 35, 36, 50, 57, 58 };
        byte[] file;
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("Sheet1");
            String[] headers = { "접수번호", "학력", "입학년월", "졸업년월" };
            for (int r = 0; r <= ids.length + 1; r++) {
                Row row = sheet.createRow(r);
                for (int i = 0; i < 2; i++) {
                    row.createCell(i).setCellValue(r == 0 ? headers[i] : i == 0 ? "KB-" + r : "학사");
                }
                if (r == 0) {
                    row.createCell(2).setCellValue(headers[2]);
                    row.createCell(3).setCellValue(headers[3]);
                    continue;
                }
                CellStyle style = wb.createCellStyle();
                style.setDataFormat((short) (r <= ids.length ? ids[r - 1] : 31));
                if (r <= ids.length) {
                    row.createCell(2).setCellValue(march);
                    row.createCell(3).setCellFormula("C" + (r + 1));
                } else {
                    row.createCell(2).setCellFormula("Z99");
                    row.createCell(3).setCellFormula("Z99");
                }
                row.getCell(2).setCellStyle(style);
                row.getCell(3).setCellStyle(style);
            }
            wb.getCreationHelper().createFormulaEvaluator().evaluateAll();
            wb.write(out);
            file = out.toByteArray();
        }
        List<ObjectNode> rows = reader.read(NewGradKinds.EDUCATION, new ByteArrayInputStream(file)).getRows();
        for (int i = 0; i < ids.length; i++) {
            assertThat(rows.get(i).get("admission_ym").asText()).as("서식 %d", ids[i]).isEqualTo("2020-03");
            assertThat(rows.get(i).get("graduation_ym").asText()).as("서식 %d 수식", ids[i]).isEqualTo("2020-03");
        }
        assertThat(rows.get(ids.length).get("admission_ym").asText()).isEmpty();
        assertThat(rows.get(ids.length).get("graduation_ym").asText()).isEmpty();
    }

    /** 자릿수를 넘는 수강년도 · 학년은 DB 까지 가지 않고 줄 번호와 함께 거절한다(2026-12-23). */
    @Test
    void tooLongCourseYearIsRejectedWithRowAndValue() throws Exception {
        String url = BASE + "/seasons/" + rowSeasons.defaultSeason().getId() + "/applicant-files";
        String[] headers = { "접수번호", "학년", "수강년도" };
        for (Object[] bad : new Object[][] { { "DG-1", Double.valueOf(1d), Double.valueOf(202303d) }, { "DG-1", Double.valueOf(100d), Double.valueOf(2023d) } }) {
            JsonNode e = uploadTo(login("E1001"), url, "입력과목.xlsx", sheet(headers, new Object[][] { { "DG-0", Double.valueOf(1d), Double.valueOf(2023d) }, bad }), "table", NewGradKinds.COURSE)
                    .expect(400).json;
            assertThat(e.get("code").asText()).isEqualTo("VALUE_OUT_OF_RANGE");
            assertThat(e.get("message").asText()).contains("3행");
        }
    }

    private ApiException rejected(String kind, byte[] content) {
        try {
            reader.read(kind, new ByteArrayInputStream(content));
            return null;
        } catch (ApiException e) {
            return e;
        }
    }

    /** 칸: String(글자), Double(숫자), LocalDate(날짜 서식의 날짜 칸), Formatted(표시 서식이 있는 숫자), Formula(수식). */
    private static byte[] sheet(String[] headers, Object[][] rows) throws Exception {
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("Sheet1");
            Row header = sheet.createRow(0);
            for (int i = 0; i < headers.length; i++) {
                header.createCell(i).setCellValue(headers[i]);
            }
            for (int r = 0; r < rows.length; r++) {
                Row row = sheet.createRow(r + 1);
                for (int i = 0; i < rows[r].length; i++) {
                    Object v = rows[r][i];
                    Cell cell = row.createCell(i);
                    if (v instanceof Double) {
                        cell.setCellValue(((Double) v).doubleValue());
                    } else if (v instanceof LocalDate) {
                        cell.setCellValue((LocalDate) v);
                        cell.setCellStyle(style(wb, "yyyy-mm-dd"));
                    } else if (v instanceof Formatted) {
                        cell.setCellValue(((Formatted) v).value);
                        cell.setCellStyle(style(wb, ((Formatted) v).format));
                    } else if (v instanceof Formula) {
                        cell.setCellFormula(((Formula) v).text);
                    } else {
                        cell.setCellValue((String) v);
                    }
                }
            }
            // 수식의 결과를 엑셀이 저장해 두는 것처럼 계산해 넣는다
            wb.getCreationHelper().createFormulaEvaluator().evaluateAll();
            wb.write(out);
            return out.toByteArray();
        }
    }

    private static CellStyle style(XSSFWorkbook wb, String format) {
        CellStyle style = wb.createCellStyle();
        style.setDataFormat(wb.createDataFormat().getFormat(format));
        return style;
    }
}
