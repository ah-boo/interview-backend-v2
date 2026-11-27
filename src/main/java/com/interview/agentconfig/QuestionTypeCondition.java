package com.interview.agentconfig;

import java.util.ArrayList;
import java.util.List;

import javax.persistence.Column;
import javax.persistence.Convert;
import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.Index;
import javax.persistence.SequenceGenerator;
import javax.persistence.Table;

import com.interview.common.json.StringListConverter;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** 질문 유형의 대상 조건 하나(질문 유형 1 : N). 순서는 ID 순서다(고칠 때 모두 지우고 다시 넣는다). */
@Entity
@Table(name = "IV_QTYPE_CONDITION", indexes = @Index(name = "IX_IV_QTCOND_QTYPE", columnList = "QUESTION_TYPE_ID"))
@Getter
@Setter
@NoArgsConstructor
public class QuestionTypeCondition {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "ivQtypeConditionSeq")
    @SequenceGenerator(name = "ivQtypeConditionSeq", sequenceName = "IV_QTYPE_CONDITION_SEQ", allocationSize = 1)
    @Column(name = "ID")
    private Long id;

    @Column(name = "QUESTION_TYPE_ID", nullable = false)
    private Long questionTypeId;

    /** 지원자 정보의 키. */
    @Column(name = "SOURCE_KEY", nullable = false, length = 100)
    private String source;

    /** 항목의 키 여러 개. 쉼표로 이어 한 컬럼에 저장한다. */
    @Convert(converter = StringListConverter.class)
    @Column(name = "FIELD_KEYS", length = 1000)
    private List<String> fields = new ArrayList<String>();

    /** 조건 글. */
    @Column(name = "CONDITION_TEXT", length = 1000)
    private String condition;
}
