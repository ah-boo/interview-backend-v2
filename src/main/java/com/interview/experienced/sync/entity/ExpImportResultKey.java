package com.interview.experienced.sync.entity;

import java.io.Serializable;

import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** 경력 불러오기 결과의 기본 키: (불러오기 ID, 지원자ID). */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode
public class ExpImportResultKey implements Serializable {

    private static final long serialVersionUID = 1L;

    private String importId;
    private String applicantNumber;
}
