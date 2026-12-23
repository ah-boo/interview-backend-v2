package com.interview.agentconfig.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.interview.common.ApiException;

/**
 * 에이전트 관리 요청 본문(JSON)을 읽는 도우미.
 * 본문을 JsonNode 로 받는 까닭: "보내지 않은 값"과 "빈 값"을 가려야 하고(PATCH), 입력 오류를 이 기능의 코드(VALIDATION)와 문장으로 답해야 한다.
 */
public final class Inputs {

    private Inputs() {
    }

    /** 이 기능의 입력 오류(400 VALIDATION). */
    static ApiException invalid(String message) {
        return ApiException.badRequest("VALIDATION", message);
    }

    /** 그 이름의 값을 보냈는가(null 을 보낸 것도 보낸 것이다). */
    static boolean has(JsonNode body, String field) {
        return body != null && body.has(field);
    }

    static JsonNode get(JsonNode body, String field) {
        return body == null ? null : body.get(field);
    }

    /** 앞뒤 공백을 뗀 글. 없거나 null 이면 빈 문자열. */
    static String txt(JsonNode body, String field) {
        return txt(get(body, field));
    }

    static String txt(JsonNode node) {
        if (node == null || node.isNull() || node.isMissingNode() || node.isContainerNode()) {
            return "";
        }
        return node.asText("").trim();
    }

    /** 정수(숫자이거나 숫자로 적은 글). 아니면 null. */
    static Long whole(JsonNode node) {
        if (node == null || node.isNull()) {
            return null;
        }
        if (node.isIntegralNumber() && node.canConvertToLong()) {
            return Long.valueOf(node.longValue());
        }
        if (node.isNumber()) {
            double d = node.doubleValue();
            return d == Math.rint(d) && Math.abs(d) < 1e15 ? Long.valueOf((long) d) : null;
        }
        if (node.isTextual()) {
            try {
                return Long.valueOf(node.asText().trim());
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return null;
    }

    /** true / false 로 보낸 값. 아니면 null. */
    static Boolean bool(JsonNode body, String field) {
        JsonNode node = get(body, field);
        return node != null && node.isBoolean() ? Boolean.valueOf(node.booleanValue()) : null;
    }

    /** 저장할 때: 빈 문자열은 null 로(Oracle 에서 빈 문자열은 NULL 이다). */
    static String emptyToNull(String value) {
        return value == null || value.isEmpty() ? null : value;
    }

    /** 응답할 때: null 은 빈 문자열로. */
    static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    /** 글자 수 제한(DB 칸의 길이). 넘으면 400 TEXT_TOO_LONG. subject 는 조사까지 붙인 칸 이름(예: "질문 유형 이름은"). */
    static String maxLen(String value, int max, String subject) {
        if (value != null && value.length() > max) {
            throw ApiException.badRequest("TEXT_TOO_LONG", subject + " " + String.format("%,d", Integer.valueOf(max)) + "자까지 적을 수 있습니다.");
        }
        return value;
    }
}
