package com.interview.experienced.applicant.entity;

import javax.persistence.Column;
import javax.persistence.Id;
import javax.persistence.IdClass;
import javax.persistence.MappedSuperclass;
import javax.persistence.Transient;

import org.springframework.data.domain.Persistable;

import com.interview.agentconfig.entity.AuditedRow;
import com.interview.experienced.common.service.ExpStore;

import lombok.Getter;
import lombok.Setter;

/**
 * 지원자당 여러 줄인 경력 지원자 표(학력 ~ 지원동기)의 공통 칸: 키 (지원자ID, 순번)와 끝 다섯 칸.
 * 순번은 뷰가 준 값이고, 없거나 겹치면 서버가 매긴다({@link ExpStore}). 지원동기는 받은 순서대로 서버가 매긴다.
 * 기본사항과는 외래 키 없이 지원자ID 글자로 잇는다.
 */
@MappedSuperclass
@IdClass(ExpApplicantSeqKey.class)
@Getter
@Setter
public abstract class ExpApplicantSeqRow extends AuditedRow implements Persistable<ExpApplicantSeqKey> {

    /** 지원자ID */
    @Id
    @Column(name = "APLCNT_NO", length = 20)
    private String applicantNumber;

    /** 순번(지원자 안에서 겹치지 않는다) */
    @Id
    @Column(name = "SEQ", precision = 10)
    private Integer sequenceNumber;

    /** 아직 DB 에 없는 줄인가(불러오기가 만든 줄). DB 에서 읽은 줄은 false. */
    @Transient
    private boolean fresh;

    @Override
    public ExpApplicantSeqKey getId() {
        return new ExpApplicantSeqKey(applicantNumber, sequenceNumber);
    }

    @Override
    public boolean isNew() {
        return fresh;
    }
}
