package com.interview.newgrad.applicant.entity;

import javax.persistence.Column;
import javax.persistence.Id;
import javax.persistence.IdClass;
import javax.persistence.MappedSuperclass;
import javax.persistence.Transient;

import org.springframework.data.domain.Persistable;

import com.interview.agentconfig.entity.AuditedRow;
import com.interview.newgrad.common.service.NewGradStore;

import lombok.Getter;
import lombok.Setter;

/**
 * 지원자당 여러 줄인 신입 지원자 표(학력사항 ~ 경력사항)의 공통 칸: 키 (채용 시즌, 접수번호, 순서 번호)와 끝 다섯 칸.
 * 순서 번호는 파일의 순서 칸이고, 없거나 겹치면 서버가 매긴다({@link NewGradStore}).
 */
@MappedSuperclass
@IdClass(NewGradApplicantSeqKey.class)
@Getter
@Setter
public abstract class NewGradApplicantSeqRow extends AuditedRow implements Persistable<NewGradApplicantSeqKey> {

    /** 채용 시즌 → ITV_NEW_RECRT_MST.RECRT_ID */
    @Id
    @Column(name = "RECRT_ID", length = 20)
    private String recruitmentId;

    /** 접수번호 */
    @Id
    @Column(name = "APLCNT_NO", length = 20)
    private String applicantNumber;

    /** 순서 번호(지원자 안에서 겹치지 않는다) */
    @Id
    @Column(name = "SEQ", precision = 10)
    private Integer sequenceNumber;

    /** 아직 DB 에 없는 줄인가(올리기가 만든 줄). DB 에서 읽은 줄은 false. */
    @Transient
    private boolean fresh;

    @Override
    public NewGradApplicantSeqKey getId() {
        return new NewGradApplicantSeqKey(recruitmentId, applicantNumber, sequenceNumber);
    }

    @Override
    public boolean isNew() {
        return fresh;
    }
}
