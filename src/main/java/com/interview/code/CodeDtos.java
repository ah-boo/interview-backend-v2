package com.interview.code;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import com.interview.common.Times;

import lombok.Getter;
import lombok.Setter;

/** API 명세 16장의 코드 관리 요청 · 응답. */
public final class CodeDtos {

    private CodeDtos() {
    }

    /** Code 모양. 추가 내용은 늘 세 칸이고 쓰지 않는 칸은 빈 글이다. */
    @Getter
    public static class CodeDto {
        private final String code;
        private final String name;
        private final String description;
        private final List<String> extras;
        private final String tone;
        private final int sortOrder;
        private final boolean enabled;
        private final OffsetDateTime updatedAt;
        private final String updatedBy;

        public CodeDto(CommonCode c) {
            this.code = c.getCode();
            this.name = c.getName();
            this.description = blank(c.getDescription());
            this.extras = Arrays.asList(blank(c.getExtra1()), blank(c.getExtra2()), blank(c.getExtra3()));
            this.tone = c.getTone();
            this.sortOrder = c.getSortOrder();
            this.enabled = c.isEnabled();
            // 서버가 처음 넣고 아무도 고치지 않은 줄(SYSTEM)은 앞 판처럼 비워서 준다
            this.updatedAt = c.isUntouched() || c.getUpdatedAt() == null ? null : Times.toOffset(c.getUpdatedAt());
            this.updatedBy = c.isUntouched() ? null : c.getUpdatedBy();
        }
    }

    /** CodeGroup 모양. */
    @Getter
    public static class CodeGroupDto {
        private final String groupCode;
        private final String name;
        private final String description;
        private final int sortOrder;
        private final List<CodeDto> codes;

        public CodeGroupDto(CodeGroup g, List<CommonCode> codes) {
            this.groupCode = g.getGroupCode();
            this.name = g.getName();
            this.description = blank(g.getDescription());
            this.sortOrder = g.getSortOrder();
            this.codes = new ArrayList<CodeDto>();
            for (CommonCode c : codes) {
                this.codes.add(new CodeDto(c));
            }
        }
    }

    /** POST /admin/code-groups 의 본문. */
    @Getter
    @Setter
    public static class GroupRequest {
        private String groupCode;
        private String name;
        private String description;
    }

    /** 코드 더하기(POST) · 고치기(PATCH)의 본문. PATCH 는 보낸(null 이 아닌) 것만 바꾸고 code 는 보지 않는다. */
    @Getter
    @Setter
    public static class CodeRequest {
        private String code;
        private String name;
        private String description;
        private List<String> extras;
        private Boolean enabled;
    }

    /** PUT …/codes/order 의 본문: 코드 값을 새 순서대로 모두. */
    @Getter
    @Setter
    public static class OrderRequest {
        private List<String> codes;
    }

    private static String blank(String value) {
        return value == null ? "" : value;
    }
}
