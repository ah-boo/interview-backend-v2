package com.interview.newgrad;

import java.time.LocalDateTime;

import org.springframework.web.multipart.MultipartFile;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.NullNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.common.ApiException;
import com.interview.common.Times;
import com.interview.common.json.Json;

/** 여러 응답이 같이 쓰는 작은 모양. */
final class NewGradViews {

    private NewGradViews() {
    }

    /** 올린 파일 이름. 엑셀(.xlsx · .xls)이 아니면 400 NOT_EXCEL. */
    static String excelName(MultipartFile file) {
        String name = file == null || file.getOriginalFilename() == null ? "" : file.getOriginalFilename();
        if (!name.toLowerCase().matches(".*\\.xlsx?$")) {
            throw ApiException.badRequest("NOT_EXCEL", "엑셀 파일(.xlsx)만 올릴 수 있습니다.");
        }
        return name;
    }

    /** 입력이 틀렸을 때(400 VALIDATION). */
    static ApiException invalid(String message) {
        return ApiException.badRequest("VALIDATION", message);
    }

    /** 올린 기록 한 줄. 올린 적이 없으면 JSON null. */
    static JsonNode uploadOrNull(NewGradFile f) {
        return f == null ? NullNode.getInstance() : upload(f);
    }

    /**
     * { fileName, rows, uploadedAt, uploadedBy, edits, editedAt, editedBy, kept }.
     * edits · editedAt · editedBy: 올린 뒤 화면(면접 일정)에서 고친 횟수와 마지막으로 고친 때 · 사람.
     * f 가 null 이면 빈 객체가 아니라 호출한 쪽에서 {@link #uploadOrNull} 을 쓴다.
     */
    static ObjectNode upload(NewGradFile f) {
        ObjectNode o = Json.object();
        if (f == null) {
            return o;
        }
        o.put("fileName", f.getFileName());
        o.put("rows", f.getRowCount());
        o.put("uploadedAt", iso(f.getUploadedAt()));
        o.put("uploadedBy", f.getUploadedBy() == null ? "" : f.getUploadedBy());
        o.put("edits", f.getEdits());
        o.put("editedAt", iso(f.getEditedAt()));
        o.put("editedBy", f.getEditedBy() == null ? "" : f.getEditedBy());
        o.put("kept", f.getKept());
        return o;
    }

    static String iso(LocalDateTime at) {
        return at == null ? null : Times.toOffset(at).toString();
    }
}
