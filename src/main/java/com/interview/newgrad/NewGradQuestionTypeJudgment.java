package com.interview.newgrad;

import javax.persistence.Column;
import javax.persistence.Convert;
import javax.persistence.Entity;
import javax.persistence.Id;
import javax.persistence.IdClass;
import javax.persistence.Index;
import javax.persistence.Table;
import javax.persistence.Transient;

import org.springframework.data.domain.Persistable;

import com.interview.agentconfig.AuditedRow;
import com.interview.common.YnConverter;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 기본 질문 묶음을 만들 때 질문 유형마다 "이 지원자가 대상 조건에 해당하는가"를 판단한 결과. 새 DB 구상의 표
 * `new_grad_question_type_judgment`(`docs/db-v2/20261204/new-grad-generation-db.md` 3.4절. 2026-12-05).
 * 판단은 AI 가 한다. 지금 Agent 의 응답에는 판단 결과가 없어 이 표에는 아직 줄을 넣지 않는다(Agent 가 판단을 돌려주게 되면 넣는다).
 */
@Entity
@Table(name = "new_grad_question_type_judgment", indexes = @Index(name = "new_grad_question_type_judgment_question_type_id_index", columnList = "question_type_id"))
@IdClass(NewGradQuestionTypeJudgmentKey.class)
@Getter
@Setter
@NoArgsConstructor
public class NewGradQuestionTypeJudgment extends AuditedRow implements Persistable<NewGradQuestionTypeJudgmentKey> {

    @Id
    @Column(name = "question_set_id", length = 20)
    private String questionSetId;

    @Id
    @Column(name = "priority_order", precision = 10)
    private Integer priorityOrder;

    @Column(name = "question_type_id", nullable = false, length = 20)
    private String questionTypeId;

    @Column(name = "question_type_name", nullable = false, length = 100)
    private String questionTypeName;

    /** 판단한 때의 질문 대상 RULE · ALL. */
    @Column(name = "target_kind", nullable = false, length = 10)
    private String targetKind;

    @Column(name = "target_rule", length = 1000)
    private String targetRule;

    /** HIT(해당) · MISS(해당 없음) · UNKNOWN(판단 불가) · VALUE_MISMATCH(값 불일치). */
    @Column(name = "judgment_result", nullable = false, length = 20)
    private String judgmentResult;

    @Column(name = "judgment_reason", length = 1000)
    private String judgmentReason;

    @Convert(converter = YnConverter.class)
    @Column(name = "is_question_made", nullable = false, length = 1)
    private Boolean questionMade = Boolean.FALSE;

    @Transient
    private boolean fresh;

    @Override
    public NewGradQuestionTypeJudgmentKey getId() {
        return new NewGradQuestionTypeJudgmentKey(questionSetId, priorityOrder);
    }

    @Override
    public boolean isNew() {
        return fresh;
    }
}
