package com.interview.myquestion;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import javax.persistence.Column;
import javax.persistence.Convert;
import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.Lob;
import javax.persistence.SequenceGenerator;
import javax.persistence.Table;
import javax.persistence.UniqueConstraint;

import com.fasterxml.jackson.databind.JsonNode;
import com.interview.common.json.JsonNodeConverter;
import com.interview.common.json.StringListConverter;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 면접위원 한 사람이 그 면접의 질문을 다시 만든 것(면접 × 면접위원마다 하나). 그 사람의 화면에만 쓰인다.
 * 처음 질문(관리자 화면의 생성 결과, IV_QUESTION)과 다른 면접위원의 것은 바뀌지 않는다. "처음 질문으로"를 누르면 이 줄을 지운다.
 * 신입은 지원자 × 면접 종류마다 둔 면접, 경력은 가져온 일정의 면접을 가리킨다.
 */
@Entity
@Table(name = "IV_MY_QSET", uniqueConstraints = @UniqueConstraint(name = "UK_IV_MY_QSET", columnNames = { "INTERVIEW_ID", "USER_ID" }))
@Getter
@Setter
@NoArgsConstructor
public class MyQuestionSet {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "ivMyQsetSeq")
    @SequenceGenerator(name = "ivMyQsetSeq", sequenceName = "IV_MY_QSET_SEQ", allocationSize = 1)
    @Column(name = "ID")
    private Long id;

    @Column(name = "INTERVIEW_ID", nullable = false)
    private Long interviewId;

    @Column(name = "USER_ID", nullable = false)
    private Long userId;

    /** 다시 만들 때 고른 페르소나. 고르지 않았으면 null. */
    @Column(name = "PERSONA_ID", length = 20)
    private String personaId;

    /** 다시 만드는 이유 코드들(NOT_FIT, TOO_GENERAL, ALREADY_KNOWN, GO_DEEPER, TONE). */
    @Convert(converter = StringListConverter.class)
    @Column(name = "REASONS", length = 200)
    private List<String> reasons = new ArrayList<String>();

    /** 면접위원이 적은 글(200자까지). */
    @Column(name = "NOTE_TEXT", length = 200)
    private String note;

    /** 다시 만든 횟수(처음 다시 만들면 1). */
    @Column(name = "ROUND_NO", nullable = false)
    private int round;

    @Column(name = "CREATED_AT", nullable = false)
    private LocalDateTime createdAt;

    /** 다시 만든 질문: [{ id, order, text, followUps[], typeName, priority, basis[], fallback }] */
    @Lob
    @Convert(converter = JsonNodeConverter.class)
    @Column(name = "QUESTIONS_JSON")
    private JsonNode questions;
}
