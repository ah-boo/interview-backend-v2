package com.interview.agentconfig;

import java.time.LocalDateTime;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.Index;
import javax.persistence.Lob;
import javax.persistence.SequenceGenerator;
import javax.persistence.Table;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** 질문 유형. 면접 종류마다 따로 가진다(면접 종류 1 : N). 우선순위가 작을수록 먼저 질문을 만든다. */
@Entity
@Table(name = "IV_QUESTION_TYPE", indexes = @Index(name = "IX_IV_QTYPE_KIND", columnList = "INTERVIEW_KIND_ID"))
@Getter
@Setter
@NoArgsConstructor
public class QuestionType {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "ivQuestionTypeSeq")
    @SequenceGenerator(name = "ivQuestionTypeSeq", sequenceName = "IV_QUESTION_TYPE_SEQ", allocationSize = 1)
    @Column(name = "ID")
    private Long id;

    @Column(name = "INTERVIEW_KIND_ID", nullable = false)
    private Long interviewKindId;

    @Column(name = "NAME", nullable = false, length = 100)
    private String name;

    @Column(name = "DESCRIPTION", length = 1000)
    private String description;

    /** 질문 생성 기준. */
    @Lob
    @Column(name = "CRITERIA")
    private String criteria;

    /** 대상 조건을 잇는 방식: AND(모두 만족) | OR(하나라도 만족). MODE 는 Oracle 예약어라 컬럼 이름은 CONDITION_JOIN. */
    @Column(name = "CONDITION_JOIN", nullable = false, length = 10)
    private String conditionMode;

    /** 질문 예시. */
    @Lob
    @Column(name = "EXAMPLES")
    private String examples;

    /** 대체 질문(AI 가 질문을 만들지 못했을 때 넣는다). */
    @Lob
    @Column(name = "FALLBACK_TEXT")
    private String fallback;

    /** 이 질문 유형의 금지 질문. */
    @Lob
    @Column(name = "BAN_TEXT")
    private String ban;

    /** 우선순위(1부터). */
    @Column(name = "PRIORITY_NO", nullable = false)
    private int priority;

    @Column(name = "IS_ENABLED", nullable = false)
    private boolean enabled;

    @Column(name = "UPDATED_AT")
    private LocalDateTime updatedAt;

    @Column(name = "UPDATED_BY", length = 100)
    private String updatedBy;
}
