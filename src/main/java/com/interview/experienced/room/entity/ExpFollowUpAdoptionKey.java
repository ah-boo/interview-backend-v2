package com.interview.experienced.room.entity;

import java.io.Serializable;

import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** 경력 꼬리 질문 채택의 기본 키: (추천 ID, 사번). */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode
public class ExpFollowUpAdoptionKey implements Serializable {

    private static final long serialVersionUID = 1L;

    private String recommendationId;
    private String userId;
}
