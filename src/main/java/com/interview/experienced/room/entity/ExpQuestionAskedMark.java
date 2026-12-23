package com.interview.experienced.room.entity;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.Id;
import javax.persistence.Index;
import javax.persistence.Table;

import org.hibernate.annotations.GenericGenerator;
import org.hibernate.annotations.Parameter;

import com.interview.agentconfig.entity.AuditedRow;
import com.interview.common.DatedIdGenerator;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;


/**
 * 면접위원 한 명이 질문 하나에 "물었음"을 표시한 것. 새 DB 구상의 표 `ITV_EXP_QST_ASK`(`docs/db-v2/20261204/experienced-db.md` 3.21절. 2026-12-05).
 * 한 줄은 면접 질문 또는 꼬리 질문 추천 가운데 하나만 가리킨다. 표시를 지우면 줄을 실제로 지운다.
 * 물었음은 면접위원마다 따로 남긴다(`ExpRoomQuestions`). 면접위원이 손으로 누르면 그 사람의 줄, 받아 적은 말로 맞춘 질문은
 * 마이크를 가진 메인 면접위원의 줄로 저절로 넣는다(`ExpRoomCallbacks`).
 */
@Entity
@Table(name = "ITV_EXP_QST_ASK", indexes = {
        @Index(name = "IX_ITV_EXP_QST_ASK_03", columnList = "USR_ID, QST_ID"),
        @Index(name = "IX_ITV_EXP_QST_ASK_04", columnList = "USR_ID, RCMD_ID"),
        @Index(name = "IX_ITV_EXP_QST_ASK_01", columnList = "QST_ID"),
        @Index(name = "IX_ITV_EXP_QST_ASK_02", columnList = "RCMD_ID") })
@Getter
@Setter
@NoArgsConstructor
public class ExpQuestionAskedMark extends AuditedRow {

    @Id
    @GeneratedValue(generator = "expQuestionAskedMarkId")
    @GenericGenerator(name = "expQuestionAskedMarkId", strategy = DatedIdGenerator.STRATEGY, parameters = {
            @Parameter(name = "sequence_name", value = "ITV_EXP_SEQ"),
            @Parameter(name = "increment_size", value = "1"),
            @Parameter(name = DatedIdGenerator.PREFIX, value = "EAM") })
    @Column(name = "ASK_MARK_ID", length = 20)
    private String id;

    @Column(name = "USR_ID", nullable = false, length = 75)
    private String userId;

    /** 물은 준비된 질문 · 예상 꼬리 질문 → ITV_EXP_QST_DTL.QST_ID */
    @Column(name = "QST_ID", length = 20)
    private String questionId;

    /** 물은 꼬리 질문(답변에서 만든 것) → ITV_EXP_FLW_RCMD.RCMD_ID */
    @Column(name = "RCMD_ID", length = 20)
    private String recommendationId;

    /** 표시한 때의 받아 적은 말 순번 */
    @Column(name = "ASK_SEQ", precision = 10)
    private Integer askedAtSequenceNumber;
}
