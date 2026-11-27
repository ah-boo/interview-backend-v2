package com.interview.agentconfig;

import java.time.LocalDateTime;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.Lob;
import javax.persistence.SequenceGenerator;
import javax.persistence.Table;
import javax.persistence.UniqueConstraint;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** 면접 종류 하나의 리포트 작성 설정(면접 종류 1 : 1). 줄이 없으면 저장한 적이 없는 것이고 기본값을 쓴다. 리포트 항목은 {@link ReportItem}. */
@Entity
@Table(name = "IV_REPORT_SETTING", uniqueConstraints = @UniqueConstraint(name = "UK_IV_RSETTING_KIND", columnNames = "INTERVIEW_KIND_ID"))
@Getter
@Setter
@NoArgsConstructor
public class ReportSetting {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "ivReportSettingSeq")
    @SequenceGenerator(name = "ivReportSettingSeq", sequenceName = "IV_REPORT_SETTING_SEQ", allocationSize = 1)
    @Column(name = "ID")
    private Long id;

    @Column(name = "INTERVIEW_KIND_ID", nullable = false)
    private Long interviewKindId;

    /** 리포트 항목마다 정리할 내용: 잘 드러난 부분. */
    @Column(name = "INCLUDE_GOOD", nullable = false)
    private boolean includeGood;

    /** 미흡했던 부분. */
    @Column(name = "INCLUDE_BAD", nullable = false)
    private boolean includeBad;

    /** 근거가 된 답변 인용. */
    @Column(name = "INCLUDE_QUOTE", nullable = false)
    private boolean includeQuote;

    /** 확인되지 않은 부분. */
    @Column(name = "INCLUDE_UNKNOWN", nullable = false)
    private boolean includeUnknown;

    /** 리포트 작성 지침. */
    @Lob
    @Column(name = "PROMPT_TEXT")
    private String prompt;

    @Column(name = "UPDATED_AT")
    private LocalDateTime updatedAt;

    @Column(name = "UPDATED_BY", length = 100)
    private String updatedBy;
}
