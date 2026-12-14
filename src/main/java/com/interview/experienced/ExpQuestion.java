package com.interview.experienced;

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

import com.interview.agentconfig.AuditedRow;
import com.interview.common.DatedIdGenerator;
import com.interview.common.YnConverter;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 경력 질문 묶음 안의 질문 하나. 새 DB 구상의 표 `experienced_question`(`docs/db-v2/20261204/experienced-db.md` 3.16절. 2026-12-05).
 * 예상 꼬리 질문도 이 표에 두고 위 질문을 가리킨다. 결과가 나올 때 묶음의 상태와 한 트랜잭션에서 한꺼번에 넣는다.
 * 순서는 준비된 질문은 묶음 안, 예상 꼬리 질문은 위 질문 안에서 1부터다(겹치지 않게 코드가 지킨다).
 */
@Entity
@Table(name = "experienced_question", indexes = {
        @Index(name = "exp_question_set_index", columnList = "question_set_id, parent_question_id, sequence_number"),
        @Index(name = "exp_question_parent_question_id_index", columnList = "parent_question_id"),
        @Index(name = "exp_question_copied_from_question_id_index", columnList = "copied_from_question_id"),
        @Index(name = "exp_question_default_question_id_index", columnList = "default_question_id"),
        @Index(name = "exp_question_question_type_id_index", columnList = "question_type_id"),
        @Index(name = "exp_question_check_point_id_index", columnList = "check_point_id"),
        @Index(name = "exp_question_generated_question_set_id_index", columnList = "generated_question_set_id") })
@Getter
@Setter
@NoArgsConstructor
public class ExpQuestion extends AuditedRow {

    @Id
    @GeneratedValue(generator = "expQuestionId")
    @GenericGenerator(name = "expQuestionId", strategy = DatedIdGenerator.STRATEGY, parameters = {
            @Parameter(name = "sequence_name", value = "question_sequence"),
            @Parameter(name = "increment_size", value = "1"),
            @Parameter(name = DatedIdGenerator.PREFIX, value = "EQI") })
    @Column(name = "question_id", length = 20)
    private String id;

    @Column(name = "question_set_id", nullable = false, length = 20)
    private String questionSetId;

    /** 예상 꼬리 질문이면 위 질문. 준비된 질문은 NULL. */
    @Column(name = "parent_question_id", length = 20)
    private String parentQuestionId;

    /** 어느 질문 유형으로 만들었나 → question_type.question_type_id. 모르면 NULL. */
    @Column(name = "question_type_id", length = 20)
    private String questionTypeId;

    /** 만든 때의 질문 유형 이름. */
    @Column(name = "question_type_name", length = 100)
    private String questionTypeName;

    @Column(name = "question_type_priority", precision = 10)
    private Integer questionTypePriority;

    /** 고른 질문만 다시 만들 때 바탕 묶음에서 옮겨 적은 줄이면 그 줄. */
    @Column(name = "copied_from_question_id", length = 20)
    private String copiedFromQuestionId;

    /**
     * 이 줄을 AI 가 실제로 만든 묶음 → experienced_question_set(12/14 설계, 2026-12-15). 옮겨 적은 줄은 바탕 줄의 값을 그대로 가져가고,
     * 옮겨 적지 않은 줄은 자기 묶음이다(넣을 때 비어 있으면 자기 묶음으로 채운다). 그 묶음의 모델 · 지시문 판이 이 줄을 만든 것이다.
     */
    @Column(name = "generated_question_set_id", nullable = false, length = 20)
    private String generatedQuestionSetId;

    @PrePersist
    void fillGeneratedQuestionSet() {
        if (generatedQuestionSetId == null) {
            generatedQuestionSetId = questionSetId;
        }
    }

    /** 페르소나 묶음의 줄이면 짝인 기본 묶음의 줄(2026-12-15). 순서 · 유형 · 확인할 점은 그 줄과 같고 글만 다르다. 그 밖에는 NULL. */
    @Column(name = "default_question_id", length = 20)
    private String defaultQuestionId;

    /** 바탕 확인할 점 → experienced_check_point. 확인할 점에서 만든 준비된 질문만(꼬리 질문 · 대체 질문은 NULL. 2026-12-15). */
    @Column(name = "check_point_id", length = 20)
    private String checkPointId;

    @Column(name = "sequence_number", nullable = false, columnDefinition = "number(3)")
    private Integer sequenceNumber;

    @Column(name = "question_text", nullable = false, length = 1000)
    private String questionText;

    /** 참고한 지원자 정보의 이름을 쉼표로 이은 것. */
    @Column(name = "referenced_information", length = 500)
    private String referencedInformation;

    /** 첫 질문 지수 0 ~ 100(2026-12-15. 신입과 같다). 확인할 점에서 만든 준비된 질문만. */
    @Column(name = "first_question_score", columnDefinition = "number(3)")
    private Integer firstQuestionScore;

    /** 예상 답변 유형(줄바꿈으로 이음, 0 ~ 4줄. 2026-12-15). */
    @Column(name = "expected_answer_types", length = 400)
    private String expectedAnswerTypes;

    /** 평가 가이드(줄바꿈으로 이음, 0 ~ 4줄. 2026-12-15). */
    @Column(name = "evaluation_guide", length = 400)
    private String evaluationGuide;

    @Convert(converter = YnConverter.class)
    @Column(name = "is_fallback", nullable = false, length = 1)
    private Boolean fallback = Boolean.FALSE;

    public boolean isFallback() {
        return Boolean.TRUE.equals(fallback);
    }
}
