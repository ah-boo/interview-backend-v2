package com.interview.experienced.common.dto;

import java.time.LocalDateTime;

import lombok.Getter;
import lombok.Setter;

/** 조회 줄: 면접위원(사번)이 경력 면접 일정에서 맡은 가장 늦은 면접 시각. 권한의 근거를 읽는 매퍼가 돌려준다. */
@Getter
@Setter
public class ExpLastInterviewRow {

    private String userId;
    private LocalDateTime lastAt;
}
