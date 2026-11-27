package com.interview.memo;

import java.time.OffsetDateTime;

import com.interview.common.Times;

import lombok.Getter;

/** 내 메모 응답 { memo, savedAt }. 저장한 적이 없으면 { memo: "", savedAt: null }. */
@Getter
public class MyMemoDto {

    private final String memo;
    private final OffsetDateTime savedAt;

    private MyMemoDto(String memo, OffsetDateTime savedAt) {
        this.memo = memo;
        this.savedAt = savedAt;
    }

    static MyMemoDto empty() {
        return new MyMemoDto("", null);
    }

    static MyMemoDto from(MyMemo m) {
        return new MyMemoDto(m.getMemo() == null ? "" : m.getMemo(), Times.toOffset(m.getSavedAt()));
    }
}
