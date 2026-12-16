package com.interview.experienced;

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
 * 경력 면접 일정 × 면접위원. 새 DB 구상의 표 `ITV_EXP_INTV_SCHD_INTVR`(`docs/db-v2/20261204/experienced-db.md` 3.12절. 2026-12-05).
 * 이름 · 부서는 저장하지 않고 사내 사람 정보에서 찾는다(없으면 `-`). 불러올 때 그 일정의 줄을 지우고 다시 넣는다(줄을 실제로 지운다).
 */
@Entity
@Table(name = "ITV_EXP_INTV_SCHD_INTVR", indexes = @Index(name = "IX_ITV_EXP_INTV_SCHD_INTVR_01", columnList = "EMP_NO"))
@IdClass(ExpInterviewScheduleInterviewerKey.class)
@Getter
@Setter
@NoArgsConstructor
public class ExpInterviewScheduleInterviewer extends AuditedRow implements Persistable<ExpInterviewScheduleInterviewerKey> {

    /** 어느 일정인가 → ITV_EXP_INTV_SCHD.INTV_ID */
    @Id
    @Column(name = "INTV_ID", length = 20)
    private String interviewId;

    /** 면접위원 사번 */
    @Id
    @Column(name = "EMP_NO", length = 30)
    private String employeeNumber;

    /** 녹스아이디 */
    @Column(name = "KNOX_ID", length = 50)
    private String knoxId;

    @Transient
    private boolean fresh;

    @Override
    public ExpInterviewScheduleInterviewerKey getId() {
        return new ExpInterviewScheduleInterviewerKey(interviewId, employeeNumber);
    }

    @Override
    public boolean isNew() {
        return fresh;
    }
}
