package com.interview.experienced.generation.entity;

import javax.persistence.Column;
import javax.persistence.Convert;
import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.Id;
import javax.persistence.Index;
import javax.persistence.PrePersist;
import javax.persistence.Table;

import org.hibernate.annotations.GenericGenerator;
import org.hibernate.annotations.Parameter;

import com.interview.agentconfig.entity.AuditedRow;
import com.interview.common.DatedIdGenerator;
import com.interview.common.YnConverter;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 경력 질문 묶음 안의 질문 하나. 새 DB 구상의 표 `ITV_EXP_QST_DTL`(`docs/db-v2/20261204/experienced-db.md` 3.16절. 2026-12-05).
 * 예상 꼬리 질문도 이 표에 두고 위 질문을 가리킨다. 결과가 나올 때 묶음의 상태와 한 트랜잭션에서 한꺼번에 넣는다.
 * 순서는 준비된 질문은 묶음 안, 예상 꼬리 질문은 위 질문 안에서 1부터다(겹치지 않게 코드가 지킨다).
 */
@Entity
@Table(name = "ITV_EXP_QST_DTL", indexes = {
        @Index(name = "IX_ITV_EXP_QST_DTL_01", columnList = "QST_SET_ID, PRNT_QST_ID, SEQ"),
        @Index(name = "IX_ITV_EXP_QST_DTL_02", columnList = "PRNT_QST_ID"),
        @Index(name = "IX_ITV_EXP_QST_DTL_03", columnList = "COPY_FROM_QST_ID"),
        @Index(name = "IX_ITV_EXP_QST_DTL_05", columnList = "DFLT_QST_ID"),
        @Index(name = "IX_ITV_EXP_QST_DTL_04", columnList = "QST_TYPE_ID") })
@Getter
@Setter
@NoArgsConstructor
public class ExpQuestion extends AuditedRow {

    @Id
    @GeneratedValue(generator = "expQuestionId")
    @GenericGenerator(name = "expQuestionId", strategy = DatedIdGenerator.STRATEGY, parameters = {
            @Parameter(name = "sequence_name", value = "ITV_QST_SEQ"),
            @Parameter(name = "increment_size", value = "1"),
            @Parameter(name = DatedIdGenerator.PREFIX, value = "EQI") })
    @Column(name = "QST_ID", length = 20)
    private String id;

    @Column(name = "QST_SET_ID", nullable = false, length = 20)
    private String questionSetId;

    /** 예상 꼬리 질문이면 위 질문. 준비된 질문은 NULL. */
    @Column(name = "PRNT_QST_ID", length = 20)
    private String parentQuestionId;

    /** 어느 질문 유형으로 만들었나 → ITV_QST_TYPE.QST_TYPE_ID. 모르면 NULL. */
    @Column(name = "QST_TYPE_ID", length = 20)
    private String questionTypeId;

    /** 만든 때의 질문 유형 이름. */
    @Column(name = "QST_TYPE_NM", length = 100)
    private String questionTypeName;

    @Column(name = "QST_TYPE_PRIO", precision = 10)
    private Integer questionTypePriority;

    /** 고른 질문만 다시 만들 때 바탕 묶음에서 옮겨 적은 줄이면 그 줄. */
    @Column(name = "COPY_FROM_QST_ID", length = 20)
    private String copiedFromQuestionId;

    /** 페르소나 묶음의 줄이면 짝인 기본 묶음의 줄(2026-12-15). 순서 · 유형 · 확인할 점은 그 줄과 같고 글만 다르다. 그 밖에는 NULL. */
    @Column(name = "DFLT_QST_ID", length = 20)
    private String defaultQuestionId;

    @Column(name = "SEQ", nullable = false, columnDefinition = "number(3)")
    private Integer sequenceNumber;

    @Column(name = "QST_TXT", nullable = false, length = 1000)
    private String questionText;

    /** 첫 질문 지수 0 ~ 100(2026-12-15. 신입과 같다). 확인할 점에서 만든 준비된 질문만. */
    @Column(name = "FIRST_QST_SCORE", columnDefinition = "number(3)")
    private Integer firstQuestionScore;

    /** 예상 답변 유형(줄바꿈으로 이음, 0 ~ 4줄. 2026-12-15). */
    @Column(name = "EXPT_ANS_TYPE", length = 400)
    private String expectedAnswerTypes;

    /** 평가 가이드(줄바꿈으로 이음, 0 ~ 4줄. 2026-12-15). */
    @Column(name = "EVAL_GUIDE", length = 1000)
    private String evaluationGuide;

    /** 선정 근거: AI 가 이 질문을 고른 까닭(2026-12-24. 새 Agent 의 rationale. 신입과 같다). 준비된 질문만. */
    @Column(name = "RATNL", length = 1000)
    private String rationale;

    @Convert(converter = YnConverter.class)
    @Column(name = "FLBK_YN", nullable = false, length = 1)
    private Boolean fallback = Boolean.FALSE;

    public boolean isFallback() {
        return Boolean.TRUE.equals(fallback);
    }
}
