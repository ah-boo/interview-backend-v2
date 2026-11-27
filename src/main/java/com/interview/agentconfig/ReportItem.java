package com.interview.agentconfig;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.Index;
import javax.persistence.SequenceGenerator;
import javax.persistence.Table;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** 리포트 항목 하나(리포트 설정 1 : N). 순서가 리포트에 나오는 순서다. */
@Entity
@Table(name = "IV_REPORT_ITEM", indexes = @Index(name = "IX_IV_REPORT_ITEM_SET", columnList = "REPORT_SETTING_ID"))
@Getter
@Setter
@NoArgsConstructor
public class ReportItem {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "ivReportItemSeq")
    @SequenceGenerator(name = "ivReportItemSeq", sequenceName = "IV_REPORT_ITEM_SEQ", allocationSize = 1)
    @Column(name = "ID")
    private Long id;

    @Column(name = "REPORT_SETTING_ID", nullable = false)
    private Long reportSettingId;

    @Column(name = "NAME", nullable = false, length = 100)
    private String name;

    /** 기준. */
    @Column(name = "DESCRIPTION", length = 1000)
    private String description;

    @Column(name = "SORT_NO", nullable = false)
    private int sortNo;
}
