package com.interview.newgrad.applicant.service;

import java.io.InputStream;
import java.math.BigDecimal;
import java.text.SimpleDateFormat;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.common.ApiException;
import com.interview.common.json.Json;
import com.interview.newgrad.common.service.NewGradKinds;
import com.interview.newgrad.common.service.NewGradProperties;

import lombok.RequiredArgsConstructor;

/**
 * 엑셀(첫 시트, 첫 행 = 열 이름)을 읽는다. 열 표({@link NewGradColumns})에 있는 열만 읽고, 블라인드 열은 값을 읽지 않는다.
 * 꼭 있어야 하는 열(접수번호, 평가위원조, 녹스아이디)이 없으면 받지 않고, 그 값이 빈 줄은 건너뛴다.
 * 다만 면접위원 파일에서 평가위원조는 있는데 녹스아이디가 빈 줄은 건너뛰지 않고 400 KNOX_ID_MISSING 으로 알린다(2026-12-18).
 * 지원자 일정의 면접일자가 날짜로 읽히지 않거나, 기본사항 · 지원자 일정 · 에세이에 같은 접수번호가 두 번 나오거나, 접수번호가 20자보다 길면 파일을 받지 않는다.
 */
@Component
@RequiredArgsConstructor
public class ExcelNewGradFileReader implements NewGradFileReader {

    /** yyyy"년" m"월" 처럼 연 · 월 · 일 자리 뒤에 한글이 붙은 서식. 0000"년"00"월" 같은 숫자 서식은 아니다 */
    private static final Pattern KOREAN_DATE = Pattern.compile("[yYmMdD][\\\\\" ]*[년월일]");

    /** 오류 글에 늘어놓는 건수. 넘는 것은 "외 N건"으로 줄인다. */
    private static final int MESSAGE_ITEMS = 5;
    /** 접수번호 칸(applicant_number)의 길이. */
    static final int APPLICANT_NO_LENGTH = 20;

    private final NewGradColumns columns;
    private final NewGradProperties props;

