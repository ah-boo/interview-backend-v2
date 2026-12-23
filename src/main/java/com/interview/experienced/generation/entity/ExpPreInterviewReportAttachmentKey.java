package com.interview.experienced.generation.entity;

import java.io.Serializable;

import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** 경력 사전 리포트 × 첨부파일의 기본 키: (사전 리포트 ID, 첨부파일 ID). */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode
public class ExpPreInterviewReportAttachmentKey implements Serializable {

    private static final long serialVersionUID = 1L;

    private String preInterviewReportId;
    private String attachmentId;
}
