package com.interview.newgrad.generation.entity;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.Id;
import javax.persistence.IdClass;
import javax.persistence.Index;
import javax.persistence.Table;
import javax.persistence.Transient;

import org.springframework.data.domain.Persistable;

import com.interview.agentconfig.entity.AuditedRow;
import com.interview.newgrad.generation.service.NewGradAskedMarks;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 조면접에서 면접위원 한 명이 질문 하나에 "물었음"을 표시한 것. 새 DB 구상의 표 `ITV_NEW_QST_ASK`
 * (`docs/db-v2/20261204/new-grad-generation-db.md` 3.4절. 2026-12-05). 면접위원마다 따로 표시한다.
 * 표시를 지우면 줄을 실제로 지운다(지움 표시를 쓰지 않는 예외). 등록 · 수정아이디는 표시한 면접위원의 사번이다.
 * 읽고 쓰는 곳은 {@link NewGradAskedMarks}, API 는 면접위원 > 신입의 `…/asked`(2026-12-05. API 명세 12.1)다.
 */
@Entity
@Table(name = "ITV_NEW_QST_ASK", indexes = @Index(name = "IX_ITV_NEW_QST_ASK_01", columnList = "USR_ID"))
@IdClass(NewGradQuestionAskedMarkKey.class)
@Getter
@Setter
@NoArgsConstructor
public class NewGradQuestionAskedMark extends AuditedRow implements Persistable<NewGradQuestionAskedMarkKey> {

    /** 물은 질문(준비된 질문 · 예상 꼬리 질문) → ITV_NEW_QST_DTL.QST_ID */
    @Id
    @Column(name = "QST_ID", length = 20)
    private String questionId;

    /** 표시한 면접위원의 사번 */
    @Id
    @Column(name = "USR_ID", length = 75)
    private String userId;

    /** 아직 DB 에 없는 줄인가. DB 에서 읽은 줄은 false. */
    @Transient
    private boolean fresh;

    @Override
    public NewGradQuestionAskedMarkKey getId() {
        return new NewGradQuestionAskedMarkKey(questionId, userId);
    }

    @Override
    public boolean isNew() {
        return fresh;
    }
}
