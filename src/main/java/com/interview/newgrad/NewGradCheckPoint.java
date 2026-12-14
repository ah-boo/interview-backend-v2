package com.interview.newgrad;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.Id;
import javax.persistence.Index;
import javax.persistence.Table;
import javax.persistence.UniqueConstraint;

import org.hibernate.annotations.GenericGenerator;
import org.hibernate.annotations.Parameter;

import com.interview.agentconfig.AuditedRow;
import com.interview.common.DatedIdGenerator;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 면접 종류별 리포트({@link NewGradKindReport})의 한 칸: 질문 유형 하나의 요약(지원자 정보에 적힌 사실)과 확인할 점(면접에서 물어 확인할 것).
 * 표 `new_grad_check_point`(2026-12-14 사용자 결정: 요약과 핵심 검증사항은 질문 유형마다 짝이라 한 줄에 둔다).
 * 리포트가 다 만들어질 때 한꺼번에 넣는다. 질문은 확인할 점 하나에서 하나를 만들고 이 줄을 가리킨다(`new_grad_question.check_point_id`).
 * 질문으로 쓰지 않은 줄도 남는다. 확인할 점을 만들지 못한 칸은 제목 · 설명이 NULL 이다.
 */
@Entity
@Table(name = "new_grad_check_point", indexes = {
        @Index(name = "new_grad_check_point_question_type_id_index", columnList = "question_type_id") }, uniqueConstraints = {
                @UniqueConstraint(name = "new_grad_check_point_order_unique", columnNames = { "kind_report_id", "sequence_number" }),
                @UniqueConstraint(name = "new_grad_check_point_type_unique", columnNames = { "kind_report_id", "question_type_id" }) })
@Getter
@Setter
@NoArgsConstructor
public class NewGradCheckPoint extends AuditedRow {

    @Id
    @GeneratedValue(generator = "newGradCheckPointId")
    @GenericGenerator(name = "newGradCheckPointId", strategy = DatedIdGenerator.STRATEGY, parameters = {
            @Parameter(name = "sequence_name", value = "question_sequence"),
            @Parameter(name = "increment_size", value = "1"),
            @Parameter(name = DatedIdGenerator.PREFIX, value = "NGC") })
    @Column(name = "check_point_id", length = 20)
    private String id;

    /** 어느 면접 종류별 리포트의 칸인가 → new_grad_interview_kind_report. */
    @Column(name = "kind_report_id", nullable = false, length = 20)
    private String kindReportId;

    /** 리포트 안의 순서(질문 유형의 순서, 1부터). */
    @Column(name = "sequence_number", nullable = false, columnDefinition = "number(3)")
    private Integer sequenceNumber;

    /** 어느 질문 유형의 확인할 점인가 → question_type.question_type_id. */
    @Column(name = "question_type_id", nullable = false, length = 20)
    private String questionTypeId;

    /** 만든 때의 질문 유형 이름(화면의 배지). */
    @Column(name = "question_type_name", nullable = false, length = 100)
    private String questionTypeName;

    /** 요약: 이 질문 유형과 관계있는, 지원자 정보에 적힌 사실 1 ~ 2문장. */
    @Column(name = "summary", nullable = false, length = 1000)
    private String summary;

    /** 요약의 근거가 된 지원자 정보 항목 이름을 쉼표로 이은 것(예: 대내외활동.활동내용). */
    @Column(name = "sources", length = 500)
    private String sources;

    /** 확인할 점의 제목(예: 학업 중 휴학). 만들지 못했으면 NULL. */
    @Column(name = "title", length = 200)
    private String title;

    /** 확인할 점의 설명: 무엇을 물어 확인할지. 제목과 함께 차거나 함께 빈다. */
    @Column(name = "content", length = 1000)
    private String content;
}
