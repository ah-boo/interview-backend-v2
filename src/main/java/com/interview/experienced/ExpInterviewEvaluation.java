package com.interview.experienced;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.Id;
import javax.persistence.IdClass;
import javax.persistence.Index;
import javax.persistence.Table;
import javax.persistence.Transient;

import org.springframework.data.domain.Persistable;

import com.interview.agentconfig.AuditedRow;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;


/**
 * 면접위원 한 명이 면접 한 건에 리포트 항목 하나마다 적은 평가 글. 새 DB 구상의 표 `experienced_interview_evaluation`
 * (`docs/db-v2/20261204/experienced-db.md` 3.24절. 2026-12-05). 적은 면접위원 본인만 본다(관리자도 볼 수 없다). AI 리포트에는 넣지 않는다.
 * 글이 있는 항목은 줄을 넣거나 고치고(지움 표시였으면 되살린다), 글을 다 지운 항목은 지움 표시한다.
 */
@Entity
@Table(name = "experienced_interview_evaluation", indexes = @Index(name = "exp_interview_evaluation_report_item_id_index", columnList = "report_item_id"))
@IdClass(ExpInterviewEvaluationKey.class)
@Getter
@Setter
@NoArgsConstructor
public class ExpInterviewEvaluation extends AuditedRow implements Persistable<ExpInterviewEvaluationKey> {

    @Id
    @Column(name = "schedule_number", length = 30)
    private String scheduleNumber;

    @Id
    @Column(name = "employee_number", length = 30)
    private String employeeNumber;

    /** 어느 리포트 항목의 평가인가 → report_item.report_item_id */
    @Id
    @Column(name = "report_item_id", length = 20)
    private String reportItemId;

    /** 처음 적은 때의 리포트 항목 이름(항목을 지워도 이 이름으로 보인다) */
    @Column(name = "report_item_name", nullable = false, length = 100)
    private String reportItemName;

    /** 처음 적은 때의 리포트 항목 순서 */
    @Column(name = "report_item_sort_order", nullable = false, precision = 10)
    private Integer reportItemSortOrder;

    /** 평가 글(1,000자까지) */
    @Column(name = "evaluation_text", nullable = false, length = 1000)
    private String evaluationText;

    /** 아직 DB 에 없는 줄인가. DB 에서 읽은 줄은 false. */
    @Transient
    private boolean fresh;

    @Override
    public ExpInterviewEvaluationKey getId() {
        return new ExpInterviewEvaluationKey(scheduleNumber, employeeNumber, reportItemId);
    }

    @Override
    public boolean isNew() {
        return fresh;
    }
}
