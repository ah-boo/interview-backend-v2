package com.interview.experienced;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.Id;
import javax.persistence.Index;
import javax.persistence.Table;

import org.hibernate.annotations.GenericGenerator;
import org.hibernate.annotations.Parameter;

import com.interview.agentconfig.AuditedRow;
import com.interview.common.DatedIdGenerator;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;


/**
 * 면접위원 한 명이 질문 하나에 "물었음"을 표시한 것. 새 DB 구상의 표 `experienced_question_asked_mark`(`docs/db-v2/20261204/experienced-db.md` 3.22절. 2026-12-05).
 * 한 줄은 면접 질문 또는 꼬리 질문 추천 가운데 하나만 가리킨다. 표시를 지우면 줄을 실제로 지운다.
 * 물었음은 면접위원마다 따로 남긴다(`ExpRoomQuestions`). 면접위원이 손으로 누르면 그 사람의 줄, 받아 적은 말로 맞춘 질문은
 * 마이크를 가진 메인 면접위원의 줄로 저절로 넣는다(`ExpRoomCallbacks`).
 */
@Entity
@Table(name = "experienced_question_asked_mark", indexes = {
        @Index(name = "exp_question_asked_mark_question_index", columnList = "employee_number, question_id"),
        @Index(name = "exp_question_asked_mark_recommendation_index", columnList = "employee_number, recommendation_id"),
        @Index(name = "exp_question_asked_mark_question_id_index", columnList = "question_id"),
        @Index(name = "exp_question_asked_mark_recommendation_id_index", columnList = "recommendation_id") })
@Getter
@Setter
@NoArgsConstructor
public class ExpQuestionAskedMark extends AuditedRow {

    @Id
    @GeneratedValue(generator = "expQuestionAskedMarkId")
    @GenericGenerator(name = "expQuestionAskedMarkId", strategy = DatedIdGenerator.STRATEGY, parameters = {
            @Parameter(name = "sequence_name", value = "experienced_sequence"),
            @Parameter(name = "increment_size", value = "1"),
            @Parameter(name = DatedIdGenerator.PREFIX, value = "EAM") })
    @Column(name = "asked_mark_id", length = 20)
    private String id;

    @Column(name = "employee_number", nullable = false, length = 30)
    private String employeeNumber;

    /** 물은 준비된 질문 · 예상 꼬리 질문 → experienced_question.question_id */
    @Column(name = "question_id", length = 20)
    private String questionId;

    /** 물은 꼬리 질문(답변에서 만든 것) → experienced_follow_up_recommendation.recommendation_id */
    @Column(name = "recommendation_id", length = 20)
    private String recommendationId;

    /** 표시한 때의 받아 적은 말 순번 */
    @Column(name = "asked_at_sequence_number", precision = 10)
    private Integer askedAtSequenceNumber;
}
