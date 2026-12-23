package com.interview.newgrad.common.service;

import java.time.LocalDateTime;

import org.springframework.web.multipart.MultipartFile;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.NullNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.common.ApiException;
import com.interview.common.Times;
import com.interview.common.json.Json;

/** 여러 응답이 같이 쓰는 작은 모양. */
public final class NewGradViews {

    private NewGradViews() {
    }

    /** 올린 파일 이름. 엑셀(.xlsx · .xls)이 아니면 400 NOT_EXCEL. */
    public static String excelName(MultipartFile file) {
        String name = file == null || file.getOriginalFilename() == null ? "" : file.getOriginalFilename();
        if (!name.toLowerCase().matches(".*\\.xlsx?$")) {
            throw ApiException.badRequest("NOT_EXCEL", "엑셀 파일(.xlsx)만 올릴 수 있습니다.");
        }
        return name;
    }

    /** 입력이 틀렸을 때(400 VALIDATION). */
    public static ApiException invalid(String message) {
        return ApiException.badRequest("VALIDATION", message);
    }

    /**
     * 지원자 파일 · 일정 파일 카드의 올린 기록(새 표에서 읽은 것): 올린 때 · 사람만(API 명세 10.2). 줄이 없으면 JSON null.
     * 올린 기록을 따로 두지 않으므로 파일 이름 · 줄 수 · kept 는 올린 직후의 응답(POST)에만 있다.
     */
    public static JsonNode uploadOrNull(NewGradStore.Upload u, NewGradNames.Lookup names) {
        if (u == null) {
            return NullNode.getInstance();
        }
        ObjectNode o = Json.object();
        o.put("uploadedAt", iso(u.at));
        o.put("uploadedBy", names.of(u.by));
        return o;
    }

    public static String iso(LocalDateTime at) {
        return at == null ? null : Times.toOffset(at).toString();
    }

    /**
     * 밀리초까지 남긴 ISO 시각. 조의 수정일처럼 화면이 그대로 돌려보내 견주는 값에 쓴다(iso 는 초에서 잘라 같은 초에 두 번 고친 것을 가리지 못한다).
     */
    public static String isoExact(LocalDateTime at) {
        return at == null ? null : at.truncatedTo(java.time.temporal.ChronoUnit.MILLIS).atZone(Times.zone()).toOffsetDateTime().toString();
    }
}