    @Override
    public Result read(String kind, InputStream input) {
        Workbook workbook;
        try {
            workbook = WorkbookFactory.create(input);
        } catch (Exception e) {
            // DRM(문서 보안)이 걸린 파일, 암호가 걸린 파일, 엑셀이 아닌 파일이 모두 여기로 온다.
            throw ApiException.badRequest("FILE_UNREADABLE",
                    "파일을 열 수 없습니다. 엑셀(xlsx) 파일인지, DRM(문서 보안)이나 암호가 걸려 있지 않은지 확인해 주세요.");
        }
        try {
            if (workbook.getNumberOfSheets() == 0) {
                throw ApiException.badRequest("FILE_EMPTY", "읽을 시트가 없습니다.");
            }
            Sheet sheet = workbook.getSheetAt(0);
            Row header = sheet.getRow(sheet.getFirstRowNum());
            if (header == null) {
                throw ApiException.badRequest("FILE_EMPTY", "열 이름이 있는 첫 행이 비어 있습니다.");
            }
            DataFormatter formatter = new DataFormatter();
            List<NewGradColumns.Column> defs = columns.of(kind);
            Map<Integer, NewGradColumns.Column> byIndex = new LinkedHashMap<Integer, NewGradColumns.Column>();
            List<String> blinded = new ArrayList<String>();
            for (Cell cell : header) {
                String name = formatter.formatCellValue(cell);
                for (NewGradColumns.Column def : defs) {
                    // 같은 열 이름이 두 열 정의에 걸리면 표에서 먼저 나온 것을 쓰되, 이미 쓴 정의는 건너뛴다(예: 입력과목의 취득학점 두 열)
                    if (!def.matches(name) || byIndex.containsValue(def)) {
                        continue;
                    }
                    if (def.getBlind() != null) {
                        if (!blinded.contains(def.getBlind())) {
                            blinded.add(def.getBlind());
                        }
                    } else {
                        byIndex.put(cell.getColumnIndex(), def);
                    }
                    break;
                }
            }
            List<String> missing = new ArrayList<String>();
            for (NewGradColumns.Column def : defs) {
                if (def.isRequired() && !byIndex.containsValue(def)) {
                    missing.add(def.label());
                }
            }
            if (!missing.isEmpty()) {
                Map<String, Object> details = new LinkedHashMap<String, Object>();
                details.put("missingHeaders", missing);
                throw new ApiException(HttpStatus.BAD_REQUEST, "HEADER_MISSING",
                        "꼭 있어야 하는 열이 없습니다: " + missing + ". 어느 정보의 파일인지 다시 확인해 주세요.", details);
            }

            // 2026-11-29 검토: 면접일자가 "11/30" 같은 글자로 저장되면 글자 비교 때문에 그 조가 올리자마자 지난 조로 잠긴다.
            // 지원자 일정의 날짜 칸은 YYYY-MM-DD 로 맞춰지지 않으면 파일을 받지 않는다(빈칸은 지금처럼 그대로 둔다).
            boolean strictDates = NewGradKinds.SCHEDULE_APPLICANT.equals(kind);
            // 2026-11-29 검토: 지원자 한 명이 한 줄이어야 하는 파일에 같은 접수번호가 두 번 나오면 목록과 합계가 부풀고 두 조에 다 보인다.
            // 2026-12-15: 에세이도 한 명이 한 줄이다(전에는 마지막 줄만 남기고 알리지 않았다)
            boolean onePerApplicant = NewGradKinds.APPLICANT.equals(kind) || NewGradKinds.SCHEDULE_APPLICANT.equals(kind)
                    || NewGradKinds.ESSAY.equals(kind);
            List<String> longNumbers = new ArrayList<String>();
            List<String> badDates = new ArrayList<String>();
            // 2026-12-18: 면접위원은 녹스아이디로 가리킨다. 평가위원조는 있는데 녹스아이디가 빈 줄은 건너뛰지 않고 알린다(빠진 면접위원이 생기지 않게)
            boolean knoxNeeded = NewGradKinds.SCHEDULE_INTERVIEWER.equals(kind);
            List<String> noKnox = new ArrayList<String>();
            Map<String, List<Integer>> linesByNo = new LinkedHashMap<String, List<Integer>>();

            List<ObjectNode> rows = new ArrayList<ObjectNode>();
            List<Integer> lineNos = new ArrayList<Integer>();
            for (int r = header.getRowNum() + 1; r <= sheet.getLastRowNum(); r++) {
                Row row = sheet.getRow(r);
                if (row == null) {
                    continue;
                }
                ObjectNode out = Json.object();
                boolean complete = true;
                for (Map.Entry<Integer, NewGradColumns.Column> e : byIndex.entrySet()) {
                    NewGradColumns.Column def = e.getValue();
                    Cell cell = row.getCell(e.getKey());
                    boolean filled = put(out, def, cell, formatter);
                    if (def.isRequired() && !filled) {
                        complete = false;
                    }
                }
                if (knoxNeeded && !out.path("group_code").asText("").isEmpty() && out.path("knox_id").asText("").isEmpty()) {
                    noKnox.add((r + 1) + "행");
                    continue;
                }
                if (!complete) {
                    continue; // 접수번호 · 평가위원조 · 녹스아이디가 빈 줄(빈 줄 포함)은 건너뛴다
                }
                if (strictDates) {
                    for (Map.Entry<Integer, NewGradColumns.Column> e : byIndex.entrySet()) {
                        NewGradColumns.Column def = e.getValue();
                        if (!"date".equals(def.getKind())) {
                            continue;
                        }
                        String value = out.path(def.getKey()).asText("");
                        if (!value.isEmpty() && !isRealDate(value)) {
                            badDates.add((r + 1) + "행 " + def.label() + " \"" + display(row.getCell(e.getKey()), formatter).trim() + "\"");
                        }
                    }
                }
                // 접수번호가 칸(20자)보다 길면 잘리면서 다른 지원자와 겹칠 수 있어 받지 않는다(2026-12-15)
                if (out.path("applicant_no").asText("").length() > APPLICANT_NO_LENGTH) {
                    longNumbers.add((r + 1) + "행 \"" + out.path("applicant_no").asText("") + "\"");
                }
                if (onePerApplicant) {
                    String no = out.path("applicant_no").asText("");
                    List<Integer> lines = linesByNo.get(no);
                    if (lines == null) {
                        lines = new ArrayList<Integer>();
                        linesByNo.put(no, lines);
                    }
                    lines.add(Integer.valueOf(r + 1));
                }
                rows.add(out);
                lineNos.add(Integer.valueOf(r + 1));
                if (rows.size() > props.getMaxRows()) {
                    throw ApiException.badRequest("FILE_TOO_LARGE", "한 파일에 " + props.getMaxRows() + "줄까지만 올릴 수 있습니다.");
                }
            }
            if (!noKnox.isEmpty()) {
                throw ApiException.badRequest("KNOX_ID_MISSING", fileLabel(kind) + " 파일에 녹스아이디가 빈 줄이 있습니다: " + listed(noKnox)
                        + ". 면접위원은 녹스아이디로 찾습니다. 녹스아이디를 채운 뒤 다시 올려 주세요.");
            }
            if (rows.isEmpty()) {
                throw ApiException.badRequest("FILE_EMPTY", "읽을 줄이 없습니다. 첫 행은 열 이름이고 둘째 행부터 내용이어야 합니다.");
            }
            if (!longNumbers.isEmpty()) {
                throw ApiException.badRequest("APPLICANT_NO_TOO_LONG", fileLabel(kind) + " 파일에 " + APPLICANT_NO_LENGTH + "자보다 긴 접수번호가 있습니다: "
                        + listed(longNumbers) + ". 접수번호를 확인해 주세요.");
            }
            if (!badDates.isEmpty()) {
                throw ApiException.badRequest("INTERVIEW_DATE_INVALID", fileLabel(kind) + " 파일에 날짜로 읽을 수 없는 값이 있습니다: "
                        + listed(badDates) + ". YYYY-MM-DD 로 적어 주세요(예: 2026-11-30).");
            }
            List<String> duplicated = new ArrayList<String>();
            for (Map.Entry<String, List<Integer>> e : linesByNo.entrySet()) {
                if (e.getValue().size() > 1) {
                    String lines = e.getValue().toString();
                    duplicated.add(e.getKey() + "(" + lines.substring(1, lines.length() - 1) + "행)");
                }
            }
            if (!duplicated.isEmpty()) {
                throw ApiException.badRequest("DUPLICATE_IN_FILE", fileLabel(kind) + " 파일에 같은 접수번호가 두 번 이상 나옵니다: "
                        + listed(duplicated) + ". 지원자 한 명이 한 줄이 되게 고친 뒤 다시 올려 주세요.");
            }
            return new Result(rows, blinded, lineNos);
        } finally {
            try {
                workbook.close();
            } catch (Exception ignored) {
                // 닫다가 난 오류는 결과에 영향을 주지 않는다
            }
        }
    }

