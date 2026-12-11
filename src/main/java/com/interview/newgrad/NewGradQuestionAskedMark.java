package com.interview.newgrad;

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
 * 조면접에서 면접위원 한 명이 질문 하나에 "물었음"을 표시한 것. 새 DB 구상의 표 `new_grad_question_asked_mark`
 * (`docs/db-v2/20261204/new-grad-generation-db.md` 3.4절. 2026-12-05). 면접위원마다 따로 표시한다.
 * 표시를 지우면 줄을 실제로 지운다(지움 표시를 쓰지 않는 예외). 등록 · 수정아이디는 표시한 면접위원의 사번이다.
 * 읽고 쓰는 곳은 {@link NewGradAskedMarks}, API 는 면접위원 > 신입의 `…/asked`(2026-12-05. API 명세 12.1)다.
 */
@Entity
@Table(name = "new_grad_question_asked_mark", indexes = @Index(name = "new_grad_question_asked_mark_employee_number_index", columnList = "employee_number"))
@IdClass(NewGradQuestionAskedMarkKey.class)
@Getter
@Setter
@NoArgsConstructor
public class NewGradQuestionAskedMark extends AuditedRow implements Persistable<NewGradQuestionAskedMarkKey> {

    /** 물은 질문(준비된 질문 · 예상 꼬리 질문) → new_grad_question.question_id */
    @Id
    @Column(name = "question_id", length = 20)
    private String questionId;

    /** 표시한 면접위원의 사번 */
    @Id
    @Column(name = "employee_number", length = 30)
    private String employeeNumber;

    /** 아직 DB 에 없는 줄인가. DB 에서 읽은 줄은 false. */
    @Transient
    private boolean fresh;

    @Override
    public NewGradQuestionAskedMarkKey getId() {
        return new NewGradQuestionAskedMarkKey(questionId, employeeNumber);
    }

    @Override
    public boolean isNew() {
        return fresh;
    }
}
