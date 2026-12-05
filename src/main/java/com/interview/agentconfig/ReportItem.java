package com.interview.agentconfig;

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
 * 리포트 항목(리포트 작성 1 : N). 새 DB 구상의 표 `report_item`(`agent-db.md` 3.6). ID 는 RPI + 날짜 + 번호.
 * 순서가 리포트에 나오는 순서다. 경력 면접 평가가 이 ID 를 가리키므로 저장할 때 있던 줄은 고치고, 빠진 줄은 지움 표시한다.
 */
@Entity
@Table(name = "report_item", indexes = @Index(name = "report_item_agent_id_sort_order_index", columnList = "agent_id, sort_order"))
@Getter
@Setter
@NoArgsConstructor
public class ReportItem extends AuditedRow {

    @Id
    @GeneratedValue(generator = "reportItemId")
    @GenericGenerator(name = "reportItemId", strategy = DatedIdGenerator.STRATEGY, parameters = {
            @Parameter(name = "sequence_name", value = "common_sequence"),
            @Parameter(name = "increment_size", value = "1"),
            @Parameter(name = DatedIdGenerator.PREFIX, value = "RPI") })
    @Column(name = "report_item_id", length = 20)
    private String id;

    @Column(name = "agent_id", nullable = false, length = 20)
    private String agentId;

    /** 리포트에 나오는 순서(1부터). */
    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @Column(name = "item_name", nullable = false, length = 100)
    private String name;

    /** 무엇을 보는 항목인가(화면의 "기준"). */
    @Column(name = "description", length = 500)
    private String description;
}