    /** 칸의 값을 열의 종류에 맞게 넣는다. 값이 있었으면 true. */
    private static boolean put(ObjectNode out, NewGradColumns.Column def, Cell cell, DataFormatter formatter) {
        String kind = def.getKind() == null ? "text" : def.getKind();
        String text = display(cell, formatter).trim();
        boolean numeric = cell != null && (cell.getCellType() == CellType.NUMERIC
                || (cell.getCellType() == CellType.FORMULA && cell.getCachedFormulaResultType() == CellType.NUMERIC));
        boolean dateCell = numeric && ("date".equals(kind) || "ym".equals(kind)) && isDateCell(cell);
        if (dateCell && cell.getNumericCellValue() < 1) {
            // 빈칸을 가리키는 수식은 0 이다. 1899년이 아니라 빈칸으로 둔다
            out.put(def.getKey(), "");
            return false;
        }
        if ("date".equals(kind)) {
            if (dateCell) {
                text = new SimpleDateFormat("yyyy-MM-dd").format(cell.getDateCellValue());
            } else {
                text = normalizeDate(text);
            }
            out.put(def.getKey(), text);
            return !text.isEmpty();
        }
        if ("int".equals(kind) || "number".equals(kind)) {
            Double value = null;
            if (numeric) {
                value = Double.valueOf(cell.getNumericCellValue());
            } else if (!text.isEmpty()) {
                try {
                    value = Double.valueOf(text.replace(",", ""));
                } catch (NumberFormatException e) {
                    value = null;
                }
            }
            if (value == null) {
                out.putNull(def.getKey());
                return false;
            }
            if ("int".equals(kind)) {
                out.put(def.getKey(), Math.round(value.doubleValue()));
            } else {
                // 100 이 1E+2 로 보이지 않게, 끝의 0 을 뗀 뒤 정수는 지수 없이 둔다
                BigDecimal number = new BigDecimal(String.valueOf(value)).stripTrailingZeros();
                out.put(def.getKey(), number.scale() < 0 ? number.setScale(0) : number);
            }
            return true;
        }
        // 년월 열의 날짜 칸은 보이는 글자(3월-20 · Mar-20)가 아니라 날짜에서 읽는다(2026-12-23. 글자로 읽으면 년월로 알아보지 못해 빈칸이 됐다)
        if (dateCell) {
            out.put(def.getKey(), new SimpleDateFormat("yyyy-MM").format(cell.getDateCellValue()));
            return true;
        }
        // text: 숫자로 적힌 칸(접수번호 1001 등)도 글자로 둔다. 1001.0 이 되지 않게 정수는 소수점을 뗀다
        if (numeric && !DateUtil.isCellDateFormatted(cell)) {
            double v = cell.getNumericCellValue();
            if (v == Math.rint(v) && Math.abs(v) < 1e15) {
                String plain = String.valueOf((long) v);
                // 2026-11-29 검토: 표시 서식으로 앞에 0 을 채운 번호(화면에 000123)는 보이는 글자 그대로 둔다. 그 밖에는 앞의 방식대로
                boolean zeroPadded = text.matches("0\\d+") && text.length() > plain.length()
                        && new BigDecimal(text).compareTo(new BigDecimal(plain)) == 0;
                if (!zeroPadded) {
                    text = plain;
                }
            }
        }
        out.put(def.getKey(), text);
        return !text.isEmpty();
    }

