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

    /**
     * 지원자 파일 · 일정 파일 카드의 올린 기록(새 표에서 읽은 것). 줄이 없으면 JSON null.
     * 올린 기록을 따로 두지 않으므로 파일 이름은 null, 고친 기록 · kept 는 없다(앞 판의 응답 모양을 지키려고 칸은 둔다).
     */
    static JsonNode uploadOrNull(NewGradStore.Upload u, NewGradNames.Lookup names) {
        if (u == null) {
            return NullNode.getInstance();
        }
        ObjectNode o = Json.object();
        o.putNull("fileName");
        o.put("rows", u.rows);
        o.put("uploadedAt", iso(u.at));
        o.put("uploadedBy", names.of(u.by));
        o.put("edits", 0);
        o.putNull("editedAt");
        o.put("editedBy", "");
        o.put("kept", 0);
        return o;
    }

    static String iso(LocalDateTime at) {
        return at == null ? null : Times.toOffset(at).toString();
    }
}
