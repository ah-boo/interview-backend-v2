package com.interview.newgrad.applicant.entity;

import javax.persistence.Column;
import javax.persistence.Id;
import javax.persistence.IdClass;
import javax.persistence.MappedSuperclass;
import javax.persistence.Transient;

import org.springframework.data.domain.Persistable;

import com.interview.agentconfig.entity.AuditedRow;

import lombok.Getter;
import lombok.Setter;

/**
 * 지원자당 한 줄인 신입 지원자 표(신입 지원자 · 기본사항 · 에세이)의 공통 칸: 키 (채용 시즌, 접수번호)와 끝 다섯 칸.
 * 키를 서버가 정해 넣으므로, 새 줄인지를 {@link #isNew()} 로 알려 저장할 때 먼저 읽어 보지 않게 한다(줄이 많다).
 */
@MappedSuperclass
@IdClass(NewGradApplicantKey.class)
@Getter
@Setter
public abstract class NewGradApplicantRow extends AuditedRow implements Persistable<NewGradApplicantKey> {

    /** 채용 시즌 → ITV_NEW_RECRT_MST.RECRT_ID */
    @Id
    @Column(name = "RECRT_ID", length = 20)
    private String recruitmentId;

    /** 접수번호 */
    @Id
    @Column(name = "APLCNT_NO", length = 20)
    private String applicantNumber;

    /** 아직 DB 에 없는 줄인가(올리기가 만든 줄). DB 에서 읽은 줄은 false. */
    @Transient
    private boolean fresh;

    @Override
    public NewGradApplicantKey getId() {
        return new NewGradApplicantKey(recruitmentId, applicantNumber);
    }

    @Override
    public boolean isNew() {
        return fresh;
    }
}
