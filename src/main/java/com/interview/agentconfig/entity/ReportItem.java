package com.interview.agentconfig.entity;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.Id;
import javax.persistence.Index;
import javax.persistence.Table;

import org.hibernate.annotations.GenericGenerator;
import org.hibernate.annotations.Parameter;

import com.interview.common.DatedIdGenerator;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 리포트 항목(리포트 작성 1 : N). 새 DB 구상의 표 `ITV_RPT_ITM`(`agent-db.md` 3.6). ID 는 RPI + 날짜 + 번호.
 * 순서가 리포트에 나오는 순서다. 경력 면접 평가가 이 ID 를 가리키므로 저장할 때 있던 줄은 고치고, 빠진 줄은 지움 표시한다.
 */
@Entity
@Table(name = "ITV_RPT_ITM", indexes = @Index(name = "IX_ITV_RPT_ITM_01", columnList = "AGENT_ID, SORT_SEQ"))
@Getter
@Setter
@NoArgsConstructor
public class ReportItem extends AuditedRow {

    @Id
    @GeneratedValue(generator = "reportItemId")
    @GenericGenerator(name = "reportItemId", strategy = DatedIdGenerator.STRATEGY, parameters = {
            @Parameter(name = "sequence_name", value = "ITV_CMN_SEQ"),
            @Parameter(name = "increment_size", value = "1"),
            @Parameter(name = DatedIdGenerator.PREFIX, value = "RPI") })
    @Column(name = "RPT_ITM_ID", length = 20)
    private String id;

    @Column(name = "AGENT_ID", nullable = false, length = 20)
    private String agentId;

    /** 리포트에 나오는 순서(1부터). */
    @Column(name = "SORT_SEQ", nullable = false)
    private int sortOrder;

    @Column(name = "ITM_NM", nullable = false, length = 100)
    private String name;

    /** 무엇을 보는 항목인가(화면의 "기준"). */
    @Column(name = "DSCR", length = 500)
    private String description;
}