    /** 날짜 칸인지. POI 는 한국어 날짜 서식(2020년 3월, 한국 엑셀의 기본 번호 27 ~ 31 · 34 ~ 36 · 50 ~ 58)을 날짜로 보지 않아 따로 본다. */
    private static boolean isDateCell(Cell cell) {
        if (DateUtil.isCellDateFormatted(cell)) {
            return true;
        }
        int id = cell.getCellStyle().getDataFormat();
        String format = cell.getCellStyle().getDataFormatString();
        return DateUtil.isValidExcelDate(cell.getNumericCellValue())
                && ((id >= 27 && id <= 31) || (id >= 34 && id <= 36) || (id >= 50 && id <= 58) || (format != null && KOREAN_DATE.matcher(format).find()));
    }

    /**
     * 칸에 보이는 글자. 수식 칸은 엑셀이 계산해 둔 결과를 읽는다
     * (2026-11-29 검토: 수식 칸은 결과가 아니라 수식 글자가 저장되고 있었다).
     */
    private static String display(Cell cell, DataFormatter formatter) {
        if (cell == null) {
            return "";
        }
        if (cell.getCellType() != CellType.FORMULA) {
            return formatter.formatCellValue(cell);
        }
        CellType cached = cell.getCachedFormulaResultType();
        if (cached == CellType.STRING) {
            return cell.getStringCellValue();
        }
        if (cached == CellType.NUMERIC) {
            CellStyle style = cell.getCellStyle();
            String format = style.getDataFormatString(); // 한국 엑셀의 기본 번호(50 ~ 58)는 서식 글자가 없다
            return formatter.formatRawCellContents(cell.getNumericCellValue(), style.getDataFormat(), format == null ? "General" : format);
        }
        if (cached == CellType.BOOLEAN) {
            return cell.getBooleanCellValue() ? "TRUE" : "FALSE";
        }
        return "";
    }

    /** YYYY-MM-DD 이고 달력에 있는 날이면 true. */
    private static boolean isRealDate(String text) {
        if (!text.matches("\\d{4}-\\d{2}-\\d{2}")) {
            return false;
        }
        try {
            LocalDate.parse(text);
            return true;
        } catch (DateTimeParseException e) {
            return false;
        }
    }

    /** 오류 글에 쓰는 파일 이름(기본사항, 지원자 일정 등). */
    private static String fileLabel(String kind) {
        String name = NewGradKinds.tableName(kind);
        if (name != null) {
            return name;
        }
        for (String[] t : NewGradKinds.SCHEDULE_FILES) {
            if (t[2].equals(kind)) {
                return t[1];
            }
        }
        return kind;
    }

    /** 앞의 몇 개만 늘어놓고 나머지는 "외 N건"으로 줄인다. */
    private static String listed(List<String> items) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < items.size() && i < MESSAGE_ITEMS; i++) {
            if (i > 0) {
                sb.append(", ");
            }
            sb.append(items.get(i));
        }
        if (items.size() > MESSAGE_ITEMS) {
            sb.append(" 외 ").append(items.size() - MESSAGE_ITEMS).append("건");
        }
        return sb.toString();
    }

    /** 2026.11.30, 2026/11/30, 20261130 을 2026-11-30 으로 맞춘다. 그 밖의 글자는 그대로 둔다. */
    static String normalizeDate(String text) {
        if (text == null) {
            return "";
        }
        String t = text.trim();
        if (t.matches("\\d{8}")) {
            return t.substring(0, 4) + "-" + t.substring(4, 6) + "-" + t.substring(6, 8);
        }
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("^(\\d{4})[./-]\\s*(\\d{1,2})[./-]\\s*(\\d{1,2})\\.?$").matcher(t);
        if (m.matches()) {
            return m.group(1) + "-" + pad(m.group(2)) + "-" + pad(m.group(3));
        }
        return t;
    }

    private static String pad(String s) {
        return s.length() == 1 ? "0" + s : s;
    }
}
