package com.interview.newgrad;

import java.io.InputStream;
import java.math.BigDecimal;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.apache.poi.ss.usermodel.Cell;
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

import lombok.RequiredArgsConstructor;

/**
 * 엑셀(첫 시트, 첫 행 = 열 이름)을 읽는다. 열 표({@link NewGradColumns})에 있는 열만 읽고, 블라인드 열은 값을 읽지 않는다.
 * 꼭 있어야 하는 열(접수번호, 평가위원조, 사번)이 없으면 받지 않고, 그 값이 빈 줄은 건너뛴다.
 */
@Component
@RequiredArgsConstructor
public class ExcelNewGradFileReader implements NewGradFileReader {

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

            List<ObjectNode> rows = new ArrayList<ObjectNode>();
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
                if (!complete) {
                    continue; // 접수번호 · 평가위원조 · 사번이 빈 줄(빈 줄 포함)은 건너뛴다
                }
                rows.add(out);
                if (rows.size() > props.getMaxRows()) {
                    throw ApiException.badRequest("FILE_TOO_LARGE", "한 파일에 " + props.getMaxRows() + "줄까지만 올릴 수 있습니다.");
                }
            }
            if (rows.isEmpty()) {
                throw ApiException.badRequest("FILE_EMPTY", "읽을 줄이 없습니다. 첫 행은 열 이름이고 둘째 행부터 내용이어야 합니다.");
            }
            return new Result(rows, blinded);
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
        String text = cell == null ? "" : formatter.formatCellValue(cell).trim();
        boolean numeric = cell != null && (cell.getCellType() == CellType.NUMERIC
                || (cell.getCellType() == CellType.FORMULA && cell.getCachedFormulaResultType() == CellType.NUMERIC));
        if ("date".equals(kind)) {
            if (numeric && DateUtil.isCellDateFormatted(cell)) {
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
                out.put(def.getKey(), new BigDecimal(String.valueOf(value)).stripTrailingZeros());
            }
            return true;
        }
        // text: 숫자로 적힌 칸(접수번호 1001 등)도 글자로 둔다. 1001.0 이 되지 않게 정수는 소수점을 뗀다
        if (numeric && !DateUtil.isCellDateFormatted(cell)) {
            double v = cell.getNumericCellValue();
            if (v == Math.rint(v) && Math.abs(v) < 1e15) {
                text = String.valueOf((long) v);
            }
        }
        out.put(def.getKey(), text);
        return !text.isEmpty();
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
